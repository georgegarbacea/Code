package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sqrt

/** Virtual matrix: 12 columns (profiles, left → right) × rows; row 0 is the physical bottom. */
class Frame(val rows: Int, val cols: Int = NUM_PROFILES) {
    val d = FloatArray(cols * rows * 3)
    fun clear() = d.fill(0f)
    inline fun idx(c: Int, r: Int) = (c * rows + r) * 3
    fun set(c: Int, r: Int, red: Float, g: Float, b: Float) { val i = idx(c, r); d[i] = red; d[i + 1] = g; d[i + 2] = b }
    fun add(c: Int, r: Int, red: Float, g: Float, b: Float) { val i = idx(c, r); d[i] += red; d[i + 1] += g; d[i + 2] += b }
    fun addRgb(c: Int, r: Int, rgb: FloatArray, k: Float) { val i = idx(c, r); d[i] += rgb[0] * k; d[i + 1] += rgb[1] * k; d[i + 2] += rgb[2] * k }
    fun copyFrom(o: Frame) = o.d.copyInto(d)
}

/** Positions used by the effects (same conventions as the Windows engine). */
class Geometry(val rows: Int) {
    val cols = NUM_PROFILES
    /** x of each profile 0..1: two groups of six, 30 cm apart, 135 cm between profile 6 and 7. */
    val x = FloatArray(cols)
    val side = IntArray(cols)          // -1 left, +1 right
    val inner = IntArray(cols)         // 0 next to the fireplace .. 5 outermost
    val dist = FloatArray(cols)        // 0 next to the fireplace .. 1 outermost
    val mirror = IntArray(cols)
    val y = FloatArray(rows) { (it + 0.5f) / rows }
    val centerY = 0.15f
    val aspect: Float
    val radius = Array(cols) { FloatArray(rows) }
    val angle = Array(cols) { FloatArray(rows) }

    init {
        val cm = FloatArray(cols)
        for (i in 0 until 6) cm[i] = -67.5f - (5 - i) * 30f
        for (i in 0 until 6) cm[6 + i] = 67.5f + i * 30f
        val w = cm[cols - 1] - cm[0]
        aspect = w / 140f
        var rmax = 0f
        for (i in 0 until cols) {
            x[i] = (cm[i] - cm[0]) / w
            side[i] = if (i < 6) -1 else 1
            inner[i] = if (i < 6) 5 - i else i - 6
            dist[i] = inner[i] / 5f
            mirror[i] = cols - 1 - i
            for (r in 0 until rows) {
                val dx = cm[i] / 140f
                val dy = y[r] - centerY
                radius[i][r] = sqrt(dx * dx + dy * dy)
                angle[i][r] = atan2(dy, dx)
                rmax = maxOf(rmax, radius[i][r])
            }
        }
        for (i in 0 until cols) for (r in 0 until rows) radius[i][r] /= rmax
    }

    /** Vertical width that never falls below about half a real pixel. */
    fun yw(w: Float) = maxOf(w, 0.55f / rows)
}

/** Calibration patterns addressing real pixels (independent of the effects). */
sealed class TestPattern {
    /** First [count] pixels of a port's DATA chain: white, last one red. */
    data class ChainCount(val port: Int, val count: Int) : TestPattern()
    /** Pixels [start, start+length) of a port's chain: first 3 green, last 3 red. */
    data class Chain(val port: Int, val start: Int, val length: Int) : TestPattern()
    /** Bottom red → top blue with a white dot travelling upwards, on every profile. */
    data class Direction(val t: Float) : TestPattern()
    /** Port 1 red, 2 green, 3 blue, 4 white. */
    object Ports : TestPattern()
    /** The whole wall white, strong above and weak below, corrected for the cover: the eye tunes the correction by it. */
    object Cover : TestPattern()
    /** One universe completely lit (finding out which universes the controller listens to). */
    data class Universe(val universe: Int) : TestPattern()
}

/**
 * Virtual matrix → physical pixels → Art-Net universes.  Compensates the zig-zag DATA direction,
 * concatenates the profiles of a port in chain order and splits the port stream over its universes.
 */
