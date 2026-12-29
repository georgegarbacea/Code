package ro.geovila.lightstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.UiFrame
import ro.geovila.lightstudio.core.SongColours
import ro.geovila.lightstudio.core.Choreo
import ro.geovila.lightstudio.core.ConfigJson
import ro.geovila.lightstudio.core.Effects
import ro.geovila.lightstudio.core.MAX_USER_SCENES
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Moods
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.QuickFx
import ro.geovila.lightstudio.core.Scenes
import ro.geovila.lightstudio.core.ShowStep
import ro.geovila.lightstudio.core.SongPart
import ro.geovila.lightstudio.core.Transition
import ro.geovila.lightstudio.core.UserShow
import ro.geovila.lightstudio.core.ShowState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val LINE = Color(0xFF232838)
private val SEL = Color(0xFF1C1B33)

/** The words on the "now" card: they change only when what they say changes. */
data class NowText(val bpm: String, val effect: String, val figure: String, val part: String, val stage: String, val style: String, val effectId: String, val paletteId: String, val limited: Boolean) {
    companion object {
        fun of(f: UiFrame): NowText {
            val m = f.moment
            val part = when {
                f.quick != null -> f.quick.label
                m.climaxIn in 0f..8.99f && m.tension > 0.55f -> "Vârf în ${m.climaxIn.toInt() + 1}"
                m.part == SongPart.SILENCE -> ""
                else -> m.part.label
            }
            return NowText(if (f.bpm > 0 && !f.silent) "${f.bpm.toInt()}" else "–", f.effect, if (f.choreo == Choreo.NONE) f.program else f.choreo.label, part, f.stage, f.style.removePrefix("GeoVila "), f.effectId, f.paletteId, f.limited)
        }
    }
}

/** What plays now: tempo, effect, choreography, where the song is – and its energy, drawn live. */
@Composable
fun NowCard(line: String, dot: Color, frameOf: () -> UiFrame) {
    val now by remember { derivedStateOf { NowText.of(frameOf()) } }
    val st by ShowController.state.collectAsState()
    val song by ShowController.songNow.collectAsState()
    val known by remember { derivedStateOf { val f = frameOf(); if (f.song.isEmpty()) "" else "🎓 ${f.song}" + (if (f.toDrop in 0f..30f) " · drop în ${kotlin.math.ceil(f.toDrop).toInt()} s" else if (f.songPart == ro.geovila.lightstudio.core.SongPart.DROP) " · DROP" else " · ${ShowController.songClock(f.songAt)}") } }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, LINE, shape).padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(58.dp)) {
                Text(if (st.blackout) "–" else now.bpm, color = C.text, fontSize = 27.sp, lineHeight = 28.sp, fontWeight = FontWeight.Light, maxLines = 1)
                Text("BPM", color = C.muted, fontSize = 9.5.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(if (st.blackout) "Totul stins" else now.effect, color = C.text, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(now.style, now.stage, now.figure).filter { it.isNotEmpty() }.joinToString(" · "), color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (now.part.isNotEmpty() && !st.blackout) Text(now.part, color = if (now.part.startsWith("Vârf")) C.warn else C.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(C.surface2).padding(horizontal = 8.dp, vertical = 4.dp))
        }
        EnergyView(frameOf)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(7.dp))
            Text(if (known.isNotEmpty() && !st.blackout) known else if (song != null) "Recunosc: ${song!!.name} · coregrafia preferată" else if (now.limited) "$line · anti-flash" else line, color = C.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Four beats of the bar and the energy of the song as a thin scale; the amber mark is the tension building up. */
@Composable
private fun EnergyView(frameOf: () -> UiFrame) {
    Canvas(Modifier.fillMaxWidth().height(12.dp).semantics { contentDescription = "Energia muzicii" }) {
        val f = frameOf(); val h = size.height; val r = h * 0.27f
        for (k in 0 until 4) {
            val on = f.bpm > 0f && !f.silent && f.beatCount % 4 == k
            drawCircle(if (on) C.text else LINE, r, Offset(r + k * h * 0.95f, h / 2f), alpha = if (on) (1f - 0.7f * f.beatPhase).coerceIn(0.3f, 1f) else 1f)
        }
        val x0 = 58.dp.toPx(); val n = 36; val gap = 2.dp.toPx(); val bw = (size.width - x0 - gap * (n - 1)) / n
        val e = f.moment.energy * n; val t = (f.moment.tension * (n - 1)).toInt()
        for (i in 0 until n) {
            val x = x0 + i * (bw + gap)
            val lit = (e - i).coerceIn(0f, 1f)
            drawRoundRect(LINE, Offset(x, h * 0.3f), Size(bw, h * 0.4f), CornerRadius(2f))
            if (lit > 0f) drawRoundRect(C.cyan, Offset(x, h * 0.3f), Size(bw, h * 0.4f), CornerRadius(2f), alpha = 0.35f + 0.65f * lit)
            if (i == t && f.moment.tension > 0.08f) drawRoundRect(C.warn, Offset(x, 0f), Size(bw, h), CornerRadius(2f))
        }
    }
}

/** A plain, flat card: a name, one line, and a thin stripe in the colours it plays with. */
@Composable
fun MoodCard(name: String, hint: String, palettes: List<String>, selected: Boolean, modifier: Modifier = Modifier, large: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(if (selected) SEL else C.surface).border(if (selected) 1.5.dp else 1.dp, if (selected) C.violet else LINE, shape).clickable(onClick = onClick)
        .padding(start = 13.dp, end = 13.dp, top = if (large) 14.dp else 11.dp, bottom = 11.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = C.text, fontSize = if (large) 17.sp else 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = if (large) 21.sp else 17.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (hint.isNotEmpty()) Text(hint, color = C.muted, fontSize = if (large) 12.sp else 11.sp, lineHeight = 14.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PaletteStripe(palettes, Modifier.padding(top = 9.dp), if (selected) 1f else 0.7f)
    }
}

/** The colours of a few palettes, side by side in one thin line. */
@Composable
fun PaletteStripe(ids: List<String>, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val cols = remember(ids) { ids.take(4).flatMap { id -> val p = Palette.byId(id); List(5) { k -> val c = p.rgb((k + 0.5f) / 5f); val m = maxOf(c[0], c[1], c[2], 0.45f); Color(c[0] / m, c[1] / m, c[2] / m) } } }
    Canvas(modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))) {
        val w = size.width / cols.size
        cols.forEachIndexed { i, c -> drawRect(c, Offset(i * w, 0f), Size(w + 1f, size.height), alpha = alpha) }
    }
}

@Composable
fun SectionTitle(text: String, trailing: String? = null, onTrailing: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onTrailing).padding(horizontal = 6.dp, vertical = 3.dp))
    }
}

