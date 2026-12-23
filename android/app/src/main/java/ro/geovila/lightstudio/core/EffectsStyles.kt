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

/** Fluorescent paint: lime, hot pink, cyan, yellow, orange, purple. */
private val FLUO = arrayOf(
    floatArrayOf(0.22f, 1f, 0.08f), floatArrayOf(1f, 0.06f, 0.94f), floatArrayOf(0f, 0.94f, 1f),
    floatArrayOf(1f, 0.94f, 0.12f), floatArrayOf(1f, 0.37f, 0.12f), floatArrayOf(0.74f, 0.07f, 1f),
)
private val GOLD = floatArrayOf(1f, 0.72f, 0.22f)
private val WHITE = floatArrayOf(1f, 0.95f, 0.88f)

/** The halo of a glowing thing: a blurred copy of the picture laid over it, along each profile and a little onto its neighbours. */
private class Bloom(g: Geometry) {
    private val rows = g.rows
    private val a = FloatArray(N * rows * 3); private val b = FloatArray(N * rows * 3)
    private val rad = max(1, (rows * 0.09f).toInt())

    private fun blur(src: FloatArray, dst: FloatArray) {
        val norm = 1f / (2 * rad + 1)
        for (col in 0 until N) for (ch in 0..2) {
            val base = col * rows * 3 + ch
            var sum = 0f
            for (r in -rad..rad) if (r in 0 until rows) sum += src[base + r * 3]
            for (r in 0 until rows) {
                dst[base + r * 3] = sum * norm
                val add = r + rad + 1; val del = r - rad
                if (add < rows) sum += src[base + add * 3]
                if (del >= 0) sum -= src[base + del * 3]
            }
        }
    }

    fun apply(f: Frame, g: Geometry, k: Float, side: Float = 0.3f) {
        blur(f.d, a); blur(a, b)
        val step = rows * 3
        for (col in 0 until N) {
            val left = col > 0 && g.side[col - 1] == g.side[col]; val right = col < N - 1 && g.side[col + 1] == g.side[col]
            for (i in col * step until (col + 1) * step) {
                var v = b[i]
                if (left) v += side * b[i - step]
                if (right) v += side * b[i + step]
                f.d[i] += k * v
            }
        }
    }
}

// ============================================================================ birthday

/** A two-layer cake on each panel with a candle on every profile; the flames dance to the music, a drop blows them out and they light again one by one. */
class BirthdayCake(g: Geometry) : Effect(g) {
    private val top = FloatArray(N) { 0.62f + 0.1f * ((it * 7) % 5) / 4f }
    private val drip = FloatArray(N) { 0.04f + 0.08f * ((it * 5) % 4) / 3f }
    private val lit = FloatArray(N) { 1f }
    private var blown = 9f; private var jump = 0f; private var beats = 0; private var lvl = 0f
    override fun render(c: Ctx) {
        if (c.beat) beats++
        if (c.kick) jump = 1f
        jump *= exp(-c.dt * 5f)
        lvl += (c.a.level - lvl) * min(1f, c.dt * 5f)
        if (c.drop) { blown = 0f; lit.fill(0f) }
        blown += c.dt
        for (col in 0 until N) {
            if (blown > 0.8f + 0.25f * g.inner[col]) lit[col] = min(1f, lit[col] + c.dt * 4f)
            c.pal.rgb(wrap(g.inner[col] * 0.17f + 0.05f), tmp)
            val flick = 0.72f + 0.28f * noise3(col * 3.1f, t * 9f, 0f)
            val fy = top[col] + 0.05f; val fw = 0.03f * (1f + 0.6f * jump + 0.5f * lvl)
            for (r in 0 until g.rows) {
                val y = g.y[r]; val o = out.idx(col, r)
                when {
                    y < 0.19f -> out.set(col, r, 0.36f, 0.11f, 0.19f)                               // raspberry sponge
                    y < 0.225f -> out.set(col, r, 0.45f, 0.4f, 0.32f)                               // cream
                    y < 0.4f - drip[col] -> out.set(col, r, 0.3f, 0.17f, 0.05f)                     // caramel sponge
                    y < 0.45f -> out.set(col, r, 0.52f, 0.47f, 0.4f)                                // icing running down the side
                    y < top[col] -> { val s = 0.22f + 0.14f * sin(y * 70f + col); out.set(col, r, tmp[0] * s, tmp[1] * s, tmp[2] * s) }
                }
                if (y < 0.4f && noise3(col * 5.3f, r * 3.7f, 1f) > 0.7f) {                          // sugar sprinkles, twinkling in turns
                    val sc = FLUO[(col + r) % FLUO.size]; val k = if ((col + r + beats) % 2 == 0) 0.7f else 0.15f
                    out.d[o] += sc[0] * k; out.d[o + 1] += sc[1] * k; out.d[o + 2] += sc[2] * k
                }
                val f = gauss(y - fy, fw) * flick * lit[col]
                if (f > 0.01f) out.add(col, r, f, f * 0.62f, f * 0.16f)
                val core = gauss(y - fy + 0.01f, fw * 0.45f) * lit[col] * 0.45f
                val ember = gauss(y - top[col] - 0.01f, 0.012f) * (1f - lit[col]) * 0.5f
                out.add(col, r, core + ember, core * 0.9f + ember * 0.1f, core * 0.6f)
            }
        }
    }
}

