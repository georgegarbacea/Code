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
    /** Blows heard so far, the moment they come, whatever the beat may be; and how hard the last one was. */
    var blows = 0; private set
    var hard = 0f; private set
    private var was = 0f; private var before = 0f; private var hops = 0
    /** The beat is counted at half the speed that is felt: the sixteen places are then those of two beats. */
    var quick = false; private set
    /** Two bars have been heard: the mask is that of the song. */
    val known: Boolean get() = heard >= 32
    private var heard = 0; private var place = Long.MIN_VALUE; private var most = 0f; private var quiet = 0

    fun reset() { strength.fill(0f); mask = BASIC; dense = FULL; heard = 0; place = Long.MIN_VALUE; most = 0f }

    /** [x] = how much this moment stands out, once per audio hop; [beat] and [phase] as the beat tracker counts them. */
    fun feed(x: Float, beat: Int, phase: Float, bpm: Float, silent: Boolean) {
        // a blow is a peak: it counts when it has stopped growing, a hundredth of a second after it came
        hops++; if (!silent && was > BLOW && was >= before && x <= was && hops > 8) { blows++; hard = was; hops = 0 }; before = was; was = if (silent) 0f else x
        if (silent || bpm <= 0f) { if (++quiet == 250) reset(); return }
        quiet = 0
        val twice = bpm < (if (quick) QUICK_BELOW + 4f else QUICK_BELOW); if (twice != quick) { quick = twice; reset() }
        val p = (beat + phase - LAG_S * bpm / 60.0) * (if (twice) 8 else 4); val near = floor(p + 0.5).toLong()
        if (near != place) { if (place != Long.MIN_VALUE) keep(Math.floorMod(place, 16L).toInt()); place = near; most = 0f }
        if (abs(p - near) < 0.36) most = max(most, x)
    }

    private fun keep(i: Int) {
        strength[i] += (most - strength[i]) * (if (heard < 16) 1f else 0.3f); heard++
        if (i == 15) { mask = if (known) choose(strength) else BASIC; dense = if (known) choose(strength, true) else FULL }
    }

    companion object {
        const val QUICK_BELOW = 88f
        /** The beat tracker announces the beat this much before it is heard. */
        const val LAG_S = 0.032f
        /** So far a blow stands out from what is usual in this music. */
        const val BLOW = 2.4f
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
    /** A blow has been heard in this very frame, and how hard it was (2.4 = just a blow, 6 = the hardest). */
    var hit = false
    var hard = 0f
}
