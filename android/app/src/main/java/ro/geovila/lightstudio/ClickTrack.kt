package ro.geovila.lightstudio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * Short clicks from the phone, a little more than one second apart, and the moment each of them is really heard: Android
 * says which sample leaves the loudspeaker when ([AudioTrack.getTimestamp]).  The lights are asked for at the same moment,
 * so on a film of both the distance between click and flash is the way of the light alone.
 *
 * [marks] = how many clicks, 0 = until it is stopped.  On a phone that cannot play them the clock goes on without sound.
 */
class ClickTrack(private val marks: Int) {
    @Volatile private var run = true
    /** When the first sample is heard, in the time of System.nanoTime(). */
    @Volatile private var zero = System.nanoTime() + 150_000_000L
    /** False = no sound could be played: the flashes come all the same. */
    @Volatile var heard = false; private set

    fun start() { Thread({ play() }, "clicks").apply { isDaemon = true; priority = Thread.MAX_PRIORITY - 2 }.start() }
    fun stop() { run = false }

    private fun at(now: Long) = (now - zero) / 1e9f
    /** The light belongs on now. */
    fun lit(now: Long): Boolean { val t = at(now + 8_000_000L) - FIRST_S; if (t < 0f) return false; val n = (t / EVERY_S).toInt(); return (marks == 0 || n < marks) && t - n * EVERY_S < LIT_S }
    /** Clicks so far. */
    fun count(now: Long): Int { val t = at(now + 8_000_000L) - FIRST_S; if (t < 0f) return 0; val n = (t / EVERY_S).toInt() + 1; return if (marks == 0) n else minOf(n, marks) }
    fun over(now: Long) = marks > 0 && at(now) > FIRST_S + (marks - 1) * EVERY_S + 0.8f

    private fun play() {
        var track: AudioTrack? = null
        try {
            val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (least <= 0) return
            val tr = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(max(least, RATE / 10 * 2)).build()
            track = tr; if (tr.state != AudioTrack.STATE_INITIALIZED) return
            tr.play(); heard = true
            val stamp = android.media.AudioTimestamp(); val buf = ShortArray(RATE / 100); var n = 0L; var sure = false; var steps = 0
            val every = (EVERY_S * RATE).toLong(); val first = (FIRST_S * RATE).toLong(); val end = if (marks == 0) Long.MAX_VALUE else first + marks * every
            while (run && n < end) {
                for (i in buf.indices) { val k = n + i - first; val s = if (k < 0) -1L else k % every; buf[i] = if (s in 0 until CLICK) (sin(2.0 * PI * 1800.0 * s / RATE) * exp(-s / (0.006 * RATE)) * 26000.0).toInt().toShort() else 0 }
                val put = tr.write(buf, 0, buf.size); if (put <= 0) break; n += put
                // where the loudspeaker is: known after a moment, and it drifts a little; a jump is followed at once, a trifle slowly
                if (++steps % 10 == 0 && tr.getTimestamp(stamp) && stamp.framePosition > 0) {
                    val z = stamp.nanoTime - stamp.framePosition * 1_000_000_000L / RATE
                    zero = if (!sure || kotlin.math.abs(z - zero) > 20_000_000L) z else zero + (z - zero) / 8; sure = true
                }
            }
            if (run) Thread.sleep(200)
        } catch (_: Exception) { heard = false } finally { try { track?.stop() } catch (_: Exception) {}; track?.release() }
    }

    private companion object { const val RATE = 48000; const val FIRST_S = 1.2f; const val EVERY_S = 1.2f; const val LIT_S = 0.12f; const val CLICK = RATE * 40L / 1000 }
}
