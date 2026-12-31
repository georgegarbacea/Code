package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()
private const val N = NUM_PROFILES

fun hsv(h: Float, s: Float, v: Float, out: FloatArray): FloatArray {
    val hh = (h - floor(h)) * 6f
    val i = hh.toInt()
    val f = hh - i
    val p = v * (1 - s); val q = v * (1 - f * s); val t = v * (1 - (1 - f) * s)
    when (i % 6) {
        0 -> { out[0] = v; out[1] = t; out[2] = p }
        1 -> { out[0] = q; out[1] = v; out[2] = p }
        2 -> { out[0] = p; out[1] = v; out[2] = t }
        3 -> { out[0] = p; out[1] = q; out[2] = v }
        4 -> { out[0] = t; out[1] = p; out[2] = v }
        else -> { out[0] = v; out[1] = p; out[2] = q }
    }
    return out
}

// ============================================================================== Winamp family
/** The classic Winamp analyser: segmented green / yellow / red bars with falling peak caps. */
class WinampBars(g: Geometry, private val vu: Boolean = false) : Effect(g) {
    private val lv = FloatArray(N); private val pk = FloatArray(N); private val pkV = FloatArray(N); private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        if (vu) { val l = boost(c.a.level, c.intensity); for (col in 0 until N) cur[col] = l * (1f - 0.05f * g.inner[col]) }
        else columnLevels(c, false, cur)
        val nseg = min(16, max(4, g.rows / 2))
        for (col in 0 until N) {
            lv[col] = if (cur[col] > lv[col]) cur[col] else max(cur[col], lv[col] - sdt * 1.6f)
            if (lv[col] >= pk[col]) { pk[col] = lv[col]; pkV[col] = 0f } else { pkV[col] += sdt * 0.9f; pk[col] = max(lv[col], pk[col] - pkV[col] * sdt) }
            val capSeg = min(nseg - 1, floor(pk[col] * nseg).toInt())
            for (r in 0 until g.rows) {
                val sp = g.y[r] * nseg
                val si = floor(sp).toInt()
                val gap = g.rows < nseg * 3 || sp - si < 0.8f
                if (!gap) continue
                val f = si / (nseg - 1f)
                if (si.toFloat() / nseg < lv[col]) {
                    if (f > 0.85f) out.set(col, r, 1f, 0.08f, 0.05f) else if (f > 0.6f) out.set(col, r, 1f, 0.85f, 0.05f) else out.set(col, r, 0.1f, 1f, 0.2f)
                } else if (si == capSeg && pk[col] > 0.03f) out.set(col, r, 0.9f, 0.9f, 0.9f)
            }
        }
    }
}

/** Winamp "fire" analyser: bars drawn with the fire palette that leave a glowing trail. */
class WinampFire(g: Geometry) : Effect(g) {
    private val buf = Array(N) { FloatArray(g.rows) }; private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        val decay = 0.9f.pow(sdt * 60f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val v = if (y <= cur[col]) 1f - y / max(cur[col], 0.05f) * 0.75f else 0f
            buf[col][r] = max(v, buf[col][r] * decay)
            pal(c, col, r, buf[col][r] * 0.95f, smoothstep(0f, 0.12f, buf[col][r]))
        }
    }
}

/** Oscilloscope: the waveform drawn across the twelve profiles with persistence. */
class Oscilloscope(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows)
    override fun render(c: Ctx) {
        val decay = 0.8f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        val wf = c.a.waveform
        for (col in 0 until N) {
            val p = g.x[col] * (wf.size - 1)
            val i0 = p.toInt().coerceIn(0, wf.size - 2)
            val w = (wf[i0] + (wf[i0 + 1] - wf[i0]) * (p - i0)).coerceIn(-1f, 1f) * (0.4f + 0.6f * c.intensity)
            val y0 = 0.5f + 0.45f * w
            c.pal.rgb(g.x[col] * 0.3f + t * 0.05f, tmp)
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - y0, g.yw(0.03f)); if (k > 0.02f) { val o = buf.idx(col, r); for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], tmp[ch] * k) } }
        }
        out.copyFrom(buf)
    }
}

