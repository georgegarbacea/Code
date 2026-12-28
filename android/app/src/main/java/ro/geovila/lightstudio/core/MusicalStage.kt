package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAU = 2f * PI.toFloat()

/** The dances panels and heads do together.  Which one it is follows from the figure of the heads: both are drawn from the same numbers of [MusicalStage]. */
enum class JointDance(val label: String, val hint: String, vararg val moves: HeadMove) {
    CENTER_EXPANSION("Deschidere din centru", "Lumina pleacă de la șemineu, fasciculele se deschid odată cu ea", HeadMove.FAN_OPENING, HeadMove.SYMMETRICAL_EXPANSION, HeadMove.MIRROR_SWEEP),
    CENTER_COLLISION("Ciocnire la mijloc", "Lumina vine din margini, fasciculele se întâlnesc", HeadMove.CENTER_CONVERGENCE, HeadMove.FAN_CLOSING, HeadMove.CROSS_BEAM),
    ORBIT("Orbită", "Lumina se rotește pe perete, capetele fac cercuri", HeadMove.CIRCULAR_ORBIT, HeadMove.COUNTER_ROTATION, HeadMove.DOUBLE_CIRCLE),
    DOUBLE_HELIX("Spirală dublă", "Două unde se încrucișează, capetele fac un opt", HeadMove.FIGURE_EIGHT, HeadMove.DIAGONAL_CROSSING, HeadMove.BUTTERFLY),
    BASS_VOLCANO("Vulcan", "Lumina urcă de jos, fasciculele se ridică", HeadMove.WAVE_MOTION, HeadMove.CEILING_WASH),
    PING_PONG("Ping-pong", "Stânga, dreapta – panouri și capete", HeadMove.ALTERNATING_SWEEP, HeadMove.PENDULUM, HeadMove.PARALLEL_SWEEP, HeadMove.WALL_SWEEP),
    HEARTBEAT("Bătaie de inimă", "Totul pulsează odată cu basul", HeadMove.BEAT_STEP, HeadMove.STATIC),
    ENERGY_TUNNEL("Tunel", "Adâncime pe perete, fasciculele se strâng și se deschid", HeadMove.TUNNEL, HeadMove.SPIRAL_MOVEMENT, HeadMove.PRISM_EXPANSION),
    LIQUID_MOTION("Lichid", "Unde lungi și line", HeadMove.SLOW_DRIFT, HeadMove.CINEMATIC_HOLD, HeadMove.GOBO_PROJECTION, HeadMove.SEARCHLIGHT),
    FREEZE_AND_RELEASE("Oprire și eliberare", "Stă pe loc când se oprește basul și se deschide când revine", HeadMove.FREEZE_RELEASE);

    companion object {
        private val BY_MOVE = entries.flatMap { d -> d.moves.map { it to d } }.toMap()
        fun of(m: HeadMove): JointDance = BY_MOVE[m] ?: LIQUID_MOTION
    }
}

/**
 * How long the pictures of an effect take until they come back, in seconds of its own time, measured picture by picture on all
 * effects (what is not here has no cycle of its own: it answers strokes, or it never comes back).  With [fit] a cycle lasts 1, 2,
 * 4 … 64 beats, so the light is where it was when the phrase begins again.
 */
