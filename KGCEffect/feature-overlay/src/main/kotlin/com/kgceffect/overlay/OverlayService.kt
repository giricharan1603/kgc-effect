package com.kgceffect.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kgceffect.glass.GlassBudget
import com.kgceffect.glass.GlassEnvironment
import com.kgceffect.glass.GlassParams
import com.kgceffect.glass.ShaderGate
import kotlin.math.abs

/**
 * Floating panel host (opt-in). Runs as a foreground service with a visible notification
 * (Android requires one) and draws two windows via SYSTEM_ALERT_WINDOW:
 *  1. a tiny edge handle that only occupies its own few pixels, so other apps stay fully usable;
 *  2. the panel window, added only while the panel is open and removed on close.
 * Nothing is recorded; the service does no work while the panel is closed.
 */
class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var handle: View? = null
    private var topZone: View? = null
    private var panel: View? = null
    private var owner: OverlayOwner? = null

    private val env: GlassEnvironment by lazy {
        GlassEnvironment(
            params = GlassParams(),
            backdrop = null,
            sdkInt = Build.VERSION.SDK_INT,
            powerSave = false,
            reduceMotion = false,
            shaderGate = ShaderGate(getSharedPreferences("overlay_gate", Context.MODE_PRIVATE)),
            budget = GlassBudget(max = 8),
            parallaxPx = { 0f },
            overlayMode = true,
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            OverlayController.markDisabled(this)
            stopSelf()
            return START_NOT_STICKY
        }
        // Android requires startForeground() soon after startForegroundService(), always.
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (handle == null) addHandle()
        syncTopZone()
        return START_STICKY
    }

    override fun onDestroy() {
        closePanel()
        handle?.let { runCatching { wm.removeView(it) } }
        handle = null
        topZone?.let { runCatching { wm.removeView(it) } }
        topZone = null
        super.onDestroy()
    }

    // ------------------------------------------------------------ Foreground notification

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.overlay_channel_name), NotificationManager.IMPORTANCE_MIN)
                    .apply { setShowBadge(false) },
            )
        }
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .addAction(0, getString(R.string.overlay_turn_off), stop)
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            builder.setContentIntent(PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE))
        }
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, builder.build(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
    }

    // ------------------------------------------------------------ Edge handle

    private fun addHandle() {
        val d = resources.displayMetrics.density
        val view = EdgeHandleView(this).apply { onOpen = { openPanel(0) } }
        val lp = WindowManager.LayoutParams(
            (44 * d).toInt(), (190 * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        try {
            wm.addView(view, lp)
            handle = view
        } catch (_: Throwable) {
            // Permission revoked or window refused; stop quietly.
            stopSelf()
        }
    }

    // ------------------------------------------------------------ Top pull-down strip

    /** Adds or removes the thin strip along the top edge, following the user's setting. */
    private fun syncTopZone() {
        val want = OverlayController.topZonesEnabled(this)
        if (!want) {
            topZone?.let { runCatching { wm.removeView(it) } }
            topZone = null
            return
        }
        if (topZone != null) return
        val d = resources.displayMetrics.density
        val view = TopZoneView(this).apply {
            // Left half -> Notifications (tab 1), right half -> Control Center (tab 0).
            onPullDown = { rightHalf -> openPanel(if (rightHalf) 0 else 1) }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, (18 * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP }
        try {
            wm.addView(view, lp)
            topZone = view
        } catch (_: Throwable) {
            // Not fatal: the edge handle still works.
        }
    }

    // ------------------------------------------------------------ Panel window

    @Suppress("DEPRECATION")
    private fun openPanel(tab: Int) {
        if (panel != null) return
        val o = OverlayOwner().also { it.start() }
        val frame = PanelFrame(this) { closePanel() }
        frame.setViewTreeLifecycleOwner(o)
        frame.setViewTreeSavedStateRegistryOwner(o)
        frame.setViewTreeViewModelStoreOwner(o)
        frame.addView(
            ComposeView(this).apply { setContent { OverlayPanel(env, tab) { closePanel() } } },
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT,
        ).apply { dimAmount = 0.25f }
        // Real blur of whatever app is underneath (Android 12+, when the device allows window blur).
        if (Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            lp.blurBehindRadius = 40
        }
        try {
            wm.addView(frame, lp)
            panel = frame
            owner = o
            handle?.visibility = View.INVISIBLE
            topZone?.visibility = View.INVISIBLE
        } catch (_: Throwable) {
            o.stop()
        }
    }

    private fun closePanel() {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        owner?.stop()
        owner = null
        handle?.visibility = View.VISIBLE
        topZone?.visibility = View.VISIBLE
    }

    private companion object {
        const val CHANNEL_ID = "overlay_service"
        const val NOTIFICATION_ID = 4107
        const val ACTION_STOP = "com.kgceffect.overlay.STOP"
    }
}

/** Root of the panel window. Being focusable lets it receive the Back key to close the panel. */
private class PanelFrame(context: Context, private val onBack: () -> Unit) : FrameLayout(context) {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) onBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

/** The small pill on the screen edge. Swipe it inward, or tap it, to open the panel. */
/**
 * Invisible strip along the top edge. Pull down on the left half for Notifications, on the
 * right half for Control Center. Only the top few millimetres are taken from other apps.
 */
private class TopZoneView(context: Context) : View(context) {
    var onPullDown: ((rightHalf: Boolean) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var fired = false

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; fired = false }
            MotionEvent.ACTION_MOVE -> if (!fired && e.rawY - downY > 26 * d && abs(e.rawX - downX) < 90 * d) {
                fired = true
                onPullDown?.invoke(downX > resources.displayMetrics.widthPixels / 2f)
            }
        }
        return true
    }
}

private class EdgeHandleView(context: Context) : View(context) {
    var onOpen: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3FFFFFF.toInt() }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = d
        color = 0x66000000
    }
    private var downX = 0f
    private var fired = false

    override fun onDraw(canvas: Canvas) {
        val w = 5 * d
        val h = 64 * d
        val right = width - 14 * d
        val top = (height - h) / 2f
        canvas.drawRoundRect(right - w, top, right, top + h, w / 2, w / 2, fill)
        canvas.drawRoundRect(right - w, top, right, top + h, w / 2, w / 2, outline)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.rawX; fired = false }
            MotionEvent.ACTION_MOVE -> if (!fired && downX - e.rawX > 36 * d) {
                fired = true
                onOpen?.invoke()
            }
            MotionEvent.ACTION_UP -> if (!fired && abs(downX - e.rawX) < 10 * d) {
                fired = true
                performClick()
                onOpen?.invoke()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
