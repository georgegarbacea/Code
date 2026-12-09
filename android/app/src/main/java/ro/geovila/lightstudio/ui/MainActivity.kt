package ro.geovila.lightstudio.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import ro.geovila.lightstudio.UiFrame
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import ro.geovila.lightstudio.Fireplace
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.Effects
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.Party
import ro.geovila.lightstudio.core.Scenes

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShowController.init(this)
        setContent { GeoVilaTheme { AppRoot() } }
    }

    override fun onStart() { super.onStart(); ShowController.onUiVisible(true) }
    override fun onStop() { ShowController.onUiVisible(false); super.onStop() }
}

const val STROBE_WARNING = "Luminile intermitente rapide pot declanșa crize la persoanele cu epilepsie fotosensibilă și pot deranja oaspeții sau animalele.\n\nFolosește stroboscopul doar dacă toți cei prezenți sunt de acord. Se dezactivează singur la repornirea aplicației."

@Composable
fun AppRoot() {
    val cfg by ShowController.config.collectAsState()
    val admin by ShowController.adminUnlocked.collectAsState()
    var calib by rememberSaveable { mutableStateOf(false) }
    // the pages in the bar (the fireplace only when it is set up for the guests)
    val tabs = remember(cfg.fireplace.enabled, cfg.fireplace.guests) {
        listOfNotNull(Tab.LIGHTS, if (cfg.fireplace.enabled && cfg.fireplace.guests) Tab.FIRE else null, Tab.SPEAKER, Tab.SETUP)
    }
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    fun lockSetup() { ShowController.setTest(null); ShowController.dmxOverride = null; ShowController.lockAdmin() }
    val onSetup = tabs.getOrNull(pager.settledPage) == Tab.SETUP
    // leaving Settings (by the bar or by swiping) closes them again: the next visit asks for the PIN
    LaunchedEffect(onSetup) { if (!onSetup && admin) lockSetup() }
    BackHandler(calib || pager.currentPage != 0) {
        if (calib) { ShowController.setTest(null); calib = false } else scope.launch { pager.animateScrollToPage(0) }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D0B1A), C.bg, C.bg))).systemBarsPadding()) {
        if (calib && admin) { CalibrationScreen(onDone = { ShowController.setTest(null); calib = false }); return@Box }
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f), key = { tabs[it] }) { i ->
                when (tabs[i]) {
                    Tab.LIGHTS -> ConsoleScreen()
                    Tab.FIRE -> FireplaceScreen(active = pager.settledPage == i)
                    Tab.SPEAKER -> SpeakerScreen()
                    Tab.SETUP -> if (admin) SetupScreen(onBack = null, onCalibrate = { calib = true }, onLock = { lockSetup() }) else SettingsLock()
                }
            }
            TabBar(tabs, pager.currentPage + pager.currentPageOffsetFraction, pager.targetPage,
                Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp)) { i ->
                // a tap jumps straight there (sliding through the pages in between would open them on the way)
                scope.launch { if (kotlin.math.abs(i - pager.currentPage) > 1) pager.scrollToPage(i) else pager.animateScrollToPage(i) }
            }
        }
    }
}

private val MODE_EMOJI = mapOf(Mode.CHALET to "🏠", Mode.LOUNGE to "🌙", Mode.PARTY to "🎉", Mode.DJ to "🎛️")
private val STYLE_EMOJI = mapOf("club" to "🎧", "festival" to "🎪", "techno" to "⚡", "chill" to "🌴", "elegant" to "🥂", "retro" to "📻")
private val WARM_PRESETS = listOf(Triple(2000f, "🕯️", "Lumânare"), Triple(2700f, "🔥", "Cald"), Triple(3300f, "🌤️", "Neutru"), Triple(4300f, "☀️", "Zi"))

