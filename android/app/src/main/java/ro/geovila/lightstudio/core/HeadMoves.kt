package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Where the light of a figure lands. */
enum class Surface { WALL, CEILING, TURNS }

/**
 * What the two heads can do together.  Every one is a smooth way of so many beats ([beats]) and never a list of places the
 * motors are thrown to; [at] says where a head is at any moment of the music, x to the right and y up, -1..1.
 */
enum class HeadMove(val label: String, val minimumEnergy: Int, val optimalEnergy: Int, val maximumEnergy: Int, val beats: Int, val amplitude: Float, val relation: String, val surface: Surface, val bars: Int) {
    STATIC("Pe loc", 0, 10, 60, 32, 0.2f, "simetric", Surface.WALL, 8),
    CINEMATIC_HOLD("Oprire cinematică", 0, 18, 60, 32, 0.7f, "simetric", Surface.TURNS, 16),
    SLOW_DRIFT("Plutire lentă", 0, 20, 55, 32, 0.6f, "oglindă", Surface.TURNS, 16),
    PENDULUM("Pendul", 15, 45, 80, 8, 0.8f, "paralel", Surface.WALL, 8),
    MIRROR_SWEEP("Baleiaj în oglindă", 25, 55, 95, 8, 0.85f, "oglindă", Surface.TURNS, 8),
    PARALLEL_SWEEP("Baleiaj paralel", 25, 55, 95, 8, 0.85f, "paralel", Surface.TURNS, 8),
    CROSS_BEAM("Raze încrucișate", 35, 65, 100, 8, 0.7f, "încrucișat", Surface.WALL, 8),
    FAN_OPENING("Evantai care se deschide", 20, 62, 100, 16, 0.95f, "se despart", Surface.TURNS, 4),
    FAN_CLOSING("Evantai care se închide", 15, 50, 85, 16, 0.9f, "se întâlnesc", Surface.TURNS, 4),
    BUTTERFLY("Fluture", 30, 58, 90, 8, 0.8f, "oglindă", Surface.TURNS, 8),
    FIGURE_EIGHT("Opt culcat", 25, 55, 90, 16, 0.85f, "decalat", Surface.TURNS, 8),
    CIRCULAR_ORBIT("Cerc", 20, 52, 90, 8, 0.75f, "paralel", Surface.CEILING, 8),
    COUNTER_ROTATION("Cercuri opuse", 30, 64, 100, 8, 0.8f, "oglindă", Surface.CEILING, 8),
    DOUBLE_CIRCLE("Cerc dublu", 35, 66, 100, 8, 0.8f, "jumătate de tur", Surface.TURNS, 8),
    CENTER_CONVERGENCE("Adunare la mijloc", 15, 55, 90, 32, 0.95f, "se întâlnesc", Surface.TURNS, 8),
    ALTERNATING_SWEEP("Întrebare și răspuns", 30, 62, 100, 8, 0.85f, "pe rând", Surface.WALL, 8),
    WAVE_MOTION("Val", 20, 50, 85, 8, 0.7f, "decalat un sfert", Surface.TURNS, 8),
    TUNNEL("Tunel", 30, 60, 95, 16, 0.85f, "oglindă", Surface.CEILING, 8),
    SEARCHLIGHT("Reflector de căutare", 20, 48, 85, 16, 0.9f, "independent", Surface.TURNS, 8),
    DIAGONAL_CROSSING("Diagonale", 35, 68, 100, 8, 0.85f, "încrucișat", Surface.TURNS, 8),
    SYMMETRICAL_EXPANSION("Deschidere în trepte", 30, 66, 100, 16, 0.95f, "se despart", Surface.WALL, 4),
    SPIRAL_MOVEMENT("Spirală", 30, 60, 95, 16, 0.9f, "oglindă", Surface.CEILING, 8),
    BEAT_STEP("Pași pe bătaie", 45, 74, 100, 8, 0.85f, "oglindă", Surface.WALL, 8),
    FREEZE_RELEASE("Oprire și pornire", 45, 72, 100, 8, 0.85f, "oglindă", Surface.TURNS, 8),
    GOBO_PROJECTION("Modele pe perete", 0, 28, 70, 32, 0.35f, "simetric", Surface.WALL, 16),
    PRISM_EXPANSION("Prismă care se deschide", 40, 78, 100, 16, 0.5f, "se despart", Surface.CEILING, 8),
    CEILING_WASH("Lumină pe tavan", 5, 32, 75, 32, 0.7f, "decalat", Surface.CEILING, 16),
    WALL_SWEEP("Mângâiere pe perete", 10, 38, 80, 16, 0.85f, "decalat", Surface.WALL, 8);

