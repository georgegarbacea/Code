package ro.geovila.urari

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.telephony.SmsManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.IdlingPolicies
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowPowerManager
import java.time.Duration
import java.util.concurrent.TimeUnit

private const val WA = "vnd.android.cursor.item/vnd.com.whatsapp.profile"

/** An invented phone book. Honours the columns that are asked for and the MIME types in the query. */
class FakeContacts : ContentProvider() {
    companion object { var extra = 0 }
    private val rows = mutableListOf<List<Any?>>()          // id, name, mime, data1, data2
    private fun add(id: Long, name: String, given: String, vararg phones: Pair<String, Int>, wa: String? = null) {
        rows += listOf(id, name, StructuredName.CONTENT_ITEM_TYPE, name, given)
        phones.forEach { rows += listOf(id, name, Phone.CONTENT_ITEM_TYPE, it.first, it.second) }
        wa?.let { rows += listOf(id, name, WA, "$it@s.whatsapp.net", null) }
    }
    override fun onCreate(): Boolean {
        add(1, "Popescu Mihaela", "Popescu", "0722 000 001" to 2, wa = "40722000001")
        add(2, "Andrei Ionescu", "Andrei", "021 000 0002" to 1, "+40722000002" to 2, wa = "40722000002")
        add(3, "Radu Maria", "Radu", "0722000003" to 2, wa = "40722000003")
        add(4, "Ștefan instalator", "Ștefan", "0722000004" to 2)
        add(5, "Andrei I. (vechi)", "Andrei", "0722000002" to 2, wa = "40722000002")          // same number twice
        add(6, "Primărie", "Primărie", "021 000 0006" to 1)                                   // landline, no WhatsApp
        repeat(extra) { add(100L + it, "Ioana Test$it", "Ioana", "07331%05d".format(it) to 2, wa = "407331%05d".format(it)) }
        add(7, "Elena Dumitrescu", "Elena", "0722000007" to 2, wa = "40722000007")
        return true
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
        val cols = listOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.DISPLAY_NAME_PRIMARY, ContactsContract.Data.MIMETYPE, "data1", "data2")
        return MatrixCursor(p!!).apply { rows.filter { it[2] in a!! }.forEach { r -> addRow(p.map { r[cols.indexOf(it)] }) } }
    }
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
/** Uses the real activity, start to end, on the size of a Galaxy S25 Ultra with a large font; pictures go to build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h832dp-450dpi")
abstract class AppTestBase {
    protected val app: Application get() = ApplicationProvider.getApplicationContext()
    protected val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            IdlingPolicies.setMasterPolicyTimeout(15, TimeUnit.SECONDS)
            RuntimeEnvironment.setFontScale(1.3f)
            Robolectric.buildContentProvider(FakeContacts::class.java).create(ContactsContract.AUTHORITY)
            shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = WHATSAPP })
        }
    }).around(rule)

    protected fun shot(name: String) { rule.waitForIdle(); captureScreenRoboImage("build/screens/$name.png") }
    protected fun tap(text: String) { rule.onNodeWithText(text).performClick(); rule.waitForIdle() }
    protected fun tab(text: String) { rule.onAllNodesWithText(text)[0].performClick(); rule.waitForIdle() }
    protected fun opened(): Intent? = shadowOf(rule.activity).nextStartedActivity
    protected fun allow() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitUntil(5000) { rule.onAllNodesWithText("Elena Dumitrescu").fetchSemanticsNodes().isNotEmpty() }
    }
}

class FlowTest : AppTestBase() {
    @Test fun wholeFlow() {
        shot("1-mesaj")
        tap("WhatsApp")
        // the message written elsewhere and copied, without a place for the name
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", "Crăciun fericit & un an bun! 🎄\n"))
        tap("Lipește mesajul copiat")
        rule.onNodeWithText("Pune „Dragă {nume},” la început").performScrollTo().performClick()
        shot("1b-lipit")
        tap("Alege persoanele")
        shot("2-permisiune")
        allow()

        // one row per number, only those on WhatsApp at first
        rule.onNodeWithText("Toți 4").assertExists()
        rule.onNodeWithText("Primărie").assertDoesNotExist()
        tap("Arată și fără WhatsApp")
        rule.onNodeWithText("Toți 5").assertExists()                // + Ștefan; the landline stays out
        tap("Doar cei cu WhatsApp")
        tap("Bifează toate din listă")
        shot("3-persoane")

        // "Radu Maria" is Maria
        tap("De verificat 1")
        tap("Radu ?")
        tap("Maria")
        shot("4-nume")
        tap("Salvează")
        rule.onNodeWithText("De verificat 0").assertExists()
        tap("Continuă cu 4 persoane")
        shot("5-trimite")

        tap("Deschide în WhatsApp")
        val first = opened()!!
        assertEquals(WHATSAPP, first.`package`)
        assertEquals("40722000002", first.data!!.getQueryParameter("phone"))
        assertEquals("Dragă Andrei,\n\nCrăciun fericit & un an bun! 🎄\n\nGeorge Garbacea", first.data!!.getQueryParameter("text"))
        shot("6-revenit")

        tap("Trimis. Urmează Elena Dumitrescu")
        assertEquals("40722000007", opened()!!.data!!.getQueryParameter("phone"))
        tap("Trimis. Urmează Popescu Mihaela")
        assertTrue(opened()!!.data!!.getQueryParameter("text")!!.startsWith("Dragă Mihaela,"))
        tap("Sari peste")
        assertNull(opened())
        tap("Deschide în WhatsApp")
        assertTrue(opened()!!.data!!.getQueryParameter("text")!!.startsWith("Dragă Maria,"))

        // Android closes the app while WhatsApp is open: nothing is lost
        val again = AppModel(app)
        assertEquals("40722000003", again.pending)
        assertEquals(setOf("40722000002", "40722000007"), again.sent)

        tap("Trimis. Am terminat")
        shot("7-gata")
        rule.onNodeWithText("Ai trimis urarea la 3 persoane. Ai sărit peste o persoană.").assertExists()
        tap("Începe o rundă nouă"); shot("8-runda-noua"); tap("Renunță")
        tap("Persoane")
        rule.onNodeWithText("Trimise 3").assertExists()
        rule.onNodeWithText("Aleși 1").assertExists()              // the skipped one
        rule.onAllNodesWithText("Trimis azi", substring = true).assertCountEquals(3)
        shot("9-persoane-trimise")
        tap("Statistică")
        rule.onAllNodesWithText("3").assertCountEquals(3)          // this round, all rounds, today
        shot("10-statistica")

        // marked by mistake: back in the queue, out of the count
        tap("Persoane"); rule.onAllNodesWithText("Anulează")[0].performClick(); rule.waitForIdle()
        rule.onNodeWithText("Aleși 2").assertExists()
        assertEquals(2, AppModel(app).log.size)
        tap("Trimite")
        rule.onNodeWithText("Andrei Ionescu").assertExists()
        rule.onNodeWithText("Trimise 2 din 4 · sărite 1").assertExists()
        tap("Deschide în WhatsApp"); opened(); tap("Trimis. Am terminat")

        tap("Reia-i pe cei săriți")
        rule.onNodeWithText("Popescu Mihaela").assertExists()
    }
}

/** The data left on the phone by version 1.0, which only knew who got the message, not when. */
class UpdateTest : AppTestBase() {
    @Test fun keepsWhatWasSent() {
        app.getSharedPreferences("urari", 0).edit().clear()
            .putString("message", "Dragă {nume},\nCrăciun fericit!\n{nume}").putString("names", """{"40722000003":"Maria"}""").putStringSet("selected", setOf("40722000001", "40722000002")).putStringSet("sent", setOf("40722000002")).commit()
        val m = AppModel(app)
        assertEquals(listOf(Sending("40722000002", 0)), m.log)
        val corrected = Person("40722000003", "Radu Maria", guessFirstName("Radu Maria", "Radu"), true)
        assertEquals("Maria", m.nameOf(corrected))                  // names corrected by the user stay, and count as checked
        assertTrue(!m.needsCheck(corrected) && m.textFor(corrected).startsWith("Maria, "))
        m.chooseWay(false)
        assertEquals("Dragă Ana,\nCrăciun fericit!\n\nGeorge Garbacea", m.textFor("Ana"))
        m.markSent(Person("40722000001", "Popescu Mihaela", NameGuess("Mihaela", true), true))
        val again = AppModel(app)
        assertEquals(2, again.log.size)
        assertEquals(listOf("Azi" to 1, "Mai devreme" to 1), perDay(again.log).map { dayLabel(it.first) to it.second })
        again.startOver()                                          // a new round keeps the grand total
        assertEquals(0 to 2, AppModel(app).let { it.sent.size to it.log.size })
    }
}

