package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * What kind of music the owner says it is.  The app never claims to recognise a genre by itself: with [AUTO] only tempo,
 * drums and strength decide.  [lift] moves the energy scale, [move] and [bass] the heads and the strokes, [bars] is how long
 * a picture usually stays, [colours] the palettes that suit it best.
 */
enum class ShowGenre(val label: String, val lift: Int, val move: Float, val bass: Float, val bars: Int, val colours: String = "") {
    AUTO("Automat", 0, 1f, 1f, 12),
    DEEP_HOUSE("Deep House", -6, 0.8f, 0.85f, 16, "s2_deep s2_turquoise s2_violet"), TECH_HOUSE("Tech House", 2, 1f, 1.1f, 8, "s2_violet s2_magenta s2_ice"), EDM("EDM", 6, 1.1f, 1.15f, 8, "s2_magenta s2_violet s2_neon s2_arctic"),
    DANCE("Dance", 3, 1f, 1.05f, 8, "s2_magenta s2_neon s2_violet s2_sunset"), DISCO("Disco", 2, 0.95f, 0.95f, 8, "s2_neon s2_sunset s2_emerald"), POP("Pop", 0, 0.9f, 0.95f, 8, "s2_sunset s2_neon s2_turquoise"),
    HIP_HOP("Hip-Hop", 0, 0.75f, 1.15f, 8, "s2_red s2_deep s2_crimson"), TRAP("Trap", 2, 0.8f, 1.2f, 8, "s2_deep s2_red s2_violet"), DRUM_AND_BASS("Drum and Bass", 5, 1.1f, 1f, 8, "s2_ice s2_emerald s2_magenta"),
    ROCK("Rock", 5, 0.95f, 1.05f, 8, "s2_red s2_crimson s2_warm"), LATINO("Latino", 2, 1f, 1f, 8, "s2_sunset s2_red s2_emerald"), REGGAETON("Reggaeton", 2, 0.9f, 1.1f, 8, "s2_sunset s2_neon s2_emerald"),
    AFRO_HOUSE("Afro House", -2, 0.85f, 0.95f, 16, "s2_emerald s2_sunset s2_red"), MANELE("Manele", 4, 1f, 1.05f, 8, "s2_red s2_emerald s2_neon"), FOLK("Muzică populară", 3, 1f, 0.95f, 8, "s2_red s2_emerald s2_warm"),
    LOUNGE("Lounge", -12, 0.55f, 0.6f, 16, "s2_warm s2_deep s2_turquoise"), CINEMATIC("Cinematic", -4, 0.6f, 0.8f, 16, "s2_deep s2_arctic s2_ice"), CHRISTMAS("Crăciun", -6, 0.7f, 0.75f, 16, "s2_crimson s2_emerald s2_warm s2_arctic"),
    ROMANTIC("Romantic", -12, 0.5f, 0.55f, 16, "s2_warm s2_sunset s2_deep");
    companion object { fun byId(id: String) = entries.firstOrNull { it.name == id } ?: AUTO }
}

