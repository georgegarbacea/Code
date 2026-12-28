package ro.geovila.lightstudio.core

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/** Colour gradient sampled through a 256-entry table. */
class Palette(val id: String, val name: String, stops: IntArray, val cyclic: Boolean) {
    val lut = FloatArray(256 * 3)
    val stopsRgb = stops

    init {
        val n = stops.size
        for (i in 0 until 256) {
            val p = i / 255f * (n - 1)
            val a = p.toInt().coerceAtMost(n - 2).coerceAtLeast(0)
            val w = p - a
            for (ch in 0..2) {
                val sh = 16 - ch * 8
                val c0 = (stops[a] shr sh and 0xFF) / 255f
                val c1 = (stops[minOf(a + 1, n - 1)] shr sh and 0xFF) / 255f
                lut[i * 3 + ch] = c0 + (c1 - c0) * w
            }
        }
    }

    fun index(v: Float): Int {
        val x = if (cyclic) v - floor(v) else v.coerceIn(0f, 1f)
        return (x * 255f).toInt().coerceIn(0, 255) * 3
    }

    /** The same colours, begun at another place. */
    fun turned(by: Float): Palette { val p = Palette(id, name, stopsRgb, cyclic); for (i in 0 until 256) { val o = index(i / 255f + by); for (ch in 0..2) p.lut[i * 3 + ch] = lut[o + ch] }; return p }

    fun rgb(v: Float, out: FloatArray = FloatArray(3)): FloatArray {
        val i = index(v); out[0] = lut[i]; out[1] = lut[i + 1]; out[2] = lut[i + 2]; return out
    }

