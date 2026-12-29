package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Finds the beat, and in it the first beat of the bar.  It gets the rises of the sound in three regions (low: kick and
 * bass, mid: snare, voices, chords, high: cymbals) and the shape of the spectrum, once per audio hop.
 *
 *  - tempo: autocorrelation of all three together;
 *  - which side is the beat: hats, chords and claps like to sit between the beats and can be louder than the kick, so the
 *    low region decides, and once a side is chosen it is left only when the other one is clearly better for seconds;
 *  - the bar: the kick is strong and the chord changes on one, the snare is not there; three or four beats, whichever
 *    returns more faithfully.
 *
 * [beatCount] is a multiple of four on every first beat (a bar of three counts 0, 1, 2, 4, 5, 6, 8…), so everything
 * that already works with groups of four lands on the bar.
 */
class BeatTracker(private val fr: Float, lead: Float = 0.03f) {
    private val n = (fr * 8).toInt()
    private val env = FloatArray(n); private val side = FloatArray(n)
    private val lowE = FloatArray(n); private val midE = FloatArray(n); private val drumE = FloatArray(n)
    private var pos = 0; private var frame = 0
    private val mean = FloatArray(3); private val dev = FloatArray(3) { 1e-3f }
    private val leadF = lead * fr                 // the beat is announced this much early: the analysis and the Wi-Fi take as long

    var bpm = 0f; private set
    var confidence = 0f; private set
    var beatCount = 0; private set
    var meter = 4; private set
    var beats = 0; private set                    // every beat counted once
    /** The first beat of the bar is known (not only guessed). */
    val barKnown: Boolean get() = down >= 0
    val phase: Float get() = if (period > 0f) ((frame - lastBeat) / period).coerceIn(0f, 1f) else 0f

    private var period = 0f; private var nextBeat = 0f; private var lastBeat = 0f
    private var lastTempo = 0; private var lastAlign = -100000; private var other = 0; private var drummed = 0; private var locked = false
    private val hist = FloatArray(181)
    private var quiet = 1_000_000

    // ---- the bar
    private val hl = FloatArray(BARS); private val hm = FloatArray(BARS); private val hh = FloatArray(BARS)
    private var bi = 0                             // beats really heard
    private var seen = 0                           // …since the grid last moved
    private var down = -1; private var threes = 0; private val votes = FloatArray(4)
    private val now = FloatArray(SHAPE); private val before = FloatArray(SHAPE); private var judged = true

    /**
     * 0..1: how exactly the drum below comes back, beat after beat, whatever tempo is believed: 0.25 and more where a machine
     * or a tight band plays for dancing, next to nothing where somebody sings and the band follows.  Looked for on its own
     * because a wrong tempo must not hide it.
     */
    var regular = 0f; private set
    private val lowAc = FloatArray((fr * 60f / 90f * 4f).toInt() + 4)

    /** What the recorder keeps of the last hop: low, mid, high. */
    val last = FloatArray(3)
    /** How much the last hop stood out from the noise of the music. */
    var blow = 0f; private set