/** The controls of Super Sync 2.0: seven sliders 0..100, the kind of music, and what only somebody who measures will touch. */
@Serializable
data class Sync2Settings(
    val intensity: Int = 60, val bass: Int = 55, val movement: Int = 50, val diversity: Int = 65, val colour: Int = 55, val drop: Int = 65, val complexity: Int = 50,
    /** How often the beams of the heads open up and flash on the beat in strong passages; at a great drop they are white. 0 = never. */
    val white: Int = 50,
    /** How bright a white beam may get: open and white it is stronger than the whole wall. 0..100, see [whiteLight]. */
    val headsWhite: Int = 60,
    /** Great drops in white. Off since 5.4: it is by far the strongest light in the room, and without it the drop belongs to the panels, in their colours. */
    val whiteDrop: Boolean = false,
    /** The same for a coloured one, see [colourLight]: all its light is in one spot, so even a red beam takes the eyes away from the panels. */
    val headsColour: Int = 75,
    /** How bright the heads are while they rest and only the flower in their beam turns, see [restLight]. */
    val headsRest: Int = 60,
    /** How much the heads move while the show follows the music by itself. Up to about 35: small round figures without haste, the light carries the rhythm and only a drop opens them for some beats; 100: through the whole room, as fast as the motors can. */
    val headsMove: Int = 35,
    /** Nobody has to choose a style: the show follows the music from quiet to everything there is; the sliders count only without it. */
    val auto: Boolean = true,
    val preset: String = "BALANCED", val genre: String = "AUTO",
    /** The light is asked for this much ahead of the beat that is expected (never of one that is not). An estimate until it is measured with a film. */
    val audioOffsetMs: Int = 30,
    /** The motors are given their way this much earlier. An estimate as well. */
    val motionOffsetMs: Int = 80,
    /** One clock and one picture for panels and heads (since 4.9); false = the way it was up to 4.8. */
    val oneClock: Boolean = true,
    /** The evening begins gently, is at its greatest around midnight and ends warm ([Evening]). */
    val evening: Boolean = true,
    val beatPrediction: Boolean = true, val beatConfidence: Int = 35, val motionSmoothing: Int = 50,
    /** The layers and the voice of [AiStage]; without them it is Super Sync 2.0. */
    val ai: AiSettings = AiSettings(),
) {
    /** What the sliders would be for music of this strength, [w] 0..1. */
    fun following(w: Float): Sync2Settings { fun m(a: Int, b: Int) = (a + (b - a) * w.coerceIn(0f, 1f)).toInt()
        return copy(intensity = m(46, 100), bass = m(38, 90), movement = m(22, 100), diversity = m(60, 85), colour = m(40, 80), drop = 100, complexity = m(32, 80), white = m(0, 80)) }
    /** The eye measures in ratios: from a tenth of the light over two fifths (where it starts) to all of it. */
    val whiteLight: Float get() = 10f.pow(headsWhite / 100f - 1f)
    val colourLight: Float get() = 10f.pow(0.3f * (headsColour / 100f - 1f))
    /** 1 at sixty, a quarter at nothing; at a hundred 1.7, which is still less than the strokes of a strong passage. */
    val restLight: Float get() = headsRest.coerceIn(0, 100).let { if (it > 60) 1f + (it - 60) / 40f * 0.7f else 10f.pow(it / 100f - 0.6f) }
    fun checked() = copy(ai = ai.checked(), intensity = intensity.coerceIn(0, 100), bass = bass.coerceIn(0, 100), movement = movement.coerceIn(0, 100), diversity = diversity.coerceIn(0, 100), colour = colour.coerceIn(0, 100), drop = drop.coerceIn(0, 100), complexity = complexity.coerceIn(0, 100), white = white.coerceIn(0, 100), headsWhite = headsWhite.coerceIn(0, 100), headsColour = headsColour.coerceIn(0, 100), headsRest = headsRest.coerceIn(0, 100), headsMove = headsMove.coerceIn(0, 100),
        audioOffsetMs = audioOffsetMs.coerceIn(0, 150), motionOffsetMs = motionOffsetMs.coerceIn(0, 300), beatConfidence = beatConfidence.coerceIn(0, 100), motionSmoothing = motionSmoothing.coerceIn(0, 100))
}

enum class Sync2Preset(val label: String, val hint: String, private val v: IntArray) {          // intensity, bass, movement, diversity, colour, drop, complexity, white
    CHILL("Chill", "Lent și cald, capetele abia se mișcă", intArrayOf(32, 25, 20, 45, 30, 20, 25, 0)), ELEGANT("Elegant", "Mișcări lungi, puține culori", intArrayOf(45, 40, 35, 50, 35, 45, 35, 20)),
    BALANCED("Echilibrat", "Pentru orice petrecere în living", intArrayOf(60, 55, 50, 65, 55, 65, 50, 50)), CLUB("Club", "Bas puternic, capete rapide", intArrayOf(78, 75, 72, 75, 65, 82, 65, 65)),
    FESTIVAL("Festival", "Tot ce se poate, dropuri mari", intArrayOf(95, 88, 90, 90, 85, 100, 85, 80)), CUSTOM("Al tău", "Cum ai pus tu cursoarele", IntArray(0));
    fun apply(s: Sync2Settings) = if (v.isEmpty()) s.copy(auto = false, preset = name) else s.copy(auto = false, intensity = v[0], bass = v[1], movement = v[2], diversity = v[3], colour = v[4], drop = v[5], complexity = v[6], white = v[7], preset = name)
}

// ------------------------------------------------------------------------------ colours

