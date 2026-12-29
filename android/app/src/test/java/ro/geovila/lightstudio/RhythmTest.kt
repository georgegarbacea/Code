package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tanh

/** A made-up song of a given kind: where the kick, the snare, the chords and the bass fall inside the bar, and a verse / chorus form. */
class Genre(val name: String, val bpm: Float, val meter: Int, val kick: List<Float>, val snare: List<Float>, val chord: List<Float>, val bass: List<Float>) {
    companion object {
        const val LENGTH = 110f
        fun chorus(t: Float): Boolean { val f = t / LENGTH; return f in 0.3f..0.5f || f in 0.72f..0.95f }
        val ALL = listOf(
            Genre("house", 126f, 4, listOf(0f, 1f, 2f, 3f), listOf(1f, 3f), listOf(0.5f, 1.5f, 2.5f, 3.5f), listOf(0.5f, 1.5f, 2.5f, 3.5f)),
            Genre("pop", 100f, 4, listOf(0f, 2f, 2.5f), listOf(1f, 3f), listOf(0f, 2f), listOf(0f, 2f)),
            Genre("balada", 72f, 4, listOf(0f, 2.5f), listOf(2f), listOf(0f, 1f, 2f, 3f), listOf(0f, 2f)),
            Genre("rock", 140f, 4, listOf(0f, 2f, 2.5f), listOf(1f, 3f), listOf(0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f), listOf(0f, 1f, 2f, 3f)),
            Genre("manele", 92f, 4, listOf(0f, 1f, 2f, 3f), listOf(0.75f, 1.5f, 2.75f, 3.5f), listOf(0.5f, 1.5f, 2.5f, 3.5f), listOf(0f, 1.5f, 2f, 3.5f)),
            Genre("trap", 140f, 4, listOf(0f, 1.5f, 2.75f), listOf(2f), listOf(0f), listOf(0f, 1.5f)),
            Genre("hora", 120f, 2, listOf(0f), listOf(0.5f, 1.5f), listOf(0.5f, 1.5f), listOf(0f, 1f)),
            Genre("vals", 150f, 3, listOf(0f), listOf(), listOf(1f, 2f), listOf(0f)),
            Genre("dnb", 174f, 4, listOf(0f, 2.5f), listOf(1f, 3f), listOf(0f), listOf(0f, 1.5f)))
    }

    /** Feeds the whole song, hop by hop; [noise] > 0 = through a microphone in a noisy room. */
    fun play(noise: Float, an: AudioAnalyzer = AudioAnalyzer(44100, 512), from: Float = 0f, until: Float = LENGTH, see: (Float, AudioFeatures) -> Unit) {
        val sr = 44100; an.adaptive = noise > 0f; if (noise > 0f) an.ambientDb = 20 * log10(noise)
        val rnd = java.util.Random(3); val spb = 60f / bpm; val total = ((until / (spb * meter)).toInt() * meter * spb * sr).toInt(); val buf = FloatArray(512); var n = ((from / (spb * meter)).toInt() * meter * spb * sr).toInt(); var pn = 0f; val w = 2 * PI.toFloat()
        while (n < total) {
            for (i in 0 until 512) {
                val t = n / sr.toFloat(); val b = t / spb; val inBar = b % meter; val bar = (b / meter).toInt(); val ch = chorus(t); val intro = t < 8f; var s = 0f
                fun since(l: List<Float>): Float { var m = 99f; for (x in l) { var d = inBar - x; if (d < 0) d += meter; if (d < m) m = d }; return m * spb }
                val k = since(kick); val sn = since(snare); val c = since(chord); val ba = since(bass)
                if (!intro) s += sin(w * (48f * k + 3f * (1 - exp(-30f * k)))) * exp(-k * 9f) * 0.6f
                val nz = rnd.nextGaussian().toFloat(); val hp = nz - pn; pn = nz
                if (!intro && snare.isNotEmpty()) s += nz * exp(-sn * 20f) * (if (ch) 0.2f else 0.13f)
                val f0 = floatArrayOf(110f, 87.3f, 130.8f, 98f)[bar % 4]
                s += (sin(w * f0 * 2 * t) + sin(w * f0 * 2.52f * t) + sin(w * f0 * 3 * t)) / 3f * (0.12f + 0.2f * exp(-c * 4f)) * (if (ch) 1.5f else 0.8f)
                if (!intro) s += sin(w * f0 * 0.5f * t) * exp(-ba * 3f) * 0.25f
                val t8 = ((b * 2) % 1f) * spb / 2; if (!intro) s += hp * exp(-t8 * 60f) * (if (ch) 0.12f else 0.05f)
                s += sin(w * (330f * t - 40f / 1.3f / 6.28f * kotlin.math.cos(t * 1.3f))) * (if (ch) 0.16f else 0.1f) * (0.6f + 0.4f * sin(t * 2.1f))
                buf[i] = tanh(s) * (if (ch) 0.6f else 0.45f) * (if (noise > 0f) 0.35f else 1f) + noise * rnd.nextGaussian().toFloat()
                n++
            }
            see(n / sr.toFloat(), an.process(buf))
        }
    }
}