/** Balloons float up through the room, bobbing on the beat; now and then one pops into sparkles, and a drop pops them all. */
class Balloons(g: Geometry) : Effect(g) {
    private class B(val col: Int, var y: Float, val v: Float, val hue: Float, val size: Float)
    private val bs = ArrayList<B>(); private val sparks = ArrayList<FloatArray>()      // column, y, speed, life, hue
    private var next = 0f
    private fun pop(b: B) {
        repeat(9) {
            val col = (b.col + rng.nextInt(3) - 1).coerceIn(0, N - 1)
            sparks += floatArrayOf((if (g.side[col] == g.side[b.col]) col else b.col).toFloat(), b.y, (rng.nextFloat() - 0.4f) * 0.9f, 1f, b.hue)
        }
    }
    override fun render(c: Ctx) {
        next -= sdt
        if (bs.size < 12 && (next <= 0f || (c.beat && rng.nextFloat() < 0.6f))) {
            bs += B(rng.nextInt(N), -0.25f, 0.1f + rng.nextFloat() * 0.12f, rng.nextFloat(), 0.13f + rng.nextFloat() * 0.05f)
            next = 0.5f + 0.7f * rng.nextFloat()
        }
        if (c.drop) { for (b in bs) if (b.y in 0f..1f) pop(b); bs.removeAll { it.y in 0f..1f } }
        else if (c.kick && c.a.energy > 0.6f && rng.nextFloat() < 0.25f) bs.filter { it.y in 0.35f..0.95f }.maxByOrNull { it.y }?.let { pop(it); bs.remove(it) }
        val bob = 0.014f * exp(-c.a.beatPhase * 3f)
        val it = bs.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.y += b.v * sdt * (1f + 0.6f * c.a.level)
            if (b.y > 1.4f) { it.remove(); continue }
            val cy = b.y + bob
            c.pal.rgb(b.hue, tmp)
            for (dc in -1..1) {
                val col = b.col + dc
                if (col !in 0 until N || g.side[col] != g.side[b.col]) continue
                val w = if (dc == 0) 1f else 0.5f; val sz = if (dc == 0) b.size else b.size * 0.72f
                for (r in 0 until g.rows) {
                    val y = g.y[r]; val d = (y - cy) / sz
                    if (abs(d) < 1f) {
                        out.addRgb(col, r, tmp, sqrt(1f - d * d) * w * 0.85f)
                        if (dc == 0) { val hl = gauss(d - 0.35f, 0.25f) * 0.25f; out.add(col, r, hl, hl, hl) }
                    } else if (dc == 0 && y < cy - sz && y > cy - sz - 0.14f) out.add(col, r, 0.1f, 0.1f, 0.09f)        // the string
                }
            }
        }
        val si = sparks.iterator()
        while (si.hasNext()) {
            val s = si.next()
            s[1] += s[2] * sdt; s[2] -= 1.4f * sdt; s[3] -= sdt * 1.6f
            if (s[3] <= 0f) { si.remove(); continue }
            c.pal.rgb(s[4], tmp)
            for (r in 0 until g.rows) { val v = gauss(g.y[r] - s[1], g.yw(0.016f)) * s[3]; if (v > 0.03f) { out.addRgb(s[0].toInt(), r, tmp, v); out.add(s[0].toInt(), r, v * 0.4f, v * 0.4f, v * 0.4f) } }
        }
        while (sparks.size > 120) sparks.removeAt(0)
    }
}

