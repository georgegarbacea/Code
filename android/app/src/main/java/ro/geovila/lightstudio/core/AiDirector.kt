package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** How one picture gives way to the next on the wall. */
enum class Transition { FADE, CENTER_OUT, EDGES_IN, RISE, DISSOLVE }

/** What an effect is like, so the director can choose with a reason and not by a throw of dice. */
class EffectTraits(val energy: Float, val complexity: Float, val bassy: Boolean, val bright: Boolean, val auto: Boolean)

object Traits {
    private val ENERGY = mapOf("calm" to 0.14f, "groove" to 0.5f, "build" to 0.6f, "peak" to 0.86f, "drop" to 0.95f)
    // effects for one occasion, plain colours and test-like pictures: never chosen on their own
    private val NEVER = setOf("strobe", "new_year", "tricolor", "halloween", "easter", "christmas", "snow", "blizzard", "xmas_tree", "xmas_garland", "candy_cane",
        "sleigh_bells", "xmas_snow", "white_xmas", "bday_cake", "balloons", "sparklers", "streamers", "solid_color", "warm_white", "night", "color_cycle",
        "rainbow_slow", "numbers", "tetris", "glitch", "lightning", "note_colors", "digital_rain", "vu_meter", "hourglass")
    private val SIMPLE = setOf("color_wash", "breath", "lava", "glow_orbs", "horizon", "sun_aura", "relax", "side_pump", "bass_pulse", "vertical_pulse", "horizontal_pulse",
        "cinematic", "lanterns", "tide", "heartbeat", "beat_sweep", "elevator", "color_flip", "golden_hour", "sunset", "ocean", "romantic", "candles")
    private val BUSY = setOf("milkdrop", "kaleidoscope", "confetti", "particles", "fireworks", "tunnel", "geometric", "disco_floor", "quantum_field", "black_hole", "wormhole",
        "event_horizon", "cosmic_vortex", "lasers", "laser_show", "tracers", "bass_explosion", "disco_80s", "starfield", "geysers", "supernova")
    private val BASSY = Party.SMART_BASS + setOf("bass_pulse", "bass_speakers", "kick_columns", "side_pump", "drum_kit", "beat_ripple", "geysers", "club_flash", "blinders")
    private val BRIGHT = Party.SMART_BRIGHT + setOf("light_rain", "twinkle", "starfield", "spectrum_sym", "confetti", "comet_chase", "lasers", "laser_show", "aurora", "caustics")

    // how lively each picture really is on the wall (movement, brightness, swing with the music), measured with the same song: 0 … 100
    private val LIVELY: Map<String, Float> = ("bounce:0 disco_ball:1 lanterns:2 comet_chase:2 ping_pong:3 starfield:4 aurora_curtains:5 xmas_tree:5 echo:6 tide:7 shooting_stars:8 teardrops:8 " +
        "lightning:9 pond:10 jellyfish:11 lasers:11 embers:12 horizon:13 lava:14 light_rain:14 sleigh_bells:15 balloons:16 magnetic_field:17 twinkle:17 " +
        "aurora:18 circular_orbit:19 glitch:20 beat_ripple:20 xmas_snow:21 fireworks:22 blinders:23 bday_cake:23 orbits:24 neon_skyline:25 xmas_garland:26 " +
        "nebula:26 double_helix:27 wormhole:28 streamers:29 cinematic:29 scanner:30 caustics:31 fire_ice:32 tunnel:32 color_wash:33 snake:34 tetris:35 " +
        "milkdrop:35 interference:36 music_wave:37 oscilloscope:38 theater_chase:38 glow_orbs:39 galaxy_spin:40 synth_sun:41 quantum_field:41 staircase:42 " +
        "fire:43 meteor_shower:44 glow_sticks:44 radar:45 liquid_gold:46 breath:47 new_year:47 horizontal_pulse:48 stadium_wave:49 rain_fx:50 checker:50 " +
        "kaleidoscope:51 club_flash:52 black_hole:53 geometric:53 spectrum_sym:54 black_light:55 geysers:56 confetti:56 supernova:57 center_eq:58 dual_waves:59 " +
        "dna:59 spectrum:60 event_horizon:61 tracers:62 numbers:62 winamp_fire:63 freq_waves:64 zipper:65 rainbow_waves:65 bubbles:66 disco_floor:67 eq_sym:68 " +
        "mountain_echo:68 buildup_drop:69 digital_rain:70 plasma:71 spiral:71 white_xmas:72 candy_cane:73 sig_helix:74 build_drop:74 vertical_pulse:75 " +
        "beat_blocks:76 fireplace_burst:77 cosmic_vortex:77 drum_kit:78 color_wipe:79 hourglass:80 heartbeat:80 sparklers:81 kick_columns:82 elevator:83 " +
        "digital_flames:83 stage_beams:84 heart_pulse:85 particles:86 bass_explosion:86 winamp_bars:87 music_pulse:88 neon_tubes:89 color_flip:89 bass_pulse:90 " +
        "vu_meter:91 rainbow_bars:92 disco_80s:92 bass_speakers:93 note_colors:94 side_pump:95 ripple_effect:95 spectral_mirror:96 waterfall:97 " +
        "gravity_rings:98 beat_sweep:98 music_bars:99 color_organ:100")
        .split(" ").associate { it.substringBefore(':') to it.substringAfter(':').toFloat() / 100f }

