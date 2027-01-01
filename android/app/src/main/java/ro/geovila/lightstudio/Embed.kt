package ro.geovila.lightstudio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.QuickFx
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.SlowMood
import ro.geovila.lightstudio.core.configFromJson
import ro.geovila.lightstudio.ui.AskActivity
import ro.geovila.lightstudio.ui.MainActivity
import ro.geovila.lightstudio.ui.headsPlaced
import ro.geovila.lightstudio.ui.onSync2
import kotlin.math.pow

/**
 * Light Studio as a part of the GeoVila app.  GeoVila shows what the lights do and commands them from its own pages
 * ([status], [run]), and opens any page of this one by itself ([intent]), with the way back to where it came from ([leave]).
 * Nothing here is used when Light Studio is installed alone.
 */
object Embed {
    const val PAGE = "page"
    const val START = "start"
    /** The pages GeoVila may open, each alone, with the way back to it.  The lights themselves are a page of GeoVila. */
    val PAGES = listOf("fire", "speaker", "heads", "where", "fun", "sync", "studio", "setup")
    /** The first time it is used since the phone started it, Super Sync is the one chosen, as in the app alone. */
    @Volatile private var woken = false

    fun inside(context: Context) = context.packageName != "ro.geovila.lightstudio"

    /** One page; or, with [start], only the questions of Android (the microphone, the sound of the phone), over GeoVila, and then the lights. */
    fun intent(context: Context, page: String?, start: Boolean): Intent = if (start) Intent(context, AskActivity::class.java)
        else Intent(context, MainActivity::class.java).putExtra(PAGE, page?.takeIf { it in PAGES } ?: "setup")

    /** What the notification opens: the app the lights are in. */
    fun home(context: Context): Intent = (if (inside(context)) context.packageManager.getLaunchIntentForPackage(context.packageName) else null) ?: Intent(context, MainActivity::class.java)

    /** Back to GeoVila, also when this page was opened from the notification and GeoVila is not behind it. */
    fun leave(a: Activity) {
        if (a.isTaskRoot) a.packageManager.getLaunchIntentForPackage(a.packageName)?.let { a.startActivity(it) }
        a.finish()
    }

    fun wake() {
        if (woken) return
        woken = true
        if (!ShowController.live && !ShowController.config.value.guestMode) ShowController.superSync2(ShowController.maxWanted())
    }

    /** Everything GeoVila shows, in one piece. */
    fun status(context: Context): JSONObject {
        val s = ShowController.state.value; val cfg = ShowController.config.value; val live = ShowController.live; val fire = Fireplace.state.value
        if (!live) wake()
        val sync = s.onSync2(); val slow = SlowMood.entries.firstOrNull { it.on(s) }
        val o = JSONObject().put("live", live).put("dark", s.blackout).put("version", BuildConfig.VERSION_NAME)
            .put("bright", s.brightness.toDouble()).put("day", s.day).put("wifi", ShowController.wifiNow())
            .put("mood", when { s.blackout -> ""; sync -> "sync"; slow != null -> slow.name; s.mode == Mode.CHALET -> "warm"; else -> "other" })
            .put("title", when { s.blackout -> "Stinse"; sync -> "Super Sync"; slow != null -> slow.label.removePrefix("🧠 "); s.mode == Mode.CHALET -> "Lumină caldă"; else -> s.mode.label })
            .put("heads", cfg.fixtures.size)
        ShowController.otherController.value?.let { o.put("other", it) }
        val f = ShowController.frame.value
        if (live && sync && !f.silent) f.sync2?.let { o.put("bpm", it.bpm.toInt()).put("part", it.section.label) }
        if (cfg.fireplace.enabled) o.put("fire", JSONObject().put("level", fire.level).apply { fire.on?.let { put("on", it) } })
        val out = Speaker.output(context)
        o.put("sound", JSONObject().put("name", out.name).put("bluetooth", out.bluetooth).put("volume", Speaker.volume(context) * 100 / Speaker.maxVolume(context)))
        o.put("moods", JSONArray().apply {
            fun one(id: String, name: String, c: List<Int>) { put(JSONObject().put("id", id).put("name", name).put("colours", JSONArray(c.map { "#%06X".format(it and 0xFFFFFF) }))) }
            one("sync", "Super Sync", listOf(0x7C5CFF, 0x22D3EE)); one("warm", "Lumină caldă", listOf(0xFFE2B0, 0xF0A24A))
            for (m in SlowMood.entries) one(m.name, m.label.removePrefix("🧠 "), m.colours)
        })
        return o.put("set", settings(s, live))
    }

    /** What stands behind the lights: which of them answers, where the heads shine, what they listen to, and what the last check found. */
    private fun settings(s: ShowState, live: Boolean): JSONObject {
        val cfg = ShowController.config.value; val link = ShowController.status.value; val check = ShowController.ledCheck.value; val (ready, all) = headsPlaced(cfg)
        fun answers(used: Boolean, online: Boolean) = when { !used -> "off"; !live -> ""; online -> "ok"; else -> "none" }
        return JSONObject().put("led", answers(cfg.ledNode.enabled, link.ledOnline)).put("dmx", answers(cfg.dmxNode.enabled, link.dmxOnline)).put("since", ShowController.liveSeconds())
            .put("placed", ready).put("toPlace", all).put("headsOn", s.headsEnabled)
            .put("source", s.source).put("phone", ShowController.phoneAudioPossible).put("owner", ShowController.ownerPhone.value).put("max", ShowController.maxDrop.value)
            .put("sleep", ShowController.sleep.value?.let { (it.leftS(System.currentTimeMillis()) + 59) / 60 } ?: 0)
            .put("check", JSONObject().put("running", check.running).put("text", check.text).apply { check.ok?.let { put("ok", it) } })
    }

