package ro.geovila.lightstudio

import ro.geovila.lightstudio.core.*
import java.io.File
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One part of a made-up song: what plays in it.  [bpm] = null keeps the tempo of the song. */
class LabPart(val name: String, val beats: Int, val kick: Float = 0f, val snare: Float = 0f, val hats: Float = 0f, val bass: Float = 0f, val pad: Float = 0.05f, val tune: Float = 0.08f, val riser: Float = 0f, val noise: Float = 0f, val claps: Float = 0f, val talk: Float = 0f, val thump: Float = 0f, val gain: Float = 1f, val bpm: Double? = null, val pattern: FloatArray = floatArrayOf(0f, 1f, 2f, 3f), val drop: Boolean = false)

/** Sound with a known truth: when the beats, the strokes of the drum and the drops are. */
class LabSong(val name: String, val bpm: Double, val parts: List<LabPart>, seed: Long = 5) {
    private val r = Random(seed); private val nz = Random(seed + 1); private val roots = List(8) { 43 + r.nextInt(12) }; private val mel = List(64) { if (r.nextFloat() < 0.75f) 60 + r.nextInt(24) else 0 }
    val beats = ArrayList<Float>(); val kicks = ArrayList<Float>(); val drops = ArrayList<Float>(); val from = ArrayList<Double>(); val seconds: Double
    init { var t = 0.0; for (p in parts) { from += t; val s = 60 / (p.bpm ?: bpm); if (p.drop) drops += t.toFloat(); for (b in 0 until p.beats) { beats += (t + b * s).toFloat(); if (p.kick > 0f) for (q in p.pattern) if (q.toInt() == b % 4) kicks += (t + (b + q % 1) * s).toFloat() }; t += p.beats * s }; seconds = t }
    fun partAt(t: Double) = parts[from.indexOfLast { it <= t }.coerceAtLeast(0)]
    private var lp = 0f; private var clapEnv = 0f
    private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)
    /** Samples have to be asked for in order. */
    fun at(t: Double): Float {
        if (t < 0 || t >= seconds) return 0f
        val i = from.indexOfLast { it <= t }; val p = parts[i]; val s = 60 / (p.bpm ?: bpm); val beat = (t - from[i]) / s; val b = beat % 4; val into = beat / p.beats; val root = roots[(beat / 4).toInt() % 8]; var v = 0.0; val n = nz.nextFloat() - 0.5f
        if (p.kick > 0f) for (q in p.pattern) { val a = ((b - q + 4) % 4) * s; if (a < 0.4) v += p.kick * sin(2 * PI * (45 * a + 60.0 / 30 * (1 - exp(-a * 30)))) * exp(-a * 9) }
        // a plucked bass that beats without anything below 80 Hz
        if (p.thump > 0f) { val a = beat % 1 * s; v += p.thump * sin(2 * PI * 105 * a) * exp(-a * 11) }
        if (p.bass > 0f) v += p.bass * sin(2 * PI * hz(root - 12) * t) * (if (p.kick > 0f && beat % 1 < 0.25) 0.3 else 1.0)
        if (p.pad > 0f) for (k in listOf(0, 4, 7)) v += p.pad * sin(2 * PI * hz(root + 12 + k) * t)
        val step = (beat * 2).toInt() % 64; if (p.tune > 0f && mel[step] > 0) for (h in 1..4) v += p.tune / h * sin(2 * PI * hz(mel[step]) * h * t) * exp(-(beat * 2 % 1) * 2)
        if (p.snare > 0f) v += p.snare * n * exp(-((beat + 1) % 2) * s * 14) * 1.6
        if (p.hats > 0f) v += p.hats * n * exp(-((beat * 2 + 1) % 2) * 4)
        if (p.riser > 0f) v += p.riser * into * n * (0.5 + 0.5 * exp(-((beat * (if (into > 0.5) 4 else 2)) % 1) * 4))
        if (p.noise > 0f) v += p.noise * n
        if (p.claps > 0f) { if (nz.nextFloat() < 40f / 44100f) clapEnv = 0.4f + 0.6f * nz.nextFloat(); clapEnv *= 0.9985f; v += p.claps * n * clapEnv * 3 }
        if (p.talk > 0f) { lp += (n - lp) * 0.12f; v += p.talk * (lp * 6 + 0.4 * sin(2 * PI * (130 + 25 * sin(t * 2.1)) * t)) * max(0.0, sin(t * 9.0) * sin(t * 1.3)) }
        return (v * 0.5 * p.gain).toFloat().coerceIn(-1f, 1f)
    }
}

