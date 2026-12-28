package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Hears the snare (or the clap) and the cymbals, from the rises in the low, the middle and the high region of one hop.  A
 * hit is judged against the usual rises and against the strongest ones of the last seconds, so it works at any volume.
 */
class DrumEar(private val fr: Float) {
    var snares = 0; private set
    var hats = 0; private set
    private var mMean = 0f; private var mPeak = 0f; private var hMean = 0f; private var hPeak = 0f; private var lPeak = 0f
    private var sinceSnare = 9f; private var sinceHat = 9f; private var sinceLow = 9f

    /** [beat] = the beat of the bar and how far into it; [sure]: the beat is known. */
    fun feed(low: Float, mid: Float, high: Float, silent: Boolean, sure: Boolean, beatCount: Int, phase: Float) {
        val dt = 1f / fr; sinceSnare += dt; sinceHat += dt; sinceLow += dt
        val fall = 0.5f.pow(dt / 1.5f)
        lPeak = max(low, lPeak * fall); mPeak = max(mid, mPeak * fall); hPeak = max(high, hPeak * fall)
        if (low > 0.45f * lPeak && low > 0.02f) sinceLow = 0f
        if (!silent) {
            // the click of the bass drum rises in the middle too: with the drum a snare is only believed on the second and fourth beat
            val near = if (phase > 0.8f) beatCount + 1 else beatCount
            val back = sure && (phase < 0.25f || phase > 0.8f) && near % 2 == 1
            val both = mid > 2.6f * mMean + 0.015f && mid > 0.5f * mPeak && high > 1.8f * hMean + 0.01f
            if (both && sinceSnare > 0.17f && (if (sinceLow < 0.045f) back else mid > 0.6f * mPeak)) { snares++; sinceSnare = 0f }
            if (high > 2.2f * hMean + 0.015f && high > 0.3f * hPeak && sinceHat > 0.085f) { hats++; sinceHat = 0f }
        }
        val k = min(1f, dt * 1.2f); mMean += (mid - mMean) * k; hMean += (high - hMean) * k
    }
}

/**
 * Hears the blows of a song, whatever strikes: 48 narrow bands, each against what is usual in it, so that a cymbal counts as
 * much as a bass drum and a singer does not drown them.  A band only rises where its neighbours were lower a moment ago,
 * too: a voice that slides is not a blow.  In two films of the same song, made in the same room, 96 of 100 hard blows
 * were heard in both, within a hundredth of a second.
 */
class BlowEar(sr: Int, hop: Int, private val nfft: Int) {
    private val fr = sr.toFloat() / hop
    private val edge = IntArray(BANDS + 1) { (LOW_HZ * (HIGH_HZ / LOW_HZ).toDouble().pow(it / BANDS.toDouble()) * nfft / sr).roundToInt().coerceIn(1, nfft / 2) }
    private val usual = FloatArray(BANDS); private val log = Array(3) { FloatArray(BANDS) }; private var n = 0; private var fed = 0
    private val mean = FloatArray(4); private val dev = FloatArray(4) { 0.05f }; private val z = FloatArray(4); private val z1 = FloatArray(4); private val z2 = FloatArray(4)
    private var since = 99
    /** How far this moment stands out: all of the sound, its low, its middle and its high third.  1.5 = a blow, 3 = a hard one. */
    val out: FloatArray get() = z
    /** Blows heard so far; the last one came at [at] (seconds of sound) and was [hard]; [what] = all of it in one number, see [BlowKind]. */
    var blows = 0; private set
    var at = 0f; private set
    var hard = 0f; private set
    var what = 0; private set

    /** [mag] = the spectrum of the last hop, [t] = its time. */
    fun feed(mag: FloatArray, t: Float, silent: Boolean) {
        z1.copyInto(z2); z.copyInto(z1); since++
        if (silent) { z.fill(0f); fed = 0; return }
        val now = log[n % 3]; val old = log[(n + 1) % 3]; n++; fed++
        val k = max(1f / (4f * fr), 1f / fed); val q = FloatArray(4)
        for (b in 0 until BANDS) { val a = edge[b]; val e = max(a + 1, edge[b + 1]); var s = 0f; for (i in a until e) s += mag[i]
            s /= sqrt((e - a).toFloat()); usual[b] += (s - usual[b]) * k; now[b] = kotlin.math.ln(1f + s / (0.3f * usual[b] + 1e-7f)) }
        if (fed > 3) for (b in 0 until BANDS) { val was = max(old[b], max(old[max(0, b - 1)], old[min(BANDS - 1, b + 1)])); val d = max(0f, now[b] - was); q[0] += d; q[if (b < 14) 1 else if (b < 34) 2 else 3] += d }
        q[0] /= BANDS; q[1] /= 14f; q[2] /= 20f; q[3] /= 14f
        val g = max(1f / (2f * fr), 1f / fed)
        for (i in 0..3) { z[i] = ((q[i] - mean[i]) / (dev[i] + 1e-3f)).coerceIn(0f, 12f); mean[i] += (q[i] - mean[i]) * g; dev[i] += (kotlin.math.abs(q[i] - mean[i]) - dev[i]) * g }
        z[0] = max(z[0], DEEP * z[1])
        // a blow is a peak: it counts when it has stopped growing, one hop after it came
        if (fed > 40 && z1[0] > BLOW && z1[0] >= z2[0] && z[0] <= z1[0] && since > GAP) { blows++; since = 1; at = t - 1f / fr; hard = z1[0]
            what = BlowKind.pack(z1[0], max(z1[1], max(z[1], z2[1])), max(z1[2], max(z[2], z2[2])), max(z1[3], max(z[3], z2[3]))) }
    }

