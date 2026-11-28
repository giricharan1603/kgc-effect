package com.kgceffect.glass

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Crash-loop protection for the AGSL path (spec: "never stuck in a crash loop").
 *
 * Shader compile errors are caught in Kotlin. A native GPU-driver crash cannot be caught, so:
 *  - [beginTrial] persists a "trial pending" flag before the first shader draw;
 *  - [markHealthy] clears it after the shader survived a few seconds in the foreground;
 *  - if the next process start finds the flag still set, that counts as a strike;
 *  - [MAX_STRIKES] strikes disable the shader permanently (until [reset]).
 */
class ShaderGate(private val prefs: SharedPreferences) {

    var disabled by mutableStateOf(false)
        private set

    private var trialStarted = false

    init {
        var strikes = prefs.getInt(KEY_STRIKES, 0)
        if (prefs.getBoolean(KEY_PENDING, false)) {
            strikes++
            prefs.edit().putInt(KEY_STRIKES, strikes).putBoolean(KEY_PENDING, false).commit()
        }
        val off = prefs.getBoolean(KEY_DISABLED, false) || strikes >= MAX_STRIKES
        if (off) prefs.edit().putBoolean(KEY_DISABLED, true).commit()
        disabled = off
    }

    fun beginTrial() {
        if (trialStarted || disabled) return
        trialStarted = true
        prefs.edit().putBoolean(KEY_PENDING, true).commit()
    }

    fun markHealthy() {
        if (!trialStarted) return
        prefs.edit().putBoolean(KEY_PENDING, false).putInt(KEY_STRIKES, 0).commit()
    }

    /** Shader compile/link error caught in Kotlin: disable immediately. */
    fun markFailed() {
        disabled = true
        prefs.edit().putBoolean(KEY_DISABLED, true).putBoolean(KEY_PENDING, false).commit()
    }

    /** Settings > "Re-enable liquid glass". */
    fun reset() {
        prefs.edit().clear().commit()
        trialStarted = false
        disabled = false
    }

    private companion object {
        const val KEY_PENDING = "trial_pending"
        const val KEY_STRIKES = "strikes"
        const val KEY_DISABLED = "disabled"
        const val MAX_STRIKES = 2
    }
}
