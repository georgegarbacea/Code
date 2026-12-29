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
    /** How far the low end stands above the middle in this song when its drum plays, dB: one record has much bass, another little, and the way the sound comes changes it again. */
    private var heavy = START
    private var heard = 0f; private var quiet = 0f
    /** The strongest low blow of this song so far, dB, sinking slowly: a chord that only ripples is far below it. */
    private var lowTop = -80f
    private fun p(b: FloatArray, f: Int, t: Int): Float { var s = 0.0; for (i in f..t) s += Math.pow(10.0, b[i] / 10.0); return s.toFloat() }

    /** [b] = the eight bands of [MusicSense.BANDS_HZ] in dB, once per hop. */
    fun feed(b: FloatArray, silent: Boolean) {
        val dt = 1f / fr; sinceLow += dt; sinceMid += dt
        if (silent) { n = 0; age = 0f; val c = kotlin.math.exp(-dt / 0.4f); sum *= c; small *= c; count *= c; rate *= c; often *= c; share = -30f; quiet += dt; if (quiet > 1.5f) { heavy = START; heard = 0f; lowTop = -80f }; return }
        val now = db[n % 4]; val l = p(b, 0, 1); val m = p(b, 2, 4)
        for ((i, v) in floatArrayOf(l, p(b, 2, 3), p(b, 4, 4), p(b, 5, 5), p(b, 6, 7)).withIndex()) now[i] = 10f * kotlin.math.log10(v + 1e-8f)
        val k = min(1f, dt / 0.06f); lowS += (l - lowS) * k; midS += (m - midS) * k; val s = 10f * kotlin.math.log10((lowS + 1e-9f) / (midS + 1e-9f)); share = if (s > share) s else share - 24f * dt
        quiet = 0f; heard += dt; heavy = if (share > heavy) heavy + (share - heavy) * min(1f, dt / 0.4f) else max(-14f, heavy - dt * (if (heard < 15f) 1.2f else 0.15f))
        lowTop = if (now[0] > lowTop) now[0] else lowTop - 0.08f * dt
        for (i in 4 downTo 1) { low[i] = low[i - 1]; mid[i] = mid[i - 1] }
        val was = db[(n + 1) % 4]; if (n >= 3) { low[0] = max(0f, now[0] - was[0]); var q = 0f; for (i in 1..4) q += max(0f, now[i] - was[i]); mid[0] = q / 4f } else { low[0] = 0f; mid[0] = 0f }
        n++; if (n > 4000) n -= 2000; age += dt
        if (n > 8) {
            // over a bass that hums on, the drum lifts the low end by a few decibels only: then its click has to say it, too
            val j = low[2] + (if (low[2] > 2.2f) 0.8f * max(mid[1], max(mid[2], mid[3])) else 0f)
            if (j > 6f && low[2] >= low.max() && sinceLow > 0.12f && (share > -8f || share > max(THIN, heavy - 9.5f) && max(now[0], max(db[(n + 3) % 4][0], db[(n + 2) % 4][0])) > lowTop - 9f)) { if (sinceLow < 2.5f) gap += (sinceLow.coerceAtLeast(0.2f) - gap) * 0.2f; sinceLow = 0f; sum += min(max(low[2], 0.85f * j), 16f) - 4f; count += 1f }
            if (mid[2] > 4f && mid[2] >= mid.max() && sinceMid > 0.12f) { sinceMid = 0f; small += 0.6f * (min(mid[2], 12f) - 2f) }
        }
        // the low drum has stopped: that is heard at once, whoever sings on, and not only when the last strokes have been forgotten
        val gone = sinceLow > max(0.95f, 2.2f * gap); if (gone) age = max(0f, age - 4f * dt); val c = kotlin.math.exp(-dt / (if (gone) 0.45f else TAU)); sum *= c; small *= c; count *= c
        val per = 1f / (TAU * (1f - kotlin.math.exp(-max(age, 1.6f) / TAU))); often += (count * per - often) * min(1f, dt / 0.3f)
        // two strokes a second drive more than twice as much as one
        rate += (((sum + small * smoothstep(0.6f, 1.5f, often)) * (0.55f + 0.45f * smoothstep(0.7f, 1.9f, often)) * per).coerceAtMost(TOP) - rate) * min(1f, dt / 0.3f)
    }
    private companion object { const val TAU = 2.2f; const val TOP = 40f; const val START = 5f
        /** Applause and wind are spread evenly over all bands: this much lower stands their low end; a drum, however thin it comes, is above it. */
        const val THIN = -10.5f }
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

