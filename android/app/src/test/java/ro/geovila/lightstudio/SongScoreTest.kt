package ro.geovila.lightstudio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.max

/** Super Sync remembers what it hears: the second time every blow is known before it comes. */
class SongScoreTest {
    private val dt = ReplayLab.DT
    /** Drum figures that do not only go with the beat. */
    private fun song(seed: Long, bpm: Double, vararg p: Float, claps: Float = 0f) = LabSong("s$seed", bpm, listOf(LabPart("in", 16, kick = 0.5f, pattern = p, hats = 0.05f, claps = claps), LabPart("a", 64, kick = 0.8f, pattern = p, snare = 0.25f, hats = 0.1f, bass = 0.25f, tune = 0.12f, claps = claps),
        LabPart("break", 32, pad = 0.08f, tune = 0.15f, claps = claps), LabPart("b", 64, kick = 0.9f, pattern = p, snare = 0.25f, hats = 0.12f, bass = 0.3f, tune = 0.15f, claps = claps)), seed)
    private fun a(claps: Float = 0f) = song(3, 124.0, 0f, 0.75f, 1.5f, 2f, 3f, 3.5f, claps = claps)
    private fun b() = song(11, 128.0, 0f, 1f, 1.75f, 2f, 2.5f, 3.25f)

    private class Heard(var found: Float = -1f, var known: Int = 0, var sure: Int = 0, var n: Int = 0, val lag: ArrayList<Float> = ArrayList(), val on: HashSet<Long> = HashSet(), var gap: Float = 0f)
    /** Plays [x] from [from] to [to] (seconds), with the noise of a room, into the keeper; the search runs once a second, as in the app. */
    private fun hear(k: ScoreKeeper, x: (Double) -> Float, from: Double, to: Double, gain: Float = 1f, noise: Float = 0f, an: AudioAnalyzer = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }, each: (Float, AudioFeatures, ScoreCue?) -> Unit = { _, _, _ -> }): Heard {
        val h = Heard(); val rn = java.util.Random(7); val buf = FloatArray(735); var i = (from * 44100).toLong(); val end = (to * 44100).toLong(); var hole = 0f
        while (i < end) { for (j in buf.indices) buf[j] = x((i + j) / 44100.0) * gain + (rn.nextFloat() - 0.5f) * noise; i += 735; val t = i / 44100f; val f = an.process(buf); val c = k.step(f, dt); if (h.n++ % 60 == 0 && k.playing == null) k.search()
            if (c != null) { h.on += c.score.id; if (h.found < 0f) h.found = t - from.toFloat(); h.known++; hole = 0f; if (c.sure) { h.sure++; if (t - from > h.found + 5f) h.lag += c.t - t } } else if (h.found >= 0f) { hole += dt; h.gap = max(h.gap, hole) }
            each(t, f, c) }
        return h
    }
    private fun keeper(): ScoreKeeper { var n = 1000L; return ScoreKeeper { ++n } }
    private fun quiet(k: ScoreKeeper) = k.end()
    private fun List<Float>.spread() = sorted().let { it[it.size * 95 / 100] - it[it.size * 5 / 100] }

    @Test fun aSongIsRememberedByItself() {
        val k = keeper(); val saved = ArrayList<SongScore>(); k.onSave = { saved += it }
        val s = a(); val first = hear(k, s::at, 0.0, s.seconds + 3); assertEquals("nothing is known the first time", -1f, first.found, 0f); assertEquals(1, k.scores.size); assertEquals(1, saved.size)
        val o = b(); assertEquals("another song is not taken for it", -1f, hear(k, o::at, 0.0, o.seconds + 3).found, 0f); assertEquals(2, k.scores.size)
        val id = k.scores[0].id
        // later, quieter, in a noisy room, from somewhere in the middle
        for (from in listOf(0.0, 25.0)) { val again = a(); val h = hear(k, again::at, from, again.seconds, 0.4f, 0.01f); quiet(k)
            println("SYNC score again from $from: found after ${h.found} s, known ${h.known} sure ${h.sure} of ${h.n}, spread ${h.lag.spread()}")
            assertTrue("found after ${h.found}", h.found in 5f..20f); assertEquals("the same one", setOf(id), h.on); assertTrue("its blows are heard where they should be: ${h.sure} of ${h.known}", h.sure > 0.6f * h.known); assertTrue("to a few hundredths of a second: ${h.lag.spread()}", h.lag.spread() < 0.04f) }
        assertEquals("no second copy of it", 2, k.scores.size); assertEquals(3, k.scores.first { it.id == id }.heard)
        // every stroke of the drum is in the score
        val score = k.scores.first { it.id == id }; val kicks = s.kicks.filter { it > 2f && it < s.seconds - 2f }; var zero = 0f; var most = 0; for (z in -80..80) { val c = kicks.count { q -> score.hardest(q + z * 0.005f - 0.02f, q + z * 0.005f + 0.02f) >= 0 }; if (c > most) { most = c; zero = z * 0.005f } }
        println("SYNC score kicks $most of ${kicks.size}, zero $zero, blows ${score.at.size}"); assertTrue("$most of ${kicks.size}", most > 0.9f * kicks.size)
        k.forget(); assertTrue(k.scores.isEmpty())
    }

    @Test fun whatWasMissingIsAdded() {
        // the show was started late the first time: the beginning comes with the second hearing, and from then on there is no hole
        val end = a().seconds + 32; fun whole(): (Double) -> Float { val p = b(); val q = a(); return { t -> if (t < 32.0) p.at(t) else q.at(t - 32.0) } }
        val k = keeper(); hear(k, whole(), 32.0, end + 3); assertEquals(1, k.scores.size); val late = k.scores[0].id
        val second = hear(k, whole(), 0.0, end + 3); assertTrue("not known before its place: ${second.found}", second.found > 35f); assertEquals(2, k.scores.size); val early = k.scores.first { it.id != late }; assertEquals("the beginning leads to the rest", late, early.next); assertTrue("${early.seconds}", early.seconds in 28f..35f)
        val third = hear(k, whole(), 0.0, end); println("SYNC score joined: found ${third.found}, gap ${third.gap}, on ${third.on}"); assertTrue("${third.found}", third.found in 5f..20f); assertEquals(setOf(early.id, late), third.on); assertTrue("no hole at the joint: ${third.gap}", third.gap < 0.1f)
    }

    @Test fun itGetsBetterWithEveryHearing() {
        fun wrong(k: ScoreKeeper): Float { val s = k.scores[0]; val truth = a().let { x -> x.kicks + x.beats + x.beats.map { it + 15f / 62f } }; var best = 9e9f
            for (z in -80..80) { var w = 0f; var all = 0f; for (i in s.at.indices) { val v = BlowKind.all(s.kind(i)); all += v; if (truth.none { abs(it + z * 0.005f - s.at[i] / 1000f) < 0.03f }) w += v }; best = minOf(best, w / all) }; return best }
        val k = keeper(); val c = a(0.12f); hear(k, c::at, 0.0, c.seconds + 3); val before = wrong(k); repeat(3) { val s = a(); hear(k, s::at, 0.0, s.seconds + 3) }; val after = wrong(k)
        println("SYNC score claps: wrong before $before after $after heard ${k.scores.map { it.heard }}"); assertEquals(1, k.scores.size); assertEquals(4, k.scores[0].heard); assertTrue("what was only a clap fades: $before $after", after < 0.65f * before)
    }

    @Test fun onlyMusicIsKept() {
        val k = keeper(); val talk = LabSong("talk", 100.0, listOf(LabPart("talk", 160, pad = 0f, tune = 0f, talk = 0.5f))); hear(k, talk::at, 0.0, talk.seconds); quiet(k); assertTrue("people talking are not remembered", k.scores.isEmpty())
        val s = a(); hear(k, s::at, 0.0, 30.0); quiet(k); assertTrue("too short", k.scores.isEmpty())
        hear(k, a().let { it::at }, 0.0, 60.0); quiet(k); val x = k.scores.single(); val y = SongScore.of(x.with(next = 77L, heard = 5, last = 9L).bytes())!!
        assertEquals(x.id, y.id); assertEquals(77L, y.next); assertEquals(5, y.heard); assertEquals(9L, y.last); assertEquals(x.bpm, y.bpm, 0f); assertArrayEquals(x.print, y.print); assertArrayEquals(x.at, y.at); assertArrayEquals(x.what, y.what); assertArrayEquals(x.beats, y.beats); assertArrayEquals(x.loud, y.loud); assertArrayEquals(x.bass, y.bass); assertArrayEquals(x.drops, y.drops)
        assertNull("a damaged file is left out", SongScore.of(x.bytes().copyOf(500))); assertNull(SongScore.of(ByteArray(40)))
        println("SYNC score bytes for a minute ${x.bytes().size}"); assertTrue("${x.bytes().size}", x.bytes().size < 12_000)
    }

    /** What the lights do with it: on the blows and not only on the beat, hard ones brighter, and never more flashes than allowed. */
    @Test fun theLightsPlayFromTheScore() {
        val k = keeper(); val s = LabSong("party", 126.0, listOf(LabPart("quiet", 16, pad = 0.04f, tune = 0.05f), LabPart("party", 176, kick = 0.9f, pattern = floatArrayOf(0f, 0.75f, 1f, 2f, 2.5f, 3f, 3.75f), snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f)))
        fun again() = LabSong(s.name, s.bpm, s.parts)
        hear(k, again().let { it::at }, 0.0, s.seconds + 3); val book = k.scores
        val got = listOf(true to true, true to false, false to true).parallelStream().map { (max, mind) -> val e = ShowEngine(installedConfig(), 6); val kk = keeper().also { if (mind) it.load(book) }; val st = ReplayLab.state().copy(syncMax = max); val up = ArrayList<Float>(); var was = 0f; var heart = 0; var n = 0; val storm = ArrayList<Float>(); val walls = List(2) { ReplayLab.Flash(0.05f) }; val heads = List(2) { ReplayLab.Flash(0.08f) }
            hear(kk, again().let { it::at }, 0.0, s.seconds - 1) { t, f, c -> e.score = c; val fr = e.step(dt, f, st); val v = fr.heads.maxOf { it.dimmer }; val d = fr.preview.d; for (h in 0..1) { var w = 0f; for (i in h * d.size / 2 until (h + 1) * d.size / 2 step 3) w += maxOf(d[i], d[i + 1], d[i + 2]).let { it * it }; walls[h].see(t, w / (d.size / 6)); heads[h].see(t, fr.heads[h].dimmer) }
                if (t > 30f) { n++; if (e.stage2.byHeart) heart++; if (e.stage2.storm && !e.stage2.rhythm.fill) storm += t; if (v > 0.03f && v > 1.6f * was + 0.02f) up += t }; was = v }
            // between the beats, where only the song itself strikes
            fun stormy(t: Float) = storm.any { abs(it - t) < 0.02f }
            val off = s.kicks.filter { it > 30f && abs((it - s.beats[0]) * 126f / 60f % 1f - 0.5f) < 0.4f && stormy(it - 0.1f) && stormy(it + 0.1f) }; val hit = off.count { q -> up.any { abs(it - q + 0.01f) < 0.05f } }
            println("SYNC score max=$max known=$mind: by heart $heart of $n, flashes ${up.size}, between the beats $hit of ${off.size}, most a second wall ${walls.maxOf { it.most() }} heads ${heads.maxOf { it.most() }}")
            floatArrayOf(hit / max(1f, off.size.toFloat()), heart / n.toFloat(), max(walls.maxOf { it.most() }, heads.maxOf { it.most() }).toFloat()) }.toList()
        assertTrue("played by heart ${got[0][1]}", got[0][1] > 0.8f && got[1][1] == 0f && got[2][1] > 0.8f); assertTrue("what strikes between the beats has light: ${got[0][0]}", got[0][0] > 0.85f); assertTrue("at most ${got[0][2]}", got[0][2] <= 18f); assertTrue("without leave never more than three a second: ${got[2][2]}", got[2][2] <= 3f)
    }

    /** Whatever strikes, the ear hears it, and tells the bass drum from a cymbal. */
    @Test fun theEarHearsTheBlows() {
        val s = LabSong("bare", 120.0, listOf(LabPart("k", 64, kick = 0.8f, hats = 0.15f, pad = 0.03f, tune = 0f))); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); var seen = 0; val low = ArrayList<Float>(); val high = ArrayList<Float>(); var i = 0L
        while (i < s.seconds * 44100 - 735) { for (j in buf.indices) buf[j] = s.at((i + j) / 44100.0); i += 735; val f = an.process(buf); if (f.blows != seen) { seen = f.blows; if (f.blowAt > 3f) { if (BlowKind.drum(f.blowWhat)) low += f.blowAt else high += f.blowAt } } }
        val k = s.kicks.filter { it > 3.2f }; val h = s.beats.filter { it > 3.2f && it < s.seconds - 1f }.map { it + 0.25f }
        val kk = k.count { q -> low.any { abs(it - q) < 0.05f } }; val hh = h.count { q -> high.any { abs(it - q) < 0.05f } }; println("SYNC ear kicks $kk of ${k.size}, hats $hh of ${h.size}, heard ${low.size} ${high.size}")
        assertTrue("$kk of ${k.size}", kk > 0.95f * k.size); assertTrue("$hh of ${h.size}", hh > 0.9f * h.size); assertTrue("nothing else", low.size + high.size < 1.15f * (k.size + h.size))
    }
}
