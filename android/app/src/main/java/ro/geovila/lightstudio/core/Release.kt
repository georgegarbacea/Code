package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The moment everybody has waited for: the bass comes back.  A room does not feel it as one more blink, however bright, but as
 * light that opens and stays: the whole wall and both beams at once, held for about a beat, then it runs off the wall with the
 * second colour behind it – and for some bars the two panels change their colours with every beat, over a glow that never goes quite out.
 *
 * It only knows how long ago that was; [SuperSync2] says when.
 */
class Release(private val g: Geometry, seed: Int) {
    /** Where the light runs off to. */
    enum class Way(val label: String) { OUT("spre margini"), IN("spre șemineu"), UP("în sus"), DOWN("în jos") }
    private val rng = Random(seed); private val a = FloatArray(3); private val b = FloatArray(3); private var lasts = 16f; private var there = 0f; private var flow = 0f
    var way = Way.OUT; private set
    /** Beats since it came. */
    var age = 99f; private set
    /** How great it is, 0..1. */
    var size = 0f; private set
    /** 0..1: what is left of it over the bars that follow. */
    val after: Float get() = size * there * smoothstep(0.9f, 1.6f, age) * (1f - smoothstep(0.4f * lasts, lasts, age))
    /** 0..1: the wall stands open; nothing may shut it now. */
    val open: Float get() = if (size <= 0f) 0f else 1f - smoothstep(1.05f, 1.75f, age)
    /** What both beams give of their light. */
    val beam: Float get() = if (size <= 0f) 0f else min(1f, 0.25f + size) * (1f - smoothstep(0.65f, 1f, age))

    /** [great] = a drop, and not only the bass that has been away for a while. */
    fun blow(size: Float, great: Boolean) { this.size = size.coerceIn(0f, 1f); lasts = if (great) 32f else 16f; age = 0f; there = 1f; way = Way.entries.filter { it != way }.random(rng) }
    fun stop() { size = 0f; age = 99f }
    /** [bass] = it is still there: without it nothing of the glow stays. */
    fun step(dt: Float, spb: Float, bass: Boolean) { age += dt / spb.coerceIn(0.33f, 0.75f); there += ((if (bass || age < 3f) 1f else 0f) - there) * min(1f, dt / (if (bass) 0.1f else 0.5f)); flow += dt; if (age > lasts) size = 0f }

    /** [n] = the number of the beat, [pulse] 0..1 = its light. */
    fun paint(mix: Frame, k: Float, main: Int, second: Int, n: Int, pulse: Float) {
        if (size <= 0f || k < 0.01f) return
        for ((rgb, c) in arrayOf(main to a, second to b)) for (ch in 0..2) c[ch] = (rgb shr (16 - 8 * ch) and 255) / 255f
        val left = after; val ga = eyeGain(main).coerceAtMost(1f); val gb = eyeGain(second).coerceAtMost(1f)
        for (c in 0 until NUM_PROFILES) { val d = g.dist[c]; val s = if (g.side[c] < 0) 0 else 1; val first = Math.floorMod(n + s, 2) == 0; val mine = if (first) a else b; val next = if (first) b else a; val gain = if (first) gb else ga
            for (r in 0 until g.rows) { val y = g.y[r]; val o = 3 * (c * g.rows + r)
                if (left > 0.01f) { val l = max(mix.d[o], max(mix.d[o + 1], mix.d[o + 2])); val glow = GLOW * left * gain * (1f - pulse) * (0.7f + 0.3f * sin(2f * PI.toFloat() * (0.12f * flow + 0.7f * d + 0.4f * y)))
                    for (ch in 0..2) { val x = mix.d[o + ch]; mix.d[o + ch] = max(x + (mine[ch] * l - x) * 0.75f * min(1f, 1.4f * left) * k, next[ch] * glow * k) } }
                if (age < 2.5f) { val at = when (way) { Way.OUT -> d; Way.IN -> 1f - d; Way.UP -> y; Way.DOWN -> 1f - y }; val h = 0.8f + 0.65f * at
                    val v = min(1f, 0.15f + size) * (1f - smoothstep(h, h + 0.7f, age)) * k; if (v < 0.004f) continue
                    // the two colours do not mix: between them runs a dark line
                    val w = smoothstep(h - 0.5f, h + 0.25f, age); val x = max(0f, 1f - 2f * w); val z = max(0f, 2f * w - 1f); for (ch in 0..2) mix.d[o + ch] = max(mix.d[o + ch] * (1f - 0.8f * v), (a[ch] * x + b[ch] * z) * v) }
            } }
    }
    private companion object { /** What stays between two beats of the bars after it. */ const val GLOW = 0.13f }
}
