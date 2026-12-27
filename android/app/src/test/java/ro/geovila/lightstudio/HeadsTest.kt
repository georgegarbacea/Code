package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.NUM_PROFILES
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.AudioFeatures
import ro.geovila.lightstudio.core.DMX_NODE_IP
import ro.geovila.lightstudio.core.DmxNodeCfg
import ro.geovila.lightstudio.core.HeadFxLib
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.ShowEngine
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.EngineFrame
import ro.geovila.lightstudio.core.FixtureDmx
import ro.geovila.lightstudio.core.Frame
import ro.geovila.lightstudio.core.Geometry
import ro.geovila.lightstudio.core.HeadReach
import ro.geovila.lightstudio.core.MovingHeadShow
import ro.geovila.lightstudio.core.RoomPlace
import ro.geovila.lightstudio.core.learn
import ro.geovila.lightstudio.core.learnAt
import ro.geovila.lightstudio.core.unbound
import ro.geovila.lightstudio.core.roomReady
import ro.geovila.lightstudio.core.spot
import ro.geovila.lightstudio.core.SOLORAY_ID
import ro.geovila.lightstudio.core.VirtualAudio
import ro.geovila.lightstudio.core.WallLight
import ro.geovila.lightstudio.core.Zone
import ro.geovila.lightstudio.core.placeHeads
import ro.geovila.lightstudio.core.reachHeads
import ro.geovila.lightstudio.core.EYES_FROM
import ro.geovila.lightstudio.core.EYES_TO
import ro.geovila.lightstudio.core.installedConfig as asInstalled
import ro.geovila.lightstudio.core.SOLORAY_ID as SOLO
import ro.geovila.lightstudio.core.floorReachable
import ro.geovila.lightstudio.core.measureTilt
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.Effects
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.HEAD_PAN_SPEED
import ro.geovila.lightstudio.core.HEAD_TILT_SPEED
import ro.geovila.lightstudio.core.MaxClock
import ro.geovila.lightstudio.core.after
import ro.geovila.lightstudio.core.afterMax
import ro.geovila.lightstudio.core.HeadOptics
import ro.geovila.lightstudio.core.SongPart
import ro.geovila.lightstudio.core.sanitize

class HeadsTest {
    @Test fun theConvertorIsFilledInOnceAndATypedAddressStays() {
        val fresh = AppConfig().dmxNode
        assertEquals(DMX_NODE_IP, fresh.ip); assertTrue(fresh.enabled); assertEquals(0, fresh.universe)
        val old = sanitize(AppConfig(version = 4, dmxNode = DmxNodeCfg(ip = "", enabled = false)))
        assertEquals(DMX_NODE_IP, old.dmxNode.ip); assertTrue(old.dmxNode.enabled)
        val typed = sanitize(AppConfig(version = 4, dmxNode = DmxNodeCfg(ip = "10.0.0.9", enabled = false, universe = 2)))
        assertEquals("10.0.0.9", typed.dmxNode.ip); assertEquals(false, typed.dmxNode.enabled); assertEquals(2, typed.dmxNode.universe)
        assertEquals(listOf(1, 14), AppConfig().fixtures.map { it.address })
    }

    @Test fun everyLookLightsTheHeadsAndKeepsThemInTheirWindow() {
        for (look in HeadFxLib.list.filter { !it.auto }) for (mode in listOf(Mode.CHALET, Mode.PARTY)) {
            val engine = ShowEngine(AppConfig())
            var f = engine.step(1f / 60f, AudioFeatures(), ShowState(mode = mode, headFx = look.id))
            var moved = 0f; var lastX = 0f; val va = VirtualAudio(); val top = FloatArray(2)
            repeat(600) {
                f = engine.step(1f / 60f, va.step(1f / 60f, 124f, false), ShowState(mode = mode, headFx = look.id))
                for (k in 0..1) top[k] = maxOf(top[k], f.heads[k].dimmer)
                for (h in f.heads) assertTrue(look.id, h.px in -1f..1f && h.py in -1f..1f)
                moved += kotlin.math.abs(f.heads[0].px - lastX) + kotlin.math.abs(f.heads[0].py); lastX = f.heads[0].px
            }
            assertTrue("${look.id} dark in $mode", top.all { it > 0.04f })
            if (look.mix.isEmpty()) assertEquals(look.id, look.program, f.program) else assertTrue(f.program in look.mix)
            if (look.program != MhProgram.HOME) assertTrue("${look.id} still", moved > 1f)
            assertTrue(look.id, f.dmx.any { it.toInt() != 0 })
        }
    }

