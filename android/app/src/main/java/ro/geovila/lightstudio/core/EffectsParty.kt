package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()
private const val PIf = PI.toFloat()
private const val N = NUM_PROFILES

private fun wrap(v: Float) = v - floor(v)

// ============================================================================ party

/** A wave of raised hands runs along the wall and back, like in a stadium. */
class StadiumWave(g: Geometry) : Effect(g) {
    private var pos = -0.25f; private var dir = 1f; private var hue = 0f; private var flash = 0f
    private val h = FloatArray(N) { 0.1f }
    override fun render(c: Ctx) {
        pos += dir * sdt * 0.7f * c.bpm / 120f
        if (pos > 1.25f) { dir = -1f; hue = wrap(hue + 0.19f) } else if (pos < -0.25f) { dir = 1f; hue = wrap(hue + 0.19f) }
        if (c.kick) flash = 1f
        flash *= exp(-c.dt * 6f)
        for (col in 0 until N) {
            val target = 0.1f + 0.9f * gauss(g.x[col] - pos, 0.12f) + 0.1f * flash
            h[col] += (target - h[col]) * min(1f, sdt * (if (target > h[col]) 14f else 5f))
            val hh = h[col]
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val body = smoothstep(hh + g.yw(0.02f), hh - g.yw(0.03f), y)
                pal(c, col, r, hue + g.x[col] * 0.35f + y * 0.15f, body * (0.45f + 0.55f * y / max(hh, 0.1f)))
                val tip = gauss(y - hh, g.yw(0.025f)) * smoothstep(0.15f, 0.5f, hh) * 0.8f
                out.add(col, r, tip, tip, tip)
            }
        }
    }
}

/** Every kick slams a mirrored pair of profiles to full height; they drain from the top as they fade. */
class KickColumns(g: Geometry) : Effect(g) {
    private val lv = FloatArray(N); private val hu = FloatArray(N); private var last = -1; private var hue = 0f; private var cool = 0f
    override fun render(c: Ctx) {
        cool -= c.dt
        if ((c.kick || c.beat) && cool <= 0f) {
            cool = 0.12f; hue = wrap(hue + 0.13f)
            repeat(if (c.a.energy > 0.55f) 2 else 1) { n ->
                var k = rng.nextInt(6); if (k == last) k = (k + 1 + rng.nextInt(5)) % 6
                last = k
                for (col in 0 until N) if (g.inner[col] == k) { lv[col] = 1f; hu[col] = hue + n * 0.33f }
            }
        }
        val decay = exp(-sdt * 2.6f)
        for (col in 0 until N) {
            lv[col] *= decay
            val l = lv[col]; val top = sqrt(l)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                pal(c, col, r, hue + g.dist[col] * 0.2f, 0.05f)
                if (l < 0.02f) continue
                val body = smoothstep(top + g.yw(0.02f), top - g.yw(0.04f), y)
                pal(c, col, r, hu[col] + y * 0.12f, body * (0.25f + 0.85f * l))
                val w = gauss(y - top, g.yw(0.03f)) * l + body * max(0f, l - 0.75f) * 2f
                out.add(col, r, w, w, w)
            }
        }
    }
}

/** A chessboard of two colours that swaps its squares on every beat. */
class Checker(g: Geometry) : Effect(g) {
    private var flip = 0; private var k = 0f; private var hue = 0f; private var beats = 0
    private val a = FloatArray(3); private val b = FloatArray(3)
    override fun render(c: Ctx) {
        if (c.beat) { flip = 1 - flip; beats++; if (beats % 8 == 0) hue = wrap(hue + 0.23f) }
        k += (flip - k) * min(1f, sdt * 14f)
        val pulse = 0.6f + 0.4f * exp(-c.a.beatPhase * 3f)
        c.pal.rgb(hue, a); c.pal.rgb(wrap(hue + 0.45f), b)
        val segs = 4
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r] * segs; val s = y.toInt().coerceAtMost(segs - 1); val fy = y - s
            val edge = smoothstep(0f, 0.14f, fy) * smoothstep(1f, 0.86f, fy)
            val on = if ((g.inner[col] + s) % 2 == 0) k else 1f - k
            val o = out.idx(col, r)
            for (ch in 0..2) out.d[o + ch] = (a[ch] * on + b[ch] * (1f - on) * 0.45f) * edge * pulse
        }
    }
}

/** Coloured paper thrown over the room on every beat: it flutters down and twinkles. */
class Confetti(g: Geometry) : Effect(g) {
    private class P(var col: Int, var y: Float, val v: Float, val hue: Float, var ph: Float)
    private val ps = ArrayList<P>()
    override fun render(c: Ctx) {
        var n = 0
        if (c.beat) n += (8 + 8 * c.intensity).toInt()
        if (c.drop) n += 40
        if (rng.nextFloat() < sdt * 6f * c.a.level) n++
        repeat(n) { ps += P(rng.nextInt(N), 1.02f + rng.nextFloat() * 0.25f, 0.22f + rng.nextFloat() * 0.4f, rng.nextFloat(), rng.nextFloat() * TAU) }
        val it = ps.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.y -= p.v * sdt; p.ph += sdt * 9f
            if (rng.nextFloat() < sdt * 0.9f) { val nc = p.col + (if (rng.nextBoolean()) 1 else -1); if (nc in 0 until N && g.side[nc] == g.side[p.col]) p.col = nc }
            if (p.y < -0.05f) { it.remove(); continue }
            c.pal.rgb(p.hue, tmp)
            val tw = 0.55f + 0.45f * sin(p.ph)
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - p.y, g.yw(0.016f)) * tw; if (k > 0.03f) out.addRgb(p.col, r, tmp, k) }
        }
        while (ps.size > 220) ps.removeAt(0)
    }
}

