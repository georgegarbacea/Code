package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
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
    var turn: Float = -1f,                 // how fast the turning prism goes round, 0..1, or -1 = as its slot says
    var spin: Float = 0f,                  // how far it has got, in rounds: only for the drawing on the screen, the head does not tell
) {
    fun copy(dimmer: Float = this.dimmer, ring: Int = this.ring) = HeadState(px, py, rgb, gobo, dimmer, strobe, prism, focus, ring, speed, turn, spin)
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
    SPIN("Rotire în toată camera"),
    WHIP("Lovituri pe ritm"),
    CHASE("Pe rând"),
    WALL("Ca panourile"),
    SHOW("Show de scenă"),
    ROOM("Prin cameră (după hartă)"),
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
    val feel: String = "sync",            // normal | soft | disco | reactive | sync (locked to the beats, like the wall)
    val section: String = "groove",       // calm | groove | peak | drop
    val palette: String = "current",      // "current" = the colours the wall shows; otherwise a palette id (e.g. "rainbow")
    val gobo: Boolean = false,            // true = let patterns (gobos) turn in the beam
    val strobe: Boolean = false,          // true = strobe on the beats (only if the installation allows strobe)
    val dimmer: Float = 1f,               // overall level of this look, 0..1
    val speed: Float = 1f,                // movement speed of this look, relative to the Speed slider
    val optics: HeadOptics? = null,       // what this look puts into the beam; null = what goes with the picture on the wall
    val mix: List<MhProgram> = emptyList(),   // these figures take turns, a new one every 16 beats and at every drop
) {
    val auto: Boolean get() = id == "auto"
}

object HeadFxLib {
    /** The gallery on the Heads page, in the order it is shown. The first one, "auto", follows the party. */
    val list: List<HeadFx> = listOf(
        HeadFx("auto",    "🎉 Urmează petrecerea"),
        HeadFx("club",    "🕺 Club (de toate)",     MhProgram.SPIN, section = "peak", gobo = true,
            mix = listOf(MhProgram.SPIN, MhProgram.SYM_SWEEP, MhProgram.WHIP, MhProgram.CIRCLE, MhProgram.CROSS, MhProgram.CHASE, MhProgram.EIGHT, MhProgram.RANDOM)),
        HeadFx("show",    "🎬 Show de scenă",       MhProgram.SHOW,      section = "peak"),
        HeadFx("room",    "🗺 Harta camerei",       MhProgram.ROOM,      section = "peak"),
        HeadFx("panels",  "🔗 Ca panourile",        MhProgram.WALL),
        HeadFx("spin",    "🌀 Rotire prin cameră",  MhProgram.SPIN,      section = "peak"),
        HeadFx("sweep",   "↔\uFE0F Baleiaj",        MhProgram.SYM_SWEEP),
        HeadFx("whip",    "💥 Lovituri pe ritm",    MhProgram.WHIP,      section = "peak",   gobo = true),
        HeadFx("chase",   "👯 Pe rând",             MhProgram.CHASE,     section = "peak"),
        HeadFx("circle",  "⭕ Cercuri",             MhProgram.CIRCLE,    section = "peak"),
        HeadFx("eight",   "∞ Opt",                  MhProgram.EIGHT,     section = "peak"),
        HeadFx("cross",   "✖\uFE0F Încrucișat",     MhProgram.CROSS,     section = "peak"),
        HeadFx("jump",    "🎲 Salturi",             MhProgram.RANDOM,    section = "peak"),
        HeadFx("beat",    "🥁 Pe bas",              MhProgram.NOD,       feel = "reactive", section = "peak"),
        HeadFx("gobo",    "✨ Modele rotite",       MhProgram.CIRCLE,    gobo = true, optics = HeadOptics.KALEIDO),
        HeadFx("strobe",  "⚡ Stroboscop",          MhProgram.CROSS,     section = "peak",   strobe = true, optics = HeadOptics.BEAM),
        HeadFx("fan",     "🌬\uFE0F Evantai lent",  MhProgram.FAN),
        HeadFx("rainbow", "🌈 Curcubeu lent",       MhProgram.SYM_SWEEP, section = "calm",   palette = "rainbow", speed = 0.6f),
        HeadFx("spot",    "🎯 Spot fix",            MhProgram.HOME,      section = "peak", optics = HeadOptics.BEAM),
        HeadFx("home",    "🏠 Acasă (parcare)",     MhProgram.HOME,      feel = "soft", section = "calm",   dimmer = 0.06f, speed = 0.3f, optics = HeadOptics.BEAM),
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
        val tilt = (fx.tiltCenterDeg + y * fx.tiltSpanDeg).coerceIn(0f, fx.tiltRange(p))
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
            val t16 = (tilt / fx.tiltRange(p) * 65535f).roundToInt().coerceIn(0, 65535)
            put(dmx, fx, p.pan, p16 shr 8); put(dmx, fx, p.panFine, p16 and 255)
            put(dmx, fx, p.tilt, t16 shr 8); put(dmx, fx, p.tiltFine, t16 and 255)
            put(dmx, fx, p.speed, (p.speedSlowest + (p.speedFastest - p.speedSlowest) * s.speed.coerceIn(0f, 1f)).roundToInt())
        }
        val m = master.coerceIn(0f, 1f)
        var dim = min((s.dimmer * m).coerceIn(0f, 1f), min(fx.maxDimmer, cap))
        if (fx.avoid?.contains(s.px, s.py) == true) dim = 0f           // the beam is crossing a protected zone
        if (inTheEyes(fx, p, s.px, s.py)) dim = 0f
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
        if (p.prisms.isNotEmpty()) { val slot = p.prisms[s.prism.coerceIn(0, p.prisms.size - 1)].dmx
            put(dmx, fx, p.prism, if (s.turn >= 0f && p.prismFast > p.prismSlow && slot in p.prismSlow..p.prismFast) (p.prismSlow + (p.prismFast - p.prismSlow) * s.turn.coerceIn(0f, 1f)).roundToInt() else slot) }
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
    private var push = 0f
    private var hit = 0f                   // 1 on a beat, nearly 0 when the next one comes
    private var sinceHit = 9f
    private var twice = false              // at double tempo: the strong parts
    private var calm = false               // and at a quarter of it: the quietest music
    private var half = false               // the figures run at half tempo: a verse, a quiet passage
    /** A wheel is on its way: the beam is dark for that moment. */
    val turning: Boolean get() = hold > 0f
    /** The hit of the beat, 1 falling to nearly 0: the wall pumps with the very same one. */
    val hitNow: Float get() = min(1f, hit * 1.25f)
    private var leapS = 1f                 // seconds from one stroke of the whip to the next
    private var beatS = 0.5f
    private var lag = 0f                   // the lag of the motors, in beats of the figure
    private var shownPicture = ""
    private var patternN = 0
    private var prismBeats = 0             // beats the turning prism of a drop still stays
    private var kickEnv = 0f               // 1 on a kick, gone after a fraction of a second
    private val target = Array(count) { floatArrayOf(0f, 0f) }
    private val rnd = Array(count) { floatArrayOf(0f, 0f) }
    private val rndNext = Array(count) { floatArrayOf(0f, 0f) }
    private val level = FloatArray(count)
    private val sinceColor = FloatArray(count) { 9f }
    private var lastLook: HeadFx? = null
    private var lastWhole = 0
    private val aimAt = FloatArray(2)
    val currentProgram: MhProgram get() = program
    /** Somebody else has been leading the heads: from here on they go from where they are. */
    fun follow() { for (i in 0 until count) { target[i][0] = heads[i].px; target[i][1] = heads[i].py; level[i] = heads[i].dimmer }; ease = 0f }

