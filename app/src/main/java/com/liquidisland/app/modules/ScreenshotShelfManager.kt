package com.liquidisland.app.modules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.core.content.FileProvider
import com.liquidisland.app.util.BitmapSafeUtils
import com.liquidisland.app.util.PermissionUtils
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
import java.io.File
import java.io.FileOutputStream

data class ShelfScreenshot(
    val id: Long,
    val displayName: String,
    val providerUri: Uri,
    val mimeType: String,
    val thumbnail: Bitmap?,
    val addedAtMs: Long,
    val cacheFilePath: String
)

/**
 * Observes MediaStore.Images for newly created screenshots (debounced against duplicates),
 * caches downsampled thumbnails (max 192px) + FileProvider URIs for the last 4 screenshots,
 * and supports global drag-and-drop, 1-tap clipboard copy, and 1-tap share fallback.
 */
object ScreenshotShelfManager {
    private const val TAG = "ScreenshotShelf"
    private const val MAX_ITEMS = 4
    private const val THUMB_MAX_PX = 192
    private const val DEBOUNCE_MS = 750L
    private const val SHELF_DIR = "shelf"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    private val _screenshots = MutableStateFlow<List<ShelfScreenshot>>(emptyList())
    val screenshots: StateFlow<List<ShelfScreenshot>> = _screenshots.asStateFlow()

    private val _hasNewCapture = MutableStateFlow(false)
    val hasNewCapture: StateFlow<Boolean> = _hasNewCapture.asStateFlow()

    private var appContext: Context? = null
    private var observerRegistered = false
    private var observer: ContentObserver? = null
    private var scanJob: Job? = null
    private var lastObservedMediaId: Long = -1L
    private var enabled = false

    fun setEnabled(context: Context, isEnabled: Boolean) {
        appContext = context.applicationContext
        enabled = isEnabled
        if (isEnabled) {
            startObserving(context.applicationContext)
        } else {
            stopObserving()
        }
    }

