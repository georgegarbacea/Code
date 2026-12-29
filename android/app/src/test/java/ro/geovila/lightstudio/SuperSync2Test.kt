package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import java.io.File
import kotlin.math.abs

/**
 * Super Sync 2.0 against sound whose truth is known.  Everything is measured on the pictures and the DMX bytes that would be
 * sent; how late the real panels and motors are cannot be known here.
 */
class SuperSync2Test {
    private fun head(x: LabReport) = "| ${x.name} | ${pc(x.beatOk)} | ${pc(x.kickOk)} | ${x.dropOk} din ${x.dropAll}${if (x.dropFalse > 0) " (+${x.dropFalse} false)" else ""} | ${if (x.lightSeen > 0f) "${(x.lightErr * 1000).toInt()} ms (${"%+.0f".format(java.util.Locale.ROOT, x.lightLate * 1000)})" else "–"} | ${if (x.headErr > 0f) "${(x.headErr * 1000).toInt()} ms" else "–"} | ${x.flashes} / ${x.headFlashes} | ${x.effects.size} | ${x.moves.size} | ${x.repetition.toInt()} | ${x.maxPan.toInt()} / ${x.maxTilt.toInt()} | ${x.travel.toInt()} | ${"%.1f".format(java.util.Locale.ROOT, x.stepUs / 1000f)} ms |"
    private fun pc(v: Float) = if (v <= 0f) "–" else "${(v * 100).toInt()} %"

    @Test fun everyKindOfMusic() {
        val all = (ReplayLab.songs + { ReplayLab.longClimb() }).parallelStream().map { ReplayLab.run(it()) }.toList(); all.forEach { println("SYNC " + it.line()) }
        fun of(n: String) = all.first { it.name.startsWith(n) }
        for (x in all) {
            assertEquals("${x.name}: a drop where there is none", 0, x.dropFalse)
            assertTrue("${x.name}: ${x.flashes} flashes in a second on the wall", x.flashes <= 3); assertTrue("${x.name}: ${x.headFlashes} flashes in a second of a head", x.headFlashes <= 3)
            assertEquals("${x.name}: light in somebody's eyes", 0, x.inEyes)
        }
        for (n in listOf("club", "drum and bass", "long climb", "the drum comes last")) assertEquals("$n: the drops", of(n).dropAll, of(n).dropOk)
        for (n in listOf("club", "fast", "strong bass", "pauses", "volume", "rising")) { val x = of(n); assertTrue("$n: beats ${x.beatOk}", x.beatOk > 0.85f)
            assertTrue("$n: the light of the wall is ${x.lightErr * 1000} ms off", x.lightErr < 0.05f); assertTrue("$n: the light of the heads is ${x.headErr * 1000} ms off", x.headErr < 0.05f) }
        // what the music does is seen: the energy climbs with the song, and a ballad is not a club
        val r = of("rising").curve.map { it[3] }; assertTrue("rising: $r", r.last() > r.first() + 25f)
        val e = { n: String -> of(n).curve.map { it[3] }.average() }; assertTrue("ballad ${e("slow")} club ${e("club")}", e("slow") < e("club") - 8)
        for (n in listOf("noise", "applause", "talking")) { val l = of(n).curve.drop(2).map { it[3] }; assertTrue("$n is no party: $l", l.average() < 46) }
        // the long climb: from the first quarter to the last there is always something left to give
        val c = of("long climb").curve.map { it[3].toInt() }; println("SYNC long climb energy $c"); assertTrue("$c", c.take(3).average() < 32 && c.drop(3).take(5).average() < 60 && c.max() > 75)
        if (System.getenv("WRITE_DOCS") == "1") File("../docs/RAPORT-SUPER-SYNC-2.tabel.md").writeText(
            "| Piesa de laborator | Bătăi găsite | Tobe găsite | Dropuri | Lumina panourilor față de lovitură | Lumina capetelor | Fulgerări pe secundă, perete / cap | Efecte | Mișcări | Repetiție | Viteza cea mai mare pan / tilt (°/s) | Mișcare medie (°/s) | Un cadru |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|\n" + all.joinToString("\n") { head(it) } + "\n\nEnergia piesei cu urcare lungă, la fiecare 15 secunde: ${c.joinToString(" ")}\n")
    }

