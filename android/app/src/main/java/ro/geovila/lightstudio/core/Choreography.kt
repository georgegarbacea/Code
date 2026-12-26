package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()

/** The figures the LED wall and the moving heads dance together, as one instrument. */
enum class Choreo(val label: String, val hint: String, val energy: Float) {
    NONE("Clasic", "Proiectoarele își urmează programul lor", 0.5f),
    CONVERGENCE("Convergence", "Totul se adună spre șemineu", 0.6f),
    EXPANSION("Expansion", "Valul pleacă din șemineu și continuă pe proiectoare", 0.85f),
    FOLLOW("Follow the Light", "Proiectoarele urmăresc lumina de pe perete", 0.55f),
    DUAL("Dual Energy", "Două culori contrastante, în oglindă", 0.75f),
    CALL("Call & Response", "Peretele întreabă, proiectoarele răspund", 0.8f),
    COUNTER("Counter Motion", "Peretele și proiectoarele merg invers", 0.7f),
    FREEZE("Freeze & Release", "Oprire scurtă, apoi eliberare", 0.9f),
    TRANSFER("Color Transfer", "Culoarea trece de pe perete pe proiectoare", 0.4f),
    INFINITY("Infinity Loop", "Mișcare fluidă în formă de ∞", 0.4f),
    PENDULUM("Pendulum", "Balans pe ritm", 0.55f),
    AMBIENT("Ambient Projection", "Proiecții lente pe pereți și tavan", 0.1f),
    SILENT("Silent Motion", "Se mută pe întuneric, se aprind la destinație", 0.35f);

    companion object {
        fun byId(id: String): Choreo? = entries.firstOrNull { it.name == id }
        val FIGURES: List<Choreo> = entries.filter { it != NONE }
    }
}

/** Where one head should point (room space: x to the right of the plan, y towards the wall / upwards) and how bright. */
class HeadAim(var x: Float = 0f, var y: Float = 0f, var dim: Float = 0f, var rgb: Int = -1)

/** How fast a head may turn, in degrees a second: the show plans its moves inside these limits. */
/** [guarded]: a positive lean goes to the wall behind the head, a negative one to the ceiling over the room. */
class HeadLimits(val panSpan: Float, val tiltSpan: Float, val maxPan: Float, val maxTilt: Float, val onFloor: Boolean, val guarded: Boolean = false)

/**
 * The shared choreography engine.  One clock (the beats of the song) drives both halves: [paint] shapes the light on
 * the wall – whatever effect is running – and [aims] gives the heads their part of the same figure.  There is no haze
 * in the room, so a beam is only seen where it lands: the figures use walls and ceiling, travel at a speed the eye can
 * follow, and long returns are made in the dark.
 */
class Choreographer(private val count: Int) {
    val aims = List(count) { HeadAim() }
    private val pos = Array(count) { FloatArray(2) }; private val vel = Array(count) { FloatArray(2) }
    private val raw = HeadAim(); private val rawB = HeadAim()
    var kind = Choreo.NONE; private set
    private var prev = Choreo.NONE; private var blend = 1f
    private var b = 0.0                             // the shared clock, in beats
    private var origin = 0f                         // the beat of the song this clock counts from
    private var hold = 0f                           // 1 = everything stands still (freeze)
    private var primed = false; private var wake = 0f
    /** 0..1: the wall should hold its picture (asked for by the Freeze & Release figure itself). */
    var freeze = 0f; private set
    private val cent = Array(2) { floatArrayOf(0.5f, 0.5f, 0f) }      // left / right panel: dn, height, brightness
    private val mean = FloatArray(3); private val carried = FloatArray(3)
    private val colA = floatArrayOf(1f, 0.2f, 0.6f); private val colB = floatArrayOf(0.1f, 0.5f, 1f); private var dualPal: Palette? = null
    private val poses = arrayOf(floatArrayOf(0.75f, 0.6f), floatArrayOf(-0.55f, 0.15f), floatArrayOf(0.35f, 0.85f), floatArrayOf(0.9f, -0.1f), floatArrayOf(-0.2f, 0.5f), floatArrayOf(0.55f, -0.35f))
    val clock: Float get() = (b % 64.0).toFloat()

    fun set(k: Choreo) { if (k != kind) { prev = kind; kind = k; blend = 0f } }

    /** The heads are led by somebody else for a while: afterwards the figure takes over from wherever they are. */
    fun release() { primed = false }

    /** Start a figure from its first beat (Quick FX, a drop). */
    fun restart(k: Choreo, a: AudioFeatures) { set(k); b = 0.0; origin = floor(a.pulse + 0.001f) }

