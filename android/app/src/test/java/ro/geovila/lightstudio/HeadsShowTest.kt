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

/** More of [HeadsTest], in a class of its own so that the two run side by side: the shows, the map and the dancers. */
class HeadsShowTest {
    private fun measured(c: AppConfig = AppConfig()) = measureTilt(c, SOLO, 270f).copy(guardDance = false)
    private fun installedConfig() = measured(asInstalled())
    private fun floor(r: HeadReach) = reachHeads(measured(), r)

    /** Levels MAX: full white on every sixteenth, a faster wall, dark places in the bar – and nothing of it for guests or without music. */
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
                n++; if (dim.max() > 0) { lit++; if (dim.max() == 255) full++; if (sh.max() > 0) strobe++ } else dark++
                if ((dim[0] > 0) != (dim[1] > 0)) apart += if (dim[0] > 0) 0 else 1
                for (h in 0..1) if (dim[h] > 0 && (f.dmx[h * 13 + 7].toInt() and 255) != 6) coloured++
                if (dim.max() > 0 && !was) gate++; was = dim.max() > 0
                if (armed && v > 0.12f) { ups.addLast(t); armed = false }; if (v < 0.05f) armed = true; while (ups.isNotEmpty() && t - ups.first() > 1f) ups.removeFirst(); worst = maxOf(worst, ups.size)
            }
            val persec = gate / (n / 60f); println("BREATHE max $bpm guest=$guest heads $persec/s lit ${100 * lit / n}% full ${100 * full / maxOf(1, lit)}% strobe ${100 * strobe / maxOf(1, lit)}% dark ${100 * dark / n}% gates $gate wall $worst/s coloured $coloured quiet $quietStrobe $quietLight apart $apart")
            assertEquals("no strobe without music", 0, quietStrobe); assertTrue("dark without music $quietLight", quietLight < 0.05f)
            assertEquals("the strobe of the heads is too slow", 0, strobe); if (guest) { assertTrue("$persec for guests", persec < 3f); assertTrue("$worst for guests", worst in 1..3) }
            else { assertTrue("heads $persec/s", persec in 4f..12f); assertTrue("full $full of $lit", full > lit * 95 / 100); assertTrue("dark $dark of $n", dark in n / 4..n * 7 / 10); assertEquals(0, coloured); assertEquals(setOf(0, 1), apart); assertTrue("$worst flashes a second", worst in 11..19) }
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

    /**
     * As at GeoVila, walls and ceiling: in a chorus the figures go at double tempo, turning on the beat, quicker with the
     * slider and not at all when it is low; the new pictures are full and dark in turn, and strike standing.
     */
    @Test fun theStrongPartsAreAtDoubleTempo() {
        val cfg = floor(HeadReach.WALLS); val p = cfg.profile(cfg.fixtures[0].profileId)!!
        fun way(look: String, hs: Float, energy: Float, each: (ShowEngine, EngineFrame, Float, Float) -> Unit = { _, _, _, _ -> }): Float {
            val e = ShowEngine(cfg); var last: Pair<Float, Float>? = null; var sum = 0f; var n = 0
            repeat(60 * 70) { i -> val b = i * 128 / 3600; val ph = (i * 128 % 3600) / 3600f; val hit = kotlin.math.exp(-ph * 5f)
                val f = e.step(1f / 60f, AudioFeatures(t = i / 60f, level = energy, bass = energy * (0.4f + 0.6f * hit), sub = hit * energy, mid = 0.5f, high = 0.4f, onset = hit, bpm = 128f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = energy, energyLong = 0.7f, silent = false), ShowState(mode = Mode.PARTY, partyStyle = "ai", headFx = look, headsSpeed = hs))
                val now = FixtureDmx.angles(cfg.fixtures[0], p, f.heads[0].px, f.heads[0].py)
                last?.let { val d = kotlin.math.hypot(now.first - it.first, now.second - it.second); if (i > 900) { sum += d; n++; each(e, f, ph, d * 60f) } }; last = now }
            return sum / n * 60f
        }
        val out = StringBuilder()
        for (look in listOf("sweep", "spin", "circle", "cross", "eight")) { val slow = way(look, 0.1f, 0.88f); val mid = way(look, 0.5f, 0.88f); val fast = way(look, 1f, 0.88f); val calm = way(look, 0.5f, 0.3f)
            out.append("$look low $slow mid $mid high $fast calm $calm; "); assertTrue("$out", mid > 1.6f * slow && fast >= mid * 0.98f && calm < 0.5f * mid) }
        println("BREATHE double $out")
        val top = HashMap<Int, Float>(); val low = HashMap<Int, Float>(); var stands = 0; var hits = 0; var bright = 0; val travel = ArrayList<Float>()
        way("show", 0.5f, 0.88f) { e, f, ph, speed -> val s = e.mh.stage; if (s != null && s.pos in 0.6f..7.4f) { val d = f.heads[0].dimmer; top.merge(s.picture, d, ::maxOf); low.merge(s.picture, d, ::minOf)
            if (s.picture == MovingHeadShow.SNAP && ph in 0.12f..0.35f) { hits++; if (speed < 60f && d > 0.6f) stands++ }; if (s.picture == MovingHeadShow.BALLYHOO) { travel += speed; if (d > 0.6f) bright++ } } }
        println("BREATHE pictures top $top low $low strikes standing $stands of $hits wild ${travel.average()} deg/s bright $bright of ${travel.size}")
        for (pic in listOf(MovingHeadShow.SNAP, MovingHeadShow.FLYOUT, MovingHeadShow.PINGPONG)) assertTrue("$pic $top $low", top[pic]!! > 0.85f && low[pic]!! < 0.05f)
        assertTrue("$bright of ${travel.size}", bright > travel.size * 8 / 10)          // dark only while a wheel turns; assertTrue("$stands of $hits", stands > hits * 7 / 10); assertTrue("${travel.average()}", travel.average() > 130)
    }

    /** Levels Color: the beam and the ring wear the colour of the panels, white strikes in between, and no wheel is seen turning. */
    @Test fun levelsColorWearsTheColourOfThePanels() {
        val base = installedConfig().let { it.copy(ledNode = it.ledNode.copy(fps = 60)) }; val names = listOf(0xFF2010, 0xFF8010, 0xFFE020, 0x20FF30, 0x30E0FF, 0x2040FF, 0x8030FF, 0xFF30C0, 0xFF70A0)
        val cfg = base.copy(fixtureProfiles = base.fixtureProfiles.map { p -> if (p.id != SOLO) p else p.copy(colors = p.colors.mapIndexed { i, s -> if (i == 0) s else s.copy(name = "c$i", rgb = names[i - 1]) }) }); val p = cfg.profile(SOLO)!!
        for (named in listOf(true, false)) for (bpm in listOf(126f, 136f, 174f)) {
            val c = if (named) cfg else base; val e = ShowEngine(c); val st = Duos.byId("levelscolor")!!.apply(ShowState()); var white = 0; var colour = 0; var seen = 0; var turns = 0; var turned = 9f; var wheel = -1; var off = 0; var ringOff = 0; var ringColour = 0; val worn = HashSet<Int>()
            repeat(60 * 60) { i -> val b = (i / 60f * bpm / 60f).toInt(); val ph = i / 60f * bpm / 60f - b; val hit = kotlin.math.exp(-ph * 5f)
                val f = e.step(1f / 60f, AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.6f, silent = false), st); if (i < 360) return@repeat
                val w = f.dmx[7].toInt() and 255; if (wheel >= 0 && w != wheel) { turned = 0f; turns++ }; wheel = w; val lit = (f.dmx[5].toInt() and 255) > 0; if (lit && turned < 0.15f) seen++; turned += 1f / 60f
                if (lit) { val h = f.heads[0]; if (h.rgb == 0xFFFFFF) white++ else { colour++; worn += h.rgb }; if (h.ring != 0xFFFFFF) ringColour++
                    if (h.rgb != 0xFFFFFF && FixtureDmx.nearest(p.rings, h.ring, 1) != FixtureDmx.nearest(p.rings, FixtureDmx.fullBright(h.rgb), 1)) ringOff++
                    // the panels in the same moment: the hue of their light, as the wheel would show it
                    var r = 0f; var g = 0f; var bl = 0f; for (k in f.preview.d.indices step 3) { r += f.preview.d[k]; g += f.preview.d[k + 1]; bl += f.preview.d[k + 2] }; val top = maxOf(r, g, bl)
                    if (h.rgb != 0xFFFFFF && top > 30f) { val x = floatArrayOf((h.rgb shr 16 and 255) / 255f, (h.rgb shr 8 and 255) / 255f, (h.rgb and 255) / 255f); val y = floatArrayOf(r / top, g / top, bl / top); if ((0..2).maxOf { kotlin.math.abs(x[it] - y[it]) } > 0.75f) off++ } } }
            println("BREATHE maxcolour named=$named $bpm white $white colour $colour worn ${worn.map { it.toString(16) }} turns $turns seen $seen off $off ring other $ringOff ring coloured $ringColour")
            assertEquals("a wheel seen turning", 0, seen)
            if (named) { assertTrue("$colour in colour, $white white", colour > white && white > colour / 6); assertTrue("$worn", worn.size >= 2); assertEquals(0, ringOff); assertTrue("$off of $colour unlike the panels", off < colour / 5); assertTrue("$turns turns a minute", turns in 6..40) }
            else { assertEquals(0, colour); assertTrue("the ring brings the colour", ringColour > white / 2) }
        }
    }

    /**
     * What the first film from GeoVila showed: without haze an open beam is a dot, the wheels were seen turning, the ring lit
     * the wall without a pause and the heads stood for seconds.  Now: patterns, dark wheels, a ring that strikes, no standing.
     */
    @Test fun whatTheFilmShowed() {
        val base = floor(HeadReach.WALLS); val names = listOf(0xFF2010, 0xFF8010, 0xFFE020, 0x20FF30, 0x30E0FF, 0x2040FF, 0x8030FF, 0xFF30C0, 0xFF70A0)
        val cfg = base.copy(fixtureProfiles = base.fixtureProfiles.map { p -> if (p.id != SOLO) p else p.copy(colors = p.colors.mapIndexed { i, s -> if (i == 0) s else s.copy(name = "c$i", rgb = names[i - 1]) }) }); val p = cfg.profile(SOLO)!!
        for (id in listOf("stage", "bass", "laser", "disco", "eq")) for (bpm in listOf(93f, 126f)) {
            val e = ShowEngine(cfg); val st = Duos.byId(id)!!.apply(ShowState()); var lit = 0; var open = 0; var ring = 0; var n = 0; var strikes = 0; var was = false; var other = 0; var still = 0; var longest = 0; var last: Pair<Float, Float>? = null; val wheel = IntArray(3) { -1 }; var turned = 9f; var seen = 0; var turns = 0
            repeat(60 * 60) { i -> val b = (i / 60f * bpm / 60f).toInt(); val ph = i / 60f * bpm / 60f - b; val hit = kotlin.math.exp(-ph * 5f)
                val f = e.step(1f / 60f, AudioFeatures(t = i / 60f, level = 0.8f, bass = 0.4f + 0.5f * hit, sub = hit, mid = 0.5f, high = 0.4f, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = 0.85f, energyLong = 0.7f, silent = false), st)
                val h = f.heads[0]; val now = FixtureDmx.angles(cfg.fixtures[0], p, h.px, h.py); if (i < 600) { last = now; return@repeat }
                n++; val dmx = f.dmx[5].toInt() and 255; if (dmx > 20) { lit++; if (h.gobo == 0 || h.prism == 0) open++ }
                for ((k, ch) in listOf(7, 8, 9).withIndex()) { val v = f.dmx[ch].toInt() and 255; if (wheel[k] >= 0 && v != wheel[k]) { turned = 0f; turns++ }; wheel[k] = v }
                if (turned < 0.12f && dmx > 5) seen++; turned += 1f / 60f
                val r = h.ring != 0; if (r) { ring++; if (!was) strikes++; if (h.rgb != 0xFFFFFF && FixtureDmx.nearest(p.rings, h.ring, 1) != FixtureDmx.nearest(p.rings, FixtureDmx.fullBright(h.rgb), 1)) other++ }; was = r
                last?.let { if (kotlin.math.hypot(now.first - it.first, now.second - it.second) < 0.1f) { still++; longest = maxOf(longest, still) } else still = 0 }; last = now }
            println("BREATHE film $id $bpm lit ${100 * lit / n}% open ${100 * open / lit}% ring ${100 * ring / n}% strikes ${strikes * 60f / n}/s other $other seen $seen of $turns turns still ${longest / 60f}s")
            assertTrue("$id open $open of $lit", open < lit / 10); assertEquals("$id wheels seen", 0, seen); assertTrue("$id ring $ring of $n", ring in n / 6..n * 7 / 10); assertTrue("$id strikes $strikes", strikes * 60f / n in 0.8f..3.2f)
            assertEquals("$id colour of the ring", 0, other); assertTrue("$id stands ${longest / 60f}", longest < 75)
            var f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st); repeat(600) { f = e.step(1f / 60f, AudioFeatures(silent = true, silenceS = 9f), st) }; assertTrue("$id ring in silence", f.heads.all { it.ring == 0 })
        }
    }

    /** Heads at the old limits of the show get the new ones once, one set by hand stays; nothing else is touched. */
    @Test fun theHeadsGetQuickerOnce() {
        val old = floor(HeadReach.WALLS).let { c -> c.copy(version = 9, fixtures = c.fixtures.mapIndexed { i, f -> if (i == 0) f.copy(maxPanSpeed = 220f, maxTiltSpeed = 180f) else f.copy(maxPanSpeed = 90f, maxTiltSpeed = 180f) }) }
        val n = sanitize(old); assertEquals(HEAD_PAN_SPEED, n.fixtures[0].maxPanSpeed); assertEquals(HEAD_TILT_SPEED, n.fixtures[0].maxTiltSpeed); assertEquals(old.fixtures[1], n.fixtures[1]); assertEquals(old.fixtures[0].copy(maxPanSpeed = HEAD_PAN_SPEED, maxTiltSpeed = HEAD_TILT_SPEED), n.fixtures[0])
        assertEquals(220f, sanitize(old.copy(version = 10)).fixtures[0].maxPanSpeed)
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
            if (look == "show") { assertTrue("$stands of $beatsN", stands > beatsN / 5); assertTrue("lit $lit of $n", lit > n * 6 / 10); assertTrue("floor $down", down > n / 4); assertTrue("$places", places.size >= 20); assertTrue("$fast", fast <= 321f); assertTrue("faster than before ${way[look]}", way.getValue(look) > 95f) }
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
        assertTrue("$with", with.containsAll(listOf(MovingHeadShow.RIVER, MovingHeadShow.HOMEWARD, MovingHeadShow.PLACES))); assertTrue("$without", without.none { it in MovingHeadShow.RIVER..MovingHeadShow.PLACES })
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
