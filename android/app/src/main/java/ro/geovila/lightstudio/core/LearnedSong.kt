package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** From this second on the song is in this part (the name of a [SongPart]). */
@Serializable
data class SongPlace(val t: Float, val part: String)

/**
 * A song that was listened to once from its beginning to its end: its fingerprint (it cannot be played back) and its map –
 * the parts, the drops and the beats, in seconds.  [storm]: its drops may start the fast flashes of "Levels Color" by
 * themselves; the owner allows that for every song, after the warning.
 */
@Serializable
data class LearnedSong(val name: String, val print: List<Int>, val bpm: Float = 0f, val parts: List<SongPlace> = emptyList(), val drops: List<Float> = emptyList(),
                       val beats: List<Float> = emptyList(), val storm: Boolean = false,
                       /** A set of [SongColours]; empty = one that goes by its name. */
                       val colours: String = "",
                       /** Its drops stand on the very stroke of the drum. */
                       @kotlinx.serialization.Transient val exact: Boolean = false) {
    /** What it wears; null = the colours of the effect. */
    val dress: SongColours? get() = SongColours.of(this)
    val seconds: Float get() = print.size / SongPrinter.RATE
    fun partAt(t: Float): SongPart? = parts.lastOrNull { it.t <= t }?.let { p -> SongPart.entries.firstOrNull { it.name == p.part } }
    /** "The drop is here": the finger comes a little late, the beat tells the exact place; one close by is moved. */
    fun withDrop(tapped: Float): LearnedSong {
        val at = (tapped - TAP_LATE_S).let { t -> beats.minByOrNull { abs(it - t) }?.takeIf { abs(it - t) < 0.4f } ?: t }.coerceIn(0f, seconds)
        return copy(drops = (drops.filter { abs(it - at) > 4f } + at).sorted()).withParts()
    }
    /** A drop at exactly this moment; one close by is moved. */
    fun dropAt(t: Float): LearnedSong = copy(drops = (drops.filter { abs(it - t) > 4f } + t).sorted()).withParts()
    fun withoutDrop(t: Float): LearnedSong = copy(drops = drops.filter { abs(it - t) > 0.05f }, parts = parts.map { if (it.part == SongPart.DROP.name && abs(it.t - t) < 0.05f) it.copy(part = SongPart.CHORUS.name) else it })

    /** The parts around the drops: what climbs to them, and the drop itself for eight bars at most. */
    private fun withParts(): LearnedSong {
        var p = parts.filter { it.part != SongPart.BUILD.name }
        for (d in drops) {
            p = p.filter { it.t < 0.5f || it.t !in d - 3f..d }          // the smoothing hears the drop a moment early
            val eight = if (bpm > 40f) 16f * 60f / bpm else 8f; val end = d + 2f * eight
            val was = p.lastOrNull { it.t <= end }?.part?.takeIf { it != SongPart.DROP.name } ?: SongPart.CHORUS.name
            val before = p.lastOrNull { it.t < d - 0.1f }; val from = max(d - eight, (before?.t ?: 0f) + 1f)
            val next = drops.firstOrNull { it > d + 0.1f } ?: 1e9f
            p = p.filter { it.t < d - 0.1f && it.t <= from || it.t > end } + listOfNotNull(if (from < d - 1.5f) SongPlace(from, SongPart.BUILD.name) else null, SongPlace(d, SongPart.DROP.name),
                if (end < min(seconds, next) - 2f && p.none { it.t > end && it.t < end + 2f }) SongPlace(end, was) else null)
            p = p.sortedBy { it.t }
        }
        return copy(parts = p)
    }

    companion object {
        const val TAP_LATE_S = 0.2f
        const val MAX = 40

        /**
         * The map, drawn when the song is over and both its past and its future are known.  [loud] = dB, [bass] = 0..1, one
         * value for every step of [print]; [marks] = drops shown by hand while it played, [heard] = drops the show played by ear:
         * after a long climb nothing is missing before the drop, so the map alone does not see it.
         */
        fun of(name: String, print: List<Int>, loud: List<Float>, bass: List<Float>, beats: List<Float>, bpm: Float, marks: List<Float> = emptyList(), heard: List<Float> = emptyList()): LearnedSong {
            val n = minOf(print.size, loud.size, bass.size); val r = SongPrinter.RATE
            // fullness: loudness, and the bass on top of it, which is what a drop brings back
            val e = FloatArray(n) { max(loud[it], -70f) + 10f * bass[it] }; val sum = FloatArray(n + 1); for (i in 0 until n) sum[i + 1] = sum[i] + e[i]
            val db = FloatArray(n + 1); for (i in 0 until n) db[i + 1] = db[i] + max(loud[i], -70f)
            val low = FloatArray(n + 1); for (i in 0 until n) low[i + 1] = low[i] + bass[i]
            fun mean(s: FloatArray, a: Int, b: Int): Float { val x = a.coerceIn(0, n); val y = b.coerceIn(0, n); return if (y <= x) s[min(n, x)] - s[max(0, min(n, x) - 1)] else (s[y] - s[x]) / (y - x) }
            val plain = LearnedSong(name, print.take(n), bpm, emptyList(), emptyList(), beats)
            fun marked(s: LearnedSong) = heard.fold(marks.fold(s) { a, m -> a.withDrop(m) }) { a, h -> if (a.drops.any { abs(it - h) < 12f }) a else a.dropAt(a.beats.minByOrNull { abs(it - h) }?.takeIf { abs(it - h) < 0.15f } ?: h) }          // what the show has heard is not late like a finger
            if (n < 300) return marked(plain)
            val calm = FloatArray(n) { mean(sum, it - 10, it + 10) }; val sorted = calm.copyOf().also { it.sort() }
            val lo = sorted[n / 10]; val hi = sorted[n - 1 - n / 8]; val span = hi - lo
            if (span < 3f) return marked(plain)
            val tone = FloatArray(n) { mean(db, it - 10, it + 10) }.also { it.sort() }; val dbHi = tone[n - 1 - n / 8]; val dbLo = tone[n / 10]
            // ---- the drops: four seconds with much less, six seconds with nearly all the song has
            val leap = FloatArray(n) { i -> if (i < 40 || i > n - 60) 0f else {
                val j = mean(sum, i, i + 60) - mean(sum, i - 40, i); val b = mean(low, i, i + 60) - mean(low, i - 40, i)
                if (mean(sum, i, i + 60) > lo + 0.62f * span && mean(db, i, i + 60) > dbHi - (0.3f * (dbHi - dbLo)).coerceIn(1.5f, 3f) && b > 0.08f) j else 0f } }
            val need = max(3.5f, 0.45f * span); val drops = ArrayList<Float>()
            for (i in (0 until n).filter { leap[it] > need }.sortedByDescending { leap[it] }) {
                if (drops.any { abs(it - i / r) < 12f } || drops.size >= 8) continue
                // the very step in which it comes back, then the beat there
                val at = (max(3, i - 15)..min(n - 4, i + 15)).maxByOrNull { k -> mean(sum, k, k + 3) - mean(sum, k - 3, k) }!! / r
                drops += beats.minByOrNull { abs(it - at) }?.takeIf { abs(it - at) < 0.2f } ?: at
            }
            // ---- the parts between them
            val kind = IntArray(n) { val w = (max(0, it - 25)..min(n - 1, it + 25) step 5).map { k -> calm[k] }.sorted(); val at = (w[w.size / 2] - lo) / span; if (at > 0.62f) 2 else if (at < 0.28f) 0 else 1 }
            val cut = arrayListOf(0); for (i in 1 until n) if (kind[i] != kind[cut.last()]) cut += i
            var k = 1; while (k < cut.size) { val end = if (k + 1 < cut.size) cut[k + 1] else n; if (end - cut[k] < 60) { cut.removeAt(k); if (k < cut.size && kind[cut[k]] == kind[cut[k - 1]]) cut.removeAt(k) } else k++ }
            val parts = cut.map { c -> SongPlace(c / r, when (kind[c]) { 2 -> SongPart.CHORUS; 0 -> if (c == 0) SongPart.INTRO else SongPart.BREAK; else -> SongPart.VERSE }.name) }
            return marked(plain.copy(parts = parts, drops = drops.sorted()).withParts())
        }
    }
}