    companion object {
        private fun p(id: String, name: String, cyclic: Boolean, vararg s: Int) = Palette(id, name, s, cyclic)
        val ALL: List<Palette> = listOf(
            p("neon", "Neon", true, 0xff00e6, 0x7a00ff, 0x00d5ff, 0x00ffa2, 0xff00e6),
            p("rainbow", "Curcubeu", true, 0xff0000, 0xff8800, 0xffee00, 0x00ff44, 0x00aaff, 0x5500ff, 0xff00aa, 0xff0000),
            p("club", "Club", true, 0xff0055, 0xff00d4, 0x2200ff, 0x00c8ff, 0xff0055),
            p("festival", "Festival", true, 0xff2a00, 0xffcc00, 0x00ff88, 0x00b3ff, 0xc800ff, 0xff2a00),
            p("techno", "Techno", true, 0x0011ff, 0x00e5ff, 0xffffff, 0x00e5ff, 0x0011ff),
            p("house", "House", true, 0xff6a00, 0xff0080, 0x8a2be2, 0x00bfff, 0xff6a00),
            p("chill", "Chill", true, 0x1a2a6c, 0x2a9d8f, 0x8ecae6, 0xb388eb, 0x1a2a6c),
            p("elegant", "Elegant", true, 0x2b1300, 0xa0522d, 0xffb347, 0xffe8c2, 0xffb347, 0x2b1300),
            p("fire", "Foc", false, 0x000000, 0x5a0000, 0xe01e00, 0xff7a00, 0xffd34d, 0xfff6d8),
            p("ice", "Gheață", false, 0x000814, 0x003566, 0x00b4d8, 0xcaf0f8, 0xffffff),
            p("ocean", "Ocean", true, 0x001427, 0x003f5c, 0x0077b6, 0x00b4d8, 0x90e0ef, 0x003f5c),
            p("aurora", "Aurora", true, 0x00ff9c, 0x00c3ff, 0x5a00ff, 0xc800ff, 0x00ff9c),
            p("sunset", "Apus", false, 0x2d0b4e, 0x8e1e6e, 0xff3d3d, 0xff8c1a, 0xffd166),
            p("golden", "Golden Hour", false, 0x3a1500, 0xc8641e, 0xffae42, 0xffd98a, 0xfff1d0),
            p("lava", "Lavă", true, 0x120000, 0x7a0000, 0xff2200, 0xff9500, 0x7a0000),
            p("royal", "Regal", true, 0x1a0033, 0x4b0082, 0x9b30ff, 0xffd700, 0x4b0082),
            p("candy", "Pastel", true, 0xff5e8a, 0xffb3c6, 0xa0e7e5, 0xb4f8c8, 0xfbe7c6, 0xff5e8a),
            p("tears", "Lacrimi", false, 0x020814, 0x123a8a, 0x3d7dff, 0x9fd0ff, 0xf4fbff),
            p("party", "Aniversare", true, 0xff3ea5, 0xffd23f, 0x3ec7ff, 0x9b5cff, 0x4dff88, 0xff3ea5),
            p("glow", "Fluorescent", true, 0x39ff14, 0x00f0ff, 0xbc13fe, 0xff10f0, 0xff5f1f, 0xfff01f, 0x39ff14),
            p("synth", "Retro '80", true, 0xff2975, 0xf222ff, 0x8c1eff, 0x00e5ff, 0xff901f, 0xff2975),
            p("disc", "Disc retro", true, 0xff3070, 0xff30c0, 0xc840ff, 0x7a3cff, 0x4a58e0, 0x9a3cff, 0xff3070),
            p("cosmos", "Cosmos", true, 0x5a22c8, 0x8a3ff0, 0xff4fd8, 0x35c9ff, 0xfff2b0, 0x5a22c8),
            p("xmas", "Crăciun", true, 0xe01020, 0xffc040, 0x10a040, 0xfff0d8, 0xe01020),
            p("warm", "Alb cald", false, 0x401a00, 0xff9a3c, 0xffd5a0, 0xfff4e0),
            p("mono", "Alb", false, 0x000000, 0xffffff),
            p("white", "Alb și gheață", true, 0xffffff, 0xd6ecff, 0x7cc4ff, 0xffffff, 0xeaf5ff, 0xa8d8ff, 0xffffff),
            // the premium collection: few, related tones, no black holes in them (a palette for a room, not a rainbow)
            p("liquidgold", "Liquid Gold", true, 0x7a3c00, 0xd98a1c, 0xffc04a, 0xffe6a8, 0xffb02e, 0xb8620c, 0x7a3c00),
            p("arctic", "Arctic Ice", true, 0x0a4a8c, 0x2e9be0, 0xa8e6ff, 0xf2fcff, 0x6fd0f5, 0x0a4a8c),
            p("midnight", "Midnight Blue", true, 0x0a1a5c, 0x1c3fa8, 0x3d6be0, 0x6a5ad8, 0x2a2f9c, 0x0a1a5c),
            p("electric", "Electric Neon", true, 0x00e0ff, 0x2a5cff, 0xa020ff, 0xff20c0, 0x7a30ff, 0x00e0ff),
            p("forestgreen", "Forest Green", true, 0x0c4a1e, 0x2a8a3a, 0x8cc060, 0xd8d890, 0x3c9a50, 0x0c4a1e),
            p("carpsunset", "Carpathian Sunset", true, 0x5a1e6e, 0xb02a5c, 0xff5a3c, 0xffa040, 0xffd080, 0xe0485a, 0x5a1e6e),
            p("champagne", "Champagne", true, 0xc89050, 0xffd9a0, 0xfff0d8, 0xffc890, 0xe8a878, 0xc89050),
            p("emerald", "Emerald", true, 0x00503c, 0x00a070, 0x40e0a8, 0xb0f0d0, 0x00b890, 0x00503c),
            p("purpledream", "Purple Dream", true, 0x3a1078, 0x7a28d0, 0xc060ff, 0xffa0e0, 0x9040e8, 0x3a1078),
            p("fireplace", "Warm Fireplace", true, 0x8a2000, 0xe04a08, 0xff8a20, 0xffc060, 0xff6a10, 0x8a2000),
        )
        /** The premium palettes, in the order they are offered. */
        val PREMIUM = listOf("liquidgold", "arctic", "midnight", "electric", "forestgreen", "carpsunset", "champagne", "emerald", "purpledream", "fireplace")
        fun byId(id: String): Palette = ALL.firstOrNull { it.id == id } ?: LightPalette.byId(id)?.wall ?: SongColours.palette(id) ?: ALL[0]
        fun blend(a: Palette, b: Palette, k: Float): Palette {
            val r = Palette(b.id, b.name, b.stopsRgb, if (k > 0.5f) b.cyclic else a.cyclic)
            for (i in r.lut.indices) r.lut[i] = a.lut[i] + (b.lut[i] - a.lut[i]) * k
            return r
        }
    }
}