    /** Pictures that leave most of the wall black (measured in the loud passages). */
    val DARK = setOf("twinkle", "comet_chase", "heartbeat", "tunnel", "light_rain", "teardrops", "oscilloscope", "fireworks", "bounce", "disco_ball", "lightning",
        "starfield", "ping_pong", "lasers", "laser_show", "lanterns", "echo", "sleigh_bells", "music_wave", "double_helix", "shooting_stars", "club_flash", "blinders")

    private val byId: Map<String, EffectTraits> = Effects.ALL.associate { e ->
        val said = if (e.tags.isEmpty()) 0.1f else e.tags.map { ENERGY[it] ?: 0.5f }.average().toFloat()
        val base = LIVELY[e.id]?.let { if (e.tags.isEmpty()) said else 0.65f * said + 0.35f * (0.1f + 0.85f * it) } ?: said
        val cx = when { e.id in SIMPLE -> 0.2f; e.id in BUSY -> 0.85f; e.category == "ambient" || e.category == "carpathian" -> 0.3f; e.category == "signature" || e.category == "screen" -> 0.6f; else -> 0.5f }
        e.id to EffectTraits(base, cx, e.id in BASSY, e.id in BRIGHT, e.id !in NEVER && !e.strobe && e.category != "carpathian" && e.category != "ambient")
    }
    fun of(id: String): EffectTraits = byId[id] ?: EffectTraits(0.5f, 0.5f, false, false, false)
    val AUTO: List<String> = Effects.ALL.filter { of(it.id).auto }.map { it.id }
}

/** One chapter of a mood: which pictures, colours and figures it owns, and how brightly and restlessly it plays them. */
class MoodStage(
    val name: String,
    val effects: List<String>,               // empty = every effect the director may use
    val palettes: List<String>,
    val choreos: List<Choreo>,
    val palettesHigh: List<String> = palettes,
    val lo: Float = 0f, val hi: Float = 1f,  // the part of the energy scale this chapter plays in
    val level: Float = 0.8f,                 // brightness of the verse…
    val contrast: Float = 0.4f,              // …and how far the loud and the quiet passages move away from it
    val heads: Float = 0.7f,
    val speed: Float = 1f,
    val holdS: Float = 24f,                  // a picture stays about this long
    val fadeS: Float = 0f,                   // 0 = the music decides
    val pace: Float = 1f,                    // tempo of the figures: 1, 0.5 or 0.25 of the beat
    val untilS: Float = Float.MAX_VALUE,     // by the clock: the chapter ends here
    val upTo: Float = 1f,                    // by the last minutes: up to this mood
)

/**
 * An intelligent mode.  Moods share one director; they differ in their chapters and in what moves them from one
 * chapter to the next: nothing, the clock of the evening, or the energy of the last minutes.
 */
class Mood(val id: String, val emoji: String, val name: String, val hint: String, val stages: List<MoodStage>, val by: By = By.ONE,
           val reactivity: Float = 1f, val quietBpm: Float = 0f, val drops: Boolean = true) {
    enum class By { ONE, CLOCK, ENERGY }
    /** A mood with its own quiet tempo lives without music too (there is nothing to wait for). */
    val alwaysOn: Boolean get() = quietBpm > 0f
}

object Moods {
    private val CALM_FIG = listOf(Choreo.AMBIENT, Choreo.INFINITY, Choreo.SILENT, Choreo.TRANSFER)
    private val CARP = listOf("carp_canopy", "carp_mist", "carp_embers", "carp_night", "carp_sunrise", "carp_lake", "carp_fireflies", "carp_clouds", "carp_rain")
    private fun known(vararg id: String) = id.toList()
    const val DIRECTOR = "ai"

