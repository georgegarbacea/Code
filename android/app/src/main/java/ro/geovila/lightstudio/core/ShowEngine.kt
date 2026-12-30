package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

enum class Mode(val label: String, val hint: String) {
    CHALET("Chalet", "Lumină caldă"),
    LOUNGE("Lounge", "Scene"),
    PARTY("Party", "Automat"),
    DJ("DJ", "Alegi tu"),
}

/** Live control state (what the operator can change while the show runs). */
data class ShowState(
    val mode: Mode = Mode.CHALET,
    val brightness: Float = 0.7f,
    val headsLevel: Float = 1f,
    val master: Float = 1f,             // general intensity: the LED wall and every DMX fixture together
    val headsEnabled: Boolean = true,
    val intensity: Float = 1f,
    val speed: Float = 1f,
    val sensitivity: Float = 1f,
    val warmKelvin: Float = 2700f,
    val partyStyle: String = "auto",
    val loungeScene: String = "auto",
    val djEffect: String = "spectrum_sym",
    val djPalette: String = "auto",
    val djProgram: MhProgram = MhProgram.SYM_SWEEP,
    val headFx: String = "auto",        // the look of the moving heads picked on the Heads page; auto = they follow the party
    val duo: String = "",               // an effect for wall and heads together (see [Duos]); empty = none
    val before: Loudness? = null,       // what the light was set to before Levels MAX turned everything up
    val headPalette: String = "auto",   // colours of the heads; auto = the colours of the wall
    val headColor: Int = -1, val headColorR: Int = -1,       // one colour for the left and the right heads; -1 = by the palette above
    val headGobo: Int = -1, val headPrism: Int = -1,         // pattern and prism picked by hand; -1 = they go with the music
    val headRing: Int = -1,             // the ring around the lens: -1 = as the beam, 0 = off, otherwise its colour
    val manual: List<HeadManual> = listOf(HeadManual(), HeadManual()),     // per fixture: what the hand console set
    val manualSel: Int = -1,            // the fixture the hand console works on, -1 = all of them
    val partyPalette: String = "auto",  // colours picked by hand for Party / Disco; auto = the style decides
    val symmetric: Boolean = true,
    val strobe: Boolean = false,        // live toggle, never persisted
    val blackout: Boolean = false,
    val color: Int = 0xFF8A3D,
    val noMusic: Boolean = false,       // Party / DJ on the inner tempo instead of the microphone
    val virtualBpm: Float = 110f,
    val source: String = "phone",       // phone = the sound the phone itself plays (YouTube, Spotify…) | mic = the room
    val lightDelayMs: Int = -1,         // lights wait this long for a Bluetooth speaker's sound; -1 = automatic
    val choreo: String = "auto",        // what wall and heads dance together: auto = the mode decides, off = never, or one figure
    // the atmosphere controls, 0..1 with 0.5 as "as designed"; brightness, speed and headsLevel above belong to the same set
    val reactivity: Float = 0.5f, val diversity: Float = 0.5f, val transitions: Float = 0.5f, val complexity: Float = 0.5f, val headsSpeed: Float = 0.5f,
    val smartPalette: Boolean = true,
    val smooth: Float = 0.5f,           // how long one picture takes to become the next: 0 = short, 0.5 = soft, 1 = very long
    val sync2: Sync2Settings = Sync2Settings(),          // the controls of Super Sync 2.0
    val day: Boolean = false,           // the room is in daylight: everything as bright and as full of colour as the panels can
    val syncMax: Boolean = false,       // it may strike like Levels MAX in the strongest passages: on by default only on the owner's phone (ShowController.maxDrop); it ends by itself, and never runs on a guest's phone
) {
    /** Every mode follows the music from the room unless "no music" is on. */
    val needsMusic: Boolean get() = !noMusic
}

class PartyStyle(val id: String, val name: String, val palettes: List<String>, val pools: Map<String, List<String>>,
                 val phraseBeats: Int, val speed: Float, val soft: Boolean = false,     // soft: slow fades, no flash on a drop
                 val heads: String = "normal",                                          // how the moving heads play: normal | disco
                 val smooth: Boolean = false,                                           // long, gentle cross-fades and no drop flash, heads still follow the music
                 val minHoldS: Float = 0f)                                              // an effect stays at least this long (no restless switching)

/**
 * The six big cards of the Party Studio. They are not a second set of modes: each one is a setting of the show
 * that already exists (mode, style, blackout), so the wall and the heads always follow the same engine.
 */
enum class StudioPreset(val emoji: String, val label: String, val hint: String) {
    RELAX("🛋️", "Relax", "Lumină caldă · proiectoare stinse"),
    LOUNGE("🌙", "Lounge", "Lent și elegant · gobo pe pereți"),
    PARTY("🎉", "Party", "Elegant, pe ritmul muzicii"),
    DISCO("🕺", "Disco", "Rapid · prismă și gobo"),
    MANUAL("🎛️", "Manual", "Comanzi tu fiecare proiector"),
    OFF("🌑", "Off", "Totul stins");

    fun apply(st: ShowState): ShowState = when (this) {
        RELAX -> st.copy(mode = Mode.CHALET, blackout = false)
        LOUNGE -> st.copy(mode = Mode.LOUNGE, blackout = false)
        PARTY -> st.copy(mode = Mode.PARTY, headFx = "auto", partyStyle = if (st.partyStyle == "disco" || st.partyStyle == "auto") ELEGANT else st.partyStyle, blackout = false)
        DISCO -> st.copy(mode = Mode.PARTY, headFx = "auto", partyStyle = "disco", blackout = false)
        MANUAL -> st.copy(mode = Mode.DJ, blackout = false)
        OFF -> st.copy(blackout = true)
    }

    companion object {
        fun of(st: ShowState): StudioPreset = when {
            st.blackout -> OFF
            st.mode == Mode.CHALET -> RELAX
            st.mode == Mode.LOUNGE -> LOUNGE
            st.mode == Mode.PARTY -> if (st.partyStyle == "disco") DISCO else PARTY
            else -> MANUAL
        }
    }
}

object Party {
    val SMART_BASS = setOf("bass_explosion", "ripple_effect", "heart_pulse", "spectral_mirror", "circular_orbit", "cosmic_vortex", "disco_80s",
        "gravity_rings", "black_hole", "wormhole", "mountain_echo", "event_horizon")
    val SMART_BRIGHT = setOf("shooting_stars", "rain_fx", "galaxy_spin", "double_helix", "music_wave", "aurora_curtains", "fire_ice", "disco_80s",
        "quantum_field", "liquid_gold", "interference", "magnetic_field", "sig_helix", "event_horizon")

