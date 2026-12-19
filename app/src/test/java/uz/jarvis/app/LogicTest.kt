package uz.jarvis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordsTest {
    @Test fun findsLatinAndCyrillic() {
        assertEquals(0, WakeWords.find("Jarvis fonarni yoq"))
        assertEquals(4, WakeWords.find("hey джарвис"))
        assertEquals(-1, WakeWords.find("salom dunyo"))
    }

    @Test fun extractsCommand() {
        assertEquals("fonarni yoq", WakeWords.commandAfter("Jarvis, fonarni yoq"))
        assertEquals("", WakeWords.commandAfter("Jarvis"))
        assertEquals("TikTok'ni och", WakeWords.commandAfter("ok Jarvis TikTok'ni och"))
        assertNull(WakeWords.commandAfter("TikTok'ni och"))
    }
}

class PhoneTextTest {
    @Test fun detectsNumbers() {
        assertTrue(PhoneText.isNumber("+998 90 123-45-67"))
        assertTrue(PhoneText.isNumber("(90) 1234567"))
        assertFalse(PhoneText.isNumber("Ali"))
        assertFalse(PhoneText.isNumber("Onam 2"))
    }

    @Test fun normalizes() {
        assertEquals("+998901234567", PhoneText.normalize("+998 (90) 123-45-67"))
        assertEquals("901234567", PhoneText.normalize("90 123 45 67"))
    }

    @Test fun comparesNumbers() {
        assertTrue(PhoneText.same("+998901234567", "90 123 45 67"))
        assertFalse(PhoneText.same("+998901234567", "+998911234567"))
        assertFalse(PhoneText.same("", ""))
    }
}

class TextCleanTest {
    @Test fun cleansForSpeech() {
        assertEquals("Salom ser. Kurs 12 800 so'm", TextClean.forSpeech("**Salom** ser.  Kurs 12 800 so'm [1]"))
        assertEquals("Manba:", TextClean.forSpeech("Manba: https://kun.uz/news"))
    }

    @Test fun detectsQuestion() {
        assertTrue(TextClean.expectsReply("Videoni joylaymi, ser?  "))
        assertFalse(TextClean.expectsReply("Bajarildi."))
    }
}

class LocalCommandsTest {
    @Test fun flashlight() {
        assertEquals(LocalCommands.Cmd("flashlight", mapOf("on" to true)), LocalCommands.match("Fonarni yoq"))
        assertEquals(LocalCommands.Cmd("flashlight", mapOf("on" to false)), LocalCommands.match("фонарни ўчир"))
    }

    @Test fun simpleOnes() {
        assertEquals("get_datetime", LocalCommands.match("Soat necha?")?.tool)
        assertEquals("battery", LocalCommands.match("batareya qancha")?.tool)
        assertEquals(LocalCommands.Cmd("volume", mapOf("action" to "down")), LocalCommands.match("ovozni pasaytir"))
        assertEquals(LocalCommands.Cmd("media", mapOf("action" to "next")), LocalCommands.match("keyingi qo'shiq"))
    }

    @Test fun complexGoesToAi() {
        assertNull(LocalCommands.match("fonarni yoqib keyin Telegramni och"))
        assertNull(LocalCommands.match("VPN'ni yoqib TikTok'dagi qoralamani joyla"))
        assertNull(LocalCommands.match("salom qandaysan"))
    }
}