    fun feed(low: Float, mid: Float, high: Float, shape: FloatArray, silent: Boolean) {
        frame++; quiet = if (silent) quiet + 1 else 0; filled = if (quiet > fr) 0 else filled + 1
        last[0] = low; last[1] = mid; last[2] = high
        val x = FloatArray(3); val src = last; val k = 1f / (4f * fr)
        for (i in 0..2) {
            val v = if (silent) 0f else src[i]
            x[i] = ((v - mean[i]) / (dev[i] + 1e-4f)).coerceIn(0f, 6f)
            if (!silent) { mean[i] += (v - mean[i]) * k; dev[i] += (abs(v - mean[i]) * 1.25f - dev[i]) * k }
        }
        if (silent) x.fill(0f)
        blow = x[0] + 0.8f * x[1] + 0.4f * x[2]; env[pos] = blow; side[pos] = x[0] + 0.4f * x[1] + 0.05f * x[2]
        lowE[pos] = x[0]; midE[pos] = x[1]; drumE[pos] = 0f; pos = (pos + 1) % n
        drumTop = max(drumTop * (1f - 1f / (60f * fr)), dev[0])
        if (frame - lastTempo >= fr * 0.5f) { lastTempo = frame; tempo() }
        if (period <= 0f) return
        if (frame - lastAlign >= fr * 0.25f) { lastAlign = frame; align() }
        if (nextBeat <= 0f) nextBeat = frame + period
        for (i in 0 until SHAPE) now[i] += shape[i]
        while (frame >= nextBeat - leadF) beat()
        // half a beat later everything about this beat has been heard
        if (!judged && frame >= lastBeat + leadF + period * 0.5f) judge()
    }

    /** How much looked like the stroke of a bass drum [ago] hops back, 0..1 ([DrumMark]): a note of the bass between two beats may be as low and louder, but the beat is where the drum is. */
    fun drum(ago: Int, v: Float) { drumE[((pos - 1 - ago) % n + n) % n] = v; if (v > 0.35f) lastDrum = frame - ago }
    /** 0..1: how sure it is that the drum lies on the beat as it is counted here; 0 = no drum is heard, or it lies somewhere else. */
    val drumOn: Float get() = if (frame - lastDrum > 1.7f * period + DEAF) 0f else onDrum
    private var onDrum = 0f; private var lastDrum = -100000
    /** The drum around a grid that lies [ago] hops back: strokes a beat, over the last dozen. */
    private fun drums(ago: Float): Float {
        var s = 0f; var w = 1f; var all = 0f; var j = 0; val r = (period * 0.09f).toInt().coerceIn(2, 5)
        while (j < 12 && ago + j * period < n - 8) { val c = (ago + j * period).toInt(); if (c >= DEAF) { var v = 0f; for (k in -r..r) if (c + k >= 0) v = max(v, drumE[((pos - 1 - c - k) % n + n) % n]); s += v * w; all += w }; w *= 0.92f; j++ }
        return s / max(1f, all)
    }

    private fun beat() {
        if (quiet < fr * 0.4f) {
            bi++; seen++; beats++
            val one = down >= 0 && Math.floorMod(bi - down, meter) == 0
            beatCount++
            if (down >= 0) { if (one) beatCount = (beatCount + 3) / 4 * 4 else if (beatCount % 4 == 0) beatCount++ }
            judged = false
        } else { seen = 0 }
        for (i in 0 until SHAPE) { before[i] = now[i]; now[i] = 0f }
        lastBeat = nextBeat - leadF; nextBeat += period
    }

    private fun at(a: FloatArray, ago: Float): Float {
        val i = floor(ago).toInt(); if (i < 0 || i + 1 >= n) return 0f
        val w = ago - i; return a[((pos - 1 - i) % n + n) % n] * (1 - w) + a[((pos - 2 - i) % n + n) % n] * w
    }

