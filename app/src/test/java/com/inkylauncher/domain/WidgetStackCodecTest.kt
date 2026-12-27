package com.inkylauncher.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetStackCodecTest {
    @Test
    fun `weather layouts have independent stable slot ids and are opt in`() {
        val slots = listOf(
            WidgetSlot.BuiltIn(BuiltInWidgetKind.DESK_CLOCK),
            WidgetSlot.BuiltIn(BuiltInWidgetKind.NEXT_SIX_HOURS)
        )
        assertEquals(slots, WidgetStackCodec.decode("B|desk_clock\nB|next_six_hours"))
        assertEquals(slots, WidgetStackCodec.decode(WidgetStackCodec.encode(slots)))
        assertEquals(emptyList<WidgetSlot>(), WidgetStackCodec.defaultSlots().filter { it in slots })
    }

    @Test
    fun `round trips built-in and custom app widgets cleanly`() {
        val original = listOf(
            WidgetSlot.BuiltIn(BuiltInWidgetKind.TODAY),
            WidgetSlot.AppWidget(appWidgetId = 42, label = "Notion", renderMode = WidgetRenderMode.HIGH_CONTRAST),
            WidgetSlot.BuiltIn(BuiltInWidgetKind.AUDIO),
            WidgetSlot.AppWidget(appWidgetId = 77, label = "T3 | Code", renderMode = WidgetRenderMode.INVERT)
        )

        val encoded = WidgetStackCodec.encode(original)
        val decoded = WidgetStackCodec.decode(encoded)

        assertEquals(4, decoded.size)
        assertEquals(WidgetSlot.BuiltIn(BuiltInWidgetKind.TODAY), decoded[0])
        assertEquals(WidgetSlot.AppWidget(42, "Notion", WidgetRenderMode.HIGH_CONTRAST), decoded[1])
        assertEquals(WidgetSlot.BuiltIn(BuiltInWidgetKind.AUDIO), decoded[2])
        assertEquals(WidgetSlot.AppWidget(77, "T3   Code", WidgetRenderMode.INVERT), decoded[3])
    }

    @Test
    fun `null decodes to default built-in stack while blank decodes empty`() {
        assertEquals(4, WidgetStackCodec.decode(null).size)
        assertEquals(0, WidgetStackCodec.decode("").size)
    }
}
