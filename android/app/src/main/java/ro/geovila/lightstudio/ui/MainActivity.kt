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
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.Effects
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.Party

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
            else -> ConsoleScreen(onSetup = { screen = "setup" })
        }
    }
}

@Composable
fun ConsoleScreen(onSetup: () -> Unit) {
    val ctx = LocalContext.current
    val frame by ShowController.frame.collectAsState()
    val st by ShowController.state.collectAsState()
    val status by ShowController.status.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val admin by ShowController.adminUnlocked.collectAsState()
    var pinDialog by remember { mutableStateOf(false) }
    var strobeDialog by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ShowController.requestStart(ctx) }
    fun start() {
        val wanted = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.POST_NOTIFICATIONS); add(Manifest.permission.NEARBY_WIFI_DEVICES) }
        }.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isEmpty()) ShowController.requestStart(ctx) else permLauncher.launch(wanted.toTypedArray())
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("GeoVila", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("LIGHT STUDIO", color = C.cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp)
            }
            if (admin) Chip("⚙ Setări", false) { onSetup() }
            Spacer(Modifier.width(8.dp))
            Chip(if (admin) "🔓 Admin" else "🔒", admin) { if (admin) ShowController.lockAdmin() else pinDialog = true }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusDot(if (status.live) "LIVE" else "Simulator", if (status.live) C.ok else C.muted)
            StatusDot("LED", if (!status.live) C.muted else if (status.ledOnline) C.ok else C.warn)
            if (cfg.dmxNode.enabled) StatusDot("DMX", if (!status.live) C.muted else if (status.dmxOnline) C.ok else C.warn)
            StatusDot(if (frame.bpm > 0 && !frame.silent) "${frame.bpm.toInt()} BPM" else "-- BPM", if (frame.silent) C.muted else C.pink)
            if (admin) StatusDot("${frame.powerW.toInt()} W", C.muted)
        }
        WallView(frame)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(frame.effect.ifEmpty { "—" }, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                val sub = listOfNotNull(frame.style.ifEmpty { null }, frame.section.ifEmpty { null }, if (cfg.dmxNode.enabled && st.mode != Mode.CHALET) frame.program else null,
                    if (frame.standby) "standby" else null, if (frame.limited) "protecție anti-flash" else null, if (status.testing) "TEST" else null).joinToString(" · ")
                Text(sub, color = C.muted, fontSize = 12.sp, maxLines = 1)
            }
            if (status.live && status.mic != "activ" && status.mic != "demo" && (st.mode == Mode.PARTY || st.mode == Mode.DJ))
                Text("Microfon: ${status.mic}", color = C.warn, fontSize = 12.sp)
        }
        if (st.mode == Mode.PARTY || st.mode == Mode.DJ) SpectrumView(frame)

        // ---- modes
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in Mode.entries) {
                if (m == Mode.DJ && !admin) continue
                val sel = st.mode == m
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(if (sel) Modifier.background(C.accent) else Modifier.background(C.surface).border(1.dp, C.border, RoundedCornerShape(16.dp)))
                    .clickable { ShowController.setState { it.copy(mode = m, blackout = false) } }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(m.label, color = if (sel) Color.White else C.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(m.hint, color = if (sel) Color.White.copy(alpha = 0.85f) else C.muted, fontSize = 9.5.sp, maxLines = 1)
                }
            }
        }

        // ---- controls of the current mode
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel {
                LabeledSlider("Luminozitate", st.brightness, 0.05f..1f, "${(st.brightness * 100).toInt()}%") { v -> ShowController.setState { it.copy(brightness = v) } }
                if (cfg.dmxNode.enabled && (admin || st.mode != Mode.CHALET))
                    LabeledSlider("Proiectoare", st.headsLevel, 0f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
            }
            when (st.mode) {
                Mode.CHALET -> Panel("Chalet · alb cald") {
                    LabeledSlider("Temperatură de culoare", st.warmKelvin, 1900f..4500f, "${st.warmKelvin.toInt()} K") { v -> ShowController.setState { it.copy(warmKelvin = v) } }
                }
                Mode.LOUNGE -> Panel("Lounge · scenă") {
                    ChipGroup(listOf("auto" to "Automat") + Effects.ambient.filter { it.id !in setOf("warm_white", "solid_color", "night") }.map { it.id to it.name }, st.loungeScene) { v -> ShowController.setState { it.copy(loungeScene = v) } }
                }
                Mode.PARTY -> {
                    Panel("Party · stil") {
                        ChipGroup(listOf("auto" to "✦ Auto DJ") + Party.STYLES.map { it.id to it.name }, st.partyStyle) { v -> ShowController.setState { it.copy(partyStyle = v) } }
                        if (!status.live) Text("Apasă START ca aplicația să asculte muzica prin microfon. Sunetul este analizat doar pe telefon și nu se înregistrează.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    if (admin) Panel("Reglaje") {
                        LabeledSlider("Intensitate efecte", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
                        LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
                        ToggleRow("Simetrie stânga / dreapta", "Profilele 1–6 și 7–12 se oglindesc față de șemineu", st.symmetric) { v -> ShowController.setState { it.copy(symmetric = v) } }
                    }
                }
                Mode.DJ -> DjPanel(onStrobe = { strobeDialog = true })
            }
            if (admin && cfg.safety.strobeAllowed && st.mode != Mode.DJ && st.mode != Mode.CHALET && st.mode != Mode.LOUNGE) Panel {
                ToggleRow("Stroboscop", "Dezactivat implicit", st.strobe, warn = true) { v -> if (v) strobeDialog = true else ShowController.setState { it.copy(strobe = false) } }
            }
            if (status.live && status.error.isNotEmpty()) Text(status.error, color = C.warn, fontSize = 12.sp)
            if (status.live && !status.wifi) Text("Wi-Fi deconectat – aștept reconectarea. Luminile păstrează ultima stare până revine legătura.", color = C.warn, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
        }

        // ---- transport: always visible
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (status.live) BigButton("■  STOP", Modifier.weight(1f), color = C.surface2, height = 60.dp) { ShowController.requestStop(ctx) }
            else BigButton("▶  START", Modifier.weight(1f), brush = C.accentCool, height = 60.dp) { start() }
            BigButton(if (st.blackout) "LUMINĂ" else "BLACKOUT", Modifier.weight(1f), color = if (st.blackout) C.surface2 else C.danger, height = 60.dp) { ShowController.blackout(!st.blackout) }
        }
    }

    if (pinDialog) PinDialog(onClose = { pinDialog = false })
    if (strobeDialog) AlertDialog(onDismissRequest = { strobeDialog = false }, containerColor = C.surface,
        title = { Text("⚠ Stroboscop", color = C.warn) }, text = { Text(STROBE_WARNING, color = C.text) },
        confirmButton = { TextButton({ ShowController.setState { it.copy(strobe = true) }; strobeDialog = false }) { Text("Activez", color = C.warn) } },
        dismissButton = { TextButton({ strobeDialog = false }) { Text("Nu") } })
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
        ChipGroup(Effects.music.filter { !it.strobe || cfg.safety.strobeAllowed }.map { it.id to it.name }, st.djEffect) { v -> ShowController.setState { it.copy(djEffect = v) } }
    }
    Panel("Paletă") {
        ChipGroup(listOf("auto" to "Auto") + Palette.ALL.map { it.id to it.name }, st.djPalette,
            colors = { id -> Palette.ALL.firstOrNull { it.id == id }?.let { rgbColor(it.stopsRgb[it.stopsRgb.size / 2]) } }) { v -> ShowController.setState { it.copy(djPalette = v) } }
        LabeledSlider("Intensitate", st.intensity, 0.2f..1.5f, "${(st.intensity * 100).toInt()}%") { v -> ShowController.setState { it.copy(intensity = v) } }
        LabeledSlider("Viteză", st.speed, 0.2f..2.5f, "%.1f×".format(st.speed)) { v -> ShowController.setState { it.copy(speed = v) } }
        LabeledSlider("Sensibilitate microfon", st.sensitivity, 0.3f..3f, "%.1f×".format(st.sensitivity)) { v -> ShowController.setState { it.copy(sensitivity = v) } }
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
