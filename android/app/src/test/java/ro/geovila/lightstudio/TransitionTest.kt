package ro.geovila.lightstudio

import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One picture gives way to the next without a dip in the light, a jump or a frozen moment. */
class TransitionTest {
    private val dt = 1f / 60f
    /** The light that really leaves the wall (after the gamma curve). */
    private fun light(f: Frame): Float { var s = 0f; for (v in f.d) s += v * v; return s / f.d.size }
    private fun st(e: String) = ShowState(mode = Mode.DJ, djEffect = e, djPalette = "neon", brightness = 1f, noMusic = true, virtualBpm = 120f)

    @Test fun theLightNeitherDipsNorJumps() {
        val pairs = listOf("music_wave" to "liquid_gold", "liquid_gold" to "gravity_rings", "color_wash" to "eq_sym", "spiral" to "stage_beams", "tunnel" to "aurora_curtains", "checker" to "zipper", "interference" to "wormhole", "carp_lake" to "carp_sunrise", "carp_mist" to "carp_canopy")
        var worst = 9f; var sum = 0f
        for ((a, b) in pairs) {
            val both = ShowEngine(AppConfig()); val onlyA = ShowEngine(AppConfig()); val onlyB = ShowEngine(AppConfig())
            var dip = 9f; var jump = 0f; var own = 0f; var last: Frame? = null; var lo = 9f; var q = 0f; var n = 0; var ref = 0f
            repeat(60 * 14) { i ->
                val f = both.step(dt, AudioFeatures(), st(if (i < 480) a else b)).preview; val fa = onlyA.step(dt, AudioFeatures(), st(a)).preview; val fb = onlyB.step(dt, AudioFeatures(), st(b)).preview
                val p = last; if (p != null) { var m = 0f; for (k in f.d.indices) m += abs(f.d[k] - p.d[k]); m /= f.d.size; if (i in 240..470 || i > 720) own = max(own, m) else if (i in 480..720) jump = max(jump, m) }
                last = Frame(f.rows).also { it.copyFrom(f) }
                if (i in 480 until 660) { q += light(f); ref += min(light(fa), light(fb)); n++; if (n % 15 == 0) { dip = min(dip, q / max(1e-5f, ref)); q = 0f; ref = 0f } }        // quarter seconds, against the darker of the two
            }
            assertTrue("$a → $b: the light sags to $dip", dip > 0.8f); assertTrue("$a → $b: a jump of $jump against $own", jump < own * 1.35f + 0.01f)
            println("TR %-16s → %-16s lumina minima %.2f, salt %.3f fata de %.3f".format(a, b, dip, jump, own)); worst = min(worst, dip); sum += dip
        }
        println("TR media %.2f minim %.2f".format(sum / pairs.size, worst))
    }

    /** Five changes in a row, faster than the fades: nothing may stand still. */
    @Test fun quickChangesNeverFreeze() {
        val e = ShowEngine(AppConfig()); val l = listOf("tunnel", "spiral", "interference", "stage_beams", "music_wave", "gravity_rings"); var frozen = 0; var last: Frame? = null; var peak = 0f
        repeat(60 * 12) { i -> val f = e.step(dt, AudioFeatures(), st(l[((i - 360) / 40).coerceIn(0, 5)])).preview
            val p = last; if (p != null && i > 360) { var m = 0f; for (k in f.d.indices) m += abs(f.d[k] - p.d[k]); m /= f.d.size; if (m < 0.0006f) frozen++; peak = max(peak, m) }
            last = Frame(f.rows).also { it.copyFrom(f) } }
        println("TR rapid: inghetate $frozen, salt maxim $peak"); assertTrue("frozen for $frozen frames", frozen == 0); assertTrue(peak < 0.12f)
    }

    /** A slider in Settings or a saved favourite must not restart the picture. */
    @Test fun aSettingDoesNotRestartThePicture() {
        val c = AppConfig(); val e = ShowEngine(c); var last: Frame? = null; var m = 0f
        repeat(420) { i -> if (i == 400) e.applyConfig(c.copy(safety = c.safety.copy(maxHeadDimmer = 0.7f))); val f = e.step(dt, AudioFeatures(), st("liquid_gold")).preview
            val p = last; if (i == 400) { for (k in f.d.indices) m += abs(f.d[k] - p!!.d[k]); m /= f.d.size }; last = Frame(f.rows).also { it.copyFrom(f) } }
        println("TR setare: salt $m"); assertTrue("the picture jumped by $m", m < 0.02f)
    }

    /** From Relax to Party, to Lounge, to DJ and back: the wall glides from one to the other. */
    @Test fun changingTheModeIsNotACut() {
        val e = ShowEngine(AppConfig()); val base = ShowState(brightness = 1f, noMusic = true, virtualBpm = 100f, djEffect = "liquid_gold")
        val order = listOf(base.copy(mode = Mode.CHALET), base.copy(mode = Mode.LOUNGE, loungeScene = "aurora"), base.copy(mode = Mode.PARTY, partyStyle = "cocktail"), base.copy(mode = Mode.DJ), base.copy(mode = Mode.PARTY, partyStyle = "deep_relax"), base.copy(mode = Mode.CHALET))
        for ((n, st) in order.withIndex()) { var last: Frame? = null; var first = 0f; var own = 0f
            repeat(60 * 9) { i -> val f = e.step(dt, AudioFeatures(), st).preview; val p = last
                if (p != null || n > 0 && keep != null) { val q = p ?: keep!!; var m = 0f; for (k in f.d.indices) m += abs(f.d[k] - q.d[k]); m /= f.d.size; if (i < 60) first = max(first, m) else own = max(own, m) }
                last = Frame(f.rows).also { it.copyFrom(f) } }
            keep = last; println("TR mod $n ${st.mode} ${st.partyStyle}: prima secunda $first, apoi $own")
            if (n > 0) assertTrue("${st.mode} ${st.partyStyle}: a cut of $first", first < 0.03f) }
    }
    private var keep: Frame? = null

