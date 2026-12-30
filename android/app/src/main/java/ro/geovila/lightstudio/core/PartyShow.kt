package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The party for a whole evening: a lounge that becomes a club when the music does, without tiring anybody.
 *
 *  - the panels carry it: one wave at a time travels over both of them in two opposite colours, as fast and as rich as this part of the song;
 *  - the heads stand behind it at a tenth to a fifth of their light, in small round figures on the ceiling, and swell softly with the bass;
 *  - the two talk: whose turn it is answers the bass, the other one waits ([Talk]), so the room never jumps as a whole;
 *  - after a minute of strong light come four bars to breathe.
 *
 * It hears nothing by itself: [SuperSync2] tells it the time, the strokes and the part of the song, and asks it for the light.
 */
class PartyShow(private val g: Geometry, seed: Long = 5) {
    /** What travels over the panels.  [round] = it goes from one panel to the other. */
    enum class Wave(val label: String, val round: Boolean) {
        RIVER("Val peste ambele panouri", true), RIVER_BACK("Val înapoi peste panouri", true), FROM_FIRE("Val dinspre șemineu", false), TO_FIRE("Val spre șemineu", false), HANDOVER("Lumina trece dintr-un panou în celălalt", true), DIAGONAL("Val pe diagonală", true),
        RISING("Val care urcă", false), CROSSING("Două valuri care se întâlnesc", true), TIDE("Maree", true), ORBIT("Rotire în jurul șemineului", true), RIBBONS("Panglici împletite", true)
    }
    /** Who answers the bass. */
    enum class Talk(val label: String) {
        WALL("panourile duc ritmul"), CALL("o măsură panourile, una capetele"), TURNS("panourile pe 1 și 3, capetele pe 2 și 4"), ARRIVAL("capetele răspund când ajunge valul la margine"), HEADS("capetele respiră, panourile curg")
    }
    private val rng = java.util.Random(seed); private val n = NUM_PROFILES * g.rows
    /** 0..1: lounge .. club, without haste: the light, the pace and the richness of everything follow it. */
    var club = 0.3f; private set
    /** 0..1: how much of the room is breathing now. */
    var air = 0f; private set
    var wave = Wave.RIVER; private set; var talk = Talk.WALL; private set
    var palette: LightPalette = LightPalette.PARTY[rng.nextInt(LightPalette.PARTY.size)]; private set
    /** How bright the two heads want to be (left, right), 0..1 between their rest and their swell. */
    val beam = FloatArray(2)
    /** For the tests and the record: how many times each of them has answered, and how often it was time to breathe. */
    var wallSaid = 0; private set; var headsSaid = 0; private set; var pauses = 0; private set
    private var before = Wave.RIVER; private var swap = 1f; private var many = 1f; private var manyWas = 1f
    private var flow = 0f; private var period = 16f; private var walkWas = Float.NaN
    private var wallAmp = 0f; private var wallAge = 9f; private var wallEnv = 0f; private val amp = FloatArray(2); private val age = FloatArray(2) { 9f }; private var sinceBass = 9f; private var count = 0
    private val high = BooleanArray(2); private val armed = FloatArray(2)
    private var bars = 0; private var waveBars = 0; private var talkBars = 0; private var airBars = 0; private var turnBars = 0; private var worn = 0f; private var tired = 0f; private var great = 99f; private var pending = false; private var part = Section.SILENCE; private var opening = 9f; private var sway = 0f; private var airT = 0f
    /** Who of the two heads wears the first colour; it changes with a phrase, in the dark moment of the wheels. */
    /** The wall keeps to one family of colours for a while and leaves the opposite one to the heads. */
    var contra = false
    var crossed = false; private set; private var dressBars = 0
    /** 0..1: how fast the pictures in the beams turn: with the music, and hardly while the room breathes. */
    val spin: Float get() = lerp(0.08f, 0.32f, club) * (1f - 0.5f * air)
    private var turned = 0f; private var turnTo = 0f; private var mean = 0.25f; private var trim = 1f; private var fresh = true
    private val main = FloatArray(3); private val second = FloatArray(3); private val tex = FloatArray(n); private val a = FloatArray(1); private val b = FloatArray(1)
    private val recentWaves = ArrayDeque<Wave>(); private val recentColours = ArrayDeque<String>()

