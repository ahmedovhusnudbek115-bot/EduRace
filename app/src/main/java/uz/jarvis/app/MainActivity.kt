package uz.jarvis.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

class MainActivity : Activity(), Listener.Callback {

    companion object {
        @Volatile var visible = false
    }

    private lateinit var prefs: Prefs
    private lateinit var brain: Brain
    private lateinit var speaker: Speaker
    private lateinit var listener: Listener
    private val worker = Executors.newSingleThreadExecutor()

    private lateinit var orb: OrbView
    private lateinit var status: TextView
    private lateinit var chat: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var micBtn: android.widget.FrameLayout

    private var busy = false
    private var lastAnswer = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        if (!prefs.onboarded) {
            // Birinchi ochilish — avval tanishtiruv
            startActivity(Intent(this, WelcomeActivity::class.java))
            finish()
            return
        }
        brain = Brain(this)
        speaker = Speaker(this) { onSpeakDone() }
        listener = Listener(this, this)
        window.statusBarColor = android.graphics.Color.parseColor("#081A2A")
        window.navigationBarColor = Ui.BG
        buildUi()

        val h = prefs.history()
        val from = maxOf(0, h.length() - 6)
        for (i in from until h.length()) {
            val m = h.getJSONObject(i)
            bubble(m.optString("content"), m.optString("role") == "user", animate = false)
        }
        if (prefs.apiKey.isBlank()) {
            bubble("Salom! Men Jarvisman — telefoningizdagi shaxsiy yordamchi. Ishga tushishim uchun yuqoridagi to'q sariq bannerni bosib, sozlashni tugating.", false)
        } else if (h.length() == 0) {
            bubble("Salom, ${prefs.userName}. Men tayyorman. Sharni bosib gapiring yoki pastga yozing.", false)
        }

