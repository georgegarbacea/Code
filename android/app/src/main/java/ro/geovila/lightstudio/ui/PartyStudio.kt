package ro.geovila.lightstudio.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.UiFrame
import ro.geovila.lightstudio.core.Choreo
import ro.geovila.lightstudio.core.FixtureProfile
import ro.geovila.lightstudio.core.Moods
import ro.geovila.lightstudio.core.UserShow
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.MAX_USER_SCENES
import ro.geovila.lightstudio.core.SOLORAY_COLOR_PREFIX
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.StudioPreset

/** START from any page: asks for what the show needs (microphone, notifications, the phone's sound), then starts the service. */
class Starter(val start: () -> Unit, val launchService: () -> Unit,
    /** Without the question about fast flashes: it has just been answered, or nobody is there to answer it. */
    val begin: () -> Unit,
    /** The question alone, over a show that has started by itself. */
    val askFast: () -> Unit)

@Composable
fun rememberStarter(onAsked: () -> Unit = {}): Starter {
    val ctx = LocalContext.current
    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    // the phone's own sound (YouTube, Spotify…): Android asks once per show in its own dialog
    val phoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) ShowController.pendingProjection = r.resultCode to data
        else ShowController.phoneAudioRefused()
        ShowController.requestStart(ctx)      // the service picks the consent up (or runs on the microphone)
        onAsked()
    }
    /** Starts – or re-starts – the show service, asking for the phone's sound first when it is the chosen source. */
    fun launchService() {
        val s = ShowController.state.value
        val phone = s.needsMusic && s.source == "phone" && ShowController.phoneAudioPossible && ShowController.projection == null &&
            granted(Manifest.permission.RECORD_AUDIO)
        if (phone) try { phoneLauncher.launch(ShowController.captureIntent(ctx)); return } catch (_: Exception) { ShowController.phoneAudioRefused() }
        ShowController.requestStart(ctx)
        onAsked()
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { launchService() }
    fun begin() {
        if (ShowController.maxWanted() && ShowController.state.value.onSync2()) ShowController.syncMax(true)          // somebody starts the show: its hour begins
        val wanted = buildList {
            if (ShowController.state.value.needsMusic) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.NEARBY_WIFI_DEVICES) }
        }.filter { !granted(it) }
        if (wanted.isEmpty()) launchService() else permLauncher.launch(wanted.toTypedArray())
    }
    // for a page that wants to ask about the fast flashes by itself; starting does not ask
    var ask by remember { mutableStateOf(false) }; var run by remember { mutableStateOf(true) }
    fun open(): Boolean { val s = ShowController.state.value; return s.onSync2() && !s.syncMax && !ShowController.config.value.guestMode }
    if (ask) FastFlashDialog({ ask = false; ShowController.syncMax(true); if (run) begin() }, { ask = false; if (run) begin() }) { ask = false }
    return Starter(::begin, ::launchService, ::begin, { if (open()) { run = false; ask = true } })
}

/**
 * Party Studio: the whole living room on one page.  The wall and the heads are seen live; under them what plays now and
 * where the song is; then the atmosphere in one tap.  The quick effects stay under the thumb.  Everything finer is folded
 * away in "Avansat", and nothing technical lives here: addresses, channels and limits are in Settings, behind the PIN.
 */
