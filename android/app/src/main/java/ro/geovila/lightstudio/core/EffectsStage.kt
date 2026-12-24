package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val N = NUM_PROFILES
private const val TAU = (2 * PI).toFloat()
private const val PIf = PI.toFloat()

/**
 * Stage projectors drawn on the wall: beams of light as from a concert rig – three levels on the left edge (low,
 * middle, high), the same three on the right, and four from the floor under the panels pointing up.  The beams are
 * cones (narrow at the lamp, wider further away) in real centimetres, they cross each other over the fireplace, and
 * they move together like programmed moving heads: mirrored sweeps, a cross, all of them aiming at one moving
 * point, a chase from level to level.  The figure changes every eight bars, with the beams gliding to the new one.
 * Kicks light the side levels and the floor in turns, the bass sets how bright, a drop opens everything at once.
 */
class StageBeams(g: Geometry) : SignatureEffect(g, 43) {
    private class Beam(val x: Float, val y: Float, val base: Float, val group: Int, val idx: Int) { var a = base; var dim = 0f }
    private val beams = ArrayList<Beam>().apply {
        val lv = floatArrayOf(18f, 70f, 122f)
        for (i in 0..2) add(Beam(-238f, lv[i], 0f, 0, i))                       // left edge, pointing right
        for (i in 0..2) add(Beam(238f, lv[i], PI.toFloat(), 1, i))             // right edge, pointing left
        for (x in floatArrayOf(-185f, -115f, 115f, 185f)) add(Beam(x, -8f, PI.toFloat() / 2f, 2, if (abs(x) > 150f) 0 else 1))   // the floor, pointing up (outer 0, inner 1 on both sides)
    }
    private var ph = 0f; private var hue = 0f; private var figure = 0; private var lastPhrase = -1
    private val kickEnv = FloatArray(3); private var kicks = 0; private var dropF = 0f

    override fun render(c: Ctx) {
        feel(c)
        ph += sdt * (c.bpm / 60f) / 8f                     // one movement cycle every two bars
        val phrase = c.a.beatCount / 32
        if (phrase != lastPhrase) { if (lastPhrase >= 0) { figure = (figure + 1) % 4; hue += 0.17f }; lastPhrase = phrase }
        hue += sdt * 0.006f
        if (c.kick) { val grp = if (kicks % 2 == 0) 0 else 2; kicks++; if (grp == 0) { kickEnv[0] = 1f; kickEnv[1] = 1f } else kickEnv[2] = 1f }
        if (c.drop) dropF = 1f
        for (i in 0..2) kickEnv[i] *= exp(-c.dt * 5f)
        dropF *= exp(-c.dt * 1.5f)
        val s = sin(ph * TAU); val co = cos(ph * TAU)

        for (b in beams) {
            val side = when (b.group) { 0 -> 1f; 1 -> -1f; else -> if (b.x < 0f) 1f else -1f }   // mirror image left / right
            // where this beam wants to point, in the figure of the moment (offsets in radians, mirrored on the right)
            val off = when (figure) {
                0 -> if (b.group < 2) 0.42f * sin((ph + b.idx * 0.12f) * TAU) else 0.5f * s * side          // mirrored sweep, a wave through the levels
                1 -> if (b.group < 2) -0.28f + 0.22f * (b.idx - 1) + 0.12f * s else (0.25f + 0.3f * (0.5f + 0.5f * co)) * side   // cross over the fireplace, fan from the floor
                2 -> {                                                                                         // all aim at one point moving over the wall
                    val tx = 120f * s * (if (b.group == 1 || (b.group == 2 && b.x > 0f)) -1f else 1f); val ty = 70f + 45f * co  // mirrored point for the right
                    val want = atan2(ty - b.y, tx - b.x)
                    var d = want - b.base; while (d > PI) d -= TAU; while (d < -PI) d += TAU
                    if (b.group == 1) -d else d                       // the right side negates it again below: it aims exactly
                }
                else -> if (b.group < 2) 0.18f * sin((ph * 2f + b.idx * 0.33f) * TAU) else 0.35f * co * side  // chase: gentle moves, the light runs
            }
            val target = b.base + if (b.group == 1) -off else off
            b.a += (target - b.a) * min(1f, c.dt * 3.5f)                    // the heads glide, never jump
            // dimmer: the music, the kick of its group, the chase, the drop
            val chase = if (figure == 3) { val k = ((c.a.beatCount + (if (b.group == 2) 3 else 0)) % 3); if (k == b.idx % 3) 1f else 0.25f } else 1f
            val want = ((0.3f + 0.45f * levelS + 0.25f * bassS) * chase + 0.6f * kickEnv[b.group] + 0.5f * dropF).coerceAtMost(1.2f)
            b.dim += (want - b.dim) * min(1f, c.dt * if (want > b.dim) 18f else 6f)
        }

        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            for (b in beams) {
                if (b.dim < 0.02f) continue
                val dx0 = cos(b.a); val dy0 = sin(b.a)
                val k = strip(col) { x ->
                    val px = x - b.x; val py = y - b.y
                    val along = px * dx0 + py * dy0
                    if (along <= 0f) 0f else {
                        val across = abs(px * dy0 - py * dx0)
                        val w = 5f + along * 0.075f                    // the cone opens with the distance
                        exp(-(across * across) / (w * w)) * exp(-along / 520f) * (1f + 0.6f * exp(-(across * across) / (w * w * 0.12f)))
                    }
                }
                if (k < 0.01f) continue
                val v = hue + (if (b.group == 2) 0.33f else 0f) + b.idx * 0.04f
                put(c, col, r, v, k * b.dim * 0.8f)
                val hot = k * b.dim * 0.18f * (0.5f + highS)          // a whiter core, brighter with the treble
                out.add(col, r, hot, hot, hot)
            }
        }
        trail(c, 9f)
    }
}