object EffectCycles {
    /** One beat is this much of the time of an effect: they were all made for about 120 beats a minute. */
    const val BEAT_S = 0.5f
    val SECONDS: Map<String, Float> = mapOf("bass_pulse" to 20f, "rainbow_waves" to 10f, "scanner" to 4f, "color_wash" to 25f, "horizontal_pulse" to 33.333f, "oscilloscope" to 20f, "milkdrop" to 14.288f, "bounce" to 33.333f, "glitch" to 20f, "rainbow_slow" to 33.333f,
        "tricolor" to 2.8563f, "radar" to 2f, "elevator" to 1f, "candy_cane" to 2f, "glow_sticks" to 2f, "synth_sun" to 4f, "supernova" to 2.0944f, "music_bars" to 9.8042f, "ripple_effect" to 3.1417f, "gravity_rings" to 2.0021f, "black_hole" to 1.1236f,
        "sig_helix" to 1.2819f, "interference" to 0.4889f, "wormhole" to 21.308f, "event_horizon" to 5.2354f, "stage_beams" to 4f, "bass_speakers" to 0.4222f, "breath" to 9f)
    /** Beats of one cycle at the ordinary pace; 0 = it has none. */
    fun beats(id: String): Int { val s = SECONDS[id] ?: return 0; return 1 shl (ln(s / BEAT_S) / ln(2f)).roundToInt().coerceIn(0, 6) }
    /** How much faster or slower its time has to run for that. */
    fun fit(id: String): Float { val s = SECONDS[id] ?: return 1f; return s / (BEAT_S * beats(id)) }
}

/** The same music on the clock of the show: every effect that looks at the beat sees the one that panels and heads are on. */
internal fun AudioFeatures.onClock(c: MasterClock): AudioFeatures = if (!c.sure || silent) this else AudioFeatures(t, level, bass, sub, mid, high, bands, peaks, waveform, onset, 60f / c.spb, bpmConfidence, c.phase, c.beat, kickCount, dropCount, energy, energyLong, buildup, breakdown, silent, silenceS, rmsDb, gateDb, learning,
    loudDb, fullDb, meter, if (meter == 3) beats else c.beat, snareCount, hatCount, note, noteHeight, noteSure, groove, grooveDense, grooveForce, quick, blows, blowHard, blowAt, blowWhat, chord, chordN, regular, strokes, x, low)

/**
 * What panels and heads have in common in one moment: one position in the music, one set of numbers for the picture in the room.
 * The heads turn them into pan and tilt (each with the calibration of its own), the wall into light: the picture of the running
 * effect is lit where the figure is, and the bass makes both larger.
 */
class MusicalStage(private val g: Geometry) {
    // ---- the time
    /** Beats that never run backwards: everything that travels is drawn from this. */
    var position = 0f; private set
    var beatPhase = 0f; private set; var beatConfidence = 0f; private set; var beatPeriod = 0.5f; private set
    /** On the clock of the show (seconds). */
    var nextBeatAt = 0f; private set
    // ---- the music, all 0..1 and without steps
    var musicalEnergy = 0f; private set; var rhythmStrength = 0f; private set; var energyTrend = 0f; private set
    /** The last stroke of the bass, as strong as it was, dying away within the beat. */
    var bassImpact = 0f; private set
    // ---- the picture: x -1 left .. 1 right, y 0 floor .. 1 top of the panels
    var centerX = 0f; private set; var centerY = 0.5f; private set
    /** 0..1: how far from the middle the light reaches. */
    var radius = 0.5f; private set
    var rotationAngle = 0f; private set
    /** 0 = the two beams are together, 1 = as far apart as they go. */
    var expansion = 0.5f; private set
    /** 0..1 along the wave that runs over the wall. */
    var wavePosition = 0f; private set
    /** -1 = to the left or together, 1 = to the right or apart. */
    var direction = 1f; private set
    var brightness = 0.3f; private set; var movementAmplitude = 0.5f; private set
    var dance = JointDance.LIQUID_MOTION; private set
    /** 0..1: how much of the light goes with the figure. */
    var depth = 0f; private set
    private var before = JointDance.LIQUID_MOTION; private var swap = 1f; private var time = 0f; private var hitF = 0f; private var hitAge = 9f; private var lastX = 0f; private var lastE = 0f; private var angle2 = 0f; private var eWas = 0f
    private val n = NUM_PROFILES * g.rows; private val field = FloatArray(n) { 1f }; private var copy = FloatArray(n * 3)

    /** Seconds since the last stroke of the bass. */
    val sinceHit: Float get() = hitAge
    /** A stroke of the bass, [force] 0..1. */
    fun hit(force: Float) { if (force >= bassImpact) { hitF = force.coerceIn(0f, 1f); hitAge = 0f } }

