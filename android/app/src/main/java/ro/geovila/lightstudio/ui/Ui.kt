package ro.geovila.lightstudio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.UiFrame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

object C {
    var bg = Color(0xFF07080D)
        private set
    var surface = Color(0xFF10131C)
        private set
    var surface2 = Color(0xFF171B28)
        private set
    var border = Color(0xFF252B3D)
        private set
    /** As a page of GeoVila: on the same night blue as the pages around it. */
    fun asGeoVila() { bg = Color(0xFF0A111D); surface = Color(0xFF18212F); surface2 = Color(0xFF222D42); border = Color(0xFF2B374C) }
    val text = Color(0xFFEEF0F7); val muted = Color(0xFF8B91A8); val violet = Color(0xFF7C5CFF); val cyan = Color(0xFF22D3EE)
    val pink = Color(0xFFFF4FA3); val ok = Color(0xFF3DDC97); val warn = Color(0xFFFFB547); val danger = Color(0xFFFF4D5E)
    val accent = Brush.linearGradient(listOf(violet, pink))
    val accentCool = Brush.linearGradient(listOf(violet, cyan))
}

@Composable
fun GeoVilaTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = C.violet, secondary = C.cyan, background = C.bg, surface = C.surface, onSurface = C.text,
        onBackground = C.text, error = C.danger, surfaceVariant = C.surface2, onSurfaceVariant = C.muted, outline = C.border),
    content = {
        // very large system fonts would push the controls off this dense console: cap the scaling
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1.15f)), content = content)
    },
)

@Composable
fun Panel(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.surface).border(1.dp, C.border, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) Text(title.uppercase(), color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        content()
    }
}

@Composable
fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, color: Color? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(modifier.clip(shape).then(if (selected) Modifier.background(C.accentCool) else Modifier.background(C.surface2).border(1.dp, C.border, shape))
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (color != null) { Box(Modifier.size(14.dp).clip(CircleShape).background(color).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)); Spacer(Modifier.width(8.dp)) }
        Text(label, color = if (selected) Color.White else C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChipGroup(items: List<Pair<T, String>>, selected: T?, colors: ((T) -> Color?)? = null, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((v, l) in items) Chip(l, v == selected, color = colors?.invoke(v)) { onSelect(v) }
    }
}

@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: String, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, Modifier.weight(1f).padding(end = 8.dp), color = C.muted, fontSize = 13.sp); Text(text, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)          // a long label breaks into two lines, the value stays whole
        }
        Slider(value.coerceIn(range), onChange, valueRange = range, modifier = Modifier.height(34.dp),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = C.violet, inactiveTrackColor = C.surface2))
    }
}

@Composable
fun ToggleRow(label: String, sub: String = "", checked: Boolean, warn: Boolean = false, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = C.text, fontSize = 14.sp)
            if (sub.isNotEmpty()) Text(sub, color = C.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = if (warn) C.warn else C.violet, checkedThumbColor = Color.White,
            uncheckedTrackColor = C.surface2, uncheckedBorderColor = C.border, uncheckedThumbColor = C.muted))
    }
}

@Composable
fun BigButton(label: String, modifier: Modifier = Modifier, brush: Brush? = null, color: Color = C.surface2, textColor: Color = Color.White,
              height: Dp = 54.dp, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.height(height).clip(shape).then(if (brush != null && enabled) Modifier.background(brush) else Modifier.background(if (enabled) color else C.surface2).border(BorderStroke(1.dp, C.border), shape))
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) textColor else C.muted, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
    }
}

@Composable
fun StatusDot(label: String, color: Color) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(C.surface).border(1.dp, C.border, RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp))
        Text(label, color = C.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun TextInput(label: String, value: String, modifier: Modifier = Modifier, number: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, modifier = modifier, label = { Text(label, fontSize = 12.sp) }, singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default)
}

/** Integer field that commits valid numbers and tolerates intermediate text while typing. */
@Composable
fun IntInput(label: String, value: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    var txt by remember(value) { mutableStateOf(value.toString()) }
    TextInput(label, txt, modifier, number = true) { txt = it; it.trim().toIntOrNull()?.let(onChange) }
}

