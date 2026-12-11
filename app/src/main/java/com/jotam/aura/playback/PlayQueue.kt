package com.jotam.aura.playback

/**
 * Lo mínimo del reproductor que necesita [PlayQueue]. En la app lo cumple el
 * MediaController; en las pruebas, una lista en memoria.
 */
internal interface QueueTarget<T> {
    val count: Int
    val cursor: Int
    fun keyAt(index: Int): String
    fun insert(index: Int, items: List<T>)
    fun remove(fromIndex: Int, toIndex: Int)
    fun replace(items: List<T>, cursor: Int, positionMs: Long)
}

/**
 * La cola entera tal como la eligió el usuario y el tramo de ella que vive dentro
 * del reproductor.
 *
 * Con miles de canciones no se puede meter todo en media3 (la app se clavaba al
 * pulsar aleatorio), así que el reproductor solo tiene una ventana de unas 190. Antes
 * esa ventana era lo único que existía: la cola se veía por paquetes, al reabrir la
 * app solo volvía ese paquete y con «repetir todo» sonaba una y otra vez el último
 * trozo. Ahora la cola completa es la que manda y la ventana se desliza sobre ella.
 *
 * El elemento `i` del reproductor es la posición `(offset + i) mod tamaño` de la cola:
 * con «repetir todo» la ventana da la vuelta y sigue por el principio de la lista.
 *
 * Sin dependencias de Android para poder probarla en la JVM.
 */
internal class PlayQueue<T>(private val keyOf: (T) -> String) {

    /** La cola completa, en el orden en que va a sonar. */
    var items: List<T> = emptyList()
        private set

    /** Posición de la cola que ocupa el primer elemento del reproductor. */
    var offset: Int = 0
        private set

    val size: Int get() = items.size

    /** Posición en la cola del elemento [playerIndex] del reproductor. */
    fun logicalIndex(playerIndex: Int): Int =
        if (items.isEmpty()) 0 else (offset + playerIndex.coerceAtLeast(0)) % items.size

    /** Dónde está la posición [logical] de la cola dentro del reproductor, si está cargada. */
    fun playerIndexOf(logical: Int, count: Int): Int? {
        if (logical !in items.indices) return null
        val index = mod(logical - offset, items.size)
        return index.takeIf { it < count }
    }

    /** Cola nueva: entra en el reproductor la ventana que rodea a [cursor]. */
    fun start(newItems: List<T>, cursor: Int, positionMs: Long, target: QueueTarget<T>) {
        items = newItems.toList()
        offset = 0
        if (items.isEmpty()) {
            target.replace(emptyList(), 0, 0L)
            return
        }
        load(cursor.coerceIn(0, items.lastIndex), positionMs, target)
    }

    fun clear() {
        items = emptyList()
        offset = 0
    }

    /**
     * Mantiene la ventana mientras avanza la reproducción: quita la vuelta adelantada
     * si ya no se repite, mete la siguiente tanda cuando quedan pocas por delante y
     * suelta las que quedaron muy atrás. Con [force] la tanda entra ya, sin esperar
     * al umbral (al pulsar «siguiente» en la última canción cargada).
     */
    fun maintain(target: QueueTarget<T>, repeatAll: Boolean, force: Boolean = false) {
        val size = items.size
        var count = target.count
        if (size == 0 || count == 0) return
        val cursor = target.cursor.coerceIn(0, count - 1)

        // Sin «repetir todo», nada de la vuelta siguiente por delante de lo que suena:
        // al terminar la lista la reproducción tiene que pararse ahí.
        val wrapAt = size - offset
        if (!repeatAll && count > wrapAt && cursor < wrapAt) {
            target.remove(wrapAt, count)
            count = wrapAt
        }

        if (count < size && (force || count - cursor - 1 <= REFILL_AT)) {
            val end = offset + count
            val next = when {
                repeatAll -> List(minOf(CHUNK, size - count)) { items[(end + it) % size] }
                end < size -> items.subList(end, minOf(size, end + CHUNK))
                else -> emptyList()
            }
            if (next.isNotEmpty()) {
                target.insert(count, next)
                count += next.size
            }
        }

        // Las listas cortas se quedan enteras: así «repetir todo» funciona tal cual.
        if (size > WHOLE && cursor > BEHIND) {
            val drop = cursor - BEHIND
            target.remove(0, drop)
            offset = (offset + drop) % size
        }
    }

    /**
     * Antes de retroceder desde el primer elemento del reproductor mete la tanda
     * anterior de la cola. Devuelve false si no había nada antes.
     */
    fun loadBehind(target: QueueTarget<T>): Boolean {
        val size = items.size
        val count = target.count
        if (size == 0 || count == 0 || offset == 0) return false
        // Si la ventana dio la vuelta, el principio de la cola ya está cargado al final.
        val wrapped = (offset + count - size).coerceAtLeast(0)
        val from = maxOf(wrapped, offset - CHUNK, offset - (size - count))
        if (from >= offset) return false
        target.insert(0, items.subList(from, offset))
        offset = from
        return true
    }

    /**
     * Prepara el salto a la posición [logical] de la cola. Devuelve el índice del
     * reproductor al que saltar, o null si hubo que cargar otra ventana, que ya queda
     * colocada al principio de esa canción.
     */
    fun moveTo(logical: Int, target: QueueTarget<T>): Int? {
        if (logical !in items.indices) return null
        playerIndexOf(logical, target.count)?.let { return it }
        load(logical, 0L, target)
        return null
    }

