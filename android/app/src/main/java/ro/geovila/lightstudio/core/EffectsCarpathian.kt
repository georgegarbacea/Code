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
private const val N = NUM_PROFILES

/**
 * The Carpathian Collection: ten quiet pictures of the mountains around the house.  They are not driven by the beat;
 * the music only makes them breathe a little.  Everything moves through noise that never returns to the same place, so
 * there is no loop to notice, and every scene keeps its own natural colours.
 */
abstract class CarpathianEffect(g: Geometry, seed: Int) : GeoEffect(g, seed) {
    /** 0.9…1.1: how much the room's sound lifts the scene. */
    protected var life = 1f
    /** Every run starts somewhere else in the noise. */
    protected val off = rng.nextFloat() * 400f
    protected fun feel(c: Ctx) { listen(c); life = 0.94f + 0.16f * levelS }
    protected fun put(col: Int, r: Int, c0: FloatArray, k: Float) { if (k > 0.002f) out.addRgb(col, r, c0, k) }
    protected fun mix(a: FloatArray, b: FloatArray, k: Float, o: FloatArray): FloatArray { val q = k.coerceIn(0f, 1f); for (i in 0..2) o[i] = a[i] + (b[i] - a[i]) * q; return o }
    protected fun rgb(h: Int) = floatArrayOf((h shr 16 and 255) / 255f, (h shr 8 and 255) / 255f, (h and 255) / 255f)
    protected val m1 = FloatArray(3)
    /** A soft spot of light anywhere on the wall, also between two profiles. */
    protected fun spot(x: Float, y: Float, sx: Float, sy: Float, col: FloatArray, k: Float) {
        if (k <= 0.004f) return
        for (cc in 0 until N) {
            val dx = (X[cc] - x) / sx; if (dx > 2.6f || dx < -2.6f) continue
            val kx = k * exp(-dx * dx)
            for (r in 0 until g.rows) { val dy = (Y[r] - y) / sy; if (dy < 2.6f && dy > -2.6f) out.addRgb(cc, r, col, kx * exp(-dy * dy)) }
        }
    }
    /** A mountain skyline, the same one every time. */
    protected fun ridge(x: Float, seed: Float, scale: Float) = fbm(x * scale, seed, 3.7f, 3)
}

/** 1 · Light through the leaves: layers of green in the wind and gold where the sun gets through. */
class ForestCanopy(g: Geometry) : CarpathianEffect(g, 101) {
    private val deep = rgb(0x0A3A18); private val leaf = rgb(0x2E9A3A); private val fresh = rgb(0x9AD050); private val sun = rgb(0xFFDC8A)
    private var wind = 0f
    override fun render(c: Ctx) {
        feel(c)
        val gust = noise3(t * 0.06f, off, 0f)                       // calm air, then a breeze
        wind += sdt * (3f + 16f * gust * gust)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val x = X[col]; val y = Y[r]
            val sway = 7f * (noise3(x * 0.008f + 3f, y * 0.012f, t * 0.35f) - 0.5f) * (0.4f + gust)
            val far = fbm((x + wind * 0.4f) * 0.011f, (y + sway) * 0.02f + off, t * 0.05f, 3)
            val near = fbm((x + wind + sway * 2f) * 0.02f, (y + sway) * 0.034f, t * 0.09f + off, 2)
            val open = smoothstep(0.52f, 0.72f, far * 0.6f + near * 0.4f)
            mix(deep, leaf, smoothstep(0.25f, 0.6f, near), m1); mix(m1, fresh, smoothstep(0.55f, 0.8f, far) * 0.7f, m1)
            put(col, r, m1, (0.42f + 0.4f * near) * life)
            // slanted shafts of sun, wandering slowly, strongest where the crown is open
            val shaft = smoothstep(0.5f, 0.82f, noise3((x - y * 0.55f) * 0.014f + t * 0.012f, off * 0.3f, t * 0.03f))
            put(col, r, sun, shaft * (0.18f + 0.75f * open) * (0.45f + 0.55f * y / 140f) * life)
        }
    }
}

