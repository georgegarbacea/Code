package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Short figures that go over the running picture for a beat or two and leave it as it was.  [area] = how much of the wall
 * they light at their height, [beats] = how long they live, [strong] = kept for the strokes that matter.
 */
enum class Accent(val label: String, val area: Float, val minimumEnergy: Int, val optimalEnergy: Int, val maximumEnergy: Int, val flow: Flow, val beats: Float, val strong: Boolean = false) {
    EXPLOSION("Bass Explosion", 0.8f, 45, 80, 100, Flow.OUT, 1f, true), CENTER_OUT("Center Out", 0.6f, 25, 60, 95, Flow.OUT, 0.9f), OUTSIDE_IN("Outside In", 0.6f, 25, 58, 90, Flow.IN, 0.9f),
    SHOCKWAVE("Bass Shockwave", 0.35f, 40, 72, 100, Flow.OUT, 1f, true), SONIC_BOOM("Sonic Boom", 0.6f, 60, 88, 100, Flow.OUT, 1.5f, true), COMPRESSION("Bass Compression", 0.5f, 35, 65, 95, Flow.IN, 1f),
    VOLCANO("Energy Volcano", 0.5f, 35, 68, 100, Flow.UP, 1f), GRAVITY("Gravity Drop", 0.4f, 30, 60, 95, Flow.DOWN, 1f), WATERFALL("Waterfall", 0.5f, 20, 50, 85, Flow.DOWN, 1.3f), REVERSE_WATERFALL("Reverse Waterfall", 0.5f, 20, 52, 90, Flow.UP, 1.2f),
    MIRROR_WAVE("Mirror Wave", 0.4f, 20, 50, 85, Flow.OUT, 1.6f), PING_PONG("Ping Pong", 0.2f, 20, 52, 85, Flow.SIDE, 1f), MAGNET("Magnetic Attraction", 0.35f, 25, 55, 85, Flow.IN, 1.4f), TRANSFER("Energy Transfer", 0.5f, 30, 60, 90, Flow.SIDE, 1f),
    COLLISION("Ripple Collision", 0.45f, 35, 66, 100, Flow.IN, 1.3f, true), PORTAL("Expanding Portal", 0.35f, 30, 64, 100, Flow.OUT, 1.3f), HEARTBEAT("Heartbeat", 0.6f, 15, 42, 75, Flow.STILL, 1f), ECHO("Echo Pulse", 0.35f, 20, 48, 85, Flow.OUT, 1.6f),
    LIGHTNING("Lightning Wave", 0.15f, 50, 78, 100, Flow.SIDE, 0.7f), REACTOR("Energy Reactor", 0.6f, 55, 84, 100, Flow.OUT, 1.5f, true), PENDULUM("Pendulum", 0.25f, 15, 44, 75, Flow.SIDE, 2f), BROKEN("Broken Symmetry", 0.4f, 40, 68, 100, Flow.MIXED, 0.9f),
    SPIRAL("Spiral Pulse", 0.35f, 30, 62, 95, Flow.SPIN, 1.5f), PARTICLES("Particle Burst", 0.25f, 35, 70, 100, Flow.OUT, 1.5f, true), INVERT("Color Inversion", 0f, 45, 75, 100, Flow.STILL, 2f), TOWERS("Turnuri", 0.55f, 35, 66, 100, Flow.UP, 0.9f),
    PAIRS("Perechi", 0.5f, 35, 64, 100, Flow.STILL, 0.9f), CIRCULAR("Circular Energy", 0.3f, 25, 56, 90, Flow.SPIN, 2f);
}

/** The profiles as a choir: who sings on this beat. */
enum class Groups(val label: String) { ALL("toate"), SIDES("stânga / dreapta"), ODD_EVEN("pare / impare"), PAIRS("perechi în oglindă"), THREES("câte trei"), FOURS("câte patru"), CENTRE_OUTER("centru / margini"), HALVES("jos / sus") }

