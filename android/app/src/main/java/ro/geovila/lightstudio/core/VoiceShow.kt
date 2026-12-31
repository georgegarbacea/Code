package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The voice of Super Sync AI.  It answers to how somebody sings and not only to how loud: every syllable sets something off in the
 * middle of the panels, a high note lifts the picture and a deep one lowers it, a long note trembles as a voice does, and in a pause
 * all of it runs out.  Lines and sparks with air between them, not blocks of colour; one colour upwards, another one downwards.
 *
 * There are four pictures; with every phrase comes another one, or always the one somebody has chosen.
 */
class VoiceShow(private val g: Geometry, seed: Int) {
    enum class Look(val label: String) { WAVE("Undă"), RINGS("Valuri"), STRINGS("Corzi"), SPRAY("Artezian") }
    var look = Look.WAVE; private set
    /** 0..1: how much of the wall belongs to the voice; how much of a column it lights. */
    var lead = 0f; private set
    var share = 0f; private set
    /** Syllables answered so far. */
    var syllables = 0; private set
    private var before = Look.WAVE; private var swap = 1f; private var sang = 0f; private var last = ArrayDeque<Look>()
    private val rng = Random(seed); private val rows = g.rows; private val n = g.cols * rows
    private var clock = 0f; private var tone = 0f; private var slowLoud = 0f; private var since = 9f; private var ringT = 9f; private var held = 0f; private var calm = 0f; private var height = 0.5f; private var flow = 0f; private var step = 0f
    private val past = FloatArray(PAST); private var at = 0; private var tick = 0f
    private class Ring { var age = 9f; var force = 0f; var colour = 0 }
    private val rings = Array(7) { Ring() }; private var ringN = 0
    private val top = FloatArray(6) { -60f }; private val bar = FloatArray(6); private val cap = FloatArray(6); private val fall = FloatArray(6)
    private class Drop { var c = 0; var u = 0f; var v = 0f; var life = 0f; var size = 0f; var up = true }
    private val drops = Array(90) { Drop() }; private var dropN = 0; private var pour = 0f; private val mist = FloatArray(n)
    private val a = FloatArray(3); private val b = FloatArray(3); private val e = FloatArray(3)

