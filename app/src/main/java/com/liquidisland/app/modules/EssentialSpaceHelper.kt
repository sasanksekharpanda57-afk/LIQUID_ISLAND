package com.liquidisland.app.modules

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.liquidisland.app.util.MediaKeyDispatcher
import com.liquidisland.app.util.SafeLog

/**
 * Bridge helpers targeting Nothing's Essential Space app (when installed)
 * with graceful Android Share chooser fallback.
 */
object EssentialSpaceHelper {
    private const val TAG = "EssentialSpace"

    private val CANDIDATE_PACKAGES = listOf(
        "com.nothing.essentialspace",
        "com.nothing.essential",
        "com.nothing.ntessential",
        "com.nothing.ai.essentialspace"
    )

    fun findEssentialSpacePackage(context: Context): String? {
        return try {
            val pm = context.packageManager
            for (pkg in CANDIDATE_PACKAGES) {
                if (isPackageInstalled(pm, pkg)) return pkg
            }
            // Fallback search among installed launcher apps mentioning essential space.
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
            resolved.firstOrNull { info ->
                val pkg = info.activityInfo?.packageName?.lowercase().orEmpty()
                val label = info.loadLabel(pm).toString().lowercase()
                (pkg.contains("essential") && pkg.contains("nothing")) || label.contains("essential space")
            }?.activityInfo?.packageName
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Failed detecting Essential Space package", t)
            null
        }
    }

    /**
     * Shares text via ACTION_SEND directly to Essential Space if installed,
     * falling back to the standard Android Share sheet otherwise.
     */
    fun shareTextToEssentialSpace(context: Context, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val targetPkg = findEssentialSpacePackage(context)
        return try {
            if (targetPkg != null) {
                val directIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, clean)
                    setPackage(targetPkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val canResolve = context.packageManager.resolveActivity(directIntent, 0) != null
                if (canResolve) {
                    context.startActivity(directIntent)
                    SafeLog.d(TAG, "Shared reminder directly to Essential Space ($targetPkg)")
                    return true
                }
            }

            val fallback = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, clean)
                },
                "Share reminder"
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            true
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed sharing reminder text", t)
            false
        }
    }

    /**
     * Launches Essential Space directly if installed on the device.
     */
    fun launchEssentialSpace(context: Context): Boolean {
        val targetPkg = findEssentialSpacePackage(context) ?: return false
        return MediaKeyDispatcher.launchAppMainIntent(context, targetPkg)
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }
}
