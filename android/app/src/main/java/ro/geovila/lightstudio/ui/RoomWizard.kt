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
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.EYES_FROM
import ro.geovila.lightstudio.core.EYES_TO
import ro.geovila.lightstudio.core.FixtureDmx
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.HeadReach
import ro.geovila.lightstudio.core.HeadState
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.RoomPlace
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.frontLimit
import ro.geovila.lightstudio.core.learnAt
import ro.geovila.lightstudio.core.roomReady
import ro.geovila.lightstudio.core.spot
import ro.geovila.lightstudio.core.unbound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The map of the room.  Left and right head and every place are chosen freely with a tap: the head goes there at once and
 * is led on with the finger or the arrows.  On the pad up is the ceiling and down the horizon, and left is left for both
 * heads, whatever the motors have to do for it.
 */
@Composable
fun RoomWizard(preview: Boolean = false) {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val live = status.live || preview               // preview: without lights, for the tests
    val heads = cfg.fixtures.indices.filter { cfg.fixtures[it].enabled && cfg.profile(cfg.fixtures[it].profileId)?.kind == "head" }
    if (heads.isEmpty()) return
    // first of all the real angles of the heads (see [TiltWizard]): they decide which places there are
    if (heads.any { cfg.fixtures[it].onFloor && !cfg.fixtures[it].tiltMeasured && cfg.profile(cfg.fixtures[it].profileId)?.simulated != true }) return
    val floor = heads.all { cfg.fixtures[it].tiltSpanDeg > EYES_TO }
    val places = RoomPlace.entries.filter { floor || it != RoomPlace.DANCE }
    var head by remember { mutableIntStateOf(-1) }                       // the head being shown the places, -1 = closed
    var place by remember { mutableStateOf(RoomPlace.BACK) }
    var before by remember { mutableStateOf<ShowState?>(null) }
    var x by remember { mutableFloatStateOf(0f) }; var y by remember { mutableFloatStateOf(0f) }
    var light by remember { mutableFloatStateOf(1f) }                   // its own light, whatever the shows are dimmed to
    var fine by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    fun close() { head = -1; ShowController.dmxOverride = null; before?.let { b -> ShowController.setState { b } }; before = null }
    DisposableEffect(Unit) { onDispose { if (head >= 0) close() } }
    val show by ShowController.state.collectAsState()
    LaunchedEffect(show.blackout) { if (show.blackout && head >= 0) { head = -1; before = null; ShowController.dmxOverride = null } }        // the blackout button wins

    val ready = roomReady(cfg); val reach = HeadReach.of(cfg)
    fun knows(h: Int, p: RoomPlace) = cfg.fixtures[h].room.any { it.place == p.name }
    if (head !in heads) {
        Panel("🗺 Harta camerei") {
            when {
                done && ready -> Hint("Gata, harta e salvată. Panourile și capetele își trimit acum lumina una alteia, și în AI Director.")
                ready -> Hint("Harta e făcută. Poți schimba oricând un singur loc, la un singur cap.")
                else -> Hint("Îi arăți fiecărui cap câteva locuri din cameră, în ce ordine vrei. Apoi lumina poate ieși din panouri, trece pe tavan și se întoarce.")
            }
            if (reach == null || reach == HeadReach.CEILING) Hint("Alege întâi, mai jos, cât de departe se mișcă: pereții sau toată camera.", warn = true)
            else if (!live) Hint("Apasă întâi Start.")
            else if (!cfg.dmxNode.enabled) Hint("Pornește întâi convertorul DMX din Setări.", warn = true)
            if (ready) BigButton("▶  Încearcă: din perete prin cameră", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.setState { Duos.byId("room")!!.apply(it) } }
            BigButton(if (ready) "Schimbă harta" else "Fă harta camerei", Modifier.fillMaxWidth(), color = if (ready) C.surface2 else C.violet, height = 48.dp,
                enabled = live && cfg.dmxNode.enabled && reach != null && reach != HeadReach.CEILING) {
                before = ShowController.state.value; done = false
                head = heads.firstOrNull { h -> places.any { it.needed(floor) && !knows(h, it) } } ?: heads[0]; place = places.firstOrNull { !knows(head, it) } ?: RoomPlace.BACK }
        }
        return
    }

    val h = head; val fx = cfg.fixtures[h]; val prof = cfg.profile(fx.profileId) ?: return
    // the wall behind lies on one side of straight up, all the other places on the other side: both in the middle of the pad
    val way = if (place == RoomPlace.BACK) 1f else -1f
    // left on the pad is left in the room: the same for both heads, for the wall and for the ceiling
    val turn = (if (fx.invertPan) -1f else 1f) * way * (if (cfg.mapMirror) -1f else 1f)
    // Here nothing stops the head: it goes wherever its motors go, whatever the limits of the shows are (they still hold there).
    val free = fx.unbound(prof)
    fun low(nx: Float, ny: Float): Boolean {
        val (pan, tilt) = FixtureDmx.angles(free, prof, nx, ny * way); val lean = abs(tilt - free.tiltCenterDeg)
        val most = if (cfg.guardDance && place != RoomPlace.BACK) minOf(EYES_FROM, frontLimit(fx, pan, tilt - free.tiltCenterDeg)) else EYES_FROM
        return fx.onFloor && lean > most + 0.5f && (lean < EYES_TO || !floor)
    }
    /** Only this head is lit, white and without a pattern; [nx] as the head takes it, [ny] = how far it leans, 0..1. */
    fun point(nx: Float, ny: Float) {
        // all the way round: past the edge of the pad it goes on at the other one
        x = (if (nx > 1f) nx - 2f else if (nx < -1f) nx + 2f else nx).coerceIn(-1f, 1f); y = ny.coerceIn(0f, 1f)
        ShowController.setState { s -> s.copy(mode = Mode.DJ, djProgram = MhProgram.MANUAL, headFx = "auto", choreo = "auto", duo = "", manualSel = h, blackout = false, headsEnabled = true,
            manual = List(cfg.fixtures.size) { i -> val m = s.manual.getOrNull(i) ?: HeadManual()
                if (i == h) m.copy(x = x, y = y * way, dimmer = 1f, speed = 1f, color = 0xFFFFFF, gobo = 0, prism = 0) else m.copy(dimmer = 0f) }) }
        val u = ByteArray(512)
        FixtureDmx.encode(free, prof, HeadState().apply { px = x; py = y * way; dimmer = light * (if (low(x, y)) 0.5f else 1f); speed = 1f; rgb = 0xFFFFFF }, u, false, 1f, cfg.safety.maxHeadDimmer)
        val m = hashMapOf<Int, Int>()
        for (c in fx.address until fx.address + prof.channels) if (c in 1..512) m[c] = u[c - 1].toInt() and 255
        for ((i, f) in cfg.fixtures.withIndex()) if (i != h) cfg.profile(f.profileId)?.let { q -> if (q.dimmer > 0) m[f.address + q.dimmer - 1] = 0 }
        ShowController.dmxOverride = m
    }
    LaunchedEffect(h, place) {
        // where it was shown before; else the mirror image of what the other head has learned; else a guess
        val twin = cfg.fixtures.withIndex().firstOrNull { (i, f) -> i != h && f.side != fx.side && f.room.any { it.place == place.name } }?.value?.let { f -> cfg.profile(f.profileId)?.let { f.unbound(it).spot(place) } }
        val p = free.spot(place) ?: twin?.copy(x = -twin.x) ?: place.guess(fx.side.toFloat(), free.panSpanDeg, free.tiltSpanDeg)
        if (p.y * way >= 0f) point(p.x, abs(p.y)) else point(if (p.x > 0f) p.x - 1f else p.x + 1f, abs(p.y))
    }
    Panel("🗺 Harta camerei") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in heads) { val n = places.count { knows(i, it) }
                BigButton("${if (cfg.fixtures[i].side < 0) "Stânga" else "Dreapta"} · $n/${places.size}", Modifier.weight(1f), color = if (i == h) C.violet else C.surface2, height = 48.dp) {
                    if (i != h) { head = i; place = places.firstOrNull { !knows(i, it) } ?: RoomPlace.BACK } } }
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
        if (low(x, y)) Hint("Aici lumina poate ajunge în ochii cuiva, de aceea e la jumătate. Poți salva locul: în timpul show-ului capul merge în direcția asta, dar rămâne mai sus.", warn = true)
        else if (place == RoomPlace.BACK && y * free.tiltSpanDeg < 15f) Hint("Apleacă-l până când lumina e pe perete, nu pe tavan: așa aflu unde e peretele.", warn = true)
        BigButton("✓  E bine aici", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) {
            val (pan, tilt) = FixtureDmx.angles(free, prof, x, y * way)
            ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, f -> if (i == h) f.learnAt(place, prof, pan, tilt) else f }) }
            // on to the next place of this head; at the end to whatever is still needed, here first, then at the other head
            val at = places.indexOf(place); val open = (listOf(h) + heads.filter { it != h }).firstNotNullOfOrNull { i ->
                places.firstOrNull { it.needed(floor) && !knows(i, it) && !(i == h && it == place) }?.let { i to it } }
            if (at + 1 < places.size) place = places[at + 1]
            else if (open != null) { head = open.first; place = open.second }
            else { done = true; close() }
        }
        ChipGroup(listOf(false to "Pași mari", true to "Pași mici"), fine) { fine = it }
        ChipGroup(listOf(0.3f to "Lumină slabă", 0.6f to "Medie", 1f to "Tare"), light) { light = it; point(x, y) }
        ToggleRow("Inversează stânga cu dreapta", "Dacă lumina o ia invers decât săgețile", cfg.mapMirror) { v -> ShowController.editConfig { it.copy(mapMirror = v) } }
        BigButton("Gata", Modifier.fillMaxWidth(), height = 44.dp) { done = true; close() }
        Hint("Stai la o parte de aparat: capul se mișcă imediat.")
    }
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
