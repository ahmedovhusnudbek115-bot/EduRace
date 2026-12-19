package uz.jarvis.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/**
 * Jarvis dizayn tizimi: ranglar, shriftlar va qayta ishlatiladigan komponentlar.
 * Bitta joyda — butun ilova bir xil ko'rinadi.
 */
object Ui {
    // --- ranglar
    val BG = Color.parseColor("#04070C")
    val BG2 = Color.parseColor("#07101A")
    val PANEL = Color.parseColor("#0B131D")
    val PANEL2 = Color.parseColor("#0F1B28")
    val LINE = Color.parseColor("#16324A")
    val INK = Color.parseColor("#E6F4FF")
    val MUTED = Color.parseColor("#7F9DB5")
    val CYAN = Color.parseColor("#35D0FF")
    val CYAN_DEEP = Color.parseColor("#0D7FB0")
    val ORANGE = Color.parseColor("#FF8A1F")
    val GREEN = Color.parseColor("#3DDC84")
    val RED = Color.parseColor("#FF5A5F")
    val USER = Color.parseColor("#123049")
    val ON_CYAN = Color.parseColor("#00202E")
    val ON_ORANGE = Color.parseColor("#1A0D00")

    // --- shriftlar (tizimda bor, qo'shimcha fayl kerak emas)
    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    val DISPLAY: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
    fun dpf(c: Context, v: Float) = v * c.resources.displayMetrics.density

    fun alpha(color: Int, a: Int) = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))

    fun box(fill: Int, radiusDp: Int, c: Context, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(c, radiusDp).toFloat()
        if (stroke != null) setStroke(dp(c, 1), stroke)
    }

    fun gradient(c: Context, radiusDp: Int, vararg colors: Int, stroke: Int? = null) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(c, radiusDp).toFloat()
            if (stroke != null) setStroke(dp(c, 1), stroke)
        }

    fun circle(fill: Int, stroke: Int? = null, c: Context? = null) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fill)
        if (stroke != null && c != null) setStroke(dp(c, 1), stroke)
    }

    /** Bosilganda to'lqin effekti bilan fon */
    fun ripple(base: GradientDrawable, rippleColor: Int = alpha(CYAN, 60)) =
        RippleDrawable(ColorStateList.valueOf(rippleColor), base, null)

    fun text(c: Context, s: String, size: Float = 15f, color: Int = INK, bold: Boolean = false) = TextView(c).apply {
        text = s
        textSize = size
        setTextColor(color)
        typeface = if (bold) BOLD else Typeface.DEFAULT
        setLineSpacing(0f, 1.15f)
    }

    /** Asosiy tugma */
    fun button(c: Context, s: String, fill: Int = PANEL, fg: Int = INK, onClick: () -> Unit) = TextView(c).apply {
        text = s
        textSize = 15f
        setTextColor(fg)
        gravity = Gravity.CENTER
        typeface = MEDIUM
        minHeight = dp(c, 48)
        setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10))
        background = ripple(box(fill, 14, c, if (fill == PANEL || fill == PANEL2) LINE else null))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    /** Dumaloq ikonka tugmasi */
    fun iconButton(c: Context, icon: Int, sizeDp: Int, fill: Int, tint: Int, desc: String, stroke: Int? = null, onClick: () -> Unit) =
        FrameLayout(c).apply {
            background = ripple(circle(fill, stroke, c), alpha(Color.WHITE, 50))
            isClickable = true
            isFocusable = true
            contentDescription = desc
            val iv = ImageView(c).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(tint)
            }
            val s = (sizeDp * 0.46f).toInt()
            addView(iv, FrameLayout.LayoutParams(dp(c, s), dp(c, s), Gravity.CENTER))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
        }

    fun setIcon(button: FrameLayout, icon: Int, fill: Int, tint: Int) {
        (button.getChildAt(0) as? ImageView)?.apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(tint) }
        button.background = ripple(circle(fill), alpha(Color.WHITE, 50))
    }

    fun icon(c: Context, res: Int, tint: Int, sizeDp: Int) = ImageView(c).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(tint)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    /** Kichik holat belgisi: "Yoqilgan" (yashil) / "Yoqish" (to'q sariq) */
    fun pill(c: Context, s: String, color: Int) = TextView(c).apply {
        text = s
        textSize = 12f
        typeface = MEDIUM
        setTextColor(color)
        background = box(alpha(color, 34), 20, c)
        setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4))
    }

    fun setPill(p: TextView, s: String, color: Int) {
        p.text = s
        p.setTextColor(color)
        p.background = box(alpha(color, 34), 20, p.context)
    }

    /** Holat nuqtasi */
    fun dot(c: Context, color: Int, sizeDp: Int = 8) = View(c).apply {
        background = circle(color)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    /** Karta: sarlavha + izoh, ichiga kontent qo'shiladi */
    fun card(c: Context, iconRes: Int?, title: String, subtitle: String?): Pair<LinearLayout, LinearLayout> {
        val card = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = gradient(c, 20, PANEL2, PANEL, stroke = LINE)
            setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16))
        }
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (iconRes != null) {
            val ic = FrameLayout(c).apply {
                background = box(alpha(CYAN, 30), 10, c)
                addView(ImageView(c).apply { setImageResource(iconRes); imageTintList = ColorStateList.valueOf(CYAN) },
                    FrameLayout.LayoutParams(dp(c, 18), dp(c, 18), Gravity.CENTER))
            }
            head.addView(ic, LinearLayout.LayoutParams(dp(c, 34), dp(c, 34)).apply { marginEnd = dp(c, 12) })
        }
        val tcol = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        tcol.addView(text(c, title, 16.5f, INK, true))
        if (subtitle != null) tcol.addView(text(c, subtitle, 13f, MUTED).apply { setPadding(0, dp(c, 2), 0, 0) })
        head.addView(tcol, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(head)
        val body = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        card.addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 8) })
        return card to body
    }

    fun edit(c: Context, hint: String, value: String, secret: Boolean = false) = EditText(c).apply {
        setText(value)
        this.hint = hint
        textSize = 16f
        setTextColor(INK)
        setHintTextColor(alpha(MUTED, 170))
        background = box(BG2, 12, c, LINE)
        setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12))
        isSingleLine = true
        inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        else InputType.TYPE_CLASS_TEXT
        setOnFocusChangeListener { v, has -> v.background = box(BG2, 12, c, if (has) CYAN else LINE) }
    }

    /** Ko'k rangli kalit (Switch) */
    @Suppress("DEPRECATION")
    fun switch(c: Context, title: String, value: Boolean, onChange: (Boolean) -> Unit) = Switch(c).apply {
        text = title
        textSize = 15f
        setTextColor(INK)
        isChecked = value
        minHeight = dp(c, 52)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(CYAN, Color.parseColor("#8AA4B8")))
        trackTintList = ColorStateList(states, intArrayOf(alpha(CYAN, 110), Color.parseColor("#2A3B4C")))
        setOnCheckedChangeListener { _, on -> onChange(on) }
    }

    /** Yumshoq paydo bo'lish animatsiyasi */
    fun appear(v: View, delay: Long = 0) {
        v.alpha = 0f
        v.translationY = dpf(v.context, 10f)
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(260).start()
    }
}