/** Two colours that belong together and a third for the small things: 60 / 30 / 10 of the light. */
class LightPalette(val id: String, val name: String, val main: Int, val second: Int, val accent: Int, val heat: Float, val from: Int, val to: Int, val all: Boolean = false) {
    /** As the effects take it: a ring on which the main colour has six tenths of the way; with [all] the whole circle. */
    val wall = Palette(id, name, if (all) IntArray(13) { val c = FloatArray(3); hsv((it % 12) / 12f, 1f, 1f, c); rgbInt(c) } else intArrayOf(main, main, main, second, second, second, main, main, accent, main), true)
    companion object {
        // every part of the circle is there, for the quiet as for the strong: a red lava lamp is as good as a blue one
        val ALL = listOf(
            LightPalette("s2_ice", "Albastru de gheață și alb", 0x1E90FF, 0x58D0FF, 0xECF6FF, -1f, 5, 85), LightPalette("s2_violet", "Violet și cyan", 0x7A00FF, 0x00D8FF, 0xFF30E0, -0.3f, 12, 100),
            LightPalette("s2_red", "Roșu și chihlimbar", 0xFF1000, 0xFF8A00, 0xFFD890, 1f, 5, 100), LightPalette("s2_magenta", "Albastru electric și magenta", 0x0030FF, 0xFF00B8, 0x00D0FF, -0.4f, 30, 100),
            LightPalette("s2_emerald", "Smarald și auriu", 0x00C850, 0xFFB000, 0xE0FFD0, 0.2f, 8, 100), LightPalette("s2_deep", "Albastru adânc și mov", 0x0818E0, 0x7000E0, 0x00A0FF, -0.8f, 0, 70),
            LightPalette("s2_warm", "Alb cald și chihlimbar", 0xFFB468, 0xFF7E10, 0xFFECD0, 1f, 0, 48), LightPalette("s2_crimson", "Carmin și alb", 0xE80028, 0xFF3C5A, 0xFFE8E0, 0.8f, 20, 100),
            LightPalette("s2_turquoise", "Turcoaz și albastru", 0x00D8B0, 0x0058FF, 0xB0FFF0, -0.7f, 5, 85), LightPalette("s2_sunset", "Apus portocaliu și roz", 0xFF5200, 0xFF2080, 0xFFC040, 0.9f, 5, 100),
            LightPalette("s2_arctic", "Alb arctic și albastru", 0x64B8FF, 0x0048FF, 0xFFFFFF, -0.9f, 30, 100), LightPalette("s2_neon", "Roz neon și violet", 0xFF1090, 0x8000FF, 0x00E0FF, 0.3f, 25, 100),
            LightPalette("s2_gold", "Galben și portocaliu", 0xFFC000, 0xFF5A00, 0xFFF0B0, 0.8f, 5, 100), LightPalette("s2_lime", "Verde lime și galben", 0x70FF00, 0xFFD000, 0xF0FFC0, 0.3f, 25, 100),
            LightPalette("s2_fire", "Roșu și albastru", 0xFF1400, 0x0048FF, 0xFFE0E0, 0.3f, 35, 100), LightPalette("s2_orange", "Portocaliu și azur", 0xFF6A00, 0x0080FF, 0xFFE0B0, 0.4f, 8, 100),
            LightPalette("s2_rose", "Roz și galben", 0xFF2878, 0xFFC400, 0xFFE4F0, 0.6f, 5, 100), LightPalette("s2_forest", "Verde și cyan", 0x00E838, 0x00B8FF, 0xE0FFE8, -0.3f, 15, 100),
            LightPalette("s2_flag", "Roșu, galben și albastru", 0xFF1818, 0xFFC800, 0x0050FF, 0.5f, 25, 100), LightPalette("s2_all", "Toate culorile", 0xFF2000, 0x0070FF, 0xFFFFFF, 0f, 0, 100, true),
        )
        /** For the elegant party: two colours that lie opposite each other on the circle. */
        val PARTY = listOf(
            LightPalette("pt_night", "Albastru și chihlimbar", 0x0A3CFF, 0xFF8A00, 0x70A0FF, 0f, 0, 100), LightPalette("pt_violet", "Violet și auriu", 0x6A00FF, 0xFFC800, 0xB080FF, 0f, 0, 100),
            LightPalette("pt_sea", "Turcoaz și coral", 0x00D8C0, 0xFF4020, 0x90FFF0, 0f, 0, 100), LightPalette("pt_rose", "Magenta și smarald", 0xFF0090, 0x00E070, 0xFF90D0, 0f, 0, 100),
            LightPalette("pt_sky", "Azur și roșu", 0x00A8FF, 0xFF2A00, 0x90D8FF, 0f, 0, 100), LightPalette("pt_amber", "Chihlimbar și albastru", 0xFF8A00, 0x0A3CFF, 0xFFD090, 0f, 0, 100),
            LightPalette("pt_wine", "Purpuriu și verde", 0xB400FF, 0x40E830, 0xE0A0FF, 0f, 0, 100), LightPalette("pt_ruby", "Rubiniu și turcoaz", 0xFF1040, 0x00D8C0, 0xFF90A0, 0f, 0, 100),
        )
        fun byId(id: String) = ALL.firstOrNull { it.id == id } ?: PARTY.firstOrNull { it.id == id }
        /** Which sixth of the circle: red, orange and yellow, green, cyan, blue, violet and pink; -1 = white. */
        fun part(rgb: Int): Int { val c = floatArrayOf((rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f); if (satOf(c) < 0.45f) return -1; val h = hueOf(c) * 360f; return when { h < 16f || h >= 346f -> 0; h < 72f -> 1; h < 160f -> 2; h < 200f -> 3; h < 255f -> 4; else -> 5 } }
    }
}

/** How bright a colour looks on the wall at the same level: blue needs more, amber less. */
fun looksBright(rgb: Int): Float = (0.30f * (rgb shr 16 and 255) + 0.59f * (rgb shr 8 and 255) + 0.11f * (rgb and 255)) / 255f
/** What a colour is multiplied with so that a blue evening is not a dark one. */
fun eyeGain(rgb: Int): Float = (0.46f / (0.16f + looksBright(rgb))).coerceIn(0.78f, 1.25f)

/**
 * How much of its light a beam may give through a filter of this colour.  On a film of the room (December 2026) the same stroke lit it, as the eye
 * sees it, 0.05 in red, blue and violet, 0.13 in green, 0.16 in orange and yellow and 0.35 in turquoise: what lets more through is held back.
 */
fun filterLight(rgb: Int): Float {
    val r = (rgb shr 16 and 255) / 255f; val g = (rgb shr 8 and 255) / 255f; val b = (rgb and 255) / 255f; val top = max(r, max(g, b)); val low = min(r, min(g, b)); val d = top - low
    if (d < 0.02f) return FILTER_WHITE
    val hue = 60f * (if (top == r) ((g - b) / d + 6f) % 6f else if (top == g) (b - r) / d + 2f else (r - g) / d + 4f)
    var i = 0; while (i < FILTER_HUE.size - 2 && hue > FILTER_HUE[i + 1]) i++
    val u = ((hue - FILTER_HUE[i]) / (FILTER_HUE[i + 1] - FILTER_HUE[i])).coerceIn(0f, 1f); val k = FILTER_LIGHT[i] + (FILTER_LIGHT[i + 1] - FILTER_LIGHT[i]) * u
    return FILTER_WHITE + (k - FILTER_WHITE) * smoothstep(0f, 0.5f, d / top)
}
private const val FILTER_WHITE = 0.6f
private val FILTER_HUE = floatArrayOf(0f, 15f, 32f, 55f, 90f, 135f, 165f, 180f, 195f, 210f, 225f, 360f)
private val FILTER_LIGHT = floatArrayOf(1f, 1f, 0.9f, 0.6f, 0.7f, 0.85f, 0.6f, 0.45f, 0.45f, 0.7f, 1f, 1f)

/** What the colour wheel can really show of a colour, 0 = something else, 1 = that very one; white filters nobody has named count as white. */
fun wheelFit(wheel: List<WheelSlot>, rgb: Int): Float {
    if (wheel.isEmpty()) return 1f
    val c = wheel[FixtureDmx.nearest(wheel, rgb)].rgb; val d = abs((c shr 16 and 255) - (rgb shr 16 and 255)) + abs((c shr 8 and 255) - (rgb shr 8 and 255)) + abs((c and 255) - (rgb and 255))
    return (1f - d / 420f).coerceIn(0f, 1f)
}

/**
 * 0..1: whether the main colours of the two are one and the same on the wall.  Names do not say it: red, crimson and the orange of a sunset are all red there,
 * and cyan, blue and violet lie nearer to each other than the circle says.
 */
fun looksLike(a: LightPalette, b: LightPalette): Float {
    if (a.all || b.all) return if (a.all && b.all) 1f else 0f
    fun hue(rgb: Int) = 360f * hueOf(floatArrayOf((rgb shr 16 and 255) / 255f, (rgb shr 8 and 255) / 255f, (rgb and 255) / 255f))
    val x = hue(a.main); val y = hue(b.main); val d = abs(x - y).let { min(it, 360f - it) }
    return smoothstep(62f, 38f, if (x in 160f..285f && y in 160f..285f) 0.6f * d else d)
}

/** Chooses the colours of a passage: they stay for a phrase or more, their temperature goes with the music, and none comes back soon. */
class ColourDirector(seed: Long) {
    private val rng = java.util.Random(seed)
    var now = LightPalette.ALL[rng.nextInt(LightPalette.ALL.size)]; private set
    /** How much of each sixth of the circle there has been lately: what has not been seen is owed. */
    private val had = FloatArray(6)
    private var last: LightPalette? = null
    /** 0..1: the evening comes to its end, and the colours get warm. */
    var warm = 0f
    /** Who wears what in this phrase: 0 = wall and beam alike, 1 = the beam in the second colour, 2 = the ring against both. */
    var roles = 0; private set
    /** [kept] = colours that are saved for a part of the song to come, so that they are something new there. */
    fun choose(energy: Int, section: Section, genre: ShowGenre, colour: Int, memory: VisualMemory, t: Float, taste: Taste, kept: LightPalette? = null): LightPalette {
        val wants = when { section == Section.DROP || section == Section.PEAK -> 0.3f; section.calm -> -0.4f; energy > 75 -> 0.4f; else -> 0f }
        val liked = genre.colours.split(' ')
        val points = LightPalette.ALL.filter { it.id != now.id }.map { p ->
            var s = 10f - max(0, max(p.from - energy, energy - p.to)) * 0.6f + (if (p.id in liked) 5f else 0f) - 1.2f * abs(p.heat - wants) + 5f * warm * p.heat - 6f * (if (p.all) had.average().toFloat() else owned(p)) - again(p) - 9f * memory.colours.recent(p.id, t, 240f) + 4f * taste.of("c:" + p.id)
            // few colours: neighbours of the last one; many: rather something else
            val far = abs(hueOf(floatArrayOf((p.main shr 16 and 255) / 255f, (p.main shr 8 and 255) / 255f, (p.main and 255) / 255f)) - hueOf(floatArrayOf((now.main shr 16 and 255) / 255f, (now.main shr 8 and 255) / 255f, (now.main and 255) / 255f))).let { min(it, 1f - it) } * 2f
            s += (colour - 45) / 100f * 6f * far; p to s }
        last = now; now = pick(points.filter { colour < 25 || (it.first.all && !now.all || looksLike(it.first, now) < 0.5f) && (kept == null || looksLike(it.first, kept) < 0.5f) }.ifEmpty { points }, 1.8f, rng); count()
        roles = if (colour < 25) 0 else (roles + 1 + rng.nextInt(2)) % 3
        return now
    }
    /** These colours come back. */
    fun back(p: LightPalette) { last = now; now = p; count() }
    private fun count() { for (i in had.indices) had[i] *= 0.72f; if (now.all) for (i in had.indices) had[i] += 0.17f else { LightPalette.part(now.main).let { if (it >= 0) had[it] += 0.6f }; LightPalette.part(now.second).let { if (it >= 0) had[it] += 0.4f } } }
    private fun owned(p: LightPalette): Float = (LightPalette.part(p.main).let { if (it < 0) 0.3f else 0.6f * had[it] } + LightPalette.part(p.second).let { if (it < 0) 0.2f else 0.4f * had[it] })
    /** Ice, deep and arctic are three names for a blue evening: the next colour is another one, and not that of the last but one either. */
    private fun again(p: LightPalette): Float = if (p.all) 0f else 9f * looksLike(p, now) + 3f * (last?.let { looksLike(p, it) } ?: 0f)
    fun turnRoles() { roles = (roles + 1) % 3 }
}

/** One of the best, the better the likelier: never simply the first. */
internal fun <T> pick(points: List<Pair<T, Float>>, soft: Float, rng: java.util.Random): T {
    val top = points.maxOf { it.second }; val w = points.map { kotlin.math.exp((it.second - top) / soft) }; var x = rng.nextFloat() * w.sum()
    for ((i, p) in points.withIndex()) { x -= w[i]; if (x <= 0f) return p.first }
    return points.maxByOrNull { it.second }!!.first
}

// ------------------------------------------------------------------------------ taste

enum class Feedback(val label: String) { LIKE("👍 Îmi place"), DISLIKE("👎 Nu-mi place"), MORE_LIKE_THIS("➕ Mai mult așa"), LESS_MOVEMENT("Mai puțină mișcare"), MORE_BASS("Mai mult pe bas"), MORE_DIVERSITY("Mai multă varietate"), TOO_AGGRESSIVE("Prea agresiv"), TOO_MONOTONOUS("Prea monoton") }

/** What the owner liked, kept on the phone only: small weights that move slowly and never touch a limit of safety. */
@Serializable
data class Taste(val w: Map<String, Float> = emptyMap(), val move: Float = 0f, val bass: Float = 0f, val variety: Float = 0f, val soft: Float = 0f, val votes: Int = 0) {
    fun of(key: String): Float = w[key] ?: 0f
    /** [on] = what is running: "e:effect", "f:FAMILY", "a:ACCENT", "h:MOVE", "c:palette", "d:DROP". */
    fun after(f: Feedback, on: List<String>): Taste {
        fun push(by: Float, keys: List<String> = on): Map<String, Float> { val n = HashMap(w); for (k in keys) { val was = n[k] ?: 0f; val step = by * (if (k.startsWith("f:")) 0.35f else 1f); n[k] = (was + step * (1f - abs(was))).coerceIn(-1f, 1f) }; return n }
        fun step(v: Float, by: Float) = (v + by * (1f - 0.5f * abs(v))).coerceIn(-1f, 1f)
        val n = copy(votes = votes + 1)
        return when (f) {
            Feedback.LIKE -> n.copy(w = push(0.25f)); Feedback.DISLIKE -> n.copy(w = push(-0.35f)); Feedback.MORE_LIKE_THIS -> n.copy(w = push(0.45f))
            Feedback.LESS_MOVEMENT -> n.copy(move = step(move, -0.25f), w = push(-0.15f, on.filter { it.startsWith("h:") })); Feedback.MORE_BASS -> n.copy(bass = step(bass, 0.25f)); Feedback.MORE_DIVERSITY -> n.copy(variety = step(variety, 0.3f))
            Feedback.TOO_AGGRESSIVE -> n.copy(soft = step(soft, 0.3f), bass = step(bass, -0.12f), move = step(move, -0.12f)); Feedback.TOO_MONOTONOUS -> n.copy(variety = step(variety, 0.35f), soft = step(soft, -0.1f), w = push(-0.2f, on.filter { it.startsWith("e:") || it.startsWith("h:") }))
        }
    }
}

// ------------------------------------------------------------------------------ what has been seen

/** The last things of one kind, with their time. */
class Seen(private val keep: Int) {
    val ids = ArrayDeque<String>(); private val at = ArrayDeque<Float>()
    fun add(id: String, t: Float) { ids.addLast(id); at.addLast(t); if (ids.size > keep) { ids.removeFirst(); at.removeFirst() } }
    /** 1 = just now, 0 = not within [span] seconds. */
    fun recent(id: String, t: Float, span: Float): Float { var best = 0f; for (i in ids.indices) if (ids[i] == id) best = max(best, 1f - (t - at[i]) / span); return best.coerceIn(0f, 1f) }
    /** 0 = always something else, 1 = always the same. */
    fun sameness(): Float { val n = ids.size; if (n < 3) return 0f; val most = ids.groupingBy { it }.eachCount(); val pairs = most.values.sumOf { it * (it - 1) }; return pairs.toFloat() / (n * (n - 1)) }
    fun clear() { ids.clear(); at.clear() }
}

/** Remembers what the eye has had: whole pictures, strokes, movements, colours, directions. */
class VisualMemory {
    val effects = Seen(10); val accents = Seen(20); val moves = Seen(10); val colours = Seen(8); val flows = Seen(10); val drops = Seen(5)
    private val plays = HashMap<String, Int>()
    fun play(c: EffectCard, t: Float) { effects.add(c.effectId, t); flows.add(c.motionDirection.name, t); plays[c.effectId] = (plays[c.effectId] ?: 0) + 1; total++ }
    fun plays(id: String) = plays[id] ?: 0
    private var total = 0
    /** How much more often than the others an effect has been on this evening; below 0: it is owed one. */
    fun ahead(id: String): Float = plays(id) - total.toFloat() / EffectCatalog.automatic.size
    /** How much this effect looks like what has been on in the last two minutes, 0..1. */
    fun likeness(c: EffectCard, t: Float): Float { var best = 0f; val n = effects.ids.size; for ((i, id) in effects.ids.withIndex()) { val age = (n - 1 - i) / 10f; best = max(best, c.likeness(EffectCatalog.of(id)) * (1f - 0.6f * age) * (0.45f + 0.55f * effects.recent(id, t, 180f))) }; return best }
    /** Visual repetition, 0 = always new .. 100 = always the same, and what it is made of. */
    fun aspects(): Map<String, Int> {
        val ids = effects.ids.toList(); var like = 0f; var n = 0; for (i in 1 until ids.size) for (j in max(0, i - 3) until i) { like += EffectCatalog.of(ids[i]).likeness(EffectCatalog.of(ids[j])); n++ }
        fun p(v: Float) = (100f * v).toInt().coerceIn(0, 100)
        return linkedMapOf("efecte" to p(if (n == 0) 0f else like / n), "accente" to p(accents.sameness()), "mișcări" to p(moves.sameness()), "culori" to p(colours.sameness()), "direcții" to p(flows.sameness()))
    }
    val score: Int get() = aspects().let { a -> (0.35f * a["efecte"]!! + 0.2f * a["accente"]!! + 0.25f * a["mișcări"]!! + 0.1f * a["culori"]!! + 0.1f * a["direcții"]!!).toInt() }
    fun reset() { effects.clear(); accents.clear(); moves.clear(); colours.clear(); flows.clear(); drops.clear() }
}

/** How much light the eyes have had lately; a room of sixteen people is not a festival. */
class VisualBudget {
    private val s = FloatArray(WINDOWS.size); private var seen = 0f
    fun step(dt: Float, light: Float) { seen += dt; for (i in s.indices) s[i] += (light - s[i]) * min(1f, dt / min(WINDOWS[i], max(1f, seen))) }
    fun mean(w: Int) = s[w]
    /** 1 = as asked, less when the last half minute was brighter than [allowed] for this music. */
    fun scale(allowed: Float): Float = (allowed / max(0.02f, max(s[2], 0.9f * s[3]))).coerceIn(0.72f, 1f)
    /** 0..100: how much of the budget of the last half minute is used. */
    fun used(allowed: Float): Int = (100f * s[2] / max(0.02f, allowed)).toInt().coerceIn(0, 200)
    fun reset() { s.fill(0f); seen = 0f }
    companion object { val WINDOWS = floatArrayOf(5f, 15f, 30f, 60f) }
}

// ------------------------------------------------------------------------------ the choice

/** What is needed now. */
class Need(val energy: Int, val section: Section, val bpm: Float, val event: BassEvent?, val pulse: Float, val move: HeadMove?, val genre: ShowGenre, val settings: Sync2Settings, val t: Float, val strobeOk: Boolean, val forDrop: Boolean = false, val likes: Set<Flow> = emptySet(), val bar: Int = 0, val slow: Float = 0f, val force: Float = 1f - slow)

class Choice(val card: EffectCard, val score: Float, val parts: List<Pair<String, Float>>, val of: Int)

/** Pulses that breathe rather than strike, and pictures of other families that belong to a club: what a soft song may and may not have. */
private val TENDER = setOf("breath", "heartbeat", "heart_pulse", "vertical_pulse", "music_pulse")
private val LOUD = setOf("winamp_bars", "winamp_fire", "lasers", "laser_show", "stage_beams", "bass_explosion", "supernova", "fireworks", "kick_columns", "beat_sweep", "confetti", "streamers")

/** Weighs every effect of the catalog for this very moment, 0..100, and takes one of the best – not always the first. */
class EffectSelector(seed: Long) {
    private val rng = java.util.Random(seed)
    private val lastBar = HashMap<String, Int>()

