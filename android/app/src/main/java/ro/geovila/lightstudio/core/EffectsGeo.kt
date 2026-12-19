package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val N = NUM_PROFILES
private const val TAU = (2 * PI).toFloat()

/**
 * The twelve profiles as one screen, in real centimetres: x from the middle of the fireplace (the left panel at
 * -217.5 … -67.5 cm, the right one at 67.5 … 217.5 cm, 30 cm between profiles, 135 cm of fireplace in between), y
 * from the bottom of the profiles (0 … 140 cm, one pixel every 5 cm).  Circles are circles and a wave keeps its
 * shape across the fireplace, as it would on a screen with the middle hidden.
 */
abstract class GeoEffect(g: Geometry, seed: Int = 7) : Effect(g, seed) {
    /** profile x in cm, 0 = the middle of the fireplace */
    protected val X = FloatArray(N) { g.x[it] * 435f - 217.5f }
    /** pixel height in cm along the profile */
    protected val Y = FloatArray(g.rows) { g.y[it] * 140f }
    protected val rgb = FloatArray(3)
    /** the fireplace (its opening) and the middle of the wall */
    protected val fireY = 30f
    protected val midY = 70f

    // the music, smoothed: quick to rise, gentle to fall, so nothing jumps or flickers
    protected var bassS = 0f; protected var midS = 0f; protected var highS = 0f; protected var levelS = 0f
    protected fun listen(c: Ctx) {
        fun env(cur: Float, v: Float, att: Float, rel: Float) = cur + (v - cur) * min(1f, c.dt * if (v > cur) att else rel)
        bassS = env(bassS, boost(max(c.a.bass, c.a.sub), c.intensity), 28f, 5f)
        midS = env(midS, boost(c.a.mid, c.intensity), 22f, 5f)
        highS = env(highS, boost(c.a.high, c.intensity), 26f, 7f)
        levelS = env(levelS, boost(c.a.level, c.intensity), 18f, 3f)
    }

    protected fun put(col: Int, r: Int, p: Palette, v: Float, k: Float) {
        if (k <= 0.002f) return
        p.rgb(((v % 1f) + 1f) % 1f, rgb); out.addRgb(col, r, rgb, k)
    }

    protected fun put(c: Ctx, col: Int, r: Int, v: Float, k: Float) = pal(c, col, r, ((v % 1f) + 1f) % 1f, k)

    private var prev: FloatArray? = null
    /** Light that fades instead of going out: what was lit a moment ago stays as a tail. */
    protected fun trail(c: Ctx, perSec: Float) {
        val p = prev ?: FloatArray(out.d.size).also { prev = it }
        val k = exp(-c.dt * perSec)
        for (i in p.indices) { val v = max(out.d[i], p[i] * k); out.d[i] = v; p[i] = v }
    }

    companion object {
        val AURORA = Palette("geo_aurora", "Aurora", intArrayOf(0x00C878, 0x1DE9B6, 0x00B8D4, 0x2962FF, 0x7C4DFF, 0x00C878), true)
        val RETRO = Palette("geo_retro", "Retro", intArrayOf(0xFF00C8, 0x8A2BE2, 0x0050FF, 0xFFE000, 0xFF7A00, 0xFF00C8), true)
        val FLAME = Palette("geo_fire", "Flacără", intArrayOf(0x000000, 0x5A0800, 0xC81E00, 0xFF6A00, 0xFFC040, 0xFFF4D0), false)
        val FROST = Palette("geo_ice", "Gheață", intArrayOf(0x0030FF, 0x00A0FF, 0x80E8FF, 0xFFFFFF), false)
        val GROUPS = listOf(3..7, 8..11, 12..15, 16..19, 20..24, 25..31)
    }
}

