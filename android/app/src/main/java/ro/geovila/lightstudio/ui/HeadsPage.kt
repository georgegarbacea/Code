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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.HeadFxLib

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
    val looks = HeadFxLib.list.filter { !it.strobe || cfg.safety.strobeAllowed }
    val sim = cfg.fixtures.isNotEmpty() && cfg.fixtures.all { cfg.profile(it.profileId)?.simulated == true }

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
        RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side }, height = 150.dp, floor = cfg.fixtures.map { it.onFloor })

        if (!status.live) BigButton(if (other != null) "Preia luminile" else "Start", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { starter.start() }
        else if (st.blackout) BigButton("Aprinde luminile", Modifier.fillMaxWidth(), color = C.violet, height = 48.dp) { ShowController.blackout(false) }

        Panel {
            ToggleRow("Heads pornite", "Oprit = doar peretele LED", st.headsEnabled) { v -> ShowController.setState { it.copy(headsEnabled = v) } }
            LabeledSlider("Luminozitate", st.headsLevel, 0.05f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
            LabeledSlider("Viteza mișcării", st.headsSpeed, 0f..1f, "${(st.headsSpeed * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsSpeed = v) } }
        }
        Panel("Efecte") {
            ButtonGrid(looks.map { it.id to it.label }, look.id) { v -> ShowController.setState { it.copy(headFx = v, headsEnabled = true) } }
        }
        if (!look.auto) Panel("Culoare") {
            PaletteRow(st.headPalette) { v -> ShowController.setState { it.copy(headPalette = v) } }
            Hint("Automat = culorile efectului de pe perete.")
        }
        Hint("La prima pornire stai la o parte: aparatele se mișcă imediat. Limitele de mișcare se reglează în Setări → Proiectoare.", warn = true)
        Spacer(Modifier.height(6.dp))
    }
}