    val STYLES: List<PartyStyle> = listOf(
        PartyStyle("club", "Club", listOf("club", "neon", "house"), mapOf(
            "calm" to listOf("color_wash", "dual_waves", "aurora", "heartbeat", "lava"),
            "groove" to listOf("retro_disc", "laser_show", "stage_beams", "beat_sweep", "side_pump", "bass_speakers", "drum_kit", "club_flash", "spectrum_sym", "beat_ripple", "vertical_pulse", "comet_chase", "eq_sym", "bass_pulse", "winamp_bars", "disco_ball", "bounce", "ping_pong", "lasers", "staircase",
                "stadium_wave", "kick_columns", "checker", "disco_floor", "zipper", "color_flip", "elevator", "snake", "tetris", "center_eq", "numbers"),
            "peak" to listOf("laser_show", "stage_beams", "build_drop", "beat_sweep", "blinders", "bass_speakers", "club_flash", "fireplace_burst", "particles", "geometric", "vertical_pulse", "tunnel", "milkdrop", "fireworks", "lasers",
                "confetti", "geysers", "color_wipe", "tracers", "kick_columns", "color_flip", "hourglass"),
            "build" to listOf("scanner", "vertical_pulse", "comet_chase", "theater_chase", "spiral", "buildup_drop", "staircase", "snake", "elevator", "radar", "zipper"),
            "drop" to listOf("laser_show", "fireplace_burst", "particles", "fireworks", "buildup_drop", "confetti", "geysers")), 16, 1.2f, heads = "sync"),
        PartyStyle("festival", "Festival", listOf("festival", "rainbow", "neon"), mapOf(
            "calm" to listOf("aurora", "dual_waves", "rainbow_waves", "plasma", "lava"),
            "groove" to listOf("laser_show", "stage_beams", "beat_sweep", "build_drop", "club_flash", "drum_kit", "bass_speakers", "dual_waves", "beat_ripple", "rainbow_waves", "spectrum_sym", "light_rain", "kaleidoscope", "winamp_fire", "bounce", "ping_pong", "dna", "staircase",
                "stadium_wave", "confetti", "disco_floor", "snake", "tetris", "color_wipe", "hourglass", "numbers"),
            "peak" to listOf("laser_show", "stage_beams", "build_drop", "beat_sweep", "club_flash", "blinders", "fireplace_burst", "particles", "tunnel", "meteor_shower", "fireworks", "milkdrop", "starfield", "lasers", "confetti", "geysers", "color_wipe", "color_flip", "tracers"),
            "build" to listOf("vertical_pulse", "scanner", "comet_chase", "spiral", "buildup_drop", "staircase", "elevator", "snake", "stadium_wave"),
            "drop" to listOf("laser_show", "fireplace_burst", "particles", "fireworks", "buildup_drop", "confetti", "geysers")), 16, 1.1f, heads = "sync"),
        PartyStyle("techno", "Techno", listOf("techno", "ice", "mono"), mapOf(
            "calm" to listOf("horizontal_pulse", "freq_waves", "twinkle", "digital_rain", "oscilloscope"),
            "groove" to listOf("laser_show", "stage_beams", "beat_sweep", "side_pump", "drum_kit", "bass_speakers", "club_flash", "geometric", "horizontal_pulse", "scanner", "eq_sym", "vertical_pulse", "oscilloscope", "digital_rain", "winamp_bars", "lasers", "checker", "elevator", "zipper", "radar", "tracers", "center_eq", "numbers"),
            "peak" to listOf("laser_show", "stage_beams", "build_drop", "beat_sweep", "blinders", "club_flash", "geometric", "tunnel", "vertical_pulse", "glitch", "lightning", "milkdrop", "lasers", "tracers", "kick_columns", "checker", "zipper"),
            "build" to listOf("scanner", "geometric", "theater_chase", "buildup_drop", "radar", "elevator", "zipper"),
            "drop" to listOf("laser_show", "geometric", "fireplace_burst", "lightning", "kick_columns", "tracers")), 16, 1.15f, heads = "sync"),
        // the disco floor: mirror ball, coloured squares, lasers; the moving heads play faster, with prism and gobos
        PartyStyle("disco", "Disco", listOf("disc", "club", "party", "neon", "rainbow"), mapOf(
            "calm" to listOf("retro_disc", "disco_ball", "color_wash", "dual_waves", "glow_orbs"),
            "groove" to listOf("retro_disc", "laser_show", "disco_ball", "disco_floor", "color_flip", "checker", "stadium_wave", "bounce", "ping_pong", "spectrum_sym", "beat_ripple", "glow_sticks", "kick_columns", "lasers"),
            "peak" to listOf("retro_disc", "laser_show", "disco_floor", "lasers", "tracers", "confetti", "kick_columns", "color_flip", "fireworks", "color_wipe", "disco_ball"),
            "build" to listOf("scanner", "staircase", "buildup_drop", "stadium_wave", "zipper"),
            "drop" to listOf("laser_show", "confetti", "fireworks", "tracers", "disco_floor")), 16, 1.2f, heads = "disco"),
        PartyStyle("chill", "Chill", listOf("chill", "ocean", "aurora", "candy"), mapOf(
            "calm" to listOf("aurora", "color_wash", "twinkle", "plasma", "teardrops", "lava", "starfield", "dna", "note_colors", "tide", "lanterns", "echo", "pond"),
            "groove" to listOf("dual_waves", "aurora", "freq_waves", "light_rain", "teardrops", "kaleidoscope", "oscilloscope", "note_colors", "dna", "tide", "echo"),
            "peak" to listOf("dual_waves", "beat_ripple", "freq_waves"),
            "build" to listOf("dual_waves", "freq_waves"),
            "drop" to listOf("beat_ripple", "dual_waves")), 64, 0.6f),
        PartyStyle("elegant", "Elegant", listOf("elegant", "golden", "royal"), mapOf(
            "calm" to listOf("cinematic", "color_wash", "twinkle", "teardrops", "lava", "embers", "lanterns", "horizon", "breath"),
            "groove" to listOf("cinematic", "dual_waves", "spectrum_sym", "light_rain", "heartbeat", "embers", "note_colors"),
            "peak" to listOf("cinematic", "fireplace_burst", "digital_flames", "starfield"),
            "build" to listOf("cinematic", "vertical_pulse"),
            "drop" to listOf("cinematic", "fireplace_burst")), 32, 0.75f),
        PartyStyle("retro", "Winamp", listOf("neon", "fire", "club"), mapOf(
            "calm" to listOf("oscilloscope", "winamp_fire", "vu_meter"),
            "groove" to listOf("winamp_bars", "oscilloscope", "winamp_fire", "spectrum", "vu_meter", "white_xmas", "rainbow_bars", "music_bars"),
            "peak" to listOf("milkdrop", "winamp_bars", "winamp_fire"),
            "build" to listOf("oscilloscope", "milkdrop"),
            "drop" to listOf("milkdrop", "winamp_bars")), 16, 1f),
        // relaxing with the music on: slow, soft pictures that only lean on the sound; nothing flashes, nothing jumps
        PartyStyle("relax", "Relax", listOf("chill", "ocean", "candy", "sunset", "aurora", "golden"), mapOf(
            "calm" to listOf("sun_aura", "breath", "tide", "lanterns", "echo", "pond", "horizon", "lava", "color_wash"),
            "groove" to listOf("tide", "lanterns", "echo", "pond", "horizon", "sun_aura", "breath", "dna", "note_colors", "aurora"),
            "peak" to listOf("echo", "pond", "tide", "aurora", "horizon"),
            "build" to listOf("echo", "tide", "breath"),
            "drop" to listOf("pond", "echo", "tide")), 96, 0.5f, soft = true),
        // a birthday: cake and candles, balloons, streamers, sparklers and a lot of confetti
        PartyStyle("bday", "La mulți ani", listOf("party", "candy", "rainbow"), mapOf(
            "calm" to listOf("bday_cake", "balloons", "streamers", "lanterns", "twinkle", "glow_orbs"),
            "groove" to listOf("retro_disc", "balloons", "bday_cake", "streamers", "sparklers", "disco_floor", "confetti", "bounce", "stadium_wave", "color_flip", "checker", "disco_ball", "tetris"),
            "peak" to listOf("confetti", "sparklers", "fireworks", "balloons", "color_wipe", "geysers", "disco_floor", "kick_columns", "particles"),
            "build" to listOf("streamers", "staircase", "snake", "buildup_drop", "balloons"),
            "drop" to listOf("confetti", "fireworks", "sparklers", "bday_cake")), 16, 1.05f),
        // everything glows: neon tubes, glow sticks, fluorescent paint under black light
        PartyStyle("glow", "Glow", listOf("glow", "neon", "club"), mapOf(
            "calm" to listOf("glow_orbs", "black_light", "neon_tubes", "lava", "plasma", "neon_skyline"),
            "groove" to listOf("retro_disc", "glow_sticks", "neon_tubes", "glow_orbs", "black_light", "neon_skyline", "snake", "zipper", "elevator", "center_eq", "lasers", "kaleidoscope", "jellyfish"),
            "peak" to listOf("glow_sticks", "neon_tubes", "black_light", "tracers", "lasers", "kick_columns", "color_flip", "confetti", "tunnel"),
            "build" to listOf("neon_tubes", "glow_sticks", "snake", "radar", "buildup_drop"),
            "drop" to listOf("black_light", "tracers", "kick_columns", "glow_sticks")), 16, 1.1f),
        // the eighties: a striped sun over a neon grid, pink, purple and cyan
        PartyStyle("synth", "Retro '80", listOf("synth", "disc", "club", "neon"), mapOf(
            "calm" to listOf("retro_disc", "synth_sun", "neon_skyline", "glow_orbs", "oscilloscope", "nebula"),
            "groove" to listOf("retro_disc", "synth_sun", "neon_skyline", "center_eq", "lasers", "elevator", "tracers", "checker", "oscilloscope", "neon_tubes", "eq_sym", "horizontal_pulse", "hourglass", "numbers"),
            "peak" to listOf("neon_skyline", "lasers", "tracers", "tunnel", "geometric", "color_flip", "kick_columns", "synth_sun"),
            "build" to listOf("synth_sun", "scanner", "radar", "buildup_drop", "elevator"),
            "drop" to listOf("tracers", "lasers", "fireplace_burst", "neon_tubes")), 16, 1.05f),
        // space: gas clouds, planets around the fireplace, exploding stars
        PartyStyle("galaxy", "Galaxie", listOf("cosmos", "aurora", "royal"), mapOf(
            "calm" to listOf("nebula", "orbits", "twinkle", "aurora", "starfield", "glow_orbs"),
            "groove" to listOf("orbits", "nebula", "supernova", "starfield", "meteor_shower", "comet_chase", "dna", "glow_orbs", "spiral", "beat_ripple", "radar"),
            "peak" to listOf("supernova", "starfield", "meteor_shower", "tunnel", "fireworks", "tracers", "orbits"),
            "build" to listOf("orbits", "spiral", "comet_chase", "radar", "buildup_drop"),
            "drop" to listOf("supernova", "fireplace_burst", "fireworks")), 32, 0.9f),
        // under water: jellyfish, bubbles, light falling through the waves
        PartyStyle("deep", "Ocean adânc", listOf("ocean", "chill", "aurora"), mapOf(
            "calm" to listOf("jellyfish", "caustics", "bubbles", "tide", "pond", "glow_orbs"),
            "groove" to listOf("jellyfish", "bubbles", "caustics", "tide", "dual_waves", "light_rain", "echo", "dna", "glow_orbs", "waterfall", "freq_waves"),
            "peak" to listOf("bubbles", "geysers", "jellyfish", "dual_waves", "beat_ripple", "particles", "caustics"),
            "build" to listOf("bubbles", "tide", "dual_waves", "jellyfish"),
            "drop" to listOf("geysers", "bubbles", "beat_ripple")), 32, 0.8f),
        // carols and Christmas songs: red, green and gold, all of it following the music
        PartyStyle("xmas", "Crăciun", listOf("xmas"), mapOf(
            "calm" to listOf("xmas_snow", "xmas_tree", "sleigh_bells", "twinkle", "white_xmas"),
            "groove" to listOf("xmas_garland", "xmas_tree", "candy_cane", "sleigh_bells", "xmas_snow", "white_xmas"),
            "peak" to listOf("candy_cane", "xmas_garland", "sleigh_bells", "confetti", "fireworks"),
            "build" to listOf("candy_cane", "xmas_garland", "staircase"),
            "drop" to listOf("confetti", "sleigh_bells", "fireworks")), 32, 0.9f),
        // a white Christmas: white analyser bars under the snow, icy colours, numbers running over the wall in white
        PartyStyle("whitexmas", "White X-mas", listOf("ice", "mono"), mapOf(
            "calm" to listOf("white_xmas", "twinkle", "light_rain", "white_xmas", "starfield"),
            "groove" to listOf("white_xmas", "numbers", "light_rain", "waterfall", "meteor_shower", "white_xmas", "comet_chase", "twinkle"),
            "peak" to listOf("white_xmas", "meteor_shower", "starfield", "numbers", "lightning", "white_xmas"),
            "build" to listOf("white_xmas", "numbers", "comet_chase"),
            "drop" to listOf("white_xmas", "meteor_shower", "starfield")), 32, 0.9f),
        // very sensitive to the music: every kick, snare and hi-hat is seen on the wall and on the heads; the pictures
        // themselves change rarely (64 beats), the music moves them all the time
        PartyStyle("pulse", "Pe muzică", listOf("club", "neon", "festival", "rainbow"), mapOf(
            "calm" to listOf("music_pulse", "spectrum_sym", "bass_pulse", "vu_meter", "rainbow_bars", "music_bars", "color_organ"),
            "groove" to listOf("stage_beams", "drum_kit", "bass_speakers", "music_pulse", "beat_blocks", "rainbow_bars", "music_bars", "color_organ", "spectrum_sym", "eq_sym", "kick_columns", "center_eq", "beat_ripple", "hourglass", "winamp_bars"),
            "peak" to listOf("stage_beams", "drum_kit", "club_flash", "music_pulse", "beat_blocks", "rainbow_bars", "color_organ", "kick_columns", "hourglass", "beat_ripple", "eq_sym"),
            "build" to listOf("music_pulse", "spectrum_sym", "center_eq", "rainbow_bars"),
            "drop" to listOf("beat_blocks", "music_pulse", "kick_columns")), 64, 1.1f, heads = "reactive"),
        // the Intelligent Music Show: the fourteen "screen" effects, chosen by the energy, the tempo and the balance of
        // bass and treble of the song, with long cross-fades and no flash
        PartyStyle("smart", "Intelligent Music Show", listOf("rainbow", "cosmos", "neon", "ocean", "festival"), mapOf(
            "calm" to listOf("aurora_curtains", "galaxy_spin", "music_wave", "double_helix", "ripple_effect", "rain_fx", "shooting_stars", "fire_ice", "heart_pulse"),
            "groove" to listOf("spectral_mirror", "circular_orbit", "cosmic_vortex", "ripple_effect", "music_wave", "double_helix", "disco_80s", "shooting_stars", "heart_pulse", "fire_ice", "galaxy_spin", "rain_fx"),
            "peak" to listOf("bass_explosion", "spectral_mirror", "cosmic_vortex", "disco_80s", "circular_orbit", "ripple_effect"),
            "build" to listOf("circular_orbit", "cosmic_vortex", "music_wave", "spectral_mirror", "double_helix"),
            "drop" to listOf("bass_explosion", "cosmic_vortex", "ripple_effect")), 32, 1f, smooth = true),
        // Intelligent DJ – Adaptive Music Show: the Signature effects first, a few "screen" ones for colour, chosen by
        // the dynamics of the song (sections, tempo, bass against treble); every look stays at least 12 s and the
        // cross-fades are long, so the show never turns restless and never flashes
        PartyStyle("adaptive", "Intelligent DJ – Adaptive Music Show", listOf("cosmos", "golden", "neon", "ocean", "aurora", "royal"), mapOf(
            "calm" to listOf("quantum_field", "liquid_gold", "interference", "magnetic_field", "sig_helix", "gravity_rings", "event_horizon", "aurora_curtains", "galaxy_spin"),
            "groove" to listOf("gravity_rings", "sig_helix", "interference", "magnetic_field", "mountain_echo", "event_horizon", "liquid_gold", "wormhole", "quantum_field", "spectral_mirror", "circular_orbit"),
            "peak" to listOf("black_hole", "wormhole", "mountain_echo", "gravity_rings", "event_horizon", "spectral_mirror", "cosmic_vortex"),
            "build" to listOf("black_hole", "wormhole", "event_horizon", "sig_helix", "interference"),
            "drop" to listOf("black_hole", "wormhole", "gravity_rings")), 64, 1f, smooth = true, minHoldS = 12f),
        // Concert: the stage projectors on the wall lead, with the other concert looks around them
        PartyStyle("concert", "Concert", listOf("club", "festival", "neon", "techno"), mapOf(
            "calm" to listOf("stage_beams", "spectral_mirror", "circular_orbit", "music_wave"),
            "groove" to listOf("laser_show", "stage_beams", "blinders", "drum_kit", "club_flash", "stage_beams", "spectral_mirror", "lasers", "circular_orbit", "gravity_rings", "mountain_echo"),
            "peak" to listOf("laser_show", "stage_beams", "blinders", "club_flash", "stage_beams", "bass_explosion", "lasers", "spectral_mirror", "mountain_echo"),
            "build" to listOf("stage_beams", "circular_orbit", "black_hole"),
            "drop" to listOf("laser_show", "stage_beams", "club_flash", "bass_explosion")), 32, 1f, heads = "sync"),
        // a white night on a big dance floor: everything in white and ice blue, the wall and the heads moving on the beat,
        // long climbs and one white burst at the drop
        PartyStyle("white", "Noapte albă", listOf("white", "white", "ice"), mapOf(
            "calm" to listOf("side_pump", "music_wave", "spectral_mirror", "aurora_curtains"),
            "groove" to listOf("beat_sweep", "side_pump", "stage_beams", "build_drop", "club_flash", "spectral_mirror", "bass_speakers"),
            "peak" to listOf("build_drop", "beat_sweep", "stage_beams", "club_flash", "bass_explosion", "lasers"),
            "build" to listOf("build_drop", "beat_sweep", "stage_beams"),
            "drop" to listOf("build_drop", "club_flash", "bass_explosion")), 32, 1f, heads = "sync"),
        // Laser: beams and nothing else, with colours that change several times a beat
        PartyStyle("laser", "Laser", listOf("rainbow", "neon", "glow"), mapOf(
            "calm" to listOf("laser_show", "scanner", "radar"),
            "groove" to listOf("laser_show", "lasers", "laser_show", "tracers", "laser_show", "stage_beams"),
            "peak" to listOf("laser_show", "tracers", "laser_show", "lasers"),
            "build" to listOf("laser_show", "scanner"),
            "drop" to listOf("laser_show")), 32, 1.1f, heads = "sync"),
    )
    fun style(id: String) = STYLES.firstOrNull { it.id == id } ?: STYLES[0]
    /** The styles the "auto" walk goes through when there is no music; the ones for an occasion are only picked by hand. */
    val ROTATION: List<PartyStyle> = STYLES.filter { it.id != "xmas" && it.id != "whitexmas" && it.id != "bday" }
}

/** Automatic show director: picks the LED effect and palette from the dynamics of the music. */
class PartyDirector(seed: Int = 5) {
    private val rng = Random(seed)
    var effect = ""; private set
    var palette = ""; private set
    var section = "intro"; private set
    var style = Party.STYLES[0]; private set
    var standby = false; private set
    private var pending = "intro"; private var pendingT = 0f
    private var beatsIn = 0; private var timeIn = 0f; private var styleBeats = 0; private var dropHold = 0
    private val history = ArrayDeque<String>()
    private var sumBpm = 0f; private var sumE = 0f; private var sumBass = 0f; private var sumHigh = 0f; private var nStat = 0; private var statT = 0f

    /** Atmosphere controls: how often the picture changes (1 = as the style says) and how many looks are kept from coming back. */
    var tempo = 1f; var memory = 4

    fun reset() { effect = ""; palette = ""; section = "intro"; standby = false; beatsIn = 0; timeIn = 0f; history.clear() }

