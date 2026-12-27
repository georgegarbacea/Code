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
            ring[at] = s; at = (at + 1) % N; fresh++
        }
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
