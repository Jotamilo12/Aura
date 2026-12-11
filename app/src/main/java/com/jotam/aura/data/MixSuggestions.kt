package com.jotam.aura.data

/** Un mix propuesto por la app: nombre traducible + las canciones que lo forman. */
data class MixSuggestion(
    val id: String,
    val kind: Kind,
    /** Solo para los mixes que llevan un nombre propio (artista o década). */
    val argument: String = "",
    val songs: List<Song>,
) {
    enum class Kind { ARTIST, DECADE, REDISCOVER, FAVORITES, FRESH, MOST_PLAYED }
}

private const val MIN_MIX_SONGS = 8
private const val MAX_MIX_SONGS = 40

/**
 * Baraja siempre igual para las mismas canciones. Con `shuffled()` a secas, cada vez
 * que se guardaba una escucha —y eso pasa con cada canción que suena— los mixes se
 * rehacían con otro orden: en la pantalla de inicio las tarjetas cambiaban de carátula
 * solas, delante del usuario, sin que nadie hubiera tocado nada.
 */
private fun List<Song>.stableShuffled(seed: String): List<Song> =
    shuffled(kotlin.random.Random(seed.hashCode().toLong()))

/**
 * Construye sugerencias a partir de lo que ya sabemos del usuario, sin red ni cuentas:
 * artistas que más escucha, décadas con material suficiente, canciones olvidadas,
 * favoritas y novedades. Devuelve solo mixes con canciones de sobra para que valga la pena.
 */
fun buildMixSuggestions(
    songs: List<Song>,
    playCounts: Map<Long, Int>,
    recentlyPlayedIds: List<Long>,
    favoriteIds: Set<Long>,
): List<MixSuggestion> {
    if (songs.size < MIN_MIX_SONGS) return emptyList()

    val suggestions = mutableListOf<MixSuggestion>()
    val songsById = songs.associateBy { it.id }

    // --- Mixes por artista: los dos que más suenan ---
    // Agrupado una sola vez: antes se recorría la biblioteca entera por cada artista
    // candidato hasta dar con dos que tuvieran material, y esto se rehace cada vez que
    // cambia el historial.
    val songsByArtist = songs.filter { it.artist.isNotBlank() }.groupBy { it.artist }

    val topArtists = playCounts.entries
        .mapNotNull { (id, count) -> songsById[id]?.artist?.takeIf { it.isNotBlank() }?.let { it to count } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, counts) -> counts.sum() }
        .entries.sortedByDescending { it.value }
        .map { it.key }

    for (artist in topArtists) {
        val artistSongs = songsByArtist[artist].orEmpty()
        if (artistSongs.size >= MIN_MIX_SONGS) {
            suggestions += MixSuggestion(
                id = "artist:$artist",
                kind = MixSuggestion.Kind.ARTIST,
                argument = artist,
                songs = artistSongs.stableShuffled("artist:$artist").take(MAX_MIX_SONGS),
            )
        }
        if (suggestions.size >= 2) break
    }

    // --- Década con más material ---
    songs.filter { it.year > 1900 }
        .groupBy { (it.year / 10) * 10 }
        .entries
        .filter { it.value.size >= MIN_MIX_SONGS }
        .maxByOrNull { it.value.size }
        ?.let { (decade, decadeSongs) ->
            suggestions += MixSuggestion(
                id = "decade:$decade",
                kind = MixSuggestion.Kind.DECADE,
                // Solo el número: cada idioma le pone su propia forma ("The 1980s", "Los años 1980").
                argument = decade.toString(),
                songs = decadeSongs.stableShuffled("decade:$decade").take(MAX_MIX_SONGS),
            )
        }

    // --- Redescubrir: canciones que tuvo escuchadas y hace tiempo que no suenan ---
    val recentSet = recentlyPlayedIds.take(30).toSet()
    val rediscover = playCounts.entries
        .filter { it.value > 0 && it.key !in recentSet }
        .sortedByDescending { it.value }
        .mapNotNull { songsById[it.key] }
    if (rediscover.size >= MIN_MIX_SONGS) {
        suggestions += MixSuggestion(
            id = "rediscover",
            kind = MixSuggestion.Kind.REDISCOVER,
            songs = rediscover.take(MAX_MIX_SONGS).stableShuffled("rediscover"),
        )
    }

    // --- Favoritas en orden aleatorio ---
    val favorites = songs.filter { it.id in favoriteIds }
    if (favorites.size >= MIN_MIX_SONGS) {
        suggestions += MixSuggestion(
            id = "favorites",
            kind = MixSuggestion.Kind.FAVORITES,
            songs = favorites.stableShuffled("favorites").take(MAX_MIX_SONGS),
        )
    }

    // --- Lo último que llegó al teléfono ---
    val fresh = songs.sortedByDescending { it.dateAddedSeconds }.take(MAX_MIX_SONGS)
    if (fresh.size >= MIN_MIX_SONGS) {
        suggestions += MixSuggestion(
            id = "fresh",
            kind = MixSuggestion.Kind.FRESH,
            songs = fresh,
        )
    }

    // --- Las más repetidas, para cuando no se quiere pensar ---
    val mostPlayed = playCounts.entries
        .sortedByDescending { it.value }
        .mapNotNull { songsById[it.key] }
    if (mostPlayed.size >= MIN_MIX_SONGS) {
        suggestions += MixSuggestion(
            id = "most_played",
            kind = MixSuggestion.Kind.MOST_PLAYED,
            songs = mostPlayed.take(MAX_MIX_SONGS),
        )
    }

    return suggestions
}
