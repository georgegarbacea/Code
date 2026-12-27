package ro.geovila.lightstudio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ro.geovila.lightstudio.EchoTask
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.Speaker

/** The speaker: which one plays, its volume, play / pause / next, and the lights' wait for Bluetooth sound. */
@Composable
fun SpeakerScreen(onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val st by ShowController.state.collectAsState()
    var out by remember { mutableStateOf(Speaker.output(ctx)) }
    var vol by remember { mutableIntStateOf(Speaker.volume(ctx)) }
    val max = remember { Speaker.maxVolume(ctx) }
    // follow changes made elsewhere (the phone's volume keys, the soundbar's remote, a new connection)
    LaunchedEffect(Unit) { while (true) { out = Speaker.output(ctx); vol = Speaker.volume(ctx); delay(800) } }
    fun setVol(v: Int) { Speaker.setVolume(ctx, v); vol = Speaker.volume(ctx) }

    Column(Modifier.fillMaxSize()) {
        if (onBack == null) Hero() else Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("←", false) { onBack() }
            Text("Boxă și muzică", color = C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusCard(out.name, if (out.bluetooth) "Bluetooth · sunetul iese pe boxă" else "fără boxă Bluetooth",
                if (out.bluetooth) C.ok else C.muted, lead = { BigValue("${vol * 100 / max.coerceAtLeast(1)}", "VOLUM %", C.cyan) })
            Panel("Boxa") {
                BigButton("🔈  Alege boxa", Modifier.fillMaxWidth(), brush = if (!out.bluetooth) C.accentCool else null, height = 48.dp) { Speaker.pickOutput(ctx) }
                Hint("Prima dată soundbar-ul se împerechează din setările Bluetooth ale telefonului: pune soundbar-ul pe sursa BT și alege „[Samsung] Soundbar” din listă. După aceea îl alegi de aici.")
                Text("Setări Bluetooth ›", color = C.cyan, fontSize = 13.sp, modifier = Modifier.clickable { Speaker.bluetoothSettings(ctx) }.padding(vertical = 6.dp))
            }
            Panel("Volum") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("−", Modifier.width(64.dp), height = 52.dp) { setVol(vol - 1) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${vol * 100 / max}%", color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("$vol din $max", color = C.muted, fontSize = 11.sp)
                    }
                    BigButton("+", Modifier.width(64.dp), height = 52.dp) { setVol(vol + 1) }
                }
                LabeledSlider("Volum muzică", vol.toFloat(), 0f..max.toFloat(), "") { v -> setVol(Math.round(v)) }
                Hint(if (out.bluetooth) "Pe Bluetooth volumul telefonului reglează și volumul soundbar-ului, dacă boxa are volum sincronizat; altfel reglează cât de tare îi trimite telefonul muzica."
                    else "Reglează volumul muzicii de pe telefon.")
            }
            Panel("Muzica de pe telefon") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("⏮", Modifier.weight(1f), height = 56.dp) { Speaker.mediaKey(ctx, Speaker.PREVIOUS) }
                    BigButton("⏯", Modifier.weight(1.4f), brush = C.accentCool, height = 56.dp) { Speaker.mediaKey(ctx, Speaker.PLAY_PAUSE) }
                    BigButton("⏭", Modifier.weight(1f), height = 56.dp) { Speaker.mediaKey(ctx, Speaker.NEXT) }
                }
                Hint("Comandă aplicația care cântă: YouTube, Spotify, YouTube Music…")
            }
            Panel("Luminile pe ritmul boxei") {
                val auto = st.lightDelayMs < 0
                val ms = Speaker.lightDelayMs(st.lightDelayMs)
                ToggleRow("Automat", if (Speaker.measuredMs >= 0) "Măsurat la boxa asta: luminile așteaptă ${Speaker.measuredMs} ms" else if (out.bluetooth) "Boxă Bluetooth, încă nemăsurată: luminile așteaptă ${Speaker.BT_DELAY_MS} ms" else "Fără boxă Bluetooth: fără așteptare", auto) { v ->
                    ShowController.setState { it.copy(lightDelayMs = if (v) -1 else Speaker.lightDelayMs(-1)) } }
                if (!auto) LabeledSlider("Întârziere lumini", ms.toFloat(), 0f..800f, "$ms ms") { v -> ShowController.setState { it.copy(lightDelayMs = (Math.round(v / 10f) * 10)) } }
                val echo by EchoTask.state.collectAsState(); val status by ShowController.status.collectAsState(); val fromPhone = st.source == "phone" && ShowController.projection != null && status.live
                BigButton(if (echo.running) "Ascult boxa…" else "🎯  Măsoară întârzierea boxei", Modifier.fillMaxWidth(), brush = if (fromPhone && !echo.running) C.accentCool else null, height = 48.dp) {
                    if (fromPhone && !echo.running) { ShowController.setState { it.copy(lightDelayMs = -1) }; EchoTask.start(ctx) } }
                if (echo.text.isNotEmpty() && !echo.running) Hint(echo.text)
                Hint(if (fromPhone) "Cu muzica pornită pe boxă, microfonul ascultă 7 secunde și compară cu sunetul din telefon. Nu se înregistrează nimic, rămâne doar cifra. La Automat aplicația face asta și singură, la începutul showului și apoi la câteva minute."
                    else "Măsurarea merge când showul e pornit și ia muzica „Din telefon”. Cu microfonul nu e nevoie de ea: luminile aud direct boxa.")
                Hint("Bluetooth întârzie sunetul cu aproximativ o cincime de secundă. Ca să bată odată cu muzica, luminile așteaptă la fel. Dacă luminile vin înaintea sunetului, mărește întârzierea; dacă vin după, micșoreaz-o. Contează doar când muzica e luată „Din telefon”.")
            }
            Text("Setările interne ale soundbar-ului (sursa, modul de sunet, basul) nu pot fi schimbate prin Bluetooth; pentru ele rămâne telecomanda lui.",
                color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(8.dp))
        }
    }
}
