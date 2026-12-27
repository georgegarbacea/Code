package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** One tap, one moment: it plays over whatever is running and the show comes back by itself. */
enum class QuickFx(val label: String, val seconds: Float) {
    DROP("Drop", 5.2f), FREEZE("Freeze", 3f), EXPLOSION("Explosion", 3f), WAVE("Wave", 4.5f), CONFETTI("Confetti", 6f), FIREWORKS("Fireworks", 9f)
}

/** Plays the quick effects on the wall; the heads get a figure that belongs to the moment. */
class QuickFxPlayer(private val g: Geometry) {
    var now: QuickFx? = null; private set
    private var t = 0f
    private var layer: Effect? = null
    private val va = VirtualAudio()
    private var lastBeat = 0; private var lastKick = 0
    private val ctx = Ctx(g)
    /** 0..1: how much of the moment is still to come. */
    val left: Float get() = now?.let { (1f - t / it.seconds).coerceIn(0f, 1f) } ?: 0f
    val holding: Boolean get() = now == QuickFx.FREEZE && t < QuickFx.FREEZE.seconds - 0.4f
    /** The figure the heads dance with it; null = the one that was running. */
    val figure: Choreo? get() = when (now) { QuickFx.DROP -> if (t < BUILD) Choreo.CONVERGENCE else Choreo.EXPANSION; QuickFx.EXPLOSION -> Choreo.EXPANSION; QuickFx.WAVE -> Choreo.FOLLOW
        QuickFx.CONFETTI -> Choreo.PENDULUM; QuickFx.FIREWORKS -> Choreo.DUAL; else -> null }
    /** Set for one frame when a figure has to start from its first beat. */
    var hit = false; private set

    fun trigger(q: QuickFx) {
        now = q; t = 0f; hit = q == QuickFx.EXPLOSION
        layer = when (q) { QuickFx.CONFETTI -> Effects.info("confetti").make(g); QuickFx.FIREWORKS -> Effects.info("fireworks").make(g); else -> null }
    }
    fun cancel() { now = null; layer = null }

    fun step(mix: Frame, pal: Palette, dt: Float) {
        val q = now ?: return
        val t0 = t; t += dt
        hit = hit && t0 == 0f || q == QuickFx.DROP && t0 < BUILD && t >= BUILD
        if (t >= q.seconds) { cancel(); return }
        val out = smoothstep(0f, 0.9f, q.seconds - t)
        when (q) {
            QuickFx.FREEZE -> {}
            QuickFx.DROP -> if (t < BUILD) {
                // the light is drawn to the fireplace and the wall goes quiet…
                val k = t / BUILD
                paint(mix) { _, dn, y, o -> val edge = 1.15f - 1.05f * k; val keep = 0.12f + 0.88f * smoothstep(edge + 0.12f, edge - 0.12f, dn)
                    val glow = 0.9f * k * k * exp(-dn * 5f) * exp(-(y - 0.25f) * (y - 0.25f) * 5f); shade(mix, o, keep * (1f - 0.55f * k), pal, 0.15f + dn * 0.3f, glow) }
            } else {
                // …then everything opens at once
                val u = t - BUILD; val front = u * 1.9f
                paint(mix) { _, dn, y, o -> val burst = exp(-(dn - front) * (dn - front) * 22f); val wash = exp(-u * 1.5f) * (0.55f + 0.45f * smoothstep(1.2f, 0f, dn - front))
                    shade(mix, o, 1f - 0.6f * exp(-u * 1.2f), pal, dn * 0.5f + y * 0.3f + u * 0.2f, (0.9f * burst + 0.75f * wash) * out, white = 0.75f * exp(-u * 4.5f)) }
            }
            QuickFx.EXPLOSION -> paint(mix) { col, dn, y, o ->
                val dy = (y - 0.2f) * 0.93f; val r = kotlin.math.sqrt((dn * 1.07f + 0.45f) * (dn * 1.07f + 0.45f) + dy * dy) - 0.3f
                val ring = exp(-(r - t * 1.6f) * (r - t * 1.6f) * 26f); val second = 0.6f * exp(-(r - (t - 0.35f) * 1.35f) * (r - (t - 0.35f) * 1.35f) * 30f) * (if (t > 0.35f) 1f else 0f)
                val core = exp(-t * 2.6f) * exp(-r * 1.6f)
                shade(mix, o, 1f - 0.7f * exp(-t * 1.4f), pal, r * 0.5f + col * 0.01f, (ring + second + core) * out, white = 0.6f * core * exp(-t * 3f)) }
            QuickFx.WAVE -> {
                val x = -1.35f * cos(PI.toFloat() * t / q.seconds * 2f)              // across the room and back
                val soft = min(1f, t * 2f) * out
                paint(mix) { col, _, y, o -> val at = (g.x[col] * 2f - 1f) - x - 0.22f * sin(y * 3f + t * 2f); val w = exp(-at * at * 9f)
                    shade(mix, o, 1f - 0.65f * soft * (1f - w), pal, 0.2f + 0.35f * at + 0.25f * y, 0.95f * w * soft) }
            }
            QuickFx.CONFETTI, QuickFx.FIREWORKS -> {
                val a = va.step(dt, 128f, false)
                ctx.dt = dt; ctx.a = a; ctx.pal = pal; ctx.beat = a.beatCount != lastBeat; ctx.kick = a.kickCount != lastKick; lastBeat = a.beatCount; lastKick = a.kickCount
                ctx.drop = t0 == 0f; ctx.intensity = 1.2f
                val f = layer!!.frame(ctx); val k = min(1f, t * 3f) * out; val base = 1f - (if (q == QuickFx.FIREWORKS) 0.7f else 0.45f) * k
                for (i in mix.d.indices) { val b = mix.d[i].coerceIn(0f, 1f) * base; mix.d[i] = 1f - (1f - b) * (1f - (f.d[i] * k).coerceIn(0f, 1f)) }
            }
        }
    }

