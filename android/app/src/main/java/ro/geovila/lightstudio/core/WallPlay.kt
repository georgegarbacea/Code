package ro.geovila.lightstudio.core

import java.text.Normalizer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Letters for the wall: 5×7, the narrow ones narrower, with a line above for the hats of Ă Â Î and one below for the
 * commas of Ș Ț.  A column is a bit mask: bits 0–6 the letter from the top, 7 and 8 the line above (upper and lower
 * half), 9 and 10 the line below.
 */
object WallFont {
    const val HEART = '♥'
    const val MAX = 48
    private const val HAT_UP = 1 shl 7; private const val HAT_LOW = 1 shl 8; private const val TAIL_UP = 1 shl 9; private const val TAIL_LOW = 1 shl 10

    private val SHAPES: Map<Char, String> = mapOf(
        'A' to "01110 10001 10001 11111 10001 10001 10001", 'B' to "11110 10001 10001 11110 10001 10001 11110",
        'C' to "01110 10001 10000 10000 10000 10001 01110", 'D' to "11110 10001 10001 10001 10001 10001 11110",
        'E' to "11111 10000 10000 11110 10000 10000 11111", 'F' to "11111 10000 10000 11110 10000 10000 10000",
        'G' to "01110 10001 10000 10111 10001 10001 01110", 'H' to "10001 10001 10001 11111 10001 10001 10001",
        'I' to "111 010 010 010 010 010 111", 'J' to "00111 00010 00010 00010 00010 10010 01100",
        'K' to "10001 10010 10100 11000 10100 10010 10001", 'L' to "10000 10000 10000 10000 10000 10000 11111",
        'M' to "10001 11011 10101 10101 10001 10001 10001", 'N' to "10001 11001 10101 10011 10001 10001 10001",
        'O' to "01110 10001 10001 10001 10001 10001 01110", 'P' to "11110 10001 10001 11110 10000 10000 10000",
        'Q' to "01110 10001 10001 10001 10101 10010 01101", 'R' to "11110 10001 10001 11110 10100 10010 10001",
        'S' to "01111 10000 10000 01110 00001 00001 11110", 'T' to "11111 00100 00100 00100 00100 00100 00100",
        'U' to "10001 10001 10001 10001 10001 10001 01110", 'V' to "10001 10001 10001 10001 10001 01010 00100",
        'W' to "10001 10001 10001 10101 10101 11011 10001", 'X' to "10001 10001 01010 00100 01010 10001 10001",
        'Y' to "10001 10001 01010 00100 00100 00100 00100", 'Z' to "11111 00001 00010 00100 01000 10000 11111",
        HEART to "01010 11111 11111 11111 01110 00100 00000",
        '!' to "1 1 1 1 1 0 1", '?' to "01110 10001 00001 00010 00100 00000 00100", '.' to "0 0 0 0 0 0 1", ',' to "00 00 00 00 00 01 10",
        '-' to "000 000 000 111 000 000 000", '\'' to "1 1 0 0 0 0 0", ':' to "0 0 1 0 1 0 0", '+' to "00000 00100 00100 11111 00100 00100 00000",
        '&' to "01100 10010 10100 01000 10101 10010 01101", '/' to "00001 00001 00010 00100 01000 10000 10000",
    )
    private val SIGNS = mapOf('Ă' to 'A', 'Â' to 'A', 'Î' to 'I', 'Ș' to 'S', 'Ț' to 'T')

    /** The columns of one character; a space is an empty list. */
    fun glyph(ch: Char): IntArray {
        if (ch in '0'..'9') return IntArray(5) { NumberTicker.glyphColumn(ch - '0', it) }
        val rows = (SHAPES[SIGNS[ch] ?: ch] ?: return IntArray(0)).split(' ')
        val g = IntArray(rows[0].length) { c -> var m = 0; for (r in 0 until 7) if (rows[r][c] == '1') m = m or (1 shl r); m }
        val mid = g.size / 2
        when (ch) {
            'Ă' -> { g[mid - 1] = g[mid - 1] or HAT_UP; g[mid + 1] = g[mid + 1] or HAT_UP; g[mid] = g[mid] or HAT_LOW }
            'Â', 'Î' -> { g[mid - 1] = g[mid - 1] or HAT_LOW; g[mid + 1] = g[mid + 1] or HAT_LOW; g[mid] = g[mid] or HAT_UP }
            'Ș', 'Ț' -> { g[mid] = g[mid] or TAIL_UP; g[mid - 1] = g[mid - 1] or TAIL_LOW }
        }
        return g
    }

