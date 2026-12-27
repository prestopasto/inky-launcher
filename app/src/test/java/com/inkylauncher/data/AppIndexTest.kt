package com.inkylauncher.data

import com.inkylauncher.domain.RailResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `allows uninstall for user apps when unrestricted`() {
        assertTrue(
            AppIndex.isUninstallAllowed(
                packageName = "com.example.reader",
                ownPackageName = "com.inkylauncher",
                isSystemApp = false,
                disallowAppsControl = false,
                disallowUninstallApps = false
            )
        )
    }

    @Test
    fun `blocks uninstall for system apps own package restrictions or missing handler`() {
        assertFalse(
            AppIndex.isUninstallAllowed(
                packageName = "com.android.settings",
                ownPackageName = "com.inkylauncher",
                isSystemApp = true,
                disallowAppsControl = false,
                disallowUninstallApps = false
            )
        )
        assertFalse(
            AppIndex.isUninstallAllowed(
                packageName = "com.inkylauncher",
                ownPackageName = "com.inkylauncher",
                isSystemApp = false,
                disallowAppsControl = false,
                disallowUninstallApps = false
            )
        )
        assertFalse(
            AppIndex.isUninstallAllowed(
                packageName = "",
                ownPackageName = "com.inkylauncher",
                isSystemApp = false,
                disallowAppsControl = false,
                disallowUninstallApps = false
            )
        )
        assertFalse(
            AppIndex.isUninstallAllowed(
                packageName = "com.example.reader",
                ownPackageName = "com.inkylauncher",
                isSystemApp = false,
                disallowAppsControl = true,
                disallowUninstallApps = false
            )
        )
        assertFalse(
            AppIndex.isUninstallAllowed(
                packageName = "com.example.reader",
                ownPackageName = "com.inkylauncher",
                isSystemApp = false,
                disallowAppsControl = false,
                disallowUninstallApps = true
            )
        )
        assertFalse(
            AppIndex.isUninstallAllowed(
                packageName = "com.example.reader",
                ownPackageName = "com.inkylauncher",
                isSystemApp = false,
                disallowAppsControl = false,
                disallowUninstallApps = false,
                hasUninstallHandler = false
            )
        )
    }
}
