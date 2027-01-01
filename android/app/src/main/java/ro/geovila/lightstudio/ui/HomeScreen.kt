package ro.geovila.lightstudio.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.SlowMood

private val EDGE = Color(0xFF232838)
private var soundAsked = 0

/** Somebody has asked for the sound of the phone again: Android's own question comes with the start of the service. */
@Composable
private fun PhoneSound(starter: Starter) {
    val ask by ShowController.phoneAudioAsk.collectAsState()
    LaunchedEffect(ask) { if (ask > soundAsked) { soundAsked = ask; if (ShowController.live) starter.launchService() } }
}

/**
 * The first page: Super Sync, six quiet evenings, how bright, day or night, off.  Everything else there is has moved to
 * [MoreScreen], one tap away.
 */
@Composable
fun HomeScreen(onMore: () -> Unit) {
    val ctx = LocalContext.current
    val st by ShowController.state.collectAsState(); val status by ShowController.status.collectAsState(); val cfg by ShowController.config.collectAsState()
    val other by ShowController.otherController.collectAsState(); val welcome by ShowController.welcome.collectAsState(); val left by ShowController.maxLeft.collectAsState(); val drops by ShowController.maxDrop.collectAsState(); val owner by ShowController.ownerPhone.collectAsState()
    val frameS = ShowController.frame.collectAsState(); val info by remember { derivedStateOf { LiveText.of(frameS.value) } }
    val starter = rememberStarter(); PhoneSound(starter)
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok && ShowController.live) starter.launchService() }
    LaunchedEffect(status.live, st.needsMusic) {
        if (status.live && st.needsMusic && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    var wifiOk by remember { mutableStateOf(true) }
    LaunchedEffect(status.live) { while (!status.live) { wifiOk = ShowController.wifiNow(); delay(2000) } }
    val sync = st.onSync2(); val deaf = status.live && st.needsMusic && status.mic == "fără permisiune"; val shut = status.live && st.needsMusic && status.mic == "telefon: fără acord"

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp; val hero = if (wide) maxWidth / 3.6f else if (maxHeight < 620.dp) 92.dp else 128.dp
        Column(Modifier.fillMaxSize()) {
            Hero(wallHeight = hero)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val (dot, line) = when {
                    status.testing -> C.warn to "Test în curs (din Setări)"
                    !status.live && !wifiOk -> C.warn to "Conectează telefonul la Wi-Fi-ul cabanei"
                    !status.live && other != null -> C.warn to "Luminile sunt comandate de pe $other"
                    !status.live -> C.muted to "Oprit. Aici vezi cum ar arăta."
                    st.blackout -> C.muted to "Luminile sunt stinse"
                    !status.wifi -> C.warn to "Fără Wi-Fi, aștept reconectarea"
                    deaf -> C.warn to "Microfonul nu este permis"
                    shut -> C.warn to "Fără acces la sunetul telefonului"
                    cfg.ledNode.enabled && !status.ledOnline -> C.warn to "Controlerul LED nu răspunde, îl caut"
                    st.noMusic -> C.ok to "Merge fără muzică"
                    status.mic == "fără semnal" -> C.warn to "Microfonul e ocupat de altă aplicație"
                    info.micSilent -> C.ok to "Merge. Aștept muzica."
                    st.source == "phone" && ShowController.phoneAudioPossible -> C.ok to "Merge. Aud muzica din telefon."
                    else -> C.ok to "Merge. Aud muzica din cameră."
                }
                StatusDot(line, dot)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (LocalLeave.current != null && !cfg.guestMode) MoveIn()
                    else if (welcome && !status.live) Panel("Bun venit în GeoVila 👋") {
                        Hint("1. Conectează telefonul la Wi-Fi-ul cabanei.\n2. Pornește luminile.\n3. Pune muzică pe telefon: panourile și headsurile o urmează singure.")
                        BigButton("Am înțeles", Modifier.fillMaxWidth(), brush = C.accentCool, height = 44.dp) { ShowController.dismissWelcome() }
                    }
                    if (deaf) Panel {
                        Hint("Ca să urmeze muzica, aplicația are nevoie de microfon. Sunetul e analizat doar pe telefon și nu se înregistrează.", warn = true)
                        BigButton("Permite microfonul", Modifier.fillMaxWidth(), height = 44.dp) { mic.launch(Manifest.permission.RECORD_AUDIO) }
                    } else if (shut) Panel {
                        Hint("Apasă mai jos, apoi alege «Tot ecranul» și «Începe».", warn = true)
                        BigButton("Permite sunetul din telefon", Modifier.fillMaxWidth(), height = 44.dp) { ShowController.requestPhoneAudio() }
                        FlatButton("Folosește microfonul în locul lui", Modifier.fillMaxWidth()) { ShowController.setState { it.copy(source = "mic") }; starter.launchService() }
                    }
                    SyncButton(sync, status.live) { if (!sync) ShowController.superSync2(ShowController.maxWanted()) }
                    if (sync) AiSwitch(st.sync2.ai.on)
                    // on by themselves on the owner's phone, until they are switched off here; after their hour they can be had once more
                    if (sync && owner && !cfg.guestMode) Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val want = drops && !st.sync2.ai.comfort; val over = want && status.live && !st.syncMax
                        ToggleRow("⚡ Clipiri rapide la drop", if (!drops) "Oprite. Rămân așa până le pornești tu." else if (!want) "Oprite de Modul confort." else if (over) "S-au oprit singure, după timpul stabilit." else if (left > 0) "Anunță invitații. Mai țin $left min." else "Pornesc singure. Anunță invitații.", want, warn = true) { v -> ShowController.chooseMax(v) }
                        if (over) Chip("Pornește-le din nou", false) { ShowController.syncMax(true) }
                    }
                    SectionTitle("Atmosfere lente")
                    for (row in SlowMood.entries.chunked(if (wide) 6 else 3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (m in row) MoodTile(m, m.on(st), Modifier.weight(1f)) { ShowController.setState { m.apply(it) } }
                    }
                    LabeledSlider("Lumina", st.brightness, 0.05f..1f, "${(st.brightness * 100).toInt()}%") { v -> ShowController.setState { it.copy(brightness = v) } }
                    SegmentRow(listOf(false to "🌙  Noapte", true to "☀️  Zi"), st.day) { d -> ShowController.setState { it.copy(day = d) } }
                    if (status.live && status.error.isNotEmpty()) Hint(status.error, warn = true)
                    Spacer(Modifier.height(2.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (status.live) {
                        BigButton(if (st.blackout) "Aprinde" else "Stinge", Modifier.weight(1f), color = if (st.blackout) C.violet else Color(0xFF3A1D28), height = 48.dp) { ShowController.blackout(!st.blackout) }
                        BigButton("Oprește tot", Modifier.weight(1f), height = 48.dp) { ShowController.requestStop(ctx) }
                    } else BigButton(if (other != null) "Preia luminile" else "Pornește luminile", Modifier.weight(1f), brush = C.accentCool, height = 50.dp) { starter.start() }
                }
                Text("Mai multe  ›", color = C.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(10.dp)).clickable(onClick = onMore).padding(horizontal = 26.dp, vertical = 6.dp))
            }
        }
    }
}

