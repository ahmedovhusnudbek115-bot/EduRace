package uz.jarvis.app

/**
 * Android'ga bog'liq bo'lmagan sof mantiq — unit testlar bilan tekshiriladi (app/src/test).
 */
object WakeWords {
    /** Google nutq tanish "Jarvis" so'zini turlicha yozishi mumkin — barcha variantlar. */
    val VARIANTS = listOf(
        "jarvis", "jarviz", "djarvis", "jarwis", "jervis", "jarbis", "jarvi",
        "жарвис", "джарвис", "жарвиз", "джервис", "ҷарвис"
    )

    /** Matnda chaqiruv so'zi bo'lsa — uning boshlanish o'rni, aks holda -1. */
    fun find(text: String): Int {
        val low = text.lowercase()
        return VARIANTS.map { low.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: -1
    }

    /** "Jarvis, fonarni yoq" → "fonarni yoq";  "Jarvis" → "" ; chaqiruv yo'q → null */
    fun commandAfter(text: String): String? {
        val i = find(text)
        if (i < 0) return null
        return text.substring(i).substringAfter(' ', "").trim().trimStart(',', '.', '!', '?', ' ').trim()
    }
}

object PhoneText {
    /** Matn telefon raqamimi (ism emas)? "+998 90 123-45-67" → true, "Ali" → false */
    fun isNumber(s: String): Boolean {
        val t = s.trim()
        val digits = t.count { it.isDigit() }
        val letters = t.count { it.isLetter() }
        return digits >= 3 && letters == 0
    }

    /** Raqamni toza ko'rinishga keltiradi: bo'shliq, tire, qavslarni olib tashlaydi. */
    fun normalize(s: String): String = s.trim().filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }

    /** Ikki raqam bir kishinikimi (oxirgi 9 raqam bo'yicha: +998901234567 == 901234567) */
    fun same(a: String, b: String): Boolean {
        val x = normalize(a).filter { it.isDigit() }.takeLast(9)
        val y = normalize(b).filter { it.isDigit() }.takeLast(9)
        return x.isNotEmpty() && x == y
    }
}

object TextClean {
    /** Ovozga berishdan oldin markdown belgilari va [1] kabi havolalarni olib tashlaydi. */
    fun forSpeech(raw: String): String =
        raw.replace(Regex("\\[\\d+]"), "")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("[*#_`>|]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Javob foydalanuvchidan javob kutayaptimi (savol bilan tugaganmi) */
    fun expectsReply(answer: String): Boolean = answer.trimEnd().endsWith("?")
}