    @Test fun headsOffAndBlackoutStillWin() {
        for (st in listOf(ShowState(headFx = "circle", headsEnabled = false), ShowState(headFx = "circle", blackout = true))) {
            val engine = ShowEngine(AppConfig())
            var f = engine.step(1f / 60f, AudioFeatures(), st)
            repeat(200) { f = engine.step(1f / 60f, AudioFeatures(), st) }
            assertTrue(f.heads.all { it.dimmer == 0f })
        }
    }

    /** Heads whose tilt was measured and is as wide as the manual says: they may go to the floor. */
    private fun measured(c: AppConfig = AppConfig()) = measureTilt(c, SOLO, 270f).copy(guardDance = false)
    private fun installedConfig() = measured(asInstalled())
    private fun floor(r: HeadReach) = reachHeads(measured(), r)

    @Test fun untouchedHeadsGetTheWideMovementOnceAndChangedOnesStay() {
        val old = AppConfig(version = 5)
        assertTrue(sanitize(old).fixtures.all { it.onFloor && it.tiltSpanDeg == HeadReach.WALLS.tiltDeg })          // the floor only after the tilt was measured
        assertTrue(sanitize(placeHeads(old, true)).fixtures.all { it.tiltSpanDeg == HeadReach.WALLS.tiltDeg })
        val v35 = reachHeads(old, HeadReach.WALLS).copy(version = 6)
        assertTrue(sanitize(v35).let { c -> HeadReach.of(c) == HeadReach.WALLS && c.fixtures.all { it.maxDimmer == 1f } && c.safety.maxHeadDimmer == 1f })
        assertEquals(HeadReach.WALLS, HeadReach.of(sanitize(v35.copy(version = 7))))
        val v36 = reachHeads(old, HeadReach.WALLS).let { c -> c.copy(version = 7, fixtures = c.fixtures.map { it.copy(tiltSpanDeg = 112f) }) }
        assertEquals(HeadReach.WALLS, HeadReach.of(sanitize(v36)))
        val own = old.copy(fixtures = old.fixtures.map { it.copy(tiltSpanDeg = 22f) })
        assertTrue(sanitize(own).fixtures.all { it.tiltSpanDeg == 22f && !it.onFloor })
        assertEquals(HeadReach.CEILING, HeadReach.of(sanitize(reachHeads(old, HeadReach.CEILING).copy(version = 7))))
        // a protected zone keeps protecting the same directions
        val z = placeHeads(old, true).let { c -> c.copy(fixtures = c.fixtures.map { it.copy(avoid = Zone(-0.5f, 0.5f, 0.5f, 1f)) }) }
        val a = reachHeads(z, HeadReach.WALLS).fixtures[0].avoid!!
        assertEquals(0.5f * 40f, a.y0 * 60f, 0.01f); assertEquals(0.5f * 90f, a.x1 * 180f, 0.01f)
    }

