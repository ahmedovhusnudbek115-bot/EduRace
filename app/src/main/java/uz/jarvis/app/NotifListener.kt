package uz.jarvis.app

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/** Telegram, WhatsApp, Instagram va boshqa ilovalar bildirishnomalarini Jarvis o'qishi uchun. */
class NotifListener : NotificationListenerService() {

    companion object {
        val items = CopyOnWriteArrayList<String>()
        @Volatile var connected = false
    }

    override fun onListenerConnected() {
        connected = true
        try { activeNotifications?.sortedBy { it.postTime }?.forEach { add(it) } } catch (e: Exception) {}
    }

    override fun onListenerDisconnected() { connected = false }

    override fun onNotificationPosted(sbn: StatusBarNotification) { add(sbn) }

    private fun add(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { sbn.packageName }
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date(sbn.postTime))
        val line = "[$time] $app — $title: ${text.take(300)}"
        items.remove(line)
        items.add(0, line)
        while (items.size > 40) items.removeAt(items.size - 1)
    }
}
