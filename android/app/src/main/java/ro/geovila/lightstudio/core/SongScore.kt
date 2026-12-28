package ro.geovila.lightstudio.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * What the phone remembers of a stretch of music it has heard in a show: its fingerprint, which cannot be played back, and
 * the score – when each blow comes, how hard it is and which part of the sound strikes.  No sound is kept.
 */
class SongScore(val id: Long, val print: IntArray, val loud: ByteArray, val bass: ByteArray, val at: IntArray, val what: ShortArray, val beats: IntArray, val drops: IntArray, val bpm: Float,
                /** The one that was heard right after this one, 0 = unknown. */
                val next: Long = 0L,
                /** So many times it has been heard; and when last (ms). */
                val heard: Int = 1, val last: Long = 0L,
                /** Which share of it had a drum to dance to, in percent, -1 = nobody has listened for that yet; and what the owner asked for: -1 softer, 1 stronger. */
                val drive: Int = -1, val wish: Int = 0) {
    val seconds: Float get() = print.size / SongPrinter.RATE
    /** Its drops and what climbs to them, as for a song that was learned by hand.  It has no name and no colours of its own, and in what mood the rest is the ear says better: perhaps only a piece of the song was heard. */
    val song: LearnedSong by lazy {
        LearnedSong.of("", print.toList(), loud.map { it.toFloat() }, bass.map { (it.toInt() and 255) / 255f }, beats.map { it / 1000f }, bpm, heard = drops.map { it / 1000f })
            .let { s -> s.copy(parts = if (s.drops.isEmpty()) emptyList() else s.parts.map { if (it.part == SongPart.BUILD.name || it.part == SongPart.DROP.name) it else it.copy(part = "") }) } }

    /** The first blow at or after [t] seconds. */
    fun from(t: Float): Int { val ms = (t * 1000f).toInt(); val i = at.binarySearch(ms); return if (i >= 0) i else -i - 1 }
    /** The hardest blow in [a]..[b] seconds, -1 = there is none. */
    fun hardest(a: Float, b: Float): Int { var i = from(a); var best = -1; var v = -1; while (i < at.size && at[i] < b * 1000f) { val w = what[i].toInt() and 0xFFFF; if (w shr 12 > v) { v = w shr 12; best = i }; i++ }; return best }
    fun kind(i: Int) = what[i].toInt() and 0xFFFF

    fun with(next: Long = this.next, heard: Int = this.heard, last: Long = this.last, at: IntArray = this.at, what: ShortArray = this.what, drops: IntArray = this.drops, drive: Int = this.drive, wish: Int = this.wish) = SongScore(id, print, loud, bass, at, what, beats, drops, bpm, next, heard, last, drive, wish)

    fun bytes(): ByteArray { val b = ByteArrayOutputStream(); DataOutputStream(b).use { o -> o.writeInt(MAGIC); o.writeLong(id); o.writeLong(next); o.writeInt(heard); o.writeLong(last); o.writeFloat(bpm)
        o.writeInt(print.size); for (v in print) o.writeInt(v); o.write(loud); o.write(bass); for (l in listOf(at, beats, drops)) { o.writeInt(l.size); for (v in l) o.writeInt(v) }; for (v in what) o.writeShort(v.toInt()); o.writeByte(drive); o.writeByte(wish) }
        return b.toByteArray() }

    companion object {
        private const val MAGIC = 0x47564D31
        /** So small a share (percent) of it had a drum to dance to: a soft song. */
        const val SOFT = 25
        /** null = this is not one, or it is damaged. */
        fun of(b: ByteArray): SongScore? = try { DataInputStream(ByteArrayInputStream(b)).use { i -> require(i.readInt() == MAGIC); val id = i.readLong(); val next = i.readLong(); val heard = i.readInt(); val last = i.readLong(); val bpm = i.readFloat()
            fun size() = i.readInt().also { require(it in 0..1_000_000 && it <= b.size) }
            val n = size(); val print = IntArray(n) { i.readInt() }; val loud = ByteArray(n).also { i.readFully(it) }; val bass = ByteArray(n).also { i.readFully(it) }
            val l = List(3) { IntArray(size()) { i.readInt() } }; val what = ShortArray(l[0].size) { i.readShort() }
            val more = i.available() >= 2          // those of older versions end here
            SongScore(id, print, loud, bass, l[0], what, l[1], l[2], bpm, next, heard, last, if (more) i.readByte().toInt() else -1, if (more) i.readByte().toInt() else 0) } } catch (_: Exception) { null }
    }
}