/** The beat, the first beat of the bar and the parts of the song, on nine kinds of music, from the phone and through a microphone. */
class RhythmTest {
    /** A party goes from a slow song straight into a quick one and back: the new beat is counted within a few seconds, and never half as fast where a bass drum is on every beat. */
    @Test fun straightIntoAnotherSong() {
        val techno = Genre("techno", 132f, 4, listOf(0f, 1f, 2f, 3f), listOf(), listOf(), listOf(0.25f, 0.5f, 0.75f, 1.25f, 1.5f, 1.75f, 2.25f, 2.5f, 2.75f, 3.25f, 3.5f, 3.75f)); fun of(n: String) = Genre.ALL.first { it.name == n }
        val an = AudioAnalyzer(44100, 512); val told = ArrayList<String>(); val late = ArrayList<Float>()
        for (g in listOf(of("balada"), of("house"), of("pop"), techno, of("balada"), techno, of("rock"), of("house"))) {
            var first = -1f; var good = 0; var all = 0; var t0 = -1f; val far = if (told.isEmpty()) 34f else 28f
            g.play(0f, an, 10f, far) { t, a -> if (t0 < 0f) t0 = t; val ok = abs(a.bpm / g.bpm - 1f) < 0.04f; if (ok && first < 0f) first = t - t0; if (t - t0 > 9f) { all++; if (ok) good++ } }
            told += "%s %.1f s, then %d%%".format(g.name, first, 100 * good / all); if (told.size > 1) late += if (first < 0f) 99f else first; assertTrue("${g.name}: $told", good > 0.9f * all)
        }
        println("SYNC straight into another song: $told"); assertTrue("too late: $told", late.max() < 7.5f && late.average() < 5f)
    }

    /** Trap and hip-hop have one snare in four quick beats: they are counted slowly within seconds, and what really is quick is not. */
    @Test fun theSnareOnThreeIsASlowSong() {
        fun of(n: String) = Genre.ALL.first { it.name == n }
        val slow = Genre("trap", 148f, 4, listOf(0f, 1.5f, 2.75f), listOf(2f), listOf(0f), listOf(0f, 1.5f)); val an = AudioAnalyzer(44100, 512); val told = ArrayList<String>(); val late = ArrayList<Float>(); var halved = 0
        for (g in listOf(of("house"), slow, of("house"), slow, of("rock"), of("dnb"))) { var first = -1f; var t0 = -1f
            g.play(0f, an, 10f, if (told.isEmpty()) 30f else 24f) { t, a -> if (t0 < 0f) t0 = t; if (abs(a.bpm / g.bpm - 0.5f) < 0.02f) { if (first < 0f) first = t - t0; if (g !== slow) halved++ } }
            told += "%s half after %.1f s".format(g.name, first); if (g === slow) late += if (first < 0f) 99f else first }
        println("SYNC the snare on three: $told"); assertTrue("$told", late.max() < 4.7f); assertTrue("quick songs are not halved: $told", halved == 0)
    }

    class Score(val name: String, val tempo: Int, val onBeat: Int, val late: Float, val ones: Int, val chorus: Int, val verse: Int, val meter: Int, val drops: Int)

