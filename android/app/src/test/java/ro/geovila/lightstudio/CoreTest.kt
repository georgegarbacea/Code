package ro.geovila.lightstudio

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
        var cfg = AppConfig(); cfg = cfg.copy(dmxNode = cfg.dmxNode.copy(enabled = true, ip = "192.168.68.120"))
        val eng = ShowEngine(cfg); val an = AudioAnalyzer(44100, 512); val syn = DemoSynth(44100); val buf = FloatArray(1470)
        val st = ShowState(mode = Mode.PARTY)
        val effects = HashSet<String>(); val programs = HashSet<MhProgram>(); val sections = HashSet<String>()
        var standby = false; var headMoved = false; var maxDim = 0
        val fx = cfg.fixtures[0]
        repeat(30 * 146) {
            syn.render(buf); an.process(buf)
            val fr = eng.step(1f / 30f, an.features, st)
            effects += fr.effectName; programs += fr.program; sections += fr.section; standby = standby || fr.standby
            val dmx = fr.dmx!!
            if (abs(fr.heads[0].px) > 0.3f) headMoved = true
            maxDim = maxOf(maxDim, dmx[fx.address - 1 + 8 - 1].toInt() and 0xFF)
            assertEquals(8, fr.universes.size)
        }
        assertTrue("effects $effects", effects.size >= 6)
        assertTrue("programs $programs", programs.size >= 3)
        assertTrue("sections $sections", "drop" in sections)
        assertTrue(standby); assertTrue(headMoved)
        assertTrue("dimmer capped by maxDimmer", maxDim in 1..(0.8f * 255 * 0.7f + 2).toInt())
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
        var cfg = AppConfig(); cfg = cfg.copy(dmxNode = cfg.dmxNode.copy(enabled = true, ip = "192.168.68.120"))
        val eng = ShowEngine(cfg); val st = ShowState(mode = Mode.PARTY, noMusic = true, virtualBpm = 120f)
        val effects = HashSet<String>(); val styles = HashSet<String>(); val sections = HashSet<String>(); val programs = HashSet<MhProgram>()
        var lit = 0f; var maxDim = 0; var bpm = 0f
        val fx = cfg.fixtures[0]; val p = cfg.profile(fx.profileId)!!
        repeat(30 * 200) {
            val fr = eng.step(1f / 30f, AudioFeatures(), st)
            effects += fr.effectName; styles += fr.styleName; sections += fr.section; programs += fr.program; bpm = fr.audio.bpm
            assertFalse(fr.standby)
            for (v in fr.preview.d) lit += v
            maxDim = maxOf(maxDim, fr.dmx!![fx.address - 1 + p.dimmer - 1].toInt() and 0xFF)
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
        val cfg = AppConfig(); val fx = cfg.fixtures[0]; val p = cfg.profile(fx.profileId)!!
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

    @Test fun relaxAndChristmasStyles() {
        assertEquals(120, Effects.ALL.size)
        val relax = Party.style("relax"); val xmas = Party.style("xmas")
        assertTrue(relax.soft); assertFalse(xmas.soft)
        // the relaxing style never reaches for the hard party effects, whatever the music does
        for (pool in relax.pools.values) for (id in pool) assertTrue(id, "calm" in Effects.info(id).tags && !Effects.info(id).strobe)
        assertTrue(Party.ROTATION.none { it.id == "xmas" || it.id == "bday" } && Party.ROTATION.any { it.id == "relax" })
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
        assertEquals(fixed, pos(up)); assertEquals(3, up.version)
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
}
