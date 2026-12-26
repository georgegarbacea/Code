package ro.geovila.lightstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.EYES_TO
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.HeadReach
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.RoomPlace
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.sparingTheDancers
import ro.geovila.lightstudio.core.inTheEyes
import ro.geovila.lightstudio.core.learn
import ro.geovila.lightstudio.core.roomReady
import ro.geovila.lightstudio.core.spot
import kotlin.math.abs

/**
 * The map of the room: one head after the other is led with the finger to a few places and remembers them.  On the pad up
 * is the ceiling and down is the floor, whatever the motors have to do for it.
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
    val steps = heads.flatMap { h -> places.map { h to it } }
    var step by remember { mutableIntStateOf(-1) }                       // -1 = closed
    var before by remember { mutableStateOf<ShowState?>(null) }
    var x by remember { mutableFloatStateOf(0f) }; var y by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    fun close() { step = -1; before?.let { b -> ShowController.setState { b } }; before = null }
    DisposableEffect(Unit) { onDispose { if (step >= 0) close() } }

    val ready = roomReady(cfg); val reach = HeadReach.of(cfg)
    if (step !in steps.indices) {
        Panel("🗺 Harta camerei") {
            when {
                done && ready -> Hint("Gata, harta e salvată. Panourile și capetele își trimit acum lumina una alteia, și în AI Director.")
                ready -> Hint("Harta e făcută. Dacă muți capetele sau le întorci, fă-o din nou.")
                else -> Hint("Îi arăți fiecărui cap câteva locuri din cameră. Apoi lumina poate ieși din panouri, trece pe tavan și prin cameră, și se întoarce. Durează câteva minute.")
            }
            if (reach == null || reach == HeadReach.CEILING) Hint("Alege întâi, mai jos, cât de departe se mișcă: pereții sau toată camera.", warn = true)
            else if (!live) Hint("Apasă întâi Start.")
            else if (!cfg.dmxNode.enabled) Hint("Pornește întâi convertorul DMX din Setări.", warn = true)
            if (ready) BigButton("▶  Încearcă: din perete prin cameră", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.setState { Duos.byId("room")!!.apply(it) } }
            BigButton(if (ready) "Fă harta din nou" else "Fă harta camerei", Modifier.fillMaxWidth(), color = if (ready) C.surface2 else C.violet, height = 48.dp,
                enabled = live && cfg.dmxNode.enabled && reach != null && reach != HeadReach.CEILING) { before = ShowController.state.value; done = false; step = 0 }
        }
        return
    }

    val (h, place) = steps[step]
    val fx = cfg.fixtures[h]; val prof = cfg.profile(fx.profileId) ?: return
    // the wall behind lies on one side of straight up, all the other places on the other side: both in the middle of the pad
    val way = if (place == RoomPlace.BACK) 1f else -1f
    var held by remember { mutableStateOf(false) }                      // the finger wanted to go on towards the dancers
    /** Only this head is lit, white and without a pattern; [ny] = how far it leans, 0..1. */
    fun point(nx: Float, ny: Float) {
        // all the way round: past the edge of the pad it goes on at the other one
        x = (if (fx.panSpanDeg >= 180f && nx > 1f) nx - 2f else if (fx.panSpanDeg >= 180f && nx < -1f) nx + 2f else nx).coerceIn(-1f, 1f); y = ny.coerceIn(0f, 1f)
        val most = if (cfg.guardDance && place != RoomPlace.BACK) abs(sparingTheDancers(fx, prof, x, y * way)) else y
        held = most < y - 0.001f; y = most
        ShowController.setState { s -> s.copy(mode = Mode.DJ, djProgram = MhProgram.MANUAL, headFx = "auto", choreo = "auto", duo = "", manualSel = h, blackout = false, headsEnabled = true,
            manual = List(cfg.fixtures.size) { i -> val m = s.manual.getOrNull(i) ?: HeadManual()
                if (i == h) m.copy(x = x, y = y * way, dimmer = 1f, speed = 1f, color = 0xFFFFFF, gobo = 0, prism = 0) else m.copy(dimmer = 0f) }) }
    }
    LaunchedEffect(step) {
        // where it was shown before; else the mirror image of what the other head has learned; else a guess
        val twin = cfg.fixtures.withIndex().firstOrNull { (i, f) -> i != h && f.side != fx.side && f.spot(place) != null }?.value?.spot(place)
        val p = fx.spot(place) ?: twin?.copy(x = -twin.x) ?: place.guess(fx.side.toFloat(), fx.panSpanDeg, fx.tiltSpanDeg)
        if (p.y * way >= 0f) point(p.x, abs(p.y)) else point(if (p.x > 0f) p.x - 180f / fx.panSpanDeg else p.x + 180f / fx.panSpanDeg, abs(p.y))
    }
    fun next() { if (step + 1 < steps.size) step++ else { done = true; close() } }
    val dark = inTheEyes(fx, prof, x, y * way)
    Panel("${fx.name} · ${step % places.size + 1} din ${places.size}") {
        Text("Du lumina ${place.ask}.", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        XyPad(x, 1f - 2f * y, if (floor) "SUS = TAVAN  ·  JOS = PODEA" else "SUS = TAVAN  ·  JOS = PERETE") { px, py -> point(px, (1f - py) / 2f) }
        if (held) Hint("Mai departe nu merge: lumina ar bate în ochii celor care dansează. E bine și aici.")
        if (dark) Hint("Aici lumina e stinsă, fiindcă ar bate în ochi. Mută punctul mai sus sau mai jos.", warn = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val dx = 2f / fx.panSpanDeg; val dy = 2f / fx.tiltSpanDeg
            BigButton("◀", Modifier.weight(1f), height = 44.dp) { point(x - dx, y) }
            BigButton("▲", Modifier.weight(1f), height = 44.dp) { point(x, y - dy) }
            BigButton("▼", Modifier.weight(1f), height = 44.dp) { point(x, y + dy) }
            BigButton("▶", Modifier.weight(1f), height = 44.dp) { point(x + dx, y) }
        }
        BigButton("✓  E bine aici", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp, enabled = !dark) {
            ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.mapIndexed { i, f -> if (i == h) f.learn(place, prof, x, y * way) else f }) }
            next()
        }
        if (!place.needed(floor)) BigButton("Sar peste", Modifier.fillMaxWidth(), height = 44.dp) { next() }
        BigButton("Oprește", Modifier.fillMaxWidth(), height = 44.dp) { close() }
        Hint("Stai la o parte de aparat: capul se mișcă imediat.")
    }
}