/** The shapes: how much light (0..1) the row [r] of the profile [col] gets. */
class AccentShapes(private val g: Geometry) {
    private val rmax = (0 until NUM_PROFILES).maxOf { g.radius[it].max() }.coerceAtLeast(0.01f)
    private fun fill(front: Float, at: Float) = smoothstep(front, front - 0.22f, at)
    private fun hash(a: Int, b: Int): Float { val q = sin(a * 12.9898f + b * 78.233f) * 43758.547f; return q - floor(q) }

    /** [u] 0..1 = its life, [n] = the number of the beat, so that two in a row are not the same. */
    fun at(f: Accent, col: Int, r: Int, u: Float, n: Int): Float {
        val y = g.y[r]; val x = g.x[col]; val d = g.dist[col]; val inner = g.inner[col]; val rad = g.radius[col][r] / rmax
        return when (f) {
            Accent.EXPLOSION -> fill(0.3f + 1.1f * min(1f, 2.4f * u), rad) * (1f - 0.45f * rad)
            Accent.CENTER_OUT -> fill(0.3f + 1.1f * min(1f, 2.6f * u), d) * (1f - 0.35f * d)
            Accent.OUTSIDE_IN -> fill(0.3f + 1.1f * min(1f, 2.6f * u), 1f - d) * (0.65f + 0.35f * d)
            Accent.SHOCKWAVE -> max(gauss(rad - 1.25f * u - 0.05f, 0.12f), 0.4f * gauss(rad - 1.25f * u + 0.24f, 0.11f))
            Accent.SONIC_BOOM -> maxOf(gauss(rad - 1.9f * u - 0.05f, 0.12f), 0.7f * gauss(rad - 1.9f * u + 0.45f, 0.15f), 0.6f * fill(0.55f, rad) * max(0f, 1f - 2.5f * u))
            Accent.COMPRESSION -> { val e = if (u < 0.35f) 1f - 0.8f * u / 0.35f else 0.2f + 0.8f * (u - 0.35f) / 0.65f; smoothstep(e + 0.12f, e - 0.05f, abs(y - 0.5f) * 2f) * (1f - 0.3f * e) }
            Accent.VOLCANO -> { val top = (0.4f + 0.95f * sin(PI.toFloat() * min(1f, 0.25f + 0.75f * u))) * (1f - 0.5f * d); fill(top + 0.1f, y) * (0.6f + 0.4f * y / max(0.2f, top)) }
            Accent.GRAVITY -> { val p = 1f - (1.5f * u) * (1.5f * u) - 0.12f * hash(inner, n); if (p > 0f) gauss(y - p, 0.09f) else fill(0.42f * (1f - u) + 0.1f, y) }
            Accent.WATERFALL -> { val p = 1.05f - 1.35f * u - 0.22f * hash(inner, 3); if (y < p) gauss(y - p, 0.03f) else exp(-(y - p) * 3.4f) }
            Accent.REVERSE_WATERFALL -> { val p = -0.05f + 1.35f * u + 0.22f * hash(inner, 5) - 0.1f; if (y > p) gauss(y - p, 0.03f) else exp(-(p - y) * 3.4f) }
            Accent.MIRROR_WAVE -> gauss(d - 1.15f * sin(PI.toFloat() * u), 0.17f) * (1f - 0.5f * abs(y - 0.5f))
            Accent.PING_PONG -> { val p = if (n % 2 == 0) u else 1f - u; gauss(x - p, 0.1f) * gauss(y - 0.2f - 2.2f * u * (1f - u), 0.2f) }
            Accent.MAGNET -> { val q = hypot(d - 0.5f, y - 0.5f); val e = 0.72f * (1f - 1.25f * u); if (e > 0.1f) gauss(q - e, 0.1f) else gauss(q, 0.2f) }
            Accent.TRANSFER -> { val q = if (n % 2 == 0) x else 1f - x; gauss(q + 0.15f - 1.3f * u, 0.17f) }
            Accent.COLLISION -> if (u < 0.45f) gauss(1f - u / 0.45f - d, 0.13f) else max(gauss(rad - (u - 0.45f) * 2f, 0.14f), 0.5f * fill(0.3f, d) * (1f - u))
            Accent.PORTAL -> gauss(max(abs(d - 0.5f), abs(y - 0.5f)) - 0.06f - 0.5f * u, 0.065f)
            Accent.HEARTBEAT -> fill(0.95f - 0.25f * d, y) * (exp(-u * 8f) + (if (u > 0.3f) 0.65f * exp(-(u - 0.3f) * 8f) else 0f))
            Accent.ECHO -> { var v = 0f; for (j in 0..2) if (inner / 2 == j) v = (1f - 0.28f * j) * gauss(3f * u - 0.35f - 0.75f * j, 0.4f); v }
            Accent.LIGHTNING -> { val z = x * 4.5f + hash(n, 1); val tri = abs(z - floor(z) - 0.5f) * 2f; gauss(y - 0.2f - 0.6f * tri, 0.055f) * fill(3.2f * u + 0.2f, if (n % 2 == 0) x else 1f - x) }
            Accent.REACTOR -> if (u < 0.35f) smoothstep(1f - u / 0.35f - 0.1f, 1.1f - u / 0.35f, abs(y - 0.5f) * 2f).coerceAtLeast(0.35f * fill(0.3f, d)) else fill((u - 0.35f) / 0.65f * 1.4f + 0.2f, d) * (1f - 0.3f * d)
            Accent.PENDULUM -> gauss(x - 0.5f - 0.48f * cos(PI.toFloat() * (u + n)) * (1.1f - 0.35f * y), 0.09f)
            Accent.BROKEN -> { val h = hash(col, n); if (h > 0.52f) fill(0.25f + 1.5f * (h - 0.5f) + 0.2f, y) else 0f }
            Accent.SPIRAL -> smoothstep(0.35f, 0.9f, 0.5f + 0.5f * cos(2f * g.angle[col][r] - 7f * rad - 7f * u + n)) * fill(0.35f + 1.6f * u, rad)
            Accent.PARTICLES -> { val h = hash(col * 97 + r, n); if (h > 0.7f) gauss(rad - 0.08f - 1.25f * u * (0.4f + 2f * (h - 0.7f)), 0.07f) else 0f }
            Accent.INVERT -> fill(0.2f + 3f * u, d)
            Accent.TOWERS -> fill(0.35f + 0.75f * hash(inner, n), y)
            Accent.PAIRS -> if (Math.floorMod(inner + n, 2) == 0) 1f - 0.25f * y else 0f
            Accent.CIRCULAR -> { val q = g.angle[col][r] / PI.toFloat(); gauss(q - (if (n % 2 == 0) 1.15f * u - 0.05f else 1.1f - 1.15f * u), 0.12f) }
        }.coerceIn(0f, 1f)
    }

