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
import ro.geovila.lightstudio.core.FixtureProfile
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.MAX_USER_SCENES
import ro.geovila.lightstudio.core.SOLORAY_COLOR_PREFIX
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.StudioPreset

/** START from any page: asks for what the show needs (microphone, notifications, the phone's sound), then starts the service. */
class Starter(val start: () -> Unit, val launchService: () -> Unit)

@Composable
fun rememberStarter(): Starter {
    val ctx = LocalContext.current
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
    fun start() {
        val wanted = buildList {
            if (ShowController.state.value.needsMusic) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.NEARBY_WIFI_DEVICES) }
        }.filter { !granted(it) }
        if (wanted.isEmpty()) launchService() else permLauncher.launch(wanted.toTypedArray())
    }
    return Starter(::start, ::launchService)
}

/**
 * Party Studio: the whole living-room light system on one page – the LED wall and the moving heads driven by the
 * same show engine. Six big cards pick what happens (Relax, Lounge, Party, Disco, Manual, Off); under them the
 * general intensity, the speed, the colours and, in Manual, every function of every head. Nothing technical lives
 * here: addresses, channels and limits are in Settings, behind the owner's PIN.
 */
@Composable
fun PartyStudioScreen() {
    val ctx = LocalContext.current
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val other by ShowController.otherController.collectAsState()
    val frameS = ShowController.frame.collectAsState()
    val info by remember { derivedStateOf { LiveText.of(frameS.value) } }
    val starter = rememberStarter()
    val preset = StudioPreset.of(st)
    val headProfile = cfg.fixtures.firstNotNullOfOrNull { fx -> cfg.profile(fx.profileId)?.takeIf { it.kind == "head" } }
    val headsSet = cfg.dmxNode.enabled && cfg.fixtures.isNotEmpty()
    val headsReady = cfg.fixtures.any { cfg.profile(it.profileId)?.let { p -> p.ready && !p.simulated } == true }
    val headsSim = cfg.fixtures.isNotEmpty() && cfg.fixtures.all { cfg.profile(it.profileId)?.simulated == true }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullW = maxWidth
        val wide = fullW >= 600.dp          // a tablet: the stage and the cards on the left, the controls on the right
        Column(Modifier.fillMaxSize()) {
            Hero(wallHeight = if (wide) fullW / 4f else 104.dp, logo = 1f)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val (dot, line) = when {
                    status.testing -> C.warn to "Test în curs (din Setări)"
                    !status.live && other != null -> C.warn to "Luminile sunt controlate de pe $other"
                    !status.live -> C.muted to "Simulare · apasă START PARTY"
                    st.blackout -> C.muted to "Totul stins · alege un mod"
                    !status.wifi -> C.warn to "Fără Wi-Fi · aștept reconectarea"
                    cfg.ledNode.enabled && !status.ledOnline -> C.warn to "Controlerul LED nu răspunde · îl caut"
                    status.ledBack -> C.ok to "Controlerul LED a revenit · luminile se reaprind"
                    headsSet && headsReady && !status.dmxOnline && status.dmxSeenS < 0f -> C.ok to "Merge · convertorul DMX nu a confirmat încă"
                    headsSet && headsReady && !status.dmxOnline -> C.warn to "Merge · convertorul DMX nu mai răspunde"
                    else -> C.ok to (if (info.name.isNotEmpty()) info.name else "Merge")
                }
                StatusCard("Party Studio · ${preset.label}", line, dot, lead = {
                    if (info.bpm.isNotEmpty() && !st.blackout) BigValue(info.bpm.removeSuffix(" BPM"), "BPM") else Text(preset.emoji, fontSize = 26.sp)
                })

                @Composable fun stage() {
                    RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side }, height = if (wide) 150.dp else 92.dp)
                    RhythmView({ frameS.value })
                    Connectivity(headsSet, headsReady, headsSim)
                }
                @Composable fun cards(columns: Int) {
                    for (row in StudioPreset.entries.chunked(columns)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in row) PresetCard(p, p == preset, Modifier.weight(1f).fillMaxHeight()) { ShowController.setState { p.apply(it) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                @Composable fun controls() {
                    Panel("Reglaje") {
                        LabeledSlider("Intensitate generală", st.master, 0.05f..1f, "${(st.master * 100).toInt()}%") { v -> ShowController.setState { it.copy(master = v) } }
                        LabeledSlider("Viteza efectelor", st.speed, 0.2f..2.5f, "%.1f×".format(st.speed)) { v -> ShowController.setState { it.copy(speed = v) } }
                    }
                    if (preset == StudioPreset.PARTY || preset == StudioPreset.DISCO || preset == StudioPreset.MANUAL) Panel("Culori") {
                        val sel = if (preset == StudioPreset.MANUAL) st.djPalette else st.partyPalette
                        PaletteRow(sel) { v -> ShowController.setState { if (it.mode == Mode.DJ) it.copy(djPalette = v) else it.copy(partyPalette = v) } }
                        Hint("Panourile LED și proiectoarele iau culorile din aceeași paletă.")
                    }
                    Panel("Proiectoare") {
                        val dark = st.mode == Mode.CHALET && !cfg.safety.movingHeadsInChalet
                        ToggleRow("Proiectoare pornite", if (dark) "În Relax stau stinse" else "Oprit = doar peretele LED", st.headsEnabled) { v -> ShowController.setState { it.copy(headsEnabled = v) } }
                        LabeledSlider("Putere proiectoare", st.headsLevel, 0f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
                        when {
                            !cfg.dmxNode.enabled -> Hint("Convertorul DMX nu este activat încă (Setări → Rețea): proiectoarele se văd doar aici, în simulare.")
                            headsSim -> Hint("Proiectoare de probă (simulare): se văd aici, dar nu se trimite nimic către aparate.")
                            !headsReady -> Hint("Proiectoarele nu au încă tabelul de canale DMX (Setări → Proiectoare). Până atunci se văd doar în simulare.", warn = true)
                        }
                    }
                    if (preset == StudioPreset.MANUAL) ManualConsole(headProfile)
                    else Panel {
                        Text(when (preset) {
                            StudioPreset.RELAX -> "Lumină caldă pe panouri. Proiectoarele stau stinse."
                            StudioPreset.LOUNGE -> "Mișcări lente, intensitate mică (15–30%), modele gobo pe pereți și pe tavan."
                            StudioPreset.PARTY -> "Panourile și proiectoarele urmează aceeași muzică: mișcări în oglindă sau complementare, culori comune, gobo și prismă schimbate când se schimbă piesa."
                            StudioPreset.DISCO -> "Mai rapid: figuri pe ritm, prismă și gobo mai des. Fără sărituri la întâmplare."
                            else -> "Toate luminile sunt stinse prin DMX. Echipamentele rămân alimentate și pornesc imediat la alt mod."
                        }, color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
                        if (preset == StudioPreset.LOUNGE || preset == StudioPreset.PARTY) Hint("Scenele și stilurile se aleg în pagina Lumini.")
                    }
                    Spacer(Modifier.height(6.dp))
                }

                if (wide) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { stage(); cards(2) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { controls() }
                } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    stage(); cards(3); controls()
                }

                // ---- transport: one big button, and the blackout always one tap away
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (status.live) {
                        BigButton("■  STOP PARTY", Modifier.weight(1f), color = C.surface2, height = 48.dp) { ShowController.requestStop(ctx) }
                        BigButton(if (st.blackout) "💡  APRINDE" else "🌑  BLACKOUT", Modifier.weight(1f), color = if (st.blackout) C.surface2 else C.danger, height = 48.dp) { ShowController.blackout(!st.blackout) }
                    } else BigButton(if (other != null) "▶  PREIA LUMINILE" else "▶  START PARTY", Modifier.weight(1f), brush = C.accent, height = 52.dp) { starter.start() }
                }
            }
        }
    }
}

