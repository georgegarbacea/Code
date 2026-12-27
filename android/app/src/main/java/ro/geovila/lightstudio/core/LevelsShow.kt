package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A club drop for the wall and the heads at once.  Without bass the room is nearly dark; while the song climbs the light
 * climbs from the floor; and when the bass is there everything flashes on it and is dark in between – in figures that
 * change every two bars, with a gap before the next one, so that it never becomes one steady blinking.
 *
 * With [step]'s fast on, the strong parts and the end of the climb are a strobe that plays rhythms of sixteenths, as in
 * trance: about ten flashes a second, never more than [MOST_A_SECOND].  Such light can trigger seizures: the app warns
 * before it starts.  Without fast there are at most two or three flashes a second.
 *
 * With storm on as well ("Levels MAX") nothing is held back: the wall flashes up to [STORM_A_SECOND] times a second and the
 * heads at full light on every sixteenth, white or ("Levels Color") in the colour of the wall, from fully lit to fully dark.  Their own strobe is not used: the manual promises
 * 25 a second, but the film from GeoVila shows about three, off the music, and heads that are dark most of the time.
 *
 * With a [Rhythm] (Super Sync 2.0) the flashes are not figures of this class any more but the blows of the song itself: a
 * beat strikes the wall and both heads, what the song plays between the beats is shorter, lower and thrown from head to
 * head.  The beams wear the colours of the wall.  Only at a great drop, while they stand straight up and still, they are
 * white and flash on the sixteenths as in "Levels MAX" (above in [step]).
 */
class LevelsShow(private val g: Geometry) {
    enum class Stage { LOW, CLIMB, GROOVE, PEAK }
    enum class Figure { ALL, SIDES, ANSWER, OUTWARD, COLUMNS, RISING }

    /** 0..1: how much of this show is seen; it comes and goes softly. */
    var k = 0f; private set
    var stage = Stage.LOW; private set
    var figure = Figure.ALL; private set
    /** The light of the left and of the right head, 0..1. */
    val head = FloatArray(2)
    /** The colour the heads wear now: one for a whole bar, a wheel is a motor. */
    var headColour = 0f; private set
    /** The storm decides what the heads wear: no pattern in the beam, white or the colour of the wall. */
    val storming: Boolean get() = stormy && k > 0.5f
    private var inColour = false
    /** Plain white, for every filter costs light: always in "Levels MAX"; in "Levels Color" for the return of the bass and the first two of every eight bars. */
    var whiteHeads = true; private set
    /** The song itself says when it flashes. */
    var ruled = false; private set
    private var ruling = false; private var tickN = Int.MIN_VALUE; private var song = 0; private var filling = false; private var lights = 0; private var hold = 0.028f; private var lastSlot = -1; private var heardT = 9f; private var heardHard = false; private var heardForce = 0.5f
    private val struck = FloatArray(2); private var struckT = 9f; private var struckFor = 0f
    private var twoColours = false
    /** The song decides, and the colours of the next two bars are known already: now the wheels of the heads can turn, in the dark before the beat. */
    var turning = false; private set
    private var skyTick = Int.MIN_VALUE; private var skyBar = 0
    /** The place in the palette for a head: that of the wall, and where its halves differ, that of its half. */
    fun colourOf(right: Boolean) = headColour + (if (twoColours && right) SECOND else 0f)
    /** False while the colour wheels are still turning to what the storm asks for. */
    val settled: Boolean get() = wornFor > 0.2f
    private var worn = 9f; private var wornFor = 0f
    var stormy = false; private set
    /** The rhythm of this bar, one bit for every sixteenth. */
    private var bar = 0; private var lastTick = -1; private var div = 1; private var accent = 1f
    /** Flashes so far, for the tests. */
    var hits = 0; private set

    private val env = FloatArray(NUM_PROFILES)
    private val wait = FloatArray(NUM_PROFILES) { -1f }        // a column of a running figure fires after this many seconds
    private val headEnv = FloatArray(2)
    private var since = 9f; private var bassAge = 9f; private var lowFor = 9f
    private var beats = 0; private var n = 0; private var hue = 0f; private var white = 0f; private var climb = 0f; private var t = 0f
    private val inner = IntArray(NUM_PROFILES) { if (it < NUM_PROFILES / 2) NUM_PROFILES / 2 - 1 - it else it - NUM_PROFILES / 2 }    // 0 = beside the fireplace

