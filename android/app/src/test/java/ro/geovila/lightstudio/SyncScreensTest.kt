package ro.geovila.lightstudio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ro.geovila.lightstudio.core.BlowKind
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.Feedback
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.SongScore
import ro.geovila.lightstudio.core.Sync2Settings
import ro.geovila.lightstudio.ui.AppRoot
import ro.geovila.lightstudio.ui.C
import ro.geovila.lightstudio.ui.GeoVilaTheme
import ro.geovila.lightstudio.ui.SyncScreen

/** The page of Super Sync 2.0 as it is on the phone, with the song of the demo; and what its buttons do. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h750dp-450dpi")
class SyncScreensTest {
    @get:Rule val rule = createComposeRule()

    private fun prepare() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        ShowController.init(ApplicationProvider.getApplicationContext())
        ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(enabled = true), fixtures = ro.geovila.lightstudio.core.defaultFixtures(), autoStart = false, guestMode = false, headsOffsetMs = 0) }
        ShowController.adminUnlocked.value = false; ShowController.demoAudio.value = true; ShowController.welcome.value = false
        ShowController.setState { it.copy(mode = Mode.PARTY, duo = "", blackout = false, noMusic = false, sync2 = Sync2Settings()) }
        ShowController.onUiVisible(true)
    }
    @After fun quiet() { ShowController.stopLive(); ShowController.demoAudio.value = false; ShowController.setState { it.copy(mode = Mode.CHALET, duo = "") } }

    private fun shot(name: String, seconds: Long = 1) {
        Thread.sleep(seconds * 1000); rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png"); assertTrue(java.io.File("build/screens/$name.png").length() > 10_000)
    }
    private fun page(tab: Int) { ShowController.superSync2(); rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { SyncScreen(tab) {} } } } }

    /** Super Sync 2.0 is on already, and the lights are started with the ordinary button: it is asked all the same. */
    @Test fun everyStartAsks() {
        prepare(); ShowController.superSync2(); rule.setContent { GeoVilaTheme { AppRoot() } }; rule.waitForIdle(); assertTrue(!ShowController.state.value.syncMax)
        rule.onAllNodesWithText("▶  PORNEȘTE LUMINILE").onFirst().performClick(); rule.waitForIdle(); rule.onNodeWithText("Fără clipiri rapide").assertExists(); shot("76-sync-intreaba")
        rule.onNodeWithText("Da, la maxim").performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.syncMax); ShowController.syncMax(false)
    }

    @Test fun oneTapFromTheFirstPage() {
        prepare(); rule.setContent { GeoVilaTheme { AppRoot() } }; shot("70-sync-usa", 2)
        rule.onAllNodesWithText("SUPER SYNC 2.0").onFirst().performScrollTo(); rule.onAllNodesWithText("Pornește").onFirst().performClick(); rule.waitForIdle()
        rule.onNodeWithText("epilepsie", substring = true).assertExists(); assertTrue(!ShowController.state.value.syncMax); shot("70b-sync-intrebare"); rule.onNodeWithText("Da, la maxim").performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.syncMax)
        assertEquals(Duos.SYNC2, ShowController.state.value.duo); assertEquals(Mode.DJ, ShowController.state.value.mode)
        rule.onNodeWithText("Super Sync 2.0").assertExists()
        Thread.sleep(1500); assertNotNull("the page has nothing to show", ShowController.frame.value.sync2)
    }

    @Test fun show() {
        prepare(); page(0); shot("71-sync-show", 14)
        // nothing to choose: it follows the music, and the fast flashes are asked about
        assertTrue(ShowController.state.value.sync2.auto); rule.onNodeWithText("Festival").assertDoesNotExist()
        rule.onNodeWithText("⚡ La maxim în părțile puternice: oprit").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("Fără clipiri rapide").performClick(); rule.waitForIdle(); assertTrue(!ShowController.state.value.syncMax)
        rule.onNodeWithText("⚡ La maxim în părțile puternice: oprit").performClick(); rule.waitForIdle(); rule.onNodeWithText("Da, la maxim").performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.syncMax)
        rule.onNodeWithText("⚡ La maxim în părțile puternice: pornit").performClick(); rule.waitForIdle(); assertTrue(!ShowController.state.value.syncMax)
        val was = ShowController.taste.value.votes
        rule.onNodeWithText(Feedback.LIKE.label).performScrollTo().performClick(); rule.waitForIdle(); assertEquals(was + 1, ShowController.taste.value.votes)
        rule.onNodeWithText("Avansat").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Festival").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals("FESTIVAL", ShowController.state.value.sync2.preset); assertTrue(ShowController.state.value.sync2.movement > 80); assertTrue(!ShowController.state.value.sync2.auto)
        rule.onNodeWithText("Ce muzică pui?".uppercase()).performScrollTo(); shot("72-sync-reglaje")
        rule.onNodeWithText("Lounge").performScrollTo().performClick(); assertEquals("LOUNGE", ShowController.state.value.sync2.genre)
        rule.onNodeWithText("Înapoi la automat").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.sync2.auto)
        ShowController.forgetTaste(); assertEquals(0, ShowController.taste.value.votes)
    }

    /** Two things only the people in the room know: is it day, and does this song want more or less. */
    @Test fun dayAndPace() {
        prepare(); assertTrue("it begins with the night", !ShowController.state.value.day); ShowController.goLive(); page(0); shot("71b-sync-piesa", 6)
        assertTrue("how strongly it beats, or how far a crescendo has got", listOf("Ritmul muzicii", "Crescendo").any { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() })
        rule.onNodeWithText("☀️  Zi: lumini mai tari").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.day); shot("71c-sync-zi", 2)
        rule.onNodeWithText("🌙  Noapte").performClick(); rule.waitForIdle(); assertTrue(!ShowController.state.value.day)
        fun wish(w: Int) { var n = 0; while (ShowController.frame.value.sync2?.wish != w && n++ < 100) Thread.sleep(30); assertEquals(w, ShowController.frame.value.sync2?.wish); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }
        rule.onNodeWithText("🐢 Mai lin").assertDoesNotExist(); rule.onNodeWithText("Avansat").performClick(); rule.waitForIdle()
        rule.onNodeWithText("🐢 Mai lin").performScrollTo().performClick(); wish(-1); rule.onNodeWithText("Mișcare lentă la piesa asta.", substring = true).assertExists()
        rule.onNodeWithText("🔥 Mai alert").performClick(); wish(1); rule.onNodeWithText("Ritm de club la piesa asta.", substring = true).assertExists(); shot("71d-sync-alert")
        rule.onAllNodesWithText("Automat").onFirst().performClick(); wish(0)
        ShowController.setState { it.copy(day = true) }; ShowController.stopLive(); assertTrue("and the next evening, too", !ShowController.state.value.day)
    }

    @Test fun why() {
        prepare(); page(1); shot("73-sync-dece", 14)
        rule.onNodeWithText("Ce aude".uppercase()).performScrollTo(); shot("74-sync-aude"); rule.onNodeWithText("Comenzi capete").performScrollTo(); shot("75-sync-viteza")
    }

    @Test fun tests() { prepare(); page(2); shot("76-sync-probe", 4); rule.onNodeWithText("🎵  Alege piesa").performScrollTo(); shot("77-sync-piesa") }

    /** The songs of the party, chosen beforehand: where to begin, how far it has got, and what came of it. */
    @Test fun partyList() {
        prepare(); page(0); rule.onNodeWithText("🎵  Alege piesele").performScrollTo(); shot("77b-petrecere")
        ShowController.partyList.value = ro.geovila.lightstudio.core.PartyList(4, true, "Bad Romance", 40, listOf(ro.geovila.lightstudio.core.PartySong("Sandstorm", 226f, 136f, true), ro.geovila.lightstudio.core.PartySong("Un fișier stricat", 0f, 0f, false))); rule.waitForIdle()
        rule.onNodeWithText("Oprește").performScrollTo().assertExists(); shot("77c-petrecere-mers"); assertEquals(60, ShowController.partyList.value!!.total); ShowController.partyList.value = null
    }

    /** What it remembers by itself: how much, and that it can be forgotten; and on the first page whether it knows the song. */
    @Test fun memory() {
        prepare(); val dir = ShowController.scoreDir()          // its own folder: other tests of this process may have started the app before
        for (i in 1..3) java.io.File(dir, "$i.score").writeBytes(SongScore(i.toLong(), IntArray(2100), ByteArray(2100), ByteArray(2100), IntArray(400) { 500 * it }, ShortArray(400) { BlowKind.pack(3f, 2f, 1f, 1f).toShort() }, IntArray(0), IntArray(0), 120f, 0L, 1, i.toLong()).bytes())
        java.io.File(dir, "9.score").writeBytes(ByteArray(12)); ShowController.loadScores()
        var n = 0; while (ShowController.songMind.value.count != 3 && n++ < 300) Thread.sleep(50); assertEquals("a damaged one is left out", 3, ShowController.songMind.value.count)
        page(3); rule.waitForIdle(); rule.onNodeWithText("Uită toate piesele").performScrollTo(); shot("78a-sync-memorie"); assertTrue(ShowController.config.value.syncMemory)
        rule.onAllNodes(androidx.compose.ui.test.isToggleable()).onLast().performClick(); rule.waitForIdle(); assertTrue(!ShowController.config.value.syncMemory); rule.onAllNodes(androidx.compose.ui.test.isToggleable()).onLast().performClick(); rule.waitForIdle(); assertTrue(ShowController.config.value.syncMemory)
        rule.onNodeWithText("Uită toate piesele").performClick(); rule.waitForIdle(); shot("78b-sync-uita"); rule.onNodeWithText("Renunță").performClick(); rule.waitForIdle(); assertEquals(3, ShowController.songMind.value.count)
        rule.onNodeWithText("Uită toate piesele").performClick(); rule.waitForIdle(); rule.onNodeWithText("Uită").performClick(); rule.waitForIdle(); assertEquals(0, ShowController.songMind.value.count)
        n = 0; while (dir.listFiles().orEmpty().any { it.name in listOf("1.score", "2.score", "3.score") } && n++ < 60) Thread.sleep(50); assertTrue(dir.listFiles().orEmpty().none { it.name in listOf("1.score", "2.score", "3.score") })
    }

    @Test fun more() {
        prepare(); page(3); shot("78-sync-avansat", 4)
        rule.onNodeWithText("🎼 Treci la Super Sync 3").performScrollTo(); shot("79-sync-avansat2"); rule.onNodeWithText("🎼 Treci la Super Sync 3").performClick(); rule.waitForIdle()
        assertEquals("the way back to the old one", Duos.SYNC, ShowController.state.value.duo)
    }
}