/** What came out of a run: measured on the pictures and the DMX bytes themselves, not on what the show meant to do. */
class LabReport(val name: String) {
    var beatOk = 0f; var beatErr = 0f; var kickOk = 0f; var kickFalse = 0f; var dropOk = 0; var dropAll = 0; var dropFalse = 0; var lightErr = 0f; var lightLate = 0f; var lightSeen = 0f; var headErr = 0f
    var flashes = 0; var headFlashes = 0; var effects = LinkedHashSet<String>(); var families = HashSet<EffectFamily>(); var moves = LinkedHashSet<HeadMove>(); var accents = HashSet<String>(); var palettes = LinkedHashSet<String>(); var repetition = 0f; var changes = 0
    var fastTravel = 0f; val flashAt = ArrayList<Float>(); var lowShare = ""; var stepUs = 0f; var worstUs = 0f; var maxPan = 0f; var maxTilt = 0f; var travel = 0f; var turnsAMinute = 0f; var inEyes = 0; val curve = ArrayList<FloatArray>(); val sections = ArrayList<Pair<Float, Section>>(); val plans = ArrayList<String>(); var whiteShare = 0f; var ledPackets = 0L; var dmxFrames = 0L
    val dropTimes = ArrayList<Float>(); val log = StringBuilder(); var pictures = ArrayList<Pair<Float, FloatArray>>()
    fun line() = "%-22s beat %3.0f%% (±%2.0f ms) kick %3.0f%% (false %2.0f%%) drops %d/%d false %d | light %3.0f%% median %3.0f ms (%+.0f) heads %3.0f ms | flashes %d/%d | effects %d fam %d moves %d acc %d pal %d rep %2.0f | head %3.0f/%3.0f°/s travel %3.0f°/s eyes %d | %.0f µs".format(java.util.Locale.US,
        name, beatOk * 100, beatErr * 1000, kickOk * 100, kickFalse * 100, dropOk, dropAll, dropFalse, lightSeen * 100, lightErr * 1000, lightLate * 1000, headErr * 1000, flashes, headFlashes, effects.size, families.size, moves.size, accents.size, palettes.size, repetition, maxPan, maxTilt, travel, inEyes, stepUs)
}

/** Plays a song through the whole app – ear, director, wall, heads, DMX – without a phone, a wall or heads. */
object ReplayLab {
    const val DT = 1f / 60f
    init { ro.geovila.lightstudio.core.Evening.hour = { 12f } }          // the hour of the computer is nothing to the tests
    /** The heads as lively as up to 4.8, with the slider at its end; how the app comes, finely and slowly, is a matter of [FineHeadsTest]. */
    val lively = Sync2Settings(headsMove = 100)
    fun state(set: Sync2Settings = Sync2Settings()) = Duos.byId(Duos.SYNC2)!!.apply(ShowState(sync2 = set, brightness = 1f))

    fun run(song: LabSong, set: Sync2Settings = Sync2Settings(), seed: Int = 17, st: ShowState = state(set), cfg: AppConfig = installedConfig(), pictures: Boolean = false, taste: Taste = Taste()): LabReport =
        run(song.name, song.seconds, { song.at(it) }, song, seed, st, cfg, pictures, taste)

