package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** The panels go with the sound and not with the effect: what is heard says where there is light. */
class SoundFieldTest {
    private fun FloatArray.lit(rows: Int, from: Int, to: Int): Float { var s = 0f; for (c in 0 until NUM_PROFILES) for (r in from until to) { val o = (c * rows + r) * 3; s += max(this[o], max(this[o + 1], this[o + 2])) }; return s / (NUM_PROFILES * (to - from)) }

    /** Bass, voice and cymbals one after the other, each for itself: each lights its own part of the wall, and nothing is lit any more when it is quiet. */
    @Test fun everyPartOfTheSoundHasItsPlace() {
        val g = Geometry(28); val f = SoundField(g); f.hold = SoundField.Plan.FLOOR; val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val r = java.util.Random(3); val buf = FloatArray(735); var hp = 0f; var hw = 0f; val got = Array(3) { FloatArray(3) }; val n = IntArray(3)
        for (k in 0 until 60 * 18) { val t0 = k / 60.0; val what = t0.toInt() / 1 % 3
            for (i in buf.indices) { val t = (k * 735 + i) / 44100.0; val a = t % 0.5; val env = exp(-a * 7); val w = (r.nextFloat() - 0.5f); hp = 0.75f * (hp + w - hw); hw = w
                buf[i] = (0.02 * w + when (what) { 0 -> 0.5 * env * sin(2 * PI * 58 * t); 1 -> 0.25 * env * (sin(2 * PI * 900 * t) + 0.6 * sin(2 * PI * 1350 * t)); else -> 0.8 * env * hp }).toFloat() }
            f.step(1f / 60f, an.process(buf), 0f, 1f, 0.5f); if (t0 > 6 && t0 % 1 > 0.25) { n[what]++; for (z in 0..2) { var s = 0f; val a = intArrayOf(0, 11, 21)[z]; val b = intArrayOf(7, 18, 28)[z]; for (c in 0 until 12) for (q in a until b) s += f.light[c * 28 + q]; got[what][z] += s / (12 * (b - a)) } } }
        for (w in 0..2) for (z in 0..2) got[w][z] /= n[w]; println("SYNC sound on the wall (bottom, middle, top) bass ${got[0].toList()} voice ${got[1].toList()} cymbals ${got[2].toList()}")
        assertTrue("the bass is below", got[0][0] > 1.8f * got[0][1] && got[0][0] > 1.8f * got[0][2]); assertTrue("the voice in the middle", got[1][1] > 1.4f * got[1][0] && got[1][1] > 1.4f * got[1][2]); assertTrue("the cymbals above", got[2][2] > 1.8f * got[2][0] && got[2][2] > 1.4f * got[2][1])
        repeat(120) { f.step(1f / 60f, AudioFeatures(silent = true), 0f, 1f, 0.5f) }; assertTrue("silence is no sound: ${f.parts.max()}", f.parts.max() < 0.02f)
    }

