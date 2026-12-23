package ro.geovila.lightstudio.ui

import android.Manifest
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.MsgLook
import ro.geovila.lightstudio.core.PlayInfo
import ro.geovila.lightstudio.core.PlayPhase
import ro.geovila.lightstudio.core.WallFont
import ro.geovila.lightstudio.core.WallPlay
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What the lucky one of the roulette has to do; short, for all ages. */
val DARES = listOf("Alege melodia următoare", "Dansează 30 de secunde, singur", "Cântă refrenul unei melodii", "Spune o glumă bună", "Imită un animal până ghicesc ceilalți", "Fă o poză cu toată lumea",
    "Povestește cea mai amuzantă amintire din vacanță", "Alege pe cineva și dansați împreună", "Fă un compliment fiecăruia", "Imită pe cineva din cameră", "Ține un toast pentru gazdă", "Adu tuturor ceva bun de la bucătărie",
    "Vorbește cântat până la runda următoare", "Alege cine urmează", "Fă cinci genuflexiuni pe ritm", "Ești liber: trimite provocarea vecinului")

/** What the texts of the page need to know; it changes a few times a second, not with every frame. */
private data class Stage(val kind: String, val phase: PlayPhase, val secs: Int, val number: Int, val left: Int, val right: Int) {
    companion object { fun of(i: PlayInfo?): Stage? = i?.let { Stage(when (it.play) { is WallPlay.Message -> "msg"; is WallPlay.Roulette -> "roulette"; is WallPlay.Cheer -> "cheer"; is WallPlay.Statues -> "statues" },
        it.phase, if (it.secs < 0f) -1 else ceil(it.secs).toInt(), if (it.phase == PlayPhase.SPIN) 0 else it.number, (it.left * 100).roundToInt(), (it.right * 100).roundToInt()) } }
}

/** The way in, on every page that shows the lights; while something plays it says what, and one tap stops it. */
@Composable
fun FunButton(modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val frameS = ShowController.frame.collectAsState(); val on by remember { derivedStateOf { Stage.of(frameS.value.play)?.kind } }
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, if (on != null) C.cyan else C.border, shape).clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Jocuri și mesaje pe perete", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(when (on) { null -> "Scrie un nume sau joacă-te cu toată lumea"; "msg" -> "Mesajul e acum pe perete"; else -> "Un joc e în desfășurare" }, color = if (on != null) C.cyan else C.muted, fontSize = 12.sp)
        }
        if (on != null) Chip("Oprește", true) { ShowController.stopPlay() } else Text("›", color = C.muted, fontSize = 24.sp)
    }
}

