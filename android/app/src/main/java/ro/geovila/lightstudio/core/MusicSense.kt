package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/** What the analyser measures besides [AudioFeatures]: absolute levels of eight bands and the shape of the spectrum, once per audio hop. */
class SoundDetail(
    val bandDb: FloatArray,           // the eight bands of [MusicSense.BANDS_HZ], dBFS
    val peakDb: Float, val crestDb: Float,          // peak of this hop, and how far it stands above its mean level
    val centroidHz: Float, val rolloffHz: Float, val flux: Float,
    val clipped: Boolean, val costUs: Float,
    val dozen: FloatArray? = null,    // the twelve parts of [SoundField], dBFS, heard with as little delay as they allow
)

/** Values that stay between two moving percentiles of their own past: 0 = as low as it gets in this music, 1 = as high. */
class Percentiles(private val low: Float, private val high: Float, private val speed: Float, private val span: Float) {
    var lo = Float.NaN; private set
    var hi = Float.NaN; private set
    fun reset() { lo = Float.NaN; hi = Float.NaN }
    /** [rate] units a second are what the two marks can move at most. */
    fun feed(x: Float, dt: Float, eager: Float = 1f) {
        if (lo.isNaN()) { lo = x - span * 0.6f; hi = x + span * 0.4f; return }
        val r = speed * dt * eager
        lo += r * (if (x < lo) low - 1f else low); hi += r * (if (x < hi) high - 1f else high)
        if (hi - lo < span) { val m = (hi + lo) / 2; lo = m - span / 2; hi = m + span / 2 }
    }
    fun of(x: Float) = if (lo.isNaN()) 0f else ((x - lo) / (hi - lo)).coerceIn(0f, 1f)
}

/**
 * How strong the music is, on a scale of 0..100 that belongs to this song and this room and not to the volume knob: every
 * band is measured against its own quiet and loud moments, and what drives people – drums, bass that hits, fullness – counts
 * for more than loudness.  A ballad turned up stays a ballad.
 */
class MusicSense {
    /** The eight bands against their own past, 0..1. */
    val band = FloatArray(BANDS); private val marks = Array(BANDS) { Percentiles(0.10f, 0.95f, 7f, 14f) }
    private val loud = Percentiles(0.12f, 0.92f, 1.6f, 7f)
    var energy = 0f; private set                     // 0..100, follows the music within a beat or two
    val level: Int get() = (energy / 10f).toInt().coerceIn(0, 9) + 1
    /** 0..1: how loud and full this moment is within the song. */
    var body = 0f; private set
    /** How full the low end has been for the last two seconds: how wide things go, whatever their speed. */
    var width = 0f; private set
    var bassNow = 0f; private set; var bassHit = 0f; private set          // strength of the low end, and of its jumps
    var midNow = 0f; private set; var highNow = 0f; private set
    /** Drum strokes per beat over the last seconds. */
    var percussion = 0f; private set
    var bright = 0f; private set          // spectral centroid, 0 dull .. 1 brilliant
    /** Is there a drum that carries the beat? */
    var pulse = 0f; private set
    /** How much the sound of this second differs from that of the last eight. */
    var novelty = 0f; private set
    /** How much the bars of this song are like the ones before: 1 = a loop. */
    var repetition = 0f; private set
    val dynamicDb: Float get() = if (loud.lo.isNaN()) 0f else loud.hi - loud.lo
    var clipping = 0f; private set
    /** > 0: growing, < 0: calming down (two seconds against eight), and the same over half a minute. */
    var slope = 0f; private set; var slopeLong = 0f; private set
    var seconds = 0f; private set          // of music since the last silence
    /** Is there anything below 120 Hz?  Without it a "stroke of the drum" is only a note that was struck. */
    var real = false; private set
    /** A stroke of the drum, in this very step: struck, and with something below 120 Hz in it.  The low end of a stroke is measured a moment after its click. */
    var stroke = false; private set
    /** Strokes so far. */
    var strokes = 0; private set
    private var clickAge = 9f; private var longHi = Float.NaN; private var longDb = Float.NaN
    var lowShare = -30f; private set
    /** 0..1: the weight of the bass now, against the strongest this song has shown: the drum of a verse may click as hard as that of the drop, but there is little under it. */
    var boom = 0f; private set
    /** The bass has just come with all its weight, in this very step: far more of it than in the seconds before. */
    var surge = false; private set
    /** The surge [LASTING_S] ago was the beginning of a strong part and not only a gap before it, in this very step. */
    var arrival = false; private set
    /** How little weight the bass had in the seconds before the surge, 0..1. */
    var rose = 0f; private set
    private val boomWas = FloatArray(28); private var boomSum = 0f; private var boomFor = -1f
    private var boomSure = 0f; private var boomRest = 0f
    private var boomPow = 0f; private var boomTop = -120f; private val boomPast = FloatArray(28); private var boomN = 0; private var boomTick = 0f; private var surgeAt = -99f
    private var full = 0f; private var fastDb = Float.NaN; private var slowDb = Float.NaN; private var fastHi = Float.NaN; private var slowHi = Float.NaN
    /** 0..1: the sound is climbing – louder, brighter, fuller than in the seconds before: the one honest sign of a drop to come. */
    var climb = 0f; private set
    /** Nobody knows in the first minute how big a song will get: something is kept until it has shown it, or has let go. */
    private var open = 0f
    fun release() { open = 1f }
    /** The most of it in the last few seconds. */
    var climbed = 0f; private set

