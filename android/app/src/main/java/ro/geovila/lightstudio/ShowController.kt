package ro.geovila.lightstudio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import ro.geovila.lightstudio.core.AppConfig
import ro.geovila.lightstudio.core.ArtNet
import ro.geovila.lightstudio.core.AudioAnalyzer
import ro.geovila.lightstudio.core.AudioFeatures
import ro.geovila.lightstudio.core.DemoSynth
import ro.geovila.lightstudio.core.HeadState
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.ShowEngine
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.TestPattern
import ro.geovila.lightstudio.core.configFromJson
import ro.geovila.lightstudio.core.sanitize
import ro.geovila.lightstudio.core.toJson
import java.io.File
import java.security.MessageDigest

/** What the screen draws: a snapshot of the last rendered frame plus live status. */
class UiFrame(
    val rows: Int = 28, val leds: FloatArray = FloatArray(12 * 28 * 3), val heads: List<HeadState> = emptyList(),
    val effect: String = "", val section: String = "", val style: String = "", val program: String = "",
    val bpm: Float = 0f, val level: Float = 0f, val bass: Float = 0f, val mid: Float = 0f, val high: Float = 0f,
    val bands: FloatArray = FloatArray(32), val beatCount: Int = 0, val powerW: Float = 0f, val standby: Boolean = false,
    val limited: Boolean = false, val silent: Boolean = true, val t: Float = 0f, val micDb: Float = -120f,
    val gateDb: Float = -64f, val learning: Boolean = false, val micSilent: Boolean = true,
)

data class LinkStatus(
    val live: Boolean = false, val wifi: Boolean = false, val ledOnline: Boolean = false, val dmxOnline: Boolean = false,
    val mic: String = "oprit", val localIp: String = "", val error: String = "", val packets: Long = 0, val fps: Float = 0f, val ledFps: Float = 0f,
    val nodes: List<String> = emptyList(), val testing: Boolean = false,
)

/**
 * Owns the show: configuration, live state, the engine thread, audio input and the Art-Net link.
 * The engine always renders the on-screen preview; packets are sent and the microphone is opened only
 * while the show is live, i.e. after the user pressed START (foreground service running).
 */
@SuppressLint("StaticFieldLeak")
object ShowController {
    private lateinit var app: Context
    private var initialised = false
    val config = MutableStateFlow(AppConfig())
    val state = MutableStateFlow(ShowState())
    private val _frame = MutableStateFlow(UiFrame())
    val frame: StateFlow<UiFrame> = _frame
    private val _status = MutableStateFlow(LinkStatus())
    val status: StateFlow<LinkStatus> = _status
    val adminUnlocked = MutableStateFlow(false)
    val demoAudio = MutableStateFlow(false)

    private lateinit var engine: ShowEngine
    private var link: ArtNetLink? = null
    @Volatile private var analyzer = AudioAnalyzer(44100, 512).also { it.adaptive = false }
    @Volatile private var engineThread: Thread? = null
    @Volatile private var uiVisible = false
    @Volatile var live = false; private set
    @Volatile private var micThread: Thread? = null
    @Volatile private var micState = "oprit"
    @Volatile private var micRetryAt = 0L
    @Volatile var dmxOverride: Map<Int, Int>? = null     // admin channel tester: absolute channel (1-based) → value
    @Volatile private var pendingConfig: AppConfig? = null
    private var lastLayout: Pair<Int, Int>? = null
    private var layoutSince = 0L
    private val lock = Any()

    fun init(context: Context) {
        if (initialised) return
        app = context.applicationContext
        val f = File(app.filesDir, "config.json")
        val cfg = try { if (f.exists()) configFromJson(f.readText()) else AppConfig() } catch (e: Exception) { AppConfig() }
        config.value = cfg
        engine = ShowEngine(cfg)
        Fireplace.init(app)
        val prefs = app.getSharedPreferences("show", Context.MODE_PRIVATE)
        state.value = ShowState(
            mode = runCatching { Mode.valueOf(prefs.getString("mode", "CHALET")!!) }.getOrDefault(Mode.CHALET),
            brightness = prefs.getFloat("brightness", 0.7f), headsLevel = prefs.getFloat("heads", 0.7f),
            warmKelvin = prefs.getFloat("kelvin", 2700f), partyStyle = prefs.getString("style", "auto")!!,
            loungeScene = prefs.getString("scene", "auto")!!, noMusic = prefs.getBoolean("noMusic", false),
            virtualBpm = prefs.getFloat("virtualBpm", 110f),
            source = if (Build.VERSION.SDK_INT < 29) "mic" else if (!prefs.getBoolean("sourceV2", false)) "phone" else prefs.getString("source", "phone")!!,
            lightDelayMs = prefs.getInt("lightDelay", -1),
        )
        welcome.value = !prefs.getBoolean("welcomeSeen", false)
        initialised = true
    }

