package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** What the owner asked for after the film of 4.4: white drowns the panels, so it belongs to the great drops, straight up and without moving; the rest of the time the beams wander over the ceiling in colour. */
class DropWhiteTest {
    private val white = 0xFFFFFF
    /** The room at GeoVila: 192 degrees of tilt, the map made, the filters named. */
    private fun geo(c: AppConfig = ReplayLab.named()): AppConfig = ReplayLab.mapped(c)

    private class Seen { var whiteN = 0; var lean = 0f; var speed = 0f; var stray = 0; var top = 0f; val first = ArrayList<Float>(); val last = ArrayList<Float>(); var up = 0; var ceiling = 0; var wall = 0; var way = 0f; var n = 0; var most = 0; var mostWhite = 0; var firstBlow = 9f; var colours = HashSet<Int>(); var drops = 0; var gobo = 0; var tint = 0f }

    private fun sound(s: LabSong) = FloatArray((s.seconds * 44100).toInt()) { s.at(it / 44100.0) }
    private fun play(x: FloatArray, truth: List<Float>, cfg: AppConfig, st: ShowState, k: ScoreKeeper): Seen {
        val r = Seen(); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); val p = cfg.profile(cfg.fixtures[0].profileId)!!
        val was = Array(2) { FloatArray(2) }; val all = List(2) { ReplayLab.Flash(0.1f) }; val inWhite = List(2) { ReplayLab.Flash(0.1f) }; var drops = 0; var came = 0; var blows = 0; var great = -9f; val blow = HashMap<Int, Float>()
        for (i in 0 until x.size / 735) { x.copyInto(buf, 0, i * 735, (i + 1) * 735); val a = an.process(buf); val t = i / 60f; e.score = k.step(a, ReplayLab.DT); if (i % 60 == 0 && k.playing == null) k.search()
            val f = e.step(ReplayLab.DT, a, st); val s = e.stage2; if (s.drops + s.surges != blows) { blows = s.drops + s.surges; great = t }; if (s.drops != drops) { drops = s.drops; k.dropHeard() }; if (s.arrivals != came) { came = s.arrivals; k.dropHeard(MusicSense.LASTING_S) }
            val d = truth.indexOfLast { it - 0.3f <= t }
            for (h in 0..1) { val fx = cfg.fixtures[h]; val b = f.heads[h]; val (pan, tilt) = FixtureDmx.angles(fx, p, b.px, b.py); val lean = tilt - fx.tiltCenterDeg
                val v = hypot((pan - was[h][0]) * sin(Math.toRadians(lean.toDouble())).toFloat(), tilt - was[h][1]) * 60f; was[h][0] = pan; was[h][1] = tilt; if (t < 5f) continue
                all[h].see(t, b.dimmer); inWhite[h].see(t, if (b.rgb == white) b.dimmer else 0f); if (s.hard > 0.8f && s.crownLeft <= 0f) { r.n++; r.way += v / 60f }
                if (d >= 0 && t - truth[d] in -0.1f..0.35f) blow.merge(d, b.dimmer, ::maxOf)
                if (b.dimmer < 0.02f) continue
                if (b.rgb == white) { r.whiteN++; r.lean = max(r.lean, abs(lean)); r.speed = max(r.speed, v); if (b.gobo != 0) r.gobo++ else r.top = max(r.top, b.dimmer); if (d < 0 || t - truth[d] > 5.5f) r.stray++ else { while (r.first.size <= d) { r.first += 99f; r.last += 0f }; r.first[d] = minOf(r.first[d], t - truth[d]); r.last[d] = max(r.last[d], t - truth[d]) } }
                else { r.colours += b.rgb; if (t - great > 1f) r.tint = max(r.tint, b.dimmer / HeadOptics.flower(s.poise, b.gobo, b.prism)); if (s.hard > 0.8f && s.crownLeft <= 0f) { val back = fx.room.first { it.place == "BACK" }; val toWall = (lean > 0f) == (back.tilt > fx.tiltCenterDeg); if (toWall && abs(lean) > 4f) r.wall++ else r.ceiling++ } } } }
        r.most = all.maxOf { it.most() }; r.mostWhite = inWhite.maxOf { it.most() }; r.firstBlow = blow.values.minOrNull() ?: 0f; r.drops = drops; return r
    }

    @Test fun whiteOnlyAtTheDropStraightUpAndStill() {
        val s = ReplayLab.club(); val x = sound(s); val cfg = geo(); assertTrue(roomReady(cfg))
        val got = listOf(true, false).parallelStream().map { mx -> var n = 0L; val k = ScoreKeeper { ++n }; val st = ReplayLab.state((if (mx) ReplayLab.lively else Sync2Settings()).copy(whiteDrop = true)).copy(syncMax = mx); val a = play(x, s.drops, cfg, st, k); k.end(); mx to listOf(a, play(x, s.drops, cfg, st, k)) }.toList()
        for ((mx, l) in got) for ((i, r) in l.withIndex()) println("SYNC white max=$mx ${if (i == 0) "first time" else "known"}: lit ${r.whiteN} lean ${r.lean} speed ${r.speed} top ${r.top} elsewhere ${r.stray}, after the drop ${r.first} to ${r.last}, first blow ${r.firstBlow}, flashes ${r.mostWhite} of ${r.most} | colour: ceiling ${r.ceiling} wall ${r.wall}, ${60f * r.way / max(1, r.n)}°/s, colours ${r.colours.size} at most ${r.tint}, drops ${r.drops}")
        for ((mx, l) in got) for ((i, r) in l.withIndex()) { val w = "max=$mx known=${i == 1}"
            assertTrue("$w: white at both drops ${r.first}", r.first.size == 2 && r.whiteN > 40); assertEquals("$w: nowhere else", 0, r.stray); assertEquals("open", 0, r.gobo)
            assertTrue("$w: straight up, ${r.lean}°", r.lean <= 4f); assertTrue("$w: still, ${r.speed}°/s", r.speed < 12f); assertTrue("$w: it does not drown the panels: ${r.top}", r.top in 0.3f..0.56f)
            assertTrue("$w: known it is there with the blow, otherwise as soon as they are up: ${r.first}", r.first.all { it < (if (i == 1) 0.15f else 1.6f) }); assertTrue("$w: ${r.last}", r.last.all { it in 2.5f..5f })
            assertTrue("$w: the first blow has light: ${r.firstBlow}", r.firstBlow > 0.44f); assertTrue("$w: fast as in Levels, but only if it was allowed: ${r.mostWhite} ${r.most}", if (mx) r.mostWhite in 6..18 && r.most <= 18 else r.most <= 3)
            assertTrue("$w: a colour stays below the panels, too: ${r.tint}", r.tint in 0.45f..0.6f)
            assertTrue("$w: in colour over the ceiling: ${r.ceiling} ${r.wall}", r.ceiling > 9 * r.wall && r.ceiling > 300); assertTrue("$w: they wander, finely or through the whole room: ${r.way * 60f / r.n}", r.way * 60f / r.n in (if (mx) 60f..200f else 12f..45f)); assertTrue("$w: ${r.colours.size} colours", r.colours.size >= 3) }
    }

    /** Since 5.4 a great drop is in the colours of the panels, unless white was switched on. */
    @Test fun noWhiteUnlessItIsAskedFor() {
        val s = ReplayLab.club(); val x = sound(s); val cfg = geo()
        val got = listOf(true, false).parallelStream().map { mx -> var n = 0L; mx to play(x, s.drops, cfg, ReplayLab.state(if (mx) ReplayLab.lively else Sync2Settings()).copy(syncMax = mx), ScoreKeeper { ++n }) }.toList()
        for ((mx, r) in got) { println("SYNC no white max=$mx: lit ${r.whiteN}, first blow ${r.firstBlow}, flashes ${r.most}, ceiling ${r.ceiling} wall ${r.wall}, colours ${r.colours.size}, at most ${r.tint}, drops ${r.drops}")
            assertEquals(0, r.whiteN); assertTrue("the drop has light: ${r.firstBlow}", r.firstBlow > 0.44f); assertTrue(r.tint < 0.6f); assertTrue(r.ceiling > 9 * r.wall); assertTrue(r.drops == 2); assertTrue(r.most <= (if (mx) 18 else 3)) }
    }

    /** Whoever turns the slider to zero never sees white, a colour picked by hand stays, and a wheel nobody has named still gives light. */
    @Test fun whatWasChosenByHandStays() {
        val s = LabSong("short", 126.0, ReplayLab.club().parts.take(4)); val x = sound(s); fun k(): ScoreKeeper { var n = 0L; return ScoreKeeper { ++n } }
        val base = ReplayLab.state().copy(syncMax = true); val red = ReplayLab.named().profile(SOLORAY_ID)!!.colors[1].rgb
        val (none, picked, bare) = listOf({ play(x, s.drops, geo(), base.copy(sync2 = Sync2Settings(auto = false, white = 0)), k()) }, { play(x, s.drops, geo(), base.copy(headColor = red, headColorR = red), k()) }, { play(x, s.drops, geo(installedConfig()), base, k()) }).parallelStream().map { it() }.toList()
        println("SYNC white by hand: none ${none.whiteN}, picked ${picked.whiteN} ${picked.colours.map { it.toString(16) }}, unnamed ${bare.whiteN} top ${bare.top}")
        assertEquals(0, none.whiteN); assertEquals(0, picked.whiteN); assertEquals(setOf(red), picked.colours); assertTrue(bare.whiteN > 300 && bare.top < 0.56f)
    }
}
