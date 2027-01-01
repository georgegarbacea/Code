package ro.geovila.lightstudio.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import ro.geovila.lightstudio.Embed
import ro.geovila.lightstudio.Fireplace
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.Effects
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.ELEGANT
import ro.geovila.lightstudio.core.Party
import ro.geovila.lightstudio.core.Scenes

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        ShowController.init(this)
        val inside = Embed.inside(this)          // built into the GeoVila app: a page of it, which opens at once and leads back to it
        if (inside) { C.asGeoVila(); ask.value = Ask.of(intent); setContent { GeoVilaTheme {
            val a = ask.value
            CompositionLocalProvider(LocalLeave provides { Embed.leave(this) }) { key(a.n) { AppRoot(a.page) } }
        } } } else setContent { GeoVilaTheme {
            var intro by rememberSaveable { mutableStateOf(true) }          // once for every opening, not after the phone is turned
            Box(Modifier.fillMaxSize()) { AppRoot(); if (intro) Intro { intro = false } }
        } }
    }

    private class Ask(val page: String, val n: Int) {
        companion object { fun of(i: Intent?, n: Int = 0) = Ask(i?.getStringExtra(Embed.PAGE)?.takeIf { it in Embed.PAGES } ?: "setup", n) }
    }
    private val ask = mutableStateOf(Ask("setup", 0))

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // GeoVila asks for another page; the notification and the icon only bring back what was open
        if (Embed.inside(this) && intent.hasExtra(Embed.PAGE)) { setIntent(intent); ask.value = Ask.of(intent, ask.value.n + 1) }
    }

    override fun onStart() { super.onStart(); ShowController.onUiVisible(true) }
    override fun onStop() { ShowController.onUiVisible(false); super.onStop() }
}

const val STROBE_WARNING = "Luminile intermitente rapide pot declanșa crize la persoanele cu epilepsie fotosensibilă și pot deranja oaspeții sau animalele.\n\nFolosește stroboscopul doar dacă toți cei prezenți sunt de acord. Se dezactivează singur la repornirea aplicației."

