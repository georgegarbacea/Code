package ro.geovila.lightstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.FixtureProfile
import ro.geovila.lightstudio.core.HeadFx
import ro.geovila.lightstudio.core.HeadFxLib
import ro.geovila.lightstudio.core.HeadReach
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.SOLORAY_COLOR_PREFIX
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.backDeg
import ro.geovila.lightstudio.core.floorReachable
import ro.geovila.lightstudio.core.reachHeads
import ro.geovila.lightstudio.core.roomReady
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The drawers of the Heads page: what goes with the wall, movement, colour, patterns, and all that is set up once. */
internal enum class HeadsTab(val label: String) { TOGETHER("Împreună"), MOVE("Mișcări"), COLOUR("Culori"), PATTERN("Modele"), SETUP("Reglaje") }

internal fun AppConfig.headProfile(): FixtureProfile? = fixtures.firstNotNullOfOrNull { f -> profile(f.profileId)?.takeIf { it.kind == "head" } }

/** True while something about the heads was chosen by hand. */
internal fun ShowState.headsByHand() = headColor >= 0 || headColorR >= 0 || headGobo >= 0 || headPrism >= 0 || headRing >= 0 || headPalette != "auto" || duo.isEmpty() && headFx != "auto"
internal fun ShowState.headsFree() = copy(headColor = -1, headColorR = -1, headGobo = -1, headPrism = -1, headRing = -1, headPalette = "auto", headFx = if (duo.isEmpty()) "auto" else headFx)

private fun plain(label: String) = label.substringAfter(' ')
private fun colourName(p: FixtureProfile?, rgb: Int) = p?.colors?.firstOrNull { it.rgb == rgb && !it.name.startsWith(SOLORAY_COLOR_PREFIX) }?.name ?: if (rgb == 0xFFFFFF) "Alb" else "Aleasă"

/** One line that says what the heads are doing, and the way back to automatic. */
@Composable
internal fun HeadsNow(st: ShowState, prof: FixtureProfile?) {
    val move = if (st.duo.isNotEmpty()) plain(Duos.byId(st.duo)?.name ?: "") else if (st.headFx == "auto") "automat" else plain(HeadFxLib.byId(st.headFx).label)
    val l = st.headColor; val r = st.headColorR
    val colour = when { l < 0 && r < 0 -> if (st.headPalette == "auto") "ca panourile" else Palette.byId(st.headPalette).name
        l == r -> colourName(prof, l); else -> "${if (l < 0) "automat" else colourName(prof, l)} / ${if (r < 0) "automat" else colourName(prof, r)}" }
    val pattern = if (st.headGobo < 0) "automat" else if (st.headGobo == 0) "fără" else "${st.headGobo}"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Mișcare: $move · Culoare: $colour · Model: $pattern", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
        if (st.headsByHand()) { Spacer(Modifier.width(8.dp)); FlatButton("Totul automat") { ShowController.setState { it.headsFree() } } }
    }
}

// ------------------------------------------------------------------------------------------ Mișcări
private val MOVES = listOf(
    "Merg singure" to listOf("auto", "club", "show", "room", "panels"),
    "Lovituri pe ritm" to listOf("whip", "beat", "chase", "jump", "strobe"),
    "Rotiri și figuri" to listOf("spin", "circle", "eight", "cross", "sweep", "gobo"),
    "Lente și fixe" to listOf("fan", "rainbow", "spot", "home"),
)

