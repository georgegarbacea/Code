package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * How loud somebody sings.  It listens to the range of the voice, 250 to 4000 Hz: whatever else plays there – a guitar, a
 * synthesizer – counts as well, but the drum and the bass do not.
 */
class VoiceEar {
    /** 0..1: from one syllable to the next, against the whole song: a murmur stays low, a chorus goes to the top. */
    var loud = 0f; private set
    /** 0..1: how much it stands in front of everything else. */
    var lead = 0f; private set
    private var top = -90f; private var usual = -60f; private val lately = Percentiles(0.15f, 0.95f, 7f, 14f)
    private var db = -60f; private var mid = 0f; private var all = 0f; private var long = 0f; private var heard = 0f

    fun reset() { loud = 0f; lead = 0f; long = 0f; heard = 0f; top = -90f; lately.reset() }
    fun step(dt: Float, a: AudioFeatures) {
        if (a.silent) { loud *= 1f - min(1f, dt * 4f); long *= 1f - min(1f, dt * 2f); lead *= 1f - min(1f, dt * 3f); return }
        val x = a.x; heard += dt; val now: Float; val near: Float
        if (x == null) { loud += (a.mid - loud) * min(1f, dt * 10f); near = loud; now = 1f }
        else {
            var m = 0f; var s = 0f; for (b in x.bandDb.indices) { val p = 10f.pow(x.bandDb[b] / 10f); s += p; if (b in 3..5) m += p }
            val v = 10f * log10(m + 1e-12f); db += (v - db) * min(1f, dt * (if (v > db) 16f else 7f)); mid += (m - mid) * min(1f, dt / 0.5f); all += (s - all) * min(1f, dt / 0.5f)
            // its usual loudness in this song is the middle, its loudest the top: that way a murmur and a shout are told apart in every recording
            if (top < -89f) { top = db; usual = db - 4f }; top = if (db > top) top + (db - top) * min(1f, dt * 1.5f) else top - 0.12f * dt; usual += (max(db, top - 18f) - usual) * min(1f, dt / min(40f, 2f + heard))
            lately.feed(db, dt, if (heard < 8f) 3f else 1f)
            val there = smoothstep(-66f, -54f, db); val over = max(3f, top - usual); val u = db - usual; loud = (if (u > 0f) 0.36f + 0.52f * min(1.15f, u / over) else 0.36f * max(0f, 1f + u / (2f * over + 3f)).pow(1.3f)) * there; near = lately.of(db) * there; now = smoothstep(-15f, -6f, 10f * log10((mid + 1e-12f) / (all + 1e-12f)))
        }
        // over some words, not for a single stroke
        long += (near - long) * min(1f, dt / 0.9f); lead = smoothstep(0.4f, 0.66f, long) * now
    }
}

/**
 * Voice Wave.  The light starts in the middle of every column and opens upwards and downwards at once, one colour below and another
 * one above.  How far says the voice: a murmur lights about a fifth of the lights, a normal voice half of them, a strong one more
 * than three quarters.  A note that is held keeps the light where it is, with a slight breath in it; in a pause it draws back
 * slowly.  It is lifted no more than three times a second, and runs a little later the farther a column is from the fireplace.
 * With every phrase the two colours change places and the opening takes another shape.
 */
class VoiceLight(private val g: Geometry) {
    /** How far it opens from the fireplace outwards. */
    enum class Shape { EVEN, HILL, WINGS }
    /** Always highest at the fireplace, and lower and lower outwards. */
    var taper = false
    var shape = Shape.EVEN; private set
    /** 0..1: how much of the wall belongs to the voice now; and how much of a column it lights. */
    var lead = 0f; private set
    var share = 0f; private set
    private var tone = 0f; private var turned = false; private var sang = 0f; private var clock = 0f; private var roseAt = -9f; private var up = false; private var low = 0f; private var high = 0f; private var calm = 0f; private var held = 0f; private var step = 0f
    private val past = FloatArray(PAST); private var at = 0; private var since = 0f
    private val a = FloatArray(3) { -1f }; private val b = FloatArray(3)

    /** [much] 0..1 = how much the voice leads, [word] 0..1 = how loud it is now, [soft] 0..1 = a quiet song: everything is slower. */
    fun step(dt: Float, much: Float, word: Float, soft: Float) {
        clock += dt; step = dt; lead += (much.coerceIn(0f, 1f) - lead) * min(1f, dt / (if (much > lead) 0.35f else 0.9f))
        if (word > 0.25f && lead > 0.4f) sang += dt else if (word < 0.12f || lead < 0.2f) { if (sang > 5f && tone < 0.2f || lead < 0.2f && sang > 2f) { turned = !turned; shape = Shape.entries[(shape.ordinal + 1) % Shape.entries.size]; sang = 0f } }
        // a word lifts it at once and it sinks gently; the next word may lift it again a third of a second later, not earlier
        var want = word.coerceIn(0f, 1f); if (!up && want > low + STEP && clock - roseAt < REST_S) want = low + STEP * 0.9f
        calm = if (abs(want - tone) < 0.12f && tone > 0.3f) calm + dt else 0f; held += ((if (calm > 0.5f) 1f else 0f) - held) * min(1f, dt * 3f)
        tone += (want - tone) * min(1f, dt * (if (want > tone) 15f - 9f * soft else (3.2f - 1.6f * soft) * (1f - 0.5f * held)))
        if (up) { high = max(high, tone); if (tone < high - STEP) { up = false; low = tone } } else { low = min(low, tone); if (tone > low + STEP) { up = true; high = tone; roseAt = clock } }
        share = (0.04f + 0.88f * tone + 0.035f * held * sin(2f * PI.toFloat() * 0.7f * clock)).coerceIn(0f, 0.94f)
        since += dt; while (since >= TICK_S) { since -= TICK_S; at = (at + 1) % PAST; past[at] = share }
    }
    private fun ago(s: Float): Float { val u = (s / TICK_S).coerceIn(0f, PAST - 2f); val i = u.toInt(); val f = u - i; return past[(at - i + PAST) % PAST] * (1f - f) + past[(at - i - 1 + PAST) % PAST] * f }

