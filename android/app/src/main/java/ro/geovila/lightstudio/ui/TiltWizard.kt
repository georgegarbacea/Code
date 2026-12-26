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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.measureTilt

/** The value of the tilt channel at which the head lies flat gives its whole range: half the channel stands for straight up. */
fun tiltRange(flat: Int): Float = 90f / (flat.coerceIn(TILT_FIRST, 255) / 255f - 0.5f)
/** Flat at a lower value would be a tilt of more than 290 degrees: no such head. */
const val TILT_FIRST = 207

/**
 * How far do the heads really lean?  With the lamp off, one of them is brought to lie flat, parallel to the floor; then it
 * goes a little lower, and the owner confirms that it does.  The angles of the show and the protection of the eyes hang on it.
 */
@Composable
fun TiltWizard(preview: Boolean = false) {
    val cfg by ShowController.config.collectAsState()
    val status by ShowController.status.collectAsState()
    val fx = cfg.fixtures.firstOrNull { f -> f.enabled && f.onFloor && cfg.profile(f.profileId)?.let { it.kind == "head" && it.tilt > 0 && !it.simulated } == true } ?: return
    val prof = cfg.profile(fx.profileId) ?: return
    val live = status.live || preview
    var step by remember { mutableIntStateOf(0) }                        // 0 closed, 1 looking for flat, 2 checking a little lower
    var v by remember { mutableIntStateOf(TILT_FIRST) }; var range by remember { mutableFloatStateOf(0f) }
    fun send(tilt: Int) {
        // straight to the channels, slowly and in the dark: here the angles of the app do not count
        val m = hashMapOf(fx.address + prof.tilt - 1 to tilt)
        if (prof.tiltFine > 0) m[fx.address + prof.tiltFine - 1] = 0
        if (prof.speed > 0) m[fx.address + prof.speed - 1] = (prof.speedFastest * 2 + prof.speedSlowest) / 3
        for (f in cfg.fixtures) cfg.profile(f.profileId)?.let { p -> if (p.dimmer > 0) m[f.address + p.dimmer - 1] = 0 }
        ShowController.dmxOverride = m
    }
    fun close() { step = 0; ShowController.dmxOverride = null }
    fun save(r: Float) { close(); ShowController.editConfig { measureTilt(it, prof.id, r) } }
    LaunchedEffect(step, v) { if (step == 1) send(v) else if (step == 2) send(((100f / range + 0.5f) * 255f).toInt().coerceAtMost(255)) }
    DisposableEffect(Unit) { onDispose { if (step > 0) close() } }

    if (step == 0) {
        Panel("📐 Înclinarea capetelor") {
            if (fx.tiltMeasured) Hint("Măsurată: ${(prof.tiltRangeDeg / 2f).toInt()}° în fiecare parte.")
            else Hint("Trebuie măsurată o dată, cu lumina stinsă: aparatele se apleacă altfel decât scrie în manual. Până atunci lumina rămâne pe tavan și sus pe pereți, ca să nu bată în ochi.", warn = true)
            BigButton(if (fx.tiltMeasured) "Măsoară din nou" else "Măsoară înclinarea", Modifier.fillMaxWidth(), color = if (fx.tiltMeasured) C.surface2 else C.violet, height = 48.dp,
                enabled = live && cfg.dmxNode.enabled) { v = TILT_FIRST; step = 1 }
            if (!live) Hint("Apasă întâi Start.")
        }
        return
    }
    Panel("📐 ${fx.name}") {
        if (step == 1) {
            Text("Adu capul perfect culcat, paralel cu podeaua.", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Hint("Uită-te la aparat din lateral. Apasă «Mai jos» până când capul stă drept, orizontal. Lumina e stinsă intenționat.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("▲ Mai sus", Modifier.weight(1f), height = 50.dp) { v = (v - 3).coerceAtLeast(TILT_FIRST) }
                BigButton("▼ Mai jos", Modifier.weight(1f), height = 50.dp) { v = (v + 3).coerceAtMost(255) }
            }
            BigButton("✓  E culcat acum", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) {
                range = tiltRange(v); if (range / 2f >= 101f) step = 2 else save(range) }
            if (v == 255) { Hint("Mai jos nu se poate. Dacă nici acum nu e culcat, apasă butonul de mai jos."); BigButton("Nu ajunge culcat", Modifier.fillMaxWidth(), height = 44.dp) { save(180f) } }
        } else {
            Text("E aplecat puțin sub orizontală, spre podea?", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            BigButton("Da, privește în jos", Modifier.fillMaxWidth(), color = C.violet, height = 50.dp) { save(range) }
            BigButton("Nu, mai măsor o dată", Modifier.fillMaxWidth(), height = 44.dp) { step = 1 }
        }
        BigButton("Oprește", Modifier.fillMaxWidth(), height = 44.dp) { close() }
        Hint("Stai la o parte de aparat: capul se mișcă.")
    }
}