@Composable
fun PartyStudioScreen(onFun: () -> Unit = {}, onSync: () -> Unit = {}) {
    val ctx = LocalContext.current
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val other by ShowController.otherController.collectAsState()
    val frameS = ShowController.frame.collectAsState()
    val starter = rememberStarter()
    val preset = StudioPreset.of(st)
    val headProfile = cfg.fixtures.firstNotNullOfOrNull { fx -> cfg.profile(fx.profileId)?.takeIf { it.kind == "head" } }
    val headsSet = cfg.dmxNode.enabled && cfg.fixtures.isNotEmpty()
    val headsReady = cfg.fixtures.any { cfg.profile(it.profileId)?.let { p -> p.ready && !p.simulated } == true }
    val headsSim = cfg.fixtures.isNotEmpty() && cfg.fixtures.all { cfg.profile(it.profileId)?.simulated == true }
    var fav by remember { mutableStateOf(false) }
    var sleep by remember { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf("") }
    fun toggle(id: String) { open = if (open == id) "" else id }
    val left = sleepLeft()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullW = maxWidth
        val wide = fullW >= 600.dp          // a tablet: the stage and the moods on the left, the controls on the right
        Column(Modifier.fillMaxSize()) {
            Hero(wallHeight = if (wide) fullW / 3.6f else 122.dp, logo = 1f)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val (dot, line) = when {
                    status.testing -> C.warn to "Test în curs (din Setări)"
                    !status.live && other != null -> C.warn to "Luminile sunt controlate de pe $other"
                    !status.live -> C.muted to "Previzualizare · apasă START"
                    st.blackout -> C.muted to "Stins · alege un mod"
                    !status.wifi -> C.warn to "Fără Wi-Fi · aștept reconectarea"
                    cfg.ledNode.enabled && !status.ledOnline -> C.warn to "Controlerul LED nu răspunde · îl caut"
                    status.ledBack -> C.ok to "Controlerul LED a revenit · luminile se reaprind"
                    headsSet && headsReady && !status.dmxOnline && status.dmxSeenS < 0f -> C.ok to "Merge · convertorul DMX nu a confirmat încă"
                    headsSet && headsReady && !status.dmxOnline -> C.warn to "Merge · convertorul DMX nu mai răspunde"
                    st.needsMusic && status.mic == "telefon: fără acord" -> C.warn to "Merge · fără acces la sunetul telefonului"
                    left >= 0 -> C.ok to "Merge · se stinge singur în $left min"
                    else -> C.ok to "În direct"
                }
                NowCard(line, dot) { frameS.value }

                @Composable fun stage() {
                    RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side }, height = if (wide) 150.dp else 72.dp, floor = cfg.fixtures.map { it.onFloor }, pans = cfg.fixtures.map { it.panSpanDeg })
                }
                @Composable fun moods() {
                    DayNight(st)
                    SyncCard(onSync)
                    SectionTitle("Atmosferă")
                    MoodGrid()
                    if (cfg.fixtures.isNotEmpty()) { SectionTitle("Panouri + Heads împreună"); DuoCards() }
                    SectionTitle("🎓 Învață piesa"); LearnSongCard()
                    SectionTitle("Carpathian Collection")
                    CarpathianRow()
                    SectionTitle("Moduri clasice")
                    val shape = RoundedCornerShape(12.dp)
                    for (row in StudioPreset.entries.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in row) { val sel = p == preset && !(st.mode == Mode.PARTY && !st.blackout && isDirected(st.partyStyle))
                            Box(Modifier.weight(1f).clip(shape).background(if (sel) Color(0xFF1C1B33) else C.surface).border(1.dp, if (sel) C.violet else Color(0xFF232838), shape)
                                .clickable { ShowController.setState { val n = p.apply(it); if (p == StudioPreset.PARTY && isDirected(n.partyStyle)) n.copy(partyStyle = ro.geovila.lightstudio.core.ELEGANT) else n } }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                                Text(p.label.uppercase(), color = if (sel) C.text else C.muted, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
                    }
                }
                @Composable fun controls() {
                    if (preset != StudioPreset.RELAX && preset != StudioPreset.OFF && st.mode != Mode.LOUNGE) {
                        SectionTitle("Culori")
                        PaletteRow(if (st.mode == Mode.DJ) st.djPalette else st.partyPalette) { v -> ShowController.setState { if (it.mode == Mode.DJ) it.copy(djPalette = v) else it.copy(partyPalette = v) } }
                    }
                    FavouritesRow { fav = true }
                    FunButton(onOpen = onFun)
                    if (preset == StudioPreset.MANUAL) ManualConsole(headProfile)
                    SectionTitle("Avansat")
                    Expandable("Reglajele atmosferei", "Intensitate, dinamică, reactivitate, complexitate", open == "atm", { toggle("atm") }) { AtmosphereControls() }
                    Expandable("Coregrafie", when (st.choreo) { "auto" -> "Aleasă automat"; "off" -> "Fără"; else -> Choreo.byId(st.choreo)?.label ?: "" }, open == "cho", { toggle("cho") }) { ChoreoPicker() }
                    Expandable("Show Builder", if (cfg.userShows.isEmpty()) "Compune propriul spectacol" else cfg.userShows.joinToString(", ") { it.name }, open == "show", { toggle("show") }) { ShowBuilder() }
                    Expandable("Muzică", if (st.noMusic) "Fără muzică · ${st.virtualBpm.toInt()} BPM" else if (st.source == "phone") "Din telefon" else "Din cameră", open == "mus", { toggle("mus") }) { MusicSource(); MusicMemoryControls() }
                    Expandable("Proiectoare", if (st.headsEnabled) "Pornite" else "Oprite", open == "heads", { toggle("heads") }) {
                        val dark = st.mode == Mode.CHALET && !cfg.safety.movingHeadsInChalet
                        if (st.headFx != "auto") {
                            Hint("Acum fac efectul ales pe pagina Heads: ${ro.geovila.lightstudio.core.HeadFxLib.byId(st.headFx).label}.")
                            BigButton("Urmează petrecerea", Modifier.fillMaxWidth(), height = 44.dp) { ShowController.setState { it.copy(headFx = "auto") } }
                        }
                        ToggleRow("Proiectoare pornite", if (dark) "În Relax stau stinse" else "Oprit = doar peretele LED", st.headsEnabled) { v -> ShowController.setState { it.copy(headsEnabled = v) } }
                        LabeledSlider("Intensitate generală", st.master, 0.05f..1f, "${(st.master * 100).toInt()}%") { v -> ShowController.setState { it.copy(master = v) } }
                        when {
                            !cfg.dmxNode.enabled -> Hint("Convertorul DMX nu este activat încă (Setări → Rețea): proiectoarele se văd doar aici, în simulare.")
                            headsSim -> Hint("Proiectoare de probă (simulare): se văd aici, dar nu se trimite nimic către aparate.")
                            !headsReady -> Hint("Proiectoarele nu au încă tabelul de canale DMX (Setări → Proiectoare). Până atunci se văd doar în simulare.", warn = true)
                        }
                        Connectivity(headsSet, headsReady, headsSim)
                    }
                    Spacer(Modifier.height(6.dp))
                }

                if (wide) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { stage(); moods() }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { controls() }
                } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    stage(); moods(); controls()
                }

                QuickFxRow()
                // ---- transport: start / stop, the blackout, a favourite and the sleep timer, always one tap away
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status.live) {
                        BigButton("Stop", Modifier.weight(1f), color = C.surface2, height = 48.dp) { ShowController.requestStop(ctx) }
                        BigButton(if (st.blackout) "Aprinde" else "Blackout", Modifier.weight(1.3f), color = if (st.blackout) C.violet else Color(0xFF3A1D28), height = 48.dp) { ShowController.blackout(!st.blackout) }
                    } else BigButton(if (other != null) "Preia luminile" else "Start", Modifier.weight(1f), color = C.violet, height = 48.dp) { starter.start() }
                    BigButton("♥", Modifier.width(52.dp), color = C.surface, height = 48.dp) { fav = true }
                    BigButton(if (left >= 0) "$left′" else "☾", Modifier.width(52.dp), color = if (left >= 0) Color(0xFF1C1B33) else C.surface, height = 48.dp) { sleep = true }
                }
            }
        }
    }
    if (fav) FavouriteDialog { fav = false }
    if (sleep) SleepDialog { sleep = false }
}

