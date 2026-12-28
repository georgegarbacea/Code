package ro.geovila.lightstudio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** The climb before the drop is seen: more and more light and movement, although the drum is silent just then. The first time by ear, the second time by heart. */
class CrescendoTest {
    private class Step(val t: Float, val rise: Float, val force: Float, val wall: Float, val head: Float, val way: Float, val known: Boolean)
    private class Run(val steps: List<Step>, val drops: List<Float>, val flashes: Int, val ways: Set<Int>) {
        fun of(a: Double, b: Double, v: (Step) -> Float) = steps.filter { it.t >= a && it.t < b }.map(v).average().toFloat()
        fun top(a: Double, b: Double, v: (Step) -> Float) = steps.filter { it.t >= a && it.t < b }.maxOf(v)
    }
    private fun play(s: LabSong, keeper: ScoreKeeper? = null, seed: Int = 6, max: Boolean = false, set: Sync2Settings = Sync2Settings(), ear: (Float) -> Float = { it }): Run {
        val cfg = ReplayLab.named(); val e = ShowEngine(cfg, seed); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(set).copy(syncMax = max); val buf = FloatArray(735); val px = FloatArray(2); val py = FloatArray(2)
        val out = ArrayList<Step>(); val drops = ArrayList<Float>(); var n = 0; var arr = 0; val ways = HashSet<Int>(); val eye = List(3) { ReplayLab.Flash(if (it < 2) 0.05f else 0.2f) }
        for (k in 0 until (s.seconds * 60).toInt() - 1) { for (i in buf.indices) buf[i] = ear(s.at((k * 735L + i) / 44100.0)); val a = an.process(buf); val t = (k + 1) / 60f
            val c = keeper?.step(a, ReplayLab.DT); if (keeper != null && k % 60 == 0 && keeper.playing == null) keeper.search(); e.score = c
            val f = e.step(ReplayLab.DT, a, st); val d = e.stage2; keeper?.mood(d.sense.drive, ReplayLab.DT, d.sense.force, d.sense.rise)
            if (d.arrivals != arr) { arr = d.arrivals; keeper?.dropHeard(MusicSense.LASTING_S) }; if (d.drops != n) { n = d.drops; drops += t; keeper?.dropHeard() }
            var g = 0f; f.heads.forEachIndexed { i, h -> g = max(g, hypot((h.px - px[i]) * cfg.fixtures[i].panSpanDeg, (h.py - py[i]) * cfg.fixtures[i].tiltSpanDeg) * 60f); px[i] = h.px; py[i] = h.py }
            val w = f.preview.d; val half = FloatArray(2); var v = 0f; for (i in w.indices step 3) { val x = max(w[i], max(w[i + 1], w[i + 2])); v += x; half[if (i < w.size / 2) 0 else 1] += x * x }
            val m = w.size / 3; if (t > 2f) { eye[0].see(t, half[0] / (m / 2)); eye[1].see(t, half[1] / (m / 2)); eye[2].see(t, f.heads.maxOf { it.dimmer }) }
            if (d.crescendo > 0.3f) ways += d.wayUp
            out += Step(t, d.crescendo, d.force, v / m, f.heads.maxOf { it.dimmer }, g, c != null) }
        keeper?.end(); return Run(out, drops, eye.maxOf { it.most() }, ways)
    }
    private val beat = 60.0 / 126
    /** A strong part, then the drum is gone and a noise grows for eight bars, then the drop; and all of it once more. */
    private fun club(seed: Long = 5) = LabSong("climbs", 126.0, listOf(LabPart("verse", 64, kick = 0.8f, snare = 0.2f, hats = 0.1f, bass = 0.25f, pad = 0.06f, tune = 0.1f), LabPart("climb", 32, pad = 0.07f, tune = 0.08f, riser = 0.35f),
        LabPart("drop", 64, kick = 0.95f, snare = 0.25f, hats = 0.12f, bass = 0.35f, pad = 0.09f, tune = 0.18f, drop = true), LabPart("climb", 32, pad = 0.07f, tune = 0.08f, riser = 0.35f), LabPart("drop", 64, kick = 0.95f, snare = 0.25f, hats = 0.12f, bass = 0.35f, pad = 0.09f, tune = 0.18f, drop = true)), seed)

