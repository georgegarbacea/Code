package ro.geovila.lightstudio

import android.content.Context
import android.os.Build
import android.os.PowerManager
import org.tensorflow.lite.Interpreter
import ro.geovila.lightstudio.core.AiHeard
import ro.geovila.lightstudio.core.AiNow
import ro.geovila.lightstudio.core.Down16
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Google's YAMNet, on the phone and nowhere else: it gets the sound of the last second from the capture that runs anyway, some
 * times a second and on a thread of its own, and says what is in it.  Nobody waits for it: bass, beat and light go on without, and if
 * it is slow, the phone gets hot or it cannot run at all, it listens less often or not at all.
 */
class AiListener(private val ctx: Context, private val wanted: () -> Boolean) {
    private val ring = FloatArray(32000); private val lock = Any(); private var w = 0L; private var down: Down16? = null; private var rate = 0
    @Volatile private var thread: Thread? = null
    private val prefs get() = ctx.getSharedPreferences("ai", Context.MODE_PRIVATE)

    /** Sound from the microphone, in the thread that reads it. */
    fun feed(x: FloatArray, n: Int, sr: Int) {
        if (thread == null) return
        if (sr != rate) { rate = sr; down = Down16(sr) }
        synchronized(lock) { down!!.feed(x, n) { v -> ring[(w++ % ring.size).toInt()] = v } }
    }
    fun start() { if (thread != null) return; synchronized(lock) { w = 0L; ring.fill(0f) }; val t = Thread({ run() }, "ai"); t.priority = Thread.MIN_PRIORITY + 1; thread = t; t.start() }
    fun stop() { thread = null; AiNow.heard = null; AiNow.everyMs = 0; if (!AiNow.state.startsWith("nu ")) AiNow.state = "oprit" }
    /** Somebody has switched it on by hand: it may try again, whatever happened before. */
    fun again() { prefs.edit().putInt("tries", 0).apply(); if (AiNow.state.startsWith("nu ")) AiNow.state = "oprit" }

    private fun run() {
        val me = Thread.currentThread(); var it: Interpreter? = null; var n = 0
        // should the library ever take the whole app down with it, the next start but one goes without
        if (prefs.getInt("tries", 0) >= 2) { AiNow.state = "nu merge pe acest telefon"; if (thread === me) thread = null; return }
        try {
            val input = ByteBuffer.allocateDirect(WINDOW * 4).order(ByteOrder.nativeOrder()); val x = FloatArray(WINDOW); var out: ByteBuffer? = null; var kinds = 0; var slow = 0f; val power = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager; var seen = 0L
            while (thread === me) {
                if (!wanted()) { AiNow.heard = null; AiNow.state = "oprit"; Thread.sleep(300); continue }
                if (it == null) {
                    AiNow.state = "pornește"; prefs.edit().putInt("tries", prefs.getInt("tries", 0) + 1).commit()
                    AiNow.labels = ctx.assets.open("yamnet_labels.txt").bufferedReader().readLines().map { l -> l.trim() }.filter { l -> l.isNotEmpty() }
                    val model = ctx.assets.openFd("yamnet.tflite").use { f -> FileInputStream(f.fileDescriptor).channel.use { c -> c.map(FileChannel.MapMode.READ_ONLY, f.startOffset, f.declaredLength) } }
                    it = Interpreter(model, Interpreter.Options().setNumThreads(1)); kinds = it.getOutputTensor(0).shape().last(); out = ByteBuffer.allocateDirect(kinds * 4).order(ByteOrder.nativeOrder())
                    if (it.getInputTensor(0).numElements() != WINDOW || kinds != AiNow.labels.size) throw IllegalStateException("alt model")
                }
                val hot = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus ?: 0 else 0
                val every = when { hot >= 3 || slow > 250f -> 1000L; hot >= 2 || slow > 80f -> 500L; else -> 200L }; AiNow.everyMs = every.toInt()
                val t0 = System.nanoTime(); var ready = false
                synchronized(lock) { if (w >= WINDOW && w != seen) { ready = true; seen = w; for (i in 0 until WINDOW) x[i] = ring[((w - WINDOW + i) % ring.size).toInt()] } }
                if (ready) {
                    var peak = 0f; for (v in x) peak = max(peak, abs(v))
                    if (peak < 0.0015f) AiNow.heard = AiHeard(FloatArray(kinds), slow, n)          // silence needs no thinking
                    else { val gain = min(20f, 0.5f / peak); input.rewind(); for (v in x) input.putFloat(v * gain); input.rewind(); out!!.rewind(); it.run(input, out)
                        out.rewind(); val s = FloatArray(kinds) { _ -> out.float }; n++; val ms = (System.nanoTime() - t0) / 1e6f; slow = if (n == 1) ms else slow + (ms - slow) * 0.1f; AiNow.heard = AiHeard(s, slow, n); AiNow.state = "ascultă"
                        if (n == 5) prefs.edit().putInt("tries", 0).apply() }
                }
                Thread.sleep(max(10L, every - (System.nanoTime() - t0) / 1_000_000L))
            }
        } catch (_: InterruptedException) {} catch (e: Throwable) { AiNow.state = "nu merge: ${e.javaClass.simpleName}" }
        finally { AiNow.heard = null; try { it?.close() } catch (_: Throwable) {}; if (thread === me) thread = null }
    }
    private companion object { const val WINDOW = 15600 }
}