/** MilkDrop-style feedback: the picture zooms and rotates into itself while the spectrum is injected. */
class MilkDrop(g: Geometry) : Effect(g) {
    private var buf = FloatArray(N * g.rows * 3); private var nb = FloatArray(N * g.rows * 3); private val cur = FloatArray(N)
    private fun sample(x: Float, y: Float, ch: Int): Float {
        if (x < 0f || y < 0f || x > N - 1f || y > g.rows - 1f) return 0f
        val x0 = x.toInt().coerceAtMost(N - 2); val y0 = y.toInt().coerceAtMost(g.rows - 2)
        val fx = x - x0; val fy = y - y0
        fun at(cx: Int, cy: Int) = buf[(cx * g.rows + cy) * 3 + ch]
        return (at(x0, y0) * (1 - fx) + at(x0 + 1, y0) * fx) * (1 - fy) + (at(x0, y0 + 1) * (1 - fx) + at(x0 + 1, y0 + 1) * fx) * fy
    }
    override fun render(c: Ctx) {
        val rows = g.rows
        val k = (0.96f - 0.05f * c.a.bass * c.intensity).pow(sdt * 60f)
        val a = (0.02f * (1f + 2f * c.a.mid) + 0.02f * sin(t * 0.3f)) * sdt * 60f * 0.2f
        val ca = cos(a); val sa = sin(a)
        val ax = 1f / N; val ay = 1f / rows / max(0.2f, g.aspect)
        val ox = (N - 1) / 2f; val oy = g.centerY * (rows - 1)
        val dec = 0.93f.pow(sdt * 60f)
        columnLevels(c, true, cur)
        for (col in 0 until N) for (r in 0 until rows) {
            val dx = (col - ox) * ax; val dy = (r - oy) * ay
            val sx = (dx * ca - dy * sa) * k / ax + ox; val sy = (dx * sa + dy * ca) * k / ay + oy
            val o = (col * rows + r) * 3
            val inj = gauss(g.y[r] - (g.centerY + 0.25f + (cur[col] - 0.5f) * 0.4f), g.yw(0.04f)) * cur[col] * 0.6f
            c.pal.rgb(t * 0.07f + g.dist[col] * 0.3f, tmp)
            for (ch in 0..2) nb[o + ch] = min(1.5f, sample(sx, sy, ch) * dec + tmp[ch] * inj)
        }
        if (c.beat) { val col = rng.nextInt(N); val r = rng.nextInt(rows); c.pal.rgb(rng.nextFloat(), tmp); val o = (col * rows + r) * 3; for (ch in 0..2) nb[o + ch] += tmp[ch] * 1.2f }
        val sw = buf; buf = nb; nb = sw
        for (i in buf.indices) out.d[i] = buf[i]
    }
}

// ================================================================================ more music
class DigitalRain(g: Geometry) : Effect(g) {
    private val buf = Array(N) { FloatArray(g.rows) }; private val drops = ArrayList<FloatArray>()
    override fun render(c: Ctx) {
        val rate = 0.5f * (1f + 4f * c.a.high + 2f * c.a.level)
        for (col in 0 until N) if (rng.nextFloat() < rate * sdt * 0.8f) drops += floatArrayOf(col.toFloat(), g.rows + 1f, (8f + rng.nextFloat() * 18f) * g.rows / 60f)
        val decay = 0.9f.pow(sdt * 60f)
        val it = drops.iterator()
        while (it.hasNext()) { val d = it.next(); d[1] -= d[2] * sdt * (0.8f + c.a.high); val yi = d[1].toInt(); if (yi < 0) { it.remove(); continue }; if (yi < g.rows) buf[d[0].toInt()][yi] = 1f }
        while (drops.size > 150) drops.removeAt(0)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val v = buf[col][r]
            if (v > 0.97f) out.set(col, r, 0.8f, 1f, 0.85f) else pal(c, col, r, v, v)
            buf[col][r] = v * decay
        }
    }
}

/** A rocket climbs next to the fireplace and bursts into sparks that fall across the wall. */
class Fireworks(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows); private val parts = ArrayList<FloatArray>(); private var rocket = -1f; private var hue = 0f; private var cool = 0f
    override fun render(c: Ctx) {
        cool -= sdt
        if ((c.drop || (c.beat && cool <= 0f && c.a.energy > 0.3f)) && rocket < 0f) { rocket = 0f; hue = rng.nextFloat(); cool = 4f * 60f / c.bpm }
        val decay = 0.86f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        if (rocket >= 0f) {
            rocket += 1.2f * sdt
            for (col in 0 until N) if (g.inner[col] == 0) for (r in 0 until g.rows) { val k = gauss(g.y[r] - rocket, g.yw(0.025f)); buf.add(col, r, k, 0.8f * k, 0.5f * k) }
            if (rocket > 0.7f) {
                repeat(60) { val a = rng.nextFloat() * TAU; val sp = 0.25f + rng.nextFloat() * 0.5f; parts += floatArrayOf(0.5f, rocket, cos(a) * sp * 0.6f, sin(a) * sp * 0.5f, 1f, hue + rng.nextFloat() * 0.15f) }
                rocket = -1f
            }
        }
        val it = parts.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p[0] += p[2] * sdt; p[1] += p[3] * sdt; p[3] -= 0.35f * sdt; p[4] -= sdt * 0.6f
            if (p[4] <= 0f) { it.remove(); continue }
            c.pal.rgb(p[5], tmp)
            for (col in 0 until N) { val wx = gauss(g.x[col] - p[0], 0.035f); if (wx < 0.05f) continue
                for (r in 0 until g.rows) { val k = wx * gauss(g.y[r] - p[1], g.yw(0.02f)) * p[4]; if (k > 0.02f) buf.addRgb(col, r, tmp, k) } }
        }
        for (i in buf.d.indices) out.d[i] = min(1.5f, buf.d[i])
    }
}

