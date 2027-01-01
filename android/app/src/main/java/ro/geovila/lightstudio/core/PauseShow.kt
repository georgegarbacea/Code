package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * What is seen while a song holds its breath.  Until 7.2 the room simply went dark there.
 *
 * In the last beat before a drop a gesture: the light folds up, is drawn to the fireplace, sinks or climbs as one spark – and then it
 * is dark for a moment, for the blow needs the dark before it.  If the bass stays away for longer, one of the calm pictures comes:
 * few lights, low and slow, that blink nowhere.  Which one, the music says: a voice gets a thread of light that opens with it, the
 * notes of a piano fall as drops, strings glow, and when nothing of it is heard there are stars, snow or the tide.
 */
class PauseShow(private val g: Geometry, seed: Int) {
    enum class Kind(val label: String, val calm: Boolean) {
        FOLD("Se strânge într-o linie", false), DRAW("Se trage spre șemineu", false), SINK("Coboară ca o cortină", false), SPARK("O scânteie urcă", false),
        STARS("Stele", true), SNOW("Ninsoare", true), TIDE("Maree", true), HORIZON("Orizont", true), EMBER("Jar", true), HEART("Inima", true), THREAD("Firul vocii", true), DROPS("Picături", true)
    }
    var kind = Kind.STARS; private set
    /** 0..1: how much of it is seen; and how many pictures there have been. */
    var k = 0f; private set
    var shown = 0; private set
    private val rng = Random(seed); private val rows = g.rows; private val n = g.cols * rows; private var clock = 0f; private var age = 0f; private var on = false; private var spb = 0.5f; private var before = Kind.STARS; private var swap = 1f
    private var gesture: Kind? = null; private val recent = ArrayDeque<Kind>(); private var tone = 0f; private var height = 0.5f; private var since = 9f; private var noteWas = -1; private val past = FloatArray(PAST); private var at = 0; private var tick = 0f
    private class Star { var c = 0; var y = 0f; var speed = 0f; var phase = 0f; var size = 0f }
    private val stars = Array(20) { Star().also { s -> s.c = it % g.cols; s.y = rng.nextFloat(); s.speed = 0.1f + 0.16f * rng.nextFloat(); s.phase = rng.nextFloat(); s.size = 0.5f + 0.5f * rng.nextFloat() } }
    private val flakes = Array(18) { Star().also { s -> s.c = it % g.cols; s.y = rng.nextFloat(); s.speed = 0.07f + 0.07f * rng.nextFloat(); s.phase = rng.nextFloat(); s.size = 0.45f + 0.55f * rng.nextFloat() } }
    private class Ring { var age = 9f; var x = 0f; var y = 0f; var force = 0f; var side = -1 }
    private val rings = Array(7) { Ring() }; private var ringN = 0; private val grain = FloatArray(n)
    private val a = FloatArray(3); private val b = FloatArray(3); private val e = FloatArray(3)
    private val lane = FloatArray(g.cols) { g.side[it] * (0.12f + 0.15f * g.inner[it]) }

    /** A picture for a pause that has just begun or goes on; [m] = what the model and the quick ear have heard until now. */
    private fun choose(m: MusicState?, notes: Float): Kind {
        val voice = m?.vocalPresence ?: 0f; val i = m?.instruments
        fun score(q: Kind): Float { var s = when (q) { Kind.THREAD -> 9f * smoothstep(0.35f, 0.7f, voice); Kind.DROPS -> 7f * max(smoothstep(0.3f, 0.7f, i?.get(0) ?: 0f), 0.55f * notes) * (1f - 0.6f * voice); Kind.EMBER -> 1.5f + 5f * smoothstep(0.3f, 0.7f, i?.get(1) ?: 0f); Kind.HORIZON, Kind.HEART -> 1.5f + 4f * smoothstep(0.3f, 0.7f, i?.get(3) ?: 0f); else -> 3f }
            for ((j, r) in recent.withIndex()) if (r == q) s -= 3f + j; return s + 2.5f * rng.nextFloat() }
        return Kind.entries.filter { it.calm && (it != Kind.THREAD || voice > 0.3f) && (it != Kind.DROPS || notes > 0.2f || (i?.get(0) ?: 0f) > 0.3f) }.maxByOrNull { score(it) } ?: Kind.STARS
    }
    private fun turn(to: Kind) { if (to == kind && age > 0f && on) return; before = kind; kind = to; swap = if (on) 0f else 1f; recent.addLast(to); while (recent.size > 4) recent.removeFirst(); shown++ }
    private var notes = 0f

