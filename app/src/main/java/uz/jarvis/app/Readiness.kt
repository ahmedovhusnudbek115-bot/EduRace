package uz.jarvis.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/** Jarvis to'liq ishlashi uchun kerakli shartlar — asosiy ekran banneri va sozlamalar progressi uchun. */
object Readiness {
    class Check(val title: String, val ok: Boolean)

    fun checks(c: Context): List<Check> {
        val p = Prefs(c)
        fun has(perm: String) = c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
        return listOf(
            Check("Claude API kalit", p.apiKey.isNotBlank()),
            Check("Mikrofon", has(Manifest.permission.RECORD_AUDIO)),
            Check("Kontakt, qo'ng'iroq, SMS", has(Manifest.permission.READ_CONTACTS) && has(Manifest.permission.CALL_PHONE) && has(Manifest.permission.SEND_SMS)),
            Check("Ekranni boshqarish", JarvisAccessibility.instance != null),
            Check("Ilovalar ustida ochilish", Settings.canDrawOverlays(c)),
            Check("Bildirishnomalarni o'qish", notificationAccess(c))
        )
    }

    fun notificationAccess(c: Context): Boolean {
        val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(ComponentName(c, NotifListener::class.java).flattenToString())
    }
}