    /** A whole text, one dark column between letters and three between words. */
    fun columns(text: String): IntArray {
        val out = ArrayList<Int>()
        for (ch in text) if (ch == ' ') { out += 0; out += 0 } else { for (c in glyph(ch)) out += c; out += 0 }
        while (out.isNotEmpty() && out.last() == 0) out.removeAt(out.size - 1)
        return out.toIntArray()
    }

    /** Which bit is seen at height [y] (0 bottom … 1 top); 0 = none. */
    fun bit(y: Float): Int = when {
        y >= EDGE_UP -> if (y >= (1f + EDGE_UP) / 2f) HAT_UP else HAT_LOW
        y < EDGE_LOW -> if (y >= EDGE_LOW / 2f) TAIL_UP else TAIL_LOW
        else -> 1 shl (6 - ((y - EDGE_LOW) / (EDGE_UP - EDGE_LOW) * 7f).toInt().coerceIn(0, 6))
    }
    private const val EDGE_LOW = 0.125f; private const val EDGE_UP = 0.875f

    /** What of [s] can be written on the wall: capitals, figures, a few signs, ♥; other accents are dropped, emoji too. */
    fun clean(s: String): String {
        val b = StringBuilder(); var i = 0; val src = s.replace("<3", "♥")
        while (i < src.length) { val cp = src.codePointAt(i); i += Character.charCount(cp)
            if (cp in HEARTS) { b.append(HEART); continue }
            if (cp > 0xFFFF) continue
            for (c in cp.toChar().toString().uppercase(Locale.ROOT)) { val ch = when (c) { 'Ş' -> 'Ș'; 'Ţ' -> 'Ț'; '’', '‘', '`', '´' -> '\''; '–', '—' -> '-'; else -> c }
                if (ch.isWhitespace()) b.append(' ')
                else if (ch in '0'..'9' || ch in SHAPES || ch in SIGNS) b.append(ch)
                else for (x in Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)) if (x in SHAPES) b.append(x) } }
        return b.toString().replace(Regex(" +"), " ").trim().take(MAX).trim()
    }
    private val HEARTS = setOf(0x2764, 0x2665, 0x2661, 0x1F495, 0x1F496, 0x1F497, 0x1F493, 0x1F498, 0x1F499, 0x1F49A, 0x1F49B, 0x1F49C, 0x1F49D, 0x1F49E, 0x1F5A4, 0x1F90D, 0x1F9E1)
}

enum class MsgLook(val label: String) { GOLD("Auriu"), ICE("Alb"), ROSE("Roz"), RAINBOW("Curcubeu"), EVENING("Culorile serii") }

/** Something the guests do with the wall: it takes the wall over for a while, then the show comes back by itself. */
sealed class WallPlay {
    /** [times] = 0: again and again until it is stopped. */
    data class Message(val text: String, val look: MsgLook = MsgLook.GOLD, val times: Int = 2, val pace: Float = 1f, val finale: Boolean = true) : WallPlay()
    data class Roulette(val seed: Long) : WallPlay()
    data class Cheer(val seed: Long = 0L) : WallPlay()
    data class Statues(val seed: Long) : WallPlay()
}

enum class PlayPhase { RUN, FINALE, SPIN, READY_LEFT, LEFT, READY_RIGHT, RIGHT, RESULT, DANCE, STATUE }

/**
 * What the phone shows meanwhile.  [secs] is what is left of the phase (−1 = the players must not know), [number] the bar
 * under the light or the round, [left] and [right] the two teams (0…1), [hush] asks for the music to be paused.
 */