/** 1 · Symmetric equaliser: bass by the fireplace, treble at the ends, bars from the floor up, colour by height, peak hold. */
class SpectralMirror(g: Geometry) : GeoEffect(g) {
    private val h = FloatArray(6); private val top = FloatArray(6); private val pk = FloatArray(6); private val hold = FloatArray(6)
    override fun render(c: Ctx) {
        for (k in 0..5) {
            var mx = 0f; for (b in GROUPS[k]) mx = max(mx, c.a.bands[b])
            top[k] = max(mx, top[k] - c.dt * 0.05f)
            val v = boost((mx / max(top[k], 0.2f)).coerceIn(0f, 1f), c.intensity)
            h[k] += (v - h[k]) * min(1f, c.dt * if (v > h[k]) 20f else 8f)
            if (h[k] >= pk[k]) { pk[k] = h[k]; hold[k] = 0.5f } else if (hold[k] > 0f) hold[k] -= c.dt else pk[k] = max(h[k], pk[k] - c.dt * 0.45f)
        }
        for (col in 0 until N) {
            val i = g.inner[col]; val hh = 4f + 136f * h[i]; val ph = 4f + 136f * pk[i]
            for (r in 0 until g.rows) {
                val y = Y[r]
                val body = smoothstep(hh + 5f, hh - 5f, y) * (0.35f + 0.65f * h[i])
                put(c, col, r, 0.05f + y / 140f * 0.7f + g.dist[col] * 0.15f, body + 0.03f)
                val cap = exp(-((y - ph) * (y - ph)) / 18f) * (if (pk[i] > 0.05f) 0.85f else 0f)
                if (cap > 0.02f) out.add(col, r, cap, cap, cap)
            }
        }
    }
}

/** 2 · A ring of light turning around the fireplace: speed from the tempo, size from the bass. */
class CircularOrbit(g: Geometry) : GeoEffect(g) {
    private var ang = 0f; private var w = 0.3f; private var hue = 0f
    override fun render(c: Ctx) {
        listen(c)
        // one turn every two bars at the song's tempo, a little faster when it is loud
        val want = (c.bpm / 60f / 8f) * (0.7f + 0.8f * levelS)
        w += (want - w) * min(1f, c.dt * 2f)
        ang += TAU * w * sdt
        hue += sdt * 0.04f + (if (c.kick) 0.02f else 0f)
        val rx = 130f + 90f * bassS; val ry = 50f + 20f * bassS
        for (col in 0 until N) for (r in 0 until g.rows) {
            val dx = X[col] / rx; val dy = (Y[r] - midY + 5f) / ry
            val e = sqrt(dx * dx + dy * dy)
            val ring = exp(-((e - 1f) * (e - 1f)) / 0.035f)
            if (ring < 0.01f) continue
            val th = atan2(dy, dx)
            // two bright heads opposite each other, each with a tail behind it
            var head = 0f
            for (k in 0..1) { var d = (ang + k * PI.toFloat() - th) % TAU; if (d < 0f) d += TAU; head = max(head, exp(-d * 1.6f)) }
            put(c, col, r, hue + th / TAU * 0.5f, ring * (0.22f + 0.3f * levelS + 0.95f * head))
        }
    }
}

/** 3 · A turning spiral with several coloured arms that tightens and opens with the music, with tails. */
class CosmicVortex(g: Geometry) : GeoEffect(g) {
    private var rot = 0f; private var twist = 2.2f
    override fun render(c: Ctx) {
        listen(c)
        rot += sdt * (0.35f + 0.9f * levelS)
        twist += ((2.0f + 2.8f * bassS) - twist) * min(1f, c.dt * 3f)
        val arms = 4
        for (col in 0 until N) for (r in 0 until g.rows) {
            val dx = X[col]; val dy = (Y[r] - midY) * 1.6f
            val rr = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val th = atan2(dy, dx)
            val ph = arms * (th - rot * TAU) + twist * ln(rr / 60f) * arms
            val arm = 0.5f + 0.5f * cos(ph)
            val k = smoothstep(0.55f, 1f, arm) * (0.35f + 0.65f * levelS) * smoothstep(260f, 90f, rr * (1f - 0.25f * bassS))
            val which = (((ph / TAU) % arms + arms) % arms).toInt()
            put(c, col, r, which / arms.toFloat() + rot * 0.1f, k)
        }
        trail(c, 5f)
    }
}