/** 2 · Fog lying in the valley: banks at different depths slide past the dark line of the firs. */
class CarpathianMist(g: Geometry) : CarpathianEffect(g, 102) {
    private val night = rgb(0x16364A); private val fog = rgb(0xA8C4D0); private val glow = rgb(0xFFE2C0); private val fir = rgb(0x0C3028)
    override fun render(c: Ctx) {
        feel(c)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val x = X[col]; val y = Y[r]
            put(col, r, night, 0.34f + 0.18f * y / 140f)
            put(col, r, glow, 0.13f * smoothstep(70f, 150f, y) * (0.6f + 0.8f * noise3(x * 0.006f, t * 0.02f, off)))
            val firs = 26f + 46f * ridge(x, 11f, 0.021f)
            val tree = smoothstep(firs + 7f, firs - 7f, y)
            for (ch in 0..2) { val i = out.idx(col, r) + ch; out.d[i] += (fir[ch] * 0.5f - out.d[i]) * tree * 0.8f }
            // three banks: the near one is faster, lower and denser
            var k = 0f
            for (l in 0..2) {
                val h = 24f + 34f * l + 9f * (noise3(t * 0.03f, l * 7f + off, 1f) - 0.5f)
                val drift = t * (5.5f - 1.6f * l)
                val den = fbm((x + drift) * 0.0085f, y * 0.022f + l * 9f, t * 0.035f + off + l * 20f, 3)
                k += smoothstep(0.38f, 0.75f, den) * exp(-((y - h) * (y - h)) / (2f * 24f * 24f)) * (0.72f - 0.14f * l)
            }
            put(col, r, fog, min(0.95f, k) * life)
        }
    }
}

/** 3 · A bed of embers: it breathes, cracks open here and there, and now and then lets a spark go. */
class LivingEmbers(g: Geometry) : CarpathianEffect(g, 103) {
    private val coal = rgb(0x7A1400); private val red = rgb(0xF03A08); private val orange = rgb(0xFF8A20); private val hot = rgb(0xFFD890)
    private class Spark(var x: Float, var y: Float, var v: Float, var age: Float, val life: Float, val s: Float)
    private val sparks = ArrayList<Spark>()
    private var next = 1f
    override fun render(c: Ctx) {
        feel(c)
        for (col in 0 until N) {
            val x = X[col]
            val bed = 34f + 30f * fbm(x * 0.012f, t * 0.03f, off, 2) + 10f * levelS
            for (r in 0 until g.rows) {
                val y = Y[r]
                val slow = fbm(x * 0.013f, y * 0.03f, t * 0.10f + off, 3)
                val crack = 1f - abs(2f * fbm(x * 0.022f + off, y * 0.05f, t * 0.055f, 2) - 1f)
                val body = smoothstep(bed + 34f, bed - 22f, y)
                val heat = body * (0.35f + 0.9f * slow) * life
                mix(coal, red, heat * 1.6f, m1); mix(m1, orange, (heat - 0.45f) * 2.2f, m1)
                put(col, r, m1, 0.14f + 0.86f * heat)
                put(col, r, hot, body * smoothstep(0.86f, 0.99f, crack) * smoothstep(0.42f, 0.62f, slow) * 0.65f)
                // the warm air above: a faint moving glow up to the top
                put(col, r, red, 0.2f * (1f - body) * smoothstep(0.3f, 0.7f, noise3(x * 0.009f, y * 0.012f - t * 0.16f, off)) * (1f - y / 190f))
            }
        }
        next -= sdt
        if (next <= 0f && sparks.size < 12) { next = 0.35f + rng.nextFloat() * 1.8f
            sparks += Spark(X[rng.nextInt(N)] + (rng.nextFloat() - 0.5f) * 20f, 26f + rng.nextFloat() * 18f, 13f + rng.nextFloat() * 20f, 0f, 3f + rng.nextFloat() * 3.4f, rng.nextFloat() * 50f) }
        val it = sparks.iterator()
        while (it.hasNext()) { val s = it.next(); s.age += sdt; if (s.age > s.life) { it.remove(); continue }
            s.y += s.v * sdt; s.x += sdt * 26f * (noise3(s.s, s.age * 0.7f, off) - 0.5f)
            val q = s.age / s.life
            mix(hot, red, q * 1.2f, m1); spot(s.x, s.y, 14f, 4.2f, m1, smoothstep(0f, 0.12f, q) * (1f - q) * (0.75f + 0.25f * sin(s.age * 9f + s.s))) }
    }
}

