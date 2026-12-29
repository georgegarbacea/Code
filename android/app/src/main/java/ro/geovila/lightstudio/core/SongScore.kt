package ro.geovila.lightstudio.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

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
                val drive: Int = -1, val wish: Int = 0,
                /** How strongly its rhythm drives and how far a crescendo has got, as [MusicSense] heard them, 0..100 for every step; empty = heard before the ear knew that. */
                val strong: ByteArray = NONE, val swell: ByteArray = NONE,
                /** Every stroke of the bass, on the beat or beside it ([BassEar]): when (ms), how strong, 0..100, and how loud, dB, and whether it stands out from the others (1; 2 = only seen when looking back, [BassLook]; 3 = the ear has caught it, but it only leads into such a one: the light waits for that); empty = heard before the ear knew that. */
                val low: IntArray = NO_INTS, val lowF: ByteArray = NONE, val lowL: ByteArray = NONE, val lowP: ByteArray = NONE) {
    val seconds: Float get() = print.size / SongPrinter.RATE
    /** Its drops and what climbs to them, as for a song that was learned by hand.  It has no name and no colours of its own, and in what mood the rest is the ear says better: perhaps only a piece of the song was heard. */
    val song: LearnedSong by lazy {
        LearnedSong.of("", print.toList(), loud.map { it.toFloat() }, bass.map { (it.toInt() and 255) / 255f }, beats.map { it / 1000f }, bpm, heard = drops.map { it / 1000f })
            .let { s -> s.copy(parts = if (s.drops.isEmpty()) emptyList() else s.parts.map { if (it.part == SongPart.BUILD.name || it.part == SongPart.DROP.name) it else it.copy(part = "") }) }.let { s -> onTheBlow(s) } }

    /**
     * The map is drawn from the loudness, a tenth of a second at a time, and may be half a second or, where the song comes back
     * in two steps, some bars beside the truth.  The blows are known to a few thousandths: a drop is the first one with the full
     * weight of the drum after some beats without; a weak one that leads into it is not one.
     */
    private fun onTheBlow(m: LearnedSong): LearnedSong {
        class Blow(val t: Float, var low: Float, val db: Int = 0)
        val l = ArrayList<Blow>(); for (i in at.indices) { val w = BlowKind.low(kind(i)); if (w < 1.5f) continue; val v = at[i] / 1000f; val z = l.lastOrNull(); if (z != null && v - z.t < 0.13f) z.low = max(z.low, w) else l += Blow(v, w) }
        // the ear for the bass knows it better: a noise that grows has low blows, too, but not the weight of the drum
        if (low.size > 24) { l.clear(); for (i in low.indices) if (lowP.size != low.size || lowP[i] != TWO) l += Blow(low[i] / 1000f, lowF[i] / 100f, if (lowL.size == low.size) lowL[i].toInt() else 0) }
        if (l.size < 12) return m
        val hard = 0.72f * l.map { it.low }.sorted()[l.size * 95 / 100]; val loud = l.map { it.db }.sorted()[l.size * 95 / 100] - 7; val beat = (if (bpm > 40f) 60f / bpm else 0.5f).coerceIn(0.3f, 0.75f); var s = m
        for (d in m.drops) { var best = -1f; var top = 0f
            for (i in 1 until l.size) { val b = l[i]; if (b.t < d - 4f || b.low < hard || b.db < loud) continue; if (b.t > d + 1.2f) break
                var j = i - 1; while (j > 0 && (l[j].low < 0.6f * b.low || l[j].db < b.db - 7)) j--; val hole = (b.t - l[j].t) / beat; if (hole < 2.3f || l.count { it.t > b.t + 0.2f * beat && it.t < b.t + 4.5f * beat } < 2) continue
                val w = min(hole, 8f) - 0.8f * abs(b.t - d); if (w > top) { top = w; best = b.t } }
            if (best >= 0f && s.drops.none { it != d && abs(it - best) < 4f }) s = s.copy(drops = s.drops.filter { it != d }).dropAt(best) }
        return s.copy(exact = true)
    }
    /** 0..1: how loud it is at [t] seconds, against its own quiet and loud places; -1 = unknown, or it is as loud all the time. */
    fun might(t: Float): Float { val i = (t * SongPrinter.RATE).toInt(); return if (i in mights.indices) mights[i] else -1f }
    private val mights: FloatArray by lazy {
        val n = loud.size; if (n < 200) FloatArray(0) else { val v = FloatArray(n) { i -> var m = 0f; var c = 0; for (j in max(0, i - 4)..min(n - 1, i + 4)) { m += loud[j]; c++ }; m / c }; val o = v.copyOf().also { it.sort() }; val lo = o[n / 10]; val hi = o[n * 95 / 100]
            if (hi - lo < 2.5f) FloatArray(0) else FloatArray(n) { ((v[it] - lo) / max(5f, hi - lo)).coerceIn(0f, 1f) } } }

    /** 0..1: the strength of its rhythm at [t] seconds, -1 = unknown. */
    private val tells: Boolean by lazy { strong.any { it > 0 } }
    fun force(t: Float): Float { if (!tells) return -1f; val x = t * SongPrinter.RATE - 0.5f; if (strong.isEmpty() || x < 0f || x > strong.size - 1) return -1f; val i = x.toInt(); val a = strong[i]; val b = strong[min(strong.size - 1, i + 1)]; return if (a < 0 || b < 0) -1f else (a + (b - a) * (x - i)) / 100f }
    /** The ways up to its drops, from..to in seconds: from where the low drum goes or the noise begins, two bars at least and eight at most. */
    val climbs: List<FloatArray> by lazy {
        val beat = (if (bpm > 40f) 60f / bpm else 0.5f).let { var b = it; while (b > 0.7f) b /= 2f; while (b < 0.35f) b *= 2f; b }
        val low = at.indices.filter { BlowKind.drum(kind(it)) }.map { at[it] / 1000f }.toFloatArray()
        fun count(a: Float, b: Float): Int { 
            fun pos(v: Float) = low.binarySearch(v).let { if (it >= 0) it else -it - 1 }
            return pos(b) - pos(a) }
        val usual = (0 until (seconds / 2f).toInt()).map { count(2f * it, 2f * it + 2f) }.sorted().let { if (it.isEmpty()) 0 else it[it.size * 7 / 10] }
        song.drops.mapIndexed { n, d ->
            val first = max(d - 32f * beat, max(0f, if (n > 0) song.drops[n - 1] + 8f * beat else 0f)); var from = d - 8f * beat
            if (usual >= 2) { var v = d - 0.5f; while (v > first && !(count(v - 2f, v) >= 0.6f * usual && count(v - 4f, v - 2f) >= 0.6f * usual)) v -= 0.25f; from = min(from, v) }
            if (swell.isNotEmpty()) { var i = min(swell.size - 1, ((d - 1f) * SongPrinter.RATE).toInt()); if (i >= 0 && swell[i] > 12) { while (i > 0 && swell[i] > 6) i--; from = min(from, i / SongPrinter.RATE) } }
            floatArrayOf(max(from, first), d) }.filter { it[1] - it[0] > 2f } }
    /** 0..1: how far the way up to the next drop has got at [t] seconds; 0 = none leads there now. */
    fun rise(t: Float): Float { for (c in climbs) if (t >= c[0] && t < c[1]) return ((t - c[0]) / (c[1] - c[0])).coerceIn(0.01f, 1f); return 0f }

    private var gridOf = -1; private var gridSpb = 0f; private var gridAt = Float.NaN
    /**
     * Where in the beat the song is at [t] seconds, 0..1, from its strokes before and after that moment, NaN = they do not say.  What
     * lies on the other side of a drop does not count: there the beat may have begun anew.
     */
    fun phase(t: Float, spb: Float): Float {
        val drop = song.drops.lastOrNull { it <= t + 0.03f } ?: -99f; val n = (t * 2f).toInt() * 64 + (song.drops.count { it <= t + 0.03f } and 63)
        if (n != gridOf || abs(spb - gridSpb) > 0.002f) { gridOf = n; gridSpb = spb; val next = song.drops.firstOrNull { it > t + 0.03f } ?: 1e9f; val i0 = from(max(t - 3.5f, drop - 0.05f)); val i1 = from(min(t + 4.5f, next - 0.05f))
            var best = 0f; var other = 0f; var bi = -1
            fun w(i: Int) = min(BlowKind.all(kind(i)), 6f) + 1.2f * min(BlowKind.low(kind(i)), 6f)
            fun off(i: Int, c: Float): Float { val x = (at[i] / 1000f - c) / spb; return x - floor(x + 0.5f) }
            fun sum(c: Float): Float { var s = 0f; for (j in i0 until i1) { val d = abs(off(j, c)); if (d < 0.1f) s += w(j) * (1f - d / 0.1f) }; return s }
            for (i in i0 until i1) { val s = sum(at[i] / 1000f); if (s > best) { best = s; bi = i } }
            gridAt = Float.NaN
            if (bi >= 0 && i1 - i0 >= 6) { val c = at[bi] / 1000f; var o = 0f; var sw = 0f; var many = 0
                for (i in i0 until i1) { val d = off(i, c); if (abs(d) > 0.16f) other = max(other, sum(at[i] / 1000f)) else { o += d * w(i); sw += w(i); many++ } }
                if (many >= 4 && other < 0.72f * best) gridAt = c + o / sw * spb } }
        if (gridAt.isNaN()) return Float.NaN
        val x = (t - gridAt) / spb; return x - floor(x)
    }

    /** The first blow at or after [t] seconds. */
    fun from(t: Float): Int { val ms = (t * 1000f).toInt(); val i = at.binarySearch(ms); return if (i >= 0) i else -i - 1 }
    /** The hardest blow in [a]..[b] seconds, -1 = there is none. */
    fun hardest(a: Float, b: Float): Int { var i = from(a); var best = -1; var v = -1; while (i < at.size && at[i] < b * 1000f) { val w = what[i].toInt() and 0xFFFF; if (w shr 12 > v) { v = w shr 12; best = i }; i++ }; return best }
    fun kind(i: Int) = what[i].toInt() and 0xFFFF

    fun with(next: Long = this.next, heard: Int = this.heard, last: Long = this.last, at: IntArray = this.at, what: ShortArray = this.what, drops: IntArray = this.drops, drive: Int = this.drive, wish: Int = this.wish, strong: ByteArray = this.strong, swell: ByteArray = this.swell, low: IntArray = this.low, lowF: ByteArray = this.lowF, lowL: ByteArray = this.lowL, lowP: ByteArray = this.lowP, beats: IntArray = this.beats) = SongScore(id, print, loud, bass, at, what, beats, drops, bpm, next, heard, last, drive, wish, strong, swell, low, lowF, lowL, lowP)
    /** How strong the strongest stroke of the bass in [a]..[b] seconds is, 0 = there is none. */
    fun bassIn(a: Float, b: Float): Float { var i = lowFrom(a); var f = 0; while (i < low.size && low[i] < b * 1000f) { if (!leads(i)) f = max(f, lowF[i].toInt()); i++ }; return f / 100f }
    private fun leads(i: Int) = lowP.size == low.size && lowP[i] == THREE
    private fun lowFrom(t: Float) = low.binarySearch((t * 1000f).toInt()).let { if (it >= 0) it else -it - 1 }
    /** Is one of [chosen] in [a]..[b] seconds? */
    fun chosenIn(a: Float, b: Float): Boolean { var i = lowFrom(a); while (i < low.size && low[i] < b * 1000f) if (chosen[i++]) return true; return false }
    /** So many seconds after [t] the next of [chosen] come, as far as [into] goes and not further than [FLASHES_S]; how many they are. */
    fun chosenAfter(t: Float, into: FloatArray): Int { var n = 0; var i = lowFrom(t); while (n < into.size && i < low.size && low[i] < (t + FLASHES_S) * 1000f) { if (chosen[i]) into[n++] = max(0f, low[i] / 1000f - t); i++ }; return n }
    /** Is the next stroke after [t] one without a flash, and does it come within [s] seconds? */
    fun idle(t: Float, s: Float): Boolean { var i = lowFrom(t); while (i < low.size && leads(i)) i++; return i < low.size && !chosen[i] && low[i] < (t + s) * 1000f }
    /**
     * Only three flashes a second are allowed, and many songs have more strokes than that.  Whoever comes first would leave
     * nothing for the strong one after it; but the song is known, so the best are chosen before: as much strength as possible
     * with at most three in any [FLASHES_S].  Where the bass plays on the beats and is not weaker there than between them, those
     * on the beat come first: of a line of strokes that are all alike the light plays every beat, and not any three of five.
     * Everywhere else those come first that stand out.
     */
    val chosen: BooleanArray by lazy {
        val n = low.size; val t = FloatArray(n) { low[it] / 1000f }; val on = BooleanArray(n); val beat = FloatArray(n) { 0.5f }; var k = 0
        for (i in 0 until n) { while (k < beats.size - 1 && beats[k + 1] <= low[i]) k++; if (k >= beats.size - 1 || beats[k] > low[i]) continue
            val g = beats[k + 1] - beats[k]; if (g in 300..1300) { val p = (low[i] - beats[k]).toFloat() / g; on[i] = p < 0.15f || p > 0.85f; beat[i] = g / 1000f } }
        // the drop is always seen, and what falls into the dark beat before it needs no light
        val after = FloatArray(n) { i -> song.drops.minByOrNull { abs(it - t[i]) }?.let { t[i] - it } ?: 99f }; fun out(i: Int) = leads(i) || after[i] > -DARK_S && after[i] < -0.04f
        val worth = FloatArray(n) { i -> var top = -200; var a = 0; var b = 0; var la = 0f; var lb = 0f
            fun see(j: Int) { val l = loudOf(j); if (abs(t[j] - t[i]) < 2f) top = max(top, l); if (on[j]) { a++; la += l } else { b++; lb += l } }
            var j = i; while (j >= 0 && t[i] - t[j] < 4f) see(j--); j = i + 1; while (j < n && t[j] - t[i] < 4f) see(j++)
            val line = smoothstep(0.5f, 0.8f, a * beat[i] / max(2f, min(t[i] + 4f, seconds) - max(t[i] - 4f, 0f))) * (if (a < 2 || b < 2) 1f else smoothstep(-3f, -1f, la / a - lb / b))
            if (out(i)) 0f else (if (abs(after[i]) <= 0.04f) 6f else 1f) * 10f.pow((loudOf(i) - top) / 10f) * (if (on[i]) 1f + 2f * line else 1f) * (if (lowP.size == n && lowP[i] > 0) 1f + 3f * (1f - line) else 1f) }
        // the best way through all of them: what has been shown in the last second decides what may still come, and nothing else does
        class Way(val worth: Float, val a: Int, val b: Int, val c: Int, val shown: Boolean, val from: Way?)
        var ways = listOf(Way(0f, -1, -1, -1, false, null))
        for (i in 0 until n) { val best = HashMap<Long, Way>()
            fun offer(w: Way) { val k = ((w.a + 1L) shl 42) or ((w.b + 1L) shl 21) or (w.c + 1L); val o = best[k]; if (o == null || w.worth > o.worth) best[k] = w }
            fun still(j: Int): Int = if (j >= 0 && t[i] - t[j] < FLASHES_S) j else -1
            for (w in ways) { val a = still(w.a); val b = still(w.b); val c = still(w.c)          // a is the oldest one
                offer(Way(w.worth, a, b, c, false, w)); if (a < 0 && !out(i) && (c < 0 || t[i] - t[c] > APART_S)) offer(Way(w.worth + worth[i], b, c, i, true, w)) }
            ways = best.values.toList() }
        val yes = BooleanArray(n); var w: Way? = ways.maxByOrNull { it.worth }; for (i in n - 1 downTo 0) { yes[i] = w!!.shown; w = w.from }; yes }
    private fun loudOf(i: Int): Int = if (lowL.size == low.size) lowL[i].toInt() else lowF[i] / 8

    fun bytes(): ByteArray { val b = ByteArrayOutputStream(); DataOutputStream(b).use { o -> o.writeInt(MAGIC); o.writeLong(id); o.writeLong(next); o.writeInt(heard); o.writeLong(last); o.writeFloat(bpm)
        o.writeInt(print.size); for (v in print) o.writeInt(v); o.write(loud); o.write(bass); for (l in listOf(at, beats, drops)) { o.writeInt(l.size); for (v in l) o.writeInt(v) }; for (v in what) o.writeShort(v.toInt()); o.writeByte(drive); o.writeByte(wish); if (strong.size == print.size && swell.size == print.size) { o.write(strong); o.write(swell); o.writeInt(low.size); for (v in low) o.writeInt(v); o.write(lowF); for (l in listOf(lowL, lowP)) o.write(if (l.size == low.size) l else ByteArray(low.size)) } }
        return b.toByteArray() }

    companion object {
        private val NONE = ByteArray(0); private val NO_INTS = IntArray(0); private const val TWO: Byte = 2; private const val THREE: Byte = 3
        private const val MAGIC = 0x47564D31
        /** So small a share (percent) of it had a drum to dance to: a soft song. */
        const val SOFT = 25
        /** In so many seconds there are three flashes at most, with a little to spare. */
        const val FLASHES_S = 1.1f
        /** The dark beat before a drop. */
        private const val DARK_S = 0.5f
        /** Nearer than that two strokes are one flash. */
        private const val APART_S = 0.21f
        /** null = this is not one, or it is damaged. */
        fun of(b: ByteArray): SongScore? = try { DataInputStream(ByteArrayInputStream(b)).use { i -> require(i.readInt() == MAGIC); val id = i.readLong(); val next = i.readLong(); val heard = i.readInt(); val last = i.readLong(); val bpm = i.readFloat()
            fun size() = i.readInt().also { require(it in 0..1_000_000 && it <= b.size) }
            val n = size(); val print = IntArray(n) { i.readInt() }; val loud = ByteArray(n).also { i.readFully(it) }; val bass = ByteArray(n).also { i.readFully(it) }
            val l = List(3) { IntArray(size()) { i.readInt() } }; val what = ShortArray(l[0].size) { i.readShort() }
            val more = i.available() >= 2          // those of older versions end here
            val drive = if (more) i.readByte().toInt() else -1; val wish = if (more) i.readByte().toInt() else 0; val full = n > 0 && i.available() >= 2 * n; val strong = if (full) ByteArray(n).also { i.readFully(it) } else NONE; val swell = if (full) ByteArray(n).also { i.readFully(it) } else NONE
            val m = if (full && i.available() >= 4) size() else 0; val low = IntArray(m) { i.readInt() }; val lowF = ByteArray(m).also { i.readFully(it) }; val lowL = ByteArray(m).also { i.readFully(it) }; val lowP = ByteArray(m).also { if (i.available() >= m) i.readFully(it) }
            SongScore(id, print, loud, bass, l[0], what, l[1], l[2], bpm, next, heard, last, drive, wish, strong, swell, low, lowF, lowL, lowP) } } catch (_: Exception) { null }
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
    /** Scores that were read from files; the song that plays now is left alone. */
    @Synchronized fun adopt(l: List<SongScore>) { val n = l.filter { it.id != on?.id }; if (n.isEmpty()) return; val ids = n.mapTo(HashSet()) { it.id }; book = book.filter { it.id !in ids } + n; for (s in n) onSave(s); trim() }
    @Synchronized fun forget() { for (s in book) onDrop(s.id); book = emptyList(); clear() }

    // ---- the tape: everything since the last silence, in seconds of the ear
    private var ear = SongPrinter(QUERY_MOST); private var between = others()
    private fun others() = List(3) { SongPrinter(QUERY_MOST, phase = 0.025f * (it + 1)) }
    private class Ints { var a = IntArray(1024); var n = 0; fun add(v: Int) { if (n == a.size) a = a.copyOf(2 * n); a[n++] = v }; fun cut(k: Int) { a.copyInto(a, 0, k, n); n -= k } }
    private val print = Ints(); private val loud = Ints(); private val bass = Ints(); private val sureness = Ints(); private val strong = Ints(); private val swell = Ints()          // one for every step of the ear, from [first] on
    private val blowT = Ints(); private val blowW = Ints(); private val beatT = Ints(); private val dropT = Ints(); private val lowT = Ints(); private val lowW = Ints(); private val lowL = Ints(); private var lowSeen = -1; private val tempos = ArrayList<Float>()          // milliseconds of the ear
    /** How loud the bass was, tenths of a decibel, one value for every [curveStep] seconds of the tape from the [curveFrom]th on: no more than a quarter of an hour of it, and it is never written down. */
    private val curve = Ints(); private var curveSeen = 0; private var curveFrom = 0; private var curveStep = 1f
    private var first = 0L; private var t0 = 0f; private var begun = false; private var from = 0L; private var after = 0L
    /** New music before the beginning of the known one: it is kept as soon as the place has proved right; -1 = none. */
    private var fresh = -1L
    private var was = -1f; private var now = 0f; private var quiet = 0f; private var blowSeen = -1; private var beatSeen = -1; private var dropped = false

    // ---- the place in a known one
    private var on: SongScore? = null; private var shift = 0f; private var bad = 0; private var off = 0; private var fixT = 0f; private var agree = 0f; private var since = 0f; private var walk = SongWalk()
    private val mineT = Ints(); private val mineW = Ints(); private val mineB = Ints(); private var drumB = 0; private var heardFrom = 0f
    val playing: SongScore? get() = on
    /** Seconds of new music on the tape. */
    val taped: Float @Synchronized get() = if (on != null || !begun) 0f else (ear.total - from) / SongPrinter.RATE

    private fun ms(v: Float) = Math.round(v * 1000f)
    private fun clear() { ear = SongPrinter(QUERY_MOST); between = others(); for (l in listOf(print, loud, bass, sureness, strong, swell, blowT, blowW, beatT, dropT, lowT, lowW, lowL, mineT, mineW, mineB, curve)) l.n = 0; drumB = 0; curveFrom = 0; tempos.clear(); moodS = 0f; moodUp = 0f; wished = 0; first = 0L; begun = false; from = 0L; after = 0L; fresh = -1L; on = null; quiet = 0f; was = -1f }

    /** The show has just played a drop that it found by ear, or it began [ago] seconds ago. */
    @Synchronized fun dropHeard(ago: Float = 0f) { dropped = true; dropAgo = ago }
    private var dropAgo = 0f
    /** How much of a drum to dance to the ear finds now, how strong its rhythm is and how far a crescendo has got, 0..1, once in every picture while there is music. */
    @Synchronized fun mood(drive: Float, dt: Float, force: Float = 0f, rise: Float = 0f) { forceNow = force; riseNow = rise; if (begun && quiet == 0f) { moodS += dt; if (drive > 0.5f) moodUp += dt } }
    private var moodS = 0f; private var moodUp = 0f; private var forceNow = 0f; private var riseNow = 0f; private var mineF = ByteArray(0); private var mineR = ByteArray(0)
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
        if (!begun) { if (a.silent) { blowSeen = a.blows; beatSeen = a.beatCount; return null }; begun = true; blowSeen = a.blows; beatSeen = a.beatCount; curveSeen = a.low?.curve?.n ?: 0; curveFrom = 0 }
        if (d > 0f) {
            val ticked = ear.feed(a, d); if (on == null) for (b in between) b.feed(a, d)
            t0 = a.t - ear.total / SongPrinter.RATE - ear.since
            if (ticked) { print.add(ear.last(1)!![0]); loud.add(Math.round(if (a.silent) -70f else if (a.loudDb.isNaN()) 20f * log10(0.05f + a.energy) else 0.5f * a.loudDb + 0.5f * a.fullDb).coerceIn(-70, 20)); bass.add((a.bass * 255f).toInt().coerceIn(0, 255))
                strong.add((100f * forceNow + 0.5f).toInt().coerceIn(0, 100)); swell.add((100f * riseNow + 0.5f).toInt().coerceIn(0, 100)); if (on != null) { val i = ((now - t0 + shift) * SongPrinter.RATE).toInt() - 1; if (i in mineF.indices) { mineF[i] = strong.a[strong.n - 1].toByte(); mineR[i] = swell.a[swell.n - 1].toByte() } }
                sureness.add(if (a.bpm > 0f && a.bpmConfidence > 0.3f) 1 else if (!a.silent && a.noteSure > 0.6f) 2 else 0); if (ear.total % 10 == 0L && a.bpm > 0f && a.bpmConfidence > 0.3f) tempos += a.bpm }
            if (a.blows != blowSeen) { blowSeen = a.blows; val t = a.blowAt - t0; if (t > 0f) { blowT.add(ms(t)); blowW.add(a.blowWhat); if (on != null) { mineT.add(ms(t + shift)); mineW.add(a.blowWhat) } } }
            a.low?.let { w -> if (w.hits != lowSeen) { if (lowSeen >= 0) { val t = w.at - t0; if (t > 0f) { lowT.add(ms(t)); lowW.add((100f * w.force + 0.5f).toInt()); lowL.add(Math.round(w.level).coerceIn(-100, 20)) } }; lowSeen = w.hits } else if (lowT.n > 0 && a.t - w.at < 0.15f) { val i = lowT.n - 1; lowW.a[i] = max(lowW.a[i], (100f * w.force + 0.5f).toInt()); lowL.a[i] = max(lowL.a[i], Math.round(w.level).coerceIn(-100, 20)) } }
            a.low?.curve?.let { c -> keepCurve(c) }
            if (a.beatCount != beatSeen) { if (!a.silent && ear.total > 0) { beatT.add(ms(a.t - t0)); if (on != null) { mineB.add(ms(a.t - t0 + shift)); if (a.drumOn > 0.5f) drumB++ } }; beatSeen = a.beatCount }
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
    /** Every value gets its place on the tape, and that does not run while it is silent; nor may what was missed move the rest. */
    private fun keepCurve(c: BassCurve) {
        curveStep = c.step; curveSeen = max(curveSeen, c.n - c.size)
        while (curveSeen < c.n) { val i = Math.round((c.at - (c.n - 1 - curveSeen) * c.step - t0) / c.step) - curveFrom; val v = (10f * c[curveSeen++]).toInt(); if (i < curve.n - 3) continue; if (i > curve.n + 3) repeat(min(i - curve.n, 20_000)) { curve.add(-900) }; curve.add(v) }
        if (curve.n > CURVE_MOST) { curve.cut(CURVE_MOST / 10); curveFrom += CURVE_MOST / 10 }
    }

    // ------------------------------------------------------------------------------ keeping

    /** What is on the tape from step [at] to [to] becomes a score of its own, if it is music and long enough. */
    private fun save(at: Long, to: Long, next: Long, least: Float = LEAST_S) {
        val a = max(0L, at - first).toInt(); val b = min(print.n.toLong(), to - first).toInt(); val n = b - a; if (n < least * SongPrinter.RATE) return
        var sure = 0; var tone = 0; for (i in a until b) when (sureness.a[i]) { 1 -> sure++; 2 -> tone++ }; if (sure < 0.35f * n && sure + tone < 0.6f * n) return          // people talking are not music: they have neither a beat nor clear notes most of the time; a ballad has the notes
        val lo = ((first + a) * 1000L / SongPrinter.RATE.toLong()).toInt(); val hi = lo + (n * 1000L / SongPrinter.RATE.toLong()).toInt()
        fun cut(l: Ints) = (0 until l.n).filter { l.a[it] in lo until hi }
        val k = cut(blowT); if (k.size < n / SongPrinter.RATE * 0.4f) return
        var id = clock(); while (book.any { it.id == id }) id++
        val s = SongScore(id, print.a.copyOfRange(a, b), ByteArray(n) { loud.a[a + it].toByte() }, ByteArray(n) { bass.a[a + it].toByte() }, IntArray(k.size) { blowT.a[k[it]] - lo }, ShortArray(k.size) { blowW.a[k[it]].toShort() },
            cut(beatT).map { beatT.a[it] - lo }.toIntArray(), cut(dropT).map { dropT.a[it] - lo }.toIntArray(), if (tempos.isEmpty()) 0f else tempos.sorted()[tempos.size / 2], next, 1, clock(), mood(), wished, ByteArray(n) { strong.a[a + it].toByte() }, ByteArray(n) { swell.a[a + it].toByte() }).let { z -> bassOf(z, strokes(lo, hi), -lo) }
        book = book + s; onSave(s)
        if (after != 0L) { val p = book.firstOrNull { it.id == after }; if (p != null && p.next == 0L) put(p.with(next = id)) }
        after = if (next == 0L) id else 0L; tempos.clear(); moodS = 0f; moodUp = 0f; wished = 0; trim()
    }
    /** The strokes of the bass from [lo] to [hi], milliseconds of the tape: those the ear has caught in passing and those that stand out when one looks back; when, how strong, how loud, and which of them it is ([SongScore.lowP]). */
    private fun strokes(lo: Int, hi: Int): List<IntArray> {
        val l = (0 until lowT.n).filter { lowT.a[it] in lo until hi }.map { intArrayOf(lowT.a[it], lowW.a[it], lowL.a[it], 0) }.sortedBy { it[0] }; if (curve.n == 0) return l
        fun at(i: Int) = ms((curveFrom + i) * curveStep)
        fun step(t: Int) = (Math.round(t / 1000f / curveStep) - curveFrom).coerceIn(0, curve.n)
        val a = step(lo); val b = step(hi)
        val (peaks, top) = BassLook.peaks(curve.a.copyOfRange(a, max(a, b)), curveStep); val more = ArrayList<IntArray>(); var j = 0
        for (p in peaks) { val t = at(a + p.at); while (j + 1 < l.size && abs(l[j + 1][0] - t) <= abs(l[j][0] - t)) j++; val near = if (l.isEmpty()) 999 else abs(l[j][0] - t); val db = Math.round(p.db).coerceIn(-100, 20)
            if (near < 50) { l[j][3] = 1; l[j][2] = max(l[j][2], db); continue }
            var f = (100f * (1f + 0.11f * (p.db - top)).coerceIn(0.4f, 1f)).toInt(); if (near < 130 && l[j][3] == 0) { l[j][3] = 3; f = max(f, l[j][1]) }; more += intArrayOf(t, f, db, 2) }
        return (l + more).filter { it[0] in lo until hi }.sortedBy { it[0] }
    }
    private fun bassOf(s: SongScore, l: List<IntArray>, by: Int) = s.with(low = IntArray(l.size) { l[it][0] + by }, lowF = ByteArray(l.size) { l[it][1].toByte() }, lowL = ByteArray(l.size) { l[it][2].toByte() }, lowP = ByteArray(l.size) { l[it][3].toByte() })
    private fun put(s: SongScore) { book = book.map { if (it.id == s.id) s else it }; onSave(s) }
    /** The oldest ones go when it gets too much; those that were heard only once go first. */
    private fun trim() { var n = book.sumOf { it.print.size }; while (n > ALL_STEPS || book.size > ALL) { val s = book.filter { it !== on }.minWithOrNull(compareBy({ if (it.heard > 1) 1 else 0 }, { it.last })) ?: return; book = book - s; n -= s.print.size; onDrop(s.id) } }

    /** The place in [s] is right: what was heard before its beginning is new, it is kept, too, and leads to it. */
    private fun settle(s: SongScore) { val f = (ear.total - fresh) / SongPrinter.RATE - (now - t0 + shift); if (f > 12f) save(fresh, fresh + (f * SongPrinter.RATE).toLong(), s.id, 12f); after = 0L; fresh = -1L }

    private fun close() { val s = on
        if (s != null && fresh >= 0) { if (agree > SURE) settle(s) else { on = null; from = fresh; fresh = -1L } }
        if (on != null) leave(now - t0 + shift - quiet) else save(from, ear.total - (quiet * SongPrinter.RATE).toLong(), 0L) }

    /** Another score is on from now; [near] seconds of doubt are left to it. */
    private fun board(s: SongScore, by: Float, doubt: Int, at: Long) { on = s; if (wished != 0 && wished != s.wish) { val w = s.with(wish = wished); put(w); on = w }; wished = 0; shift = by; bad = doubt; off = 0; fixT = 0f; since = 0f; agree = if (doubt > 0) 0f else agree; walk = SongWalk(now - t0 + shift); mineT.n = 0; mineW.n = 0; mineB.n = 0; drumB = 0; mineF = ByteArray(on!!.print.size) { -1 }; mineR = ByteArray(mineF.size) { -1 }; heardFrom = now - t0 + shift; from = at; s.song; s.chosen }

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
        fun curve(old: ByteArray, new: ByteArray) = ByteArray(s.print.size) { i -> val o = if (old.size == s.print.size) old[i].toInt() else -1; val w = if (i in new.indices && i / SongPrinter.RATE in a..b) new[i].toInt() else -1; (if (o < 0) w else if (w < 0) o else Math.round((n * o + w) / (n + 1f))).toByte() }
        // the strokes of the bass: what was heard first stays, a map that has none yet gets them now
        val z = if (s.low.isNotEmpty() || b - a < 0.7f * s.seconds) s else bassOf(s, strokes(ms(a - shift), ms(b - shift)), ms(shift))
        // the beats: where the drum itself was heard this time they are right, and an older map may have taken the bass between them for the beat
        val beats = if (drumB < 0.4f * mineB.n || mineB.n < 16) s.beats else (s.beats.filter { it < a * 1000f || it > b * 1000f } + mineB.a.take(mineB.n).filter { it >= a * 1000f && it <= b * 1000f }).sorted().toIntArray()
        put(z.with(beats = beats, strong = curve(s.strong, mineF), swell = curve(s.swell, mineR), heard = s.heard + 1, drive = d, drops = if (d in 0..SongScore.SOFT) IntArray(0) else s.drops, last = clock(), at = IntArray(out.size) { out[it][0] }, what = ShortArray(out.size) { out[it][1].toShort() }))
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
        /** The same for the curve of the bass, and a little more. */
        private const val CURVE_MOST = 200_000
        /** All together: about twenty hours of music, less than ten megabytes. */
        const val ALL_STEPS = 720_000; const val ALL = 600
    }
}
