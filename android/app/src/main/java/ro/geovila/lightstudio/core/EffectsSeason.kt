package ro.geovila.lightstudio.core

import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()
private const val PIf = PI.toFloat()
private const val N = NUM_PROFILES

/** The phone's clock; tests replace it to land on New Year's Eve. */
object WallClock {
    @Volatile var now: () -> Long = { System.currentTimeMillis() }
}

/** Midnight of 1 January on the phone's clock. */
object NewYear {
    const val LEAD_S = 12f          // the countdown takes the wall a little early, so the fade is over by "10"
    const val FINALE_S = 180f       // fireworks for three minutes after midnight

    /** Seconds before midnight of 1 January (negative after it), or null on any other day. */
    fun offset(ms: Long): Float? {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val sod = cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        return when {
            cal.get(Calendar.MONTH) == Calendar.DECEMBER && cal.get(Calendar.DAY_OF_MONTH) == 31 -> 86400f - sod
            cal.get(Calendar.MONTH) == Calendar.JANUARY && cal.get(Calendar.DAY_OF_MONTH) == 1 -> -sod
            else -> null
        }
    }

    fun active(ms: Long): Boolean { val o = offset(ms) ?: return false; return o <= LEAD_S && o > -FINALE_S }
}

private fun rgb(c: Int, out: FloatArray = FloatArray(3)): FloatArray {
    out[0] = (c shr 16 and 255) / 255f; out[1] = (c shr 8 and 255) / 255f; out[2] = (c and 255) / 255f; return out
}

// ============================================================================ music

/** The build-up fills the wall from the floor, faster and faster; the drop bursts white, then in colour. */
class BuildupDrop(g: Geometry) : Effect(g) {
    private var h = 0.1f; private var boom = 0f; private var ring = 0f; private var since = 9f
    override fun render(c: Ctx) {
        val a = c.a
        if (c.drop) { boom = 1f; ring = 0f; since = 0f; h = 0f }
        since += sdt
        val target = if (a.buildup > 0.05f) 0.2f + 0.8f * a.buildup else 0.3f + 0.6f * a.bass * c.intensity
        h += (target - h) * min(1f, sdt * (if (target > h) 2.5f else 1f))
        // snare roll: one hit per beat, then two, then four as the build-up climbs
        val sub = when { a.buildup > 0.75f -> 4f; a.buildup > 0.4f -> 2f; else -> 1f }
        val ph = (a.beatPhase * sub) % 1f
        val pulse = exp(-ph * 4f)
        val fill = 1f - boom
        if (fill > 0.01f) for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val body = smoothstep(h + 0.02f, h - 0.08f, y)
            val edge = gauss(y - h, g.yw(0.03f))
            val k = (body * (0.3f + 0.42f * pulse * (0.5f + 0.8f * a.buildup)) + edge * (0.55f + 0.45f * pulse)) * fill
            pal(c, col, r, y * 0.6f + t * 0.02f + g.dist[col] * 0.1f, k)
            if (edge > 0.1f) { val w = edge * a.buildup * 0.5f * fill; out.add(col, r, w, w, w) }
        }
        if (boom > 0f) {
            ring += sdt * 1.3f
            boom = max(0f, boom - sdt / 1.8f)
            val white = (1f - since / 0.4f).coerceIn(0f, 1f).let { it * it }
            for (col in 0 until N) for (r in 0 until g.rows) {
                val rad = g.radius[col][r]
                val k = (gauss(rad - ring, 0.09f) + 0.6f * gauss(rad - ring * 0.6f, 0.07f) + 0.25f * smoothstep(ring, 0f, rad)) * boom
                pal(c, col, r, rad * 0.8f + t * 0.1f, k * 1.3f)
                if (white > 0f) out.add(col, r, white, white * 0.95f, white * 0.9f)
            }
        }
    }
}