    private fun fire(col: Int) { env[col] = 1f }
    private fun left(col: Int) = col < NUM_PROFILES / 2

    /** The drop of a song that is known by heart: the first blow, white, in this very frame – the dark before it was used to get ready. */
    fun strike(phase: Float, ready: Boolean = false) { k = 1f; if (ready) { worn = -1f; wornFor = 1f }; beats = 0; n = 0; figure = Figure.ALL; white = 1f; lowFor = 0f; bassAge = 0f; since = 9f; lastTick = -1; whiteHeads = true; early = phase > 0.5f; blastT = 0f }
    private var early = false
    /** Seconds since the last such blow: for most of a beat everything is lit, whatever the song does. */
    private var blastT = 9f; private var glow = 0.1f; private var held = 0f
    private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q

    fun step(dt: Float, on: Boolean, a: AudioFeatures, m: MusicMoment, beat: Boolean, kick: Boolean, fast: Boolean = false, storm: Boolean = false, coloured: Boolean = false, quickWall: Boolean = true, push: Boolean = false, rhythm: Rhythm? = null, above: Boolean = false) {
        k += ((if (on) 1f else 0f) - k) * min(1f, dt * 5f); if (!on) { ruling = false; if (k < 0.01f) { k = 0f; stormy = false; ruled = false; return } }
        if (on) { stormy = storm && fast; val now = stormy && push && rhythm != null; if (now && !ruling) { k = 1f; whiteHeads = true; tickN = Int.MIN_VALUE }; ruled = now; ruling = now; inColour = stormy && (coloured || ruled) }
        if (rhythm == null || !ruled) turning = false
        if (rhythm == null) ruled = false else if (ruled) { byTheSong(dt, a, rhythm, quickWall); blast(dt, a, rhythm); if (above) sky(a, rhythm) else { skyTick = Int.MIN_VALUE; skyBar = 0 }; return }
        t += dt; since += dt; bassAge += dt
        if (kick) bassAge = 0f
        val climbing = m.part == SongPart.BUILD || a.buildup > 0.5f
        val was = stage
        stage = when {
            a.silent -> Stage.LOW
            push -> Stage.PEAK          // somebody else has decided that now is the time
            !climbing && (m.part == SongPart.BREAK || m.part == SongPart.INTRO || a.breakdown) && a.energy < 0.4f -> Stage.LOW
            // the storm goes on over loud music in which the bass cannot be heard for a while: the beat carries it
            bassAge > 2.2f && !(stormy && a.energy > 0.42f && a.bpm > 0f) -> if (climbing) Stage.CLIMB else Stage.LOW
            climbing && m.part != SongPart.DROP -> Stage.CLIMB
            m.part == SongPart.CHORUS || m.part == SongPart.DROP || a.energy > (if (stormy) 0.55f else 0.7f) -> Stage.PEAK
            else -> Stage.GROOVE
        }
        climb += ((if (stage == Stage.CLIMB) 0.2f + 0.8f * max(m.tension, a.buildup).coerceIn(0f, 1f) else 0f) - climb) * min(1f, dt * (if (stage == Stage.CLIMB) 1.5f else 8f))
        // the bass is back after a pause: the whole room at once, white
        val back = lowFor > 3f && (stage == Stage.PEAK || stage == Stage.GROOVE)
        lowFor = if (stage == Stage.LOW || stage == Stage.CLIMB) lowFor + dt else 0f
        if (back) { beats = 0; n = 0; figure = Figure.ALL; white = 1f }
        if (beat && early) early = false          // the beat of the blow itself
        else if (beat) {
            beats++
            if (beats % 8 == 0) { figure = nextFigure(beats); n = 0; if (stage == Stage.PEAK && (!inColour || whiteBars())) white = 0.8f }
            if (beats % (if (inColour) 8 else 4) == 0) hue = (hue + 0.29f) % 1f
            if (!inColour && beats % 4 == 3) headColour = (hue + 0.29f) % 1f          // the wheel is on its way before the first beat of the bar
        }
        if (!inColour) { whiteHeads = stormy; twoColours = false } else {
            // a wheel needs a fifth of a second: it turns at the end of two bars, and the darkness makes the next blow stronger
            val turn = beats % 8 == 7 && a.beatPhase > 1f - (0.22f * (if (a.bpm in 60f..200f) a.pulseBpm else 120f) / 60f).coerceIn(0.2f, 0.7f)
            if (stage == Stage.LOW || stage == Stage.CLIMB) whiteHeads = true          // ready for the bass to come back
            else if (turn) { whiteHeads = whiteBars(beats + 1); headColour = (hue + 0.29f) % 1f; twoColours = nextFigure(beats + 1).let { it == Figure.SIDES || it == Figure.COLUMNS } }
        }
        val wear = if (whiteHeads) -1f else headColour + (if (twoColours) 2f else 0f)
        if (!storming || wear != worn) { worn = wear; wornFor = 0f } else wornFor += dt
        // the bass itself where it can be heard, the beat where a wall of sound hides it
        val bpm = if (a.bpm in 60f..200f) a.pulseBpm else 120f
        // sixteenths; eighths where sixteenths would be too fast for the wall
        val fine = if (stormy && quickWall) (if (bpm / 60f * 8f <= STORM_A_SECOND) 8 else if (bpm / 60f * 6f <= STORM_A_SECOND) 6 else 4) else if (bpm / 60f * 4f <= MOST_A_SECOND) 4 else 2
        val most = if (stormy && quickWall) STORM_A_SECOND else MOST_A_SECOND
        val tick = (a.beatPhase.coerceIn(0f, 0.999f) * fine).toInt(); val ticked = tick != lastTick || beat; lastTick = tick
        val strobing = fast && !a.silent && (stage == Stage.PEAK || stage == Stage.CLIMB && climb > 0.45f)
        div = if (strobing) fine else 1
        if (strobing) {
            val sixteenth = (beats % 4) * 4 + tick * 4 / fine
            val mask = mask()
            if (ticked && since > 0.8f / most && mask shr (15 - sixteenth) and 1 == 1) { since = 0f; hits++; accent = if (tick == 0) 1f else 0.85f; launch() }
        } else accent = 1f
        val hit = !strobing && (kick || beat && stage == Stage.CLIMB || beat && (stage == Stage.PEAK || stormy && bassAge > 0.6f) && since > 0.42f) && since > MIN_GAP_S && !a.silent
        val gap = stage == Stage.PEAK && beats % 16 == 15                // one beat of darkness before the next figure
        if (hit && stage != Stage.LOW && !gap) { since = 0f; hits++; launch() }
        // a strobe is square: full for two pictures of the wall, then out at once; a single flash dies away
        val fall = if (div > 1 && stormy) (if (since < 0.028f) 1f else 0f) else if (div > 1) (if (since < 0.04f) 1f else exp(-dt * bpm / 60f * 7f * div)) else exp(-dt * bpm / 60f * 3.6f)
        for (c in 0 until NUM_PROFILES) {
            env[c] *= fall
            if (wait[c] >= 0f) { wait[c] -= dt; if (wait[c] < 0f) fire(c) }
        }
        for (s in 0..1) headEnv[s] *= fall
        white *= exp(-dt * 2.5f)
        // between the songs' strong parts one head alone wanders in a faint light
        val lone = if ((t / 6f).toInt() % 2 == 0) 0 else 1
        for (s in 0..1) {
            val want = when (stage) {
                Stage.LOW -> if (s == lone && !a.silent) 0.07f else 0f
                Stage.CLIMB -> headEnv[s] * (0.2f + 0.6f * climb)
                Stage.GROOVE -> 0.6f * headEnv[s]
                Stage.PEAK -> min(1f, headEnv[s] * 1.25f)
            }
            if (stormy && stage != Stage.LOW) { storm(s, strobing, a, bpm); continue }
            head[s] += (want - head[s]) * min(1f, dt * (if (want > head[s] && stage != Stage.LOW) 60f else if (stage == Stage.LOW) 2f else if (div > 1) 60f else 25f))
        }
    }

