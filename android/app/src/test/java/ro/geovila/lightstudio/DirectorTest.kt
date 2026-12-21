package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.max

/** The show-direction system: song analysis, choreography, the AI Director, the moods and the Carpathian Collection. */
class DirectorTest {
    private val dt = 1f / 60f
    private fun simCfg(floor: Boolean = false): AppConfig { val c = AppConfig()
        val s = c.copy(dmxNode = c.dmxNode.copy(enabled = true, ip = "192.168.68.120"), fixtures = c.fixtures.map { it.copy(profileId = SIM_HEAD_ID) })
        return if (floor) placeHeads(s, true) else s }
    private fun lum(f: Frame) = f.d.average().toFloat()
    private val quiet = AudioFeatures(silent = true, silenceS = 60f)

    @Test fun theAnalystHearsPartsAndForeseesTheDrop() {
        val va = VirtualAudio(); val an = MusicAnalyst(); var drops = 0
        val seen = LinkedHashSet<SongPart>(); var foreseen = 0; var total = 0; var minClimax = 99f
        repeat((60 * 200)) {
            val a = va.step(dt, 124f, false); val drop = a.dropCount != drops; drops = a.dropCount
            if (drop && a.beatCount > 64) { total++; if (minClimax < 1.2f) foreseen++; }
            val m = an.update(a, drop, dt); seen += m.part
            minClimax = if (m.climaxIn >= 0f) m.climaxIn else if (drop) 99f else minClimax
            if (drop) { assertEquals(SongPart.DROP, m.part); minClimax = 99f }
        }
        println("parts $seen, drops $total, foreseen $foreseen")
        assertTrue(seen.containsAll(listOf(SongPart.VERSE, SongPart.CHORUS, SongPart.BREAK, SongPart.BUILD, SongPart.DROP)))
        assertTrue(total >= 4 && foreseen >= total - 1)
        repeat(60 * 4) { an.update(AudioFeatures(silent = true, silenceS = 3f + it * dt), false, dt) }
        assertEquals(SongPart.SILENCE, an.moment.part)
    }

    @Test fun everyFigureStaysInsideTheMechanicalLimits() {
        for (floor in listOf(false, true)) for (fig in Choreo.FIGURES) {
            val cfg = simCfg(floor); val eng = ShowEngine(cfg); val va = VirtualAudio()
            val st = ShowState(mode = Mode.PARTY, partyStyle = "club", choreo = fig.name, brightness = 1f)
            val last = Array(2) { floatArrayOf(0f, 0f) }; var vmax = 0f; var tmax = 0f; var lit = 0; var moved = 0f
            repeat(60 * 40) { n ->
                val f = eng.step(dt, va.step(dt, 124f, false), st)
                assertEquals(fig, f.choreo)
                f.heads.forEachIndexed { i, h ->
                    val fx = cfg.fixtures[i]; val (p, t) = FixtureDmx.angles(fx, cfg.profile(fx.profileId)!!, h.px, h.py)
                    if (n > 0) { vmax = max(vmax, abs(p - last[i][0]) / dt); tmax = max(tmax, abs(t - last[i][1]) / dt); moved += abs(p - last[i][0]) + abs(t - last[i][1]) }
                    last[i][0] = p; last[i][1] = t; if (h.dimmer > 0.1f) lit++
                    assertTrue(h.dimmer in 0f..1f && h.px in -1f..1f && h.py in -1f..1f)
                }
                for (v in f.preview.d) assertTrue(!v.isNaN() && v in 0f..1f)
            }
            println("%-12s floor=%-5s pan %.0f°/s tilt %.0f°/s, lit %d%%, travelled %.0f°".format(fig.name, floor, vmax, tmax, lit * 100 / 4800, moved))
            assertTrue("$fig pan $vmax", vmax <= cfg.fixtures[0].maxPanSpeed + 1f); assertTrue("$fig tilt $tmax", tmax <= cfg.fixtures[0].maxTiltSpeed + 1f)
            assertTrue("$fig dark", lit > 4800 / 8); assertTrue("$fig still", moved > 60f)
        }
    }