    /** The heads are half of the show: in a strong passage every beat is theirs with full power, in colour: white waits for a drop, and this song has none. */
    @Test fun theHeadsStrike() {
        val names = listOf(0xFF2010, 0xFF8010, 0xFFE020, 0x20FF30, 0x30E0FF, 0x2040FF, 0x8030FF, 0xFF30C0, 0xFF70A0)
        val cfg = installedConfig().let { b -> b.copy(fixtureProfiles = b.fixtureProfiles.map { p -> if (p.id != SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> if (i == 0) s else s.copy(name = "c$i", rgb = names[i - 1]) }) }) }
        val song = { LabSong("long party", 126.0, listOf(LabPart("quiet", 32, pad = 0.04f, tune = 0.05f), LabPart("party", 192, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f))) }
        val runs = listOf(50, 0).parallelStream().map { w ->
            val s = song(); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(Sync2Settings(auto = false, white = w)); val buf = FloatArray(735)
            var white = 0; var colour = 0; var beat = -1; var top = 0f; var least = 9f; var quiet = 0f; val tops = ArrayList<Float>(); val rests = ArrayList<Float>()
            for (k in 0 until (s.seconds * 60).toInt() - 60) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val a = an.process(buf); val f = e.step(ReplayLab.DT, a, st); val t = k / 60f; val v = f.heads.maxOf { it.dimmer }
                if (t in 6f..14f) quiet = maxOf(quiet, v); if (t < 24f) continue
                if (a.beatCount != beat) { if (beat >= 0) { tops += top; rests += least }; beat = a.beatCount; top = 0f; least = 9f }; top = maxOf(top, v / filterLight(f.heads.maxBy { it.dimmer }.rgb) / Sync2Settings().colourLight); least = minOf(least, v)
                if (v > 0.3f) { if (f.heads.any { it.dimmer > 0.02f && it.rgb == 0xFFFFFF }) white++ else colour++ } }
            println("SYNC heads white=$w: beats ${tops.size}, over 80 % ${tops.count { it > 0.8f }}, rest ${rests.average()}, quiet $quiet, lit white $white colour $colour")
            assertTrue("beats with full light ${tops.count { it > 0.8f }} of ${tops.size}", tops.count { it > 0.8f } > 0.8f * tops.size); assertTrue("dark between them ${rests.average()}", rests.average() < 0.3f); assertTrue("quiet music, quiet beams: $quiet", quiet < 0.55f)
            assertEquals("no drop, no white", 0, white); assertTrue("$colour", colour > 1000)
            tops.average() }.toList(); assertEquals(2, runs.size)
    }

    /** The rule of the owner: strong and fast music = much light and much movement, slow music = little light and slow movement. */
    @Test fun strongIsMuchSlowIsLittle() {
        fun song(bpm: Double, strong: Boolean) = LabSong("$bpm", bpm, listOf(LabPart("start", 16, pad = 0.05f, tune = 0.06f), if (strong) LabPart("all", (bpm * 0.9).toInt() / 4 * 4, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f) else LabPart("all", (bpm * 0.9).toInt() / 4 * 4, kick = 0.3f, snare = 0.08f, hats = 0.03f, bass = 0.08f, pad = 0.07f, tune = 0.12f, pattern = floatArrayOf(0f, 2f))))
        val got = listOf(66.0 to false, 76.0 to false, 104.0 to true, 128.0 to true).parallelStream().map { (bpm, strong) -> val s = song(bpm, strong); val cfg = ReplayLab.named(); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(ReplayLab.lively); val buf = FloatArray(735)
            var way = 0f; var light = 0f; var beam = 0f; val tops = ArrayList<Float>(); var n = 0; val px = FloatArray(2); val py = FloatArray(2); val from = 16 * 60 / bpm + 16
            for (k in 0 until (s.seconds * 60).toInt() - 60) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st)
                if (k / 60f > from) { n++; light += f.preview.d.average().toFloat(); val v = f.heads.maxOf { it.dimmer }; beam += v; tops += v; f.heads.forEachIndexed { i, h -> way += kotlin.math.hypot((h.px - px[i]) * cfg.fixtures[i].panSpanDeg, (h.py - py[i]) * cfg.fixtures[i].tiltSpanDeg) / 2f } }; f.heads.forEachIndexed { i, h -> px[i] = h.px; py[i] = h.py } }
            floatArrayOf(light / n, beam / n, way / n * 60f, tops.sorted()[tops.size * 95 / 100]) }.toList()
        println("SYNC rule (light, beam, °/s, its height): ${got.map { it.toList() }}")
        for (slow in got.take(2)) for (fast in got.drop(2)) { assertTrue("light ${slow[0]} ${fast[0]}", fast[0] > 1.5f * slow[0]); assertTrue("beams, dark between the flashes and all: ${slow[1]} ${fast[1]}", fast[1] > 1.15f * slow[1]); assertTrue("a blow is a blow: ${slow[3]} ${fast[3]}", fast[3] > 1.5f * slow[3]); assertTrue("movement ${slow[2]} ${fast[2]}", slow[2] < 40f && fast[2] > 85f) }
    }

    /** Quiet music: a few soft lights on a dark wall that wander and never jump; the heads hardly glow. With the drum they are gone. */
    @Test fun quietIsSoft() {
        val s = LabSong("quiet, then party", 100.0, listOf(LabPart("quiet", 120, pad = 0.05f, tune = 0.06f), LabPart("party", 64, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f)))
        val e = ShowEngine(installedConfig(), 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state().copy(syncMax = true); val buf = FloatArray(735); var was = FloatArray(0); var jump = 0f; val mean = ArrayList<Float>(); val dark = ArrayList<Float>(); val best = ArrayList<Float>(); val heads = ArrayList<Float>(); val places = HashSet<Int>(); var late = 0f; var rings = 0
        for (k in 0 until (s.seconds * 60).toInt() - 60) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st); val t = k / 60f; if (t > 90f) late = maxOf(late, e.stage2.lull)
            if (t in 12f..70f) { val d = f.preview.d; val v = FloatArray(d.size / 3) { maxOf(d[it * 3], d[it * 3 + 1], d[it * 3 + 2]) }; if (was.size == v.size) jump = maxOf(jump, v.indices.maxOf { kotlin.math.abs(v[it] - was[it]) }); was = v
                mean += v.average().toFloat(); dark += v.count { it < 0.12f }.toFloat() / v.size; best += v.max(); heads += f.heads.maxOf { it.dimmer }; places += v.indices.maxByOrNull { v[it] }!! / 6; if (f.heads.any { it.ring != 0 }) rings++ } }
        println("SYNC soft: mean ${mean.average()} brightest ${best.average()} (least ${best.min()}) dark ${dark.average()} jump $jump heads ${heads.max()} places ${places.size} rings $rings, later $late")
        assertTrue("dim: ${mean.average()}", mean.average() in 0.03..0.22); assertTrue("a few lights: ${dark.average()}", dark.average() > 0.35); assertTrue("but always some: ${best.min()}", best.min() > 0.12f); assertTrue("nothing jumps: $jump", jump < 0.06f)
        // twelve pictures, each of them dim, slow and never the same twice in a row
        val q = QuietLight(Geometry(35), 3L); val seen = ArrayList<QuietLight.Kind>(); val lit = HashMap<QuietLight.Kind, ArrayList<Float>>(); var step = 0f; var last = FloatArray(0)
        for (k in 0 until 60 * 1500) { q.step(1f / 60f, 0.2f, if (k / 90 % 3 == 0) k / 90 % 12 else -1, 1f); if (seen.lastOrNull() != q.kind) seen += q.kind
            if (last.isNotEmpty()) step = maxOf(step, q.light.indices.maxOf { kotlin.math.abs(q.light[it] - last[it]) }); last = q.light.copyOf(); if (k % 30 == 0) lit.getOrPut(q.kind) { ArrayList() } += q.light.count { it > 0.15f }.toFloat() / q.light.size }
        println("SYNC pictures $seen lit ${lit.map { it.key.name + " %.2f".format(it.value.average()) }} step $step")
        assertEquals(QuietLight.Kind.entries.toSet(), seen.toSet()); assertTrue("$seen", (2 until seen.size).all { seen[it] != seen[it - 2] }); assertTrue("$step", step < 0.03f); for ((k, v) in lit) assertTrue("$k: ${v.average()}", v.average() in 0.08..0.6)
        assertTrue("the heads only glow, and are seen: ${heads.average()} ${heads.max()}", heads.average() in 0.05..0.2 && heads.max() < 0.32f); assertTrue("everywhere: ${places.size}", places.size > 15); assertTrue("with the drum it is gone: $late", late < 0.1f)
    }

    /** Nobody chooses a style, and the strongest passages are Levels MAX – but only where it was allowed, never in the quiet, never for guests, and not for ever. */
    @Test fun atItsStrongest() {
        class Run(val storm: Float, val quietStorm: Int, val fast: Int, val travel: Float, val calmTravel: Float, val eyes: Int, val speed: Float, val white: Int, val top: Float)
        val song = { LabSong("long party", 126.0, listOf(LabPart("quiet", 32, pad = 0.04f, tune = 0.05f), LabPart("party", 192, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f), LabPart("rest", 32, pad = 0.04f, tune = 0.05f))) }
        fun run(max: Boolean, guest: Boolean = false): Run { val s = song(); val cfg = ReplayLab.named().copy(guestMode = guest); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(ReplayLab.lively).copy(syncMax = max); val buf = FloatArray(735)
            var storm = 0; var quiet = 0; var n = 0; var calmN = 0; val ups = ArrayDeque<Int>(); var fast = 0; var up = false; var eyes = 0; var way = 0f; var calmWay = 0f; var speed = 0f; var white = 0; var top = 0f; val px = FloatArray(2); val py = FloatArray(2)
            for (k in 0 until (s.seconds * 60).toInt() - 60) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st); val t = k / 60f; val strong = t in 25f..104f
                var d = 0f; f.heads.forEachIndexed { i, h -> val fx = cfg.fixtures[i]; val a = (h.px - px[i]) * fx.panSpanDeg; val b = (h.py - py[i]) * fx.tiltSpanDeg; if (k > 60) { d += kotlin.math.hypot(a, b) / 2f; speed = maxOf(speed, kotlin.math.abs(a) * 60f, kotlin.math.abs(b) * 60f) }; px[i] = h.px; py[i] = h.py
                    if (h.dimmer > 0.02f && inTheEyes(fx, cfg.profile(fx.profileId)!!, h.px, h.py)) eyes++ }
                if (strong) { n++; way += d; if (e.stage2.storm) storm++; if (f.heads[0].rgb == 0xFFFFFF) white++ } else if (t < 14f) { calmN++; calmWay += d; if (e.stage2.storm) quiet++ }
                val v = f.heads.maxOf { if (it.rgb == 0xFFFFFF) it.dimmer / Sync2Settings().whiteLight else it.dimmer / filterLight(it.rgb) / Sync2Settings().colourLight }; top = maxOf(top, v); if (v > 0.45f && !up) { up = true; ups.addLast(k) } else if (v < 0.2f) up = false; while (ups.isNotEmpty() && k - ups.first() > 60) ups.removeFirst(); fast = maxOf(fast, ups.size) }
            return Run(storm.toFloat() / n, quiet, fast, way / n * 60f, calmWay / calmN * 60f, eyes, speed, white, top) }
        val (no, yes, guest) = listOf({ run(false) }, { run(true) }, { run(true, true) }).parallelStream().map { it() }.toList()
        println("SYNC max: storm ${yes.storm} flashes ${yes.fast} travel ${yes.travel} calm ${yes.calmTravel} fastest ${yes.speed}; without: flashes ${no.fast} travel ${no.travel} calm ${no.calmTravel}; guest: ${guest.storm} ${guest.fast}")
        assertTrue("storm ${yes.storm}", yes.storm in 0.4f..0.95f); assertEquals("none in the quiet", 0, yes.quietStorm); assertTrue("as fast as Levels MAX: ${yes.fast}", yes.fast in 5..18); assertTrue(yes.top > 0.95f)
        assertEquals("nobody allowed it", 0f, no.storm); assertTrue("${no.fast} flashes in a second", no.fast <= 3); assertEquals("not for guests", 0f, guest.storm); assertTrue("${guest.fast}", guest.fast <= 3)
        for (x in listOf(no, yes)) { assertTrue("strong music moves them: ${x.travel}", x.travel > 80f && x.travel > 4f * x.calmTravel); assertEquals("light in somebody's eyes", 0, x.eyes); assertTrue("motors: ${x.speed}", x.speed < 325f) }
        // it ends with the show, with another effect, and after its time – then the show goes on without it
        val st = ReplayLab.state().copy(syncMax = true); assertTrue(st.stormy); assertTrue(!ReplayLab.state().stormy); assertTrue(!st.copy(duo = "", mode = Mode.PARTY).after(st).syncMax); assertTrue(st.copy(brightness = 0.5f).after(st).syncMax)
        val over = st.afterMax(); assertTrue(!over.syncMax); assertEquals(Duos.SYNC2, over.duo); val c = MaxClock(); assertTrue(!c.over(0, st.stormy, true, 60)); assertTrue(!c.over(3_599_000, st.stormy, true, 60)); assertTrue(c.over(3_600_000, st.stormy, true, 60))
        // the sliders of nobody: little for the quiet, everything for the strong
        val lo = Sync2Settings().following(0f); val hi = Sync2Settings().following(1f); assertTrue(lo.movement < 30 && lo.white == 0 && hi.movement == 100 && hi.intensity == 100); assertEquals(hi, hi.checked()); assertTrue(Sync2Settings().auto)
    }

    /** The old one is still there, and nothing of the new one touches it. */
    @Test fun theWayBack() {
        val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val e = ShowEngine(installedConfig(), 5); val s = ReplayLab.club(); val buf = FloatArray(735); var k = 0L; val new = ReplayLab.state(); val old = Duos.byId(Duos.SYNC)!!.apply(new)
        fun play(seconds: Int, st: ShowState) { repeat(seconds * 60) { for (i in buf.indices) buf[i] = s.at((k + i) / 44100.0); k += 735; e.step(ReplayLab.DT, an.process(buf), st) } }
        play(12, new); assertTrue(e.stage2.k > 0.9f && e.sync.k < 0.1f); play(5, old); assertTrue(e.stage2.k == 0f && e.sync.k > 0.9f); play(5, new); assertTrue(e.stage2.k > 0.9f && e.sync.k == 0f)
    }
}