/**
 * Club flash: the strips light one after the other, each as a short flash that starts white and dies away in colour.
 * "Strips" both ways – whole profiles (vertical) and bands across all the profiles (horizontal).  The steps follow the
 * tempo (two a beat, four when the strobe is allowed) and the figure changes every four bars: a run over the profiles,
 * a run over the bands, the wall filling up profile by profile and then band by band until it bursts, a cross of both.
 * Only one strip flashes at a time, so the wall as a whole never blinks; everything lights together just on a drop.
 */
class ClubFlash(g: Geometry) : SignatureEffect(g, 47) {
    private val bands = 7
    private val rowsPer = max(1, g.rows / bands)
    private val colE = FloatArray(N); private val colH = FloatArray(N)
    private val bandE = FloatArray(bands); private val bandH = FloatArray(bands)
    private var figure = 0; private var lastPhrase = -1; private var stepN = 0
    private var sub = 0f; private var since = 9f; private var inBeat = 0
    private var hue = 0f; private var white = 0f

    private fun tri(n: Int, size: Int): Int { val m = n % (2 * size - 2); return if (m < size) m else 2 * size - 2 - m }

    private fun step() {
        val n = stepN++
        when (figure) {
            0 -> if ((n / 20) % 2 == 0) { val i = 5 - tri(n, 6); for (col in 0 until N) if (g.inner[col] == i) colE[col] = 1f }   // both panels, edges → fireplace → edges
                 else colE[tri(n, N)] = 1f                                                                                       // one run across the whole wall
            1 -> bandE[tri(n, bands)] = 1f
            2 -> { val k = n % 8                                             // one bar: six profiles fill up, burst, dark
                when {
                    k < 6 -> for (col in 0 until N) if (g.inner[col] == 5 - k) { colE[col] = 1f; colH[col] = 0.4f }
                    k == 6 -> { colE.fill(1f); colH.fill(0f) }
                } }
            3 -> { val k = n % 8                                             // one bar: seven bands fill up from the floor, burst
                if (k < 7) { bandE[k] = 1f; bandH[k] = 0.4f } else { bandE.fill(1f); bandH.fill(0f) } }
            else -> { val i = tri(n, 6); for (col in 0 until N) if (g.inner[col] == i) colE[col] = 1f; bandE[tri(n, bands)] = 1f }
        }
    }

    override fun render(c: Ctx) {
        feel(c)
        val phrase = c.a.beatCount / 16
        if (phrase != lastPhrase) { if (lastPhrase >= 0) { figure = (figure + 1) % 5; stepN = 0; hue += 0.21f; colH.fill(0f); bandH.fill(0f) }; lastPhrase = phrase }
        hue += sdt * 0.008f
        // the step clock: every beat is a step, the ones in between are counted from the tempo
        val spb = if (c.strobeOk) 4 else 2
        val period = 60f / c.bpm
        since += c.dt
        if (c.beat) { step(); sub = 0f; since = 0f; inBeat = 1 }
        else {
            sub += c.dt / period * spb
            if (sub >= 1f) { sub -= 1f; if (since > period * 1.5f || inBeat < spb) { step(); inBeat++ } }
        }
        if (c.kick) white = 1f
        if (c.drop) { colE.fill(1f); white = 1f }
        val dec = exp(-c.dt * if (c.strobeOk) 13f else 5.5f)
        for (i in 0 until N) colE[i] *= dec
        for (i in 0 until bands) bandE[i] *= dec
        white *= exp(-c.dt * 9f)
        val gain = 0.55f + 0.45f * max(levelS, bassS)

        for (col in 0 until N) for (r in 0 until g.rows) {
            val b = min(bands - 1, r / rowsPer)
            val e = max(colE[col], bandE[b])
            val cross = colE[col] * bandE[b]                                 // where a profile and a band meet
            val hold = max(colH[col], bandH[b])
            val k = max(e, hold) * gain
            if (k < 0.01f) continue
            val v = hue + (if (colE[col] >= bandE[b]) g.inner[col] * 0.05f else 0.4f + b * 0.045f)
            put(c, col, r, v, k)
            val hot = (e * e * (0.32f + 0.4f * white) + cross * 0.5f) * gain    // the flash itself: white for an instant
            if (hot > 0.01f) out.add(col, r, hot, hot, hot)
        }
    }
}