/** 4 · Rain on the window in the evening: drops run down, stop, run on; the lights outside are out of focus. */
class RainyEvening(g: Geometry) : CarpathianEffect(g, 104) {
    private val dusk = rgb(0x1C3E66); private val water = rgb(0xBFE4FF); private val lamp = rgb(0xFFB050); private val rose = rgb(0xE07858)
    private class Drop(var y: Float, var v: Float, var wait: Float, val s: Float, var size: Float)
    private val drops = List(N) { col -> List(3) { k -> Drop(150f + 90f * k + rng.nextFloat() * 80f, 0f, 0f, col * 3.1f + k * 17f, 0.6f + 0.4f * rng.nextFloat()) } }
    override fun render(c: Ctx) {
        feel(c)
        val heavy = 0.5f + 0.9f * noise3(t * 0.03f, off, 5f)        // the rain comes and goes
        for (col in 0 until N) for (r in 0 until g.rows) {
            val x = X[col]; val y = Y[r]
            val sheet = fbm(x * 0.01f, y * 0.012f + t * 0.10f, t * 0.05f + off, 2)
            put(col, r, dusk, (0.26f + 0.44f * sheet) * life)
        }
        // three far lights, never quite still
        for (i in 0..3) {
            val x = -190f + 125f * i + 26f * (noise3(t * 0.02f, i * 4f, off) - 0.5f); val y = 34f + 30f * noise3(i * 3f, off, t * 0.015f)
            spot(x, y, 34f, 19f, if (i % 2 == 0) lamp else rose, 0.85f * (0.7f + 0.5f * noise3(t * 0.25f, i * 9f, off)))
        }
        for (col in 0 until N) for (d in drops[col]) {
            // a drop hangs, gathers weight and lets go
            val pull = 16f + 62f * noise3(d.s, t * 0.35f, off)
            val go = if (noise3(d.s + 40f, t * 0.5f, off) > 0.4f) pull * heavy else 3f
            d.v += (go - d.v) * min(1f, sdt * 3f); d.y -= d.v * sdt
            if (d.y < -40f - d.v * 1.2f) { d.y = 150f + rng.nextFloat() * 120f / heavy; d.v = 8f; d.size = 0.5f + 0.5f * rng.nextFloat() }
            val tail = 7f + d.v * 0.4f
            for (r in 0 until g.rows) { val dy = Y[r] - d.y
                if (dy > -14f && dy < tail * 3f) out.addRgb(col, r, water, 0.85f * d.size * (if (dy < 0f) exp(-dy * dy / 40f) else exp(-dy / tail))) }
        }
    }
}

/** 5 · The night over the ridge: a band of milky light, stars that breathe one by one, a lit window in the valley. */
class CarpathianNight(g: Geometry) : CarpathianEffect(g, 105) {
    private val sky = rgb(0x10205C); private val milk = rgb(0x8A8CE8); private val star = rgb(0xF4F6FF); private val warm = rgb(0xFFA040); private val moon = rgb(0xCFE0FF)
    private val stars = List(46) { floatArrayOf(rng.nextInt(N).toFloat(), rng.nextFloat(), rng.nextFloat() * 90f, 0.4f + rng.nextFloat() * 0.6f, 0.05f + 0.12f * rng.nextFloat()) }
    private var shoot = -1f; private var sx = 0f; private var sy = 0f; private var dir = 1f; private var wait = 18f
    override fun render(c: Ctx) {
        feel(c)
        val mx = 170f * sin(t * TAU / 900f + off); val my = 104f + 14f * cos(t * TAU / 900f + off)
        for (col in 0 until N) {
            val x = X[col]; val hill = 14f + 40f * ridge(x, 4f, 0.012f)
            for (r in 0 until g.rows) {
                val y = Y[r]; val up = smoothstep(hill - 5f, hill + 9f, y)
                put(col, r, sky, (0.42f + 0.3f * y / 140f) * up + 0.1f)
                val band = (y - 84f - x * 0.13f + 26f * (noise3(x * 0.007f, t * 0.01f, off) - 0.5f)) / 30f
                put(col, r, milk, up * exp(-band * band) * (0.12f + 0.55f * smoothstep(0.35f, 0.75f, fbm(x * 0.013f + t * 0.006f, y * 0.022f, off + t * 0.012f, 3))) * life)
                val d = sqrt((x - mx) * (x - mx) + (y - my) * (y - my)); put(col, r, moon, up * 0.4f * exp(-d / 34f))
            }
        }
        for (s in stars) {
            val col = s[0].toInt(); val y = 34f + 104f * s[1]
            val tw = smoothstep(0.36f, 0.86f, noise3(t * s[4] * 3f, s[2], off))
            val r = (y / 140f * g.rows).toInt().coerceIn(0, g.rows - 1)
            if (y > 18f + 40f * ridge(X[col], 4f, 0.012f)) out.addRgb(col, r, star, s[3] * tw * 0.95f)
        }
        // two windows that stay lit most of the night
        for (i in 0..1) { val k = smoothstep(0.25f, 0.4f, noise3(t * 0.02f, i * 31f, off)); spot(if (i == 0) -157.5f else 127.5f, 11f, 12f, 5f, warm, 0.8f * k * (0.9f + 0.1f * noise3(t * 2f, i * 5f, off))) }
        wait -= sdt
        if (wait <= 0f && shoot < 0f) { shoot = 0f; wait = 35f + rng.nextFloat() * 70f; dir = if (rng.nextBoolean()) 1f else -1f; sx = -dir * (60f + rng.nextFloat() * 120f); sy = 116f + rng.nextFloat() * 18f }
        if (shoot >= 0f) { shoot += sdt / 1.6f
            for (k in 0..5) { val q = shoot - k * 0.05f; if (q in 0f..1f) spot(sx + dir * 170f * q, sy - 40f * q, 15f, 4f, star, smoothstep(0f, 0.18f, q) * (1f - q) * (0.85f - 0.12f * k)) }
            if (shoot > 1.3f) shoot = -1f }
    }
}

