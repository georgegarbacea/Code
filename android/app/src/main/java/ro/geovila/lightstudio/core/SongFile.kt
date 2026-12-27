package ro.geovila.lightstudio.core

import kotlin.math.min

/** What came out of a song that was read from a file: its map, and the show it would get. */
class SongReport(
    val name: String, val seconds: Float, val bpm: Float, val song: LearnedSong?,
    /** Energy 0..100 of every fifteen seconds, as the show hears it for the first time. */
    val energy: List<Int>,
    /** Where the show, not knowing the song, would have played a drop. */
    val drops: List<Float>,
    val sections: List<Pair<Float, Section>>, val effects: Int, val moves: Int, val palettes: Int,
    /** How long the reading took, against the length of the song. */
    val tookS: Float,
) {
    fun text(): String = buildString {
        fun at(t: Float) = "%d:%02d".format(java.util.Locale.ROOT, t.toInt() / 60, t.toInt() % 60)
        append("$name · ${at(seconds)}${if (bpm > 0f) " · ${bpm.toInt()} BPM" else ""}\n")
        append(if (song == null) "Prea scurtă pentru o hartă.\n" else if (song.drops.isEmpty()) "Pe hartă: niciun drop.\n" else "Pe hartă: drop la ${song.drops.joinToString(", ") { at(it) }}.\n")
        append(if (drops.isEmpty()) "La prima ascultare, fără hartă: niciun drop.\n" else "La prima ascultare, fără hartă: drop la ${drops.joinToString(", ") { at(it) }}.\n")
        append("Energia, la fiecare 15 secunde: ${energy.joinToString(" ")}\n")
        append("În simulare: $effects efecte, $moves mișcări ale capetelor, $palettes palete.")
    }
}

/**
 * Reads a song from a file of the owner's, much faster than it plays: the same ears as in the room, the same map as after
 * „Învață piesa”, and a rehearsal of the director without any lights.  The sound goes through and is not kept.
 */
class SongFileReader(private val name: String, private val rate: Int, settings: Sync2Settings, cfg: AppConfig, private val clock: () -> Long = System::nanoTime) {
    private val an = AudioAnalyzer(rate, 512).also { it.adaptive = false }
    private val guide = SongGuide().also { it.learn(name) }; private val moments = MusicAnalyst(); private val show = SuperSync2(Geometry(cfg.rows), cfg.fixtures.size.coerceAtLeast(1), 11L); private val set = settings.checked()
    private val per = (rate / 60f).toInt(); private val buf = FloatArray(per); private var fill = 0; private val dt = per.toFloat() / rate
    private var t = 0f; private var drop = 0; private var changes = 0; private var fired = 0; private var sum = 0f; private var n = 0; private var began = clock()
    private val curve = ArrayList<Int>(); private val dropAt = ArrayList<Float>(); private val parts = ArrayList<Pair<Float, Section>>(); private val effects = HashSet<String>(); private val moves = HashSet<HeadMove>(); private val palettes = HashSet<String>(); private val tempos = ArrayList<Float>()
    val seconds: Float get() = t

    /** More of the song, mono, -1..1. */
    fun feed(x: FloatArray, count: Int = x.size) {
        var i = 0
        while (i < count) { val m = min(count - i, per - fill); System.arraycopy(x, i, buf, fill, m); fill += m; i += m; if (fill == per) { fill = 0; frame() } }
    }

    private fun frame() {
        val a = an.process(buf); t += dt; val hit = a.dropCount != drop; drop = a.dropCount
        guide.step(a, dt); val m = moments.update(a, hit, dt)
        show.step(dt, true, a, m, hit, null, set); show.events.clear()
        if (show.drops != fired) { fired = show.drops; dropAt += t; guide.dropHeard() }
        if (show.changes != changes) { changes = show.changes; effects += show.base.effectId }
        moves += show.heads.move; palettes += show.palette.id
        if (parts.lastOrNull()?.second != show.form.now) parts += t to show.form.now
        sum += show.energy; if (++n == (15f / dt).toInt()) { curve += Math.round(sum / n); sum = 0f; n = 0; if (a.bpm > 0f && a.bpmConfidence > 0.25f) tempos += a.bpm }
    }

    fun finish(): SongReport {
        if (n > (5f / dt).toInt()) curve += Math.round(sum / n)
        val s = guide.finish(); val bpm = s?.bpm?.takeIf { it > 0f } ?: tempos.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        return SongReport(name, t, bpm, s, curve, dropAt, parts, effects.size, moves.size, palettes.size, (clock() - began) / 1e9f)
    }
}
