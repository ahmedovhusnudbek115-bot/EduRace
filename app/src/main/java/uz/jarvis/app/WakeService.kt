package uz.jarvis.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer

/**
 * Jarvisning doimiy servisi:
 *  - "Jarvis" so'zini fonda kutadi (yoqilgan bo'lsa);
 *  - har qanday ilova ustida suzuvchi sharni ushlab turadi;
 *  - chaqirilganda ilovani OCHMASDAN, hozirgi ekran ustida ishni bajaradi (JarvisCore).
 */
class WakeService : Service() {

    companion object {
        private const val CH = "jarvis_wake"
        @Volatile var instance: WakeService? = null
        val running get() = instance != null


        fun start(ctx: Context) {
            val i = Intent(ctx, WakeService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, WakeService::class.java)) }

        /** Sozlamalarga qarab servisni yoqadi yoki o'chiradi. */
        fun sync(ctx: Context) {
            val p = Prefs(ctx)
            val mic = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if ((p.wakeWord || p.floatingBubble) && mic) {
                if (!running) start(ctx) else instance?.let { s -> s.main.post { s.refresh() } }
            } else if (running) stop(ctx)
        }

        /** Jarvis ilovasi ekranda bo'lganda mikrofonni va suzuvchi sharni bo'shatamiz. */
        fun setPaused(p: Boolean) { instance?.let { s -> s.main.post { s.applyPause(p) } } }

        /** Boshqa joydan (masalan asosiy oynadan) suzuvchi sessiyani boshlash. */
        fun beginSession(cmd: String): Boolean {
            val s = instance ?: return false
            s.main.post { s.pauseWake(); s.core?.begin(cmd) }
            return true
        }

        fun findWake(text: String): Int = WakeWords.find(text)
    }

    val main = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    private var paused = false
    private var core: JarvisCore? = null
    private lateinit var prefs: Prefs

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = Prefs(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Jarvis tayyor turadi", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CH)
            .setContentTitle("Jarvis tayyor")
            .setContentText(if (prefs.wakeWord) "\"Jarvis\" deb chaqiring" else "Suzuvchi sharni bosing")
            .setSmallIcon(R.drawable.ic_tile)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(11, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(11, n)
        } catch (e: Exception) {
            // Android 14+: mikrofon servisini fondan (masalan tizim qayta ishga tushirganda) boshlash taqiqlangan.
            // Jarvis keyingi safar ilova ochilganda o'zi qayta yoqiladi.
            android.util.Log.w("Jarvis", "startForeground not allowed now", e)
            instance = null
            stopSelf()
            return
        }

        core = JarvisCore(this) { onCoreEnd() }.also { c -> c.onWakeTap = { pauseWake() } }
        paused = MainActivity.visible
        listen()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (instance === this) instance = null
        main.removeCallbacksAndMessages(null)
        try { sr?.destroy() } catch (e: Exception) {}
        sr = null
        core?.destroy()
        core = null
        super.onDestroy()
    }

    fun refresh() {
        core?.refreshBubble()
        if (!prefs.wakeWord) pauseWake() else if (!paused && core?.active != true) again(300)
    }

    fun applyPause(p: Boolean) {
        paused = p
        core?.refreshBubble()
        if (p) pauseWake()
        else if (core?.active != true) again(1200)
    }

    private fun pauseWake() {
        main.removeCallbacksAndMessages(null)
        try { sr?.cancel() } catch (e: Exception) {}
    }

    private fun onCoreEnd() {
        if (!paused) again(1000)
    }

    private fun again(delay: Long) {
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ listen() }, delay)
    }

    private fun listen() {
        if (paused || instance == null || !prefs.wakeWord || core?.active == true) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        if (sr == null) {
            sr = SpeechRecognizer.createSpeechRecognizer(this).also { r ->
                r.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onError(error: Int) {
                        if (core?.active == true) return
                        again(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 150 else 1500)
                    }
                    override fun onResults(results: Bundle?) {
                        if (core?.active == true) return
                        val all = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val hit = all.firstOrNull { findWake(it) >= 0 }
                        if (hit != null) wake(hit) else again(150)
                    }
                })
            }
        }
        try { sr?.startListening(recognizerIntent(langTag(prefs.lang))) } catch (e: Exception) { again(2000) }
    }

    private fun wake(text: String) {
        val rest = WakeWords.commandAfter(text).orEmpty()
        pauseWake()
        // 1) Hozirgi ekran ustida ishlash (suzuvchi panel)
        if (core?.begin(rest) == true) return
        // 2) Overlay ruxsati yo'q — ilovani ochamiz
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra("wake", true)
            .putExtra("command", rest)
        val canPop = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this)
        try {
            if (canPop) startActivity(i) else notifyTap(i)
        } catch (e: Exception) { notifyTap(i) }
        main.postDelayed({ if (!MainActivity.visible && !paused) listen() }, 20000)
    }

    private fun notifyTap(i: Intent) {
        val pi = PendingIntent.getActivity(this, 2, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nm = getSystemService(NotificationManager::class.java)
        val ch = "jarvis_call"
        nm.createNotificationChannel(NotificationChannel(ch, "Jarvis chaqiruv", NotificationManager.IMPORTANCE_HIGH))
        val n = Notification.Builder(this, ch)
            .setContentTitle("Ha, ${prefs.userName}?")
            .setContentText("Jarvis'ni ochish uchun bosing")
            .setSmallIcon(R.drawable.ic_tile)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .build()
        nm.notify(12, n)
    }
}