    /** The lowest octave of the last half second, and how far it stands above the ten seconds before and above anything in the last half minute, dB. */
    private var subPow = 0f; private var subDb = -120f; private val subs = FloatArray(60); private var subN = 0; private var subTick = 0
    var subJump = 0f; private set; var subNew = 0f; private set
    /** So long the tempo has stood where it is: a song that still gets faster is still on its way. */
    var tempoFor = 0f; private set
    /**
     * 0..1: this is music to dance to, and it has shown it: a drum with weight that comes back exactly, at a quick count.
     * Every song begins at nothing and has to earn it within some seconds.  A pause of the drum does not take it away; a drum
     * that plays along freely, as under a singer, does.
     */
    var drive = 0f; private set
    /**
     * 0..1: how strongly the rhythm drives in these two or three seconds: 0 = a voice, a piano, a quiet drum; 1 = the full drum
     * of a club.  No kind of song is guessed for it, and it goes up and down with the verses and choruses of the same one.
     */
    var force = 0f; private set
    /**
     * 0..1: how far a crescendo has got, while it is still going on.  It is not simply "louder": a noise or a roll fills the gaps
     * between the cymbals, or the low drum is taken away and everything else stays – both say that something great is coming.
     * A pause of the song, where the rest goes as well, is none.
     */
    var rise = 0f; private set
    /** The strongest rhythm of the last half minute: what a crescendo leads back to. */
    var crest = 0f; private set
    private val gaps = FloatArray(30); private var gapN = 0; private var hiPow = 0f; private var floorFast = -60f; private var floorSlow = -60f; private val floors = FloatArray(15); private var floorN = 0; private var floorTick = 0f
    private var lowLong = -20f
    private var upFast = 0f; private var upSlow = 0f; private var riseFor = 0f
    /** A crescendo by ear, see [rise]. */
    private fun swellUp(dt: Float, x: SoundDetail) {
        val hi = Math.pow(10.0, x.bandDb[6] / 10.0).toFloat() + Math.pow(10.0, x.bandDb[7] / 10.0).toFloat(); hiPow += (hi - hiPow) * min(1f, dt / 0.02f)
        gaps[gapN++ % gaps.size] = 10f * log10(hiPow + 1e-9f); var low = 99f; for (i in 0 until min(gapN, gaps.size)) low = min(low, gaps[i])
        var up = 0f; for (b in 3 until BANDS) up += Math.pow(10.0, x.bandDb[b] / 10.0).toFloat(); val upDb = 10f * log10(up + 1e-9f)
        if (seconds < 1.5f) { floorFast = low; floorSlow = low; upFast = upDb; upSlow = upDb; floors.fill(low); return }
        floorFast += (low - floorFast) * min(1f, dt / 0.4f); floorTick += dt; if (floorTick >= 0.1f) { floorTick = 0f; floors[floorN++ % floors.size] = floorFast }
        // what is only a cymbal, a word or a clap is gone after a second: it has to stay
        val stays = floors.min() - floorSlow; floorSlow += (floorFast - floorSlow) * min(1f, dt / (if (rise > 0.1f && floorFast > floorSlow) 24f else 9f))
        upFast += (upDb - upFast) * min(1f, dt / 0.8f); upSlow += (upDb - upSlow) * min(1f, dt / 8f)
        crest = max(force, crest - dt / 45f)
        val noise = smoothstep(2.5f, 6f, stays); val gone = smoothstep(0.6f, 0.25f, force / max(0.05f, crest)) * smoothstep(0.4f, 0.7f, crest) * smoothstep(-5f, -2f, upFast - upSlow) * smoothstep(-6f, -2f, floorFast - floorSlow)
        val want = (0.65f * noise + gone * (0.1f + 0.7f * noise) + 0.25f * smoothstep(0.15f, 0.5f, climb)).coerceAtMost(1f) * smoothstep(6f, 10f, seconds)
        if (want > 0.25f) { riseFor += dt; rise += (want * 1.15f - rise).coerceAtLeast(0f) * min(1f, dt / 6f) } else { riseFor = max(0f, riseFor - 3f * dt) }
        if (want < rise * 0.45f) rise += (want - rise) * min(1f, dt / 1.2f)
        rise = rise.coerceIn(0f, 1f)
    }
    /** How far the bass stands above the voices and the instruments, in dB. */
    var heavy = 0f; private set
    private var lowTop = -120f; private var midDb = -120f
    private var tempoAt = 0f
    /** How much of the last seconds was a hole, far below the sound around it: words have them, a song that is playing does not. */
    private var holes = 0f; private var around = -120f

    private val hist = FloatArray(1200); private val bassH = FloatArray(1200); private var n = 0; private var tick = 0f
    private val sums = FloatArray(WINDOWS.size)
    private val short = FloatArray(BANDS); private val long = FloatArray(BANDS)
    private var kicks = -1; private var snares = -1; private var hats = -1; private var dens = 0f; private var sinceKick = 9f; private var lowSlow = 0f
    private val bars = Array(64) { FloatArray(BANDS + 1) }; private var barN = 0; private var barBeat = 0; private val barSum = FloatArray(BANDS + 1); private var barC = 0
    private var raw = 0f; private var trust = 1f; private var faith = 1f

    fun reset() { rise = 0f; crest = 0f; lowLong = -20f; gapN = 0; riseFor = 0f; marks.forEach { it.reset() }; boomPow = 0f; boomTop -= 2f; boomN = 0; surgeAt = -99f; boomFor = -1f; loud.reset(); subPow = 0f; subN = 0; subJump = 0f; subNew = 0f; tempoFor = 0f; drive = 0f; force = 0f; doubt = 0f; steadyK = 0f; often = 2f; listened = 0f; voice = 0f; voiceMark.reset(); word = 0f; wordTop = -40f; wordLong = 0f; holes = 0f; around = -120f; energy = 0f; raw = 0f; n = 0; sums.fill(0f); hist.fill(0f); bassH.fill(0f); short.fill(0f); long.fill(0f); dens = 0f; seconds = 0f; barN = 0; repetition = 0f; novelty = 0f; slope = 0f; slopeLong = 0f; pulse = 0f; climb = 0f; climbed = 0f; fastDb = Float.NaN; fastHi = Float.NaN; lowShare = -30f; clickAge = 9f; stroke = false; open = 0f; trust = 1f }

    /** Mean energy (0..100) of the last [WINDOWS] [w]. */
    fun mean(w: Int): Float = if (n == 0) 0f else sums[w] / min(n, WINDOWS[w] / 50)

