package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * What quiet music gets: a few diffuse lights on a dark wall, slow, and never struck – the bass only makes them swell a
 * little.  Several pictures take turns and melt into each other, so that a quiet evening is not one lamp for two hours.
 */
class QuietLight(private val g: Geometry, seed: Long) {
    enum class Kind(val label: String) { LAVA("Lampă cu lavă"), FIREFLIES("Licurici"), TIDE("Maree"), CLOUDS("Nori"), EMBERS("Jar"), COLUMNS("Coloane care respiră") }
    private class Drop(var x: Float, var phase: Float, var pace: Float, var r: Float, var lean: Float, var tone: Float)
    private class Glint(val x: Float, val y: Float, val life: Float, val size: Float, val way: Float, val tone: Float) { var age = 0f; val up get() = sin(PI.toFloat() * age / life).let { it * it } }
    private val rng = java.util.Random(seed); private val n = NUM_PROFILES * g.rows
    /** How bright a point is, how far it wears the second colour, and the glimmers, all 0..1. */
    val light = FloatArray(n); val tone = FloatArray(n); val glint = FloatArray(n)
    var kind = Kind.entries[rng.nextInt(Kind.entries.size)]; private set
    private var old = kind; private var fade = 1f; private var age = 0f; private var stay = 45f; private val shown = ArrayDeque<Kind>()
    private val drops = Array(DROPS) { i -> Drop(0f, 0f, 0f, 0f, 0f, 0f).also { home(it, i); it.phase = 2f * PI.toFloat() * (i + rng.nextFloat()) / DROPS } }
    private val flies = ArrayList<Glint>(); private val glints = ArrayList<Glint>(); private var nextFly = 0f; private var next = 1.5f; private var note = -1; private var since = 9f; private var t = rng.nextFloat() * 500f; private var swell = 0f
    private var v = 0f; private var hue = 0f

    /** A drop that has sunk out of sight comes up somewhere else, in another size. */
    private fun home(d: Drop, i: Int) { d.x = (i + 0.15f + 0.7f * rng.nextFloat()) / DROPS; d.pace = 2f * PI.toFloat() / (17f + 13f * rng.nextFloat()); d.r = 0.13f + 0.08f * rng.nextFloat(); d.lean = 0.05f * (rng.nextFloat() - 0.5f); d.tone = rng.nextFloat() }

    /** Another picture, one that has not been there for the longest time or nearly so. */
    fun turn() { if (fade < 1f) return; old = kind; shown.addLast(kind); while (shown.size > 3) shown.removeFirst(); kind = Kind.entries.filter { it !in shown }.let { it[rng.nextInt(it.size)] }; fade = 0f; age = 0f; stay = 35f + 25f * rng.nextFloat() }

    /** [bass] 0..1 and [heard] = the note that sounds (-1 = none); [pace] 1 = as slow as it should be. */
    fun step(dt: Float, bass: Float, heard: Int, pace: Float) {
        t += dt * pace; since += dt; next -= dt; nextFly -= dt * pace; age += dt; swell += (bass - swell) * min(1f, dt * 1.5f); fade = min(1f, fade + dt / FADE_S); if (age > stay) turn()
        for ((i, d) in drops.withIndex()) { val was = height(d); d.phase += d.pace * pace * dt; if (was >= OUT && height(d) < OUT) { val p = d.phase; home(d, rng.nextInt(DROPS).let { if (free(it, i)) it else i }); d.phase = p } }
        if (nextFly <= 0f && flies.size < 8) { nextFly = 0.6f + 0.7f * rng.nextFloat(); flies += Glint(rng.nextFloat(), 0.12f + 0.76f * rng.nextFloat(), 5f + 4f * rng.nextFloat(), 0.7f + 0.3f * rng.nextFloat(), 0.03f * (rng.nextFloat() - 0.5f), rng.nextFloat()) }
        // a glimmer where a new note begins, or after a while by itself; never more than three
        val called = heard >= 0 && heard != note && since > 1.1f; note = heard
        if ((called || next <= 0f) && glints.size < 3) { glints += Glint(g.x[rng.nextInt(NUM_PROFILES)], 0.25f + 0.65f * rng.nextFloat(), 2.6f + 2f * rng.nextFloat(), 0.6f + 0.4f * rng.nextFloat(), 0f, 0f); since = 0f; next = 1.8f + 2.4f * rng.nextFloat() }
        for (l in listOf(flies, glints)) { for (x in l) x.age += dt; l.removeAll { it.age >= it.life } }
        val q = fade * fade * (3f - 2f * fade)
        for (c in 0 until NUM_PROFILES) for (r in 0 until g.rows) { val y = g.y[r]; val i = c * g.rows + r
            at(kind, c, y); var a = v; var h = hue; if (fade < 1f) { at(old, c, y); h = if (a * q + v * (1f - q) > 1e-4f) (h * a * q + hue * v * (1f - q)) / (a * q + v * (1f - q)) else h; a = a * q + v * (1f - q) }
            light[i] = a.coerceIn(0f, 1f); tone[i] = h.coerceIn(0f, 1f)
            var k = 0f; for (x in glints) { val dx = (g.x[c] - x.x) * g.aspect; k = max(k, x.size * x.up * exp(-dx * dx / (2f * 0.14f * 0.14f) - (y - x.y) * (y - x.y) / (2f * 0.075f * 0.075f))) }
            glint[i] = k }
    }

