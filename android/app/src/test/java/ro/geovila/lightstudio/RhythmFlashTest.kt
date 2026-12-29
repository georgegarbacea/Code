package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs

/** Super Sync 2.0 flashes with the song: where it strikes there is light, in the colours of the wall (white belongs to the drops, see [DropWhiteTest]); the heads move from beat to beat. */
class RhythmFlashTest {
    /** Plays bars whose blows are on [on] (0..15) into a [Groove]. */
    private fun Groove.bars(n: Int, bpm: Float, on: Set<Int>, from: Int = 0, noise: Float = 0.6f): Int {
        val fr = 86.13f; var i = (from * 4 * 60f / bpm * fr).toInt(); val r = java.util.Random(3)
        while (true) { val beat = i / fr * bpm / 60f + 0.032f * bpm / 60f; val heard = i / fr * bpm / 60f; if (heard >= (from + n) * 4f) return from + n
            val p = heard * 4f; val slot = Math.floorMod(Math.round(p), 16); val near = abs(p - Math.round(p)) * 15f / bpm
            feed((if (near < 0.012f && slot in on) (if (slot % 4 == 0) 4f else 3f) else 0f) + noise * r.nextFloat(), beat.toInt(), beat % 1f, bpm, false); i++ }
    }
    private fun bits(m: Int) = (0 until 16).filter { m shr (15 - it) and 1 == 1 }.toSet()

    @Test fun theBarIsLearned() {
        val g = Groove(); assertEquals(setOf(0, 2, 4, 6, 8, 10, 12, 14), bits(g.mask)); assertTrue(!g.known)
        val a = setOf(0, 3, 4, 6, 8, 10, 11, 12); var at = g.bars(4, 128f, a); assertTrue(g.known); assertEquals("its own blows", a, bits(g.mask)); assertTrue("strong passages at least as many", bits(g.dense).containsAll(a))
        val b = setOf(0, 2, 4, 5, 8, 9, 12, 14); at = g.bars(5, 128f, b, at); assertEquals("another figure is learned within a few bars", b, bits(g.mask))
        // a bare drum: the eighths fill the bar, the beat is always there
        val c = Groove(); c.bars(4, 128f, setOf(0, 4, 8, 12)); assertEquals(setOf(0, 2, 4, 6, 8, 10, 12, 14), bits(c.mask))
        // counted at half the speed that is felt
        val d = Groove(); d.bars(6, 65f, setOf(0, 2, 4, 6, 8, 10, 12, 14)); assertTrue(d.quick); assertTrue("${bits(d.mask)}", bits(d.mask).containsAll(setOf(0, 4, 8, 12)))
        // nothing is kept from a song that is long over
        repeat(300) { g.feed(0f, 0, 0f, 0f, true) }; assertTrue(!g.known)
    }

    private class Seen(val kicks: Int, val hit: Int, val off: Int, val ups: Int, val fast: Int, val coloured: Float, val whiteTop: Float, val wallDark: Int, val storm: Float, val longest: Float, val dark: Float, val felt: Float, val restWhite: Float, val onBeat: Float, val between: Float)

