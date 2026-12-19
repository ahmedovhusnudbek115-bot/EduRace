package uz.jarvis.app

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/** Jarvisning nurli shari: holatga qarab rangi va harakati o'zgaradi. */
class OrbView(ctx: Context) : View(ctx) {
    enum class State { IDLE, LISTEN, THINK, SPEAK }

    var state = State.IDLE
        set(v) { field = v; invalidate() }
    var level = 0f   // mikrofon balandligi 0..1

    private val cyan = Color.parseColor("#35D0FF")
    private val deep = Color.parseColor("#0D7FB0")
    private val orange = Color.parseColor("#FF8A1F")
    private val ring1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; pathEffect = DashPathEffect(floatArrayOf(90f, 30f, 14f, 30f), 0f) }
    private val ring2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 16f; pathEffect = DashPathEffect(floatArrayOf(150f, 60f), 0f) }
    private val pulse = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(18f, BlurMaskFilter.Blur.NORMAL) }
    private val center = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E8FBFF") }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f; strokeCap = Paint.Cap.ROUND }
    private var t0 = System.nanoTime()

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(c: Canvas) {
        val t = (System.nanoTime() - t0) / 1e9f
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f * 0.92f
        val main = if (state == State.LISTEN) orange else cyan
        val speed = when (state) { State.THINK -> 4f; State.LISTEN -> 1.6f; else -> 1f }

        glow.shader = RadialGradient(cx, cy, r, intArrayOf(Color.argb(70, Color.red(main), Color.green(main), Color.blue(main)), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, glow)

        // tashqi shkala (HUD uslubida)
        tick.color = main
        c.save(); c.rotate(-t * 6f, cx, cy)
        for (k in 0 until 72) {
            tick.alpha = if (k % 6 == 0) 170 else 60
            val len = if (k % 6 == 0) r * 0.06f else r * 0.03f
            c.drawLine(cx, cy - r, cx, cy - r + len, tick)
            c.rotate(5f, cx, cy)
        }
        c.restore()

        ring1.color = main
        c.save(); c.rotate(t * 20f * speed, cx, cy); c.drawCircle(cx, cy, r * 0.86f, ring1); c.restore()

        ring2.color = deep
        c.save(); c.rotate(-t * 33f * speed, cx, cy); c.drawCircle(cx, cy, r * 0.72f, ring2); c.restore()

        val beat = when (state) {
            State.SPEAK -> (sin(t * 9f) + 1f) / 2f
            State.LISTEN -> level.coerceIn(0f, 1f)
            State.THINK -> (sin(t * 5f) + 1f) / 4f
            State.IDLE -> (sin(t * 1.6f) + 1f) / 8f
        }
        pulse.color = main
        pulse.alpha = (90 + 140 * beat).toInt()
        c.drawCircle(cx, cy, r * (0.55f + 0.08f * beat), pulse)

        core.color = main
        c.drawCircle(cx, cy, r * (0.34f + 0.04f * beat), core)
        c.drawCircle(cx, cy, r * 0.17f, center)

        postInvalidateOnAnimation()
    }
}