class LavaLamp(g: Geometry) : Effect(g) {
    private val ph = FloatArray(24) { rng.nextFloat() * TAU }
    override fun render(c: Ctx) {
        val tt = t * 0.35f
        for (col in 0 until N) { val x = g.x[col] * g.aspect
            for (r in 0 until g.rows) {
                var f = 0f
                for (i in 0 until 6) {
                    val bx = (0.5f + 0.45f * sin(tt * 0.7f + ph[i * 3])) * g.aspect; val by = 0.5f + 0.45f * sin(tt * (0.5f + 0.1f * i) + ph[i * 3 + 1])
                    val rad = 0.12f + 0.04f * sin(tt + ph[i * 3 + 2]) + 0.05f * c.a.bass * c.intensity
                    f += rad * rad / ((x - bx) * (x - bx) + (g.y[r] - by) * (g.y[r] - by) + 1e-3f)
                }
                val v = smoothstep(0.6f, 1.6f, f)
                pal(c, col, r, 0.35f + 0.5f * v + t * 0.01f, 0.12f + 0.88f * v)
            } }
    }
}

class Kaleidoscope(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val seg = TAU / 6f
        val lvl = 0.5f + 0.5f * boost(c.a.level, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) {
            var an = (g.angle[col][r] + t * 0.2f) % seg; if (an < 0) an += seg
            an = abs(an - seg / 2f)
            val rad = g.radius[col][r]
            val v = sin(rad * 12f - t * 2f) * cos(an * 7f + t) + noise3(rad * 4f, an * 3f, t * 0.3f)
            pal(c, col, r, v * 0.4f + rad * 0.5f + t * 0.05f, 0.4f + 0.6f * smoothstep(-0.2f, 0.9f, v) * lvl)
        }
    }
}

class BounceBalls(g: Geometry) : Effect(g) {
    private val y = FloatArray(N); private val v = FloatArray(N); private val buf = Frame(g.rows); private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        if (c.kick || c.beat) { columnLevels(c, true, cur); for (col in 0 until N) if (rng.nextFloat() < 0.5f + 0.4f * c.intensity) v[col] = max(v[col], 0.6f + 1.2f * cur[col]) }
        val decay = 0.75f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        for (col in 0 until N) {
            v[col] -= 1.6f * sdt; y[col] += v[col] * sdt
            if (y[col] < 0f) { y[col] = 0f; v[col] = -v[col] * 0.45f }
            if (y[col] > 1f) { y[col] = 1f; v[col] = -0.5f * kotlin.math.abs(v[col]) }          // off the ceiling and back: pushed on every beat they used to fly away for good
            c.pal.rgb(g.x[col] + t * 0.03f, tmp)
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - y[col], g.yw(0.025f)); if (k > 0.02f) { val o = buf.idx(col, r); for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], tmp[ch] * k) } }
        }
        out.copyFrom(buf)
    }
}

class TheaterChase(g: Geometry) : Effect(g) {
    private var step = 0
    override fun render(c: Ctx) {
        if (c.beat) step++
        val seg = max(2, g.rows / 14)
        val br = 0.75f * (0.6f + 0.4f * c.a.level) + 0.2f
        for (col in 0 until N) for (r in 0 until g.rows) { val q = r / seg; if ((q + step + g.inner[col]) % 3 == 0) pal(c, col, r, (q / 3) * 0.17f + step * 0.11f, br) }
    }
}

class DiscoBall(g: Geometry) : Effect(g) {
    private val sx = FloatArray(36) { rng.nextFloat() }; private val sy = FloatArray(36) { rng.nextFloat() }; private val sh = FloatArray(36) { rng.nextFloat() }
    override fun render(c: Ctx) {
        val sparkle = 0.7f + 0.3f * boost(c.a.high, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, t * 0.03f + g.y[r] * 0.2f, 0.06f)
        for (i in sx.indices) {
            var x = (sx[i] + t * 0.05f) % 1f; if (x < 0) x += 1f
            c.pal.rgb(sh[i], tmp)
            for (col in 0 until N) { var dx = abs(g.x[col] - x); dx = min(dx, 1f - dx) * g.aspect; if (dx > 0.08f) continue
                for (r in 0 until g.rows) { val dy = g.y[r] - sy[i]; val k = exp(-(dx * dx + dy * dy) / (2f * 0.028f * 0.028f)) * sparkle; if (k > 0.02f) out.add(col, r, (0.5f * tmp[0] + 0.5f) * k, (0.5f * tmp[1] + 0.5f) * k, (0.5f * tmp[2] + 0.5f) * k) } }
        }
    }
}

class Spiral(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val lvl = 0.5f + 0.5f * boost(c.a.level, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val v = g.y[r] * 3f + g.dist[col] * 2.4f - t * 0.6f * c.bpm / 120f
            pal(c, col, r, floor(v) * 0.23f, smoothstep(0.3f, 0.5f, 0.5f + 0.5f * sin(TAU * v)) * lvl)
        }
    }
}

