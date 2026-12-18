package ro.geovila.lightstudio.core

import java.util.Calendar
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val N = NUM_PROFILES

/**
 * White Christmas: a Winamp analyser in white and ice, bass by the fireplace and treble at the edges, while snow
 * falls from the top of the wall.  A flake that reaches a bar settles on its cap and makes it sparkle; the ones
 * that make it to the floor pile up there as a soft white glow while the music is quiet.  The high notes bring
 * more snow.
 */
class WhiteXmas(g: Geometry) : Effect(g) {
    private val lv = FloatArray(N); private val pk = FloatArray(N); private val pkV = FloatArray(N); private val cur = FloatArray(N)
    private val hit = FloatArray(N); private val ground = FloatArray(N)
    private val fl = ArrayList<FloatArray>()      // column, y, speed, brightness, phase

    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        val nseg = min(16, max(4, g.rows / 2))
        val env = exp(-c.a.beatPhase * 3f)
        val want = sdt * (3f + 9f * boost(c.a.high, c.intensity) + 5f * c.a.level)
        val n = want.toInt() + (if (rng.nextFloat() < want - want.toInt()) 1 else 0)
        repeat(n) { fl += floatArrayOf(rng.nextInt(N).toFloat(), 1.04f, 0.08f + rng.nextFloat() * 0.13f, 0.5f + rng.nextFloat() * 0.45f, rng.nextFloat() * 6.28f) }

        for (col in 0 until N) {
            lv[col] = if (cur[col] > lv[col]) cur[col] else max(cur[col], lv[col] - sdt * 1.6f)
            if (lv[col] >= pk[col]) { pk[col] = lv[col]; pkV[col] = 0f } else { pkV[col] += sdt * 0.9f; pk[col] = max(lv[col], pk[col] - pkV[col] * sdt) }
            hit[col] *= exp(-c.dt * 6f); ground[col] *= exp(-c.dt * 0.12f)
            val capSeg = min(nseg - 1, floor(pk[col] * nseg).toInt())
            for (r in 0 until g.rows) {
                val y = g.y[r]
                // a winter night: deep blue at the top, the snow on the floor at the bottom
                val sky = 0.012f + 0.03f * y
                val snow = 0.3f * ground[col] * smoothstep(0.1f, 0f, y)
                out.set(col, r, 0.25f * sky + snow, 0.45f * sky + snow, sky + snow)
                val sp = y * nseg
                val si = floor(sp).toInt()
                if (g.rows >= nseg * 3 && sp - si >= 0.8f) continue
                val f = si / (nseg - 1f)
                if (si.toFloat() / nseg < lv[col]) {
                    val b = (0.42f + 0.48f * f) * (0.85f + 0.15f * env)
                    out.set(col, r, (0.62f + 0.38f * f) * b, (0.8f + 0.2f * f) * b, b)
                } else if (si == capSeg && pk[col] > 0.03f) {
                    val b = min(1.4f, 0.85f + 0.55f * hit[col])
                    out.set(col, r, b, b, b)
                }
            }
        }

        val it = fl.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f[1] -= f[2] * sdt * (0.85f + 0.15f * sin(t * 1.7f + f[4]))
            val col = f[0].toInt()
            val cap = if (pk[col] > 0.03f) (min(nseg - 1, floor(pk[col] * nseg).toInt()) + 1f) / nseg else 0f
            if (cap > 0f && f[1] <= cap) { hit[col] = 1f; it.remove(); continue }
            if (f[1] <= 0.02f) { ground[col] = min(1f, ground[col] + 0.12f); it.remove(); continue }
            val tw = f[3] * (0.75f + 0.25f * sin(t * 3f + f[4]))
            for (r in 0 until g.rows) { val v = gauss(g.y[r] - f[1], g.yw(0.017f)) * tw; if (v > 0.02f) out.add(col, r, 0.92f * v, 0.96f * v, v) }
        }
        while (fl.size > 140) fl.removeAt(0)
    }
}

/**
 * Big numbers that come in on the left panel, pass behind the fireplace and go on over the right panel, one
 * profile per eighth note, like a running sign.  Every sixteen beats (and on a drop) the wall turns into its
 * negative: the whole wall lights up and the numbers go dark, then back.  They count up; every tenth one is the
 * year (the new one, from December).
 */
