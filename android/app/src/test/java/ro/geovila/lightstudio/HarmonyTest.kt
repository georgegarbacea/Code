package ro.geovila.lightstudio

import org.junit.Assert.*
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** Wall and heads follow the music in everything – light, movement, colour – and do not repeat themselves. */
class HarmonyTest {
    private val dt = 1f / 60f
    private val wheel = intArrayOf(0xFFFFFF, 0xFF0000, 0xFF8800, 0xFFEE00, 0x00FF44, 0x00AAFF, 0x5500FF, 0xFF00AA)
    private fun named() = installedConfig().let { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { p -> if (p.id != SOLORAY_ID) p else p.copy(colors = p.colors.mapIndexed { i, s -> s.copy(rgb = wheel[i % 8]) }) }) }
    private fun sound(t: Float, bpm: Float, loud: Float): AudioFeatures {
        val bt = t * bpm / 60f; val b = bt.toInt(); val ph = bt - b; val hit = exp(-ph * 5f)
        return AudioFeatures(t = t, level = loud, bass = loud * (0.4f + 0.5f * hit), sub = loud * hit, mid = 0.5f * loud, high = 0.4f * loud, bands = FloatArray(NUM_BANDS) { loud * (0.3f + 0.6f * abs(kotlin.math.sin(it * 0.7f + bt * 0.4f))) }, onset = hit, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = b,
            energy = loud, energyLong = loud, silent = false, snareCount = (b + 1) / 2, hatCount = (bt * 2).toInt(), note = intArrayOf(0, 4, 7, 9, 2, 5, 11, 7)[b / 2 % 8], noteHeight = (b / 2 % 8) / 8f, noteSure = 0.7f)
    }
    private class Seen { var wall = 0f; var beam = 0f; var way = 0f; var warm = 0f; var lit = 0f; var colours = 0; var top = 0f; var which = "" }
    private fun watch(st: ShowState, bpm: Float, loud: Float): Seen {
        val c = named(); val e = ShowEngine(c); val s = Seen(); var n = 0; var px = 0f; var py = 0f; val p = c.profile(c.fixtures[0].profileId)!!; val old = FloatArray(3); var since = 0f; var peak = 0f
        repeat(60 * 45) { i -> val t = i * dt; val f = e.step(dt, sound(t, bpm, loud), st); val h = f.heads[0]; val (pan, tilt) = FixtureDmx.angles(c.fixtures[0], p, h.px, h.py)
            if (t > 12f) { n++; val d = f.preview.d; val w = d.average().toFloat(); s.wall += w; s.beam += h.dimmer; s.way += hypot(pan - px, tilt - py); peak = maxOf(peak, w)
                val mean = FloatArray(3); for (k in d.indices) mean[k % 3] += d[k]; val m = mean.max().coerceAtLeast(1e-4f); s.warm += mean[0]; s.lit += mean[0] + mean[2]
                since += dt; if (w > 0.01f && since > 0.25f) { if ((0..2).sumOf { abs(mean[it] / m - old[it]).toDouble() } > 0.6) { s.colours++; s.which += "${t.toInt()} ${f.effectId} ${f.paletteId}; " }; for (k in 0..2) old[k] = mean[k] / m; since = 0f } }
            px = pan; py = tilt }
        val sec = n * dt; s.wall /= n; s.beam /= n; s.way /= sec; s.warm /= s.lit; s.top = peak; return s
    }

    @Test fun quietMusicIsQuietInEverything() {
        val shows = listOf(Duos.SYNC, "stage", "bass", "ai", "club", "auto").map { id -> id to (Duos.byId(id)?.apply(ShowState()) ?: ShowState(mode = Mode.PARTY, partyStyle = id)) }
        val musics = listOf(76f to 0.16f, 104f to 0.45f, 128f to 0.9f)
        val jobs = shows.flatMap { (id, st) -> musics.map { m -> Triple(id, st, m) } }
        val seen = jobs.parallelStream().map { (_, st, m) -> watch(st, m.first, m.second) }.toList()
        val wrong = ArrayList<String>()
        shows.forEachIndexed { k, (id, _) -> val (q, m, l) = seen.subList(k * 3, k * 3 + 3)
            println("SYNC harmony $id: wall ${q.wall.f} ${m.wall.f} ${l.wall.f}, beam ${q.beam.f} ${m.beam.f} ${l.beam.f}, movement ${q.way.toInt()} ${m.way.toInt()} ${l.way.toInt()} deg/s, warm ${q.warm.f} ${m.warm.f} ${l.warm.f}, colours ${q.colours} ${m.colours} ${l.colours}")
            if (q.colours > 12) println("SYNC harmony $id quiet: ${q.which.take(500)}")
            if (!(q.wall < 0.55f * l.wall && q.beam < 0.6f * l.beam && m.wall < 1.15f * l.wall && q.way < 0.5f * l.way && m.way < 1.1f * l.way)) wrong += id
            if (id == Duos.SYNC && !(q.warm < l.warm - 0.2f && q.colours < 0.6f * l.colours && m.wall in 1.5f * q.wall..0.85f * l.wall && m.beam in 1.5f * q.beam..0.85f * l.beam && m.way in 1.3f * q.way..1.05f * l.way)) wrong += "$id steps" }
        assertTrue("$wrong", wrong.isEmpty())
    }
    private val Float.f get() = "%.2f".format(this)

    @Test fun superSyncDoesNotRepeatItself() {
        val g = Geometry(28); val s = SyncShow(g); val keys = ArrayList<String>(); val at = ArrayList<Float>(); var seen = -1; val blows = ArrayList<Blow>(); val textures = ArrayList<String>()
        repeat(60 * 240) { i -> val t = i * dt; val a = sound(t, 128f, if (t % 60f < 30f) 0.9f else 0.5f); val before = sound(t - dt, 128f, 0.9f); val beat = i > 0 && a.beatCount != before.beatCount
            s.step(dt, true, a, MusicMoment(if (t % 60f < 30f) SongPart.CHORUS else SongPart.VERSE, 0, 0.8f), beat, beat, false, Palette.byId("rainbow"))
            if (s.changes != seen) { seen = s.changes; if (i > 0) at += a.pulse; keys += s.scene.key; blows += s.scene.blow; if (s.scene.body == SyncScene.TEXTURE) textures += s.scene.texture } }
        println("SYNC pictures in 4 minutes: ${keys.size}, different ${keys.toSet().size}, ways of striking ${blows.toSet().size}, effects behind ${textures.toSet().size} of ${textures.size}; $blows")
        assertTrue(keys.size > 40); assertEquals("none comes twice", keys.size, keys.toSet().size); assertTrue(blows.toSet().size == Blow.entries.size); assertTrue(blows.zipWithNext().none { (x, y) -> x == y })
        assertEquals("every effect once before one comes back", minOf(textures.size, SyncScenes.TEXTURES.size), textures.take(SyncScenes.TEXTURES.size).toSet().size)
        assertTrue("on the bar", at.all { it % 8f < 0.05f })
        for (id in SyncScenes.TEXTURES) { assertTrue(id, Effects.ALL.any { it.id == id }); assertTrue(id, Effects.info(id).category !in Effects.QUIET); assertFalse(id, Effects.info(id).strobe) }
    }

    /** On the wall each picture is really another one, and the heads begin their part of it on the same beat. */
    @Test fun thePicturesAreDifferentAndBothSidesChangeTogether() {
        val e = ShowEngine(named()); val st = Duos.byId(Duos.SYNC)!!.apply(ShowState()); val means = ArrayList<FloatArray>(); var sum: FloatArray? = null; var n = 0; var block = -1
        repeat(60 * 90) { i -> val t = i * dt; val a = sound(t, 128f, 0.9f); val f = e.step(dt, a, st); val b = a.beatCount / 8; if (b != block) { sum?.let { v -> val top = v.max(); means += FloatArray(v.size) { v[it] / top } }; sum = null; block = b; n = 0 }
            val d = f.preview.d; val v = sum ?: FloatArray(d.size / 3).also { sum = it }; if (a.beatPhase < 0.3f) { n++; for (k in v.indices) v[k] += maxOf(d[k * 3], d[k * 3 + 1], d[k * 3 + 2]) } }
        val ways = means.drop(2).zipWithNext { x, y -> x.indices.sumOf { abs(x[it] - y[it]).toDouble() }.toFloat() / x.size }
        println("SYNC one picture to the next differs by ${ways.average().toFloat().f} (least ${ways.min().f}), ${means.size} pictures")
        assertTrue("${ways.average()}", ways.average() > 0.12)
    }
}