    private fun grows(name: String, r: Run, d: Double, least: Float, lively: Boolean = false) {
        // the drop is at d, the climb takes 32 beats before it; the last beat belongs to the dark
        val a = d - 28 * beat; val b = d - 18 * beat; val c = d - 9 * beat; val z = d - 1.5 * beat; fun f(v: (Step) -> Float) = listOf(r.of(a, b, v), r.of(b, c, v), r.of(c, z, v))
        val wall = f { it.wall }; val head = f { it.head }; val way = f { it.way }; val up = f { it.rise }; val force = f { it.force }
        println("SYNC crescendo $name before %.1f: rise $up force $force wall $wall heads $head way $way, dark ${r.of(d - 0.8 * beat, d - 0.2 * beat) { it.wall }}, drops ${r.drops}".format(d))
        assertTrue("it is noticed: $up", up[2] > least && up[2] > up[0]); assertTrue("more and more light: $wall", wall[2] > 1.25f * wall[0]); assertTrue("on the heads, too: $head", head[2] > 1.15f * head[0]); if (lively) assertTrue("and they get livelier: $way", way[2] > 1.2f * way[0] && way[2] > 40f) else assertTrue("they rise in one long way, without haste: $way", way.all { it in 2f..40f })
        assertTrue("and then the drop: ${r.drops}", r.drops.any { abs(it - d) < 0.8f })
    }

    @Test fun byEar() { val s = club(); val r = play(s, set = ReplayLab.lively); grows("by ear", r, s.drops[0].toDouble(), 0.4f, true); grows("by ear", r, s.drops[1].toDouble(), 0.4f, true); println("SYNC crescendo flashes ${r.flashes}, filled ${r.ways}"); assertTrue("never more than three flashes a second: ${r.flashes}", r.flashes <= 3) }

    @Test fun byHeart() {
        var id = 10L; val k = ScoreKeeper { ++id }; play(club(), k); val s = k.scores.single(); println("SYNC crescendo learned ${s.climbs.map { it.toList() }} strong ${s.strong.size}")
        val song = club(); assertEquals("both climbs are in the map", 2, s.climbs.size); for ((i, c) in s.climbs.withIndex()) { val d = song.drops[i]; assertTrue("${c.toList()} $d", abs(c[1] - d) < 1f && d - c[0] in 6f..17f) }
        val r = play(club(), k, seed = 9); val d = song.drops[1].toDouble(); assertTrue("it knows the song", r.of(d - 15, d) { if (it.known) 1f else 0f } > 0.95f); grows("by heart", r, song.drops[0].toDouble(), 0.6f); grows("by heart", r, d, 0.6f)
        assertTrue("a moment of darkness before it breaks", r.of(d - 0.8 * beat, d - 0.2 * beat) { it.wall } < 0.35f * r.of(d - 8 * beat, d - 2 * beat) { it.wall }); assertTrue("never more than three flashes a second: ${r.flashes}", r.flashes <= 3)
    }

    /** The drop has a flash of its own, whatever the crescendo before it has used up: both halves are fully lit on its very stroke, whoever leads the evening. */
    @Test fun theDropIsLitAtOnce() {
        var id = 10L; val k = ScoreKeeper { ++id }; play(club(), k); val s = k.scores.single(); val song = club()
        val r = (1..3).toList().parallelStream().map { seed -> var n = 50L; play(club(), ScoreKeeper { ++n }.also { it.load(listOf(s)) }, seed) }.toList()
        for (d in song.drops) { val l = r.map { it.top(d - 0.03, d + 0.08) { x -> x.wall } }; println("SYNC the drop at $d: light within 80 ms $l"); assertTrue("$d: $l", l.all { it > 0.7f }) }
        assertTrue("never more than three flashes a second: ${r.map { it.flashes }}", r.all { it.flashes <= 3 })
    }

    /** Claps and hats can use up the three flashes of a second while the bass is gone. It comes back without a sign, and yet its first stroke is light at once: a new song has no map that could tell. */
    @Test fun theBassComesBackAtOnce() {
        val full = LabPart("full", 48, kick = 0.95f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.07f, tune = 0.14f); fun hole(n: Int) = LabPart("hole", n, snare = 0.5f, hats = 0.35f, claps = 0.5f, pad = 0.08f, tune = 0.2f)
        val song = LabSong("returns", 126.0, listOf(full, hole(9), full, hole(14), full, hole(11), full)); val back = listOf(2, 4, 6).map { song.from[it] }
        val r = (1..4).toList().parallelStream().map { seed -> play(song, seed = seed) }.toList(); val steps = r.flatMap { x -> back.map { d -> x.top(d - 0.03, d + 0.12) { it.wall } - x.of(d - 0.08, d - 0.02) { it.wall } } }
        println("SYNC the bass comes back: a step of ${steps.map { (100 * it).toInt() }} within 0.12 s"); assertTrue("$steps", steps.count { it > 0.15f } >= 11 && steps.all { it > 0.08f }); assertTrue("${r.map { it.flashes }}", r.all { it.flashes <= 3 })
    }

