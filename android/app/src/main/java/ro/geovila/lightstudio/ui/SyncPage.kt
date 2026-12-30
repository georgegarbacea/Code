package ro.geovila.lightstudio.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.Effects
import ro.geovila.lightstudio.core.Feedback
import ro.geovila.lightstudio.core.LatencyGuess
import ro.geovila.lightstudio.core.LevelsShow
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.ShowGenre
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.SongReport
import ro.geovila.lightstudio.core.Sync2Preset
import ro.geovila.lightstudio.core.Sync2Settings
import ro.geovila.lightstudio.core.Sync2View

private val SOFT = Color(0xFF232838)
private val LEVELS = listOf("liniște", "emoțional", "chill", "încălzire", "groove", "dans", "club", "energie mare", "drop", "vârf de festival")
internal fun ShowState.onSync2() = mode == Mode.DJ && duo == Duos.SYNC2 && !blackout
private fun signed(v: Float) = (if (v > 0f) "+" else "") + "%.0f".format(v)

/**
 * One tap starts Super Sync 2.0.  Whether it may flash fast where the music is strongest is asked about every time: that is
 * no taste but a question of who is in the room.
 */
@Composable
internal fun rememberSyncStart(run: Boolean = true, after: () -> Unit = {}): () -> Unit {
    val starter = rememberStarter(); var ask by remember { mutableStateOf(false) }
    fun go(max: Boolean) { ask = false; ShowController.superSync2(max); if (run && !ShowController.status.value.live) starter.begin(); after() }
    if (ask) FastFlashDialog({ go(true) }, { go(false) }) { ask = false }
    return { val st = ShowController.state.value; if (ShowController.config.value.guestMode) go(false) else go(st.syncMax && st.onSync2() || ShowController.maxWanted()) }
}

@Composable
internal fun FastFlashDialog(yes: () -> Unit, no: () -> Unit, close: () -> Unit) {
    val minutes = ShowController.config.value.safety.maxMinutes
    AlertDialog(onDismissRequest = close, containerColor = C.surface,
        title = { Text("⚡ La maxim când ritmul e puternic?", color = C.warn) },
        text = { Text("În părțile puternice, panourile și capetele clipesc pe loviturile piesei: până la ${LevelsShow.STORM_A_SECOND.toInt()} clipiri pe secundă.\n\nNu porni dacă în cameră sunt copii, adolescenți sau cineva cu epilepsie ori sensibil la lumini: poate declanșa crize, chiar și la cine nu a mai avut. Alege «Da» doar dacă toți cei din cameră știu și sunt de acord.\n\nDupă ${if (minutes == 60) "o oră" else "$minutes minute"} clipirile rapide se opresc singure, iar showul merge mai departe.", color = C.text) },
        confirmButton = { TextButton(yes) { Text("Da, la maxim", color = C.warn) } }, dismissButton = { TextButton(no) { Text("Fără clipiri rapide") } })
}

/** The door to Super Sync 2.0 on the other pages: one tap starts everything, the next one opens its page. */
@Composable
fun SyncCard(onOpen: () -> Unit) {
    val st by ShowController.state.collectAsState(); val status by ShowController.status.collectAsState(); val start = rememberSyncStart(after = onOpen)
    val frameS = ShowController.frame.collectAsState(); val on = st.onSync2()
    val line by remember { derivedStateOf { frameS.value.sync2?.let { "${it.section.label} · energie ${it.energy / 5 * 5}" } } }
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(Color(0xFF2A1F5C), Color(0xFF13283F)))).border(1.dp, if (on) C.cyan else C.violet.copy(alpha = 0.6f), shape).clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("SUPER SYNC 2.0", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(if (on) line ?: "Merge" else "Regizorul de lumini: panouri și capete, după piesă", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (on && status.live) Text("›", color = Color.White, fontSize = 24.sp)
        else Chip("Pornește", true) { start() }
    }
}

private enum class SyncTab(val label: String) { SHOW("Show"), WHY("De ce?"), TEST("Probe"), MORE("Avansat") }