/** What must never happen, with everything turned up. */
class SuperSync2SafetyTest {
    private val wild = Sync2Settings(auto = false, intensity = 100, bass = 100, movement = 100, diversity = 100, colour = 100, drop = 100, complexity = 100, preset = "CUSTOM", audioOffsetMs = 150, motionOffsetMs = 300, motionSmoothing = 0)
    private val greedy = Taste(mapOf("a:EXPLOSION" to 1f, "h:FAN_OPENING" to 1f, "d:BIG_BANG" to 1f), move = 1f, bass = 1f, variety = 1f, soft = -1f, votes = 99)

    @Test fun everythingAtMost() {
        val runs = listOf<() -> LabReport>({ ReplayLab.run(ReplayLab.club(), wild, 1, taste = greedy) }, { ReplayLab.run(ReplayLab.club(174.0, 7, "dnb"), wild, 2, taste = greedy) }, { ReplayLab.run(ReplayLab.songs[3](), wild, 3, taste = greedy) }, { ReplayLab.run(ReplayLab.songs[4](), wild, 4, taste = greedy) },
            { ReplayLab.run(ReplayLab.club(140.0, 9, "club 140"), Sync2Preset.FESTIVAL.apply(Sync2Settings(genre = "DRUM_AND_BASS")), 5) }, { ReplayLab.run(ReplayLab.songs[7](), wild, 6, taste = greedy) }, { ReplayLab.run(ReplayLab.songs[9](), wild, 7, taste = greedy) }, { ReplayLab.run(ReplayLab.songs[6](), wild, 8, taste = greedy) })
        for (x in runs.parallelStream().map { it() }.toList()) { println("SYNC " + x.line())
            assertTrue("${x.name}: ${x.flashes} flashes on the wall at ${x.flashAt}", x.flashes <= 3); assertTrue("${x.name}: ${x.headFlashes} of a head", x.headFlashes <= 3); assertEquals("${x.name}: in the eyes", 0, x.inEyes)
            assertTrue("${x.name}: pan ${x.maxPan}", x.maxPan < 1.05f * HEAD_PAN_SPEED); assertTrue("${x.name}: tilt ${x.maxTilt}", x.maxTilt < 1.05f * HEAD_TILT_SPEED) }
    }