class Glitch(g: Geometry) : Effect(g) {
    private val blocks = ArrayList<FloatArray>()
    override fun render(c: Ctx) {
        if (c.kick || (c.a.onset > 0.6f && rng.nextFloat() < 0.5f)) repeat(2) { val c0 = rng.nextInt(N); blocks += floatArrayOf(c0.toFloat(), min(N, c0 + 1 + rng.nextInt(4)).toFloat(), rng.nextFloat(), 0.05f + rng.nextFloat() * 0.3f, 0.25f, rng.nextFloat()) }
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, g.y[r] * 0.4f + t * 0.05f, 0.25f * (0.85f + 0.15f * (r % 2)))
        val it = blocks.iterator()
        while (it.hasNext()) { val b = it.next(); b[4] -= sdt; if (b[4] <= 0f) { it.remove(); continue }
            c.pal.rgb(b[5], tmp)
            for (col in b[0].toInt() until b[1].toInt()) for (r in 0 until g.rows) if (g.y[r] > b[2] && g.y[r] < b[2] + b[3]) out.set(col, r, tmp[0], tmp[1], tmp[2]) }
        while (blocks.size > 20) blocks.removeAt(0)
    }
}

/** Branching bolts on strong kicks and drops over dark clouds (single flashes, not a strobe). */
class Lightning(g: Geometry) : Effect(g) {
    private val bolt = Array(N) { FloatArray(g.rows) }; private var flash = 0f; private var cool = 0f; private var age = 1f
    override fun render(c: Ctx) {
        cool -= sdt; age += c.dt
        if ((c.drop || (c.kick && c.a.bass > 0.6f && rng.nextFloat() < 0.35f)) && cool <= 0f) {
            cool = 0.6f; var col = rng.nextInt(N)
            for (a in bolt) a.fill(0f)
            for (r in g.rows - 1 downTo 0) { bolt[col][r] = 1f; if (rng.nextFloat() < 0.08f) { col = (col + if (rng.nextBoolean()) 1 else -1).coerceIn(0, N - 1); bolt[col][r] = 1f } }
            flash = 0.3f; age = 0f
        }
        val up = smoothstep(0f, 0.06f, age + 0.01f)                 // it strikes within three pictures, not in one
        flash *= exp(-sdt * 12f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val clouds = fbm(g.x[col] * 4f * g.aspect + t * 0.05f, g.y[r] * 2f, t * 0.1f) * smoothstep(0.3f, 1f, g.y[r])
            pal(c, col, r, clouds * 0.5f, clouds * 0.25f)
            val b = bolt[col][r]; bolt[col][r] = b * exp(-sdt * 9f)
            out.add(col, r, up * (0.85f * b + 0.5f * flash), up * (0.9f * b + 0.55f * flash), up * (b + 0.7f * flash))
        }
    }
}

/** Stars streaming outward from the fireplace, faster with the energy of the music. */
class Starfield(g: Geometry) : Effect(g) {
    private val stars = Array(40) { floatArrayOf(rng.nextFloat(), rng.nextFloat(), 0.3f + rng.nextFloat(), if (rng.nextBoolean()) 1f else -1f) }   // d, y, speed, side
    override fun render(c: Ctx) {
        val sp = 0.25f + 1.2f * c.a.energy
        for (s in stars) {
            s[0] += s[2] * sp * sdt * (0.3f + s[0])
            if (s[0] > 1.1f) { s[0] = 0f; s[1] = rng.nextFloat(); s[3] = if (rng.nextBoolean()) 1f else -1f }
            for (col in 0 until N) { if (g.side[col].toFloat() != s[3]) continue
                val kx = gauss(g.dist[col] - s[0], 0.09f); if (kx < 0.05f) continue
                for (r in 0 until g.rows) pal(c, col, r, 0.6f + s[0] * 0.4f, kx * gauss(g.y[r] - s[1], g.yw(0.02f)) * (0.4f + 0.6f * s[0])) }
        }
    }
}

// =================================================================== scenes that need no music
class Candles(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        for (col in 0 until N) {
            val fl = 0.75f + 0.25f * noise3(col * 3.1f, t * 2.2f, 0.5f) - 0.12f * noise3(col * 7.7f, t * 6f, 2f)
            val h = 0.2f + 0.08f * noise3(col * 1.7f, t * 1.3f, 5f)
            for (r in 0 until g.rows) { val y = g.y[r]; val k = (smoothstep(h, 0f, y) * 0.8f + gauss(y - h * 0.6f, g.yw(0.05f)) * 0.5f) * fl; out.set(col, r, k, 0.52f * k, 0.12f * k) }
        }
    }
}

