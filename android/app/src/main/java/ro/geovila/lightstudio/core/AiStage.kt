package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Super Sync AI: every part of the music has a place of its own on the wall, one layer over the other.
 *
 *  1 ambient      the running effect, held back, moving sideways with the instruments
 *  2 bass         a stroke of light that starts at the floor and climbs
 *  3 snare        the same from the top, downwards and shorter
 *  4 melody       a thin ribbon at the height of the tune, running outwards from the fireplace; while somebody sings it steps back
 *  5 cymbals      a few sparks near the ceiling
 *  6 accent       one wave over both panels where a new part of the song begins
 *  7 voice        [VoiceShow], from the middle upwards and downwards
 *
 * The colours are those of the evening; where layers meet they do not add up to white.  [SuperSync2] says when: in a drop, a storm
 * or a crescendo its own pictures have the wall.
 */
class AiStage(private val g: Geometry, seed: Int) {
    val voice = VoiceShow(g, seed + 3)
    private val rng = Random(seed); private val rows = g.rows; private val n = g.cols * rows; private val buf = Frame(rows)
    private class Stroke { var age = 9f; var force = 0f; var turn = 0 }
    private val low = Array(3) { Stroke() }; private var lowAt = 0; private var sinceLow = 9f; private var turn = 0
    private val top = Stroke(); private var snares = -1; private var hats = -1; private var sinceHat = 9f; private val spark = FloatArray(n)
    private val tuneY = FloatArray(PAST) { 0.5f }; private val tuneV = FloatArray(PAST); private var at = 0; private var since = 0f; private var ty = 0.5f; private var tv = 0f
    private var wave = 9f; private var waveF = 0f; private var figure = 0; private var phrase = 0; private var slide = 0f; private var set = AiSettings(); private var state = MusicState(); private var soft = 0f; private var len = 1f
    /** What is seen now, for the screen and the tests. */
    val figureName: String get() = arrayOf("spre margini", "spre șemineu", "pe rând", "în arc")[figure]
    private val cm = FloatArray(3); private val cs = FloatArray(3); private val ca = FloatArray(3); private val px = FloatArray(3)

    /** The bass has struck, or strikes right now because the beat is known. */
    fun kick(force: Float) { if (sinceLow < 0.3f) { val s = low[lowAt]; s.force = max(s.force, force); return }; sinceLow = 0f; lowAt = (lowAt + 1) % low.size; low[lowAt].also { it.age = 0f; it.force = force.coerceIn(0.25f, 1f); it.turn = turn++ } }
    /** A new part of the song. */
    fun accent(force: Float) { if (wave > 4f) { wave = 0f; waveF = force.coerceIn(0f, 1f) } }

    /** [lead] 0..1 = how much the voice leads, [loud] = how loud it is; [pos] = the beats so far, [soft] 0..1 = a quiet song. */
    fun step(dt: Float, s: MusicState, a: AudioFeatures, settings: AiSettings, lead: Float, loud: Float, pos: Float, soft: Float) {
        set = settings; state = s; this.soft = soft; len = (0.6f + 0.8f * set.smooth / 100f) * (if (set.comfort) 1.35f else 1f) * (1f + 0.8f * soft)
        voice.step(dt, a, lead * (if (set.voiceShow > 0) 1f else 0f), loud, max(soft, if (set.comfort) 0.5f else 0f), VoiceShow.Look.entries.firstOrNull { it.name == set.voiceLook })
        sinceLow += dt; for (k in low) k.age += dt; top.age += dt; wave += dt; sinceHat += dt
        if (snares >= 0 && a.snareCount != snares && !a.silent && top.age > 0.34f) { top.age = 0f; top.force = (0.4f + 0.6f * s.energy) }; snares = a.snareCount
        val p = floor(pos / 32f).toInt(); if (p != phrase) { phrase = p; figure = (figure + 1 + rng.nextInt(3)) % 4 }
        // sparks: some for each stroke of the cymbals, never a flicker
        val fade = exp(-dt / (0.2f * len)); for (i in spark.indices) spark[i] *= fade
        if (hats >= 0 && a.hatCount != hats && !a.silent && sinceHat > 0.09f && set.highs > 0) { sinceHat = 0f; repeat(1 + (3f * s.energy * AiSettings.gain(set.highs) * (1f - 0.6f * soft)).toInt()) { val i = rng.nextInt(g.cols) * rows + (rows * (0.72f + 0.28f * rng.nextFloat())).toInt().coerceAtMost(rows - 1); spark[i] = max(spark[i], 0.55f + 0.4f * rng.nextFloat()) } }; hats = a.hatCount
        // the tune: its height, a little later the farther out
        ty += (a.noteHeight - ty) * min(1f, dt * (11f - 6f * soft)); val v = if (a.silent || a.note < 0) 0f else smoothstep(0.06f, 0.3f, a.noteSure) * (0.35f + 0.65f * s.mids); tv += (v - tv) * min(1f, dt * (if (v > tv) 9f else 3.5f))
        since += dt; while (since >= TICK_S) { since -= TICK_S; at = (at + 1) % PAST; tuneY[at] = ty; tuneV[at] = tv }
        slide += dt * (0.04f + 0.22f * s.instrumental) * (1f - 0.5f * soft)
    }
    private fun ago(x: FloatArray, s: Float): Float { val u = (s / TICK_S).coerceIn(0f, PAST - 2f); val i = u.toInt(); val f = u - i; return x[(at - i + PAST) % PAST] * (1f - f) + x[(at - i - 1 + PAST) % PAST] * f }
    /** The light of a stroke that began [age] seconds ago, [u] = the way to go: 0 where it starts. */
    private fun stroke(age: Float, reach: Float, u: Float): Float {
        if (age < 0f || age > 1.6f) return 0f; val front = reach * (1f - exp(-age / (0.075f * len))); val v = (if (age < 0.05f) 0.55f + 9f * age else 1f) * exp(-max(0f, age - 0.07f) / (0.24f * len))
        return v * smoothstep(front + 0.05f, front - 0.04f, u) * (0.5f + 0.5f * min(1f, u / max(0.03f, front)))          // brightest at its head
    }

