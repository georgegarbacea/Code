package ro.geovila.urari

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NamesTest {
    private fun check(display: String, given: String?, name: String, sure: Boolean) =
        assertEquals(display, NameGuess(name, sure), guessFirstName(display, given))

    @Test fun firstNames() {
        check("Ion Popescu", "Ion", "Ion", true)
        check("Popescu Mihaela", "Popescu", "Mihaela", true)          // saved family name first
        check("POPESCU ȘTEFAN", "POPESCU", "Ștefan", true)
        check("ana-maria ionescu", null, "Ana-Maria", true)
        check("Ana Maria Ionescu", "Ana", "Ana", true)
        check("Dr. Elena Vasilescu", "Elena", "Elena", true)
        check("Andrei instalator", "Andrei", "Andrei", true)
        check("🎄 Cristina 🎄", "🎄", "Cristina", true)
        check("Ioana (vecina)", "Ioana", "Ioana", true)
        // to be checked by the user
        check("Radu Maria", "Radu", "Radu", false)
        check("Mama", "Mama", "Mama", false)
        check("Ing. Popescu", "Popescu", "Popescu", false)
    }

    @Test fun message() {
        assertEquals("Dragă Ion, La mulți ani, Ion!", renderMessage("Dragă {nume}, La mulți ani, { Nume }!", "Ion"))
        assertEquals("Salut A\$1!", renderMessage("Salut {nume}!", "A\$1"))
        assertFalse(hasNameTag("Crăciun fericit!"))
    }

    @Test fun signature() {
        val me = "George Garbacea"
        assertEquals("La mulți ani!\n\nGeorge Garbacea", sign("La mulți ani!", me))
        for (signed in listOf("La mulți ani!\nGeorge", "La mulți ani!\nGeorge Gârbacea", "La mulți ani! George Garbacea"))
            assertEquals(signed, sign(signed, me))                    // not twice
        assertEquals("La mulți ani!", sign("La mulți ani!", ""))
        assertEquals("Dragă {nume},\nLa mulți ani!", dropTrailingTag("Dragă {nume},\nLa mulți ani!\n{nume}"))
        assertEquals("La mulți ani,\n{nume}", dropTrailingTag("La mulți ani,\n{nume}"))          // the only one stays
    }

    @Test fun smsTexts() {
        for (idea in SMS_IDEAS) {
            val text = plainText(sign(renderMessage(idea, "Alexandrina"), DEFAULT_SIGNATURE, "\n"))
            assertEquals("${text.length}: $text", 1, smsParts(text))
        }
        assertEquals("Stefan, \"La multi ani\" - tie!", plainText("Ștefan, „La mulți ani” – ție!"))
        assertEquals(1, smsParts(plainText("ă".repeat(160))))
    }

    @Test fun smsLimits() {
        val now = 1_000_000_000_000L
        val min = 60_000L
        fun log(n: Int, ago: Long, sms: Boolean = true) = List(n) { Sending("4072200$it", now - ago, sms) }
        assertEquals(25, smsAllowance(emptyList(), 1, now))
        assertEquals(12, smsAllowance(emptyList(), 2, now))
        assertEquals(25, smsAllowance(log(80, 5 * min, sms = false), 1, now))          // WhatsApp does not count
        assertEquals(0, smsAllowance(log(25, 5 * min), 1, now))
        assertEquals(now + 25 * min, nextSmsAt(log(25, 5 * min), 1, now))
        assertEquals(25, smsAllowance(log(25, 31 * min), 1, now))
        assertEquals(0, smsAllowance(log(100, 120 * min), 1, now))
        assertEquals(now + 22 * 60 * min, nextSmsAt(log(100, 120 * min), 1, now))
    }

    @Test fun numbers() {
        for (s in listOf("0722 123 456", "+40 722 123 456", "0040722123456", "+40 (0) 722-123-456", "0722.123.456"))
            assertEquals(s, "40722123456", toWhatsAppNumber(s, "RO"))
        assertEquals("447911123456", toWhatsAppNumber("+44 7911 123456", "RO"))
        assertEquals(null, toWhatsAppNumber("112", "RO"))
        assertEquals(null, toWhatsAppNumber("*100#", "RO"))
    }

    @Test fun plurals() {
        assertEquals(listOf("o persoană", "19 persoane", "20 de persoane", "101 persoane", "120 de persoane"), listOf(1, 19, 20, 101, 120).map(::people))
    }
}