/** [page]: only inside the GeoVila app, which opens one page alone, without the bar of this one. */
@Composable
fun AppRoot(page: String = "") {
    val inside = page.isNotEmpty()
    val cfg by ShowController.config.collectAsState()
    val admin by ShowController.adminUnlocked.collectAsState()
    var calib by rememberSaveable { mutableStateOf(false) }
    val pages = rememberSaveableStateHolder()
    var trail by rememberSaveable { mutableStateOf("") }            // the pages opened over the bar, the last one on top: "/more/sync"
    fun open(p: String) { trail += "/$p" }
    fun back() { trail = trail.substringBeforeLast('/', "") }
    // the pages in the bar (the fireplace only when it is set up for the guests)
    val tabs = remember(cfg.fireplace.enabled, cfg.fireplace.guests, cfg.guestMode, cfg.fixtures.isEmpty()) {
        listOfNotNull(Tab.LIGHTS, if (cfg.guestMode || cfg.fixtures.isEmpty()) null else Tab.MOVING, if (cfg.fireplace.enabled && cfg.fireplace.guests) Tab.FIRE else null, Tab.SPEAKER, Tab.SETUP)
    }
    val pager = rememberPagerState { tabs.size }
    val alone = when (page) {
        "", "fun", "speaker", "setup" -> page
        "fire" -> if (cfg.fireplace.enabled && (cfg.fireplace.guests || !cfg.guestMode)) page else "setup"
        "heads", "where" -> if (!cfg.guestMode && cfg.fixtures.isNotEmpty()) page else "setup"
        else -> if (!cfg.guestMode) page else "setup"
    }
    val scope = rememberCoroutineScope()
    fun lockSetup() { ShowController.setTest(null); ShowController.dmxOverride = null; ShowController.lockAdmin() }
    fun leaveSetup() { ShowController.setTest(null); ShowController.dmxOverride = null; ShowController.leaveAdmin() }
    val onSetup = tabs.getOrNull(pager.settledPage) == Tab.SETUP
    // opening the app lights the room (once per opening, not when the phone is turned); another phone that drives the
    // lights already keeps them: the first seconds are used to hear it
    val starter = rememberStarter()
    var autoTried by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (autoTried) return@LaunchedEffect
        autoTried = true
        if (inside) {          // in GeoVila looking at the lights does not light them: there is a button for it, here and there
            Embed.wake()
            return@LaunchedEffect
        }
        // the owner's phone always begins with Super Sync, whatever was on last; what is running already is left alone
        if (!ShowController.config.value.guestMode && !ShowController.status.value.live) ShowController.superSync2(ShowController.maxWanted())
        if (!ShowController.config.value.autoStart || ShowController.status.value.live) return@LaunchedEffect
        kotlinx.coroutines.delay(2500)
        if (!ShowController.status.value.live && ShowController.otherController.value == null) starter.begin()
    }
    // leaving Settings (by the bar or by swiping) closes them again: the next visit asks for the PIN, unless the owner is remembered
    LaunchedEffect(onSetup) { if (!inside && !onSetup && admin) leaveSetup() }
    if (inside) DisposableEffect(Unit) { onDispose { leaveSetup() } }
    BackHandler(calib || trail.isNotEmpty() || !inside && pager.currentPage != 0) {
        if (trail.isNotEmpty()) back() else if (calib) { ShowController.setTest(null); calib = false } else scope.launch { pager.animateScrollToPage(0) }
    }
    Box(Modifier.fillMaxSize().background(C.bg).navigationBarsPadding()) {      // the pictures on top go up under the status bar
        if (calib && admin) { Box(Modifier.statusBarsPadding()) { CalibrationScreen(onDone = { ShowController.setTest(null); calib = false }) }; return@Box }
        val top = trail.substringAfterLast('/')
        if (top.startsWith("place:") && !cfg.guestMode) { val h = top.substring(6).split(',').mapNotNull { it.toIntOrNull() }.filter { it in cfg.fixtures.indices }
            if (h.isNotEmpty()) { HeadGuide(h, toPlaces = h.size == 1) { back() }; return@Box } }
        when (top) {
            "fun" -> { FunScreen { back() }; return@Box }
            "more" -> if (!cfg.guestMode) { MoreScreen({ open(it) }) { back() }; return@Box }
            "ai" -> if (!cfg.guestMode) { AiScreen { back() }; return@Box }
            "sync" -> if (!cfg.guestMode) { SyncScreen { back() }; return@Box }
            "studio" -> if (!cfg.guestMode) { WithBack({ back() }) { PartyStudioScreen(onFun = { open("fun") }, onSync = { open("sync") }) }; return@Box }
            "classic" -> if (!cfg.guestMode) { WithBack({ back() }) { ConsoleScreen(onFun = { open("fun") }, onSync = { open("sync") }) }; return@Box }
            "heads" -> if (!cfg.guestMode) { WithBack({ back() }) { HeadsScreen() }; return@Box }
        }
        if (inside) { val leave = LocalLeave.current ?: {}; when (alone) {
            "fun" -> FunScreen { leave() }
            "fire" -> Box(Modifier.statusBarsPadding()) { FireplaceScreen(onBack = leave) }
            "speaker" -> Box(Modifier.statusBarsPadding()) { SpeakerScreen(onBack = leave) }
            "heads" -> UnderBack(leave) { HeadsSimpleScreen { open("heads") } }
            "where" -> UnderBack(leave) { WhereScreen() }
            "sync" -> SyncScreen { leave() }
            "studio" -> PartyStudioScreen(onFun = { open("fun") }, onSync = { open("sync") })
            else -> if (admin) SetupScreen(onBack = null, onCalibrate = { calib = true }, onLock = { lockSetup() }, onHeads = { open("place:" + it.joinToString(",")) }) else SettingsLock()
        }; return@Box }
        // coming back, every page is where it was left
        pages.SaveableStateProvider("pages") { Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f), key = { tabs[it] }) { i ->
                when (tabs[i]) {
                    Tab.LIGHTS -> if (cfg.guestMode) GuestScreen(onFun = { open("fun") }) else HomeScreen { open("more") }
                    Tab.HEADS -> PartyStudioScreen(onFun = { open("fun") }, onSync = { open("sync") })          // no longer in the bar: it is behind "Mai multe"
                    Tab.MOVING -> HeadsSimpleScreen { open("heads") }
                    Tab.FIRE -> FireplaceScreen(active = pager.settledPage == i)
                    Tab.SPEAKER -> SpeakerScreen()
                    Tab.SETUP -> if (admin) SetupScreen(onBack = null, onCalibrate = { calib = true }, onLock = { lockSetup() }, onHeads = { open("place:" + it.joinToString(",")) }) else SettingsLock()
                }
            }
            TabBar(tabs, pager.currentPage + pager.currentPageOffsetFraction, pager.targetPage,
                Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp)) { i ->
                // a tap jumps straight there (sliding through the pages in between would open them on the way)
                scope.launch { if (kotlin.math.abs(i - pager.currentPage) > 1) pager.scrollToPage(i) else pager.animateScrollToPage(i) }
            }
        } }
    }
}