class PlayInfo(val play: WallPlay, val phase: PlayPhase, val secs: Float, val number: Int = 0, val left: Float = 0f, val right: Float = 0f, val hush: Boolean = false)

/** Plays the messages and the games over whatever the engine has painted. */
class WallPlayer(private val g: Geometry) {
    var now: WallPlay? = null; private set
    var info: PlayInfo? = null; private set
    /** The picture and the heads stand still (the statues). */
    val holding: Boolean get() = info?.phase == PlayPhase.STATUE
    /** The picture has just become another one (the engine then leads from the old to the new instead of cutting). */
    var turned = false

    private val own = Frame(g.rows)
    private var t = 0f; private var phaseT = 0f; private var k = 0f; private var ending = false; private var cover = 1f; private var phase = PlayPhase.RUN
    private var rnd = Random(1)
    private val c = FloatArray(3)

    fun start(p: WallPlay) {
        if (now != null) turned = true                    // over another one: the wall is already taken
        now = p; t = 0f; phaseT = 0f; ending = false; info = null; cover = 1f
        when (p) {
            is WallPlay.Message -> { cols = WallFont.columns(WallFont.clean(p.text)); pos = 0f; passes = 0; phase = PlayPhase.RUN; hold = holdOf(WallFont.clean(p.text)); works = null }
            is WallPlay.Roulette -> { rnd = Random(p.seed); from = rnd.nextInt(NUM_PROFILES); winner = rnd.nextInt(NUM_PROFILES); lit.fill(0f); sparks.clear(); phase = PlayPhase.SPIN }
            is WallPlay.Cheer -> { rnd = Random(p.seed); heard.clear(); loud = 0f; peak = 0f; scoreL = 0f; scoreR = 0f; sparks.clear(); phase = PlayPhase.READY_LEFT }
            is WallPlay.Statues -> { rnd = Random(p.seed); round = 1; length = 10f + rnd.nextFloat() * 8f; ice = 0f; ownK = 0f; phase = PlayPhase.DANCE }
        }
    }

    /** Ends it softly; the show underneath has been running all the time. */
    fun cancel() { if (now != null) { ending = true; info = null } }
    fun forget() { now = null; info = null; k = 0f; ending = false }

    private fun go(p: PlayPhase) { phase = p; phaseT = 0f; if (now !is WallPlay.Statues) turned = true }

    /** [shout] 0…1: how loud the room is now; [alive]: the show underneath moves by itself. */
    fun step(mix: Frame, pal: Palette, dt: Float, shout: Float, alive: Boolean) {
        val p = now ?: return
        if (ending) { k -= dt * 1.4f; if (k <= 0f) { forget(); return } } else k = min(1f, k + dt * 2.5f)
        t += dt; phaseT += dt; own.clear(); cover = 1f
        when (p) {
            is WallPlay.Message -> message(p, pal, dt)
            is WallPlay.Roulette -> roulette(p, dt)
            is WallPlay.Cheer -> cheer(p, dt, shout)
            is WallPlay.Statues -> statues(p, mix, pal, dt, alive)
        }
        if (ending) info = null
        val q = cover * smoothstep(0f, 1f, k)
        if (q > 0f) for (i in mix.d.indices) { val a = mix.d[i].coerceIn(0f, 1f); mix.d[i] = a + (own.d[i].coerceIn(0f, 1f) - a) * q }
    }

    // ------------------------------------------------------------------ a message
    private var cols = IntArray(0); private var pos = 0f; private var passes = 0
    private var hold: Pair<Char, Char>? = null
    private var works: Effect? = null; private val va = VirtualAudio(); private val ctx = Ctx(g); private var beatWas = 0; private var kickWas = 0

    /** What stands on the wall at the end: the age or the day, one figure on each side, or two hearts. */
    private fun holdOf(text: String): Pair<Char, Char>? {
        val n = Regex("(?<![0-9])[0-9]{1,2}(?![0-9])").findAll(text).lastOrNull()?.value
        return if (n != null) n.first() to n.last() else if (WallFont.HEART in text) WallFont.HEART to WallFont.HEART else null
    }

