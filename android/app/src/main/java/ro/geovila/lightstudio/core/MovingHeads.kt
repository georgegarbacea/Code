package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** What one head should do, in show space: px/py are -1..1 inside the head's calibrated window. */
class HeadState(
    var px: Float = 0f, var py: Float = 0f,
    var rgb: Int = 0xFFFFFF, var gobo: Int = 0,
    var dimmer: Float = 0f, var strobe: Float = 0f,
    var prism: Int = 0,                    // index in the profile's prism values, 0 = no prism
    var focus: Float = -1f,                // 0..1, or -1 = the focus calibrated for this fixture
    var ring: Int = 0,                     // colour of the LED ring, 0 = off
    var speed: Float = 1f,                 // pan / tilt speed, 1 = fastest
) {
    fun copy(dimmer: Float = this.dimmer, ring: Int = this.ring) = HeadState(px, py, rgb, gobo, dimmer, strobe, prism, focus, ring, speed)
}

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
    TOUR("Tur: pereți, tavan, podea"),
    MANUAL("Manual"),
}

/**
 * A ready-made "look" for the moving heads, chosen by hand on the Heads page.
 * "auto" follows the party exactly as before; every other look drives the heads on their own,
 * whatever the wall is doing: a fixed figure, its own liveliness and, if set, its own colour.
 */
data class HeadFx(
    val id: String, val label: String,
    val program: MhProgram = MhProgram.SYM_SWEEP,
    val feel: String = "normal",          // normal | soft | disco | reactive | sync
    val section: String = "groove",       // calm | groove | peak | drop
    val palette: String = "current",      // "current" = the colour chosen on the page; otherwise a palette id (e.g. "rainbow")
    val gobo: Boolean = false,            // true = let patterns (gobos) turn in the beam
    val strobe: Boolean = false,          // true = strobe on the beats (only if the installation allows strobe)
    val dimmer: Float = 1f,               // overall level of this look, 0..1
    val speed: Float = 1f,                // movement speed of this look, relative to the Speed slider
) {
    val auto: Boolean get() = id == "auto"
}

object HeadFxLib {
    /** The gallery on the Heads page, in the order it is shown. The first one, "auto", follows the party. */
    val list: List<HeadFx> = listOf(
        HeadFx("auto",    "🎉 Urmează petrecerea"),
        HeadFx("sweep",   "↔\uFE0F Baleiaj",        MhProgram.SYM_SWEEP, feel = "sync",     section = "groove"),
        HeadFx("circle",  "⭕ Cercuri",             MhProgram.CIRCLE,    feel = "sync",     section = "peak"),
        HeadFx("eight",   "∞ Opt",                  MhProgram.EIGHT,     feel = "sync",     section = "peak"),
        HeadFx("cross",   "✖\uFE0F Încrucișat",     MhProgram.CROSS,     feel = "sync",     section = "peak"),
        HeadFx("fan",     "🌀 Evantai",             MhProgram.FAN,       feel = "normal",   section = "groove"),
        HeadFx("beat",    "🥁 Pe ritm",             MhProgram.NOD,       feel = "reactive", section = "peak"),
        HeadFx("spot",    "🎯 Spot fix",            MhProgram.HOME,      feel = "normal",   section = "peak"),
        HeadFx("rainbow", "🌈 Curcubeu lent",       MhProgram.SYM_SWEEP, feel = "soft",     section = "calm",   palette = "rainbow", speed = 0.6f),
        HeadFx("gobo",    "✨ Gobo show",           MhProgram.EIGHT,     feel = "normal",   section = "groove", gobo = true),
        HeadFx("strobe",  "⚡ Stroboscop",          MhProgram.CROSS,     feel = "disco",    section = "peak",   strobe = true),
        HeadFx("home",    "🏠 Acasă (parcare)",     MhProgram.HOME,      feel = "soft",     section = "calm",   dimmer = 0.06f, speed = 0.3f),
    )
    fun byId(id: String): HeadFx = list.firstOrNull { it.id == id } ?: list[0]
}

