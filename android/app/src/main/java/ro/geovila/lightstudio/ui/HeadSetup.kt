package ro.geovila.lightstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.backDeg
import ro.geovila.lightstudio.core.measureHead
import ro.geovila.lightstudio.core.swapHeads
import ro.geovila.lightstudio.core.tiltRange
import ro.geovila.lightstudio.core.EYES_FROM
import ro.geovila.lightstudio.core.EYES_TO
import ro.geovila.lightstudio.core.FixtureDmx
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.HeadState
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.RoomPlace
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.CEILING_MOST
import ro.geovila.lightstudio.core.shyLimit
import ro.geovila.lightstudio.core.learnAt
import ro.geovila.lightstudio.core.roomReady
import ro.geovila.lightstudio.core.spot
import ro.geovila.lightstudio.core.unbound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** The light of the set-up: only head [h] shines, white, open and still; nothing the shows are limited to counts here. */
private fun shine(cfg: AppConfig, h: Int, x: Float, y: Float, level: Float, change: Map<Int, Int> = emptyMap()) {
    val fx = cfg.fixtures[h]; val prof = cfg.profile(fx.profileId) ?: return
    val u = ByteArray(512)
    FixtureDmx.encode(fx.unbound(prof).copy(maxDimmer = 1f), prof, HeadState().apply { px = x; py = y; dimmer = level; speed = 0.8f; rgb = 0xFFFFFF }, u, false, 1f, 1f)
    val m = hashMapOf<Int, Int>()
    for (c in fx.address until fx.address + prof.channels) if (c in 1..512) m[c] = u[c - 1].toInt() and 255
    for ((ch, v) in change) if (ch > 0) m[fx.address + ch - 1] = v
    for ((i, f) in cfg.fixtures.withIndex()) if (i != h) cfg.profile(f.profileId)?.let { q -> if (q.dimmer > 0) m[f.address + q.dimmer - 1] = 0 }
    ShowController.dmxOverride = m
}

private enum class SetupStep(val label: String) { LAMP("1 Lumină"), TILT("2 Înclinare"), PLACES("3 Locuri") }

/**
 * The set-up of the moving heads in one place: left or right is chosen on top, and each head has its own three steps –
 * does it shine white, how far does it lean, where are the places of the room.  The light is on all the time.
 */
