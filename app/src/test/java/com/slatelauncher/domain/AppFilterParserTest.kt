package com.slatelauncher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppFilterParserTest {
    private val sampleXml = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <scale factor="1.0" />
            <item component="ComponentInfo{com.amazon.kindle/com.amazon.kindle.UpgradePage}" drawable="kindle_upgrade" />
            <item component="ComponentInfo{com.amazon.kindle}" drawable="kindle" />
            <item component="ComponentInfo{com.android.chrome/.Main}" drawable="chrome" />
            <calendar component="ComponentInfo{com.google.android.calendar}" prefix="cal_day_" />
        </resources>
    """.trimIndent()

    @Test
    fun `resolves exact activity first then package fallback`() {
        val map = AppFilterParser.parseXmlText(sampleXml)
        assertEquals("kindle_upgrade", map.resolveDrawable("com.amazon.kindle", "com.amazon.kindle.UpgradePage"))
        assertEquals("kindle", map.resolveDrawable("com.amazon.kindle", "com.amazon.kindle.OtherActivity"))
    }

    @Test
    fun `normalizes shorthand leading dot activity names`() {
        val map = AppFilterParser.parseXmlText(sampleXml)
        assertEquals("chrome", map.resolveDrawable("com.android.chrome", "com.android.chrome.Main"))
        assertEquals("chrome", map.resolveDrawable("com.android.chrome", ".Main"))
    }

    @Test
    fun `resolves dynamic calendar icons by day of month`() {
        val map = AppFilterParser.parseXmlText(sampleXml)
        assertEquals("cal_day_26", map.resolveDrawable("com.google.android.calendar", "com.google.android.calendar.AllInOneActivity", dayOfMonth = 26))
        assertNull(map.resolveDrawable("com.unknown.app", "com.unknown.app.MainActivity"))
    }
}