/** 6 · Sunrise behind the mountains: ten minutes from the blue hour to gold, and as gently back. */
class MountainSunrise(g: Geometry) : CarpathianEffect(g, 106) {
    private val blue = rgb(0x1A2A78); private val rose = rgb(0xD8506C); private val gold = rgb(0xFF9A30); private val light = rgb(0xFFE6B8); private val hillC = rgb(0x2A1C4A)
    override fun render(c: Ctx) {
        feel(c)
        // it begins with the first colour already in the sky, so the scene is never an empty dark wall
        val p = 0.5f - 0.5f * cos(TAU * (t / 600f + 0.11f))
        val sunY = -24f + 118f * p; val sunX = -30f + 60f * noise3(off, 1f, 1f)
        for (col in 0 until N) {
            val x = X[col]; val hill = 20f + 44f * ridge(x, 8f, 0.0125f)
            for (r in 0 until g.rows) {
                val y = Y[r]; val h = (y - 20f) / 120f
                mix(gold, rose, h * 2.1f - 0.5f * p, m1); mix(m1, blue, (h - 0.25f - 0.75f * p) * 1.7f, m1)
                val d = sqrt((x - sunX) * (x - sunX) * 0.5f + (y - sunY) * (y - sunY))
                val streak = smoothstep(0.42f, 0.72f, fbm((x + t * 1.6f) * 0.007f, y * 0.045f, off + t * 0.012f, 3))
                val skyK = (0.36f + 0.4f * p) * (0.8f + 0.4f * streak)
                val behind = smoothstep(hill - 6f, hill + 8f, y)
                put(col, r, m1, skyK * behind * life)
                put(col, r, light, behind * (0.2f + 0.45f * p) * exp(-d / (24f + 26f * p)) * life)
                put(col, r, gold, behind * streak * 0.3f * p * exp(-abs(y - sunY) / 60f))
                // the slopes: violet at first, their edge catching the light later
                put(col, r, hillC, (1f - behind) * (0.75f + 0.5f * p))
                put(col, r, gold, 0.55f * p * exp(-(y - hill) * (y - hill) / 60f))
            }
        }
    }
}

