package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Quick FX, Show Builder, Sleep Timer, Music Memory, favourites, atmosphere controls and the safe state. */
class ToolsTest {
    private val dt = 1f / 60f
    private fun cfg(): AppConfig { val c = AppConfig(); return c.copy(dmxNode = c.dmxNode.copy(enabled = true, ip = "192.168.68.120"), fixtures = c.fixtures.map { it.copy(profileId = SIM_HEAD_ID) }) }
    private fun lum(f: Frame) = f.d.average().toFloat()
    private val quiet = AudioFeatures(silent = true, silenceS = 60f)

    @Test fun quickEffectsPlayOverAnyModeAndComeBack() {
        for (q in QuickFx.entries) for (st in listOf(ShowState(mode = Mode.PARTY, partyStyle = "club"), ShowState(mode = Mode.CHALET), ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(mode = Mode.LOUNGE, loungeScene = "carp_night"))) {
            val eng = ShowEngine(cfg()); val ref = ShowEngine(cfg()); val va = VirtualAudio()
            repeat(60 * 6) { val a = va.step(dt, 124f, false); eng.step(dt, a, st); ref.step(dt, a, st) }
            eng.trigger(q); var differ = 0f; var lit = 0f; var n = 0; var after: Pair<EngineFrame, EngineFrame>? = null; val figs = LinkedHashSet<Choreo>()
            repeat((60 * (q.seconds + 5f)).toInt()) { val a = va.step(dt, 124f, false); val f = eng.step(dt, a, st); val r = ref.step(dt, a, st)
                if (f.quick != null) { assertEquals(q, f.quick); differ = max(differ, abs(lum(f.preview) - lum(r.preview))); lit += lum(f.preview); n++; figs += f.choreo }
                after = f to r }
            println("%-10s over %-7s %-5s %.1fs, light %.2f, change %.2f, figures %s".format(q, st.mode, st.partyStyle, n / 60f, lit / n, differ, figs))
            assertTrue(abs(n / 60f - q.seconds) < 0.1f); assertTrue("$q ${st.mode}", differ > 0.008f || q == QuickFx.FREEZE && st.mode != Mode.PARTY)
            assertNull(after!!.first.quick); assertEquals(after!!.second.effectId.isNotEmpty(), after!!.first.effectId.isNotEmpty()); if (st.partyStyle == "club") assertEquals(after!!.second.effectId, after!!.first.effectId)
        }
    }

    @Test fun freezeReallyStopsWallAndHeads() {
        val eng = ShowEngine(cfg()); val va = VirtualAudio(); val st = ShowState(mode = Mode.PARTY, partyStyle = "private_club", choreo = "PENDULUM")
        repeat(600) { eng.step(dt, va.step(dt, 124f, false), st) }
        eng.trigger(QuickFx.FREEZE); repeat(40) { eng.step(dt, va.step(dt, 124f, false), st) }
        val a = eng.step(dt, va.step(dt, 124f, false), st); val x = a.heads[0].px; repeat(50) { eng.step(dt, va.step(dt, 124f, false), st) }; val b = eng.step(dt, va.step(dt, 124f, false), st)
        assertEquals(x, b.heads[0].px, 0.02f)
        repeat(300) { eng.step(dt, va.step(dt, 124f, false), st) }; assertNull(eng.step(dt, va.step(dt, 124f, false), st).quick)
    }

    @Test fun quickEffectsRespectTheFlashLimit() {
        val eng = ShowEngine(cfg()); val va = VirtualAudio(); val st = ShowState(mode = Mode.PARTY, partyStyle = "club", brightness = 1f); var ups = ArrayList<Float>(); var slow = 0f; var prev = 0f; var worst = 0
        repeat(60 * 20) { n -> if (n % 12 == 0) eng.trigger(QuickFx.EXPLOSION); val l = lum(eng.step(dt, va.step(dt, 124f, false), st).preview); slow += (l - slow) * dt * 2f
            if (l > slow + 0.25f && prev <= slow + 0.12f) ups += n * dt; ups.removeAll { n * dt - it > 1f }; worst = max(worst, ups.size); prev = l }
        println("explosions 5 a second: at most $worst flashes a second"); assertTrue(worst <= 4)
    }