object FixtureDmx {
    /** Nearest slot of a wheel (or of the ring's fixed colours) to an RGB colour. */
    fun nearest(slots: List<WheelSlot>, rgb: Int, from: Int = 0): Int {
        var best = from.coerceAtMost(slots.size - 1).coerceAtLeast(0); var bd = Int.MAX_VALUE
        for (i in from until slots.size) {
            val s = slots[i]
            val dr = (s.rgb shr 16 and 255) - (rgb shr 16 and 255)
            val dg = (s.rgb shr 8 and 255) - (rgb shr 8 and 255)
            val db = (s.rgb and 255) - (rgb and 255)
            val d = dr * dr + dg * dg + db * db
            if (d < bd) { bd = d; best = i }
        }
        return best
    }

    /** The same hue at full brightness. */
    fun fullBright(rgb: Int): Int {
        val r = rgb shr 16 and 255; val g = rgb shr 8 and 255; val b = rgb and 255
        val m = maxOf(r, g, b); if (m == 0) return 0
        return (r * 255 / m shl 16) or (g * 255 / m shl 8) or (b * 255 / m)
    }

    /** Nearest colour-wheel slot to an RGB colour. */
    fun nearestColor(p: FixtureProfile, rgb: Int): Int = nearest(p.colors, rgb)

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

    /**
     * Write one fixture into the DMX universe.  [master] is the operator's level, [cap] the installation's ceiling;
     * a profile whose channel table is not known yet writes nothing at all.
     */
    fun encode(fx: FixtureCfg, p: FixtureProfile, s: HeadState, dmx: ByteArray, strobeOk: Boolean, master: Float, cap: Float = 1f) {
        if (!fx.enabled || !p.ready) return
        for ((ch, v) in p.extra) put(dmx, fx, ch, v)
        if (p.pan > 0 || p.tilt > 0) {
            val (pan, tilt) = angles(fx, p, s.px, s.py)
            val p16 = (pan / p.panRangeDeg * 65535f).roundToInt().coerceIn(0, 65535)
            val t16 = (tilt / p.tiltRangeDeg * 65535f).roundToInt().coerceIn(0, 65535)
            put(dmx, fx, p.pan, p16 shr 8); put(dmx, fx, p.panFine, p16 and 255)
            put(dmx, fx, p.tilt, t16 shr 8); put(dmx, fx, p.tiltFine, t16 and 255)
            put(dmx, fx, p.speed, (p.speedSlowest + (p.speedFastest - p.speedSlowest) * s.speed.coerceIn(0f, 1f)).roundToInt())
        }
        val m = master.coerceIn(0f, 1f)
        var dim = min((s.dimmer * m).coerceIn(0f, 1f), min(fx.maxDimmer, cap))
        if (fx.avoid?.contains(s.px, s.py) == true) dim = 0f           // the beam is crossing a protected zone
        val on = dim > 0.004f
        put(dmx, fx, p.dimmer, (dim * 255f).roundToInt())
        val shutter = when {
            !on -> p.shutterClosed
            strobeOk && s.strobe > 0f && p.strobeFast > 0 -> (p.strobeSlow + (p.strobeFast - p.strobeSlow) * s.strobe.coerceIn(0f, 1f)).roundToInt()
            else -> p.shutterOpen
        }
        put(dmx, fx, p.shutter, shutter)
        if (p.colors.isNotEmpty()) put(dmx, fx, p.color, p.colors[nearestColor(p, s.rgb)].dmx)
        if (p.red > 0 || p.green > 0 || p.blue > 0 || p.white > 0) {
            // colour mixing: without a dimmer channel the colours carry the level themselves
            val k = if (p.dimmer > 0) (if (on) 1f else 0f) else dim
            val r = (s.rgb shr 16 and 255) * k; val g = (s.rgb shr 8 and 255) * k; val b = (s.rgb and 255) * k
            put(dmx, fx, p.red, r.roundToInt()); put(dmx, fx, p.green, g.roundToInt()); put(dmx, fx, p.blue, b.roundToInt())
            put(dmx, fx, p.white, if (p.red > 0) minOf(r, g, b).roundToInt() else (255f * k).roundToInt())
        }
        if (p.gobos.isNotEmpty()) put(dmx, fx, p.gobo, p.gobos[s.gobo.coerceIn(0, p.gobos.size - 1)].dmx)
        if (p.prisms.isNotEmpty()) put(dmx, fx, p.prism, p.prisms[s.prism.coerceIn(0, p.prisms.size - 1)].dmx)
        put(dmx, fx, p.focus, ((if (s.focus < 0f) fx.focus else s.focus).coerceIn(0f, 1f) * 255f).roundToInt())
        // the LED ring is decoration: it follows the operator's level, not the beam's dimmer
        val ringOn = s.ring != 0 && m > 0.004f
        if (p.ringR > 0 || p.ringG > 0 || p.ringB > 0) {
            val k = if (ringOn) m else 0f
            put(dmx, fx, p.ringR, ((s.ring shr 16 and 255) * k).roundToInt()); put(dmx, fx, p.ringG, ((s.ring shr 8 and 255) * k).roundToInt())
            put(dmx, fx, p.ringB, ((s.ring and 255) * k).roundToInt())
        }
        // fixed ring colours are matched by hue: a ring that breathes must not hop between two neighbouring colours
        if (p.rings.isNotEmpty()) put(dmx, fx, p.ring, p.rings[if (ringOn && p.rings.size > 1) nearest(p.rings, fullBright(s.ring), 1) else 0].dmx)
        // reset and service functions are never part of a show: always their idle value
        if (p.reset > 0) put(dmx, fx, p.reset, p.extra[p.reset] ?: 0)
    }

