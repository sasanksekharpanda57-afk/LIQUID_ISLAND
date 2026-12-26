package com.liquidisland.app

import com.liquidisland.app.data.ModuleSettings
import com.liquidisland.app.data.ReminderRepository
import com.liquidisland.app.modules.ClipboardCatcherManager
import com.liquidisland.app.modules.DownloadProgressState
import com.liquidisland.app.modules.ScreenshotShelfManager
import com.liquidisland.app.modules.TimerState
import com.liquidisland.app.ui.overlay.IslandTab
import com.liquidisland.app.ui.overlay.buildEnabledTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2ModulesTest {

    @Test
    fun isScreenshotEntry_detectsScreenshotNamesAndFolders() {
        assertTrue(ScreenshotShelfManager.isScreenshotEntry("Screenshot_20261226.png", "Pictures/Screenshots/", "Screenshots"))
        assertTrue(ScreenshotShelfManager.isScreenshotEntry("img_001.jpg", "DCIM/Screen Shot/", "Camera"))
        assertFalse(ScreenshotShelfManager.isScreenshotEntry("IMG_20261226.jpg", "DCIM/Camera/", "Camera"))
    }

    @Test
    fun clipboardCatcher_keepsLastThreeDistinctSnippets() {
        ClipboardCatcherManager.clearAll()
        ClipboardCatcherManager.pushSnippet("first")
        ClipboardCatcherManager.pushSnippet("second")
        ClipboardCatcherManager.pushSnippet("third")
        ClipboardCatcherManager.pushSnippet("fourth")
        ClipboardCatcherManager.pushSnippet("second")
        assertEquals(listOf("second", "fourth", "third"), ClipboardCatcherManager.snippets.value)
        ClipboardCatcherManager.clearAll()
    }

    @Test
    fun reminderCodec_handlesBlankAndCorruptJsonSafely() {
        assertTrue(ReminderRepository.decode(null).isEmpty())
        assertTrue(ReminderRepository.decode("").isEmpty())
        assertTrue(ReminderRepository.decode("not valid json").isEmpty())
    }

    @Test
    fun buildEnabledTabs_respectsIndividualToggles() {
        val onlyLive = ModuleSettings(
            screenshotShelfEnabled = false,
            clipboardCatcherEnabled = false,
            essentialBridgeEnabled = false,
            appDockEnabled = false,
            upiLauncherEnabled = false,
            flashlightCardEnabled = false,
            timerEnabled = false
        )
        assertEquals(listOf(IslandTab.LIVE), buildEnabledTabs(onlyLive))

        val allOn = ModuleSettings()
        assertEquals(
            listOf(IslandTab.LIVE, IslandTab.SHELF, IslandTab.APPS, IslandTab.QUICK, IslandTab.NOTE),
            buildEnabledTabs(allOn)
        )
    }

    @Test
    fun progressAndTimerFormatting_workCleanly() {
        val download = DownloadProgressState(key = "k1", progress = 45, max = 100)
        assertTrue(download.isActive)
        assertEquals(45, download.percent)

        val timer = TimerState(isActive = true, totalSeconds = 90, remainingSeconds = 65)
        assertEquals("01:05", timer.formattedTime)
        assertEquals(65f / 90f, timer.fraction, 0.001f)
    }
}