/** One of the six big cards. */
@Composable
private fun PresetCard(p: StudioPreset, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val off = p == StudioPreset.OFF
    Column(modifier.heightIn(min = 86.dp).clip(shape)
        .then(if (selected) Modifier.background(if (off) Brush.linearGradient(listOf(Color(0xFF3A2030), Color(0xFF1B1622))) else C.accent)
            else Modifier.background(Brush.verticalGradient(listOf(Color(0xFF181C2C), Color(0xFF10131E)))).border(1.dp, C.border, shape))
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(p.emoji, fontSize = 26.sp, maxLines = 1)
        Text(p.label.uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, letterSpacing = 1.sp, maxLines = 1, softWrap = false)
        Text(p.hint, color = if (selected) Color.White.copy(alpha = 0.85f) else C.muted, fontSize = 9.5.sp, lineHeight = 12.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** The rhythm of the music: four lamps counting the beats of a bar, and the spectrum next to them. */
@Composable
fun RhythmView(frameOf: () -> UiFrame, modifier: Modifier = Modifier, height: Dp = 30.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val f = frameOf()
        val h = size.height
        val r = h * 0.34f
        val counting = f.bpm > 0f && !f.silent
        for (k in 0 until 4) {
            val c = Offset(h * (0.5f + k * 0.95f), h / 2f)
            drawCircle(C.surface2, r, c)
            if (counting && f.beatCount % 4 == k) drawCircle(if (k == 0) C.pink else C.cyan, r, c, alpha = (1f - 0.75f * f.beatPhase).coerceIn(0.25f, 1f))
            drawCircle(C.border, r, c, style = Stroke(1.dp.toPx()))
        }
        val x0 = h * 4.1f
        val n = f.bands.size.coerceAtLeast(1)
        val bw = (size.width - x0) / n
        for (i in 0 until f.bands.size) {
            val v = f.bands[i].coerceIn(0f, 1f)
            drawRoundRect(Brush.verticalGradient(listOf(C.pink, C.cyan, C.violet)), Offset(x0 + i * bw + 1.5f, h * (1f - v)), Size((bw - 3f).coerceAtLeast(1f), h * v), CornerRadius(3f))
        }
    }
}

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
        Swatch("Automat", listOf(C.violet, C.pink, C.cyan), selected == "auto") { onSelect("auto") }
        for (p in Palette.ALL) {
            val cols = p.stopsRgb.map { rgbColor(it) }.let { if (it.size < 2) it + it else it }
            Swatch(p.name, cols, selected == p.id) { onSelect(p.id) }
        }
    }
}

@Composable
private fun Swatch(name: String, colors: List<Color>, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    Column(Modifier.width(66.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(34.dp).clip(shape).background(Brush.horizontalGradient(colors))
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
        ButtonGrid(MhProgram.entries.map { it to it.label }, st.djProgram) { v -> ShowController.setState { it.copy(djProgram = v) } }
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