/** Cake sparklers: four fountains of golden sparks that spit harder with the music and burst on every kick. */
class Sparklers(g: Geometry) : Effect(g) {
    private val ps = ArrayList<FloatArray>()      // column, y, speed, life
    private var burst = 0f
    private val sources = (0 until N).filter { g.inner[it] == 1 || g.inner[it] == 4 }
    override fun render(c: Ctx) {
        if (c.kick) burst = 1f
        burst *= exp(-c.dt * 4f)
        val want = sdt * 60f * (0.5f + 2.2f * boost(c.a.level, c.intensity) + 3f * burst)
        val n = want.toInt() + (if (rng.nextFloat() < want - want.toInt()) 1 else 0)
        repeat(n) {
            val src = sources[rng.nextInt(sources.size)]
            val col = (src + rng.nextInt(5) - 2).coerceIn(0, N - 1).let { if (g.side[it] == g.side[src]) it else src }
            ps += floatArrayOf(col.toFloat(), 0.06f, (0.7f + rng.nextFloat() * 1.3f) * (0.75f + 0.35f * burst), 1f)
        }
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, 0.1f + g.dist[col] * 0.2f, 0.04f)
        for (src in sources) for (r in 0 until g.rows) { val v = gauss(g.y[r] - 0.04f, 0.04f) * (0.6f + 0.4f * burst); out.add(src, r, v, v * 0.85f, v * 0.55f) }
        val it = ps.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p[1] += p[2] * sdt; p[2] -= 1.6f * sdt; p[3] -= sdt * (0.8f + rng.nextFloat() * 0.5f)
            if (p[3] <= 0f || p[1] < 0f) { it.remove(); continue }
            val fl = 0.5f + 0.5f * rng.nextFloat()
            for (r in 0 until g.rows) {
                val v = gauss(g.y[r] - p[1], g.yw(0.018f)) * min(1f, p[3] * 1.4f) * fl
                if (v > 0.03f) { out.addRgb(p[0].toInt(), r, GOLD, v); if (p[3] > 0.6f) out.addRgb(p[0].toInt(), r, WHITE, v * 0.6f) }
            }
        }
        while (ps.size > 320) ps.removeAt(0)
    }
}

/** Paper streamers unroll from the ceiling on the beat, twist for a few seconds and drop. */
class Streamers(g: Geometry) : Effect(g) {
    private class S(val col: Int, val len: Float, val hue: Float, var p: Float = 0f, var age: Float = 0f, var fall: Float = 0f)
    private val ss = ArrayList<S>(); private var next = 0f
    override fun render(c: Ctx) {
        next -= sdt
        if (ss.size < 8 && (c.beat || next <= 0f)) {
            val free = (0 until N).filter { col -> ss.none { it.col == col } }
            if (free.isNotEmpty()) ss += S(free[rng.nextInt(free.size)], 0.5f + rng.nextFloat() * 0.45f, rng.nextFloat())
            next = 1.2f
        }
        val env = 0.6f + 0.4f * exp(-c.a.beatPhase * 3f)
        val it = ss.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.age += sdt; s.p = min(1f, s.p + sdt * 2.2f)
            if (s.age > 3.5f) s.fall += sdt * 1.2f
            if (s.fall > 1.5f) { it.remove(); continue }
            c.pal.rgb(s.hue, tmp)
            val topY = 1f - s.fall; val bottom = topY - s.len * s.p
            for (r in 0 until g.rows) {
                val y = g.y[r]
                if (y > topY || y < bottom) continue
                val u = (topY - y) / s.len
                val curl = 0.5f + 0.5f * sin(u * 26f - t * 6f + s.hue * 9f)
                out.addRgb(s.col, r, tmp, (0.25f + 0.75f * curl) * env)
                val tip = gauss(y - bottom, g.yw(0.02f)) * 0.5f
                out.add(s.col, r, tip, tip, tip)
            }
        }
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, 0.6f, 0.03f)
    }
}

// ============================================================================ glow