/** What the map says about this moment.  [toDrop] / [sinceDrop] in seconds, -1 = none near. */
class SongCue(val song: LearnedSong, val t: Float, val part: SongPart?, val changed: Boolean, val toDrop: Float, val sinceDrop: Float, val dropNow: Boolean)

/** Goes along the map of a song and says what comes: each part and each drop once. */
class SongWalk(from: Float = -1f) {
    private var fired = -1f; private var begin = from; private var lastPart: SongPart? = null; private var kicks = Int.MIN_VALUE
    fun cue(s: LearnedSong, t: Float, a: AudioFeatures): SongCue {
        if (begin >= 0f) { fired = s.drops.lastOrNull { it < begin - 0.2f } ?: -1f; begin = -1f }
        val kick = kicks != Int.MIN_VALUE && a.kickCount != kicks; kicks = a.kickCount
        val part = s.partAt(t); val changed = part != lastPart; lastPart = part
        val next = s.drops.firstOrNull { it > t - LATE_S && it > fired + 1f }; val to = if (next == null) -1f else next - t
        // the map says when, the drum itself says exactly when
        val hit = next != null && if (s.exact) to < AT_S || to < EARLY_S && kick else to < EARLY_S && kick || to < -0.12f; if (hit) fired = next!!
        val since = if (fired >= 0f && t - fired in -1f..60f) max(0f, t - fired) else -1f
        return SongCue(s, t, part, changed, if (hit) -1f else max(to, if (next == null) -1f else 0f), since, hit)
    }
    private companion object { const val AT_S = 0.02f; const val EARLY_S = 0.14f; const val LATE_S = 0.5f }
}

