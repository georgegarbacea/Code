package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()
private const val N = NUM_PROFILES

// =============================================================================== music
class Spectrum(g: Geometry, private val symmetric: Boolean) : Effect(g) {
    private val lv = FloatArray(N); private val pk = FloatArray(N); private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        columnLevels(c, symmetric, cur)
        for (col in 0 until N) {
            lv[col] = if (cur[col] > lv[col]) cur[col] else lv[col] * 0.9f + cur[col] * 0.1f
            pk[col] = max(lv[col], pk[col] - sdt * 0.35f)
            val h = lv[col]
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val lit = smoothstep(h + g.yw(0.02f), h - g.yw(0.02f), y)
                val tip = gauss(y - h, g.yw(0.04f)) * 0.6f
                pal(c, col, r, y * 0.8f + t * 0.02f + (if (symmetric) g.dist[col] * 0.25f else 0f), lit * (0.35f + 0.65f * y / max(h, 0.05f)) + tip)
                val p = gauss(y - pk[col], g.yw(0.012f)) * 0.9f
                out.add(col, r, p, p, p)
            }
        }
    }
}

class BassPulse(g: Geometry) : Effect(g) {
    private var flash = 0f; private var lvl = 0f
    override fun render(c: Ctx) {
        if (c.kick) flash = 1f
        flash *= exp(-c.dt * 7f)
        val want = 0.08f + 0.75f * boost(c.a.bass, c.intensity).pow(1.4f) + 0.35f * flash
        lvl += (want - lvl) * min(1f, c.dt * (if (want > lvl) 24f else 14f))
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            pal(c, col, r, t * 0.05f + y * 0.25f + g.dist[col] * 0.15f, min(1.2f, lvl * (0.65f + 0.35f * sqrt(1f - y))))
        }
    }
}

class Aurora(g: Geometry, private val ambient: Boolean = false) : Effect(g) {
    override fun render(c: Ctx) {
        val tt = if (ambient) t * 0.5f else t
        val drive = if (ambient) 1f else 0.45f + 0.55f * boost(0.6f * c.a.mid + 0.4f * c.a.level, c.intensity)
        for (col in 0 until N) {
            val x = g.x[col] * 3f * g.aspect
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val n = fbm(x + tt * 0.12f, y * 1.2f - tt * 0.05f, tt * 0.07f)
                val curtain = smoothstep(0.35f, 0.75f, n)
                val rays = 0.6f + 0.4f * noise3(x * 4f, tt * 0.6f, 3.3f) * 0.7f
                val envl = smoothstep(0f, 0.25f, y) * smoothstep(1.05f, 0.55f, y)
                pal(c, col, r, n * 0.8f + y * 0.35f + tt * 0.02f, curtain * rays * envl * drive * 1.25f + (if (ambient) 0.03f else 0f))
            }
        }
    }
}

class Plasma(g: Geometry) : Effect(g) {
    private var ph = 0f
    override fun render(c: Ctx) {
        ph += sdt * (0.6f + 1.6f * c.a.energy)
        val br = 0.55f + 0.45f * boost(c.a.level, c.intensity)
        for (col in 0 until N) {
            val x = g.x[col] * g.aspect * 6f
            for (r in 0 until g.rows) {
                val y = g.y[r] * 6f
                val v = sin(x + ph) + sin(y * 0.8f + ph * 1.3f) + sin((x + y) * 0.6f + ph * 0.7f) + sin(sqrt((x - 3f) * (x - 3f) + (y - 3f) * (y - 3f)) + ph * 1.1f)
                pal(c, col, r, v / 8f + 0.5f + ph * 0.03f, br)
            }
        }
    }
}

class RainbowWaves(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val lvl = 0.5f + 0.5f * boost(c.a.level, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val wave = 0.35f + 0.65f * (0.5f + 0.5f * sin(TAU * (y * 2f - t * c.bpm / 120f + g.x[col] * 0.6f))).pow(2)
            pal(c, col, r, g.x[col] * 0.5f + y * 0.3f - t * 0.1f, wave * lvl)
        }
    }
}