    companion object { const val BANDS = 48; const val LOW_HZ = 40f; const val HIGH_HZ = 15000f; const val BLOW = 1.5f; const val HARD = 3f; private const val GAP = 5
        /** A bass drum that only the low bands feel, under cymbals, counts as well: this much of what it is there. */
        private const val DEEP = 0.6f }
}

/**
 * How strongly the rhythm drives, now: every stroke of the last two or three seconds with its weight, whatever the song is
 * called.  A stroke is a jump of the level within a thirtieth of a second, in decibels – so it means the same loud or soft,
 * near the loudspeaker or far from it.  The low drum leads: where it comes only now and then, as in a ballad, all the claps
 * and cymbals between its strokes do not make the song a quick one.
 */
class ForceEar(private val fr: Float) {
    /** Weight of the strokes a second: about 5 under a singer with a piano, 10 with a quiet drum, 20 and more in a club. */
    var rate = 0f; private set
    private val db = Array(4) { FloatArray(5) }; private val low = FloatArray(5); private val mid = FloatArray(5); private var n = 0
    /** Low strokes a second. */
    var often = 0f; private set
    private var sum = 0f; private var small = 0f; private var count = 0f; private var age = 0f; private var share = -30f; private var lowS = 0f; private var midS = 0f; private var sinceLow = 9f; private var sinceMid = 9f; private var gap = 0.6f
    private fun p(b: FloatArray, f: Int, t: Int): Float { var s = 0.0; for (i in f..t) s += Math.pow(10.0, b[i] / 10.0); return s.toFloat() }

    /** [b] = the eight bands of [MusicSense.BANDS_HZ] in dB, once per hop. */
    fun feed(b: FloatArray, silent: Boolean) {
        val dt = 1f / fr; sinceLow += dt; sinceMid += dt
        if (silent) { n = 0; age = 0f; val c = kotlin.math.exp(-dt / 0.4f); sum *= c; small *= c; count *= c; rate *= c; often *= c; share = -30f; return }
        val now = db[n % 4]; val l = p(b, 0, 1); val m = p(b, 2, 4)
        for ((i, v) in floatArrayOf(l, p(b, 2, 3), p(b, 4, 4), p(b, 5, 5), p(b, 6, 7)).withIndex()) now[i] = 10f * kotlin.math.log10(v + 1e-8f)
        val k = min(1f, dt / 0.06f); lowS += (l - lowS) * k; midS += (m - midS) * k; val s = 10f * kotlin.math.log10((lowS + 1e-9f) / (midS + 1e-9f)); share = if (s > share) s else share - 24f * dt
        for (i in 4 downTo 1) { low[i] = low[i - 1]; mid[i] = mid[i - 1] }
        val was = db[(n + 1) % 4]; if (n >= 3) { low[0] = max(0f, now[0] - was[0]); var q = 0f; for (i in 1..4) q += max(0f, now[i] - was[i]); mid[0] = q / 4f } else { low[0] = 0f; mid[0] = 0f }
        n++; if (n > 4000) n -= 2000; age += dt
        if (n > 8) {
            // over a bass that hums on, the drum lifts the low end by a few decibels only: then its click has to say it, too
            val j = low[2] + (if (low[2] > 2.2f) 0.8f * max(mid[1], max(mid[2], mid[3])) else 0f)
            if (j > 6f && low[2] >= low.max() && sinceLow > 0.12f && share > -8f) { if (sinceLow < 2.5f) gap += (sinceLow.coerceAtLeast(0.2f) - gap) * 0.2f; sinceLow = 0f; sum += min(max(low[2], 0.85f * j), 16f) - 4f; count += 1f }
            if (mid[2] > 4f && mid[2] >= mid.max() && sinceMid > 0.12f) { sinceMid = 0f; small += 0.6f * (min(mid[2], 12f) - 2f) }
        }
        // the low drum has stopped: that is heard at once, whoever sings on, and not only when the last strokes have been forgotten
        val gone = sinceLow > max(0.95f, 2.2f * gap); if (gone) age = max(0f, age - 4f * dt); val c = kotlin.math.exp(-dt / (if (gone) 0.45f else TAU)); sum *= c; small *= c; count *= c
        val per = 1f / (TAU * (1f - kotlin.math.exp(-max(age, 1.6f) / TAU))); often += (count * per - often) * min(1f, dt / 0.3f)
        // two strokes a second drive more than twice as much as one
        rate += (((sum + small * smoothstep(0.6f, 1.5f, often)) * (0.55f + 0.45f * smoothstep(0.7f, 1.9f, often)) * per).coerceAtMost(TOP) - rate) * min(1f, dt / 0.3f)
    }
    private companion object { const val TAU = 2.2f; const val TOP = 40f }
}

