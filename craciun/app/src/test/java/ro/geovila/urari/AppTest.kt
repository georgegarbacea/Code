package ro.geovila.urari

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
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
import java.util.concurrent.TimeUnit

private const val WA = "vnd.android.cursor.item/vnd.com.whatsapp.profile"

/** An invented phone book. Honours the columns that are asked for and the MIME types in the query. */
class FakeContacts : ContentProvider() {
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
        rule.onNode(hasSetTextAction()).performTextReplacement("Dragă {nume}, Crăciun fericit & un an bun! 🎄")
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
        assertEquals("Dragă Andrei, Crăciun fericit & un an bun! 🎄", first.data!!.getQueryParameter("text"))
        shot("6-revenit")

        tap("Trimis. Urmează Elena")
        assertEquals("40722000007", opened()!!.data!!.getQueryParameter("phone"))
        tap("Trimis. Urmează Mihaela")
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
        tap("Reia-i pe cei săriți")
        rule.onNodeWithText("Popescu Mihaela").assertExists()
    }
}

class NobodyChosenTest : AppTestBase() {
    @Test fun nobodyChosen() {
        tab("Persoane"); allow(); tab("Trimite")
        rule.onNodeWithText("Nu ai ales pe nimeni").assertExists()
    }
}
