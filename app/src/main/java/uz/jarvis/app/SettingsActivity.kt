package uz.jarvis.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout
    private lateinit var apiKey: EditText
    private lateinit var userName: EditText
    private lateinit var elKey: EditText
    private lateinit var elVoice: EditText
    private lateinit var elModel: EditText
    private lateinit var progressFill: View
    private lateinit var progressRest: View
    private lateinit var progressText: TextView
    private val statusViews = mutableListOf<Pair<TextView, () -> Boolean>>()

    private fun d(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG

        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(8), d(16), d(40)) }
        val sv = ScrollView(this).apply { setBackgroundColor(Ui.BG); fitsSystemWindows = true; isVerticalScrollBarEnabled = false; addView(col) }

        header()
        readinessCard()

        // --- 1. AI
        card(R.drawable.ic_key, "Jarvisning miyasi", "Claude API — Jarvis shu orqali o'ylaydi") { b ->
            b.addView(Ui.text(this, "console.anthropic.com saytida ro'yxatdan o'ting, Billing bo'limida balansni to'ldiring (5$ dan) va API Keys bo'limidan kalit oling. Kalit telefonda shifrlangan holda saqlanadi.", 13.5f, Ui.MUTED), lp(4))
            b.addView(link("Kalit olish sahifasini ochish", "https://console.anthropic.com/settings/keys"), lp(6))
            apiKey = Ui.edit(this, "sk-ant-...", prefs.apiKey, true)
            b.addView(apiKey, lp(8))
            b.addView(label("Model"), lp(16))
            options(b, listOf(
                Triple("claude-sonnet-5-5", "Sonnet", "Ilovalarda ishlash uchun tavsiya etiladi"),
                Triple("claude-haiku-5-5", "Haiku", "Tez va arzon — oddiy savol va buyruqlar"),
                Triple("claude-opus-5-5", "Opus", "Eng kuchli, lekin qimmatroq")
            ), prefs.model) { prefs.model = it }
        }

        // --- 2. Til
        card(R.drawable.ic_globe, "Til va murojaat", "Jarvis qaysi tilda gaplashsin") { b ->
            options(b, listOf(
                Triple("uz", "O'zbekcha", null),
                Triple("en", "English", null),
                Triple("ru", "Русский", null)
            ), prefs.lang) { prefs.lang = it }
            b.addView(label("Sizni qanday chaqirsin"), lp(16))
            userName = Ui.edit(this, "ser, xo'jayin yoki ismingiz", prefs.userName)
            b.addView(userName, lp(8))
        }

        // --- 3. Ovoz
        card(R.drawable.ic_voice, "Ovoz", "Gapirish va tinglash") { b ->
            b.addView(Ui.switch(this, "Javoblarni ovoz chiqarib aytish", prefs.speakAnswers) { prefs.speakAnswers = it })
            b.addView(Ui.switch(this, "Jarvis savol bersa, javobimni o'zi tinglasin", prefs.autoContinue) { prefs.autoContinue = it })
            b.addView(divider(), LinearLayout.LayoutParams(-1, 1).apply { topMargin = d(8) })
            b.addView(Ui.text(this, "Filmdagidek ovoz (ixtiyoriy)", 15f, Ui.INK, true), lp(12))
            b.addView(Ui.text(this, "ElevenLabs kaliti bo'lsa, Jarvis jonli, chiroyli ovozda gapiradi. Bo'sh qolsa — telefonning o'z ovozi.", 13.5f, Ui.MUTED), lp(4))
            b.addView(link("ElevenLabs kalit olish", "https://elevenlabs.io/app/settings/api-keys"), lp(6))
            elKey = Ui.edit(this, "ElevenLabs API kalit", prefs.elevenKey, true)
            b.addView(elKey, lp(8))
            b.addView(label("Ovoz ID (standart: Daniel — britaniyalik erkak ovozi)"), lp(12))
            elVoice = Ui.edit(this, "Voice ID", prefs.elevenVoice)
            b.addView(elVoice, lp(6))
            b.addView(label("Model"), lp(12))
            elModel = Ui.edit(this, "eleven_v3", prefs.elevenModel)
            b.addView(elModel, lp(6))
        }

        // --- 4. Imkoniyatlar
        card(R.drawable.ic_bolt, "Imkoniyatlar", "Jarvisni qanday chaqirasiz") { b ->
            b.addView(Ui.switch(this, "\"Jarvis\" deb chaqirish (har qanday ilovada)", prefs.wakeWord) { on -> prefs.wakeWord = on; micThenSync() })
            b.addView(Ui.switch(this, "Suzuvchi Jarvis shari (ilovalar ustida)", prefs.floatingBubble) { on -> prefs.floatingBubble = on; micThenSync() })
            b.addView(Ui.switch(this, "Internetdan qidirish (yangiliklar, kurslar)", prefs.webSearch) { prefs.webSearch = it })
            b.addView(Ui.text(this, "Fonda tinglash batareyani ko'proq sarflaydi va ba'zi telefonlarda qisqa \"bip\" chiqaradi. Tezkor panelga (yuqoridan torting → qalam) \"Jarvis\" plitkasini ham qo'shishingiz mumkin.", 13f, Ui.MUTED), lp(8))
        }

        // --- 5. Ruxsatlar
        card(R.drawable.ic_shield, "Ruxsatlar", "Jarvis telefonni boshqarishi uchun. Bosing — sozlama ochiladi") { b ->
            perm(b, "Asosiy ruxsatlar", "Mikrofon, kontakt, qo'ng'iroq, SMS, joylashuv, qo'ng'iroqlar tarixi", { basicGranted() }) {
                val l = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE,
                    Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.READ_CALL_LOG)
                if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
                val missing = l.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
                when {
                    missing.isEmpty() -> toast("Hammasi berilgan")
                    prefs.asked && missing.none { shouldShowRequestPermissionRationale(it) } -> {
                        toast("Ilova ma'lumotlari > Ruxsatlar bo'limida yoqing"); openAppDetails()
                    }
                    else -> { prefs.asked = true; requestPermissions(missing.toTypedArray(), 3) }
                }
            }
            perm(b, "Ekranni boshqarish", "Ilovalarda bosish, yozish, ko'rish — SHART", { JarvisAccessibility.instance != null }) {
                toast("Ro'yxatdan \"Jarvis\"ni toping va yoqing (ba'zan \"O'rnatilgan ilovalar\" ichida)")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            perm(b, "Ilovalar ustida ochilish", "Suzuvchi Jarvis uchun — SHART", { Settings.canDrawOverlays(this) }) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            perm(b, "Bildirishnomalarni o'qish", "Telegram, WhatsApp, Instagram xabarlari", { Readiness.notificationAccess(this) }) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            perm(b, "Aniq vaqtli eslatmalar", "Eslatmalar daqiqasiga aniq chalinishi uchun", { Build.VERSION.SDK_INT < 31 || (getSystemService(ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms() }) {
                if (Build.VERSION.SDK_INT >= 31) startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
            perm(b, "Tizim sozlamalari", "Yorqinlik, aylanish, ekran vaqtini ovoz bilan o'zgartirish", { Settings.System.canWrite(this) }) {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            }
            perm(b, "Bezovta qilmaslik", "Ovozsiz rejimni yoqish uchun", { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted }) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
            perm(b, "Batareya cheklovi", "Fonda to'xtab qolmasligi uchun", { (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName) }) {
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                } catch (e: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
            b.addView(Ui.text(this, "Android 13+: \"Ekranni boshqarish\" bloklangan bo'lsa — Sozlamalar → Ilovalar → Jarvis → ⋮ → \"Cheklangan sozlamalarga ruxsat berish\".", 12.5f, Ui.MUTED), lp(10))
        }

        // --- 6. Xotira
        card(R.drawable.ic_memory, "Xotira", "Jarvis eslab qolganlar telefonning o'zida saqlanadi") { b ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(Ui.button(this, "Suhbat", Ui.PANEL2) { prefs.clearHistory(); toast("Suhbat tozalandi") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = d(6) })
            row.addView(Ui.button(this, "Ma'lumotlar", Ui.PANEL2) { prefs.saveList("facts", emptyList()); toast("Tozalandi") }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = d(6) })
            row.addView(Ui.button(this, "Eslatmalar", Ui.PANEL2) { prefs.saveList("notes", emptyList()); toast("Tozalandi") }, LinearLayout.LayoutParams(0, -2, 1f))
            b.addView(Ui.text(this, "Tozalash:", 13f, Ui.MUTED), lp(2))
            b.addView(row, lp(8))
        }

        // --- 7. Diagnostika
        val crash = JarvisApp.crashFile(this)
        if (crash.exists()) {
            card(R.drawable.ic_bug, "Oxirgi xato", "Dasturchiga yuborish uchun nusxa oling") { b ->
                val txt = crash.readText()
                b.addView(Ui.text(this, txt.take(1200), 11.5f, Ui.MUTED).apply {
                    setTextIsSelectable(true); typeface = android.graphics.Typeface.MONOSPACE
                    background = Ui.box(Ui.BG2, 10, this@SettingsActivity); setPadding(d(10), d(10), d(10), d(10))
                }, lp(4))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(Ui.button(this, "Nusxa olish", Ui.CYAN, Ui.ON_CYAN) {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Jarvis xato", txt))
                    toast("Nusxalandi")
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = d(8) })
                row.addView(Ui.button(this, "O'chirish", Ui.PANEL2) { crash.delete(); recreate() }, LinearLayout.LayoutParams(0, -2, 1f))
                b.addView(row, lp(10))
            }
        }

        col.addView(Ui.button(this, "Saqlash", Ui.CYAN, Ui.ON_CYAN) { finish() }, lp(22))
        col.addView(Ui.text(this, "Jarvis ${versionName()}", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }, lp(14))
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        WakeService.sync(this)
    }

    override fun onPause() {
        super.onPause()
        prefs.apiKey = apiKey.text.toString()
        prefs.userName = userName.text.toString()
        prefs.elevenKey = elKey.text.toString()
        prefs.elevenVoice = elVoice.text.toString().ifBlank { "onwK4e9ZLuTAKqWW03F9" }
        prefs.elevenModel = elModel.text.toString().ifBlank { "eleven_v3" }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        WakeService.sync(this)
        refreshStatus()
    }

    // ------------------------------------------------------------------ bo'limlar
    private fun header() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(6), 0, d(6)) }
        row.addView(Ui.iconButton(this, R.drawable.ic_back, 44, Ui.PANEL, Ui.INK, "Orqaga", Ui.LINE) { finish() })
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, 0, 0) }
        t.addView(Ui.text(this, "Sozlamalar", 24f, Ui.INK).apply { typeface = Ui.DISPLAY })
        t.addView(Ui.text(this, "Jarvisni o'zingizga moslang", 13f, Ui.MUTED))
        row.addView(t)
        col.addView(row)
    }

    private fun readinessCard() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(this@SettingsActivity, 20, android.graphics.Color.parseColor("#0E2A40"), Ui.PANEL, stroke = Ui.alpha(Ui.CYAN, 80))
            setPadding(d(16), d(16), d(16), d(16))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(Ui.text(this, "Jarvis tayyorligi", 16f, Ui.INK, true), LinearLayout.LayoutParams(0, -2, 1f))
        progressText = Ui.text(this, "", 16f, Ui.CYAN, true)
        top.addView(progressText)
        card.addView(top)
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = Ui.box(Ui.BG2, 6, this@SettingsActivity) }
        progressFill = View(this).apply { background = Ui.gradient(this@SettingsActivity, 6, Ui.CYAN_DEEP, Ui.CYAN) }
        progressRest = View(this)
        bar.addView(progressFill, LinearLayout.LayoutParams(0, -1, 1f))
        bar.addView(progressRest, LinearLayout.LayoutParams(0, -1, 1f))
        card.addView(bar, LinearLayout.LayoutParams(-1, d(10)).apply { topMargin = d(12) })
        card.addView(Ui.text(this, "Hammasi yashil bo'lsa — Jarvis istalgan ilovada to'liq ishlaydi.", 13f, Ui.MUTED), lp(10))
        col.addView(card, lp(10))
    }

    private fun card(icon: Int, title: String, subtitle: String, fill: (LinearLayout) -> Unit) {
        val (card, body) = Ui.card(this, icon, title, subtitle)
        fill(body)
        col.addView(card, lp(14))
    }

    /** Variant kartalari (radio o'rniga): tanlangani ko'k chegara va belgi bilan */
    private fun options(parent: LinearLayout, items: List<Triple<String, String, String?>>, current: String, onPick: (String) -> Unit) {
        val views = mutableListOf<Pair<String, LinearLayout>>()
        var selected = if (items.any { it.first == current }) current else items.first().first
        fun paint() {
            views.forEach { (key, v) ->
                val on = key == selected
                v.background = Ui.ripple(Ui.box(if (on) Ui.alpha(Ui.CYAN, 22) else Ui.BG2, 14, this, if (on) Ui.CYAN else Ui.LINE))
                (v.getChildAt(1) as FrameLayout).getChildAt(0).visibility = if (on) View.VISIBLE else View.INVISIBLE
            }
        }
        items.forEach { (key, title, desc) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(d(14), d(12), d(12), d(12))
                isClickable = true
                minimumHeight = d(52)
            }
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(Ui.text(this, title, 15f, Ui.INK).apply { typeface = Ui.MEDIUM })
            if (desc != null) texts.addView(Ui.text(this, desc, 12.5f, Ui.MUTED))
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            val checkBox = FrameLayout(this)
            checkBox.addView(Ui.icon(this, R.drawable.ic_check, Ui.CYAN, 20), FrameLayout.LayoutParams(d(20), d(20)))
            row.addView(checkBox)
            row.setOnClickListener { selected = key; onPick(key); paint() }
            views.add(key to row)
            parent.addView(row, lp(8))
        }
        paint()
    }

    private fun perm(parent: LinearLayout, title: String, desc: String, check: () -> Boolean, open: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(14), d(12), d(12), d(12))
            background = Ui.ripple(Ui.box(Ui.BG2, 14, this@SettingsActivity, Ui.LINE))
            isClickable = true
            setOnClickListener { try { open() } catch (e: Exception) { openAppDetails() } }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(Ui.text(this, title, 15f, Ui.INK).apply { typeface = Ui.MEDIUM })
        texts.addView(Ui.text(this, desc, 12.5f, Ui.MUTED))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val st = Ui.pill(this, "", Ui.ORANGE)
        row.addView(st, LinearLayout.LayoutParams(-2, -2).apply { marginStart = d(8) })
        statusViews.add(st to check)
        parent.addView(row, lp(8))
    }

    private fun refreshStatus() {
        statusViews.forEach { (tv, ok) ->
            val on = try { ok() } catch (e: Exception) { false }
            Ui.setPill(tv, if (on) "Yoqilgan" else "Yoqish", if (on) Ui.GREEN else Ui.ORANGE)
        }
        val checks = Readiness.checks(this)
        val done = checks.count { it.ok }
        progressText.text = "$done / ${checks.size}"
        (progressFill.layoutParams as LinearLayout.LayoutParams).weight = done.toFloat()
        (progressRest.layoutParams as LinearLayout.LayoutParams).weight = (checks.size - done).toFloat()
        progressFill.visibility = if (done == 0) View.GONE else View.VISIBLE
        progressFill.requestLayout()
    }

    // ------------------------------------------------------------------ yordamchilar
    private fun micThenSync() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 5)
        else WakeService.sync(this)
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) { "" }

    private fun basicGranted() = listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS)
        .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun openAppDetails() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = d(top) }
    private fun label(t: String) = Ui.text(this, t, 13f, Ui.MUTED).apply { typeface = Ui.MEDIUM }
    private fun divider() = View(this).apply { setBackgroundColor(Ui.LINE); layoutParams = LinearLayout.LayoutParams(-1, 1) }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun link(t: String, url: String) = Ui.text(this, "$t  ›", 14.5f, Ui.CYAN).apply {
        typeface = Ui.MEDIUM
        setPadding(0, d(6), 0, d(6))
        setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {} }
    }
}
