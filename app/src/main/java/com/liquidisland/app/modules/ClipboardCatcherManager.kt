package com.liquidisland.app.modules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the last 3 distinct copied text snippets in memory for 1-tap re-copying.
 * Gracefully handles Android 10+ background clipboard read restrictions.
 */
object ClipboardCatcherManager {
    private const val TAG = "ClipboardCatcher"
    private const val MAX_SNIPPETS = 3
    private const val MAX_SNIPPET_LENGTH = 500

    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val _snippets = MutableStateFlow<List<String>>(emptyList())
    val snippets: StateFlow<List<String>> = _snippets.asStateFlow()

    private var appContext: Context? = null
    private var clipboardManager: ClipboardManager? = null
    private var registered = false
    private var ignoreNextSelfCopy: String? = null

    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrentClipboard(appContext)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        if (enabled) {
            start(context.applicationContext)
        } else {
            stop()
        }
    }

    fun start(context: Context) {
        appContext = context.applicationContext
        if (registered) return
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            clipboardManager = cm
            cm.addPrimaryClipChangedListener(clipChangedListener)
            registered = true
            captureCurrentClipboard(context.applicationContext)
            SafeLog.d(TAG, "Clipboard catcher started")
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed registering clipboard listener", t)
        }
    }

    fun stop() {
        val cm = clipboardManager
        if (registered && cm != null) {
            try {
                cm.removePrimaryClipChangedListener(clipChangedListener)
            } catch (_: Throwable) {
            }
        }
        registered = false
    }

    /**
     * Attempts to capture the current primary clip text safely.
     */
    fun captureCurrentClipboard(context: Context? = null) {
        try {
            val ctx = context?.applicationContext ?: appContext
            val cm = clipboardManager
                ?: (ctx?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?: return
            clipboardManager = cm

            val clip = cm.primaryClip ?: return
            if (clip.itemCount <= 0) return
            val item = clip.getItemAt(0) ?: return
            val text = (if (ctx != null) item.coerceToText(ctx) else item.text)
                ?.toString()
                ?.trim()
                ?: return

            if (text.isBlank()) return
            if (text == ignoreNextSelfCopy) {
                ignoreNextSelfCopy = null
                return
            }
            pushSnippet(text)
        } catch (_: SecurityException) {
            // Expected when Android denies background clipboard reads without focus.
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Unable to read clipboard", t)
        }
    }

    internal fun pushSnippet(raw: String) {
        val clean = raw.trim().take(MAX_SNIPPET_LENGTH)
        if (clean.isEmpty()) return
        val updated = buildList {
            add(clean)
            _snippets.value.filterNot { it == clean }.forEach { add(it) }
        }.take(MAX_SNIPPETS)
        _snippets.value = updated
    }

    fun copySnippet(context: Context, text: String, showToast: Boolean = true): Boolean {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            ignoreNextSelfCopy = text
            cm.setPrimaryClip(ClipData.newPlainText("LiquidIsland", text))
            if (showToast) {
                mainHandler.post {
                    runCatching { Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show() }
                }
            }
            true
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed writing snippet to clipboard", t)
            false
        }
    }

    fun clearAll() {
        _snippets.value = emptyList()
    }
}