    val ALL: List<Mood> = listOf(
        Mood(DIRECTOR, "🧠", "GeoVila AI Director", "Ascultă muzica și conduce tot spectacolul", listOf(
            MoodStage("Regie automată", emptyList(), listOf("midnight", "champagne", "emerald", "purpledream", "carpsunset", "aurora", "liquidgold", "arctic"),
                Choreo.FIGURES, palettesHigh = listOf("electric", "purpledream", "arctic", "liquidgold", "carpsunset", "club", "neon", "cosmos", "emerald")))),
        Mood("apres_ski", "🎿", "Après-Ski", "De la căldura cabanei, la lounge, la petrecere", listOf(
            MoodStage("Chalet", known("carp_embers", "embers", "amb_fireplace", "golden_hour", "carp_snow", "candles", "sun_aura"), listOf("fireplace", "champagne", "golden"),
                listOf(Choreo.AMBIENT, Choreo.SILENT), hi = 0.35f, level = 0.55f, contrast = 0.12f, heads = 0.3f, speed = 0.7f, holdS = 150f, fadeS = 12f, pace = 0.5f, untilS = 1200f),
            MoodStage("Lounge", known("liquid_gold", "carp_sunrise", "carp_lake", "music_wave", "lava", "glow_orbs", "tide", "cinematic", "sig_helix", "aurora_curtains", "embers", "interference"),
                listOf("carpsunset", "champagne", "liquidgold", "purpledream"), CALM_FIG + Choreo.PENDULUM + Choreo.FOLLOW, hi = 0.6f, level = 0.65f, contrast = 0.2f, heads = 0.5f, speed = 0.85f, holdS = 70f, fadeS = 5f, pace = 0.5f, untilS = 3000f),
            MoodStage("Party", emptyList(), listOf("carpsunset", "electric", "purpledream", "liquidgold", "arctic"), Choreo.FIGURES, lo = 0.25f, level = 0.8f, heads = 0.85f, holdS = 26f)), Mood.By.CLOCK),
        Mood("cocktail", "🍸", "Cocktail Lounge", "Auriu, chihlimbar și violet, mișcări elegante", listOf(
            MoodStage("Cocktail", known("liquid_gold", "cinematic", "glow_orbs", "lava", "interference", "music_wave", "sig_helix", "tide", "dual_waves", "magnetic_field", "aurora_curtains", "lanterns", "echo", "galaxy_spin"),
                listOf("champagne", "liquidgold", "purpledream", "carpsunset"), listOf(Choreo.AMBIENT, Choreo.INFINITY, Choreo.SILENT, Choreo.PENDULUM, Choreo.TRANSFER, Choreo.FOLLOW),
                hi = 0.55f, level = 0.62f, contrast = 0.15f, heads = 0.5f, speed = 0.7f, holdS = 75f, fadeS = 7f, pace = 0.5f)), reactivity = 0.75f, drops = false),
        Mood("cinematic", "🎬", "Cinematic Experience", "Dramatic, pentru muzică orchestrală și instrumentală", listOf(
            MoodStage("Film", known("cinematic", "black_hole", "event_horizon", "wormhole", "gravity_rings", "mountain_echo", "magnetic_field", "liquid_gold", "carp_sunrise", "carp_clouds", "carp_night", "nebula", "supernova",
                "aurora_curtains", "fire_ice", "galaxy_spin", "sun_aura", "digital_flames"), listOf("midnight", "carpsunset", "arctic", "liquidgold", "purpledream", "royal"),
                listOf(Choreo.SILENT, Choreo.CONVERGENCE, Choreo.EXPANSION, Choreo.TRANSFER, Choreo.INFINITY, Choreo.FOLLOW, Choreo.DUAL),
                level = 0.6f, contrast = 0.6f, heads = 0.8f, speed = 0.75f, holdS = 45f, fadeS = 4.5f, pace = 0.5f))),
        Mood("deep_relax", "🧘", "Deep Relax", "Lent și organic, treceri de până la un minut, fără nimic brusc", listOf(
            MoodStage("Relaxare", CARP + listOf("breath", "sun_aura"), listOf("midnight", "emerald", "fireplace", "forestgreen", "champagne"), listOf(Choreo.AMBIENT),
                hi = 0.2f, level = 0.5f, contrast = 0.05f, heads = 0.25f, speed = 0.5f, holdS = 240f, fadeS = 40f, pace = 0.25f)), reactivity = 0.3f, quietBpm = 48f, drops = false),
        Mood("private_club", "💎", "Private Club", "Coregrafii spectaculoase, sincron pe ritm, contrast puternic", listOf(
            MoodStage("Club", known("stage_beams", "beat_sweep", "side_pump", "bass_speakers", "drum_kit", "club_flash", "build_drop", "blinders", "laser_show", "retro_disc", "lasers", "tunnel", "gravity_rings", "black_hole", "wormhole", "bass_explosion",
                "spectral_mirror", "circular_orbit", "cosmic_vortex", "neon_tubes", "tracers", "kick_columns", "music_wave", "glow_orbs", "fireplace_burst"),
                listOf("purpledream", "midnight", "electric", "arctic", "emerald"), listOf(Choreo.CALL, Choreo.COUNTER, Choreo.DUAL, Choreo.EXPANSION, Choreo.CONVERGENCE, Choreo.FREEZE, Choreo.PENDULUM, Choreo.FOLLOW),
                palettesHigh = listOf("electric", "purpledream", "arctic", "club", "neon"), lo = 0.15f, level = 0.72f, contrast = 0.5f, heads = 1f, speed = 1.1f, holdS = 20f)), reactivity = 1.2f),
        Mood("party_evo", "📈", "Party Evolution", "Atmosfera crește și scade odată cu ultimele minute de muzică", listOf(
            MoodStage("Încălzire", known("glow_orbs", "music_wave", "aurora", "liquid_gold", "sig_helix", "tide", "color_wash", "interference", "dual_waves", "magnetic_field", "lava"),
                listOf("champagne", "carpsunset", "purpledream", "emerald"), CALM_FIG + Choreo.FOLLOW + Choreo.PENDULUM, hi = 0.55f, level = 0.6f, contrast = 0.2f, heads = 0.5f, speed = 0.85f, holdS = 50f, fadeS = 4f, pace = 0.5f, upTo = 0.36f),
            MoodStage("Atmosferă", emptyList(), listOf("carpsunset", "purpledream", "arctic", "liquidgold", "emerald"), listOf(Choreo.PENDULUM, Choreo.FOLLOW, Choreo.INFINITY, Choreo.COUNTER, Choreo.DUAL, Choreo.CONVERGENCE, Choreo.EXPANSION, Choreo.TRANSFER),
                hi = 0.8f, level = 0.75f, heads = 0.75f, holdS = 30f, upTo = 0.58f),
            MoodStage("Petrecere", emptyList(), listOf("electric", "purpledream", "club", "neon", "arctic"), listOf(Choreo.CALL, Choreo.COUNTER, Choreo.DUAL, Choreo.EXPANSION, Choreo.CONVERGENCE, Choreo.FREEZE, Choreo.PENDULUM),
                lo = 0.3f, level = 0.82f, contrast = 0.35f, heads = 1f, speed = 1.1f, holdS = 20f)), Mood.By.ENERGY),
    )
    fun byId(id: String): Mood? = ALL.firstOrNull { it.id == id }
}