    /** The stroke that has just begun is stronger than it seemed. */
    fun more(force: Float) { if (hitAge < 0.12f) hitF = max(hitF, force.coerceIn(0f, 1f)) }

    fun step(dt: Float, clock: MasterClock, confidence: Float, walk: Float, energy: Float, force: Float, figure: HeadChoreographer, size: Float, amount: Float) {
        time += dt; position = walk; beatPhase = clock.phase; beatConfidence = confidence; beatPeriod = clock.spb; nextBeatAt = time + clock.toNext
        musicalEnergy += (energy - musicalEnergy) * min(1f, dt * (if (energy > musicalEnergy) 5f else 2.5f)); rhythmStrength = force; eWas += (musicalEnergy - eWas) * min(1f, dt / 4f); energyTrend = (musicalEnergy - eWas).coerceIn(-1f, 1f)
        hitAge += dt; bassImpact = hitF * envelope(hitAge, 0f, 0.05f, 0.30f * clock.spb)
        val d = JointDance.of(figure.move); if (d != dance) { before = dance; dance = d; swap = 0f }; swap = min(1f, swap + dt / clock.spb.coerceIn(0.3f, 1f))
        val xl = figure.figure[0]; val yl = figure.figure[1]; val xr = figure.figure[2]; val yr = figure.figure[3]
        val soft = min(1f, dt * 10f); centerX += ((xl + xr) / 2 - centerX) * soft; centerY += (((yl + yr) / 2 * 0.5f + 0.5f).coerceIn(0f, 1f) - centerY) * soft
        val e = (abs(xr - xl) / 2f / max(0.25f, size)).coerceIn(0f, 1f); expansion += (e - expansion) * soft
        radius = (0.18f + 0.62f * expansion + 0.3f * bassImpact).coerceIn(0f, 1.15f)          // the bass makes every ring larger
        rotationAngle = atan2(yl - 0.1f, xl); angle2 = atan2(yr - 0.1f, xr); wavePosition = (walk / 4f).let { it - floor(it) }
        val way = if (abs(xl + xr) > abs(xr - xl)) centerX - lastX else expansion - lastE; if (abs(way) > 1e-4f) direction = if (way > 0f) 1f else -1f; lastX = centerX; lastE = expansion
        movementAmplitude = size; brightness = light(musicalEnergy)
        val want = amount * (0.22f + 0.5f * force); depth += (want - depth) * min(1f, dt * 2f)
        // where the figure is there is light; how much there is altogether stays the same
        var sum = 0f; for (c in 0 until NUM_PROFILES) for (r in 0 until g.rows) { val v = shape(dance, c, r).let { if (swap < 1f) it * swap + shape(before, c, r) * (1f - swap) else it }.coerceIn(0f, 1.2f); field[c * g.rows + r] = v; sum += v }
        val k = 1f / max(0.12f, sum / n); for (i in 0 until n) field[i] = min(2f, field[i] * k)
    }

