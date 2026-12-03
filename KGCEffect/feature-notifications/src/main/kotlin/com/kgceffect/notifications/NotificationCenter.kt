package com.kgceffect.notifications

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.kgceffect.glass.GlassRole
import com.kgceffect.glass.GlassSurface
import kotlinx.coroutines.delay

private fun hasAccess(c: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

private fun isLocked(c: Context): Boolean =
    (c.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked

private fun sendSafely(pi: android.app.PendingIntent?): Boolean = try {
    pi?.send()
    pi != null
} catch (_: Throwable) {
    false
}

/**
 * Glass Notification Center panel. Shows real notifications from [NotificationHub], with
 * swipe-to-dismiss, tap-to-open, up to two action buttons, per-app mute and lock-screen
 * redaction. It cannot hide the system shade; dismissing here dismisses there too.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotificationCenterPanel(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val all by NotificationHub.items.collectAsState()
    val connected by NotificationHub.connected.collectAsState()

    // Lightweight polling only while this panel is on screen.
    var access by remember { mutableStateOf(hasAccess(context)) }
    var locked by remember { mutableStateOf(isLocked(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            access = hasAccess(context)
            locked = isLocked(context)
            delay(1500)
        }
    }
    var muted by remember { mutableStateOf(NotificationPrefs.muted(context)) }
    val hideWhenLocked = remember { NotificationPrefs.hideWhenLocked(context) }

    val visible = NotificationPolicy.visibleItems(all, muted, locked)
    val groups = NotificationPolicy.groupByApp(visible)

    GlassSurface(modifier = modifier, cornerRadius = 32.dp, contentAlignment = Alignment.TopStart) {
        val ink = LocalContentColor.current
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.weight(1f))
                if (visible.isNotEmpty()) {
                    Text(
                        "Clear all", fontSize = 14.sp, color = ink,
                        modifier = Modifier
                            .clickable(role = Role.Button) { NotificationHub.clearAll() }
                            .padding(8.dp),
                    )
                }
            }

            when {
                !access || !connected -> AccessPrompt(context, ink)
                visible.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No notifications", fontSize = 15.sp, color = ink.copy(alpha = 0.75f))
                }
                else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { (pkg, list) ->
                        item(key = "h-$pkg") {
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    list.first().appLabel.uppercase(), fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = 0.7f),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "Mute", fontSize = 12.sp, color = ink.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .clickable(role = Role.Button) {
                                            NotificationPrefs.mute(context, pkg)
                                            muted = NotificationPrefs.muted(context)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        items(list, key = { it.key }) { item ->
                            NotificationCard(item, locked, hideWhenLocked, onOpened = onClose)
                        }
                    }
                    if (muted.isNotEmpty()) {
                        item(key = "unmute") {
                            Text(
                                "Show muted apps (${muted.size})", fontSize = 12.sp, color = ink.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clickable(role = Role.Button) {
                                        NotificationPrefs.unmuteAll(context)
                                        muted = emptySet()
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessPrompt(context: Context, ink: androidx.compose.ui.graphics.Color) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "To show your notifications here, Android requires \"Notification access\". KGC Effect copies each notification's title and text into memory to display it, and nothing else: it is never saved, logged or sent anywhere (the app has no internet permission). Text is hidden while the phone is locked. You can switch access off in Android settings at any time.",
            fontSize = 13.sp, lineHeight = 19.sp, color = ink.copy(alpha = 0.85f),
        )
        Text(
            "Open Android settings", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink,
            modifier = Modifier
                .clickable(role = Role.Button) {
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (_: Throwable) {}
                }
                .padding(vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationCard(
    item: NotifItem,
    locked: Boolean,
    hideWhenLocked: Boolean,
    onOpened: () -> Unit,
) {
    val content = NotificationPolicy.contentFor(item, locked, hideWhenLocked)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                NotificationHub.dismiss(item.key)
                true
            } else {
                false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {},
        enableDismissFromStartToEnd = item.clearable,
        enableDismissFromEndToStart = item.clearable,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), role = GlassRole.Tile, cornerRadius = 22.dp, contentAlignment = Alignment.TopStart) {
            val ink = LocalContentColor.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, enabled = !content.redacted) {
                        if (sendSafely(item.contentIntent)) onOpened()
                    }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        content.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Text(
                        DateUtils.getRelativeTimeSpanString(
                            item.postTime, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE,
                        ).toString(),
                        fontSize = 11.sp, color = ink.copy(alpha = 0.7f),
                    )
                }
                if (content.text.isNotBlank()) {
                    Text(content.text, fontSize = 13.sp, color = ink.copy(alpha = 0.9f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (!content.redacted && item.actions.isNotEmpty()) {
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        item.actions.forEach { a ->
                            Text(
                                a.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ink,
                                modifier = Modifier
                                    .clickable(role = Role.Button) { sendSafely(a.intent) }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