    /** [want] 0..1 = how far the room is darkened, [short] = only for the one beat before a drop; [forced] = this picture and no other. */
    fun step(dt: Float, want: Float, short: Boolean, x: AudioFeatures, m: MusicState?, loud: Float, beat: Float, forced: Kind? = null) {
        clock += dt; spb = beat; age += dt; since += dt; swap = min(1f, swap + dt / 0.7f); notes += ((if (x.silent || x.note < 0) 0f else smoothstep(0.08f, 0.3f, x.noteSure)) - notes) * min(1f, dt / 1.2f)
        val now = want > 0.25f
        if (now && !on) { age = 0f; rings.forEach { it.age = 9f }; turn(forced ?: if (short) Kind.entries.filter { !it.calm && it != gesture }.random(rng).also { gesture = it } else choose(m, notes)); on = true }
        else if (now && forced == null && !kind.calm && (!short || age > 1.5f * spb)) turn(choose(m, notes))          // the drop has not come: the room rests
        else if (now && forced == null && kind.calm && age > STAY_S) { age = 0.01f; turn(choose(m, notes)) }
        if (!now && k < 0.01f) on = false
        k += ((if (now) smoothstep(0.25f, 0.65f, want) else 0f) - k) * min(1f, dt * (if (!now) 14f else if (kind.calm) 2.2f else 12f))
        if (!on) return
        tone += ((if (x.silent) 0f else loud) - tone) * min(1f, dt * (if (loud > tone) 6f else 2.2f)); tick += dt; while (tick >= TICK_S) { tick -= TICK_S; at = (at + 1) % PAST; past[at] = tone }
        if (x.note >= 0 && !x.silent) height += (x.noteHeight - height) * min(1f, dt * 8f)
        // a note, or from time to time a drop of its own
        if ((x.note != noteWas && x.note >= 0 && x.noteSure > 0.12f && since > 0.3f) || since > 1.6f) { since = 0f; ringN = (ringN + 1) % rings.size; rings[ringN].also { it.age = 0f; it.side = -rings[(ringN + rings.size - 1) % rings.size].side; it.x = it.side * (0.15f + 0.7f * rng.nextFloat()); it.y = (0.15f + 0.7f * height).coerceIn(0.1f, 0.9f); it.force = 0.55f + 0.45f * tone } }; noteWas = x.note
        for (r in rings) r.age += dt
        grain.fill(0f)
        if (kind == Kind.STARS || before == Kind.STARS && swap < 1f) for (s in stars) { s.phase += dt * s.speed; if (s.phase >= 1f) { s.phase -= 1f; s.c = rng.nextInt(g.cols); s.y = rng.nextFloat() }; val v = sin(PI.toFloat() * s.phase).let { it * it } * s.size; dot(s.c, s.y, v, 0.7f) }
        if (kind == Kind.SNOW || before == Kind.SNOW && swap < 1f) for (s in flakes) { s.y -= dt * s.speed; if (s.y < -0.05f) { s.y = 1.05f; s.c = rng.nextInt(g.cols) }; dot(s.c, s.y, s.size, 1f) }
    }
    private fun dot(c: Int, y: Float, v: Float, wide: Float) { val r = y * rows - 0.5f; for (q in max(0, floor(r).toInt() - 2)..min(rows - 1, floor(r).toInt() + 3)) { val i = c * rows + q; grain[i] = max(grain[i], v * gauss(q - r, wide)) } }
    private fun ago(s: Float): Float { val u = (s / TICK_S).coerceIn(0f, PAST - 2f); val i = u.toInt(); val f = u - i; return past[(at - i + PAST) % PAST] * (1f - f) + past[(at - i - 1 + PAST) % PAST] * f }