/** 4 · Rings on water from the middle of the wall: every bass hit throws a new stone. */
class RippleWave(g: Geometry) : GeoEffect(g) {
    private val rings = ArrayList<FloatArray>()      // radius cm, strength, hue
    private var hue = 0f; private var since = 0f
    override fun render(c: Ctx) {
        listen(c); since += c.dt
        if (c.kick || (c.beat && since > 0.9f)) { hue += 0.09f; rings += floatArrayOf(40f, 0.4f + 0.6f * bassS, hue); since = 0f }
        val it = rings.iterator()
        while (it.hasNext()) { val q = it.next(); q[0] += sdt * 170f; q[1] *= exp(-c.dt * 0.7f); if (q[0] > 300f || q[1] < 0.02f) it.remove() }
        while (rings.size > 10) rings.removeAt(0)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val dx = X[col]; val dy = Y[r] - midY
            val d = sqrt(dx * dx + dy * dy)
            put(c, col, r, hue + 0.5f, 0.05f + 0.1f * (0.5f + 0.5f * sin(d * 0.08f - t * 2f)) * levelS)
            for (q in rings) {
                val x = d - q[0]
                // a crest and a softer trough behind it, like a real ripple
                val k = (exp(-(x * x) / 260f) + 0.35f * exp(-((x + 28f) * (x + 28f)) / 360f)) * q[1] * 1.2f
                put(c, col, r, q[2] + d / 600f, k)
            }
        }
    }
}

/** 5 · Light bursts leaving the fireplace for both ends of the wall on every bass hit. */
class BassExplosion(g: Geometry) : GeoEffect(g) {
    private val shells = ArrayList<FloatArray>()    // radius, strength, hue
    private val sparks = ArrayList<FloatArray>()    // x, y, vx, vy, life, hue
    private var hue = 0f; private var glow = 0f
    override fun render(c: Ctx) {
        listen(c)
        if (c.kick) {
            hue += 0.13f; val s = 0.4f + 0.6f * bassS
            shells += floatArrayOf(60f, s, hue); glow = max(glow, s)
            repeat((10 + 18 * s).toInt()) {
                val side = if (rng.nextBoolean()) 1f else -1f
                val a = (rng.nextFloat() - 0.5f) * 1.6f
                val v = (180f + 260f * rng.nextFloat()) * s
                sparks += floatArrayOf(side * 60f, fireY + rng.nextFloat() * 30f, side * v * cos(a), v * sin(a) + 60f, 1f, hue + rng.nextFloat() * 0.15f)
            }
        }
        glow *= exp(-c.dt * 4f)
        shells.removeAll { q -> q[0] += sdt * (520f - q[0]); q[1] *= exp(-c.dt * 2.6f); q[1] < 0.02f }
        sparks.removeAll { p -> p[0] += p[2] * sdt; p[1] += p[3] * sdt; p[3] -= 260f * sdt; p[2] *= exp(-sdt * 1.2f); p[4] -= c.dt * 0.9f; p[4] <= 0f || abs(p[0]) > 240f }
        while (sparks.size > 220) sparks.removeAt(0)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val dx = X[col]; val dy = Y[r] - fireY
            val d = sqrt(dx * dx + dy * dy)
            put(c, col, r, hue, (glow * 0.5f + 0.08f + 0.3f * bassS) * exp(-(d - 67f) * (d - 67f) / 900f))
            for (q in shells) { val x = d - q[0]; put(c, col, r, q[2] + 0.05f, q[1] * exp(-(x * x) / 260f)) }
        }
        for (p in sparks) {
            for (col in 0 until N) {
                val dx = X[col] - p[0]; if (abs(dx) > 30f) continue
                for (r in 0 until g.rows) {
                    val dy = Y[r] - p[1]
                    val k = p[4] * exp(-(dx * dx) / 200f - (dy * dy) / 30f)
                    if (k > 0.02f) { put(c, col, r, p[5], k); out.add(col, r, k * 0.3f, k * 0.3f, k * 0.3f) }
                }
            }
        }
    }
}