    class Request(
        val mode: Mode, val section: String, val program: MhProgram?,
        val dimmer: Float, val speed: Float, val symmetric: Boolean,
        val palette: Palette, val goboCount: Int, val strobe: Boolean, val chaletHeads: Boolean, val tint: FloatArray,
        val lively: Boolean = false,
        val glow: Float = 0f,              // the light in a slow evening, where the heads are to be seen; 0 = as in every other scene
        val still: Float = 0f,             // 1 = the room is silent: the programmed movement holds where it is
        val feel: String = "normal",       // soft | normal | disco – how lively a Party style wants the heads
        val prismCount: Int = 0,           // values of the prism channel, the first one being "no prism"
        val manual: List<HeadManual> = emptyList(),          // per head, used in DJ (manual) mode
        val positions: List<List<SavedPos>> = emptyList(),   // per head: the places saved at calibration
        val aims: List<HeadAim>? = null,   // a figure shared with the wall decides where the heads point and when they are lit
        val projection: Boolean = false,   // the figure paints the walls: always a pattern
        val limits: List<HeadLimits> = emptyList(),          // per head: how far and how fast it may turn, and whether it stands on the floor
        val wall: WallLight? = null,       // what the LED wall shows: where its light is and which colour it has
        val wallRgb: IntArray? = null,     // per head: the colour of its half of the wall, as the head can show it; null = own colours
        val optics: HeadOptics? = null,    // patterns and prism that go with [picture]; null = the older free choice
        val picture: String = "",          // the effect on the wall
        val part: SongPart = SongPart.VERSE, val tension: Float = 0f,      // where the song is, for the figures that tell a story
        val room: List<Map<RoomPlace, SavedPos>> = emptyList(), val mapped: Boolean = false,      // per head: the map of the room; mapped = complete enough for the figures
        val drive: Float = 1f,             // how strong the music is right now, 0..1: it sets the pace of the movement
        val bigPicture: Boolean = false,   // no haze in the air: an open beam is but a dot on the wall, so there is nearly always a pattern in it, spread by the prism
        val deep: Boolean = false,         // the light falls to nothing between the beats
        val dark: Boolean = false,         // the light is out for a moment (before a known drop): the wheels may turn at once
        val figures: IntArray? = null, val cuts: Int = 0,          // pictures of the stage show that go with the wall: for these eight beats and for the next; a new count = at once
        val gobo: Int = -1, val prism: Int = -1,             // chosen by hand on the Heads page; -1 = they go with the music
        val look: HeadFx? = null,          // a look picked on the Heads page: its figure, its light, with or without music
    )

    private fun pick(section: String, disco: Boolean, reactive: Boolean = false): MhProgram {
        val pool = if (reactive) when (section) {
            // every beat a new place or a nod: the heads answer the music, they do not draw figures
            "calm", "standby", "intro" -> listOf(MhProgram.NOD, MhProgram.SYM_SWEEP)
            else -> listOf(MhProgram.RANDOM, MhProgram.NOD, MhProgram.WHIP)
        } else if (disco) when (section) {
            // fast and showy, but always a pattern: no random jumps
            "calm", "standby", "intro" -> listOf(MhProgram.SYM_SWEEP, MhProgram.FAN)
            "build" -> listOf(MhProgram.NOD, MhProgram.CROSS, MhProgram.SYM_SWEEP)
            "peak", "drop" -> listOf(MhProgram.SPIN, MhProgram.CIRCLE, MhProgram.EIGHT, MhProgram.CROSS, MhProgram.SYM_SWEEP, MhProgram.WHIP)
            else -> listOf(MhProgram.CIRCLE, MhProgram.EIGHT, MhProgram.SYM_SWEEP, MhProgram.PARALLEL, MhProgram.SPIN)
        } else when (section) {
            "calm", "standby", "intro" -> listOf(MhProgram.FAN, MhProgram.SYM_SWEEP, MhProgram.TOUR)
            "build" -> listOf(MhProgram.NOD, MhProgram.FAN, MhProgram.CROSS)
            "peak", "drop" -> listOf(MhProgram.SPIN, MhProgram.CIRCLE, MhProgram.CROSS, MhProgram.RANDOM, MhProgram.EIGHT, MhProgram.NOD)
            else -> listOf(MhProgram.SYM_SWEEP, MhProgram.PARALLEL, MhProgram.EIGHT, MhProgram.CIRCLE, MhProgram.TOUR)
        }
        val choices = pool.filter { it != program }.ifEmpty { pool }
        return choices[rng.nextInt(choices.size)]
    }

