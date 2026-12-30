package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/** What the panels do while a crescendo grows. */
enum class Climb(val label: String) { ROCKETS("Rachete"), TURBINE("Turbină"), GATHER("Strângere"), LADDER("Scară de lumină") }

/**
 * The great picture of a crescendo: light that runs quicker and quicker, fills more and more of the wall and is squeezed
 * together at the very end, so that the drop can throw it apart.  It never blinks: what grows is the speed, the amount and the light.
 */
class Ascent(private val g: Geometry, seed: Int) {
    private val rng = Random(seed); private var flow = 0f; private val a = FloatArray(3); private val b = FloatArray(3)
    var kind = Climb.ROCKETS; private set
    /** Another crescendo begins. */
    fun begin() { kind = Climb.entries.filter { it != kind }.random(rng); flow = 0f }

    /** [k] 0..1 = how much of it is seen, [grown] 0..1 = how far the crescendo has got, [spb] = seconds a beat. */
    fun paint(mix: Frame, k: Float, grown: Float, spb: Float, main: Int, second: Int, dt: Float) {
        val q = (grown / HEARD).coerceIn(0f, 1f); flow += dt / spb.coerceIn(0.3f, 1f) * (0.25f + 1.45f * q.pow(1.5f)); if (k < 0.01f) return
        for ((rgb, c) in arrayOf(main to a, second to b)) { val w = eyeGain(rgb); for (ch in 0..2) c[ch] = (rgb shr (16 - 8 * ch) and 255) / 255f * w }
        val edge = 0.15f + 1.05f * q; val squeeze = smoothstep(0.82f, 1f, grown); val half = 1.25f + (0.42f - 1.25f) * squeeze; val light = 0.72f + 0.28f * q; val under = 0.03f + 0.12f * q * q
        for (c in 0 until NUM_PROFILES) for (r in 0 until g.rows) { val y = g.y[r]; val d = g.dist[c]; var x = 0f; var z = 0f
            when (kind) {
                // one light after the other shoots up, from the fireplace outwards; each has a tail, and there are soon two on the way
                Climb.ROCKETS -> for (n in 0..1) { val t = flow - g.inner[c] / 6f + 0.5f * n; val at = (t - floor(t)) * 1.45f; val tail = at - y; val v = (if (tail >= 0f) exp(-tail / (0.13f + 0.2f * q)) else exp(tail / 0.03f)) * (if (n == 0) 1f else smoothstep(0.35f, 0.6f, q)); if (Math.floorMod(floor(t).toInt() + n, 2) == 0) x = max(x, v) else z = max(z, v) }
                // arms that turn around the middle of the wall and reach further and further out
                Climb.TURBINE -> { val u = 2.3f * (g.x[c] - 0.5f); val w = y - 0.5f; val far = hypot(u, w) / 1.25f; val t = 2f * atan2(w, u) / TAU - flow + 0.5f * far; val v = (0.5f + 0.5f * cos(TAU * t)).pow(2.6f) * smoothstep(edge + 0.12f, edge - 0.1f, far); if (Math.floorMod(floor(t + 0.5f).toInt(), 2) == 0) x = v else z = v }
                // rings run from the ends of the wall together into its middle
                Climb.GATHER -> { val t = flow + 1.1f * d + 0.55f * abs(2f * y - 1f); x = (0.5f + 0.5f * cos(TAU * t)).pow(3f); z = (0.5f + 0.5f * cos(TAU * (t - 0.5f))).pow(3f) * smoothstep(0.2f, 0.6f, q) }
                // steps of light that climb from panel to panel, the ones below stay lit
                Climb.LADDER -> { val t = 1.6f * y + 0.8f * d - flow; val v = t - floor(t); val step = smoothstep(0f, 0.1f, v) * smoothstep(0.62f, 0.5f, v); val on = smoothstep(edge + 0.06f, edge - 0.06f, y); if (Math.floorMod(floor(t).toInt(), 2) == 0) x = step * on else z = step * on }
            }
            val gate = smoothstep(half + 0.12f, half - 0.12f, abs(2f * y - 1f)); val floorLight = under * smoothstep(edge + 0.05f, edge - 0.05f, y)
            val lit = max(floorLight, min(1f, max(x, z) * light)) * (if (squeeze > 0f) gate else 1f); val share = z / (x + z + 0.02f); val o = 3 * (c * g.rows + r)
            for (ch in 0..2) mix.d[o + ch] += (((if (share > 0.5f) b[ch] else a[ch]) * lit).coerceAtMost(1f) - mix.d[o + ch]) * k }
    }
    private companion object { const val TAU = (2 * PI).toFloat()
        /** By ear a crescendo is seldom told further than this before the drop is there: by then all of it has to be seen. */
        const val HEARD = 0.65f }
}

/** The colour opposite to it; opposite to blue the eye wants amber and not a pale yellow. */
fun opposite(rgb: Int): Int { val h = 360f * hueOf(floatArrayOf((rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f)); var o = (h + 180f) % 360f; if (o in 44f..76f) o = 40f
    return FixtureDmx.fullBright(rgbInt(hsv(o / 360f, 1f, 1f, FloatArray(3)))) }
/** The next one on the circle: the same family, another shade. */
fun neighbour(rgb: Int): Int { val h = hueOf(floatArrayOf((rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f)); return FixtureDmx.fullBright(rgbInt(hsv((h + 0.08f) % 1f, 1f, 1f, FloatArray(3)))) }
/** Amber and yellow: the colour of the lamps in the room, so a beam of it is lost between them. */
fun faintByDay(rgb: Int): Boolean { val c = floatArrayOf((rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f); return satOf(c) > 0.3f && 360f * hueOf(c) in 20f..70f }
/** 0..1: how red it is.  In a dark room the eye hardly sees red: such a beam needs all the light there is. */
fun redness(rgb: Int): Float { val r = (rgb shr 16 and 255) / 255f; val g = (rgb shr 8 and 255) / 255f; val b = (rgb and 255) / 255f; if (r < 0.3f) return 0f; return 1f - smoothstep(0.18f, 0.4f, max(g, b) / r) }
