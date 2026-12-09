package ro.geovila.lightstudio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ro.geovila.lightstudio.Fireplace
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.FireLink
import ro.geovila.lightstudio.core.FireProto
import ro.geovila.lightstudio.core.FireState

/** How tall the flames are drawn on the wall picture: follows the real fireplace when it is known. */
fun fireDrawLevel(enabled: Boolean, fs: FireState): Float = when {
    !enabled || fs.on == null -> 1f
    fs.on == false -> 0f
    else -> 0.5f + 0.1f * (if (fs.level in 1..FireProto.LEVELS) fs.level else 4)
}

/** The fireplace remote: on / off, flame level, crackling sound. */
@Composable
fun FireplaceScreen(onBack: (() -> Unit)? = null, active: Boolean = true) {
    val fs by Fireplace.state.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val frameS = ShowController.frame.collectAsState()
    val admin by ShowController.adminUnlocked.collectAsState()
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Fireplace.refresh() }
    fun ensure(action: () -> Unit) { if (Fireplace.hasPermission()) action() else perm.launch(Fireplace.permissions()) }

    // keep the state fresh while this screen is open; the link is released 20 s after the last command
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect             // a page passed while swiping does not reach for Bluetooth
        if (Fireplace.hasPermission()) Fireplace.refresh() else perm.launch(Fireplace.permissions())
        while (true) { delay(8000); if (Fireplace.state.value.link == FireLink.READY) Fireplace.refresh() }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onBack == null) TabTitle("Șemineu") else Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("←", false) { onBack() }
            Text("Șemineu", color = C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        WallView({ frameS.value }, fire = fireDrawLevel(cfg.fireplace.enabled, fs))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val (color, text) = when (fs.link) {
                FireLink.SEARCHING, FireLink.CONNECTING, FireLink.PAIRING -> C.warn to fs.message
                FireLink.READY -> C.ok to ("Conectat" + if (cfg.fireplace.name.isNotEmpty()) " · ${cfg.fireplace.name}" else "")
                FireLink.ERROR -> C.danger to fs.message
                FireLink.IDLE -> C.muted to if (fs.on == null) "Neconectat" else "În așteptare · ultima stare cunoscută"
            }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) { StatusDot(if (fs.busy) "Trimit…" else when (fs.on) { true -> "Aprins"; false -> "Stins"; null -> "—" }, color); Spacer(Modifier.padding(4.dp)) }
                Text(text, color = if (fs.link == FireLink.ERROR) C.warn else C.muted, fontSize = 12.5.sp, lineHeight = 17.sp)
                if (fs.link == FireLink.ERROR) BigButton("Încearcă din nou", Modifier.fillMaxWidth(), height = 46.dp) { ensure { Fireplace.refresh() } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("🔥  APRINDE", Modifier.weight(1f), brush = if (fs.on != true) C.accent else null, height = 58.dp) { ensure { Fireplace.setPower(true) } }
                    BigButton("STINGE", Modifier.weight(1f), color = if (fs.on == true) C.danger else C.surface2, height = 58.dp) { ensure { Fireplace.setPower(false) } }
                }
                if (fs.lowWater) Text("Șemineul semnalează apă puțină (două bipuri). Umple rezervorul, apoi oprește-l și pornește-l de la întrerupătorul principal.", color = C.warn, fontSize = 12.5.sp, lineHeight = 17.sp)
            }
            Panel("Flacără") {
                ChipGroup((1..FireProto.LEVELS).map { it to "  $it  " }, fs.level.takeIf { it > 0 }) { v -> ensure { Fireplace.setLevel(v) } }
            }
            Panel("Sunet (trosnet de lemne)") {
                ChipGroup(listOf(0 to "Fără sunet") + (1..FireProto.LEVELS).map { it to "  $it  " }, fs.volume.takeIf { it >= 0 }) { v -> ensure { Fireplace.setVolume(v) } }
            }
            Text("Telefonul vorbește direct cu șemineul prin Bluetooth, de la câțiva metri. Șemineul trebuie să aibă întrerupătorul principal pornit. Cât timp aplicația e conectată, telecomanda lui nu răspunde; legătura se eliberează singură la 20 de secunde după ultima comandă.",
                color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
            if (admin) Text("Dacă telefonul cere un cod de împerechere: ${cfg.fireplace.passkey}. Codul și dispozitivul se schimbă din Setări → Șemineu.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(8.dp))
        }
    }
}
