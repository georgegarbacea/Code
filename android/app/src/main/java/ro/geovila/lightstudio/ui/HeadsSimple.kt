package ro.geovila.lightstudio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.EYES_TO
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.RoomPlace
import ro.geovila.lightstudio.core.SOLORAY_COLOR_PREFIX
import ro.geovila.lightstudio.core.ShowState
import kotlin.math.abs

/** Three buttons in place of the sliders.  What was set finely by hand is none of them, and stays until one is touched. */
private class Step3(val level: Float, val rest: Int, val colour: Int)
private val LIGHT = listOf(Step3(0.7f, 35, 45), Step3(1f, 60, 75), Step3(1f, 100, 100))
private class Move3(val auto: Int, val hand: Int, val speed: Float)
private val MOVE = listOf(Move3(10, 20, 0.3f), Move3(35, 50, 0.5f), Move3(80, 85, 0.75f))
private fun ShowState.light3() = LIGHT.indexOfFirst { abs(it.level - headsLevel) < 0.02f && it.rest == sync2.headsRest && it.colour == sync2.headsColour }
private fun ShowState.move3() = MOVE.indexOfFirst { it.auto == sync2.headsMove && abs(it.speed - headsSpeed) < 0.02f }

/** The moving heads: on or off, how bright, how lively, which colour, and where they shine.  The rest is one tap further. */
@Composable
fun HeadsSimpleScreen(onMore: () -> Unit) {
    val st by ShowController.state.collectAsState(); val cfg by ShowController.config.collectAsState(); val status by ShowController.status.collectAsState(); val other by ShowController.otherController.collectAsState()
    val frameS = ShowController.frame.collectAsState(); val starter = rememberStarter()
    var guide by remember { mutableStateOf<List<Int>?>(null) }          // the heads being set up, one after the other
    guide?.let { g -> HeadGuide(g, toPlaces = g.size == 1) { guide = null }; return }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val (dot, line) = when {
            !status.live && other != null -> C.warn to "Comandate de pe $other"
            !status.live -> C.muted to "Oprite"
            !cfg.dmxNode.enabled -> C.warn to "Convertorul DMX e oprit (Setări)"
            !status.wifi -> C.warn to "Fără Wi-Fi"
            status.dmxOnline -> C.ok to "Răspund"
            status.dmxSeenS < 0f -> C.warn to "Convertorul DMX nu a răspuns încă"
            else -> C.warn to "Convertorul DMX nu mai răspunde"
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Heads", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.width(12.dp)); StatusDot(line, dot)
        }
        if (LocalConfiguration.current.screenHeightDp >= 600) RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side }, height = 108.dp, floor = cfg.fixtures.map { it.onFloor }, pans = cfg.fixtures.map { it.panSpanDeg })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (!status.live) BigButton(if (other != null) "Preia luminile" else "Pornește luminile", Modifier.fillMaxWidth(), brush = C.accentCool, height = 48.dp) { starter.start() }
            else if (st.blackout) BigButton("Aprinde luminile", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.blackout(false) }
            Panel { ToggleRow("Heads pornite", "", st.headsEnabled) { v -> ShowController.setState { it.copy(headsEnabled = v) } } }
            if (st.headsByHand()) Panel {
                Hint("Acum fac ceva ales de mână.")
                BigButton("Să urmeze din nou panourile", Modifier.fillMaxWidth(), color = C.violet, height = 44.dp) { ShowController.setState { it.headsFree() } }
            }
            Ask("Cât luminează", listOf("Slab", "Potrivit", "Tare"), st.light3()) { i -> val l = LIGHT[i]; ShowController.setState { it.copy(headsLevel = l.level, sync2 = it.sync2.copy(headsRest = l.rest, headsColour = l.colour)) } }
            Ask("Cât se mișcă", listOf("Puțin", "Potrivit", "Mult"), st.move3()) { i -> val m = MOVE[i]; ShowController.setState { it.copy(headsSpeed = m.speed, sync2 = it.sync2.copy(headsMove = m.auto, movement = if (it.sync2.auto) it.sync2.movement else m.hand)) } }
            ColourAsk(st, cfg)
            WhereToPanel { guide = it }
            Text("Mai multe  ›", color = C.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(10.dp)).clickable(onClick = onMore).padding(horizontal = 26.dp, vertical = 8.dp))
        }
    }
}

/** In GeoVila: only where the heads shine, one of them or both, with the button that starts the lights when they are off. */
@Composable
fun WhereScreen() {
    val status by ShowController.status.collectAsState(); val starter = rememberStarter(); var guide by remember { mutableStateOf<List<Int>?>(null) }
    guide?.let { g -> HeadGuide(g, toPlaces = g.size == 1) { guide = null }; return }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Unde bat headsurile", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        if (!status.live) Panel { Hint("Ca să vezi unde cade lumina, luminile trebuie să fie pornite."); BigButton("Pornește luminile", Modifier.fillMaxWidth(), brush = C.accentCool, height = 50.dp) { starter.start() } }
        WhereToPanel { guide = it }
    }
}