    private class Room(val st: ShowState = ReplayLab.state()) { val cfg = installedConfig().let { it.copy(dmxNode = it.dmxNode.copy(enabled = true)) }; val e = ShowEngine(cfg, 5); private val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; private val s = ReplayLab.club(); private val buf = FloatArray(735); private var k = 44100L * 40; init { for (i in 0 until k) if (i % 44100 == 0L) s.at(i / 44100.0) }
        fun play(asked: ShowState = st) : EngineFrame { for (i in buf.indices) buf[i] = s.at((k + i) / 44100.0); k += 735; return e.step(ReplayLab.DT, an.process(buf), asked) }
        fun light(f: EngineFrame) = f.preview.d.average().toFloat(); fun beams(f: EngineFrame) = f.heads.maxOf { it.dimmer } }

    /** The microphone is gone, or the music has stopped: the room goes dark by itself and comes back by itself. */
    @Test fun withoutSound() {
        val r = Room(); repeat(15 * 60) { r.play() }; var most = 0f; repeat(120) { most = maxOf(most, r.light(r.play())) }; assertTrue("it was playing: $most", most > 0.05f)
        val none = AudioFeatures(silent = true); var f = r.play(); repeat(5 * 60) { f = r.e.step(ReplayLab.DT, none, r.st) }
        println("SYNC silence: wall ${r.light(f)} beams ${r.beams(f)} of $most"); assertTrue("the wall ${r.light(f)}", r.light(f) < 0.35f * most && r.light(f) < 0.05f); assertTrue("the beams ${r.beams(f)}", r.beams(f) < 0.05f)
        val off = r.light(f); var back = 0f; repeat(6 * 60) { back = maxOf(back, r.light(r.play())) }; assertTrue("the quiet part is back: $back", back > 0.02f && back > 5f * off)
        repeat(18 * 60) { back = maxOf(back, r.light(r.play())) }; assertTrue("and the drop after it: $back", back > 1.5f * most)
    }