/**
 * A sun with an aura, for relaxing: a huge warm sun rises slowly behind the fireplace and the TV, hangs there
 * breathing, then sinks again.  Its disc shows on the profiles next to the fireplace; the aura spreads over both
 * panels – gold near the sun, then orange, rose and violet – and soft waves of light travel outwards through it.
 * No beat, no flash: with music on, the aura only grows a little with the sound.
 */
class SunAura(g: Geometry) : SignatureEffect(g, 53) {
    private val rise = 75f; private val stay = 60f; private val set = 50f; private val night = 8f
    private val radius = 108f
    override fun render(c: Ctx) {
        feel(c)
        val u = t % (rise + stay + set + night)
        fun ease(x: Float) = x * x * (3f - 2f * x)
        // how high the sun is: 0 under the wall, 1 in its place
        val p = when {
            u < rise -> ease(u / rise)
            u < rise + stay -> 1f
            u < rise + stay + set -> 1f - ease((u - rise - stay) / set)
            else -> 0f
        }
        val breath = 0.5f - 0.5f * cos(TAU * t / 9f)                        // one slow breath every nine seconds
        val cy = -135f + 195f * p + 3f * sin(TAU * t / 23f)
        val rr = radius * (1f + 0.025f * breath)
        val day = smoothstep(0f, 0.5f, p)                                   // red while low, gold once it is up
        val reach = (70f + 45f * p + 18f * breath + 25f * levelS)           // how far the aura goes
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            // the sky behind: night blue above, a warm band low down that grows with the sun
            val sky = 0.035f + 0.05f * p
            val warm = smoothstep(90f, -10f, y) * p
            out.add(col, r, sky * (0.25f + 1.6f * warm), sky * (0.2f + 0.45f * warm), sky * (0.9f - 0.6f * warm))
            var disc = 0f; var aura = 0f; var dist = 0f
            for (o in floatArrayOf(-10f, 0f, 10f)) {
                val dx = X[col] + o; val dy = y - cy
                val d = sqrt(dx * dx + dy * dy)
                disc += smoothstep(rr + 7f, rr - 7f, d) * (1f - 0.18f * (d / rr).coerceAtMost(1f))
                val e = max(0f, d - rr)
                // the glow, the waves that leave the sun, and broad slow rays turning around it
                val wave = 0.5f + 0.5f * cos(e / 34f * TAU / 2f - t * 0.55f)
                val ray = 0.5f + 0.5f * cos(7f * atan2(dy, abs(dx)) + t * 0.07f)    // the same rays on both panels
                aura += exp(-e / reach) * (0.62f + 0.26f * wave + 0.12f * ray)
                dist += e
            }
            disc /= 3f; aura /= 3f; dist /= 3f
            if (disc > 0.01f) {
                val kk = disc * (0.35f + 0.65f * p)
                out.add(col, r, kk, kk * (0.42f + 0.42f * day), kk * (0.06f + 0.42f * day * day))
            }
            val ak = aura * (1f - disc) * (0.25f + 0.6f * p) * (0.9f + 0.1f * breath)
            put(col, r, CORONA, (dist / 260f + 0.12f * (1f - day)).coerceIn(0f, 0.98f), ak)
        }
    }

    companion object {
        val CORONA = Palette("sun_aura", "Aură", intArrayOf(0xFFD070, 0xFF9A20, 0xFF5A10, 0xFF2850, 0xB028B8, 0x4A22A8, 0x1A1460), false)
    }
}

/**
 * Two big loudspeakers, one on each panel, pumping with the bass: the dust cap in the middle swells with every bass
 * note, the rim glows with the level of the music, and each kick sends a ring of air out through the cone.
 */
class BassSpeakers(g: Geometry) : SignatureEffect(g, 61) {
    private val rings = ArrayList<FloatArray>()       // radius cm, strength
    private var hue = 0f; private var hit = 0f
    override fun render(c: Ctx) {
        feel(c)
        if (c.kick) { rings += floatArrayOf(18f, 0.5f + 0.5f * bassS); hue += 0.045f; hit = 1f }
        if (c.drop) hit = 1.4f
        rings.removeAll { q -> q[0] += sdt * 200f; q[1] *= exp(-c.dt * 2.4f); q[0] > 100f || q[1] < 0.03f }
        while (rings.size > 6) rings.removeAt(0)
        hit *= exp(-c.dt * 7f)
        hue += sdt * 0.006f
        val cap = 15f + 20f * bassS + 6f * hit
        val rim = 68f + 4f * bassS
        for (col in 0 until N) {
            val cx = if (X[col] < 0f) -142.5f else 142.5f
            for (r in 0 until g.rows) {
                val y = Y[r]
                val dx = X[col] - cx; val dy = y - midY
                val d = sqrt(dx * dx + dy * dy)
                val k = smoothstep(cap + 8f, cap - 8f, d) * (0.4f + 0.6f * bassS)
                if (k > 0.01f) { put(c, col, r, hue, k); val w = k * hit * 0.5f; out.add(col, r, w, w, w) }
                val gp = ringGap(col, y, cx, midY, rim)
                val shimmer = 1f + 0.7f * highS * (noise3(abs(dx) * 0.08f, y * 0.15f, t * 6f) - 0.4f)
                put(c, col, r, hue + 0.5f, exp(-(gp * gp) / 55f) * (0.14f + 0.3f * levelS) * shimmer)
                for (q in rings) {
                    val g2 = ringGap(col, y, cx, midY, q[0])
                    val kk = exp(-(g2 * g2) / 60f) * q[1]
                    if (kk > 0.01f) put(c, col, r, hue + 0.18f + q[0] / 320f, kk)
                }
            }
        }
        trail(c, 8f)
    }
}