@Composable
fun FloatInput(label: String, value: Float, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    var txt by remember(value) { mutableStateOf(if (value % 1f == 0f) value.toInt().toString() else value.toString()) }
    TextInput(label, txt, modifier, number = true) { txt = it; it.trim().replace(',', '.').toFloatOrNull()?.let(onChange) }
}

fun rgbColor(rgb: Int) = Color(0xFF000000.toInt() or rgb)

// ------------------------------------------------------------------------------------ the wall
/**
 * Animated picture of the real wall: walnut slat panels, the white chimney breast with the fireplace,
 * the stone block, the benches and the 12 LED profiles – drawn from the frame the engine is sending to
 * the installation. The moving heads hang on another wall and are shown in [RoomView].
 */
@Composable
fun WallView(frame: UiFrame, modifier: Modifier = Modifier, highlight: Int = -1, fire: Float = 1f, height: Dp? = null) =
    WallView({ frame }, modifier, highlight, fire, height)

/** Same, reading the live frame only while drawing: a new frame redraws the picture, nothing else on the screen. */
@Composable
fun WallView(frameOf: () -> UiFrame, modifier: Modifier = Modifier, highlight: Int = -1, fire: Float = 1f, height: Dp? = null, corner: Dp = 16.dp) {
    Canvas((if (height != null) modifier.fillMaxWidth().height(height) else modifier.fillMaxWidth().aspectRatio(1.72f)).clip(RoundedCornerShape(corner)).background(Color(0xFF050608))) {
        val frame = frameOf()
        val w = size.width; val h = size.height
        val wallTop = h * 0.08f; val floorY = h * 0.93f
        val chL = w * 0.425f; val chR = w * 0.575f
        // glow of the LEDs on the wall decides how bright the wood looks
        var lum = 0f
        for (v in frame.leds) lum += v
        lum = (lum / frame.leds.size.coerceAtLeast(1) * 3f).coerceIn(0f, 1f)
        val wood = 0.42f + 0.5f * lum
        drawRect(Color(0xFF0B0A0A), Offset(0f, wallTop), Size(w, floorY - wallTop))
        val pitch = w / 88f
        var x = 0f
        var i = 0
        while (x < w) {
            if (x + pitch * 0.68f < chL - 3f || x > chR + 3f) {
                val tone = 0.82f + 0.18f * ((i * 7919) % 13) / 13f
                drawRect(Color(0.46f * wood * tone, 0.31f * wood * tone, 0.2f * wood * tone), Offset(x, wallTop), Size(pitch * 0.68f, floorY - wallTop))
            }
            x += pitch; i++
        }
        // chimney breast, fireplace, stone block, base
        val openT = h * 0.60f; val openB = h * 0.75f
        drawRect(Brush.verticalGradient(listOf(Color(0xFFDAD9D5).copy(alpha = 0.55f + 0.4f * lum), Color(0xFFE9E7E2).copy(alpha = 0.6f + 0.4f * lum))), Offset(chL, 0f), Size(chR - chL, openT))
        drawRect(Color(0xFF0A0807), Offset(chL, openT), Size(chR - chL, openB - openT))
        val t = frame.t
        val fw = chR - chL
        if (fire > 0.01f) for (k in 0 until 9) {
            val fx = chL + fw * (0.1f + 0.1f * k)
            val fh = (openB - openT) * (0.45f + 0.4f * sin(t * (3.1f + k * 0.37f) + k * 1.7f).pow(2)) * fire.coerceAtMost(1.15f)
            val p = Path().apply { moveTo(fx - fw * 0.07f, openB); quadraticTo(fx - fw * 0.03f, openB - fh * 0.6f, fx + fw * 0.02f * sin(t * 4f + k), openB - fh); quadraticTo(fx + fw * 0.04f, openB - fh * 0.5f, fx + fw * 0.07f, openB); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFFF7A1E), Color(0x00FF3D00)), startY = openB, endY = openB - fh), blendMode = BlendMode.Plus)
        }
        drawRect(Color(0xFF9FA09E).copy(alpha = 0.6f + 0.4f * lum), Offset(chL - w * 0.004f, openB), Size(fw + w * 0.008f, h * 0.10f))
        drawRect(Color(0xFFB98E5A).copy(alpha = 0.5f + 0.4f * lum), Offset(chL, openB + h * 0.10f), Size(fw, floorY - openB - h * 0.10f))
        drawRect(Color(0xFF14110F), Offset(0f, floorY), Size(w, h - floorY))
        // benches in front of the wall: oak on the left, grey upholstered on the right
        val seat = h * 0.83f
        val k = 0.45f + 0.5f * lum
        drawRect(Color(0.72f * k, 0.55f * k, 0.36f * k), Offset(w * 0.13f, seat), Size(chL - w * 0.135f, h * 0.022f))
        drawRect(Color(0.6f * k, 0.46f * k, 0.3f * k), Offset(w * 0.14f, seat + h * 0.022f), Size(w * 0.014f, floorY - seat - h * 0.022f))
        drawRect(Color(0.6f * k, 0.46f * k, 0.3f * k), Offset(chL - w * 0.024f, seat + h * 0.022f), Size(w * 0.014f, floorY - seat - h * 0.022f))
        drawRoundRect(Color(0.86f * k, 0.86f * k, 0.84f * k), Offset(w * 0.19f, seat - h * 0.012f), Size(w * 0.13f, h * 0.045f), CornerRadius(8f))
        drawRoundRect(Color(0.38f * k, 0.39f * k, 0.43f * k), Offset(chR + w * 0.005f, seat), Size(w * 0.26f, floorY - seat), CornerRadius(5f))
        drawRoundRect(Color(0.86f * k, 0.86f * k, 0.84f * k), Offset(chR + w * 0.06f, seat - h * 0.012f), Size(w * 0.12f, h * 0.04f), CornerRadius(8f))

        // 12 LED profiles
        val rows = frame.rows.coerceAtLeast(1)
        val top = h * 0.20f; val bot = h * 0.78f
        val ph = (bot - top) / rows
        val spacing = w * 0.055f
        for (col in 0 until 12) {
            val cx = if (col < 6) chL - w * 0.045f - (5 - col) * spacing else chR + w * 0.045f + (col - 6) * spacing
            drawRoundRect(Color(0xFF2A2C31), Offset(cx - w * 0.004f, top - 2f), Size(w * 0.008f, bot - top + 4f), CornerRadius(3f))
            for (r in 0 until rows) {
                val o = (col * rows + r) * 3
                if (o + 2 >= frame.leds.size) break
                val cr = frame.leds[o]; val cg = frame.leds[o + 1]; val cb = frame.leds[o + 2]
                if (cr + cg + cb < 0.01f) continue
                val c = Color(cr.pow(0.45f).coerceIn(0f, 1f), cg.pow(0.45f).coerceIn(0f, 1f), cb.pow(0.45f).coerceIn(0f, 1f))
                val y = bot - (r + 1) * ph
                drawRect(c.copy(alpha = 0.07f), Offset(cx - spacing * 0.42f, y - ph), Size(spacing * 0.84f, ph * 3f), blendMode = BlendMode.Plus)
                drawRect(c.copy(alpha = 0.22f), Offset(cx - spacing * 0.14f, y), Size(spacing * 0.28f, ph + 0.5f), blendMode = BlendMode.Plus)
                drawRect(c, Offset(cx - w * 0.003f, y), Size(w * 0.006f, ph + 0.5f))
            }
            if (col == highlight) drawRoundRect(Color.White, Offset(cx - spacing * 0.3f, top - 6f), Size(spacing * 0.6f, bot - top + 12f), CornerRadius(8f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
        }
    }
}