    @Test fun aShowMadeByHandPlaysItsSteps() {
        val show = UserShow("Seara", listOf(ShowStep("carp_sunrise", "auto", "AMBIENT", 6f, 2f), ShowStep("liquid_gold", "liquidgold", "INFINITY", 5f, 1f, "CENTER_OUT"), ShowStep("stage_beams", "electric", "CALL", 5f, 0.5f, "DISSOLVE", 1f)), loop = true)
        val c = configFromJson(cfg().copy(userShows = listOf(show, UserShow("rau", listOf(ShowStep("nu exista", "nici asta", "X", 0f, 900f, "Y", 9f))))).toJson())
        assertEquals(show, c.userShows[0]); c.userShows[1].steps[0].let { assertEquals("color_wash", it.effect); assertEquals("auto", it.palette); assertEquals(5f, it.seconds, 0f); assertTrue(it.fade <= 5f && it.level <= 1f) }
        val eng = ShowEngine(c); val st = ShowState(mode = Mode.PARTY, partyStyle = "show:Seara"); val seen = ArrayList<String>(); val figs = ArrayList<Choreo>()
        repeat(60 * 23) { val f = eng.step(dt, quiet, st); if (seen.lastOrNull() != f.effectId) { seen += f.effectId; figs += f.choreo }; if (it > 120) assertTrue("dark at ${it / 60f}", lum(f.preview) > 0.005f) }
        assertEquals(listOf("carp_sunrise", "liquid_gold", "stage_beams", "carp_sunrise", "liquid_gold"), seen); assertEquals(listOf(Choreo.AMBIENT, Choreo.INFINITY, Choreo.CALL), figs.take(3))
        val once = ShowPlayer(); val s1 = show.copy(loop = false); repeat(60 * 40) { once.update(s1, dt) }; assertEquals(2, once.index)
    }

    @Test fun theSleepTimerFadesEverythingWithoutAStep() {
        val s = SleepTimer(1000L, 10); assertEquals(1f, s.factor(1000L), 0f); assertEquals(600, s.leftS(1000L)); assertTrue(s.over(601_000L)); assertEquals(0f, s.factor(601_000L), 0f)
        var last = 1f; for (t in 1000L..601_000L step 100L) { val f = s.factor(t); assertTrue(f <= last && last - f < 0.001f); last = f }
        val eng = ShowEngine(cfg()); val va = VirtualAudio(); val st = ShowState(mode = Mode.PARTY, partyStyle = "club"); repeat(300) { eng.step(dt, va.step(dt, 120f, false), st) }
        eng.dim = 0f; var f = eng.step(dt, va.step(dt, 120f, false), st); repeat(200) { f = eng.step(dt, va.step(dt, 120f, false), st) }
        assertTrue(lum(f.preview) < 0.002f); f.heads.forEach { assertEquals(0f, it.dimmer, 0f) }; f.universes.forEach { u -> assertTrue(u.all { it.toInt() == 0 }) }
    }

    @Test fun theLightRisesSoftlyAfterALostConnection() {
        val eng = ShowEngine(cfg()); val va = VirtualAudio(); val st = ShowState(mode = Mode.CHALET); repeat(300) { eng.step(dt, va.step(dt, 120f, true), st) }
        val full = lum(eng.step(dt, va.step(dt, 120f, true), st).preview); eng.softStart(); var prev = -1f; var step = 0f
        repeat(240) { val l = lum(eng.step(dt, va.step(dt, 120f, true), st).preview); if (it in 41..239) step = max(step, l - prev); prev = l }
        println("soft start: back to $prev of $full, biggest rise $step"); assertTrue(prev > full * 0.8f); assertTrue(step < full * 0.05f)
    }

