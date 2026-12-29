package ro.geovila.lightstudio.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The same show for a room full of daylight.  Half a light that looks strong in the evening is not seen at noon at all: so
 * what is dim is lifted, colours are made pure (a pale one looks like white paper by day), and no panel is left quite dark
 * while its neighbours shine.  What is brightest stays what it is, so the picture and its rhythm stay the same and no limit
 * of light, power or flashes is touched: they are applied after this.
 */
class Daylight(rows: Int) {
    private val mean = FloatArray(3); private var rows = rows
    private val guards = Array(2) { FlashGuard() }; private var rested = false

    /** [k] 0..1 = how much of it; [soft] = the wall strikes in the dark on purpose, the pauses stay dark. */
    fun paint(mix: Frame, k: Float, soft: Boolean = false) {
        rows = mix.rows; val bend = 1f - (if (soft) 0.3f else 0.55f) * k; val fill = if (soft) 0f else 0.42f * k
        for (c in 0 until NUM_PROFILES) { mean.fill(0f)
            for (r in 0 until rows) { val o = (c * rows + r) * 3; val top = max(mix.d[o], max(mix.d[o + 1], mix.d[o + 2])).coerceIn(0f, 1f); if (top < 0.002f) continue
                val low = min(mix.d[o], min(mix.d[o + 1], mix.d[o + 2])).coerceAtLeast(0f); val pale = low / top
                // white stays white, everything that has a colour gets more of it
                val off = low * 0.55f * k * (1f - smoothstep(0.7f, 0.92f, pale)); val to = top.pow(bend); val g = to / max(1e-4f, top - off)
                for (ch in 0..2) { val v = ((mix.d[o + ch] - off) * g).coerceIn(0f, 1f); mix.d[o + ch] = v; mean[ch] += v } }
            if (fill > 0f) for (r in 0 until rows) { val o = (c * rows + r) * 3; for (ch in 0..2) mix.d[o + ch] = max(mix.d[o + ch], fill * mean[ch] / rows) }
        }
    }

    private val slowly = FloatArray(2) { -1f }; private val flat = Frame(rows)

    /**
     * The same for a show that follows the music by itself: there a curve over every point would press flat what the music has made.
     * What lasts – the mean of some seconds – is lifted, a quiet passage less than a strong one; a stroke stands out of it as far as in the
     * evening and a little more, and the place where a part of the sound lies keeps its distance to the places round it.
     * [share] 0..1 = how much of the wall this show has, the rest is painted as for any other.
     */
    fun follow(mix: Frame, k: Float, share: Float, dt: Float) {
        rows = mix.rows; rested = true; if (share < 0.999f) { flat.copyFrom(mix); paint(flat, k) }
        for (s in 0..1) { val from = s * 6 * rows; val to = from + 6 * rows; var m = 0f
            for (i in from until to) m += top(mix, i); m /= 6 * rows
            slowly[s] = if (slowly[s] < 0f) m else slowly[s] + (m - slowly[s]) * min(1f, dt / (if (m > slowly[s]) 0.9f else 2.2f)); if (m < 0.002f) continue
            val base = max(slowly[s], 0.01f); val want = LIFT * base.pow(LASTS) * (m / base).coerceIn(0f, 2.2f).let { it.pow(if (it > 1f) STROKE else REST) } * smoothstep(0f, 0.05f, base).let { 0.3f + 0.7f * it }
            // nothing goes over the top: what would is bent below it, and the light that costs is given to all once more
            var g = want / m; repeat(2) { var a = 0f; for (i in from until to) a += bent(top(mix, i) * g); a /= 6 * rows; g *= (want / max(1e-3f, a)).coerceIn(1f, 1.35f) }
            for (i in from until to) { val o = i * 3; val v = top(mix, i); if (v < 0.002f) continue
                val low = min(mix.d[o], min(mix.d[o + 1], mix.d[o + 2])).coerceAtLeast(0f); val off = low * 0.55f * k * (1f - smoothstep(0.7f, 0.92f, low / v)); val lit = v + (bent(v * g) - v) * k; val q = lit / max(1e-4f, v - off)
                for (ch in 0..2) mix.d[o + ch] = ((mix.d[o + ch] - off) * q).coerceIn(0f, 1f) } }
        if (share < 0.999f) for (i in mix.d.indices) mix.d[i] = flat.d[i] + (mix.d[i] - flat.d[i]) * share
    }
    private fun top(f: Frame, i: Int) = max(f.d[i * 3], max(f.d[i * 3 + 1], f.d[i * 3 + 2])).coerceIn(0f, 1f)
    private fun bent(x: Float): Float { val y = x * x; return x / sqrt(sqrt(1f + y * y)) }

    /** The last word on flashes for the shows that do not have it themselves: never more than three a second. */
    fun guard(mix: Frame, scale: Float, dt: Float) {
        for (s in 0..1) { val from = s * 6 * rows * 3; val to = from + 6 * rows * 3; var lin = 0f; var eye = 0f
            for (i in from until to step 3) { val v = (max(mix.d[i], max(mix.d[i + 1], mix.d[i + 2])) * scale).coerceIn(0f, 1f); lin += v * v; eye += FlashGuard.looks(mix.d[i] * scale, mix.d[i + 1] * scale, mix.d[i + 2] * scale) }
            if (rested) guards[s].pass(0f, lin / (6 * rows), eye / (6 * rows))          // somebody else looked after the light until now
            val f = sqrt(guards[s].step(dt, lin / (6 * rows), bright = eye / (6 * rows))); if (f < 0.999f) for (i in from until to) mix.d[i] *= f }
        rested = false
    }

    companion object {
        /** What the lasting light is lifted by; how much a stroke stands out of it, and how far it sinks between two of them: a gap that is quite dark costs by day more light than it gives rhythm. */
        private const val LIFT = 1.25f; private const val LASTS = 0.75f; private const val STROKE = 1.25f; private const val REST = 1f
        /** The same for the beam of a head: its strong strokes get everything it has, its rest is seen too, and dark stays dark. */
        fun beam(v: Float, k: Float): Float = v + (max(min(1f, 1.8f * v), min(1f, v.coerceAtLeast(0f).pow(0.55f) * smoothstep(0f, 0.1f, v))) - v) * k
        /** The slider keeps its meaning, but by day even its middle is nearly everything there is. */
        fun level(v: Float, k: Float): Float = v + (v.pow(0.3f) - v) * k
    }
}