    /** Is this light in the group whose turn it is? */
    fun member(k: Groups, col: Int, r: Int, n: Int): Float = when (k) {
        Groups.ALL -> 1f
        Groups.SIDES -> if ((g.side[col] < 0) == (Math.floorMod(n, 2) == 0)) 1f else 0f
        Groups.ODD_EVEN -> if (Math.floorMod(g.inner[col] + n, 2) == 0) 1f else 0f
        Groups.PAIRS -> (1.15f - 0.5f * abs(g.inner[col] - Math.floorMod(n, 6))).coerceIn(0f, 1f)
        Groups.THREES -> if (col / 3 == THREE[Math.floorMod(n, 4)]) 1f else 0f
        Groups.FOURS -> if (col / 4 == Math.floorMod(n, 3)) 1f else 0f
        Groups.CENTRE_OUTER -> if ((g.inner[col] < 3) == (Math.floorMod(n, 2) == 0)) 1f else 0f
        Groups.HALVES -> { val q = smoothstep(0.38f, 0.62f, g.y[r]); if (Math.floorMod(n, 2) == 0) 1f - q else q }
    }
    private companion object { val THREE = intArrayOf(0, 3, 1, 2) }
}

/** One stroke of a drop: so many beats after it, which figure, how big, how white. */
class DropStep(val beat: Float, val form: Accent, val size: Float, val white: Float = 0f)