        WakeService.sync(this)
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (!::orb.isInitialized) return
        visible = true
        WakeService.setPaused(true)
        refreshSetupBanner()
    }

    override fun onPause() {
        super.onPause()
        if (!::orb.isInitialized) return
        visible = false
        listener.cancel()
        if (orb.state == OrbView.State.LISTEN) setIdle()
        WakeService.setPaused(false)
    }

    override fun onDestroy() {
        if (!::speaker.isInitialized) { super.onDestroy(); return }
        speaker.shutdown()
        listener.destroy()
        worker.shutdown()
        super.onDestroy()
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        val cmd = i.getStringExtra("command").orEmpty()
        val wake = i.getBooleanExtra("wake", false) || i.action == Intent.ACTION_ASSIST || i.action == Intent.ACTION_VOICE_COMMAND
        i.removeExtra("command"); i.removeExtra("wake")
        if (i.action == Intent.ACTION_ASSIST || i.action == Intent.ACTION_VOICE_COMMAND) i.action = Intent.ACTION_MAIN
        when {
            cmd.length > 1 -> send(cmd)
            wake -> orb.postDelayed({ startListening() }, 350)
        }
    }

    // ------------------------------------------------------------------ UI
    private lateinit var statusDot: View
    private lateinit var orbHint: TextView
    private lateinit var setupBanner: LinearLayout
    private lateinit var setupText: TextView
    private lateinit var inputBox: LinearLayout

    private fun d(v: Int) = Ui.dp(this, v)

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(android.graphics.Color.parseColor("#081A2A"), Ui.BG, Ui.BG)
            )
            fitsSystemWindows = true
        }

        // --- sarlavha: nom + holat nuqtasi + sozlamalar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(20), d(14), d(14), d(4))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(Ui.text(this, "JARVIS", 22f, Ui.INK).apply { typeface = Ui.DISPLAY; letterSpacing = 0.22f })
        val statusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, d(3), 0, 0) }
        statusDot = Ui.dot(this, Ui.GREEN, 7)
        statusRow.addView(statusDot)
        status = Ui.text(this, "Tayyor", 13f, Ui.MUTED).apply { setPadding(d(7), 0, 0, 0); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        statusRow.addView(status)
        titleCol.addView(statusRow)
        top.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(Ui.iconButton(this, R.drawable.ic_tune, 44, Ui.PANEL, Ui.INK, "Sozlamalar", Ui.LINE) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        root.addView(top)

        // --- sozlash tugallanmagan bo'lsa — banner
        setupBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(14), d(12), d(10), d(12))
            background = Ui.ripple(Ui.box(Ui.alpha(Ui.ORANGE, 26), 16, this@MainActivity, Ui.alpha(Ui.ORANGE, 110)))
            isClickable = true
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        setupBanner.addView(Ui.icon(this, R.drawable.ic_shield, Ui.ORANGE, 20))
        setupText = Ui.text(this, "", 13.5f, Ui.INK).apply { setPadding(d(10), 0, d(6), 0) }
        setupBanner.addView(setupText, LinearLayout.LayoutParams(0, -2, 1f))
        setupBanner.addView(Ui.icon(this, R.drawable.ic_chevron, Ui.ORANGE, 20))
        root.addView(setupBanner, LinearLayout.LayoutParams(-1, -2).apply { setMargins(d(16), d(10), d(16), 0) })

        // --- shar
        orb = OrbView(this).apply {
            setOnClickListener { toggleListening() }
            setOnLongClickListener { brain.cancel(); speaker.stop(); listener.cancel(); busy = false; setIdle(); true }
            contentDescription = "Gapirish uchun bosing"
        }
        root.addView(orb, LinearLayout.LayoutParams(-1, d(190)).apply { topMargin = d(6) })
        orbHint = Ui.text(this, "Sharni bosing yoki \"Jarvis\" deng", 13f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        root.addView(orbHint, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(6) })

        // --- suhbat
        chat = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(4), d(16), d(12)) }
        scroll = ScrollView(this).apply {
            addView(chat); isFillViewport = true; isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // --- tezkor buyruqlar
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(d(16), d(2), d(16), d(8)) }
        listOf(
            "Kun xulosasi", "Ob-havo qanday?", "Oxirgi xabarlarimni o'qi", "Kim qo'ng'iroq qildi?", "Fonarni yoq",
            "VPN'ni yoq", "1 soatdan keyin eslat", "Telefon holati", "Musiqa qo'y", "Batareya qancha?"
        ).forEach { c ->
            chips.addView(android.widget.TextView(this).apply {
                text = c
                textSize = 13.5f
                setTextColor(android.graphics.Color.parseColor("#BFE6FF"))
                typeface = Ui.MEDIUM
                gravity = Gravity.CENTER
                setPadding(d(14), d(8), d(14), d(8))
                background = Ui.ripple(Ui.box(Ui.alpha(Ui.CYAN, 18), 20, this@MainActivity, Ui.alpha(Ui.CYAN, 60)))
                isClickable = true
                setOnClickListener { send(c) }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = d(8) })
        }
        root.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })

        // --- kirish paneli: katta mikrofon + yozish maydoni + yuborish
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(d(14), d(6), d(14), d(14))
        }
        micBtn = Ui.iconButton(this, R.drawable.ic_mic, 54, Ui.CYAN, Ui.ON_CYAN, "Gapirish") { toggleListening() }
        micBtn.elevation = Ui.dpf(this, 6f)
        bar.addView(micBtn)
        inputBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.box(Ui.PANEL, 27, this@MainActivity, Ui.LINE)
            setPadding(d(16), d(3), d(5), d(3))
        }
        input = EditText(this).apply {
            hint = "Jarvisga yozing..."
            textSize = 16f
            setTextColor(Ui.INK)
            setHintTextColor(Ui.alpha(Ui.MUTED, 170))
            background = null
            maxLines = 4
            imeOptions = EditorInfo.IME_ACTION_SEND
            setRawInputType(android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_SEND || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)) { send(text.toString()); true } else false
            }
            setOnFocusChangeListener { _, has -> inputBox.background = Ui.box(Ui.PANEL, 27, this@MainActivity, if (has) Ui.CYAN else Ui.LINE) }
        }
        inputBox.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        inputBox.addView(Ui.iconButton(this, R.drawable.ic_send, 42, Ui.alpha(Ui.CYAN, 40), Ui.CYAN, "Yuborish") { send(input.text.toString()) })
        bar.addView(inputBox, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = d(10) })
        root.addView(bar)

        setContentView(root)
    }

    private fun refreshSetupBanner() {
        val checks = Readiness.checks(this)
        val done = checks.count { it.ok }
        if (done == checks.size) { setupBanner.visibility = View.GONE; return }
        setupBanner.visibility = View.VISIBLE
        val next = checks.first { !it.ok }.title
        setupText.text = "Sozlash: $done/${checks.size} tayyor. Keyingisi — $next"
    }

    private fun bubble(text: String, user: Boolean, animate: Boolean = true) {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (user) Gravity.END else Gravity.START
        }
        if (!user) {
            val label = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(d(4), 0, 0, d(4)) }
            label.addView(Ui.dot(this, Ui.CYAN, 6))
            label.addView(Ui.text(this, "JARVIS", 10.5f, Ui.CYAN, true).apply { letterSpacing = 0.18f; setPadding(d(6), 0, 0, 0) })
            wrap.addView(label)
        }
        val tv = Ui.text(this, text, 15.5f).apply {
            setTextIsSelectable(true)
            setPadding(d(15), d(11), d(15), d(11))
            background = if (user) Ui.gradient(this@MainActivity, 18, android.graphics.Color.parseColor("#1B5A86"), Ui.USER)
            else Ui.gradient(this@MainActivity, 18, Ui.PANEL2, Ui.PANEL, stroke = Ui.LINE)
            maxWidth = (resources.displayMetrics.widthPixels * 0.82).toInt()
        }
        wrap.addView(tv)
        chat.addView(wrap, LinearLayout.LayoutParams(-1, -2).apply { topMargin = d(12) })
        if (animate) Ui.appear(wrap)
        while (chat.childCount > 60) chat.removeViewAt(0)
        scroll.post { scroll.smoothScrollTo(0, chat.height) }
    }

    /** Bitta joyda: shar, holat matni, nuqta rangi va mikrofon tugmasi. */
    private fun show(state: OrbView.State, text: String) {
        orb.state = state
        status.text = text
        val color = when (state) {
            OrbView.State.LISTEN -> Ui.ORANGE
            OrbView.State.THINK -> Ui.CYAN
            OrbView.State.SPEAK -> Ui.CYAN
            OrbView.State.IDLE -> Ui.GREEN
        }
        statusDot.background = Ui.circle(color)
        when (state) {
            OrbView.State.LISTEN -> { Ui.setIcon(micBtn, R.drawable.ic_stop, Ui.ORANGE, Ui.ON_ORANGE); orbHint.text = "Gapiring, eshityapman..." }
            OrbView.State.THINK -> { Ui.setIcon(micBtn, R.drawable.ic_stop, Ui.PANEL2, Ui.CYAN); orbHint.text = "Uzoq bossangiz — to'xtaydi" }
            OrbView.State.SPEAK -> { Ui.setIcon(micBtn, R.drawable.ic_stop, Ui.PANEL2, Ui.CYAN); orbHint.text = "Uzoq bossangiz — jim bo'ladi" }
            OrbView.State.IDLE -> { Ui.setIcon(micBtn, R.drawable.ic_mic, Ui.CYAN, Ui.ON_CYAN); orbHint.text = "Sharni bosing yoki \"Jarvis\" deng" }
        }
    }

    private fun setIdle() = show(OrbView.State.IDLE, "Tayyor")

    // ------------------------------------------------------------------ ovoz
    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toggleListening() {
        when {
            listener.active -> listener.stop()
            busy -> { brain.cancel(); busy = false; setIdle() }
            speaker.speaking -> { speaker.stop(); setIdle() }
            else -> startListening()
        }
    }

    private fun startListening() {
        if (busy) return
        if (!hasMic()) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2); return }
        speaker.stop()
        input.setText("")
        listener.start(prefs.lang)
        show(OrbView.State.LISTEN, "Eshityapman...")
    }

    override fun onListening() { show(OrbView.State.LISTEN, "Eshityapman...") }
    override fun onPartial(text: String) { input.setText(text); input.setSelection(text.length) }
    override fun onFinal(text: String) { setIdle(); send(text) }
    override fun onLevel(rms: Float) { orb.level = ((rms + 2f) / 12f).coerceIn(0f, 1f) }
    override fun onFail(message: String) { setIdle(); status.text = message }

    private fun onSpeakDone() {
        if (busy) return
        setIdle()
        if (prefs.autoContinue && TextClean.expectsReply(lastAnswer)) {
            // Jarvis boshqa ilova ichida savol berdi — javobni suzuvchi panel orqali tinglaymiz
            if (!visible) WakeService.beginSession("")
            else orb.postDelayed({ if (!busy && !speaker.speaking) startListening() }, 250)
        }
    }

    // ------------------------------------------------------------------ AI
    private fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        busy = true
        listener.cancel()
        speaker.stop()
        input.setText("")
        bubble(text, true)
        show(OrbView.State.THINK, "O'ylayapman...")
        worker.execute {
            val answer = try {
                brain.ask(text) { s -> runOnUiThread { status.text = s } }
            } catch (e: Exception) {
                "Kutilmagan xato: ${e.message}"
            }
            runOnUiThread {
                busy = false
                lastAnswer = answer
                bubble(answer, false)
                if (prefs.speakAnswers) {
                    show(OrbView.State.SPEAK, "Gapiryapman...")
                    speaker.speak(answer)
                } else onSpeakDone()
            }
        }
    }

    // ------------------------------------------------------------------ ruxsatlar
    private fun askBasicPermissions() {
        val list = mutableListOf(
            Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_CALL_LOG
        )
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = list.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty() && !prefs.asked) {
            prefs.asked = true
            requestPermissions(missing.toTypedArray(), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2 && hasMic()) startListening()
        WakeService.sync(this)
    }
}