    /** Light off, shutter closed, ring off; the head keeps its position (no movement on blackout). */
    fun encodeBlackout(fx: FixtureCfg, p: FixtureProfile, last: HeadState, dmx: ByteArray) {
        encode(fx, p, last.copy(dimmer = 0f, ring = 0).also { it.strobe = 0f }, dmx, false, 0f)
    }
}

/**
 * Moving-head show: turns the same audio features that drive the LED wall into pan/tilt movement, colour, gobo,
 * prism and intensity for every head.  Programs are tempo-synchronised and last a phrase, not a beat: the heads
 * move like a light operator would move them, and the wheels turn only where the music changes.
 */
class MovingHeadShow(private val count: Int, seed: Int = 3) {
    val heads = List(count) { HeadState() }
    private val rng = Random(seed)
    private var phase = 0f                 // movement phase in beats
    /** the movement phase, for the tests */
    val phaseForTest: Float get() = phase
    private var program = MhProgram.HOME
    private var programLen = 32            // beats this program stays
    private var beatsInProgram = 0
    private var beatsInColor = 0
    private var beatsInGobo = 0
    private var beats = 0
    private var colorK = 0f
    private var gobo = 0
    private var prism = 0
    private var lastSection = ""
    private var lastProgram = MhProgram.HOME
    // the colours the heads hold: taken from the palette only at a change, so a colour wheel turns once, not through
    // every shade while the wall's palette is fading over
    private val colRgb = IntArray(count) { 0xFFFFFF }
    private val ringRgb = Array(count) { floatArrayOf(1f, 1f, 1f) }
    private var latchedPal: Palette? = null
    private var prevPal: Palette? = null
    private var latchedK = -1f
    private var latchedPar = false
    private var ease = 1f                  // 0 right after a change of figure, 1 once the heads have glided into it
    private var hold = 0f                  // short dark gap while a wheel turns
    private var flash = 0f
    private var kickEnv = 0f               // 1 on a kick, gone after a fraction of a second
    private val target = Array(count) { floatArrayOf(0f, 0f) }
    private val rnd = Array(count) { floatArrayOf(0f, 0f) }
    private val level = FloatArray(count)
    val currentProgram: MhProgram get() = program

