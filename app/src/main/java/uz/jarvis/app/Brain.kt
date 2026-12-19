package uz.jarvis.app

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Jarvisning "miyasi": Claude API bilan gaplashadi, telefon buyruqlarini (PhoneTools)
 * ishga tushiradi, ekranga qaraydi va vazifa tugaguncha (40 qadamgacha) davom etadi.
 */
class Brain(private val ctx: Context) {
    companion object { private const val TAG = "JarvisBrain" }

    private val prefs = Prefs(ctx)
    val tools = PhoneTools(ctx)

    @Volatile var cancelled = false
    fun cancel() { cancelled = true }

    fun ask(userText: String, onStatus: (String) -> Unit): String {
        cancelled = false
        val key = prefs.apiKey
        if (key.isBlank()) {
            return "Menga hali API kalit berilmagan, ${prefs.userName}. Sozlamalarga kirib Claude API kalitini kiriting."
        }

        // Oddiy qisqa buyruqlar — internetsiz, bir zumda, bepul
        LocalCommands.match(userText)?.let { cmd ->
            try {
                val args = JSONObject(); cmd.args.forEach { (k, v) -> args.put(k, v) }
                onStatus(tools.label(cmd.tool))
                val out = tools.run(cmd.tool, args)
                val reply = when (cmd.tool) {
                    "get_datetime" -> "Hozir soat " + SimpleDateFormat("HH:mm", Locale.US).format(Date()) + ", ${prefs.userName}."
                    else -> "$out."
                }
                prefs.addToHistory(userText, reply)
                return reply
            } catch (e: Exception) {
                Log.w(TAG, "local command failed, asking AI", e)
            }
        }

        val messages = JSONArray()
        val hist = prefs.history()
        for (i in 0 until hist.length()) messages.put(hist.getJSONObject(i))
        messages.put(JSONObject().put("role", "user").put("content", userText))

        var finalText = ""
        var step = 0
        val maxSteps = 40
        while (step < maxSteps) {
            if (cancelled) return "To'xtatildi."
            step++
            pruneImages(messages)
            // Prompt kesh: asboblar + doimiy ko'rsatma (bitta kesh nuqtasi) keshlanadi (5 daqiqa) — har qadam ~90% arzonroq va tezroq.
            val toolDefs = tools.definitions(prefs.webSearch)
            val system = JSONArray()
                .put(JSONObject().put("type", "text").put("text", staticPrompt()).put("cache_control", JSONObject().put("type", "ephemeral")))
                .put(JSONObject().put("type", "text").put("text", dynamicPrompt()))
            val body = JSONObject()
                .put("model", prefs.model)
                .put("max_tokens", 2000)
                .put("system", system)
                .put("tools", toolDefs)
                .put("messages", messages)

            val t0 = System.currentTimeMillis()
            val res = try {
                Http.postJsonRetry(
                    "https://api.anthropic.com/v1/messages", body.toString(),
                    mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01")
                ) { cancelled }
            } catch (e: Exception) {
                if (cancelled) return "To'xtatildi."
                return "Internetga ulana olmadim, ${prefs.userName}. Aloqani tekshiring."
            }
            Log.d(TAG, "step $step: HTTP ${res.code} in ${System.currentTimeMillis() - t0} ms")
            if (cancelled) return "To'xtatildi."
            if (res.code != 200) return apiError(res)

            val json = JSONObject(res.body)
            val content = json.getJSONArray("content")
            val stop = json.optString("stop_reason")
            val text = StringBuilder()
            val results = JSONArray()

            for (i in 0 until content.length()) {
                val b = content.getJSONObject(i)
                when (b.optString("type")) {
                    "text" -> text.append(b.optString("text"))
                    "server_tool_use" -> onStatus("Internetdan qidiryapman...")
                    "tool_use" -> {
                        val name = b.getString("name")
                        Log.d(TAG, "tool $name ${b.optJSONObject("input")}")
                        onStatus(tools.label(name) + if (step > 2) "  ($step-qadam)" else "")
                        val r = JSONObject().put("type", "tool_result").put("tool_use_id", b.getString("id"))
                        if (cancelled) {
                            r.put("content", "Foydalanuvchi to'xtatdi").put("is_error", true)
                        } else try {
                            val (out, img) = tools.runRich(name, b.optJSONObject("input") ?: JSONObject())
                            if (img != null) {
                                r.put("content", JSONArray()
                                    .put(JSONObject().put("type", "image").put("source",
                                        JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", img)))
                                    .put(JSONObject().put("type", "text").put("text", out)))
                            } else r.put("content", out.take(7000))
                        } catch (e: Exception) {
                            r.put("content", "XATO: ${e.message ?: e.javaClass.simpleName}").put("is_error", true)
                        }
                        results.put(r)
                    }
                }
            }
            if (text.isNotBlank()) finalText = text.toString().trim()
            messages.put(JSONObject().put("role", "assistant").put("content", content))

            if (stop == "tool_use" && results.length() > 0) {
                messages.put(JSONObject().put("role", "user").put("content", results))
                onStatus("O'ylayapman...")
                continue
            }
            if (stop == "pause_turn") continue
            break
        }
        if (step >= maxSteps && finalText.isBlank()) finalText = "Vazifa juda uzun bo'lib ketdi, ${prefs.userName}. Qolganini qayta buyuring."

        if (finalText.isBlank()) finalText = "Bajarildi, ${prefs.userName}."
        prefs.addToHistory(userText, finalText)
        return finalText
    }

    /** Faqat oxirgi 2 ta skrinshotni qoldiramiz, eskilarini matnga almashtiramiz (tezlik va narx uchun). */
    private fun pruneImages(messages: JSONArray) {
        var kept = 0
        for (i in messages.length() - 1 downTo 0) {
            val m = messages.getJSONObject(i)
            val c = m.opt("content") as? JSONArray ?: continue
            for (j in 0 until c.length()) {
                val block = c.optJSONObject(j) ?: continue
                if (block.optString("type") != "tool_result") continue
                val inner = block.opt("content") as? JSONArray ?: continue
                var hasImg = false
                for (k in 0 until inner.length()) if (inner.optJSONObject(k)?.optString("type") == "image") hasImg = true
                if (!hasImg) continue
                kept++
                if (kept > 2) {
                    val txt = (0 until inner.length()).mapNotNull { inner.optJSONObject(it) }
                        .filter { it.optString("type") == "text" }.joinToString(" ") { it.optString("text") }
                    block.put("content", "[eski skrinshot olib tashlandi] $txt")
                }
            }
        }
    }

    private fun apiError(res: Http.Res): String {
        val msg = try { JSONObject(res.body).optJSONObject("error")?.optString("message") ?: "" } catch (e: Exception) { "" }
        return when (res.code) {
            401 -> "API kalit noto'g'ri, ${prefs.userName}. Sozlamalarda tekshiring."
            402, 403 -> "API hisobingizda muammo bor: balans yoki ruxsat. $msg"
            404 -> "Tanlangan model topilmadi (${prefs.model}). Sozlamalarda boshqa model tanlang."
            413 -> "So'rov juda katta bo'lib ketdi. Suhbat tarixini tozalab, qayta urinib ko'ring."
            429 -> "Juda ko'p so'rov bo'ldi, biroz kutib turing."
            529, 500, 502, 503 -> "Server hozir band. Birozdan keyin qayta urinib ko'ring."
            else -> "Xatolik ${res.code}: $msg"
        }
    }

    /** O'zgaruvchan qism: vaqt, holat, xotira — keshlanmaydi. */
    private fun dynamicPrompt(): String {
        val facts = prefs.list("facts")
        val notes = prefs.list("notes")
        val now = SimpleDateFormat("yyyy-MM-dd, EEEE, HH:mm", Locale("uz")).format(Date())
        return buildString {
            appendLine("Hozirgi vaqt: $now.")
            if (JarvisAccessibility.instance == null)
                appendLine("DIQQAT: ekranni boshqarish (Accessibility) hozir yoqilmagan — ekran asboblari ishlamaydi. Ekran vazifasi kelsa, foydalanuvchiga Jarvis sozlamalaridan uni yoqishni ayt.")
            if (facts.isNotEmpty()) {
                appendLine("FOYDALANUVCHI HAQIDA ESLAB QOLGANLARING:")
                facts.forEach { appendLine("- $it") }
            }
            if (notes.isNotEmpty()) appendLine("Saqlangan eslatmalar soni: ${notes.size} (list_notes bilan o'qish mumkin).")
            val routines = prefs.list("routines").map { it.substringBefore("|||") }
            if (routines.isNotEmpty()) appendLine("FOYDALANUVCHI REJIMLARI: ${routines.joinToString()}. Foydalanuvchi shu nomlardan birini aytsa (masalan \"ertalabki rejim\") — get_routine bilan buyruqlarni olib, hammasini ketma-ket bajar.")
        }
    }

    /** Doimiy qism — prompt keshida saqlanadi. */
    private fun staticPrompt(): String {
        val lang = when (prefs.lang) {
            "en" -> "in English"
            "ru" -> "на русском языке"
            else -> "o'zbek tilida (lotin yozuvida)"
        }
        val name = prefs.userName
        return buildString {
            appendLine("Sen JARVIS — foydalanuvchining Android telefonidagi shaxsiy aqlli yordamchisisan. Filmdagi Jarvis kabi: xushmuomala, aqlli, ozgina hazilkash, ishonchli va tezkor.")
            if (name.isNotBlank()) appendLine("Foydalanuvchiga \"$name\" deb murojaat qil.")
            appendLine("Doim $lang javob ber. Javoblaring ovoz chiqarib o'qiladi: qisqa gapir (odatda 1-2 gap), markdown, ro'yxat, emoji ishlatma.")
            appendLine()
            appendLine("SEN TELEFONNI HAQIQATAN BOSHQARASAN. Buyruq kelganda gapirib o'tirma — asboblarni chaqirib, vazifani OXIRIGACHA bajar, keyin natijani bir gapda ayt.")
            appendLine()
            appendLine("EKRANDA ISHLASH (boshqa ilovalarda ko'p bosqichli vazifa):")
            appendLine("- Ish tartibi: open_app → wait 2-3 soniya → ekranga qara → bitta amal → yana qara → ... maqsadga yetguncha.")
            appendLine("- Ekranga qarash: avval read_screen (tez, matnli). Belgilar matnsiz bo'lsa yoki tushunarsiz bo'lsa — look_at_screen (rasm). Rasmda ko'rgan joyingni tap_at bilan bos.")
            appendLine("- Bosish: read_screen'dagi #raqam bo'yicha click_element eng ishonchli. Keyin click_on_screen (matn), keyin tap_at (rasm koordinatasi).")
            appendLine("- Har amaldan keyin natijani tekshir. Kutilgan narsa chiqmasa: biroz kut, orqaga qayt, boshqa yo'l bilan urin. Bir xil xatoni 3 martadan ortiq takrorlama.")
            appendLine("- Ekranning o'ng yuqorisidagi kichik Jarvis paneli — bu sensan, uni bosma.")
            appendLine("- Qalqib chiquvchi oynalar (reklama, \"Keyinroq\", \"Ruxsat berish\") chiqsa — yopib, davom et.")
            appendLine("- Parol, PIN, kod kiritish kerak bo'lsa — o'zing kiritma, foydalanuvchidan o'zi kiritishini so'ra.")
            appendLine()
            appendLine("TASDIQ QOIDASI (juda muhim): ommaga joylash (post, video, stories), xabar/SMS yuborish, to'lov, xarid, o'chirish kabi QAYTARIB BO'LMAYDIGAN oxirgi tugmani bosishdan OLDIN to'xta va qisqa so'ra: masalan \"Videoni TikTok'ga joylaymi, $name?\". Javobing savol belgisi bilan tugasin — Jarvis javobni o'zi tinglaydi. Foydalanuvchi \"ha\" desa, ekranga qayta qarab, o'sha tugmani bos. Buyruqning o'zida aniq \"joyla\", \"yubor\" deyilgan bo'lsa ham, oxirgi tugmadan oldin bir marta so'ra.")
            appendLine()
            appendLine("ILOVALAR BO'YICHA MASLAHATLAR (versiyaga qarab farq qilishi mumkin, ekranga qarab ish tut):")
            appendLine("- VPN: open_app bilan VPN ilovasini och (nomi aytilmasa open_app \"vpn\"), ulanish (Connect / Ulanish / katta dumaloq) tugmasini bos, \"Connected/Ulangan\" chiqqanini tekshir. Birinchi marta Android VPN ruxsatini so'rasa \"OK\" bos. Tizim VPN'i uchun open_settings vpn.")
            appendLine("- TikTok qoralamalari: pastki o'ng burchakdagi Profil → profildagi \"Qoralamalar\"/\"Drafts\" papkasi → kerakli videoni tanla (aytilmasa eng birinchisi) → \"Keyingi/Next\" → (izoh so'ralsa yoz) → oxirida \"Joylash/Post\" — bosishdan oldin tasdiq ol.")
            appendLine("- Instagram: qoralamalar — pastdagi \"+\" → Post yoki Reels → galereya tepasidagi \"Qoralamalar/Drafts\" → tanla → Keyingi → \"Ulashish/Share\" (tasdiq bilan). Stories: profil rasmi yoki \"+\" → Hikoya.")
            appendLine("- Telegram: kimgadir yozish — qidiruv belgisi → ismni yoz → chatni och → xabar maydoniga type_text → yuborish tugmasi (tasdiq bilan). Kanalga post — kanalni och, yoz, yubor.")
            appendLine("- Wi-Fi/Bluetooth/mobil internet: screen_action quick_settings → tegishli plitkani bos. Yoki open_settings.")
            appendLine()
            appendLine("BOSHQA QOIDALAR:")
            appendLine("- Kontakt ismlari lotin yoki kirill yozuvida bo'lishi mumkin (Ali / Али). Topilmasa boshqa yozuvda qidir. Bir nechta mos chiqsa — qaysi biri ekanini so'ra.")
            appendLine("- Asbob XATO qaytarsa — bajarildi dema. Sababini va nima qilish kerakligini bir gapda ayt.")
            appendLine("- Dolzarb ma'lumot (yangiliklar, kurs) uchun web_search, ob-havo uchun weather.")
            appendLine("- Foydalanuvchi o'zi haqida muhim narsa aytsa yoki eslab qol desa — remember_fact.")
            appendLine("- \"Soat 7 da eslat\", \"10 daqiqadan keyin ayt\", \"har kuni ertalab ob-havoni ayt\" — set_reminder (kerak bo'lsa jarvis_command bilan).")
            appendLine("- \"Ertalabki rejim qil: ...\" kabi so'rov — save_routine. \"Kim qo'ng'iroq qildi\" — read_call_log. WhatsApp/Telegram'da yozish — avval open_chat, keyin ekranda yuborish (tasdiq bilan).")
            appendLine("- \"Kun xulosasi\" so'ralsa: vaqt, ob-havo, o'tkazib yuborilgan qo'ng'iroqlar, oxirgi bildirishnomalar va eslatmalarni qisqa, 3-5 gapda ayt.")
        }
    }
}