/** Keeps the colours of the evening in one family: the next palette is a neighbour of the current one, never a random one. */
object SmartPalette {
    private val feel = HashMap<String, FloatArray>()
    /** Average colour direction (hue as a direction, saturation as length) and brightness of a palette. */
    private fun of(id: String): FloatArray = feel.getOrPut(id) {
        val p = Palette.byId(id); var x = 0f; var y = 0f; var l = 0f; val n = 24
        for (i in 0 until n) { val c = p.rgb(i / n.toFloat()); val m = maxOf(c[0], c[1], c[2]); val h = hueOf(c) * 2f * PI.toFloat(); val s = satOf(c) * m
            x += cos(h) * s; y += sin(h) * s; l += m }
        floatArrayOf(x / n, y / n, l / n * 0.5f)
    }
    fun distance(a: String, b: String): Float { val u = of(a); val v = of(b); return kotlin.math.sqrt((u[0] - v[0]) * (u[0] - v[0]) + (u[1] - v[1]) * (u[1] - v[1]) + (u[2] - v[2]) * (u[2] - v[2])) }
    /** Close enough to belong together, far enough to be seen as a change; the last ones used are avoided. */
    fun next(cur: String, among: List<String>, recent: List<String>, rng: Random): String {
        val c = among.filter { it != cur && it !in recent }.ifEmpty { among.filter { it != cur } }.ifEmpty { among }
        if (cur.isEmpty()) return c[rng.nextInt(c.size)]
        return c.minBy { abs(distance(cur, it) - 0.42f) + 0.3f * rng.nextFloat() }
    }
}

/** The director's settings, all 0..1 with 0.5 as the neutral middle. */
class DirectorTuning(val diversity: Float = 0.5f, val transitions: Float = 0.5f, val complexity: Float = 0.5f, val smartPalette: Boolean = true)