abstract class SmsTestBase : AppTestBase() {
    protected val sms get() = shadowOf(app.getSystemService(SmsManager::class.java))
    protected fun time(ms: Long) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); rule.waitForIdle() }
    /** The network's answer for the last message. */
    protected fun answer(code: Int) { sms.lastSentMultipartTextMessageParams.sentIntents.forEach { it.send(code) }; time(10) }

}

class SmsTest : SmsTestBase() {
    @Test fun batch() {
        tab("Persoane"); allow()
        tap("Bifează toate din listă")
        tab("Trimite")
        shot("s1-permisiune")
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitForIdle()

        // "Radu Maria" is not sure, so she is left out
        rule.onNodeWithText("La o persoană nu sunt sigur", substring = true).assertExists()
        tap("Trimite la 3 persoane")
        assertNull(sms.lastSentMultipartTextMessageParams)              // nothing before the confirmation
        shot("s2-confirmare")
        tap("Renunță")
        assertNull(sms.lastSentMultipartTextMessageParams)
        tap("Trimite la 3 persoane")
        rule.onAllNodesWithText("Trimite").filterToOne(hasAnyAncestor(isDialog())).performClick(); time(10)

        val first = sms.lastSentMultipartTextMessageParams
        assertEquals("+40722000002", first.destinationAddress)
        assertEquals(1, first.parts.size)
        assertTrue(first.parts[0], first.parts[0].startsWith("Andrei, ") && first.parts[0].contains("\nGeorge Garbacea\nPS: SMS old school, ca in 2006!"))
        assertEquals(setOf("40722000002"), AppModel(app).inFlight)          // closed now, it would ask, not send again
        shot("s3-trimite")
        answer(Activity.RESULT_OK)
        assertEquals(setOf("40722000002"), AppModel(app).sent)

        time(1000)
        assertEquals("+40722000002", sms.lastSentMultipartTextMessageParams.destinationAddress)          // not faster than the pace
        time(2000)
        assertEquals("+40722000007", sms.lastSentMultipartTextMessageParams.destinationAddress)
        answer(SmsManager.RESULT_ERROR_GENERIC_FAILURE)             // one bad number does not stop the rest
        time(3000)
        assertEquals("+40722000001", sms.lastSentMultipartTextMessageParams.destinationAddress)
        answer(Activity.RESULT_OK)
        rule.onNodeWithText("Nu a plecat către Elena Dumitrescu. Apar la sărite.").assertExists()
        AppModel(app).let { assertEquals(2, it.sent.size); assertTrue(it.inFlight.isEmpty()); assertEquals(setOf("40722000007"), it.skipped) }
        shot("s4-oprit")

        // the doubtful name, sent without a name; no answer at all: the user has to look
        tap("Trimite-le fără nume")
        tap("Trimite un SMS")
        rule.onAllNodesWithText("Trimite").filterToOne(hasAnyAncestor(isDialog())).performClick(); time(10)
        sms.lastSentMultipartTextMessageParams.let {
            assertEquals("+40722000003", it.destinationAddress)
            assertTrue(it.parts[0], it.parts[0].startsWith("Sarbatori fericite"))
        }
        time(SMS_TIMEOUT_MS + 1000)
        rule.onNodeWithText("A plecat mesajul către Radu Maria?").assertExists()
        shot("s5-nesigur")
        tap("Da, a plecat")
        rule.onNodeWithText("Gata!").assertExists()
        assertEquals(3, AppModel(app).sent.size)
    }

}