    /** The installation as it is once somebody has said which colour is where on the wheel. */
    fun named(): AppConfig = installedConfig().let { c -> val seen = intArrayOf(0xFFFFFF, 0xFF1000, 0xFF8A00, 0xFFE000, 0x00D040, 0x00C8FF, 0x0040FF, 0x8000FF, 0xFF30C0, 0xFFFFFF)
        c.copy(fixtureProfiles = c.fixtureProfiles.map { p -> if (p.id != SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> if (i == 0) s else s.copy(name = "c$i", rgb = seen[i % seen.size]) }) }) }

    /** The living room as it was measured: the wall close behind the heads, the ceiling, the panels, the table and the door; the dancers are spared. */
    fun mapped(c: AppConfig = named()): AppConfig { val base = measureTilt(c, SOLORAY_ID, 192f).copy(guardDance = true); val p = base.profile(base.fixtures[0].profileId)!!
        return base.copy(fixtures = base.fixtures.map { f -> val b = f.learnAt(RoomPlace.BACK, p, 270f, 141f); val s = if (b.invertTilt) 1f else -1f
            listOf(Triple(RoomPlace.CEILING, 10f, 30f), Triple(RoomPlace.PANEL, 25f, 25f), Triple(RoomPlace.TABLE, 45f, 50f), Triple(RoomPlace.DOOR, -35f, 68f)).fold(b) { q, (pl, turn, lean) -> q.learnAt(pl, p, q.panCenterDeg + turn * f.side, q.tiltCenterDeg + s * lean) } }) }

    /** Relative luminance, as the rule about flashes on screens has it: a tenth of it up and down again is one. */
    fun luminance(r: Float, g: Float, b: Float): Float = 0.2126f * r.coerceIn(0f, 1f).pow(2.2f) + 0.7152f * g.coerceIn(0f, 1f).pow(2.2f) + 0.0722f * b.coerceIn(0f, 1f).pow(2.2f)

    fun raw(f: File): FloatArray { val b = f.readBytes(); return FloatArray(b.size / 2) { ((b[2 * it].toInt() and 255) or (b[2 * it + 1].toInt() shl 8)).toShort() / 32768f } }

    fun run(name: String, seconds: Double, x: (Double) -> Float, truth: LabSong?, seed: Int, st: ShowState, cfg: AppConfig, pictures: Boolean, taste: Taste, from: Double = 0.0): LabReport {
        val rep = LabReport(name); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val e = ShowEngine(cfg, seed).also { it.taste = taste }; val buf = FloatArray(735); var k = 0L; val end = (seconds * 44100).toLong(); val two = st.duo == Duos.SYNC2
        val rises = ArrayList<FloatArray>(); val headUp = ArrayList<FloatArray>(); var prev: FloatArray? = null; val beatAt = ArrayList<Float>(); val kickAt = ArrayList<Float>(); var b0 = -1; var k0 = -1; val guards = List(4) { Flash(if (it < 2) 0.05f else 0.2f) }; val looks = List(2) { Flash(0.1f) }
        val pan = FloatArray(2); val tilt = FloatArray(2); val hd = FloatArray(2); val dir = IntArray(2); var turns = 0; val prof = cfg.profile(cfg.fixtures[0].profileId)!!; var us = 0L; var n = 0; var rep0 = 0f; var repN = 0; var plan: DropPlan? = null; var drops = 0; var last = Section.SILENCE; val fast = FloatArray(2); val low = ArrayList<Float>(); var white = 0f; var lit = 0f; var acc: FloatArray = FloatArray(8)
        while (k + 735 <= end) {
            for (i in buf.indices) buf[i] = x(from + (k + i) / 44100.0); k += 735; val t = k / 44100f; val a = an.process(buf); val t0 = System.nanoTime(); val f = e.step(DT, a, st); val d = System.nanoTime() - t0; n++; if (t > 3f) { us += d; rep.worstUs = max(rep.worstUs, d / 1000f) }
            if (a.beatCount != b0) { if (b0 >= 0) beatAt += t; b0 = a.beatCount }; 
            val kc = if (two) e.stage2.sense.strokes else a.kickCount; if (kc != k0) { if (k0 >= 0) kickAt += t; k0 = kc }
            val p = f.preview.d; val q = prev; var up = 0f; val half = FloatArray(2); val seen = FloatArray(2); for (i in p.indices step 3) { seen[if (i < p.size / 2) 0 else 1] += luminance(p[i], p[i + 1], p[i + 2]); val v = max(p[i], max(p[i + 1], p[i + 2])); if (q != null) up += max(0f, v * v - max(q[i], max(q[i + 1], q[i + 2])).let { it * it }); half[if (i < p.size / 2) 0 else 1] += v * v; lit += v; if (v > 0.15f && min(p[i], min(p[i + 1], p[i + 2])) > 0.8f * v) white += v }
            up /= p.size / 3; rises += floatArrayOf(t, up); prev = p.copyOf(); val w = (half[0] + half[1]) / (p.size / 3)
            val hv = f.heads.map { it.dimmer }; headUp += floatArrayOf(t, max(0f, hv[0] - hd[0]) + max(0f, hv.getOrElse(1) { 0f } - hd[1])); hd[0] = hv[0]; hd[1] = hv.getOrElse(1) { 0f }
            if (t > 2f) { guards[0].see(t, half[0] / (p.size / 6)); guards[1].see(t, half[1] / (p.size / 6)); guards[2].see(t, hd[0]); guards[3].see(t, hd[1]); for (h in 0..1) looks[h].see(t, seen[h] / (p.size / 6)) }
            for (i in 0..1) { val fx = cfg.fixtures[i]; val h = f.heads[i]; val (pa, ti) = FixtureDmx.angles(fx, prof, h.px, h.py); if (n > 60) { val vp = (pa - pan[i]) / DT; rep.maxPan = max(rep.maxPan, abs(vp)); rep.maxTilt = max(rep.maxTilt, abs(ti - tilt[i]) / DT); val way = hypot(pa - pan[i], ti - tilt[i]) / 2; rep.travel += way; if (a.energy > 0.55f && a.bass > 0.2f) fast[0] += way; val s = if (vp > 8f) 1 else if (vp < -8f) -1 else 0; if (s != 0) { if (dir[i] != 0 && s != dir[i]) turns++; dir[i] = s } }; pan[i] = pa; tilt[i] = ti
                if (h.dimmer > 0.01f && (inTheEyes(fx, prof, h.px, h.py) || cfg.guardDance && atTheDancers(fx, prof, h.px, h.py))) rep.inEyes++ }
            rep.ledPackets += f.universes.size; rep.dmxFrames++
            acc[0] += a.energy; acc[1] += sqrt(w); acc[2] += max(hd[0], hd[1]); acc[7] += 1f
            if (a.energy > 0.55f && a.bass > 0.2f) fast[1] += DT
            if (two) { val s = e.stage2; while (s.events.isNotEmpty()) { val x = s.events.removeFirst(); if (x.contains("BASS_") || x.contains("drop") || x.contains("section")) rep.log.append("%.2f %s ripe %.2f climbed %.2f pause %.1f low %.0f | ".format(t, x.replace("\"", ""), s.ripe, s.sense.climbed, s.bass.pause, s.sense.lowShare)) }; if (!a.silent) low += s.sense.lowShare; acc[3] += s.energy; rep.effects += s.base.effectId; rep.families += s.base.effectFamily; rep.moves += s.heads.move; rep.accents += s.kickForm.name; rep.accents += s.strongForm.name; rep.palettes += s.palette.id; rep.changes = s.changes
                if (s.drops != drops) { drops = s.drops; rep.dropTimes += t; rep.plans += s.plan!!.name }; if (s.form.now != last) { last = s.form.now; rep.sections += t to last }; if (n % 300 == 0 && t > 60f) { rep0 += s.memory.score; repN++ } }
            if (n % 900 == 0) { rep.curve += FloatArray(4) { acc[it] / acc[7] }; acc = FloatArray(8) }
            if (pictures && n % 20 == 0) rep.pictures += t to p.copyOf()
        }
        rep.fastTravel = fast[0] / max(0.1f, fast[1]); if (low.isNotEmpty()) { low.sort(); rep.lowShare = listOf(5, 25, 50, 75, 95).joinToString("/") { "%.0f".format(low[low.size * it / 100]) } }
        rep.stepUs = us / 1000f / n; rep.repetition = if (repN == 0) 0f else rep0 / repN; rep.flashes = maxOf(guards[0].most(), guards[1].most(), looks.maxOf { it.most() }); guards.forEach { rep.flashAt += it.worst() }; rep.headFlashes = max(guards[2].most(), guards[3].most()); rep.travel /= n * DT; rep.turnsAMinute = turns / 2f / (n * DT) * 60f; rep.whiteShare = white / max(1f, lit)
        fun List<Float>.near(t: Float) = minOfOrNull { abs(it - t) } ?: 9f
        if (truth != null) { val heardFrom = 8f
            val bs = truth.beats.filter { it > heardFrom && truth.partAt(it.toDouble()).let { p -> p.kick > 0.1f } }; val be = bs.map { beatAt.near(it) }.sorted(); if (be.isNotEmpty()) { rep.beatOk = be.count { it < 0.07f }.toFloat() / be.size; rep.beatErr = be[be.size / 2] }
            val ks = truth.kicks.filter { it > heardFrom }; if (ks.isNotEmpty()) { rep.kickOk = ks.count { kickAt.near(it) < 0.08f }.toFloat() / ks.size; val kh = kickAt.filter { it > heardFrom }; rep.kickFalse = if (kh.isEmpty()) 0f else kh.count { truth.kicks.near(it) > 0.1f }.toFloat() / kh.size
                fun hits(l: List<FloatArray>, least: Float): List<Float> { val o = ArrayList<Float>(); var j = 0; for (t in ks) { while (j < l.size && l[j][0] < t - 0.12f) j++; var best = least; var at = -9f; var i = j; while (i < l.size && l[i][0] < t + 0.2f) { if (l[i][1] > best) { best = l[i][1]; at = l[i][0] }; i++ }; if (at > 0f) o += at - t }; return o }
                val le = hits(rises, 0.008f); if (le.isNotEmpty()) { rep.lightSeen = le.size.toFloat() / ks.size; rep.lightErr = le.map { abs(it) }.sorted()[le.size / 2]; rep.lightLate = le.sorted()[le.size / 2] }; val he = hits(headUp, 0.08f); if (he.isNotEmpty()) rep.headErr = he.map { abs(it) }.sorted()[he.size / 2] }
            rep.dropAll = truth.drops.size; rep.dropOk = truth.drops.count { d -> rep.dropTimes.any { abs(it - d) < 0.7f } }; rep.dropFalse = rep.dropTimes.count { t -> truth.drops.none { abs(it - t) < 1.5f } } }
        return rep
    }
    class Flash(private val step: Float) { private val at = ArrayList<Float>(); private var lo = 1f; private var hi = 0f; private var up = false
        fun see(t: Float, v: Float) { if (up) { hi = max(hi, v); if (v < hi - step) { up = false; lo = v } } else { lo = min(lo, v); if (v > lo + step) { up = true; hi = v; at += t } } }
        fun worst() = at.firstOrNull { x -> at.count { it >= x && it < x + 0.999f } > 3 } ?: -1f
        fun most() = at.indices.maxOfOrNull { i -> at.count { it >= at[i] && it < at[i] + 0.999f } } ?: 0 }

    // ---- the songs of the laboratory
    private fun intro(b: Int = 16) = LabPart("intro", b, pad = 0.04f, tune = 0.05f)
    private fun verse(b: Int = 32, k: Float = 0.45f) = LabPart("verse", b, kick = k, snare = 0.15f, hats = 0.08f, bass = 0.1f, pad = 0.05f)
    private fun climb(b: Int = 16) = LabPart("climb", b, pad = 0.07f, tune = 0.08f, riser = 0.35f)
    private fun drop(b: Int = 32) = LabPart("drop", b, kick = 0.95f, snare = 0.25f, hats = 0.12f, bass = 0.35f, pad = 0.09f, tune = 0.18f, drop = true)
    private fun rest(b: Int = 32) = LabPart("break", b, pad = 0.05f, tune = 0.08f)
    fun club(bpm: Double = 126.0, seed: Long = 5, name: String = "club $bpm") = LabSong(name, bpm, listOf(intro(), verse(), climb(), drop(48), rest(), climb(), drop(48), LabPart("end", 16, pad = 0.03f)), seed)
    val songs: List<() -> LabSong> = listOf(
        { club() }, { club(174.0, 7, "drum and bass 174") },
        { LabSong("slow ballad 72", 72.0, listOf(LabPart("intro", 16, pad = 0.05f, tune = 0.1f), LabPart("verse", 32, kick = 0.25f, snare = 0.08f, hats = 0.03f, bass = 0.06f, pad = 0.07f, tune = 0.12f, pattern = floatArrayOf(0f, 2f)), LabPart("chorus", 32, kick = 0.4f, snare = 0.15f, hats = 0.05f, bass = 0.12f, pad = 0.1f, tune = 0.16f, pattern = floatArrayOf(0f, 2f)), LabPart("end", 16, pad = 0.05f))) },
        { LabSong("fast 150", 150.0, listOf(intro(), verse(64, 0.6f), LabPart("chorus", 96, kick = 0.8f, snare = 0.3f, hats = 0.15f, bass = 0.25f, pad = 0.08f, tune = 0.15f), LabPart("end", 16))) },
        { LabSong("strong bass 100", 100.0, listOf(verse(32, 0.7f), LabPart("chorus", 96, kick = 0.95f, snare = 0.2f, hats = 0.08f, bass = 0.45f, pad = 0.05f))) },
        { LabSong("weak bass 110", 110.0, listOf(verse(32, 0.18f), LabPart("chorus", 96, kick = 0.22f, snare = 0.2f, hats = 0.1f, bass = 0.05f, pad = 0.08f, tune = 0.2f))) },
        { LabSong("tempo change", 100.0, listOf(verse(64, 0.6f), LabPart("faster", 96, kick = 0.7f, snare = 0.2f, hats = 0.1f, bass = 0.2f, bpm = 128.0))) },
        { LabSong("pauses", 124.0, listOf(verse(48, 0.7f), LabPart("pause", 8, pad = 0f, tune = 0f), verse(32, 0.7f), LabPart("pause", 8, pad = 0f, tune = 0f), verse(48, 0.7f))) },
        { LabSong("rising energy", 120.0, listOf(LabPart("a", 32, pad = 0.04f), LabPart("b", 32, kick = 0.3f, pad = 0.04f), LabPart("c", 32, kick = 0.5f, hats = 0.06f, bass = 0.1f), LabPart("d", 32, kick = 0.7f, snare = 0.2f, hats = 0.1f, bass = 0.2f), LabPart("e", 48, kick = 0.95f, snare = 0.3f, hats = 0.15f, bass = 0.3f, tune = 0.2f))) },
        { LabSong("false drop", 126.0, listOf(verse(48, 0.6f), climb(), LabPart("nothing", 32, pad = 0.05f), verse(48, 0.6f))) },
        { LabSong("no percussion", 90.0, listOf(LabPart("strings", 160, pad = 0.12f, tune = 0.15f))) },
        { LabSong("the drum comes last", 126.0, listOf(LabPart("start", 48, pad = 0.03f, tune = 0.06f), LabPart("plucked bass", 144, thump = 0.6f, pad = 0.07f, tune = 0.14f, hats = 0.05f), drop(64), rest(32))) },
        { LabSong("noise", 100.0, listOf(LabPart("noise", 100, pad = 0f, tune = 0f, noise = 0.12f))) },
        { LabSong("applause", 100.0, listOf(LabPart("claps", 100, pad = 0f, tune = 0f, claps = 0.5f))) },
        { LabSong("talking", 100.0, listOf(LabPart("talk", 100, pad = 0f, tune = 0f, talk = 0.6f))) },
        { LabSong("volume change", 124.0, listOf(verse(48, 0.7f), LabPart("louder", 48, kick = 0.7f, snare = 0.15f, hats = 0.08f, bass = 0.1f, gain = 1.4f), LabPart("softer", 48, kick = 0.7f, snare = 0.15f, hats = 0.08f, bass = 0.1f, gain = 0.35f))) },
    )
    /** The benchmark of the specification, shaped like the long climb it describes: six minutes in which it only grows, then the drop.  Made-up notes, only the shape. */
    fun longClimb() = LabSong("long climb 126", 126.0, listOf(LabPart("start", 96, pad = 0.03f, tune = 0.06f), LabPart("pluck", 96, pad = 0.04f, tune = 0.1f, hats = 0.02f), LabPart("kick", 96, kick = 0.35f, pad = 0.05f, tune = 0.12f, hats = 0.04f), LabPart("fuller", 96, kick = 0.55f, bass = 0.1f, pad = 0.07f, tune = 0.15f, hats = 0.08f, snare = 0.1f), LabPart("climb", 72, kick = 0f, pad = 0.09f, tune = 0.18f, riser = 0.4f), drop(96), rest(32)))

    /** A whole evening for the director alone: it hears everything and decides everything, but no picture is drawn – so an hour passes in half a minute. */
    class Evening { val effects = ArrayList<Pair<Float, String>>(); val moves = ArrayList<Pair<Float, HeadMove>>(); val palettes = ArrayList<String>(); val accents = HashSet<String>(); val plans = ArrayList<String>(); val scores = ArrayList<Int>(); var seconds = 0f; val whys = ArrayList<String>(); val aspects = LinkedHashMap<String, Float>(); /** The longest that the same colours were worn, in seconds. */ var worn = 0f }
    fun evening(songs: List<LabSong>, set: Sync2Settings = Sync2Settings(), seed: Long = 5, taste: Taste = Taste()): Evening {
        val out = Evening(); val s = SuperSync2(Geometry(28), 2, seed).also { it.taste = taste }; val moment = MusicAnalyst(); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val buf = FloatArray(735); var t0 = 0f; var n = 0; var ch = 0; var mv: HeadMove? = null; var pal = ""; var dr = 0; var lastDrop = 0; var palAt = 0f
        for (song in songs) { val end = ((song.seconds + 1.5) * 44100).toLong(); var k = 0L
            while (k + 735 <= end) { for (i in buf.indices) buf[i] = song.at((k + i) / 44100.0); k += 735; val t = t0 + k / 44100f; val a = an.process(buf); val m = moment.update(a, a.dropCount != lastDrop, DT); val d = a.dropCount != lastDrop; lastDrop = a.dropCount
                s.step(DT, true, a, m, d, null, set); n++; s.events.clear()
                if (s.changes != ch) { ch = s.changes; out.effects += t to s.base.effectId; out.whys += s.why; out.scores += s.memory.score; for ((x, v) in s.memory.aspects()) out.aspects[x] = (out.aspects[x] ?: 0f) + v }; if (s.view().move != mv) { mv = s.view().move; out.moves += t to mv!! }; if (s.palette.id != pal) { pal = s.palette.id; out.palettes += pal; palAt = t }; if (a.silent) palAt = t else out.worn = maxOf(out.worn, t - palAt); out.accents += s.kickForm.name; out.accents += s.strongForm.name; if (s.drops != dr) { dr = s.drops; out.plans += s.plan!!.name } }
            t0 += end / 44100f }
        out.seconds = t0; return out
    }
    /** An evening's worth of songs that are all different: tempo, build, keys. */
    fun programme(n: Int, seed: Long = 1): List<LabSong> { val r = Random(seed); return List(n) { i -> val bpm = listOf(92.0, 100.0, 104.0, 110.0, 118.0, 122.0, 124.0, 126.0, 128.0, 132.0, 140.0, 76.0)[r.nextInt(12)]; val hard = r.nextFloat()
        when (r.nextInt(4)) { 0 -> club(bpm, seed * 100 + i); 1 -> LabSong("pop $i", bpm, listOf(intro(), verse(32, 0.3f + 0.3f * hard), LabPart("chorus", 32, kick = 0.6f + 0.3f * hard, snare = 0.25f, hats = 0.12f, bass = 0.2f, pad = 0.08f, tune = 0.16f), verse(32, 0.3f + 0.3f * hard), LabPart("chorus", 48, kick = 0.6f + 0.3f * hard, snare = 0.25f, hats = 0.12f, bass = 0.2f, pad = 0.08f, tune = 0.16f), LabPart("end", 16, pad = 0.04f)), seed * 100 + i)
            2 -> LabSong("slow $i", 70.0 + 14 * hard, listOf(LabPart("a", 32, pad = 0.06f, tune = 0.1f), LabPart("b", 32, kick = 0.25f, snare = 0.08f, hats = 0.03f, bass = 0.06f, pad = 0.07f, tune = 0.12f, pattern = floatArrayOf(0f, 2f)), LabPart("c", 32, kick = 0.4f, snare = 0.15f, hats = 0.05f, bass = 0.12f, pad = 0.1f, tune = 0.16f, pattern = floatArrayOf(0f, 2f)), LabPart("d", 24, pad = 0.05f)), seed * 100 + i)
            else -> LabSong("groove $i", bpm, listOf(verse(48, 0.4f + 0.3f * hard), LabPart("more", 64, kick = 0.7f, snare = 0.2f, hats = 0.12f, bass = 0.25f, pad = 0.05f, tune = 0.1f), rest(16), LabPart("again", 64, kick = 0.8f, snare = 0.25f, hats = 0.14f, bass = 0.3f, pad = 0.06f, tune = 0.14f)), seed * 100 + i) } } }
}
