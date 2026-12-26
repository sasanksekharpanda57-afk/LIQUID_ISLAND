package com.liquidisland.app

import com.liquidisland.app.data.IslandStateHolder
import com.liquidisland.app.ui.overlay.IslandMode
import com.liquidisland.app.ui.overlay.IslandTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandStateHolderTest {

    @Test
    fun keyboardFocus_allowedOnlyWhenExpandedOnNoteTabAndFocused() {
        assertFalse(IslandStateHolder.shouldAllowKeyboardFocus(IslandMode.COMPACT, IslandTab.NOTE, true, true))
        assertFalse(IslandStateHolder.shouldAllowKeyboardFocus(IslandMode.EXPANDED, IslandTab.LIVE, true, true))
        assertFalse(IslandStateHolder.shouldAllowKeyboardFocus(IslandMode.EXPANDED, IslandTab.NOTE, false, true))
        assertFalse(IslandStateHolder.shouldAllowKeyboardFocus(IslandMode.EXPANDED, IslandTab.NOTE, true, false))
        assertTrue(IslandStateHolder.shouldAllowKeyboardFocus(IslandMode.EXPANDED, IslandTab.NOTE, true, true))
        assertTrue(IslandStateHolder.shouldAllowKeyboardFocus(IslandMode.EXTENDED, IslandTab.NOTE, true, true))
    }

    @Test
    fun stateTransitions_collapseAndTabSwitchResetKeyboardFocus() {
        IslandStateHolder.setIslandMode(IslandMode.COMPACT)
        assertEquals(IslandMode.COMPACT, IslandStateHolder.islandMode.value)

        IslandStateHolder.setIslandMode(IslandMode.EXPANDED)
        IslandStateHolder.selectTab(IslandTab.NOTE)
        IslandStateHolder.setNoteInputFocused(true)
        assertTrue(IslandStateHolder.isNoteInputFocused.value)

        IslandStateHolder.selectTab(IslandTab.LIVE)
        assertFalse(IslandStateHolder.isNoteInputFocused.value)

        IslandStateHolder.selectTab(IslandTab.NOTE)
        IslandStateHolder.setNoteInputFocused(true)
        IslandStateHolder.collapse()
        assertEquals(IslandMode.COMPACT, IslandStateHolder.islandMode.value)
        assertEquals(IslandTab.LIVE, IslandStateHolder.activeTab.value)
        assertFalse(IslandStateHolder.isNoteInputFocused.value)
    }
}
