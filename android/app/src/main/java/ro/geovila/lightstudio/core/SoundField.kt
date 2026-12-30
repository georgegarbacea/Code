package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The sound itself, laid over the panels.  It is cut into twelve parts, from the lowest bass to the air above the cymbals; each is
 * followed against its own loud and quiet moments, and each has a place on the wall that is as bright as this part is loud right now.
 * The running effect only lends its texture and its colours: when and where there is light the music says.  With every phrase the
 * parts find other places, so that the same song looks different the next time round and still is the song.
 */
class SoundField(private val g: Geometry) {
    /** How the parts are spread over the wall; [lively] 0..1 = the strength of rhythm it is made for. */
    enum class Plan(val label: String, val lively: Float) {
        FLOOR("de jos în sus", 0.15f), HEARTH("de la șemineu spre margini", 0.25f), BLOOM("floare în jurul șemineului", 0.3f), STAGE("basul jos, vocea la mijloc, cinelele sus", 0.35f),
        CHEVRON("în vârf de munte", 0.3f), ECHO("stânga cântă, dreapta răspunde", 0.4f), HANDS("basul în stânga, vocea în dreapta", 0.45f), WAVE("undă de sunet", 0.5f), MIRROR("oglindă", 0.6f),
        COLUMNS("coloane", 0.7f), HANGING("coloane de sus", 0.75f), RIPPLE("val de la șemineu", 0.7f), FALLING("ploaie", 0.8f), WEAVE("împletit", 0.85f)
    }
    private val n = NUM_PROFILES * g.rows
    /** What the light of a point is multiplied with, 1 on the average of the last seconds; and which part of the sound it is, 0 = the bass, 1 = the cymbals. */
    val light = FloatArray(n) { 1f }; val tone = FloatArray(n)
    private val lo = FloatArray(PARTS) { Float.NaN }; private val hi = FloatArray(PARTS); private val mid = FloatArray(PARTS)
    /** 0..1: how loud each part is now. */
    val parts = FloatArray(PARTS); private val raw = FloatArray(PARTS)
    // the last second of all parts, and of the four they are put together to
    private val past = Array(PARTS + 4) { FloatArray(PAST) }; private var at = 0; private var since = 0f
    var plan = Plan.FLOOR; private set
    private var before = Plan.FLOOR; private var swap = 1f; private var beat = 0.5f; private var step = 0f; private val shown = ArrayDeque<Plan>()
    /** 0..1: how much of the light goes with the sound. */
    var amount = 0f; private set
    private var v = 0f; private var z = 0f

    /** This way and no other, for the tests. */
    var hold: Plan? = null; set(x) { field = x; if (x != null) { plan = x; swap = 1f; means.fill(-1f); evens.fill(-1f) } }

    /** The parts of the sound find other places, those that suit a rhythm of the strength [force], and none that has been there lately. */
    /** A picture that was there before comes back. */
    fun back(p: Plan) { if (swap < 1f || hold != null || p == plan) return; before = plan; plan = p; swap = 0f; for (s in 0..1) { means[2 + s] = means[s]; means[s] = -1f; evens[2 + s] = evens[s]; evens[s] = -1f } }
    fun next(rng: java.util.Random, force: Float) {
        if (swap < 1f || hold != null) return
        shown.addLast(plan); while (shown.size > Plan.entries.size / 2) shown.removeFirst()
        val all = Plan.entries.filter { it !in shown }; val w = all.map { exp(-3.5f * abs(it.lively - (0.15f + 0.7f * force))) }; var x = rng.nextFloat() * w.sum(); var i = 0; while (i < all.size - 1 && x > w[i]) { x -= w[i]; i++ }
        before = plan; plan = all[i]; swap = 0f; for (s in 0..1) { means[2 + s] = means[s]; means[s] = -1f; evens[2 + s] = evens[s]; evens[s] = -1f }
    }

