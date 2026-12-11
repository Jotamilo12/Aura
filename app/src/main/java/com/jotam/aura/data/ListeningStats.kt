package com.jotam.aura.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Ventana de tiempo sobre la que se calcula el resumen. */
enum class StatsPeriod { WEEK, MONTH, YEAR, ALL }

/** Una barra del gráfico de actividad: un día o un mes según el periodo. */
data class TrendBucket(
    val label: String,
    /** Etiqueta larga para el detalle ("martes 14 de julio"). */
    val fullLabel: String,
    val minutes: Long,
    val plays: Int,
)

data class RankedEntry<T>(val value: T, val plays: Int, val minutes: Long)

data class ListeningReport(
    val plays: Int,
    val minutes: Long,
    val distinctSongs: Int,
    val distinctArtists: Int,
    val topSongs: List<RankedEntry<Song>>,
    val topArtists: List<RankedEntry<String>>,
    val topAlbums: List<RankedEntry<Song>>,
    val buckets: List<TrendBucket>,
    /** Día o mes con más escucha dentro del periodo. */
    val busiest: TrendBucket?,
    /** Días seguidos escuchando música, contando hasta hoy. */
    val streakDays: Int,
    /** Canciones que sonaron por primera vez dentro de este periodo. */
    val discoveries: Int,
    /** Comparación con el periodo anterior, en minutos. null si no hay con qué comparar. */
    val minutesChangePercent: Int?,
) {
    val isEmpty: Boolean get() = plays == 0
}

/**
 * Calcula el resumen de escucha al estilo "wrapped" a partir del historial con fecha.
 *
 * Los minutos son una estimación: cada reproducción cuenta la duración completa de la
 * canción, que es como lo hacen los servicios de streaming.
 */
fun buildListeningReport(
    period: StatsPeriod,
    events: List<PlayEvent>,
    songsById: Map<Long, Song>,
    allTimeCounts: Map<Long, Int>,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
    today: LocalDate = LocalDate.now(zone),
): ListeningReport {
    val startDate = when (period) {
        StatsPeriod.WEEK -> today.minusDays(6)
        StatsPeriod.MONTH -> today.minusDays(29)
        StatsPeriod.YEAR -> today.minusMonths(11).withDayOfMonth(1)
        StatsPeriod.ALL -> LocalDate.MIN
    }

    fun dateOf(event: PlayEvent): LocalDate =
        Instant.ofEpochMilli(event.timestamp).atZone(zone).toLocalDate()

    val dated = events.map { it to dateOf(it) }
    val inPeriod = dated.filter { (_, date) -> !date.isBefore(startDate) }

    fun durationMinutes(songId: Long): Long = (songsById[songId]?.durationMs ?: 0L) / 60_000L

    // ---- Totales ----
    // "Siempre" usa los contadores acumulados, que incluyen escuchas anteriores a que
    // la app empezara a guardar la fecha de cada reproducción.
    val counts: Map<Long, Int> = if (period == StatsPeriod.ALL && allTimeCounts.isNotEmpty()) {
        allTimeCounts
    } else {
        inPeriod.groupingBy { (event, _) -> event.songId }.eachCount()
    }

    val plays = counts.values.sum()
    val minutes = counts.entries.sumOf { (id, times) -> durationMinutes(id) * times }

    // ---- Rankings ----
    val topSongs = counts.entries
        .sortedByDescending { it.value }
        .mapNotNull { (id, times) ->
            songsById[id]?.let { RankedEntry(it, times, durationMinutes(id) * times) }
        }
        .take(10)

    val topArtists = counts.entries
        .mapNotNull { (id, times) -> songsById[id]?.let { it to times } }
        .filter { (song, _) -> song.artist.isNotBlank() }
        .groupBy({ it.first.artist }, { it })
        .map { (artist, entries) ->
            RankedEntry(
                value = artist,
                plays = entries.sumOf { it.second },
                minutes = entries.sumOf { (song, times) -> (song.durationMs / 60_000L) * times },
            )
        }
        .sortedByDescending { it.plays }
        .take(5)

    val topAlbums = counts.entries
        .mapNotNull { (id, times) -> songsById[id]?.let { it to times } }
        .filter { (song, _) -> song.album.isNotBlank() }
        .groupBy({ it.first.album }, { it })
        .map { (_, entries) ->
            RankedEntry(
                value = entries.first().first,
                plays = entries.sumOf { it.second },
                minutes = entries.sumOf { (song, times) -> (song.durationMs / 60_000L) * times },
            )
        }
        .sortedByDescending { it.plays }
        .take(5)

    // ---- Gráfico de actividad ----
    val buckets = when (period) {
        StatsPeriod.WEEK -> dailyBuckets(inPeriod, today, days = 7, locale, ::durationMinutes, shortWeekday = true)
        StatsPeriod.MONTH -> dailyBuckets(inPeriod, today, days = 30, locale, ::durationMinutes, shortWeekday = false)
        StatsPeriod.YEAR, StatsPeriod.ALL -> monthlyBuckets(dated, today, months = 12, locale, ::durationMinutes)
    }

    // ---- Racha de días seguidos ----
    val activeDays = dated.map { (_, date) -> date }.toHashSet()
    var streak = 0
    // La racha puede terminar ayer: hoy todavía puede no haber escuchado nada.
    var cursor = if (today in activeDays) today else today.minusDays(1)
    while (cursor in activeDays) {
        streak++
        cursor = cursor.minusDays(1)
    }

    // ---- Descubrimientos: primera vez que suena una canción ----
    val firstPlay = HashMap<Long, LocalDate>()
    for ((event, date) in dated) {
        val current = firstPlay[event.songId]
        if (current == null || date.isBefore(current)) firstPlay[event.songId] = date
    }
    val discoveries = firstPlay.count { (_, date) -> !date.isBefore(startDate) }

    // ---- Comparación con el periodo anterior ----
    val change = if (period == StatsPeriod.ALL) null else {
        val span = when (period) {
            StatsPeriod.WEEK -> 7L
            StatsPeriod.MONTH -> 30L
            else -> 365L
        }
        val previousStart = startDate.minusDays(span)
        val previous = dated.filter { (_, date) -> !date.isBefore(previousStart) && date.isBefore(startDate) }
        val previousMinutes = previous.sumOf { (event, _) -> durationMinutes(event.songId) }
        if (previousMinutes <= 0L) null
        else (((minutes - previousMinutes) * 100.0) / previousMinutes).toInt()
    }

    return ListeningReport(
        plays = plays,
        minutes = minutes,
        distinctSongs = counts.size,
        distinctArtists = topArtistsCount(counts, songsById),
        topSongs = topSongs,
        topArtists = topArtists,
        topAlbums = topAlbums,
        buckets = buckets,
        busiest = buckets.maxByOrNull { it.minutes }?.takeIf { it.minutes > 0 },
        streakDays = streak,
        discoveries = discoveries,
        minutesChangePercent = change,
    )
}