/** Each beat lights the next profile, from the fireplace outwards; the phrase ends with the whole wall. */
class Staircase(g: Geometry) : Effect(g) {
    private var step = 0; private var phrase = 0
    private val flash = FloatArray(N); private val hgt = FloatArray(N)
    override fun render(c: Ctx) {
        if (c.beat) {
            step = (step + 1) % 8
            when (step) {
                0 -> phrase++
                7 -> flash.fill(1f)
                else -> for (col in 0 until N) if (g.inner[col] == step - 1) flash[col] = 1f
            }
        }
        val lit = when (step) { 0 -> 0; 7 -> 6; else -> step }
        val decay = exp(-sdt * 4.5f)
        for (col in 0 until N) {
            val on = g.inner[col] < lit
            hgt[col] += ((if (on) 1.05f else 0f) - hgt[col]) * min(1f, sdt * (if (on) 9f else 4f))
            flash[col] *= decay
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val k = (0.35f + 0.65f * flash[col]) * smoothstep(hgt[col] + 0.02f, hgt[col] - 0.06f, y) * (0.75f + 0.25f * (1f - y))
                pal(c, col, r, phrase * 0.17f + g.inner[col] * 0.07f + y * 0.1f, k)
                if (flash[col] > 0.3f) { val w = (flash[col] - 0.3f) * 0.5f * k; out.add(col, r, w, w, w) }
            }
        }
    }
}

