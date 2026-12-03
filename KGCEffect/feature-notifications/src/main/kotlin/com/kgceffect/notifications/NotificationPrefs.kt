package com.kgceffect.notifications

import android.content.Context

/** Tiny on-device preferences: which apps are muted, and whether to hide text when locked. */
object NotificationPrefs {
    private const val FILE = "notification_center_prefs"
    private const val KEY_MUTED = "muted_packages"
    private const val KEY_HIDE_LOCKED = "hide_when_locked"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun muted(c: Context): Set<String> = prefs(c).getStringSet(KEY_MUTED, emptySet()).orEmpty().toSet()

    fun mute(c: Context, pkg: String) {
        prefs(c).edit().putStringSet(KEY_MUTED, muted(c) + pkg).apply()
    }

    fun unmuteAll(c: Context) {
        prefs(c).edit().remove(KEY_MUTED).apply()
    }

    /** Default true: lock-screen-safe. */
    fun hideWhenLocked(c: Context): Boolean = prefs(c).getBoolean(KEY_HIDE_LOCKED, true)
}
