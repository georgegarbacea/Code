package ro.geovila.lightstudio

import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** No kinds of songs: the wall and the heads go as strongly as the music beats at this moment, a little or a lot, and back again. */
class ForceTest {
    private class Second(val force: Float, val way: Float, val wall: Float, val light: Float, val lull: Float)

    /** Every second of a song: the force of its rhythm, how fast the heads go, and how much the wall changes and shines. */
    private fun play(s: LabSong, seed: Int = 6, set: Sync2Settings = ReplayLab.lively): List<Second> {
        val cfg = ReplayLab.named(); val e = ShowEngine(cfg, seed); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(set); val buf = FloatArray(735); val px = FloatArray(2); val py = FloatArray(2); var was = FloatArray(0); val out = ArrayList<Second>(); val sum = FloatArray(5)
        for (k in 0 until (s.seconds * 60).toInt() - 1) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st)
            var g = 0f; f.heads.forEachIndexed { i, h -> g = max(g, hypot((h.px - px[i]) * cfg.fixtures[i].panSpanDeg, (h.py - py[i]) * cfg.fixtures[i].tiltSpanDeg) * 60f); px[i] = h.px; py[i] = h.py }
            val d = f.preview.d; val v = FloatArray(d.size / 3) { max(d[it * 3], max(d[it * 3 + 1], d[it * 3 + 2])) }; var c = 0f; if (was.size == v.size) for (i in v.indices) c += abs(v[i] - was[i]) / v.size; was = v
            sum[0] += e.stage2.force; sum[1] += if (k == 0) 0f else g; sum[2] += c * 60f; sum[3] += v.average().toFloat(); sum[4] += e.stage2.lull
            if (k % 60 == 59) { out += Second(sum[0] / 60, sum[1] / 60, sum[2] / 60, sum[3] / 60, sum[4] / 60); sum.fill(0f) } }
        return out
    }
    private fun List<Second>.of(from: Double, to: Double, v: (Second) -> Float) = subList(from.toInt(), minOf(to.toInt(), size)).map(v).average().toFloat()
    private fun full(name: String, beats: Int, much: Float = 1f) = LabPart(name, beats, kick = 0.9f * much, snare = 0.25f * much, hats = 0.12f * much, bass = 0.3f * much, pad = 0.09f, tune = 0.15f)
    private fun soft(name: String, beats: Int) = LabPart(name, beats, pad = 0.08f, tune = 0.14f)

    /** Soft, strong, soft and strong again inside one song: everything goes along, within seconds, and nobody has to say what kind of song it is. */
    @Test fun insideOneSong() {
        val s = LabSong("both", 120.0, listOf(soft("verse", 48), full("chorus", 64), soft("verse", 48), full("chorus", 64))); val x = play(s)          // 24 s, 32 s, 24 s, 32 s
        println("SYNC force by the second: ${x.map { (100 * it.force).toInt() }}"); println("SYNC heads by the second: ${x.map { it.way.toInt() }}")
        val up = listOf(24, 80).map { at -> (at until at + 12).first { x[it].force > 0.6f } - at }; val down = (56 until 70).first { x[it].force < 0.2f } - 56
        println("SYNC force: strong after $up s, soft after $down s; heads ${x.of(12.0, 24.0) { it.way }} ${x.of(30.0, 56.0) { it.way }} ${x.of(60.0, 80.0) { it.way }} ${x.of(86.0, 111.0) { it.way }}; wall ${x.of(12.0, 24.0) { it.wall }} ${x.of(30.0, 56.0) { it.wall }} ${x.of(60.0, 80.0) { it.wall }} ${x.of(86.0, 111.0) { it.wall }}")
        assertTrue("strong within five seconds: $up", up.all { it <= 5 }); assertTrue("and soft again within three: $down", down <= 3)
        for ((v, c) in listOf((12.0 to 24.0) to (30.0 to 56.0), (60.0 to 80.0) to (86.0 to 111.0))) {
            val a = x.of(v.first, v.second) { it.way }; val b = x.of(c.first, c.second) { it.way }; assertTrue("the heads stroll and dance: $a $b", a < 20f && b > 35f && b > 3f * a)
            val p = x.of(v.first, v.second) { it.wall }; val q = x.of(c.first, c.second) { it.wall }; assertTrue("so does the wall: $p $q", q > 2.5f * p)
            val l = x.of(v.first, v.second) { it.light }; val m = x.of(c.first, c.second) { it.light }; assertTrue("and there is more light: $l $m", m > 1.3f * l) }
    }

    /**
     * A knob and not a switch: the same song with a rarer drum gives less of everything.  How loud the drum is against the voice does not count:
     * through the microphone of a phone the bass of a club weighs no more (-6 to -1 dB) than that of a quiet drum here.
     */
    @Test fun itIsAKnob() {
        val got = listOf(0, 1, 2, 4).parallelStream().map { much -> val s = LabSong("much $much", 116.0, listOf(if (much == 0) soft("all", 96) else LabPart("all", 96, kick = 0.5f, snare = if (much > 2) 0.2f else 0f, hats = if (much > 2) 0.1f else 0f, bass = 0.1f, pad = 0.09f, tune = 0.15f, pattern = FloatArray(much) { it * 4f / much })))
            // several songs of chance: which picture and which figure it is must not decide
            val x = listOf(6, 7, 8).map { play(s, it) }; floatArrayOf(x.map { it.of(12.0, 47.0) { q -> q.force } }.average().toFloat(), x.map { it.of(12.0, 47.0) { q -> q.way } }.average().toFloat(), x.map { it.of(12.0, 47.0) { q -> q.wall } }.average().toFloat()) }.toList()
        println("SYNC knob (force, heads °/s, wall): ${got.map { it.toList() }}")
        for (i in 0..2) { assertTrue("$i force", got[i + 1][0] >= got[i][0] - 0.02f); assertTrue("$i heads", got[i + 1][1] > 0.6f * got[i][1]); assertTrue("$i wall", got[i + 1][2] > 0.8f * got[i][2]) }
        assertTrue("from nothing to all: ${got.map { it[0] }}", got[0][0] < 0.1f && got[3][0] > 0.8f && got[3][1] > 4f * got[0][1])
        assertTrue("and something between them: ${got.map { it[0] }}", got.any { it[0] in 0.12f..0.88f })
    }

    /** Many hands and many voices strike all the time, but nobody dances to them. */
    @Test fun applauseIsNoRhythm() {
        val got = listOf(LabPart("claps", 80, pad = 0f, tune = 0f, claps = 0.5f), LabPart("talk", 80, pad = 0f, tune = 0f, talk = 0.6f), LabPart("noise", 80, pad = 0f, tune = 0f, noise = 0.1f)).parallelStream().map { p -> val x = play(LabSong(p.name, 100.0, listOf(p))); p.name to (x.of(12.0, 47.0) { it.force } to x.of(12.0, 47.0) { it.way }) }.toList()
        println("SYNC no rhythm (force, °/s): $got"); assertTrue("$got", got.all { it.second.first < 0.3f && it.second.second < 35f })
    }
}
