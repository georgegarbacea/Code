package ro.geovila.lightstudio.core

import kotlin.math.abs
import kotlin.math.max

/**
 * The diary of a Super Sync session, one JSON object on a line: what was heard, what was decided and why, and what was sent
 * to the panels and the heads.  With a film of the room it shows how late the light really is (`tools/film_sync.py`).
 *
 * There is no sound in it, and no name, address or password.  Times are seconds since the beginning of the session, on the
 * clock of the show; "mark" lines are the white flashes at the beginning, by which film and diary are laid over each other.
 *
 * [sink] gets finished lines and must not make the show wait: the caller writes them from another thread.
 */
class SyncTrace(private val sink: (String) -> Unit, app: String, date: String, cfg: AppConfig, st: ShowState, val seconds: Float = 900f) {
    var t = 0f; private set
    @Volatile var done = false; private set
    var lines = 0; private set
    private var fast = 9f; private var slow = 9f; private var sec = 0f; private var frames = 0; private var longest = 0f; private var work = 0f
    private var beat = -1; private var kick = -1; private var snare = -1; private var drop = -1; private var look = ""; private var error = ""
    private var wall = 0f; private val head = FloatArray(8); private var wallUp = 0f; private var wallFrom = 0f; private val headUp = FloatArray(8)
    private val fixtures = cfg.fixtures.map { it to cfg.profile(it.profileId) }
    private var settings = st.sync2

    init {
        out("start", "\"format\":\"geovila-sync-2\",\"app\":${q(app)},\"date\":${q(date)},\"profiles\":$NUM_PROFILES,\"rows\":${cfg.rows},\"ledFps\":${cfg.ledNode.fps},\"dmxFps\":${cfg.dmxNode.fps}," +
            "\"dmxOn\":${cfg.dmxNode.enabled},\"brightness\":${n(st.brightness)},\"master\":${n(st.master)},\"headsLevel\":${n(st.headsLevel)},\"heads\":[" + fixtures.joinToString(",") { (f, p) -> "{\"address\":${f.address},\"channels\":${p?.channels ?: 0},\"floor\":${f.onFloor}}" } + "]")
        settings(st.sync2, cfg)
        out("note", "\"text\":\"audioOffsetMs, motionOffsetMs and headsOffsetMs are settings, not measurements; delays of controllers and motors are known only from a film\"")
    }

    private fun out(kind: String, body: String) { lines++; sink("{\"k\":\"$kind\",\"t\":${"%.3f".format(java.util.Locale.ROOT, t)}${if (body.isEmpty()) "" else ",$body"}}") }
    private fun settings(s: Sync2Settings, cfg: AppConfig) { settings = s
        out("settings", "\"preset\":${q(s.preset)},\"genre\":${q(s.genre)},\"showIntensity\":${s.intensity},\"bassSensitivity\":${s.bass},\"movement\":${s.movement},\"diversity\":${s.diversity},\"colour\":${s.colour},\"dropImpact\":${s.drop},\"complexity\":${s.complexity},\"white\":${s.white},\"auto\":${s.auto}," +
            "\"audioOffsetMs\":${s.audioOffsetMs},\"ledOffsetMs\":${max(0, cfg.headsOffsetMs)},\"dmxOffsetMs\":${max(0, -cfg.headsOffsetMs)},\"movingHeadMotionOffsetMs\":${s.motionOffsetMs},\"beatPrediction\":${s.beatPrediction},\"beatConfidence\":${s.beatConfidence},\"motionSmoothing\":${s.motionSmoothing}") }

    /** A white flash of the wall and the heads at the beginning; [film] says whether the phone clicked with it. */
    @Synchronized fun mark(n: Int, film: Boolean) { if (!done) out("mark", "\"n\":$n,\"click\":$film") }
    /** Something the owner did: a button of the feedback, a preset. */
    @Synchronized fun user(what: String) { if (!done) out("user", "\"v\":${q(what)}") }

