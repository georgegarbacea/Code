package ro.geovila.lightstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.ShowController
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One page of the app, reached from the bar at the bottom or by swiping. */
enum class Tab(val label: String) { LIGHTS("Lumini"), HEADS("Studio"), MOVING("Heads"), FIRE("Șemineu"), SPEAKER("Boxă"), SETUP("Setări") }

/**
 * The floating bar at the bottom: rounded, in the app's colours, with a violet–cyan pill under the current page
 * that slides along with the finger while swiping ([position] = page index + how far the swipe has gone).
 */
@Composable
fun TabBar(tabs: List<Tab>, position: Float, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    BoxWithConstraints(modifier.fillMaxWidth().height(70.dp).clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xFF1A1E2E), Color(0xFF11141F))))
        .border(1.dp, C.border, shape).padding(6.dp)) {
        val w = maxWidth / tabs.size.coerceAtLeast(1)
        // the pill behind the current tab
        Box(Modifier.offset(x = w * position.coerceIn(0f, (tabs.size - 1).toFloat())).width(w).fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF221D3D), Color(0xFF14182A))))
            .border(BorderStroke(1.dp, Brush.linearGradient(listOf(C.violet.copy(alpha = 0.75f), C.cyan.copy(alpha = 0.55f)))), RoundedCornerShape(24.dp)))
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, t ->
                val on = i == selected
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp))
                    .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    TabIcon(t, on, Modifier.size(25.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, fontSize = if (tabs.size >= 5) 10.5.sp else 12.5.sp, maxLines = 1, softWrap = false,
                        style = if (on) TextStyle(brush = C.accentCool, fontWeight = FontWeight.Bold) else TextStyle(color = C.muted, fontWeight = FontWeight.Medium))
                }
            }
        }
    }
}

/** Line icons drawn in place (the selected one in the violet–cyan gradient). */
@Composable
fun TabIcon(tab: Tab, on: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val brush: Brush = if (on) Brush.linearGradient(listOf(C.violet, C.cyan), Offset.Zero, Offset(size.width, size.height))
            else Brush.linearGradient(listOf(C.muted, C.muted))
        val st = Stroke(width = size.minDimension * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            Tab.LIGHTS -> bulb(brush, st)
            Tab.HEADS -> stage(brush, st)
            Tab.MOVING -> movingHead(brush, st)
            Tab.FIRE -> flame(brush, st)
            Tab.SPEAKER -> speaker(brush, st)
            Tab.SETUP -> gear(brush, st)
        }
    }
}

private fun DrawScope.bulb(b: Brush, st: Stroke) {
    val w = size.width; val h = size.height
    val r = w * 0.3f; val c = Offset(w * 0.5f, h * 0.38f)
    val p = Path().apply {
        moveTo(w * 0.38f, h * 0.7f)
        cubicTo(w * 0.38f, h * 0.6f, w * 0.2f, h * 0.53f, w * 0.2f, c.y)
        arcTo(androidx.compose.ui.geometry.Rect(c, r), 180f, 180f, false)
        cubicTo(w * 0.8f, h * 0.53f, w * 0.62f, h * 0.6f, w * 0.62f, h * 0.7f)
        close()
    }
    drawPath(p, b, style = st)
    drawLine(b, Offset(w * 0.4f, h * 0.82f), Offset(w * 0.6f, h * 0.82f), st.width, StrokeCap.Round)
    drawLine(b, Offset(w * 0.44f, h * 0.93f), Offset(w * 0.56f, h * 0.93f), st.width, StrokeCap.Round)
}

/** The party studio: two sparkles. */
private fun DrawScope.stage(b: Brush, st: Stroke) {
    val w = size.width; val h = size.height
    fun star(cx: Float, cy: Float, r: Float) {
        val p = Path().apply {
            moveTo(cx, cy - r); quadraticTo(cx, cy, cx + r, cy); quadraticTo(cx, cy, cx, cy + r)
            quadraticTo(cx, cy, cx - r, cy); quadraticTo(cx, cy, cx, cy - r); close()
        }
        drawPath(p, b, style = st)
    }
    star(w * 0.42f, h * 0.56f, w * 0.4f)
    star(w * 0.76f, h * 0.22f, w * 0.2f)
}

private fun DrawScope.movingHead(b: Brush, st: Stroke) {
    val w = size.width; val h = size.height
    // the beam, the head in its yoke, the base
    drawLine(b, Offset(w * 0.42f, h * 0.33f), Offset(w * 0.26f, h * 0.05f), st.width, StrokeCap.Round)
    drawLine(b, Offset(w * 0.58f, h * 0.33f), Offset(w * 0.74f, h * 0.05f), st.width, StrokeCap.Round)
    drawCircle(b, w * 0.17f, Offset(w * 0.5f, h * 0.5f), style = st)
    val yoke = Path().apply { moveTo(w * 0.24f, h * 0.42f); lineTo(w * 0.24f, h * 0.8f); lineTo(w * 0.76f, h * 0.8f); lineTo(w * 0.76f, h * 0.42f) }
    drawPath(yoke, b, style = st)
    drawLine(b, Offset(w * 0.32f, h * 0.94f), Offset(w * 0.68f, h * 0.94f), st.width, StrokeCap.Round)
    drawLine(b, Offset(w * 0.5f, h * 0.8f), Offset(w * 0.5f, h * 0.94f), st.width, StrokeCap.Round)
}

