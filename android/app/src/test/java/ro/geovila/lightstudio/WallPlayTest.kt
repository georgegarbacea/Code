package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs

/** Messages and games on the wall. */
class WallPlayTest {
    private val dt = 1f / 30f
    private fun song(i: Int, silent: Boolean = false): AudioFeatures { val b = i * dt * 2f; val hit = kotlin.math.exp(-(b % 1f) * 5f)
        return if (silent) AudioFeatures(silent = true, silenceS = 9f) else AudioFeatures(t = i * dt, level = 0.6f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.4f, high = 0.3f, bands = FloatArray(32) { 0.4f + 0.3f * hit }, bpm = 120f, bpmConfidence = 0.9f, beatPhase = b % 1f, beatCount = b.toInt(), kickCount = b.toInt(), energy = 0.6f, energyLong = 0.55f, silent = false, loudDb = -15f, fullDb = -19f) }
    private fun bar(f: Frame, c: Int): Float { var s = 0f; for (r in 0 until f.rows) for (ch in 0..2) s += f.d[f.idx(c, r) + ch]; return s / (f.rows * 3) }
    private fun level(f: Frame, c: Int, r: Int): Float { val o = f.idx(c, r); return maxOf(f.d[o], f.d[o + 1], f.d[o + 2]) }

    @Test fun theLettersOfTheWall() {
        val all = "ABCDEFGHIJKLMNOPQRSTUVWXYZĂÂÎȘȚ0123456789♥!?.,-':+&/"
        val seen = HashSet<List<Int>>(); for (ch in all) { val g = WallFont.glyph(ch).toList(); assertTrue("$ch is empty", g.any { it != 0 }); assertTrue("$ch looks like another one", seen.add(g)); assertTrue(g.size in 1..5) }
        assertEquals("LA MULȚI ANI, ȘTEFAN ♥", WallFont.clean("  La mulţi ani,   Ştefan ❤️ 🎂 "))
        assertEquals("ZOE BJORN & ANA ♥ MIHAI", WallFont.clean("Zoë Björn & Ana <3 Mihai")); assertEquals("", WallFont.clean("Привет 🎉")); assertEquals("O'NEIL", WallFont.clean("O’Neil"))
        assertTrue(WallFont.clean("a".repeat(200)).length == WallFont.MAX)
        // each place of a letter has its own height: seven lines, and the signs above and below
        assertEquals(11, (0 until 200).map { WallFont.bit((it + 0.5f) / 200f) }.toSet().size)
        val rows = Geometry(28).y.map { WallFont.bit(it) }; assertEquals("nothing is lost between the pixels", 11, rows.toSet().size)
    }

    /** The first letter is seen first and walks to the left; once whole, it can be read off the pixels on both sides. */
    @Test fun aMessageCanBeRead() {
        for (pace in listOf(0.65f, 1f, 1.45f)) {
            val e = ShowEngine(AppConfig()); val st = ShowState(mode = Mode.CHALET, brightness = 1f); repeat(60) { e.step(dt, song(it), st) }
            e.play(WallPlay.Message("Ea", times = 1, pace = pace, finale = false)); val want = WallFont.glyph('E'); var right = -1; var left = -1; var ended = -1
            for (i in 0 until 600) { val f = e.step(dt, song(60 + i), st); val p = f.preview; if (f.play == null && i > 5 && ended < 0) ended = i
                fun reads(from: Int) = (0 until 5).all { c -> val top = (0 until p.rows).maxOf { level(p, from + c, it) }; (0 until p.rows).all { r -> (level(p, from + c, r) > 0.35f) == (want[c] and WallFont.bit(e.geometry.y[r]) != 0) } && top > 0.35f }
                if (right < 0 && reads(6)) right = i; if (left < 0 && reads(0)) left = i }
            assertTrue("read on the right ($right), then on the left ($left) at $pace", right > 0 && left > right); assertTrue("it ends by itself", ended in left..500)
        }
    }

