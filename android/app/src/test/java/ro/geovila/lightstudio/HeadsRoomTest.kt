package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.FixtureCfg
import ro.geovila.lightstudio.core.LENS_TO_CEILING
import ro.geovila.lightstudio.core.shorter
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
import ro.geovila.lightstudio.core.AudioAnalyzer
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

/** More of [HeadsShowTest], side by side with it: the map of the room, and that nobody in it gets the light into the eyes. */
class HeadsRoomTest {
    private fun measured(c: AppConfig = AppConfig()) = measureTilt(c, SOLO, 270f).copy(guardDance = false)
    private fun installedConfig() = measured(asInstalled())
    private fun floor(r: HeadReach) = reachHeads(measured(), r)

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
                listOf(RoomPlace.CEILING to 0f, RoomPlace.PANEL to 0.3f, RoomPlace.TABLE to -0.4f, RoomPlace.DOOR to 0.7f).fold(b.copy(wholeCeiling = false)) { q, (pl, x) -> FixtureDmx.angles(free, p, x * f.side, -far).let { (pan, tilt) -> q.learnAt(pl, p, pan, tilt) } } })
            if (range == 180f) assertTrue(roomReady(cfg))
            cfg.fixtures.forEachIndexed { i, f -> val s = f.spot(RoomPlace.BACK)!!; assertEquals(0f, s.x, 0.01f); assertTrue(s.y > 0f); assertTrue(f.panCenterDeg in 179.9f..360.1f)
                val (pan, tilt) = FixtureDmx.angles(f, p, s.x, s.y); val d = kotlin.math.abs(pan - shown[i].first) % 360f
                assertTrue("$pan $tilt ${shown[i]}", (d < 0.1f || d > 359.9f) && kotlin.math.abs(tilt - shown[i].second) < 0.1f || kotlin.math.abs(d - 180f) < 0.1f) }
            val back = Math.toRadians((shown[0].first + (if (shown[0].second < range / 2f) 180f else 0f)).toDouble())
            listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(headFx = "show"), ShowState(headFx = "spin"), ShowState(headFx = "sweep"), Duos.byId("wave")!!.apply(ShowState()), Duos.byId("room")!!.apply(ShowState()), Duos.byId(Duos.SYNC)!!.apply(ShowState())).parallelStream().forEach { st ->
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

    /** The ceiling was shown as far as the door: the light goes there, a little softer, and still never as low as the eyes at a distance. */
    @Test fun theLightReachesTheDoor() {
        val base = measureTilt(asInstalled(), SOLO, 192f).copy(guardDance = true); val p = base.profile(base.fixtures[0].profileId)!!
        fun geo(whole: Boolean, short: Float) = base.copy(fixtures = base.fixtures.map { f -> val b = f.learnAt(RoomPlace.BACK, p, 270f, 141f); val s = if (b.invertTilt) 1f else -1f
            listOf(Triple(RoomPlace.CEILING, 10f, 30f), Triple(RoomPlace.PANEL, 25f, 25f), Triple(RoomPlace.TABLE, 45f, 50f), Triple(RoomPlace.DOOR, -35f, 68f)).fold(b) { q, (pl, turn, lean) -> q.learnAt(pl, p, q.panCenterDeg + turn * f.side, q.tiltCenterDeg + s * lean) }.copy(wholeCeiling = whole, ceilingShort = short) })
        val song = ReplayLab.club(); val x = FloatArray((70 * 44100)) { song.at(it / 44100.0) }
        val got = listOf(false to 0f, true to 0f, true to 1f).flatMap { w -> listOf(ReplayLab.state(ReplayLab.lively), ReplayLab.state(ReplayLab.lively).copy(syncMax = true), Duos.byId("levelsmax")!!.apply(ShowState()), ShowState(mode = Mode.PARTY, headFx = "show")).map { w to it } }.parallelStream().map { (w, st) ->
            val (whole, short) = w; val cfg = geo(whole, short); assertTrue(roomReady(cfg)); val e = ShowEngine(cfg, 6); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); val far = FloatArray(2); val most = FloatArray(2); val bright = FloatArray(2); val guards = List(2) { ReplayLab.Flash(0.2f) }; var lit = 0; var out = 0
            for (i in 0 until x.size / 735) { x.copyInto(buf, 0, i * 735, (i + 1) * 735); val f = e.step(1f / 60f, an.process(buf), st); if (i < 1500) continue
                for (h in 0..1) { val fx = cfg.fixtures[h]; val (pan, tilt) = FixtureDmx.angles(fx, p, f.heads[h].px, f.heads[h].py); val lean = tilt - fx.tiltCenterDeg; val a = kotlin.math.abs(lean); val v = f.heads[h].dimmer; guards[h].see(i / 60f, v); if (v < 0.02f) continue
                    lit++; most[h] = maxOf(most[h], a); if (a > ro.geovila.lightstudio.core.shyLimit(fx, pan, lean) + 1f) { out++; if (a > ro.geovila.lightstudio.core.shyLimit(fx, pan, lean) + 20f) bright[h] = maxOf(bright[h], v) }
                    val door = fx.room.first { it.place == "DOOR" }; val d = ((pan + (if (lean < 0f) 180f else 0f) - door.pan - (if (door.tilt < fx.tiltCenterDeg) 180f else 0f)) % 360f + 540f) % 360f - 180f
                    if (kotlin.math.abs(d) < 15f) far[h] = maxOf(far[h], a) } }
            println("BREATHE door whole=$whole shorter by $short m ${st.duo}${st.headFx} max ${st.syncMax}: towards the door ${far.toList()} most ${most.toList()} beyond the old limit ${100 * out / maxOf(1, lit)}% there at most ${bright.toList()} flashes ${guards.map { it.most() }}")
            if (st.duo == Duos.SYNC2 && !st.syncMax) assertTrue("no more flashes than elsewhere: ${guards.map { it.most() }}", guards.all { it.most() <= 3 })
            w to listOf(far.min(), most.max(), bright.max(), far.max()) }.toList()
        // a metre earlier on the ceiling (two metres and a tenth over the lens), wherever that leaves more than the old limit
        fun metres(lean: Float) = LENS_TO_CEILING * kotlin.math.tan(Math.toRadians(lean.toDouble())).toFloat()
        assertEquals(1f, metres(62f) - metres(shorter(62f, 1f)), 0.01f); assertEquals(0f, shorter(20f, 1f), 0f); assertEquals(1f, FixtureCfg("x", SOLO).ceilingShort, 0f)
        for ((w, v) in got) if (w.second > 0f) { assertTrue("a metre before the door: $v", v[0] > 38f && v[3] <= shorter(60f, 1f) + 1.5f); assertTrue("softer: $v", v[2] <= 0.62f) }
            else if (w.first) { assertTrue("as far as the door: $v", v[0] > 46f && v[3] > 50f); assertTrue("never at the eyes: $v", v[1] <= 62.1f); assertTrue("softer: $v", v[2] <= 0.62f) } else assertTrue("near the head: $v", v[0] < 36f && v[2] == 0f)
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