    /** What the hour adds, -1..1, and how warm the colours should be, 0..1 ([Evening]). */
    var lift = 0f; var warm = 0f
    /** How the chorus looked the first time; so it comes back. */
    private class Sign(val palette: LightPalette, val wave: Wave, val talk: Talk)
    private var sign: Sign? = null; private var signs = 0; private var signAt = -999f; private var bigEnd = -999f; private var time = 0f; private var due: Wave? = null
    /** Another song. */
    fun forget() { sign = null; due = null }
    private fun chorus(drop: Boolean) {
        if (time - bigEnd < 10f) return          // it has only stopped for a moment
        val s = sign?.takeIf { signs < 5 && time - signAt < 200f }; signAt = time
        if (s == null) { colour(); next(); chat(); sign = Sign(palette, wave, talk); signs = 0 } else { palette = s.palette; worn = 0f; talk = s.talk; talkBars = 0; armed.fill(0f); signs++; if (drop) due = s.wave else if (wave != s.wave) turnTo(s.wave) }
        pending = drop && s != null
    }
    fun begin() { fresh = true; walkWas = Float.NaN; tired = 0f; air = 0f; airBars = 0; beam.fill(0f); trim = 1f }

    /**
     * [walk] = beats that never run backwards, [drive] 0..1 = how loud and how driven the music is now, [climb] = how far a crescendo has got, [word] = how strongly somebody sings,
     * [drop] = it has just come, [colours] = two colours picked by hand.
     */
    fun step(dt: Float, walk: Float, spb: Float, drive: Float, section: Section, climb: Float, word: Float, silent: Boolean, drop: Boolean, colours: LightPalette? = null) {
        time += dt; val quick = part != section; if (quick) { val was = part in BIG; part = section; if (was && section !in BIG) bigEnd = time; if (section in BIG && !was) chorus(drop) else if (section in BIG || section.calm || section == Section.VERSE || section == Section.BUILDUP) pending = true }
        val want = if (silent) 0f else when { section in BIG -> 0.42f + 0.6f * drive; section == Section.BUILDUP || section == Section.PRE_CHORUS || climb > 0.25f -> 0.45f + 0.2f * drive + 0.35f * climb; section == Section.PRE_DROP -> 0.45f; section.calm -> 0.32f * drive; section == Section.VERSE || section == Section.BRIDGE || section == Section.SOLO -> 0.08f + 0.5f * drive * drive; else -> 0.14f + 0.64f * drive }.let { it * (1f + 0.15f * lift) }.coerceIn(0f, 1f)
        if (fresh) club = want; club += (want - club) * min(1f, dt / (if (want > club) (if (drop || opening < 2f) 0.35f else 1.5f) else 2.8f))
        great = if (section in BIG) great + dt else 0f; opening = if (drop) 0f else opening + dt
        // so many beats a wave takes from one end to the other: the time runs on, only its pace changes
        val goal = (if (climb > 0.25f || section == Section.BUILDUP) (if (climb > 0.72f) 3f else if (climb > 0.4f) 4f else 8f) else if (club < 0.34f) 16f else if (club < 0.68f) 8f else 5.33f) * (1f + air)
        period += (goal - period) * min(1f, dt / 2.5f); val went = if (walkWas.isNaN()) 0f else (walk - walkWas).coerceIn(0f, 0.6f); walkWas = walk; flow += went / period
        swap = min(1f, swap + dt / 3.2f); turned += (turnTo - turned).coerceIn(-dt / 5f, dt / 5f); worn += dt
        // the eyes: strong light tires them, quiet passages give it back
        tired = if (section.calm || silent) max(0f, tired - 3f * dt) else tired + dt * smoothstep(0.25f, 0.6f, club); val rest = airBars > 0; air += ((if (rest) 1f else 0f) - air) * min(1f, dt / (if (rest) 0.8f else 1.3f))
        airT = if (rest) airT + dt else 0f; if (rest && (drop || climb > 0.35f || airT > BREATH_S)) { airBars = 0; tired = 0f; next(); chat() }
        if (drop) { wallAge = 0f; wallAmp = 1f; for (s in 0..1) { age[s] = 0f; amp[s] = 0.8f }; if (wave != Wave.FROM_FIRE) turnTo(Wave.FROM_FIRE); swap = max(swap, 0.55f) }
        wear(colours, dt)
        // ---- the wave has arrived at the end of a panel: its head takes the light over with the next stroke
        for (s in 0..1) { shape(wave, many, if (s == 0) 0 else NUM_PROFILES - 1, g.rows / 2); val v = a[0]; val up = if (high[s]) v > 0.45f else v > 0.8f; if (up && !high[s] && talk == Talk.ARRIVAL && !rest) armed[s] = 1.1f * spb; high[s] = up
            if (armed[s] > 0f) { armed[s] -= dt; if (armed[s] <= 0f) say(s, 0.7f) } }
        // ---- up within a tenth of a second and down within the beat: nothing switches
        sinceBass += dt; wallAge += dt; wallEnv = wallAmp * swell(wallAge, 0.075f, 0.42f * spb); sway += went / (if (club > 0.6f) 8f else 16f); val voice = if (silent) 0f else 0.14f * word
        // between the strokes the light wanders slowly from one head to the other
        for (s in 0..1) { age[s] += dt; val drift = if (silent) 0f else (0.12f + 0.20f * club) * crest(sway + 0.5f * s, 1.5f); val w = max(amp[s] * swell(age[s], 0.075f, 0.42f * spb), drift + voice) * (1f - air); beam[s] += (w - beam[s]).coerceIn(-4f * dt, 11f * dt) }
        fresh = false
    }
    private fun swell(t: Float, up: Float, down: Float) = if (t < up) smoothstep(0f, up, t) else exp(-(t - up) / max(0.12f, down))