    // ------------------------------------------------------------------ configuration
    fun updateConfig(c: AppConfig) {
        val s = sanitize(c)
        val old = config.value
        config.value = s
        if (s.copy(fireplace = old.fireplace) != old) pendingConfig = s      // the fireplace is not part of the light engine
        try { File(app.filesDir, "config.json").writeText(s.toJson()) } catch (_: Exception) {}
    }

    inline fun editConfig(block: (AppConfig) -> AppConfig) = updateConfig(block(config.value))

    fun setState(block: (ShowState) -> ShowState) {
        val s = block(state.value)
        state.value = s
        app.getSharedPreferences("show", Context.MODE_PRIVATE).edit()
            .putString("mode", s.mode.name).putFloat("brightness", s.brightness).putFloat("heads", s.headsLevel)
            .putFloat("kelvin", s.warmKelvin).putString("style", s.partyStyle).putString("scene", s.loungeScene)
            .putBoolean("noMusic", s.noMusic).putFloat("virtualBpm", s.virtualBpm).putString("source", s.source).putBoolean("sourceV2", true).putInt("lightDelay", s.lightDelayMs).apply()
    }

    fun setTest(tp: TestPattern?) { if (initialised) engine.test = tp }

    // ------------------------------------------------------------------ admin PIN
    private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(("geovila:$s").toByteArray()).joinToString("") { "%02x".format(it) }
    /** The PIN in force: the one set in Settings, else the owner's PIN built into the app (1234 only in test builds). */
    private val pinHash: String get() = config.value.adminPinHash.ifEmpty { BuildConfig.DEFAULT_PIN_HASH }
    val pinIsDefault: Boolean get() = pinHash.isEmpty()
    fun checkPin(pin: String): Boolean {
        val h = pinHash
        val ok = if (h.isEmpty()) pin == "1234" else sha(pin) == h
        if (ok) adminUnlocked.value = true
        return ok
    }
    fun setPin(pin: String) = editConfig { it.copy(adminPinHash = sha(pin)) }
    fun lockAdmin() { adminUnlocked.value = false }

    // ------------------------------------------------------------------ lifecycle
    fun onUiVisible(visible: Boolean) { uiVisible = visible; if (visible) ensureEngine() }

    private fun ensureEngine() {
        synchronized(lock) {
            if (engineThread?.isAlive == true) return
            val t = Thread({ loop() }, "show-engine").apply { priority = Thread.MAX_PRIORITY - 1 }
            engineThread = t
            t.start()
            // once a second, off the show thread: other phones, the speaker, discovery, the status line
            Thread({ housekeeping(t) }, "show-housekeeping").apply { isDaemon = true; start() }
        }
    }

    // ---- one phone at a time (see Presence)
    @Volatile private var presence: Presence? = null
    @Volatile private var startedAt = 0L
    /** Name of another phone that drives the lights right now (null: none). */
    val otherController = MutableStateFlow<String?>(null)
    /** Set when another phone took the lights over from this one. */
    val takenOverBy = MutableStateFlow<String?>(null)
    private val myId: String by lazy {
        val p = app.getSharedPreferences("show", Context.MODE_PRIVATE)
        p.getString("deviceId", null) ?: java.util.UUID.randomUUID().toString().take(12).also { p.edit().putString("deviceId", it).apply() }
    }
    private val myName: String by lazy {
        (try { android.provider.Settings.Global.getString(app.contentResolver, "device_name") } catch (_: Exception) { null })
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL
    }

    /** Once a second from the engine loop: say whether we drive the lights, and give way to a newer START. */
    private fun presenceTick() {
        val pr = presence ?: Presence(app, myId, myName).also { presence = it; it.start() }
        if (live) pr.announce(true, startedAt)
        val other = pr.liveOther()
        otherController.value = other?.name
        if (live && other != null && Presence.yields(startedAt, myId, other.startedAt, other.id)) {
            takenOverBy.value = other.name
            stopLive(blackout = false)                // the other phone is already sending: no blink
            try { app.stopService(Intent(app, ShowService::class.java)) } catch (_: Exception) {}
        }
    }