/** Where the music is now in a [SongScore]: [t] seconds from its beginning; [sure] = its blows are heard where the score has them. */
class ScoreCue(val score: SongScore, val t: Float, val sure: Boolean, val map: SongCue?)

/**
 * Remembers by itself what is played while Super Sync runs, and knows it again.  Everything heard goes on a tape of
 * fingerprints and blows; the last seconds of it are looked for in all that was heard before ([search], on another
 * thread).  Once found, the place is followed by the fingerprint and, to a few thousandths of a second, by the blows.
 *
 * With every hearing the score gets better: what is heard again counts more, what was only a clap or a shout fades away.
 * Times are those of the sound ([AudioFeatures.t]) and not of the pictures, so that a slow picture does not blur them.
 */
class ScoreKeeper(private val clock: () -> Long = System::currentTimeMillis) {
    /** Called with what has to be written or deleted; must not block. */
    var onSave: (SongScore) -> Unit = {}
    var onDrop: (Long) -> Unit = {}
    private var book: List<SongScore> = emptyList()
    val scores: List<SongScore> @Synchronized get() = book
    @Synchronized fun load(l: List<SongScore>) { book = l.sortedBy { it.last }; on = null }
    @Synchronized fun forget() { for (s in book) onDrop(s.id); book = emptyList(); clear() }

    // ---- the tape: everything since the last silence, in seconds of the ear
    private var ear = SongPrinter(QUERY_MOST); private var between = others()
    private fun others() = List(3) { SongPrinter(QUERY_MOST, phase = 0.025f * (it + 1)) }
    private class Ints { var a = IntArray(1024); var n = 0; fun add(v: Int) { if (n == a.size) a = a.copyOf(2 * n); a[n++] = v }; fun cut(k: Int) { a.copyInto(a, 0, k, n); n -= k } }
    private val print = Ints(); private val loud = Ints(); private val bass = Ints(); private val sureness = Ints()          // one for every step of the ear, from [first] on
    private val blowT = Ints(); private val blowW = Ints(); private val beatT = Ints(); private val dropT = Ints(); private val tempos = ArrayList<Float>()          // milliseconds of the ear
    private var first = 0L; private var t0 = 0f; private var begun = false; private var from = 0L; private var after = 0L
    /** New music before the beginning of the known one: it is kept as soon as the place has proved right; -1 = none. */
    private var fresh = -1L
    private var was = -1f; private var now = 0f; private var quiet = 0f; private var blowSeen = -1; private var beatSeen = -1; private var dropped = false

    // ---- the place in a known one
    private var on: SongScore? = null; private var shift = 0f; private var bad = 0; private var off = 0; private var fixT = 0f; private var agree = 0f; private var since = 0f; private var walk = SongWalk()
    private val mineT = Ints(); private val mineW = Ints(); private var heardFrom = 0f
    val playing: SongScore? get() = on
    /** Seconds of new music on the tape. */
    val taped: Float @Synchronized get() = if (on != null || !begun) 0f else (ear.total - from) / SongPrinter.RATE

    private fun ms(v: Float) = Math.round(v * 1000f)
    private fun clear() { ear = SongPrinter(QUERY_MOST); between = others(); for (l in listOf(print, loud, bass, sureness, blowT, blowW, beatT, dropT, mineT, mineW)) l.n = 0; tempos.clear(); moodS = 0f; moodUp = 0f; wished = 0; first = 0L; begun = false; from = 0L; after = 0L; fresh = -1L; on = null; quiet = 0f; was = -1f }