    private val cache = HashMap<Int, Float>()
    private fun ac(lag: Int, m: Float): Float = cache.getOrPut(lag) {
        if (lag >= n) 0f else { var s = 0f; for (j in 0 until n - lag) s += (at0(j) - m) * (at0(j + lag) - m); s * n / (n - lag) * 0.5f + s * 0.5f }
    }
    /** The best of all dance tempos: the mean of how alike the bass is one, two, three and four beats later. */
    private fun drum() {
        // only what has really been heard: the silence before the first note would look like something that comes back
        val m = minOf(n, filled); if (m < fr * 4.5f) { regular = 0f; return }
        val x = FloatArray(m) { lowE[((pos - 1 - it) % n + n) % n] }; val y = FloatArray(m); val w = fr.toInt(); var s = 0f; var from = 0; var to = 0
        for (i in 0 until m) { while (to < minOf(m, i + w + 1)) s += x[to++]; while (from < i - w) s -= x[from++]; y[i] = (x[max(0, i - 1)] + x[i] + x[minOf(m - 1, i + 1)]) / 3f - s / (to - from) }
        for (l in lowAc.indices) { var v = 0f; for (j in 0 until m - l) v += y[j] * y[j + l]; lowAc[l] = if (l == 0) v else v * (n - l) / n * m / (m - l) }
        var best = 0f; val a0 = lowAc[0] + 1e-6f; var lag = fr * 60f / 182f
        while (lag <= fr * 60f / 90f) { var v = 0f; for (k in 1..4) { val l = (lag * k + 0.5f).toInt(); v += max(lowAc[l], max(lowAc[l - 1], lowAc[l + 1])) }; if (v > best) best = v; lag += 0.4f }
        regular = (best / 4f / a0).coerceIn(0f, 1f)
    }
    private var filled = 0
    private fun at0(k: Int) = env[((pos - 1 - k) % n + n) % n]
    private fun acAt(lag: Float, m: Float): Float { val l = floor(lag).toInt(); val w = lag - l; return ac(l, m) * (1 - w) + ac(l + 1, m) * w }

    private fun tempo() {
        var mx = 0f; var m = 0f
        for (v in env) { mx = max(mx, v); m += v }
        m /= n
        if (mx <= 1e-6f || quiet > fr) { confidence *= 0.9f; regular *= 0.9f; return }
        drum()
        if (another()) { afresh(); m = env.sum() / n }
        cache.clear()
        val a0 = ac(0, m); if (a0 <= 0f) return
        var best = 0; var bs = -1f; var bv = 0f
        for (i in 0..180) {
            val b = 60f + i; val lag = fr * 60f / b
            val v = acAt(lag, m) / a0
            val v2 = if (lag * 2 < n - 1) acAt(lag * 2, m) / a0 else 0f
            val v3 = if (lag * 3 < n * 0.8f) acAt(lag * 3, m) / a0 else v2
            val v4 = if (lag * 4 < n * 0.8f) acAt(lag * 4, m) / a0 else v2             // a whole bar, of four or of three, must come back
            val vh = acAt(lag / 2, m) / a0
            val prior = exp(-0.5 * ((ln(b / 122.0) / ln(2.0)) / 0.9).pow(2.0)).toFloat()
            val s = (v + 0.3f * v2 + 0.9f * max(v3, v4) + 0.15f * vh) * prior
            if (s > bs) { bs = s; best = i; bv = v }
        }
        val conf = max(0f, bv)
        var was = 0; for (i in 1..180) if (hist[i] > hist[was]) was = i
        val fade = if (conf > 0.3f && abs((60f + best) / (60f + was) - 1f) > 0.06f) 0.82f else 0.92f          // what is heard now contradicts what was believed
        for (i in 0..180) { hist[i] *= fade; if (conf > 0.05f) { val d = (i - best) / 1.5f; hist[i] += exp(-0.5f * d * d) * conf } }
        var hb = 0
        for (i in 1..180) if (hist[i] > hist[hb]) hb = i
        if (hist[hb] > 0.15f) {
            var d = 0f
            if (hb in 1..179) { val y0 = hist[hb - 1]; val y1 = hist[hb]; val y2 = hist[hb + 1]; d = ((y0 - y2) / (2f * (y0 - 2f * y1 + y2) + 1e-9f)).coerceIn(-0.5f, 0.5f) }
            val raw = 60f + hb + d
            // the four places of a bar at the quick count, looked at only while there is a drum: a pause says nothing about the tempo
            val fast = if (raw < 88f) 2f * raw else raw; val drum = dev[0] > 0.25f * drumTop
            if (fast !in 104f..176f) { lone = 0f; looks = 0; ballad = false } else if (drum) {
                val v = places(fr * 60f / fast); lone += (v - lone) * max(0.07f, 1f / ++looks); if (looks >= 8) { if (lone > 0.56f) ballad = true else if (lone < 0.3f) ballad = false } }
            // where one place of the bar stands so far out from the start that nobody would dance the quick count, a second and a half is enough
            if (fast in 104f..190f && drum) { if (quickAt > 0f && abs(fast / quickAt - 1f) > 0.06f) quickN = 0; quickAt = fast; val was = answered; val v = places(fr * 60f / fast); answered = was; quick = if (quickN++ == 0) v else quick + (v - quick) * 0.35f; if (quickN >= 3 && quick > SOON) hurry = true else if (quickN < 3 || quick < 0.5f) hurry = false } else if (fast !in 104f..190f) { quickN = 0; hurry = false }
            // a bass drum on every beat of the quick count: nobody dances to that half as fast, whatever the bars look like
            if (evenly(fr * 60f / (if (raw < 91f) 2f * raw else raw))) { ballad = false; hurry = false; quickN = 0; lone = 0f; looks = 0; thin = 0; half = false; if (raw < 91f) steady = min(6, steady + 1) } else if (raw < 91f) steady = max(0, steady - 1)
            if (raw >= 91f) steady = 0
            // a slow song counted twice too fast (every second "beat" is empty, and no snare answers there) is counted slowly
            if (raw > 126f) { val e = every(fr * 60f / raw); thin = (thin + (if (e < 0.5f && !(fast in 104f..176f && drum && answered)) 1 else if (e > 0.62f || answered) -1 else 0)).coerceIn(-6, 6) } else { thin = 0; half = false }
            if (thin >= 5) half = true else if (thin <= -5) half = false
            val nb = if (half || (ballad || hurry) && raw >= 88f) raw / 2f else if (steady >= 3) 2f * raw else raw
            val leap = bpm == 0f || abs(nb / bpm - 1f) > 0.06f
            bpm = if (leap) nb else bpm + (nb - bpm) * 0.5f
            period = fr * 60f / bpm
            if (leap) { locked = false; forget() }
        }
        confidence = (conf * 1.6f).coerceIn(0f, 1f)
    }

