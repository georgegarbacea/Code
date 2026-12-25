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

    @Test fun postscript() {
        val me = "George Garbacea"
        assertEquals("La mulți ani!\nGeorge Garbacea\nPS: ca in 2006", sign("La mulți ani!\nPS: ca in 2006", me, "\n"))
        assertEquals("La mulți ani!\n\nGeorge Garbacea\n\nP.S. ne vedem", sign("La mulți ani!\n\nP.S. ne vedem", me))
        assertEquals("La mulți ani!\nGeorge\nPS: bip", sign("La mulți ani!\nGeorge\nPS: bip", me, "\n"))          // already signed
        assertEquals("Sper că ești bine.\nPsihologic, da.\nGeorge Garbacea", sign("Sper că ești bine.\nPsihologic, da.", me, "\n"))
    }

    @Test fun smsTexts() {
        for (idea in SMS_IDEAS) {
            val text = plainText(sign(renderMessage(idea, "Alexandrina"), DEFAULT_SIGNATURE, "\n"))
            assertEquals("${text.length}: $text", 1, smsParts(text))
        }
        assertEquals("Stefan, \"La multi ani\" - tie!", plainText("Ștefan, „La mulți ani” – ție!"))
        assertEquals(1, smsParts(plainText("ă".repeat(160))))
    }

    @Test fun withoutName() {
        assertEquals("Sarbatori fericite!", renderWithoutName("{nume}, Sarbatori fericite!"))
        assertEquals("Crăciun fericit!", renderWithoutName("Dragă {nume},\n\ncrăciun fericit!"))
        for (idea in SMS_IDEAS) assertFalse(renderWithoutName(idea), renderWithoutName(idea).let { "{" in it || it.startsWith(",") })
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
