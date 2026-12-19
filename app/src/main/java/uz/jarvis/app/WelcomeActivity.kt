package uz.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/**
 * Birinchi ochilishdagi tanishtiruv: 5 qadam.
 * 1) Salomlashish  2) Ism va til  3) API kalit (tekshiruv bilan)  4) Ruxsatlar  5) Chaqirish usuli
 */
class WelcomeActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var content: LinearLayout
    private lateinit var dots: LinearLayout
    private lateinit var primary: TextView
    private lateinit var secondary: TextView
    private var step = 0
    private val steps = 5
    private val worker = Executors.newSingleThreadExecutor()
    private val permRows = mutableListOf<Pair<TextView, () -> Boolean>>()

    private var nameField: EditText? = null
    private var keyField: EditText? = null

    private fun d(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        step = savedInstanceState?.getInt("step") ?: 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(android.graphics.Color.parseColor("#081A2A"), Ui.BG, Ui.BG)
            )
        }
        dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, d(18), 0, d(6)) }
        root.addView(dots)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(22), d(8), d(22), d(16)) }
        root.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(22), d(8), d(22), d(20)) }
        primary = Ui.button(this, "Boshlash", Ui.CYAN, Ui.ON_CYAN) { next() }.apply { textSize = 16f; minHeight = d(54) }
        secondary = Ui.text(this, "", 14f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; typeface = Ui.MEDIUM; setPadding(0, d(14), 0, d(4))
            setOnClickListener { skip() }
        }
        buttons.addView(primary, LinearLayout.LayoutParams(-1, -2))
        buttons.addView(secondary, LinearLayout.LayoutParams(-1, -2))
        root.addView(buttons)
        setContentView(root)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        saveFields()
        outState.putInt("step", step)
    }

    override fun onResume() {
        super.onResume()
        refreshPerms()
    }

    override fun onDestroy() { worker.shutdown(); super.onDestroy() }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshPerms()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step > 0) { saveFields(); step--; render() } else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ------------------------------------------------------------------ navigatsiya
    private fun next() {
        saveFields()
        if (step < steps - 1) { step++; render() } else finishOnboarding()
    }

    private fun skip() {
        saveFields()
        if (step == steps - 1) finishOnboarding() else { step++; render() }
    }

    private fun finishOnboarding() {
        prefs.onboarded = true
        WakeService.sync(this)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun saveFields() {
        nameField?.let { prefs.userName = it.text.toString().ifBlank { "ser" } }
        keyField?.let { if (it.text.isNotBlank()) prefs.apiKey = it.text.toString() }
    }

    private fun render() {
        content.removeAllViews()
        permRows.clear()
        nameField = null; keyField = null
        dots.removeAllViews()
        for (i in 0 until steps) {
            dots.addView(View(this).apply { background = Ui.box(if (i <= step) Ui.CYAN else Ui.LINE, 4, this@WelcomeActivity) },
                LinearLayout.LayoutParams(d(if (i == step) 26 else 8), d(8)).apply { marginStart = d(3); marginEnd = d(3) })
        }
        when (step) {
            0 -> welcome()
            1 -> about()
            2 -> apiKey()
            3 -> permissions()
            else -> calling()
        }
        Ui.appear(content)
    }

    private fun title(t: String, sub: String) {
        content.addView(Ui.text(this, t, 28f, Ui.INK).apply { typeface = Ui.DISPLAY; setLineSpacing(0f, 1.05f) }, lp(8))
        content.addView(Ui.text(this, sub, 15.5f, Ui.MUTED), lp(8))
    }

    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = d(top) }

    // ------------------------------------------------------------------ 1. salomlashish
    private fun welcome() {
        content.addView(OrbView(this), LinearLayout.LayoutParams(-1, d(220)).apply { topMargin = d(4) })
        title("Salom, men Jarvis", "Telefoningizdagi shaxsiy aqlli yordamchi. Ovozingiz bilan buyruq bering — men bajaraman.")
        listOf(
            Triple(R.drawable.ic_mic, "Ovoz bilan boshqaring", "Qo'ng'iroq, SMS, fonar, budilnik, musiqa va yana 50 dan ortiq amal"),
            Triple(R.drawable.ic_bolt, "Ilovalar ichida ishlayman", "TikTok, Instagram, Telegram — ekranni ko'rib, o'zim bosaman"),
            Triple(R.drawable.ic_shield, "Xavfsiz", "Yuborish va joylashdan oldin doim so'rayman. Kalitlar shifrlangan")
        ).forEach { (ic, t, s) -> feature(ic, t, s) }
        primary.text = "Boshlash"
        secondary.text = ""
    }

    private fun feature(icon: Int, t: String, s: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(FrameLayout(this).apply {
            background = Ui.box(Ui.alpha(Ui.CYAN, 30), 12, this@WelcomeActivity)
            addView(Ui.icon(this@WelcomeActivity, icon, Ui.CYAN, 20), FrameLayout.LayoutParams(d(20), d(20), Gravity.CENTER))
        }, LinearLayout.LayoutParams(d(42), d(42)))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(14), 0, 0, 0) }
        col.addView(Ui.text(this, t, 15.5f, Ui.INK).apply { typeface = Ui.MEDIUM })
        col.addView(Ui.text(this, s, 13f, Ui.MUTED))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(row, lp(18))
    }

    // ------------------------------------------------------------------ 2. ism va til
    private fun about() {
        title("Tanishaylik", "Sizga qanday murojaat qilay va qaysi tilda gaplashamiz?")
        content.addView(Ui.text(this, "Sizni qanday chaqiray", 13f, Ui.MUTED).apply { typeface = Ui.MEDIUM }, lp(22))
        nameField = Ui.edit(this, "ser, xo'jayin yoki ismingiz", prefs.userName)
        content.addView(nameField, lp(8))
        content.addView(Ui.text(this, "Til", 13f, Ui.MUTED).apply { typeface = Ui.MEDIUM }, lp(22))
        val opts = listOf("uz" to "O'zbekcha", "en" to "English", "ru" to "Русский")
        val rows = mutableListOf<Pair<String, TextView>>()
        fun paint() = rows.forEach { (k, v) ->
            val on = k == prefs.lang
            v.background = Ui.ripple(Ui.box(if (on) Ui.alpha(Ui.CYAN, 22) else Ui.BG2, 14, this, if (on) Ui.CYAN else Ui.LINE))
            v.setTextColor(if (on) Ui.CYAN else Ui.INK)
        }
        opts.forEach { (k, t) ->
            val v = Ui.text(this, t, 16f).apply {
                typeface = Ui.MEDIUM; setPadding(d(16), d(14), d(16), d(14))
                setOnClickListener { prefs.lang = k; paint() }
            }
            rows.add(k to v)
            content.addView(v, lp(8))
        }
        paint()
        primary.text = "Davom etish"
        secondary.text = ""
    }

    // ------------------------------------------------------------------ 3. API kalit
    private fun apiKey() {
        title("Miyamni ulang", "Men Claude sun'iy intellekti orqali o'ylayman. Buning uchun Claude API kaliti kerak.")
        val steps = listOf(
            "console.anthropic.com saytida ro'yxatdan o'ting",
            "Billing bo'limida balansni to'ldiring (5$ uzoq yetadi)",
            "API Keys → Create Key bosib, kalitni nusxalang va pastga qo'ying"
        )
        steps.forEachIndexed { i, s ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(Ui.text(this, "${i + 1}", 13f, Ui.ON_CYAN, true).apply {
                gravity = Gravity.CENTER; background = Ui.circle(Ui.CYAN)
            }, LinearLayout.LayoutParams(d(24), d(24)))
            row.addView(Ui.text(this, s, 14.5f, Ui.INK).apply { setPadding(d(12), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            content.addView(row, lp(if (i == 0) 20 else 10))
        }
        content.addView(Ui.button(this, "Kalit olish sahifasini ochish", Ui.PANEL2) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys"))) } catch (e: Exception) {}
        }, lp(18))
        keyField = Ui.edit(this, "sk-ant-...", prefs.apiKey, true)
        content.addView(keyField, lp(12))
        val result = Ui.text(this, "", 13.5f, Ui.MUTED)
        content.addView(Ui.button(this, "Kalitni tekshirish", Ui.PANEL2, Ui.CYAN) {
            val k = keyField?.text?.toString()?.trim().orEmpty()
            if (k.isBlank()) { result.text = "Avval kalitni qo'ying"; result.setTextColor(Ui.ORANGE); return@button }
            result.text = "Tekshirilmoqda..."; result.setTextColor(Ui.MUTED)
            worker.execute {
                val (ok, msg) = checkKey(k)
                runOnUiThread {
                    result.text = msg
                    result.setTextColor(if (ok) Ui.GREEN else Ui.ORANGE)
                    if (ok) prefs.apiKey = k
                }
            }
        }, lp(10))
        content.addView(result, lp(8))
        content.addView(Ui.text(this, "Kalit faqat shu telefonda, shifrlangan holda saqlanadi.", 12.5f, Ui.MUTED), lp(10))
        primary.text = "Davom etish"
        secondary.text = "Keyinroq kiritaman"
    }

    /** Bepul so'rov (modellar ro'yxati) bilan kalitni tekshiradi. */
    private fun checkKey(k: String): Pair<Boolean, String> = try {
        val r = Http.get("https://api.anthropic.com/v1/models?limit=1", mapOf("x-api-key" to k, "anthropic-version" to "2023-06-01"))
        when (r.code) {
            200 -> true to "Kalit ishlayapti. Zo'r!"
            401 -> false to "Kalit noto'g'ri. Nusxalashda xato bo'lmaganini tekshiring."
            403 -> false to "Kalitda ruxsat yo'q. Anthropic hisobingizni tekshiring."
            else -> false to "Tekshirib bo'lmadi (kod ${r.code}). Keyinroq urinib ko'ring."
        }
    } catch (e: Exception) { false to "Internetga ulanib bo'lmadi." }

    // ------------------------------------------------------------------ 4. ruxsatlar
    private fun permissions() {
        title("Ruxsatlar", "Telefonni boshqarishim uchun quyidagilarni yoqing. Har birini bosing — kerakli oyna ochiladi.")
        perm("Asosiy ruxsatlar", "Mikrofon, kontaktlar, qo'ng'iroq, SMS, joylashuv", { basic() }) {
            val l = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE,
                Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
            val missing = l.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) return@perm
            if (prefs.asked && missing.none { shouldShowRequestPermissionRationale(it) }) appDetails()
            else { prefs.asked = true; requestPermissions(missing.toTypedArray(), 1) }
        }
        perm("Ilovalar ustida ochilish", "Har qanday ilovada chiqishim uchun", { Settings.canDrawOverlays(this) }) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        perm("Ekranni boshqarish", "Ilovalar ichida bosish va yozish uchun", { JarvisAccessibility.instance != null }) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        perm("Bildirishnomalarni o'qish", "Telegram, WhatsApp xabarlarini o'qib berish", { Readiness.notificationAccess(this) }) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        // Android 13+ "cheklangan sozlama" haqida yordam
        val help = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.box(Ui.alpha(Ui.ORANGE, 22), 14, this@WelcomeActivity, Ui.alpha(Ui.ORANGE, 90))
            setPadding(d(14), d(12), d(14), d(12))
        }
        help.addView(Ui.text(this, "\"Ekranni boshqarish\" yoqilmayaptimi?", 14.5f, Ui.INK).apply { typeface = Ui.MEDIUM })
        help.addView(Ui.text(this, "Android uni bloklagan bo'lsa: pastdagi tugmani bosing → yuqori o'ngdagi ⋮ → \"Cheklangan sozlamalarga ruxsat berish\". Keyin qaytib, qayta yoqing.", 13f, Ui.MUTED), lp(4))
        help.addView(Ui.button(this, "Ilova ma'lumotlarini ochish", Ui.PANEL2, Ui.ORANGE) { appDetails() }, lp(10))
        content.addView(help, lp(16))
        refreshPerms()
        primary.text = "Davom etish"
        secondary.text = "Keyinroq sozlayman"
    }

    private fun perm(t: String, s: String, check: () -> Boolean, open: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(14), d(13), d(12), d(13))
            background = Ui.ripple(Ui.box(Ui.PANEL, 14, this@WelcomeActivity, Ui.LINE))
            isClickable = true
            setOnClickListener { try { open() } catch (e: Exception) { appDetails() } }
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(Ui.text(this, t, 15f, Ui.INK).apply { typeface = Ui.MEDIUM })
        col.addView(Ui.text(this, s, 12.5f, Ui.MUTED))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val pill = Ui.pill(this, "", Ui.ORANGE)
        row.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { marginStart = d(8) })
        permRows.add(pill to check)
        content.addView(row, lp(10))
    }

    private fun refreshPerms() {
        permRows.forEach { (p, ok) ->
            val on = try { ok() } catch (e: Exception) { false }
            Ui.setPill(p, if (on) "Yoqilgan" else "Yoqish", if (on) Ui.GREEN else Ui.ORANGE)
        }
    }

    private fun basic() = listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS)
        .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun appDetails() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    // ------------------------------------------------------------------ 5. chaqirish usuli
    private fun calling() {
        title("Meni qanday chaqirasiz?", "Bir yoki ikkalasini tanlang. Keyin sozlamalardan o'zgartirishingiz mumkin.")
        val (c1, b1) = Ui.card(this, R.drawable.ic_voice, "\"Jarvis\" deb chaqirish", "Telefon ochiq turganda istalgan ilovada")
        b1.addView(Ui.switch(this, "Yoqish", prefs.wakeWord) { prefs.wakeWord = it })
        b1.addView(Ui.text(this, "Fonda tinglaydi: batareyani biroz ko'proq sarflaydi, ba'zi telefonlarda qisqa \"bip\" eshitiladi.", 12.5f, Ui.MUTED), lp(2))
        content.addView(c1, lp(20))
        val (c2, b2) = Ui.card(this, R.drawable.ic_bolt, "Suzuvchi shar", "Ekran chetidagi kichik Jarvis — bosib gapirasiz")
        b2.addView(Ui.switch(this, "Yoqish", prefs.floatingBubble) { prefs.floatingBubble = it })
        content.addView(c2, lp(12))
        content.addView(Ui.text(this, "Yana: tezkor sozlamalar paneliga (yuqoridan pastga torting → qalam belgisi) \"Jarvis\" plitkasini qo'shing.", 13f, Ui.MUTED), lp(14))
        primary.text = "Tayyor"
        secondary.text = ""
    }
}
