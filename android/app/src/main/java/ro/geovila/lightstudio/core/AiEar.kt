package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The switch and the sliders of Super Sync AI; 50 is how it was made, 0 takes a layer out. */
@Serializable
data class AiSettings(
    /** Off = Super Sync exactly as it is without it. */
    val on: Boolean = true,
    val voice: Int = 50, val voiceShow: Int = 50, val bass: Int = 50, val instruments: Int = 50, val highs: Int = 50,
    /** A name of [VoiceShow.Look]; empty = another one with every phrase. */
    val voiceLook: String = "",
    /** How far the beams of the heads swell with the voice; 0 = not at all. */
    val heads: Int = 50,
    /** In the pauses calm pictures ([PauseShow]) instead of the dark alone. */
    val pauses: Boolean = true,
    /** How softly the strokes come and go. */
    val smooth: Int = 50,
    /** For a long evening: softer strokes, less light at the top, no fast flashes. */
    val comfort: Boolean = false,
) {
    fun checked() = copy(voice = voice.coerceIn(0, 100), voiceShow = voiceShow.coerceIn(0, 100), bass = bass.coerceIn(0, 100), instruments = instruments.coerceIn(0, 100), highs = highs.coerceIn(0, 100), heads = heads.coerceIn(0, 100), smooth = smooth.coerceIn(0, 100))
    companion object { fun gain(v: Int) = if (v <= 50) v / 50f else 1f + (v - 50) / 50f * 0.6f }
}

/** What the model has said about the last second: one number 0..1 for each of its 521 kinds of sound; and how long it took. */
class AiHeard(val scores: FloatArray, val ms: Float, val n: Int)

/** The last answer of the model, from its own thread to the show; null = it does not run. */
object AiNow {
    @Volatile var heard: AiHeard? = null
    @Volatile var labels: List<String> = emptyList()
    /** For the screen: what it is doing; how often it listens, ms. */
    @Volatile var state: String = "oprit"
    @Volatile var everyMs: Int = 0
}

/**
 * Makes one meaning out of the 521 numbers.  In music the model gives nearly everything to "Music"; for singing over a full
 * arrangement there are only one to twenty hundredths left – but with no voice there are a few thousandths at most.  So the ratio
 * counts and not the number.  A kind the model does not know under that name is simply not asked for.
 */
class AiEar {
    private var names: List<String> = emptyList(); private var sing = IntArray(0); private var talkI = IntArray(0); private var music = IntArray(0)
    private val kinds = Array(4) { IntArray(0) }; private var last: AiHeard? = null; private var age = 99f
    private var wantVocal = 0f; private var wantTalk = 0f; private var wantMusic = 0f; private val want = FloatArray(4)
    /** 0..1: somebody sings; somebody only talks, without music; there is music. */
    var vocal = 0f; private set
    var talk = 0f; private set
    var musicK = 0f; private set
    /** Piano, guitar, drums, electronic; 0..1. */
    val instruments = FloatArray(4)
    /** Seconds since the last answer, and whether it can be relied on. */
    val since: Float get() = age
    val ok: Boolean get() = age < 3f && names.isNotEmpty()