    /** One frame of the show, [engineMs] = how long it took to make. [events] = what the director has just decided. */
    @Synchronized fun frame(dt: Float, heard: AudioFeatures, fr: EngineFrame, v: Sync2View?, st: ShowState, cfg: AppConfig, events: List<String>, engineMs: Float, ledFps: Float, dmxFps: Float, errors: Int, lastError: String) {
        if (done) return
        t += dt; fast += dt; slow += dt; sec += dt; frames++; longest = max(longest, dt); work += engineMs
        if (st.sync2 != settings) settings(st.sync2, cfg)
        if (heard.beatCount != beat) { if (beat >= 0) out("beat", "\"n\":${heard.beatCount},\"bpm\":${n(heard.bpm)},\"conf\":${n(heard.bpmConfidence)}"); beat = heard.beatCount }
        if (heard.kickCount != kick) { if (kick >= 0) out("kick", ""); kick = heard.kickCount }
        if (heard.snareCount != snare) { if (snare >= 0) out("snare", ""); snare = heard.snareCount }
        if (heard.dropCount != drop) { if (drop >= 0) out("dropHeard", ""); drop = heard.dropCount }
        for (e in events) out("decision", e)
        // ---- light that comes up: the moment it is asked for, for the wall (mean of the squares, as the eye adds light up) and for each head
        val d = fr.preview.d; var w = 0f; for (i in d.indices step 3) { val m = max(d[i], max(d[i + 1], d[i + 2])); w += m * m }; w /= d.size / 3
        if (w > wall + 0.004f) { if (wallUp == 0f) wallFrom = t; wallUp += w - wall } else { if (wallUp > 0.02f) out("rise", "\"who\":\"wall\",\"at\":${"%.3f".format(java.util.Locale.ROOT, wallFrom)},\"by\":${n(wallUp)}"); wallUp = 0f }
        wall = w
        for ((i, h) in fr.heads.withIndex()) if (i < head.size) { if (h.dimmer > head[i] + 0.15f && headUp[i] <= 0f) { out("rise", "\"who\":\"head${i + 1}\",\"at\":${"%.3f".format(java.util.Locale.ROOT, t)},\"by\":${n(h.dimmer - head[i])}"); headUp[i] = 0.12f } else headUp[i] = max(0f, headUp[i] - dt); head[i] = h.dimmer }
        val now = "${st.mode.name} ${st.duo} ${fr.effectId} ${fr.paletteId}${if (st.blackout) " off" else ""}"
        if (now != look) { look = now; out("show", "\"mode\":${q(st.mode.name)},\"duo\":${q(st.duo)},\"effect\":${q(fr.effectId)},\"palette\":${q(fr.paletteId)},\"blackout\":${st.blackout}") }
        if (fast >= 0.1f) { fast = 0f
            val per = d.size / NUM_PROFILES
            val profiles = (0 until NUM_PROFILES).joinToString("") { c -> val s = FloatArray(3); for (i in c * per until (c + 1) * per) s[i % 3] += d[i]; "%02x%02x%02x".format(byte(3f * s[0] / per), byte(3f * s[1] / per), byte(3f * s[2] / per)) }
            out("frame", (if (v == null) "" else "\"bpm\":${n(v.bpm)},\"phase\":${n(heard.beatPhase)},\"energy\":${v.energy},\"level\":${v.level},\"bands\":[${v.bands.joinToString(",")}],\"section\":${q(v.section.name)},\"sectionConf\":${v.sectionConfidence},\"dropChance\":${v.dropChance},\"budget\":${v.budget},") +
                "\"db\":${n(heard.loudDb)},\"silent\":${heard.silent},\"light\":${n(kotlin.math.sqrt(w))},\"profiles\":\"$profiles\",\"heads\":[" + fr.heads.withIndex().joinToString(",") { (i, it) -> val pt = fixtures.getOrNull(i)?.let { (f, p) -> p?.let { FixtureDmx.angles(f, it, fr.heads[i].px, fr.heads[i].py) } }
                    "{\"x\":${n(it.px)},\"y\":${n(it.py)},\"pan\":${n(pt?.first ?: Float.NaN)},\"tilt\":${n(pt?.second ?: Float.NaN)},\"dim\":${n(it.dimmer)},\"rgb\":\"%06x\",\"ring\":\"%06x\"}".format(it.rgb and 0xFFFFFF, it.ring and 0xFFFFFF) } + "]")
        }
        if (slow >= 0.5f) { slow = 0f
            for ((f, p) in fixtures) if (p != null) { val from = f.address - 1; val ch = p.channels; if (from >= 0 && from + ch <= fr.dmx.size) out("dmx", "\"address\":${f.address},\"values\":[${(from until from + ch).joinToString(",") { (fr.dmx[it].toInt() and 255).toString() }}]") }
        }
        if (lastError != error) { error = lastError; if (error.isNotEmpty()) out("error", "\"text\":${q(error.filterNot { it.isDigit() })}") }      // an address is made of digits
        if (sec >= 1f) {
            out("speed", "\"fps\":${n(frames / sec)},\"ledFps\":${n(ledFps)},\"dmxFps\":${n(dmxFps)},\"engineMs\":${n(work / frames)},\"longestMs\":${(longest * 1000).toInt()},\"ledUniverses\":${fr.universes.size},\"sendErrors\":$errors,\"powerW\":${n(fr.powerW)},\"analysisUs\":${v?.analysisUs ?: 0},\"directorUs\":${v?.directorUs ?: 0}")
            sec = 0f; frames = 0; longest = 0f; work = 0f
        }
        if (t >= seconds) stop()
    }

    @Synchronized fun stop() { if (done) return; out("end", "\"lines\":${lines + 1}"); done = true }

    companion object {
        fun n(v: Float) = if (v.isNaN() || abs(v) > 1e6f) "null" else "%.2f".format(java.util.Locale.ROOT, v).trimEnd('0').trimEnd('.')
        fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""
        private fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
    }
}
