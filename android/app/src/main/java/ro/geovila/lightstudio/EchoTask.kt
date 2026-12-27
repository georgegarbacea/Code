package ro.geovila.lightstudio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import ro.geovila.lightstudio.core.EchoDelay

/**
 * Measures how late the speaker is while the show takes its sound from inside the phone: for seven seconds the microphone
 * listens as well, the two are laid over each other ([EchoDelay]) and only the number is kept – no sound is stored or sent.
 */
object EchoTask {
    class State(val running: Boolean = false, val text: String = "")
    private val _state = MutableStateFlow(State()); val state: StateFlow<State> = _state
    @Volatile private var echo: EchoDelay? = null
    @Volatile private var thread: Thread? = null
    private var autoAt = 0L; private var tries = 0; private var speaker = ""

    /** Every block of the phone's own sound passes here, before it waits for the speaker. */
    fun phone(b: ShortArray, n: Int) { val e = echo ?: return; for (i in 0 until n) buf[i] = b[i] / 32768f; e.phone(buf, n, System.nanoTime() / 1e9) }
    private val buf = FloatArray(4096)

    /** For every show and speaker as soon as there is music, and again after some minutes, because a Bluetooth link may fall further behind; [live] = the phone's sound is being taken and is not silent. */
    fun tick(ctx: Context, live: Boolean, wanted: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (speaker != Speaker.outputName) { speaker = Speaker.outputName; tries = 0; autoAt = now + 12_000 }
        if (!live) { autoAt = maxOf(autoAt, now + 8_000); return }
        if (!wanted || !Speaker.outputIsBluetooth || tries >= 4 || thread != null || now < autoAt) return
        tries++; autoAt = now + 45_000; start(ctx) { if (it) { tries = 0; autoAt = android.os.SystemClock.elapsedRealtime() + AGAIN_MS } }
    }
    private const val AGAIN_MS = 240_000L
    fun newShow() { tries = 0; autoAt = android.os.SystemClock.elapsedRealtime() + 12_000 }

    @SuppressLint("MissingPermission")
    fun start(ctx: Context, done: (Boolean) -> Unit = {}) {
        if (thread != null) return
        val sr = 44100; val name = Speaker.outputName
        thread = Thread({
            var rec: AudioRecord? = null; var good = false
            try {
                _state.value = State(true, "ascult boxa…")
                val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                for (src in listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.MIC)) {
                    val r = AudioRecord(src, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192)); if (r.state == AudioRecord.STATE_INITIALIZED) { rec = r; break } else r.release()
                }
                val r = rec ?: run { _state.value = State(false, "Microfonul nu e disponibil acum."); return@Thread }
                val e = EchoDelay(sr); r.startRecording(); echo = e
                val pcm = ShortArray(512); val x = FloatArray(512); val ts = AudioTimestamp(); var read = 0L; val until = System.nanoTime() + 11_000_000_000L
                while (!e.full && System.nanoTime() < until && ShowController.live) {
                    val n = r.read(pcm, 0, pcm.size); if (n <= 0) { Thread.sleep(5); continue }; read += n
                    for (i in 0 until n) x[i] = pcm[i] / 32768f
                    // when these samples were in the air, not when Android was kind enough to hand them over
                    val at = if (r.getTimestamp(ts, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS && ts.nanoTime > 0) ts.nanoTime / 1e9 + (read - ts.framePosition) / sr.toDouble() else System.nanoTime() / 1e9 - 0.02
                    e.mic(x, n, at)
                }
                echo = null; r.stop()
                val res = if (e.full) e.result() else null
                good = res != null && res.good && res.delayMs in 0..780
                if (good) Speaker.remember(ctx, name, res!!.delayMs)
                _state.value = State(false, if (good) "Măsurat: sunetul ajunge la boxă cu ${res!!.delayMs} ms mai târziu. Luminile așteaptă exact atât."
                    else if (e.deaf) "Microfonul e folosit de altă aplicație (de exemplu camera). Oprește filmarea și încearcă din nou."
                    else if (res == null) "Nu am auzit muzică. Dă muzica mai tare și încearcă din nou." else "Nu e destul de clar. Dă muzica puțin mai tare, ține telefonul în cameră și încearcă din nou.")
            } catch (ex: Exception) { _state.value = State(false, "Nu a mers: ${ex.message}") }
            finally { echo = null; try { rec?.release() } catch (_: Exception) {}; thread = null; done(good) }
        }, "echo").also { it.start() }
    }
}