    private var mixB = 0f; private var mixC = 0f          // how much of the second and of the third colour a point has
    private fun light(q: Kind, c: Int, r: Int, d: Float, y: Float): Float {
        mixB = 0f; mixC = 0f; val p = min(1f, age / (0.95f * spb)); val ease = 1f - (1f - p) * (1f - p); val out = 1f - smoothstep(0.72f, 1f, p)
        return when (q) {
            // ---- the last beat: a gesture, and then the dark
            Kind.FOLD -> { val h = 0.5f * (1f - ease) + 0.015f; val u = abs(y - 0.5f); val edge = gauss(u - h, 0.04f); mixB = edge; out * max(0.8f * edge, 0.3f * smoothstep(h + 0.03f, h - 0.03f, u)) }
            Kind.DRAW -> { val front = 1.15f * (1f - ease); val edge = gauss(d - front, 0.11f); mixB = 1f - edge; out * max(0.75f * edge, 0.3f * smoothstep(front + 0.08f, front - 0.08f, d)) * (0.55f + 0.45f * gauss(y - 0.5f, 0.35f)) }
            Kind.SINK -> { val h = 1.03f * (1f - ease); val edge = gauss(y - h, 0.04f); mixB = edge; out * max(0.8f * edge, 0.28f * smoothstep(h + 0.03f, h - 0.03f, y)) }
            Kind.SPARK -> { val h = 0.02f + 0.9f * ease; val lane = exp(-g.inner[c] * 1.4f); mixC = gauss(y - h, 0.04f); out * lane * max(0.95f * gauss(y - h, 0.035f), if (y < h) 0.4f * exp((y - h) / 0.16f) else 0f) }
            // ---- the room rests
            Kind.STARS -> { mixB = 0.5f + 0.5f * sin(2.1f * c); mixC = 0.45f; max(0.75f * grain[c * rows + r], 0.055f + 0.035f * sin(0.5f * clock + 2.2f * d + 1.4f * y)) }
            Kind.SNOW -> { mixC = 0.6f; max(0.62f * grain[c * rows + r], 0.05f + 0.1f * smoothstep(0.3f, 0f, y)) }
            Kind.TIDE -> { val w = 0.5f + 0.5f * sin(TAU * (0.55f * d - 0.11f * clock) + 1.2f * y); mixB = w; 0.06f + 0.4f * w * w * w * (0.55f + 0.45f * (1f - y)) }
            Kind.HORIZON -> { val open = min(1.2f, 0.25f + age / 3.2f); val yy = 0.5f + 0.07f * sin(TAU * (0.5f * d - 0.09f * clock)); mixB = smoothstep(0.1f, 0.9f, d); smoothstep(open + 0.12f, open - 0.12f, d) * max(0.72f * gauss(y - yy, 0.035f), 0.2f * gauss(y - yy, 0.16f)) + 0.025f }
            Kind.EMBER -> { val w = 0.5f + 0.25f * sin(0.9f * clock + 1.7f * c) + 0.25f * sin(0.53f * clock + 2.9f * c + 1f); mixB = y * 2.2f; (0.3f + 0.35f * w) * exp(-y / (0.14f + 0.12f * w)) + 0.03f }
            // it beats twice and rests, never quicker than once in 0.9 seconds, and only around the fireplace
            Kind.HEART -> { val t = if (spb < 0.9f) 2f * spb else spb; val u = (age / t).let { it - floor(it) } * t; fun beat(z: Float): Float { return if (z < 0f) 0f else min(1f, z / 0.09f) * exp(-max(0f, z - 0.09f) / 0.22f) }
                val v = max(beat(u), 0.6f * beat(u - 0.3f)); val far = hypot(1.05f * d, 1.5f * (y - 0.5f)); mixB = smoothstep(0.1f, 0.7f, far); (0.14f + 0.58f * v) * exp(-far * far / (0.1f + 0.14f * v)) + 0.02f }
            // the voice alone: a thread from the fireplace outwards that opens as far as it is loud
            Kind.THREAD -> { val v = ago(0.7f * d); val h = 0.02f + 0.36f * v * (1f - 0.25f * d) * (0.7f + 0.3f * sin(TAU * (0.8f * d - 0.35f * clock))); val u = abs(y - 0.5f - 0.15f * (height - 0.5f)); mixB = if (y > 0.5f) 0f else 1f; max((0.35f + 0.45f * v) * gauss(u - h, 0.035f), (0.06f + 0.16f * v) * smoothstep(h, 0f, u)) + 0.02f }
            // a note falls in, and its ring runs out
            Kind.DROPS -> { var s = 0f; for (w in rings) { if (w.age > 2.4f) continue; val far = hypot(1.1f * (lane[c] - w.x), y - w.y); val at = 0.3f * w.age; val v = w.force * exp(-w.age / 0.75f) * min(1f, w.age / 0.07f); val z = v * max(0.85f * gauss(far - at, 0.055f), 0.7f * exp(-w.age / 0.25f) * gauss(far, 0.06f)); if (z > s) { s = z; mixB = if (w.side < 0) 0f else 1f } }; s + 0.035f + 0.02f * sin(0.6f * clock + 2f * d) }
        }
    }

