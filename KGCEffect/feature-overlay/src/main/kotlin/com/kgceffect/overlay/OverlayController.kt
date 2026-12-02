package com.kgceffect.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Single entry point the app uses to turn the floating panel on/off.
 * The on/off choice is a private on-device preference. Nothing starts without the user's
 * "Display over other apps" permission.
 */
object OverlayController {
    private const val FILE = "overlay_prefs"
    private const val KEY_ENABLED = "enabled"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(c: Context): Boolean = prefs(c).getBoolean(KEY_ENABLED, false)

    fun canDraw(c: Context): Boolean = Settings.canDrawOverlays(c)

    /** Intent for Android's "Display over other apps" screen for this app. */
    fun permissionIntent(c: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean(KEY_ENABLED, on).apply()
        if (on) start(c) else stop(c)
    }

    /** Called when the launcher comes to the foreground: restarts the service if it should be on. */
    fun ensureRunning(c: Context) {
        if (isEnabled(c) && canDraw(c)) start(c)
    }

    internal fun markDisabled(c: Context) {
        prefs(c).edit().putBoolean(KEY_ENABLED, false).apply()
    }

    private fun start(c: Context) {
        try {
            ContextCompat.startForegroundService(c, Intent(c, OverlayService::class.java))
        } catch (_: Throwable) {
            // Not allowed to start right now (e.g. app in background); retried next time it is opened.
        }
    }

    private fun stop(c: Context) {
        c.stopService(Intent(c, OverlayService::class.java))
    }
}