/** 6 · Northern lights: slow organic curtains in emerald, turquoise, blue and violet. */
class AuroraCurtains(g: Geometry) : GeoEffect(g, 11) {
    override fun render(c: Ctx) {
        listen(c)
        val tt = t * 0.6f
        for (col in 0 until N) {
            val x = X[col] / 130f
            // the lower edge of the curtain waves slowly along the whole wall
            val edge = 20f + 45f * fbm(x * 0.8f + tt * 0.07f, tt * 0.05f, 1.3f)
            val rays = 0.55f + 0.45f * fbm(x * 3.2f + tt * 0.12f, tt * 0.09f, 4.1f)
            val hueV = fbm(x * 0.5f - tt * 0.04f, tt * 0.03f, 7.7f)
            for (r in 0 until g.rows) {
                val y = Y[r]
                val k = smoothstep(edge - 6f, edge + 10f, y) * exp(-(y - edge) / (70f + 30f * levelS)) * rays
                put(col, r, AURORA, hueV * 1.2f + y / 500f, k * (0.55f + 0.35f * levelS))
            }
        }
    }
}

/** 7 · Drops falling down each profile on their own, at different speeds, with fading tails. */
class DigitalRainFx(g: Geometry) : GeoEffect(g, 13) {
    private val drops = ArrayList<FloatArray>()     // col, y cm, speed cm/s, tail cm
    override fun render(c: Ctx) {
        listen(c)
        val rate = (3f + 9f * levelS + 6f * highS) * c.speed
        var n = rate * c.dt; while (n > 0f) { if (rng.nextFloat() < n) drops += floatArrayOf(rng.nextInt(N).toFloat(), 150f, 25f + 70f * rng.nextFloat(), 20f + 40f * rng.nextFloat()); n -= 1f }
        drops.removeAll { d -> d[1] -= d[2] * sdt * (0.7f + 0.8f * levelS); d[1] < -d[3] - 5f }
        while (drops.size > 90) drops.removeAt(0)
        for (d in drops) {
            val col = d[0].toInt()
            for (r in 0 until g.rows) {
                val y = Y[r]; val b = y - d[1]
                if (b < -4f || b > d[3]) continue
                val head = exp(-(b * b) / 12f)
                val tail = if (b > 0f) exp(-b / (d[3] * 0.35f)) else 0f
                put(c, col, r, 0.3f + b / 150f + col * 0.02f, 0.9f * max(head, tail))
                if (head > 0.1f) out.add(col, r, head * 0.45f, head * 0.45f, head * 0.45f)
            }
        }
    }
}

/** 8 · A sine wave travelling over the whole wall; the music sets how high and how fast. */
class MusicWave(g: Geometry) : GeoEffect(g) {
    private var ph = 0f; private var amp = 20f
    override fun render(c: Ctx) {
        listen(c)
        ph += sdt * TAU * (0.25f + 0.5f * levelS + 0.15f * c.bpm / 120f)
        amp += ((14f + 52f * max(bassS, levelS)) - amp) * min(1f, c.dt * 6f)
        for (col in 0 until N) {
            val yc = midY + amp * sin(X[col] / 435f * TAU * 1.5f - ph)
            for (r in 0 until g.rows) {
                val d = Y[r] - yc
                val line = exp(-(d * d) / (40f + 60f * midS))
                val glow = 0.12f * exp(-(d * d) / 900f)
                put(c, col, r, X[col] / 435f + t * 0.03f, line + glow)
            }
        }
    }
}

/** 9 · Two waves of different colours, half a turn apart, crossing like a DNA spiral in motion. */
class DoubleHelix(g: Geometry) : GeoEffect(g) {
    private var ph = 0f
    override fun render(c: Ctx) {
        listen(c)
        ph += sdt * TAU * (0.2f + 0.45f * levelS)
        val amp = 30f + 28f * bassS
        for (col in 0 until N) {
            val a = X[col] / 435f * TAU * 2f - ph
            for (s in 0..1) {
                val phase = a + s * PI.toFloat()
                val yc = midY + amp * sin(phase)
                val front = 0.5f + 0.5f * cos(phase)       // the strand in front is brighter, the one behind dimmer
                for (r in 0 until g.rows) {
                    val d = Y[r] - yc
                    put(c, col, r, s * 0.5f + t * 0.02f, (0.25f + 0.75f * front) * exp(-(d * d) / 50f))
                }
            }
            // the rungs between the strands, faint
            val y0 = midY - amp * abs(sin(a)); val y1 = midY + amp * abs(sin(a))
            val rung = 0.5f + 0.5f * cos(a * 4f)
            for (r in 0 until g.rows) if (Y[r] in y0..y1) put(c, col, r, 0.25f, 0.08f * rung * (0.5f + levelS))
        }
    }
}