    /** Really crosses the room when it is danced as fast as the motors can: for the strongest passages. */
    val crosses: Boolean get() = this in WILD
    /** Each head stays on its own side: half the way, so it can be danced twice as fast. */
    internal val narrow: Boolean get() = this in NARROW

    /** [b] = beats since the figure began, [s] = -1 the left head, +1 the right one; [o] gets x and y. */
    fun at(b: Float, s: Float, o: FloatArray) {
        val w = TAU * b / beats; var x: Float; var y: Float
        when (this) {
            STATIC -> { x = 0.45f * s; y = 0.1f }
            CINEMATIC_HOLD -> { val n = floor(b / 32f).toInt(); val q = glide(b / 32f - n, 0.3f); val u = HOLDS[Math.floorMod(n - 1, 4)]; val v = HOLDS[Math.floorMod(n, 4)]; x = s * (u[0] + (v[0] - u[0]) * q); y = u[1] + (v[1] - u[1]) * q }
            SLOW_DRIFT -> { x = s * (0.4f + 0.45f * sin(w)); y = 0.15f + 0.35f * sin(0.5f * w + 1f) }
            PENDULUM -> { val q = sin(w); x = q; y = 0.35f * q * q - 0.1f }
            MIRROR_SWEEP -> { x = s * (0.45f - 0.55f * cos(w)); y = 0.2f }
            PARALLEL_SWEEP -> { x = sin(w); y = 0.15f + 0.15f * cos(2f * w) }
            CROSS_BEAM -> { x = -s * (0.3f + 0.6f * sin(w)); y = 0.25f + 0.3f * cos(w) }
            FAN_OPENING -> { val q = glide(b / beats - floor(b / beats), 0.3f) * (1f - glide((b / beats - floor(b / beats) - 0.65f) / 0.35f, 1f)); x = s * (0.05f + 0.95f * q); y = -0.1f + 0.6f * q }
            FAN_CLOSING -> { val q = glide(b / beats - floor(b / beats), 0.55f) * (1f - glide((b / beats - floor(b / beats) - 0.75f) / 0.25f, 1f)); x = s * (1f - 0.95f * q); y = 0.5f - 0.6f * q }
            BUTTERFLY -> { x = s * (0.55f + 0.4f * sin(w)); y = -0.2f + 0.85f * sin(w + 0.9f).let { it * it } }
            FIGURE_EIGHT -> { val v = w + (if (s > 0f) 0.6f else 0f); x = sin(v); y = 0.1f + 0.6f * sin(2f * v) }
            CIRCULAR_ORBIT -> { x = 0.85f * cos(w); y = 0.1f + 0.7f * sin(w) }
            COUNTER_ROTATION -> { x = s * (0.15f + 0.75f * cos(w)); y = 0.1f + 0.7f * sin(w) }
            DOUBLE_CIRCLE -> { val v = w + (if (s > 0f) PI.toFloat() else 0f); x = 0.8f * cos(v); y = 0.1f + 0.65f * sin(v) }
            CENTER_CONVERGENCE -> { val q = glide(b / beats, 0.95f); x = s * (1f - 0.97f * q); y = 0.6f - 0.35f * q + 0.06f * sin(TAU * b / 8f) * (1f - q) }
            // the one answers while the other waits
            ALTERNATING_SWEEP -> { val v = TAU * b / 16f; val mine = if (s < 0f) sin(v) else -sin(v); val q = max(0f, mine); x = s * (0.9f - 1.3f * q * q); y = 0.1f + 0.3f * q }
            WAVE_MOTION -> { val v = w + (if (s > 0f) 0.5f * PI.toFloat() else 0f); x = s * 0.5f + 0.25f * cos(v); y = 0.1f + 0.75f * sin(v) }
            TUNNEL -> { val r = 0.55f - 0.35f * cos(w); x = s * 0.2f + r * cos(2f * w) * s; y = 0.1f + 0.8f * r * sin(2f * w) }
            SEARCHLIGHT -> { x = 0.75f * sin(w * 0.77f + s) + 0.2f * sin(w * 1.31f); y = 0.1f + 0.5f * sin(w * 0.61f + 2f * s) }
            DIAGONAL_CROSSING -> { val q = sin(w); x = s * q; y = 0.1f + 0.7f * q }
            SYMMETRICAL_EXPANSION -> { val n = floor(b / 4f).toInt(); val q = b / 4f - n; val k = Math.floorMod(n, 4); val u = STEPS[Math.floorMod(k - 1, 4)] + (STEPS[k] - STEPS[Math.floorMod(k - 1, 4)]) * glide(q, 0.35f); x = s * u; y = -0.15f + 0.75f * u }
            SPIRAL_MOVEMENT -> { val r = 0.15f + 0.75f * (0.5f - 0.5f * cos(w)); x = s * r * cos(2f * w); y = 0.1f + 0.8f * r * sin(2f * w) }
            BEAT_STEP -> { val n = floor(b / 2f).toInt(); val q = glide(b / 2f - n, 0.42f); val u = PLACES[Math.floorMod(n - 1, 4)]; val v = PLACES[Math.floorMod(n, 4)]; x = s * (u[0] + (v[0] - u[0]) * q); y = u[1] + (v[1] - u[1]) * q }
            // time itself slows down and stands for two beats of eight
            FREEZE_RELEASE -> { val n = floor(b / 8f); val q = b - 8f * n; val v = TAU * (n + 0.5f - 0.5f * cos(PI.toFloat() * min(1f, q / 6f))) ; x = s * (0.45f + 0.5f * sin(v)); y = 0.15f + 0.5f * sin(v + 1.2f) }
            GOBO_PROJECTION -> { x = s * (0.5f + 0.2f * sin(w)); y = 0.2f + 0.15f * cos(w) }
            PRISM_EXPANSION -> { val q = 0.5f - 0.5f * cos(w); x = s * (0.15f + 0.8f * q); y = 0.45f + 0.35f * q }
            CEILING_WASH -> { val v = w + (if (s > 0f) 2.1f else 0f); x = s * 0.3f + 0.55f * cos(v); y = 0.35f + 0.4f * sin(v) }
            WALL_SWEEP -> { val v = w + (if (s > 0f) 0.8f else 0f); x = 0.95f * sin(v); y = 0.05f + 0.12f * sin(2f * v) }
        }
        o[0] = x; o[1] = y
    }