    /** [much] = how much the voice leads, [word] = how loud it is now, [soft] 0..1 = a quiet song; [chosen] = this picture and no other. */
    fun step(dt: Float, x: AudioFeatures, much: Float, word: Float, soft: Float, chosen: Look? = null) {
        clock += dt; step = dt; lead += (much.coerceIn(0f, 1f) - lead) * min(1f, dt / (if (much > lead) 0.3f else 0.9f)); since += dt; ringT += dt
        val loud = if (x.silent) 0f else word.coerceIn(0f, 1f); slowLoud += (loud - slowLoud) * min(1f, dt / 0.16f)
        calm = if (abs(loud - tone) < 0.1f && tone > 0.3f) calm + dt else max(0f, calm - 3f * dt); held += ((if (calm > 0.45f) 1f else 0f) - held) * min(1f, dt * 4f)
        tone += (loud - tone) * min(1f, dt * (if (loud > tone) 16f - 9f * soft else 4.2f - 2f * soft)); share = (0.05f + 0.9f * tone).coerceIn(0f, 0.95f)
        // high notes above, deep ones below the middle; it glides from one to the next
        val sure = if (x.note < 0) 0f else smoothstep(0.05f, 0.25f, x.noteSure); height += ((0.5f + (x.noteHeight - 0.5f) * sure) - height) * min(1f, dt * (7f - 4f * soft)); flow += dt * (0.5f + 1.1f * height + 0.6f * tone)
        // a syllable, or a long note that goes on
        val fresh = loud - slowLoud > 0.06f && loud > 0.16f && since > 0.27f
        if (lead > 0.1f && (fresh || held > 0.6f && ringT > 0.75f)) { val f = if (fresh) (0.35f + 0.65f * loud) else 0.45f * loud + 0.15f; if (fresh) { since = 0f; syllables++ }; ringT = 0f; ringN = (ringN + 1) % rings.size; rings[ringN].also { it.age = 0f; it.force = f; it.colour = ringN }; if (fresh) repeat((5 + 11 * loud).toInt()) { spray(loud) } }
        for (r in rings) r.age += dt * (1f - 0.35f * soft)
        // six columns, six parts of the voice from its body to its breath: each has its own string
        val dz = x.x?.dozen; for (j in 0..5) { val db = if (dz != null) dz[3 + j] else -60f + 50f * x.mid; top[j] = max(max(db, top[j] - 2.2f * dt), -62f); val v = if (x.silent) 0f else ((db - top[j] + 17f) / 17f).coerceIn(0f, 1f) * min(1f, 1.5f * tone + 0.05f)
            bar[j] += (v - bar[j]) * min(1f, dt * (if (v > bar[j]) 22f - 12f * soft else 6f)); if (bar[j] >= cap[j]) { cap[j] = bar[j]; fall[j] = 0f } else { fall[j] += 1.6f * dt; cap[j] = max(bar[j], cap[j] - fall[j] * dt) } }
        pour += dt * 34f * tone * tone * lead; while (pour >= 1f) { pour -= 1f; spray(0.75f * tone) }
        val dry = exp(-dt / 0.16f); for (i in 0 until n) mist[i] *= dry
        for (p in drops) if (p.life > 0f) { p.life -= dt; p.u += p.v * dt; p.v *= exp(-dt * 1.5f); val y = 0.5f + (if (p.up) 0.5f else -0.5f) * p.u; val r = y * rows - 0.5f; val l = p.size * min(1f, p.life / 0.45f); for (q in max(0, r.toInt() - 1)..min(rows - 1, r.toInt() + 2)) { val i = p.c * rows + q; mist[i] = max(mist[i], l * gauss(q - r, 0.8f)) } }
        tick += dt; while (tick >= TICK_S) { tick -= TICK_S; at = (at + 1) % PAST; past[at] = tone }
        // another phrase, another picture
        if (tone > 0.25f && lead > 0.4f) sang += dt; swap = min(1f, swap + dt / 0.6f)
        if (chosen != null) { if (chosen != look && swap >= 1f) change(chosen) } else if (swap >= 1f && (sang > 6f && tone < 0.22f || sang > 1.5f && lead < 0.15f || sang > 15f && fresh)) { last.addLast(look); while (last.size > 2) last.removeFirst(); change(Look.entries.filter { it !in last }.random(rng)) }
    }
    private fun change(to: Look) { before = look; look = to; swap = 0f; sang = 0f }
    private fun spray(f: Float) { dropN = (dropN + 1) % drops.size; drops[dropN].also { it.c = rng.nextInt(g.cols); it.up = rng.nextBoolean(); it.u = 0.02f; it.v = (0.55f + 1.15f * f) * (0.75f + 0.5f * rng.nextFloat()) * (1.1f - 0.3f * g.dist[it.c]); it.life = 0.55f + 0.5f * rng.nextFloat(); it.size = 0.75f + 0.45f * f } }
    private fun ago(s: Float): Float { val u = (s / TICK_S).coerceIn(0f, PAST - 2f); val i = u.toInt(); val f = u - i; return past[(at - i + PAST) % PAST] * (1f - f) + past[(at - i - 1 + PAST) % PAST] * f }

