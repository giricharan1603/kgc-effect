package com.kgceffect.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPolicyTest {

    private fun item(
        key: String,
        pkg: String = "com.a",
        time: Long = 1L,
        private: Boolean = false,
        secret: Boolean = false,
    ) = NotifItem(
        key = key, pkg = pkg, appLabel = pkg.uppercase(), title = "T-$key", text = "X-$key",
        postTime = time, contentIntent = null, isPrivate = private, isSecret = secret,
    )

    @Test
    fun mutedAppsAreHidden() {
        val list = listOf(item("1", "com.a"), item("2", "com.b"))
        val v = NotificationPolicy.visibleItems(list, muted = setOf("com.b"), locked = false)
        assertEquals(listOf("1"), v.map { it.key })
    }

    @Test
    fun secretNotificationsDisappearWhileLockedButShowWhenUnlocked() {
        val list = listOf(item("s", secret = true), item("n"))
        assertEquals(listOf("n"), NotificationPolicy.visibleItems(list, emptySet(), locked = true).map { it.key })
        assertEquals(2, NotificationPolicy.visibleItems(list, emptySet(), locked = false).size)
    }

    @Test
    fun newestFirst() {
        val list = listOf(item("old", time = 1), item("new", time = 9), item("mid", time = 5))
        assertEquals(listOf("new", "mid", "old"), NotificationPolicy.visibleItems(list, emptySet(), false).map { it.key })
    }

    @Test
    fun lockedDeviceRedactsByDefault() {
        val c = NotificationPolicy.contentFor(item("1"), locked = true, hideWhenLocked = true)
        assertTrue(c.redacted)
        assertFalse(c.text.contains("X-1"))
        assertFalse(c.title.contains("T-1"))
    }

    @Test
    fun lockedPrivateIsRedactedEvenIfHideWhenLockedIsOff() {
        assertTrue(NotificationPolicy.contentFor(item("1", private = true), locked = true, hideWhenLocked = false).redacted)
        assertFalse(NotificationPolicy.contentFor(item("1"), locked = true, hideWhenLocked = false).redacted)
    }

    @Test
    fun unlockedShowsRealContent() {
        val c = NotificationPolicy.contentFor(item("1"), locked = false, hideWhenLocked = true)
        assertFalse(c.redacted)
        assertEquals("T-1", c.title)
        assertEquals("X-1", c.text)
    }

    @Test
    fun groupsAreOrderedByTheirNewestNotification() {
        val list = listOf(
            item("a1", "com.a", time = 10), item("b1", "com.b", time = 50), item("a2", "com.a", time = 20),
        )
        val g = NotificationPolicy.groupByApp(list)
        assertEquals(listOf("com.b", "com.a"), g.map { it.first })
        assertEquals(listOf("a2", "a1"), g[1].second.map { it.key })
    }
}
