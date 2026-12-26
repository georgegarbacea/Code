package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A club drop for the wall and the heads at once.  Without bass the room is nearly dark; while the song climbs the light
 * climbs from the floor; and when the bass is there everything flashes on it and is dark in between – in figures that
 * change every two bars, with a gap before the next one, so that it never becomes one steady blinking.
 *
 * With [step]'s fast on, the strong parts and the end of the climb are a strobe that plays rhythms of sixteenths, as in
 * trance: about ten flashes a second, never more than [MOST_A_SECOND].  Such light can trigger seizures: the app warns
 * before it starts.  Without fast there are at most two or three flashes a second.
 */
class LevelsShow(private val g: Geometry) {
    enum class Stage { LOW, CLIMB, GROOVE, PEAK }
    enum class Figure { ALL, SIDES, ANSWER, OUTWARD, COLUMNS, RISING }

    /** 0..1: how much of this show is seen; it comes and goes softly. */
    var k = 0f; private set
    var stage = Stage.LOW; private set
    var figure = Figure.ALL; private set
    /** The light of the left and of the right head, 0..1. */
    val head = FloatArray(2)
    /** The colour the heads wear now: one for a whole bar, a wheel is a motor. */
    var headColour = 0f; private set
    /** The rhythm of this bar, one bit for every sixteenth. */
    private var bar = 0; private var lastTick = -1; private var div = 1; private var accent = 1f
    /** Flashes so far, for the tests. */
    var hits = 0; private set

    private val env = FloatArray(NUM_PROFILES)
    private val wait = FloatArray(NUM_PROFILES) { -1f }        // a column of a running figure fires after this many seconds
    private val headEnv = FloatArray(2)
    private var since = 9f; private var bassAge = 9f; private var lowFor = 9f
    private var beats = 0; private var n = 0; private var hue = 0f; private var white = 0f; private var climb = 0f; private var t = 0f
    private val inner = IntArray(NUM_PROFILES) { if (it < NUM_PROFILES / 2) NUM_PROFILES / 2 - 1 - it else it - NUM_PROFILES / 2 }    // 0 = beside the fireplace

    private fun fire(col: Int) { env[col] = 1f }
    private fun left(col: Int) = col < NUM_PROFILES / 2

    fun step(dt: Float, on: Boolean, a: AudioFeatures, m: MusicMoment, beat: Boolean, kick: Boolean, fast: Boolean = false) {
        k += ((if (on) 1f else 0f) - k) * min(1f, dt * 5f); if (!on && k < 0.01f) { k = 0f; return }
        t += dt; since += dt; bassAge += dt
        if (kick) bassAge = 0f
        val climbing = m.part == SongPart.BUILD || a.buildup > 0.5f
        val was = stage
        stage = when {
            a.silent -> Stage.LOW
            !climbing && (m.part == SongPart.BREAK || m.part == SongPart.INTRO || a.breakdown) && a.energy < 0.4f -> Stage.LOW
            bassAge > 2.2f -> if (climbing) Stage.CLIMB else Stage.LOW
            climbing && m.part != SongPart.DROP -> Stage.CLIMB
            m.part == SongPart.CHORUS || m.part == SongPart.DROP || a.energy > 0.7f -> Stage.PEAK
            else -> Stage.GROOVE
        }
        climb += ((if (stage == Stage.CLIMB) 0.2f + 0.8f * max(m.tension, a.buildup).coerceIn(0f, 1f) else 0f) - climb) * min(1f, dt * (if (stage == Stage.CLIMB) 1.5f else 8f))
        // the bass is back after a pause: the whole room at once, white
        val back = lowFor > 3f && (stage == Stage.PEAK || stage == Stage.GROOVE)
        lowFor = if (stage == Stage.LOW || stage == Stage.CLIMB) lowFor + dt else 0f
        if (back) { beats = 0; n = 0; figure = Figure.ALL; white = 1f }
        if (beat) {
            beats++
            if (beats % 8 == 0) { val f = Figure.entries; figure = if (stage == Stage.PEAK && beats % 32 == 0) Figure.ALL else f[(figure.ordinal + 1) % f.size]; n = 0; if (stage == Stage.PEAK) white = 0.8f }
            if (beats % 4 == 0) { hue = (hue + 0.29f) % 1f; headColour = hue }
        }
        // the bass itself where it can be heard, the beat where a wall of sound hides it
        val bpm = if (a.bpm in 60f..200f) a.pulseBpm else 120f
        // sixteenths; eighths where sixteenths would be too fast for the wall
        val fine = if (bpm / 60f * 4f <= MOST_A_SECOND) 4 else 2
        val tick = (a.beatPhase.coerceIn(0f, 0.999f) * fine).toInt(); val ticked = tick != lastTick || beat; lastTick = tick
        val strobing = fast && !a.silent && (stage == Stage.PEAK || stage == Stage.CLIMB && climb > 0.45f)
        div = if (strobing) fine else 1
        if (strobing) {
            val sixteenth = (beats % 4) * 4 + tick * (4 / fine)
            val mask = if (stage == Stage.CLIMB) (if (climb > 0.75f) ROLL else EIGHTHS) else BARS[(beats / 4) % BARS.size]
            if (ticked && since > 0.8f / MOST_A_SECOND && mask shr (15 - sixteenth) and 1 == 1) { since = 0f; hits++; accent = if (tick == 0) 1f else 0.85f; launch() }
        } else accent = 1f
        val hit = !strobing && (kick || beat && stage == Stage.CLIMB || beat && stage == Stage.PEAK && since > 0.42f) && since > MIN_GAP_S && !a.silent
        val gap = stage == Stage.PEAK && beats % 16 == 15                // one beat of darkness before the next figure
        if (hit && stage != Stage.LOW && !gap) { since = 0f; hits++; launch() }
        // a strobe is square: full for two pictures of the wall, then out at once; a single flash dies away
        val fall = if (div > 1) (if (since < 0.04f) 1f else exp(-dt * bpm / 60f * 7f * div)) else exp(-dt * bpm / 60f * 3.6f)
        for (c in 0 until NUM_PROFILES) {
            env[c] *= fall
            if (wait[c] >= 0f) { wait[c] -= dt; if (wait[c] < 0f) fire(c) }
        }
        for (s in 0..1) headEnv[s] *= fall
        white *= exp(-dt * 2.5f)
        // between the songs' strong parts one head alone wanders in a faint light
        val lone = if ((t / 6f).toInt() % 2 == 0) 0 else 1
        for (s in 0..1) {
            val want = when (stage) {
                Stage.LOW -> if (s == lone && !a.silent) 0.07f else 0f
                Stage.CLIMB -> headEnv[s] * (0.2f + 0.6f * climb)
                Stage.GROOVE -> 0.6f * headEnv[s]
                Stage.PEAK -> min(1f, headEnv[s] * 1.25f)
            }
            head[s] += (want - head[s]) * min(1f, dt * (if (want > head[s] && stage != Stage.LOW) 60f else if (stage == Stage.LOW) 2f else if (div > 1) 60f else 25f))
        }
    }

