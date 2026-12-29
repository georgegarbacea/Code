package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The one musical clock of the show: panels and heads read their time from here and from nowhere else.
 *
 * It runs by itself at the tempo that was heard and is only drawn near, a little at a time, so nothing that follows it ever jumps
 * or runs backwards.  It is drawn by two things: by the beat tracker, and by where in the beat the hard blows of the last bars
 * really fell.  The second is the stronger one when the blows agree: after a break the tracker may count on the half beat for
 * some bars, the drum does not.  Nothing is assumed about delays; where nothing agrees the clock simply runs on.
 */
class MasterClock {
    /** Beats since the show began, ahead of what is heard by the time the light needs. */
    var pos = 0f; private set
    var beat = 0; private set
    /** Seconds from one beat to the next. */
    var spb = 0.5f; private set
    var sure = false; private set
    /** 0..1: how clearly the blows of the last bars lie on one place of the beat. */
    var lock = 0f; private set
    /** A hard blow has just come on the beat, in this very step. */
    var onBeat = false; private set
    /** The bass has just come back with its full weight after a hole; a beat begins with it. */
    var back = false; private set
    /** How often the clock had to be set anew, for the tests and the record. */
    var resets = 0; private set
    private var p = 0f; private var fresh = true; private var anchor = 0; private var was = 0f; private var ahead = 0f; private var now = 0f; private var jump = false; private var away = 0f; private var base = 0
    private val at = FloatArray(N); private val weight = FloatArray(N); private var n = 0; private var seen = -1; private var lowTop = 3f; private var lastFull = -9f; private var target = 0f; private var agreed = false; private var trust = 0f; private var resting = 0f

    /** 0 = on the beat, 0.5 = between two. */
    val phase: Float get() = pos - floor(pos)
    val inBar: Int get() = Math.floorMod(beat, 4)
    val bar: Int get() = Math.floorDiv(beat, 4)
    /** Bars since the phrase began. */
    val phraseBar: Int get() = Math.floorDiv(beat - anchor, 4)
    val tick: Boolean get() = floor(pos) > floor(was)
    /** Seconds until the next beat, as far as it can be foreseen. */
    val toNext: Float get() = (1f - phase) * spb

    private fun half(v: Float) = v - floor(v + 0.5f)

    /** The drop is now, or it was [ago] seconds ago: a beat begins there, whatever was counted until then. */
    fun set(ago: Float = 0f) { val off = half(p - ago / spb); if (abs(off) > 0.02f) turn(-off); n = 0; target = 0f; away = 0f; resting = 6f }
    private fun turn(by: Float) { p += by; jump = true; resets++ }

    /** [lead] = seconds the light is asked for ahead of the beat, [least] = from which confidence on the tracker is believed; [told] = where in the beat a song that is known is now, NaN = nobody knows; without [blows] the clock is that of the tracker alone, as it was up to 4.8. */
    fun step(a: AudioFeatures, lead: Float, least: Float, dt: Float = 1f / 60f, blows: Boolean = true, told: Float = Float.NaN) {
        spb = if (a.bpm in 50f..200f) 60f / a.bpm else 0.5f; onBeat = false; back = false; now += dt
        var raw = base + a.beatCount + a.beatPhase.coerceIn(0f, 0.9999f); val counts = a.bpm > 0f && !a.silent
        if (!blows) { sure = counts && a.bpmConfidence >= least; was = pos; val q = raw + (if (sure) (lead / spb).coerceIn(0f, 0.45f) else 0f); lock = 0f; seen = a.blows; p = raw; fresh = false
            pos = if (q < pos && pos - q < 0.6f) pos else q; beat = floor(pos).toInt(); return }          // a small step back is not a second beat
        if (fresh) { fresh = false; p = raw; seen = a.blows; jump = true } else p += dt / spb
        if (!counts) { n = 0; lock = 0f; seen = a.blows; away = 0f; if (a.bpm > 0f) p += half(raw - p) * min(1f, dt * 2f) }
        else {
            if (a.blows != seen) { seen = a.blows; heard(a) } else if (n > 0 && now - at[(n - 1) % N] > 5f * spb) lock *= 1f - min(1f, dt * 0.5f)
            val known = !told.isNaN() && !(a.drumOn > 0.7f && abs(half(told - raw)) > 0.3f)          // a map that was drawn when the bass was taken for the beat has to give way to the drum
            // the map of the song knows it best, then the blows of the last bars, then the tracker
            val said = smooth(lock, 0.35f, 0.6f) * (1f - smooth(a.bpmConfidence, 0.3f, 0.55f)) * (1f - a.drumOn); trust = a.bpmConfidence; val e1 = half(raw - p)
            var pull = if (known) { val e0 = half(told - p); if (abs(e0) < 0.22f) { away = 0f; e0 * 5f } else { away += dt; if (away > 0.8f * spb) { turn(e0); n = 0; target = 0f; away = 0f }; 0f } } else if (resting > 0f || abs(e1) > 0.3f) 0f else e1 * 8f * (1f - said) * max(0.3f, a.bpmConfidence)
            if (known) Unit else if (agreed && said > 0.4f) { val e2 = half(-target); pull += e2 * said * (if (abs(e2) < 0.22f) 2.2f else 0f)
                if (abs(e2) < 0.22f) away = 0f else { away += dt * said; if (away > 2.5f * spb) { turn(e2); n = 0; target = 0f; away = 0f } } }
            else if (abs(e1) > 0.3f && resting <= 0f) { away += dt; if (away > (if (a.bpmConfidence > least) 1f else 2f) * spb) { turn(e1); away = 0f } } else away = max(0f, away - dt)
            resting = max(0f, resting - dt / spb); val most = 0.35f * dt / spb; p += (pull * dt).coerceIn(-most, most); target += (pull * dt).coerceIn(-most, most)          // it runs a little faster or slower for a while, never backwards
        }
        // which beat of the bar this is, only the tracker knows
        val whole = raw - p; if (abs(whole) > 0.8f) { val d = floor(whole + 0.5f).toInt(); val go = if (d < 0) Math.floorMod(d, 4) else d; base += go - d; raw += go - d; p += go; jump = true }          // never backwards: the beat of the bar is right again some beats further on
        sure = counts && (a.bpmConfidence >= least || !told.isNaN() || lock > 0.3f && a.bpmConfidence > 0.08f)
        ahead += ((if (sure) (lead / spb).coerceIn(0f, 0.45f) else 0f) - ahead) * min(1f, dt * 3f)
        was = pos; val q = p + ahead
        if (jump) { jump = false; pos = q; was = q } else pos = if (q < pos && pos - q < 0.6f) pos else q
        beat = floor(pos).toInt()
    }