    private fun score(g: Genre, noise: Float): Score {
        val spb = 60f / g.bpm; val an = MusicAnalyst(); var lastB = 0; var lastD = 0; var ok = 0; var n = 0; var on = 0; var beats = 0; val late = ArrayList<Float>(); var ones = 0; var c1 = 0; var c0 = 0; var v1 = 0; var v0 = 0; var drops = 0; val tempos = ArrayList<Float>(); var m3 = 0
        g.play(noise) { t, a ->
            val drop = a.dropCount != lastD; lastD = a.dropCount; if (drop) drops++
            val m = an.update(a, drop, 512f / 44100f)
            if (t > 20f) {
                n++; val r = a.bpm / g.bpm; tempos += a.bpm; if (abs(r - 1) < 0.03f || abs(r - 2) < 0.05f || abs(r - 0.5f) < 0.02f) ok++
                if (a.meter == 3) m3++
                if (a.beatCount != lastB) { beats++; val b = t / spb; val o = (b - round(b)) * spb; if (abs(o) < 0.07f) { on++; late += o }
                    val g4 = if (g.meter == 2) 2 else 4; val slow = r < 0.7f        // counted at half speed, two beats make a bar
                    if ((a.beatCount % (if (slow) 2 else g4) == 0) == (Math.floorMod(round(b).toInt(), g.meter) == 0) && abs(o) < 0.07f) ones++ }
                val high = m.part == SongPart.CHORUS || m.part == SongPart.DROP
                if (Genre.chorus(t)) { c1++; if (high) c0++ } else { v1++; if (!high) v0++ }
            }
            lastB = a.beatCount
        }
        tempos.sort(); late.sort()
        val s = Score(g.name, 100 * ok / n, 100 * on / max(1, beats), if (late.isEmpty()) 0f else late[late.size / 2] * 1000, 100 * ones / max(1, beats), 100 * c0 / max(1, c1), 100 * v0 / max(1, v1), 100 * m3 / n, drops)
        println("RY %-9s %-8s tempo %3.0f gasit %5.1f (%3d%%)  pe bataie %3d%% (%+3.0f ms)  masura %3d%%  3/4 %3d%%  refren %3d%% strofa %3d%%  dropuri %d".format(if (noise > 0f) "microfon" else "telefon", s.name, g.bpm, tempos[tempos.size / 2], s.tempo, s.onBeat, s.late, s.ones, s.meter, s.chorus, s.verse, s.drops))
        return s
    }

    @Test fun nineKindsOfMusic() {
        val jobs = listOf(0f, 0.012f).flatMap { z -> Genre.ALL.map { it to z } }
        val r = jobs.parallelStream().map { (g, z) -> score(g, z) }.toList()
        for ((k, z) in listOf("telefon", "microfon").withIndex()) { val p = r.subList(k * 9, k * 9 + 9); println("RY == $z: tempo ${p.map { it.tempo }.average().toInt()}, pe bataie ${p.map { it.onBeat }.average().toInt()}, masura ${p.map { it.ones }.average().toInt()}, refren ${p.map { it.chorus }.average().toInt()}, strofa ${p.map { it.verse }.average().toInt()}") }
        val phone = r.subList(0, 9); val room = r.subList(9, 18)
        for (s in phone) { assertTrue("${s.name}: tempo ${s.tempo}", s.tempo > 95); assertTrue("${s.name}: on the beat ${s.onBeat}", s.onBeat > 70); assertTrue("${s.name}: chorus ${s.chorus}, verse ${s.verse}", s.chorus > 75 && s.verse > 70); assertTrue("${s.name}: late by ${s.late}", abs(s.late) < 30f) }
        assertTrue("bars " + phone.map { it.ones }, phone.map { it.ones }.average() > 85); assertTrue("waltz", phone.first { it.name == "vals" }.meter > 90 && phone.filter { it.name != "vals" }.all { it.meter < 10 })
        assertTrue("room, beat " + room.map { it.onBeat }, room.map { it.onBeat }.average() > 85); assertTrue("room, parts", room.all { it.chorus > 60 && it.verse > 70 })
    }

    /** The test recording holds the rhythm (it can be played back to the beat tracker), no sound and nothing private. */
    @Test fun theTestRecordingCanBeReplayed() {
        val g = Genre.ALL.first { it.name == "pop" }; val rec = TestRecorder("proba", 30f); val e = ShowEngine(AppConfig()); val beats = ArrayList<Float>(); var last = 0; val st = ShowState(mode = Mode.PARTY, partyStyle = "ai")
        AudioAnalyzer.tap = rec
        class Enough : RuntimeException()
        try { g.play(0f) { t, a -> if (a.beatCount != last) { last = a.beatCount; beats += t }; rec.frame(512f / 44100f, a, e.step(512f / 44100f, a, st), st, 30f, 0); if (rec.done) throw Enough() } } catch (_: Enough) {} finally { AudioAnalyzer.tap = null }
        val text = rec.text(); println("RY proba ${text.length / 1024} KB pentru 30 s, ${text.lines().size} randuri"); println("RY " + text.lines().filter { it.isNotEmpty() }.groupingBy { it[0] }.eachCount())
        assertTrue("size ${text.length}", text.length < 40_000)
        for (secret in listOf("192.168", AppConfig().ledNode.ip, "pin", "parola ", "Wi-Fi")) assertTrue("contains $secret", !text.contains(secret, true))
        val tr = BeatTracker(44100f / 512f); val again = ArrayList<Float>(); var n = 0; var c = 0
        for ((x, s) in TestRecorder.hops(text)) { tr.feed(x[0], x[1], x[2], s, false); n++; if (tr.beatCount != c) { c = tr.beatCount; again += n * 512f / 44100f } }
        val late = beats.filter { it > 12f && it < 29f }; val same = late.count { b -> again.any { abs(it - b) < 0.05f } }
        println("RY reluare: $same din ${late.size} batai la fel"); assertTrue("$same of ${late.size}", late.size > 20 && same >= late.size * 0.9f)
    }

