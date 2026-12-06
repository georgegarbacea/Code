package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

const val NUM_BANDS = 32

/** Result of the analysis of one audio hop – shared by the LED effects and the moving heads. */
class AudioFeatures(
    val t: Float = 0f,
    val level: Float = 0f,
    val bass: Float = 0f,
    val sub: Float = 0f,
    val mid: Float = 0f,
    val high: Float = 0f,
    val bands: FloatArray = FloatArray(NUM_BANDS),
    val peaks: FloatArray = FloatArray(NUM_BANDS),
    val waveform: FloatArray = FloatArray(64),
    val onset: Float = 0f,
    val bpm: Float = 0f,
    val bpmConfidence: Float = 0f,
    val beatPhase: Float = 0f,
    val beatCount: Int = 0,
    val kickCount: Int = 0,
    val dropCount: Int = 0,
    val energy: Float = 0f,
    val energyLong: Float = 0f,
    val buildup: Float = 0f,
    val breakdown: Boolean = false,
    val silent: Boolean = true,
    val silenceS: Float = 0f,
    val rmsDb: Float = -100f,
    val gateDb: Float = -64f,          // level the room must pass to count as music (room noise + margin)
    val learning: Boolean = false,     // measuring the room's own noise right now
)

/** In-place radix-2 FFT. */
class Fft(val n: Int) {
    private val cosT = FloatArray(n / 2) { cos(2.0 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2.0 * PI * it / n).toFloat() }
    private val rev = IntArray(n)

    init {
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) rev[i] = Integer.reverse(i) ushr (32 - bits)
    }

    fun transform(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var i = 0
            while (i < n) {
                var k = 0
                for (j in i until i + half) {
                    val c = cosT[k]; val s = sinT[k]
                    val tr = re[j + half] * c + im[j + half] * s
                    val ti = -re[j + half] * s + im[j + half] * c
                    re[j + half] = re[j] - tr; im[j + half] = im[j] - ti
                    re[j] += tr; im[j] += ti
                    k += step
                }
                i += size
            }
            size *= 2
        }
    }
}

/**
 * Real-time music analysis (port of the Windows analyser): windowed FFT, 32 log bands with adaptive
 * noise floor and automatic gain, spectral-flux onsets, tempo by autocorrelation, beat phase tracking,
 * kick, build-up / breakdown and bass-drop detection, silence detection.  Audio is processed in memory
 * only; nothing is stored.
 */
class AudioAnalyzer(sampleRate: Int = 44100, val hop: Int = 512, val nfft: Int = 2048) {
    var sensitivity = 1f
    var noiseGateDb = -64f
    val sr = sampleRate
    val frameRate = sr.toFloat() / hop
    private val fft = Fft(nfft)
    private val buf = FloatArray(nfft)
    private val win = FloatArray(nfft) { (0.5 - 0.5 * cos(2.0 * PI * it / nfft)).toFloat() }
    private val re = FloatArray(nfft)
    private val im = FloatArray(nfft)
    private val mag = FloatArray(nfft / 2 + 1)
    private val prevLog = FloatArray(nfft / 2 + 1)
    private val bandLo = IntArray(NUM_BANDS)
    private val bandHi = IntArray(NUM_BANDS)
    private val tilt = FloatArray(NUM_BANDS)
    private val centres = FloatArray(NUM_BANDS)
    private val floorDb = FloatArray(NUM_BANDS) { -90f }
    private val peakDb = FloatArray(NUM_BANDS) { -40f }
    private var gPeakDb = -30f
    private val bandsS = FloatArray(NUM_BANDS)
    private val bandsPk = FloatArray(NUM_BANDS)
    private var levelRef = 0f            // automatic gain reference: starts at the gate and follows the loudest recent sound
    private var levelS = 0f
    private val envN = (frameRate * 8).toInt()
    private val env = FloatArray(envN)
    private var envPos = 0
    private val histN = frameRate.toInt()
    private val fluxHist = FloatArray(histN)
    private val bfluxHist = FloatArray(histN)
    private var histPos = 0
    private val longN = (frameRate * 6).toInt()
    private val highHist = FloatArray(longN)
    private val onsetHist = FloatArray(longN)
    private var longPos = 0
    private var frame = 0
    private var bpm = 0f
    private var bpmConf = 0f
    private val bpmHist = FloatArray(181)
    private var lastTempo = 0
    private var period = 0f
    private var nextBeat = 0f
    private var lastBeat = 0f
    private var lastAlign = -100000
    private var beatCount = 0
    private var kickCount = 0
    private var lastKick = -1000
    private var dropCount = 0
    private var lastDrop = -100000
    private var energy = 0f
    private var energyLong = 0f
    private var subShort = 0f
    private var subLongDb = -100f
    private var lowBass = 0
    private var silentFrames = 1_000_000
    private var gateEnvDb = -200f
    // ---- the room's own noise (fan, fireplace, people, the street): learned, so it never passes for music
    /** Room noise in dBFS; NaN = unknown, measured during the first seconds. Saved between shows. */
    var ambientDb = Float.NaN
    /** false for the phone's own sound: there silence is real digital silence and nothing must be learned. */
    var adaptive = true
    private var pow300 = -1f
    private var learnLeft = 0
    private var learnAsked = false          // true: the user said the music is off; false: automatic first measure
    private val learnVals = ArrayList<Float>()
    /** Measure the room for 3 s (call with the music off): its noise becomes the new silence level. */
    fun learnSilence() { learnVals.clear(); learnLeft = (frameRate * 3).toInt(); learnAsked = true; pow300 = -1f }
    private val bassBins: Int
    private val resid = FloatArray(hop)
    private var residN = 0
    @Volatile var features = AudioFeatures(); private set