/**
 * Blinders: twelve round stage lamps, three by two on each panel.  They behave like real filament lamps – they come
 * on white-hot and cool down through amber and orange to a red glow.  The beat walks patterns over them (rows in
 * turn, from the fireplace outwards, a few at random, a checker); a drop lights all twelve.
 */
class Blinders(g: Geometry) : SignatureEffect(g, 59) {
    private class Lamp(val x: Float, val y: Float, val ci: Int, val row: Int) { var heat = 0f }
    private val lamps = ArrayList<Lamp>().apply {
        for (side in intArrayOf(-1, 1)) for (ci in 0..2) for (row in 0..1) add(Lamp(side * (82.5f + ci * 60f), 35f + row * 70f, ci, row))
    }
    private var figure = 0; private var lastPhrase = -1; private var beatN = 0
    private fun tri(n: Int, size: Int): Int { val m = n % (2 * size - 2); return if (m < size) m else 2 * size - 2 - m }

    override fun render(c: Ctx) {
        feel(c)
        val phrase = c.a.beatCount / 16
        if (phrase != lastPhrase) { if (lastPhrase >= 0) figure = (figure + 1) % 4; lastPhrase = phrase }
        if (c.beat) {
            val n = beatN++
            when (figure) {
                0 -> for (l in lamps) if (l.row == n % 2) l.heat = 1f
                1 -> { val ci = tri(n, 3); for (l in lamps) if (l.ci == ci) l.heat = 1f }
                2 -> repeat(2) { val ci = rng.nextInt(3); val row = rng.nextInt(2); for (l in lamps) if (l.ci == ci && l.row == row) l.heat = 1f }   // the same lamps on both panels
                else -> for (l in lamps) if ((l.ci + l.row + n) % 2 == 0) l.heat = 1f
            }
        }
        if (c.kick) for (l in lamps) l.heat = max(l.heat, 0.12f + 0.3f * bassS)
        if (c.drop) for (l in lamps) l.heat = 1f
        val cool = exp(-c.dt * 3.2f)
        val idle = 0.05f + 0.12f * levelS                                  // the filaments never go quite dark
        for (l in lamps) l.heat *= cool
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            for (l in lamps) {
                if ((l.x < 0f) != (X[col] < 0f)) continue
                val dy = y - l.y
                if (abs(dy) > 34f || abs(X[col] - l.x) > 40f) continue
                val k = strip(col) { x -> val dx = x - l.x; smoothstep(30f, 15f, sqrt(dx * dx + dy * dy)) }
                if (k < 0.01f) continue
                val h = max(l.heat, idle)
                put(col, r, FLAME, 0.3f + 0.68f * h, k * (0.1f + 0.9f * h))
            }
        }
    }
}

/**
 * The drum kit drawn in three floors: the kick comes up from the floor, the snare is a bright bar across the middle
 * that shoots from the fireplace to the edges, the hi-hats are sparks along the top.  Each one answers its own sound.
 */
class DrumKit(g: Geometry) : SignatureEffect(g, 67) {
    private var kickE = 0f; private var snareE = 0f; private var spread = 9f; private var hue = 0f
    private var midAvg = 0f; private var highAvg = 0f; private var sinceKick = 9f; private var sinceSnare = 9f; private var sinceHat = 9f
    private val spark = FloatArray(N * g.rows)
    private val topFrom = g.rows * 2 / 3