/** Super Sync 2.0 on a page of its own: what it hears, how it should be, why it does what it does, and the tools to measure it. */
@Composable
fun SyncScreen(first: Int = 0, onBack: () -> Unit) {
    val ctx = LocalContext.current; val view = LocalView.current
    val st by ShowController.state.collectAsState(); val cfg by ShowController.config.collectAsState(); val status by ShowController.status.collectAsState(); val other by ShowController.otherController.collectAsState()
    val frameS = ShowController.frame.collectAsState(); val start = rememberSyncStart()
    var tab by rememberSaveable { mutableStateOf(SyncTab.entries[first]) }; val scroll = remember(tab) { ScrollState(0) }
    DisposableEffect(Unit) { val was = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = was } }
    Column(Modifier.fillMaxSize()) {
        Hero(wallHeight = 104.dp, logo = 0f)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("←", false) { onBack() }
                Text("Super Sync 2.0", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusDot(when { !status.live && other != null -> "Altă persoană"; !status.live -> "Oprit"; !status.wifi -> "Fără Wi-Fi"; cfg.ledNode.enabled && !status.ledOnline -> "LED nu răspunde"; st.blackout -> "Stins"; else -> "În direct" },
                    if (status.live && status.wifi && (!cfg.ledNode.enabled || status.ledOnline)) C.ok else if (status.live) C.warn else C.muted)
            }
            LivePanel { frameS.value.sync2 }
            SegmentRow(SyncTab.entries.map { it to it.label }, tab) { tab = it }
            Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tab == SyncTab.SHOW) DayNight(st)
                if (status.live && st.onSync2() && st.noMusic) Hint("E ales «Fără muzică»: luminile merg pe ritmul aplicației, nu pe piesă.", warn = true)
                when (tab) {
                    SyncTab.SHOW -> { ShowTab(st, status.live); PartyListPanel(cfg) }
                    SyncTab.WHY -> WhyTab(cfg) { frameS.value.sync2 }
                    SyncTab.TEST -> { TracePanel(status.live && st.onSync2()); FilmPanel(status.live); SongFilePanel() }
                    SyncTab.MORE -> { Styles(st, status.live); MoreTab(st, cfg) }
                }
                Spacer(Modifier.height(4.dp))
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!status.live || !st.onSync2()) BigButton(if (!status.live && other != null) "Preia luminile" else "▶  Pornește Super Sync", Modifier.weight(1f), brush = C.accentCool, height = 50.dp) { start() }
                if (status.live) {
                    BigButton("Stop", Modifier.weight(if (st.onSync2()) 1f else 0.5f), color = C.surface2, height = 50.dp) { ShowController.requestStop(ctx) }
                    if (!st.blackout) BigButton("Blackout", Modifier.weight(if (st.onSync2()) 1.3f else 0.6f), color = Color(0xFF3A1D28), height = 50.dp) { ShowController.blackout(true) }
                }
            }
        }
    }
}

/** Energy as a number and as the line of the last minute, the part of the song, and how near a drop is. */
@Composable
private fun LivePanel(viewOf: () -> Sync2View?) {
    val v by remember { derivedStateOf { viewOf() } }
    val past = remember { FloatArray(TRAIL) { -1f } }; var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { past[n % TRAIL] = viewOf()?.energy?.toFloat() ?: -1f; n++; kotlinx.coroutines.delay(400) } }
    val shape = RoundedCornerShape(18.dp); val s = v; val a = s?.let { rgbColor(it.palette.main) } ?: C.violet; val b = s?.let { rgbColor(it.palette.second) } ?: C.cyan
    Row(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, C.border, shape).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(78.dp)) {
            Text(s?.energy?.toString() ?: "–", color = C.text, fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (s == null) "energie" else LEVELS[s.level - 1], color = C.muted, fontSize = 10.5.sp, lineHeight = 12.sp, maxLines = 2)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s?.section?.label?.replaceFirstChar { it.uppercase() } ?: "Aștept muzica", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(if (s != null && s.bpm > 0f) "${s.bpm.toInt()} BPM" else "", color = C.muted, fontSize = 13.sp, maxLines = 1)
            }
            Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                n.let { now -> val step = size.width / (TRAIL - 1); val line = Path(); val fill = Path(); var open = false; var x0 = 0f
                    for (i in 0 until TRAIL) { val e = past[(now + i) % TRAIL]; val x = i * step; val y = size.height * (1f - 0.96f * e.coerceIn(0f, 100f) / 100f)
                        if (e < 0f) { if (open) { fill.lineTo(x - step, size.height); fill.lineTo(x0, size.height); fill.close() }; open = false }
                        else if (!open) { line.moveTo(x, y); fill.moveTo(x, y); x0 = x; open = true } else { line.lineTo(x, y); fill.lineTo(x, y) } }
                    if (open) { fill.lineTo(size.width, size.height); fill.lineTo(x0, size.height); fill.close() }
                    drawLine(SOFT, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    drawPath(fill, Brush.verticalGradient(listOf(a.copy(alpha = 0.55f), a.copy(alpha = 0.05f)))); drawPath(line, Brush.horizontalGradient(listOf(a, b)), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) }
            }
            Bar("Drop", (s?.dropChance ?: 0) / 100f, if (s == null) "" else if (s.drop != null) "acum: ${s.drop.label}" else "${s.dropChance} %", C.pink)
        }
    }
}
private const val TRAIL = 150