/** On each beat a new colour sweeps over the old one: from the fireplace, from the floor, from the ends, from the ceiling. */
class ColorWipe(g: Geometry) : Effect(g) {
    private var mode = 0; private var p = 1f; private var hueA = 0f; private var hueB = 0.3f; private var since = 0f
    private val a = FloatArray(3); private val b = FloatArray(3)
    override fun render(c: Ctx) {
        since += c.dt
        if ((c.beat && p > 0.6f) || since > 2.5f) { hueA = hueB; hueB = wrap(hueB + 0.27f); mode = (mode + 1) % 4; p = 0f; since = 0f }
        p = min(1f, p + sdt * c.bpm / 60f * 1.6f)
        c.pal.rgb(hueA, a); c.pal.rgb(hueB, b)
        val e = p * 1.25f
        val front = smoothstep(1f, 0.8f, p) * 0.6f
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val u = when (mode) { 0 -> g.dist[col] * 0.8f + y * 0.2f; 1 -> y; 2 -> (1f - g.dist[col]) * 0.8f + (1f - y) * 0.2f; else -> 1f - y }
            val k = smoothstep(e, e - 0.12f, u)
            val w = gauss(u - (e - 0.06f), 0.04f) * front
            val o = out.idx(col, r)
            for (ch in 0..2) out.d[o + ch] = (a[ch] * (1f - k) + b[ch] * k) * 0.8f + w
        }
    }
}

/** Two snakes of light crawl through all twelve profiles, up one and down the next; louder music makes them longer and faster. */
class Snake(g: Geometry) : Effect(g) {
    private var head = 0f; private var pulse = 0f
    override fun render(c: Ctx) {
        head = (head + sdt * (1.6f + 3f * c.a.level) * c.bpm / 120f) % N
        if (c.kick) pulse = 1f
        pulse *= exp(-c.dt * 6f)
        val len = 2.2f + 2.5f * c.a.energy
        for (col in 0 until N) for (r in 0 until g.rows) {
            val f = g.y[r]
            val s = col + (if (col % 2 == 0) f else 1f - f)
            var best = 0f; var white = 0f
            for (n in 0..1) {
                var d = head + n * N / 2f - s; d -= floor(d / N) * N
                if (d < len) { val k = 1f - d / len; best = max(best, k * k * (0.8f + 0.4f * pulse)); if (d < 0.12f) white = max(white, 1f - d / 0.12f) }
            }
            pal(c, col, r, s / N + t * 0.03f, best + 0.03f)
            if (white > 0f) out.add(col, r, white, white, white)
        }
    }
}

/** Bass grows from the floor and treble hangs from the ceiling; where they meet, the wall sparks white. */
class Hourglass(g: Geometry) : Effect(g) {
    private val lo = FloatArray(N); private val hi = FloatArray(N); private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        for (col in 0 until N) {
            val pi = 5 - g.inner[col]; val partner = if (col < 6) 5 - pi else 6 + pi
            val a = cur[col] * 0.62f; val b = cur[partner] * 0.62f
            lo[col] = if (a > lo[col]) a else lo[col] * 0.88f + a * 0.12f
            hi[col] = if (b > hi[col]) b else hi[col] * 0.88f + b * 0.12f
            val l = lo[col]; val h = hi[col]
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val kb = smoothstep(l + g.yw(0.02f), l - g.yw(0.02f), y)
                val kt = smoothstep(1f - h - g.yw(0.02f), 1f - h + g.yw(0.02f), y)
                pal(c, col, r, y * 0.5f + t * 0.02f, kb * (0.35f + 0.65f * y / max(l, 0.05f)))
                pal(c, col, r, 0.5f + (1f - y) * 0.5f + t * 0.02f, kt * (0.35f + 0.65f * (1f - y) / max(h, 0.05f)))
                val w = kb * kt + 0.5f * (gauss(y - l, g.yw(0.012f)) + gauss(y - (1f - h), g.yw(0.012f)))
                out.add(col, r, w, w, w)
            }
        }
    }
}

/** Spectrum bars that open from the middle of each profile towards the floor and the ceiling. */
class CenterEq(g: Geometry) : Effect(g) {
    private val lv = FloatArray(N); private val pk = FloatArray(N); private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        for (col in 0 until N) {
            lv[col] = if (cur[col] > lv[col]) cur[col] else lv[col] * 0.88f + cur[col] * 0.12f
            pk[col] = max(lv[col], pk[col] - sdt * 0.4f)
            val h = max(lv[col], 0.04f)
            for (r in 0 until g.rows) {
                val d = abs(g.y[r] - 0.5f) * 2f
                val lit = smoothstep(h + g.yw(0.03f), h - g.yw(0.03f), d)
                pal(c, col, r, d * 0.6f + g.dist[col] * 0.2f + t * 0.02f, lit * (1f - 0.55f * d / h))
                val p = gauss(d - pk[col], g.yw(0.025f)) * 0.8f
                out.add(col, r, p, p, p)
            }
        }
    }
}

