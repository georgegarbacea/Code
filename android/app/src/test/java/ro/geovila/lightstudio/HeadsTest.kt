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

    @Test fun onTheFloorTheHeadsCrossTheWholeRoomInsideTheirLimits() {
        for (r in HeadReach.entries) for (look in HeadFxLib.list.filter { !it.auto }) {
            val cfg = floor(r); val engine = ShowEngine(cfg); val va = VirtualAudio()
            var lo = 999f; var hi = -999f; var plo = 999f; var phi = -999f; var prev: Pair<Float, Float>? = null; var fast = 0f
            repeat(60 * 25) {
                val f = engine.step(1f / 60f, va.step(1f / 60f, 124f, false), ShowState(mode = Mode.PARTY, headFx = look.id))
                val (pan, tilt) = FixtureDmx.angles(cfg.fixtures[0], cfg.profile(cfg.fixtures[0].profileId)!!, f.heads[0].px, f.heads[0].py)
                assertTrue("${look.id} $tilt", kotlin.math.abs(tilt - 135f) <= r.tiltDeg + 0.1f)
                prev?.let { fast = maxOf(fast, kotlin.math.abs(pan - it.first) * 60f) }; prev = pan to tilt
                lo = minOf(lo, tilt); hi = maxOf(hi, tilt); plo = minOf(plo, pan); phi = maxOf(phi, pan)
            }
            assertTrue("${look.id} too fast: $fast", fast <= 221f)
            if (r == HeadReach.WALLS) when (look.id) {
                "sweep", "whip", "cross", "eight" -> assertTrue("${look.id} tilt ${hi - lo}", hi - lo > 95f)
                "spin", "circle" -> assertTrue("${look.id} pan ${phi - plo}", phi - plo > 330f)
            }
        }
    }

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
        assertTrue("lit $lit of $n", lit > n * 6 / 10); assertTrue("tilt $lo..$hi", hi - lo > 1.4f); assertTrue("step $step", step < 5f)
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

    @Test fun aPairLightsWallAndHeadsTogetherAndEndsWithTheNextChoice() {
        val cfg = installedConfig(); val out = StringBuilder()
        for (d in Duos.ALL) {
            assertEquals(d.effect, Effects.info(d.effect).id); assertEquals(d.palette, Palette.byId(d.palette).id); assertEquals(d.look, HeadFxLib.byId(d.look).id)
            assertTrue(d.id, !Effects.info(d.effect).strobe)
            val e = ShowEngine(cfg); val va = VirtualAudio(); val st = d.apply(ShowState()); var heads = 0; var wall = 0; var n = 0; var lo = 9f; var hi = -9f
            repeat(60 * 40) { i ->
                val f = e.step(1f / 60f, va.step(1f / 60f, 124f, false), st)
                if (i > 300) { n++; if (f.heads.any { it.dimmer > 0.05f }) heads++; if (f.preview.d.any { it > 0.1f }) wall++; lo = minOf(lo, f.heads[0].py); hi = maxOf(hi, f.heads[0].py) }
            }
            out.append("${d.id} heads ${heads * 100 / n}% wall ${wall * 100 / n}% lean $lo..$hi; ")
            assertTrue("${d.id} heads $heads of $n", heads > n * 35 / 100); assertTrue("${d.id} wall $wall of $n", wall > (if (d.id == Duos.MAX) n / 5 else if (d.id == Duos.LEVELS) n / 4 else n / 2))       // Levels is dark between its flashes, those of the other one are shorter still
            // no music: both calm down
            var f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st)
            repeat(600) { f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st) }
            assertTrue("${d.id} silent ${f.heads[0].dimmer}", f.heads.all { it.dimmer < 0.2f })
        }
        println("ROOM pairs $out")
        val on = Duos.byId("bass")!!.apply(ShowState())
        assertEquals("bass", on.copy(brightness = 0.3f).after(on).duo)
        on.copy(mode = Mode.PARTY).after(on).let { assertEquals("", it.duo); assertEquals("auto", it.headFx) }
        on.copy(headFx = "spin").after(on).let { assertEquals("", it.duo); assertEquals("spin", it.headFx) }
        Duos.byId("call")!!.apply(on).after(on).let { assertEquals("call", it.duo); assertEquals("CALL", it.choreo) }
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
        val cfg = installedConfig(); val seen = HashMap<String, Set<Pair<Int, Int>>>()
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

    /** In the strong parts the wall pumps on the beat too; without music it sinks to almost nothing. */
    @Test fun theWallPumpsWithTheHeadsAndSinksWithoutMusic() {
        val cfg = installedConfig()
        for (st in listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(mode = Mode.PARTY), Duos.byId("vortex")!!.apply(ShowState()))) {
            val e = ShowEngine(cfg); val va = VirtualAudio(); var beat = -1; var top = 0.0; var low = 9.0; val ratio = ArrayList<Double>()
            repeat(60 * 60) { i ->
                val a = va.step(1f / 60f, 120f, false); val f = e.step(1f / 60f, a, st); val v = f.preview.d.average()
                if (a.beatCount != beat) { beat = a.beatCount; if (i > 900 && top > 0.01) ratio += low / top; top = 0.0; low = 9.0 }
                top = maxOf(top, v); low = minOf(low, v)
            }
            ratio.sort()
            var f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st)
            repeat(600) { f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st) }
            println("BREATHE wall ${st.mode} ${st.partyStyle} low/top strong ${ratio[ratio.size / 5]} median ${ratio[ratio.size / 2]} silent ${f.preview.d.average()}")
            assertTrue("$st $ratio", ratio[ratio.size / 5] < 0.6); assertTrue("$st silent", f.preview.d.average() < 0.04 && f.preview.d.max() < 0.05f)
        }
    }

    /** The movement follows the music: a push on every beat, and further in the strong parts than in the quiet ones. */
    @Test fun theMovementFollowsTheMusic() {
        val cfg = installedConfig(); val p = cfg.profile(cfg.fixtures[0].profileId)!!
        var bad = ""
        for (look in listOf("spin", "sweep", "circle", "eight", "fan")) {
            val way = FloatArray(2)
            for (quiet in listOf(false, true)) {
                val e = ShowEngine(cfg); var last: Pair<Float, Float>? = null; val on = FloatArray(2); val n = IntArray(2)
                repeat(60 * 60) { i ->
                    val b = i / 30; val ph = (i % 30) / 30f; val hit = kotlin.math.exp(-ph * 5f)
                    val a = if (quiet) AudioFeatures(t = i / 60f, level = 0.25f, bass = 0.1f + 0.1f * hit, mid = 0.3f, high = 0.2f, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, energy = 0.2f, energyLong = 0.25f, silent = false)
                        else AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.7f, silent = false)
                    val f = e.step(1f / 60f, a, ShowState(mode = Mode.PARTY, partyStyle = "ai", headFx = look))
                    val now = FixtureDmx.angles(cfg.fixtures[0], p, f.heads[0].px, f.heads[0].py)
                    last?.let { val d = kotlin.math.abs(now.first - it.first) + kotlin.math.abs(now.second - it.second)
                        if (i > 900) { val k = if ((a.beatPhase + 0.95f) % 1f < 0.45f) 0 else 1; on[k] += d; n[k]++; way[if (quiet) 1 else 0] += d } }
                    last = now
                }
                println("BREATHE move $look quiet=$quiet on the beat ${on[0] / n[0] * 60f} deg/s, before the next ${on[1] / n[1] * 60f} deg/s")
                if (on[0] / n[0] <= 1.15f * on[1] / n[1]) bad += "$look quiet=$quiet not on the beat; "
            }
            println("BREATHE way $look strong ${way[0]} quiet ${way[1]}"); if (way[0] <= way[1] * 1.4f) bad += "$look way ${way[0]} ${way[1]}; "
        }
        assertEquals("", bad)
    }

    /** Weak music, nearly dark; strong music, much light – the heads and the wall, and back again. */
    @Test fun theLightFollowsTheStrengthOfTheMusic() {
        val cfg = installedConfig()
        for (st in listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(mode = Mode.PARTY), Duos.byId("bass")!!.apply(ShowState()))) {
            val e = ShowEngine(cfg); val head = FloatArray(4); val wall = FloatArray(4)
            for (part in 0..3) repeat(60 * 25) { k ->                                   // weak, strong, weak, strong
                val i = part * 1500 + k; val b = i / 30; val ph = (i % 30) / 30f; val hit = kotlin.math.exp(-ph * 5f)
                val a = if (part % 2 == 0) AudioFeatures(t = i / 60f, level = 0.25f, bass = 0.1f + 0.1f * hit, mid = 0.3f, high = 0.2f, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = part * 25, energy = 0.25f, energyLong = 0.5f, silent = false, loudDb = -26f, fullDb = -15f)
                    else AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, bands = FloatArray(32) { 0.45f + 0.3f * hit }, onset = hit, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = (part - 1) * 25 + k / 30, energy = 0.85f, energyLong = 0.6f, silent = false, loudDb = -14f, fullDb = -15f)
                val f = e.step(1f / 60f, a, st)
                if (k > 600) { head[part] = maxOf(head[part], f.heads.maxOf { it.dimmer }); wall[part] += f.preview.d.average().toFloat() / 899f }
            }
            println("BREATHE strength ${st.mode} ${st.partyStyle} heads ${head.toList()} wall ${wall.toList()}")
            for (w in listOf(0, 2)) { assertTrue("$st ${head.toList()}", head[w] < 0.45f * head[w + 1] && head[w + 1] > 0.8f); assertTrue("$st ${wall.toList()}", wall[w] < 0.65f * wall[w + 1]) }
        }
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

    /** Levels MAX: full white from the strobe inside the heads, a faster wall, dark places in the bar – and nothing of it for guests or without music. */
    @Test fun levelsMaxIsFullAndFast() {
        for (bpm in listOf(126f, 136f, 174f)) for (guest in listOf(false, true)) {
            val cfg = installedConfig().copy(guestMode = guest).let { it.copy(ledNode = it.ledNode.copy(fps = 60)) }; val e = ShowEngine(cfg); val st = Duos.byId("levelsmax")!!.apply(ShowState(brightness = 0.4f, headsLevel = 0.5f)); val spb = 60f / bpm
            var strobe = 0; var lit = 0; var full = 0; var dark = 0; var n = 0; var worst = 0; var coloured = 0; var quietStrobe = 0; var quietLight = 0f; val ups = ArrayDeque<Float>(); var armed = true; var gate = 0; var was = false; val apart = HashSet<Int>()
            for (part in 0..2) for (k in 0 until 60 * 30) {                               // bass, silence, bass
                val i = part * 1800 + k; val t = i / 60f; val beats = t / spb; val b = beats.toInt(); val ph = beats - b; val hit = kotlin.math.exp(-ph * 5f)
                val a = if (part == 1) AudioFeatures(t = t, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = (30f / spb).toInt(), energy = 0f, energyLong = 0.4f, silent = true, silenceS = k / 60f)
                    else AudioFeatures(t = t, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = if (part == 0) b else b - (30f / spb).toInt(), energy = 0.85f, energyLong = 0.6f, silent = false)
                val f = e.step(1f / 60f, a, st); if (k < 360) continue
                val dim = listOf(0, 13).map { f.dmx[it + 5].toInt() and 255 }; val sh = listOf(0, 13).map { f.dmx[it + 6].toInt() and 255 }; val v = f.preview.d.average().toFloat()
                if (part == 1) { if (sh.any { it > 0 }) quietStrobe++; quietLight = maxOf(quietLight, dim.max() / 255f, v); continue }
                n++; if (dim.max() > 0) { lit++; if (dim.max() == 255) full++; if (sh.max() > 150) strobe++ } else dark++
                if ((dim[0] > 0) != (dim[1] > 0)) apart += if (dim[0] > 0) 0 else 1
                for (h in 0..1) if (dim[h] > 0 && (f.dmx[h * 13 + 7].toInt() and 255) != 6) coloured++
                if (dim.max() > 0 && !was) gate++; was = dim.max() > 0
                if (armed && v > 0.12f) { ups.addLast(t); armed = false }; if (v < 0.05f) armed = true; while (ups.isNotEmpty() && t - ups.first() > 1f) ups.removeFirst(); worst = maxOf(worst, ups.size)
            }
            println("BREATHE max $bpm guest=$guest lit ${100 * lit / n}% full ${100 * full / maxOf(1, lit)}% strobe ${100 * strobe / maxOf(1, lit)}% dark ${100 * dark / n}% gates $gate wall $worst/s coloured $coloured quiet $quietStrobe $quietLight apart $apart")
            assertEquals("no strobe without music", 0, quietStrobe); assertTrue("dark without music $quietLight", quietLight < 0.05f)
            if (guest) { assertEquals(0, strobe); assertTrue("$worst for guests", worst in 1..3) }
            else { assertTrue("strobe $strobe of $lit", strobe > lit * 6 / 10); assertTrue("full $full of $lit", full > lit * 95 / 100); assertTrue("dark $dark of $n", dark in n / 12..n / 2); assertEquals(0, coloured); assertEquals(setOf(0, 1), apart); assertTrue("$worst flashes a second", worst in 11..19) }
        }
    }

    /** It turns the light all the way up, and gives it back when it ends – unless it was moved by hand. */
    @Test fun levelsMaxGivesTheLightBack() {
        val was = ShowState(brightness = 0.4f, headsLevel = 0.5f, master = 0.8f); val on = Duos.byId("levelsmax")!!.apply(was).after(was)
        assertEquals(listOf(1f, 1f, 1f), listOf(on.brightness, on.headsLevel, on.master)); assertEquals(on, Duos.byId("levelsmax")!!.apply(on).after(on))
        for (n in listOf(on.copy(mode = Mode.CHALET), Duos.byId("bass")!!.apply(on))) n.after(on).let { assertEquals(listOf(0.4f, 0.5f, 0.8f), listOf(it.brightness, it.headsLevel, it.master)); assertEquals(null, it.before) }
        val moved = on.copy(headsLevel = 0.7f).after(on); assertEquals("levelsmax", moved.duo); moved.copy(mode = Mode.PARTY).after(moved).let { assertEquals(0.7f, it.headsLevel); assertEquals(0.4f, it.brightness) }
    }

    /** After its hour (or the time set) it ends by itself: back to what was on before, at the light of before; so it does when the show is stopped. */
    @Test fun levelsMaxEndsByItself() {
        assertEquals(60, installedConfig().safety.maxMinutes); assertEquals(60, sanitize(installedConfig().let { it.copy(safety = it.safety.copy(maxMinutes = 999)) }).safety.maxMinutes)
        val c = MaxClock(); assertFalse(c.over(0, true, false, 60)); assertFalse(c.over(1000, true, true, 60)); assertEquals(60, c.left(1000, 60))
        assertFalse(c.over(1000 + 3_599_000, true, true, 60)); assertEquals(1, c.left(1000 + 3_599_000, 60)); assertTrue(c.over(1000 + 3_600_000, true, true, 60)); assertEquals(0, c.left(5_000_000, 60))
        c.over(0, true, true, 5); assertFalse(c.over(1000, false, true, 5)); assertFalse(c.over(900_000, true, true, 5)); assertTrue(c.over(900_500, true, false, 5))
        for (was in listOf(ShowState(mode = Mode.PARTY, brightness = 0.4f, headFx = "circle"), Duos.byId("fire")!!.apply(ShowState(brightness = 0.4f)))) {
            val on = Duos.byId("levelsmax")!!.apply(was).after(was); assertEquals(was, on.afterMax().after(on))
        }
    }

    /** The stage show: more way than the club look, strikes that stand still before the next beat, lit on the way, and on the floor. */
    @Test fun theStageShowStrikesAndStands() {
        val cfg = installedConfig(); val p = cfg.profile(cfg.fixtures[0].profileId)!!; val way = HashMap<String, Float>()
        for (look in listOf("club", "show")) {
            val e = ShowEngine(cfg); var last: Pair<Float, Float>? = null; var lit = 0; var down = 0; var n = 0; var stands = 0; var beatsN = 0; var late = 0f; var early = 0f; var sum = 0f; var fast = 0f; val places = HashSet<Pair<Int, Int>>()
            repeat(60 * 100) { i ->
                val b = i / 30; val ph = (i % 30) / 30f; val hit = kotlin.math.exp(-ph * 5f)
                val f = e.step(1f / 60f, AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.7f, silent = false), ShowState(mode = Mode.PARTY, partyStyle = "ai", headFx = look))
                val now = FixtureDmx.angles(cfg.fixtures[0], p, f.heads[0].px, f.heads[0].py)
                last?.let { if (i > 600) { val d = kotlin.math.abs(now.first - it.first) + kotlin.math.abs(now.second - it.second); sum += d; n++; fast = maxOf(fast, kotlin.math.abs(now.first - it.first) * 60f)
                    if (f.heads[0].dimmer > 0.1f) { lit++; if (kotlin.math.abs(now.second - 135f) >= EYES_TO) down++ }
                    if (ph < 0.5f) early += d else if (ph > 0.8f) late += d
                    if (i % 30 == 29) { beatsN++; if (late < 0.25f * early && early > 10f) stands++; early = 0f; late = 0f; places += (now.first / 20f).toInt() to (now.second / 20f).toInt() } } }
                last = now
            }
            way[look] = sum / n * 60f
            println("BREATHE stage $look ${way[look]} deg/s lit ${lit * 100 / n}% floor ${down * 100 / n}% strikes $stands of $beatsN places ${places.size} fastest $fast")
            if (look == "show") { assertTrue("$stands of $beatsN", stands > beatsN / 5); assertTrue("lit $lit of $n", lit > n * 6 / 10); assertTrue("floor $down", down > n / 4); assertTrue("$places", places.size >= 20); assertTrue("$fast", fast <= 221f) }
        }
    }

    /** The wall plays the partner of every picture of the stage show, on the same beats, without cuts and without losing its light. */
    @Test fun theWallPlaysTheStageShowWithTheHeads() {
        val cfg = installedConfig(); val e = ShowEngine(cfg); val g = Geometry(e.stageWall.gain.size / NUM_PROFILES); val rows = g.y.size
        val st = Duos.byId("stage")!!.apply(ShowState()); val seen = HashSet<Int>(); var last: FloatArray? = null; var jump = 0f; var mean = 0.0; var n = 0
        val floorY = ArrayList<Float>(); val wings = Array(2) { ArrayList<Float>() }; val tops = HashMap<Int, Float>(); val changes = HashMap<Int, Float>(); var most = 0f; var rises = 0; var before = 0f; var flash = 0
        repeat(60 * 120) { i ->
            val b = i / 30; val ph = (i % 30) / 30f; val hit = kotlin.math.exp(-ph * 5f)
            val f = e.step(1f / 60f, AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.7f, silent = false), st)
            val s = e.mh.stage
            if (i > 900 && s != null) {
                val w = e.stageWall.gain; seen += s.picture; n++; mean += w.average(); most = maxOf(most, e.stageWall.k)
                var sum = 0f; var y = 0f; var out = 0f
                for (c in 0 until NUM_PROFILES) for (r in 0 until rows) { val v = w[c * rows + r]; sum += v; y += v * g.y[r]; out += v * g.dist[c] }
                if (s.picture == 5 && s.pos > 1f && ph > 0.7f) floorY += y / sum
                if (s.picture == 1 && s.pos > 1f && ph > 0.7f) wings[s.beat % 2] += out / sum
                tops.merge(s.picture, w.max() - w.min(), ::maxOf)
                last?.let { l -> var d = 0f; for (k in l.indices) d += kotlin.math.abs(w[k] - l[k]); changes.merge(s.picture, d / l.size, ::maxOf); jump = maxOf(jump, d / l.size) }
                last = w.copyOf()
            }
            assertTrue(f.preview.d.all { it in 0f..1f })
        }
        println("BREATHE stagewall pictures $seen k $most mean ${mean / n} jump $jump floor ${floorY.average()} wings ${wings[0].average()} ${wings[1].average()} contrast $tops")
        assertTrue("$seen", seen.containsAll((0..7).toList())); assertTrue("k $most", most > 0.7f)
        assertTrue("floor", floorY.average() < 0.42); assertTrue("wings", wings[0].average() > wings[1].average() + 0.15)
        assertTrue("jump $jump", jump < 0.25f); assertTrue("mean ${mean / n}", mean / n > 0.5); assertTrue("$tops", tops.values.all { it > 0.5f })
    }

    /** The map: a place keeps its direction when the limits change, and the light goes wall, ceiling, floor – and never into the eyes. */
    @Test fun theLightCrossesTheMappedRoom() {
        val plain = installedConfig(); assertTrue(!roomReady(plain))
        val at = mapOf(RoomPlace.PANEL to (0.35f to 0.45f), RoomPlace.CEILING to (0.05f to 0.1f), RoomPlace.DANCE to (0.2f to 0.9f), RoomPlace.TABLE to (0.7f to 0.3f), RoomPlace.BACK to (0f to 0.4f))
        val cfg = plain.copy(fixtures = plain.fixtures.map { f -> at.entries.fold(f) { o, (pl, xy) -> o.learn(pl, plain.profile(f.profileId)!!, f.side * xy.first, xy.second) } })
        assertTrue(roomReady(cfg)); assertEquals(cfg.fixtures.map { it.room }, sanitize(cfg).fixtures.map { it.room })
        for (f in cfg.fixtures) { val s = f.spot(RoomPlace.PANEL)!!; assertEquals(f.side * 0.35f, s.x, 0.001f); assertEquals(0.45f, s.y, 0.001f) }
        val near = reachHeads(cfg, HeadReach.WALLS); val p = cfg.profile(cfg.fixtures[0].profileId)!!
        near.fixtures[0].let { f -> val s = f.spot(RoomPlace.PANEL)!!; val was = cfg.fixtures[0].spot(RoomPlace.PANEL)!!
            assertEquals(FixtureDmx.angles(cfg.fixtures[0], p, was.x, was.y).second, FixtureDmx.angles(f, p, s.x, s.y).second, 0.01f); assertEquals(null, f.spot(RoomPlace.DANCE)) }
        assertTrue(roomReady(near))                  // without the floor the light ends on the wall behind
        assertTrue(placeHeads(cfg, false).fixtures.all { it.room.isEmpty() })

        fun play(c: AppConfig, st: ShowState, each: (Int, Int, EngineFrame, ShowEngine) -> Unit) { val e = ShowEngine(c)
            repeat(60 * 100) { i -> val b = i / 30; val ph = (i % 30) / 30f; val hit = kotlin.math.exp(-ph * 5f)
                each(i, b, e.step(1f / 60f, AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = 120f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.7f, silent = false), st), e) } }
        val first = FloatArray(3) { -1f }; var order = 0; var runs = 0; val near2 = HashMap<RoomPlace, Float>(); var wallHigh = 0.0; var wallLow = 9.0; var jump = 0f; var last: FloatArray? = null
        play(cfg, Duos.byId("room")!!.apply(ShowState())) { i, _, f, e ->
            val s = e.mh.stage
            if (i > 900 && s != null) {
                assertTrue("${s.picture}", s.picture in listOf(MovingHeadShow.RIVER, MovingHeadShow.HOMEWARD, MovingHeadShow.PLACES))
                val h = f.heads[0]; val fx = cfg.fixtures[0]; val lean = kotlin.math.abs(FixtureDmx.angles(fx, p, h.px, h.py).second - 135f)
                if (h.dimmer > 0.02f) assertTrue("lit at $lean", lean <= EYES_FROM || lean >= EYES_TO)
                if (h.dimmer > 0.3f) for (pl in at.keys) { val t = fx.spot(pl)!!; val d = maxOf(kotlin.math.abs(t.x - h.px) * fx.panSpanDeg, kotlin.math.abs(t.y - h.py) * fx.tiltSpanDeg); near2.merge(pl, d, ::minOf) }
                val w = e.stageWall.gain.average()
                if (s.picture == MovingHeadShow.RIVER) {
                    if (s.pos < 0.6f) first.fill(-1f)          // the light of the picture before is still going out
                    if (s.pos in 0.8f..1.6f) wallHigh = maxOf(wallHigh, w); if (s.pos in 4f..6.5f) wallLow = minOf(wallLow, w)
                    if (h.dimmer > 0.3f && s.pos >= 0.6f) { val k = if (lean > EYES_TO) 2 else if (lean < 25f) 1 else 0; if (first[k] < 0f) first[k] = s.pos }
                    if (s.pos > 7.9f && first.any { it >= 0f }) { runs++; if (first.all { it >= 0f } && first[0] < first[1] && first[1] < first[2]) order++; first.fill(-1f) }
                }
                val g = e.stageWall.gain; last?.let { l -> var d = 0f; for (k in l.indices) d += kotlin.math.abs(g[k] - l[k]); jump = maxOf(jump, d / l.size) }; last = g.copyOf()
            }
        }
        println("BREATHE room places $near2 river $order of $runs wall $wallHigh then $wallLow jump $jump")
        assertTrue("$near2", at.keys.all { near2[it]!! < 6f }); assertTrue("$order of $runs", runs >= 2 && order == runs)
        assertTrue("wall $wallHigh $wallLow", wallLow < wallHigh * 0.8); assertTrue("jump $jump", jump < 0.25f)
        // the AI Director and the stage show take the map along, and do without it where there is none
        val with = HashSet<Int>(); val without = HashSet<Int>()
        play(cfg, ShowState(mode = Mode.PARTY, headFx = "show")) { _, _, _, e -> e.mh.stage?.let { with += it.picture } }
        play(plain, ShowState(mode = Mode.PARTY, headFx = "show")) { _, _, _, e -> e.mh.stage?.let { without += it.picture } }
        assertTrue("$with", with.containsAll(listOf(MovingHeadShow.RIVER, MovingHeadShow.HOMEWARD, MovingHeadShow.PLACES))); assertTrue("$without", without.none { it >= MovingHeadShow.RIVER })
    }

    /** The heads at GeoVila turn about 180 degrees where the manual says 270: nothing may be lit at the height of the eyes, before the measurement and after it. */
    @Test fun aNarrowerTiltThanTheManualSaysNeverShinesIntoTheEyes() {
        val had = asInstalled().let { c -> c.copy(version = 8, fixtures = c.fixtures.map { it.copy(tiltSpanDeg = 125f, room = listOf(RoomPlace.CEILING to 150f, RoomPlace.PANEL to 200f, RoomPlace.DANCE to 250f).map { (p, t) -> ro.geovila.lightstudio.core.RoomSpot(p.name, 270f, t) }) }) }
        val updated = sanitize(had); assertEquals(HeadReach.WALLS, HeadReach.of(updated)); assertTrue(!floorReachable(updated))
        val narrow = measureTilt(updated, SOLO, 180f); assertEquals(HeadReach.WALLS, HeadReach.of(narrow)); assertTrue(narrow.fixtures.all { it.tiltMeasured && it.tiltCenterDeg == 90f && it.tiltSpanDeg == 60f })
        assertEquals(HeadReach.WALLS, HeadReach.of(reachHeads(narrow, HeadReach.ROOM))); assertEquals(HeadReach.ROOM, HeadReach.of(measureTilt(updated, SOLO, 270f)))
        // what was learned keeps its real direction: 150 of 270 is 100 of 180; the "floor" was the height of the eyes and is forgotten
        assertEquals(100f, narrow.fixtures[0].room.first { it.place == "CEILING" }.tilt, 0.01f); assertTrue(narrow.fixtures[0].spot(RoomPlace.CEILING) != null)
        assertEquals(null, narrow.fixtures[0].spot(RoomPlace.DANCE)); assertTrue(!roomReady(narrow))
        val mapped = narrow.copy(fixtures = narrow.fixtures.map { it.learn(RoomPlace.BACK, narrow.profile(it.profileId)!!, it.side * 0.2f, 0.7f).learn(RoomPlace.PANEL, narrow.profile(it.profileId)!!, 0f, -0.35f) }); assertTrue(roomReady(mapped))
        val forced = updated.copy(fixtures = updated.fixtures.map { it.copy(tiltSpanDeg = 125f) })          // even with the limit pulled up by hand
        for ((name, c) in listOf("had" to forced, "updated" to updated, "narrow" to narrow, "mapped" to mapped)) for (st in listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), Duos.byId("room")!!.apply(ShowState()), Duos.byId("levels")!!.apply(ShowState()), ShowState(headFx = "spin"), ShowState(headFx = "show"))) {
            val e = ShowEngine(c); val va = VirtualAudio(); var lit = 0; var top = 0f; val fx = c.fixtures[0]; val at = fx.address - 1
            repeat(60 * 40) {
                val f = e.step(1f / 60f, va.step(1f / 60f, 126f, false), st)
                val real = kotlin.math.abs(((f.dmx[at + 2].toInt() and 255) * 256 + (f.dmx[at + 3].toInt() and 255)) / 65535f - 0.5f) * 180f          // what such a head really does
                if ((f.dmx[at + 5].toInt() and 255) > 3) { lit++; top = maxOf(top, real) }
            }
            println("BREATHE eyes $name ${st.duo}${st.headFx}${st.partyStyle} lit $lit highest lean $top")
            assertTrue("$name $top", top <= EYES_FROM + 0.1f); assertTrue("$name ${st.duo} ${st.headFx} lit $lit", lit > (if (name == "had") 60 else 300))
        }
    }

    /** With the dancers guarded the beam is on the ceiling, on the wall behind the heads or on the floor – whatever wall that is, whichever way it was shown. */
    @Test fun theDancersAreNeverLit() {
        for (range in listOf(180f, 270f)) for ((bx, by) in listOf(0.1f to 0.7f, 0.6f to 0.7f, -0.8f to -0.6f)) {
            val base = measureTilt(asInstalled(), SOLO, range); val p = base.profile(base.fixtures[0].profileId)!!; val y = by * 60f / base.fixtures[0].tiltSpanDeg
            val shown = base.fixtures.map { FixtureDmx.angles(it, p, it.side * bx, y) }
            // the other places shown as low as the motors go, all of them at the height of the eyes
            val cfg = base.copy(fixtures = base.fixtures.map { f -> val b = f.learn(RoomPlace.BACK, p, f.side * bx, y); val free = b.unbound(p); val far = 80f / free.tiltSpanDeg
                listOf(RoomPlace.CEILING to 0f, RoomPlace.PANEL to 0.3f, RoomPlace.TABLE to -0.4f, RoomPlace.DOOR to 0.7f).fold(b) { q, (pl, x) -> FixtureDmx.angles(free, p, x * f.side, -far).let { (pan, tilt) -> q.learnAt(pl, p, pan, tilt) } } })
            if (range == 180f) assertTrue(roomReady(cfg))
            cfg.fixtures.forEachIndexed { i, f -> val s = f.spot(RoomPlace.BACK)!!; assertEquals(0f, s.x, 0.01f); assertTrue(s.y > 0f); assertTrue(f.panCenterDeg in 179.9f..360.1f)
                val (pan, tilt) = FixtureDmx.angles(f, p, s.x, s.y); val d = kotlin.math.abs(pan - shown[i].first) % 360f
                assertTrue("$pan $tilt ${shown[i]}", (d < 0.1f || d > 359.9f) && kotlin.math.abs(tilt - shown[i].second) < 0.1f || kotlin.math.abs(d - 180f) < 0.1f) }
            val back = Math.toRadians((shown[0].first + (if (shown[0].second < range / 2f) 180f else 0f)).toDouble())
            for (st in listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(headFx = "show"), ShowState(headFx = "spin"), ShowState(headFx = "sweep"), Duos.byId("wave")!!.apply(ShowState()), Duos.byId("room")!!.apply(ShowState()))) {
                val e = ShowEngine(cfg); val va = VirtualAudio(); var lit = 0; var wall = 0; var ceiling = 0; var floor = 0; var worst = 0f; var n = 0
                repeat(60 * 40) { i ->
                    val f = e.step(1f / 60f, va.step(1f / 60f, 126f, false), st); val at = cfg.fixtures[0].address - 1; val b = { c: Int -> f.dmx[at + c].toInt() and 255 }
                    val pan = Math.toRadians((b(0) * 256 + b(1)) / 65535.0 * 540.0); val lean = Math.toRadians(((b(2) * 256 + b(3)) / 65535.0 - 0.5) * range)
                    val out = Math.toDegrees(kotlin.math.acos(kotlin.math.cos(lean).coerceIn(-1.0, 1.0))).toFloat(); val toBack = kotlin.math.sin(lean) * kotlin.math.cos(pan - back)       // > 0: towards the wall behind
                    if (i > 300) n++
                    if (b(5) > 3) { lit++; if (out >= EYES_TO) floor++ else if (out <= 26f) ceiling++ else if (toBack > 0) wall++; if (out < EYES_TO && toBack < -0.05) worst = maxOf(worst, out) }
                }
                println("BREATHE dancers $range $bx ${st.duo}${st.headFx} lit $lit wall $wall ceiling $ceiling floor $floor worst $worst")
                assertTrue("$range ${st.headFx} $worst", worst <= 48f); assertTrue("lit $lit", lit > (if (range == 180f) 600 else 200)); assertTrue("wall $wall", wall > 0)
            }
        }
    }

    /** At GeoVila (96 degrees, map made, dancers spared) no figure sticks to its limit, stands about or stays on one wall. */
    @Test fun theFiguresFillTheRoomTheHeadsCanReach() {
        val base = measureTilt(asInstalled(), SOLO, 192f); val p = base.profile(base.fixtures[0].profileId)!!
        val cfg = base.copy(fixtures = base.fixtures.map { f -> val b = f.learnAt(RoomPlace.BACK, p, 270f, 141f); listOf(RoomPlace.CEILING, RoomPlace.PANEL).fold(b) { q, pl -> q.learnAt(pl, p, q.panCenterDeg + 20f * f.side, q.tiltCenterDeg - (if (q.invertTilt) -50f else 50f)) } })
        assertTrue(roomReady(cfg)); val fx = cfg.fixtures[0]; val back = fx.room.first { it.place == "BACK" }.let { it.pan + (if (it.tilt > fx.tiltCenterDeg) 0f else 180f) }
        for (look in listOf("spin", "sweep", "whip", "chase", "circle", "eight", "cross", "jump", "beat", "panels", "show")) {
            val e = ShowEngine(cfg); val va = VirtualAudio(); var lit = 0; var stuck = 0; var still = 0; var wall = 0; var last: Pair<Float, Float>? = null
            repeat(60 * 36) { i -> val f = e.step(1f / 60f, va.step(1f / 60f, 126f, false), ShowState(mode = Mode.PARTY, headFx = look)); val now = FixtureDmx.angles(fx, p, f.heads[0].px, f.heads[0].py); val lean = now.second - fx.tiltCenterDeg
                if (i > 240 && f.heads[0].dimmer > 0.1f) { lit++; if (kotlin.math.abs(lean) > ro.geovila.lightstudio.core.frontLimit(fx, now.first, lean) - 0.6f) stuck++; if (kotlin.math.sin(Math.toRadians(lean.toDouble())) * kotlin.math.cos(Math.toRadians((now.first - back).toDouble())) > 0) wall++
                    last?.let { if (kotlin.math.abs(now.first - it.first) + kotlin.math.abs(now.second - it.second) < 0.1f) still++ } }
                last = now }
            println("BREATHE figure $look lit $lit stuck ${100 * stuck / lit}% still ${100 * still / lit}% wall ${100 * wall / lit}%")
            assertTrue("$look stuck", stuck < lit / 5); assertTrue("$look still", still < lit * 6 / 10); assertTrue("$look wall $wall of $lit", wall in lit / 8..lit * 9 / 10)
        }
    }
}
