package com.kgceffect.controlcenter

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kgceffect.widgets.startSafely
import kotlin.math.roundToInt

/**
 * Reads and (where Android allows) changes system state for the Control Center.
 *
 * What Android lets a normal app do:
 *  - Volume, torch, media: freely.
 *  - Brightness, rotation lock: only with the "Modify system settings" special permission.
 *  - Do Not Disturb: only with "Do Not Disturb access".
 *  - Wi-Fi, Bluetooth, mobile data, airplane mode: read state only. Android 10+ forbids apps
 *    from toggling them, so those tiles open the system settings panel instead.
 * Nothing is stored; state is re-read while the panel is visible.
 */
class SystemControls(private val context: Context) {

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val resolver = context.contentResolver

    var wifiOn by mutableStateOf(false); private set
    var bluetoothOn by mutableStateOf(false); private set
    var airplaneOn by mutableStateOf(false); private set
    var dndOn by mutableStateOf(false); private set
    var dndAccess by mutableStateOf(false); private set
    var rotationLocked by mutableStateOf(false); private set
    var canWriteSettings by mutableStateOf(false); private set
    var brightness by mutableFloatStateOf(0.5f); private set
    var volume by mutableFloatStateOf(0.5f); private set

    /** While the user is dragging we don't let the poller overwrite the slider under their finger. */
    private var holdSlidersUntil = 0L

    fun refresh() {
        wifiOn = try { wifi.isWifiEnabled } catch (_: Throwable) { false }
        bluetoothOn = try {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
        } catch (_: Throwable) { false }
        airplaneOn = Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1

        dndAccess = nm.isNotificationPolicyAccessGranted
        val filter = nm.currentInterruptionFilter
        dndOn = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN

        canWriteSettings = Settings.System.canWrite(context)
        rotationLocked = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0

        if (SystemClock.uptimeMillis() >= holdSlidersUntil) {
            brightness = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        }
    }

    fun changeBrightness(fraction: Float) {
        brightness = fraction.coerceIn(0f, 1f)
        holdSlidersUntil = SystemClock.uptimeMillis() + 1200
        if (!canWriteSettings) return
        try {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, brightnessToSetting(brightness))
        } catch (_: Throwable) {
        }
    }

    fun changeVolume(fraction: Float) {
        volume = fraction.coerceIn(0f, 1f)
        holdSlidersUntil = SystemClock.uptimeMillis() + 1200
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * max).roundToInt(), 0)
        } catch (_: Throwable) {
        }
    }

    fun toggleDnd() {
        if (!dndAccess) {
            startSafely(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }
        try {
            nm.setInterruptionFilter(
                if (dndOn) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            )
            dndOn = !dndOn
        } catch (_: Throwable) {
        }
    }

    fun toggleRotationLock() {
        if (!canWriteSettings) {
            requestWriteSettings()
            return
        }
        try {
            Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (rotationLocked) 1 else 0)
            rotationLocked = !rotationLocked
        } catch (_: Throwable) {
        }
    }

    fun requestWriteSettings() {
        startSafely(
            context,
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")),
        )
    }
}