    private var third = 0f          // how much of the third colour a point has
    /** The light of a point: [d] = its way from the fireplace, [u] 0..1 = from the middle of the picture to the end of the column. */
    private fun light(l: Look, c: Int, r: Int, d: Float, u: Float): Float {
        third = 0f
        return when (l) {
            // what is sung now is at the fireplace and runs outwards: two bright lines that open and close, with a veil between them
            Look.WAVE -> { val v = ago(0.62f * d); val open = (0.05f + 0.92f * v * (1f - 0.22f * d) * (0.76f + 0.24f * sin(TAU * (0.9f * d - 0.55f * flow)))).coerceAtMost(0.95f); val line = gauss(u - open, 0.06f); third = 0.75f * line
                (0.35f + 0.65f * v) * max(line, smoothstep(open + 0.02f, open - 0.06f, u) * (0.3f + 0.35f * (1f - u / open).coerceIn(0f, 1f))) + 0.5f * v * gauss(u, 0.07f) }
            // every syllable is a wave of its own that runs up and down and fades on its way; several are under way at once
            Look.RINGS -> { var s = 0.75f * tone * gauss(u, 0.09f); for (q in rings) { val t = q.age - 0.16f * d; if (t < 0f || t > 2.2f) continue; val at = 1.1f * sqrt(q.force) * (1f - exp(-t / 0.5f)); val x = q.force * exp(-t / 0.62f) * (if (u > at) gauss(u - at, 0.045f) else max(gauss(u - at, 0.065f), 0.6f * exp((u - at) / 0.17f))); if (x > s) { s = x; third = if (q.colour % 3 == 0) 0.85f else if (q.colour % 3 == 1) 0f else 0.4f } }; s * 1.25f }
            // every column is a string for one part of the voice; a point of light rests where it has just been
            Look.STRINGS -> { val j = g.inner[c]; val h = 0.03f + 0.93f * bar[j]; val k = 0.03f + 0.93f * cap[j]; val dot = gauss(u - k, 0.03f); third = 0.9f * dot; max(smoothstep(h + 0.03f, h - 0.03f, u) * (0.55f + 0.45f * bar[j]) * (1f - 0.45f * min(1f, u / h)), dot * (0.45f + 0.55f * min(1f, 2f * tone))) }
            // sparks that every syllable throws up and down from a glowing middle
            Look.SPRAY -> { val m = mist[c * rows + r]; third = min(1f, 1.1f * u); max(m, tone * (0.85f * gauss(u, 0.08f) + 0.4f * smoothstep(0.85f * share, 0f, u))) }
        }
    }

    /** [bright] = the most light it may give, [drum] 0..1 = how strongly the rhythm drives: the more, the more of the picture behind it stays. */
    fun paint(mix: Frame, k: Float, main: Int, second: Int, accent: Int, bright: Float, drum: Float) {
        val w = k * smoothstep(0.05f, 0.6f, lead); if (w < 0.01f) return
        val other = farColour(main, second, accent); val more = if (other == second) farColour(second, accent, main) else second; val q = min(1f, step / 0.5f)
        for (ch in 0..2) { fun of(rgb: Int): Float { return eyeGain(rgb).coerceAtMost(1f) * (rgb shr (16 - 8 * ch) and 255) / 255f }
            a[ch] += (of(main) - a[ch]) * q; b[ch] += (of(other) - b[ch]) * q; e[ch] += (of(more) - e[ch]) * q }
        val aside = w * (0.72f - 0.34f * drum.coerceIn(0f, 1f)); val y0 = 0.5f + 0.24f * (height - 0.5f)
        for (c in 0 until g.cols) { val d = g.dist[c]
            for (r in 0 until rows) { val o = (c * rows + r) * 3; val y = g.y[r]; val up = y >= y0; val u = if (up) (y - y0) / (1f - y0) else (y0 - y) / y0
                var l = light(look, c, r, d, u); var t = third; if (swap < 1f) { val m = light(before, c, r, d, u); l = m + (l - m) * swap; t = third + (t - third) * swap }
                // a held note trembles, every place at another moment, so that the wall as a whole stays even
                l = (1.35f * l * (1f + 0.3f * held * sin(TAU * (5.2f * clock - 1.4f * d - 1.1f * u))) * w).coerceIn(0f, 1f) * bright
                val rest = (1f - aside) * (1f - 0.85f * min(1f, 1.4f * l)); val side = smoothstep(-0.03f, 0.03f, y - y0)
                for (ch in 0..2) { val x = mix.d[o + ch].coerceIn(0f, 1f) * rest; val s = b[ch] + (a[ch] - b[ch]) * side; mix.d[o + ch] = 1f - (1f - x) * (1f - (l * (s + (e[ch] - s) * 0.7f * t)).coerceIn(0f, 1f)) }
            } }
    }
    private companion object { const val PAST = 64; const val TICK_S = 1f / 60f; const val TAU = (2 * PI).toFloat() }
}