/** Neon tubes: every profile is a tube that strikes, hums and goes out in changing patterns; a kick makes one of them flicker. */
class NeonTubes(g: Geometry) : Effect(g) {
    private val lv = FloatArray(N); private val buzz = FloatArray(N)
    private var beats = 0; private var hue = 0f
    private val bloom = Bloom(g)
    override fun render(c: Ctx) {
        if (c.beat) { beats++; if (beats % 16 == 0) hue = wrap(hue + 0.13f) }
        if (c.kick) buzz[rng.nextInt(N)] = 0.25f
        val pat = (beats / 16) % 4
        val env = 0.55f + 0.45f * exp(-c.a.beatPhase * 2.5f)
        for (col in 0 until N) {
            val i = g.inner[col]
            val target = when (pat) {
                0 -> if (i % 2 == beats % 2) 1f else 0.07f
                1 -> if (i / 2 == beats % 3) 1f else 0.07f
                2 -> env
                else -> if ((i < 3) == (beats % 2 == 0)) 1f else 0.07f
            }
            lv[col] += (target - lv[col]) * min(1f, sdt * (if (target > lv[col]) 18f else 9f))
            var l = lv[col]
            if (buzz[col] > 0f) { buzz[col] -= c.dt; l *= 0.3f + 0.7f * rng.nextFloat() }
            c.pal.rgb(wrap(hue + i * 0.14f), tmp)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val k = smoothstep(0.03f, 0.07f, y) * smoothstep(0.97f, 0.93f, y) * l
                val w = 0.22f * k * l
                out.set(col, r, tmp[0] * k + w, tmp[1] * k + w, tmp[2] * k + w)
            }
        }
        bloom.apply(out, g, 0.35f)
    }
}

/** Big soft spheres of light drift over the wall and through each other, swelling with the bass. */
class GlowOrbs(g: Geometry) : Effect(g) {
    private var bass = 0f
    override fun render(c: Ctx) {
        bass += (c.a.bass - bass) * min(1f, c.dt * (if (c.a.bass > bass) 10f else 3f))
        for (k in 0 until 5) {
            val ph = k * 1.7f
            val ox = 0.5f + 0.48f * sin(t * (0.21f + 0.05f * k) + ph)
            val oy = 0.5f + 0.4f * sin(t * (0.33f + 0.04f * k) + ph * 1.3f)
            val rad = 0.16f + 0.05f * (k % 3) + 0.14f * bass
            c.pal.rgb(wrap(k * 0.2f + t * 0.01f), tmp)
            for (col in 0 until N) {
                val dx = (g.x[col] - ox) * g.aspect
                if (abs(dx) > rad * 3f) continue
                for (r in 0 until g.rows) {
                    val dy = g.y[r] - oy; val d2 = dx * dx + dy * dy
                    val v = exp(-d2 / (2f * rad * rad)) * 0.75f
                    if (v < 0.01f) continue
                    out.addRgb(col, r, tmp, v)
                    val core = exp(-d2 / (0.18f * rad * rad)) * 0.25f
                    out.add(col, r, core, core, core)
                }
            }
        }
    }
}

/** Glow sticks in six fluorescent colours, waved up and down to the beat: together, as a wave, then against each other. */
class GlowSticks(g: Geometry) : Effect(g) {
    private var ph = 0f; private var beats = 0; private var pulse = 0f
    private val bloom = Bloom(g)
    override fun render(c: Ctx) {
        ph += sdt * c.bpm / 120f * PIf
        if (c.beat) beats++
        if (c.kick) pulse = 1f
        pulse *= exp(-c.dt * 5f)
        val mode = (beats / 16) % 3
        for (col in 0 until N) {
            val i = g.inner[col]
            val off = when (mode) { 0 -> 0f; 1 -> i * 0.6f; else -> if (i % 2 == 0) 0f else PIf }
            val cy = 0.5f + 0.3f * sin(ph + off)
            val colr = FLUO[i % FLUO.size]
            for (r in 0 until g.rows) {
                val d = abs(g.y[r] - cy)
                val k = smoothstep(0.17f, 0.13f, d) * (0.7f + 0.3f * pulse)
                if (k <= 0f) continue
                out.addRgb(col, r, colr, k)
                val w = smoothstep(0.1f, 0.06f, d) * 0.2f
                out.add(col, r, w, w, w)
            }
        }
        bloom.apply(out, g, 0.4f, side = 0.2f)
    }
}

