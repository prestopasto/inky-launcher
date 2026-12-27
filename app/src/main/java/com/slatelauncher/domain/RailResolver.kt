package com.slatelauncher.domain

/**
 * Pure 29-slot (★, ↺, A–Z, #) thumb-rail resolver.
 *
 * Keeps all glyphs at fixed visual slots for muscle memory while expanding
 * empty letters' hitboxes to their nearest populated neighbor.
 */
object RailResolver {
    const val HOME_KEY = "★"
    const val RECENT_KEY = "↺"
    const val SYMBOL_KEY = "#"

    val ALL_LETTER_KEYS: List<String> = ('A'..'Z').map { it.toString() } + SYMBOL_KEY

    fun visibleSlots(populatedKeys: Set<String>, installedOnly: Boolean): List<String> {
        val body = if (installedOnly) {
            ALL_LETTER_KEYS.filter { it in populatedKeys }
        } else {
            ALL_LETTER_KEYS
        }
        return listOf(HOME_KEY, RECENT_KEY) + body
    }

    /**
     * Resolves any touched key (including empty letters) to the nearest populated key.
     * Ties prefer the earlier key in alphabetical order.
     */
    fun resolvePopulatedKey(rawKey: String, populatedKeys: Set<String>): String {
        if (rawKey == HOME_KEY) return HOME_KEY
        if (rawKey == RECENT_KEY) return RECENT_KEY
        if (populatedKeys.isEmpty()) return HOME_KEY
        if (rawKey in populatedKeys) return rawKey

        val idx = ALL_LETTER_KEYS.indexOf(rawKey)
        if (idx < 0) return HOME_KEY

        for (dist in 1 until ALL_LETTER_KEYS.size) {
            val prevIdx = idx - dist
            if (prevIdx >= 0 && ALL_LETTER_KEYS[prevIdx] in populatedKeys) {
                return ALL_LETTER_KEYS[prevIdx]
            }
            val nextIdx = idx + dist
            if (nextIdx < ALL_LETTER_KEYS.size && ALL_LETTER_KEYS[nextIdx] in populatedKeys) {
                return ALL_LETTER_KEYS[nextIdx]
            }
        }
        return HOME_KEY
    }

    /**
     * Returns the adjacent populated key for cross-letter hardware key stepping.
     */
    fun neighborPopulated(currentKey: String, populatedKeys: Set<String>, delta: Int): String? {
        val ordered = ALL_LETTER_KEYS.filter { it in populatedKeys }
        val idx = ordered.indexOf(currentKey)
        if (idx < 0) return null
        val target = idx + delta
        return ordered.getOrNull(target)
    }
}