/**
 * Tells the bass drum from a note of the bass.  Both are low and both begin suddenly, and in much dance music the bass plays
 * loudest exactly between the beats – but the skin of a drum is hit once: between 130 and 300 Hz it has lost 8 to 10 dB after
 * 70 ms, while a note stays, 2 to 3 dB in the same time (measured in the films).  So this is known a tenth of a second late:
 * too late for a flash, in time for the clock, which has to know which of the two is the beat.
 */
class DrumMark(sampleRate: Int) {
    private class Pass(up: Boolean, f: Float, sr: Int) {
        private val w = 2.0 * PI * f / sr; private val al = sin(w) * 0.70710678; private val c = cos(w); private val a0 = 1 + al
        private val b0 = ((if (up) 1 + c else 1 - c) / 2 / a0).toFloat(); private val b1 = ((if (up) -(1 + c) else 1 - c) / a0).toFloat(); private val a1 = (-2 * c / a0).toFloat(); private val a2 = ((1 - al) / a0).toFloat()
        private var z1 = 0f; private var z2 = 0f
        fun next(x: Float): Float { val y = b0 * x + z1; z1 = b1 * x - a1 * y + z2; z2 = b0 * x - a2 * y; return y }
    }
    private val mid = listOf(Pass(true, 130f, sampleRate), Pass(true, 130f, sampleRate), Pass(false, 300f, sampleRate), Pass(false, 300f, sampleRate)); private val low = listOf(Pass(false, 110f, sampleRate), Pass(false, 110f, sampleRate), Pass(true, 35f, sampleRate))
    /** Longer than one swing of the lowest note, or each swing would look like a stroke. */
    private val win = FloatArray(10) { val v = sin(PI * (it + 1) / 11).toFloat(); v * v / 5.5f }
    private val dt = BLOCK.toFloat() / sampleRate; private val m = FloatArray(64) { -90f }; private val l = FloatArray(64) { -90f }; private val pm = FloatArray(10); private val pl = FloatArray(10)
    private var n = 0; private var c = 0; private var sm = 0f; private var sl = 0f; private var topM = -40f; private var topL = -40f; private var quiet = 99
    private fun of(ms: Int) = (ms / 1000f / dt).roundToInt()
    private val rise = of(40); private val reach = of(30); private val from = of(75); private val to = of(100)

    /** One piece of sound; returns how much looked like the stroke of a drum [LATE_S] seconds before its end, 0..1. */
    fun feed(x: FloatArray, silent: Boolean): Float {
        var best = 0f
        for (v in x) { var a = v; for (p in mid) a = p.next(a); var b = v; for (p in low) b = p.next(b); sm += a * a; sl += b * b; if (++c == BLOCK) { c = 0; best = max(best, block(silent)); sm = 0f; sl = 0f } }
        return best
    }
    private fun back(a: FloatArray, ago: Int) = a[Math.floorMod(n - 1 - ago, a.size)]
    private fun block(silent: Boolean): Float {
        pm[n % 10] = sm / BLOCK; pl[n % 10] = sl / BLOCK; var a = 0f; var b = 0f; for (i in 0 until 10) { val k = Math.floorMod(n - i, 10); a += win[i] * pm[k]; b += win[i] * pl[k] }
        m[n % 64] = 10f * kotlin.math.log10(a + 1e-12f); l[n % 64] = 10f * kotlin.math.log10(b + 1e-12f); n++
        fun top(t: Float, v: Float) = if (v > t) t + (v - t) * 0.15f else t - 0.5f * dt
        topM = max(-60f, top(topM, back(m, 0))); topL = max(-55f, top(topL, back(l, 0))); quiet = if (silent) 0 else quiet + 1; if (quiet < m.size) return 0f
        var peak = -90f; for (i in to - reach..to) peak = max(peak, back(m, i)); var was = 99f; for (i in to..to + rise) was = min(was, back(m, i)); val up = smoothstep(3f, 8f, peak - was); if (up == 0f) return 0f
        var after = 99f; for (i in 0..to - from) after = min(after, back(m, i)); var deep = -90f; for (i in to - of(70)..to + 2) deep = max(deep, back(l, i))
        return up * smoothstep(3.5f, 7f, peak - after) * smoothstep(-14f, -8f, deep - topL) * smoothstep(-16f, -10f, peak - topM)          // a clap falls as fast, but there is nothing below it
    }
    companion object { private const val BLOCK = 128; const val LATE_S = 0.1f }
}