/** A blow in sixteen bits: how hard all of it, its low, its middle and its high part were, in halves. */
object BlowKind {
    private fun q(v: Float) = (v * 2f + 0.5f).toInt().coerceIn(0, 15)
    fun pack(all: Float, low: Float, mid: Float, high: Float) = (q(all) shl 12) or (q(low) shl 8) or (q(mid) shl 4) or q(high)
    fun all(w: Int) = (w shr 12 and 15) / 2f
    fun low(w: Int) = (w shr 8 and 15) / 2f
    fun mid(w: Int) = (w shr 4 and 15) / 2f
    fun high(w: Int) = (w and 15) / 2f
    /** 0..1: from a blow that can just be heard to the hardest. */
    fun force(all: Float) = ((all - 1.2f) / 3.8f).coerceIn(0f, 1f)
    /** The bass drum; the snare or the clap; only a cymbal or something small and bright. */
    fun drum(w: Int) = low(w) >= 1.5f && low(w) >= 0.6f * max(mid(w), high(w))
    fun snare(w: Int) = !drum(w) && mid(w) >= 2f && high(w) >= 1.5f
    fun small(w: Int) = !drum(w) && !snare(w)
}

/**
 * Follows the tune: which note stands out now, from A3 to about A6.  The sound is thinned to a few thousand samples a
 * second, so that a window of a fifth of a second tells neighbouring notes apart.  It hears the loudest voice, not every
 * singer in a mix: good enough for the colour to change with the melody.
 */
class NoteEar(sr: Int) {
    /** 0..11 (C = 0), -1 = no note heard yet. */
    var note = -1; private set
    /** 0..1: how high it lies. */
    var height = 0.5f; private set
    /** 0..1: how clearly it stands out now. */
    var sure = 0f; private set

    private val by = (sr / 5512.5f).roundToInt().coerceAtLeast(1); private val rate = sr / by.toFloat()
    private val fir = FloatArray(6 * by) { i -> val x = i - (6 * by - 1) / 2.0; val s = if (kotlin.math.abs(x) < 1e-6) 1.0 else sin(PI * x * 0.8 / by) / (PI * x * 0.8 / by); (s * (0.54 - 0.46 * cos(2 * PI * i / (6 * by - 1)))).toFloat() }
        .also { f -> val s = f.sum(); for (i in f.indices) f[i] /= s }
    /** What is played under the tune. */
    val chord = ChordEar(rate)
    private val raw = FloatArray(fir.size); private var rawAt = 0; private var skip = 0
    private val ring = FloatArray(N); private var at = 0; private var fresh = 0
    private val fft = Fft(N); private val re = FloatArray(N); private val im = FloatArray(N)
    private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / N)).toFloat() }
    private val mag = FloatArray(N / 2 + 1); private val score = FloatArray(NOTES)
    private var candidate = -1; private var held = 0; private var now = -1

    fun feed(x: FloatArray, silent: Boolean) {
        for (v in x) {
            raw[rawAt] = v; rawAt = (rawAt + 1) % raw.size
            if (++skip < by) continue
            skip = 0; var s = 0f; for (i in fir.indices) s += fir[i] * raw[(rawAt + i) % raw.size]
            ring[at] = s; at = (at + 1) % N; fresh++; chord.add(s)
        }
        chord.look(silent)
        if (fresh < rate * 0.045f) return
        fresh = 0
        if (silent) { sure = 0f; score.fill(0f); held = 0; candidate = -1; return }
        for (i in 0 until N) { re[i] = ring[(at + i) % N] * win[i]; im[i] = 0f }
        fft.transform(re, im)
        var sum = 0f
        for (i in 0..N / 2) { mag[i] = sqrt(sqrt(re[i] * re[i] + im[i] * im[i])); if (i > 0) sum += mag[i] }          // the square root lets a quiet voice count beside a loud bass
        val mean = sum / (N / 2)
        fun peak(f: Float): Float { val b = f * N / rate; if (b > N / 2 - 2) return mean; val i = b.toInt(); val w = b - i; return mag[i] * (1 - w) + mag[i + 1] * w }
        var best = 0; var avg = 0f
        for (k in 0 until NOTES) {
            val f = LOW * 2f.pow(k / 12f)
            // the tone with its overtones; what is as strong between the notes is noise or a drum
            val v = max(0f, peak(f) - 0.5f * (peak(f * 0.971f) + peak(f * 1.03f))) + 0.5f * max(0f, peak(2 * f) - mean) + 0.25f * max(0f, peak(3 * f) - mean) + 0.4f * max(0f, peak(f) - mean)
            score[k] += (v - score[k]) * 0.55f; avg += score[k]
        }
        for (k in 1 until NOTES) if (score[k] > score[best]) best = k
        avg /= NOTES
        val clear = if (score[best] <= 1e-6f) 0f else ((score[best] / (avg + 1e-6f) - 2f) / 4f).coerceIn(0f, 1f)
        sure += (clear - sure) * 0.4f
        if (best == candidate) held++ else { candidate = best; held = 0 }
        // another note must be there twice in a row and really stand out from the old one
        if (clear > 0.12f && held >= 1 && best != now && (now < 0 || score[best] > 1.12f * score[now])) { now = best; note = (best + 9) % 12 }
        if (now >= 0) height += (now / (NOTES - 1f) - height) * 0.5f
    }

    private companion object { const val N = 1024; const val NOTES = 37; const val LOW = 220f }
}