    fun step(dt: Float, a: AudioFeatures, part: SongPart) {
        stroke = false; surge = false; arrival = false
        if (a.silent) {
            clickAge = 9f
            // two seconds are a pause of the song, ten are the end of it: the marks of the next one start afresh
            rise *= exp(-dt * 2f); force *= exp(-dt * 2f); width *= exp(-dt * 2f); voice *= exp(-dt * 2f); word *= exp(-dt * 4f); energy *= exp(-dt * 2.2f); raw = energy / 100f; pulse *= exp(-dt * 2f); percussion *= exp(-dt); bassNow *= exp(-dt * 5f); boom *= exp(-dt * 4f); bassHit = 0f; midNow *= exp(-dt * 5f); highNow *= exp(-dt * 5f); body *= exp(-dt * 2f); slope = 0f
            if (a.silenceS > 8f && seconds > 0f) reset()
            store(dt); return
        }
        seconds += dt
        val x = a.x
        for (b in 0 until BANDS) {
            // what the phone's microphone hardly hears (the lowest octave) is measured against its own range, too
            val v = if (x != null) { marks[b].feed(x.bandDb[b], dt, if (seconds < 6f) 3f else 1f); marks[b].of(x.bandDb[b]) } else { var s = 0f; for (i in LO[b] until HI[b]) s += a.bands[i]; s / (HI[b] - LO[b]) }
            band[b] += (v - band[b]) * min(1f, dt * (if (v > band[b]) 40f else 14f))
        }
        around = if (a.rmsDb > around) a.rmsDb else around - 4f * dt; holes += ((if (a.rmsDb < around - 20f) 1f else 0f) - holes) * min(1f, dt / 4f)
        if (a.bpm > 40f && abs(a.bpm / max(1f, tempoAt) - 1f) < 0.015f) tempoFor += dt else { tempoAt = a.bpm; tempoFor = 0f }
        if (x != null) {
            subPow += (Math.pow(10.0, x.bandDb[0] / 10.0).toFloat() - subPow) * min(1f, dt * 2.2f); subDb = 10f * log10(subPow + 1e-12f)
            var top = -120f; for (b in 0 until BANDS) top = max(top, x.bandDb[b]); val l = max(x.bandDb[0], x.bandDb[1]) - top; lowShare = if (l > lowShare) l else lowShare - 9f * dt; real = lowShare > -12f
            var f = 0f; for (b in 0 until BANDS) f += smoothstep(-40f, -16f, x.bandDb[b] - top); full += (f / BANDS - full) * min(1f, dt * 2f)
            val all = a.rmsDb; val hi = max(x.bandDb[6], x.bandDb[7]); if (fastDb.isNaN()) { fastDb = all; slowDb = all; fastHi = hi; slowHi = hi; longHi = hi; longDb = all }
            fastDb += (all - fastDb) * min(1f, dt * 1.3f); slowDb += (all - slowDb) * min(1f, dt / 6f); fastHi += (hi - fastHi) * min(1f, dt * 1.3f); slowHi += (hi - slowHi) * min(1f, dt / 6f); longHi += (hi - longHi) * min(1f, dt / 20f); longDb += (all - longDb) * min(1f, dt / 20f)
        } else { real = max(a.bass, a.sub) > 0.25f || a.bands.all { it == 0f }; lowShare = -4f; full = 0.3f + 0.6f * a.energy }
        weighBass(dt, x, a)
        earn(dt, x, a); sing(dt, x, a)
        // while the drum plays it is a groove that grows, not a climb to a drop
        val up = if (seconds < 6f) 0f else if (x == null) a.buildup else (0.55f * max(smoothstep(1.2f, 5f, fastHi - slowHi), smoothstep(5f, 11f, fastHi - longHi)) + 0.45f * max(smoothstep(0.6f, 3f, fastDb - slowDb), smoothstep(3f, 7f, fastDb - longDb))) * (1f - 0.75f * pulse) * (if (full > 0.12f) 1f else 0.3f)
        climb += (max(up, 0.6f * a.buildup * (if (up > 0.1f) 1f else 0.4f)) - climb) * min(1f, dt * (if (up > climb) 0.9f else 0.35f)); climbed = max(climb, climbed - dt / 7f)
        val low = if (x == null && a.bands.all { it == 0f }) max(a.bass, a.sub) else 0.4f * band[1] + 0.35f * max(band[0], band[1]) + 0.25f * band[2]
        bassHit = (low - lowSlow).coerceIn(0f, 1f); lowSlow += (low - lowSlow) * min(1f, dt * 9f)
        bassNow += (low - bassNow) * min(1f, dt * (if (low > bassNow) 30f else 9f)); midNow = (band[3] + band[4]) / 2f; highNow = (band[6] + band[7]) / 2f
        val db = if (a.loudDb.isNaN()) 20f * log10(0.05f + a.energy) else 0.5f * a.loudDb + 0.5f * a.fullDb
        loud.feed(db, dt, if (seconds < 10f) 2.5f else 1f)
        // before the song has shown its range its strength is guessed from the drums and not from the level
        val known = ((seconds - 6f) / 20f).coerceIn(0f, 1f) * ((loud.hi - loud.lo - 4f) / 4f).coerceIn(0.35f, 1f)
        val b0 = loud.of(db) * known + 0.55f * (1f - known); body += (b0 - body) * min(1f, dt * 3f)

        if (kicks < 0) { kicks = a.kickCount; snares = a.snareCount; hats = a.hatCount }
        clickAge = if (a.kickCount != kicks) 0f else clickAge + dt; stroke = clickAge < 0.09f && real; if (stroke) { clickAge = 9f; strokes++ }; val k = if (stroke) 1 else 0; val s = (a.snareCount - snares).coerceIn(0, 2); val h = (a.hatCount - hats).coerceIn(0, 2); kicks = a.kickCount; snares = a.snareCount; hats = a.hatCount
        dens = dens * exp(-dt / 2.5f) + k + s + 0.5f * h; sinceKick = if (k > 0) 0f else sinceKick + dt
        val spb = if (a.bpm > 40f) 60f / a.bpm else 0.5f; percussion += (dens / 2.5f * spb - percussion) * min(1f, dt * 2f)
        pulse += ((if (sinceKick < 2.2f * spb) 1f else 0f) - pulse) * min(1f, dt * (if (sinceKick < 2.2f * spb) 2f else 1.1f))
        val c = if (x == null) highNow else (ln(max(120f, x.centroidHz) / 200f) / ln(25f)).coerceIn(0f, 1f); bright += (c - bright) * min(1f, dt * 3f)
        clipping = if (x?.clipped == true) 1f else clipping * exp(-dt)

        val perc = smoothstep(0.7f, 5f, percussion / spb); val tempo = smoothstep(68f, 126f, counted(a.bpm, percussion, lowLong)) * (0.5f + 0.5f * smoothstep(1.2f, 3f, percussion / spb))
        val prior = when (part) { SongPart.DROP -> 0.95f; SongPart.CHORUS -> 0.84f; SongPart.BUILD -> 0.45f; SongPart.VERSE -> 0.5f; SongPart.BREAK -> 0.2f; SongPart.INTRO -> 0.15f; SongPart.SILENCE -> 0f }
        // four things, none of them the volume: how loud it is for this song, the drum and its weight, how busy it is, how much of the range is filled
        val weight = smoothstep(-14f, -3f, lowShare); lowLong += (lowShare - lowLong) * min(1f, dt / 6f)
        // applause, voices, a tap that runs: loud and busy, but no beat that anybody could count
        // – unless there are strokes with a real low end under them and the tempo stands: then it is music, however unsure the beat
        val sureBeat = max(smoothstep(0.10f, 0.30f, a.bpmConfidence), smoothstep(0.55f, 0.9f, weight) * smoothstep(0.6f, 0.95f, pulse) * smoothstep(5f, 12f, tempoFor) * (1f - smoothstep(0.08f, 0.2f, holes)))
        trust += (sureBeat - trust) * min(1f, dt / (if (sureBeat > trust) 1.5f else 5f)); val song = 0.34f + 0.36f * trust
        // notes without a drum are quiet music, however full they sound; and a song that has only just begun does not climb, it begins
        val drum = max(pulse, perc)
        val own = 0.28f * body * (0.3f + 0.7f * drum) + 0.32f * pulse * (0.35f + 0.65f * weight) * (0.55f + 0.45f * tempo) * (0.6f + 0.4f * perc) + 0.25f * perc + 0.18f * smoothstep(0.25f, 0.9f, full) * (0.5f + 0.5f * drum) + 0.16f * climb * smoothstep(12f, 45f, seconds)
        // the same strokes drive more when they come back exactly than when somebody plays along with a singer; and what cannot be counted at all, as applause, is no rhythm
        val strokes = if (a.strokes.isNaN()) 30f * pulse * smoothstep(1f, 2.6f, percussion / spb) else a.strokes
        val exact = lerp(1f, lerp(0.7f, 1.1f, smoothstep(0.07f, 0.17f, steadyK)), smoothstep(5f, 9f, seconds)); val u = ((strokes * exact - FORCE_LOW) / (FORCE_FULL - FORCE_LOW)).coerceIn(0f, 1f)
        width += (max(bassNow, boom) - width) * min(1f, dt / 0.7f); faith += (sureBeat - faith) * min(1f, dt / (if (sureBeat > faith) 1f else 3f))
        val f = (0.5f * u + 0.5f * u * u * (3f - 2f * u)) * lerp(0.12f, 1f, smoothstep(0.1f, 0.45f, faith)); force += (f - force) * min(1f, dt / (if (f > force) 0.3f else 0.6f)); if (x != null) swellUp(dt, x)
        val e = (0.85f * own * (0.7f + 0.3f * tempo) + 0.15f * prior * max(pulse, 0.35f)).coerceIn(0f, song + 0.3f * pulse * trust)          // the last third belongs to the drum: a climb without it is still a climb
        open = max(open, max(smoothstep(15f, 120f, seconds), if (part == SongPart.CHORUS && known > 0.6f) 0.65f else 0f)); val held = 0.7f + 0.3f * open
        raw += (min(e, held) - raw) * min(1f, dt * (if (e > raw) 2.6f else 1.3f)); energy = 100f * (1.06f * raw).coerceIn(0f, 1f)

        var d = 0f; for (b in 0 until BANDS) { short[b] += (band[b] - short[b]) * min(1f, dt * 1.4f); long[b] += (band[b] - long[b]) * min(1f, dt / 8f); d += abs(short[b] - long[b]) }
        novelty = (d / BANDS * 3.2f).coerceIn(0f, 1f)
        for (b in 0 until BANDS) barSum[b] += band[b]; barSum[BANDS] += energy / 100f; barC++
        if (a.beatCount / 4 != barBeat) { barBeat = a.beatCount / 4; endBar() }
        store(dt)
    }