    /** The bass drum was on at least seven of the last eight beats of period [p], one like the other. */
    private fun evenly(p: Float): Boolean {
        val r = (p * 0.07f).toInt().coerceIn(2, 4)
        for (k in DEAF until DEAF + p.toInt() + 1) {
            var c = 0; var a = 0f; var b = 0f
            for (j in 0..7) { var v = 0f; val at = (k + j * p).toInt(); if (at + r >= n) return false; for (q in -r..r) v = max(v, drumE[((pos - 1 - at - q) % n + n) % n]); if (v > EVEN) c++; if (j % 2 == 0) a += v else b += v }
            if (c >= 7 && min(a, b) > 0.7f * max(a, b)) return true
        }
        return false
    }

    /**
     * Is this another song than a few seconds ago?  The last [FRESH_S] seconds are looked at alone: when they come back at a
     * tempo that has nothing to do with the one believed, and clearly better than at that one, several times running, what
     * was heard before only stands in the way.
     */
    private fun another(): Boolean {
        val c = min((FRESH_S * fr).toInt(), min(n, filled)); if (c < 0.95f * FRESH_S * fr || bpm <= 0f) { moved = 0; return false }
        val x = FloatArray(c) { at0(it) }; val m = x.sum() / c; for (i in x.indices) x[i] -= m
        val ac = FloatArray((c * 0.72f).toInt()) { l -> var v = 0f; for (j in 0 until c - l) v += x[j] * x[j + l]; v * c / (c - l) }; val a0 = ac[0]; if (a0 <= 0f) return false
        fun of(lag: Float): Float { val l = lag.toInt(); if (l + 1 >= ac.size) return Float.NaN; val w = lag - l; return (ac[l] * (1 - w) + ac[l + 1] * w) / a0 }
        fun score(b: Float): Float { val lag = fr * 60f / b; val v = of(lag); val v2 = of(2 * lag).let { if (it.isNaN()) v else it }; val v3 = of(3 * lag).let { if (it.isNaN()) v2 else it }; val v4 = of(4 * lag).let { if (it.isNaN()) v2 else it }
            return (v + 0.3f * v2 + 0.9f * max(v3, v4) + 0.15f * of(lag / 2)) * exp(-0.5 * ((ln(b / 122.0) / ln(2.0)) / 0.9).pow(2.0)).toFloat() }
        var b1 = 0f; var s1 = 0f; for (i in 0..120) { val s = score(66f + i); if (s > s1) { s1 = s; b1 = 66f + i } }
        // the tempo believed, in all the ways it may be counted
        var s0 = 0f; for (k in floatArrayOf(0.5f, 1f, 2f)) for (d in -2..2) { val b = bpm * k * (1f + 0.008f * d); if (b in 60f..190f) s0 = max(s0, score(b)) }
        val r = b1 / bpm; val same = floatArrayOf(0.5f, 1f, 2f).any { abs(r / it - 1f) < 0.045f }; val kin = floatArrayOf(0.75f, 1.5f, 4f / 3f, 2f / 3f).any { abs(r / it - 1f) < 0.03f }
        moved = if (!same && s1 > OTHER_MIN && s1 > (if (kin) OTHER_KIN else OTHER) * s0) moved + 1 else max(0, moved - 1)
        return moved >= OTHER_N
    }
    private var moved = 0; private var steady = 0