    /** A stroke of the bass as strong as [f], nearest to beat [beat]; [sure] = the beats are known. */
    fun bass(f: Float, beat: Int, sure: Boolean, force: Float) {
        if (sinceBass < 0.27f || airBars > 0 || opening < 0.35f) return
        sinceBass = 0f; count++; val i = if (sure) beat else count; val k = Math.floorMod(i, 4); val odd = Math.floorMod(Math.floorDiv(i, 4), 2) == 1; val v = (0.65f + 0.35f * f.coerceIn(0f, 1f)) * (0.65f + 0.35f * force)
        // every stroke is one pulse of the whole room, panels and heads together; who has the word gives the greater light
        wallAmp = 0.65f * v; wallAge = 0f; for (s in 0..1) { amp[s] = 0.62f * v; age[s] = 0f }
        for (s in 0..1) if (armed[s] > 0f) { armed[s] = 0f; say(s, v); return }
        when (talk) {
            Talk.WALL -> { wall(if (k % 2 == 0) v else 0.5f * v); if (k == 0 && odd) { say(0, 0.55f * v); say(1, 0.55f * v) } }
            Talk.CALL -> if (!odd) wall(if (k % 2 == 0) v else 0.6f * v) else if (k == 0) say(0, v) else if (k == 2) say(1, v)
            Talk.TURNS -> if (k % 2 == 0) wall(v) else say(k / 2, v)
            Talk.ARRIVAL -> if (k % 2 == 0) wall(v)
            Talk.HEADS -> if (k == 0) say(0, v) else if (k == 2) say(1, v)
        }
    }
    private fun wall(v: Float) { wallAmp = if (wallAge == 0f) max(wallAmp, v) else v; wallAge = 0f; wallSaid++ }
    private fun say(s: Int, v: Float) { amp[s] = if (age[s] == 0f) max(amp[s], v) else v; age[s] = 0f; headsSaid++ }