    /** START: called by the foreground service once it is running. */
    fun goLive() {
        if (live) return
        startedAt = System.currentTimeMillis()
        takenOverBy.value = null
        setState { it.copy(blackout = false) }
        link = ArtNetLink(app).also { it.start() }
        live = true
        micRetryAt = 0L
        ensureEngine()          // the engine loop opens the microphone only while a mode actually listens to music
    }

    /** STOP: lights off first (blackout frames), then the link and the microphone are released. */
    fun stopLive(blackout: Boolean = true) {
        if (!live) return
        live = false
        stopMic()
        dropProjection()
        presence?.let { pr -> Thread({ pr.announce(false, startedAt) }, "presence-bye").start() }
        val l = link
        if (l != null && !blackout) { Thread({ l.stop() }, "link-stop").start() }
        else if (l != null) {
            val cfg = config.value
            val (leds, dmx) = synchronized(lock) { engine.blackoutFrames() }
            val unis = engine.mapper.universes
            // network calls are not allowed on the main thread: send the blackout from a worker and wait briefly
            l.dropQueued()                  // no show frame may arrive after the blackout
            val t = Thread({
                repeat(4) {
                    if (cfg.ledNode.enabled) leds.forEachIndexed { i, d -> l.sendDmx(cfg.ledNode.ip, unis[i], d) }
                    if (dmx != null) l.sendDmx(cfg.dmxNode.ip, cfg.dmxNode.universe, dmx)
                    try { Thread.sleep(40) } catch (_: InterruptedException) {}
                }
                l.stop()
            }, "blackout")
            t.start()
            try { t.join(1200) } catch (_: InterruptedException) {}
        }
        link = null
        engine.test = null
        dmxOverride = null
        _status.value = _status.value.copy(live = false, ledOnline = false, dmxOnline = false, mic = "oprit", testing = false)
    }

    /** First launch on a phone: three short steps for the guests (hidden once they tap "Am înțeles"). */
    val welcome = MutableStateFlow(false)
    fun dismissWelcome() { welcome.value = false; app.getSharedPreferences("show", Context.MODE_PRIVATE).edit().putBoolean("welcomeSeen", true).apply() }

    /** Is the phone on a Wi-Fi network right now (the lights can only be reached through the chalet's Wi-Fi)? */
    fun wifiNow(): Boolean = try {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true ||
            cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
    } catch (_: Exception) { true }

    fun requestStart(context: Context) {
        ContextCompat.startForegroundService(context, Intent(context, ShowService::class.java))
    }

    fun requestStop(context: Context) {
        context.stopService(Intent(context, ShowService::class.java))
        stopLive()
    }

    fun blackout(on: Boolean) = setState { it.copy(blackout = on) }

    fun discover() { val l = link ?: return; val c = config.value; Thread({ l.poll(c.ledNode.ip, c.dmxNode.ip) }, "artpoll").start() }

    // ------------------------------------------------------------------ audio
    fun hasMicPermission() = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // ---- the phone's own sound (Android 10+): Android's audio playback capture, granted once per show
    /** Consent from the system dialog, waiting for the service to switch to the media-projection type. */
    @Volatile var pendingProjection: Pair<Int, Intent>? = null
    @Volatile var projection: MediaProjection? = null; private set
    val phoneAudioPossible get() = Build.VERSION.SDK_INT >= 29

    /** The system dialog that lets this app hear what the phone plays (the whole screen: needed for the sound). */
    fun captureIntent(ctx: Context): Intent {
        val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
        return if (Build.VERSION.SDK_INT >= 34) mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else mpm.createScreenCaptureIntent()
    }

    /** Asks the screen to show the system dialog for the phone's sound (the activity owns the launcher). */
    val phoneAudioAsk = MutableStateFlow(0)
    fun requestPhoneAudio() { phoneAudioAsk.value++ }

    /**
     * The phone's sound was refused or could not start. The source stays "from the phone" (the user's choice):
     * the screen shows a button to allow it, and the next START asks again.
     */
    @Volatile var phoneAudioDenied = false
    fun phoneAudioRefused() { phoneAudioDenied = true; releaseMic(); micRetryAt = 0L }

