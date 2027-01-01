package ro.geovila.lightstudio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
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
import ro.geovila.lightstudio.core.MusicSense
import ro.geovila.lightstudio.core.chaletHeads
import ro.geovila.lightstudio.core.installedConfig
import ro.geovila.lightstudio.core.stormy
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.after
import ro.geovila.lightstudio.core.ArtNet
import ro.geovila.lightstudio.core.AudioAnalyzer
import ro.geovila.lightstudio.core.AudioFeatures
import ro.geovila.lightstudio.core.DemoSynth
import ro.geovila.lightstudio.core.HeadManual
import ro.geovila.lightstudio.core.HeadState
import ro.geovila.lightstudio.core.NUM_PROFILES
import ro.geovila.lightstudio.core.MAX_USER_SCENES
import ro.geovila.lightstudio.core.MhProgram
import ro.geovila.lightstudio.core.UserScene
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.ShowEngine
import ro.geovila.lightstudio.core.TestRecorder
import ro.geovila.lightstudio.core.Feedback
import ro.geovila.lightstudio.core.ELEGANT
import ro.geovila.lightstudio.core.PartyList
import ro.geovila.lightstudio.core.directed
import ro.geovila.lightstudio.core.PartySong
import ro.geovila.lightstudio.core.SongFileReader
import ro.geovila.lightstudio.core.SongReport
import ro.geovila.lightstudio.core.Sync2Settings
import ro.geovila.lightstudio.core.Sync2View
import ro.geovila.lightstudio.core.SyncTrace
import ro.geovila.lightstudio.core.Taste
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.core.AiDirector
import ro.geovila.lightstudio.core.Choreo
import ro.geovila.lightstudio.core.EngineFrame
import ro.geovila.lightstudio.core.Moods
import ro.geovila.lightstudio.core.MusicMoment
import ro.geovila.lightstudio.core.PlayInfo
import ro.geovila.lightstudio.core.QuickFx
import ro.geovila.lightstudio.core.MaxClock
import ro.geovila.lightstudio.core.SleepTimer
import ro.geovila.lightstudio.core.afterMax
import ro.geovila.lightstudio.core.FrameDelay
import ro.geovila.lightstudio.core.LearnedSong
import ro.geovila.lightstudio.core.ScoreKeeper
import ro.geovila.lightstudio.core.SongScore
import ro.geovila.lightstudio.core.SongColours
import ro.geovila.lightstudio.core.SongGuide
import ro.geovila.lightstudio.core.SongMemory
import ro.geovila.lightstudio.core.SongPart
import ro.geovila.lightstudio.core.SongPrinter
import ro.geovila.lightstudio.core.UserShow
import ro.geovila.lightstudio.core.clean
import kotlinx.serialization.builtins.ListSerializer
import ro.geovila.lightstudio.core.ConfigJson
import ro.geovila.lightstudio.core.TestPattern
import ro.geovila.lightstudio.core.configFromJson
import ro.geovila.lightstudio.core.WallPlay
import ro.geovila.lightstudio.core.WallPlayer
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
    val beatPhase: Float = 0f, val dmx: ByteArray = ByteArray(0),      // the DMX universe the show generated (for the monitor)
    val moment: MusicMoment = MusicMoment(), val choreo: Choreo = Choreo.NONE, val stage: String = "", val effectId: String = "", val paletteId: String = "",
    val quick: QuickFx? = null, val play: PlayInfo? = null,
    val song: String = "", val songPart: SongPart? = null, val songAt: Float = 0f, val toDrop: Float = -1f,      // a learned song that is playing, seconds
    val sync2: Sync2View? = null,                        // what the director of Super Sync 2.0 hears and why it does what it does
)

data class LinkStatus(
    val live: Boolean = false, val wifi: Boolean = false, val ledOnline: Boolean = false, val dmxOnline: Boolean = false,
    val mic: String = "oprit", val localIp: String = "", val error: String = "", val packets: Long = 0, val fps: Float = 0f, val ledFps: Float = 0f,
    val nodes: List<String> = emptyList(), val testing: Boolean = false,
    val sendErrors: Long = 0, val dmxFps: Float = 0f, val dmxSeenS: Float = -1f,      // seconds since the DMX node last answered, -1 = never
    val ledBack: Boolean = false,       // the LED controller was away (a restart, a power cut) and has just come back
)