    /** One frame in which the song decides: where a blow of it is, there is light, and nowhere else. */
    private fun byTheSong(dt: Float, a: AudioFeatures, y: Rhythm, quickWall: Boolean) {
        t += dt; since += dt; bassAge = 0f; lowFor = 0f; climb = 0f; stage = if (a.silent) Stage.LOW else Stage.PEAK; early = false
        val pos = if (y.quick) y.pos * 2f else y.pos; val bpm = (if (y.quick) 2f * y.bpm else y.bpm).coerceIn(60f, 210f); val count = floor(pos).toInt(); val phase = (pos - count).coerceIn(0f, 0.999f)
        if (count != tickN) {
            // the figures count in the bars of the song
            if (tickN != Int.MIN_VALUE) beats += Math.floorMod(count - beats, 4).let { if (it == 0) 4 else it }
            tickN = count; lights = 0
            if (beats % 8 == 0) { figure = nextFigure(beats); n = 0; hue = (hue + 0.29f) % 1f; headColour = hue; twoColours = figure == Figure.SIDES || figure == Figure.COLUMNS }
        }
        turning = beats % 8 == 7 && (1f - phase) * 60f / bpm < 0.22f; if (turning) { headColour = (hue + 0.29f) % 1f; twoColours = nextFigure(beats + 1).let { it == Figure.SIDES || it == Figure.COLUMNS } }
        song = y.mask; filling = y.fill; if (y.score && !filling) { byHeart(dt, a, y, count, phase, quickWall); return }; struckT = 9f; val rate = bpm / 60f
        val per = if (!filling) (if (rate * 4f <= MOST_A_SECOND) 4 else 2) else if (rate * 8f <= STORM_A_SECOND) 8 else if (rate * 6f <= STORM_A_SECOND) 6 else 4; div = per
        val slot = (phase * per).toInt(); val into = (phase * per - slot) / rate / per; val beatHere = slot == 0; val bar = Math.floorMod(count, 4)
        val open = y.sure && (filling || beatHere || song shr (15 - (bar * 4 + slot * 4 / per)) and 1 == 1)
        val key = bar * 16 + slot; val new = key != lastSlot; lastSlot = key; val f = y.force[(bar * 4 + slot * 4 / per).coerceIn(0, 15)]
        if (new && open && !a.silent) lights++
        // a blow nobody has foreseen: of an uncertain beat every one, otherwise only a hard one where it would stay dark
        heardT += dt; val live = y.hit && !a.silent && !filling && heardT > 0.1f && since > (if (y.sure) 0.11f else 0.08f) && (!y.sure || !open && y.hard > BlowEar.HARD)
        if (live) { heardT = 0f; heardHard = y.hard > 1.2f * BlowEar.HARD; heardForce = BlowKind.force(y.hard); lights++; since = 0f; hits++; accent = 0.5f + 0.5f * heardForce; hold = if (heardHard) 0.075f else 0.04f; if (heardHard) { env.fill(1f); headEnv.fill(1f) } else launch() }
        // ---- the wall
        if (new && open && !a.silent && (quickWall || !filling || slot % 2 == 0) && (beatHere || filling || figure != Figure.ANSWER) && since > 0.8f / STORM_A_SECOND) {
            since = 0f; hits++; accent = if (filling) 1f else if (beatHere) lerp(0.72f, 1f, y.boom) else (0.4f + 0.4f * f) * lerp(0.8f, 1.15f, y.boom); hold = if (filling) 0.02f else if (beatHere) lerp(0.055f, 0.1f, y.boom) else 0.04f
            if (beatHere && (bar == 0 || figure == Figure.RISING)) { for (c in 0 until NUM_PROFILES) wait[c] = -1f; env.fill(1f); headEnv.fill(1f) } else launch()
        }
        val fall = if (since < hold) 1f else exp(-dt * (if (filling) 60f else lerp(30f, 13f, y.boom))); for (c in 0 until NUM_PROFILES) { env[c] *= fall; wait[c] = -1f }; for (s in 0..1) headEnv[s] *= fall
        white *= exp(-dt * 2.5f)
        // ---- the heads: DMX carries 40 pictures a second, a flash needs two of them, and so does the darkness after it
        val turn = lights % 2
        for (s in 0..1) head[s] = if (a.silent) 0f
            else if (heardT < (if (heardHard) 0.085f else 0.055f)) (if (heardHard) 1f else if (s == turn) 0.25f + 0.5f * heardForce else 0f)
            else if (!open) 0f
            else if (filling) (if ((s == turn || beatHere) && into < 0.5f / rate / per) 1f else 0f)                                       // from head to head: each has time to go dark
            else if (beatHere) (if (into < min(0.1f, 0.75f / rate / per)) (0.65f + 0.35f * f) * lerp(0.7f, 1f, y.boom) else 0f)       // the beat belongs to both
            else if (into < min(0.055f, 0.6f / rate / per) && when (figure) { Figure.ALL, Figure.RISING -> true; Figure.SIDES -> bar % 2 == s; else -> s == turn }) 0.15f + 0.6f * f else 0f
    }