    private fun look(max: Boolean, cfg: AppConfig, set: Sync2Settings = Sync2Settings()): Seen {
        val s = LabSong("flashes", 128.0, listOf(LabPart("quiet", 16, pad = 0.04f, tune = 0.05f), LabPart("party", 176, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f)))
        val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(set).copy(syncMax = max); val buf = FloatArray(735)
        val up = ArrayList<Float>(); val beatUp = ArrayList<Float>(); var was = 0f; var n = 0; var storm = 0; var col = 0; var litN = 0; var whiteTop = 0f; var wallDark = 0; var on = 0f; var longest = 0f; var darkN = 0; var re = 0.0; var im = 0.0; var sum = 0.0; var rest = 0; var restWhite = 0; val px = FloatArray(2); val py = FloatArray(2); var sp0 = 0f; var n0 = 0; var sp1 = 0f; var n1 = 0; var since = 0
        for (k in 0 until (s.seconds * 60).toInt() - 60) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st); val t = (k + 1) / 60f; if (t < 24f) { was = f.heads.maxOf { it.dimmer }; continue }
            val here = if (max) e.stage2.storm else e.stage2.flash; if (here) storm++; n++; since = if (here) since + 1 else 0
            var d = 0f; f.heads.forEachIndexed { i, h -> val fx = cfg.fixtures[i]; if (n > 1) d += Math.hypot((h.px - px[i]) * fx.panSpanDeg.toDouble(), (h.py - py[i]) * fx.tiltSpanDeg.toDouble()).toFloat() * 30f; px[i] = h.px; py[i] = h.py }
            // the order goes out 80 ms before the head is there, and 60 ms before the beat is heard
            val b = ((t + 0.14f) * 128 / 60) % 1f; if (e.stage2.hard > 0.8f) { if (b < 0.15f || b > 0.85f) { sp0 += d; n0++ } else if (b in 0.35f..0.65f) { sp1 += d; n1++ } }
             val v = f.heads.maxOf { it.dimmer }; if (!here) { was = v; on = 0f; if (v > 0.08f && e.stage2.lull < 0.1f) { rest++; if (f.heads[0].rgb == 0xFFFFFF) restWhite++ }; continue }
            if (v > 0.08f) { litN++; on += 1f / 60f; if (since > 12) longest = maxOf(longest, on); val h = f.heads.maxBy { it.dimmer }; if (h.rgb != 0xFFFFFF) col++ else if (since > 12) whiteTop = maxOf(whiteTop, h.dimmer) } else { on = 0f; darkN++ }
            if (f.preview.d.max() < 0.02f) wallDark++
            if (v > 1.8f * was + 0.04f) { up += t; if (f.heads.all { it.dimmer > 0.08f }) beatUp += t }
            val rise = if (e.stage2.rhythm.fill) 0.0 else maxOf(0f, v - was).toDouble(); val ph = 2 * Math.PI * t * 128 / 60; re += rise * Math.cos(ph); im += rise * Math.sin(ph); sum += rise; was = v }
        // the light is asked for before the beat is heard, by the time it needs to get there
        fun near(x: Float, l: List<Float>, a: Float, b: Float) = l.any { it - x in a..b }
        val inside = s.kicks.filter { k -> k > 24f && up.any { it in k - 0.6f..k } && up.any { it in k..k + 0.6f } }
        val hit = inside.count { near(it, up, -0.09f, 0.045f) }; val off = beatUp.count { u -> !near(u, s.kicks, -0.045f, 0.09f) }; var fast = 0; for (u in up) fast = maxOf(fast, up.count { it in u..u + 1f })
        return Seen(inside.size, hit, off, up.size, fast, col.toFloat() / maxOf(1, litN), whiteTop, wallDark, storm.toFloat() / n, longest, darkN.toFloat() / maxOf(1, darkN + litN), (Math.hypot(re, im) / maxOf(1e-9, sum)).toFloat(), restWhite.toFloat() / maxOf(1, rest), sp0 / maxOf(1, n0), sp1 / maxOf(1, n1))
    }

    @Test fun onTheBlowsOfTheSong() {
        val (max, no, bare, dim) = listOf({ look(true, ReplayLab.named(), ReplayLab.lively) }, { look(false, ReplayLab.named(), ReplayLab.lively) }, { look(true, installedConfig()) }, { look(true, installedConfig(), Sync2Settings(headsWhite = 0)) }).parallelStream().map { it() }.toList()
        for ((n, x) in listOf("max" to max, "no" to no, "bare" to bare, "dim" to dim)) println("SYNC flashes $n: kicks ${x.hit}/${x.kicks} off ${x.off} of ${x.ups} fast ${x.fast} coloured ${x.coloured} white ${x.whiteTop} wall dark ${x.wallDark} on ${x.storm} longest ${x.longest} dark ${x.dark} felt ${x.felt} | between: white ${x.restWhite} | moves on the beat ${x.onBeat} between ${x.between}")
        for (x in listOf(max, bare)) { assertTrue("a flash on every beat: ${x.hit} of ${x.kicks}", x.hit >= x.kicks * 0.93f && x.kicks > 60); assertTrue("both heads together only on a beat: ${x.off} of ${x.ups}", x.off < x.ups * 0.2f)
            assertTrue("never more than was said: ${x.fast}", x.fast in 5..LevelsShow.STORM_A_SECOND.toInt()); assertEquals("the wall is never lost", 0, x.wallDark); assertTrue("short: ${x.longest}", x.longest < 0.2f); assertTrue("dark in between: ${x.dark}", x.dark > 0.4f); assertTrue("the beat is felt: ${x.felt}", x.felt > 0.24f) }
        assertTrue("a strong rhythm alone is no drop: colour, ${max.coloured} ${no.coloured}", max.coloured == 1f && no.coloured == 1f); assertTrue("and in the rest: ${max.restWhite} ${no.restWhite}", max.restWhite == 0f && no.restWhite == 0f)
        for (x in listOf(max, no)) assertTrue("still on the beat, quick in between: ${x.onBeat} ${x.between}", x.between > 1.5f * x.onBeat && x.between > 60f)
        assertTrue("filters nobody has named stay white: that does not drown the wall, also where the bass is strongest: ${bare.whiteTop}", bare.whiteTop in 0.3f..0.45f); assertTrue("${dim.whiteTop}", dim.whiteTop < 0.2f)
        assertTrue("without the consent one on a beat: ${no.fast}", no.fast <= 3); assertTrue("${no.hit} of ${no.kicks}", no.hit >= no.kicks * 0.9f && no.kicks > 40); assertTrue("${no.dark}", no.dark > 0.35f); assertTrue("felt ${no.felt}", no.felt > 0.7f)
    }

    /** The same drum, but far more bass under it: from there on there is more light, and the moment itself is one great blow.  The next time it is a drop that is known. */
    @Test fun theStrongerTheBassTheMoreLight() {
        val s = LabSong("weight", 126.0, listOf(LabPart("start", 16, pad = 0.04f, tune = 0.05f), LabPart("thin", 64, kick = 0.3f, snare = 0.2f, hats = 0.12f, bass = 0.04f, pad = 0.09f, tune = 0.15f), LabPart("full", 96, kick = 0.9f, snare = 0.2f, hats = 0.12f, bass = 0.35f, pad = 0.09f, tune = 0.15f)))
        val x = FloatArray((s.seconds * 44100).toInt()) { s.at(it / 44100.0) }; val at = 80 * 60f / 126f
        listOf(false, true).parallelStream().forEach { max ->
            val e = ShowEngine(ReplayLab.named(), 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state().copy(syncMax = max); val buf = FloatArray(735); val head = FloatArray(2); val wall = FloatArray(2); val n = IntArray(2); var first = 0f; var firstWall = 0f; val guards = List(2) { ReplayLab.Flash(0.05f) }; var arrived = -1f; var drops = 0; var known = 0; val strokes = List(2) { ArrayList<Float>() }
            for (k in 0 until x.size / 735) { x.copyInto(buf, 0, k * 735, (k + 1) * 735); val f = e.step(ReplayLab.DT, an.process(buf), st); val t = (k + 1) / 60f; val d = f.preview.d; val half = FloatArray(2); var mean = 0f
                for (i in d.indices step 3) { val v = maxOf(d[i], d[i + 1], d[i + 2]); half[if (i < d.size / 2) 0 else 1] += v * v; mean += v }; mean /= d.size / 3; if (t > 2f) for (h in 0..1) guards[h].see(t, half[h] / (d.size / 6))
                val h = f.heads.map { it.dimmer / filterLight(it.rgb) / Sync2Settings().colourLight / HeadOptics.flower(e.stage2.poise, it.gobo, it.prism) }.average().toFloat(); val part = if (t in at - 16f..at - 1f) 0 else if (t in at + 4f..at + 34f) 1 else -1; if (part >= 0 && (e.stage2.storm || e.stage2.flash)) { head[part] += h; wall[part] += mean; n[part]++; strokes[part] += h }
                if (t in at..at + 1.2f) { first = maxOf(first, h); firstWall = maxOf(firstWall, mean) }
                if (e.stage2.arrivals != known) { known++; arrived = t - MusicSense.LASTING_S }; drops = e.stage2.drops + e.stage2.surges }
            for (p in 0..1) { head[p] = head[p] / n[p]; wall[p] = wall[p] / n[p] }
            // between the strokes of a weak drum the beams rest in a light of their own: what the bass adds is seen in the strokes
            val top = strokes.map { l -> l.sorted()[l.size * 95 / 100] }
            println("SYNC weight max=$max: heads ${head.toList()} strokes $top wall ${wall.toList()} first blow $first $firstWall, came at ${arrived - at} s, great blows $drops, flashes ${guards.map { it.most() }}")
            assertTrue("heads ${head.toList()} $top", if (max) head[1] > 1.3f * head[0] else top[1] > 1.1f * top[0]); if (max) assertTrue("wall ${wall.toList()}", wall[1] > 1.3f * wall[0]); assertTrue("the first blow: $first $firstWall", first > 0.9f && firstWall > 0.6f)
            assertTrue("the moment is known: $arrived for $at", abs(arrived - at) < 0.8f && known == 1); assertTrue("once: $drops", drops in 1..3); assertTrue("${guards.map { it.most() }}", guards.all { it.most() <= (if (max) LevelsShow.STORM_A_SECOND.toInt() else 3) })
        }
    }

    /** A light that has been on for a while and jumps is a flash like any other: three in a second, whatever was before them. */
    @Test fun aJumpOutOfASteadyLightCounts() {
        for (rest in listOf(0f, 0.03f, 0.15f, 0.4f)) { val g = FlashGuard(); val seen = ReplayLab.Flash(0.2f); val out = ArrayList<Float>()
            for (i in 0 until 600) { val want = if (i < 300) rest * minOf(1f, i / 120f) else if ((i - 300) % 13 < 5) 1f else if ((i - 300) % 13 < 9) 0.3f else 0f; val v = want * g.step(1f / 60f, want); out += v; seen.see(i / 60f, v) }
            assertTrue("$rest: ${seen.most()}", seen.most() <= 3); assertTrue("it still flashes", out.max() > 0.9f) }
    }

    @Test fun theLightOfAWhiteBeam() {
        val l = listOf(0, 60, 100).map { Sync2Settings(headsWhite = it).whiteLight }; assertEquals(0.1f, l[0], 0.01f); assertEquals(0.398f, l[1], 0.01f); assertEquals(1f, l[2], 0.01f)
        assertTrue("a coloured beam does not take the eyes away from the panels either", Sync2Settings().colourLight in 0.5f..0.62f); assertEquals(100, Sync2Settings(headsColour = 400).checked().headsColour)
        assertEquals("the show that follows the music leaves it alone", 20, Sync2Settings(headsWhite = 20).following(1f).headsWhite); assertEquals(100, Sync2Settings(headsWhite = 400).checked().headsWhite)
    }
}
