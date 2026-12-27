package ro.geovila.lightstudio

import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Someone who presses everything, all evening long: nothing may blink, cut or stop. */
abstract class Monkey {
    private val dt = 1f / 60f
    class Report(val cuts: List<Pair<Float, String>>, val blinks: List<Pair<Float, String>>, val names: String)

    /** A song with verses, a quiet part and a drop; it can be paused, and another one can start. */
    protected class Song { var t = 0f; var beat = 0f; var bpm = 122f; var paused = false; var quietFor = 0f; var fresh = false; private var drops = 0
        fun step(dt: Float): AudioFeatures { t += dt; if (paused) { quietFor += dt; return AudioFeatures(t = t, beatCount = beat.toInt(), kickCount = beat.toInt(), dropCount = drops, bpm = bpm, silent = quietFor > 0.4f, silenceS = max(0f, quietFor - 0.4f)) }
            quietFor = 0f; val was = beat.toInt(); beat += dt * bpm / 60f; val b = beat.toInt(); val at = b % 96; val calm = at in 64..95; if (b != was && at == 0) drops++
            val ph = beat - b; val hit = exp(-ph * 5f); val en = if (calm) 0.42f else 0.64f
            return AudioFeatures(t = t, level = en + 0.2f * hit, bass = if (calm) 0.15f else 0.4f + 0.5f * hit, sub = if (calm) 0f else hit, mid = 0.45f, high = 0.4f, bands = FloatArray(32) { if (calm && it < 8) 0.15f else 0.45f + 0.3f * hit }, onset = hit, bpm = bpm, bpmConfidence = 0.9f,
                beatPhase = ph, beatCount = b, kickCount = b, dropCount = drops, energy = en, energyLong = 0.55f, buildup = if (calm) (at - 63) / 32f else 0f, breakdown = calm, silent = false, loudDb = if (calm) -19f else -15f, fullDb = if (calm) -30f else -19f) } }

