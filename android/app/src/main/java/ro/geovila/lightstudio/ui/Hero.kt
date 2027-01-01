package ro.geovila.lightstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.Fireplace
import ro.geovila.lightstudio.ShowController

private val WALL_BG = Color(0xFF050608)

/**
 * Top of every page, as in GeoVila Climate: the living-room wall (fireplace and the 12 LED profiles, live) from
 * edge to edge and up under the status bar, with the GeoVila name over it and a soft fade into the page.
 */
@Composable
fun Hero(wallHeight: Dp? = null, logo: Float = 1f, highlight: Int = -1, onTap: (() -> Unit)? = null, overlay: @Composable BoxScope.() -> Unit = {}) {
    val frameS = ShowController.frame.collectAsState()
    val cfg by ShowController.config.collectAsState()
    val fs by Fireplace.state.collectAsState()
    BoxWithConstraints(Modifier.fillMaxWidth().background(WALL_BG).then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)) {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val wh = wallHeight ?: (maxWidth / 1.72f)
        Column {
            Spacer(Modifier.height(top))
            WallView({ frameS.value }, highlight = highlight, fire = fireDrawLevel(cfg.fireplace.enabled, fs), height = wallHeight, corner = 0.dp)
        }
        // a little darker under the status bar, fading into the page at the bottom
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to WALL_BG.copy(alpha = 0.8f), 0.14f to Color.Transparent, 0.84f to Color.Transparent, 1f to C.bg)))
        // the name, small, in the top-left corner (above the LED profiles, nothing of the show is covered)
        val leave = LocalLeave.current
        if (leave != null) BackPlate(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = top + 8.dp), leave)
        else if (logo > 0.02f) NamePlate(Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = top + 8.dp).alpha(logo))
        overlay()
    }
}

/** "GeoVila · LIGHT STUDIO" on a small dark glass plate with a violet–cyan edge and the roof of the Climate app's name. */
@Composable
fun NamePlate(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(9.dp)
    Row(modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xD9181628), Color(0xD90A0912))))
        .border(1.dp, Brush.linearGradient(listOf(C.violet.copy(alpha = 0.8f), C.cyan.copy(alpha = 0.6f))), shape)
        .padding(start = 7.dp, end = 9.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 16.dp, height = 14.dp)) {
            val w = size.width; val h = size.height
            val brush = Brush.linearGradient(listOf(C.violet, C.cyan), Offset.Zero, Offset(w, 0f))
            drawPath(Path().apply { moveTo(w * 0.04f, h * 0.55f); lineTo(w * 0.5f, h * 0.12f); lineTo(w * 0.96f, h * 0.55f) }, brush,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawRect(brush, Offset(w * 0.4f, h * 0.58f), androidx.compose.ui.geometry.Size(w * 0.2f, h * 0.2f))
        }
        Spacer(Modifier.width(5.dp))
        Column {
            Text("GeoVila", color = Color.White, fontSize = 12.5.sp, lineHeight = 13.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text("LIGHT STUDIO", fontSize = 6.sp, lineHeight = 7.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                style = TextStyle(brush = Brush.linearGradient(listOf(C.violet, C.cyan))))
        }
    }
}

/** "GeoVila" with a roof over it, like the Climate app's name, in the light studio's violet–cyan. */
@Composable
fun Logo(modifier: Modifier = Modifier) {
    Column(modifier) {
        Canvas(Modifier.padding(start = 6.dp).size(width = 50.dp, height = 15.dp)) {
            val w = size.width; val h = size.height
            val roof = Path().apply { moveTo(0f, h); lineTo(w * 0.5f, h * 0.08f); lineTo(w, h) }
            val brush = Brush.linearGradient(listOf(C.violet, C.cyan), Offset.Zero, Offset(w, 0f))
            drawPath(roof, brush, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val s = h * 0.32f
            drawRect(brush, Offset(w * 0.5f - s / 2f, h * 0.5f), androidx.compose.ui.geometry.Size(s, s))
        }
        Text("GeoVila", color = Color.White, fontSize = 30.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 3f), 10f)), lineHeight = 32.sp)
        Text("LIGHT STUDIO  •  MOIECIU", color = C.text.copy(alpha = 0.92f), fontSize = 10.5.sp, letterSpacing = 2.2.sp, fontWeight = FontWeight.Medium,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 6f)))
    }
}

/**
 * The rounded bar under the picture (Climate's "time | weather | sunrise" card): a big value on the left, a divider,
 * then what is happening in one bold line and one plain line with a coloured dot.
 */
@Composable
fun StatusCard(title: String, line: String, dot: Color, modifier: Modifier = Modifier, lead: @Composable () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    val shape = RoundedCornerShape(22.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF181C2C), Color(0xFF10131E))))
        .border(1.dp, C.border, shape).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.widthIn(min = 50.dp), contentAlignment = Alignment.Center) { lead() }
        Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(34.dp).background(C.border))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(6.dp))
                Text(line, color = C.muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

/** Big number with a small coloured unit under it (the BPM, a volume…), for the left of a [StatusCard]. */
@Composable
fun BigValue(value: String, unit: String, unitColor: Color = C.pink) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = C.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp, maxLines = 1)
        Text(unit, color = unitColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, maxLines = 1)
    }
}
