package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * What the LED wall shows right now, read from the finished picture: for the left and the right panel the colour that
 * dominates, how bright it is and where its light sits.  The moving heads take their colour from here, so they match
 * the wall whatever the effect, the palette or the figure is.
 */
class WallLight {
    private val hist = Array(2) { FloatArray(BINS + 1) }                       // 12 hues and white, softened over time
    private val sum = Array(2) { Array(BINS + 1) { FloatArray(3) } }
    private val now = FloatArray(BINS + 1); private val nowSum = Array(BINS + 1) { FloatArray(3) }
    private val bin = intArrayOf(-1, -1); private val held = floatArrayOf(9f, 9f)
    private val px = FloatArray(3)
    /** per panel: distance from the fireplace 0..1, height 0..1, brightness 0..1 */
    val spot = Array(2) { floatArrayOf(0.5f, 0.5f, 0f) }
    /** per panel: the dominant colour at full brightness */
    val rgb = intArrayOf(0xFFFFFF, 0xFFFFFF)

    fun read(f: Frame, g: Geometry, dt: Float) {
        for (s in 0..1) {
            now.fill(0f); for (c in nowSum) c.fill(0f)
            var w = 0f; var sx = 0f; var sy = 0f; var top = 0f
            for (col in s * 6 until s * 6 + 6) {
                val dn = (abs(g.x[col] * 435f - 217.5f) - 67.5f) / 150f
                for (r in 0 until f.rows) {
                    val o = f.idx(col, r)
                    for (ch in 0..2) px[ch] = f.d[o + ch].coerceIn(0f, 1f)
                    val l = max(px[0], max(px[1], px[2])); if (l < 0.03f) continue
                    val q = l * l; top += l; w += q; sx += q * dn; sy += q * g.y[r]
                    val b = if (satOf(px) < 0.25f) BINS else (hueOf(px) * BINS + 0.5f).toInt() % BINS
                    val k = if (b == BINS) q * 0.6f else q                      // a white sparkle does not take the colour away
                    now[b] += k; for (ch in 0..2) nowSum[b][ch] += px[ch] * k
                }
            }
            val k = min(1f, dt * 6f)
            val c = spot[s]
            if (w > 0.02f) { c[0] += (sx / w - c[0]) * k; c[1] += (sy / w - c[1]) * k }
            c[2] += ((top / (6f * f.rows) * 2.5f).coerceIn(0f, 1f) - c[2]) * min(1f, dt * 10f)
            held[s] += dt
            if (w < 0.05f) continue                                            // a dark wall: the last colour stays
            val kc = min(1f, dt * 2.5f)                                         // the colour of a phrase, not of one flash
            for (b in 0..BINS) { hist[s][b] += (now[b] - hist[s][b]) * kc; for (ch in 0..2) sum[s][b][ch] += (nowSum[b][ch] - sum[s][b][ch]) * kc }
            fun score(b: Int) = if (b == BINS) hist[s][b] else hist[s][b] + 0.5f * (hist[s][(b + 1) % BINS] + hist[s][(b + BINS - 1) % BINS])
            var best = 0; for (b in 1..BINS) if (score(b) > score(best)) best = b
            val old = bin[s]
            if (old < 0 || best != old && held[s] > 0.5f && score(best) > 1.5f * score(old)) { bin[s] = best; held[s] = 0f }
            val v = sum[s][bin[s]]
            if (maxOf(v[0], v[1], v[2]) > 1e-3f) rgb[s] = pure(v)
        }
    }

    /** The hue at full brightness and a little cleaner: a coloured filter knows no pale shades. */
    private fun pure(v: FloatArray): Int {
        val mx = maxOf(v[0], v[1], v[2]); val s = satOf(v)
        if (s < 0.25f) return 0xFFFFFF
        val k = min(1f, s * 1.35f) / s
        return rgbInt(FloatArray(3) { 1f - (1f - v[it] / mx) * k })
    }

    private companion object { const val BINS = 12 }
}