    private fun ink(look: MsgLook, pal: Palette, along: Float, y: Float) {
        when (look) {
            MsgLook.GOLD -> { c[0] = 1f; c[1] = 0.62f + 0.16f * y; c[2] = 0.14f + 0.12f * y }
            MsgLook.ICE -> { c[0] = 0.86f; c[1] = 0.93f; c[2] = 1f }
            MsgLook.ROSE -> { c[0] = 1f; c[1] = 0.22f + 0.14f * y; c[2] = 0.55f }
            MsgLook.RAINBOW -> hue(along, c)
            MsgLook.EVENING -> { pal.rgb(((along % 1f) + 1f) % 1f, c); val m = max(0.05f, maxOf(c[0], c[1], c[2])); for (i in 0..2) c[i] = c[i] / m }
        }
    }

    private fun message(p: WallPlay.Message, pal: Palette, dt: Float) {
        if (cols.isEmpty()) { cancel(); return }
        if (phase == PlayPhase.RUN) {
            pos += dt * COLS_S * p.pace.coerceIn(0.4f, 2f)
            if (pos >= cols.size + TRACK) { passes++; if (p.times in 1..passes) { if (p.finale) go(PlayPhase.FINALE) else { cancel(); return } } else pos = 0f }
        }
        if (phase == PlayPhase.RUN) {
            // the sign walks to the left, as one reads; behind the fireplace it goes on unseen
            val s = floor(pos).toInt(); val e = smoothstep(0.05f, 0.7f, pos - s)
            for (col in 0 until NUM_PROFILES) {
                val v = if (col < 6) col else col + GAP
                val i = s + v - (TRACK - 1); val a = cols.getOrElse(i) { 0 }; val b = cols.getOrElse(i + 1) { 0 }
                val along = (i + e) * 0.035f
                for (r in 0 until g.rows) {
                    val bit = WallFont.bit(g.y[r]); val x = if (a and bit != 0) 1f else 0f; val z = if (b and bit != 0) 1f else 0f
                    val on = x + (z - x) * e; ink(p.look, pal, along, g.y[r]); own.addRgb(col, r, c, 0.97f * on)          // (black around: the weakest light would only be specks)
                }
            }
            info = PlayInfo(p, phase, if (p.times == 0) -1f else ((cols.size + TRACK) * (p.times - passes) - pos) / (COLS_S * p.pace.coerceIn(0.4f, 2f)))
            return
        }
        // the end: the age or the hearts beat on both sides, then fireworks
        val still = if (hold != null) HOLD_S else 0f
        val fw = works ?: Effects.info("fireworks").make(g).also { works = it }
        val a = va.step(dt, 128f, false)
        ctx.dt = dt; ctx.a = a; ctx.pal = Palette.byId(if (p.look == MsgLook.GOLD) "champagne" else "festival"); ctx.beat = a.beatCount != beatWas; ctx.kick = a.kickCount != kickWas; beatWas = a.beatCount; kickWas = a.kickCount; ctx.drop = false; ctx.intensity = 1.2f
        val f = fw.frame(ctx); val fire = if (still == 0f) 1f else 0.25f + 0.75f * smoothstep(still - 0.5f, still + 0.5f, phaseT)
        for (i in own.d.indices) own.d[i] = f.d[i] * fire
        hold?.let { (l, r) ->
            val up = smoothstep(0f, 0.5f, phaseT) * (1f - smoothstep(still - 0.4f, still + 0.6f, phaseT)); val pulse = 0.72f + 0.28f * exp(-(phaseT % 1f) * 3f)
            if (up > 0f) for (col in 0 until NUM_PROFILES) { val m = WallFont.glyph(if (col < 6) l else r)[WIDE[col % 6]]
                for (row in 0 until g.rows) { ink(if (l == WallFont.HEART && p.look == MsgLook.GOLD) MsgLook.ROSE else p.look, pal, 0.1f * col, g.y[row]); val o = own.idx(col, row); val on = if (m and WallFont.bit(g.y[row]) != 0) 1f else 0f
                    for (ch in 0..2) own.d[o + ch] += (c[ch] * pulse * on - own.d[o + ch] * (0.3f + 0.7f * on)) * up } }
        }
        val left = still + WORKS_S - phaseT; info = PlayInfo(p, phase, left)
        if (left <= 0f) cancel()
    }

