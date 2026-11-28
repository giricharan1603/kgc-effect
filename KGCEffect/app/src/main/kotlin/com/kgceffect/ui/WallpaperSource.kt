package com.kgceffect.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.drawable.toBitmap
import com.kgceffect.glass.DefaultWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Where the glass backdrop comes from, in priority order:
 *  1. A wallpaper the user explicitly picked in Glass Studio (copied into app-private storage).
 *  2. The system wallpaper, if Android lets this app read it (no extra permission is requested;
 *     some versions/OEMs refuse, which is expected).
 *  3. A built-in procedural wallpaper.
 * Bitmaps are decoded at screen size, kept in RAM, never logged.
 */
object WallpaperSource {

    private const val FILE = "user_wallpaper.jpg"

    fun hasCustom(context: Context): Boolean = File(context.filesDir, FILE).exists()

    suspend fun load(context: Context, w: Int, h: Int): Bitmap = withContext(Dispatchers.IO) {
        loadCustom(context, w, h)
            ?: loadSystem(context, w, h)
            ?: DefaultWallpaper.create(w, h)
    }

    /** Copies the picked image into private storage, downscaled to a sane size. */
    suspend fun saveCustom(context: Context, uri: Uri, maxEdge: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxEdge || bounds.outHeight / (sample * 2) >= maxEdge) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@withContext false
            File(context.filesDir, FILE).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun clearCustom(context: Context) {
        File(context.filesDir, FILE).delete()
    }

    private fun loadCustom(context: Context, w: Int, h: Int): Bitmap? = try {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) null else BitmapFactory.decodeFile(f.path)
    } catch (_: Throwable) {
        null
    }

    private fun loadSystem(context: Context, w: Int, h: Int): Bitmap? = try {
        val d = WallpaperManager.getInstance(context).drawable
        d?.toBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    } catch (_: Throwable) {
        null
    }
}