    private fun frac(x: Float) = x - floor(x)
    private fun ease(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun bump(x: Float) = exp(-x * x)

    /** One step of the clock: pulled gently onto the song's own beats, running freely when there are none. */
    fun tick(a: AudioFeatures, dt: Float, tempo: Float, stop: Boolean) {
        val bpm = if (a.bpm in 60f..200f) a.pulseBpm else 96f
        hold += ((if (stop) 1f else 0f) - hold) * min(1f, dt * (if (stop) 9f else 14f))
        b += dt * bpm / 60f * tempo * (1f - hold)
        if (!a.silent && a.bpm > 0f && !stop) {
            val want = (a.pulse - origin).toDouble() * tempo
            var d = (want - b) % 16.0; if (d > 8.0) d -= 16.0 else if (d < -8.0) d += 16.0
            // never a jump: at most a third of a beat a second of correction
            b += d.coerceIn(-0.35, 0.35) * min(1f, dt * 1.6f)
        }
        blend = min(1f, blend + dt / 2.2f)
        if (b > 65536.0) b -= 65536.0
        val f16 = frac((b / 16.0).toFloat()) * 16f
        freeze = if (kind == Choreo.FREEZE && f16 >= 13.4f && f16 < 16f) 1f else 0f
    }

    // ------------------------------------------------------------------------------------------ the wall
    /** Read what the effect is doing (for the figures that answer it) and shape its light with the current figure. */
    fun paint(f: Frame, g: Geometry, pal: Palette, dt: Float, strength: Float) {
        look(f, g, dt)
        if (pal !== dualPal) { dualPal = pal; contrast(pal) }
        if (kind == Choreo.NONE && (prev == Choreo.NONE || blend >= 1f)) return
        val e = ease(blend)
        val bb = (b % 256.0).toFloat()
        val dual = (if (kind == Choreo.DUAL) e else 0f) + (if (prev == Choreo.DUAL) 1f - e else 0f)
        val sw = ease((frac(bb / 32f) * 32f - 15f) / 2f) - ease((frac(bb / 32f) * 32f - 30f) / 2f)      // the two colours change sides, slowly
        for (col in 0 until NUM_PROFILES) {
            val cm = g.x[col] * 435f - 217.5f
            val x = cm / 217.5f; val dn = (abs(cm) - 67.5f) / 150f
            for (r in 0 until f.rows) {
                val y = g.y[r]
                var k = if (e >= 1f) gain(kind, x, dn, y, bb) else gain(kind, x, dn, y, bb) * e + gain(prev, x, dn, y, bb) * (1f - e)
                k = 1f + (k - 1f) * strength
                val o = f.idx(col, r)
                if (dual > 0.01f) {
                    val lum = max(f.d[o], max(f.d[o + 1], f.d[o + 2]))
                    val m = if (cm < 0f) sw else 1f - sw
                    for (ch in 0..2) { val c = colA[ch] + (colB[ch] - colA[ch]) * m; f.d[o + ch] += (lum * c - f.d[o + ch]) * 0.8f * dual * strength }
                }
                for (ch in 0..2) f.d[o + ch] *= k
            }
        }
    }

    private fun look(f: Frame, g: Geometry, dt: Float) {
        val m = FloatArray(3); var mw = 0f
        for (s in 0..1) {
            var w = 0f; var sx = 0f; var sy = 0f; var top = 0f
            for (col in s * 6 until s * 6 + 6) {
                val dn = (abs(g.x[col] * 435f - 217.5f) - 67.5f) / 150f
                for (r in 0 until f.rows) {
                    val o = f.idx(col, r); val l = max(f.d[o], max(f.d[o + 1], f.d[o + 2])); val q = l * l
                    w += q; sx += q * dn; sy += q * g.y[r]; top += l
                    for (ch in 0..2) m[ch] += f.d[o + ch] * l; mw += l
                }
            }
            val c = cent[s]; val k = min(1f, dt * 4f)
            if (w > 0.02f) { c[0] += (sx / w - c[0]) * k; c[1] += (sy / w - c[1]) * k }
            c[2] += ((top / (6f * f.rows) * 3f).coerceIn(0f, 1f) - c[2]) * min(1f, dt * 6f)
        }
        if (mw > 0.05f) for (ch in 0..2) mean[ch] += (m[ch] / mw - mean[ch]) * min(1f, dt * 1.2f)
    }

    /** Two colours of the palette as far apart as it has them; a palette of one hue gets its own white as the partner. */
    private fun contrast(p: Palette) {
        var best = -1f
        for (i in 0 until 10) for (j in i + 1 until 10) {
            val u = litColour(p, i / 10f); val v = litColour(p, j / 10f)
            val d = abs(hueOf(u) - hueOf(v)).let { min(it, 1f - it) } * min(satOf(u), satOf(v)) + 0.1f * abs(satOf(u) - satOf(v))
            if (d > best) { best = d; norm(u, colA); norm(v, colB) }
        }
    }
    private fun norm(c: FloatArray, out: FloatArray) { val m = maxOf(c[0], c[1], c[2], 1e-3f); for (i in 0..2) out[i] = c[i] / m }

    private fun gain(k: Choreo, x: Float, dn: Float, y: Float, bb: Float): Float = when (k) {
        Choreo.CONVERGENCE -> {
            val p = frac(bb / 8f)
            val front = 1.2f - 1.35f * ease(p / 0.68f)
            val arrive = bump((p - 0.72f) / 0.1f) * exp(-dn * 2.2f)
            0.55f + 0.7f * bump((dn - front) / 0.26f) + 0.9f * arrive + 0.25f * ease((p - 0.75f) / 0.25f) * (1f - dn)
        }
        Choreo.EXPANSION -> {
            val p = frac(bb / 8f)
            val front = -0.2f + 1.5f * ease(p / 0.5f)
            0.55f + 0.8f * bump((dn - front) / 0.24f) + 0.35f * ease((p - 0.55f) / 0.4f) * (1f - 0.4f * dn)
        }
        Choreo.CALL -> { val q = frac(bb / 4f) * 4f; 0.3f + 0.85f * (ease(q / 0.3f) - ease((q - 1.85f) / 0.3f) + ease((q - 3.8f) / 0.2f)) }
        Choreo.COUNTER -> 0.5f + 0.75f * bump((x - sin(bb / 8f * TAU)) / 0.42f)
        Choreo.FREEZE -> { val q = frac(bb / 16f) * 16f; 1f - 0.55f * ease((q - 13f) / 0.6f) + 0.4f * exp(-q * 1.6f) }
        Choreo.TRANSFER -> {
            val q = frac(bb / 16f)
            val out = -0.25f + 1.6f * ease(q / 0.36f)                 // the colour leaves the wall from the fireplace outwards…
            val back = 1.35f - 1.7f * ease((q - 0.62f) / 0.32f)       // …and comes home from the edges
            val gone = smoothstep(out + 0.18f, out - 0.18f, dn) * smoothstep(back - 0.18f, back + 0.18f, dn).let { 1f - it }
            1f - 0.78f * gone + 0.35f * bump((dn - out) / 0.16f) * (if (q < 0.42f) 1f else 0f)
        }
        Choreo.INFINITY -> {
            val a = bb / 16f * TAU
            val dx = (x - sin(a)) * 217.5f; val dy = (y - 0.5f - 0.36f * sin(2f * a)) * 140f
            0.55f + 0.7f * exp(-(dx * dx) / 4600f - (dy * dy) / 2600f)
        }
        Choreo.PENDULUM -> { val th = cos(bb / 4f * TAU); val rod = th * (1.05f - 0.5f * y); 0.5f + 0.7f * bump((x - rod) / 0.4f) }
        Choreo.SILENT -> { val q = frac(bb / 8f) * 8f; 1.05f - 0.3f * (ease((q - 3f) / 0.8f) - ease((q - 7.4f) / 0.6f)) }
        else -> 1f
    }

    // ------------------------------------------------------------------------------------------ the heads
    private fun figure(k: Choreo, i: Int, side: Float, bb: Float, t: Float, o: HeadAim) {
        o.rgb = -1; o.dim = 1f
        when (k) {
            Choreo.CONVERGENCE -> {
                val p = frac(bb / 8f); val q = ease(p / 0.68f); val back = ease((p - 0.8f) / 0.2f)
                o.x = side * (0.9f - 1.75f * q * (1f - back)); o.y = 0.55f - 0.55f * q * (1f - back)
                o.dim = (0.35f + 0.65f * q) * (1f - ease((p - 0.76f) / 0.06f)) + 0.35f * ease((p - 0.97f) / 0.03f)
            }
            Choreo.EXPANSION -> {
                val p = frac(bb / 8f); val q = ease((p - 0.34f) / 0.46f); val back = ease((p - 0.86f) / 0.14f)
                o.x = side * (-0.35f + 1.3f * q * (1f - back)); o.y = -0.05f + 0.85f * q * (1f - back)
                o.dim = ease((p - 0.32f) / 0.12f) * (1f - ease((p - 0.78f) / 0.08f))
            }
            Choreo.FOLLOW -> {
                val c = cent[if (side < 0) 0 else 1]
                o.x = side * (c[0] * 1.8f - 0.9f); o.y = c[1] * 1.6f - 0.8f; o.dim = 0.3f + 0.7f * c[2]
            }
            Choreo.DUAL -> {
                val a = bb / 8f * TAU
                o.x = side * 0.85f * sin(a); o.y = 0.3f + 0.45f * cos(a)
                val sw = ease((frac(bb / 32f) * 32f - 15f) / 2f) - ease((frac(bb / 32f) * 32f - 30f) / 2f)
                val m = if (side < 0) 1f - sw else sw                       // each head carries the colour of the opposite panel
                o.rgb = brightRgb(if (m > 0.5f) colB else colA); o.dim = 0.08f + 0.92f * abs(2f * m - 1f)      // the wheel turns in the dark
            }
            Choreo.CALL -> {
                val n = floor(bb / 4f).toInt(); val q = frac(bb / 4f) * 4f
                val ps = poses[Math.floorMod(n, poses.size)]
                o.x = side * ps[0]; o.y = ps[1]                              // it moves while the wall speaks…
                o.dim = ease((q - 1.8f) / 0.25f) * (1f - ease((q - 3.7f) / 0.25f))  // …and answers standing still
            }
            Choreo.COUNTER -> { o.x = -0.9f * sin(bb / 8f * TAU); o.y = 0.25f + 0.25f * cos(bb / 4f * TAU); o.dim = 0.85f }
            Choreo.FREEZE -> {
                val q = frac(bb / 16f) * 16f; val a = min(q, 13.4f) / 8f * TAU
                o.x = side * 0.8f * sin(a); o.y = 0.3f + 0.5f * sin(2f * a) * 0.7f
                o.dim = 0.8f - 0.6f * ease((q - 13f) / 0.5f) + 0.2f * exp(-q)
            }
            Choreo.TRANSFER -> {
                val q = frac(bb / 16f); val p = ease((q - 0.28f) / 0.5f)
                o.x = side * (0.95f - 0.75f * p); o.y = -0.1f + 0.9f * p
                o.dim = ease((q - 0.26f) / 0.12f) * (1f - ease((q - 0.66f) / 0.2f))
                if (q < 0.2f) for (ch in 0..2) carried[ch] = mean[ch]        // the colour that is about to leave the wall
                o.rgb = brightRgb(carried)
            }
            Choreo.INFINITY -> { val a = bb / 16f * TAU + (if (side > 0) 0f else 0.35f); o.x = 0.85f * sin(a); o.y = 0.3f + 0.5f * sin(2f * a); o.dim = 0.75f }
            Choreo.PENDULUM -> { val th = cos(bb / 4f * TAU); o.x = 0.8f * th; o.y = -0.15f + 0.65f * th * th; o.dim = 0.65f + 0.35f * (1f - abs(th)) }
            Choreo.AMBIENT -> {
                // two slow walks that never repeat: noise, not a figure
                o.x = side * ((fbm(t * 0.035f, i * 7.3f, 1.7f, 2) - 0.5f) * 3f).coerceIn(-0.95f, 0.95f)
                o.y = (0.35f + (fbm(t * 0.028f, i * 5.1f, 9.2f, 2) - 0.5f) * 2.2f).coerceIn(-0.4f, 0.95f)
                o.dim = 0.62f + 0.2f * sin(t * 0.21f + i * 2.1f)
            }
            Choreo.SILENT -> {
                val n = floor(bb / 8f).toInt(); val q = frac(bb / 8f) * 8f
                val ps = poses[Math.floorMod(n * 5 + 2, poses.size)]
                o.x = side * ps[0]; o.y = ps[1]
                o.dim = ease((q - 3f) / 0.8f) * (1f - ease((q - 7.4f) / 0.5f))
            }
            Choreo.NONE -> { o.x = 0f; o.y = 0f; o.dim = 0f }
        }
    }

    /**
     * The heads' half of the figure, inside the mechanical limits: speed and acceleration are bounded, a head that is
     * still far from where it should be travels in the dark, and [speed] (0..1) slows everything for a quiet evening.
     */
    fun move(dt: Float, t: Float, sides: IntArray, limits: List<HeadLimits>, speed: Float, from: List<HeadState>) {
        if (kind == Choreo.NONE) { primed = false; return }
        if (!primed) {                                  // take over from wherever the heads are, softly
            primed = true; wake = 0f; prev = kind; blend = 1f
            for (i in 0 until count) { pos[i][0] = from[i].px; pos[i][1] = from[i].py; vel[i][0] = 0f; vel[i][1] = 0f }
        }
        wake = min(1f, wake + dt / 0.8f)
        val e = ease(blend); val bb = (b % 256.0).toFloat()
        for (i in 0 until count) {
            val side = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }.toFloat()
            val lim = limits.getOrElse(i) { HeadLimits(45f, 30f, 160f, 110f, false) }
            figure(kind, i, side, bb, t, raw)
            var wx = raw.x; var wy = raw.y; var wd = raw.dim; val rgb = raw.rgb
            if (e < 1f && prev != Choreo.NONE) { figure(prev, i, side, bb, t, rawB); wx = rawB.x + (wx - rawB.x) * e; wy = rawB.y + (wy - rawB.y) * e; wd = rawB.dim + (wd - rawB.dim) * e }
            if (lim.onFloor) { val p = floorAngles(wx, wy, lim, floor(b / 16.0).toInt() % 2 == 1, lim.guarded); wx = p.first; wy = p.second }
            val want = floatArrayOf(wx.coerceIn(-1f, 1f), wy.coerceIn(-1f, 1f))
            var errDeg = 0f
            for (ax in 0..1) {
                val span = max(1f, if (ax == 0) lim.panSpan else lim.tiltSpan)
                val top = (if (ax == 0) lim.maxPan else lim.maxTilt) / span * (0.25f + 0.75f * speed.coerceIn(0f, 1f))
                val w = 5.5f
                val acc = (w * w * (want[ax] - pos[i][ax]) - 2f * w * vel[i][ax]).coerceIn(-top * 5f, top * 5f)
                if (hold < 0.5f) {
                    vel[i][ax] = (vel[i][ax] + acc * dt).coerceIn(-top, top)
                    pos[i][ax] = (pos[i][ax] + vel[i][ax] * dt).coerceIn(-1f, 1f)
                } else vel[i][ax] *= exp(-dt * 14f)
                // near the zenith a turn hardly moves the beam
                val far = if (ax == 0 && lim.onFloor) max(0.2f, abs(sin(pos[i][1] * lim.tiltSpan * PI.toFloat() / 180f))) else 1f
                errDeg = max(errDeg, abs(want[ax] - pos[i][ax]) * span * far)
            }
            val a = aims[i]
            a.x = pos[i][0]; a.y = pos[i][1]
            a.dim = (wd * wake * (1f - smoothstep(28f, 55f, errDeg))).coerceIn(0f, 1f) * (1f - 0.6f * hold)
            a.rgb = rgb
        }
    }

