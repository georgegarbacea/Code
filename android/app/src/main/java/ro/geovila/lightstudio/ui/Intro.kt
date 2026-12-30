package ro.geovila.lightstudio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ro.geovila.lightstudio.BuildConfig
import ro.geovila.lightstudio.core.smoothstep
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val INTRO_MS = 2700

/**
 * The opening: the twelve lights of the wall come on from the fireplace outwards, the two heads rise and cross, and the name
 * stands there with the version under it.  The app gets ready behind it, so nobody waits for it; a touch ends it at once.
 */
@Composable
fun Intro(onDone: () -> Unit) {
    val t = remember { Animatable(0f) }; val out = remember { Animatable(0f) }; var skip by remember { mutableStateOf(false) }; val done by rememberUpdatedState(onDone)
    LaunchedEffect(skip) {
        if (!skip) { repeat(3) { withFrameNanos { } }; t.animateTo(1f, tween(INTRO_MS, easing = LinearEasing)) }          // the first frames belong to the page being built behind it
        out.animateTo(1f, tween(if (skip) 200 else 420, easing = FastOutSlowInEasing)); done()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - out.value; val s = 1f + 0.06f * out.value; scaleX = s; scaleY = s }
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); skip = true; while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } } }) { IntroPicture { t.value } }
}

/** One moment of it, 0..1. */
@Composable
fun IntroPicture(at: () -> Float) = BoxWithConstraints(Modifier.fillMaxSize().background(C.bg)) {
    val high = maxHeight
    Canvas(Modifier.fillMaxSize()) { wall(at()); beams(at()) }
    Column(Modifier.align(Alignment.TopCenter).offset(y = high * 0.63f).graphicsLayer { val k = smoothstep(0.36f, 0.6f, at()); alpha = k; translationY = (1f - k) * 26.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(width = 96.dp, height = 28.dp)) {
            // the roof is drawn from its top down both sides
            val k = smoothstep(0.4f, 0.68f, at()); val w = size.width; val h = size.height; val b = Brush.horizontalGradient(listOf(C.violet, C.cyan)); val top = Offset(w / 2f, h * 0.08f); val s = h * 0.26f
            for (side in listOf(0f, w)) drawLine(b, top, Offset(top.x + (side - top.x) * k, top.y + (h * 0.94f - top.y) * k), 3.6.dp.toPx(), StrokeCap.Round)
            drawRect(b, Offset(w / 2f - s / 2f, h * 0.55f), Size(s, s), alpha = smoothstep(0.6f, 0.75f, at()))
        }
        Text("GeoVila", color = Color.White, fontSize = 50.sp, lineHeight = 54.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        Text("LIGHT STUDIO", fontSize = 15.sp, letterSpacing = 6.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(brush = Brush.horizontalGradient(listOf(C.violet, C.cyan))))
        Spacer(Modifier.height(16.dp))
        Text("versiunea ${BuildConfig.VERSION_NAME}", color = C.muted, fontSize = 14.sp, modifier = Modifier.graphicsLayer { alpha = smoothstep(0.55f, 0.72f, at()) })
    }
}

/** The wall of the living room: six lights on each side of the fireplace.  They rise one after the other and then glow, without a flash. */
private fun DrawScope.wall(t: Float) {
    val w = size.width; val h = size.height; val bottom = h * 0.56f; val tall = h * 0.4f; val bar = w * 0.016f; val gap = w * 0.135f; val step = w * 0.058f; val round = CornerRadius(bar, bar)
    for (i in 0 until 12) {
        val side = if (i < 6) -1f else 1f; val n = if (i < 6) 5 - i else i - 6; val x = w / 2f + side * (gap + n * step)
        val k = smoothstep(0.04f + 0.05f * n, 0.26f + 0.05f * n, t); if (k <= 0f) continue
        // violet by the fire, cyan further out, pink at the ends; a slow wave runs through them
        val c = lerp(lerp(C.violet, C.cyan, smoothstep(0f, 3f, n.toFloat())), C.pink, smoothstep(3f, 5.5f, n.toFloat())); val wave = 0.72f + 0.28f * cos(6.28f * (t * 1.1f - n * 0.13f)); val lit = k * wave
        val y = bottom - tall * k
        for ((wide, a) in listOf(9f to 0.05f, 5f to 0.08f, 2.6f to 0.14f)) drawRoundRect(c.copy(alpha = a * lit), Offset(x - bar * wide / 2f, y - bar * wide / 3f), Size(bar * wide, tall * k + bar * wide / 1.5f), CornerRadius(bar * wide / 2f), blendMode = BlendMode.Plus)
        drawRoundRect(Brush.verticalGradient(listOf(lerp(c, Color.White, 0.35f), c), startY = y, endY = bottom), Offset(x - bar / 2f, y), Size(bar, tall * k), round, alpha = 0.35f + 0.65f * lit)
    }
    // the fire between them
    val f = smoothstep(0f, 0.3f, t); val o = Offset(w / 2f, bottom); val r = w * 0.2f
    drawCircle(Brush.radialGradient(listOf(C.warn.copy(alpha = 0.55f * f), C.warn.copy(alpha = 0.12f * f), Color.Transparent), o, r), r, o, blendMode = BlendMode.Plus)
    for (j in -2..2) { val tip = h * (0.05f - 0.011f * abs(j)) * (0.8f + 0.2f * sin(t * 26f + j * 1.9f)) * f; val fx = w / 2f + j * w * 0.026f; val half = w * 0.022f
        drawPath(Path().apply { moveTo(fx - half, bottom); quadraticTo(fx - half * 0.7f, bottom - tip * 0.55f, fx, bottom - tip); quadraticTo(fx + half * 0.7f, bottom - tip * 0.55f, fx + half, bottom); close() },
            Brush.verticalGradient(listOf(Color(0xFFFFD36B), Color(0xFFFF6A2A)), startY = bottom - tip - 1f, endY = bottom), alpha = 0.85f * f) }
}

/** The two heads, on the floor left and right: their beams rise from the sides, cross over the wall and come to rest. */
private fun DrawScope.beams(t: Float) {
    val k = smoothstep(0.22f, 0.4f, t) * (1f - 0.45f * smoothstep(0.75f, 1f, t)); if (k <= 0f) return
    val w = size.width; val h = size.height; val long = h * 0.85f; val turn = smoothstep(0.22f, 0.85f, t)
    for (side in listOf(-1f, 1f)) {
        val o = Offset(w / 2f + side * w * 0.4f, h * 0.93f); val lean = -side * (-0.5f + 1.0f * turn)          // radians from straight up: outwards first, then over the middle
        val c = if (side < 0f) C.cyan else C.pink; val spread = 0.075f
        fun tip(a: Float) = Offset(o.x + long * sin(a), o.y - long * cos(a))
        val a = tip(lean - spread); val b = tip(lean + spread)
        drawPath(Path().apply { moveTo(o.x, o.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() }, Brush.radialGradient(listOf(c.copy(alpha = 0.42f * k), c.copy(alpha = 0.14f * k), Color.Transparent), o, long), blendMode = BlendMode.Plus)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f * k), c.copy(alpha = 0.35f * k), Color.Transparent), o, w * 0.06f), w * 0.06f, o, blendMode = BlendMode.Plus)
    }
}