class Mapper(val cfg: AppConfig) {
    class Segment(val profile: Int, val port: Int, val start: Int, val pixels: Int, val dataUp: Boolean)

    val rows = cfg.rows
    val segments = ArrayList<Segment>()
    val portLen = IntArray(4)
    val portUniverses = Array(4) { ArrayList<Int>() }
    val universes: IntArray
    private val uniIndex = HashMap<Int, Int>()
    private val uniLen: IntArray
    private val order = Array(4) { intArrayOf(0, 1, 2) }
    var lastPowerW = 0f; private set
    var lastScale = 1f; private set
    private val wattsPerPixel = FloatArray(NUM_PROFILES)

    val uniCount: Int = cfg.ledNode.universesPerPort.takeIf { it > 0 } ?: inferredUniCount()

    private fun inferredUniCount(): Int {
        val gaps = (0 until 3).map { cfg.ports[it + 1].universe - cfg.ports[it].universe }.toSet()
        return if (gaps.size == 1 && gaps.first() in 1..16) gaps.first() else 0
    }

    init {
        for (port in 0 until 4) {
            val chain = cfg.profiles.filter { it.port == port + 1 }.sortedWith(compareBy({ it.chainPos }, { it.index }))
            var off = 0
            for (p in chain) {
                segments += Segment(p.index, port, off + p.skip, p.pixels, p.dataUp)
                off += p.skip + p.pixels
            }
            portLen[port] = off
            val pc = cfg.ports[port]
            val o = pc.colorOrder
            order[port] = intArrayOf("RGB".indexOf(o[0]), "RGB".indexOf(o[1]), "RGB".indexOf(o[2]))
            val first = minOf(pc.pixelsPerUniverse, (512 - (pc.startChannel - 1)) / 3).coerceAtLeast(1)
            var need = if (off <= first) 1 else 1 + (off - first + pc.pixelsPerUniverse - 1) / pc.pixelsPerUniverse
            if (off == 0) need = 0
            need = maxOf(need, uniCount)
            for (k in 0 until need) portUniverses[port] += pc.universe + k
        }
        universes = portUniverses.flatMap { it }.distinct().sorted().toIntArray()
        universes.forEachIndexed { i, u -> uniIndex[u] = i }
        uniLen = IntArray(universes.size) { 512 }
        if (!cfg.ledNode.fullPackets) {
            uniLen.fill(2)
            for (port in 0 until 4) for (px in 0 until portLen[port]) {
                val (u, ch) = address(port, px)
                val i = uniIndex[u] ?: continue
                uniLen[i] = maxOf(uniLen[i], ch + 3 + ((ch + 3) and 1))
            }
        }
        for (p in cfg.profiles) wattsPerPixel[p.index] = cfg.safety.wattsPerMeter * cfg.profileLengthCm / 100f / p.pixels
    }

    /** Universe and 0-based channel of pixel [px] in the DATA chain of [port]. */
    fun address(port: Int, px: Int): Pair<Int, Int> {
        val pc = cfg.ports[port]
        val off0 = pc.startChannel - 1
        val cap0 = minOf(pc.pixelsPerUniverse, (512 - off0) / 3).coerceAtLeast(1)
        return if (px < cap0) pc.universe to off0 + px * 3
        else (pc.universe + 1 + (px - cap0) / pc.pixelsPerUniverse) to ((px - cap0) % pc.pixelsPerUniverse) * 3
    }

    private fun blank(): Array<ByteArray> = Array(universes.size) { ByteArray(uniLen[it]) }

    /**
     * The controller takes whole steps, and in dim light one step is a lot: from 2 to 3 the light grows by half.  With
     * [fine] the pixels round at different points, evenly spread along the profile (golden ratio) and apart for the three
     * colours, so a few centimetres together show the level in between.  Nothing flickers: the pattern stands still.
     */
    private fun put(out: Array<ByteArray>, port: Int, px: Int, r: Float, g: Float, b: Float, fine: Float = -1f) {
        val (u, ch) = address(port, px)
        val i = uniIndex[u] ?: return
        if (ch + 2 >= out[i].size) return
        val v = floatArrayOf(r, g, b)
        val o = order[port]
        for (k in 0..2) { val x = v[o[k]].coerceIn(0f, 1f) * 255f
            val at = if (fine < 0f || x > 48f) 0.5f else if (x < 0.25f) 0f else ((fine + o[k] / 3f) % 1f) * 0.96f + 0.02f
            out[i][ch + k] = (x + at).toInt().toByte() }
    }

