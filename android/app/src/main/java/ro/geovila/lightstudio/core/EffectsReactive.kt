package ro.geovila.lightstudio.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

private const val N = NUM_PROFILES

/**
 * Effects that show the music itself, frame by frame, instead of a picture that only changes with it: every kick,
 * every snare and every hi-hat has its own visible answer on the wall.  Used by the "Pe muzică" Party style.
 */

/**
 * The bass as a wave leaving the fireplace: each profile shows the bass a little later than its neighbour towards
 * the fireplace, so every kick runs outwards over both panels.  The mids fill the bars softly, the kick lights the
 * whole wall for an instant, the hi-hats sparkle at the top and every beat moves the colour on.
 */
class MusicPulse(g: Geometry) : Effect(g) {
    private val hist = FloatArray(64)
    private var hp = 0; private var acc = 0f
    private var bassS = 0f; private var midS = 0f; private var kickF = 0f; private var dropF = 0f; private var hue = 0f
    private val sp = ArrayList<FloatArray>()      // column, y, life

    override fun render(c: Ctx) {
        val bass = boost(max(c.a.bass, c.a.sub), c.intensity)
        bassS = if (bass > bassS) bass else bassS + (bass - bassS) * min(1f, c.dt * 14f)
        acc += c.dt
        while (acc >= 1f / 60f) { acc -= 1f / 60f; hp = (hp + 1) % hist.size; hist[hp] = bassS }
        midS += (boost(c.a.mid, c.intensity) - midS) * min(1f, c.dt * 12f)
        if (c.kick) kickF = 1f
        kickF *= exp(-c.dt * 9f)
        if (c.drop) dropF = 1f
        dropF *= exp(-c.dt * 2.5f)
        if (c.beat) hue += 0.11f
        val hat = boost(c.a.high, c.intensity)
        val want = sdt * 70f * hat * hat
        val n = want.toInt() + (if (rng.nextFloat() < want - want.toInt()) 1 else 0)
        repeat(n) { sp += floatArrayOf(rng.nextInt(N).toFloat(), 0.6f + 0.38f * rng.nextFloat(), 1f) }

        for (col in 0 until N) {
            val h = hist[Math.floorMod(hp - g.inner[col] * 4, hist.size)]
            val top = 0.06f + 0.94f * h
            val v = hue + g.dist[col] * 0.3f
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val body = smoothstep(top + 0.03f, top - 0.03f, y) * (0.35f + 0.65f * h)
                val edge = gauss(y - top, g.yw(0.025f)) * (0.4f + 0.6f * h)
                val soft = 0.05f + 0.22f * midS * (1f - 0.6f * y)
                pal(c, col, r, v + y * 0.15f, body + soft + kickF * 0.4f * (1f - 0.5f * y))
                val w = edge * 0.5f + dropF * 0.45f
                if (w > 0.01f) out.add(col, r, w, w, w)
            }
        }
        val it = sp.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s[2] -= c.dt * 6f
            if (s[2] <= 0f) { it.remove(); continue }
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - s[1], g.yw(0.015f)) * s[2]; if (k > 0.03f) out.add(s[0].toInt(), r, k, k, k) }
        }
        while (sp.size > 120) sp.removeAt(0)
    }
}

/**
 * The drum kit on the wall: the kick lights the lower half of one panel (left and right in turns), a snare or a clap
 * the upper half of the other, the hi-hats flicker along the top edge and the bass glows by the fireplace.  Every hit
 * has its own colour.
 */
class BeatBlocks(g: Geometry) : Effect(g) {
    private val blk = FloatArray(4)               // left low, right low, left high, right high
    private val hue = FloatArray(4)
    private var kicks = 0; private var hits = 0; private var prevOnset = 0f; private var sinceKick = 1f; private var dropF = 0f

    override fun render(c: Ctx) {
        sinceKick += c.dt
        if (c.kick) {
            val s = kicks % 2; kicks++
            blk[s] = 1f; blk[1 - s] = max(blk[1 - s], 0.25f); hue[s] = kicks * 0.17f; sinceKick = 0f
        }
        val on = c.a.onset
        // the snare: a hit between two kicks, or the second and fourth beat of the bar
        if (on > 0.55f && prevOnset <= 0.55f && sinceKick > 0.08f || c.beat && c.a.beatCount % 2 == 1) {
            val s = 2 + hits % 2; hits++
            blk[s] = 0.6f + 0.4f * on; hue[s] = 0.5f + hits * 0.13f
        }
        prevOnset = on
        if (c.drop) { dropF = 1f; for (i in 0..3) blk[i] = 1f }
        dropF *= exp(-c.dt * 3f)
        for (i in 0..3) blk[i] *= exp(-c.dt * 6.5f)
        val hat = boost(c.a.high, c.intensity)
        val bass = boost(max(c.a.bass, c.a.sub), c.intensity)

        for (col in 0 until N) {
            val s = if (col < 6) 0 else 1
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val gap = smoothstep(0.03f, 0.06f, kotlin.math.abs(y - 0.5f))
                val b = if (y < 0.5f) s else 2 + s
                pal(c, col, r, hue[b] + y * 0.1f, blk[b] * gap * 0.95f)
                // the bass glows by the fireplace, the hi-hats flicker along the top
                pal(c, col, r, hue[s] + 0.3f, bass * 0.35f * gauss(g.dist[col], 0.35f) * smoothstep(0.45f, 0f, y))
                if (y > 0.88f) { val f = hat * (0.4f + 0.6f * noise3(col * 3.1f, t * 18f, 0f)); out.add(col, r, f * 0.9f, f * 0.9f, f) }
                if (dropF > 0.01f) { val w = dropF * 0.4f; out.add(col, r, w, w, w) }
            }
        }
    }
}

