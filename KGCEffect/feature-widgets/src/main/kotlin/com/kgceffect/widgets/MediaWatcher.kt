package com.kgceffect.widgets

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat

/** What the Media widget shows. Held in RAM only; never logged, stored or sent. */
class MediaSnapshot(
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
    val playing: Boolean,
    /** Average album-art colour (ARGB), used to tint the glass card. */
    val tint: Int?,
)

/**
 * Reads the current media session. Needs the user to enable Notification access for
 * [MediaAccessService] (that is how Android gates getActiveSessions). Only the media session
 * metadata and play state are touched; notifications themselves are never read.
 *
 * start()/stop() are driven by the lifecycle, so nothing is registered in the background.
 */
class MediaWatcher(private val context: Context) {

    var hasAccess by mutableStateOf(false)
        private set
    var snapshot by mutableStateOf<MediaSnapshot?>(null)
        private set

    private val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    // The single notification-access service lives in :feature-notifications; referenced by name
    // so this module needs no dependency on it.
    private val component = ComponentName(context.packageName, "com.kgceffect.notifications.KgcNotificationService")
    private val main = Handler(Looper.getMainLooper())

    private var controller: MediaController? = null
    private var listening = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bind(list.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() { bind(emptyList()) }
    }

    fun start() {
        hasAccess = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        if (!hasAccess) {
            snapshot = null
            return
        }
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, component, main)
            listening = true
            bind(manager.getActiveSessions(component))
        } catch (_: SecurityException) {
            hasAccess = false
        } catch (_: Throwable) {
            // Some OEM builds throw odd errors here; show "nothing playing".
            snapshot = null
        }
    }

    fun stop() {
        if (listening) {
            try { manager.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Throwable) {}
            listening = false
        }
        controller?.unregisterCallback(controllerCallback)
        controller = null
    }

    private fun bind(list: List<MediaController>) {
        val next = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(controllerCallback)
            controller = next
            next?.registerCallback(controllerCallback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        val md = c?.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        if (c == null || md == null || title.isNullOrBlank()) {
            snapshot = null
            return
        }
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val bmp: Bitmap? = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        snapshot = MediaSnapshot(
            title = title,
            artist = artist,
            art = bmp?.let { runCatching { it.asImageBitmap() }.getOrNull() },
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            tint = bmp?.let { averageColor(it) },
        )
    }

    private fun averageColor(src: Bitmap): Int? = try {
        val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
        val px = Bitmap.createScaledBitmap(soft, 1, 1, true).getPixel(0, 0)
        (0xFF shl 24) or (px and 0x00FFFFFF)
    } catch (_: Throwable) {
        null
    }

    // ---- Controls ----
    fun playPause() {
        val t = controller?.transportControls ?: return
        if (controller?.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
    }

    fun next() { controller?.transportControls?.skipToNext() }
    fun previous() { controller?.transportControls?.skipToPrevious() }
}
