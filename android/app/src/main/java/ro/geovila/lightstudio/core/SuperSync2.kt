package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** What the director sees and does in one moment, for the analytics page and for the record of a session. */
class Sync2View(
    val t: Float, val bpm: Float, val beatConfidence: Float, val inBar: Int, val phraseBar: Int, val bassEnergy: Int, val bassTransient: Int, val mid: Int, val high: Int, val energy: Int, val trend: Float, val level: Int,
    val section: Section, val sectionConfidence: Int, val dropChance: Int, val bassEvent: BassEvent?, val bassStrength: Float, val bands: IntArray,
    val effectId: String, val rhythm: String, val accent: String, val move: HeadMove, val palette: LightPalette, val drop: DropPlan?, val budget: Int, val repetition: Int, val aspects: Map<String, Int>, val flashesHeld: Int,
    val clipping: Boolean, val analysisUs: Int, val directorUs: Int, val why: String, val whyParts: List<Pair<String, Float>>, val variation: String, val percussion: Float, val novelty: Int, val repeats: Int,
    val wish: Int = 0, val soft: Boolean = false,          // what the owner asked for this song, and whether it is a soft moment
    val force: Int = 0,          // how strongly the rhythm drives, 0..100
    val rise: Int = 0,           // how far a crescendo has got, 0..100
    val flower: Boolean = false, // the heads glide and the pattern in their beam turns
    val laid: String = "", val parts: IntArray? = null,          // how the sound lies on the wall now, and how loud each part of it is, 0..100
)

/**
 * Super Sync 2.0, the lighting director.  It listens in three ways (how strong the music is, what the bass does, which part
 * of the song this is), chooses with reasons from the whole catalog, and puts the wall together from seven layers:
 *
 *  1. the atmosphere: one effect of the catalog in the colours of the evening, for eight bars and more, never started again;
 *  2. the rhythm: groups of profiles that breathe with the beat;
 *  3. the strokes of the bass: short figures over it, as strong as the drum was;
 *  4. the small things: snare, cymbals, the line of a solo;
 *  5. the ways from one picture to the next, and the climb of a build-up;
 *  6. what happens once: the drop, the bass that comes back, the bass that stops;
 *  7. the two heads, whose figures go the way the light on the wall goes.
 *
 * It keeps light in reserve before a drop, watches how much the eyes have had, and never lets a half of the wall or a head
 * flash more than three times in a second.
 */
class SuperSync2(private val g: Geometry, count: Int = 2, seed: Long = 23) {
    /** 0..1: how much of this show is seen. */
    var k = 0f; private set
    val sense = MusicSense(); val bass = BassSense(); val form = StructureSense(); val clock = MasterClock(); val memory = VisualMemory(); val budget = VisualBudget()
    private val colours = ColourDirector(seed); private val selector = EffectSelector(seed + 1); private val shapes = AccentShapes(g); private val small = SyncShapes(g); private val rng = java.util.Random(seed + 2)
    val heads = HeadChoreographer(count)
    @Volatile var taste = Taste()
    /** The elegant party ([PartyShow]): it hears with the same ears and keeps the same time, but wall and heads are its own.  [partyK] 0..1 = how much of the room it has. */
    val lounge = PartyShow(g, seed + 11); var partyK = 0f; private set; var party = false; private set
    private var partyMuch = 1f; private var partyDrop = false; private var partyOwn: LightPalette? = null; private val partyOut = FloatArray(NUM_PROFILES * g.rows * 3); private val picture = FloatArray(NUM_PROFILES * g.rows * 3); private var calmOf: Sync2Settings? = null; private var calm2 = Sync2Settings()
    /** What the hour adds, -1..1 ([Evening]); it is looked up now and then. */
    private var lifted0 = 0f; private var eveningT = 0f
    /** The two colours of now. */
    val worn: LightPalette get() = if (partyK > 0.5f) partyOwn ?: lounge.palette else palette

    // ---- the atmosphere
    var base: EffectCard = EffectCatalog.of("aurora_curtains"); private set
    var flipX = false; private set; var flipY = false; private set
    /** How fast the effect runs. */
    val pace: Float get() = rate * lerp(0.58f, 1.15f, force)
    /** The time of the picture itself goes with the drum: it leaps on the stroke and nearly rests before the next one – the more, the stronger the rhythm. */
    val push: Float get() = if (k <= 0f) 1f else 1f + k * force * (2.3f * exp(-beatAge / (0.32f * clock.spb)) - 0.5f)
    private var rate = 1f
    var fadeS = 2f; private set
    val transition: Transition get() = base.transitionType
    val palette: LightPalette get() = colours.now
    /** Full pictures so far, for the tests. */
    var changes = 0; private set
    var why = "încă ascult"; private set; private var whyParts: List<Pair<String, Float>> = emptyList(); private var variation = ""
    private var baseBars = 0; private var moveBars = 0; private var accBars = 0; private var groupBars = 0; private var colourBars = 99; private var colourAt = 0f; private var calmBars = 0; private var loudBars = 0; private var barN = 0; private var barT = 0f
    private var pending = false; private var begun = false; private var move = HeadMove.SLOW_DRIFT

    // ---- the strokes
    private class Voice(val form: Accent, val born: Float, val size: Float, val white: Float, val role: Int, val life: Float, val n: Int)
    private val voices = ArrayList<Voice>()
    var kickForm = Accent.CENTER_OUT; private set; var strongForm = Accent.EXPLOSION; private set
    var groups = Groups.ALL; private set
    private var stepN = 0; private var groupK = FloatArray(NUM_PROFILES * g.rows) { 1f }; private var slam = 0f; private var beatEnv = 0f; private var beatAge = 9f
    private var since = 9f; private var sinceHit = 9f; private var sinceStroke = 9f; private var steady = 0; private var kicked = false; private var strikes = 0; private var snapEnv = 0f; private var snapAge = 9f; private var snapKind = 0; private var snareSeen = -1; private var hatSeen = -1; private var sinceSnare = 9f
    private val backbeat = FloatArray(4); private val spark = FloatArray(NUM_PROFILES * g.rows); private var line = 0.5f; private var lineK = 0f; private var tuneKind = 0
    private val headEnv = FloatArray(2)
    /** 0..1: the music is strong and has a drum: now the heads strike with all they have and stand dark in between. */
    var hard = 0f; private set
    /** The same as far as the sliders want it: more light, larger and faster figures. */
    private var wild = 0f
    /** The beams flash on the beat, short and with darkness in between, for a few bars at a time where the music is strong. */
    var flash = false; private set
    private var flashLeft = 0; private var flashRest = 9
    /** The strongest passages belong to the storm of [LevelsShow]: wall and heads strike on every sixteenth, for some bars at a time. Only while somebody has allowed it. */
    var storm = false; private set
    /** Where the song is and where it strikes, for the lights that flash with it. */
    val rhythm = Rhythm(); private var blowSeen = -1
    /** The song is known: every blow is foreseen, not only the beat. */
    var byHeart = false; private set
    private var scoreAt = -1f; private var scoreId = 0L; private var beatForce = 0.6f
    /** How bright a white, open beam may be now: it must not drown the wall; the first moment of a drop may do a little more. */
    val whiteLight: Float get() = min(1f, set.whiteLight * (if (above) (if (aboveT < 0.4f) 1.3f else 1f) else lerp(0.6f, 1f, sense.boom)))
    // ---- white belongs to the great drops alone: two bars in which both heads stand straight up, do not move, and flash
    private var crown = 0f; private var lastCrown = -99f; private var whiteOk = false; private var aboveT = 9f
    /** Beats that are left of it. */
    val crownLeft: Float get() = crown
    /** Both heads stand straight up, still and white, and may flash. */
    var above = false; private set
    // ---- one pulse for the whole room: in a strong rhythm panels and heads open and shut with it, at most once a beat
    private var pulseAge = 9f; private var pulseV = 0f; private var pulseN = 0; private var openShut = 0f
    private fun pulse(): Float = pulseV * (if (pulseAge < 0.03f) smoothstep(0f, 0.03f, pulseAge) else if (pulseAge < 0.09f) 1f else exp(-(pulseAge - 0.09f) / 0.085f))
    private fun shutter(mix: Frame) { val s = openShut * k; if (s < 0.01f) return; val p = pulse(); val low = lerp(SHUT, SHUT_DAY, day); val f = lerp(lerp(1f, low + (1.2f - low) * p, s), 1f, release.open); for (i in mix.d.indices) mix.d[i] = (mix.d[i] * f).coerceAtMost(max(1f, mix.d[i])) }
    /** What is seen while the song holds its breath, instead of the dark alone; only with Super Sync AI. */
    val rest = PauseShow(g, (seed + 53).toInt()); private var restW = 0f
    /** The stroke of the bass as the wall shows it, 0..1; the heads swell and sink with the very same one. */
    private fun bassBeat() = smoothstep(0.35f, 0.95f, bassF).let { 0.5f + 0.5f * it } * envelope(bassAge, lerp(0.045f, 0.075f, lull), 0.05f, 0.34f)
    /** 0..1: the room is bright ([Daylight]). */
    var day = 0f
    /** The light that goes from the panels to the heads. */
    val relay = Relay(g, (seed + 29).toInt()); private var relayBars = 0
    /** The voice, from the middle of the panels up and down. */
    val voiced = VoiceLight(g); private val voiceEar = VoiceEar()
    /** Super Sync AI: the model that knows a voice from a guitar, the state of the music, and the wall in layers. [aiK] 0..1 = how much of it is on. */
    val aiEar = AiEar(); val music = MusicState(); val layers = AiStage(g, (seed + 41).toInt()); var aiK = 0f; private set; private var yields = 0f; private var partWas: Section? = null
    var aiFrom: () -> AiHeard? = { AiNow.heard }
    /** The picture of a crescendo. */
    val ascent = Ascent(g, (seed + 23).toInt())
    /** For some bars the heads wear the colour opposite to that of the wall. */
    var contra = false; private set; private var contraBars = 0
    private var crownOk = false; private var crownAll = 8f
    // ---- the moment the bass comes back, and the seconds before it
    /** What the whole room does then. */
    val release = Release(g, (seed + 31).toInt()); private var burstAt = -99f; private val burstPast = FloatArray(8) { -99f }; private var burstN = 0
    /** How often the room has opened, for the tests. */
    var bursts = 0; private set
    private var gapNow = -40f; private var gapRef = -40f; private var gapFor = 0f; private var strongAt = -99f; private var hole = 0f; private var tense = 0f; private var dancedAt = -99f; private var club = false; private var swaps = 0f; private var swapsAll = 8f; private var lowTop = -120f; private var lowNow = -120f; private var lowest = 0f
    /** 0..1: a crescendo that has stood at its height for some bars gives light back, so that there is room for what comes. */
    private val held4: Float get() = smoothstep(4f, 14f, tense)
    /** The bass is back: as great as [size], and less so the more often it has happened lately. */
    private fun burst(size: Float, great: Boolean) {
        if (t - burstAt < (if (great) 1f else 2.2f) || !one) return
        val n = burstPast.count { t - it < 40f }; val v = size * 0.9f.pow(if (great) min(n, 2) else n); if (v < 0.5f) return
        burstAt = t; burstPast[burstN++ % burstPast.size] = t; bursts++; release.blow(v, great); hushed = 0f; hole = 0f; gaspAt = -99f; tense = 0f; opening = 1f; headEnv.fill(1f); e = max(e, 78f * v); relay.stop()
        // left and right by turns; only a drop lifts the heads straight up, otherwise they stay in their stroll
        if (crownOk) { swaps = (if (clock.spb > 0.56f) 4f else 8f) * (if (great) 2f else 1f); swapsAll = swaps }; tell("release", "${release.way.name}|%.2f".format(java.util.Locale.US, v))
    }
    private fun crowned(spb: Float) { if (crownOk) { crown = if (spb > 0.56f) 4f else 8f; crownAll = crown; lastCrown = t } }
    /** The same moment in the colours of the panels: the two heads strike by turns, left and right, after a first blow of both. How much of its light head [s] has now, 0..1; -1 = this is not such a moment. */
    private fun byTurns(s: Int): Float { val left = max(crown, swaps); val all = if (swaps > 0f) swapsAll else crownAll; if (left <= 0f || whiteOk || storm) return -1f
        val x = (if (clock.sure) clock.pos else all - left) * (if (clock.spb > 0.7f) 2f else 1f); val u = x - floor(x); val both = all - left < 0.85f; if (release.beam > 0f) return release.beam
        return if (both || Math.floorMod(floor(x).toInt(), 2) == s) smoothstep(0f, 0.1f, u) * (1f - smoothstep(0.15f, 0.9f, u)) else 0f }
    private fun crownLight(c: Int): Float = if (c == WHITE) whiteLight else min(1f, 1.2f * set.colourLight) * filterLight(c).pow(0.6f)
    /** What head [s] (0 = left) gives of the light [v] in what it wears now; nothing while a wheel turns, or in white where white does not belong. */
    fun beam(s: Int, v: Float): Float = if (wheelT > 0f || !allowedWhite(s)) 0f else if (rgb[s] == WHITE) v * whiteLight else tinted(v, rgb[s])
    /** A coloured beam: the faint light of the quiet passages stays as it is, and the strong strokes stay below the panels; the first blow of a drop may do more. */
    private fun tinted(v: Float, c: Int): Float { val most = max(FAINT + 0.02f, min(1f, set.colourLight * (if (plan != null && dropBeat < 1f || surgeT < 0.6f * clock.spb || crown > 0f) 1.4f else 1f + 0.4f * release.after)) * filterLight(c).pow(0.7f)); return if (v <= FAINT) v else FAINT + (min(v, 1f) - FAINT) * (most - FAINT) / (1f - FAINT) }
    private fun allowedWhite(s: Int) = rgb[s] != WHITE || above || byHand[s] || tints.size < 2
    private var surgeT = 9f
    private var stormLeft = 0; private var stormRest = 9; private var mayStorm = false; private var blow = false
    /** True once, when a storm begins with a drop. */
    fun takeBlow(): Boolean { val b = blow; blow = false; return b }
    /** 0..1: the music is quiet: a few diffuse lights take the place of the picture, the strokes and most of the heads' light. */
    var lull = 0f; private set
    val soft = QuietLight(g, seed + 9L); private var softK = 0f; private var softMean = 0.17f; private var softEven = 1f; private var lulled = false; private var softWas = soft.kind; private var rain = 0f; private val cm = FloatArray(3); private val cs = FloatArray(3); private val ca = FloatArray(3); private val hue = FloatArray(3)
    /** 0..1: how strongly the rhythm drives now ([MusicSense.force]).  Wall and heads take from this one number how far, how fast and how bright they go; there is no list of slow and quick songs. */
    var force = 0f; private set
    private var baseForce = 0f; private var firm = 0f; private var habit = 1f
    /** The same for what still thinks in quick and slow drums. */
    var rush = 1f; private set
    /** 0..1: how far a crescendo has got: from the map of a song that is known, otherwise by ear ([MusicSense.rise]).  The wall fills from the floor, the heads climb, everything gets quicker until the drop. */
    var crescendo = 0f; private set
    /** 0..1: how much of the show it has taken over. */
    var climbK = 0f; private set
    /** The last beats of it, where the whole wall may beat at once if the owner allowed the greatest effects. */
    var racing = false; private set
    private var fast = false
    /** 0..1: how loud the song is now against its own quiet and loud places.  The light follows it all the time, and the heads go as far as it and the rhythm ask. */
    var might = 0.6f; private set
    /** What the ways of the heads are drawn larger or smaller by, so that they go as fast as the music and not as the figure happens to. */
    private var trim = 1f; private var seenLight = 0.3f
    private var stride = 1f; private var went = 0f; private var toGo = 0f
    private val headWas = Array(2) { FloatArray(2) { Float.NaN } }
    /** What panels and heads have in common: one clock, one energy, one figure ([Sync2Settings.oneClock]). */
    val stage = MusicalStage(g); var one = true; private set
    /** What the panels hear: which part of the sound lights which part of the wall. */
    val sound = SoundField(g)
    /** How much of the time of an effect goes by in this step: made of beats and of nothing else, so its picture stays on the beat whatever its pace. */
    var flow = 0f; private set
    /** The pace of the pictures: a quarter, a half, once or twice their own; it changes with a bar, and the picture runs on from where it is. */
    var gear = 1f; private set
    private var bent = Float.NaN; private var bassGone = 0f; private var openT = 0f
    // ---- the bass by itself ([BassEar]): every stroke of it is answered, whether it is on the beat or beside it; softly where the music is soft
    private var lowSeen = -1; private var bassF = 0f; private var bassAge = 9f; private var lowBody = 0f; private var pump = 1f; private var swellMean = 1f; private var toBass = false; private var own = 0f; private var lit = 0f; private var litFrom = 0f; private var lift = 1f; private var lowRate = 0f
    /** How many of the beats have a stroke of the bass on them, 0..1, and how long ago the last of those was. */
    private var onBeat = 0f; private var onBeatAge = 9f; private var halfWay = false
    /** 0..1: how far the sound has sunk under what it was a moment ago. */
    private var sunk = 0f; private var loudRef = Float.NaN; private var loudNow = -60f; private var broadRef = Float.NaN; private var fell = 0f
    private var fillUp = 0f; private var seenWide = 0.2f; private var drumK = 0f; private var drumLit = 9f
    /** Is the last stroke one of those that have to be seen, and the one the clock is about to play?  And when the next ones come, as far as it is known: only three flashes a second are allowed, and none may be missing when they are needed. */
    private var main = true; private var toMain = true; private val coming = FloatArray(4); private var comingN = 0; private val toDrop = FloatArray(1) { -1f }; private var idle = false
    /** Strokes of the bass the light has answered, for the tests. */
    var answered = 0; private set
    /** Which way the light fills the wall this time: 0 from the floor, 1 from the outer corners up to the fireplace, 2 from both ends to the middle, 3 from the fireplace outwards. */
    var wayUp = 0; private set
    private var resting = true
    /** The other side of [force]: 1 = long ways, soft strokes, the light goes with the voice. */
    var slow = 0f; private set
    /** The great moments of slow songs, for the tests. */
    var blooms = 0; private set
    /** The drum has shown for some seconds that people dance to this: storms and drops, the great things, wait for it – movement and light do not.  And what the owner says about the one that plays: -1 = softer, 1 = stronger, 0 = as it sounds. */
    var dancing = false; private set
    @Volatile var wish = 0
    private var softSong = false; private var knownId = 0L
    /** Chords the light has answered, for the tests; where between the two colours the one of now lies; its glow; and how the voice makes everything swell. */
    var chords = 0; private set
    var chordAt = 0f; private set; private var chordSeen = -1; private var sinceChord = 9f; private var chordGlow = 0f; private var breathe = 0f
    /** The beat of a soft song for everything that travels: never quicker than 95 a minute, whatever the ear has counted. */
    private var softBars = 0; private var softBeat = 0f; private var softSpb = 0.85f
    /** The way of the heads in beats: strolling in soft passages, step by step with the drum in strong ones, and never a jump between the two. */
    /** How lazily the heads go: a strong rhythm gives them everything, and not only the very strongest. */
    private val lazy: Float get() = ((slow - 0.25f) / 0.75f).coerceIn(0f, 1f)
    private var walk = 0f; private var posWas = Float.NaN
    private fun foldedBeat(a: AudioFeatures): Float { var b = if (a.bpm in 40f..220f) a.bpm else 70f; while (b > 95f) b /= 2f; return 60f / b }
    private var lastBloom = -99f; private var danceAt = -99f; private var blowRate = 0f; private var blowAge = 9f; private var snares = -1
    private val gaps = FloatArray(9) { 0.62f }; private var gapN = 0; private var gapT = 9f
    private var follow = 0f; private var followed = Sync2Settings(); private var followN = -1; private var followOf: Sync2Settings? = null
    private var share = 0; private var turn = 0; private var strobeOk = false