    private fun classify(f: AudioFeatures): String {
        val rel = f.energy / maxOf(0.05f, f.energyLong)
        return when {
            f.buildup > 0.6f && f.energy > 0.12f -> "build"
            f.breakdown || f.energy < 0.22f || rel < 0.55f -> "calm"
            f.energy > 0.55f || (rel > 1.25f && f.energy > 0.4f) -> "peak"
            else -> "groove"
        }
    }

    private fun chooseStyle(): PartyStyle {
        if (nStat < 12) return Party.style("club")
        val bpm = sumBpm / nStat; val e = sumE / nStat; val bass = sumBass / nStat; val high = sumHigh / nStat
        val id = when {
            e < 0.2f -> "chill"
            bpm < 98f -> if (e < 0.45f) "chill" else "elegant"
            bpm >= 132f -> if (high > 0.55f && bass < 0.6f) "festival" else "techno"
            bpm >= 118f -> "club"
            else -> "festival"
        }
        return Party.style(id)
    }

    /** Returns true when the effect changed this frame; [flash] is set for drops. */
    fun update(f: AudioFeatures, beat: Boolean, drop: Boolean, dt: Float, styleId: String): Boolean {
        timeIn += dt
        if (beat) { beatsIn++; styleBeats++; if (dropHold > 0) dropHold-- }
        statT += dt
        if (statT > 0.25f && !f.silent) {
            statT = 0f
            if (nStat > 60) { sumBpm *= 0.98f; sumE *= 0.98f; sumBass *= 0.98f; sumHigh *= 0.98f; nStat = (nStat * 0.98f).toInt() }
            sumBpm += if (f.bpm > 0) f.bpm else 120f; sumE += f.energy; sumBass += f.bass; sumHigh += f.high; nStat++
        }
        if (styleId == "auto") { if (effect.isEmpty() || styleBeats >= 64) { styleBeats = 0; style = chooseStyle() } } else style = Party.style(styleId)

        if (f.silent && f.silenceS > 4f) {
            if (!standby) { standby = true; section = "standby"; effect = "relax"; palette = "auto"; return true }
            return false
        }
        if (standby) { standby = false; effect = "" }

        var sec = classify(f)
        if (sec != pending) { pending = sec; pendingT = 0f } else pendingT += dt
        val phrase = max(8, ((style.phraseBeats / tempo) / 4f).toInt() * 4)
        var pool: List<String>? = null
        when {
            drop && timeIn >= style.minHoldS * 0.5f -> { sec = "drop"; pool = style.pools["drop"]; dropHold = 16 }
            effect.isEmpty() -> pool = style.pools[sec] ?: style.pools["groove"]
            pendingT > max(1.5f, style.minHoldS * 0.25f) && pending != section && dropHold <= 0 && (beatsIn >= 8 || timeIn > 6f) && timeIn >= style.minHoldS -> { sec = pending; pool = style.pools[sec] }
            (beatsIn >= phrase && beat && f.beatCount % 4 == 0) || (f.bpm <= 0f && timeIn > phrase * 0.5f) ->
                pool = style.pools[if (dropHold > 0) "peak" else section] ?: style.pools["groove"]
        }
        if (pool == null || pool.isEmpty()) return false
        section = sec
        var choices = pool.filter { it !in history }.ifEmpty { pool }
        // the intelligent show also listens to what the music is made of: heavy bass calls for bursts and rings,
        // bright treble for stars, rain and waves
        if (style.id == "smart" || style.id == "adaptive") {
            val bassy = f.bass > f.high * 1.3f; val bright = f.high > f.bass * 1.1f
            choices = choices.filter { (bassy && it in Party.SMART_BASS) || (bright && it in Party.SMART_BRIGHT) }.ifEmpty { choices }
        }
        var next = choices[rng.nextInt(choices.size)]
        if (next == effect && pool.size > 1) next = pool.filter { it != effect }.let { it[rng.nextInt(it.size)] }
        effect = next
        history.addLast(next); while (history.size > memory) history.removeFirst()
        beatsIn = 0; timeIn = 0f
        if (palette.isEmpty() || palette == "auto" || rng.nextFloat() < 0.6f || sec == "drop") palette = style.palettes[rng.nextInt(style.palettes.size)]
        return true
    }
}

/** One rendered frame of the whole installation. */
class EngineFrame(
    val preview: Frame, val heads: List<HeadState>, val universes: Array<ByteArray>,
    val dmx: ByteArray,                 // the DMX universe the show generated (always, also in simulation: the monitor shows it)
    val dmxOut: ByteArray?,             // what goes to the Art-Net node: null while it is switched off, simulated fixtures left out
    val effectName: String, val section: String, val styleName: String, val program: MhProgram, val powerW: Float,
    val standby: Boolean, val safetyLimited: Boolean,
    val audio: AudioFeatures = AudioFeatures(),      // the features that drove this frame (microphone or inner tempo)
    val moment: MusicMoment = MusicMoment(),         // where the song is
    val choreo: Choreo = Choreo.NONE,                // the figure wall and heads dance now
    val stage: String = "",                          // chapter of an intelligent mode
    val effectId: String = "", val paletteId: String = "",
    val quick: QuickFx? = null,                      // the quick effect playing now
    val play: PlayInfo? = null,                      // the message or the game on the wall
    val storm: Boolean = false,                      // the fast flashes of Levels are on: the heads need every frame DMX can carry
)

/**
 * The single show engine: one audio analysis drives both the LED wall and the moving heads.
 * Pure Kotlin (no Android classes) so it runs identically in unit tests and in the simulator.
 */
class ShowEngine(cfg: AppConfig, seed: Int = 17) {
    var cfg: AppConfig = cfg; private set
    var geometry = Geometry(cfg.rows); private set
    var mapper = Mapper(cfg); private set
    private val director = PartyDirector(seed - 12)
    var mh = MovingHeadShow(cfg.fixtures.size); private set
    private var tiltWas = FloatArray(0)             // where the tilt of each head was told to go in the frame before, for Super Sync 2.0
    private var eyeT = FloatArray(0)                // per head: still dark after it has passed the height of the eyes
    private var headRest = 0f; private var driveK = 0f; private var dusk = 0f
    private var pumpEnv = 0f; private var pumpK = 0f; private var pumpWait = 0f
    private var levels = LevelsShow(Geometry(cfg.rows))
    var sync = SyncShow(Geometry(cfg.rows))
    /** Super Sync 2.0: the lighting director (see [SuperSync2]). */
    var stage2 = SuperSync2(Geometry(cfg.rows), cfg.fixtures.size, seed + 6L); private set
    private val seed2 = seed + 6L
    @Volatile var taste = Taste()
    /** The test for [AppConfig.headsOffsetMs]: wall and heads flash together, white, again and again. */
    @Volatile var twin = false
    /** The flashes of [twin] (and of [marking]) follow a clock from outside – the clicks of the phone; null = their own. */
    @Volatile var blink: Boolean? = null
    /** The mark at the beginning of a recorded session: dark, and white as long as [blink] says so; the heads stay where they are. */
    @Volatile var marking = false
    private var twinT = 0f
    /** The heads stand still and shine on the ceiling, so that a colour or a pattern can be looked at and chosen. */
    @Volatile var pose = false
    private var poseT = 0f; private var poseOut = 9f
    /** Where a learned song is now, set before every [step]; null = the show listens as always. */
    var song: SongCue? = null
    /** Where Super Sync 2.0 is in a song that it remembers by itself, set before every [step]. */
    var score: ScoreCue? = null
    private var hush = 1f; private var rise = 1f; private var wasDark = false
    private var songPal: Palette? = null; private var snow = 0f; private var snowT = 0f; private var hue = 0f; private var hueTo = 0f; private var turned: Palette? = null; private var turnedOf: Palette? = null; private var turnedBy = 0f          // the colours of a learned song, and the white of its drop
    private var clubT = 0f                         // the heads stay in the club figures at least this long
    private var mapOf: AppConfig? = null; private var spots: List<Map<RoomPlace, SavedPos>> = emptyList(); private var mapped = false
    /** The map of the room for every head, worked out once for every configuration. */
    private fun rooms(): List<Map<RoomPlace, SavedPos>> {
        if (mapOf !== cfg) { mapOf = cfg; mapped = roomReady(cfg); spots = cfg.fixtures.map { f -> val prof = cfg.profile(f.profileId)
            RoomPlace.entries.mapNotNull { p -> f.spot(p)?.let { p to (if (cfg.guardDance && prof != null) forTheShow(f, prof, it, !deep(f, prof)) else it) } }.toMap() } }
        return spots
    }
    /** Does this head light the floor in front of the dancers' feet? */
    private fun deep(fx: FixtureCfg, p: FixtureProfile) = fx.tiltSpanDeg > EYES_TO && (fx.tiltMeasured || p.simulated)
    val stageWall = StageWall(geometry)            // the panels' half of the heads' stage show
    private val wallLight = WallLight()            // what the wall shows, for the colours of the heads
    private var ctx = Ctx(geometry)
    /**
     * The pictures on the wall, oldest first.  While one gives way to the next both keep playing, and a change that comes
     * in the middle of another one simply starts a third layer: nothing is frozen and nothing is cut.
     */
    private class Layer(val fx: Effect, val transition: Transition, val time: Float, var wait: Float, val flipX: Boolean = false, val flipY: Boolean = false, val fit: Float = 1f) { var k = 0f; /** Its own time so far, as far as it was made of beats. */ var own = 0f }
    private var turnedPic = Frame(cfg.rows)
    /** The same picture mirrored or upside down, for a layer that wants it so. */
    private fun posed(f: Frame, l: Layer): Frame {
        if (!l.flipX && !l.flipY) return f
        for (col in 0 until NUM_PROFILES) { val c = if (l.flipX) geometry.mirror[col] else col; for (r in 0 until f.rows) { val a = turnedPic.idx(col, r); val b = f.idx(c, if (l.flipY) f.rows - 1 - r else r); for (ch in 0..2) turnedPic.d[a + ch] = f.d[b + ch] } }
        return turnedPic
    }
    private val layers = ArrayList<Layer>()
    private var curId = ""
    private var speedS = 1f; private var tied = false
    private var flashT = 0f
    private var chaletSwell = 0f
    private var chaletW = 0f
    private var still = 0f                // 0 = the show runs, 1 = silence: everything holds still
    private var pal: Palette = Palette.ALL[0]
    private var palFrom: Palette = pal
    private var palTo: Palette = pal
    private var palK = 1f
    private var palId = ""
    private var lastBeat = 0; private var lastKick = 0; private var lastDrop = 0; private var onInner = false
    private var mix = Frame(cfg.rows)
    private var prevOut = Frame(cfg.rows)
    private var lastState: ShowState? = null; private var touched = -1f
    private var lumSlow = 0f; private var lumPrev = 0f; private var limitT = 0f
    private val flashes = ArrayDeque<Float>()
    private var clock = 0f
    private var loungeT = 0f; private var loungeIdx = 0
    private var level = 0f
    private var newYear = false; private var newYearCheck = 1f
    var test: TestPattern? = null

    private val virtual = VirtualAudio()
    private val analyst = MusicAnalyst()
    private val shaper = ReactiveShaper()
    val ai = AiDirector(seed)
    val player = ShowPlayer()
    /** Shows made in the Show Builder; replaced from the controller without touching the running light. */
    @Volatile var shows: List<UserShow> = cfg.userShows
    private var fx = QuickFxPlayer(geometry)
    @Volatile private var fxAsked: QuickFx? = null
    fun trigger(q: QuickFx) { fxAsked = q }
    private var wall = WallPlayer(geometry)
    @Volatile private var playAsked: WallPlay? = null; @Volatile private var playStop = false
    /** A message or a game takes the wall; null = enough. */
    fun play(p: WallPlay?) { if (p == null) { playAsked = null; playStop = true } else { playStop = false; playAsked = p } }
    /** 0..1: how loud the room is, for the game that needs it. */
    @Volatile var shout = 0f
    private var lastHeard = AudioFeatures(); private var thaw = 0f; private var coastPh = 0f; private var coastN = 0

    // when something is started by hand over something else, the wall is led from what was there to what comes
    private var raw = FloatArray(mix.d.size)
    private var ghost = Frame(cfg.rows); private var ghostK = 0f; private var ghostS = 0.3f
    private fun lead(seconds: Float) { ghost.copyFrom(prevOut); ghostK = 1f; ghostS = seconds }