    companion object {
        /**
         * A head standing on the floor turns around the vertical: a point of the ceiling becomes a direction (pan) and a
         * lean from straight up (tilt).  The point is kept on the wall's side of the zenith, where the pan never has to flip.
         */
        fun floorAngles(x: Float, y: Float, lim: HeadLimits, down: Boolean = false, guarded: Boolean = false): Pair<Float, Float> {
            val v = max(0.14f, 0.42f + 0.42f * y)
            val lean = sqrt(x * x + v * v).coerceAtMost(1f)
            val deg = atan2(x, v) * 180f / PI.toFloat()
            // no floor: in turns on the wall behind the heads and, with the same picture turned over, on the ceiling
            if (guarded && down && lim.tiltSpan <= EYES_TO) return (-deg / max(1f, lim.panSpan)).coerceIn(-1f, 1f) to -(0.35f + 0.65f * lean)
            return (deg / max(1f, lim.panSpan)).coerceIn(-1f, 1f) to
                overTheEyes(if (lim.tiltSpan <= EYES_TO) lean else if (down) 0.74f + 0.26f * lean else lean * 0.7f, lim.tiltSpan)      // the shared figures: in turns above the eyes and on the floor
        }
    }
}

/** Hue 0..1 and saturation 0..1 of a colour. */
fun hueOf(c: FloatArray): Float {
    val mx = maxOf(c[0], c[1], c[2]); val mn = minOf(c[0], c[1], c[2]); val d = mx - mn
    if (d < 1e-4f) return 0f
    val h = when (mx) { c[0] -> ((c[1] - c[2]) / d) % 6f; c[1] -> (c[2] - c[0]) / d + 2f; else -> (c[0] - c[1]) / d + 4f } / 6f
    return if (h < 0f) h + 1f else h
}
fun satOf(c: FloatArray): Float { val mx = maxOf(c[0], c[1], c[2]); return if (mx < 1e-4f) 0f else (mx - minOf(c[0], c[1], c[2])) / mx }