    /** How the light is shared between the heads while they move, 0..1. */
    fun light(b: Float, s: Float): Float = when (this) {
        ALTERNATING_SWEEP -> { val v = sin(TAU * b / 16f) * (if (s < 0f) 1f else -1f); 0.25f + 0.75f * smoothstep(-0.25f, 0.25f, v) }
        FREEZE_RELEASE -> { val q = b - 8f * floor(b / 8f); if (q > 6.2f && q < 7.8f) 0.55f else 1f }
        else -> 1f
    }
    /** Small, turning or still: what the beam wears with it (0 = free, 1 = a pattern, 2 = a prism, 3 = a hard clear beam). */
    val wear: Int get() = when (this) { GOBO_PROJECTION, CINEMATIC_HOLD, STATIC, CEILING_WASH -> 1; PRISM_EXPANSION, TUNNEL, DOUBLE_CIRCLE -> 2; SEARCHLIGHT, BEAT_STEP, FREEZE_RELEASE, CROSS_BEAM -> 3; else -> 0 }

    companion object {
        private val WILD = setOf(PENDULUM, PARALLEL_SWEEP, MIRROR_SWEEP, CROSS_BEAM, BUTTERFLY, FIGURE_EIGHT, CIRCULAR_ORBIT, COUNTER_ROTATION, DOUBLE_CIRCLE, WAVE_MOTION, TUNNEL, SEARCHLIGHT, DIAGONAL_CROSSING, SPIRAL_MOVEMENT, BEAT_STEP, FREEZE_RELEASE, WALL_SWEEP)
        private val NARROW = setOf(MIRROR_SWEEP, CROSS_BEAM, BUTTERFLY, WAVE_MOTION, FAN_OPENING, FAN_CLOSING, SYMMETRICAL_EXPANSION)
        internal const val TAU = 2f * PI.toFloat()
        private val HOLDS = arrayOf(floatArrayOf(0.35f, 0.3f), floatArrayOf(0.85f, 0.05f), floatArrayOf(-0.25f, 0.55f), floatArrayOf(0.6f, 0.7f))
        private val PLACES = arrayOf(floatArrayOf(0.25f, 0.5f), floatArrayOf(0.8f, 0.1f), floatArrayOf(-0.3f, 0.35f), floatArrayOf(0.6f, 0.7f))
        private val STEPS = floatArrayOf(0.2f, 0.45f, 0.7f, 0.98f)
        /** From 0 to 1 within the first [part] of the way, without a jerk at either end. */
        private fun glide(q: Float, part: Float): Float { val k = (q / part).coerceIn(0f, 1f); return k * k * k * (k * (6f * k - 15f) + 10f) }

        /** Heads that move the way the light on the wall does. */
        fun goingWith(f: Flow, fam: EffectFamily, energy: Int): Set<HeadMove> {
            val own = when (f) {
                Flow.OUT -> listOf(FAN_OPENING, SYMMETRICAL_EXPANSION, PRISM_EXPANSION, MIRROR_SWEEP, BUTTERFLY); Flow.IN -> listOf(CENTER_CONVERGENCE, FAN_CLOSING, CROSS_BEAM, MIRROR_SWEEP)
                Flow.SPIN -> listOf(CIRCULAR_ORBIT, COUNTER_ROTATION, DOUBLE_CIRCLE, SPIRAL_MOVEMENT, TUNNEL); Flow.SIDE -> listOf(ALTERNATING_SWEEP, PARALLEL_SWEEP, PENDULUM, WALL_SWEEP, FIGURE_EIGHT)
                Flow.UP -> listOf(WAVE_MOTION, CEILING_WASH, SYMMETRICAL_EXPANSION, BUTTERFLY); Flow.DOWN -> listOf(WAVE_MOTION, DIAGONAL_CROSSING, BUTTERFLY, FAN_CLOSING)
                Flow.STILL -> listOf(STATIC, CINEMATIC_HOLD, GOBO_PROJECTION, BEAT_STEP, FREEZE_RELEASE, SLOW_DRIFT); Flow.MIXED -> listOf(SLOW_DRIFT, SEARCHLIGHT, FIGURE_EIGHT, WAVE_MOTION, MIRROR_SWEEP, DOUBLE_CIRCLE)
            }
            val more = when (fam) { EffectFamily.BEAMS -> listOf(CROSS_BEAM, DIAGONAL_CROSSING, SEARCHLIGHT); EffectFamily.TUNNEL -> listOf(TUNNEL, SPIRAL_MOVEMENT); EffectFamily.BURST -> listOf(FAN_OPENING, PRISM_EXPANSION); EffectFamily.PULSE -> listOf(BEAT_STEP, FREEZE_RELEASE, PENDULUM)
                EffectFamily.FLUID, EffectFamily.AURORA -> listOf(SLOW_DRIFT, CEILING_WASH, WALL_SWEEP); EffectFamily.HELIX -> listOf(COUNTER_ROTATION, FIGURE_EIGHT); EffectFamily.CHASE -> listOf(ALTERNATING_SWEEP, PARALLEL_SWEEP); EffectFamily.SPARK -> listOf(GOBO_PROJECTION, PRISM_EXPANSION); else -> emptyList() }
            val all = (own + more).toSet(); return all.filterTo(LinkedHashSet()) { energy in it.minimumEnergy - 10..it.maximumEnergy + 10 }.ifEmpty { all }
        }
    }
}

