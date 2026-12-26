package com.liquidisland.app

import com.liquidisland.app.data.MediaPillState
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPillStateTest {

    @Test
    fun displayTitle_fallsBackWhenBlank() {
        val activeNoTitle = MediaPillState(hasMedia = true, title = "  ")
        assertEquals("Media Session", activeNoTitle.displayTitle)

        val empty = MediaPillState.EMPTY
        assertEquals("", empty.displayTitle)
    }

    @Test
    fun displayArtist_prefersArtistThenAppLabelThenPackage() {
        val withArtist = MediaPillState(
            hasMedia = true,
            artist = "Artist Name",
            appLabel = "Brave",
            packageName = "com.brave.browser"
        )
        assertEquals("Artist Name", withArtist.displayArtist)

        val withoutArtist = withArtist.copy(artist = "")
        assertEquals("Brave", withoutArtist.displayArtist)

        val onlyPackage = withoutArtist.copy(appLabel = "")
        assertEquals("com.brave.browser", onlyPackage.displayArtist)
    }
}
