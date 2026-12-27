package ro.geovila.lightstudio

import org.junit.Assert.*
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.exp

/** The colours of a learned song, and those (and the patterns) that are picked for the heads by hand. */
class SongColoursTest {
    private val dt = 1f / 60f
    private val wheel = listOf(0xFFFFFF, 0xFF2010, 0xFF8010, 0xFFE020, 0x20FF30, 0x20E0FF, 0x2040FF, 0xA020FF, 0xFF30C0, 0xFF60A0)
    private fun named(c: AppConfig = installedConfig()) = c.copy(fixtureProfiles = c.fixtureProfiles.map { p -> if (p.id != SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> s.copy(name = "F$i", rgb = wheel[i % wheel.size]) }) })
    private fun audio(t: Float, strong: Boolean = true, silent: Boolean = false): AudioFeatures { val bt = t * 2.1f; val b = bt.toInt(); val ph = bt - b; val hit = exp(-ph * 5f)
        return if (silent) AudioFeatures(t = t, silent = true, silenceS = t) else AudioFeatures(t = t, level = 0.8f, bass = if (strong) 0.4f + 0.5f * hit else 0.15f, sub = if (strong) hit else 0f, mid = 0.5f, high = 0.4f, onset = hit, bpm = 126f, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = if (strong) b else 0,
            energy = if (strong) 0.85f else 0.35f, energyLong = 0.7f, silent = false, silenceS = 0f, note = b * 5 % 12, noteHeight = 0.5f, noteSure = 0.6f) }
    /** How much of the light is warm (red against blue and green), and how white it is. */
    private fun look(f: EngineFrame): Triple<Float, Float, Float> { var warm = 0f; var sat = 0f; var sum = 0f; val d = f.preview.d
        for (i in 0 until d.size / 3) { val r = d[i * 3]; val g = d[i * 3 + 1]; val b = d[i * 3 + 2]; val m = maxOf(r, g, b); if (m < 0.004f) continue; sum += m; val s = (m - minOf(r, g, b)); sat += s; if (r >= m - 1e-4f) warm += m }
        return if (sum <= 0f) Triple(0f, 0f, 0f) else Triple(warm / sum, sat / sum, sum) }

    @Test fun theSongWearsItsOwnColours() {
        val beats = List(400) { it / 2.1f }; val drop = beats[100]
        val song = LearnedSong("x", List(1000) { it }, 126f, listOf(SongPlace(0f, "VERSE"), SongPlace(beats[42], "CHORUS"), SongPlace(beats[84], "BUILD"), SongPlace(drop, "DROP"), SongPlace(beats[132], "BREAK")), listOf(drop), beats)
        val jobs = ArrayList<() -> String>()
        for (colours in SongColours.ALL) for (style in listOf("sync", "ai", "club")) jobs += { val e = ShowEngine(named()); val s = song.copy(colours = colours.id); var fired = false
            val st = if (style == "sync") Duos.byId(Duos.SYNC)!!.apply(ShowState()) else ShowState(mode = Mode.PARTY, partyStyle = style)
            var verse = 0f; var vn = 0; var chorus = 0f; var cn = 0; var white = 1f; var beam = 0; var beamN = 0; var later = 0; var rightV = 0; var rightC = 0; var hv = 0; var hc = 0
            repeat((60 * beats[140]).toInt()) { i -> val t = i * dt; val now = !fired && t >= drop - 1e-3f; if (now) fired = true
                e.song = SongCue(s, t, s.partAt(t), s.partAt(t) != s.partAt(t - dt), if (!fired) drop - t else -1f, if (fired) t - drop else -1f, now)
                val f = e.step(dt, audio(t, s.partAt(t) != SongPart.BREAK), st); val (w, sat, sum) = look(f); val h = f.heads[0]; val hw = (h.rgb shr 16 and 255) > (h.rgb and 255)
                if (t in beats[8]..beats[41] && sum > 0f) { verse += w; vn++; if (h.dimmer > 0.2f && h.rgb != 0xFFFFFF) { hv++; if (!hw) rightV++ } }
                if (t in beats[46]..beats[83] && sum > 0f) { chorus += w; cn++; if (h.dimmer > 0.2f && h.rgb != 0xFFFFFF) { hc++; if (hw) rightC++ } }
                if (t in drop + 0.05f..drop + 0.25f) { white = minOf(white, 1f - sat); if (h.dimmer > 0.3f) { beamN++; if (h.rgb == 0xFFFFFF) beam++ } }
                if (t in drop + 2.5f..drop + 8f && h.dimmer > 0.2f && h.rgb != 0xFFFFFF) later++ }
            val ok = verse / vn < 0.15f && chorus / cn > 0.85f && white > 0.7f && beamN > 0 && beam == beamN && later > 20 && rightV > hv * 0.85f && rightC > hc * 0.85f
            "LEARN colours ${colours.id} $style warm in the verse ${"%.2f".format(verse / vn)} chorus ${"%.2f".format(chorus / cn)} white at the drop ${"%.2f".format(white)} beam $beam of $beamN, back $later, heads right $rightV of $hv, $rightC of $hc ${if (ok) "ok" else "WRONG"}" }
        val said = jobs.parallelStream().map { it() }.toList(); said.forEach { println(it) }; assertTrue(said.filter { it.endsWith("WRONG") }.joinToString("\n"), said.none { it.endsWith("WRONG") })
    }

    @Test fun whatIsPickedByHandStays() {
        val s = LearnedSong("x", List(1000) { it }, 126f, listOf(SongPlace(0f, "VERSE")), listOf(60f)); fun cue(t: Float) = SongCue(s, t, SongPart.VERSE, false, -1f, -1f, false)
        fun palette(song: LearnedSong, st: ShowState): String { val e = ShowEngine(named()); var id = ""; repeat(300) { i -> e.song = cue(i * dt).let { c -> SongCue(song, c.t, c.part, false, -1f, -1f, false) }; id = e.step(dt, audio(i * dt), st).paletteId }; return id }
        assertTrue(palette(s, ShowState(mode = Mode.PARTY, partyStyle = "club")).startsWith("song_")); assertEquals("emerald", palette(s, ShowState(mode = Mode.PARTY, partyStyle = "club", partyPalette = "emerald")))
        assertFalse(palette(s.copy(colours = SongColours.NONE), ShowState(mode = Mode.PARTY, partyStyle = "club")).startsWith("song_")); assertEquals("fire", palette(s, Duos.byId("fire")!!.apply(ShowState())))
        assertEquals("ocean", palette(s, Duos.byId(Duos.SYNC)!!.apply(ShowState()).copy(djPalette = "ocean"))); assertEquals("xmas", palette(s, ShowState(mode = Mode.PARTY, partyStyle = "xmas")))
        // every new song gets another set, one that was learned before 3.19 has one too
        val book = ArrayList<LearnedSong>(); repeat(6) { book += s.copy(name = "S$it", colours = SongColours.fresh(book)) }; assertEquals(6, book.map { it.colours }.toSet().size); assertNotNull(s.dress)
        for (c in SongColours.ALL) for (p in SongPart.entries) assertEquals(c.at(p).id, Palette.byId(c.at(p).id).id)
        assertEquals(book[3], ConfigJson.decodeFromString(LearnedSong.serializer(), ConfigJson.encodeToString(LearnedSong.serializer(), book[3])))
    }

    @Test fun theHeadsWearWhatWasPickedForThem() {
        val looks = listOf(ShowState(mode = Mode.PARTY, partyStyle = "ai"), ShowState(mode = Mode.PARTY, partyStyle = "club", headFx = "circle"), Duos.byId(Duos.SYNC)!!.apply(ShowState()), Duos.byId("stage")!!.apply(ShowState()))
        for (st0 in looks) { val st = st0.copy(headColor = 0xFF2010, headColorR = 0x2040FF, headGobo = 5, headPrism = 1)
            for (guest in listOf(false, true)) { val e = ShowEngine(named().copy(guestMode = guest)); var n = 0; var right = 0; var ring = 0; var rings = 0
                repeat(60 * 12) { i -> val f = e.step(dt, audio(i * dt), st); if (i > 180) for (k in 0..1) { val h = f.heads[k]; val want = if (e.cfg.fixtures[k].side < 0) 0xFF2010 else 0x2040FF; n++
                    if (h.rgb == want && h.gobo == 5 && h.prism == 1) right++; if (h.ring != 0) { rings++; if (h.ring == FixtureDmx.fullBright(want)) ring++ } } }
                println("LEARN picked ${st0.partyStyle} ${st0.headFx} ${st0.duo} guest $guest: $right of $n, rings $ring of $rings")
                if (guest) assertTrue("$right", right < n / 2) else { assertEquals(n, right); assertEquals(rings, ring) } } }
        val e = ShowEngine(named()); val st = looks[2].copy(headRing = 0); repeat(600) { i -> val f = e.step(dt, audio(i * dt), st); assertTrue(f.heads.all { it.ring == 0 }) }
        val g = ShowEngine(named()); var other = 0; repeat(900) { i -> val f = g.step(dt, audio(i * dt), looks[3].copy(headPalette = "fire")); if (i > 200) for (h in f.heads) if (h.dimmer > 0.2f && (h.rgb and 255) > (h.rgb shr 16 and 255)) other++ }; assertEquals("a palette for the heads alone", 0, other)
    }

    /** To pick a colour or a pattern the heads stand still on the ceiling, lit, with or without music; dark on the way there and back. */
    @Test fun theHeadsShowWhatIsPicked() {
        val e = ShowEngine(named()); val st = ShowState(mode = Mode.PARTY, partyStyle = "ai", headColor = 0x20FF30, headColorR = 0x20FF30, headGobo = 7)
        repeat(300) { e.step(dt, audio(it * dt), st) }; e.pose = true; var lit = 0
        repeat(400) { i -> val f = e.step(dt, if (i < 200) audio(5f + i * dt) else audio(i * dt, silent = true), st); for (h in f.heads) { assertTrue(h.px == 0f && h.py == 0f); if (i * dt < 1f) assertEquals(0f, h.dimmer, 0f) else if (i * dt > 1.3f) { assertTrue("${h.dimmer}", h.dimmer > 0.99f); assertTrue(h.gobo == 7 && h.rgb == 0x20FF30); lit++ } } }
        for (quiet in listOf(Mode.CHALET, Mode.LOUNGE)) { val r = ShowEngine(named()); r.pose = true; var f = r.step(dt, audio(0f, silent = true), st.copy(mode = quiet)); repeat(120) { f = r.step(dt, audio(it * dt, silent = true), st.copy(mode = quiet)) }
            assertTrue("$quiet", f.heads.all { it.rgb == 0x20FF30 && it.gobo == 7 && it.dimmer > 0.99f }) }
        assertTrue(lit > 500); e.pose = false; repeat(60) { i -> val f = e.step(dt, audio(12f + i * dt), st); assertTrue(f.heads.all { it.dimmer == 0f && it.ring == 0 }) }
    }
}