    /** The player needs a moment to start again after the statues: until its sound is back, the song goes on by itself on the same beat. */
    private fun coast(l: AudioFeatures, dt: Float): AudioFeatures {
        coastPh += dt * (if (l.bpm in 50f..200f) l.bpm else 110f) / 60f; while (coastPh >= 1f) { coastPh -= 1f; coastN++ }
        val hit = kotlin.math.exp(-coastPh * 5f)
        return AudioFeatures(t = l.t, level = l.level, bass = l.bass * (0.6f + 0.4f * hit), sub = l.sub * hit, mid = l.mid, high = l.high, bands = l.bands, peaks = l.peaks, waveform = l.waveform, onset = hit * 0.5f, bpm = l.bpm, bpmConfidence = l.bpmConfidence, regular = l.regular,
            beatPhase = coastPh, beatCount = l.beatCount + coastN, kickCount = l.kickCount + coastN, dropCount = l.dropCount, energy = l.energy, energyLong = l.energyLong, silent = false, rmsDb = l.rmsDb, gateDb = l.gateDb, loudDb = l.loudDb, fullDb = l.fullDb, meter = l.meter, beats = l.beats + coastN, snareCount = l.snareCount, hatCount = l.hatCount, note = l.note, noteHeight = l.noteHeight, noteSure = l.noteSure, chord = l.chord, chordN = l.chordN, groove = l.groove, grooveDense = l.grooveDense, grooveForce = l.grooveForce, quick = l.quick, blows = l.blows, blowHard = l.blowHard, blowAt = l.blowAt, blowWhat = l.blowWhat, x = l.x)
    }
    /** 0..1 from the sleep timer: wall and heads go down together. */
    @Volatile var dim = 1f
    private var intro = 1f
    /** 0 = the room is dark, 1 = daylight; it changes within a second. */
    private var dayK = 0f; private val daylight = Daylight(cfg.rows); private var dayBeam = Array(0) { FlashGuard() }
    /** After a lost connection the light does not jump back: quick effects are forgotten and it rises softly. */
    fun softStart() { intro = 0f; fx.cancel(); wall.cancel(); holdK = 0f }
    private var dance = Choreographer(cfg.fixtures.size)
    private var palTime = 1.2f
    private var held = Frame(cfg.rows); private var holdK = 0f; private var dipK = 0f; private var symK = 1f; private var figureK = 1f
    private var soft = Frame(cfg.rows)
    private var wallAvg = 0.2f; private var even = 1f
    private var accent: Effect? = null; private var accentId = ""; private var accentK = 0f

    /** The Lounge scene: the chosen preset, or a slow rotation through the calm ones. */
    private fun loungeScene(dt: Float, st: ShowState): ScenePreset {
        Scenes.byId(st.loungeScene)?.let { loungeT = 0f; return it }
        loungeT += dt
        if (loungeT > 120f) { loungeT = 0f; loungeIdx++ }
        val rot = Scenes.rotation
        return rot[loungeIdx % rot.size]
    }

    fun applyConfig(c: AppConfig) {
        val same = c.rows == cfg.rows
        cfg = c
        if (same) {                      // a limit, an address, a head: the picture on the wall goes on
            mapper = Mapper(c); shows = c.userShows
            if (mh.heads.size != c.fixtures.size) { mh = MovingHeadShow(c.fixtures.size); dance = Choreographer(c.fixtures.size); stage2 = SuperSync2(geometry, c.fixtures.size, seed2) }
            return
        }
        geometry = Geometry(c.rows); levels = LevelsShow(geometry); sync = SyncShow(geometry); stage2 = SuperSync2(geometry, c.fixtures.size, seed2)
        mapper = Mapper(c)
        ctx = Ctx(geometry)
        layers.clear(); curId = ""
        mix = Frame(c.rows); prevOut = Frame(c.rows); raw = FloatArray(mix.d.size); ghost = Frame(c.rows); ghostK = 0f; held = Frame(c.rows); soft = Frame(c.rows); turnedPic = Frame(c.rows)
        fx = QuickFxPlayer(geometry); wall = WallPlayer(geometry); shows = c.userShows
        holdK = 0f; accent = null; accentId = ""; accentK = 0f
        if (mh.heads.size != c.fixtures.size) { mh = MovingHeadShow(c.fixtures.size); dance = Choreographer(c.fixtures.size) }
    }

    fun headStates(): List<HeadState> = mh.heads

    private companion object {
        const val FLASH_S = 0.6f
        const val SEAM_S = 0.6f
        /** Styles that are their colours. */
        val SEASONS = setOf("xmas", "whitexmas", "white", "synth", "galaxy")
        /** Pictures that are nothing but bars on black, on purpose. */
        val BARS = setOf("music_bars", "rainbow_bars", "color_organ", "vu_meter")
    }

    private var ledWas = false; private var seamOf = FloatArray(0); private var shownOf = FloatArray(0); private var seamK = 0f
    private fun bleach() { if (snow > 0f) for (i in 0 until mix.d.size / 3) { val o = i * 3; val v = max(mix.d[o], max(mix.d[o + 1], mix.d[o + 2])); for (ch in 0..2) mix.d[o + ch] += (v - mix.d[o + ch]) * snow } }
    private var glowT = 0f; private val glowA = FloatArray(3); private val glowB = FloatArray(3)
    /** The light behind the picture: with the beat in the full passages, climbing with the tension before a drop, breathing in the quiet ones. */
    private fun glow(k: Float, m: MusicMoment, a: AudioFeatures, dt: Float) {
        glowT += dt
        // two full, clean colours of the palette (its strongest one and the one farthest from it): dim greys and browns look dirty
        var ia = 0f; var best = -1f
        for (i in 0 until 12) { val c = pal.rgb(i / 12f); val q = satOf(c) * maxOf(c[0], c[1], c[2]); if (q > best) { best = q; ia = i / 12f } }
        val ca = pal.rgb(ia).copyOf(); var ib = ia; best = 0.05f
        for (i in 0 until 12) { val c = pal.rgb(i / 12f); val h = kotlin.math.abs(hueOf(c) - hueOf(ca)).let { min(it, 1f - it) } * satOf(c) * maxOf(c[0], c[1], c[2]); if (h > best) { best = h; ib = i / 12f } }
        val cb = pal.rgb(ib).copyOf(); val ma = max(0.05f, maxOf(ca[0], ca[1], ca[2])); val mb = max(0.05f, maxOf(cb[0], cb[1], cb[2]))
        val quick = min(1f, dt * (if (glowA[0] + glowA[1] + glowA[2] == 0f) 1000f else 1.2f))
        for (ch in 0..2) { glowA[ch] += (ca[ch] / ma - glowA[ch]) * quick; glowB[ch] += (cb[ch] / mb - glowB[ch]) * quick }
        val beat = 0.74f + 0.26f * kotlin.math.exp(-a.beatPhase.coerceIn(0f, 1f) * 3f)
        climbK += ((if (m.part == SongPart.BUILD) 1f else 0f) - climbK) * min(1f, dt * 2f)
        pulseK += ((if (m.part == SongPart.CHORUS || m.part == SongPart.DROP || m.part == SongPart.VERSE) 1f else 0f) - pulseK) * min(1f, dt * 2f)
        climbH += (0.15f + 1.1f * m.tension - climbH) * min(1f, dt * 1.5f)
        for (col in 0 until NUM_PROFILES) {
            val wave = 0.86f + 0.14f * kotlin.math.sin(glowT * 0.7f + geometry.dist[col] * 3.4f)
            for (r in 0 until mix.rows) {
                val y = geometry.y[r]; val w = 0.5f + 0.5f * kotlin.math.sin(glowT * 0.23f + geometry.dist[col] * 1.6f + y * 1.4f)
                val up = 1f - climbK * 0.75f * smoothstep(climbH - 0.15f, climbH + 0.15f, y)
                val v = 1.25f * k * wave * (1f + (beat - 1f) * pulseK) * up; val o = mix.idx(col, r)
                for (ch in 0..2) mix.d[o + ch] = 1f - (1f - mix.d[o + ch].coerceIn(0f, 1f)) * (1f - ((glowA[ch] + (glowB[ch] - glowA[ch]) * w) * v).coerceIn(0f, 0.6f))
            }
        }
    }
    private var outAvg = 0.2f; private var glowK = 0f; private var climbK = 0f; private var pulseK = 0f; private var climbH = 0f

    /** How far a pixel is through the cross-fade: the new picture may open from the fireplace, close from the ends, rise or seep in. */
    private fun through(transition: Transition, col: Int, r: Int, k: Float): Float {
        val at = when (transition) {
            Transition.FADE -> return k
            Transition.CENTER_OUT -> geometry.dist[col]
            Transition.EDGES_IN -> 1f - geometry.dist[col]
            Transition.RISE -> geometry.y[r]
            Transition.DISSOLVE -> smoothstep(0.2f, 0.8f, noise3(geometry.x[col] * 5f, geometry.y[r] * 3f, 7.7f))
        }
        val w = 0.45f
        return smoothstep(0f, w, k * (1f + w) - at)
    }

    /** Fewer details for a calmer wall: slower changes of every pixel and less contrast between neighbouring profiles. */
    private fun simplify(k: Float, dt: Float) {
        val rate = min(1f, dt * (3f + 30f * (1f - k)))
        for (i in mix.d.indices) { soft.d[i] += (mix.d[i] - soft.d[i]) * rate }
        val n = mix.rows * 3
        for (col in 0 until NUM_PROFILES) {
            val a = if (col % 6 == 0) col else col - 1; val b = if (col % 6 == 5) col else col + 1
            for (i in 0 until n) { val o = soft.d[col * n + i]; val near = (soft.d[a * n + i] + 2f * o + soft.d[b * n + i]) * 0.25f; mix.d[col * n + i] += (o + (near - o) * k - mix.d[col * n + i]) * min(1f, k * 1.6f) }
        }
    }

    /**
     * Plays the pictures on the wall into [mix].  They are blended as light and not as numbers: the wall shows the square
     * of a level (the gamma curve), so a plain average of two levels would let the light sag in the middle of every change.
     */
    private fun play(dt: Float, beat: Boolean, kick: Boolean, drop: Boolean) {
        for ((n, l) in layers.withIndex()) {
            if (tied) ctx.speed = l.fit * stage2.flow / max(1e-4f, dt)
            if (n > 0 && l.wait > 0f) {                  // unseen: a few steps ahead, without counting a beat twice
                l.wait -= dt; if (tied) ctx.speed = l.fit * stage2.gear
                val was = ctx.dt; ctx.dt = 1f / 30f; ctx.beat = false; ctx.kick = false; ctx.drop = false
                repeat(3) { l.fx.frame(ctx); l.own += ctx.dt * ctx.speed }
                // it comes in where it would be if it had run since the song began: on the beat
                if (tied && l.wait <= 0f) { val bar = 4f * EffectCycles.BEAT_S * stage2.gear * l.fit; var rest = ((stage2.aligned * l.fit - l.own) % bar + bar) % bar; while (rest > 1e-3f) { val s = min(rest, ctx.dt * ctx.speed); ctx.dt = s / ctx.speed; l.fx.frame(ctx); ctx.dt = 1f / 30f; rest -= s }; }
                if (tied) ctx.speed = l.fit * stage2.flow / max(1e-4f, dt)
                ctx.dt = was; ctx.beat = beat; ctx.kick = kick; ctx.drop = drop
            } else if (n > 0) l.k = min(1f, l.k + dt / l.time)
            val f = posed(l.fx.frame(ctx), l)
            if (n == 0) { for (i in mix.d.indices) mix.d[i] = f.d[i]; continue }
            val k = l.k * l.k * (3f - 2f * l.k)
            if (k <= 0f) continue
            if (k >= 1f) { mix.copyFrom(f); continue }
            for (col in 0 until NUM_PROFILES) for (r in 0 until mix.rows) {
                val q = through(l.transition, col, r, k); val o = mix.idx(col, r)
                if (q > 0f) for (ch in 0..2) { val a = mix.d[o + ch].coerceIn(0f, 1f); val b = f.d[o + ch].coerceIn(0f, 1f); mix.d[o + ch] = sqrt(a * a + (b * b - a * a) * q) }
            }
        }
        val full = layers.indexOfLast { it.k >= 1f }
        repeat(full.coerceAtLeast(0)) { layers.removeAt(0) }
    }