/** The bass in one moment: [hits] strokes so far, the last one began at [at] seconds with [force] 0..1 (it still grows for a tenth of a second) and [level] dB at its loudest; [body] 0..1 = how much bass there is right now, against the strongest of this song. */
class BassNow(val hits: Int, val at: Float, val force: Float, val body: Float, val level: Float = -90f, val curve: BassCurve? = null)

/** How loud the bass has been, dB, a value every [step] seconds and each over a fiftieth of a second: only the last seconds, for whoever keeps more of it.  [n] values so far, the last one [at] seconds. */
class BassCurve(val step: Float) {
    private val v = FloatArray(1024); val size get() = v.size
    @Volatile var at = 0f; private set; @Volatile var n = 0; private set
    fun add(db: Float, t: Float) { v[n % v.size] = db; at = t; n++ }
    operator fun get(i: Int) = v[i % v.size]
}

/**
 * Looks back at the bass of a whole song.  While it plays nobody knows yet which of its strokes will stand out; afterwards it is
 * easy to see: a peak that comes near the loudest bass of the song, rises well above what is around it and has no louder one
 * within a third of a second.  A long note that swells is one as well, though its beginning is no stroke.
 */
object BassLook {
    /** When, counted in steps, and how loud. */
    class Peak(val at: Int, val db: Float)
    /** [v] = the curve in tenths of a decibel.  The peaks and, last of all, the level that nearly nothing of the song goes beyond. */
    fun peaks(v: IntArray, step: Float): Pair<List<Peak>, Float> {
        val n = v.size; if (n < 200) return emptyList<Peak>() to 0f
        val many = IntArray(1400); for (x in v) many[(x + 1000).coerceIn(0, 1399)]++; var left = n / 100; var top = 1399; while (top > 0 && left >= many[top]) left -= many[top--]; top -= 1000
        val near = top - 75; val gap = Math.round(0.3f / step); val back = Math.round(0.123f / step)
        val all = (1 until n - 1).filter { v[it] >= near && v[it] > v[it - 1] && v[it] >= v[it + 1] }; val out = BooleanArray(n)
        for (i in all.sortedByDescending { v[it] }) if (!out[i]) for (j in max(0, i - gap + 1)..min(n - 1, i + gap - 1)) if (j != i) out[j] = true
        fun falls(i: Int, d: Int): Boolean { var j = i; while (j in 0 until n && v[j] <= v[i]) { if (v[i] - v[j] >= 60) return true; j += d }; return false }
        // it is felt when it comes near its full strength, and if it was never far from that, at its top
        return all.filter { !out[it] && falls(it, -1) && falls(it, 1) }.map { i -> var j = i; while (j > 0 && i - j <= back && v[j] >= near - 30) j--; Peak(if (i - j <= back && v[j] < near - 30) j + 1 else i, v[i] / 10f) } to top / 10f
    }
}

/**
 * Hears the bass by itself, 38 to 150 Hz, in the sound and not in its spectrum: so a stroke is known some 30 ms after it began,
 * whether it is a drum or a string, on the beat or between two.  Everything is measured against the loudest bass of the last
 * bars, so it works at any volume.
 */