/** 10 · Heartbeat: a double pulse (lub-dub) on every beat, leaving the middle for both ends of the wall. */
class HeartPulse(g: Geometry) : GeoEffect(g) {
    private val fronts = ArrayList<FloatArray>()    // distance cm, strength
    private var second = -1f; private var core = 0f
    override fun render(c: Ctx) {
        listen(c)
        if (c.beat) { fronts += floatArrayOf(60f, 0.6f + 0.4f * bassS); second = 60f / c.bpm * 0.28f; core = 1f }
        if (second > 0f) { second -= c.dt; if (second <= 0f) { fronts += floatArrayOf(60f, 0.4f + 0.3f * bassS); core = max(core, 0.7f) } }
        core *= exp(-c.dt * 5f)
        fronts.removeAll { f -> f[0] += sdt * 230f; f[1] *= exp(-c.dt * 1.1f); f[0] > 260f || f[1] < 0.02f }
        for (col in 0 until N) {
            val d = abs(X[col])
            for (r in 0 until g.rows) {
                val vy = exp(-((Y[r] - midY) * (Y[r] - midY)) / 2600f)
                var k = core * 0.35f * exp(-(d - 67f) * (d - 67f) / 800f)
                for (f in fronts) { val x = d - f[0]; k += f[1] * exp(-(x * x) / 500f) }
                put(c, col, r, 0.05f + 0.1f * vy, k * (0.6f + 0.4f * vy))
            }
        }
    }
}

/** 11 · Disco 80s: an equaliser with waves and pulses in magenta, violet, electric blue, yellow and orange. */
class Disco80s(g: Geometry) : GeoEffect(g) {
    private val h = FloatArray(6); private val top = FloatArray(6)
    private val pulses = ArrayList<FloatArray>()
    private var hue = 0f
    override fun render(c: Ctx) {
        listen(c)
        for (k in 0..5) {
            var mx = 0f; for (b in GROUPS[k]) mx = max(mx, c.a.bands[b])
            top[k] = max(mx, top[k] - c.dt * 0.05f)
            val v = boost((mx / max(top[k], 0.2f)).coerceIn(0f, 1f), c.intensity)
            h[k] += (v - h[k]) * min(1f, c.dt * if (v > h[k]) 30f else 8f)
        }
        if (c.beat) { hue += 0.2f; pulses += floatArrayOf(60f, 0.5f + 0.5f * bassS, hue) }
        pulses.removeAll { p -> p[0] += sdt * 200f; p[1] *= exp(-c.dt * 1.6f); p[0] > 260f }
        hue += sdt * 0.03f
        for (col in 0 until N) {
            val bar = 5f + 90f * h[g.inner[col]]
            val wave = 110f + 14f * sin(X[col] * 0.03f - t * 3f)
            for (r in 0 until g.rows) {
                val y = Y[r]
                put(col, r, RETRO, hue + y / 300f, smoothstep(bar + 3f, bar - 3f, y) * (0.4f + 0.6f * h[g.inner[col]]))
                put(col, r, RETRO, hue + 0.4f + X[col] / 900f, exp(-((y - wave) * (y - wave)) / 30f) * (0.3f + 0.6f * highS))
                for (p in pulses) { val x = abs(X[col]) - p[0]; put(col, r, RETRO, p[2], 0.45f * p[1] * exp(-(x * x) / 400f)) }
            }
        }
    }
}