    private fun shape(d: JointDance, c: Int, r: Int): Float {
        val x = 2f * g.x[c] - 1f; val y = g.y[r]; val far = hypot(x, (y - g.centerY) * 0.6f); val w = position
        return when (d) {
            JointDance.CENTER_EXPANSION -> 0.7f * smoothstep(radius + 0.22f, radius - 0.12f, far - 0.2f) + 0.6f * gauss(far - 0.2f - radius, 0.11f)
            JointDance.CENTER_COLLISION -> { val e = 0.95f * expansion - 0.25f * bassImpact; 0.6f * smoothstep(e - 0.2f, e + 0.2f, far - 0.15f) + 0.65f * gauss(far - 0.2f - e, 0.12f) }
            JointDance.ORBIT -> { val a = atan2((y - 0.5f) * 1.5f, x); val p = 0.5f + 0.5f * cos(a - rotationAngle); val q = 0.5f + 0.5f * cos(a - angle2); 0.12f + max(p * p * p, q * q * q) }
            JointDance.DOUBLE_HELIX -> { val h = 0.20f + 0.24f * expansion; val a = TAU * (0.7f * x + w / 8f); val b = 0.13f + 0.12f * bassImpact; 0.12f + max(gauss(y - 0.5f - h * sin(a), b), gauss(y - 0.5f + h * sin(a), b)) }
            JointDance.BASS_VOLCANO -> { val h = 0.25f + 0.6f * centerY + 0.35f * bassImpact - 0.35f * abs(x) * (1f - centerY); 0.15f + 0.65f * smoothstep(h + 0.16f, h - 0.16f, y) + 0.5f * gauss(y - h, 0.08f) }
            JointDance.PING_PONG -> { val m = if (abs(centerX) > 0.04f || before == d) (1.35f * centerX / max(0.25f, movementAmplitude)).coerceIn(-0.8f, 0.8f) else 0.65f * sin(TAU * w / 8f).let { if (it > 0) 1f else -1f }; 0.12f + gauss(x - m, 0.42f + 0.25f * bassImpact) }
            JointDance.HEARTBEAT -> 0.45f + 0.55f * smoothstep(1.1f, 0.2f, far - 0.6f * bassImpact)
            JointDance.ENERGY_TUNNEL -> { val m = max(abs(x), abs(y - 0.5f) * 1.7f); val v = 0.5f + 0.5f * cos(TAU * (1.4f * m - w / 4f)); 0.15f + 0.85f * v * v }
            JointDance.LIQUID_MOTION -> 0.55f + 0.24f * sin(TAU * (0.5f * x + w / 16f) + 1.3f * y) + 0.2f * sin(TAU * (0.8f * y - w / 32f) + 1.7f * x)
            JointDance.FREEZE_AND_RELEASE -> 0.25f + 0.75f * smoothstep(radius + 0.35f, radius - 0.1f, abs(x) - 0.1f)
        }
    }

    /** What the light of a point is multiplied with. */
    fun lit(i: Int): Float = 1f + depth * (field[i] - 1f)
    /** The stroke of the bass there: the whole installation feels it, and the figure most. */
    fun pulse(i: Int): Float = bassImpact * (0.55f + 0.45f * min(1f, field[i]))

    /** The bass bends the picture itself: everything moves away from the fireplace and comes back within the beat.  The effect runs on as if nothing had been. */
    fun bend(mix: Frame, k: Float) {
        val a = bassImpact * k; if (a < 0.015f) return
        val rows = g.rows; if (copy.size != mix.d.size) copy = FloatArray(mix.d.size); mix.d.copyInto(copy)
        for (c in 0 until NUM_PROFILES) { val i = g.inner[c] / (1f + 0.7f * a); val i0 = i.toInt(); val fi = i - i0; val left = c < 6; val ca = if (left) 5 - i0 else 6 + i0; val cb = if (i0 >= 5) ca else if (left) ca - 1 else ca + 1
            for (r in 0 until rows) { val y = (g.centerY + (g.y[r] - g.centerY) / (1f + a)) * rows - 0.5f; val r0 = floor(y).toInt().coerceIn(0, rows - 1); val r1 = min(rows - 1, r0 + 1); val fr = (y - r0).coerceIn(0f, 1f); val o = mix.idx(c, r)
                val p = mix.idx(ca, r0); val q = mix.idx(ca, r1); val s = mix.idx(cb, r0); val u = mix.idx(cb, r1)
                for (ch in 0..2) { val v = copy[p + ch] * (1 - fr) + copy[q + ch] * fr; val w = copy[s + ch] * (1 - fr) + copy[u + ch] * fr; mix.d[o + ch] = v * (1 - fi) + w * fi } } }
    }

    companion object {
        /** From the energy of the music, 0..1, to what is seen: none of it is a step, and all of it is small where the music is weak. */
        fun light(e: Float) = 0.10f + 0.46f * e.coerceIn(0f, 1f).pow(1.2f)
        fun reach(e: Float) = e.coerceIn(0f, 1f).pow(1.5f)
        fun speed(e: Float) = e.coerceIn(0f, 1f).pow(1.7f)
    }
}