class BassEar(sampleRate: Int) {
    private class Pass(kind: Int, f: Float, sr: Int) {
        private val w = 2.0 * PI * f / sr; private val al = sin(w) * 0.70710678; private val c = cos(w); private val a0 = 1 + al
        private val b0 = ((if (kind == 0) 1 - c else 1 + c) / 2 / a0).toFloat(); private val b1 = ((if (kind == 0) 1 - c else -(1 + c)) / a0).toFloat(); private val a1 = (-2 * c / a0).toFloat(); private val a2 = ((1 - al) / a0).toFloat()
        private var z1 = 0f; private var z2 = 0f
        fun next(x: Float): Float { val y = b0 * x + z1; z1 = b1 * x - a1 * y + z2; z2 = b0 * x - a2 * y; return y }
    }
    private val low = Pass(0, 150f, sampleRate); private val high = Pass(1, 38f, sampleRate)
    private val dt = BLOCK.toFloat() / sampleRate; private val past = FloatArray(max(4, (0.14f / dt).toInt())) { -90f }; private var n = 0; private val four = FloatArray(4); private val seven = FloatArray(7); private val curve = BassCurve(2 * dt); private var sum = 0f; private var c = 0
    private var all = 0f; private var loud = 0f; private var share = -20f          // everything that sounds, and how near to it the bass has come lately, dB
    private var top = -40f; private var peak = -90f; private var before = -90f; private var last = -9f; private var t = 0f; private var quiet = 0f; private var far = 0f
    var hits = 0; private set; var at = -9f; private set; var force = 0f; private set; var body = 0f; private set; private var level = -90f

    /** One piece of sound; [end] = the time of its end. */
    fun feed(x: FloatArray, end: Float, silent: Boolean) {
        t = end - x.size * dt / BLOCK
        for (v in x) { val y = high.next(low.next(v)); sum += y * y; all += v * v; if (++c == BLOCK) { c = 0; four[n % 4] = sum / BLOCK; seven[n % 7] = sum / BLOCK; loud += (all / BLOCK - loud) * min(1f, dt / 0.25f); sum = 0f; all = 0f; block(silent) } }
    }
    private fun block(silent: Boolean) {
        t += dt; val l = 10f * kotlin.math.log10((four[0] + four[1] + four[2] + four[3]) / 4f + 1e-12f); past[n++ % past.size] = l
        if (n % 2 == 0) { var s = 0f; for (v in seven) s += v; curve.add(10f * kotlin.math.log10(s / 7f + 1e-12f), t - 3.5f * dt) }
        quiet = if (silent) quiet + dt else 0f; if (quiet > 1.4f) { top = -40f; body = 0f; far = 0f; share = -20f; return }
        // a chord ripples down there as well: in music without a bass that is far below the rest and means nothing
        share = max(share - 0.4f * dt, l - 10f * kotlin.math.log10(loud + 1e-12f)); val real = smoothstep(-6.5f, -4f, share)
        // the yardstick rises at once and sinks slowly, and slower still while there is no bass at all: a break does not make a murmur a drum
        far = if (l > top - 10f) 0f else far + dt; top = if (l > top) top + (l - top) * 0.1f else top - (if (far > 1.2f) 0.06f else 0.4f) * dt; top = max(top, -52f)
        val since = t - last; val was = peak; peak = if (since < 0.09f) max(peak - 12f * dt, l) else peak - 12f * dt
        fun strong(v: Float) = (1f + 0.11f * (v - top)).coerceIn(0.4f, 1f)
        if (since < 0.09f && peak > was) { force = max(force, strong(peak)); level = max(level, peak) }
        var lo = l; for (v in past) lo = min(lo, v)
        // a weak stroke is one as soon as it grows no more: until then it may still be the beginning of a strong one
        val small = l - lo > 7f && l > top - 8.5f && l <= before && since > 0.3f; before = l
        if (!silent && share > -5f && (small || l - lo > 3.5f && l > top - 5f && (since > 0.3f || since > 0.12f && l > was + 1f))) { hits++; last = t; peak = l; level = l; force = strong(l); at = t - LATE_S }
        val b = if (silent) 0f else real * ((l - top + 15f) / 14f).coerceIn(0f, 1f); body += (b - body) * min(1f, dt / (if (b > body) 0.03f else 0.24f))
    }
    val now: BassNow get() = BassNow(hits, at, force, body, level, curve)
    private companion object { const val BLOCK = 128
        /** From the first moment of a stroke until it is known, measured. */
        const val LATE_S = 0.02f }
}
