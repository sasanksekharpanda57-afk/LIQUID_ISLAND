package com.liquidisland.app.data

import android.graphics.Bitmap
import android.media.session.MediaSession
import android.media.session.PlaybackState
import com.liquidisland.app.util.BitmapSafeUtils

/**
 * Immutable UI state representing the live or cached-pinned media session inside the island.
 */
data class MediaPillState(
    val hasMedia: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val appLabel: String = "",
    val albumArt: Bitmap? = null,
    val dominantColorArgb: Int = BitmapSafeUtils.DEFAULT_GLOW_COLOR,
    val playbackState: Int = PlaybackState.STATE_NONE,
    val isPlaying: Boolean = false,
    /**
     * True when the original MediaSession/notification vanished (e.g., Brave Browser
     * dismissing its media notification shortly after pausing) and the pill is pinned from cache.
     */
    val isPinnedFromCache: Boolean = false,
    val controllerToken: MediaSession.Token? = null,
    val isResuming: Boolean = false,
    val statusHint: String? = null,
    val lastUpdatedMs: Long = 0L
) {
    val displayTitle: String
        get() = title.ifBlank { if (hasMedia) "Media Session" else "" }

    val displayArtist: String
        get() = artist.ifBlank { appLabel.ifBlank { packageName } }

    companion object {
        val EMPTY = MediaPillState()
    }
}