    /** Dim light: the whole wall together shows the level in between, black stays black, and a still picture stays still. */
    @Test fun dimLightHasNoSteps() {
        val bare = AppConfig().let { it.copy(safety = it.safety.copy(coverLight = 0f, coverBlue = 0f)) }; val m = Mapper(bare); val old = Mapper(bare.copy(safety = bare.safety.copy(fineLight = false))); val f = Frame(m.rows); var off = 0f; var offOld = 0f; var n = 0; var lastSum = -1L; var back = 0
        fun sum(u: Array<ByteArray>): Long { var s = 0L; for (a in u) for (b in a) s += b.toInt() and 0xFF; return s }
        val px = m.segments.sumOf { it.pixels } * 3f
        for (step in 0..240) { val v = 0.05f + step / 240f * 0.15f; f.d.fill(v); val ideal = (v * AppConfig().safety.maxLedBrightness).let { it * it } * 255f
            val a = sum(m.map(f, 1f)); val b = sum(old.map(f, 1f)); if (ideal > 0.3f) { off = max(off, abs(a / px - ideal) / ideal); offOld = max(offOld, abs(b / px - ideal) / ideal) }; if (a < lastSum) back++; lastSum = a; n++ }
        println("TR lumina mica: abatere maxima ${(off * 100).toInt()}% (inainte ${(offOld * 100).toInt()}%)")
        assertTrue("off by $off", off < 0.06f); assertTrue(offOld > 0.3f); assertTrue("a rising light never falls", back == 0)
        f.d.fill(0f); assertTrue(m.map(f, 1f).all { u -> u.all { it.toInt() == 0 } }); f.d.fill(0.5f); assertTrue(m.map(f, 0f).all { u -> u.all { it.toInt() == 0 } })
        f.d.fill(0.12f); assertTrue(m.map(f, 1f).contentDeepEquals(m.map(f, 1f)))
    }

    /** The director knows more than its favourites: in an evening nearly every picture has its turn, in every family of colours. */
    @Test fun anEveningShowsNearlyEverything() {
        val e = ShowEngine(AppConfig()); val seen = HashSet<String>(); val pal = HashSet<String>(); val st = ShowState(mode = Mode.PARTY, partyStyle = "ai", noMusic = true, virtualBpm = 122f)
        repeat(15 * 60 * 75) { val f = e.step(1f / 15f, AudioFeatures(), st); seen += f.effectId; pal += f.paletteId }
        println("TR seara: ${seen.size} din ${Traits.AUTO.size} efecte, ${pal.size} palete $pal"); assertTrue("only ${seen.size}", seen.size > Traits.AUTO.size * 0.8f); assertTrue("palettes $pal", pal.size >= 11)
    }

    /** What the recording from the chalet showed: a party must not play on a nearly black wall, nor change its figure every few seconds. */
    @Test fun aPartyIsBrightAndItsFiguresLast() {
        for (seed in listOf(17, 5, 99)) { val e = ShowEngine(AppConfig(), seed); val st = ShowState(mode = Mode.PARTY, partyStyle = "ai", brightness = 1f); val dt = 1f / 30f; val by = HashMap<SongPart, ArrayList<Float>>(); var ch = Choreo.NONE; var since = 0f; var brief = 0; var n = 0; var worst = 0f; var last = 0f
            var beat = 0f; var drops = 0
            repeat(30 * 150) { i -> beat += dt * 2f; val b = beat.toInt(); val at = b % 96; val quiet = at in 64..95; if (b >= 96 && at == 0 && drops < b / 96) drops++          // 32 s full, 16 s without bass, drop
                val ph = beat - b; val hit = kotlin.math.exp(-ph * 5f); val en = if (quiet) 0.42f else 0.64f
                val a = AudioFeatures(t = i * dt, level = en + 0.2f * hit, bass = if (quiet) 0.15f else 0.4f + 0.5f * hit, sub = if (quiet) 0f else hit, mid = 0.45f, high = 0.4f, bands = FloatArray(32) { if (quiet && it < 8) 0.15f else 0.45f + 0.3f * hit }, onset = hit, bpm = 120f, bpmConfidence = 0.9f,
                    beatPhase = ph, beatCount = b, kickCount = if (quiet) b / 96 * 64 + 64 else b / 96 * 64 + at, dropCount = drops, energy = en, energyLong = 0.55f, buildup = if (quiet) (at - 63) / 32f else 0f, breakdown = quiet, silent = false, loudDb = if (quiet) -19f else -15f, fullDb = if (quiet) -30f else -19f)
                val f = e.step(dt, a, st); val lum = f.preview.d.average().toFloat(); if (i > 600) { by.getOrPut(f.moment.part) { ArrayList() } += lum; worst = max(worst, lum - last) }; last = lum
                since += dt; if (f.choreo != ch) { if (i > 600 && since < 7f) brief++; ch = f.choreo; since = 0f; n++ } }
            println("TR petrecere $seed: " + by.entries.joinToString { "${it.key} %.2f".format(it.value.average()) } + ", figuri $n (scurte $brief), salt %.2f".format(worst))
            val drop = by[SongPart.DROP]!!.average(); val build = by[SongPart.BUILD]!!.average()
            assertTrue("drop $drop", drop > 0.2); assertTrue("build $build", build > 0.1); assertTrue("the drop rises above the build", drop > build * 1.2); assertTrue("$brief short figures of $n", brief <= n / 4); assertTrue("jump $worst", worst < 0.3f) }
    }
}