    /**
     * Quita la posición [logical] de la cola. Devuelve true si el reproductor se quedó
     * vacío con canciones todavía en la cola y hubo que cargarle otra ventana.
     */
    fun removeAt(logical: Int, target: QueueTarget<T>): Boolean {
        if (logical !in items.indices) return false
        playerIndexOf(logical, target.count)?.let { target.remove(it, it + 1) }
        items = items.toMutableList().apply { removeAt(logical) }
        if (logical < offset) offset--
        if (offset >= items.size) offset = 0
        if (target.count == 0 && items.isNotEmpty()) {
            load(logical.coerceAtMost(items.lastIndex), 0L, target)
            return true
        }
        return false
    }

    /** Quita todas las apariciones de [key]. Mismo resultado que [removeAt]. */
    fun removeKey(key: String, target: QueueTarget<T>): Boolean {
        var reloaded = false
        for (logical in items.indices.reversed()) {
            if (logical in items.indices && keyOf(items[logical]) == key) {
                reloaded = removeAt(logical, target) || reloaded
            }
        }
        return reloaded
    }

    /** «Reproducir a continuación»: justo detrás de la canción que suena. */
    fun insertNext(newItems: List<T>, target: QueueTarget<T>) {
        if (newItems.isEmpty() || items.isEmpty() || target.count == 0) return
        val cursor = target.cursor.coerceIn(0, target.count - 1)
        val position = logicalIndex(cursor) + 1
        target.insert(cursor + 1, newItems)
        items = items.toMutableList().apply { addAll(position, newItems) }
        if (position <= offset) offset += newItems.size
    }

    /** «Añadir a la cola»: al final de la lista entera, no de la ventana. */
    fun append(newItems: List<T>, target: QueueTarget<T>) {
        if (newItems.isEmpty()) return
        val size = items.size
        val count = target.count
        // Si la ventana ya llega al final de la cola, lo nuevo entra en el reproductor
        // justo después de la última canción (antes de la vuelta, si la hay).
        val reachesEnd = count > 0 && offset + count >= size
        items = items + newItems
        if (reachesEnd) target.insert(size - offset, newItems)
    }

    /**
     * Cambia el orden de la cola sin cortar la canción que suena, que debe estar en
     * [current] de [newItems]. Se suelta todo lo demás del reproductor y se vuelve a
     * llenar alrededor de ella.
     */
    fun rebase(newItems: List<T>, current: Int, target: QueueTarget<T>) {
        val count = target.count
        if (count == 0 || current !in newItems.indices) return
        val cursor = target.cursor.coerceIn(0, count - 1)
        if (cursor + 1 < count) target.remove(cursor + 1, count)
        if (cursor > 0) target.remove(0, cursor)
        items = newItems.toList()
        val range = initialWindow(items.size, current)
        offset = range.first
        if (range.first < current) target.insert(0, items.subList(range.first, current))
        if (current < range.last) target.insert(target.count, items.subList(current + 1, range.last + 1))
    }

    /** Si el reproductor tiene exactamente el tramo de la cola que se espera. */
    fun matches(target: QueueTarget<T>): Boolean {
        val size = items.size
        val count = target.count
        // Reproductor vacío: se conserva la cola para poder retomarla.
        if (count == 0) return true
        if (count > size) return false
        for (i in 0 until count) {
            if (target.keyAt(i) != keyOf(items[(offset + i) % size])) return false
        }
        return true
    }

    /**
     * El reproductor cambió por su cuenta (Android Auto, el asistente, la reanudación
     * desde Bluetooth…). Si lo que tiene es un tramo de alguna de las [candidates]
     * —la cola que ya había o la que se acaba de retomar—, la ventana se recoloca
     * sobre ella; si no, la cola pasa a ser lo que tiene el reproductor.
     */
    fun adopt(target: QueueTarget<T>, candidates: List<List<T>>, playerItems: () -> List<T>) {
        val keys = List(target.count) { target.keyAt(it) }
        for (candidate in candidates) {
            val found = findOffset(candidate, keys) ?: continue
            items = candidate
            offset = found
            return
        }
        items = playerItems()
        offset = 0
    }

    private fun findOffset(candidate: List<T>, keys: List<String>): Int? {
        val size = candidate.size
        if (keys.isEmpty() || keys.size > size) return null
        for (start in candidate.indices) {
            if (keyOf(candidate[start]) != keys[0]) continue
            if (keys.indices.all { keys[it] == keyOf(candidate[(start + it) % size]) }) return start
        }
        return null
    }

    private fun load(cursor: Int, positionMs: Long, target: QueueTarget<T>) {
        val range = initialWindow(items.size, cursor)
        offset = range.first
        target.replace(items.subList(range.first, range.last + 1), cursor - range.first, positionMs)
    }

    companion object {
        /** Canciones que se dejan por delante en el reproductor. */
        const val AHEAD = 150

        /** Y cuántas ya escuchadas se conservan detrás, para poder volver atrás. */
        const val BEHIND = 40

        /** Cuando quedan estas por delante, entra la siguiente tanda. */
        const val REFILL_AT = 40
        const val CHUNK = 100

        /** Hasta este tamaño la cola entera cabe en el reproductor y nunca se recorta. */
        const val WHOLE = BEHIND + AHEAD + 1

        /** Primer tramo que se carga al empezar en [cursor]. */
        fun initialWindow(size: Int, cursor: Int): IntRange =
            if (size <= WHOLE) 0 until size
            else (cursor - BEHIND).coerceAtLeast(0) until (cursor + AHEAD + 1).coerceAtMost(size)

        private fun mod(value: Int, size: Int): Int = ((value % size) + size) % size
    }
}