    @Test fun theMessageRepeatsAndEndsWithTheAge() {
        val e = ShowEngine(AppConfig()); val st = ShowState(mode = Mode.PARTY, partyStyle = "ai", brightness = 1f); var i = 0
        fun run(s: Float, each: (EngineFrame) -> Unit = {}) = repeat((s / dt).toInt()) { each(e.step(dt, song(i++), st)) }
        run(5f); e.play(WallPlay.Message("Ana 30", times = 2)); val phases = ArrayList<PlayPhase>(); var age = false; val three = WallFont.glyph('3'); val zero = WallFont.glyph('0'); var limited = 0
        run(40f) { f -> f.play?.let { if (phases.lastOrNull() != it.phase) phases += it.phase }; if (f.safetyLimited) limited++
            if (f.play?.phase == PlayPhase.FINALE) { val p = f.preview; var bad = 0; for (c in 0 until 12) for (r in 0 until p.rows) { val on = (if (c < 6) three else zero)[WallPlayer.WIDE[c % 6]] and WallFont.bit(e.geometry.y[r]) != 0; if (on != (level(p, c, r) > 0.4f)) bad++ }; if (bad < 12) age = true } }
        assertEquals(listOf(PlayPhase.RUN, PlayPhase.FINALE), phases); assertTrue("30 stands on the wall", age); assertNull(e.step(dt, song(i++), st).play); assertEquals("no flashing", 0, limited)
        // again and again, until it is stopped; an empty one does nothing
        e.play(WallPlay.Message("♥", times = 0)); run(60f); assertEquals(PlayPhase.RUN, e.step(dt, song(i++), st).play!!.phase); e.play(null); run(0.1f); assertNull(e.step(dt, song(i++), st).play)
        e.play(WallPlay.Message("🎂")); run(1.5f); assertNull(e.step(dt, song(i++), st).play)
    }

    @Test fun theRouletteIsFairAndHonest() {
        val won = IntArray(13); val g = Geometry(28)
        for (seed in 0L until 1200L) { val p = WallPlayer(g); p.start(WallPlay.Roulette(seed * 7919)); val m = Frame(28); var n = 0; var guard = 0; while (p.info?.phase != PlayPhase.RESULT && guard++ < 200) { m.clear(); p.step(m, Palette.ALL[0], 0.1f, 0f, true) }; n = p.info!!.number; won[n]++ }
        println("WP ruleta " + won.drop(1)); for (b in 1..12) assertTrue("bar $b won ${won[b]} of 1200", won[b] in 65..140)
        // the bar the phone names is the one that stays lit, and the light slows down before it stops
        for (seed in 1L..6L) { val e = ShowEngine(AppConfig()); val st = ShowState(mode = Mode.PARTY, partyStyle = "club", brightness = 1f); repeat(90) { e.step(dt, song(it), st) }; e.play(WallPlay.Roulette(seed)); var last = 0; var t = 0f; val steps = ArrayList<Float>(); var ended = 0f; var lim = 0
            for (i in 0 until 750) { val f = e.step(dt, song(90 + i), st); t += dt; if (f.safetyLimited) lim++; val q = f.play ?: run { if (ended == 0f && i > 5) ended = t; null } ?: continue
                if (q.phase == PlayPhase.SPIN && q.number != last) { last = q.number; steps += t }
                if (q.phase == PlayPhase.RESULT && t > 10.5f && t < 17f) { val b = (0 until 12).maxByOrNull { bar(f.preview, it) }!!; assertEquals(q.number, b + 1); assertTrue((0 until 12).filter { it != b }.all { bar(f.preview, it) < 0.4f * bar(f.preview, b) }) } }
            assertTrue("faster at first", steps[3] - steps[0] < 0.4f && steps.last() - steps[steps.size - 2] > 0.5f); assertTrue("the show is back after $ended s", ended in 15f..20f); assertEquals(0, lim) }
    }

