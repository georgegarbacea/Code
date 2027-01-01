package ro.geovila.lightstudio.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController

/** The way back to the GeoVila app; null when Light Studio is an app of its own. */
val LocalLeave = staticCompositionLocalOf<(() -> Unit)?> { null }

/** In the place of the name, on the picture: back to GeoVila. */
@Composable
fun BackPlate(modifier: Modifier = Modifier, onLeave: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.clip(shape).background(Color(0xE6121526)).border(1.dp, C.border, shape).clickable(onClick = onLeave).padding(start = 11.dp, end = 14.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", color = C.cyan, fontSize = 22.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        Text("Înapoi", color = Color.White, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A page without a way back of its own, with one over it. */
@Composable
fun UnderBack(onLeave: () -> Unit, page: @Composable () -> Unit) = Column(Modifier.fillMaxSize().statusBarsPadding()) {
    BackPlate(Modifier.padding(start = 14.dp, top = 8.dp), onLeave)
    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) { page() }
}

/**
 * Starts the lights for GeoVila without leaving its page: nothing is seen but the questions Android has to ask the first
 * time (the microphone, the phone's own sound), and it goes away by itself.
 */
class AskActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ShowController.init(this)
        val fresh = savedInstanceState == null
        setContent {
            val starter = rememberStarter { finish() }
            LaunchedEffect(Unit) { if (fresh) starter.begin() }
        }
    }
    override fun finish() { super.finish(); @Suppress("DEPRECATION") overridePendingTransition(0, 0) }
}