/** A dance floor stood on its end: tiles light up in random colours on the beat and fade. */
class DiscoFloor(g: Geometry) : Effect(g) {
    private val segs = 4
    private val b = FloatArray(N * segs); private val hu = FloatArray(N * segs)
    override fun render(c: Ctx) {
        val decay = exp(-sdt * 2.4f)
        for (i in b.indices) b[i] *= decay
        if (c.beat) { for (i in b.indices) if (rng.nextFloat() < 0.42f) { b[i] = 1f; hu[i] = rng.nextFloat() } }
        else if (c.kick) repeat(4) { val i = rng.nextInt(b.size); b[i] = 1f; hu[i] = rng.nextFloat() }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r] * segs; val s = y.toInt().coerceAtMost(segs - 1); val fy = y - s
            val edge = smoothstep(0f, 0.14f, fy) * smoothstep(1f, 0.86f, fy)
            val i = col * segs + s
            pal(c, col, r, hu[i], (0.06f + 0.94f * b[i]) * edge)
        }
    }
}

/** Teeth of two colours, one set from the floor and one from the ceiling, that trade lengths on every beat. */
class Zipper(g: Geometry) : Effect(g) {
    private var flip = 0; private var k = 0f; private var hue = 0f; private var beats = 0
    override fun render(c: Ctx) {
        if (c.beat) { flip = 1 - flip; beats++; if (beats % 8 == 0) hue = wrap(hue + 0.21f) }
        k += (flip - k) * min(1f, sdt * 10f)
        val moving = 1f - abs(2f * k - 1f)
        for (col in 0 until N) {
            val even = g.inner[col] % 2 == 0
            val h = 0.3f + 0.55f * (if (even) k else 1f - k)
            for (r in 0 until g.rows) {
                val y = if (even) g.y[r] else 1f - g.y[r]
                val body = smoothstep(h + g.yw(0.02f), h - g.yw(0.02f), y)
                pal(c, col, r, hue + (if (even) 0f else 0.5f) + y * 0.12f, body * (0.4f + 0.6f * y / h))
                val w = gauss(y - h, g.yw(0.03f)) * (0.25f + 0.75f * moving)
                out.add(col, r, w, w, w)
            }
        }
    }
}

/** Blocks drop on the beat and pile up; once the pile is three rows deep everywhere, the bottom row flashes and disappears. */
class Tetris(g: Geometry) : Effect(g) {
    private class B(val col: Int, var y: Float, val hue: Float)
    private val levels = 6
    private val cell = Array(N) { FloatArray(levels) }
    private val stack = IntArray(N)
    private val falling = ArrayList<B>()
    private var clearT = 0f; private var hue = 0f
    override fun render(c: Ctx) {
        val bh = 1f / levels
        if (clearT > 0f) {
            clearT -= c.dt
            if (clearT <= 0f) for (col in 0 until N) {
                for (l in 0 until levels - 1) cell[col][l] = cell[col][l + 1]
                stack[col] = max(0, stack[col] - 1)
            }
        }
        if ((c.beat || (c.kick && falling.isEmpty())) && clearT <= 0f) {
            hue = wrap(hue + 0.11f)
            // the next pair goes on the lowest pile, so rows keep filling up
            var low = Int.MAX_VALUE
            val load = IntArray(6) { k -> val col = 6 + k; stack[col] + falling.count { it.col == col } }
            for (k in 0 until 6) low = min(low, load[k])
            val cand = (0 until 6).filter { load[it] <= low + 1 }
            val k = cand[rng.nextInt(cand.size)]
            for (col in 0 until N) if (g.inner[col] == k) falling += B(col, 1.05f, hue)
        }
        val it = falling.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.y -= sdt * 1.5f * c.bpm / 120f
            if (b.y <= stack[b.col] * bh) {
                if (stack[b.col] < levels) { cell[b.col][stack[b.col]] = b.hue; stack[b.col]++ }
                it.remove()
            }
        }
        if (stack.any { it >= levels }) { stack.fill(0); falling.clear() }
        if (clearT <= 0f && stack.all { it >= 3 }) clearT = 0.3f
        val flash = (clearT / 0.3f).coerceIn(0f, 1f)
        for (col in 0 until N) {
            for (r in 0 until g.rows) {
                val y = g.y[r] * levels; val l = y.toInt().coerceAtMost(levels - 1); val fy = y - l
                if (l >= stack[col]) continue
                val edge = smoothstep(0f, 0.18f, fy) * smoothstep(1f, 0.82f, fy)
                pal(c, col, r, cell[col][l], (0.5f + 0.12f * l) * edge)
                if (l == 0 && flash > 0f) out.add(col, r, flash, flash, flash)
            }
        }
        for (b in falling) for (r in 0 until g.rows) {
            val y = g.y[r]
            val k = smoothstep(b.y - 0.02f, b.y + 0.01f, y) * smoothstep(b.y + bh + 0.02f, b.y + bh - 0.01f, y)
            if (k > 0f) { pal(c, b.col, r, b.hue, k); out.add(b.col, r, 0.25f * k, 0.25f * k, 0.25f * k) }
        }
    }
}