/** A ball flies from one end of the wall to the other on every beat; the outer profiles are the paddles. */
class PingPong(g: Geometry) : Effect(g) {
    private var phase = 0f; private var count = -1
    private var y0 = 0.3f; private var y1 = 0.45f; private var arc = 0.25f
    private val paddleY = floatArrayOf(0.3f, 0.3f); private val hit = FloatArray(2)
    private val buf = Frame(g.rows)
    override fun render(c: Ctx) {
        phase += c.dt * c.bpm / 60f * c.speed.coerceIn(0.5f, 2f)
        if (c.beat) phase = if (phase - floor(phase) > 0.5f) ceil(phase) else floor(phase)
        val n = floor(phase).toInt()
        if (n != count) {
            if (count >= 0) hit[if (n % 2 == 0) 0 else 1] = 1f
            count = n; y0 = y1; y1 = 0.2f + rng.nextFloat() * 0.4f; arc = 0.12f + rng.nextFloat() * 0.25f
        }
        val u = phase - n
        val toRight = n % 2 == 0
        val bx = 0.03f + 0.94f * (if (toRight) u else 1f - u)
        val by = y0 + (y1 - y0) * u + arc * sin(PIf * u)
        val target = if (toRight) 1 else 0
        paddleY[target] += (by - paddleY[target]) * min(1f, sdt * 5f)
        paddleY[1 - target] += (0.35f - paddleY[1 - target]) * min(1f, sdt)
        val decay = 0.78f.pow(sdt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        c.pal.rgb(count * 0.13f, tmp)
        for (col in 0 until N) {
            val wx = gauss(g.x[col] - bx, 0.045f); if (wx < 0.03f) continue
            for (r in 0 until g.rows) { val k = wx * gauss(g.y[r] - by, g.yw(0.035f)); if (k > 0.02f) { val o = buf.idx(col, r); for (ch in 0..2) buf.d[o + ch] = max(buf.d[o + ch], tmp[ch] * k) } }
        }
        out.copyFrom(buf)
        val hd = 0.88f.pow(sdt * 60f)
        for (s in 0..1) {
            hit[s] *= hd
            for (col in 0 until N) {
                val isPaddle = g.inner[col] == 5 && (g.side[col] > 0) == (s == 1)
                val near = g.inner[col] == 4 && (g.side[col] > 0) == (s == 1)
                if (!isPaddle && !near) continue
                for (r in 0 until g.rows) {
                    val seg = smoothstep(0.13f, 0.09f, abs(g.y[r] - paddleY[s]))
                    val k = if (isPaddle) seg * (0.3f + 0.7f * hit[s]) else hit[s] * 0.35f * gauss(g.y[r] - paddleY[s], 0.12f)
                    pal(c, col, r, 0.55f + s * 0.3f, k)
                    if (isPaddle) { val w = 0.15f * seg + 0.4f * hit[s] * seg; out.add(col, r, w, w, w) }
                }
            }
        }
    }
}

/** Thin laser beams fanning out from under the fireplace; the pattern changes every eight beats. */
class Lasers(g: Geometry) : Effect(g) {
    private val dx = Array(N) { FloatArray(g.rows) }; private val dy = Array(N) { FloatArray(g.rows) }
    private val beam = FloatArray(8); private var beats = 0; private var flash = 0f
    init { for (col in 0 until N) for (r in 0 until g.rows) { dx[col][r] = (g.x[col] - 0.5f) * g.aspect; dy[col][r] = g.y[r] + 0.15f } }
    override fun render(c: Ctx) {
        if (c.beat) { beats++; flash = 1f }
        flash *= 0.85f.pow(sdt * 60f)
        val mode = (beats / 8) % 3
        for (k in 0 until 8) beam[k] = when (mode) {
            0 -> PIf / 2f + 0.6f * sin(t * 1.1f) + (k - 3.5f) * 0.2f
            1 -> { val s = (0.35f + (k % 4) * 0.24f) * (0.7f + 0.3f * sin(t * 1.4f)); if (k < 4) PIf / 2f - s else PIf / 2f + s }
            else -> t * 0.9f + k * TAU / 8f
        }
        val env = (0.45f + 0.55f * flash) * (0.6f + 0.4f * boost(c.a.level, c.intensity))
        for (k in 0 until 8) {
            val cx = cos(beam[k]); val sy = sin(beam[k])
            c.pal.rgb(k / 16f + t * 0.04f + mode * 0.3f, tmp)
            for (col in 0 until N) for (r in 0 until g.rows) {
                val px = dx[col][r]; val py = dy[col][r]
                if (px * cx + py * sy <= 0f) continue
                var v = 0f
                if (abs(cx) > 0.05f) v = gauss(py - px / cx * sy, g.yw(0.03f))
                if (abs(sy) > 0.05f) v = max(v, 0.7f * gauss(px - py / sy * cx, 0.06f))
                if (v > 0.03f) out.addRgb(col, r, tmp, v * env)
            }
        }
        for (i in out.d.indices) out.d[i] = min(1.2f, out.d[i])
    }
}

/** Two coloured strands twist upwards on each side, faster with the bass. */
class Dna(g: Geometry) : Effect(g) {
    private var phase = 0f; private var kick = 0f
    private val ca = FloatArray(3); private val cb = FloatArray(3); private val cr = FloatArray(3)
    override fun render(c: Ctx) {
        if (c.kick) kick = 1f
        kick *= 0.9f.pow(sdt * 60f)
        phase += sdt * (1.3f + 3f * c.a.bass * c.intensity + 2f * kick)
        c.pal.rgb(t * 0.02f, ca); c.pal.rgb(t * 0.02f + 0.5f, cb); c.pal.rgb(t * 0.02f + 0.25f, cr)
        for (col in 0 until N) {
            val p = g.inner[col].toFloat()
            for (r in 0 until g.rows) {
                val ph = g.y[r] * TAU * 1.6f - phase
                val s = sin(ph); val depth = cos(ph)
                val sa = 2.5f + 2.4f * s; val sb = 2.5f - 2.4f * s
                val ka = gauss(p - sa, 0.6f) * (0.5f + 0.5f * depth)
                val kb = gauss(p - sb, 0.6f) * (0.5f - 0.5f * depth)
                val rp = ph / TAU * 5f; val rd = rp - round(rp)
                val rung = if (p > min(sa, sb) - 0.3f && p < max(sa, sb) + 0.3f) gauss(rd, 0.07f) * 0.3f else 0f
                val lift = 0.85f + 0.3f * kick
                out.addRgb(col, r, ca, ka * lift); out.addRgb(col, r, cb, kb * lift); out.addRgb(col, r, cr, rung)
            }
        }
    }
}

/** The colour follows the notes being played: each pitch class has its hue on the colour wheel. */
class NoteColors(g: Geometry) : Effect(g) {
    private val pc = FloatArray(NUM_BANDS); private val wt = FloatArray(NUM_BANDS)
    private var hue = 0.6f; private var rip = 9f; private var ripA = 0f
    private val lv = FloatArray(N); private val cols = Array(N) { FloatArray(3) }; private val ringC = FloatArray(3)
    init {
        for (b in 0 until NUM_BANDS) {
            val f = 30.0 * (16000.0 / 30.0).pow((b + 0.5) / NUM_BANDS)
            val semis = 12.0 * ln(f / 261.63) / ln(2.0)
            pc[b] = (((semis % 12.0) + 12.0) % 12.0).toFloat()
            wt[b] = if (f in 70.0..2600.0) 1f else 0.2f
        }
    }
    override fun render(c: Ctx) {
        var sx = 0f; var sy = 0f
        for (b in 0 until NUM_BANDS) { val e = c.a.bands[b] * c.a.bands[b] * wt[b]; val an = pc[b] / 12f * TAU; sx += e * cos(an); sy += e * sin(an) }
        if (sx * sx + sy * sy > 1e-4f) {
            var target = atan2(sy, sx) / TAU; if (target < 0f) target += 1f
            var d = target - hue; d -= round(d)
            hue += d * min(1f, sdt * 1.2f); hue -= floor(hue)
        }
        if (c.beat) { rip = 0f; ripA = 1f }
        rip += sdt * 1.2f; ripA *= 0.93f.pow(sdt * 60f)
        columnLevels(c, true, lv)
        for (col in 0 until N) hsv(hue + 0.05f * g.dist[col] - 0.025f, 0.85f, 1f, cols[col])
        hsv(hue + 0.5f, 0.4f, 1f, ringC)
        val wash = 0.15f + 0.35f * boost(c.a.level, c.intensity)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]
            val bar = smoothstep(lv[col] * 0.9f + 0.06f, lv[col] * 0.9f - 0.08f, y)
            out.addRgb(col, r, cols[col], wash + 0.55f * bar)
            val ring = gauss(g.radius[col][r] - rip, 0.07f) * ripA * 0.45f
            if (ring > 0.01f) out.addRgb(col, r, ringC, ring)
        }
    }
}

