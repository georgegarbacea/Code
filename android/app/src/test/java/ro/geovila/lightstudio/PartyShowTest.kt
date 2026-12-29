package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The elegant party: what the owner asked for (December 2026), measured on the light that leaves the engine. */
class PartyShowTest {
    private val state = ShowState(mode = Mode.PARTY, partyStyle = ELEGANT, brightness = 1f)
    private fun p(name: String, beats: Int, force: Float, drop: Boolean = false) = LabPart(name, beats, kick = 0.9f * force, snare = 0.25f * force, hats = 0.12f * force, bass = 0.3f * force, pad = 0.09f, tune = 0.15f, drop = drop, gain = 0.35f + 0.65f * force)
    /** verse 0–31 s, chorus –76 s, verse –107 s, it rises –122 s, the drop and two minutes of club. */
    private fun evening() = LabSong("party", 124.0, listOf(p("verse", 64, 0.4f), p("chorus", 96, 0.95f), p("verse", 64, 0.4f), LabPart("rise", 32, snare = 0.2f, hats = 0.1f, pad = 0.1f, tune = 0.1f, riser = 0.25f), p("drop", 250, 1f, true)))

    private class Film(n: Int) { val head = Array(2) { FloatArray(n) }; val wall = Array(2) { FloatArray(n) }; val pan = Array(2) { FloatArray(n) }; val tilt = Array(2) { FloatArray(n) }; val low = FloatArray(n); val club = FloatArray(n); val air = FloatArray(n)
        val rgb = IntArray(n); val points = ArrayList<FloatArray>(); val waves = LinkedHashSet<PartyShow.Wave>(); val moves = LinkedHashSet<HeadMove>(); var walls = 0; var heads = 0; var pauses = 0; var strobe = 0f; var white = 0 }
    private fun film(s: LabSong, seed: Int, st: ShowState = state, cfg: AppConfig = ReplayLab.mapped()): Film {
        val e = ShowEngine(cfg, seed); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); val n = (s.seconds * 60).toInt() - 1; val r = Film(n)
        for (k in 0 until n) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st); val d = f.preview.d; val show = e.stage2.lounge
            for (h in 0..1) { val x = f.heads[h]; r.head[h][k] = x.dimmer; r.pan[h][k] = x.px * cfg.fixtures[h].panSpanDeg; r.tilt[h][k] = x.py * cfg.fixtures[h].tiltSpanDeg; r.strobe = max(r.strobe, x.strobe); if (x.rgb == 0xFFFFFF && x.dimmer > 0.02f) r.white++ }
            var lo = 0; val half = d.size / 2; for (i in d.indices step 3) { val v = max(d[i], max(d[i + 1], d[i + 2])); r.wall[if (i < half) 0 else 1][k] += v; if (v < 0.04f) lo++ }
            for (h in 0..1) r.wall[h][k] /= d.size / 6f; r.low[k] = lo * 3f / d.size; r.club[k] = show.club; r.air[k] = show.air; if (k % 30 == 0) r.points += d.copyOf()
            if (k > 300) { r.waves += show.wave; r.moves += e.stage2.heads.move } }
        r.walls = e.stage2.lounge.wallSaid; r.heads = e.stage2.lounge.headsSaid; r.pauses = e.stage2.lounge.pauses; return r }
    private fun FloatArray.mean(a: Double, b: Double): Float { val i = (a * 60).toInt(); val j = min(size, (b * 60).toInt()); return (i until j).map { this[it] }.average().toFloat() }
    private fun FloatArray.at(q: Double, a: Double, b: Double): Float = copyOfRange((a * 60).toInt(), min(size, (b * 60).toInt())).sorted().let { it[((it.size - 1) * q).toInt()] }

    @Test fun aLoungeThatBecomesAClub() {
        val films = (1..4).toList().parallelStream().map { film(evening(), it) }.toList(); fun avg(v: (Film) -> Float) = films.map(v).average().toFloat()
        val verse = 12.0 to 30.0; val chorus = 40.0 to 75.0; val club = 135.0 to 240.0
        // ---- the heads: a rest of a tenth to a fifth, soft swells, no white, no strobe
        for ((n, w) in listOf("verse" to verse, "chorus" to chorus, "club" to club)) println("SYNC party %s: heads rest %.2f middle %.2f top %.2f, wall %.2f, club %.2f, dark %.0f %%".format(java.util.Locale.US, n, avg { it.head[0].at(0.15, w.first, w.second) }, avg { it.head[0].at(0.5, w.first, w.second) }, avg { it.head[0].at(0.99, w.first, w.second) }, avg { it.wall[0].mean(w.first, w.second) }, avg { it.club.mean(w.first, w.second) }, 100 * avg { it.low.mean(w.first, w.second) }))
        val rest = avg { it.head[0].at(0.15, club.first, club.second) }; val top = films.maxOf { max(it.head[0].max(), it.head[1].max()) }
        assertTrue("rest $rest", rest in 0.07f..0.22f); assertTrue("top $top", top < 0.65f); assertEquals(0, films.sumOf { it.white }); assertEquals(0f, films.maxOf { it.strobe }, 0f)
        // nothing switches: from one picture to the next (a sixtieth of a second) a beam changes by a twentieth at the most, but for a wheel that has to turn
        var jump = 0f; for (f in films) for (h in 0..1) for (k in 600 until f.head[h].size) jump = max(jump, f.head[h][k] - f.head[h][k - 1]); println("SYNC party quickest rise of a beam: %.3f a picture".format(java.util.Locale.US, jump)); assertTrue("jump $jump", jump < 0.075f)
        // ---- how far and how fast they go
        var wide = 0f; var fast = 0f; var hard = 0f; for (f in films) for (h in 0..1) { val a = (club.first * 60).toInt(); for (k in a until f.pan[h].size - 480 step 120) { val t = (k..k + 480).map { f.tilt[h][it] }; wide = max(wide, t.max() - t.min()) }
            for (k in a until f.pan[h].size - 6) { fast = max(fast, abs(f.tilt[h][k + 3] - f.tilt[h][k - 3]) * 10f); hard = max(hard, abs(f.tilt[h][k + 6] - 2 * f.tilt[h][k] + f.tilt[h][k - 6]) * 100f) } }
        println("SYNC party heads: leaning %.0f° in eight seconds at the most, %.0f°/s, %.0f°/s²".format(java.util.Locale.US, wide, fast, hard)); assertTrue("wide $wide", wide < 40f); assertTrue("fast $fast", fast < 45f); assertTrue("hard $hard", hard < 160f)
        // ---- the parts of the song differ in light, and the wall is never black
        assertTrue(avg { it.wall[0].mean(chorus.first, chorus.second) } > 1.35f * avg { it.wall[0].mean(verse.first, verse.second) }); assertTrue(avg { it.club.mean(club.first, club.second) } > avg { it.club.mean(verse.first, verse.second) } + 0.3f); assertTrue("dark", avg { it.low.mean(20.0, 240.0) } < 0.08f)
        // ---- both of them speak, and it is not always the same picture
        println("SYNC party said: wall ${films.map { it.walls }}, heads ${films.map { it.heads }}, waves ${films.map { it.waves.size }}, figures ${films.map { it.moves.size }}, pauses ${films.map { it.pauses }}")
        assertTrue(films.all { it.waves.size >= 7 && it.moves.size >= 5 && it.pauses in 1..4 && it.walls > 100 && it.heads > 60 }); assertTrue(films.all { f -> f.moves.all { it in PartyShow.FIGURES } })
    }

    @Test fun theyTakeTurns() {
        // of all strokes that make both of them brighter at once there are few: that is what makes a room jump
        val films = (1..4).toList().parallelStream().map { film(evening(), 10 + it) }.toList(); var both = 0; var any = 0
        for (f in films) { var k = 135 * 60; while (k < f.head[0].size - 12) { val h = max(f.head[0][k + 8] - f.head[0][k], f.head[1][k + 8] - f.head[1][k]) > 0.12f; val w = f.wall[0][k + 8] + f.wall[1][k + 8] > 1.25f * (f.wall[0][k] + f.wall[1][k]); if (h || w) { any++; if (h && w) both++; k += 16 } else k++ } }
        println("SYNC party strokes $any, both at once $both"); assertTrue(any > 200); assertTrue("both $both of $any", both < 0.25f * any)
    }

    @Test fun twoColoursOppositeEachOther() {
        for (p in LightPalette.PARTY) { fun hue(c: Int) = 360f * hueOf(floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f))
            val d = abs(hue(p.main) - hue(p.second)).let { min(it, 360f - it) }; assertTrue("${p.id} $d", d > 125f) }
        val f = film(evening(), 3); val b = FloatArray(12); var grey = 0f; var all = 0f
        for (d in f.points.drop(20)) { b.fill(0f); var sum = 0f; for (i in d.indices step 3) { val c = floatArrayOf(d[i], d[i + 1], d[i + 2]); val v = c.max(); if (v < 0.03f) continue; all += v; if (satOf(c) < 0.5f) grey += v; b[(hueOf(c) * 12f).toInt().coerceIn(0, 11)] += v; sum += v }; if (sum == 0f) continue }
        println("SYNC party pale light: %.1f %%".format(java.util.Locale.US, 100 * grey / all)); assertTrue("grey", grey < 0.12f * all)
    }

    @Test fun itIsAPartyAndStaysOne() {
        assertTrue(state.elegant && state.directed); assertEquals(Duos.SYNC2, state.played().duo); assertEquals(Mode.DJ, state.played().mode)
        assertEquals("auto", state.copy(headFx = "circle").played().partyStyle)          // a look picked by hand is still obeyed
        val wild = state.copy(strobe = true, syncMax = true).played(); assertTrue(!wild.strobe && !wild.syncMax)
        assertEquals(ELEGANT, StudioPreset.PARTY.apply(ShowState(partyStyle = "auto")).partyStyle)
        // without music it runs on the inner tempo
        val e = ShowEngine(ReplayLab.mapped(), 5); var lit = 0f; var name = ""; repeat(1800) { val f = e.step(1f / 60f, AudioFeatures(), state.copy(noMusic = true)); if (it > 900) { lit += f.preview.d.average().toFloat(); name = f.styleName } }; assertTrue(lit / 900 > 0.03f); assertEquals("Petrecere elegantă", name)
    }

    @Test fun superSyncStaysAsItWas() { val e = ShowEngine(ReplayLab.mapped(), 5); val st = ReplayLab.state(); repeat(600) { e.step(1f / 60f, AudioFeatures(), st) }; assertEquals(0f, e.stage2.partyK, 0f); assertEquals(e.stage2.palette.id, e.stage2.worn.id) }
}