    /** The first blow of a drop: the whole wall and both heads, for most of a beat; and between all blows the wall glows with the weight of the bass. */
    private fun blast(dt: Float, a: AudioFeatures, y: Rhythm) {
        val want = if (a.silent) 0.05f else 0.07f + 0.2f * y.boom * (0.35f + 0.65f * y.low); glow += (want - glow) * min(1f, dt * (if (want > glow) 25f else 9f))
        // the first beat of a bar on a heavy bass is held for nearly half of it, and then it is dark until the other half
        val pos = if (y.quick) y.pos * 2f else y.pos; val count = floor(pos).toInt(); val spb = 60f / (if (y.quick) 2f * y.bpm else y.bpm).coerceIn(60f, 210f); val into = (pos - count) * spb
        if (Math.floorMod(count, 4) != 0 || filling || into > 0.46f * spb || a.silent) held = 0f
        else if (into < 0.05f) held = if (y.boom < 0.7f) 0f else max(held, min(head[0], head[1]))
        else if (held > 0f) { val lit = into < min(0.17f, 0.36f * spb); head.fill(if (lit) held else 0f); if (lit) { env.fill(1f); accent = max(accent, held) } }
        val long = min(0.42f, 0.8f * spb); if (blastT < long && !a.silent) { env.fill(1f); accent = 1f; hold = 0f; head.fill(1f); white = max(white, 0.9f * (1f - blastT / long)); since = 0f }; blastT += dt
    }

