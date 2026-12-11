package com.jotam.aura.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlayQueueTest {

    /** Reproductor en memoria que mueve el cursor como ExoPlayer al insertar y quitar. */
    private class FakePlayer : QueueTarget<Int> {
        val keys = mutableListOf<Int>()
        override var cursor = 0
        override val count: Int get() = keys.size
        override fun keyAt(index: Int) = keys[index].toString()

        override fun insert(index: Int, items: List<Int>) {
            val wasEmpty = keys.isEmpty()
            keys.addAll(index, items)
            if (!wasEmpty && index <= cursor) cursor += items.size
        }

        override fun remove(fromIndex: Int, toIndex: Int) {
            require(fromIndex in 0..toIndex && toIndex <= keys.size)
            keys.subList(fromIndex, toIndex).clear()
            cursor = when {
                cursor >= toIndex -> cursor - (toIndex - fromIndex)
                cursor >= fromIndex -> fromIndex.coerceAtMost((keys.size - 1).coerceAtLeast(0))
                else -> cursor
            }
        }

        override fun replace(items: List<Int>, cursor: Int, positionMs: Long) {
            keys.clear()
            keys.addAll(items)
            this.cursor = cursor
        }

        val current: Int get() = keys[cursor]

        /** Paso natural al terminar una canción, con la vuelta propia de ExoPlayer. */
        fun advance(repeatAll: Boolean): Boolean {
            if (cursor + 1 < keys.size) cursor++
            else if (repeatAll && keys.isNotEmpty()) cursor = 0
            else return false
            return true
        }
    }

    private fun queue() = PlayQueue<Int> { it.toString() }

    /** Lo que suena, canción tras canción, dejando que la ventana se mantenga sola. */
    private fun listen(queue: PlayQueue<Int>, player: FakePlayer, steps: Int, repeatAll: Boolean): List<Int> {
        val heard = mutableListOf<Int>()
        repeat(steps) {
            heard += player.current
            queue.maintain(player, repeatAll)
            assertTrue("el reproductor nunca recibe la biblioteca entera", player.count <= 400)
            if (!player.advance(repeatAll)) return heard
        }
        return heard
    }

    private fun assertConsistent(queue: PlayQueue<Int>, player: FakePlayer) {
        assertTrue("ventana desalineada con la cola", queue.matches(player))
        assertTrue(player.count <= queue.size)
        if (player.count > 0) {
            assertEquals(player.current, queue.items[queue.logicalIndex(player.cursor)])
        }
    }

    @Test fun playAllPlaysTheWholeLibraryOnceInOrder() {
        val songs = (0 until 3_000).toList()
        val queue = queue()
        val player = FakePlayer()
        queue.start(songs, 0, 0L, player)

        assertEquals("la cola visible es la biblioteca entera", songs, queue.items)
        assertEquals(songs, listen(queue, player, 10_000, repeatAll = false))
    }

    @Test fun repeatAllStartsOverFromTheFirstSongNotFromThePacket() {
        val songs = (0 until 1_000).toList()
        val queue = queue()
        val player = FakePlayer()
        queue.start(songs, 0, 0L, player)

        val heard = listen(queue, player, 2_500, repeatAll = true)
        assertEquals((0 until 2_500).map { it % 1_000 }, heard)
    }

    @Test fun startingMidwayKeepsTheEarlierSongs() {
        val songs = (0 until 500).toList()
        val queue = queue()
        val player = FakePlayer()
        queue.start(songs, 300, 0L, player)

        assertEquals(300, queue.logicalIndex(player.cursor))
        assertEquals(songs, queue.items)
        assertEquals((300 until 500) + (0 until 300), listen(queue, player, 500, repeatAll = true))
    }

    @Test fun shortListsStayWholeInsideThePlayer() {
        val songs = (0 until 12).toList()
        val queue = queue()
        val player = FakePlayer()
        queue.start(songs, 5, 0L, player)

        assertEquals(songs, player.keys)
        assertEquals((5 until 35).map { it % 12 }, listen(queue, player, 30, repeatAll = true))
    }

    @Test fun nextOnTheLastLoadedSongBringsTheNextBatchRightAway() {
        val queue = queue()
        val player = FakePlayer()
        queue.start((0 until 3_000).toList(), 0, 0L, player)
        player.cursor = player.count - 1
        val before = player.keys.last()

        queue.maintain(player, repeatAll = false, force = true)

        assertTrue(player.cursor + 1 < player.count)
        assertEquals(before + 1, player.keys[player.cursor + 1])
        assertConsistent(queue, player)
    }

    @Test fun turningRepeatOffDropsTheLapThatWasLoadedAhead() {
        val songs = (0 until 1_000).toList()
        val queue = queue()
        val player = FakePlayer()
        queue.start(songs, 990, 0L, player)
        queue.maintain(player, repeatAll = true)
        assertTrue(player.keys.contains(0))

        queue.maintain(player, repeatAll = false)

        assertEquals(999, player.keys.last())
        assertEquals((990 until 1_000).toList(), listen(queue, player, 100, repeatAll = false))
    }

    @Test fun jumpingFarAwayLoadsANewWindow() {
        val queue = queue()
        val player = FakePlayer()
        queue.start((0 until 3_000).toList(), 0, 0L, player)

        assertNull(queue.moveTo(2_500, player))
        assertEquals(2_500, player.current)
        assertEquals(2_500, queue.logicalIndex(player.cursor))
        // Ya cargada (la ventana empieza 40 antes): basta con saltar dentro de ella.
        assertEquals(10, queue.moveTo(2_470, player))
        assertConsistent(queue, player)
    }

    @Test fun previousFromTheStartOfTheWindowLoadsTheSongsBefore() {
        val queue = queue()
        val player = FakePlayer()
        queue.start((0 until 3_000).toList(), 1_000, 0L, player)
        player.cursor = 0

        assertTrue(queue.loadBehind(player))
        assertEquals(960, player.current)
        assertEquals(959, player.keys[player.cursor - 1])
        assertConsistent(queue, player)

        val first = queue()
        val small = FakePlayer()
        first.start((0 until 3_000).toList(), 0, 0L, small)
        assertFalse(first.loadBehind(small))
    }

    @Test fun removingTheOnlyLoadedSongLoadsTheNextOnes() {
        val queue = queue()
        val player = FakePlayer()
        queue.start((0 until 3_000).toList(), 0, 0L, player)
        player.replace(listOf(0), 0, 0L)

        assertTrue(queue.removeAt(0, player))
        assertEquals(1, player.current)
        assertEquals(2_999, queue.size)
        assertConsistent(queue, player)
    }

    @Test fun aResumedWindowIsRecognisedInsideTheFullQueue() {
        val saved = (0 until 2_000).toList()
        val range = PlayQueue.initialWindow(saved.size, 1_200)
        val player = FakePlayer()
        player.replace(saved.subList(range.first, range.last + 1), 1_200 - range.first, 0L)

        val queue = queue()
        queue.adopt(player, listOf(queue.items, saved)) { player.keys.toList() }

        assertEquals(saved, queue.items)
        assertEquals(1_200, queue.logicalIndex(player.cursor))
        assertConsistent(queue, player)
    }

    @Test fun anUnknownQueueIsTakenAsItIs() {
        val player = FakePlayer()
        player.replace(listOf(7, 8, 9), 1, 0L)

        val queue = queue()
        queue.adopt(player, listOf(queue.items, (0 until 5).toList())) { player.keys.toList() }

        assertEquals(listOf(7, 8, 9), queue.items)
        assertEquals(1, queue.logicalIndex(player.cursor))
    }

    @Test fun reorderingKeepsTheCurrentSongAndRefillsAroundIt() {
        val queue = queue()
        val player = FakePlayer()
        queue.start((0 until 1_000).toList(), 100, 0L, player)
        val shuffled = listOf(100) + (0 until 1_000).filter { it != 100 }.shuffled(Random(3))

        queue.rebase(shuffled, 0, player)

        assertEquals(100, player.current)
        assertEquals(shuffled, queue.items)
        assertConsistent(queue, player)
        assertEquals(shuffled, listen(queue, player, 2_000, repeatAll = false))
    }

    /** Ediciones al azar de todo tipo: la ventana nunca se desalinea de la cola. */
    @Test fun randomEditsNeverBreakTheWindow() {
        val random = Random(42)
        var nextKey = 10_000
        repeat(40) { round ->
            val queue = queue()
            val player = FakePlayer()
            val size = listOf(5, 150, 191, 192, 260, 600, 1_500)[round % 7]
            queue.start((0 until size).toList(), random.nextInt(size), 0L, player)
            var repeatAll = random.nextBoolean()
            repeat(1_500) {
                if (queue.size == 0) return@repeat
                when (random.nextInt(100)) {
                    in 0 until 55 -> if (!player.advance(repeatAll)) player.cursor = 0
                    in 55 until 62 -> queue.moveTo(random.nextInt(queue.size), player)
                        ?.let { player.cursor = it }
                    in 62 until 70 -> queue.removeAt(random.nextInt(queue.size), player)
                    in 70 until 76 -> queue.insertNext(List(random.nextInt(1, 4)) { nextKey++ }, player)
                    in 76 until 82 -> queue.append(List(random.nextInt(1, 30)) { nextKey++ }, player)
                    in 82 until 88 -> if (player.cursor == 0) queue.loadBehind(player)
                    in 88 until 92 -> repeatAll = !repeatAll
                    in 92 until 96 -> if (player.count > 0) {
                        val current = player.current
                        val rest = queue.items.filterIndexed { i, _ -> i != queue.logicalIndex(player.cursor) }
                        queue.rebase(listOf(current) + rest.shuffled(random), 0, player)
                    }
                    else -> queue.maintain(player, repeatAll, force = true)
                }
                if (player.count > 0) queue.maintain(player, repeatAll)
                assertConsistent(queue, player)
            }
        }
    }
}