/** 7 · Snow over GeoVila: three depths of flakes, each on its own path, and the warm light of the house below. */
class GeoVilaSnowfall(g: Geometry) : CarpathianEffect(g, 107) {
    private val air = rgb(0x2A4A86); private val flake = rgb(0xF2F8FF); private val home = rgb(0xFFB868)
    private class F(var x: Float, var y: Float, val z: Float, val s: Float)
    private val flakes = List(44) { F(-230f + 460f * rng.nextFloat(), 150f * rng.nextFloat(), rng.nextFloat(), rng.nextFloat() * 200f) }
    override fun render(c: Ctx) {
        feel(c)
        val wind = 26f * (noise3(t * 0.04f, off, 2f) - 0.5f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val x = X[col]; val y = Y[r]
            put(col, r, air, (0.36f + 0.3f * fbm(x * 0.007f - t * 0.015f, y * 0.012f, off + t * 0.02f, 2)) * life)
            put(col, r, home, 0.9f * exp(-y / 34f) * exp(-(abs(x) - 60f) / 95f) * (0.9f + 0.12f * noise3(t * 0.4f, off, 7f)))
            // the drift at the foot of the wall
            val drift = 7f + 9f * ridge(x, 21f, 0.02f); put(col, r, flake, 0.2f * smoothstep(drift + 5f, drift - 5f, y))
        }
        for (f in flakes) {
            f.y -= sdt * (7f + 15f * f.z)
            f.x += sdt * (wind * (0.4f + f.z) + 24f * (noise3(f.s, t * 0.22f, off) - 0.5f))
            if (f.y < -8f) { f.y = 148f + 14f * rng.nextFloat(); f.x = -230f + 460f * rng.nextFloat() }
            if (f.x < -240f) f.x += 480f else if (f.x > 240f) f.x -= 480f
            spot(f.x, f.y, 13f + 3f * f.z, 2.6f + 2.4f * f.z, flake, 0.3f + 0.65f * f.z)
        }
    }
}

/** 8 · A lake under the peaks: slow bands of light on the water, glints that open and close, sky above. */
class AlpineLake(g: Geometry) : CarpathianEffect(g, 108) {
    private val deep = rgb(0x04505E); private val teal = rgb(0x18B0A8); private val pale = rgb(0xB8F4E8); private val skyC = rgb(0x5AA8E8); private val snowC = rgb(0xF0F8FF)
    override fun render(c: Ctx) {
        feel(c)
        for (col in 0 until N) {
            val x = X[col]; val peak = 92f + 36f * ridge(x, 15f, 0.013f)
            for (r in 0 until g.rows) {
                val y = Y[r]
                if (y > 84f) {
                    val rock = smoothstep(peak + 5f, peak - 5f, y)
                    put(col, r, skyC, (1f - rock) * (0.42f + 0.25f * fbm((x + t * 1.8f) * 0.008f, y * 0.02f, off, 2)))
                    put(col, r, snowC, rock * 0.5f * smoothstep(84f, peak, y) * life); put(col, r, deep, rock * 0.45f)
                }
                val w = smoothstep(90f, 80f, y); if (w <= 0f) continue
                val near = 1f - y / 90f                              // waves grow towards the shore
                val swell = fbm(x * 0.006f + t * 0.03f, y * (0.05f - 0.022f * near) + t * 0.11f, off, 3)
                val cross = fbm(x * 0.013f - t * 0.045f, y * 0.06f - t * 0.05f, off + 50f, 2)
                val v = swell * 0.62f + cross * 0.38f
                mix(deep, teal, smoothstep(0.32f, 0.62f, v), m1); put(col, r, m1, w * (0.62f + 0.3f * v) * life)
                put(col, r, pale, w * 0.6f * smoothstep(0.6f, 0.74f, v))
                val glint = noise3(x * 0.05f, y * 0.13f + t * 0.12f, t * 0.42f + off)
                put(col, r, snowC, w * 0.8f * smoothstep(0.8f, 0.93f, glint) * smoothstep(0.45f, 0.6f, v))
            }
        }
    }
}

/** 9 · Fireflies at the edge of the forest: each has its own rhythm, but neighbours slowly fall into step and out again. */
class CarpathianFireflies(g: Geometry) : CarpathianEffect(g, 109) {
    private val dark = rgb(0x0C3A26); private val dusk = rgb(0x18406A); private val fly = rgb(0xE8FF7A); private val amber = rgb(0xFFC850)
    private class Fly(val s: Float, var ph: Float, val w: Float, var x: Float = 0f, var y: Float = 0f)
    private val flies = List(17) { Fly(rng.nextFloat() * 300f, rng.nextFloat(), 0.16f + 0.1f * rng.nextFloat()) }
    override fun render(c: Ctx) {
        feel(c)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val x = X[col]; val y = Y[r]
            put(col, r, dark, 0.4f + 0.55f * fbm(x * 0.012f, y * 0.02f, t * 0.03f + off, 2) * (1f - y / 220f))
            put(col, r, dusk, 0.5f * smoothstep(50f, 145f, y))
        }
        for (f in flies) {
            f.x = 520f * (noise3(f.s, t * 0.045f, 1f + off) - 0.5f); f.y = 8f + 122f * noise3(f.s + 90f, t * 0.06f, 2f + off)
        }
        for (f in flies) {
            var pull = 0f; var n = 0
            for (o in flies) if (o !== f) { val dx = o.x - f.x; val dy = o.y - f.y; if (dx * dx + dy * dy < 4900f) { pull += sin((o.ph - f.ph) * TAU); n++ } }
            f.ph += sdt * (f.w + (if (n > 0) 0.05f * pull / n else 0f)); f.ph -= floor(f.ph)
            // quick to light up, slow to fade, dark for half of the time
            val k = if (f.ph < 0.14f) smoothstep(0f, 0.14f, f.ph) else exp(-(f.ph - 0.14f) * 7f)
            mix(amber, fly, noise3(f.s, 5f, 5f) * 1.4f - 0.2f, m1)
            spot(f.x, f.y, 15f, 4.4f, m1, 0.95f * k * life); spot(f.x, f.y, 34f, 17f, m1, 0.26f * k)
        }
    }
}