// ============================================================================ home & seasons

/** Sparks rise from the fireplace on the profiles next to it, cooling down as they climb. */
class Embers(g: Geometry) : Effect(g) {
    private val parts = ArrayList<FloatArray>()      // col, y, vy, heat, cool
    private var acc = 0f
    private fun spawn() {
        val u = rng.nextFloat(); val inner = if (u < 0.6f) 0 else if (u < 0.9f) 1 else 2
        val col = if (rng.nextBoolean()) 5 - inner else 6 + inner
        parts += floatArrayOf(col.toFloat(), rng.nextFloat() * 0.12f, 0.15f + rng.nextFloat() * 0.3f, 1f, 0.45f + rng.nextFloat() * 0.5f)
    }
    override fun render(c: Ctx) {
        acc += (4f + 26f * c.a.bass * c.intensity) * sdt
        if (c.kick) acc += 3f + 4f * c.intensity
        while (acc >= 1f && parts.size < 160) { spawn(); acc -= 1f }
        if (acc >= 1f) acc = 0f
        for (col in 0 until N) { val i = g.inner[col]; if (i > 2) continue
            val fl = 0.65f + 0.35f * noise3(col * 1.7f, t * 3f, 0.5f)
            for (r in 0 until g.rows) { val k = smoothstep(0.32f, 0f, g.y[r]) * fl * (0.55f - i * 0.17f); pal(c, col, r, 0.42f + 0.15f * k, k) } }
        val it = parts.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p[1] += p[2] * sdt; p[3] -= p[4] * sdt
            if (rng.nextFloat() < 0.35f * sdt) { val col = p[0].toInt(); if (g.inner[col] < 5) p[0] = (col + g.side[col]).toFloat() }
            if (p[3] <= 0f || p[1] > 1.05f) { it.remove(); continue }
            val col = p[0].toInt()
            for (r in 0 until g.rows) {
                val k = p[3] * (gauss(g.y[r] - p[1], g.yw(0.022f)) + 0.35f * gauss(g.y[r] - p[1] + 0.035f, g.yw(0.02f)))
                if (k > 0.02f) pal(c, col, r, 0.3f + 0.65f * p[3], k * 1.2f)
            }
        }
    }
}

