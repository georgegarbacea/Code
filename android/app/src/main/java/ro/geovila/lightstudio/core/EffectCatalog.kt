package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What an effect is made of; two effects of one family look alike for the eye, whatever they are called. */
enum class EffectFamily(val label: String) {
    BARS("Egalizator"), PULSE("Puls pe tot peretele"), BURST("Explozie și unde din centru"), WAVE("Valuri și treceri"), SPIN("Rotație"), HELIX("Spirale duble"), TUNNEL("Tunel"), FALL("Cădere"), RISE("Urcare"),
    CHASE("Urmărire"), SPARK("Scântei și stele"), FLUID("Fluid"), FLAME("Foc"), AURORA("Auroră și ceață"), BLOCKS("Blocuri"), BEAMS("Raze"), SCENE("Imagine pentru o ocazie"), WASH("Culoare plină"),
}

/** Which way the light goes; measured, not read from the name. */
enum class Flow(val label: String) { STILL("pe loc"), UP("în sus"), DOWN("în jos"), OUT("spre margini"), IN("spre centru"), SIDE("lateral"), SPIN("rotire"), MIXED("în toate părțile") }

enum class ColourUse(val label: String) { MONO("o culoare"), DUO("două culori"), MULTI("mai multe culori"), RAINBOW("curcubeu"), PALE("deschise") }

/** Everything the director of Super Sync 2.0 knows about an effect.  Energies and measures are 0..100, times in bars of the music. */
class EffectCard(
    val effectId: String, val effectName: String, val effectFamily: EffectFamily, val subFamily: String,
    val minimumEnergy: Int, val optimalEnergy: Int, val maximumEnergy: Int, val minimumBPM: Int, val maximumBPM: Int,
    val visualIntensity: Int, val visualComplexity: Int, val motionSpeed: Int, val motionDirection: Flow, val symmetry: Int, val spatialCoverage: Int, val beatAnswer: Int, val brightness: Int, val swing: Int,
    val colorBehavior: ColourUse, val obeysPalette: Boolean,
    val suitableGenres: Set<ShowGenre>, val suitableMusicSections: Set<Section>, val suitableAudioEvents: Set<BassEvent>, val compatibleMovingHeadPatterns: Set<HeadMove>,
    val minimumDuration: Int, val maximumDuration: Int, val cooldown: Int, val transitionType: Transition,
    val canBeBaseEffect: Boolean, val canBeOverlay: Boolean, val canBeAccent: Boolean, val canBeTransition: Boolean, val canBeDropEffect: Boolean, val canBeAmbient: Boolean,
    val performanceCost: Int, val flashes: Int, val safetyRestrictions: String, val occasion: String, private val print: FloatArray,
) {
    /** 0 = nothing in common, 1 = the same picture: the family, the way it moves, where the light lies and how it answers the beat. */
    fun likeness(o: EffectCard): Float {
        if (o.effectId == effectId) return 1f
        var d = 0f; for (i in print.indices) { val q = print[i] - o.print[i]; d += q * q }
        val near = (1f - sqrt(d / print.size) * 2.6f).coerceIn(0f, 1f)
        return (0.62f * near + (if (o.effectFamily == effectFamily) 0.26f else 0f) + (if (o.motionDirection == motionDirection) 0.12f else 0f)).coerceIn(0f, 1f)
    }
}

/**
 * The one list of all effects with what they really do.  The numbers come from [EFFECT_READINGS]: every effect was rendered
 * for half a minute with the same strong and the same quiet music and looked at pixel by pixel; the rest is derived here.
 */