    /** The show has just played a drop that it found by ear, or it began [ago] seconds ago. */
    @Synchronized fun dropHeard(ago: Float = 0f) { dropped = true; dropAgo = ago }
    private var dropAgo = 0f
    /** How much of a drum to dance to the ear finds now, 0..1, once in every picture while there is music. */
    @Synchronized fun mood(drive: Float, dt: Float) { if (begun && quiet == 0f) { moodS += dt; if (drive > 0.5f) moodUp += dt } }
    private var moodS = 0f; private var moodUp = 0f
    private fun mood(): Int = if (moodS < 25f) -1 else (100f * moodUp / moodS + 0.5f).toInt().coerceIn(0, 100)
    /** The owner wants the song that plays softer (-1), stronger (1) or as it sounds (0), and so it stays. */
    @Synchronized fun wish(w: Int) { wished = w; on?.let { val s = it.with(wish = w); put(s); on = s } }
    private var wished = 0
    /** The show is over, or somebody has changed the mode: what is on the tape is kept. */
    @Synchronized fun end() { if (!begun && on == null) return; close(); clear() }

    /** Once in every picture; null = this music is new, or it is not known yet where in it we are. */
    @Synchronized fun step(a: AudioFeatures, dt: Float): ScoreCue? {
        val d = if (was < 0f) 0f else a.t - was
        if (d < 0f || d > 1.5f) { end(); was = a.t; now = a.t; blowSeen = a.blows; beatSeen = a.beatCount; return null }
        was = a.t; now += dt; val lag = a.t - now; if (abs(lag) > 0.15f) now = a.t else now += lag * min(1f, dt * 6f)
        quiet = if (a.silent) quiet + dt else 0f
        if (quiet > 1.4f) { end(); was = a.t; now = a.t; return null }
        if (!begun) { if (a.silent) { blowSeen = a.blows; beatSeen = a.beatCount; return null }; begun = true; blowSeen = a.blows; beatSeen = a.beatCount }
        if (d > 0f) {
            val ticked = ear.feed(a, d); if (on == null) for (b in between) b.feed(a, d)
            t0 = a.t - ear.total / SongPrinter.RATE - ear.since
            if (ticked) { print.add(ear.last(1)!![0]); loud.add(Math.round(if (a.silent) -70f else if (a.loudDb.isNaN()) 20f * log10(0.05f + a.energy) else 0.5f * a.loudDb + 0.5f * a.fullDb).coerceIn(-70, 20)); bass.add((a.bass * 255f).toInt().coerceIn(0, 255))
                sureness.add(if (a.bpm > 0f && a.bpmConfidence > 0.3f) 1 else 0); if (ear.total % 10 == 0L && a.bpm > 0f && a.bpmConfidence > 0.3f) tempos += a.bpm }
            if (a.blows != blowSeen) { blowSeen = a.blows; val t = a.blowAt - t0; if (t > 0f) { blowT.add(ms(t)); blowW.add(a.blowWhat); if (on != null) { mineT.add(ms(t + shift)); mineW.add(a.blowWhat) } } }
            if (a.beatCount != beatSeen) { if (!a.silent && ear.total > 0) beatT.add(ms(a.t - t0)); beatSeen = a.beatCount }
            if (dropped) { val at = ms(a.t - t0 - dropAgo); if (at > 0 && (0 until dropT.n).none { abs(dropT.a[it] - at) < 6000 }) dropT.add(at) }
        }
        dropped = false
        val s = on
        if (s == null) { if (ear.total - from > MOST_STEPS) { save(from, ear.total, 0L); from = ear.total }; return null }
        val t = now - t0 + shift; since += dt
        if (fresh >= 0 && agree > SURE && (since > 12f || t > s.seconds - 1f)) settle(s)
        if (t > s.seconds + 0.3f) { fresh = -1L; val n = book.firstOrNull { it.id == s.next }; val at = ear.total - ((t - s.seconds) * SongPrinter.RATE).toLong(); leave(s.seconds)
            if (n == null) { from = at; after = s.id; restart(); return null }
            board(n, shift - s.seconds, 2, at); return null }
        fixT += dt; if (fixT >= 1f && !a.silent) { fixT = 0f; if (!follow(s)) { leave(t - 5f); from = if (fresh >= 0) fresh else { after = 0L; ear.total - 50 }; fresh = -1L; restart(); return null } }
        return ScoreCue(s, t, agree > SURE, walk.cue(s.song, t, a))
    }
    private fun restart() { between = others() }

    // ------------------------------------------------------------------------------ keeping