    fun step(dt: Float, a: AudioFeatures, heard: Boolean, kick: Boolean, drop: Boolean, rq: Request, sides: IntArray) {
        // a look picked by hand goes on in a silent room, on beats of its own
        val whole = floor(phase).toInt()
        val beat = heard || rq.look != null && a.silent && whole != lastWhole
        lastWhole = whole
        val bpm = if (a.bpm in 48f..200f) a.pulseBpm else 110f
        val disco = rq.feel == "disco"
        val sync = rq.feel == "sync"        // figures as in disco, but locked to the beat: the turning points fall on the beats
        val reactive = rq.feel == "reactive"
        if (kick) kickEnv = 1f
        kickEnv *= exp(-dt * 7f)
        // the pulse of the light: one hit per beat, whatever the tempo; never more than about three in a second
        sinceHit += dt
        if ((heard || kick) && !a.silent && sinceHit > 0.3f) { hit = 1f; sinceHit = 0f }
        hit *= exp(-dt * bpm / 60f * 3f)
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
                dim = (if (rq.glow > 0f) rq.glow else if (rq.lively) 0.25f else 0.2f) + 0.05f * sin(phase * 0.2f)          // 15–30 %: projections, not beams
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
                if (look != null) {
                    if (look.mix.isEmpty()) program = look.program
                    else if (look !== lastLook || drop || beat && beatsInProgram >= 16) {
                        val next = look.mix.filter { it != program }
                        program = if (look !== lastLook) look.mix[0] else next[rng.nextInt(next.size)]
                        beatsInProgram = 0
                    } else if (program !in look.mix) program = look.mix[0]
                    rate = (if (look.section == "calm") 0.5f else 1f) * look.speed
                }
                lastLook = look
                dim = when {
                    // picked by hand: the heads stay lit in a silent room and only breathe with the music when there is some
                    look != null -> look.dimmer * when {
                        look.program == MhProgram.HOME -> 1f
                        a.silent -> 0f                                // no music, no light
                        reactive -> max(max(a.bass, a.sub).coerceIn(0f, 1f), kickEnv)
                        else -> 1f                                    // the wall sets the level, head by head (see [follow])
                    }
                    a.silent && a.silenceS > 3f -> 0f
                    // the beam is the bass: it jumps up on every kick and falls back between them
                    reactive -> (0.1f + 0.9f * max(max(a.bass, a.sub).coerceIn(0f, 1f), kickEnv)) * (1f - 0.6f * rq.still)
                    rq.wall != null && rq.limits.any { it.onFloor } -> 1f - 0.6f * rq.still
                    else -> (0.25f + 0.75f * a.energy.coerceIn(0f, 1f)) * (1f - 0.6f * rq.still)
                }
            }
            Mode.DJ -> {
                program = rq.program ?: MhProgram.HOME
                dim = 1f
            }
        }
        // quiet music, slow figures; strong music, full pace – in halves, so that the turning points stay on the beats
        if (rq.deep) { if (rq.drive < 0.36f) half = true else if (rq.drive > 0.46f) half = false; if (half) rate *= 0.5f
            if (rq.drive < 0.14f) calm = true else if (rq.drive > 0.2f) calm = false; if (calm && half && staged) rate *= 0.5f }
        // the strong part of the song goes at double tempo, as fast as the motors can; the slider moves the point where that begins.
        // Not with the floor in reach: there the beam would cross the height of the eyes, dark, twice as often
        val strong = rq.part == SongPart.CHORUS || rq.part == SongPart.DROP
        val from = (if (bpm < 105f) -0.2f else 0f) + if (rq.speed >= 1.25f) 0.55f else if (rq.speed <= 0.75f) 9f else if (strong) 0.75f else 0.9f
        twice = sync && rq.deep && !half && !staged && !a.silent && rate == 1f && program !in ONCE && !floor(rq) && rq.drive > (if (twice) from - 0.12f else from)
        if (twice) rate = 2f
        if (beat) { beatsInProgram++; beatsInColor++; beatsInGobo++; beats++ }
        phase += dt * bpm / 60f * rate * (if (sync && rq.deep && !a.silent) (if (rq.speed <= 0.6f) 0.5f else 1f) else rq.speed) * (1f - rq.still.coerceIn(0f, 1f))
        if (sync && rq.mode == Mode.PARTY && !a.silent && rq.still < 0.5f) {
            // pulled gently onto the beat grid of the song (a figure is 8 beats long): a sweep turns round on a beat
            var d = (a.pulse % 32f * rate * (if (rq.deep && rq.speed <= 0.6f) 0.5f else 1f) + (if (staged) 0f else 2f) - phase) % 8f          // a picture of the stage show begins with the bar
            if (d > 4f) d -= 8f else if (d < -4f) d += 8f
            if (rq.deep) d = d.coerceIn(-0.5f, 0.5f)            // after a change of pace: found again without a rush
            phase += d * min(1f, dt * 1.5f)
        }

        rq.figures?.let { f -> val n = floor(phase / 8f).toInt()
            if (rq.cuts != cutsSeen) { cutsSeen = rq.cuts; figNow = f[0] } else if (n != eight) figNow = figNext
            eight = n; if (phase - 8f * n < 7f) figNext = f[1] }          // the wall may be a moment ahead at the change

        // colour, gobo and prism change on phrase boundaries and where the music changes – never on every beat
        val sectionChanged = rq.mode == Mode.PARTY && rq.section != lastSection
        lastSection = rq.section
        val auto = rq.mode != Mode.CHALET
        val colorEvery = when { rq.mode == Mode.LOUNGE -> 48; reactive -> 4; disco -> 8; else -> 16 }
        if (auto && (beatsInColor >= colorEvery && beat || drop || sectionChanged && beatsInColor >= 4)) {
            beatsInColor = 0; colorK = (colorK + 0.23f + rng.nextFloat() * 0.2f) % 1f
            if (rq.wallRgb == null) hold = WHEEL_S          // dressed by the wall the wheel does not turn here: no dark gap on the beat
        }
        val offBeat = a.silent || a.beatPhase in 0.48f..0.7f
        val optics = rq.optics
        if (optics != null) {
            // the beam goes with the picture on the wall; the wheels turn on a beat, in the dark, and not at every whim of the director
            if (drop && !a.silent) prismBeats = 8 else if (beat && prismBeats > 0) prismBeats--
            val fresh = rq.picture != shownPicture
            if (beat && (fresh && beatsInGobo >= 4 || shownPicture.isEmpty() || beatsInGobo >= optics.every)) { beatsInGobo = 0; shownPicture = rq.picture; patternN++ }
            val on = HeadOptics.of(shownPicture).takeIf { rq.look?.optics == null && shownPicture.isNotEmpty() } ?: optics
            val big = rq.bigPicture && rq.look?.optics != HeadOptics.BEAM
            val g = if (rq.gobo >= 0) rq.gobo else if (on.gobo || rq.projection || big) HeadOptics.pattern(shownPicture, patternN, rq.goboCount) else 0
            val pr = (if (rq.prism >= 0) rq.prism else if (prismBeats > 0 || program == MhProgram.SHOW && picture(rq) == 7) 2 else if (big) maxOf(on.prism, 1 + patternN % 2) else on.prism).coerceIn(0, maxOf(0, rq.prismCount - 1))
            // the wheels turn between two beats, where the light is down anyway, and are there for the next one
            if (offBeat) { if (g != gobo) { gobo = g; hold = WHEEL_S }; if (pr != prism) { prism = pr; hold = maxOf(hold, 0.15f) } }
        } else if (rq.goboCount > 1 && rq.gobo < 0) {
            val goboEvery = when { rq.look != null -> 8; rq.mode == Mode.LOUNGE -> 96; reactive -> 8; disco -> 16; else -> 32 }
            if (!auto) gobo = 0
            else if (beatsInGobo >= goboEvery && beat || sectionChanged && beatsInGobo >= 8 || (rq.mode == Mode.LOUNGE || rq.projection) && gobo == 0) {
                beatsInGobo = 0; hold = 0.15f
                // in Lounge the heads paint the walls: always a pattern, never the plain open beam
                gobo = if (rq.mode == Mode.LOUNGE || rq.projection) 1 + rng.nextInt(rq.goboCount - 1) else rng.nextInt(rq.goboCount)
            }
        } else gobo = max(0, rq.gobo)
        if (optics != null) {} else if (rq.prismCount > 1 && rq.prism < 0) {
            val want = when {
                rq.look != null -> rq.look.mix.isNotEmpty() && (beats / 16) % 3 == 2        // a prism shares the light out: not too often
                rq.mode != Mode.PARTY && !dj -> false
                dj -> prism > 0
                disco -> rq.section != "calm" && rq.section != "standby" && (beats / 32) % 2 == 0
                reactive -> rq.section == "peak" || rq.section == "drop" || rq.section != "calm" && rq.section != "standby" && (beats / 16) % 2 == 1
                else -> rq.section == "peak" || rq.section == "drop"
            }
            if (want != (prism > 0)) { prism = if (want) 1 + rng.nextInt(rq.prismCount - 1) else 0; hold = maxOf(hold, 0.12f) }
        } else prism = max(0, rq.prism)
        val settled = rq.palette === prevPal             // a palette that is fading over is a new object every frame
        prevPal = rq.palette
        val par = program == MhProgram.PARALLEL
        if (rq.wallRgb != null) latchedPal = null
        else if (latchedPal == null || colorK != latchedK || par != latchedPar || settled && rq.palette !== latchedPal) {
            if (latchedPal != null && colorK == latchedK && par == latchedPar) hold = maxOf(hold, 0.12f)
            latchedPal = rq.palette; latchedK = colorK; latchedPar = par
            for (i in 0 until count) {
                // complementary movement gets complementary colours, symmetric the same colour
                val off = if (par && i % 2 == 1) 0.5f else 0f
                colRgb[i] = brightRgb(litColour(rq.palette, colorK + off))
                ringRgb[i] = litColour(rq.palette, colorK + off + 0.33f)   // the ring: a second colour of the same palette
            }
        }
        // the colours of the wall: a head shows what its half of the wall shows; the wheel turns on a beat, and only for another colour
        val wallRgb = rq.wallRgb
        if (wallRgb != null) for (i in 0 until count) {
            val want = wallRgb.getOrElse(i) { 0xFFFFFF }
            sinceColor[i] += dt
            val rest = when { rq.mode == Mode.LOUNGE -> 4f; rq.look != null || disco || reactive -> 0.9f; else -> 1.9f }     // a wheel is a motor: no rattling
            if (want != colRgb[i] && (sinceColor[i] > rest || rq.dark && sinceColor[i] > 0.3f) && (offBeat || rq.dark || sinceColor[i] > rest + 0.6f)) { colRgb[i] = want; sinceColor[i] = 0f; hold = WHEEL_S }
            // the ring shows the colour of the beam, so that a head is one colour; while the colours of the wheel are unknown, that of the wall
            val raw = if (colRgb[i] != 0xFFFFFF) colRgb[i] else rq.wall?.rgb?.get(if (sides.getOrElse(i) { 1 } < 0) 0 else 1) ?: want
            ringRgb[i][0] = (raw shr 16 and 255) / 255f; ringRgb[i][1] = (raw shr 8 and 255) / 255f; ringRgb[i][2] = (raw and 255) / 255f
        }
        // in the very lively style the wheels turn under the light: a dark gap would land exactly on the kick
        hold = if (reactive) 0f else (hold - dt).coerceAtLeast(0f)
        if (kick && rq.mode == Mode.PARTY) flash = maxOf(flash, if (reactive) 1f else 0.5f)
        flash *= exp(-dt * 5f)
        dim = (dim + 0.3f * flash * (rq.look?.dimmer ?: 1f)).coerceIn(0f, 1f) * rq.dimmer

        if (program != lastProgram) { lastProgram = program; bound.fill(Int.MIN_VALUE); stood.fill(9f); if (program != MhProgram.MANUAL) ease = 0f }
        ease = min(1f, ease + dt / (if (rq.mode == Mode.LOUNGE) 6f else if (dj) 1.5f else if (staged) 0.7f else if (rq.deep && rq.drive > 0.6f) 0.9f else 2f))
        // every beat gives the movement a push: fast on the hit, slow just before the next one, on the whole as far as the figure asks
        push += ((if (rq.deep && !a.silent) 0.55f + 0.3f * rq.drive else 0f) - push) * min(1f, dt * 2f)
        val spb = 60f / bpm
        // the motors are a little behind the orders: the turning points are asked for that much earlier
        val sway = push * rate / (2f * PI.toFloat()) * sin(2f * PI.toFloat() * a.beatPhase) + (if (sync && !a.silent) LAG_S / spb * rate * (1f - rq.still.coerceIn(0f, 1f)) else 0f)
        lag = if (sync && !a.silent) LAG_S / spb * rate else 0f; leapS = 2f * spb / rate; beatS = spb