    private var askedLast: ShowState? = null; private var playedNow = ShowState(); private var elegant = false; private var pickedTwo: LightPalette? = null
    fun step(dt: Float, sound: AudioFeatures, asked: ShowState): EngineFrame {
        clock += dt
        twinT = if (twin) twinT + dt else 0f
        if (pose) { poseT += dt; poseOut = 0f } else { poseT = 0f; poseOut += dt }
        if (asked !== askedLast) { askedLast = asked; playedNow = asked.played(); elegant = asked.elegant; pickedTwo = if (elegant && asked.partyPalette != "auto") Palette.byId(asked.partyPalette).let { p -> LightPalette(p.id, p.name, rgbInt(p.rgb(0.05f)), rgbInt(p.rgb(0.5f)), rgbInt(p.rgb(0.8f)), 0f, 0, 100) } else null }
        val st = if (!twin) playedNow else twinState
        // the statues: the music is paused for a few seconds, which is not the end of the song; the show waits where it was
        if (wall.holding) { thaw = 2.5f; coastPh = lastHeard.beatPhase; coastN = 0 } else thaw -= dt
        val audio = if (wall.holding) lastHeard else if (thaw > 0f && sound.silent && !lastHeard.silent) coast(lastHeard, dt) else sound.also { lastHeard = it }
        // scenes and "no music" shows run on the inner tempo; only Party / DJ with music use the microphone
        val scene = if (st.mode == Mode.LOUNGE) loungeScene(dt, st) else null
        val mood = if (st.mode == Mode.PARTY) Moods.byId(st.partyStyle) else null
        val show = if (st.mode == Mode.PARTY && st.partyStyle.startsWith(UserShow.PREFIX)) shows.firstOrNull { UserShow.PREFIX + it.name == st.partyStyle } else null
        val heard = when {
            show != null -> if (!st.noMusic && !audio.silent) audio else virtual.step(dt, st.virtualBpm.coerceIn(50f, 180f), false)       // a show made by hand runs on without music too
            mood?.alwaysOn == true -> if (!st.noMusic && !audio.silent) audio else virtual.step(dt, mood.quietBpm, true)
            // a scene follows the room's music while there is music, and its own calm tempo in silence
            scene != null -> if (!st.noMusic && !audio.silent) audio.also { virtual.step(dt, scene.bpm, scene.calm) } else virtual.step(dt, scene.bpm, scene.calm)
            (st.mode == Mode.PARTY || st.mode == Mode.DJ) && st.noMusic -> virtual.step(dt, st.virtualBpm.coerceIn(50f, 180f), false)
            else -> audio
        }
        val a = shaper.shape(heard, (st.reactivity * (mood?.reactivity ?: 1f)).coerceIn(0f, 1f), dt)
        // the music and the inner tempo count their beats separately: going from one to the other is not a beat, nor a drop
        val inner = heard !== audio; if (inner != onInner) { onInner = inner; lastBeat = a.beatCount; lastKick = a.kickCount; lastDrop = a.dropCount }
        val beat = a.beatCount != lastBeat; val kick = a.kickCount != lastKick
        // in a song that is known by heart its map says where the drops are
        val second = st.duo == Duos.SYNC2 && st.mode == Mode.DJ
        val map = (song ?: score?.map?.takeIf { second })?.takeIf { !inner && (st.mode == Mode.PARTY || st.mode == Mode.DJ) }
        val drop = if (map != null && (map.song.drops.isNotEmpty() || map.part != null)) map.dropNow else a.dropCount != lastDrop
        lastBeat = a.beatCount; lastKick = a.kickCount; lastDrop = a.dropCount
        val strobeOk = st.strobe && cfg.safety.strobeAllowed
        val moment = analyst.update(heard, drop, dt).let { m -> if (map?.part == null) m else {
            val near = map.toDrop >= 0f && map.toDrop < 32f * 60f / a.bpm.coerceIn(48f, 200f); val beats = map.toDrop * a.bpm.coerceIn(48f, 200f) / 60f
            MusicMoment(map.part, m.beatsInPart, m.energy, m.trend, if (near) max(m.tension, 1f - 0.6f * beats / 32f) else if (map.part == SongPart.DROP) 0f else m.tension, if (near && beats <= 16f) beats else -1f, m.minutes, map.changed || map.dropNow, false) } }
        stage2.taste = taste
        stage2.day = dayK; stage2.step(dt, second && still < 0.5f && wall.now == null && fx.now == null && !newYear, heard, moment, drop, map, st.sync2, strobeOk, st.syncMax && !cfg.guestMode, score?.takeIf { !inner }, elegant && !twin, st.intensity, pickedTwo)
        if (show == null && player.index >= 0) player.reset()
        val led = mood != null || show != null            // directed: by the AI Director or by the steps of a show
        val cue = if (show != null) player.cue else ai.cue
        val mute = mood != null && !mood.alwaysOn && a.silent && a.silenceS > 2.5f      // nothing to direct

        // ---- what to show on the LED wall
        var effId: String; var palName: String; var speed = st.speed; var section = ""; var styleName = ""
        var bright = st.brightness; var changed = false; var dropFlash = false
        when (st.mode) {
            Mode.CHALET -> {
                effId = "warm_white"; palName = "auto"; director.reset()
                // warm light that breathes gently with the music; steady in silence
                val heard = !st.noMusic && !a.silent
                val e = if (heard) (0.6f * a.level + 0.4f * a.bass).coerceIn(0f, 1f) else 0f
                chaletSwell += (e - chaletSwell) * min(1f, dt * (if (e > chaletSwell) 6f else 1.5f))
                chaletW += ((if (heard) 1f else 0f) - chaletW) * min(1f, dt)
                bright = st.brightness * (1f - 0.2f * chaletW + 0.35f * chaletSwell)
            }
            Mode.LOUNGE -> {
                director.reset()
                val sc = scene!!
                effId = sc.effect; palName = sc.palette
                speed = st.speed * sc.speed * (if (sc.calm) 0.8f else 1f); bright = st.brightness * (if (sc.calm) 0.8f else 1f)
                if (sc.slow) {          // it swells with the voice and the bass, softly, and stands still in silence
                    val on = !st.noMusic && !a.silent; val e = if (on) (0.6f * a.level + 0.4f * a.bass).coerceIn(0f, 1f) else 0f
                    chaletSwell += (e - chaletSwell) * min(1f, dt * (if (e > chaletSwell) 2.2f else 0.9f)); chaletW += ((if (on) 1f else 0f) - chaletW) * min(1f, dt)
                    bright = st.brightness * (0.9f - 0.14f * chaletW + 0.3f * chaletSwell).coerceAtMost(1f)
                }
            }
            Mode.PARTY -> {
                // without music the "auto" style walks through all styles, one every 128 beats
                if (show != null) {
                    director.reset(); player.update(show, dt)
                    effId = cue.effect; styleName = show.name; speed = st.speed * cue.speed; bright = st.brightness * cue.level
                    section = if (cue.choreo.energy > 0.55f) "peak" else "groove"
                    palName = if (st.partyPalette != "auto") st.partyPalette else cue.palette
                    if (cue.restart) dance.restart(cue.choreo, a)
                } else if (mood != null) {
                    director.reset()
                    if (!mute) changed = ai.update(mood, heard, moment, drop, dt, DirectorTuning(st.diversity, st.transitions, st.complexity, st.smartPalette))
                    effId = cue.effect.ifEmpty { "relax" }; styleName = mood.name; speed = st.speed * cue.speed
                    section = if (mute) "standby" else when (moment.part) { SongPart.CHORUS -> "peak"; SongPart.DROP -> "drop"; SongPart.BUILD -> "build"; SongPart.VERSE -> "groove"; else -> "calm" }
                    // the pictures of the mountains keep their own colours, and the heads take them over
                    palName = if (st.partyPalette != "auto") st.partyPalette else if (Effects.info(effId).category in Effects.QUIET) "auto" else cue.palette.ifEmpty { "auto" }
                    bright = st.brightness * cue.level.pow(0.6f)
                    dropFlash = cue.release && mood.drops
                    if (cue.restart) dance.restart(cue.choreo, a)
                } else {
                director.tempo = 0.5f + st.transitions; director.memory = 2 + (st.diversity * 5f).toInt()
                val styleId = if (st.noMusic && st.partyStyle == "auto") Party.ROTATION[(a.beatCount / 128) % Party.ROTATION.size].id else st.partyStyle
                changed = director.update(a, beat, drop, dt, styleId)
                effId = director.effect.ifEmpty { "color_wash" }; palName = director.palette.ifEmpty { "auto" }
                section = director.section; styleName = director.style.name; speed = st.speed * director.style.speed
                dropFlash = changed && section == "drop" && !director.style.soft && !director.style.smooth
                if (st.partyPalette != "auto") palName = st.partyPalette
                }
            }
            Mode.DJ -> { director.reset(); effId = if (second) stage2.base.effectId else if (st.duo == Duos.SYNC) sync.texture else st.djEffect; palName = if (second) (if (st.djPalette == "auto" || st.djPalette == Duos.byId(Duos.SYNC2)!!.palette) stage2.worn.id else st.djPalette) else st.djPalette; if (second) speed = st.speed * stage2.pace }
        }
        // a drop that is known: a second of darkness, then the blow – in the lively party modes only
        val lively0 = map != null && !elegant && ((st.duo == Duos.SYNC || second) && st.mode == Mode.DJ || st.mode == Mode.PARTY && show == null && (if (mood != null) mood.drops && !mood.alwaysOn else !director.style.soft)) && wall.now == null && fx.now == null && !newYear && !st.blackout
        val inDark = lively0 && map!!.toDrop in 0f..(if (second && stage2.one) (66f / a.bpm.coerceIn(82f, 200f)).coerceIn(0.5f, HUSH_S) else HUSH_S) && !a.silent          // Super Sync shows the crescendo until its last beat
        val known = lively0 && map!!.song.storm && (inDark || map.sinceDrop >= 0f && map.part == SongPart.DROP && !a.silent)
        val burst = second && !known && stage2.storm && stage2.k > 0.5f && still < 0.5f && wall.now == null && fx.now == null && !newYear && !st.blackout && !a.silent && !inDark          // Super Sync 2.0 lets the storm loose
        val storm = known || burst
        if (known && map!!.dropNow) levels.strike(a.beatPhase) else if (burst && stage2.takeBlow()) levels.strike(a.beatPhase, true)
        hush = if (inDark) max(0f, hush - dt / 0.12f) else if (hush < 1f && map?.dropNow != true) min(1f, hush + dt / 0.1f) else 1f
        // the climb to it starts low and grows, for the wall and for the heads
        val climb = if (lively0 && map!!.part == SongPart.BUILD && map.toDrop >= 0f && !a.silent) (1f - map.toDrop / (16f * 60f / a.bpm.coerceIn(48f, 200f))).coerceIn(0f, 1f) else -1f
        rise = if (map?.dropNow == true) 1f else { val want = if (climb < 0f) 1f else if (second && stage2.one) 0.8f + 0.2f * climb else 0.4f + 0.6f * climb; rise + (want - rise) * min(1f, dt * 2f) }
        if (storm) bright = 1f
        // a break that is known: the northern lights on the wall and a slow, wide fan of the heads
        val rest = lively0 && st.mode == Mode.PARTY && map!!.part == SongPart.BREAK && !a.silent
        if (rest) { effId = "aurora_curtains"; if (st.partyPalette == "auto") palName = "aurora" }
        // a learned song wears its own colours, unless others were picked by hand; they change on a beat, those of the drop in the dark before it
        val pair = Duos.byId(st.duo)
        val dress = map?.song?.dress?.takeIf { !a.silent && if (st.mode == Mode.DJ) pair != null && !pair.own && !second && st.djPalette == pair.palette
            else st.partyPalette == "auto" && show == null && (if (mood != null) mood.drops && !mood.alwaysOn else !director.style.soft && director.style.id !in SEASONS) }
        if (dress == null) songPal = null
        else { if (songPal == null || beat || drop || inDark) songPal = dress.at(if (inDark) SongPart.DROP else moment.part)
            if (rest || Effects.info(effId).category !in Effects.QUIET) palName = songPal!!.id }
        if (dress != null && lively0 && !storm && (inDark || map!!.dropNow)) { snow = 1f; snowT = 0f } else { snowT += dt; if (snowT > 0.3f) snow *= kotlin.math.exp(-dt * 1.6f); if (snow < 0.01f || storm) snow = 0f }
        // New Year's Eve: whatever is running, the last seconds before midnight count down on the wall, then fireworks
        newYearCheck += dt
        if (newYearCheck >= 0.25f) { newYearCheck = 0f; newYear = NewYear.active(WallClock.now()) }
        if (newYear && !st.blackout) { effId = "new_year"; palName = "festival" }
        var info = Effects.info(effId)
        if (info.strobe && !strobeOk) { info = Effects.info("bass_pulse"); effId = info.id }
        // how long the change takes: the music gives the measure, the "smoothness" control stretches or shortens it
        val longer = 2f.pow(2f * st.smooth.coerceIn(0f, 1f) - 1f)          // ½ … 1 … 2
        if (effId != curId && layers.size > 1 && layers.last().k < 0.02f) layers.removeAt(layers.size - 1)      // changed its mind before anything was seen
        if ((effId != curId || layers.isEmpty()) && layers.size < 4) {      // four at once are enough: the next change waits for a free place
            val how = if (led && !newYear) cue.transition else if (second && !newYear) stage2.transition else Transition.FADE
            val time = longer * when {
                show != null -> cue.fadeS / longer                 // a show made by hand says itself how long
                led && !newYear -> cue.fadeS
                newYear -> 1f
                dropFlash -> 0.8f
                second -> stage2.fadeS / longer
                st.duo == Duos.SYNC && st.mode == Mode.DJ -> 0.45f / longer          // Super Sync changes its pictures on the beat
                st.mode == Mode.LOUNGE || st.mode == Mode.CHALET || st.mode == Mode.PARTY && director.style.soft -> 5f
                st.mode == Mode.PARTY && director.style.smooth -> 3.5f
                st.mode == Mode.PARTY -> 2.6f
                else -> 2f
            }
            // the new picture plays a moment unseen, so that it arrives full of light and not from an empty wall
            layers += Layer(info.make(geometry), how, time.coerceAtLeast(0.2f), if (layers.isEmpty()) 0f else if (dropFlash || cue.release && led || second && stage2.fadeS < 0.3f) 0.05f else 0.25f, second && stage2.flipX, second && stage2.flipY, EffectCycles.fit(info.id))
            curId = effId
            if (layers.size == 1) layers[0].k = 1f
            if (dropFlash) flashT = FLASH_S
        }
        val pid = if (palName == "auto" || palName.isEmpty()) info.palette else palName
        if (pid != palId) { palTime = if (second) (stage2.fadeS * 0.8f).coerceIn(0.15f, 4f) else if (songPal != null && pid == songPal!!.id) when (moment.part) { SongPart.DROP -> 0.08f; SongPart.CHORUS -> 0.35f; SongPart.VERSE -> 0.8f; else -> 1.6f } else if (show != null) cue.fadeS.coerceIn(0.5f, 20f) else longer * (if (dropFlash) 0.9f else if (mood == null) 2.4f else if (mood.alwaysOn) 20f else 4f); palFrom = pal; palTo = Palette.byId(pid); palId = pid; palK = 0f }
        if (palK < 1f) { palK = min(1f, palK + dt / palTime); pal = Palette.blend(palFrom, palTo, palK) } else pal = palTo

        // with every phrase the colours of the picture move on: every eight beats when the music is strong, every sixteen else, hardly when it is quiet
        val party = (st.mode == Mode.PARTY && (if (mood != null) mood.drops && !mood.alwaysOn else show == null && !director.style.soft) || st.mode == Mode.DJ && pair != null && !pair.own && pair.id != Duos.SYNC && !second && !Duos.flashes(pair.id)) && !a.silent && !newYear && pal.cyclic
        if (party && beat && Math.floorMod(a.beatCount, if (driveK > 0.7f) 8 else 16) == 0 && driveK > 0.3f && moment.part != SongPart.BUILD && moment.part != SongPart.BREAK) hueTo += 0.21f          // a climb keeps its colours
        hue += (hueTo - hue) * min(1f, dt * (if (driveK > 0.7f) 5f else 1.5f)); if (hue > 1f && hueTo > 1f) { hue -= 1f; hueTo -= 1f }
        if (!party || hue < 0.002f) turned = null else if (turned == null || turnedOf !== pal || kotlin.math.abs(turnedBy - hue) > 0.002f) { turned = pal.turned(hue); turnedOf = pal; turnedBy = hue }
        val worn = turned ?: pal
        tied = second && stage2.one && stage2.k > 0f; ctx.tied = tied; ctx.dt = dt; ctx.a = if (tied) a.onClock(stage2.clock) else a; ctx.pal = worn; ctx.beat = if (tied && stage2.clock.sure) stage2.clock.tick else beat; ctx.kick = kick; ctx.drop = drop
        speedS += (speed - speedS) * min(1f, dt * 2f); ctx.intensity = st.intensity; ctx.speed = speedS * (if (second) stage2.push else 1f); ctx.strobeOk = strobeOk
        ctx.tint = kelvinRgb(st.warmKelvin)
        ctx.color = floatArrayOf((st.color shr 16 and 255) / 255f, (st.color shr 8 and 255) / 255f, (st.color and 255) / 255f)

        play(dt, ctx.beat, kick, drop)
        // a light second layer in the full passages of an intelligent mode
        val accWant = if (mood != null && !mute && !newYear) ai.cue.accent else ""
        if (accWant != accentId && accentK < 0.01f) { accentId = accWant; accent = if (accWant.isEmpty()) null else Effects.info(accWant).make(geometry) }
        accentK += ((if (accWant.isNotEmpty() && accWant == accentId) 0.45f else 0f) - accentK) * min(1f, dt * 1.5f)
        accent?.let { ac -> val af = ac.frame(ctx); for (i in mix.d.indices) { val v = (af.d[i] * accentK).coerceIn(0f, 1f); mix.d[i] = 1f - (1f - mix.d[i].coerceIn(0f, 1f)) * (1f - v) } }
        // the drop lifts the light: a quick swell in the colours of the picture, not a white cut
        if (flashT > 0f) { flashT -= dt; val q = 1f - flashT / FLASH_S; val b = smoothstep(0f, 0.12f, q) * (1f - smoothstep(0.12f, 1f, q)) * (if (mood != null) 0.3f else 0.42f) * (1.25f - 0.5f * st.smooth)
            for (col in 0 until NUM_PROFILES) { val c = pal.rgb(geometry.dist[col] * 0.5f); for (r in 0 until mix.rows) { val o = mix.idx(col, r); for (ch in 0..2) mix.d[o + ch] += b * (0.45f + 0.55f * c[ch]) } } }
        // ---- no sound, no movement: while a music mode hears nothing, the wall sinks to almost nothing
        // (scenes picked in DJ are not music effects and keep running)
        val quiet = !newYear && (st.mode == Mode.PARTY || st.mode == Mode.DJ) && !st.noMusic && a.silent && a.silenceS > 1.5f &&
            mood?.alwaysOn != true && show == null && !(st.mode == Mode.DJ && info.category in Effects.QUIET)
        still += ((if (quiet) 1f else 0f) - still) * min(1f, dt * (if (quiet) 1.5f else 3.5f))
        if (still > 0.002f) {
            for (col in 0 until NUM_PROFILES) {
                val c = pal.rgb(0.5f * kotlin.math.abs(col - 5.5f) / 5.5f)
                for (r in 0 until mix.rows) { val o = mix.idx(col, r); for (ch in 0..2) mix.d[o + ch] += (c[ch] * SILENT_GLOW - mix.d[o + ch]) * still }
            }
        } else still = 0f
        // left / right synchronisation around the fireplace (it comes and goes softly too)
        symK += ((if (st.symmetric && st.mode == Mode.PARTY && show == null && !director.standby && !newYear) 1f else 0f) - symK) * min(1f, dt * 2f)
        if (symK > 0.004f) {
            val h = 0.5f * (if (symK > 0.996f) 1f else symK)
            val rows = mix.rows
            for (col in 6 until NUM_PROFILES) { val m = geometry.mirror[col]
                for (r in 0 until rows) { val o = mix.idx(col, r); val q = mix.idx(m, r); for (ch in 0..2) mix.d[o + ch] += (mix.d[q + ch] - mix.d[o + ch]) * h } }
        }
        if (st.complexity < 0.45f && !newYear) simplify((0.45f - st.complexity) / 0.45f, dt) else soft.copyFrom(mix)
        // the wall holds its breath: before a drop that can be foreseen, and inside the Freeze & Release figure
        fxAsked?.let { fxAsked = null; if (!st.blackout) { fx.trigger(it); lead(if (it == QuickFx.EXPLOSION) 0.1f else 0.3f) } }
        if (playStop || newYear || st.blackout) { playStop = false; wall.cancel() }
        playAsked?.let { playAsked = null; if (!st.blackout && !newYear) wall.start(it) }
        val figure = when {
            fx.figure != null && st.mode != Mode.CHALET && st.choreo != "off" -> fx.figure!!
            st.mode == Mode.CHALET || st.choreo == "off" || newYear || mute -> Choreo.NONE
            Choreo.byId(st.choreo) != null -> if (st.mode == Mode.DJ && st.djProgram == MhProgram.MANUAL) Choreo.NONE else Choreo.byId(st.choreo)!!
            led -> cue.choreo
            scene != null -> scene.choreo
            else -> Choreo.NONE
        }
        // a wall full of light and a wall of thin bars are not equally bright: in an intelligent mode the quiet passages are
        // kept quiet whatever the picture, so the loud ones can rise above them
        var full = 0f; for (v in mix.d) full += v.coerceIn(0f, 1f); full /= mix.d.size
        wallAvg += (full - wallAvg) * min(1f, dt * 0.8f)
        val cap = 0.07f + 0.34f * ai.cue.level * ai.cue.level
        even += ((if (mood != null && !mute) (cap / max(0.02f, wallAvg)).coerceIn(0.68f, 1f) else 1f) - even) * min(1f, dt * 1.2f)
        if (even < 0.995f) for (i in mix.d.indices) mix.d[i] *= even
        // …and the other way round: a picture of a few stars or thin lines leaves the wall almost black, whatever the slider
        // says.  What is missing for this moment of the song comes as a glow behind it, in the colours of the evening
        val lit = mood != null && !mute && !mood.alwaysOn && !newYear
        if (lit) glowK = (glowK + (0.33f * ai.cue.level.pow(1.4f) - outAvg) * dt * (if (moment.part == SongPart.DROP) 4f else 1.2f)).coerceIn(0f, 0.5f)
        // a classic party and a pair get it too, but only where the music is strong: there the wall must not stay dim
        else if (mood == null && show == null && !newYear && !a.silent && driveK > 0.6f && (st.mode == Mode.PARTY && !director.style.soft || st.duo.isNotEmpty() && !second && st.mode == Mode.DJ))
            glowK = (glowK + (0.26f - outAvg) * dt * 1.2f).coerceIn(0f, 0.4f)
        else glowK += (0f - glowK) * min(1f, dt * 1.2f)
        if (glowK > 0.01f && info.category != "winamp" && info.id !in BARS) glow(glowK, moment, a, dt)
        val breathless = mood != null && !mute && ai.cue.hold || fx.holding || wall.holding
        val pace = (if (fx.now != null) 1f else if (led) cue.pace else if (scene != null) (if (scene.calm) 0.25f else 0.5f) else 1f) * (if (st.headsSpeed < 0.25f) 0.5f else 1f) * (if (climb > 0f) 1f + 0.6f * climb else 1f)
        dance.set(figure)
        if (fx.hit && figure == Choreo.EXPANSION) dance.restart(figure, a)
        dance.tick(a, dt * (1f - still), pace, breathless)
        // Freeze (the button) and Freeze & Release really stop the picture; before a drop the director only slows it down and
        // draws the light back a little, so the release has something to rise from and nothing looks interrupted
        val stop = fx.holding || wall.holding || dance.freeze > 0f
        val slow = breathless && !stop
        if ((stop || slow) && holdK < 0.02f) held.copyFrom(mix)
        holdK += ((if (stop) 1f else if (slow) 0.6f else 0f) - holdK) * min(1f, dt * (if (stop) 12f else if (slow) 5f else 7f)); if (!stop && !slow && holdK < 0.02f) holdK = 0f
        dipK += ((if (slow) 1f else 0f) - dipK) * min(1f, dt * 5f)
        if (holdK > 0f) for (i in mix.d.indices) mix.d[i] += (held.d[i] - mix.d[i]) * holdK
        if (dipK > 0.004f) { val q = 1f - 0.3f * dipK; for (i in mix.d.indices) mix.d[i] *= q }
        figureK += ((if (scene != null) 0.35f else if (mood != null) 0.6f + 0.5f * st.complexity else 1f) - figureK) * min(1f, dt * 2f)
        dance.paint(mix, geometry, pal, dt, (figureK * (1f - still)).coerceIn(0f, 1f) * (if (fx.now != null) 0.4f else 1f))
        // the drop of a learned song comes in white, and its colours come out of it
        bleach()
        // (measured after the figure, which takes light away too)
        var now = 0f; for (v in mix.d) now += v.coerceIn(0f, 1f); outAvg += (now / mix.d.size - outAvg) * min(1f, dt * 2.5f)
        fx.step(mix, pal, dt)
        wall.step(mix, pal, dt, shout, alive = (st.mode == Mode.PARTY || st.mode == Mode.DJ) && still < 0.5f && !mute && mood?.alwaysOn != true)
        if (wall.turned) { wall.turned = false; lead(0.35f) } else if (fx.hit && fx.now == QuickFx.DROP) lead(0.1f)      // a drop hits at once for the eye, but it is not a cut
        if (ghostK > 0f) { ghostK -= dt / ghostS; val q = smoothstep(0f, 1f, ghostK); if (q > 0f) for (i in mix.d.indices) { val v = mix.d[i].coerceIn(0f, 1f); mix.d[i] = v + (ghost.d[i] - v) * q } }
        // 60 pictures a second are made and the wall takes 30: each one shown is the average of two, otherwise what lasts a
        // single frame is seen on one beat and lost on the next, and fast movements stumble
        val two = if (strobeOk) 0f else (1f - dt * 30f).coerceIn(0f, 0.5f)
        for (i in mix.d.indices) { val v = mix.d[i].coerceIn(0f, 1f); mix.d[i] = v + (raw[i] - v) * two; raw[i] = v }
        var lum = 0f
        for (v in mix.d) lum += v
        lum /= mix.d.size
        // a wall that lights up all at once swells over a few frames instead of switching on: as quick for the eye, but not a cut
        if (!strobeOk && fx.now == null && wall.now == null) {
            val most = (0.24f - 0.2f * st.smooth) * dt * 60f * (if (mood != null && moment.part != SongPart.DROP && moment.part != SongPart.CHORUS) 0.4f else 1f)
            var old = 0f; for (v in prevOut.d) old += v; old /= prevOut.d.size
            if (lum - old > most) { val q = most / (lum - old); lum = 0f; for (i in mix.d.indices) { mix.d[i] = prevOut.d[i] + (mix.d[i] - prevOut.d[i]) * q; lum += mix.d[i] }; lum /= mix.d.size }
        }
        // the last word, whatever came together (two bursts on one drop, a tap on a beat): no picture is far from the one before
        // it.  Colours and movement keep their full speed, only what would be a cut takes a few pictures more
        if (st !== lastState) { if (st != lastState) touched = clock; lastState = st }
        if (!strobeOk) {
            var far = 0f; for (i in mix.d.indices) far += kotlin.math.abs(mix.d[i] - prevOut.d[i]); far /= mix.d.size
            val most = (if (clock - touched < 0.12f) 0.095f else 0.16f) * (dt * 60f).coerceAtLeast(1f)
            if (far > most) { val q = most / far; lum = 0f; for (i in mix.d.indices) { mix.d[i] = prevOut.d[i] + (mix.d[i] - prevOut.d[i]) * q; lum += mix.d[i] }; lum /= mix.d.size }
        }

        // ---- photosensitivity guard while the strobe is off: no more than 3 flashes per second
        var limited = false
        if (!strobeOk) {
            lumSlow += (lum - lumSlow) * min(1f, dt * 2f)
            if (lum > lumSlow + 0.25f && lumPrev <= lumSlow + 0.12f) flashes.addLast(clock)
            while (flashes.isNotEmpty() && clock - flashes.first() > 1f) flashes.removeFirst()
            if (flashes.size >= 3) limitT = clock + 1f
            if (clock < limitT) { limited = true; val rise = 2.5f * dt; for (i in mix.d.indices) mix.d[i] = min(mix.d[i], prevOut.d[i] + rise) }
        }
        lumPrev = lum
        prevOut.copyFrom(mix)

        intro = min(1f, intro + dt / 3f)
        val calmDown = dim.coerceIn(0f, 1f) * intro * intro
        val master = st.master.coerceIn(0f, 1f) * calmDown
        // a quick effect may rise over a softly lit room, up to the level chosen for the whole installation
        val lift = if (wall.now == null && (fx.now == null || fx.now == QuickFx.FREEZE)) bright else max(bright, st.brightness)
        dayK += ((if (st.day) 1f else 0f) - dayK) * min(1f, dt * 2f)
        val target = if (st.blackout) 0f else Daylight.level(lift.coerceIn(0f, 1f), dayK) * master
        level += (target - level) * min(1f, dt * (if (st.blackout) 18f else if (fx.now != null || wall.now != null) 6f else 3f))
        if (st.blackout && level < 0.01f) level = 0f
        if (storm && hush == 0f) level = target          // nobody sees it: the blow comes at full strength

        // ---- moving heads (same audio features, same palette)
        val anyProfile = cfg.fixtures.firstNotNullOfOrNull { fx -> cfg.profile(fx.profileId)?.takeIf { it.kind == "head" } }
        val sides = IntArray(cfg.fixtures.size) { cfg.fixtures[it].side }
        // a look picked on the Heads page takes the heads over, whatever the wall is doing (never in guest mode)
        val picked = HeadFxLib.byId(st.headFx).takeIf { !it.auto && !cfg.guestMode }
        // led by the AI Director the heads dance the figures of the wall; in the strong passages (build, chorus, drop) heads that
        // stand on the floor go through the whole room like in a club, in the lively chapters only
        val lively = picked == null && mood != null && mood.drops && !mute && st.choreo == "auto" && fx.figure == null &&
            cfg.fixtures.any { it.onFloor } && (mood.stages.firstOrNull { it.name == cue.stage } ?: mood.stages[0]).heads >= 0.7f
        if (lively && (moment.part == SongPart.CHORUS || moment.part == SongPart.DROP || moment.part == SongPart.BUILD)) clubT = 6f
        else clubT = if (lively) max(0f, clubT - dt) else 0f
        val look = picked ?: if (rest) HeadFxLib.byId("fan") else if (clubT > 0f) HeadFxLib.byId("show") else null
        val paired = st.duo.isNotEmpty() && st.mode == Mode.DJ       // wall and heads as one: they also fall silent together
        if (look != null) dance.release()
        else dance.move(dt, clock, sides, cfg.fixtures.map { HeadLimits(it.panSpanDeg, it.tiltSpanDeg, it.maxPanSpeed, it.maxTiltSpeed, it.onFloor, cfg.guardDance && it.backDeg() != null) },
            st.headsSpeed * (if (scene != null || mood?.alwaysOn == true) 0.3f else if (mood != null && pace < 1f) 0.7f else 1f), mh.heads)
        // how strong the music is: the part of the song and its energy
        val force = max(when (moment.part) { SongPart.CHORUS, SongPart.DROP -> 1f; SongPart.BUILD -> 0.6f; SongPart.VERSE -> 0.4f; else -> 0.1f }, smoothstep(0.45f, 0.8f, a.energy)) * (if (a.bpm > 0f) 0.75f + 0.25f * smoothstep(70f, 108f, a.bpm) else 1f) * (0.8f + 0.2f * smoothstep(0.12f, 0.42f, a.energyLong))          // a slow song is a calmer show
        driveK += (force - driveK) * min(1f, dt * (if (force > driveK) 4f else 1.5f))          // it comes up with the music at once and sinks slowly
        // and so quick the motors go: quiet or slow music glides, strong music strikes
        val swift = if (st.mode != Mode.PARTY && st.mode != Mode.DJ || a.silent) 1f else 0.38f + 0.62f * smoothstep(0.12f, 0.62f, driveK)
        // a look in a silent room is dark: it need not go on moving either
        headRest += ((if (picked != null && a.silent && a.silenceS > 2f) 1f else 0f) - headRest) * min(1f, dt * 2f)
        // patterns, prism and a deep pulse that go with the wall: for heads on the floor in the party, and for every look and pair
        val rich = look != null || paired || st.mode == Mode.PARTY && cfg.fixtures.any { it.onFloor }
        val byHand = !cfg.guestMode && (pose || st.mode == Mode.PARTY || st.mode == Mode.DJ || picked != null); val palPicked = byHand && st.headPalette != "auto"
        val headPal = if (palPicked) Palette.byId(st.headPalette) else if (look == null) worn else when {
            look.palette != "current" -> Palette.byId(look.palette)
            else -> worn
        }
        // the heads wear the colours of the wall, unless another palette was picked for them; shown as the nearest filter they have
        wallLight.read(mix, geometry, dt)
        val one = IntArray(sides.size) { if (!byHand) -1 else if (sides[it] > 0) st.headColorR else st.headColor }          // one colour, picked for this head
        val own = palPicked || picked != null && picked.palette != "current" || st.mode == Mode.CHALET && look == null
        levels.step(dt, storm || Duos.flashes(st.duo) && st.mode == Mode.DJ && still < 0.5f && wall.now == null && fx.now == null && !newYear, a, moment, beat, kick, fast = !cfg.guestMode, storm = storm || Duos.storms(st.duo), coloured = known || burst || st.duo == Duos.COLOR, quickWall = cfg.ledNode.fps >= 50, push = burst || known && second, rhythm = if (second) stage2.rhythm else null, above = stage2.above)
        val flashing = levels.k > 0.5f
        sync.step(dt, st.duo == Duos.SYNC && st.mode == Mode.DJ && still < 0.5f && wall.now == null && fx.now == null && !newYear, a, moment, beat, kick, drop, pal, inDark)
        val wallRgb = if (own && !levels.storming && one.all { it < 0 }) null else IntArray(cfg.fixtures.size) { i ->
            val c = if (one[i] >= 0 && !levels.storming) one[i] else if (levels.storming && levels.whiteHeads || snow > 0.35f) 0xFFFFFF else if (flashing) rgbInt(pal.rgb(levels.colourOf(sides[i] > 0))).let { FixtureDmx.fullBright(it) } else if (sync.k > 0.5f) sync.beam else wallLight.rgb[if (sides[i] < 0) 0 else 1]
            val wheel = cfg.profile(cfg.fixtures[i].profileId)?.colors.orEmpty()
            if (wheel.isEmpty()) c else wheel[FixtureDmx.nearest(wheel, c)].rgb
        }
        // a drop that is known: the heads take their new place and turn their wheels in the dark before it, and are ready for the blow
        val headDrop = if (lively0 && map!!.song.drops.isNotEmpty()) inDark && !wasDark else drop; wasDark = inDark
        if (stage2.k > 0f) { stage2.drive(dt, mh.heads, sides, cfg.fixtures.map { HeadLimits(it.panSpanDeg, it.tiltSpanDeg, it.maxPanSpeed * (0.75f + 0.5f * st.headsSpeed), it.maxTiltSpeed * (0.75f + 0.5f * st.headsSpeed), it.onFloor, cfg.guardDance && it.backDeg() != null) }, anyProfile, one, if (palPicked) headPal else null,
            if (byHand) st.headGobo else -1, if (byHand) st.headPrism else -1, if (byHand) st.headRing else -1, cfg.haze, inDark,
            if (levels.storming && levels.ruled) IntArray(2) { FixtureDmx.fullBright(rgbInt(pal.rgb(levels.colourOf(it == 1)))) } else null, levels.turning); mh.follow() }
        else mh.step(dt, a, beat, kick, headDrop, MovingHeadShow.Request(
            mode = if (look != null || paired) Mode.PARTY else st.mode,
            section = look?.section ?: if (st.mode == Mode.PARTY && mood == null && director.style.soft) "calm" else section.ifEmpty { "groove" },     // a soft style keeps the heads slow too
            program = if (st.mode == Mode.DJ) st.djProgram else scene?.program, look = look,
            dimmer = if (lively) max(cue.heads, if (look != null) 1f else 0.85f) else if (picked != null || fx.now != null && fx.now != QuickFx.FREEZE) 1f else if (led) cue.heads else 1f, speed = st.speed * (if (st.headsSpeed == 0.5f) 1f else 0.4f + 1.2f * st.headsSpeed), symmetric = st.symmetric,
            palette = headPal, goboCount = if (!rich && look != null && !look.gobo) 0 else anyProfile?.gobos?.size ?: 0,
            strobe = if (look != null) look.strobe && cfg.safety.strobeAllowed else strobeOk,
            chaletHeads = cfg.safety.movingHeadsInChalet, tint = ctx.tint, lively = scene?.calm == false, glow = if (scene?.slow == true) 0.44f + 0.2f * chaletSwell else 0f, still = if (picked != null && !paired) headRest else still,
            optics = if (rich) look?.optics ?: HeadOptics.of(info.id) else null, picture = info.id, bigPicture = !cfg.haze, drive = driveK, part = moment.part, tension = max(moment.tension, a.buildup), deep = rich && (look != null || paired || lively || mood == null && !director.style.soft),
            feel = look?.feel ?: if (led || paired) "sync" else if (st.mode == Mode.PARTY) director.style.heads else "normal",
            aims = if (figure == Choreo.NONE || look != null) null else dance.aims,
            projection = if (look != null) !rich && look.gobo && look.mix.isEmpty() else figure == Choreo.AMBIENT,
            limits = cfg.fixtures.map { HeadLimits(it.panSpanDeg, it.tiltSpanDeg, it.maxPanSpeed * (0.75f + 0.5f * st.headsSpeed) * swift, it.maxTiltSpeed * (0.75f + 0.5f * st.headsSpeed) * swift, it.onFloor, cfg.guardDance && it.backDeg() != null) },
            figures = if (sync.k > 0.5f) sync.figures else null, cuts = sync.cuts, wall = wallLight, wallRgb = wallRgb, dark = inDark, gobo = if (byHand) st.headGobo else -1, prism = if (byHand) st.headPrism else -1,
            prismCount = anyProfile?.prisms?.size ?: 0, manual = st.manual, positions = cfg.fixtures.map { f -> val prof = cfg.profile(f.profileId); if (cfg.guardDance && f.onFloor && prof != null) f.positions.map { forTheShow(f, prof, it, !deep(f, prof)) } else f.positions }, room = rooms(), mapped = mapped,
        ), sides)
        // like in a club: the whole wall is hit by the same beat as the heads, the deeper the stronger the music is
        pumpWait = if (wall.now != null) 1.5f else max(0f, pumpWait - dt)          // not over a message or a game, nor while the show comes back
        val club = (st.mode == Mode.PARTY && mood == null && show == null && !director.style.soft || paired || mood != null && mood.drops && !mood.alwaysOn) &&
            !newYear && !a.silent && !breathless && pumpWait <= 0f && levels.k <= 0f && sync.k <= 0f && stage2.k <= 0f
        val strong = if (club) force else 0f
        pumpK += (strong * 0.52f * (0.5f + st.reactivity).coerceIn(0.5f, 1.3f) - pumpK) * min(1f, dt * 1.5f)
        pumpEnv += min((mh.hitNow.pow(0.55f) - pumpEnv) * min(1f, dt * 24f), dt * 8f)          // up within a tenth of a second: a swell, not a cut; it stays up longer than the heads, so the party is not dark on average
        // weak music leaves the wall in the dark, strong music brings it up
        dusk += ((if (club) 0.75f * (1f - driveK) else 0f) - dusk) * min(1f, dt * 2.5f)
        if (pumpK > 0.01f || dusk > 0.005f) { val g = (1f - pumpK + 1.9f * pumpK * pumpEnv) * (1f - dusk); for (i in mix.d.indices) mix.d[i] = (mix.d[i] * g).coerceIn(0f, 1f) }
        // the pictures of the stage show go over the panels too, on the same beats
        val together = (club || picked != null && (st.mode == Mode.PARTY || st.mode == Mode.DJ) && !newYear && !a.silent && !breathless && pumpWait <= 0f) && levels.k <= 0f && sync.k <= 0f && stage2.k <= 0f && fx.now == null
        stageWall.step(dt, 0.85f * driveK, if (together) mh.stage else null); stageWall.paint(mix)
        if (stage2.k > 0f) { stage2.paint(mix, dt); bleach() }          // Super Sync 2.0: strokes, groups and small things over its atmosphere; it has lit the heads already
        if (sync.k > 0f) {                               // Super Sync: the same sounds, the same colour, in the same picture
            sync.paint(mix); bleach()
            for (i in sides.indices) { val h = mh.heads[i]; val s = if (sides[i] < 0) 0 else 1; h.strobe = 0f
                h.dimmer += ((if (mh.turning) 0f else sync.head[s]) - h.dimmer) * sync.k
                if (sync.k > 0.5f) h.ring = if (!sync.ring[s]) 0 else if (own) FixtureDmx.fullBright(h.rgb) else if (snow > 0.35f) 0xFFFFFF else sync.rgb }
        }
        // the blow of a drop that was known: both heads at full light, whatever their picture is doing
        if (lively0 && map!!.sinceDrop in 0f..0.5f && !a.silent && levels.k <= 0f && stage2.k <= 0f) { val blow = min(1f, kotlin.math.exp(-(map.sinceDrop - 0.15f) * 6f)); for (h in mh.heads) h.dimmer = max(h.dimmer, blow) }
        if (levels.k > 0f) {                             // Levels strikes the wall and the heads itself, in the same frame
            levels.paint(mix, pal)
            for (i in sides.indices) { val h = mh.heads[i]; val ruled = levels.ruled          // until the last of the storm has faded: its light is weighed by Super Sync 2.0
                if (levels.storming && !ruled) { h.rgb = wallRgb?.get(i) ?: 0xFFFFFF; h.gobo = 0; h.prism = 0 }          // Super Sync 2.0 has dressed them itself
                val wheels = if (ruled) false else if (levels.storming) !levels.settled else mh.turning; val v = if (wheels) 0f else levels.head[if (sides[i] < 0) 0 else 1]
                h.dimmer += ((if (ruled) stage2.beam(if (sides[i] < 0) 0 else 1, v) else v) - h.dimmer) * levels.k
                if (levels.stormy) h.strobe = 0f
                // a wheel whose colours nobody has named yet stays white: then the ring alone brings the colour of the wall
                val filter = h.rgb != 0xFFFFFF || levels.storming && levels.whiteHeads && !ruled
                if (flashing) h.ring = if (v > 0.25f) (if (levels.storming) (if (filter) FixtureDmx.fullBright(h.rgb) else FixtureDmx.fullBright(rgbInt(pal.rgb(levels.colourOf(sides[i] > 0))))) else h.ring.takeIf { it != 0 } ?: FixtureDmx.fullBright(h.rgb)) else 0          // the ring strikes with the beam: it lights the whole wall
            }
        }
        // the ring wears the colour picked for the beam, unless it has got one of its own
        if (byHand && !levels.storming) for (i in sides.indices) { val h = mh.heads[i]; if (h.ring != 0) h.ring = if (st.headRing >= 0) st.headRing else if (one[i] >= 0) FixtureDmx.fullBright(one[i]) else h.ring }
        if (pose || poseOut < POSE_DARK_S) for (i in sides.indices) {        // on their way there and back they are dark
            val h = mh.heads[i]; h.strobe = 0f; if (!pose) { h.dimmer = 0f; h.ring = 0; continue }
            h.px = 0f; h.py = 0f; h.dimmer = if (poseT < POSE_DARK_S) 0f else 1f
            h.rgb = if (one[i] >= 0) one[i] else if (own) h.rgb else 0xFFFFFF; h.gobo = max(0, st.headGobo); h.prism = max(0, st.headPrism); h.turn = -1f
            h.ring = if (h.dimmer == 0f) 0 else if (st.headRing >= 0) st.headRing else FixtureDmx.fullBright(h.rgb)
        }
        if (twin || marking) {
            val lit = blink ?: (twinT > 2.5f && twinT % TWIN_S < 0.12f)
            mix.d.fill(if (lit) 1f else 0f)
            for (h in mh.heads) { h.rgb = 0xFFFFFF; h.gobo = 0; h.prism = 0; h.turn = -1f; h.strobe = 0f; h.dimmer = if (lit) 1f else 0f; h.ring = if (lit) 0xFFFFFF else 0 }
        }
        if (hush < 0.5f) for (h in mh.heads) h.ring = 0          // the ring knows no half light: in the dark before a drop it is out
        // by day the beams are lifted with the wall; what keeps them out of the eyes and soft over the room comes after it, and so does the rule of three flashes
        if (dayK > 0.003f && !pose && !twin && !marking) { if (dayBeam.size != mh.heads.size) dayBeam = Array(mh.heads.size) { FlashGuard() }
            mh.heads.forEachIndexed { i, h -> val v = Daylight.beam(h.dimmer, dayK); h.dimmer = if (strobeOk || levels.stormy && levels.k > 0.02f) v else min(v, v * dayBeam[i].step(dt, v)) } }
        // the motors are a little behind the orders: after the height of the eyes the light waits until the head is surely past it
        if (eyeT.size != cfg.fixtures.size) { eyeT = FloatArray(cfg.fixtures.size); tiltWas = FloatArray(cfg.fixtures.size) { Float.NaN } }
        cfg.fixtures.forEachIndexed { i, fx ->
            val h = mh.heads[i]; val prof = cfg.profile(fx.profileId) ?: return@forEachIndexed; var far = false
            if (cfg.guardDance && fx.onFloor && prof.kind == "head" && mh.currentProgram != MhProgram.MANUAL) {
                // towards the dancers the beam stays on the ceiling, in smaller figures; on its way to the floor in front it is dark
                if (!deep(fx, prof)) h.py *= frontScale(fx, prof, h.px, h.py)
                else if (atTheDancers(fx, prof, h.px, h.py)) eyeT[i] = EYE_WAIT_S + dt
                far = true
            }
            // what the guard asks for can be quicker than the motor: then the order goes as fast as it can follow, and the beam is dark until it is there
            if (stage2.k > 0f && prof.kind == "head" && !tiltWas[i].isNaN()) { val step = fx.maxTiltSpeed.coerceAtLeast(20f) * dt / max(1f, fx.tiltSpanDeg); val got = tiltWas[i] + (h.py - tiltWas[i]).coerceIn(-step, step)
                if (abs(h.py - got) * fx.tiltSpanDeg > 2f) eyeT[i] = max(eyeT[i], 2.5f * dt); h.py = got }
            tiltWas[i] = h.py; if (far) h.dimmer *= softOverTheRoom(fx, prof, h.px, h.py)
            if (inTheEyes(fx, prof, h.px, h.py)) eyeT[i] = EYE_WAIT_S else eyeT[i] = max(0f, eyeT[i] - dt)
            if (eyeT[i] > 0f) h.dimmer = 0f
        }

        // ---- outputs
        val tp = test
        val universes: Array<ByteArray>
        val preview: Frame
        if (tp != null) {
            universes = mapper.test(tp)
            preview = Frame(mix.rows); mapper.testPreview(tp, preview)
        } else {
            if (dayK > 0.003f && !twin && !marking) { if (stage2.k > 0.001f && st.sync2.oneClock && !(levels.stormy && levels.k > 0.02f)) daylight.follow(mix, dayK, stage2.k, dt) else daylight.paint(mix, dayK, soft = levels.stormy && levels.k > 0.02f)
                if (stage2.k <= 0f && !strobeOk && !(levels.stormy && levels.k > 0.02f)) daylight.guard(mix, level * hush * rise * cfg.safety.maxLedBrightness * mapper.lastScale, dt) }
            // the director of Super Sync 2.0 comes and goes on a tap: what was on the wall melts into what it wants, half a second long
            if (second != ledWas) { ledWas = second; if (shownOf.size == mix.d.size && !twin) { seamK = 1f; seamOf = shownOf.copyOf() } }
            if (seamK > 0f && seamOf.size == mix.d.size) { val q = smoothstep(0f, 1f, seamK); for (i in mix.d.indices) mix.d[i] += (seamOf[i] - mix.d[i]) * q; seamK = max(0f, seamK - dt / SEAM_S) }
            if (shownOf.size != mix.d.size) shownOf = FloatArray(mix.d.size); mix.d.copyInto(shownOf)
            val first = mapper.map(mix, level * hush * rise)
            universes = if (stage2.guard(mix, level * hush * rise * cfg.safety.maxLedBrightness * mapper.lastScale, dt, levels.stormy && levels.k > 0.02f || second && stage2.racing)) mapper.map(mix, level * hush * rise, mapper.lastScale) else first
            preview = Frame(mix.rows)
            val k = level * hush * rise * cfg.safety.maxLedBrightness * mapper.lastScale
            for (i in mix.d.indices) preview.d[i] = mix.d[i] * k
        }
        val dmx = ByteArray(512)
        val headsOn = st.headsEnabled && !st.blackout && tp == null
        val headsMaster = (if (storm) 1f else Daylight.level(st.headsLevel.coerceIn(0f, 1f), dayK)) * master * hush * rise
        cfg.fixtures.forEachIndexed { i, fx ->
            val prof = cfg.profile(fx.profileId) ?: return@forEachIndexed
            if (headsOn) FixtureDmx.encode(fx, prof, mh.heads[i], dmx, levels.stormy || strobeOk || look?.strobe == true && cfg.safety.strobeAllowed, headsMaster, cfg.safety.maxHeadDimmer)
            else FixtureDmx.encodeBlackout(fx, prof, mh.heads[i], dmx)
        }
        val shown = mh.heads.mapIndexed { i, it ->
            val lit = headsOn && cfg.fixtures.getOrNull(i)?.let { fx -> fx.enabled && fx.avoid?.contains(it.px, it.py) != true } != false
            it.copy(dimmer = if (lit) it.dimmer * headsMaster else 0f, ring = if (headsOn) it.ring else 0)
        }
        return EngineFrame(preview, shown, universes, dmx, outgoing(dmx), if (newYear) "🎆 ${info.name}" else if (scene != null) "${scene.emoji} ${scene.name}" else if (elegant && stage2.k > 0.5f) stage2.lounge.wave.label else info.name, if (elegant && stage2.k > 0.5f) (if (stage2.lounge.air > 0.5f) "calm" else section) else section, if (elegant) "Petrecere elegantă" else styleName,
            mh.currentProgram, mapper.lastPowerW, director.standby || still > 0.5f, limited, a, moment, figure, if (led) cue.stage else "", effId, pid, fx.now, wall.info, levels.storming)
    }