    /** What is on the tape from step [at] to [to] becomes a score of its own, if it is music and long enough. */
    private fun save(at: Long, to: Long, next: Long, least: Float = LEAST_S) {
        val a = max(0L, at - first).toInt(); val b = min(print.n.toLong(), to - first).toInt(); val n = b - a; if (n < least * SongPrinter.RATE) return
        var sure = 0; for (i in a until b) sure += sureness.a[i]; if (sure < 0.35f * n) return          // people talking are not music
        val lo = ((first + a) * 1000L / SongPrinter.RATE.toLong()).toInt(); val hi = lo + (n * 1000L / SongPrinter.RATE.toLong()).toInt()
        fun cut(l: Ints) = (0 until l.n).filter { l.a[it] in lo until hi }
        val k = cut(blowT); if (k.size < n / SongPrinter.RATE * 0.4f) return
        var id = clock(); while (book.any { it.id == id }) id++
        val s = SongScore(id, print.a.copyOfRange(a, b), ByteArray(n) { loud.a[a + it].toByte() }, ByteArray(n) { bass.a[a + it].toByte() }, IntArray(k.size) { blowT.a[k[it]] - lo }, ShortArray(k.size) { blowW.a[k[it]].toShort() },
            cut(beatT).map { beatT.a[it] - lo }.toIntArray(), cut(dropT).map { dropT.a[it] - lo }.toIntArray(), if (tempos.isEmpty()) 0f else tempos.sorted()[tempos.size / 2], next, 1, clock(), mood(), wished)
        book = book + s; onSave(s)
        if (after != 0L) { val p = book.firstOrNull { it.id == after }; if (p != null && p.next == 0L) put(p.with(next = id)) }
        after = if (next == 0L) id else 0L; tempos.clear(); moodS = 0f; moodUp = 0f; wished = 0; trim()
    }
    private fun put(s: SongScore) { book = book.map { if (it.id == s.id) s else it }; onSave(s) }
    /** The oldest ones go when it gets too much; those that were heard only once go first. */
    private fun trim() { var n = book.sumOf { it.print.size }; while (n > ALL_STEPS || book.size > ALL) { val s = book.filter { it !== on }.minWithOrNull(compareBy({ if (it.heard > 1) 1 else 0 }, { it.last })) ?: return; book = book - s; n -= s.print.size; onDrop(s.id) } }

    /** The place in [s] is right: what was heard before its beginning is new, it is kept, too, and leads to it. */
    private fun settle(s: SongScore) { val f = (ear.total - fresh) / SongPrinter.RATE - (now - t0 + shift); if (f > 12f) save(fresh, fresh + (f * SongPrinter.RATE).toLong(), s.id, 12f); after = 0L; fresh = -1L }

    private fun close() { val s = on
        if (s != null && fresh >= 0) { if (agree > SURE) settle(s) else { on = null; from = fresh; fresh = -1L } }
        if (on != null) leave(now - t0 + shift - quiet) else save(from, ear.total - (quiet * SongPrinter.RATE).toLong(), 0L) }

    /** Another score is on from now; [near] seconds of doubt are left to it. */
    private fun board(s: SongScore, by: Float, doubt: Int, at: Long) { on = s; if (wished != 0 && wished != s.wish) { val w = s.with(wish = wished); put(w); on = w }; wished = 0; shift = by; bad = doubt; off = 0; fixT = 0f; since = 0f; agree = if (doubt > 0) 0f else agree; walk = SongWalk(now - t0 + shift); mineT.n = 0; mineW.n = 0; heardFrom = now - t0 + shift; from = at; s.song }

