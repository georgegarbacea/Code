package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/** A song has to earn its speed: one that is sung freely stays soft from the first to the last second, whatever its count; and then the light goes with the voice and the chords. */
class SoftSongTest {
    private val fourths = intArrayOf(45, 41, 48, 43); private val third = intArrayOf(3, 4, 4, 4)          // Am F C G
    private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)

    /**
     * A singer whom the band follows, as on a stage: every beat comes a little early or late, the bass drum plays what it likes, and the voice swells
     * in phrases of two bars. [heavy] = the bass weighs as much as in a club, so that nothing but the freedom of the drum tells them apart.
     */
    private inner class Free(bpm: Double, val seconds: Double, seed: Int, val heavy: Boolean = true) { private val r = Random(seed); private val nz = Random(seed + 1); private val beats = ArrayList<Double>(); private val kicks = ArrayList<Double>(); private val hard = ArrayList<Double>(); val chordAt = ArrayList<Double>(); private var bi = 0; private var ki = 0; private var ph = 0.0
        init { var t = 0.0; var i = 0; while (t < seconds + 3) { beats += t; if (i % 4 == 0) chordAt += t; val s = 60 / bpm * (1 + 0.05 * sin(i * 0.37) + 0.05 * (r.nextDouble() - 0.5)); if (t > 8) { if (i % 4 == 0 || r.nextFloat() < 0.35f) { kicks += t; hard += 0.6 + 0.4 * r.nextDouble() }; if (r.nextFloat() < 0.5f) { kicks += t + s * (0.3 + 0.45 * r.nextDouble()); hard += 0.3 + 0.7 * r.nextDouble() } }; t += s; i++ } }
        /** How strong the voice is, 0..1. */
        fun voice(t: Double) = (0.5 - 0.5 * kotlin.math.cos(2 * PI * t / 7.3)).pow(1.3)
        fun at(t: Double): Float { while (bi + 1 < beats.size && beats[bi + 1] <= t) bi++; while (ki + 1 < kicks.size && kicks[ki + 1] <= t) ki++
            val c = bi / 4 % 4; val a = t - beats[bi]; var v = 0.0
            for (k in intArrayOf(12, 12 + third[c], 19, 24)) for (h in 1..4) v += 0.09 / h * sin(2 * PI * hz(fourths[c] + k) * h * t) * (0.4 + 0.6 * exp(-a * 3)) * min(1.0, a * 200)
            val low = if (heavy) 0.42 else 0.1; for (h in 1..2) v += low / h / h * sin(2 * PI * hz(fourths[c] - 12) * h * t)
            val k = t - kicks[ki]; if (k in 0.0..0.4) v += (if (heavy) 0.7 else 0.3) * hard[ki] * sin(2 * PI * (48 * k + 2 * (1 - exp(-k * 30)))) * exp(-k * 11)
            val n = 69 + intArrayOf(0, 3, 7, 5)[(t / 0.9).toInt() % 4]; ph += hz(n) * (1 + 0.01 * sin(2 * PI * 5.5 * t)) / 44100; for (h in 1..6) v += 0.34 * voice(t) / h * sin(2 * PI * ph * h)
            return tanh(v * 0.6 + 0.006 * (nz.nextFloat() - 0.5)).toFloat() } }

    private class Seen(val travel: Float, val peak: Float, val storm: Int, val drops: Int, val slow: Float, val wall: FloatArray, val beam: FloatArray, val chords: Int, val moves: Int, val drive: Float, val jumps: Int, val colour: Float)
    private fun play(at: (Double) -> Float, seconds: Double, keep: ScoreKeeper? = null, set: (ShowState) -> ShowState = { it }, each: (ShowEngine, Double) -> Unit = { _, _ -> }): Seen {
        val cfg = ReplayLab.named(); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = set(ReplayLab.state().copy(syncMax = true)); val buf = FloatArray(735); val px = FloatArray(2); val py = FloatArray(2); val n = (seconds * 60).toInt() - 1
        var way = 0f; val fast = ArrayList<Float>(); var storm = 0; var slow = 0f; val wall = FloatArray(n); val beam = FloatArray(n); val moves = HashSet<String>(); var jumps = 0; val was = FloatArray(3); var shift = 0f; var arr = 0; var dr = 0
        for (k in 0 until n) { val t = k / 60.0; for (i in buf.indices) buf[i] = at((k * 735L + i) / 44100.0); val a = an.process(buf)
            if (keep != null) { e.score = keep.step(a, ReplayLab.DT); keep.mood(e.stage2.sense.drive, ReplayLab.DT); if (k % 60 == 0 && keep.playing == null) keep.search() }
            each(e, t); val f = e.step(ReplayLab.DT, a, st); val s = e.stage2
            if (keep != null) { if (s.arrivals != arr) { arr = s.arrivals; keep.dropHeard(MusicSense.LASTING_S) }; if (s.drops != dr) { dr = s.drops; keep.dropHeard() } }
            val d = f.preview.d; var l = 0f; val c = FloatArray(3); for (i in d.indices step 3) { l += max(d[i], max(d[i + 1], d[i + 2])); for (ch in 0..2) c[ch] += d[i + ch] }; wall[k] = l / (d.size / 3); beam[k] = f.heads.maxOf { it.dimmer }; if (k > 0 && abs(wall[k] - wall[k - 1]) > 0.08f) jumps++
            var go = 0f; f.heads.forEachIndexed { i, h -> go = max(go, hypot((h.px - px[i]) * cfg.fixtures[i].panSpanDeg, (h.py - py[i]) * cfg.fixtures[i].tiltSpanDeg) * 60f); px[i] = h.px; py[i] = h.py }
            if (t > 3) { way += go; fast += go; slow += s.slow }; if (s.storm) storm++; moves += s.heads.move.name; shift += c.indices.sumOf { abs(c[it] - was[it]).toDouble() }.toFloat(); c.copyInto(was) }
        return Seen(way / fast.size, fast.sorted()[fast.size * 99 / 100], storm, e.stage2.drops, slow / fast.size, wall, beam, e.stage2.chords, moves.size, e.stage2.sense.drive, jumps, shift) }

    private fun corr(a: FloatArray, b: FloatArray, lag: Int): Float { val n = a.size - lag; var ma = 0.0; var mb = 0.0; for (i in 0 until n) { ma += a[i]; mb += b[i + lag] }; ma /= n; mb /= n; var s = 0.0; var p = 0.0; var q = 0.0; for (i in 0 until n) { val u = a[i] - ma; val v = b[i + lag] - mb; s += u * v; p += u * u; q += v * v }; return (s / sqrt(p * q + 1e-12)).toFloat() }

    @Test fun whoSingsFreelyIsNotDancedTo() {
        val songs = listOf(Free(65.0, 75.0, 3), Free(98.0, 75.0, 4), Free(124.0, 75.0, 5), Free(116.0, 75.0, 6, heavy = false)); val club = ReplayLab.club(); val out = arrayOfNulls<Seen>(5)
        (0..4).toList().parallelStream().forEach { i -> out[i] = if (i < 4) play(songs[i]::at, songs[i].seconds, set = { if (i % 2 == 1) it.copy(sync2 = ReplayLab.lively) else it }) else play(club::at, 62.0, set = { it.copy(sync2 = ReplayLab.lively) }) }
        val dance = out[4]!!
        for ((i, x) in out.withIndex()) { x!!; println("SYNC soft song ${if (i < 4) "free $i" else "club"}: heads %.0f°/s (99%% under %.0f) slow %.2f drive %.2f storm %d drops %d chords %d moves %d jumps %d".format(java.util.Locale.US, x.travel, x.peak, x.slow, x.drive, x.storm, x.drops, x.chords, x.moves, x.jumps)) }
        for ((i, x) in out.take(4).withIndex()) { x!!
            assertTrue("$i: soft from the first second: ${x.slow}", x.slow > 0.9f); assertEquals("$i: no storm, though it is allowed", 0, x.storm); assertEquals("$i: no drop", 0, x.drops)
            assertTrue("$i: slowly, but they do move: ${x.travel} ${x.peak}", x.travel in 2.5f..25f && x.peak < 60f); assertTrue("$i: ${x.moves}", x.moves >= 3); assertTrue("$i: nothing jumps: ${x.jumps}, dancing ${dance.jumps}", x.jumps < 0.1f * dance.jumps) }
        assertTrue("dance music has earned it: ${dance.drive} ${dance.travel} ${dance.storm}", dance.drive > 0.7f && dance.travel > 45f && dance.storm > 300)
    }

    /** Phrase by phrase: without the flicker of the picture and without what changes from one picture to the next. */
    private fun phrases(x: FloatArray): FloatArray { fun mean(half: Int): FloatArray { val c = DoubleArray(x.size + 1); for (i in x.indices) c[i + 1] = c[i] + x[i]; return FloatArray(x.size) { val a = max(0, it - half); val b = min(x.size, it + half + 1); ((c[b] - c[a]) / (b - a)).toFloat() } }; val a = mean(18); val b = mean(480); return FloatArray(x.size) { a[it] - b[it] } }

    @Test fun theLightGoesWithTheVoiceAndTheChords() {
        val x = Free(68.0, 80.0, 9); val s = play(x::at, x.seconds); val from = 15 * 60; val v = phrases(FloatArray(s.wall.size) { x.voice(it / 60.0).toFloat() }).copyOfRange(from, s.wall.size); val wall = phrases(s.wall).copyOfRange(from, s.wall.size); val beam = phrases(s.beam).copyOfRange(from, s.beam.size)
        val lags = 0..60 step 6; val w = lags.maxByOrNull { corr(v, wall, it) }!!; val h = lags.maxByOrNull { corr(v, beam, it) }!!
        println("SYNC with the voice: wall %.2f after %.1f s, beams %.2f after %.1f s; chords %d of %d".format(java.util.Locale.US, corr(v, wall, w), w / 60f, corr(v, beam, h), h / 60f, s.chords, x.chordAt.count { it < 80 }))
        assertTrue("${corr(v, wall, w)} after $w", corr(v, wall, w) > 0.2f && w <= 48); assertTrue("${corr(v, beam, h)} after $h, ${corr(v, beam, 24)} within 0.4 s", corr(v, beam, 24) > 0.5f && h <= 48)          // the top of it is flat: what counts is that it is there soon
        assertTrue("most of the chords are heard: ${s.chords}", s.chords in 14..30)
    }

    @Test fun theHarmonyIsHeard() {
        val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val x = Free(60.0, 48.0, 12); val buf = FloatArray(735); val roots = intArrayOf(12 + 9, 5, 0, 7); var right = 0; var n = 0; var bar = 0          // Am F C G
        for (k in 0 until 47 * 60) { val t = k / 60.0; for (i in buf.indices) buf[i] = x.at((k * 735L + i) / 44100.0); val a = an.process(buf); while (x.chordAt[bar + 1] <= t) bar++; if (t > 3 && t - x.chordAt[bar] > 1.2) { n++; if (a.chord == roots[bar % 4]) right++ } }
        println("SYNC harmony right %.0f%%".format(100f * right / n)); assertTrue("${100 * right / n} %", right > 0.75f * n)
    }

    /** What was taken for a drop once, by an older version or by mistake, is not played again in a song that has no drum to dance to, and is forgotten. */
    @Test fun aSoftSongHasNoDropsToRemember() {
        var now = 10L; val keep = ScoreKeeper { ++now }; val first = Free(76.0, 70.0, 21); play(first::at, first.seconds, keep); keep.end()
        val s = keep.scores.single(); assertTrue("a soft one: ${s.drive}", s.drive in 0..SongScore.SOFT); assertEquals(0, s.drops.size)
        for (old in listOf(s.with(drops = intArrayOf(38_000, 52_000)), s.with(drops = intArrayOf(38_000, 52_000), drive = -1))) { keep.load(listOf(SongScore.of(old.bytes())!!))
            val again = Free(76.0, 70.0, 21); var known = 0; val x = play(again::at, again.seconds, keep) { e, _ -> if (e.score?.sure == true) known++ }; keep.end()
            assertTrue("it was recognised: $known", known > 25 * 60); assertEquals("no drop, though its score has two", 0, x.drops); assertEquals(0, x.storm)
            assertEquals("and the score has none any more", 0, keep.scores.single().drops.size) }
        val club = ReplayLab.club(); val book = ScoreKeeper { ++now }; play(club::at, 62.0, book); book.end(); assertTrue("dance music: ${book.scores.single().drive}", book.scores.single().drive > 30)
    }

    @Test fun whatTheOwnerSaysAboutASongIsKept() {
        var now = 10L; val keep = ScoreKeeper { ++now }; val club = ReplayLab.club()
        val x = play(club::at, 62.0, keep) { e, t -> if (t in 5.0..5.01) { e.stage2.wish = -1; keep.wish(-1) } }; keep.end(); assertEquals("softly, because somebody said so", 0, x.storm); assertEquals(0, x.drops)
        val s = SongScore.of(keep.scores.single().bytes())!!; assertEquals(-1, s.wish); keep.load(listOf(s))
        val again = ReplayLab.club(); var soft = 0f; var n = 0; val y = play(again::at, 62.0, keep) { e, t -> if (t > 40) { soft += e.stage2.slow; n++ } }; assertEquals("and the next time without a word", 0, y.storm); assertTrue("${soft / n}", soft / n > 0.95f)
        keep.wish(0); assertEquals("until it is taken back", 0, keep.scores.single().wish)
        // the files of older versions end before these two numbers
        val old = s.with(strong = ByteArray(0), swell = ByteArray(0), low = IntArray(0), lowF = ByteArray(0)).bytes().let { it.copyOf(it.size - 2) }; val o = SongScore.of(old)!!; assertEquals(-1, o.drive); assertEquals(0, o.wish); assertTrue(o.print.contentEquals(s.print))
    }
}
