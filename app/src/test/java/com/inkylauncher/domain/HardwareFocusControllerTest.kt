package com.inkylauncher.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HardwareFocusControllerTest {
    @Test
    fun `stepping crosses across letters recents and favorites seamlessly`() {
        val counts = mapOf(
            "K" to 2,
            "L" to 1,
            "M" to 3,
            RailResolver.RECENT_KEY to 2,
            RailResolver.HOME_KEY to 3
        )
        val populated = counts.keys

        // Letter to letter
        assertEquals(
            HardwareFocusController.FocusResult("L", 0),
            HardwareFocusController.stepRail("K", 1, populated, { counts[it] ?: 0 }, +1)
        )
        assertEquals(
            HardwareFocusController.FocusResult("L", 0),
            HardwareFocusController.stepRail("M", 0, populated, { counts[it] ?: 0 }, -1)
        )

        // Last letter into Recents and then Favorites
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.RECENT_KEY, 0),
            HardwareFocusController.stepRail("M", 2, populated, { counts[it] ?: 0 }, +1)
        )
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.HOME_KEY, 0),
            HardwareFocusController.stepRail(RailResolver.RECENT_KEY, 1, populated, { counts[it] ?: 0 }, +1)
        )

        // Clamps at bottom of Favorites and top of first populated letter
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.HOME_KEY, 2),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, 2, populated, { counts[it] ?: 0 }, +1)
        )
        assertEquals(
            HardwareFocusController.FocusResult("K", 0),
            HardwareFocusController.stepRail("K", 0, populated, { counts[it] ?: 0 }, -1)
        )

        // Backward from Favorites into Recents and then last letter
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.RECENT_KEY, 1),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, 0, populated, { counts[it] ?: 0 }, -1)
        )
        assertEquals(
            HardwareFocusController.FocusResult("M", 2),
            HardwareFocusController.stepRail(RailResolver.RECENT_KEY, 0, populated, { counts[it] ?: 0 }, -1)
        )
    }

    @Test
    fun `starts from idle and skips empty recents or favorites cleanly`() {
        val counts = mapOf(
            "Z" to 2,
            RailResolver.HOME_KEY to 3
        )
        val populated = counts.keys

        // Idle on Favorites: Down focuses first, Up focuses last
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.HOME_KEY, 0),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, HardwareFocusController.IDLE_FOCUS, populated, { counts[it] ?: 0 }, +1)
        )
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.HOME_KEY, 2),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, HardwareFocusController.IDLE_FOCUS, populated, { counts[it] ?: 0 }, -1)
        )

        // Empty Recents is skipped between Z and Favorites
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.HOME_KEY, 0),
            HardwareFocusController.stepRail("Z", 1, populated, { counts[it] ?: 0 }, +1)
        )
        assertEquals(
            HardwareFocusController.FocusResult("Z", 1),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, 0, populated, { counts[it] ?: 0 }, -1)
        )

        // Pressing Up from an empty Favorites view bleeds directly into the previous populated section
        val noFavorites = mapOf("Z" to 2)
        assertEquals(
            HardwareFocusController.FocusResult("Z", 1),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, HardwareFocusController.IDLE_FOCUS, noFavorites.keys, { noFavorites[it] ?: 0 }, -1)
        )
        assertEquals(
            HardwareFocusController.FocusResult(RailResolver.HOME_KEY, HardwareFocusController.IDLE_FOCUS),
            HardwareFocusController.stepRail(RailResolver.HOME_KEY, HardwareFocusController.IDLE_FOCUS, noFavorites.keys, { noFavorites[it] ?: 0 }, +1)
        )
    }
}
