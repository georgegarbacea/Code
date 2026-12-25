package ro.geovila.lightstudio

import kotlin.math.max
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

/** Software tests (no hardware): mapping, Art-Net packets, audio analysis, effects, moving heads, safety. */
class CoreTest {
    /** The installation with the made-up simulation head in place of the real ones (whose DMX table is not known yet). */
    private fun simCfg(node: Boolean = true): AppConfig { val c = AppConfig()
        return c.copy(dmxNode = c.dmxNode.copy(enabled = node, ip = "192.168.68.120"), fixtures = c.fixtures.map { it.copy(profileId = SIM_HEAD_ID) }) }

    private fun analyse(seconds: Float, from: Float = 0f): AudioAnalyzer {
        val an = AudioAnalyzer(44100, 512)
        val syn = DemoSynth(44100)
        val buf = FloatArray(512)
        if (from > 0f) repeat((from * 44100 / 512).toInt()) { syn.render(buf) }
        repeat((seconds * 44100 / 512).toInt()) { syn.render(buf); an.process(buf) }
        return an
    }

    @Test fun defaultMappingMatchesTheWindowsApp() {
        val cfg = AppConfig()
        val m = Mapper(cfg)
        assertEquals(listOf(84, 84, 84, 84), m.portLen.toList())
        // 28 px per profile fit one universe, but the SP801E needs every universe of the port (Uni Count 2)
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5, 6), listOf(7, 8)), m.portUniverses.map { it.toList() })
        assertEquals(8, m.universes.size)
        assertTrue(m.problems().isEmpty())
    }

    @Test fun zigZagDirectionIsCompensated() {
        val cfg = AppConfig()
        val m = Mapper(cfg)
        val f = Frame(cfg.rows)
        f.set(1, cfg.rows - 1, 1f, 0f, 0f)        // TOP pixel of profile 2 (wired top → bottom)
        var out = m.map(f, 1f)
        val (u, ch) = m.address(0, 28)             // first DATA pixel of profile 2
        assertEquals(1, u)
        assertTrue((out[0][ch].toInt() and 0xFF) > 0)
        f.clear(); f.set(2, 0, 0f, 1f, 0f)         // BOTTOM pixel of profile 3: first in the chain of port 1, wired bottom → top
        out = m.map(f, 1f)
        assertTrue((out[0][1].toInt() and 0xFF) > 0)
        assertEquals(0, out[0][0].toInt())
    }

    @Test fun colourOrderAndPowerLimit() {
        var cfg = AppConfig()
        cfg = cfg.copy(ports = cfg.ports.mapIndexed { i, p -> if (i == 0) p.copy(colorOrder = "GRB") else p })
        val f = Frame(cfg.rows); f.set(2, 0, 1f, 0f, 0f)      // profile 3 = first pixel of port 1
        val out = Mapper(cfg).map(f, 1f)
        assertEquals(0, out[0][0].toInt()); assertTrue((out[0][1].toInt() and 0xFF) > 0)
        val lim = AppConfig().let { it.copy(safety = it.safety.copy(powerLimitW = 60f)) }
        val m = Mapper(lim); val full = Frame(lim.rows); full.d.fill(1f)
        m.map(full, 1f)
        assertTrue(m.lastPowerW <= 60.5f && m.lastScale < 1f)
    }

    /** The smoked cover over the strips: weak light is lifted, blue held back, black, hue, the ceiling and the power limit stay. */
    @Test fun theCoverIsCompensated() {
        fun cfg(light: Float, blue: Float) = AppConfig().let { it.copy(safety = it.safety.copy(coverLight = light, coverBlue = blue, fineLight = false)) }
        fun one(c: AppConfig, v: Float, r: Float = 1f, g: Float = 1f, b: Float = 1f, level: Float = 1f): List<Int> { val f = Frame(c.rows); for (i in f.d.indices step 3) { f.d[i] = v * r; f.d[i + 1] = v * g; f.d[i + 2] = v * b }; return Mapper(c).map(f, level)[0].take(3).map { it.toInt() and 0xFF } }
        val none = cfg(0f, 0f); val on = AppConfig().let { it.copy(safety = it.safety.copy(fineLight = false)) }
        assertEquals(listOf(0, 0, 0), one(on, 0f)); assertEquals(listOf(0, 0, 0), one(on, 1f, level = 0f))
        assertTrue("weak light is lifted", one(on, 0.3f)[0] > one(none, 0.3f)[0] * 1.6f); assertEquals("the ceiling stays", one(none, 1f)[0].toFloat(), one(on, 1f)[0].toFloat(), 1f)
        val w = one(on, 0.6f); assertTrue("white leaves warmer: $w", w[0] > w[1] && w[1] > w[2] && w[2] > w[0] * 0.6f)
        assertEquals("only the light", 1, one(cfg(1f, 0f), 0.5f).toSet().size)
        val a = one(none, 0.7f, g = 0.5f, b = 0f); val c = one(cfg(1f, 0f), 0.7f, g = 0.5f, b = 0f); assertEquals("the hue stays", a[1] / a[0].toFloat(), c[1] / c[0].toFloat(), 0.02f)
        var last = -1; for (k in 0..100) { val x = one(on, k / 100f)[0]; assertTrue("a rising light never falls", x >= last); last = x }
        val lim = cfg(1f, 1f).let { it.copy(safety = it.safety.copy(powerLimitW = 60f)) }; val m = Mapper(lim); m.map(Frame(lim.rows).also { it.d.fill(0.6f) }, 1f); assertTrue(m.lastPowerW <= 60.5f && m.lastScale < 1f)
        val t = Mapper(on).test(TestPattern.Cover)[0].map { it.toInt() and 0xFF }.take(84 * 3); assertTrue(t.max() in 100..220 && t.min() in 5..60)
        assertEquals(AppConfig(), configFromJson(AppConfig().toJson().lines().filter { "cover" !in it }.joinToString("\n")))          // a phone that updates gets the correction
    }

    @Test fun artNetPacketsOnTheWire() {
        val pkt = ArtNet.dmx(0x0102, ByteArray(10) { it.toByte() }, 7)
        assertEquals("Art-Net", String(pkt, 0, 7)); assertEquals(0x50, pkt[9].toInt()); assertEquals(14, pkt[11].toInt())
        assertEquals(7, pkt[12].toInt()); assertEquals(2, pkt[14].toInt()); assertEquals(1, pkt[15].toInt()); assertEquals(10, pkt[17].toInt())
        assertEquals(ArtNet.OP_POLL, ArtNet.opcode(ArtNet.poll()))
        // loopback: what the app sends is what a node receives
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { rx ->
            rx.soTimeout = 2000
            DatagramSocket().use { tx -> val p = ArtNet.dmx(5, ByteArray(512) { 9 }, 1); tx.send(DatagramPacket(p, p.size, InetAddress.getLoopbackAddress(), rx.localPort)) }
            val buf = ByteArray(600); val dp = DatagramPacket(buf, buf.size); rx.receive(dp)
            assertEquals(530, dp.length); assertEquals(ArtNet.OP_DMX, ArtNet.opcode(buf, dp.length)); assertEquals(9, buf[18].toInt())
        }
    }

    @Test fun sp801eReplyGroupsAreMerged() {
        fun reply(unis: List<Int>): ArtNet.Node {
            val p = ByteArray(239); "Art-Net".toByteArray().copyInto(p); p[9] = 0x21
            byteArrayOf(192.toByte(), 168.toByte(), 68, 103).copyInto(p, 10); "SP801E_109D94".toByteArray().copyInto(p, 26)
            p[173] = 4; unis.forEachIndexed { i, u -> p[190 + i] = u.toByte() }; p[211] = 1
            return ArtNet.parseReply(p, p.size, "192.168.68.103", 0L)!!
        }
        val a = reply(listOf(1, 2, 3, 4)); val b = reply(listOf(5, 6, 7, 8))
        assertTrue(a.looksLikeSp801e); assertTrue(a.key != b.key)
        assertNull(ArtNet.layout(listOf(b), "192.168.68.103")?.takeIf { it.first == 1 })
        assertEquals(1 to 2, ArtNet.layout(listOf(a, b), "192.168.68.103"))
    }

    @Test fun replyIsTakenFromWhereItCameFrom() {
        val p = ByteArray(239); "Art-Net".toByteArray().copyInto(p); p[9] = 0x21
        byteArrayOf(192.toByte(), 168.toByte(), 68, 103).copyInto(p, 10); "SP801E_109D94".toByteArray().copyInto(p, 26)
        "#0001 [0042] Power On Tests successful".toByteArray().copyInto(p, 108)
        p[173] = 4; p[182] = 0x80.toByte(); p[190] = 1
        val n = ArtNet.parseReply(p, p.size, "192.168.68.102", 0L)!!
        assertEquals("192.168.68.102", n.ip); assertEquals("192.168.68.103", n.reportedIp)
        assertTrue(n.outputting); assertEquals("#0001 [0042] Power On Tests successful", n.report)
        assertEquals("", ArtNet.parseReply(p, p.size, "192.168.68.103", 0L)!!.reportedIp)
        assertEquals(ArtNet.OP_SYNC, ArtNet.opcode(ArtNet.sync()))
    }

    @Test fun tempoBeatsDropAndSilenceOnTheDemoTrack() {
        val an = analyse(60f)
        val f = an.features
        assertTrue("bpm ${f.bpm}", abs(f.bpm - 124f) < 2.5f)
        assertTrue("beats ${f.beatCount}", f.beatCount > 90)
        assertTrue("drops ${f.dropCount}", f.dropCount >= 1)
        val quiet = AudioAnalyzer(44100, 512); repeat(200) { quiet.process(FloatArray(512)) }
        assertTrue(quiet.features.silent)
    }

    /** Quiet music (around -55 dBFS, e.g. the phone at low volume) must drive the show like loud music. */
    @Test fun quietMusicFromThePhoneMicrophoneIsHeard() {
        val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }   // the phone's own sound: no room to learn
        val syn = DemoSynth(44100); val buf = FloatArray(512)
        var heard = 0; var n = 0; var peakDb = -200f; var level = 0f; var bass = 0f
        repeat((40f * 44100 / 512).toInt()) {
            syn.render(buf); for (i in buf.indices) buf[i] *= 0.01f
            val f = an.process(buf); n++; if (!f.silent) heard++; peakDb = maxOf(peakDb, f.rmsDb); level += f.level; bass += f.bass
        }
        val f = an.features
        assertTrue("peak $peakDb dBFS", peakDb < -45f)                    // really a quiet signal …
        assertTrue("heard $heard of $n", heard > n * 0.95f)             // … and still music, not silence
        assertTrue("bpm ${f.bpm}", abs(f.bpm - 124f) < 2.5f)
        assertTrue("beats ${f.beatCount}", f.beatCount > 70)
        assertTrue("level ${level / n}", level / n > 0.25f)              // the automatic gain brings it up to a full show
        assertTrue("bass ${bass / n}", bass / n > 0.25f)
        // when the music stops the room is silent again within a couple of seconds
        repeat((3f * 44100 / 512).toInt()) { an.process(FloatArray(512) { 1e-5f }) }
        assertTrue(an.features.silent)
        // a config saved by the first versions carried the old threshold; it is moved to the new one
        assertEquals(-64f, sanitize(AppConfig(noiseGateDb = -52f, version = 1)).noiseGateDb)
        assertEquals(-45f, sanitize(AppConfig(noiseGateDb = -45f, version = 1)).noiseGateDb)
    }

    @Test fun everyEffectRendersFiniteFrames() {
        assertTrue(Effects.music.size >= 28)
        assertTrue("effects ${Effects.ALL.size}", Effects.ALL.size >= 60)
        assertEquals(Effects.ALL.size, Effects.ALL.map { it.id }.toSet().size)                     // ids are unique
        assertTrue(Effects.ALL.count { it.category == "winamp" } >= 5)
        val palettes = Palette.ALL.map { it.id }.toSet()
        for (info in Effects.ALL) assertTrue("palette of ${info.id}", info.palette in palettes)
        for (style in Party.STYLES) for ((sec, pool) in style.pools) for (id in pool) assertEquals("$id in ${style.id}/$sec", id, Effects.info(id).id)
        for (rows in listOf(28, 84)) {
            val g = Geometry(rows)
            for (info in Effects.ALL) {
                val e = info.make(g); val c = Ctx(g, pal = Palette.byId(info.palette), strobeOk = true)
                var lit = 0f
                for (i in 0 until 90) {
                    c.a = AudioFeatures(level = 0.6f, bass = 0.7f, mid = 0.5f, high = 0.4f, bands = FloatArray(NUM_BANDS) { 0.5f }, bpm = 124f,
                        beatPhase = (i % 15) / 15f, energy = 0.6f, energyLong = 0.5f, silent = false, beatCount = i / 15)
                    c.beat = i % 15 == 0; c.kick = c.beat; c.drop = i == 10
                    val f = e.frame(c)
                    assertEquals(NUM_PROFILES * rows * 3, f.d.size)
                    for (v in f.d) { assertTrue("${info.id} not finite", v.isFinite()); lit += v }
                }
                assertTrue("${info.id} stays dark at $rows rows", lit > 0f)
            }
        }
    }

    @Test fun partyShowRunsLedsAndHeadsTogether() {
        val cfg = simCfg()
        val eng = ShowEngine(cfg); val an = AudioAnalyzer(44100, 512); val syn = DemoSynth(44100); val buf = FloatArray(1470)
        val st = ShowState(mode = Mode.PARTY)
        val effects = HashSet<String>(); val programs = HashSet<MhProgram>(); val sections = HashSet<String>()
        var standby = false; var headMoved = false; var maxDim = 0
        val fx = cfg.fixtures[0]; val p = cfg.profile(fx.profileId)!!
        repeat(30 * 146) {
            syn.render(buf); an.process(buf)
            val fr = eng.step(1f / 30f, an.features, st)
            effects += fr.effectName; programs += fr.program; sections += fr.section; standby = standby || fr.standby
            val dmx = fr.dmx
            if (abs(fr.heads[0].px) > 0.3f) headMoved = true
            maxDim = maxOf(maxDim, dmx[fx.address - 1 + p.dimmer - 1].toInt() and 0xFF)
            assertEquals(8, fr.universes.size)
        }
        assertTrue("effects $effects", effects.size >= 6)
        assertTrue("programs $programs", programs.size >= 3)
        assertTrue("sections $sections", "drop" in sections)
        assertTrue(standby); assertTrue(headMoved)
        assertTrue("dimmer capped by maxDimmer: $maxDim", maxDim in 1..(0.8f * 255 + 1).toInt())
    }

    @Test fun scenesRunWithoutAnyMusic() {
        var cfg = AppConfig(); cfg = cfg.copy(dmxNode = cfg.dmxNode.copy(enabled = true, ip = "192.168.68.120"))
        val palettes = Palette.ALL.map { it.id }.toSet() + "auto"
        assertTrue(Scenes.ALL.size >= 20)
        assertTrue(Scenes.rotation.size >= 10)
        val silence = AudioFeatures()                         // the microphone is never opened in Lounge
        for (sc in Scenes.ALL) {
            assertEquals("effect of scene ${sc.id}", sc.effect, Effects.info(sc.effect).id)
            assertTrue("palette of scene ${sc.id}", sc.palette in palettes)
            val eng = ShowEngine(cfg); val st = ShowState(mode = Mode.LOUNGE, loungeScene = sc.id)
            var lit = 0f; var name = ""
            repeat(30 * 8) { val fr = eng.step(1f / 30f, silence, st); for (v in fr.preview.d) lit += v; name = fr.effectName; assertFalse(fr.standby) }
            assertTrue("scene ${sc.id} stays dark", lit > 50f)
            assertTrue(name.endsWith(sc.name))
        }
        // every mode listens to the room unless "no music" is on
        for (m in Mode.values()) { assertTrue(ShowState(mode = m).needsMusic); assertFalse(ShowState(mode = m, noMusic = true).needsMusic) }
        // automatic rotation walks through several scenes
        val eng = ShowEngine(cfg); val names = HashSet<String>()
        repeat(10 * 400) { names += eng.step(0.1f, silence, ShowState(mode = Mode.LOUNGE)).effectName }
        assertTrue("rotation $names", names.size >= 3)
    }

    /** One phone at a time: the most recent START wins, and both phones agree on who that is. */
    @Test fun theLatestStartDrivesTheLights() {
        val msg = Presence.encode("abc123", "Galaxy | S23", 1_700_000_000_123L, true)
        val p = Presence.decode(msg, msg.size, 42L)!!
        assertEquals("abc123", p.id); assertEquals("Galaxy   S23", p.name); assertEquals(1_700_000_000_123L, p.startedAt); assertTrue(p.live); assertEquals(42L, p.seenAt)
        assertEquals(null, Presence.decode("ArtNet\u0000junk".toByteArray(), 11, 0L))       // Art-Net and other traffic is ignored
        val a = 1000L; val b = 2000L
        assertTrue(Presence.yields(a, "x", b, "y")); assertFalse(Presence.yields(b, "y", a, "x"))    // exactly one gives way
        assertTrue(Presence.yields(a, "x", a, "y") != Presence.yields(a, "y", a, "x"))              // even on a tie
    }

    /** The room's own noise (fan, fireplace, people) is learned and never passes for music. */
    @Test fun roomNoiseIsLearnedAndIgnored() {
        val syn = DemoSynth(44100); val buf = FloatArray(512); val rnd = java.util.Random(7)
        fun noise() { for (i in buf.indices) buf[i] = (rnd.nextGaussian() * 0.0018).toFloat() }          // ≈ -55 dBFS of steady noise
        fun musicOverNoise(g: Float) { syn.render(buf); for (i in buf.indices) buf[i] = buf[i] * g + (rnd.nextGaussian() * 0.0018).toFloat() }
        fun run(an: AudioAnalyzer, s: Float, src: () -> Unit): Float { var heard = 0; val n = (s * 44100 / 512).toInt()
            repeat(n) { src(); if (!an.process(buf).silent) heard++ }; return heard.toFloat() / n }
        // first start ever, in a noisy room (the fixed -64 dB threshold alone would call this noise music)
        val an = AudioAnalyzer(44100, 512)
        run(an, 4f, ::noise)
        assertTrue("ambient ${an.ambientDb}", an.ambientDb in -60f..-50f)
        assertTrue("noise must be silence", run(an, 20f, ::noise) < 0.02f)
        assertTrue(an.features.silent)
        // music 20 dB above the room is heard, and the room is quiet again within 2 s after it stops
        assertTrue("music heard", run(an, 30f) { musicOverNoise(0.3f) } > 0.9f)
        run(an, 2f, ::noise); assertTrue(an.features.silent)
        // long music does not teach the analyser that music is "noise"
        run(an, 240f) { musicOverNoise(0.3f) }
        assertTrue("ambient after 4 min of music ${an.ambientDb}", an.ambientDb < -50f)
        assertTrue("still heard", run(an, 10f) { musicOverNoise(0.3f) } > 0.9f)
        // the room gets noisier (a fan): "learn the silence" takes the new noise in 3 s
        fun fan() { for (i in buf.indices) buf[i] = (rnd.nextGaussian() * 0.006).toFloat() }           // ≈ -44 dBFS
        an.learnSilence(); run(an, 3.2f, ::fan)
        assertTrue("ambient with fan ${an.ambientDb}", an.ambientDb in -47f..-40f)
        assertTrue("fan must be silence", run(an, 10f, ::fan) < 0.02f)
        // a saved room level: music that is already playing at START is heard at once
        val an2 = AudioAnalyzer(44100, 512).also { it.ambientDb = -56f }
        val syn2 = DemoSynth(44100); repeat((16f * 44100 / 512).toInt()) { syn2.render(buf) }   // a fresh track, past its intro
        val h2 = run(an2, 10f) { syn2.render(buf); for (i in buf.indices) buf[i] = buf[i] * 0.3f + (rnd.nextGaussian() * 0.0018).toFloat() }
        assertTrue("heard $h2", h2 > 0.9f)
    }

    /** No sound, no movement: in the music modes a silent room freezes the wall and the moving heads. */
    @Test fun silenceHoldsTheWallAndTheHeadsStill() {
        var cfg = AppConfig(); cfg = cfg.copy(dmxNode = cfg.dmxNode.copy(enabled = true, ip = "192.168.68.120"))
        val quiet = AudioFeatures(silent = true, silenceS = 30f)
        fun music(i: Int) = AudioFeatures(t = i / 30f, level = 0.7f, bass = 0.4f + 0.5f * ((i % 15) / 15f), mid = 0.5f, high = 0.4f, bpm = 120f,
            beatPhase = (i % 15) / 15f, energy = 0.6f, energyLong = 0.5f, silent = false, beatCount = i / 15,
            bands = FloatArray(NUM_BANDS) { b -> 0.3f + 0.6f * (((i + b * 3) % 15) / 15f) })
        fun moves(eng: ShowEngine, st: ShowState, audio: (Int) -> AudioFeatures, from: Int): Pair<Float, Float> {
            var led = 0f; var head = 0f; var prev: EngineFrame? = null
            repeat(90) { k ->
                val fr = eng.step(1f / 30f, audio(from + k), st)
                prev?.let { p -> for (i in fr.preview.d.indices) led += abs(fr.preview.d[i] - p.preview.d[i])
                    for (h in fr.heads.indices) head += abs(fr.heads[h].px - p.heads[h].px) + abs(fr.heads[h].py - p.heads[h].py) }
                prev = fr
            }
            return led to head
        }
        for (st in listOf(ShowState(mode = Mode.PARTY), ShowState(mode = Mode.DJ, djEffect = "spectrum", djProgram = MhProgram.CIRCLE))) {
            val eng = ShowEngine(cfg)
            repeat(30 * 6) { eng.step(1f / 30f, music(it), st) }
            val (ledM, headM) = moves(eng, st, ::music, 180)
            assertTrue("${st.mode} wall follows the music ($ledM)", ledM > 50f); assertTrue("${st.mode} heads move ($headM)", headM > 0.5f)
            var last: EngineFrame? = null
            repeat(30 * 6) { last = eng.step(1f / 30f, quiet, st) }                 // the music stops
            val (ledQ, headQ) = moves(eng, st, { quiet }, 0)
            assertEquals("${st.mode} wall still", 0f, ledQ, 0.5f); assertEquals("${st.mode} heads still", 0f, headQ, 0.01f)
            var lit = 0f; for (v in last!!.preview.d) lit += v
            assertTrue("${st.mode} keeps a dim glow ($lit)", lit > 5f)               // still, but not a black room
            assertTrue(last!!.standby)
            val (ledB, headB) = moves(eng, st, ::music, 500)                         // … and comes back with the music
            assertTrue("${st.mode} wall wakes up ($ledB)", ledB > 50f); assertTrue("${st.mode} heads wake up ($headB)", headB > 0.3f)
        }
        // a scene chosen in DJ is not a music effect: it keeps running in a silent room
        val eng = ShowEngine(cfg); val scene = ShowState(mode = Mode.DJ, djEffect = Effects.ambient.first().id)
        repeat(30 * 6) { eng.step(1f / 30f, quiet, scene) }
        var lit = 0f; repeat(30) { for (v in eng.step(1f / 30f, quiet, scene).preview.d) lit += v }
        assertTrue("scene in DJ stays on ($lit)", lit > 50f)
    }

    @Test fun partyWithoutMusicRunsOnTheInnerTempo() {
        val cfg = simCfg()
        val eng = ShowEngine(cfg); val st = ShowState(mode = Mode.PARTY, noMusic = true, virtualBpm = 120f)
        val effects = HashSet<String>(); val styles = HashSet<String>(); val sections = HashSet<String>(); val programs = HashSet<MhProgram>()
        var lit = 0f; var maxDim = 0; var bpm = 0f
        val fx = cfg.fixtures[0]; val p = cfg.profile(fx.profileId)!!
        repeat(30 * 200) {
            val fr = eng.step(1f / 30f, AudioFeatures(), st)
            effects += fr.effectName; styles += fr.styleName; sections += fr.section; programs += fr.program; bpm = fr.audio.bpm
            assertFalse(fr.standby)
            for (v in fr.preview.d) lit += v
            maxDim = maxOf(maxDim, fr.dmx[fx.address - 1 + p.dimmer - 1].toInt() and 0xFF)
        }
        assertEquals(120f, bpm, 0.01f)
        assertTrue("effects $effects", effects.size >= 6)
        assertTrue("styles $styles", styles.size >= 2)                 // "auto" walks through the styles
        assertTrue("sections $sections", sections.containsAll(listOf("drop", "peak", "calm")))
        assertTrue("programs $programs", programs.size >= 3)
        assertTrue(lit > 1000f); assertTrue(maxDim > 0)
        // the Winamp style only plays the Winamp family
        val retro = ShowEngine(cfg); val names = HashSet<String>()
        repeat(30 * 90) { names += retro.step(1f / 30f, AudioFeatures(), st.copy(partyStyle = "retro")).effectName }
        val winamp = Effects.ALL.filter { it.category == "winamp" || it.id == "spectrum" }.map { it.name }.toSet()
        assertTrue("retro $names", names.size >= 3 && winamp.containsAll(names))
    }

    @Test fun fireplaceProtocolMatchesThePublishedRegisters() {
        // Dimplex Opti-myst Cassette (CAS400LNH) – registers from the published reverse-engineering notes
        assertEquals(0x0040, FireProto.power(true).handle)
        assertEquals(listOf<Byte>(0x06), FireProto.power(true).data.toList()); assertEquals(listOf<Byte>(0x00), FireProto.power(false).data.toList())
        assertEquals(0x0042, FireProto.level(3).handle); assertEquals(listOf<Byte>(3), FireProto.level(3).data.toList())
        assertEquals(listOf<Byte>(1), FireProto.level(0).data.toList()); assertEquals(listOf<Byte>(6), FireProto.level(9).data.toList())     // 1..6 only
        assertEquals(0x0076, FireProto.volume(0).handle); assertEquals(listOf<Byte>(0), FireProto.volume(-2).data.toList()); assertEquals(listOf<Byte>(6), FireProto.volume(7).data.toList())
        // session handshake the remote sends after pairing
        assertEquals(listOf(0x0012, 0x0087, 0x0087), FireProto.SESSION_INIT.map { it.handle })
        assertEquals(listOf<Byte>(0x14, 0x13, 0x01, 0x01, 0x00, 0x0a, 0x01, 0x07), FireProto.SESSION_INIT[0].data.toList())
        assertEquals(listOf<Byte>(1, 1, 0), FireProto.SESSION_INIT[1].data.toList()); assertEquals(listOf<Byte>(0, 0, 0), FireProto.SESSION_INIT[2].data.toList())
        assertTrue(FireProto.SESSION_INIT[1].pauseMs >= 100)
        // reading the state back
        assertEquals(true, FireProto.isOn(byteArrayOf(0x06, 0x00))); assertEquals(false, FireProto.isOn(byteArrayOf(0x00))); assertNull(FireProto.isOn(ByteArray(0)))
        assertTrue(FireProto.lowWater(byteArrayOf(0x06, 0x01))); assertFalse(FireProto.lowWater(byteArrayOf(0x06, 0x00))); assertFalse(FireProto.lowWater(byteArrayOf(0x06)))
        // pairing code and device recognition
        assertTrue(FireProto.validPasskey(FireProto.DEFAULT_PASSKEY)); assertTrue(FireProto.validPasskey("0000")); assertFalse(FireProto.validPasskey("1234567")); assertFalse(FireProto.validPasskey("12a456"))
        assertEquals("0000", FireProto.DEFAULT_PASSKEY)
        // a phone that kept an old default switches to the GeoVila code; a code typed by the owner stays
        assertEquals("0000", sanitize(AppConfig().let { it.copy(fireplace = it.fireplace.copy(passkey = "584936")) }).fireplace.passkey)
        assertEquals("0000", sanitize(AppConfig().let { it.copy(fireplace = it.fireplace.copy(passkey = "000000")) }).fireplace.passkey)
        assertEquals("123456", sanitize(AppConfig().let { it.copy(fireplace = it.fireplace.copy(passkey = "123456")) }).fireplace.passkey)
        assertTrue(FireProto.looksLikeFireplace("FI1234<Dimplex>")); assertFalse(FireProto.looksLikeFireplace("Galaxy Buds")); assertFalse(FireProto.looksLikeFireplace(null))
        assertTrue(FireProto.validAddress("00:A0:50:12:34:56")); assertFalse(FireProto.validAddress("")); assertFalse(FireProto.validAddress("00:A0:50"))
        // configuration survives the JSON round trip, old files without the section get the defaults
        val cfg = AppConfig().let { it.copy(fireplace = it.fireplace.copy(address = "00:A0:50:12:34:56", name = "FI1234<Dimplex>", passkey = "123456")) }
        assertEquals(cfg.fireplace, configFromJson(cfg.toJson()).fireplace)
        assertEquals(FireplaceCfg(), configFromJson("{}").fireplace)
    }

    @Test fun headsStayInsideTheirLimitsAndStrobeIsOffByDefault() {
        val cfg = simCfg(); val fx = cfg.fixtures[0]; val p = cfg.profile(fx.profileId)!!
        for (x in listOf(-5f, -1f, 0f, 1f, 5f)) for (y in listOf(-5f, 0f, 5f)) {
            val (pan, tilt) = FixtureDmx.angles(fx, p, x, y)
            assertTrue(pan in (fx.panCenterDeg - fx.panSpanDeg - 0.01f)..(fx.panCenterDeg + fx.panSpanDeg + 0.01f))
            assertTrue(tilt in (fx.tiltCenterDeg - fx.tiltSpanDeg - 0.01f)..(fx.tiltCenterDeg + fx.tiltSpanDeg + 0.01f))
        }
        val dmx = ByteArray(512)
        FixtureDmx.encode(fx, p, HeadState(dimmer = 1f, strobe = 1f), dmx, strobeOk = false, master = 1f)
        assertEquals(p.shutterOpen, dmx[fx.address - 1 + p.shutter - 1].toInt() and 0xFF)       // no strobe value
        assertEquals((fx.maxDimmer * 255).toInt(), dmx[fx.address - 1 + p.dimmer - 1].toInt() and 0xFF)
        FixtureDmx.encodeBlackout(fx, p, HeadState(px = 0.5f, dimmer = 1f), dmx)
        assertEquals(0, dmx[fx.address - 1 + p.dimmer - 1].toInt()); assertEquals(p.shutterClosed, dmx[fx.address - 1 + p.shutter - 1].toInt() and 0xFF)
        assertFalse(ShowState().strobe); assertFalse(cfg.safety.strobeAllowed)
    }

    @Test fun blackoutSwitchesEverythingOff() {
        var cfg = AppConfig(); cfg = cfg.copy(dmxNode = cfg.dmxNode.copy(enabled = true))
        val eng = ShowEngine(cfg); val a = AudioFeatures()
        repeat(30) { eng.step(1f / 30f, a, ShowState(mode = Mode.CHALET, brightness = 1f)) }
        var fr = eng.step(1f / 30f, a, ShowState(mode = Mode.CHALET, brightness = 1f))
        assertTrue(fr.universes.any { u -> u.any { it.toInt() != 0 } })
        repeat(60) { fr = eng.step(1f / 30f, a, ShowState(mode = Mode.CHALET, blackout = true)) }
        assertTrue(fr.universes.all { u -> u.all { it.toInt() == 0 } })
        val (leds, dmx) = eng.blackoutFrames()
        assertTrue(leds.all { u -> u.all { it.toInt() == 0 } }); assertNotNull(dmx)
    }

    @Test fun calibrationProducesTheChainOrder() {
        val cal = Calibration(AppConfig())
        cal.changeN(2); assertEquals(30, cal.n); cal.changeN(-2); cal.countDone()
        val phys = mapOf(0 to listOf(2 to true, 1 to false, 0 to true), 1 to listOf(3 to true, 4 to false, 5 to true),
            2 to listOf(6 to true, 7 to false, 8 to true), 3 to listOf(11 to true, 10 to false, 9 to true))
        while (cal.step == Calibration.Step.SEGMENTS) { val (p, k) = cal.current()!!; val (prof, up) = phys[p]!![k]; cal.answer(prof, up) }
        val c = cal.result()
        assertEquals(Triple(1, 0, true), Triple(c.profiles[2].port, c.profiles[2].chainPos, c.profiles[2].dataUp))
        assertEquals(Triple(4, 0, true), Triple(c.profiles[11].port, c.profiles[11].chainPos, c.profiles[11].dataUp))
        assertTrue(c.profiles.all { it.enabled && it.pixels == 28 })
    }

    /** Lows, mids and highs each show up where and in the colour they belong, in the frame they are heard. */
    @Test fun rainbowBarsAndColorOrganFollowLowsMidsAndHighs() {
        val g = Geometry(28)
        fun lowsOnly() = AudioFeatures(level = 0.8f, bass = 0.9f, sub = 0.9f, bands = FloatArray(NUM_BANDS) { if (it < 5) 0.9f else 0f }, silent = false)
        fun highsOnly() = AudioFeatures(level = 0.6f, high = 0.9f, bands = FloatArray(NUM_BANDS) { if (it in 22..27) 0.9f else 0f }, silent = false)
        fun midsOnly() = AudioFeatures(level = 0.6f, mid = 0.9f, bands = FloatArray(NUM_BANDS) { if (it in 10..16) 0.9f else 0f }, silent = false)
        fun sum(f: Frame, col: Int, ch: Int) = (0 until 28).sumOf { f.d[f.idx(col, it) + ch].toDouble() }.toFloat()
        val inner = (0 until NUM_PROFILES).first { g.inner[it] == 0 }; val outer = (0 until NUM_PROFILES).first { g.inner[it] == 5 }
        // the bars: one frame of bass lights the bars by the fireplace, red; treble the outer ones, blue-violet
        val bars = Effects.info("rainbow_bars").make(g)
        var f = bars.frame(Ctx(g, a = lowsOnly(), pal = Palette.byId("ice")))
        assertTrue(sum(f, inner, 0) > 3 * sum(f, outer, 0) + 1f)
        assertTrue("red bass", sum(f, inner, 0) > sum(f, inner, 2))
        val bars2 = Effects.info("rainbow_bars").make(g)
        f = bars2.frame(Ctx(g, a = highsOnly(), pal = Palette.byId("ice")))
        val o = sum(f, outer, 0) + sum(f, outer, 1) + sum(f, outer, 2); val i = sum(f, inner, 0) + sum(f, inner, 1) + sum(f, inner, 2)
        assertTrue("treble outside $o $i", o > 3 * i)
        assertTrue("blue treble", sum(f, outer, 2) > sum(f, outer, 1))
        // only bars: the bass bar by the fireplace stands, red; the treble bars at the edges, blue; silence, nothing
        val mb = Effects.info("music_bars").make(g)
        f = mb.frame(Ctx(g, a = lowsOnly()))
        fun all(f: Frame, col: Int) = sum(f, col, 0) + sum(f, col, 1) + sum(f, col, 2)
        assertTrue(all(f, inner) > 5f && all(f, outer) < 0.5f)
        repeat(20) { mb.frame(Ctx(g, a = AudioFeatures())) }
        f = mb.frame(Ctx(g, a = highsOnly()))
        assertTrue(all(f, outer) > 5f && all(f, inner) < 0.5f)
        // the whole rainbow side by side: one panel's bars are lit in clearly different colours
        val lit = (0 until NUM_PROFILES).filter { g.side[it] < 0 && all(f, it) > 1f }.map { col -> FloatArray(3) { ch -> sum(f, col, ch) }.let { v -> v.map { it / v.max() } } }
        assertTrue(lit.size >= 2 && lit.zipWithNext().all { (a, b) -> a.zip(b).maxOf { (x, y) -> kotlin.math.abs(x - y) } > 0.15f })
        repeat(20) { f = mb.frame(Ctx(g, a = AudioFeatures())) }
        assertTrue((0 until NUM_PROFILES).sumOf { (sum(f, it, 0) + sum(f, it, 1) + sum(f, it, 2)).toDouble() } < 0.5)
        // the organ: bass red, mids green, highs blue – and dark at once when the music stops
        val org = Effects.info("color_organ").make(g)
        fun total(a: AudioFeatures): FloatArray { val fr = org.frame(Ctx(g, a = a)); return FloatArray(3) { ch -> (0 until NUM_PROFILES).map { sum(fr, it, ch) }.sum() } }
        total(lowsOnly()).let { assertTrue("red ${it.toList()}", it[0] > 2 * it[1] && it[0] > 2 * it[2]) }
        repeat(30) { org.frame(Ctx(g, a = AudioFeatures())) }
        total(midsOnly()).let { assertTrue("green ${it.toList()}", it[1] > 2 * it[0] && it[1] > 2 * it[2]) }
        repeat(30) { org.frame(Ctx(g, a = AudioFeatures())) }
        total(highsOnly()).let { assertTrue("blue ${it.toList()}", it[2] > 2 * it[0] && it[2] > 1.5f * it[1]) }
        repeat(15) { org.frame(Ctx(g, a = AudioFeatures())) }
        assertTrue(total(AudioFeatures()).sum() < 1f)
    }

    /** On the floor the beam starts at the ceiling and never leans down to the guests' eyes; back up, as before. */
    @Test fun headsStandingOnTheFloor() {
        val c0 = AppConfig()
        val c = placeHeads(c0, true)
        for (f in c.fixtures) {
            val p = c.profile(f.profileId)!!
            assertTrue(f.onFloor)
            for (y in listOf(-1f, 0f, 1f)) for (x in listOf(-1f, 1f)) {
                val (_, tilt) = FixtureDmx.angles(f, p, x, y)
                assertTrue("tilt $tilt", kotlin.math.abs(tilt - p.tiltRangeDeg / 2f) <= FLOOR_TILT_SPAN + 0.01f)
            }
        }
        val back = placeHeads(c, false)
        assertEquals(c0.fixtures.map { Triple(it.tiltCenterDeg, it.tiltSpanDeg, it.panSpanDeg) }, back.fixtures.map { Triple(it.tiltCenterDeg, it.tiltSpanDeg, it.panSpanDeg) })
        assertEquals(c0.fixtures.map { it.address }, back.fixtures.map { it.address })
    }

    /** The fourteen "screen" effects: lit, smooth at 60 FPS (no hard flicker), mirrored where they should be. */
    @Test fun screenEffectsAreSmoothAndUseTheRealWall() {
        val ids = GeoEffects.LIST.map { it.id }
        assertEquals(14, ids.size)
        val bad = ArrayList<String>()
        for (id in ids) {
            val g = Geometry(28); val fx = Effects.info(id).make(g)
            val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val syn = DemoSynth(44100); val buf = FloatArray(735)
            var lastBeat = 0; var lastKick = 0
            var prev: FloatArray? = null; var maxV = 0f; var sumDelta = 0.0; var n = 0; var bigJumps = 0
            for (fr in 0 until 60 * 8) {
                syn.render(buf); an.process(buf)
                val a = an.features
                val f = fx.frame(Ctx(g, dt = 1f / 60f, a = a, pal = Palette.byId(Effects.info(id).palette), beat = a.beatCount != lastBeat, kick = a.kickCount != lastKick))
                lastBeat = a.beatCount; lastKick = a.kickCount
                for (v in f.d) { assertTrue(id, v.isFinite()); maxV = max(maxV, v) }
                val p = prev
                if (p != null && fr > 60) {
                    var d = 0.0; for (i in p.indices) { val x = abs(f.d[i].coerceAtMost(1f) - p[i].coerceAtMost(1f)); d += x; if (x > 0.8f) bigJumps++ }
                    sumDelta += d / p.size; n++
                }
                prev = f.d.copyOf()
            }
            if (maxV <= 0.15f) bad += "$id dark"
            if (sumDelta / n >= 0.06) bad += "$id restless ${sumDelta / n}"
            if (bigJumps >= 60 * 8 * 336 * 3 / 1000) bad += "$id flickers $bigJumps"
        }
        assertTrue(bad.joinToString("; "), bad.isEmpty())
        // the ripple and the heartbeat start from the middle: both panels the same
        for (id in listOf("ripple_effect", "heart_pulse", "spectral_mirror")) {
            val g = Geometry(28); val fx = Effects.info(id).make(g)
            var f = Frame(28)
            for (i in 0 until 90) f = fx.frame(Ctx(g, dt = 1f / 60f, a = AudioFeatures(level = 0.7f, bass = 0.8f, mid = 0.5f, high = 0.4f, bands = FloatArray(NUM_BANDS) { 0.6f }, bpm = 120f, silent = false), beat = i % 30 == 0, kick = i % 30 == 0))
            for (col in 0 until 6) for (r in 0 until 28) assertEquals(id, f.d[f.idx(col, r)], f.d[f.idx(NUM_PROFILES - 1 - col, r)], 1e-3f)
        }
        // the intelligent show only plays these effects and fades between them gently
        val smart = Party.style("smart")
        assertTrue(smart.smooth && !smart.soft)
        for (pool in smart.pools.values) for (id in pool) assertTrue(id, id in ids)
    }

    /** Signature FX: lit, smooth at 60 FPS, mirrored where they should be, and the adaptive show stays calm. */
    @Test fun signatureEffectsAreSmoothSymmetricAndCalm() {
        val ids = SignatureEffects.LIST.map { it.id }
        assertEquals(10, ids.size)
        assertTrue(ids.all { Effects.info(it).category == "signature" })
        val bad = ArrayList<String>()
        for (id in ids) {
            val g = Geometry(28); val fx = Effects.info(id).make(g)
            val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val syn = DemoSynth(44100); val buf = FloatArray(735)
            var lastBeat = 0; var lastKick = 0
            var prev: FloatArray? = null; var maxV = 0f; var sumDelta = 0.0; var n = 0; var bigJumps = 0
            for (fr in 0 until 60 * 8) {
                syn.render(buf); an.process(buf)
                val a = an.features
                val f = fx.frame(Ctx(g, dt = 1f / 60f, a = a, pal = Palette.byId(Effects.info(id).palette), beat = a.beatCount != lastBeat, kick = a.kickCount != lastKick, drop = fr == 300))
                lastBeat = a.beatCount; lastKick = a.kickCount
                for (v in f.d) { assertTrue(id, v.isFinite()); maxV = max(maxV, v) }
                val p = prev
                if (p != null && fr > 60) {
                    var d = 0.0; for (i in p.indices) { val x = abs(f.d[i].coerceAtMost(1f) - p[i].coerceAtMost(1f)); d += x; if (x > 0.8f) bigJumps++ }
                    sumDelta += d / p.size; n++
                }
                prev = f.d.copyOf()
            }
            if (maxV <= 0.15f) bad += "$id dark"
            if (sumDelta / n >= 0.06) bad += "$id restless ${sumDelta / n}"
            if (bigJumps >= 60 * 8 * 336 * 3 / 1000) bad += "$id flickers $bigJumps"
        }
        assertTrue(bad.joinToString("; "), bad.isEmpty())
        // rings and fronts around the middle of the wall: both panels the same
        for (id in listOf("gravity_rings", "mountain_echo", "event_horizon", "interference")) {
            val g = Geometry(28); val fx = Effects.info(id).make(g)
            var f = Frame(28)
            for (i in 0 until 120) f = fx.frame(Ctx(g, dt = 1f / 60f, a = AudioFeatures(level = 0.7f, bass = 0.8f, mid = 0.5f, high = 0.4f, bands = FloatArray(NUM_BANDS) { 0.6f }, bpm = 120f, silent = false), beat = i % 30 == 0, kick = i % 30 == 0))
            for (col in 0 until 6) for (r in 0 until 28) assertEquals(id, f.d[f.idx(col, r)], f.d[f.idx(NUM_PROFILES - 1 - col, r)], 2e-3f)
        }
        // a ring is never lost between two profiles (30 cm apart): at every radius some profile shows it
        val g = Geometry(28)
        val gr = object : SignatureEffect(g) { override fun render(c: Ctx) {}; fun hit(rr: Float) = (0 until NUM_PROFILES).any { col -> (0 until 28).any { ringGap(col, (it + 0.5f) * 5f, 0f, 70f, rr) < 1f } } }
        for (rr in 70..235 step 3) assertTrue("ring $rr", gr.hit(rr.toFloat()))
        // the adaptive show: Signature first, long holds, long fades, no flash
        val ad = Party.style("adaptive")
        assertTrue(ad.smooth && !ad.soft && ad.minHoldS >= 10f)
        val sig = ad.pools.values.flatten()
        assertTrue(sig.count { it in ids } > sig.size / 2)
        val d = PartyDirector()
        var changes = 0
        for (i in 0 until 60 * 60) { val beat = i % 29 == 0; if (d.update(AudioFeatures(level = if (i / 600 % 2 == 0) 0.2f else 0.9f, bass = 0.8f, high = 0.3f, bpm = 124f, energy = if (i / 600 % 2 == 0) 0.2f else 0.9f, beatCount = i / 29, silent = false), beat, i % 900 == 450, 1f / 60f, "adaptive")) changes++ }
        assertTrue("changes $changes", changes in 1..8)
    }

    /** Stage projectors: beams from the left, the right and the floor, mirrored, gliding, and in the Party styles. */
    @Test fun clubFlashStepsThroughTheStripsAndTheSunRises() {
        val g = Geometry(28); val fx = Effects.info("club_flash").make(g)
        val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val syn = DemoSynth(44100); val buf = FloatArray(735)
        var lastBeat = 0; var lastKick = 0; var maxV = 0f; var wholeWall = 0; var frames = 0
        val colSeen = BooleanArray(NUM_PROFILES); val rowSeen = BooleanArray(28)
        for (fr in 0 until 60 * 45) {
            syn.render(buf); an.process(buf); val a = an.features
            val f = fx.frame(Ctx(g, dt = 1f / 60f, a = a, pal = Palette.byId("club"), beat = a.beatCount != lastBeat, kick = a.kickCount != lastKick))
            lastBeat = a.beatCount; lastKick = a.kickCount
            var lit = 0
            for (col in 0 until NUM_PROFILES) for (r in 0 until 28) {
                val i = f.idx(col, r); val v = max(f.d[i], max(f.d[i + 1], f.d[i + 2]))
                assertTrue(v.isFinite()); maxV = max(maxV, v)
                if (v > 0.5f) { lit++; colSeen[col] = true; rowSeen[r] = true }
            }
            frames++; if (lit > NUM_PROFILES * 28 * 0.9) wholeWall++
        }
        assertTrue(maxV > 0.6f); assertTrue(colSeen.all { it }); assertTrue(rowSeen.all { it })
        // strips take turns: the wall as a whole is lit only for the short bursts that end a fill
        assertTrue("whole wall $wholeWall of $frames", wholeWall < frames * 0.06)

        // the other party pictures: speakers, blinders, the drum kit – lit, finite, the same on both panels
        for (id in listOf("bass_speakers", "blinders", "drum_kit")) {
            val e = Effects.info(id).make(g); val an2 = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val syn2 = DemoSynth(44100)
            var lb = 0; var lk = 0; var mx = 0f
            for (fr in 0 until 60 * 20) {
                syn2.render(buf); an2.process(buf); val a = an2.features
                val f = e.frame(Ctx(g, dt = 1f / 60f, a = a, pal = Palette.byId("club"), beat = a.beatCount != lb, kick = a.kickCount != lk))
                lb = a.beatCount; lk = a.kickCount
                for (v in f.d) { assertTrue(id, v.isFinite() && v >= 0f); mx = max(mx, v) }
                if (fr % 89 == 0) for (col in 0 until 6) for (r in 0 until 28) assertEquals(id, f.d[f.idx(col, r)], f.d[f.idx(NUM_PROFILES - 1 - col, r)], 2e-3f)
            }
            assertTrue(id, mx > 0.4f)
            assertTrue(id, Party.STYLES.count { st -> st.pools.values.any { id in it } } >= 3)
        }

        // the sun: nothing jumps from one frame to the next, it is low at the start and high and bright when up
        val sun = Effects.info("sun_aura").make(g); val c = Ctx(g, dt = 1f / 30f, pal = Palette.byId("warm"))
        var prev: FloatArray? = null; var early = 0f; var up = 0f; var biggest = 0f
        fun top(f: Frame): Float { var s = 0f; for (col in 0 until NUM_PROFILES) for (r in 20 until 28) s += f.d[f.idx(col, r)]; return s }
        for (fr in 0 until 30 * 100) {
            val f = sun.frame(c)
            for (v in f.d) assertTrue(v.isFinite() && v >= 0f)
            prev?.let { p -> for (i in p.indices) biggest = max(biggest, abs(f.d[i] - p[i])) }
            prev = f.d.copyOf()
            if (fr == 30 * 8) early = top(f); if (fr == 30 * 95) up = top(f)
            if (fr % 211 == 0) for (col in 0 until 6) for (r in 0 until 28) assertEquals(f.d[f.idx(col, r)], f.d[f.idx(NUM_PROFILES - 1 - col, r)], 2e-3f)
        }
        assertTrue("step $biggest", biggest < 0.03f); assertTrue("$early $up", up > early * 3f)
        assertTrue("calm" in Effects.info("sun_aura").tags && "sun_aura" in Party.style("relax").pools["calm"]!!)
        assertTrue(Scenes.byId("sun_aura") != null && Scenes.byId("club_flash") != null)
    }

    @Test fun whiteNightMovesOnTheBeat() {
        val g = Geometry(28)
        // a song at 120: the sweep is at the fireplace on even beats and at the far edge on odd ones, exactly
        val sweep = Effects.info("beat_sweep").make(g); val pal = Palette.byId("white")
        var checked = 0
        for (fr in 0 until 60 * 8) {
            val time = fr / 60f; val beats = (time * 2f).toInt(); val ph = time * 2f - beats
            val a = AudioFeatures(t = time, level = 0.6f, bass = 0.6f, bpm = 120f, bpmConfidence = 1f, beatPhase = ph, beatCount = beats, silent = false)
            val f = sweep.frame(Ctx(g, dt = 1f / 60f, a = a, pal = pal, beat = fr > 0 && ph < 1f / 30f - 1e-4f))
            for (v in f.d) assertTrue(v.isFinite() && v >= 0f)
            if (fr % 30 == 1 && beats in 2..7) {                      // one frame after a beat, in the first figure
                fun colSum(col: Int): Float { var s2 = 0f; for (r in 0 until 28) s2 += f.d[f.idx(col, r)]; return s2 }
                val inner = (0 until NUM_PROFILES).first { g.inner[it] == 0 }; val outer = (0 until NUM_PROFILES).first { g.inner[it] == 5 }
                if (beats % 2 == 0) assertTrue("beat $beats", colSum(inner) > colSum(outer) * 1.5f) else assertTrue("beat $beats", colSum(outer) > colSum(inner) * 1.5f)
                checked++
            }
        }
        assertTrue(checked >= 5)
        // the three pictures with real music: lit, finite, the same on both panels
        val buf = FloatArray(735)
        for (id in listOf("beat_sweep", "build_drop", "side_pump")) {
            val e = Effects.info(id).make(g); val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val syn = DemoSynth(44100)
            var lb = 0; var lk = 0; var mx = 0f
            for (fr in 0 until 60 * 25) {
                syn.render(buf); an.process(buf); val a = an.features
                val f = e.frame(Ctx(g, dt = 1f / 60f, a = a, pal = pal, beat = a.beatCount != lb, kick = a.kickCount != lk))
                lb = a.beatCount; lk = a.kickCount
                for (v in f.d) { assertTrue(id, v.isFinite() && v >= 0f); mx = max(mx, v) }
                if (fr % 83 == 0) for (col in 0 until 6) for (r in 0 until 28) assertEquals(id, f.d[f.idx(col, r)], f.d[f.idx(NUM_PROFILES - 1 - col, r)], 2e-3f)
            }
            assertTrue(id, mx > 0.4f)
        }
        // the style: white and ice only, heads on the beat; and the white palette has no saturated colour in it
        val st = Party.style("white")
        assertEquals("sync", st.heads); assertTrue(st.palettes.all { it == "white" || it == "ice" })
        for (pool in st.pools.values) for (id in pool) Effects.info(id)
        val rgb = FloatArray(3)
        for (i in 0 until 50) { pal.rgb(i / 50f, rgb); assertTrue(rgb[2] >= rgb[0] && rgb[0] > 0.4f) }
        for (id in listOf("club", "festival", "techno", "concert")) assertEquals(id, "sync", Party.style(id).heads)
        // heads in a sync style: with a steady beat their sweep turns round on the beat grid
        // (the figure is pulled onto the song's beats, so two runs started at different moments end up moving together)
        fun run(skip: Int): Float {
            val mh = MovingHeadShow(2, 11); var x = 0f
            for (fr in 0 until 60 * 30) {
                val time = fr / 60f; val beats = (time * 2f).toInt(); val ph = time * 2f - beats
                val a = AudioFeatures(t = time, level = 0.6f, bass = 0.6f, energy = 0.6f, bpm = 120f, bpmConfidence = 1f, beatPhase = ph, beatCount = beats, silent = false)
                if (fr < skip) continue
                mh.step(1f / 60f, a, ph < 1f / 30f - 1e-4f, false, false, MovingHeadShow.Request(Mode.PARTY, "groove", null, 1f, 1f, true, pal, 0, false, false, floatArrayOf(1f, 1f, 1f), feel = "sync"), intArrayOf(-1, 1))
                x = mh.phaseForTest
            }
            return x
        }
        val p1 = run(0); val p2 = run(47)
        var d = (p1 - p2) % 8f; if (d > 4f) d -= 8f; if (d < -4f) d += 8f
        assertTrue("phase apart $d", abs(d) < 0.15f)
    }

    @Test fun stageBeamsFromBothSidesAndTheFloor() {
        val g = Geometry(28); val fx = Effects.info("stage_beams").make(g)
        val an = AudioAnalyzer(44100, 512).also { it.adaptive = false }; val syn = DemoSynth(44100); val buf = FloatArray(735)
        var lastBeat = 0; var lastKick = 0; var prev: FloatArray? = null; var sumDelta = 0.0; var n = 0; var maxV = 0f
        for (fr in 0 until 60 * 20) {
            syn.render(buf); an.process(buf); val a = an.features
            val f = fx.frame(Ctx(g, dt = 1f / 60f, a = a, pal = Palette.byId("club"), beat = a.beatCount != lastBeat, kick = a.kickCount != lastKick))
            lastBeat = a.beatCount; lastKick = a.kickCount
            for (v in f.d) { assertTrue(v.isFinite()); maxV = max(maxV, v) }
            prev?.let { p -> var d = 0.0; for (i in p.indices) d += abs(f.d[i].coerceAtMost(1f) - p[i].coerceAtMost(1f)); sumDelta += d / p.size; n++ }
            prev = f.d.copyOf()
            // the rig is mirrored: left and right panels the same
            if (fr % 97 == 0) for (col in 0 until 6) for (r in 0 until 28) assertEquals(f.d[f.idx(col, r)], f.d[f.idx(NUM_PROFILES - 1 - col, r)], 2e-3f)
        }
        assertTrue(maxV > 0.3f); assertTrue("restless ${sumDelta / n}", sumDelta / n < 0.06)
        assertTrue(Party.style("concert").pools.values.all { "stage_beams" in it })
        for (id in listOf("club", "festival", "techno", "pulse")) assertTrue(id, "stage_beams" in Party.style(id).pools["groove"]!!)
    }

    @Test fun relaxAndChristmasStyles() {
        assertEquals(172, Effects.ALL.size)
        val relax = Party.style("relax"); val xmas = Party.style("xmas")
        assertTrue(relax.soft); assertFalse(xmas.soft)
        // the relaxing style never reaches for the hard party effects, whatever the music does
        for (pool in relax.pools.values) for (id in pool) assertTrue(id, "calm" in Effects.info(id).tags && !Effects.info(id).strobe)
        assertTrue(Party.ROTATION.none { it.id == "xmas" || it.id == "whitexmas" || it.id == "bday" } && Party.ROTATION.any { it.id == "relax" })
        // the styles added in 1.10 are long: no pool for the main part of a song has fewer than ten effects
        for (id in listOf("bday", "glow", "synth", "galaxy", "deep")) assertTrue(id, Party.style(id).id == id && Party.style(id).pools.getValue("groove").size >= 10)
        // a drop in the relaxing style changes the picture without the white flash
        val eng = ShowEngine(AppConfig()); val va = VirtualAudio()
        val st = ShowState(mode = Mode.PARTY, partyStyle = "relax")
        val names = HashSet<String>(); var maxJump = 0f; var prev = -1f
        repeat(30 * 80) {
            val fr = eng.step(1f / 30f, va.step(1f / 30f, 124f, false), st)
            names += fr.effectName; assertEquals("Relax", fr.styleName)
            val lum = fr.preview.d.average().toFloat()
            if (prev >= 0f) maxJump = maxOf(maxJump, lum - prev)
            prev = lum
        }
        assertTrue("relax $names", names.size >= 2)
        assertTrue("jump $maxJump", maxJump < 0.2f)
    }

    @Test fun leftPanelChainOrderIsCorrectedOnce() {
        val old = List(NUM_PROFILES) { i -> ProfileCfg(index = i, port = i / 3 + 1, chainPos = i % 3, dataUp = i % 3 != 1) }
        fun pos(c: AppConfig) = c.profiles.map { it.chainPos }
        val fixed = listOf(2, 1, 0, 2, 1, 0, 0, 1, 2, 0, 1, 2)
        assertEquals(fixed, pos(AppConfig()))
        val up = sanitize(AppConfig(profiles = old, version = 2))
        assertEquals(fixed, pos(up)); assertEquals(7, up.version)
        assertEquals(old.map { it.dataUp }, up.profiles.map { it.dataUp })
        assertEquals(old.map { it.port }, up.profiles.map { it.port })
        // a mapping the owner set on purpose after the update stays as it is
        assertEquals(old.map { it.chainPos }, pos(sanitize(AppConfig(profiles = old, version = 3))))
        // a left panel somebody already changed by hand is not touched either
        val hand = old.map { if (it.index == 0) it.copy(chainPos = 2) else if (it.index == 2) it.copy(chainPos = 0) else it }
        assertEquals(hand.map { it.chainPos }, pos(sanitize(AppConfig(profiles = hand, version = 2))))
    }

    @Test fun windowsConfigImportAndJsonRoundTrip() {
        val win = """{"profiles":[{"port":1,"chain_pos":2,"data_up":true,"pixels":28},{"port":1,"chain_pos":1,"data_up":false,"pixels":28},
            {"port":1,"chain_pos":0,"data_up":true,"pixels":28}],"ports":[{"universe":1},{"universe":3},{"universe":5},{"universe":7}],
            "network":{"controller_ip":"192.168.68.103","universes_per_port":2,"full_packets":true},"output":{"max_brightness":0.8}}"""
        val c = importWindowsConfig(AppConfig(), win)
        assertEquals(2, c.profiles[0].chainPos); assertEquals(0, c.profiles[2].chainPos); assertEquals("192.168.68.103", c.ledNode.ip)
        assertEquals(0.8f, c.safety.maxLedBrightness, 1e-4f)
        assertEquals(c, configFromJson(c.toJson()))
    }

    /** The LED controller came back at another address: the app follows it only when there is no doubt. */
    @Test fun ledControllerIsFollowedToItsNewAddress() {
        fun node(ip: String, name: String) = ArtNet.Node(ip, name, name, 4, listOf(0, 1, 2, 3), 1, 0L)
        val sp = node("192.168.68.111", "SP801E_109D94"); val dmx = node("192.168.68.120", "freeDMX AP")
        assertEquals("192.168.68.111", ArtNet.ledController(listOf(sp, dmx), "192.168.68.103", "192.168.68.120"))
        assertNull(ArtNet.ledController(listOf(sp, node("192.168.68.103", "SP801E_109D94")), "192.168.68.103", ""))   // still there
        assertNull(ArtNet.ledController(listOf(dmx), "192.168.68.103", "192.168.68.120"))                              // only the DMX node
        assertNull(ArtNet.ledController(listOf(sp, node("192.168.68.112", "SP801E_AAAAAA")), "192.168.68.103", ""))   // two: ask
    }

    /** "Pe muzică": the wall and the heads answer every hit of the music, not only the change of pictures. */
    @Test fun pulseStyleFollowsEveryHit() {
        fun hitAudio(i: Int): AudioFeatures {
            val hit = i % 15 < 3                      // a kick every half second at 30 frames a second
            return AudioFeatures(level = if (hit) 0.9f else 0.2f, bass = if (hit) 1f else 0.05f, sub = if (hit) 0.9f else 0f, mid = 0.3f, high = 0.25f,
                onset = if (hit) 1f else 0f, bpm = 120f, beatPhase = (i % 15) / 15f, silent = false, beatCount = i / 15, kickCount = i / 15,
                energy = 0.6f, energyLong = 0.5f)
        }
        val g = Geometry(28)
        for (id in listOf("music_pulse", "beat_blocks")) {
            val fx = Effects.info(id).make(g); val c = Ctx(g, pal = Palette.byId("club"))
            var hi = 0.0; var lo = Double.MAX_VALUE
            repeat(30 * 8) { i ->
                c.a = hitAudio(i); c.beat = i % 15 == 0 && i > 0; c.kick = c.beat; c.drop = false
                val sum = fx.frame(c).d.sum().toDouble()
                if (i >= 60) { hi = maxOf(hi, sum); lo = minOf(lo, sum) }
            }
            assertTrue("$id: loudest $hi, quietest $lo", hi > 2.5 * lo)
        }
        val st = Party.style("pulse")
        assertEquals("reactive", st.heads); assertTrue(st.phraseBeats >= 64)
        for (pool in st.pools.values) for (eff in pool) assertTrue(eff, Effects.info(eff).id == eff && Effects.info(eff).category != "ambient")
        // the heads: bright on the kick, dim between two kicks, and somewhere else on every beat
        val eng = ShowEngine(simCfg()); val s = ShowState(mode = Mode.PARTY, partyStyle = "pulse")
        var onK = 0f; var offK = 0f; var moves = 0; var lastX = 0f
        repeat(30 * 30) { i ->
            val fr = eng.step(1f / 30f, hitAudio(i), s)
            val h = fr.heads[0]
            if (i >= 150) { if (i % 15 == 2) onK += h.dimmer; if (i % 15 == 11) offK += h.dimmer
                if (i % 15 == 0) { if (abs(h.px - lastX) > 0.05f) moves++; lastX = h.px } }
        }
        assertTrue("on the kick $onK, between $offK", onK > 2f * offK)
        assertTrue("moves $moves", moves > 20)
    }

    /** White X-mas: white and ice bars with snow falling from the top; the numbers run from the left panel to the right and turn negative. */
    @Test fun whiteXmasAndRunningNumbers() {
        val g = Geometry(28)
        fun run(id: String, pal: String, seconds: Int, audio: (Int) -> AudioFeatures, each: (Frame, Effect) -> Unit) {
            val fx = Effects.info(id).make(g); val c = Ctx(g, pal = Palette.byId(pal)); var last = -1
            repeat(30 * seconds) { i ->
                c.a = audio(i); c.beat = c.a.beatCount != last && i > 0; c.kick = c.beat; last = c.a.beatCount
                c.drop = false
                each(fx.frame(c), fx)
            }
        }
        val va = VirtualAudio()
        var lit = 0; var top = 0; var tall = 0f
        run("white_xmas", "ice", 20, { va.step(1f / 30f, 120f, false) }) { f, _ ->
            for (col in 0 until NUM_PROFILES) for (r in 0 until g.rows) {
                val i = f.idx(col, r); val red = f.d[i]; val gr = f.d[i + 1]; val b = f.d[i + 2]
                if (maxOf(red, gr, b) < 0.1f) continue
                lit++
                // white or icy blue, never a colour of its own
                assertTrue("col $col row $r: $red $gr $b", b >= 0.95f * maxOf(red, gr) && red >= 0.5f * b && gr >= 0.7f * b)
                if (r.toFloat() / g.rows > 0.6f) tall = maxOf(tall, r.toFloat() / g.rows)
            }
        }
        assertTrue(lit > 5000); assertTrue("bars $tall", tall > 0.6f)
        // with the music quiet the bars fall and only the snow is left, falling from the top
        run("white_xmas", "ice", 6, { AudioFeatures(silent = false) }) { f, _ ->
            for (col in 0 until NUM_PROFILES) for (r in g.rows * 3 / 4 until g.rows) if (f.d[f.idx(col, r) + 2] > 0.3f) top++
        }
        assertTrue("snow $top", top > 30)

        // the numbers: they come in on the left panel and carry on over the right one; the wall turns into its negative
        val va2 = VirtualAudio()
        var firstLeft = -1; var firstRight = -1; var frame = 0; var negSeen = false; var posSeen = false
        run("numbers", "festival", 40, { va2.step(1f / 30f, 124f, false) }) { f, fx ->
            val neg = (fx as NumberTicker).negative
            fun ink(cols: IntRange) = cols.sumOf { col -> (0 until g.rows).count { r -> f.d.let { d -> val i = f.idx(col, r); d[i] + d[i + 1] + d[i + 2] } > 0.6f } }
            if (neg < 0.01f) {
                posSeen = true
                if (firstLeft < 0 && ink(0..5) > 0) firstLeft = frame
                if (firstRight < 0 && ink(6..11) > 0) firstRight = frame
                // positive: the wall is dark around the numbers
                assertTrue(f.d.average() < 0.2)
            }
            if (neg > 0.99f) {
                negSeen = true
                // negative: the wall is lit and the numbers are cut out of it in black
                var dark = 0; var bright = 0
                for (col in 0 until NUM_PROFILES) for (r in 0 until g.rows) {
                    val y = g.y[r]; if (y < 0.12f || y > 0.88f) continue
                    val i = f.idx(col, r); val v = f.d[i] + f.d[i + 1] + f.d[i + 2]
                    if (v < 0.03f) dark++ else if (v > 0.3f) bright++
                }
                assertTrue("bright $bright", bright > 80)
                if (dark > 0) assertTrue(dark < bright)
            }
            frame++
        }
        assertTrue(posSeen); assertTrue(negSeen)
        assertTrue("left $firstLeft right $firstRight", firstLeft in 0 until firstRight)
        // the glyph of a "1": its middle column is the full stem
        assertEquals(0b1111111, NumberTicker.glyphColumn(1, 2))
    }

    /** New Year's Eve: the countdown takes the wall by itself, shows the right digit, then fireworks, then gives the wall back. */
    @Test fun newYearCountdownTakesTheWall() {
        fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int, ms: Int = 0) =
            java.util.Calendar.getInstance().apply { clear(); set(y, mo, d, h, mi, s); set(java.util.Calendar.MILLISECOND, ms) }.timeInMillis
        val keep = WallClock.now
        try {
            assertNull(NewYear.offset(at(2026, java.util.Calendar.DECEMBER, 30, 23, 59, 55)))
            assertEquals(5f, NewYear.offset(at(2026, java.util.Calendar.DECEMBER, 31, 23, 59, 55))!!, 1e-3f)
            assertFalse(NewYear.active(at(2026, java.util.Calendar.DECEMBER, 31, 23, 59, 30)))
            assertTrue(NewYear.active(at(2027, java.util.Calendar.JANUARY, 1, 0, 1, 0)))
            // the digit itself: 4.5 s before midnight the wall shows "5" on both sides
            var now = at(2026, java.util.Calendar.DECEMBER, 31, 23, 59, 55, 500)
            WallClock.now = { now }
            val g = Geometry(28); val fx = Effects.info("new_year").make(g); val c = Ctx(g, pal = Palette.byId("festival"))
            val f = fx.frame(c)
            var checked = 0
            for (col in 0 until NUM_PROFILES) for (r in 0 until g.rows) {
                val fy = (g.y[r] - 0.16f) / 0.72f * 7f
                if (fy < 0.1f || fy > 6.9f || abs(fy - fy.toInt() - 0.5f) > 0.4f) continue
                val on = NewYearCountdown.pixel(5, if (col < 6) col else col - 6, 6 - fy.toInt())
                val v = f.d[f.idx(col, r)]
                if (on) assertTrue("col $col row $r should be lit", v > 0.4f) else assertTrue("col $col row $r should be dark", v < 0.2f)
                checked++
            }
            assertTrue(checked > 100)
            // the engine switches to it by itself, whatever the mode, and lets go after the fireworks
            val eng = ShowEngine(AppConfig()); val st = ShowState(mode = Mode.CHALET)
            now = at(2026, java.util.Calendar.DECEMBER, 31, 23, 59, 40)
            repeat(30) { assertFalse(eng.step(1f / 30f, AudioFeatures(), st).effectName.contains("Revelion")) }
            now = at(2026, java.util.Calendar.DECEMBER, 31, 23, 59, 52)
            var name = ""; repeat(30) { name = eng.step(1f / 30f, AudioFeatures(), st).effectName }
            assertTrue(name, name.contains("Revelion"))
            now = at(2027, java.util.Calendar.JANUARY, 1, 0, 0, 2)
            var lit = 0f; repeat(60) { val fr = eng.step(1f / 30f, AudioFeatures(), st); for (v in fr.preview.d) lit += v }
            assertTrue(lit > 100f)
            now = at(2027, java.util.Calendar.JANUARY, 1, 0, 5, 0)
            repeat(30) { name = eng.step(1f / 30f, AudioFeatures(), st).effectName }
            assertFalse(name, name.contains("Revelion"))
        } finally { WallClock.now = keep }
    }

    // ------------------------------------------------------------------ Party Studio: SOLORAY 100W + freeDMX AP
    @Test fun solorayProfileFollowsThePrintedManual() {
        val cfg = AppConfig()
        assertEquals(listOf(1, 14), cfg.fixtures.map { it.address })               // 13 channels each: 001 and 014
        assertEquals(listOf(-1, 1), cfg.fixtures.map { it.side })
        val p = cfg.profile(SOLORAY_ID)!!
        assertEquals(13, p.channels); assertEquals(540f, p.panRangeDeg, 0f); assertEquals(270f, p.tiltRangeDeg, 0f)
        // the channel numbers as printed in "Channel description: 13"
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13),
            listOf(p.pan, p.panFine, p.tilt, p.tiltFine, p.speed, p.dimmer, p.shutter, p.color, p.gobo, p.prism, p.ring, p.reset))
        assertEquals(mapOf(12 to 0), p.extra)                                      // macro 0–49: DMX control
        assertTrue(p.ready); assertTrue(p.verified); assertFalse(p.simulated)
        assertEquals(0, p.speedFastest); assertEquals(255, p.speedSlowest)           // "speed from fast to slow"
        // every value sits inside the range the manual gives for it
        fun inside(slots: List<WheelSlot>, ranges: List<IntRange>) { assertEquals(ranges.size, slots.size); for ((s, r) in slots.zip(ranges)) assertTrue("${s.name} ${s.dmx} !in $r", s.dmx in r) }
        inside(p.colors, listOf(0..12) + List(9) { 13 + it * 13..minOf(127, 25 + it * 13) })
        inside(p.gobos, listOf(0..10) + List(13) { 11 + it * 9..19 + it * 9 })
        inside(p.prisms, listOf(0..7, 8..127, 128..255))
        inside(p.rings, listOf(0..7, 8..18, 19..29, 30..40, 41..51, 52..62, 63..73, 74..79))
        assertTrue(p.resetValue in 241..255 && p.resetHoldS >= 5f)
        // the manual does not say which colour "Color 1…9" is: until the owner names them the beam stays white
        assertEquals(9, p.colors.count { it.name.startsWith(SOLORAY_COLOR_PREFIX) })
        val dmx = ByteArray(512); val fx = cfg.fixtures[1]; fun ch(c: Int) = dmx[fx.address - 1 + c - 1].toInt() and 0xFF
        FixtureDmx.encode(fx, p, HeadState(dimmer = 0.5f, rgb = 0xFF0000, gobo = 3, prism = 2, ring = 0xFF0000), dmx, strobeOk = false, master = 1f)
        assertEquals(128, ch(1))                                                    // pan centre 270° of 540°
        assertEquals(128, ch(6)); assertEquals(0, ch(7)); assertEquals(6, ch(8))
        assertEquals(33, ch(9)); assertEquals(160, ch(10)); assertEquals(13, ch(11)); assertEquals(0, ch(12)); assertEquals(0, ch(13))
        val named = p.copy(colors = p.colors.mapIndexed { i, c -> if (i == 3) c.copy(name = "Roșu", rgb = 0xFF2010) else c })
        FixtureDmx.encode(fx, named, HeadState(dimmer = 0.5f, rgb = 0xFF0000), dmx, strobeOk = false, master = 1f)
        assertEquals(45, ch(8))
        FixtureDmx.encode(fx, p, HeadState(dimmer = 0.5f, strobe = 1f), dmx, strobeOk = true, master = 1f)
        assertEquals(255, ch(7))
        // the show drives both heads, inside the manual's DMX ranges: no automatic wheel rotation, no macro, never a reset
        val eng = ShowEngine(cfg.copy(dmxNode = cfg.dmxNode.copy(enabled = true, ip = "192.168.68.120")))
        val pans = HashSet<Int>(); var lit = 0
        repeat(30 * 60) {
            val fr = eng.step(1f / 30f, AudioFeatures(), ShowState(mode = Mode.PARTY, noMusic = true))
            val out = fr.dmxOut!!
            for (f in cfg.fixtures) {
                fun v(c: Int) = out[f.address - 1 + c - 1].toInt() and 0xFF
                pans += v(1); if (v(6) > 0) lit++
                assertTrue(v(6) <= (0.8f * 255).toInt() + 1); assertEquals(0, v(7))
                assertTrue(v(8) <= 127); assertTrue(v(9) <= 127); assertTrue(v(11) <= 79)
                assertEquals(0, v(12)); assertTrue(v(13) <= 240)
            }
        }
        assertTrue("pan values ${pans.size}", pans.size > 10); assertTrue(lit > 100)
        // an installation updated from 2.0, where the profile had no table, gets the printed one; an edited table stays
        val empty = FixtureProfile(SOLORAY_ID, "Fractal Lights SOLORAY 100W (13 canale)", 13, panRangeDeg = 540f, tiltRangeDeg = 270f)
        val up = sanitize(AppConfig(fixtureProfiles = listOf(empty, simHeadProfile(), genericDimmerProfile())))
        assertEquals(soloray100Profile(), up.profile(SOLORAY_ID))
        assertEquals(named, sanitize(AppConfig(fixtureProfiles = listOf(named))).profile(SOLORAY_ID))
    }

    @Test fun simulatedHeadIsGeneratedButNeverTransmitted() {
        val cfg = simCfg(); val eng = ShowEngine(cfg)
        var seen = false
        repeat(30 * 20) {
            val fr = eng.step(1f / 30f, AudioFeatures(), ShowState(mode = Mode.PARTY, noMusic = true))
            if (fr.dmx.any { it.toInt() != 0 }) seen = true
            assertTrue(fr.dmxOut!!.all { it.toInt() == 0 })
        }
        assertTrue(seen)
        assertNull(ShowEngine(simCfg(node = false)).step(1f / 30f, AudioFeatures(), ShowState()).dmxOut)
        assertNull(ShowEngine(simCfg(node = false)).blackoutFrames().second)
    }

    @Test fun everyFunctionOfAHeadIsEncodedFromItsProfile() {
        val cfg = simCfg(); val fx = cfg.fixtures[0].copy(focus = 0.25f); val p = cfg.profile(SIM_HEAD_ID)!!
        fun at(ch: Int, d: ByteArray) = d[fx.address - 1 + ch - 1].toInt() and 0xFF
        val d = ByteArray(512)
        FixtureDmx.encode(fx, p, HeadState(dimmer = 1f, rgb = 0xFF0000, gobo = 3, prism = 2, ring = 0x0000FF, speed = 0.5f), d, strobeOk = true, master = 1f, cap = 0.6f)
        assertEquals((0.6f * 255).toInt(), at(p.dimmer, d))                         // the installation's ceiling wins over the fixture's 80 %
        assertEquals(p.colors.first { it.name == "Roșu" }.dmx, at(p.color, d))
        assertEquals(p.gobos[3].dmx, at(p.gobo, d)); assertEquals(p.prisms[2].dmx, at(p.prism, d))
        assertEquals(64, at(p.focus, d))                                            // the focus calibrated for the fixture
        assertEquals(p.rings.first { it.name == "Albastru" }.dmx, at(p.ring, d))
        assertEquals(128, at(p.speed, d)); assertEquals(p.shutterOpen, at(p.shutter, d))
        assertEquals(0, at(p.reset, d))                                             // a show never touches the reset channel
        FixtureDmx.encode(fx, p, HeadState(dimmer = 1f, focus = 1f, ring = 0), d, strobeOk = false, master = 1f)
        assertEquals(255, at(p.focus, d)); assertEquals(p.rings[0].dmx, at(p.ring, d)); assertEquals(p.prisms[0].dmx, at(p.prism, d))
        // a protected zone (the sofas): the beam goes dark while it crosses it
        val guarded = fx.copy(avoid = Zone(-0.2f, -1f, 0.2f, -0.4f))
        FixtureDmx.encode(guarded, p, HeadState(px = 0f, py = -0.7f, dimmer = 1f), d, strobeOk = false, master = 1f)
        assertEquals(0, at(p.dimmer, d)); assertEquals(p.shutterClosed, at(p.shutter, d))
        FixtureDmx.encode(guarded, p, HeadState(px = 0.6f, py = -0.7f, dimmer = 1f), d, strobeOk = false, master = 1f)
        assertTrue(at(p.dimmer, d) > 0)
        // colour mixing fixtures (wash, PAR) and an RGB ring are only data in a profile
        val wash = FixtureProfile("w", "Wash", 6, dimmer = 1, red = 2, green = 3, blue = 4, ringR = 5, kind = "wash")
        assertTrue(wash.ready)
        val w = ByteArray(512)
        FixtureDmx.encode(FixtureCfg("w", "w", address = 101, maxDimmer = 1f), wash, HeadState(dimmer = 1f, rgb = 0x204080, ring = 0xFF0000), w, false, 0.5f)
        assertEquals(listOf(128, 0x20, 0x40, 0x80, 128), (100..104).map { w[it].toInt() and 0xFF })
    }

    @Test fun maxHeadIntensityIsACeilingForEveryMode() {
        val base = simCfg(); val cfg = base.copy(safety = base.safety.copy(maxHeadDimmer = 0.4f))
        val p = cfg.profile(SIM_HEAD_ID)!!; val eng = ShowEngine(cfg)
        var max = 0
        val st = ShowState(mode = Mode.DJ, djProgram = MhProgram.MANUAL, manual = listOf(HeadManual(dimmer = 1f), HeadManual(dimmer = 1f)))
        repeat(90) { val fr = eng.step(1f / 30f, AudioFeatures(), st); for (fx in cfg.fixtures) max = maxOf(max, fr.dmx[fx.address - 1 + p.dimmer - 1].toInt() and 0xFF) }
        assertEquals((0.4f * 255).toInt(), max)
    }

    @Test fun studioPresetsMapOntoTheOneEngine() {
        for (pr in StudioPreset.entries) assertEquals(pr, StudioPreset.of(pr.apply(ShowState())))
        assertEquals(listOf("RELAX", "LOUNGE", "PARTY", "DISCO", "MANUAL", "OFF"), StudioPreset.entries.map { it.name })
        assertEquals(Mode.CHALET, StudioPreset.RELAX.apply(ShowState()).mode)
        assertTrue(StudioPreset.OFF.apply(ShowState()).blackout)
        assertEquals("auto", StudioPreset.PARTY.apply(ShowState(partyStyle = "disco")).partyStyle)
        assertEquals("techno", StudioPreset.PARTY.apply(ShowState(partyStyle = "techno")).partyStyle)
        // Disco is a full Party style: every effect it names exists
        val disco = Party.STYLES.first { it.id == "disco" }
        assertEquals("disco", disco.heads)
        for ((sec, pool) in disco.pools) for (id in pool) assertTrue("$sec: $id", Effects.ALL.any { it.id == id })
        for (pal in disco.palettes) assertTrue(pal, Palette.ALL.any { it.id == pal })
    }

    private fun headsRun(st: ShowState, seconds: Int, cfg: AppConfig = simCfg(), audio: (Int) -> AudioFeatures = { AudioFeatures() }, each: (EngineFrame, Int) -> Unit) {
        val eng = ShowEngine(cfg)
        repeat(30 * seconds) { i -> each(eng.step(1f / 30f, audio(i), st), i) }
    }

    @Test fun relaxLoungeAndOffBehaveAsTheOwnerAsked() {
        val cfg = simCfg(); val p = cfg.profile(SIM_HEAD_ID)!!
        fun dim(fr: EngineFrame, k: Int = 0) = fr.dmx[cfg.fixtures[k].address - 1 + p.dimmer - 1].toInt() and 0xFF
        // Relax: warm wall, heads dark
        headsRun(StudioPreset.RELAX.apply(ShowState()), 5) { fr, _ -> assertEquals(0, dim(fr)); assertEquals(p.shutterClosed, fr.dmx[cfg.fixtures[0].address - 1 + p.shutter - 1].toInt() and 0xFF) }
        // Lounge: 15–30 %, slow, always a gobo, never the prism, never a strobe
        var maxD = 0; val gobos = HashSet<Int>(); var maxStep = 0f; var lastX = 0f; var lit = 0
        headsRun(StudioPreset.LOUNGE.apply(ShowState(strobe = true)), 120) { fr, i ->
            if (i > 60) { maxD = maxOf(maxD, dim(fr)); if (dim(fr) > 0) { lit++; gobos += fr.heads[0].gobo }; maxStep = maxOf(maxStep, abs(fr.heads[0].px - lastX)) }
            lastX = fr.heads[0].px
            assertEquals(0, fr.heads[0].prism); assertEquals(0f, fr.heads[0].strobe, 0f)
            assertTrue("a colour, never black", fr.heads.all { h -> maxOf(h.rgb shr 16 and 255, h.rgb shr 8 and 255, h.rgb and 255) == 255 })
        }
        assertTrue("lounge dimmer $maxD", maxD in (0.15f * 255).toInt()..(0.30f * 255 + 1).toInt())
        assertTrue(lit > 30 * 100); assertFalse("a pattern, not the open beam: $gobos", 0 in gobos)
        assertTrue("slow: $maxStep per frame", maxStep < 0.035f)
        for (pal in Palette.ALL) for (k in 0..20) assertTrue(pal.id, brightRgb(litColour(pal, k / 20f)) != 0)
        // Off: everything dark through DMX, the heads keep their place
        var fr0: EngineFrame? = null
        headsRun(StudioPreset.OFF.apply(ShowState(mode = Mode.PARTY, noMusic = true)), 4) { fr, _ -> fr0 = fr }
        assertEquals(0, dim(fr0!!)); assertEquals(0, dim(fr0!!, 1)); assertTrue(fr0!!.universes.all { u -> u.all { it.toInt() == 0 } })
    }

    @Test fun partyAndDiscoChangeLooksOnPhrasesNotOnEveryBeat() {
        val cfg = simCfg(); val p = cfg.profile(SIM_HEAD_ID)!!
        // counted where it matters: every change is a turn of the real colour / gobo wheel
        fun run(st: ShowState): Triple<Int, Int, Set<MhProgram>> {
            var colours = 0; var gobos = 0; var lastC = -1; var lastG = -1; val progs = HashSet<MhProgram>()
            headsRun(st, 240, cfg) { fr, _ ->
                val c = fr.dmx[p.color - 1].toInt() and 0xFF; val g = fr.dmx[p.gobo - 1].toInt() and 0xFF
                if (c != lastC) { colours++; lastC = c }; if (g != lastG) { gobos++; lastG = g }
                progs += fr.program
            }
            return Triple(colours, gobos, progs)
        }
        val beats = 240 * 2                                                         // 120 BPM
        val (pc, pg, pp) = run(ShowState(mode = Mode.PARTY, noMusic = true, virtualBpm = 120f, partyStyle = "club"))
        assertTrue("party colours $pc", pc in beats / 32..beats / 4); assertTrue("party gobos $pg", pg in beats / 64..beats / 8); assertTrue("$pp", pp.size >= 4)
        val (dc, dg, dp) = run(ShowState(mode = Mode.PARTY, noMusic = true, virtualBpm = 120f, partyStyle = "disco"))
        assertTrue("disco colours $dc", dc in beats / 32..beats / 3); assertTrue("disco gobos $dg vs $pg", dg in pg..beats / 4)
        assertFalse("disco never jumps at random: $dp", MhProgram.RANDOM in dp); assertTrue("$dp", dp.size >= 3)
        // the prism comes in Disco, and in Party only for the big moments
        var prism = 0; var frames = 0
        headsRun(ShowState(mode = Mode.PARTY, noMusic = true, virtualBpm = 120f, partyStyle = "disco"), 120) { fr, _ -> frames++; if (fr.heads[0].prism > 0) prism++ }
        assertTrue("disco prism $prism of $frames", prism in frames / 10..frames * 9 / 10)
        // the colours picked by hand are the ones both the wall and the heads use
        val names = HashSet<String>()
        headsRun(ShowState(mode = Mode.PARTY, noMusic = true, partyPalette = "ice"), 30) { fr, _ -> names += fr.effectName }
        assertTrue(names.isNotEmpty())
    }

    @Test fun mirroredAndComplementaryMovesAndTheManualConsole() {
        // symmetric programs mirror the two heads around the middle of the room
        headsRun(ShowState(mode = Mode.DJ, djProgram = MhProgram.SYM_SWEEP), 20) { fr, i -> if (i > 30) { assertEquals(-fr.heads[0].px, fr.heads[1].px, 1e-3f); assertEquals(fr.heads[0].rgb, fr.heads[1].rgb) } }
        // complementary: same direction; since 3.5 both wear the colour of the wall, which is the same on both sides here
        var same = 0; var all = 0
        headsRun(ShowState(mode = Mode.DJ, djProgram = MhProgram.PARALLEL), 20) { fr, i -> if (i > 30) { assertEquals(fr.heads[0].px, fr.heads[1].px, 1e-3f); all++; if (fr.heads[0].rgb == fr.heads[1].rgb) same++ } }
        assertTrue("$same of $all", same > all * 9 / 10)
        // by hand: each head on its own
        val cfg = simCfg(); val p = cfg.profile(SIM_HEAD_ID)!!
        val st = ShowState(mode = Mode.DJ, djProgram = MhProgram.MANUAL, manual = listOf(
            HeadManual(x = -0.8f, y = 0.5f, dimmer = 0.5f, color = 0x20FF30, gobo = 4, prism = 1, focus = 0.8f, ring = 0xFF0000, speed = 0.25f),
            HeadManual(x = 0.3f, y = -0.2f, dimmer = 0f)))
        var last: EngineFrame? = null
        headsRun(st, 6, cfg) { fr, _ -> last = fr }
        val fr = last!!; fun at(k: Int, ch: Int) = fr.dmx[cfg.fixtures[k].address - 1 + ch - 1].toInt() and 0xFF
        assertEquals(-0.8f, fr.heads[0].px, 0.01f); assertEquals(0.5f, fr.heads[0].py, 0.01f); assertEquals(0.3f, fr.heads[1].px, 0.01f)
        assertEquals(127.5f, at(0, p.dimmer).toFloat(), 1f); assertEquals(0, at(1, p.dimmer))
        assertEquals(p.colors.first { it.name == "Verde" }.dmx, at(0, p.color)); assertEquals(p.gobos[4].dmx, at(0, p.gobo)); assertEquals(p.prisms[1].dmx, at(0, p.prism))
        assertEquals(204, at(0, p.focus)); assertEquals(p.rings.first { it.name == "Roșu" }.dmx, at(0, p.ring)); assertEquals(191, at(0, p.speed))
        // the tour walks through the places saved at calibration
        val places = listOf(SavedPos("Tavan", 0.1f, 0.9f), SavedPos("Perete", -0.7f, 0.2f), SavedPos("Podea", 0.4f, -0.8f))
        val toured = cfg.copy(fixtures = cfg.fixtures.map { it.copy(positions = places) })
        val reached = HashSet<String>()
        headsRun(ShowState(mode = Mode.DJ, djProgram = MhProgram.TOUR, noMusic = true, virtualBpm = 120f), 40, toured) { f, _ ->
            places.firstOrNull { abs(it.x - f.heads[0].px) < 0.05f && abs(it.y - f.heads[0].py) < 0.05f }?.let { reached += it.name } }
        assertEquals(setOf("Tavan", "Perete", "Podea"), reached)
    }

    @Test fun artNetAddressFixtureRolesAndTheUpdateFromTheOldTemplate() {
        // freeDMX AP: Net 0, Subnet 0, Universe 0 from the factory
        assertEquals(0, DmxNodeCfg().universe)
        val n = DmxNodeCfg().withAddress(net = 1, subnet = 2, uni = 3)
        assertEquals(0x123, n.universe); assertEquals(listOf(1, 2, 3), listOf(n.net, n.subnet, n.uni))
        val pkt = ArtNet.dmx(n.universe, ByteArray(512), 1)
        assertEquals(0x23, pkt[14].toInt() and 0xFF); assertEquals(1, pkt[15].toInt()); assertEquals(18 + 512, pkt.size)
        // a channel has one function and a function one channel
        var p = FixtureRoles.assign(soloray100Profile(), 1, "pan")
        p = FixtureRoles.assign(p, 2, "pan"); assertEquals(2, p.pan); assertNull(FixtureRoles.of(p, 1))
        p = FixtureRoles.assign(p, 2, "tilt"); assertEquals(0, p.pan); assertEquals(2, p.tilt)
        p = FixtureRoles.assign(p, 2, null); assertEquals(0, p.tilt)
        // the untouched Panther template of the versions up to 1.10 becomes the two SOLORAY at 001 and 014
        val old = AppConfig(version = 3, fixtureProfiles = listOf(panther40Profile(), genericDimmerProfile()),
            fixtures = listOf(FixtureCfg("Moving Head stânga", "beamz_panther40_11ch", address = 1), FixtureCfg("Moving Head dreapta", "beamz_panther40_11ch", address = 12, side = 1)))
        val up = sanitize(old)
        assertEquals(7, up.version); assertEquals(listOf(1, 14), up.fixtures.map { it.address }); assertTrue(up.fixtures.all { it.profileId == SOLORAY_ID })
        assertNull(up.profile("beamz_panther40_11ch")); assertNotNull(up.profile(SIM_HEAD_ID)); assertTrue(up.profile(SIM_HEAD_ID)!!.simulated)
        // a profile the owner had verified himself is kept
        val kept = sanitize(old.copy(fixtureProfiles = listOf(panther40Profile().copy(verified = true), genericDimmerProfile())))
        assertTrue(kept.fixtures.all { it.profileId == "beamz_panther40_11ch" }); assertEquals(12, kept.fixtures[1].address)
        // scenes saved from the manual console travel with the configuration
        val withScene = AppConfig().copy(userScenes = listOf(UserScene("Seara", heads = listOf(HeadManual(x = 0.5f, gobo = 2)))))
        assertEquals(withScene, configFromJson(withScene.toJson()))
    }
}