/** Blocks of three profiles in two colours that swap on the beat and jump up with every kick. */
class ColorFlip(g: Geometry) : Effect(g) {
    private var flip = 0; private var k = 0f; private var hue = 0f; private var beats = 0
    private val a = FloatArray(3); private val b = FloatArray(3)
    override fun render(c: Ctx) {
        if (c.beat) { flip = 1 - flip; beats++; if (beats % 16 == 0) hue = wrap(hue + 0.19f) }
        k += (flip - k) * min(1f, sdt * 16f)
        val hgt = 0.3f + 0.7f * exp(-c.a.beatPhase * 2.2f)
        c.pal.rgb(hue, a); c.pal.rgb(wrap(hue + 0.5f), b)
        for (col in 0 until N) {
            val on = if (g.inner[col] / 3 == 0) k else 1f - k
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val body = smoothstep(hgt + 0.03f, hgt - 0.05f, y)
                val br = 0.16f + 0.84f * body * (0.55f + 0.45f * y / hgt)
                val o = out.idx(col, r)
                for (ch in 0..2) out.d[o + ch] = (a[ch] * on + b[ch] * (1f - on)) * br
            }
        }
    }
}

/** Every kick shoots a jet of light from the floor on a pair of profiles; it climbs, hangs and falls back. */
class Geysers(g: Geometry) : Effect(g) {
    private val h = FloatArray(N); private val v = FloatArray(N); private val hu = FloatArray(N)
    private var hue = 0f; private var last = -1
    override fun render(c: Ctx) {
        if (c.kick) {
            hue = wrap(hue + 0.09f)
            repeat(if (c.a.energy > 0.55f) 2 else 1) { n ->
                var k = rng.nextInt(6); if (k == last) k = (k + 1 + rng.nextInt(5)) % 6
                last = k
                val v0 = (3.6f + 0.9f * rng.nextFloat()) * (0.8f + 0.2f * c.intensity.coerceAtMost(1f))
                for (col in 0 until N) if (g.inner[col] == k) { v[col] = v0; hu[col] = hue + n * 0.3f }
            }
        }
        val simmer = 0.06f + 0.1f * c.a.bass
        for (col in 0 until N) {
            if (v[col] != 0f || h[col] > 0f) { h[col] += v[col] * sdt; v[col] -= 11f * sdt; if (h[col] <= 0f) { h[col] = 0f; v[col] = 0f } }
            val hh = h[col]
            for (r in 0 until g.rows) {
                val y = g.y[r]
                pal(c, col, r, hue + 0.1f, simmer * smoothstep(0.14f, 0f, y) * 2f)
                if (hh <= 0.01f) continue
                val body = smoothstep(hh + g.yw(0.02f), hh - g.yw(0.02f), y)
                pal(c, col, r, hu[col] + y * 0.25f, body * (0.35f + 0.65f * y / max(hh, 0.05f)))
                var w = gauss(y - hh, g.yw(0.03f)) * 0.9f
                if (y > hh && y < hh + 0.14f && rng.nextFloat() < 0.22f) w += 0.6f * (1f - (y - hh) / 0.14f)
                out.add(col, r, w, w, w)
            }
        }
    }
}

/** A beam sweeps around the fireplace like a radar; wherever it passes it leaves the picture of the sound. */
class Radar(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows); private var ph = 0f
    private val rmax = g.radius.maxOf { it.max() }
    override fun render(c: Ctx) {
        ph += sdt * c.bpm / 120f * 0.5f
        val tri = abs(2f * (ph - floor(ph)) - 1f)
        val ang = -0.35f + tri * (PIf + 0.7f)
        val decay = exp(-sdt * 1.6f)
        for (i in buf.d.indices) buf.d[i] *= decay
        for (col in 0 until N) for (r in 0 until g.rows) {
            val beam = gauss(g.angle[col][r] - ang, 0.1f)
            val o = buf.idx(col, r)
            if (beam > 0.05f) {
                val rad = g.radius[col][r] / rmax
                val lvl = boost(c.a.bands[(rad * (NUM_BANDS - 5)).toInt().coerceIn(0, NUM_BANDS - 1)], c.intensity)
                c.pal.rgb(rad * 0.8f + t * 0.02f, tmp)
                val k = beam * (0.15f + lvl)
                for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], tmp[ch] * k)
            }
            val w = beam * 0.25f
            out.set(col, r, buf.d[o] + w, buf.d[o + 1] + w, buf.d[o + 2] + w)
        }
    }
}

/** Dashes of light ride up on one profile and down on the next, one step per beat. */
class Elevator(g: Geometry) : Effect(g) {
    private var ph = 0f; private var pulse = 0f
    override fun render(c: Ctx) {
        ph += sdt * c.bpm / 120f
        if (c.kick) pulse = 1f
        pulse *= exp(-c.dt * 5f)
        for (col in 0 until N) {
            val up = g.inner[col] % 2 == 0
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val u = y / 0.5f + (if (up) -ph else ph); val f = u - floor(u)
                val blk = smoothstep(0f, 0.1f, f) * smoothstep(0.6f, 0.5f, f)
                pal(c, col, r, (if (up) 0f else 0.5f) + t * 0.02f + y * 0.1f, blk * (0.5f + 0.5f * pulse) + 0.04f)
            }
        }
    }
}

