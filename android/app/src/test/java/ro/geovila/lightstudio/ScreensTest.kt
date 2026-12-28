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
import org.junit.Assert.assertEquals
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
import ro.geovila.lightstudio.core.sanitize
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
        shot("14a-heads-sus", 6)
        fun tab(t: String) { rule.onNodeWithText(t).performClick(); rule.mainClock.advanceTimeBy(300) }
        fun tap(t: String) { rule.onNodeWithText(t).performScrollTo().performClick(); rule.mainClock.advanceTimeBy(300) }
        tab("Mișcări"); tap("Cercuri")
        org.junit.Assert.assertEquals("circle", ShowController.state.value.headFx)
        shot("14b-heads", 1)
        // colours: while the filters have no names there is only white; afterwards each head can have its own
        tab("Culori"); rule.onNodeWithText("🎨  Învață culorile").assertExists(); shot("14g-culori", 1)
        ShowController.editConfig { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { p -> if (p.id != ro.geovila.lightstudio.core.SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> listOf("Alb" to 0xFFFFFF, "Roșu" to 0xFF2010, "Verde" to 0x20FF30, "Albastru" to 0x2040FF).getOrNull(i % 4)!!.let { (n, r) -> s.copy(name = n, rgb = r) } }) }) }
        rule.mainClock.advanceTimeBy(300); rule.onAllNodesWithText("Roșu")[0].performScrollTo().performClick(); rule.mainClock.advanceTimeBy(300)
        ShowController.state.value.let { assertTrue("$it", it.headColor == 0xFF2010 && it.headColorR == 0xFF2010) }
        tap("Dreapta"); rule.onAllNodesWithText("Albastru")[0].performScrollTo().performClick(); rule.mainClock.advanceTimeBy(300)
        ShowController.state.value.let { assertTrue("$it", it.headColor == 0xFF2010 && it.headColorR == 0x2040FF) }; shot("14h-culori", 1)
        tab("Modele"); tap("7"); tap("Prismă care se rotește")
        ShowController.state.value.let { assertTrue("$it", it.headGobo == 7 && it.headPrism == 2) }; shot("14i-modele", 1)
        rule.onNodeWithText("Mișcare: Cercuri · Culoare: Roșu / Albastru · Model: 7").assertExists(); tap("Totul automat")
        ShowController.state.value.let { assertTrue("$it", it.headFx == "auto" && it.headColor == -1 && it.headColorR == -1 && it.headGobo == -1 && it.headPrism == -1) }
        tab("Reglaje"); rule.onNodeWithText("CÂT DE DEPARTE SE MIȘCĂ").assertExists(); shot("14j-reglaje", 1)
    }

    /** Levels MAX warns first, every time; yes turns everything up, the next choice gives the light back. */
    @Test fun levelsMaxAsksFirst() {
        prepare(Mode.PARTY, admin = false); ShowController.setState { it.copy(brightness = 0.5f, headsLevel = 0.6f) }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp)) { ro.geovila.lightstudio.ui.DuoCards(grid = true) } } } }
        shot("14c-duo", 1); rule.onNodeWithText("🌩 Levels MAX").performClick(); rule.waitForIdle()
        assertTrue(ShowController.state.value.duo == ""); rule.onNodeWithText("de până la 18 ori pe secundă", substring = true).assertExists()
        rule.onNodeWithText("Pornesc").performClick(); rule.waitForIdle()
        ShowController.state.value.let { assertTrue("$it", it.duo == "levelsmax" && it.brightness == 1f && it.headsLevel == 1f) }
        // its sister in colour asks as well, keeps the full light and does not forget how it was before
        rule.onNodeWithText("🎨 Levels Color").performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.duo == "levelsmax"); rule.onNodeWithText("Pornesc").performClick(); rule.waitForIdle()
        ShowController.state.value.let { assertTrue("$it", it.duo == "levelscolor" && it.brightness == 1f && it.before?.brightness == 0.5f) }
        rule.onNodeWithText("🕺 Disco").performClick(); rule.waitForIdle()
        ShowController.state.value.let { assertTrue("$it", it.duo == "disco" && it.brightness == 0.5f && it.headsLevel == 0.6f) }
    }

    @Test fun aLearnedSongAsksBeforeItFlashes() {
        prepare(Mode.PARTY, admin = false)
        val song = ro.geovila.lightstudio.core.LearnedSong("Sandstorm", List(2000) { it }, 136f, beats = List(400) { it * 60f / 136f }).withDrop(60f).withDrop(130f)
        ShowController.learned.value = listOf(song); ShowController.learning.value = 73f
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp)) { ro.geovila.lightstudio.ui.LearnSongCard() } } } }
        rule.onNodeWithText("Aici e dropul").assertExists(); shot("14d-learn", 1)
        ShowController.learning.value = -1f; rule.mainClock.advanceTimeBy(200); rule.onNodeWithText("O piesă învățată").performClick(); rule.waitForIdle()
        rule.onNodeWithText("${ShowController.songClock(song.drops[0])} ✕").assertExists(); shot("14e-learned", 1)
        rule.onNodeWithText("Ocean și neon").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(ShowController.learned.value[0].colours == "ocean_neon")
        rule.onNodeWithText("Levels Color la drop").performClick(); rule.waitForIdle()
        if (rule.onAllNodesWithText("Permit").fetchSemanticsNodes().isEmpty()) { rule.onNode(androidx.compose.ui.test.isToggleable()).performClick(); rule.waitForIdle() }
        rule.onNodeWithText("epilepsie", substring = true).assertExists(); assertTrue(!ShowController.learned.value[0].storm)
        rule.onNodeWithText("Permit").performClick(); rule.waitForIdle(); assertTrue(ShowController.learned.value[0].storm)
        rule.onNodeWithText("${ShowController.songClock(song.drops[1])} ✕").performClick(); rule.waitForIdle(); assertTrue(ShowController.learned.value[0].drops.size == 1)
        rule.onNodeWithText("Uită piesa").performClick(); rule.waitForIdle(); rule.onNodeWithText("Uită").performClick(); rule.waitForIdle(); assertTrue(ShowController.learned.value.isEmpty())
    }

    @Test fun wallAndHeadsAreMatched() {
        prepare(Mode.PARTY, admin = false); ShowController.editConfig { it.copy(headsOffsetMs = 0) }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { androidx.compose.foundation.layout.Column(Modifier.padding(14.dp)) { ro.geovila.lightstudio.ui.TogetherPanel() } } } }
        rule.onNodeWithText("⏱  Pornește proba").assertExists()
        // without a running show the test is switched off once a second, maybe just before the finger comes down: then it is tried again
        fun on(what: () -> Unit) { var last: Throwable? = null; repeat(20) { ShowController.twin.value = true; rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); try { what(); rule.waitForIdle(); return } catch (e: AssertionError) { last = e } }; throw last!! }
        for (ms in listOf(20, 40)) { on { rule.onNodeWithText("Panourile").performClick() }; assertEquals(ms, ShowController.config.value.headsOffsetMs) }
        on { rule.onNodeWithText("Panourile așteaptă 40 ms", substring = true).assertExists() }; shot("14f-together", 0)
        for (ms in listOf(20, 0, -20)) { on { rule.onNodeWithText("Capetele").performClick() }; assertEquals(ms, ShowController.config.value.headsOffsetMs) }
        on { rule.onNodeWithText("Clipesc odată ✓").performClick() }; assertTrue(!ShowController.twin.value)
        ShowController.editConfig { it.copy(headsOffsetMs = 0) }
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
        // it begins with the night; a guest may say that it is day
        assertTrue(!ShowController.state.value.day)
        rule.onNodeWithText("☀️  Zi: lumini mai tari").performScrollTo().performClick(); rule.waitForIdle(); assertTrue(ShowController.state.value.day); shot("21b-guest-zi", 2)
        rule.onNodeWithText("🌙  Noapte").performClick(); rule.waitForIdle(); assertTrue(!ShowController.state.value.day)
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

    /** The set-up of the heads on a page of its own. */
    private fun headSetup(range: Float?) {
        prepare(Mode.PARTY, admin = true)
        ShowController.editConfig { c -> val on = sanitize(ro.geovila.lightstudio.core.installedConfig().copy(dmxNode = c.dmxNode, autoStart = false)); if (range == null) on else ro.geovila.lightstudio.core.measureTilt(on, ro.geovila.lightstudio.core.SOLORAY_ID, range) }
        rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) {
            androidx.compose.foundation.layout.Column(Modifier.padding(14.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) { ro.geovila.lightstudio.ui.HeadSetup(preview = true) } } } }
    }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }
    private fun out(ch: Int) = ShowController.dmxOverride!![ch]!!          // 1..13 the left head, 14..26 the right one
    private fun white(head: Int) = assertTrue("head $head ${ShowController.dmxOverride}", out(head * 13 + 6) > 100 && out(head * 13 + 7) == 0 && out(head * 13 + 8) == 6 && out(head * 13 + 9) == 5 && out((1 - head) * 13 + 6) == 0)

    /** Left and right are set up one by one, lit white all the way; whatever is wrong with the lamp is found by looking. */
    @Test fun headSetupLampAndTilt() {
        headSetup(null); shot("30-setare-start", 1)
        tap("Dreapta: lumină"); white(1); shot("31-setare-lumina", 1)
        tap("Stânga"); white(0); tap("Dreapta"); white(1)
        // another colour, no light: other values are tried until the owner sees white, and those are kept
        tap("E altă culoare"); assertTrue(out(21) == 0); tap("E altă culoare"); assertTrue(out(21) == 3); tap("Nu luminează"); rule.onNodeWithText("Repornește capul").assertExists(); assertTrue("no flashing", out(20) == 0); shot("32-setare-lumina-altfel", 1)
        tap("✓  Da, e alb")
        var c = ShowController.config.value; assertTrue(c.fixtures[1].lampOk && !c.fixtures[0].lampOk); val p = c.profile(c.fixtures[1].profileId)!!; assertTrue(p.colors[0].dmx == 3)
        ShowController.editConfig { k -> k.copy(fixtureProfiles = k.fixtureProfiles.map { if (it.id == p.id) it.copy(colors = it.colors.mapIndexed { i, s -> if (i == 0) s.copy(dmx = 6) else s }) else it }) }
        rule.waitForIdle(); tap("▲ Mai sus"); assertTrue("lit ${ShowController.dmxOverride}", out(19) > 100 && out(21) == 6 && out(6) == 0); shot("33-setare-inclinare", 1)
        // too early is found out: a little lower is not below the horizon yet
        tap("✓  E culcat acum"); shot("34-setare-verificare", 1); tap("Nu, mai măsor o dată")
        repeat(48) { rule.onNodeWithText("▼ Mai jos").performClick() }; rule.waitForIdle(); assertTrue("${ShowController.dmxOverride}", out(16) == 255)
        tap("✓  E culcat acum")
        c = ShowController.config.value; assertTrue("${c.fixtures}", c.fixtures[1].tiltMeasured && c.fixtures[1].tiltRangeDeg == 180f && !c.fixtures[0].tiltMeasured)
        // the other head has a value of its own
        tap("Stânga"); tap("✓  Da, e alb"); repeat(40) { rule.onNodeWithText("▼ Mai jos").performClick() }; rule.waitForIdle(); tap("✓  E culcat acum")
        c = ShowController.config.value; assertTrue("${c.fixtures}", c.fixtures[0].tiltMeasured && c.fixtures[0].tiltRangeDeg in 185f..200f && c.fixtures[1].tiltRangeDeg == 180f && c.fixtures.all { it.tiltSpanDeg == 60f })
        tap("Gata"); assertTrue(ShowController.dmxOverride == null && ShowController.state.value.mode == Mode.PARTY); shot("35-setare-gata", 1)
        // the wrong head lit up: they change sides, everything measured stays with the device
        tap("Stânga: locuri"); tap("1 Lumină ✓"); tap("S-a aprins celălalt"); c = ShowController.config.value
        assertTrue("${c.fixtures}", c.fixtures[0].side == 1 && c.fixtures[1].side == -1 && c.fixtures[1].tiltRangeDeg == 180f && c.fixtures[1].address == 14 && c.fixtures[1].name.contains("stânga"))
    }

    /** As at GeoVila, 96 degrees to each side: every place can be confirmed wherever the finger goes, for one head at a time and in any order. */
    @Test fun headSetupPlaces() {
        headSetup(192f); ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { it.copy(lampOk = true) }) }; rule.waitForIdle()
        tap("Stânga: locuri"); white(0); shot("36-setare-locuri", 1)
        fun x(i: Int) = ShowController.state.value.manual[i].x
        val x0 = x(0); tap("◀"); val wallLeft = x(0) - x0; tap("▶"); tap("✓  E bine aici")
        val mid = x(0); tap("◀"); val l = x(0); repeat(3) { tap("▶") }; val r = x(0); assertTrue("$mid $l $r", kotlin.math.abs(mid) < 0.01f && (l - mid) * (r - mid) < 0f)
        repeat(100) { rule.onNodeWithText("▶").performClick() }; rule.waitForIdle(); assertTrue("round the edge", x(0) * (r - mid) < 0f); repeat(100) { rule.onNodeWithText("◀").performClick() }; rule.waitForIdle()
        // nothing stops it: down to the end of its motors, there with half the light, and the place can be saved
        assertTrue("bright", out(6) == 255); repeat(60) { rule.onNodeWithText("▼").performClick() }; rule.waitForIdle()
        assertTrue("tilt ${out(3)}", out(3) <= 1 || out(3) >= 254); assertTrue("half ${out(6)}", out(6) in 110..135); rule.onNodeWithText("Poți salva locul", substring = true).assertExists(); shot("37-setare-tavan", 1)
        val was = x(0); tap("Lumină slabă"); assertTrue("weaker, not moved", out(6) in 25..40 && x(0) == was); tap("Tare")
        repeat(4) { tap("✓  E bine aici") }
        repeat(60) { rule.onNodeWithText("▼").performClick() }; tap("✓  E bine aici")          // the door, just as low; then the other head
        white(1); shot("38-setare-dreapta", 1)
        // the arrow left turns the mirrored head the other way: left in the room is left for both
        val r1 = x(1); tap("◀"); assertTrue("mirrored", x(1) > r1 && wallLeft < 0f); tap("✓  E bine aici")
        tap("Spre ușă"); tap("✓  E bine aici")          // one single place, chosen with a tap; then what is still missing
        assertTrue("two", ShowController.config.value.fixtures[1].room.map { it.place }.toSet() == setOf("BACK", "DOOR"))
        repeat(5) { tap("✓  E bine aici") }
        assertTrue("released", ShowController.dmxOverride == null); shot("39-setare-totul", 1)
        val c = ShowController.config.value; assertTrue(ro.geovila.lightstudio.core.roomReady(c)); for (f in c.fixtures) assertTrue("${f.room}", f.room.size == 6)
        val door = c.fixtures[0].room.first { it.place == "DOOR" }; assertTrue("$door", kotlin.math.abs(door.tilt - 96f) > 95f)
        // the shows go in that direction, but stay above the eyes
        for (f in c.fixtures) for (pl in ro.geovila.lightstudio.core.RoomPlace.entries) f.spot(pl)?.let { s -> assertTrue("$pl $s", kotlin.math.abs(s.y) * f.tiltSpanDeg <= 62f) }
    }

    /** On the real page the set-up takes the whole place, and gives it back. */
    @Test fun headSetupOnItsPage() {
        headsForSetup(); rule.setContent { GeoVilaTheme { Box(Modifier.fillMaxSize().background(C.bg)) { ro.geovila.lightstudio.ui.HeadsScreen() } } }
        rule.onNodeWithText("Reglaje").performClick(); rule.waitForIdle(); rule.onNodeWithText("🎛 SETAREA CAPETELOR").assertExists(); shot("40-heads-pagina", 1)
        // how far over the ceiling: a metre before the places that were shown, unless somebody wants it otherwise
        assertTrue(ShowController.config.value.guardDance); rule.onNodeWithText("Se opresc mai devreme pe tavan cu").assertExists(); rule.onNodeWithText("1,0 m").performScrollTo(); shot("41-heads-tavan", 1)
        ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { it.copy(ceilingShort = 0f) }) }; rule.waitForIdle(); rule.onNodeWithText("0 m").assertExists()
    }
    private fun headsForSetup() { prepare(Mode.PARTY, admin = true); ShowController.editConfig { c -> sanitize(ro.geovila.lightstudio.core.installedConfig().copy(dmxNode = c.dmxNode, autoStart = false)) } }
}
