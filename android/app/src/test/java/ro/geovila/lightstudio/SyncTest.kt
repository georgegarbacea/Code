package ro.geovila.lightstudio

import org.junit.Assert.*
import org.junit.Test
import ro.geovila.lightstudio.core.*
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** "Super Sync", the ears it needs and the time between wall and heads. */
class SyncTest {
    private val dt = 1f / 60f

    /** A drum kit with a bass and a tune over it; the notes are known. */
    private class Band(seed: Long, val bpm: Double) {
        private val r = Random(seed); private val nz = Random(seed + 1); val spb = 60 / bpm
        val tune = List(32) { 60 + intArrayOf(0, 2, 4, 5, 7, 9, 11, 12, 14)[r.nextInt(9)] }; private val roots = List(4) { 36 + r.nextInt(8) }
        fun noteAt(t: Double) = tune[(t / spb / 2).toInt() % 32]
        private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)
        private var last = 0.0
        fun at(t: Double): Float {
            val beat = t / spb; val b = beat % 1; val s = b * spb; val n = nz.nextGaussian(); val hp = n - last; last = n
            var v = 0.8 * sin(2 * PI * (48 * s + 3 * (1 - exp(-30 * s)))) * exp(-s * 9)                                   // bass drum on every beat
            if (beat.toInt() % 2 == 1) v += 0.35 * n * exp(-s * 25)                                                       // clap on two and four
            val h = ((beat + 0.5) % 1) * spb; v += 0.12 * hp * exp(-h * 60)                                               // hats between the beats
            v += 0.2 * sin(2 * PI * hz(roots[(beat / 8).toInt() % 4]) * t)
            val f = hz(noteAt(t)); val into = (beat % 2) * spb; for (k in 1..4) v += 0.25 / k * sin(2 * PI * f * k * t) * (0.6 + 0.4 * exp(-into * 2))
            return (0.45 * v).toFloat()
        }
    }
    private fun hear(x: (Double) -> Float, seconds: Double, gain: Float = 1f, each: (Float, AudioFeatures) -> Unit) {
        val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -70f }; var k = 0L; val end = (seconds * 44100).toLong(); val buf = FloatArray(735)
        while (k < end) { for (i in buf.indices) buf[i] = x((k + i) / 44100.0) * gain; k += buf.size; each((k / 44100.0).toFloat(), an.process(buf)) }
    }

    @Test fun itHearsTheSnareTheCymbalsAndTheTune() {
        for ((seed, bpm) in listOf(1L to 124.0, 2L to 100.0, 3L to 140.0)) {
            val band = Band(seed, bpm); var snares = 0; var good = 0; var hats = 0; var right = 0; var all = 0; var s0 = -1; var h0 = -1; val from = 12.0; val to = 36.0
            hear(band::at, to, 0.6f) { t, a -> val beat = t / band.spb
                if (t > from) { if (a.snareCount != s0 && s0 >= 0) { snares++; val off = (beat % 2) - 1; if (off * band.spb in -0.03..0.09) good++ }; if (a.hatCount != h0 && h0 >= 0) hats++
                    val into = (beat % 2) * band.spb; if (into > 0.25) { all++; if (a.note == band.noteAt(t.toDouble()) % 12) right++ } }
                s0 = a.snareCount; h0 = a.hatCount }
            val beats = (to - from) / band.spb
            println("SYNC ears $bpm: snares $snares (right place $good) of ${(beats / 2).toInt()}, hats $hats of ${beats.toInt()}, note right ${100 * right / all}%")
            assertTrue("$good snares", good > 0.8 * beats / 2); assertTrue("$snares snares", snares < 1.25 * beats / 2); assertTrue("$hats hats", hats > 0.8 * beats); assertTrue("note ${100 * right / all}%", right > 0.7 * all)
        }
    }

    private fun sound(t: Float, bpm: Float, loud: Float, snare: Boolean = true, silent: Boolean = false): AudioFeatures {
        val bt = t * bpm / 60f; val b = bt.toInt(); val ph = bt - b; val hit = exp(-ph * 5f)
        if (silent) return AudioFeatures(t = t, silent = true, silenceS = 5f)
        return AudioFeatures(t = t, level = loud, bass = loud * (0.4f + 0.5f * hit), sub = loud * hit, mid = 0.5f * loud, high = 0.4f * loud, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b, energy = loud, energyLong = loud, silent = false,
            snareCount = if (snare) (b + 1) / 2 else 0, hatCount = (bt * 2).toInt(), note = intArrayOf(0, 4, 7, 9, 2, 5)[b / 2 % 6], noteHeight = (b / 2 % 6) / 6f, noteSure = 0.7f)
    }
    private val on = Duos.byId(Duos.SYNC)!!.apply(ShowState(brightness = 0.8f))
    private fun wallOf(f: EngineFrame) = f.preview.d.average().toFloat()

    /** With filters whose colours are known the wheel turns between the blows, never on them. */
    @Test fun theWheelTurnsBetweenTheBlows() {
        var plain = 0
        val c = installedConfig(); val named = c.copy(fixtureProfiles = c.fixtureProfiles.map { p -> if (p.id != SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> s.copy(rgb = intArrayOf(0xFFFFFF, 0xFF0000, 0xFF8800, 0xFFEE00, 0x00FF44, 0x00AAFF, 0x5500FF, 0xFF00AA)[i % 8]) }) })
        for ((conf, bpm) in listOf(c to 100f, named to 100f, c to 128f, named to 128f)) { val e = ShowEngine(conf); var lit = 0; var all = 0; val seen = HashSet<Int>(); var turns = 0; var last = 0; var b0 = -1; var best = 0f
            repeat(60 * 40) { i -> val t = i * dt; val a = sound(t, bpm, 0.85f); val f = e.step(dt, a, on); if (t < 8f) return@repeat
                if (a.beatCount != b0) { if (b0 >= 0) { all++; if (best > 0.7f) lit++ }; b0 = a.beatCount; best = 0f }; if (a.beatPhase < 0.2f) best = maxOf(best, f.heads[0].dimmer, f.heads[1].dimmer)
                val w = f.dmx[7].toInt() and 255; if (w != last) turns++; last = w; seen += w }
            println("SYNC wheel named=${conf === named} at $bpm: $lit of $all beats lit, ${seen.size} filters, $turns turns in 32 s"); plain = if (conf === named) plain else lit; if (conf === named) { assertTrue("$lit of $all, $plain without filters", lit >= plain - 2); assertTrue(seen.size >= 3) } } }

    /** Never more than three flashes in any second, on the wall and on each head, whatever the tempo. */
    @Test fun itNeverFlashesFast() {
        for (bpm in listOf(90f, 128f, 150f, 174f, 180f, 190f)) {
            val e = ShowEngine(installedConfig()); val times = List(4) { ArrayList<Float>() }; val low = FloatArray(4) { 1f }; val high = FloatArray(4); val up = BooleanArray(4)
            repeat(60 * 40) { i -> val t = i * dt; val f = e.step(dt, sound(t, bpm, 0.85f), on)
                val v = floatArrayOf(wallOf(f), f.heads[0].dimmer, f.heads[1].dimmer, if (f.heads[0].ring != 0 || f.heads[1].ring != 0) 1f else 0f)
                for (c in 0..3) { val step = if (c == 0) 0.05f else 0.2f        // a flash: up by this much after having been down by it
                    if (up[c]) { high[c] = maxOf(high[c], v[c]); if (v[c] < high[c] - step) { up[c] = false; low[c] = v[c] } }
                    else { low[c] = minOf(low[c], v[c]); if (v[c] > low[c] + step) { up[c] = true; high[c] = v[c]; if (t > 6f) times[c] += t } } } }
            val most = times.map { l -> l.indices.maxOfOrNull { i -> l.count { it >= l[i] && it < l[i] + 0.999f } } ?: 0 }
            println("SYNC flashes at $bpm: most in a second wall ${most[0]} heads ${most[1]} ${most[2]} rings ${most[3]}; a second ${times.map { "%.1f".format(it.size / 34f) }}")
            assertTrue("$bpm $most", most.all { it <= 3 }); assertTrue("$bpm wall answers", times[0].size > 34); assertTrue("$bpm rings answer", times[3].size > 34)
        }
    }

    @Test fun everySoundHasItsLightOnBoth() {
        val e = ShowEngine(installedConfig()); val bpm = 120f; var colour = 0; var same = 0; var quiet = 0f; var loud = 0f; var nq = 0; var nl = 0; var turns = 0; var both = 0; val lag = ArrayList<Float>(); var lastWall = 0f; var lastHead = 0f
        var wallUp = -1f; var headUp = -1f; val places = HashSet<Int>()
        repeat(60 * 60) { i -> val t = i * dt; val part = if (t < 20) 0.85f else if (t < 40) 0.2f else 0.85f; val a = sound(t, bpm, part); val f = e.step(dt, a, on)
            val w = wallOf(f); val h = maxOf(f.heads[0].dimmer, f.heads[1].dimmer)
            if (t in 8f..20f) { loud += w + h; nl++
                if (a.beatPhase > 0.6f) { wallUp = -1f; headUp = -1f } else { if (w > lastWall + 0.008f && wallUp < 0f) wallUp = t; if (h > lastHead + 0.15f && headUp < 0f) { headUp = t; if (wallUp >= 0f) lag += t - wallUp } }
                val r = f.heads.map { it.ring }; if (r[0] != 0 && r[1] != 0) both++ else if (r[0] != 0 || r[1] != 0) turns++
                r.firstOrNull { it != 0 }?.let { ring -> colour++; places += ring and 0xE0E0E0; val o = f.preview.idx(5, 1); val d = f.preview.d; val m = maxOf(d[o], d[o + 1], d[o + 2]); val lo = minOf(d[o], d[o + 1], d[o + 2]); val rc = List(3) { (ring shr (16 - 8 * it) and 255) / 255f }; val rl = rc.min()
                    // apart from the white of the blow
                    if (m > 0.02f && (0..2).all { c -> abs((d[o + c] - lo) / (m - lo + 1e-4f) - (rc[c] - rl) / (1f - rl + 1e-4f)) < 0.25f }) same++ } }
            if (t in 32f..40f) { quiet += w + h; nq++ }
            lastWall = w; lastHead = h }
        println("SYNC loud ${loud / nl} quiet ${quiet / nq}, colour the same $same of $colour, ${places.size} colours, rings together $both one at a time $turns, heads after wall ${lag.average()} s (${lag.size})")
        assertTrue(loud / nl > 2.5f * quiet / nq); assertTrue("$same of $colour", same > 0.9 * colour); assertTrue("${places.size} colours", places.size >= 4); assertTrue(both > 50 && turns > 50); assertTrue("lag ${lag.average()}", lag.size > 10 && lag.average() < 0.035)
        var f = e.step(dt, sound(0f, bpm, 0f, silent = true), on); repeat(60 * 5) { f = e.step(dt, sound(0f, bpm, 0f, silent = true), on) }
        assertTrue("dark in silence", wallOf(f) < 0.02f && f.heads.all { it.dimmer < 0.02f && it.ring == 0 })
    }

    @Test fun theQuickerOneWaits() {
        val d = FrameDelay<Int>(); val ms = 1_000_000L
        assertEquals(7, d.pass(0, 7, 0)); var out = -1; for (i in 0..60) { out = d.pass(i * 16 * ms, i, 100)!!; if (i > 8) assertTrue("$i $out", (i - out) * 16 in 100..116) }
        assertNull(d.pass(1000 * ms, null, 100)); assertEquals(99, d.pass(1016 * ms, 99, 100)); assertEquals(5, d.pass(1032 * ms, 5, 0))
    }

    /** The test picture: wall and heads are lit in the same frames, white, less than once a second. */
    @Test fun theTwinFlashIsOne() {
        val e = ShowEngine(installedConfig()); e.twin = true; var n = 0; var was = false
        repeat(60 * 15) { i -> val f = e.step(dt, AudioFeatures(), ShowState()); val w = wallOf(f) > 0.2f; val h = f.dmx[5].toInt() and 255 > 100 && f.dmx[18].toInt() and 255 > 100 && f.heads.all { it.ring == 0xFFFFFF && it.rgb == 0xFFFFFF }
            assertEquals("frame $i", w, h); if (w && !was) n++; was = w }
        assertTrue("$n", n in 9..12); e.twin = false; val f = e.step(dt, AudioFeatures(), ShowState()); assertTrue(f.heads.all { it.ring == 0 })
    }
}
