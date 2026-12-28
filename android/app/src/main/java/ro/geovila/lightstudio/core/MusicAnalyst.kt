package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/** Where the song is right now, as a light operator would call it. */
enum class SongPart(val label: String, val intent: String) {
    SILENCE("Liniște", "calm"),
    INTRO("Intro", "calm"),
    VERSE("Strofă", "groove"),
    CHORUS("Refren", "peak"),
    BREAK("Pauză muzicală", "calm"),
    BUILD("Build-up", "build"),
    DROP("Drop", "drop"),
}

/** One reading of the song's structure: the part, how it develops and when the next high point is due. */
class MusicMoment(
    val part: SongPart = SongPart.SILENCE,
    val beatsInPart: Int = 0,
    val energy: Float = 0f,          // now, 0..1, against the quiet and the loud passages of this song
    val trend: Float = 0f,           // > 0: the song is growing, < 0: it is calming down (last 8 s)
    val tension: Float = 0f,         // 0..1, grows through a break or a build-up, gone after the release
    val climaxIn: Float = -1f,       // beats until the expected high point, -1 = none in sight
    val minutes: Float = 0f,         // the mood of the last minutes, 0..1 (absolute loudness, slow)
    val changed: Boolean = false,    // the part changed in this frame
    val flat: Boolean = false,       // the song has no louder and softer parts: the contrast has to come from the show
)

/** The same tempo counted in another way: double, half, in threes. */
private val MISREAD = floatArrayOf(2f, 0.5f, 1.5f, 2f / 3f, 4f / 3f, 0.75f)

/**
 * Listens to the development of the music, on top of the frame-by-frame [AudioFeatures]: song parts, tension and the
 * high points to come.  Dance and pop music is built in phrases of 16 beats: once a break or a build-up is running,
 * the release is expected on the next phrase boundary counted from the last high point – so the show can hold its
 * breath just before it instead of reacting just after it.
 */
class MusicAnalyst {
    private val hist = FloatArray(180)            // energy, one sample a second, three minutes
    private var histN = 0; private var secT = 0f; private var secSum = 0f; private var secC = 0
    private var lo = 0.1f; private var hi = 0.5f
    private var part = SongPart.SILENCE; private var partBeats = 0; private var partT = 0f
    private var want = SongPart.SILENCE; private var wantT = 0f
    private var anchor = 0; private var lastBeats = 0; private var dropBeats = 0
    private var tension = 0f; private var minutes = 0f; private var fast = 0f
    // ---- the real loudness and fullness of the song, in dB: a chorus is louder and fuller than its verse, but the
    // automatic gain hides exactly that, so the parts are told apart here without it
    private val form = FloatArray(150); private val drums = BooleanArray(150); private var kicks = 0; private var kickAgo = 99f; private var formN = 0; private var formSum = 0f
    private var full = Float.NaN; private var soft = 0f; private var loud = 0f; private var spread = 0f
    /** The song has no louder and softer parts of its own: the show has to make the contrast. */
    val flat: Boolean get() = spread < 1.8f
    private var dropTop = 0f; private var dropRef = Float.NaN; private var dropAge = 0f; private var heard = 0f          // how loud the last drop was; seconds of music so far
    private var songBpm = 0f; private var songT = 0f; private var leapT = 0f
    private var mutedUntil = -1               // no prediction before this beat (the last one did not come true)
    var moment = MusicMoment(); private set

    fun reset() { histN = 0; secT = 0f; secSum = 0f; secC = 0; lo = 0.1f; hi = 0.5f; part = SongPart.SILENCE; tension = 0f; minutes = 0f; fast = 0f; mutedUntil = -1; partBeats = 0; partT = 0f; dropBeats = 0; formN = 0; formSum = 0f; full = Float.NaN; spread = 0f; dropRef = Float.NaN; songBpm = 0f; songT = 0f; leapT = 0f; heard = 0f }

    private fun mean(from: Int, to: Int): Float {          // seconds back, from > to
        var s = 0f; var n = 0
        for (k in to until min(from, histN)) { s += hist[(histN - 1 - k) % hist.size]; n++ }
        return if (n == 0) fast else s / n
    }

