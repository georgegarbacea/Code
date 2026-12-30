package ro.geovila.lightstudio.core

import java.util.Calendar
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * One light that goes through the whole room: it climbs the panels and jumps to the ceiling, or the other way round.  While it
 * is on its way everything else stands back, so that the eye can follow it.  It takes some beats and comes with a phrase.
 */
class Relay(private val g: Geometry, seed: Int) {
    enum class Way(val label: String, val beats: Float) { RISE("urcă pe panouri și sare pe tavan", 2.3f), ARCH("urcă în stânga, trece peste tavan, coboară în dreapta", 3.3f), ARCH_BACK("urcă în dreapta, trece peste tavan, coboară în stânga", 3.3f), FALL("cade de pe tavan pe panouri", 2.1f) }
    private val rng = Random(seed); private var at = -1f; private var pace = 1f
    var way = Way.RISE; private set
    /** 0..1: how much of the room belongs to it now. */
    var on = 0f; private set
    fun begin(slowly: Boolean) { way = Way.entries.filter { it != way }.random(rng); at = 0f; pace = if (slowly) 0.5f else 1f }
    fun stop() { if (at >= 0f) at = max(at, way.beats) }
    fun step(dt: Float, spb: Float) {
        if (at >= 0f) at += dt / spb.coerceIn(0.35f, 1f) * pace
        on = (on + if (at >= 0f && at < way.beats) dt / 0.12f else -dt / 0.45f).coerceIn(0f, 1f); if (on <= 0f && at >= way.beats) at = -1f
    }
    /** The light of one head, 0..1: [s] 0 = left, 1 = right. */
    fun head(s: Int): Float { val from = when (way) { Way.RISE -> 0.85f; Way.FALL -> 0f; Way.ARCH -> if (s == 0) 0.85f else 1.35f; Way.ARCH_BACK -> if (s == 1) 0.85f else 1.35f }
        val x = at - from; return if (x <= 0f) 0f else if (x < 0.18f) smoothstep(0f, 0.18f, x) else exp(-(x - 0.18f) / 0.5f) }
    /** [left] and [right] = the colours the heads wear, for it is one light. */
    fun paint(mix: Frame, k: Float, left: Int, right: Int) {
        val q = on * k; if (q < 0.01f) return
        for (c in 0 until NUM_PROFILES) { val s = if (g.side[c] < 0) 0 else 1; val rgb = if (s == 0) left else right; val w = eyeGain(rgb)
            val up = way == Way.RISE || way == Way.ARCH && s == 0 || way == Way.ARCH_BACK && s == 1; val leg = (if (up) at else at - (if (way == Way.FALL) 0.35f else 1.7f)) - 0.15f * g.dist[c]; val front = 1.35f * leg - 0.08f
            for (r in 0 until g.rows) { val y = if (up) g.y[r] else 1f - g.y[r]; val d = front - y; val v = if (leg <= 0f) 0f else if (d >= 0f) exp(-d / 0.3f) else exp(d / 0.05f); val o = 3 * (c * g.rows + r)
                for (ch in 0..2) { val x = mix.d[o + ch] * (1f - 0.75f * q); mix.d[o + ch] = max(x, min(1f, (rgb shr (16 - 8 * ch) and 255) / 255f * w * v) * q) } } }
    }
}

/** The evening as a whole: it begins gently, is at its greatest around midnight and ends warm.  By day it says nothing. */
object Evening {
    /** The hour of the phone, 0..24; tests put it to noon. */
    @Volatile var hour: () -> Float = { val c = Calendar.getInstance().apply { timeInMillis = WallClock.now() }; val h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f
        // New Year's night is a longer one
        if (h < 9f && c.get(Calendar.MONTH) == Calendar.JANUARY && c.get(Calendar.DAY_OF_MONTH) == 1) (h - 2f + 24f) % 24f else h }
    /** -1 = gently, 0 = as designed, 1 = everything. */
    fun lift(h: Float): Float { val x = if (h < 9f) h + 24f else h; return if (x < 17f) 0f else if (x < 22f) -smoothstep(17f, 18f, x) * (1f - smoothstep(19f, 22f, x)) else if (x < 25.5f) smoothstep(22f, 23.5f, x) else if (x < 29.5f) 1f - 2f * smoothstep(25.5f, 28f, x) else -(1f - smoothstep(29.5f, 31f, x)) }
    /** 0..1: how much the colours lean to the warm side. */
    fun warm(h: Float): Float { val x = if (h < 9f) h + 24f else h; return smoothstep(25.75f, 28f, x) * (1f - smoothstep(30f, 31.5f, x)) }
    fun label(h: Float) = if (warm(h) > 0.4f) "final cald" else lift(h).let { if (it < -0.3f) "început liniștit" else if (it > 0.3f) "vârful serii" else "normal" }
}