    /** All the ways to lay the sound out have their turn, none comes back while the last six are remembered, and each is a picture with light and dark that stands for as much light as any other. */
    @Test fun everyWayOfLayingItOut() {
        val g = Geometry(28); val f = SoundField(g); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val s = ReplayLab.club(126.0); val buf = FloatArray(735); val rng = java.util.Random(5); val seen = ArrayList<SoundField.Plan>(); val mean = HashMap<SoundField.Plan, FloatArray>()
        for (k in 0 until 60 * 150) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); f.step(1f / 60f, an.process(buf), 0f, 1f, 60f / 126f); if (k % 180 == 179) f.next(rng, (k / 180 % 5) / 4f); if (seen.lastOrNull() != f.plan) seen += f.plan
            assertTrue("${f.plan}", f.light.all { it.isFinite() && it in 0f..3.3f } && f.tone.all { it in 0f..1f }); if (k > 600 && k % 180 > 100) { val m = f.light.average().toFloat(); val v = f.light.map { (it - m) * (it - m) }.average().toFloat(); mean.getOrPut(f.plan) { FloatArray(3) }.let { it[0] += m; it[1] += kotlin.math.sqrt(v) / max(0.1f, m); it[2] += 1f } } }
        println("SYNC ways of the sound (${seen.size} in a row): ${mean.map { "%s %.2f relief %.2f".format(java.util.Locale.US, it.key, it.value[0] / it.value[2], it.value[1] / it.value[2]) }}")
        assertEquals("all of them", SoundField.Plan.entries.size, seen.distinct().size); for (i in seen.indices) assertTrue("${seen[i]} again too soon", seen[i] !in seen.subList(max(0, i - 6), i))
        val m = mean.mapValues { it.value[0] / it.value[2] to it.value[1] / it.value[2] }; assertTrue("as bright as any other: $m", m.values.all { it.first in 0.6f..1.35f }); assertTrue("light and dark: $m", m.values.all { it.second > 0.22f } && m.values.map { it.second }.average() > 0.45)
    }

    /** Through the whole app, with one effect as with another: bars of bass light the wall from below, bars of cymbals from above. */
    @Test fun theWallGoesWithTheSoundWhateverRuns() {
        val s = LabSong("bass and cymbals by turns", 120.0, listOf(LabPart("start", 32, kick = 0.9f, bass = 0.3f, hats = 0.3f, tune = 0.1f)) + (0 until 20).map { if (it % 2 == 0) LabPart("low", 8, kick = 0.95f, bass = 0.4f, pad = 0f, tune = 0f) else LabPart("high", 8, hats = 0.9f, pad = 0.02f, tune = 0f) })
        val got = (1..4).toList().parallelStream().map { seed -> val e = ShowEngine(ReplayLab.named(), seed); e.stage2.sound.hold = SoundField.Plan.FLOOR; val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(); val x = FloatArray(735); val song = LabSong(s.name, s.bpm, s.parts); val r = Array(2) { FloatArray(3) }; val by = HashSet<String>()
            for (k in 0 until (60 * song.seconds).toInt() - 60) { for (i in x.indices) x[i] = song.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(x), st); val t = k / 60.0; val p = song.partAt(t).name; if (t < 24 || p == "start" || e.stage2.sound.amount < 0.6f || song.partAt((t - 1.0).coerceAtLeast(0.0)).name != p) continue
                val rows = f.preview.rows; val d = f.preview.d; val q = r[if (p == "low") 0 else 1]; q[0] += d.lit(rows, 0, rows / 3); q[1] += d.lit(rows, rows - rows / 3, rows); q[2] += 1f; by += e.stage2.base.effectId }
            Triple(r[0][0] / r[0][1], r[1][0] / r[1][1], by.toList()) }.toList()
        println("SYNC wall below against above: ${got.map { "bass %.2f cymbals %.2f with %s".format(java.util.Locale.US, it.first, it.second, it.third) }}"); assertTrue("$got", got.all { it.first > 1.1f * it.second } && got.map { it.first / it.second }.average() > 1.5)
    }

    /** The song is over: no stroke by the clock any more, neither on the wall nor from the heads, whether the greatest effects are allowed or not; and when the band only stops for two beats the light stops with it and is there again with the first stroke. */
    @Test fun theLightStopsWithTheSong() {
        val strong = LabPart("all", 128, kick = 0.95f, snare = 0.3f, hats = 0.15f, bass = 0.3f, pad = 0.09f, tune = 0.15f); val gap = LabPart("stop", 2, pad = 0f, tune = 0f, noise = 0.004f); val tail = LabPart("tail", 10, pad = 0.006f, tune = 0f, noise = 0.004f)
        val r = listOf(false, true).parallelStream().map { mx -> val s = LabSong("stops", 132.0, listOf(LabPart("start", 16, kick = 0.6f, pad = 0.06f), strong, gap, strong, tail)); val e = ShowEngine(ReplayLab.named(), 9); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state().copy(syncMax = mx); val x = FloatArray(735)
            val stop = s.from[2]; val back = s.from[3]; val end = s.from[4]; var before = 0f; var bn = 0; var inGap = 9f; var again = 9f; var after = 0f; var ups = 0; var was = 0f; var hw = 0f; var stormy = 0; var stormWas = 0
            for (k in 0 until (60 * (end + 3.5)).toInt()) { for (i in x.indices) x[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(x), st); val t = k / 60.0; val d = f.preview.d; val v = d.lit(f.preview.rows, 0, f.preview.rows); val h = f.heads.maxOf { it.dimmer }
                if (t in stop - 8..stop) { before += v; bn++ }; if (t in back - 0.25..back) inGap = minOf(inGap, v); if (t > back && v > 0.7f * before / bn) again = minOf(again, (t - back).toFloat()); if (t > end - 6 && t < end && e.stage2.storm) stormWas++
                if (t > end + 0.8) { after = max(after, v); if (v > was + 0.06f || h > hw + 0.12f) ups++; if (e.stage2.storm || e.stage2.flash) stormy++ }; was = v; hw = h }
            println("SYNC the end (max $mx): before ${before / bn}, in the stop $inGap, back after $again s, after the end at most $after, $ups strokes, storm before ${stormWas / 60f} s, after ${stormy / 60f} s"); floatArrayOf(before / bn, inGap, again, after, ups.toFloat(), stormy.toFloat()) }.toList()
        for (q in r) { assertTrue("dark when the band stops: ${q[1]} of ${q[0]}", q[1] < 0.5f * q[0]); assertTrue("back at once: ${q[2]} s", q[2] < 0.3f); assertTrue("nothing beats after the end: ${q.toList()}", q[4] == 0f && q[5] == 0f && q[3] < 0.45f * q[0]) }
    }

    /** While they rest the beams have a light of their own; how much, one slider says; and the strokes of a strong passage stay above it. */
    @Test fun theFlowerHasLightEnough() {
        fun song() = LabSong("soft, then strong", 100.0, listOf(LabPart("soft", 72, kick = 0.25f, pad = 0.09f, tune = 0.15f, pattern = floatArrayOf(0f, 2f)), LabPart("strong", 72, kick = 0.95f, snare = 0.35f, hats = 0.15f, bass = 0.3f, pad = 0.09f, tune = 0.15f)))
        val r = listOf(20, 60, 100).parallelStream().map { n -> val s = song(); val e = ShowEngine(ReplayLab.named(), 4); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(Sync2Settings(headsRest = n)); val x = FloatArray(735); var rest = 0f; var rn = 0; val strokes = ArrayList<Float>(); var wall = 0f
            for (k in 0 until (60 * s.seconds).toInt() - 30) { for (i in x.indices) x[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(x), st); val t = k / 60.0; val h = f.heads.maxOf { it.dimmer }; if (t > 12 && t < s.from[1] - 1 && e.stage2.poise > 0.7f) { rest += h; rn++; wall += f.preview.d.lit(f.preview.rows, 0, f.preview.rows) }; if (t > s.from[1] + 14) strokes += h }
            floatArrayOf(rest / max(1, rn), strokes.sorted()[strokes.size * 97 / 100], rn / 60f, wall / max(1, rn)) }.toList()
        println("SYNC the flower: light at 20, 60, 100 ${r.map { it[0] }}, strokes of a strong passage ${r.map { it[1] }}, seconds of rest ${r.map { it[2] }}, wall ${r.map { it[3] }}")
        assertTrue("seen from the dance floor: ${r[1][0]}", r[1][0] in 0.22f..0.42f); assertTrue("the slider: ${r.map { it[0] }}", r[0][0] < 0.65f * r[1][0] && r[2][0] > 1.3f * r[1][0]); assertTrue("a stroke is more: ${r[1][1]}", r[1][1] > 1.25f * r[1][0])
        assertEquals(1f, Sync2Settings().restLight, 1e-3f); assertEquals(100, Sync2Settings(headsRest = 400).checked().headsRest)
        // a full turn of the flower takes between eight and twenty seconds: slow enough to be looked at, quick enough to be seen turning
        for (q in 0..10) { val turn = 0.28f + 0.042f * q; assertTrue("${1f / HeadOptics.rounds(turn)} s", 1f / HeadOptics.rounds(turn) in 7.5f..20f) }
    }

    /** The same song may be counted at 65 or at 130: as long as it has strokes for the quicker one it is as strong as before. */
    @Test fun halfTheCountIsNotHalfTheEnergy() {
        assertEquals(130f, MusicSense.counted(65f, 2.4f, -0.5f), 0.5f); assertEquals("few strokes", 65f, MusicSense.counted(65f, 1.2f, -0.5f), 0.5f); assertEquals("a piano is no band", 65f, MusicSense.counted(65f, 2.8f, -4.3f), 0.5f); assertEquals(130f, MusicSense.counted(130f, 1.2f, -9f), 0.5f)
        var was = 0f; for (i in 0..40) { val v = MusicSense.counted(65f, 1.2f + i * 0.03f, -0.5f); assertTrue("no step", v >= was && (was == 0f || v - was < 8f)); was = v }
    }
}
