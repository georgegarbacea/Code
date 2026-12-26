package ro.geovila.lightstudio

import androidx.compose.ui.test.onFirst
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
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
import ro.geovila.lightstudio.core.FireLink
import ro.geovila.lightstudio.core.FireState
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.spot
import ro.geovila.lightstudio.ui.C
import ro.geovila.lightstudio.ui.AppRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import ro.geovila.lightstudio.ui.CalibrationScreen
import ro.geovila.lightstudio.ui.ConsoleScreen
import ro.geovila.lightstudio.ui.FireplaceScreen
import ro.geovila.lightstudio.ui.SpeakerScreen
import ro.geovila.lightstudio.ui.GeoVilaTheme
import ro.geovila.lightstudio.ui.SetupScreen

/** Renders the real screens (same code as on the phone) to PNG files under build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w384dp-h750dp-450dpi")      // Galaxy S25 Ultra at its default FHD+ setting, without the system bars
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private fun prepare(mode: Mode, admin: Boolean, dmx: Boolean = true, demo: Boolean = true, scene: String = "auto", welcome: Boolean = false) {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)          // the owner's phone uses a large system font
        ShowController.init(ApplicationProvider.getApplicationContext())
        ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(enabled = dmx, ip = "192.168.68.120"), fixtures = ro.geovila.lightstudio.core.defaultFixtures(), autoStart = false, guestMode = false, musicMemory = false, userShows = emptyList(), userScenes = emptyList()) }
        ShowController.adminUnlocked.value = admin
        ShowController.demoAudio.value = demo
        ShowController.setState { it.copy(mode = mode, blackout = false, noMusic = false, choreo = "auto", partyPalette = "auto", loungeScene = scene, partyStyle = "auto", manualSel = -1) }
        ShowController.welcome.value = welcome          // the guests' first-launch steps: only on the first screen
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
        rule.setContent { GeoVilaTheme { AppRoot() } }
        shot("1-turist-party", 9)
    }

    @Test fun guestFirstLaunch() {                // a guest opens the freshly downloaded app
        prepare(Mode.CHALET, admin = false, demo = false, welcome = true)
        rule.setContent { GeoVilaTheme { AppRoot() } }
        shot("0-bun-venit", 2)
    }

    @Test fun guestCard() {
        prepare(Mode.PARTY, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) {
            androidx.compose.foundation.layout.Column(Modifier.padding(14.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) { ro.geovila.lightstudio.ui.GuestTab() } } } }
        shot("11-card-turisti", 2)
        // the printable card itself, as it is shared
        val bmp = ro.geovila.lightstudio.ui.GuestCard.card(ro.geovila.lightstudio.ui.DOWNLOAD_URL, "GeoVila Chalet", "exemplu123")
        java.io.File("build/screens/card-turisti.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(java.io.File("build/screens/card-turisti.png").length() > 10_000)
    }

    @Test fun adminDj() {
        prepare(Mode.DJ, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen({}) } } }
        shot("2-admin-dj")
    }

    @Test fun adminDjLedOnly() {              // the installation as it is today: LED wall only, no DMX node yet
        prepare(Mode.DJ, admin = true, dmx = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen({}) } } }
        shot("9-dj-efecte", 4)
    }

    @Test fun chalet() {
        prepare(Mode.CHALET, admin = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen({}) } } }
        shot("3-chalet", 3)
    }

    @Test fun loungeScenes() {
        prepare(Mode.LOUNGE, admin = false, dmx = false, demo = false, scene = "aurora")
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen({}) } } }
        shot("6-lounge-scene", 5)
    }

    @Test fun partyPreviewWithoutMusic() {
        prepare(Mode.PARTY, admin = false, dmx = false, demo = false)
        ShowController.setState { it.copy(noMusic = true, partyStyle = "retro") }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ConsoleScreen({}) } } }
        shot("7-party-fara-muzica", 6)
    }

    @Test fun fireplace() {
        prepare(Mode.LOUNGE, admin = false, dmx = false, demo = false, scene = "fireplace")
        org.robolectric.Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>())
            .grantPermissions(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { FireplaceScreen(onBack = {}) } } }
        Thread.sleep(1500)                    // no Bluetooth in the test: show the screen as it looks when connected
        Fireplace.state.value = FireState(link = FireLink.READY, on = true, level = 4, volume = 2)
        shot("8-semineu", 3)
        Fireplace.state.value = FireState()
    }

    @Test fun speaker() {
        prepare(Mode.PARTY, admin = false, dmx = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { SpeakerScreen {} } } }
        shot("10-boxa", 2)
    }

    @Test fun setup() {
        prepare(Mode.LOUNGE, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { SetupScreen({}, {}) } } }
        shot("4-setari", 3)
    }

    @Test fun messageOnTheWall() {              // a guest writes a name: the page, and the wall above it
        prepare(Mode.PARTY, admin = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.FunScreen {} } } }
        rule.waitForIdle(); ShowController.playOnWall(ro.geovila.lightstudio.core.WallPlay.Message("Ana ♥ Mihai", times = 0))
        shot("24-mesaj", 5); assertTrue(ShowController.frame.value.play != null); ShowController.stopPlay()
    }

    @Test fun gamesPage() {                     // the three games, then the roulette while it runs and its result
        prepare(Mode.PARTY, admin = false)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.FunScreen("games") {} } } }
        shot("25-jocuri", 2)
        rule.onNodeWithText("Învârte").performScrollTo().performClick(); shot("26-ruleta", 12)
        assertTrue(rule.onAllNodesWithText("Oprește").fetchSemanticsNodes().isNotEmpty()); ShowController.stopPlay()
    }

    @Test fun gamesFromTheFirstPage() {         // guests and owner find it, and the way back
        prepare(Mode.CHALET, admin = false); ShowController.editConfig { it.copy(guestMode = true) }
        rule.setContent { GeoVilaTheme { AppRoot() } }; rule.waitForIdle()
        rule.onNodeWithText("Jocuri și mesaje pe perete").performScrollTo().performClick(); rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText("Arată pe perete").fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithText("←").performClick(); rule.waitForIdle(); assertTrue(rule.onAllNodesWithText("Lângă foc").fetchSemanticsNodes().isNotEmpty())
        ShowController.editConfig { it.copy(guestMode = false) }
    }

    @Test fun coverPanel() {                    // the smoked cover: a white wall and two sliders
        prepare(Mode.PARTY, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { androidx.compose.foundation.layout.Column { ro.geovila.lightstudio.ui.CoverPanel() } } } }
        rule.waitForIdle(); shot("23-panou", 2)
    }

    @Test fun testRecording() {                  // rhythm and lights as a file to send: recorded from the running engine
        prepare(Mode.PARTY, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { androidx.compose.foundation.layout.Column { ro.geovila.lightstudio.ui.RecordingPanel(); ro.geovila.lightstudio.ui.AtmosphereControls() } } } }
        rule.waitForIdle()
        ShowController.startRecording(); shot("22-inregistrare", 6)
        assertTrue(ShowController.recordLeft.value in 100..118)
        ShowController.stopRecording(); val text = ShowController.recording.value!!
        assertTrue(text.lines().count { it.startsWith("B ") } >= 5 && text.lines().any { it.startsWith("E ") } && text.lines().count { it.startsWith("A ") } > 10)
        assertTrue(!text.contains("192.168"))
        shot("22b-inregistrare-gata", 1)
    }

    @Test fun swipeToTheSpeaker() {             // the bar at the bottom follows a swipe across the pages
        prepare(Mode.PARTY, admin = false, dmx = false)
        rule.setContent { GeoVilaTheme { AppRoot() } }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeLeft(startX = right * 0.9f, endX = left + right * 0.1f, durationMillis = 300) }   // → Party Studio
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeLeft(startX = right * 0.9f, endX = left + right * 0.1f, durationMillis = 300) }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeLeft(startX = right * 0.9f, endX = left + right * 0.1f, durationMillis = 300) }   // Heads → Șemineu
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeLeft(startX = right * 0.9f, endX = left + right * 0.1f, durationMillis = 300) }   // Șemineu → Boxă
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("Alege boxa", substring = true).assertExists()
        shot("12-taburi-boxa", 1)
    }

    /** The two heads as they are tried without equipment: the made-up simulation profile. */
    private fun simHeads() = ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { it.copy(profileId = ro.geovila.lightstudio.core.SIM_HEAD_ID) }) }

    @Test fun partyStudioPage() {                  // as installed: the two SOLORAY with the printed table
        prepare(Mode.PARTY, admin = false)
        rule.setContent { GeoVilaTheme { AppRoot() } }
        rule.onNodeWithText("Studio").performClick()
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("DISCO").assertExists()
        rule.onNodeWithText("Start").assertExists()
        rule.onNodeWithText("GeoVila AI Director").assertExists()
        shot("14-party-studio", 6)
    }

    @Test fun headsPage() {
        prepare(Mode.PARTY, admin = false)
        ShowController.editConfig { ro.geovila.lightstudio.core.reachHeads(it, ro.geovila.lightstudio.core.HeadReach.WALLS) }
        rule.setContent { GeoVilaTheme { AppRoot() } }
        rule.onNodeWithText("Heads").performClick()
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("🎨  Învață culorile").assertExists()
        shot("14a-heads-sus", 6)
        rule.onNodeWithText("⭕ Cercuri").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(500)
        org.junit.Assert.assertEquals("circle", ShowController.state.value.headFx)
        shot("14b-heads", 6)
    }

    @Test fun partyStudioDisco() {
        prepare(Mode.PARTY, admin = false); simHeads()
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.PartyStudioScreen() } } }
        rule.onNodeWithText("DISCO").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.partyStyle == "disco")
        shot("15-party-studio-disco", 8)
    }

    @Test fun partyStudioManual() {
        prepare(Mode.PARTY, admin = false); simHeads()
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.PartyStudioScreen() } } }
        rule.onNodeWithText("MANUAL").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.mode == Mode.DJ)
        ShowController.setState { it.copy(djProgram = ro.geovila.lightstudio.core.MhProgram.MANUAL) }
        ShowController.editManual { it.copy(x = -0.5f, y = 0.4f, color = 0x30E0FF, gobo = 3) }
        rule.onNodeWithText("OFF").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.blackout)
        rule.onNodeWithText("MANUAL").performScrollTo().performClick()
        shot("16-party-studio-manual", 4)
        rule.onNodeWithText("Poziție de bază").performScrollTo()
        shot("16b-party-studio-manual-miscare", 1)
        rule.onNodeWithText("SCENE SALVATE").performScrollTo()
        shot("16c-party-studio-manual-lumina", 1)
    }

    @Test @Config(sdk = [35], qualifiers = "w800dp-h1220dp-240dpi")
    fun partyStudioTablet() {
        prepare(Mode.PARTY, admin = false); simHeads()
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.PartyStudioScreen() } } }
        rule.onNodeWithText("LOUNGE").performScrollTo().performClick()
        shot("17-party-studio-tableta", 6)
    }

    private fun studio() = rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.PartyStudioScreen() } } }

    @Test fun studioDirector() {                   // a mode in one tap, a quick effect on top, the atmosphere controls
        prepare(Mode.PARTY, admin = false); simHeads(); studio()
        rule.onNodeWithText("GeoVila AI Director").performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.partyStyle == "ai")
        shot("19-studio-director", 9)
        rule.onNodeWithText("Confetti").performClick()
        shot("19b-studio-quick", 1)
        assertTrue(ShowController.frame.value.quick == ro.geovila.lightstudio.core.QuickFx.CONFETTI)
        rule.onNodeWithText("Private Club").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.partyStyle == "private_club")
        rule.onNodeWithText("Reglajele atmosferei").performScrollTo().performClick()
        rule.onNodeWithText("Smart Palette").performScrollTo()
        shot("19c-studio-atmosfera", 1)
        rule.onNodeWithText("Reglajele atmosferei").performScrollTo().performClick()
        rule.onNodeWithText("Coregrafie").performScrollTo().performClick()
        rule.onNodeWithText("Infinity Loop").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.choreo == "INFINITY")
        shot("19d-studio-coregrafie", 3)
    }

    @Test fun studioFavouriteAndShow() {           // keep what plays, then put a show together and play it
        prepare(Mode.PARTY, admin = false); simHeads(); studio()
        ShowController.setState { it.copy(partyStyle = "cocktail") }
        Thread.sleep(2000)
        rule.onNodeWithText("♥").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Imaginea de acum").performClick()
        rule.waitForIdle()
        assertTrue(ShowController.config.value.userScenes.size == 1)
        rule.onNodeWithText("Show Builder").performScrollTo().performClick()
        rule.onNodeWithText("+ Show nou").performScrollTo().performClick()
        rule.onNodeWithText("+ Pas nou").performScrollTo().performClick()
        rule.waitForIdle()
        shot("20-show-builder", 1)
        rule.onNodeWithText("Salvează și redă").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(ShowController.config.value.userShows.single().steps.size == 2)
        assertTrue(ShowController.state.value.partyStyle == "show:Show 1")
        shot("20b-show-redat", 2)
    }

    @Test fun guestMode() {                        // the simplified app: no Studio, no technical words, the PIN still there
        prepare(Mode.PARTY, admin = false)
        ShowController.editConfig { it.copy(guestMode = true) }
        rule.setContent { GeoVilaTheme { AppRoot() } }
        rule.onNodeWithText("Studio").assertDoesNotExist()
        rule.onNodeWithText("Lângă foc").performClick()
        rule.waitForIdle()
        assertTrue(ShowController.state.value.let { it.mode == Mode.LOUNGE && it.loungeScene == "carp_embers" })
        shot("21-guest-mode", 5)
        rule.onNodeWithText("Setări").performClick()
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("Deschide setările").assertExists()
        ShowController.editConfig { it.copy(guestMode = false) }
    }

    @Test fun setupFixtures() {
        prepare(Mode.LOUNGE, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { SetupScreen({}, {}) } } }
        rule.onNodeWithText("Proiectoare").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("fără să spună care e care", substring = true).assertExists()
        shot("18-setari-proiectoare", 2)
        rule.onAllNodesWithText("Culoarea 5")[0].performScrollTo()
        shot("18b-culorile-rotii", 1)
    }

    @Test fun settingsAskForThePin() {
        prepare(Mode.PARTY, admin = false, dmx = false)
        rule.setContent { GeoVilaTheme { AppRoot() } }
        rule.onNodeWithText("Setări").performClick()
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("Deschide setările").assertExists()
        shot("13-setari-pin", 1)
    }

    /** "Ține-mă minte": the PIN once, then never again on this phone – unless it is locked by hand, the PIN changes or the guests have it. */
    @Test fun thePhoneRemembersTheOwner() {
        prepare(Mode.PARTY, admin = false, dmx = false); val old = ShowController.config.value
        try {
            ShowController.setPin("2468")
            rule.setContent { GeoVilaTheme { AppRoot() } }
            fun goTo(tab: String) { rule.onAllNodesWithText(tab).onFirst().performClick(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
            fun asked() = rule.onAllNodesWithText("Deschide setările").fetchSemanticsNodes().isNotEmpty()
            goTo("Setări"); assertTrue(asked())
            // without it, as before: closed again as soon as the page is left
            assertTrue(!ShowController.checkPin("1111", remember = true) && !ShowController.adminRemembered.value); assertTrue(ShowController.checkPin("2468")); rule.waitForIdle(); assertTrue(!asked()); goTo("Lumini"); goTo("Setări"); assertTrue("asks again", asked())
            assertTrue(ShowController.checkPin("2468", remember = true)); goTo("Lumini"); goTo("Setări"); assertTrue("remembered", !asked())
            // the app was started again
            ShowController.adminUnlocked.value = false; ShowController.adminRemembered.value = false; ShowController.recallAdmin(); assertTrue("after a restart", ShowController.adminUnlocked.value)
            ShowController.setPin("1357"); assertTrue("the owner changed the PIN on this phone", ShowController.isRemembered())
            ShowController.editConfig { it.copy(adminPinHash = old.adminPinHash + "x") }; assertTrue("another PIN from elsewhere", !ShowController.isRemembered()); ShowController.setPin("1357")
            // in the hands of the guests it asks every time
            ShowController.editConfig { it.copy(guestMode = true) }; goTo("Lumini"); goTo("Setări"); assertTrue("guests", asked()); ShowController.recallAdmin(); assertTrue(!ShowController.adminUnlocked.value); ShowController.editConfig { it.copy(guestMode = false) }
            assertTrue(ShowController.checkPin("1357")); ShowController.lockAdmin(); goTo("Lumini"); goTo("Setări"); assertTrue("locked by hand", asked()); assertTrue(!ShowController.isRemembered())
        } finally { ShowController.rememberAdmin(false); ShowController.adminUnlocked.value = false; ShowController.updateConfig(old) }
    }

    @Test fun calibration() {
        prepare(Mode.CHALET, admin = true)
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { CalibrationScreen {} } } }
        shot("5-calibrare", 2)
        ShowController.setTest(null)
    }

    /** The map of the room, tapped through for both heads as the owner would do it. */
    @Test fun roomMap() {
        prepare(Mode.PARTY, admin = true)
        ShowController.editConfig { ro.geovila.lightstudio.core.measureTilt(ro.geovila.lightstudio.core.placeHeads(it, true), ro.geovila.lightstudio.core.SOLORAY_ID, 270f) }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) {
            androidx.compose.foundation.layout.Column(Modifier.padding(14.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) { ro.geovila.lightstudio.ui.RoomWizard(preview = true) } } } }
        shot("30-harta-start", 1)
        rule.onNodeWithText("Fă harta camerei").performClick(); rule.waitForIdle()
        shot("31-harta-spate", 1)
        val was = ShowController.state.value.manual[0].x
        rule.onNodeWithText("▶").performClick(); rule.waitForIdle()
        assertTrue("moved", ShowController.state.value.manual[0].x > was); assertTrue("only one is lit", ShowController.state.value.manual[1].dimmer == 0f)
        repeat(4) { rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle() }
        shot("32-harta-semineu", 1)
        rule.onNodeWithText("Dreapta · 0/7").performScrollTo().performClick(); rule.waitForIdle()          // the other head whenever one likes
        val twin = ShowController.config.value.fixtures[0].room.size
        assertTrue("$twin", twin == 4); assertTrue(!ro.geovila.lightstudio.core.roomReady(ShowController.config.value))
        repeat(4) { rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle() }
        rule.onNodeWithText("Gata").performScrollTo().performClick(); rule.waitForIdle()
        assertTrue(ro.geovila.lightstudio.core.roomReady(ShowController.config.value)); assertTrue(ShowController.state.value.mode == Mode.PARTY)
        shot("33-harta-gata", 1)
    }

    /** The tilt measured on a head that lies flat only at the end of its way: no floor, and the map asks for the wall instead. */
    @Test fun tiltMeasure() {
        prepare(Mode.PARTY, admin = true)
        ShowController.editConfig { ro.geovila.lightstudio.core.sanitize(ro.geovila.lightstudio.core.installedConfig().copy(dmxNode = it.dmxNode, autoStart = false)) }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) {
            androidx.compose.foundation.layout.Column(Modifier.padding(14.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) { ro.geovila.lightstudio.ui.TiltWizard(preview = true); ro.geovila.lightstudio.ui.RoomWizard(preview = true) } } } }
        shot("34-inclinare-start", 1); rule.onNodeWithText("Fă harta camerei").assertDoesNotExist()
        rule.onNodeWithText("Măsoară înclinarea").performClick(); rule.waitForIdle()
        assertTrue("dark", ShowController.dmxOverride!![6] == 0 && ShowController.dmxOverride!![19] == 0)
        // too early is found out: a little lower is not below the horizon yet
        rule.onNodeWithText("✓  E culcat acum").performClick(); rule.waitForIdle(); shot("36-inclinare-verificare", 1)
        rule.onNodeWithText("Nu, mai măsor o dată").performClick(); rule.waitForIdle()
        repeat(17) { rule.onNodeWithText("▼ Mai jos").performClick(); rule.waitForIdle() }
        assertTrue("${ShowController.dmxOverride}", ShowController.dmxOverride!![3] == 255)
        shot("35-inclinare", 1)
        rule.onNodeWithText("✓  E culcat acum").performClick(); rule.waitForIdle()
        val c = ShowController.config.value
        assertTrue(ShowController.dmxOverride == null); assertTrue("${c.fixtures}", c.fixtures.all { it.tiltMeasured && it.tiltSpanDeg == 60f && it.tiltCenterDeg == 90f })
        rule.onNodeWithText("Fă harta camerei").assertExists(); shot("37-inclinare-gata", 1)
    }

    /** As at GeoVila, 96 degrees to each side: every place can be confirmed wherever the finger goes, and none of them shines at the dancers. */
    @Test fun roomMapWithTheDancersSpared() {
        prepare(Mode.PARTY, admin = true)
        ShowController.editConfig { ro.geovila.lightstudio.core.measureTilt(ro.geovila.lightstudio.core.placeHeads(it, true), ro.geovila.lightstudio.core.SOLORAY_ID, 192f).copy(guardDance = true) }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) {
            androidx.compose.foundation.layout.Column(Modifier.padding(14.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) { ro.geovila.lightstudio.ui.RoomWizard(preview = true) } } } }
        rule.onNodeWithText("Fă harta camerei").performClick(); rule.waitForIdle()
        val x0 = ShowController.state.value.manual[0].x; rule.onNodeWithText("◀").performScrollTo().performClick(); rule.waitForIdle(); val wallLeft = ShowController.state.value.manual[0].x - x0
        rule.onNodeWithText("▶").performClick(); rule.waitForIdle()
        rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle()
        val left = ShowController.state.value.manual[0].x; rule.onNodeWithText("◀").performClick(); rule.waitForIdle()
        assertTrue("left", ShowController.state.value.manual[0].x != left); val seen = arrayListOf(left, ShowController.state.value.manual[0].x)
        repeat(3) { rule.onNodeWithText("▶").performClick(); rule.waitForIdle(); seen += ShowController.state.value.manual[0].x }; assertTrue("$seen", kotlin.math.abs(left) < 0.01f && (seen[1] - left) * (seen[4] - left) < 0f)
        repeat(100) { rule.onNodeWithText("▶").performClick() }; rule.waitForIdle()          // round the edge, no dead end
        assertTrue("edge", ShowController.state.value.manual[0].x * (seen[4] - left) < 0f); repeat(100) { rule.onNodeWithText("◀").performClick() }; rule.waitForIdle()
        // nothing stops it: down to the end of its motors, there with a weak light, and the place can be saved
        val at = ShowController.config.value.fixtures[0].address
        assertTrue("bright", ShowController.dmxOverride!![at + 5]!! > 60)
        repeat(60) { rule.onNodeWithText("▼").performClick() }; rule.waitForIdle()
        val o = ShowController.dmxOverride!!; assertTrue("tilt ${o[at + 2]}", o[at + 2]!! <= 1 || o[at + 2]!! >= 254); assertTrue("weak ${o[at + 5]}", o[at + 5]!! in 60..130); assertTrue("other dark", o[ShowController.config.value.fixtures[1].address + 5] == 0)
        rule.onNodeWithText("Poți salva locul", substring = true).assertExists(); shot("38-harta-tavan", 1)
        repeat(4) { rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle() }
        repeat(60) { rule.onNodeWithText("▼").performClick() }; rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle()          // the door, just as low
        rule.onNodeWithText("Dreapta · 0/6").assertExists(); shot("39-harta-dreapta", 1)
        // the arrow left turns the mirrored head the other way: left in the room is left for both
        val r = ShowController.state.value.manual[1].x; rule.onNodeWithText("◀").performScrollTo().performClick(); rule.waitForIdle(); val r2 = ShowController.state.value.manual[1].x
        assertTrue("mirrored $r $r2", r2 > r && wallLeft < 0f); assertTrue("white", ShowController.dmxOverride!![at + 13 + 7] == 6 && ShowController.dmxOverride!![at + 13 + 5]!! > 60)
        rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle()
        // one single place, chosen with a tap
        rule.onNodeWithText("Spre ușă").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle()
        assertTrue("two", ShowController.config.value.fixtures[1].room.map { it.place }.toSet() == setOf("BACK", "DOOR"))
        rule.onNodeWithText("Mijloc tavan").performScrollTo().performClick(); rule.waitForIdle()
        repeat(5) { rule.onNodeWithText("✓  E bine aici").performScrollTo().performClick(); rule.waitForIdle() }
        assertTrue("released", ShowController.dmxOverride == null)
        val c = ShowController.config.value; assertTrue(ro.geovila.lightstudio.core.roomReady(c))
        for (f in c.fixtures) assertTrue("${f.room}", f.room.size == 6)
        val door = c.fixtures[0].room.first { it.place == "DOOR" }; assertTrue("$door", kotlin.math.abs(door.tilt - 96f) > 95f)
        // the shows go in that direction, but stay above the eyes
        for (f in c.fixtures) for (pl in ro.geovila.lightstudio.core.RoomPlace.entries) f.spot(pl)?.let { s -> assertTrue("$pl $s", kotlin.math.abs(s.y) * f.tiltSpanDeg <= 62f) }
    }
}
