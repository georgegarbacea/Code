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
    /** What Super Sync remembers of it from now on: the blows, the bass and the drops, as if it had been played in the room once; empty = too short, or no music. */
    val scores: List<SongScore> = emptyList(),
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

/** One song of the list for a party; [known] = Super Sync remembers it now. */
class PartySong(val name: String, val seconds: Float, val bpm: Float, val known: Boolean)

/** How far the reading of the list has got: [name] is being read, [percent] of it is done. */
class PartyList(val count: Int, val busy: Boolean, val name: String = "", val percent: Int = 0, val done: List<PartySong> = emptyList(), val stopped: Boolean = false) {
    /** 0..100 of the whole list. */
    val total: Int get() = if (count == 0) 0 else ((100 * done.size + (if (busy) percent else 0)) / count).coerceIn(0, 100)
}

/**
 * Reads a song from a file of the owner's, much faster than it plays: the same ears as in the room, the same map as after
 * „Învață piesa”, and a rehearsal of the director without any lights.  The sound goes through and is not kept.
 */
class SongFileReader(private val name: String, private val rate: Int, settings: Sync2Settings, cfg: AppConfig, private val clock: () -> Long = System::nanoTime, known: List<SongScore> = emptyList()) {
    private val an = AudioAnalyzer(rate, 512).also { it.adaptive = false }
    private val guide = SongGuide().also { it.learn(name) }; private val moments = MusicAnalyst(); private val show = SuperSync2(Geometry(cfg.rows), cfg.fixtures.size.coerceAtLeast(1), 11L); private val set = settings.checked()
    private val per = (rate / 60f).toInt(); private val buf = FloatArray(per); private var fill = 0; private val dt = per.toFloat() / rate
    private var t = 0f; private var drop = 0; private var changes = 0; private var fired = 0; private var sum = 0f; private var n = 0; private var began = clock()
    private val curve = ArrayList<Int>(); private val dropAt = ArrayList<Float>(); private val parts = ArrayList<Pair<Float, Section>>(); private val effects = HashSet<String>(); private val moves = HashSet<HeadMove>(); private val palettes = HashSet<String>(); private val tempos = ArrayList<Float>()
    val seconds: Float get() = t
    // the memory of the show, on a table of its own: the one in the room goes on undisturbed
    private val kept = LinkedHashMap<Long, SongScore>(); private val keeper = ScoreKeeper().also { k -> k.load(known); k.onSave = { kept[it.id] = it } }; private var came = 0; private var frames = 0

    /** More of the song, mono, -1..1. */
    fun feed(x: FloatArray, count: Int = x.size) {
        var i = 0
        while (i < count) { val m = min(count - i, per - fill); System.arraycopy(x, i, buf, fill, m); fill += m; i += m; if (fill == per) { fill = 0; frame() } }
    }

    private fun frame() {
        val a = an.process(buf); t += dt; val hit = a.dropCount != drop; drop = a.dropCount
        guide.step(a, dt); val m = moments.update(a, hit, dt)
        show.step(dt, true, a, m, hit, null, set); show.events.clear()
        keeper.step(a, dt); if (++frames % 60 == 0 && !a.silent && keeper.playing == null) keeper.search(); show.sense.let { keeper.mood(it.drive, dt, it.force, it.rise) }
        if (show.arrivals != came) { came = show.arrivals; keeper.dropHeard(MusicSense.LASTING_S) }
        if (show.drops != fired) { fired = show.drops; dropAt += t; guide.dropHeard(); keeper.dropHeard() }
        if (show.changes != changes) { changes = show.changes; effects += show.base.effectId }
        moves += show.heads.move; palettes += show.palette.id
        if (parts.lastOrNull()?.second != show.form.now) parts += t to show.form.now
        sum += show.energy; if (++n == (15f / dt).toInt()) { curve += Math.round(sum / n); sum = 0f; n = 0; if (a.bpm > 0f && a.bpmConfidence > 0.25f) tempos += a.bpm }
    }

    fun finish(): SongReport {
        if (n > (5f / dt).toInt()) curve += Math.round(sum / n)
        keeper.end(); val s = guide.finish(); val bpm = s?.bpm?.takeIf { it > 0f } ?: tempos.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        return SongReport(name, t, bpm, s, curve, dropAt, parts, effects.size, moves.size, palettes.size, (clock() - began) / 1e9f, kept.values.toList())
    }
}
