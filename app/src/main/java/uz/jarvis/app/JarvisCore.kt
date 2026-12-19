package uz.jarvis.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * Ilovani ochmasdan, hozirgi ekran ustida ishlaydigan Jarvis:
 * tinglaydi → o'ylaydi → telefonda bajaradi → gapiradi. Suzuvchi panel orqali ko'rinadi.
 * WakeService ichida yashaydi.
 */
class JarvisCore(private val ctx: Context, private val onSessionEnd: () -> Unit) : Listener.Callback {
    private val prefs = Prefs(ctx)
    private val main = Handler(Looper.getMainLooper())
    private val brain = Brain(ctx)
    private val speaker = Speaker(ctx) { onSpeakDone() }
    private val listener = Listener(ctx, this)
    private val worker = Executors.newSingleThreadExecutor()
    val overlay = Overlay(ctx, onTap = { tap() }, onStop = { stop("To'xtatildi") })

    @Volatile var active = false
        private set
    private var busy = false
    private var last = ""

    init {
        JarvisAccessibility.ghost = { on -> overlay.ghost(on) }
        refreshBubble()
    }

    /** Doimiy suzuvchi sharni sozlamaga qarab ko'rsatish/yashirish. */
    fun refreshBubble() {
        if (active) return
        if (prefs.floatingBubble && !MainActivity.visible) overlay.showBubble() else overlay.hide()
    }

    /** Sessiyani boshlash. command bo'sh bo'lsa — tinglaydi. Overlay ruxsati bo'lmasa false. */
    fun begin(command: String): Boolean {
        if (!overlay.expand()) return false
        active = true
        overlay.setText("")
        if (command.length > 1) send(command)
        else main.postDelayed({ listen() }, 250)
        return true
    }

    private fun tap() {
        if (active) stop("To'xtatildi") else { onWakeTap?.invoke(); begin("") }
    }

    /** WakeService fondagi tinglashni to'xtatishi uchun */
    var onWakeTap: (() -> Unit)? = null

    private fun listen() {
        if (!active) return
        speaker.stop()
        overlay.setState(OrbView.State.LISTEN, "Eshityapman...")
        listener.start(prefs.lang)
    }

    override fun onListening() { overlay.setState(OrbView.State.LISTEN, "Eshityapman...") }
    override fun onPartial(text: String) { overlay.setText(text) }
    override fun onFinal(text: String) { send(text) }
    override fun onLevel(rms: Float) { overlay.setLevel(((rms + 2f) / 12f).coerceIn(0f, 1f)) }
    override fun onFail(message: String) {
        overlay.setState(OrbView.State.IDLE, message)
        main.postDelayed({ if (!busy) finish() }, 1500)
    }

    private fun send(text: String) {
        if (busy) return
        busy = true
        listener.cancel()
        overlay.setText(text)
        overlay.setState(OrbView.State.THINK, "O'ylayapman...")
        worker.execute {
            val answer = try {
                brain.ask(text) { s -> main.post { overlay.setState(OrbView.State.THINK, s) } }
            } catch (e: Exception) { "Kutilmagan xato: ${e.message}" }
            main.post {
                busy = false
                if (!active) return@post
                last = answer
                overlay.setText(answer)
                if (prefs.speakAnswers) {
                    overlay.setState(OrbView.State.SPEAK, "Jarvis")
                    speaker.speak(answer)
                } else onSpeakDone()
            }
        }
    }

    private fun onSpeakDone() {
        if (!active || busy) return
        if (prefs.autoContinue && TextClean.expectsReply(last)) listen()
        else {
            overlay.setState(OrbView.State.IDLE, "Bajarildi")
            main.postDelayed({ if (active && !busy && !speaker.speaking && !listener.active) finish() }, 2500)
        }
    }

    fun stop(reason: String) {
        brain.cancel()
        speaker.stop()
        listener.cancel()
        busy = false
        overlay.setState(OrbView.State.IDLE, reason)
        finish()
    }

    private fun finish() {
        if (!active) return
        active = false
        refreshBubble()
        onSessionEnd()
    }

    fun destroy() {
        brain.cancel()
        JarvisAccessibility.ghost = null
        speaker.shutdown()
        listener.destroy()
        worker.shutdown()
        overlay.hide()
    }
}