    /** The known one is over or lost at [end]: what was heard of it makes it better. */
    private fun leave(end: Float) {
        val s = on ?: return; on = null; val a = heardFrom + 0.3f; val b = end - 0.3f; if (b - a < 20f || agree < 0.35f) return
        val n = min(s.heard, 4).toFloat(); val used = BooleanArray(mineT.n); val out = ArrayList<IntArray>(); var early = 0
        for (i in s.at.indices) { val w = s.kind(i); if (s.at[i] < a * 1000f || s.at[i] > b * 1000f) { out += intArrayOf(s.at[i], w); continue }
            while (early < mineT.n && mineT.a[early] < s.at[i] - 1000) early++
            var j = -1; for (q in early until mineT.n) { if (mineT.a[q] > s.at[i] + 1000) break; if (!used[q] && abs(mineT.a[q] - s.at[i]) < 40 && (j < 0 || abs(mineT.a[q] - s.at[i]) < abs(mineT.a[j] - s.at[i]))) j = q }
            val h = if (j < 0) 0 else mineW.a[j]; if (j >= 0) used[j] = true
            fun mix(f: (Int) -> Float) = (n * f(w) + f(h)) / (n + 1f)
            val m = BlowKind.pack(mix(BlowKind::all), mix(BlowKind::low), mix(BlowKind::mid), mix(BlowKind::high)); if (BlowKind.all(m) >= FAINT) out += intArrayOf(if (j < 0) s.at[i] else Math.round((n * s.at[i] + mineT.a[j]) / (n + 1f)), m) }
        // what was not there before begins small and has to come again
        for (q in used.indices) if (!used[q] && mineT.a[q] > a * 1000f && mineT.a[q] < b * 1000f) { val w = mineW.a[q]; val k = 1f / (n + 1f); val m = BlowKind.pack(k * BlowKind.all(w), k * BlowKind.low(w), k * BlowKind.mid(w), k * BlowKind.high(w)); if (BlowKind.all(m) >= FAINT) out += intArrayOf(mineT.a[q], m) }
        out.sortBy { it[0] }
        // a song without a drum to dance to has no drops: those that were found in it once were mistakes
        val m = mood(); val d = if (m < 0) s.drive else if (s.drive < 0) m else Math.round((n * s.drive + m) / (n + 1f)); moodS = 0f; moodUp = 0f; wished = 0
        put(s.with(heard = s.heard + 1, drive = d, drops = if (d in 0..SongScore.SOFT) IntArray(0) else s.drops, last = clock(), at = IntArray(out.size) { out[it][0] }, what = ShortArray(out.size) { out[it][1].toShort() }))
    }

    // ------------------------------------------------------------------------------ finding and following

    /** How well the blows of the last seconds fit those of [s] when the music is [by] later there: the best place near it, 0..1 = the share of them that is met, and how much better than anywhere. */
    private fun fit(s: SongScore, by: Float, blows: List<IntArray>, reach: Int): Triple<Int, Float, Float> {
        var best = 0; var top = -1f; var sum = 0f; var n = 0
        for (o in -reach..reach step 3) { var hit = 0f; var all = 0f
            for (b in blows) { val t = b[0] + ms(by) + o; val i = s.at.binarySearch(t).let { if (it >= 0) it else -it - 1 }; var d = 99; if (i < s.at.size) d = s.at[i] - t; if (i > 0) d = min(d, t - s.at[i - 1])
                val w = min(3f, BlowKind.all(b[1])); all += w; if (d < 30) hit += w * (1f - d / 30f) }
            val v = if (all <= 0f) 0f else hit / all; sum += v; n++; if (v > top + 1e-4f || v > top - 1e-4f && abs(o) < abs(best)) { top = v; best = o } }
        return Triple(best, top, top - sum / n)
    }
    private fun lately(s: Float): List<IntArray> { val o = ArrayList<IntArray>(); var i = blowT.n - 1; while (i >= 0 && blowT.a[i] > (now - t0 - s) * 1000f) { o += intArrayOf(blowT.a[i], blowW.a[i]); i-- }; return o }

    private fun follow(s: SongScore): Boolean {
        val q = ear.last(60) ?: ear.last(30) ?: return true; val here = Math.round((ear.total / SongPrinter.RATE + shift) * SongPrinter.RATE) - q.size
        var best = 1f; var o = 0; for (k in -NEAR..NEAR) { val d = at(q, s.print, here + k); if (d < best - 1e-6f || d < best + 1e-6f && abs(k) < abs(o)) { best = d; o = k } }
        val lost = best > LOST; if (lost) { if (++bad >= 4) return false } else bad = 0
        if (!lost && abs(o) > 3) { if (++off >= 2) { shift += o / SongPrinter.RATE; off = 0; agree = 0f }; return true } else off = 0
        // the fingerprint knows the place to a tenth of a second, the blows to a hundredth of that
        val b = lately(8f); if (b.size >= 6) { val (by, hit, more) = fit(s, shift, b, if (agree > SURE) 45 else 105)
            val good = if (more > 0.12f) hit else 0.5f * hit; agree += (good - agree) * (if (since < 4f) 0.8f else 0.4f); if (good > 0.4f) shift += by / 1000f * (if (agree > SURE) 0.5f else 1f) } else agree *= 0.8f
        return true
    }
    private fun at(q: IntArray, p: IntArray, o: Int): Float { var d = 0; for (i in q.indices) d += if (o + i in p.indices) Integer.bitCount(q[i] xor p[o + i]) else 16; return d / (31f * q.size) }