@Composable
fun HeadSetup(preview: Boolean = false, onOpen: (Boolean) -> Unit = {}) {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val live = status.live || preview               // preview: without lights, for the tests
    val heads = cfg.fixtures.indices.filter { cfg.fixtures[it].enabled && cfg.profile(cfg.fixtures[it].profileId)?.kind == "head" }.sortedBy { cfg.fixtures[it].side }
    if (heads.isEmpty()) return
    var head by remember { mutableIntStateOf(-1) }                       // the head being set up, -1 = closed
    var step by remember { mutableStateOf(SetupStep.LAMP) }
    var before by remember { mutableStateOf<ShowState?>(null) }
    var light by remember { mutableFloatStateOf(1f) }                   // its own light, whatever the shows are dimmed to
    fun simulated(h: Int) = cfg.profile(cfg.fixtures[h].profileId)?.simulated == true
    val floor = heads.all { cfg.fixtures[it].tiltSpanDeg > EYES_TO }
    val places = RoomPlace.entries.filter { floor || it != RoomPlace.DANCE }
    fun knows(h: Int, p: RoomPlace) = cfg.fixtures[h].room.any { it.place == p.name }
    fun ok(h: Int, s: SetupStep) = when (s) { SetupStep.LAMP -> cfg.fixtures[h].lampOk; SetupStep.TILT -> cfg.fixtures[h].tiltMeasured || simulated(h); SetupStep.PLACES -> places.all { !it.needed(floor) || knows(h, it) } }
    fun close() { head = -1; onOpen(false); ShowController.dmxOverride = null; before?.let { b -> ShowController.setState { b } }; before = null }
    fun open(h: Int) {
        if (before == null) before = ShowController.state.value
        head = h; step = SetupStep.entries.firstOrNull { !ok(h, it) } ?: SetupStep.PLACES; onOpen(true)
        ShowController.setState { s -> s.copy(mode = Mode.DJ, djProgram = MhProgram.MANUAL, headFx = "auto", choreo = "auto", duo = "", blackout = false, headsEnabled = true) }
    }
    DisposableEffect(Unit) { onDispose { if (head >= 0) close() } }
    val show by ShowController.state.collectAsState()
    LaunchedEffect(show.blackout) { if (show.blackout && head >= 0) { head = -1; onOpen(false); before = null; ShowController.dmxOverride = null } }        // the blackout button wins
    fun side(h: Int) = if (cfg.fixtures[h].side < 0) "Stânga" else "Dreapta"

    if (head !in heads) {
        val placed = cfg.fixtures[heads[0]].onFloor; val can = live && cfg.dmxNode.enabled && placed
        Panel("🎛 Setarea capetelor") {
            if (!live) Hint("Apasă întâi Start.")
            else if (!cfg.dmxNode.enabled) Hint("Pornește întâi convertorul DMX din Setări.", warn = true)
            else if (!placed) Hint("Alege întâi, mai jos, cât de departe se mișcă: pereții sau toată camera.", warn = true)
            else if (heads.all { h -> SetupStep.entries.all { ok(h, it) } }) Hint("Totul e setat. Poți schimba oricând un singur pas, la un singur cap.")
            else Hint("Fiecare cap se setează separat, în trei pași: lumină, înclinare, locuri. Capul ales luminează alb, celălalt e stins.")
            for (h in heads) {
                val todo = SetupStep.entries.firstOrNull { !ok(h, it) }
                BigButton(if (todo == null) "✓  ${side(h)}" else "${side(h)}: ${todo.label.drop(2).lowercase()}", Modifier.fillMaxWidth(), color = if (todo == null) C.surface2 else C.violet, height = 50.dp, enabled = can) { open(h) }
                Hint((if (ok(h, SetupStep.LAMP)) "Lumină ✓" else "Lumină –") + "  ·  " + (if (cfg.fixtures[h].tiltMeasured) "Înclinare ${(cfg.fixtures[h].tiltRange(cfg.profile(cfg.fixtures[h].profileId)!!) / 2f).toInt()}° ✓" else "Înclinare –") +
                    "  ·  Locuri ${places.count { knows(h, it) }}/${places.size}")
            }
            if (roomReady(cfg)) BigButton("▶  Încearcă: din perete prin cameră", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.setState { Duos.byId("room")!!.apply(it) } }
        }
        return
    }

    val h = head
    Panel("🎛 Setarea capetelor") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in heads) BigButton(side(i), Modifier.weight(1f), color = if (i == h) C.violet else C.surface2, height = 48.dp) { if (i != h) open(i) }
        }
        ButtonGrid(SetupStep.entries.map { it to it.label + (if (ok(h, it)) " ✓" else "") }, step, columns = 3) { step = it }
        when (step) {
            SetupStep.LAMP -> LampStep(cfg, h, heads, light) { step = if (ok(h, SetupStep.TILT)) SetupStep.PLACES else SetupStep.TILT }
            SetupStep.TILT -> if (simulated(h)) Hint("Aparatul de probă nu se măsoară.") else TiltStep(cfg, h, light) { step = SetupStep.PLACES }
            SetupStep.PLACES -> if (!ok(h, SetupStep.TILT)) { LaunchedEffect(h) { shine(cfg, h, 0f, 0f, light) }; Hint("Măsoară întâi înclinarea, la pasul 2: durează un minut.", warn = true) }
                else PlacesStep(cfg, h, heads, places, floor, light, ::knows, { open(it) }) { close() }
        }
        ChipGroup(listOf(0.25f to "Lumină slabă", 0.6f to "Medie", 1f to "Tare"), light) { light = it }
        BigButton("Gata", Modifier.fillMaxWidth(), height = 44.dp) { close() }
        Hint("Stai la o parte de aparat și nu te uita în lampă: capul se mișcă imediat.")
    }
}

/** Values of the colour wheel that mean "white" on one head or another. */
private val WHITE_TRIES = listOf(0, 3, 10, 14, 255)