/** Streaks of light shot across the whole wall, one per beat, each at its own height and from the other side. */
class Tracers(g: Geometry) : Effect(g) {
    private class T(val lane: Float, var x: Float, val dir: Float, val hue: Float)
    private val ts = ArrayList<T>(); private var n = 0; private var cool = 0f
    override fun render(c: Ctx) {
        cool -= c.dt
        if ((c.beat || c.kick) && cool <= 0f) {
            cool = 0.12f
            repeat(2) {
                n++
                val dir = if (n % 2 == 0) 1f else -1f
                ts += T(0.1f + 0.8f * ((n * 3) % 7) / 6f, if (dir > 0) -0.15f else 1.15f, dir, wrap(n * 0.17f))
            }
        }
        val speed = 1.3f * c.bpm / 120f
        val it = ts.iterator()
        while (it.hasNext()) {
            val tr = it.next()
            tr.x += tr.dir * speed * sdt
            if (tr.x < -0.9f || tr.x > 1.9f) { it.remove(); continue }
            c.pal.rgb(tr.hue, tmp)
            for (col in 0 until N) {
                val d = (tr.x - g.x[col]) * tr.dir
                if (d < -0.05f || d > 0.75f) continue
                val k = if (d < 0f) gauss(d, 0.03f) else (1f - d / 0.75f).let { it * sqrt(it) }
                val head = if (d < 0.06f) 1f - abs(d) / 0.06f else 0f
                for (r in 0 until g.rows) {
                    val v = gauss(g.y[r] - tr.lane, g.yw(0.055f)) * k
                    if (v < 0.02f) continue
                    out.addRgb(col, r, tmp, v)
                    if (head > 0f) { val w = v * head.coerceAtLeast(0f) * 0.8f; out.add(col, r, w, w, w) }
                }
            }
        }
        while (ts.size > 16) ts.removeAt(0)
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, t * 0.02f, 0.03f)
    }
}

// ============================================================================ relax, with the music

/** The wall breathes: four seconds in, five out, whatever the tempo; the music only makes the glow a little fuller. */
class Breath(g: Geometry) : Effect(g) {
    private var ph = 0f; private var lvl = 0f
    override fun render(c: Ctx) {
        ph = (ph + c.flow / 9f) % 1f
        val br = if (ph < 0.44f) 0.5f - 0.5f * cos(ph / 0.44f * PIf) else 0.5f + 0.5f * cos((ph - 0.44f) / 0.56f * PIf)
        lvl += (c.a.level - lvl) * min(1f, c.dt * (if (c.a.level > lvl) 1.2f else 0.5f))
        val h = 0.25f + 0.6f * br + 0.1f * lvl
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val body = smoothstep(h + 0.18f, h - 0.22f, y)
            pal(c, col, r, 0.1f + y * 0.3f + g.dist[col] * 0.08f + t * 0.01f, body * (0.36f + 0.46f * br + 0.2f * lvl))
        }
    }
}

/** A calm sea: the water line sways slowly and the tide comes in with the music and goes out when it quietens. */
class Tide(g: Geometry) : Effect(g) {
    private var e = 0f
    override fun render(c: Ctx) {
        val target = 0.6f * c.a.bass + 0.4f * c.a.level
        e += (target - e) * min(1f, c.dt * (if (target > e) 0.9f else 0.35f))
        for (col in 0 until N) {
            val x = g.x[col]
            val h = 0.32f + 0.3f * e + 0.07f * sin(x * 5f + t * 0.9f) + 0.04f * sin(x * 11f - t * 0.6f)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val water = smoothstep(h + g.yw(0.02f), h - g.yw(0.03f), y)
                val depth = y / max(h, 0.1f)
                pal(c, col, r, 0.15f + depth * 0.45f + t * 0.008f, water * (0.25f + 0.5f * depth))
                pal(c, col, r, 0.75f, (1f - water) * 0.05f * (1f - y))
                val foam = gauss(y - h, g.yw(0.022f)) * 0.4f
                out.add(col, r, foam, foam, foam)
            }
        }
    }
}

/** Paper lanterns rise slowly and glow a little brighter when the music swells. */
class Lanterns(g: Geometry) : Effect(g) {
    private class L(val col: Int, var y: Float, val v: Float, val size: Float, val hue: Float, var age: Float = 0f)
    private val ls = ArrayList<L>(); private var next = 0f; private var lvl = 0f
    override fun render(c: Ctx) {
        next -= sdt
        if (ls.size < 10 && (next <= 0f || (c.beat && rng.nextFloat() < 0.3f))) {
            ls += L(rng.nextInt(N), -0.1f, 0.05f + rng.nextFloat() * 0.05f, 0.07f + rng.nextFloat() * 0.05f, rng.nextFloat())
            next = 2.5f + rng.nextFloat() * 2f
        }
        lvl += (c.a.level - lvl) * min(1f, c.dt * 1.5f)
        val it = ls.iterator()
        while (it.hasNext()) {
            val l = it.next()
            l.y += l.v * sdt; l.age += sdt
            if (l.y > 1.2f) { it.remove(); continue }
            val k0 = smoothstep(0f, 1.5f, l.age) * smoothstep(1.15f, 0.85f, l.y) * (0.55f + 0.2f * sin(l.age * 1.3f) + 0.25f * lvl)
            c.pal.rgb(l.hue, tmp)
            for (dc in -1..1) {
                val col = l.col + dc
                if (col !in 0 until N || g.side[col] != g.side[l.col]) continue
                val w = if (dc == 0) 1f else 0.28f
                for (r in 0 until g.rows) {
                    val d = g.y[r] - l.y
                    val k = gauss(d, l.size) * k0 * w
                    if (k < 0.01f) continue
                    out.addRgb(col, r, tmp, k)
                    if (dc == 0) { val core = gauss(d, l.size * 0.35f) * k0 * 0.25f; out.add(col, r, core, core * 0.9f, core * 0.7f) }
                }
            }
        }
    }
}

