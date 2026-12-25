package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
import ro.geovila.lightstudio.core.SOLORAY_ID
import ro.geovila.lightstudio.core.VirtualAudio
import ro.geovila.lightstudio.core.WallLight
import ro.geovila.lightstudio.core.Zone
import ro.geovila.lightstudio.core.placeHeads
import ro.geovila.lightstudio.core.reachHeads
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
            var moved = 0f; var lastX = 0f
            repeat(600) {
                f = engine.step(1f / 60f, AudioFeatures(), ShowState(mode = mode, headFx = look.id))
                for (h in f.heads) assertTrue(look.id, h.px in -1f..1f && h.py in -1f..1f)
                moved += kotlin.math.abs(f.heads[0].px - lastX) + kotlin.math.abs(f.heads[0].py); lastX = f.heads[0].px
            }
            assertTrue("${look.id} dark in $mode", f.heads.all { it.dimmer > 0f })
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

    private fun floor(r: HeadReach) = reachHeads(AppConfig(), r)

    @Test fun onTheFloorTheHeadsCrossTheWholeRoomInsideTheirLimits() {
        for (r in HeadReach.entries) for (look in HeadFxLib.list.filter { !it.auto }) {
            val cfg = floor(r); val engine = ShowEngine(cfg)
            var lo = 999f; var hi = -999f; var plo = 999f; var phi = -999f; var prev: Pair<Float, Float>? = null; var fast = 0f
            repeat(60 * 25) {
                val f = engine.step(1f / 60f, AudioFeatures(), ShowState(mode = Mode.PARTY, headFx = look.id))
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
        assertTrue(sanitize(old).fixtures.all { it.onFloor && it.tiltSpanDeg == HeadReach.WALLS.tiltDeg })
        assertTrue(sanitize(placeHeads(old, true)).fixtures.all { it.tiltSpanDeg == HeadReach.WALLS.tiltDeg })
        val own = old.copy(fixtures = old.fixtures.map { it.copy(tiltSpanDeg = 22f) })
        assertTrue(sanitize(own).fixtures.all { it.tiltSpanDeg == 22f && !it.onFloor })
        assertEquals(HeadReach.CEILING, HeadReach.of(sanitize(reachHeads(old, HeadReach.CEILING).copy(version = 6))))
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
                n++; if (h.dimmer > 0.12f) lit++; if (f.program in HeadFxLib.byId("club").mix) club++
                lo = minOf(lo, h.py); hi = maxOf(hi, h.py)
                step = maxOf(step, kotlin.math.abs(h.px - lx) * 180f, kotlin.math.abs(h.py - ly) * 60f)
            }
            lx = h.px; ly = h.py
        }
        println("AI heads: lit $lit of $n, club $club, tilt $lo..$hi, biggest step $step deg")
        assertTrue("lit $lit of $n", lit > n * 6 / 10); assertTrue("tilt $lo..$hi", hi - lo > 1.4f); assertTrue("step $step", step < 5f)
    }
}