/** What the director wants to see right now. */
class ShowCue {
    var effect = ""; var palette = ""; var choreo = Choreo.NONE; var accent = ""
    var transition = Transition.FADE; var fadeS = 2f
    var level = 0.7f; var heads = 0.7f; var speed = 1f; var pace = 1f
    var hold = false                 // hold your breath: the drop is about to come
    var restart = false              // the figure begins again now (a release)
    var release = false              // a short white lift with it
    var stage = ""; var why = ""
}

/**
 * GeoVila AI Director.  It reads the development of the song ([MusicMoment]) and builds the show out of the effects
 * that already exist: a picture, a second layer, a palette, a figure for wall and heads, a transition and a level.
 *
 * Rules it keeps: loud passages may be bright only because quiet ones are not; after a long peak the show takes a
 * breath; what was just seen does not come back; the wall holds still before a drop it can foresee.  Everything is
 * computed on the phone, from the sound alone.
 */
class AiDirector(seed: Int = 17) {
    private val rng = Random(seed)
    val cue = ShowCue()
    private var mood: Mood? = null
    private var stageIdx = 0; private var stageT = 0f; private var moodT = 0f; private var stageWish = 0f
    private val recent = ArrayDeque<String>(); private val used = HashMap<String, Int>()
    private val recentCh = ArrayDeque<Choreo>(); private val recentPal = ArrayDeque<String>()
    private var timeIn = 0f; private var chT = 0f; private var palT = 0f
    private var chPart = SongPart.SILENCE
    private var chBeats = 0; private var lastBeats = 0
    private var peakT = 0f; private var breath = 0f
    private var lastPart = SongPart.SILENCE
    /** Parts that feel alike share a figure: a chorus goes on with what the drop began. */
    private fun kind(p: SongPart) = when (p) { SongPart.VERSE -> 1; SongPart.CHORUS, SongPart.DROP -> 2; SongPart.BUILD -> 3; else -> 0 }
    private fun high(p: SongPart) = p == SongPart.CHORUS || p == SongPart.DROP
    private var partNew = false             // the song moved on: answer at the next bar
    private var holdT = 0f; private var lift = 0f; private var falseAlarm = 0f
    private var level = 0.6f; private var heads = 0.5f
    /** A look this very song had before and people liked (music memory): played first, then the director goes on from it. */
    var wish: SongLook? = null
    val lookAge: Float get() = timeIn

    class SongLook(val effect: String, val palette: String, val choreo: String)

    fun reset() {
        mood = null; stageIdx = 0; moodT = 0f; stageT = 0f; recent.clear(); recentCh.clear(); recentPal.clear(); used.clear()
        cue.effect = ""; cue.palette = ""; cue.choreo = Choreo.NONE; cue.accent = ""; cue.hold = false; peakT = 0f; breath = 0f; holdT = 0f; wish = null
    }

    /** The operator moves the evening on by hand. */
    fun nextStage() { mood?.let { if (it.stages.size > 1) { stageIdx = (stageIdx + 1) % it.stages.size; stageT = 0f; timeIn = 1e6f; moodT = if (stageIdx == 0) 0f else it.stages[stageIdx - 1].untilS.coerceAtMost(1e7f) } } }
    /** The operator wants something else now. */
    fun skip() { timeIn = 1e6f; chT = 1e6f }

    private fun wanted(m: MusicMoment): Float = when (m.part) {
        SongPart.SILENCE -> 0.05f; SongPart.INTRO -> 0.2f; SongPart.BREAK -> 0.12f; SongPart.VERSE -> 0.42f
        SongPart.BUILD -> 0.6f; SongPart.CHORUS -> 0.8f; SongPart.DROP -> 0.95f
    } * 0.75f + m.energy * 0.25f

