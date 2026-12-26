package com.liquidisland.app.modules

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DownloadProgressState(
    val key: String = "",
    val packageName: String = "",
    val appLabel: String = "",
    val title: String = "",
    val progress: Int = 0,
    val max: Int = 0,
    val indeterminate: Boolean = false
) {
    val isActive: Boolean get() = key.isNotBlank() && (indeterminate || max > 0)
    val fraction: Float
        get() = if (max > 0) (progress.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
    val percent: Int get() = (fraction * 100f).toInt().coerceIn(0, 100)
}

/**
 * Mirrors ongoing notification progress bars (Brave, Play Store, Telegram, etc.)
 * into a glowing ring around the Dynamic Island pill.
 */
object DownloadProgressManager {
    private val entries = linkedMapOf<String, DownloadProgressState>()
    private val _activeProgress = MutableStateFlow(DownloadProgressState())
    val activeProgress: StateFlow<DownloadProgressState> = _activeProgress.asStateFlow()

    @Volatile
    private var enabled = true

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
        if (!isEnabled) {
            clearAll()
        }
    }

    fun updateFromNotification(
        key: String,
        packageName: String,
        appLabel: String,
        title: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean,
        isOngoing: Boolean
    ) {
        if (!enabled) return
        val hasProgress = indeterminate || (max > 0 && progress in 0 until max)
        synchronized(entries) {
            if (isOngoing && hasProgress) {
                entries[key] = DownloadProgressState(
                    key = key,
                    packageName = packageName,
                    appLabel = appLabel.ifBlank { packageName },
                    title = title.ifBlank { "Downloading…" },
                    progress = progress.coerceAtLeast(0),
                    max = max.coerceAtLeast(0),
                    indeterminate = indeterminate
                )
            } else {
                entries.remove(key)
            }
            _activeProgress.value = entries.values.lastOrNull() ?: DownloadProgressState()
        }
    }

    fun removeByKey(key: String) {
        synchronized(entries) {
            if (entries.remove(key) != null) {
                _activeProgress.value = entries.values.lastOrNull() ?: DownloadProgressState()
            }
        }
    }

    fun clearAll() {
        synchronized(entries) {
            entries.clear()
            _activeProgress.value = DownloadProgressState()
        }
    }
}