object EffectCatalog {
    private val FAMILIES: Map<String, EffectFamily> = buildMap {
        fun put(f: EffectFamily, ids: String) = ids.split(' ').forEach { check(put(it, f) == null) { it } }
        put(EffectFamily.BARS, "spectrum_sym spectrum eq_sym center_eq winamp_bars vu_meter music_bars rainbow_bars color_organ note_colors oscilloscope spectral_mirror freq_waves hourglass zipper")
        put(EffectFamily.PULSE, "bass_pulse heartbeat heart_pulse music_pulse color_flip club_flash blinders drum_kit build_drop strobe lightning side_pump bass_speakers buildup_drop breath vertical_pulse")
        put(EffectFamily.BURST, "bass_explosion fireplace_burst beat_ripple ripple_effect gravity_rings supernova mountain_echo echo horizontal_pulse interference fireworks pond")
        put(EffectFamily.WAVE, "rainbow_waves dual_waves music_wave stadium_wave tide scanner beat_sweep kick_columns color_wipe staircase")
        put(EffectFamily.SPIN, "circular_orbit cosmic_vortex galaxy_spin black_hole orbits radar spiral kaleidoscope magnetic_field retro_disc")
        put(EffectFamily.HELIX, "double_helix sig_helix dna")
        put(EffectFamily.TUNNEL, "tunnel wormhole event_horizon")
        put(EffectFamily.FALL, "waterfall meteor_shower digital_rain light_rain rain_fx teardrops amb_tears confetti streamers carp_rain")
        put(EffectFamily.RISE, "geysers bubbles elevator lanterns balloons embers")
        put(EffectFamily.CHASE, "comet_chase theater_chase snake ping_pong tracers bounce shooting_stars")
        put(EffectFamily.SPARK, "particles twinkle starfield glow_sticks fireflies quantum_field starry_night disco_ball carp_fireflies sparklers")
        put(EffectFamily.FLUID, "plasma liquid_gold lava caustics ocean nebula glow_orbs color_wash jellyfish milkdrop carp_lake forest")
        put(EffectFamily.FLAME, "fire digital_flames winamp_fire amb_fireplace fire_ice candles carp_embers")
        put(EffectFamily.AURORA, "aurora aurora_curtains northern_lights cinematic horizon carp_canopy carp_mist carp_night carp_sunrise carp_clouds")
        put(EffectFamily.BLOCKS, "geometric checker disco_floor beat_blocks tetris glitch black_light disco_80s numbers")
        put(EffectFamily.BEAMS, "lasers laser_show stage_beams neon_tubes")
        put(EffectFamily.SCENE, "snow blizzard carp_snow christmas xmas_tree xmas_garland candy_cane sleigh_bells xmas_snow white_xmas halloween easter bday_cake new_year tricolor neon_skyline synth_sun")
        put(EffectFamily.WASH, "warm_white golden_hour sunset relax night solid_color color_cycle rainbow_slow romantic sun_aura sunrise")
    }
    private val XMAS = setOf("snow", "blizzard", "carp_snow", "christmas", "xmas_tree", "xmas_garland", "candy_cane", "sleigh_bells", "xmas_snow", "white_xmas")
    private val PARTY = setOf("bday_cake", "balloons", "streamers", "sparklers")
    /** Never by itself: a plain light, a colour picked by hand, a feast day, the countdown of New Year's Eve. */
    private val BY_HAND = setOf("strobe", "new_year", "solid_color", "warm_white", "night", "halloween", "easter", "tricolor", "color_cycle", "rainbow_slow", "sunrise")

    val ALL: List<EffectCard>
    private val byId: Map<String, EffectCard>
    fun of(id: String): EffectCard = byId[id] ?: ALL[0]

    /** What Super Sync 2.0 may choose by itself (Christmas pictures only in the Christmas profile). */
    val automatic: List<EffectCard> get() = auto
    private val auto: List<EffectCard>