    /** The accents of the lights follow the drum: a bass between the beats is not taken for a kick. */
    @Test fun kicksAreTheDrumAndNotTheBass() {
        for (name in listOf("house", "pop", "rock", "manele", "hora")) { val g = Genre.ALL.first { it.name == name }; val spb = 60f / g.bpm; var last = 0; var hit = 0; var wrong = 0; val found = HashSet<Int>(); var real = 0
            class Enough : RuntimeException()
            // (a snare or a bass note on the beat is an accent too: wrong is what falls between the beats)
            try { g.play(0f) { t, a -> if (t > 60f) throw Enough(); if (a.kickCount != last) { last = a.kickCount; if (t > 20f) { val b = (t / spb) % g.meter
                val d = g.kick.minOf { k -> val x = ((b - k) % g.meter + g.meter) % g.meter; minOf(x, g.meter - x) } * spb; if (d < 0.09f) { hit++; found += (t / spb).toInt() } else if (abs(b - round(b)) * spb > 0.09f) wrong++ } } } } catch (_: Enough) {}
            real = (40f / spb / g.meter * g.kick.size).toInt()
            println("RY lovituri $name: bune $hit din $real, gresite $wrong"); if (name != "manele") assertTrue("$name: $wrong wrong, $hit right", wrong <= hit * 0.15f)          // (there the bass and the snare together between the beats are the rhythm)
            assertTrue("$name: $hit of $real", hit >= real * 0.7f) }
    }

    /** What the second recording from the chalet showed: one last hit that ends the song is no drop, what follows a drop at full strength is no verse, and a new song is measured by itself. */
    @Test fun oneSongAfterAnother() {
        val an = MusicAnalyst(); val dt = 0.02f; var t = 0f; var beat = 0f; var kick = 0; val seen = ArrayList<Pair<Float, SongPart>>()
        fun play(s: Float, bpm: Float, db: Float, en: Float, quiet: Boolean = false, build: Float = 0f, drop: Boolean = false) { var first = drop; var k = 0f
            while (k < s) { val was = beat.toInt(); beat += dt * bpm / 60f; if (!quiet && beat.toInt() != was) kick++
                val m = an.update(AudioFeatures(t = t, energy = en, buildup = build * k / s, breakdown = quiet, bpm = bpm, bpmConfidence = 0.8f, beatCount = beat.toInt(), beatPhase = beat % 1f, kickCount = kick, silent = false, loudDb = db, fullDb = db - 5f), first, dt); first = false
                if (seen.isEmpty() || seen.last().second != m.part) seen += t to m.part; k += dt; t += dt } }
        fun at(x: Float) = seen.last { it.first <= x }.second
        play(20f, 150f, -15f, 0.6f); play(8f, 150f, -22f, 0.4f, quiet = true, build = 1f); val d1 = t; play(24f, 150f, -14f, 0.7f, drop = true)
        val end = t; play(0.8f, 150f, -12f, 0.6f, drop = true); play(9f, 150f, -26f, 0.25f, quiet = true)          // the last chord rings out
        play(6f, 126f, -22f, 0.45f, quiet = true, build = 1f); val d2 = t; play(30f, 126f, -20f, 0.6f, drop = true)
        println("RY parti " + seen.joinToString { "%.1f %s".format(it.first, it.second) })
        assertEquals(SongPart.DROP, at(d1 + 2f)); assertEquals("still the drop's strength", SongPart.CHORUS, at(d1 + 9f))
        assertTrue("the last hit is over soon: ${at(end + 3.5f)}", at(end + 3.5f) == SongPart.BREAK || at(end + 3.5f) == SongPart.BUILD)
        assertEquals(SongPart.DROP, at(d2 + 2f)); assertEquals("softer than the last song, yet its own drop", SongPart.CHORUS, at(d2 + 10f))
    }