    fun score(c: EffectCard, n: Need, memory: VisualMemory, taste: Taste): List<Pair<String, Float>> {
        val far = abs(n.energy - c.optimalEnergy); val half = max(12, (c.maximumEnergy - c.minimumEnergy) / 2)
        val variety = (n.settings.diversity / 100f + 0.25f * taste.variety).coerceIn(0f, 1f)
        val section = if (n.section in c.suitableMusicSections) 1f else if (n.section == Section.SOLO || n.section == Section.PRE_DROP || n.section == Section.BRIDGE) 0.5f else 0.15f
        val tempo = if (n.bpm <= 0f) 0.6f else { val b = if (n.bpm in c.minimumBPM.toFloat()..c.maximumBPM.toFloat()) 1f else 0.4f; b * (1f - 0.5f * abs(c.motionSpeed / 100f - (0.15f + 0.75f * n.energy / 100f) * (1f - 0.6f * n.slow)).coerceAtMost(1f)) }
        val answer = 0.6f * (1f - abs(c.beatAnswer / 100f - 0.75f * n.pulse).coerceIn(0f, 1f)) + 0.4f * (if (n.event == null) 0.5f else if (n.event in c.suitableAudioEvents) 1f else 0f)
        // everything can wear the colours of the evening; what was drawn in two tones wears them best
        val colour = (if (c.obeysPalette) 1f else 0.6f) * when (c.colorBehavior) { ColourUse.MONO, ColourUse.DUO -> 1f; ColourUse.MULTI -> 0.9f; ColourUse.PALE -> 0.7f; ColourUse.RAINBOW -> 0.75f }
        val heads = if (n.move == null || n.move in c.compatibleMovingHeadPatterns) 1f else 0.25f
        val like = memory.likeness(c, n.t); val since = n.bar - (lastBar[c.effectId] ?: -9999)
        val out = arrayListOf("energie" to 20f * max(0f, 1f - far.toFloat() / half), "parte" to 15f * section, "tempo" to 10f * tempo, "bas" to 15f * answer, "culoare" to 10f * colour, "capete" to 10f * heads, "noutate" to 10f * (1f - like),
            "gen" to (if (n.genre == ShowGenre.AUTO) 3f else if (n.genre in c.suitableGenres) 5f else 0f), "preferință" to 2.5f + 2.5f * (0.7f * taste.of("e:" + c.effectId) + 0.3f * taste.of("f:" + c.effectFamily.name)))
        var minus = 0f
        if (memory.effects.ids.lastOrNull() == c.effectId) minus += 60f
        minus += 45f * memory.effects.recent(c.effectId, n.t, 120f + 240f * variety).let { if (it > 0f) 0.4f + 0.6f * it else 0f }
        if (since < c.cooldown) minus += 18f * (1f - since.toFloat() / c.cooldown)
        minus += 12f * variety * max(0f, like - 0.55f) / 0.45f
        minus += 0.12f * max(0, abs(c.visualComplexity - (20 + 7 * n.settings.complexity / 10)) - 30)
        if (c.flashes > 3 && !n.strobeOk) minus += 6f; if (c.performanceCost > 350) minus += 8f; if (c.brightness > 60 && n.energy < 45) minus += 6f
        if (minus > 0f) out += "repetare" to -minus
        // the picture moves as the rhythm does: a strolling one for a voice and a piano, a quick one for a full drum
        out += "ritm" to 14f * (1f - abs(c.motionSpeed - (12f + 76f * n.force)) / 45f).coerceAtLeast(-0.6f)
        // and it is as full: a plain one alone with a voice, a rich one when everything plays
        out += "detaliu" to 6f * (1f - abs(c.visualComplexity - (24f + 46f * (0.65f * n.force + 0.35f * n.energy / 100f))) / 40f).coerceAtLeast(-0.6f)
        // a slow song wants what moves slowly and does not jump, however loud it is
        if (n.slow > 0.05f) { val hasty = 0.6f * max(0, c.motionSpeed - 35) + 0.25f * max(0, c.swing - 45); if (hasty > 0f) out += "prea alert" to -n.slow * hasty
            if (c.effectFamily == EffectFamily.BLOCKS || c.effectFamily == EffectFamily.PULSE && c.effectId !in TENDER || c.effectId in LOUD) out += "de club" to -24f * n.slow }
        // what has hardly been seen this evening gets its chance, as long as it fits
        val often = memory.ahead(c.effectId); val rare = (-6f * variety * often - 4f * variety * max(0f, often - 2f).pow(2)).coerceIn(-34f, 8f) + 4f * variety * (if (memory.plays(c.effectId) == 0) 1f else 0f); if (abs(rare) > 0.3f) out += (if (rare > 0f) "rar folosit" else "des folosit") to rare
        if (n.forDrop) out += "drop" to (if (c.canBeDropEffect) 14f else -6f)
        if (n.likes.isNotEmpty()) out += "direcție" to (if (c.motionDirection in n.likes) 8f else 0f)
        return out
    }