class Forest(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        for (col in 0 until N) for (r in 0 until g.rows) {
            val x = g.x[col] * g.aspect; val y = g.y[r]
            val leaves = fbm(x * 4f + t * 0.03f, y * 3f + t * 0.02f, t * 0.08f, 4)
            out.set(col, r, 0.08f + 0.2f * leaves, 0.3f + 0.5f * leaves, 0.06f + 0.1f * leaves)
            val dapple = smoothstep(0.62f, 0.78f, noise3(x * 6f - t * 0.1f, y * 5f, t * 0.2f)) * 0.6f
            out.add(col, r, 0.85f * dapple, 0.95f * dapple, 0.45f * dapple)
        }
    }
}

class Snow(g: Geometry) : Effect(g) {
    private val flakes = Array(26) { floatArrayOf(rng.nextInt(N).toFloat(), rng.nextFloat(), 0.05f + rng.nextFloat() * 0.07f, rng.nextFloat() * TAU) }
    override fun render(c: Ctx) {
        for (col in 0 until N) for (r in 0 until g.rows) { val k = 0.05f + 0.05f * (1f - g.y[r]); out.set(col, r, 0.25f * k, 0.5f * k, k) }
        for (f in flakes) {
            f[1] -= f[2] * sdt * (0.8f + 0.2f * sin(t + f[3]))
            if (f[1] < -0.03f) { f[1] = 1.03f; f[0] = rng.nextInt(N).toFloat() }
            val tw = 0.7f + 0.3f * sin(t * 2f + f[3])
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - f[1], g.yw(0.016f)) * tw; if (k > 0.02f) out.add(f[0].toInt(), r, 0.9f * k, 0.95f * k, k) }
        }
    }
}

class Christmas(g: Geometry) : Effect(g) {
    private val n = N * g.rows
    private val ph = FloatArray(n) { rng.nextFloat() }; private val rate = FloatArray(n) { 0.15f + rng.nextFloat() * 0.5f }; private val kind = IntArray(n) { rng.nextInt(10) }
    override fun render(c: Ctx) {
        for (col in 0 until N) for (r in 0 until g.rows) {
            val i = col * g.rows + r
            ph[i] += rate[i] * sdt; if (ph[i] >= 1f) { ph[i] -= 1f; kind[i] = rng.nextInt(10) }
            val s = sin(PI.toFloat() * ph[i]).pow(4)
            out.set(col, r, 0.1f, 0.035f, 0.01f)
            when (kind[i]) { 0, 1 -> out.add(col, r, s, 0.05f * s, 0.03f * s); 2, 3 -> out.add(col, r, 0.05f * s, 0.8f * s, 0.12f * s); 4 -> out.add(col, r, s, 0.72f * s, 0.2f * s) }
        }
    }
}

class StarryNight(g: Geometry) : Effect(g) {
    private val n = N * g.rows
    private val ph = FloatArray(n) { rng.nextFloat() }; private val rate = FloatArray(n) { 0.08f + rng.nextFloat() * 0.3f }; private val on = BooleanArray(n) { rng.nextFloat() < 0.14f }
    private var shootCol = -1; private var shootY = 0f
    override fun render(c: Ctx) {
        if (shootCol < 0 && rng.nextFloat() < sdt * 0.12f) { shootCol = rng.nextInt(N); shootY = 1.05f }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val i = col * g.rows + r
            ph[i] += rate[i] * sdt; if (ph[i] >= 1f) { ph[i] -= 1f; on[i] = rng.nextFloat() < 0.14f }
            val k = 0.04f + 0.05f * g.y[r]
            out.set(col, r, 0.1f * k, 0.25f * k, k)
            if (on[i]) { val s = sin(PI.toFloat() * ph[i]).pow(6) * 0.9f; out.add(col, r, s, s, 0.92f * s) }
        }
        if (shootCol >= 0) { shootY -= 1.4f * sdt; if (shootY < -0.2f) shootCol = -1 else for (r in 0 until g.rows) { val dy = g.y[r] - shootY; val k = if (dy >= 0f) exp(-dy / 0.12f) else gauss(dy, g.yw(0.015f)); if (k > 0.03f) out.add(shootCol, r, k, k, k) } }
    }
}

/** Slow sunrise loop: deep red at the bottom growing into warm daylight, then fading back. */
class Sunrise(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val p = 0.5f - 0.5f * cos(TAU * t / 180f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val k = smoothstep(p * 1.3f + 0.15f, p * 1.3f - 0.35f, y) * (0.25f + 0.75f * p)
            out.set(col, r, k, k * (0.25f + 0.55f * p), k * (0.03f + 0.35f * p * p))
        }
    }
}

class ColorCycle(g: Geometry, private val rainbow: Boolean = false) : Effect(g) {
    override fun render(c: Ctx) {
        for (col in 0 until N) for (r in 0 until g.rows) {
            val h = if (rainbow) g.y[r] * 0.8f + g.dist[col] * 0.2f - t * 0.03f else t * 0.012f + g.dist[col] * 0.06f + g.y[r] * 0.04f
            hsv(h, if (rainbow) 1f else 0.85f, if (rainbow) 0.85f else 0.75f, tmp)
            out.set(col, r, tmp[0], tmp[1], tmp[2])
        }
    }
}