    private inline fun paint(mix: Frame, px: (Int, Float, Float, Int) -> Unit) {
        for (col in 0 until NUM_PROFILES) { val dn = g.dist[col]; for (r in 0 until mix.rows) px(col, dn, g.y[r], mix.idx(col, r)) }
    }
    private val c = FloatArray(3)
    private fun shade(mix: Frame, o: Int, keep: Float, pal: Palette, v: Float, k: Float, white: Float = 0f) {
        pal.rgb(((v % 1f) + 1f) % 1f, c); val m = max(0.55f, maxOf(c[0], c[1], c[2]))
        for (ch in 0..2) mix.d[o + ch] = mix.d[o + ch] * keep.coerceIn(0f, 1f) + c[ch] / m * k + white * k
    }
    private companion object { const val BUILD = 1.5f }
}

// ------------------------------------------------------------------------------------------ Show Builder
/** One step of a show made by hand. */
@Serializable
data class ShowStep(val effect: String = "liquid_gold", val palette: String = "auto", val choreo: String = "INFINITY", val seconds: Float = 30f,
                    val fade: Float = 3f, val transition: String = "FADE", val level: Float = 0.85f, val speed: Float = 1f)

/** A show made by hand: its steps in order, again from the start when it is over, or resting on the last one. */
@Serializable
data class UserShow(val name: String, val steps: List<ShowStep> = emptyList(), val loop: Boolean = true) {
    val seconds: Float get() = steps.map { it.seconds }.sum()
    companion object { const val PREFIX = "show:"; const val MAX_STEPS = 24; const val MAX = 12 }
}

/** Keeps only what can be played: known effects, palettes and figures, sane times. */
fun UserShow.clean(): UserShow = copy(name = name.trim().take(24).ifEmpty { "Show" }, steps = steps.take(UserShow.MAX_STEPS).map { s ->
    s.copy(effect = if (Effects.ALL.any { it.id == s.effect && !it.strobe }) s.effect else "color_wash", palette = if (Palette.ALL.any { it.id == s.palette }) s.palette else "auto",
        choreo = Choreo.byId(s.choreo)?.name ?: "NONE", seconds = s.seconds.coerceIn(5f, 1800f), fade = s.fade.coerceIn(0.3f, min(60f, s.seconds.coerceIn(5f, 1800f))),
        transition = Transition.entries.firstOrNull { it.name == s.transition }?.name ?: "FADE", level = s.level.coerceIn(0.1f, 1f), speed = s.speed.coerceIn(0.2f, 2.5f))
})

/** Plays a [UserShow]: the same kind of cue the AI Director gives, so everything after it (transitions, heads) is shared. */
class ShowPlayer {
    val cue = ShowCue()
    var index = -1; private set
    private var t = 0f; private var show: UserShow? = null
    /** Seconds until the next step. */
    val left: Float get() = show?.steps?.getOrNull(index)?.let { (it.seconds - t).coerceAtLeast(0f) } ?: 0f

    fun reset() { show = null; index = -1; t = 0f; cue.effect = ""; cue.choreo = Choreo.NONE }
    fun next() { t = 1e6f }

    fun update(s: UserShow, dt: Float) {
        cue.restart = false; cue.release = false; cue.hold = false
        if (s != show) { val same = show?.name == s.name; show = s; if (!same || index >= s.steps.size) { index = -1 } }
        if (s.steps.isEmpty()) { cue.effect = "color_wash"; cue.choreo = Choreo.NONE; return }
        t += dt
        if (index < 0 || t >= s.steps[index].seconds) {
            val was = index
            index = if (index + 1 < s.steps.size) index + 1 else if (s.loop) 0 else s.steps.size - 1
            t = if (index == was && !s.loop) 0f else 0f
            if (index != was) cue.restart = true
        }
        val st = s.steps[index]
        cue.effect = st.effect; cue.palette = st.palette; cue.choreo = Choreo.byId(st.choreo) ?: Choreo.NONE
        cue.transition = Transition.entries.firstOrNull { it.name == st.transition } ?: Transition.FADE
        cue.fadeS = st.fade; cue.level = st.level; cue.heads = st.level; cue.speed = st.speed; cue.pace = if (cue.choreo.energy < 0.45f) 0.5f else 1f
        cue.accent = ""; cue.stage = "${index + 1}/${s.steps.size}"
    }
}