    /** Over what is left of the running picture; [bright] = the most light it may give. */
    fun paint(mix: Frame, w: Float, main: Int, second: Int, accent: Int, bright: Float) {
        val q = w * k; if (q < 0.01f) return
        val other = farColour(main, second, accent)
        for (ch in 0..2) { fun of(rgb: Int): Float { return eyeGain(rgb).coerceAtMost(1f) * (rgb shr (16 - 8 * ch) and 255) / 255f }
            a[ch] = of(main); b[ch] = of(other); e[ch] = 0.55f + 0.45f * of(accent) }
        for (c in 0 until g.cols) { val d = g.dist[c]
            for (r in 0 until rows) { val o = (c * rows + r) * 3; val y = g.y[r]; var l = light(kind, c, r, d, y); var s = mixB.coerceIn(0f, 1f); var t = mixC.coerceIn(0f, 1f)
                if (swap < 1f && before.calm) { val z = light(before, c, r, d, y); val s0 = mixB.coerceIn(0f, 1f); val t0 = mixC.coerceIn(0f, 1f); l = z + (l - z) * swap; s = s0 + (s - s0) * swap; t = t0 + (t - t0) * swap } else if (swap < 1f) l *= swap
                l = l.coerceIn(0f, 1f) * bright
                for (ch in 0..2) { val h = a[ch] + (b[ch] - a[ch]) * s; val x = mix.d[o + ch].coerceIn(0f, 1f) * (1f - q); mix.d[o + ch] = 1f - (1f - x) * (1f - (q * l * (h + (e[ch] - h) * t)).coerceIn(0f, 1f)) }
            } }
    }
    private companion object { const val PAST = 80; const val TICK_S = 1f / 60f; const val TAU = (2 * PI).toFloat(); /** So long one calm picture stays. */ const val STAY_S = 16f }
}

/** The same calm pictures as an evening of their own: always [kind], or – with the model – whatever fits what plays now. */
class RestLight(g: Geometry, private val kind: PauseShow.Kind?) : Effect(g) {
    private val ear = VoiceEar(); private val ai = AiEar(); private val show = PauseShow(g, 11); private val state = MusicState(); private val rgb = FloatArray(3)
    private fun colour(p: Palette, at: Float): Int { p.rgb(at, rgb); return rgbInt(rgb) }
    override fun render(c: Ctx) {
        ear.step(c.dt, c.a); ai.step(c.dt, AiNow.heard, AiNow.labels); state.vocalPresence = if (ai.ok) ai.vocal * (1f - ai.talk) else 0.8f * ear.lead; ai.instruments.copyInto(state.instruments)
        show.step(c.dt, 1f, false, c.a, state, if (c.a.silent) 0f else if (ai.ok) ear.loud * (0.2f + 0.8f * ai.vocal) else ear.loud, 1f, kind)
        val at = t * 0.006f; show.paint(out, 1f, colour(c.pal, at), colour(c.pal, at + 0.5f), colour(c.pal, at + 0.25f), 1f)
    }
    companion object {
        val EFFECTS: List<EffectInfo> = listOf(EffectInfo("rest_ai", "Relax AI", "ambient", "rainbow") { RestLight(it, null) }, EffectInfo("rest_stars", "Cer înstelat", "ambient", "ocean") { RestLight(it, PauseShow.Kind.STARS) }, EffectInfo("rest_snow", "Ninsoare", "ambient", "ocean") { RestLight(it, PauseShow.Kind.SNOW) })
    }
}