    private fun afresh() {
        val c = (FRESH_S * fr).toInt(); for (j in c until n) { val i = ((pos - 1 - j) % n + n) % n; env[i] = 0f; side[i] = 0f; lowE[i] = 0f; midE[i] = 0f; drumE[i] = 0f }
        hist.fill(0f); moved = 0; steady = 0; thin = 0; half = false; lone = 0f; looks = 0; ballad = false; quickN = 0; hurry = false
    }

    private var thin = 0; private var half = false; private var quick = 0f; private var quickN = 0; private var quickAt = 0f; private var hurry = false
    private var lone = 0f; private var looks = 0; private var ballad = false; private var answered = false; private var drumTop = 0f
    /** The best grid of period [p]: how strong are its weaker beats against its stronger ones, every second one compared? */
    private fun every(p: Float): Float {
        var best = -1f; var a = 0f; var b = 0f
        for (k in 0 until p.toInt()) {
            var x = 0f; var y = 0f; var j = 0
            while (k + j * p < n - 3) { val v = (0..2).maxOf { at(side, k + j * p + it - 1f) }; if (j % 2 == 0) x += v else y += v; j++ }
            if (max(x, y) + 0.5f * min(x, y) > best) { best = max(x, y) + 0.5f * min(x, y); a = max(x, y); b = min(x, y) }
        }
        return b / max(1e-3f, a)
    }