/** A room under black light: violet darkness, and every beat throws a splash of fluorescent paint that glows, runs down and fades. */
class BlackLight(g: Geometry) : Effect(g) {
    private class Sp(val col: Int, val y: Float, val c: Int, val size: Float, var age: Float = 0f, var drip: Float = 0f)
    private val sp = ArrayList<Sp>(); private var cool = 0f
    private val bloom = Bloom(g)
    override fun render(c: Ctx) {
        cool -= c.dt
        if ((c.beat || c.kick) && cool <= 0f) {
            cool = 0.12f
            repeat(if (c.a.energy > 0.55f) 2 else 1) { sp += Sp(rng.nextInt(N), 0.2f + rng.nextFloat() * 0.75f, rng.nextInt(FLUO.size), 0.04f + rng.nextFloat() * 0.05f) }
        }
        val uv = 0.5f + 0.5f * exp(-c.a.beatPhase * 2f)
        for (col in 0 until N) for (r in 0 until g.rows) out.set(col, r, 0.1f * uv, 0f, 0.3f * uv)
        val it = sp.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.age += sdt; s.drip = min(0.3f, s.drip + sdt * 0.12f)
            val life = 1f - s.age / 4f
            if (life <= 0f) { it.remove(); continue }
            val k0 = life * (1f + 0.8f * exp(-s.age * 8f))
            for (dc in -1..1) {
                val col = s.col + dc
                if (col !in 0 until N || g.side[col] != g.side[s.col]) continue
                for (r in 0 until g.rows) {
                    val y = g.y[r]
                    var k = gauss(y - s.y, if (dc == 0) s.size else s.size * 0.5f) * (if (dc == 0) 1f else 0.35f)
                    if (dc == 0 && y < s.y && y > s.y - s.drip) k = max(k, 0.45f * (1f - (s.y - y) / s.drip))
                    if (k > 0.02f) out.addRgb(col, r, FLUO[s.c], k * k0)
                }
            }
        }
        while (sp.size > 28) sp.removeAt(0)
        bloom.apply(out, g, 0.3f)
    }
}

// ============================================================================ retro '80

/** The sun of an eighties record sleeve sets behind the fireplace, striped and pulsing with the bass, over a neon grid that runs towards the room. */
class SynthSun(g: Geometry) : Effect(g) {
    private var bass = 0f; private var scroll = 0f
    private val bloom = Bloom(g)
    override fun render(c: Ctx) {
        bass += (c.a.bass - bass) * min(1f, c.dt * (if (c.a.bass > bass) 10f else 3f))
        scroll += sdt * c.bpm / 120f * 0.25f
        val hz = 0.3f; val ry = 0.5f + 0.1f * bass; val rx = 1.25f + 0.2f * bass
        for (col in 0 until N) {
            val dx = (g.x[col] - 0.5f) * g.aspect
            for (r in 0 until g.rows) {
                val y = g.y[r]
                if (y < hz) {
                    val z = (hz - y) / hz
                    val u = 0.9f / (z + 0.12f) + scroll * 3f
                    val line = if (u - floor(u) < 0.28f) 1f else 0f
                    out.set(col, r, 0.07f + 0.93f * line * (0.4f + 0.6f * z), 0.06f * line + 0.02f, 0.14f + 0.66f * line * (0.4f + 0.6f * z))
                    continue
                }
                val v = (y - hz) / ry
                val e = (dx / rx) * (dx / rx) + v * v
                if (e < 1f) {
                    val band = (y - hz) * 9f + scroll * 2f
                    val dark = v < 0.62f && band - floor(band) < 0.4f * (1f - v)
                    val k = if (dark) 0.06f else 0.55f + 0.35f * bass
                    out.set(col, r, k, k * (0.16f + 0.7f * v), k * (0.46f - 0.3f * v).coerceAtLeast(0.08f))
                } else {
                    val sky = 1f - 0.5f * y
                    out.set(col, r, 0.1f * sky, 0f, 0.22f * sky)
                    val h = noise3(col * 7.3f, r * 5.1f, 2f)
                    if (h > 0.76f) { val s = (h - 0.76f) / 0.24f * (0.5f + 0.5f * sin(t * 3f + col * 2.1f + r * 1.3f)) * (0.3f + 0.9f * c.a.high); out.add(col, r, s, s, s) }
                }
                val hl = gauss(y - hz, 0.014f) * 0.5f
                out.add(col, r, hl * 0.2f, hl, hl)
            }
        }
        bloom.apply(out, g, 0.25f)
    }
}