    /** Safety and the hardware first, the taste last. */
    fun allowed(c: EffectCard, n: Need): Boolean = c.canBeBaseEffect && (!Effects.info(c.effectId).strobe || n.strobeOk) && (c.occasion.isEmpty() || c.occasion == "Crăciun" && n.genre == ShowGenre.CHRISTMAS) && n.energy in c.minimumEnergy - 4..c.maximumEnergy + 4

    fun choose(n: Need, memory: VisualMemory, taste: Taste): Choice {
        val all = EffectCatalog.automatic.filter { allowed(it, n) }.ifEmpty { EffectCatalog.automatic.filter { it.occasion.isEmpty() } }
        val scored = all.map { c -> val p = score(c, n, memory, taste); Choice(c, p.sumOf { it.second.toDouble() }.toFloat(), p, all.size) }.sortedByDescending { it.score }
        val variety = (n.settings.diversity / 100f + 0.25f * taste.variety).coerceIn(0f, 1f)
        val best = scored.take(4 + (10 * variety).toInt()); val c = pick(best.map { it to it.score }, 1.6f + 3.4f * variety, rng)
        lastBar[c.card.effectId] = n.bar
        return Choice(c.card, c.score.coerceIn(0f, 100f), c.parts, c.of)
    }
    fun reset() = lastBar.clear()
}

/**
 * How long the light is on its way from the loudspeaker, added up from what is known (block of sound, frames a second) and
 * what is only assumed (buffers of the phone, Wi-Fi, motors).  An estimate for the screen; the truth is on a film.
 */
object LatencyGuess {
    private const val HOP = 512f / 44.1f; private const val PHONE = 25f; private const val WINDOW = 15f; private const val FRAME = 8f; private const val WIFI = 6f; private const val DMX_FRAME = 23f; const val MOTOR = 80f
    /** Light that answers a sound nobody could expect. */
    fun wall(ledFps: Int) = (HOP + PHONE + WINDOW + FRAME + 500f / ledFps.coerceAtLeast(1) + WIFI).toInt()
    fun heads(dmxFps: Int) = (HOP + PHONE + WINDOW + FRAME + 500f / dmxFps.coerceAtLeast(1) + WIFI + DMX_FRAME).toInt()
    /** What is left of it on a beat that is expected: the light leaves [lead] milliseconds before it. The clock itself runs late by what the ear needs. */
    fun expected(all: Int, lead: Int) = all - lead
}
