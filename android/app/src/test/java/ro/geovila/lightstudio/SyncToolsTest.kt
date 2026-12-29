package ro.geovila.lightstudio

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs

/** The tools around Super Sync 2.0: the diary of a session, the reading of a song from a file, the guesses about delays, the stored settings. */
class SyncToolsTest {
    private val clean = listOf("192.168", "68.110", "wifi", "ssid", "parola", "password", "pinhash")

    /** The speaker's delay is found in a noisy, echoing room to a few milliseconds; another music, or none, gives no number at all. */
    @Test fun howLateTheSpeakerIs() {
        val r = java.util.Random(4); val a = ReplayLab.club().let { s -> FloatArray(44100 * 45) { s.at(it / 44100.0) } }; val other = ReplayLab.songs[2]().let { s -> FloatArray(44100 * 45) { s.at(it / 44100.0) } }; val tail = FloatArray(140) { (r.nextGaussian() * Math.exp(-it * 41 / 1500.0) * 0.06).toFloat() }
        fun listen(room: FloatArray, late: Int, noise: Float, gain: Float = 0.1f, began: Int = 9000): EchoDelay.Result? { val e = EchoDelay(44100); val from = 32 * 44100; val d = late * 44100 / 1000; val b = FloatArray(512); var lp = 0f
            for (n in 0 until 44100 * 7 / 512) { for (i in 0 until 512) b[i] = a[from + n * 512 + i]; e.phone(b, 512, 100 + (n + 1) * 512 / 44100.0 + 0.004 * r.nextFloat())
                for (i in 0 until 512) { val j = from + began + n * 512 + i - d; var v = room[j]; for (q in tail.indices) v += room[j - 37 - q * 41] * tail[q]; lp += (v - lp) * 0.5f; b[i] = lp * gain + (r.nextGaussian() * noise).toFloat() }; e.mic(b, 512, 100 + (began + (n + 1) * 512) / 44100.0) }
            assertTrue(e.full); return e.result() }
        for (ms in listOf(20, 180, 312, 540)) { val x = listen(a, ms, 0.004f)!!; println("SYNC speaker $ms ms late: ${x.delayMs}, sure ${x.sure}"); assertTrue("$ms: ${x.delayMs} ${x.sure}", x.good && abs(x.delayMs - ms) <= 6) }
        val wrong = listen(other, 200, 0.004f); println("SYNC other music: ${wrong?.delayMs} sure ${wrong?.sure}"); assertTrue("another music fits: ${wrong?.sure}", wrong == null || !wrong.good); assertNull("a closed microphone", listen(a, 200, 0f, 0f))
    }

    /** Every line of the diary is a JSON object, times never go back, the marks are in it, and nothing that belongs to the house. */
    @Test fun theDiary() {
        val lines = ArrayList<String>(); val cfg = installedConfig().let { it.copy(dmxNode = it.dmxNode.copy(enabled = true)) }; val st = ReplayLab.state()
        val tr = SyncTrace({ lines += it }, "test", "2026-01-01 20:00", cfg, st, seconds = 60f); val e = ShowEngine(cfg, 4); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val s = ReplayLab.club(); val buf = FloatArray(735)
        repeat(4) { tr.mark(it + 1, false) }; tr.user("LIKE")
        for (n in 0 until 60 * 61) { for (i in buf.indices) buf[i] = s.at(30.0 + (n * 735L + i) / 44100.0); val a = an.process(buf); val f = e.step(ReplayLab.DT, a, st)
            val said = e.stage2.events.toList(); e.stage2.events.clear(); tr.frame(ReplayLab.DT, a, f, e.stage2.view(), st, cfg, said, 1.5f, 60f, 30f, if (n > 1800) 3 else 0, if (n > 1800) "Network is unreachable: 192.168.68.110 \"x\"\n6454" else "") }
        assertTrue("it stops by itself", tr.done); val size = lines.sumOf { it.length + 1 }; println("SYNC diary ${lines.size} lines, ${size / 1024} KB a minute")
        assertTrue("$size bytes a minute", size < 1_000_000)          // a quarter of an hour stays under 15 MB
        val all = lines.map { Json.parseToJsonElement(it).jsonObject }; val kinds = all.groupingBy { it["k"]!!.jsonPrimitive.content }.eachCount(); println("SYNC diary $kinds")
        for (k in listOf("start", "settings", "note", "mark", "user", "beat", "kick", "decision", "rise", "show", "frame", "dmx", "error", "speed", "end")) assertTrue("no $k in $kinds", (kinds[k] ?: 0) > 0)
        assertEquals(4, kinds["mark"]); assertEquals(1, kinds["end"]); assertTrue("ten frames a second: ${kinds["frame"]}", kinds["frame"]!! in 500..620)
        val t = all.map { it["t"]!!.jsonPrimitive.float }; assertTrue(t.zipWithNext().all { (a, b) -> b >= a }); assertTrue("beats ${kinds["beat"]}", abs(kinds["beat"]!! - 126) < 14)
        for (f in all.filter { it["k"]!!.jsonPrimitive.content == "frame" }) { assertEquals(12 * 6, f["profiles"]!!.jsonPrimitive.content.length); assertEquals(2, f["heads"]!!.jsonArray.size); assertEquals(8, f["bands"]!!.jsonArray.size) }
        for (d in all.filter { it["k"]!!.jsonPrimitive.content == "dmx" }) { assertEquals(13, d["values"]!!.jsonArray.size); assertTrue(d["address"]!!.jsonPrimitive.int in listOf(1, 14)); assertTrue(d["values"]!!.jsonArray.all { it.jsonPrimitive.int in 0..255 }) }
        val text = lines.joinToString("\n").lowercase(); for (w in clean) assertFalse("$w is in the diary", w in text)
        tr.mark(9, false); tr.user("x"); assertEquals("nothing after the end", all.size, lines.size)
    }