/** Warm fireflies blink slowly here and there on a dark summer night. */
class Fireflies(g: Geometry) : Effect(g) {
    private val n = 14
    private val col = IntArray(n); private val y = FloatArray(n); private val ph = FloatArray(n); private val per = FloatArray(n); private val vy = FloatArray(n)
    private fun place(i: Int) { col[i] = rng.nextInt(N); y[i] = 0.1f + rng.nextFloat() * 0.8f; per[i] = 3f + rng.nextFloat() * 4f; vy[i] = (rng.nextFloat() - 0.5f) * 0.04f }
    init { for (i in 0 until n) { place(i); ph[i] = rng.nextFloat() } }
    override fun render(c: Ctx) {
        for (cc in 0 until N) for (r in 0 until g.rows) { val k = smoothstep(0.3f, 0f, g.y[r]) * 0.025f; out.add(cc, r, 0.2f * k, k, 0.5f * k) }
        for (i in 0 until n) {
            ph[i] += sdt / per[i]; y[i] += vy[i] * sdt
            if (ph[i] >= 1f) { ph[i] -= 1f; place(i) }
            val s = sin(PIf * ph[i]).let { it * it }
            val k = s * s * 0.85f
            for (r in 0 until g.rows) { val v = k * gauss(g.y[r] - y[i], g.yw(0.022f)); if (v > 0.01f) pal(c, col[i], r, 0.7f + 0.3f * s, v) }
        }
    }
}

/** Snow blown sideways in gusts, with a cold blue gleam each time the wind picks up. */
class Blizzard(g: Geometry) : Effect(g) {
    private val n = 48
    private val fx = FloatArray(n) { rng.nextFloat() }; private val fy = FloatArray(n) { rng.nextFloat() }; private val depth = FloatArray(n) { 0.3f + rng.nextFloat() * 0.7f }
    private var flash = 0f; private var lastFlash = -9f; private var prevGust = 0f
    override fun render(c: Ctx) {
        val gust = smoothstep(0.52f, 0.8f, noise3(t * 0.35f, 7.1f, 0.3f))
        val wind = 0.12f + 0.15f * (noise3(t * 0.2f, 1.3f, 0f) - 0.5f) + 1.1f * gust
        if (gust > 0.5f && prevGust <= 0.5f && t - lastFlash > 3f) { flash = 1f; lastFlash = t }
        prevGust = gust
        flash *= 0.9f.pow(sdt * 60f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]; val f = flash * 0.38f * (0.6f + 0.4f * y)
            out.add(col, r, 0.08f * f, 0.012f + 0.02f * gust + 0.3f * f, 0.045f + 0.06f * gust + 0.85f * f)
        }
        for (i in 0 until n) {
            fx[i] += wind * (0.35f + 0.65f * depth[i]) * 0.35f * sdt
            fy[i] -= (0.07f + 0.13f * depth[i]) * (1f + 0.8f * gust) * sdt
            if (fx[i] > 1.05f) { fx[i] -= 1.1f; fy[i] = rng.nextFloat() }
            if (fy[i] < -0.03f) { fy[i] += 1.06f; fx[i] = rng.nextFloat() }
            val b = depth[i] * 0.9f
            for (col in 0 until N) { val wx = gauss(g.x[col] - fx[i], 0.028f); if (wx < 0.05f) continue
                for (r in 0 until g.rows) { val k = b * wx * gauss(g.y[r] - fy[i], g.yw(0.018f + 0.02f * gust)); if (k > 0.02f) out.add(col, r, 0.85f * k, 0.92f * k, k) } }
        }
    }
}