    /** Light [v] and colour [hue] of a picture at one point. */
    private fun at(k: Kind, c: Int, y: Float) {
        val x = g.x[c]; v = 0f; hue = 0.5f
        when (k) {
            Kind.LAVA -> { var s = 0f; var u = 0f
                for (d in drops) { val h = height(d); val dx = (x - d.x - d.lean * sin(0.5f * d.phase)) * g.aspect; val long = 1f + 0.4f * abs(cos(d.phase)); val w = d.r * (1f + 0.22f * swell)          // it is drawn out while it travels
                    val q = dx * dx / (2f * WIDE * WIDE * w * w) + (y - h) * (y - h) / (2f * w * w * long * long); if (q < 6f) { val b = exp(-q) * smoothstep(OUT, 0.06f, h); s += b; u += b * d.tone } }
                v = 1f - exp(-1.5f * s - 0.14f * exp(-y / 0.07f)); hue = if (s > 1e-4f) u / s else 0.5f }
            Kind.FIREFLIES -> { var u = 0f; var s = 0f; for (f in flies) { val dx = (x - f.x - f.way * f.age * 0.5f) * g.aspect; val dy = y - f.y - f.way * f.age; val b = f.size * f.up * exp(-dx * dx / (2f * 0.24f * 0.24f) - dy * dy / (2f * 0.14f * 0.14f)); s += b; u += b * f.tone }
                v = min(1f, s) * (0.85f + 0.3f * swell); hue = if (s > 1e-4f) u / s else 0.5f }
            Kind.TIDE -> { val top = 0.24f + 0.13f * sin(0.32f * t + 2.4f * g.dist[c]) + 0.07f * sin(0.19f * t + 5f * x) + 0.08f * swell; v = 0.75f * smoothstep(top + 0.16f, top - 0.18f, y) * (0.55f + 0.45f * (y / max(0.05f, top)).coerceIn(0f, 1f)); hue = (y / 0.5f).coerceIn(0f, 1f) }
            Kind.CLOUDS -> { var s = 0f; for (j in 0..2) { val p = 0.021f * (1f + 0.35f * j) * t + 0.37f * j; val cx = (p - kotlin.math.floor(p)) * 1.8f - 0.4f; val dx = ((if (j == 1) 1f - x else x) - cx) * g.aspect; val dy = y - (0.35f + 0.22f * j) - 0.06f * sin(0.23f * t + j); val b = exp(-dx * dx / (2f * 0.42f * 0.42f) - dy * dy / (2f * 0.13f * 0.13f)); s += b; hue += b * (0.5f * j - 0.5f) }
                v = 0.8f * (1f - exp(-1.3f * s)) }
            Kind.EMBERS -> { val b = 0.5f + 0.5f * sin(0.55f * t + 2.7f * c) * sin(0.31f * t + 1.3f * c); val h = 0.10f + 0.16f * b + 0.05f * swell; v = (0.45f + 0.5f * b) * exp(-y * y / (2f * h * h)); hue = (0.2f + y).coerceIn(0f, 1f) }
            Kind.COLUMNS -> { val b = sin(0.27f * t + 2.1f * g.inner[c] + (if (g.side[c] > 0) 1.1f else 0f)); val up = smoothstep(0.45f, 1f, b); v = 0.8f * up * exp(-(y - 0.45f) * (y - 0.45f) / (2f * 0.27f * 0.27f)); hue = 0.5f + 0.5f * sin(0.11f * t + c) }
        }
    }
    private fun height(d: Drop) = 0.5f - 0.78f * cos(d.phase)
    private fun free(home: Int, me: Int): Boolean { val x = (home + 0.5f) / DROPS; return drops.withIndex().none { (i, d) -> i != me && abs(d.x - x) < 0.5f / DROPS && height(d) > OUT } }

    private companion object { const val DROPS = 5; const val OUT = -0.2f; const val WIDE = 1.9f; const val FADE_S = 5f }
}