/** 12 · Shooting stars crossing the wall on different paths – flat and diagonal – each with its tail. */
class ShootingStars(g: Geometry) : GeoEffect(g, 17) {
    private val stars = ArrayList<FloatArray>()     // x, y, vx, vy, tail cm, hue, life
    override fun render(c: Ctx) {
        listen(c)
        val rate = (1.2f + 3f * levelS + 2.5f * highS) * c.speed
        if (rng.nextFloat() < rate * c.dt || (c.kick && stars.size < 4)) {
            val dir = if (rng.nextBoolean()) 1f else -1f
            val a = (rng.nextFloat() - 0.5f) * 0.9f
            val v = 160f + 220f * rng.nextFloat() + 120f * levelS
            stars += floatArrayOf(-dir * 240f, 20f + 110f * rng.nextFloat(), dir * v * cos(a), v * sin(a) - 25f, 90f + 90f * rng.nextFloat(), rng.nextFloat(), 1f)
        }
        stars.removeAll { s -> s[0] += s[2] * sdt; s[1] += s[3] * sdt; abs(s[0]) > 330f || s[1] < -40f || s[1] > 180f }
        while (stars.size > 14) stars.removeAt(0)
        for (s in stars) {
            val slope = s[3] / s[2]; val dir = if (s[2] > 0f) 1f else -1f
            for (col in 0 until N) {
                val behind = (s[0] - X[col]) * dir                  // cm behind the head, along the path
                if (behind < -12f || behind > s[4]) continue
                val yl = s[1] + (X[col] - s[0]) * slope
                val fade = if (behind < 0f) exp(-(behind * behind) / 40f) else exp(-behind / (s[4] * 0.45f))
                for (r in 0 until g.rows) {
                    val dy = Y[r] - yl
                    val k = fade * exp(-(dy * dy) / 26f)
                    if (k < 0.01f) continue
                    put(c, col, r, s[5] + behind / 400f, k)
                    val head = k * exp(-(behind * behind) / 300f)
                    out.add(col, r, head * 0.6f, head * 0.6f, head * 0.7f)
                }
            }
        }
    }
}

/** 13 · Fire rising from the bottom, blue ice falling from the top and melting where they meet. */
class FireIce(g: Geometry) : GeoEffect(g, 19) {
    private val ice = ArrayList<FloatArray>()       // col, y, speed, life
    override fun render(c: Ctx) {
        listen(c)
        val flame = 35f + 35f * levelS + 25f * bassS
        if (rng.nextFloat() < (2f + 6f * highS) * c.dt * c.speed) ice += floatArrayOf(rng.nextInt(N).toFloat(), 142f, 18f + 25f * rng.nextFloat(), 1f)
        ice.removeAll { p ->
            p[1] -= p[2] * sdt
            if (p[1] < flame + 15f) p[3] -= c.dt * 2.5f       // melting above the flames
            p[3] <= 0f || p[1] < 0f
        }
        while (ice.size > 60) ice.removeAt(0)
        for (col in 0 until N) {
            val x = X[col]
            for (r in 0 until g.rows) {
                val y = Y[r]
                val n = fbm(x * 0.03f, y * 0.04f - t * 1.6f * c.speed, t * 0.3f)
                val heat = ((1f - y / (flame * (0.8f + 0.5f * n))) * (0.7f + 0.5f * n)).coerceIn(0f, 1f)
                if (heat > 0.02f) put(col, r, FLAME, heat * 0.95f, 0.25f + 0.75f * heat)
                // a cold glow along the top, breathing with the treble
                val frost = smoothstep(95f, 140f, y) * (0.08f + 0.18f * highS) * (0.6f + 0.4f * fbm(x * 0.02f + t * 0.1f, y * 0.05f, 2f))
                put(col, r, FROST, 0.3f, frost)
            }
        }
        for (p in ice) {
            val col = p[0].toInt()
            for (r in 0 until g.rows) {
                val b = Y[r] - p[1]
                if (b < -5f || b > 30f) continue
                val k = p[3] * (if (b < 0f) exp(-(b * b) / 8f) else exp(-b / 9f))
                put(col, r, FROST, 0.75f - b / 60f, k)
            }
        }
    }
}