    /** The universe as it is transmitted: nothing while the node is off, and never the channels of a simulated fixture. */
    private fun outgoing(dmx: ByteArray): ByteArray? {
        if (!cfg.dmxNode.enabled) return null
        val out = dmx.copyOf()
        for (fx in cfg.fixtures) {
            val p = cfg.profile(fx.profileId) ?: continue
            if (p.simulated) for (ch in 0 until p.channels) { val i = fx.address - 1 + ch; if (i in out.indices) out[i] = 0 }
        }
        return out
    }

    /** Frames that switch everything off (sent a few times when the show stops). */
    fun blackoutFrames(): Pair<Array<ByteArray>, ByteArray?> {
        val dmx = ByteArray(512)
        cfg.fixtures.forEachIndexed { i, fx -> cfg.profile(fx.profileId)?.let { FixtureDmx.encodeBlackout(fx, it, mh.heads[i], dmx) } }
        return mapper.blackout() to outgoing(dmx)
    }
}

/** Step-by-step calibration of the LED mapping (which profile, which direction) – same procedure as on Windows. */
class Calibration(private val base: AppConfig) {
    enum class Step { COUNT, SEGMENTS, SUMMARY }
    var step = Step.COUNT; private set
    var n = base.profiles[0].pixels; private set
    private var si = 0
    val assign = LinkedHashMap<Pair<Int, Int>, Pair<Int, Boolean>>()   // (port, segment) → (profile, dataUp)
    private val skipPorts = HashSet<Int>()
    private val steps = (0 until 4).flatMap { p -> (0 until 3).map { p to it } }