    /**
     * 0..1: how much speaks for a slow song that is counted twice too fast although nothing in it is empty – eighths on the
     * piano, a busy drum.  Of the four places of such a "bar" one pair is the louder one in the middle region.  In dance
     * music and rock that is the snare on two and four, and both of them are alike in the bass; in a slow song it is the
     * first beat and the snare, and only one of them has a kick.  Where no pair is louder, any two opposite places that
     * differ will do.  [answered] afterwards: the snare comes on two and four of the quick count, so that is right.
     */
    private fun places(p: Float): Float {
        var best = -1f; var from = 0
        for (k in 0 until p.toInt()) { var x = 0f; var j = 0; while (k + j * p < n - 3) { x += near(side, k + j * p); j++ }; if (x > best) { best = x; from = k } }
        val m = FloatArray(4); val l = FloatArray(4); val c = IntArray(4); var j = 0
        while (from + j * p < n - 3) { val q = j % 4; m[q] += near(midE, from + j * p); l[q] += near(lowE, from + j * p); c[q]++; j++ }
        answered = false; if (c[3] < 2) return 0f
        for (q in 0..3) { m[q] /= c[q].toFloat(); l[q] /= c[q].toFloat() }
        val a = if (m[0] + m[2] >= m[1] + m[3]) 0 else 1; val top = l.max(); if (top < 1.5f) return 0f
        val other = (m[1 - a] + m[3 - a]) / max(1e-3f, m[a] + m[a + 2]); val one = abs(l[a] - l[a + 2]) / top; answered = other < 0.75f && one < 0.25f
        return if (other < 0.84f) one else max(one, abs(l[1 - a] - l[3 - a]) / top)
    }
    private fun near(a: FloatArray, ago: Float): Float = max(at(a, ago - 1f), max(at(a, ago), at(a, ago + 1f)))

    private fun forget() { seen = 0; down = -1; threes = 0; votes.fill(0f) }

    /** How well a beat [ago] frames back (and one period before it, and so on) falls on the strong rises. */
    private fun fit(ago: Float): Float {
        var s = 0f; var w = 1f; var j = 0
        while (j < 12 && ago + j * period < n - 2) { s += (at(side, ago + j * period) + 0.5f * (at(side, ago + j * period - 1f) + at(side, ago + j * period + 1f)) ) * w; w *= 0.92f; j++ }
        return s
    }

    private fun align() {
        if (n / period < 3f) return
        val steps = period.toInt()
        var bp = 0f; var bs = -1f
        for (k in 0 until steps) { val s = fit(k.toFloat()); if (s > bs) { bs = s; bp = k.toFloat() } }
        if (bs <= 0f) return
        fun due(ago: Float): Float { val e = frame - ago; return e + period * ceil((frame - e + 1e-6f) / period) }
        fun off(b: Float): Float = ((b - nextBeat + period / 2f) % period + period) % period - period / 2f
        if (nextBeat <= 0f || !locked) { nextBeat = due(bp); if (nextBeat - leadF <= lastBeat + period * 0.4f) nextBeat += period; locked = true; other = 0; return }
        // the best place near the grid we follow…
        var np = 0f; var ns = -1f
        for (k in 0 until steps) if (abs(off(due(k.toFloat()))) <= period * 0.17f) { val s = fit(k.toFloat()); if (s > ns) { ns = s; np = k.toFloat() } }
        // …is kept until another one has been clearly better for a while
        // where the drum is heard for itself it says which place is the beat, whatever plays louder between
        var here = 0f; var there = 0f; var dp = -1f
        for (k in 0 until steps) { val d = drums(k.toFloat()); val far = abs(off(due(k.toFloat()))); if (far <= period * 0.2f) here = max(here, d) else if (far > period * 0.28f && d > there) { there = d; dp = k.toFloat() } }
        onDrum = smoothstep(0.2f, 0.4f, here) * smoothstep(1.2f, 2f, here / (there + 1e-3f))
        if (there > 0.25f && there > 1.8f * here) {
            if (++drummed >= 6) { var gp = dp; var gs = -1f
                for (k in 0 until steps) { val f = off(due(k.toFloat())) - off(due(dp)); if (abs((f + 1.5f * period) % period - period / 2f) <= period * 0.12f) { val s = fit(k.toFloat()); if (s > gs) { gs = s; gp = k.toFloat() } } }
                nextBeat += off(due(gp)); if (nextBeat - leadF <= lastBeat + period * 0.3f) nextBeat += period; other = 0; drummed = 0; forget(); return }
        } else drummed = max(0, drummed - 1)
        if (bs > ns * 1.22f && abs(off(due(bp))) > period * 0.17f && drumOn < 0.5f) {
            if (++other >= 10) { nextBeat += off(due(bp)); if (nextBeat - leadF <= lastBeat + period * 0.3f) nextBeat += period; other = 0; forget() }
        } else other = max(0, other - 1)
        if (ns > 0f) nextBeat += 0.4f * off(due(np))
    }