    init {
        val lo = 30.0; val hi = min(16000.0, sr / 2.0 - 1)
        for (i in 0 until NUM_BANDS) {
            val f0 = lo * (hi / lo).pow(i.toDouble() / NUM_BANDS)
            val f1 = lo * (hi / lo).pow((i + 1.0) / NUM_BANDS)
            bandLo[i] = (f0 * nfft / sr).toInt().coerceAtLeast(1)
            bandHi[i] = max(bandLo[i] + 1, (f1 * nfft / sr).toInt())
            centres[i] = sqrt(f0 * f1).toFloat()
            tilt[i] = (3.0 * ln(centres[i] / 1000.0) / ln(2.0)).toFloat()
        }
        bassBins = (160.0 * nfft / sr).toInt()
    }

    private fun avg(a: FloatArray, lo: Float, hi: Float): Float {
        var s = 0f; var n = 0
        for (i in 0 until NUM_BANDS) if (centres[i] >= lo && centres[i] < hi) { s += a[i]; n++ }
        return if (n > 0) s / n else 0f
    }

    /** Feed mono samples (-1..1); they are consumed in hops. Returns the latest features. */
    fun process(samples: FloatArray, count: Int = samples.size): AudioFeatures {
        var pos = 0
        while (pos < count) {
            val take = min(hop - residN, count - pos)
            System.arraycopy(samples, pos, resid, residN, take)
            residN += take; pos += take
            if (residN == hop) { hop(resid); residN = 0 }
        }
        return features
    }