    fun current(): Pair<Int, Int>? { while (si < steps.size && steps[si].first in skipPorts) si++; return steps.getOrNull(si) }

    fun pattern(): TestPattern? = when (step) {
        Step.COUNT -> TestPattern.ChainCount(0, n)
        Step.SEGMENTS -> current()?.let { TestPattern.Chain(it.first, it.second * n, n) }
        Step.SUMMARY -> null
    }

    fun changeN(d: Int) { n = (n + d).coerceIn(1, 400) }
    fun countDone() { step = Step.SEGMENTS; si = 0; if (current() == null) step = Step.SUMMARY }

    fun answer(profile: Int, dataUp: Boolean) {
        val st = current() ?: return
        assign.entries.removeAll { it.value.first == profile && it.key != st }
        assign[st] = profile to dataUp
        si++
        if (current() == null) step = Step.SUMMARY
    }

    fun nothingLit() {
        val st = current() ?: return
        for (k in st.second until 3) assign.remove(st.first to k)
        skipPorts += st.first
        if (current() == null) step = Step.SUMMARY
    }

    fun back() {
        when {
            step == Step.SUMMARY -> { step = Step.SEGMENTS; si = steps.size - 1; while (si > 0 && steps[si].first in skipPorts) si-- ; skipPorts -= steps[si].first }
            si == 0 -> step = Step.COUNT
            else -> { si--; while (si > 0 && steps[si].first in skipPorts) si--; skipPorts -= steps[si].first }
        }
    }