/**
 * Hears the harmony: which major or minor chord the instruments play now.  A window of three quarters of a second tells the
 * notes of the low and middle octaves apart; all octaves are laid on top of each other and compared with the 24 chords.
 * Good enough to know when the harmony moves on and that it has come back, which is all the colours need.
 */
class ChordEar(private val rate: Float) {
    /** 0..11 = C major … B major, 12..23 = the minor ones, -1 = none yet. */
    var now = -1; private set
    /** How often it has changed. */
    var changes = 0; private set

    private val ring = FloatArray(N); private var at = 0; private var fresh = 0; private var fed = 0
    private val fft = Fft(N); private val re = FloatArray(N); private val im = FloatArray(N); private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / N)).toFloat() }
    private val from = (100f * N / rate).toInt() + 1; private val to = min(N / 2 - 1, (1100f * N / rate).toInt())
    private val pitch = FloatArray(to + 1) { if (it < from) 0f else 12f * (kotlin.math.ln(it * rate / N / 440f) / kotlin.math.ln(2f)) + 69f }
    private val part = IntArray(to + 1) { Math.floorMod(pitch[it].roundToInt(), 12) }
    private val weight = FloatArray(to + 1) { if (it < from) 0f else { val d = (pitch[it] - pitch[it].roundToInt()) / 0.25f; kotlin.math.exp(-d * d) / sqrt(it * rate / N / 200f) } }
    private val chroma = FloatArray(12); private val look = FloatArray(12); private val score = FloatArray(24); private var hold = 0; private val mag = FloatArray(to + 1)

    fun add(v: Float) { ring[at] = v; at = (at + 1) % N; fresh++; if (fed < N) fed++ }

    fun look(silent: Boolean) {
        if (fresh < rate / 8f) return
        fresh = 0
        if (silent) { fed = 0; chroma.fill(0f); score.fill(0f); hold = 0; now = -1; return }
        if (fed < N) return
        for (i in 0 until N) { re[i] = ring[(at + i) % N] * win[i]; im[i] = 0f }
        fft.transform(re, im); var top = 1e-9f; for (i in from..to) { mag[i] = sqrt(re[i] * re[i] + im[i] * im[i]); top = max(top, mag[i]) }
        look.fill(0f); for (i in from..to) look[part[i]] += mag[i] / top * weight[i]
        var l = 0f; for (v in look) l += v * v; l = sqrt(l) + 1e-9f; var mean = 0f
        for (i in 0..11) { chroma[i] += (look[i] / l - chroma[i]) * 0.35f; mean += chroma[i] / 12f }
        l = 0f; for (i in 0..11) { look[i] = chroma[i] - 0.6f * mean; l += look[i] * look[i] }; l = sqrt(l) + 1e-9f
        var best = 0
        for (c in 0..23) { val r = c % 12; val v = (look[r] + 0.8f * look[(r + (if (c < 12) 4 else 3)) % 12] + 0.9f * look[(r + 7) % 12]) / l / FIT; score[c] += (v - score[c]) * 0.5f; if (score[c] > score[best]) best = c }
        // another one must be clearly better twice in a row
        if (now < 0 || best != now && score[best] > score[now] + 0.05f) hold++ else hold = 0
        if (hold >= 2) { hold = 0; now = best; changes++ }
    }
    private companion object { const val N = 4096; const val FIT = 1.565f }
}
