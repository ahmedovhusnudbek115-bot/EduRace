package uz.jarvis.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Barcha sozlamalar va xotira shu yerda saqlanadi (telefonning o'zida). */
class Prefs(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    private fun str(k: String, d: String = "") = p.getString(k, d) ?: d
    private fun put(k: String, v: String) = p.edit().putString(k, v).apply()
    private fun bool(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun putBool(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    /** API kalitlar Android Keystore bilan shifrlangan holda saqlanadi */
    var apiKey: String
        get() = Secure.decrypt(str("apiKey"))
        set(v) = put("apiKey", Secure.encrypt(v.trim()))

    /** claude-haiku-5-5 (tez, arzon) | claude-sonnet-5-5 (aqlliroq) | claude-opus-5-5 */
    var model: String
        get() = str("model", "claude-sonnet-5-5")
        set(v) = put("model", v.trim())

    /** uz | en | ru */
    var lang: String
        get() = str("lang", "uz")
        set(v) = put("lang", v)

    var userName: String
        get() = str("userName", "ser")
        set(v) = put("userName", v.trim())

    var elevenKey: String
        get() = Secure.decrypt(str("elevenKey"))
        set(v) = put("elevenKey", Secure.encrypt(v.trim()))

    var elevenVoice: String
        get() = str("elevenVoice", "onwK4e9ZLuTAKqWW03F9")
        set(v) = put("elevenVoice", v.trim())

    var elevenModel: String
        get() = str("elevenModel", "eleven_v3")
        set(v) = put("elevenModel", v.trim())

    var speakAnswers: Boolean
        get() = bool("speak", true)
        set(v) = putBool("speak", v)

    var webSearch: Boolean
        get() = bool("webSearch", true)
        set(v) = putBool("webSearch", v)

    var wakeWord: Boolean
        get() = bool("wakeWord", false)
        set(v) = putBool("wakeWord", v)

    /** Jarvis savol bilan tugatsa, javobingizni avtomatik tinglaydi */
    var autoContinue: Boolean
        get() = bool("autoContinue", true)
        set(v) = putBool("autoContinue", v)

    /** Har qanday ilova ustida suzuvchi Jarvis shari */
    var floatingBubble: Boolean
        get() = bool("floating", true)
        set(v) = putBool("floating", v)

    /** Tanishtiruv (onboarding) tugatilganmi */
    var onboarded: Boolean
        get() = bool("onboarded", false)
        set(v) = putBool("onboarded", v)

    var asked: Boolean
        get() = bool("asked", false)
        set(v) = putBool("asked", v)

    // ---- Suhbat tarixi ----
    fun history(): JSONArray = try { JSONArray(str("history", "[]")) } catch (e: Exception) { JSONArray() }

    fun addToHistory(user: String, assistant: String) {
        val h = history()
        h.put(JSONObject().put("role", "user").put("content", user))
        h.put(JSONObject().put("role", "assistant").put("content", assistant.ifBlank { "..." }))
        val out = JSONArray()
        val from = maxOf(0, h.length() - 24)
        for (i in from until h.length()) out.put(h.get(i))
        put("history", out.toString())
    }

    fun clearHistory() = put("history", "[]")

    // ---- Eslatmalar va uzoq muddatli xotira ----
    fun list(key: String): MutableList<String> {
        val a = try { JSONArray(str(key, "[]")) } catch (e: Exception) { JSONArray() }
        return MutableList(a.length()) { a.getString(it) }
    }

    fun saveList(key: String, items: List<String>) = put(key, JSONArray(items.takeLast(100)).toString())
}

/**
 * Maxfiy qiymatlarni (API kalitlar) Android Keystore'dagi AES-256-GCM kaliti bilan shifrlaydi.
 * Kalit qurilmadan chiqarib bo'lmaydi; zaxira nusxaga ham tushmaydi.
 */
object Secure {
    private const val ALIAS = "jarvis_secrets_v1"
    private const val PREFIX = "v1:"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            PREFIX + Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(c.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e("Jarvis", "encrypt failed", e)
            ""
        }
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored // eski (shifrlanmagan) qiymat — keyingi saqlashda shifrlanadi
        return try {
            val parts = stored.removePrefix(PREFIX).split(":")
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
            String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e("Jarvis", "decrypt failed", e)
            ""
        }
    }
}

object Http {
    class Res(val code: Int, val body: String)

    private fun open(url: String, method: String, headers: Map<String, String>, timeoutMs: Int): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = timeoutMs
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        return c
    }

    fun get(url: String, headers: Map<String, String> = emptyMap()): Res {
        val c = open(url, "GET", headers, 20000)
        return try {
            val code = c.responseCode
            val s = (if (code in 200..299) c.inputStream else c.errorStream)
            Res(code, s?.bufferedReader()?.use { it.readText() } ?: "")
        } finally { c.disconnect() }
    }

    fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 90000): Res {
        val c = open(url, "POST", headers, timeoutMs)
        return try {
            c.doOutput = true
            c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val s = (if (code in 200..299) c.inputStream else c.errorStream)
            Res(code, s?.bufferedReader()?.use { it.readText() } ?: "")
        } finally { c.disconnect() }
    }

    /** Vaqtinchalik xatolarda (tarmoq, 429, 5xx, 529) qayta urinadi: 1.5s, 4s kutib. */
    fun postJsonRetry(url: String, body: String, headers: Map<String, String>, cancelled: () -> Boolean): Res {
        var last: Exception? = null
        for (attempt in 0..2) {
            if (cancelled()) break
            if (attempt > 0) Thread.sleep(if (attempt == 1) 1500L else 4000L)
            try {
                val r = postJson(url, body, headers)
                if (r.code == 429 || r.code == 529 || r.code in 500..599) {
                    if (attempt < 2) { Log.w("Jarvis", "HTTP ${r.code}, retry"); continue }
                }
                return r
            } catch (e: Exception) {
                last = e
                Log.w("Jarvis", "network error, retry", e)
            }
        }
        throw last ?: Exception("cancelled")
    }

    fun postForBytes(url: String, body: String, headers: Map<String, String>): ByteArray {
        val c = open(url, "POST", headers, 60000)
        try {
            c.doOutput = true
            c.setRequestProperty("content-type", "application/json")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            if (code !in 200..299) {
                val err = c.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                throw Exception("HTTP $code $err")
            }
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }
}
