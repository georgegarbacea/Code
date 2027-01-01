package ro.geovila.lightstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.AiNow
import ro.geovila.lightstudio.core.AiSettings
import ro.geovila.lightstudio.core.MusicState
import ro.geovila.lightstudio.core.VoiceShow

/** With the AI, or Super Sync as it was: one tap, at once, there and back. */
@Composable
fun AiSwitch(on: Boolean) = SegmentRow(listOf(true to "🧠  Cu AI", false to "Clasic"), on) { ShowController.ai(it) }

/** Super Sync AI: what it hears right now, how much of each layer is seen, and how the phone copes. */
@Composable
fun AiScreen(onBack: () -> Unit) {
    val st by ShowController.state.collectAsState(); val frame = ShowController.frame.collectAsState(); val status by ShowController.status.collectAsState(); val ai = st.sync2.ai
    var tick by remember { mutableIntStateOf(0) }; LaunchedEffect(Unit) { while (true) { delay(66); tick++ } }
    fun edit(f: (AiSettings) -> AiSettings) = ShowController.editSync2 { it.copy(ai = f(it.ai)) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("←", false) { onBack() }; Text("Super Sync AI", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        WallView({ frame.value }, height = 132.dp)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel {
                AiSwitch(ai.on)
                Hint(when { !ai.on -> "Super Sync ca în 6.3, fără AI și fără straturi."; !st.onSync2() -> "Merge când pornești Super Sync."; !status.live -> "AI-ul începe să asculte când pornești luminile. Fără el, aplicația ghicește vocea după sunet."
                    AiNow.state.startsWith("nu ") -> "AI-ul ${AiNow.state}. Straturile merg și fără el, dar pot lua un instrument drept voce."; else -> "Ascultă pe telefon, fără internet. Nu înregistrează și nu trimite nimic." }, warn = ai.on && AiNow.state.startsWith("nu "))
            }
            Panel("Ce aude acum") {
                val m = ShowController.music()
                Bar("Voce", C.pink, { tick; m.vocalPresence }); Bar("Cât de tare cântă", C.pink, { tick; m.vocalEnergy }); Bar("Doar vorbit", C.warn, { tick; m.talk }); Bar("Instrumente", C.violet, { tick; m.instrumental }); Bar("Melodie", C.violet, { tick; m.harmonic })
                Bar("Bas", C.cyan, { tick; m.bass }); Bar("Toba mare", C.cyan, { tick; m.kick }); Bar("Toba mică", C.cyan, { tick; m.snare }); Bar("Cinele", C.ok, { tick; m.highs }); Bar("Energie", C.ok, { tick; m.energy })
                Text(remember(tick / 8) { heard(m) }, color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Panel("Cum arată vocea") {
                ChipGroup(listOf("" to "Se schimbă singură") + VoiceShow.Look.entries.map { it.name to it.label }, ai.voiceLook) { v -> edit { it.copy(voiceLook = v) } }
                Hint(when (ai.voiceLook) { "WAVE" -> "Două linii se deschid și se închid cu vocea și curg de la șemineu spre margini."; "RINGS" -> "Fiecare silabă pornește un val din mijloc, în sus și în jos."; "STRINGS" -> "Fiecare bandă e o coardă care vibrează la altă parte a vocii."; "SPRAY" -> "Fiecare silabă aruncă scântei din mijloc, în sus și în jos."; else -> "La fiecare frază vine alt desen. Notele înalte îl ridică, cele joase îl coboară." })
            }
            Panel("Pauzele") {
                ToggleRow("Desene în pauze", "Înainte de drop lumina se strânge, apoi e întuneric o clipă. Dacă pauza ține mai mult, vin desene liniștite, alese după ce se aude. Oprit: doar întuneric.", ai.pauses) { v -> edit { it.copy(pauses = v) } }
            }
            Panel("Straturile") {
                Part("Vocea: cât se vede", ai.voiceShow) { v -> edit { it.copy(voiceShow = v) } }; Part("Vocea: cât de ușor o prinde", ai.voice) { v -> edit { it.copy(voice = v) } }
                Part("Basul, de jos în sus", ai.bass) { v -> edit { it.copy(bass = v) } }; Part("Instrumentele și melodia", ai.instruments) { v -> edit { it.copy(instruments = v) } }; Part("Scânteile de la cinele", ai.highs) { v -> edit { it.copy(highs = v) } }
                Part("Headsurile cresc cu vocea", ai.heads) { v -> edit { it.copy(heads = v) } }
                Part("Cât de lin", ai.smooth) { v -> edit { it.copy(smooth = v) } }
                if (ai != AiSettings(on = ai.on)) FlatButton("Pune-le cum erau", Modifier.fillMaxWidth()) { val was = ai.comfort; edit { AiSettings(on = it.on) }; if (was) ShowController.comfort(false) }
            }
            Panel {
                ToggleRow("Mod confort", "Pentru seri lungi: lovituri mai moi, puțin mai puțină lumină, fără clipiri rapide la drop.", ai.comfort) { ShowController.comfort(it) }
                LabeledSlider("Cât se mișcă headsurile", st.sync2.headsMove / 100f, 0f..1f, "${st.sync2.headsMove}%") { v -> ShowController.editSync2 { it.copy(headsMove = (v * 100).toInt()) } }
            }
            Panel("Telefonul") { Text(remember(tick / 8) { phone() }, color = C.text, fontSize = 13.sp, lineHeight = 19.sp) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun heard(m: MusicState): String {
    val names = listOf("pian", "chitară", "tobe", "electronic"); val seen = names.filterIndexed { i, _ -> m.instruments[i] > 0.4f }
    return (if (m.bpm > 0f) "${m.bpm.toInt()} BPM, siguranță ${(m.beatConfidence * 100).toInt()}%" else "Încă nu știu ritmul") + (if (seen.isEmpty()) "" else " · aud " + seen.joinToString(", "))
}
private fun phone(): String { val h = AiNow.heard
    val listens = if (h == null) "AI: ${AiNow.state}" else "AI: ${"%.0f".format(h.ms)} ms o ascultare, de ${1000 / AiNow.everyMs.coerceAtLeast(1)} ori pe secundă"
    return "$listens\nImagini: ${"%.0f".format(ShowController.framesNow)} pe secundă, ${ShowController.lateFrames} întârziate de la pornire\nDe la sunet la comandă: ${"%.1f".format(ShowController.frameMs)} ms de calcul (fără Wi-Fi și fără controler)"
}

@Composable
private fun Part(label: String, v: Int, onChange: (Int) -> Unit) = LabeledSlider(label, v / 100f, 0f..1f, if (v == 0) "oprit" else "$v") { onChange((it * 100).toInt()) }

/** A bar that is only drawn again, not laid out again, when its number changes. */
@Composable
private fun Bar(label: String, color: Color, of: () -> Float) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = C.muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.width(124.dp))
    Canvas(Modifier.weight(1f).height(9.dp)) { val r = CornerRadius(size.height / 2); drawRoundRect(C.surface2, cornerRadius = r); val v = of().coerceIn(0f, 1f); if (v > 0.01f) drawRoundRect(color, size = Size(size.width * v, size.height), cornerRadius = r) }
}
