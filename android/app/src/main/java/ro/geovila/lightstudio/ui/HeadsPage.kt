package ro.geovila.lightstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.HeadFxLib
import ro.geovila.lightstudio.core.HeadReach
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.SOLORAY_COLOR_PREFIX
import ro.geovila.lightstudio.core.backDeg
import ro.geovila.lightstudio.core.floorReachable
import ro.geovila.lightstudio.core.reachHeads
import ro.geovila.lightstudio.core.roomReady

/**
 * The moving heads on their own page: a gallery of looks, like the effects of the LED wall.
 * "Urmează petrecerea" leaves them to the party; every other look takes them over.
 */
@Composable
fun HeadsScreen() {
    val ctx = LocalContext.current
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val other by ShowController.otherController.collectAsState()
    val frameS = ShowController.frame.collectAsState()
    val starter = rememberStarter()
    val look = HeadFxLib.byId(st.headFx)
    val looks = HeadFxLib.list.filter { (!it.strobe || cfg.safety.strobeAllowed) && (it.id != "room" || roomReady(cfg)) }
    val sim = cfg.fixtures.isNotEmpty() && cfg.fixtures.all { cfg.profile(it.profileId)?.simulated == true }

    var setup by remember { mutableStateOf(false) }                      // the set-up is open: nothing else on the page
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Heads", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        val (dot, line) = when {
            !status.live && other != null -> C.warn to "Luminile sunt controlate de pe $other"
            !status.live -> C.muted to "Previzualizare · apasă START"
            !cfg.dmxNode.enabled -> C.warn to "Convertorul DMX este oprit (Setări)"
            !status.wifi -> C.warn to "Fără Wi-Fi · aștept reconectarea"
            sim -> C.muted to "Proiectoare de probă (simulare)"
            status.dmxOnline -> C.ok to "Convertorul DMX răspunde"
            status.dmxSeenS < 0f -> C.warn to "Convertorul DMX (${cfg.dmxNode.ip}) nu a răspuns încă"
            else -> C.warn to "Convertorul DMX nu mai răspunde"
        }
        StatusDot(line, dot)
        if (!setup) RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side }, height = 150.dp, floor = cfg.fixtures.map { it.onFloor }, pans = cfg.fixtures.map { it.panSpanDeg })

        if (!status.live) BigButton(if (other != null) "Preia luminile" else "Start", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { starter.start() }
        else if (st.blackout) BigButton("Aprinde luminile", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.blackout(false) }

        if (st.duo.isNotEmpty()) Hint("Acum merge un efect comun cu panourile. Dacă alegi ceva la «Doar heads», capetele se despart de perete.")
        if (look.auto && st.mode == Mode.CHALET && !cfg.safety.movingHeadsInChalet)
            Hint("În modul Relax capetele stau stinse. Alege mai jos un efect, de exemplu 🕺 Club, sau pornește petrecerea.", warn = true)
        if (status.live && !st.noMusic && !look.auto && look.program != ro.geovila.lightstudio.core.MhProgram.HOME && ShowController.frame.collectAsState().value.silent)
            Hint("Nu aud muzică, de aceea capetele sunt stinse. Pornește muzica și intră pe ritm.", warn = true)
        if (!setup) WheelWizard()
        if (!setup && !sim) TogetherPanel()
        HeadSetup { setup = it }
        if (setup) return@Column

        Panel {
            ToggleRow("Heads pornite", "Oprit = doar peretele LED", st.headsEnabled) { v -> ShowController.setState { it.copy(headsEnabled = v) } }
            LabeledSlider("Luminozitate", st.headsLevel, 0.05f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
            LabeledSlider("Viteza mișcării", st.headsSpeed, 0f..1f, "${(st.headsSpeed * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsSpeed = v) } }
            Hint("La refren și la drop capetele merg singure de două ori mai repede. Peste 70% fac asta mai des, sub 30% deloc.")
            ToggleRow("Am mașină de ceață", "Oprit: modele mari pe pereți și tavan. Pornit: și raze simple, care se văd în aer", cfg.haze) { v -> ShowController.editConfig { it.copy(haze = v) } }
        }
        Panel("Panouri + Heads împreună") { DuoCards(grid = true) }
        Panel("Cât de departe se mișcă") {
            val reach = HeadReach.of(cfg)
            val floorOk = floorReachable(cfg)
            var floorAsked by remember { mutableStateOf(false) }
            ChipGroup(HeadReach.entries.map { it to it.label }, reach) { r ->
                floorAsked = r == HeadReach.ROOM && !floorOk
                if (!floorAsked) ShowController.editConfig { reachHeads(it, r) } }
            Hint(when (reach) {
                HeadReach.ROOM -> "Tavan, pereți și podea. Când trece prin dreptul ochilor, lumina se stinge o clipă și se reaprinde pe podea."
                HeadReach.WALLS -> "Se rotesc complet și trec de la un perete la altul, pe deasupra capetelor."
                HeadReach.CEILING -> "Mișcare mică, doar pe tavan."
                null -> "Acum sunt setate ca agățate sus. Dacă stau pe podea, alege una dintre variante."
            })
            if (floorAsked && !floorOk) Hint(if (cfg.fixtures.any { it.tiltMeasured }) "Aparatele tale nu se apleacă destul ca să bată pe podea din locul în care stau. Ca să ajungă acolo, trebuie agățate sus, cu capul în jos."
                else "Pentru podea, măsoară întâi înclinarea la «Setarea capetelor», mai sus.", warn = true)
            ToggleRow("Nu lumina spre cei care dansează", "Doar tavanul, peretele din spatele aparatelor și podeaua", cfg.guardDance) { v -> ShowController.editConfig { it.copy(guardDance = v) } }
            if (cfg.guardDance && reach != null && cfg.fixtures.any { it.onFloor && it.backDeg() == null }) Hint("Până arăți locurile la «Setarea capetelor» nu știu unde e peretele din spate, așa că lumina rămâne aproape de tavan.")
        }
        Panel("Doar heads") {
            ButtonGrid(looks.map { it.id to it.label }, look.id) { v -> ShowController.setState { it.copy(headFx = v, headsEnabled = true) } }
        }
        if (!look.auto) Panel("Culoare") {
            PaletteRow(st.headPalette) { v -> ShowController.setState { it.copy(headPalette = v) } }
            Hint("Automat = aceeași culoare ca panourile.")
        }
        Hint("La prima pornire stai la o parte: aparatele se mișcă imediat. Limitele de mișcare se reglează în Setări → Proiectoare.", warn = true)
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * Wall and heads hang on different controllers, and one of them may be seen a little later.  Both flash together here, and
 * the owner says which one comes first until they come as one.
 */
@Composable
fun TogetherPanel() {
    val cfg by ShowController.config.collectAsState(); val status by ShowController.status.collectAsState(); val on by ShowController.twin.collectAsState()
    DisposableEffect(Unit) { onDispose { ShowController.twinTest(false) } }
    val ms = cfg.headsOffsetMs
    val now = when { ms > 0 -> "Panourile așteaptă $ms ms după capete."; ms < 0 -> "Capetele așteaptă ${-ms} ms după panouri."; else -> "Nimeni nu așteaptă: pornesc în aceeași clipă." }
    Panel("Potrivire panouri + capete") {
        if (!on) {
            Hint("Panourile și capetele merg pe drumuri diferite, așa că unele se pot vedea puțin mai târziu. Proba le face să clipească împreună, alb, cam o dată pe secundă. $now")
            BigButton("⏱  Pornește proba", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp, enabled = status.live && cfg.dmxNode.enabled) { ShowController.twinTest(true) }
            if (!status.live) Hint("Apasă întâi Start.")
        } else {
            Text("Cine clipește primul?", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            BigButton("Panourile", Modifier.fillMaxWidth(), height = 52.dp) { ShowController.shiftHeads(ms + 20) }
            BigButton("Capetele", Modifier.fillMaxWidth(), height = 52.dp) { ShowController.shiftHeads(ms - 20) }
            BigButton("Clipesc odată ✓", Modifier.fillMaxWidth(), color = C.violet, height = 52.dp) { ShowController.twinTest(false) }
            LabeledSlider("Reglaj fin", ms.toFloat(), -ShowController.MOST_OFFSET_MS.toFloat()..ShowController.MOST_OFFSET_MS.toFloat(), "$ms ms") { v -> ShowController.shiftHeads(Math.round(v / 5f) * 5) }
            Hint("$now Capetele au nevoie de vreo 3 secunde ca să se așeze. Dacă nu ești sigur, filmează cu încetinitorul (Slow motion): se vede ușor cine e primul.")
        }
    }
}

/**
 * The manual of the heads does not say which colours its nine filters are.  The heads show them one after the other and
 * the owner taps what the ceiling shows; from then on the heads can wear the colours of the wall.
 */
@Composable
private fun WheelWizard() {
    val cfg by ShowController.config.collectAsState()
    val st by ShowController.state.collectAsState()
    val status by ShowController.status.collectAsState()
    val prof = cfg.fixtures.firstNotNullOfOrNull { f -> cfg.profile(f.profileId)?.takeIf { it.kind == "head" && it.color > 0 && it.colors.size > 1 && !it.simulated } } ?: return
    var step by remember { mutableIntStateOf(0) }            // 0 = closed, otherwise the slot of the wheel being shown
    var before by remember { mutableStateOf("auto") }
    fun close(next: String) { step = 0; ShowController.dmxOverride = null; ShowController.setState { it.copy(headFx = next) } }
    LaunchedEffect(step) {
        if (step in 1 until prof.colors.size)
            ShowController.dmxOverride = cfg.fixtures.filter { it.profileId == prof.id }.associate { it.address + prof.color - 1 to prof.colors[step].dmx }
    }
    DisposableEffect(Unit) { onDispose { if (step > 0) close(before) } }
    val unknown = prof.colors.count { it.name.startsWith(SOLORAY_COLOR_PREFIX) }

    if (step == 0) {
        if (unknown > 0) Panel("Culorile capetelor") {
            Hint("Aplicația nu știe încă ce culori au filtrele aparatelor, așa că lumina rămâne albă. Le învață o singură dată, în circa un minut; apoi capetele iau culoarea panourilor.", warn = true)
            BigButton("🎨  Învață culorile", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp, enabled = status.live && cfg.dmxNode.enabled) {
                before = st.headFx; step = 1
                ShowController.setState { it.copy(headFx = "spot", headsEnabled = true, blackout = false) }
            }
            if (!status.live) Hint("Apasă întâi Start.")
        }
        return
    }
    fun next() { if (step + 1 < prof.colors.size) step++ else close("club") }
    Panel("Culoarea $step din ${prof.colors.size - 1}") {
        Text("Ce culoare vezi pe tavan?", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        ButtonGrid(WHEEL_NAMES + (0xFFFFFF to "Alb"), null as Int?, colors = { rgbColor(it) }) { rgb ->
            val name = (WHEEL_NAMES + (0xFFFFFF to "Alb")).first { it.first == rgb }.second; val slot = step
            ShowController.editConfig { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { p ->
                if (p.id != prof.id) p else p.copy(colors = p.colors.mapIndexed { j, s -> if (j == slot) s.copy(name = name, rgb = rgb) else s }) }) }
            next()
        }
        BigButton("Sar peste", Modifier.fillMaxWidth(), height = 44.dp) { next() }
        BigButton("Oprește", Modifier.fillMaxWidth(), height = 44.dp) { close(before) }
    }
}