    /** Once the filters have a name, each head shows the colour of its half of the wall; before that it stays white. */
    @Test fun theHeadsWearTheColourOfTheWall() {
        val g = Geometry(28); val f = Frame(28); val w = WallLight()
        for (c in 0 until 12) for (r in 0 until 28) if (c < 6) f.set(c, r, 0.9f, 0.05f, 0.05f) else f.set(c, r, 0.05f, 0.1f, 0.9f)
        repeat(60) { w.read(f, g, 1f / 60f) }
        assertTrue(w.rgb[0] shr 16 and 255 > 200 && w.rgb[0] and 255 < 60); assertTrue(w.rgb[1] and 255 > 200 && w.rgb[1] shr 16 and 255 < 60)

        val names = listOf(0xFF2010, 0xFF8010, 0xFFE020, 0x20FF30, 0x30E0FF, 0x2040FF, 0x8030FF, 0xFF30C0, 0xFF70A0)
        val base = floor(HeadReach.WALLS)
        val known = base.copy(fixtureProfiles = base.fixtureProfiles.map { p -> if (p.id != SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> if (i == 0) s else s.copy(name = "c$i", rgb = names[i - 1]) }) })
        fun colours(cfg: AppConfig, pal: String): Pair<Set<Int>, EngineFrame> {
            val e = ShowEngine(cfg); lateinit var fr: EngineFrame
            repeat(900) { fr = e.step(1f / 60f, AudioFeatures(), ShowState(mode = Mode.DJ, djEffect = "spectrum_sym", djPalette = pal, noMusic = true, headFx = "club")) }
            return fr.heads.map { it.rgb }.toSet() to fr
        }
        for ((pal, ok) in listOf("fire" to setOf(0xFF2010, 0xFF8010, 0xFFE020), "ocean" to setOf(0x30E0FF, 0x2040FF))) {
            val (c, fr) = colours(known, pal)
            assertTrue("$pal ${c.map { it.toString(16) }}", ok.containsAll(c))
            val slot = known.profile(SOLORAY_ID)!!.colors.first { it.rgb == fr.heads[0].rgb }.dmx
            assertEquals(slot, fr.dmx[7].toInt() and 255)
        }
        assertEquals(setOf(0xFFFFFF), colours(base, "fire").first)
    }

    /** Under the AI Director, with music, the heads on the floor take part: lit, wide and without a jerk when the lead changes. */
    @Test fun theAiDirectorTakesTheHeadsAlong() {
        val cfg = floor(HeadReach.WALLS); val e = ShowEngine(cfg); val va = VirtualAudio(); val dt = 1f / 60f
        var lit = 0; var n = 0; var lo = 9f; var hi = -9f; var club = 0; var step = 0f; var lx = 0f; var ly = 0f
        repeat(60 * 150) { i ->
            val f = e.step(dt, va.step(dt, 124f, false), ShowState(mode = Mode.PARTY, partyStyle = "ai"))
            val h = f.heads[0]
            if (i > 600) {
                // (in the weak passages the heads are meant to be nearly dark)
                if (f.moment.part == SongPart.CHORUS || f.moment.part == SongPart.DROP) { n++; if (h.dimmer > 0.12f) lit++ }; if (f.program == MhProgram.SHOW) club++
                lo = minOf(lo, h.py); hi = maxOf(hi, h.py)
                step = maxOf(step, kotlin.math.abs(h.px - lx) * 180f, kotlin.math.abs(h.py - ly) * 60f)
            }
            lx = h.px; ly = h.py
        }
        println("AI heads: lit $lit of $n, club $club, tilt $lo..$hi, biggest step $step deg")
        assertTrue("lit $lit of $n", lit > n * 6 / 10); assertTrue("tilt $lo..$hi", hi - lo > 1.4f); assertTrue("step $step", step < 5.5f)          // a frame at the full speed of the motors, and never a snap
    }

    /** Lit on the floor and above, never at the height of the eyes, not even while the motors are still catching up. */
    @Test fun theBeamReachesTheFloorAndIsDarkInFrontOfTheEyes() {
        val cfg = installedConfig(); val p = cfg.profile(cfg.fixtures[0].profileId)!!; val out = StringBuilder()
        for (look in HeadFxLib.list.filter { it.dimmer == 1f }) {
            val e = ShowEngine(cfg); val va = VirtualAudio(); var past = 9f; var down = 0; var up = 0; var lit = 0; val n = 60 * 45
            repeat(n) {
                val f = e.step(1f / 60f, va.step(1f / 60f, 124f, false), ShowState(mode = Mode.PARTY, partyStyle = "ai", headFx = look.id))
                val lean = kotlin.math.abs(FixtureDmx.angles(cfg.fixtures[0], p, f.heads[0].px, f.heads[0].py).second - 135f)
                val dmx = f.dmx[cfg.fixtures[0].address - 1 + p.dimmer - 1].toInt() and 255
                past = if (lean > EYES_FROM && lean < EYES_TO) 0f else past + 1f / 60f
                if (past < 0.25f) assertEquals("${look.id} lit at $lean", 0, dmx)
                if (dmx > 12) { lit++; if (lean >= EYES_TO) down++ else up++ }
            }
            out.append("${look.id} lit ${lit * 100 / n}% floor ${down * 100 / n}% above ${up * 100 / n}%; ")
            assertTrue("${look.id} lit $lit", lit > n * 35 / 100)
            if (look.id in setOf("auto", "club", "sweep", "spin", "circle", "whip", "chase", "jump", "cross", "eight")) assertTrue("${look.id} floor $down above $up", down > n / 5 && up > n / 10)
        }
        println("ROOM $out")
    }

    /** The heads swell and fade together with the wall, from nearly nothing to full light. */
    @Test fun theHeadsBreatheWithTheWall() {
        val cfg = installedConfig()
        for (fxId in listOf("auto", "sweep")) {
            val e = ShowEngine(cfg.copy(fixtures = cfg.fixtures.map { it.copy(tiltSpanDeg = 60f) })); val va = VirtualAudio()
            val w = ArrayList<Double>(); val h = ArrayList<Double>()
            repeat(60 * 90) { i ->
                val f = e.step(1f / 60f, va.step(1f / 60f, 124f, false), ShowState(mode = Mode.PARTY, partyStyle = "ai", headFx = fxId))
                if (i > 900) { w += f.preview.d.average(); h += f.heads.maxOf { it.dimmer }.toDouble() }      // when they take turns, the lit one
            }
            val mw = w.average(); val mh = h.average()
            val r = w.indices.sumOf { (w[it] - mw) * (h[it] - mh) } / Math.sqrt(w.sumOf { (it - mw) * (it - mw) } * h.sumOf { (it - mh) * (it - mh) })
            val s = h.sorted()
            println("BREATHE $fxId r=$r low=${s[s.size / 10]} high=${s[s.size * 95 / 100]} max=${s.last()} mean=$mh")
            assertTrue("$fxId r $r", r > 0.4); assertTrue("$fxId ${s.last()}", s.last() > 0.9); assertTrue("$fxId low ${s[s.size / 10]}", s[s.size / 10] < 0.45)
        }
    }

    /** On every beat up, before the next one nearly out; without music out altogether, and the motors rest. */
    @Test fun theLightPulsesOnTheBeatAndGoesOutWithTheMusic() {
        val cfg = installedConfig()
        for (st in listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(mode = Mode.PARTY, headFx = "spin"), ShowState(headFx = "club"), Duos.byId("vortex")!!.apply(ShowState()))) {
            val e = ShowEngine(cfg); val va = VirtualAudio(); var beat = -1; var top = 0f; var low = 1f; val tops = ArrayList<Float>(); val lows = ArrayList<Float>()
            repeat(60 * 60) { i ->
                val a = va.step(1f / 60f, 120f, false); val f = e.step(1f / 60f, a, st)
                if (a.beatCount != beat) { beat = a.beatCount; if (i > 900 && top > 0.02f && (f.moment.part == SongPart.CHORUS || f.moment.part == SongPart.DROP)) { tops += top; lows += low }; top = 0f; low = 1f }
                top = maxOf(top, f.heads[0].dimmer); low = minOf(low, f.heads[0].dimmer)
            }
            tops.sort(); lows.sort()
            println("BREATHE pulse ${st.mode} ${st.headFx} beats ${tops.size} top ${tops[tops.size / 2]} low ${lows[lows.size / 2]}")
            assertTrue("$st low ${lows[lows.size / 2]}", lows[lows.size / 2] < 0.12f); assertTrue("$st top ${tops[tops.size / 2]}", tops[tops.size / 2] > 0.6f)
            var f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st)
            repeat(600) { f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st) }
            assertTrue("$st in silence ${f.heads[0].dimmer}", f.heads.all { it.dimmer < 0.01f }); val x = f.heads[0].px
            repeat(120) { f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st) }
            assertTrue("$st still", kotlin.math.abs(f.heads[0].px - x) < 0.02f)
        }
    }

    /** The beam goes with the picture: other pictures, other patterns and prisms; the wheels do not rattle. */
    @Test fun patternsAndPrismGoWithThePictureOnTheWall() {
        val cfg = installedConfig().copy(haze = true); val seen = HashMap<String, Set<Pair<Int, Int>>>()
        for (fx in listOf("bass_explosion", "laser_show", "checker", "cosmic_vortex", "fireworks", "aurora_curtains")) {
            val e = ShowEngine(cfg); val va = VirtualAudio(); val n = HashMap<Pair<Int, Int>, Int>(); var turns = 0; var last = -1
            repeat(60 * 60) { i ->
                val f = e.step(1f / 60f, va.step(1f / 60f, 120f, false), ShowState(mode = Mode.DJ, djEffect = fx, headFx = "spin"))
                val h = f.heads[0]; if (i > 300) { n.merge(h.gobo to h.prism, 1, Int::plus); if (h.gobo != last) { turns++; last = h.gobo } }
            }
            val main = n.filter { it.value > 200 }.keys; seen[fx] = main; val o = HeadOptics.of(fx)
            println("ROOM optics $fx $o $n turns $turns")
            assertTrue("$fx $n", main.any { (it.first > 0) == o.gobo && it.second == o.prism }); assertTrue("$fx turns $turns", turns <= 18)
        }
        assertEquals("$seen", seen.size, seen.values.toSet().size)
        for (i in Effects.ALL) HeadOptics.of(i.id)
    }

    /** Levels: nearly dark without bass, flashes on the bass when it is back, dark in between, in changing figures; a strobe on the sixteenths, except in guest mode. */
    @Test fun levelsFlashesOnTheBassAndRestsWithoutIt() {
        for (bpm in listOf(126f, 136f, 174f)) for (fast in listOf(false, true)) {
            val cfg = installedConfig().copy(guestMode = !fast); val e = ShowEngine(cfg); val st = Duos.byId("levels")!!.apply(ShowState(brightness = 1f)); val spb = 60f / bpm
            val top = FloatArray(4); val low = FloatArray(4) { 9f }; val headTop = FloatArray(4); val pictures = HashSet<Int>(); var worst = 0; var both = 0; var peaks = 0
            val ups = ArrayDeque<Float>(); var armed = true; var peakV = 0f
            for (part in 0..3) for (k in 0 until 60 * 30) {                               // no bass, bass, no bass, bass
                val i = part * 1800 + k; val t = i / 60f; val beats = t / spb; val b = beats.toInt(); val ph = beats - b; val hit = kotlin.math.exp(-ph * 5f)
                val b0 = (part * 30f / spb).toInt(); val kicks = when (part) { 0 -> 0; 1 -> b - b0; 2 -> (60f / spb).toInt() - (30f / spb).toInt(); else -> (60f / spb).toInt() - (30f / spb).toInt() + b - b0 }
                val a = if (part % 2 == 0) AudioFeatures(t = t, level = 0.25f, bass = 0.1f, mid = 0.3f, high = 0.2f, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = kicks, energy = 0.25f, energyLong = 0.5f, silent = false)
                    else AudioFeatures(t = t, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = kicks, energy = 0.85f, energyLong = 0.6f, silent = false)
                val f = e.step(1f / 60f, a, st); val v = f.preview.d.average().toFloat(); val h = f.heads.maxOf { it.dimmer }
                if (k > 360) {
                    top[part] = maxOf(top[part], v); low[part] = minOf(low[part], v); headTop[part] = maxOf(headTop[part], h)
                    if (part == 1 && ph < 0.12f) { var p = 0; for (c in 0 until 12) if (f.preview.d[f.preview.idx(c, 5)] + f.preview.d[f.preview.idx(c, 5) + 1] + f.preview.d[f.preview.idx(c, 5) + 2] > 0.3f) p = p or (1 shl c); pictures += p }
                    if (part % 2 == 1) { if (armed && v > 0.15f) { ups.addLast(t); armed = false }; if (v < 0.09f) armed = true; while (ups.isNotEmpty() && t - ups.first() > 1f) ups.removeFirst(); worst = maxOf(worst, ups.size) }
                }
            }
            println("BREATHE levels $bpm fast=$fast wall top ${top.toList()} low ${low.toList()} heads ${headTop.toList()} pictures ${pictures.size} flashes a second $worst")
            for (p in listOf(0, 2)) { assertTrue("dark ${top.toList()}", top[p] < 0.08f); assertTrue("heads ${headTop.toList()}", headTop[p] < 0.12f) }
            for (p in listOf(1, 3)) { assertTrue("bright ${top.toList()}", top[p] > 0.35f); assertTrue("dark between ${low.toList()}", low[p] < 0.03f); assertTrue("heads ${headTop.toList()}", headTop[p] > 0.9f) }
            assertTrue("figures $pictures", pictures.size >= 6); assertTrue("$worst flashes a second at $bpm", worst in (if (fast) 7..13 else 1..3))
        }
    }
}