    /** A great drop: both heads stand straight up in white and are full or dark on the sixteenths, one bar together, one bar from head to head. */
    private fun sky(a: AudioFeatures, y: Rhythm) {
        val pos = if (y.quick) y.pos * 2f else y.pos; val rate = (if (y.quick) 2f * y.bpm else y.bpm).coerceIn(60f, 210f) / 60f; val count = floor(pos).toInt(); val phase = (pos - count).coerceIn(0f, 0.999f); val beat = Math.floorMod(count, 4)
        if (count != skyTick) { if (skyTick != Int.MIN_VALUE && beat == 0) skyBar++; skyTick = count }
        val per = if (rate * 4f <= MOST_A_SECOND) 4 else 2; val slot = (phase * per).toInt(); val into = (phase * per - slot) / rate / per
        val lit = !a.silent && STORM[skyBar % STORM.size] shr (15 - (beat * 4 + slot * 4 / per)) and 1 == 1 && into < max(0.052f, 0.55f / rate / per)
        for (s in 0..1) head[s] = if (lit && (skyBar % 2 == 0 || slot % 2 == s)) 1f else 0f
        if (blastT < 0.2f && !a.silent) head.fill(1f)
    }

    /** One frame of a song that is known by heart: every blow has the light it deserves, in the moment it comes. */
    private fun byHeart(dt: Float, a: AudioFeatures, y: Rhythm, count: Int, phase: Float, quickWall: Boolean) {
        struckT += dt; heardT = 9f; val near = phase < 0.14f || phase > 0.86f; val bar = Math.floorMod(count + (if (phase > 0.5f) 1 else 0), 4); val tick = count * 16 != lastSlot; lastSlot = count * 16
        // the beat is felt even where the song leaves it out, unless the song itself holds its breath
        // a faint one, heard only once, may have been somebody's glass
        val live = !y.due && y.hit && y.hard > BlowEar.HARD && since > 0.11f          // not in the score, but hard: at once
        val due = live || y.due && (near || BlowKind.all(y.what) >= 2f)
        val soft = !due && tick && y.bare && !y.rest && since > 0.12f
        if (!a.silent && (due || soft) && since > 0.9f / STORM_A_SECOND) {
            val v = if (soft) 0f else BlowKind.force(if (live) y.hard else BlowKind.all(y.what)); val small = !soft && !live && BlowKind.small(y.what); val both = near || v > 0.8f && !small
            val much = lerp(0.7f, 1.05f, y.boom); val light = min(1f, much * (if (soft) 0.5f else if (near) 0.6f + 0.4f * v else (0.15f + 0.65f * v) * (if (small) 0.8f else 1f)))
            if (quickWall || near || since > 0.12f) { accent = min(1f, much * (if (near) 0.7f + 0.3f * v else 0.35f + 0.5f * v)); hold = if (near) lerp(0.055f, 0.1f, y.boom) else 0.04f
                if (near && bar == 0 || v > 0.9f) { env.fill(1f); headEnv.fill(1f) } else if (small) { for (c in 0 until NUM_PROFILES) if (inner[c] % 3 == lights % 3) fire(c) } else launch() }
            since = 0f; hits++; lights++; struckT = 0f; struckFor = if (both) 0.085f else 0.055f; for (s in 0..1) struck[s] = if (both || s == lights % 2) light else 0f
        }
        val fall = if (since < hold) 1f else exp(-dt * lerp(30f, 13f, y.boom)); for (c in 0 until NUM_PROFILES) { env[c] *= fall; wait[c] = -1f }; for (s in 0..1) { headEnv[s] *= fall; head[s] = if (!a.silent && struckT < struckFor) struck[s] else 0f }
        white *= exp(-dt * 2.5f)
    }