/**
 * Takes the heads along a [HeadMove] the way motors like it: speed and acceleration have limits, a figure that would be too
 * quick for them takes twice as long, a new one is entered from wherever the head is, and its high points are asked for a
 * little early so that the light is there on the beat.
 */
class HeadChoreographer(private val count: Int) {
    private val pos = Array(count) { FloatArray(2) }; private val vel = Array(count) { FloatArray(2) }; private val was = Array(count) { FloatArray(2) }; private var fresh = true
    var move = HeadMove.STATIC; private set
    private var begun = 0f; private var slow = 1f; private var down = false; private var flip = 1f; private var stopT = 0f; private var clock = 0f; private var last = Float.NaN; private var turn = 0; private var danced = 0f
    /** The quickest any motor was asked for so far, degrees a second (for the report and the tests). */
    var fastest = 0f; private set; var hardest = 0f; private set

    /** Where head [i] stands, as the profile takes it. */
    fun x(i: Int) = pos[i][0]; fun y(i: Int) = pos[i][1]
    fun release() { fresh = true }
    /** The figures of now belong on the ceiling, where a guarded head has the choice: the wall is half a metre behind it and would shine back into the room. */
    var ceiling = false; private set
    /** So does the figure that is running. */
    fun overhead() { ceiling = true }
    private var risen = false; private val stay = FloatArray(count)
    /** Seconds all heads have been standing straight up without moving. */
    var upFor = 0f; private set
    /** 0..1: they set off and stop without the eye noticing where, as in the elegant party: at most [SOFT] degrees a second more each second. */
    var gentle = 0f
    fun begin(m: HeadMove, beat: Float, mirrored: Boolean, overhead: Boolean = false) { ceiling = overhead; move = m; begun = beat; last = Float.NaN; flip = if (mirrored) -1f else 1f; turn++; down = when (m.surface) { Surface.WALL -> false; Surface.CEILING -> true; Surface.TURNS -> turn % 2 == 0 } }

