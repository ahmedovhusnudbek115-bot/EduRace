package uz.jarvis.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Har qanday ilova ustida suzib yuradigan Jarvis.
 * Yig'ilgan holat: kichik shar (bossangiz — gapirasiz, sudrab joyini o'zgartirasiz).
 * Ochilgan holat: yuqorida ixcham panel — holat, javob matni va "To'xtat" tugmasi.
 */
class Overlay(private val ctx: Context, private val onTap: () -> Unit, private val onStop: () -> Unit) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private fun d(v: Int) = Ui.dp(ctx, v)

    private val root = FrameLayout(ctx)
    private val bubble = OrbView(ctx)
    private val panel = LinearLayout(ctx)
    private val miniOrb = OrbView(ctx)
    private val status = Ui.text(ctx, "", 13f, Ui.CYAN, true)
    private val body = Ui.text(ctx, "", 14f, Ui.INK)
    private var shown = false
    private var expanded = false

    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.END
        x = d(8)
        y = d(140)
    }
    private var bubbleY = d(140)

    init {
        // --- yig'ilgan shar
        bubble.contentDescription = "Jarvis"
        bubble.background = Ui.circle(android.graphics.Color.parseColor("#E604070C"), Ui.alpha(Ui.CYAN, 120), ctx)
        bubble.elevation = Ui.dpf(ctx, 8f)
        root.addView(bubble, FrameLayout.LayoutParams(d(58), d(58)))
        setupDrag()

        // --- ochilgan panel: qorong'i "shisha" karta
        panel.orientation = LinearLayout.HORIZONTAL
        panel.gravity = Gravity.CENTER_VERTICAL
        panel.setPadding(d(8), d(8), d(8), d(8))
        panel.background = Ui.gradient(ctx, 24, android.graphics.Color.parseColor("#F20E2235"), android.graphics.Color.parseColor("#F2060C14"), stroke = Ui.alpha(Ui.CYAN, 110))
        panel.elevation = Ui.dpf(ctx, 10f)
        panel.addView(miniOrb, LinearLayout.LayoutParams(d(46), d(46)))
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(d(8), 0, d(8), 0) }
        status.typeface = Ui.MEDIUM
        status.letterSpacing = 0.04f
        status.maxLines = 1
        status.ellipsize = TextUtils.TruncateAt.END
        body.maxLines = 3
        body.ellipsize = TextUtils.TruncateAt.END
        texts.addView(status)
        texts.addView(body)
        panel.addView(texts, LinearLayout.LayoutParams(d(210), -2))
        panel.addView(Ui.iconButton(ctx, R.drawable.ic_stop, 40, Ui.ORANGE, Ui.ON_ORANGE, "To'xtatish") { onStop() })
        panel.visibility = View.GONE
        root.addView(panel, FrameLayout.LayoutParams(-2, -2).apply { setMargins(d(4), d(4), d(4), d(8)) })
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDrag() {
        var downY = 0f
        var startY = 0
        var moved = false
        bubble.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; startY = lp.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (e.rawY - downY).toInt()
                    if (abs(dy) > d(8)) moved = true
                    if (moved) { lp.y = (startY + dy).coerceAtLeast(0); bubbleY = lp.y; update() }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moved) onTap(); true }
                else -> false
            }
        }
    }

    val canShow get() = Settings.canDrawOverlays(ctx)

    private fun update() { if (shown) try { wm.updateViewLayout(root, lp) } catch (e: Exception) {} }

    private fun ensureShown(): Boolean {
        if (shown) return true
        if (!canShow) return false
        return try { wm.addView(root, lp); shown = true; true } catch (e: Exception) { false }
    }

    /** Kichik sharni ko'rsatish (doimiy suzuvchi tugma). */
    fun showBubble() {
        expanded = false
        if (!ensureShown()) return
        panel.visibility = View.GONE
        bubble.visibility = View.VISIBLE
        bubble.state = OrbView.State.IDLE
        lp.y = bubbleY
        lp.x = d(8)
        update()
    }

    fun hide() {
        if (!shown) return
        try { wm.removeView(root) } catch (e: Exception) {}
        shown = false
    }

    /** Ish paytida yuqorida ixcham panel. */
    fun expand(): Boolean {
        if (!ensureShown()) return false
        expanded = true
        bubble.visibility = View.GONE
        panel.visibility = View.VISIBLE
        lp.y = d(36)
        lp.x = d(8)
        update()
        return true
    }

    val isExpanded get() = expanded && shown

    fun setState(s: OrbView.State, st: String) {
        miniOrb.state = s
        bubble.state = s
        status.text = st
    }

    fun setText(t: String) { body.text = t }

    private val main = Handler(Looper.getMainLooper())

    /** Bosish va skrinshot paytida panelni ko'rinmas va "teginib o'tadigan" qilamiz. Istalgan oqimdan chaqirsa bo'ladi. */
    fun ghost(on: Boolean) {
        val latch = CountDownLatch(1)
        main.post {
            if (shown) {
                root.alpha = if (on) 0f else 1f
                lp.flags = if (on) lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                else lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                update()
            }
            latch.countDown()
        }
        latch.await(1, TimeUnit.SECONDS)
        if (on) Thread.sleep(150)
    }
    fun setLevel(l: Float) { miniOrb.level = l }
}
