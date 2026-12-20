package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val N = NUM_PROFILES
private const val TAU = (2 * PI).toFloat()

/**
 * Signature FX: the wall as one 2-D picture in real centimetres (see [GeoEffect]).  The profiles are 30 cm apart but
 * their pixels only 5 cm, so a fine line drawn as on a screen would fall between two profiles and vanish.  Here every
 * profile stands for the 30 cm strip around it: a ring lights a profile when it passes anywhere through its strip, and
 * fields are averaged over the strip.  Circles stay circles (same centimetres both ways) and never break up.
 *
 * The music is felt in three parts – bass, mids, highs – each with its own job, plus the beat and the energy of the
 * song over the last seconds ([energy]), so a quiet verse and a loud chorus look different without anything jumping.
 */
abstract class SignatureEffect(g: Geometry, seed: Int = 29) : GeoEffect(g, seed) {
    protected val half = 15f
    protected var energy = 0f
    protected val rgbB = FloatArray(3)

    protected fun feel(c: Ctx) {
        listen(c)
        energy += (levelS - energy) * min(1f, c.dt * 0.25f)
    }

    /** Distance from the ring of radius [rr] around ([cx], [cy]) to the strip of profile [col] at height [y]. */
    protected fun ringGap(col: Int, y: Float, cx: Float, cy: Float, rr: Float): Float {
        val dy = y - cy
        val x0 = X[col] - half - cx; val x1 = X[col] + half - cx
        val near = if (x0 <= 0f && x1 >= 0f) 0f else min(abs(x0), abs(x1))
        val far = max(abs(x0), abs(x1))
        val dMin = sqrt(near * near + dy * dy); val dMax = sqrt(far * far + dy * dy)
        return when { rr < dMin -> dMin - rr; rr > dMax -> rr - dMax; else -> 0f }
    }

    /** A field averaged over the strip of a profile (three samples, -10, 0, +10 cm). */
    protected fun strip(col: Int, f: (Float) -> Float): Float = (f(X[col] - 10f) + f(X[col]) + f(X[col] + 10f)) / 3f

    /** Mix of two palette colours, written to the pixel with strength [k]. */
    protected fun putMix(col: Int, r: Int, p: Palette, v0: Float, v1: Float, m: Float, k: Float) {
        if (k <= 0.002f) return
        p.rgb(((v0 % 1f) + 1f) % 1f, rgb); p.rgb(((v1 % 1f) + 1f) % 1f, rgbB)
        val a = m.coerceIn(0f, 1f)
        out.add(col, r, (rgb[0] + (rgbB[0] - rgb[0]) * a) * k, (rgb[1] + (rgbB[1] - rgb[1]) * a) * k, (rgb[2] + (rgbB[2] - rgb[2]) * a) * k)
    }

    companion object {
        val GOLD = Palette("sig_gold", "Aur", intArrayOf(0x000000, 0x1C0E00, 0x5C3400, 0xA86E08, 0xE8A820, 0xFFD45A, 0xFFF4D6), false)
    }
}

/** Gravity Rings: rings around the middle of the wall; every kick drops a stone that slows as it climbs out of the well. */
class GravityRings(g: Geometry) : SignatureEffect(g) {
    private val rings = ArrayList<FloatArray>()     // radius, strength, hue
    private var hue = 0f; private var ph = 0f
    override fun render(c: Ctx) {
        feel(c)
        if (c.kick) { hue += 0.07f; rings += floatArrayOf(35f, 0.45f + 0.55f * bassS, hue) }
        rings.removeAll { q -> q[0] += sdt * 300f * (1f - q[0] / 420f).coerceAtLeast(0.22f); q[1] *= exp(-c.dt * 0.75f); q[0] > 320f || q[1] < 0.02f }
        while (rings.size > 9) rings.removeAt(0)
        ph = (ph + sdt * c.bpm / 60f / 4f) % 1f              // the standing rings breathe outwards once a bar
        hue += sdt * 0.01f
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            var k = 0f
            for (s in 0..3) {
                val rr = 85f + (s + ph) * 45f
                val gp = ringGap(col, y, 0f, midY, rr)
                k += exp(-(gp * gp) / 90f) * (0.16f + 0.36f * bassS) * (1f - (s + ph) / 4f)
            }
            put(c, col, r, hue + 0.35f + midS * 0.15f, k)
            for (q in rings) {
                val gp = ringGap(col, y, 0f, midY, q[0])
                val kk = exp(-(gp * gp) / 110f) * q[1] * 1.2f
                if (kk < 0.01f) continue
                // the treble sparkles on the rings, the same on both panels
                val sp = 1f + highS * 0.6f * (noise3(abs(X[col]) * 0.05f, y * 0.2f, t * 5f) - 0.4f)
                put(c, col, r, q[2] + q[0] / 900f, kk * sp)
            }
        }
        trail(c, 6f)
    }
}

