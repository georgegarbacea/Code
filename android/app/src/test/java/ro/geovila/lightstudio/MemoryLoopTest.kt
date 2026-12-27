package ro.geovila.lightstudio

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord
import ro.geovila.lightstudio.core.Mode
import java.io.File

/** From the microphone to the file: the whole app hears a song twice (three times as fast as it is, so that nobody waits). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MemoryLoopTest {
    @After fun quiet() { ShowController.stopLive(false); ShadowAudioRecord.clearSource(); ShowController.setState { it.copy(mode = Mode.CHALET, duo = "", source = "phone") } }

    @Test fun theAppRemembersWhatTheMicrophoneHears() {
        val app: Application = ApplicationProvider.getApplicationContext(); Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO); ShowController.init(app)
        ShowController.editConfig { it.copy(ledNode = it.ledNode.copy(ip = "127.0.0.1"), dmxNode = it.dmxNode.copy(ip = "127.0.0.1"), audioSource = "mic", syncMemory = true) }
        ShowController.demoAudio.value = false; ShowController.forgetScores(); ShowController.superSync2(); ShowController.setState { it.copy(source = "mic") }
        fun song() = LabSong("x", 124.0, listOf(LabPart("a", 32, kick = 0.8f, pattern = floatArrayOf(0f, 0.75f, 1.5f, 2f, 3f), snare = 0.25f, hats = 0.1f, bass = 0.25f, tune = 0.15f), LabPart("b", 32, pad = 0.08f, tune = 0.18f, hats = 0.1f), LabPart("c", 64, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, tune = 0.12f)), 9)
        val x = song(); val first = FloatArray((x.seconds * 44100).toInt()) { x.at(it / 44100.0) }; val rest = 8 * 44100          // room, song, room, song: the first seconds tell the app how quiet the room is
        var k = 0L; var began = 0L
        ShadowAudioRecord.setSourceProvider { object : ShadowAudioRecord.AudioRecordSource {
            override fun readInShortArray(audioData: ShortArray, offsetInShorts: Int, sizeInShorts: Int, isBlocking: Boolean): Int {
                if (began == 0L) began = System.nanoTime(); val due = began + k * 1_000_000_000L / (3 * 44100L); val wait = due - System.nanoTime(); if (wait > 0) Thread.sleep(wait / 1_000_000L, (wait % 1_000_000L).toInt())
                for (i in 0 until sizeInShorts) { val n = (k + i).toInt(); val v = if (n >= 2 * (rest + first.size)) 0f else (n % (rest + first.size) - rest).let { if (it < 0) 0f else first[it] }; audioData[offsetInShorts + i] = (v * 20000f + (n % 7) - 3).toInt().toShort() }
                k += sizeInShorts; return sizeInShorts }
        } }
        ShowController.onUiVisible(true); ShowController.goLive()
        fun wait(s: Float, what: () -> Boolean): Boolean { val end = System.nanoTime() + (s * 1e9).toLong(); while (System.nanoTime() < end) { if (what()) return true; Thread.sleep(50) }; return what() }
        fun must(name: String, s: Float, what: () -> Boolean) { val ok = wait(s, what); assertTrue("$name: ${ShowController.songMind.value}, microphone ${ShowController.status.value.mic}, ${k / 44100f} s heard", ok) }
        must("it is on the tape", 12f) { ShowController.songMind.value.taped > 5f }
        must("kept once it is over", 30f) { ShowController.songMind.value.count == 1 }; val dir = File(app.filesDir, "scores")
        must("on the phone", 3f) { dir.listFiles().orEmpty().any { it.name.endsWith(".score") } }
        must("known again", 20f) { ShowController.songMind.value.times > 0 }; println("SYNC loop known again ${(k - first.size - 2 * rest) / 44100f} s into it")
        ShowController.stopLive(false); must("the show is over, it is heard twice", 5f) { ShowController.songMind.value.let { it.times == 0 && it.count == 1 } }
        ShowController.forgetScores(); assertEquals(0, ShowController.songMind.value.count); must("nothing is left", 3f) { dir.listFiles().orEmpty().none { it.name.endsWith(".score") } }
    }
}
