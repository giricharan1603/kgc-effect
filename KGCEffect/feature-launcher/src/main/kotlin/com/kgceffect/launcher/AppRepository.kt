package com.kgceffect.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.text.Collator

data class AppInfo(
    val packageName: String,
    val className: String,
    val label: String,
    val user: UserHandle,
    val userSerial: Long,
) {
    val key: String get() = "$packageName/$className"
    val component: ComponentName get() = ComponentName(packageName, className)
}

/**
 * Reads launchable apps through LauncherApps (QUERY_ALL_PACKAGES is declared for this).
 * Everything stays in memory; nothing is logged or sent anywhere.
 */
class AppRepository(context: Context) {
    private val app = context.applicationContext
    private val launcherApps = app.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = app.getSystemService(Context.USER_SERVICE) as android.os.UserManager
    private val collator = Collator.getInstance()

    private val iconCache = object : android.util.LruCache<String, ImageBitmap>(300) {}

    suspend fun loadApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val result = ArrayList<AppInfo>()
        for (user in launcherApps.profiles) {
            val serial = userManager.getSerialNumberForUser(user)
            for (a in launcherApps.getActivityList(null, user)) {
                result += AppInfo(
                    packageName = a.componentName.packageName,
                    className = a.componentName.className,
                    label = a.label?.toString().orEmpty(),
                    user = user,
                    userSerial = serial,
                )
            }
        }
        result.sortedWith { x, y -> collator.compare(x.label, y.label) }
    }

    /** Emits Unit whenever the installed-app set changes. */
    fun changes(): Flow<Unit> = callbackFlow {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String?, u: UserHandle?) { trySend(Unit) }
            override fun onPackageAdded(p: String?, u: UserHandle?) { trySend(Unit) }
            override fun onPackageChanged(p: String?, u: UserHandle?) { trySend(Unit) }
            override fun onPackagesAvailable(p: Array<out String>?, u: UserHandle?, r: Boolean) { trySend(Unit) }
            override fun onPackagesUnavailable(p: Array<out String>?, u: UserHandle?, r: Boolean) { trySend(Unit) }
        }
        launcherApps.registerCallback(cb)
        awaitClose { launcherApps.unregisterCallback(cb) }
    }.conflate()

    suspend fun icon(info: AppInfo, sizePx: Int): ImageBitmap = withContext(Dispatchers.IO) {
        val key = "${info.key}#${info.userSerial}@$sizePx"
        iconCache.get(key)?.let { return@withContext it }
        val bmp: Bitmap = try {
            val activity = launcherApps.getActivityList(info.packageName, info.user)
                .firstOrNull { it.componentName.className == info.className }
            val drawable = activity?.getIcon(0)
            drawable?.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                ?: Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        }
        bmp.asImageBitmap().also { iconCache.put(key, it) }
    }

    fun launch(info: AppInfo) {
        try {
            launcherApps.startMainActivity(info.component, info.user, null, null)
        } catch (_: Throwable) {
            // App was removed/disabled between listing and tapping; list refresh follows.
        }
    }

    fun openAppInfo(info: AppInfo) {
        try {
            launcherApps.startAppDetailsActivity(info.component, info.user, null, null)
        } catch (_: Throwable) {
            val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${info.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(i)
        }
    }

    fun uninstall(info: AppInfo) {
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:${info.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(i)
    }

    fun isOwnerProfile(info: AppInfo): Boolean = info.user == Process.myUserHandle()
}