    /** The soft and the loud level of the song: the two groups its seconds fall into, breaks left out. */
    private fun measureForm() {
        val n = min(formN, form.size); if (n < 8) return
        // the bare intro and the breaks are not verses: once the song has drums, only its seconds with drums are compared
        val at = (0 until n).map { (formN - 1 - it + 2 * form.size) % form.size }; val beat = at.filter { drums[it] }
        val used = if (beat.size >= n * 0.4f) beat else at; if (used.size < 8) return
        // the middle one of five seconds: chords and fills inside a bar are not parts of the song, and a step stays a step
        val s = FloatArray(used.size) { i -> val w = (max(0, i - 2)..min(used.size - 1, i + 2)).map { form[used[it]] }.sorted(); if (w.size % 2 == 1) w[w.size / 2] else (w[w.size / 2 - 1] + w[w.size / 2]) / 2f }; s.sort()
        val top = s[s.size - 1 - s.size / 12]; val v = s.filter { it > top - 7f }.toFloatArray()          // sorted: one split in two is enough
        if (v.size < 6) return
        var best = -1f; var lo = v[0]; var hi = v[v.size - 1]; val sum = FloatArray(v.size + 1); for (i in v.indices) sum[i + 1] = sum[i] + v[i]
        val least = max(3, v.size / 10)
        for (c in least..v.size - least) { val m0 = sum[c] / c; val m1 = (sum[v.size] - sum[c]) / (v.size - c); val b = (m1 - m0) * (m1 - m0) * c * (v.size - c); if (b > best) { best = b; lo = v[c / 2]; hi = v[(c + v.size) / 2] } }          // the middle of each group: one odd second does not shift it
        if (spread == 0f || abs(hi - loud) > 5f) { soft = lo; loud = hi } else { soft += (lo - soft) * 0.35f; loud += (hi - loud) * 0.35f }
        spread = loud - soft
    }