    init {
        val rows = EFFECT_READINGS.trim().lines().map { it.trim().split(' ') }.associateBy { it[0] }
        // how lively it looks: its place among all of them, by what changes on the wall, how it swings, how bright and how fast it is
        fun rank(i: Int, f: (List<String>) -> Float = { it[i].toFloat() }): Map<String, Float> { val s = rows.values.sortedBy(f); return s.withIndex().associate { (n, r) -> r[0] to n / (s.size - 1f) } }
        val change = rank(10) { it[10].toFloat() * it[1].toFloat() }; val swing = rank(3); val bright = rank(1); val fast = rank(9); val detail = rank(12); val lit = rank(4)
        ALL = Effects.ALL.map { e -> val r = rows[e.id] ?: error("no reading of ${e.id}: run EffectCatalogTest"); val v = FloatArray(18) { r[it + 1].toFloat() / (if (it in 13..14 || it == 16) 1f else 100f) }
            val lum = v[0]; val up = v[4]; val out = v[5]; val side = v[6]; val spin = v[7]; val speed = v[8]; val beat = v[12]; val flashes = v[13].toInt(); val hues = v[14].toInt(); val sat = v[15]; val obeys = v[17] >= 0.5f
            val fam = FAMILIES[e.id] ?: error("no family for ${e.id}"); val id = e.id
            // the net movement counts when it is a good part of all the movement there is
            val net = listOf(abs(up), abs(out), abs(side), abs(spin)); val top = net.max()
            val flow = when { speed < 0.1f || top < 0.08f && speed < 0.25f -> Flow.STILL; top < 0.22f * speed -> Flow.MIXED; top == net[0] -> if (up > 0f) Flow.UP else Flow.DOWN; top == net[1] -> if (out > 0f) Flow.OUT else Flow.IN; top == net[2] -> Flow.SIDE; else -> Flow.SPIN }.let {
                // what turns or falls by its very drawing, where the dots are too small to be followed
                if (fam == EffectFamily.SPIN && it != Flow.OUT) Flow.SPIN else if (fam == EffectFamily.HELIX) Flow.SPIN else if (id == "starfield" || fam == EffectFamily.TUNNEL) Flow.OUT else if (id == "lanterns" || id == "geysers" || id == "elevator") Flow.UP else if (id == "digital_rain") Flow.DOWN else it }
            val lively = 0.34f * change.getValue(id) + 0.24f * swing.getValue(id) + 0.2f * bright.getValue(id) + 0.22f * fast.getValue(id)
            val optimal = (100f * (0.5f * Traits.of(id).energy + 0.5f * (0.04f + 0.92f * lively))).let { if (e.category in Effects.QUIET) min(it, 34f) else it }.toInt().coerceIn(3, 96)
            val wide = when (fam) { EffectFamily.FLUID, EffectFamily.AURORA, EffectFamily.WASH -> 26; EffectFamily.BARS, EffectFamily.SPARK, EffectFamily.WAVE, EffectFamily.HELIX -> 30; else -> 27 }
            val intensity = (100f * (0.4f * bright.getValue(id) + 0.3f * swing.getValue(id) + 0.3f * change.getValue(id))).toInt()
            val complexity = (100f * (0.65f * detail.getValue(id) + 0.35f * (hues.coerceAtMost(7) - 1) / 6f)).toInt(); val motion = (100f * fast.getValue(id)).toInt()
            val quiet = e.category in Effects.QUIET || motion < 40 && v[2] < 0.05f
            val occasion = when (id) { in XMAS -> "Crăciun"; in PARTY -> "Aniversare"; in BY_HAND -> "Numai ales de mână"; else -> "" }
            val dot = lum < 0.2f && v[3] < 0.4f          // small lights on a dark wall
            val base = id !in BY_HAND && lum >= 0.045f && id != "lightning"; val hit = beat >= 0.4f
            val sections = buildSet {
                if (optimal <= 30) { add(Section.SILENCE); add(Section.AMBIENT); add(Section.INTRO); add(Section.OUTRO) }
                if (optimal in 14..52) { add(Section.INTRO); add(Section.BREAKDOWN); add(Section.BRIDGE) }
                if (optimal in 28..68) { add(Section.VERSE); add(Section.GROOVE) }
                if (optimal in 34..74 && (flow == Flow.UP || flow == Flow.IN || fam == EffectFamily.TUNNEL || fam == EffectFamily.RISE || id.startsWith("build"))) { add(Section.BUILDUP); add(Section.PRE_CHORUS) }
                if (optimal in 40..72) add(Section.PRE_CHORUS); if (optimal >= 46) { add(Section.CHORUS); add(Section.GROOVE) }; if (optimal >= 54) { add(Section.DROP); add(Section.PEAK) }
                if (dot || fam == EffectFamily.HELIX || fam == EffectFamily.BARS) add(Section.SOLO); if (flow == Flow.STILL || dot) add(Section.PRE_DROP)
            }
            val events = buildSet {
                if (hit || fam == EffectFamily.PULSE) { add(BassEvent.NORMAL_KICK); add(BassEvent.STRONG_KICK) }; if (fam == EffectFamily.BURST || fam == EffectFamily.PULSE && lum > 0.2f) { add(BassEvent.SUPER_KICK); add(BassEvent.BASS_RETURN); add(BassEvent.BASS_DROP) }
                if (quiet) { add(BassEvent.SOFT_BASS); add(BassEvent.BASS_STOP) }; if (fam == EffectFamily.FLUID || fam == EffectFamily.TUNNEL || fam == EffectFamily.FLAME) add(BassEvent.SUSTAINED_BASS)
                if (flow == Flow.UP || fam == EffectFamily.RISE) { add(BassEvent.BASS_ROLL); add(BassEvent.BASS_ENTRY) }; if (flow == Flow.SIDE || fam == EffectFamily.CHASE || fam == EffectFamily.BLOCKS) add(BassEvent.DOUBLE_KICK)
            }
            val genres = buildSet {
                if (optimal in 25..75 && fam in setOf(EffectFamily.FLUID, EffectFamily.WAVE, EffectFamily.HELIX, EffectFamily.SPIN, EffectFamily.TUNNEL, EffectFamily.AURORA)) { add(ShowGenre.DEEP_HOUSE); add(ShowGenre.AFRO_HOUSE) }
                if (fam in setOf(EffectFamily.BEAMS, EffectFamily.TUNNEL, EffectFamily.BLOCKS, EffectFamily.WAVE, EffectFamily.CHASE)) add(ShowGenre.TECH_HOUSE)
                if (optimal >= 45 && fam in setOf(EffectFamily.BURST, EffectFamily.BEAMS, EffectFamily.PULSE, EffectFamily.TUNNEL, EffectFamily.SPIN, EffectFamily.WAVE)) { add(ShowGenre.EDM); add(ShowGenre.DANCE) }
                if (id.startsWith("disco") || id == "retro_disc" || id == "synth_sun" || id == "neon_tubes" || fam == EffectFamily.BLOCKS || fam == EffectFamily.CHASE) add(ShowGenre.DISCO)
                if (fam in setOf(EffectFamily.BARS, EffectFamily.PULSE, EffectFamily.WAVE, EffectFamily.SPARK, EffectFamily.CHASE)) add(ShowGenre.POP)
                if (fam in setOf(EffectFamily.PULSE, EffectFamily.FALL, EffectFamily.FLAME, EffectFamily.BARS, EffectFamily.BLOCKS)) { add(ShowGenre.HIP_HOP); add(ShowGenre.TRAP) }
                if (motion >= 60 && fam in setOf(EffectFamily.CHASE, EffectFamily.WAVE, EffectFamily.FALL, EffectFamily.BEAMS, EffectFamily.TUNNEL, EffectFamily.HELIX)) add(ShowGenre.DRUM_AND_BASS)
                if (fam in setOf(EffectFamily.FLAME, EffectFamily.PULSE, EffectFamily.BURST, EffectFamily.BARS)) add(ShowGenre.ROCK)
                if (fam in setOf(EffectFamily.FLAME, EffectFamily.WAVE, EffectFamily.SPARK, EffectFamily.CHASE, EffectFamily.FLUID)) { add(ShowGenre.LATINO); add(ShowGenre.REGGAETON) }
                if (fam in setOf(EffectFamily.SPARK, EffectFamily.WAVE, EffectFamily.BARS, EffectFamily.FLAME, EffectFamily.BURST, EffectFamily.SPIN)) add(ShowGenre.MANELE)
                if (fam in setOf(EffectFamily.SPARK, EffectFamily.WAVE, EffectFamily.CHASE, EffectFamily.RISE) || id in PARTY) add(ShowGenre.FOLK)
                if (optimal <= 48 && fam in setOf(EffectFamily.FLUID, EffectFamily.AURORA, EffectFamily.WASH, EffectFamily.SPARK, EffectFamily.RISE, EffectFamily.FLAME)) { add(ShowGenre.LOUNGE); add(ShowGenre.ROMANTIC) }
                if (optimal <= 60 && fam in setOf(EffectFamily.AURORA, EffectFamily.FLUID, EffectFamily.TUNNEL, EffectFamily.SPIN, EffectFamily.HELIX, EffectFamily.SPARK)) add(ShowGenre.CINEMATIC)
                if (id in XMAS || id in setOf("candles", "starry_night", "twinkle", "aurora", "lanterns")) add(ShowGenre.CHRISTMAS)
            }
            val drop = base && occasion.isEmpty() && (fam in setOf(EffectFamily.BURST, EffectFamily.PULSE, EffectFamily.TUNNEL, EffectFamily.BEAMS) || hit) && intensity >= 45 && optimal >= 50
            val bars = when { optimal >= 75 -> 4 to 8; optimal >= 55 -> 8 to 16; optimal >= 35 -> 8 to 24; else -> 8 to 32 }
            val limits = listOfNotNull("numai cu stroboscopul permis".takeIf { e.strobe }, "$flashes clipiri/s: ținut la cel mult 3".takeIf { flashes > 3 }, "luminos: ținut mai jos în pasajele liniștite".takeIf { lum > 0.6f && !e.strobe })
            EffectCard(id, e.name, fam, "${fam.label} ${flow.label}", max(0, optimal - wide), optimal, min(100, optimal + wide), if (motion > 75 && !quiet) 85 else 55, if (motion < 30) 150 else 190,
                intensity, complexity, motion, flow, (v[10] * 100f).toInt(), (v[3] * 100f).toInt(), (beat * 100f).toInt(), (lum * 100f).toInt(), (v[2] * 100f).toInt(),
                if (sat < 0.35f) ColourUse.PALE else when { hues <= 1 -> ColourUse.MONO; hues == 2 -> ColourUse.DUO; hues >= 6 -> ColourUse.RAINBOW; else -> ColourUse.MULTI }, obeys,
                genres.ifEmpty { setOf(ShowGenre.POP, ShowGenre.CINEMATIC) }, sections, events, HeadMove.goingWith(flow, fam, optimal), bars.first, bars.second, if (intensity > 70) 64 else 40,
                when { flow == Flow.OUT || fam == EffectFamily.BURST -> Transition.CENTER_OUT; flow == Flow.IN -> Transition.EDGES_IN; flow == Flow.UP -> Transition.RISE; fam == EffectFamily.FLUID || fam == EffectFamily.SPARK || fam == EffectFamily.AURORA -> Transition.DISSOLVE; else -> Transition.FADE },
                base, dot && base, base && (fam == EffectFamily.BURST || fam == EffectFamily.PULSE || fam == EffectFamily.SPARK), base && (flow == Flow.UP || flow == Flow.DOWN || flow == Flow.IN || flow == Flow.OUT || fam == EffectFamily.TUNNEL), drop, base && quiet && optimal <= 40,
                v[16].toInt(), flashes, limits.joinToString("; "), occasion,
                FloatArray(20) { i -> when (i) { in 0..11 -> 0.8f * r[19].substring(i * 2, i * 2 + 2).toInt(16) / 255f; 12 -> bright.getValue(id); 13 -> lit.getValue(id); 14 -> detail.getValue(id); 15 -> fast.getValue(id); 16 -> beat; 17 -> v[10]; 18 -> swing.getValue(id); else -> change.getValue(id) } })
        }
        byId = ALL.associateBy { it.effectId }; auto = ALL.filter { it.canBeBaseEffect }
    }