/** Black Hole: light spirals in towards the middle, gathers, and is thrown back out as a ring on a strong kick or a drop. */
class BlackHole(g: Geometry) : SignatureEffect(g) {
    private val shells = ArrayList<FloatArray>()
    private var phi = 0f; private var charge = 0f
    override fun render(c: Ctx) {
        feel(c)
        phi += sdt * (0.35f + 0.9f * levelS)
        charge = min(1f, charge + c.dt * (0.08f + 0.3f * levelS))
        if ((c.kick && charge > 0.55f && bassS > 0.45f) || c.drop) { shells += floatArrayOf(75f, 0.4f + 0.6f * charge); charge = 0.1f }
        shells.removeAll { s -> s[0] += sdt * (240f + s[0] * 0.8f); s[1] *= exp(-c.dt * 1.4f); s[0] > 340f || s[1] < 0.02f }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            val arm = strip(col) { x ->
                val dx = x; val dy = y - midY
                val rr = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                val a = 0.5f + 0.5f * cos(3f * atan2(dy, dx) + 6f * ln(rr / 75f) + phi * TAU)
                a * a * a * smoothstep(280f, 85f, rr)
            }
            val dx = X[col]; val dy = y - midY; val d = sqrt(dx * dx + dy * dy)
            // the hot rim just outside the dark middle, brighter as the hole fills up
            val rim = exp(-((d - 80f) * (d - 80f)) / 500f) * (0.15f + 0.45f * bassS + 0.3f * charge)
            put(c, col, r, 0.75f - d / 500f, arm * (0.25f + 0.55f * charge + 0.3f * midS) + rim)
            for (s in shells) {
                val gp = ringGap(col, y, 0f, midY, s[0])
                val k = exp(-(gp * gp) / 120f) * s[1]
                if (k > 0.01f) { put(c, col, r, 0.1f, k); out.add(col, r, k * 0.25f, k * 0.25f, k * 0.25f) }
            }
        }
        trail(c, 5f)
    }
}

/** Double Helix (Signature): two luminous spirals turning in opposite directions, white where they cross. */
class CounterSpirals(g: Geometry) : SignatureEffect(g) {
    private var rot = 0f; private var hue = 0f
    override fun render(c: Ctx) {
        feel(c)
        rot += sdt * (0.12f + 0.45f * levelS)
        hue += sdt * 0.02f + (if (c.beat) 0.01f else 0f)
        val tight = 2.6f + 1.4f * bassS
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            var k1 = 0f; var k2 = 0f
            for (o in floatArrayOf(-10f, 0f, 10f)) {
                val dx = X[col] + o; val dy = y - midY
                val rr = sqrt(dx * dx + dy * dy).coerceAtLeast(1f); val th = atan2(dy, dx); val lr = ln(rr / 60f)
                val fade = smoothstep(290f, 80f, rr)
                k1 += smoothstep(0.72f, 1f, 0.5f + 0.5f * cos(2f * (th - rot * TAU) + tight * lr)) * fade
                k2 += smoothstep(0.72f, 1f, 0.5f + 0.5f * cos(2f * (th + rot * TAU) - tight * lr)) * fade
            }
            k1 /= 3f; k2 /= 3f
            val lvl = 0.35f + 0.65f * levelS
            put(c, col, r, hue, k1 * lvl)
            put(c, col, r, hue + 0.5f, k2 * lvl)
            val x = k1 * k2 * (1.2f + highS)
            if (x > 0.01f) out.add(col, r, x, x, x)
        }
        trail(c, 7f)
    }
}