@Composable
internal fun MoveTab(st: ShowState, cfg: AppConfig) {
    if (st.duo.isNotEmpty()) Hint("Acum merge «${plain(Duos.byId(st.duo)?.name ?: "")}» împreună cu panourile. Dacă alegi o mișcare de aici, capetele se despart de panouri.")
    val now = if (st.duo.isEmpty()) HeadFxLib.byId(st.headFx).id else ""
    for ((title, ids) in MOVES) Panel(title) {
        val looks = ids.map { HeadFxLib.byId(it) }.filter { (!it.strobe || cfg.safety.strobeAllowed) && (it.id != "room" || roomReady(cfg)) }
        for (row in looks.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (l in row) MoveCard(l, l.id == now, Modifier.weight(1f)) { ShowController.setState { it.copy(headFx = l.id, headsEnabled = true) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Panel("Viteză") {
        LabeledSlider("Viteza mișcării", st.headsSpeed, 0f..1f, "${(st.headsSpeed * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsSpeed = v) } }
        Hint("Mișcarea ține pasul cu muzica: lentă la o piesă liniștită, rapidă la refren și la drop. Peste 70% se dublează mai des, sub 30% deloc.")
    }
}

@Composable
private fun MoveCard(l: HeadFx, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Row(modifier.heightIn(min = 56.dp).clip(shape).then(if (selected) Modifier.background(C.accentCool) else Modifier.background(C.surface2).border(1.dp, C.border, shape))
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        MoveGlyph(l.id); Spacer(Modifier.width(9.dp))
        Text(plain(l.label), color = if (selected) Color.White else C.text, fontSize = 13.sp, lineHeight = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The way of the light on the ceiling, drawn small: the left head in violet, the right one in blue. */
@Composable
private fun MoveGlyph(id: String) {
    Canvas(Modifier.size(46.dp, 34.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF090A10))) {
        val w = size.width; val h = size.height; val line = Stroke(1.6.dp.toPx())
        fun at(x: Float, y: Float, side: Int) = Offset(w * (0.5f + side * 0.21f + x * 0.21f), h * (0.5f - y * 0.36f))
        fun way(pts: List<Pair<Float, Float>>, dots: Boolean = false) { for (s in intArrayOf(-1, 1)) { val c = if (s < 0) Color(0xFFA18CFF) else C.cyan
            val p = Path(); pts.forEachIndexed { i, (x, y) -> val o = at(x * s, y, s); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            drawPath(p, c.copy(alpha = if (dots) 0.35f else 0.9f), style = line)
            if (dots) for ((x, y) in pts) drawCircle(c, 2.1.dp.toPx(), at(x * s, y, s)) else pts.last().let { (x, y) -> drawCircle(Color.White, 2.1.dp.toPx(), at(x * s, y, s)) } } }
        fun curve(from: Float, to: Float, f: (Float) -> Pair<Float, Float>) = way(List(25) { f((from + (to - from) * it / 24f) * 2f * PI.toFloat()) })
        when (id) {
            "auto" -> for (i in 0 until 7) { val k = floatArrayOf(0.35f, 0.7f, 0.5f, 1f, 0.6f, 0.85f, 0.4f)[i]; drawRect(if (i < 3) Color(0xFFA18CFF) else C.cyan, Offset(w * (0.17f + i * 0.1f), h * (0.85f - 0.7f * k)), androidx.compose.ui.geometry.Size(w * 0.055f, h * 0.7f * k)) }
            "club" -> way(listOf(-0.8f to -0.7f, 0.7f to 0.8f, 0.9f to -0.4f, -0.5f to 0.9f, 0.1f to -0.9f), true)
            "show" -> way(listOf(-0.9f to 0.2f, -0.2f to 0.9f, 0.3f to -0.2f, 0.9f to 0.7f), true)
            "room" -> way(listOf(0.9f to -0.9f, 0.7f to 0.3f, 0.1f to 0.8f, -0.8f to 0.5f))
            "panels" -> for (i in 0 until 6) drawRect(if (i < 3) Color(0xFFA18CFF) else C.cyan, Offset(w * (0.14f + i * 0.1f + if (i > 2) 0.16f else 0f), h * 0.18f), androidx.compose.ui.geometry.Size(w * 0.045f, h * 0.64f))
            "whip" -> way(listOf(-0.7f to -0.9f, -0.35f to 0.9f, 0f to -0.9f, 0.35f to 0.9f, 0.7f to -0.9f))
            "beat" -> way(listOf(-1f to -0.5f, -0.5f to -0.5f, -0.25f to 0.9f, 0.05f to -0.9f, 0.3f to -0.5f, 1f to -0.5f))
            "chase" -> { drawCircle(Color(0xFFA18CFF), 4.5.dp.toPx(), at(0f, 0.35f, -1)); drawCircle(C.cyan.copy(alpha = 0.3f), 4.5.dp.toPx(), at(0f, -0.35f, 1)); way(listOf(-0.6f to -0.8f, 0.6f to -0.8f)) }
            "jump" -> way(listOf(-0.7f to 0.7f, 0.6f to 0.3f, -0.2f to -0.7f, 0.8f to -0.6f), true)
            "strobe" -> for (i in 0 until 4) drawRect(Color.White.copy(alpha = if (i % 2 == 0) 0.95f else 0.18f), Offset(w * (0.12f + i * 0.2f), h * 0.2f), androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.6f))
            "spin" -> { drawCircle(Color(0xFFA18CFF), h * 0.36f, center, style = line); drawCircle(C.cyan, h * 0.2f, center, style = line); drawCircle(Color.White, 2.1.dp.toPx(), Offset(w * 0.5f + h * 0.36f, h * 0.5f)) }
            "circle" -> curve(0f, 0.92f) { 0.72f * cos(it) to 0.85f * sin(it) }
            "eight" -> curve(0f, 0.96f) { 0.85f * sin(it) to 0.8f * sin(2f * it) }
            "cross" -> { drawLine(Color(0xFFA18CFF), Offset(w * 0.18f, h * 0.18f), Offset(w * 0.82f, h * 0.82f), line.width); drawLine(C.cyan, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.18f, h * 0.82f), line.width) }
            "sweep" -> curve(0.25f, 0.75f) { 0.9f * sin(it) to -0.5f - 0.9f * cos(it) }
            "gobo" -> for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; drawCircle(if (k % 2 == 0) Color(0xFFA18CFF) else C.cyan, 2.4.dp.toPx(), Offset(w * 0.5f + h * 0.32f * cos(a), h * 0.5f + h * 0.32f * sin(a))) }
            "fan" -> for (k in -2..2) { val a = k * 0.36f; drawLine(if (k <= 0) Color(0xFFA18CFF) else C.cyan, Offset(w * 0.5f, h * 0.9f), Offset(w * 0.5f + h * 0.72f * sin(a), h * 0.9f - h * 0.72f * cos(a)), line.width) }
            "rainbow" -> listOf(0xFFFF4040, 0xFFFFC030, 0xFF40E060, 0xFF40A0FF).forEachIndexed { i, c -> drawCircle(Color(c), h * (0.62f - i * 0.12f), Offset(w * 0.5f, h * 0.92f), style = line) }
            "spot" -> { drawCircle(Color(0xFFA18CFF), 4.dp.toPx(), at(0f, 0f, -1)); drawCircle(C.cyan, 4.dp.toPx(), at(0f, 0f, 1)) }
            else -> { drawCircle(Color(0xFFA18CFF).copy(alpha = 0.45f), 3.dp.toPx(), at(0f, -0.7f, -1)); drawCircle(C.cyan.copy(alpha = 0.45f), 3.dp.toPx(), at(0f, -0.7f, 1)) }
        }
    }
}

// ------------------------------------------------------------------------------------------ Culori, Modele
/** The heads stand still on the ceiling, lit, while a colour or a pattern is being picked. */
@Composable
internal fun PoseRow(live: Boolean) {
    val on by ShowController.pose.collectAsState()
    DisposableEffect(Unit) { onDispose { ShowController.poseHeads(false) } }
    Panel { ToggleRow("👁  Arată pe tavan", if (!live) "Apasă întâi Start" else if (on) "Capetele stau pe loc și arată ce alegi. Se oprește singur când ieși de aici" else "Capetele stau pe loc, aprinse, ca să vezi ce alegi", on) { v -> if (live) ShowController.poseHeads(v) } }
}

@Composable
internal fun ColourTab(st: ShowState, cfg: AppConfig, live: Boolean) {
    val prof = cfg.headProfile(); var side by remember { mutableIntStateOf(0) }          // which head: 0 = both
    val auto = st.headPalette == "auto" && st.headColor < 0 && st.headColorR < 0
    PoseRow(live)
    Panel("De unde iau culoarea") {
        ButtonGrid(listOf(true to "🔗 Ca panourile"), if (auto) true else null, columns = 1) { ShowController.setState { it.copy(headPalette = "auto", headColor = -1, headColorR = -1) } }
        Hint("Capetele și panourile au mereu aceeași culoare și o schimbă odată, după muzică.")
    }
    val named = prof?.colors.orEmpty().filter { !it.name.startsWith(SOLORAY_COLOR_PREFIX) }.distinctBy { it.rgb }
    val mixes = prof != null && prof.colors.isEmpty() && prof.red > 0
    val slots = if (mixes) (WHEEL_NAMES + (0xFFFFFF to "Alb")) else named.map { it.rgb to it.name }
    if (slots.isNotEmpty()) Panel("O singură culoare") {
        SegmentRow(listOf(0 to "Ambele", -1 to "Stânga", 1 to "Dreapta"), side) { side = it }
        val now = if (side < 0) st.headColor else if (side > 0) st.headColorR else if (st.headColor == st.headColorR) st.headColor else -2
        ButtonGrid(slots, now.takeIf { it >= 0 }, columns = 2, colors = { rgbColor(it) }) { rgb -> ShowController.setState { it.copy(headColor = if (side <= 0) rgb else it.headColor, headColorR = if (side >= 0) rgb else it.headColorR, headPalette = "auto") } }
        if (side != 0 && now >= 0) FlatButton("Lasă capul acesta ca panourile", Modifier.fillMaxWidth()) { ShowController.setState { if (side < 0) it.copy(headColor = -1) else it.copy(headColorR = -1) } }
        if (slots.size < 2) Hint("Sunt mai multe după ce înveți culorile aparatelor.")
    }
    Panel("Mai multe culori, doar pentru capete") { PaletteRow(st.headPalette) { v -> ShowController.setState { it.copy(headPalette = v, headColor = -1, headColorR = -1) } } }
    val rings = prof?.rings.orEmpty().filter { it.rgb != 0 }
    if (rings.isNotEmpty() || prof != null && prof.ringR > 0) Panel("Inelul din jurul lentilei") {
        val all = rings.map { it.rgb to it.name }.ifEmpty { WHEEL_NAMES + (0xFFFFFF to "Alb") }
        ChipGroup(listOf(-1 to "Ca raza", 0 to "Stins") + all, st.headRing, colors = { if (it > 0) rgbColor(it) else null }) { v -> ShowController.setState { it.copy(headRing = v) } }
    }
    if (Duos.storms(st.duo)) Hint("Levels MAX și Levels Color își aleg singure culorile.")
}

@Composable
internal fun PatternTab(st: ShowState, cfg: AppConfig, live: Boolean) {
    val prof = cfg.headProfile(); PoseRow(live)
    if (prof == null || prof.gobos.size < 2 && prof.prisms.size < 2) { Hint("Aparatele nu au modele în tabelul lor de canale."); return }
    if (prof.gobos.size > 1) Panel("Modelul din rază") {
        ButtonGrid(listOf(-1 to "🎵 Automat, după muzică"), st.headGobo, columns = 1) { ShowController.setState { it.copy(headGobo = -1) } }
        NumberGrid(listOf(0 to "Fără") + (1 until prof.gobos.size).map { it to "$it" }, st.headGobo) { v -> ShowController.setState { it.copy(headGobo = v) } }
        Hint("Aparatul nu spune cum arată fiecare model. Pornește «Arată pe tavan» și apasă pe rând ca să le vezi.")
    }
    if (prof.prisms.size > 1) Panel("Prisma") {
        ButtonGrid(listOf(-1 to "🎵 Automat") + prof.prisms.mapIndexed { i, s -> i to s.name }, st.headPrism) { v -> ShowController.setState { it.copy(headPrism = v) } }
        Hint("Prisma împarte raza în mai multe, răspândite pe tavan.")
    }
    Panel { ToggleRow("Am mașină de ceață", "Oprit: modele mari pe pereți și tavan. Pornit: și raze simple, care se văd în aer", cfg.haze) { v -> ShowController.editConfig { it.copy(haze = v) } } }
}

/** Small square buttons, five in a row. */
@Composable
private fun NumberGrid(items: List<Pair<Int, String>>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp); val per = 5
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (row in items.chunked(per)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((v, l) in row) { val sel = v == selected
            Box(Modifier.weight(1f).height(50.dp).clip(shape).then(if (sel) Modifier.background(C.accentCool) else Modifier.background(C.surface2).border(1.dp, C.border, shape)).clickable { onSelect(v) }, contentAlignment = Alignment.Center) {
                Text(l, color = if (sel) Color.White else C.text, fontSize = if (l.length > 2) 13.sp else 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
        repeat(per - row.size) { Spacer(Modifier.weight(1f)) } } }
}

// ------------------------------------------------------------------------------------------ Reglaje
@Composable
internal fun ReachPanel(cfg: AppConfig) = Panel("Cât de departe se mișcă") {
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
    if (cfg.guardDance && reach != null) ToggleRow("Tot tavanul, până la locurile arătate", "De exemplu până la ușă. Oprit = lumina rămâne aproape de cap și trece peste toată lumea", cfg.fixtures.filter { it.onFloor }.all { it.wholeCeiling }) { v ->
        ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { if (it.onFloor) it.copy(wholeCeiling = v) else it }) } }
    if (cfg.guardDance && reach != null) ToggleRow("Ferește draperiile din stânga", "Capul din stânga rămâne pe tavan și nu mai luminează lateral, pe draperii. Locurile arătate de tine rămân neschimbate", cfg.fixtures.filter { it.onFloor && it.side < 0 }.all { it.spareCurtain }) { v ->
        ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { if (it.onFloor && it.side < 0) it.copy(spareCurtain = v) else it }) } }
    val far = cfg.fixtures.filter { it.onFloor && it.wholeCeiling }
    if (cfg.guardDance && reach != null && far.isNotEmpty()) { val m = far.maxOf { it.ceilingShort }
        LabeledSlider("Se opresc mai devreme pe tavan cu", m, 0f..3f, if (m < 0.05f) "0 m" else "%.1f m".format(m).replace('.', ',')) { v -> ShowController.editConfig { c -> c.copy(fixtures = c.fixtures.map { if (it.onFloor) it.copy(ceilingShort = Math.round(v * 10) / 10f) else it }) } } }
    if (cfg.guardDance && reach != null && cfg.fixtures.any { it.onFloor && it.backDeg() == null }) Hint("Până arăți locurile la «Setarea capetelor» nu știu unde e peretele din spate, așa că lumina rămâne aproape de tavan.")
}
