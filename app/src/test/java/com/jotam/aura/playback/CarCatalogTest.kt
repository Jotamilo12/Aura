package com.jotam.aura.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class CarCatalogTest {
    @Test fun legacyBrowserCanRequestWholeLibrary() {
        assertEquals(listOf(1, 2, 3), CarCatalog.page(listOf(1, 2, 3), 0, Int.MAX_VALUE))
    }

    @Test fun pagesHaveNoRepeatedOrMissingSongs() {
        val songs = (1..7).toList()
        val pages = (0..3).flatMap { CarCatalog.page(songs, it, 2) }
        assertEquals(songs, pages)
        assertEquals(emptyList<Int>(), CarCatalog.page(songs, 4, 2))
    }

    @Test fun oversizedPageDoesNotOverflowToFirstSongs() {
        assertEquals(emptyList<Int>(), CarCatalog.page(listOf(1, 2, 3), Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test fun voiceSearchIgnoresCaseAndAccents() {
        assertEquals(CarCatalog.searchKey("  MÚSICA de José  "), CarCatalog.searchKey("musica de jose"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidPageIsRejected() { CarCatalog.page(listOf(1), -1, 10) }
}