/** Heat diffusion fire on every profile, fuelled by the bass. */
class Fire(g: Geometry) : Effect(g) {
    private val heat = Array(N) { FloatArray(g.rows) }
    private var acc = 0f
    override fun render(c: Ctx) {
        acc += sdt * 60f * (g.rows / 60f).coerceAtLeast(0.35f)
        var steps = 0
        val h = g.rows
        while (acc >= 1f && steps < 4) {
            acc -= 1f; steps++
            val drive = boost(c.a.bass * 0.7f + c.a.level * 0.3f, c.intensity)
            val nb = max(2, h / 10)
            for (col in 0 until N) {
                val a = heat[col]
                for (r in 0 until h) a[r] = (a[r] - rng.nextFloat() * 0.022f * (60f / h).coerceAtMost(3f)).coerceIn(0f, 1f)
                for (r in h - 1 downTo 2) a[r] = (a[r - 1] + a[r - 2] * 2f) / 3f
                a[1] = (a[0] + a[1]) / 2f
                if (rng.nextFloat() < 0.6f * (0.25f + 0.75f * drive)) { val y = rng.nextInt(nb); a[y] = min(1f, a[y] + 0.5f + 0.5f * rng.nextFloat()) }
                if (c.kick) for (r in 0 until nb) a[r] = max(a[r], 0.9f)
            }
        }
        for (col in 0 until N) for (r in 0 until h) { val v = heat[col][r]; pal(c, col, r, v * 0.95f, smoothstep(0f, 0.15f, v)) }
    }
}

class Waterfall(g: Geometry) : Effect(g) {
    private val hist = Array(N) { FloatArray(g.rows) }
    private val cur = FloatArray(N)
    private var acc = 0f
    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        acc += sdt * g.rows * 0.9f
        val n = min(acc.toInt(), g.rows)
        acc -= n
        for (col in 0 until N) {
            val a = hist[col]
            if (n > 0) { System.arraycopy(a, n, a, 0, g.rows - n); for (r in g.rows - n until g.rows) a[r] = cur[col] }
            else a[g.rows - 1] = max(a[g.rows - 1], cur[col])
            for (r in 0 until g.rows) pal(c, col, r, a[r] * 0.9f + 0.05f, min(1f, a[r] * 1.2f))
        }
    }
}

/** Shared falling/rising dot engine: meteors, rain, particles, tears. */
private class Dot(var col: Int, var y: Float, var v: Float, var hue: Float, var life: Float = 1f, var state: Int = 0, var a: Float = 0f, var b: Float = 0f)

class MeteorShower(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows); private val dots = ArrayList<Dot>()
    override fun render(c: Ctx) {
        if (rng.nextFloat() < 0.5f * (0.6f + 3f * c.a.energy) * sdt * 4f) dots += Dot(rng.nextInt(N), 1.05f, 0.6f + rng.nextFloat() * 0.8f, rng.nextFloat())
        if (c.kick) repeat(2 + (3 * c.intensity).toInt()) { dots += Dot(rng.nextInt(N), 1.05f, 0.9f + rng.nextFloat(), rng.nextFloat()) }
        val decay = 0.85f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        val it = dots.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.y -= d.v * sdt * (c.bpm / 120f)
            if (d.y < -0.1f) { it.remove(); continue }
            c.pal.rgb(d.hue, tmp)
            for (r in 0 until g.rows) {
                val k = gauss(g.y[r] - d.y, g.yw(0.02f))
                if (k > 0.02f) { val o = buf.idx(d.col, r); for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], k * (0.6f * tmp[ch] + 0.4f)) }
            }
        }
        while (dots.size > 80) dots.removeAt(0)
        out.copyFrom(buf)
    }
}

class BeatRipple(g: Geometry) : Effect(g) {
    private val rings = ArrayList<FloatArray>(); private var hue = 0f
    override fun render(c: Ctx) {
        if (c.beat || (c.kick && rings.isEmpty())) { hue += 0.13f; rings += floatArrayOf(0f, 0.5f + 0.5f * c.intensity, hue) }
        val it = rings.iterator()
        while (it.hasNext()) {
            val rg = it.next()
            rg[0] += 0.55f * c.bpm / 120f * sdt; rg[1] *= exp(-sdt * 1.2f)
            if (rg[0] > 1.3f || rg[1] < 0.02f) { it.remove(); continue }
            for (col in 0 until N) for (r in 0 until g.rows) {
                val rad = g.radius[col][r]
                pal(c, col, r, rg[2] + rad * 0.2f, gauss(rad - rg[0], 0.06f) * rg[1])
            }
        }
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, hue, 0.04f)
    }
}

