package ro.geovila.lightstudio.ui

import android.Manifest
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    var screen by rememberSaveable { mutableStateOf("console") }
    val admin by ShowController.adminUnlocked.collectAsState()
    fun leaveSetup() { ShowController.setTest(null); ShowController.dmxOverride = null; screen = "console" }
    BackHandler(screen != "console") { if (screen == "calib") { ShowController.setTest(null); screen = "setup" } else leaveSetup() }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D0B1A), C.bg, C.bg))).systemBarsPadding()) {
        when {
            screen == "setup" && admin -> SetupScreen(onBack = { leaveSetup() }, onCalibrate = { screen = "calib" })
            screen == "calib" && admin -> CalibrationScreen(onDone = { ShowController.setTest(null); screen = "setup" })
            screen == "fire" -> FireplaceScreen(onBack = { screen = "console" })
            else -> ConsoleScreen(onSetup = { screen = "setup" }, onFireplace = { screen = "fire" })
        }
    }
}

private val MODE_EMOJI = mapOf(Mode.CHALET to "🏠", Mode.LOUNGE to "🌙", Mode.PARTY to "🎉", Mode.DJ to "🎛️")
private val STYLE_EMOJI = mapOf("club" to "🎧", "festival" to "🎪", "techno" to "⚡", "chill" to "🌴", "elegant" to "🥂", "retro" to "📻")
private val WARM_PRESETS = listOf(Triple(2000f, "🕯️", "Lumânare"), Triple(2700f, "🔥", "Cald"), Triple(3300f, "🌤️", "Neutru"), Triple(4300f, "☀️", "Zi"))