    class Request(
        val mode: Mode, val section: String, val program: MhProgram?,
        val dimmer: Float, val speed: Float, val symmetric: Boolean,
        val palette: Palette, val goboCount: Int, val strobe: Boolean, val chaletHeads: Boolean, val tint: FloatArray,
        val lively: Boolean = false,
        val still: Float = 0f,             // 1 = the room is silent: the programmed movement holds where it is
        val feel: String = "normal",       // soft | normal | disco – how lively a Party style wants the heads
        val prismCount: Int = 0,           // values of the prism channel, the first one being "no prism"
        val manual: List<HeadManual> = emptyList(),          // per head, used in DJ (manual) mode
        val positions: List<List<SavedPos>> = emptyList(),   // per head: the places saved at calibration
        val aims: List<HeadAim>? = null,   // a figure shared with the wall decides where the heads point and when they are lit
        val projection: Boolean = false,   // the figure paints the walls: always a pattern
        val look: HeadFx? = null,          // a look picked on the Heads page: its figure, its light, with or without music
    )

    private fun pick(section: String, disco: Boolean, reactive: Boolean = false): MhProgram {
        val pool = if (reactive) when (section) {
            // every beat a new place or a nod: the heads answer the music, they do not draw figures
            "calm", "standby", "intro" -> listOf(MhProgram.NOD, MhProgram.SYM_SWEEP)
            else -> listOf(MhProgram.RANDOM, MhProgram.NOD, MhProgram.RANDOM)
        } else if (disco) when (section) {
            // fast and showy, but always a pattern: no random jumps
            "calm", "standby", "intro" -> listOf(MhProgram.SYM_SWEEP, MhProgram.FAN)
            "build" -> listOf(MhProgram.NOD, MhProgram.CROSS, MhProgram.SYM_SWEEP)
            "peak", "drop" -> listOf(MhProgram.CIRCLE, MhProgram.EIGHT, MhProgram.CROSS, MhProgram.SYM_SWEEP, MhProgram.NOD)
            else -> listOf(MhProgram.CIRCLE, MhProgram.EIGHT, MhProgram.SYM_SWEEP, MhProgram.PARALLEL)
        } else when (section) {
            "calm", "standby", "intro" -> listOf(MhProgram.FAN, MhProgram.SYM_SWEEP, MhProgram.TOUR)
            "build" -> listOf(MhProgram.NOD, MhProgram.FAN, MhProgram.CROSS)
            "peak", "drop" -> listOf(MhProgram.CIRCLE, MhProgram.CROSS, MhProgram.RANDOM, MhProgram.EIGHT, MhProgram.NOD)
            else -> listOf(MhProgram.SYM_SWEEP, MhProgram.PARALLEL, MhProgram.EIGHT, MhProgram.CIRCLE, MhProgram.TOUR)
        }
        val choices = pool.filter { it != program }.ifEmpty { pool }
        return choices[rng.nextInt(choices.size)]
    }

