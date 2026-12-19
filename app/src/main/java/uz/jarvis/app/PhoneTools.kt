package uz.jarvis.app

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SmsManager
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Jarvis telefonda bajara oladigan barcha amallar. */
class PhoneTools(private val ctx: Context) {
    private val prefs = Prefs(ctx)

    private class PendingSms(val number: String, val text: String, val time: Long)
    companion object {
        @Volatile private var pendingSms: PendingSms? = null
    }

    // ------------------------------------------------------------------ ta'riflar
    private class P(val name: String, val type: String, val desc: String, val required: Boolean = true, val options: List<String>? = null)

    private fun tool(name: String, desc: String, vararg params: P): JSONObject {
        val props = JSONObject()
        val req = JSONArray()
        params.forEach { p ->
            val o = JSONObject().put("type", p.type).put("description", p.desc)
            p.options?.let { o.put("enum", JSONArray(it)) }
            props.put(p.name, o)
            if (p.required) req.put(p.name)
        }
        return JSONObject().put("name", name).put("description", desc)
            .put("input_schema", JSONObject().put("type", "object").put("properties", props).put("required", req))
    }

    fun definitions(webSearch: Boolean): JSONArray {
        val a = JSONArray()
        listOf(
            tool("get_datetime", "Hozirgi sana, hafta kuni va vaqt."),
            tool("battery", "Batareya foizi va quvvatlanayotganmi."),
            tool("find_contact", "Kontaktlardan ism bo'yicha telefon raqamini topadi.", P("name", "string", "Ism yoki uning bir qismi")),
            tool("call", "Kontaktga yoki raqamga qo'ng'iroq qiladi.", P("target", "string", "Kontakt ismi yoki telefon raqami")),
            tool("send_sms", "SMS yuboradi. Avval confirmed=false bilan chaqir yoki foydalanuvchidan og'zaki tasdiq ol; faqat tasdiqdan keyin confirmed=true.",
                P("to", "string", "Kontakt ismi yoki raqam"), P("text", "string", "Xabar matni"), P("confirmed", "boolean", "Foydalanuvchi yuborishni tasdiqladimi")),
            tool("read_sms", "Oxirgi kelgan SMS xabarlarni o'qiydi.", P("count", "integer", "Nechta (1-10)", false)),
            tool("read_notifications", "Oxirgi bildirishnomalarni (Telegram, Instagram, WhatsApp xabarlari va boshqalar) o'qiydi.", P("count", "integer", "Nechta (1-20)", false)),
            tool("open_app", "Telefondagi ilovani nomi bo'yicha ochadi (Telegram, YouTube, Kamera, Instagram, Click, Payme va h.k.).", P("name", "string", "Ilova nomi")),
            tool("list_apps", "O'rnatilgan ilovalar ro'yxati."),
            tool("youtube", "YouTube'da video yoki qo'shiq qidiradi va ochadi.", P("query", "string", "Qidiruv so'zi")),
            tool("open_url", "Brauzerda sayt yoki Google qidiruvni ochadi.", P("url_or_query", "string", "Manzil (https://...) yoki qidiruv so'zi")),
            tool("navigate", "Xaritada manzilga yo'l ko'rsatishni boshlaydi yoki joyni ko'rsatadi.", P("destination", "string", "Manzil yoki joy nomi")),
            tool("set_alarm", "Budilnik qo'yadi.", P("hour", "integer", "Soat 0-23"), P("minute", "integer", "Daqiqa 0-59"), P("label", "string", "Izoh", false)),
            tool("set_timer", "Taymer qo'yadi.", P("seconds", "integer", "Necha soniya"), P("label", "string", "Izoh", false)),
            tool("flashlight", "Fonarni yoqadi yoki o'chiradi.", P("on", "boolean", "true - yoqish, false - o'chirish")),
            tool("volume", "Ovoz balandligini boshqaradi.", P("action", "string", "Amal", options = listOf("up", "down", "set", "mute", "unmute", "silent", "vibrate", "normal")),
                P("level", "integer", "set uchun 0-100 foiz", false)),
            tool("brightness", "Ekran yorqinligini o'rnatadi.", P("level", "integer", "0-100 foiz")),
            tool("media", "Musiqa/video pleerni boshqaradi.", P("action", "string", "Amal", options = listOf("play_pause", "next", "previous", "stop"))),
            tool("open_settings", "Sozlamalar panelini ochadi.", P("panel", "string", "Qaysi panel", options = listOf("wifi", "internet", "bluetooth", "vpn", "hotspot", "volume", "nfc", "display", "battery", "location", "airplane", "sound", "apps", "general"))),
            tool("weather", "Ob-havo: hozirgi va 3 kunlik prognoz. Shahar berilmasa telefon joylashuvi ishlatiladi.", P("city", "string", "Shahar nomi (masalan Toshkent)", false)),
            tool("share_to_app", "Matnni Telegram/WhatsApp/Instagram kabi ilovaga yuborish oynasini ochadi (foydalanuvchi suhbatni tanlaydi).", P("app", "string", "Ilova", options = listOf("telegram", "whatsapp", "instagram", "sms", "any")), P("text", "string", "Matn")),
            tool("calendar_event", "Kalendarga tadbir qo'shish oynasini ochadi.", P("title", "string", "Nomi"), P("start", "string", "Boshlanishi: yyyy-MM-dd HH:mm"), P("minutes", "integer", "Davomiyligi daqiqada", false)),
            tool("camera", "Kamerani ochadi.", P("mode", "string", "photo yoki video", false, listOf("photo", "video"))),
            tool("copy_text", "Matnni buferga nusxalaydi.", P("text", "string", "Matn")),
            tool("add_note", "Eslatma yoki vazifa saqlaydi.", P("text", "string", "Eslatma")),
            tool("list_notes", "Saqlangan eslatmalar."),
            tool("delete_note", "Eslatmani raqami bo'yicha o'chiradi.", P("number", "integer", "1 dan boshlanadigan raqam")),
            tool("remember_fact", "Foydalanuvchi haqida muhim ma'lumotni doimiy eslab qoladi.", P("fact", "string", "Ma'lumot")),
            tool("forget_fact", "Eslab qolingan ma'lumotni o'chiradi.", P("contains", "string", "O'chiriladigan ma'lumotdagi so'z")),
            tool("device_info", "Telefon holati: model, Android versiyasi, xotira (bo'sh joy), RAM, internet turi, batareya harorati."),
            tool("read_call_log", "Qo'ng'iroqlar tarixi: kim qo'ng'iroq qilgan, o'tkazib yuborilganlar.", P("count", "integer", "Nechta (1-15)", false), P("missed_only", "boolean", "Faqat o'tkazib yuborilganlar", false)),
            tool("add_contact", "Yangi kontakt qo'shish oynasini ism va raqam bilan ochadi (foydalanuvchi Saqlash'ni bosadi).", P("name", "string", "Ism"), P("phone", "string", "Telefon raqam")),
            tool("set_reminder", "Vaqtli eslatma yoki rejalashtirilgan buyruq. Vaqti kelganda bildirishnoma chiqadi va Jarvis ovoz chiqarib aytadi. jarvis_command berilsa — o'sha paytda Jarvis shu buyruqni o'zi bajaradi (masalan \"ob-havoni ayt\", \"fonarni yoq\").",
                P("text", "string", "Eslatma matni"), P("in_minutes", "integer", "Necha daqiqadan keyin (yoki at)", false), P("at", "string", "Aniq vaqt: HH:mm yoki yyyy-MM-dd HH:mm", false),
                P("daily", "boolean", "Har kuni takrorlansinmi", false), P("jarvis_command", "string", "Vaqti kelganda bajariladigan buyruq", false)),
            tool("list_reminders", "Rejalashtirilgan eslatmalar ro'yxati."),
            tool("cancel_reminder", "Eslatmani #raqami bo'yicha bekor qiladi.", P("id", "integer", "Eslatma raqami")),
            tool("do_not_disturb", "\"Bezovta qilmaslik\" rejimini yoqadi/o'chiradi.", P("on", "boolean", "Yoqish yoki o'chirish")),
            tool("auto_rotate", "Ekranni avtomatik aylantirishni yoqadi/o'chiradi.", P("on", "boolean", "Yoqish yoki o'chirish")),
            tool("screen_timeout", "Ekran o'chish vaqtini o'rnatadi.", P("seconds", "integer", "Soniya (15-1800)")),
            tool("play_music", "Musiqa ilovasida qo'shiq/ijrochini qidirib ochadi.", P("query", "string", "Qo'shiq yoki ijrochi"), P("app", "string", "Ilova", false, listOf("youtube_music", "spotify", "youtube"))),
            tool("open_chat", "WhatsApp yoki Telegram'da kerakli odam bilan chatni to'g'ridan-to'g'ri ochadi (matn tayyor holda). Keyin yuborish tugmasini tasdiq bilan bos.",
                P("app", "string", "Ilova", options = listOf("whatsapp", "telegram")), P("to", "string", "Kontakt ismi, raqam yoki Telegram @username"), P("text", "string", "Tayyor matn", false)),
            tool("save_routine", "Foydalanuvchining shaxsiy rejimini saqlaydi: nom + ketma-ket buyruqlar (masalan \"Ertalab\": ob-havoni ayt, bildirishnomalarni o'qi, musiqa qo'y).", P("name", "string", "Rejim nomi"), P("steps", "string", "Bajariladigan buyruqlar, ketma-ket")),
            tool("get_routine", "Saqlangan rejimning buyruqlarini oladi (keyin ularni bajar).", P("name", "string", "Rejim nomi")),
            tool("list_routines", "Saqlangan rejimlar ro'yxati."),
            tool("delete_routine", "Rejimni o'chiradi.", P("name", "string", "Rejim nomi")),
            tool("look_at_screen", "Ekranning rasmini (skrinshot) oladi va senga ko'rsatadi. Belgilar, rasmlar, tugmalar matnsiz bo'lsa (TikTok, Instagram) shundan foydalan, keyin tap_at bilan bos. Android 11+."),
            tool("tap_at", "look_at_screen rasmidagi koordinataga bosadi.", P("x", "number", "X (rasm piksellarida)"), P("y", "number", "Y (rasm piksellarida)"), P("long_press", "boolean", "Uzoq bosish", false)),
            tool("swipe_at", "look_at_screen rasmidagi bir nuqtadan boshqasiga suradi (slayder, ro'yxat, video almashtirish).",
                P("x1", "number", "Boshlanish X"), P("y1", "number", "Boshlanish Y"), P("x2", "number", "Tugash X"), P("y2", "number", "Tugash Y")),
            tool("click_element", "read_screen ro'yxatidagi #raqamli elementni bosadi (eng ishonchli usul).", P("number", "integer", "Element raqami"), P("long_press", "boolean", "Uzoq bosish", false)),
            tool("press_enter", "Klaviaturada Enter/Yuborish/Qidirish tugmasini bosadi."),
            tool("screen_action", "Tizim tugmalari: orqaga, uyga, oxirgi ilovalar, bildirishnomalar, tezkor sozlamalar, ekranni bloklash, skrinshot.",
                P("action", "string", "Amal", options = listOf("back", "home", "recents", "notifications", "quick_settings", "lock", "screenshot"))),
            tool("read_screen", "Hozir ekranda ko'rinib turgan matn va tugmalarni o'qiydi. [bosiladi] belgisi bosish mumkin bo'lgan elementni bildiradi."),
            tool("click_on_screen", "Ekrandagi matn yoki tugmani bosadi.", P("text", "string", "Tugma/element matni"), P("long_press", "boolean", "Uzoq bosish", false)),
            tool("type_text", "Ekrandagi yozish maydoniga matn yozadi (avvalgi matn almashtiriladi, append=true bo'lsa qo'shiladi).", P("text", "string", "Matn"), P("field_hint", "string", "Maydon nomi (ixtiyoriy)", false), P("append", "boolean", "Mavjud matn oxiriga qo'shish", false)),
            tool("scroll_screen", "Ekranni suradi.", P("direction", "string", "Yo'nalish", options = listOf("up", "down", "left", "right"))),
            tool("wait", "Ilova yuklanishini kutadi (1-8 soniya).", P("seconds", "integer", "Soniya"))
        ).forEach { a.put(it) }
        if (webSearch) a.put(JSONObject().put("type", "web_search_20250305").put("name", "web_search").put("max_uses", 3))
        return a
    }