    override fun render(c: Ctx) {
        feel(c)
        sinceKick += c.dt; sinceSnare += c.dt; sinceHat += c.dt
        val m = boost(c.a.mid, c.intensity); val h = boost(c.a.high, c.intensity)
        if (c.kick) { kickE = 1f; sinceKick = 0f; hue += 0.03f }
        if (m > midAvg * 1.3f + 0.05f && sinceSnare > 0.22f && sinceKick > 0.07f) { snareE = 0.6f + 0.4f * m.coerceAtMost(1f); spread = 0f; sinceSnare = 0f }
        if (h > highAvg * 1.2f + 0.03f && sinceHat > 0.1f) {
            sinceHat = 0f
            repeat(5) {                                                    // the same sparks on both panels
                val i = rng.nextInt(6); val r = topFrom + rng.nextInt(g.rows - topFrom); val v = 0.6f + 0.4f * rng.nextFloat()
                for (col in 0 until N) if (g.inner[col] == i) spark[col * g.rows + r] = v
            }
        }
        if (c.drop) { kickE = 1.3f; snareE = 1f; spread = 0f }
        midAvg += (m - midAvg) * min(1f, c.dt * 3f); highAvg += (h - highAvg) * min(1f, c.dt * 3f)
        kickE *= exp(-c.dt * 4.5f); snareE *= exp(-c.dt * 4.5f); spread += c.dt * 45f
        val sd = exp(-c.dt * 9f); for (i in spark.indices) spark[i] *= sd
        hue += sdt * 0.005f
        val top = 10f + 58f * min(1f, kickE)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            val kk = smoothstep(top + 14f, top - 14f, y) * (0.1f * bassS + kickE * (0.55f + 0.45f * bassS))
            put(c, col, r, hue + y / 500f, kk)
            val reach = smoothstep(g.inner[col] - 0.2f, g.inner[col] + 1.2f, spread)
            val sn = exp(-((y - 76f) * (y - 76f)) / 130f) * snareE * reach
            if (sn > 0.01f) { put(c, col, r, hue + 0.4f, sn); val w = sn * 0.45f; out.add(col, r, w, w, w) }
            val sp = spark[col * g.rows + r]
            if (sp > 0.02f) { put(c, col, r, hue + 0.7f + g.inner[col] * 0.03f, sp); val w = sp * 0.5f; out.add(col, r, w, w, w) }
        }
    }
}

/**
 * Pictures that move in step with the song: [bt] is the time of the music counted in beats, running smoothly between
 * the beats the analyser hears.  A movement written as a function of [bt] arrives exactly on the beat – a bar reaches
 * the edge of the wall when the kick lands, not a moment after it.
 */
abstract class BeatLocked(g: Geometry, seed: Int) : SignatureEffect(g, seed) {
    protected var bt = 0f
    private var running = false
    protected fun beatTime(c: Ctx) {
        feel(c)
        // counted from the first beat of the bar; a bar of three has no such count, there every beat is as good
        val target = (if (c.a.meter == 3) c.a.beats else c.a.beatCount) + c.a.beatPhase.coerceIn(0f, 1f)
        if (!running) { running = true; bt = target }
        // figures are eight beats long: when the beat has to be found again, the nearest one is enough and nothing jumps
        var d = (target - bt) % 8f; if (d > 4f) d -= 8f else if (d < -4f) d += 8f
        bt += c.dt * c.bpm / 60f + d.coerceIn(-0.4f, 0.4f) * min(1f, c.dt * 8f)
    }
    protected fun frac(x: Float) = x - kotlin.math.floor(x)
}

/**
 * A sweep in time with the beat: a bar of light crosses each panel and touches the edge exactly on every beat, then
 * comes back for the next one.  Eight beats across the profiles, eight up and down the wall, eight with two bars that
 * cross like scissors.  Where the bar lands it flashes white.
 */
class BeatSweep(g: Geometry) : BeatLocked(g, 71) {
    private var hue = 0f
    override fun render(c: Ctx) {
        beatTime(c)
        if (c.beat) hue += 0.025f
        val fig = (kotlin.math.floor(bt / 8f).toInt() % 3 + 3) % 3
        val u = 0.5f - 0.5f * cos(PI.toFloat() * bt)         // 0 on one beat, 1 on the next: it lands on every beat
        val land = exp(-frac(bt) * 5f)
        val gain = 0.55f + 0.45f * max(levelS, bassS)
        for (col in 0 until N) {
            val ax = (abs(X[col]) - 67.5f) / 150f
            for (r in 0 until g.rows) {
                val ay = Y[r] / 140f
                val bx = exp(-((ax - u) * (ax - u)) / 0.03f)
                val by = exp(-((ay - u) * (ay - u)) / 0.012f)
                val k = when (fig) {
                    0 -> bx
                    1 -> by
                    else -> max(bx, exp(-((ax - 1f + u) * (ax - 1f + u)) / 0.03f))
                }
                if (k < 0.01f) continue
                put(c, col, r, hue + (if (fig == 1) ax else ay) * 0.18f, k * gain)
                val w = k * (0.15f + 0.6f * land) * gain
                out.add(col, r, w, w, w)
            }
        }
        trail(c, 7f)
    }
}

/**
 * Build and drop, as on a big dance floor: for three bars columns of light climb a step with every beat, the last
 * bar they stand full and shimmer, and on the first beat of the next phrase (or on a real drop) the whole wall goes
 * white once and glitter rains down while the climb starts again.
 */
class BuildDrop(g: Geometry) : BeatLocked(g, 73) {
    private var burst = 0f; private var hue = 0f; private var lastCycle = -1; private var flip = false; private var fall = 0f; private var since = 9f; private var from = 0f; private var rise = 0f
    private val glitter = FloatArray(N * g.rows); private val top = FloatArray(N); private val old = FloatArray(N); private var carry = 0f