    /** [bright] = the most light a layer may give, [drum] 0..1 = the strength of the rhythm, [amb] = what is left of the running effect. */
    fun paint(mix: Frame, k: Float, main: Int, second: Int, accent: Int, bright: Float, drum: Float) {
        if (k < 0.01f) return
        for (ch in 0..2) { cm[ch] = eyeGain(main).coerceAtMost(1f) * (main shr (16 - 8 * ch) and 255) / 255f; cs[ch] = eyeGain(second).coerceAtMost(1f) * (second shr (16 - 8 * ch) and 255) / 255f; ca[ch] = (accent shr (16 - 8 * ch) and 255) / 255f }
        val clean = smoothstep(0.35f, 0.7f, min(satOf(cm), satOf(cs))); val b = bright * (if (set.comfort) 0.8f else 1f); val s = state
        val gb = AiSettings.gain(set.bass); val gi = AiSettings.gain(set.instruments); val lead = voice.lead; val ambient = lerp(0.82f, 0.62f, drum) * (1f - 0.15f * lead); val bed = 0.06f + 0.17f * s.bass * gb; val bedV = 0.4f * s.bass * gb
        val sway = (0.45f * s.instrumental * gi).coerceAtMost(0.6f); val tune = gi * (1f - 0.8f * lead) * b; val run = wave / 0.55f
        for (c in 0 until g.cols) { val d = g.dist[c]
            val lag = when (figure) { 0 -> 0.09f * d; 1 -> 0.09f * (1f - d); else -> 0f }; val arc = if (figure == 3) 1.2f - 0.55f * d else 1f
            val curtain = ambient * (1f + sway * sin(TAU * (0.8f * d - slide))); val yy = 0.3f + 0.55f * ago(tuneY, 0.45f * d); val tl = tune * ago(tuneV, 0.45f * d) * (1f - 0.35f * d)
            val crest = if (run < 1.4f) waveF * 0.75f * gauss(d - 1.15f * run, 0.16f) * (1f - smoothstep(0.9f, 1.4f, run)) else 0f
            for (r in 0 until rows) { val i = c * rows + r; val o = i * 3; val y = g.y[r]
                var vb = bedV * smoothstep(bed + 0.05f, bed - 0.04f, y)
                for (q in low) if (q.age < 1.6f && q.force > 0f) { val mine = figure != 2 || (g.inner[c] + q.turn) % 2 == 0; val f = q.force * (if (mine) 1f else 0.45f); vb = max(vb, min(1f, (0.35f + 0.65f * f) * gb) * f.coerceAtMost(1f).let { 0.4f + 0.6f * it } * stroke(q.age - lag, ((0.2f + 0.5f * f * gb) * arc * (1f - 0.35f * lead)).coerceAtMost(0.85f), y)) }
                val vs = 0.8f * top.force * gb.coerceAtMost(1.2f) * stroke(top.age, 0.24f, 1f - y) * (1f - 0.5f * soft)
                val vt = tl * (0.85f * gauss(y - yy, 0.03f) + 0.3f * gauss(y - yy, 0.1f)); val vh = 0.85f * spark[i] * b
                vb *= b; val v2 = max(vs * b, 0f); var hot = 0f; var grey = 1f
                for (ch in 0..2) { val x = mix.d[o + ch].coerceIn(0f, 1f) * curtain * (1f - 0.6f * max(vb, max(v2, vt)))
                    px[ch] = 1f - (1f - x) * (1f - (vb * cm[ch]).coerceIn(0f, 1f)) * (1f - (v2 * cs[ch]).coerceIn(0f, 1f)) * (1f - (vt * (0.65f * cs[ch] + 0.35f * ca[ch])).coerceIn(0f, 1f)) * (1f - (vh * (0.75f * ca[ch] + 0.25f)).coerceIn(0f, 1f)) * (1f - (crest * b * ca[ch]).coerceIn(0f, 1f))
                    hot = max(hot, px[ch]); grey = min(grey, px[ch]) }
                val dirt = CLEAN * clean * grey * (1f - min(1f, vh)); val back = if (dirt > 0.001f) hot / (hot - dirt) else 1f
                for (ch in 0..2) buf.d[o + ch] = if (dirt > 0.001f) (px[ch] - dirt) * back else px[ch]
            } }
        voice.paint(buf, min(1f, AiSettings.gain(set.voiceShow)), second, accent, main, b, 0.6f * drum)
        for (i in 0 until n * 3) mix.d[i] += (buf.d[i] - mix.d[i]) * k
    }
    private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q
    private companion object { const val PAST = 48; const val TICK_S = 1f / 60f; const val CLEAN = 0.75f; const val TAU = (2 * PI).toFloat() }
}