/**
 * A rainbow analyser that answers at once: one bar per frequency band, bass red by the fireplace, mids yellow and
 * green in the middle of each panel, treble blue and violet at the outer edges.  The bar jumps up with the sound in
 * the same frame and falls fast, a white cap marks the last peak, and the colour of each bar always belongs to its
 * frequency (whatever the palette), so you can read lows, mids and highs from across the room.
 */
class RainbowBars(g: Geometry) : Effect(g) {
    private companion object { val GROUPS = listOf(3..7, 8..11, 12..15, 16..19, 20..24, 25..31) }
    private val lv = FloatArray(N); private val pk = FloatArray(N); private val pkHold = FloatArray(N)
    private val raw = FloatArray(N)
    private val rainbow = Palette.byId("rainbow")
    private val col3 = FloatArray(3)

    override fun render(c: Ctx) {
        // six groups by what the ear hears, not by equal shares of the band list: kick and bass (55–120 Hz), bass line
        // and low voices, warm mids, voices and guitars, presence, cymbals and hi-hats
        for (col in 0 until N) {
            val grp = GROUPS[g.inner[col]]
            var m = 0f
            for (b in grp.first..grp.last) m = max(m, c.a.bands[b])
            raw[col] = boost(m, c.intensity)
        }
        for (col in 0 until N) {
            val v = raw[col]
            lv[col] = if (v > lv[col]) v else lv[col] + (v - lv[col]) * min(1f, c.dt * 11f)
            if (lv[col] >= pk[col]) { pk[col] = lv[col]; pkHold[col] = 0.35f }
            else if (pkHold[col] > 0f) pkHold[col] -= c.dt
            else pk[col] = max(lv[col], pk[col] - c.dt * 0.7f)
        }
        val segs = 14
        for (col in 0 until N) {
            rainbow.rgb(g.dist[col] * 0.78f, col3)
            val top = 0.03f + 0.97f * lv[col]
            for (r in 0 until g.rows) {
                val y = g.y[r]
                // segmented like a hi-fi display; the bar is brighter the louder its band is
                val seg = if (((y * segs) % 1f) > 0.82f) 0.25f else 1f
                val body = smoothstep(top + 0.02f, top - 0.02f, y) * (0.45f + 0.55f * lv[col]) * seg
                val glow = 0.04f + 0.1f * lv[col]
                val k = body + glow
                out.add(col, r, col3[0] * k, col3[1] * k, col3[2] * k)
                val cap = gauss(y - pk[col], g.yw(0.018f)) * (if (pk[col] > 0.06f) 0.9f else 0f)
                if (cap > 0.02f) out.add(col, r, cap, cap, cap)
            }
        }
    }
}

/**
 * The colour organ: lows, mids and highs each have their own colour – red, green, blue – and the wall mixes them
 * as the music plays.  A bass line turns it red, a voice or a guitar green and yellow, cymbals blue and white; the
 * brightness is the loudness of each band in the same frame.  The bass is strongest by the fireplace, the mids in
 * the middle of each panel and the highs at the outer edges, so the three can also be told apart by where they light.
 */
class ColorOrgan(g: Geometry) : Effect(g) {
    private var b = 0f; private var m = 0f; private var h = 0f; private var kickF = 0f
    private val top = FloatArray(3)

    override fun render(c: Ctx) {
        fun follow(cur: Float, v: Float, rel: Float) = if (v > cur) v else cur + (v - cur) * min(1f, c.dt * rel)
        // each band against its own recent loudest moment: a quiet hi-hat still reaches full blue, the loudest bass full red
        fun agc(i: Int, v: Float): Float { top[i] = max(v, top[i] - c.dt * 0.06f); return (v / max(top[i], 0.2f)).coerceIn(0f, 1f) }
        b = follow(b, boost(agc(0, max(c.a.bass, c.a.sub)), c.intensity), 9f)
        m = follow(m, boost(agc(1, c.a.mid), c.intensity), 12f)
        h = follow(h, boost(agc(2, c.a.high), c.intensity), 16f)
        if (c.kick) kickF = 1f
        kickF *= exp(-c.dt * 10f)
        for (col in 0 until N) {
            val d = g.dist[col]
            val wb = 0.35f + 0.65f * gauss(d, 0.35f)
            val wm = 0.35f + 0.65f * gauss(d - 0.5f, 0.3f)
            val wh = 0.35f + 0.65f * gauss(d - 1f, 0.35f)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                // bass from the floor up, highs from the top down, mids everywhere
                val lb = b * wb * (0.55f + 0.45f * smoothstep(b + 0.15f, b - 0.25f, y)) * (1f + 0.35f * kickF)
                val lm = m * wm * 0.7f
                val lh = h * wh * (0.45f + 0.55f * smoothstep(1f - h - 0.15f, 1f - h + 0.25f, y))
                out.add(col, r, lb + 0.25f * lm + 0.1f * lh, 0.1f * lb + lm + 0.35f * lh, 0.12f * lb + 0.1f * lm + lh)
            }
        }
    }
}

object ReactiveEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("music_pulse", "Puls pe muzică", "music", "club", setOf("calm", "groove", "peak", "build")) { MusicPulse(it) },
        EffectInfo("beat_blocks", "Tobe pe perete", "music", "festival", setOf("groove", "peak")) { BeatBlocks(it) },
        EffectInfo("rainbow_bars", "Curcubeu pe frecvențe", "winamp", "rainbow", setOf("calm", "groove", "peak", "build")) { RainbowBars(it) },
        EffectInfo("color_organ", "Orgă de lumini", "music", "rainbow", setOf("calm", "groove", "peak", "build")) { ColorOrgan(it) },
    )
}
