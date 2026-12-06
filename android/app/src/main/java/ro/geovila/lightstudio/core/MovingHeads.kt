package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** What one head should do, in show space: px/py are -1..1 inside the head's calibrated window. */
class HeadState(
    var px: Float = 0f, var py: Float = 0f,
    var rgb: Int = 0xFFFFFF, var gobo: Int = 0,
    var dimmer: Float = 0f, var strobe: Float = 0f,
)

enum class MhProgram(val label: String) {
    HOME("Poziție de bază"),
    SYM_SWEEP("Baleiaj simetric"),
    PARALLEL("Complementar (paralel)"),
    CROSS("Încrucișat"),
    CIRCLE("Cercuri oglindite"),
    EIGHT("Opt"),
    FAN("Evantai lent"),
    NOD("Puls pe bătaie"),
    RANDOM("Poziții pe ritm"),
    MANUAL("Manual"),
}

object FixtureDmx {
    /** Nearest colour-wheel slot to an RGB colour. */
    fun nearestColor(p: FixtureProfile, rgb: Int): Int {
        var best = 0; var bd = Int.MAX_VALUE
        p.colors.forEachIndexed { i, s ->
            val dr = (s.rgb shr 16 and 255) - (rgb shr 16 and 255)
            val dg = (s.rgb shr 8 and 255) - (rgb shr 8 and 255)
            val db = (s.rgb and 255) - (rgb and 255)
            val d = dr * dr + dg * dg + db * db
            if (d < bd) { bd = d; best = i }
        }
        return best
    }

    /** Head angles (degrees) for a show-space position – always inside the configured limits. */
    fun angles(fx: FixtureCfg, p: FixtureProfile, px: Float, py: Float): Pair<Float, Float> {
        val x = px.coerceIn(-1f, 1f) * (if (fx.invertPan) -1f else 1f)
        val y = py.coerceIn(-1f, 1f) * (if (fx.invertTilt) -1f else 1f)
        val pan = (fx.panCenterDeg + x * fx.panSpanDeg).coerceIn(0f, p.panRangeDeg)
        val tilt = (fx.tiltCenterDeg + y * fx.tiltSpanDeg).coerceIn(0f, p.tiltRangeDeg)
        return pan to tilt
    }

    private fun put(dmx: ByteArray, fx: FixtureCfg, ch: Int, v: Int) {
        if (ch <= 0) return
        val i = fx.address - 1 + ch - 1
        if (i in dmx.indices) dmx[i] = v.coerceIn(0, 255).toByte()
    }

    /** Write one fixture into the DMX universe. */
    fun encode(fx: FixtureCfg, p: FixtureProfile, s: HeadState, dmx: ByteArray, strobeOk: Boolean, master: Float) {
        if (!fx.enabled) return
        for ((ch, v) in p.extra) put(dmx, fx, ch, v)
        val (pan, tilt) = angles(fx, p, s.px, s.py)
        val p16 = (pan / p.panRangeDeg * 65535f).roundToInt().coerceIn(0, 65535)
        val t16 = (tilt / p.tiltRangeDeg * 65535f).roundToInt().coerceIn(0, 65535)
        put(dmx, fx, p.pan, p16 shr 8); put(dmx, fx, p.panFine, p16 and 255)
        put(dmx, fx, p.tilt, t16 shr 8); put(dmx, fx, p.tiltFine, t16 and 255)
        put(dmx, fx, p.speed, p.speedFastest)
        val dim = (s.dimmer * master).coerceIn(0f, 1f) * fx.maxDimmer
        put(dmx, fx, p.dimmer, (dim * 255f).roundToInt())
        val shutter = when {
            dim <= 0.004f -> p.shutterClosed
            strobeOk && s.strobe > 0f && p.strobeFast > 0 -> (p.strobeSlow + (p.strobeFast - p.strobeSlow) * s.strobe.coerceIn(0f, 1f)).roundToInt()
            else -> p.shutterOpen
        }
        put(dmx, fx, p.shutter, shutter)
        if (p.colors.isNotEmpty()) put(dmx, fx, p.color, p.colors[nearestColor(p, s.rgb)].dmx)
        if (p.gobos.isNotEmpty()) put(dmx, fx, p.gobo, p.gobos[s.gobo.coerceIn(0, p.gobos.size - 1)].dmx)
    }

    /** Light off, shutter closed; the head keeps its position (no movement on blackout). */
    fun encodeBlackout(fx: FixtureCfg, p: FixtureProfile, last: HeadState, dmx: ByteArray) {
        val s = HeadState(last.px, last.py, last.rgb, last.gobo, 0f, 0f)
        encode(fx, p, s, dmx, false, 0f)
    }
}

