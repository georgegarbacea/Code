package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.max
import kotlin.math.min

/** The button for a room full of daylight: more light, purer colours, nothing quite dark; the same picture, the same rhythm and the same limits. */
class DaylightTest {
    private fun top(d: FloatArray, i: Int) = max(d[i], max(d[i + 1], d[i + 2]))

    private class Seen(val linear: Float, val dark: Float, val pure: Float, val watts: Float, val flashes: Int, val beam: Float, val beamTop: Float, val beamFlashes: Int, val over: Int)
    /** What really leaves the wall, in linear light, for one show. */
    private fun show(st: ShowState, seconds: Int = 40): Seen { val cfg = ReplayLab.named(); val e = ShowEngine(cfg, 5); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val song = ReplayLab.club(); val buf = FloatArray(735); var lin = 0.0; var dark = 0; var n = 0; var pure = 0.0; var pn = 0; var watts = 0f; var flashes = 0; val marks = ArrayList<Int>(); val low = FloatArray(2) { 1f }; var beam = 0.0; var fn = 0; val tops = ArrayList<Float>(); val heads = List(2) { ReplayLab.Flash(0.1f) }; var over = 0
        val rows = cfg.rows
        for (k in 0 until seconds * 60) { for (i in buf.indices) buf[i] = song.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st); if (k < 300) continue
            val d = f.preview.d; for (i in d.indices step 3) { val v = top(d, i); lin += v * v; n++; if (v < 0.12f) dark++; if (v > 0.2f) { pure += 1f - min(d[i], min(d[i + 1], d[i + 2])) / v; pn++ } }
            watts = max(watts, f.powerW); beam += f.heads.maxOf { it.dimmer }; fn++; tops += f.heads.maxOf { it.dimmer }
            f.heads.forEachIndexed { i, h -> heads[i].see(k / 60f, h.dimmer); val fx = cfg.fixtures[i]; if (cfg.guardDance && fx.onFloor && h.dimmer > softOverTheRoom(fx, cfg.profile(fx.profileId)!!, h.px, h.py) + 0.01f) over++ }
            for (s in 0..1) { var l = 0f; for (i in s * 6 * rows * 3 until (s + 1) * 6 * rows * 3 step 3) { val v = top(d, i); l += v * v }; l /= 6 * rows; low[s] = min(low[s], l); if (l > low[s] + 0.2f) { marks += k; low[s] = l; val near = marks.count { k - it < 60 }; flashes = max(flashes, near) } else if (l > low[s]) low[s] += 0.004f } }
        return Seen((lin / n).toFloat(), dark.toFloat() / n, (pure / max(1, pn)).toFloat(), watts, flashes, (beam / fn).toFloat(), tops.sorted()[tops.size * 97 / 100], heads.maxOf { it.most() }, over) }

    @Test fun byDayThereIsMuchMoreLight() {
        val shows = listOf("sync" to ReplayLab.state(), "party" to ShowState(mode = Mode.PARTY), "lounge" to ShowState(mode = Mode.LOUNGE, loungeScene = "carp_night"), "chalet" to ShowState(mode = Mode.CHALET))
        val got = shows.flatMap { (n, s) -> listOf(Triple(n, false, s), Triple(n, true, s.copy(day = true))) }.parallelStream().map { (n, d, s) -> (n to d) to show(s, if (n == "sync") 60 else 40) }.toList().toMap()
        for ((n, _) in shows) { val night = got[n to false]!!; val day = got[n to true]!!
            println("SYNC by day %-7s light %.3f > %.3f, dark %.0f%% > %.0f%%, pure %.2f > %.2f, most %.0f > %.0f W, beam %.2f > %.2f, strongest %.2f > %.2f, its flashes %d > %d, too bright over the room %d".format(java.util.Locale.US, n, night.linear, day.linear, 100 * night.dark, 100 * day.dark, night.pure, day.pure, night.watts, day.watts, night.beam, day.beam, night.beamTop, day.beamTop, night.beamFlashes, day.beamFlashes, day.over))
            assertTrue("$n: much more light: ${night.linear} ${day.linear}", day.linear > (when (n) { "sync" -> 1.5f; "chalet" -> 1.3f; else -> 1.8f }) * night.linear); assertTrue("$n: fewer dark places: ${night.dark} ${day.dark}", day.dark <= night.dark + 0.01f && day.dark < 0.3f)
            if (n != "chalet") assertTrue("$n: the heads, too: ${night.beam} ${day.beam}", day.beam > 1.4f * night.beam && day.beamTop > min(0.9f, 1.6f * night.beamTop))
            assertTrue("$n: no more flashes for it: ${day.beamFlashes}", day.beamFlashes <= 3); assertEquals("$n: soft over the room, as in the evening", 0, day.over)
            assertTrue("$n: the colours are at least as pure: ${night.pure} ${day.pure}", day.pure > night.pure - 0.03f); assertTrue("$n: the power supply keeps its limit: ${day.watts}", day.watts <= ReplayLab.named().safety.powerLimitW + 0.5f) }
    }

    @Test fun itIsTheSamePicture() {
        val a = Frame(28); val r = java.util.Random(4); for (i in a.d.indices step 3) { val l = r.nextFloat(); a.d[i] = l; a.d[i + 1] = 0.3f * l; a.d[i + 2] = 0.1f * l }; val b = Frame(28); b.copyFrom(a); Daylight(28).paint(b, 1f)
        for (c in 0 until NUM_PROFILES) for (y in 0 until 27) { val i = (c * 28 + y) * 3; if (a.d[i] > a.d[i + 3] + 0.02f && a.d[i + 3] > 0.25f) assertTrue("what was brighter still is", b.d[i] > b.d[i + 3]); assertTrue(b.d[i] >= a.d[i] - 1e-4f && b.d[i] <= 1f); assertTrue("red stays red", b.d[i] > b.d[i + 1] && b.d[i + 1] >= b.d[i + 2] - 1e-4f) }
        val black = Frame(28); Daylight(28).paint(black, 1f); assertEquals("off is off", 0f, black.d.max(), 0f)
        val white = Frame(28); white.d.fill(0.5f); Daylight(28).paint(white, 1f); assertTrue("white stays white", white.d.all { it == white.d[0] && it > 0.6f })
        val pause = Frame(28); for (i in 0 until pause.d.size / 2 step 3) pause.d[i] = 0.9f; Daylight(28).paint(pause, 1f, soft = true); assertEquals("the pauses of the storm stay dark", 0f, pause.d[pause.d.size - 3], 0f)
        assertEquals(1f, Daylight.level(1f, 1f), 1e-4f); assertEquals(0f, Daylight.level(0f, 1f), 1e-4f); assertTrue(Daylight.level(0.7f, 1f) > 0.88f && Daylight.level(0.3f, 1f) < Daylight.level(0.6f, 1f)); assertEquals(0.7f, Daylight.level(0.7f, 0f), 0f)
        assertEquals("a dark beam stays dark", 0f, Daylight.beam(0f, 1f), 0f); assertEquals(1f, Daylight.beam(0.56f, 1f), 1e-3f); assertEquals(0.56f, Daylight.beam(0.56f, 0f), 0f); var was = 0f; for (i in 1..100) { val v = Daylight.beam(i / 100f, 1f); assertTrue(v >= was && v >= i / 100f && v <= 1f); was = v }
    }

    /** Even a picture that blinks ten times a second by itself does not get out of the house as more than three flashes. */
    @Test fun noMoreFlashesThanInTheEvening() {
        val day = Daylight(28); val f = Frame(28); var lastL = 0f; var ups = 0; var armed = true
        for (k in 0 until 600) { val on = k / 3 % 2 == 0; for (i in f.d.indices step 3) f.d[i] = if (on) 0.6f else 0.02f; day.paint(f, 1f); day.guard(f, 1f, 1f / 60f); val l = f.d[0] * f.d[0]; if (k > 120) { if (armed && l > 0.35f) { ups++; armed = false } else if (l < 0.15f) armed = true }; lastL = l }
        assertTrue("$ups flashes in eight seconds", ups <= 3 * 8 + 1)
    }
}