/** Result of "Testează conexiunea" and of a search for Art-Net nodes (Settings → Rețea). */
data class NetCheck(val running: Boolean = false, val text: String = "", val ok: Boolean? = null, val nodes: List<ArtNet.Node> = emptyList())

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
    /** "Ține-mă minte": on this phone Settings open without the PIN, until they are locked by hand or the PIN changes. */
    val adminRemembered = MutableStateFlow(false)
    val demoAudio = MutableStateFlow(false)

    private lateinit var engine: ShowEngine
    private var link: ArtNetLink? = null
    @Volatile private var analyzer = AudioAnalyzer(44100, 512).also { it.adaptive = false }
    @Volatile private var engineThread: Thread? = null
    @Volatile private var pageVisible = false
    @Volatile private var watchedAt = -10_000L
    /** Is somebody looking: a page of this app, or the wall in the GeoVila app (see [watch]). */
    private val uiVisible: Boolean get() = pageVisible || android.os.SystemClock.elapsedRealtime() - watchedAt < 1500L
    /** The picture of the wall is being shown outside the pages of this app: it is kept fresh as long as it is asked for. */
    fun watch() { watchedAt = android.os.SystemClock.elapsedRealtime(); ensureEngine() }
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
        val cfg = try { if (f.exists()) configFromJson(f.readText()) else chaletHeads(installedConfig()) } catch (e: Exception) { chaletHeads(installedConfig()) }
        config.value = cfg
        engine = ShowEngine(cfg, evening())
        Fireplace.init(app)
        val prefs = app.getSharedPreferences("show", Context.MODE_PRIVATE)
        state.value = ShowState(
            mode = runCatching { Mode.valueOf(prefs.getString("mode", "CHALET")!!) }.getOrDefault(Mode.CHALET),
            brightness = prefs.getFloat("brightness", 0.7f), headsLevel = prefs.getFloat("heads", 1f), master = prefs.getFloat("master", 1f),
            manual = List(maxOf(2, cfg.fixtures.size)) { HeadManual() },
            warmKelvin = prefs.getFloat("kelvin", 2700f), partyStyle = prefs.getString("style", ELEGANT)!!.let { if (it == "auto" && !prefs.getBoolean("elegantV1", false)) ELEGANT else it },          // since 5.4 the party begins elegantly; Auto DJ is still there, for whoever picks it
            loungeScene = prefs.getString("scene", "auto")!!, noMusic = prefs.getBoolean("noMusic", false),
            virtualBpm = prefs.getFloat("virtualBpm", 110f),
            source = if (Build.VERSION.SDK_INT < 29) "mic" else if (!prefs.getBoolean("sourceV2", false)) "phone" else prefs.getString("source", "phone")!!,
            lightDelayMs = prefs.getInt("lightDelay", -1),
            choreo = prefs.getString("choreo", "auto")!!, reactivity = prefs.getFloat("reactivity", 0.5f), diversity = prefs.getFloat("diversity", 0.5f),
            transitions = prefs.getFloat("transitions", 0.5f), complexity = prefs.getFloat("complexity", 0.5f), headsSpeed = prefs.getFloat("headsSpeed", 0.5f),
            smartPalette = prefs.getBoolean("smartPalette", true), smooth = prefs.getFloat("smooth", 0.5f),
            headFx = prefs.getString("headFx", "auto")!!, headPalette = prefs.getString("headPalette", "auto")!!, headColor = prefs.getInt("headColor", -1), headColorR = prefs.getInt("headColorR", -1),
            headGobo = prefs.getInt("headGobo", -1), headPrism = prefs.getInt("headPrism", -1), headRing = prefs.getInt("headRing", -1),
            sync2 = try { prefs.getString("sync2", null)?.let { ConfigJson.decodeFromString(Sync2Settings.serializer(), it).checked() } ?: Sync2Settings() } catch (_: Exception) { Sync2Settings() },
        ).let { st -> if (st.mode == Mode.DJ) Duos.byId(prefs.getString("duo", "")!!)?.takeIf { !Duos.flashes(it.id) }?.apply(st) ?: st else st }
        songs = try { File(app.filesDir, "music_memory.json").takeIf { it.exists() }?.let { ConfigJson.decodeFromString(ListSerializer(SongMemory.serializer()), it.readText()) } ?: emptyList() } catch (_: Exception) { emptyList() }
        songCount.value = songs.size
        learned.value = try { learnedFile().takeIf { it.exists() }?.let { ConfigJson.decodeFromString(ListSerializer(LearnedSong.serializer()), it.readText()) } ?: emptyList() } catch (_: Exception) { emptyList() }
        guide.songs = learned.value
        loadScores()
        taste.value = try { tasteFile().takeIf { it.exists() }?.let { ConfigJson.decodeFromString(Taste.serializer(), it.readText()) } ?: Taste() } catch (_: Exception) { Taste() }
        engine.taste = taste.value
        welcome.value = !prefs.getBoolean("welcomeSeen", false)
        maxDrop.value = prefs.getBoolean("maxAtDrops", true); ownerPhone.value = prefs.getBoolean("ownerPhone", false)
        recallAdmin(); if (adminRemembered.value) ownerHere()
        initialised = true
    }

    // ------------------------------------------------------------------ configuration
    fun updateConfig(c: AppConfig) {
        val s = sanitize(c)
        val old = config.value
        config.value = s
        if (initialised) engine.shows = s.userShows
        // the fireplace, the favourites, the shows and the look of the screen are not part of the light engine: it runs on undisturbed
        if (s.copy(fireplace = old.fireplace, userScenes = old.userScenes, userShows = old.userShows, guestMode = old.guestMode, remote = old.remote, musicMemory = old.musicMemory) != old) pendingConfig = s
        try { File(app.filesDir, "config.json").writeText(s.toJson()) } catch (_: Exception) {}
    }

    inline fun editConfig(block: (AppConfig) -> AppConfig) = updateConfig(block(config.value))

    fun setState(block: (ShowState) -> ShowState) {
        val s = block(state.value).after(state.value)
        state.value = s
        app.getSharedPreferences("show", Context.MODE_PRIVATE).edit()
            .putString("mode", s.mode.name).putFloat("brightness", s.before?.brightness ?: s.brightness).putFloat("heads", s.before?.heads ?: s.headsLevel).putFloat("master", s.before?.master ?: s.master)
            .putFloat("kelvin", s.warmKelvin).putString("style", s.partyStyle).putBoolean("elegantV1", true).putString("scene", s.loungeScene)
            .putBoolean("noMusic", s.noMusic).putFloat("virtualBpm", s.virtualBpm).putString("source", s.source).putBoolean("sourceV2", true).putInt("lightDelay", s.lightDelayMs)
            .putString("choreo", s.choreo).putFloat("reactivity", s.reactivity).putFloat("diversity", s.diversity).putFloat("transitions", s.transitions)
            .putFloat("complexity", s.complexity).putFloat("headsSpeed", s.headsSpeed).putBoolean("smartPalette", s.smartPalette).putFloat("smooth", s.smooth)
            .putString("sync2", ConfigJson.encodeToString(Sync2Settings.serializer(), s.sync2)).putString("headFx", s.headFx).putString("headPalette", s.headPalette).putInt("headColor", s.headColor).putInt("headColorR", s.headColorR).putInt("headGobo", s.headGobo).putInt("headPrism", s.headPrism).putInt("headRing", s.headRing).putString("duo", s.duo).apply()
    }

    // ------------------------------------------------------------------ test recording (rhythm and lights, never sound)
    @Volatile private var recorder: TestRecorder? = null
    /** Seconds still to record; 0 = not recording. */
    val recordLeft = MutableStateFlow(0)
    /** The finished recording, ready to be sent. */
    val recording = MutableStateFlow<String?>(null)

    fun startRecording() {
        val c = config.value; val s = state.value
        val r = TestRecorder("aplicatia ${BuildConfig.VERSION_NAME}; ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}; sunet ${s.source}${if (s.noMusic) " (fara muzica)" else ""}; sensibilitate ${s.sensitivity}; prag ${c.noiseGateDb}; " +
            "randuri ${c.rows}; cadre ${c.ledNode.fps}; maxim ${c.safety.maxLedBrightness}; putere ${c.safety.powerLimitW}; lumina fina ${c.safety.fineLight}; panou ${c.safety.coverLight}/${c.safety.coverBlue}; proiectoare ${c.fixtures.count { it.enabled }}${if (c.dmxNode.enabled) "" else " (nod oprit)"}; " +
            "intensitate ${s.brightness}, total ${s.master}, nivel proiectoare ${s.headsLevel}, plafon proiectoare ${c.safety.maxHeadDimmer}, oglinda ${s.symmetric}, coregrafie ${s.choreo}, dinamica ${s.speed}, reactivitate ${s.reactivity}, diversitate ${s.diversity}, tranzitii ${s.transitions}, finete ${s.smooth}, complexitate ${s.complexity}")
        recording.value = null; recordLeft.value = r.seconds.toInt(); recorder = r; AudioAnalyzer.tap = r
    }
    fun stopRecording() { recorder?.stop(); endRecording() }
    private fun endRecording() { val r = recorder ?: return; recorder = null; AudioAnalyzer.tap = null; recordLeft.value = 0; recording.value = r.text() }

    // ------------------------------------------------------------------ Super Sync 2.0
    /** What the owner liked; only on this phone. */
    val taste = MutableStateFlow(Taste())
    private fun tasteFile() = File(app.filesDir, "taste.json")
    private fun keepTaste(t: Taste) { taste.value = t; if (initialised) engine.taste = t; learnedPen.execute { try { tasteFile().writeText(ConfigJson.encodeToString(Taste.serializer(), t)) } catch (_: Exception) {} } }
    /** One of the buttons under the show: it counts for what is running in this moment. */
    /** The song that plays now should be softer (-1), stronger (1) or as it sounds (0); with the memory on it stays so for this song. */
    fun songPace(w: Int) { engine.stage2.wish = w; if (config.value.syncMemory) keeper.wish(w) }
    fun feedback(f: Feedback) {
        if (!initialised) return
        val on = engine.stage2.running(); keepTaste(taste.value.after(f, on)); trace?.user(f.name)
        // with the music it was said about, on this phone only; the last few hundred
        val v = lastView; val line = "{\"at\":${System.currentTimeMillis() / 1000},\"said\":\"${f.name}\",\"energy\":${v?.energy ?: -1},\"section\":\"${v?.section?.name ?: ""}\",\"bpm\":${v?.bpm?.toInt() ?: 0},\"bass\":\"${v?.bassEvent?.name ?: ""}\",\"on\":\"${on.joinToString(" ")}\"}\n"
        learnedPen.execute { try { val l = feedbackFile(); if (l.length() > 60_000) l.writeText(l.readLines().takeLast(150).joinToString("\n", postfix = "\n")); l.appendText(line) } catch (_: Exception) {} }
    }
    private fun feedbackFile() = File(app.filesDir, "feedback.jsonl")
    fun forgetTaste() { keepTaste(Taste()); learnedPen.execute { try { feedbackFile().delete() } catch (_: Exception) {} } }
    /** Super Sync 2.0 in one tap, with the settings it had. */
    /** [max] = everybody in the room knows that it may flash fast where the music is strongest. */
    fun superSync2(max: Boolean = false) = setState { st -> (if (st.duo == Duos.SYNC2 && st.mode == Mode.DJ && !st.blackout) st else Duos.byId(Duos.SYNC2)!!.apply(st).copy(noMusic = false)).copy(syncMax = max) }
    /**
     * The fast flashes at the drops are on by default on the owner's phone, without a question; a switch in the settings takes them
     * out for good.  The owner's phone is one where the PIN has been entered: whoever else installs the app never gets them by
     * default, for nobody has told them what fast flashes can do.  Kept on this phone, not exported; never in Guest Mode or from the remote.
     */
    val maxDrop = MutableStateFlow(true)
    val ownerPhone = MutableStateFlow(false)
    private fun showPrefs() = app.getSharedPreferences("show", Context.MODE_PRIVATE)
    /** Whoever asks for them leaves the comfort mode, for they exclude each other. */
    fun chooseMax(on: Boolean) { maxDrop.value = on; showPrefs().edit().putBoolean("maxAtDrops", on).apply(); if (on && state.value.sync2.ai.comfort) editSync2 { it.copy(ai = it.ai.copy(comfort = false)) }; syncMax(on) }
    fun maxWanted(): Boolean = maxDrop.value && ownerPhone.value && !config.value.guestMode && !state.value.sync2.ai.comfort
    // ---- Super Sync AI: the model listens to the capture that runs anyway, and only while something asks for it
    private val listener by lazy { AiListener(app) { val st = state.value; live && st.sync2.ai.on && !st.blackout && (st.directed || st.djEffect == "voice_wave" && st.mode == Mode.DJ || (st.loungeScene == "voice_wave" || st.loungeScene == ro.geovila.lightstudio.core.SlowMood.LISTENER.scene.id) && st.mode == Mode.LOUNGE) } }
    /** One tap between Super Sync AI and Super Sync as it was. */
    fun ai(on: Boolean) { if (on) listener.again(); editSync2 { it.copy(ai = it.ai.copy(on = on)) } }
    fun comfort(on: Boolean) { editSync2 { it.copy(ai = it.ai.copy(comfort = on)) }; syncMax(maxWanted()) }
    /** For the page of the AI: the state of the music as the lights see it now, and how the phone copes. */
    fun music(): ro.geovila.lightstudio.core.MusicState = engine.stage2.music
    @Volatile var frameMs = 0f; private set
    @Volatile var lateFrames = 0; private set
    val framesNow: Float get() = engineFps
    private fun ownerHere() { if (ownerPhone.value) return; ownerPhone.value = true; showPrefs().edit().putBoolean("ownerPhone", true).apply(); if (maxWanted()) syncMax(true) }
    fun syncMax(on: Boolean) = setState { it.copy(syncMax = on && it.duo == Duos.SYNC2) }
    inline fun editSync2(crossinline block: (Sync2Settings) -> Sync2Settings) = setState { it.copy(sync2 = block(it.sync2).checked()) }

    // ---- the diary of a session, with white flashes at the beginning by which a film can be laid over it
    @Volatile private var trace: SyncTrace? = null
    /** Seconds recorded so far; -1 = not recording. */
    val traceAt = MutableStateFlow(-1)
    /** The finished diary, ready to be sent. */
    val traceFile = MutableStateFlow<File?>(null)
    @Volatile private var clicks: ClickTrack? = null
    private var markSeen = 0; private var markDue = 0; private var lastView: Sync2View? = null; private var viewN = 0
    fun startTrace() {
        if (!initialised || !live || trace != null) return
        val dir = File(app.filesDir, "sync").also { it.mkdirs() }; val f = File(dir, "sesiune.jsonl")
        val w = try { f.bufferedWriter() } catch (_: Exception) { return }
        traceFile.value = null; markSeen = 0; markDue = 0; twinTest(false)
        val pen = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "sync-trace").also { it.isDaemon = true } }
        val tr = SyncTrace({ line -> try { pen.execute { try { w.write(line); w.write("\n") } catch (_: Exception) {} } } catch (_: Exception) {} }, BuildConfig.VERSION_NAME,
            java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", java.util.Locale.ROOT).format(java.util.Date()), config.value, state.value)
        tracePen = { pen.execute { try { w.close() } catch (_: Exception) {}; traceFile.value = f }; pen.shutdown() }
        clicks?.stop(); clicks = ClickTrack(MARKS).also { it.start() }; engine.blink = false; engine.marking = true
        trace = tr; traceAt.value = 0
    }
    private var tracePen: (() -> Unit)? = null
    fun stopTrace() { trace?.stop() }
    private fun endTrace() { trace = null; traceAt.value = -1; if (engine.marking) { engine.marking = false; engine.blink = null; clicks?.stop(); clicks = null }; tracePen?.invoke(); tracePen = null }

    /** The clicks of the phone say when the light has to be there; called on the show thread before each frame. */
    private fun clickTick(now: Long) {
        val c = clicks ?: return
        engine.blink = c.lit(now)
        if (engine.marking) {
            val n = c.count(now); if (n != markSeen) { markSeen = n; markDue = n }
            if (c.over(now)) { engine.marking = false; engine.blink = null; c.stop(); clicks = null }
        }
    }

    /** Light and click together, from the phone's own loudspeaker, for a film: what the film shows between them is the way of the light. */
    val clickTest = MutableStateFlow(false)
    fun filmTest(on: Boolean) {
        if (!initialised || trace != null) return
        twinTest(on)
        if (on && live) { clickTest.value = true; engine.blink = false; clicks = ClickTrack(0).also { it.start() } }
    }

    // ---- a song from a file of the owner's
    /** 0..100 while a file is being read, -1 = none is. */
    val songReading = MutableStateFlow(-1)
    val songReport = MutableStateFlow<SongReport?>(null)
    val songError = MutableStateFlow("")
    @Volatile private var songStop = false
    fun readSong(uri: android.net.Uri) {
        if (!initialised || songReading.value >= 0 || partyList.value?.busy == true) return
        songReading.value = 0; songError.value = ""; songReport.value = null; songStop = false
        Thread({
            try {
                val name = SongDecoder.nameOf(app, uri).take(40).ifEmpty { nextSongName() }; var reader: SongFileReader? = null
                SongDecoder.decode(app, uri, { songStop }, { songReading.value = it }) { pcm, n, rate -> (reader ?: SongFileReader(name, rate, state.value.sync2, config.value, known = keeper.scores).also { reader = it }).feed(pcm, n) }
                val r = reader?.finish()
                if (songStop) songError.value = "" else if (r == null) songError.value = "Nu am găsit sunet în fișier."
                else {
                    songReport.value = r; keeper.adopt(r.scores); mindTick()
                    r.song?.let { s -> writeLearned { l -> val was = l.firstOrNull { it.name == s.name }; val rest = l.filter { it.name != s.name }; rest + s.copy(storm = was?.storm == true, colours = was?.colours?.ifEmpty { null } ?: SongColours.fresh(rest)) } }
                }
            } catch (e: Exception) { songError.value = "Nu pot citi fișierul: ${e.message ?: e.javaClass.simpleName}" }
            finally { songReading.value = -1 }
        }, "song-file").apply { priority = Thread.MIN_PRIORITY + 1 }.start()
    }
    fun cancelSong() { songStop = true }

    // ---- the songs of a party, read one after the other before it begins
    val partyList = MutableStateFlow<PartyList?>(null)
    @Volatile private var partyStop = false
    /** Super Sync hears each of these files once, faster than it plays, and remembers it as if it had been played in the room. */
    fun preparePartyList(uris: List<android.net.Uri>) {
        if (!initialised || uris.isEmpty() || songReading.value >= 0 || partyList.value?.busy == true) return
        partyStop = false; partyList.value = PartyList(uris.size, busy = true)
        Thread({
            val done = ArrayList<PartySong>()
            for (uri in uris) {
                if (partyStop) break
                var name = ""
                val song = try {
                    name = SongDecoder.nameOf(app, uri).take(48).ifEmpty { "Piesa ${done.size + 1}" }; partyList.value = PartyList(uris.size, true, name, 0, done.toList())
                    var reader: SongFileReader? = null
                    SongDecoder.decode(app, uri, { partyStop }, { p -> partyList.value = PartyList(uris.size, true, name, p, done.toList()) }) { pcm, n, rate -> (reader ?: SongFileReader(name, rate, state.value.sync2, config.value, known = keeper.scores).also { reader = it }).feed(pcm, n) }
                    if (partyStop) null else reader?.finish().let { r -> if (r != null) keeper.adopt(r.scores); PartySong(name, r?.seconds ?: 0f, r?.bpm ?: 0f, r != null && r.scores.isNotEmpty()) }
                } catch (e: Exception) { PartySong(name.ifEmpty { "Piesa ${done.size + 1}" }, 0f, 0f, false) }
                if (song != null) done += song; mindTick()
            }
            partyList.value = PartyList(uris.size, false, "", 0, done.toList(), partyStop)
        }, "party-list").apply { priority = Thread.MIN_PRIORITY + 1 }.start()
    }
    fun cancelPartyList() { partyStop = true }

    fun setTest(tp: TestPattern?) { if (initialised) engine.test = tp }

    /** Wall and heads flash together, white, so that the owner sees which of them is late (see [AppConfig.headsOffsetMs]). */
    val twin = MutableStateFlow(false)
    private var twinUntil = 0L
    fun twinTest(on: Boolean) { if (!initialised || trace != null) return; clicks?.stop(); clicks = null; engine.blink = null; clickTest.value = false; twin.value = on && live; twinUntil = android.os.SystemClock.elapsedRealtime() + TWIN_MS; engine.twin = twin.value }
    /** The heads stand still on the ceiling while a colour or a pattern is being picked; it ends by itself. */
    val pose = MutableStateFlow(false)
    private var poseUntil = 0L
    fun poseHeads(on: Boolean) { if (!initialised) return; pose.value = on && live; poseUntil = android.os.SystemClock.elapsedRealtime() + TWIN_MS; engine.pose = pose.value }
    fun shiftHeads(ms: Int) { twinUntil = android.os.SystemClock.elapsedRealtime() + TWIN_MS; editConfig { it.copy(headsOffsetMs = ms.coerceIn(-MOST_OFFSET_MS, MOST_OFFSET_MS)) } }
    const val MOST_OFFSET_MS = 250
    /** White flashes at the beginning of a recorded session. */
    private const val MARKS = 4
    private const val TWIN_MS = 180_000L

    // ------------------------------------------------------------------ admin PIN
    private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(("geovila:$s").toByteArray()).joinToString("") { "%02x".format(it) }
    /** The PIN in force: the one set in Settings, else the owner's PIN built into the app (1234 only in test builds). */
    private val pinHash: String get() = config.value.adminPinHash.ifEmpty { BuildConfig.DEFAULT_PIN_HASH }
    val pinIsDefault: Boolean get() = pinHash.isEmpty()
    fun checkPin(pin: String, remember: Boolean = false): Boolean {
        val h = pinHash
        val ok = if (h.isEmpty()) pin == "1234" else sha(pin) == h
        if (ok) { adminUnlocked.value = true; if (remember) rememberAdmin(true); ownerHere() }
        return ok
    }
    fun setPin(pin: String) { editConfig { it.copy(adminPinHash = sha(pin)) }; if (adminRemembered.value) rememberAdmin(true) }

    private const val REMEMBER = "adminRemembered"
    /** What is kept belongs to the PIN in force (never the PIN itself): with another PIN it is worth nothing. */
    private val rememberMark: String get() = sha("remember:$pinHash")
    internal fun isRemembered() = app.getSharedPreferences("show", Context.MODE_PRIVATE).getString(REMEMBER, null) == rememberMark
    /** When the app starts: open for the owner's phone, closed for everybody else. */
    internal fun recallAdmin() { adminRemembered.value = isRemembered(); adminUnlocked.value = adminRemembered.value && !config.value.guestMode }
    fun rememberAdmin(on: Boolean) {
        adminRemembered.value = on
        app.getSharedPreferences("show", Context.MODE_PRIVATE).edit().apply { if (on) putString(REMEMBER, rememberMark) else remove(REMEMBER) }.apply()
    }
    /** The lock button: closed, and the PIN is asked for again. */
    fun lockAdmin() { adminUnlocked.value = false; rememberAdmin(false) }
    /** Settings were left: they close behind the owner, unless this phone remembers them.  A phone in Guest Mode is in the hands of the guests and always asks. */
    fun leaveAdmin() { if (!adminRemembered.value || config.value.guestMode) adminUnlocked.value = false }

    // ------------------------------------------------------------------ lifecycle
    fun onUiVisible(visible: Boolean) { pageVisible = visible; if (visible) ensureEngine() }

    /** Another beginning for every evening: the shows chosen by the phone do not repeat the order of yesterday. */
    private fun evening() = (System.currentTimeMillis() / 1000L % 1_000_000L).toInt()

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

    fun liveSeconds(): Int = if (live) ((System.currentTimeMillis() - startedAt) / 1000).toInt() else 0

    /** START: called by the foreground service once it is running. */
    fun goLive() {
        if (live) return
        startedAt = System.currentTimeMillis(); EchoTask.newShow()
        takenOverBy.value = null
        setState { it.copy(blackout = false) }
        engine.softStart()
        link = ArtNetLink(app).also { it.start() }
        live = true
        remoteTick()
        micRetryAt = 0L
        ensureEngine()          // the engine loop opens the microphone only while a mode actually listens to music
    }

    /** STOP: lights off first (blackout frames), then the link and the microphone are released. */
    fun stopLive(blackout: Boolean = true) {
        if (!live) return
        live = false; ledSeen = false; ledGoneAt = 0L; ledBackAt = 0L
        remoteTick()
        setState { it.copy(day = false) }          // every evening begins with the lights of the evening; somebody has to say that it is day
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
                    if (cfg.ledNode.enabled) { val dest = ledDest(cfg, l); leds.forEachIndexed { i, d -> l.sendDmx(dest, unis[i], d) }; if (cfg.ledNode.artSync) l.sendSync(dest) }
                    if (dmx != null && cfg.dmxNode.ip.isNotBlank()) l.sendDmx(cfg.dmxNode.ip, cfg.dmxNode.universe, dmx)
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
        sleep.value = null; engine.dim = 1f
        _status.value = _status.value.copy(live = false, ledOnline = false, dmxOnline = false, mic = "oprit", testing = false)
    }

    // ---- the remote in the browser, for iPhones (see Remote)
    private fun remoteTick() = Remote.run(app, live && config.value.remote)

    /**
     * On: the guests play their music from their own phones, so the room is listened to; off: the sound comes from where it did before.
     */
    fun setRemote(on: Boolean) {
        val p = app.getSharedPreferences("show", Context.MODE_PRIVATE)
        if (on && !config.value.remote) { p.edit().putString("sourceBeforeRemote", state.value.source).apply(); setState { it.copy(source = "mic") } }
        else if (!on && config.value.remote) { val was = p.getString("sourceBeforeRemote", null) ?: state.value.source; setState { it.copy(source = was) } }
        editConfig { it.copy(remote = on) }
        remoteTick()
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

    // ------------------------------------------------------------------ the Art-Net → DMX node
    val netCheck = MutableStateFlow(NetCheck())

    /**
     * Looks for the DMX node: ArtPoll (broadcast and straight to its address), then its web setup page.  Works before
     * START too (a link of its own for the few seconds of the test), so the owner can check the node while setting it up.
     */
    fun checkDmxNode() {
        if (netCheck.value.running) return
        netCheck.value = NetCheck(running = true, text = "Caut convertorul în rețea…")
        Thread({
            val own = link
            val l = own ?: ArtNetLink(app).also { it.start() }
            try {
                var n = 0
                while (!l.wifiConnected && n++ < 30) Thread.sleep(100)
                if (!l.wifiConnected) { netCheck.value = NetCheck(text = "Telefonul nu este conectat la Wi-Fi.", ok = false); return@Thread }
                val ip = config.value.dmxNode.ip.trim()
                repeat(3) { l.poll(config.value.ledNode.ip, ip); Thread.sleep(700) }
                val nodes = l.recentNodes(10000).distinctBy { it.ip }
                val reply = nodes.firstOrNull { it.ip == ip }
                val web = ip.isNotEmpty() && reply == null && l.tcpReachable(ip, 80, 1500)
                val want = config.value.dmxNode.universe
                netCheck.value = when {
                    ip.isEmpty() -> NetCheck(text = if (nodes.isEmpty()) "Niciun echipament Art-Net nu a răspuns. Scrie adresa IP a convertorului." else "Alege convertorul din lista de mai jos.", ok = null, nodes = nodes)
                    reply != null && reply.universes.isNotEmpty() && want !in reply.universes ->
                        NetCheck(text = "${reply.shortName.ifBlank { "Convertorul" }} răspunde, dar ascultă universul ${reply.universes.joinToString(", ")}, nu $want.", ok = false, nodes = nodes)
                    reply != null -> NetCheck(text = "${reply.shortName.ifBlank { "Convertorul" }} răspunde la $ip. Conexiunea este bună.", ok = true, nodes = nodes)
                    web -> NetCheck(text = "Convertorul este în rețea la $ip (pagina lui de configurare răspunde), dar nu a răspuns la ArtPoll. Datele DMX se trimit oricum.", ok = true, nodes = nodes)
                    else -> NetCheck(text = "Nimic nu răspunde la $ip. Verifică alimentarea, dacă ledul NET ACTIVE stă aprins și adresa IP.", ok = false, nodes = nodes)
                }
            } catch (e: Exception) { netCheck.value = NetCheck(text = "Eroare la test: ${e.message}", ok = false) }
            finally { if (own == null) l.stop() }
        }, "dmx-check").start()
    }

    /** Take a node found in the network as the DMX node: its address and the universe it listens to. */
    fun useNode(n: ArtNet.Node) = editConfig { it.copy(dmxNode = it.dmxNode.copy(ip = n.ip, enabled = true, universe = n.universes.firstOrNull() ?: it.dmxNode.universe)) }

    /**
     * Fixture reset (the head tests and re-homes all its motors): only from Settings, only on purpose.  The reset value
     * is held for the time the profile asks for, then the channel goes back to its idle value.
     */
    fun resetFixture(index: Int): Boolean {
        val c = config.value
        val fx = c.fixtures.getOrNull(index) ?: return false
        val p = c.profile(fx.profileId) ?: return false
        if (!live || p.reset <= 0 || p.simulated) return false
        val ch = fx.address + p.reset - 1
        dmxOverride = mapOf(ch to p.resetValue)
        Thread({
            try { Thread.sleep((p.resetHoldS * 1000).toLong()) } catch (_: InterruptedException) {}
            if (dmxOverride?.get(ch) == p.resetValue && dmxOverride?.size == 1) dmxOverride = null
        }, "fixture-reset").start()
        return true
    }

    // ------------------------------------------------------------------ scenes saved from the manual console
    /**
     * Keeps a favourite: the running mode with every one of its settings, or with [look] the very picture on the wall
     * now – its effect, colours and choreography – whatever mode made it.
     */
    fun saveScene(name: String, look: Boolean = false) {
        val st = state.value; val fr = _frame.value
        val n = name.trim().take(24).ifEmpty { "Favorit ${config.value.userScenes.size + 1}" }
        val still = look && st.mode != Mode.DJ && fr.effectId.isNotEmpty()
        val scene = UserScene(n, if (still) fr.effectId else st.djEffect, if (still) fr.paletteId else st.djPalette,
            if (still) MhProgram.SYM_SWEEP.name else st.djProgram.name, st.symmetric, st.brightness, st.headsLevel, st.intensity, st.speed, st.manual,
            mode = if (still) "DJ" else st.mode.name, style = st.partyStyle, scene = st.loungeScene, partyPalette = st.partyPalette,
            choreo = if (still && fr.choreo != Choreo.NONE) fr.choreo.name else st.choreo, reactivity = st.reactivity, diversity = st.diversity, transitions = st.transitions,
            complexity = st.complexity, headsSpeed = st.headsSpeed, smooth = st.smooth, smartPalette = st.smartPalette, headsOn = st.headsEnabled, kelvin = st.warmKelvin)
        editConfig { c -> c.copy(userScenes = (c.userScenes.filter { it.name != n } + scene).takeLast(MAX_USER_SCENES)) }
    }

    fun applyScene(sc: UserScene) = setState { st ->
        st.copy(mode = runCatching { Mode.valueOf(sc.mode) }.getOrDefault(Mode.DJ), blackout = false, partyStyle = sc.style, loungeScene = sc.scene, partyPalette = sc.partyPalette,
            choreo = sc.choreo, reactivity = sc.reactivity, diversity = sc.diversity, transitions = sc.transitions, complexity = sc.complexity, headsSpeed = sc.headsSpeed,
            smooth = sc.smooth, smartPalette = sc.smartPalette, headsEnabled = sc.headsOn, warmKelvin = sc.kelvin, djEffect = sc.effect, djPalette = sc.palette,
            djProgram = runCatching { MhProgram.valueOf(sc.program) }.getOrDefault(MhProgram.MANUAL), symmetric = sc.symmetric,
            brightness = sc.brightness, headsLevel = sc.headsLevel, intensity = sc.intensity, speed = sc.speed,
            manual = List(maxOf(st.manual.size, sc.heads.size)) { sc.heads.getOrNull(it) ?: st.manual.getOrElse(it) { HeadManual() } })
    }

    fun deleteScene(name: String) = editConfig { c -> c.copy(userScenes = c.userScenes.filter { it.name != name }) }

    // ------------------------------------------------------------------ quick effects, shows, sleep timer, music memory
    fun quickFx(q: QuickFx) { if (state.value.blackout) blackout(false); engine.trigger(q) }

    /** A message or a game on the wall; the show goes on underneath and comes back by itself. */
    fun playOnWall(p: WallPlay) { if (state.value.blackout) blackout(false); engine.play(p) }
    fun stopPlay() = engine.play(null)

    private var hushed = false
    private var focus: AudioFocusRequest? = null
    @Volatile private var shoutThread: Thread? = null
    @Volatile private var shoutDb = -120f

    /** While a game runs: pauses the phone's music when the game asks for it, and listens to how loud the room is. */
    private fun playTick(p: PlayInfo?, mic: AudioFeatures) {
        val want = p?.hush == true
        if (want != hushed) { hushed = want; Handler(Looper.getMainLooper()).post { hush(want) } }
        if (p?.play is WallPlay.Cheer) {
            // the room's microphone may already be open for the show; otherwise the game opens it for itself
            val open = live && micThread != null && micSource == "mic"
            if (!open && shoutThread == null && hasMicPermission()) listenForShouts()
            engine.shout = WallPlayer.shoutOf(if (open) mic.rmsDb else shoutDb)
        } else if (shoutThread != null) shoutThread = null
    }

    /** Asks Android for the sound "for a moment": YouTube, Spotify and the others pause, and go on when it is given back. */
    private fun hush(on: Boolean) = try {
        val am = app.getSystemService(AudioManager::class.java)
        if (on && focus == null && am.isMusicActive) {
            val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).setOnAudioFocusChangeListener {}.build()
            if (am.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = r
        } else if (!on) focus?.let { am.abandonAudioFocusRequest(it); focus = null }
        Unit
    } catch (_: Exception) {}

    /** Only a level is taken from the microphone, in memory; nothing is kept. */
    @SuppressLint("MissingPermission")
    private fun listenForShouts() {
        shoutDb = -120f
        val t = Thread({
            var rec: AudioRecord? = null
            try {
                val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(4096, AudioRecord.getMinBufferSize(44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
                rec = r
                if (r.state == AudioRecord.STATE_INITIALIZED) {
                    r.startRecording(); val pcm = ShortArray(1024)
                    while (shoutThread === Thread.currentThread()) { val n = r.read(pcm, 0, pcm.size); if (n <= 0) { Thread.sleep(5); continue }
                        var s = 0.0; for (i in 0 until n) { val x = pcm[i] / 32768.0; s += x * x }; shoutDb = (10 * kotlin.math.log10(s / n + 1e-12)).toFloat() }
                }
            } catch (_: Exception) {} finally { try { rec?.stop() } catch (_: Exception) {}; rec?.release(); shoutDb = -120f }
        }, "shouts")
        shoutThread = t; t.start()
    }

    /** "Altceva": the AI Director (or a show) moves on now; the next chapter of an evening mode. */
    fun nextLook() { engine.ai.skip(); engine.player.next() }
    fun nextStage() = engine.ai.nextStage()

    fun saveShow(s: UserShow) = editConfig { c -> val k = s.clean(); c.copy(userShows = (c.userShows.filter { it.name != k.name } + k).takeLast(UserShow.MAX)) }
    fun deleteShow(name: String) { editConfig { c -> c.copy(userShows = c.userShows.filter { it.name != name }) }
        if (state.value.partyStyle == UserShow.PREFIX + name) setState { it.copy(partyStyle = Moods.DIRECTOR) } }
    fun playShow(name: String) = setState { it.copy(mode = Mode.PARTY, partyStyle = UserShow.PREFIX + name, blackout = false, headFx = "auto") }

    /** Counting down to the dark; null = off. */
    val sleep = MutableStateFlow<SleepTimer?>(null)
    fun sleepIn(minutes: Int) { sleep.value = if (minutes > 0) SleepTimer(System.currentTimeMillis(), minutes) else null; if (minutes <= 0) engine.dim = 1f }
    private val maxClock = MaxClock()
    /** Minutes until Levels MAX ends by itself, 0 = it is not running. */
    val maxLeft = MutableStateFlow(0)
    private fun maxTick() {
        val now = android.os.SystemClock.elapsedRealtime(); val minutes = config.value.safety.maxMinutes
        if (maxClock.over(now, state.value.stormy, live, minutes)) Handler(Looper.getMainLooper()).post { setState { it.afterMax() } }
        maxLeft.value = maxClock.left(now, minutes)
    }
    private fun sleepTick() {
        val s = sleep.value ?: run { engine.dim = 1f; return }
        val now = System.currentTimeMillis()
        engine.dim = s.factor(now)
        if (!s.over(now)) return
        // the light is already at zero: stop the show (blackout frames, link and microphone released); the levels stay as they were
        // with the remote on, the phone stays awake for it: the lights only go dark, and somebody can turn them on again from the page
        Handler(Looper.getMainLooper()).post { if (sleep.value === s) { if (live) { if (config.value.remote) blackout(true) else requestStop(app) }; sleep.value = null; engine.dim = 1f } }
    }

    @Volatile private var songs: List<SongMemory> = emptyList()
    val songCount = MutableStateFlow(0)
    /** The remembered song that is playing now. */
    val songNow = MutableStateFlow<SongMemory?>(null)
    private val printer = SongPrinter()
    @Volatile private var printing: String? = null       // the song being learnt goes on being recorded while it plays
    private var songT = 0
    private fun writeSongs(l: List<SongMemory>) { songs = l; songCount.value = l.size
        try { File(app.filesDir, "music_memory.json").writeText(kotlinx.serialization.json.Json.encodeToString(ListSerializer(SongMemory.serializer()), l)) } catch (_: Exception) {} }

    /** ♥ on a song: its fingerprint and the look on the wall now are kept, on this phone only. False: not enough music heard yet. */
    fun likeSong(): Boolean {
        if (!config.value.musicMemory || printer.seconds < 12f) return false
        val fr = _frame.value; val st = state.value; val known = songNow.value
        val m = SongMemory(known?.name ?: "Melodia ${(songs.mapNotNull { it.name.removePrefix("Melodia ").toIntOrNull() }.maxOrNull() ?: 0) + 1}",
            known?.print?.takeIf { it.size > printer.seconds * SongPrinter.RATE } ?: printer.all(), fr.effectId, fr.paletteId, if (fr.choreo == Choreo.NONE) "" else fr.choreo.name, st.partyStyle, (known?.played ?: 0) + 1)
        writeSongs((songs.filter { it.name != m.name } + m).takeLast(MAX_SONGS)); songNow.value = m; printing = m.name
        return true
    }
    // ---- „Învață piesa”: songs listened to once from the beginning to the end; the show then knows what comes next
    private val guide = SongGuide()
    private var dropsPlayed = 0; private var arrivalsPlayed = 0
    val learned = MutableStateFlow<List<LearnedSong>>(emptyList())
    /** Seconds heard of the song being learned; 0 = waiting for the music, -1 = none. */
    val learning = MutableStateFlow(-1f)
    /** What came out of the last lesson, for the screen. */
    val lesson = MutableStateFlow("")
    private var guideT = 0

    // ---- what Super Sync remembers by itself: fingerprints and blows of every song it plays to, no sound, on this phone only
    /** [times] = how often the song that plays now has been heard before, 0 = it is new or not found yet; [taped] = seconds heard of a new one. */
    data class SongMind(val count: Int = 0, val hours: Float = 0f, val times: Int = 0, val taped: Float = 0f)
    val songMind = MutableStateFlow(SongMind())
    private val keeper = ScoreKeeper()
    internal fun scoreDir() = File(app.filesDir, "scores").also { it.mkdirs() }
    internal fun loadScores() {
        keeper.onSave = { s -> learnedPen.execute { try { val f = File(scoreDir(), "${s.id}.score"); val t = File(scoreDir(), "${s.id}.tmp"); t.writeBytes(s.bytes()); if (!t.renameTo(f)) { f.writeBytes(t.readBytes()); t.delete() } } catch (_: Exception) {} } }
        keeper.onDrop = { id -> learnedPen.execute { try { File(scoreDir(), "$id.score").delete() } catch (_: Exception) {} } }
        learnedPen.execute { try { keeper.load(scoreDir().listFiles { f -> f.name.endsWith(".score") }.orEmpty().mapNotNull { SongScore.of(it.readBytes()) }) } catch (_: Exception) {}; mindTick() }
    }
    private fun mindTick() { val l = keeper.scores; val m = SongMind(l.size, l.sumOf { it.print.size } / 36000f, keeper.playing?.heard ?: 0, keeper.taped); if (m != songMind.value) songMind.value = m }
    fun forgetScores() { keeper.forget(); mindTick() }
    private fun learnedFile() = File(app.filesDir, "learned_songs.json")
    private val learnedPen = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "songs").also { it.isDaemon = true } }
    @Synchronized private fun writeLearned(f: (List<LearnedSong>) -> List<LearnedSong>) {
        val l = f(learned.value).takeLast(LearnedSong.MAX); learned.value = l; guide.songs = l
        learnedPen.execute { try { val t = File(app.filesDir, "learned_songs.tmp"); t.writeText(ConfigJson.encodeToString(ListSerializer(LearnedSong.serializer()), l)); if (!t.renameTo(learnedFile())) { learnedFile().writeText(t.readText()); t.delete() } } catch (_: Exception) {} }
    }
    fun nextSongName(): String = "Piesa ${(learned.value.mapNotNull { it.name.removePrefix("Piesa ").toIntOrNull() }.maxOrNull() ?: 0) + 1}"
    fun learnSong(name: String) {
        if (!live) return
        // it can only be heard where the music is listened to
        setState { st -> if (st.needsMusic) st else st.copy(mode = Mode.PARTY, partyStyle = Moods.DIRECTOR, noMusic = false, blackout = false) }
        lesson.value = ""; guide.learn(name.trim().take(40).ifEmpty { nextSongName() }); learning.value = 0f
    }
    fun cancelLesson() { guide.cancel(); learning.value = -1f }
    /** „Gata” – or by itself when the song has ended. */
    fun finishLesson() { learning.value = -1f; Thread({ endLesson() }, "lesson").start() }
    private fun endLesson() {
        val s = guide.finish(); learning.value = -1f
        if (s == null) { lesson.value = "Prea puțin: am nevoie de piesa întreagă, cel puțin ${SongGuide.LEAST_S.toInt()} de secunde."; return }
        writeLearned { l -> val was = l.firstOrNull { it.name == s.name }; val rest = l.filter { it.name != s.name }
            rest + s.copy(storm = was?.storm == true, colours = was?.colours?.ifEmpty { null } ?: SongColours.fresh(rest)) }
        lesson.value = if (s.drops.isEmpty()) "Am învățat „${s.name}”, dar nu am găsit dropul. Pune piesa din nou și apasă „Aici e dropul”." else "Am învățat „${s.name}”: ${if (s.drops.size == 1) "un drop" else "${s.drops.size} dropuri"}, la ${s.drops.joinToString(", ") { songClock(it) }}."
    }
    /** „Aici e dropul”. */
    fun dropHere() {
        val s = guide.dropHere()
        if (s != null) { writeLearned { l -> l.map { if (it.name == s.name) s else it } }; lesson.value = "Dropul din „${s.name}” e pus." } else if (guide.learning > 0f) lesson.value = "Am notat dropul."
    }
    fun removeDrop(name: String, t: Float) = writeLearned { l -> l.map { if (it.name == name) it.withoutDrop(t) else it } }
    fun allowStorm(name: String, on: Boolean) = writeLearned { l -> l.map { if (it.name == name) it.copy(storm = on) else it } }
    fun dressSong(name: String, colours: String) = writeLearned { l -> l.map { if (it.name == name) it.copy(colours = colours) else it } }
    fun forgetLearned(name: String) = writeLearned { l -> l.filter { it.name != name } }
    fun songClock(t: Float) = "${t.toInt() / 60}:${(t.toInt() % 60).toString().padStart(2, '0')}"
    private fun guideTick(silent: Boolean) {
        if (live && !silent && keeper.playing == null) keeper.search()
        mindTick()
        if (!live) { if (guide.learning >= 0f) { cancelLesson(); lesson.value = "Lecția s-a oprit odată cu spectacolul." }; return }
        learning.value = guide.learning
        if (guide.ended()) endLesson() else if (!silent && ++guideT % 2 == 0 && guide.now == null) guide.search()
    }

    fun forgetSongs() { writeSongs(emptyList()); songNow.value = null; printing = null }

    /** Every few seconds: is this a song we know?  Then the AI Director opens with the look that was liked. */
    private fun songTick(silent: Boolean) {
        if (!config.value.musicMemory || !live) { songNow.value = null; printing = null; return }
        if (silent) { songNow.value = null; printing = null; return }
        printing?.let { n -> val sec = printer.seconds
            if (sec * SongPrinter.RATE < SongPrinter.LONGEST - 5 && sec.toInt() % 20 == 0) songs.firstOrNull { it.name == n }?.let { s -> if (printer.all().size > s.print.size) writeSongs(songs.map { if (it.name == n) it.copy(print = printer.all()) else it }) } }
        if (songNow.value != null || songs.isEmpty() || ++songT % 4 != 0) return
        val q = printer.last(SongPrinter.QUERY) ?: return
        val hit = SongPrinter.find(q, songs) ?: return
        songNow.value = hit
        engine.ai.wish = AiDirector.SongLook(hit.effect, hit.palette, hit.choreo); engine.ai.skip()
    }

    /** Change what the hand console holds for the selected fixture – or for all of them, mirrored when "symmetric" is on. */
    fun editManual(f: (HeadManual) -> HeadManual) = setState { st ->
        val n = maxOf(st.manual.size, config.value.fixtures.size)
        val cur = List(n) { st.manual.getOrElse(it) { HeadManual() } }
        if (st.manualSel in 0 until n) return@setState st.copy(manual = cur.mapIndexed { i, m -> if (i == st.manualSel) f(m) else m })
        // all together: the first one is the model; the others take its values, with pan mirrored by their side of the wall
        val lead = f(cur[0])
        val s0 = config.value.fixtures.getOrNull(0)?.side ?: -1
        st.copy(manual = List(n) { i ->
            val si = config.value.fixtures.getOrNull(i)?.side ?: if (i % 2 == 0) -1 else 1
            if (i == 0) lead else lead.copy(x = if (st.symmetric && si != s0) -lead.x else lead.x)
        })
    }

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
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) } catch (_: Exception) {}      // a late piece of sound is a late beat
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
                    if (phone) EchoTask.phone(pcm, n)
                    var any = false
                    // a wall that waits for the heads has already waited that long for the sound
                    val d = if (phone) ((Speaker.lightDelayMs(state.value.lightDelayMs) - config.value.headsOffsetMs.coerceAtLeast(0)).coerceAtLeast(0) * sr / 1000).coerceIn(0, ring.size - 1) else 0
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
                    an.process(buf, n); listener.feed(buf, n, sr)
                }
            } catch (e: Exception) { micState = "eroare: ${e.message}" }
            finally { if (!phone) saveAmbient(); try { rec?.stop() } catch (_: Exception) {}; rec?.release(); if (micState == "activ" || micState == "fără semnal") micState = "oprit" }
        }, "mic")
        micThread = t; listener.start()
        t.start()
    }

    private fun stopMic() { val t = micThread; micThread = null; listener.stop(); try { t?.join(600) } catch (_: Exception) {}; micState = "oprit" }

    /** Lets the capture thread end on its own (used from the engine loop, which must not block). */
    private fun releaseMic() { micThread = null; listener.stop(); micState = "oprit" }

    private fun roomPrefs() = app.getSharedPreferences("room", Context.MODE_PRIVATE)
    private fun saveAmbient() { val v = analyzer.ambientDb; if (!v.isNaN()) roomPrefs().edit().putFloat("ambientDb", v).apply() }

    /** "Learn the silence": with the music off, the next 3 s of room noise become the silence level. */
    fun learnSilence() { if (live && micThread != null) analyzer.learnSilence() }

    fun restartAudio() { if (live) { stopMic(); micRetryAt = 0L } }

    @Volatile private var engineFps = 0f
    @Volatile private var ledFps = 0f
    @Volatile private var dmxFps = 0f

    @Volatile private var lastSilent = true
    private var wifiLost = false
    @Volatile var engineFault = ""; private set

    /** A frame of the show; should an effect ever fail, the room gets steady warm light instead of a dark or frozen wall. */
    private fun safeStep(dt: Float, a: AudioFeatures, st: ShowState): EngineFrame = try { engine.step(dt, a, st) } catch (e: Exception) {
        engineFault = "${st.mode} ${st.partyStyle} ${st.djEffect}: ${e}"
        engine = ShowEngine(config.value, evening())
        state.value = st.copy(mode = Mode.CHALET, choreo = "auto")
        engine.step(dt, a, state.value)
    }

    /** The slow chores, once a second on their own thread so that they never hold up a frame. */
    private fun housekeeping(engineT: Thread) {
        while (engineThread === engineT) {
            try { Thread.sleep(1000) } catch (_: InterruptedException) {}
            if (engineThread !== engineT) break
            try {
                val cfg = config.value; val st = state.value; val l = link
                val useDemo = demoAudio.value || cfg.audioSource == "demo"
                if (live && l != null) {
                    // while the LED controller is silent it is called every second and a half, so that it is found
                    // again (at its old address or at a new one) as soon as it is back on the Wi-Fi
                    val ms = System.currentTimeMillis()
                    val ledGone = cfg.ledNode.enabled && !l.online(cfg.ledNode.ip, 12000)
                    l.pollIfDue(if (ledGone) 1500 else 5000, cfg.ledNode.ip, cfg.dmxNode.ip)
                    followLedNode(l, cfg, ms)
                    ledWatch(l, config.value, ms)
                    autoMatch(l, config.value, System.currentTimeMillis())
                }
                if (live) { Speaker.poll(app); EchoTask.tick(app, micSource == "phone" && micState == "activ" && !lastSilent && !useDemo, st.lightDelayMs < 0 && st.needsMusic) }
                if (pose.value && (!live || android.os.SystemClock.elapsedRealtime() > poseUntil)) poseHeads(false)
                if (twin.value && (!live || android.os.SystemClock.elapsedRealtime() > twinUntil)) twinTest(false)
                sleepTick(); maxTick(); songTick(lastSilent); guideTick(lastSilent)
                // the Wi-Fi was gone: when it is back the light rises softly instead of jumping into the middle of the show
                val wifi = l?.wifiConnected ?: false
                if (live && wifi && wifiLost) engine.softStart()
                wifiLost = live && !wifi
                presenceTick()
                _status.value = LinkStatus(
                    live = live, wifi = l?.wifiConnected ?: false, ledOnline = l?.online(cfg.ledNode.ip) ?: false,
                    dmxOnline = l?.online(cfg.dmxNode.ip) ?: false, mic = if (useDemo) "demo" else if (!st.needsMusic) "nefolosit" else micState, localIp = l?.localIp ?: "",
                    error = l?.lastError ?: "", packets = l?.packetsSent ?: 0, fps = engineFps, ledFps = ledFps,
                    sendErrors = l?.sendErrors ?: 0, dmxFps = dmxFps, dmxSeenS = l?.lastSeenMs(cfg.dmxNode.ip)?.let { it / 1000f } ?: -1f,
                    nodes = l?.recentNodes()?.groupBy { it.ip }?.map { (ip, ns) -> "${ns[0].shortName.ifBlank { "Nod Art-Net" }} @ $ip · universuri ${ns.flatMap { it.universes }.distinct().sorted().joinToString(", ")}" } ?: emptyList(),
                    testing = engine.test != null || dmxOverride != null || twin.value,
                    ledBack = live && ledBackAt != 0L && System.currentTimeMillis() - ledBackAt < 10000,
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
        var ledAcc = 1f; var dmxAcc = 1f; var frames = 0; var fpsT = last; var ledSent = 0; var dmxSent = 0
        var lastLed: Array<ByteArray>? = null; var ledSame = 0f
        val wallWait = FrameDelay<Array<ByteArray>>(); val headsWait = FrameDelay<ByteArray>()
        var lastDmx: ByteArray? = null; var sameFor = 0f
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
            val song = if (live && !stEff.noMusic) guide.step(mic, dt) else null
            // Super Sync goes on remembering while the ear is open; whatever ends it, the tape is kept
            val score = if (live && !useDemo && cfg.syncMemory && stEff.directed && !stEff.noMusic) keeper.step(mic, dt) else { keeper.end(); null }
            clickTick(now)
            val made = System.nanoTime()
            val fr = synchronized(lock) { engine.song = song; engine.score = score; safeStep(dt, mic, stEff) }
            if (score != null || live) engine.stage2.sense.let { keeper.mood(it.drive, dt, it.force, it.rise) }
            engine.stage2.arrivals.let { if (it != arrivalsPlayed) { arrivalsPlayed = it; if (live) keeper.dropHeard(MusicSense.LASTING_S) } }          // where the bass comes with all its weight the next time is a drop
            engine.stage2.drops.let { if (it != dropsPlayed) { dropsPlayed = it; if (live) { guide.dropHeard(); keeper.dropHeard() } } }          // a song that is being learned gets the drop on its map
            val directed = stEff.directed && engine.stage2.k > 0f
            val view = if (!directed || !uiVisible && trace == null) null else if (viewN++ % 6 == 0 || lastView == null) engine.stage2.view() else lastView      // ten times a second is enough to read
            lastView = view
            trace?.let { tr ->
                val said = ArrayList<String>(); while (engine.stage2.events.isNotEmpty()) said += engine.stage2.events.removeFirst()
                tr.frame(dt, mic, fr, view, st, cfg, said, (System.nanoTime() - made) / 1e6f, ledFps, dmxFps, link?.sendErrors?.toInt() ?: 0, link?.lastError ?: "")
                if (markDue > 0) { tr.mark(markDue, clicks?.heard == true); markDue = 0 }
                if (traceAt.value != tr.t.toInt()) traceAt.value = tr.t.toInt()
                if (tr.done || !live) { tr.stop(); endTrace() }
            }
            val a = fr.audio
            playTick(fr.play, mic)
            recorder?.let { r -> r.frame(dt, mic, fr, st, ledFps, link?.sendErrors?.toInt() ?: 0); recordLeft.value = if (r.done) 0 else kotlin.math.ceil(r.left).toInt(); if (r.done) endRecording() }
            lastSilent = mic.silent; if (live && cfg.musicMemory) printer.feed(mic, dt)
            val l = link
            // the one that is seen first waits for the other
            val wallOut = wallWait.pass(now, fr.universes, cfg.headsOffsetMs)!!.let { if (it.size == fr.universes.size) it else fr.universes }
            val dmx = headsWait.pass(now, fr.dmxOut, -cfg.headsOffsetMs)
            if (live && l != null) {            // queued: the sender thread does the (possibly slow) Wi-Fi work
                // frame budget in time, not in whole milliseconds: at 30 FPS every engine frame goes out
                // (comparing "33 ms since the last one" with a jittery clock used to drop every other frame)
                val ledInt = 1f / cfg.ledNode.fps; ledAcc = minOf(ledAcc + dt, 2f * ledInt)
                if (cfg.ledNode.enabled && ledAcc >= ledInt - 0.004f) {
                    ledAcc = (ledAcc - ledInt).coerceAtLeast(0f)
                    // a wall that does not change at all (Off, steady light) is only refreshed eight times a second
                    ledSame = if (lastLed?.contentDeepEquals(wallOut) == true) ledSame + ledInt else 0f
                    if (ledSame == 0f || ledSame >= 0.125f) {
                        if (ledSame > 0f) ledSame = ledInt
                        lastLed = wallOut; ledSent++
                        val dest = ledDest(cfg, l)
                        l.syncIp = if (cfg.ledNode.artSync) dest else ""
                        l.queueFrame(dest, engine.mapper.universes, wallOut)
                    }
                }
                val dmxInt = 1f / (if (fr.storm || st.stormy) maxOf(cfg.dmxNode.fps, 40) else cfg.dmxNode.fps);          // 40 is what DMX itself can carry
                dmxAcc = minOf(dmxAcc + dt, 2f * dmxInt)
                if (dmx != null && cfg.dmxNode.ip.isNotBlank() && dmxAcc >= dmxInt - 0.004f) {
                    dmxAcc = (dmxAcc - dmxInt).coerceAtLeast(0f)
                    dmxOverride?.let { o -> for ((ch, v) in o) if (ch in 1..512) dmx[ch - 1] = v.toByte() }
                    // a look that does not change (Relax, Off, a parked head) is only refreshed four times a second:
                    // the node keeps its last frame, and the Wi-Fi stays free for the LED wall
                    sameFor = if (lastDmx?.contentEquals(dmx) == true) sameFor + dmxInt else 0f
                    if (sameFor == 0f || sameFor >= 0.25f) {
                        if (sameFor > 0f) sameFor = dmxInt
                        lastDmx = dmx; dmxSent++
                        l.queueFrame(cfg.dmxNode.ip, intArrayOf(cfg.dmxNode.universe), arrayOf(dmx))
                    }
                }
            }
            frames++
            if (now - fpsT > 1_000_000_000L) { engineFps = frames * 1e9f / (now - fpsT); ledFps = ledSent * 1e9f / (now - fpsT); dmxFps = dmxSent * 1e9f / (now - fpsT); frames = 0; ledSent = 0; dmxSent = 0; fpsT = now }
            if (uiVisible) _frame.value = UiFrame(
                rows = fr.preview.rows, leds = fr.preview.d, heads = fr.heads, effect = fr.effectName, section = fr.section, style = fr.styleName,
                program = fr.program.label, bpm = a.bpm, level = a.level, bass = a.bass, mid = a.mid, high = a.high, bands = a.bands,
                beatCount = a.beatCount, powerW = fr.powerW, standby = fr.standby, limited = fr.safetyLimited, silent = a.silent, t = (now / 1_000_000_000.0 % 100000.0).toFloat(), micDb = mic.rmsDb, gateDb = mic.gateDb, learning = mic.learning, micSilent = mic.silent,
                beatPhase = a.beatPhase, dmx = fr.dmx, moment = fr.moment, choreo = fr.choreo, stage = fr.stage, effectId = fr.effectId, paletteId = fr.paletteId, quick = fr.quick, play = fr.play,
                song = song?.song?.name ?: "", songPart = song?.part, songAt = song?.t ?: 0f, toDrop = song?.toDrop ?: -1f,
                sync2 = view,
            )
            // nothing to do when the screen is off and the show is not live: stop the thread
            if (!live && !uiVisible) { if (idleSince == 0L) idleSince = ms else if (ms - idleSince > 3000) {
                presence?.stop(); presence = null; otherController.value = null; engine.play(null); playTick(null, mic)
                synchronized(lock) { engineThread = null }; return } } else idleSince = 0L
            // a steady beat of frames: each one is due a fixed time after the previous one was due (not after it
            // finished), so a late frame does not push all the following ones and the motion stays even
            // 60 frames a second while it is seen or sent: smooth motion on the screen, and on the wall up to the FPS set
            val target = if (live || uiVisible) 16_666_667L else 200_000_000L
            next += target
            val after = System.nanoTime()
            frameMs += ((after - made) / 1e6f - frameMs) * 0.05f; if (after > next + target / 2) lateFrames++
            if (next < after - target) next = after              // far behind (the phone was busy): start the beat again
            val wait = next - after
            if (wait > 0) try { Thread.sleep(wait / 1_000_000L, (wait % 1_000_000L).toInt()) } catch (_: InterruptedException) {}
        }
    }

    private const val MAX_SONGS = 60
    @Volatile private var ledMissingSince = 0L

    /**
     * The LED controller can come back at another address (the router hands out a new one after a restart, or after
     * the controller was switched to another mode in BanlanX and back).  When the address in Settings stays silent and
     * exactly one SP801E answers somewhere else, the app follows it.
     */
    private fun followLedNode(l: ArtNetLink, cfg: AppConfig, ms: Long) {
        if (!cfg.ledNode.enabled || l.online(cfg.ledNode.ip, 12000)) { ledMissingSince = 0L; return }
        if (ledMissingSince == 0L) { ledMissingSince = ms; return }
        if (ms - ledMissingSince < 3000) return
        val ip = ArtNet.ledController(l.recentNodes(15000), cfg.ledNode.ip, cfg.dmxNode.ip) ?: return
        ledMissingSince = 0L; lastLayout = null
        updateConfig(cfg.copy(ledNode = cfg.ledNode.copy(ip = ip)))
    }

    @Volatile private var ledSeen = false
    @Volatile private var ledGoneAt = 0L
    @Volatile private var ledBackAt = 0L

    /**
     * The LED controller restarted (a power cut, someone pulled its plug): the show keeps sending all the while, so
     * the wall lights up again by itself as soon as the controller is back on the Wi-Fi.  Here its return is noticed:
     * packet numbering starts afresh (a restarted node must not see "old" numbers), its universes are read again, and
     * the main screen says that it is back.
     */
    private fun ledWatch(l: ArtNetLink, cfg: AppConfig, ms: Long) {
        if (!cfg.ledNode.enabled) { ledGoneAt = 0L; return }
        if (l.online(cfg.ledNode.ip, 12000)) {
            if (ledSeen && ledGoneAt != 0L) { l.resetPeer(cfg.ledNode.ip); lastLayout = null; ledBackAt = ms; engine.softStart() }
            ledSeen = true; ledGoneAt = 0L
        } else if (ledGoneAt == 0L) ledGoneAt = ms
    }

    val ledCheck = MutableStateFlow(NetCheck())

    /**
     * "Verifică totul": everything that can keep the LED wall dark, checked in one go – the Wi-Fi, the controller and its
     * address, the universes, the levels, OFF, a test pattern left on, another phone.  What is safe to put right is put
     * right at once (and said so); the rest is explained in plain words.  Works before START too.
     */
    fun checkLedNode() {
        if (ledCheck.value.running) return
        ledCheck.value = NetCheck(running = true, text = "Verific…")
        Thread({
            val own = link
            val l = own ?: ArtNetLink(app).also { it.start() }
            val lines = ArrayList<String>(); var bad = false
            fun ok(t: String) { lines += "✓ $t" }
            fun fixed(t: String) { lines += "🔧 $t" }
            fun warn(t: String) { lines += "✕ $t"; bad = true }
            try {
                var n = 0
                while (!l.wifiConnected && n++ < 30) Thread.sleep(100)
                if (!l.wifiConnected) { ledCheck.value = NetCheck(text = "✕ Telefonul nu este conectat la Wi-Fi. Conectează-l la Wi-Fi-ul cabanei (nu la rețeaua de oaspeți).", ok = false); return@Thread }
                ok("Wi-Fi conectat" + (if (l.localIp.isNotEmpty()) " (telefonul: ${l.localIp})" else ""))
                var cfg = config.value
                if (!cfg.ledNode.enabled) { editConfig { it.copy(ledNode = it.ledNode.copy(enabled = true)) }; fixed("Trimiterea către panouri era oprită – am pornit-o.") }
                repeat(3) { l.poll(config.value.ledNode.ip, config.value.dmxNode.ip); Thread.sleep(700) }
                val nodes = l.recentNodes(10000)
                val sp = nodes.filter { it.looksLikeSp801e }.distinctBy { it.ip }
                cfg = config.value
                val here = nodes.firstOrNull { it.ip == cfg.ledNode.ip }
                val moved = ArtNet.ledController(nodes, cfg.ledNode.ip, cfg.dmxNode.ip)
                when {
                    here != null -> ok("Controlerul ${here.shortName.ifBlank { "LED" }} răspunde la ${cfg.ledNode.ip}.")
                    moved != null -> { editConfig { it.copy(ledNode = it.ledNode.copy(ip = moved)) }; lastLayout = null
                        fixed("Controlerul își schimbase adresa (${cfg.ledNode.ip} → $moved). Am trecut adresa nouă.") }
                    sp.size > 1 -> warn("Răspund mai multe controlere SP801E: alege-l mai jos pe cel al panourilor.")
                    else -> warn("Controlerul SP801E nu răspunde nicăieri în rețea. În BanlanX: modul Art-Net și Wi-Fi-ul cabanei. Dacă tocmai l-ai comutat, scoate-l din priză 10 secunde și apasă din nou «Verifică totul».")
                }
                cfg = config.value
                config.value.ledNode.ip.let { ip -> nodes.firstOrNull { it.ip == ip } }?.let { n ->
                    if (n.reportedIp.isNotEmpty()) lines += "ℹ Controlerul scrie în răspuns adresa ${n.reportedIp}, dar răspunde de la ${n.ip}: trimit la ${n.ip}."
                    // a poll sent straight to the controller: do packets addressed to it get there?
                    val t0 = System.currentTimeMillis()
                    repeat(3) { l.pollDirect(n.ip); Thread.sleep(500) }
                    val direct = l.recentNodes(10000).any { it.ip == n.ip && it.seenAt >= t0 }
                    // sending to the whole network is never switched on here: Wi-Fi sends broadcasts slowly and the wall lags
                    if (direct) {
                        ok("Controlerul primește ce îi trimite telefonul direct.")
                    } else lines += "ℹ Controlerul n-a răspuns la mesajele trimise direct. Dacă panourile nu se aprind, în BanlanX apasă Disconnect, pune modul Art-Net și închide aplicația."
                    if (config.value.ledNode.artSync) { editConfig { it.copy(ledNode = it.ledNode.copy(artSync = false)) }
                        fixed("Era pornit «ArtSync după fiecare cadru» – nu e nevoie de el aici, l-am oprit.") }
                }
                cfg = config.value
                // the universes the controller says it listens to (set in BanlanX), against the ones the app sends to
                val lay = ArtNet.layout(nodes, cfg.ledNode.ip)
                if (lay != null) {
                    val (first, per) = lay
                    val want = List(4) { first + it * per }
                    if (cfg.ports.map { it.universe } == want && cfg.ledNode.universesPerPort == per) ok("Universurile se potrivesc cu BanlanX (porturile încep la ${want.joinToString(", ")}).")
                    else {
                        editConfig { c -> c.copy(ports = c.ports.mapIndexed { i, p -> p.copy(universe = want[i], startChannel = 1, pixelsPerUniverse = 170) },
                            ledNode = c.ledNode.copy(universesPerPort = per, fullPackets = true)) }
                        fixed("Universurile din BanlanX erau altele – le-am potrivit (porturile încep la ${want.joinToString(", ")}, $per pe port).")
                    }
                } else if (nodes.any { it.ip == cfg.ledNode.ip }) ok("Universuri: controlerul nu le-a raportat complet; rămân cele din setări (${cfg.ports.joinToString(", ") { it.universe.toString() }}).")
                val pixels = cfg.profiles.sumOf { it.pixels }
                if (cfg.profiles.size == NUM_PROFILES && pixels > 0) ok("Benzi: ${cfg.profiles.size} profile, $pixels pixeli, pe porturile ${cfg.profiles.map { it.port }.distinct().sorted().joinToString(", ")}.")
                else warn("Benzile nu sunt configurate (Setări → Benzi LED).")
                if (cfg.safety.maxLedBrightness < 0.3f) { val v = cfg.safety.maxLedBrightness
                    editConfig { it.copy(safety = it.safety.copy(maxLedBrightness = 0.85f)) }; fixed("Luminozitatea maximă LED era ${(v * 100).toInt()}% – am pus-o la 85%.") }
                else ok("Luminozitatea maximă LED: ${(cfg.safety.maxLedBrightness * 100).toInt()}%.")
                val st = state.value
                if (st.blackout) { setState { it.copy(blackout = false) }; fixed("Era apăsat OFF (totul stins) – l-am anulat.") }
                if (st.master < 0.2f) { setState { it.copy(master = 1f) }; fixed("Intensitatea generală era ${(st.master * 100).toInt()}% – am pus-o la 100%.") }
                if (st.brightness < 0.15f) { setState { it.copy(brightness = 0.7f) }; fixed("Luminozitatea era ${(st.brightness * 100).toInt()}% – am pus-o la 70%.") }
                if (!st.blackout && st.master >= 0.2f && st.brightness >= 0.15f) ok("Nivelurile: luminozitate ${(st.brightness * 100).toInt()}%, intensitate generală ${(st.master * 100).toInt()}%.")
                if (engine.test != null || dmxOverride != null) { setTest(null); dmxOverride = null; fixed("Rămăsese pornit un test de calibrare – l-am oprit.") }
                otherController.value?.let { warn("Luminile sunt comandate acum de alt telefon: «$it». Apasă PORNEȘTE pe acesta ca să le preiei.") }
                // what the controller itself says, once frames have been going out for a moment
                if (live && cfg.ledNode.enabled) {
                    Thread.sleep(1500); l.poll(cfg.ledNode.ip); Thread.sleep(1200)
                    val mine = l.recentNodes(4000).filter { it.ip == config.value.ledNode.ip }
                    if (mine.any { it.goodOutput.isNotEmpty() }) {
                        if (mine.any { it.outputting }) { ok("Controlerul confirmă că primește culorile de la telefon.")
                            lines += "ℹ Dacă panourile tot stau stinse: aplicația BanlanX a rămas conectată la controler. În BanlanX apasă Disconnect, pune modul Art-Net și închide aplicația." }
                        else lines += "ℹ Controlerul spune că nu primește culori de la telefon (unele controlere nu raportează corect asta). Încearcă: Setări → Rețea → «ArtSync după fiecare cadru»."
                    }
                    mine.map { it.report }.firstOrNull { it.isNotBlank() }?.let { lines += "ℹ Raportul controlerului: $it" }
                }
                if (!live) lines += "ℹ Luminile nu sunt pornite acum: apasă PORNEȘTE LUMINILE (sau redeschide aplicația)."
                if ((st.mode == Mode.PARTY || st.mode == Mode.DJ) && !st.noMusic) lines += "ℹ În Party și DJ, fără muzică, panourile stau pe o lumină slabă, nemișcată; pornesc odată cu muzica."
                ledCheck.value = NetCheck(text = lines.joinToString("\n"), ok = !bad, nodes = sp)
            } catch (e: Exception) { ledCheck.value = NetCheck(text = "Eroare la verificare: ${e.message}", ok = false) }
            finally { if (own == null) l.stop() }
        }, "led-check").start()
    }

    /**
     * Where the LED frames go: always straight to the controller.  Sending to the whole network (tried in 2.3.2) makes
     * the Wi-Fi send every frame at its slowest rate and the wall falls seconds behind, so it is never used.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun ledDest(cfg: AppConfig, l: ArtNetLink) = cfg.ledNode.ip

    fun useLedNode(ip: String) = editConfig { it.copy(ledNode = it.ledNode.copy(ip = ip, enabled = true)) }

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