class SmsBatchTest : SmsTestBase() {
    init { FakeContacts.extra = 60 }          // each class runs in its own process

    @Test fun fifty() {
        tab("Persoane"); allow(); tap("Bifează toate din listă")
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        tab("Trimite"); tap("Trimite la 63 de persoane")
        shot("s6-calup")
        tap("Doar următorii 50"); time(10)
        // a slow network does not hold up the rest, but at most four wait for its answer
        val waiting = mutableListOf(sms.lastSentMultipartTextMessageParams)
        repeat(SMS_AT_ONCE + 3) { time(SMS_PACE_MS); sms.lastSentMultipartTextMessageParams.let { if (it !== waiting.last()) waiting += it } }
        assertEquals(SMS_AT_ONCE, waiting.map { it.destinationAddress }.distinct().size)
        assertEquals(SMS_AT_ONCE, AppModel(app).inFlight.size)
        assertEquals(0, AppModel(app).sent.size)
        waiting.forEach { w -> w.sentIntents.forEach { it.send(Activity.RESULT_OK) } }; time(10)
        assertEquals(SMS_AT_ONCE, AppModel(app).sent.size)
        repeat(50 - SMS_AT_ONCE) { answer(Activity.RESULT_OK); time(SMS_PACE_MS - 10) }          // one answer for each message
        time(20_000)
        assertEquals(50, AppModel(app).sent.size)
        shot("s7-dupa-calup")
        tap("Trimite la 13 persoane")          // the next ones wait for a new tap
        rule.onNodeWithText("Doar următorii 50").assertDoesNotExist()
    }
}