round = if (reactive) 1 else if (rq.limits.any { it.tiltSpan > EYES_TO }) 4 else 2
        val jump = program == MhProgram.RANDOM && beat && beatsInProgram % round == 0
        val pulse = exp(-a.beatPhase * 3f)
        stage = if (!staged || a.silent) null else shown.also {
            it.beat = Math.floorMod(floor(phase).toInt(), 8); it.pos = (phase % 8f + 8f) % 8f; it.tension = rq.tension.coerceIn(0f, 1f)
            it.picture = if (rq.part == SongPart.BUILD) CLIMB else picture(rq); it.place = place(rq); it.out = min(1f, kotlin.math.abs(STRIKES[it.beat][0]) / 1.1f)
        }
        for (i in 0 until count) {
            val side = sides.getOrElse(i) { if (i % 2 == 0) -1 else 1 }.toFloat()
            val m = if (dj) rq.manual.getOrNull(i) else null
            val lim = rq.limits.getOrNull(i)
            prepare(i, side, dt, a, bpm, rate, jump, reactive, rq, sides, sway)
            val tx = aimAt[0]; val ty = aimAt[1]
            // slew limiting keeps the motion smooth and protects the mechanics; into a new figure the heads glide, they do not snap
            val full = if (bound[i] != Int.MIN_VALUE) 40f else when (program) { MhProgram.TOUR -> if (rq.mode == Mode.LOUNGE) 0.9f else 2.2f; MhProgram.RANDOM, MhProgram.MANUAL -> 6f; MhProgram.NOD -> 24f; MhProgram.SHOW, MhProgram.ROOM -> 30f; else -> if (twice) 22f else 12f }
            val soft = minOf(full, if (rq.mode == Mode.LOUNGE || rq.mode == Mode.CHALET) 0.7f else 2.5f)
            val k = min(1f, dt * (soft + (full - soft) * ease * ease))
            var dx = (tx - target[i][0]) * k; var dy = (ty - target[i][1]) * k
            if (lim?.onFloor == true) {                    // never asked for more than the motors do: a head that lags is off the beat
                val sx = lim.maxPan / max(1f, lim.panSpan) * dt; val sy = lim.maxTilt / max(1f, lim.tiltSpan) * dt
                dx = dx.coerceIn(-sx, sx); dy = dy.coerceIn(-sy, sy)
            }
            target[i][0] += dx; target[i][1] += dy
            val h = heads[i]
            val aim = rq.aims?.getOrNull(i)
            if (aim != null) { target[i][0] = aim.x; target[i][1] = aim.y; ease = 0f }        // after the figure the programs glide on from here
            h.px = target[i][0].coerceIn(-1f, 1f); h.py = target[i][1].coerceIn(-1f, 1f)
            var want = if (aim != null) dim * aim.dim else if (m != null) m.dimmer.coerceIn(0f, 1f) * rq.dimmer else dim
            if (aim == null && m == null) {
                if (program == MhProgram.CHASE && Math.floorMod(floor(phase / 2f).toInt() + i, 2) == 1) want *= 0.06f       // it travels in the dark while the other one shines
                if (program == MhProgram.WALL) want *= 0.3f + 0.7f * (rq.wall?.spot?.get(if (side < 0) 0 else 1)?.get(2) ?: 1f)
            }
            // like the wall: strong when the wall is bright, nearly gone when it is dark, full on a drop
            val follow = rq.wall != null && m == null && rq.mode == Mode.PARTY && !reactive && !a.silent && (rq.look != null || lim?.onFloor == true) && rq.look?.program != MhProgram.HOME
            if (follow) {
                val p = rq.wall!!.pulse[if (side < 0) 0 else 1]
                // in the stage show the beam is lit while it strikes, for the movement is what one sees, and out before the next beat
                val sustain = if (staged) 0.6f * (1f - smoothstep(0.42f, 0.62f, a.beatPhase)) else 0f
                want *= if (staged && shape[i] >= 0f) shape[i] * (0.08f + 0.92f * rq.drive.coerceIn(0f, 1f).pow(1.2f))         // the picture has a light of its own
                    else if (rq.deep) maxOf(sustain, min(1f, hit * 1.25f) * (0.75f + 0.25f * p), 0.2f * p * p) * (0.08f + 0.92f * rq.drive.coerceIn(0f, 1f).pow(1.2f))       // every beat a hit as strong as the wall is, then down to nothing; weak music, weak light
                    else 0.08f + 0.92f * maxOf(p * (0.6f + 0.4f * p), 0.55f * kickEnv, min(1f, flash)).coerceIn(0f, 1f)
            }
            if (staged && aim == null && m == null) want *= gate[i]
            if (hold > 0f) want = 0f
            level[i] += (want - level[i]) * min(1f, dt * (if (want > level[i]) (if (reactive || follow && rq.deep) 45f else if (follow) 25f else 10f) else if (follow && staged && shape[i] >= 0f) 45f else if (follow && rq.deep) 16f else if (reactive || aim != null || rq.look != null) 9f else 3f))
            if (hold > 0f) level[i] = 0f                       // at once: nobody is to see the other colours of the wheel pass by
            h.dimmer = level[i]
            h.strobe = if (rq.strobe && rq.mode != Mode.CHALET && rq.mode != Mode.LOUNGE && flash > 0.6f) 0.6f else 0f
            h.gobo = m?.gobo ?: gobo
            h.prism = (m?.prism ?: prism).coerceIn(0, maxOf(0, rq.prismCount - 1)); h.turn = -1f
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
                rq.look != null && a.silent -> if (rq.look.program == MhProgram.HOME) scaleRgb(ringColor, 0.7f * rq.look.dimmer) else 0
                // it lights the whole wall behind the head, and it cannot be dimmed: on with the hit, off in between, dark where the beam is
                rq.deep -> { val own = staged && shape[i] >= 0f && picture(rq) != BALLYHOO
                    if (if (own) shape[i] > 0.5f else hit > (if (rq.drive > 0.4f) 0.3f else 0.6f) && (!staged || gate[i] > 0.5f)) scaleRgb(ringColor, 1f) else 0 }
                reactive -> scaleRgb(ringColor, 0.15f + 0.85f * max(max(a.bass, a.sub).coerceIn(0f, 1f), kickEnv))
                else -> scaleRgb(ringColor, 0.3f + 0.7f * pulse)
            }
        }
    }

    /** Where the figure of the moment has head [i] at this place of the clock ([phase]): the result is in [aimAt]. */
    private fun figure(i: Int, side: Float, beatPhase: Float, jump: Boolean, reactive: Boolean, rq: Request, sides: IntArray, sway: Float = 0f, next: Boolean = false) {
        val w = 2f * PI.toFloat() * (phase + sway) / 8f          // one cycle = 8 beats
        val stop = floor(phase / 8f).toInt()                     // the tour moves on once a cycle
        val lim = rq.limits.getOrNull(i); val m = if (rq.mode == Mode.DJ) rq.manual.getOrNull(i) else null
        if (lim?.onFloor == true && program != MhProgram.MANUAL && !(program == MhProgram.TOUR && rq.positions.getOrNull(i).orEmpty().isNotEmpty()))
            floorFigure(i, side, w, beatPhase, jump, reactive, rq, lim, next)
        else when (program) {
            MhProgram.HOME -> { aimAt[0] = 0f; aimAt[1] = 0f }
            MhProgram.SYM_SWEEP -> { aimAt[0] = side * sin(w); aimAt[1] = 0.3f * sin(w * 0.5f) }
            MhProgram.PARALLEL -> { aimAt[0] = sin(w); aimAt[1] = side * 0.5f * sin(w * 0.7f) }
            MhProgram.CROSS -> { aimAt[0] = -side * (0.55f + 0.25f * sin(w)); aimAt[1] = 0.25f * sin(w * 2f) }
            MhProgram.CIRCLE -> { aimAt[0] = side * cos(w); aimAt[1] = sin(w) }
            MhProgram.EIGHT -> { aimAt[0] = side * sin(w); aimAt[1] = 0.7f * sin(2f * w) }
            MhProgram.FAN -> { aimAt[0] = side * (0.5f + 0.5f * sin(w * 0.5f)); aimAt[1] = -0.3f + 0.2f * sin(w * 0.25f) }
            MhProgram.NOD -> { aimAt[0] = side * 0.35f; aimAt[1] = -0.6f + 1.3f * nod(beatPhase, 4f) }
            MhProgram.RANDOM -> {
                if (jump && i == 0) { turnPlaces(); val x = rng.nextFloat() * 2f - 1f; val y = rng.nextFloat() * 2f - 1f
                    for (k in 0 until count) { val sd = sides.getOrElse(k) { 1 }.toFloat(); rndNext[k][0] = if (rq.symmetric) sd * x else rng.nextFloat() * 2f - 1f; rndNext[k][1] = y } }
                val r = if (next) rndNext else rnd; aimAt[0] = r[i][0]; aimAt[1] = r[i][1]
            }
            MhProgram.TOUR -> {
                // from one saved place to the next (a wall, the ceiling, the floor); without saved places, a mirrored default round
                val saved = rq.positions.getOrNull(i).orEmpty()
                if (saved.isNotEmpty()) { val p = saved[Math.floorMod(stop, saved.size)]; aimAt[0] = p.x; aimAt[1] = p.y }
                else { val p = DEFAULT_TOUR[Math.floorMod(stop, DEFAULT_TOUR.size)]; aimAt[0] = side * p[0]; aimAt[1] = p[1] }
            }
            MhProgram.SPIN -> { aimAt[0] = -side * cos(w); aimAt[1] = 0.5f + 0.4f * sin(w * 0.5f) }
            MhProgram.WHIP -> { aimAt[0] = side * 0.6f * sin(w * 0.25f); aimAt[1] = if (floor(phase / 2f).toInt() % 2 == 0) 0.85f else -0.7f }
            MhProgram.CHASE -> { val p = CHASE[Math.floorMod(turn(i), CHASE.size)]; aimAt[0] = side * p[0] * 1.6f; aimAt[1] = p[1] }
            MhProgram.WALL -> { wallPoint(side, rq) }
            MhProgram.SHOW, MhProgram.ROOM -> { stage(i, side, rq); aimAt[0] *= 0.8f }
            MhProgram.MANUAL -> { aimAt[0] = m?.x ?: 0f; aimAt[1] = m?.y ?: 0f }
        }
    }

    // ---- the prepared movement
    private val bound = IntArray(count) { Int.MIN_VALUE }        // the head is on its way to the place of this beat of the figure
    private val stood = FloatArray(count) { 9f }                 // seconds since the last beat that gave it a new place
    private val slide = FloatArray(count)                        // how far it has leaned towards the next one while it was lit
    private val here = FloatArray(2)
    /** Random places change every so many beats; the next one is drawn a round ahead, so the way to it can be prepared. */
    private var round = 2
    private fun turnPlaces() { for (k in 0 until count) { rnd[k][0] = rndNext[k][0]; rnd[k][1] = rndNext[k][1] } }

    /**
     * A figure that leaps from place to place on the beat has to start before it: the head stands (leaning a little towards
     * where it goes next, so that the light draws a stroke), leaves as late as the way allows and is there when the beat falls.
     */
    private fun prepare(i: Int, side: Float, dt: Float, a: AudioFeatures, bpm: Float, rate: Float, jump: Boolean, reactive: Boolean, rq: Request, sides: IntArray, sway: Float) {
        val lim = rq.limits.getOrNull(i); val bp = if (a.silent) phase - floor(phase) else a.beatPhase; stood[i] += dt
        val dice = program == MhProgram.RANDOM; val now = if (dice) beatsInProgram else floor(phase).toInt()
        if (bound[i] != Int.MIN_VALUE && now >= bound[i]) { bound[i] = Int.MIN_VALUE; stood[i] = 0f; slide[i] = 0f }
        val leaps = (rq.feel == "sync" || dice && reactive) && rq.mode == Mode.PARTY && !a.silent && rq.still < 0.5f && lim != null && (program == MhProgram.WHIP || dice || staged)
        if (!leaps) { bound[i] = Int.MIN_VALUE; stood[i] = 9f; slide[i] = 0f; figure(i, side, bp, jump, reactive, rq, sides, sway); return }
        val was = phase; val per = 60f / bpm / (if (dice) 1f else rate); var to = Int.MIN_VALUE; var left = 0f; var nx = 0f; var ny = 0f; val lim1 = lim!!
        val own = staged && rq.part != SongPart.BUILD && picture(rq) !in LEAPS          // a picture that flows: only its end is prepared
        figure(i, side, bp, jump, reactive, rq, sides, sway); here[0] = aimAt[0]; here[1] = aimAt[1]
        for (j in 1..(if (dice) round - Math.floorMod(now, round) else 2)) {
            if (own && Math.floorMod(now + j, 8) != 0 || dice && Math.floorMod(now + j, round) != 0) continue
            left = (if (dice) j - bp else now + j - was) * per; if (left > 1.2f) break
            if (dice) { figure(i, side, 0f, false, reactive, rq, sides, 0f, true) } else { phase = now + j + 0.001f; figure(i, side, 0f, false, reactive, rq, sides); phase = was }
            if (max(abs(aimAt[0] - here[0]) * lim1.panSpan, abs(aimAt[1] - here[1]) * lim1.tiltSpan) > LEAP_DEG) { to = now + j; nx = aimAt[0]; ny = aimAt[1]; break }
        }
        if (to != Int.MIN_VALUE) {
            val a0 = abs(target[i][1]) * lim1.tiltSpan; val a1 = abs(ny) * lim1.tiltSpan
            val eyes = min(a0, a1) < EYES_FROM && max(a0, a1) > EYES_TO || a0 > EYES_TO && a1 > EYES_TO && target[i][1] * ny < 0f          // past the eyes it is dark for a moment more
            val way = max(abs(nx - target[i][0]) * lim1.panSpan / max(1f, lim1.maxPan), abs(ny - target[i][1]) * lim1.tiltSpan / max(1f, lim1.maxTilt)) + LAG_S + (if (eyes) EYE_WAIT_S else 0f)
            if (bound[i] == to || left <= way && stood[i] >= 0.33f * per) { bound[i] = to; here[0] = nx; here[1] = ny }
            else if (!eyes && !own) { slide[i] = min(1f, slide[i] + dt / per); val k = 0.3f * slide[i] * slide[i]; here[0] += (nx - here[0]) * k; here[1] += (ny - here[1]) * k }
        }
        if (staged) figure(i, side, bp, false, reactive, rq, sides, sway); aimAt[0] = here[0]; aimAt[1] = here[1]          // once more: the light of the picture is that of now
    }

    /** How many places head [i] has been to in the figure where the heads take turns: it moves while it is dark. */
    private fun turn(i: Int) = Math.floorDiv(floor(phase / 2f).toInt() + i + 1, 2)

    /** What the heads play in the stage show, for the wall's half of it (see [StageWall]). */
    class Stage { var picture = 0; var place = RoomPlace.CEILING; var beat = 0; var pos = 0f; var out = 0f; var tension = 0f }
    private val shown = Stage()
    /** The picture of the stage show that is on, null while the heads do something else. */
    var stage: Stage? = null; private set

    /** The picture of the stage show that is on now: another one every eight beats. */
    private fun picture(rq: Request): Int {
        if (rq.figures != null) return if (floor(phase / 8f).toInt() > eight) figNext else figNow
        val high = rq.limits.any { it.onFloor } && !floor(rq)           // no floor: other pictures, on the ceiling and on the wall behind
        val order = if (program == MhProgram.ROOM) ROOM_ORDER else if (rq.mapped) (if (high) MAPPED_HIGH else MAPPED_ORDER) else if (high) ORDER_HIGH else ORDER
        return order[Math.floorMod(floor(phase / 8f).toInt(), order.size)]
    }
    private var eight = 0; private var figNow = 0; private var figNext = 0; private var cutsSeen = -1
    private val staged: Boolean get() = program == MhProgram.SHOW || program == MhProgram.ROOM
    private val gate = FloatArray(count) { 1f }
    /** The light of the picture itself, 0..1, where it is more than the hit of the beat; -1 = the hit. */
    private val shape = FloatArray(count) { -1f }

    /** The place both heads strike now: a new one every two beats, only places that every head knows. */
    private fun place(rq: Request): RoomPlace {
        val floor = floor(rq)
        val known = TRIP.map { if (it == RoomPlace.DANCE && !floor) RoomPlace.BACK else it }.filter { p -> p.needed(floor) || p == RoomPlace.FIRE && !rq.mapped || rq.room.isNotEmpty() && rq.room.all { p in it } }
        return known[Math.floorMod(floor(phase / 2f).toInt(), known.size)]
    }
    private fun floor(rq: Request) = rq.limits.any { it.tiltSpan > EYES_TO }
    /** Where the light ends its way: on the floor, or on the wall behind the head if that cannot reach the floor. */
    private fun landing(rq: Request) = if (floor(rq)) RoomPlace.DANCE else RoomPlace.BACK
    private fun goTo(i: Int, side: Float, p: RoomPlace, rq: Request) {
        val lim = rq.limits.getOrNull(i)
        val s = rq.room.getOrNull(i)?.get(p) ?: p.guess(side, lim?.panSpan ?: 90f, lim?.tiltSpan ?: 40f)
        aimAt[0] = s.x; aimAt[1] = s.y
    }

    /** The figures of the room (see [RoomPlace]): the light leaves the wall, crosses the ceiling, lands on the floor – and goes home. */
    private fun roomPicture(i: Int, side: Float, pic: Int, p: Float, rq: Request) {
        when (pic) {
            RIVER -> { goTo(i, side, if (p < 2f || p >= 7.4f) RoomPlace.PANEL else if (p < 3.5f) RoomPlace.CEILING else landing(rq), rq); gate[i] = if (p >= 1f && p < 7.4f) 1f else 0f }
            HOMEWARD -> { goTo(i, side, if (p < 2.5f) landing(rq) else if (p < 4.2f) RoomPlace.CEILING else RoomPlace.PANEL, rq); gate[i] = if (p < 6.4f) 1f else 0f }
            else -> { goTo(i, side, place(rq), rq); return }
        }
        // it stays there for beats, but it does not stand: a small round on the wall
        val t = PI.toFloat() * p; aimAt[0] = (aimAt[0] + side * 0.1f * sin(t)).coerceIn(-1f, 1f); if (!floor(rq)) aimAt[1] = (aimAt[1] + 0.07f * cos(t)).coerceIn(-1f, 1f)
    }

    /**
     * The stage show of a head on the floor, as on a big rig: quick strikes from one place to the next that start on the beat
     * and then stand, wings, waves, scissors, fast cones, strikes on the floor.  Each way is short enough for the motors.
     * [aimAt]: x in quarter turns, y as in [floorFigure]; true = a place of the room, already as the head takes it.
     */
    private fun stage(i: Int, side: Float, rq: Request): Boolean {
        gate[i] = 1f; shape[i] = -1f
        val b = Math.floorMod(floor(phase).toInt(), 8); val p = (phase % 8f + 8f) % 8f; val tau = 2f * PI.toFloat(); val f = p + lag          // f: for what flows, a little ahead
        val s = if (Math.floorMod(floor(phase / 96f).toInt(), 2) == 0) side else 1f          // mostly mirrored, for a while in parallel
        var x = 0f; var y = 0f
        if (rq.part == SongPart.BUILD) {                                   // the climb: trembling from side to side, narrower and narrower, up to the zenith
            x = 0.5f; y = 0.62f * (1f - 0.9f * rq.tension.coerceIn(0f, 1f)) * (if (b % 2 == 0) 1f else -1f)
        } else if (picture(rq) in RIVER..PLACES) { roomPicture(i, side, picture(rq), p, rq); return true }
        else when (picture(rq)) {
            0 -> { x = STRIKES[b][0]; y = STRIKES[b][1] }                  // every beat another place
            1 -> { x = 0.9f; y = if (b % 2 == 0) 0.66f else 0.1f }         // the wings open and close
            2 -> { x = 0.25f; y = 0.55f * sin(tau * (f - i * 1f) / 4f) }   // a wave over the ceiling, the second head follows
            3 -> { x = 0.5f; y = 0.6f * (if ((b / 2) % 2 == 0) 1f else -1f) * (if (i % 2 == 0) 1f else -1f) }      // scissors
            4 -> { x = 2f * (1f - 4f * kotlin.math.abs(p / 8f - 0.5f)); y = 0.38f }                                // a fast cone
            5 -> { val at = (if (floor(rq)) FLOOR else HIGH)[b % 4]; x = at[0]; y = at[1] }              // strikes on the floor; without it two on the wall, two on the ceiling
            6 -> { x = 0.5f + 0.75f * sin(tau * f / 4f); y = if (floor(rq)) 0.88f else if (Math.floorMod(floor(phase / 48f).toInt(), 2) == 0) -0.95f else 0.9f }       // wide over the floor, or over the ceiling and along the wall
            TALK -> {                                                      // the heads take turns on the beat: one strikes, the other travels in the dark
                val at = STRIKES[Math.floorMod(b + 1 - Math.floorMod(b + i, 2), 8)]; x = at[0]; y = if ((b / 4) % 2 == 0) at[1] + 0.25f else -at[1] - 0.25f
                gate[i] = if (Math.floorMod(b + i, 2) == 0) 1f else 0f
            }
            SNAP -> {                                                      // it travels in the dark and is there when the beat falls: light, dark, light
                val at = STRIKES[b]; val u = p - floor(p)          // (see [prepare])
                x = at[0]; y = if (b % 4 < 2) at[1] + 0.05f else -at[1] - 0.2f; shape[i] = if (u < 0.42f) 1f else 0f
            }
            FLYOUT -> {                                                    // from low on the wall up over the ceiling, brighter and brighter; back in the dark
                val u = Math.floorMod(floor(phase).toInt() + (if (p >= 4f) i else 0), 2) + p - floor(p); val up = (u / 1.35f).coerceAtMost(1f)
                x = 0.35f + 0.5f * (if (u < 1.35f) up else 0f); y = if (u < 1.35f) -0.95f + 1.4f * up * (2f - up) else -0.95f
                shape[i] = if (u < 1.35f) 0.2f + 0.8f * up * up else 0f
            }
            BALLYHOO -> { x = 0.5f + 0.75f * sin(tau * f / 4f); y = 0.5f * sin(tau * f / 2f + (if (i % 2 == 0) 0f else PI.toFloat() / 2f)); shape[i] = 1f }        // wild eights at full light
            PINGPONG -> {                                                  // the light jumps from head to head, twice as fast at the end, while both draw slowly
                val n = if (p < 6f) b else (p * 2f).toInt(); val mine = Math.floorMod(n + i, 2) == 0
                x = 0.3f + 0.7f * sin(tau * f / 8f); y = 0.62f * cos(tau * f / 8f); shape[i] = if (mine) 1f else 0f
            }
            else -> { x = 0.5f + 0.18f * sin(tau * p / 4f); y = (if (b < 4) 0.45f else -0.45f) + 0.06f * cos(tau * p / 4f) }         // a star: it only sways, the prism turns
        }
        // half a beat of darkness before the next picture: it makes the first strike
        if (rq.part != SongPart.BUILD && p > 7.5f) gate[i] = 0f
        val wide = if (rq.part == SongPart.BUILD) 1f else 0.68f + 0.32f * smoothstep(0.3f, 0.95f, rq.drive)          // the stronger the music, the wider the figure
        aimAt[0] = (s * x * wide).coerceIn(-2f, 2f); aimAt[1] = y; return false
    }

    /** The place that corresponds to the light of the head's half of the wall. */
    private fun wallPoint(side: Float, rq: Request) {
        val c = rq.wall?.spot?.get(if (side < 0) 0 else 1)
        aimAt[0] = (side * (((c?.get(0) ?: 0.5f) - 0.5f) * 2.4f + 0.3f * sin(phase * PI.toFloat() / 8f))).coerceIn(-1f, 1f)
        aimAt[1] = (((c?.get(1) ?: 0.5f) - 0.5f) * 2.4f + 0.2f * cos(phase * PI.toFloat() / 4f)).coerceIn(-1f, 1f)
    }

    /** 1 on the beat, for as long as the blow, then falling; it rises again in the last third, so that it is up when the beat falls. */
    private fun nod(beatPhase: Float, fall: Float) = max(exp(-max(0f, beatPhase - 0.14f) * fall), smoothstep(0.62f, 0.9f, beatPhase))

    /**
     * The figures of a head that stands on the floor: x is the direction it is turned to, y how far it leans from straight
     * up (to one side or, negative, to the other).  A figure made for a hanging head would only stir around the ceiling;
     * these go from one wall over the ceiling to the other, and all the way round.  Turns are given in quarters of a circle,
     * so they are the same whatever the limit of the pan is.
     */
    private fun floorFigure(i: Int, side: Float, w: Float, beatPhase: Float, jump: Boolean, reactive: Boolean, rq: Request, lim: HeadLimits, next: Boolean = false) {
        val q = 90f / max(1f, lim.panSpan)               // a quarter turn
        val full = min(1f, 2f * q)                       // half a circle to each side = all the way round
        // with the floor allowed, y up to 0.7 is the ceiling and the walls, from there to 1 the floor (see [overTheEyes])
        val room = lim.tiltSpan > EYES_TO
        val down = room && floor(phase / 16f).toInt() % 3 != 0      // figures that go round do it twice on the floor, once above
        val wide = if (room) 1.2f else 1f                          // a swing stays longer at its ends, and those are on the floor
        val two = Math.floorMod(floor(phase / 2f).toInt(), 8)
        var x = 0f; var y = 0f
        when (program) {
            MhProgram.HOME, MhProgram.MANUAL -> {}
            MhProgram.SYM_SWEEP -> { x = side * q * (0.5f + 0.5f * sin(w * 0.25f)); y = wide * sin(w) }
            MhProgram.PARALLEL -> { x = q * 0.9f * sin(w * 0.5f); y = if (room) 0.78f + 0.4f * sin(w * 0.25f) else 0.85f }
            MhProgram.CROSS -> { x = -side * q * (0.5f + 0.45f * sin(w * 0.25f)); y = side * wide * sin(w) }
            MhProgram.CIRCLE -> { x = -side * full * cos(w * 0.5f); y = if (down) 0.88f else if (room) 0.55f else 0.72f + 0.26f * sin(w * 0.25f) }
            MhProgram.SPIN -> {
                // all the way round in six beats and back, a sixth of the circle on each: as fast as the motors can still mark the beat
                val turn = w * 8f / (2f * PI.toFloat()) / 12f; x = side * full * (1f - 4f * kotlin.math.abs(turn - floor(turn) - 0.5f)); y = if (down) 0.93f else if (room) 0.6f else 0.85f + 0.15f * sin(w * 0.5f) }
            MhProgram.EIGHT -> { x = side * q * 0.7f * sin(w * 0.5f); y = sin(w) * 0.95f * wide }
            MhProgram.FAN -> { x = side * q * (0.55f + 0.45f * sin(w * 0.5f)); y = if (room) 0.72f + 0.4f * sin(w * 0.25f) else 0.6f + 0.35f * sin(w * 0.25f) }
            MhProgram.NOD -> {
                x = side * q * (0.4f + 0.6f * sin(w * 0.125f)); val e = nod(beatPhase, 3f); val n = beats + (if (beatPhase > 0.14f) 1 else 0)          // to the other side in good time
                val top = min(1f, max(0.35f, lim.maxTilt * (0.86f * beatS - LAG_S) / 2f / max(1f, lim.tiltSpan)))          // as high as the motors get between two beats
                y = if (!room) (if ((n / 4) % 2 == 0) 1f else -1f) * top * (0.3f + 0.7f * e) else if ((n / 8) % 2 == 0) 0.25f + 0.42f * e else 1f - 0.25f * e
            }
            MhProgram.WHIP -> {
                x = side * q * (0.5f + 0.5f * sin(floor(phase / 2f) * PI.toFloat() / 8f)); val up = two % 2 == 0          // to the side only with a stroke: where it lands it stands
                if (room && two >= 4) { x = side * q * (if (up) 0.1f else 0.9f); y = if (up) 0.95f else 0.8f }      // on the floor: from side to side
                // as far as the motors get between two beats: a shorter stroke that lands on the beat, not a long one that comes late
                else y = min(if (room) 0.66f else 0.9f, max(0.25f, lim.maxTilt * (0.8f * leapS - LAG_S) / 2f / max(1f, lim.tiltSpan))) * (if (up) 1f else -1f)
            }
            MhProgram.CHASE -> {
                val p = CHASE[Math.floorMod(turn(i), CHASE.size)]; x = side * q * p[0]; y = p[1]
                // while it is lit the light draws a stroke, it does not only stand there
                if (Math.floorMod(floor(phase / 2f).toInt() + i, 2) == 0) { val u = phase / 2f - floor(phase / 2f); x += side * q * 0.9f * u; if (!room) y *= 1f - 0.4f * u }
            }
            MhProgram.RANDOM -> {
                if (jump && i == 0) {
                    turnPlaces()
                    val rx = rng.nextFloat() * 2f - 1f
                    val ry = (if (!room) 0.45f + 0.55f * rng.nextFloat() else if (rng.nextInt(3) > 0) 0.78f + 0.2f * rng.nextFloat() else 0.2f + 0.48f * rng.nextFloat()) * (if (rng.nextBoolean()) 1f else -1f)
                    // no further than the motors get in most of a beat: on the beat in between it stands
                    val s = max(0.1f, 0.85f * beatS - LAG_S); val mx = lim.maxPan * s / max(1f, lim.panSpan * q); val my = lim.maxTilt * s / max(1f, lim.tiltSpan)
                    for (k in 0 until count) { val ny = if (rq.symmetric) ry else ry * (if (k % 2 == 0) 1f else -1f)
                        rndNext[k][0] = rx.coerceIn(rnd[k][0] - mx, rnd[k][0] + mx); rndNext[k][1] = if (room) ny else ny.coerceIn(rnd[k][1] - my, rnd[k][1] + my) }
                }
                val r = if (next) rndNext else rnd; x = side * q * r[i][0]; y = r[i][1]
            }
            MhProgram.SHOW, MhProgram.ROOM -> { if (stage(i, side, rq)) return; x = q * aimAt[0]; y = aimAt[1] }
            MhProgram.TOUR -> { val p = CHASE[Math.floorMod(floor(phase / 8f).toInt(), CHASE.size)]; x = side * q * p[0]; y = p[1] }
            MhProgram.WALL -> { wallPoint(side, rq); val p = Choreographer.floorAngles(aimAt[0], aimAt[1], lim, lim.guarded && lim.tiltSpan <= EYES_TO && floor(phase / 16f).toInt() % 2 == 1, lim.guarded); aimAt[0] = p.first; aimAt[1] = p.second; return }
        }
        y = overTheEyes(y, lim.tiltSpan)
        aimAt[0] = x; aimAt[1] = y
    }

    companion object {
        /** So long a wheel needs to its next slot. */
        private const val WHEEL_S = 0.2f
        /** The motors answer the orders this much later: an estimate, for heads of this size. */
        private const val LAG_S = 0.08f
        /** From this many degrees on a change of place is a leap. */
        private const val LEAP_DEG = 5f
        /** The pictures of the stage show that leap on the beat. */
        private val LEAPS = setOf(0, 1, 3, 5, TALK, PLACES, SNAP)
        /** Places all around the room (direction in quarter turns, lean) for the heads that take turns. */
        private val CHASE = arrayOf(floatArrayOf(0.6f, 0.8f), floatArrayOf(0.1f, -0.9f), floatArrayOf(-0.5f, 0.6f), floatArrayOf(0.4f, -0.95f), floatArrayOf(0.9f, 1f), floatArrayOf(0.3f, 0.35f))
        private val STRIKES = arrayOf(floatArrayOf(0.2f, 0.15f), floatArrayOf(0.5f, 0.6f), floatArrayOf(0.9f, 0.3f), floatArrayOf(1.1f, 0.66f),
            floatArrayOf(0.7f, 0.2f), floatArrayOf(0.3f, 0.64f), floatArrayOf(0f, 0.2f), floatArrayOf(-0.4f, 0.6f))
        private val FLOOR = arrayOf(floatArrayOf(0.1f, 0.95f), floatArrayOf(0.6f, 0.82f), floatArrayOf(1.1f, 0.95f), floatArrayOf(0.6f, 1f))
        private val HIGH = arrayOf(floatArrayOf(0.1f, 0.7f), floatArrayOf(0.8f, 0.5f), floatArrayOf(0.8f, -0.65f), floatArrayOf(0.2f, -0.95f))
        /** The picture in which the heads answer each other. */
        const val TALK = 9
        private val ORDER_HIGH = intArrayOf(0, FLYOUT, 5, BALLYHOO, TALK, SNAP, 6, 1, PINGPONG, 4, FLYOUT, 3, SNAP, 2, BALLYHOO, 7, 6)
        private val MAPPED_HIGH = intArrayOf(0, FLYOUT, RIVER, BALLYHOO, SNAP, HOMEWARD, 5, 1, PLACES, PINGPONG, 6, FLYOUT, TALK, 4, SNAP, PLACES, 3, BALLYHOO, RIVER, 7, 2, HOMEWARD)
        /** The picture of [Stage] that belongs to the climb before a drop. */
        const val CLIMB = 8
        const val RIVER = 10; const val HOMEWARD = 11; const val PLACES = 12
        /** The pictures with a light of their own. */
        const val SNAP = 13; const val FLYOUT = 14; const val BALLYHOO = 15; const val PINGPONG = 16
        /** Figures that go by the beat itself: never at double tempo. */
        private val ONCE = setOf(MhProgram.HOME, MhProgram.MANUAL, MhProgram.NOD, MhProgram.RANDOM, MhProgram.TOUR, MhProgram.WALL, MhProgram.SHOW, MhProgram.ROOM)
        private val ROOM_ORDER = intArrayOf(RIVER, PLACES, HOMEWARD, PLACES)
        private val MAPPED_ORDER = intArrayOf(0, 5, RIVER, FLYOUT, 6, HOMEWARD, SNAP, 5, PLACES, BALLYHOO, 6, 1, RIVER, 4, 5, PINGPONG, 3, 6, HOMEWARD, 7, 5, FLYOUT, 2, PLACES)
        private val TRIP = listOf(RoomPlace.PANEL, RoomPlace.DANCE, RoomPlace.FIRE, RoomPlace.CEILING, RoomPlace.DANCE, RoomPlace.BACK, RoomPlace.TABLE, RoomPlace.DOOR)
        /** Every other picture is on the floor. */
        private val ORDER = intArrayOf(0, 5, FLYOUT, 6, SNAP, 5, BALLYHOO, 6, 1, 5, PINGPONG, 4, 6, 3, 5, 7, 2, 6)
        /** A round for a room without haze, where the light is seen where it lands: ceiling, side wall, floor, across. */
        private val DEFAULT_TOUR = arrayOf(floatArrayOf(0.7f, 0.75f), floatArrayOf(0.9f, 0.1f), floatArrayOf(0.25f, -0.6f), floatArrayOf(-0.3f, 0.4f))
    }
}

