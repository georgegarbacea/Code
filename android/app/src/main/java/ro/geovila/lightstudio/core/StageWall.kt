package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The wall's half of the heads' stage show (see [MovingHeadShow.Stage]): every picture of the heads has a partner on the
 * panels, on the same beats.  The heads strike outwards, the light on the wall jumps outwards; they strike the floor, the
 * light falls down the wall on its way there; they turn, it goes round.  It is only light and shade over the effect that is
 * running, so its picture and its colours stay; what one part of the wall loses the other gains.
 */
class StageWall(private val g: Geometry) {
    /** 0..1: how much of it is seen. */
    var k = 0f; private set
    /** The light of every pixel, column by column: around 1. */
    val gain = FloatArray(NUM_PROFILES * g.y.size) { 1f }

    fun step(dt: Float, strength: Float, s: MovingHeadShow.Stage?) {
        k += ((if (s == null) 0f else strength.coerceIn(0f, 1f)) - k) * min(1f, dt * 2.5f)
        if (k < 0.005f && s == null) { k = 0f; gain.fill(1f); return }
        if (s == null) return
        val rows = g.y.size; var sum = 0f
        for (c in 0 until NUM_PROFILES) for (r in 0 until rows) sum += want(s, c, g.y[r])
        val boost = min(1.9f, 0.62f / max(0.05f, sum / gain.size))
        for (c in 0 until NUM_PROFILES) for (r in 0 until rows) {
            val i = c * rows + r; val w = 0.12f + boost * want(s, c, g.y[r])
            gain[i] += (w - gain[i]).coerceIn(-dt * 7f, dt * 14f)          // up in a tenth of a second, a little slower down: a stroke, not a cut
        }
    }

    /** The light, 0..1, that picture [s] wants in column [c] at the height [y] (0 = floor). */
    private fun want(s: MovingHeadShow.Stage, c: Int, y: Float): Float {
        val across = (c + 0.5f) / NUM_PROFILES                             // 0 = left, 1 = right
        val out = abs(across - 0.5f) * 2f                                  // 0 = beside the fireplace, 1 = the outer edge
        val left = across < 0.5f; val even = s.beat % 2 == 0; val into = s.pos - kotlin.math.floor(s.pos)
        return when (s.picture) {
            MovingHeadShow.CLIMB -> 1f - smoothstep(0.15f + 0.85f * s.tension, 0.35f + 0.85f * s.tension, y)      // it fills up towards the ceiling
            0 -> gauss(out - s.out, 0.28f)                                 // a strike: the same place on both sides, another one every beat
            1 -> if (even) smoothstep(0.25f, 0.6f, out) else 1f - smoothstep(0.35f, 0.7f, out)                    // wings open, wings closed
            2 -> gauss(across - (0.5f + 0.5f * sin(TAU * (s.pos - across) / 4f)), 0.24f)                          // a wave from one head to the other
            3 -> { val up = left == ((s.beat / 2) % 2 == 0); if (up) smoothstep(0.35f, 0.65f, y) else 1f - smoothstep(0.35f, 0.65f, y) }      // scissors: one side high, the other low
            4 -> { val at = s.pos / 4f - kotlin.math.floor(s.pos / 4f); val d = abs(across - at); gauss(min(d, 1f - d), 0.17f) }                // round and round
            5 -> gauss(y - (1f - min(1f, into * 2.2f)) * 0.9f, 0.24f)      // it falls down the wall and lands on the floor with the heads
            6 -> (1f - 0.75f * smoothstep(0.35f, 0.75f, y)) * gauss(out - (0.5f + 0.5f * sin(TAU * s.pos / 4f)), 0.4f)      // low and wide
            MovingHeadShow.TALK -> if (left == even) smoothstep(0f, 0.5f, 1f - out * 0.7f) else 0.05f              // question and answer: the half of the head that strikes
            MovingHeadShow.RIVER -> if (s.pos < 2.2f) gauss(out - s.pos / 1.2f, 0.3f) else if (s.pos < 7.2f) 0.12f else 1f - out      // the light runs outwards and leaves the wall; the heads take it over
            MovingHeadShow.HOMEWARD -> if (s.pos < 5f) 0.12f else if (s.pos < 6.8f) gauss(out - (1f - (s.pos - 5f) / 1.8f), 0.32f) else 1f                      // the heads bring it back, it gathers at the fireplace
            MovingHeadShow.PLACES -> when (s.place) {                       // the part of the wall that is nearest to where the heads strike
                RoomPlace.PANEL -> smoothstep(0.3f, 0.65f, out); RoomPlace.BACK -> 0.3f; RoomPlace.FIRE -> 1f - smoothstep(0.3f, 0.65f, out)
                RoomPlace.DANCE -> 1f - smoothstep(0.25f, 0.6f, y); RoomPlace.DOOR -> smoothstep(0.3f, 0.65f, out) * smoothstep(0.3f, 0.6f, y)
                else -> smoothstep(0.4f, 0.75f, y)
            }
            MovingHeadShow.SNAP -> gauss(out - s.out, 0.28f)
            MovingHeadShow.FLYOUT -> { val u = s.pos % 2f; if (u < 1.35f) gauss(y - u / 1.35f, 0.24f) else 0.05f }                          // it rises with them, then waits in the dark
            MovingHeadShow.BALLYHOO -> gauss(out - (0.5f + 0.5f * sin(TAU * s.pos / 4f)), 0.3f)
            MovingHeadShow.PINGPONG -> { val n = if (s.pos < 6f) s.beat else (s.pos * 2f).toInt(); if (left == (n % 2 == 0)) 1f - 0.5f * out else 0.05f }
            else -> gauss(out - min(1f, into * 1.3f), 0.3f)                // a star: out from the middle
        }.coerceIn(0f, 1f)
    }

    fun paint(mix: Frame) {
        if (k <= 0f) return
        for (c in 0 until NUM_PROFILES) for (r in 0 until mix.rows) {
            val f = 1f + (gain[c * g.y.size + r] - 1f) * k; val o = mix.idx(c, r)
            for (ch in 0..2) mix.d[o + ch] = (mix.d[o + ch] * f).coerceIn(0f, 1f)
        }
    }

    private companion object { const val TAU = 6.2831855f }
}