    private fun hop(chunk: FloatArray) {
        frame++
        val fr = frameRate
        System.arraycopy(buf, hop, buf, 0, nfft - hop)
        System.arraycopy(chunk, 0, buf, nfft - hop, hop)
        var sum = 0f
        for (v in chunk) sum += v * v
        val rms = sqrt(sum / hop + 1e-12f)
        val rmsDb = 20f * log10(rms + 1e-9f)
        // room level averaged over 300 ms – steady for noise and for music alike
        pow300 = if (pow300 < 0f) rms * rms else pow300 + (rms * rms - pow300) / (0.3f * fr)
        val lvl = 10f * log10(pow300 + 1e-14f)
        if (adaptive) when {
            // the 300 ms average restarts with the measure; its first moments are skipped
            learnLeft > 0 -> { if (learnLeft < fr * 2.7f) learnVals.add(lvl); learnLeft--
                if (learnLeft == 0 && learnVals.isNotEmpty()) {
                    learnVals.sort()
                    // asked with the music off: the loud end of the noise; automatic: the quiet end, in case music was playing
                    val q = if (learnAsked) 0.9f else 0.05f
                    ambientDb = learnVals[(learnVals.size * q).toInt().coerceAtMost(learnVals.size - 1)]
                } }
            ambientDb.isNaN() -> { learnSilence(); learnAsked = false }       // first start ever: measure the room
            lvl < ambientDb -> ambientDb += (lvl - ambientDb) / fr              // quieter than we thought: follow within ~1 s
            lvl < ambientDb + 10f -> ambientDb += 3f / 60f / fr                 // slow drift of the noise: 3 dB per minute
            // clearly louder than the room (music, a party) never moves the noise level
        }
        if (!ambientDb.isNaN()) ambientDb = ambientDb.coerceIn(-100f, -20f)
        // "Sensitivity" moves both limits: turned up, quieter music still counts as music
        val sensDb = 20f * log10(sensitivity.coerceIn(0.1f, 10f))
        val gateDb = if (!adaptive || ambientDb.isNaN() || learnLeft > 0) noiseGateDb - sensDb
            else max(noiseGateDb - sensDb, ambientDb + (8f - sensDb).coerceIn(3f, 14f))
        // Judge silence on the recent peaks, not on each 12 ms slice: between two kicks music easily drops
        // 15–25 dB, and a per-slice gate would cut quiet music to pieces.  The envelope falls 43 dB/s.
        gateEnvDb = max(rmsDb, gateEnvDb - 0.5f)
        val gated = gateEnvDb < gateDb || (learnLeft > 0 && learnAsked)     // learning on request: the room is silent by definition
        silentFrames = if (gated) silentFrames + 1 else 0

        if (rms > levelRef) levelRef += (rms - levelRef) * 0.25f else levelRef *= 0.9995f
        levelRef = max(levelRef, 10f.pow(gateDb / 20f) * 4f)
        val level = if (gated) 0f else min(1f, rms / levelRef * 0.9f * sensitivity)
        levelS += (level - levelS) * (if (level > levelS) 0.5f else 0.12f)

        for (i in 0 until nfft) { re[i] = buf[i] * win[i]; im[i] = 0f }
        fft.transform(re, im)
        for (i in 0..nfft / 2) mag[i] = sqrt(re[i] * re[i] + im[i] * im[i])

        var gmax = -200f
        var floorMean = 0f
        val db = FloatArray(NUM_BANDS)
        var subPow = 0f; var subN = 0
        for (b in 0 until NUM_BANDS) {
            var p = 0f
            for (k in bandLo[b] until bandHi[b]) p += mag[k] * mag[k]
            p /= (bandHi[b] - bandLo[b]) * (nfft * 0.5f)
            if (centres[b] < 60f) { subPow += p; subN++ }
            db[b] = 10f * log10(p + 1e-14f) + tilt[b]
            floorDb[b] = if (db[b] < floorDb[b]) db[b] * 0.3f + floorDb[b] * 0.7f else floorDb[b] + 0.01f
            floorDb[b] = max(floorDb[b], -110f)
            peakDb[b] = if (db[b] > peakDb[b]) db[b] else peakDb[b] - 0.04f
            peakDb[b] = max(peakDb[b], floorDb[b] + 24f)
            gmax = max(gmax, db[b]); floorMean += floorDb[b]
        }
        floorMean /= NUM_BANDS
        gPeakDb = if (gmax > gPeakDb) gmax else gPeakDb - 0.04f
        gPeakDb = max(gPeakDb, floorMean + 30f)
        for (b in 0 until NUM_BANDS) {
            val nb = (db[b] - floorDb[b] - 4f) / max(6f, peakDb[b] - floorDb[b] - 4f)
            val ng = (db[b] - (gPeakDb - 45f)) / 45f
            val norm = if (gated) 0f else ((0.45f * nb + 0.55f * ng) * sensitivity).coerceIn(0f, 1f)
            bandsS[b] += (norm - bandsS[b]) * (if (norm > bandsS[b]) 0.6f else 0.18f)
            bandsPk[b] = max(bandsS[b], bandsPk[b] - 0.012f)
        }
        val bass = avg(bandsS, 30f, 150f)
        val sub = avg(bandsS, 30f, 60f)
        val mid = avg(bandsS, 500f, 2000f)
        val highMid = avg(bandsS, 2000f, 5000f)
        val high = avg(bandsS, 5000f, 17000f)

        var flux = 0f; var bflux = 0f
        for (i in 0..nfft / 2) {
            val lg = ln(1f + mag[i] * 10f)
            val d = lg - prevLog[i]
            prevLog[i] = lg
            if (d > 0) { flux += d; if (i in 1 until bassBins) bflux += d }
        }
        flux /= (nfft / 2 + 1); bflux /= max(1, bassBins - 1)
        if (gated) { flux = 0f; bflux = 0f }
        fluxHist[histPos] = flux; bfluxHist[histPos] = bflux
        histPos = (histPos + 1) % histN
        val fMean = fluxHist.average().toFloat() + 1e-6f
        val fStd = std(fluxHist, fMean) + 1e-6f
        val bMean = bfluxHist.average().toFloat()
        val bStd = std(bfluxHist, bMean) + 1e-6f
        val onset = ((flux - fMean) / (3f * fStd)).coerceIn(0f, 1f)
        env[envPos] = max(0f, flux - fMean * 0.9f) + 0.6f * max(0f, bflux - bMean)
        envPos = (envPos + 1) % envN
        highHist[longPos] = 0.5f * high + 0.5f * highMid
        onsetHist[longPos] = if (onset > 0.5f) 1f else 0f
        longPos = (longPos + 1) % longN

        if (!gated && bflux > bMean + 1.6f * bStd && bflux > 1e-4f && frame - lastKick > 0.22f * fr && bass > 0.25f) {
            kickCount++; lastKick = frame
        }
        if (frame - lastTempo >= fr * 0.5f) { lastTempo = frame; estimateTempo() }
        trackBeats()

        val eIn = 0.6f * levelS + 0.4f * bass
        energy += (eIn - energy) / fr
        energyLong += (eIn - energyLong) / (fr * 10f)

        // sub-bass in absolute power: disappears in breakdowns / build-ups, returns on the drop
        val sp = if (subN > 0) subPow / subN else 0f
        val subDb = 10f * log10(sp + 1e-14f)
        subShort += (sp - subShort) / (fr * 0.25f)
        val sdb = 10f * log10(subShort + 1e-14f)
        subLongDb = if (subDb > subLongDb) subDb else subLongDb - 1f / fr
        subLongDb = max(subLongDb, -100f)
        var subFloor = 0f; var n2 = 0
        for (b in 0 until NUM_BANDS) if (centres[b] < 60f) { subFloor += floorDb[b]; n2++ }
        val hasRef = subLongDb > (if (n2 > 0) subFloor / n2 else -90f) + 15f
        val lowSub = !gated && hasRef && sdb < subLongDb - 12f
        if (lowSub) lowBass++
        else if (sdb > subLongDb - 8f) {
            if (lowBass > fr * 2f && frame - lastDrop > fr * 8f) { dropCount++; lastDrop = frame }
            lowBass = 0
        }
        val breakdown = lowSub && lowBass > fr
        val third = longN / 3
        var hNew = 0f; var hOld = 0f; var dens = 0f
        val recent = (fr * 2).toInt()
        for (k in 0 until longN) {
            val idx = (longPos + k) % longN          // oldest → newest
            if (k < third) hOld += highHist[idx]
            if (k >= longN - third) hNew += highHist[idx]
            if (k >= longN - recent) dens += onsetHist[idx]
        }
        var buildup = ((hNew - hOld) / third * 4f + dens / recent * 1.5f - sub * 0.8f).coerceIn(0f, 1f)
        if (breakdown) buildup = max(buildup, min(1f, lowBass / (fr * 8f)))

        val silent = silentFrames > fr * 0.4f
        val wf = FloatArray(64)
        var pk = 1e-6f
        for (i in 0 until 64) { wf[i] = buf[nfft - 512 + i * 8]; pk = max(pk, abs(wf[i])) }
        val div = max(pk, levelRef * 2.5f)
        for (i in 0 until 64) wf[i] /= div
        val phase = if (period > 0) ((frame - lastBeat) / period).coerceIn(0f, 1f) else 0f
        features = AudioFeatures(
            t = frame / fr, level = levelS, bass = bass, sub = sub, mid = mid, high = high,
            bands = bandsS.copyOf(), peaks = bandsPk.copyOf(), waveform = wf, onset = onset, bpm = bpm,
            bpmConfidence = bpmConf, beatPhase = phase, beatCount = beatCount, kickCount = kickCount,
            dropCount = dropCount, energy = energy.coerceIn(0f, 1f), energyLong = energyLong.coerceIn(0f, 1f),
            buildup = buildup, breakdown = breakdown, silent = silent,
            silenceS = if (silent) silentFrames / fr else 0f, rmsDb = rmsDb, gateDb = gateDb, learning = learnLeft > 0 && learnAsked,
        )
    }

