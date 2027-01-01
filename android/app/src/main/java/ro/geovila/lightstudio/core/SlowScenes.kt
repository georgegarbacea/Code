package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()

/**
 * A lava lamp as wide as a panel: warm wax lies at the bottom, comes loose, rises, rests under the lid and sinks again.
 * Big drops melt together where they meet.  Wax and water have opposite colours, and both go slowly round the whole circle,
 * once in about six minutes, so that no evening looks like the one before.  The music only warms it: the drops swell a little.
 */
class LavaWax(g: Geometry) : Effect(g) {
    private class Drop(val panel: Int, val lane: Float, val size: Float, val round: Float, val at: Float, val sway: Float)
    private val middle = FloatArray(2) { p -> val s = if (p == 0) -1 else 1; var sum = 0f; var n = 0; for (c in 0 until g.cols) if (g.side[c] == s) { sum += g.x[c]; n++ }; g.aspect * sum / n }
    // three for each panel, never at the same height: their rounds take different times
    private val drops = List(6) { i -> Drop(i / 3, (i % 3 - 1) * 0.36f, 0.21f + 0.035f * ((i * 2) % 3), 24f + 5.5f * ((i * 4 + 1) % 6), (i * 0.37f + 0.12f) % 1f, rng.nextFloat() * TAU) }
    private val start = rng.nextFloat(); private var warm = 0f
    private val wax = FloatArray(3); private val water = FloatArray(3)
    private val bx = FloatArray(6); private val by = FloatArray(6); private val tall = FloatArray(6)

    override fun render(c: Ctx) {
        val e = if (c.a.silent) 0f else (0.6f * c.a.level + 0.4f * c.a.bass).coerceIn(0f, 1f); warm += (e - warm) * min(1f, c.dt * (if (e > warm) 1.6f else 0.6f))
        for ((i, d) in drops.withIndex()) {
            val ph = TAU * (t / d.round + d.at)
            by[i] = -0.04f + 1.06f * smoothstep(0.1f, 0.9f, 0.5f - 0.5f * cos(ph))          // it rests below and above, and floats in between
            tall[i] = 1f + 0.3f * sin(ph) * sin(ph)                                         // drawn out while it moves
            bx[i] = middle[d.panel] + d.lane + 0.1f * sin(t * 0.11f + d.sway)
        }
        val hue = start + t * 0.0034f
        for (col in 0 until g.cols) { val x = g.x[col] * g.aspect
            for (r in 0 until g.rows) { val y = g.y[r]
                var f = 0.9f * smoothstep(0.17f, 0f, y) + 0.5f * smoothstep(0.93f, 1.03f, y)          // what lies at the bottom, and a little under the lid
                for ((i, d) in drops.withIndex()) { val dx = x - bx[i]; val dy = (y - by[i]) / tall[i]; val rad = d.size * (1f + 0.14f * warm); f += rad * rad / (dx * dx + dy * dy + 0.004f) }
                val v = smoothstep(0.72f, 1.25f, f); val hot = smoothstep(1.2f, 3.4f, f)
                hsv(hue + 0.055f * hot, 1f - 0.12f * hot, (0.5f + 0.42f * hot + 0.08f * warm) * (1f - 0.28f * y), wax)          // the lamp shines from below
                hsv(hue + 0.56f, 1f, 0.17f - 0.1f * y, water)
                out.set(col, r, water[0] + (wax[0] - water[0]) * v, water[1] + (wax[1] - water[1]) * v, water[2] + (wax[2] - water[2]) * v)
            } }
    }
}

/** The quiet evenings of the first page.  They hardly move, listen gently to the music, and the heads glide along in the same colours. */
enum class SlowMood(val label: String, val colours: List<Int>, val scene: ScenePreset) {
    LAVA("Lava lamp", listOf(0xFF5A2A, 0xFF2E7E, 0x7A2BFF), ScenePreset("slow_lava", "🔴", "Lava lamp", "lava_wax", bpm = 60f, slow = true)),
    AURORA("Auroră", listOf(0x16D98A, 0x1FB6E8, 0x5A3BFF), ScenePreset("slow_aurora", "🌌", "Auroră", "northern_lights", bpm = 60f, program = MhProgram.SYM_SWEEP, slow = true)),
    EMBERS("Jar", listOf(0xFFB040, 0xFF5A14, 0xB81C08), ScenePreset("slow_embers", "🔥", "Jar", "carp_embers", bpm = 60f, slow = true)),
    TIDE("Maree", listOf(0x18D0E0, 0x1478D8, 0x123A9A), ScenePreset("slow_tide", "🌊", "Maree", "tide", "ocean", bpm = 60f, program = MhProgram.SYM_SWEEP, slow = true)),
    FIREFLIES("Licurici", listOf(0xD8E05A, 0x5F9A3A, 0x1B4A2A), ScenePreset("slow_fireflies", "✨", "Licurici", "carp_fireflies", bpm = 60f, slow = true)),
    CANDLE("Lumânare", listOf(0xFFD9A0, 0xF0A24A, 0xC0702A), ScenePreset("slow_candle", "🕯\uFE0F", "Lumânare", "candles", bpm = 60f, program = MhProgram.HOME, slow = true)),
    LISTENER("🧠 Relax AI", listOf(0x7C5CFF, 0x22D3EE, 0xFF4FA3), ScenePreset("slow_ai", "🧠", "Relax AI", "rest_ai", "rainbow", bpm = 60f, program = MhProgram.SYM_SWEEP, slow = true)),
    STARS("Cer înstelat", listOf(0x0A1030, 0x3A4FC8, 0xDDE6FF), ScenePreset("slow_stars", "⭐", "Cer înstelat", "rest_stars", "ocean", bpm = 60f, slow = true)),
    SNOW("Ninsoare", listOf(0xE8F4FF, 0x8CC8F0, 0x2A5A9A), ScenePreset("slow_snow", "❄\uFE0F", "Ninsoare", "rest_snow", "ocean", bpm = 60f, slow = true));

    fun on(s: ShowState) = s.mode == Mode.LOUNGE && s.loungeScene == scene.id && !s.blackout
    fun apply(s: ShowState): ShowState = s.copy(mode = Mode.LOUNGE, loungeScene = scene.id, blackout = false, duo = "", headFx = "auto", choreo = "auto", strobe = false, syncMax = false)
    companion object {
        /** Not among the effects of the director: it knows the measured ones, and this one is only for the quiet page. */
        val EFFECTS: List<EffectInfo> = listOf(EffectInfo("lava_wax", "Lava lamp", "ambient", "lava") { LavaWax(it) })
        fun byScene(id: String): ScenePreset? = entries.firstOrNull { it.scene.id == id }?.scene
    }
}