    /** Is this beat a "one"?  Strong in the low region, a new chord, and no snare. */
    private fun judge() {
        judged = true
        val ago = frame - (lastBeat + leadF)
        var l = 0f; var m = 0f; val a = (ago - period * 0.18f).coerceAtLeast(0f).toInt(); val b = (ago + period * 0.14f).toInt()
        for (k in a..b) { l = max(l, at(lowE, k.toFloat())); m = max(m, at(midE, k.toFloat())) }
        var xy = 0f; var xx = 1e-9f; var yy = 1e-9f
        for (i in 0 until SHAPE) { xy += now[i] * before[i]; xx += now[i] * now[i]; yy += before[i] * before[i] }
        val i = bi % BARS; hl[i] = l; hm[i] = m; hh[i] = 1f - xy / sqrt(xx * yy)
        if (seen < 12) return
        val c = min(seen, BARS - 4)
        val zl = z(hl, c); val zm = z(hm, c); val zh = z(hh, c)
        fun again(lag: Int): Float { var s = 0f; for (k in 0 until c - lag) s += zl[k] * zl[k + lag] + 0.7f * zm[k] * zm[k + lag] + 1.2f * zh[k] * zh[k + lag]; return s / (c - lag) }
        val r3 = again(3); val r4 = again(4)
        threes = (threes + (if (r3 > r4 + 0.35f) 1 else -1)).coerceIn(-8, 8)
        val want = if (threes >= 6) 3 else if (threes <= 0) 4 else meter
        if (want != meter) { meter = want; votes.fill(0f); down = -1 }
        // z[0] is this beat, z[k] the one k beats ago: which of the places in the bar carries the "ones"?
        val s = FloatArray(meter); val q = IntArray(meter)
        for (k in 0 until c) { val o = Math.floorMod(bi - k, meter); s[o] += zl[k] + 1.3f * zh[k] - 0.6f * zm[k]; q[o]++ }
        for (o in 0 until meter) s[o] = s[o] / max(1, q[o])
        var top = 0; for (o in 1 until meter) if (s[o] > s[top]) top = o
        var second = -9f; for (o in 0 until meter) if (o != top) second = max(second, s[o])
        for (o in 0 until 4) votes[o] *= 0.88f
        votes[top] += (s[top] - second).coerceIn(0f, 1f)
        var lead = 0; for (o in 1 until meter) if (votes[o] > votes[lead]) lead = o
        val cur = if (down >= 0) votes[Math.floorMod(down, meter)] else 0f
        if (votes[lead] > 0.9f && votes[lead] > cur * 1.8f) down = lead
    }

    private fun z(h: FloatArray, c: Int): FloatArray {
        val o = FloatArray(c) { h[Math.floorMod(bi - it, BARS)] }
        val m = o.average().toFloat(); var d = 0f; for (v in o) d += (v - m) * (v - m); d = sqrt(d / c) + 0.02f + 0.05f * abs(m)
        for (i in o.indices) o[i] = (o[i] - m) / d
        return o
    }

    companion object { private const val BARS = 52; private const val DEAF = 9; const val SHAPE = 24
        /** From where on a bass drum counts as heard; how long the look at the last seconds alone is; how much better another tempo must be there, and how much one that is only another way to count the same bar. */
        private const val EVEN = 0.3f; private const val FRESH_S = 3.6f; private const val OTHER = 1.3f; private const val OTHER_KIN = 1.6f; private const val OTHER_MIN = 0.6f; private const val OTHER_N = 2
        /** So clearly must one place of the bar stand out ([places]) that a song is counted slowly at once. */
        private const val SOON = 0.86f
    }
}
