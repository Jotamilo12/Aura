package com.jotam.aura.ui

import com.jotam.aura.data.Album
import com.jotam.aura.data.AlbumSort
import com.jotam.aura.data.Artist
import com.jotam.aura.data.ArtistSort
import com.jotam.aura.data.Song
import com.jotam.aura.data.SongSort

/**
 * Las claves (titleKey, artistKey…) vienen ya normalizadas y guardadas en la propia
 * canción. Antes se normalizaban aquí dentro, y como el comparador se ejecuta en cada
 * comparación, ordenar la biblioteca entera limpiaba de acentos el mismo título unas
 * veinte veces: la lista tardaba segundos en aparecer y la app parecía colgada.
 */
fun List<Song>.applySort(sort: SongSort, ascending: Boolean): List<Song> {
    val comparator = when (sort) {
        SongSort.TITLE -> compareBy<Song> { it.titleKey }
        SongSort.ARTIST -> compareBy({ it.artistKey }, { it.titleKey })
        SongSort.ALBUM -> compareBy({ it.albumKey }, { it.trackNumber }, { it.titleKey })
        // Las que no traen género se agrupan al final, no mezcladas con la letra A.
        SongSort.GENRE -> compareBy(
            { it.genreKey.ifEmpty { "￿" } },
            { it.artistKey },
            { it.titleKey },
        )
        SongSort.DURATION -> compareBy { it.durationMs }
        SongSort.DATE_ADDED -> compareBy { it.dateAddedSeconds }
    }
    return sortedWith(if (ascending) comparator else comparator.reversed())
}

fun List<Album>.applySort(sort: AlbumSort, ascending: Boolean): List<Album> {
    val comparator = when (sort) {
        AlbumSort.TITLE -> compareBy<Album> { it.titleKey }
        AlbumSort.ARTIST -> compareBy({ it.artistKey }, { it.titleKey })
        AlbumSort.YEAR -> compareBy { it.year }
        AlbumSort.SONG_COUNT -> compareBy { it.songCount }
    }
    return sortedWith(if (ascending) comparator else comparator.reversed())
}

fun List<Artist>.applySort(sort: ArtistSort, ascending: Boolean): List<Artist> {
    val comparator = when (sort) {
        ArtistSort.NAME -> compareBy<Artist> { it.nameKey }
        ArtistSort.SONG_COUNT -> compareBy { it.songCount }
        ArtistSort.ALBUM_COUNT -> compareBy { it.albumCount }
    }
    return sortedWith(if (ascending) comparator else comparator.reversed())
}
