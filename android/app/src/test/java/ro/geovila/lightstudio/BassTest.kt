package ro.geovila.lightstudio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Every stroke of the bass is heard and seen, on the beat or beside it, in a strong song and in a soft one; and one clock carries panels and heads. */
class BassTest {
    // ------------------------------------------------------------------ the ear

    /** Bass notes at uneven moments over a chord that never stops. */
    private fun notes(at: List<Double>, hz: Double, fall: Double, vol: Double, sec: Int) = FloatArray(44100 * sec) { i -> val t = i / 44100.0; var v = 0.05 * sin(2 * PI * 330 * t) + 0.05 * sin(2 * PI * 415 * t)
        val k = at.indexOfLast { it <= t }; if (k >= 0) { val a = t - at[k]; v += 0.4 * (if (k % 3 == 1) 0.75 else 1.0) * sin(2 * PI * hz * a) * exp(-a * fall) * minOf(1.0, a / 0.004) }; (v * vol).toFloat() }

    @Test fun everyStrokeIsHeardAtAnyVolume() {
        val r = java.util.Random(4); val at = ArrayList<Double>(); var t = 1.0; while (t < 38) { at += t; t += 0.34 + 0.6 * r.nextDouble() }
        for ((hz, fall) in listOf(55.0 to 9.0, 82.0 to 6.0, 110.0 to 8.0)) for (vol in listOf(1.0, 0.08)) {
            val x = notes(at, hz, fall, vol, 40); val ear = BassEar(44100); val got = ArrayList<Pair<Float, Float>>(); var n = 0; val c = FloatArray(512)
            for (k in 0 until x.size / 512) { System.arraycopy(x, k * 512, c, 0, 512); val end = (k + 1) * 512 / 44100f; ear.feed(c, end, false); if (ear.hits != n) { n = ear.hits; got += end to ear.at } }
            val seen = at.drop(3).count { a -> got.any { abs(it.second - a) < 0.045 } }; val late = at.drop(3).mapNotNull { a -> got.firstOrNull { abs(it.second - a) < 0.045 }?.let { it.first - a } }.average()
            println("SYNC bass ear $hz Hz x$vol: $seen of ${at.size - 3}, known after ${(1000 * late).toInt()} ms, ${got.size} in all"); assertTrue("$hz $vol: $seen of ${at.size - 3}", seen >= 0.97 * (at.size - 3)); assertTrue("$late", late < 0.05); assertTrue("none that is not there: ${got.size}", got.size <= at.size * 1.1)
        }
    }