/** The music drawn as one glowing neon line over a horizon, with its reflection shimmering underneath. */
class NeonSkyline(g: Geometry) : Effect(g) {
    private val lv = FloatArray(N); private val cur = FloatArray(N)
    private val bloom = Bloom(g)
    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        val hz = 0.4f
        for (col in 0 until N) {
            lv[col] = if (cur[col] > lv[col]) cur[col] else lv[col] * 0.85f + cur[col] * 0.15f
            val h = hz + 0.04f + 0.5f * lv[col]
            val refl = hz - (h - hz) * 0.6f
            c.pal.rgb(g.dist[col] * 0.5f + t * 0.03f, tmp)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val line = gauss(y - h, g.yw(0.028f))
                val fill = if (y > hz && y < h) 0.14f * (y - hz) / (h - hz) else 0f
                val mirror = if (y < hz) (gauss(y - refl, g.yw(0.03f)) * 0.4f + (if (y > refl) 0.06f else 0f)) * (0.6f + 0.4f * sin(y * 50f + t * 5f + col)) else 0f
                val k = line + fill + mirror
                val w = line * 0.3f + gauss(y - hz, 0.012f) * 0.15f
                out.set(col, r, tmp[0] * k + w, tmp[1] * k + w, tmp[2] * k + w)
            }
        }
        bloom.apply(out, g, 0.45f)
    }
}

// ============================================================================ galaxy

/** Two clouds of coloured gas drift through each other; they brighten with the music and the stars twinkle on the high notes. */
class Nebula(g: Geometry) : Effect(g) {
    private var e = 0f
    override fun render(c: Ctx) {
        e += (c.a.energy - e) * min(1f, c.dt * 1.5f)
        for (col in 0 until N) {
            val x = g.x[col] * g.aspect * 0.6f
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val n1 = fbm(x + t * 0.03f, y * 1.4f - t * 0.02f, t * 0.03f)
                val n2 = fbm(x * 1.7f - t * 0.02f + 7f, y * 2f + 3f, t * 0.04f + 5f)
                pal(c, col, r, 0.15f + n1 * 0.5f, smoothstep(0.38f, 0.75f, n1) * (0.35f + 0.5f * e))
                pal(c, col, r, 0.65f + n2 * 0.3f, smoothstep(0.45f, 0.8f, n2) * (0.3f + 0.4f * e))
                val h = noise3(col * 7.3f, r * 5.1f, 0f)
                if (h > 0.72f) { val s = (h - 0.72f) / 0.28f * (0.5f + 0.5f * sin(t * 3f + col * 2.1f + r * 1.3f)) * (0.35f + 0.9f * c.a.high); out.add(col, r, s, s, s * 0.95f) }
            }
        }
    }
}

/** Four planets circle the fireplace, each on its own orbit and at its own pace, trailing light; the fireplace is their sun. */
class Orbits(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows); private var th = 0f; private var pulse = 0f; private var lvl = 0f
    override fun render(c: Ctx) {
        th += sdt * c.bpm / 120f
        if (c.kick) pulse = 1f
        pulse *= exp(-c.dt * 5f)
        lvl += (c.a.level - lvl) * min(1f, c.dt * 4f)
        val decay = exp(-sdt * 2.2f)
        for (i in buf.d.indices) buf.d[i] *= decay
        for (k in 0 until 4) {
            val a = th * (1.1f - 0.2f * k) * (if (k % 2 == 0) 1f else -1f) + k * 1.6f
            val px = 0.5f + (0.2f + 0.09f * k) * cos(a); val py = 0.5f + (0.16f + 0.08f * k) * sin(a)
            val rad = 0.13f + 0.03f * (k % 2) + 0.04f * pulse
            c.pal.rgb(wrap(k * 0.23f), tmp)
            for (col in 0 until N) {
                val dx = (g.x[col] - px) * g.aspect
                if (abs(dx) > rad * 3f) continue
                for (r in 0 until g.rows) {
                    val dy = g.y[r] - py
                    val v = exp(-(dx * dx + dy * dy) / (2f * rad * rad))
                    if (v < 0.02f) continue
                    val o = buf.idx(col, r)
                    for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], tmp[ch] * v + 0.25f * v * v)
                }
            }
        }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val o = buf.idx(col, r)
            val sun = gauss(g.radius[col][r], 0.22f) * (0.25f + 0.4f * lvl)
            out.set(col, r, buf.d[o] + sun, buf.d[o + 1] + sun * 0.7f, buf.d[o + 2] + sun * 0.25f)
        }
    }
}

