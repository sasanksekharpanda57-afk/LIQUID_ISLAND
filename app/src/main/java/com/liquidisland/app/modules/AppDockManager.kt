package com.liquidisland.app.modules

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import com.liquidisland.app.data.AppDockSource
import com.liquidisland.app.util.MediaKeyDispatcher
import com.liquidisland.app.util.PermissionUtils
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DockAppInfo(
    val packageName: String,
    val label: String,
    val icon: Bitmap?
)

/**
 * Provides pinned favorite apps and recently used apps (via UsageStatsManager)
 * with safely cached 96px icon bitmaps for the horizontal-swipe App Dock.
 */
object AppDockManager {
    private const val TAG = "AppDockManager"
    private const val ICON_PX = 96
    private const val MAX_DOCK_APPS = 6
    private val iconCache = mutableMapOf<String, Bitmap>()

    suspend fun loadInstalledApps(context: Context): List<DockAppInfo> = withContext(Dispatchers.IO) {
        try {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                    DockAppInfo(packageName = pkg, label = label, icon = getAppIcon(pm, pkg))
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed querying installed launcher apps", t)
            emptyList()
        }
    }

    suspend fun loadDockApps(
        context: Context,
        source: AppDockSource,
        pinnedPackages: List<String>
    ): List<DockAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages = when (source) {
            AppDockSource.RECENT -> {
                if (PermissionUtils.hasUsageStatsPermission(context)) {
                    queryRecentPackages(context).ifEmpty { pinnedPackages }
                } else {
                    pinnedPackages
                }
            }
            AppDockSource.PINNED -> pinnedPackages
        }

        val finalList = packages
            .filter { it.isNotBlank() && it != context.packageName }
            .distinct()
            .take(MAX_DOCK_APPS)

        if (finalList.isEmpty()) {
            // Sensible first-run fallback: up to 5 common/installed launcher apps.
            return@withContext loadInstalledApps(context).take(5)
        }

        finalList.mapNotNull { pkg ->
            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString()
                DockAppInfo(packageName = pkg, label = label, icon = getAppIcon(pm, pkg))
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        return MediaKeyDispatcher.launchAppMainIntent(context, packageName)
    }

    private fun queryRecentPackages(context: Context): List<String> {
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return emptyList()
            val end = System.currentTimeMillis()
            val start = end - 24L * 60L * 60L * 1000L
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                .orEmpty()
                .filter { it.totalTimeInForeground > 0L && it.packageName != context.packageName }
                .sortedByDescending { it.lastTimeUsed }

            val pm = context.packageManager
            stats
                .map { it.packageName }
                .distinct()
                .filter { pkg -> runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false) }
                .take(MAX_DOCK_APPS)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed querying UsageStatsManager", t)
            emptyList()
        }
    }

    private fun getAppIcon(pm: PackageManager, packageName: String): Bitmap? {
        synchronized(iconCache) {
            val cached = iconCache[packageName]
            if (cached != null && !cached.isRecycled) return cached
        }
        return try {
            val drawable = pm.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable, ICON_PX)
            if (bitmap != null) {
                synchronized(iconCache) {
                    if (iconCache.size > 48) {
                        val oldest = iconCache.keys.firstOrNull()
                        if (oldest != null) iconCache.remove(oldest)
                    }
                    iconCache[packageName] = bitmap
                }
            }
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? {
        return try {
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bitmap
        } catch (oom: OutOfMemoryError) {
            SafeLog.e(TAG, "OOM rendering app icon", oom)
            null
        } catch (_: Throwable) {
            null
        }
    }
}
