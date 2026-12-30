package ro.geovila.lightstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.FixtureCfg
import ro.geovila.lightstudio.core.HeadReach
import ro.geovila.lightstudio.core.reachHeads
import ro.geovila.lightstudio.core.tiltRange
import ro.geovila.lightstudio.core.placeHeads
import ro.geovila.lightstudio.core.FixtureProfile
import ro.geovila.lightstudio.core.FixtureRoles
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.SIM_HEAD_ID
import ro.geovila.lightstudio.core.SOLORAY_COLOR_PREFIX
import ro.geovila.lightstudio.core.SOLORAY_ID
import ro.geovila.lightstudio.core.SavedPos
import ro.geovila.lightstudio.core.WheelSlot
import ro.geovila.lightstudio.core.Zone

/** The colours a wheel slot can be named after, as the owner sees them on the wall. */
internal val WHEEL_NAMES = listOf(0xFF2010 to "Roșu", 0xFF8010 to "Portocaliu", 0xFFE020 to "Galben", 0x9AFF30 to "Verde deschis", 0x20FF30 to "Verde",
    0x30E0FF to "Cyan", 0x2040FF to "Albastru", 0x8030FF to "Violet", 0xFF30C0 to "Magenta", 0xFF70A0 to "Roz")
private val BASIC_COLORS = listOf(0xFFFFFF, 0xFF2010, 0xFF8010, 0xFFE020, 0x20FF30, 0x30E0FF, 0x2040FF, 0x8030FF, 0xFF30C0, 0xFF70A0, 0x000000)

// ------------------------------------------------------------------------------------ DMX fixtures (owner only)
/**
 * Everything technical about the DMX fixtures: which device sits at which address, its channel table, where it may
 * point, what it must never light, and the tools for a fixture whose table is not known yet (raw channels, monitor).
 */