private val MODE_EMOJI = mapOf(Mode.CHALET to "🏠", Mode.LOUNGE to "🌙", Mode.PARTY to "🎉", Mode.DJ to "🎛️")
private val STYLE_EMOJI = mapOf("white" to "🤍", "club" to "🎧", "festival" to "🎪", "techno" to "⚡", "chill" to "🌴", "elegant" to "🥂", "retro" to "📻", "relax" to "🧘", "bday" to "🎂", "glow" to "🔮", "synth" to "🕹️", "galaxy" to "🌌", "deep" to "🐠", "xmas" to "🎄", "whitexmas" to "⛄", "pulse" to "🔊", "smart" to "🧠", "adaptive" to "💎", "concert" to "🎤", "laser" to "🔦")
private val WARM_PRESETS = listOf(Triple(2000f, "🕯️", "Lumânare"), Triple(2700f, "🔥", "Cald"), Triple(3300f, "🌤️", "Neutru"), Triple(4300f, "☀️", "Zi"))

@Composable
fun ConsoleScreen(onSetup: () -> Unit = {}, onFun: () -> Unit = {}, onSync: () -> Unit = {}) {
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
    val starter = rememberStarter()
    fun launchService() = starter.launchService()
    fun start() = starter.start()
    // the microphone permission (needed for the phone's sound too) is asked for only when a mode listens to music;
    // once granted the running service is started again so that Android lets it listen with the screen off
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok && ShowController.live) launchService() }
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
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

        Column(Modifier.fillMaxSize()) {
            // ---- the wall on top, edge to edge (tap: large / small)
            Hero(wallHeight = fullH - with(density) { collapsed.toDp() }, logo = (1f - frac * 2.5f).coerceIn(0f, 1f),
                onTap = { collapsed = if (collapsed > rangePx / 2f) 0f else rangePx }) {
                Pill(if (frac > 0.5f) "▼" else "▲", Modifier.align(Alignment.BottomEnd).padding(8.dp), color = C.muted)
            }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                cfg.ledNode.enabled && !status.ledOnline -> C.warn to "Controlerul LED nu răspunde · îl caut"
                status.ledBack -> C.ok to "Controlerul LED a revenit · luminile se reaprind"
                st.needsMusic && status.mic == "fără semnal" -> C.warn to "Merge · microfonul e ocupat de altă aplicație"
                st.needsMusic && status.mic.startsWith("eroare") || st.needsMusic && status.mic == "indisponibil" -> C.warn to "Merge · microfonul nu a pornit"
                st.needsMusic && info.learning -> C.ok to "Merge · ascult liniștea camerei…"
                st.needsMusic && status.mic == "telefon: fără acord" -> C.warn to "Merge · fără acces la sunetul telefonului"
                st.needsMusic && info.micSilent -> C.ok to (if (st.mode == Mode.PARTY || st.mode == Mode.DJ) "Merge · liniște, luminile stau pe loc" else "Merge · liniște")
                st.needsMusic -> C.ok to (if (st.source == "phone" && ShowController.phoneAudioPossible) "Merge · muzica din telefon" else "Merge · ascult muzica")
                else -> C.ok to "Merge · fără muzică"
            }
            // ---- the bar under the picture: tempo, what plays, what is happening
            val showBpm = bpmText.isNotEmpty() && st.needsMusic && !st.noMusic
            StatusCard(info.name.ifEmpty { st.mode.label }, msg, dot, lead = {
                if (showBpm) BigValue(bpmText.removeSuffix(" BPM"), "BPM") else Text(MODE_EMOJI[st.mode] ?: "", fontSize = 26.sp)
            })
            if (frac < 0.2f) {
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
            if (st.mode == Mode.DJ) SegmentRow(listOf("fx" to "Efecte", "pal" to "Culori", "set" to "Reglaje"), djTab) { djTab = it }     // the heads: in Party Studio

            // ---- controls of the current mode
            Column(Modifier.weight(1f).nestedScroll(conn).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (takenBy != null && !status.live) Panel {
                    Text("Luminile sunt acum controlate de pe $takenBy. Apasă PREIA LUMINILE dacă vrei să le controlezi tu.", color = C.warn, fontSize = 13.sp, lineHeight = 18.sp)
                }
                if (welcome && !status.live) Panel("Bun venit în GeoVila 👋") {
                    Step("📶", "Conectează telefonul la Wi-Fi-ul cabanei.")
                    Step("👆", "Alege un mod: Chalet, Lounge, Party sau DJ.")
                    Step("🎵", "Apasă PORNEȘTE LUMINILE. Muzica pornită pe telefon (YouTube, Spotify) pune luminile în mișcare.")
                    BigButton("Am înțeles", Modifier.fillMaxWidth(), brush = C.accentCool, height = 44.dp) { ShowController.dismissWelcome() }
                }
                if (micMissing) Panel {
                    Text("Pentru show pe muzică aplicația are nevoie de microfon. Sunetul este analizat doar pe telefon și nu se înregistrează.", color = C.warn, fontSize = 12.5.sp, lineHeight = 17.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Permite microfonul", Modifier.weight(1f), height = 44.dp) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        BigButton("Mergi fără muzică", Modifier.weight(1f), height = 44.dp) { ShowController.setState { it.copy(noMusic = true) } }
                    }
                }
                DayNight(st)
                SyncCard(onSync)
                if (st.mode != Mode.DJ || djTab == "set") FunButton(onOpen = onFun)
                if (cfg.fixtures.isNotEmpty()) Panel("Panouri + Heads împreună") { DuoCards() }
                when (st.mode) {
                    Mode.CHALET -> Panel("Lumină caldă") {
                        TileGrid(WARM_PRESETS, WARM_PRESETS.firstOrNull { kotlin.math.abs(it.first - st.warmKelvin) < 60f }?.first) { v -> ShowController.setState { it.copy(warmKelvin = v) } }
                        LabeledSlider("Temperatură de culoare", st.warmKelvin, 1900f..4500f, "${st.warmKelvin.toInt()} K") { v -> ShowController.setState { it.copy(warmKelvin = v) } }
                        MusicSource()
                    }
                    Mode.LOUNGE -> Panel("Alege o scenă") {
                        Text("Carpathian Collection", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        CarpathianRow()
                        TileGrid(listOf(Triple("auto", "🔄", "Automat")) + Scenes.ALL.filter { it !in Scenes.CARPATHIAN }.map { Triple(it.id, it.emoji, it.name) }, if (Scenes.byId(st.loungeScene) == null) "auto" else st.loungeScene, columns = 3) { v ->
                            ShowController.setState { it.copy(loungeScene = v) } }
                        MusicSource()
                    }
                    Mode.PARTY -> {
                        val fine = st.partyStyle == ELEGANT
                        Panel("Petrecere elegantă") {
                            Hint("Un lounge care devine club odată cu muzica: valuri line pe panouri în două culori, capetele în mișcări mici pe tavan, fără stroboscop, cu pauze de respiro.")
                            BigButton(if (fine) "🥂 Merge acum" else "🥂 Alege", Modifier.fillMaxWidth(), height = 46.dp, color = if (fine) C.violet else C.surface2) { ShowController.setState { it.copy(partyStyle = ELEGANT, headFx = "auto", choreo = "auto", partyPalette = "auto") } }
                            if (fine && st.headFx != "auto") Hint("Capetele fac acum un efect ales de mână. Apasă butonul ca să meargă din nou împreună cu panourile.", warn = true)
                        }
                        Panel("Moduri inteligente") { MoodGrid() }
                        Panel("Stiluri clasice") {
                            TileGrid(listOf(Triple("auto", "✨", "Auto DJ")) + Party.STYLES.map { Triple(it.id, STYLE_EMOJI[it.id] ?: "🎵", it.name) }, st.partyStyle) { v -> ShowController.setState { it.copy(partyStyle = v, headFx = "auto") } }
                            MusicSource()
                        }
                        Panel("Reglaje") {
                            LabeledSlider("Intensitate efecte", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
                            if (!st.noMusic) LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
                            ToggleRow("Simetrie stânga / dreapta", "Profilele 1–6 și 7–12 se oglindesc față de șemineu", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
                        }
                    }
                    Mode.DJ -> DjPanel(djTab, onStrobe = { strobeDialog = true })
                }
                if (st.mode != Mode.DJ || djTab == "set") Panel {
                    LabeledSlider("Luminozitate", st.brightness, 0.05f..1f, "${(st.brightness * 100).toInt()}%") { v -> ShowController.setState { it.copy(brightness = v) } }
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

/** Manual console of the LED wall, one tab at a time: effect, colours, fine tuning (the heads: [ManualConsole]). */
@Composable
fun DjPanel(tab: String, onStrobe: () -> Unit) {
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    var cat by rememberSaveable { mutableStateOf(Effects.info(st.djEffect).category) }
    when (tab) {
        "fx" -> Panel {
            ChipGroup(listOf("signature" to "💎 Signature FX", "carpathian" to "🏔 Carpathian", "screen" to "Ecran", "winamp" to "Winamp", "music" to "Muzică", "special" to "Speciale", "ambient" to "Scene"), cat) { cat = it }
            ButtonGrid(Effects.ALL.filter { it.category == cat && (!it.strobe || cfg.safety.strobeAllowed) }.map { it.id to it.name }, st.djEffect) { v -> ShowController.setState { it.copy(djEffect = v) } }
        }
        "pal" -> Panel("Culorile efectului") {
            ButtonGrid(listOf("auto" to "Automat") + Palette.ALL.map { it.id to it.name }, st.djPalette,
                colors = { id -> Palette.ALL.firstOrNull { it.id == id }?.let { rgbColor(it.stopsRgb[it.stopsRgb.size / 2]) } }) { v -> ShowController.setState { it.copy(djPalette = v) } }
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
fun XyPad(x: Float, y: Float, label: String = "PAN ↔  ·  TILT ↕", onChange: (Float, Float) -> Unit) {
    var sz by remember { mutableStateOf(IntSize(1, 1)) }
    val density = LocalDensity.current
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    fun at(px: Float, py: Float) = change((px / sz.width * 2f - 1f).coerceIn(-1f, 1f), (1f - py / sz.height * 2f).coerceIn(-1f, 1f))
    Box(Modifier.fillMaxWidth().aspectRatio(1.8f).clip(RoundedCornerShape(14.dp)).background(C.surface2).border(1.dp, C.border, RoundedCornerShape(14.dp))
        .onSizeChanged { sz = it }
        .pointerInput(Unit) { detectTapGestures { at(it.x, it.y) } }
        .pointerInput(Unit) { detectDragGestures { c, _ -> at(c.position.x, c.position.y) } }) {
        Text(label, color = C.muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopCenter).padding(6.dp))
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