/** The big one.  While it runs it says what it hears, so that one sees at a glance that it follows the song. */
@Composable
private fun SyncButton(on: Boolean, live: Boolean, onClick: () -> Unit) {
    val frameS = ShowController.frame.collectAsState(); val shape = RoundedCornerShape(20.dp)
    val hears by remember { derivedStateOf { val f = frameS.value; if (f.silent) null else f.sync2?.let { "${it.section.label} · ${it.bpm.toInt()} BPM" } } }
    Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(if (on) listOf(Color(0xFF5B3FE0), Color(0xFF1597B8)) else listOf(Color(0xFF1B1836), Color(0xFF111D2A))))
        .border(1.dp, if (on) C.cyan.copy(alpha = 0.7f) else EDGE, shape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Super Sync", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (on && live) hears?.let { Text(it, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
        Text(if (on) "Panourile și headsurile urmează piesa: lent la balade, puternic la drop." else "Atinge ca luminile să urmeze din nou piesa.", color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun MoodTile(m: SlowMood, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp); val cols = remember(m) { m.colours.map { Color(0xFF000000L or it.toLong()) } }
    Column(modifier.clip(shape).background(if (on) Color(0xFF1C1B33) else C.surface).border(if (on) 2.dp else 1.dp, if (on) C.violet else EDGE, shape).clickable(onClick = onClick)) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) { drawRect(Brush.horizontalGradient(cols)) }
        Text(m.label, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp))
    }
}

/** What is needed now and then: the games, where the music comes from, the timer, and every mode there was before. */
@Composable
fun MoreScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val starter = rememberStarter(); PhoneSound(starter); val cfg by ShowController.config.collectAsState(); var sleep by remember { mutableStateOf(false) }; val left = sleepLeft()
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip("←", false) { onBack() }; Text("Mai multe", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FunButton { onOpen("fun") }
            Door("Stinge singur mai târziu", if (left >= 0) "Se sting în $left min" else "Lumina scade încet, apoi se stinge") { sleep = true }
            Panel("Muzica") { MusicSource() }
            Door("🧠 Super Sync AI", "Ce aude acum, cât se vede vocea, basul, melodia") { onOpen("ai") }
            Door("Super Sync, reglaje și probe", "Lista de petrecere, piese învățate, puterea dropului") { onOpen("sync") }
            Door("Party Studio", "Atmosfere, efecte rapide, favorite, spectacolele tale") { onOpen("studio") }
            Door("Modurile vechi", "Chalet, Lounge, Party, DJ, cu toate efectele") { onOpen("classic") }
            if (cfg.fixtures.isNotEmpty()) Door("Heads, toate reglajele", "Efecte alese de mână, modele, prismă, limite") { onOpen("heads") }
            Text("GeoVila Light Studio · versiunea ${ro.geovila.lightstudio.BuildConfig.VERSION_NAME}", color = C.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
        }
    }
    if (sleep) SleepDialog { sleep = false }
}

@Composable
private fun Door(title: String, sub: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, C.border, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(sub, color = C.muted, fontSize = 12.sp, lineHeight = 15.sp) }
        Text("›", color = C.muted, fontSize = 24.sp)
    }
}

/** An older page, as it was, with the way back under it. */
@Composable
fun WithBack(onBack: () -> Unit, page: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f)) { page() }
    BigButton("←  Înapoi", Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp), height = 44.dp) { onBack() }
}