/** The intelligent modes: the AI Director on its own, the others in pairs. */
@Composable
fun MoodGrid(columns: Int = 2) {
    val st by ShowController.state.collectAsState()
    val frameS = ShowController.frame.collectAsState()
    val stage by remember { derivedStateOf { frameS.value.stage } }
    fun on(id: String) = st.mode == Mode.PARTY && st.partyStyle == id && !st.blackout
    fun pick(id: String) = ShowController.setState { it.copy(mode = Mode.PARTY, partyStyle = id, partyPalette = "auto", blackout = false, headFx = "auto") }
    val ai = Moods.byId(Moods.DIRECTOR)!!
    MoodCard(ai.name, ai.hint, listOf("midnight", "purpledream", "carpsunset", "liquidgold"), on(ai.id), Modifier.fillMaxWidth(), large = true) { pick(ai.id) }
    for (row in Moods.ALL.filter { it.id != ai.id }.chunked(columns)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in row) MoodCard(m.name, m.hint, m.stages.flatMap { it.palettes.take(2) }.distinct(), on(m.id), Modifier.weight(1f).fillMaxHeight()) { pick(m.id) }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
    val cur = if (st.mode == Mode.PARTY && !st.blackout) Moods.byId(st.partyStyle) else null
    if (cur != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlatButton("Altă imagine", Modifier.weight(1f)) { ShowController.nextLook() }
        if (cur.stages.size > 1) FlatButton("Etapa următoare", Modifier.weight(1f), sub = stage) { ShowController.nextStage() }
    }
}

/** Effects for the wall and the heads together: a row to swipe, or (on the Heads page) all of them at once. */
@Composable
fun DuoCards(grid: Boolean = false) {
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    // the pair that needs the map of the room is offered once there is one
    val duos = ro.geovila.lightstudio.core.Duos.ALL.filter { it.look != "room" || ro.geovila.lightstudio.core.roomReady(cfg) }
    var ask by remember { mutableStateOf<ro.geovila.lightstudio.core.Duo?>(null) }
    val sync = rememberSyncStart(run = false)
    @Composable fun card(d: ro.geovila.lightstudio.core.Duo, m: Modifier) =
        MoodCard(d.name, d.hint, listOf(d.palette), st.duo == d.id && !st.blackout, m) {
            if (d.id == ro.geovila.lightstudio.core.Duos.SYNC2) sync() else if (ro.geovila.lightstudio.core.Duos.flashes(d.id) && st.duo != d.id) ask = d else ShowController.setState { d.apply(it) }
        }
    val left by ShowController.maxLeft.collectAsState()
    if (ro.geovila.lightstudio.core.Duos.storms(st.duo) && left > 0) Hint("${ro.geovila.lightstudio.core.Duos.byId(st.duo)?.name} se oprește singur în $left min.", warn = true)
    ask?.let { d ->
        AlertDialog(onDismissRequest = { ask = null }, containerColor = C.surface,
            title = { Text("⚠ Stroboscop rapid", color = C.warn) },
            text = { Text((if (ro.geovila.lightstudio.core.Duos.storms(d.id)) "${d.name} aprinde și stinge luminile de până la ${ro.geovila.lightstudio.core.LevelsShow.STORM_A_SECOND.toInt()} ori pe secundă, la intensitate maximă. E intervalul cel mai periculos pentru epilepsie. Se oprește singur după ${cfg.safety.maxMinutes.let { if (it == 60) "o oră" else "$it minute" }}." else "Levels aprinde și stinge luminile de circa 10 ori pe secundă.") + " Nu e recomandat persoanelor cu epilepsie sau sensibile la lumini: poate declanșa crize.\n\nPornește-l doar dacă toți cei din cameră știu și sunt de acord.", color = C.text) },
            confirmButton = { TextButton({ ShowController.setState { d.apply(it) }; ask = null }) { Text("Pornesc", color = C.warn) } },
            dismissButton = { TextButton({ ask = null }) { Text("Nu") } })
    }
    if (grid) for (row in duos.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in row) card(d, Modifier.weight(1f).fillMaxHeight())
    } else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in duos) card(d, Modifier.width(168.dp).fillMaxHeight())
    }
}