/** Black-body colour for a colour temperature in kelvin (1000..12000). */
fun kelvinRgb(k: Float): FloatArray {
    val t = k.coerceIn(1000f, 12000f) / 100f
    val r: Float; val g: Float; val b: Float
    if (t <= 66f) {
        r = 1f
        g = ((99.4708f * ln(t) - 161.1196f) / 255f)
        b = if (t <= 19f) 0f else (138.5177f * ln(t - 10f) - 305.0448f) / 255f
    } else {
        r = 329.6987f * (t - 60f).pow(-0.1332f) / 255f
        g = 288.1222f * (t - 60f).pow(-0.0755f) / 255f
        b = 1f
    }
    return floatArrayOf(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
}

/** Everything an effect may look at while rendering one frame. */
class Ctx(
    val g: Geometry,
    var dt: Float = 1f / 30f,
    var a: AudioFeatures = AudioFeatures(),
    var pal: Palette = Palette.ALL[0],
    var beat: Boolean = false,
    var kick: Boolean = false,
    var drop: Boolean = false,
    var intensity: Float = 1f,
    var speed: Float = 1f,
    var strobeOk: Boolean = false,
    var color: FloatArray = floatArrayOf(1f, 0.55f, 0.2f),
    var tint: FloatArray = floatArrayOf(1f, 0.75f, 0.5f),
) {
    /** The seconds the picture itself moves on: in Super Sync they are made of beats, see [MusicalStage]. */
    var tied: Boolean = false
    val flow: Float get() = if (tied) dt * speed else dt
    val bpm: Float get() = if (a.bpm in 48f..200f) a.bpm else 120f
}

abstract class Effect(val g: Geometry, seed: Int = 1) {
    var t = 0f
    val out = Frame(g.rows)
    val rng = Random(seed)
    protected val tmp = FloatArray(3)
    protected var sdt = 0f

    fun frame(c: Ctx): Frame {
        sdt = c.dt * c.speed
        t += sdt
        out.clear()
        render(c)
        return out
    }

    protected abstract fun render(c: Ctx)

    /** out[c,r] += palette(v) * k */
    protected fun pal(c: Ctx, col: Int, row: Int, v: Float, k: Float) {
        if (k <= 0f) return
        val i = c.pal.index(v); val o = out.idx(col, row)
        out.d[o] += c.pal.lut[i] * k; out.d[o + 1] += c.pal.lut[i + 1] * k; out.d[o + 2] += c.pal.lut[i + 2] * k
    }
}

class EffectInfo(
    val id: String, val name: String, val category: String, val palette: String,
    val tags: Set<String> = emptySet(), val strobe: Boolean = false, val make: (Geometry) -> Effect,
)

// ------------------------------------------------------------------------------ helpers
fun gauss(x: Float, w: Float): Float = exp(-(x * x) / (2f * w * w + 1e-9f))

fun smoothstep(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0 + 1e-9f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

fun boost(x: Float, intensity: Float): Float =
    if (intensity < 1f) (x * (0.4f + 0.6f * intensity)).coerceIn(0f, 1f) else (1f - (1f - x).coerceIn(0f, 1f).pow(intensity)).coerceIn(0f, 1f)

private val PERM = IntArray(512).also { p -> val r = Random(1337); val a = (0 until 256).shuffled(r); for (i in 0 until 512) p[i] = a[i and 255] }
private val VALS = FloatArray(256).also { v -> val r = Random(4242); for (i in v.indices) v[i] = r.nextFloat() }
private fun hash3(i: Int, j: Int, k: Int) = VALS[PERM[(PERM[(PERM[i and 255] + j) and 255] + k) and 255]]

/** Smooth value noise in 0..1. */
fun noise3(x: Float, y: Float, z: Float): Float {
    val xi = floor(x).toInt(); val yi = floor(y).toInt(); val zi = floor(z).toInt()
    val xf = x - xi; val yf = y - yi; val zf = z - zi
    val u = xf * xf * (3 - 2 * xf); val v = yf * yf * (3 - 2 * yf); val w = zf * zf * (3 - 2 * zf)
    fun l(a: Float, b: Float, t: Float) = a + (b - a) * t
    val y0 = l(l(hash3(xi, yi, zi), hash3(xi + 1, yi, zi), u), l(hash3(xi, yi + 1, zi), hash3(xi + 1, yi + 1, zi), u), v)
    val y1 = l(l(hash3(xi, yi, zi + 1), hash3(xi + 1, yi, zi + 1), u), l(hash3(xi, yi + 1, zi + 1), hash3(xi + 1, yi + 1, zi + 1), u), v)
    return l(y0, y1, w)
}

fun fbm(x: Float, y: Float, z: Float, octaves: Int = 3): Float {
    var total = 0f; var amp = 0.5f; var f = 1f; var norm = 0f
    repeat(octaves) { total += noise3(x * f, y * f, z * f) * amp; norm += amp; amp *= 0.5f; f *= 2f }
    return total / norm
}

/** One level per column from the spectrum: symmetric = bass at the fireplace, treble outermost. */
fun columnLevels(c: Ctx, symmetric: Boolean, out: FloatArray = FloatArray(NUM_PROFILES)): FloatArray {
    val usable = NUM_BANDS - 4
    val n = if (symmetric) 6 else 12
    for (col in 0 until NUM_PROFILES) {
        val k = if (symmetric) c.g.inner[col] else col
        val lo = k * usable / n
        val hi = maxOf(lo + 1, (k + 1) * usable / n)
        var m = 0f
        for (b in lo until hi) m = maxOf(m, c.a.bands[b])
        out[col] = boost(m, c.intensity)
    }
    return out
}