    private fun std(a: FloatArray, mean: Float): Float {
        var s = 0f
        for (v in a) s += (v - mean) * (v - mean)
        return sqrt(s / a.size)
    }

    /** Envelope sample [k] frames ago (0 = newest). */
    private fun envAt(k: Int): Float = env[((envPos - 1 - k) % envN + envN) % envN]

    private fun acAt(lag: Float, mean: Float): Float {
        // linear interpolation between integer lags
        val l0 = floor(lag).toInt(); val w = lag - l0
        return ac(l0, mean) * (1 - w) + ac(l0 + 1, mean) * w
    }

    private val acCache = HashMap<Int, Float>()
    private fun ac(lag: Int, mean: Float): Float = acCache.getOrPut(lag) {
        if (lag >= envN) return@getOrPut 0f
        var s = 0f
        for (k in 0 until envN - lag) s += (envAt(k) - mean) * (envAt(k + lag) - mean)
        s
    }

    private fun estimateTempo() {
        var mx = 0f; var mean = 0f
        for (v in env) { mx = max(mx, v); mean += v }
        mean /= envN
        if (mx <= 1e-6f || silentFrames > frameRate) { bpmConf *= 0.9f; return }
        acCache.clear()
        val ac0 = ac(0, mean)
        if (ac0 <= 0f) return
        var best = 0; var bestScore = -1f; var bestVal = 0f
        for (i in 0..180) {
            val b = 60f + i
            val lag = frameRate * 60f / b
            val v = acAt(lag, mean) / ac0
            val v2 = if (lag * 2 < envN - 1) acAt(lag * 2, mean) / ac0 else 0f
            val vh = acAt(lag / 2, mean) / ac0
            val prior = exp(-0.5 * ((ln(b / 122.0) / ln(2.0)) / 0.9).pow(2.0)).toFloat()
            val score = (v + 0.5f * v2 + 0.25f * vh) * prior
            if (score > bestScore) { bestScore = score; best = i; bestVal = v }
        }
        val conf = max(0f, bestVal)
        for (i in 0..180) {
            bpmHist[i] *= 0.92f
            if (conf > 0.05f) { val d = (i - best) / 1.5f; bpmHist[i] += exp(-0.5f * d * d) * conf }
        }
        var hb = 0
        for (i in 1..180) if (bpmHist[i] > bpmHist[hb]) hb = i
        if (bpmHist[hb] > 0.15f) {
            var d = 0f
            if (hb in 1..179) {
                val y0 = bpmHist[hb - 1]; val y1 = bpmHist[hb]; val y2 = bpmHist[hb + 1]
                d = ((y0 - y2) / (2f * (y0 - 2f * y1 + y2) + 1e-9f)).coerceIn(-0.5f, 0.5f)
            }
            val nb = 60f + hb + d
            bpm = if (bpm == 0f) nb else bpm + (nb - bpm) * 0.5f
            period = frameRate * 60f / bpm
        }
        bpmConf = (conf * 1.6f).coerceIn(0f, 1f)
    }