    /** [beat] = the clock of the music, [size] 0..1 how far, [hold] = the figure stands still for now, [calm] 0..1 = how softly the motors follow, [lead] = seconds the orders go out early, [brave] 0..1 = speed counts more than the exact figure,
     *  [dance] 0..1 = they go from beat to beat: quick between two beats, nearly still on them, where the light strikes.
     *  [climb] 0..1 = a crescendo has taken over, [grown] how far it has got, [clockPos] the beats to swing on.
     *  [fine] 0..1 = without haste, in a crescendo as well: they rise in one long way and hardly swing; [rest] 0..1 = they only glide: the figure runs just as fast as the light of the beams travels [glide] degrees a second, all the way round.
     *  [up] = heads on the floor leave the figure, go straight up as fast as they can and stand there without moving; the figure waits for them. */
    fun step(dt: Float, beat: Float, spb: Float, sides: IntArray, limits: List<HeadLimits>, from: List<HeadState>, size: Float, pace: Float, asked: Float, calm: Float, hold: Boolean, lead: Float, brave: Float = 0f, dance: Float = 0f, up: Boolean = false, climb: Float = 0f, grown: Float = 0f, clockPos: Float = 0f, fine: Float = 0f, rest: Float = 0f, glide: Float = 6f) {
        if (fresh) { fresh = false; for (i in 0 until count) { pos[i][0] = from[i].px; pos[i][1] = from[i].py; vel[i].fill(0f); was[i].fill(Float.NaN) }; clock = 0f; last = Float.NaN }
        danced += (dance.coerceIn(0f, 0.9f) - danced) * min(1f, dt * 2f)
        val ahead = beat + lead / spb * (1f - stopT); val now = ahead - danced * sin(HeadMove.TAU * (ahead - floor(ahead))) / HeadMove.TAU
        if (last.isNaN()) { last = now; clock = 0f; for (w in was) w.fill(Float.NaN) }
        if (up != risen) { risen = up; for (i in 0 until count) { was[i].fill(Float.NaN); stay[i] = (pos[i][0] + vel[i][0] * 0.1f).coerceIn(-1f, 1f) } }
        stopT += ((if (hold || up) 1f else 0f) - stopT) * min(1f, dt * 5f)
        // the figure as fast as the motors can draw it, in halves, so that its turning points stay on the beats
        val half0 = brave > 0.6f && move.narrow; val quick = if (half0) 2f * asked else asked
        val l0 = limits.getOrNull(0); val need = if (l0 == null) 0f else 1.25f * size * (2f * PI.toFloat() / (move.beats * spb)) * max(70f / max(20f, l0.maxPan * pace), min(l0.tiltSpan, 60f) * 0.45f / max(20f, l0.maxTilt * pace)) * quick * (1f + 0.4f * danced) * (if (half0) 0.5f else 1f) * (if (move == HeadMove.TUNNEL || move == HeadMove.SPIRAL_MOVEMENT || move == HeadMove.FIGURE_EIGHT) 2f else 1f)
        val most = 0.9f + 0.5f * brave          // the wildest figures may be rounded off a little by the motors
        val half = if (need <= most) 1f else if (need <= 2f * most) 0.5f else if (need <= 4f * most) 0.25f else 0.125f
        slow += (half * quick - slow) * min(1f, dt * 2f)
        val d = now - last; last = now; val beats = (if (d > 0f && d < 8f) d else 0f) * slow
        if (rest > 0.01f) { val way = max(travel(clock, size, sides, limits), travel(clock + 0.5f * drift, size, sides, limits)); val want = (glide * spb / max(1f, way)).coerceIn(0.2f, 2.5f); drift += (want - drift) * min(1f, dt * (if (want < drift) 8f else 1f)) } else drift = slow
        clock += lerp(beats, dt / spb * drift, rest) * (1f - stopT)
        val at = clock; var there = up; val early = lead / spb * slow * (1f - stopT)
        for (s in 0..1) { move.at(at - early, if (s == 0) -1f else 1f, spot); figure[2 * s] = (spot[0] * flip * move.amplitude * size).coerceIn(-1f, 1f); figure[2 * s + 1] = (spot[1] * (0.45f + 0.55f * size)).coerceIn(-1f, 1f) }
        for (i in 0 until count) {
            val s = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }.toFloat(); val lim = limits.getOrElse(i) { HeadLimits(45f, 30f, 160f, 110f, false) }
            move.at(at, s, spot); var x = (spot[0] * flip * move.amplitude * size).coerceIn(-1f, 1f); var y = (spot[1] * (0.45f + 0.55f * size)).coerceIn(-1f, 1f)
            if (up) {          // turning makes no difference to a beam that points straight up: only the lean has a way to go
                drive(i, 0, stay[i], dt, lim.maxPan / max(1f, lim.panSpan), 0f, lim.panSpan); drive(i, 1, if (lim.onFloor) 0f else pos[i][1] + vel[i][1] * 0.1f, dt, lim.maxTilt / max(1f, lim.tiltSpan), 0f, lim.tiltSpan)
                if (lim.onFloor && abs(pos[i][1]) * lim.tiltSpan > UP_LEAN || abs(vel[i][1]) * lim.tiltSpan > 12f || !lim.onFloor && abs(vel[i][0]) * lim.panSpan > 12f) there = false
                continue }
            if (lim.onFloor) { val p = Choreographer.floorAngles(x, y, lim, down || ceiling && lim.guarded && lim.tiltSpan <= EYES_TO, lim.guarded); x = p.first; y = p.second } else { x *= 0.92f; y *= 0.92f }
            if (climb > 0.01f) {          // a crescendo: from close above them out over the ceiling, wide at first and together at the end, swinging quicker and quicker
                val n = if (grown < 0.4f) 4f else if (grown < 0.72f) 2f else 1f; val later = smoothstep(0.55f, 0.85f, grown); val swing = lerp(sin(HeadMove.TAU * clockPos / n) * (if (n == 4f) 26f else if (n == 2f) 24f else 18f), 11f * lerp(sin(HeadMove.TAU * clockPos / 16f), sin(HeadMove.TAU * clockPos / 8f), later), fine); val side = s * (34f - 24f * grown)
                val lean = if (lim.onFloor && lim.guarded) -0.14f - 0.5f * grown else if (lim.onFloor) 0.85f - 0.7f * grown else -0.7f + 1.4f * grown
                val turn1 = ((side + swing) * (if (lim.onFloor) (lean / 0.3f).coerceIn(-1f, 1f) else 1f) / max(1f, lim.panSpan)).coerceIn(-1f, 1f); x += (turn1 - x) * climb; y += (lean - y) * climb }
            val pace1 = max(pace, lerp(0.9f, 0.34f, fine) * climb); val calm1 = calm * (1f - climb * (1f - fine))
            val easy = if (fine > 0.01f) lerp(lerp(400f, 40f, fine), 10f, rest) else 9999f          // a new figure is entered without haste
            drive(i, 0, x, dt, lim.maxPan * pace1 / max(1f, lim.panSpan), calm1, lim.panSpan, 1.6f * easy); drive(i, 1, y, dt, lim.maxTilt * pace1 / max(1f, lim.tiltSpan), calm1, lim.tiltSpan, easy)
        }
        upFor = if (there) upFor + dt else 0f
    }

    private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q
    private var drift = 1f; private val from = FloatArray(3); private val to = FloatArray(3)
    /** How far the light of the livelier head goes within one beat of the figure, in degrees. */
    private fun travel(at: Float, size: Float, sides: IntArray, limits: List<HeadLimits>): Float { var most = 0f
        for (i in 0 until min(2, count)) { val s = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }.toFloat(); val lim = limits.getOrNull(i) ?: return 10f; point(at, s, size, lim, from); point(at + 0.25f, s, size, lim, to); most = max(most, hypot(hypot(to[0] - from[0], to[1] - from[1]), to[2] - from[2])) }
        return most * 4f * 180f / PI.toFloat() }
    /** Where the light goes at a moment of the figure: a direction. */
    private fun point(at: Float, s: Float, size: Float, lim: HeadLimits, o: FloatArray) {
        move.at(at, s, spot); val x = (spot[0] * flip * move.amplitude * size).coerceIn(-1f, 1f); val y = (spot[1] * (0.45f + 0.55f * size)).coerceIn(-1f, 1f)
        val p = if (lim.onFloor) Choreographer.floorAngles(x, y, lim, down || ceiling && lim.guarded && lim.tiltSpan <= EYES_TO, lim.guarded) else x to y
        val turn = p.first * lim.panSpan * PI.toFloat() / 180f; val lean = p.second * lim.tiltSpan * PI.toFloat() / 180f
        if (lim.onFloor) { o[0] = sin(lean) * sin(turn); o[1] = sin(lean) * cos(turn); o[2] = cos(lean) } else { o[0] = sin(turn) * cos(lean); o[1] = cos(turn) * cos(lean); o[2] = sin(lean) } }
    /** A spring that knows where the target is going, inside the speed and the acceleration of the motor; what it is behind it makes up for with [easy] degrees a second at the most. */
    private fun drive(i: Int, ax: Int, want: Float, dt: Float, top: Float, calm: Float, span: Float, easy: Float = 9999f) {
        val v0 = if (was[i][ax].isNaN()) 0f else ((want - was[i][ax]) / dt).coerceIn(-top, top); was[i][ax] = want
        val w = lerp(16f - 10f * calm, 3f, gentle); val most = (top / (0.10f + 0.22f * calm)).let { lerp(it, min(it, SOFT * (if (ax == 0) 1.6f else 1f) / max(1f, span)), gentle) }          // from rest to full speed in a tenth of a second at the quickest
        val gap = want - pos[i][ax]
        // so fast it may come in and still be able to stop there
        val wish = (v0 + (w * gap).let { g -> val stop = kotlin.math.sqrt(2f * 0.7f * most * abs(gap)).coerceAtMost(easy / max(1f, span)); g.coerceIn(-stop, stop) }).coerceIn(-top, top)
        val a = ((wish - vel[i][ax]) / max(dt, 1f / 120f) * min(1f, dt * 30f)).coerceIn(-most, most)
        vel[i][ax] = (vel[i][ax] + a * dt).coerceIn(-top, top); pos[i][ax] = (pos[i][ax] + vel[i][ax] * dt).coerceIn(-1f, 1f)
        fastest = max(fastest, abs(vel[i][ax]) * span); hardest = max(hardest, abs(a) * span)
    }
    /** Degrees a second of head [i] now. */
    fun speed(i: Int, lim: HeadLimits) = max(abs(vel[i][0]) * lim.panSpan, abs(vel[i][1]) * lim.tiltSpan)
    private val spot = FloatArray(2)
    /** Where the figure itself is now, left head and right head (x, y), before the motors and before what is asked for early: the wall is lit from the same numbers. */
    val figure = FloatArray(4)
    companion object { const val SOFT = 45f; /** So far from the vertical (degrees) a beam still points straight up. */ const val UP_LEAN = 3f }
}
