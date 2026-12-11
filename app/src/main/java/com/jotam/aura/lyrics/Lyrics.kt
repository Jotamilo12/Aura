package com.jotam.aura.lyrics

/** Una línea de la letra con su marca de tiempo dentro de la canción. */
data class LyricsLine(val timeMs: Long, val text: String)

data class Lyrics(
    /** Vacía cuando la letra no está sincronizada. */
    val lines: List<LyricsLine>,
    val plainText: String,
    val instrumental: Boolean = false,
) {
    val isSynced: Boolean get() = lines.isNotEmpty()

    /** Índice de la línea que suena en [positionMs], o -1 si aún no ha empezado la primera. */
    fun indexAt(positionMs: Long): Int {
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) / 2
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /** Serializa a LRC (o texto plano si no hay tiempos) para guardarla en disco. */
    fun toFileText(): String = if (isSynced) {
        lines.joinToString("\n") { line ->
            val centis = line.timeMs / 10
            String.format(
                java.util.Locale.US,
                "[%02d:%02d.%02d]%s",
                centis / 6000, (centis / 100) % 60, centis % 100, line.text,
            )
        }
    } else {
        plainText
    }
}

object LrcParser {

    private val STAMP = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    /** Marcas por palabra del formato LRC mejorado; se descartan porque la UI resalta por línea. */
    private val WORD_STAMP = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

    /** Acepta LRC o texto plano. Devuelve null si no hay nada legible. */
    fun parse(raw: String): Lyrics? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        val synced = ArrayList<LyricsLine>()
        val plain = ArrayList<String>()
        for (line in text.lines()) {
            val stamps = STAMP.findAll(line).toList()
            if (stamps.isEmpty()) {
                // Las etiquetas de metadatos ([ar:...], [ti:...]) no forman parte de la letra.
                if (!line.trimStart().startsWith("[")) plain.add(line)
                continue
            }
            val content = WORD_STAMP.replace(line.substring(stamps.last().range.last + 1), "").trim()
            // Una misma línea puede repetirse en varios momentos: "[00:12.00][01:02.00]Estribillo".
            for (stamp in stamps) {
                val minutes = stamp.groupValues[1].toLong()
                val seconds = stamp.groupValues[2].toLong()
                val millis = stamp.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                synced.add(LyricsLine(minutes * 60_000 + seconds * 1_000 + millis, content))
            }
            plain.add(content)
        }
        return when {
            synced.isNotEmpty() -> Lyrics(synced.sortedBy { it.timeMs }, plain.joinToString("\n"))
            plain.any { it.isNotBlank() } -> Lyrics(emptyList(), plain.joinToString("\n").trim())
            else -> null
        }
    }
}