/** Every four beats, and on every drop, a star somewhere on the wall explodes: a shell of colour races outwards and leaves a glowing cloud. */
class Supernova(g: Geometry) : Effect(g) {
    private var cx = 0.3f; private var cy = 0.5f; private var age = 99f; private var beats = 0; private var hue = 0f
    override fun render(c: Ctx) {
        if (c.beat) beats++
        if (c.drop || (c.beat && beats % 4 == 0)) { cx = 0.1f + rng.nextFloat() * 0.8f; cy = 0.25f + rng.nextFloat() * 0.5f; age = 0f; hue = rng.nextFloat() }
        age += sdt
        val shell = 2.4f * (1f - exp(-age * 1.1f)); val sb = exp(-age * 0.8f)
        val cloud = exp(-age * 1.5f); val flash = (1f - age / 0.4f).coerceIn(0f, 1f).let { it * it }
        // the next star, growing brighter until its turn
        val charge = ((beats % 4) + c.a.beatPhase) / 4f
        for (col in 0 until N) {
            val dx = (g.x[col] - cx) * g.aspect
            for (r in 0 until g.rows) {
                val y = g.y[r]; val dy = y - cy
                val d = sqrt(dx * dx + dy * dy)
                val ring = gauss(d - shell, 0.26f + 0.1f * shell) * sb
                pal(c, col, r, hue + d * 0.3f, ring * 1.2f)
                pal(c, col, r, hue + 0.4f, gauss(d, 0.3f + 0.25f * age) * cloud)
                val w = gauss(d, 0.4f) * flash + ring * 0.3f + gauss(d, 0.16f) * 0.6f * charge * charge
                out.add(col, r, w, w, w * 0.9f)
                val h = noise3(col * 7.3f, r * 5.1f, 4f)
                if (h > 0.78f) { val s = (h - 0.78f) / 0.22f * (0.4f + 0.6f * sin(t * 3f + col * 2.1f + r * 1.3f)) * 0.5f; out.add(col, r, s, s, s) }
            }
        }
    }
}

// ============================================================================ deep ocean

/** Glowing jellyfish: each beat they contract and push themselves up, then sink slowly, trailing their tentacles. */
class Jellyfish(g: Geometry) : Effect(g) {
    private class J(var col: Int, var y: Float, var v: Float, val hue: Float, val size: Float)
    private val js = ArrayList<J>()
    private val bloom = Bloom(g)
    init { repeat(6) { js += J(rng.nextInt(N), rng.nextFloat(), 0f, rng.nextFloat(), 0.09f + rng.nextFloat() * 0.04f) } }
    override fun render(c: Ctx) {
        val env = exp(-c.a.beatPhase * 3f)
        for (col in 0 until N) for (r in 0 until g.rows) out.set(col, r, 0f, 0.012f, 0.05f + 0.03f * g.y[r])
        for (j in js) {
            if (c.beat && rng.nextFloat() < 0.65f) j.v = 0.22f + 0.14f * rng.nextFloat()
            j.y += (j.v - 0.02f) * sdt; j.v *= exp(-sdt * 2.2f)
            if (j.y > 1.25f) { j.y = -0.2f; j.col = rng.nextInt(N) }
            if (j.y < -0.3f) j.y = -0.3f
            c.pal.rgb(j.hue, tmp)
            val bell = j.size * (1f - 0.3f * env)
            for (dc in -1..1) {
                val col = j.col + dc
                if (col !in 0 until N || g.side[col] != g.side[j.col]) continue
                val w = if (dc == 0) 1f else 0.28f
                for (r in 0 until g.rows) {
                    val d = g.y[r] - j.y
                    val dome = if (d >= 0f) gauss(d, bell) else gauss(d, j.size * 0.35f)
                    val tent = if (d < 0f && d > -0.3f) 0.28f * (1f + d / 0.3f) * (0.6f + 0.4f * sin(d * 40f + t * 5f + dc * 2f)) else 0f
                    val k = (dome * 0.85f + tent) * w
                    if (k < 0.01f) continue
                    out.addRgb(col, r, tmp, k)
                    if (dc == 0) { val core = dome * 0.2f; out.add(col, r, core, core, core) }
                }
            }
        }
        bloom.apply(out, g, 0.35f, side = 0.12f)
    }
}

