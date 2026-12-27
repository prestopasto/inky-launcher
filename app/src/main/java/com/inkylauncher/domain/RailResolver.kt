package com.inkylauncher.domain

/**
 * Pure 29-slot (A–Z, #, ↺, ★) thumb-rail resolver.
 *
 * Places ↺ (Recent) and ★ (Favorites) at the very bottom of the rail as larger thumb targets
 * (~2.2x taller than letter slots) while keeping A–Z, # above with expanded empty-letter hitboxes.
 */
object RailResolver {
    const val HOME_KEY = "★"
    const val RECENT_KEY = "↺"
    const val SYMBOL_KEY = "#"

    const val SPECIAL_SLOT_WEIGHT = 2.2f
    const val LETTER_SLOT_WEIGHT = 1.0f

    val ALL_LETTER_KEYS: List<String> = ('A'..'Z').map { it.toString() } + SYMBOL_KEY
    val ALL_RAIL_KEYS: List<String> = ALL_LETTER_KEYS + listOf(RECENT_KEY, HOME_KEY)

    fun visibleSlots(populatedKeys: Set<String>, installedOnly: Boolean): List<String> {
        val body = if (installedOnly) {
            ALL_LETTER_KEYS.filter { it in populatedKeys }
        } else {
            ALL_LETTER_KEYS
        }
        return body + listOf(RECENT_KEY, HOME_KEY)
    }

    fun slotWeight(slot: String): Float =
        if (slot == HOME_KEY || slot == RECENT_KEY) SPECIAL_SLOT_WEIGHT else LETTER_SLOT_WEIGHT

    /**
     * Maps a normalized vertical position [fraction] in [0f, 1f] to the exact visual slot,
     * accounting for the larger weights of ↺ and ★ at the bottom.
     */
    fun slotAtFraction(slots: List<String>, fraction: Float): String {
        if (slots.isEmpty()) return HOME_KEY
        val totalWeight = slots.sumOf { slotWeight(it).toDouble() }.toFloat().coerceAtLeast(1f)
        val target = fraction.coerceIn(0f, 1f) * totalWeight
        var acc = 0f
        for (slot in slots) {
            acc += slotWeight(slot)
            if (target <= acc) return slot
        }
        return slots.last()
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
     * Returns the adjacent populated rail key (across A–Z, #, ↺, ★) for hardware key stepping.
     * Works even when [currentKey] itself is currently empty.
     */
    fun neighborPopulated(currentKey: String, populatedKeys: Set<String>, delta: Int): String? {
        if (delta == 0) return null
        val currentIdx = ALL_RAIL_KEYS.indexOf(currentKey)
        if (currentIdx < 0) return null
        return if (delta > 0) {
            ALL_RAIL_KEYS.subList(currentIdx + 1, ALL_RAIL_KEYS.size).firstOrNull { it in populatedKeys }
        } else {
            ALL_RAIL_KEYS.subList(0, currentIdx).lastOrNull { it in populatedKeys }
        }
    }
}