/** The Carpathian Collection as a row of quiet cards. */
@Composable
fun CarpathianRow() {
    val st by ShowController.state.collectAsState()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (s in Scenes.CARPATHIAN) MoodCard(s.name, "", listOf(Effects.info(s.effect).palette), st.mode == Mode.LOUNGE && st.loungeScene == s.id && !st.blackout, Modifier.width(134.dp).fillMaxHeight()) {
            ShowController.setState { it.copy(mode = Mode.LOUNGE, loungeScene = s.id, blackout = false) } }
    }
}

@Composable
fun FlatButton(label: String, modifier: Modifier = Modifier, sub: String = "", selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.heightIn(min = 42.dp).clip(shape).background(if (selected) SEL else C.surface2).border(1.dp, if (selected) C.violet else LINE, shape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(label, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text("acum: $sub", color = C.muted, fontSize = 10.sp, maxLines = 1)
    }
}

// ------------------------------------------------------------------------------------------ Quick FX
/** Six moments under the thumb, always on the screen during the party. */
@Composable
fun QuickFxRow() {
    val frameS = ShowController.frame.collectAsState()
    val on by remember { derivedStateOf { frameS.value.quick } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (q in QuickFx.entries) {
            val sel = on == q; val shape = RoundedCornerShape(13.dp)
            Column(Modifier.weight(1f).clip(shape).background(if (sel) SEL else C.surface).border(if (sel) 1.5.dp else 1.dp, if (sel) C.cyan else LINE, shape).clickable { ShowController.quickFx(q) }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                FxGlyph(q, if (sel) C.cyan else C.text)
                Text(q.label, color = if (sel) C.text else C.muted, fontSize = 8.6.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun FxGlyph(q: QuickFx, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width; val c = Offset(w / 2f, w / 2f); val s = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round); val sw = s.width
        fun ray(a: Float, r0: Float, r1: Float) = drawLine(color, Offset(c.x + cos(a) * r0 * w, c.y + sin(a) * r0 * w), Offset(c.x + cos(a) * r1 * w, c.y + sin(a) * r1 * w), sw, StrokeCap.Round)
        when (q) {
            QuickFx.DROP -> for (k in 0..1) drawPath(Path().apply { moveTo(w * 0.22f, w * (0.22f + 0.3f * k)); lineTo(w * 0.5f, w * (0.48f + 0.3f * k)); lineTo(w * 0.78f, w * (0.22f + 0.3f * k)) }, color, style = s)
            QuickFx.FREEZE -> for (k in 0..5) { val a = k * PI.toFloat() / 3f; ray(a, 0f, 0.42f); val px = c.x + cos(a) * 0.27f * w; val py = c.y + sin(a) * 0.27f * w
                for (d in listOf(-0.8f, 0.8f)) drawLine(color, Offset(px, py), Offset(px + cos(a + d) * 0.13f * w, py + sin(a + d) * 0.13f * w), sw * 0.8f, StrokeCap.Round) }
            QuickFx.EXPLOSION -> { for (k in 0..7) ray(k * PI.toFloat() / 4f, 0.24f, if (k % 2 == 0) 0.46f else 0.36f); drawCircle(color, w * 0.09f, c) }
            QuickFx.WAVE -> for (k in 0..1) drawPath(Path().apply { for (i in 0..20) { val x = w * (0.06f + 0.88f * i / 20f); val y = w * (0.37f + 0.26f * k) + w * 0.12f * sin(i / 20f * 2f * PI.toFloat()); if (i == 0) moveTo(x, y) else lineTo(x, y) } }, color, style = s)
            QuickFx.CONFETTI -> for ((x, y, a) in listOf(Triple(0.2f, 0.25f, 0.5f), Triple(0.55f, 0.15f, 2.2f), Triple(0.82f, 0.38f, 1.1f), Triple(0.38f, 0.52f, 2.8f), Triple(0.68f, 0.66f, 0.3f), Triple(0.22f, 0.8f, 1.6f), Triple(0.52f, 0.88f, 0.8f)))
                drawLine(color, Offset(x * w, y * w), Offset((x + 0.11f * cos(a)) * w, (y + 0.11f * sin(a)) * w), sw * 1.3f, StrokeCap.Round)
            QuickFx.FIREWORKS -> { val o = Offset(w * 0.5f, w * 0.36f); for (k in 0..7) { val a = k * PI.toFloat() / 4f; drawCircle(color, sw * 0.62f, Offset(o.x + cos(a) * 0.32f * w, o.y + sin(a) * 0.32f * w)); drawCircle(color, sw * 0.45f, Offset(o.x + cos(a) * 0.17f * w, o.y + sin(a) * 0.17f * w)) }
                drawLine(color, Offset(w * 0.5f, w * 0.7f), Offset(w * 0.5f, w * 0.95f), sw, StrokeCap.Round) }
        }
    }
}

// ------------------------------------------------------------------------------------------ favourites, sleep
@Composable
fun FavouritesRow(onSave: () -> Unit) {
    val cfg by ShowController.config.collectAsState()
    var last by rememberSaveable { mutableStateOf("") }
    var ask by remember { mutableStateOf("") }
    SectionTitle("Favorite", "+ Salvează ce merge acum", onSave)
    if (cfg.userScenes.isEmpty()) Text("Când îți place cum arată camera, apasă ♥: se păstrează culorile, intensitatea, viteza și coregrafia.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 2.dp))
    else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (s in cfg.userScenes.reversed()) {
            val shape = RoundedCornerShape(12.dp); val sel = last == s.name
            Row(Modifier.clip(shape).background(if (sel) SEL else C.surface).border(1.dp, if (sel) C.violet else LINE, shape).clickable { ShowController.applyScene(s); last = s.name }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(s.name, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(when (s.mode) { "DJ" -> Effects.info(s.effect).name; "PARTY" -> styleName(s.style); "LOUNGE" -> Scenes.byId(s.scene)?.name ?: "Lounge"; else -> "Lumină caldă" }, color = C.muted, fontSize = 10.5.sp, maxLines = 1)
                }
                Text("✕", color = C.muted, fontSize = 13.sp, modifier = Modifier.clip(CircleShape).clickable { ask = s.name }.padding(horizontal = 12.dp, vertical = 12.dp))
            }
        }
    }
    if (ask.isNotEmpty()) AlertDialog({ ask = "" }, containerColor = C.surface, title = { Text("Ștergi «$ask»?") }, confirmButton = { TextButton({ ShowController.deleteScene(ask); ask = "" }) { Text("Șterge", color = C.danger) } },
        dismissButton = { TextButton({ ask = "" }) { Text("Renunță") } })
}

fun styleName(id: String): String = when { id == "auto" -> "Auto DJ"; id == ro.geovila.lightstudio.core.ELEGANT -> "Petrecere elegantă"; id.startsWith(UserShow.PREFIX) -> id.removePrefix(UserShow.PREFIX); else -> Moods.byId(id)?.name ?: ro.geovila.lightstudio.core.Party.style(id).name }

@Composable
fun FavouriteDialog(onClose: () -> Unit) {
    val cfg by ShowController.config.collectAsState(); val st by ShowController.state.collectAsState()
    val fr = remember { ShowController.frame.value }
    var name by rememberSaveable { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val def = "Favorit ${cfg.userScenes.size + 1}"
    AlertDialog(onClose, containerColor = C.surface, title = { Text("Păstrează la Favorite") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput("Nume (opțional)", name, Modifier.fillMaxWidth()) { name = it.take(24) }
            if (st.mode != Mode.DJ && st.mode != Mode.CHALET) FlatButton("Imaginea de acum", Modifier.fillMaxWidth()) { ShowController.saveScene(name.ifBlank { fr.effect.ifBlank { def } }, look = true); onClose() }
            FlatButton(when (st.mode) { Mode.PARTY -> "Modul «${styleName(st.partyStyle)}» cu reglajele lui"; Mode.LOUNGE -> "Scena cu reglajele ei"; else -> "Lumina cu reglajele ei" }, Modifier.fillMaxWidth()) { ShowController.saveScene(name.ifBlank { def }); onClose() }
            if (cfg.musicMemory) FlatButton("Ține minte pentru melodia asta", Modifier.fillMaxWidth()) {
                if (ShowController.likeSong()) onClose() else msg = "Mai lasă melodia să cânte câteva secunde (are nevoie de cel puțin 12)." }
            if (msg.isNotEmpty()) Text(msg, color = C.warn, fontSize = 12.sp)
            if (cfg.userScenes.size >= MAX_USER_SCENES) Text("Sunt $MAX_USER_SCENES favorite: următorul îl înlocuiește pe cel mai vechi.", color = C.muted, fontSize = 12.sp)
        } }, confirmButton = {}, dismissButton = { TextButton(onClose) { Text("Renunță") } })
}

/** Minutes left of the sleep timer, refreshed while it runs; -1 = off. */
@Composable
fun sleepLeft(): Int {
    val s by ShowController.sleep.collectAsState()
    var left by remember { mutableIntStateOf(-1) }
    LaunchedEffect(s) { while (s != null) { left = (s!!.leftS(System.currentTimeMillis()) + 59) / 60; kotlinx.coroutines.delay(1000) }; left = -1 }
    return if (s == null) -1 else left
}

@Composable
fun SleepDialog(onClose: () -> Unit) {
    val left = sleepLeft()
    AlertDialog(onClose, containerColor = C.surface, title = { Text("Sleep Timer") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (left >= 0) "Luminile se sting treptat; mai sunt $left min." else "Lumina scade încet, fără să se observe, iar la final totul se stinge.", color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
            for (row in listOf(listOf(15, 30, 45), listOf(60, 90, 120))) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (m in row) FlatButton("$m min", Modifier.weight(1f)) { ShowController.sleepIn(m); onClose() } }
            if (left >= 0) FlatButton("Oprește temporizatorul", Modifier.fillMaxWidth()) { ShowController.sleepIn(0); onClose() }
        } }, confirmButton = {}, dismissButton = { TextButton(onClose) { Text("Închide") } })
}

// ------------------------------------------------------------------------------------------ advanced
@Composable
fun Expandable(title: String, sub: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, LINE, shape)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); if (sub.isNotEmpty()) Text(sub, color = C.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Canvas(Modifier.size(14.dp)) { val w = size.width; val a = if (open) 0.65f else 0.35f; drawPath(Path().apply { moveTo(w * 0.1f, w * a); lineTo(w * 0.5f, w * (1f - a)); lineTo(w * 0.9f, w * a) }, C.muted, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)) }
        }
        if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

