package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.max

/** The bass comes back: the room has to be darker before it, open at once, stay open for about a beat, and never flash more than three times a second. */
class ReleaseTest {
    private class Step(val t: Float, val wall: Float, val left: Float, val right: Float)
    private class Run(val steps: List<Step>, val bursts: List<Float>, val most: Int) {
        fun wall(a: Float, b: Float) = steps.filter { it.t >= a && it.t < b }.map { it.wall }.average().toFloat()
        fun beams(a: Float, b: Float) = steps.filter { it.t >= a && it.t < b }.maxOf { minOf(it.left, it.right) }
    }
    private fun run(song: LabSong, st: ShowState = ReplayLab.state(), seed: Int = 7): Run {
        val e = ShowEngine(ReplayLab.mapped(), seed); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); val out = ArrayList<Step>(); val bursts = ArrayList<Float>(); var seen = 0; val fl = List(4) { ReplayLab.Flash(if (it < 2) 0.05f else 0.2f) }
        for (k in 0 until (song.seconds * 60).toInt() - 1) { for (i in buf.indices) buf[i] = song.at((k * 735L + i) / 44100.0); val t = k / 60f; val f = e.step(ReplayLab.DT, an.process(buf), st); val d = f.preview.d; val half = FloatArray(2); var all = 0f
            for (i in d.indices step 3) { val v = max(d[i], max(d[i + 1], d[i + 2])); all += v; half[if (i < d.size / 2) 0 else 1] += v * v }
            val n = d.size / 6; if (t > 2f) { for (h in 0..1) { fl[h].see(t, half[h] / n); fl[2 + h].see(t, f.heads[h].dimmer) } }
            if (e.stage2.bursts != seen) { seen = e.stage2.bursts; bursts += t }; out += Step(t, all / (2 * n), f.heads[0].dimmer, f.heads[1].dimmer) }
        return Run(out, bursts, fl.maxOf { it.most() })
    }

    @Test fun `a drop opens the whole wall and both beams, and holds them`() {
        val song = ReplayLab.club(); val r = run(song)
        for (d in song.drops) { val at = r.bursts.firstOrNull { it > d - 0.1f && it < d + 0.6f }; assertTrue("nothing at $d, but at ${r.bursts}", at != null); at!!
            val before = r.wall(at - 2f, at - 0.1f); val now = r.wall(at + 0.05f, at + 0.35f); assertTrue("before $before, at the drop $now", now > 0.6f && now > 2f * before)
            assertTrue("beams ${r.beams(at, at + 0.3f)}", r.beams(at, at + 0.3f) > 0.8f) }
        assertTrue("${r.most} flashes a second", r.most <= 3)
    }

    @Test fun `the elegant party has it too`() {
        val song = ReplayLab.club(); val r = run(song, ShowState(mode = Mode.PARTY, partyStyle = ELEGANT, brightness = 1f)); val d = song.drops[1]; val at = r.bursts.first { it > d - 0.1f && it < d + 0.6f }
        assertTrue(r.wall(at + 0.05f, at + 0.35f) > 2f * r.wall(at - 2f, at - 0.1f)); assertTrue(r.most <= 3)
    }

    @Test fun `a slow ballad is left in peace`() {
        assertEquals(emptyList<Float>(), run(ReplayLab.songs[2]()).bursts)
    }

    @Test fun `the light runs off and the two panels keep different colours`() {
        val g = Geometry(16); val r = Release(g, 3); r.blow(1f, true); val f = Frame(16); val red = 0xFF0000; val blue = 0x0000FF
        r.paint(f, 1f, red, blue, 0, 1f); assertTrue(f.d.indices.step(3).all { f.d[it] > 0.99f && f.d[it + 2] == 0f }); assertEquals(1f, r.beam, 0.001f)
        repeat(90) { r.step(1f / 60f, 0.5f, true) }; assertEquals(0f, r.beam, 0f); assertTrue(r.open < 0.01f)
        repeat(60) { r.step(1f / 60f, 0.5f, true) }; assertTrue(r.after > 0.9f)
        val w = Frame(16).also { it.d.fill(0.5f) }; r.paint(w, 1f, red, blue, 0, 1f); val a = w.d[0] - w.d[2]; val o = 3 * 16 * (NUM_PROFILES - 1); val b = w.d[o] - w.d[o + 2]; assertTrue("$a $b", a * b < 0f)
        repeat(60) { r.step(1f / 60f, 0.5f, false) }; assertTrue("without the bass nothing of it stays: ${r.after}", r.after < 0.2f)
    }
}
