package ro.geovila.lightstudio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.Feedback
import ro.geovila.lightstudio.core.Mode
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
    @After fun quiet() { ShowController.demoAudio.value = false; ShowController.setState { it.copy(mode = Mode.CHALET, duo = "") } }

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
        rule.onNodeWithText("Vreau eu alt stil sau alte reglaje").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Festival").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals("FESTIVAL", ShowController.state.value.sync2.preset); assertTrue(ShowController.state.value.sync2.movement > 80); assertTrue(!ShowController.state.value.sync2.auto)
        val was = ShowController.taste.value.votes
        rule.onNodeWithText(Feedback.LIKE.label).performScrollTo().performClick(); rule.waitForIdle(); assertEquals(was + 1, ShowController.taste.value.votes)
        rule.onNodeWithText("Ce muzică pui?".uppercase()).performScrollTo(); shot("72-sync-reglaje")
        rule.onNodeWithText("Lounge").performScrollTo().performClick(); assertEquals("LOUNGE", ShowController.state.value.sync2.genre)
        rule.onNodeWithText("Înapoi la automat").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.sync2.auto)
        ShowController.forgetTaste(); assertEquals(0, ShowController.taste.value.votes)
    }

    @Test fun why() {
        prepare(); page(1); shot("73-sync-dece", 14)
        rule.onNodeWithText("Ce aude".uppercase()).performScrollTo(); shot("74-sync-aude"); rule.onNodeWithText("Comenzi capete").performScrollTo(); shot("75-sync-viteza")
    }

    @Test fun tests() { prepare(); page(2); shot("76-sync-probe", 4); rule.onNodeWithText("🎵  Alege piesa").performScrollTo(); shot("77-sync-piesa") }

    @Test fun more() {
        prepare(); page(3); shot("78-sync-avansat", 4)
        rule.onNodeWithText("🎼 Treci la Super Sync 3").performScrollTo(); shot("79-sync-avansat2"); rule.onNodeWithText("🎼 Treci la Super Sync 3").performClick(); rule.waitForIdle()
        assertEquals("the way back to the old one", Duos.SYNC, ShowController.state.value.duo)
    }
}