/** Each beat leaves a soft band of light that drifts up from the floor and fades, like an echo. */
class Echo(g: Geometry) : Effect(g) {
    private val bands = ArrayList<FloatArray>()      // y, hue
    private var cool = 0f; private var hue = 0f
    override fun render(c: Ctx) {
        cool -= c.dt
        if (((c.beat || c.kick) && cool <= 0f) || cool < -3f) { hue = wrap(hue + 0.09f); bands += floatArrayOf(-0.08f, hue); cool = 2.6f }
        val it = bands.iterator()
        while (it.hasNext()) { val b = it.next(); b[0] += 0.3f * sdt; if (b[0] > 1.2f) it.remove() }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            pal(c, col, r, hue + y * 0.1f, 0.04f)
            for (b in bands) {
                val yy = b[0] - 0.07f * g.dist[col]
                val k = gauss(y - yy, 0.04f + 0.05f * max(0f, b[0])) * smoothstep(1.1f, 0.45f, b[0]) * 0.7f
                if (k > 0.01f) pal(c, col, r, b[1] + g.dist[col] * 0.06f, k)
            }
        }
        while (bands.size > 14) bands.removeAt(0)
    }
}

/** A still lake at night: every now and then a note drops in and its rings spread slowly over the wall. */
class Pond(g: Geometry) : Effect(g) {
    private val rings = ArrayList<FloatArray>()      // x, y, radius, hue
    private var cool = 0f
    override fun render(c: Ctx) {
        cool -= c.dt
        if (((c.kick || c.beat) && cool <= 0f) || cool < -4f) {
            rings += floatArrayOf(rng.nextFloat(), 0.15f + rng.nextFloat() * 0.7f, 0f, rng.nextFloat())
            cool = 0.9f + rng.nextFloat() * 0.8f
        }
        val it = rings.iterator()
        while (it.hasNext()) { val rg = it.next(); rg[2] += 0.26f * sdt; if (rg[2] > 1f) it.remove() }
        while (rings.size > 8) rings.removeAt(0)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            pal(c, col, r, 0.1f + y * 0.1f, 0.1f)
            for (rg in rings) {
                val dx = (g.x[col] - rg[0]) * g.aspect; val dy = y - rg[1]
                val d = sqrt(dx * dx + dy * dy)
                val amp = 1f - rg[2]
                val k = (gauss(d - rg[2], 0.055f) + gauss(d - rg[2] * 0.55f, 0.04f) * 0.45f) * amp
                if (k > 0.01f) pal(c, col, r, rg[3] + d * 0.2f, k)
            }
        }
    }
}

/** Evening sky over a warm glow from the fireplace; the glow grows slowly while the music is fuller. */
class Horizon(g: Geometry) : Effect(g) {
    private var e = 0f
    override fun render(c: Ctx) {
        val target = 0.5f * c.a.energy + 0.5f * c.a.level
        e += (target - e) * min(1f, c.dt * (if (target > e) 0.5f else 0.2f))
        val w = 0.25f + 0.45f * e
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val drift = 0.08f * fbm(g.x[col] * 2f + t * 0.03f, y * 2f, t * 0.02f)
            pal(c, col, r, 0.15f + (1f - y) * 0.5f + drift, 0.1f + 0.2f * (1f - y))
            val glow = gauss(g.radius[col][r], w) * (0.3f + 0.5f * e)
            out.add(col, r, glow, glow * 0.58f, glow * 0.22f)
        }
    }
}

// ============================================================================ Christmas, with the music

private val XR = floatArrayOf(0.88f, 0.06f, 0.10f)      // red
private val XG = floatArrayOf(0.04f, 0.62f, 0.20f)      // green
private val XY = floatArrayOf(1f, 0.72f, 0.22f)         // gold
private val XW = floatArrayOf(1f, 0.93f, 0.82f)         // warm white
private val XB = floatArrayOf(0.10f, 0.35f, 1f)         // blue
private val BULBS = arrayOf(XR, XY, XG, XB)