class Particles(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows); private val dots = ArrayList<Dot>()
    override fun render(c: Ctx) {
        var n = 0
        if (c.kick) n += (6 + 8 * c.intensity).toInt()
        if (rng.nextFloat() < sdt * 5f * (0.3f + c.a.level)) n++
        repeat(n) { dots += Dot(rng.nextInt(N), 0f, 0.6f + rng.nextFloat() * (0.6f + 0.8f * c.a.bass), rng.nextFloat()) }
        val decay = 0.8f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        val it = dots.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.y += d.v * sdt; d.v -= 0.9f * sdt; d.life -= sdt * 0.5f
            if (d.life <= 0f || d.y < -0.05f) { it.remove(); continue }
            c.pal.rgb(d.hue + t * 0.05f, tmp)
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - d.y, g.yw(0.018f)) * d.life; if (k > 0.02f) buf.addRgb(d.col, r, tmp, k) }
        }
        while (dots.size > 250) dots.removeAt(0)
        for (i in buf.d.indices) out.d[i] = min(1.4f, buf.d[i])
    }
}

class FrequencyWaves(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val lv = floatArrayOf(c.a.bass, c.a.mid, c.a.high); val kx = floatArrayOf(1.2f, 2.3f, 3.7f); val f = floatArrayOf(0.6f, 1.1f, 1.9f)
        for (w in 0..2) {
            val amp = 0.06f + 0.34f * boost(lv[w], c.intensity)
            for (col in 0 until N) {
                val y0 = 0.5f + amp * sin(TAU * (g.x[col] * g.aspect * kx[w] * 0.5f - t * f[w] * 0.5f))
                for (r in 0 until g.rows) pal(c, col, r, w * 0.33f + t * 0.02f, gauss(g.y[r] - y0, g.yw(0.05f)))
            }
        }
    }
}

class Twinkle(g: Geometry) : Effect(g) {
    private val n = N * g.rows
    private val ph = FloatArray(n) { rng.nextFloat() }; private val rate = FloatArray(n) { 0.3f + rng.nextFloat() * 1.2f }; private val hue = FloatArray(n) { rng.nextFloat() }
    override fun render(c: Ctx) {
        val dens = 0.35f * (0.6f + 1.2f * c.a.high * c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val i = col * g.rows + r
            ph[i] += rate[i] * sdt * 0.5f
            if (ph[i] >= 1f) { ph[i] -= 1f; hue[i] = rng.nextFloat() }
            val star = if (hue[i] < dens) sin(PI.toFloat() * ph[i]).pow(8) else 0f
            pal(c, col, r, hue[i] * 3f, star + 0.03f)
        }
    }
}

class CometChase(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val pos = t * 0.08f * c.bpm / 120f
        val lvl = 0.6f + 0.4f * boost(c.a.level, c.intensity)
        for (col in 0 until N) {
            val k = g.inner[col]
            for (r in 0 until g.rows) {
                val s = (k + (if (k % 2 == 0) g.y[r] else 1f - g.y[r])) / 6f
                var d = (s * 3f - pos * 3f) % 1f
                if (d < 0) d += 1f
                pal(c, col, r, s + t * 0.03f, exp(-(1f - d) * 12f) * lvl)
            }
        }
    }
}

class Scanner(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows)
    override fun render(c: Ctx) {
        val period = 4f * 60f / c.bpm
        val ph = (t / period) % 2f
        val pos = if (ph < 1f) ph else 2f - ph
        val decay = 0.85f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        for (col in 0 until N) {
            val f = gauss(g.x[col] - pos, 0.08f) * (0.8f + 0.4f * c.a.level)
            c.pal.rgb(0.6f + 0.2f * f, tmp)
            for (r in 0 until g.rows) { val o = buf.idx(col, r); for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], tmp[ch] * f) }
        }
        out.copyFrom(buf)
    }
}

class Geometric(g: Geometry) : Effect(g) {
    private var idx = 0; private var fade = 1f; private var hue = 0f
    override fun render(c: Ctx) {
        if (c.beat) { idx = rng.nextInt(7); hue += 0.21f; fade = 1f }
        fade = max(0.55f, fade - sdt * 1.2f)
        val br = fade * (0.7f + 0.3f * boost(c.a.bass, c.intensity))
        for (col in 0 until N) for (r in 0 until g.rows) {
            val q = (g.y[r] * 8f).toInt()
            val on = when (idx) {
                0 -> (col + q) % 2 == 0
                1 -> col % 2 == 0
                2 -> q % 2 == 0
                3 -> ((col + q) / 2) % 2 == 0
                4 -> g.inner[col] % 3 == 0
                5 -> abs(g.y[r] - 0.5f) < 0.18f || g.inner[col] == 0
                else -> (g.y[r] > 0.5f) == (g.side[col] > 0)
            }
            if (on) pal(c, col, r, hue + g.dist[col] * 0.2f, br)
        }
    }
}

class ColorWash(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val br = 0.35f + 0.65f * boost(c.a.energy, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, t * 0.04f + g.x[col] * 0.4f + g.y[r] * 0.1f, br)
    }
}