    /** [slow] 0..1: in a soft song the light comes and goes as a breath does, and slower still where hardly anything plays ([still] 0..1); [want] = how much the sound shall say; [spb] = seconds of a beat. */
    fun step(dt: Float, a: AudioFeatures, slow: Float, want: Float, spb: Float, still: Float = 0f) {
        val rise = lerp(0.018f, 0.09f, slow) + 0.5f * still; val fall = lerp(0f, 0.3f, slow) + 0.9f * still
        amount += (want - amount) * min(1f, dt * 3f); swap = min(1f, swap + dt / SWAP_S); beat = spb.coerceIn(0.35f, 0.85f); step = dt
        val db = a.x?.dozen
        for (p in 0 until PARTS) {
            var s = if (a.silent) -90f else if (db != null) db[p] else { var m = 0f; for (b in FROM[p] until FROM[p + 1]) m = max(m, a.bands[b]); 45f * m - 50f }; s = max(s, -75f)
            // against its own loud and quiet moments, so that a soft voice moves the light as well as a loud drum
            if (lo[p].isNaN()) { hi[p] = s + 6f; lo[p] = s - 12f }
            hi[p] = if (s > hi[p]) hi[p] + (s - hi[p]) * min(1f, dt * 12f) else hi[p] - 1.3f * dt; lo[p] = if (s < lo[p]) lo[p] + (s - lo[p]) * min(1f, dt * 6f) else lo[p] + 2f * dt
            val x = if (a.silent) 0f else ((s - lo[p]) / max(9f, hi[p] - lo[p])).coerceIn(0f, 1f) * smoothstep(-72f, -58f, s)
            // what begins counts more than what only goes on: a word, a chord, a stroke
            mid[p] += (x - mid[p]) * min(1f, dt / 0.4f); val y = (0.7f * x * x + 1.3f * max(0f, x - mid[p])).coerceIn(0f, 1f)
            // up with the stroke, down so slowly that it does not flicker: the higher the slower, because the cymbals come eight times a second
            raw[p] += (y - raw[p]) * min(1f, dt / (if (y > raw[p]) rise else max(0.09f + 0.009f * p, fall)))
        }
        // of several that sound at once the one that stands out is lit, and not all of them alike
        var all = 0f; var least = 1f; var most = 0f; for (p in 0 until PARTS) { all += raw[p]; least = min(least, raw[p]); most = max(most, raw[p]) }; all /= PARTS
        val base = max(AHEAD * all, 0.9f * least); val room = max(1f - AHEAD * all, 0.3f).let { it + (max(0.3f, most - base) - it) * STRETCH }; for (p in 0 until PARTS) parts[p] = ((raw[p] - base) / room).coerceIn(0f, 1f)
        since += dt; while (since >= STEP_S) { since -= STEP_S; at = (at + 1) % PAST; for (p in 0 until PARTS) past[p][at] = parts[p]; for (q in 0..3) { var m = 0f; var w = 0f; for (p in GROUPS[q]) { m += parts[p] * parts[p]; w += parts[p] }; past[PARTS + q][at] = if (w > 1e-3f) m / w else 0f } }
        if (amount < 0.01f) return
        val w = smoothstep(0f, 1f, swap); draw(plan, now, tone, 0); if (swap < 1f) { draw(before, then, toneWas, 2) }
        // where hardly anything plays nothing moves quickly, not even the edge of a bar
        val pace = if (still < 0.05f) 9f else lerp(24f, 2.5f, still) * dt
        for (i in 0 until n) { val q = if (swap < 1f) w * now[i] + (1f - w) * then[i] else now[i]; if (swap < 1f) tone[i] = w * tone[i] + (1f - w) * toneWas[i]; light[i] += (q - light[i]).coerceIn(-pace, pace) }
    }

