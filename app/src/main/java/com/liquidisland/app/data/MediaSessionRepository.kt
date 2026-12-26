package com.liquidisland.app.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import com.liquidisland.app.util.BitmapSafeUtils
import com.liquidisland.app.util.MediaKeyDispatcher
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Singleton repository that monitors active MediaSessions, caches the last active session
 * in memory (Brave Browser pause/dismissal persistence fix), and dispatches crash-safe
 * media transport controls with targeted KeyEvent + 1.2s app-launch fallback.
 */
object MediaSessionRepository {
    private const val TAG = "MediaSessionRepo"
    const val PLAY_RESUME_FALLBACK_DELAY_MS = 1200L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _mediaState = MutableStateFlow(MediaPillState.EMPTY)
    val mediaState: StateFlow<MediaPillState> = _mediaState.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private var appContext: Context? = null
    private var mediaSessionManager: MediaSessionManager? = null
    private var listenerComponent: ComponentName? = null

    private val trackedControllers = mutableMapOf<MediaSession.Token, MediaController>()
    private val controllerCallbacks = mutableMapOf<MediaSession.Token, MediaController.Callback>()

    /** Cached reference to the last active MediaController & token for pinned sessions. */
    private var cachedController: MediaController? = null
    private var cachedToken: MediaSession.Token? = null
    private var lastArtSignature: String? = null

