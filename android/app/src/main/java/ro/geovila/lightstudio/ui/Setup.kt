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
import androidx.compose.runtime.DisposableEffect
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
import ro.geovila.lightstudio.core.Mapper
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
fun SetupScreen(onBack: (() -> Unit)?, onCalibrate: () -> Unit, onLock: (() -> Unit)? = null, onHeads: (List<Int>) -> Unit = {}) {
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
                "fix" -> { WhereToPanel(onHeads); FixturesTab() }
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
        TextInput("Cod (cifre)", txt, Modifier.fillMaxWidth(), number = true) { v -> txt = v.filter(Char::isDigit).take(6); if (FireProto.validPasskey(txt)) upd { it.copy(passkey = txt) } }
        Hint("Șemineul se împerechează cu un cod fix, pus din fabrică. Codul șemineului GeoVila este 0000; aplicația îl trimite singură, exact cum e scris aici. Alt cod cunoscut: ${FireProto.OTHER_KNOWN_PASSKEY}.")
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
            if (cfg.dmxNode.enabled) StatusDot(if (status.dmxOnline) "Convertor DMX online" else "Convertor DMX fără răspuns", if (status.dmxOnline) C.ok else C.warn)
        }
        if (status.error.isNotEmpty()) Hint(status.error, warn = true)
    }
    Panel("Controler LED · BanlanX SP801E") {
        ToggleRow("Trimite către benzile LED", checked = cfg.ledNode.enabled) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(enabled = v)) } }
        TextInput("Adresă IP", cfg.ledNode.ip, Modifier.fillMaxWidth()) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(ip = v.trim())) } }
        ToggleRow("Potrivire automată cu aplicația BanlanX", "Citește universurile fiecărui port de la controler și se adaptează singur", cfg.ledNode.autoMatch) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(autoMatch = v)) } }
        ToggleRow("ArtSync după fiecare cadru", "Lasă-l oprit, dacă panourile merg: doar pentru controlere care așteaptă acest semnal", cfg.ledNode.artSync) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(artSync = v)) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntInput("Universuri / port", cfg.ledNode.universesPerPort, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(universesPerPort = v)) } }
            IntInput("FPS", cfg.ledNode.fps, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(fps = v)) } }
        }
        val lc by ShowController.ledCheck.collectAsState()
        BigButton(if (lc.running) "Verific…" else "Verifică totul", Modifier.fillMaxWidth(), brush = C.accentCool, height = 46.dp, enabled = !lc.running) { ShowController.checkLedNode() }
        if (lc.text.isNotEmpty()) Hint(lc.text, warn = lc.ok == false)
        for (n in lc.nodes) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.surface2).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.shortName.ifBlank { "Controler LED" }, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(n.ip, color = C.muted, fontSize = 12.sp)
            }
            if (n.ip == cfg.ledNode.ip) Text("folosit", color = C.ok, fontSize = 12.sp) else Chip("Folosește", false) { ShowController.useLedNode(n.ip) }
        }
        Hint("Dacă controlerul primește altă adresă de la router (de exemplu după ce l-ai trecut pe alt mod în BanlanX și înapoi), aplicația îl găsește singură în câteva secunde după PORNEȘTE.")
        Hint("SP801E trebuie să fie în modul Art-Net (aplicația BanlanX), cu 510 canale pe univers. Controlerul aprinde un port doar după ce primește toate universurile lui, de aceea «Universuri / port» trebuie să fie egal cu «Uni Count».")
    }
    val check by ShowController.netCheck.collectAsState()
    Panel("Convertor Wi-Fi → DMX · Eurolite freeDMX AP") {
        ToggleRow("Trimite către proiectoare", "Art-Net direct către convertor (unicast, portul 6454)", cfg.dmxNode.enabled) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(enabled = v)) } }
        TextInput("Adresă IP convertor", cfg.dmxNode.ip, Modifier.fillMaxWidth()) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(ip = v.trim())) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IntInput("Net", cfg.dmxNode.net, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.withAddress(net = v)) } }
            IntInput("Subnet", cfg.dmxNode.subnet, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.withAddress(subnet = v)) } }
            IntInput("Univers", cfg.dmxNode.uni, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.withAddress(uni = v)) } }
            IntInput("Cadre/s", cfg.dmxNode.fps, Modifier.weight(1f)) { v -> ShowController.editConfig { it.copy(dmxNode = it.dmxNode.copy(fps = v)) } }
        }
        Hint("Net, Subnet și Univers trebuie să fie aceleași ca în pagina convertorului (fila «Artnet»; din fabrică 0, 0, 0). 30 de cadre pe secundă ajung pentru mișcări line fără să încarce Wi-Fi-ul; convertorul scoate DMX la 44 Hz.")
        BigButton(if (check.running) "Caut…" else "Testează conexiunea", Modifier.fillMaxWidth(), brush = C.accentCool, height = 46.dp, enabled = !check.running) { ShowController.checkDmxNode() }
        if (check.text.isNotEmpty()) Hint((when (check.ok) { true -> "✓ "; false -> "✕ "; else -> "" }) + check.text, warn = check.ok == false)
        for (n in check.nodes.filter { it.ip != cfg.ledNode.ip }.distinctBy { it.ip }) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.surface2).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.shortName.ifBlank { "Echipament Art-Net" }, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("${n.ip} · univers ${n.universes.joinToString(", ").ifEmpty { "?" }}", color = C.muted, fontSize = 12.sp)
            }
            if (n.ip == cfg.dmxNode.ip) Text("folosit", color = C.ok, fontSize = 12.sp) else Chip("Folosește", false) { ShowController.useNode(n) }
        }
    }
    if (cfg.dmxNode.enabled) Panel("Diagnostic DMX") {
        Text(if (!status.live) "Transmisia este oprită. Valorile DMX se generează doar pentru simulare." else
            "Cadre DMX trimise: ${status.dmxFps.roundToInt()}/s · erori de trimitere: ${status.sendErrors} · ultimul răspuns al convertorului: " +
                (if (status.dmxSeenS < 0f) "niciunul" else "acum ${status.dmxSeenS.roundToInt()} s"), color = C.text, fontSize = 13.sp, lineHeight = 18.sp)
        if (status.live && cfg.dmxNode.ip.isBlank()) Hint("Lipsește adresa IP a convertorului.", warn = true)
        if (status.live && status.sendErrors > 0) Hint("Unele pachete nu au putut fi trimise (Wi-Fi slab sau întrerupt). Aplicația reia singură transmisia când revine legătura.", warn = true)
        Hint("Dacă telefonul pierde Wi-Fi-ul, aplicația nu mai poate trimite nimic: proiectoarele fac ce este ales în pagina convertorului, la «DMX → Connection loss» (păstrează ultimele valori sau oprește semnalul DMX). La revenirea Wi-Fi-ului transmisia se reia singură.")
    }
    Panel("Cum pui convertorul în Wi-Fi-ul cabanei") {
        for ((i, t) in listOf(
            "Alimentează freeDMX AP. Din fabrică își face rețeaua lui: «freeDMX_AP_…», fără parolă.",
            "Conectează telefonul la rețeaua aceea și deschide în browser 192.168.4.1.",
            "Fila «Network»: alege Wi-Fi-ul cabanei (doar 2,4 GHz), scrie parola, lasă adresa pe DHCP și salvează. Ledul NET ACTIVE clipește, apoi rămâne aprins.",
            "Întoarce telefonul pe Wi-Fi-ul cabanei și apasă aici «Testează conexiunea»: convertorul apare în listă, cu adresa lui.",
            "În router, rezervă-i adresa (DHCP reservation), ca să nu se schimbe.",
            "Cabluri: DMX OUT al convertorului → primul proiector (DMX IN) → al doilea proiector → terminatorul în DMX OUT-ul ultimului.",
        ).withIndex()) Text("${i + 1}. $t", color = C.muted, fontSize = 12.5.sp, lineHeight = 17.sp)
    }
    Panel("Echipamente găsite în rețea (ArtPoll)") {
        BigButton("Caută acum", Modifier.fillMaxWidth(), enabled = status.live) { ShowController.discover() }
        if (!status.live) Hint("Lista se actualizează după START. Convertorul DMX se poate căuta oricând cu «Testează conexiunea».")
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

// ------------------------------------------------------------------------------------ safety
@Composable
private fun SafetyTab() {
    val cfg by ShowController.config.collectAsState()
    val demo by ShowController.demoAudio.collectAsState()
    var pin by remember { mutableStateOf("") }
    var pinMsg by remember { mutableStateOf("") }
    var strobeAsk by remember { mutableStateOf(false) }
    fun safe(f: (ro.geovila.lightstudio.core.SafetyCfg) -> ro.geovila.lightstudio.core.SafetyCfg) = ShowController.editConfig { it.copy(safety = f(it.safety)) }
    val drops by ShowController.maxDrop.collectAsState()
    Panel("Super Sync") {
        ToggleRow("⚡ La maxim la drop", "Clipiri rapide în părțile puternice, implicit pe telefonul acesta. Anunță invitații. Oprește-l dacă sunt copii sau cineva cu epilepsie", drops, warn = true) { v -> ShowController.chooseMax(v) }
    }
    Panel("Limite") {
        LabeledSlider("Luminozitate maximă LED", cfg.safety.maxLedBrightness, 0.1f..1f, "${(cfg.safety.maxLedBrightness * 100).toInt()}%") { v -> safe { it.copy(maxLedBrightness = v) } }
        LabeledSlider("Limită de putere LED", cfg.safety.powerLimitW, 40f..400f, "${cfg.safety.powerLimitW.toInt()} W") { v -> safe { it.copy(powerLimitW = v) } }
        ToggleRow("Permite stroboscopul", "Oprit: nici benzile, nici proiectoarele nu fac flash-uri; activ: apare comutatorul, cu avertisment. Levels, Levels MAX și Levels Color întreabă separat, de fiecare dată", cfg.safety.strobeAllowed, warn = true) { v ->
            if (v) strobeAsk = true else { safe { it.copy(strobeAllowed = false) }; ShowController.setState { it.copy(strobe = false) } } }
        ToggleRow("Lumină fină la intensitate mică", "Stingeri și aprinderi fără trepte: pixelii vecini își împart nivelurile intermediare", cfg.safety.fineLight) { v -> safe { it.copy(fineLight = v) } }
        LabeledSlider("Intensitate maximă proiectoare", cfg.safety.maxHeadDimmer, 0.1f..1f, "${(cfg.safety.maxHeadDimmer * 100).toInt()}%") { v -> safe { it.copy(maxHeadDimmer = v) } }
        ToggleRow("Proiectoare aprinse în Relax (Chalet)", "Alb, slab, în poziția de bază", cfg.safety.movingHeadsInChalet) { v -> safe { it.copy(movingHeadsInChalet = v) } }
        Hint("Clipirile rapide (La maxim la drop, Levels MAX, Levels Color) se opresc singure după:")
        ChipGroup(listOf(5 to "5 min", 15 to "15 min", 30 to "30 min", 60 to "1 oră"), cfg.safety.maxMinutes) { v -> safe { it.copy(maxMinutes = v) } }
        Hint("Plafonul de intensitate este respectat de orice mod, inclusiv de cel manual. Limitele de mișcare, zona fără lumină și resetul fiecărui proiector sunt în fila Proiectoare.")
    }
    CoverPanel()
    Panel("Oaspeți") {
        ToggleRow("Guest Mode", "Pentru turiști: o singură pagină cu atmosfere, luminozitate și stingere; Setările rămân aici, după PIN", cfg.guestMode) { v -> ShowController.editConfig { it.copy(guestMode = v) } }
    }
    Panel("Pornire") {
        ToggleRow("Aprinde luminile la deschiderea aplicației", "Ca și cum ai apăsa PORNEȘTE LUMINILE; nu preia luminile de la alt telefon care le comandă deja", cfg.autoStart) { v ->
            ShowController.editConfig { it.copy(autoStart = v) } }
    }
    Panel("Sunet") {
        ToggleRow("Simulare audio (piesă demo)", "Pentru teste fără muzică și fără microfon", demo) { v -> ShowController.demoAudio.value = v; ShowController.restartAudio() }
        LabeledSlider("Prag de zgomot microfon", cfg.noiseGateDb, -80f..-30f, "${cfg.noiseGateDb.toInt()} dB") { v -> ShowController.editConfig { it.copy(noiseGateDb = v) } }
        Hint("Sub acest nivel camera e considerată în liniște. Dacă luminile nu pornesc la muzică încet, trage pragul spre stânga; dacă reacționează la vorbă, spre dreapta. Nivelul curent se vede pe ecranul principal, la Party / DJ.")
        Hint("Sunetul este analizat doar în memoria telefonului (FFT, ritm). Nu se înregistrează și nu se trimite nicăieri.")
    }
    RecordingPanel()
    Panel("PIN administrator") {
        if (ShowController.pinIsDefault) Hint("Aplicația aceasta (versiune de test) folosește PIN-ul implicit 1234. Schimbă-l.", warn = true)
        TextInput("PIN nou (4–8 cifre)", pin, Modifier.fillMaxWidth(), number = true) { pin = it.filter(Char::isDigit).take(8) }
        BigButton("Salvează PIN-ul", Modifier.fillMaxWidth(), height = 46.dp, enabled = pin.length >= 4) { ShowController.setPin(pin); pin = ""; pinMsg = "PIN schimbat." }
        if (pinMsg.isNotEmpty()) Text(pinMsg, color = C.ok, fontSize = 13.sp)
        val kept by ShowController.adminRemembered.collectAsState()
        ToggleRow("Ține-mă minte pe acest telefon", if (cfg.guestMode) "Cât timp Guest Mode e pornit, PIN-ul se cere oricum" else "Setările se deschid fără PIN, doar pe telefonul acesta", kept) { ShowController.rememberAdmin(it) }
    }
    if (strobeAsk) AlertDialog(onDismissRequest = { strobeAsk = false }, containerColor = C.surface, title = { Text("⚠ Stroboscop", color = C.warn) },
        text = { Text(STROBE_WARNING, color = C.text) },
        confirmButton = { TextButton({ safe { it.copy(strobeAllowed = true) }; strobeAsk = false }) { Text("Permit", color = C.warn) } },
        dismissButton = { TextButton({ strobeAsk = false }) { Text("Nu") } })
}

/** The smoked cover over the strips: two sliders and a white wall to tune them by. */
@Composable
fun CoverPanel() {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    var white by remember { mutableStateOf(false) }
    fun safe(f: (ro.geovila.lightstudio.core.SafetyCfg) -> ro.geovila.lightstudio.core.SafetyCfg) = ShowController.editConfig { it.copy(safety = f(it.safety)) }
    fun show(on: Boolean) { white = on; ShowController.setTest(if (on) TestPattern.Cover else null) }
    DisposableEffect(Unit) { onDispose { if (white) ShowController.setTest(null) } }
    Panel("Panoul din fața benzilor") {
        Hint("Plasticul fumuriu ia din lumină și trage culorile spre albastru. Aplicația dă înapoi ce ia el.")
        BigButton(if (white) "Oprește albul de probă" else "Aprinde alb de probă pe perete", Modifier.fillMaxWidth(), brush = if (white) null else C.accentCool, height = 46.dp, enabled = white || status.live) { show(!white) }
        LabeledSlider("Mai multă lumină", cfg.safety.coverLight, 0f..1f, if (cfg.safety.coverLight < 0.01f) "oprit" else "${(cfg.safety.coverLight * 100).toInt()}%") { v -> safe { it.copy(coverLight = v) } }
        LabeledSlider("Culori mai calde", cfg.safety.coverBlue, 0f..1f, if (cfg.safety.coverBlue < 0.01f) "oprit" else "${(cfg.safety.coverBlue * 100).toInt()}%") { v -> safe { it.copy(coverBlue = v) } }
        Hint(if (white || status.live) "Cu albul aprins, trage „Culori mai calde” până nu mai pare albăstrui, apoi „Mai multă lumină” până se vede bine și jumătatea de jos, care e slabă dinadins." else "Pornește întâi luminile, ca să poți aprinde albul de probă.")
    }
}

/** Two minutes of rhythm and lights as a small text file, to be sent to whoever tunes the application. */
@Composable
fun RecordingPanel() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val left by ShowController.recordLeft.collectAsState()
    val rec by ShowController.recording.collectAsState()
    var msg by remember { mutableStateOf("") }
    Panel("Înregistrare de probă") {
        Hint("Pornește luminile și muzica, apoi apasă butonul și lasă să meargă două minute. Fișierul arată cum a înțeles aplicația ritmul și ce au făcut luminile. Nu conține sunet, nume, adrese sau parole.")
        if (left > 0) {
            Text("Înregistrez… încă %d:%02d".format(left / 60, left % 60), color = C.ok, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            BigButton("Oprește acum", Modifier.fillMaxWidth(), height = 46.dp) { ShowController.stopRecording() }
        } else BigButton(if (rec == null) "Începe înregistrarea de probă" else "Înregistrează din nou", Modifier.fillMaxWidth(), brush = if (rec == null) C.accentCool else null, height = 46.dp) { msg = ""; ShowController.startRecording() }
        rec?.takeIf { left == 0 }?.let { text ->
            Text("Gata: ${text.length / 1024 + 1} KB.", color = C.muted, fontSize = 13.sp)
            BigButton("Trimite fișierul", Modifier.fillMaxWidth(), brush = C.accentCool, height = 46.dp) { msg = if (shareRecording(ctx, text)) "" else "Nu am putut pregăti fișierul." }
        }
        if (msg.isNotEmpty()) Text(msg, color = C.warn, fontSize = 12.sp)
    }
}

/** Puts the recording among the downloads of the phone and opens Android's own "send" sheet. */
private fun shareRecording(ctx: android.content.Context, text: String): Boolean = try {
    val name = "GeoVila-proba-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.ROOT).format(java.util.Date()) + ".txt"
    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, name)
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val v = android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name); put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain"); put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/GeoVila") }
        val u = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
        ctx.contentResolver.openOutputStream(u)!!.use { it.write(text.toByteArray()) }
        i.putExtra(android.content.Intent.EXTRA_STREAM, u).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else i.putExtra(android.content.Intent.EXTRA_TEXT, text)
    ctx.startActivity(android.content.Intent.createChooser(i, "Trimite înregistrarea de probă").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: Exception) { false }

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