/** Messages and games: the wall on top, live, and underneath only what the moment needs. */
@Composable
fun FunScreen(first: String = "msg", onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(first) }
    val status by ShowController.status.collectAsState(); val starter = rememberStarter()
    val frameS = ShowController.frame.collectAsState(); val now by remember { derivedStateOf { Stage.of(frameS.value.play) } }
    val view = LocalView.current
    DisposableEffect(Unit) { val was = view.keepScreenOn; view.keepScreenOn = true; onDispose { view.keepScreenOn = was; if (Stage.of(ShowController.frame.value.play).let { it != null && it.kind != "msg" }) ShowController.stopPlay() } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hero = if (maxWidth >= 600.dp) maxWidth / 3.4f else maxWidth / 2.1f
        Column(Modifier.fillMaxSize().imePadding()) {
            Hero(wallHeight = hero)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("←", false) { onBack() }
                    Box(Modifier.weight(1f)) { SegmentRow(listOf("msg" to "Mesaj", "games" to "Jocuri"), tab) { tab = it } }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!status.live) Panel {
                        Hint("Luminile sunt oprite: deocamdată se vede doar aici, pe ecran.")
                        BigButton("Pornește luminile", Modifier.fillMaxWidth(), brush = C.accentCool, height = 44.dp) { starter.start() }
                    }
                    if (tab == "msg") MessagePanel(now) else Games(now)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun MessagePanel(now: Stage?) {
    var text by rememberSaveable { mutableStateOf("") }; var look by rememberSaveable { mutableStateOf(MsgLook.GOLD) }
    var times by rememberSaveable { mutableStateOf(2) }; var pace by rememberSaveable { mutableStateOf(1f) }; var finale by rememberSaveable { mutableStateOf(true) }
    var tapped by remember { mutableStateOf(-10_000L) }
    val seen = remember(text) { WallFont.clean(text) }; val on = now?.kind == "msg"; val keys = LocalFocusManager.current
    Panel("Scrie pe perete") {
        TextInput("Mesajul tău", text, Modifier.fillMaxWidth()) { text = it.take(WallFont.MAX + 12) }
        ChipGroup(listOf("La mulți ani, ", "Bun venit, ", "Te iubesc, ", "Casă de piatră!", "Crăciun fericit!", "Un an nou fericit!").map { it to it.trim().trimEnd(',') } + ("♥" to "♥"), null) { v -> text = if (v == "♥") (text.trimEnd() + " ♥ ").trimStart() else v }
        if (text.isNotBlank()) Hint(if (seen.isEmpty()) "Pe perete pot scrie litere latine, cifre și ♥." else "Pe perete: $seen" + (if (seen.length >= WallFont.MAX) " (mai mult nu încape)" else ""), warn = seen.isEmpty())
        BigButton(if (on) "Oprește mesajul" else "Arată pe perete", Modifier.fillMaxWidth(), brush = if (on) null else C.accentCool, enabled = on || seen.isNotEmpty()) {
            val t = SystemClock.elapsedRealtime(); if (t - tapped < 600) return@BigButton; tapped = t
            if (on) ShowController.stopPlay() else { keys.clearFocus(); ShowController.playOnWall(WallPlay.Message(seen, look, times, pace, finale)) } }
    }
    Panel("Cum arată") {
        Text("Culoare", color = C.muted, fontSize = 12.sp)
        ChipGroup(MsgLook.entries.map { it to it.label }, look) { look = it }
        Text("Cât de repede trece", color = C.muted, fontSize = 12.sp)
        ChipGroup(listOf(0.65f to "Încet", 1f to "Normal", 1.45f to "Repede"), pace) { pace = it }
        Text("De câte ori", color = C.muted, fontSize = 12.sp)
        ChipGroup(listOf(1 to "O dată", 2 to "De două ori", 0 to "Până îl opresc"), times) { times = it }
        if (times > 0) ToggleRow("Artificii la final", "Dacă ai scris vârsta sau un ♥, apare mare înainte de ele", finale) { finale = it }
    }
}

@Composable
private fun Games(now: Stage?) {
    // the last result stays on the phone after the wall has gone back to the show
    var last by remember { mutableStateOf<Stage?>(null) }; var dare by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(now?.kind, now?.phase) { if (now?.phase == PlayPhase.RESULT) last = now }
    // two quick taps are one: the button has just become another one under the finger
    var tapped by remember { mutableStateOf(-10_000L) }
    fun once(f: () -> Unit) { val t = SystemClock.elapsedRealtime(); if (t - tapped > 600) { tapped = t; f() } }
    fun play(p: WallPlay) { last = null; if (p is WallPlay.Roulette) dare = (DARES - dare).random(); ShowController.playOnWall(p) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) play(WallPlay.Cheer(System.nanoTime())) }
    val kind = now?.kind?.takeIf { it != "msg" }
    val shown = if (kind != null) now else last
    if (shown != null) Board(shown, dare)
    if (kind == null || kind == "roulette") GameCard("Ruleta", "Fiecare își alege o bară, de la 1 la 12, numărate de la stânga. Lumina aleargă și se oprește pe una: cine a ales-o primește o provocare.",
        if (kind == "roulette") "Oprește" else if (last?.kind == "roulette") "Încă o dată" else "Învârte", kind == "roulette") { once { if (kind != null) ShowController.stopPlay() else play(WallPlay.Roulette(System.nanoTime())) } }
    if (kind == null || kind == "cheer") GameCard("Stânga contra dreapta", "Două echipe strigă pe rând, câte cinci secunde. Ține telefonul la mijloc, la aceeași distanță de amândouă. Muzica de pe telefonul acesta se oprește singură și revine la final.",
        if (kind == "cheer") "Oprește" else if (last?.kind == "cheer") "Revanșa" else "Începe", kind == "cheer") { once { if (kind != null) ShowController.stopPlay() else if (ShowController.hasMicPermission()) play(WallPlay.Cheer(System.nanoTime())) else mic.launch(Manifest.permission.RECORD_AUDIO) } }
    if (kind == null || kind == "statues") GameCard("Statuile", "Dansați cât se mișcă luminile. Când peretele îngheață în albastru, nimeni nu mai mișcă: cine clipește din picior iese. Muzica de pe telefonul acesta se oprește și ea.",
        if (kind == "statues") "Gata jocul" else "Începe", kind == "statues") { once { if (kind != null) ShowController.stopPlay() else play(WallPlay.Statues(System.nanoTime())) } }
    if (kind == "cheer") Hint("Sunetul e folosit doar ca să se vadă cât de tare strigați; nu se înregistrează.")
}