    private fun weighBass(dt: Float, x: SoundDetail?, a: AudioFeatures) {
        if (x == null) { boom += (smoothstep(0.3f, 0.85f, max(a.bass, a.sub)) - boom) * min(1f, dt * 4f); return }
        val p = (Math.pow(10.0, x.bandDb[0] / 10.0) + Math.pow(10.0, x.bandDb[1] / 10.0)).toFloat(); boomPow += (p - boomPow) * min(1f, dt * (if (p > boomPow) 4f else 2f))
        val db = 10f * log10(boomPow + 1e-12f); boomTop = max(db, boomTop - 0.06f * dt)
        // nobody knows yet how strong it will get: until it has been weak and strong once, what is above it tells how much of a bass it is
        var o = 0f; for (b in 3 until BANDS) o += Math.pow(10.0, x.bandDb[b] / 10.0).toFloat(); boomRest += (o - boomRest) * min(1f, dt * 2f)
        boomSure = max(boomSure, smoothstep(45f, 120f, seconds)); val guess = 0.3f + 0.45f * smoothstep(-6f, 10f, db - 10f * log10(boomRest + 1e-12f))
        val there = smoothstep(-15f, -6f, lowShare); val w = lerp(guess, smoothstep(-9f, -2.5f, db - boomTop), boomSure) * there
        boom += (w - boom) * min(1f, dt * (if (w > boom) 10f else 2.5f))
        // the seven seconds before the last one: how much was there, on the mean?
        boomTick += dt; if (boomTick >= 0.25f) { boomTick -= 0.25f; boomWas[boomN % 28] = boom; boomPast[boomN++ % 28] = db }
        if (boomFor >= 0f) { boomSum += boom * dt; boomFor += dt; if (boomFor >= LASTING_S) { arrival = rose > 0.55f && boomSum / boomFor > 0.7f; boomFor = -1f } }
        if (boomN < 28 || seconds - surgeAt < 8f || there < 0.5f || db < boomTop - 3f) return
        var m = 0f; for (j in 3 until 28) m += boomPast[Math.floorMod(boomN - 1 - j, 28)]
        if (db - m / 25f > SURGE_DB) { surge = true; if (db - m / 25f < 15f) boomSure = 1f; surgeAt = seconds; var b = 0f; for (j in 3 until 19) b += boomWas[Math.floorMod(boomN - 1 - j, 28)]; rose = 1f - b / 16f; boomSum = 0f; boomFor = 0f }
    }
    private fun earn(dt: Float, x: SoundDetail?, a: AudioFeatures) {
        if (x != null) { fun of(f: Int, t: Int): Float { var s = 0f; for (b in f..t) s += Math.pow(10.0, x.bandDb[b] / 10.0).toFloat(); return 10f * log10(s + 1e-12f) }
            val l = of(0, 1); lowTop = if (l > lowTop) lowTop + (l - lowTop) * min(1f, dt * 20f) else lowTop - 2.5f * dt; val m = of(3, 5); midDb += (m - midDb) * min(1f, dt / (if (midDb < -110f) dt else 2.5f)); heavy = lowTop - midDb } else heavy = 6f
        // an even picking of strings is not a drum: the count alone, however sure, is not enough
        steadyK += (a.regular - steadyK) * min(1f, dt / 1.5f)
        // three or four beats alike are easily found in anything: in its first seconds a drum has to be very exact to be believed
        if (lowShare > -8f && pulse > 0.4f) listened += dt; val young = 1f - smoothstep(5f, 11f, listened)
        val sure = max(smoothstep(lerp(0.11f, 0.24f, young), lerp(0.22f, 0.45f, young), steadyK), (1f - young) * 0.8f * smoothstep(0.45f, 0.7f, a.bpmConfidence) * smoothstep(0.08f, 0.14f, steadyK))
        // where the bass drum comes only once in a second it has to weigh more
        often += ((strokes - counted) / dt - often) * min(1f, dt / 5f); counted = strokes; val rare = 2.5f * (1f - smoothstep(1.3f, 1.65f, often))
        val g = sure * smoothstep(rare - 1.5f, rare + 2.5f, heavy) * smoothstep(80f, 92f, a.bpm)
        if (lowShare > -8f && pulse > 0.4f) {          // the longer it has played freely, the longer it takes to believe the opposite
            doubt = (doubt + (if (g < 0.3f) dt else -3f * dt * g)).coerceIn(0f, 90f)
            drive += (g - drive) * min(1f, dt / (if (g > drive) 3.5f + 0.12f * doubt else 14f)) } else drive *= 1f - dt / 60f
    }
    /** Seconds for which a drum has played that nobody could dance to. */
    var doubt = 0f; private set
    private var steadyK = 0f; private var often = 2f; private var listened = 0f; private var counted = 0

