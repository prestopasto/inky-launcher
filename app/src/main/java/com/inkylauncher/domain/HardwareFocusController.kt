package com.inkylauncher.domain

/**
 * Pure state transitions for hardware Volume Up / Down navigation.
 *
 * Rules:
 * - No focus highlight is shown on Home until a hardware key is pressed (`IDLE_FOCUS = -1`).
 * - Stepping past the start or end of any section (A–Z, #, ↺, ★) bleeds seamlessly
 *   into the adjacent populated section along the rail.
 */
object HardwareFocusController {
    const val IDLE_FOCUS = -1

    data class FocusResult(
        val activeKey: String,
        val focusIndex: Int
    )

    fun stepRail(
        currentKey: String,
        currentFocus: Int,
        populatedKeys: Set<String>,
        countForKey: (String) -> Int,
        delta: Int
    ): FocusResult {
        if (delta == 0) return FocusResult(currentKey, currentFocus)

        val currentCount = countForKey(currentKey)
        if (currentCount <= 0) {
            val neighbor = RailResolver.neighborPopulated(currentKey, populatedKeys, delta)
            if (neighbor != null) {
                val neighborCount = countForKey(neighbor)
                if (neighborCount > 0) {
                    val targetIdx = if (delta > 0) 0 else neighborCount - 1
                    return FocusResult(neighbor, targetIdx)
                }
            }
            return FocusResult(currentKey, IDLE_FOCUS)
        }

        if (currentFocus == IDLE_FOCUS) {
            val initial = if (delta > 0) 0 else currentCount - 1
            return FocusResult(currentKey, initial)
        }

        val clampedFocus = currentFocus.coerceIn(0, currentCount - 1)
        val nextIdx = clampedFocus + delta
        return when {
            nextIdx in 0 until currentCount -> FocusResult(currentKey, nextIdx)
            nextIdx >= currentCount -> {
                val nextKey = RailResolver.neighborPopulated(currentKey, populatedKeys, +1)
                if (nextKey != null && countForKey(nextKey) > 0) {
                    FocusResult(nextKey, 0)
                } else {
                    FocusResult(currentKey, currentCount - 1)
                }
            }
            else -> {
                val prevKey = RailResolver.neighborPopulated(currentKey, populatedKeys, -1)
                if (prevKey != null && countForKey(prevKey) > 0) {
                    FocusResult(prevKey, countForKey(prevKey) - 1)
                } else {
                    FocusResult(currentKey, 0)
                }
            }
        }
    }
}