/**
 * New Year's Eve: the last ten seconds before midnight count down in big digits (one digit on each side of
 * the fireplace), then fireworks.  On the night itself it follows the phone's clock; chosen by hand on any
 * other day it plays a demo of the countdown.
 */
class NewYearCountdown(g: Geometry) : Effect(g) {
    private val buf = Frame(g.rows)
    private val parts = ArrayList<FloatArray>()      // x, y, vx, vy, life, hue
    private val rockets = ArrayList<FloatArray>()    // x, y, vy, top, hue
    private var demo = 0f; private var nextRocket = 0f
    private val gold = rgb(0xFFC23D); private val red = rgb(0xFF2A1A)

    override fun render(c: Ctx) {
        val off = NewYear.offset(WallClock.now())
        val left = if (off != null && off <= NewYear.LEAD_S && off > -NewYear.FINALE_S) off
            else { demo = (demo + c.dt) % 26f; 10.999f - demo }
        if (left > 0f) countdown(left) else finale(c, -left)
    }

    private fun countdown(left: Float) {
        parts.clear(); rockets.clear(); buf.clear(); nextRocket = 0f
        val n = ceil(left).toInt().coerceIn(1, 10)
        val frac = (n - left).coerceIn(0f, 1f)
        val pulse = 0.55f + 0.45f * exp(-frac * 3.5f)
        val col = if (n <= 3) red else gold
        val ld = if (n == 10) 1 else n; val rd = if (n == 10) 0 else n
        for (cc in 0 until N) {
            val p = if (cc < 6) cc else cc - 6
            val fc = FONT_COL[p]
            val digit = DIGITS[if (cc < 6) ld else rd]
            for (r in 0 until g.rows) {
                val fy = (g.y[r] - 0.16f) / 0.72f * 7f
                val glow = 0.05f + 0.06f * (10 - n) / 10f
                if (fy < 0f || fy >= 7f) { out.addRgb(cc, r, col, glow * 0.5f); continue }
                val row = 6 - fy.toInt()
                val on = digit[row][fc] == '1'
                out.addRgb(cc, r, col, if (on) pulse else glow)
            }
        }
    }