    private fun fire() {
        if (since < 1.5f) return
        since = 0f; rise = 1f; carry = 1f; top.copyInto(old);            // what has been climbing stays until the burst is there, otherwise the wall blinks dark in between
        flip = !flip; hue += 0.13f
        for (i in 0..5) for (r in 0 until g.rows) if (rng.nextFloat() < 0.4f) { val v = 0.5f + 0.5f * rng.nextFloat(); for (col in 0 until N) if (g.inner[col] == i) glitter[col * g.rows + r] = v }
    }

    override fun render(c: Ctx) {
        beatTime(c)
        since += c.dt
        if (c.drop) { from = kotlin.math.floor(bt + 0.3f); lastCycle = 0 }          // the climbs start again from the drop of the song
        val cyc = kotlin.math.floor((bt - from) / 16f).toInt(); val p = bt - from - cyc * 16f
        if (cyc != lastCycle) { if (lastCycle >= 0) fire(); lastCycle = cyc }
        if (c.drop) fire()
        if (rise > 0f) { rise -= c.dt / 0.07f; burst = min(1f, burst + c.dt / 0.07f) } else burst *= exp(-c.dt * 3.5f)      // it swells, it does not switch on
        carry = max(0f, carry - c.dt / 0.12f)
        fall += c.dt
        while (fall > 0.045f) {                                          // the glitter comes down a pixel at a time
            fall -= 0.045f
            for (col in 0 until N) { val o = col * g.rows; for (r in 0 until g.rows - 1) glitter[o + r] = glitter[o + r + 1] * 0.94f; glitter[o + g.rows - 1] = 0f }
        }
        val f = frac(p)
        val climb = ((kotlin.math.floor(p) + smoothstep(0f, 0.35f, f)) / 12f).coerceAtMost(1f)     // a step on every beat
        val roll = smoothstep(12f, 15f, p)
        val beatPulse = 0.75f + 0.25f * exp(-f * 4f)
        for (col in 0 until N) {
            val i = g.inner[col]
            val lag = (if (flip) i else 5 - i) * 0.07f
            val h = ((climb * 1.35f - lag).coerceIn(0f, 1f) * (1f - roll) + roll) * 140f; top[col] = h
            for (r in 0 until g.rows) {
                val y = Y[r]
                val shimmer = 1f - roll * 0.55f * noise3(i * 1.7f, r * 0.9f, t * 13f)
                val body = smoothstep(h + 6f, h - 6f, y) * (0.28f + 0.32f * levelS + 0.4f * roll) * beatPulse * shimmer
                val stay = if (carry > 0f) smoothstep(old[col] + 6f, old[col] - 6f, y) * (0.5f + 0.3f * levelS) * carry else 0f
                put(c, col, r, hue + y / 700f, max(body, stay))
                var w = burst * 0.9f
                if (h < 136f) w += exp(-((y - h) * (y - h)) / 40f) * 0.7f
                val gl = glitter[col * g.rows + r]
                if (gl > 0.03f) { w += gl * 0.7f; put(c, col, r, hue + 0.3f, gl * 0.5f) }
                if (w > 0.01f) out.add(col, r, w, w, w)
            }
        }
    }
}

/**
 * The wall breathes with the kick, the way the sound itself pumps in house and trance: it ducks on the beat and
 * swells back until the next one, while a ring of light leaves the fireplace on every beat and reaches the far edge
 * just as the next beat arrives.
 */
class SidePump(g: Geometry) : BeatLocked(g, 79) {
    private var hue = 0f; private var duck = 1f
    override fun render(c: Ctx) {
        beatTime(c)
        hue += sdt * 0.01f + (if (c.beat) 0.015f else 0f)
        val f = frac(bt)
        val open = 0.16f + 0.84f * smoothstep(0f, 0.65f, f); duck = if (open < duck) duck + (open - duck) * min(1f, c.dt * 26f) else open      // it dips within a few frames, it does not cut
        val rad = 45f + 250f * (1f - (1f - f) * (1f - f))
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            val dx = X[col]; val dy = y - midY
            val d = sqrt(dx * dx + dy * dy)
            val pad = (0.2f + 0.5f * levelS) * duck * (0.65f + 0.35f * noise3(abs(dx) * 0.012f, y * 0.02f, t * 0.4f))
            val gp = ringGap(col, y, 0f, midY, rad)
            val ring = exp(-(gp * gp) / 420f) * (1f - f) * smoothstep(0f, 0.1f, f) * (0.45f + 0.55f * bassS)
            put(c, col, r, hue + d / 900f, pad + ring)
            if (ring > 0.02f) { val w = ring * 0.35f; out.add(col, r, w, w, w) }
        }
    }
}

/**
 * Laser show, drawn after the neon laser loops played behind a DJ: thin, clean lines in the dark, the same to the left and
 * to the right, above and below – diamonds one inside the other, fans, scissors, planes – with a new figure every eight beats.
 * A line has one colour, its neighbour another one, and they jump to new ones several times a beat.  The new colour shoots
 * from the middle outwards and the neighbours take turns, so the light of the whole wall stays the same however fast it goes.
 */
