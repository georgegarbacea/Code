package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/**
 * Where in the bar this song strikes.  The bar has sixteen places; the strength of what is heard on each of them is
 * remembered over the last few bars, so that lights can fall on the blows of the song itself and not on a figure that
 * somebody has thought up.  A beat always counts; between the beats only the places that are stronger than the others.
 */
class Groove {
    /** How hard the song strikes on each sixteenth of the bar, in units of its own usual noise. */
    val strength = FloatArray(16)
    /** One bit for every sixteenth, the first beat is the highest one; it only changes with a bar. */
    var mask = BASIC; private set
    /** The same for the strongest passages: also what the song only hints at. */
    var dense = FULL; private set
    /** 0..1 for every sixteenth: how hard its blow is beside the hardest of the bar.  A new array with every bar. */
    var force = EVEN; private set
    /** The beat is counted at half the speed that is felt: the sixteen places are then those of two beats. */
    var quick = false; private set
    /** Two bars have been heard: the mask is that of the song. */
    val known: Boolean get() = heard >= 32
    private var heard = 0; private var place = Long.MIN_VALUE; private var most = 0f; private var quiet = 0

    fun reset() { strength.fill(0f); mask = BASIC; dense = FULL; force = EVEN; heard = 0; place = Long.MIN_VALUE; most = 0f }

    /** [x] = how much this moment stands out, once per audio hop; [beat] and [phase] as the beat tracker counts them. */
    fun feed(x: Float, beat: Int, phase: Float, bpm: Float, silent: Boolean) {
        if (silent || bpm <= 0f) { if (++quiet == 250) reset(); return }
        quiet = 0
        val twice = bpm < (if (quick) QUICK_BELOW + 4f else QUICK_BELOW); if (twice != quick) { quick = twice; reset() }
        val p = (beat + phase - LAG_S * bpm / 60.0) * (if (twice) 8 else 4); val near = floor(p + 0.5).toLong()
        if (near != place) { if (place != Long.MIN_VALUE) keep(Math.floorMod(place, 16L).toInt()); place = near; most = 0f }
        if (abs(p - near) < 0.36) most = max(most, x)
    }

    private fun keep(i: Int) {
        strength[i] += (most - strength[i]) * (if (heard < 16) 1f else 0.3f); heard++
        if (i == 15) { mask = if (known) choose(strength) else BASIC; dense = if (known) choose(strength, true) else FULL
            if (known) { val top = max(0.5f, strength.max()); force = FloatArray(16) { (strength[it] / top).coerceIn(0f, 1f) } } }
    }

    companion object {
        const val QUICK_BELOW = 88f
        /** The beat tracker announces the beat this much before it is heard. */
        const val LAG_S = 0.032f
        val EVEN = FloatArray(16) { if (it % 4 == 0) 1f else 0.6f }
        const val FULL = 0b1011101010111010
        /** Every eighth. */
        const val BASIC = 0b1010101010101010
        /** The beats, and between them what stands out: never fewer than the eighths, never so much that the beat drowns in it. */
        fun choose(s: FloatArray, dense: Boolean = false): Int {
            val off = (0 until 16).filter { it % 4 != 0 }; val mean = off.sumOf { s[it].toDouble() }.toFloat() / off.size
            // right before a beat it stays dark unless something really is there: out of the dark the beat is seen
            var on = off.filter { s[it] > max(1.4f, mean * (if (it % 4 == 3) 1.25f else 1.08f) * (if (dense) 0.94f else 1f)) }.sortedByDescending { s[it] }.take(if (dense) 7 else 5)
            if (on.size < 4) on = (on + listOf(2, 6, 10, 14)).distinct()
            var m = 0b1000100010001000; for (i in on) m = m or (1 shl (15 - i)); return m
        }
    }
}

/** What a light that flashes on the music has to know in this frame. */
class Rhythm {
    /** Beats since the show began, a little ahead of what is heard. */
    var pos = 0f
    var bpm = 120f
    var quick = false
    var mask = Groove.BASIC
    /** The end of a phrase: for a beat or two the flashes come twice as fast. */
    var fill = false
    /** The beat can be foreseen.  If not, only what is heard counts. */
    var sure = true
    /** 0..1 for each sixteenth of the bar: how hard it is usually struck. */
    var force = Groove.EVEN
    /** The song is known by heart: from now on [due] says when a blow comes, [what] it is ([BlowKind]), and not the mask. */
    var score = false
    var due = false
    var what = 0
    /** The beat that begins now is not played; and nothing at all is, for a beat before and after it. */
    var bare = false
    var rest = false
    /** A blow has been heard in this very frame, and how hard it was (1.5 = just a blow, 3 = a hard one). */
    var hit = false
    var hard = 0f
    /** 0..1: the weight of the bass in this part of the song, and of this moment: the more of it, the more light. */
    var boom = 0.5f
    var low = 0f
}