/**
 * Moving-head show: turns the same audio features that drive the LED wall into pan/tilt
 * movement, colour, gobo and intensity for every head.  Programs are tempo-synchronised.
 */
class MovingHeadShow(private val count: Int, seed: Int = 3) {
    val heads = List(count) { HeadState() }
    private val rng = Random(seed)
    private var phase = 0f                 // movement phase in beats
    private var program = MhProgram.HOME
    private var beatsInProgram = 0
    private var beatsInColor = 0
    private var beatsInGobo = 0
    private var colorK = 0f
    private var gobo = 0
    private var hold = 0f                  // short dark gap while a wheel turns
    private var flash = 0f
    private val target = Array(count) { floatArrayOf(0f, 0f) }
    private val rnd = Array(count) { floatArrayOf(0f, 0f) }
    private var level = 0f
    val currentProgram: MhProgram get() = program

    class Request(
        val mode: Mode, val section: String, val program: MhProgram?, val colorRgb: Int?, val gobo: Int?,
        val manualX: Float, val manualY: Float, val dimmer: Float, val speed: Float, val symmetric: Boolean,
        val palette: Palette, val goboCount: Int, val strobe: Boolean, val chaletHeads: Boolean, val tint: FloatArray,
        val lively: Boolean = false,
        val still: Float = 0f,             // 1 = the room is silent: the programmed movement holds where it is
    )

    private fun pick(section: String): MhProgram {
        val pool = when (section) {
            "calm", "standby", "intro" -> listOf(MhProgram.FAN, MhProgram.SYM_SWEEP)
            "build" -> listOf(MhProgram.NOD, MhProgram.FAN, MhProgram.CROSS)
            "peak", "drop" -> listOf(MhProgram.CIRCLE, MhProgram.CROSS, MhProgram.RANDOM, MhProgram.EIGHT, MhProgram.NOD)
            else -> listOf(MhProgram.SYM_SWEEP, MhProgram.PARALLEL, MhProgram.EIGHT, MhProgram.CIRCLE)
        }
        val choices = pool.filter { it != program }.ifEmpty { pool }
        return choices[rng.nextInt(choices.size)]
    }