// ------------------------------------------------------------------------------------------ Sleep Timer
/** Good night: the light goes down little by little, so slowly that nobody sees it move, and is off at the end. */
class SleepTimer(val startMs: Long, val minutes: Int) {
    val endMs: Long get() = startMs + minutes * 60_000L
    fun over(now: Long) = now >= endMs
    fun leftS(now: Long): Int = ((endMs - now + 999) / 1000).toInt().coerceAtLeast(0)
    /** 1 for the first tenth of the time, then an even fall to 0 (even for the eye: the level is applied before the gamma). */
    fun factor(now: Long): Float { val p = ((now - startMs).toFloat() / (minutes * 60_000f)).coerceIn(0f, 1f); return (1f - ((p - 0.1f) / 0.9f).coerceIn(0f, 1f)) }
}

// ------------------------------------------------------------------------------------------ Music Memory
/** What the app remembers of a song: a fingerprint (it cannot be played back) and the look that was liked with it. */
@Serializable
data class SongMemory(val name: String, val print: List<Int>, val effect: String, val palette: String, val choreo: String, val style: String = "", val played: Int = 1)

/**
 * Recognises songs heard before, on the phone, without the internet.  Ten times a second the 32 bands are reduced to 31
 * bits: does the step from one band to the next grow or shrink against the moment before?  That pattern survives volume,
 * room and equaliser; eight seconds of it are looked for in the remembered songs.
 */
class SongPrinter(longest: Int = LONGEST, private val keep: Boolean = false, phase: Float = 0f) {          // [phase] = seconds its steps come later than those of another
    private val slow = FloatArray(NUM_BANDS); private val before = Array(3) { FloatArray(NUM_BANDS) }; private var n = 0
    private var acc = -phase; private var first = true
    /** Seconds since the last step. */
    val since: Float get() = acc
    private val buf = IntArray(longest); private var size = 0
    val seconds: Float get() = size / RATE
    /** Steps since the beginning, also those that have fallen out. */
    var total = 0L; private set

    @Synchronized fun reset() { size = 0; n = 0; first = true }
    @Synchronized fun all(): List<Int> = buf.take(size)
    @Synchronized fun last(k: Int): IntArray? = if (size < k) null else buf.copyOfRange(size - k, size)

    /** Called with every engine frame; silence between two songs starts a new print (unless it is to be kept).  True = one more step. */
    @Synchronized fun feed(a: AudioFeatures, dt: Float): Boolean {
        if (a.silent && !keep) { if (a.silenceS > 1.5f && size > 0) { size = 0; n = 0; first = true }; return false }
        val k = if (first) 1f else min(1f, dt / 0.12f); first = false
        for (i in 0 until NUM_BANDS) slow[i] += (a.bands[i] - slow[i]) * k
        acc += dt
        if (acc < 1f / RATE) return false
        acc -= 1f / RATE; if (acc > 1f / RATE) acc %= 1f / RATE
        val old = before[n % 3]                              // three steps ago
        val more = n >= 3
        if (more) {
            var w = 0
            for (i in 0 until NUM_BANDS - 1) if ((slow[i] - slow[i + 1]) - (old[i] - old[i + 1]) > 0f) w = w or (1 shl i)
            if (size == buf.size) { System.arraycopy(buf, 1, buf, 0, size - 1); size-- }
            buf[size++] = w; total++
        }
        slow.copyInto(old); n++
        return more
    }

    companion object {
        const val RATE = 10f; const val LONGEST = 2400; const val QUERY = 90
        const val MATCH = 0.3f
        /** Share of different bits at the best place of [song]; 0.5 = nothing in common. */
        fun distance(query: IntArray, song: List<Int>): Float {
            var best = 1f; val q = query.size; if (song.size < q) return 1f
            val s = song.toIntArray(); val limit = (q * 31 * 0.42f).toInt()
            for (o in 0..s.size - q) { var d = 0; var i = 0
                while (i < q) { d += Integer.bitCount(query[i] xor s[o + i]); i++; if (d > limit) break }
                if (i == q) best = min(best, d / (31f * q)) }
            return best
        }
        /** The same at one place; what lies outside the song does not fit at all. */
        fun at(q: IntArray, song: List<Int>, o: Int): Float { if (q.isEmpty()) return 1f; var d = 0; for (i in q.indices) d += song.getOrNull(o + i)?.let { Integer.bitCount(q[i] xor it) } ?: 16; return d / (31f * q.size) }
        fun at(q: IntArray, song: IntArray, o: Int, most: Float): Float { var d = 0; val limit = (most * 31f * q.size).toInt(); for (i in q.indices) { d += Integer.bitCount(q[i] xor song[o + i]); if (d > limit) return 1f }; return d / (31f * q.size) }
        fun find(query: IntArray, songs: List<SongMemory>): SongMemory? = songs.map { it to distance(query, it.print) }.minByOrNull { it.second }?.takeIf { it.second < MATCH }?.first
    }
}