    @Test fun theLouderTeamWins() {
        fun match(l: Float, r: Float, shriek: Boolean = false): PlayInfo { val e = ShowEngine(AppConfig()); val st = ShowState(mode = Mode.PARTY, partyStyle = "ai", brightness = 1f); e.play(WallPlay.Cheer()); var res: PlayInfo? = null; val order = ArrayList<PlayPhase>(); var hushed = true; var gold = false
            for (i in 0 until 900) { val f0 = e.step(dt, song(i, silent = i > 10), st); val q = f0.play; if (q == null) { if (i > 5) break else continue }
                if (order.lastOrNull() != q.phase) order += q.phase
                e.shout = when (q.phase) { PlayPhase.LEFT -> l * (0.8f + 0.2f * kotlin.math.sin(i * 0.5f)); PlayPhase.RIGHT -> if (shriek && q.secs in 2f..2.3f) 1f else r * (0.8f + 0.2f * kotlin.math.sin(i * 0.5f)); else -> 0.1f }
                if (q.phase == PlayPhase.LEFT && q.secs < 2f) { assertTrue("the left side climbs", (0..5).sumOf { bar(f0.preview, it).toDouble() } > 2.5 * (6..11).sumOf { bar(f0.preview, it).toDouble() }) }
                if (q.phase != PlayPhase.RESULT) hushed = hushed && q.hush else { assertFalse(q.hush); res = q; if (q.secs in 1f..3f) { val a = (0..5).sumOf { bar(f0.preview, it).toDouble() }; val b = (6..11).sumOf { bar(f0.preview, it).toDouble() }; if (q.number == 1 && a > 2 * b || q.number == 2 && b > 2 * a || q.number == 0 && abs(a - b) < 0.2 * a) gold = true } } }
            assertEquals(listOf(PlayPhase.READY_LEFT, PlayPhase.LEFT, PlayPhase.READY_RIGHT, PlayPhase.RIGHT, PlayPhase.RESULT), order); assertTrue("the music waits", hushed); assertTrue("the winner's side shines", gold); return res!! }
        assertEquals(1, match(0.8f, 0.5f).number); assertEquals(2, match(0.4f, 0.55f).number); assertEquals(0, match(0.6f, 0.6f).number); assertEquals("one shriek does not win", 1, match(0.7f, 0.5f, shriek = true).number)
        assertEquals(0f, WallPlayer.shoutOf(-120f), 0f); assertTrue(WallPlayer.shoutOf(-45f) < 0.2f && WallPlayer.shoutOf(-15f) > 0.7f && WallPlayer.shoutOf(0f) == 1f)
    }