    private fun chooseEffect(st: MoodStage, m: MusicMoment, a: AudioFeatures, tune: DirectorTuning): String {
        val pool = st.effects.ifEmpty { Traits.AUTO }
        val calm = breath > 0f
        val want = st.lo + (st.hi - st.lo) * (if (calm) 0.25f else wanted(m))
        val bassy = a.bass > a.high * 1.35f; val bright = a.high > a.bass * 1.1f
        val memory = (3 + tune.diversity * 14f).toInt().coerceAtMost(max(1, pool.size - 2))
        val last = cue.effect; val lastCat = if (last.isEmpty()) "" else Effects.info(last).category
        var best = pool[0]; var bs = -1e9f
        for (id in pool) {
            if (id == last && pool.size > 1) continue
            val t = Traits.of(id); val info = Effects.info(id)
            var s = -1.6f * abs(t.energy - want) - 0.5f * abs(t.complexity - (0.15f + 0.7f * tune.complexity))
            if (m.part == SongPart.BUILD && "build" in info.tags) s += 0.3f
            if ((m.part == SongPart.DROP || m.part == SongPart.CHORUS) && ("drop" in info.tags || "peak" in info.tags)) s += 0.15f
            if (bassy && t.bassy || bright && t.bright) s += 0.2f
            val ago = recent.size - recent.lastIndexOf(id)                    // 1 = the one just seen
            if (id in recent && ago <= memory) s -= 1.1f * (1f - (ago - 1f) / memory) + 0.25f
            // what this evening has not seen yet comes first, what it has seen often waits
            val u = used[id] ?: 0; s += if (u == 0) 0.45f * (0.4f + 1.2f * tune.diversity) else -min(0.6f, 0.14f * u)
            if (high(m.part) && !calm && id in Traits.DARK) s -= 0.5f          // mostly black pictures are for the quiet passages
            if (info.category == lastCat) s -= 0.1f
            if (info.category == "winamp") s -= 0.15f                         // plain analysers only now and then
            s += rng.nextFloat() * (0.12f + 0.5f * tune.diversity)
            if (s > bs) { bs = s; best = id }
        }
        return best
    }

    private fun chooseChoreo(st: MoodStage, m: MusicMoment, release: Boolean): Choreo {
        val fits = when {
            release -> listOf(Choreo.EXPANSION)
            breath > 0f -> listOf(Choreo.INFINITY, Choreo.TRANSFER, Choreo.SILENT)
            else -> when (m.part) {
                SongPart.BUILD -> listOf(Choreo.CONVERGENCE, Choreo.PENDULUM)
                SongPart.DROP, SongPart.CHORUS -> listOf(Choreo.CALL, Choreo.COUNTER, Choreo.DUAL, Choreo.EXPANSION, Choreo.FREEZE, Choreo.PENDULUM)
                SongPart.VERSE -> listOf(Choreo.FOLLOW, Choreo.PENDULUM, Choreo.INFINITY, Choreo.TRANSFER, Choreo.COUNTER, Choreo.SILENT, Choreo.CONVERGENCE)
                else -> listOf(Choreo.AMBIENT, Choreo.INFINITY, Choreo.SILENT, Choreo.TRANSFER)
            }
        }
        val c = fits.filter { it in st.choreos }.ifEmpty { st.choreos }
        val fresh = c.filter { it !in recentCh && it != cue.choreo }.ifEmpty { c.filter { it != cue.choreo } }.ifEmpty { c }
        return fresh[rng.nextInt(fresh.size)]
    }

    private fun choosePalette(st: MoodStage, m: MusicMoment, tune: DirectorTuning): String {
        val high = m.part == SongPart.CHORUS || m.part == SongPart.DROP
        val list = if (high) st.palettesHigh else st.palettes
        return if (tune.smartPalette) SmartPalette.next(cue.palette, list, recentPal.toList(), rng) else list[rng.nextInt(list.size)]
    }

    private var flatBeats = 0; private var ownPeak = false
    /** A song that is equally loud from end to end gets its verses and choruses from the show: 64 beats calmer, 32 full. */
    private fun ownForm(m: MusicMoment, nb: Int): MusicMoment {
        if (!m.flat || m.part != SongPart.VERSE) { flatBeats = 0; ownPeak = false; return m }
        flatBeats += nb
        val peak = flatBeats % 96 >= 64; val ch = peak != ownPeak; ownPeak = peak
        return if (!peak) if (ch) MusicMoment(m.part, m.beatsInPart, m.energy, m.trend, m.tension, m.climaxIn, m.minutes, true, true) else m
               else MusicMoment(SongPart.CHORUS, m.beatsInPart, max(m.energy, 0.7f), m.trend, m.tension, m.climaxIn, m.minutes, ch || m.changed, true)
    }