@Composable
private fun Bar(label: String, v: Float, text: String, color: Color, wide: Int = 0) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = C.muted, fontSize = 11.5.sp, lineHeight = 14.sp, maxLines = 1, modifier = if (wide > 0) Modifier.width(wide.dp) else Modifier)
        Canvas(Modifier.weight(1f).height(6.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
            drawRoundRect(SOFT, cornerRadius = r); if (v > 0.01f) drawRoundRect(color, size = androidx.compose.ui.geometry.Size(size.width * v.coerceIn(0f, 1f), size.height), cornerRadius = r) }
        Text(text, color = C.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The one number everything follows: how strongly the music is beating right now. */
@Composable
private fun RhythmLine() {
    val frameS = ShowController.frame.collectAsState(); val f by remember { derivedStateOf { frameS.value.sync2?.force ?: 0 } }; val up by remember { derivedStateOf { frameS.value.sync2?.rise ?: 0 } }
    if (up > 15) Bar("Crescendo", up / 100f, "urcă", C.pink, 96)
    else Bar("Ritmul muzicii", f / 100f, if (f < 12) "lin" else if (f < 40) "domol" else if (f < 75) "viu" else "puternic", if (f < 40) C.cyan else if (f < 75) C.violet else C.pink, 96)
}

/** What the panels hear: twelve parts of the sound from the bass to the cymbals, in the colours they have on the wall, and how they lie there. */
@Composable
private fun SoundLine() {
    val frameS = ShowController.frame.collectAsState(); val now by remember { derivedStateOf { frameS.value.sync2 } }; val v = now ?: return; val parts = v.parts ?: return
    val low = rgbColor(v.palette.main); val voice = rgbColor(v.palette.second); val high = rgbColor(v.palette.accent)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            val gap = 3.dp.toPx(); val w = (size.width - gap * (parts.size - 1)) / parts.size; val r = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
            for ((i, p) in parts.withIndex()) { val q = i / (parts.size - 1f); val h = size.height * (0.08f + 0.92f * p.coerceIn(0, 100) / 100f); val x = i * (w + gap)
                drawRoundRect(SOFT, Offset(x, 0f), androidx.compose.ui.geometry.Size(w, size.height), r); drawRoundRect(if (q < 0.46f) low else if (q < 0.83f) voice else high, Offset(x, size.height - h), androidx.compose.ui.geometry.Size(w, h), r) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { for (x in listOf("bas", "voce", "cinele")) Text(x, color = C.muted, fontSize = 10.5.sp, lineHeight = 12.sp, maxLines = 1) }
        Text("Sunetul pe panouri: ${v.laid}", color = C.text, fontSize = 12.sp, lineHeight = 15.sp)
    }
}

/** When the ear is wrong about a song: one tap, and the phone knows better the next time it is played. */
@Composable
private fun SongPace() {
    val frameS = ShowController.frame.collectAsState(); val now by remember { derivedStateOf { frameS.value.sync2?.wish ?: 0 } }; val soft by remember { derivedStateOf { frameS.value.sync2?.soft == true } }
    SegmentRow(listOf(-1 to "🐢 Mai lin", 0 to "Automat", 1 to "🔥 Mai alert"), now) { ShowController.songPace(it) }
    Hint(when { now < 0 -> "Mișcare lentă la piesa asta."; now > 0 -> "Ritm de club la piesa asta."; soft -> "Ritmul e slab acum: mișcare lentă, lumina merge după voce și acorduri."; else -> "Ritmul e puternic acum: lumina și capetele merg după tobe." } +
        (if (now != 0 && ShowController.config.value.syncMemory) " Țin minte și data viitoare." else if (now == 0) " Dacă nu se potrivește, alege tu." else ""))
}

// ------------------------------------------------------------------------------------------ how it should be
@Composable
private fun ShowTab(st: ShowState, live: Boolean) {
    val s = st.sync2; var said by remember { mutableStateOf<Feedback?>(null) }; var ask by remember { mutableStateOf(false) }; val left by ShowController.maxLeft.collectAsState()
    if (ask) FastFlashDialog({ ask = false; ShowController.syncMax(true) }, { ask = false }) { ask = false }
    Panel(if (s.auto) "Merge singur după muzică" else "Stil ales: ${Sync2Preset.entries.firstOrNull { it.name == s.preset }?.label ?: "Al tău"}") {
        if (s.auto) Hint("Nu ai nimic de ales. Ritm slab: mișcare lentă și lumină mică, la panouri și la capete. Ritm puternic: mai multă mișcare și multă lumină. Se schimbă singur, și în mijlocul piesei.")
        else FlatButton("Înapoi la automat", Modifier.fillMaxWidth()) { ShowController.editSync2 { it.copy(auto = true) } }
        if (st.onSync2() && !ShowController.config.value.guestMode) {
            FlatButton(if (st.syncMax) "⚡ La maxim în părțile puternice: pornit" else "⚡ La maxim în părțile puternice: oprit", Modifier.fillMaxWidth(), selected = st.syncMax) { if (st.syncMax) ShowController.syncMax(false) else if (ShowController.maxWanted()) ShowController.syncMax(true) else ask = true }
            if (live) RhythmLine()
            if (live) SoundLine()
            if (live) MindLine()
            if (st.syncMax && left > 0) Hint("Clipirile rapide se opresc singure în $left min.", warn = true)
            val far = if (s.auto) s.headsMove else s.movement
            LabeledSlider("Mișcarea capetelor", far.toFloat(), 0f..100f, if (far < 15) "abia" else if (far < 50) "fină" else if (far < 80) "vie" else "mare") { x -> ShowController.editSync2 { if (it.auto) it.copy(headsMove = Math.round(x)) else it.copy(movement = Math.round(x)) } }
            Hint("Până pe la jumătate: la ritm slab și mediu capetele plutesc încet și se învârte modelul din rază, ca o floare; la ritm puternic se mișcă și ele, lin, iar la drop mai larg. La capăt: prin toată camera, repede.")
            LabeledSlider("Lumina capetelor la ritm lent", s.headsRest.toFloat(), 0f..100f, if (s.headsRest < 35) "stinsă" else if (s.headsRest < 75) "potrivită" else "puternică") { x -> ShowController.editSync2 { it.copy(headsRest = Math.round(x)) } }
            LabeledSlider("Cât de tare bate culoarea capetelor", s.headsColour.toFloat(), 0f..100f, if (s.headsColour < 45) "stinsă" else if (s.headsColour < 88) "potrivită" else "puternică") { x -> ShowController.editSync2 { it.copy(headsColour = Math.round(x)) } }
            ToggleRow("Alb la dropurile mari", if (s.whiteDrop) "Capetele stau drept în sus și clipesc alb vreo 4 secunde; e cea mai puternică lumină" else "Oprit = la drop capetele clipesc pe rând, stânga-dreapta, în culorile panourilor", s.whiteDrop) { v -> ShowController.editSync2 { it.copy(whiteDrop = v) } }
            if (s.whiteDrop) LabeledSlider("Cât de tare bate albul capetelor", s.headsWhite.toFloat(), 0f..100f, if (s.headsWhite < 30) "stins" else if (s.headsWhite < 70) "potrivit" else "puternic") { x -> ShowController.editSync2 { it.copy(headsWhite = Math.round(x)) } }
            ToggleRow("Seara crește treptat", if (s.evening) "Mai liniștit până pe la 21, cel mai viu în jurul miezului nopții, cald după 2. Acum: ${ro.geovila.lightstudio.core.Evening.label(ro.geovila.lightstudio.core.Evening.hour())}" else "Oprit = la fel la orice oră", s.evening) { v -> ShowController.editSync2 { it.copy(evening = v) } }
            Hint("Capetele se plimbă colorat pe tavan. Cu cursoarele alegi cât să se vadă, ca să nu acopere panourile.")
        }
    }
    Panel("Cum ți se pare acum?") {
        for (row in Feedback.entries.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (f in row) FlatButton(f.label, Modifier.weight(1f), selected = said == f) { ShowController.feedback(f); said = f } }
        LaunchedEffect(said) { if (said != null) { kotlinx.coroutines.delay(1500); said = null } }
        Hint(if (said != null) "Am notat. Se schimbă treptat." else "Regizorul ține minte, pe acest telefon, și se schimbă puțin câte puțin.")
    }
}

/** For whoever wants it differently from what the music asks for: one song, a style, or every slider by hand. */
@Composable
private fun Styles(st: ShowState, live: Boolean) {
    val s = st.sync2
    if (live && st.onSync2() && !ShowController.config.value.guestMode) Panel("Piesa care cântă acum") { SongPace() }
    Panel("Stiluri") {
        Hint("Nu ai nevoie de ele: pe automat, lumina merge după ritm. Sunt aici dacă vrei tu altfel.")
        for (row in Sync2Preset.entries.chunked(3)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in row) { val on = !s.auto && s.preset == p.name; val shape = RoundedCornerShape(14.dp)
            Column(Modifier.weight(1f).fillMaxHeight().clip(shape).background(if (on) Color(0xFF1C1B33) else C.surface).border(if (on) 1.5.dp else 1.dp, if (on) C.violet else SOFT, shape).clickable { ShowController.editSync2 { p.apply(it) } }.padding(horizontal = 10.dp, vertical = 9.dp)) {
                Text(p.label, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(p.hint, color = C.muted, fontSize = 10.5.sp, lineHeight = 13.sp) } }
        }
        if (!s.auto) FlatButton("Înapoi la automat", Modifier.fillMaxWidth()) { ShowController.editSync2 { it.copy(auto = true) } }
    }
    Panel("Reglaje") {
        if (s.auto) Hint("Acum merge pe automat. Dacă muți un cursor, contează cursoarele.")
        @Composable fun slide(label: String, v: Int, set: (Sync2Settings, Int) -> Sync2Settings) = LabeledSlider(label, v.toFloat(), 0f..100f, "$v") { x -> ShowController.editSync2 { set(it, Math.round(x)).copy(auto = false, preset = Sync2Preset.CUSTOM.name) } }
        slide("Intensitatea showului", s.intensity) { o, v -> o.copy(intensity = v) }
        slide("Cât de mult contează basul", s.bass) { o, v -> o.copy(bass = v) }
        slide("Mișcarea capetelor", s.movement) { o, v -> o.copy(movement = v) }
        slide("Varietatea efectelor", s.diversity) { o, v -> o.copy(diversity = v) }
        slide("Schimbarea culorilor", s.colour) { o, v -> o.copy(colour = v) }
        slide("Puterea dropului", s.drop) { o, v -> o.copy(drop = v) }
        slide("Clipiri pe capete", s.white) { o, v -> o.copy(white = v) }
        slide("Cât de încărcat e showul", s.complexity) { o, v -> o.copy(complexity = v) }
    }
    Panel("Ce muzică pui?") {
        ChipGroup(ShowGenre.entries.map { it.name to it.label }, s.genre) { g -> ShowController.editSync2 { it.copy(genre = g) } }
        Hint("Aplicația nu ghicește genul. Pe «Automat» se ia numai după tempo, tobe și tărie.")
    }
}

// ------------------------------------------------------------------------------------------ why
@Composable
private fun WhyTab(cfg: AppConfig, viewOf: () -> Sync2View?) {
    val now by remember { derivedStateOf { viewOf() } }; val status by ShowController.status.collectAsState()
    val v = now ?: run { Panel("Super Sync Analytics") { Hint("Pornește Super Sync și muzica: aici se vede, în timp real, ce aude și ce hotărăște.") }; return }
    Panel("De ce acest efect?") {
        Text(Effects.info(v.effectId).name, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(v.why, color = C.text, fontSize = 13.sp, lineHeight = 18.sp)
        if (v.whyParts.isNotEmpty()) { Text("Punctele lui, față de celelalte efecte", color = C.muted, fontSize = 11.5.sp)
            for ((name, p) in v.whyParts.sortedByDescending { kotlin.math.abs(it.second) }.take(8)) Bar(name, kotlin.math.abs(p) / 20f, signed(p), if (p < 0f) C.danger else C.violet, 88) }
    }
    Panel("Ce se vede acum") {
        Fact("Fond", Effects.info(v.effectId).name); Fact("Ritm", v.rhythm); Fact("Accente", v.accent); Fact("Capete", if (v.flower) "${v.move.label}, lent; se învârte modelul" else v.move.label)
        Fact("Culori", v.palette.name); Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) { for ((c, w) in listOf(v.palette.main to 6f, v.palette.second to 3f, v.palette.accent to 1f)) Box(Modifier.weight(w).fillMaxHeight().background(rgbColor(c))) }
        Bar("Lumină folosită", v.budget / 100f, "${v.budget} %", if (v.budget > 90) C.warn else C.ok, 100); Bar("Repetiție", v.repetition / 100f, "${v.repetition} %", if (v.repetition > 45) C.warn else C.ok, 100)
        Text(v.aspects.entries.joinToString(" · ") { "${it.key} ${it.value}" }, color = C.muted, fontSize = 11.5.sp)
    }
    Panel("Ce aude") {
        Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            for ((i, b) in v.bands.withIndex()) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().height(38.dp)) { val h = size.height * (0.04f + 0.96f * b.coerceIn(0, 100) / 100f); drawRect(if (i < 3) C.pink else if (i < 5) C.violet else C.cyan, Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width, h)) }
                Text(BANDS.getOrElse(i) { "" }, color = C.muted, fontSize = 8.5.sp, maxLines = 1, softWrap = false) } }
        Fact("Tempo", if (v.bpm > 0f) "${v.bpm.toInt()} BPM, sigur ${(100 * v.beatConfidence).toInt()} %" else "încă nu știu"); Fact("Bătaia", "${v.inBar} din măsură · măsura ${v.phraseBar} din frază")
        Fact("Partea piesei", "${v.section.label}, sigur ${v.sectionConfidence} %"); Fact("Energie", "${v.energy} (${if (v.trend > 0.6f) "crește" else if (v.trend < -0.6f) "scade" else "constantă"})")
        Fact("Bas", "${v.bassEnergy} · lovitură ${v.bassTransient}"); Fact("Medii / înalte", "${v.mid} / ${v.high}"); Fact("Ultimul eveniment", v.bassEvent?.label ?: "–")
        if (v.clipping) Hint("Sunetul e prea tare pentru microfon: îndepărtează telefonul de boxă.", warn = true)
    }
    Panel("Viteza") {
        Fact("Comenzi panouri", "%.0f pe secundă".format(status.ledFps)); Fact("Comenzi capete", "%.0f pe secundă".format(status.dmxFps)); Fact("Calcul", "sunet ${v.analysisUs} µs · regie ${v.directorUs} µs")
        val w = LatencyGuess.wall(cfg.ledNode.fps); val h = LatencyGuess.heads(cfg.dmxNode.fps)
        Fact("Întârziere, sunet neașteptat", "≈ $w ms panouri · ≈ $h ms capete"); Hint("Estimări din calcul, nu măsurători. Pe bătăile așteptate lumina pleacă mai devreme. Adevărul îl arată filmul, din «Probe».")
        if (v.flashesHeld > 0) Fact("Fulgerări oprite pentru siguranță", "${v.flashesHeld}")
    }
}
private val BANDS = listOf("sub", "bas", "bas +", "mediu −", "mediu", "mediu +", "înalt", "aer")

