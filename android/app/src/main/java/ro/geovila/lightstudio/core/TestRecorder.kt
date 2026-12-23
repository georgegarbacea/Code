package ro.geovila.lightstudio.core

import kotlin.math.max
import kotlin.math.sqrt

/**
 * "Înregistrare de probă": two minutes of what the phone understood from the music and what the lights did with it, as
 * a small text file that can be sent and looked at later.
 *
 * There is no sound in it, and none can be made from it: of the music only the strength of the beats in three regions
 * is kept, with a rough picture of loudness four times a second.  No names, addresses or passwords either.
 *
 * Lines: G = settings, A = beats' strength (three characters per audio hop), S = tone picture, M = what was understood,
 * B = a beat, K = a kick, D = a drop, E = what the lights play, L = light on the twelve profiles, H = heads, P = speed.
 */
class TestRecorder(settings: String, val seconds: Float = 120f) {
    private val out = StringBuilder(120_000)
    private val hops = StringBuilder(); private val tones = FloatArray(BeatTracker.SHAPE); private var toneN = 0
    private var t = 0f; private var slow = 0f; private var lights = 0f; private var sec = 0f
    private var frames = 0; private var longest = 0f; private var jump = 0f
    private var lastBeat = -1; private var lastKick = -1; private var lastDrop = -1; private var lastLook = ""
    private var before: FloatArray? = null
    @Volatile var done = false; private set
    val left: Float get() = (seconds - t).coerceAtLeast(0f)

    init { line("# GeoVila Light Studio - proba: numai ritm si lumini, fara sunet"); line("G $settings") }

    private fun line(s: String) { out.append(s).append('\n') }
    private fun ch(v: Float) = CODE[(v.coerceIn(0f, 1f) * 63f + 0.5f).toInt()]
    private fun n1(v: Float) = if (v.isNaN()) "-" else "%.1f".format(java.util.Locale.ROOT, v)
    private fun n2(v: Float) = "%.2f".format(java.util.Locale.ROOT, v)

    /** One audio hop (called on the thread that listens). */
    @Synchronized fun hop(b: BeatTracker, shape: FloatArray) {
        if (done) return
        for (v in b.last) hops.append(ch(sqrt(v / RISE)))
        for (i in tones.indices) tones[i] += shape[i]; toneN++
        if (toneN >= 21) {
            line("A $hops"); hops.setLength(0)
            line("S " + String(CharArray(tones.size) { ch(tones[it] / toneN) })); tones.fill(0f); toneN = 0
        }
    }

    /** One frame of the show (called on the engine thread). */
    @Synchronized fun frame(dt: Float, heard: AudioFeatures, fr: EngineFrame, st: ShowState, ledFps: Float, errors: Int) {
        if (done) return
        t += dt; slow += dt; lights += dt; sec += dt; frames++; longest = max(longest, dt)
        val at = n2(t)
        if (heard.beatCount != lastBeat) { if (lastBeat >= 0) line("B $at ${heard.beatCount} ${heard.meter} ${n1(heard.bpm)}"); lastBeat = heard.beatCount }
        if (heard.kickCount != lastKick) { if (lastKick >= 0) line("K $at"); lastKick = heard.kickCount }
        if (heard.dropCount != lastDrop) { if (lastDrop >= 0) line("D $at"); lastDrop = heard.dropCount }
        val look = "${st.mode.name} ${st.partyStyle.let { if (it.startsWith(UserShow.PREFIX)) "propriu" else it }} ${fr.effectId} ${fr.paletteId} ${fr.choreo.name} ${fr.moment.part.name} ${fr.quick?.name ?: "-"}${if (st.blackout) " stins" else ""}"
        if (look != lastLook) { lastLook = look; line("E $at $look") }
        val d = fr.preview.d
        before?.let { p -> if (p.size == d.size) { var s = 0f; for (i in d.indices) s += kotlin.math.abs(d[i] - p[i]); jump = max(jump, s / d.size) } }; before = d
        if (slow >= 0.25f) { slow = 0f; val m = fr.moment
            line("M $at ${n1(heard.loudDb)} ${n1(heard.fullDb)} ${n2(heard.energy)} ${n2(m.energy)} ${n2(m.tension)} ${n2(heard.buildup)} ${n2(heard.bpmConfidence)} ${n2(heard.sub)} ${n2(heard.level)} ${if (heard.silent) "liniste" else if (heard.breakdown) "pauza" else "muzica"}") }
        if (lights >= 0.1f) { lights = 0f; val per = d.size / NUM_PROFILES
            line("L $at " + String(CharArray(NUM_PROFILES) { c -> var s = 0f; for (i in c * per until (c + 1) * per) s += d[i]; ch(s / per) }) + " " + ch(jump)); jump = 0f }
        if (sec >= 1f) {
            line("P $at ${n1(frames / sec)} ${n1(ledFps)} ${(longest * 1000).toInt()} $errors ${n1(fr.powerW)}")
            if (fr.heads.isNotEmpty()) line("H $at " + fr.heads.joinToString(" ") { "${n2(it.px)},${n2(it.py)},${n2(it.dimmer)}" })
            sec = 0f; frames = 0; longest = 0f
        }
        if (t >= seconds) done = true
    }

    @Synchronized fun stop() { done = true }
    @Synchronized fun text(): String = out.toString()

    companion object {
        private const val CODE = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz+-"
        private const val RISE = 2.5f
        /** The hops of a recording, as they were fed to the beat tracker: low, mid, high and the tone picture of that quarter second. */
        fun hops(text: String): List<Pair<FloatArray, FloatArray>> {
            val res = ArrayList<Pair<FloatArray, FloatArray>>(); var a = ""
            for (l in text.lineSequence()) when {
                l.startsWith("A ") -> a = l.substring(2)
                l.startsWith("S ") -> { val s = FloatArray(BeatTracker.SHAPE) { CODE.indexOf(l[2 + it]) / 63f }
                    for (i in 0 until a.length / 3) res += FloatArray(3) { k -> val v = CODE.indexOf(a[i * 3 + k]) / 63f; v * v * RISE } to s }
            }
            return res
        }
    }
}
