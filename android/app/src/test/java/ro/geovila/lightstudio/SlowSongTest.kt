package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.*
import kotlin.random.Random

/** A slow song stays a slow song, also in a chorus with the whole band: its tempo, the ways of the heads and the pictures on the wall. */
class SlowSongTest {
  private class Part(val name: String, val bars: Int, val kick: FloatArray = floatArrayOf(), val snare: Float = 0f, val hats: Float = 0f, val piano: Float = 0.2f, val voice: Float = 0.25f, val pad: Float = 0f, val bass: Float = 0f, val crash: Boolean = false)
  /** A great voice over a piano, at first alone, then with a whole band: slow, but loud. */
  private class Ballad(val name: String, val bpm: Double, val parts: List<Part>, seed: Int = 3) { private val r = Random(seed); private val nz = Random(seed + 1); val s = 60 / bpm; val seconds = parts.sumOf { it.bars } * 4 * s
    private val roots = intArrayOf(45, 41, 48, 43); private val third = intArrayOf(3, 4, 4, 4); private val from = parts.runningFold(0) { a, p -> a + p.bars }
    private val mel = IntArray(4096); private val start = DoubleArray(4096); private val lens = IntArray(4096); private var ph = 0.0; private var hp = 0f
    init { var i = 0; while (i < 4096) { val l = 1 + r.nextInt(4); val n = if (r.nextFloat() < 0.18f) 0 else 57 + intArrayOf(0, 3, 5, 7, 10, 12, 15)[r.nextInt(7)]; for (k in 0 until l) if (i + k < 4096) { mel[i + k] = n; start[i + k] = i.toDouble(); lens[i + k] = l }; i += l } }
    private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)
    fun part(t: Double) = parts[min(parts.size - 1, from.indexOfLast { it <= (t / s / 4) })]
    fun at(t: Double): Float { val beat = t / s; val bar = (beat / 4).toInt(); val pi = from.indexOfLast { it <= bar }.coerceAtMost(parts.size - 1); val p = parts[pi]; val b = beat % 4; val c = bar % 4; val n = nz.nextFloat() - 0.5f; hp = 0.7f * hp + n; val hiss = n - 0.3f * hp; var v = 0.0
      if (p.piano > 0) { val a8 = (beat * 2 % 1) * s / 2; val e8 = (b * 2).toInt(); val acc = if (e8 % 4 == 0) 1.0 else if (e8 % 2 == 0) 0.7 else 0.5; for (k in intArrayOf(12, 12 + third[c], 19, 24)) for (h in 1..4) v += p.piano * acc / h / 2.2 * sin(2 * PI * hz(roots[c] + k) * h * t) * exp(-a8 * (3 + h)) * min(1.0, a8 * 300)
        val a2 = (beat % 2) * s; for (h in 1..5) v += p.piano * 1.3 / h * sin(2 * PI * hz(roots[c] - 12) * h * t) * exp(-a2 * (1.5 + 0.6 * h)) * min(1.0, a2 * 200) }
      if (p.voice > 0) { val q = (beat * 2).toInt() % 4096; val m = mel[q]; if (m > 0) { val into = (beat * 2 - (beat * 2).toInt() + (q - start[q])) * s / 2; val left = lens[q] * s / 2 - into; ph += hz(m) * (1 + 0.012 * min(1.0, into * 2) * sin(2 * PI * 5.6 * t)) / 44100; val amp = min(1.0, into * 18) * min(1.0, left * 14); for (h in 1..14) { val f = hz(m) * h; v += p.voice * amp * (exp(-((f - 700) / 420).pow(2)) + 0.6 * exp(-((f - 1300) / 380).pow(2)) + 0.35 * exp(-((f - 2900) / 600).pow(2)) + 0.12) * sin(2 * PI * ph * h) / 1.6 }; if (into < 0.06) v += p.voice * 0.7 * hiss } }
      if (p.pad > 0) for (k in intArrayOf(0, 12, 12 + third[c], 19, 24, 24 + third[c])) for (h in 1..3) v += p.pad / h * sin(2 * PI * hz(roots[c] + k) * h * t * (1 + 0.001 * k))
      if (p.bass > 0) { val a2 = (beat % 2) * s; v += p.bass * (sin(2 * PI * hz(roots[c] - 12) * t) + 0.4 * sin(4 * PI * hz(roots[c] - 12) * t)) * exp(-a2 * 0.8) }
      for (k in p.kick) { val a = ((b - k + 4) % 4) * s; if (a < 0.4) v += 0.75 * sin(2 * PI * (48 * a + 2 * (1 - exp(-a * 30)))) * exp(-a * 11) }
      if (p.snare > 0) { val a = ((beat + 1) % 2) * s; v += p.snare * (n * 1.6 + 0.5 * sin(2 * PI * 190 * a)) * exp(-a * 11) }
      if (p.hats > 0) v += p.hats * hiss * exp(-(beat * 2 % 1) * s / 2 * 14)
      if (p.crash && beat - from[pi] * 4 < 6) v += 0.18 * hiss * exp(-(beat - from[pi] * 4) * s * 0.9)
      return tanh(v * 0.55).toFloat() } }
    private fun ballad(name: String, bpm: Double, k: FloatArray) = Ballad(name, bpm, listOf(Part("verse", 6, piano = 0.16f, voice = 0.2f), Part("chorus", 6, piano = 0.24f, voice = 0.38f, pad = 0.03f, bass = 0.12f), Part("verse", 6, floatArrayOf(0f, 2f), 0.12f, 0.07f, 0.18f, 0.24f, 0.02f, 0.14f), Part("band", 16, k, 0.42f, 0.13f, 0.27f, 0.47f, 0.06f, 0.23f, true)))

    private class Seen(val slowTempo: Float, val travel: Float, val peak: Float, val wall: Float, val storm: Int, val drops: Int, val white: Int, val pictures: List<String>, val moves: Set<String>, val verse: Float, val band: Float, val beam: Float)
    /** The whole show with it, the storm allowed; [from] = when the listening begins to count. */
    private fun play(at: (Double) -> Float, seconds: Double, bpm: ClosedFloatingPointRange<Float>, from: Double, set: Sync2Settings = Sync2Settings(), part: (Double) -> String): Seen {
        val cfg = ReplayLab.named(); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(set).copy(syncMax = true); val buf = FloatArray(735); val px = FloatArray(2); val py = FloatArray(2); var was: FloatArray? = null
        var n = 0; var right = 0; var way = 0f; val fast = ArrayList<Float>(); var wall = 0f; var light = 0f; var storm = 0; var white = 0; val pics = ArrayList<String>(); val moves = HashSet<String>(); var verse = 0f; var verseN = 0; var band = 0f; var bandN = 0; var beam = 0f
        for (k in 0 until (seconds * 60).toInt() - 1) { val t = k / 60.0; for (i in buf.indices) buf[i] = at((k * 735L + i) / 44100.0); val a = an.process(buf); val f = e.step(ReplayLab.DT, a, st); val s = e.stage2
            val d = f.preview.d; val v = FloatArray(d.size / 3) { max(d[it * 3], max(d[it * 3 + 1], d[it * 3 + 2])) }; val mean = v.average().toFloat(); var go = 0f; f.heads.forEachIndexed { i, h -> go = max(go, hypot((h.px - px[i]) * cfg.fixtures[i].panSpanDeg, (h.py - py[i]) * cfg.fixtures[i].tiltSpanDeg) * 60f); px[i] = h.px; py[i] = h.py }
            if (t > from) { n++; if (a.bpm in bpm) right++; way += go; fast += go; was?.let { w -> for (i in v.indices) wall += abs(v[i] - w[i]) / v.size }; light += mean; if (s.storm) storm++; if (f.heads.any { it.dimmer > 0.02f && it.rgb == 0xFFFFFF }) white++
                if (s.lull < 0.5f && pics.lastOrNull() != s.base.effectId) pics += s.base.effectId; moves += s.heads.move.name; if (part(t) == "verse") { verse += mean; verseN++ } else if (part(t) == "band") { band += mean; bandN++; beam += f.heads.maxOf { it.dimmer } } }
            was = v }
        return Seen(right.toFloat() / n, way / n, fast.sorted()[n * 99 / 100], wall / light * 60f, storm, e.stage2.drops, white, pics, moves, verse / max(1, verseN), band / max(1, bandN), beam / max(1, bandN)) }

    @Test fun aSlowSongStaysSlow() {
        val songs = listOf(ballad("65", 65.0, floatArrayOf(0f, 1.5f, 2f, 3.5f)), ballad("74", 74.0, floatArrayOf(0f, 1.5f, 2f, 3.5f)), ballad("simple 68", 68.0, floatArrayOf(0f, 2f)))
        val club = ReplayLab.club(); val all = (songs.map { s -> { play(s::at, s.seconds, (s.bpm * 0.97).toFloat()..(s.bpm * 1.03).toFloat(), 20.0, if (s.name == "74") ReplayLab.lively else Sync2Settings()) { s.part(it).name } } } + { play(club::at, 62.0, 124f..128f, 30.5, ReplayLab.lively) { club.partAt(it).name } }).parallelStream().map { it() }.toList(); val dance = all.last()
        for ((s, x) in songs.map { it.name }.plus("club").zip(all)) println("SYNC slow song %-10s tempo %.0f%% heads %.0f°/s (99%% under %.0f) wall %.2f storm %d drops %d white %d light %.2f > %.2f beam %.2f moves %d pictures %s".format(java.util.Locale.US, s, 100 * x.slowTempo, x.travel, x.peak, x.wall, x.storm, x.drops, x.white, x.verse, x.band, x.beam, x.moves.size, x.pictures))
        for (x in all.take(3)) {
            assertTrue("counted as slow as it is: ${x.slowTempo}", x.slowTempo > 0.97f)
            assertTrue("the heads take their time: ${x.travel} ${x.peak}", x.travel in 1.5f..20f && x.peak < 80f); assertTrue("so does the wall: ${x.wall}, dancing ${dance.wall}", x.wall < 0.45f * dance.wall)
            assertEquals("no storm, though it is allowed", 0, x.storm); assertEquals("no drop", 0, x.drops); assertEquals("no white", 0, x.white)
            assertTrue("but the chorus is brighter: ${x.verse} ${x.band}", x.band > 1.2f * x.verse); assertTrue("and never as much as in dance music: ${x.beam} ${dance.beam}", x.beam > 0.08f)
            assertTrue("many pictures: ${x.pictures}", x.pictures.size >= 4 && x.pictures.toSet().size == x.pictures.size); assertTrue("${x.moves}", x.moves.size >= 5)
        }
        assertTrue("dance music is what it was: ${dance.travel} ${dance.storm}", dance.travel > 60f && dance.storm > 300 && dance.slowTempo > 0.97f)
    }

    /** What is quick is not counted slowly because of it, nor the other way round: songs of different bands, drums and tempos. */
    @Test fun everySongKeepsItsTempo() {
        fun band(name: String, bpm: Double, vararg k: Float) = Ballad(name, bpm, listOf(Part("a", 4, piano = 0.12f, voice = 0.2f), Part("b", 24, k, 0.35f, 0.1f, 0.14f, 0.3f, 0.04f, 0.18f))).let { Triple(name to bpm, it.seconds, it::at as (Double) -> Float) }
        fun lab(name: String, bpm: Double, vararg k: Float) = LabSong(name, bpm, listOf(LabPart("a", 16, pad = 0.05f, tune = 0.07f), LabPart("b", 96, kick = 0.7f, snare = 0.25f, hats = 0.1f, bass = 0.2f, pad = 0.07f, tune = 0.14f, pattern = k))).let { Triple(name to bpm, it.seconds, it::at as (Double) -> Float) }
        val songs = listOf(110.0, 126.0, 150.0).map { b -> ReplayLab.club(b).let { Triple("club" to b, 60.0, it::at as (Double) -> Float) } } + listOf(band("rock", 138.0, 0f, 2f), band("rock", 116.0, 0f, 2.5f), lab("pop", 112.0, 0f, 2.5f), lab("disco", 124.0, 0f, 1f, 2f, 3f), lab("one kick", 138.0, 0f),
            band("ballad", 62.0, 0f, 2.5f), band("ballad", 70.0, 0f, 0.5f, 1.5f, 2f, 3.5f), band("ballad", 76.0, 0f, 2f), lab("eighths", 65.0, 0f, 1.5f, 2f, 3.5f), lab("eighths", 74.0, 0f, 1.5f), lab("simple", 68.0, 0f, 2f))
        val got = songs.parallelStream().map { (name, seconds, at) -> val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); var n = 0; var right = 0; val secs = min(66.0, seconds - 1)
            for (k in 0 until secs.toInt() * 60) { for (i in buf.indices) buf[i] = at((k * 735L + i) / 44100.0); val a = an.process(buf); if (k > (secs - 20) * 60) { n++; if (abs(a.bpm / name.second - 1) < 0.03) right++ } }; name to right.toFloat() / n }.toList()
        println("SYNC the tempo of all kinds of songs $got"); for ((name, r) in got) assertTrue("$name: $r", r > 0.95f)
    }
}