    /** The button „Blackout” does not wait for the end of a figure. */
    @Test fun blackout() {
        val r = Room(); repeat(12 * 60) { r.play() }; var f = r.play(r.st.copy(blackout = true)); repeat(3) { f = r.play(r.st.copy(blackout = true)) }
        assertTrue("the wall ${r.light(f)}", f.preview.d.max() < 0.35f); repeat(20) { f = r.play(r.st.copy(blackout = true)) }
        assertEquals("bytes for the panels", 0, f.universes.maxOf { u -> u.maxOf { it.toInt() and 255 } }); assertTrue(r.beams(f) == 0f)
        // the lamps of the heads are really at zero, and they are not told to reset
        for (fx in r.cfg.fixtures) { val p = r.cfg.profile(fx.profileId)!!; assertEquals("lamp", 0, f.dmx[fx.address - 1 + p.dimmer - 1].toInt() and 255) }
    }

    /** No channel of the heads gets a value that makes them reset, at any moment of a loud song. */
    @Test fun neverAReset() {
        val r = Room(ReplayLab.state(wild)); val seen = HashMap<Int, HashSet<Int>>()
        repeat(40 * 60) { val f = r.play(); for (fx in r.cfg.fixtures) for (c in 0 until 13) seen.getOrPut(c + 1) { HashSet() } += f.dmx[fx.address - 1 + c].toInt() and 255 }
        println("SYNC channels " + seen.toSortedMap().entries.joinToString { "${it.key}: ${it.value.min()}..${it.value.max()} (${it.value.size})" })
        assertTrue("outside the thirteen channels of the two heads there is nothing", r.play().dmx.withIndex().none { (i, b) -> i >= 26 && b.toInt() != 0 })
    }

    /** The Wi-Fi is gone for a while: what waits is only the newest picture, so nothing old is played afterwards. */
    @Test fun wifiGoneAndBack() {
        val box = Outbox(); val r = Room(); repeat(10 * 60) { box.put("panels", intArrayOf(0), arrayOf(r.play().universes[0])) }
        val last = r.play().universes[0].copyOf(); box.put("panels", intArrayOf(0), arrayOf(last)); 
        val waiting = box.take(5); assertEquals("frames that were waiting", 1, waiting.size); assertTrue(waiting[0].data.contentEquals(last))
    }
}

