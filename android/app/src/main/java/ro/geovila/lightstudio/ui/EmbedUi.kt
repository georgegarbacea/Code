package ro.geovila.lightstudio.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import ro.geovila.lightstudio.core.configFromJson

/** The way back to the GeoVila app; null when Light Studio is an app of its own. */
val LocalLeave = staticCompositionLocalOf<(() -> Unit)?> { null }

/** In the place of the name, on the picture: back to GeoVila. */
@Composable
fun BackPlate(modifier: Modifier = Modifier, onLeave: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.clip(shape).background(Color(0xE6121526)).border(1.dp, C.border, shape).clickable(onClick = onLeave).padding(start = 11.dp, end = 14.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", color = C.cyan, fontSize = 22.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        Text("GeoVila", color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A page without a way back of its own, with one over it. */
@Composable
fun UnderBack(onLeave: () -> Unit, page: @Composable () -> Unit) = Column(Modifier.fillMaxSize().statusBarsPadding()) {
    BackPlate(Modifier.padding(start = 14.dp, top = 8.dp), onLeave)
    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) { page() }
}

/** The first evenings inside GeoVila: the places of the heads and the map of the strips come from the app there was before. */
@Composable
fun MoveIn() {
    val ctx = LocalContext.current; val prefs = remember { ctx.getSharedPreferences("embed", Context.MODE_PRIVATE) }
    var done by remember { mutableStateOf(prefs.getBoolean("movedIn", false)) }; var msg by remember { mutableStateOf("") }
    fun finish(text: String) { prefs.edit().putBoolean("movedIn", true).apply(); ShowController.dismissWelcome(); msg = text; done = true }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            if ("\"fixtures\"" !in text) msg = "Acesta nu e fișierul cu setările Light Studio."
            else { ShowController.updateConfig(configFromJson(text)); finish("Gata, setările sunt aici. Poți dezinstala aplicația veche GeoVila Light Studio.") }
        } catch (e: Exception) { msg = "Nu am putut citi fișierul." }
    }
    if (!done) Panel("Adu setările luminilor") {
        Hint("Pozițiile headsurilor și benzile LED sunt încă în aplicația veche.\n1. Acolo: Setări → Benzi LED → Exportă configurația.\n2. Aici: alege fișierul salvat.")
        if (msg.isNotEmpty()) Hint(msg, warn = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Alege fișierul", Modifier.weight(1.4f), brush = C.accentCool, height = 46.dp) { pick.launch(arrayOf("application/json", "text/plain", "*/*")) }
            BigButton("Nu e nevoie", Modifier.weight(1f), height = 46.dp) { finish("") }
        }
    } else if (msg.isNotEmpty()) Hint(msg)
}
