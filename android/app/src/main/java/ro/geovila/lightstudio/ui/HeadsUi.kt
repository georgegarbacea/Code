package ro.geovila.lightstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.Mode

/**
 * The two moving heads on their own page: the room plan with their beams, on / off and power, and – in DJ –
 * the hand controls (movement, colour, gobo, pan / tilt). In the other modes they follow the show by themselves.
 */
@Composable
fun HeadsScreen() {
    val st by ShowController.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val frameS = ShowController.frame.collectAsState()
    val program by remember { derivedStateOf { frameS.value.program } }
    val set = cfg.dmxNode.enabled && cfg.fixtures.isNotEmpty()
    val dark = st.mode == Mode.CHALET && !cfg.safety.movingHeadsInChalet

    Column(Modifier.fillMaxSize()) {
        Hero()
        Column(Modifier.weight(1f).padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val title = when {
                !set -> "Proiectoare neconfigurate"
                !st.headsEnabled || dark -> "Proiectoare stinse"
                st.mode == Mode.DJ -> "Manual · ${st.djProgram.label}"
                else -> "Automat" + (if (program.isNotEmpty()) " · $program" else "")
            }
            val (dot, line) = when {
                !set -> C.muted to "Se activează din Setări → Rețea (convertorul DMX)"
                !status.live -> C.muted to "Previzualizare · luminile nu sunt pornite"
                status.dmxOnline -> C.ok to "Convertorul DMX răspunde"
                else -> C.warn to "Convertorul DMX nu răspunde"
            }
            StatusCard(title, line, dot, lead = {
                if (set) BigValue("${(st.headsLevel * 100).toInt()}", "PUTERE %", C.violet) else TabIcon(Tab.HEADS, false, Modifier.size(32.dp))
            })
            RoomView({ frameS.value }, cfg.headsWall, cfg.fixtures.map { it.side })
            if (!set) Panel {
                Text("Aici vor apărea cele două moving head-uri (BeamZ Panther 40) după montaj: convertorul Art-Net → DMX se completează în Setări → Rețea, iar unghiurile în Setări → Proiectoare.",
                    color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Panel {
                ToggleRow("Proiectoare pornite", if (dark) "În Chalet stau stinse (se schimbă din Setări → Siguranță)" else "Oprit = doar peretele LED", st.headsEnabled) { v ->
                    ShowController.setState { it.copy(headsEnabled = v) } }
                LabeledSlider("Putere", st.headsLevel, 0f..1f, "${(st.headsLevel * 100).toInt()}%") { v -> ShowController.setState { it.copy(headsLevel = v) } }
            }
            if (st.mode == Mode.DJ) DjPanel("mh", onStrobe = {})
            else Panel {
                Text("Acum proiectoarele se mișcă singure, după modul ${st.mode.label} și după muzică. Pentru mișcare, culoare, gobo și poziție alese de tine, treci pe DJ.",
                    color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
                BigButton("🎛️  Le comand eu (DJ)", Modifier.fillMaxWidth(), brush = C.accentCool, height = 48.dp) {
                    ShowController.setState { it.copy(mode = Mode.DJ, blackout = false) } }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