    /** A bar has begun; [phrase] = and with it a phrase of four. */
    fun bar(phrase: Boolean) {
        bars++; waveBars++; talkBars++; turnBars++; dressBars++
        if (phrase && dressBars >= (if (club > 0.6f) 4 else 8)) { dressBars = 0; crossed = !crossed }
        if (airBars > 0) { if (--airBars == 0) { tired = 0f; next(); chat() }; return }
        if (!phrase) return
        // to breathe: never into a chorus that has just begun, nor into something that grows
        if (tired > TIRING_S && part != Section.BUILDUP && part != Section.PRE_DROP && part != Section.PRE_CHORUS && (great == 0f || great > 14f)) { airBars = 4; pauses++; return }
        if (worn > (if (part in BIG && great < 6f) 18f else WORN_S)) colour()
        if (pending || waveBars >= 8) { pending = false; next(); if (talkBars >= 8) chat() } else if (talkBars >= 8) chat() else if (turnBars >= 8) { turnBars = 0; turnTo = 1f - turnTo }
    }
    private fun next() { due?.let { due = null; if (it != wave) turnTo(it); return }; val l = Wave.entries.filter { it !in recentWaves && (club < 0.75f || it != Wave.TIDE) && (club > 0.4f || it != Wave.CROSSING) }; turnTo(l[rng.nextInt(l.size)]) }
    private fun turnTo(w: Wave) { before = wave; manyWas = many; wave = w; many = if (club > 0.62f) 1.6f else 1f; swap = 0f; waveBars = 0; recentWaves.addLast(w); while (recentWaves.size > 5) recentWaves.removeFirst() }
    private fun chat() { val l = (if (club < 0.35f) listOf(Talk.WALL, Talk.HEADS, Talk.CALL) else if (club < 0.65f) listOf(Talk.WALL, Talk.CALL, Talk.ARRIVAL, Talk.TURNS, Talk.HEADS) else listOf(Talk.TURNS, Talk.ARRIVAL, Talk.CALL, Talk.WALL)).filter { it != talk }; talk = l[rng.nextInt(l.size)]; talkBars = 0; armed.fill(0f) }
    private fun colour() { val hot = if (rng.nextFloat() < warm) LightPalette.PARTY.filter { it.id in WARM && it.id != palette.id } else emptyList(); if (hot.isNotEmpty()) { palette = hot[rng.nextInt(hot.size)]; worn = 0f; return }
        val l = LightPalette.PARTY.filter { it.id !in recentColours && it.id != palette.id && looksLike(it, palette) < 0.6f }.ifEmpty { LightPalette.PARTY.filter { it.id != palette.id } }; palette = l[rng.nextInt(l.size)]; worn = 0f; recentColours.addLast(palette.id); while (recentColours.size > 3) recentColours.removeFirst() }

    private fun wear(own: LightPalette?, dt: Float) { val p = own ?: palette; for ((rgb, c) in arrayOf(p.main to main, (if (contra) neighbour(p.main) else p.second) to second)) { val w = eyeGain(rgb); for (ch in 0..2) { val x = (rgb shr (16 - 8 * ch) and 255) / 255f * w; c[ch] += (x - c[ch]) * (if (fresh) 1f else min(1f, dt / 1.8f)) } } }