/** 10 · Through the clouds: big soft shapes open from the middle and pass by, lit from behind by a low sun. */
class CloudJourney(g: Geometry) : CarpathianEffect(g, 110) {
    private val sky = rgb(0x2E5CC0); private val shade = rgb(0x6A64B8); private val cloud = rgb(0xF4E6F0); private val lit = rgb(0xFFC48C)
    override fun render(c: Ctx) {
        feel(c)
        val turn = 0.5f * (noise3(t * 0.012f, off, 3f) - 0.5f)
        for (col in 0 until N) for (r in 0 until g.rows) {
            val dx = X[col]; val dy = Y[r] - 62f
            val x = dx * cos(turn) - dy * sin(turn); val y = dx * sin(turn) + dy * cos(turn)
            // two layers of cloud growing towards the viewer; while one is about to leave, the other has taken over
            var dens = 0f; var w = 0f
            for (l in 0..1) {
                val q = (t / 46f + l * 0.5f) % 1f; val gen = floor(t / 46f + l * 0.5f)
                val s = 2.1f - 1.45f * q; val k = sin(q * PI.toFloat()); val kk = k * k
                dens += kk * fbm(x * 0.0085f * s + gen * 13.7f + off, y * 0.0165f * s + l * 31f, t * 0.018f + gen * 5f, 4); w += kk
            }
            dens /= max(0.2f, w)
            val body = smoothstep(0.42f, 0.66f, dens)
            val sun = 0.35f + 0.65f * smoothstep(-70f, 80f, -dy)                    // it stands low
            mix(sky, shade, smoothstep(0.36f, 0.5f, dens), m1); mix(m1, cloud, smoothstep(0.5f, 0.72f, dens), m1)
            mix(m1, lit, (1f - abs(2f * body - 1f)) * sun + 0.3f * body * sun, m1)
            put(col, r, m1, (0.46f + 0.26f * body - 0.08f * dy / 140f) * life)
        }
    }
}

object CarpathianEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("carp_canopy", "Forest Canopy", "carpathian", "forestgreen", setOf("calm")) { ForestCanopy(it) },
        EffectInfo("carp_mist", "Carpathian Mist", "carpathian", "arctic", setOf("calm")) { CarpathianMist(it) },
        EffectInfo("carp_embers", "Living Embers", "carpathian", "fireplace", setOf("calm")) { LivingEmbers(it) },
        EffectInfo("carp_rain", "Rainy Evening", "carpathian", "midnight", setOf("calm")) { RainyEvening(it) },
        EffectInfo("carp_night", "Carpathian Night", "carpathian", "midnight", setOf("calm")) { CarpathianNight(it) },
        EffectInfo("carp_sunrise", "Mountain Sunrise", "carpathian", "carpsunset", setOf("calm")) { MountainSunrise(it) },
        EffectInfo("carp_snow", "Snowfall at GeoVila", "carpathian", "arctic", setOf("calm")) { GeoVilaSnowfall(it) },
        EffectInfo("carp_lake", "Alpine Lake", "carpathian", "emerald", setOf("calm")) { AlpineLake(it) },
        EffectInfo("carp_fireflies", "Fireflies", "carpathian", "forestgreen", setOf("calm")) { CarpathianFireflies(it) },
        EffectInfo("carp_clouds", "Cloud Journey", "carpathian", "champagne", setOf("calm")) { CloudJourney(it) },
    )
}
