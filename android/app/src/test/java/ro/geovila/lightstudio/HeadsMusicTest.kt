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

/** More of [HeadsTest], side by side with it: movement and light, pairs with the wall. */
class HeadsMusicTest {
    private fun measured(c: AppConfig = AppConfig()) = measureTilt(c, SOLO, 270f).copy(guardDance = false)
    private fun installedConfig() = measured(asInstalled())
    private fun floor(r: HeadReach) = reachHeads(measured(), r)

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
            assertTrue("${d.id} heads $heads of $n", heads > n * 35 / 100); assertTrue("${d.id} wall $wall of $n", wall > (if (Duos.storms(d.id)) n / 5 else if (d.id == Duos.LEVELS) n / 4 else n / 2))       // Levels is dark between its flashes, those of the other one are shorter still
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
            assertTrue("${look.id} too fast: $fast", fast <= HEAD_PAN_SPEED + 1f)
            if (r == HeadReach.WALLS) when (look.id) {
                "sweep", "whip", "cross", "eight" -> assertTrue("${look.id} tilt ${hi - lo}", hi - lo > 95f)
                "spin", "circle" -> assertTrue("${look.id} pan ${phi - plo}", phi - plo > 330f)
            }
        }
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
}