    /** Kick on the beat, and between two kicks a note of the bass that is as loud or louder, as in much dance music: the beat is where the drum is, and the light, too. */
    @Test fun theDrumIsTheBeatAndNotTheBassBetween() {
        val spb = 60.0 / 130.0; val rate = 44100
        fun song(much: Double) = { t: Double -> val b = t / spb; val p = (b - Math.floor(b)) * spb; val q = p - spb / 2; val on = t > 0.5
            var v = if (on) 0.6 * Math.exp(-p * 22) * Math.sin(2 * Math.PI * (48 * p + 2.6 * (1 - Math.exp(-p * 45)))) + 0.25 * Math.exp(-p * 40) * Math.sin(2 * Math.PI * 190 * p) else 0.0
            if (on && q in 0.0..0.2) for (h in 1..6) v += much * 0.2 / h * Math.sin(2 * Math.PI * 55 * h * q) * minOf(1.0, q / 0.004) * minOf(1.0, (0.2 - q) / 0.03)
            v + 0.02 * Math.sin(2 * Math.PI * 440 * t) }
        for (much in listOf(0.5, 1.0, 1.6)) { val f = song(much); val an = AudioAnalyzer(rate, 512).also { it.ambientDb = -60f }; val e = ShowEngine(ReplayLab.named(), 11); val st = ReplayLab.state(); val x = FloatArray(735); var at = 0L; var ok = 0; var n = 0; var sure = 0; val light = FloatArray(8); var last = 0f
            for (k in 0 until 60 * 40) { for (i in x.indices) x[i] = f((at + i) / rate.toDouble()).toFloat(); at += x.size; val a = an.process(x); val fr = e.step(ReplayLab.DT, a, st); val t = at / rate.toDouble(); val ph = t / spb - Math.floor(t / spb)
                val l = fr.preview.d.let { d -> var s = 0f; for (i in d.indices step 3) s += maxOf(d[i], d[i + 1], d[i + 2]).pow(2.2f); s / (d.size / 3) }
                if (t > 12) { val off = Math.abs(e.stage2.clock.phase - ph).let { minOf(it, 1 - it) }; n++; if (off < 0.2) ok++; if (a.drumOn > 0.5f) sure++; light[(ph * 8).toInt()] += maxOf(0f, l - last) }; last = l }
            val on = light[7] + light[0] + light[1]; val between = light[3] + light[4] + light[5]; println("SYNC drum and bass between $much: clock right ${100 * ok / n}%, sure ${100 * sure / n}%, light on the drum ${"%.2f".format(on)} between ${"%.2f".format(between)}")
            assertTrue("$much: the clock is on the drum ${100 * ok / n}%", ok > 0.9 * n); assertTrue("$much: and knows it ${100 * sure / n}%", sure > 0.6 * n); assertTrue("$much: the light rises on the drum $on and not between $between", on > 1.6f * between) }
    }

    /** A bass that is held and a voice that hums are no drum, and a drum alone is one. */
    @Test fun whatIsADrum() {
        fun count(f: (Double) -> Double): Int { val m = DrumMark(44100); val x = FloatArray(512); var n = 0; var up = false; for (k in 0 until 86 * 12) { for (i in x.indices) x[i] = f((k * 512 + i) / 44100.0).toFloat(); val v = m.feed(x, false); if (v > 0.35f && !up) n++; up = v > 0.35f }; return n }
        val kick = { t: Double -> val p = t % 0.5; 0.6 * Math.exp(-p * 22) * Math.sin(2 * Math.PI * (48 * p + 2.6 * (1 - Math.exp(-p * 45)))) + 0.25 * Math.exp(-p * 40) * Math.sin(2 * Math.PI * 190 * p) }
        val note = { t: Double -> val p = t % 0.5; if (p > 0.24) 0.0 else (1..5).sumOf { 0.25 / it * Math.sin(2 * Math.PI * 55 * it * p) } * minOf(1.0, p / 0.004) * minOf(1.0, (0.24 - p) / 0.03) }
        val hum = { t: Double -> 0.3 * Math.sin(2 * Math.PI * 160 * t + 3 * Math.sin(2 * Math.PI * 5 * t)) }; val clap = { t: Double -> val p = t % 0.5; 0.5 * Math.exp(-p * 45) * Math.sin(2 * Math.PI * 220 * p) * Math.sin(2 * Math.PI * 1300 * p) }
        val n = listOf(kick, note, hum, clap).map { count(it) }; println("SYNC drums $n"); assertTrue("$n", n[0] in 19..24 && n[1] <= 2 && n[2] <= 2 && n[3] <= 2)
    }
}