    /** The whole catalog as a table (docs/CATALOG-EFECTE.md). */
    fun table(): String = buildString {
        append("| Efect | Familie · mișcare | Energie min–optim–max | BPM | Intensitate | Detaliu | Viteză | Simetrie | Acoperire | Răspuns la bătaie | Culori | Secțiuni | Genuri | Evenimente de bas | Capete | Măsuri | Pauză (măsuri) | Trecere | Roluri | Cost µs | Limite |\n|")
        repeat(21) { append("---|") }; append('\n')
        for (c in ALL.sortedWith(compareBy({ it.effectFamily.ordinal }, { it.optimalEnergy }))) {
            val roles = listOfNotNull("bază".takeIf { c.canBeBaseEffect }, "peste".takeIf { c.canBeOverlay }, "accent".takeIf { c.canBeAccent }, "trecere".takeIf { c.canBeTransition }, "drop".takeIf { c.canBeDropEffect }, "ambient".takeIf { c.canBeAmbient })
            append("| ${c.effectName} (`${c.effectId}`) | ${c.effectFamily.label} · ${c.motionDirection.label} | ${c.minimumEnergy}–**${c.optimalEnergy}**–${c.maximumEnergy} | ${c.minimumBPM}–${c.maximumBPM} | ${c.visualIntensity} | ${c.visualComplexity} | ${c.motionSpeed} | ${c.symmetry} | ${c.spatialCoverage} | ${c.beatAnswer} | " +
                "${c.colorBehavior.label}${if (c.obeysPalette) "" else ", ale lui"} | ${c.suitableMusicSections.joinToString(", ") { it.label }} | ${c.suitableGenres.joinToString(", ") { it.label }} | ${c.suitableAudioEvents.joinToString(", ") { it.label }} | ${c.compatibleMovingHeadPatterns.joinToString(", ") { it.label }} | " +
                "${c.minimumDuration}–${c.maximumDuration} | ${c.cooldown} | ${c.transitionType.name.lowercase()} | ${roles.joinToString(", ")} | ${c.performanceCost} | ${listOf(c.occasion, c.safetyRestrictions).filter { it.isNotEmpty() }.joinToString("; ")} |\n")
        }
    }
}