    private val now = FloatArray(n); private val then = FloatArray(n); private val toneWas = FloatArray(n); private val means = FloatArray(4) { -1f }; private val evens = FloatArray(4) { -1f }
    /** One way of laying the sound out, into [to]: where the loudest part of this moment lies is by far the brightest.  Each half of the wall keeps most of its light, which only goes to another place – so the eye sees the sound move and no half of the wall flashes. */
    private fun draw(p: Plan, to: FloatArray, tones: FloatArray, m: Int) {
        for (s in 0..1) { var sum = 0f; val from = s * n / 2
            for (c in s * 6 until s * 6 + 6) for (r in 0 until g.rows) { val i = c * g.rows + r; shape(p, c, r, beat); val x = 0.03f + v * v; to[i] = x; tones[i] = z; sum += x }
            val mean = sum / (n / 2); means[m + s] = if (means[m + s] < 0f) max(mean, 0.12f) else means[m + s] + (mean - means[m + s]) * min(1f, step / 3f)
            // some plans need the whole wall and some a few columns: over some seconds all give the same light; between two notes it may go down, but not at once
            val long = max(means[m + s], 0.045f); val k = 1f / (long.pow(1f - EVEN) * max(mean, 0.55f * long).pow(EVEN)); evens[m + s] = if (evens[m + s] < 0f) 0.85f else evens[m + s] + (mean * k - evens[m + s]) * min(1f, step / 4f); val q = k / evens[m + s].coerceIn(0.5f, 1.2f); for (i in from until from + n / 2) to[i] = min(3.2f, to[i] * q) }
    }

    private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q
    /** The part of the sound at the height [x] 0..1, one flowing into the next. */
    private fun part(x: Float): Float { val u = (x * (PARTS - 1)).coerceIn(0f, PARTS - 1.001f); val i = u.toInt(); val f = u - i; return parts[i] * (1f - f) + parts[i + 1] * f }
    /** The same [ago] seconds ago. */
    private fun part(x: Float, ago: Float): Float { val u = (x * (PARTS - 1)).coerceIn(0f, PARTS - 1.001f); val i = u.toInt(); val f = u - i; return then(i, ago) * (1f - f) + then(i + 1, ago) * f }
    private fun then(p: Int, ago: Float): Float { val u = (ago / STEP_S).coerceIn(0f, PAST - 2f); val i = u.toInt(); val f = u - i; return past[p][(at - i + PAST) % PAST] * (1f - f) + past[p][(at - i - 1 + PAST) % PAST] * f }
    /** So that a bar has a way to go: what is half as loud stands on a third of the wall. */
    private fun tall(u: Float) = u * (0.35f + 0.65f * u)
    /** A bar that is as high as it is loud. */
    private fun bar(v: Float, h: Float) = 0.06f * v + smoothstep(1.05f * v + 0.05f, 1.05f * v - 0.1f, h) * (0.35f + 0.65f * v) * (0.55f + 0.45f * smoothstep(1.05f * v - 0.45f, 1.05f * v - 0.05f, h))