/** An evening: does it repeat itself, and do the buttons change it? */
class SuperSync2EveningTest {
    @Test fun aWholeEvening() {
        val v = ReplayLab.evening(ReplayLab.programme(14, 3)); val n = v.effects.groupingBy { it.second }.eachCount(); val gaps = v.effects.groupBy({ it.second }, { it.first }).values.flatMap { t -> t.zipWithNext { a, b -> b - a } }
        println("SYNC evening ${(v.seconds / 60).toInt()} min: ${n.size} effects, ${v.moves.map { it.second }.distinct().size} moves, ${v.palettes.distinct().size} palettes, ${v.accents.size} accents, ${v.plans.distinct().size} of ${v.plans.size} drops differ, repetition ${v.scores.average().toInt()}, most ${n.values.max()}x (${n.entries.sortedByDescending { it.value }.take(4).joinToString { "${it.key} ${it.value}" }}), nearest ${gaps.minOrNull()?.toInt()} s")
        assertTrue("${n.size} effects", n.size >= 70); assertTrue("moves", v.moves.map { it.second }.distinct().size >= 20); assertTrue("palettes ${v.palettes.distinct().size}", v.palettes.distinct().size >= 16)
        val parts = v.palettes.map { LightPalette.byId(it)!! }.flatMap { p -> if (p.all) (0..5).toList() else listOf(LightPalette.part(p.main), LightPalette.part(p.second)) }.filter { it >= 0 }.groupingBy { it }.eachCount(); println("SYNC parts of the circle ${parts.toSortedMap()} in ${v.palettes.size} palettes, the longest worn for ${v.worn.toInt()} s, one after another ${v.palettes.take(24)}"); assertTrue("the same colours for ${v.worn} s", v.worn < 62f)
        assertTrue("every colour has its turn: $parts", (0..5).all { (parts[it] ?: 0) >= 0.08f * parts.values.sum() } && parts.values.max() < 0.3f * parts.values.sum()); assertTrue("accents", v.accents.size >= 18)
        assertTrue("one effect ${n.values.max()} times", n.values.max() <= 5); assertTrue("it came again after ${gaps.min()} s", gaps.min() > 45f); assertTrue("two drops alike in a row", v.plans.zipWithNext().none { (a, b) -> a == b })
        assertTrue("every choice says why", v.whys.all { it.length > 12 }); assertTrue("repetition ${v.scores.average()}", v.scores.average() < 40)
    }

}

/** The presets, the taste of the owner and the kinds of music: a class of its own, so that it runs beside the evening. */
class SuperSync2OwnerTest {
    /** Presets and sliders do what they say. */
    @Test fun thePresets() {
        // three songs each: which figure comes is a throw of the dice, how much everything moves and shines is not
        val all = listOf(Sync2Preset.CHILL, Sync2Preset.BALANCED, Sync2Preset.CLUB, Sync2Preset.FESTIVAL).flatMap { p -> (1..3).map { p to it } }.parallelStream().map { (p, i) -> p to ReplayLab.run(ReplayLab.songs[if (i == 2) 8 else 4](), p.apply(Sync2Settings()), seed = 31 * i) }.toList().groupBy({ it.first }, { it.second })
        val t = all.mapValues { x -> x.value.map { it.travel }.average() }; val l = all.mapValues { x -> x.value.map { r -> r.curve.map { it[1] }.average() }.average() }; println("SYNC presets travel $t light $l")
        assertTrue("$t", t[Sync2Preset.CHILL]!! < 1.05 * t[Sync2Preset.BALANCED]!! && t[Sync2Preset.BALANCED]!! < 0.85 * t[Sync2Preset.CLUB]!! && t[Sync2Preset.CLUB]!! < 1.2 * t[Sync2Preset.FESTIVAL]!!)
        assertTrue("$l", l[Sync2Preset.CHILL]!! < l[Sync2Preset.BALANCED]!! && l[Sync2Preset.BALANCED]!! < l[Sync2Preset.CLUB]!! && l[Sync2Preset.CLUB]!! < 1.05 * l[Sync2Preset.FESTIVAL]!!)
        for (x in all.values.flatten()) assertTrue("${x.name}: ${x.flashes} flashes", x.flashes <= 3 && x.headFlashes <= 3 && x.inEyes == 0)
        for (p in Sync2Preset.entries) { val s = p.apply(Sync2Settings()); assertEquals(p.name, s.preset); assertEquals(s, s.checked()) }
    }

    /** What the owner says moves things a little, only on what was running, and can be forgotten. */
    @Test fun whatTheOwnerLikes() {
        val on = listOf("e:plasma", "f:FLUID", "h:BUTTERFLY", "c:s2_red"); var t = Taste(); repeat(3) { t = t.after(Feedback.DISLIKE, on) }
        assertTrue(t.of("e:plasma") < -0.5f && t.of("e:plasma") >= -1f && t.of("e:aurora") == 0f); val once = Taste().after(Feedback.LIKE, on); assertTrue(once.of("e:plasma") in 0.1f..0.4f)
        repeat(50) { t = t.after(Feedback.TOO_AGGRESSIVE, on) }; assertTrue("it stays within its walls", t.soft <= 1f && t.bass >= -1f && t.move >= -1f)
        val two = listOf(Taste(), t).parallelStream().map { ReplayLab.run(ReplayLab.club(), taste = it) }.toList(); assertTrue("softer: ${two.map { x -> x.curve.map { it[1] }.average() }}", two[1].curve.map { it[1] }.average() < two[0].curve.map { it[1] }.average())
        // which figure comes is chance: the way of the motors is that of three evenings
        val way = listOf(Taste(), t).flatMap { x -> (18..20).map { x to it } }.parallelStream().map { (x, seed) -> ReplayLab.run(ReplayLab.club(), seed = seed, taste = x).travel }.toList(); val free = way.take(3).average() + two[0].travel / 3; val less = way.drop(3).average() + two[1].travel / 3
        println("SYNC travel free $free, after \"too much\" $less, one by one $way"); assertTrue("less movement: $less $free", less < free)
        val songs = ReplayLab.programme(6, 8); val some = listOf("jellyfish", "checker", "freq_waves", "rainbow_waves", "lava", "center_eq"); val fav = Taste(some.associate { "e:$it" to 1f }); val hate = Taste(some.associate { "e:$it" to -1f }); val r = listOf(fav, hate).parallelStream().map { x -> (1..3L).sumOf { seed -> ReplayLab.evening(ReplayLab.programme(6, 8), seed = seed, taste = x).effects.count { it.second in some } } }.toList()
        println("SYNC liked ${r[0]}x, disliked ${r[1]}x of ${songs.size} songs three times"); assertTrue("$r", r[0] > r[1])
    }

