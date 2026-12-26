package com.slatelauncher.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class HardwareFocusControllerTest {
    @Test
    fun `home focus starts idle and stops cleanly at list ends`() {
        assertEquals(0, HardwareFocusController.stepHome(HardwareFocusController.IDLE_FOCUS, 6, +1))
        assertEquals(5, HardwareFocusController.stepHome(HardwareFocusController.IDLE_FOCUS, 6, -1))
        assertEquals(5, HardwareFocusController.stepHome(5, 6, +1))
        assertEquals(0, HardwareFocusController.stepHome(0, 6, -1))
    }

    @Test
    fun `letter stepping crosses into adjacent populated letters at bounds`() {
        val populated = setOf("K", "L", "M")
        val counts = mapOf("K" to 2, "L" to 1, "M" to 3)

        val forward = HardwareFocusController.stepLetter("K", 1, populated, { counts[it] ?: 0 }, +1)
        assertEquals(HardwareFocusController.FocusResult("L", 0), forward)

        val backward = HardwareFocusController.stepLetter("M", 0, populated, { counts[it] ?: 0 }, -1)
        assertEquals(HardwareFocusController.FocusResult("L", 0), backward)

        val clampedAtTop = HardwareFocusController.stepLetter("K", 0, populated, { counts[it] ?: 0 }, -1)
        assertEquals(HardwareFocusController.FocusResult("K", 0), clampedAtTop)
    }
}