/** Row of equal segments (tabs). */
@Composable
fun <T> SegmentRow(items: List<Pair<T, String>>, selected: T, byLength: Boolean = false, onSelect: (T) -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(C.surface).border(1.dp, C.border, shape).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for ((v, l) in items) {
            val sel = v == selected
            Box(Modifier.weight(if (byLength) 2f + l.length else 1f).clip(RoundedCornerShape(10.dp)).then(if (sel) Modifier.background(C.accentCool) else Modifier).clickable { onSelect(v) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center) {
                Text(l, color = if (sel) Color.White else C.muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Grid of large, equally sized buttons – easy to hit, names on up to two lines. */
@Composable
fun <T> ButtonGrid(items: List<Pair<T, String>>, selected: T?, columns: Int = 2, colors: ((T) -> Color?)? = null, onSelect: (T) -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in items.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((v, l) in row) {
                val sel = v == selected
                Row(Modifier.weight(1f).heightIn(min = 50.dp).clip(shape).then(if (sel) Modifier.background(C.accentCool) else Modifier.background(C.surface2).border(1.dp, C.border, shape))
                    .clickable { onSelect(v) }.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    val dot = colors?.invoke(v)
                    if (dot != null) { Box(Modifier.size(14.dp).clip(CircleShape).background(dot).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)); Spacer(Modifier.width(8.dp)) }
                    Text(l, color = if (sel) Color.White else C.text, fontSize = 13.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Small label drawn over the wall picture. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = C.text) {
    Text(text, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xB307080D)).padding(horizontal = 7.dp, vertical = 2.dp))
}

/** Big touch tile with an emoji and a short label – the main way guests pick things. */
@Composable
fun Tile(emoji: String, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.clip(shape).then(if (selected) Modifier.background(C.accentCool) else Modifier.background(C.surface2).border(1.dp, C.border, shape))
        .clickable(onClick = onClick).padding(vertical = 9.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 22.sp, maxLines = 1)
        Text(label, color = if (selected) Color.White else C.text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Grid of tiles: (value, emoji, label). */
@Composable
fun <T> TileGrid(items: List<Triple<T, String, String>>, selected: T?, columns: Int = 4, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in items.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((v, e, l) in row) Tile(e, l, v == selected, Modifier.weight(1f)) { onSelect(v) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// ------------------------------------------------------------------------------------ the room
/**
 * Plan of the living room seen from above. The LED wall (the one at the entrance) is the top edge;
 * the moving heads hang on another wall ([headsWall]: opposite | left | right) and throw their beams into the room.
 */
@Composable
fun RoomView(frame: UiFrame, headsWall: String, sides: List<Int>, modifier: Modifier = Modifier, height: Dp = 84.dp) = RoomView({ frame }, headsWall, sides, modifier, height)

@Composable
fun RoomView(frameOf: () -> UiFrame, headsWall: String, sides: List<Int>, modifier: Modifier = Modifier, height: Dp = 84.dp, floor: List<Boolean> = emptyList(), pans: List<Float> = emptyList()) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp)).background(Color(0xFF090A10)).border(1.dp, C.border, RoundedCornerShape(14.dp))) {
        Canvas(Modifier.matchParentSize()) {
            val frame = frameOf()
            val w = size.width; val h = size.height
            val l = w * 0.03f; val r = w * 0.97f; val t = h * 0.12f; val b = h * 0.9f
            drawRect(Color(0xFF12141C), Offset(l, t), Size(r - l, b - t))
            drawRect(Color(0xFF2A2F40), Offset(l, t), Size(r - l, b - t), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f))
            // LED wall on the top edge: wood, chimney breast, one dot per profile in its average colour
            drawRect(Color(0xFF6B4A30), Offset(l, t - h * 0.035f), Size(r - l, h * 0.07f))
            drawRect(Color(0xFFDAD9D5), Offset(w * 0.46f, t - h * 0.035f), Size(w * 0.08f, h * 0.12f))
            val rows = frame.rows.coerceAtLeast(1)
            for (col in 0 until 12) {
                var cr = 0f; var cg = 0f; var cb = 0f
                for (row in 0 until rows) { val o = (col * rows + row) * 3; if (o + 2 >= frame.leds.size) break; cr += frame.leds[o]; cg += frame.leds[o + 1]; cb += frame.leds[o + 2] }
                val m = maxOf(cr, cg, cb)
                val x = if (col < 6) w * 0.44f - (5 - col) * w * 0.07f else w * 0.56f + (col - 6) * w * 0.07f
                if (m > 0.02f * rows) {
                    val c = Color(cr / m, cg / m, cb / m)
                    val a = (m / rows * 2.5f).coerceIn(0.15f, 1f)
                    drawCircle(c.copy(alpha = 0.25f * a), h * 0.13f, Offset(x, t + h * 0.05f), blendMode = BlendMode.Plus)
                    drawCircle(c.copy(alpha = a), h * 0.035f, Offset(x, t))
                } else drawCircle(Color(0xFF2A2C31), h * 0.03f, Offset(x, t))
            }
            // moving heads on their own wall
            val n = frame.heads.size
            frame.heads.forEachIndexed { i, hd ->
                val side = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }
                val along = if (n <= 1) 0.5f else 0.5f + side * 0.2f + (i / 2) * 0.06f * side      // position along the wall
                val hx: Float; val hy: Float; var tx: Float; var ty: Float
                val reach = 0.5f + 0.25f * hd.py
                when (headsWall) {
                    "left" -> { hx = l; hy = t + (b - t) * along; tx = hx + (r - l) * 0.45f * reach; ty = hy + hd.px * (b - t) * 0.45f }
                    "right" -> { hx = r; hy = t + (b - t) * along; tx = hx - (r - l) * 0.45f * reach; ty = hy - hd.px * (b - t) * 0.45f }
                    else -> { hx = l + (r - l) * along; hy = b; tx = hx + hd.px * (r - l) * 0.16f; ty = hy - (b - t) * 0.95f * reach }
                }
                if (floor.getOrElse(i) { false }) {
                    // standing on the floor: the beam leans away from straight up, in the direction it is turned to
                    val a = hd.px * pans.getOrElse(i) { 90f } * (PI / 180).toFloat()
                    tx = hx + sin(a) * hd.py * (r - l) * 0.24f; ty = hy - cos(a) * hd.py * (b - t) * 0.75f - (b - t) * 0.12f
                    ty = ty.coerceIn(t + h * 0.08f, b - h * 0.02f)
                }
                val color = rgbColor(hd.rgb)
                if (hd.dimmer > 0.01f) {
                    val dx = tx - hx; val dy = ty - hy
                    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                    val nx = -dy / len; val ny = dx / len
                    val spread = h * 0.13f
                    val beam = Path().apply { moveTo(hx, hy); lineTo(tx + nx * spread, ty + ny * spread); lineTo(tx - nx * spread, ty - ny * spread); close() }
                    drawPath(beam, Brush.linearGradient(listOf(color.copy(alpha = 0.6f * hd.dimmer), color.copy(alpha = 0.08f * hd.dimmer)), Offset(hx, hy), Offset(tx, ty)), blendMode = BlendMode.Plus)
                    drawCircle(color.copy(alpha = 0.4f * hd.dimmer), spread * 0.9f, Offset(tx, ty), blendMode = BlendMode.Plus)
                    if (hd.gobo > 0) for (k in 0 until 3 + hd.gobo % 4) {
                        val a = (2 * PI * k / (3 + hd.gobo % 4)).toFloat() + hd.gobo + (2 * PI).toFloat() * hd.spin          // seen through a turning prism the pattern goes round
                        drawCircle(color.copy(alpha = 0.7f * hd.dimmer), spread * 0.2f, Offset(tx + cos(a) * spread * 0.55f, ty + sin(a) * spread * 0.55f), blendMode = BlendMode.Plus)
                    }
                }
                drawCircle(Color(0xFF2B2E38), h * 0.085f, Offset(hx, hy))
                drawCircle(if (hd.dimmer > 0.01f) color else Color(0xFF14151A), h * 0.045f, Offset(hx, hy))
            }
        }
        Text("PERETE LED · INTRARE", color = C.muted, fontSize = 8.sp, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 15.dp))
        Text("PROIECTOARE", color = C.muted, fontSize = 8.sp, letterSpacing = 1.sp,
            modifier = Modifier.align(when (headsWall) { "left" -> Alignment.BottomStart; "right" -> Alignment.BottomEnd; else -> Alignment.BottomCenter }).padding(horizontal = 22.dp, vertical = 1.dp))
    }
}

@Composable
fun SpectrumView(frame: UiFrame, modifier: Modifier = Modifier, height: Dp = 44.dp) = SpectrumView({ frame }, modifier, height)

@Composable
fun SpectrumView(frameOf: () -> UiFrame, modifier: Modifier = Modifier, height: Dp = 44.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val frame = frameOf()
        val n = frame.bands.size
        val bw = size.width / n
        for (i in 0 until n) {
            val v = frame.bands[i].coerceIn(0f, 1f)
            drawRoundRect(Brush.verticalGradient(listOf(C.pink, C.cyan, C.violet)), Offset(i * bw + 1.5f, size.height * (1f - v)), Size(bw - 3f, size.height * v), CornerRadius(3f))
        }
    }
}