    /** 0..1: how much the voices and the instruments of the middle have to say now, for this song; it swells and sinks with the phrases, not with the drum. */
    var voice = 0f; private set
    private var voiceDb = -60f; private val voiceMark = Percentiles(0.15f, 0.95f, 7f, 14f)
    /** 0..1: the same from word to word and from tone to tone: up where one begins, half way while it is held, down in the gap to the next. */
    var word = 0f; private set
    private var wordTop = -40f; private var wordLong = 0f; private val tones = FloatArray(12) { -75f }
    private fun sing(dt: Float, x: SoundDetail?, a: AudioFeatures) {
        val v = if (x == null) midNow else { var s = 0f; for (b in 3..5) s += Math.pow(10.0, x.bandDb[b] / 10.0).toFloat(); val db = 10f * log10(s + 1e-12f); voiceDb += (db - voiceDb) * min(1f, dt * (if (db > voiceDb) 14f else 4.5f)); voiceMark.feed(voiceDb, dt, if (seconds < 8f) 3f else 1f); voiceMark.of(voiceDb) }
        voice += (v.coerceIn(0f, 1f) - voice) * min(1f, dt * (if (v > voice) 6f else 2.4f))
        val w = if (x == null) midNow else { var s = 0f; for (b in 2..6) s += Math.pow(10.0, x.bandDb[b] / 10.0).toFloat(); val db = 10f * log10(s + 1e-12f); wordTop = if (db > wordTop) wordTop + (db - wordTop) * min(1f, dt * 12f) else max(-60f, wordTop - dt * (1f + 0.12f * min(40f, wordTop - db))); (1f + (db - wordTop) / 22f).coerceIn(0f, 1f) * smoothstep(-66f, -54f, db) }
        wordLong += (w - wordLong) * min(1f, dt / 0.7f); // a key that is struck while the last ones still sound makes the whole hardly louder, but there is something new at its own height
        var fresh = 0f; val ds = x?.dozen; if (ds != null) { var top = -90f; for (p in 2..10) top = max(top, ds[p]); for (p in 2..10) { val d = ds[p]; if (d > top - 18f) fresh = max(fresh, (d - tones[p] - 2f) / 10f); tones[p] += (max(d, -75f) - tones[p]) * min(1f, dt / 0.35f) } }
        val y = (0.6f * w + 0.9f * max(max(0f, w - wordLong), 0.5f * min(1f, fresh) * w)).coerceIn(0f, 1f); word += (y - word) * min(1f, dt * (if (y > word) 9f else 5f))          // it swells, it does not jump
    }
    private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q
    /** Bars that sound like those one, two, four or eight bars ago. */
    private fun endBar() {
        val v = bars[barN % 64]; for (i in v.indices) { v[i] = barSum[i] / max(1, barC); barSum[i] = 0f }; barC = 0; barN++
        var best = 0f; for (lag in intArrayOf(1, 2, 4, 8)) { if (barN < lag + 5) continue; var d = 0f; for (j in 0..3) { val p = bars[(barN - 1 - j) % 64]; val q = bars[(barN - 1 - j - lag) % 64]; for (i in p.indices) d += abs(p[i] - q[i]) }; best = max(best, 1f - d / (4 * p0) * 5f) }
        repetition += (best.coerceIn(0f, 1f) - repetition) * 0.35f
    }