    private fun finale(c: Ctx, since: Float) {
        val decay = 0.86f.pow(c.dt * 60f)
        for (i in buf.d.indices) buf.d[i] *= decay
        nextRocket -= c.dt
        if (nextRocket <= 0f) {
            val salvo = if (since < 1f) 3 else 1
            repeat(salvo) { rockets += floatArrayOf(g.x[rng.nextInt(N)], 0f, 0.9f + rng.nextFloat() * 0.4f, 0.5f + rng.nextFloat() * 0.38f, rng.nextFloat()) }
            nextRocket = 0.35f + rng.nextFloat() * 0.6f
        }
        val ri = rockets.iterator()
        while (ri.hasNext()) {
            val k = ri.next()
            k[1] += k[2] * c.dt
            for (cc in 0 until N) { val wx = gauss(g.x[cc] - k[0], 0.03f); if (wx < 0.05f) continue
                for (r in 0 until g.rows) { val v = wx * gauss(g.y[r] - k[1], g.yw(0.025f)); buf.add(cc, r, v, 0.75f * v, 0.45f * v) } }
            if (k[1] >= k[3]) {
                repeat(55) { val a = rng.nextFloat() * TAU; val sp = 0.2f + rng.nextFloat() * 0.45f
                    parts += floatArrayOf(k[0], k[1], cos(a) * sp * 0.55f, sin(a) * sp * 0.5f, 1f, k[4] + rng.nextFloat() * 0.12f) }
                ri.remove()
            }
        }
        val it = parts.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p[0] += p[2] * c.dt; p[1] += p[3] * c.dt; p[3] -= 0.35f * c.dt; p[4] -= c.dt * 0.6f
            if (p[4] <= 0f) { it.remove(); continue }
            c.pal.rgb(p[5], tmp)
            for (cc in 0 until N) { val wx = gauss(g.x[cc] - p[0], 0.035f); if (wx < 0.05f) continue
                for (r in 0 until g.rows) { val v = wx * gauss(g.y[r] - p[1], g.yw(0.02f)) * p[4]; if (v > 0.02f) buf.addRgb(cc, r, tmp, v) } }
        }
        val white = (1f - since / 0.4f).coerceIn(0f, 1f)
        for (i in buf.d.indices) out.d[i] = min(1.5f, buf.d[i] + white)
    }

    companion object {
        /** 5×7 digits; the six profiles of a side show the font columns 0,1,2,2,3,4. */
        private val FONT_COL = intArrayOf(0, 1, 2, 2, 3, 4)
        private val DIGITS = arrayOf(
            arrayOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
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
        /** Which font pixel lights a profile's row, for the tests: true when digit [d] has [col],[row] on. */
        fun pixel(d: Int, col: Int, row: Int) = DIGITS[d][row][FONT_COL[col]] == '1'
    }
}

/** The Romanian flag waving on both sides of the fireplace (1 December). */
class Tricolor(g: Geometry) : Effect(g) {
    private val blue = rgb(0x002B7F); private val yellow = rgb(0xFCD116); private val red = rgb(0xCE1126)
    override fun render(c: Ctx) {
        for (col in 0 until N) {
            val p = if (col < 6) col else col - 6
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val u = (p + 0.5f) / 6f + 0.09f * sin(y * 4.5f + t * 2.2f - p * 0.8f)
                val wb = smoothstep(0.37f, 0.30f, u); val wr = smoothstep(0.63f, 0.70f, u); val wy = (1f - wb - wr).coerceAtLeast(0f)
                val shade = 0.62f + 0.38f * (0.5f + 0.5f * sin(p * 0.9f - t * 2.2f + y * 3f))
                for (ch in 0..2) out.d[out.idx(col, r) + ch] = (blue[ch] * wb * 1.6f + yellow[ch] * wy + red[ch] * wr) * shade
            }
        }
    }
}

/** Pumpkin orange flickering low, purple fog drifting above, and now and then a ghostly flash. */
class Halloween(g: Geometry) : Effect(g) {
    private var next = 6f; private var flashAt = -9f
    override fun render(c: Ctx) {
        if (t > next) { flashAt = t; next = t + 7f + rng.nextFloat() * 8f }
        val since = t - flashAt
        val fl = 0.5f * exp(-since * 11f) + (if (since > 0.24f) 0.4f * exp(-(since - 0.24f) * 8f) else 0f)      // two strokes, each dying away
        for (col in 0 until N) {
            val flick = 0.6f + 0.4f * noise3(col * 1.7f, t * 4f, 0f)
            for (r in 0 until g.rows) {
                val y = g.y[r]
                val fog = fbm(g.x[col] * 2f + t * 0.1f, y * 2.5f - t * 0.06f, t * 0.1f).let { smoothstep(0.35f, 0.75f, it) } * (0.3f + 0.7f * y) * 0.7f
                val pump = smoothstep(0.6f, 0f, y) * flick * (0.9f - 0.3f * g.dist[col])
                out.set(col, r, pump + 0.45f * fog + 0.7f * fl, 0.36f * pump + 0.5f * fl, fog + fl)
            }
        }
    }
}