    /** What a figure does to an even wall and to the heads, frame by frame. */
    private fun run(fig: Choreo, seconds: Float, warm: Int = 0, see: (Int, Frame, Choreographer) -> Unit) {
        val g = Geometry(28); val c = Choreographer(2); val va = VirtualAudio(); val f = Frame(28); val hs = List(2) { HeadState() }
        val lim = List(2) { HeadLimits(45f, 30f, 150f, 100f, false) }
        repeat((seconds * 60).toInt()) { n ->
            val a = va.step(dt, 120f, true); f.d.fill(0.5f); c.set(fig); c.tick(a, dt, 1f, false); c.paint(f, g, Palette.byId("neon"), dt, 1f)
            c.move(dt, n * dt, intArrayOf(-1, 1), lim, 1f, hs); if (n >= warm) see(n, f, c)
        }
    }

    @Test fun wallAndHeadsDanceOneFigure() {
        // Call & Response: the heads are bright where the wall is dark and the other way round
        var both = 0; var alt = 0
        run(Choreo.CALL, 20f, 300) { _, f, c -> val w = lum(f) > 0.4f; val h = c.aims[0].dim > 0.5f; if (w && h) both++; if (w != h) alt++ }
        println("call: both $both alternating $alt"); assertTrue(both < alt / 8 && alt > 500)
        // Counter Motion: the light on the wall and the beams go opposite ways
        var against = 0; var with = 0; var pw = 0f; var ph = 0f
        run(Choreo.COUNTER, 24f, 300) { n, f, c -> var s = 0f; var w = 0f; for (col in 0 until 12) for (r in 0 until 28) { val v = f.d[f.idx(col, r)]; s += v * (col - 5.5f); w += v }
            val x = s / w; val h = c.aims[0].x; if (n > 301 && abs(x - pw) > 1e-4f && abs(h - ph) > 1e-4f) if ((x - pw) * (h - ph) < 0) against++ else with++; pw = x; ph = h }
        println("counter: against $against with $with"); assertTrue(against > with * 3)
        // Convergence: the heads end up nearer to the middle than they began, mirrored
        var far = 0f; var near = 9f
        run(Choreo.CONVERGENCE, 16f, 300) { _, _, c -> if (c.aims[1].dim > 0.3f) { far = max(far, c.aims[1].x); near = minOf(near, c.aims[1].x) }; assertEquals(-c.aims[0].x, c.aims[1].x, 0.02f) }
        println("convergence $far → $near"); assertTrue(far > 0.3f && near < -0.4f)
        // Silent Motion: hardly any light while the beam travels
        var lx = 0f; var ly = 0f; var worst = 0f
        run(Choreo.SILENT, 30f, 300) { n, _, c -> val a = c.aims[1]; val v = (abs(a.x - lx) * 45f + abs(a.y - ly) * 30f) / dt; if (n > 301 && v > 25f) worst = max(worst, a.dim); lx = a.x; ly = a.y }
        println("silent: brightest while moving $worst"); assertTrue(worst < 0.15f)
        // Colour Transfer: the wall gives light away while the heads carry it
        var wallWith = 0f; var n1 = 0; var wallWithout = 0f; var n2 = 0
        run(Choreo.TRANSFER, 32f, 300) { _, f, c -> if (c.aims[0].dim > 0.6f) { wallWith += lum(f); n1++ } else if (c.aims[0].dim < 0.05f) { wallWithout += lum(f); n2++ } }
        println("transfer: wall ${wallWith / n1} while the heads carry, ${wallWithout / n2} otherwise"); assertTrue(wallWith / n1 < wallWithout / n2 * 0.75f)
        // Freeze & Release: the wall holds before the release
        var frozen = 0; run(Choreo.FREEZE, 20f) { _, _, c -> if (c.freeze > 0f) frozen++ }; assertTrue("$frozen", frozen in 60..260)
    }

