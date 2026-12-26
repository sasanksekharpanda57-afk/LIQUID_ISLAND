package com.liquidisland.app.util

import android.util.Log

/**
 * Crash-safe logger that guards against unit-test environments or unexpected runtime errors.
 */
object SafeLog {
    private const val PREFIX = "LiquidIsland"

    fun d(tag: String, message: String) {
        try {
            Log.d("$PREFIX/$tag", message)
        } catch (_: Throwable) {
            // Safe no-op in environments without android.util.Log
        }
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) {
                Log.w("$PREFIX/$tag", message, throwable)
            } else {
                Log.w("$PREFIX/$tag", message)
            }
        } catch (_: Throwable) {
            // Safe no-op
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) {
                Log.e("$PREFIX/$tag", message, throwable)
            } else {
                Log.e("$PREFIX/$tag", message)
            }
        } catch (_: Throwable) {
            // Safe no-op
        }
    }
}