    fun step(dt: Float, a: AudioFeatures, beat: Boolean, kick: Boolean, drop: Boolean, rq: Request, sides: IntArray) {
        val bpm = if (a.bpm in 60f..200f) a.bpm else 110f
        var rate = 1f                      // movement cycles relative to tempo
        var dim: Float
        val autoColor: Boolean
        when (rq.mode) {
            Mode.CHALET -> {
                program = MhProgram.HOME
                dim = if (rq.chaletHeads) 0.35f else 0f
                autoColor = false
            }
            Mode.LOUNGE -> {
                if (rq.program != null) program = rq.program          // the scene preset decides the movement
                else if (program == MhProgram.HOME || program == MhProgram.MANUAL || beatsInProgram > 64) {
                    program = if (program == MhProgram.FAN) MhProgram.SYM_SWEEP else MhProgram.FAN; beatsInProgram = 0
                }
                rate = if (rq.lively) 0.5f else 0.2f
                dim = (if (rq.lively) 0.55f else 0.3f) + 0.08f * sin(phase * 0.2f)
                autoColor = true
            }
            Mode.PARTY -> {
                if (drop) { program = MhProgram.CROSS; beatsInProgram = 0; flash = 1f }
                else if (program == MhProgram.HOME || program == MhProgram.MANUAL || beatsInProgram >= 32 && beat) { program = pick(rq.section); beatsInProgram = 0 }
                rate = when (rq.section) { "calm", "standby" -> 0.35f; "peak", "drop" -> 1f; else -> 0.6f }
                dim = if (a.silent && a.silenceS > 3f) 0f else (0.25f + 0.75f * a.energy.coerceIn(0f, 1f)) * (1f - 0.6f * rq.still)
                autoColor = true
            }
            Mode.DJ -> {
                program = rq.program ?: MhProgram.HOME
                dim = 1f
                autoColor = rq.colorRgb == null
            }
        }
        if (beat) { beatsInProgram++; beatsInColor++; beatsInGobo++ }
        phase += dt * bpm / 60f * rate * rq.speed * (1f - rq.still.coerceIn(0f, 1f))

        // colour and gobo change only on phrase boundaries (wheels are mechanical)
        val colorEvery = if (rq.mode == Mode.LOUNGE) 48 else 8
        if (autoColor && (beatsInColor >= colorEvery && beat || drop)) { beatsInColor = 0; colorK = (colorK + 0.23f + rng.nextFloat() * 0.2f) % 1f; hold = 0.12f }
        if (rq.gobo == null && rq.goboCount > 1) {
            val goboEvery = if (rq.mode == Mode.LOUNGE) 96 else 32
            if (rq.mode == Mode.CHALET) gobo = 0
            else if (beatsInGobo >= goboEvery && beat) { beatsInGobo = 0; gobo = rng.nextInt(rq.goboCount); hold = 0.15f }
        }
        hold = (hold - dt).coerceAtLeast(0f)
        if (kick && rq.mode == Mode.PARTY) flash = maxOf(flash, 0.5f)
        flash *= exp(-dt * 5f)
        dim = (dim + 0.3f * flash).coerceIn(0f, 1f) * rq.dimmer
        if (hold > 0f) dim = 0f
        level += (dim - level) * min(1f, dt * (if (dim > level) 10f else 3f))

        val w = 2f * PI.toFloat() * phase / 8f          // one cycle = 8 beats
        for (i in 0 until count) {
            val side = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }.toFloat()
            val tx: Float; val ty: Float
            when (program) {
                MhProgram.HOME -> { tx = 0f; ty = 0f }
                MhProgram.SYM_SWEEP -> { tx = side * sin(w); ty = 0.3f * sin(w * 0.5f) }
                MhProgram.PARALLEL -> { tx = sin(w); ty = side * 0.5f * sin(w * 0.7f) }
                MhProgram.CROSS -> { tx = -side * (0.55f + 0.25f * sin(w)); ty = 0.25f * sin(w * 2f) }
                MhProgram.CIRCLE -> { tx = side * cos(w); ty = sin(w) }
                MhProgram.EIGHT -> { tx = side * sin(w); ty = 0.7f * sin(2f * w) }
                MhProgram.FAN -> { tx = side * (0.5f + 0.5f * sin(w * 0.5f)); ty = -0.3f + 0.2f * sin(w * 0.25f) }
                MhProgram.NOD -> { tx = side * 0.35f; ty = -0.6f + 1.3f * exp(-a.beatPhase * 4f) }
                MhProgram.RANDOM -> {
                    if (beat && beatsInProgram % 2 == 0) { val x = rng.nextFloat() * 2f - 1f; val y = rng.nextFloat() * 2f - 1f
                        for (k in 0 until count) { val sd = sides.getOrElse(k) { 1 }.toFloat(); rnd[k][0] = if (rq.symmetric) sd * x else rng.nextFloat() * 2f - 1f; rnd[k][1] = y } }
                    tx = rnd[i][0]; ty = rnd[i][1]
                }
                MhProgram.MANUAL -> { tx = if (rq.symmetric) side * rq.manualX else rq.manualX; ty = rq.manualY }
            }
            // slew limiting keeps the motion smooth and protects the mechanics
            val k = min(1f, dt * (if (program == MhProgram.RANDOM || program == MhProgram.MANUAL) 6f else 12f))
            target[i][0] += (tx - target[i][0]) * k
            target[i][1] += (ty - target[i][1]) * k
            val h = heads[i]
            h.px = target[i][0].coerceIn(-1f, 1f); h.py = target[i][1].coerceIn(-1f, 1f)
            h.dimmer = level
            h.strobe = if (rq.strobe && rq.mode != Mode.CHALET && rq.mode != Mode.LOUNGE && flash > 0.6f) 0.6f else 0f
            h.gobo = rq.gobo ?: gobo
            h.rgb = when {
                rq.mode == Mode.CHALET -> rgbInt(rq.tint)
                rq.colorRgb != null -> rq.colorRgb
                else -> {
                    // complementary movement gets complementary colours, symmetric the same colour
                    val off = if (program == MhProgram.PARALLEL && i % 2 == 1) 0.5f else 0f
                    brightRgb(rq.palette.rgb(colorK + off))
                }
            }
        }
    }
}

/** Colour at full brightness (wheel colours have no dark shades). */
fun brightRgb(c: FloatArray): Int {
    val m = maxOf(c[0], c[1], c[2], 1e-3f)
    return rgbInt(floatArrayOf(c[0] / m, c[1] / m, c[2] / m))
}

fun rgbInt(c: FloatArray): Int =
    ((c[0].coerceIn(0f, 1f) * 255f).toInt() shl 16) or ((c[1].coerceIn(0f, 1f) * 255f).toInt() shl 8) or (c[2].coerceIn(0f, 1f) * 255f).toInt()