    private fun store(dt: Float) {
        tick += dt; if (tick < 0.05f) return; tick = min(0.05f, tick - 0.05f)
        if (++subTick >= 10) { subTick = 0; subs[subN++ % 60] = subDb }
        // the last second and a half belong to what may be new
        if (subN < 24) { subJump = 0f; subNew = 0f } else { var m = 0f; var c = 0; var top = -120f; for (j in 3 until min(60, subN)) { val v = subs[(subN - 1 - j) % 60]; top = max(top, v); if (j < 23) { m += v; c++ } }; subJump = subDb - m / c; subNew = subDb - top }
        for ((w, ms) in WINDOWS.withIndex()) { val len = ms / 50; sums[w] += energy; if (n >= len) sums[w] -= hist[(n - len + 1200 * 4) % 1200] }
        hist[n % 1200] = energy; bassH[n % 1200] = bassNow; n++; if (n >= 1200 * 3) n -= 1200          // the ring keeps its place
        val far = min(1f, n / 160f); slope = ((mean(5) - mean(7)) / 100f * far).coerceIn(-1f, 1f); slopeLong = if (n < 700) 0f else ((mean(7) - mean(9)) / 100f).coerceIn(-1f, 1f)
    }

    companion object {
        /**
         * The count for the energy: the same song can be counted at 65 and at 130, and the ear goes from one to the other in the middle
         * of it.  With two and more strokes to a beat and a real low end under them ([lowDb], the share of the bass over the last seconds)
         * both are true, so the quick one is taken; the light must not go out because of it.  A piano that plays eighths is no band.
         */
        internal fun counted(bpm: Float, strokes: Float, lowDb: Float) = if (bpm < 90f) bpm * (1f + smoothstep(1.6f, 2.2f, strokes) * smoothstep(-3.6f, -1.2f, lowDb)) else bpm
        const val BANDS = 8
        /** So much more bass than before is another part of the song. */
        const val SURGE_DB = 4.5f
        const val LASTING_S = 3f
        /** What [ForceEar] measures where a rhythm begins to drive, and where it drives with all it has; from the films of the house. */
        const val FORCE_LOW = 5f; const val FORCE_FULL = 29f
        val BANDS_HZ = floatArrayOf(20f, 60f, 120f, 250f, 500f, 2000f, 4000f, 8000f, 16000f)
        val BAND_NAMES = listOf("Sub-bas", "Bas", "Bas sus", "Medii jos", "Medii", "Medii sus", "Prezență", "Înalte")
        /** The windows that are watched at the same time, in milliseconds: from a hit to a whole minute. */
        val WINDOWS = intArrayOf(50, 100, 250, 500, 1000, 2000, 4000, 8000, 16000, 30000, 60000)
        private val LO = IntArray(BANDS); private val HI = IntArray(BANDS); private const val p0 = BANDS + 1
        private fun at(hz: Float) = (NUM_BANDS * ln(max(30f, hz) / 30f) / ln(16000f / 30f)).toInt().coerceIn(0, NUM_BANDS - 1)
        init { for (b in 0 until BANDS) { LO[b] = at(BANDS_HZ[b]); HI[b] = max(LO[b] + 1, if (b == BANDS - 1) NUM_BANDS else at(BANDS_HZ[b + 1])) } }
    }
}

// ------------------------------------------------------------------------------ the bass

enum class BassEvent(val label: String) {
    SOFT_BASS("bas slab"), NORMAL_KICK("lovitură"), STRONG_KICK("lovitură puternică"), SUPER_KICK("lovitură foarte puternică"), DOUBLE_KICK("lovitură dublă"), BASS_ROLL("rafală de bas"),
    BASS_ENTRY("intră basul"), BASS_RETURN("se întoarce basul"), BASS_DROP("drop"), SUSTAINED_BASS("bas prelung"), BASS_STOP("se oprește basul"),
}

/**
 * Tells one bass from another: every stroke is weighed against the last ones and against the whole song, a bass that hums is
 * not a stroke, and the first one after a pause is something else than the ten that follow it.
 */
class BassSense {
    var last: BassEvent? = null; private set
    var lastAt = -99f; private set
    /** The strength of the last stroke against the usual one, about 1. */
    var strength = 1f; private set
    /** Seconds without bass so far; 0 = it is there. */
    var gone = 0f; private set
    /** How long the pause was that has just ended. */
    var pause = 0f; private set
    var present = false; private set
    val count = IntArray(BassEvent.entries.size)
    private val past = FloatArray(48); private var n = 0; private var t = 0f; private var weigh = -1f; private var peak = -99f; private var at = -9f; private val gaps = FloatArray(4) { 9f }
    private var hadFor = 0f; private var superAt = -99f; private var sustainedAt = -99f; private var doubleAt = -99f; private var rollAt = -99f; private var there = 0f; private var hum = 0f; private var slow = Float.NaN; private var first = 0f
    /** Several things may be true in one moment; they come one after the other. */
    private val out = ArrayDeque<BassEvent>()

    fun reset() { n = 0; gone = 0f; present = false; hadFor = 0f; there = 0f; hum = 0f; out.clear(); slow = Float.NaN; weigh = -1f }

    private fun say(e: BassEvent) { out.addLast(e); count[e.ordinal]++ }