class Heartbeat(g: Geometry) : Effect(g) {
    private var e = 0f; private var slow = false
    override fun render(c: Ctx) {
        // no heart beats at 140: in a fast song it takes every second beat, and it swells instead of flashing
        if (c.a.bpm > 100f) slow = true else if (c.a.bpm < 92f) slow = false
        val ph = if (c.a.bpm <= 0) t % 1f else if (slow) (c.a.beatCount % 2 + c.a.beatPhase) / 2f else c.a.beatPhase
        val want = min(1f, exp(-(ph - 0.1f).pow(2) / 0.016f) + 0.7f * exp(-(ph - 0.4f).pow(2) / 0.018f))
        e += (want - e) * min(1f, c.dt * 22f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val rad = g.radius[col][r]
            pal(c, col, r, 0.4f + 0.3f * e + rad * 0.2f, (0.08f + 0.92f * e * (0.5f + 0.5f * c.intensity)) * gauss(rad - 0.1f * e, 0.35f + 0.3f * e))
        }
    }
}

class Tunnel(g: Geometry) : Effect(g) {
    private var z = 0f
    override fun render(c: Ctx) {
        z += sdt * (0.6f + 1.4f * c.a.energy) * c.bpm / 120f
        val lvl = 0.5f + 0.5f * boost(c.a.level, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val rad = g.radius[col][r] + 0.04f
            val depth = ln(rad) * 2.5f - z
            val rings = (0.5f + 0.5f * cos(TAU * depth)).pow(3)
            pal(c, col, r, depth * 0.25f, rings * (0.6f + 0.4f * cos(g.angle[col][r] * 6f + z * 2f)) * smoothstep(0f, 0.25f, rad) * lvl)
        }
    }
}

/** Short flashes on the beat – only when the strobe was explicitly enabled; otherwise a soft pulse. */
class Strobe(g: Geometry) : Effect(g) {
    private var on = 0f; private var last = 0f
    override fun render(c: Ctx) {
        if (!c.strobeOk) {
            val k = 0.15f + 0.35f * exp(-c.a.beatPhase * 6f)
            for (i in out.d.indices) out.d[i] = k
            return
        }
        val ph = c.a.beatPhase
        if (ph < last) on = 0.035f
        last = ph
        on -= c.dt
        if (on > 0f) out.d.fill(1f)
    }
}

// ============================================================================ wall specials
class FireplaceBurst(g: Geometry) : Effect(g) {
    private val waves = ArrayList<FloatArray>(); private var hue = 0f; private var core = 0f
    override fun render(c: Ctx) {
        if (c.beat || c.drop) { hue += 0.17f; waves += floatArrayOf(-0.1f, if (c.drop) 1.4f else 0.8f + 0.4f * c.a.bass * c.intensity, hue); core = 1f }
        val it = waves.iterator()
        while (it.hasNext()) {
            val w = it.next()
            w[0] += 1.1f * c.bpm / 120f * sdt; w[1] *= exp(-sdt * 0.9f)
            if (w[0] > 1.4f || w[1] < 0.03f) { it.remove(); continue }
            for (col in 0 until N) {
                val front = gauss(g.dist[col] - w[0], 0.12f) + 0.35f * gauss(g.dist[col] - w[0] + 0.15f, 0.24f)
                if (front < 0.01f) continue
                for (r in 0 until g.rows) pal(c, col, r, w[2] + g.dist[col] * 0.15f, front * gauss(g.y[r] - g.centerY, 0.25f + 0.7f * max(0f, w[0])) * w[1])
            }
        }
        core *= exp(-sdt * 5f)
        for (col in 0 until N) if (g.inner[col] == 0) for (r in 0 until g.rows) {
            val k = gauss(g.y[r] - g.centerY, 0.3f) * core * 0.8f
            out.add(col, r, k, 0.75f * k, 0.45f * k)
        }
    }
}

class DualWaves(g: Geometry) : Effect(g) {
    private var ph = 0f; private var kick = 0f
    override fun render(c: Ctx) {
        ph += sdt * c.bpm / 120f * (0.8f + 0.6f * c.a.energy)
        if (c.kick) kick = 1f
        kick *= exp(-sdt * 4f)
        val amp = 0.25f + 0.25f * boost(c.a.bass, c.intensity) + 0.15f * kick
        for (col in 0 until N) {
            val h = 0.5f + amp * sin(TAU * (g.dist[col] / 0.6f - ph))
            for (r in 0 until g.rows) {
                val y = g.y[r]
                pal(c, col, r, y * 0.5f + g.dist[col] * 0.3f - ph * 0.1f, smoothstep(h + g.yw(0.03f), h - g.yw(0.03f), y) * (0.35f + 0.5f * y) + gauss(y - h, g.yw(0.03f)))
            }
        }
    }
}

