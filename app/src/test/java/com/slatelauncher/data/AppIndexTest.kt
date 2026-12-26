package com.slatelauncher.data

import com.slatelauncher.domain.RailResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class AppIndexTest {
    @Test
    fun `ignores leading The when enabled`() {
        assertEquals("N", AppIndex.bucketForLabel("The New York Times", ignoreLeadingThe = true))
        assertEquals("T", AppIndex.bucketForLabel("The New York Times", ignoreLeadingThe = false))
    }

    @Test
    fun `routes digits symbols and non-latin into hash bucket`() {
        assertEquals(RailResolver.SYMBOL_KEY, AppIndex.bucketForLabel("1Password"))
        assertEquals(RailResolver.SYMBOL_KEY, AppIndex.bucketForLabel("日本語"))
        assertEquals("E", AppIndex.bucketForLabel("Éclair"))
    }
}