/** Quantum Field: organic energy fields folding into each other; bass gives contrast, mids colour, highs a fine shimmer. */
class QuantumField(g: Geometry) : SignatureEffect(g, 31) {
    private var flow = 0f
    override fun render(c: Ctx) {
        feel(c)
        flow += sdt * (0.05f + 0.12f * levelS)
        val lo = 0.42f - 0.12f * bassS
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            var v = 0f; var w = 0f
            for (o in floatArrayOf(-10f, 0f, 10f)) {
                val p = (X[col] + o) / 95f; val q = y / 95f
                val w1 = fbm(p + flow, q, flow * 0.7f + 3f, 2); val w2 = fbm(p + 5.2f, q + 1.3f - flow, flow * 0.6f, 2)
                v += fbm(p + 1.7f * w1, q + 1.7f * w2, flow * 1.3f, 3); w += w1
            }
            v /= 3f; w /= 3f
            val k = smoothstep(lo, 0.72f, v)
            val shimmer = 1f + highS * 0.5f * (noise3(abs(X[col]) * 0.08f, y * 0.25f, t * 7f) - 0.5f)
            put(c, col, r, w * 1.1f + flow * 0.3f + midS * 0.12f, (0.05f + 0.95f * k) * (0.35f + 0.55f * levelS + 0.1f * energy) * shimmer)
        }
    }
}

/** Liquid Gold: molten gold flowing over a dark wall; the bass pushes the flow, the treble throws glints. */
class LiquidGold(g: Geometry) : SignatureEffect(g, 37) {
    private var flow = 0f
    override fun render(c: Ctx) {
        feel(c)
        flow += sdt * (0.12f + 0.35f * levelS + 0.25f * bassS)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            val f = strip(col) { x ->
                val p = x / 130f; val q = y / 75f
                fbm(p * 1.2f + 1.4f * fbm(p, q - flow * 0.35f, 2f, 2), q - flow, 7f, 3)
            }
            val body = smoothstep(0.44f, 0.68f, f)
            val shine = smoothstep(0.64f, 0.76f, f)
            // glints that come and go slowly (no sparkle-flicker)
            val glint = highS * smoothstep(0.62f, 0.9f, noise3(abs(X[col]) * 0.09f + flow * 0.8f, y * 0.22f, t * 1.2f)) * 0.9f
            put(col, r, GOLD, (0.15f + 0.65f * body + 0.2f * shine).coerceAtMost(0.98f), (0.08f + 0.92f * body) * (0.55f + 0.45f * levelS))
            val gl = glint * body                    // glints only on the gold itself
            if (gl > 0.02f) out.add(col, r, gl, gl * 0.85f, gl * 0.5f)
        }
    }
}

/** Interference: two circular wave sources, one in each panel, adding and cancelling where they meet. */
class Interference(g: Geometry) : SignatureEffect(g) {
    private var ph = 0f; private var lam = 70f; private var hue = 0f
    override fun render(c: Ctx) {
        feel(c)
        ph += sdt * TAU * (c.bpm / 60f) * 0.5f                    // a crest every two beats
        lam += ((75f - 28f * bassS) - lam) * min(1f, c.dt * 2f)
        hue += sdt * 0.015f
        val sy = midY + 18f * sin(t * 0.25f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            val v = strip(col) { x ->
                val d1 = sqrt((x + 142f) * (x + 142f) + (y - sy) * (y - sy)); val d2 = sqrt((x - 142f) * (x - 142f) + (y - sy) * (y - sy))
                val w = (cos(TAU * d1 / lam - ph) + cos(TAU * d2 / lam - ph)) * 0.5f
                w * w
            }
            put(c, col, r, hue + abs(X[col]) / 900f + y / 700f, v * (0.5f + 0.45f * levelS + 0.15f * energy) + 0.04f)
        }
    }
}

