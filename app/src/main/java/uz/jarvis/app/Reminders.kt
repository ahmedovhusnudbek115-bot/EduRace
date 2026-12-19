package uz.jarvis.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Vaqtli eslatmalar va rejalashtirilgan buyruqlar.
 *  - "Soat 17:00 da dori ichishni eslat" → bildirishnoma + ovoz
 *  - "Har kuni 7:30 da ob-havoni ayt"    → vaqti kelganda Jarvis buyruqni o'zi bajaradi
 * Telefon qayta yoqilganda BootReceiver hammasini qayta rejalashtiradi.
 */
object Reminders {
    private const val KEY = "reminders"
    private const val CH = "jarvis_reminders"

    class Item(val id: Int, val time: Long, val text: String, val command: String, val daily: Boolean) {
        fun json(): JSONObject = JSONObject().put("id", id).put("time", time).put("text", text).put("command", command).put("daily", daily)
        companion object {
            fun from(o: JSONObject) = Item(o.getInt("id"), o.getLong("time"), o.optString("text"), o.optString("command"), o.optBoolean("daily"))
        }
    }

    fun all(c: Context): MutableList<Item> {
        val p = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        val a = try { JSONArray(p.getString(KEY, "[]")) } catch (e: Exception) { JSONArray() }
        return MutableList(a.length()) { Item.from(a.getJSONObject(it)) }
    }

    private fun save(c: Context, items: List<Item>) {
        val a = JSONArray(); items.forEach { a.put(it.json()) }
        c.getSharedPreferences("jarvis", Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply()
    }

    fun add(c: Context, time: Long, text: String, command: String, daily: Boolean): Item {
        val list = all(c)
        val id = (list.maxOfOrNull { it.id } ?: 100) + 1
        val item = Item(id, time, text, command, daily)
        list.add(item); save(c, list)
        schedule(c, item)
        return item
    }

    fun cancel(c: Context, id: Int): Boolean {
        val list = all(c)
        val it = list.firstOrNull { x -> x.id == id } ?: return false
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c, it.id))
        list.remove(it); save(c, list)
        return true
    }

    fun describe(c: Context): String {
        val list = all(c).sortedBy { it.time }
        if (list.isEmpty()) return "Rejalashtirilgan eslatma yo'q"
        val f = SimpleDateFormat("dd.MM HH:mm", Locale.US)
        return list.joinToString("\n") {
            "#${it.id} ${f.format(Date(it.time))}${if (it.daily) " (har kuni)" else ""} — ${it.text}${if (it.command.isNotBlank()) " [buyruq: ${it.command}]" else ""}"
        }
    }

    private fun pending(c: Context, id: Int): PendingIntent =
        PendingIntent.getBroadcast(c, id, Intent(c, ReminderReceiver::class.java).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(c: Context, item: Item) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(c, item.id)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, item.time, pi)
            else am.setWindow(AlarmManager.RTC_WAKEUP, item.time, 60_000, pi)
        } catch (e: SecurityException) {
            am.setWindow(AlarmManager.RTC_WAKEUP, item.time, 60_000, pi)
        }
    }

    fun rescheduleAll(c: Context) {
        val now = System.currentTimeMillis()
        val list = all(c)
        val keep = list.mapNotNull { r ->
            when {
                r.time > now -> r
                r.daily -> { var t = r.time; while (t <= now) t += 86_400_000L; Item(r.id, t, r.text, r.command, true) }
                else -> null
            }
        }
        save(c, keep)
        keep.forEach { schedule(c, it) }
    }

    fun fire(c: Context, id: Int) {
        val list = all(c)
        val r = list.firstOrNull { it.id == id } ?: return
        list.remove(r)
        if (r.daily) {
            val next = Item(r.id, r.time + 86_400_000L, r.text, r.command, true)
            list.add(next); schedule(c, next)
        }
        save(c, list)

        // 1) Bildirishnoma
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Jarvis eslatmalari", NotificationManager.IMPORTANCE_HIGH))
        val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (r.command.isNotBlank()) open.putExtra("command", r.command)
        val pi = PendingIntent.getActivity(c, 3000 + r.id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(3000 + r.id, Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Jarvis eslatmasi")
            .setContentText(r.text.ifBlank { r.command })
            .setStyle(Notification.BigTextStyle().bigText(r.text.ifBlank { r.command }))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build())

        // 2) Jarvis o'zi aytadi yoki buyruqni bajaradi (servis ishlayotgan bo'lsa)
        val cmd = if (r.command.isNotBlank()) r.command else "Menga shu eslatmani ovoz chiqarib ayt: ${r.text}"
        WakeService.beginSession(cmd)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.fire(context, intent.getIntExtra("id", -1))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.MY_PACKAGE_REPLACED") {
            Reminders.rescheduleAll(context)
        }
    }
}