class SymmetricEq(g: Geometry) : Effect(g) {
    private val lv = FloatArray(N); private val pk = FloatArray(N); private val cur = FloatArray(N)
    override fun render(c: Ctx) {
        columnLevels(c, true, cur)
        val nseg = min(14, max(3, g.rows / 2))
        for (col in 0 until N) {
            lv[col] = if (cur[col] > lv[col]) cur[col] else lv[col] * 0.85f + cur[col] * 0.15f
            pk[col] = max(lv[col], pk[col] - sdt * 0.3f)
            val pkSeg = floor(pk[col] * nseg)
            for (r in 0 until g.rows) {
                val sp = g.y[r] * nseg
                val si = floor(sp)
                val gap = g.rows < nseg * 3 || sp - si < 0.78f
                if (gap && si / nseg < lv[col]) pal(c, col, r, si / nseg * 0.7f + g.dist[col] * 0.2f + t * 0.02f, 1f)
                if (gap && si == pkSeg) out.add(col, r, 0.8f, 0.8f, 0.8f)
            }
        }
    }
}

class DigitalFlames(g: Geometry, private val ambient: Boolean = false) : Effect(g) {
    private var kick = 0f
    override fun render(c: Ctx) {
        if (c.kick && !ambient) kick = 1f
        kick *= exp(-sdt * 3.5f)
        val drive = if (ambient) 0f else 0.35f * boost(c.a.bass, c.intensity) + 0.25f * kick
        for (col in 0 until N) {
            val cid = g.x[col] * 13f
            val h = (if (ambient) 0.32f else 0.33f) + noise3(cid, t * 1.3f, 0.5f) * 0.35f + noise3(cid * 2.1f, t * 2.7f, 4.2f) * 0.15f + drive
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val heat = (1f - y / max(h, 0.08f) + (fbm(cid * 0.6f, y * 5f - t * 2.5f, t * 0.3f) - 0.5f) * 0.6f).coerceIn(0f, 1f)
                pal(c, col, r, heat * 0.95f, smoothstep(0.02f, 0.2f, heat))
            }
        }
    }
}

class LightRain(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows); private val dots = ArrayList<Dot>(); private val splash = FloatArray(N); private var last8 = 0f
    override fun render(c: Ctx) {
        var n = if (c.beat) 3 else 0
        val p8 = (c.a.beatPhase * 2f) % 1f
        if (p8 < last8 && c.a.high > 0.3f) n++
        last8 = p8
        repeat(n) { dots += Dot(rng.nextInt(N), 1.05f, 1f + rng.nextFloat() * 0.5f, rng.nextFloat()) }
        val decay = 0.78f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        val it = dots.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.v += 1.6f * sdt; d.y -= d.v * sdt * c.bpm / 120f
            if (d.y <= 0f) { splash[d.col] = 1f; it.remove(); continue }
            c.pal.rgb(d.hue, tmp)
            for (r in 0 until g.rows) { val k = gauss(g.y[r] - d.y, g.yw(0.014f)); if (k > 0.02f) { val o = buf.idx(d.col, r); for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], k * (0.5f + 0.5f * tmp[ch])) } }
        }
        out.copyFrom(buf)
        for (col in 0 until N) { splash[col] *= exp(-sdt * 5f); for (r in 0 until g.rows) pal(c, col, r, 0.8f, gauss(g.y[r], 0.05f) * splash[col]) }
    }
}

class VerticalPulse(g: Geometry) : Effect(g) {
    private val pulses = ArrayList<FloatArray>(); private var hue = 0f
    override fun render(c: Ctx) {
        if (c.beat || (c.drop && pulses.isEmpty())) { hue += 0.19f; pulses += floatArrayOf(0f, hue, 0.7f + 0.3f * boost(c.a.bass, c.intensity)) }
        val it = pulses.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p[0] += sdt / (60f / c.bpm)
            if (p[0] - 0.08f * 5 > 1.4f) { it.remove(); continue }
            for (col in 0 until N) {
                val pos = p[0] - 0.08f * g.inner[col]
                if (pos < -0.1f) continue
                for (r in 0 until g.rows) pal(c, col, r, p[1] + g.y[r] * 0.2f, gauss(g.y[r] - pos * 1.15f, g.yw(0.12f)) * p[2])
            }
        }
    }
}

