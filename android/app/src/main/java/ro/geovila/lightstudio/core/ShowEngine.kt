package ro.geovila.lightstudio.core

import kotlin.math.max
import kotlin.math.min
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
    PARTY("🎉", "Party", "Pe ritmul muzicii"),
    DISCO("🕺", "Disco", "Rapid · prismă și gobo"),
    MANUAL("🎛️", "Manual", "Comanzi tu fiecare proiector"),
    OFF("🌑", "Off", "Totul stins");

    fun apply(st: ShowState): ShowState = when (this) {
        RELAX -> st.copy(mode = Mode.CHALET, blackout = false)
        LOUNGE -> st.copy(mode = Mode.LOUNGE, blackout = false)
        PARTY -> st.copy(mode = Mode.PARTY, partyStyle = if (st.partyStyle == "disco") "auto" else st.partyStyle, blackout = false)
        DISCO -> st.copy(mode = Mode.PARTY, partyStyle = "disco", blackout = false)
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
            "groove" to listOf("stage_beams", "beat_sweep", "side_pump", "bass_speakers", "drum_kit", "club_flash", "spectrum_sym", "beat_ripple", "vertical_pulse", "comet_chase", "eq_sym", "bass_pulse", "winamp_bars", "disco_ball", "bounce", "ping_pong", "lasers", "staircase",
                "stadium_wave", "kick_columns", "checker", "disco_floor", "zipper", "color_flip", "elevator", "snake", "tetris", "center_eq", "numbers"),
            "peak" to listOf("stage_beams", "build_drop", "beat_sweep", "blinders", "bass_speakers", "club_flash", "fireplace_burst", "particles", "geometric", "vertical_pulse", "tunnel", "milkdrop", "fireworks", "lasers",
                "confetti", "geysers", "color_wipe", "tracers", "kick_columns", "color_flip", "hourglass"),
            "build" to listOf("scanner", "vertical_pulse", "comet_chase", "theater_chase", "spiral", "buildup_drop", "staircase", "snake", "elevator", "radar", "zipper"),
            "drop" to listOf("fireplace_burst", "particles", "fireworks", "buildup_drop", "confetti", "geysers")), 16, 1.2f, heads = "sync"),
        PartyStyle("festival", "Festival", listOf("festival", "rainbow", "neon"), mapOf(
            "calm" to listOf("aurora", "dual_waves", "rainbow_waves", "plasma", "lava"),
            "groove" to listOf("stage_beams", "beat_sweep", "build_drop", "club_flash", "drum_kit", "bass_speakers", "dual_waves", "beat_ripple", "rainbow_waves", "spectrum_sym", "light_rain", "kaleidoscope", "winamp_fire", "bounce", "ping_pong", "dna", "staircase",
                "stadium_wave", "confetti", "disco_floor", "snake", "tetris", "color_wipe", "hourglass", "numbers"),
            "peak" to listOf("stage_beams", "build_drop", "beat_sweep", "club_flash", "blinders", "fireplace_burst", "particles", "tunnel", "meteor_shower", "fireworks", "milkdrop", "starfield", "lasers", "confetti", "geysers", "color_wipe", "color_flip", "tracers"),
            "build" to listOf("vertical_pulse", "scanner", "comet_chase", "spiral", "buildup_drop", "staircase", "elevator", "snake", "stadium_wave"),
            "drop" to listOf("fireplace_burst", "particles", "fireworks", "buildup_drop", "confetti", "geysers")), 16, 1.1f, heads = "sync"),
        PartyStyle("techno", "Techno", listOf("techno", "ice", "mono"), mapOf(
            "calm" to listOf("horizontal_pulse", "freq_waves", "twinkle", "digital_rain", "oscilloscope"),
            "groove" to listOf("stage_beams", "beat_sweep", "side_pump", "drum_kit", "bass_speakers", "club_flash", "geometric", "horizontal_pulse", "scanner", "eq_sym", "vertical_pulse", "oscilloscope", "digital_rain", "winamp_bars", "lasers", "checker", "elevator", "zipper", "radar", "tracers", "center_eq", "numbers"),
            "peak" to listOf("stage_beams", "build_drop", "beat_sweep", "blinders", "club_flash", "geometric", "tunnel", "vertical_pulse", "glitch", "lightning", "milkdrop", "lasers", "tracers", "kick_columns", "checker", "zipper"),
            "build" to listOf("scanner", "geometric", "theater_chase", "buildup_drop", "radar", "elevator", "zipper"),
            "drop" to listOf("geometric", "fireplace_burst", "lightning", "kick_columns", "tracers")), 16, 1.15f, heads = "sync"),
        // the disco floor: mirror ball, coloured squares, lasers; the moving heads play faster, with prism and gobos
        PartyStyle("disco", "Disco", listOf("club", "party", "neon", "rainbow"), mapOf(
            "calm" to listOf("disco_ball", "color_wash", "dual_waves", "glow_orbs"),
            "groove" to listOf("disco_ball", "disco_floor", "color_flip", "checker", "stadium_wave", "bounce", "ping_pong", "spectrum_sym", "beat_ripple", "glow_sticks", "kick_columns", "lasers"),
            "peak" to listOf("disco_floor", "lasers", "tracers", "confetti", "kick_columns", "color_flip", "fireworks", "color_wipe", "disco_ball"),
            "build" to listOf("scanner", "staircase", "buildup_drop", "stadium_wave", "zipper"),
            "drop" to listOf("confetti", "fireworks", "tracers", "disco_floor")), 16, 1.2f, heads = "disco"),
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
            "groove" to listOf("balloons", "bday_cake", "streamers", "sparklers", "disco_floor", "confetti", "bounce", "stadium_wave", "color_flip", "checker", "disco_ball", "tetris"),
            "peak" to listOf("confetti", "sparklers", "fireworks", "balloons", "color_wipe", "geysers", "disco_floor", "kick_columns", "particles"),
            "build" to listOf("streamers", "staircase", "snake", "buildup_drop", "balloons"),
            "drop" to listOf("confetti", "fireworks", "sparklers", "bday_cake")), 16, 1.05f),
        // everything glows: neon tubes, glow sticks, fluorescent paint under black light
        PartyStyle("glow", "Glow", listOf("glow", "neon", "club"), mapOf(
            "calm" to listOf("glow_orbs", "black_light", "neon_tubes", "lava", "plasma", "neon_skyline"),
            "groove" to listOf("glow_sticks", "neon_tubes", "glow_orbs", "black_light", "neon_skyline", "snake", "zipper", "elevator", "center_eq", "lasers", "kaleidoscope", "jellyfish"),
            "peak" to listOf("glow_sticks", "neon_tubes", "black_light", "tracers", "lasers", "kick_columns", "color_flip", "confetti", "tunnel"),
            "build" to listOf("neon_tubes", "glow_sticks", "snake", "radar", "buildup_drop"),
            "drop" to listOf("black_light", "tracers", "kick_columns", "glow_sticks")), 16, 1.1f),
        // the eighties: a striped sun over a neon grid, pink, purple and cyan
        PartyStyle("synth", "Retro '80", listOf("synth", "club", "neon"), mapOf(
            "calm" to listOf("synth_sun", "neon_skyline", "glow_orbs", "oscilloscope", "nebula"),
            "groove" to listOf("synth_sun", "neon_skyline", "center_eq", "lasers", "elevator", "tracers", "checker", "oscilloscope", "neon_tubes", "eq_sym", "horizontal_pulse", "hourglass", "numbers"),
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
            "groove" to listOf("stage_beams", "blinders", "drum_kit", "club_flash", "stage_beams", "spectral_mirror", "lasers", "circular_orbit", "gravity_rings", "mountain_echo"),
            "peak" to listOf("stage_beams", "blinders", "club_flash", "stage_beams", "bass_explosion", "lasers", "spectral_mirror", "mountain_echo"),
            "build" to listOf("stage_beams", "circular_orbit", "black_hole"),
            "drop" to listOf("stage_beams", "club_flash", "bass_explosion")), 32, 1f, heads = "sync"),
        // a white night on a big dance floor: everything in white and ice blue, the wall and the heads moving on the beat,
        // long climbs and one white burst at the drop
        PartyStyle("white", "Noapte albă", listOf("white", "white", "ice"), mapOf(
            "calm" to listOf("side_pump", "music_wave", "spectral_mirror", "aurora_curtains"),
            "groove" to listOf("beat_sweep", "side_pump", "stage_beams", "build_drop", "club_flash", "spectral_mirror", "bass_speakers"),
            "peak" to listOf("build_drop", "beat_sweep", "stage_beams", "club_flash", "bass_explosion", "lasers"),
            "build" to listOf("build_drop", "beat_sweep", "stage_beams"),
            "drop" to listOf("build_drop", "club_flash", "bass_explosion")), 32, 1f, heads = "sync"),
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
        val phrase = style.phraseBeats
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
        history.addLast(next); if (history.size > 4) history.removeFirst()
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
)