    fun update(a: AudioFeatures, drop: Boolean, dt: Float): MusicMoment {
        val beats = a.beatCount - lastBeats; lastBeats = a.beatCount
        val newBeats = if (beats in 1..8) beats else 0
        partBeats += newBeats; partT += dt
        if (dropBeats > 0) dropBeats = max(0, dropBeats - newBeats)

        if (a.silent && a.silenceS > 2.5f) {
            val ch = part != SongPart.SILENCE
            if (ch) { part = SongPart.SILENCE; partBeats = 0; partT = 0f; histN = 0; fast = 0f; dropBeats = 0; formN = 0; formSum = 0f; full = Float.NaN; spread = 0f; dropRef = Float.NaN; songBpm = 0f; songT = 0f; leapT = 0f; heard = 0f }
            tension += (0f - tension) * min(1f, dt); minutes += (0f - minutes) * min(1f, dt / 40f)
            moment = MusicMoment(part, partBeats, 0f, 0f, tension, -1f, minutes, ch)
            return moment
        }
        fast += (a.energy - fast) * min(1f, dt * 2.5f)
        val db = if (a.loudDb.isNaN()) 20f * log10(0.05f + a.energy) else 0.5f * a.loudDb + 0.5f * a.fullDb
        full = if (full.isNaN()) db else full + (db - full) * min(1f, dt / 1.2f)
        // another tempo for good: another song, whose parts are not to be measured against the last one
        if (a.bpm > 0f && a.bpmConfidence > 0.35f) {
            val q = if (songBpm > 0f) a.bpm / songBpm else 1f
            if (abs(q - 1f) < 0.06f) { songBpm = a.bpm; songT += dt; leapT = 0f }
            else if (songT < 15f) { songBpm = a.bpm; songT = 0f; leapT = 0f }                    // it was never sure of the first one
            else if (MISREAD.any { abs(q / it - 1f) < 0.04f }) leapT = 0f                          // the same song, counted differently
            else { leapT += dt; if (leapT > 4f) { songBpm = a.bpm; songT = 0f; leapT = 0f; formN = 0; formSum = 0f; spread = 0f; histN = 0; secT = 0f; secSum = 0f; secC = 0; lo = fast * 0.7f; hi = fast + 0.1f } }
        }
        dropAge += dt; heard += dt
        if (a.kickCount != kicks) { kicks = a.kickCount; kickAgo = 0f } else kickAgo += dt
        secT += dt; secSum += a.energy; secC++; formSum += db
        if (secT >= 1f) {
            form[formN % form.size] = formSum / secC; drums[formN % form.size] = kickAgo < 2.5f; formN++; formSum = 0f; if (formN >= 2 * form.size) formN -= form.size
            measureForm()
            hist[histN % hist.size] = secSum / secC; histN++
            if (histN >= 2 * hist.size) histN -= hist.size
            secT = 0f; secSum = 0f; secC = 0
            // the quiet and the loud end of the last minute and a half
            val n = min(histN, 90)
            if (n >= 6) {
                val s = FloatArray(n) { hist[(histN - 1 - it + hist.size * 2) % hist.size] }; s.sort()
                lo += (s[n / 10] - lo) * 0.3f; hi += (s[n - 1 - n / 10] - hi) * 0.3f
            } else { lo = min(lo, fast); hi = max(hi, fast) }
        }
        minutes += (a.energy - minutes) * min(1f, dt / (if (minutes < 0.02f) 8f else 45f))
        val rel = ((fast - lo) / max(0.14f, hi - lo)).coerceIn(0f, 1f)
        // a song that is loud (or soft) all along is judged by its loudness, one with contrast by its own scale
        val span = ((hi - lo) / 0.3f).coerceIn(0f, 1f)
        val old = (rel * span + (fast * 1.5f).coerceIn(0f, 1f) * (1f - span)).coerceIn(0f, 1f)
        // where the song stands between its own soft and loud parts; far under the soft ones is a break
        // (before a second level is known, clearly more than all that was heard so far is already the louder part)
        val at = if (flat) (full - loud) / 4f + 0.2f else (full - soft) / (loud - soft)
        val e = if (formN < 12 || flat) old else (if (at < 0f) 0.3f * (1f - (soft - full) / 9f) else 0.3f + 0.55f * at).coerceIn(0f, 1f)
        val trend = (mean(4, 0) - mean(8, 4)).coerceIn(-1f, 1f)

        val sees = when {
            part == SongPart.SILENCE || (part == SongPart.INTRO && partT < 8f && e < 0.55f) -> SongPart.INTRO
            a.buildup > 0.55f && a.energy > 0.08f && (a.breakdown || trend > 0.01f || part == SongPart.BUILD || part == SongPart.BREAK) -> SongPart.BUILD
            a.breakdown || (e < 0.2f && a.energy < 0.35f) -> SongPart.BREAK
            // until the song has shown a softer and a louder part there is nothing to call a chorus
            a.loudDb.isNaN() && (flat || formN < 12) -> if (e > 0.62f && a.energy > 0.3f) SongPart.CHORUS else SongPart.VERSE
            // …but what follows a drop at the same strength still belongs to it, for sixteen beats more
            (flat || formN < 12) && heard - dropAge > 15f && !dropRef.isNaN() && dropAge < 40f && full > dropRef - 2.5f && (part == SongPart.DROP || part == SongPart.CHORUS && partBeats < 16) -> SongPart.CHORUS
            formN < 12 -> SongPart.VERSE
            at > (if (part == SongPart.CHORUS) 0.42f else 0.6f) -> SongPart.CHORUS         // hysteresis: a chorus does not flicker
            else -> SongPart.VERSE
        }
        if (sees != want) { want = sees; wantT = 0f } else wantT += dt
        var changed = false
        fun go(p: SongPart) { part = p; partBeats = 0; partT = 0f; changed = true }
        when {
            drop -> { go(SongPart.DROP); dropTop = full; dropRef = Float.NaN; dropAge = 0f; dropBeats = 16; anchor = a.beatCount; tension = 0f; mutedUntil = -1 }
            part == SongPart.SILENCE -> go(SongPart.INTRO).also { anchor = a.beatCount }
            // one last hit and then nothing: the song ended there, it was not a drop
            part == SongPart.DROP && partT > 1f && full < dropTop - 5f -> { go(SongPart.BREAK); dropBeats = 0 }
            part == SongPart.DROP -> { dropTop = max(dropTop, full); dropRef = if (dropRef.isNaN()) full else dropRef + (full - dropRef) * min(1f, dt / 3f)
                if (dropBeats == 0 || partT > 12f) go(if (want == SongPart.INTRO) SongPart.VERSE else want) }
            want != part && wantT > (if (want == SongPart.BUILD || want == SongPart.BREAK) 0.8f else 1.2f) -> {
                val was = part; go(want)
                if (want == SongPart.CHORUS && was != SongPart.CHORUS) { anchor = a.beatCount; tension *= 0.3f }
            }
        }
        // ---- tension: a break stretches it slowly, a build-up quickly, growth of any kind a little
        val pull = when (part) {
            SongPart.BUILD -> 0.55f + 0.45f * a.buildup
            SongPart.BREAK -> 0.25f + 0.45f * min(1f, partT / 14f)
            SongPart.DROP -> 0f
            else -> (trend * 3f).coerceIn(0f, 0.45f)
        }
        tension += (pull - tension) * min(1f, dt * (if (pull > tension) 0.7f else if (part == SongPart.DROP) 6f else 0.9f))
        // ---- the high point: the next phrase boundary from the last one
        var climax = -1f
        if (tension > 0.45f && a.bpm > 0f && (part == SongPart.BUILD || part == SongPart.BREAK) && a.beatCount >= mutedUntil) {
            val since = Math.floorMod(a.beatCount - anchor, 16)
            climax = 16f - since - a.beatPhase.coerceIn(0f, 1f)
            if (newBeats > 0 && since == 1 && partBeats > 12) { mutedUntil = a.beatCount + 14; climax = -1f }     // it was due a beat ago and did not come
        }
        moment = MusicMoment(part, partBeats, e, trend, tension.coerceIn(0f, 1f), climax, minutes.coerceIn(0f, 1f), changed, flat && formN >= 25 && !a.loudDb.isNaN() && a.energy > 0.2f)
        return moment
    }
}

