package ro.geovila.lightstudio.ui

import kotlin.math.roundToInt
import ro.geovila.lightstudio.Fireplace
import ro.geovila.lightstudio.core.FireLink
import ro.geovila.lightstudio.core.FireProto
import ro.geovila.lightstudio.core.FireplaceCfg
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.COLOR_ORDERS
import ro.geovila.lightstudio.core.Calibration
import ro.geovila.lightstudio.core.FixtureCfg
import ro.geovila.lightstudio.core.FixtureProfile
import ro.geovila.lightstudio.core.Mapper
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.TestPattern
import ro.geovila.lightstudio.core.configFromJson
import ro.geovila.lightstudio.core.importWindowsConfig
import ro.geovila.lightstudio.core.toJson

@Composable
private fun Header(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("←", false) { onBack() }
        Text(title, color = C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun Hint(text: String, warn: Boolean = false) = Text(text, color = if (warn) C.warn else C.muted, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
fun SetupScreen(onBack: (() -> Unit)?, onCalibrate: () -> Unit, onLock: (() -> Unit)? = null) {
    var tab by rememberSaveable { mutableStateOf("net") }
    val frameS = ShowController.frame.collectAsState()
    val status by ShowController.status.collectAsState()
    Column(Modifier.fillMaxSize()) {
    if (onBack == null) Hero()
    Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onBack != null) Header("Setări administrator", onBack)
        else StatusCard("Setări proprietar",
            when { !status.live -> "Previzualizare · luminile nu sunt pornite"; status.ledOnline -> "Controlerul LED răspunde"; else -> "Controlerul LED nu răspunde" },
            when { !status.live -> C.muted; status.ledOnline -> C.ok; else -> C.warn },
            lead = { TabIcon(Tab.SETUP, true, Modifier.size(32.dp)) },
            trailing = onLock?.let { lock -> { Chip("🔒", false) { lock() } } })
        ChipGroup(listOf("guest" to "Turiști", "net" to "Rețea", "led" to "Benzi LED", "fix" to "Proiectoare", "fire" to "Șemineu", "safe" to "Siguranță"), tab) { tab = it; ShowController.setTest(null); ShowController.dmxOverride = null }
        if (onBack != null && tab != "guest") WallView({ frameS.value })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tab) {
                "guest" -> GuestTab()
                "net" -> NetworkTab()
                "led" -> LedTab(onCalibrate)
                "fix" -> FixturesTab()
                "fire" -> FireplaceTab()
                else -> SafetyTab()
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
}

// ------------------------------------------------------------------------------------ fireplace
@Composable
private fun FireplaceTab() {
    val cfg by ShowController.config.collectAsState()
    val fs by Fireplace.state.collectAsState()
    val fp = cfg.fireplace
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Fireplace.searchAgain() }
    fun upd(f: (FireplaceCfg) -> FireplaceCfg) = ShowController.editConfig { it.copy(fireplace = f(it.fireplace)) }
    Panel("Dimplex Opti-myst Cassette 400 / 600") {
        ToggleRow("Comandă șemineul din aplicație", "Prin Bluetooth, direct din telefon", fp.enabled) { v -> upd { it.copy(enabled = v) }; if (!v) Fireplace.disconnect() }
        ToggleRow("Oaspeții pot folosi șemineul", "Butonul 🔥 apare și în modul turist", fp.guests) { v -> upd { it.copy(guests = v) } }
        Hint("Merge cu generația care are telecomandă Bluetooth cu afișaj și sunet (CAS400LNH / CAS600LNH, «Cassette 400/600 LED»). Modelele mai vechi, cu telecomandă simplă cu 3 butoane, nu au Bluetooth și nu pot fi comandate din telefon.")
    }
    Panel("Dispozitiv") {
        Text(if (fp.address.isEmpty()) "Niciun șemineu memorat încă." else "${fp.name.ifEmpty { "Opti-myst" }} · ${fp.address}", color = C.text, fontSize = 14.sp)
        if (fs.message.isNotEmpty()) Hint(fs.message, warn = fs.link == FireLink.ERROR)
        else if (fs.link == FireLink.READY) Hint("Conectat. Stare: ${if (fs.on == true) "aprins" else "stins"}, flacără ${fs.level}, sunet ${fs.volume}.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(if (fp.address.isEmpty()) "Caută șemineul" else "Caută din nou", Modifier.weight(1f), height = 46.dp, enabled = fp.enabled) {
                if (Fireplace.hasPermission()) Fireplace.searchAgain() else perm.launch(Fireplace.permissions())
            }
            BigButton("Deconectează", Modifier.weight(1f), height = 46.dp) { Fireplace.disconnect() }
        }
        Hint("Stai lângă șemineu, cu întrerupătorul lui principal pornit, și nu folosi telecomanda lui în timpul căutării.")
    }
    Panel("Cod de împerechere") {
        var txt by remember(fp.passkey) { mutableStateOf(fp.passkey) }
        TextInput("Cod (6 cifre)", txt, Modifier.fillMaxWidth(), number = true) { v -> txt = v.filter(Char::isDigit).take(6); if (FireProto.validPasskey(txt)) upd { it.copy(passkey = txt) } }
        Hint("Șemineul se împerechează cu un cod fix, pus din fabrică. Codul cunoscut este ${FireProto.DEFAULT_PASSKEY}; aplicația îl trimite singură. Dacă împerecherea eșuează mereu, unitatea ta poate avea alt cod.")
    }
}

// ------------------------------------------------------------------------------------ network
@Composable
private fun NetworkTab() {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    Panel("Stare") {
        Text(if (status.live) "Transmisie activă · ${status.ledFps.roundToInt()} cadre/s pe perete · ${status.packets} pachete · telefon ${status.localIp.ifEmpty { "?" }}" else "Transmisia este oprită (simulator). Apasă PORNEȘTE pe ecranul principal.", color = C.text, fontSize = 13.sp)
        if (status.live) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusDot(if (status.wifi) "Wi-Fi" else "Fără Wi-Fi", if (status.wifi) C.ok else C.danger)
            StatusDot(if (status.ledOnline) "Controler LED online" else "Controler LED fără răspuns", if (status.ledOnline) C.ok else C.warn)
            if (cfg.dmxNode.enabled) StatusDot(if (status.dmxOnline) "Nod DMX online" else "Nod DMX fără răspuns", if (status.dmxOnline) C.ok else C.warn)
        }
        if (status.error.isNotEmpty()) Hint(status.error, warn = true)
    }
    Panel("Controler LED · BanlanX SP801E") {
        ToggleRow("Trimite către benzile LED", checked = cfg.ledNode.enabled) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(enabled = v)) } }
        TextInput("Adresă IP", cfg.ledNode.ip, Modifier.fillMaxWidth()) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(ip = v.trim())) } }
        ToggleRow("Potrivire automată cu aplicația BanlanX", "Citește universurile fiecărui port de la controler și se adaptează singur", cfg.ledNode.autoMatch) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(autoMatch = v)) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntInput("Universuri / port", cfg.ledNode.universesPerPort, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(universesPerPort = v)) } }
            IntInput("FPS", cfg.ledNode.fps, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(fps = v)) } }
        }
        Hint("SP801E trebuie să fie în modul Art-Net (aplicația BanlanX), cu 510 canale pe univers. Controlerul aprinde un port doar după ce primește toate universurile lui, de aceea «Universuri / port» trebuie să fie egal cu «Uni Count».")
    }
    Panel("Nod Art-Net → DMX (moving head-uri)") {
        ToggleRow("Trimite către proiectoare", checked = cfg.dmxNode.enabled) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(enabled = v)) } }
        TextInput("Adresă IP convertor", cfg.dmxNode.ip, Modifier.fillMaxWidth()) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(ip = v.trim())) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntInput("Univers Art-Net", cfg.dmxNode.universe, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(universe = v)) } }
            IntInput("FPS", cfg.dmxNode.fps, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(fps = v)) } }
        }
        Hint("Universul trebuie să fie cel setat în convertor și diferit de cele ale benzilor LED (${Mapper(cfg).universes.joinToString(", ")}).")
    }
    Panel("Echipamente găsite în rețea (ArtPoll)") {
        BigButton("Caută acum", Modifier.fillMaxWidth(), enabled = status.live) { ShowController.discover() }
        if (!status.live) Hint("Căutarea funcționează după PORNEȘTE.")
        if (status.nodes.isEmpty() && status.live) Hint("Niciun răspuns încă. Unele convertoare nu răspund la ArtPoll, dar primesc date pe IP.")
        for (n in status.nodes) Text("• $n", color = C.text, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------------------------------ LED strips
@Composable
private fun LedTab(onCalibrate: () -> Unit) {
    val ctx = LocalContext.current
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    var edit by remember { mutableIntStateOf(-1) }
    var test by remember { mutableStateOf("off") }
    var scanU by remember { mutableIntStateOf(1) }
    var msg by remember { mutableStateOf("") }
    val mapper = remember(cfg) { Mapper(cfg) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            val isWindows = "\"chain_pos\"" in text || "\"controller_ip\"" in text
            ShowController.updateConfig(if (isWindows) importWindowsConfig(cfg, text) else configFromJson(text))
            msg = if (isWindows) "Maparea a fost preluată din aplicația Windows." else "Configurația a fost importată."
        } catch (e: Exception) { msg = "Fișier invalid: ${e.message}" }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(cfg.toJson().toByteArray()) }; msg = "Configurație exportată." } catch (e: Exception) { msg = "Eroare: ${e.message}" }
    }
    fun setTest(kind: String) {
        test = kind
        ShowController.setTest(when (kind) { "ports" -> TestPattern.Ports; "dir" -> TestPattern.Direction(0f); "uni" -> TestPattern.Universe(scanU); else -> null })
    }
    Panel("Calibrare") {
        BigButton("🪄  Asistent de calibrare", Modifier.fillMaxWidth(), brush = C.accent, enabled = status.live) { onCalibrate() }
        Hint(if (status.live) "Stai în fața peretelui: aplicația aprinde pe rând fiecare profil, iar tu apeși care s-a aprins și unde e capătul verde." else "Apasă întâi START pe ecranul principal – calibrarea are nevoie de transmisie.", warn = !status.live)
    }
    Panel("Teste") {
        ChipGroup(listOf("off" to "Oprit", "ports" to "Porturi (R, G, B, alb)", "dir" to "Direcție (roșu jos)", "uni" to "Un univers"), test) { setTest(it) }
        if (test == "uni") IntInput("Univers", scanU, Modifier.fillMaxWidth()) { scanU = it; ShowController.setTest(TestPattern.Universe(it)) }
        if (test == "dir") DirectionTicker()
        if (!status.live) Hint("Testele se văd pe perete doar după PORNEȘTE; în simulator apar oricum.")
    }
    Panel("Profile (${cfg.profiles.sumOf { it.pixels }} pixeli)") {
        for (p in cfg.profiles) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.surface2).clickable { edit = p.index }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                Text("Profil ${p.index + 1}", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Port ${p.port} · poz. ${p.chainPos + 1} · ${if (p.dataUp) "↑" else "↓"} · ${p.pixels} px${if (p.enabled) "" else " · oprit"}", color = if (p.enabled) C.muted else C.warn, fontSize = 13.sp)
            }
        }
        for (pr in mapper.problems()) Hint(pr, warn = true)
    }
    Panel("Porturi → universuri Art-Net") {
        for (i in 0 until 4) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IntInput("Port ${i + 1} · univers", cfg.ports[i].universe, Modifier.weight(1f)) { v -> ShowController.editConfig { c -> c.copy(ports = c.ports.mapIndexed { k, p -> if (k == i) p.copy(universe = v) else p }) } }
            ChipGroup(listOf(cfg.ports[i].colorOrder to cfg.ports[i].colorOrder), cfg.ports[i].colorOrder) {
                val next = COLOR_ORDERS[(COLOR_ORDERS.indexOf(cfg.ports[i].colorOrder) + 1) % COLOR_ORDERS.size]
                ShowController.editConfig { c -> c.copy(ports = c.ports.mapIndexed { k, p -> if (k == i) p.copy(colorOrder = next) else p }) }
            }
        }
        Hint("Folosite acum: " + (0 until 4).joinToString("; ") { "P${it + 1}: ${mapper.portUniverses[it].joinToString(", ")}" } + ". Atinge ordinea culorilor (RGB) ca să o schimbi.")
    }
    Panel("Import / export") {
        BigButton("Importă configurația (Windows sau Android)", Modifier.fillMaxWidth()) { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
        BigButton("Exportă configurația", Modifier.fillMaxWidth()) { exporter.launch("geovila-light-studio.json") }
        Hint("Din aplicația Windows: Setări → Exportă configurația… Copiază fișierul pe telefon și importă-l aici: se preiau porturile, ordinea în lanț, direcția, numărul de pixeli, universurile și IP-ul controlerului.")
        if (msg.isNotEmpty()) Text(msg, color = C.ok, fontSize = 13.sp)
    }
    if (edit >= 0) ProfileDialog(cfg, edit) { edit = -1 }
}