class Romantic(g: Geometry) : Effect(g) {
    private val n = N * g.rows
    private val ph = FloatArray(n) { rng.nextFloat() }; private val on = BooleanArray(n) { rng.nextFloat() < 0.06f }
    override fun render(c: Ctx) {
        val pulse = 0.55f + 0.45f * (0.5f - 0.5f * cos(TAU * t / 7f))
        for (col in 0 until N) for (r in 0 until g.rows) {
            val i = col * g.rows + r
            ph[i] += 0.25f * sdt; if (ph[i] >= 1f) { ph[i] -= 1f; on[i] = rng.nextFloat() < 0.06f }
            val k = pulse * (0.35f + 0.45f * (1f - g.y[r])) * (0.85f + 0.15f * (1f - g.dist[col]))
            out.set(col, r, k, 0.1f * k, 0.28f * k)
            if (on[i]) { val s = sin(PI.toFloat() * ph[i]).pow(6) * 0.7f; out.add(col, r, s, 0.6f * s, 0.7f * s) }
        }
    }
}

object MoreEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("winamp_bars", "Winamp Classic", "winamp", "mono", setOf("groove", "peak")) { WinampBars(it) },
        EffectInfo("winamp_fire", "Winamp Fire", "winamp", "fire", setOf("groove", "peak")) { WinampFire(it) },
        EffectInfo("oscilloscope", "Osciloscop", "winamp", "techno", setOf("groove", "calm")) { Oscilloscope(it) },
        EffectInfo("milkdrop", "MilkDrop", "winamp", "neon", setOf("groove", "peak")) { MilkDrop(it) },
        EffectInfo("vu_meter", "VU-metru", "winamp", "mono", setOf("groove")) { WinampBars(it, vu = true) },
        EffectInfo("digital_rain", "Digital Rain", "music", "mono", setOf("calm", "groove")) { DigitalRainGreen(it) },
        EffectInfo("fireworks", "Artificii", "special", "festival", setOf("peak")) { Fireworks(it) },
        EffectInfo("lava", "Lava Lamp", "music", "lava", setOf("calm")) { LavaLamp(it) },
        EffectInfo("kaleidoscope", "Caleidoscop", "music", "candy", setOf("groove")) { Kaleidoscope(it) },
        EffectInfo("bounce", "Bile săltărețe", "music", "rainbow", setOf("groove")) { BounceBalls(it) },
        EffectInfo("theater_chase", "Theater Chase", "music", "house", setOf("groove", "build")) { TheaterChase(it) },
        EffectInfo("disco_ball", "Glob disco", "music", "candy", setOf("groove", "peak")) { DiscoBall(it) },
        EffectInfo("spiral", "Spirală", "music", "candy", setOf("groove", "build")) { Spiral(it) },
        EffectInfo("glitch", "Glitch", "music", "techno", setOf("peak")) { Glitch(it) },
        EffectInfo("lightning", "Fulgere", "music", "ice", setOf("peak")) { Lightning(it) },
        EffectInfo("starfield", "Stele în zbor", "special", "ice", setOf("groove", "peak")) { Starfield(it) },
        EffectInfo("candles", "Lumânări", "ambient", "warm") { Candles(it) },
        EffectInfo("forest", "Pădure", "ambient", "mono") { Forest(it) },
        EffectInfo("snow", "Ninsoare", "ambient", "ice") { Snow(it) },
        EffectInfo("christmas", "Crăciun", "ambient", "mono") { Christmas(it) },
        EffectInfo("starry_night", "Cer înstelat", "ambient", "mono") { StarryNight(it) },
        EffectInfo("sunrise", "Răsărit", "ambient", "warm") { Sunrise(it) },
        EffectInfo("color_cycle", "Culori lente", "ambient", "mono") { ColorCycle(it) },
        EffectInfo("rainbow_slow", "Curcubeu lent", "ambient", "rainbow") { ColorCycle(it, rainbow = true) },
        EffectInfo("romantic", "Romantic", "ambient", "mono") { Romantic(it) },
    )
}

/** Digital rain in the classic green, independent of the palette. */
class DigitalRainGreen(g: Geometry) : Effect(g) {
    private val inner = DigitalRain(g)
    private val green = Palette("matrix", "Matrix", intArrayOf(0x000000, 0x003b00, 0x00aa22, 0x66ff66, 0xe0ffe0), false)
    override fun render(c: Ctx) {
        val keep = c.pal
        c.pal = green
        out.copyFrom(inner.frame(c))
        c.pal = keep
    }
}

/** A scene that runs without music: an effect with its palette, speed, inner tempo and head movement. */
class ScenePreset(val id: String, val emoji: String, val name: String, val effect: String, val palette: String = "auto",
                  val speed: Float = 1f, val bpm: Float = 70f, val program: MhProgram = MhProgram.FAN, val calm: Boolean = true,
                  val choreo: Choreo = Choreo.NONE,          // a figure the wall and the heads share in this scene
                  val slow: Boolean = false)                 // one of the quiet evenings of the first page (see [SlowMood])