    /** [drop]: the analysis (or the map of a learned song) says that this is one; [sensitivity] 0..1, 0.5 = as measured. */
    fun step(dt: Float, a: AudioFeatures, s: MusicSense, m: MusicMoment, drop: Boolean, sensitivity: Float): BassEvent? {
        t += dt
        val spb = if (a.bpm > 40f) 60f / a.bpm else 0.5f; val kick = s.stroke
        val db = a.x?.let { d -> var p = 0f; for (b in 0..2) p += Math.pow(10.0, d.bandDb[b] / 10.0).toFloat(); 10f * log10(p + 1e-12f) } ?: (20f * log10(0.05f + 0.6f * a.bass + 0.4f * a.sub))
        if (a.silent) { if (present) { present = false; say(BassEvent.BASS_STOP); gone = 0f }; gone += dt; there = 0f; hum = 0f; if (a.silenceS > 8f) { n = 0; hadFor = 0f }; return take() }
        slow = if (slow.isNaN()) db else slow + (db - slow) * min(1f, dt / 12f)
        // is there a bass at all?  strokes, or a low end near its own usual strength
        val lively = kick || s.bassNow > 0.42f && s.real && !a.breakdown
        there = if (lively) min(1f, there + (if (kick) 0.5f else dt * 2.5f)) else max(0f, there - dt / (1.1f * max(0.5f, 2f * spb)))
        if (present) { hadFor += dt; if (there <= 0f) { present = false; gone = 1.1f * max(0.5f, 2f * spb); say(BassEvent.BASS_STOP) } }
        else { gone += dt; first += dt
            // nothing but a real stroke (or a strong, lasting bass) ends the pause
            if (kick || there >= 1f || drop) { pause = gone; present = true; gone = 0f; there = 1f
                val sure = drop || (m.tension > 0.5f || a.buildup > 0.5f) && pause > 3f && s.seconds > 20f
                if (pause > 1.6f || drop) say(if (sure) BassEvent.BASS_DROP else if (hadFor < 4f) BassEvent.BASS_ENTRY else BassEvent.BASS_RETURN) } }
        if (drop && out.none { it == BassEvent.BASS_DROP }) say(BassEvent.BASS_DROP)
        if (kick) { for (i in 3 downTo 1) gaps[i] = gaps[i - 1]; gaps[0] = t - at; at = t; weigh = 0f; peak = db
            if (gaps[0] in 0.12f * spb..0.62f * spb && gaps[1] > 0.8f * spb && t - doubleAt > 2f * spb) { doubleAt = t; say(BassEvent.DOUBLE_KICK) }
            if (gaps.all { it < 0.58f * spb } && t - rollAt > 4f * spb) { rollAt = t; say(BassEvent.BASS_ROLL) } }
        if (weigh >= 0f) { weigh += dt; peak = max(peak, db)
            if (weigh > WEIGH_S) { weigh = -1f; val k = min(n, 48)
                val seen = FloatArray(k) { past[it] }.also { it.sort() }; val mid = if (k < 4) peak else seen[k / 2]; val high = if (k < 12) mid + 3f else seen[(k * 0.95f).toInt().coerceAtMost(k - 1)]
                past[n++ % 48] = peak; if (n >= 96) n -= 48
                val d = peak - mid; val q = 1.35f - 0.7f * sensitivity.coerceIn(0f, 1f)          // a sensitive bass needs less to be a strong one
                strength = Math.pow(10.0, d / 20.0).toFloat().coerceIn(0.3f, 3f)
                say(if (d > 4.2f * q && peak > high - 0.3f && t - superAt > 6f && k >= 8) BassEvent.SUPER_KICK.also { superAt = t } else if (d > 2f * q) BassEvent.STRONG_KICK else if (d < -4.5f / q) BassEvent.SOFT_BASS else BassEvent.NORMAL_KICK) } }
        hum += ((if (s.bassNow > 0.5f && t - at > 1.3f * spb) 1f else 0f) - hum) * min(1f, dt * 1.5f)
        if (hum > 0.75f && t - sustainedAt > 8f) { sustainedAt = t; say(BassEvent.SUSTAINED_BASS) }
        return take()
    }
    val humming: Boolean get() = hum > 0.6f
    private fun take(): BassEvent? = out.removeFirstOrNull()?.also { last = it; lastAt = t }

    /** So long a stroke is listened to before it is weighed: the rhythm layer has answered it long before. */
    private companion object { const val WEIGH_S = 0.045f }
}

// ------------------------------------------------------------------------------ the parts of a song

enum class Section(val label: String, val calm: Boolean = false) {
    SILENCE("liniște", true), INTRO("intro", true), AMBIENT("ambient", true), VERSE("strofă"), PRE_CHORUS("înainte de refren"), CHORUS("refren"), GROOVE("groove"), BUILDUP("acumulare"), PRE_DROP("înainte de drop"), DROP("drop"),
    BREAKDOWN("pauză muzicală", true), BRIDGE("punte"), SOLO("solo"), PEAK("vârf"), OUTRO("final", true),
}

/**
 * Where the song is, with a probability for every part.  It hears only what has been played so far: what is not sure stays
 * what it was, and a change needs a bar of agreement – only a drop, a silence and the breath before a drop come at once.
 */
class StructureSense {
    val p = FloatArray(Section.entries.size).also { it[0] = 1f }
    var now = Section.SILENCE; private set
    var before = Section.SILENCE; private set
    /** 0..1: how far the first guess is ahead of the second. */
    var confidence = 0f; private set
    var changed = false; private set
    var beats = 0; private set          // since this part began
    /** 0..1: how likely the next bars bring a drop. */
    var dropChance = 0f; private set
    private var want = Section.SILENCE; private var wantT = 0f; private var t = 0f; private var peakT = 0f; private var wasBuild = 0f; private var lastBeat = 0; private val s = FloatArray(p.size); private var dropAgo = 99f