@Composable
fun FixturesTab() {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val st by ShowController.state.collectAsState()
    var sel by remember { mutableIntStateOf(0) }
    var raw by remember { mutableStateOf(mapOf<Int, Int>()) }
    var showProfile by remember { mutableStateOf(false) }
    var roleFor by remember { mutableIntStateOf(0) }            // the channel whose function is being chosen
    var resetAsk by remember { mutableStateOf(false) }
    var posName by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var placeMsg by remember { mutableStateOf("") }
    fun updFx(f: (FixtureCfg) -> FixtureCfg) = ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, x -> if (i == sel) f(x) else x }) }
    fun updProf(id: String, f: (FixtureProfile) -> FixtureProfile) = ShowController.editConfig { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { if (it.id == id) f(it) else it }) }
    fun stopRaw() { raw = emptyMap(); ShowController.dmxOverride = null }
    /** White, open, no prism – so that what is seen is only where the beam goes. */
    fun plain(m: HeadManual?) = (m ?: HeadManual()).copy(dimmer = 1f, color = 0xFFFFFF, gobo = 0, prism = 0)
    fun aim(p: MhProgram) { stopRaw(); ShowController.setState { s -> s.copy(mode = Mode.DJ, djProgram = p, manualSel = -1, blackout = false, headsEnabled = true,
        manual = List(maxOf(2, cfg.fixtures.size)) { plain(s.manual.getOrNull(it)) }) } }
    fun point(x: Float, y: Float) { stopRaw(); ShowController.setState { s -> s.copy(mode = Mode.DJ, djProgram = MhProgram.MANUAL, manualSel = sel, blackout = false, headsEnabled = true,
        manual = List(maxOf(2, cfg.fixtures.size)) { i -> if (i == sel) plain(s.manual.getOrNull(i)).copy(x = x, y = y) else s.manual.getOrNull(i) ?: HeadManual() }) } }

    if (!cfg.dmxNode.enabled) Panel { Hint("Convertorul DMX nu este activat (fila Rețea): tot ce faci aici se vede doar în simulare, pe desenul camerei.", warn = true) }
    if (cfg.fixtures.isEmpty()) { Panel { BigButton("+ Adaugă echipament", Modifier.fillMaxWidth()) { ShowController.editConfig { it.copy(fixtures = it.fixtures + FixtureCfg("Echipament 1", it.fixtureProfiles[0].id)) } } }; return }
    sel = sel.coerceIn(0, cfg.fixtures.size - 1)
    val fx = cfg.fixtures[sel]
    val prof = cfg.profile(fx.profileId)
    val m = st.manual.getOrNull(sel) ?: HeadManual()

    Panel("Unde sunt montate proiectoarele") {
        Hint("Peretele cu LED-uri este cel de la intrarea în living. Alege pe ce perete atârnă proiectoarele, privind cu fața spre peretele cu LED-uri. Contează pentru desenul din aplicație; direcția reală a fasciculelor se reglează mai jos, la calibrare.")
        ChipGroup(listOf("opposite" to "Peretele din față", "left" to "Peretele din stânga", "right" to "Peretele din dreapta"), cfg.headsWall) { v -> ShowController.editConfig { it.copy(headsWall = v) } }
        val floor = cfg.fixtures.any { it.onFloor }
        ChipGroup(listOf(false to "⬇ Agățate sus", true to "⬆ Așezate pe podea"), floor) { v -> stopRaw(); ShowController.editConfig { if (v) reachHeads(it, HeadReach.ROOM) else placeHeads(it, false) }
            placeMsg = if (v) "Gata: amândouă privesc spre tavan și se înclină cel mult ${ShowController.config.value.fixtures.maxOf { it.tiltSpanDeg }.toInt()}°. Cât de departe merg se alege la Heads → Mai multe → Reglaje." else "Gata: setările pentru aparatele agățate sus." }
        Hint(if (floor) "Pe podea: fasciculul pornește spre tavan și se înclină cel mult ${fx.tiltSpanDeg.toInt()}° în orice parte (se alege la Heads → Mai multe → Reglaje). Pune-le la 20–30 cm de perete. Pozițiile salvate au fost șterse – salvează-le din nou, dacă vrei." else "Agățate sus, cu capul în jos: fasciculul pornește spre podea.")
        if (placeMsg.isNotEmpty()) Hint(placeMsg)
    }
    Panel("Echipamente DMX") {
        ChipGroup(cfg.fixtures.mapIndexed { i, f -> i to f.name }, sel) { sel = it; stopRaw() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("+ Adaugă", Modifier.weight(1f), height = 44.dp) {
                ShowController.editConfig { c -> val next = (c.fixtures.maxOfOrNull { f -> f.address + (c.profile(f.profileId)?.channels ?: 1) } ?: 1)
                    c.copy(fixtures = c.fixtures + FixtureCfg("Echipament ${c.fixtures.size + 1}", fx.profileId, address = next.coerceAtMost(512))) }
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
        if (prof != null) {
            val last = fx.address + prof.channels - 1
            Hint("Ocupă canalele ${fx.address}–$last. Aceeași adresă se pune și pe afișajul aparatului (A${"%03d".format(fx.address)}), în modul de ${prof.channels} canale.")
            val clash = cfg.fixtures.filterIndexed { i, o -> i != sel && cfg.profile(o.profileId)?.let { op -> o.address <= last && fx.address <= o.address + op.channels - 1 } == true }
            if (clash.isNotEmpty()) Hint("Se suprapune cu ${clash.joinToString { it.name }}: fiecare aparat are nevoie de canalele lui.", warn = true)
            if (last > 512) Hint("Depășește canalul 512 al universului DMX.", warn = true)
        }
        Text("Poziția pe peretele proiectoarelor (pentru mișcările în oglindă)", color = C.muted, fontSize = 12.sp)
        ChipGroup(listOf(-1 to "Stânga", 1 to "Dreapta"), fx.side) { v -> updFx { it.copy(side = v) } }
        BigButton("Editează profilul DMX", Modifier.fillMaxWidth(), height = 44.dp) { showProfile = true }
    }
    if (prof != null && prof.simulated) Panel("Simulare") {
        Hint("«${prof.name}» este un aparat inventat, doar pentru probe: se vede în Party Studio și în monitorul DMX, dar nu se trimite nimic către proiectoare.", warn = true)
        if (cfg.profile(SOLORAY_ID) != null) BigButton("Înapoi la SOLORAY 100W", Modifier.fillMaxWidth(), height = 44.dp) {
            ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { if (it.profileId == SIM_HEAD_ID) it.copy(profileId = SOLORAY_ID) else it }) } }
    } else if (prof != null && !prof.ready) Panel("⚠ Tabelul de canale lipsește") {
        Hint("Pentru «${prof.name}» aplicația știe doar ce a publicat producătorul (${prof.channels} canale, pan ${prof.panRangeDeg.toInt()}°, tilt ${prof.tiltRangeDeg.toInt()}°). Ce face fiecare canal scrie în tabelul DMX din manualul tipărit. Până când tabelul nu este completat, aplicația nu comandă aparatul – nu ghicește valori.", warn = true)
        Hint("Ai două căi: «Editează profilul DMX» și scrii numărul canalului pentru fiecare funcție, din manual; sau «Găsește canalele», mai jos: miști câte un canal, te uiți ce face aparatul și îi alegi funcția.")
        if (cfg.profile(SIM_HEAD_ID) != null) BigButton("Încearcă aplicația în simulare", Modifier.fillMaxWidth(), height = 44.dp) {
            ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { if (it.profileId == prof.id) it.copy(profileId = SIM_HEAD_ID) else it }) } }
    } else if (prof != null && !prof.verified) Panel { Hint("Profilul «${prof.name}» nu este încă bifat ca verificat cu manualul tipărit («Editează profilul DMX»).", warn = true) }

    if (prof != null && prof.kind == "head" && prof.color > 0 && prof.colors.size > 1 && !prof.simulated) Panel("Culorile roții") {
        val unknown = prof.colors.count { it.name.startsWith(SOLORAY_COLOR_PREFIX) }
        Hint("Manualul numerotează culorile (1–9) fără să spună care e care. Apasă «Arată» la fiecare: proiectorul pune culoarea aceea, iar tu atingi bulina care seamănă cu ce vezi pe perete. Culorile încă nenumite nu sunt folosite – până atunci fasciculul rămâne alb, iar culoarea vine din inelul LED.",
            warn = unknown > 0)
        if (!status.live || !cfg.dmxNode.enabled) Hint("Se vede pe proiector doar cu convertorul activat (Rețea) și după START.")
        for ((i, slot) in prof.colors.withIndex()) {
            if (i == 0) continue
            val known = !slot.name.startsWith(SOLORAY_COLOR_PREFIX)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.surface2).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Culoarea $i", color = C.muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(104.dp))
                    Text(if (known) slot.name else "nenumită", color = if (known) C.text else C.warn, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Chip("Arată", false) {
                        aim(MhProgram.HOME)
                        raw = mapOf(fx.address + prof.color - 1 to slot.dmx); ShowController.dmxOverride = raw
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for ((rgb, name) in WHEEL_NAMES) Box(Modifier.size(26.dp).clip(CircleShape).background(rgbColor(rgb))
                        .border(if (known && slot.rgb == rgb) 3.dp else 1.dp, if (known && slot.rgb == rgb) C.text else C.border, CircleShape)
                        .clickable { updProf(prof.id) { p -> p.copy(colors = p.colors.mapIndexed { j, c -> if (j == i) c.copy(name = name, rgb = rgb) else c }) } })
                }
            }
        }
        if (raw.isNotEmpty()) BigButton("Gata, oprește proba", Modifier.fillMaxWidth(), height = 42.dp) { stopRaw() }
    }

    if (prof != null && prof.kind == "head") {
        Panel("Calibrarea unghiurilor de proiecție") {
            Hint("1. «Arată centrul», apoi reglează Pan / Tilt centru până când fasciculul bate unde vrei să fie mijlocul. 2. Setează cât are voie să se miște (±). 3. «Arată limitele» plimbă capul pe marginea zonei permise. Capul nu iese niciodată din această zonă.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Arată centrul", Modifier.weight(1f), height = 46.dp) { aim(MhProgram.HOME) }
                BigButton("Arată limitele", Modifier.weight(1f), height = 46.dp) { aim(MhProgram.CIRCLE) }
            }
            LabeledSlider("Pan centru", fx.panCenterDeg, 0f..prof.panRangeDeg, "${fx.panCenterDeg.toInt()}°") { v -> updFx { it.copy(panCenterDeg = v) } }
            LabeledSlider("Tilt centru", fx.tiltCenterDeg, 0f..fx.tiltRange(prof), "${fx.tiltCenterDeg.toInt()}°") { v -> updFx { it.copy(tiltCenterDeg = v) } }
            LabeledSlider("Limită pan ±", fx.panSpanDeg, 0f..180f, "±${fx.panSpanDeg.toInt()}°") { v -> updFx { it.copy(panSpanDeg = v) } }
            LabeledSlider("Limită tilt ±", fx.tiltSpanDeg, 0f..130f, "±${fx.tiltSpanDeg.toInt()}°") { v -> updFx { it.copy(tiltSpanDeg = v) } }
            LabeledSlider("Viteză maximă pan", fx.maxPanSpeed.toFloat(), 30f..300f, "${fx.maxPanSpeed.toInt()}°/s") { v -> updFx { it.copy(maxPanSpeed = v) } }
            LabeledSlider("Viteză maximă tilt", fx.maxTiltSpeed.toFloat(), 20f..200f, "${fx.maxTiltSpeed.toInt()}°/s") { v -> updFx { it.copy(maxTiltSpeed = v) } }
            LabeledSlider("Intensitate maximă", fx.maxDimmer, 0.05f..1f, "${(fx.maxDimmer * 100).toInt()}%") { v -> updFx { it.copy(maxDimmer = v) } }
            if (prof.focus > 0) LabeledSlider("Focus (claritatea modelului pe perete)", fx.focus, 0f..1f, "${(fx.focus * 100).toInt()}%") { v -> updFx { it.copy(focus = v) } }
            ToggleRow("Inversează pan", "Pentru aparatul montat în oglindă", fx.invertPan) { v -> updFx { it.copy(invertPan = v) } }
            ToggleRow("Inversează tilt", checked = fx.invertTilt) { v -> updFx { it.copy(invertTilt = v) } }
            if (!status.live) Hint("Luminile nu sunt pornite: mișcările se văd doar pe desenul camerei.")
        }
        Panel("Poziții preferate") {
            Hint("Du fasciculul cu degetul pe un loc bun – tavan, un perete, podeaua – și salvează-l cu un nume. Pozițiile apar în Mai multe → Party Studio → Manual și sunt folosite de mișcarea «Tur».")
            XyPad(m.x, m.y) { x, y -> point(x, y) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextInput("Nume (ex. Tavan)", posName, Modifier.weight(1f)) { posName = it.take(18) }
                BigButton("Salvează", Modifier.width(110.dp), height = 50.dp, enabled = fx.positions.size < 8) {
                    val nm = posName.trim().ifEmpty { "Poziția ${fx.positions.size + 1}" }
                    updFx { it.copy(positions = it.positions.filter { p -> p.name != nm } + SavedPos(nm, m.x, m.y)) }; posName = ""
                }
            }
            for (p in fx.positions) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.surface2).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Chip("Arată", false) { point(p.x, p.y) }
                Chip("✕", false, Modifier.padding(start = 6.dp)) { updFx { it.copy(positions = it.positions.filter { q -> q.name != p.name }) } }
            }
            if (cfg.fixtures.size > 1 && fx.positions.isNotEmpty()) BigButton("Copiază în oglindă la celelalte proiectoare", Modifier.fillMaxWidth(), height = 44.dp) {
                ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, o -> if (i == sel) o else o.copy(positions = fx.positions.map { p -> if (o.side != fx.side) p.copy(x = -p.x) else p }) }) }
                msg = "Pozițiile au fost copiate."
            }
            if (msg.isNotEmpty()) Text(msg, color = C.ok, fontSize = 12.sp)
        }
        Panel("Zonă fără lumină") {
            ToggleRow("Stinge fasciculul într-o zonă", "De exemplu canapelele: lumina nu ajunge în ochii oamenilor", fx.avoid != null) { v -> updFx { it.copy(avoid = if (v) Zone() else null) } }
            fx.avoid?.let { z ->
                Hint("Zona se dă în aceleași coordonate ca pătratul de mai sus: -100% = stânga / jos, +100% = dreapta / sus. Când fasciculul trece prin ea, lumina se stinge și se reaprinde la ieșire.")
                LabeledSlider("Stânga", z.x0, -1f..1f, "${(z.x0 * 100).toInt()}%") { v -> updFx { it.copy(avoid = z.copy(x0 = v)) } }
                LabeledSlider("Dreapta", z.x1, -1f..1f, "${(z.x1 * 100).toInt()}%") { v -> updFx { it.copy(avoid = z.copy(x1 = v)) } }
                LabeledSlider("Jos", z.y0, -1f..1f, "${(z.y0 * 100).toInt()}%") { v -> updFx { it.copy(avoid = z.copy(y0 = v)) } }
                LabeledSlider("Sus", z.y1, -1f..1f, "${(z.y1 * 100).toInt()}%") { v -> updFx { it.copy(avoid = z.copy(y1 = v)) } }
                if (z.contains(m.x, m.y)) Hint("Poziția de acum este în zonă: fasciculul este stins.", warn = true)
            }
        }
    }
    if (prof != null) Panel("Găsește canalele (valori DMX brute)") {
        Hint("Mișcă un cursor și urmărește ce face aparatul, apoi atinge ✎ și spune-i aplicației ce funcție are canalul. La roțile de culori, gobo și prismă, oprește cursorul pe fiecare poziție și apasă «Memorează». Atenție la pan / tilt: valorile brute ocolesc limitele de mișcare.", warn = true)
        if (!status.live || !cfg.dmxNode.enabled) Hint("Valorile ajung la aparat doar cu convertorul activat (Rețea) și după START.")
        for (ch in 1..prof.channels) {
            val abs = fx.address + ch - 1
            val role = FixtureRoles.of(prof, ch)
            val v = raw[abs] ?: 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f)) {
                    LabeledSlider("Canal $ch (DMX $abs) · ${role?.label ?: "—"}", v.toFloat(), 0f..255f, "$v") { nv -> raw = raw + (abs to nv.toInt()); ShowController.dmxOverride = raw }
                }
                Chip("✎", false) { roleFor = ch }
            }
            when (ch) {
                prof.color -> BigButton("Memorează $v ca poziție de culoare (${prof.colors.size} salvate)", Modifier.fillMaxWidth(), height = 40.dp) {
                    updProf(prof.id) { p -> p.copy(colors = p.colors + WheelSlot("Culoare ${p.colors.size + 1}", v)) } }
                prof.gobo -> BigButton("Memorează $v ca poziție de gobo (${prof.gobos.size} salvate)", Modifier.fillMaxWidth(), height = 40.dp) {
                    updProf(prof.id) { p -> p.copy(gobos = p.gobos + WheelSlot(if (p.gobos.isEmpty()) "Deschis" else "Gobo ${p.gobos.size}", v)) } }
                prof.prism -> BigButton("Memorează $v ca poziție de prismă (${prof.prisms.size} salvate)", Modifier.fillMaxWidth(), height = 40.dp) {
                    updProf(prof.id) { p -> p.copy(prisms = p.prisms + WheelSlot(if (p.prisms.isEmpty()) "Fără prismă" else "Prismă ${p.prisms.size}", v)) } }
                prof.ring -> BigButton("Memorează $v ca poziție a inelului (${prof.rings.size} salvate)", Modifier.fillMaxWidth(), height = 40.dp) {
                    updProf(prof.id) { p -> p.copy(rings = p.rings + WheelSlot(if (p.rings.isEmpty()) "Stins" else "Inel ${p.rings.size}", v, if (p.rings.isEmpty()) 0 else 0xFFFFFF)) } }
                prof.shutter -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("$v = deschis", Modifier.weight(1f), height = 40.dp) { updProf(prof.id) { it.copy(shutterOpen = v) } }
                    BigButton("$v = închis", Modifier.weight(1f), height = 40.dp) { updProf(prof.id) { it.copy(shutterClosed = v) } }
                }
                prof.reset -> BigButton("$v = valoarea de reset", Modifier.fillMaxWidth(), height = 40.dp) { updProf(prof.id) { it.copy(resetValue = v) } }
            }
        }
        if (prof.colors.isNotEmpty() || prof.gobos.isNotEmpty()) Hint("Numele și culoarea fiecărei poziții memorate se schimbă în «Editează profilul DMX». Prima poziție de gobo trebuie să fie cea deschisă (fără model), prima de prismă «fără prismă».")
        BigButton("Oprește testul de canale", Modifier.fillMaxWidth(), height = 44.dp, enabled = raw.isNotEmpty()) { stopRaw() }
    }
    if (prof != null && prof.reset > 0 && !prof.simulated) Panel("Reset aparat") {
        Hint("Aparatul își reface singur pozițiile motoarelor (se rotește complet, cu zgomot, cam jumătate de minut). Folosește doar dacă a rămas strâmb. Niciun show nu trimite această comandă.", warn = true)
        BigButton("Reset ${fx.name}", Modifier.fillMaxWidth(), color = C.danger, height = 44.dp, enabled = status.live && cfg.dmxNode.enabled) { resetAsk = true }
        if (!status.live) Hint("Are nevoie de START.")
    }
    if (prof != null) DmxMonitor(fx, prof, raw)

    if (showProfile && prof != null) ProfileEditor(prof) { showProfile = false }
    if (roleFor > 0 && prof != null) AlertDialog(onDismissRequest = { roleFor = 0 }, containerColor = C.surface, title = { Text("Ce face canalul $roleFor?", fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ButtonGrid(listOf("" to "Nimic / nu știu") + FixtureRoles.ALL.map { it.key to it.label }, FixtureRoles.of(prof, roleFor)?.key ?: "") { key ->
                    val ch = roleFor
                    updProf(prof.id) { FixtureRoles.assign(it, ch, key.ifEmpty { null }) }; roleFor = 0
                }
            }
        }, confirmButton = { TextButton({ roleFor = 0 }) { Text("Închide") } })
    if (resetAsk) AlertDialog(onDismissRequest = { resetAsk = false }, containerColor = C.surface, title = { Text("Reset ${fx.name}?", color = C.warn) },
        text = { Text("Aparatul se va roti complet și va sta stins până termină. Nu sta în fața lui.", color = C.text) },
        confirmButton = { TextButton({ stopRaw(); ShowController.resetFixture(sel); resetAsk = false }) { Text("Reset", color = C.warn) } },
        dismissButton = { TextButton({ resetAsk = false }) { Text("Renunță") } })
}