    /** Looks for the last seconds in everything that was heard before; not on the engine's thread.  True = found. */
    fun search(): Boolean {
        val q: IntArray; val long: List<IntArray>; val late: List<Float>; val list: List<SongScore>; val stamp: Long; val b: List<IntArray>
        synchronized(this) { if (on != null || !begun || book.isEmpty()) return false; val n = min(QUERY, (ear.total - from).toInt()); if (n < QUERY) return false
            q = ear.last(QUERY) ?: return false; val all = listOf(ear) + between; long = all.map { e -> e.last(min(min(QUERY_MOST, (ear.total - from).toInt()), (e.seconds * SongPrinter.RATE + 0.5f).toInt())) ?: IntArray(0) }; late = all.map { it.since }; list = book; stamp = ear.total; b = lately(12f) }
        class Hit(val s: SongScore, val o: Int, val d: Float)
        val hits = ArrayList<Hit>()
        for (s in list) for (o in 0..s.print.size - q.size) { val d = SongPrinter.at(q, s.print, o, MATCH + 0.05f); if (d < MATCH + 0.05f) hits += Hit(s, o, d) }
        val top = hits.minByOrNull { it.d } ?: return false; if (top.d > MATCH) return false
        class Fit(val s: SongScore, val end: Int, val by: Int, val d: Float)
        fun past(h: Hit): Fit { var best = Fit(h.s, h.o + q.size, 0, 1f)
            for ((i, l) in long.withIndex()) if (l.size >= q.size) for (k in -1..1) { val end = h.o + q.size + k; val n = min(l.size, end); if (end > h.s.print.size || n < 1) continue; val d = at(l.copyOfRange(l.size - n, l.size), h.s.print, end - n); if (d < best.d) best = Fit(h.s, end, i, d) }
            return best }
        val fits = hits.sortedBy { it.d }.take(200).map { past(it) }.sortedBy { it.d }; val h = fits[0]
        // the same loop comes back in the same song and in others: which place it is, the past says, and then the blows
        val rivals = fits.filter { it.d < h.d + (if (long[0].size < 160) 0.05f else 0.02f) }.distinctBy { it.s.id to (it.end + 5) / 10 }.take(12)
        synchronized(this) {
            if (on != null || !begun || list !== book && book.none { it === h.s }) return false
            fun by(f: Fit) = f.end / SongPrinter.RATE + late[f.by] - (stamp / SongPrinter.RATE + late[0])
            val scored = rivals.filter { r -> book.any { it === r.s } }.map { Triple(it, fit(it.s, by(it), b, 105), by(it)) }.sortedByDescending { it.second.second }; val w = scored.firstOrNull() ?: return false
            val clear = w.second.second > 0.45f && w.second.third > 0.12f; val second = scored.firstOrNull { it !== w && (it.first.s !== w.first.s || abs(it.first.end - w.first.end) > 5) }
            if (second != null && second.second.second > w.second.second - 0.06f && long[0].size < 450) return false                // not sure yet: listen on, meanwhile the show goes by ear
            if (!clear && w.first.d > 0.25f) return false
            val s = w.first.s; val shiftTo = w.third + w.second.first / 1000f; val place = now - t0 + shiftTo
            fresh = if ((ear.total - from) / SongPrinter.RATE - place > 12f) from else -1L; if (fresh < 0) after = 0L
            agree = if (clear) w.second.second else 0f; board(s, shiftTo, 0, ear.total)
        }
        return true
    }

    companion object {
        const val LEAST_S = 40f; const val QUERY = 70; const val MATCH = 0.3f; private const val QUERY_MOST = 600; const val SURE = 0.42f
        private const val NEAR = 8; private const val LOST = 0.38f; private const val FAINT = 1f
        /** A quarter of an hour without a pause is one piece. */
        private const val MOST_STEPS = 9000L
        /** All together: about twenty hours of music, less than ten megabytes. */
        const val ALL_STEPS = 720_000; const val ALL = 600
    }
}