private fun word(v: Float) = when { v < 0.2f -> "minim"; v < 0.42f -> "redus"; v <= 0.58f -> "normal"; v <= 0.8f -> "ridicat"; else -> "maxim" }

/** The eight atmosphere controls: they shape every compatible effect and the heads together. */
@Composable
fun AtmosphereControls() {
    val st by ShowController.state.collectAsState()
    fun pct(v: Float) = "${(v * 100).toInt()}%"
    LabeledSlider("Intensitate", st.brightness, 0.05f..1f, pct(st.brightness)) { v -> ShowController.setState { it.copy(brightness = v) } }
    LabeledSlider("Dinamica mișcărilor", st.speed, 0.2f..2f, "%.1f×".format(st.speed)) { v -> ShowController.setState { it.copy(speed = v) } }
    LabeledSlider("Reactivitate muzicală", st.reactivity, 0f..1f, word(st.reactivity)) { v -> ShowController.setState { it.copy(reactivity = v) } }
    LabeledSlider("Diversitatea efectelor", st.diversity, 0f..1f, word(st.diversity)) { v -> ShowController.setState { it.copy(diversity = v) } }
    LabeledSlider("Frecvența tranzițiilor", st.transitions, 0f..1f, word(st.transitions)) { v -> ShowController.setState { it.copy(transitions = v) } }
    LabeledSlider("Finețea trecerilor", st.smooth, 0f..1f, if (st.smooth < 0.35f) "scurte" else if (st.smooth > 0.65f) "foarte lungi" else "line") { v -> ShowController.setState { it.copy(smooth = v) } }
    LabeledSlider("Complexitatea vizuală", st.complexity, 0f..1f, word(st.complexity)) { v -> ShowController.setState { it.copy(complexity = v) } }
    LabeledSlider("Intensitate moving head", st.headsLevel, 0f..1f, pct(st.headsLevel)) { v -> ShowController.setState { it.copy(headsLevel = v) } }
    LabeledSlider("Viteza moving head", st.headsSpeed, 0f..1f, word(st.headsSpeed)) { v -> ShowController.setState { it.copy(headsSpeed = v) } }
    ToggleRow("Smart Palette", "Culorile rămân în aceeași familie, fără schimbări la întâmplare", st.smartPalette) { v -> ShowController.setState { it.copy(smartPalette = v) } }
    if (listOf(st.reactivity, st.diversity, st.transitions, st.smooth, st.complexity, st.headsSpeed).any { it != 0.5f } || st.speed != 1f)
        FlatButton("Revino la valorile normale", Modifier.fillMaxWidth()) { ShowController.setState { it.copy(reactivity = 0.5f, diversity = 0.5f, transitions = 0.5f, smooth = 0.5f, complexity = 0.5f, headsSpeed = 0.5f, speed = 1f) } }
}