    private fun crest(p: Float, sharp: Float) = (0.5f + 0.5f * cos(TAU * p)).pow(sharp)
    private fun gauss(x: Float, w: Float) = exp(-x * x / (2f * w * w))
    /** Into [a] the light in the first colour, into [b] that in the second, each 0..1. */
    private fun shape(w: Wave, m: Float, c: Int, r: Int) {
        val x = g.x[c]; val y = g.y[r]; val d = g.dist[c]; val f = flow; val s = 2f + 1.6f * club
        when (w) {
            Wave.RIVER -> { val p = f - 0.75f * m * x + 0.10f * y; a[0] = crest(p, s); b[0] = crest(p - 0.5f, s) }
            Wave.RIVER_BACK -> { val p = f + 0.75f * m * x + 0.10f * y; a[0] = crest(p, s); b[0] = crest(p - 0.5f, s) }
            Wave.FROM_FIRE -> { val p = f - 0.6f * m * d - 0.12f * y; a[0] = crest(p, s); b[0] = crest(p - 0.5f, s) }
            Wave.TO_FIRE -> { val p = f + 0.6f * m * d - 0.12f * y; a[0] = crest(p, s); b[0] = crest(p - 0.5f, s) }
            Wave.HANDOVER -> { val q = smoothstep(0.15f, 0.85f, 0.5f + 0.5f * sin(TAU * f * 0.5f)); val mine = if (g.side[c] < 0) q else 1f - q; val lean = 0.65f + 0.35f * crest(f - 0.5f * (if (g.side[c] < 0) x else 1f - x) - 0.3f * y, 1f); a[0] = mine * lean; b[0] = 0.55f * (1f - mine) * lean }
            Wave.DIAGONAL -> { val p = f - 0.6f * m * x - 0.45f * y; a[0] = crest(p, s); b[0] = crest(p - 0.5f, s) }
            Wave.RISING -> { val p = f - 0.7f * m * y + 0.3f * d; a[0] = crest(p, s); b[0] = crest(p - 0.5f, s) }
            Wave.CROSSING -> { a[0] = crest(f - 0.7f * m * x, s); b[0] = crest(f + 0.7f * m * x + 0.25f, s) }
            Wave.TIDE -> { val h = 0.48f + 0.27f * sin(TAU * (f - 0.8f * x)); a[0] = smoothstep(h + 0.12f, h - 0.16f, y) * (0.55f + 0.45f * y / h).coerceAtMost(1f); b[0] = 0.9f * gauss(y - h - 0.12f, 0.12f) }
            Wave.ORBIT -> { val t = atan2(y - 0.5f, 1.6f * (x - 0.5f)) / TAU; a[0] = crest(f - t, s); b[0] = crest(f - t - 0.5f, s) }
            Wave.RIBBONS -> { val h = 0.36f * sin(TAU * (f - 0.6f * m * x)); a[0] = gauss(y - 0.5f - h, 0.17f); b[0] = gauss(y - 0.5f + h, 0.17f) }
        }
    }

    /**
     * Lights the wall: into [out] (three numbers a point).  [picture] = what the running effect draws, of which only the texture is taken; [sound] = the light a part of the sound has where it belongs.
     * [much] = the slider of the owner, 1 as designed.
     */
    fun paint(out: FloatArray, picture: FloatArray, sound: SoundField, dt: Float, much: Float) {
        var top = 0.12f; for (i in picture.indices) top = max(top, picture[i]); val soft = min(1f, dt * 5f)
        val k = club * (0.55f + 0.45f * much.coerceIn(0.2f, 1.5f)); val low = lerp(0.10f, 0.15f, k); val peak = lerp(0.36f, 0.95f, k).coerceAtMost(1f); val deep = lerp(0.14f, 0.40f, club) * (if (talk == Talk.HEADS) 0.3f else 1f) * (1f - air) * much.coerceIn(0.3f, 1.3f)
        val beat = 1f - deep * (1f - wallEnv); val q = smoothstep(0f, 1f, swap); val fire = if (opening < 1.6f) smoothstep(0f, 0.12f, opening) * smoothstep(1.6f, 0.5f, opening) else 0f; var sum = 0f
        for (c in 0 until NUM_PROFILES) for (r in 0 until g.rows) { val i = c * g.rows + r; val o = 3 * i
            tex[i] += (max(picture[o], max(picture[o + 1], picture[o + 2])).coerceIn(0f, 1f) / top - tex[i]) * soft
            shape(wave, many, c, r); var x = a[0]; var z = b[0]; if (swap < 1f) { shape(before, manyWas, c, r); x = q * x + (1f - q) * a[0]; z = q * z + (1f - q) * b[0] }
            // the bass lives in the first colour, voices and the rest in the second: a stroke moves one of them, never the whole wall
            val heard = 0.5f + 0.5f * sound.at(i).coerceAtMost(2f); val rough = 0.86f + 0.28f * tex[i] * lerp(0.6f, 1f, club)
            x = max(x * beat, 0.75f * fire * smoothstep(0.35f, 0f, abs(g.dist[c] - opening * 0.9f)))
            val v = 1f - (1f - x) * (1f - 0.62f * z); var t = smoothstep(0.32f, 0.68f, z / (x + z + 0.02f)); t = lerp(t, 1f - t, turned)
            // where two opposite colours meet there is a soft seam and no grey
            val seam = 4f * t * (1f - t); val light = (low + (peak - low) * trim * v * heard * rough * (1f - 0.45f * seam)) * lerp(1f, 0.62f, air)
            var hi = 0f; var lo = 9f; for (ch in 0..2) { val y = lerp(main[ch], second[ch], t); out[o + ch] = y; hi = max(hi, y); lo = min(lo, y) }
            val off = 0.92f * lo * seam; val gain = lerp(1f, 1f / max(0.05f, hi - off), seam); for (ch in 0..2) out[o + ch] = ((out[o + ch] - off) * gain * light).coerceIn(0f, 1f); sum += light }
        // some waves are narrow, some fill the wall: over some seconds they all give the light this part of the song should have
        sum /= n; mean += (sum - mean) * min(1f, dt / 1.5f); val goal = lerp(0.10f, 0.66f, k * k) * lerp(1f, 0.62f, air); trim = (trim * exp(((goal / max(0.05f, mean)).coerceIn(0.5f, 2f) - 1f) * dt / 2.5f)).coerceIn(0.4f, 2.3f)
    }