class LaserShow(g: Geometry) : BeatLocked(g, 83) {
    private var ck = 0f; private var last = Float.NaN; private var rate = 4f; private var wide = 0f
    private val hop = FloatArray(N); private val tone = FloatArray(3); private val next = FloatArray(3)

    /** One pure colour: as strong as it gets, the ones that look brighter to the eye held back a little. */
    private fun pure(c: Ctx, n: Float, o: FloatArray) {
        c.pal.rgb(frac(n * 0.381966f), o); val m = max(0.05f, maxOf(o[0], o[1], o[2])); for (i in 0..2) o[i] /= m
        val k = 1f - 0.25f * (0.3f * o[0] + 0.59f * o[1] + 0.11f * o[2]); for (i in 0..2) o[i] *= k
    }

    /** Light of strength [k] at a pixel of line number [n], [d] cm from where the line starts. */
    private fun lay(c: Ctx, col: Int, r: Int, n: Int, d: Float, k: Float) {
        if (k < 0.012f) return
        val at = ck - d / 230f + n * 0.5f; val i = kotlin.math.floor(at); val e = smoothstep(0.74f, 1f, at - i); val own = n % 2 * 1.31f
        pure(c, i + own, tone); if (e > 0f) { pure(c, i + 1f + own, next); for (ch in 0..2) tone[ch] += (next[ch] - tone[ch]) * e }
        out.addRgb(col, r, tone, k)
    }

    /** How much of a line is seen [gap] cm away from it: the sharp line and the haze around it. */
    private fun ray(gap: Float): Float { val s = 3.2f * (1f + 1.4f * wide); return exp(-gap * gap / (2f * s * s)) + 0.09f * exp(-gap * gap / 260f) }

    /** Distance in cm from height [v] to the line that has the height [v0] at 0 and climbs [m] per cm, over the whole width of a bar. */
    private fun off(x: Float, v: Float, v0: Float, m: Float): Float {
        val a = v0 + (x - half) * m; val b = v0 + (x + half) * m; val lo = min(a, b); val hi = max(a, b)
        return if (v < lo) lo - v else if (v > hi) v - hi else 0f
    }

    private fun figure(c: Ctx, which: Int, k: Float) {
        if (k < 0.01f) return
        for (col in 0 until N) { val x = abs(X[col]); val side = abs(x - 142f)       // from the fireplace, and from the middle of each half
            for (r in 0 until g.rows) { val v = abs(Y[r] - midY)
                when (which) {
                    0 -> for (n in 0 until 3)                                      // diamonds around the fireplace, growing one out of the other
                        lay(c, col, r, n, x, k * ray(off(x, v, 22f + 153f * frac(bt / 8f + n / 3f), -0.42f)))
                    1 -> { val open = 0.26f + 0.13f * sin(bt * PIf / 4f)            // a fan from each side of the fireplace, opening and closing
                        for (n in 0 until 2) lay(c, col, r, n, x, k * ray(off(x - 34f, v, 0f, kotlin.math.tan((n + 0.3f) * open)))) }
                    2 -> for (n in 0 until 2) { val p = frac(bt / 8f + n / 2f)      // a lattice in each half: diamonds growing and closing through each other
                        lay(c, col, r, n, side, k * ray(off(side, v, 118f * (if (n % 2 == 0) p else 1f - p), -0.5f))) }
                    3 -> lay(c, col, r, g.inner[col] / 3, v, k * hop[col])          // a curtain: whole bars, jumping on every half beat
                    4 -> for (n in 0 until 2) {                                    // scissors in each half
                        val a = 0.1f + 0.75f * (0.5f - 0.5f * cos(bt * PIf / 4f + n * PIf / 2f))
                        lay(c, col, r, n, side, k * ray(off(side, v, 0f, kotlin.math.tan(a)))) }
                    else -> for (n in 0 until 3) {                                 // planes opening and closing like a book
                        val p = 38f + 32f * sin(TAU * (bt / 8f + n / 3f)); lay(c, col, r, n, x, k * ray(off(x, v, p, -p / 420f))) }
                } } }
    }

    override fun render(c: Ctx) {
        beatTime(c)
        val moved = if (last.isNaN()) 0f else (bt - last).coerceIn(0f, 1f); last = bt
        rate += ((if (levelS > 0.3f || c.drop) 4f else 2f) - rate) * min(1f, c.dt * 2f)
        // as fast as it can be shown cleanly: the panels get 30 pictures a second, a colour needs three of them
        ck += min(moved * rate * c.speed.coerceIn(0.5f, 2f), c.dt * 10f); if (ck > 4000f) ck -= 4000f
        if (c.drop) wide = 1f else wide *= exp(-c.dt * 2.2f)
        val step = kotlin.math.floor(bt * 2f).toInt(); val i0 = HOPS[Math.floorMod(step, 6)]
        for (col in 0 until N) { val on = g.inner[col] == i0 || g.inner[col] == (i0 + 3) % 6; hop[col] += ((if (on) 1f else 0f) - hop[col]) * min(1f, c.dt * 24f) }
        val fig = kotlin.math.floor(bt / 8f).toInt(); val into = smoothstep(0f, 0.8f, bt - fig * 8f)
        val beat = (0.74f + 0.26f * exp(-frac(bt) * 4f)) * (0.75f + 0.35f * levelS)
        figure(c, Math.floorMod(fig, 6), beat * into); if (into < 1f) figure(c, Math.floorMod(fig - 1, 6), beat * (1f - into))
        for (i in out.d.indices) out.d[i] = min(1f, out.d[i])
    }
    private companion object { val HOPS = intArrayOf(0, 2, 4, 1, 3, 5) }
}