/** Does this head shine white, and is it the one the app thinks it is?  If not, the right values are found by looking. */
@Composable
private fun LampStep(cfg: AppConfig, h: Int, heads: List<Int>, light: Float, onNext: () -> Unit) {
    val fx = cfg.fixtures[h]; val prof = cfg.profile(fx.profileId) ?: return
    var colour by remember(h) { mutableIntStateOf(-1) }; var none by remember(h) { mutableStateOf(false) }       // colour: -1 = as in the profile, else the try
    var blink by remember(h) { mutableIntStateOf(0) }
    val whites = WHITE_TRIES + prof.colors.drop(1).map { it.dmx }
    val change = if (colour >= 0) mapOf(prof.color to whites[colour % whites.size]) else emptyMap()
    var resets by remember(h) { mutableIntStateOf(0) }
    LaunchedEffect(resets) { if (resets > 0 && ShowController.resetFixture(h)) { delay((prof.resetHoldS * 1000).toLong() + 1500); shine(cfg, h, 0f, 0f, light, change) } }
    LaunchedEffect(h, colour, light, blink, prof) {
        if (blink > 0) repeat(3) { shine(cfg, h, 0f, 0f, 0f, change); delay(350); shine(cfg, h, 0f, 0f, light, change); delay(350) }
        else shine(cfg, h, 0f, 0f, light, change)
    }
    Text("Capul din ${if (fx.side < 0) "stânga" else "dreapta"} luminează acum alb, spre tavan?", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    BigButton("✓  Da, e alb", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) {
        ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, f -> if (i == h) f.copy(lampOk = true) else f },
            fixtureProfiles = c.fixtureProfiles.map { p -> if (p.id != prof.id) p else p.copy(colors = p.colors.mapIndexed { i, s -> if (i == 0 && change.containsKey(prof.color)) s.copy(dmx = change.getValue(prof.color)) else s }) }) }
        colour = -1; onNext()
    }
    ButtonGrid(listOf(0 to "E altă culoare", 1 to "Nu luminează", 2 to "S-a aprins celălalt", 3 to "Clipește de 3 ori"), null as Int?) { when (it) {
        0 -> { colour++; blink = 0 }
        1 -> { none = true; blink = 0 }
        2 -> heads.firstOrNull { i -> i != h }?.let { o -> ShowController.editConfig { c -> swapHeads(c, h, o) } }
        else -> blink++
    } }
    if (colour >= 0) Hint("Am încercat alt filtru (${colour % whites.size + 1} din ${whites.size}). Dacă acum e alb, apasă «Da, e alb»; dacă nu, apasă din nou «E altă culoare».")
    if (none) {
        Hint("Verifică pe rând: 1. aparatul e în priză și ecranul lui e aprins; 2. pe ecran scrie adresa ${"%03d".format(fx.address)} și modul de ${prof.channels} canale; 3. e pe comandă DMX, nu pe mod automat sau pe sunet; 4. cablul DMX intră în mufa IN. Dacă toate sunt bune, repornește capul de aici.", warn = true)
        if (prof.reset > 0) BigButton("Repornește capul", Modifier.fillMaxWidth(), height = 44.dp) { resets++ }
        if (resets > 0) Hint("Capul se rotește singur câteva secunde, apoi ar trebui să lumineze alb.")
    }
}

/** The value of the tilt channel at which the head lies flat gives its whole range: half the channel stands for straight up. */
fun tiltRange(flat: Int): Float = 90f / (flat.coerceIn(TILT_FIRST, 255) / 255f - 0.5f)
/** Flat at a lower value would be a tilt of more than 290 degrees: no such head. */
const val TILT_FIRST = 207

/**
 * How far does this head really lean?  It is brought to lie flat, parallel to the floor; then it goes a little lower, and
 * the owner confirms that it does.  The angles of the show and the protection of the eyes hang on it.
 */