private fun topArtistsCount(counts: Map<Long, Int>, songsById: Map<Long, Song>): Int =
    counts.keys.mapNotNull { songsById[it]?.artist?.takeIf { name -> name.isNotBlank() } }
        .distinct()
        .size

private fun dailyBuckets(
    inPeriod: List<Pair<PlayEvent, LocalDate>>,
    today: LocalDate,
    days: Int,
    locale: Locale,
    durationMinutes: (Long) -> Long,
    shortWeekday: Boolean,
): List<TrendBucket> {
    val byDate = inPeriod.groupBy { it.second }
    return (days - 1 downTo 0).map { back ->
        val date = today.minusDays(back.toLong())
        val dayEvents = byDate[date].orEmpty()
        TrendBucket(
            // En la vista de mes hay 30 barras: numerar el día se lee mejor que repetir letras.
            label = if (shortWeekday) {
                date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
            } else {
                date.dayOfMonth.toString()
            },
            fullLabel = "${date.dayOfMonth} " +
                date.month.getDisplayName(TextStyle.FULL, locale),
            minutes = dayEvents.sumOf { (event, _) -> durationMinutes(event.songId) },
            plays = dayEvents.size,
        )
    }
}

private fun monthlyBuckets(
    dated: List<Pair<PlayEvent, LocalDate>>,
    today: LocalDate,
    months: Int,
    locale: Locale,
    durationMinutes: (Long) -> Long,
): List<TrendBucket> {
    val byMonth = dated.groupBy { YearMonth.from(it.second) }
    val currentMonth = YearMonth.from(today)
    return (months - 1 downTo 0).map { back ->
        val month = currentMonth.minusMonths(back.toLong())
        val monthEvents = byMonth[month].orEmpty()
        TrendBucket(
            label = month.month.getDisplayName(TextStyle.NARROW, locale),
            fullLabel = month.month.getDisplayName(TextStyle.FULL, locale) + " " + month.year,
            minutes = monthEvents.sumOf { (event, _) -> durationMinutes(event.songId) },
            plays = monthEvents.size,
        )
    }
}