    /** The map is a tenth of a second wide; the drop is the first full stroke after a hole, and not the weak one that leads into it. */
    @Test fun theDropIsTheFullStroke() {
        val n = 1200; fun song(pick: Int) = (List(80) { 0.5f * it to -15 } + listOf(49.52f to pick) + List(60) { 50f + 0.5f * it to -15 })
        fun score(l: List<Pair<Float, Int>>, drop: Int) = SongScore(7, IntArray(n) { it }, ByteArray(n), ByteArray(n), IntArray(0), ShortArray(0), IntArray(200) { 500 * it }, intArrayOf(drop), 120f, strong = ByteArray(n), swell = ByteArray(n), low = IntArray(l.size) { (1000 * l[it].first).toInt() }, lowF = ByteArray(l.size) { if (l[it].second < -20) 80 else 100 }, lowL = ByteArray(l.size) { l[it].second.toByte() })
        for (at in listOf(49800, 50090, 50700)) assertEquals("told $at", 50f, score(song(-26), at).song.drops.single(), 0.02f)
        assertEquals("a full one before it is the drop itself", 49.52f, score(song(-15), 50090).song.drops.single(), 0.02f)
    }

    /** Nobody wants to see a climb where there is none. */
    @Test fun notInASoftSong() {
        val s = LabSong("ballad", 72.0, listOf(LabPart("intro", 16, pad = 0.05f, tune = 0.1f), LabPart("verse", 32, kick = 0.25f, snare = 0.08f, hats = 0.03f, bass = 0.06f, pad = 0.07f, tune = 0.12f, pattern = floatArrayOf(0f, 2f)), LabPart("break", 16, pad = 0.07f, tune = 0.12f), LabPart("chorus", 32, kick = 0.4f, snare = 0.15f, hats = 0.05f, bass = 0.12f, pad = 0.09f, tune = 0.18f, pattern = floatArrayOf(0f, 2f)), LabPart("end", 16, pad = 0.05f, tune = 0.1f)))
        val r = play(s); println("SYNC crescendo ballad most ${r.top(0.0, 999.0) { it.rise }}"); assertTrue("${r.top(0.0, 999.0) { it.rise }}", r.top(0.0, 999.0) { it.rise } < 0.2f)
    }

    /** One record has much bass and another little, and every phone and player changes it again: the rhythm is the same. */
    @Test fun withLittleBass() {
        fun thin(): (Float) -> Float { val h = DoubleArray(4); val a = Math.exp(-2 * Math.PI * 120 / 44100); return { x -> val y = a * (h[1] + x - h[0]); h[0] = x.toDouble(); h[1] = y; val z = a * (h[3] + y - h[2]); h[2] = y; h[3] = z; z.toFloat() } }
        val s = club(); val full = play(s); val thin = play(club(), ear = thin()); val a = full.of(12.0, 30.0) { it.force }; val b = thin.of(12.0, 30.0) { it.force }; println("SYNC force with much bass $a, with little $b"); assertTrue("$a $b", a > 0.8f && b > 0.7f)
    }

    /** The strength of the song goes to the memory of the phone and comes back; what an older version has written is read, too. */
    @Test fun theMapIsKept() {
        val n = 600; val s = SongScore(7, IntArray(n) { it }, ByteArray(n), ByteArray(n), IntArray(2) { 1000 * it }, ShortArray(2), intArrayOf(500, 1000), intArrayOf(30000), 120f, strong = ByteArray(n) { (it % 101).toByte() }, swell = ByteArray(n) { (it % 50).toByte() })
        val b = SongScore.of(s.bytes())!!; assertArrayEquals(s.strong, b.strong); assertArrayEquals(s.swell, b.swell); assertEquals(0.5f, b.force(50.5f / SongPrinter.RATE), 0.01f); assertArrayEquals(s.drops, b.drops)
        val old = SongScore.of(SongScore(7, s.print, s.loud, s.bass, s.at, s.what, s.beats, s.drops, 120f).bytes())!!; assertEquals(0, old.strong.size); assertEquals(-1f, old.force(10f), 0f); assertEquals("its drop is known, so is the way to it", 1, old.climbs.size); assertArrayEquals(s.drops, old.drops)
    }
}
