package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How late the loudspeaker is: the same music is heard twice, once inside the phone before it leaves for the speaker and once
 * by the microphone after it has crossed the room.  A few seconds of both are laid over each other until they fit.
 * Everything stays in memory for these seconds and is thrown away with the object; only the number is kept.
 */
class EchoDelay(private val sampleRate: Int, seconds: Float = 6f) {
    class Result(val delayMs: Int, val sure: Float) { val good get() = sure >= SURE }

    private val rate = sampleRate / STEP
    /** One of the two: thinned out to a quarter of the samples, with the time its first one belongs to. */
    private inner class Track(size: Int) {
        val x = FloatArray(size); @Volatile var n = 0; private var acc = 0f; private var c = 0; private var taken = 0L; private val starts = ArrayList<Double>()
        fun feed(b: FloatArray, count: Int, endS: Double) {
            taken += count; if (starts.size < 4000) starts += endS - taken.toDouble() / sampleRate
            for (i in 0 until count) { acc += b[i]; if (++c == STEP) { if (n < x.size) x[n++] = acc / STEP; acc = 0f; c = 0 } }
        }
        /** The usual moment and not the earliest: what is asked for is when the show gets to hear a sound. */
        fun start(): Double = if (starts.isEmpty()) 0.0 else starts.sorted()[starts.size / 2]
        val full get() = n >= x.size
    }
    private val inside = Track((seconds * rate).toInt()); private val room = Track(((seconds + MOST_S) * rate).toInt())
    private val lock = Any()

    /** [endS] = the time (any clock, the same for both) at which the last sample of the block was read. */
    fun phone(b: FloatArray, count: Int, endS: Double) = synchronized(lock) { inside.feed(b, count, endS) }
    /** Here [endS] is the time at which the last sample was in the air, as far as Android knows it. */
    fun mic(b: FloatArray, count: Int, endS: Double) = synchronized(lock) { room.feed(b, count, endS) }
    val full: Boolean get() = synchronized(lock) { inside.full && room.full }
    /** Android gives a microphone that a call, a film or another app is using nothing but zeros. */
    val deaf: Boolean get() = synchronized(lock) { room.n > rate && (0 until room.n).all { room.x[it] == 0f } }

    /** Null = one of the two was silent. */
    fun result(): Result? = synchronized(lock) {
        val shift = ((room.start() - inside.start()) * rate).toInt()          // samples by which the microphone began later
        val a = inside.x; val b = room.x; val na = inside.n; val nb = room.n
        if (level(a, na) < 1e-4f || level(b, nb) < 1e-5f) return null
        val fft = Fft(SIZE); val sumR = FloatArray(SIZE); val sumI = FloatArray(SIZE); val ar = FloatArray(SIZE); val ai = FloatArray(SIZE); val br = FloatArray(SIZE); val bi = FloatArray(SIZE)
        val most = (MOST_S * rate).toInt(); var at = max(0, shift); var used = 0
        val lo = (120f * SIZE / rate).toInt(); val hi = min(SIZE / 2 - 1, (4200f * SIZE / rate).toInt())
        while (at + PIECE <= na && at - shift + PIECE + most <= nb) {
            ar.fill(0f); ai.fill(0f); br.fill(0f); bi.fill(0f)
            for (i in 0 until PIECE) ar[i] = a[at + i] * min(1f, min(i, PIECE - 1 - i) / 256f); for (i in 0 until PIECE + most) br[i] = b[at - shift + i]
            fft.transform(ar, ai); fft.transform(br, bi)
            // only when the parts of the sound arrive counts, not how loud the room makes them
            for (k in lo..hi) { val r = ar[k] * br[k] + ai[k] * bi[k]; val m = ar[k] * bi[k] - ai[k] * br[k]; val w = 1f / (sqrt(r * r + m * m) + 1e-9f); sumR[k] += r * w; sumI[k] += m * w }
            used++; at += PIECE / 2
        }
        if (used == 0) return null
        // back to time: the real part of the inverse transform, by way of the conjugate
        for (k in lo..hi) sumI[k] = -sumI[k]
        fft.transform(sumR, sumI)
        var best = 0; for (i in 0 until most) if (sumR[i] > sumR[best]) best = i
        var second = 1e-9f; val near = (0.004f * rate).toInt(); for (i in 0 until most) if (abs(i - best) > near) second = max(second, sumR[i])
        Result((1000f * best / rate).toInt(), (sumR[best] / second - 1f).coerceIn(0f, 9f))
    }

    private fun level(x: FloatArray, n: Int): Float { var s = 0f; for (i in 0 until n) s += x[i] * x[i]; return if (n == 0) 0f else sqrt(s / n) }

    companion object {
        /** More than this no speaker is late. */
        const val MOST_S = 0.8f
        /** So much higher than any other place the best one has to be. */
        const val SURE = 0.25f
        private const val STEP = 4; private const val SIZE = 32768; private const val PIECE = 16384
    }
}