@Composable
fun ConsoleScreen(onSetup: () -> Unit, onFireplace: () -> Unit = {}) {
    val ctx = LocalContext.current
    val frame by ShowController.frame.collectAsState()
    val st by ShowController.state.collectAsState()
    val status by ShowController.status.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val admin by ShowController.adminUnlocked.collectAsState()
    val fire by Fireplace.state.collectAsState()
    var pinDialog by remember { mutableStateOf(false) }
    var strobeDialog by remember { mutableStateOf(false) }

    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ShowController.requestStart(ctx) }
    // the microphone is asked for only when a mode that listens to music is used; once granted the running
    // service is started again so that Android lets it record with the screen off
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok && ShowController.live) ShowController.requestStart(ctx) }
    fun start() {
        val wanted = buildList {
            if (st.needsMusic) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.NEARBY_WIFI_DEVICES) }
        }.filter { !granted(it) }
        if (wanted.isEmpty()) ShowController.requestStart(ctx) else permLauncher.launch(wanted.toTypedArray())
    }
    val micMissing = status.live && st.needsMusic && status.mic == "fără permisiune"
    LaunchedEffect(status.live, st.needsMusic) {
        if (status.live && st.needsMusic && !granted(Manifest.permission.RECORD_AUDIO)) micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("GeoVila", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("LIGHT STUDIO", color = C.cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp)
            }
            if (cfg.fireplace.enabled && (admin || cfg.fireplace.guests)) { Chip(if (admin) "🔥" else "🔥 Șemineu", fire.on == true) { onFireplace() }; Spacer(Modifier.width(8.dp)) }
            if (admin) Chip("⚙ Setări", false) { onSetup() }
            Spacer(Modifier.width(8.dp))
            Chip(if (admin) "🔓 Admin" else "🔒", admin) { if (admin) ShowController.lockAdmin() else pinDialog = true }
        }
        // ---- one plain sentence about what is happening (guests); technical dots only for the administrator
        val bpmText = if (frame.bpm > 0 && !frame.silent) "${frame.bpm.toInt()} BPM" else ""
        val (dot, msg) = when {
            status.testing -> C.warn to "Test în curs (din Setări)"
            !status.live -> C.muted to "Previzualizare · apasă PORNEȘTE ca să aprinzi luminile"
            st.blackout -> C.muted to "Luminile sunt stinse · apasă APRINDE"
            !status.wifi -> C.warn to "Fără Wi-Fi · aștept reconectarea"
            micMissing -> C.warn to "Microfonul nu este permis"
            cfg.ledNode.enabled && !status.ledOnline -> C.warn to "Trimit către lumini · controlerul încă nu a răspuns"
            st.needsMusic && frame.silent -> C.ok to "Luminile merg · aștept muzica…"
            st.needsMusic -> C.ok to "Luminile merg · ascult muzica" + (if (bpmText.isEmpty()) "" else " · $bpmText")
            else -> C.ok to "Luminile merg · fără muzică"
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(8.dp))
            Text(msg, color = C.text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
        }
        if (admin) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusDot("LED", if (!status.live) C.muted else if (status.ledOnline) C.ok else C.warn)
            if (cfg.dmxNode.enabled) StatusDot("DMX", if (!status.live) C.muted else if (status.dmxOnline) C.ok else C.warn)
            StatusDot(bpmText.ifEmpty { "-- BPM" }, if (frame.silent) C.muted else C.pink)
            StatusDot("${frame.powerW.toInt()} W", C.muted)
            StatusDot("${status.fps.toInt()} fps", C.muted)
        }
        WallView(frame, fire = fireDrawLevel(cfg.fireplace.enabled, fire))
        if (cfg.dmxNode.enabled && cfg.fixtures.isNotEmpty() && (st.mode != Mode.CHALET || cfg.safety.movingHeadsInChalet)) RoomView(frame, cfg.headsWall, cfg.fixtures.map { it.side })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(frame.effect.ifEmpty { "—" }, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.width(10.dp))
            val sub = listOfNotNull(frame.style.ifEmpty { null }, if (admin) frame.section.ifEmpty { null } else null,
                if (admin && cfg.dmxNode.enabled && st.mode != Mode.CHALET) frame.program else null,
                if (frame.standby) "aștept muzica" else null, if (frame.limited) "protecție anti-flash" else null).joinToString(" · ")
            Text(sub, color = C.muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
        }
        if (st.mode == Mode.PARTY || st.mode == Mode.DJ) SpectrumView(frame)

        // ---- modes
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in Mode.entries) {
                if (m == Mode.DJ && !admin) continue
                val sel = st.mode == m
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(if (sel) Modifier.background(C.accent) else Modifier.background(C.surface).border(1.dp, C.border, RoundedCornerShape(16.dp)))
                    .clickable { ShowController.setState { it.copy(mode = m, blackout = false) } }.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${MODE_EMOJI[m]} ${m.label}", color = if (sel) Color.White else C.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
                    Text(m.hint, color = if (sel) Color.White.copy(alpha = 0.85f) else C.muted, fontSize = 9.5.sp, maxLines = 1)
                }
            }
        }

        // ---- controls of the current mode
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                }
                Mode.LOUNGE -> Panel("Alege o scenă · merg fără muzică") {
                    TileGrid(listOf(Triple("auto", "🔄", "Automat")) + Scenes.ALL.map { Triple(it.id, it.emoji, it.name) }, if (Scenes.byId(st.loungeScene) == null) "auto" else st.loungeScene) { v ->
                        ShowController.setState { it.copy(loungeScene = v) } }
                }
                Mode.PARTY -> {
                    Panel("Alege stilul") {
                        TileGrid(listOf(Triple("auto", "✨", "Auto DJ")) + Party.STYLES.map { Triple(it.id, STYLE_EMOJI[it.id] ?: "🎵", it.name) }, st.partyStyle) { v -> ShowController.setState { it.copy(partyStyle = v) } }
                        MusicSource()
                    }
                    if (admin) Panel("Reglaje") {
                        LabeledSlider("Intensitate efecte", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
                        if (!st.noMusic) LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
                        ToggleRow("Simetrie stânga / dreapta", "Profilele 1–6 și 7–12 se oglindesc față de șemineu", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
                    }
                }
                Mode.DJ -> DjPanel(onStrobe = { strobeDialog = true })
            }
            Panel {
                LabeledSlider("Luminozitate", st.brightness, 0.05f..1f, "${(st.brightness * 100).toInt()}%") { v -> ShowController.setState { it.copy(brightness = v) } }
                if (cfg.dmxNode.enabled && (admin || st.mode != Mode.CHALET))
                    LabeledSlider("Proiectoare", st.headsLevel, 0f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
            }
            if (admin && cfg.safety.strobeAllowed && st.mode == Mode.PARTY) Panel {
                ToggleRow("Stroboscop", "Dezactivat implicit", st.strobe, warn = true) { v -> if (v) strobeDialog = true else ShowController.setState { it.copy(strobe = false) } }
            }
            if (status.live && status.error.isNotEmpty()) Text(status.error, color = C.warn, fontSize = 12.sp)
            if (status.live && !status.wifi) Text("Wi-Fi deconectat – aștept reconectarea. Luminile păstrează ultima stare până revine legătura.", color = C.warn, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
        }

        // ---- transport: always visible
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (status.live) {
                BigButton("■  OPREȘTE", Modifier.weight(1f), color = C.surface2, height = 60.dp) { ShowController.requestStop(ctx) }
                BigButton(if (st.blackout) "💡  APRINDE" else "STINGE TOT", Modifier.weight(1f), color = if (st.blackout) C.surface2 else C.danger, height = 60.dp) { ShowController.blackout(!st.blackout) }
            } else BigButton("▶  PORNEȘTE LUMINILE", Modifier.weight(1f), brush = C.accentCool, height = 60.dp) { start() }
        }
    }

    if (pinDialog) PinDialog(onClose = { pinDialog = false })
    if (strobeDialog) AlertDialog(onDismissRequest = { strobeDialog = false }, containerColor = C.surface,
        title = { Text("⚠ Stroboscop", color = C.warn) }, text = { Text(STROBE_WARNING, color = C.text) },
        confirmButton = { TextButton({ ShowController.setState { it.copy(strobe = true) }; strobeDialog = false }) { Text("Activez", color = C.warn) } },
        dismissButton = { TextButton({ strobeDialog = false }) { Text("Nu") } })
}

