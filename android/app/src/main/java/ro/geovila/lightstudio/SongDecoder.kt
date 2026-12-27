package ro.geovila.lightstudio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns

/** Opens a song the owner has picked and hands its sound out piece by piece, mono.  Nothing is copied, kept or sent. */
object SongDecoder {
    /** The name of the file without its ending. */
    fun nameOf(ctx: Context, uri: Uri): String = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: ""
    } catch (_: Exception) { "" }.substringBeforeLast('.').trim()

    fun decode(ctx: Context, uri: Uri, stop: () -> Boolean, progress: (Int) -> Unit, out: (FloatArray, Int, Int) -> Unit) {
        val ex = MediaExtractor(); var codec: MediaCodec? = null
        try {
            ex.setDataSource(ctx, uri, null)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw IllegalArgumentException("fișierul nu are sunet")
            ex.selectTrack(track); val f = ex.getTrackFormat(track)
            val long = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L
            if (long > MOST_US) throw IllegalArgumentException("e mai lung de ${MOST_US / 60_000_000} de minute")
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var floats = false
            val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); codec = c
            c.configure(f, null, null, 0); c.start()
            val info = MediaCodec.BufferInfo(); var fed = false; var buf = FloatArray(8192); var said = -1; val first = rate; var idle = 0
            while (!stop()) {
                if (!fed) { val i = c.dequeueInputBuffer(5000); if (i >= 0) { val n = ex.readSampleData(c.getInputBuffer(i)!!, 0)
                    if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() } } }
                val o = c.dequeueOutputBuffer(info, 5000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { val g = c.outputFormat; rate = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floats = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT; continue }
                if (o < 0) { if (++idle > 2000) throw IllegalStateException("decodorul s-a oprit"); continue }
                idle = 0
                if (info.size > 0) { val b = c.getOutputBuffer(o)!!.order(java.nio.ByteOrder.LITTLE_ENDIAN); b.position(info.offset); b.limit(info.offset + info.size)
                    if (floats) { val s = b.asFloatBuffer(); val n = s.remaining() / ch; if (buf.size < n) buf = FloatArray(n); for (i in 0 until n) { var x = 0f; for (k in 0 until ch) x += s.get(); buf[i] = x / ch }; out(buf, n, rate) }
                    else { val s = b.asShortBuffer(); val n = s.remaining() / ch; if (buf.size < n) buf = FloatArray(n); for (i in 0 until n) { var x = 0; for (k in 0 until ch) x += s.get(); buf[i] = x / (32768f * ch) }; out(buf, n, rate) }
                    if (long > 0) { val p = (100 * info.presentationTimeUs / long).toInt().coerceIn(0, 99); if (p != said) { said = p; progress(p) } } }
                c.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            if (first <= 0) throw IllegalArgumentException("fișier stricat")
        } finally { try { codec?.stop() } catch (_: Exception) {}; codec?.release(); ex.release() }
    }

    private const val MOST_US = 20L * 60_000_000L
}