    /** A song from a file: the drop is found, the energy climbs as the song does, and the show then knows the song when it plays in the room. */
    @Test fun aSongFromAFile() {
        val s = ReplayLab.longClimb(); val rate = 44100; val r = SongFileReader("proba", rate, Sync2Settings(), installedConfig()); val x = FloatArray(4096); var k = 0L; val end = (s.seconds * rate).toLong()
        while (k < end) { val n = minOf(x.size.toLong(), end - k).toInt(); for (i in 0 until n) x[i] = s.at((k + i) / rate.toDouble()); r.feed(x, n); k += n }
        val out = r.finish(); println("SYNC file: ${out.text().replace("\n", " | ")} (${"%.1f".format(out.tookS)} s for ${out.seconds.toInt()} s)")
        assertEquals(s.seconds.toFloat(), out.seconds, 0.1f); assertTrue("tempo ${out.bpm}", abs(out.bpm - 126f) < 2f); val real = s.drops.single().toFloat()
        assertTrue("drop on the map ${out.song?.drops}, really at $real", out.song!!.drops.any { abs(it - real) < 2f }); assertTrue("first time ${out.drops}", out.drops.any { abs(it - real) < 1.5f })
        assertTrue("the climb ${out.energy}", out.energy.take(4).average() < 45 && out.energy.max() > 85); assertTrue("${out.effects} ${out.moves}", out.effects >= 10 && out.moves >= 8)
        assertTrue("faster than it plays: ${out.tookS}", out.tookS < out.seconds)
        // the same song in the room, from four places in it: every round of its loop is like the one before
        val known = listOf(0.0, 45.0, real - 90.0, real - 60.0).parallelStream().map { from -> val y = ReplayLab.longClimb(); val g = SongGuide().also { it.songs = listOf(out.song!!) }; val an = AudioAnalyzer(rate, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); var found = -1f; var off = 0f
            for (n in 0 until 60 * 50) { for (i in buf.indices) buf[i] = y.at(from + (n * 735L + i) / 44100.0); val cue = g.step(an.process(buf), ReplayLab.DT); if (n % 60 == 0 && g.now == null) g.search(); if (cue != null) { if (found < 0f) found = n / 60f; off = maxOf(off, abs(cue.t - (from + n / 60.0).toFloat())) } }; found to off }.toList()
        println("SYNC file: known again after, off by (s) $known"); for ((found, off) in known) { assertTrue("known after $found s", found in 0f..46f); assertTrue("off by $off s", off < 0.6f) }
    }