object Scenes {
    private val CARP: List<ScenePreset> = listOf(
        ScenePreset("carp_canopy", "🌲", "Forest Canopy", "carp_canopy", choreo = Choreo.AMBIENT),
        ScenePreset("carp_mist", "🌫\uFE0F", "Carpathian Mist", "carp_mist", choreo = Choreo.AMBIENT),
        ScenePreset("carp_embers", "🔥", "Living Embers", "carp_embers", choreo = Choreo.AMBIENT),
        ScenePreset("carp_rain", "🌧\uFE0F", "Rainy Evening", "carp_rain", choreo = Choreo.SILENT),
        ScenePreset("carp_night", "🌌", "Carpathian Night", "carp_night", choreo = Choreo.AMBIENT),
        ScenePreset("carp_sunrise", "🌄", "Mountain Sunrise", "carp_sunrise", choreo = Choreo.AMBIENT),
        ScenePreset("carp_snow", "❄\uFE0F", "Snowfall at GeoVila", "carp_snow", choreo = Choreo.SILENT),
        ScenePreset("carp_lake", "🏔\uFE0F", "Alpine Lake", "carp_lake", choreo = Choreo.INFINITY),
        ScenePreset("carp_fireflies", "✨", "Fireflies", "carp_fireflies", choreo = Choreo.AMBIENT),
        ScenePreset("carp_clouds", "☁\uFE0F", "Cloud Journey", "carp_clouds", choreo = Choreo.INFINITY),
    )
    val ALL: List<ScenePreset> = CARP + listOf(
        ScenePreset("fireplace", "🔥", "Șemineu", "amb_fireplace"),
        ScenePreset("candles", "🕯\uFE0F", "Lumânări", "candles", program = MhProgram.HOME),
        ScenePreset("golden", "🌅", "Golden Hour", "golden_hour"),
        ScenePreset("sunset", "🌇", "Apus", "sunset"),
        ScenePreset("sunrise", "🌄", "Răsărit", "sunrise"),
        ScenePreset("sun_aura", "☀\uFE0F", "Soare cu aură", "sun_aura"),
        ScenePreset("aurora", "🌌", "Aurora", "northern_lights", program = MhProgram.SYM_SWEEP),
        ScenePreset("ocean", "🌊", "Ocean", "ocean", program = MhProgram.SYM_SWEEP),
        ScenePreset("forest", "🌲", "Pădure", "forest"),
        ScenePreset("stars", "✨", "Cer înstelat", "starry_night"),
        ScenePreset("snow", "❄\uFE0F", "Ninsoare", "snow"),
        ScenePreset("christmas", "🎄", "Crăciun", "christmas"),
        ScenePreset("romantic", "💗", "Romantic", "romantic"),
        ScenePreset("tears", "💧", "Lacrimi", "amb_tears"),
        ScenePreset("relax", "🧘", "Relax", "relax"),
        ScenePreset("colors", "🎨", "Culori lente", "color_cycle"),
        ScenePreset("rainbow", "🌈", "Curcubeu", "rainbow_slow"),
        ScenePreset("lava", "🔴", "Lava Lamp", "lava", bpm = 60f),
        ScenePreset("plasma", "🔮", "Plasma", "plasma", "chill", speed = 0.5f, bpm = 60f),
        ScenePreset("waves", "🌀", "Valuri", "dual_waves", "ocean", speed = 0.5f, bpm = 60f, program = MhProgram.SYM_SWEEP),
        ScenePreset("heart", "💓", "Puls", "heartbeat", "lava", bpm = 62f, program = MhProgram.NOD),
        ScenePreset("flames", "🌋", "Flăcări", "digital_flames", "fire", bpm = 80f),
        ScenePreset("disco", "💃", "Disco", "disco_ball", "candy", bpm = 112f, program = MhProgram.CIRCLE, calm = false),
        ScenePreset("comets", "☄\uFE0F", "Comete", "comet_chase", "neon", bpm = 100f, program = MhProgram.EIGHT, calm = false),
        ScenePreset("kaleido", "💠", "Caleidoscop", "kaleidoscope", "candy", speed = 0.6f, bpm = 90f, program = MhProgram.CIRCLE, calm = false),
        ScenePreset("embers", "🪵", "Jar din șemineu", "embers", bpm = 70f),
        ScenePreset("fireflies", "💫", "Licurici", "fireflies"),
        ScenePreset("blizzard", "🌨\uFE0F", "Viscol la Moieciu", "blizzard", program = MhProgram.SYM_SWEEP),
        ScenePreset("dna", "🧬", "ADN", "dna", "aurora", speed = 0.7f, bpm = 80f, program = MhProgram.SYM_SWEEP),
        ScenePreset("new_year", "🎆", "Revelion", "new_year", "festival", bpm = 120f, program = MhProgram.CIRCLE, calm = false),
        ScenePreset("tricolor", "🇷🇴", "Tricolor", "tricolor", bpm = 60f),
        ScenePreset("halloween", "🎃", "Halloween", "halloween"),
        ScenePreset("easter", "🐣", "Paște", "easter"),
        ScenePreset("white_xmas", "⛄", "White X-mas", "white_xmas", "ice", bpm = 96f, program = MhProgram.SYM_SWEEP, calm = false),
        ScenePreset("numbers", "🔢", "Numere", "numbers", "festival", bpm = 110f, program = MhProgram.FAN, calm = false),
        ScenePreset("rainbow_bars", "🌈", "Curcubeu pe frecvențe", "rainbow_bars", "rainbow", bpm = 120f, program = MhProgram.SYM_SWEEP, calm = false),
        ScenePreset("club_flash", "⚡", "Flash de club", "club_flash", "club", bpm = 126f, program = MhProgram.FAN, calm = false),
        ScenePreset("stage_beams", "🔦", "Proiectoare de scenă", "stage_beams", "club", bpm = 124f, program = MhProgram.FAN, calm = false),
        ScenePreset("music_bars", "📊", "Bare pe muzică", "music_bars", "rainbow", bpm = 120f, program = MhProgram.SYM_SWEEP, calm = false),
        ScenePreset("voice_wave", "🎤", "Voice Wave", "voice_wave", "rainbow", bpm = 100f, program = MhProgram.FAN, calm = false),
        ScenePreset("color_organ", "🎹", "Orgă de lumini", "color_organ", "rainbow", bpm = 120f, program = MhProgram.FAN, calm = false),
    )
    /** The Carpathian Collection, on its own row. */
    val CARPATHIAN: List<ScenePreset> = CARP
    fun byId(id: String): ScenePreset? = ALL.firstOrNull { it.id == id } ?: SlowMood.byScene(id)
    /** Scenes the automatic Lounge rotation walks through. */
    val rotation: List<ScenePreset> get() = ALL.filter { it.calm && it.id !in setOf("christmas", "snow", "carp_snow", "candles", "blizzard", "new_year", "tricolor", "halloween", "easter") }
}