private fun DrawScope.flame(b: Brush, st: Stroke) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(w * 0.5f, h * 0.06f)
        cubicTo(w * 0.62f, h * 0.28f, w * 0.84f, h * 0.42f, w * 0.84f, h * 0.64f)
        cubicTo(w * 0.84f, h * 0.84f, w * 0.68f, h * 0.95f, w * 0.5f, h * 0.95f)
        cubicTo(w * 0.32f, h * 0.95f, w * 0.16f, h * 0.84f, w * 0.16f, h * 0.64f)
        cubicTo(w * 0.16f, h * 0.48f, w * 0.27f, h * 0.38f, w * 0.33f, h * 0.3f)
        cubicTo(w * 0.36f, h * 0.42f, w * 0.4f, h * 0.48f, w * 0.45f, h * 0.5f)
        cubicTo(w * 0.44f, h * 0.36f, w * 0.46f, h * 0.2f, w * 0.5f, h * 0.06f)
        close()
    }
    drawPath(p, b, style = st)
    val q = Path().apply {
        moveTo(w * 0.5f, h * 0.58f)
        cubicTo(w * 0.58f, h * 0.68f, w * 0.64f, h * 0.73f, w * 0.64f, h * 0.8f)
        cubicTo(w * 0.64f, h * 0.88f, w * 0.57f, h * 0.92f, w * 0.5f, h * 0.92f)
        cubicTo(w * 0.43f, h * 0.92f, w * 0.36f, h * 0.88f, w * 0.36f, h * 0.8f)
        cubicTo(w * 0.36f, h * 0.73f, w * 0.43f, h * 0.67f, w * 0.5f, h * 0.58f)
    }
    drawPath(q, b, style = st)
}

private fun DrawScope.speaker(b: Brush, st: Stroke) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(w * 0.1f, h * 0.38f); lineTo(w * 0.27f, h * 0.38f); lineTo(w * 0.5f, h * 0.17f)
        lineTo(w * 0.5f, h * 0.83f); lineTo(w * 0.27f, h * 0.62f); lineTo(w * 0.1f, h * 0.62f); close()
    }
    drawPath(p, b, style = st)
    drawArc(b, -45f, 90f, false, Offset(w * 0.42f, h * 0.32f), Size(w * 0.36f, h * 0.36f), style = st)
    drawArc(b, -50f, 100f, false, Offset(w * 0.36f, h * 0.16f), Size(w * 0.6f, h * 0.68f), style = st)
}

private fun DrawScope.gear(b: Brush, st: Stroke) {
    val w = size.width; val c = Offset(w / 2f, size.height / 2f)
    drawCircle(b, w * 0.14f, c, style = st)
    drawCircle(b, w * 0.29f, c, style = st)
    for (k in 0 until 8) {
        val a = (k * PI / 4).toFloat()
        drawLine(b, Offset(c.x + cos(a) * w * 0.33f, c.y + sin(a) * w * 0.33f), Offset(c.x + cos(a) * w * 0.45f, c.y + sin(a) * w * 0.45f), st.width * 1.25f, StrokeCap.Round)
    }
}

/** Page title for the pages in the bar (no back arrow: the bar and swiping take you anywhere). */
@Composable
fun TabTitle(title: String, action: Pair<String, () -> Unit>? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null) Chip(action.first, false) { action.second() }
    }
}

/** The Settings page while it is locked: the owner's PIN, right on the page. */
@Composable
fun SettingsLock() {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    var keep by rememberSaveable { mutableStateOf(false) }
    val cfg by ShowController.config.collectAsState()
    Column(Modifier.fillMaxSize()) {
      Hero()
      Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatusCard("Setări", "Doar pentru proprietar", C.muted, lead = { TabIcon(Tab.SETUP, false, Modifier.size(32.dp)) })
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Setările instalației (rețea, benzi LED, proiectoare, siguranță, cardul pentru turiști) sunt doar pentru proprietar.",
                    color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
            TextInput("PIN", pin, Modifier.fillMaxWidth(), number = true) { pin = it.filter(Char::isDigit).take(8); err = false }
            if (err) Text("PIN greșit", color = C.danger, fontSize = 13.sp)
            if (cfg.guestMode) Hint("În Guest Mode PIN-ul se cere de fiecare dată.")
            else ToggleRow("Ține-mă minte pe acest telefon", "Data viitoare setările se deschid fără PIN. Lacătul de sus le încuie la loc.", keep) { keep = it }
            BigButton("Deschide setările", Modifier.fillMaxWidth(), brush = C.accentCool, height = 50.dp) { if (!ShowController.checkPin(pin, keep && !cfg.guestMode)) err = true else pin = "" }
        }
        if (LocalLeave.current == null) Text("Luminile, șemineul și boxa merg fără PIN, din filele de jos.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
      }
    }
}