/**
 * The single show engine: one audio analysis drives both the LED wall and the moving heads.
 * Pure Kotlin (no Android classes) so it runs identically in unit tests and in the simulator.
 */
class ShowEngine(cfg: AppConfig) {
    var cfg: AppConfig = cfg; private set
    var geometry = Geometry(cfg.rows); private set
    var mapper = Mapper(cfg); private set
    private val director = PartyDirector()
    private var mh = MovingHeadShow(cfg.fixtures.size)
    private var ctx = Ctx(geometry)
    private var cur: Effect? = null
    private var curId = ""
    private var prev: Effect? = null
    private var fade = 1f
    private var fadeTime = 1.2f
    private var flashT = 0f
    private var chaletSwell = 0f
    private var chaletW = 0f
    private var still = 0f                // 0 = the show runs, 1 = silence: everything holds still
    private var pal: Palette = Palette.ALL[0]
    private var palFrom: Palette = pal
    private var palTo: Palette = pal
    private var palK = 1f
    private var palId = ""
    private var lastBeat = 0; private var lastKick = 0; private var lastDrop = 0
    private var mix = Frame(cfg.rows)
    private var prevOut = Frame(cfg.rows)
    private var lumSlow = 0f; private var lumPrev = 0f; private var limitT = 0f
    private val flashes = ArrayDeque<Float>()
    private var clock = 0f
    private var loungeT = 0f; private var loungeIdx = 0
    private var level = 0f
    private var newYear = false; private var newYearCheck = 1f
    var test: TestPattern? = null