    // ------------------------------------------------------------------ the roulette
    private var from = 0; private var winner = 0
    private val lit = FloatArray(NUM_PROFILES)
    private val sparks = ArrayList<FloatArray>()          // column, y, speed, life

    private fun roulette(p: WallPlay.Roulette, dt: Float) {
        if (phase == PlayPhase.SPIN && phaseT >= SPIN_S) go(PlayPhase.RESULT)
        val u = if (phase == PlayPhase.SPIN) (phaseT / SPIN_S).coerceIn(0f, 1f) else 1f
        val way = 5 * NUM_PROFILES + Math.floorMod(winner - from, NUM_PROFILES)
        // fast at first, then slower and slower; the last bars take seconds
        val at = Math.floorMod(from + floor(way * (1f - (1f - u) * (1f - u) * (1f - u)) + 0.5f).toInt(), NUM_PROFILES)
        for (col in 0 until NUM_PROFILES) lit[col] = if (col == at) min(1f, lit[col] + dt * 22f) else lit[col] * exp(-dt * 5f)
        if (phase == PlayPhase.SPIN) {
            for (col in 0 until NUM_PROFILES) { hue(col / 12f, c); val w = if (col == at) 0.25f else 0f
                for (r in 0 until g.rows) { val o = own.idx(col, r); for (ch in 0..2) own.d[o + ch] = (c[ch] * (0.05f + 0.9f * lit[col]) + w * lit[col]) } }
            info = PlayInfo(p, phase, -1f, at + 1)
        } else {
            val swell = smoothstep(0f, 0.4f, phaseT); val pulse = 0.78f + 0.22f * sin(phaseT * 2f * PI.toFloat() * 0.8f + 1.6f)
            for (col in 0 until NUM_PROFILES) { hue(col / 12f, c); val me = col == winner
                for (r in 0 until g.rows) if (me) { gold(g.y[r]); own.addRgb(col, r, c, (0.75f + 0.25f * swell) * pulse) } else own.addRgb(col, r, c, 0.05f * (1f - 0.6f * swell) + 0.9f * lit[col] * (1f - swell)) }
            fountain(dt, winner..winner)              // (only there: a spark next door would look like another winner)
            info = PlayInfo(p, phase, RESULT_S - phaseT, winner + 1)
            if (phaseT >= RESULT_S) cancel()
        }
    }

    /** Golden sparks that rise over the [where] bars. */
    private fun fountain(dt: Float, where: IntRange) {
        if (rnd.nextFloat() < dt * 5f * (where.last - where.first + 1)) sparks += floatArrayOf((where.first + rnd.nextInt(where.last - where.first + 1)).toFloat(), 0f, 0.5f + rnd.nextFloat() * 0.6f, 1f)
        val it = sparks.iterator()
        while (it.hasNext()) { val s = it.next(); s[1] += s[2] * dt; s[3] -= dt * 0.7f; val col = s[0].toInt()
            if (s[3] <= 0f || s[1] > 1.05f) { it.remove(); continue }
            if (col in 0 until NUM_PROFILES) for (r in 0 until g.rows) { val v = gauss(g.y[r] - s[1], g.yw(0.03f)) * s[3]; if (v > 0.02f) own.add(col, r, v, 0.8f * v, 0.45f * v) } }
    }

    // ------------------------------------------------------------------ left against right
    private val heard = ArrayList<Float>(); private var loud = 0f; private var peak = 0f; private var scoreL = 0f; private var scoreR = 0f

    /** The louder half of what was heard: a breath in between costs nothing, one single shriek does not win. */
    private fun score(): Float { if (heard.isEmpty()) return 0f; val s = heard.sortedDescending(); return s.take((s.size + 1) / 2).average().toFloat() }