/** Ten ways of letting go.  A song that drops three times shows three of them. */
enum class DropPlan(val label: String, val move: HeadMove, val groups: Groups, val flows: Set<Flow>, vararg val steps: DropStep) {
    BIG_BANG("Big Bang", HeadMove.FAN_OPENING, Groups.ALL, setOf(Flow.OUT), DropStep(0f, Accent.EXPLOSION, 1f, 0.8f), DropStep(1f, Accent.SHOCKWAVE, 0.7f), DropStep(2f, Accent.EXPLOSION, 0.8f, 0.2f), DropStep(4f, Accent.SONIC_BOOM, 0.9f, 0.3f), DropStep(6f, Accent.SHOCKWAVE, 0.7f)),
    CENTER_EXPLOSION("Center Explosion", HeadMove.SYMMETRICAL_EXPANSION, Groups.CENTRE_OUTER, setOf(Flow.OUT, Flow.UP), DropStep(0f, Accent.CENTER_OUT, 1f, 0.6f), DropStep(1f, Accent.CENTER_OUT, 0.7f), DropStep(2f, Accent.VOLCANO, 0.9f), DropStep(4f, Accent.EXPLOSION, 0.95f, 0.3f), DropStep(6f, Accent.VOLCANO, 0.8f)),
    DOUBLE_SHOCKWAVE("Double Shockwave", HeadMove.COUNTER_ROTATION, Groups.PAIRS, setOf(Flow.OUT, Flow.SPIN), DropStep(0f, Accent.SONIC_BOOM, 1f, 0.7f), DropStep(1f, Accent.SHOCKWAVE, 0.75f), DropStep(2f, Accent.SONIC_BOOM, 0.85f, 0.2f), DropStep(4f, Accent.SONIC_BOOM, 0.95f, 0.3f), DropStep(5f, Accent.SHOCKWAVE, 0.75f)),
    FAN_EXPLOSION("Fan Explosion", HeadMove.BUTTERFLY, Groups.THREES, setOf(Flow.OUT, Flow.SIDE), DropStep(0f, Accent.EXPLOSION, 1f, 0.6f), DropStep(1f, Accent.ECHO, 0.8f), DropStep(2f, Accent.TOWERS, 0.85f), DropStep(4f, Accent.CENTER_OUT, 0.9f, 0.25f), DropStep(6f, Accent.TOWERS, 0.8f)),
    COLOR_IMPACT("Color Impact", HeadMove.BEAT_STEP, Groups.ODD_EVEN, setOf(Flow.STILL, Flow.MIXED), DropStep(0f, Accent.CENTER_OUT, 1f, 0.9f), DropStep(0f, Accent.INVERT, 1f), DropStep(2f, Accent.PAIRS, 0.85f), DropStep(4f, Accent.INVERT, 1f), DropStep(4f, Accent.TOWERS, 0.85f), DropStep(6f, Accent.PAIRS, 0.8f)),
    TUNNEL_EXPANSION("Tunnel Expansion", HeadMove.TUNNEL, Groups.PAIRS, setOf(Flow.OUT, Flow.SPIN), DropStep(0f, Accent.EXPLOSION, 0.95f, 0.5f), DropStep(1f, Accent.PORTAL, 0.85f), DropStep(2f, Accent.PORTAL, 0.85f), DropStep(3f, Accent.PORTAL, 0.8f), DropStep(4f, Accent.SONIC_BOOM, 0.9f, 0.25f)),
    ENERGY_RELEASE("Energy Release", HeadMove.PRISM_EXPANSION, Groups.HALVES, setOf(Flow.UP, Flow.OUT), DropStep(0f, Accent.VOLCANO, 1f, 0.7f), DropStep(1f, Accent.REVERSE_WATERFALL, 0.8f), DropStep(2f, Accent.REACTOR, 0.9f), DropStep(4f, Accent.VOLCANO, 0.95f, 0.2f), DropStep(6f, Accent.REACTOR, 0.85f)),
    MIRROR_EXPLOSION("Mirror Explosion", HeadMove.MIRROR_SWEEP, Groups.CENTRE_OUTER, setOf(Flow.IN, Flow.SIDE), DropStep(0f, Accent.OUTSIDE_IN, 1f, 0.7f), DropStep(1f, Accent.COLLISION, 0.85f), DropStep(3f, Accent.MIRROR_WAVE, 0.75f), DropStep(4f, Accent.EXPLOSION, 0.95f, 0.25f), DropStep(6f, Accent.COLLISION, 0.8f)),
    CIRCULAR_BURST("Circular Burst", HeadMove.DOUBLE_CIRCLE, Groups.FOURS, setOf(Flow.SPIN), DropStep(0f, Accent.EXPLOSION, 0.95f, 0.6f), DropStep(1f, Accent.SPIRAL, 0.9f), DropStep(2f, Accent.CIRCULAR, 0.9f), DropStep(4f, Accent.SPIRAL, 0.95f, 0.2f), DropStep(6f, Accent.CIRCULAR, 0.85f)),
    BASS_REACTOR("Bass Reactor", HeadMove.CROSS_BEAM, Groups.SIDES, setOf(Flow.UP, Flow.IN), DropStep(0f, Accent.VOLCANO, 1f, 0.6f), DropStep(1f, Accent.COMPRESSION, 0.8f), DropStep(2f, Accent.GRAVITY, 0.85f), DropStep(3f, Accent.COMPRESSION, 0.75f), DropStep(4f, Accent.EXPLOSION, 0.95f, 0.3f), DropStep(6f, Accent.GRAVITY, 0.8f)),
}