    private val virtual = VirtualAudio()

    /** The Lounge scene: the chosen preset, or a slow rotation through the calm ones. */
    private fun loungeScene(dt: Float, st: ShowState): ScenePreset {
        Scenes.byId(st.loungeScene)?.let { loungeT = 0f; return it }
        loungeT += dt
        if (loungeT > 120f) { loungeT = 0f; loungeIdx++ }
        val rot = Scenes.rotation
        return rot[loungeIdx % rot.size]
    }

    fun applyConfig(c: AppConfig) {
        cfg = c
        geometry = Geometry(c.rows)
        mapper = Mapper(c)
        ctx = Ctx(geometry)
        cur = null; prev = null; curId = ""
        mix = Frame(c.rows); prevOut = Frame(c.rows)
        if (mh.heads.size != c.fixtures.size) mh = MovingHeadShow(c.fixtures.size)
    }

    fun headStates(): List<HeadState> = mh.heads

    fun step(dt: Float, audio: AudioFeatures, st: ShowState): EngineFrame {
        clock += dt
        // scenes and "no music" shows run on the inner tempo; only Party / DJ with music use the microphone
        val scene = if (st.mode == Mode.LOUNGE) loungeScene(dt, st) else null
        val a = when {
            // a scene follows the room's music while there is music, and its own calm tempo in silence
            scene != null -> if (!st.noMusic && !audio.silent) audio.also { virtual.step(dt, scene.bpm, scene.calm) } else virtual.step(dt, scene.bpm, scene.calm)
            (st.mode == Mode.PARTY || st.mode == Mode.DJ) && st.noMusic -> virtual.step(dt, st.virtualBpm.coerceIn(50f, 180f), false)
            else -> audio
        }
        val beat = a.beatCount != lastBeat; val kick = a.kickCount != lastKick; val drop = a.dropCount != lastDrop
        lastBeat = a.beatCount; lastKick = a.kickCount; lastDrop = a.dropCount
        val strobeOk = st.strobe && cfg.safety.strobeAllowed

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
            }
            Mode.PARTY -> {
                // without music the "auto" style walks through all styles, one every 128 beats
                val styleId = if (st.noMusic && st.partyStyle == "auto") Party.ROTATION[(a.beatCount / 128) % Party.ROTATION.size].id else st.partyStyle
                changed = director.update(a, beat, drop, dt, styleId)
                effId = director.effect.ifEmpty { "color_wash" }; palName = director.palette.ifEmpty { "auto" }
                section = director.section; styleName = director.style.name; speed = st.speed * director.style.speed
                dropFlash = changed && section == "drop" && !director.style.soft && !director.style.smooth
                if (st.partyPalette != "auto") palName = st.partyPalette
            }
            Mode.DJ -> { director.reset(); effId = st.djEffect; palName = st.djPalette }
        }
        // New Year's Eve: whatever is running, the last seconds before midnight count down on the wall, then fireworks
        newYearCheck += dt
        if (newYearCheck >= 0.25f) { newYearCheck = 0f; newYear = NewYear.active(WallClock.now()) }
        if (newYear && !st.blackout) { effId = "new_year"; palName = "festival" }
        var info = Effects.info(effId)
        if (info.strobe && !strobeOk) { info = Effects.info("bass_pulse"); effId = info.id }
        if (effId != curId || cur == null) {
            if (cur != null) { prev = cur; fade = 0f; fadeTime = if (dropFlash) 0.4f else if (newYear) 1f else if (st.mode == Mode.LOUNGE || st.mode == Mode.CHALET || (st.mode == Mode.PARTY && director.style.soft)) 3f else if (st.mode == Mode.PARTY && director.style.smooth) 2.5f else 1.2f }
            cur = info.make(geometry); curId = effId
            if (dropFlash) flashT = 0.35f
        }
        val pid = if (palName == "auto" || palName.isEmpty()) info.palette else palName
        if (pid != palId) { palFrom = pal; palTo = Palette.byId(pid); palId = pid; palK = 0f }
        if (palK < 1f) { palK = min(1f, palK + dt / 1.2f); pal = Palette.blend(palFrom, palTo, palK) } else pal = palTo

        ctx.dt = dt; ctx.a = a; ctx.pal = pal; ctx.beat = beat; ctx.kick = kick; ctx.drop = drop
        ctx.intensity = st.intensity; ctx.speed = speed; ctx.strobeOk = strobeOk
        ctx.tint = kelvinRgb(st.warmKelvin)
        ctx.color = floatArrayOf((st.color shr 16 and 255) / 255f, (st.color shr 8 and 255) / 255f, (st.color and 255) / 255f)

        val f = cur!!.frame(ctx)
        val p = prev
        if (p != null && fade < 1f) {
            val pf = p.frame(ctx)
            fade = min(1f, fade + dt / fadeTime)
            val k = fade * fade * (3f - 2f * fade)
            for (i in mix.d.indices) mix.d[i] = pf.d[i] + (f.d[i] - pf.d[i]) * k
            if (fade >= 1f) prev = null
        } else { prev = null; mix.copyFrom(f) }
        if (flashT > 0f) { flashT -= dt; val b = (flashT / 0.35f).coerceIn(0f, 1f) * 0.7f; for (i in mix.d.indices step 3) { mix.d[i] += b; mix.d[i + 1] += b * 0.95f; mix.d[i + 2] += b * 0.85f } }
        // ---- no sound, no movement: while a music mode hears nothing, the wall holds a dim, still glow
        // (scenes picked in DJ are not music effects and keep running)
        val quiet = !newYear && (st.mode == Mode.PARTY || st.mode == Mode.DJ) && !st.noMusic && a.silent && a.silenceS > 1.5f &&
            !(st.mode == Mode.DJ && info.category == "ambient")
        still += ((if (quiet) 1f else 0f) - still) * min(1f, dt * (if (quiet) 1.5f else 8f))
        if (still > 0.002f) {
            for (col in 0 until NUM_PROFILES) {
                val c = pal.rgb(0.5f * kotlin.math.abs(col - 5.5f) / 5.5f)
                for (r in 0 until mix.rows) { val o = mix.idx(col, r); for (ch in 0..2) mix.d[o + ch] += (c[ch] * 0.2f - mix.d[o + ch]) * still }
            }
        } else still = 0f
        // left / right synchronisation around the fireplace
        if (st.symmetric && st.mode == Mode.PARTY && !director.standby && !newYear) {
            val rows = mix.rows
            for (col in 6 until NUM_PROFILES) { val m = geometry.mirror[col]
                for (r in 0 until rows) { val o = mix.idx(col, r); val q = mix.idx(m, r); for (ch in 0..2) mix.d[o + ch] = 0.5f * mix.d[o + ch] + 0.5f * mix.d[q + ch] } }
        }
        var lum = 0f
        for (i in mix.d.indices) { mix.d[i] = mix.d[i].coerceIn(0f, 1f); lum += mix.d[i] }
        lum /= mix.d.size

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

        val target = if (st.blackout) 0f else bright * st.master.coerceIn(0f, 1f)
        level += (target - level) * min(1f, dt * 6f)
        if (st.blackout && level < 0.01f) level = 0f

        // ---- moving heads (same audio features, same palette)
        val anyProfile = cfg.fixtures.firstNotNullOfOrNull { fx -> cfg.profile(fx.profileId)?.takeIf { it.kind == "head" } }
        mh.step(dt, a, beat, kick, drop, MovingHeadShow.Request(
            mode = st.mode, section = if (st.mode == Mode.PARTY && director.style.soft) "calm" else section.ifEmpty { "groove" },     // a soft style keeps the heads slow too
            program = if (st.mode == Mode.DJ) st.djProgram else scene?.program,
            dimmer = 1f, speed = st.speed, symmetric = st.symmetric,
            palette = pal, goboCount = anyProfile?.gobos?.size ?: 0, strobe = strobeOk,
            chaletHeads = cfg.safety.movingHeadsInChalet, tint = ctx.tint, lively = scene?.calm == false, still = still,
            feel = if (st.mode == Mode.PARTY) director.style.heads else "normal",
            prismCount = anyProfile?.prisms?.size ?: 0, manual = st.manual, positions = cfg.fixtures.map { it.positions },
        ), IntArray(cfg.fixtures.size) { cfg.fixtures[it].side })

        // ---- outputs
        val tp = test
        val universes: Array<ByteArray>
        val preview: Frame
        if (tp != null) {
            universes = mapper.test(tp)
            preview = Frame(mix.rows); mapper.testPreview(tp, preview)
        } else {
            universes = mapper.map(mix, level)
            preview = Frame(mix.rows)
            val k = level * cfg.safety.maxLedBrightness * mapper.lastScale
            for (i in mix.d.indices) preview.d[i] = mix.d[i] * k
        }
        val dmx = ByteArray(512)
        val headsOn = st.headsEnabled && !st.blackout && tp == null
        val headsMaster = st.headsLevel * st.master.coerceIn(0f, 1f)
        cfg.fixtures.forEachIndexed { i, fx ->
            val prof = cfg.profile(fx.profileId) ?: return@forEachIndexed
            if (headsOn) FixtureDmx.encode(fx, prof, mh.heads[i], dmx, strobeOk, headsMaster, cfg.safety.maxHeadDimmer)
            else FixtureDmx.encodeBlackout(fx, prof, mh.heads[i], dmx)
        }
        val shown = mh.heads.mapIndexed { i, it ->
            val lit = headsOn && cfg.fixtures.getOrNull(i)?.let { fx -> fx.enabled && fx.avoid?.contains(it.px, it.py) != true } != false
            it.copy(dimmer = if (lit) it.dimmer * headsMaster else 0f, ring = if (headsOn) it.ring else 0)
        }
        return EngineFrame(preview, shown, universes, dmx, outgoing(dmx), if (newYear) "🎆 ${info.name}" else if (scene != null) "${scene.emoji} ${scene.name}" else info.name, section, styleName,
            mh.currentProgram, mapper.lastPowerW, director.standby || still > 0.5f, limited, a)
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