    /** [games]: mostly messages, games and quick effects; otherwise mostly modes, pictures and sliders. */
    fun evening(seed: Int, minutes: Int, games: Boolean): Report {
        val rnd = Random(seed); val e = ShowEngine(AppConfig(), seed); var st = ShowState(mode = Mode.PARTY, partyStyle = "ai", brightness = 1f); val song = Song(); var cfg = AppConfig()
        val styles = Moods.ALL.map { it.id } + Party.STYLES.map { it.id } + "auto"; val effects = Effects.ALL.filter { !it.strobe && it.id != "new_year" }.map { it.id }; val pals = Palette.ALL.map { it.id } + "auto"
        val cuts = ArrayList<Pair<Float, String>>(); val blinks = ArrayList<Pair<Float, String>>(); var wait = 2f; var did = "start"; var since = 0f; val past = ArrayDeque<FloatArray>()
        fun play(): WallPlay = when (rnd.nextInt(5)) { 0 -> WallPlay.Message("Ana 30", MsgLook.entries.random(rnd), 1 + rnd.nextInt(2), 1.45f); 1 -> WallPlay.Message("♥", MsgLook.entries.random(rnd), rnd.nextInt(2), 1f, rnd.nextBoolean()); 2 -> WallPlay.Roulette(rnd.nextLong()); 3 -> WallPlay.Cheer(rnd.nextLong()); else -> WallPlay.Statues(rnd.nextLong()) }
        var hush = false; var shoutAt = 0.5f
        repeat(minutes * 3600) { i ->
            wait -= dt; since += dt
            if (wait <= 0f) { since = 0f; song.fresh = false; wait = if (rnd.nextInt(4) == 0) 0.05f + rnd.nextFloat() * 0.5f else 1f + rnd.nextFloat() * (if (games) 14f else 6f)
                when (val n = if (games && rnd.nextInt(3) > 0) 20 + rnd.nextInt(6) else rnd.nextInt(20)) {
                    0, 1 -> { st = st.copy(mode = Mode.entries.random(rnd)); did = "mod ${st.mode}" }
                    2, 3, 4 -> { st = st.copy(mode = Mode.PARTY, partyStyle = styles.random(rnd)); did = "stil ${st.partyStyle}" }
                    5, 6, 7, 8 -> { st = st.copy(mode = Mode.DJ, djEffect = effects.random(rnd)); did = "efect ${st.djEffect}" }
                    9 -> { val p = pals.random(rnd); st = st.copy(djPalette = p, partyPalette = p); did = "paleta $p" }
                    10 -> { st = st.copy(brightness = 0.3f + 0.7f * rnd.nextFloat()); did = "luminozitate" }
                    11 -> { st = st.copy(complexity = rnd.nextFloat(), smooth = rnd.nextFloat(), reactivity = rnd.nextFloat(), speed = 0.5f + rnd.nextFloat()); did = "cursoare" }
                    12 -> { st = st.copy(choreo = (Choreo.entries.map { it.name.lowercase() } + "auto" + "off").random(rnd)); did = "coregrafie ${st.choreo}" }
                    13 -> { st = st.copy(symmetric = !st.symmetric); did = "simetric" }
                    14 -> { st = st.copy(noMusic = !st.noMusic); did = "fara muzica ${st.noMusic}" }
                    15 -> { song.paused = !song.paused; did = "pauza ${song.paused}" }
                    16 -> { song.beat = 0f; song.bpm = 80f + rnd.nextInt(70); song.fresh = true; did = "alta melodie" }
                    17 -> { cfg = cfg.copy(safety = cfg.safety.copy(coverLight = rnd.nextFloat())); e.applyConfig(cfg); did = "setari" }
                    18 -> { val q = QuickFx.entries.random(rnd); e.trigger(q); did = "fx $q" }
                    19 -> { st = st.copy(virtualBpm = 70f + rnd.nextInt(80), warmKelvin = 2000f + rnd.nextInt(2300)); did = "tempo" }
                    20 -> { e.play(null); did = "stop joc" }
                    21 -> { val q = QuickFx.entries.random(rnd); e.trigger(q); did = "fx $q" }
                    else -> { val p = play(); e.play(p); did = "joc ${p::class.simpleName} $n" } } }
            val took = if (rnd.nextInt(400) == 0) 0.05f else dt
            val f = e.step(took, song.step(dt).let { if (hush) AudioFeatures(t = it.t, beatCount = 7, silent = true, silenceS = 3f) else it }, st)
            hush = f.play?.hush == true; if (rnd.nextInt(40) == 0) shoutAt = rnd.nextFloat(); e.shout += (shoutAt - e.shout) * 0.2f
            val x = f.preview.d.copyOf(); for (v in x) if (!(v in 0f..1.0001f)) throw AssertionError("value $v after $did")
            for (h in f.heads) assertTrue("head after $did", listOf(h.px, h.py, h.dimmer).all { it.isFinite() })
            past.addLast(x); if (past.size > 5) past.removeFirst(); val a = past.getOrNull(past.size - 2); val what by lazy { "cadru ${(took * 1000).toInt()} ms · %.2f s dupa «$did» · ${st.mode} ${f.effectId} · ${f.play?.let { "${it.play::class.simpleName} ${it.phase}" } ?: "-"} · ${f.quick ?: "-"} · t=%.1f".format(since, i * dt) }
            if (a != null) { val m = jump(a, x); val most = (if (since < 0.1f && !song.fresh) CUT else HIT) * (if (took > dt) 2f else 1f); if (m > most) cuts += m to what }
            if (past.size == 5) { val s = blink(past[0], past[2], x); if (s > BLINK) blinks += s to what }
        }
        return Report(cuts.sortedByDescending { it.first }, blinks.sortedByDescending { it.first }, "$seed")
    }
    /** How much of the wall changes from one frame to the next, and how much is there for one single frame. */
    fun jump(a: FloatArray, b: FloatArray): Float { var m = 0f; for (k in a.indices) m += abs(b[k] - a[k]); return m / a.size }
/** What only a single frame of the wall would show, up or down; an accent that fades is not a blink. [a] is the middle one, [b] and [x] 33 ms before and after. */
    fun blink(b: FloatArray, a: FloatArray, x: FloatArray): Float { var s = 0f; var all = 0f; for (k in x.indices) { val u = a[k] - b[k]; val d = a[k] - x[k]; all += max(abs(u), abs(d)); if (u * d > 0f) s += min(abs(u), abs(d)) }; return if (s > 0.8f * all) s / x.size else 0f }
    fun check(seeds: List<Int>, minutes: Int, games: Boolean) {
        val all = seeds.map { evening(it, minutes, games) }; val cuts = all.flatMap { it.cuts }.sortedByDescending { it.first }; val blinks = all.flatMap { it.blinks }.sortedByDescending { it.first }
        println("GL ${if (games) "jocuri" else "moduri"}: ${seeds.size * minutes} minute, taieturi ${cuts.size}, clipiri ${blinks.size}")
        cuts.take(14).forEach { println("GL   salt %.3f  %s".format(it.first, it.second)) }; blinks.take(14).forEach { println("GL   clipire %.3f  %s".format(it.first, it.second)) }
        assertTrue("cuts: ${cuts.firstOrNull()}", cuts.isEmpty()); assertTrue("blinks: ${blinks.firstOrNull()}", blinks.isEmpty())
    }
    /** Pressing something never cuts; an accent of the music (and a new song starts with one) may come within a few frames, but not in one.
     *  A picture that came late (50 ms) shows the movement of three. */
    private companion object {
        const val CUT = 0.1f; const val HIT = 0.2f; const val BLINK = 0.06f }
}