    /** The light of a beam through a filter that lets [glass] (0.45..1, see [filterLight]) of the usual light through: a tenth to a fifth at rest, about a half at its height. */
    fun head(s: Int, glass: Float, more: Float, much: Float): Float {
        val rest = lerp(REST_LOW, REST_HIGH, smoothstep(0.4f, 1f, glass) * (1f - 0.5f * air)) * lerp(1f, 0.55f, smoothstep(0.4f, 0.8f, club)); val height = lerp(0.88f, 1f, club) * glass.pow(0.5f) * more.coerceIn(1f, 1.5f) * much
        return (rest + max(0f, height - rest) * beam[s]).coerceIn(0f, HEAD_TOP)
    }
    /** How large the figures of the heads are, and how many degrees a second their light travels: it speeds up and slows down within eight beats. */
    fun reach() = lerp(0.24f, 0.34f, club) * (1f - 0.25f * air)
    fun glide(walk: Float) = lerp(1.9f, 4.4f, club) * (1f - 0.55f * air) * (1f + 0.35f * sin(TAU * walk / 8f))

    companion object {
        private const val TAU = 2f * PI.toFloat()
        private val WARM = setOf("pt_amber", "pt_ruby", "pt_rose")
        private val BIG = setOf(Section.CHORUS, Section.DROP, Section.PEAK)
        /** Figures that are small, round or swing evenly, and have a mirror image. */
        val FIGURES = listOf(HeadMove.CIRCULAR_ORBIT, HeadMove.COUNTER_ROTATION, HeadMove.DOUBLE_CIRCLE, HeadMove.BUTTERFLY, HeadMove.FIGURE_EIGHT, HeadMove.WAVE_MOTION, HeadMove.PENDULUM, HeadMove.MIRROR_SWEEP, HeadMove.CEILING_WASH, HeadMove.SLOW_DRIFT)
        /** What a beam never goes under while music plays, and never over. */
        const val REST_LOW = 0.34f; const val REST_HIGH = 0.50f; const val HEAD_TOP = 1f
        /** After so many seconds of strong light it is time to breathe; so long two colours stay. */
        const val TIRING_S = 55f; const val BREATH_S = 8.5f; const val WORN_S = 36f
        private fun lerp(a: Float, b: Float, q: Float) = a + (b - a) * q
    }
}
