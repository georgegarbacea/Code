package ro.geovila.lightstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Moods
import ro.geovila.lightstudio.core.ShowState

/** One thing a guest can want, in plain words. */
class GuestChoice(val name: String, val hint: String, val palettes: List<String>, val on: (ShowState) -> Boolean, val apply: (ShowState) -> ShowState)

private fun mood(id: String, name: String, hint: String, vararg pal: String) = GuestChoice(name, hint, pal.toList(), { it.mode == Mode.PARTY && it.partyStyle == id },
    { it.copy(mode = Mode.PARTY, partyStyle = id, partyPalette = "auto", choreo = "auto", blackout = false) })
private fun scene(id: String, name: String, hint: String, vararg pal: String) = GuestChoice(name, hint, pal.toList(), { it.mode == Mode.LOUNGE && it.loungeScene == id }, { it.copy(mode = Mode.LOUNGE, loungeScene = id, choreo = "auto", blackout = false) })

val GUEST_CHOICES: List<GuestChoice> = listOf(
    GuestChoice("Lumină caldă", "Pentru seara obișnuită", listOf("champagne"), { it.mode == Mode.CHALET }, { it.copy(mode = Mode.CHALET, choreo = "auto", blackout = false) }),
    scene("carp_embers", "Lângă foc", "Jar care respiră", "fireplace"),
    mood("cocktail", "La un pahar", "Auriu și violet, elegant", "liquidgold", "purpledream"),
    mood("deep_relax", "Relaxare", "Lent, ca natura din jur", "midnight", "emerald"),
    scene("carp_night", "Noapte în Carpați", "Stele peste munți", "midnight"),
    mood("apres_ski", "Après-Ski", "Crește de la cabană la petrecere", "fireplace", "carpsunset", "electric"),
    mood(Moods.DIRECTOR, "Petrecere", "Luminile urmează muzica ta", "electric", "purpledream", "arctic"),
    mood("private_club", "Club", "Spectaculos, pe ritm", "purpledream", "midnight"),
)

/**
 * Guest Mode: the whole app on one page – what mood you want, how bright, on and off.  Nothing technical, nothing that
 * can be set wrong; the owner turns it on and off in Settings, behind the PIN.
 */
@Composable
fun GuestScreen(onFun: () -> Unit = {}) {
    val ctx = LocalContext.current
    val st by ShowController.state.collectAsState(); val status by ShowController.status.collectAsState(); val other by ShowController.otherController.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val starter = rememberStarter()
    var sleep by remember { mutableStateOf(false) }
    val left = sleepLeft()
    var wifiOk by remember { mutableStateOf(true) }
    LaunchedEffect(status.live) { while (!status.live) { wifiOk = ShowController.wifiNow(); kotlinx.coroutines.delay(2000) } }
    val phoneAsk by ShowController.phoneAudioAsk.collectAsState()
    LaunchedEffect(phoneAsk) { if (phoneAsk > 0 && ShowController.live) starter.launchService() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp; val hero = if (wide) maxWidth / 3.4f else maxWidth / 2.1f
        Column(Modifier.fillMaxSize()) {
            Hero(wallHeight = hero)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(when {
                    !status.live && !wifiOk -> "Conectează telefonul la Wi-Fi-ul cabanei."
                    !status.live && other != null -> "Luminile sunt comandate acum de pe $other."
                    !status.live -> "Alege atmosfera, apoi aprinde luminile."
                    !status.wifi -> "Aștept Wi-Fi-ul cabanei…"
                    cfg.ledNode.enabled && !status.ledOnline -> "Caut luminile…"
                    st.blackout -> "Luminile sunt stinse."
                    st.mode == Mode.PARTY && st.needsMusic && st.source == "phone" && status.mic == "telefon: fără acord" -> "Pentru petrecere: apasă «Permite muzica» mai jos."
                    else -> "Bun venit la GeoVila."
                }, color = C.muted, fontSize = 14.sp)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val cols = if (wide) 4 else 2
                    for (row in GUEST_CHOICES.chunked(cols)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in row) MoodCard(c.name, c.hint, c.palettes, c.on(st) && !st.blackout, Modifier.weight(1f).fillMaxHeight(), large = true) { ShowController.setState { c.apply(it) } }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    FunButton(onOpen = onFun)
                    if (status.live && st.mode == Mode.PARTY && status.mic == "telefon: fără acord") FlatButton("Permite muzica din telefon", Modifier.fillMaxWidth()) { ShowController.requestPhoneAudio() }
                    DayNight(st)
                    LabeledSlider("Cât de tare luminează", st.brightness, 0.1f..1f, "${(st.brightness * 100).toInt()}%") { v -> ShowController.setState { it.copy(brightness = v) } }
                    FlatButton(if (left >= 0) "Se sting singure în $left min" else "Stinge-le singure mai târziu", Modifier.fillMaxWidth()) { sleep = true }
                    Spacer(Modifier.height(4.dp))
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (status.live) {
                        BigButton(if (st.blackout) "Aprinde" else "Stinge", Modifier.weight(1f), color = C.surface2) { ShowController.blackout(!st.blackout) }
                        BigButton("Gata pentru azi", Modifier.weight(1f), color = C.surface) { ShowController.requestStop(ctx) }
                    } else BigButton(if (other != null) "Preia luminile" else "Aprinde luminile", Modifier.weight(1f), color = C.violet) { starter.start() }
                }
            }
        }
    }
    if (sleep) SleepDialog { sleep = false }
}