    private fun alignPhase() {
        val p = period
        val k = min(8, ((envN - 1) / max(1f, p)).toInt())
        if (k < 2) return
        var bestPhi = 0; var best = -1f
        for (phi in 0 until p.toInt()) {
            var s = 0f; var w = 1f
            for (j in 0 until k) { s += envAt((phi + j * p).toInt().coerceIn(0, envN - 1)) * w; w *= 0.85f }
            if (s > best) { best = s; bestPhi = phi }
        }
        if (best <= 0f) return
        val lastEst = frame - bestPhi
        val nb = lastEst + p * kotlin.math.ceil((frame - lastEst + 1e-6f) / p)
        if (nextBeat <= 0f) { nextBeat = nb; return }
        var delta = nb - nextBeat
        delta = ((delta + p / 2f) % p + p) % p - p / 2f
        nextBeat += 0.5f * delta
    }

    private fun trackBeats() {
        if (period <= 0f) return
        if (frame - lastAlign >= frameRate * 0.25f) { lastAlign = frame; alignPhase() }
        if (nextBeat <= 0f) nextBeat = frame + period
        while (frame >= nextBeat) {
            if (silentFrames < frameRate * 0.4f) beatCount++
            lastBeat = nextBeat
            nextBeat += period
        }
    }
}