class HorizontalPulse(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val lv = floatArrayOf(c.a.bass, (c.a.bass + c.a.mid) / 2f, c.a.mid, c.a.high)
        for (i in 0..3) {
            val l = boost(lv[i], c.intensity)
            val y0 = (i + 0.5f) / 4f
            val spread = 0.25f + 0.75f * l
            for (col in 0 until N) {
                val m = smoothstep(spread + 0.05f, spread - 0.05f, g.dist[col]) * (0.25f + 0.75f * l)
                for (r in 0 until g.rows) pal(c, col, r, i / 4f + t * 0.03f, gauss(g.y[r] - y0, g.yw(0.015f + 0.06f * l)) * m)
            }
        }
    }
}

class Cinematic(g: Geometry) : Effect(g) {
    private var reveal = 0f
    override fun render(c: Ctx) {
        if (c.drop) reveal = 1f
        reveal *= exp(-sdt * 0.8f)
        val e = c.a.energy
        for (b in 0..1) {
            val ph = t * (0.11f + 0.04f * b) + b * 2.1f
            val x0 = 0.5f + 0.55f * sin(ph)
            for (col in 0 until N) {
                val beam = gauss(g.x[col] - x0, 0.07f + 0.12f * e) * (0.5f + 0.6f * e) * (0.75f + 0.25f * (1f - g.dist[col]))
                for (r in 0 until g.rows) pal(c, col, r, 0.3f + 0.25f * b + 0.1f * sin(ph * 0.5f), beam * (0.35f + 0.65f * smoothstep(1.1f, 0.1f, g.y[r])))
            }
        }
        val front = 1.2f * (1f - reveal)
        for (col in 0 until N) { val k = smoothstep(front + 0.2f, front - 0.1f, g.dist[col]) * reveal; if (k > 0.01f) for (r in 0 until g.rows) out.add(col, r, k, 0.82f * k, 0.6f * k) }
    }
}

/** Small tears gather at the top of the profiles, let go on beats and slide down smoothly. */
class Teardrops(g: Geometry, private val calm: Boolean = false) : Effect(g) {
    private val drops = ArrayList<Dot>(); private val trail = Array(N) { FloatArray(g.rows) }; private val splash = FloatArray(N)
    private fun spawn(n: Int) {
        val free = (0 until N).filter { col -> drops.none { it.col == col && it.state == 0 } }.shuffled(rng)
        for (col in free.take(n)) drops += Dot(col, 1f, 0f, rng.nextFloat(), 0.5f + 0.9f * rng.nextFloat(), 0, a = 0.85f + 0.3f * rng.nextFloat(), b = rng.nextFloat() * TAU)
    }
    override fun render(c: Ctx) {
        val music = !calm && !c.a.silent && c.a.bpm > 0
        if (music) { if (c.beat) spawn(1 + (1.5f * (0.5f + c.a.energy)).toInt()); if (c.drop) spawn(8) }
        else if (drops.isEmpty() || rng.nextFloat() < sdt * (if (calm) 1.4f else 2f)) spawn(1)
        val grav = if (calm) 0.25f else 0.35f
        val size = if (calm) 0.55f else 0.6f
        val decay = 0.93f.pow(sdt * 60f)
        val it = drops.iterator()
        while (it.hasNext()) {
            val d = it.next()
            val w: Float; val inten: Float
            if (d.state == 0) {
                d.v += sdt
                val k = min(1f, d.v / d.life)
                d.y = 1f - 0.04f * k * k
                w = g.yw((0.008f + 0.012f * k) * d.a * size); inten = 0.25f + 0.75f * k
                if (k >= 1f) { d.state = 1; d.v = 0.05f }
            } else {
                d.v += (grav * (0.85f + 0.3f * d.a) - d.v) * min(1f, sdt * 1.8f)
                d.b += sdt * 2f
                d.y -= d.v * (0.85f + 0.15f * sin(d.b)) * sdt
                w = g.yw(0.016f * d.a * size); inten = 1f
                if (d.y <= 0f) { splash[d.col] = min(0.8f, splash[d.col] + 0.45f * d.a); it.remove(); continue }
            }
            val tl = if (d.state == 1) max(g.yw(0.015f), 0.1f * min(1f, d.v / grav)) else 1e-3f
            for (r in 0 until g.rows) {
                val dy = g.y[r] - d.y
                val tail = if (dy > 0f) exp(-dy / tl) * 0.5f else 0f
                val shape = max(gauss(dy, w), tail) * inten
                if (shape < 0.01f) continue
                trail[d.col][r] = max(trail[d.col][r], tail * 0.6f * inten)
                pal(c, d.col, r, 0.45f + 0.5f * shape, shape)
            }
        }
        for (col in 0 until N) {
            splash[col] *= exp(-sdt * 2.5f)
            for (r in 0 until g.rows) {
                trail[col][r] *= decay
                pal(c, col, r, 0.45f + 0.3f * trail[col][r], trail[col][r] * 0.5f)
                pal(c, col, r, 0.85f, gauss(g.y[r], g.yw(0.06f)) * splash[col])
            }
        }
    }
}