    private fun nextFigure(b: Int) = if (stage == Stage.PEAK && b % 32 == 0) Figure.ALL else Figure.entries[(figure.ordinal + 1) % Figure.entries.size]
    private fun whiteBars(b: Int = beats) = b / 8 % 4 == 0

    private fun mask() = if (stage == Stage.CLIMB) (if (climb > 0.75f) ROLL else EIGHTHS) else if (stormy) STORM[(beats / 4) % STORM.size] else BARS[(beats / 4) % BARS.size]

    /** Head [s] in the storm: full or dark, nothing between, on the same sixteenths as the wall. */
    private fun storm(s: Int, strobing: Boolean, a: AudioFeatures, bpm: Float) {
        val beat4 = beats % 4; val phase = a.beatPhase.coerceIn(0f, 0.999f)
        if (!strobing) {                    // the verse and the first half of a climb: two short blows on every stroke of the bass
            val lit = !a.silent && hits > 0 && (since < 0.065f || since in 0.125f..0.19f)
            head[s] = if (!lit) 0f else if (stage == Stage.CLIMB) 0.4f + 0.6f * climb else 1f
            return
        }
        // DMX carries 40 pictures a second: a flash needs two of them, and so does the darkness after it
        val per = if (bpm / 60f * 4f <= MOST_A_SECOND) 4 else 2
        val slot = (phase * per).toInt(); val into = (phase * per - slot) * 60f / bpm / per; val q = slot * 4 / per
        val open = mask() shr (15 - (beat4 * 4 + q)) and 1 == 1
        val mine = stage == Stage.CLIMB || when (figure) {
            Figure.SIDES -> beats % 2 == s                              // one beat left, one beat right
            Figure.COLUMNS -> (q / 2) % 2 == s                          // twice as fast
            Figure.ANSWER -> beat4 != 1                                 // the wall alone for one beat
            else -> true
        }
        // the first beat of the bar is a blow: an eighth of steady light before the flashes begin
        val blow = stage == Stage.PEAK && beat4 == 0 && phase < 0.5f
        val lit = open && mine && (blow || into < max(0.052f, 0.55f * 60f / bpm / per))
        head[s] = if (!lit) 0f else if (stage == Stage.CLIMB) 0.5f + 0.5f * climb else 1f
    }

