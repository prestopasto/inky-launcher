package com.inkylauncher.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherModalStackTest {
    @Test
    fun `navigating from settings to widgets and add widget pops back step by step`() {
        var stack = LauncherModalStack.openRoot(LauncherModal.Settings)
        assertEquals(listOf(LauncherModal.Settings), stack)

        stack = LauncherModalStack.push(stack, LauncherModal.ManageWidgets)
        assertEquals(listOf(LauncherModal.Settings, LauncherModal.ManageWidgets), stack)

        stack = LauncherModalStack.push(stack, LauncherModal.AddWidget)
        assertEquals(
            listOf(LauncherModal.Settings, LauncherModal.ManageWidgets, LauncherModal.AddWidget),
            stack
        )

        stack = LauncherModalStack.pop(stack)
        assertEquals(listOf(LauncherModal.Settings, LauncherModal.ManageWidgets), stack)

        stack = LauncherModalStack.pop(stack)
        assertEquals(listOf(LauncherModal.Settings), stack)

        stack = LauncherModalStack.pop(stack)
        assertEquals(emptyList<LauncherModal>(), stack)
    }

    @Test
    fun `navigating from settings to favorites or icon packs pops back to settings`() {
        val settingsStack = LauncherModalStack.openRoot(LauncherModal.Settings)

        val favoritesStack = LauncherModalStack.push(settingsStack, LauncherModal.Favorites)
        assertEquals(LauncherModal.Favorites, favoritesStack.last())
        assertEquals(listOf(LauncherModal.Settings), LauncherModalStack.pop(favoritesStack))

        val iconPacksStack = LauncherModalStack.push(settingsStack, LauncherModal.IconPacks)
        assertEquals(LauncherModal.IconPacks, iconPacksStack.last())
        assertEquals(listOf(LauncherModal.Settings), LauncherModalStack.pop(iconPacksStack))
    }

    @Test
    fun `duplicate consecutive push is ignored`() {
        val stack = LauncherModalStack.push(
            LauncherModalStack.openRoot(LauncherModal.Settings),
            LauncherModal.Favorites
        )
        assertEquals(stack, LauncherModalStack.push(stack, LauncherModal.Favorites))
    }

    @Test
    fun `toggleRoot closes when sole root matches and replaces otherwise`() {
        val opened = LauncherModalStack.toggleRoot(emptyList(), LauncherModal.Settings)
        assertEquals(listOf(LauncherModal.Settings), opened)

        val closed = LauncherModalStack.toggleRoot(opened, LauncherModal.Settings)
        assertEquals(emptyList<LauncherModal>(), closed)

        val nested = LauncherModalStack.push(opened, LauncherModal.Favorites)
        assertEquals(
            listOf(LauncherModal.Settings),
            LauncherModalStack.toggleRoot(nested, LauncherModal.Settings)
        )
    }

    @Test
    fun `popping empty stack stays empty`() {
        assertEquals(emptyList<LauncherModal>(), LauncherModalStack.pop(emptyList()))
    }
}
