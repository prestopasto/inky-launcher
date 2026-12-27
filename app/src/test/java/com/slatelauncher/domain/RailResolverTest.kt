package com.slatelauncher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RailResolverTest {
    private val populated = setOf("A", "C", "K", "P", "R", "S", "#")

    @Test
    fun `empty letters expand to nearest populated neighbor`() {
        assertEquals("A", RailResolver.resolvePopulatedKey("B", populated))
        assertEquals("P", RailResolver.resolvePopulatedKey("Q", populated))
        assertEquals("K", RailResolver.resolvePopulatedKey("J", populated))
        assertEquals("#", RailResolver.resolvePopulatedKey("Z", populated))
    }

    @Test
    fun `populated keys home and recent resolve to themselves`() {
        assertEquals(RailResolver.HOME_KEY, RailResolver.resolvePopulatedKey(RailResolver.HOME_KEY, populated))
        assertEquals(RailResolver.RECENT_KEY, RailResolver.resolvePopulatedKey(RailResolver.RECENT_KEY, populated))
        assertEquals("K", RailResolver.resolvePopulatedKey("K", populated))
        assertEquals("#", RailResolver.resolvePopulatedKey("#", populated))
    }

    @Test
    fun `neighbor populated steps across gaps cleanly`() {
        assertEquals("P", RailResolver.neighborPopulated("K", populated, +1))
        assertEquals("C", RailResolver.neighborPopulated("K", populated, -1))
        assertNull(RailResolver.neighborPopulated("A", populated, -1))
        assertNull(RailResolver.neighborPopulated("#", populated, +1))
    }

    @Test
    fun `visible slots put recent above favorites at the bottom`() {
        val full = RailResolver.visibleSlots(populated, installedOnly = false)
        assertEquals(29, full.size)
        assertEquals("A", full.first())
        assertEquals(RailResolver.RECENT_KEY, full[full.lastIndex - 1])
        assertEquals(RailResolver.HOME_KEY, full.last())

        val compact = RailResolver.visibleSlots(populated, installedOnly = true)
        assertEquals(9, compact.size)
        assertEquals(RailResolver.HOME_KEY, compact.last())
    }

    @Test
    fun `weighted fraction mapping hits top letters and larger bottom buttons accurately`() {
        val full = RailResolver.visibleSlots(populated, installedOnly = false)
        assertEquals("A", RailResolver.slotAtFraction(full, 0.0f))
        assertEquals(RailResolver.HOME_KEY, RailResolver.slotAtFraction(full, 1.0f))
        assertEquals(RailResolver.HOME_KEY, RailResolver.slotAtFraction(full, 0.96f))
        assertEquals(RailResolver.RECENT_KEY, RailResolver.slotAtFraction(full, 0.89f))
    }
}
