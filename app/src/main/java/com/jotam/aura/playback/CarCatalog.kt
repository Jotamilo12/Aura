package com.jotam.aura.playback

import java.text.Normalizer
import java.util.Locale

/** Operaciones del catálogo independientes del teléfono y del tipo de mando. */
internal object CarCatalog {
    fun <T> page(items: List<T>, page: Int, pageSize: Int): List<T> {
        require(page >= 0 && pageSize > 0)
        // Los navegadores antiguos pueden pedir Int.MAX_VALUE: evitar desbordamientos.
        val start = (page.toLong() * pageSize).coerceAtMost(items.size.toLong()).toInt()
        val end = (start.toLong() + pageSize).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(start, end)
    }

    fun searchKey(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).trim()
}
