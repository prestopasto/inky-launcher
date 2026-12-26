package com.slatelauncher.domain

/**
 * Pure state transitions for hardware Volume Up / Down navigation.
 *
 * Rules:
 * - No focus highlight is shown on Home until a hardware key is pressed (`IDLE_FOCUS = -1`).
 * - On Home, stepping stops cleanly at the first and last pinned item.
 * - In an A–Z letter view, stepping past the end advances to the next populated letter
 *   so hardware keys can browse the entire library.
 */
object HardwareFocusController {
    const val IDLE_FOCUS = -1

    data class FocusResult(
        val activeKey: String?,
        val focusIndex: Int
    )

    fun stepHome(currentFocus: Int, itemCount: Int, delta: Int): Int {
        if (itemCount <= 0) return IDLE_FOCUS
        if (currentFocus == IDLE_FOCUS) {
            return if (delta > 0) 0 else itemCount - 1
        }
        return (currentFocus + delta).coerceIn(0, itemCount - 1)
    }

    fun stepLetter(
        currentKey: String,
        currentFocus: Int,
        populatedKeys: Set<String>,
        countForKey: (String) -> Int,
        delta: Int
    ): FocusResult {
        val currentCount = countForKey(currentKey)
        if (currentCount <= 0) return FocusResult(currentKey, IDLE_FOCUS)

        if (currentFocus == IDLE_FOCUS) {
            val initial = if (delta > 0) 0 else currentCount - 1
            return FocusResult(currentKey, initial)
        }

        val nextIdx = currentFocus + delta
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