    /** One step; returns true when a new picture starts in this frame. */
    fun update(md: Mood, a: AudioFeatures, heard: MusicMoment, drop: Boolean, dt: Float, tune: DirectorTuning): Boolean {
        if (md !== mood) { val w = wish; reset(); wish = w; mood = md; lastBeats = a.beatCount }
        timeIn += dt; chT += dt; palT += dt; moodT += dt; stageT += dt
        val nb = (a.beatCount - lastBeats).coerceIn(0, 8); lastBeats = a.beatCount; chBeats += nb
        cue.restart = false; cue.release = false
        val m = ownForm(heard, nb)
        if (m.changed) { partNew = high(m.part) != high(lastPart) || m.part == SongPart.BUILD || m.part == SongPart.BREAK; lastPart = m.part }

        // ---- which chapter of the evening
        var stage = md.stages[stageIdx.coerceIn(md.stages.indices)]
        val goal = when (md.by) {
            Mood.By.ONE -> 0
            Mood.By.CLOCK -> md.stages.indexOfFirst { moodT < it.untilS }.let { if (it < 0) md.stages.size - 1 else it }
            Mood.By.ENERGY -> { val e = m.minutes; var i = md.stages.indexOfFirst { e <= it.upTo }.let { if (it < 0) md.stages.size - 1 else it }
                if (i < stageIdx && e > md.stages[i].upTo - 0.05f) i = stageIdx; i }           // back only when it is clearly calmer
        }
        if (goal != stageIdx) { stageWish += dt; if (md.by == Mood.By.CLOCK || stageWish > 12f && stageT > 45f) { stageIdx = if (goal > stageIdx) stageIdx + 1 else stageIdx - 1; stageT = 0f; stageWish = 0f; stage = md.stages[stageIdx]; timeIn = max(timeIn, 1e5f) } } else stageWish = 0f
        cue.stage = if (md.stages.size > 1) stage.name else ""

        // ---- contrast: long peaks earn a breath, and the breath makes the next peak
        if (m.part == SongPart.CHORUS || m.part == SongPart.DROP) peakT += dt else peakT = max(0f, peakT - dt * 2f)
        if (breath > 0f) { breath -= dt; if (breath <= 0f) { peakT = 0f; timeIn = max(timeIn, 1e5f); chT = 1e5f } }
        else if (peakT > 48f && stage.contrast > 0.15f && m.part != SongPart.DROP) { breath = 7f; timeIn = max(timeIn, 1e5f); chT = 1e5f }

        // ---- the drop that can be foreseen: the wall holds its breath for the last beat and a half
        falseAlarm = max(0f, falseAlarm - dt)
        val near = md.drops && stage.contrast > 0.15f && m.climaxIn in 0f..1.6f && m.tension > 0.6f && falseAlarm <= 0f
        if (near && !drop) { if (!cue.hold) holdT = 0f; cue.hold = true }
        if (cue.hold) { holdT += dt; if (drop || (!near && holdT > 0.35f) || holdT > 1.7f) { cue.hold = false; if (!drop) falseAlarm = 14f } }

        // ---- what to change
        val slow = 2.4f - 2f * tune.transitions.coerceIn(0f, 1f) + 0.02f / (0.05f + tune.transitions)          // 2.8 … 1.4 … 0.4
        val hold = stage.holdS * slow * 0.75f
        val bar = nb > 0 && a.beatCount % 4 == 0 || a.bpm <= 0f || m.part == SongPart.SILENCE
        val big = md.drops && drop
        var new = false
        when {
            cue.effect.isEmpty() -> new = true
            big -> new = timeIn > 1.5f
            cue.hold || m.climaxIn in 0f..7f && md.drops -> {}         // nothing new just before the high point
            m.part == SongPart.BUILD && m.tension > 0.7f && timeIn < 40f -> {}     // the drop will bring the next picture, not its last two bars
            timeIn >= 1e4f -> new = bar
            partNew && bar && stage.fadeS < 10f && timeIn > min(20f, hold * 0.55f) -> { new = true; partNew = false }
            timeIn > hold -> new = bar
        }
        if (new) {
            val look = wish; wish = null
            val next = look?.effect?.takeIf { e -> Effects.ALL.any { it.id == e && !it.strobe } } ?: chooseEffect(stage, m, a, tune)
            cue.effect = next; recent.addLast(next); if (recent.size > 20) recent.removeFirst(); used[next] = (used[next] ?: 0) + 1
            if (used.size > 12 && used.values.sum() > 120) for (k in used.keys.toList()) used[k] = used[k]!! / 2
            timeIn = 0f
            val f = when (m.part) { SongPart.DROP -> 0.8f; SongPart.CHORUS -> 2f; SongPart.BUILD -> 2.6f; SongPart.VERSE -> 3.6f; else -> 5f }
            cue.fadeS = (if (stage.fadeS > 0f) stage.fadeS * (1.5f - tune.transitions) else if (big) 0.7f else f * (1.4f - 0.8f * tune.transitions)).let { if (md.quietBpm > 0f) it.coerceIn(20f, 60f) else it }
            cue.transition = when {
                stage.fadeS >= 10f -> Transition.FADE
                big -> Transition.CENTER_OUT
                m.part == SongPart.BUILD -> Transition.EDGES_IN
                m.part == SongPart.CHORUS -> if (rng.nextBoolean()) Transition.CENTER_OUT else Transition.RISE
                else -> listOf(Transition.FADE, Transition.DISSOLVE, Transition.RISE)[rng.nextInt(3)]
            }
            cue.why = when { big -> "drop"; breath > 0f -> "respirație după vârf"; else -> m.part.label.lowercase() }
            // a second, light layer over the picture, only where the music is full and the wall is asked to be rich
            val rich = tune.complexity > 0.55f && (m.part == SongPart.CHORUS || m.part == SongPart.DROP) && Traits.of(next).complexity < 0.7f && stage.hi > 0.6f && breath <= 0f
            cue.accent = if (rich) listOf("twinkle", "confetti", "shooting_stars", "light_rain", "comet_chase")[rng.nextInt(5)].let { if (it == next) "twinkle" else it } else ""
            if (look != null) {
                if (Palette.ALL.any { it.id == look.palette }) { cue.palette = look.palette; palT = 0f }
                Choreo.byId(look.choreo)?.let { cue.choreo = it; chT = 0f; chBeats = 0 }
            }
        }
        // the palette is part of the evening, not of the effect: it stays through several pictures
        val palHold = (if (stage.fadeS >= 10f) 300f else 55f) * slow
        // the refrain has colours of its own: it may ask for them earlier
        val ask = high(m.part) && stage.palettesHigh !== stage.palettes && cue.palette !in stage.palettesHigh
        if (cue.palette.isEmpty() || new && palT > (if (!tune.smartPalette) 0f else if (ask) palHold * 0.35f else palHold) || new && md.by != Mood.By.ONE && stageT < 1f) {
            cue.palette = choosePalette(stage, m, tune); palT = 0f; recentPal.addLast(cue.palette); while (recentPal.size > max(1, stage.palettes.size - 2).coerceAtMost(6)) recentPal.removeFirst()
        }
        // the figure lasts one or two phrases; a drop always opens
        val chHold = if (cue.choreo == Choreo.EXPANSION && md.drops) 9f else max(14f, 26f * slow * (if (stage.pace < 1f) 1.8f else 1f))
        if (big || cue.choreo == Choreo.NONE || cue.choreo !in stage.choreos || !cue.hold && bar && !(m.part == SongPart.BUILD && m.tension > 0.7f && kind(chPart) == 3) && (chT > chHold && chBeats >= 16 || kind(chPart) != kind(m.part) && chT > 6f && m.beatsInPart >= 4 || a.bpm <= 0f && chT > chHold * 1.3f)) {
            cue.choreo = chooseChoreo(stage, m, big && Choreo.EXPANSION in stage.choreos); chT = 0f; chBeats = 0; chPart = m.part
            recentCh.addLast(cue.choreo); if (recentCh.size > 3) recentCh.removeFirst()
            if (big) { cue.restart = true; cue.release = true }
        }

        // ---- the level: contrast, not permanent maximum
        val c = stage.contrast
        val at = when {
            breath > 0f -> -0.6f
            else -> when (m.part) {
                SongPart.SILENCE -> -0.8f; SongPart.INTRO -> -0.5f; SongPart.BREAK -> -0.7f; SongPart.VERSE -> -0.1f + 0.3f * (m.energy - 0.5f)
                SongPart.BUILD -> -0.5f + 0.7f * m.tension; SongPart.CHORUS -> 0.65f; SongPart.DROP -> 1f
            }
        }
        val goalL = (stage.level * (1f + c * at)).coerceIn(0.15f, 1f)
        level += (goalL - level) * min(1f, dt * (if (big || m.part == SongPart.DROP) 8f else if (stage.fadeS >= 10f) 0.08f else 0.9f))
        val goalH = stage.heads * (0.55f + 0.45f * ((at + 0.8f) / 1.8f).coerceIn(0f, 1f))
        heads += (goalH - heads) * min(1f, dt * (if (m.part == SongPart.DROP) 8f else 0.8f))
        cue.level = level; cue.heads = heads; cue.speed = stage.speed * (if (breath > 0f) 0.7f else 1f)
        cue.pace = if (m.part == SongPart.BREAK || m.part == SongPart.INTRO || m.part == SongPart.SILENCE || breath > 0f) min(stage.pace, 0.5f) else stage.pace
        return new
    }
}