    private var paletteJob: Job? = null
    private var playFallbackJob: Job? = null
    private var activePlayAttemptId: Long = 0L
    private var manuallyDismissedPackage: String? = null

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        try {
            handleActiveSessionsChanged(controllers.orEmpty())
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Error in OnActiveSessionsChangedListener", t)
        }
    }

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun onListenerConnected(context: Context, componentName: ComponentName) {
        init(context)
        listenerComponent = componentName
        _listenerConnected.value = true
        try {
            val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            mediaSessionManager = manager
            if (manager != null) {
                try {
                    manager.removeOnActiveSessionsChangedListener(activeSessionsListener)
                } catch (_: Throwable) {
                }
                manager.addOnActiveSessionsChangedListener(activeSessionsListener, componentName, mainHandler)
                val initial = manager.getActiveSessions(componentName).orEmpty()
                handleActiveSessionsChanged(initial)
            }
        } catch (se: SecurityException) {
            SafeLog.w(TAG, "Missing notification listener permission for MediaSessionManager", se)
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed attaching MediaSessionManager listener", t)
        }
    }

    fun onListenerDisconnected() {
        _listenerConnected.value = false
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error removing active sessions listener", t)
        }
        clearTrackedControllersOnly()
        // Keep the cached media state pinned safely so controls remain visible.
        val current = _mediaState.value
        if (current.hasMedia) {
            _mediaState.value = current.copy(
                isPlaying = false,
                isPinnedFromCache = true,
                statusHint = "Pinned (listener disconnected)"
            )
        }
    }

    /**
     * Secondary reliable discovery path from NotificationListenerService.onNotificationPosted.
     */
    fun onMediaNotificationToken(context: Context, token: MediaSession.Token?, packageName: String) {
        init(context)
        if (token == null) return
        try {
            val controller = MediaController(context.applicationContext, token)
            registerController(controller)
            if (shouldAdoptController(controller)) {
                updateFromController(controller, isPinned = false)
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed wrapping notification MediaSession.Token for $packageName", t)
        }
    }

    /**
     * Called when a notification is removed. CRITICAL BRAVE FIX:
     * If the removed notification belonged to our cached media package, DO NOT clear the pill.
     * Instead mark it pinned from cache so Play/Pause/Next/Prev stay accessible.
     */
    fun onNotificationRemoved(packageName: String) {
        val current = _mediaState.value
        if (!current.hasMedia || current.packageName != packageName) return

        // Check if an active controller for this package still exists.
        val stillActive = trackedControllers.values.any { controller ->
            runCatching { controller.packageName == packageName }.getOrDefault(false)
        }
        if (!stillActive) {
            pinCurrentSessionAsCached("Pinned • Tap play to resume")
        } else {
            refreshActiveSessions()
        }
    }

    fun refreshActiveSessions() {
        val component = listenerComponent ?: return
        val manager = mediaSessionManager ?: return
        try {
            val controllers = manager.getActiveSessions(component).orEmpty()
            handleActiveSessionsChanged(controllers)
        } catch (se: SecurityException) {
            SafeLog.w(TAG, "Cannot refresh active sessions: permission revoked", se)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed refreshing active sessions", t)
        }
    }

    private fun handleActiveSessionsChanged(controllers: List<MediaController>) {
        val incomingTokens = controllers.mapNotNull { runCatching { it.sessionToken }.getOrNull() }.toSet()

        // Unregister callbacks for sessions that disappeared.
        val removedTokens = trackedControllers.keys.filter { it !in incomingTokens }
        for (token in removedTokens) {
            unregisterController(token)
        }

        // Register callbacks for newly discovered sessions.
        for (controller in controllers) {
            registerController(controller)
        }

        if (controllers.isEmpty()) {
            // CRITICAL BRAVE FIX: Keep last active media session pinned in memory.
            if (_mediaState.value.hasMedia) {
                pinCurrentSessionAsCached("Pinned • Tap play to resume")
            }
            return
        }

        val currentPkg = _mediaState.value.packageName
        val playingController = controllers.firstOrNull { isControllerPlaying(it) }
        val samePackageController = if (currentPkg.isNotBlank()) {
            controllers.firstOrNull { runCatching { it.packageName == currentPkg }.getOrDefault(false) }
        } else {
            null
        }
        val selected = playingController
            ?: samePackageController
            ?: controllers.firstOrNull { hasUsefulMetadata(it) }

        if (selected != null) {
            val selectedPkg = runCatching { selected.packageName }.getOrDefault("")
            if (selectedPkg == manuallyDismissedPackage && !isControllerPlaying(selected)) {
                return
            }
            if (isControllerPlaying(selected)) {
                manuallyDismissedPackage = null
            }
            updateFromController(selected, isPinned = false)
        } else if (_mediaState.value.hasMedia) {
            pinCurrentSessionAsCached("Pinned • Tap play to resume")
        }
    }

    private fun registerController(controller: MediaController) {
        val token = runCatching { controller.sessionToken }.getOrNull() ?: return
        if (trackedControllers.containsKey(token)) return

        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                try {
                    handleControllerUpdated(controller)
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Error handling playback state change", t)
                }
            }

            override fun onMetadataChanged(metadata: MediaMetadata?) {
                try {
                    handleControllerUpdated(controller)
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Error handling metadata change", t)
                }
            }

            override fun onSessionDestroyed() {
                try {
                    val pkg = runCatching { controller.packageName }.getOrDefault("")
                    SafeLog.d(TAG, "MediaSession destroyed for $pkg")
                    unregisterController(token)
                    if (_mediaState.value.packageName == pkg && _mediaState.value.hasMedia) {
                        pinCurrentSessionAsCached("Pinned • Tap play to resume")
                    }
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Error handling session destroyed", t)
                }
            }
        }

        try {
            controller.registerCallback(callback, mainHandler)
            trackedControllers[token] = controller
            controllerCallbacks[token] = callback
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed registering MediaController.Callback", t)
        }
    }

    private fun unregisterController(token: MediaSession.Token) {
        val controller = trackedControllers.remove(token)
        val callback = controllerCallbacks.remove(token)
        if (controller != null && callback != null) {
            try {
                controller.unregisterCallback(callback)
            } catch (_: Throwable) {
                // Controller may already be dead.
            }
        }
    }

    private fun clearTrackedControllersOnly() {
        val tokens = trackedControllers.keys.toList()
        tokens.forEach { unregisterController(it) }
    }

    private fun handleControllerUpdated(controller: MediaController) {
        if (shouldAdoptController(controller)) {
            updateFromController(controller, isPinned = false)
        }
    }

    private fun shouldAdoptController(controller: MediaController): Boolean {
        val current = _mediaState.value
        val pkg = runCatching { controller.packageName }.getOrDefault("")
        if (pkg.isBlank()) return false

        val playing = isControllerPlaying(controller)
        if (playing) {
            manuallyDismissedPackage = null
            return true
        }
        if (pkg == manuallyDismissedPackage) return false
        if (!current.hasMedia) return hasUsefulMetadata(controller)
        if (current.packageName == pkg) return true
        // Prefer keeping a live playing session or currently pinned session unless it has real metadata.
        if (current.isPlaying) return false
        return hasUsefulMetadata(controller)
    }

    private fun updateFromController(controller: MediaController, isPinned: Boolean) {
        val pkg = runCatching { controller.packageName }.getOrDefault("")
        if (pkg.isBlank()) return

        val token = runCatching { controller.sessionToken }.getOrNull()
        val metadata = runCatching { controller.metadata }.getOrNull()
        val playbackStateObj = runCatching { controller.playbackState }.getOrNull()
        val stateCode = playbackStateObj?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING

        val previous = _mediaState.value
        val rawTitle = metadata?.let {
            it.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: it.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        }?.trim().orEmpty()

        val rawArtist = metadata?.let {
            it.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: it.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: it.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: it.getString(MediaMetadata.METADATA_KEY_AUTHOR)
        }?.trim().orEmpty()

        val keepPreviousMetadata = previous.hasMedia && previous.packageName == pkg
        val effectiveTitle = rawTitle.ifBlank { if (keepPreviousMetadata) previous.title else "" }
        val effectiveArtist = rawArtist.ifBlank { if (keepPreviousMetadata) previous.artist else "" }
        val effectiveAppLabel = resolveAppLabel(pkg).ifBlank {
            if (keepPreviousMetadata) previous.appLabel else pkg
        }

        // Preserve cached session token & controller so Brave resume stays targeted.
        cachedController = controller
        cachedToken = token ?: cachedToken

        // Extract raw album art safely (never hold onto full-size bitmaps).
        val rawBitmap = metadata?.let { meta ->
            runCatching {
                meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            }.getOrNull()
        }

        val artSignature = buildString {
            append(pkg).append('|').append(effectiveTitle).append('|').append(effectiveArtist)
            if (rawBitmap != null && !runCatching { rawBitmap.isRecycled }.getOrDefault(true)) {
                append('|').append(rawBitmap.width).append('x').append(rawBitmap.height)
                append('|').append(rawBitmap.generationId)
            }
        }

        val isResumingNow = if (isPlaying) {
            cancelPlayFallback()
            false
        } else {
            previous.isResuming
        }

        val shouldPin = isPinned || (!isPlaying && previous.hasMedia && previous.packageName == pkg && stateCode == PlaybackState.STATE_STOPPED)
        val statusHint = when {
            isPlaying -> null
            shouldPin -> "Pinned • Tap play to resume"
            stateCode == PlaybackState.STATE_PAUSED -> "Paused"
            else -> null
        }

        val baseBitmap = if (keepPreviousMetadata) previous.albumArt else null
        val baseColor = if (keepPreviousMetadata) previous.dominantColorArgb else BitmapSafeUtils.DEFAULT_GLOW_COLOR

        _mediaState.value = MediaPillState(
            hasMedia = effectiveTitle.isNotBlank() || rawBitmap != null || (keepPreviousMetadata && previous.hasMedia) || isPlaying,
            title = effectiveTitle,
            artist = effectiveArtist,
            packageName = pkg,
            appLabel = effectiveAppLabel,
            albumArt = baseBitmap,
            dominantColorArgb = baseColor,
            playbackState = stateCode,
            isPlaying = isPlaying,
            isPinnedFromCache = shouldPin,
            controllerToken = cachedToken,
            isResuming = isResumingNow,
            statusHint = statusHint,
            lastUpdatedMs = System.currentTimeMillis()
        )

        if (rawBitmap != null && artSignature != lastArtSignature) {
            lastArtSignature = artSignature
            processAlbumArtAsync(rawBitmap, pkg, effectiveTitle)
        } else if (!keepPreviousMetadata && rawBitmap == null) {
            lastArtSignature = artSignature
            _mediaState.value = _mediaState.value.copy(
                albumArt = null,
                dominantColorArgb = BitmapSafeUtils.DEFAULT_GLOW_COLOR
            )
        }
    }

    private fun processAlbumArtAsync(rawBitmap: Bitmap, expectedPkg: String, expectedTitle: String) {
        paletteJob?.cancel()
        paletteJob = scope.launch(Dispatchers.Default) {
            val scaled = BitmapSafeUtils.scaleDownSafely(
                source = rawBitmap,
                maxDimension = BitmapSafeUtils.MAX_ALBUM_ART_DIMENSION
            ) ?: return@launch

            val glowColor = BitmapSafeUtils.extractDominantGlowColor(
                bitmap = scaled,
                fallbackColor = BitmapSafeUtils.DEFAULT_GLOW_COLOR
            )

            launch(Dispatchers.Main.immediate) {
                val current = _mediaState.value
                if (current.packageName == expectedPkg && current.title == expectedTitle) {
                    _mediaState.value = current.copy(
                        albumArt = scaled,
                        dominantColorArgb = glowColor
                    )
                }
            }
        }
    }

    private fun pinCurrentSessionAsCached(hint: String) {
        val current = _mediaState.value
        if (!current.hasMedia) return
        _mediaState.value = current.copy(
            isPlaying = false,
            isPinnedFromCache = true,
            playbackState = PlaybackState.STATE_PAUSED,
            statusHint = hint
        )
    }

    /**
     * Play/Pause action with Brave Browser resilience:
     * - If playing -> pause safely.
     * - If paused / cached / dismissed -> dispatch KEYCODE_MEDIA_PLAY directly to that package;
     *   if playback does not resume within 1.2 seconds, gracefully launch the app's main intent.
     */
    fun onPlayPauseClicked(context: Context) {
        init(context)
        val current = _mediaState.value
        if (!current.hasMedia || current.packageName.isBlank()) return

        if (current.isPlaying) {
            onPauseClicked(context)
        } else {
            onPlayClicked(context)
        }
    }

    fun onPlayClicked(context: Context) {
        init(context)
        val current = _mediaState.value
        val pkg = current.packageName
        if (pkg.isBlank()) return

        val liveController = findBestControllerForPackage(pkg)
        val controllerToUse = liveController ?: buildControllerFromCachedToken(context, pkg)

        // Cancel any previous resume watchdog and start a fresh attempt.
        cancelPlayFallback()
        val attemptId = ++activePlayAttemptId

        _mediaState.value = current.copy(
            isResuming = true,
            statusHint = if (current.isPinnedFromCache) "Resuming $pkg…" else "Starting playback…"
        )

        var invoked = false

        // Critical flow for cached/dismissed sessions: dispatch KEYCODE_MEDIA_PLAY directly to package first.
        if (current.isPinnedFromCache || liveController == null) {
            invoked = MediaKeyDispatcher.dispatchMediaKeyToPackage(
                context = context,
                packageName = pkg,
                keyCode = KeyEvent.KEYCODE_MEDIA_PLAY,
                controller = controllerToUse
            )
            // Also nudge cached MediaController transportControls inside try/catch if still attached.
            if (controllerToUse != null) {
                try {
                    controllerToUse.transportControls.play()
                    invoked = true
                } catch (t: Throwable) {
                    SafeLog.w(TAG, "Cached transportControls.play() failed for $pkg", t)
                }
            }
        } else {
            // Live controller exists: try transportControls first, fall back to KeyEvent if it throws.
            try {
                liveController.transportControls.play()
                invoked = true
            } catch (t: Throwable) {
                SafeLog.w(TAG, "Live transportControls.play() failed for $pkg, dispatching KeyEvent", t)
                invoked = MediaKeyDispatcher.dispatchMediaKeyToPackage(
                    context = context,
                    packageName = pkg,
                    keyCode = KeyEvent.KEYCODE_MEDIA_PLAY,
                    controller = liveController
                )
            }
        }

        SafeLog.d(TAG, "Play triggered for $pkg (pinned=${current.isPinnedFromCache}, invoked=$invoked)")

        // 1.2-second watchdog: if playback has not resumed, gracefully launch the app's main intent.
        playFallbackJob = scope.launch {
            delay(PLAY_RESUME_FALLBACK_DELAY_MS)
            if (attemptId != activePlayAttemptId) return@launch

            val latest = _mediaState.value
            if (!latest.isPlaying && latest.packageName == pkg) {
                SafeLog.d(TAG, "Playback did not resume within 1.2s for $pkg — launching app intent")
                val launched = MediaKeyDispatcher.launchAppMainIntent(context, pkg)
                _mediaState.value = latest.copy(
                    isResuming = false,
                    statusHint = if (launched) "Opened ${latest.appLabel.ifBlank { "app" }}" else "Tap to open app"
                )
            } else {
                _mediaState.value = latest.copy(isResuming = false)
            }
        }
    }

    fun onPauseClicked(context: Context) {
        init(context)
        val current = _mediaState.value
        val pkg = current.packageName
        if (pkg.isBlank()) return

        cancelPlayFallback()
        val controller = findBestControllerForPackage(pkg) ?: buildControllerFromCachedToken(context, pkg)
        var pausedViaController = false

        if (controller != null) {
            try {
                controller.transportControls.pause()
                pausedViaController = true
            } catch (t: Throwable) {
                SafeLog.w(TAG, "transportControls.pause() failed for $pkg", t)
            }
        }

        if (!pausedViaController) {
            MediaKeyDispatcher.dispatchMediaKeyToPackage(
                context = context,
                packageName = pkg,
                keyCode = KeyEvent.KEYCODE_MEDIA_PAUSE,
                controller = controller
            )
        }
    }

    fun onNextClicked(context: Context) {
        init(context)
        dispatchTransportOrKey(context, KeyEvent.KEYCODE_MEDIA_NEXT) { controls ->
            controls.skipToNext()
        }
    }

    fun onPreviousClicked(context: Context) {
        init(context)
        dispatchTransportOrKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS) { controls ->
            controls.skipToPrevious()
        }
    }

    fun openActiveApp(context: Context) {
        val pkg = _mediaState.value.packageName
        if (pkg.isBlank()) return
        MediaKeyDispatcher.launchAppMainIntent(context, pkg)
    }

    /**
     * Allows the user to manually unpin a cached media session from the extended card.
     */
    fun unpinCachedMedia() {
        cancelPlayFallback()
        val pkg = _mediaState.value.packageName
        if (pkg.isNotBlank()) {
            manuallyDismissedPackage = pkg
        }
        lastArtSignature = null
        cachedController = null
        cachedToken = null
        _mediaState.value = MediaPillState.EMPTY
    }

    private fun dispatchTransportOrKey(
        context: Context,
        keyCode: Int,
        action: (MediaController.TransportControls) -> Unit
    ) {
        val current = _mediaState.value
        val pkg = current.packageName
        if (pkg.isBlank()) return

        val controller = findBestControllerForPackage(pkg) ?: buildControllerFromCachedToken(context, pkg)
        var handled = false
        if (controller != null) {
            try {
                action(controller.transportControls)
                handled = true
            } catch (t: Throwable) {
                SafeLog.w(TAG, "TransportControl failed for keyCode=$keyCode on $pkg", t)
            }
        }
        if (!handled) {
            MediaKeyDispatcher.dispatchMediaKeyToPackage(
                context = context,
                packageName = pkg,
                keyCode = keyCode,
                controller = controller
            )
        }
    }

    private fun findBestControllerForPackage(packageName: String): MediaController? {
        return trackedControllers.values.firstOrNull { controller ->
            runCatching { controller.packageName == packageName }.getOrDefault(false)
        }
    }

    private fun buildControllerFromCachedToken(context: Context, packageName: String): MediaController? {
        val cached = cachedController
        if (cached != null && runCatching { cached.packageName == packageName }.getOrDefault(false)) {
            return cached
        }
        val token = cachedToken ?: return null
        return try {
            val rebuilt = MediaController(context.applicationContext, token)
            if (runCatching { rebuilt.packageName == packageName }.getOrDefault(false)) {
                cachedController = rebuilt
                rebuilt
            } else {
                null
            }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed rebuilding MediaController from cached token", t)
            null
        }
    }

    private fun isControllerPlaying(controller: MediaController): Boolean {
        return runCatching {
            controller.playbackState?.state == PlaybackState.STATE_PLAYING
        }.getOrDefault(false)
    }

    private fun hasUsefulMetadata(controller: MediaController): Boolean {
        return runCatching {
            val meta = controller.metadata ?: return@runCatching false
            !meta.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() ||
                !meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).isNullOrBlank() ||
                meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) != null ||
                meta.getBitmap(MediaMetadata.METADATA_KEY_ART) != null
        }.getOrDefault(false)
    }

    private fun resolveAppLabel(packageName: String): String {
        val ctx = appContext ?: return packageName
        return try {
            val appInfo = ctx.packageManager.getApplicationInfo(packageName, 0)
            ctx.packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Throwable) {
            packageName.substringAfterLast('.')
                .replaceFirstChar { it.uppercase() }
        }
    }

    private fun cancelPlayFallback() {
        activePlayAttemptId++
        playFallbackJob?.cancel()
        playFallbackJob = null
    }
}
