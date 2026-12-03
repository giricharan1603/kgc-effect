package com.kgceffect.notifications

import android.app.PendingIntent

class NotifAction(val title: String, val intent: PendingIntent)

/** One notification as shown in the glass center. Held in RAM only. */
data class NotifItem(
    val key: String,
    val pkg: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?,
    val actions: List<NotifAction> = emptyList(),
    /** Notification.VISIBILITY_PRIVATE: the app asked for contents to be hidden on a lock screen. */
    val isPrivate: Boolean = false,
    /** Notification.VISIBILITY_SECRET: must not appear at all on a lock screen. */
    val isSecret: Boolean = false,
    val clearable: Boolean = true,
)

/** What a card should display. */
data class CardContent(val title: String, val text: String, val redacted: Boolean)

/**
 * Privacy rules for the center. Pure functions (no Android calls) so they are unit-tested.
 *  - Muted apps never appear.
 *  - While the device is locked: SECRET notifications are hidden entirely, and PRIVATE ones
 *    (or all of them, when [hideWhenLocked] is on, the default) show the app name only.
 */
object NotificationPolicy {

    fun visibleItems(
        items: List<NotifItem>,
        muted: Set<String>,
        locked: Boolean,
    ): List<NotifItem> = items
        .filter { it.pkg !in muted }
        .filterNot { locked && it.isSecret }
        .sortedByDescending { it.postTime }

    fun contentFor(item: NotifItem, locked: Boolean, hideWhenLocked: Boolean): CardContent =
        if (locked && (hideWhenLocked || item.isPrivate || item.isSecret)) {
            CardContent(item.appLabel, "Unlock to see this notification", redacted = true)
        } else {
            CardContent(item.title, item.text, redacted = false)
        }

    /** Groups newest-first by app; groups are ordered by their newest notification. */
    fun groupByApp(items: List<NotifItem>): List<Pair<String, List<NotifItem>>> =
        items.groupBy { it.pkg }
            .map { (pkg, list) -> pkg to list.sortedByDescending { it.postTime } }
            .sortedByDescending { (_, list) -> list.first().postTime }
}