    fun usedProfiles(): Set<Int> = assign.filterKeys { it != current() }.values.map { it.first }.toSet()

    /** Universes each port needs for the measured pixel count (the controller's Uni Count must match). */
    fun universesNeeded(): Int = maxOf(1, (3 * n + 169) / 170)

    fun result(): AppConfig {
        val byProfile = assign.entries.associate { it.value.first to (it.key to it.value.second) }
        val profs = base.profiles.map { p ->
            val a = byProfile[p.index]
            if (a == null) p.copy(enabled = false, chainPos = 50 + p.index, pixels = n, skip = 0)
            else {
                val (port, k) = a.first
                val earlier = assign.keys.filter { it.first == port && it.second < k }.maxOfOrNull { it.second } ?: -1
                p.copy(enabled = true, port = port + 1, chainPos = k, dataUp = a.second, pixels = n, skip = (k - earlier - 1) * n)
            }
        }
        return sanitize(base.copy(profiles = profs))
    }
}

/** How long a head stays dark after it has left the height of the eyes. */
const val EYE_WAIT_S = 0.3f
/** From one flash of the test for wall and heads to the next. */
const val TWIN_S = 1.2f
/** What the show is set to during that test: heads at rest, white, everything else out of the way. */
private val twinState = ShowState(mode = Mode.DJ, djEffect = "color_wash", djPalette = "mono", headFx = "spot", djProgram = MhProgram.HOME, noMusic = true, brightness = 0.8f)
/** So long the heads are dark while they go to the ceiling to be looked at, and back. */
const val POSE_DARK_S = 1.2f
/** The dark before a drop that is known. */
const val HUSH_S = 1f

/** What is left of the wall when a music mode hears nothing: nearly dark. */
const val SILENT_GLOW = 0.04f