    /**
     * What the smoked cover takes away is given back here, on the linear light [a] of the strips.  It swallows light, so
     * weak and middle levels are lifted (up to three times at the bottom, nothing at the top: [top] is the owner's
     * ceiling and stays).  The three colours of a pixel rise together, so the hue does not wash out.  It also lets blue through
     * better than red, so green and above all blue are held back.
     */
    private fun throughCover(a: FloatArray, top: Float) {
        val more = 2f * cfg.safety.coverLight; val t = cfg.safety.coverBlue
        if (more == 0f && t == 0f || top <= 0f) return
        val g = 1f - 0.16f * t; val b = 1f - 0.5f * t
        for (i in a.indices step 3) {
            val m = maxOf(a[i], a[i + 1], a[i + 2]) / top; if (m <= 0f) continue
            val k = (1f + more) / (1f + more * m.coerceAtMost(1f))
            a[i] *= k; a[i + 1] *= k * g; a[i + 2] *= k * b
        }
    }

    /** Map a rendered frame. [level] is the master brightness 0..1. Returns one byte array per [universes] entry. */
    /** [most] = the scale is not to be greater than this: a picture that was made darker on purpose does not get the light back. */
    fun map(frame: Frame, level: Float, most: Float = 1f): Array<ByteArray> {
        val out = blank()
        val gamma = cfg.safety.gamma
        val master = level.coerceIn(0f, 1f) * cfg.safety.maxLedBrightness; val top = cfg.safety.maxLedBrightness.pow(gamma)
        // first pass: linear values and power estimate
        var power = 0f
        val lin = ArrayList<FloatArray>(segments.size)
        for (s in segments) {
            val p = cfg.profiles[s.profile]
            val a = FloatArray(s.pixels * 3)
            if (p.enabled) {
                val k = master * p.brightness
                var sum = 0f
                for (j in 0 until s.pixels) {
                    val pos = if (s.dataUp) j else s.pixels - 1 - j
                    val v = ((pos + 0.5f) / s.pixels * frame.rows - 0.5f).coerceIn(0f, frame.rows - 1f)
                    val i0 = v.toInt()
                    val i1 = minOf(i0 + 1, frame.rows - 1)
                    val w = v - i0
                    val b0 = frame.idx(s.profile, i0)
                    val b1 = frame.idx(s.profile, i1)
                    for (ch in 0..2) {
                        val x = ((frame.d[b0 + ch] * (1 - w) + frame.d[b1 + ch] * w) * k).coerceIn(0f, 1f).pow(gamma)
                        a[j * 3 + ch] = x
                    }
                }
                throughCover(a, top * p.brightness.pow(gamma))
                for (x in a) sum += x
                power += sum / 3f * wattsPerPixel[s.profile]
            }
            lin += a
        }
        val limit = cfg.safety.powerLimitW
        val scale = minOf(most, if (limit > 0 && power > limit) limit / power else 1f)
        lastScale = scale
        lastPowerW = power * scale
        segments.forEachIndexed { si, s ->
            val a = lin[si]
            for (j in 0 until s.pixels) { val pos = if (s.dataUp) j else s.pixels - 1 - j
                put(out, s.port, s.start + j, a[j * 3] * scale, a[j * 3 + 1] * scale, a[j * 3 + 2] * scale, if (cfg.safety.fineLight) (pos * 0.6180340f + s.profile * 0.3819660f) % 1f else -1f) }
        }
        return out
    }

    fun blackout(): Array<ByteArray> = blank()