@Composable
private fun DirectionTicker() {
    val frame by ShowController.frame.collectAsState()
    SideEffect { ShowController.setTest(TestPattern.Direction(frame.t)) }
}

@Composable
private fun ProfileDialog(cfg: AppConfig, index: Int, onClose: () -> Unit) {
    val p = cfg.profiles[index]
    fun upd(f: (ro.geovila.lightstudio.core.ProfileCfg) -> ro.geovila.lightstudio.core.ProfileCfg) =
        ShowController.editConfig { c -> c.copy(profiles = c.profiles.map { if (it.index == index) f(it) else it }) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.surface, title = { Text("Profil ${index + 1}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleRow("Activ", checked = p.enabled) { v -> upd { it.copy(enabled = v) } }
                ChipGroup((1..4).map { it to "Port $it" }, p.port) { v -> upd { it.copy(port = v) } }
                ChipGroup(listOf(0 to "Primul în lanț", 1 to "Al doilea", 2 to "Al treilea"), p.chainPos) { v -> upd { it.copy(chainPos = v) } }
                ChipGroup(listOf(true to "↑ DATA intră jos", false to "↓ DATA intră sus"), p.dataUp) { v -> upd { it.copy(dataUp = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntInput("Pixeli", p.pixels, Modifier.weight(1f)) { v -> upd { it.copy(pixels = v) } }
                    IntInput("Pixeli ignorați", p.skip, Modifier.weight(1f)) { v -> upd { it.copy(skip = v) } }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Gata") } })
}

// ------------------------------------------------------------------------------------ fixtures
@Composable
private fun FixturesTab() {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    var sel by remember { mutableIntStateOf(0) }
    var raw by remember { mutableStateOf(mapOf<Int, Int>()) }
    var showProfile by remember { mutableStateOf(false) }
    fun updFx(f: (FixtureCfg) -> FixtureCfg) = ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, x -> if (i == sel) f(x) else x }) }
    fun aim(p: MhProgram) { ShowController.dmxOverride = null; raw = emptyMap(); ShowController.setState { it.copy(mode = Mode.DJ, djProgram = p, djHeadColor = 0xFFFFFF, djGobo = 0, blackout = false, headsEnabled = true) } }

    if (!cfg.dmxNode.enabled) Panel { Hint("Activează întâi «Nod Art-Net → DMX» în fila Rețea.", warn = true) }
    if (cfg.fixtures.isEmpty()) { Panel { BigButton("+ Adaugă echipament", Modifier.fillMaxWidth()) { ShowController.editConfig { it.copy(fixtures = it.fixtures + FixtureCfg("Echipament 1", it.fixtureProfiles[0].id)) } } }; return }
    sel = sel.coerceIn(0, cfg.fixtures.size - 1)
    val fx = cfg.fixtures[sel]
    val prof = cfg.profile(fx.profileId)
    Panel("Unde sunt montate proiectoarele") {
        Hint("Peretele cu LED-uri este cel de la intrarea în living. Alege pe ce perete atârnă proiectoarele, privind cu fața spre peretele cu LED-uri. Contează pentru desenul din aplicație; direcția reală a fasciculelor se reglează mai jos, la calibrare.")
        ChipGroup(listOf("opposite" to "Peretele din față", "left" to "Peretele din stânga", "right" to "Peretele din dreapta"), cfg.headsWall) { v -> ShowController.editConfig { it.copy(headsWall = v) } }
    }
    Panel("Echipamente DMX") {
        ChipGroup(cfg.fixtures.mapIndexed { i, f -> i to f.name }, sel) { sel = it; ShowController.dmxOverride = null; raw = emptyMap() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("+ Adaugă", Modifier.weight(1f), height = 44.dp) {
                ShowController.editConfig { c -> val next = (c.fixtures.maxOfOrNull { f -> f.address + (c.profile(f.profileId)?.channels ?: 1) } ?: 1)
                    c.copy(fixtures = c.fixtures + FixtureCfg("Echipament ${c.fixtures.size + 1}", c.fixtureProfiles[0].id, address = next.coerceAtMost(512))) }
            }
            BigButton("Șterge", Modifier.weight(1f), height = 44.dp) { ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.filterIndexed { i, _ -> i != sel }) } }
        }
    }
    Panel(fx.name) {
        ToggleRow("Activ", checked = fx.enabled) { v -> updFx { it.copy(enabled = v) } }
        TextInput("Nume", fx.name, Modifier.fillMaxWidth()) { v -> updFx { it.copy(name = v) } }
        Text("Profil DMX", color = C.muted, fontSize = 12.sp)
        ChipGroup(cfg.fixtureProfiles.map { it.id to it.name }, fx.profileId) { v -> updFx { it.copy(profileId = v) } }
        IntInput("Adresă DMX de start (1–512)", fx.address, Modifier.fillMaxWidth()) { v -> updFx { it.copy(address = v) } }
        Text("Poziția pe peretele proiectoarelor (pentru mișcările în oglindă)", color = C.muted, fontSize = 12.sp)
        ChipGroup(listOf(-1 to "Stânga", 1 to "Dreapta"), fx.side) { v -> updFx { it.copy(side = v) } }
        if (prof != null && !prof.verified) Hint("Profilul «${prof.name}» nu a fost verificat cu manualul tipărit. Folosește «Test canale» de mai jos, compară cu tabelul DMX din manual și corectează canalele în «Editează profilul».", warn = true)
        BigButton("Editează profilul DMX", Modifier.fillMaxWidth(), height = 44.dp) { showProfile = true }
    }
    if (prof != null && prof.pan > 0) Panel("Calibrarea unghiurilor de proiecție") {
        Hint("1. «Arată centrul», apoi reglează Pan / Tilt centru până când fasciculul bate în punctul dorit. 2. Setează cât are voie să se miște (±). 3. «Arată limitele» plimbă capul pe marginea zonei permise. Capul nu iese niciodată din această zonă.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Arată centrul", Modifier.weight(1f), height = 46.dp, enabled = status.live) { aim(MhProgram.HOME) }
            BigButton("Arată limitele", Modifier.weight(1f), height = 46.dp, enabled = status.live) { aim(MhProgram.CIRCLE) }
        }
        LabeledSlider("Pan centru", fx.panCenterDeg, 0f..prof.panRangeDeg, "${fx.panCenterDeg.toInt()}°") { v -> updFx { it.copy(panCenterDeg = v) } }
        LabeledSlider("Tilt centru", fx.tiltCenterDeg, 0f..prof.tiltRangeDeg, "${fx.tiltCenterDeg.toInt()}°") { v -> updFx { it.copy(tiltCenterDeg = v) } }
        LabeledSlider("Limită pan ±", fx.panSpanDeg, 0f..180f, "±${fx.panSpanDeg.toInt()}°") { v -> updFx { it.copy(panSpanDeg = v) } }
        LabeledSlider("Limită tilt ±", fx.tiltSpanDeg, 0f..90f, "±${fx.tiltSpanDeg.toInt()}°") { v -> updFx { it.copy(tiltSpanDeg = v) } }
        LabeledSlider("Intensitate maximă", fx.maxDimmer, 0.05f..1f, "${(fx.maxDimmer * 100).toInt()}%") { v -> updFx { it.copy(maxDimmer = v) } }
        ToggleRow("Inversează pan", checked = fx.invertPan) { v -> updFx { it.copy(invertPan = v) } }
        ToggleRow("Inversează tilt", checked = fx.invertTilt) { v -> updFx { it.copy(invertTilt = v) } }
        if (!status.live) Hint("Butoanele de test au nevoie de PORNEȘTE.", warn = true)
    }
    if (prof != null) Panel("Test canale DMX (valori brute)") {
        Hint("Mișcă un cursor și urmărește ce face proiectorul: așa afli ce canal comandă pan, tilt, culoare, gobo, dimmer, shutter. Atenție la pan/tilt: valorile brute ocolesc limitele de mișcare.", warn = true)
        for (ch in 1..prof.channels) {
            val abs = fx.address + ch - 1
            val role = listOf(prof.pan to "pan", prof.panFine to "pan fin", prof.tilt to "tilt", prof.tiltFine to "tilt fin", prof.speed to "viteză", prof.dimmer to "dimmer",
                prof.shutter to "shutter", prof.color to "culoare", prof.gobo to "gobo").firstOrNull { it.first == ch }?.second ?: "—"
            LabeledSlider("Canal $ch (DMX $abs) · $role", (raw[abs] ?: 0).toFloat(), 0f..255f, "${raw[abs] ?: 0}") { v ->
                raw = raw + (abs to v.toInt()); ShowController.dmxOverride = raw
            }
        }
        BigButton("Oprește testul de canale", Modifier.fillMaxWidth(), height = 44.dp) { raw = emptyMap(); ShowController.dmxOverride = null }
    }
    if (showProfile && prof != null) ProfileEditor(prof) { showProfile = false }
}

