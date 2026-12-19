package uz.jarvis.app

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.Locale

fun langTag(lang: String) = when (lang) {
    "en" -> "en-US"
    "ru" -> "ru-RU"
    else -> "uz-UZ"
}

fun recognizerIntent(tag: String?): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        .apply {
            if (tag != null) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            }
        }

/** Audio fokus: Jarvis gapirganda musiqa pasayadi, tinglaganda pauza qilinadi. */
class AudioFocus(ctx: Context) {
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var req: AudioFocusRequest? = null

    fun take(gain: Int) {
        release()
        val r = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            ).build()
        try { am.requestAudioFocus(r); req = r } catch (e: Exception) {}
    }

    fun release() {
        req?.let { try { am.abandonAudioFocusRequest(it) } catch (e: Exception) {} }
        req = null
    }
}

/** Ovozni matnga aylantiradi (Google nutq tanish xizmati orqali). */
class Listener(ctx: Context, private val cb: Callback) {
    interface Callback {
        fun onListening()
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onLevel(rms: Float)
        fun onFail(message: String)
    }

    private val focus = AudioFocus(ctx)
    private val sr: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(ctx)) SpeechRecognizer.createSpeechRecognizer(ctx) else null
    var active = false
        private set
    private var lang = "uz"
    private var triedFallback = false

    init {
        sr?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { cb.onListening() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { cb.onLevel(rmsdB) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                // 12 = til qo'llab-quvvatlanmaydi, 13 = til paketi yuklanmagan (API 31+)
                if ((error == 12 || error == 13) && !triedFallback) {
                    triedFallback = true
                    Log.w("Jarvis", "STT language $lang unavailable, falling back to device language")
                    sr.startListening(recognizerIntent(null))
                    return
                }
                active = false
                focus.release()
                cb.onFail(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Hech narsa eshitmadim"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Internet aloqasi yo'q"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon ruxsati yo'q"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mikrofon band"
                        12, 13 -> "Google'da bu til yo'q: Google ilovasi > Sozlamalar > Ovoz bo'limida tilni yuklab oling"
                        else -> "Tushunmadim (xato $error)"
                    }
                )
            }
            override fun onResults(results: Bundle?) {
                active = false
                focus.release()
                val t = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (t.isBlank()) cb.onFail("Hech narsa eshitmadim") else cb.onFinal(t)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) cb.onPartial(it) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    val available get() = sr != null

    fun start(lang: String) {
        if (sr == null) { cb.onFail("Telefoningizda nutqni tanish xizmati yo'q. Play Market'dan 'Google' ilovasini o'rnating/yangilang."); return }
        sr.cancel()
        this.lang = lang
        triedFallback = false
        active = true
        focus.take(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        sr.startListening(recognizerIntent(langTag(lang)))
    }

    fun stop() { sr?.stopListening() }
    fun cancel() { active = false; focus.release(); sr?.cancel() }
    fun destroy() { cancel(); sr?.destroy() }
}

/** Matnni ovozga aylantiradi: ElevenLabs (kalit bo'lsa) yoki telefonning o'z ovozi. */
class Speaker(private val ctx: Context, private val onDone: () -> Unit) : TextToSpeech.OnInitListener {
    private val main = Handler(Looper.getMainLooper())
    private val focus = AudioFocus(ctx)
    private var tts: TextToSpeech? = TextToSpeech(ctx, this)
    private var ready = false
    private var pending: Pair<String, String>? = null   // TTS tayyor bo'lguncha navbatdagi matn
    private var player: MediaPlayer? = null
    var speaking = false
        private set
    private var token = 0

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.e("Jarvis", "TTS init failed: $status")
            pending = null
            if (speaking) main.post { finished() }
            return
        }
        ready = true
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { main.post { finished() } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { main.post { finished() } }
        })
        pending?.let { (t, l) -> pending = null; main.post { local(t, l) } }
    }

    private fun finished() {
        if (!speaking) return
        speaking = false
        focus.release()
        onDone()
    }

    fun speak(raw: String) {
        stop()
        val text = TextClean.forSpeech(raw)
        if (text.isBlank()) { onDone(); return }
        val prefs = Prefs(ctx)
        speaking = true
        focus.take(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        val my = ++token
        val elKey = prefs.elevenKey
        if (elKey.isNotBlank()) {
            Thread {
                try {
                    val body = JSONObject().put("text", text.take(2500)).put("model_id", prefs.elevenModel).toString()
                    val bytes = Http.postForBytes(
                        "https://api.elevenlabs.io/v1/text-to-speech/${prefs.elevenVoice}?output_format=mp3_44100_128",
                        body, mapOf("xi-api-key" to elKey, "accept" to "audio/mpeg")
                    )
                    val f = File(ctx.cacheDir, "jarvis_say.mp3")
                    f.writeBytes(bytes)
                    main.post { if (my == token) play(f) }
                } catch (e: Exception) {
                    Log.w("Jarvis", "ElevenLabs failed, using device TTS", e)
                    main.post { if (my == token) local(text, prefs.lang) }
                }
            }.start()
        } else {
            local(text, prefs.lang)
        }
    }

    private fun play(f: File) {
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setDataSource(f.absolutePath)
                setOnCompletionListener { release(); player = null; finished() }
                setOnErrorListener { _, _, _ -> player = null; finished(); true }
                prepare()
                start()
            }
        } catch (e: Exception) { finished() }
    }

    private fun local(text: String, lang: String) {
        val t = tts
        if (t == null) { finished(); return }
        if (!ready) { pending = text to lang; return }
        val wanted = when (lang) { "en" -> Locale.UK; "ru" -> Locale("ru", "RU"); else -> Locale("uz", "UZ") }
        val loc = if (t.isLanguageAvailable(wanted) >= TextToSpeech.LANG_AVAILABLE) wanted
        else if (lang == "uz" && t.isLanguageAvailable(Locale("tr", "TR")) >= TextToSpeech.LANG_AVAILABLE) Locale("tr", "TR") // turkcha talaffuz o'zbekchaga yaqin
        else Locale.getDefault()
        t.language = loc
        t.setSpeechRate(1.02f)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    fun stop() {
        token++
        pending = null
        try { tts?.stop() } catch (e: Exception) {}
        try { player?.stop(); player?.release() } catch (e: Exception) {}
        player = null
        if (speaking) { speaking = false; focus.release() }
    }

    fun shutdown() { stop(); tts?.shutdown(); tts = null }
}