    // ---- what happens once
    var plan: DropPlan? = null; private set
    private var dropT = 99f; private var dropBeat = 0f; private var dropStep = 0; private var lastDrop = -99f; private var dropSize = 1f; private var frozen = 0f; private var opening = 1f; private var charge = 0f; private var hushed = 0f; private var gaspAt = -99f
    /** 0..1: how much speaks for a drop if the bass came back right now. */
    var ripe = 0f; private set
    /** Drops the show has answered, for the tests. */
    var drops = 0; private set

    // ---- the light
    var energy = 0; private set
    private var e = 0f; private var level = 0f; private var top = 1f; private var breath = 1f; private var swell = 0f; private var baseAvg = 0.2f; private var gain = 1f; private var tint = 0f; private var tintHold = 0f; private var whiteNow = 0f
    private var t = 0f; private val guards = Array(2) { FlashGuard() }; private val out = FloatArray(NUM_PROFILES * g.rows * 3); private var set = Sync2Settings(); private var genre = ShowGenre.AUTO; private var bpm = 0f; private var last = AudioFeatures(); private var costUs = 0f; private var lastEvent: BassEvent? = null
    private val colMain = FloatArray(3); private val colSecond = FloatArray(3); private val colAccent = FloatArray(3)
    /** What has happened since it was read last: for the record of a session. */
    val events = ArrayDeque<String>()
    private fun tell(kind: String, text: String) { events.addLast("\"$kind\":\"${text.replace("\"", "'")}\""); while (events.size > 60) events.removeFirst() }

    /** The keys of what is on now, for the feedback of the owner. */
    fun running(): List<String> = listOfNotNull("e:${base.effectId}", "f:${base.effectFamily.name}", "a:${kickForm.name}", "a:${strongForm.name}", "h:${heads.move.name}", "c:${palette.id}", plan?.let { "d:${it.name}" })

    private fun variety() = (set.diversity / 100f + 0.25f * taste.variety).coerceIn(0f, 1f)
    private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q

    /** [heard] = the music, [map] = where a learned song is now; everything the wall and the heads need is ready afterwards. */
    fun step(dt: Float, on: Boolean, heard: AudioFeatures, m: MusicMoment, drop: Boolean, map: SongCue?, wanted: Sync2Settings, strobe: Boolean = false, max: Boolean = false, score: ScoreCue? = null, elegant: Boolean = false, much: Float = 1f, twoOwn: LightPalette? = null) {
        val t0 = System.nanoTime(); val greatest = max && !elegant; if (elegant && calmOf !== wanted) { calmOf = wanted; calm2 = wanted.copy(auto = true, oneClock = true) }; val asked = if (elegant) calm2 else wanted
        val entered = elegant && !party; party = elegant; partyMuch = much; partyOwn = twoOwn; if (entered && partyK < 0.01f) lounge.begin(); partyK = if (k <= 0.01f) (if (party) 1f else 0f) else (partyK + (if (party) dt else -dt) / 1.2f).coerceIn(0f, 1f)
        k += ((if (on) 1f else 0f) - k) * min(1f, dt * 4f); if (!on && k < 0.01f) { if (k > 0f || begun) { k = 0f; begun = false; watching = false; voices.clear(); heads.release(); plan = null; storm = false; blow = false; crown = 0f; above = false }; return }
        t += dt; genre = ShowGenre.byId(asked.genre); last = heard; bpm = heard.bpm; strobeOk = strobe; mayStorm = greatest && on
        sense.step(dt, heard, m.part); one = asked.oneClock
        val spot = score?.takeIf { it.sure && !heard.silent }; val lead = if (map != null && map.toDrop >= 0f && map.part == SongPart.BUILD) (1f - map.toDrop / (16f * clock.spb)).coerceIn(0f, 1f) else 0f
        val wantUp = if (!one || heard.silent || plan != null || dropT < 3f || wish < 0 || softSong) 0f else max(max(spot?.score?.rise(spot.t) ?: 0f, lead), sense.rise * smoothstep(0.35f, 0.7f, sense.crest)) * (if (dancing || danceable(heard) || (spot?.score?.drive ?: 0) > SongScore.SOFT) 1f else 0.35f)          // a song without a drum to dance to swells softly and breaks into nothing
        crescendo += (wantUp - crescendo) * min(1f, dt * (if (wantUp > crescendo) 3f else if (plan != null) 12f else 1.5f)); climbK = smoothstep(0.1f, 0.3f, crescendo); if (climbK < 0.02f) resting = true else if (resting && climbK > 0.1f) { resting = false; ascent.begin(); tell("climb", ascent.kind.label); wayUp = (wayUp + 1 + rng.nextInt(3)) % 4 }; fast = greatest && on; racing = fast && crescendo > 0.84f
        // what is known by heart is known in time: the ear needs a second to be sure
        val ahead = if (one) spot?.score?.force(spot.t + EAR_S) ?: -1f else -1f; val driven = if (ahead >= 0f) lerp(sense.force, ahead, 0.8f) else sense.force
        // a song that is known has shown how loud it gets; one that is new is measured against what it has shown so far
        val told = spot?.score?.might(spot.t + 0.15f) ?: -1f; openT = if (heard.silent && heard.silenceS > 2f) 0f else if (drops > 0 && dropT < 30f || surgeT < 5f) 99f else openT + dt; val mighty = if (!one) 0.6f else if (told >= 0f) told else min(sense.body, lerp(0.72f, 1f, smoothstep(50f, 80f, openT))); might += (mighty - might) * min(1f, dt * (if (mighty > might) 6f else 3f))
        // how often the drum comes: a slow song may be loud, but it is not a fast one
        gapT += dt; if (sense.stroke) { if (gapT < 3f) gaps[gapN++ % gaps.size] = gapT; gapT = 0f }
        val h = lerp(lerp(0.2f, 0.35f, smoothstep(70f, 92f, sense.energy)), 1f, smoothstep(1.4f, 1.66f, 1f / max(gaps.sortedArray()[gaps.size / 2], gaps.average().toFloat()).coerceAtLeast(0.2f))); habit += (h - habit) * min(1f, dt / (if (h > habit) 5f else 1.5f))
        // what is counted slowly drives less; between 80 and 90 it may also be drum and bass at half its count, which is full of blows
        blowAge += dt; val click = blowAge > 0.09f && (sense.stroke || snares >= 0 && heard.snareCount != snares); snares = heard.snareCount; if (click) blowAge = 0f; blowRate += ((if (click) 1f / dt else 0f) - blowRate) * min(1f, dt / 6f)
        if (heard.silent && heard.silenceS > 1.4f) { wish = 0; refrain = null; sign = null; signNow = null; lounge.forget() }
        val kept = score?.takeIf { it.sure }?.score; if (kept != null && kept.id != knownId) { knownId = kept.id; wish = if (kept.wish != 0 || byHeart) kept.wish else wish } else if (score == null) knownId = 0L
        val counted = if (heard.bpm <= 0f || heard.bpmConfidence < 0.2f) 0f else smoothstep(96f, 80f, heard.bpm) * (1f - smoothstep(2.15f, 2.6f, blowRate) * smoothstep(76f, 84f, heard.bpm))
        val drives = (driven * (1f - 0.75f * counted)).let { if (wish < 0) 0.04f * it else if (wish > 0) 0.45f + 0.55f * it else it }.let { if (plan != null && wish >= 0) max(it, 0.95f) else { own += (it - own) * min(1f, dt * 6f); max(it, climbK * lerp(0.5f, 0.95f, crescendo)) } }.let { if (release.age < 6f) max(it, 0.85f * release.size) else it }; force += (drives - force) * min(1f, dt * 6f)
        if (asked.auto) { slow = 1f - force; rush = lerp(0.2f, 1f, smoothstep(0f, 0.75f, force)) } else { slow = if (wish < 0) 1f else 0f; rush = 1f; force = 1f - slow }
        // the great things need more than a strong moment: a drum that has driven for some seconds, longer where it has played freely before.  While no drum plays nothing is decided
        val d = sense.drive; softSong = kept != null && kept.drive in 0..SongScore.SOFT && d < 0.85f
        if (sense.pulse > 0.4f && !heard.silent) firm = (firm + (if (driven > 0.52f) dt else if (driven < 0.28f) -1.5f * dt else -0.3f * dt)).coerceIn(0f, 14f)
        if (softSong || wish < 0) dancing = false else if (d > 0.55f || kept != null && kept.drive > 55 || firm > 3f + 0.12f * sense.doubt) dancing = true else if (d < 0.2f && firm <= 0f && plan == null && t - danceAt > 12f) dancing = false
        mayStorm = mayStorm && (dancing || !asked.auto) && slow < 0.5f
        // nobody has chosen a style: as much of everything as the music has strength
        if (!asked.auto) set = asked else { val w = if (plan != null) 1f else smoothstep(26f, 66f, max(sense.energy, 78f * force)) * rush * (1f - 0.4f * slow); follow += (w - follow) * min(1f, dt / (if (w > follow) 1.2f else 4f)); val step = (follow * 25f + 0.5f).toInt()
            if (step != followN || asked !== followOf) { followN = step; followOf = asked; followed = asked.following(step / 25f) }; set = followed }
        eveningT -= dt; if (eveningT <= 0f) { eveningT = 5f; val h = Evening.hour(); lifted0 = if (asked.evening) Evening.lift(h) else 0f; colours.warm = if (asked.evening) Evening.warm(h) else 0f; lounge.lift = lifted0; lounge.warm = colours.warm }
        crownOk = asked.auto || asked.white > 0; whiteOk = asked.whiteDrop && crownOk && !party; if (entered && begun) changeMove(null); freedom = ((if (asked.auto) asked.headsMove else asked.movement) / 100f * genre.move * (1f + 0.4f * taste.move) * (1f + 0.3f * lifted0)).coerceIn(0f, 1f)
        val ev = bass.step(dt, heard, sense, m, drop && sense.real, (set.bass / 100f + 0.3f * taste.bass).coerceIn(0f, 1f))
        val stroke = sense.stroke; sinceStroke = if (stroke) 0f else sinceStroke + dt
        // is it the drop, or has the bass only come in?  A map knows; otherwise the climb before it, the wait and the song so far have to say so together; a bass that was never there before has not been away
        ripe = 0.7f * smoothstep(0.2f, 0.5f, sense.climbed) + (if (bass.pause > sense.seconds - 3f) 0f else 0.2f * (bass.pause / 8f).coerceAtMost(1f)) + (if (sense.seconds > 30f) 0.15f else 0f); ripe = max(ripe, 0.95f * smoothstep(0.3f, 0.55f, crescendo))          // what has grown for so long has to end in something
        val go = !heard.silent && (if (map != null && (map.song.drops.isNotEmpty() || map.part != null)) drop || map.song.drops.isEmpty() && arrived(heard) else (ev == BassEvent.BASS_DROP || ev == BassEvent.BASS_RETURN || ev == BassEvent.BASS_ENTRY) && (sinceStroke < 0.2f || sense.bassNow > 0.55f) && sense.lowShare > -7f && ripe > 0.6f && heard.bpmConfidence > 0.15f || arrived(heard) || crescendo > 0.42f && (ev == BassEvent.SUPER_KICK || sense.surge) && sense.lowShare > -7f) && t - lastDrop > 8f && !softSong && wish >= 0 && (dancing || (if (one && plan == null) 1f - own else slow) < 0.35f || danceable(heard) || score == null && map != null && map.song.drops.isNotEmpty())
        // a blow like that settles it: this is dance music, although its drum was rare until now
        if ((go || sense.surge) && !softSong && wish >= 0 && asked.auto && danceable(heard)) { danceAt = t; dancing = true; force = 1f; slow = 0f; rush = 1f; mayStorm = greatest && on }
        form.step(dt, heard, sense, bass, m, map, go); val spb0 = clock.spb
        clock.step(heard, if (set.beatPrediction) set.audioOffsetMs / 1000f else 0f, set.beatConfidence / 100f, dt, one, if (one && spot != null && spb0 > 0f) spot.score.phase(spot.t, if (heard.bpm in 50f..200f) 60f / heard.bpm else spb0) else Float.NaN)
        val spb = clock.spb; if (abs(spb - spb0) > 0.02f) steady = max(0, steady - 2)
        rhythm.pos = clock.pos; rhythm.bpm = 60f / spb; rhythm.quick = heard.quick; rhythm.mask = if (sense.energy > 82f || form.now == Section.PEAK || plan != null) heard.grooveDense else heard.groove
        rhythm.sure = clock.sure; rhythm.hit = blowSeen >= 0 && heard.blows != blowSeen && !heard.silent; blowSeen = heard.blows; rhythm.hard = heard.blowHard; rhythm.force = heard.grooveForce; rhythm.boom = if (plan != null) 1f else sense.boom; rhythm.low = sense.bassNow
        val sc = score?.takeIf { it.sure && !heard.silent }; val byHeartWas = byHeart; byHeart = sc != null; rhythm.score = byHeart; rhythm.due = false; rhythm.what = 0; var struck = 0f; val mapped = one && sc != null && sc.score.low.isNotEmpty(); toBass = false; comingN = 0; toDrop[0] = map?.toDrop ?: -1f; idle = false; var first = true; toMain = true
        if (sc != null) { val at = sc.t + BLOW_LEAD_S + (if (set.beatPrediction) set.audioOffsetMs / 1000f else 0f); val s = sc.score
            if (s.id == scoreId && at - scoreAt in 0f..0.2f) { val i = s.hardest(scoreAt, at); if (i >= 0) { rhythm.due = true; rhythm.what = s.kind(i) }; if (mapped) { struck = s.bassIn(scoreAt, at); first = s.chosenIn(scoreAt, at) } }
            if (mapped) { toBass = s.bassIn(at - 0.09f, at + 0.09f) > 0f; toMain = s.chosenIn(at - 0.09f, at + 0.09f); comingN = s.chosenAfter(at, coming); idle = s.idle(at, 0.5f) }
            if (s.id != scoreId || at > scoreAt || at < scoreAt - 0.2f) scoreAt = at; scoreId = s.id
            if (clock.tick || !byHeartWas) { val i = s.hardest(at - 0.08f, at + 0.08f); rhythm.bare = i < 0; beatForce = if (i < 0) 0.2f else BlowKind.force(BlowKind.all(s.kind(i))); rhythm.rest = s.hardest(at - 1.1f * spb, at + 1.1f * spb) < 0 } }
        bassAge += dt; heard.low?.let { w -> if (one && !heard.silent) { if (lowSeen >= 0 && w.hits != lowSeen && struck == 0f && (!mapped || bassAge > 0.14f && sc!!.score.bassIn(sc.t - 0.12f, sc.t + 0.14f) == 0f)) struck = w.force else if (!mapped && bassAge < 0.1f && w.force > bassF) { bassF = w.force; stage.more(bassF * lerp(0.6f, 1f, force)) } }; lowSeen = w.hits; lowBody += (w.body - lowBody) * min(1f, dt * 30f) }
        lowRate += ((if (struck > 0f) 1f / dt else 0f) - lowRate) * min(1f, dt / 2f)
        // a stroke that is heard is some hundredths of a second old: the first fifth of a beat belongs to it
        val near = clock.phase < 0.22f || clock.phase > 0.88f; onBeatAge = if (struck > 0f && near) 0f else onBeatAge + dt
        if (clock.phase in 0.5f..0.8f) { if (!halfWay) onBeat += ((if (onBeatAge < 0.7f * spb) 1f else 0f) - onBeat) * 0.15f; halfWay = true } else halfWay = false
        // where the drum is heard for itself the beat is its place: in much dance music the bass plays between its strokes, and louder.  A map that was drawn before that was known has to give way
        drumK += ((if (heard.silent) 0f else heard.drumOn) - drumK) * min(1f, dt * (if (heard.drumOn < drumK) 8f else 3f)); val byDrum = one && clock.sure && drumK > 0.5f && sunk < 0.5f
        if (byDrum) { first = near; toMain = near; if (struck > 0f && !near) struck *= 0.45f else if (struck == 0f && clock.tick && bassAge > 0.3f * spb) struck = 0.8f else if (struck > 0f && drumLit < 0.15f) { bassF = max(bassF, struck); struck = 0f }; drumLit = if (struck > 0f && near) 0f else drumLit + dt } else drumLit = 9f
        val beats = onBeat > 0.6f && heard.bpmConfidence > 0.35f || byDrum
        // a short note between two beats often only leads into the next one, and that one is what everybody waits for; but the first one after a hole is what everybody has waited for
        if (struck > 0f) main = if (mapped || byDrum) first else near || !beats || !clock.sure || bassAge > max(1.2f, 2.3f * spb)
        if (!mapped) { toBass = beats || bassAge < 0.1f; toMain = near || !beats || !clock.sure; if (beats && clock.sure && bassAge < 1.4f) { comingN = 3; for (i in 0 until comingN) coming[i] = (1f - clock.phase + i) * spb } }
        val due = if (rhythm.due) BlowKind.force(BlowKind.all(rhythm.what)) else 0f
        // the end of every phrase, and where the song is at its strongest also half way there: a roll that leads into the next beat
        rhythm.fill = storm && clock.sure && sense.energy > 60f && (clock.phraseBar % 4 == 3 && clock.inBar >= 2 || sense.energy > 80f && clock.phraseBar % 4 == 1 && clock.inBar == 3)
        // the scale of the show: the music first, then the kind of music and the slider – a loud ballad stays a ballad
        val want = (sense.energy * (0.7f + 0.005f * set.intensity) + (if (sense.energy > 6f) genre.lift else 0) - 10f * taste.soft).coerceIn(0f, 100f).let { if (it > 68f && form.now != Section.DROP && form.now != Section.PEAK && form.now != Section.CHORUS) 68f + (it - 68f) * 0.5f else it }.let { if (plan != null) max(it, 72f + 0.2f * set.intensity) else lerp(min(0.86f * it, 72f), if (asked.auto) max(it * lerp(0.74f, 1.04f, might), 30f + 50f * force * lerp(0.45f, 1f, might)) else it, 1f - slow) }          // without a rhythm it never takes all the light, and something is kept for what is still to come; with a strong one nobody waits until the song has shown how big it is
        e += (max(max(want, if (release.age < 6f) 76f * release.size else 0f), climbK * lerp(40f, 86f, crescendo)) - e) * min(1f, dt * (if (form.now == Section.DROP) 8f else 3f)); energy = e.toInt(); val q = e / 100f
        top = (0.45f + 0.55f * set.intensity / 60f).coerceIn(0.4f, 1.25f) * (1f - 0.18f * taste.soft.coerceAtLeast(0f))
        val wantHard = if (form.now.calm || form.now == Section.PRE_DROP || heard.silent) 0f else if (plan != null) 1f else smoothstep(50f, 66f, e) * smoothstep(0.3f, 0.7f, sense.pulse) * (0.4f + 0.6f * rush) * (1f - 0.5f * slow); hard += (wantHard - hard) * min(1f, dt * (if (wantHard > hard) 4f else 1.5f))
        wild = if (storm) 1f else hard * rush * (1f - lazy) * (1f - 0.6f * lazy) * ((set.intensity - 35) / 25f).coerceIn(0f, 1f) * (1f - 0.7f * taste.soft.coerceAtLeast(0f))
        // the last note, or the band stops for a beat: the light stops with it, and does not beat on for a while by the clock
        if (heard.silent) { sunk = 1f; loudRef = Float.NaN } else { if (loudRef.isNaN()) { loudNow = heard.rmsDb; loudRef = loudNow }; loudNow += (heard.rmsDb - loudNow) * min(1f, dt * 14f); loudRef = if (loudNow > loudRef) loudRef + (loudNow - loudRef) * min(1f, dt * 2f) else loudRef - 2f * dt
            sunk = smoothstep(lerp(10f, 17f, slow), lerp(22f, 32f, slow), loudRef - loudNow) }
        val broad = if (heard.loudDb.isNaN()) loudNow else heard.loudDb; broadRef = if (heard.silent) Float.NaN else if (broadRef.isNaN()) broad else broadRef + (broad - broadRef) * min(1f, dt / (if (broad > broadRef) 0.6f else 4f)); fell = if (!broadRef.isNaN() && broad < broadRef - 5f) fell + dt else 0f
        if (one && (storm || flash) && (sunk > 0.3f || fell > max(0.35f, 0.8f * clock.spb))) { if (storm) endStorm(); flash = false }
        if (storm && (!mayStorm || heard.silent || form.now.calm || form.now == Section.PRE_DROP || form.now == Section.BUILDUP || climbK > 0.6f && crescendo > 0.2f)) endStorm()
        since += dt; sinceHit += dt; beatAge += dt; snapAge += dt; sinceSnare += dt; dropT += dt

        if (!begun) { begun = true; pending = false; colours.choose(energy, form.now, genre, set.colour, memory, t, taste); memory.colours.add(palette.id, t); changeBase("început"); changeMove(null); changeAccents(); changeGroups() }

        // ---- the parts of the song
        if (form.changed) { tell("section", "${form.now.name}")
            if (form.now == Section.DROP) clock.anchor() else if (form.now in ANCHORS) clock.anchor()
            if (form.now != Section.DROP && form.now != Section.PRE_DROP && !(form.now == Section.SILENCE) && !(form.before == Section.PRE_DROP && form.now == Section.BUILDUP)) pending = true }
        surgeT += dt; if (sense.arrival && slow < 0.5f) arrivals++
        if (sense.surge && !go && plan == null && !heard.silent && t - lastDrop > 8f && (e > 45f || sense.rose > 0.55f && heard.bpmConfidence > 0.15f)) { if (slow > 0.5f) bloom() else weight() } else if (go) { if (!one) Unit else if (map?.song?.exact == true) clock.set() else (heard.t - heard.blowAt).let { if (it in 0f..0.25f && BlowKind.all(heard.blowWhat) > 2.5f) clock.set(it) }; letGo(map != null) } else ev?.let { react(if (it == BassEvent.BASS_DROP) BassEvent.BASS_RETURN else it) }
        // the bass has been away and is back: whatever the part of the song is called, this is what everybody has waited for.  A song nobody dances to only opens softly ([bloom])
        if (dancing) dancedAt = t; if (force > 0.5f && bass.present && !heard.silent) strongAt = t
        club = !softSong && wish >= 0 && (dancing || t - dancedAt < 90f || danceable(heard)) && heard.bpm > SLOW_BPM
        // how deep the hole was: next to nothing where there was everything is worth more than a bar in which the bass only played less
        heard.x?.let { x -> val d = 10f * log10((10.0.pow(x.bandDb[0] / 10.0) + 10.0.pow(x.bandDb[1] / 10.0)).toFloat() + 1e-12f); lowNow += (d - lowNow) * min(1f, dt * 6f); lowTop = if (heard.silent) lowTop else max(lowNow, lowTop - 0.06f * dt); lowest = if (bass.present && bassAge > 0.3f) lowNow else min(lowest, lowNow) }
        if (one && !heard.silent && !go && (ev == BassEvent.BASS_RETURN || ev == BassEvent.BASS_DROP || ev == BassEvent.BASS_ENTRY && sense.seconds > 8f)) { val deep = smoothstep(14f, 28f, lowTop - lowest); tell("back", "%.1f|%b|%.2f|%.1f|%.0f|%.0f|%.2f|%.2f".format(java.util.Locale.US, bass.pause, club, sense.bassNow, sense.lowShare, lowTop - lowest, heard.bpm, heard.bpmConfidence, sense.doubt))
            if (club && (sense.lowShare > -9f || deep > 0.7f)) burst(0.62f + 0.38f * max(deep, smoothstep(1.8f, 5f, bass.pause)), false) }
        release.step(dt, spb, bass.present)

        // ---- a soft song has no drum to follow: what moves on in it is the harmony, and that comes with the bars; each chord has its own place between the two colours, so the same one always looks the same
        sinceChord += dt; chordGlow *= exp(-dt / 1.6f)
        if (heard.chordN != chordSeen) { val first = chordSeen < 0; chordSeen = heard.chordN
            if (!first && !heard.silent && heard.chord >= 0) { if (sinceChord > 1.1f) { chords++; chordGlow = 1f; if (slow > 0.5f && e > 12f && plan == null) say(if (chords % 2 == 0) Accent.CENTER_OUT else Accent.MIRROR_WAVE, 0.22f + 0.3f * sense.voice, 0f, 1, 2.6f * clock.spb.coerceIn(0.5f, 1f)) }; sinceChord = 0f } }
        val place = if (heard.chord < 0) 0f else ((heard.chord % 12) * 7 % 12) / 11f * 0.75f + (if (heard.chord >= 12) 0.25f else 0f); chordAt += ((if (slow > 0.05f) place else 0f) - chordAt) * min(1f, dt * 1.8f)
        breathe += (sense.voice - breathe) * min(1f, dt * 2.5f); softBeat += dt / softSpb; stroll(dt); softSpb += (foldedBeat(heard) - softSpb) * min(1f, dt / 6f)

        crown = if (heard.silent || form.now.calm || one && sunk > 0.5f || hole > 0.3f) 0f else max(0f, crown - dt / spb)
        swaps = if (heard.silent || form.now.calm && release.age > 8f || one && sunk > 0.5f || hole > 0.3f) 0f else max(0f, swaps - dt / spb)

        // ---- the strokes: once the drum has been on the beat for a while the light comes with it and not after it
        if (clock.tick) { steady = if (kicked) min(8, steady + 1) else max(0, steady - 3); kicked = false; val was = Math.floorMod(clock.beat - 1, 4); if (sinceSnare > 0.8f * spb) backbeat[was] *= 0.6f }
        if (stroke || clock.onBeat) kicked = true
        val known = set.beatPrediction && clock.sure && steady >= 4 && bass.present
        if (!heard.silent && sinceHit > 0.18f && (sunk < 0.5f || stroke) && (stroke && (slow < 0.5f && clock.lock < 0.35f || !clock.sure || clock.phase < 0.2f || clock.phase > 0.8f) || clock.tick && known && !(byHeart && rhythm.rest))) strike(spb, if (byHeart) beatForce else usualForce(heard))
        else if (one && byHeart && rhythm.due && since > GAP_S && BlowKind.low(rhythm.what) > 3f && !heard.silent && (clock.phase < 0.2f || clock.phase > 0.8f)) strike(spb, due)          // the map of the song has a stroke of the bass here
        pulseAge += dt; val beaten = if (struck > 0f) 0.75f + 0.25f * struck.coerceIn(0f, 1f) else if (clock.sure && clock.onBeat && force > 0.3f && pulseAge > 0.9f * spb) 0.8f else 0f
        if (beaten > 0f && !heard.silent && pulseAge > max(PULSE_S, 0.75f * spb)) { pulseAge = 0f; pulseV = beaten; pulseN++ }
        val wantOpen = if (heard.silent) 0f else smoothstep(0.3f, 0.6f, max(drivenBy(), force)) * (1f - slow) * (1f - climbK) * (1f - min(1f, hushed)) * (if (pulseAge < 2.5f * spb) 1f else 0f); openShut += (wantOpen - openShut) * min(1f, dt * 2.5f)
        if (struck > 0f) { answer(struck); layers.kick(struck); if (partyK > 0f) lounge.bass(struck, nearBeat(), clock.sure, max(force, 0.3f)) }
        val snare = !heard.silent && snareSeen >= 0 && heard.snareCount != snareSeen; snareSeen = heard.snareCount
        if (snare) { sinceSnare = 0f; val ph = clock.phase; if (ph < 0.25f || ph > 0.75f) { val n = nearBeat(); backbeat[Math.floorMod(n, 4)] = min(1f, backbeat[Math.floorMod(n, 4)] + 0.4f) }; if (snapAge > 0.2f) snap() }
        if (byHeart && rhythm.due && due > 0.25f && BlowKind.snare(rhythm.what) && snapAge > 0.2f) snap()          // the score knows it before it is heard
        if ((if (byHeart) rhythm.due && BlowKind.small(rhythm.what) else hatSeen >= 0 && heard.hatCount != hatSeen) && !heard.silent && set.complexity > 20) repeat(((2 + set.complexity / 18) * (1f - 0.6f * slow) + 0.5f).toInt()) { val i = rng.nextInt(6); val r = g.rows * 3 / 5 + rng.nextInt(g.rows - g.rows * 3 / 5); val v = 0.5f + 0.5f * rng.nextFloat(); for (c in 0 until NUM_PROFILES) if (g.inner[c] == i) spark[c * g.rows + r] = v }
        hatSeen = heard.hatCount

        // ---- the bars and the phrases
        barT += dt
        val soft4 = floor(softBeat / 4f).toInt(); val softBar = soft4 != softBars; softBars = soft4          // nor are the bars of a soft song counted by a clock that is only guessed
        if ((if (slow > 0.5f && !(clock.sure && heard.bpm < 100f)) softBar else clock.every(4f)) && !heard.silent || barT > max(3f, 5.2f * spb)) { barT = 0f; bar() }

        // ---- the drop and the way to it
        plan?.let { p -> dropBeat += dt / spb; while (dropStep < p.steps.size && p.steps[dropStep].beat <= dropBeat + 0.02f) { val s = p.steps[dropStep++]; say(s.form, s.size * dropSize, s.white * dropSize, if (dropStep % 2 == 1) 0 else 1, spb); if (s.beat > 0f && s.form != Accent.INVERT) { since = 0f; headEnv.fill(0.9f); if (one) stage.hit(0.9f) } }
            if (dropBeat > 8f) { plan = null; tell("dropEnd", p.name) } }
        val sure = map != null && map.toDrop >= 0f; val climbing = form.now == Section.BUILDUP || form.now == Section.PRE_DROP || form.now == Section.PRE_CHORUS && m.tension > 0.5f
        val wantCharge = if (dropT < 6f || heard.silent) 0f else if (climbing) max(form.dropChance, 0.8f * m.tension) * (1f - climbK) * (if (one) 1f - 0.6f * slow else 1f) else 0f          // until it is sure that something grows, the light is only held back
        charge += (wantCharge - charge) * min(1f, dt * (if (wantCharge > charge) 0.9f else 3f))
        // before a drop that is only guessed the light goes low, but it does not go out
        // at the end of a crescendo there is one dark beat, and only where the drop is known: it has to be seen until then
        val low = (if (sure && (!one || map!!.toDrop < 1.15f * spb) && form.now == Section.PRE_DROP) (if (one) 0.9f else 0.85f) * (0.5f + set.drop / 200f) else if (!sure && form.now == Section.PRE_DROP) 0.5f * (0.5f + set.drop / 200f) * (1f - climbK) else 0f)
        // a crescendo that is only heard ends with a phrase, mostly: its last beat is dark, and if no drop follows the climb goes on
        if (one && !sure && plan == null && clock.sure && crescendo > 0.45f && clock.inBar == 3 && clock.phraseBar % 4 == 3 && t - gaspAt > 12f * spb) { gaspAt = t; relay.stop(); tell("gasp", "%.2f".format(java.util.Locale.US, crescendo)) }
        // and whenever the band itself stops for a moment at the end of one, the light stops with it
        gapNow += (heard.rmsDb - gapNow) * min(1f, dt * 40f); gapRef += (heard.rmsDb - gapRef) * min(1f, dt / 0.9f); gapFor = if (!heard.silent && gapNow < gapRef - 7f) gapFor + dt else 0f
        if (one && plan == null && climbK > 0.3f && gapFor > 0.07f && t - gaspAt > 8f * spb) { gaspAt = t; relay.stop(); tell("gasp", "pauză") }
        tense = if (climbK > 0.5f && crescendo > 0.55f) tense + dt / spb else max(0f, tense - 6f * dt / spb)
        // a strong song without its bass holds its breath: the room goes nearly dark, and if the bass stays away the quiet pictures come
        val wantHole = if (!one || heard.silent || bass.present || t - strongAt > 9f || release.age < 1.8f) 0f else smoothstep(1.05f, 1.7f, bass.gone) * (1f - smoothstep(4.5f, 7.5f, bass.gone)) * smoothstep(1f, 4f, broadRef - broad) * (1f - climbK); hole += (wantHole - hole) * min(1f, dt * 5f)
        val gasp = if (plan == null && !heard.silent && t - gaspAt < 1.1f * spb) 0.95f * (0.5f + set.drop / 200f) else 0f
        val out = max(max(gasp, 0.74f * hole), if (one && !heard.silent && plan == null) 0.85f * sunk else 0f); hushed += (max(low, out) - hushed) * min(1f, dt * (if (max(low, out) > hushed) (if (gasp > 0f) 16f else if (out > low) lerp(8f, 2.5f, slow) else 9f) else 12f))
        bassGone = if (stroke || clock.onBeat && sense.bassNow > 0.4f || heard.silent || plan != null) 0f else bassGone + dt
        frozen = if (bass.present || heard.silent) 0f else max(0f, frozen - dt)

        // ---- how much light: in reserve before a drop, breathing after a long strong passage, less when the eyes have had enough
        val inhale = barN % 16 == 15 && loudBars > 20 && form.now != Section.DROP && !climbing && plan == null
        breath += ((if (inhale) 0.6f else 1f) - breath) * min(1f, dt * (if (inhale) 2.5f else 8f))
        swell += ((if (bass.humming) 1f else 0f) - swell) * min(1f, dt * 1.2f)
        opening += ((if (climbing) 1f - 0.75f * charge else if (frozen > 0f && climbK < 0.3f) 0.45f else 1f) - opening) * min(1f, dt * (if (plan != null) 14f else 2f))
        val aim = (0.09f + 0.42f * q.pow(1.15f) + 0.06f * swell - 0.03f * wild) * lerp(1.1f, lerp(0.7f, 1.08f, smoothstep(40f, 54f, e)), slow) * heft() * loudly() * top * (1f + 0.12f * lifted0) * (1f - 0.5f * charge * (0.4f + 0.6f * set.drop / 100f)) * (1f - hushed) * breath * budget.scale(allowed()) * (if (heard.silent) 0.35f else 1f)
        level += (aim - level) * min(1f, dt * (if (plan != null && dropBeat < 1f) 20f else if (aim > level) 3f else if (hushed > 0.1f) 8f else 1.6f))

        val wantLull = if (plan != null || storm) 0f else (1f - climbK) * smoothstep(lerp(48f + 16f * (1f - rush), 50f, slow), lerp(34f + 16f * (1f - rush), 40f, slow), e) * (1f - charge * smoothstep(20f, 36f, e)); lull += (wantLull - lull) * min(1f, dt * (if (wantLull < lull) lerp(3f, 1f, slow) else lerp(0.8f, 0.3f, slow)))
        // every quiet part begins with another picture
        if (lull > 0.3f && !lulled) { lulled = true; soft.turn(); tell("quiet", soft.kind.name) } else if (lull < 0.05f) lulled = false
        if (lull > 0.6f && soft.kind != softWas) { softWas = soft.kind; if (set.colour > 20 && colourBars >= 6) changeColours() }          // and another picture other colours
        softK += ((if (heard.silent) 0.03f else 0.44f + 0.45f * q) * min(top, 1.1f) * (1f - 0.8f * hushed) - softK) * min(1f, dt * 1.4f)
        if (lull > 0.003f) soft.step(dt, sense.bassNow, if (heard.noteSure > 0.15f) heard.note else -1, 0.8f + 0.6f * q)
        // a curtain that has moved off, a moon behind the fireplace: how much light there is the music says, not the picture
        if (lull > 0.003f) { var m = 0f; for (x in soft.light) m += x; softMean += (m / soft.light.size - softMean) * min(1f, dt / 1.5f); softEven = (0.17f / max(0.03f, softMean)).pow(0.7f).coerceIn(0.75f, 2f) }

        beatEnv = envelope(beatAge, 0f, HOLD_S, 0.34f * spb); snapEnv *= exp(-dt / spb * 4.5f); whiteNow *= exp(-dt * 3f)
        val sd = exp(-dt * 8f); for (i in spark.indices) spark[i] *= sd
        for (i in 0..1) if (since > HOLD_S) headEnv[i] *= exp(-dt / spb * lerp(2.4f + 1.2f * q, if (sharp()) 13f else 3.2f, hard))          // a flash is short, any other stroke rings on
        line += (heard.noteHeight - line) * min(1f, dt * 12f); lineK += ((if (heard.noteSure > 0.15f && heard.note >= 0 && set.complexity > 25) heard.noteSure * (if (form.now == Section.SOLO) 1.5f else if (form.now.calm) 1f else 0.45f) else 0f).coerceAtMost(1f) - lineK) * min(1f, dt * 4f)
        voices.removeAll { t - it.born > it.life * 1.6f }
        val glide = min(1f, dt * (if (plan != null && dropBeat < 1f) 20f else 1.6f)); val turned = slow * chordAt; wear(palette.main, colMain, glide, palette.second, turned); wear(palette.second, colSecond, glide, palette.main, turned); wear(palette.accent, colAccent, glide)
        if (partyK > 0f) lounge.step(dt, walk, if (lazy > 0.5f) softSpb else spb, drivenBy(), form.now, if (plan == null) crescendo * climbK else 0f, sense.word, heard.silent, partyDrop, partyOwn); partyDrop = false
        rain += ((if (palette.all) 1f else 0f) - rain) * glide; tintHold = max(0f, tintHold - dt); tint += ((if (base.obeysPalette && tintHold <= 0f) 0f else 1f) - tint) * min(1f, dt / max(0.3f, 0.5f * fadeS)); costUs += ((System.nanoTime() - t0) / 1000f - costUs) * 0.03f
    }

    private val dye = FloatArray(3)
    /** [q] of the way to another colour: between two of them the light stays as strong as they are, it does not go through a dark mud. */
    private fun wear(rgb: Int, c: FloatArray, k: Float, to: Int = rgb, q: Float = 0f) {
        val w = eyeGain(rgb); val u = eyeGain(to); val first = c[0] + c[1] + c[2] == 0f; var ma = 0f; var mb = 0f; var m = 0f
        for (ch in 0..2) { val x = (rgb shr (16 - 8 * ch) and 255) / 255f * w; val y = (to shr (16 - 8 * ch) and 255) / 255f * u; ma = max(ma, x); mb = max(mb, y); dye[ch] = lerp(x, y, q); m = max(m, dye[ch]) }
        val g = if (q < 0.004f || m < 0.004f) 1f else lerp(ma, mb, q) / m; for (ch in 0..2) c[ch] += (dye[ch] * g - c[ch]) * (if (first) 1f else k)
    }
    /** The colours of one bar: those of the evening, or, with all of them, its own place on the circle, which turns slowly. */
    private fun shades(c: Int) {
        colMain.copyInto(cm); colSecond.copyInto(cs); colAccent.copyInto(ca); if (rain < 0.004f) return
        for ((n, to) in arrayOf(cm, cs).withIndex()) { hsv(0.85f * g.x[c] + 0.021f * t + 0.17f * n, 1f, 1f, hue); val w = eyeGain(rgbInt(hue)); for (ch in 0..2) to[ch] += (hue[ch] * w - to[ch]) * rain }
    }
    private fun nearBeat() = if (clock.phase > 0.75f) clock.beat + 1 else clock.beat
    /** The mean light the eyes may get over half a minute of such music. */
    private fun allowed() = (0.10f + 0.40f * e / 100f + 0.14f * wild) * (0.65f + 0.55f * set.intensity / 100f) * heft()
    /** The more weight the bass has in this part of the song, the more light: that of the drop is brighter than that of the verse. */
    private fun heft() = lerp(1f, lerp(0.8f, 1.25f, if (plan != null) 1f else sense.boom), smoothstep(30f, 55f, e) * (set.bass / 40f).coerceIn(0f, 1f))

    /** The light goes with the loudness; in a soft song the voice does that already, and a crescendo or a drop does not wait for it. */
    private fun loudly() = if (!one) 1f else lerp(lerp(0.5f, 1.22f, might), 1f, max(0.7f * slow, climbK)).let { if (plan != null) max(it, 1.12f) else it * lerp(1f, 0.62f, without()) }
    /** 0..1: a song that lives on its bass has lost it: light and movement sink until it is back. */
    private fun without() = smoothstep(2.2f * clock.spb, 4.5f * clock.spb, bassGone) * smoothstep(0.25f, 0.6f, force) * (1f - climbK)
    /** 0..1: the energy of the music as one number: how loud it is within the song and how strongly its rhythm drives. */
    private fun drivenBy() = might * (0.4f + 0.6f * force) * lerp(1f, 0.7f, without())

    private fun stroll(dt: Float) {
        val went = if (posWas.isNaN()) 0f else (clock.pos - posWas).coerceIn(0f, 0.5f); posWas = clock.pos; val with = smoothstep(0.2f, 0.55f, force) * (if (clock.sure) 1f else 0.6f)
        walk += lerp(dt / softSpb, went, with)
        if (clock.sure && with > 0.3f) { var off = clock.phase - (walk - floor(walk)); if (off > 0.5f) off -= 1f else if (off < -0.5f) off += 1f; walk += (off * min(1f, dt * 2.5f)).coerceAtLeast(-0.6f * went) * with }          // on the beat again within a second or so
        // the picture leaps a little on the beat and nearly rests before the next one, the more the stronger the rhythm, and has gone exactly one beat after one beat
        val a = 0.75f * k * smoothstep(0.1f, 0.8f, force); val f = walk - floor(walk); val now = floor(walk) + lerp(f, 1f - (1f - f) * (1f - f) * (1f - f), a); flow = if (bent.isNaN()) 0f else (now - bent).coerceIn(0f, 0.6f) * EffectCycles.BEAT_S * gear; bent = now
    }
    /** With every bar: how fast the pictures should go, from the energy of the music, and which of the paces that keep the beat is the nearest. */
    private fun shift() {
        val e = drivenBy(); val want = if (plan != null) 1f else lerp(lerp(0.27f, 1.12f, MusicalStage.speed(e)), 2f, climbK * smoothstep(0.35f, 0.8f, crescendo)); val now = ln(gear) / ln(2f); val to = ln(want) / ln(2f)
        if (abs(to - now) > 0.62f) gear = 2f.pow(floor(to + 0.5f)).coerceIn(0.25f, 2f)
    }
    /** What the time of the effects is on now, for one that comes in: whole beats since the show began. */
    val aligned: Float get() = (if (bent.isNaN()) 0f else bent) * EffectCycles.BEAT_S * gear

    // ------------------------------------------------------------------------------ the bass answers

    private fun say(f: Accent, size: Float, white: Float, role: Int, spb: Float) {
        val most = 2 + set.complexity / 30          // a clear picture: a new stroke takes the place of the oldest
        while (voices.size >= most) voices.removeAt(0)
        voices += Voice(f, t, size * (1f - 0.35f * slow), white * (1f - slow), role, f.beats * spb.coerceIn(0.3f, 0.8f) * (1f + slow), stepN); memory.accents.add(f.name, t); if (white > 0.3f) whiteNow = max(whiteNow, white)
    }

    /** How hard the beat that is nearest is struck in this song, as far as its last bars tell. */
    private fun usualForce(a: AudioFeatures) = a.grooveForce[if (a.quick) Math.floorMod(nearBeat(), 2) * 8 else Math.floorMod(nearBeat(), 4) * 4]

    /** [force] 0..1 = how hard this blow is: a hard one gives much light, a soft one little. */
    private fun strike(spb: Float, force: Float) {
        if (partyK > 0f && last.low == null) lounge.bass(force, nearBeat(), clock.sure, 0.8f)
        sinceHit = 0f; val full = since > GAP_S; val n = nearBeat(); val first = Math.floorMod(n, 4) == 0; val q = e / 100f
        if (full) { since = 0f; strikes++; stepN++; beatAge = 0f; turnGroups() }
        val drive = (set.bass / 55f).coerceIn(0.4f, 1.6f) * genre.bass * (1f + 0.35f * taste.bass)
        slam = wild; val power = ((0.3f + 0.7f * q) * (0.55f + 0.45f * bass.strength.coerceIn(0.4f, 1.5f)) * (if (first) 1f else 0.86f) * drive * (0.75f + 0.25f * budget.scale(allowed())) * lerp(0.78f, 1.08f, force) * heft()).coerceIn(0f, 1f); if (one && form.now != Section.PRE_DROP) stage.hit((if (full) 1f else 0.8f) * lerp(power, 0.45f + 0.55f * power, this.force) * (0.55f + 0.45f * force) * (1f - 0.75f * slow) * (if (toBass || last.low == null) 1f else 0.4f))
        plan?.let { p -> if (dropBeat < 7.5f) { if (full) { headEnv.fill(max(headEnv[0], 0.75f)); if (dropBeat > 0.5f && p.steps.none { abs(it.beat - dropBeat) < 0.6f }) say(kickForm, 0.55f + 0.35f * power, 0f, 0, spb) }; return } }          // the drop has its own strokes, and the drum those between them
        // quiet music swells with the bass and is never struck
        if (full && e > 20f && (e > 52f || Math.floorMod(n, 2) == 0) && form.now != Section.PRE_DROP && (slow < 0.5f || Math.floorMod(n, 2) == 0)) {          // a slow song has room for two of them in a bar
            val big = first && (e > 60f && clock.phraseBar % 4 == 0 || bass.last == BassEvent.STRONG_KICK && bass.strength > 1.25f)
            say(if (big) strongForm else kickForm, 0.35f + 0.6f * power, if (big) 0.15f * power else 0f, if (big) 1 else 0, spb) }
        // the heads have no wall of light to stand on: in a strong passage every beat is theirs, too, with all they have
        val blow = lerp(power, (if (first) 1f else 0.92f) * (0.85f + 0.15f * bass.strength.coerceIn(0.4f, 1f)) * lerp(0.8f, 1f, force), hard); val other = lerp(lerp(0.25f, 0.42f, hard), 0.75f, wild) * blow
        if (full) when (share) {
            0 -> headEnv.fill(blow)
            1 -> { turn = 1 - turn; headEnv[turn] = blow; headEnv[1 - turn] = max(headEnv[1 - turn], other) }
            else -> if (backbeat[Math.floorMod(n, 4)] > 0.5f || hard > 0.5f && Math.floorMod(n, 2) == 1) { turn = 1 - turn; headEnv[turn] = blow; headEnv[1 - turn] = max(headEnv[1 - turn], other) } else headEnv.fill(blow)
        }
        if (full && backbeat[Math.floorMod(n, 4)] > 0.5f) snap()          // the snare is known, too: it does not come late
    }

    /** A stroke of the bass, [f] 0..1: all the light there is rises with it and sinks again until the next one. */
    private fun answer(f: Float) {
        bassF = f; bassAge = 0f; answered++; if (hushed > 0.4f) return
        stage.hit(f * lerp(0.6f, 1f, force)); if (slow > 0.6f) return
        val v = f * (0.35f + 0.5f * e / 100f) * (if (plan != null) 1.1f else 1f); headEnv[turn] = max(headEnv[turn], v); headEnv[1 - turn] = max(headEnv[1 - turn], 0.7f * v)
    }

    /** The lowest octave opens after a long way there, the tempo has settled, and the song was strong before: nothing else sounds like that. */
    /** A great blow may settle that this is dance music, if there is a drum to dance to at all. */
    private fun danceable(a: AudioFeatures) = a.bpm > SLOW_BPM && habit > 0.45f && (dancing || sense.doubt < 12f && (sense.drive > 0.25f || a.regular > 0.2f && sense.heavy > 2f))
    private fun arrived(a: AudioFeatures) = sense.subJump > 6.5f && sense.subNew > 1.5f && sense.seconds > 60f && t - lastDrop > 40f && sense.tempoFor > 14f && sense.energy > 62f && sense.mean(8) > 64f && sense.mean(9) > 62f && sense.pulse > 0.8f && sense.lowShare > -7f && !a.breakdown && a.bpm > 100f

    private fun snap() { if (snapAge < 0.2f || form.now == Section.PRE_DROP || set.complexity < 15) return; snapAge = 0f; snapEnv = if (since < 0.06f || since > GAP_S) 0.3f + 0.7f * e / 100f else 0.2f; if (since > GAP_S && !(one && clock.sure && bass.present && (clock.phase > 0.75f || clock.phase < 0.12f))) { since = 0f; turn = 1 - turn; headEnv[turn] = max(headEnv[turn], 0.4f + 0.5f * e / 100f) } }

    private fun react(ev: BassEvent) {
        val spb = clock.spb; val q = e / 100f; val free = plan == null; lastEvent = ev
        if (ev != BassEvent.NORMAL_KICK) tell("bass", ev.name)
        when (ev) {
            BassEvent.SUPER_KICK -> if (free && since < 0.2f && e > 25f) { say(strongForm, 0.7f + 0.3f * q, 0.35f * q, 1, spb); headEnv.fill(1f) }
            BassEvent.STRONG_KICK -> if (free && since < 0.2f && e > 45f && voices.none { it.form == strongForm && t - it.born < 1f }) say(strongForm, 0.45f + 0.4f * q, 0.1f, 1, spb)
            BassEvent.DOUBLE_KICK -> if (free && e > 30f) say(if (groups == Groups.SIDES) Accent.TRANSFER else Accent.ECHO, 0.4f, 0f, 2, spb)          // small and somewhere else: not a second flash
            BassEvent.BASS_ROLL -> if (free && e > 30f) say(Accent.REVERSE_WATERFALL, 0.6f, 0f, 1, 2f * spb)
            BassEvent.BASS_ENTRY -> if (free) { say(Accent.CENTER_OUT, 0.55f + 0.3f * q, 0.1f, 1, 1.5f * spb); headEnv.fill(0.8f); pending = true }
            BassEvent.BASS_RETURN -> if (free) comeBack()
            BassEvent.SUSTAINED_BASS -> if (free && e > 25f) say(Accent.MIRROR_WAVE, 0.4f, 0f, 1, 2f * spb)
            BassEvent.BASS_STOP -> frozen = 3f * spb
            else -> {}
        }
    }

    /** The bass is back after a while: the first stroke is worth more than the ten that follow. */
    private fun comeBack() { val q = e / 100f; val long = (bass.pause / 6f).coerceIn(0.4f, 1f); since = 0f; beatAge = 0f; if (one) stage.hit(0.75f + 0.25f * long); say(strongForm, 0.6f + 0.4f * long, 0.45f * long, 1, clock.spb); headEnv.fill(0.7f + 0.3f * max(q, long)); opening = max(opening, 0.9f); if (baseBars >= 4) pending = true; tell("return", "%.1f".format(java.util.Locale.US, bass.pause)) }

    /** The great moment of a slow song, when the whole band comes in: the wall opens in other colours and stays wide, and nothing flashes. */
    private fun bloom() { if (t - lastBloom < 20f) return; lastBloom = t; blooms++; opening = 1f; pending = true; if (set.colour > 20) { if (one && !highWas) chorusColours(4) else if (colourBars >= (if (one) 6 else 4)) changeColours() }; tell("bloom", "%.2f".format(java.util.Locale.US, sense.boom)) }

    /** The bass has come with all its weight, though nobody would call it a drop: one great blow, and from then on more light. */
    private fun weight() { surgeT = 0f; surges++; comeBack(); headEnv.fill(1f); if (hard > 0.5f && sense.boom > 0.8f && t - lastCrown > 24f) crowned(clock.spb); if (club) burst(0.9f, false); if (mayStorm && !storm && hard > 0.5f) beginStorm(8); if (storm) blow = true else if (!mayStorm && set.white > 0 && !flash) flashes(4); tell("surge", "%.2f".format(java.util.Locale.US, sense.boom)) }
    var surges = 0; private set
    /** Surges that began a strong part of the song, counted [MusicSense.LASTING_S] later: the next time they are drops. */
    var arrivals = 0; private set

    private fun sharp() = flash || plan != null
    private fun top() = form.now == Section.PEAK || form.now == Section.DROP || form.now == Section.CHORUS && sense.energy > 72f || sense.energy > 78f
    /** Is it time for a storm, [ahead] bars from now? */
    private fun stormy(ahead: Int) = !storm && mayStorm && climbK < 0.3f && hard > 0.7f && sense.energy > 56f && form.now != Section.BUILDUP && stormRest + ahead > (if (top()) 2 else 4)
    private fun beginStorm(bars: Int) { storm = true; stormLeft = bars; flash = false; changeMove(null); tell("storm", "$bars") }
    private fun endStorm() { storm = false; blow = false; stormRest = 0; flashRest = 0; tell("storm", "gata") }
    private fun flashes(bars: Int) { if (party) return; flash = true; flashLeft = bars; if (!heads.ceiling && plan == null) changeMove(null); tell("flash", "pe ritm") }

    /** The drop: another choreography than the last ones, as big as the time since the last one allows. */
    private fun letGo(known: Boolean) {
        partyDrop = true; val rest = t - lastDrop; lastDrop = t; sense.release(); dropT = 0f; dropBeat = 0f; dropStep = 0; drops++
        dropSize = ((0.55f + 0.45f * set.drop / 65f) * (1f - 0.35f * exp(-rest / 45f)) * (1f - 0.25f * taste.soft)).coerceIn(0.35f, 1f)
        val p = pick(DropPlan.entries.map { it to 10f - 30f * memory.drops.recent(it.name, t, 1200f) - 5f * memory.moves.recent(it.move.name, t, 60f) + 5f * taste.of("d:" + it.name) + (if (it.label.endsWith("Impact") && set.colour < 30) -4f else 0f) }, 2.5f, rng)
        plan = p; memory.drops.add(p.name, t); crescendo = 0f; climbK = 0f; racing = false; charge = 0f; hushed = 0f; opening = 1f; since = 0f; beatAge = 0f; if (one) stage.hit(1f); e = max(e, 72f + 0.2f * set.intensity); headEnv.fill(1f); voices.clear(); clock.anchor(); crowned(clock.spb); burst(max(0.85f, dropSize), true)
        tell("drop", "${p.name}${if (known) " (știut)" else ""}")
        if (set.colour > 20) { if (one) chorusColours() else if (colourBars >= 8) changeColours() }
        if (mayStorm) { beginStorm(12); blow = surgeT > 2.5f } else if (set.white > 0) flashes(2 + set.white / 25)
        changeBase("drop: ${p.label}", p); if (!party) { heads.begin(p.move, clock.pos, rng.nextBoolean(), true); move = p.move; memory.moves.add(p.move.name, t); moveBars = 0 }; groups = p.groups; groupBars = 0; pending = false
    }

    // ------------------------------------------------------------------------------ the bars

    private fun bar() {
        contraBars++; if (clock.phraseBar % 4 == 0 || !clock.sure && barN % 4 == 3) { if (contra && contraBars >= 8) { contra = false; contraBars = 0 } else if (!contra && contraBars >= 12 && !form.now.calm && rng.nextInt(3) > 0) { contra = true; contraBars = 0; tell("contrast", "capetele în culoarea opusă") } }; lounge.contra = contra
        relayBars++; if ((clock.phraseBar % 4 == 0 || !clock.sure && barN % 4 == 3) && relayBars >= 8 && !last.silent && plan == null && !storm && !flash && !contra && climbK < 0.1f && form.now != Section.PRE_DROP && rng.nextInt(3) > 0) { relayBars = 0; relay.begin(slow > 0.5f && clock.spb < 0.75f); tell("relay", relay.way.label) }
        shift(); if (partyK > 0f) lounge.bar(clock.phraseBar % 4 == 0 || !clock.sure && barN % 4 == 3); barN++; baseBars++; moveBars++; accBars++; groupBars++; colourBars++
        if (e > 68f) loudBars++ else if (e < 45f) loudBars = 0
        if (storm && (--stormLeft <= 0 || hard < 0.4f && dropT > 1.5f)) endStorm()
        if (last.silent || form.now == Section.PRE_DROP || plan != null && dropBeat < 7.5f) return
        // the storm: nearly all the time where the song is at its strongest, by turns with the pictures where it is only strong
        if (!storm) { val go = stormy(1); stormRest++; if (go) beginStorm(if (top()) 8 else 4) }
        // the flashes come for a few bars and go again: as long as they are rare they are an event
        if (flash) { if (--flashLeft <= 0 || hard < 0.4f) { flash = false; flashRest = 0; tell("flash", "gata") } }
        else if (!storm) { flashRest++; if (!mayStorm && set.white > 0 && hard > 0.75f && flashRest >= 2 + (100 - set.white) / 25) flashes(if (form.now == Section.PEAK || form.now == Section.DROP) 7 else 5) }
        val v = variety(); var done = 0
        // the rhythm has become another one: so do the picture and the figure of the heads, whatever part of the song this is
        val high = form.now == Section.CHORUS || form.now == Section.PEAK || form.now == Section.DROP; if (one && high && !highWas && set.colour > 20) chorusColours(); if (highWas && !high) highEnd = t; highWas = high
        signNow?.let { s -> if (high && slow < 0.6f) { pending = false; changeBase("refrenul revine"); sound.back(s.plan); changeAccents(); return } else signNow = null }
        if (one && high && sign == null && refrain != null && !pending && baseBars in 1..6) sign = Sign(base, flipX, flipY, sound.plan)
        val turned = abs(force - baseForce); val other = turned > 0.4f && baseBars >= (if (turned > 0.6f) 1 else 2)
        if (other || pending && baseBars >= (if (slow > 0.5f) 5 else if (form.now.calm || form.now == Section.BUILDUP) 2 else 4)) { pending = false; if (one) sound.next(rng, force)
            val new = form.now in ANCHORS || form.now.calm; if (new && set.colour > 20 && colourBars >= 8) changeColours()
            changeBase(if (other) "alt ritm" else form.now.label); if (form.now == Section.BUILDUP) changeMove(HeadMove.CENTER_CONVERGENCE.takeIf { memory.moves.recent(it.name, t, 90f) == 0f } ?: HeadMove.FAN_CLOSING) else changeMove(null); changeAccents(); return }
        if (one && (clock.phraseBar % 8 == 0 || !clock.sure && barN % 8 == 0)) sound.next(rng, force)          // with every phrase the parts of the sound find other places on the wall
        // nobody looks at one colour for a minute, however long the phrases are and however the song is counted: then the next bar is good enough
        if (one && set.colour > 5 && t - colourAt > (if (form.now == Section.BUILDUP) 1.4f else 1f) * wearing) changeColours()
        // inside a part one or two things move on at a time, at the start of a phrase
        if (clock.phraseBar % 4 != 0 && clock.sure) { if (e > 60f && groupBars >= 4 && clock.phraseBar % 2 == 0) changeGroups(); return }
        if (form.now == Section.BUILDUP) return
        val stay = (genre.bars * lerp(1.45f, 0.75f, v) * (if (e > 75f) 0.75f else if (e < 30f) 1.4f else 1f) * (1f - 0.4f * slow)).toInt().coerceIn(max(if (slow > 0.5f) 5 else 4, (base.minimumDuration * (0.75f - 0.3f * slow)).toInt()), base.maximumDuration)          // its bars are twice as long, and it should see as many pictures as any other song
        if (baseBars >= stay) { changeBase("frază nouă"); done++ }
        if (colourBars >= lerp(44f, 14f, set.colour / 100f) * (1f - 0.4f * slow) || one && t - colourAt > 0.72f * wearing) {
            if (set.colour > 5) changeColours(); done++ }
        if (done < 2 && moveBars >= (move.bars * lerp(1.5f, 0.85f, v)).toInt().coerceAtLeast(4) || heads.move !in base.compatibleMovingHeadPatterns && moveBars >= 4 && !party) { changeMove(null); done++ }
        if (done < 2 && accBars >= (if (e > 70f) 4 else 8)) { changeAccents(); done++ }
        if (done < 2 && groupBars >= 4) changeGroups()
        if (done == 0 && baseBars >= 8 && v > 0.3f) vary()
    }

    /** The chorus has colours of its own, and they come back with it as its melody does; the picture is another one every time. */
    /** How long the same colours stay at most, in seconds. */
    private val wearing: Float get() = lerp(46f, 17f, set.colour / 100f)
    /** How the chorus looked the first time: with its colours the picture comes back as well, for its first bars. */
    private class Sign(val card: EffectCard, val flipX: Boolean, val flipY: Boolean, val plan: SoundField.Plan)
    private var sign: Sign? = null; private var signNow: Sign? = null
    private var refrain: LightPalette? = null; private var refrainAt = -999f; private var refrains = 0; private var highWas = false; private var highEnd = -999f
    private fun changeColours() { colours.choose(energy, form.now, genre, set.colour, memory, t, taste, refrain?.takeIf { !highWas && refrains < 3 && t - refrainAt < 150f }); worn() }
    private fun worn() { memory.colours.add(palette.id, t); colourBars = 0; colourAt = t; tell("palette", palette.id) }
    /** The chorus (or the drop) begins: it takes other colours than the verse, and whenever it comes back they come back with it. */
    private fun chorusColours(rest: Int = 8) {
        highWas = true
        if (t - highEnd < 10f) { if (colourBars >= rest) changeColours(); return }          // it has only stopped for a moment: the same chorus goes on, in other colours
        val mine = refrain?.takeIf { refrains < 5 && t - refrainAt < 200f }; refrainAt = t; signNow = if (mine != null) sign else null
        if (mine != null && looksLike(mine, palette) < 0.5f) { if (colourBars >= 4 || t - colourAt > 1.5f) { colours.back(mine); refrains++; worn(); tell("refrain", palette.id) }; return }
        // it has none yet, or the part before it has worn them for a while already
        if (colourBars >= rest || mine == null && t - colourAt > 6f) changeColours() else if (mine != null) return
        refrain = palette; refrains = 0; sign = null
    }

    private fun changeBase(reason: String, drop: DropPlan? = null) {
        val n = Need(max((energy * (1f - 0.25f * slow)).toInt(), if (drop != null) 70 else 0), form.now, bpm, lastEvent, sense.pulse, if (drop != null) drop.move else heads.move, genre, set, t, strobeOk, drop != null, drop?.flows ?: emptySet(), barN, slow, force)
        val c = selector.choose(n, memory, taste); val own = !base.obeysPalette; base = c.card; memory.play(base, t); baseBars = 0; changes++; baseForce = force
        // the same effect is another picture when it runs the other way round or at another pace
        val turnable = base.effectFamily in TURNABLE; flipX = base.symmetry < 92 && rng.nextBoolean(); flipY = turnable && variety() > 0.35f && rng.nextInt(3) == 0
        if (drop == null) signNow?.let { base = it.card; flipX = it.flipX; flipY = it.flipY; signNow = null; memory.play(base, t) }
        rate = lerp(0.8f, 1.2f, rng.nextFloat()) * lerp(0.75f, 1.1f, e / 100f); val spb = clock.spb
        fadeS = if (drop != null) 0.2f else when { e > 72f -> 1.5f * spb; e > 45f -> 3f * spb; else -> (6f * spb).coerceAtLeast(3f) }.let { if (drop != null) it else lerp(it, (5f * spb).coerceIn(3f, 5f), slow) }
        if (own) tintHold = 1.2f * fadeS          // the picture that leaves keeps to the colours of the evening until it is gone
        variation = listOfNotNull("oglindit".takeIf { flipX }, "întors".takeIf { flipY }, "viteză ×%.2f".format(java.util.Locale.US, pace)).joinToString(", ")
        whyParts = c.parts.sortedByDescending { abs(it.second) }
        why = "$reason: ${base.effectName} – ${c.score.toInt()} puncte din ${c.of} efecte potrivite; energie $energy (optim ${base.optimalEnergy}), ${form.now.label}" + (if (base.compatibleMovingHeadPatterns.contains(n.move)) ", merge cu „${n.move?.label}”" else "") + (memory.plays(base.effectId).let { if (it <= 1) ", prima dată în seara asta" else "" })
        tell("base", "${base.effectId}|${c.score.toInt()}|$reason")
        if (drop == null && e > 45f && set.complexity > 25) say(when (transition) { Transition.CENTER_OUT -> Accent.CENTER_OUT; Transition.EDGES_IN -> Accent.OUTSIDE_IN; Transition.RISE -> Accent.REVERSE_WATERFALL; Transition.DISSOLVE -> Accent.MIRROR_WAVE; Transition.FADE -> Accent.TRANSFER }, 0.35f, 0f, 1, 2f * spb)
    }

    private fun changeMove(asked: HeadMove?) {
        if (party) { val m = pick(PartyShow.FIGURES.filter { it != heads.move }.map { h -> h to 10f - 12f * memory.moves.recent(h.name, t, 180f) + 2f * taste.of("h:" + h.name) }, 1.5f, rng)
            move = m; heads.begin(m, clock.pos, rng.nextBoolean(), true); memory.moves.add(m.name, t); moveBars = 0; tell("move", m.name); return }
        val still = 1f - (set.movement / 100f + 0.3f * taste.move).coerceIn(0f, 1f)
        val through = wild * lively > 0.6f && still < 0.4f && form.now != Section.BUILDUP          // now they cross the whole room
        val m = asked ?: pick(HeadMove.entries.filter { (if (through) it.crosses else energy in it.minimumEnergy - 5..it.maximumEnergy + 5) && it != heads.move && !(flowers && it == HeadMove.STATIC) }.ifEmpty { listOf(HeadMove.SLOW_DRIFT, HeadMove.STATIC) }.map { h ->
            var s = 10f - (if (through) 4f else abs(energy - h.optimalEnergy) / 5f) + (if (h in base.compatibleMovingHeadPatterns) 7f else 0f) - 12f * memory.moves.recent(h.name, t, 180f) + 4f * taste.of("h:" + h.name)
            if (h.beats <= 8) s += -5f * max(0f, still - 0.4f) / 0.6f + (if (e > 45f) 5f * lively * max(0f, 0.4f - still) / 0.4f else 0f)
            if (form.now.calm) s += if (h.beats >= 32) 5f else -3f; if (form.now == Section.SOLO && h == HeadMove.SEARCHLIGHT) s += 6f; if (form.now == Section.BUILDUP && (h == HeadMove.CENTER_CONVERGENCE || h == HeadMove.FAN_CLOSING)) s += 8f
            if ((h == HeadMove.CENTER_CONVERGENCE || h == HeadMove.FAN_CLOSING) && form.now != Section.BUILDUP && form.now != Section.PRE_CHORUS) s -= 5f
            if (h.beats <= 8) s += 5f * wild * lively - 9f * slow else if (h.beats >= 32) s -= lerp(2f, 6f, lively) * wild          // what steps from beat to beat is kept for the songs that have one
            if (h.amplitude < 0.45f && !form.now.calm) s -= 9f * slow * smoothstep(34f, 48f, e)          // softly, but they do go for a walk
            if (h == HeadMove.BEAT_STEP || h == HeadMove.FREEZE_RELEASE || h == HeadMove.ALTERNATING_SWEEP && lively < 0.2f) s += lerp(-4f, 5f, lively) * smoothstep(0.3f, 0.7f, force)          // and there the ones that stand still on it come more often
            h to s }, 1.8f + 1.5f * variety(), rng)
        move = m; heads.begin(m, clock.pos, rng.nextBoolean(), hard > 0.5f || storm || flash || plan != null || flowers && overhead(m)); memory.moves.add(m.name, t); moveBars = 0; share = if (e < 40f) 0 else rng.nextInt(3); tell("move", m.name)
    }

    private fun changeAccents() {
        fun score(a: Accent) = 10f - abs(energy - a.optimalEnergy) / 5f + (if (a.flow == base.motionDirection) 3f else 0f) - 10f * memory.accents.recent(a.name, t, 90f) + 4f * taste.of("a:" + a.name)
        fun one(strong: Boolean, not: Accent?) = pick(Accent.entries.filter { it.strong == strong && it != not && it != Accent.INVERT && energy in it.minimumEnergy - 8..it.maximumEnergy + 5 }.ifEmpty { if (strong) listOf(Accent.COLLISION, Accent.SHOCKWAVE) else listOf(Accent.HEARTBEAT, Accent.MIRROR_WAVE) }.map { it to score(it) }, 1.8f + 1.5f * variety(), rng)
        kickForm = one(false, kickForm); strongForm = one(true, strongForm); snapKind = (snapKind + 1 + rng.nextInt(SyncScene.SNAPS - 1)) % SyncScene.SNAPS; tuneKind = (tuneKind + 1 + rng.nextInt(SyncScene.TUNES - 1)) % SyncScene.TUNES; accBars = 0; tell("accent", "${kickForm.name}|${strongForm.name}")
    }

    private fun changeGroups() { val all = Groups.entries.filter { it != groups && (e > 45f || it != Groups.THREES && it != Groups.FOURS && it != Groups.SIDES) }; groups = if (e < 30f) Groups.ALL else all[rng.nextInt(all.size)]; groupBars = 0; tell("groups", groups.name) }
    private fun vary() { rate = (rate * (if (rng.nextBoolean()) 1.15f else 0.87f)).coerceIn(0.6f, 1.4f); colours.turnRoles(); share = (share + 1) % 3 }
    private fun turnGroups() { for (c in 0 until NUM_PROFILES) for (r in 0 until g.rows) groupK[c * g.rows + r] = shapes.member(groups, c, r, stepN) }

    // ------------------------------------------------------------------------------ the wall

    private val env = FloatArray(8); private val prog = FloatArray(8); private val px = FloatArray(3); private val gate = FloatArray(NUM_PROFILES * g.rows) { 1f }

    /** The picture of the running effect becomes the picture of the show. */
    fun paint(mix: Frame, dt: Float) {
        if (k <= 0f) return
        if (partyK > 0f) mix.d.copyInto(picture)
        if (partyK < 1f) full(mix, dt) else sound.step(dt, last, max(slow, lull), if (last.silent) 0f else SOUND * k, clock.spb, lull)
        if (partyK > 0f) { lounge.paint(partyOut, picture, sound, dt, partyMuch); val q = k * smoothstep(0f, 1f, partyK) * 1f; val dark = 1f - 0.94f * hushed; for (i in partyOut.indices) mix.d[i] += (partyOut[i] * dark - mix.d[i]) * q }
        ascent.paint(mix, k * climbK * (1f - min(1f, hushed)) * (if (plan == null) 1f else 0f) * (1f - 0.6f * slow), crescendo, clock.spb, worn.main, worn.second, dt)          // the crescendo has a picture of its own
        if (climbK > 0f && plan == null) { val f = 1f - 0.42f * held4 * climbK * k; if (f < 0.999f) for (i in mix.d.indices) mix.d[i] *= f }
        voiceEar.step(dt, last); ai(dt)
        if (aiK < 0.99f) voiced.step(dt, if (plan != null || storm || last.silent) 0f else voiceEar.lead * (1f - climbK) * (1f - min(1f, hushed)) * (1f - release.open), voiceEar.loud, max(slow, lull))
        if (aiK < 0.99f) voiced.paint(mix, k * (1f - aiK), worn.main, worn.second, worn.accent, top.coerceIn(0f, 1f) * (0.65f + 0.35f * e / 100f) * lerp(1f, 0.75f, lull), force)
        // in a drop, a storm, a crescendo and the hush before it the wall belongs to them
        if (aiK > 0f) { val away = if (plan != null || storm) 1f else max(max(release.open, min(1f, 1.4f * hushed)), 0.75f * climbK); yields += (away - yields) * min(1f, dt * (if (away > yields) 25f else 3f))
            layers.paint(mix, k * aiK * (1f - yields), worn.main, worn.second, worn.accent, top.coerceIn(0f, 1f) * (0.78f + 0.22f * e / 100f) * lerp(1f, 0.85f, lull), force) }
        shutter(mix); if (!storm) release.paint(mix, k * (1f - min(1f, hushed)), worn.main, worn.second, pulseN, pulse())
        if (plan != null || storm || climbK > 0.3f || last.silent) relay.stop()
        relay.step(dt, clock.spb); fun ofHead(s: Int) = rgb[s].let { if (it == 0 || it == WHITE) worn.main else it }
        relay.paint(mix, k * (1f - min(1f, hushed)), ofHead(0), ofHead(1))
        restW = if (plan != null || storm || last.silent || !set.ai.pauses) 0f else aiK; val n = rest.shown
        rest.step(dt, if (restW > 0f) min(1f, hushed) else 0f, form.now == Section.PRE_DROP || t - gaspAt < 1.1f * clock.spb, last, music, if (aiEar.ok) voiceEar.loud * (0.15f + 0.85f * music.vocalPresence) else voiceEar.loud, clock.spb); if (rest.shown != n) tell("rest", rest.kind.name)
        rest.paint(mix, k * restW, worn.main, worn.second, worn.accent, 0.9f * top.coerceIn(0f, 1f))
    }
    /** What the music is now, for all layers; it goes on while they are off, so that they can come at once. */
    private fun ai(dt: Float) {
        aiK = (aiK + (if (set.ai.on) dt else -dt) / 0.6f).coerceIn(0f, 1f); if (aiK <= 0f) return
        val a = last; val s = music; val keen = 10f.pow((set.ai.voice - 50) / 50f * 0.6f); aiEar.step(dt, aiFrom(), AiNow.labels, keen); val p = sound.parts; val quiet = if (a.silent) 0f else 1f; val r = min(1f, dt * 14f)
        s.t += dt; s.bpm = a.bpm; s.ai = aiEar.ok; s.aiAge = aiEar.since; s.energy = quiet * e / 100f; s.subBass += (quiet * p[0] - s.subBass) * r; s.bass += (quiet * max(p[1], p[2]) - s.bass) * r
        s.kick = bassBeat() * quiet; s.snare = if (snapAge < 1f) snapEnv.coerceIn(0f, 1f) else 0f; s.mids += (quiet * (p[3] + p[4] + p[5] + p[6] + p[7] + p[8]) / 6f * 1.6f - s.mids).coerceIn(-1f, 1f) * r; s.highs += (quiet * max(p[9], max(p[10], p[11])) - s.highs) * r
        s.talk = aiEar.talk; s.vocalPresence = if (aiEar.ok) aiEar.vocal * (1f - aiEar.talk) else 0.9f * voiceEar.lead; val loud = (voiceEar.loud * (0.8f + 0.004f * set.ai.voice)).coerceIn(0f, 1f); s.vocalEnergy = loud * s.vocalPresence
        s.instrumental += (min(1f, s.mids * (1f - 0.6f * s.vocalPresence) + (if (aiEar.ok) 0.3f * max(aiEar.instruments[0], max(aiEar.instruments[1], aiEar.instruments[3])) else 0f)) - s.instrumental) * min(1f, dt * 5f); s.harmonic += (quiet * a.noteSure - s.harmonic) * r; s.transient = (quiet * a.onset).coerceIn(0f, 1f)
        s.beatConfidence = if (clock.sure) 0.5f + 0.5f * clock.lock else 0.5f * a.bpmConfidence.coerceIn(0f, 1f); s.beatPhase = clock.phase; s.energyTrend = (0.5f + 0.5f * (a.energy - a.energyLong) * 2f).coerceIn(0f, 1f); s.dropConfidence = if (plan != null) 1f else crescendo * climbK; s.silence += ((if (a.silent) 1f else 0f) - s.silence) * r; aiEar.instruments.copyInto(s.instruments)
        if (form.now != partWas) { if (partWas != null && s.energy > 0.35f && !a.silent) layers.accent(s.energy); partWas = form.now }
        val busy = plan != null || storm || a.silent
        layers.step(dt, s, a, set.ai, if (busy) 0f else smoothstep(0.25f, 0.6f, s.vocalPresence) * (1f - climbK) * (1f - min(1f, hushed)), loud, clock.pos, max(slow, lull))
    }
    /** The beams sing with the voice: how much more (or, where it whispers, less) light each head has than otherwise.  One of them leads a phrase and the other one stays a little behind it, and after a breath they change; neither moves any more for it.
     *  In a chorus the beams are near their full light anyway: only what steps back between the words lets the words be seen. */
    val headSing = FloatArray(2); private var singer = 0; private var breath0 = 0f
    private fun singing(dt: Float) {
        val l = layers.voice; val led = if (aiK <= 0f || last.silent) 0f else aiK * (1f - yields) * (1f - openShut) * smoothstep(0.1f, 0.6f, l.lead); val tone = ((l.share - 0.05f) / 0.9f).coerceIn(0f, 1f)
        if (tone < 0.18f || led < 0.1f) breath0 += dt else { if (breath0 > 0.45f) singer = 1 - singer; breath0 = 0f }
        for (s in 0..1) { val w = led * smoothstep(0.1f, 0.85f, tone).let { if (s == singer) 1.1f * it - 0.35f else 0.85f * it - 0.5f }; headSing[s] += (w - headSing[s]) * min(1f, dt * (if (w > headSing[s]) 6f - 2.5f * slow else 3f)) }
    }
    private fun full(mix: Frame, dt: Float) {
        val t0 = System.nanoTime(); val q = e / 100f; val rows = g.rows; val spb = clock.spb
        // where and when there is light the music says, whatever effect runs: that lends only its texture and a part of its colours
        if (one) sound.step(dt, last, max(slow, lull), if (plan != null || hushed > 0.3f || climbK > 0.4f || last.silent) 0f else SOUND * k, spb, lull)
        val said = if (one) sound.amount else 0f
        if (one) stage.bend(mix, 0.32f * k * (1f - lull) * smoothstep(0.15f, 0.6f, force) * (set.bass / 55f).coerceIn(0.3f, 1.4f))
        // some effects are thin lines, some a full wall: both are brought to the light this passage should have
        var avg = 0f; for (i in 0 until NUM_PROFILES * rows) { val o = i * 3; avg += max(mix.d[o], max(mix.d[o + 1], mix.d[o + 2])).coerceIn(0f, 1f) }; avg /= NUM_PROFILES * rows
        baseAvg += (avg - baseAvg) * min(1f, dt * lerp(1.5f, 6f, slow)); val wantGain = (level / max(0.03f, baseAvg)).coerceIn(0.12f, 2.1f); gain += (wantGain - gain) * min(1f, dt * (if (plan != null || wantGain < gain) 14f else 5f))
        // in a soft song the whole wall swells and sinks with the voice, as its last word: whatever the picture does by itself has been evened out above
        val sung = lerp(1f, 0.5f + 0.85f * sense.voice, slow); val calmSung = lerp(1f, 0.32f + 2f * sense.word, lull)          // a lone voice, a choir, a piano: the quiet light is theirs, at any tempo
        val lack = max(0f, 0.85f * level - gain * baseAvg)          // a few stars leave the wall black: the rest comes as a breathing gradient behind them
        val depth = (if (sense.pulse > 0.3f) (0.12f + 0.5f * q) * sense.pulse * (0.5f + set.bass / 110f) * (1f - 0.6f * slow) else 0.06f).coerceIn(0f, 0.7f).let { lerp(it, max(it, 0.74f), wild) } * (1f - hushed)
        val rest = if (groups == Groups.ALL) 0.35f else 0.62f          // a group that waits is lower than one that breathes
        for ((i, v) in voices.withIndex()) if (i < 8) { val u = (t - v.born) / v.life; prog[i] = u; env[i] = v.size * envelope(t - v.born, 0f, HOLD_S + 0.12f * v.life, 0.34f * v.life) * (1f - smoothstep(1f, 1.6f, u)) }
        val n = min(8, voices.size); val rate = min(1f, dt * 14f); val roles = colours.roles; val ph = t * 0.35f; val climb = charge * (if (plan == null) 1f else 0f)
        // a crescendo fills the wall from the floor: one stroke a beat, then two, then four, running from the fireplace outwards so that the light as a whole does not flicker
        val beatsIn = if (crescendo < 0.4f) 1f else if (crescendo < 0.72f || !fast) 2f else 4f; val edge = 0.06f + 0.97f * crescendo; val spread = if (racing) 0f else 1f / 6f; val fillK = climbK * (1f - hushed) * (if (plan == null) 1f else 0f); val fill = lerp(0.4f, 0.95f, crescendo); val bassy = smoothstep(0.8f, 1.6f, lowRate) * smoothstep(0.7f, 0.55f, crescendo)
        val lineAt = 0.05f + 1.0f * climb; val flood = if (plan != null) dropSize * envelope(dropT, 0f, 0.55f * spb, 0.3f * spb) else if (surgeT < 2f) 0.9f * envelope(surgeT, 0f, 0.35f * spb, 0.3f * spb) else 0f
        for (c in 0 until NUM_PROFILES) { val d = g.dist[c]
            shades(c); val clean = smoothstep(0.35f, 0.7f, min(satOf(cm), satOf(cs)))
            // before a drop the light gathers at the fireplace, after it the whole wall is there again
            val open = smoothstep(1.25f, 0.75f, d / max(0.12f, opening * 1.35f)).let { 0.12f + 0.88f * it }
            val run = (clock.pos * beatsIn - g.inner[c] * spread).let { it - floor(it) }; val beat1 = fillK * fill * (0.3f + 0.7f * max((1f - run) * (1f - run) * (1f - 0.7f * bassy), bassy * stage.bassImpact))
            for (r in 0 until rows) {
                val i = c * rows + r; val o = i * 3; val y = g.y[r]
                for (ch in 0..2) px[ch] = mix.d[o + ch].coerceIn(0f, 1f)
                var l = max(px[0], max(px[1], px[2]))
                // an effect that brings its own colours lends its light and its differences, the colours are those of the evening
                if (tint > 0.004f && l > 0.004f) { val s = satOf(px); val h = if (s < 0.2f) 0f else hueOf(px); val w = if (s < 0.2f) 0.5f * smoothstep(0.55f, 0.95f, l) else 0f; val b = smoothstep(0.35f, 0.65f, 0.5f + 0.5f * sin(2f * PI.toFloat() * h + 1f)) * (if (s < 0.2f) 0f else 1f)
                    for (ch in 0..2) { val a = cm[ch] + (cs[ch] - cm[ch]) * b; px[ch] += ((a + (1f - a) * w) * l - px[ch]) * tint } }
                // grey is only a dirty white: what has no colour takes that of the evening, but for the brightest points
                else if (l > 0.004f) { val s = satOf(px); if (s < 0.3f) { val w = (1f - s / 0.3f) * (1f - 0.85f * smoothstep(0.62f, 0.97f, l)); for (ch in 0..2) px[ch] += (cm[ch] * l - px[ch]) * w } }
                val want = 1f - depth * (1f - (if (groupK[i] > 0f) rest + (1f - rest) * beatEnv else 0f) * groupK[i] - (1f - groupK[i]) * 0.25f * (1f - wild))
                gate[i] += (want - gate[i]) * (if (want > gate[i]) lerp(0.75f, 0.2f, slow) else rate)
                val w0 = (if (one) lerp(stage.lit(i), 1f, max(fillK, lull)) else 1f) * (1f - 0.82f * fillK) * gain * gate[i] * open * (1f + slow * lineK.coerceAtMost(0.6f) * 1.3f * (line - 0.5f) * (2f * y - 1f)); val back = max(lack, fillUp) * open * gate[i] * (1.15f - 0.5f * y) * (0.8f + 0.2f * sin(ph + 2.4f * d)); val mixB = 0.5f + 0.5f * sin(0.6f * ph + 1.7f * d + 1.2f * y)
                // the strokes
                var a0 = 0f; var a1 = 0f; var a2 = 0f; var white = 0f; var swap = 0f
                for (j in 0 until n) { val v = voices[j]; if (env[j] < 0.01f) continue; val s = env[j] * shapes.at(v.form, c, r, prog[j].coerceAtMost(1.6f), v.n); if (s < 0.004f) continue
                    if (v.form == Accent.INVERT) { swap = max(swap, s); continue }; when (v.role) { 0 -> a0 = max(a0, s); 1 -> a1 = max(a1, s); else -> a2 = max(a2, s) }; white = max(white, v.white * s) }
                if (slam > 0.02f && plan == null) a0 = max(a0, 0.85f * slam * beatEnv * (if (groupK[i] > 0f) groupK[i] else 0.18f))          // in a strong passage the whole wall is struck, or the half whose turn it is
                if (one) a0 = max(a0, 0.72f * stage.pulse(i) * (1f - 0.8f * said * smoothstep(0.3f, 0.7f, sound.tone[i])) * (1f - fillK) * smoothstep(0.1f, 0.5f, force))          // the whole installation answers the bass at once, over whatever runs, and the place where the bass is at home most
                if (flood > 0.01f) { a0 = max(a0, flood); white = max(white, 0.55f * flood * flood) }          // the drop: everything at once
                // the small things
                val sn = if (snapEnv > 0.02f) 0.42f * snapEnv * small.snap(snapKind, c, r, snapAge, stepN) else 0f; a1 = max(a1, sn); a2 = max(a2, spark[i] * (0.35f + 0.4f * q))
                if (lineK > 0.03f) a2 = max(a2, 0.5f * lineK * small.tune(tuneKind, c, r, line, clock.pos))
                if (climb > 0.05f) a1 = max(a1, climb * 0.75f * gauss(y - lineAt, 0.05f) * (0.55f + 0.45f * beatEnv))          // the climb is a line that rises
                if (fillK > 0.01f) { val u = when (wayUp) { 1 -> 0.5f * y + 0.5f * (1f - d); 2 -> 1f - abs(2f * y - 1f); 3 -> 0.35f * y + 0.65f * d; else -> y }; val under = beat1 * smoothstep(edge + 0.05f, edge - 0.09f, u); a0 = max(a0, under); a2 = max(a2, 0.7f * under * smoothstep(0.55f, 1f, crescendo)); a1 = max(a1, fillK * 0.95f * gauss(u - edge, if (wayUp == 0) 0.045f else 0.07f)); white = max(white, 0.3f * under * crescendo * crescendo * crescendo) }
                val hush = (1f - 0.8f * hushed) * sung; var hot = 0f; var grey = 1f
                // the picture of the sound: how bright, the part of it that belongs here says; the bass wears the main colour, voices the second, cymbals the accent
                val loud = if (said > 0.01f) sound.at(i) else 1f; val part = if (said > 0.01f) sound.tone[i] else 0f; val w1 = smoothstep(0.38f, 0.54f, part); val w2 = 0.85f * smoothstep(0.76f, 0.9f, part)
                val own = if (l > 0.004f) 0.25f * smoothstep(0.05f, 0.45f, l * gain) else 0f; val weave = level * loud * (0.74f + 0.26f * min(1.7f, l * gain / max(0.05f, level))) * (1f - 0.82f * fillK) * lerp(1f, stage.lit(i), 0.25f * (1f - lull)) * lerp(1f, gate[i], 0.4f) * open
                for (ch in 0..2) {
                    var b = px[ch] * w0; if (swap > 0f) b += (cs[ch] * l * w0 * 1.2f - b) * swap
                    b += back * (cm[ch] + (cs[ch] - cm[ch]) * mixB * 0.45f)
                    if (said > 0.01f) { val h = (cm[ch] + (cs[ch] - cm[ch]) * w1).let { it + (ca[ch] - it) * w2 }; b += ((h + (if (own > 0f) (px[ch] / l - h) * own else 0f)) * weave - b) * said }
                    b = (b * sung).coerceIn(0f, 0.92f)
                    val add = (a0 * cm[ch] + a1 * cs[ch] + a2 * ca[ch]) * top * hush; val x = 1f - (1f - b) * (1f - add.coerceIn(0f, 1f))
                    px[ch] = x; hot = max(hot, x); grey = min(grey, x)
                }
                if (!whiteOk) white = 0f          // without white a blow is the colour itself at its brightest
                // two colours that lie opposite each other make grey where they meet: it is taken out, so that every light has a colour – but the white that was asked for stays
                val muddy = if (one) CLEAN * clean * grey else 0f; val back0 = if (muddy > 0.001f) hot / (hot - muddy) else 1f
                for (ch in 0..2) {
                    val x = if (muddy > 0.001f) (px[ch] - muddy) * back0 else px[ch]; val busy = x + (1f - x) * white * 0.9f
                    val low = if (lull <= 0.003f) 0f else { val a = softK * calmSung * softEven * soft.light[i] * (0.75f + 0.4f * loud) * (cm[ch] + (cs[ch] - cm[ch]) * soft.tone[i]); a + (1f - a) * 1.1f * softK * soft.glint[i] * (0.55f * ca[ch] + 0.45f) }
                    out[o + ch] = (busy + (low - busy) * lull).coerceIn(0f, 1f)
                }
            } }
        // strokes, pictures and small things add up to more or less light, as it happens: the mean of some seconds is measured, and the whole wall is brought to what rhythm and loudness ask for
        if (one) looked(dt)
        var all = 0f; for (i in 0 until NUM_PROFILES * rows) { val o = i * 3; all += max(out[o], max(out[o + 1], out[o + 2])) }; all /= NUM_PROFILES * rows; val was = trim * pump; var wide = 0f; for (i in 0 until NUM_PROFILES * rows) { val o = i * 3; wide += smoothstep(0.2f, 0.42f, max(out[o], max(out[o + 1], out[o + 2])) * was) }; wide /= NUM_PROFILES * rows; seenWide += (wide - seenWide) * min(1f, dt / 1.8f); pump = pumped(spb); pump *= lifted(all * pump * trim, dt); all *= pump; seenLight += (all - seenLight) * min(1f, dt / 1.8f)
        val steer = (if (one) 1f else 0f) * smoothstep(0.15f, 0.5f, force) * (1f - lull) * (1f - climbK) * (1f - smoothstep(0.02f, 0.2f, hushed)) * (if (plan != null || last.silent || surgeT < 1f || frozen > 0f) 0f else 1f)
        val goal = stage.brightness * top.coerceIn(0.6f, 1.15f)
        trim = if (steer > 0.5f) (trim * exp(ln((goal / max(0.05f, seenLight * trim)).coerceIn(0.6f, 1.6f)) * dt / 1.4f)).coerceIn(0.55f, 1.5f) else trim + (1f - trim) * min(1f, dt / 0.8f)
        // and how much of the wall has light at all: a few bright points give as much of it as a wall that glows, but nobody sees them from the dance floor.  What a thin picture leaves black the colours of the evening fill from behind
        val space = lerp(0.12f, 0.5f, smoothstep(0.12f, 0.42f, goal)); fillUp = if (steer > 0.5f) (fillUp + (space - seenWide) * dt * 0.55f).coerceIn(0f, FILL) else fillUp * (1f - min(1f, dt / 1.2f))
        for (i in out.indices) mix.d[i] += ((out[i] * trim * pump).coerceAtMost(1f) - mix.d[i]) * k
        costUs += ((System.nanoTime() - t0) / 1000f - costUs) * 0.02f
    }

    /** What the wall wears, as it is seen: the main colour and the second one each with what they melt into, by their light over the last moments; and the one there is more of, pure, for the beams. */
    private val seen = Array(2) { FloatArray(4) }; private var inSecond = false; private var seenIn = ""; private var seenFor = 0f; private var most = 0xFFFFFF
    private val now4 = Array(2) { FloatArray(4) }
    private fun looked(dt: Float) {
        val p = palette; if (seenIn != p.id) { seenIn = p.id; seenFor = 0f }; seenFor += dt; if (p.all) return
        val m0 = (p.main shr 16 and 255) / 255f; val m1 = (p.main shr 8 and 255) / 255f; val m2 = (p.main and 255) / 255f; val s0 = (p.second shr 16 and 255) / 255f; val s1 = (p.second shr 8 and 255) / 255f; val s2 = (p.second and 255) / 255f
        for (q in now4) q.fill(0f)
        for (i in 0 until NUM_PROFILES * g.rows) { val o = i * 3; val l = max(out[o], max(out[o + 1], out[o + 2])); if (l < 0.05f) continue; val x = out[o] / l; val y = out[o + 1] / l; val z = out[o + 2] / l
            val q = now4[if (abs(x - m0) + abs(y - m1) + abs(z - m2) <= abs(x - s0) + abs(y - s1) + abs(z - s2)) 0 else 1]; q[0] += out[o]; q[1] += out[o + 1]; q[2] += out[o + 2]; q[3] += l }
        // right after a change the old colours are still fading: they are not to be counted
        val r = min(1f, dt / (if (seenFor < SETTLE_S) 0.25f else 1.5f)); for (j in 0..1) for (ch in 0..3) seen[j][ch] += (now4[j][ch] - seen[j][ch]) * r
        val share = seen[1][3] / (seen[0][3] + seen[1][3] + 1e-3f); inSecond = share > (if (seenFor < SETTLE_S) 0.5f else if (inSecond) 0.42f else 0.58f)
        val q = seen[if (inSecond) 1 else 0]; val hi = max(q[0], max(q[1], q[2])); val lo = min(q[0], min(q[1], q[2])); if (hi - lo < 1e-3f) return
        fun pure(v: Float) = (255f * (v - lo) / (hi - lo)).toInt().coerceIn(0, 255)
        if (seenFor >= SETTLE_S) most = pure(q[0]) shl 16 or (pure(q[1]) shl 8) or pure(q[2])
    }
    /** The filter for it; one that is nearly as good stays, for the wheel is a motor. */
    private fun filter(c: Int, worn: Int): Int {
        fun far(a: Int): Float { var d = 0f; for (sh in intArrayOf(0, 8, 16)) { val v = ((a shr sh and 255) - (c shr sh and 255)) / 255f; d += v * v }; return d }
        val best = tints[FixtureDmx.nearest(tints, c)].rgb; return if (worn != best && tints.any { it.rgb == worn } && far(worn) < far(best) + 0.12f) worn else best
    }

    /** A picture that is just fading would swallow the stroke that falls into it: for an eighth of a second the wall stays a little above what it was when the stroke came. */
    private fun lifted(now: Float, dt: Float): Float {
        if (!one || last.silent || last.low == null || climbK > 0.5f) { lit = now; lift = 1f; return 1f }
        if (bassAge <= dt * 1.5f) litFrom = lit
        val want = if (bassAge < 0.13f && now > 0.015f) (max(litFrom * (1f + 0.24f * bassF), litFrom + 0.03f) / now).coerceIn(1f, 1.9f) else 1f
        lift = if (want > lift) lift + (want - lift) * lerp(1f, 0.25f, lull) else max(want, 1f + (lift - 1f) * exp(-dt / 0.12f)); lit = (now * lift).coerceAtMost(1f); return lift
    }

    /** The last word on the light: with a strong rhythm it stands lower between two strokes of the bass, so that each of them can be seen however bright the picture is; in a soft song it breathes with the bass. */
    private fun pumped(spb: Float): Float {
        if (!one || last.silent || last.low == null) { pumpWas = 1f; return 1f }
        val b = (set.bass / 55f).coerceIn(0.3f, 1.25f); val strong = smoothstep(0.15f, 0.55f, force)
        val rest = 0.55f * smoothstep(1.3f * spb, 3.5f * spb, stage.sinceHit); val hard = 0.48f * strong * b * (1f - climbK) * (1f - lull) * (1f - max(stage.bassImpact, rest))
        val beat = bassBeat(); val swell = 1f - 0.5f * min(1f, b) * (1f - strong) * (1f - climbK) * (1f - max(max(beat, 0.32f * lowBody), 0.6f * smoothstep(1.2f, 3f, bassAge))); swellMean += (swell - swellMean) * 0.006f
        // a new stroke starts from the light of the last one, and in a soft song no light goes out from one picture to the next
        val v = (1f - hard) * swell / swellMean.coerceAtLeast(0.4f); pumpWas = max(v, pumpWas * lerp(0f, 0.92f, smoothstep(0.3f, 0.85f, slow))); return pumpWas
    }

    /**
     * Flashes, counted on the light that really leaves each half of the wall: [scale] is what the master, the limits and the
     * power supply make of the picture.  True = it had to be held back.
     */
    fun guard(mix: Frame, scale: Float, dt: Float, free: Boolean = false): Boolean {
        if (k <= 0f) return false
        val rows = g.rows; var all = 0f; var held = false
        for (s in 0..1) { val from = s * 6 * rows * 3; val to = from + 6 * rows * 3; var lin = 0f; var eye = 0f; for (i in from until to step 3) { val v = (max(mix.d[i], max(mix.d[i + 1], mix.d[i + 2])) * scale).coerceIn(0f, 1f); lin += v * v; eye += FlashGuard.looks(mix.d[i] * scale, mix.d[i + 1] * scale, mix.d[i + 2] * scale) }; lin /= 6 * rows; eye /= 6 * rows
            if (!watching) { guards[s].pass(0f, lin, eye); stood[s] = sqrt(lin) }          // what is on the wall already is not a flash
            val f = if (strobeOk || free) 1f else sqrt(guards[s].step(dt, lin, kept(), rank(), ahead(), soon(), if (one && !racy && plan == null) DIM * (1f + crescendo * climbK) else 9f, idle, spare(), eye)).let { tender(s, sqrt(lin), it) }; if (f < 0.999f) { held = true; for (i in from until to) mix.d[i] *= f }; all += lin * f * f / 2f }
        watching = true; budget.step(dt, sqrt(all)); return held
    }
    /** In a soft song the light of a stroke swells within three or four pictures, instead of being there at once; what it makes of the factor [f] for a half of the wall that is as bright as [light]. */
    private fun tender(s: Int, light: Float, f: Float): Float {
        val now = light * f; val most = if (one) stood[s] + lerp(1f, (lerp(0.18f, 0.07f, lull) * stood[s]).coerceIn(lerp(0.012f, 0.005f, lull), 0.07f), smoothstep(0.3f, 0.85f, slow) * (1f - climbK)) else 9f
        stood[s] = min(now, most); return if (now > most) f * most / now else f
    }
    /** How many of the three flashes a second the bass needs for itself, as long as nobody knows when it will strike. */
    private fun kept() = if (!one || last.silent || racy || last.low == null || bassAge > 1.4f) 0 else max(if (clock.sure && force > 0.35f) kotlin.math.ceil(1.06f / clock.spb).toInt() else 0, kotlin.math.ceil(0.95f * lowRate).toInt()).coerceAtMost(3)
    /** While the bass is gone from a strong song, or something grows and nobody knows where it leads, the rest leaves one flash over: the great stroke may come at any moment. */
    private fun spare() = if (one && !last.silent && force > 0.2f && (if (racy) toDrop[0] < 0f else bassAge in 1.2f..8f)) 1 else 0
    /** The strokes to come that must find a flash: those of the bass; in a crescendo with its own beat only the drop it leads to, if the map knows that. */
    private fun ahead() = if (racy) toDrop else coming
    private fun soon() = if (!one || last.silent) 0 else if (racy) (if (toDrop[0] in 0f..1.3f) 1 else 0) else comingN
    /** A crescendo has its own beat, and that quickens; but as long as the bass plays under it, it beats with the bass. */
    private val racy: Boolean get() = climbK > 0.3f && (crescendo > 0.6f || lowRate < 1f)
    /** 2 = this is the moment of a stroke that has to be seen, 1 = of one that may be, 0 = of none.  A light that would come a tenth of a second late does not come at all: it would only be missing at the next one. */
    private fun rank(): Int = if (plan != null && dropT < 0.1f || release.age < 0.3f || openShut > 0.3f && pulseAge < 0.1f || relay.on > 0.5f) 2 else max(if (bassAge < 0.1f) (if (main) 2 else 1) else 0, if (toBass && stage.bassImpact > 0.12f && stage.sinceHit < 0.1f && bassAge > stage.sinceHit + 0.03f) (if (toMain) 2 else 1) else 0)
    private val held get() = guards[0].held + guards[1].held

    // ------------------------------------------------------------------------------ the heads

    private var gobo = 0; private var prism = 0; private val rgb = intArrayOf(0xFFFFFF, 0xFFFFFF); private var wheelT = 0f; private var sinceWheel = 9f; private var goboN = 0; private var goboFor = ""; private var goboT = 0f; private var pattern = 0; private val ringOn = BooleanArray(2)
    private val byHand = BooleanArray(2); private var wheelOf: FixtureProfile? = null; private var tints: List<WheelSlot> = emptyList()
    /** How far the heads may go at all, 0..1, as the owner has set it; and how much of that is great movement and not a fine one. */
    private var freedom = 0.35f; private val lively: Float get() = smoothstep(0.35f, 1f, freedom)
    /** 0..1: how much of the great movement there is now. An evening is long: usually the figures are small, round and unhurried and the light alone carries the rhythm; the first beats of a drop open them. */
    private var loose = 0f; private var opened = 0f; private var sinceCrown = 99f; private var vigour = 0f; private var brisk = false
    /** 0..1: while the rhythm is slow or middling the picture in their beam turns and the heads only glide, in long arcs; where it beats strongly they move. */
    var poise = 0f; private set
    /** The head has a prism that turns, and is to move finely: then its patterns belong on the ceiling, for the wall is close behind it and they would be small there. */
    private var flowers = false; private var gliding = 6f
    // in the elegant party the heads change one after the other: while one goes dark for its wheels, the other one is there
    private val wantRgb = IntArray(2); private val goboOf = IntArray(2); private val prismOf = IntArray(2); private val dressV = FloatArray(2) { 1f }; private val dressW = FloatArray(2); private val dressing = BooleanArray(2); private var sinceDress = 9f; private var dressed = false; private val shone = FloatArray(2)
    private fun dress(dt: Float, all: Int, p: Int, byHand: Boolean) {
        fun g(s: Int) = if (!byHand && openShut < 0.5f && redness(wantRgb[s]) > 0.5f) 0 else all
        if (!dressed) { dressed = true; goboOf.fill(gobo); prismOf.fill(prism); dressV.fill(1f); dressW.fill(0f); dressing.fill(false); if (k < 0.5f) { wantRgb.copyInto(rgb); for (s in 0..1) goboOf[s] = g(s); prismOf.fill(p); dressW.fill(0.25f) } }; sinceDress += dt          // the show only begins: nobody has seen them yet
        for (s in 0..1) { if (!dressing[s] && crown <= 0f && (wantRgb[s] != rgb[s] || goboOf[s] != g(s) || prismOf[s] != p) && !dressing[1 - s] && dressV[1 - s] > 0.98f && dressW[s] <= 0f && sinceDress > 2.5f) { dressing[s] = true; sinceDress = 0f }
            if (dressing[s]) { dressV[s] = max(0f, dressV[s] - dt / 0.4f); if (dressV[s] <= 0f) { rgb[s] = wantRgb[s]; goboOf[s] = g(s); prismOf[s] = p; dressW[s] = 0.25f; dressing[s] = false } }
            else if (dressW[s] > 0f) dressW[s] -= dt else dressV[s] = min(1f, dressV[s] + dt / 0.8f) }
        gobo = goboOf[0]; prism = prismOf[0]
    }
    private fun overhead(m: HeadMove) = m != HeadMove.GOBO_PROJECTION && m != HeadMove.WALL_SWEEP
    /** How fast the prism turns, 0..1; how far it has got (only a guess, for the drawing); and the light between two pictures. */
    private var turning = 0.1f; private var turnsNow = false; private var spun = 0f; private var veil = 1f; private var melting = false; private var wishing = false; private var wished = 0f
    private var watching = false; private var pumpWas = 1f; private val stood = FloatArray(2); private val beamGuard = Array(2) { FlashGuard() }; private val pairGuard = FlashGuard(); private val lastGuard = Array(2) { FlashGuard() }; private val gentle = FloatArray(2)

    /**
     * Moves, dresses and lights the heads.  [picked] = colours chosen by hand (-1 = the show decides), [goboPick] and [prismPick] as well.
     * The wheels are motors too: they turn off the beat, not more often than twice in a phrase, and in the dark.
     * While [LevelsShow] plays the storm it says in [loud] what the wall wears (left, right) and with [turn] when the next colour comes: then the wheels turn with it.
     */
    fun drive(dt: Float, states: List<HeadState>, sides: IntArray, limits: List<HeadLimits>, profile: FixtureProfile?, picked: IntArray, ownPalette: Palette?, goboPick: Int, prismPick: Int, ringPick: Int, haze: Boolean, dark: Boolean, loud: IntArray? = null, turn: Boolean = false) {
        val q = e / 100f; val spb = clock.spb; val moving = (set.movement / 50f).coerceIn(0.15f, 1.7f) * genre.move * (1f + 0.4f * taste.move)
        val soft = smoothstep(0.1f, 0.9f, slow); val goboC = profile?.gobos?.size ?: 0; val prismC = profile?.prisms?.size ?: 0
        sinceCrown = if (crown > 0f) 0f else sinceCrown + dt; val open = if (!whiteOk && !mayStorm) (if (dropT < DROP_WIDE_S) 0.5f else 0f) else if (plan != null && dropBeat < 4f || sinceCrown < OPEN_S) 1f else if (storm) 0.4f else 0f; opened += (open - opened) * min(1f, dt / (if (open > opened) 0.12f else 2.2f)); loose = if (party) 0f else max(lively, 0.8f * opened * min(1f, freedom / 0.35f)); val small = lerp(0.35f, 1f, min(1f, freedom / 0.35f))
        val go = wild * (moving - 0.5f).coerceIn(0f, 1f) * loose          // strong music takes them through the whole room, as fast as they can, if that is wanted
        val mq = q * (0.45f + 0.55f * rush)          // a slow song moves slowly, however loud it is
        val wide = lerp(0.78f, 1.08f, smoothstep(0.1f, 0.7f, sense.width))
        val great = ((0.3f + 0.7f * mq.pow(0.8f)) * (0.2f + 0.8f * moving) * lerp(1f, lerp(0.55f, 1f, smoothstep(0.4f, 0.85f, force)), smoothstep(0f, 0.25f, force)) * wide).coerceIn(0.08f, 1f).let { lerp(it, 1f, 0.85f * go) }
        val size = lerp((0.2f + 0.36f * mq.pow(0.8f)) * small * wide, great, loose) * (1f - 0.55f * charge * (if (heads.move == HeadMove.CENTER_CONVERGENCE) 0f else 1f)).let { lerp(it, (0.3f + 0.12f * q + 0.42f * breathe) * (0.5f + 0.5f * moving).coerceAtMost(1.1f), soft) }
        val speed = ((0.16f + 0.84f * mq.pow(0.9f)) * (0.3f + 0.7f * moving)).coerceIn(0.08f, 1f).let { lerp(it, 1f, go) }.let { lerp(0.52f, it, loose) }.let { lerp(it, min(it, 0.16f), sqrt(lazy)) }          // a stroll, small steps on the beat, great ways
        // the figures are of very different length: how fast the heads really go is measured, and the next steps become larger or smaller until it is what rhythm and loudness ask for
        if (dt > 0f && states.isNotEmpty()) { var v = 0f; for (i in states.indices) { if (i > 1) break; val a = headWas[i]; val l = limits.getOrNull(i) ?: break; val x = heads.x(i); val y = heads.y(i); if (!a[0].isNaN()) v = max(v, hypot((x - a[0]) * l.panSpan * (if (l.onFloor) sin(abs(y) * l.tiltSpan * PI.toFloat() / 180f) else 1f), (y - a[1]) * l.tiltSpan) / dt); a[0] = x; a[1] = y }          // turning a beam that points nearly straight up moves its light very little
            val free = one && force > 0.15f && !last.silent && crown <= 0f && climbK < 0.05f && frozen <= 0f && plan == null && moving > 0.3f
            val drive = drivenBy(); vigour += (drive - vigour) * min(1f, dt / (if (drive > vigour) 0.7f else 2.5f)); brisk = if (brisk) vigour > 0.58f else vigour > 0.74f          // quickly there, and only gone when it is really over
            // a prism that turns is a picture of its own: as long as the rhythm is not strong it does the moving
            val rest = if (party) 1f else if (prismC < 2 || prismPick in 0 until prismC - 1 || brisk || storm || plan != null || climbK > 0.3f || crown > 0f) 0f else 1f - lively; poise += (rest - poise) * min(1f, dt / (if (rest > poise) 2.5f else 1f))
            val bloom = prismC > 1 && lively < 0.5f; if (bloom != flowers) { flowers = bloom; if (bloom && overhead(heads.move)) heads.overhead() }
            toGo = lerp((4f + 20f * MusicalStage.reach(drive)) * small, (10f + 130f * MusicalStage.reach(drive)) * min(moving.pow(1.5f), 0.45f + 0.55f * moving).coerceAtMost(1.25f), loose); gliding = (2.2f + 2.6f * smoothstep(0.05f, 0.6f, drive)) * lerp(0.4f, 1f, min(1f, freedom / 0.35f)); if (party) gliding = lounge.glide(walk) * lerp(0.4f, 1f, min(1f, freedom / 0.35f)); went += (v - went) * min(1f, dt / 1.8f)
            stride = (if (free) stride * exp((ln((toGo / max(lerp(3f, 6f, loose), went)).coerceIn(0.5f, 2f))) * dt / 1.6f) else stride + (1f - stride) * min(1f, dt / 3f)).coerceIn(0.45f, 1.7f) }
        val far = (size * lerp(1f, stride, smoothstep(0.12f, 0.4f, force))).let { lerp(it, max(size, 0.42f * small), poise) }.coerceIn(0.06f, lerp(0.74f, 1f, loose)).let { if (party) lounge.reach() * (0.55f + 0.45f * freedom / 0.35f).coerceAtMost(1.5f) else it }
        // to a great drop the heads go up in the dark before it, or, if nobody knew of it, with its first blow
        val waiting = crownOk && !party && !last.silent && (dark || form.now == Section.PRE_DROP) && slow < 0.5f; val lift = crown > 0f || waiting
        // one figure in four bars of a soft song, about a quarter of a minute: wide where the voice is strong, narrow where it whispers
        val way = walk; val pace = lerp(spb, softSpb, lazy)
        heads.gentle = if (party) (if (crown > 0f) 0.4f else 1f) else 0f
        heads.step(dt, way, pace, sides, limits, states, far, max(speed, 0.9f * loose * smoothstep(1.1f, 1.5f, stride)), if (slow > 0.38f) (if (heads.move == HeadMove.BEAT_STEP) lerp(1f, 0.5f, smoothstep(0.5f, 0.8f, slow)) else heads.move.beats.coerceIn(8, 32) / 16f) else if (lively < 0.5f) (if (brisk || opened > 0.5f) 1f else 0.5f) * (if (heads.move.beats > 8) 2f else 1f) else if (go > 0.6f && move.beats > 8) 4f else if (move.beats in 16..31 && e > 90f - 0.4f * set.movement && set.movement > 35 || move.beats in 6..15 && set.movement > 65 && e > 55f && taste.move > -0.3f || go > 0.6f) 2f else 1f, (0.6f * set.motionSmoothing / 100f + 0.4f * (1f - q)).coerceIn(0f, 1f).let { lerp(it, min(it, 0.08f), go) }.let { lerp(max(it, 0.8f), it, loose) }.let { lerp(it, 1f, 0.8f * lazy) }, (frozen > 0f || form.now == Section.PRE_DROP) && climbK < 0.3f || last.silent, set.motionOffsetMs / 1000f, go, if (clock.sure) min(1f, moving) * max(0.7f * hard * (1f - lazy), 0.75f * smoothstep(0.12f, 0.5f, force)) * lerp(0.45f, 1f, loose) * (1f - poise) else 0f, lift, if (party) 0f else climbK, crescendo, clock.pos, max(1f - loose, soft), poise, gliding)
        if (one) stage.step(dt, clock, last.bpmConfidence, walk, drivenBy(), force, heads, far, (0.35f + 0.65f * set.complexity / 100f) * (1f - lull))
        // ---- what they wear
        sinceWheel += dt; wheelT = max(0f, wheelT - dt); val wheel = profile?.colors.orEmpty()
        // while they rest one picture melts into the next: the light goes down, the wheels turn in the dark, and it comes back
        val still = poise > 0.5f; veil = if (still && (melting || wheelT > 0f)) max(0f, veil - dt / MELT_S) else min(1f, veil + dt / (1.6f * MELT_S)); // in the dark moment before the bass comes back no wheel may start: the beams have to be there with its first blow.  If it stays away they have all the time
        val hold = !dark && t - gaspAt < 1.3f * spb || release.beam > 0f || one && !dark && !bass.present && t - strongAt < 9f && bass.gone < 3.2f; val hidden = !hold && (dark || hushed > 0.4f || level < 0.02f || veil < 0.03f)
        val offBeat = clock.phase in 0.4f..0.62f; val ripe = sinceWheel > max(1.8f, 4f * spb) && (offBeat || sinceWheel > 9f * spb); val may = wheelT <= 0f && !hold && (hidden && sinceWheel > 0.3f || ripe && !still)
        wished = if (wishing) wished + dt else 0f; if (!still || !wishing) melting = false else if (ripe && (sense.voice < 0.35f || wished > BREATH_S)) melting = true; wishing = false          // where the voice takes a breath
        if (wheelOf !== profile) { wheelOf = profile; tints = wheel.filter { it.rgb != WHITE } }
        val named = tints.size >= 2; val p = worn; val second = if (partyK > 0.5f && (!named || wheelFit(tints, p.second) >= wheelFit(tints, p.main) - 0.12f)) p.second else p.main          // in the elegant party each head wears one of the two colours, and they change places with the phrases; one the wheel does not have is left out
        val alone = partyK > 0.5f && named && wheelFit(tints, if (second == p.second) p.main else p.second) < 0.55f
        // the open white only where both beams stand straight up; if the drop was not known its first blow is still a coloured one
        val sweep = lift && (hidden || heads.upFor > 0f && min(dropT, surgeT) > 0.35f && (whiteOk || release.beam <= 0f))
        val white = sweep && whiteOk; val duet = (crown > 0f || swaps > 0f) && !whiteOk && partyK < 0.5f; val dressUp = swaps > 0f && release.age in 1f..1.8f          // without white each head wears one of the two colours of the wall
        for (i in states.indices) { val s = if (sides.getOrElse(i) { -1 } < 0) 0 else 1; val free = picked.getOrElse(i) { -1 } < 0 && ownPalette == null; byHand[s] = !free
            var c = if (picked.getOrElse(i) { -1 } >= 0) picked[i] else if (ownPalette != null) FixtureDmx.fullBright(rgbInt(litColour(ownPalette, 0.31f * barN / 8 + 0.27f * s))) else if (duet) (if (s == 0) p.main else p.second) else if (loud != null) loud[s] else if (partyK > 0.5f) (if (alone || contra || (s == 0) == lounge.crossed) second else if (second == p.second) p.main else p.second) else if (p.all) round(s) else if (one && most != WHITE) (if (contra && named && wheelFit(tints, opposite(most)) > 0.5f) opposite(most) else most) else if (colours.roles == 0) p.main else p.second          // the beams wear what most of the wall wears
            // on a ceiling that is lit already amber is hardly seen: by day it is the exception, and the other colour of the wall or its neighbour takes its place
            if (free && day > 0.5f && !p.all && loud == null && faintByDay(c) && barN / 8 % 4 != 3) c = listOf(p.main, p.second, 0x8A00FF).first { !faintByDay(it) && (!named || it == 0x8A00FF || wheelFit(tints, it) > 0.5f) }
            if (free && named) { if (loud == null && !p.all && !one) { val o = if (c == p.main) p.second else p.main; if (wheelFit(tints, c) < 0.62f && wheelFit(tints, o) > wheelFit(tints, c) + 0.1f) c = o }          // a colour the wheel does not have leaves the beam to its neighbour
                c = if (white || whiteOk && lift && rgb[s] == WHITE) WHITE else if (one) filter(c, rgb[s]) else tints[FixtureDmx.nearest(tints, c)].rgb }
            else if (wheel.isNotEmpty()) c = wheel[FixtureDmx.nearest(wheel, c)].rgb
            if (partyK > 0.5f) { wantRgb[s] = c; continue }
            // to white and back at once, for then the beam is dark anyway; in the storm together with the wall
            if (c != rgb[s] && (wheelT <= 0f || wheelT == WHEEL_S) && (if (free && named && (c == WHITE || rgb[s] == WHITE) || duet && (sweep || dressUp)) true else if (loud != null && free) turn || hidden else may)) { rgb[s] = c; wheelT = WHEEL_S; sinceWheel = 0f } else if (c != rgb[s]) wishing = true }
        // while they rest a picture stays for a quarter of a minute at least: it is looked at
        goboT += dt; val tale = base.effectId + move.name + goboC; if (goboFor != tale && (!still || goboT > PICTURE_S)) { goboFor = tale; goboN++; goboT = 0f; pattern = HeadOptics.pattern(base.effectId, goboN, goboC) }
        val optics = HeadOptics.of(base.effectId); val clear = move.wear == 3 && e > 60f && haze          // without haze in the air an open beam is only a dot on the wall
        var wantGobo = if (goboPick >= 0) goboPick else if (goboC < 2 || clear || lift && partyK < 0.5f || plan != null && dropBeat < 4f && optics == HeadOptics.BEAM || !still && hard > 0.6f && goboN % 3 != 2) 0          // a pattern takes more than half of the light: a great drop has none, and of the strong pictures only one in three
             else if (still || optics.gobo || move.wear == 1 || !haze) pattern else 0
        val wantPrism = if (prismPick >= 0) prismPick else if (still && (!lift || partyK > 0.5f)) prismC - 1 else if (prismC < 2 || lift || move.wear == 1 || e < 38f) 0 else if (move.wear == 2 || plan != null || e > 80f || flash && goboN % 2 == 1) prismC - 1 else if (optics.prism > 0) min(optics.prism, prismC - 1) else 0
        // all wheels turn in the same dark moment
        val now = wheelT == WHEEL_S || wheelT <= 0f && (sweep || if (loud != null) turn || hidden else may)
        val red = goboPick < 0 && openShut < 0.5f && !(partyK > 0.5f) && (0..1).any { redness(rgb[it]) > 0.5f }; if (red) wantGobo = 0          // a red beam in slow music: the prism alone makes the flower, and all the light goes through
        if (partyK > 0.5f) dress(dt, wantGobo, wantPrism, goboPick >= 0) else { dressed = false; if ((wantGobo != gobo || wantPrism != prism) && now || (goboPick >= 0 && wantGobo != gobo || prismPick >= 0 && wantPrism != prism) && wheelT <= 0f) { gobo = wantGobo; prism = wantPrism; wheelT = max(wheelT, WHEEL_S); sinceWheel = 0f } else if (wantGobo != gobo || wantPrism != prism) wishing = true }
        turning += ((if (partyK > 0.5f) lounge.spin else if (still) 0.10f + 0.22f * drivenBy().coerceIn(0f, 1f) else 0.18f + 0.14f * q) - turning) * min(1f, dt / 1.5f); val turns = prismC > 1 && prism == prismC - 1; turnsNow = turns; if (turns) spun = (spun + dt * HeadOptics.rounds(turning)).let { it - floor(it) }
        above = crown > 0f && heads.upFor > UP_WAIT_S && wheelT <= 0f && (0..1).all { rgb[it] == WHITE || byHand[it] || !whiteOk }; aboveT = if (above) aboveT + dt else 0f
        // ---- how bright: a soft light of their own in the quiet, strokes over a low rest in the strong passages
        val calm = form.now.calm || sense.pulse < 0.3f; val b = way; singing(dt); val swell = SING * AiSettings.gain(set.ai.heads)
        for (i in states.indices) { val h = states[i]; val s = if (sides.getOrElse(i) { -1 } < 0) 0 else 1; val side = if (s == 0) -1f else 1f
            // a flash comes out of the dark; any other stroke stays in the room until the next one
            val own = if (calm) (0.16f + 0.42f * q) * (0.85f + 0.15f * sin(t * 0.8f + 1.7f * s)) else lerp(0.09f + 0.26f * q, if (sharp()) 0f else 0.12f + 0.2f * q, hard).let { lerp(it, 0.26f + 0.16f * (0.5f + 0.5f * sin(0.45f * t + PI.toFloat() * s)), lull) }          // in the quiet one of them glows faintly, then the other
            var v = max(own, headEnv[s] * lerp(0.4f + 0.6f * q, 1.1f, hard) * (1f - 0.85f * lull)) * lerp(heads.move.light(b, side), 1f, 0.6f * hard) * lerp(top, max(top, 1f), hard * min(1f, set.intensity / 50f)) * breath * (1f - 0.9f * hushed) * (1f - 0.35f * charge) * (if (last.silent) 0.3f else 1f) * (0.8f + 0.2f * budget.scale(allowed()))
            if (plan != null && dropBeat < 1f) v = max(v, dropSize * envelope(dropT, 0f, 0.6f * spb, 0.25f)) else if (surgeT < 0.6f * spb) v = 1f else v = lerp(v, min(v, 1.15f) * lerp(0.62f, 1.05f, sense.boom), max(hard, smoothstep(34f, 55f, e)))          // the full light belongs to the heaviest bass
            // a picture that turns is looked at: between two strokes a part of its light stays, and its strokes are softer, so that the strong rhythm keeps the greater light
            if (poise > 0f && !lift) v = max(v * lerp(1f, 0.75f * set.restLight, poise), REST * set.restLight * poise * (1f - 0.1f * lull) * (1f - 0.9f * hushed) * (1f - 0.35f * charge) * (if (last.silent) 0.3f else 1f))
            // they beat with the wall: the same stroke, the same swell
            val blow = pulse() * (if (Math.floorMod(pulseN + s, 2) == 0) 1f else 0.7f)          // by turns one of them a little stronger
            if (one && !lift && !last.silent) { v = max(v, blow * lerp(0.8f, 1f, max(force, q)) * (1f - 0.3f * lull) * (1f - 0.9f * hushed)); v = lerp(v, 0.03f + 0.97f * blow, openShut) }
            // in a crescendo they grow with the wall, and on every stroke of it
            if (climbK > 0.01f && plan == null) { val n = if (crescendo < 0.4f || !fast) 1f else if (crescendo < 0.72f) 2f else 4f; val u = (clock.pos * n - (if (racing || !fast) 0f else 0.5f * s)).let { it - floor(it) }; v = lerp(v, lerp(0.2f, 1f, crescendo) * min(top, 1f) * (0.45f + 0.55f * (1f - u) * (1f - u)) * (1f - hushed) * (1f - 0.5f * held4), climbK) }
            val more = HeadOptics.flower(poise, gobo, prism)
            // white is softer than the wall, and so is a filter that is nearly white; a pattern takes half of it away already
            v = if (!allowedWhite(s)) 0f else if (rgb[s] == WHITE) min(v, 1f) * lerp(0.62f, (whiteLight * (if (gobo > 0) 2f else 1f)).coerceIn(0.1f, 1f), if (above) 1f else smoothstep(0.35f, 0.7f, hard)) else tinted(v, rgb[s]) * more
            // in a soft song a beam comes and goes like a breath, with the voice and with each chord
            if (soft > 0.01f) { val w = v * lerp(1f, (0.5f + 0.75f * sense.voice + 0.2f * chordGlow) * pump, soft); val step = dt * more * lerp(12f, 0.9f, soft); v = w.coerceIn(gentle[s] - 1.4f * step, gentle[s] + step) }; gentle[s] = if (wheelT > 0f && !still) 0f else v.coerceIn(0f, 1f)
            val redUp = 1f + 0.7f * redness(rgb[s]) * (1f - openShut) * (1f - min(1f, hushed)); if (!last.silent) v *= redUp; val sing = 1f + swell * headSing[s]; v = min(max(v, 1f), v * sing)          // a voice makes a beam brighter or fainter, and never lights one that is dark
            // in a pause that lasts both beams stay in the room, faintly, one breathing in while the other one breathes out
            if (restW > 0f && rest.kind.calm && !lift && !last.silent && allowedWhite(s)) v = max(v, REST_GLOW * crownLight(rgb[s]) * restW * rest.k * (0.7f + 0.3f * sin(0.8f * t + PI.toFloat() * s)))
            if (relay.on > 0f) v = lerp(v, crownLight(rgb[s]) * (0.05f + 0.95f * relay.head(s)), relay.on)
            val turn2 = byTurns(s); if (release.beam > 0f && allowedWhite(s) && !storm) v = max(v, release.beam * (if (rgb[s] == WHITE) whiteLight else 1f)) else if (turn2 >= 0f && allowedWhite(s)) v = turn2 * crownLight(rgb[s])
            v = if (wheelT > 0f) 0f else (v * veil).coerceIn(0f, 1f); if (turn2 >= 0f) v = min(v, v * beamGuard[s].step(dt, v)) else if (!strobeOk && !racing) v = min(v, v * beamGuard[s].step(dt, v, kept(), rank(), ahead(), soon(), spare = spare())) else if (one) beamGuard[s].pass(dt, v)
            if (partyK > 0f && !(rgb[s] == WHITE && !allowedWhite(s))) { val w = if (wheelT > 0f) 0f else lounge.head(s, if (rgb[s] == WHITE) 0.45f else filterLight(rgb[s]), more, (set.colourLight / 0.84f).coerceIn(0.4f, 1.4f)).let { min(1f, it * redUp * sing) }.let { lerp(it, crownLight(rgb[s]) * (0.03f + 0.97f * blow), openShut) }.let { lerp(it, crownLight(rgb[s]) * (0.05f + 0.95f * relay.head(s)), relay.on) }.let { if (release.beam > 0f) max(it, release.beam) else if (turn2 >= 0f) max(0.06f, turn2 * crownLight(rgb[s])) else it } * (if (last.silent) 0.4f else 1f) * (1f - 0.92f * hushed) * dressV[s]; v = lerp(v, w, partyK) }
            h.px = heads.x(i); h.py = heads.y(i); h.strobe = 0f; h.speed = 1f; h.rgb = rgb[s]; h.gobo = if (dressed) goboOf[s] else gobo; h.prism = if (dressed) prismOf[s] else prism; h.turn = if (prismC > 1 && h.prism == prismC - 1) turning else -1f; h.spin = spun; h.focus = -1f; h.dimmer += (v - h.dimmer) * k
            // the ring knows no half light: a quiet companion in the middle passages, with the stroke in the strong ones, out in the dark
            ringOn[s] = if (e < 14f || hushed > 0.3f || last.silent) false else if (lull > 0.5f) false else if (e < 46f || calm) true else headEnv[s] > (if (ringOn[s]) 0.22f else 0.4f)
            val ring = if (ringPick >= 0) ringPick else if (p.all) round(s + 1) else if (rgb[s] == 0xFFFFFF && !named) p.main else when (colours.roles) { 2 -> p.accent; 1 -> p.main; else -> p.second }
            if (partyK > 0.5f) h.ring = if (last.silent || hushed > 0.5f) 0 else FixtureDmx.fullBright(if (ringPick >= 0) ringPick else p.main)          // steady: a small lamp that does not blink
            else if (k > 0.5f) h.ring = if (ringOn[s] && ring != 0) FixtureDmx.fullBright(ring) else 0 }
        // each of them keeps to three flashes a second; both together have to as well, for the eye sees them on the same wall
        if (one && states.isNotEmpty()) if (strobeOk || racing) pairGuard.pass(dt, states.maxOf { it.dimmer }) else if (partyK > 0.99f || (crown > 0f || swaps > 0f) && !whiteOk) { val quick = crown > 0f || swaps > 0f; val up = if (quick) 16f else lerp(10f, 32f, openShut); val fall = if (quick) 9f else lerp(4.5f, 14f, openShut); val v = states.maxOf { it.dimmer }; val c = v * pairGuard.step(dt, v); for (i in states.indices) { val s = if (sides.getOrElse(i) { -1 } < 0) 0 else 1; val w = min(states[i].dimmer, c).coerceIn(shone[s] - fall * dt, shone[s] + up * dt); shone[s] = w * lastGuard[s].step(dt, w); states[i].dimmer = shone[s] }          // the brighter one may hide what the other does: each is counted for itself as well
        } else { val v = states.maxOf { it.dimmer }; val c = v * pairGuard.step(dt, v, kept(), rank(), ahead(), soon(), spare = spare()); for (i in states.indices) { val h = states[i]; h.dimmer = min(h.dimmer, c); shone[if (sides.getOrElse(i) { -1 } < 0) 0 else 1] = h.dimmer } }
    }

    /** With all the colours the two heads stand opposite each other on the circle and go on every four bars. */
    private fun round(s: Int): Int = FixtureDmx.fullBright(rgbInt(hsv(0.15f * (barN / 4) + 0.5f * s, 1f, 1f, FloatArray(3))))

    /** Everything about this moment in one object. */
    fun view(): Sync2View = Sync2View(t, bpm, last.bpmConfidence, clock.inBar + 1, clock.phraseBar + 1, (100f * sense.bassNow).toInt(), (100f * sense.bassHit).toInt(), (100f * sense.midNow).toInt(), (100f * sense.highNow).toInt(), energy, sense.slope, sense.level,
        form.now, (100f * form.confidence).toInt(), (100f * form.dropChance).toInt(), bass.last?.takeIf { true }, bass.strength, IntArray(MusicSense.BANDS) { (100f * sense.band[it]).toInt() },
        base.effectId, "${groups.label}, adâncime ${(100f * (0.12f + 0.5f * e / 100f) * sense.pulse).toInt()} %", if (e > 20f) "${kickForm.label} / ${strongForm.label}" else "fără", heads.move, worn, plan, budget.used(allowed()), memory.score, memory.aspects(), held,
        sense.clipping > 0.3f, (last.x?.costUs ?: 0f).toInt(), costUs.toInt(), why, whyParts, variation, sense.percussion, (100f * sense.novelty).toInt(), (100f * sense.repetition).toInt(), wish, slow > 0.5f, (100f * force).toInt(), if (plan != null || form.now == Section.DROP) 0 else (100f * crescendo * climbK).toInt(), poise > 0.5f && turnsNow,
        if (sound.amount > 0.05f) sound.plan.label else "", if (sound.amount > 0.05f) IntArray(SoundField.PARTS) { (100f * sound.parts[it]).toInt() } else null)

    private companion object {
        /** So late the ear is with the strength of a rhythm. */
        const val EAR_S = 1f
        /** Between two full strokes: never more than three a second. */
        const val GAP_S = 0.37f
        /** Up to here a song may be a slow one. */
        const val SLOW_BPM = 88f
        const val HOLD_S = 0.075f
        /** Measured on the films: with this the blows of a score and the beat, which is announced early, come together. */
        const val BLOW_LEAD_S = 0f
        const val WHEEL_S = 0.2f
        /** So long the light takes to go down before a wheel turns while the heads rest. */
        const val MELT_S = 0.5f
        /** So long a change waits for the end of a phrase. */
        const val BREATH_S = 2f
        /** So long new colours need until they are all that is seen. */
        const val SETTLE_S = 0.9f
        /** And so long one picture turns at least, before the next one comes. */
        const val PICTURE_S = 15f
        /** So long the heads stay wide open after the white moment of a great drop. */
        const val OPEN_S = 3f
        /** Without white a drop opens the heads by half, for so long: wider, but without haste. */
        const val DROP_WIDE_S = 7f
        /** The real head is so much behind the orders that it stands still only then. */
        const val UP_WAIT_S = 0.08f
        const val FAINT = 0.08f
        /** What a beam keeps between two strokes while the heads rest and the flower in it turns. */
        const val REST = 0.66f
        /** What stays of the wall between two pulses of a strong rhythm; and so many seconds lie between two at least: never more than three a second. */
        const val SHUT = 0.05f; /** By day, or with the lamps on, a wall that dark looks switched off (film of 30 December). */ const val SHUT_DAY = 0.34f; const val PULSE_S = 0.35f
        /** The mean light, squared, on which the smallest step can be seen: a wall that is a little less than a third as bright as it can be. */
        const val DIM = 0.085f
        /** So much of the light of the panels goes with the sound itself, and the rest with the effect. */
        const val SOUND = 0.94f
        /** How much of the grey is taken out of a mixture. */
        const val CLEAN = 0.65f
        /** The light that may stand behind a thin picture, at most. */
        const val FILL = 0.45f
        /** The light of a beam while the song rests. */
        const val REST_GLOW = 0.34f
        /** So much more light a beam has with the strongest voice. */
        const val SING = 0.7f
        const val WHITE = 0xFFFFFF
        val ANCHORS = setOf(Section.CHORUS, Section.DROP, Section.GROOVE, Section.VERSE, Section.BREAKDOWN, Section.PEAK)
        val TURNABLE = setOf(EffectFamily.FALL, EffectFamily.WAVE, EffectFamily.HELIX, EffectFamily.BARS, EffectFamily.CHASE, EffectFamily.SPIN)
    }
}