    /** Called by the service right after it became a media-projection foreground service. */
    fun attachProjection(mp: MediaProjection) {
        phoneAudioDenied = false
        val old = projection
        projection = mp
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { if (projection === mp) { projection = null; releaseMic(); micRetryAt = 0L } }
        }, Handler(Looper.getMainLooper()))
        try { old?.stop() } catch (_: Exception) {}
        releaseMic(); micRetryAt = 0L          // the engine loop reopens the capture on the new projection
    }

    private fun dropProjection() { val p = projection; projection = null; try { p?.stop() } catch (_: Exception) {} }

    @Volatile private var micSource = ""

    @SuppressLint("MissingPermission")
    private fun startMic() {
        if (micThread != null) return
        if (!hasMicPermission()) { micState = "fără permisiune"; return }
        val src = state.value.source
        val phone = src == "phone" && phoneAudioPossible
        if (phone && projection == null) { micState = "telefon: fără acord"; return }
        micSource = src
        val t = Thread({
            var rec: AudioRecord? = null
            try {
                val sr = 44100
                val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                if (phone && Build.VERSION.SDK_INT >= 29) {
                    val mp = projection ?: run { micState = "telefon: fără acord"; return@Thread }
                    val conf = AudioPlaybackCaptureConfiguration.Builder(mp)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()
                    rec = AudioRecord.Builder().setAudioPlaybackCaptureConfig(conf)
                        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                        .setBufferSizeInBytes(maxOf(min, 8192)).build()
                    if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); rec = null }
                }
                // VOICE_RECOGNITION: no automatic gain or noise suppression that would hide the beat, at a usable
                // level (Android asks for 90 dB SPL ≈ -22 dBFS).  UNPROCESSED is just as clean but about 18 dB
                // quieter (94 dB SPL ≈ -36 dBFS), so it is only the fallback and gets that gain back.
                var gain = 1f
                if (!phone) for ((s, g) in listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION to 1f, MediaRecorder.AudioSource.UNPROCESSED to 8f, MediaRecorder.AudioSource.MIC to 1f)) {
                    val r = AudioRecord(s, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 4096))
                    if (r.state == AudioRecord.STATE_INITIALIZED) { rec = r; gain = g; break } else r.release()
                }
                val r = rec ?: run { micState = "indisponibil"; return@Thread }
                val an = AudioAnalyzer(sr, 512)
                an.adaptive = !phone                                             // the phone's sound: silence is real silence
                if (!phone) an.ambientDb = roomPrefs().getFloat("ambientDb", Float.NaN)     // the room's noise, learned in earlier shows
                analyzer = an
                r.startRecording()
                micState = "activ"
                val pcm = ShortArray(512); val buf = FloatArray(512)
                var zeros = 0
                // the phone's sound is taken before it leaves for the speaker: a Bluetooth soundbar plays it ~0.2 s
                // later, so the analysis waits as long (a delay line) and the lights land on the beat you hear
                val ring = FloatArray(sr); var w = 0
                while (live && micThread === Thread.currentThread()) {
                    val n = r.read(pcm, 0, pcm.size)       // processed in memory only – nothing is stored or sent
                    if (n <= 0) { Thread.sleep(5); continue }
                    var any = false
                    val d = if (phone) (Speaker.lightDelayMs(state.value.lightDelayMs) * sr / 1000).coerceIn(0, ring.size - 1) else 0
                    for (i in 0 until n) {
                        val v = pcm[i]; if (v.toInt() != 0) any = true
                        val x = v / 32768f * gain
                        if (d == 0) buf[i] = x else { ring[w] = x; buf[i] = ring[(w - d + ring.size) % ring.size]; w = (w + 1) % ring.size }
                    }
                    // Android hands out pure zeros while another app or a call owns the microphone
                    // (from the phone's own sound zeros simply mean that nothing is playing)
                    zeros = if (any) 0 else zeros + 1
                    micState = if (zeros > 170 && !phone) "fără semnal" else "activ"
                    an.sensitivity = state.value.sensitivity
                    an.noiseGateDb = config.value.noiseGateDb
                    an.process(buf, n)
                }
            } catch (e: Exception) { micState = "eroare: ${e.message}" }
            finally { if (!phone) saveAmbient(); try { rec?.stop() } catch (_: Exception) {}; rec?.release(); if (micState == "activ" || micState == "fără semnal") micState = "oprit" }
        }, "mic")
        micThread = t
        t.start()
    }

    private fun stopMic() { val t = micThread; micThread = null; try { t?.join(600) } catch (_: Exception) {}; micState = "oprit" }

    /** Lets the capture thread end on its own (used from the engine loop, which must not block). */
    private fun releaseMic() { micThread = null; micState = "oprit" }

    private fun roomPrefs() = app.getSharedPreferences("room", Context.MODE_PRIVATE)
    private fun saveAmbient() { val v = analyzer.ambientDb; if (!v.isNaN()) roomPrefs().edit().putFloat("ambientDb", v).apply() }

    /** "Learn the silence": with the music off, the next 3 s of room noise become the silence level. */
    fun learnSilence() { if (live && micThread != null) analyzer.learnSilence() }

    fun restartAudio() { if (live) { stopMic(); micRetryAt = 0L } }

    @Volatile private var engineFps = 0f
    @Volatile private var ledFps = 0f

    /** The slow chores, once a second on their own thread so that they never hold up a frame. */
    private fun housekeeping(engineT: Thread) {
        while (engineThread === engineT) {
            try { Thread.sleep(1000) } catch (_: InterruptedException) {}
            if (engineThread !== engineT) break
            try {
                val cfg = config.value; val st = state.value; val l = link
                val useDemo = demoAudio.value || cfg.audioSource == "demo"
                if (live && l != null) {
                    l.pollIfDue(5000, cfg.ledNode.ip, cfg.dmxNode.ip)
                    autoMatch(l, cfg, System.currentTimeMillis())
                }
                if (live) Speaker.poll(app)
                presenceTick()
                _status.value = LinkStatus(
                    live = live, wifi = l?.wifiConnected ?: false, ledOnline = l?.online(cfg.ledNode.ip) ?: false,
                    dmxOnline = l?.online(cfg.dmxNode.ip) ?: false, mic = if (useDemo) "demo" else if (!st.needsMusic) "nefolosit" else micState, localIp = l?.localIp ?: "",
                    error = l?.lastError ?: "", packets = l?.packetsSent ?: 0, fps = engineFps, ledFps = ledFps,
                    nodes = l?.recentNodes()?.groupBy { it.ip }?.map { (ip, ns) -> "${ns[0].shortName.ifBlank { "Nod Art-Net" }} @ $ip · universuri ${ns.flatMap { it.universes }.distinct().sorted().joinToString(", ")}" } ?: emptyList(),
                    testing = engine.test != null || dmxOverride != null,
                )
            } catch (_: Exception) {}
        }
        if (engineThread == null) { presence?.stop(); presence = null; otherController.value = null }
    }

    // ------------------------------------------------------------------ engine loop
    private fun loop() {
        val synth = DemoSynth(44100)
        var demoAn = AudioAnalyzer(44100, 512).also { it.adaptive = false }
        val demoBuf = FloatArray(1470)
        var last = System.nanoTime()
        var ledAcc = 1f; var dmxAcc = 1f; var frames = 0; var fpsT = last; var ledSent = 0
        var next = last
        var idleSince = 0L
        while (true) {
            val now = System.nanoTime()
            val dt = ((now - last) / 1e9f).coerceIn(0.001f, 0.1f)
            last = now
            pendingConfig?.let { c -> pendingConfig = null; synchronized(lock) { engine.applyConfig(c) } }
            val cfg = config.value
            val st = state.value
            val useDemo = demoAudio.value || cfg.audioSource == "demo"
            val ms = System.currentTimeMillis()
            // the microphone is open only while the show is live AND the current mode listens to music
            val wantsMic = live && st.needsMusic && !useDemo
            if (wantsMic && micThread == null && ms >= micRetryAt) { micRetryAt = ms + 1000; startMic() }
            else if (micThread != null && (!wantsMic || micSource != st.source)) { releaseMic(); micRetryAt = 0L }
            val mic: AudioFeatures = when {
                useDemo -> { val n = (dt * 44100).toInt().coerceIn(64, demoBuf.size); synth.render(demoBuf, n); demoAn.sensitivity = st.sensitivity; demoAn.process(demoBuf, n) }
                live && micThread != null -> analyzer.features
                else -> AudioFeatures()
            }
            if (!useDemo && demoAn.features.t > 0f) demoAn = AudioAnalyzer(44100, 512).also { it.adaptive = false }
            // before START the screen is only a preview: music modes are shown on the inner tempo
            val stEff = if (!live && !useDemo && st.needsMusic) st.copy(noMusic = true) else st
            val fr = synchronized(lock) { engine.step(dt, mic, stEff) }
            val a = fr.audio
            val l = link
            if (live && l != null) {            // queued: the sender thread does the (possibly slow) Wi-Fi work
                // frame budget in time, not in whole milliseconds: at 30 FPS every engine frame goes out
                // (comparing "33 ms since the last one" with a jittery clock used to drop every other frame)
                val ledInt = 1f / cfg.ledNode.fps; ledAcc = minOf(ledAcc + dt, 2f * ledInt)
                if (cfg.ledNode.enabled && ledAcc >= ledInt - 0.004f) {
                    ledAcc = (ledAcc - ledInt).coerceAtLeast(0f); ledSent++
                    fr.universes.forEachIndexed { i, d -> l.queueDmx(cfg.ledNode.ip, engine.mapper.universes[i], d) }
                }
                val dmx = fr.dmx
                val dmxInt = 1f / cfg.dmxNode.fps; dmxAcc = minOf(dmxAcc + dt, 2f * dmxInt)
                if (dmx != null && dmxAcc >= dmxInt - 0.004f) {
                    dmxAcc = (dmxAcc - dmxInt).coerceAtLeast(0f)
                    dmxOverride?.let { o -> for ((ch, v) in o) if (ch in 1..512) dmx[ch - 1] = v.toByte() }
                    l.queueDmx(cfg.dmxNode.ip, cfg.dmxNode.universe, dmx)
                }
            }
            frames++
            if (now - fpsT > 1_000_000_000L) { engineFps = frames * 1e9f / (now - fpsT); ledFps = ledSent * 1e9f / (now - fpsT); frames = 0; ledSent = 0; fpsT = now }
            if (uiVisible) _frame.value = UiFrame(
                rows = fr.preview.rows, leds = fr.preview.d, heads = fr.heads, effect = fr.effectName, section = fr.section, style = fr.styleName,
                program = fr.program.label, bpm = a.bpm, level = a.level, bass = a.bass, mid = a.mid, high = a.high, bands = a.bands,
                beatCount = a.beatCount, powerW = fr.powerW, standby = fr.standby, limited = fr.safetyLimited, silent = a.silent, t = (now / 1_000_000_000.0 % 100000.0).toFloat(), micDb = mic.rmsDb, gateDb = mic.gateDb, learning = mic.learning, micSilent = mic.silent,
            )
            // nothing to do when the screen is off and the show is not live: stop the thread
            if (!live && !uiVisible) { if (idleSince == 0L) idleSince = ms else if (ms - idleSince > 3000) {
                presence?.stop(); presence = null; otherController.value = null
                synchronized(lock) { engineThread = null }; return } } else idleSince = 0L
            // a steady beat of frames: each one is due a fixed time after the previous one was due (not after it
            // finished), so a late frame does not push all the following ones and the motion stays even
            val target = if (live || uiVisible) 33_333_333L else 200_000_000L
            next += target
            val after = System.nanoTime()
            if (next < after - target) next = after              // far behind (the phone was busy): start the beat again
            val wait = next - after
            if (wait > 0) try { Thread.sleep(wait / 1_000_000L, (wait % 1_000_000L).toInt()) } catch (_: InterruptedException) {}
        }
    }

    /** Follow the universe layout the LED controller reports (set in the BanlanX app) once it is stable. */
    private fun autoMatch(l: ArtNetLink, cfg: AppConfig, ms: Long) {
        if (!cfg.ledNode.autoMatch) return
        val lay = ArtNet.layout(l.recentNodes(15000), cfg.ledNode.ip)
        if (lay == null || lay != lastLayout) { lastLayout = lay; layoutSince = ms; return }
        if (ms - layoutSince < 20000) return
        val (first, per) = lay
        val want = List(4) { first + it * per }
        if (cfg.ports.map { it.universe } == want && cfg.ledNode.universesPerPort == per) return
        updateConfig(cfg.copy(ports = cfg.ports.mapIndexed { i, p -> p.copy(universe = want[i], startChannel = 1, pixelsPerUniverse = 170) },
            ledNode = cfg.ledNode.copy(universesPerPort = per, fullPackets = true)))
    }
}