    /** [bright] = the most light it may give, [drum] 0..1 = how strongly the rhythm drives: the more, the more of the picture behind it stays. */
    fun paint(mix: Frame, k: Float, main: Int, second: Int, accent: Int, bright: Float, drum: Float) {
        val w = k * smoothstep(0.05f, 0.7f, lead); if (w < 0.01f) return
        val other = pair(main, second, accent); val below = if (turned) other else main; val above = if (turned) main else other
        val gb = eyeGain(below).coerceAtMost(1f); val ga = eyeGain(above).coerceAtMost(1f); val q = if (a[0] < 0f) 1f else min(1f, step / 0.5f)
        for (ch in 0..2) { val x = gb * (below shr (16 - 8 * ch) and 255) / 255f; val y = ga * (above shr (16 - 8 * ch) and 255) / 255f; b[ch] += (x - b[ch]) * q; a[ch] = max(0f, a[ch]) + (y - max(0f, a[ch])) * q }
        val aside = 0.65f - 0.3f * drum.coerceIn(0f, 1f)
        for (c in 0 until g.cols) { val d = g.dist[c]; val s = ago(LAG_S * d)
            val reach = (s * if (taper) 1.14f - 0.42f * d else when (shape) { Shape.EVEN -> 1f; Shape.HILL -> 1.2f - 0.4f * d; Shape.WINGS -> 0.8f + 0.4f * d }).coerceIn(0.03f, 1f); val light = bright * (0.4f + 0.6f * min(1f, s / 0.85f)); val soft = 0.03f + 0.07f * reach
            for (r in 0 until g.rows) { val o = (c * g.rows + r) * 3; val y = 2f * g.y[r] - 1f; val h = abs(y)
                // brightest in the middle and once more at its edge, so that one sees it open
                val inside = smoothstep(reach + soft, reach - soft, h); val l = w * light * min(1f, inside * (1f - 0.5f * min(1f, h / reach)) + 0.3f * s * gauss(h - reach, 0.06f))
                val rest = 1f - w * (aside + (0.92f - aside) * inside); val side = smoothstep(-0.05f, 0.05f, y)
                for (ch in 0..2) { val x = mix.d[o + ch].coerceIn(0f, 1f) * rest; mix.d[o + ch] = 1f - (1f - x) * (1f - (l * (b[ch] + (a[ch] - b[ch]) * side)).coerceIn(0f, 1f)) }
            } }
    }

    /** The colour that goes with [main] for the other half: the evening's own if it can be told from it, else the one that lies opposite. */
    private fun pair(main: Int, second: Int, accent: Int): Int { val m = hue(main); for (x in intArrayOf(second, accent)) if (sat(x) > 0.45f) { val d = abs(hue(x) - m); if (min(d, 1f - d) > 0.13f) return x }; return opposite(main) }
    private val px = FloatArray(3)
    private fun hue(rgb: Int): Float { for (ch in 0..2) px[ch] = (rgb shr (16 - 8 * ch) and 255) / 255f; return hueOf(px) }
    private fun sat(rgb: Int): Float { for (ch in 0..2) px[ch] = (rgb shr (16 - 8 * ch) and 255) / 255f; return satOf(px) }

    companion object {
        private const val STEP = 0.14f; private const val REST_S = 0.36f; private const val LAG_S = 0.16f; private const val PAST = 24; private const val TICK_S = 1f / 60f
    }
}

/** The same as an effect of its own: nothing but the voice, on a dark wall; the two colours wander slowly through the palette. */
class VoiceWave(g: Geometry) : Effect(g) {
    private val ear = VoiceEar(); private val ai = AiEar(); private val light = VoiceLight(g).also { it.taper = true }; private val rgb = FloatArray(3)
    private fun colour(p: Palette, at: Float): Int { p.rgb(at, rgb); return rgbInt(rgb) }
    override fun render(c: Ctx) {
        // with the model it is really the voice, without it whatever plays in its range
        ear.step(c.dt, c.a); ai.step(c.dt, AiNow.heard, AiNow.labels); light.step(c.dt, 1f, if (c.a.silent) 0f else if (ai.ok) ear.loud * (0.12f + 0.88f * ai.vocal) else ear.loud, 0f)
        val at = t * 0.011f; val low = if (c.a.silent) 0f else 0.1f * c.a.bass          // the bass is only a breath at the floor
        if (low > 0.002f) { val m = colour(c.pal, at); for (col in 0 until g.cols) for (r in 0 until g.rows) { val v = low * smoothstep(0.3f, 0f, g.y[r]); if (v > 0.002f) out.set(col, r, v * (m shr 16 and 255) / 255f, v * (m shr 8 and 255) / 255f, v * (m and 255) / 255f) } }
        light.paint(out, 1f, colour(c.pal, at), colour(c.pal, at + 0.5f), colour(c.pal, at + 0.3f), 1f, 0f)
    }
    companion object {
        /** Not among the effects the director draws from: in Super Sync the voice comes by itself. */
        val EFFECTS: List<EffectInfo> = listOf(EffectInfo("voice_wave", "Voice Wave", "music", "rainbow") { VoiceWave(it) })
    }
}