    private fun launch() {
        val i = n++
        for (c in 0 until NUM_PROFILES) wait[c] = -1f
        if (stage == Stage.CLIMB) { env.fill(1f); headEnv.fill(1f); return }
        when (figure) {
            Figure.ALL -> { env.fill(1f); headEnv.fill(1f) }
            Figure.SIDES -> { for (c in 0 until NUM_PROFILES) if (left(c) == (i % 2 == 0)) fire(c); headEnv[i % 2] = 1f }
            Figure.ANSWER -> if (i % 2 == 0) env.fill(1f) else headEnv.fill(1f)
            Figure.OUTWARD -> { if (div > 1) { for (c in 0 until NUM_PROFILES) if (inner[c] / 2 == i % 3) fire(c) } else for (c in 0 until NUM_PROFILES) wait[c] = inner[c] * 0.035f; headEnv.fill(1f) }
            Figure.COLUMNS -> { for (c in 0 until NUM_PROFILES) if (inner[c] % 2 == i % 2) fire(c); headEnv[i % 2] = 1f }
            Figure.RISING -> {                                  // two, four, all of them – and a dark beat
                val reach = when (i % 4) { 0 -> 2; 1 -> 4; 2 -> 6; else -> 0 }
                for (c in 0 until NUM_PROFILES) if (inner[c] < reach) fire(c)
                if (reach >= 4) headEnv.fill(1f)
            }
        }
    }

    /** Over the picture of the wall, as far as the show is on. */
    fun paint(mix: Frame, pal: Palette) {
        if (k <= 0f) return
        val a = pal.rgb(hue).copyOf(); val b = pal.rgb(hue + SECOND).copyOf()
        for (c in listOf(a, b)) { val top = max(0.05f, maxOf(c[0], c[1], c[2])); for (ch in 0..2) c[ch] = c[ch] / top }
        val lone = 0.5f + 0.5f * sin(t * 0.5f * PI.toFloat() / 3f)
        for (col in 0 until NUM_PROFILES) {
            val c = if (figure == Figure.COLUMNS && inner[col] % 2 == 1 || figure == Figure.SIDES && !left(col)) b else a
            for (r in 0 until mix.rows) {
                val y = g.y[r]; val o = mix.idx(col, r)
                val v = when (stage) {
                    Stage.LOW -> 0.10f * gauss(y - lone, 0.12f) * (if (inner[col] <= 1) 1f else 0.25f)       // a faint glow beside the fireplace
                    Stage.CLIMB -> { val up = 1f - smoothstep(climb - 0.12f, climb + 0.05f, y); up * (0.15f + 0.65f * climb * env[col]) }
                    Stage.GROOVE -> 0.6f * env[col] * (0.45f + 0.55f * (1f - abs(y - 0.5f) * 1.4f).coerceIn(0f, 1f))
                    Stage.PEAK -> if (ruled) max(env[col] * accent, glow) else env[col] * accent
                }
                val w = if (stage == Stage.PEAK) max(if (ruled) 0.6f * white else white, if (!stormy) 0f else if (ruled || inColour && !whiteBars()) 0.1f else if (mask() == ROLL) 1f else 0.4f) * env[col] else 0f
                for (ch in 0..2) { val x = ((c[ch] + (1f - c[ch]) * w) * v).coerceIn(0f, 1f); mix.d[o + ch] += (x - mix.d[o + ch]) * k }
            }
        }
    }

    companion object {
        /** From the first to the second colour of a figure. */
        const val SECOND = 0.37f
        const val MIN_GAP_S = 0.4f
        const val MOST_A_SECOND = 12f
        const val STORM_A_SECOND = 18f
        private const val EIGHTHS = 0b1010101010101010
        private const val ROLL = 0b1111111111111111
        /** Eight bars: rhythms with holes in them, a full roll, and a dark beat before it starts again. */
        private val BARS = intArrayOf(0b1111101011111010, 0b1111101011111111, 0b1000100010101111, 0b1111111111111111,
            0b1011101110111011, 0b1111101011111010, 0b1010101011111111, 0b1111111111110000)
        /** The same for the storm: denser, and still with a dark place in most bars. */
        private val STORM = intArrayOf(0b1111111011111110, 0b1111111111111100, 0b1110111011101110, 0b1111111111111111,
            0b1111101111111011, 0b1111111011111111, 0b1010101011111111, 0b1111111111110000)
    }
}
