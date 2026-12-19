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

object ReactiveEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("music_pulse", "Puls pe muzică", "music", "club", setOf("calm", "groove", "peak", "build")) { MusicPulse(it) },
        EffectInfo("beat_blocks", "Tobe pe perete", "music", "festival", setOf("groove", "peak")) { BeatBlocks(it) },
    )
}