    /** A made-up song: its own chords, melody, tempo and drums. */
    private class Song(seed: Int) {
        private val r = Random(seed); private val bpm = 92 + r.nextInt(44); private val roots = List(8) { 45 + r.nextInt(12) }; private val mel = List(64) { if (r.nextFloat() < 0.75f) 60 + r.nextInt(24) else 0 }; private val hat = List(16) { r.nextFloat() }
        private val nz = Random(seed + 99)
        private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)
        fun at(t: Double): Float {
            val beat = t * bpm / 60; val bar = (beat / 4).toInt(); val b = beat % 1; val root = roots[bar % 8]; val m = mel[((beat * 2).toInt()) % 64]; val mb = (beat * 2) % 1
            var v = 0.5 * sin(2 * PI * (50 + 60 * exp(-b * 30)) * b * 60 / bpm) * exp(-b * 6)
            for (k in listOf(0, 4, 7, 12)) { v += 0.07 * sin(2 * PI * hz(root + 12 + k) * t); v += 0.03 * sin(2 * PI * 2 * hz(root + 12 + k) * t) }
            if (m > 0) for (h in 1..4) v += 0.16 / h * sin(2 * PI * hz(m) * h * t) * exp(-mb * 2)
            v += 0.12 * hat[((beat * 4).toInt()) % 16] * (nz.nextFloat() - 0.5) * exp(-((beat * 4) % 1) * 5)
            return (v * 0.6).toFloat()
        }
    }
    private fun hear(s: Song, from: Double, seconds: Double, gain: Float = 1f, noise: Float = 0f): SongPrinter {
        val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val p = SongPrinter(); val buf = FloatArray(512); val rn = Random(5); val step = 512f / 44100; var acc = 0f
        for (k in 0 until (seconds * 44100 / 512).toInt()) { for (i in 0 until 512) buf[i] = s.at(from + (k * 512 + i) / 44100.0) * gain + (rn.nextFloat() - 0.5f) * noise; an.process(buf); acc += step
            while (acc >= dt) { acc -= dt; p.feed(an.features, dt) } }
        return p
    }

    @Test fun musicMemoryKnowsASongAgain() {
        val book = (1..4).map { SongMemory("S$it", hear(Song(it), 0.0, 50.0).all(), "aurora", "arctic", "PENDULUM") }
        fun ask(id: Int, from: Double, g: Float, nz: Float): Pair<String?, String> { val q = hear(Song(id), from, 18.0, g, nz).let { println("heard ${it.seconds} s"); it.last(SongPrinter.QUERY)!! }; val d = book.map { SongPrinter.distance(q, it.print) }; return SongPrinter.find(q, book)?.name to d.joinToString { "%.2f".format(it) } }
        for (k in 1..4) { val (n, d) = ask(k, 11.37 + k * 2.23, 0.6f, 0.02f); println("song $k → $n  ($d)"); assertEquals("S$k", n) }
        for (k in 11..13) { val (n, d) = ask(k, 9.1, 0.8f, 0.01f); println("new song $k → $n  ($d)"); assertNull(n) }
        val big = List(60) { book[it % 4].copy(name = "x$it", print = List(2400) { i -> book[it % 4].print[i % book[it % 4].print.size] xor it * 7919 }) }
        val q = IntArray(90) { it * 7 }; val t0 = System.nanoTime(); SongPrinter.find(q, big); println("60 songs searched in ${(System.nanoTime() - t0) / 1_000_000} ms")
    }

    @Test fun aRememberedLookOpensTheSong() {
        val ai = AiDirector(); val va = VirtualAudio(); val an = MusicAnalyst(); ai.wish = AiDirector.SongLook("aurora", "arctic", "PENDULUM"); val a = va.step(dt, 120f, false)
        ai.update(Moods.byId("ai")!!, a, an.update(a, false, dt), false, dt, DirectorTuning()); assertEquals("aurora", ai.cue.effect); assertEquals("arctic", ai.cue.palette); assertEquals(Choreo.PENDULUM, ai.cue.choreo); assertNull(ai.wish)
    }

    @Test fun favouritesFromBeforeStillLoad() {
        val c = configFromJson("""{"version":4,"touristMode":true,"userScenes":[{"name":"Vechi","effect":"aurora","palette":"ice","program":"CIRCLE"}]}""")
        val s = c.userScenes[0]; assertEquals("DJ", s.mode); assertEquals("auto", s.choreo); assertFalse(c.guestMode); assertFalse(c.musicMemory); assertNotNull(c.userShows)
    }

    @Test fun atmosphereControlsDoWhatTheySay() {
        fun changes(tr: Float): Int { val e = ShowEngine(cfg()); val va = VirtualAudio(); var n = 0; var l = ""; repeat(60 * 240) { val f = e.step(dt, va.step(dt, 118f, true), ShowState(mode = Mode.PARTY, partyStyle = "ai", transitions = tr)); if (f.effectId != l) { n++; l = f.effectId } }; return n }
        val slow = changes(0f); val fast = changes(1f); println("transitions: $slow → $fast pictures in 4 min"); assertTrue(fast >= slow * 2)
        fun detail(c: Float): Float { val e = ShowEngine(cfg()); val va = VirtualAudio(); var s = 0f; val p = FloatArray(28 * 36); repeat(60 * 20) { val f = e.step(dt, va.step(dt, 124f, false), ShowState(mode = Mode.DJ, djEffect = "particles", complexity = c)); for (i in p.indices) { s += abs(f.preview.d[i] - p[i]); p[i] = f.preview.d[i] } }; return s }
        val calm = detail(0f); val rich = detail(0.5f); println("complexity: movement $calm → $rich"); assertTrue(calm < rich * 0.6f)
        fun swing(r: Float): Float { val s = ReactiveShaper(); val va = VirtualAudio(); var lo = 1f; var hi = 0f; repeat(1200) { val a = s.shape(va.step(dt, 120f, true), r, dt); if (it > 600) { lo = minOf(lo, a.bass); hi = max(hi, a.bass) } }; return hi - lo }
        println("reactivity: ${swing(0f)} ${swing(0.5f)} ${swing(1f)}"); assertTrue(swing(0f) < swing(0.5f) * 0.4f); assertTrue(swing(1f) > swing(0.5f))
        fun travel(h: Float): Float { val e = ShowEngine(cfg()); val va = VirtualAudio(); var m = 0f; var x = 0f; repeat(1800) { val f = e.step(dt, va.step(dt, 124f, false), ShowState(mode = Mode.PARTY, partyStyle = "ai", choreo = "PENDULUM", headsSpeed = h)); m += abs(f.heads[0].px - x); x = f.heads[0].px }; return m }
        println("heads speed: ${travel(0.1f)} ${travel(0.5f)}"); assertTrue(travel(0.1f) < travel(0.5f) * 0.75f)
    }
}