@Composable
private fun Fact(name: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(name, color = C.muted, fontSize = 12.5.sp, lineHeight = 16.sp, modifier = Modifier.weight(0.42f)); Text(value, color = C.text, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.58f))
}

// ------------------------------------------------------------------------------------------ tests
/** „Record sync test”: the diary of the show, for a film made at the same time. */
@Composable
private fun TracePanel(ready: Boolean) {
    val ctx = LocalContext.current; val at by ShowController.traceAt.collectAsState(); val file by ShowController.traceFile.collectAsState(); var msg by remember { mutableStateOf("") }
    Panel("Înregistrează proba de sincron") {
        if (at >= 0) {
            Text(if (at < 7) "Clipesc alb, pentru film…" else "Înregistrez… ${ShowController.songClock(at.toFloat())}", color = C.ok, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Hint("Filmează cu alt telefon panourile și capetele, de la început până la sfârșit. Se oprește singură după 15 minute.")
            BigButton("Gata", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.stopTrace() }
        } else {
            Hint("1. Pornește filmarea pe alt telefon.  2. Apasă butonul: luminile clipesc alb de câteva ori.  3. Lasă piesa să cânte.  4. Trimite fișierul și filmul. În fișier sunt ritmul, deciziile și comenzile, fără sunet.")
            BigButton("⏺  Începe proba", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp, enabled = ready) { msg = ""; ShowController.startTrace() }
            if (!ready) Hint("Pornește întâi Super Sync.")
            file?.let { f -> FlatButton("Trimite fișierul (${f.length() / 1024 + 1} KB)", Modifier.fillMaxWidth()) { msg = if (shareTrace(ctx, f)) "" else "Nu am putut pregăti fișierul (trebuie Android 10 sau mai nou)." } }
        }
        if (msg.isNotEmpty()) Hint(msg, warn = true)
    }
}

@Composable
private fun FilmPanel(live: Boolean) {
    val on by ShowController.clickTest.collectAsState(); val cfg by ShowController.config.collectAsState()
    DisposableEffect(Unit) { onDispose { if (ShowController.clickTest.value) ShowController.filmTest(false) } }
    Panel("Cât întârzie lumina?") {
        Hint(if (on) "Clic și lumină albă, în aceeași clipă, cam o dată pe secundă. Filmează 15 secunde cu încetinitorul (240 de cadre), cu telefonul acesta lângă tine: ce se vede între clic și lumină este drumul luminii."
            else "Telefonul face un clic și cere luminilor să se aprindă exact atunci. Un film arată cu cât întârzie panourile și cu cât capetele. Oprește boxa Bluetooth înainte: clicul trebuie să iasă din telefon.")
        BigButton(if (on) "Oprește" else "⏱  Pornește clicul și lumina", Modifier.fillMaxWidth(), color = if (on) C.surface2 else C.violet, height = 48.dp, enabled = live || on) { ShowController.filmTest(!on) }
        if (on) Offsets(cfg) else if (!live) Hint("Apasă întâi Pornește.")
    }
}

/** Which of the two waits for the other; only the difference counts, so one of them is always at zero. */
@Composable
private fun Offsets(cfg: AppConfig) {
    val ms = cfg.headsOffsetMs; val most = ShowController.MOST_OFFSET_MS.toFloat()
    LabeledSlider("Panourile așteaptă", ms.coerceAtLeast(0).toFloat(), 0f..most, "${ms.coerceAtLeast(0)} ms") { v -> ShowController.shiftHeads(Math.round(v / 5f) * 5) }
    LabeledSlider("Capetele așteaptă", (-ms).coerceAtLeast(0).toFloat(), 0f..most, "${(-ms).coerceAtLeast(0)} ms") { v -> ShowController.shiftHeads(-Math.round(v / 5f) * 5) }
}

/** A song from the phone, read in a few seconds: where its drops are, and what the director would do. */
@Composable
private fun SongFilePanel() {
    val p by ShowController.songReading.collectAsState(); val r by ShowController.songReport.collectAsState(); val bad by ShowController.songError.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) ShowController.readSong(u) }
    Panel("Analizează o piesă din telefon") {
        if (p >= 0) { Text("Citesc piesa… $p %", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); FlatButton("Renunț", Modifier.fillMaxWidth()) { ShowController.cancelSong() } }
        else {
            Hint("Alege un fișier audio al tău (MP3, M4A, FLAC, WAV). Aplicația îi face harta: tempo, părți, dropuri. Când piesa cântă în cameră, o recunoaște și pregătește dropul. Fișierul nu e copiat și nu pleacă nicăieri.")
            BigButton("🎵  Alege piesa", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { try { pick.launch(arrayOf("audio/*")) } catch (_: Exception) {} }
        }
        r?.let { SongResult(it) }
        if (bad.isNotEmpty()) Hint(bad, warn = true)
    }
}