    @Test fun theDirectorBuildsAnEveningWithoutRepeatingItself() {
        val eng = ShowEngine(simCfg()); val va = VirtualAudio(); val st = ShowState(mode = Mode.PARTY, partyStyle = Moods.DIRECTOR, brightness = 0.8f)
        val order = ArrayList<String>(); val figs = ArrayList<Choreo>(); val pals = ArrayList<String>(); val byPart = HashMap<SongPart, MutableList<Float>>(); var t = 0f; var lastDrop = 0; var held = 0
        repeat(60 * 60 * 6) {
            val a = va.step(dt, 124f, false); val f = eng.step(dt, a, st); t += dt
            if (order.lastOrNull() != f.effectId) { order += f.effectId; if (order.size < 30) println("%5.0fs %-8s %-20s %-12s %s".format(t, f.moment.part, f.effectId, f.choreo, f.paletteId)) }
            if (figs.lastOrNull() != f.choreo) figs += f.choreo
            if (pals.lastOrNull() != f.paletteId) pals += f.paletteId
            byPart.getOrPut(f.moment.part) { ArrayList() } += lum(f.preview)
            if (eng.ai.cue.hold) held++
            if (a.dropCount != lastDrop) { lastDrop = a.dropCount }
        }
        println("${order.size} pictures, ${order.toSet().size} different; figures ${figs.size}, ${figs.toSet().size} different; palettes $pals; held ${held / 60f}s")
        println(byPart.mapValues { "%.3f".format(it.value.average()) })
        assertTrue(order.size in 14..45); assertTrue(order.toSet().size >= order.size * 0.75)
        for (i in 3 until order.size) assertTrue(order[i], order[i] !in order.subList(i - 3, i))
        for (i in 1 until figs.size) assertTrue(figs[i] != figs[i - 1]); assertTrue(figs.toSet().size >= 7)
        assertTrue(pals.size in 3..14)
        assertTrue("contrast", byPart[SongPart.BREAK]!!.average() < byPart[SongPart.DROP]!!.average() * 0.8)
        assertTrue(held > 30)
        for (id in order) assertFalse(id, Effects.info(id).strobe)
    }

    @Test fun everyMoodRunsAndItsPoolsExist() {
        assertEquals(7, Moods.ALL.size)
        for (m in Moods.ALL) {
            for (s in m.stages) {
                for (e in s.effects) assertEquals(e, Effects.info(e).id)
                for (p in s.palettes + s.palettesHigh) assertEquals(p, Palette.byId(p).id)
                assertTrue(s.choreos.isNotEmpty())
            }
            val eng = ShowEngine(simCfg()); val va = VirtualAudio(); var chg = 0; var last = ""; var sum = 0f
            repeat(60 * 90) { val f = eng.step(dt, va.step(dt, 110f, false), ShowState(mode = Mode.PARTY, partyStyle = m.id)); if (f.effectId != last) { chg++; last = f.effectId }; sum += lum(f.preview); assertEquals(m.name, f.styleName) }
            println("${m.id}: $chg pictures in 90 s, light ${sum / 5400}"); assertTrue(m.id, sum / 5400 > 0.02f)
        }
        for (p in Palette.PREMIUM) assertEquals(p, Palette.byId(p).id); assertEquals(10, Palette.PREMIUM.size)
    }