/** The values the app is generating for one fixture, channel by channel (a few times a second). */
@Composable
private fun DmxMonitor(fx: FixtureCfg, prof: FixtureProfile, raw: Map<Int, Int>) {
    var values by remember { mutableStateOf(IntArray(0)) }
    LaunchedEffect(fx.address, prof.channels, raw) {
        while (true) {
            val d = ShowController.frame.value.dmx
            values = IntArray(prof.channels) { ch -> val i = fx.address - 1 + ch; raw[i + 1] ?: if (i in d.indices) d[i].toInt() and 0xFF else 0 }
            delay(200)
        }
    }
    Panel("Monitor DMX · ${fx.name}") {
        Hint(if (prof.simulated) "Valorile simulate (nu se transmit)." else "Valorile pe care aplicația le generează acum pentru acest aparat.")
        for (row in (1..prof.channels).chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (ch in row) {
                val v = values.getOrElse(ch - 1) { 0 }
                Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(C.surface2).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$ch · ${FixtureRoles.of(prof, ch)?.label ?: "—"}", color = C.muted, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Text("$v", color = if (v > 0) C.cyan else C.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
            if (row.size == 1) Box(Modifier.weight(1f))
        }
    }
}

/** The whole DMX table of a fixture type: one number per function, and the values of its wheels. */
@Composable
private fun ProfileEditor(prof: FixtureProfile, onClose: () -> Unit) {
    fun upd(f: (FixtureProfile) -> FixtureProfile) = ShowController.editConfig { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { if (it.id == prof.id) f(it) else it }) }
    @Composable fun triple(vararg cells: @Composable (Modifier) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (c in cells) c(Modifier.weight(1f)) }
    @Composable fun wheel(title: String, slots: List<WheelSlot>, coloured: Boolean, first: String, set: (FixtureProfile, List<WheelSlot>) -> FixtureProfile) {
        Text(title, color = C.muted, fontSize = 12.sp)
        slots.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextInput("Nume", s.name, Modifier.weight(1.5f)) { v -> upd { p -> set(p, slots.mapIndexed { j, c -> if (j == i) c.copy(name = v.take(16)) else c }) } }
                IntInput("DMX", s.dmx, Modifier.weight(1f)) { v -> upd { p -> set(p, slots.mapIndexed { j, c -> if (j == i) c.copy(dmx = v.coerceIn(0, 255)) else c }) } }
                if (coloured) Box(Modifier.size(30.dp).clip(CircleShape).background(rgbColor(s.rgb)).border(1.dp, C.border, CircleShape).clickable {
                    val next = BASIC_COLORS[(BASIC_COLORS.indexOf(s.rgb) + 1).mod(BASIC_COLORS.size)]
                    upd { p -> set(p, slots.mapIndexed { j, c -> if (j == i) c.copy(rgb = next) else c }) } })
                Chip("✕", false) { upd { p -> set(p, slots.filterIndexed { j, _ -> j != i }) } }
            }
        }
        BigButton("+ Adaugă", Modifier.fillMaxWidth(), height = 38.dp) { upd { p -> set(p, slots + WheelSlot(if (slots.isEmpty()) first else "${slots.size + 1}", 0)) } }
    }
    AlertDialog(onDismissRequest = onClose, containerColor = C.surface, title = { Text(prof.name, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Hint("Numărul canalului pentru fiecare funcție (0 = nu există), exact ca în tabelul DMX din manual.")
                if (prof.notes.isNotEmpty()) Hint(prof.notes, warn = !prof.ready)
                TextInput("Nume", prof.name, Modifier.fillMaxWidth()) { v -> upd { it.copy(name = v.take(48)) } }
                triple({ IntInput("Canale", prof.channels, it) { v -> upd { p -> p.copy(channels = v.coerceIn(1, 64)) } } },
                    { IntInput("Pan", prof.pan, it) { v -> upd { p -> p.copy(pan = v) } } },
                    { IntInput("Pan fin", prof.panFine, it) { v -> upd { p -> p.copy(panFine = v) } } })
                triple({ IntInput("Tilt", prof.tilt, it) { v -> upd { p -> p.copy(tilt = v) } } },
                    { IntInput("Tilt fin", prof.tiltFine, it) { v -> upd { p -> p.copy(tiltFine = v) } } },
                    { IntInput("Viteză", prof.speed, it) { v -> upd { p -> p.copy(speed = v) } } })
                triple({ IntInput("Dimmer", prof.dimmer, it) { v -> upd { p -> p.copy(dimmer = v) } } },
                    { IntInput("Shutter", prof.shutter, it) { v -> upd { p -> p.copy(shutter = v) } } },
                    { IntInput("Culoare", prof.color, it) { v -> upd { p -> p.copy(color = v) } } })
                triple({ IntInput("Gobo", prof.gobo, it) { v -> upd { p -> p.copy(gobo = v) } } },
                    { IntInput("Prismă", prof.prism, it) { v -> upd { p -> p.copy(prism = v) } } },
                    { IntInput("Focus", prof.focus, it) { v -> upd { p -> p.copy(focus = v) } } })
                triple({ IntInput("Inel (1 canal)", prof.ring, it) { v -> upd { p -> p.copy(ring = v) } } },
                    { IntInput("Reset", prof.reset, it) { v -> upd { p -> p.copy(reset = v) } } },
                    { IntInput("Val. reset", prof.resetValue, it) { v -> upd { p -> p.copy(resetValue = v.coerceIn(0, 255)) } } })
                triple({ IntInput("Inel roșu", prof.ringR, it) { v -> upd { p -> p.copy(ringR = v) } } },
                    { IntInput("Inel verde", prof.ringG, it) { v -> upd { p -> p.copy(ringG = v) } } },
                    { IntInput("Inel albastru", prof.ringB, it) { v -> upd { p -> p.copy(ringB = v) } } })
                triple({ FloatInput("Pan total °", prof.panRangeDeg, it) { v -> upd { p -> p.copy(panRangeDeg = v.coerceIn(1f, 720f)) } } },
                    { FloatInput("Tilt total °", prof.tiltRangeDeg, it) { v -> upd { p -> p.copy(tiltRangeDeg = v.coerceIn(1f, 360f)) } } },
                    { FloatInput("Reset: sec.", prof.resetHoldS, it) { v -> upd { p -> p.copy(resetHoldS = v.coerceIn(1f, 15f)) } } })
                triple({ IntInput("Shutter deschis", prof.shutterOpen, it) { v -> upd { p -> p.copy(shutterOpen = v.coerceIn(0, 255)) } } },
                    { IntInput("Shutter închis", prof.shutterClosed, it) { v -> upd { p -> p.copy(shutterClosed = v.coerceIn(0, 255)) } } },
                    { IntInput("Strobe lent", prof.strobeSlow, it) { v -> upd { p -> p.copy(strobeSlow = v.coerceIn(0, 255)) } } })
                triple({ IntInput("Strobe rapid", prof.strobeFast, it) { v -> upd { p -> p.copy(strobeFast = v.coerceIn(0, 255)) } } },
                    { IntInput("Viteză max.", prof.speedFastest, it) { v -> upd { p -> p.copy(speedFastest = v.coerceIn(0, 255)) } } },
                    { IntInput("Viteză min.", prof.speedSlowest, it) { v -> upd { p -> p.copy(speedSlowest = v.coerceIn(0, 255)) } } })
                wheel("Roata de culori (atinge cercul pentru culoare)", prof.colors, true, "Alb") { p, l -> p.copy(colors = l) }
                wheel("Roata de gobo-uri (prima = deschis)", prof.gobos, false, "Deschis") { p, l -> p.copy(gobos = l) }
                wheel("Prismă (prima = fără prismă)", prof.prisms, false, "Fără prismă") { p, l -> p.copy(prisms = l) }
                wheel("Inel LED pe un canal (prima = stins)", prof.rings, true, "Stins") { p, l -> p.copy(rings = l) }
                ToggleRow("Profil verificat cu manualul", checked = prof.verified) { v -> upd { it.copy(verified = v) } }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Gata") } })
}