/** Leaning this far (degrees from straight up) a head on the floor shines into faces: between the two it is always dark. */
const val EYES_FROM = 64f
const val EYES_TO = 96f

/** No light from a head on the floor that is turned to where the eyes are – nor anywhere below, while its real angles are not known. */
fun inTheEyes(fx: FixtureCfg, p: FixtureProfile, px: Float, py: Float): Boolean =
    fx.onFloor && kotlin.math.abs(FixtureDmx.angles(fx, p, px, py).second - fx.tiltCenterDeg).let { it > EYES_FROM && (it < EYES_TO || !fx.tiltMeasured && !p.simulated) }

/**
 * A lean of -1..1 for a head whose limit [span] reaches the floor: up to 0.7 it stays above the eyes, beyond that it is
 * already below them, and in between it jumps.  With a smaller limit nothing changes.
 */
fun overTheEyes(y: Float, span: Float): Float {
    if (span <= EYES_TO) return y
    val a = kotlin.math.abs(y).coerceAtMost(1f)
    val deg = if (a <= 0.7f) a / 0.7f * (EYES_FROM - 2f) else EYES_TO + 2f + (a - 0.7f) / 0.3f * (span - EYES_TO - 2f)
    return deg / span * (if (y < 0f) -1f else 1f)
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