@Composable
fun ConsoleScreen(onSetup: () -> Unit = {}) {
    val ctx = LocalContext.current
    // 30 new frames a second: the pictures read them while drawing; the texts change only when what they say changes
    val frameS = ShowController.frame.collectAsState()
    val info by remember { derivedStateOf { LiveText.of(frameS.value) } }
    val st by ShowController.state.collectAsState()
    val status by ShowController.status.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val admin by ShowController.adminUnlocked.collectAsState()
    val fire by Fireplace.state.collectAsState()
    var strobeDialog by remember { mutableStateOf(false) }

    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    // the phone's own sound (YouTube, Spotify…): Android asks once per show in its own dialog
    val phoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) ShowController.pendingProjection = r.resultCode to data
        else ShowController.phoneAudioRefused()
        ShowController.requestStart(ctx)      // the service picks the consent up (or runs on the microphone)
    }
    /** Starts – or re-starts – the show service, asking for the phone's sound first when it is the chosen source. */
    fun launchService() {
        val s = ShowController.state.value
        val phone = s.needsMusic && s.source == "phone" && ShowController.phoneAudioPossible && ShowController.projection == null &&
            granted(Manifest.permission.RECORD_AUDIO)
        if (phone) try { phoneLauncher.launch(ShowController.captureIntent(ctx)); return } catch (_: Exception) { ShowController.phoneAudioRefused() }
        ShowController.requestStart(ctx)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { launchService() }
    // the microphone permission (needed for the phone's sound too) is asked for only when a mode listens to music;
    // once granted the running service is started again so that Android lets it listen with the screen off
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok && ShowController.live) launchService() }
    fun start() {
        val wanted = buildList {
            if (st.needsMusic) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.NEARBY_WIFI_DEVICES) }
        }.filter { !granted(it) }
        if (wanted.isEmpty()) launchService() else permLauncher.launch(wanted.toTypedArray())
    }
    val phoneAsk by ShowController.phoneAudioAsk.collectAsState()
    LaunchedEffect(phoneAsk) { if (phoneAsk > 0 && ShowController.live) launchService() }
    val micMissing = status.live && st.needsMusic && status.mic == "fără permisiune"
    LaunchedEffect(status.live, st.needsMusic) {
        if (status.live && st.needsMusic && !granted(Manifest.permission.RECORD_AUDIO)) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    var djTab by rememberSaveable { mutableStateOf("fx") }
    val welcome by ShowController.welcome.collectAsState()
    val other by ShowController.otherController.collectAsState()
    val takenBy by ShowController.takenOverBy.collectAsState()
    var wifiOk by remember { mutableStateOf(true) }
    LaunchedEffect(status.live) { while (!status.live) { wifiOk = ShowController.wifiNow(); kotlinx.coroutines.delay(2000) } }
    val scroll = rememberScrollState()
    LaunchedEffect(st.mode, djTab) { scroll.scrollTo(0) }
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        // The wall picture shrinks to a strip while the controls are scrolled, so the lists get the room
        // (drag back down or tap the picture to see it large again).
        val fullH = maxWidth / 1.72f
        val rangePx = with(density) { (fullH - 62.dp).toPx() }.coerceAtLeast(1f)
        var collapsed by rememberSaveable { mutableFloatStateOf(0f) }
        val conn = remember(rangePx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0f && collapsed < rangePx && (scroll.maxValue > 0 || collapsed > 0f)) {
                        val c = minOf(-available.y, rangePx - collapsed); collapsed += c; return Offset(0f, -c)
                    }
                    return Offset.Zero
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y > 0f && collapsed > 0f) { val c = minOf(available.y, collapsed); collapsed -= c; return Offset(0f, c) }
                    return Offset.Zero
                }
            }
        }
        // DJ is about picking effects: start with the picture small there (tap it to enlarge)
        LaunchedEffect(st.mode, rangePx) { collapsed = if (st.mode == Mode.DJ) rangePx else 0f }
        val frac = (collapsed / rangePx).coerceIn(0f, 1f)
        val modes = Mode.entries

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // ---- header: one row
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("GeoVila", color = C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Text("LIGHT STUDIO", color = C.cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp, maxLines = 1, softWrap = false)
                }
            }
            // ---- one plain sentence about what is happening
            val bpmText = info.bpm
            val (dot, msg) = when {
                status.testing -> C.warn to "Test în curs (din Setări)"
                !status.live && !wifiOk -> C.warn to "Conectează telefonul la Wi-Fi-ul cabanei"
                !status.live && other != null -> C.warn to "Luminile sunt controlate de pe $other"
                !status.live -> C.muted to "Previzualizare · apasă PORNEȘTE"
                st.blackout -> C.muted to "Stins · apasă APRINDE"
                !status.wifi -> C.warn to "Fără Wi-Fi · aștept reconectarea"
                micMissing -> C.warn to "Microfonul nu este permis"
                cfg.ledNode.enabled && !status.ledOnline -> C.warn to "Merge · controlerul LED nu răspunde"
                st.needsMusic && status.mic == "fără semnal" -> C.warn to "Merge · microfonul e ocupat de altă aplicație"
                st.needsMusic && status.mic.startsWith("eroare") || st.needsMusic && status.mic == "indisponibil" -> C.warn to "Merge · microfonul nu a pornit"
                st.needsMusic && info.learning -> C.ok to "Merge · ascult liniștea camerei…"
                st.needsMusic && status.mic == "telefon: fără acord" -> C.warn to "Merge · fără acces la sunetul telefonului"
                st.needsMusic && info.micSilent -> C.ok to (if (st.mode == Mode.PARTY || st.mode == Mode.DJ) "Merge · liniște, luminile stau pe loc" else "Merge · liniște")
                st.needsMusic -> C.ok to (if (st.source == "phone" && ShowController.phoneAudioPossible) "Merge · muzica din telefon" else "Merge · ascult muzica")
                else -> C.ok to "Merge · fără muzică"
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(8.dp))
                Text(msg, color = C.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            // ---- the wall, with the current effect written on it
            Box(Modifier.clickable { collapsed = if (collapsed > rangePx / 2f) 0f else rangePx }) {
                WallView({ frameS.value }, fire = fireDrawLevel(cfg.fireplace.enabled, fire), height = fullH - with(density) { collapsed.toDp() })
                val name = info.name
                if (name.isNotEmpty()) Pill(name, Modifier.align(Alignment.TopStart).padding(6.dp).fillMaxWidth(0.72f).wrapContentWidth(Alignment.Start))
                val showBpm = bpmText.isNotEmpty() && (st.mode == Mode.PARTY || st.mode == Mode.DJ)
                if (frac > 0.5f) {                  // small strip: one pill on the right, nothing overlaps
                    Pill(if (showBpm) "$bpmText  ▼" else "▼", Modifier.align(Alignment.CenterEnd).padding(6.dp), color = if (showBpm) C.pink else C.muted)
                } else {
                    if (showBpm) Pill(bpmText, Modifier.align(Alignment.TopEnd).padding(6.dp), color = C.pink)
                    Pill("▲", Modifier.align(Alignment.BottomEnd).padding(6.dp), color = C.muted)
                }
            }
            if (frac < 0.2f) {
                if (cfg.dmxNode.enabled && cfg.fixtures.isNotEmpty() && (st.mode != Mode.CHALET || cfg.safety.movingHeadsInChalet)) RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side })
                if (st.mode == Mode.PARTY || st.mode == Mode.DJ) SpectrumView({ frameS.value }, height = 22.dp)
            }

            // ---- modes
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (m in modes) {
                    val sel = st.mode == m
                    val shape = RoundedCornerShape(14.dp)
                    Column(Modifier.weight(1f).clip(shape).then(if (sel) Modifier.background(C.accent) else Modifier.background(C.surface).border(1.dp, C.border, shape))
                        .clickable { ShowController.setState { it.copy(mode = m, blackout = false) } }.padding(vertical = 6.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(MODE_EMOJI[m] ?: "", fontSize = if (frac > 0.5f) 15.sp else 19.sp, maxLines = 1)
                        Text(m.label, color = if (sel) Color.White else C.text, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, softWrap = false)
                        Text(m.hint, color = if (sel) Color.White.copy(alpha = 0.85f) else C.muted, fontSize = 9.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (st.mode == Mode.DJ) SegmentRow(listOfNotNull("fx" to "Efecte", "pal" to "Culori", "set" to "Reglaje", if (cfg.dmxNode.enabled) "mh" to "Capete" else null),
                if (djTab == "mh" && !cfg.dmxNode.enabled) "fx" else djTab) { djTab = it }

            // ---- controls of the current mode
            Column(Modifier.weight(1f).nestedScroll(conn).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (takenBy != null && !status.live) Panel {
                    Text("Luminile sunt acum controlate de pe $takenBy. Apasă PREIA LUMINILE dacă vrei să le controlezi tu.", color = C.warn, fontSize = 13.sp, lineHeight = 18.sp)
                }
                if (welcome && !status.live) Panel("Bun venit în GeoVila 👋") {
                    Step("📶", "Conectează telefonul la Wi-Fi-ul cabanei.")
                    Step("👆", "Alege un mod: Chalet, Lounge, Party sau DJ.")
                    Step("🎵", "Apasă PORNEȘTE LUMINILE. Muzica pornită pe telefon (YouTube, Spotify) pune luminile în mișcare.")
                    Step("👇", "Jos ai șemineul, boxa și setările. Poți glisa stânga–dreapta între ele.")
                    BigButton("Am înțeles", Modifier.fillMaxWidth(), brush = C.accentCool, height = 44.dp) { ShowController.dismissWelcome() }
                }
                if (micMissing) Panel {
                    Text("Pentru show pe muzică aplicația are nevoie de microfon. Sunetul este analizat doar pe telefon și nu se înregistrează.", color = C.warn, fontSize = 12.5.sp, lineHeight = 17.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Permite microfonul", Modifier.weight(1f), height = 44.dp) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        BigButton("Mergi fără muzică", Modifier.weight(1f), height = 44.dp) { ShowController.setState { it.copy(noMusic = true) } }
                    }
                }
                when (st.mode) {
                    Mode.CHALET -> Panel("Lumină caldă") {
                        TileGrid(WARM_PRESETS, WARM_PRESETS.firstOrNull { kotlin.math.abs(it.first - st.warmKelvin) < 60f }?.first) { v -> ShowController.setState { it.copy(warmKelvin = v) } }
                        LabeledSlider("Temperatură de culoare", st.warmKelvin, 1900f..4500f, "${st.warmKelvin.toInt()} K") { v -> ShowController.setState { it.copy(warmKelvin = v) } }
                        MusicSource()
                    }
                    Mode.LOUNGE -> Panel("Alege o scenă") {
                        TileGrid(listOf(Triple("auto", "🔄", "Automat")) + Scenes.ALL.map { Triple(it.id, it.emoji, it.name) }, if (Scenes.byId(st.loungeScene) == null) "auto" else st.loungeScene, columns = 3) { v ->
                            ShowController.setState { it.copy(loungeScene = v) } }
                        MusicSource()
                    }
                    Mode.PARTY -> {
                        Panel("Alege stilul") {
                            TileGrid(listOf(Triple("auto", "✨", "Auto DJ")) + Party.STYLES.map { Triple(it.id, STYLE_EMOJI[it.id] ?: "🎵", it.name) }, st.partyStyle) { v -> ShowController.setState { it.copy(partyStyle = v) } }
                            MusicSource()
                        }
                        Panel("Reglaje") {
                            LabeledSlider("Intensitate efecte", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
                            if (!st.noMusic) LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
                            ToggleRow("Simetrie stânga / dreapta", "Profilele 1–6 și 7–12 se oglindesc față de șemineu", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
                        }
                    }
                    Mode.DJ -> DjPanel(if (djTab == "mh" && !cfg.dmxNode.enabled) "fx" else djTab, onStrobe = { strobeDialog = true })
                }
                if (st.mode != Mode.DJ || djTab == "set") Panel {
                    LabeledSlider("Luminozitate", st.brightness, 0.05f..1f, "${(st.brightness * 100).toInt()}%") { v -> ShowController.setState { it.copy(brightness = v) } }
                    if (cfg.dmxNode.enabled && (st.mode != Mode.CHALET || cfg.safety.movingHeadsInChalet))
                        LabeledSlider("Proiectoare", st.headsLevel, 0f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
                }
                if (cfg.safety.strobeAllowed && st.mode == Mode.PARTY) Panel {
                    ToggleRow("Stroboscop", "Dezactivat implicit", st.strobe, warn = true) { v -> if (v) strobeDialog = true else ShowController.setState { it.copy(strobe = false) } }
                }
                if (status.live && status.error.isNotEmpty()) Text(status.error, color = C.warn, fontSize = 12.sp)
                if (status.live && !status.wifi) Text("Wi-Fi deconectat – aștept reconectarea. Luminile păstrează ultima stare până revine legătura.", color = C.warn, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
            }

            // ---- transport: always visible, but modest
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (status.live) {
                    BigButton("■  OPREȘTE", Modifier.weight(1f), color = C.surface2, height = 46.dp) { ShowController.requestStop(ctx) }
                    BigButton(if (st.blackout) "💡  APRINDE" else "🌑  STINGE", Modifier.weight(1f), color = if (st.blackout) C.surface2 else C.danger, height = 46.dp) { ShowController.blackout(!st.blackout) }
                } else BigButton(if (other != null) "▶  PREIA LUMINILE" else "▶  PORNEȘTE LUMINILE", Modifier.weight(1f), brush = C.accentCool, height = 50.dp) { start() }
            }
        }
    }

    if (strobeDialog) AlertDialog(onDismissRequest = { strobeDialog = false }, containerColor = C.surface,
        title = { Text("⚠ Stroboscop", color = C.warn) }, text = { Text(STROBE_WARNING, color = C.text) },
        confirmButton = { TextButton({ ShowController.setState { it.copy(strobe = true) }; strobeDialog = false }) { Text("Activez", color = C.warn) } },
        dismissButton = { TextButton({ strobeDialog = false }) { Text("Nu") } })
}

/** A header button: a picture with its name underneath, so a guest sees at once what it does. */
@Composable
fun HeadButton(icon: String, label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.clip(shape).then(if (on) Modifier.background(C.accentCool) else Modifier.background(C.surface2).border(1.dp, C.border, shape))
        .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 17.sp, maxLines = 1)
        Text(label, color = if (on) Color.White else C.muted, fontSize = 10.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Step(icon: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(icon, fontSize = 16.sp, modifier = Modifier.width(30.dp))
        Text(text, color = C.text, fontSize = 13.5.sp, lineHeight = 18.sp)
    }
}

/** Music from the room (microphone) or the app's own tempo – so a show also runs in a silent room. */
@Composable
fun MusicSource() {
    val st by ShowController.state.collectAsState()
    val status by ShowController.status.collectAsState()
    val show = st.mode == Mode.PARTY || st.mode == Mode.DJ
    ToggleRow("Fără muzică", when (st.mode) {
        Mode.CHALET -> "Lumină constantă, fără microfon"
        Mode.LOUNGE -> "Scenele merg pe ritmul lor, fără microfon"
        else -> "Show pe ritmul aplicației, fără microfon"
    }, st.noMusic) { v -> ShowController.setState { it.copy(noMusic = v) } }
    if (!st.noMusic && ShowController.phoneAudioPossible) {
        Text("De unde vine muzica", color = C.muted, fontSize = 12.sp)
        SegmentRow(listOf("phone" to "📱 Din telefon", "mic" to "🎤 Din cameră"), st.source) { v ->
            ShowController.setState { it.copy(source = v) }
            if (v == "phone" && status.live && ShowController.projection == null) ShowController.requestPhoneAudio()
        }
    }
    if (st.noMusic && show) LabeledSlider("Ritm", st.virtualBpm, 60f..160f, "${st.virtualBpm.toInt()} BPM") { v -> ShowController.setState { it.copy(virtualBpm = v) } }
    else if (st.noMusic) Unit
    else if (!status.live) Text((if (st.source == "phone" && ShowController.phoneAudioPossible)
        "Pornește muzica pe telefon (YouTube, Spotify…). La PORNEȘTE Android întreabă o dată dacă aplicația poate prelua sunetul telefonului: alege „Tot ecranul” și „Începe”."
        else "Pune telefonul aproape de boxă: aplicația ascultă muzica din cameră prin microfon.") +
        " Sunetul este analizat doar pe telefon, nu se înregistrează și nu se trimite nicăieri.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
    else MicMeter()
}

/** Live microphone level against the silence threshold – shows at a glance whether the app hears the music. */
@Composable
fun MicMeter() {
    val frameS = ShowController.frame.collectAsState()
    val info by remember { derivedStateOf { LiveText.of(frameS.value) } }
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    if (status.mic == "demo") { Text("Simulare audio pornită (Setări → Siguranță): luminile urmează piesa demo, nu muzica din cameră.", color = C.warn, fontSize = 12.sp, lineHeight = 16.sp); return }
    fun pos(db: Float) = ((db + 90f) / 80f).coerceIn(0f, 1f)          // -90 … -10 dBFS across the bar
    val hears = !info.micSilent
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("🎤", fontSize = 15.sp); Spacer(Modifier.width(8.dp))
        // the level bar is drawn straight from the live frame; the white mark is the silence threshold
        Canvas(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(C.surface2)) {
            val f = frameS.value
            drawRect(if (!f.micSilent) C.ok else C.muted, size = Size(size.width * pos(f.micDb), size.height))
            val gx = size.width * pos(f.gateDb)
            drawRect(C.text, Offset((gx - 2.dp.toPx()).coerceAtLeast(0f), 0f), Size(2.dp.toPx(), size.height))
        }
    }
    val phone = st.source == "phone" && ShowController.phoneAudioPossible
    if (phone && status.mic == "telefon: fără acord") {
        Text("Aplicația nu are încă voie să preia sunetul telefonului.", color = C.warn, fontSize = 12.sp, lineHeight = 16.sp)
        BigButton("📱 Permite sunetul din telefon", Modifier.fillMaxWidth(), height = 44.dp) { ShowController.requestPhoneAudio() }
        return
    }
    Text(when {
        status.mic == "fără semnal" -> "Microfonul e folosit de altă aplicație sau de un apel."
        info.learning -> "Ascult camera 3 secunde… păstrează liniștea."
        hears -> if (phone) "Primesc muzica din telefon." else "Aud muzica."
        phone -> "Nu cântă nimic pe telefon, luminile stau pe loc. Dacă muzica merge și bara rămâne goală, aplicația aceea nu dă voie să-i fie preluat sunetul: alege „Din cameră”."
        st.mode == Mode.PARTY || st.mode == Mode.DJ -> "Nu aud muzică, luminile stau pe loc."
        st.mode == Mode.LOUNGE -> "Nu aud muzică, scenele merg pe ritmul lor."
        else -> "Nu aud muzică, lumina rămâne constantă."
    }, color = if (hears || info.learning) C.ok else C.muted, fontSize = 12.sp, lineHeight = 16.sp)
    if (!phone) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Se mișcă luminile și fără muzică? Oprește muzica și apasă:", color = C.muted, fontSize = 11.5.sp, lineHeight = 15.sp, modifier = Modifier.weight(1f))
        BigButton("🤫 Liniște", Modifier.width(120.dp), height = 40.dp) { ShowController.learnSilence() }
    }
}

@Composable
fun PinDialog(onClose: () -> Unit, onOk: () -> Unit = onClose) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.surface, title = { Text("Setări") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Setările instalației sunt doar pentru proprietar. Introdu PIN-ul.", color = C.muted, fontSize = 13.sp)
                TextInput("PIN", pin, Modifier.fillMaxWidth(), number = true) { pin = it.filter(Char::isDigit).take(8); err = false }
                if (err) Text("PIN greșit", color = C.danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({ if (ShowController.checkPin(pin)) onOk() else err = true }) { Text("Deschide") } },
        dismissButton = { TextButton(onClose) { Text("Renunță") } })
}

/** Manual console, one tab at a time: LED effect, colours, fine tuning, moving heads. */
@Composable
fun DjPanel(tab: String, onStrobe: () -> Unit) {
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val prof = cfg.fixtures.firstOrNull()?.let { cfg.profile(it.profileId) }
    var cat by rememberSaveable { mutableStateOf(Effects.info(st.djEffect).category) }
    when (tab) {
        "fx" -> Panel {
            SegmentRow(listOf("winamp" to "Winamp", "music" to "Muzică", "special" to "Speciale", "ambient" to "Scene"), cat) { cat = it }
            ButtonGrid(Effects.ALL.filter { it.category == cat && (!it.strobe || cfg.safety.strobeAllowed) }.map { it.id to it.name }, st.djEffect) { v -> ShowController.setState { it.copy(djEffect = v) } }
        }
        "pal" -> Panel("Culorile efectului") {
            ButtonGrid(listOf("auto" to "Automat") + Palette.ALL.map { it.id to it.name }, st.djPalette,
                colors = { id -> Palette.ALL.firstOrNull { it.id == id }?.let { rgbColor(it.stopsRgb[it.stopsRgb.size / 2]) } }) { v -> ShowController.setState { it.copy(djPalette = v) } }
        }
        "mh" -> {
            Panel("Mișcare") {
                ButtonGrid(MhProgram.entries.map { it to it.label }, st.djProgram) { v -> ShowController.setState { it.copy(djProgram = v) } }
                ToggleRow("Mișcare simetrică", "Oprit = ambele capete se mișcă în aceeași direcție", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
                if (st.djProgram == MhProgram.MANUAL) XyPad(st.djPanX, st.djPanY) { x, y -> ShowController.setState { it.copy(djPanX = x, djPanY = y) } }
            }
            if (prof != null) Panel("Culoare și gobo") {
                ChipGroup(listOf<Pair<Int?, String>>(null to "Auto") + prof.colors.map { it.rgb as Int? to it.name }, st.djHeadColor, colors = { it?.let(::rgbColor) }) { v -> ShowController.setState { it.copy(djHeadColor = v) } }
                ChipGroup(listOf<Pair<Int?, String>>(null to "Gobo auto") + prof.gobos.mapIndexed { i, g -> i as Int? to g.name }, st.djGobo) { v -> ShowController.setState { it.copy(djGobo = v) } }
            }
        }
        else -> Panel("Reglaje") {
            LabeledSlider("Intensitate", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
            LabeledSlider("Viteză", st.speed, 0.2f..2.5f, "%.1f×".format(st.speed)) { v -> ShowController.setState { it.copy(speed = v) } }
            MusicSource()
            if (!st.noMusic) LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
            if (cfg.safety.strobeAllowed) ToggleRow("Stroboscop", "Dezactivat implicit", st.strobe, warn = true) { v -> if (v) onStrobe() else ShowController.setState { it.copy(strobe = false) } }
        }
    }
}

/** Pan / tilt pad: drag the dot; both axes are -1..1 inside the calibrated, limited window of the heads. */
@Composable
fun XyPad(x: Float, y: Float, onChange: (Float, Float) -> Unit) {
    var sz by remember { mutableStateOf(IntSize(1, 1)) }
    val density = LocalDensity.current
    fun at(px: Float, py: Float) = onChange((px / sz.width * 2f - 1f).coerceIn(-1f, 1f), (1f - py / sz.height * 2f).coerceIn(-1f, 1f))
    Box(Modifier.fillMaxWidth().aspectRatio(1.8f).clip(RoundedCornerShape(14.dp)).background(C.surface2).border(1.dp, C.border, RoundedCornerShape(14.dp))
        .onSizeChanged { sz = it }
        .pointerInput(Unit) { detectTapGestures { at(it.x, it.y) } }
        .pointerInput(Unit) { detectDragGestures { change, _ -> at(change.position.x, change.position.y) } }) {
        Text("PAN ↔  ·  TILT ↕", color = C.muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
        val dx = with(density) { ((x + 1f) / 2f * sz.width).toDp() } - 14.dp
        val dy = with(density) { ((1f - y) / 2f * sz.height).toDp() } - 14.dp
        Box(Modifier.offset(dx, dy).size(28.dp).clip(CircleShape).background(C.accent))
    }
}

/** What the texts on the console say about the live frame (equal values: nothing to redraw). */
data class LiveText(val bpm: String, val learning: Boolean, val micSilent: Boolean, val name: String) {
    companion object {
        fun of(f: UiFrame) = LiveText(
            if (f.bpm > 0 && !f.silent) "${f.bpm.toInt()} BPM" else "", f.learning, f.micSilent,
            listOfNotNull(f.effect.ifEmpty { null }, f.style.ifEmpty { null }, if (f.standby) "aștept muzica" else null,
                if (f.limited) "anti-flash" else null).joinToString(" · "))
    }
}