/** A Christmas tree on each panel: the baubles blink in turns on the beat and the star on top answers the kick. */
class XmasTree(g: Geometry) : Effect(g) {
    private class Ball(val col: Int, val y: Float, val c: Int)
    private val balls = ArrayList<Ball>()
    private val top = FloatArray(N)
    private var beats = 0; private var star = 0f; private var lvl = 0f
    init {
        for (col in 0 until N) {
            val off = abs((col % 6) - 2.5f)
            top[col] = 0.9f - 0.24f * (off - 0.5f)
            val n = (top[col] / 0.19f).toInt()
            for (i in 0 until n) balls += Ball(col, 0.12f + (i + 0.25f + 0.5f * rng.nextFloat()) * (top[col] - 0.2f) / n, rng.nextInt(4))
        }
    }
    override fun render(c: Ctx) {
        if (c.beat) beats++
        if (c.kick) star = 1f
        star *= exp(-c.dt * 4f)
        lvl += (c.a.level - lvl) * min(1f, c.dt * 4f)
        val env = exp(-c.a.beatPhase * 2.5f)
        for (col in 0 until N) {
            val centre = col % 6 == 2 || col % 6 == 3
            for (r in 0 until g.rows) {
                val y = g.y[r]
                if (centre && y < 0.07f) { out.set(col, r, 0.22f, 0.10f, 0.03f); continue }
                val body = smoothstep(top[col] + 0.02f, top[col] - 0.06f, y)
                val k = body * (0.75f + 0.25f * sin(y * TAU * 3.2f + 1f)) * (0.22f + 0.25f * lvl)
                out.set(col, r, XG[0] * k, XG[1] * k, XG[2] * k)
                if (centre) {
                    val s = gauss(y - 0.96f, 0.035f) * (0.6f + 0.6f * star); val w = 0.3f * s * star
                    out.add(col, r, XY[0] * s + w, XY[1] * s + w, XY[2] * s + w)
                }
            }
        }
        for ((i, b) in balls.withIndex()) {
            val k = if ((i + beats) % 2 == 0) 0.55f + 0.45f * env else 0.12f
            for (r in 0 until g.rows) { val v = gauss(g.y[r] - b.y, g.yw(0.022f)) * k; if (v > 0.02f) out.addRgb(b.col, r, BULBS[b.c], v) }
        }
    }
}

/** A string of coloured bulbs over the whole wall; every eight beats it changes its game: in turns, chasing, twinkling, colour by colour. */
class XmasGarland(g: Geometry) : Effect(g) {
    private var beats = 0
    override fun render(c: Ctx) {
        if (c.beat) beats++
        val env = 0.6f + 0.4f * exp(-c.a.beatPhase * 2.5f)
        val pat = (beats / 8) % 4
        val per = 7
        for (col in 0 until N) {
            for (r in 0 until g.rows) out.set(col, r, 0f, 0.035f, 0.012f)
            for (i in 0 until per) {
                val y = (i + 0.5f) / per + 0.035f * sin(col * 1.05f + i * 0.7f)
                val idx = i + g.inner[col]
                val ci = idx % 4
                val k = when (pat) {
                    0 -> if ((idx + beats) % 2 == 0) env else 0.1f
                    1 -> when ((idx + beats) % 4) { 0 -> 1f; 1 -> 0.4f; else -> 0.08f }
                    2 -> min(1f, 0.3f + 0.7f * noise3(idx * 1.7f + col, t * 2.5f, 0f) * (0.5f + c.a.level))
                    else -> if (ci == beats % 4) env else 0.1f
                }
                for (r in 0 until g.rows) { val v = gauss(g.y[r] - y, g.yw(0.028f)) * k; if (v > 0.02f) out.addRgb(col, r, BULBS[ci], v) }
            }
        }
    }
}

/** Candy-cane stripes climbing the wall in step with the music: red and white, then green and white. */
class CandyCane(g: Geometry) : Effect(g) {
    private var ph = 0f; private var pulse = 0f; private var beats = 0
    override fun render(c: Ctx) {
        ph += sdt * c.bpm / 120f * 0.5f
        if (c.beat) beats++
        if (c.kick) pulse = 1f
        pulse *= exp(-c.dt * 5f)
        val main = if ((beats / 16) % 2 == 0) XR else XG
        val br = 0.55f + 0.45f * pulse
        for (col in 0 until N) for (r in 0 until g.rows) {
            val u = g.y[r] * 2.5f + g.inner[col] * 0.3f - ph; val f = u - floor(u)
            val k = smoothstep(0f, 0.08f, f) * smoothstep(0.5f, 0.42f, f)
            val w = (1f - k) * 0.5f
            out.set(col, r, (main[0] * k + XW[0] * w) * br, (main[1] * k + XW[1] * w) * br, (main[2] * k + XW[2] * w) * br)
        }
    }
}

/** Sleigh bells: the high notes scatter golden glitter over the wall, the beat warms it from below in red, then green. */
class SleighBells(g: Geometry) : Effect(g) {
    private val sp = ArrayList<FloatArray>()      // column, y, life, tone
    private var glow = 0f; private var kicks = 0
    override fun render(c: Ctx) {
        if (c.kick) { glow = 1f; kicks++ }
        glow *= exp(-c.dt * 2.5f)
        val want = sdt * 60f * (0.15f + 1.6f * boost(c.a.high, c.intensity))
        val n = want.toInt() + (if (rng.nextFloat() < want - want.toInt()) 1 else 0)
        repeat(n) { sp += floatArrayOf(rng.nextInt(N).toFloat(), rng.nextFloat(), 1f, rng.nextFloat()) }
        val base = if (kicks % 2 == 0) XR else XG
        for (col in 0 until N) for (r in 0 until g.rows) {
            val k = (0.08f + 0.55f * glow) * smoothstep(0.55f, 0f, g.y[r])
            out.set(col, r, base[0] * k, base[1] * k, base[2] * k)
        }
        val it = sp.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s[2] -= sdt * 2.6f
            if (s[2] <= 0f) { it.remove(); continue }
            val colr = if (s[3] > 0.6f) XW else XY
            for (r in 0 until g.rows) { val v = gauss(g.y[r] - s[1], g.yw(0.016f)) * s[2]; if (v > 0.03f) out.addRgb(s[0].toInt(), r, colr, v) }
        }
        while (sp.size > 160) sp.removeAt(0)
    }
}