class SmsDiagnosticTest : SmsTestBase() {
    @Test fun saysWhy() {
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        tab("Persoane"); allow(); tab("Statistică")
        rule.onNode(hasSetTextAction()).performScrollTo().performTextInput("0722 000 009")
        rule.onNodeWithText("Trimite testul").performScrollTo().performClick(); time(10)
        assertEquals("+40722000009", sms.lastSentMultipartTextMessageParams.destinationAddress)
        // the network's answer: refused, operator determined barring
        sms.lastSentMultipartTextMessageParams.sentIntents.single()
            .send(app, SmsManager.RESULT_ERROR_GENERIC_FAILURE, Intent().putExtra("errorCode", 8)); time(10)
        rule.onNodeWithText("Pare o restricție pusă de operator", substring = true).performScrollTo()
        rule.onNodeWithText("RESULT_ERROR_GENERIC_FAILURE (1), cauza rețelei: 8", substring = true).assertExists()
        shot("s8-diagnostic")
        assertEquals(0, AppModel(app).log.size)
        assertTrue(SmsError(SmsManager.RESULT_ERROR_LIMIT_EXCEEDED, 0).meaning.startsWith("Android"))
    }
}

class SmsFailureTest : SmsTestBase() {
    @Test fun stopsWhenNothingGoesOut() {
        tab("Persoane"); allow(); tap("Bifează toate din listă")
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        tab("Trimite"); tap("Trimite-le fără nume"); tap("Trimite la 4 persoane")
        rule.onAllNodesWithText("Trimite").filterToOne(hasAnyAncestor(isDialog())).performClick(); time(10)
        repeat(3) { answer(SmsManager.RESULT_ERROR_NO_SERVICE); time(3000) }
        assertEquals("+40722000001", sms.lastSentMultipartTextMessageParams.destinationAddress)          // the fourth was not tried
        rule.onNodeWithText("Nu a plecat către Andrei Ionescu, Elena Dumitrescu, Popescu Mihaela.", substring = true).assertExists()
        AppModel(app).let { assertEquals(0, it.sent.size + it.skipped.size + it.inFlight.size) }
        // only the first one, as a trial
        tap("Trimite la 4 persoane"); tap("Doar primul, de probă"); time(10)
        answer(Activity.RESULT_OK); time(10_000)
        assertEquals(setOf("40722000002"), AppModel(app).sent)
        rule.onNodeWithText("Trimite la 3 persoane").assertExists()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SendServiceTest {
    @Test fun runs() {
        val c = Robolectric.buildService(SendService::class.java).create().startCommand(0, 1)
        assertEquals("Trimit urările prin SMS", shadowOf(c.get()).lastForegroundNotification.extras.getString("android.title"))
        assertTrue(ShadowPowerManager.getLatestWakeLock().isHeld)
        c.destroy()
        assertTrue(!ShadowPowerManager.getLatestWakeLock().isHeld)
    }
}

class NobodyChosenTest : AppTestBase() {
    @Test fun nobodyChosen() {
        tab("Persoane"); allow(); tab("Trimite")
        rule.onNodeWithText("Nu ai ales pe nimeni").assertExists()
    }
}
