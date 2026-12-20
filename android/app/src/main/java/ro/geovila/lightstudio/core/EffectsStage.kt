package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val N = NUM_PROFILES
private const val TAU = (2 * PI).toFloat()

/**
 * Stage projectors drawn on the wall: beams of light as from a concert rig – three levels on the left edge (low,
 * middle, high), the same three on the right, and four from the floor under the panels pointing up.  The beams are
 * cones (narrow at the lamp, wider further away) in real centimetres, they cross each other over the fireplace, and
 * they move together like programmed moving heads: mirrored sweeps, a cross, all of them aiming at one moving
 * point, a chase from level to level.  The figure changes every eight bars, with the beams gliding to the new one.
 * Kicks light the side levels and the floor in turns, the bass sets how bright, a drop opens everything at once.
 */
class StageBeams(g: Geometry) : SignatureEffect(g, 43) {
    private class Beam(val x: Float, val y: Float, val base: Float, val group: Int, val idx: Int) { var a = base; var dim = 0f }
    private val beams = ArrayList<Beam>().apply {
        val lv = floatArrayOf(18f, 70f, 122f)
        for (i in 0..2) add(Beam(-238f, lv[i], 0f, 0, i))                       // left edge, pointing right
        for (i in 0..2) add(Beam(238f, lv[i], PI.toFloat(), 1, i))             // right edge, pointing left
        for (x in floatArrayOf(-185f, -115f, 115f, 185f)) add(Beam(x, -8f, PI.toFloat() / 2f, 2, if (abs(x) > 150f) 0 else 1))   // the floor, pointing up (outer 0, inner 1 on both sides)
    }
    private var ph = 0f; private var hue = 0f; private var figure = 0; private var lastPhrase = -1
    private val kickEnv = FloatArray(3); private var kicks = 0; private var dropF = 0f

    override fun render(c: Ctx) {
        feel(c)
        ph += sdt * (c.bpm / 60f) / 8f                     // one movement cycle every two bars
        val phrase = c.a.beatCount / 32
        if (phrase != lastPhrase) { if (lastPhrase >= 0) { figure = (figure + 1) % 4; hue += 0.17f }; lastPhrase = phrase }
        hue += sdt * 0.006f
        if (c.kick) { val grp = if (kicks % 2 == 0) 0 else 2; kicks++; if (grp == 0) { kickEnv[0] = 1f; kickEnv[1] = 1f } else kickEnv[2] = 1f }
        if (c.drop) dropF = 1f
        for (i in 0..2) kickEnv[i] *= exp(-c.dt * 5f)
        dropF *= exp(-c.dt * 1.5f)
        val s = sin(ph * TAU); val co = cos(ph * TAU)

        for (b in beams) {
            val side = when (b.group) { 0 -> 1f; 1 -> -1f; else -> if (b.x < 0f) 1f else -1f }   // mirror image left / right
            // where this beam wants to point, in the figure of the moment (offsets in radians, mirrored on the right)
            val off = when (figure) {
                0 -> if (b.group < 2) 0.42f * sin((ph + b.idx * 0.12f) * TAU) else 0.5f * s * side          // mirrored sweep, a wave through the levels
                1 -> if (b.group < 2) -0.28f + 0.22f * (b.idx - 1) + 0.12f * s else (0.25f + 0.3f * (0.5f + 0.5f * co)) * side   // cross over the fireplace, fan from the floor
                2 -> {                                                                                         // all aim at one point moving over the wall
                    val tx = 120f * s * (if (b.group == 1 || (b.group == 2 && b.x > 0f)) -1f else 1f); val ty = 70f + 45f * co  // mirrored point for the right
                    val want = atan2(ty - b.y, tx - b.x)
                    var d = want - b.base; while (d > PI) d -= TAU; while (d < -PI) d += TAU
                    if (b.group == 1) -d else d                       // the right side negates it again below: it aims exactly
                }
                else -> if (b.group < 2) 0.18f * sin((ph * 2f + b.idx * 0.33f) * TAU) else 0.35f * co * side  // chase: gentle moves, the light runs
            }
            val target = b.base + if (b.group == 1) -off else off
            b.a += (target - b.a) * min(1f, c.dt * 3.5f)                    // the heads glide, never jump
            // dimmer: the music, the kick of its group, the chase, the drop
            val chase = if (figure == 3) { val k = ((c.a.beatCount + (if (b.group == 2) 3 else 0)) % 3); if (k == b.idx % 3) 1f else 0.25f } else 1f
            val want = ((0.3f + 0.45f * levelS + 0.25f * bassS) * chase + 0.6f * kickEnv[b.group] + 0.5f * dropF).coerceAtMost(1.2f)
            b.dim += (want - b.dim) * min(1f, c.dt * if (want > b.dim) 18f else 6f)
        }

        for (col in 0 until N) for (r in 0 until g.rows) {
            val y = Y[r]
            for (b in beams) {
                if (b.dim < 0.02f) continue
                val dx0 = cos(b.a); val dy0 = sin(b.a)
                val k = strip(col) { x ->
                    val px = x - b.x; val py = y - b.y
                    val along = px * dx0 + py * dy0
                    if (along <= 0f) 0f else {
                        val across = abs(px * dy0 - py * dx0)
                        val w = 5f + along * 0.075f                    // the cone opens with the distance
                        exp(-(across * across) / (w * w)) * exp(-along / 520f) * (1f + 0.6f * exp(-(across * across) / (w * w * 0.12f)))
                    }
                }
                if (k < 0.01f) continue
                val v = hue + (if (b.group == 2) 0.33f else 0f) + b.idx * 0.04f
                put(c, col, r, v, k * b.dim * 0.8f)
                val hot = k * b.dim * 0.18f * (0.5f + highS)          // a whiter core, brighter with the treble
                out.add(col, r, hot, hot, hot)
            }
        }
        trail(c, 9f)
    }
}

object StageEffects {
    val LIST: List<EffectInfo> = listOf(
        EffectInfo("stage_beams", "Proiectoare de scenă", "screen", "club", setOf("groove", "peak", "build", "drop")) { StageBeams(it) },
    )
}