/** Built-in demo track (procedural house, 124 BPM) for testing without music or microphone. */
class DemoSynth(val sr: Int = 44100) {
    private var n = 0L
    private val rnd = java.util.Random(7)
    private var prevNoise = 0f
    private val bassNotes = floatArrayOf(55f, 43.65f, 65.41f, 49f)

    companion object {
        const val BPM = 124f
        const val SPB = 60f / BPM
        const val BAR = SPB * 4
        const val SONG_BARS = 72
        const val LOOP_S = SONG_BARS * BAR + 6f
        /** Section name at time [t] seconds. */
        fun section(t: Float): String {
            val bar = (t % LOOP_S) / BAR
            return when {
                bar < 8 -> "intro"; bar < 16 -> "groove"; bar < 24 -> "build"; bar < 40 -> "drop"
                bar < 48 -> "breakdown"; bar < 52 -> "build"; bar < 68 -> "drop"; bar < 72 -> "outro"
                else -> "silence"
            }
        }
    }

    fun render(out: FloatArray, count: Int = out.size) {
        for (i in 0 until count) {
            val t = (n++).toFloat() / sr
            val tt = t % LOOP_S
            val beat = tt / SPB
            val bar = beat / 4f
            val sec = section(t)
            val drop = sec == "drop"; val groove = sec == "groove"; val build = sec == "build"
            val kickOn = drop || groove || sec == "outro"
            val tb = (beat % 1f) * SPB
            val noise = rnd.nextGaussian().toFloat()
            val hp = noise - prevNoise
            prevNoise = noise
            var s = 0f
            if (kickOn) s += sin(2f * PI.toFloat() * (45f * tb + 3f * (1f - exp(-30f * tb)))) * exp(-tb * 8f) * 0.9f
            if ((beat.toInt() % 2 == 1) && (drop || groove)) s += noise * exp(-tb * 22f) * 0.25f
            val t8 = ((beat * 2) % 1f) * SPB / 2
            if (sec != "silence" && sec != "outro" && ((beat * 2).toInt() % 2 == 1)) s += hp * exp(-t8 * 70f) * 0.12f
            if (drop) s += hp * exp(-((beat * 4) % 1f) * SPB / 4 * 120f) * 0.05f
            val frac = beat % 1f
            if (frac > 0.5f && frac < 0.95f && (drop || groove)) {
                val f = bassNotes[bar.toInt() % 4]
                var b = 0f
                for (h in 1..4) b += sin(2f * PI.toFloat() * f * h * t) / h
                s += b * 0.35f * exp(-(frac - 0.5f) * 3f)
            }
            val padLvl = if (sec == "breakdown" || sec == "intro") 0.18f else if (drop) 0.08f else 0.05f
            s += (sin(2f * PI.toFloat() * 220f * t) + sin(2f * PI.toFloat() * 261.63f * t) + sin(2f * PI.toFloat() * 329.63f * t)) / 3f * padLvl
            if (build) {
                val prog = (if (bar < 30) (bar - 16f) / 8f else (bar - 48f) / 4f).coerceIn(0f, 1f)
                val rate = 2f + floor(prog * 4f) * 2f
                val tr = ((beat * rate) % 1f) * SPB / rate
                s += noise * exp(-tr * 40f) * (0.08f + 0.25f * prog) + hp * prog * prog * 0.12f
            }
            out[i] = if (sec == "silence") 0f else tanh(s * 1.2f) * 0.6f
        }
    }
}
