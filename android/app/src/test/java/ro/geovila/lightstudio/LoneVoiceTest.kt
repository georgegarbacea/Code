package ro.geovila.lightstudio

import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.AudioAnalyzer
import ro.geovila.lightstudio.core.ShowEngine
import ro.geovila.lightstudio.core.filterLight
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What the film of the tuning song showed: a lone voice left the wall as it was, and a turquoise beam lit the whole room. */
class LoneVoiceTest {
    /** Words of a third of a second with a short breath between them, no drum and no bass. */
    private fun word(t: Double): Double { val u = t % 0.6; return if (t < 2.0) 0.0 else min(1.0, u / 0.03) * min(1.0, max(0.0, 0.4 - u) / 0.05) }

    @Test fun theWallGoesWithEveryWord() {
        for (seed in 1..3) {
            val e = ShowEngine(ReplayLab.mapped(), seed); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state().copy(day = false); val buf = FloatArray(735)
            val said = ArrayList<Float>(); val lit = ArrayList<Float>(); var ph = 0.0
            for (k in 0 until 60 * 34) {
                for (i in buf.indices) { val t = (k * 735 + i) / 44100.0; val f = doubleArrayOf(220.0, 247.0, 262.0, 294.0)[(t / 0.6).toInt() % 4] * (1 + 0.008 * sin(2 * PI * 5.5 * t)); ph += 2 * PI * f / 44100; var s = 0.0; for (h in 1..9) s += sin(ph * h) / h; buf[i] = (0.16 * word(t) * s).toFloat() }
                val out = e.step(ReplayLab.DT, an.process(buf), st).preview.d; if (k < 60 * 14) continue
                var w = 0f; for (i in out.indices step 3) w += max(out[i], max(out[i + 1], out[i + 2])).coerceIn(0f, 1f); lit += w / (out.size / 3); said += word(k * 735 / 44100.0).toFloat()
            }
            val best = (0..12).maxOf { d -> val n = said.size - d; val a = said.subList(0, n); val b = lit.subList(d, d + n); val ma = a.average(); val mb = b.average(); var ab = 0.0; var aa = 0.0; var bb = 0.0; for (i in 0 until n) { ab += (a[i] - ma) * (b[i] - mb); aa += (a[i] - ma) * (a[i] - ma); bb += (b[i] - mb) * (b[i] - mb) }; ab / sqrt(aa * bb) }
            val s = lit.sorted(); val swing = (s[s.size * 95 / 100] - s[s.size * 5 / 100]) / lit.average()
            println("seed $seed: the light goes with the words %.2f, moves by %.2f of its mean %.3f".format(best, swing, lit.average()))
            assertTrue("seed $seed goes with the words: $best", best > 0.55); assertTrue("seed $seed moves: $swing", swing > 0.35); assertTrue("seed $seed is not dark: ${lit.average()}", lit.average() > 0.04)
        }
    }

    /** The share of the light that came into the room through each filter on the film, by the eye: with it every colour gives about the same. */
    @Test fun noFilterLightsTheRoomMoreThanTheOthers() {
        val was = { c: Int -> 1f - 0.4f * ((0.30f * (c shr 16 and 255) + 0.59f * (c shr 8 and 255) + 0.11f * (c and 255)) / 255f).let { x -> val u = ((x - 0.55f) / 0.35f).coerceIn(0f, 1f); u * u * (3 - 2 * u) } }
        val film = mapOf(0x00C8FF to 0.347f, 0xFFE000 to 0.161f, 0x00D040 to 0.131f, 0xFF1000 to 0.044f, 0x0040FF to 0.050f, 0x8000FF to 0.052f); val now = film.map { (c, v) -> v / was(c) * filterLight(c) }
        println(film.keys.zip(now).joinToString { (c, v) -> "%06X %.3f".format(c, v) }); assertTrue(now.max() / now.min() < 4.2f); assertTrue(film.values.max() / film.values.min() > 7f)
        assertTrue(filterLight(0x0040FF) > 0.98f); assertTrue(filterLight(0x00FFFF) < 0.5f)
        // no step anywhere on the circle
        fun wheel(h: Int): Int { val x = (255 * (1 - abs(h / 60f % 2 - 1))).toInt(); return when (h / 60) { 0 -> 0xFF0000 or (x shl 8); 1 -> x shl 16 or 0xFF00; 2 -> 0xFF00 or x; 3 -> x shl 8 or 0xFF; 4 -> x shl 16 or 0xFF; else -> 0xFF0000 or x } }
        for (h in 0 until 359) assertTrue("at $h", abs(filterLight(wheel(h)) - filterLight(wheel(h + 1))) < 0.05f)
    }
}