/**
 * Retro disc: rings of round lamps turning around the fireplace like a record, violet and dim, and a streak of light that
 * sweeps across them – pink, white hot along its middle.  On the wall the lamps climb on one side of the fireplace and sink
 * on the other.  The streak lies flat on every second beat, and every beat sends a wave of light through the rings.
 */
class RetroDisc(g: Geometry) : BeatLocked(g, 89) {
    private class Lamp(val ring: Int, val rad: Float, val at: Float, val own: Float)
    private val lamps = ArrayList<Lamp>()
    init { for (k in 0 until 7) { val rad = 52f + 31f * k; val n = (TAU * rad / 41f).toInt(); for (i in 0 until n) lamps += Lamp(k, rad, TAU * i / n + k * 0.4f, frac(i * 0.618f + k * 0.37f)) } }

    override fun render(c: Ctx) {
        beatTime(c)
        val turn = bt * TAU / 40f * c.speed.coerceIn(0.5f, 1.6f); val sweep = -bt * PIf / 6f; val f = frac(bt)
        for (l in lamps) {
            val a = l.at + turn; val x = l.rad * cos(a); val y = midY + l.rad * sin(a)
            if (y < -14f || y > 154f || abs(x) > 240f) continue
            // three arms, 60 degrees apart, so that one is always passing over the bars; the first of them is the bright one
            var arm = 0f
            for (n in 0 until 3) { val off = l.rad * sin(a - sweep - n * PIf / 3f); arm = max(arm, (if (n == 0) 1f else 0.68f) * exp(-off * off / 1700f)) }
            val wave = f * 9f - l.ring; val swell = exp(-wave * wave * 0.7f) * (1f - f) * (0.3f + 0.7f * bassS)
            val wink = smoothstep(0.86f, 1f, sin(TAU * (bt / 8f + l.own))) * highS
            val k = (0.15f + 0.15f * l.own + 0.9f * arm * (0.65f + 0.35f * levelS) + 0.6f * swell + 0.45f * wink).coerceAtMost(1.1f)
            val white = 0.75f * smoothstep(0.72f, 1f, arm) * (0.45f + 0.55f * l.own) + 0.4f * wink
            c.pal.rgb(frac(0.08f + 0.085f * (l.ring - 2f * bt) + 0.1f * l.own - 0.12f * arm), rgb)      // the colours run outwards, two rings a beat
            for (ch in 0..2) rgb[ch] += (1f - rgb[ch]) * white.coerceAtMost(0.85f)
            for (col in 0 until N) { val dx = abs(X[col] - x); if (dx > 25f) continue; val w = smoothstep(25f, 9f, dx)      // a lamp between two bars is seen on both
                for (r in 0 until g.rows) { val d = abs(Y[r] - y); if (d < 15f) out.addRgb(col, r, rgb, k * w * smoothstep(14f, 7f, d)) } }
        }
        for (i in out.d.indices) out.d[i] = min(1f, out.d[i])
    }
}

object StageEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("stage_beams", "Proiectoare de scenă", "screen", "club", setOf("groove", "peak", "build", "drop")) { StageBeams(it) },
        EffectInfo("laser_show", "Laser Show", "screen", "rainbow", setOf("groove", "peak", "build", "drop")) { LaserShow(it) },
        EffectInfo("retro_disc", "Disc retro", "screen", "disc", setOf("calm", "groove", "peak")) { RetroDisc(it) },
        EffectInfo("club_flash", "Flash de club", "screen", "club", setOf("groove", "peak", "build", "drop")) { ClubFlash(it) },
        EffectInfo("bass_speakers", "Boxe pe bas", "screen", "club", setOf("groove", "peak", "build")) { BassSpeakers(it) },
        EffectInfo("blinders", "Blindere de concert", "screen", "warm", setOf("groove", "peak", "build", "drop")) { Blinders(it) },
        EffectInfo("drum_kit", "Tobe", "screen", "club", setOf("groove", "peak")) { DrumKit(it) },
        EffectInfo("beat_sweep", "Baleiaj pe ritm", "screen", "white", setOf("groove", "peak", "build")) { BeatSweep(it) },
        EffectInfo("build_drop", "Urcare și drop", "screen", "white", setOf("groove", "peak", "build", "drop")) { BuildDrop(it) },
        EffectInfo("side_pump", "Pompare pe bas", "screen", "white", setOf("calm", "groove")) { SidePump(it) },
        EffectInfo("sun_aura", "Soare cu aură", "ambient", "warm", setOf("calm")) { SunAura(it) },
    )
}