/** Every picture alone, through a whole song: a light that is there for a single frame is a fault, not an accent. */
class GlitchPicturesTest : Monkey() {
    /** Lightning is short, and the light organ does exactly what the music does. */
    private val ACCENTS = setOf("lightning", "color_organ")
    @Test fun noPictureBlinks() { val bad = ArrayList<String>(); val dt = 1f / 60f
        Effects.ALL.filter { !it.strobe && it.id != "new_year" }.parallelStream().forEach { x -> val e = ShowEngine(AppConfig(), 5); val st = ShowState(mode = Mode.DJ, djEffect = x.id, brightness = 1f, choreo = "off"); val song = Song(); song.beat = 44f; val past = ArrayDeque<FloatArray>(); var blink = 0f; var cut = 0f; var tb = 0f; var tc = 0f
            repeat(60 * 34) { i -> val y = e.step(dt, song.step(dt), st).preview.d.copyOf(); past.addLast(y); if (past.size > 5) past.removeFirst()
                if (past.size == 5 && i > 60) { val s = blink(past[0], past[2], y); val m = jump(past[3], y); if (s > blink) { blink = s; tb = song.beat % 1f }; if (m > cut) { cut = m; tc = song.beat % 1f } } }
            if (blink > (if (x.id in ACCENTS) 0.09f else 0.04f) || cut > 0.2f) synchronized(bad) { bad += "%-18s clipire %.3f (faza %.2f), salt %.3f (faza %.2f)".format(x.id, blink, tb, cut, tc) } }
        println("GL imagini cu clipiri: ${bad.size}"); bad.forEach { println("GL   $it") }; assertTrue(bad.toString(), bad.isEmpty()) }
}
class GlitchTest : Monkey() {
    /** The sender runs on its own thread: whatever the moment it looks, it finds whole pictures only, and the last one always leaves. */
    @Test fun aPictureLeavesInOnePiece() {
        val box = Outbox(); val uni = intArrayOf(0, 1, 2, 3); val n = 60000; var last = -1; var torn = 0; var pictures = 0
        val writer = Thread { for (i in 1..n) box.put("1.2.3.4", uni, Array(4) { byteArrayOf((i shr 16).toByte(), (i shr 8).toByte(), i.toByte()) }) }
        writer.start(); val until = System.nanoTime() + 20_000_000_000L
        while (last != n && System.nanoTime() < until) { val b = box.take(50); if (b.isEmpty()) continue; val ids = b.map { o -> (o.data[0].toInt() and 255 shl 16) or (o.data[1].toInt() and 255 shl 8) or (o.data[2].toInt() and 255) }
            pictures++; if (b.size != 4 || ids.toSet().size != 1) torn++; assertTrue(ids[0] > last || torn > 0); last = ids[0] }
        writer.join(); println("GL trimitere: $pictures imagini, rupte $torn"); assertTrue("$torn torn pictures", torn == 0); assertTrue("the last one was sent", last == n)
    }
    @Test fun anEveningOfTaps() = check(listOf(1, 2, 3), 6, games = false) }
class GlitchGamesTest : Monkey() { @Test fun anEveningOfGames() = check(listOf(11, 12, 13), 6, games = true) }
