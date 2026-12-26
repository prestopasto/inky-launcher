package com.slatelauncher.data

import com.slatelauncher.domain.RailResolver
import java.text.Normalizer

/**
 * Pure sorting & bucket indexing logic for installed apps.
 * Supports `#` for digits/symbols/non-Latin labels and optional leading `"The "` stripping.
 */
object AppIndex {
    fun normalizedSortKey(label: String, ignoreLeadingThe: Boolean = true): String {
        val trimmed = label.trim()
        val stripped = if (ignoreLeadingThe && trimmed.startsWith("The ", ignoreCase = true) && trimmed.length > 4) {
            trimmed.substring(4).trimStart()
        } else {
            trimmed
        }
        val decomposed = Normalizer.normalize(stripped, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
    }

    fun bucketForLabel(label: String, ignoreLeadingThe: Boolean = true): String {
        val key = normalizedSortKey(label, ignoreLeadingThe)
        val first = key.firstOrNull()?.uppercaseChar() ?: return RailResolver.SYMBOL_KEY
        return if (first in 'A'..'Z') first.toString() else RailResolver.SYMBOL_KEY
    }
}