/**
 * The global "how much the lights listen" control, applied once to the features every effect reads: below the middle
 * the levels are drawn towards their own average (a calmer picture), above it their swings are enlarged.
 */
class ReactiveShaper {
    private val avg = FloatArray(NUM_BANDS + 5)
    fun shape(a: AudioFeatures, amount: Float, dt: Float): AudioFeatures {
        val k = min(1f, dt * 0.6f)
        val src = floatArrayOf(a.level, a.bass, a.sub, a.mid, a.high)
        for (i in src.indices) avg[i] += (src[i] - avg[i]) * k
        for (i in 0 until NUM_BANDS) avg[5 + i] += (a.bands[i] - avg[5 + i]) * k
        val g = if (amount < 0.5f) 0.1f + 1.8f * amount else 1f + (amount - 0.5f) * 1.6f       // 0.1 … 1 … 1.8
        if (kotlin.math.abs(g - 1f) < 0.02f || a.silent) return a
        fun s(i: Int, v: Float) = (avg[i] + (v - avg[i]) * g).coerceIn(0f, 1f)
        return AudioFeatures(
            t = a.t, level = s(0, a.level), bass = s(1, a.bass), sub = s(2, a.sub), mid = s(3, a.mid), high = s(4, a.high),
            bands = FloatArray(NUM_BANDS) { s(5 + it, a.bands[it]) }, peaks = a.peaks, waveform = a.waveform, onset = (a.onset * g).coerceIn(0f, 1f),
            bpm = a.bpm, bpmConfidence = a.bpmConfidence, regular = a.regular, beatPhase = a.beatPhase, beatCount = a.beatCount, kickCount = a.kickCount, dropCount = a.dropCount,
            energy = a.energy, energyLong = a.energyLong, buildup = a.buildup, breakdown = a.breakdown, silent = a.silent, silenceS = a.silenceS,
            rmsDb = a.rmsDb, gateDb = a.gateDb, learning = a.learning, loudDb = a.loudDb, fullDb = a.fullDb, meter = a.meter, beats = a.beats,
            snareCount = a.snareCount, hatCount = a.hatCount, note = a.note, noteHeight = a.noteHeight, noteSure = a.noteSure, chord = a.chord, chordN = a.chordN, groove = a.groove, grooveDense = a.grooveDense, grooveForce = a.grooveForce, quick = a.quick, blows = a.blows, blowHard = a.blowHard, blowAt = a.blowAt, blowWhat = a.blowWhat, x = a.x,
        )
    }
}