    /** A blow has come: where do those of the last three bars lie? */
    private fun heard(a: AudioFeatures) {
        val low = BlowKind.low(a.blowWhat); val all = BlowKind.all(a.blowWhat); val w = min(all, 6f) + 1.2f * min(low, 6f); val ago = (a.t - a.blowAt).coerceIn(0f, 0.2f); val t = now - ago
        lowTop = if (low > lowTop) lowTop + (low - lowTop) * 0.4f else lowTop + (low - lowTop) * 0.02f; lowTop = lowTop.coerceAtLeast(2f)
        if (low > 0.6f * lowTop) { val hole = t - lastFull; lastFull = t
            // the first full stroke of the bass after a hole is where the music begins again
            if (hole > 2.3f * spb && hole < 40f && low > 0.8f * lowTop && all > 2f) { back = true; val off = half(p - ago / spb); if (abs(off) > 0.12f && trust < 0.4f && low > 5f) { resting = 6f; turn(-off); n = 0; target = 0f; away = 0f } } }
        onBeat = w > 4f && abs(half(p - ago / spb)) < 0.14f
        at[n % N] = t; weight[n % N] = w; n++
        val m = min(n, N); var best = 0f; var bi = -1; var beats = 0
        fun w(i: Int): Float { val age = (now - at[i]) / spb; return if (age > 14f) 0f else weight[i] * kotlin.math.exp(-age / 6f) }
        fun ph(i: Int) = half(p - (now - at[i]) / spb)
        fun sum(c: Float): Float { var s = 0f; for (j in 0 until m) { val d = abs(half(ph(j) - c)); if (d < WIDE) s += w(j) * (1f - d / WIDE) }; return s }
        for (i in 0 until m) if (w(i) > 0f) { val s = sum(ph(i)); if (s > best) { best = s; bi = i } }
        if (bi < 0) return
        val c = ph(bi); var other = 0f; var off = 0f; var sw = 0f; var lastBeat = -99f
        for (i in 0 until m) { val v = w(i); if (v <= 0f) continue; val d = half(ph(i) - c); if (abs(d) > 0.16f) other = max(other, sum(ph(i))) else { off += d * v; sw += v; val b = floor((now - at[i]) / spb + 0.5f); if (abs(b - lastBeat) > 0.5f) { lastBeat = b; beats++ } } }
        val clear = (1f - other / best).coerceIn(0f, 1f) * min(1f, (beats - 1) / 3f); lock += (clear - lock) * 0.35f; agreed = beats >= 4; target = half(c + off / max(0.01f, sw))
    }
    private fun smooth(v: Float, a: Float, b: Float) = smoothstep(a, b, v)

    /** The song begins something here: at the start of the bar that is nearest. */
    fun anchor() { anchor = beat - Math.floorMod(beat, 4) + (if (Math.floorMod(beat, 4) == 3) 4 else 0) }
    /** True in the frame in which another [n] beats of the phrase begin (0.25, 0.5, 1, 2, 4 … 128). */
    fun every(n: Float): Boolean = floor((pos - anchor) / n) != floor((was - anchor) / n) && pos > was
    /** Where in a cycle of [n] beats the song is, 0..1, begun [offset] of a cycle earlier. */
    fun within(n: Float, offset: Float = 0f): Float { val q = (pos - anchor) / n + offset; return q - floor(q) }

    private companion object { const val N = 32; const val WIDE = 0.1f }
}