    @Test fun deepRelaxNeverJumpsAndLivesInSilence() {
        val eng = ShowEngine(simCfg()); val st = ShowState(mode = Mode.PARTY, partyStyle = "deep_relax")
        var prev = 0f; var jump = 0f; var bright = 0f; var n = 0; val looks = LinkedHashSet<String>()
        repeat(60 * 60 * 9) { val f = eng.step(dt, quiet, st); val l = lum(f.preview); if (it > 240) {  jump = max(jump, abs(l - prev)); bright += l; n++ }; prev = l; looks += f.effectId
            if (it == 60 * 60 * 5) assertTrue(eng.ai.cue.fadeS >= 20f)
            f.heads.forEach { h -> assertTrue(h.dimmer < 0.35f) } }
        println("deep relax: ${looks}, biggest step $jump, light ${bright / n}")
        assertTrue(looks.size >= 2); assertTrue("jump $jump", jump < 0.006f); assertTrue(bright / n > 0.03f)
    }

    @Test fun apresSkiAndPartyEvolutionGrow() {
        val ai = AiDirector(); val mood = Moods.byId("apres_ski")!!; val va = VirtualAudio(); val an = MusicAnalyst(); val stages = LinkedHashSet<String>(); val t = DirectorTuning()
        repeat(20 * 3300) { val a = va.step(0.05f, 100f, true); ai.update(mood, a, an.update(a, false, 0.05f), false, 0.05f, t); stages += ai.cue.stage }
        assertEquals(listOf("Chalet", "Lounge", "Party"), stages.toList())
        val ev = AiDirector(); val m2 = Moods.byId("party_evo")!!; val seen = ArrayList<String>()
        fun play(e: Float, s: Int) { repeat(s * 20) { val a = AudioFeatures(energy = e, energyLong = e, level = e, bass = e, bpm = 120f, beatCount = beats / 10, silent = false); beats++; ev.update(m2, a, an.update(a, false, 0.05f), false, 0.05f, t); if (seen.lastOrNull() != ev.cue.stage) seen += ev.cue.stage } }
        an.reset(); play(0.25f, 120); play(0.8f, 400); play(0.2f, 400)
        println("party evolution $seen"); assertEquals("Încălzire", seen.first()); assertTrue("Petrecere" in seen); assertEquals("Încălzire", seen.last())
    }
    private var beats = 0

    @Test fun carpathianScenesFlow() {
        val g = Geometry(28)
        for (e in CarpathianEffects.LIST) {
            val fx = e.make(g); val c = Ctx(g, dt = dt, pal = Palette.byId(e.palette)); val va = VirtualAudio(); val prev = FloatArray(28 * 36); var step = 0f; var mean = 0f; var hi = 0f; val shots = ArrayList<FloatArray>()
            val t0 = System.nanoTime()
            repeat(60 * 60) { c.a = va.step(dt, 60f, true); val f = fx.frame(c); var l = 0f
                for (i in f.d.indices) { val v = f.d[i].coerceIn(0f, 1f); if (it > 0) step = max(step, abs(v - prev[i])); prev[i] = v; l += v; hi = max(hi, v) }
                mean += l / f.d.size; if (it % 600 == 0) shots += f.d.copyOf() }
            val ms = (System.nanoTime() - t0) / 1e6 / 3600
            mean /= 3600f
            println("%-16s mean %.2f max %.2f step %.3f  %.2f ms".format(e.id, mean, hi, step, ms))
            assertTrue(e.id, mean in 0.08f..0.7f); assertTrue(e.id + " step $step", step < (if (e.id == "carp_rain") 0.4f else 0.2f)); assertTrue(e.id, hi > 0.5f)
            for (i in 1 until shots.size) { var d = 0f; for (k in shots[0].indices) d += abs(shots[i][k] - shots[0][k]); assertTrue(e.id + " stands still", d / shots[0].size > 0.004f) }
        }
    }

    @Test fun oldSettingsStillLoadAndNeutralControlsChangeNothing() {
        val s = ReactiveShaper(); val a = VirtualAudio().step(dt, 120f, false); assertTrue(s.shape(a, 0.5f, dt) === a)
        val c = configFromJson("""{"version":4,"fixtures":[{"name":"x","profileId":"$SIM_HEAD_ID"}]}"""); assertEquals(150f, c.fixtures[0].maxPanSpeed, 0f)
    }
}
