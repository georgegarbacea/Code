package ro.geovila.lightstudio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.ui.C
import ro.geovila.lightstudio.ui.CalibrationScreen
import ro.geovila.lightstudio.ui.ConsoleScreen
import ro.geovila.lightstudio.ui.GeoVilaTheme
import ro.geovila.lightstudio.ui.SetupScreen

/** Renders the real screens (same code as on the phone) to PNG files under build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private fun prepare(mode: Mode, admin: Boolean) {
        ShowController.init(ApplicationProvider.getApplicationContext())
        ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(enabled = true, ip = "192.168.68.120")) }
        ShowController.adminUnlocked.value = admin
        ShowController.demoAudio.value = true
        ShowController.setState { it.copy(mode = mode, blackout = false) }
        ShowController.onUiVisible(true)
    }

    private fun shot(name: String, seconds: Long = 6) {
        Thread.sleep(seconds * 1000)          // let the engine play the demo track
        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
        assertTrue(java.io.File("build/screens/$name.png").length() > 10_000)
    }

    @Test fun touristParty() {
        prepare(Mode.PARTY, admin = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen {} } } }
        shot("1-turist-party", 9)
    }

    @Test fun adminDj() {
        prepare(Mode.DJ, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen {} } } }
        shot("2-admin-dj")
    }

    @Test fun chalet() {
        prepare(Mode.CHALET, admin = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen {} } } }
        shot("3-chalet", 3)
    }

    @Test fun setup() {
        prepare(Mode.LOUNGE, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { SetupScreen({}, {}) } } }
        shot("4-setari", 3)
    }

    @Test fun calibration() {
        prepare(Mode.CHALET, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { CalibrationScreen {} } } }
        shot("5-calibrare", 2)
        ShowController.setTest(null)
    }
}