    fun step(dt: Float, a: AudioFeatures, beat: Boolean, kick: Boolean, drop: Boolean, rq: Request, sides: IntArray) {
        val bpm = if (a.bpm in 60f..200f) a.pulseBpm else 110f
        val disco = rq.feel == "disco"
        val sync = rq.feel == "sync"        // figures as in disco, but locked to the beat: the turning points fall on the beats
        val reactive = rq.feel == "reactive"
        if (kick) kickEnv = 1f
        kickEnv *= exp(-dt * 7f)
        val dj = rq.mode == Mode.DJ
        var rate = 1f                      // movement cycles relative to tempo
        var dim: Float
        when (rq.mode) {
            Mode.CHALET -> {
                program = MhProgram.HOME
                dim = if (rq.chaletHeads) 0.35f else 0f
            }
            Mode.LOUNGE -> {
                // a scene may ask for one movement; otherwise slow figures and a tour of the walls and the ceiling take turns
                if (rq.program != null && rq.program != MhProgram.FAN) program = rq.program
                else if (program != MhProgram.FAN && program != MhProgram.TOUR && program != MhProgram.SYM_SWEEP || beatsInProgram >= programLen) {
                    program = when (program) { MhProgram.FAN -> MhProgram.TOUR; MhProgram.TOUR -> MhProgram.SYM_SWEEP; else -> MhProgram.FAN }
                    beatsInProgram = 0; programLen = 64
                }
                rate = if (rq.lively) 0.5f else 0.2f
                dim = (if (rq.lively) 0.25f else 0.2f) + 0.05f * sin(phase * 0.2f)          // 15–30 %: projections, not beams
            }
            Mode.PARTY -> {
                if (drop) { program = MhProgram.CROSS; beatsInProgram = 0; programLen = 16; flash = 1f }
                else if (program == MhProgram.HOME || program == MhProgram.MANUAL || beatsInProgram >= programLen && beat) {
                    program = pick(rq.section, disco || sync, reactive); beatsInProgram = 0
                    // phrases of different lengths, so that the show never falls into one visible loop
                    programLen = (if (disco) intArrayOf(16, 16, 32) else intArrayOf(16, 32, 32, 64))[rng.nextInt(if (disco) 3 else 4)]
                }
                rate = if (sync) (if (rq.section == "calm" || rq.section == "standby") 0.5f else 1f)      // whole or half tempo only
                       else when (rq.section) { "calm", "standby" -> 0.35f; "peak", "drop" -> 1f; else -> 0.6f } * (if (disco) 1.4f else 1f)
                val look = rq.look
                if (look != null) { program = look.program; rate *= look.speed }
                dim = when {
                    // picked by hand: the heads stay lit in a silent room and only breathe with the music when there is some
                    look != null -> look.dimmer * when {
                        look.program == MhProgram.HOME -> 1f
                        a.silent -> 0.8f
                        reactive -> 0.1f + 0.9f * max(max(a.bass, a.sub).coerceIn(0f, 1f), kickEnv)
                        else -> 0.55f + 0.45f * a.energy.coerceIn(0f, 1f)
                    }
                    a.silent && a.silenceS > 3f -> 0f
                    // the beam is the bass: it jumps up on every kick and falls back between them
                    reactive -> (0.1f + 0.9f * max(max(a.bass, a.sub).coerceIn(0f, 1f), kickEnv)) * (1f - 0.6f * rq.still)
                    else -> (0.25f + 0.75f * a.energy.coerceIn(0f, 1f)) * (1f - 0.6f * rq.still)
                }
            }
            Mode.DJ -> {
                program = rq.program ?: MhProgram.HOME
                dim = 1f
            }
        }
        if (beat) { beatsInProgram++; beatsInColor++; beatsInGobo++; beats++ }
        phase += dt * bpm / 60f * rate * rq.speed * (1f - rq.still.coerceIn(0f, 1f))
        if (sync && rq.mode == Mode.PARTY && !a.silent && rq.still < 0.5f) {
            // pulled gently onto the beat grid of the song (a figure is 8 beats long): a sweep turns round on a beat
            var d = (a.pulse % 16f * rate + 2f - phase) % 8f
            if (d > 4f) d -= 8f else if (d < -4f) d += 8f
            phase += d * min(1f, dt * 1.5f)
        }

        // colour, gobo and prism change on phrase boundaries and where the music changes – never on every beat
        val sectionChanged = rq.mode == Mode.PARTY && rq.section != lastSection
        lastSection = rq.section
        val auto = rq.mode != Mode.CHALET
        val colorEvery = when { rq.mode == Mode.LOUNGE -> 48; reactive -> 4; disco -> 8; else -> 16 }
        if (auto && (beatsInColor >= colorEvery && beat || drop || sectionChanged && beatsInColor >= 4)) {
            beatsInColor = 0; colorK = (colorK + 0.23f + rng.nextFloat() * 0.2f) % 1f; hold = 0.12f
        }
        if (rq.goboCount > 1) {
            val goboEvery = when { rq.mode == Mode.LOUNGE -> 96; reactive -> 8; disco -> 16; else -> 32 }
            if (!auto) gobo = 0
            else if (beatsInGobo >= goboEvery && beat || sectionChanged && beatsInGobo >= 8 || (rq.mode == Mode.LOUNGE || rq.projection) && gobo == 0) {
                beatsInGobo = 0; hold = 0.15f
                // in Lounge the heads paint the walls: always a pattern, never the plain open beam
                gobo = if (rq.mode == Mode.LOUNGE || rq.projection) 1 + rng.nextInt(rq.goboCount - 1) else rng.nextInt(rq.goboCount)
            }
        } else gobo = 0
        if (rq.prismCount > 1) {
            val want = when {
                rq.mode != Mode.PARTY && !dj -> false
                dj -> prism > 0
                disco -> rq.section != "calm" && rq.section != "standby" && (beats / 32) % 2 == 0
                reactive -> rq.section == "peak" || rq.section == "drop" || rq.section != "calm" && rq.section != "standby" && (beats / 16) % 2 == 1
                else -> rq.section == "peak" || rq.section == "drop"
            }
            if (want != (prism > 0)) { prism = if (want) 1 + rng.nextInt(rq.prismCount - 1) else 0; hold = maxOf(hold, 0.12f) }
        } else prism = 0
        val settled = rq.palette === prevPal             // a palette that is fading over is a new object every frame
        prevPal = rq.palette
        val par = program == MhProgram.PARALLEL
        if (latchedPal == null || colorK != latchedK || par != latchedPar || settled && rq.palette !== latchedPal) {
            if (latchedPal != null && colorK == latchedK && par == latchedPar) hold = maxOf(hold, 0.12f)
            latchedPal = rq.palette; latchedK = colorK; latchedPar = par
            for (i in 0 until count) {
                // complementary movement gets complementary colours, symmetric the same colour
                val off = if (par && i % 2 == 1) 0.5f else 0f
                colRgb[i] = brightRgb(litColour(rq.palette, colorK + off))
                ringRgb[i] = litColour(rq.palette, colorK + off + 0.33f)   // the ring: a second colour of the same palette
            }
        }
        // in the very lively style the wheels turn under the light: a dark gap would land exactly on the kick
        hold = if (reactive) 0f else (hold - dt).coerceAtLeast(0f)
        if (kick && rq.mode == Mode.PARTY) flash = maxOf(flash, if (reactive) 1f else 0.5f)
        flash *= exp(-dt * 5f)
        dim = (dim + 0.3f * flash * (rq.look?.dimmer ?: 1f)).coerceIn(0f, 1f) * rq.dimmer

        if (program != lastProgram) { lastProgram = program; if (program != MhProgram.MANUAL) ease = 0f }
        ease = min(1f, ease + dt / (if (rq.mode == Mode.LOUNGE) 6f else if (dj) 1.5f else 2f))
        val w = 2f * PI.toFloat() * phase / 8f          // one cycle = 8 beats
        val stop = floor(phase / 8f).toInt()            // the tour moves on once a cycle
        val pulse = exp(-a.beatPhase * 3f)
        for (i in 0 until count) {
            val side = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }.toFloat()
            val m = if (dj) rq.manual.getOrNull(i) else null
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
                    if (beat && (reactive || beatsInProgram % 2 == 0)) { val x = rng.nextFloat() * 2f - 1f; val y = rng.nextFloat() * 2f - 1f
                        for (k in 0 until count) { val sd = sides.getOrElse(k) { 1 }.toFloat(); rnd[k][0] = if (rq.symmetric) sd * x else rng.nextFloat() * 2f - 1f; rnd[k][1] = y } }
                    tx = rnd[i][0]; ty = rnd[i][1]
                }
                MhProgram.TOUR -> {
                    // from one saved place to the next (a wall, the ceiling, the floor); without saved places, a mirrored default round
                    val saved = rq.positions.getOrNull(i).orEmpty()
                    if (saved.isNotEmpty()) { val p = saved[Math.floorMod(stop, saved.size)]; tx = p.x; ty = p.y }
                    else { val p = DEFAULT_TOUR[Math.floorMod(stop, DEFAULT_TOUR.size)]; tx = side * p[0]; ty = p[1] }
                }
                MhProgram.MANUAL -> { tx = m?.x ?: 0f; ty = m?.y ?: 0f }
            }
            // slew limiting keeps the motion smooth and protects the mechanics; into a new figure the heads glide, they do not snap
            val full = when (program) { MhProgram.TOUR -> if (rq.mode == Mode.LOUNGE) 0.9f else 2.2f; MhProgram.RANDOM, MhProgram.MANUAL -> 6f; else -> 12f }
            val soft = minOf(full, if (rq.mode == Mode.LOUNGE || rq.mode == Mode.CHALET) 0.7f else 2.5f)
            val k = min(1f, dt * (soft + (full - soft) * ease * ease))
            target[i][0] += (tx - target[i][0]) * k
            target[i][1] += (ty - target[i][1]) * k
            val h = heads[i]
            val aim = rq.aims?.getOrNull(i)
            if (aim != null) { target[i][0] = aim.x; target[i][1] = aim.y; ease = 0f }        // after the figure the programs glide on from here
            h.px = target[i][0].coerceIn(-1f, 1f); h.py = target[i][1].coerceIn(-1f, 1f)
            var want = if (aim != null) dim * aim.dim else if (m != null) m.dimmer.coerceIn(0f, 1f) * rq.dimmer else dim
            if (hold > 0f) want = 0f
            level[i] += (want - level[i]) * min(1f, dt * (if (want > level[i]) (if (reactive) 40f else 10f) else if (reactive || aim != null) 9f else 3f))
            h.dimmer = level[i]
            h.strobe = if (rq.strobe && rq.mode != Mode.CHALET && rq.mode != Mode.LOUNGE && flash > 0.6f) 0.6f else 0f
            h.gobo = m?.gobo ?: gobo
            h.prism = (m?.prism ?: prism).coerceIn(0, maxOf(0, rq.prismCount - 1))
            h.focus = m?.focus ?: -1f
            h.speed = if (m != null && program == MhProgram.MANUAL) m.speed.coerceIn(0f, 1f) else 1f
            h.rgb = when {
                rq.mode == Mode.CHALET -> rgbInt(rq.tint)
                aim != null -> if (aim.rgb >= 0) aim.rgb else colRgb[i]
                m?.color != null -> m.color
                else -> colRgb[i]
            }
            // the ring around the lens breathes with the beat
            val ringColor = ringRgb[i]
            h.ring = when {
                rq.mode == Mode.CHALET -> if (rq.chaletHeads) scaleRgb(rq.tint, 0.4f) else 0
                m?.ring != null -> m.ring
                dj -> brightRgb(ringColor)
                rq.mode == Mode.LOUNGE -> scaleRgb(ringColor, 0.45f)
                a.silent && a.silenceS > 3f && rq.look == null -> 0
                rq.look != null && a.silent -> scaleRgb(ringColor, 0.7f * rq.look.dimmer)
                reactive -> scaleRgb(ringColor, 0.15f + 0.85f * max(max(a.bass, a.sub).coerceIn(0f, 1f), kickEnv))
                else -> scaleRgb(ringColor, 0.3f + 0.7f * pulse)
            }
        }
    }

    companion object {
        /** A round for a room without haze, where the light is seen where it lands: ceiling, side wall, floor, across. */
        private val DEFAULT_TOUR = arrayOf(floatArrayOf(0.7f, 0.75f), floatArrayOf(0.9f, 0.1f), floatArrayOf(0.25f, -0.6f), floatArrayOf(-0.3f, 0.4f))
    }
}