    /** The kinds of music the owner can name change the evening; the app never says it recognised one. */
    @Test fun theKindsOfMusic() {
        val r = listOf("AUTO", "LOUNGE", "EDM").parallelStream().map { g -> g to ReplayLab.run(ReplayLab.songs[8](), Sync2Settings(genre = g)) }.toList().toMap(); val e = r.mapValues { x -> x.value.curve.map { it[3] }.average() }; println("SYNC kinds $e")
        assertTrue("$e", e["LOUNGE"]!! < e["AUTO"]!! && e["AUTO"]!! < e["EDM"]!!); assertEquals(20, ShowGenre.entries.size)
    }

    /** A blue evening is not followed by another blue one: neighbours in a row hardly ever share their main colour, and every part of the circle has its turn. */
    @Test fun theColoursOfAnEvening() {
        val part = IntArray(6); var same = 0; var n = 0
        for (seed in 1L..12L) { val c = ColourDirector(seed); val m = VisualMemory(); var t = 0f; var last = -1
            repeat(25) { val p = c.choose(listOf(45, 60, 75, 90)[it % 4], if (it % 5 == 4) Section.DROP else Section.GROOVE, ShowGenre.byId("AUTO"), 60, m, t, Taste()); m.colours.add(p.id, t); t += 22f
                val k = if (p.all) -1 else LightPalette.part(p.main); if (k >= 0) { part[k]++; n++; if (k == last) same++ }; last = k } }
        println("SYNC colours ${part.toList()} the same twice $same of $n"); assertTrue("$same of $n", same < 0.06 * n); assertTrue("cyan, blue and violet are not the whole evening ${part.toList()}", (part[3] + part[4] + part[5]) < 0.62 * n && part.all { it > 0.04 * n })
    }

    /** Seen in a film: a minute of red, then a minute of green, and yellow beams over a blue wall.  Now no colour stays longer than about half a minute, the next one looks different, and the beams wear what the wall wears. */
    @Test fun nobodyLooksAtOneColourForAMinute() {
        val got = listOf(126.0 to 3L, 65.0 to 4L, 96.0 to 6L).parallelStream().map { (bpm, seed) -> val s = LabSong("long $bpm", bpm, listOf(LabPart("verse", (2.6 * bpm).toInt() / 8 * 8, kick = 0.8f, snare = 0.3f, hats = 0.12f, bass = 0.3f, pad = 0.1f, tune = 0.15f)), seed); val e = ShowEngine(ReplayLab.named(), seed.toInt()); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(); val x = FloatArray(735); var was = e.stage2.palette; var since = 0f; var longest = 0f; var alike = 0; var n = 0; var other = 0; var lit = 0
            for (k in 0 until (60 * s.seconds).toInt()) { for (i in x.indices) x[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(x), st); val t = k / 60f; val p = e.stage2.palette; if (p.id != was.id) { if (t > 6f) { n++; longest = maxOf(longest, t - since); if (looksLike(p, was) > 0.5f) alike++ }; was = p; since = t }
                if (k % 30 != 0 || t < 8f || t - since < 5f || p.all) continue; val d = f.preview.d; val hue = FloatArray(24)
                for (i in d.indices step 3) { val c = floatArrayOf(d[i], d[i + 1], d[i + 2]); val w = c.max() - c.min(); if (w > 0.1f) hue[(hueOf(c) * 24).toInt() % 24] += w }
                for (h in f.heads) if (h.dimmer > 0.15f && h.rgb != 0xFFFFFF) { lit++; val q = hueOf(floatArrayOf((h.rgb shr 16 and 255) / 255f, (h.rgb shr 8 and 255) / 255f, (h.rgb and 255) / 255f)) * 24; var near = 0f; for (b in 0 until 24) if (kotlin.math.abs(b + 0.5f - q).let { minOf(it, 24 - it) } < 3.6f) near += hue[b]; if (near < 0.3f * hue.sum()) other++ } }
            Triple("%.0f BPM: %d changes, longest %.0f s, alike %d, beams in another colour %d of %d".format(java.util.Locale.US, bpm, n, longest, alike, other, lit), longest to alike, other.toFloat() / maxOf(1, lit)) }.toList()
        got.forEach { println("SYNC colours in time ${it.first}") }
        for (g in got) { assertTrue(g.first, g.second.first < 38f && g.second.second == 0); assertTrue(g.first, g.third < 0.12f) }
    }