    /** While they are statues the wall stands still and turns to ice, the music is paused, and the show goes on where it was – in every mode, with and without music. */
    @Test fun statuesStandStill() {
        for ((mode, silent) in listOf(Mode.PARTY to false, Mode.CHALET to false, Mode.LOUNGE to true, Mode.PARTY to true)) { val e = ShowEngine(AppConfig()); val st = ShowState(mode = mode, partyStyle = "ai", brightness = 1f); var i = 0; repeat(240) { e.step(dt, song(i++, silent), st) }
            e.play(WallPlay.Statues(3)); var prev: Frame? = null; var into = 0f; var moved = 0f; var danced = 0f; var n = 0; val lengths = ArrayList<Float>(); var len = 0f; var phase = PlayPhase.DANCE; var part = SongPart.SILENCE; var back = 0
            for (k in 0 until 30 * 90) { val now = phase == PlayPhase.STATUE; val f = e.step(dt, song(i++, silent || now), st); val q = f.play ?: continue
                if (q.phase != phase) { if (phase == PlayPhase.DANCE) lengths += len; phase = q.phase; len = 0f; into = 0f; if (phase == PlayPhase.DANCE && !silent && mode == Mode.PARTY) { back++; assertEquals("the song goes on", part, f.moment.part) } }
                len += dt; into += dt; val d = prev?.let { p -> var s = 0f; for (x in p.d.indices) s += abs(p.d[x] - f.preview.d[x]); s / p.d.size } ?: 0f; prev = f.preview
                if (phase == PlayPhase.STATUE) { assertTrue(q.hush); if (into > 0.9f) { moved = maxOf(moved, d); val b = f.preview.d.filterIndexed { x, _ -> x % 3 == 2 }.average(); val r = f.preview.d.filterIndexed { x, _ -> x % 3 == 0 }.average(); assertTrue("ice: red $r blue $b", b > 1.5 * r && b > 0.08) } }
                else { assertFalse(q.hush); assertTrue("the players must not know when", q.secs < 0f); if (into > 1f) { danced += d; n++ }; if (len > 1f) part = f.moment.part } }
            println("WP statui $mode ${if (silent) "liniste" else "muzica"}: miscare statui %.4f, dans %.4f, runde ${lengths.size}, durate ${lengths.map { it.toInt() }}".format(moved, danced / n))
            assertTrue("statues moved $moved", moved < 0.0015f); assertTrue("the dance moves ${danced / n}", danced / n > 0.004f); assertTrue(lengths.size >= 3 && lengths.toSet().size == lengths.size && lengths.all { it in 6.5f..20.5f }) }
    }

    @Test fun theShowAlwaysComesBack() {
        val plays = listOf(WallPlay.Message("Bun venit"), WallPlay.Roulette(1), WallPlay.Cheer(), WallPlay.Statues(1))
        for (p in plays) { val e = ShowEngine(AppConfig()); var st = ShowState(mode = Mode.PARTY, partyStyle = "ai", brightness = 1f); var i = 0; repeat(150) { e.step(dt, song(i++), st) }
            e.play(p); repeat(60) { e.step(dt, song(i++), st) }; assertNotNull(e.step(dt, song(i++), st).play)
            // stopped by hand: soft, no jump of the whole wall
            e.play(null); var prev = -1.0; var worst = 0.0; repeat(60) { val l = e.step(dt, song(i++), st).preview.d.average(); if (prev >= 0) worst = maxOf(worst, abs(l - prev)); prev = l }; assertNull(e.step(dt, song(i++), st).play); assertTrue("$p ends with a jump of $worst", worst < 0.12)
            // lights off: dark, and the game is over
            e.play(p); repeat(30) { e.step(dt, song(i++), st) }; st = st.copy(blackout = true); repeat(90) { e.step(dt, song(i++), st) }; val f = e.step(dt, song(i++), st); assertNull(f.play); assertTrue(f.universes.all { u -> u.all { it.toInt() == 0 } })
            st = st.copy(blackout = false); repeat(60) { e.step(dt, song(i++), st) }; assertNull("it does not come back by itself", e.step(dt, song(i++), st).play)
            // another number of rows while it runs
            e.play(p); repeat(10) { e.step(dt, song(i++), st) }; e.applyConfig(AppConfig().let { c -> c.copy(profiles = c.profiles.map { it.copy(pixels = 20) }) }); repeat(30) { e.step(dt, song(i++), st) } }
        // midnight on New Year's Eve belongs to the countdown
        val was = WallClock.now; try { val cal = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 31, 23, 59, 55) }; val e = ShowEngine(AppConfig()); val st = ShowState(mode = Mode.PARTY, partyStyle = "ai"); e.play(WallPlay.Message("Ana", times = 0)); repeat(30) { e.step(dt, song(it), st) }; assertNotNull(e.step(dt, song(31), st).play)
            WallClock.now = { cal.timeInMillis }; repeat(40) { e.step(dt, song(32 + it), st) }; val f = e.step(dt, song(80), st); assertNull(f.play); assertEquals("new_year", f.effectId) } finally { WallClock.now = was }
    }
}