    fun test(tp: TestPattern): Array<ByteArray> {
        val out = blank()
        val k = cfg.safety.maxLedBrightness.pow(cfg.safety.gamma)
        when (tp) {
            is TestPattern.ChainCount -> for (j in 0 until tp.count) {
                if (j == tp.count - 1) put(out, tp.port, j, k, 0f, 0f) else put(out, tp.port, j, 0.3f * k, 0.3f * k, 0.3f * k)
            }
            is TestPattern.Chain -> {
                val edge = (tp.length / 4).coerceIn(1, 3)
                for (j in 0 until tp.length) when {
                    j < edge -> put(out, tp.port, tp.start + j, 0f, k, 0f)
                    j >= tp.length - edge -> put(out, tp.port, tp.start + j, k, 0f, 0f)
                    else -> put(out, tp.port, tp.start + j, 0.02f, 0.02f, 0.02f)
                }
            }
            is TestPattern.Direction -> for (s in segments) {
                val dot = ((tp.t * 0.5f) % 1f * s.pixels).toInt()
                for (j in 0 until s.pixels) {
                    val pos = if (s.dataUp) j else s.pixels - 1 - j
                    val f = pos / (s.pixels - 1f).coerceAtLeast(1f)
                    if (abs(pos - dot) <= 0) put(out, s.port, s.start + j, k, k, k)
                    else put(out, s.port, s.start + j, (1 - f) * 0.25f * k, 0f, f * 0.25f * k)
                }
            }
            TestPattern.Ports -> for (s in segments) {
                val c = arrayOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 1f, 1f))[s.port]
                for (j in 0 until s.pixels) put(out, s.port, s.start + j, c[0] * 0.3f * k, c[1] * 0.3f * k, c[2] * 0.3f * k)
            }
            TestPattern.Cover -> for (s in segments) {
                val a = FloatArray(s.pixels * 3)
                for (j in 0 until s.pixels) { val pos = if (s.dataUp) j else s.pixels - 1 - j; a.fill(k * (if (pos >= s.pixels / 2) 0.5f else 0.04f), j * 3, j * 3 + 3) }
                throughCover(a, k)
                for (j in 0 until s.pixels) put(out, s.port, s.start + j, a[j * 3], a[j * 3 + 1], a[j * 3 + 2])
            }
            is TestPattern.Universe -> uniIndex[tp.universe]?.let { i -> for (c in 0 until minOf(510, out[i].size)) out[i][c] = 40 }
        }
        return out
    }

    /** What a test pattern looks like on the wall (for the on-screen preview). */
    fun testPreview(tp: TestPattern, frame: Frame) {
        frame.clear()
        val data = test(tp)
        for (s in segments) for (j in 0 until s.pixels) {
            val (u, ch) = address(s.port, s.start + j)
            val i = uniIndex[u] ?: continue
            val pos = if (s.dataUp) j else s.pixels - 1 - j
            val r = (pos * frame.rows / s.pixels).coerceIn(0, frame.rows - 1)
            val o = order[s.port]
            val v = FloatArray(3)
            for (k in 0..2) v[o[k]] = (data[i][ch + k].toInt() and 0xFF) / 255f
            frame.set(s.profile, r, sqrt(v[0]), sqrt(v[1]), sqrt(v[2]))
        }
    }

    fun problems(): List<String> {
        val res = ArrayList<String>()
        for (port in 0 until 4) {
            if (portLen[port] > 1024) res += "Portul ${port + 1}: ${portLen[port]} pixeli depășesc 1024."
            val pos = cfg.profiles.filter { it.port == port + 1 }.map { it.chainPos }
            if (pos.size != pos.toSet().size) res += "Portul ${port + 1}: poziții duplicate în lanțul DATA."
        }
        val seen = HashMap<Int, Int>()
        for (port in 0 until 4) for (u in portUniverses[port]) {
            val other = seen.put(u, port)
            if (other != null && other != port) res += "Universul $u este folosit de porturile ${other + 1} și ${port + 1}."
        }
        if (cfg.dmxNode.enabled && cfg.dmxNode.ip == cfg.ledNode.ip && cfg.dmxNode.universe in seen)
            res += "Universul DMX ${cfg.dmxNode.universe} se suprapune cu universurile benzilor LED."
        return res
    }
}