class NumberTicker(g: Geometry) : Effect(g) {
    /** Virtual columns: the six left profiles, four that would stand behind the fireplace, the six right ones. */
    private val vcol = IntArray(N) { if (it < 6) it else it + GAP }
    private val track = 6 + GAP + 6
    private val cur = IntArray(track); private val prev = IntArray(track)
    private val hue = FloatArray(track); private val prevHue = FloatArray(track)
    private val qMask = ArrayDeque<Int>(); private val qHue = ArrayDeque<Float>()
    private var step = 0f; private var count = 0; private var beats = 0
    private var negTarget = 0f; private var neg = 0f; private var flash = 0f

    /** 1 when the wall is in its negative (the numbers dark on a lit wall); read by the tests. */
    val negative: Float get() = neg

    private fun nextItem() {
        count = if (count >= 999) 1 else count + 1
        val text = if (count % 10 == 0) year().toString() else count.toString()
        val h = (count * 0.137f) % 1f
        val cols = ArrayList<Int>()
        for ((i, ch) in text.withIndex()) {
            if (i > 0) cols += 0
            for (fc in 0 until 5) cols += glyphColumn(ch - '0', fc)
        }
        // the sign moves to the right, so the last column of a number has to come in first
        for (m in cols.asReversed()) { qMask.addLast(m); qHue.addLast(h) }
        repeat(3) { qMask.addLast(0); qHue.addLast(h) }
    }

    private fun push() {
        cur.copyInto(prev); hue.copyInto(prevHue)
        for (v in track - 1 downTo 1) { cur[v] = cur[v - 1]; hue[v] = hue[v - 1] }
        if (qMask.isEmpty()) nextItem()
        cur[0] = qMask.removeFirst(); hue[0] = qHue.removeFirst()
    }

    override fun render(c: Ctx) {
        if (c.beat) { beats++; if (beats % 16 == 0) negTarget = 1f - negTarget }
        if (c.drop) { negTarget = 1f - negTarget; flash = 1f }
        neg += (negTarget - neg) * min(1f, c.dt * 10f)
        flash *= exp(-c.dt * 5f)
        step += sdt * c.bpm / 60f * 2f
        while (step >= 1f) { step -= 1f; push() }
        val e = smoothstep(0f, 0.35f, step)
        val env = exp(-c.a.beatPhase * 3f)
        val pal = c.pal
        fun pv(v: Float) = if (pal.cyclic) v else 0.4f + 0.6f * (v - floor(v))
        val ink = FloatArray(3); val wall = FloatArray(3)
        for (col in 0 until N) {
            val v = vcol[col]
            val h = prevHue[v] + (hue[v] - prevHue[v]) * e
            pal.rgb(pv(h), ink)
            pal.rgb(pv(t * 0.03f + g.x[col] * 0.35f), wall)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val fy = (y - 0.1f) / 0.8f * 7f
                val on = if (fy < 0f || fy >= 7f) 0f else {
                    val bit = 1 shl (6 - fy.toInt())
                    val a = if (prev[v] and bit != 0) 1f else 0f; val b = if (cur[v] and bit != 0) 1f else 0f
                    a + (b - a) * e
                }
                // positive: coloured numbers on an almost dark wall
                val pk = on * (0.62f + 0.38f * env)
                val pb = 0.035f
                // negative: the wall lit in the palette, the numbers cut out of it
                val nk = (0.42f + 0.22f * env + 0.12f * y) * (1f - on)
                val i = out.idx(col, r)
                for (ch in 0..2) {
                    val pos = ink[ch] * pk + wall[ch] * pb * (1f - on)
                    out.d[i + ch] = pos + (wall[ch] * nk - pos) * neg + flash * 0.6f * (1f - on)
                }
            }
        }
    }

    companion object {
        const val GAP = 4
        /** 5×7 digits, top row first. */
        private val DIGITS = arrayOf(
            arrayOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
            arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
            arrayOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
            arrayOf("11111", "00010", "00100", "00010", "00001", "10001", "01110"),
            arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
            arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
            arrayOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
            arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
            arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
            arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        )
        /** One column of a digit as a bit mask: bit 0 is the top row. */
        fun glyphColumn(d: Int, fc: Int): Int { var m = 0; for (row in 0 until 7) if (DIGITS[d][row][fc] == '1') m = m or (1 shl row); return m }
        private fun year(): Int {
            val cal = Calendar.getInstance().apply { timeInMillis = WallClock.now() }
            return cal.get(Calendar.YEAR) + if (cal.get(Calendar.MONTH) == Calendar.DECEMBER) 1 else 0
        }
    }
}

object WinterEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("white_xmas", "White X-mas", "winamp", "ice", setOf("calm", "groove", "peak")) { WhiteXmas(it) },
        EffectInfo("numbers", "Numere în trecere", "music", "festival", setOf("groove", "peak", "build")) { NumberTicker(it) },
    )
}
