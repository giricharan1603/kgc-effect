package com.kgceffect.notifications

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory notification store. Nothing here is persisted, logged or transmitted; when the
 * process dies it is gone. The UI observes [items].
 */
object NotificationHub {
    private val _items = MutableStateFlow<List<NotifItem>>(emptyList())
    val items: StateFlow<List<NotifItem>> = _items.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    @Volatile
    internal var service: KgcNotificationService? = null

    internal fun replaceAll(list: List<NotifItem>) { _items.value = list }
    internal fun upsert(item: NotifItem) = _items.update { cur -> cur.filterNot { it.key == item.key } + item }
    internal fun remove(key: String) = _items.update { cur -> cur.filterNot { it.key == key } }
    internal fun setConnected(value: Boolean) { _connected.value = value }

    /** Dismisses one notification (also removes it from the system shade). */
    fun dismiss(key: String) {
        try { service?.cancelNotification(key) } catch (_: Throwable) {}
    }

    /** Clears every clearable notification. */
    fun clearAll() {
        try { service?.cancelAllNotifications() } catch (_: Throwable) {}
    }
}

/**
 * The app's single notification-access service. It copies the few fields the glass center
 * needs into [NotificationHub] and does nothing else: no logging, no storage, no network.
 */
class KgcNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        NotificationHub.service = this
        NotificationHub.setConnected(true)
        refreshAll()
    }

    override fun onListenerDisconnected() {
        NotificationHub.service = null
        NotificationHub.setConnected(false)
        NotificationHub.replaceAll(emptyList())
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn?.let { toItem(it) }
        if (sbn != null) {
            if (item != null) NotificationHub.upsert(item) else NotificationHub.remove(sbn.key)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let(NotificationHub::remove)
    }

    private fun refreshAll() {
        val list = try { activeNotifications } catch (_: Throwable) { null }
        NotificationHub.replaceAll(list.orEmpty().mapNotNull { toItem(it) })
    }

    private fun toItem(sbn: StatusBarNotification): NotifItem? {
        val n = sbn.notification ?: return null
        // Our own, group summaries, and ongoing/foreground-service notifications stay in the
        // system shade only (music players, navigation, downloads...).
        if (sbn.packageName == packageName) return null
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) return null

        val extras = n.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null

        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            sbn.packageName
        }

        // Only simple action buttons (no inline-reply ones, which we cannot service).
        val actions = n.actions.orEmpty()
            .filter { it.actionIntent != null && it.remoteInputs.isNullOrEmpty() && !it.title.isNullOrBlank() }
            .take(2)
            .map { NotifAction(it.title.toString(), it.actionIntent) }

        return NotifItem(
            key = sbn.key,
            pkg = sbn.packageName,
            appLabel = label,
            title = title,
            text = text,
            postTime = sbn.postTime,
            contentIntent = n.contentIntent,
            actions = actions,
            isPrivate = n.visibility == Notification.VISIBILITY_PRIVATE,
            isSecret = n.visibility == Notification.VISIBILITY_SECRET,
            clearable = sbn.isClearable,
        )
    }
}