/** Air bubbles rise through blue water, a few at a time; every kick releases a whole cloud of them from the bottom. */
class Bubbles(g: Geometry) : Effect(g) {
    private val bs = ArrayList<FloatArray>()      // column, y, speed, size, phase
    override fun render(c: Ctx) {
        var n = if (rng.nextFloat() < sdt * (2f + 6f * c.a.level)) 1 else 0
        if (c.kick) n += (5 + 6 * c.intensity).toInt()
        repeat(n) { bs += floatArrayOf(rng.nextInt(N).toFloat(), -0.05f - rng.nextFloat() * 0.1f, 0.15f + rng.nextFloat() * 0.35f, 0.012f + rng.nextFloat() * 0.03f, rng.nextFloat() * TAU) }
        for (col in 0 until N) for (r in 0 until g.rows) { val y = g.y[r]; pal(c, col, r, 0.2f + y * 0.3f, 0.06f + 0.12f * y) }
        val it = bs.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b[1] += b[2] * sdt
            if (b[1] > 1.08f) { it.remove(); continue }
            val tw = 0.55f + 0.45f * sin(b[4] + t * 6f)
            for (r in 0 until g.rows) { val v = gauss(g.y[r] - b[1], g.yw(b[3])) * tw; if (v > 0.03f) out.add(b[0].toInt(), r, v * 0.7f, v * 0.95f, v) }
        }
        while (bs.size > 160) bs.removeAt(0)
    }
}

/** Sunlight through water: slanted shafts and a moving net of light, brighter towards the surface, shimmering with the high notes. */
class Caustics(g: Geometry) : Effect(g) {
    private var hi = 0f; private var lvl = 0f
    override fun render(c: Ctx) {
        hi += (c.a.high - hi) * min(1f, c.dt * 3f)
        lvl += (c.a.level - lvl) * min(1f, c.dt * 3f)
        for (col in 0 until N) {
            val x = g.x[col] * g.aspect
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val n = fbm(x * 1.3f + t * 0.12f + y * 0.5f, y * 0.8f - t * 0.1f, t * 0.18f)
                val ray = smoothstep(0.5f, 0.78f, noise3(x * 2.2f + y * 0.35f - t * 0.15f, t * 0.25f, 3f))
                val k = (0.12f + 0.5f * smoothstep(0.4f, 0.75f, n) * (0.5f + 0.8f * lvl) + ray * (0.25f + 0.5f * hi)) * (0.35f + 0.65f * y)
                pal(c, col, r, 0.25f + n * 0.4f + y * 0.15f, k)
                val w = ray * y * 0.15f
                out.add(col, r, w, w, w)
            }
        }
    }
}

object StyleEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("bday_cake", "Tort cu lumânări", "special", "party", setOf("calm", "groove")) { BirthdayCake(it) },
        EffectInfo("balloons", "Baloane", "special", "party", setOf("calm", "groove", "peak")) { Balloons(it) },
        EffectInfo("sparklers", "Artificii de tort", "special", "party", setOf("groove", "peak")) { Sparklers(it) },
        EffectInfo("streamers", "Serpentine", "special", "party", setOf("calm", "groove", "build")) { Streamers(it) },
        EffectInfo("neon_tubes", "Tuburi neon", "music", "glow", setOf("calm", "groove", "peak")) { NeonTubes(it) },
        EffectInfo("glow_orbs", "Sfere de lumină", "music", "glow", setOf("calm", "groove")) { GlowOrbs(it) },
        EffectInfo("glow_sticks", "Bețe luminoase", "music", "glow", setOf("groove", "peak")) { GlowSticks(it) },
        EffectInfo("black_light", "Lumină UV", "music", "glow", setOf("calm", "groove", "peak")) { BlackLight(it) },
        EffectInfo("synth_sun", "Apus retro", "music", "synth", setOf("calm", "groove", "build")) { SynthSun(it) },
        EffectInfo("neon_skyline", "Linie neon", "music", "synth", setOf("calm", "groove", "peak")) { NeonSkyline(it) },
        EffectInfo("nebula", "Nebuloasă", "music", "cosmos", setOf("calm", "groove")) { Nebula(it) },
        EffectInfo("orbits", "Planete", "music", "cosmos", setOf("calm", "groove", "build")) { Orbits(it) },
        EffectInfo("supernova", "Supernovă", "music", "cosmos", setOf("groove", "peak")) { Supernova(it) },
        EffectInfo("jellyfish", "Meduze", "music", "ocean", setOf("calm", "groove", "peak")) { Jellyfish(it) },
        EffectInfo("bubbles", "Bule de aer", "music", "ocean", setOf("calm", "groove", "peak")) { Bubbles(it) },
        EffectInfo("caustics", "Raze prin apă", "music", "ocean", setOf("calm", "groove")) { Caustics(it) },
    )
}