    @Test fun silenceAndAHummingRoomHaveNoStrokes() {
        val r = java.util.Random(3); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -50f }; val b = FloatArray(735); repeat(60 * 20) { k -> for (i in b.indices) b[i] = (0.002 * r.nextGaussian() + 0.001 * sin(2 * PI * 50 * (k * 735 + i) / 44100)).toFloat(); an.process(b) }
        assertEquals(0, an.features.low!!.hits); assertEquals(0f, an.features.low!!.body, 0.01f)
    }

    // ------------------------------------------------------------------ the light

    private class Seen(val share: Float, val beside: Float, val flashes: Int, val way: Float, val known: Float, val answered: Int, val stage: Float, val onBeat: Float, val between: Float)          // of the strokes on the beats and of those between them, how many are a flash and not only a glimmer
    private fun play(s: LabSong, set: Sync2Settings = Sync2Settings(), keeper: ScoreKeeper? = null, from: Float = 12f): Seen {
        val cfg = ReplayLab.named(); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(set); val buf = FloatArray(735); val light = ArrayList<Float>(); val eye = List(2) { ReplayLab.Flash(0.05f) }; val px = FloatArray(2); val py = FloatArray(2); val way = ArrayList<Float>(); var heart = 0; var most = 0f
        val n = (s.seconds * 60).toInt() - 1
        for (k in 0 until n) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val a = an.process(buf); val c = keeper?.step(a, ReplayLab.DT); if (keeper != null && k % 60 == 0 && keeper.playing == null) keeper.search(); e.score = c; if (c != null) heart++
            val f = e.step(ReplayLab.DT, a, st); keeper?.mood(e.stage2.sense.drive, ReplayLab.DT, e.stage2.sense.force, e.stage2.sense.rise); val d = f.preview.d; var v = 0f; val half = FloatArray(2); for (i in d.indices step 3) { val x = max(d[i], max(d[i + 1], d[i + 2])); v += x; half[if (i < d.size / 2) 0 else 1] += x * x }
            light += v / (d.size / 3); if (k > 120) for (h in 0..1) eye[h].see(k / 60f, half[h] / (d.size / 6)); most = max(most, e.stage2.stage.bassImpact)
            f.heads.forEachIndexed { i, h -> way += hypot((h.px - px[i]) * cfg.fixtures[i].panSpanDeg, (h.py - py[i]) * cfg.fixtures[i].tiltSpanDeg) * 60f; px[i] = h.px; py[i] = h.py } }
        keeper?.end()
        fun up(t: Float): Boolean { val i = (t * 60).toInt(); return (i - 3..i + 7).any { j -> j in 5 until light.size && light[j] - (j - 5..j).minOf { light[it] } > max(0.02f, 0.12f * light[j]) } }
        val k = s.kicks.filter { it > from && it < s.seconds - 2 }; val other = k.zipWithNext().filter { it.second - it.first > 0.45f }.map { it.first + 0.6f * (it.second - it.first) }
        val (on, off) = k.partition { t -> s.beats.any { abs(it - t) < 0.02f } }; fun flash(t: Float): Boolean { val i = (t * 60).toInt(); return (i - 3..i + 7).any { j -> j in 5 until light.size && light[j] - (j - 5..j).minOf { light[it] } > 0.15f } }; fun part(l: List<Float>) = if (l.isEmpty()) 0f else l.count { flash(it) } / l.size.toFloat()
        return Seen(k.count { up(it) } / k.size.toFloat(), if (other.isEmpty()) 0f else other.count { up(it) } / other.size.toFloat(), eye.maxOf { it.most() }, way.drop(1200).sorted().let { it[it.size / 2] }, heart / n.toFloat(), e.stage2.answered, most, part(on), part(off))
    }
    private fun club() = LabSong("beside", 124.0, listOf(LabPart("a", 16, pad = 0.05f, tune = 0.06f), LabPart("b", 128, kick = 0.9f, snare = 0.2f, hats = 0.1f, pad = 0.07f, tune = 0.12f, pattern = floatArrayOf(0f, 1.5f, 2f, 3.25f))))
    private fun ballad() = LabSong("ballad", 66.0, listOf(LabPart("a", 12, pad = 0.05f, tune = 0.1f), LabPart("b", 72, kick = 0.4f, snare = 0.06f, pad = 0.07f, tune = 0.14f, pattern = floatArrayOf(0f, 1.5f, 2f, 3.5f))))

    @Test fun theLightAnswersEveryStroke() {
        var id = 5L; val k = ScoreKeeper { ++id }; val r = listOf({ play(club()) }, { play(ballad()) }, { play(ballad(), keeper = k); play(ballad(), keeper = k, from = 14f) }).parallelStream().map { it() }.toList()
        for ((n, x) in listOf("beside the beat", "ballad", "ballad known").zip(r)) println("SYNC bass seen $n: ${(100 * x.share).toInt()} %, between them ${(100 * x.beside).toInt()} %, flashes ${x.flashes}, heads ${x.way.toInt()} °/s, known ${x.known}")
        assertTrue("${r[0].share}", r[0].share > 0.9f); assertTrue("${r[1].share}", r[1].share > 0.85f); assertTrue("${r[2].share}", r[2].share > 0.85f); assertTrue("a ballad is remembered as well: ${r[2].known}", r[2].known > 0.6f)
        for (x in r) assertTrue("never more than three flashes a second: ${x.flashes}", x.flashes <= 3); assertTrue("and a ballad stays slow: ${r[1].way}", r[1].way < 12f)
    }

    /** A bass that plays on every beat and just as strongly between them, more strokes than three a second: the light keeps to the beats and does not lose them one after the other. */
    @Test fun ofAlikeStrokesThoseOnTheBeatAreSeen() {
        val s = { LabSong("eighths", 126.0, listOf(LabPart("a", 16, pad = 0.05f, tune = 0.06f), LabPart("b", 132, kick = 0.8f, snare = 0.25f, hats = 0.1f, pad = 0.06f, tune = 0.1f, pattern = FloatArray(8) { it / 2f }))) }; var id = 9L; val k = ScoreKeeper { ++id }
        val r = listOf({ listOf(play(s(), keeper = k, from = 16f), play(s(), keeper = k, from = 16f)) }, { listOf(play(s(), Sync2Settings(oneClock = false), from = 16f)) }).parallelStream().map { it() }.toList().flatten()
        for ((n, x) in listOf("first", "known", "as in 4.8").zip(r)) println("SYNC bass in eighths, $n: on the beat ${(100 * x.onBeat).toInt()} %, between ${(100 * x.between).toInt()} %, flashes ${x.flashes}, known ${x.known}")
        assertTrue("${r[0].onBeat}", r[0].onBeat > 0.9f); assertTrue("${r[1].onBeat}", r[1].onBeat > 0.93f); assertTrue("it was known: ${r[1].known}", r[1].known > 0.6f); for (x in r) assertTrue("${x.flashes}", x.flashes <= 3); for (x in r.take(2)) assertTrue("the beat comes first: ${x.between}", x.between < 0.15f)
    }

    /** The way back: the engine of 4.8 is still there. */
    @Test fun theOldEngineIsStillThere() { val x = play(club(), Sync2Settings(oneClock = false)); assertEquals(0, x.answered); assertEquals("nothing of the new one", 0f, x.stage, 0f); assertTrue(x.flashes <= 3) }

    // ------------------------------------------------------------------ the memory

    @Test fun theStrokesOfTheBassAreKept() {
        val s = SongScore(7, IntArray(600) { it }, ByteArray(600), ByteArray(600), IntArray(2) { 1000 * it }, ShortArray(2), intArrayOf(500), intArrayOf(30000), 120f, strong = ByteArray(600), swell = ByteArray(600), low = intArrayOf(400, 900, 1700), lowF = byteArrayOf(50, 100, 80), lowL = byteArrayOf(-30, -14, -22)); val b = SongScore.of(s.bytes())!!
        assertArrayEquals(s.low, b.low); assertArrayEquals(s.lowF, b.lowF); assertArrayEquals(s.lowL, b.lowL); assertEquals(1f, b.bassIn(0.3f, 1f), 0f); assertEquals(0f, b.bassIn(1f, 1.6f), 0f); assertEquals(0.8f, b.bassIn(1.65f, 1.75f), 0f)
        val old = s.with(low = IntArray(0), lowF = ByteArray(0), lowL = ByteArray(0)).bytes().let { it.copyOf(it.size - 4) }; assertEquals("one of 4.8 has none", 0, SongScore.of(old)!!.low.size); assertArrayEquals(s.drops, SongScore.of(old)!!.drops)
    }

    /** A song with strokes of the bass at [l]: seconds and dB; its beats are [spb] apart. */
    private fun score(sec: Int, spb: Float, l: List<Pair<Float, Int>>): SongScore { val n = (sec * SongPrinter.RATE).toInt()
        return SongScore(7, IntArray(n) { it }, ByteArray(n), ByteArray(n), IntArray(0), ShortArray(0), IntArray((sec / spb).toInt()) { (1000 * it * spb).toInt() }, IntArray(0), 60f / spb, strong = ByteArray(n), swell = ByteArray(n), low = IntArray(l.size) { (1000 * l[it].first).toInt() }, lowF = ByteArray(l.size) { 100 }, lowL = ByteArray(l.size) { l[it].second.toByte() }) }

    /** Three flashes a second, and many songs have more strokes than that: of a song that is known the best are chosen before. */
    @Test fun theBestStrokesAreChosen() {
        fun fits(s: SongScore) { val t = s.low.indices.filter { s.chosen[it] }.map { s.low[it] / 1000f }; for (i in t.indices) { assertTrue("three in a second and not one more", t.count { it >= t[i] && it < t[i] + 1.06f } <= 3); if (i > 0) assertTrue("one stroke is one flash", t[i] - t[i - 1] > 0.2f) } }
        // all alike, on the beats and between them: every beat, and none between
        for (bpm in listOf(118f, 128f, 140f)) { val spb = 60f / bpm; val s = score(60, spb, List((58 / spb).toInt()) { 0.01f + it * spb / 2f to -15 - it * 7 % 3 }); fits(s); val on = s.low.indices.filter { it % 2 == 0 }; val off = s.low.indices.filter { it % 2 == 1 }; println("SYNC chosen at $bpm: ${on.count { s.chosen[it] }} of ${on.size} on the beat, ${off.count { s.chosen[it] }} between"); assertTrue(on.count { s.chosen[it] } >= 0.95 * on.size); assertTrue(off.count { s.chosen[it] } <= 0.05 * off.size) }
        // far from any beat: the strong ones, whatever comes before them
        val s = score(60, 0.5f, List(180) { 0.31f * it + 0.2f to if (it % 3 == 2) -12 else -20 }); fits(s); assertTrue(s.low.indices.filter { it % 3 == 2 }.all { s.chosen[it] }); assertTrue("and what is left is used", s.chosen.count { it } > 120)
        // slow ones are all shown
        val slow = score(60, 0.9f, List(120) { 0.45f * it + 0.2f to -20 - it % 9 }); assertTrue(slow.chosen.all { it }); assertTrue(slow.chosenIn(0.15f, 0.25f)); assertTrue(!slow.chosenIn(0.3f, 0.6f)); val a = FloatArray(4); assertEquals(2, slow.chosenAfter(0.25f, a)); assertEquals(0.4f, a[0], 0.002f); assertEquals(0.85f, a[1], 0.002f)
        assertEquals("a song of 4.8 has no strokes and needs none", 0, score(10, 0.5f, emptyList()).chosen.size)
    }

    /** While a song plays nobody knows which of its strokes will stand out.  Who looks back at it does: the loud ones, each of them once and at its beginning, and nothing of what is weak or only hums. */
    @Test fun whoLooksBackSeesWhatStandsOut() {
        val step = 256f / 44100f; val loud = List(60) { 1.3f + 1.53f * it }; val weak = loud.map { it + 0.7f }; val pair = listOf(20.0f, 47.5f)          // [pair]: right after a loud one, and even louder
        val v = IntArray((95 / step).toInt()) { i -> val t = i * step; var db = -42.0; fun add(at: Float, top: Double) { val a = t - at; if (a >= 0f && a < 0.6f) db = max(db, if (a < 0.05f) -42.0 + (top + 42.0) * minOf(1f, a / 0.03f) else top - 60.0 * (a - 0.05f)) }
            for (x in loud) add(x, -12.0); for (x in weak) add(x, -26.0); for (x in pair) add(loud.last { it <= x } + 0.16f, -10.0); if (t > 93.5f) db = -14.0; Math.round(10 * db).toInt() }
        val (peaks, top) = BassLook.peaks(v, step); val at = peaks.map { it.at * step }; println("SYNC looking back: ${peaks.size} of ${loud.size}, the loudest $top dB, late by at most ${loud.mapNotNull { a -> at.firstOrNull { abs(it - a) < 0.1f }?.minus(a) }.max()} s")
        assertTrue("$top", top in -13f..-9.5f); assertTrue("${peaks.size}", peaks.size == loud.size); assertTrue(at.none { t -> weak.any { abs(it - t) < 0.1f } }); assertTrue("of two so near each other the louder one", pair.all { x -> val a = loud.last { it <= x }; at.none { abs(it - a) < 0.06f } && at.any { abs(it - a - 0.16f) < 0.06f } })
        assertTrue("and where it began", at.count { t -> loud.any { t - it in -0.005f..0.045f } } >= loud.size - pair.size); assertEquals("too little to look back at", 0, BassLook.peaks(IntArray(50) { -100 }, step).first.size)
    }

    /** What was found so is kept with the song; one that only leads into the next is none for the light, and that next one gets its flash. */
    @Test fun whatStandsOutIsKept() {
        val s = score(20, 0.5f, listOf(1f to -20, 1.11f to -12, 3.02f to -14, 3.2f to -14, 3.45f to -14, 3.7f to -14, 3.95f to -14)).with(lowF = byteArrayOf(90, 60, 80, 80, 80, 80, 80), lowP = byteArrayOf(3, 2, 1, 0, 0, 1, 0)); val b = SongScore.of(s.bytes())!!; assertArrayEquals(s.lowP, b.lowP)
        assertEquals("the light waits for the second", 0f, b.bassIn(0.95f, 1.05f), 0f); assertEquals(0.6f, b.bassIn(0.95f, 1.2f), 0.001f); assertTrue(!b.chosen[0] && b.chosen[1]); assertTrue("and what stands out comes first", b.chosen[2] && b.chosen[5]); assertTrue("not all of them", b.chosen.count { it } < 6)
        val no = (3..6).first { !b.chosen[it] }; assertTrue(b.idle(b.low[no] / 1000f - 0.1f, 0.2f)); assertTrue("too far away", !b.idle(b.low[no] / 1000f - 0.1f, 0.05f)); assertTrue("this one has a flash", !b.idle(0.9f, 0.5f)); assertTrue("nothing comes any more", !b.idle(4f, 0.5f))
        val old = s.with(lowP = ByteArray(0)); assertEquals("without that everything counts", 0.9f, old.bassIn(0.95f, 1.05f), 0f); val of48 = SongScore.of(s.with(low = IntArray(0), lowF = ByteArray(0), lowL = ByteArray(0), lowP = ByteArray(0)).bytes())!!; assertEquals(0, of48.low.size); assertTrue(!of48.idle(1f, 1f))
    }

    /** The tape stands still while it is silent, and nothing on it may slip: neither a short pause nor what plays before the first stroke. */
    @Test fun aPauseMovesNothing() {
        val s = LabSong("pause", 120.0, listOf(LabPart("a", 48, kick = 0.9f, pad = 0.05f, tune = 0.08f), LabPart("nothing", 3, pad = 0f, tune = 0f), LabPart("b", 48, kick = 0.9f, pad = 0.05f, tune = 0.08f), LabPart("nothing", 3, pad = 0f, tune = 0f), LabPart("c", 48, kick = 0.9f, pad = 0.05f, tune = 0.08f)))
        var id = 5L; val k = ScoreKeeper { ++id }; val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); var still = 0
        for (i in 0 until (s.seconds * 60).toInt() - 1) { for (j in buf.indices) buf[j] = s.at((i * 735L + j) / 44100.0); val a = an.process(buf); k.step(a, ReplayLab.DT); if (a.silent) still++ }
        k.end(); val x = k.scores.single(); val third = x.low.size / 3; val out = (0..2).map { p -> (third * p until third * (p + 1)).count { x.lowP[it].toInt() == 1 } / third.toFloat() }
        println("SYNC looking back over pauses ($still silent pictures): ${x.low.size} strokes, stand out where the ear has them $out, beside them ${x.lowP.count { it > 1 }}"); assertTrue("it was silent: $still", still > 30); assertTrue("$out", out.all { it > 0.9f }); assertEquals("none is found twice", 0, x.lowP.count { it > 1 })
    }

    /** Nearly four strokes a second and three flashes: every fourth one is only a small step, and that can be seen if the light has sunk before it; no flash is added. */
    @Test fun aStrokeWithoutAFlashIsSeenAsWell() {
        fun run(floor: Float): Triple<Int, Int, Int> { val g = FlashGuard(); val eye = ReplayLab.Flash(0.05f); val l = FloatArray(1200); val a = FloatArray(4)
            for (k in l.indices) { val q = k % 17; val main = k / 17 % 4 != 3; val v = if (q < 4) 0.62f else 0.5f; for (i in a.indices) a[i] = 9f; var n = 0; for (i in 1..4) if ((k / 17 + i) % 4 != 3) a[n++] = (17 * i - q) / 60f
                l[k] = v * g.step(1f / 60f, v, 0, if (q >= 4) 0 else if (main) 2 else 1, a, n, floor, (k / 17 + 1) % 4 == 3 && q >= 4); if (k > 120) eye.see(k / 60f, l[k]) }
            var main = 0; var small = 0; for (n in 10 until 70) { val i = 17 * n; val from = kotlin.math.sqrt((i - 5..i).minOf { l[it] }); val up = kotlin.math.sqrt((i..i + 6).maxOf { l[it] }) / from; if (up > 1.12f) if (n % 4 != 3) main++ else small++ }
            return Triple(main, small, eye.most()) }
        val was = run(9f); val now = run(0.085f); println("SYNC strokes that are seen, with a flash and without, and flashes a second: $now, before $was"); assertTrue("$now", now.first == 45 && now.second == 15); assertTrue("$was", was.second < 3); assertTrue("never more than three: ${now.third}", now.third <= 3)
    }

    // ------------------------------------------------------------------ the clock and the stage

    @Test fun oneClockNeverRunsBackwards() {
        val s = LabSong("clock", 122.0, listOf(LabPart("a", 160, kick = 0.9f, snare = 0.2f, hats = 0.1f, pad = 0.06f, tune = 0.1f))); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val c = MasterClock(); val b = FloatArray(735); var was = -1f; var step = 0f; val off = ArrayList<Float>()
        for (k in 0 until (s.seconds * 60).toInt() - 1) { for (i in b.indices) b[i] = s.at((k * 735L + i) / 44100.0); c.step(an.process(b), 0f, 0.35f); if (was >= 0) { assertTrue("$was ${c.pos}", c.pos >= was); if (k > 1200) step = max(step, c.pos - was) }; was = c.pos
            if (k > 1200) { val t = (k + 1) / 60f; val i = s.beats.indexOfLast { it <= t }; if (i in 0 until s.beats.size - 1) { var d = c.phase - (t - s.beats[i]) / (s.beats[i + 1] - s.beats[i]); if (d > 0.5f) d -= 1f; if (d < -0.5f) d += 1f; off += d } } }
        val mean = off.average().toFloat(); val wide = off.map { abs(it - mean) }.sorted()[off.size * 95 / 100]; println("SYNC clock: $mean beats from the truth, ±$wide, longest step $step, set anew ${c.resets}"); assertTrue("it runs evenly: $step", step < 0.06f); assertTrue("$mean $wide", abs(mean) < 0.12f && wide < 0.06f)
    }

    /** A song that is known says where the beat is: the clock goes there without a jump. */
    @Test fun theMapLeadsTheClock() { val c = MasterClock(); var was = 0f; val a = { k: Int -> AudioFeatures(t = k / 60f, bpm = 120f, bpmConfidence = 0.3f, beatCount = k / 30, beatPhase = k % 30 / 30f, silent = false) }
        for (k in 0..240) { c.step(a(k), 0f, 0.35f, told = ((k + 5) % 30) / 30f); if (k > 1) assertTrue(c.pos >= was && c.pos - was < 0.06f); was = c.pos }; val want = 245 % 30 / 30f; assertEquals(want, c.phase, 0.04f) }

    @Test fun everyFigureHasItsDanceAndEveryCycleItsBeats() {
        assertEquals("each figure of the heads belongs to one dance", HeadMove.entries.toSet(), JointDance.entries.flatMap { it.moves.toList() }.toSet()); assertEquals(HeadMove.entries.size, JointDance.entries.sumOf { it.moves.size }); assertEquals(10, JointDance.entries.size)
        for ((id, s) in EffectCycles.SECONDS) { assertTrue("$id is an effect", Effects.ALL.any { it.id == id }); val beats = EffectCycles.beats(id); assertTrue(beats in setOf(1, 2, 4, 8, 16, 32, 64)); assertEquals("$id comes back after $beats beats", s, beats * EffectCycles.BEAT_S * EffectCycles.fit(id), 0.001f) }
    }

    /** What glitters between the beats does not take the flashes that belong to the bass. */
    @Test fun theBassKeepsItsFlashes() {
        fun run(kept: Boolean): Int { val g = FlashGuard(); var seen = 0; for (k in 0 until 600) { val q = k % 30; val beat = q < 5; val v = if (beat) 0.6f else if (q in 9..11 || q in 17..19 || q in 24..26) 0.3f else 0.02f; val o = v * g.step(1f / 60f, v, if (kept) 3 else 0, if (q < 9) 2 else 0); if (k > 120 && q == 2 && o > 0.4f) seen++ }; return seen }
        println("SYNC flashes of the bass that are seen: ${run(true)} of 16, without the rule ${run(false)}"); assertTrue(run(true) >= 15); assertTrue(run(false) < 14)
    }

    /** A stroke between two beats is shown if the beats that are to come still get their light, and only then. */
    @Test fun whatIsToComeKeepsItsPlace() {
        fun run(beat: Int, look: Boolean): Pair<Int, Int> { val g = FlashGuard(); var on = 0; var off = 0; val a = FloatArray(4)
            for (k in 0 until 1200) { val q = k % beat; val h = beat / 2; val v = if (q < 5 || q in h until h + 5) 0.6f else 0.02f; for (i in a.indices) a[i] = (beat - q + i * beat) / 60f; val o = v * g.step(1f / 60f, v, 0, if (q < h) 2 else 1, a, if (look) 3 else 0); if (k >= 10 * beat) { if (q == 2 && o > 0.4f) on++; if (q == h + 2 && o > 0.4f) off++ } }
            return on to off }
        val fast = run(28, true); val was = run(28, false); val slow = run(38, true); println("SYNC beats and strokes between them that are seen: $fast of ${1200 / 28 - 10}, without looking ahead $was; slower $slow of ${1200 / 38 - 10}")
        assertTrue("every beat: $fast", fast.first >= 1200 / 28 - 10); assertEquals(0, fast.second); assertTrue("first come, first served loses some: $was", was.first < 0.9 * (1200 / 28 - 10)); assertTrue("every beat: $slow", slow.first >= 1200 / 38 - 10); assertTrue("and what is left is used: $slow", slow.second > 5)
    }
}