    private fun cheer(p: WallPlay.Cheer, dt: Float, shout: Float) {
        val s = shout.coerceIn(0f, 1f); loud += (s - loud) * min(1f, dt * (if (s > loud) 14f else 4f))
        val len = when (phase) { PlayPhase.READY_LEFT, PlayPhase.READY_RIGHT -> 3f; PlayPhase.LEFT, PlayPhase.RIGHT -> SHOUT_S; else -> 9f }
        when (phase) {
            PlayPhase.READY_LEFT, PlayPhase.READY_RIGHT -> { val right = phase == PlayPhase.READY_RIGHT
                if (right) side(false, scoreL, scoreL, 0.3f)
                val n = (3 - phaseT.toInt()).coerceIn(1, 3); val glyph = WallFont.glyph('0' + n); val v = 0.45f + 0.5f * exp(-(phaseT % 1f) * 3f)
                for (i in 0 until 6) for (r in 0 until g.rows) { team(right, g.y[r]); if (glyph[WIDE[i]] and WallFont.bit(g.y[r]) != 0) own.addRgb(if (right) 6 + i else i, r, c, v) }
                if (phaseT >= len) { heard.clear(); loud = 0f; peak = 0f; go(if (right) PlayPhase.RIGHT else PlayPhase.LEFT) } }
            PlayPhase.LEFT, PlayPhase.RIGHT -> { val right = phase == PlayPhase.RIGHT
                heard += s; peak = max(peak, loud)
                if (right) side(false, scoreL, scoreL, 0.3f)
                side(right, loud, peak, 1f)
                if (right) scoreR = score() else scoreL = score()
                if (phaseT >= len) go(if (right) PlayPhase.RESULT else PlayPhase.READY_RIGHT) }
            else -> {
                // both climb together, so nobody knows until the end who stops first
                val top = max(scoreL, scoreR); val up = smoothstep(0f, 2.6f, phaseT) * top; val won = smoothstep(2.8f, 3.4f, phaseT); val tie = abs(scoreL - scoreR) < TIE
                for (right in listOf(false, true)) { val mine = if (right) scoreR else scoreL; val wins = tie || mine >= top
                    side(right, min(up, mine), 0f, if (wins) 1f else 1f - 0.75f * won)
                    if (wins && won > 0f) for (i in 0 until 6) for (r in 0 until g.rows) { gold(g.y[r]); val col = if (right) 6 + i else i; val o = own.idx(col, r); val v = 0.7f + 0.18f * sin(phaseT * 5f + i * 0.9f + g.y[r] * 3f)
                        for (ch in 0..2) own.d[o + ch] += (c[ch] * v - own.d[o + ch]) * won * smoothstep(0f, 0.3f, won * 1.3f - g.y[r]) } }
                if (won > 0.5f) fountain(dt, if (tie) 0..11 else if (scoreL > scoreR) 0..5 else 6..11)
                if (phaseT >= len) cancel()
            }
        }
        info = PlayInfo(p, phase, len - phaseT, if (abs(scoreL - scoreR) < TIE) 0 else if (scoreL > scoreR) 1 else 2, if (phase == PlayPhase.LEFT) loud else scoreL, if (phase == PlayPhase.RIGHT) loud else scoreR, hush = phase != PlayPhase.RESULT)
    }

    /** One team's six bars, [h] high, with a white line at [top]. */
    private fun side(right: Boolean, h: Float, top: Float, k: Float) {
        for (i in 0 until 6) { val col = if (right) 6 + i else i; val lift = h * (1f + 0.07f * sin(t * 7f + i * 1.7f))
            for (r in 0 until g.rows) { val y = g.y[r]; team(right, y); own.addRgb(col, r, c, k * (0.07f + 0.88f * smoothstep(lift + 0.02f, lift - 0.03f, y)))
                if (top > 0.03f) { val v = k * 0.8f * gauss(y - top, g.yw(0.018f)); own.add(col, r, v, v, v) } } }
    }
    private fun team(right: Boolean, y: Float) { if (right) { c[0] = 1f; c[1] = 0.12f + 0.5f * y * y; c[2] = 0.5f * (1f - y) } else { c[0] = 0.1f * (1f - y); c[1] = 0.35f + 0.6f * y; c[2] = 1f } }