    /**
     * The wall as it is lit at this moment: [ROWS] heights of the 12 profiles from the top down, as the eye sees them, one byte
     * for each colour; and the two heads, each with its colour and its light.  Only while the lights run: asked 20 times a second.
     */
    fun frame(): JSONObject {
        if (!ShowController.live) return JSONObject()
        ShowController.watch()
        val f = ShowController.frame.value; val rows = f.rows; val d = f.leds; val b = ByteArray(12 * ROWS * 3); var n = 0
        for (r in ROWS - 1 downTo 0) { val from = r * rows / ROWS; val to = maxOf(from + 1, (r + 1) * rows / ROWS)
            for (c in 0 until 12) for (ch in 0..2) { var v = 0f; for (q in from until to) v += d.getOrElse((c * rows + q) * 3 + ch) { 0f }
                b[n++] = ((v / (to - from)).coerceIn(0f, 1f).pow(0.45f) * 255f).toInt().toByte() } }
        val o = JSONObject().put("wall", android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP))
        if (ShowController.config.value.fixtures.isNotEmpty()) o.put("heads", JSONArray().apply { for (h in f.heads) put(JSONObject().put("c", "#%06X".format(h.rgb and 0xFFFFFF)).put("l", (h.dimmer.coerceIn(0f, 1f) * 100).toInt())) })
        f.quick?.let { o.put("quick", it.name) }
        return o
    }
    private const val ROWS = 14

    /**
     * One thing to do.  False: it cannot be done from here, because Android has to ask something first (the microphone, the
     * sound of the phone); GeoVila then opens [AskActivity], which asks and starts.
     */
    fun run(context: Context, what: String, value: String): Boolean {
        when (what) {
            "start" -> return start(context)
            "stop" -> if (ShowController.live) ShowController.requestStop(context)
            "dark" -> ShowController.blackout(value == "1")
            "bright" -> value.toFloatOrNull()?.takeIf { it.isFinite() }?.let { v -> ShowController.setState { it.copy(brightness = v.coerceIn(0.05f, 1f)) } }
            "quick" -> QuickFx.entries.firstOrNull { it.name == value }?.takeIf { ShowController.live }?.let { ShowController.quickFx(it) }
            "day" -> ShowController.setState { it.copy(day = value == "1") }
            "volume" -> value.toFloatOrNull()?.takeIf { it.isFinite() }?.let { Speaker.setVolume(context, Math.round(it.coerceIn(0f, 1f) * Speaker.maxVolume(context))) }
            "louder" -> value.toIntOrNull()?.let { Speaker.setVolume(context, (Speaker.volume(context) + it.coerceIn(-3, 3)).coerceIn(0, Speaker.maxVolume(context))) }
            "key" -> when (value) { "play" -> Speaker.mediaKey(context, Speaker.PLAY_PAUSE); "next" -> Speaker.mediaKey(context, Speaker.NEXT); "previous" -> Speaker.mediaKey(context, Speaker.PREVIOUS) }
            "check" -> ShowController.checkLedNode()
            "headson" -> ShowController.setState { it.copy(headsEnabled = value == "1") }
            "sleep" -> ShowController.sleepIn(value.toIntOrNull()?.coerceIn(0, 240) ?: 0)
            "max" -> { if (!ShowController.ownerPhone.value) return false; ShowController.chooseMax(value == "1") }          // the owner says it, after the PIN
            "source" -> if (value == "mic" || value == "phone" && ShowController.phoneAudioPossible) {
                ShowController.setState { it.copy(source = value) }
                if (value == "phone" && ShowController.live && ShowController.projection == null) return false
            }
            "import" -> {
                require("\"fixtures\"" in value) { "Acesta nu e fișierul cu setările luminilor." }
                val c = try { configFromJson(value) } catch (e: Exception) { throw IllegalArgumentException("Nu am putut citi fișierul.") }
                ShowController.editConfig { old -> c.copy(adminPinHash = c.adminPinHash.ifEmpty { old.adminPinHash }) }
            }
            "fire" -> { if (!Fireplace.hasPermission()) return false; Fireplace.setPower(value == "1") }
            "mood" -> {
                woken = true
                when (value) {
                    "sync" -> ShowController.superSync2(ShowController.maxWanted())
                    "warm" -> ShowController.setState { it.copy(mode = Mode.CHALET, choreo = "auto", duo = "", strobe = false, syncMax = false, blackout = false) }
                    else -> SlowMood.entries.firstOrNull { it.name == value }?.let { m -> ShowController.setState { m.apply(it) } }
                }
                return start(context)
            }
        }
        return true
    }

    private fun start(context: Context): Boolean {
        if (ShowController.live && ShowController.state.value.blackout) { ShowController.blackout(false); return true }
        wake()
        fun ok(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        val s = ShowController.state.value.copy(blackout = false)
        // the quiet ones and the warm light also live without a sound: no question is worth it; the others follow the song
        val quiet = s.mode == Mode.CHALET || SlowMood.entries.any { it.on(s) }
        if (!quiet && s.needsMusic && (!ok(Manifest.permission.RECORD_AUDIO) || s.source == "phone" && ShowController.phoneAudioPossible && ShowController.projection == null)) return false
        if (ShowController.live) return true
        if (Build.VERSION.SDK_INT >= 33 && !(ok(Manifest.permission.POST_NOTIFICATIONS) && ok(Manifest.permission.NEARBY_WIFI_DEVICES))) return false
        if (s.onSync2() && ShowController.maxWanted()) ShowController.syncMax(true)
        ShowController.requestStart(context)
        return true
    }
}