    fun startObserving(context: Context) {
        appContext = context.applicationContext
        if (observerRegistered || !enabled) return
        if (!PermissionUtils.hasMediaImagesPermission(context)) {
            SafeLog.d(TAG, "Skipping MediaStore observer: READ_MEDIA_IMAGES not granted")
            return
        }

        try {
            val contentObserver = object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    super.onChange(selfChange, uri)
                    scheduleScan(isInitialSeed = false)
                }
            }
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                contentObserver
            )
            observer = contentObserver
            observerRegistered = true
            scheduleScan(isInitialSeed = true)
            SafeLog.d(TAG, "MediaStore screenshot observer registered")
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed registering MediaStore ContentObserver", t)
        }
    }

    fun stopObserving() {
        val ctx = appContext
        val obs = observer
        observer = null
        observerRegistered = false
        scanJob?.cancel()
        if (ctx != null && obs != null) {
            try {
                ctx.contentResolver.unregisterContentObserver(obs)
            } catch (_: Throwable) {
            }
        }
    }

    fun clearNewCaptureFlag() {
        _hasNewCapture.value = false
    }

    fun refreshNow(context: Context) {
        appContext = context.applicationContext
        if (!enabled || !PermissionUtils.hasMediaImagesPermission(context)) return
        scheduleScan(isInitialSeed = false)
    }

    private fun scheduleScan(isInitialSeed: Boolean) {
        scanJob?.cancel()
        scanJob = scope.launch {
            delay(if (isInitialSeed) 150L else DEBOUNCE_MS)
            val ctx = appContext ?: return@launch
            if (!PermissionUtils.hasMediaImagesPermission(ctx)) return@launch
            queryLatestScreenshots(ctx, isInitialSeed)
        }
    }

    private fun queryLatestScreenshots(context: Context, isInitialSeed: Boolean) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        try {
            val existingIds = _screenshots.value.map { it.id }.toSet()
            val discovered = mutableListOf<Triple<Long, String, String>>()

            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val pathCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

                var inspected = 0
                while (cursor.moveToNext() && inspected < 40 && discovered.size < MAX_ITEMS) {
                    inspected++
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol).orEmpty()
                    val mime = cursor.getString(mimeCol).orEmpty().ifBlank { "image/png" }
                    val relPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""

                    if (isScreenshotEntry(name, relPath, bucket)) {
                        discovered.add(Triple(id, name.ifBlank { "screenshot_$id.png" }, mime))
                    }
                }
            }

            if (discovered.isEmpty()) return

            val newestId = discovered.first().first
            if (!isInitialSeed && lastObservedMediaId != -1L && newestId != lastObservedMediaId && newestId !in existingIds) {
                _hasNewCapture.value = true
            }
            lastObservedMediaId = newestId

            val existingMap = _screenshots.value.associateBy { it.id }
            val updatedList = discovered.mapNotNull { (id, name, mime) ->
                existingMap[id] ?: cacheScreenshotItem(context, id, name, mime)
            }.take(MAX_ITEMS)

            val keepPaths = updatedList.map { it.cacheFilePath }.toSet()
            pruneUnusedCacheFiles(context, keepPaths)
            _screenshots.value = updatedList
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed querying screenshots from MediaStore", t)
        }
    }

    private fun cacheScreenshotItem(
        context: Context,
        id: Long,
        displayName: String,
        mimeType: String
    ): ShelfScreenshot? {
        val contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
        val shelfDir = File(context.cacheDir, SHELF_DIR).apply { mkdirs() }
        val ext = when {
            mimeType.contains("jpeg", ignoreCase = true) || mimeType.contains("jpg", ignoreCase = true) -> "jpg"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "png"
        }
        val destFile = File(shelfDir, "shot_$id.$ext")

        return try {
            if (!destFile.exists() || destFile.length() == 0L) {
                context.contentResolver.openInputStream(contentUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                } ?: return null
            }

            val thumbnail = decodeThumbnailSafely(destFile)
            val providerUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )

            ShelfScreenshot(
                id = id,
                displayName = displayName,
                providerUri = providerUri,
                mimeType = mimeType,
                thumbnail = thumbnail,
                addedAtMs = System.currentTimeMillis(),
                cacheFilePath = destFile.absolutePath
            )
        } catch (oom: OutOfMemoryError) {
            SafeLog.e(TAG, "OOM caching screenshot $id", oom)
            null
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed caching screenshot $id", t)
            null
        }
    }

    private fun decodeThumbnailSafely(file: File): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null

            var sampleSize = 1
            while ((w / sampleSize) > THUMB_MAX_PX * 2 || (h / sampleSize) > THUMB_MAX_PX * 2) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val scaled = BitmapSafeUtils.scaleDownSafely(decoded, THUMB_MAX_PX)
            if (scaled !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }
            scaled
        } catch (oom: OutOfMemoryError) {
            SafeLog.e(TAG, "OOM decoding screenshot thumbnail", oom)
            null
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed decoding screenshot thumbnail", t)
            null
        }
    }

    private fun pruneUnusedCacheFiles(context: Context, keepPaths: Set<String>) {
        try {
            val shelfDir = File(context.cacheDir, SHELF_DIR)
            shelfDir.listFiles()?.forEach { file ->
                if (file.absolutePath !in keepPaths) {
                    runCatching { file.delete() }
                }
            }
        } catch (_: Throwable) {
        }
    }

    internal fun isScreenshotEntry(
        displayName: String,
        relativePath: String,
        bucketName: String
    ): Boolean {
        val combined = "$displayName $relativePath $bucketName".lowercase()
        return combined.contains("screenshot") || combined.contains("screen_shot") || combined.contains("screen shot")
    }

    fun startGlobalDrag(view: View, item: ShelfScreenshot): Boolean {
        return try {
            val clip = ClipData.newUri(
                view.context.contentResolver,
                item.displayName,
                item.providerUri
            )
            val shadow = View.DragShadowBuilder(view)
            val flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
            val started = view.startDragAndDrop(clip, shadow, null, flags)
            SafeLog.d(TAG, "Global drag started=$started for ${item.displayName}")
            started
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Global drag failed; user can use Copy or Share fallback", t)
            false
        }
    }

    fun copyToClipboard(context: Context, item: ShelfScreenshot): Boolean {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            val clip = ClipData.newUri(context.contentResolver, item.displayName, item.providerUri)
            cm.setPrimaryClip(clip)
            showToastSafely(context, "Screenshot copied")
            true
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed copying screenshot URI to clipboard", t)
            false
        }
    }

    fun shareScreenshot(context: Context, item: ShelfScreenshot): Boolean {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, item.providerUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share screenshot").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed sharing screenshot", t)
            false
        }
    }

    private fun showToastSafely(context: Context, msg: String) {
        mainHandler.post {
            runCatching { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
        }
    }
}