    /** The chorus has its colours: the verse wears others, and when the chorus comes back so do they. */
    @Test fun theChorusBringsItsColoursBack() {
        val verse = LabPart("verse", 64, kick = 0.45f, snare = 0.12f, hats = 0.05f, bass = 0.12f, pad = 0.05f, tune = 0.1f); val chorus = LabPart("chorus", 64, kick = 0.95f, snare = 0.4f, hats = 0.2f, bass = 0.35f, pad = 0.16f, tune = 0.22f)
        val s = LabSong("verse and chorus", 128.0, listOf(LabPart("intro", 16, pad = 0.06f, tune = 0.06f), verse, chorus, verse, chorus, verse, chorus)); val e = ShowEngine(ReplayLab.named(), 7); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(); val x = FloatArray(735)
        val worn = HashMap<Int, ArrayList<String>>(); val came = ArrayList<String>()
        for (k in 0 until (60 * s.seconds).toInt()) { for (i in x.indices) x[i] = s.at((k * 735L + i) / 44100.0); e.step(ReplayLab.DT, an.process(x), st); val t = k / 60.0; val part = s.from.indexOfLast { it <= t }; e.stage2.events.filter { "refrain" in it }.forEach { came += "$part $it" }; e.stage2.events.clear()
            val beat = (t - s.from[part]) * 128 / 60; if (s.parts[part].name == "chorus" && beat in 12.0..28.0 || s.parts[part].name == "verse" && beat in 48.0..60.0) worn.getOrPut(part) { ArrayList() } += e.stage2.palette.id }
        val most = worn.mapValues { w -> w.value.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key }.toSortedMap(); println("SYNC colours of verse (1, 3, 5) and chorus (2, 4, 6): $most, came back: $came")
        assertTrue("the chorus wears the same: $most", most[2] == most[4] && most[4] == most[6]); assertTrue("and the verse something else: $most", most[3] != most[4] && most[5] != most[6])
    }

    /** Dance music is one long chorus that only draws breath now and then: its colours do not stay for minutes because of that, nor come back after every breath. */
    @Test fun aLongChorusHasMoreThanOneColour() {
        val loud = LabPart("chorus", 48, kick = 0.95f, snare = 0.4f, hats = 0.2f, bass = 0.35f, pad = 0.16f, tune = 0.22f); val less = LabPart("less", 16, kick = 0.5f, snare = 0.3f, hats = 0.2f, bass = 0.1f, pad = 0.16f, tune = 0.22f)
        val s = LabSong("one long chorus", 100.0, listOf(LabPart("start", 32, kick = 0.5f, pad = 0.06f, tune = 0.06f)) + List(6) { listOf(loud, less) }.flatten()); val e = ShowEngine(ReplayLab.named(), 7); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(); val x = FloatArray(735); var pal = ""; var at = 0f; val worn = ArrayList<Pair<String, Int>>()
        for (k in 0 until (60 * s.seconds).toInt()) { for (i in x.indices) x[i] = s.at((k * 735L + i) / 44100.0); e.step(ReplayLab.DT, an.process(x), st); val t = k / 60f; val p = e.stage2.palette.id; if (p != pal) { if (pal != "") worn += pal to (t - at).toInt(); pal = p; at = t } }
        worn += pal to (s.seconds - at).toInt(); println("SYNC colours of one long chorus, and for how many seconds: $worn"); val most = worn.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.maxByOrNull { it.value }!!
        assertTrue("the same colours for too long: $worn", worn.maxOf { it.second } < 55); assertTrue("too few colours: $worn", worn.map { it.first }.distinct().size >= 6); assertTrue("nearly always $most of ${s.seconds} s", most.value < 0.45 * s.seconds)
    }

    /** The same wall of light whatever picture runs: thin ones are filled from behind, and no picture leaves the wall dark while the music is loud. */
    @Test fun everyPictureLightsTheWall() {
        val s = ReplayLab.club(126.0); val e = ShowEngine(ReplayLab.named(), 5); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(); val x = FloatArray(735); val from = 50.0; val by = HashMap<String, FloatArray>(); var quiet = 0f; var q = 0
        for (k in 0 until (60 * minOf(s.seconds, 150.0)).toInt()) { for (i in x.indices) x[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(x), st); val t = k / 60.0; if (t < 4 || k % 3 != 0) continue
            val d = f.preview.d; var wide = 0f; for (i in d.indices step 3) if (maxOf(d[i], d[i + 1], d[i + 2]) > 0.27f) wide += 3f / d.size
            if (s.partAt(t).name == "drop") by.getOrPut(e.stage2.view().effectId) { FloatArray(2) }.let { it[0] += wide; it[1] += 1f } else if (s.partAt(t).name == "break") { quiet += wide; q++ } }
        val w = by.filter { it.value[1] > 60 }.mapValues { it.value[0] / it.value[1] }; println("SYNC wall lit by picture ${w.mapValues { "%.2f".format(it.value) }}, in the break ${"%.2f".format(quiet / maxOf(1, q))}")
        assertTrue("$w", w.size >= 2 && w.values.min() > 0.3f && w.values.max() < 2.3f * w.values.min()); assertTrue("quiet stays quiet ${quiet / maxOf(1, q)}", quiet / maxOf(1, q) < 0.6f * w.values.average().toFloat())
    }
}