/** 14 · A galaxy: stars orbiting the middle of the wall at different radii and speeds, in two arms. */
class GalaxySpin(g: Geometry) : GeoEffect(g, 23) {
    private val stars = Array(70) { i ->
        val r = 70f + 160f * sqrt(Random1.f(i * 3 + 1))
        floatArrayOf(r, (i % 2) * PI.toFloat() + ln(r / 70f) * 1.8f + (Random1.f(i * 3 + 2) - 0.5f) * 0.9f, 0.5f + 0.5f * Random1.f(i * 3 + 3))
    }
    private var spin = 0f
    override fun render(c: Ctx) {
        listen(c)
        spin += sdt * (0.12f + 0.35f * levelS)
        for (col in 0 until N) for (r in 0 until g.rows) {
            // the core shines behind the fireplace: only its glow reaches the inner profiles
            val dx = X[col]; val dy = (Y[r] - midY) * 2f
            val d = sqrt(dx * dx + dy * dy)
            put(c, col, r, 0.1f, (0.18f + 0.3f * bassS) * exp(-(d - 60f).coerceAtLeast(0f) / 45f))
        }
        for (s in stars) {
            // inner stars go round faster than outer ones
            val a = s[1] + spin * TAU * (70f / s[0]).let { sqrt(it) }
            val sx = s[0] * cos(a); val sy = midY + s[0] * 0.42f * sin(a)
            if (abs(sx) < 55f) continue
            for (col in 0 until N) {
                val dx = X[col] - sx; if (abs(dx) > 26f) continue
                for (r in 0 until g.rows) {
                    val dy = Y[r] - sy
                    val k = s[2] * exp(-(dx * dx) / 110f - (dy * dy) / 22f) * (0.5f + 0.5f * levelS + 0.2f)
                    if (k > 0.01f) put(c, col, r, 0.15f + s[0] / 400f, k)
                }
            }
        }
        trail(c, 4f)
    }
}

/** Fixed pseudo-random numbers 0..1 (the galaxy is the same every time it starts). */
private object Random1 { fun f(i: Int): Float { var x = i * 374761393 + 668265263; x = (x xor (x ushr 13)) * 1274126177; return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777216f } }

object GeoEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("spectral_mirror", "Spectral Mirror", "screen", "rainbow", setOf("calm", "groove", "peak", "build")) { SpectralMirror(it) },
        EffectInfo("circular_orbit", "Circular Orbit", "screen", "neon", setOf("groove", "build", "peak")) { CircularOrbit(it) },
        EffectInfo("cosmic_vortex", "Cosmic Vortex", "screen", "cosmos", setOf("groove", "peak", "build")) { CosmicVortex(it) },
        EffectInfo("ripple_effect", "Ripple Effect", "screen", "ocean", setOf("calm", "groove", "peak")) { RippleWave(it) },
        EffectInfo("bass_explosion", "Bass Explosion", "screen", "festival", setOf("peak", "drop")) { BassExplosion(it) },
        EffectInfo("aurora_curtains", "Aurora Borealis", "screen", "aurora", setOf("calm", "groove")) { AuroraCurtains(it) },
        EffectInfo("rain_fx", "Digital Rain", "screen", "aurora", setOf("calm", "groove")) { DigitalRainFx(it) },
        EffectInfo("music_wave", "Music Wave", "screen", "rainbow", setOf("calm", "groove", "build")) { MusicWave(it) },
        EffectInfo("double_helix", "Double Helix", "screen", "neon", setOf("calm", "groove", "build")) { DoubleHelix(it) },
        EffectInfo("heart_pulse", "Heartbeat", "screen", "party", setOf("calm", "groove", "peak")) { HeartPulse(it) },
        EffectInfo("disco_80s", "Disco 80s", "screen", "synth", setOf("groove", "peak", "build")) { Disco80s(it) },
        EffectInfo("shooting_stars", "Shooting Stars", "screen", "cosmos", setOf("calm", "groove", "peak")) { ShootingStars(it) },
        EffectInfo("fire_ice", "Fire & Ice", "screen", "fire", setOf("calm", "groove", "peak")) { FireIce(it) },
        EffectInfo("galaxy_spin", "Galaxy", "screen", "cosmos", setOf("calm", "groove", "build")) { GalaxySpin(it) },
    )
}