/** The songs of tonight, learned before the guests are there. */
@Composable
internal fun PartyListPanel(cfg: AppConfig) {
    val l by ShowController.partyList.collectAsState(); val one by ShowController.songReading.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { u -> if (u.isNotEmpty()) ShowController.preparePartyList(u) }
    Panel("Pregătește petrecerea") {
        val p = l
        if (p?.busy == true) {
            Text("Învăț piesa ${(p.done.size + 1).coerceAtMost(p.count)} din ${p.count}  ·  ${p.total} %", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2); drawRoundRect(C.surface2, cornerRadius = r); drawRoundRect(C.accentCool, size = androidx.compose.ui.geometry.Size((size.width * p.total / 100f).coerceAtLeast(size.height), size.height), cornerRadius = r) }
            if (p.name.isNotEmpty()) Text(p.name, color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Hint("Lasă aplicația deschisă până termină. Luminile pot merge între timp.")
            FlatButton("Oprește", Modifier.fillMaxWidth()) { ShowController.cancelPartyList() }
        } else {
            Hint("Alege piesele de diseară din telefon (MP3, M4A, FLAC, WAV). Super Sync le învață dinainte: basul, crescendo-ul și dropul. Merge numai cu fișiere din telefon, nu cu YouTube. Fișierele nu sunt copiate și nu pleacă nicăieri.")
            BigButton("🎵  Alege piesele", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { if (one < 0) try { pick.launch(arrayOf("audio/*")) } catch (_: Exception) {} }
            if (!cfg.syncMemory) Hint("„Ține minte piesele” e oprit în Avansat. Pornește-l, altfel piesele învățate nu sunt folosite.", warn = true)
        }
        if (p != null && p.done.isNotEmpty()) {
            val ok = p.done.count { it.known }
            if (!p.busy) Text((if (p.stopped) "Oprit. " else "Gata: ") + (if (ok == 1) "o piesă învățată" else "$ok piese învățate") + (if (ok < p.done.size) ", ${p.done.size - ok} nu" else "") + ".", color = if (ok > 0) C.ok else C.warn, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            for (s in p.done.takeLast(if (p.busy) 3 else 40)) Text((if (s.known) "✓ " else "✗ ") + s.name + (if (s.known && s.seconds > 0f) "  ·  %d:%02d".format(java.util.Locale.ROOT, s.seconds.toInt() / 60, s.seconds.toInt() % 60) else "  ·  nu am putut-o învăța"), color = if (s.known) C.muted else C.warn, fontSize = 12.5.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
internal fun SongResult(r: SongReport) {
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        if (r.energy.isEmpty()) return@Canvas
        val w = size.width / r.energy.size
        for ((i, e) in r.energy.withIndex()) { val h = size.height * (0.04f + 0.96f * e / 100f); drawRect(androidx.compose.ui.graphics.lerp(C.cyan, C.pink, e / 100f), Offset(i * w + 1.dp.toPx(), size.height - h), androidx.compose.ui.geometry.Size((w - 2.dp.toPx()).coerceAtLeast(1f), h)) }
        for (d in r.song?.drops ?: r.drops) { val x = size.width * d / (r.energy.size * 15f).coerceAtLeast(1f); drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx()) }
    }
    Hint("Coloanele: energia la fiecare 15 secunde. Linia albă: dropul.")
    Text(r.text(), color = C.text, fontSize = 12.5.sp, lineHeight = 17.sp)
}

// ------------------------------------------------------------------------------------------ the songs it remembers
/** Does it know the song that plays now? */
@Composable
private fun MindLine() {
    val cfg by ShowController.config.collectAsState(); val m by ShowController.songMind.collectAsState(); if (!cfg.syncMemory) return
    Text(when { m.times > 0 -> "🎼 Știu piesa: lumina urmează fiecare lovitură a ei."; m.taped >= 20f -> "🎼 Piesă nouă: o țin minte pentru data viitoare."; else -> "🎼 Ascult dacă știu piesa…" },
        color = if (m.times > 0) C.ok else C.muted, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = if (m.times > 0) FontWeight.SemiBold else FontWeight.Normal)
}

@Composable
private fun MemoryPanel(cfg: AppConfig) {
    val m by ShowController.songMind.collectAsState(); var ask by remember { mutableStateOf(false) }
    Panel("Piesele ținute minte") {
        ToggleRow("Ține minte piesele", "Super Sync le învață singur, în timp ce rulează", cfg.syncMemory) { v -> ShowController.editConfig { it.copy(syncMemory = v) } }
        Hint("Prima oară lumina urmează ce aude. De a doua oară știe dinainte fiecare lovitură și fiecare drop. Pe telefon rămân doar amprenta piesei și momentele loviturilor; sunetul nu se păstrează și nu pleacă nicăieri.")
        Fact("Muzică ținută minte", if (m.count == 0) "încă nimic" else "${if (m.count == 1) "o bucată" else "${m.count} bucăți"}, ${if (m.hours < 1f) "${Math.round(m.hours * 60f)} min" else "%.1f ore".format(m.hours).replace('.', ',')}")
        if (m.count > 0) FlatButton("Uită toate piesele", Modifier.fillMaxWidth()) { ask = true }
    }
    if (ask) AlertDialog({ ask = false }, containerColor = C.surface, title = { Text("Uit toate piesele?") }, text = { Text("Super Sync le învață din nou când le aude.") }, confirmButton = { TextButton({ ShowController.forgetScores(); ask = false }) { Text("Uită", color = C.danger) } }, dismissButton = { TextButton({ ask = false }) { Text("Renunță") } })
}

// ------------------------------------------------------------------------------------------ for those who measure
@Composable
private fun MoreTab(st: ShowState, cfg: AppConfig) {
    val s = st.sync2; val taste by ShowController.taste.collectAsState(); var ask by remember { mutableStateOf(false) }
    @Composable fun slide(label: String, v: Int, to: Float, unit: String, step: Int, set: (Sync2Settings, Int) -> Sync2Settings) = LabeledSlider(label, v.toFloat(), 0f..to, "$v$unit") { x -> ShowController.editSync2 { set(it, Math.round(x / step) * step) } }
    Panel("Timpii") {
        slide("Lumina pornește înaintea bătăii", s.audioOffsetMs, 150f, " ms", 5) { o, v -> o.copy(audioOffsetMs = v) }
        Offsets(cfg)
        slide("Motoarele pornesc mai devreme", s.motionOffsetMs, 300f, " ms", 10) { o, v -> o.copy(motionOffsetMs = v) }
        Hint("Valorile de pornire sunt estimări. Schimbă-le după un film, nu după ureche.")
    }
    Panel("Bătaia") {
        ToggleRow("Motorul nou de sincronizare", if (s.oneClock) "Un singur ceas pentru panouri și capete, lumină la fiecare lovitură de bas" else "Oprit = ca în versiunea 4.8; mișcarea capetelor rămâne după cursorul ei", s.oneClock) { v -> ShowController.editSync2 { it.copy(oneClock = v) } }
        ToggleRow("Prezice bătaia", "Oprit = lumina răspunde numai după ce aude", s.beatPrediction) { v -> ShowController.editSync2 { it.copy(beatPrediction = v) } }
        slide("Cât de sigur trebuie să fie", s.beatConfidence, 100f, " %", 5) { o, v -> o.copy(beatConfidence = v) }
        slide("Mișcare lină a capetelor", s.motionSmoothing, 100f, "", 5) { o, v -> o.copy(motionSmoothing = v) }
        FlatButton("Valorile de la început", Modifier.fillMaxWidth()) { val d = Sync2Settings(); ShowController.editSync2 { it.copy(audioOffsetMs = d.audioOffsetMs, motionOffsetMs = d.motionOffsetMs, beatPrediction = d.beatPrediction, beatConfidence = d.beatConfidence, motionSmoothing = d.motionSmoothing) }; ShowController.shiftHeads(0) }
    }
    MemoryPanel(cfg)
    Panel("Ce a învățat de la tine") {
        Hint(if (taste.votes == 0) "Încă nimic. Butoanele de pe pagina «Show» îl învață." else "${taste.votes} ${if (taste.votes == 1) "răspuns" else "răspunsuri"}. Nu schimbă niciodată limitele de siguranță.")
        if (taste.votes > 0) FlatButton("Uită tot ce a învățat", Modifier.fillMaxWidth()) { ask = true }
    }
    Panel("Super Sync-ul de dinainte") {
        Hint("Versiunea 3 a rămas în aplicație, neschimbată.")
        FlatButton("🎼 Treci la Super Sync 3", Modifier.fillMaxWidth(), selected = st.duo == Duos.SYNC) { ShowController.setState { Duos.byId(Duos.SYNC)!!.apply(it) } }
    }
    if (ask) androidx.compose.material3.AlertDialog({ ask = false }, containerColor = C.surface, title = { Text("Uit ce am învățat?") },
        confirmButton = { androidx.compose.material3.TextButton({ ShowController.forgetTaste(); ask = false }) { Text("Uită", color = C.danger) } }, dismissButton = { androidx.compose.material3.TextButton({ ask = false }) { Text("Nu", color = C.muted) } })
}

/** The diary goes among the downloads of the phone, then Android's own "send" sheet opens. */
private fun shareTrace(ctx: android.content.Context, f: java.io.File): Boolean = try {
    if (android.os.Build.VERSION.SDK_INT < 29) false else {
        val name = "GeoVila-sincron-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.ROOT).format(java.util.Date(f.lastModified())) + ".jsonl"
        val v = android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name); put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream"); put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS) }
        val u = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
        ctx.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_SUBJECT, name).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Trimite proba de sincron").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }
} catch (_: Exception) { false }