/** Music from the room (microphone) or the app's own tempo – so a show also runs in a silent room. */
@Composable
fun MusicSource() {
    val st by ShowController.state.collectAsState()
    val status by ShowController.status.collectAsState()
    ToggleRow("Fără muzică", "Show pe ritmul aplicației, fără microfon", st.noMusic) { v -> ShowController.setState { it.copy(noMusic = v) } }
    if (st.noMusic) LabeledSlider("Ritm", st.virtualBpm, 60f..160f, "${st.virtualBpm.toInt()} BPM") { v -> ShowController.setState { it.copy(virtualBpm = v) } }
    else if (!status.live) Text("După PORNEȘTE aplicația ascultă muzica din cameră prin microfon. Sunetul este analizat doar pe telefon și nu se înregistrează.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
}

@Composable
fun PinDialog(onClose: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.surface, title = { Text("Mod administrator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (ShowController.pinIsDefault) "PIN implicit: 1234 (schimbă-l din Setări → Siguranță)." else "Introdu PIN-ul de administrator.", color = C.muted, fontSize = 13.sp)
                TextInput("PIN", pin, Modifier.fillMaxWidth(), number = true) { pin = it.filter(Char::isDigit).take(8); err = false }
                if (err) Text("PIN greșit", color = C.danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({ if (ShowController.checkPin(pin)) onClose() else err = true }) { Text("Deblochează") } },
        dismissButton = { TextButton(onClose) { Text("Renunță") } })
}

/** Manual console: LED effect and palette, moving-head program, colour, gobo and position. */
@Composable
fun DjPanel(onStrobe: () -> Unit) {
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val prof = cfg.fixtures.firstOrNull()?.let { cfg.profile(it.profileId) }
    Panel("Efect LED") {
        for ((cat, title) in listOf("winamp" to "Winamp", "music" to "Pe muzică", "special" to "Speciale", "ambient" to "Scene liniștite")) {
            Text(title, color = C.cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            ChipGroup(Effects.ALL.filter { it.category == cat && (!it.strobe || cfg.safety.strobeAllowed) }.map { it.id to it.name }, st.djEffect) { v -> ShowController.setState { it.copy(djEffect = v) } }
        }
    }
    Panel("Paletă") {
        ChipGroup(listOf("auto" to "Auto") + Palette.ALL.map { it.id to it.name }, st.djPalette,
            colors = { id -> Palette.ALL.firstOrNull { it.id == id }?.let { rgbColor(it.stopsRgb[it.stopsRgb.size / 2]) } }) { v -> ShowController.setState { it.copy(djPalette = v) } }
    }
    Panel("Reglaje") {
        LabeledSlider("Intensitate", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
        LabeledSlider("Viteză", st.speed, 0.2f..2.5f, "%.1f×".format(st.speed)) { v -> ShowController.setState { it.copy(speed = v) } }
        MusicSource()
        if (!st.noMusic) LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
    }
    if (cfg.dmxNode.enabled) {
        Panel("Proiectoare · mișcare") {
            ChipGroup(MhProgram.entries.map { it to it.label }, st.djProgram) { v -> ShowController.setState { it.copy(djProgram = v) } }
            ToggleRow("Mișcare simetrică", "Oprit = ambele capete se mișcă în aceeași direcție", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
            if (st.djProgram == MhProgram.MANUAL) XyPad(st.djPanX, st.djPanY) { x, y -> ShowController.setState { it.copy(djPanX = x, djPanY = y) } }
        }
        if (prof != null) Panel("Proiectoare · culoare și gobo") {
            ChipGroup(listOf<Pair<Int?, String>>(null to "Auto") + prof.colors.map { it.rgb as Int? to it.name }, st.djHeadColor, colors = { it?.let(::rgbColor) }) { v -> ShowController.setState { it.copy(djHeadColor = v) } }
            ChipGroup(listOf<Pair<Int?, String>>(null to "Gobo auto") + prof.gobos.mapIndexed { i, g -> i as Int? to g.name }, st.djGobo) { v -> ShowController.setState { it.copy(djGobo = v) } }
        }
    }
    if (cfg.safety.strobeAllowed) Panel {
        ToggleRow("Stroboscop", "Dezactivat implicit", st.strobe, warn = true) { v -> if (v) onStrobe() else ShowController.setState { it.copy(strobe = false) } }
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