/** Wormhole: rings rushing towards you out of a deep middle, with a slow twist; a kick pushes you forward. */
class Wormhole(g: Geometry) : SignatureEffect(g) {
    private var z = 0f; private var rot = 0f; private var push = 0f
    override fun render(c: Ctx) {
        feel(c)
        if (c.kick) push = min(1.5f, push + 0.5f * bassS + 0.2f)
        push *= exp(-c.dt * 2.5f)
        z += sdt * (0.25f + 0.6f * levelS + push)
        rot += sdt * (0.06f + 0.35f * midS)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            var ring = 0f; var stripe = 0f; var u = 0f
            for (o in floatArrayOf(-10f, 0f, 10f)) {
                val dx = X[col] + o; val dy = y - midY
                val rr = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                val uu = ln(rr / 40f); u += uu
                ring += (0.5f + 0.5f * cos(TAU * (uu * 2.2f - z))).pow(6f)
                stripe += (0.5f + 0.5f * cos(6f * atan2(dy, dx) + uu * 4f - rot * TAU)).pow(4f)
            }
            ring /= 3f; stripe /= 3f; u /= 3f
            val depth = smoothstep(0.3f, 1.6f, u)                     // darker deep in the middle
            val k = (ring * (0.75f + 0.25f * stripe) + stripe * 0.15f) * depth * (0.65f + 0.45f * levelS)
            put(c, col, r, u * 0.25f - z * 0.08f, k)
            val hi = ring * highS * 0.3f * depth
            if (hi > 0.01f) out.add(col, r, hi, hi, hi)
        }
        trail(c, 8f)
    }
}

/** Magnetic Field: the curved field lines between two poles, with light flowing along them. */
class MagneticField(g: Geometry) : SignatureEffect(g) {
    private var flow = 0f; private var strength = 0.3f
    override fun render(c: Ctx) {
        feel(c)
        flow += sdt * (0.25f + 0.8f * levelS)
        strength += ((0.3f + 0.7f * max(bassS, levelS)) - strength) * min(1f, c.dt * 4f)
        val a = 125f + 30f * sin(t * 0.17f); val cy = midY + 12f * sin(t * 0.23f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            var line = 0f; var dash = 0f; var psi = 0f
            for (o in floatArrayOf(-10f, 0f, 10f)) {
                val x = X[col] + o
                val t1 = atan2(y - cy, x + a); val t2 = atan2(y - cy, x - a)
                val p = t1 - t2; psi += p
                line += (0.5f + 0.5f * cos(8f * p)).pow(4f)
                val r1 = sqrt((x + a) * (x + a) + (y - cy) * (y - cy)).coerceAtLeast(1f); val r2 = sqrt((x - a) * (x - a) + (y - cy) * (y - cy)).coerceAtLeast(1f)
                dash += 0.5f + 0.5f * cos(ln(r1 / r2) * 5f - flow * TAU)
            }
            line /= 3f; dash /= 3f; psi /= 3f
            val pole = (exp(-((X[col] + a) * (X[col] + a) + (y - cy) * (y - cy)) / 1600f) + exp(-((X[col] - a) * (X[col] - a) + (y - cy) * (y - cy)) / 1600f)) * (0.2f + 0.6f * bassS)
            put(c, col, r, abs(psi) / PI.toFloat() * 0.5f + midS * 0.1f + t * 0.01f, line * (0.35f + 0.65f * dash) * (0.3f + strength) + pole)
        }
        trail(c, 9f)
    }
}