    fun step(dt: Float, a: AudioFeatures, e: MusicSense, b: BassSense, m: MusicMoment, map: SongCue?, dropped: Boolean) {
        t += dt; dropAgo += dt; changed = false; val nb = a.beatCount - lastBeat; lastBeat = a.beatCount; if (nb in 1..8) beats += nb
        val en = e.energy / 100f; val spb = if (a.bpm > 40f) 60f / a.bpm else 0.5f; val quiet = 1f - b01(b.present); val part = m.part; val part0 = { q: SongPart, v: Float -> if (part == q) v else 0f }
        if (part == SongPart.BUILD || a.buildup > 0.55f) wasBuild = 1f else wasBuild = max(0f, wasBuild - dt / 3f)
        peakT = if (en > 0.8f) peakT + dt else max(0f, peakT - 2f * dt)
        // how sure a climb is: a map knows; the ear needs to hear it climb
        val rises = if (map != null && map.toDrop >= 0f) 1f else smoothstep(0.12f, 0.5f, e.climbed)
        val soon = if (map != null && map.toDrop >= 0f) map.toDrop < 2f * spb else m.climaxIn in 0f..2.2f && rises > 0.6f && quiet > 0.5f
        dropChance += ((if (map != null && map.toDrop >= 0f) smoothstep(16f * spb, 2f * spb, map.toDrop) else (0.25f * m.tension + 0.6f * rises + 0.15f * quiet * wasBuild) * (if (quiet > 0.5f) 1f else 0.35f) * (0.35f + 0.65f * rises)) - dropChance) * min(1f, dt * 3f)
        s.fill(0f)
        if (a.silent && a.silenceS > 1.5f) s[Section.SILENCE.ordinal] = 3f
        s[Section.INTRO.ordinal] = part0(SongPart.INTRO, 1.1f) + (if (e.seconds < 25f) 0.25f * quiet else 0f) + (if (part == SongPart.BUILD && b.count[BassEvent.NORMAL_KICK.ordinal] < 4) 0.8f * (1f - rises) else 0f)
        s[Section.AMBIENT.ordinal] = 0.9f * quiet * smoothstep(0.34f, 0.12f, en) * smoothstep(0.7f, 0.2f, e.percussion) * (if (e.seconds > 15f) 1f else 0.4f)
        s[Section.VERSE.ordinal] = part0(SongPart.VERSE, 0.95f) + 0.2f * smoothstep(0.75f, 0.45f, en) * (1f - quiet)
        s[Section.PRE_CHORUS.ordinal] = (if (part == SongPart.VERSE || part == SongPart.BUILD) 0.55f else 0f) + 1.8f * e.slope.coerceIn(0f, 0.3f) * (1f - quiet) + 0.3f * m.tension * (1f - quiet)
        s[Section.CHORUS.ordinal] = part0(SongPart.CHORUS, 1.05f) + part0(SongPart.DROP, 1f) + 0.2f * smoothstep(0.5f, 0.8f, en)
        s[Section.GROOVE.ordinal] = (if (part == SongPart.VERSE || part == SongPart.CHORUS) 0.45f else 0f) * e.pulse + 0.75f * smoothstep(0.55f, 0.85f, e.repetition) * e.pulse * smoothstep(0.35f, 0.5f, en) * (if (m.flat) 1f else 0.7f)
        s[Section.BUILDUP.ordinal] = part0(SongPart.BUILD, 0.15f + 1.05f * rises) + 0.6f * rises * quiet
        s[Section.PRE_DROP.ordinal] = if (soon && dropAgo > 6f) 1.75f * smoothstep(0.35f, 0.6f, dropChance) else 0f
        s[Section.DROP.ordinal] = if (dropAgo < 34f * spb && dropAgo < 24f) 1.9f * smoothstep(0.3f, 0.5f, en) else 0f
        s[Section.BREAKDOWN.ordinal] = part0(SongPart.BREAK, 1.1f) + (if (part == SongPart.BUILD) 0.7f * (1f - rises) else 0f) + (if (a.breakdown) 0.3f else 0f)
        s[Section.BRIDGE.ordinal] = if (e.seconds > 60f) 0.95f * smoothstep(0.3f, 0.65f, e.novelty) * smoothstep(0.75f, 0.4f, en) + 0.1f else 0f
        s[Section.SOLO.ordinal] = 0.95f * smoothstep(0.35f, 0.7f, a.noteSure) * smoothstep(1.5f, 0.6f, e.percussion) * smoothstep(0.2f, 0.4f, en)
        s[Section.PEAK.ordinal] = 1.35f * e.pulse * smoothstep(8f, 20f, peakT) * (if (part == SongPart.CHORUS || part == SongPart.DROP) 1f else 0.3f)
        s[Section.OUTRO.ordinal] = if (e.seconds > 90f) 5f * (-e.slopeLong - 0.06f).coerceIn(0f, 0.3f) * smoothstep(0.6f, 0.35f, en) else 0f
        // a map of the song knows better than the ear
        if (map?.part != null) when (map.part) { SongPart.DROP -> s[Section.DROP.ordinal] += 2f; SongPart.BUILD -> s[Section.BUILDUP.ordinal] += 0.8f; SongPart.BREAK -> s[Section.BREAKDOWN.ordinal] += 0.8f; SongPart.CHORUS -> s[Section.CHORUS.ordinal] += 0.6f; else -> {} }
        var sum = 0f; for (i in s.indices) { s[i] = exp(4f * s[i]); sum += s[i] }
        var one = 0; var two = -1; for (i in p.indices) { p[i] += (s[i] / sum - p[i]) * min(1f, dt * 3.5f); if (p[i] > p[one]) one = i }; for (i in p.indices) if (i != one && (two < 0 || p[i] > p[two])) two = i
        confidence = (p[one] / (p[one] + p[two] + 1e-6f) * 2f - 1f).coerceIn(0f, 1f)
        val top = Section.entries[one]; if (top != want) { want = top; wantT = 0f } else wantT += dt
        val dwell = when (want) { Section.DROP, Section.SILENCE -> 0.05f; Section.PRE_DROP -> 0.1f; else -> max(0.8f, 4f * spb * 0.9f) }
        if (dropped) { if (now != Section.DROP) go(Section.DROP); dropAgo = 0f; want = Section.DROP; for (i in p.indices) p[i] = if (i == Section.DROP.ordinal) 0.8f else 0.2f * p[i] } else if (want != now && wantT > dwell && p[want.ordinal] > p[now.ordinal] + 0.1f) go(want)
        else if (now == Section.PRE_DROP && beats > 6) go(if (want == Section.PRE_DROP) Section.BUILDUP else want)          // it did not come: back to where we were
    }
    private fun go(n: Section) { before = now; now = n; beats = 0; wantT = 0f; changed = true; if (n == Section.DROP) dropAgo = 0f }
    private fun b01(b: Boolean) = if (b) 1f else 0f
    fun reset() { p.fill(0f); p[0] = 1f; now = Section.SILENCE; want = now; beats = 0; dropChance = 0f; peakT = 0f; wasBuild = 0f }
}

// ------------------------------------------------------------------------------ the clock of the music