/** Where the heads shine: one tile for each, and the guide through everything.  On the Heads page, and in the settings. */
@Composable
fun WhereToPanel(onGuide: (List<Int>) -> Unit) {
    val cfg by ShowController.config.collectAsState(); val status by ShowController.status.collectAsState()
    val heads = cfg.fixtures.indices.filter { cfg.fixtures[it].enabled && cfg.profile(cfg.fixtures[it].profileId)?.kind == "head" }.sortedBy { cfg.fixtures[it].side }
    if (heads.isNotEmpty()) Panel {
        Title("Unde bat")
        val floor = heads.all { cfg.fixtures[it].tiltSpanDeg > EYES_TO }
        val can = status.live && cfg.dmxNode.enabled && heads.all { cfg.fixtures[it].onFloor }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (h in heads) { val ok = headReady(cfg, h, floor); val shape = RoundedCornerShape(14.dp)
            Column(Modifier.weight(1f).clip(shape).background(C.surface2).border(1.dp, C.border, shape).clickable(enabled = can) { onGuide(listOf(h)) }.padding(12.dp)) {
                Text(if (cfg.fixtures[h].side < 0) "Stânga" else "Dreapta", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(if (ok) "✓ setat" else "de setat", color = if (ok) C.ok else C.warn, fontSize = 12.5.sp) } } }
        BigButton("Setează pas cu pas", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp, enabled = can) { onGuide(heads) }
        Hint(if (!status.live) "Pornește întâi luminile, de pe prima pagină." else if (!cfg.dmxNode.enabled) "Pornește întâi convertorul DMX din Setări." else if (!can) "Alege întâi că stau pe podea: Heads → Mai multe → Reglaje."
            else "Atinge Stânga sau Dreapta ca să muți lumina. «Pas cu pas» le ia pe toate, câte o întrebare pe ecran.")
    }
}

@Composable private fun Title(t: String) = Text(t, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Ask(title: String, answers: List<String>, now: Int, onPick: (Int) -> Unit) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { Title(title) }; if (now < 0) Text("reglat fin de tine", color = C.muted, fontSize = 12.sp) }
    SegmentRow(answers.mapIndexed { i, a -> i to a }, now, onSelect = onPick)
}

@Composable
private fun ColourAsk(st: ShowState, cfg: AppConfig) = Panel {
    val auto = st.headPalette == "auto" && st.headColor < 0 && st.headColorR < 0
    var pick by remember { mutableStateOf(!auto) }; var side by remember { mutableIntStateOf(0) }
    Title("Culoarea")
    SegmentRow(listOf(false to "Ca panourile", true to "Aleg eu"), pick) { v -> pick = v; if (!v) ShowController.setState { it.copy(headPalette = "auto", headColor = -1, headColorR = -1) } }
    if (!pick) return@Panel
    val prof = cfg.headProfile()
    val slots = if (prof != null && prof.colors.isEmpty() && prof.red > 0) WHEEL_NAMES + (0xFFFFFF to "Alb") else prof?.colors.orEmpty().filter { !it.name.startsWith(SOLORAY_COLOR_PREFIX) }.distinctBy { it.rgb }.map { it.rgb to it.name }
    if (slots.size < 2) { Hint("Aplicația trebuie să învețe întâi culorile: Mai multe → Culori.", warn = true); return@Panel }
    SegmentRow(listOf(0 to "Ambele", -1 to "Stânga", 1 to "Dreapta"), side) { side = it }
    val now = if (side < 0) st.headColor else if (side > 0) st.headColorR else if (st.headColor == st.headColorR) st.headColor else -2
    ButtonGrid(slots, now.takeIf { it >= 0 }, columns = 3, colors = { rgbColor(it) }) { rgb -> ShowController.setState { it.copy(headColor = if (side <= 0) rgb else it.headColor, headColorR = if (side >= 0) rgb else it.headColorR, headPalette = "auto") } }
}

private fun knows(cfg: AppConfig, h: Int, p: RoomPlace) = cfg.fixtures[h].room.any { it.place == p.name }
/** How many of the heads know where everything is, and how many there are. */
internal fun headsPlaced(cfg: AppConfig): Pair<Int, Int> { val h = cfg.fixtures.indices.filter { cfg.fixtures[it].enabled && cfg.profile(cfg.fixtures[it].profileId)?.kind == "head" }
    val floor = h.all { cfg.fixtures[it].tiltSpanDeg > EYES_TO }; return h.count { headReady(cfg, it, floor) } to h.size }