    fun label(name: String): String = when (name) {
        "call" -> "Qo'ng'iroq qilyapman..."
        "send_sms" -> "SMS tayyorlayapman..."
        "read_sms", "read_notifications" -> "Xabarlarni o'qiyapman..."
        "open_app", "youtube", "open_url", "play_music", "open_chat" -> "Ochyapman..."
        "set_reminder" -> "Eslatma qo'yyapman..."
        "read_call_log" -> "Qo'ng'iroqlarni ko'ryapman..."
        "weather" -> "Ob-havoni bilyapman..."
        "read_screen", "look_at_screen" -> "Ekranni ko'ryapman..."
        "click_on_screen", "type_text", "scroll_screen", "screen_action", "tap_at", "swipe_at", "click_element", "press_enter" -> "Ekranda ishlayapman..."
        "wait" -> "Kutyapman..."
        else -> "Bajaryapman..."
    }

    // ------------------------------------------------------------------ bajarish
    /** Natija: (matn, rasm base64 yoki null) */
    fun runRich(name: String, a: JSONObject): Pair<String, String?> {
        if (name == "look_at_screen") {
            val (img, info) = acc().screenshot()
            return info to img
        }
        return run(name, a) to null
    }

    fun run(name: String, a: JSONObject): String = when (name) {
        "get_datetime" -> SimpleDateFormat("yyyy-MM-dd, EEEE, HH:mm", Locale("uz")).format(Date())
        "battery" -> battery()
        "find_contact" -> findContacts(a.getString("name")).let { l ->
            if (l.isEmpty()) "Topilmadi" else l.joinToString("\n") { "${it.first}: ${it.second}" }
        }
        "call" -> call(a.getString("target"))
        "send_sms" -> sendSms(a.getString("to"), a.getString("text"), a.optBoolean("confirmed", false))
        "read_sms" -> readSms(a.optInt("count", 5).coerceIn(1, 10))
        "read_notifications" -> readNotifications(a.optInt("count", 8).coerceIn(1, 20))
        "open_app" -> openApp(a.getString("name"))
        "list_apps" -> launcherApps().joinToString(", ") { it.first }
        "youtube" -> start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + enc(a.getString("query")))), "YouTube ochildi")
        "open_url" -> openUrl(a.getString("url_or_query"))
        "navigate" -> navigate(a.getString("destination"))
        "set_alarm" -> start(Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, a.getInt("hour"))
            .putExtra(AlarmClock.EXTRA_MINUTES, a.getInt("minute"))
            .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Jarvis"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Budilnik qo'yildi: ${a.getInt("hour")}:${"%02d".format(a.getInt("minute"))}")
        "set_timer" -> start(Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, a.getInt("seconds").coerceIn(1, 86400))
            .putExtra(AlarmClock.EXTRA_MESSAGE, a.optString("label", "Jarvis"))
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true), "Taymer qo'yildi: ${a.getInt("seconds")} soniya")
        "flashlight" -> flashlight(a.getBoolean("on"))
        "volume" -> volume(a.getString("action"), a.optInt("level", -1))
        "brightness" -> brightness(a.getInt("level"))
        "media" -> media(a.getString("action"))
        "open_settings" -> openSettings(a.getString("panel"))
        "weather" -> weather(a.optString("city", ""))
        "share_to_app" -> share(a.getString("app"), a.getString("text"))
        "calendar_event" -> calendar(a.getString("title"), a.getString("start"), a.optInt("minutes", 60))
        "camera" -> start(Intent(if (a.optString("mode") == "video") MediaStore.INTENT_ACTION_VIDEO_CAMERA else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Kamera ochildi")
        "copy_text" -> {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Jarvis", a.getString("text"))); "Nusxalandi"
        }
        "add_note" -> prefs.list("notes").let { it.add(a.getString("text") + "  (" + SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date()) + ")"); prefs.saveList("notes", it); "Saqlandi. Jami ${it.size} ta" }
        "list_notes" -> prefs.list("notes").let { l -> if (l.isEmpty()) "Eslatmalar yo'q" else l.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n") }
        "delete_note" -> prefs.list("notes").let { l ->
            val i = a.getInt("number") - 1
            if (i !in l.indices) throw Exception("Bunday raqamli eslatma yo'q")
            l.removeAt(i); prefs.saveList("notes", l); "O'chirildi"
        }
        "remember_fact" -> prefs.list("facts").let { it.add(a.getString("fact")); prefs.saveList("facts", it); "Eslab qolindi" }
        "forget_fact" -> prefs.list("facts").let { l ->
            val w = a.getString("contains").lowercase()
            val n = l.filterNot { it.lowercase().contains(w) }
            prefs.saveList("facts", n); "${l.size - n.size} ta ma'lumot o'chirildi"
        }
        "device_info" -> deviceInfo()
        "read_call_log" -> readCallLog(a.optInt("count", 6).coerceIn(1, 15), a.optBoolean("missed_only", false))
        "add_contact" -> start(Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
            .putExtra(ContactsContract.Intents.Insert.NAME, a.getString("name"))
            .putExtra(ContactsContract.Intents.Insert.PHONE, a.getString("phone")), "Kontakt oynasi ochildi, \"Saqlash\"ni bosing")
        "set_reminder" -> setReminder(a)
        "list_reminders" -> Reminders.describe(ctx)
        "cancel_reminder" -> if (Reminders.cancel(ctx, a.getInt("id"))) "Bekor qilindi" else throw Exception("Bunday eslatma yo'q")
        "do_not_disturb" -> dnd(a.getBoolean("on"))
        "auto_rotate" -> { needWrite(); Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (a.getBoolean("on")) 1 else 0); if (a.getBoolean("on")) "Avtomatik aylanish yoqildi" else "Avtomatik aylanish o'chirildi" }
        "screen_timeout" -> { needWrite(); val sec = a.getInt("seconds").coerceIn(15, 1800); Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, sec * 1000); "Ekran $sec soniyada o'chadi" }
        "play_music" -> playMusic(a.getString("query"), a.optString("app", "youtube_music"))
        "open_chat" -> openChat(a.getString("app"), a.getString("to"), a.optString("text", ""))
        "save_routine" -> routines().let { r -> val n = a.getString("name").trim(); r.removeAll { it.substringBefore("|||").equals(n, true) }; r.add(n + "|||" + a.getString("steps")); prefs.saveList("routines", r); "\"$n\" rejimi saqlandi" }
        "get_routine" -> routines().firstOrNull { it.substringBefore("|||").equals(a.getString("name").trim(), true) }?.substringAfter("|||")
            ?: throw Exception("Bunday rejim yo'q. Mavjudlari: " + routines().joinToString { it.substringBefore("|||") })
        "list_routines" -> routines().let { r -> if (r.isEmpty()) "Rejimlar yo'q" else r.joinToString("\n") { "${it.substringBefore("|||")}: ${it.substringAfter("|||")}" } }
        "delete_routine" -> routines().let { r -> val ok = r.removeAll { it.substringBefore("|||").equals(a.getString("name").trim(), true) }; prefs.saveList("routines", r); if (ok) "O'chirildi" else throw Exception("Bunday rejim yo'q") }
        "screen_action" -> acc().global(a.getString("action"))
        "read_screen" -> acc().readScreen()
        "click_on_screen" -> acc().clickText(a.getString("text"), a.optBoolean("long_press", false))
        "type_text" -> acc().typeText(a.getString("text"), a.optString("field_hint", ""), a.optBoolean("append", false))
        "tap_at" -> acc().tapAt(a.getDouble("x").toFloat(), a.getDouble("y").toFloat(), a.optBoolean("long_press", false))
        "swipe_at" -> acc().swipeAt(a.getDouble("x1").toFloat(), a.getDouble("y1").toFloat(), a.getDouble("x2").toFloat(), a.getDouble("y2").toFloat())
        "click_element" -> acc().clickElement(a.getInt("number"), a.optBoolean("long_press", false))
        "press_enter" -> acc().pressEnter()
        "scroll_screen" -> acc().swipe(a.getString("direction"))
        "wait" -> { Thread.sleep(a.optInt("seconds", 2).coerceIn(1, 8) * 1000L); "Kutildi" }
        else -> throw Exception("Noma'lum buyruq: $name")
    }

    // ------------------------------------------------------------------ yordamchilar
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun need(p: String, what: String) { if (!has(p)) throw Exception("$what uchun ruxsat berilmagan. Jarvis sozlamalarida 'Ruxsatlarni berish' tugmasini bosing.") }

    private fun start(i: Intent, ok: String): String {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(i); ok } catch (e: Exception) { throw Exception("Buni bajaradigan ilova topilmadi") }
    }

    private fun acc(): JarvisAccessibility = JarvisAccessibility.instance
        ?: throw Exception("Ekranni boshqarish yoqilmagan. Sozlamalar > Maxsus imkoniyatlar (Accessibility) > Jarvis ni yoqing.")

    private fun battery(): String {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return "Batareya: $pct%, " + if (bm.isCharging) "quvvatlanmoqda" else "quvvatlanmayapti"
    }

    private fun findContacts(q: String): List<Pair<String, String>> {
        need(Manifest.permission.READ_CONTACTS, "Kontaktlar")
        val out = LinkedHashMap<String, String>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        ctx.contentResolver.query(uri, cols, "${cols[0]} LIKE ?", arrayOf("%${q.trim()}%"), cols[0])?.use { c ->
            while (c.moveToNext() && out.size < 12) {
                val num = c.getString(1)?.replace(" ", "")
                if (num != null) out[num] = c.getString(0) ?: num
            }
        }
        return out.map { it.value to it.key }
    }

    private fun resolveNumber(target: String): Pair<String, String> {
        if (PhoneText.isNumber(target)) {
            val num = PhoneText.normalize(target)
            return contactName(num) to num
        }
        val list = findContacts(target)
        if (list.isEmpty()) throw Exception("'$target' kontaktlarda topilmadi")
        val names = list.map { it.first }.distinct()
        if (names.size > 1) {
            val exact = list.filter { it.first.equals(target.trim(), ignoreCase = true) }
            if (exact.map { it.first }.distinct().size == 1) return exact.first()
            throw Exception("Bir nechta mos kontakt bor: " + list.joinToString("; ") { "${it.first} ${it.second}" } + ". Qaysi biri ekanini so'ra.")
        }
        return list.first()
    }

    private fun call(target: String): String {
        val (name, num) = resolveNumber(target)
        return if (has(Manifest.permission.CALL_PHONE)) {
            start(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(num))), "$name ($num) ga qo'ng'iroq qilinmoqda")
        } else {
            start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num))), "Qo'ng'iroq ruxsati yo'q, raqam terish oynasi ochildi: $name")
        }
    }

    /**
     * SMS ikki bosqichda: avval confirmed=false — dastur matn va qabul qiluvchini eslab qoladi;
     * faqat aynan o'sha SMS 5 daqiqa ichida confirmed=true bilan kelsa yuboriladi.
     * Shunday qilib AI foydalanuvchidan so'ramasdan SMS yubora olmaydi.
     */
    private fun sendSms(to: String, text: String, confirmed: Boolean): String {
        val (name, num) = resolveNumber(to)
        val p = pendingSms
        val ok = confirmed && p != null && PhoneText.same(p.number, num) && p.text == text &&
            System.currentTimeMillis() - p.time < 5 * 60_000
        if (!ok) {
            pendingSms = PendingSms(num, text, System.currentTimeMillis())
            return "TASDIQ KERAK: \"$text\" matni $name ($num) ga yuboriladi. Foydalanuvchiga aytib so'ra; u ha desa AYNAN shu matn va qabul qiluvchi bilan confirmed=true qilib qayta chaqir."
        }
        need(Manifest.permission.SEND_SMS, "SMS yuborish")
        @Suppress("DEPRECATION")
        val sms = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
        sms.sendMultipartTextMessage(num, null, sms.divideMessage(text), null, null)
        pendingSms = null
        return "SMS yuborildi: $name ($num)"
    }

    private fun contactName(number: String): String {
        if (!has(Manifest.permission.READ_CONTACTS)) return number
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else number
            } ?: number
        } catch (e: Exception) { number }
    }

    private fun readSms(count: Int): String {
        need(Manifest.permission.READ_SMS, "SMS o'qish")
        val out = mutableListOf<String>()
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.US)
        ctx.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null, null, Telephony.Sms.DATE + " DESC"
        )?.use { c ->
            while (c.moveToNext() && out.size < count) {
                out.add("[${fmt.format(Date(c.getLong(2)))}] ${contactName(c.getString(0) ?: "?")}: ${c.getString(1)}")
            }
        }
        return if (out.isEmpty()) "SMS yo'q" else out.joinToString("\n")
    }

    private fun readNotifications(count: Int): String {
        if (!NotifListener.connected) throw Exception("Bildirishnomalarni o'qish ruxsati yo'q. Jarvis sozlamalarida 'Bildirishnomalarga ruxsat' tugmasini bosing.")
        val l = NotifListener.items.take(count)
        return if (l.isEmpty()) "Yangi bildirishnoma yo'q" else l.joinToString("\n")
    }

    private fun launcherApps(): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    private val aliases = mapOf(
        "telegram" to "org.telegram.messenger", "youtube" to "com.google.android.youtube",
        "instagram" to "com.instagram.android", "whatsapp" to "com.whatsapp",
        "kamera" to "camera", "camera" to "camera", "kalkulyator" to "calculator",
        "galereya" to "gallery", "rasmlar" to "photos", "soat" to "clock", "budilnik" to "clock",
        "sozlamalar" to "settings", "xarita" to "maps", "musiqa" to "music", "kontaktlar" to "contacts",
        "brauzer" to "chrome", "xabarlar" to "messaging", "telefon" to "dialer", "tiktok" to "musically",
        "tik tok" to "musically", "capcut" to "lemon.lvoverseas", "facebook" to "com.facebook.katana",
        "vpn" to "vpn", "imo" to "com.imo.android", "snapchat" to "snapchat", "likee" to "likee"
    )

    private fun openApp(name: String): String {
        val q = name.trim().lowercase()
        val apps = launcherApps()
        val alias = aliases[q]
        val hit = apps.firstOrNull { it.first.lowercase() == q }
            ?: alias?.let { a -> apps.firstOrNull { it.second == a } ?: apps.firstOrNull { it.second.contains(a) || it.first.lowercase().contains(a) } }
            ?: apps.firstOrNull { it.first.lowercase().startsWith(q) }
            ?: apps.firstOrNull { it.first.lowercase().contains(q) || it.second.lowercase().contains(q.replace(" ", "")) }
            ?: throw Exception("'$name' ilovasi topilmadi. O'xshashlari: " + apps.filter { s -> q.take(3).let { s.first.lowercase().contains(it) } }.take(5).joinToString { it.first })
        val launch = ctx.packageManager.getLaunchIntentForPackage(hit.second) ?: throw Exception("${hit.first} ochilmadi")
        return start(launch, "${hit.first} ochildi")
    }

    private fun openUrl(s: String): String {
        val t = s.trim()
        val url = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> "https://www.google.com/search?q=" + enc(t)
        }
        return start(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Ochildi: $url")
    }

    private fun navigate(dest: String): String {
        val maps = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + enc(dest))).setPackage("com.google.android.apps.maps")
        if (maps.resolveActivity(ctx.packageManager) != null) return start(maps, "Yo'l ko'rsatish boshlandi: $dest")
        val yandex = Intent(Intent.ACTION_VIEW, Uri.parse("yandexnavi://map_search?text=" + enc(dest)))
        if (yandex.resolveActivity(ctx.packageManager) != null) return start(yandex, "Yandex Navigatorda ochildi: $dest")
        return start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + enc(dest))), "Xaritada ochildi: $dest")
    }

    private fun flashlight(on: Boolean): String {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: throw Exception("Bu telefonda fonar topilmadi")
        cm.setTorchMode(id, on)
        return if (on) "Fonar yoqildi" else "Fonar o'chirildi"
    }

    private fun volume(action: String, level: Int): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val s = AudioManager.STREAM_MUSIC
        val f = AudioManager.FLAG_SHOW_UI
        try {
            when (action) {
                "up" -> repeat(2) { am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, f) }
                "down" -> repeat(2) { am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, f) }
                "mute" -> am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, f)
                "unmute" -> am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, f)
                "set" -> am.setStreamVolume(s, (am.getStreamMaxVolume(s) * level.coerceIn(0, 100) / 100.0).toInt(), f)
                "silent", "vibrate", "normal" -> {
                    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (action == "silent" && !nm.isNotificationPolicyAccessGranted) {
                        start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "")
                        throw Exception("Ovozsiz rejim uchun 'Bezovta qilmaslik' ruxsati kerak, sozlamalar ochildi — Jarvis'ga ruxsat bering")
                    }
                    am.ringerMode = when (action) {
                        "silent" -> AudioManager.RINGER_MODE_SILENT
                        "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                        else -> AudioManager.RINGER_MODE_NORMAL
                    }
                }
            }
        } catch (e: SecurityException) {
            throw Exception("Tizim bu amalga ruxsat bermadi")
        }
        val pct = am.getStreamVolume(s) * 100 / maxOf(1, am.getStreamMaxVolume(s))
        return "Bajarildi. Media ovozi: $pct%"
    }

    private fun brightness(level: Int): String {
        if (!Settings.System.canWrite(ctx)) {
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)), "")
            throw Exception("Yorqinlikni o'zgartirish uchun ruxsat kerak. Ochilgan oynada Jarvis'ga ruxsat bering va qayta so'rang")
        }
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (level.coerceIn(0, 100) * 255 / 100).coerceAtLeast(5))
        return "Yorqinlik $level% ga o'rnatildi"
    }

    private fun media(action: String): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val code = when (action) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return "Bajarildi"
    }

    private fun openSettings(panel: String): String {
        val q = Build.VERSION.SDK_INT >= 29
        val action = when (panel) {
            "wifi" -> if (q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "internet" -> if (q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            "volume" -> if (q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
            "nfc" -> if (q) Settings.Panel.ACTION_NFC else Settings.ACTION_NFC_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "vpn" -> Settings.ACTION_VPN_SETTINGS
            "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return start(Intent(action), "$panel sozlamalari ochildi")
    }

    @Suppress("MissingPermission")
    private fun lastLocation(): Location? {
        if (!has(Manifest.permission.ACCESS_COARSE_LOCATION) && !has(Manifest.permission.ACCESS_FINE_LOCATION)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        } catch (e: SecurityException) { null }
    }

    private fun weather(city: String): String {
        var lat: Double
        var lon: Double
        var place: String
        if (city.isNotBlank()) {
            val g = Http.get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name=" + enc(city))
            val r = JSONObject(g.body).optJSONArray("results")?.optJSONObject(0) ?: throw Exception("'$city' shahri topilmadi")
            lat = r.getDouble("latitude"); lon = r.getDouble("longitude"); place = r.optString("name", city)
        } else {
            val loc = lastLocation()
            if (loc != null) { lat = loc.latitude; lon = loc.longitude; place = "joriy joylashuv" }
            else { lat = 41.2995; lon = 69.2401; place = "Toshkent (joylashuv aniqlanmadi)" }
        }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,precipitation" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=3&timezone=auto"
        val w = Http.get(url)
        if (w.code != 200) throw Exception("Ob-havo xizmati javob bermadi")
        return "Joy: $place\n(weather_code WMO standartida: 0 ochiq, 1-3 bulutli, 45-48 tuman, 51-67 yomg'ir, 71-77 qor, 80-82 jala, 95+ momaqaldiroq)\n" + w.body
    }

    private fun share(app: String, text: String): String {
        val pkg = when (app) {
            "telegram" -> "org.telegram.messenger"
            "whatsapp" -> "com.whatsapp"
            "instagram" -> "com.instagram.android"
            else -> null
        }
        if (app == "sms") return start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", text), "SMS oynasi ochildi")
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        if (pkg != null) {
            i.setPackage(pkg)
            if (i.resolveActivity(ctx.packageManager) != null) return start(i, "$app ochildi, suhbatni tanlang")
            i.setPackage(null)
        }
        return start(Intent.createChooser(i, "Yuborish"), "Yuborish oynasi ochildi")
    }

    private fun calendar(title: String, startStr: String, minutes: Int): String {
        val t = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(startStr)?.time ?: throw Exception("Sana formati noto'g'ri")
        return start(Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, t)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, t + minutes * 60000L), "Kalendar oynasi ochildi, saqlash tugmasini bosing")
    }

    // ------------------------------------------------------------------ 3.2: yangi imkoniyatlar
    private fun routines() = prefs.list("routines")

    private fun needWrite() {
        if (!Settings.System.canWrite(ctx)) {
            start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)), "")
            throw Exception("Buning uchun \"Tizim sozlamalarini o'zgartirish\" ruxsati kerak. Ochilgan oynada Jarvis'ga ruxsat bering va qayta so'rang")
        }
    }

    private fun deviceInfo(): String {
        val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
        val gb = 1024.0 * 1024 * 1024
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "internet yo'q"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "VPN orqali"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobil internet"
            else -> "boshqa"
        }
        val temp = ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0)?.div(10.0)
        return "Telefon: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
            "Xotira: ${"%.1f".format(stat.availableBytes / gb)} GB bo'sh / ${"%.1f".format(stat.totalBytes / gb)} GB\n" +
            "RAM: ${"%.1f".format(mi.availMem / gb)} GB bo'sh / ${"%.1f".format(mi.totalMem / gb)} GB\n" +
            "Internet: $net\n" + battery() + (if (temp != null) ", harorati $temp°C" else "")
    }

    private fun readCallLog(count: Int, missedOnly: Boolean): String {
        need(Manifest.permission.READ_CALL_LOG, "Qo'ng'iroqlar tarixi")
        val out = mutableListOf<String>()
        val f = SimpleDateFormat("dd.MM HH:mm", Locale.US)
        ctx.contentResolver.query(
            android.provider.CallLog.Calls.CONTENT_URI,
            arrayOf(android.provider.CallLog.Calls.NUMBER, android.provider.CallLog.Calls.CACHED_NAME, android.provider.CallLog.Calls.TYPE, android.provider.CallLog.Calls.DATE, android.provider.CallLog.Calls.DURATION),
            if (missedOnly) "${android.provider.CallLog.Calls.TYPE} = ${android.provider.CallLog.Calls.MISSED_TYPE}" else null,
            null, android.provider.CallLog.Calls.DATE + " DESC"
        )?.use { c ->
            while (c.moveToNext() && out.size < count) {
                val type = when (c.getInt(2)) {
                    android.provider.CallLog.Calls.INCOMING_TYPE -> "kiruvchi"
                    android.provider.CallLog.Calls.OUTGOING_TYPE -> "chiquvchi"
                    android.provider.CallLog.Calls.MISSED_TYPE -> "O'TKAZIB YUBORILGAN"
                    android.provider.CallLog.Calls.REJECTED_TYPE -> "rad etilgan"
                    else -> "boshqa"
                }
                val who = c.getString(1)?.takeIf { it.isNotBlank() } ?: c.getString(0) ?: "?"
                out.add("[${f.format(Date(c.getLong(3)))}] $who — $type, ${c.getLong(4)} s")
            }
        }
        return if (out.isEmpty()) "Qo'ng'iroqlar yo'q" else out.joinToString("\n")
    }

    private fun setReminder(a: JSONObject): String {
        val now = System.currentTimeMillis()
        val time: Long = when {
            a.has("in_minutes") -> now + a.getInt("in_minutes").coerceAtLeast(1) * 60_000L
            a.has("at") -> {
                val at = a.getString("at").trim()
                if (at.length <= 5) {
                    val (h, m) = at.split(":").map { it.trim().toInt() }
                    val cal = java.util.Calendar.getInstance().apply {
                        set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m)
                        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                    }
                    if (cal.timeInMillis <= now) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                    cal.timeInMillis
                } else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(at)?.time ?: throw Exception("Vaqt formati noto'g'ri")
            }
            else -> throw Exception("in_minutes yoki at berilishi kerak")
        }
        if (time <= now) throw Exception("Bu vaqt allaqachon o'tib ketgan")
        val r = Reminders.add(ctx, time, a.optString("text", ""), a.optString("jarvis_command", ""), a.optBoolean("daily", false))
        return "Eslatma #${r.id} qo'yildi: " + SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(time)) + if (r.daily) " (har kuni)" else ""
    }

    private fun dnd(on: Boolean): String {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), "")
            throw Exception("\"Bezovta qilmaslik\" ruxsati kerak, sozlamalar ochildi — Jarvis'ga ruxsat bering")
        }
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        return if (on) "Bezovta qilmaslik yoqildi" else "Bezovta qilmaslik o'chirildi"
    }

    private fun playMusic(q: String, app: String): String {
        val tries = when (app) {
            "spotify" -> listOf(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q))))
            "youtube" -> listOf(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + enc(q))))
            else -> listOf(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + enc(q))).setPackage("com.google.android.apps.youtube.music"),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + enc(q)))
            )
        }
        for (i in tries) {
            if (i.resolveActivity(ctx.packageManager) != null) return start(i, "Musiqa qidiruvi ochildi: $q. Kerakli qo'shiqni bosish uchun ekranga qara")
        }
        return start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + enc(q))), "YouTube'da ochildi: $q")
    }

    private fun openChat(app: String, to: String, text: String): String {
        val t = to.trim()
        if (app == "telegram") {
            val uri = when {
                t.startsWith("@") -> "tg://resolve?domain=" + t.removePrefix("@") + (if (text.isNotBlank()) "&text=" + Uri.encode(text) else "")
                PhoneText.isNumber(t) -> "https://t.me/" + PhoneText.normalize(t).let { if (it.startsWith("+")) it else "+$it" }
                else -> {
                    val (_, num) = resolveNumber(t)
                    "https://t.me/" + num.let { if (it.startsWith("+")) it else "+$it" }
                }
            }
            if (text.isNotBlank() && !t.startsWith("@")) copyQuiet(text)
            return start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)), "Telegram chati ochildi" + if (text.isNotBlank() && !t.startsWith("@")) ". Matn buferga nusxalandi — maydonga type_text bilan yoz" else "")
        }
        val num = if (PhoneText.isNumber(t)) PhoneText.normalize(t) else resolveNumber(t).second
        var digits = num.filter { it.isDigit() }
        if (digits.length == 9) digits = "998$digits" // O'zbekiston raqami, kod yozilmagan
        val uri = "https://wa.me/$digits" + if (text.isNotBlank()) "?text=" + Uri.encode(text) else ""
        return start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)), "WhatsApp chati ochildi, matn tayyor. Yuborishdan oldin tasdiq ol")
    }

    private fun copyQuiet(text: String) {
        try { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Jarvis", text)) } catch (e: Exception) {}
    }
}