/** The moment of the game, big enough to be read from across the room. */
@Composable
private fun Board(s: Stage, dare: String) {
    val (big, small, color) = when (s.kind) {
        "roulette" -> if (s.phase == PlayPhase.SPIN) Triple("Se învârte…", "Ce bară ai ales?", C.cyan) else Triple("Bara ${s.number}", dare, Color(0xFFFFC23D))
        "statues" -> if (s.phase == PlayPhase.STATUE) Triple("STATUIE!", "Nimeni nu mișcă", Color(0xFF8FD8FF)) else Triple("Dansați!", "Runda ${s.number}", C.cyan)
        else -> when (s.phase) {
            PlayPhase.READY_LEFT -> Triple("Stânga, ${s.secs.coerceIn(1, 3)}…", "Pregătiți-vă să strigați", LEFT)
            PlayPhase.LEFT -> Triple("STÂNGA!", "Mai aveți ${s.secs} secunde", LEFT)
            PlayPhase.READY_RIGHT -> Triple("Dreapta, ${s.secs.coerceIn(1, 3)}…", "Stânga a făcut ${s.left} de puncte", RIGHT)
            PlayPhase.RIGHT -> Triple("DREAPTA!", "Mai aveți ${s.secs} secunde", RIGHT)
            else -> if (s.left == 0 && s.right == 0) Triple("Nu am auzit nimic", "Apropiați telefonul și mai încercați o dată", C.cyan) else Triple(when (s.number) { 1 -> "Câștigă stânga!"; 2 -> "Câștigă dreapta!"; else -> "Egalitate!" }, "Stânga ${s.left} · Dreapta ${s.right}", if (s.number == 1) LEFT else if (s.number == 2) RIGHT else C.cyan)
        }
    }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.5.dp, color, shape).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(big, color = color, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (small.isNotEmpty()) Text(small, color = C.text, fontSize = 16.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
        if (s.kind == "cheer") Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Meter(s.left, LEFT, Modifier.weight(1f)); Meter(s.right, RIGHT, Modifier.weight(1f)) }
    }
}
private val LEFT = Color(0xFF3FA9FF); private val RIGHT = Color(0xFFFF5C7A)

@Composable
private fun Meter(v: Int, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Box(modifier.height(12.dp).clip(shape).background(C.surface2)) { Box(Modifier.fillMaxHeight().fillMaxWidth((v / 100f).coerceIn(0f, 1f)).background(color)) }
}

@Composable
private fun GameCard(name: String, rules: String, action: String, on: Boolean, onClick: () -> Unit) = Panel {
    Text(name, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    Text(rules, color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
    BigButton(action, Modifier.fillMaxWidth(), brush = if (on) null else C.accentCool, height = 46.dp, onClick = onClick)
}
