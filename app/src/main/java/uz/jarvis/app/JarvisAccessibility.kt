package uz.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Jarvisning "ko'zi va qo'li": ekranni o'qiydi, skrinshot oladi,
 * bosadi, yozadi, suradi. (Maxsus imkoniyatlar / Accessibility servisi)
 */
class JarvisAccessibility : AccessibilityService() {

    companion object {
        @Volatile var instance: JarvisAccessibility? = null
        /** Suzuvchi panelni bosish/skrinshot paytida yashirish uchun (Overlay.ghost) */
        @Volatile var ghost: ((Boolean) -> Unit)? = null
    }

    private class Item(val node: AccessibilityNodeInfo, val rect: Rect)
    private var items: List<Item> = emptyList()
    /** Skrinshot piksellaridan ekran piksellariga o'tkazish koeffitsienti */
    @Volatile private var shotScale = 1f

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }

    // ------------------------------------------------------------------ tizim tugmalari
    fun global(action: String): String {
        val a = when (action) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "lock" -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_LOCK_SCREEN else throw Exception("Bu Android versiyasida mumkin emas")
            "screenshot" -> if (Build.VERSION.SDK_INT >= 28) GLOBAL_ACTION_TAKE_SCREENSHOT else throw Exception("Bu Android versiyasida mumkin emas")
            else -> throw Exception("Noma'lum amal")
        }
        if (!performGlobalAction(a)) throw Exception("Bajarilmadi")
        Thread.sleep(700)
        return "Bajarildi: $action"
    }

    private fun root(): AccessibilityNodeInfo {
        repeat(4) {
            rootInActiveWindow?.let { return it }
            Thread.sleep(400)
        }
        throw Exception("Ekran hozir o'qilmayapti, bir soniyadan keyin qayta urinib ko'r")
    }

    // ------------------------------------------------------------------ ekranni matn ko'rinishida o'qish
    fun readScreen(): String {
        val r = root()
        val list = mutableListOf<Item>()
        val sb = StringBuilder("Ilova: ${r.packageName}\nElementlar (#raqam bilan click_element orqali bosish mumkin):\n")
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 45 || list.size > 180) return
            if (!n.isVisibleToUser) return
            val t = n.text?.toString()?.trim().orEmpty()
            val d = n.contentDescription?.toString()?.trim().orEmpty()
            val label = when {
                t.isNotEmpty() && d.isNotEmpty() && t != d -> "$t ($d)"
                t.isNotEmpty() -> t
                d.isNotEmpty() -> d
                n.isEditable -> "(bo'sh yozish maydoni" + (n.hintText?.let { ": $it" } ?: "") + ")"
                n.isClickable -> n.viewIdResourceName?.substringAfter("id/")?.let { "[nomsiz tugma: $it]" } ?: ""
                else -> ""
            }
            if (label.isNotEmpty()) {
                val rect = Rect().also { n.getBoundsInScreen(it) }
                if (rect.width() > 0 && rect.height() > 0) {
                    list.add(Item(n, rect))
                    val tags = buildList {
                        if (n.isClickable || n.parent?.isClickable == true) add("bosiladi")
                        if (n.isEditable) add("yozish maydoni")
                        if (n.isCheckable) add(if (n.isChecked) "yoqilgan" else "o'chirilgan")
                        if (n.isSelected) add("tanlangan")
                        if (n.isScrollable) add("suriladi")
                    }
                    sb.append('#').append(list.size).append(' ').append(label.take(160))
                    if (tags.isNotEmpty()) sb.append(" [").append(tags.joinToString(", ")).append("]")
                    sb.append('\n')
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(r, 0)
        items = list
        if (list.isEmpty()) sb.append("(matnli element yo'q — look_at_screen bilan ekranga qara)\n")
        return sb.toString().take(7000)
    }

    fun clickElement(index: Int, long: Boolean): String {
        val it = items.getOrNull(index - 1) ?: throw Exception("#$index topilmadi. Avval read_screen chaqir.")
        val act = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        var n: AccessibilityNodeInfo? = it.node
        var depth = 0
        while (n != null && depth < 6) {
            try {
                if ((if (long) n.isLongClickable else n.isClickable) && n.performAction(act)) {
                    Thread.sleep(900); return "Bosildi: #$index"
                }
            } catch (e: Exception) { break }
            n = n.parent; depth++
        }
        tapScreen(it.rect.exactCenterX(), it.rect.exactCenterY(), if (long) 900 else 60)
        Thread.sleep(900)
        return "Bosildi (teginish): #$index"
    }

    private fun findNode(text: String): AccessibilityNodeInfo? {
        val r = root()
        val q = text.trim().lowercase()
        r.findAccessibilityNodeInfosByText(text).firstOrNull { it.isVisibleToUser }?.let { return it }
        var best: AccessibilityNodeInfo? = null
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || best != null) return
            val t = (n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")
            if (n.isVisibleToUser && t.lowercase().contains(q)) { best = n; return }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(r)
        return best
    }

    fun clickText(text: String, long: Boolean): String {
        val node = findNode(text) ?: throw Exception("Ekranda '$text' matni topilmadi. read_screen yoki look_at_screen bilan tekshir.")
        var n: AccessibilityNodeInfo? = node
        val act = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        while (n != null) {
            if ((if (long) n.isLongClickable else n.isClickable) && n.performAction(act)) {
                Thread.sleep(900)
                return "Bosildi: $text"
            }
            n = n.parent
        }
        val b = Rect().also { node.getBoundsInScreen(it) }
        tapScreen(b.exactCenterX(), b.exactCenterY(), if (long) 900 else 60)
        Thread.sleep(900)
        return "Bosildi (teginish): $text"
    }

    // ------------------------------------------------------------------ yozish
    private fun editable(hint: String): AccessibilityNodeInfo {
        val r = root()
        var target: AccessibilityNodeInfo? = r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
        if (target == null || hint.isNotBlank()) {
            val edits = mutableListOf<AccessibilityNodeInfo>()
            fun walk(n: AccessibilityNodeInfo?) {
                if (n == null) return
                if (n.isEditable && n.isVisibleToUser) edits.add(n)
                for (i in 0 until n.childCount) walk(n.getChild(i))
            }
            walk(r)
            val h = hint.lowercase()
            target = edits.firstOrNull { h.isNotBlank() && ((it.hintText?.toString() ?: "") + (it.text?.toString() ?: "") + (it.contentDescription?.toString() ?: "")).lowercase().contains(h) }
                ?: target ?: edits.firstOrNull()
        }
        return target ?: throw Exception("Ekranda yozish maydoni topilmadi. Avval maydonni bos.")
    }

    fun typeText(text: String, hint: String, append: Boolean): String {
        val t = editable(hint)
        t.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        t.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val old = if (append) (t.text?.toString().orEmpty().takeUnless { t.isShowingHintText } ?: "") else ""
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, old + text) }
        if (!t.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) throw Exception("Matn yozilmadi")
        Thread.sleep(400)
        return "Yozildi: $text"
    }

    fun pressEnter(): String {
        if (Build.VERSION.SDK_INT < 30) throw Exception("Bu Android versiyasida Enter yuborib bo'lmaydi — yuborish tugmasini bos")
        val t = editable("")
        if (!t.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) throw Exception("Enter ishlamadi — yuborish tugmasini bos")
        Thread.sleep(700)
        return "Enter bosildi"
    }

    // ------------------------------------------------------------------ skrinshot (Android 11+)
    /** Ekran rasmini JPEG base64 ko'rinishida qaytaradi: (base64, izoh) */
    fun screenshot(): Pair<String, String> {
        if (Build.VERSION.SDK_INT < 30) throw Exception("Ekranni rasm sifatida ko'rish Android 11 dan boshlab ishlaydi. read_screen dan foydalan.")
        ghost?.invoke(true)
        val latch = CountDownLatch(1)
        var bmp: Bitmap? = null
        var fail = 0
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val hb = result.hardwareBuffer
                    bmp = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close()
                } catch (e: Exception) { fail = -1 }
                latch.countDown()
            }
            override fun onFailure(errorCode: Int) { fail = errorCode; latch.countDown() }
        })
        latch.await(6, TimeUnit.SECONDS)
        ghost?.invoke(false)
        val src = bmp ?: throw Exception("Skrinshot olinmadi (kod $fail). Ba'zi ilovalar (bank, maxfiy oynalar) rasmga tushirishni taqiqlaydi.")
        val targetW = 720
        val scaled = if (src.width > targetW) Bitmap.createScaledBitmap(src, targetW, (src.height * targetW.toFloat() / src.width).toInt(), true) else src
        shotScale = src.width.toFloat() / scaled.width
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        val pkg = try { rootInActiveWindow?.packageName ?: "?" } catch (e: Exception) { "?" }
        return b64 to "Ilova: $pkg. Rasm o'lchami ${scaled.width}x${scaled.height} piksel. tap_at / swipe_at koordinatalarini shu rasmga nisbatan ber (chap yuqori burchak 0,0)."
    }

    fun tapAt(x: Float, y: Float, long: Boolean): String {
        tapScreen(x * shotScale, y * shotScale, if (long) 900 else 60)
        Thread.sleep(900)
        return "Bosildi: ($x, $y)"
    }

    fun swipeAt(x1: Float, y1: Float, x2: Float, y2: Float): String {
        val s = shotScale
        gesture(Path().apply { moveTo(x1 * s, y1 * s); lineTo(x2 * s, y2 * s) }, 400)
        Thread.sleep(800)
        return "Surildi"
    }

    fun swipe(dir: String): String {
        val m = resources.displayMetrics
        val w = m.widthPixels.toFloat()
        val h = m.heightPixels.toFloat()
        val (x1, y1, x2, y2) = when (dir) {
            "down" -> listOf(w / 2, h * 0.72f, w / 2, h * 0.28f)   // pastdagi narsalarni ko'rish
            "up" -> listOf(w / 2, h * 0.28f, w / 2, h * 0.72f)
            "left" -> listOf(w * 0.85f, h / 2, w * 0.15f, h / 2)
            else -> listOf(w * 0.15f, h / 2, w * 0.85f, h / 2)
        }
        gesture(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, 350)
        Thread.sleep(800)
        return "Surildi: $dir"
    }

    private fun tapScreen(x: Float, y: Float, ms: Long) {
        gesture(Path().apply { moveTo(x, y) }, ms)
    }

    private fun gesture(p: Path, ms: Long) {
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, ms)).build()
        ghost?.invoke(true)
        val latch = CountDownLatch(1)
        dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { latch.countDown() }
            override fun onCancelled(gestureDescription: GestureDescription?) { latch.countDown() }
        }, null)
        latch.await(3, TimeUnit.SECONDS)
        ghost?.invoke(false)
    }
}