/**
 * Listens along: learns a song when asked to, and knows where it is in the songs it has learned.  The fingerprint of the
 * last seconds is looked for in all of them ([search], now and then, on another thread); once found it is only compared
 * around the expected place, once a second, and when it no longer fits for a few seconds the show goes on by ear.
 */
class SongGuide {
    @Volatile var songs: List<LearnedSong> = emptyList()
        set(v) { synchronized(this) { field = v; on?.let { o -> on = v.firstOrNull { it.name == o.name && it.print.size == o.print.size } } } }
    private val ear = SongPrinter()
    private val between = List(3) { SongPrinter(phase = 0.025f * (it + 1)) }          // the same music between the steps: a place in a loop is told from the next round only when both prints are taken at the same moments
    private var on: LearnedSong? = null; private var t = 0f; private var fixT = 0f; private var bad = 0; private var off = 0
    private var walk = SongWalk(); private var quiet = 0f
    // ---- learning
    private var book: SongPrinter? = null; private var name = ""
    private val loud = ArrayList<Float>(); private val bass = ArrayList<Float>(); private val beats = ArrayList<Float>(); private val marks = ArrayList<Float>(); private val heard = ArrayList<Float>()
    private var beatN = -1; private var learnT = 0f; private var hush = 0f; private val tempos = ArrayList<Float>()
    /** Seconds heard of the song that is being learned; -1 = none is, 0 = it waits for the music. */
    val learning: Float @Synchronized get() = if (book == null) -1f else if (loud.isEmpty()) 0f else learnT
    val now: LearnedSong? get() = on
    val at: Float get() = t

    @Synchronized fun learn(n: String) { cancel(); name = n; book = SongPrinter(LONGEST, true); on = null; hush = 0f; learnT = 0f }
    @Synchronized fun cancel() { book = null; loud.clear(); bass.clear(); beats.clear(); marks.clear(); heard.clear(); tempos.clear(); beatN = -1 }
    /** The song is over: its map, or null if too little was heard. */
    fun finish(): LearnedSong? {
        val draw: () -> LearnedSong = synchronized(this) {
            val p = book?.all().orEmpty(); val end = min(p.size, loud.size) - (hush * SongPrinter.RATE).toInt()
            if (end < LEAST_S * SongPrinter.RATE) { cancel(); return null }
            val n = name; val l = loud.take(end); val b = bass.take(end); val bt = beats.filter { it < end / SongPrinter.RATE }; val m = marks.toList(); val h = heard.toList(); val tp = tempos.sorted()
            cancel(); { LearnedSong.of(n, p.take(end), l, b, bt, if (tp.isEmpty()) 0f else tp[tp.size / 2], m, h) }
        }
        return draw()
    }
    /** The drop is now: while learning it is noted, in a known song it is put on the map (the new map is returned). */
    @Synchronized fun dropHere(): LearnedSong? { if (book != null) { if (learnT > 1f) marks += learnT; return null }; return on?.withDrop(t) }

    /** The show has just played a drop by ear: for the map of the song being learned. */
    @Synchronized fun dropHeard() { if (book != null && learnT > 1f) heard += learnT }

    /** True once: the song being learned has ended by itself. */
    @Synchronized fun ended() = book != null && learnT > LEAST_S && (hush > 4f || learnT > LONGEST / SongPrinter.RATE - 2f)