    private fun shape(p: Plan, c: Int, r: Int, beat: Float) {
        val y = g.y[r]; val d = g.dist[c]
        when (p) {
            Plan.FLOOR -> { z = y; v = part(y) }
            Plan.HEARTH -> { z = 0.85f * d + 0.15f * abs(2f * y - 1f); v = part(z) }
            Plan.CHEVRON -> { z = 0.5f * y + 0.5f * d; v = part(z) }
            // the bass opens the flower at the fireplace, the voice is a ring around it, the cymbals are the points of its leaves
            Plan.BLOOM -> { val far = hypot(0.15f + 0.85f * d, (y - 0.45f) * 1.1f); val b = then(LOW, 0f); val s = then(VOICE, 0f); val e = 0.25f + 0.55f * b; val in0 = smoothstep(e + 0.2f, e - 0.15f, far) * (0.25f + 0.75f * b); val ring = s * gauss(far - e - 0.12f, 0.16f); val out = then(HIGH, 0f) * smoothstep(0.7f, 1f, far)
                v = max(in0, max(ring, out)); z = if (v == in0) 0.1f else if (v == ring) 0.5f else 0.95f }
            Plan.STAGE -> { val b = then(LOW, 0f) * smoothstep(0.48f, 0.16f, y); val m = then(BODY, 0f) * 0.85f * smoothstep(0.45f, 0.85f, d) * smoothstep(0.85f, 0.4f, y); val s = then(VOICE, 0f) * smoothstep(0.75f, 0.2f, d) * smoothstep(0.12f, 0.35f, y); val h = then(HIGH, 0f) * 0.9f * smoothstep(0.7f, 0.95f, y)
                v = max(max(b, m), max(s, h)); z = if (v == b) 0.05f else if (v == m) 0.3f else if (v == s) 0.55f else 0.95f }
            // what the left side plays the right one repeats a beat later
            Plan.ECHO -> { z = y; v = if (c < 6) part(y) else part(y, beat) }
            Plan.HANDS -> { z = if (c < 6) 0.5f * y else 0.5f + 0.5f * y; v = part(z) }
            // the line that sound draws on a screen, running from the fireplace outwards: the bass swings down from the middle, the voice up
            Plan.WAVE -> { val ago = 0.85f * d; val h = abs(2f * y - 1f); if (y < 0.5f) { v = bar(tall(then(LOW, ago)), h); z = 0.25f - 0.2f * h } else { v = bar(tall(max(then(VOICE, ago), 0.8f * then(HIGH, ago))), h); z = 0.5f + 0.4f * h } }
            Plan.MIRROR -> { z = 1f - d; v = bar(tall(part(z)), abs(2f * y - 1f)) }
            Plan.COLUMNS -> { z = d; v = bar(tall(part(d)), y) }
            Plan.HANGING -> { z = g.x[c]; v = bar(tall(part(z)), 1f - y) }
            // what is heard now is at the fireplace, what was heard a moment ago further out: the drum below, the voice in the middle, the cymbals above
            Plan.RIPPLE -> { val ago = 0.85f * beat * d; val b = then(LOW, ago) * smoothstep(0.72f, 0.25f, y); val s = 0.9f * then(VOICE, ago) * smoothstep(0.25f, 0.55f, y); val h = 0.85f * then(HIGH, ago) * smoothstep(0.68f, 0.92f, y); v = max(b, max(s, h)); z = if (v == b) 0.08f else if (v == s) 0.52f else 0.95f }
            Plan.FALLING -> { val ago = 0.85f * beat * (1f - y); val odd = c % 2; val b = then(if (odd == 0) LOW else VOICE, ago); val h = 0.8f * then(if (odd == 0) BODY else HIGH, ago); v = max(b, h); z = if (odd == 0) (if (v == b) 0.08f else 0.32f) else if (v == b) 0.55f else 0.92f }
            Plan.WEAVE -> { val odd = g.inner[c] % 2; v = if (odd == 0) bar(tall(then(LOW, 0f)), y) else bar(tall(max(then(VOICE, 0f), 0.9f * then(HIGH, 0f))), 1f - y); z = if (odd == 0) 0.1f else 0.55f + 0.4f * y }
        }
    }

    /** What the light of a point is multiplied with: 1 on the average of the last seconds, more where its part of the sound is loud now. */
    fun at(i: Int): Float = if (amount < 0.01f) 1f else (1f + amount * (light[i] - 1f)).coerceIn(0.04f, 3f)

    companion object {
        /** From the lowest bass to the air above the cymbals. */
        const val PARTS = 12
        /** How much of a quick change of the whole half of a wall is evened out, and how far the loudest part stands before the others. */
        private const val EVEN = 0.6f; private const val AHEAD = 0.45f; private const val STRETCH = 0.6f
        private const val PAST = 64; private const val STEP_S = 1f / 60f; private const val SWAP_S = 1.4f
        private const val LOW = PARTS; private const val BODY = PARTS + 1; private const val VOICE = PARTS + 2; private const val HIGH = PARTS + 3
        private val GROUPS = arrayOf(0..2, 3..4, 5..8, 9..11)
        private val FROM = intArrayOf(0, 4, 7, 10, 12, 14, 17, 19, 22, 24, 27, 29, NUM_BANDS)
        /** Where a part begins, Hz, for the tests. */
        fun hz(p: Int): Float = 30f * exp(ln(16000f / 30f) * FROM[p] / NUM_BANDS)
    }
}