/** Mountain Echo: every beat raises a mountain of light that travels out to both ends, followed by smaller echoes. */
class MountainEcho(g: Geometry) : SignatureEffect(g) {
    private val waves = ArrayList<FloatArray>()     // front cm, amplitude, hue
    private val pending = ArrayList<FloatArray>()   // delay s, amplitude, hue
    private var hue = 0f
    override fun render(c: Ctx) {
        feel(c)
        if (c.beat) {
            hue += 0.06f; val a = 0.45f + 0.55f * max(bassS, levelS)
            waves += floatArrayOf(60f, a, hue)
            val gap = 60f / c.bpm / 2f
            for (k in 1..3) pending += floatArrayOf(gap * k, a * 0.6f.pow(k), hue + 0.04f * k)
        }
        pending.removeAll { p -> p[0] -= c.dt; if (p[0] <= 0f) waves += floatArrayOf(60f, p[1], p[2]); p[0] <= 0f }
        waves.removeAll { w -> w[0] += sdt * 175f; w[1] *= exp(-c.dt * 0.45f); w[0] > 270f || w[1] < 0.02f }
        while (waves.size > 16) waves.removeAt(0)
        for (col in 0 until N) {
            val d = abs(X[col])
            var hgt = 0f; var hv = hue
            for (w in waves) { val h = w[1] * 135f * exp(-((d - w[0]) * (d - w[0])) / 700f); if (h > hgt) { hgt = h; hv = w[2] } }
            hgt = max(hgt, 6f + 18f * bassS)
            for (r in 0 until g.rows) {
                val y = Y[r]
                val body = smoothstep(hgt + 5f, hgt - 5f, y) * (0.25f + 0.55f * y / max(hgt, 1f))
                val ridge = exp(-((y - hgt) * (y - hgt)) / 18f) * 0.8f
                put(c, col, r, hv + y / 600f, body + ridge * (0.5f + 0.5f * highS))
            }
        }
        trail(c, 10f)
    }
}

/** Event Horizon: a bright front grows from the middle and leaves the wall in new colours behind it. */
class EventHorizon(g: Geometry) : SignatureEffect(g, 41) {
    private var h0 = 0f; private var h1 = 0.22f; private var front = 0f
    override fun render(c: Ctx) {
        feel(c)
        // one crossing every two bars, a little quicker when the song is loud
        val dur = 60f / c.bpm * 8f / (0.8f + 0.6f * energy)
        front += sdt * 260f / dur
        if (front > 260f && c.beat) { h0 = h1; h1 = h0 + 0.18f + 0.14f * rng.nextFloat(); front = 0f }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            val dx = X[col]; val dy = y - midY; val d = sqrt(dx * dx + dy * dy)
            val inside = smoothstep(front + 18f, front - 18f, d)
            val field = 0.04f * sin(d * 0.045f - t * 1.2f) + y / 900f
            putMix(col, r, c.pal, h0 + field, h1 + field, inside, 0.28f + 0.4f * levelS + 0.12f * midS)
            val gp = ringGap(col, y, 0f, midY, front)
            val edge = exp(-(gp * gp) / 90f) * (0.55f + 0.45f * bassS) * (if (front < 255f) 1f else 0f)
            if (edge > 0.01f) { put(c, col, r, h1, edge); out.add(col, r, edge * 0.35f, edge * 0.35f, edge * 0.35f) }
        }
    }
}

object SignatureEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("gravity_rings", "Gravity Rings", "signature", "neon", setOf("calm", "groove", "peak")) { GravityRings(it) },
        EffectInfo("black_hole", "Black Hole", "signature", "cosmos", setOf("groove", "build", "peak", "drop")) { BlackHole(it) },
        EffectInfo("sig_helix", "Double Helix", "signature", "neon", setOf("calm", "groove", "build")) { CounterSpirals(it) },
        EffectInfo("quantum_field", "Quantum Field", "signature", "aurora", setOf("calm", "groove")) { QuantumField(it) },
        EffectInfo("liquid_gold", "Liquid Gold", "signature", "golden", setOf("calm", "groove")) { LiquidGold(it) },
        EffectInfo("interference", "Interference", "signature", "ocean", setOf("calm", "groove", "build")) { Interference(it) },
        EffectInfo("wormhole", "Wormhole", "signature", "cosmos", setOf("groove", "build", "peak")) { Wormhole(it) },
        EffectInfo("magnetic_field", "Magnetic Field", "signature", "ice", setOf("calm", "groove", "build")) { MagneticField(it) },
        EffectInfo("mountain_echo", "Mountain Echo", "signature", "sunset", setOf("groove", "peak")) { MountainEcho(it) },
        EffectInfo("event_horizon", "Event Horizon", "signature", "rainbow", setOf("calm", "groove", "build", "peak")) { EventHorizon(it) },
    )
}