/** Attack, hold and release of one light, in seconds. */
fun envelope(age: Float, attack: Float, hold: Float, release: Float): Float = when { age < 0f -> 0f; age < attack -> (age + 0.016f) / (attack + 0.016f); age < attack + hold -> 1f; else -> exp(-(age - attack - hold) / max(0.01f, release)) }

/**
 * The last word on flashes, for the picture as it really goes out: each half of the wall may get suddenly brighter three
 * times within any second and not once more, whatever layers happened to come together.  The light is counted twice: by how
 * strongly it shines, and by how bright it looks – a wall that goes from blue to green flashes too, though it shines no more.
 */
class FlashGuard(private val most: Int = 3) {
    /** One way of measuring the light, and what it has done in the last second; [step] = by how much it must go up to be a flash. */
    private inner class Track(val step: Float) {
        val times = ArrayDeque<Float>(); private var between = -9f; private var stroke = -9f; private var lo = 0f; private var hi = 0f; private var up = false; private var slow = false; private var from = 0f; private var ref = 0f
        private fun own(rank: Int) = if (clock - stroke > 0.2f) rank else 0
        fun forget() { while (times.isNotEmpty() && clock - times.first() > 1.06f) times.removeFirst() }
        /** What may be shown of [v] now: all of it, or not enough for a flash. */
        fun allowed(v: Float, kept: Int, rank: Int, ahead: FloatArray, due: Int, spare: Int): Float = if (!up && v > lo + step && (times.size >= most - spare || own(rank) < 2 && !left(own(rank), kept, ahead, due))) lo + step * 0.95f else v
        /** Whether a flash now leaves enough for the strokes. */
        private fun left(own: Int, kept: Int, ahead: FloatArray, due: Int): Boolean {
            for (j in 0 until due) { val t = ahead[j]; var n = 1; for (x in times) if (clock + t - x < SongScore.FLASHES_S) n++; for (i in 0 until j) if (t - ahead[i] < SongScore.FLASHES_S) n++; if (n >= most) return false }
            return own > 0 || (due > 0 || kept < most) && (kept == 0 || clock - between >= 1.06f)
        }
        /** This is what was shown. */
        fun take(v: Float, rank: Int) {
            if (!up) { if (v > lo + step) { if (own(rank) > 0) stroke = clock else between = clock; up = true; hi = v; from = lo; ref = v; slow = true; times.addLast(clock) } else lo = min(lo, v) }
            else { hi = max(hi, v)
                if (slow && times.isNotEmpty()) { if (v >= hi) times[times.size - 1] = clock; if (v > from + 1.57f * step || v < hi - 0.3f * step) slow = false }          // a slow brightening counts from where it can be seen, and is over when the light goes down again
                // light that climbs in steps is one flash, and it is as young as its last step – also when its first one is long forgotten
                ref = min(ref, v); if (v > ref + 0.9f * step) { ref = v; if (times.isEmpty()) times.addLast(clock) else times[times.size - 1] = clock }
                if (v < hi - step) { up = false; lo = v } }
        }
        fun pass(v: Float) { times.clear(); between = -9f; stroke = -9f; up = false; slow = false; lo = v; hi = v }
    }
    private val shine = Track(STEP); private val look = Track(LOOK); private var clock = 0f; private var roof = 9f; private var shown = 9f
    var held = 0; private set
    /**
     * How much of the wanted mean light [lum] may be shown now, 0..1.  [rank]: 2 = this is the moment of a stroke that has to
     * be seen, 1 = of one that may be seen if enough is left for the others, 0 = it only glitters between them.  What is left
     * is known if the strokes to come are ([due] of them, [ahead] seconds from now); if not, [kept] of the three are theirs.
     * One stroke is one flash and not two.
     * A stroke that finds no flash left still gives a small step, and that can only be seen where it is not bright already: so
     * the light sinks to [floor] before it, if [wait] says that such a one comes, or if there is none left for any.
     * [spare] flashes are not to be touched now, for something greater that may come at any moment.
     * [bright] = the same light as the eye sees it, green far stronger than blue; it goes with [lum], half of it is half of both.
     */
    fun step(dt: Float, lum: Float, kept: Int = 0, rank: Int = 2, ahead: FloatArray = NOTHING, due: Int = 0, floor: Float = 9f, wait: Boolean = false, spare: Int = 0, bright: Float = 0f): Float {
        clock += dt; shine.forget(); look.forget(); val none = max(shine.times.size, look.times.size) >= most
        roof = if (rank > 0) 9f else if (floor < 1f && (wait || none)) max(min(floor, roof), min(roof, shown) * exp(-dt / SINK_S)) else min(9f, roof * exp(dt / (if (floor < 1f) BACK_S else 0.15f)))
        val want = min(lum, roof); var v = shine.allowed(want, kept, rank, ahead, due, spare)
        if (bright > 1e-4f && lum > 1e-4f) { val b = bright * v / lum; val c = look.allowed(b, kept, rank, ahead, due, spare); if (c < b) v *= c / b }
        if (v < want) held++; shine.take(v, rank); look.take(if (lum > 1e-4f) bright * v / lum else bright, rank)
        shown = v; return if (lum <= 1e-4f) 1f else v / lum
    }
    /** The light goes by unguarded, because somebody has allowed it: only the time goes on, and nothing of it counts afterwards. */
    fun pass(dt: Float, lum: Float, bright: Float = 0f) { clock += dt; shine.pass(lum); look.pass(bright); roof = 9f; shown = lum }
    companion object { private const val STEP = 0.035f; private const val LOOK = 0.05f; private val NOTHING = FloatArray(0); private const val SINK_S = 0.06f; private const val BACK_S = 0.8f
        /** How bright a colour looks, 0..1: as in the rule for screens, on the square of what is sent. */
        fun looks(r: Float, g: Float, b: Float): Float = 0.2126f * r * r + 0.7152f * g * g + 0.0722f * b * b
    }
}