    @Synchronized fun step(a: AudioFeatures, dt: Float): SongCue? {
        book?.let { b ->
            if (loud.isEmpty() && a.silent) return null                       // it has not started yet
            learnT += dt; hush = if (a.silent) hush + dt else 0f
            if (b.feed(a, dt)) { loud += if (a.silent) -70f else if (a.loudDb.isNaN()) 20f * kotlin.math.log10(0.05f + a.energy) else 0.5f * a.loudDb + 0.5f * a.fullDb; bass += a.bass; learnT = loud.size / SongPrinter.RATE
                if (loud.size % 10 == 0 && a.bpm > 0f && a.bpmConfidence > 0.3f) tempos += a.bpm }
            if (a.beatCount != beatN) { if (beatN >= 0 && !a.silent) beats += Math.round(learnT * 100f) / 100f; beatN = a.beatCount }
            return null
        }
        if (songs.isEmpty()) return null
        val ticked = ear.feed(a, dt); if (on == null) for (b in between) b.feed(a, dt)
        val s = on ?: return null
        t += dt; quiet = if (a.silent) quiet + dt else 0f
        if (quiet > 4f || t > s.seconds + 1f) { lose(); return null }
        fixT += dt
        if (ticked && fixT >= 1f && !a.silent) { fixT = 0f; follow(s); if (on == null) return null }
        return walk.cue(s, t, a)
    }

    private fun lose() { on = null; bad = 0; off = 0; walk = SongWalk() }

    private fun follow(s: LearnedSong) {
        val q = ear.last(60) ?: return; val here = Math.round(t * SongPrinter.RATE) - q.size
        var best = 1f; var o = 0; val d = FloatArray(2 * NEAR + 1) { 1f }
        for (k in -NEAR..NEAR) { d[k + NEAR] = SongPrinter.at(q, s.print, here + k); if (d[k + NEAR] < best) { best = d[k + NEAR]; o = k } }
        if (best > LOST) { if (++bad >= 4) lose(); return }
        bad = 0
        // between two steps of the print: the bottom of the valley
        val i = o + NEAR; val bend = if (i in 1 until d.size - 1) { val c = d[i - 1] + d[i + 1] - 2f * d[i]; if (c > 1e-4f) (0.5f * (d[i - 1] - d[i + 1]) / c).coerceIn(-0.5f, 0.5f) else 0f } else 0f
        val err = (here + o + bend + q.size) / SongPrinter.RATE - t
        if (abs(err) > 0.35f) { if (++off >= 2) { t += err; off = 0 } } else { off = 0; t += err * 0.35f }
    }

    /** Looks for the last seconds in every learned song; not on the engine's thread.  True = found one. */
    fun search(): Boolean {
        val q: IntArray; val long: List<IntArray>; val late: List<Float>; val list: List<LearnedSong>; val stamp: Long
        synchronized(this) { if (on != null || book != null || songs.isEmpty()) return false; q = ear.last(SongPrinter.QUERY) ?: return false; val all = listOf(ear) + between; long = all.map { e -> e.last(min(600, (e.seconds * SongPrinter.RATE + 0.5f).toInt())) ?: IntArray(0) }; late = all.map { it.since }; list = songs; stamp = ear.total }
        class Hit(val s: LearnedSong, val o: Int, val d: Float)
        val hits = ArrayList<Hit>()
        for (s in list) { val p = s.print.toIntArray(); for (o in 0..p.size - q.size) { val d = SongPrinter.at(q, p, o, SongPrinter.MATCH + 0.04f); if (d < SongPrinter.MATCH + 0.04f) hits += Hit(s, o, d) } }
        val top = hits.minByOrNull { it.d } ?: return false; if (top.d > SongPrinter.MATCH) return false
        // the same loop comes back in many songs: of the places that fit, the one whose past fits as well
        class Fit(val s: LearnedSong, val end: Int, val by: Int, val d: Float)
        fun past(h: Hit): Fit { var best = Fit(h.s, h.o + q.size, 0, 1f)
            for ((i, l) in long.withIndex()) if (l.size >= q.size) for (k in -1..1) { val end = h.o + q.size + k; val n = min(l.size, end); val d = SongPrinter.at(l.copyOfRange(l.size - n, l.size), h.s.print, end - n); if (d < best.d) best = Fit(h.s, end, i, d) }
            return best }
        val fit = hits.filter { it.d < top.d + 0.1f }.map { past(it) }.sortedBy { it.d }; val h = fit[0]; val d = h.d
        val rival = fit.firstOrNull { it.s !== h.s || abs(it.end - h.end) > 20 }
        if (rival != null && rival.d < d + (if (long[0].size < 160) 0.05f else 0.02f) && long[0].size < 450) return false                // not sure yet: listen on, meanwhile the show goes by ear
        synchronized(this) { if (on != null || book != null || songs.none { it === h.s }) return false
            on = h.s; t = (h.end + (ear.total - stamp)) / SongPrinter.RATE + late[h.by]; fixT = 0f; bad = 0; off = 0; walk = SongWalk(t) }
        return true
    }

    companion object {
        const val LEAST_S = 40f; const val LONGEST = 7200
        private const val NEAR = 12; private const val LOST = 0.4f
    }
}