/** Styles that have their own card or list (the intelligent modes and the shows made by hand). */
private fun isDirected(style: String) = Moods.byId(style) != null || style.startsWith(UserShow.PREFIX)

/** Who answers: the phone's Wi-Fi, the LED controller, the DMX node – or nothing yet, because this is the simulator. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Connectivity(headsSet: Boolean, headsReady: Boolean, headsSim: Boolean) {
    val status by ShowController.status.collectAsState()
    val cfg by ShowController.config.collectAsState()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!status.live) StatusDot("Simulare", C.muted)
        else {
            StatusDot(if (status.wifi) "Wi-Fi" else "Fără Wi-Fi", if (status.wifi) C.ok else C.danger)
            if (cfg.ledNode.enabled) StatusDot("Panouri LED", if (status.ledOnline) C.ok else C.warn)
        }
        when {
            !headsSet || headsSim -> StatusDot("Proiectoare: doar simulare", C.muted)
            !headsReady -> StatusDot("Proiectoare: lipsește tabelul DMX", C.warn)
            status.live -> StatusDot("Convertor DMX", if (status.dmxOnline) C.ok else C.warn)
            else -> StatusDot("${cfg.fixtures.count { it.enabled }} proiectoare", C.muted)
        }
    }
}

/** The palettes as coloured strips to tap – the same list for the wall and for the heads. */
@Composable
fun PaletteRow(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Swatch("Automat", listOf(Color(0xFF2A2F42), Color(0xFF4A5068), Color(0xFF2A2F42)), selected == "auto") { onSelect("auto") }
        // the premium palettes first
        for (p in Palette.PREMIUM.map { Palette.byId(it) } + Palette.ALL.filter { it.id !in Palette.PREMIUM }) {
            val cols = p.stopsRgb.map { rgbColor(it) }.let { if (it.size < 2) it + it else it }
            Swatch(p.name, cols, selected == p.id) { onSelect(p.id) }
        }
    }
}