/** A colour of the palette near [v] that is a colour: palettes that pass through black (fire, embers) have dark stretches. */
fun litColour(pal: Palette, v: Float): FloatArray {
    for (j in 0 until 8) { val c = pal.rgb(v + j * 0.13f); if (maxOf(c[0], c[1], c[2]) >= 0.25f) return c }
    return floatArrayOf(1f, 1f, 1f)
}

/** Colour at full brightness (wheel colours have no dark shades). */
fun brightRgb(c: FloatArray): Int {
    val m = maxOf(c[0], c[1], c[2], 1e-3f)
    return rgbInt(floatArrayOf(c[0] / m, c[1] / m, c[2] / m))
}

/** The hue of [c] at brightness [k] (never 0, which would mean "ring off"). */
fun scaleRgb(c: FloatArray, k: Float): Int {
    val m = maxOf(c[0], c[1], c[2], 1e-3f)
    return rgbInt(floatArrayOf(c[0] / m * k, c[1] / m * k, c[2] / m * k)).let { if (it == 0 && k > 0f) 0x010101 else it }
}

fun rgbInt(c: FloatArray): Int =
    ((c[0].coerceIn(0f, 1f) * 255f).toInt() shl 16) or ((c[1].coerceIn(0f, 1f) * 255f).toInt() shl 8) or (c[2].coerceIn(0f, 1f) * 255f).toInt()