/** Snow falls over red and green lights that breathe with the beat; more music, more snow. */
class XmasSnow(g: Geometry) : Effect(g) {
    private val fl = ArrayList<FloatArray>()      // column, y, speed
    override fun render(c: Ctx) {
        if (rng.nextFloat() < sdt * (2.5f + 7f * c.a.level)) fl += floatArrayOf(rng.nextInt(N).toFloat(), 1.05f, 0.09f + rng.nextFloat() * 0.12f)
        val env = exp(-c.a.beatPhase * 2f)
        for (col in 0 until N) {
            val base = if (g.inner[col] % 2 == 0) XR else XG
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val k = (0.1f + 0.3f * env * (0.4f + c.a.level)) * smoothstep(0.55f, 0f, y)
                val snow = 0.22f * smoothstep(0.07f, 0f, y)
                out.set(col, r, base[0] * k + snow, base[1] * k + snow, base[2] * k + snow)
            }
        }
        val it = fl.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f[1] -= f[2] * sdt
            if (f[1] < -0.05f) { it.remove(); continue }
            for (r in 0 until g.rows) { val v = gauss(g.y[r] - f[1], g.yw(0.016f)) * 0.8f; if (v > 0.03f) out.addRgb(f[0].toInt(), r, XW, v) }
        }
        while (fl.size > 120) fl.removeAt(0)
    }
}

object PartyEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("stadium_wave", "Val de stadion", "music", "festival", setOf("groove", "build")) { StadiumWave(it) },
        EffectInfo("kick_columns", "Coloane de bas", "music", "club", setOf("groove", "peak")) { KickColumns(it) },
        EffectInfo("checker", "Tablă de șah", "music", "club", setOf("groove", "peak")) { Checker(it) },
        EffectInfo("confetti", "Confetti", "music", "rainbow", setOf("peak", "groove")) { Confetti(it) },
        EffectInfo("color_wipe", "Cortine de culoare", "music", "festival", setOf("groove", "peak")) { ColorWipe(it) },
        EffectInfo("snake", "Șerpi de lumină", "music", "neon", setOf("groove", "build")) { Snake(it) },
        EffectInfo("hourglass", "Bas jos, înalte sus", "music", "club", setOf("groove", "peak")) { Hourglass(it) },
        EffectInfo("center_eq", "Egalizator din mijloc", "music", "neon", setOf("groove", "peak")) { CenterEq(it) },
        EffectInfo("disco_floor", "Ring de dans", "music", "rainbow", setOf("groove", "peak")) { DiscoFloor(it) },
        EffectInfo("zipper", "Fermoar", "music", "house", setOf("groove", "build")) { Zipper(it) },
        EffectInfo("tetris", "Cărămizi", "music", "festival", setOf("groove")) { Tetris(it) },
        EffectInfo("color_flip", "Blocuri de culoare", "music", "club", setOf("groove", "peak")) { ColorFlip(it) },
        EffectInfo("geysers", "Gheizere", "music", "ocean", setOf("peak", "groove")) { Geysers(it) },
        EffectInfo("radar", "Radar", "music", "aurora", setOf("groove", "build")) { Radar(it) },
        EffectInfo("elevator", "Lift", "music", "techno", setOf("groove", "build")) { Elevator(it) },
        EffectInfo("tracers", "Trasoare", "music", "neon", setOf("peak", "groove")) { Tracers(it) },
        EffectInfo("breath", "Respirație", "music", "chill", setOf("calm")) { Breath(it) },
        EffectInfo("tide", "Maree", "music", "ocean", setOf("calm", "groove")) { Tide(it) },
        EffectInfo("lanterns", "Lampioane", "music", "golden", setOf("calm")) { Lanterns(it) },
        EffectInfo("echo", "Ecou", "music", "chill", setOf("calm", "groove")) { Echo(it) },
        EffectInfo("pond", "Lac liniștit", "music", "ocean", setOf("calm")) { Pond(it) },
        EffectInfo("horizon", "Apus pe muzică", "music", "sunset", setOf("calm")) { Horizon(it) },
        EffectInfo("xmas_tree", "Brad de Crăciun", "special", "xmas", setOf("calm", "groove")) { XmasTree(it) },
        EffectInfo("xmas_garland", "Ghirlandă de beculețe", "special", "xmas", setOf("groove", "peak")) { XmasGarland(it) },
        EffectInfo("candy_cane", "Acadea de Crăciun", "special", "xmas", setOf("groove", "peak", "build")) { CandyCane(it) },
        EffectInfo("sleigh_bells", "Clopoței", "special", "xmas", setOf("calm", "groove", "peak")) { SleighBells(it) },
        EffectInfo("xmas_snow", "Ninsoare pe colinde", "special", "xmas", setOf("calm", "groove")) { XmasSnow(it) },
    )
}