    /** [keen] 1 = as it was measured, more = a softer voice is enough. */
    fun step(dt: Float, h: AiHeard?, labels: List<String>, keen: Float = 1f) {
        if (labels !== names) { names = labels; fun of(vararg w: String) = w.map { labels.indexOf(it) }.filter { it >= 0 }.toIntArray()
            sing = of("Singing", "Choir", "Chant", "Mantra", "Child singing", "Synthetic singing", "Rapping", "Humming", "Vocal music", "A capella"); talkI = of("Speech", "Conversation", "Narration, monologue", "Child speech, kid speaking", "Chatter"); music = of("Music")
            kinds[0] = of("Piano", "Electric piano", "Keyboard (musical)"); kinds[1] = of("Guitar", "Acoustic guitar", "Electric guitar", "Steel guitar, slide guitar", "Plucked string instrument"); kinds[2] = of("Drum", "Drum kit", "Drum machine", "Percussion", "Snare drum", "Bass drum", "Cymbal"); kinds[3] = of("Electronic music", "Synthesizer", "Techno", "House music", "Trance music", "Electronica", "Dubstep", "Electronic dance music") }
        age += dt
        if (h != null && h !== last) { last = h; age = 0f; val s = h.scores
            fun any(i: IntArray): Float { var no = 1f; for (j in i) if (j < s.size) no *= 1f - s[j].coerceIn(0f, 1f); return 1f - no }
            fun scale(p: Float, lo: Float, hi: Float) = smoothstep(ln(lo), ln(hi), ln(p * keen + 1e-5f))
            wantVocal = scale(any(sing), 0.006f, 0.05f); wantMusic = any(music); wantTalk = smoothstep(0.25f, 0.6f, any(talkI)) * (1f - smoothstep(0.25f, 0.6f, wantMusic)); for (j in 0..3) want[j] = scale(any(kinds[j]), 0.004f, 0.12f) }
        if (h == null || age > 3f) { wantVocal = 0f; wantTalk = 0f; wantMusic = 0f; want.fill(0f) }
        // a voice takes a breath now and then: it is not gone at once
        vocal += (wantVocal - vocal) * min(1f, dt / (if (wantVocal > vocal) 0.45f else 2.2f)); talk += (wantTalk - talk) * min(1f, dt / 0.6f); musicK += (wantMusic - musicK) * min(1f, dt / 1f); for (j in 0..3) instruments[j] += (want[j] - instruments[j]) * min(1f, dt / 1.5f)
    }
}

/**
 * The state of the music, the same for every light in the room; all 0..1 unless said otherwise.  It is filled sixty times a second
 * from what the quick ear hears, and carries along what the model said last.
 */
class MusicState {
    var energy = 0f; var subBass = 0f; var bass = 0f; var kick = 0f; var snare = 0f; var mids = 0f; var highs = 0f
    var vocalPresence = 0f; var vocalEnergy = 0f; var instrumental = 0f; var harmonic = 0f; var transient = 0f
    var beatConfidence = 0f; var beatPhase = 0f; var energyTrend = 0.5f; var dropConfidence = 0f; var silence = 1f; var talk = 0f
    var bpm = 0f; var t = 0f; var aiAge = 99f; var ai = false
    val instruments = FloatArray(4)
}

/** From the rate of the microphone to the 16 kHz of the model, with everything above 7.2 kHz taken out before it can fold back. */
class Down16(rate: Int) {
    private val ratio = rate / 16000.0; private val cut = min(0.45, 7200.0 / rate)
    private val table = Array(PHASES + 1) { p -> FloatArray(TAPS) { i -> val x = i - (TAPS / 2 - 1) - p / PHASES.toDouble(); val s = if (kotlin.math.abs(x) < 1e-9) 2 * cut else sin(2 * PI * cut * x) / (PI * x); val u = (x + TAPS / 2) / TAPS; (s * (0.5 - 0.5 * kotlin.math.cos(2 * PI * u.coerceIn(0.0, 1.0)))).toFloat() } }
    private val old = FloatArray(TAPS); private var pos = TAPS / 2.0; private var work = FloatArray(0)

    /** The [n] new samples of [x]; every sample at 16 kHz goes to [out]. */
    fun feed(x: FloatArray, n: Int, out: (Float) -> Unit) {
        if (work.size < n + TAPS) work = FloatArray(n + TAPS); old.copyInto(work); x.copyInto(work, TAPS, 0, n); val end = n + TAPS
        while (pos + TAPS / 2 < end) { val i = pos.toInt(); val h = table[((pos - i) * PHASES + 0.5).toInt()]; val from = i - (TAPS / 2 - 1); var s = 0f; for (j in 0 until TAPS) s += h[j] * work[from + j]; out(s); pos += ratio }
        pos -= n; work.copyInto(old, 0, n, end); if (pos < TAPS / 2.0 - 1) pos = max(pos, TAPS / 2.0 - 1)
    }
    private companion object { const val TAPS = 48; const val PHASES = 32 }
}