    // ------------------------------------------------------------------ statues
    private var round = 1; private var length = 10f; private var ice = 0f; private var ownK = 0f

    private fun statues(p: WallPlay.Statues, mix: Frame, pal: Palette, dt: Float, alive: Boolean) {
        if (phaseT >= length) {
            if (phase == PlayPhase.DANCE) { go(PlayPhase.STATUE); length = 4f + rnd.nextFloat() * 3f }
            else { go(PlayPhase.DANCE); round++; length = 7f + rnd.nextFloat() * 13f }
        }
        val stop = phase == PlayPhase.STATUE
        ice += ((if (stop) 1f else 0f) - ice) * min(1f, dt * (if (stop) 14f else 6f))
        // where the show stands still by itself (warm light, no music) there has to be something to dance to
        ownK += ((if (alive) 0f else 1f) - ownK) * min(1f, dt * 3f)
        val move = if (stop) move0 else t; if (!stop) move0 = t
        for (col in 0 until NUM_PROFILES) for (r in 0 until g.rows) { val o = own.idx(col, r); val y = g.y[r]
            for (ch in 0..2) own.d[o + ch] = mix.d[o + ch].coerceIn(0f, 1f)
            if (ownK > 0.01f) { val beat = exp(-(move * 2f % 1f) * 3f); val w = 0.5f + 0.5f * sin(move * 3.4f + g.dist[col] * 4f - y * 5f); hue(move * 0.08f + g.dist[col] * 0.25f + y * 0.15f, c)
                for (ch in 0..2) own.d[o + ch] += (c[ch] * w * w * (0.55f + 0.45f * beat) - own.d[o + ch]) * ownK }
            if (ice > 0.003f) { val l = 0.16f + 0.4f * smoothstep(0f, 0.12f, phaseT) * exp(-phaseT * 6f) * (if (stop) 1f else 0f) + 0.6f * (0.35f * own.d[o] + 0.45f * own.d[o + 1] + 0.2f * own.d[o + 2])
                own.d[o] += (0.55f * l - own.d[o]) * ice; own.d[o + 1] += (0.85f * l - own.d[o + 1]) * ice; own.d[o + 2] += (min(1f, 1.35f * l) - own.d[o + 2]) * ice } }
        info = PlayInfo(p, phase, if (stop) length - phaseT else -1f, round, hush = stop)
        if (t > 900f) cancel()                                // forgotten: a quarter of an hour is enough
    }
    private var move0 = 0f

    private fun gold(y: Float) { c[0] = 1f; c[1] = 0.6f + 0.18f * y; c[2] = 0.16f }
    private fun hue(h: Float, o: FloatArray) { val x = ((h % 1f) + 1f) % 1f * 6f
        o[0] = (abs(x - 3f) - 1f).coerceIn(0f, 1f); o[1] = (2f - abs(x - 2f)).coerceIn(0f, 1f); o[2] = (2f - abs(x - 4f)).coerceIn(0f, 1f) }

    companion object {
        /** The fireplace is as wide as four bars; a message passes behind it. */
        const val GAP = 4; const val TRACK = NUM_PROFILES + GAP
        const val COLS_S = 6.2f; const val HOLD_S = 5f; const val WORKS_S = 6f; const val SPIN_S = 9f; const val RESULT_S = 9f; const val SHOUT_S = 5f; const val TIE = 0.015f
        /** Six bars show a letter five wide: the middle one is doubled. */
        val WIDE = intArrayOf(0, 1, 2, 2, 3, 4)
        /** A room from quiet talk (0) to a crowd shouting at the phone (1), from the level of its microphone. */
        fun shoutOf(db: Float): Float = ((db + 50f) / 44f).coerceIn(0f, 1f)
    }
}