private fun headReady(cfg: AppConfig, h: Int, floor: Boolean): Boolean { val f = cfg.fixtures[h]; val sim = cfg.profile(f.profileId)?.simulated == true
    return f.lampOk && (f.tiltMeasured || sim) && RoomPlace.entries.all { !it.needed(floor) || knows(cfg, h, it) } }

/** One question of the guide: the lamp (0), how far the head leans (1), one place of the room (2), or which way the motors turn (3). */
private class Question(val head: Int, val step: Int, val place: RoomPlace? = null) { val name get() = place?.label ?: when (step) { 0 -> "Lumină"; 1 -> "Înclinare"; else -> "Stânga-dreapta" } }

/**
 * The set-up as a row of questions, one on the screen at a time: first everything about the left head, then the right one.
 * Each answer is kept at once; "Sari peste" leaves what was there.  Afterwards the show goes on where it was.
 */
@Composable
fun HeadGuide(heads: List<Int>, toPlaces: Boolean = false, onDone: () -> Unit) {
    val cfg by ShowController.config.collectAsState(); val status by ShowController.status.collectAsState(); val show by ShowController.state.collectAsState()
    val floor = remember { heads.all { cfg.fixtures[it].tiltSpanDeg > EYES_TO } }
    val all = remember { heads.flatMap { h -> val sim = cfg.profile(cfg.fixtures[h].profileId)?.simulated == true
        listOfNotNull(Question(h, 0), if (sim) null else Question(h, 1)) + RoomPlace.entries.filter { floor || it != RoomPlace.DANCE }.map { Question(h, 2, it) }.toMutableList().also { l ->
            // once for both heads: before the wall behind when that is known already, else right after it
            if (h == heads[0]) l.add(if (knows(cfg, h, RoomPlace.BACK)) 0 else 1, Question(h, 3)) } } }
    fun set(q: Question) = when (q.step) { 0 -> cfg.fixtures[q.head].lampOk; 1 -> cfg.fixtures[q.head].tiltMeasured; 3 -> cfg.mapSeen; else -> knows(cfg, q.head, q.place!!) }
    // for one head only: straight to what is missing, or to its places
    var at by remember { mutableIntStateOf(if (!toPlaces) 0 else all.indexOfFirst { !set(it) && it.place?.needed(floor) != false }.takeIf { it >= 0 } ?: all.indexOfFirst { it.place == RoomPlace.CEILING }.coerceAtLeast(0)) }; val before = remember { ShowController.state.value }; var out by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        ShowController.setState { s -> s.copy(mode = Mode.DJ, djProgram = MhProgram.MANUAL, headFx = "auto", choreo = "auto", duo = "", blackout = false, headsEnabled = true) }
        // what was running before comes back, unless the lights were put out meanwhile
        onDispose { ShowController.dmxOverride = null; val dark = ShowController.state.value.blackout; ShowController.setState { before.copy(blackout = dark) } }
    }
    LaunchedEffect(show.blackout, status.live) { if (ShowController.state.value.blackout || !status.live) out = true }
    LaunchedEffect(out) { if (out) onDone() }
    BackHandler { out = true }
    fun next() { if (at + 1 < all.size) at++ else out = true }
    val q = all[at.coerceIn(0, all.size - 1)]; val left = cfg.fixtures[q.head].side < 0; val mine = all.filter { it.head == q.head }
    val done = set(q); val row = rememberLazyListState(); LaunchedEffect(at) { row.animateScrollToItem((mine.indexOf(q) - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (left) "Head stânga" else "Head dreapta", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Chip("Închide", false) { out = true }
        }
        LazyRow(Modifier.fillMaxWidth(), row, horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(mine.size) { i -> val m = mine[i]; Chip((if (set(m)) "✓ " else "") + m.name, m === q) { at = all.indexOf(m) } } }
        Text("Pasul ${mine.indexOf(q) + 1} din ${mine.size}" + (if (done) "  ·  deja setat" else if (q.place != null && !q.place.needed(floor)) "  ·  dacă vrei" else ""), color = if (done) C.ok else C.muted, fontSize = 13.sp)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            key(at) { Panel { when {
                q.step == 0 -> LampStep(cfg, q.head, heads, 1f) { next() }
                q.step == 1 -> TiltStep(cfg, q.head, 1f) { next() }
                q.step == 3 -> SideStep(cfg, q.head, 0.8f) { next() }
                else -> PlacesStep(cfg, q.head, heads, RoomPlace.entries.filter { floor || it != RoomPlace.DANCE }, floor, 1f, { h, p -> knows(cfg, h, p) }, {}, only = q.place) { next() }
            } } }
            Hint("Stai la o parte de aparat și nu te uita în lampă: capul se mișcă imediat.")
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("←  Înapoi", Modifier.weight(1f), height = 48.dp, enabled = at > 0) { at-- }
            BigButton(if (at + 1 < all.size) "Sari peste" else "Gata", Modifier.weight(1f), height = 48.dp) { next() }
        }
    }
}