    /** A list for the party: what the files taught goes into the memory, and in the evening the song is known from its first half minute on. */
    @Test fun aListForTheParty() {
        val s = ReplayLab.club(126.0); val rate = 44100; val r = SongFileReader("proba", rate, Sync2Settings(), installedConfig()); val x = FloatArray(4096); var k = 0L; val end = (s.seconds * rate).toLong()
        while (k < end) { val n = minOf(x.size.toLong(), end - k).toInt(); for (i in 0 until n) x[i] = s.at((k + i) / rate.toDouble()); r.feed(x, n); k += n }
        val out = r.finish(); assertTrue("something was learned: ${out.scores.map { it.seconds }}", out.scores.sumOf { it.seconds.toDouble() } > 0.85 * s.seconds)
        val saved = ArrayList<SongScore>(); val keeper = ScoreKeeper().also { it.onSave = { z -> saved += z } }; keeper.adopt(out.scores); assertEquals(out.scores.size, saved.size); assertEquals(out.scores.map { it.id }.toSet(), keeper.scores.map { it.id }.toSet())
        keeper.adopt(out.scores); assertEquals("the same one again is still one", out.scores.size, keeper.scores.size)
        val y = ReplayLab.club(126.0); val an = AudioAnalyzer(rate, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); var known = -1f
        for (n in 0 until 60 * 45) { for (i in buf.indices) buf[i] = y.at(20 + (n * 735L + i) / 44100.0); val c = keeper.step(an.process(buf), ReplayLab.DT); if (n % 60 == 0 && keeper.playing == null) keeper.search(); if (c != null && c.sure && known < 0f) known = n / 60f }
        println("SYNC party list: learned ${out.scores.size}, known after $known s"); assertTrue("known after $known s", known in 0f..40f)
        val l = PartyList(4, true, "a", 50, listOf(PartySong("x", 200f, 128f, true), PartySong("y", 0f, 0f, false))); assertEquals(62, l.total); assertEquals(100, PartyList(1, false, done = listOf(PartySong("x", 1f, 1f, true))).total); assertEquals(0, PartyList(3, true).total)
    }

    /** Nothing at all, a cough and a beep: no map, no crash. */
    @Test fun aFileThatIsNoSong() {
        val a = SongFileReader("gol", 44100, Sync2Settings(), installedConfig()).finish(); assertNull(a.song); assertEquals(0f, a.seconds); assertTrue(a.text().isNotEmpty())
        val r = SongFileReader("scurt", 48000, Sync2Settings(), installedConfig()); r.feed(FloatArray(48000 * 4) { (0.4 * kotlin.math.sin(it * 0.06)).toFloat() }); val b = r.finish(); assertEquals(4f, b.seconds, 0.1f); assertTrue(b.drops.isEmpty() && b.text().isNotEmpty())
    }

    /** The guesses about delays are guesses: more pictures a second make them shorter, and the lead is taken off only where a beat is expected. */
    @Test fun theDelays() {
        assertTrue(LatencyGuess.wall(60) < LatencyGuess.wall(30)); assertTrue(LatencyGuess.heads(40) < LatencyGuess.heads(20)); assertTrue(LatencyGuess.wall(60) in 40..150 && LatencyGuess.heads(30) in 60..200)
        assertTrue(LatencyGuess.wall(0) > 0); assertEquals(LatencyGuess.wall(60) - 40, LatencyGuess.expected(LatencyGuess.wall(60), 40))
    }

    /** What the owner has set comes back as it was, and values from nowhere are brought back inside. */
    @Test fun theStoredSettings() {
        val s = Sync2Preset.CLUB.apply(Sync2Settings(genre = "TECHNO", audioOffsetMs = -40, motionOffsetMs = 120)); assertEquals(s, Json.decodeFromString(Sync2Settings.serializer(), Json.encodeToString(Sync2Settings.serializer(), s)))
        val far = Sync2Settings(intensity = 900, bass = -5, movement = 101, audioOffsetMs = 99999, motionOffsetMs = -99999, genre = "nu exista", preset = "nici asta").checked(); assertEquals(far, far.checked()); assertTrue(far.intensity == 100 && far.bass == 0 && far.movement == 100); assertTrue(abs(far.audioOffsetMs) <= 500 && abs(far.motionOffsetMs) <= 500)
        val t = Taste().after(Feedback.LIKE, listOf("e:plasma")); assertEquals(t, Json.decodeFromString(Taste.serializer(), Json.encodeToString(Taste.serializer(), t)))
    }
}