// =============================================================================== ambient
class WarmWhite(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        for (col in 0 until N) for (r in 0 until g.rows) { val k = 1f - 0.15f * g.y[r]; out.set(col, r, c.tint[0] * k, c.tint[1] * k, c.tint[2] * k) }
    }
}

class SolidColor(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) { for (col in 0 until N) for (r in 0 until g.rows) out.set(col, r, c.color[0], c.color[1], c.color[2]) }
}

class GoldenHour(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val gx = 0.5f + 0.4f * sin(t * 0.03f)
        for (col in 0 until N) {
            val glow = gauss(g.x[col] - gx, 0.35f)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                pal(c, col, r, 0.25f + 0.55f * (1f - y) + 0.2f * glow, (0.85f + 0.15f * noise3(g.x[col] * 3f * g.aspect, y * 2f, t * 0.15f)) * (0.6f + 0.4f * glow))
            }
        }
    }
}

class Ocean(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        for (col in 0 until N) {
            val x = g.x[col] * g.aspect
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val swell = 0.5f + 0.5f * sin(TAU * (x * 0.8f - t * 0.08f) + y * 2f)
                val ca = fbm(x * 3f + t * 0.15f, y * 3f - t * 0.05f, t * 0.1f)
                val v = 0.3f + 0.4f * swell * (1f - y * 0.5f) + 0.3f * ca
                pal(c, col, r, v * 0.8f, 0.35f + 0.65f * v)
                val foam = smoothstep(0.68f, 0.8f, ca) * 0.6f
                out.add(col, r, 0.6f * foam, 0.85f * foam, foam)
            }
        }
    }
}

class Sunset(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val sunY = 0.65f - 0.5f * ((t * 0.01f) % 1f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            pal(c, col, r, (1f - y) * 0.9f + 0.1f * noise3(g.x[col] * 2f, y * 2f, t * 0.05f), 0.45f + 0.4f * (1f - y))
            val sun = gauss(y - sunY, 0.12f) * gauss(g.dist[col], 0.6f) * 0.7f
            out.add(col, r, sun, 0.6f * sun, 0.25f * sun)
        }
    }
}

class Relax(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        val br = 0.25f + 0.75f * (0.5f - 0.5f * cos(TAU * t * 6f / 60f))
        for (col in 0 until N) for (r in 0 until g.rows) pal(c, col, r, t * 0.01f + g.dist[col] * 0.15f + g.y[r] * 0.05f, br * (0.8f + 0.2f * (1f - g.y[r])))
    }
}

/** Very dim amber light at the bottom only. */
class NightLight(g: Geometry) : Effect(g) {
    override fun render(c: Ctx) {
        for (col in 0 until N) for (r in 0 until g.rows) { val k = smoothstep(0.18f, 0f, g.y[r]) * 0.18f; out.set(col, r, k, 0.38f * k, 0.06f * k) }
    }
}