@Composable
private fun ProfileEditor(prof: FixtureProfile, onClose: () -> Unit) {
    fun upd(f: (FixtureProfile) -> FixtureProfile) = ShowController.editConfig { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { if (it.id == prof.id) f(it) else it }) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.surface, title = { Text(prof.name, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Hint("Numărul canalului pentru fiecare funcție (0 = nu există). Valorile se iau din tabelul DMX al manualului.")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntInput("Canale", prof.channels, Modifier.weight(1f)) { v -> upd { it.copy(channels = v.coerceIn(1, 64)) } }
                    IntInput("Pan", prof.pan, Modifier.weight(1f)) { v -> upd { it.copy(pan = v) } }
                    IntInput("Pan fin", prof.panFine, Modifier.weight(1f)) { v -> upd { it.copy(panFine = v) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntInput("Tilt", prof.tilt, Modifier.weight(1f)) { v -> upd { it.copy(tilt = v) } }
                    IntInput("Tilt fin", prof.tiltFine, Modifier.weight(1f)) { v -> upd { it.copy(tiltFine = v) } }
                    IntInput("Viteză", prof.speed, Modifier.weight(1f)) { v -> upd { it.copy(speed = v) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntInput("Dimmer", prof.dimmer, Modifier.weight(1f)) { v -> upd { it.copy(dimmer = v) } }
                    IntInput("Shutter", prof.shutter, Modifier.weight(1f)) { v -> upd { it.copy(shutter = v) } }
                    IntInput("Culoare", prof.color, Modifier.weight(1f)) { v -> upd { it.copy(color = v) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntInput("Gobo", prof.gobo, Modifier.weight(1f)) { v -> upd { it.copy(gobo = v) } }
                    FloatInput("Pan total °", prof.panRangeDeg, Modifier.weight(1f)) { v -> upd { it.copy(panRangeDeg = v.coerceIn(1f, 720f)) } }
                    FloatInput("Tilt total °", prof.tiltRangeDeg, Modifier.weight(1f)) { v -> upd { it.copy(tiltRangeDeg = v.coerceIn(1f, 360f)) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IntInput("Shutter deschis", prof.shutterOpen, Modifier.weight(1f)) { v -> upd { it.copy(shutterOpen = v) } }
                    IntInput("Shutter închis", prof.shutterClosed, Modifier.weight(1f)) { v -> upd { it.copy(shutterClosed = v) } }
                    IntInput("Viteză max.", prof.speedFastest, Modifier.weight(1f)) { v -> upd { it.copy(speedFastest = v) } }
                }
                Text("Valori DMX roată de culori", color = C.muted, fontSize = 12.sp)
                prof.colors.chunked(3).forEachIndexed { row, chunk -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chunk.forEachIndexed { k, s -> val i = row * 3 + k
                        IntInput(s.name, s.dmx, Modifier.weight(1f)) { v -> upd { p -> p.copy(colors = p.colors.mapIndexed { j, c -> if (j == i) c.copy(dmx = v.coerceIn(0, 255)) else c }) } } }
                } }
                Text("Valori DMX roată de gobo-uri", color = C.muted, fontSize = 12.sp)
                prof.gobos.chunked(3).forEachIndexed { row, chunk -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chunk.forEachIndexed { k, s -> val i = row * 3 + k
                        IntInput(s.name, s.dmx, Modifier.weight(1f)) { v -> upd { p -> p.copy(gobos = p.gobos.mapIndexed { j, c -> if (j == i) c.copy(dmx = v.coerceIn(0, 255)) else c }) } } }
                } }
                ToggleRow("Profil verificat cu manualul", checked = prof.verified) { v -> upd { it.copy(verified = v) } }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Gata") } })
}

// ------------------------------------------------------------------------------------ safety
@Composable
private fun SafetyTab() {
    val cfg by ShowController.config.collectAsState()
    val demo by ShowController.demoAudio.collectAsState()
    var pin by remember { mutableStateOf("") }
    var pinMsg by remember { mutableStateOf("") }
    var strobeAsk by remember { mutableStateOf(false) }
    fun safe(f: (ro.geovila.lightstudio.core.SafetyCfg) -> ro.geovila.lightstudio.core.SafetyCfg) = ShowController.editConfig { it.copy(safety = f(it.safety)) }
    Panel("Limite") {
        LabeledSlider("Luminozitate maximă LED", cfg.safety.maxLedBrightness, 0.1f..1f, "${(cfg.safety.maxLedBrightness * 100).toInt()}%") { v -> safe { it.copy(maxLedBrightness = v) } }
        LabeledSlider("Limită de putere LED", cfg.safety.powerLimitW, 40f..400f, "${cfg.safety.powerLimitW.toInt()} W") { v -> safe { it.copy(powerLimitW = v) } }
        ToggleRow("Permite stroboscopul", "Oprit: nici benzile, nici proiectoarele nu fac flash-uri; activ: apare comutatorul, cu avertisment", cfg.safety.strobeAllowed, warn = true) { v ->
            if (v) strobeAsk = true else { safe { it.copy(strobeAllowed = false) }; ShowController.setState { it.copy(strobe = false) } } }
        ToggleRow("Proiectoare aprinse în modul Chalet", "Alb, slab, în poziția de bază", cfg.safety.movingHeadsInChalet) { v -> safe { it.copy(movingHeadsInChalet = v) } }
        Hint("Limitele de mișcare și intensitatea maximă a fiecărui proiector se setează în fila Proiectoare.")
    }
    Panel("Sunet") {
        ToggleRow("Simulare audio (piesă demo)", "Pentru teste fără muzică și fără microfon", demo) { v -> ShowController.demoAudio.value = v; ShowController.restartAudio() }
        LabeledSlider("Prag de zgomot microfon", cfg.noiseGateDb, -80f..-30f, "${cfg.noiseGateDb.toInt()} dB") { v -> ShowController.editConfig { it.copy(noiseGateDb = v) } }
        Hint("Sub acest nivel camera e considerată în liniște. Dacă luminile nu pornesc la muzică încet, trage pragul spre stânga; dacă reacționează la vorbă, spre dreapta. Nivelul curent se vede pe ecranul principal, la Party / DJ.")
        Hint("Sunetul este analizat doar în memoria telefonului (FFT, ritm). Nu se înregistrează și nu se trimite nicăieri.")
    }
    Panel("PIN administrator") {
        if (ShowController.pinIsDefault) Hint("Aplicația aceasta (versiune de test) folosește PIN-ul implicit 1234. Schimbă-l.", warn = true)
        TextInput("PIN nou (4–8 cifre)", pin, Modifier.fillMaxWidth(), number = true) { pin = it.filter(Char::isDigit).take(8) }
        BigButton("Salvează PIN-ul", Modifier.fillMaxWidth(), height = 46.dp, enabled = pin.length >= 4) { ShowController.setPin(pin); pin = ""; pinMsg = "PIN schimbat." }
        if (pinMsg.isNotEmpty()) Text(pinMsg, color = C.ok, fontSize = 13.sp)
    }
    if (strobeAsk) AlertDialog(onDismissRequest = { strobeAsk = false }, containerColor = C.surface, title = { Text("⚠ Stroboscop", color = C.warn) },
        text = { Text(STROBE_WARNING, color = C.text) },
        confirmButton = { TextButton({ safe { it.copy(strobeAllowed = true) }; strobeAsk = false }) { Text("Permit", color = C.warn) } },
        dismissButton = { TextButton({ strobeAsk = false }) { Text("Nu") } })
}

// ------------------------------------------------------------------------------------ calibration wizard
@Composable
fun CalibrationScreen(onDone: () -> Unit) {
    val cfg by ShowController.config.collectAsState()
    val frame by ShowController.frame.collectAsState()
    val cal = remember { Calibration(cfg) }
    var tick by remember { mutableIntStateOf(0) }       // forces recomposition after every wizard action
    var picked by remember { mutableIntStateOf(-1) }
    var verify by remember { mutableStateOf(false) }
    fun refresh() { tick++; ShowController.setTest(cal.pattern()) }
    SideEffect { if (verify) ShowController.setTest(TestPattern.Direction(frame.t)) else if (tick == 0) ShowController.setTest(cal.pattern()) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Header("Asistent de calibrare", onDone)
        WallView(frame, highlight = picked)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                verify -> Panel("Verificare") {
                    Text("Pe fiecare profil trebuie să fie roșu jos, albastru sus și un punct alb care urcă.", color = C.text, fontSize = 14.sp)
                    BigButton("Da, arată corect ✓", Modifier.fillMaxWidth(), brush = C.accent) { onDone() }
                    BigButton("Nu – reiau calibrarea", Modifier.fillMaxWidth()) { verify = false; picked = -1; while (cal.step != Calibration.Step.COUNT) cal.back(); refresh() }
                }
                cal.step == Calibration.Step.COUNT -> Panel("Pasul 1 din 3 · pixeli pe profil") {
                    Text("S-a aprins începutul benzii de pe portul 1 (alb, ultimul punct roșu). Apasă + până când lumina umple exact un profil, cu roșul fix în capăt.", color = C.text, fontSize = 14.sp, lineHeight = 19.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (d in listOf(-10, -1)) BigButton("$d", Modifier.weight(1f)) { cal.changeN(d); refresh() }
                        Text("${cal.n}", color = C.cyan, fontSize = 40.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                        for (d in listOf(1, 10)) BigButton("+$d", Modifier.weight(1f)) { cal.changeN(d); refresh() }
                    }
                    BigButton("Gata – lumina umple exact un profil", Modifier.fillMaxWidth(), brush = C.accent) { cal.countDone(); refresh() }
                }
                cal.step == Calibration.Step.SEGMENTS -> {
                    val cur = cal.current()
                    Panel("Pasul 2 din 3 · portul ${(cur?.first ?: 0) + 1}, bucata ${(cur?.second ?: 0) + 1} din 3") {
                        Text("Capătul VERDE este începutul, capătul ROȘU sfârșitul. (${cal.assign.size} din 12 identificate)", color = C.text, fontSize = 14.sp)
                        Text("1. Pe ce profil s-a aprins? (numărate de la stânga la dreapta)", color = C.muted, fontSize = 12.sp)
                        val used = cal.usedProfiles()
                        for (group in listOf(0..5, 6..11)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in group) BigButton("${i + 1}${if (i in used) " ✓" else ""}", Modifier.weight(1f), brush = if (picked == i) C.accentCool else null, height = 52.dp) { picked = i }
                        }
                        Text("2. Unde e capătul verde?", color = C.muted, fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigButton("⬇ Jos", Modifier.weight(1f), enabled = picked >= 0) { cal.answer(picked, true); picked = -1; refresh() }
                            BigButton("⬆ Sus", Modifier.weight(1f), enabled = picked >= 0) { cal.answer(picked, false); picked = -1; refresh() }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigButton("← Înapoi", Modifier.weight(1f), height = 46.dp) { cal.back(); picked = -1; refresh() }
                            BigButton("Nu s-a aprins nimic", Modifier.weight(1f), height = 46.dp) { cal.nothingLit(); picked = -1; refresh() }
                        }
                    }
                }
                else -> Panel("Pasul 3 din 3 · verifică și aplică") {
                    val res = cal.result()
                    Text("Pixeli pe profil: ${cal.n} · identificate: ${cal.assign.size} din 12", color = C.text, fontSize = 14.sp)
                    for (p in res.profiles) Text("Profil ${p.index + 1}: " + if (p.enabled) "port ${p.port}, poziția ${p.chainPos + 1}, ${if (p.dataUp) "↑ DATA jos" else "↓ DATA sus"}" else "neidentificat – dezactivat",
                        color = if (p.enabled) C.muted else C.warn, fontSize = 13.sp)
                    if (cal.universesNeeded() > Mapper(cfg).uniCount.coerceAtLeast(1))
                        Hint("Un port are nevoie de ${cal.universesNeeded()} universuri: pune în BanlanX «Uni Count = ${cal.universesNeeded()}» la fiecare port.", warn = true)
                    BigButton("Aplică setările", Modifier.fillMaxWidth(), brush = C.accent) { ShowController.updateConfig(res); verify = true; tick++ }
                    BigButton("← Înapoi", Modifier.fillMaxWidth(), height = 46.dp) { cal.back(); refresh() }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