/**
 * Inner tempo for shows without music: produces the same features the microphone analysis would,
 * from a steady beat with a phrase structure (calm → groove → build → drop → peak).
 */
class VirtualAudio {
    private var t = 0f; private var phase = 0f; private var beats = 0; private var kicks = 0; private var drops = 0
    private val bands = FloatArray(NUM_BANDS); private val wf = FloatArray(64)

    fun step(dt: Float, bpm: Float, calm: Boolean): AudioFeatures {
        t += dt
        phase += dt * bpm / 60f
        while (phase >= 1f) { phase -= 1f; beats++; kicks++; if (!calm && beats % 64 == 0) drops++ }
        val env = exp(-phase * 5f)
        val pos = beats % 64
        val energy: Float; var buildup = 0f; var breakdown = false
        when {
            calm -> energy = 0.3f
            pos < 32 -> energy = 0.7f                       // after the drop: peak
            pos < 48 -> energy = 0.45f                      // groove
            pos < 56 -> { energy = 0.16f; breakdown = true }
            else -> { energy = 0.3f; buildup = (pos - 56 + phase) / 8f }
        }
        for (i in 0 until NUM_BANDS) {
            val x = i / (NUM_BANDS - 1f)
            bands[i] = ((0.75f * exp(-x * 2.2f) * (0.45f + 0.55f * env) + 0.3f * abs(sin(x * 9f + t * 2.3f)) * (0.5f + 0.5f * sin(t * 0.7f + i))) * (0.5f + energy)).coerceIn(0f, 1f)
        }
        for (i in wf.indices) wf[i] = sin(i * 0.35f + t * 5f) * (0.3f + 0.5f * env) * sin(i * 0.05f + t)
        val hat = if ((phase * 2f) % 1f < 0.25f) 1f else 0.3f
        return AudioFeatures(
            t = t, level = (0.3f + 0.5f * env) * (0.6f + energy), bass = (0.25f + 0.7f * env) * (0.5f + energy).coerceAtMost(1f), sub = env,
            mid = 0.45f + 0.2f * sin(t * 0.9f), high = (0.25f + 0.4f * hat) * (0.5f + energy), bands = bands.copyOf(), peaks = bands.copyOf(),
            waveform = wf.copyOf(), onset = env, bpm = bpm, bpmConfidence = 1f, beatPhase = phase, beatCount = beats, kickCount = kicks,
            dropCount = drops, energy = energy, energyLong = 0.42f, buildup = buildup, breakdown = breakdown, silent = false,
            snareCount = (beats + 1) / 2, hatCount = beats + (if (phase >= 0.5f) 1 else 0), note = intArrayOf(0, 7, 9, 5)[beats / 4 % 4], noteHeight = floatArrayOf(0.4f, 0.6f, 0.5f, 0.75f)[beats % 4], noteSure = 0.6f,
        )
    }
}