object Effects {
    val ALL: List<EffectInfo> = listOf(
        EffectInfo("spectrum_sym", "Spectrum simetric", "music", "club", setOf("groove", "peak")) { Spectrum(it, true) },
        EffectInfo("spectrum", "Spectrum Analyzer", "music", "neon", setOf("groove", "peak")) { Spectrum(it, false) },
        EffectInfo("bass_pulse", "Bass Pulse", "music", "club", setOf("groove", "peak", "calm")) { BassPulse(it) },
        EffectInfo("aurora", "Aurora Borealis", "music", "aurora", setOf("calm", "groove")) { Aurora(it) },
        EffectInfo("plasma", "Plasma", "music", "chill", setOf("calm", "groove")) { Plasma(it) },
        EffectInfo("rainbow_waves", "Rainbow Waves", "music", "rainbow", setOf("groove", "peak")) { RainbowWaves(it) },
        EffectInfo("fire", "Fire", "music", "fire", setOf("groove", "peak")) { Fire(it) },
        EffectInfo("waterfall", "Waterfall", "music", "ice", setOf("groove")) { Waterfall(it) },
        EffectInfo("meteor_shower", "Meteor Shower", "music", "ice", setOf("groove", "peak")) { MeteorShower(it) },
        EffectInfo("beat_ripple", "Beat Ripple", "music", "neon", setOf("groove", "peak")) { BeatRipple(it) },
        EffectInfo("particles", "Particles", "music", "festival", setOf("groove", "peak")) { Particles(it) },
        EffectInfo("freq_waves", "Frequency Waves", "music", "neon", setOf("calm", "groove")) { FrequencyWaves(it) },
        EffectInfo("twinkle", "Stele", "music", "royal", setOf("calm")) { Twinkle(it) },
        EffectInfo("comet_chase", "Comete", "music", "neon", setOf("groove", "build")) { CometChase(it) },
        EffectInfo("scanner", "Scanner", "music", "lava", setOf("groove", "build")) { Scanner(it) },
        EffectInfo("geometric", "Geometric", "music", "techno", setOf("peak", "build")) { Geometric(it) },
        EffectInfo("color_wash", "Color Wash", "music", "chill", setOf("calm")) { ColorWash(it) },
        EffectInfo("heartbeat", "Heartbeat", "music", "lava", setOf("calm", "groove")) { Heartbeat(it) },
        EffectInfo("tunnel", "Tunel", "music", "techno", setOf("peak")) { Tunnel(it) },
        EffectInfo("strobe", "Stroboscop", "music", "mono", setOf("peak"), strobe = true) { Strobe(it) },
        EffectInfo("fireplace_burst", "Explozie din șemineu", "special", "festival", setOf("peak", "groove")) { FireplaceBurst(it) },
        EffectInfo("dual_waves", "Unde stânga–dreapta", "special", "ocean", setOf("groove", "calm", "peak")) { DualWaves(it) },
        EffectInfo("eq_sym", "Egalizator simetric", "special", "neon", setOf("groove", "peak")) { SymmetricEq(it) },
        EffectInfo("digital_flames", "Flăcări digitale", "special", "fire", setOf("groove", "peak")) { DigitalFlames(it) },
        EffectInfo("light_rain", "Ploaie luminoasă", "special", "ice", setOf("groove", "calm")) { LightRain(it) },
        EffectInfo("vertical_pulse", "Pulsații verticale", "special", "club", setOf("groove", "peak", "build")) { VerticalPulse(it) },
        EffectInfo("horizontal_pulse", "Pulsații orizontale", "special", "neon", setOf("groove")) { HorizontalPulse(it) },
        EffectInfo("cinematic", "Cinematic", "special", "elegant", setOf("calm", "build")) { Cinematic(it) },
        EffectInfo("teardrops", "Lacrimi", "special", "tears", setOf("calm", "groove")) { Teardrops(it) },
        EffectInfo("warm_white", "Alb cald", "ambient", "warm") { WarmWhite(it) },
        EffectInfo("amb_fireplace", "Fireplace", "ambient", "fire") { DigitalFlames(it, ambient = true) },
        EffectInfo("golden_hour", "Golden Hour", "ambient", "golden") { GoldenHour(it) },
        EffectInfo("northern_lights", "Northern Lights", "ambient", "aurora") { Aurora(it, ambient = true) },
        EffectInfo("ocean", "Ocean", "ambient", "ocean") { Ocean(it) },
        EffectInfo("sunset", "Sunset", "ambient", "sunset") { Sunset(it) },
        EffectInfo("relax", "Relax", "ambient", "candy") { Relax(it) },
        EffectInfo("amb_tears", "Lacrimi (lin)", "ambient", "tears") { Teardrops(it, calm = true) },
        EffectInfo("night", "Noapte", "ambient", "warm") { NightLight(it) },
        EffectInfo("solid_color", "Culoare fixă", "ambient", "mono") { SolidColor(it) },
    ) + MoreEffects.LIST + SeasonEffects.LIST + PartyEffects.LIST + StyleEffects.LIST + WinterEffects.LIST + ReactiveEffects.LIST + GeoEffects.LIST + SignatureEffects.LIST + StageEffects.LIST + CarpathianEffects.LIST
    private val byId = (ALL + SlowMood.EFFECTS + VoiceWave.EFFECTS + RestLight.EFFECTS).associateBy { it.id }
    fun info(id: String): EffectInfo = byId[id] ?: ALL[0]
    /** Pictures that live without music. */
    val QUIET = setOf("ambient", "carpathian")
    val music: List<EffectInfo> get() = ALL.filter { it.category !in QUIET }
    val ambient: List<EffectInfo> get() = ALL.filter { it.category in QUIET }
}