/** Pastel flowers opening across the wall above a strip of spring grass (Easter). */
class Easter(g: Geometry) : Effect(g) {
    private val pastels = arrayOf(rgb(0xFF99BF), rgb(0xBF99FF), rgb(0x8CFFCC), rgb(0xFFEB8C), rgb(0x8CCCFF), rgb(0xFFBF8C))
    private val blooms = ArrayList<FloatArray>()     // x, y, age, life, colour, size
    private var next = 0f
    override fun render(c: Ctx) {
        next -= sdt
        if (next <= 0f && blooms.size < 8) {
            blooms += floatArrayOf(g.x[rng.nextInt(N)], 0.3f + rng.nextFloat() * 0.6f, 0f, 4f + rng.nextFloat() * 3f, rng.nextInt(pastels.size).toFloat(), 0.26f + rng.nextFloat() * 0.18f)
            next = 0.7f + rng.nextFloat() * 0.8f
        }
        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = g.y[r]; val grass = smoothstep(0.25f, 0f, y) * (0.3f + 0.08f * sin(t * 1.5f + col))
            out.set(col, r, 0.05f + 0.25f * grass, 0.04f + 0.6f * grass, 0.06f + 0.25f * grass)
        }
        val it = blooms.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b[2] += sdt
            if (b[2] >= b[3]) { it.remove(); continue }
            val u = b[2] / b[3]
            val life = sin(PIf * u); val rad = b[5] * (0.35f + 0.65f * smoothstep(0f, 0.45f, u))
            val col0 = pastels[b[4].toInt()]
            for (col in 0 until N) { val dx = (g.x[col] - b[0]) * g.aspect; if (abs(dx) > rad * 2.2f) continue
                for (r in 0 until g.rows) {
                    val dy = g.y[r] - b[1]; val d = sqrt(dx * dx + dy * dy)
                    val petals = 0.8f + 0.2f * cos(5f * atan2(dy, dx) + t * 0.3f)
                    val k = smoothstep(rad * petals, rad * petals * 0.4f, d) * life
                    val core = gauss(d, rad * 0.25f) * life * 0.6f
                    if (k > 0.01f) out.addRgb(col, r, col0, k * 0.9f)
                    if (core > 0.01f) out.add(col, r, core, 0.85f * core, 0.3f * core)
                }
            }
        }
    }
}

object SeasonEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("buildup_drop", "Build-up & Drop", "music", "club", setOf("build", "peak")) { BuildupDrop(it) },
        EffectInfo("staircase", "Scara", "music", "festival", setOf("groove", "build")) { Staircase(it) },
        EffectInfo("ping_pong", "Ping-pong", "music", "neon", setOf("groove")) { PingPong(it) },
        EffectInfo("lasers", "Lasere", "music", "techno", setOf("groove", "peak")) { Lasers(it) },
        EffectInfo("dna", "ADN", "music", "aurora", setOf("calm", "groove")) { Dna(it) },
        EffectInfo("note_colors", "Culorile notelor", "music", "mono", setOf("calm", "groove")) { NoteColors(it) },
        EffectInfo("embers", "Jar din șemineu", "special", "fire", setOf("calm", "groove")) { Embers(it) },
        EffectInfo("new_year", "Revelion", "special", "festival") { NewYearCountdown(it) },
        EffectInfo("fireflies", "Licurici", "ambient", "warm") { Fireflies(it) },
        EffectInfo("blizzard", "Viscol la Moieciu", "ambient", "ice") { Blizzard(it) },
        EffectInfo("tricolor", "Tricolor", "ambient", "mono") { Tricolor(it) },
        EffectInfo("halloween", "Halloween", "ambient", "mono") { Halloween(it) },
        EffectInfo("easter", "Paște", "ambient", "candy") { Easter(it) },
    )
}