@Composable
private fun TiltStep(cfg: AppConfig, h: Int, light: Float, onNext: () -> Unit) {
    val fx = cfg.fixtures[h]; val prof = cfg.profile(fx.profileId) ?: return
    var v by remember(h) { mutableIntStateOf(if (fx.tiltMeasured) ((90f / fx.tiltRange(prof) + 0.5f) * 255f).roundToInt().coerceIn(TILT_FIRST, 255) else TILT_FIRST) }
    var range by remember(h) { mutableFloatStateOf(0f) }                // > 0: checking a little lower
    LaunchedEffect(h, v, range, light, prof) {
        // straight to the channel, for here the angles of the app do not count; towards the wall behind, if that is known
        val tilt = if (range > 0f) ((100f / range + 0.5f) * 255f).toInt().coerceAtMost(255) else v; val pan = ((fx.backDeg() ?: fx.panCenterDeg) % 540f) / prof.panRangeDeg * 255f
        shine(cfg, h, 0f, 0f, light * 0.5f, mapOf(prof.tilt to tilt, prof.tiltFine to 0, prof.pan to pan.roundToInt().coerceIn(0, 255), prof.panFine to 0))
    }
    fun save(r: Float) { ShowController.editConfig { measureHead(it, h, r) }; onNext() }
    if (range <= 0f) {
        Text("Adu capul perfect culcat, paralel cu podeaua.", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Hint((if (fx.tiltMeasured) "Acum: ${(fx.tiltRange(prof) / 2f).toInt()}° în fiecare parte. " else "") + "Uită-te la aparat din lateral. Lumina e la nivelul ochilor: nu sta în fața ei.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton("▲ Mai sus", Modifier.weight(1f)) { v = (v - 1).coerceAtLeast(TILT_FIRST) }
            HoldButton("▼ Mai jos", Modifier.weight(1f)) { v = (v + 1).coerceAtMost(255) }
        }
        BigButton("✓  E culcat acum", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) { val r = tiltRange(v); if (r / 2f >= 101f) range = r else save(r) }
        if (v == 255) { Hint("Mai jos nu se poate. Dacă nici acum nu e culcat, apasă butonul de mai jos."); BigButton("Nu ajunge culcat", Modifier.fillMaxWidth(), height = 44.dp) { save(180f) } }
    } else {
        Text("E aplecat puțin sub orizontală, spre podea?", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        BigButton("Da, privește în jos", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) { save(range) }
        BigButton("Nu, mai măsor o dată", Modifier.fillMaxWidth(), height = 44.dp) { range = 0f }
    }
}

/**
 * The map of the room as this head sees it.  Every place is chosen with a tap: the head goes there at once and is led on
 * with the finger or the arrows.  On the pad up is the ceiling and down the horizon, and left is left for both heads,
 * whatever the motors have to do for it.
 */
@Composable
private fun PlacesStep(cfg: AppConfig, h: Int, heads: List<Int>, places: List<RoomPlace>, floor: Boolean, light: Float, knows: (Int, RoomPlace) -> Boolean, onHead: (Int) -> Unit, onDone: () -> Unit) {
    val fx = cfg.fixtures[h]; val prof = cfg.profile(fx.profileId) ?: return
    var place by remember(h) { mutableStateOf(places.firstOrNull { !knows(h, it) } ?: RoomPlace.BACK) }
    var x by remember { mutableFloatStateOf(0f) }; var y by remember { mutableFloatStateOf(0f) }
    var fine by remember { mutableStateOf(false) }; var tour by remember(h) { mutableStateOf(false) }
    // the wall behind lies on one side of straight up, all the other places on the other side: both in the middle of the pad
    val way = if (place == RoomPlace.BACK) 1f else -1f
    // left on the pad is left in the room: the same for both heads, for the wall and for the ceiling
    val turn = (if (fx.invertPan) -1f else 1f) * way * (if (cfg.mapMirror) -1f else 1f)
    // Here nothing stops the head: it goes wherever its motors go, whatever the limits of the shows are (they still hold there).
    val free = fx.unbound(prof)
    fun low(nx: Float, ny: Float): Boolean {
        val (pan, tilt) = FixtureDmx.angles(free, prof, nx, ny * way); val lean = abs(tilt - free.tiltCenterDeg)
        val most = if (cfg.guardDance && place != RoomPlace.BACK) minOf(EYES_FROM, shyLimit(fx, pan, tilt - free.tiltCenterDeg)) else EYES_FROM
        return fx.onFloor && lean > most + 0.5f && (lean < EYES_TO || !floor)
    }
    /** [nx] as the head takes it, [ny] = how far it leans, 0..1. */
    fun point(nx: Float, ny: Float) {
        // all the way round: past the edge of the pad it goes on at the other one
        x = (if (nx > 1f) nx - 2f else if (nx < -1f) nx + 2f else nx).coerceIn(-1f, 1f); y = ny.coerceIn(0f, 1f)
        ShowController.setState { s -> s.copy(manualSel = h, manual = List(cfg.fixtures.size) { i -> val m = s.manual.getOrNull(i) ?: HeadManual()
            if (i == h) m.copy(x = x, y = y * way, dimmer = 1f, speed = 1f, color = 0xFFFFFF, gobo = 0, prism = 0) else m.copy(dimmer = 0f) }) }
        shine(cfg, h, x, y * way, light * (if (low(x, y)) 0.5f else 1f))
    }
    LaunchedEffect(light) { if (y > 0f) point(x, y) }          // brighter or weaker, and otherwise where it is
    LaunchedEffect(h, place) {
        // where it was shown before; else the mirror image of what the other head has learned; else a guess
        val twin = cfg.fixtures.withIndex().firstOrNull { (i, f) -> i != h && f.side != fx.side && f.room.any { it.place == place.name } }?.value?.let { f -> cfg.profile(f.profileId)?.let { f.unbound(it).spot(place) } }
        val p = free.spot(place) ?: twin?.copy(x = -twin.x) ?: place.guess(fx.side.toFloat(), free.panSpanDeg, free.tiltSpanDeg)
        if (p.y * way >= 0f) point(p.x, abs(p.y)) else point(if (p.x > 0f) p.x - 1f else p.x + 1f, abs(p.y))
    }
    ButtonGrid(places.map { it to (if (knows(h, it)) "✓ " else "") + it.label }, place, columns = 3) { place = it }
    Text("Du lumina ${place.ask}.", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    if (place != RoomPlace.BACK && fx.onFloor && !knows(h, RoomPlace.BACK)) Hint("Începe cu «${RoomPlace.BACK.label}»: după el se orientează capul.", warn = true)
    XyPad(x * turn, 1f - 2f * y, if (floor) "SUS = TAVAN  ·  JOS = PODEA" else "SUS = TAVAN  ·  JOS = PERETE") { px, py -> point(px * turn, (1f - py) / 2f) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val dx = (if (fine) 0.7f else 3f) / free.panSpanDeg; val dy = (if (fine) 0.7f else 3f) / free.tiltSpanDeg
        HoldButton("◀", Modifier.weight(1f)) { point(x - dx * turn, y) }
        HoldButton("▲", Modifier.weight(1f)) { point(x, y - dy) }
        HoldButton("▼", Modifier.weight(1f)) { point(x, y + dy) }
        HoldButton("▶", Modifier.weight(1f)) { point(x + dx * turn, y) }
    }
    if (low(x, y) && fx.wholeCeiling && place != RoomPlace.BACK && place != RoomPlace.DANCE && y * free.tiltSpanDeg <= CEILING_MOST) Hint("Locul se poate salva, iar show-ul merge spre el, cu lumina puțin mai slabă${if (fx.ceilingShort >= 0.05f) ", și se oprește cu circa %.1f m mai devreme".format(fx.ceilingShort).replace('.', ',') else ""}. Cine stă la mai puțin de 2 metri în fața capului o poate prinde în ochi.", warn = true)
    else if (low(x, y)) Hint("Aici lumina poate ajunge în ochii cuiva, de aceea e la jumătate. Poți salva locul: în timpul show-ului capul merge în direcția asta, dar rămâne mai sus.", warn = true)
    else if (place == RoomPlace.BACK && y * free.tiltSpanDeg < 15f) Hint("Apleacă-l până când lumina e pe perete, nu pe tavan: așa aflu unde e peretele.", warn = true)
    BigButton("✓  E bine aici", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) {
        val (pan, tilt) = FixtureDmx.angles(free, prof, x, y * way)
        ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, f -> if (i == h) f.learnAt(place, prof, pan, tilt) else f }) }
        // on to the next place of this head; at the end to whatever is still needed, here first, then at the other head
        val at = places.indexOf(place); val open = (listOf(h) + heads.filter { it != h }).firstNotNullOfOrNull { i ->
            places.firstOrNull { it.needed(floor) && !knows(i, it) && !(i == h && it == place) }?.let { i to it } }
        if (at + 1 < places.size) place = places[at + 1]
        else if (open != null) { if (open.first == h) place = open.second else onHead(open.first) }
        else onDone()
    }
    ChipGroup(listOf(false to "Pași mari", true to "Pași mici"), fine) { fine = it }
    ToggleRow("Inversează stânga cu dreapta", "Dacă lumina o ia invers decât săgețile", cfg.mapMirror) { v -> ShowController.editConfig { it.copy(mapMirror = v) } }
    val saved = places.filter { knows(h, it) }
    if (saved.size > 1) BigButton(if (tour) "■  Oprește plimbarea" else "▶  Arată locurile salvate", Modifier.fillMaxWidth(), height = 44.dp) { tour = !tour }
    LaunchedEffect(tour) { if (tour) { for (p in saved) { place = p; delay(2200) }; tour = false } }
}

/** An arrow: one step for a tap, on and on while it is held. */
@Composable
private fun HoldButton(label: String, modifier: Modifier, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep); val scope = rememberCoroutineScope(); val shape = RoundedCornerShape(16.dp)
    Box(modifier.height(52.dp).clip(shape).background(C.surface2).border(1.dp, C.border, shape).pointerInput(Unit) {
        detectTapGestures(onPress = {
            val more = scope.launch { delay(350); while (true) { step(); delay(70) } }
            tryAwaitRelease(); more.cancel()
        }, onTap = { step() }, onLongPress = {})
    }, contentAlignment = Alignment.Center) { Text(label, color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