@Composable
internal fun Swatch(name: String, colors: List<Color>, selected: Boolean, wide: androidx.compose.ui.unit.Dp = 66.dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    Column(Modifier.width(wide).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(30.dp).clip(shape).background(Brush.horizontalGradient(colors))
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else C.border, shape))
        Text(name, color = if (selected) C.text else C.muted, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val RING_COLORS = listOf(0xFF0000 to "Roșu", 0xFF7A00 to "Portocaliu", 0xFFD000 to "Galben", 0x00FF30 to "Verde", 0x00E0FF to "Cyan", 0x2040FF to "Albastru", 0xFF00C0 to "Magenta", 0xFFFFFF to "Alb")

/**
 * The hand console: every head on its own or all together – where it points, how bright, colour, gobo, prism,
 * focus and the LED ring – and the looks saved from it. Only what the fixture's DMX profile really has is shown.
 */
@Composable
fun ManualConsole(prof: FixtureProfile?) {
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val n = cfg.fixtures.size
    val sel = if (st.manualSel in 0 until n) st.manualSel else -1
    val m = st.manual.getOrNull(if (sel >= 0) sel else 0) ?: HeadManual()
    val fx = cfg.fixtures.getOrNull(if (sel >= 0) sel else 0)
    if (n > 1) SegmentRow(listOf(-1 to "Toate") + cfg.fixtures.mapIndexed { i, f -> i to f.name.removePrefix("Moving Head ").replaceFirstChar { it.uppercase() } }, sel) { v ->
        ShowController.setState { it.copy(manualSel = v) } }
    Panel("Mișcare") {
        ButtonGrid(MhProgram.entries.map { it to it.label }, st.djProgram) { v -> ShowController.setState { it.copy(djProgram = v, headFx = "auto") } }
        ToggleRow("Mișcare în oglindă", "Oprit = toate capetele în aceeași direcție", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
        if (st.djProgram == MhProgram.MANUAL) {
            XyPad(m.x, m.y) { x, y -> ShowController.editManual { it.copy(x = x, y = y) } }
            if (fx != null && fx.positions.isNotEmpty()) {
                Text("Poziții salvate", color = C.muted, fontSize = 12.sp)
                ChipGroup(fx.positions.map { it to it.name }, fx.positions.firstOrNull { kotlin.math.abs(it.x - m.x) < 0.02f && kotlin.math.abs(it.y - m.y) < 0.02f }) { p ->
                    ShowController.editManual { it.copy(x = p.x, y = p.y) } }
            }
            if (prof != null && prof.speed > 0) LabeledSlider("Viteza mișcării", m.speed, 0f..1f, "${(m.speed * 100).toInt()}%") { v -> ShowController.editManual { it.copy(speed = v) } }
        }
    }
    Panel("Lumină") {
        LabeledSlider("Intensitate", m.dimmer, 0f..1f, "${(m.dimmer * 100).toInt()}%") { v -> ShowController.editManual { it.copy(dimmer = v) } }
        if (prof != null && prof.focus > 0) LabeledSlider("Focus", m.focus ?: fx?.focus ?: 0.5f, 0f..1f, "${((m.focus ?: fx?.focus ?: 0.5f) * 100).toInt()}%") { v -> ShowController.editManual { it.copy(focus = v) } }
        if (prof != null && prof.colors.isNotEmpty()) {
            Text("Culoare", color = C.muted, fontSize = 12.sp)
            ChipGroup(listOf<Pair<Int?, String>>(null to "Auto") + prof.colors.filter { !it.name.startsWith(SOLORAY_COLOR_PREFIX) }.distinctBy { it.rgb }.map { it.rgb as Int? to it.name }, m.color, colors = { it?.let(::rgbColor) }) { v -> ShowController.editManual { it.copy(color = v) } }
        }
        if (prof != null && prof.gobos.isNotEmpty()) {
            Text("Gobo", color = C.muted, fontSize = 12.sp)
            ChipGroup(listOf<Pair<Int?, String>>(null to "Auto") + prof.gobos.mapIndexed { i, g -> i as Int? to g.name }, m.gobo) { v -> ShowController.editManual { it.copy(gobo = v) } }
        }
        if (prof != null && prof.prisms.size > 1) {
            Text("Prismă", color = C.muted, fontSize = 12.sp)
            ChipGroup(listOf<Pair<Int?, String>>(null to "Auto") + prof.prisms.mapIndexed { i, g -> i as Int? to g.name }, m.prism) { v -> ShowController.editManual { it.copy(prism = v) } }
        }
        if (prof != null && (prof.rings.size > 1 || prof.ringR > 0 || prof.ringG > 0 || prof.ringB > 0)) {
            Text("Inel LED", color = C.muted, fontSize = 12.sp)
            val choices = if (prof.rings.size > 1) prof.rings.drop(1).map { it.rgb to it.name } else RING_COLORS
            ChipGroup(listOf<Pair<Int?, String>>(null to "Auto", 0 as Int? to "Stins") + choices.map { it.first as Int? to it.second }, m.ring,
                colors = { v -> v?.takeIf { it != 0 }?.let(::rgbColor) }) { v -> ShowController.editManual { it.copy(ring = v) } }
        }
        BigButton(if (m.dimmer > 0f) "🌑  Stinge ${if (sel < 0) "proiectoarele" else "proiectorul"}" else "💡  Aprinde", Modifier.fillMaxWidth(), height = 44.dp) {
            ShowController.editManual { it.copy(dimmer = if (it.dimmer > 0f) 0f else 1f) } }
        if (prof == null || !prof.ready) Hint("Culoarea, gobo-ul, prisma și inelul apar aici după ce tabelul DMX al proiectorului este completat în Setări.")
    }
    SavedScenes()
}

/** Looks saved from the manual console: the LED effect, the colours and everything the heads were doing. */
@Composable
private fun SavedScenes() {
    val cfg by ShowController.config.collectAsState()
    var name by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    Panel("Scene salvate") {
        if (cfg.userScenes.isEmpty()) Hint("Potrivește luminile cum îți place, apoi salvează-le aici ca să le regăsești dintr-o atingere.")
        else ChipGroup(cfg.userScenes.map { it.name to it.name }, last.takeIf { l -> cfg.userScenes.any { it.name == l } }) { v ->
            cfg.userScenes.firstOrNull { it.name == v }?.let { ShowController.applyScene(it); last = v } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextInput("Nume scenă", name, Modifier.weight(1f)) { name = it.take(24) }
            BigButton("💾 Salvează", Modifier.width(128.dp), height = 50.dp) { val nm = name.trim().ifEmpty { "Scena ${cfg.userScenes.size + 1}" }; ShowController.saveScene(nm); last = nm; name = "" }
        }
        if (cfg.userScenes.any { it.name == last }) BigButton("Șterge «$last»", Modifier.fillMaxWidth(), height = 42.dp) { ShowController.deleteScene(last); last = "" }
        if (cfg.userScenes.size >= MAX_USER_SCENES) Hint("Sunt salvate $MAX_USER_SCENES scene: următoarea o înlocuiește pe cea mai veche.")
    }
}