/** The figure wall and heads dance together: chosen by the mode, or one picked by hand. */
@Composable
fun ChoreoPicker() {
    val st by ShowController.state.collectAsState()
    ChipGroup(listOf("auto" to "Automat") + Choreo.FIGURES.map { it.name to it.label } + ("off" to "Fără"), st.choreo) { v -> ShowController.setState { it.copy(choreo = v) } }
    Text(when (st.choreo) { "auto" -> "Modurile inteligente aleg coregrafia; stilurile clasice își păstrează mișcările."; "off" -> "Peretele și proiectoarele merg separat, ca înainte."; else -> (Choreo.byId(st.choreo)?.hint ?: "") + "." }, color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
}

/** „Învață piesa”: one listening from beginning to end, then the lights know the drops before they come. */
@Composable
fun LearnSongCard() {
    val status by ShowController.status.collectAsState(); val songs by ShowController.learned.collectAsState()
    val sec by ShowController.learning.collectAsState(); val said by ShowController.lesson.collectAsState(); val frameS = ShowController.frame.collectAsState()
    val playing by remember { derivedStateOf { frameS.value.song } }
    var name by remember { mutableStateOf("") }; var list by rememberSaveable { mutableStateOf(false) }
    var warn by remember { mutableStateOf<String?>(null) }; var forget by remember { mutableStateOf<String?>(null) }
    Panel {
        when {
            sec >= 0f -> {
                Text(if (sec == 0f) "Pornește piesa acum, de la început" else "Ascult… ${ShowController.songClock(sec)}", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Hint("Las-o să cânte până la capăt; mă opresc singur când se termină. Dacă știi dropul, apasă butonul exact când vine.")
                if (sec > 0f) BigButton("Aici e dropul", Modifier.fillMaxWidth(), color = C.violet, height = 56.dp) { ShowController.dropHere() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlatButton("Renunț", Modifier.weight(1f)) { ShowController.cancelLesson() }
                    if (sec > 0f) FlatButton("Gata, s-a terminat", Modifier.weight(1f)) { ShowController.finishLesson() }
                }
            }
            playing.isNotEmpty() -> {
                Text("Știu piesa: $playing", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Hint("Dacă dropul nu cade bine, apasă exact când vine: îl mut acolo.")
                BigButton("Aici e dropul", Modifier.fillMaxWidth(), color = C.violet, height = 56.dp) { ShowController.dropHere() }
                songs.firstOrNull { it.name == playing }?.let { SongDress(it) }
            }
            !status.live -> Hint("Apasă Start, apoi pot învăța o piesă: o ascult o dată, de la început la sfârșit, și data viitoare știu dinainte când vine dropul.")
            else -> {
                Hint("Ascult piesa o dată, de la început la sfârșit. Data viitoare o recunosc singur, după vreo 10 secunde, și știu dinainte când vine dropul. Păstrez doar harta ei, pe acest telefon; sunetul nu se înregistrează.")
                TextInput("Numele piesei", name, Modifier.fillMaxWidth()) { name = it }
                BigButton("🎓 Învață piesa", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.learnSong(name); name = "" }
            }
        }
        if (said.isNotEmpty()) Text(said, color = C.text, fontSize = 13.sp, lineHeight = 17.sp)
        if (songs.isNotEmpty()) FlatButton(if (list) "Ascunde piesele" else if (songs.size == 1) "O piesă învățată" else "${songs.size} piese învățate", Modifier.fillMaxWidth()) { list = !list }
        if (list) for (s in songs.asReversed()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.surface2).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${s.name} · ${ShowController.songClock(s.seconds)}${if (s.bpm > 0f) " · ${s.bpm.toInt()} BPM" else ""}", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (s.drops.isEmpty()) Hint("Fără drop. Pune piesa și apasă „Aici e dropul”.")
            else for (row in s.drops.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (d in row) FlatButton("${ShowController.songClock(d)} ✕") { ShowController.removeDrop(s.name, d) } }
            SongDress(s)
            ToggleRow("Levels Color la drop", "Stroboscop rapid, pornește singur", s.storm, warn = s.storm) { v -> if (v) warn = s.name else ShowController.allowStorm(s.name, false) }
            FlatButton("Uită piesa", Modifier.fillMaxWidth()) { forget = s.name }
        }
    }
    warn?.let { n -> AlertDialog({ warn = null }, containerColor = C.surface, title = { Text("⚠ Stroboscop rapid", color = C.warn) },
        text = { Text("La dropul din „$n” luminile se vor aprinde și stinge de până la ${ro.geovila.lightstudio.core.LevelsShow.STORM_A_SECOND.toInt()} ori pe secundă, la intensitate maximă, vreo 8 măsuri. Pornesc singure, fără să mai întreb, de fiecare dată când se aude piesa în modul Party. Poate declanșa crize la persoanele cu epilepsie fotosensibilă: anunță-i pe toți înainte. În modul pentru oaspeți rămâne lent.", color = C.text) },
        confirmButton = { TextButton({ ShowController.allowStorm(n, true); warn = null }) { Text("Permit", color = C.warn) } }, dismissButton = { TextButton({ warn = null }) { Text("Nu", color = C.muted) } }) }
    forget?.let { n -> AlertDialog({ forget = null }, containerColor = C.surface, title = { Text("Uit piesa „$n”?") },
        confirmButton = { TextButton({ ShowController.forgetLearned(n); forget = null }) { Text("Uită", color = C.danger) } }, dismissButton = { TextButton({ forget = null }) { Text("Nu", color = C.muted) } }) }
}

/** What a learned song wears: the colours of its verse on the left, those of its chorus on the right. */
@Composable
private fun SongDress(s: ro.geovila.lightstudio.core.LearnedSong) {
    val now = s.dress?.id ?: SongColours.NONE
    Text("Culorile piesei: strofă → refren", color = C.muted, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (c in SongColours.ALL) Swatch(c.name, (c.verse.toList() + c.chorus.toList()).map { rgbColor(it) }, now == c.id, 96.dp) { ShowController.dressSong(s.name, c.id) }
        Swatch("Ca efectul", listOf(Color(0xFF2A2F42), Color(0xFF4A5068), Color(0xFF2A2F42)), now == SongColours.NONE, 96.dp) { ShowController.dressSong(s.name, SongColours.NONE) }
    }
}

@Composable
fun MusicMemoryControls() {
    val cfg by ShowController.config.collectAsState(); val n by ShowController.songCount.collectAsState()
    var ask by remember { mutableStateOf(false) }
    ToggleRow("Music Memory", "Recunoaște melodiile și pornește coregrafia care ți-a plăcut", cfg.musicMemory) { v -> ShowController.editConfig { it.copy(musicMemory = v) } }
    if (cfg.musicMemory) {
        Text("$n ${if (n == 1) "melodie ținută" else "melodii ținute"} minte. În timpul melodiei apasă ♥ → «Ține minte pentru melodia asta». Se păstrează doar o amprentă, pe acest telefon; sunetul nu se înregistrează.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
        if (n > 0) FlatButton("Uită toate melodiile", Modifier.fillMaxWidth()) { ask = true }
    }
    if (ask) AlertDialog({ ask = false }, containerColor = C.surface, title = { Text("Uit toate melodiile?") }, confirmButton = { TextButton({ ShowController.forgetSongs(); ask = false }) { Text("Uită", color = C.danger) } }, dismissButton = { TextButton({ ask = false }) { Text("Renunță") } })
}

// ------------------------------------------------------------------------------------------ Show Builder
private val TRANS = listOf("FADE" to "Lin", "CENTER_OUT" to "Din centru", "EDGES_IN" to "Spre centru", "RISE" to "De jos în sus", "DISSOLVE" to "Dizolvare")
private fun time(s: Float) = if (s < 60f) "${s.toInt()} s" else "%d:%02d min".format(s.toInt() / 60, s.toInt() % 60)

@Composable
fun ShowBuilder() {
    val cfg by ShowController.config.collectAsState(); val st by ShowController.state.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }           // the show being edited, as JSON (survives turning the phone)
    var open by rememberSaveable { mutableIntStateOf(-1) }
    var pick by remember { mutableStateOf("") }
    val d = remember(draft) { if (draft.isEmpty()) null else ConfigJson.decodeFromString(UserShow.serializer(), draft) }
    fun put(s: UserShow?) { draft = if (s == null) "" else ConfigJson.encodeToString(UserShow.serializer(), s) }
    if (d == null) {
        if (cfg.userShows.isEmpty()) Text("Un spectacol făcut de tine: efecte unul după altul, cu durata, culorile, coregrafia și trecerea dintre ele.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
        for (s in cfg.userShows) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val on = st.mode == Mode.PARTY && st.partyStyle == UserShow.PREFIX + s.name
            Column(Modifier.weight(1f)) { Text(s.name, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${s.steps.size} pași · ${time(s.seconds)}${if (s.loop) " · se reia" else ""}", color = C.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            FlatButton(if (on) "Următorul" else "Redă", selected = on) { if (on) ShowController.nextLook() else ShowController.playShow(s.name) }
            FlatButton("Editează") { put(s); open = -1 }
        }
        FlatButton("+ Show nou", Modifier.fillMaxWidth()) { put(UserShow("Show ${cfg.userShows.size + 1}", listOf(ShowStep()))); open = 0 }
        return
    }
    fun step(i: Int, f: (ShowStep) -> ShowStep) = put(d.copy(steps = d.steps.mapIndexed { k, s -> if (k == i) f(s) else s }))
    TextInput("Numele show-ului", d.name, Modifier.fillMaxWidth()) { put(d.copy(name = it.take(24))) }
    d.steps.forEachIndexed { i, s ->
        val shape = RoundedCornerShape(12.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(C.surface2).border(1.dp, if (open == i) C.violet else LINE, shape)) {
            Row(Modifier.fillMaxWidth().clickable { open = if (open == i) -1 else i }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = C.muted, fontSize = 13.sp, modifier = Modifier.width(22.dp))
                Column(Modifier.weight(1f)) { Text(Effects.info(s.effect).name, color = C.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${Choreo.byId(s.choreo)?.label ?: "–"} · ${if (s.palette == "auto") "culorile efectului" else Palette.byId(s.palette).name}", color = C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(time(s.seconds), color = C.text, fontSize = 12.5.sp)
            }
            if (open == i) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatButton("Efect: ${Effects.info(s.effect).name}", Modifier.fillMaxWidth()) { pick = "effect" }
                PaletteRow(s.palette) { v -> step(i) { it.copy(palette = v) } }
                Text("Coregrafie", color = C.muted, fontSize = 12.sp)
                ChipGroup(Choreo.entries.map { it.name to it.label }, s.choreo) { v -> step(i) { it.copy(choreo = v) } }
                // the slider is finer for short steps than for long ones
                val pos = kotlin.math.sqrt((s.seconds - 5f) / 1795f)
                LabeledSlider("Durată", pos, 0f..1f, time(s.seconds)) { v -> val sec = 5f + 1795f * v * v; val q = if (sec < 60f) kotlin.math.round(sec) else kotlin.math.round(sec / 5f) * 5f; step(i) { it.copy(seconds = q, fade = minOf(it.fade, q)) } }
                Text("Tranziție", color = C.muted, fontSize = 12.sp)
                ChipGroup(TRANS, s.transition) { v -> step(i) { it.copy(transition = v) } }
                LabeledSlider("Durata tranziției", s.fade, 0.3f..minOf(30f, maxOf(1f, s.seconds)), "%.1f s".format(s.fade)) { v -> step(i) { it.copy(fade = v) } }
                LabeledSlider("Intensitate", s.level, 0.1f..1f, "${(s.level * 100).toInt()}%") { v -> step(i) { it.copy(level = v) } }
                LabeledSlider("Viteză", s.speed, 0.2f..2f, "%.1f×".format(s.speed)) { v -> step(i) { it.copy(speed = v) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (i > 0) FlatButton("Mai sus", Modifier.weight(1f)) { put(d.copy(steps = d.steps.toMutableList().also { l -> val x = l.removeAt(i); l.add(i - 1, x) })); open = i - 1 }
                    if (i < d.steps.size - 1) FlatButton("Mai jos", Modifier.weight(1f)) { put(d.copy(steps = d.steps.toMutableList().also { l -> val x = l.removeAt(i); l.add(i + 1, x) })); open = i + 1 }
                    if (d.steps.size > 1) FlatButton("Șterge", Modifier.weight(1f)) { put(d.copy(steps = d.steps.filterIndexed { k, _ -> k != i })); open = -1 }
                }
            }
        }
    }
    if (d.steps.size < UserShow.MAX_STEPS) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlatButton("+ Pas nou", Modifier.weight(1f)) { put(d.copy(steps = d.steps + ShowStep())); open = d.steps.size }
        FlatButton("+ Imaginea de acum", Modifier.weight(1f)) { val f = ShowController.frame.value
            put(d.copy(steps = d.steps + ShowStep(f.effectId.ifEmpty { "liquid_gold" }, f.paletteId.ifEmpty { "auto" }, f.choreo.name))); open = -1 }
    }
    ToggleRow("Se reia de la început", "Oprit = rămâne pe ultimul pas", d.loop) { v -> put(d.copy(loop = v)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlatButton("Salvează și redă", Modifier.weight(1.4f), selected = true) { val nm = d.name.trim().ifEmpty { "Show" }; ShowController.saveShow(d.copy(name = nm)); ShowController.playShow(nm); put(null) }
        if (cfg.userShows.any { it.name == d.name }) FlatButton("Șterge", Modifier.weight(1f)) { ShowController.deleteShow(d.name); put(null) }
        FlatButton("Renunță", Modifier.weight(1f)) { put(null) }
    }
    if (pick == "effect" && open in d.steps.indices) EffectDialog(d.steps[open].effect, onClose = { pick = "" }) { v -> step(open) { it.copy(effect = v) }; pick = "" }
}

val EFFECT_GROUPS = listOf("carpathian" to "Carpathian", "signature" to "Signature", "screen" to "Ecran", "music" to "Muzică", "special" to "Speciale", "ambient" to "Scene", "winamp" to "Winamp")

@Composable
private fun EffectDialog(selected: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    var cat by remember { mutableStateOf(Effects.info(selected).category) }
    AlertDialog(onClose, containerColor = C.surface, title = { Text("Alege efectul") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChipGroup(EFFECT_GROUPS, cat) { cat = it }
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) { ButtonGrid(Effects.ALL.filter { it.category == cat && !it.strobe }.map { it.id to it.name }, selected) { onPick(it) } }
        } }, confirmButton = {}, dismissButton = { TextButton(onClose) { Text("Închide") } })
}

/** Is the room bright or dark?  By day the panels and the heads need all their light to be seen at all.  It begins with the night; the day is chosen by hand, until the lights are stopped. */
@Composable
internal fun DayNight(st: ShowState) = SegmentRow(listOf(true to "☀️  Zi: lumini mai tari", false to "🌙  Noapte"), st.day) { d -> ShowController.setState { it.copy(day = d) } }