    private fun launch() {
        val i = n++
        for (c in 0 until NUM_PROFILES) wait[c] = -1f
        if (stage == Stage.CLIMB) { env.fill(1f); headEnv.fill(1f); return }
        when (figure) {
            Figure.ALL -> { env.fill(1f); headEnv.fill(1f) }
            Figure.SIDES -> { for (c in 0 until NUM_PROFILES) if (left(c) == (i % 2 == 0)) fire(c); headEnv[i % 2] = 1f }
            Figure.ANSWER -> if (i % 2 == 0) env.fill(1f) else headEnv.fill(1f)
            Figure.OUTWARD -> { if (div > 1) { for (c in 0 until NUM_PROFILES) if (inner[c] / 2 == i % 3) fire(c) } else for (c in 0 until NUM_PROFILES) wait[c] = inner[c] * 0.035f; headEnv.fill(1f) }
            Figure.COLUMNS -> { for (c in 0 until NUM_PROFILES) if (inner[c] % 2 == i % 2) fire(c); headEnv[i % 2] = 1f }
            Figure.RISING -> {                                  // two, four, all of them – and a dark beat
                val reach = when (i % 4) { 0 -> 2; 1 -> 4; 2 -> 6; else -> 0 }
                for (c in 0 until NUM_PROFILES) if (inner[c] < reach) fire(c)
                if (reach >= 4) headEnv.fill(1f)
            }
        }
    }

    /** Over the picture of the wall, as far as the show is on. */
    fun paint(mix: Frame, pal: Palette) {
        if (k <= 0f) return
        val a = pal.rgb(hue).copyOf(); val b = pal.rgb(hue + 0.37f).copyOf()
        for (c in listOf(a, b)) { val top = max(0.05f, maxOf(c[0], c[1], c[2])); for (ch in 0..2) c[ch] = c[ch] / top }
        val lone = 0.5f + 0.5f * sin(t * 0.5f * PI.toFloat() / 3f)
        for (col in 0 until NUM_PROFILES) {
            val c = if (figure == Figure.COLUMNS && inner[col] % 2 == 1 || figure == Figure.SIDES && !left(col)) b else a
            for (r in 0 until mix.rows) {
                val y = g.y[r]; val o = mix.idx(col, r)
                val v = when (stage) {
                    Stage.LOW -> 0.10f * gauss(y - lone, 0.12f) * (if (inner[col] <= 1) 1f else 0.25f)       // a faint glow beside the fireplace
                    Stage.CLIMB -> { val up = 1f - smoothstep(climb - 0.12f, climb + 0.05f, y); up * (0.15f + 0.65f * climb * env[col]) }
                    Stage.GROOVE -> 0.6f * env[col] * (0.45f + 0.55f * (1f - abs(y - 0.5f) * 1.4f).coerceIn(0f, 1f))
                    Stage.PEAK -> env[col] * accent
                }
                val w = if (stage == Stage.PEAK) white * env[col] else 0f
                for (ch in 0..2) { val x = ((c[ch] + (1f - c[ch]) * w) * v).coerceIn(0f, 1f); mix.d[o + ch] += (x - mix.d[o + ch]) * k }
            }
        }
    }

    companion object {
        const val MIN_GAP_S = 0.4f
        const val MOST_A_SECOND = 12f
        private const val EIGHTHS = 0b1010101010101010
        private const val ROLL = 0b1111111111111111
        /** Eight bars: rhythms with holes in them, a full roll, and a dark beat before it starts again. */
        private val BARS = intArrayOf(0b1111101011111010, 0b1111101011111111, 0b1000100010101111, 0b1111111111111111,
            0b1011101110111011, 0b1111101011111010, 0b1010101011111111, 0b1111111111110000)
    }
}
