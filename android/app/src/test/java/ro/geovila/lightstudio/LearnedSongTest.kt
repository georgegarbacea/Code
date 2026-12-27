package ro.geovila.lightstudio

import org.junit.Assert.*
import org.junit.Test
import ro.geovila.lightstudio.core.*
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

class LearnedSongTest {
    private val dt = 1f / 60f

    /** A made-up dance track with its own tune: intro, verse, climb, drop, break, climb, drop, end. */
    private class Track(seed: Long) {
        private val r = Random(seed); val bpm = 118 + r.nextInt(18); private val spb = 60.0 / bpm
        private val roots = List(8) { 45 + r.nextInt(12) }; private val mel = List(64) { if (r.nextFloat() < 0.75f) 60 + r.nextInt(24) else 0 }; private val nz = Random(seed + 9)
        private val plan = listOf("intro" to 16, "verse" to 32, "climb" to 16, "drop" to 32, "break" to 32, "climb" to 16, "drop" to 32, "end" to 16)
        val drops: List<Float> = plan.indices.filter { plan[it].first == "drop" }.map { i -> (plan.take(i).sumOf { it.second } * spb).toFloat() }
        val seconds = plan.sumOf { it.second } * spb
        private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)
        fun at(t: Double): Float {
            if (t < 0 || t >= seconds) return 0f
            val beat = t / spb; var rest = beat; var part = "end"; var into = 0.0; for ((p, n) in plan) { if (rest < n) { part = p; into = rest / n; break }; rest -= n }
            val b = beat % 1; val root = roots[(beat / 4).toInt() % 8]; val drop = part == "drop"; val drum = drop || part == "verse"
            var v = 0.0
            if (drum) v += (if (drop) 0.9 else 0.45) * sin(2 * PI * (45 + 60 * exp(-b * 30)) * b * spb) * exp(-b * 5)
            if (drop) v += 0.35 * sin(2 * PI * hz(root - 12) * t) * (if (b > 0.25) 1.0 else 0.3)
            val pads = when (part) { "drop" -> 0.10; "verse" -> 0.05; "climb" -> 0.04 + 0.04 * into; else -> 0.03 }
            for (k in listOf(0, 4, 7)) v += pads * sin(2 * PI * hz(root + 12 + k) * t)
            val step = (beat * 2).toInt() % 64; val mb = (beat * 2) % 1; if (mel[step] > 0) for (h in 1..4) v += (if (drop) 0.2 else 0.08) / h * sin(2 * PI * hz(mel[step]) * h * t) * exp(-mb * 2)
            if (part == "climb") v += 0.10 * into * (nz.nextFloat() - 0.5) * exp(-((beat * (if (into > 0.5) 4 else 2)) % 1) * 4)
            if (drum) v += 0.1 * (nz.nextFloat() - 0.5) * exp(-((beat * 2 + 1) % 2) * 4)
            return (v * 0.5).toFloat()
        }
    }
    /** Plays [x] from second [from] on into [each], as the phone hears it: 60 readings a second. */
    private fun play(x: (Double) -> Float, from: Double, to: Double, gain: Float = 1f, noise: Float = 0f, each: (Float, AudioFeatures) -> Unit) {
        val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val rn = Random(3); var k = (from * 44100).toLong(); val end = (to * 44100).toLong(); val buf = FloatArray(735)
        while (k < end) { for (i in buf.indices) buf[i] = x((k + i) / 44100.0) * gain + (rn.nextFloat() - 0.5f) * noise; k += buf.size; each((k / 44100.0).toFloat(), an.process(buf)) }
    }
    /** Where the map's second 0 lies in the track. */
    private val zero = HashMap<String, Float>()
    private fun learn(x: (Double) -> Float, seconds: Double, name: String): LearnedSong { val g = SongGuide(); g.learn(name); play(x, -1.0, seconds + 6) { at, a -> g.step(a, dt); if (g.learning > 0f) zero.getOrPut(name) { at - g.learning } }; assertTrue(g.ended()); return g.finish()!! }

    @Test fun aSongHeardOnceIsKnownByHeart() {
        val tracks = (1L..3L).map { Track(it) }; val book = tracks.mapIndexed { i, t -> learn(t::at, t.seconds, "S${i + 1}") }
        for ((t, s) in tracks.zip(book)) { println("LEARN ${s.name} bpm ${s.bpm} (${t.bpm}) drops ${s.drops.map { it + zero[s.name]!! }} (${t.drops}) parts ${s.parts.joinToString { "%.1f %s".format(it.t, it.part) }}")
            assertEquals(t.drops.size, s.drops.size); for ((a, b) in t.drops.zip(s.drops)) assertEquals(a, b + zero[s.name]!!, 0.2f); for (d in s.drops) { assertEquals(SongPart.BUILD, s.partAt(d - 2f)); assertEquals(SongPart.DROP, s.partAt(d + 2f)) } }
        // later: quieter, in a noisy room, from anywhere in the song
        for ((i, from) in listOf(0 to 0.0, 1 to 20.0, 2 to 40.0)) {
            val t = tracks[i]; val g = SongGuide().also { it.songs = book }; var found = -1f; var worst = 0f; val hits = ArrayList<Float>(); var k = 0
            play(t::at, from, t.seconds, 0.5f, 0.01f) { at, a -> val c = g.step(a, dt); if (++k % 60 == 0 && g.now == null && g.search() && found < 0f) found = at; if (c != null) { assertEquals("S${i + 1}", c.song.name); if (at > found + 3f && at < t.seconds - 1f) worst = maxOf(worst, abs(c.t + zero[c.song.name]!! - at)); if (c.dropNow) hits += at } }
            println("LEARN heard again S${i + 1} from $from: known after ${found - from} s, off by at most $worst s, drops $hits (${t.drops})")
            assertTrue("known after ${found - from}", found > 0f && found - from < 30f); assertTrue("off $worst", worst < 0.35f)
            val due = t.drops.filter { it > found + 1f }; assertTrue(due.isNotEmpty()); assertEquals(due.size, hits.size); for ((a, b) in due.zip(hits)) assertEquals(a, b, 0.2f)
        }
        // a song it does not know, and one that is changed for another: it goes on by ear
        val g = SongGuide().also { it.songs = book }; var k = 0; val other = Track(17); play(other::at, 0.0, 50.0) { _, a -> assertNull(g.step(a, dt)); if (++k % 60 == 0) assertFalse(g.search()) }
        val h = SongGuide().also { it.songs = book }; k = 0; var last: SongCue? = null; play({ if (it < 40.0) tracks[0].at(it) else other.at(it) }, 0.0, 60.0) { at, a -> last = h.step(a, dt); if (++k % 60 == 0 && h.now == null) h.search(); if (at in 39f..39.9f) assertNotNull(last) }; assertNull(last)
    }

    @Test fun theFingerShowsTheDrop() {
        val beats = List(400) { it * 0.5f }; val flat = LearnedSong.of("x", List(2000) { it }, List(2000) { -20f }, List(2000) { 0.5f }, beats, 120f)
        assertTrue(flat.drops.isEmpty() && flat.parts.isEmpty()); val s = flat.withDrop(60.27f).withDrop(120.1f)
        assertEquals(listOf(60f, 120f), s.drops); assertEquals(s, ConfigJson.decodeFromString(LearnedSong.serializer(), ConfigJson.encodeToString(LearnedSong.serializer(), s))); assertEquals(SongPart.BUILD, s.partAt(57f)); assertEquals(SongPart.DROP, s.partAt(60f)); assertEquals(SongPart.CHORUS, s.partAt(80f)); assertEquals(SongPart.DROP, s.partAt(125f))
        assertEquals(listOf(62f, 120f), s.withDrop(62.1f).drops); assertEquals(listOf(120f), s.withoutDrop(60f).drops); assertNotEquals(SongPart.DROP, s.withoutDrop(60f).partAt(61f))
    }

    /** The show with the map: dark for a second, the blow in the frame of the drop, the storm only where it was allowed and not for guests. */
    @Test fun theShowKnowsTheDropBeforeItComes() {
        val all = ArrayList<Triple<Boolean, Boolean, String>>(); for (storm in listOf(true, false)) for (guest in listOf(false, true)) for (style in listOf("ai", "auto", "sync")) all += Triple(storm, guest, style)
        all.parallelStream().forEach { (storm, guest, style) ->
            val song = LearnedSong("x", List(3000) { it }, 126f, beats = List(600) { it * 60f / 126f }, storm = storm).withDrop(42 * 60f / 126f + 10f * 60f / 126f * 2 + 0.2f); val drop = song.drops[0]
            val e = ShowEngine(installedConfig().copy(guestMode = guest)); val st = if (style == "sync") Duos.byId(Duos.SYNC)!!.apply(ShowState()) else ShowState(mode = Mode.PARTY, partyStyle = style); var before = 0f; var low = 0f; var high = 0f; var dark = 1f; var blow = 0f; var flashes = 0; var was = false; var heads = 0f; var stormy = false; var n = 0
            var fired = false
            repeat((60 * (drop + 25)).toInt()) { i -> val t = i / 60f; val bt = t * 126f / 60f; val b = bt.toInt(); val ph = bt - b; val hit = exp(-ph * 5f); val strong = t >= drop || t < drop - 8f
                val now = !fired && t >= drop - 1e-3f; if (now) fired = true
                e.song = SongCue(song, t, song.partAt(t), song.partAt(t) != song.partAt(t - dt), if (t < drop && !fired) drop - t else -1f, if (fired) t - drop else -1f, now)
                val f = e.step(dt, AudioFeatures(t = t, level = 0.8f, bass = if (strong) 0.4f + 0.5f * hit else 0.1f, sub = if (strong) hit else 0f, mid = 0.5f, high = 0.4f, onset = hit, bpm = 126f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = if (strong) b else 0, energy = if (strong) 0.85f else 0.4f, energyLong = 0.6f, silent = false), st)
                val v = f.preview.d.average().toFloat(); val h = f.dmx[5].toInt() and 255; val hv = maxOf(h, f.dmx[18].toInt() and 255) / 255f
                if (t in drop - 6f..drop - 4f) low += v; if (t in drop - 3.2f..drop - 1.2f) high += v
                if (t in drop - 6f..drop - 1.2f) before = maxOf(before, v); if (t in drop - 0.7f..drop - 0.05f) dark = if (dark == 1f) maxOf(v, hv) else maxOf(dark, v, hv); if (t in drop..drop + 0.12f) { blow = maxOf(blow, v); heads = maxOf(heads, hv) }
                if (f.storm) { stormy = true; if (t > drop + 16.5f) fail("the storm lasts too long: ${t - drop}") }
                if (t in drop + 2f..drop + 10f) { n++; val on = hv > 0.5f; if (on && !was) flashes++; was = on } }
            println("LEARN climb ${high / low}"); println("LEARN show $style storm=$storm guest=$guest before $before dark $dark blow $blow heads $heads flashes ${flashes / (n / 60f)}/s")
            assertTrue("dark $dark", dark < 0.02f); assertTrue("climb ${high / low}", high > 1.15f * low); assertTrue("before $before", before > 0.03f); assertTrue("blow $blow", blow > (if (storm && !guest) 0.4f else 0.05f))
            if (style == "sync" || style == "ai") assertTrue("$style heads at the drop $heads", heads > 0.9f)
            assertEquals(storm && !guest, stormy); if (stormy) { assertTrue("heads $heads", heads > 0.95f); assertTrue("$flashes", flashes / (n / 60f) in 3.5f..12f) } else assertTrue("$flashes", flashes / (n / 60f) < 3.5f)
        }
    }
}
