package ro.geovila.lightstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A long evening must not tire the eyes.  While the rhythm is slow or middling the pattern in the beam turns and the heads only
 * glide; where it beats strongly they go round in small figures without haste, and a drop opens them.
 */
class FineHeadsTest {
    /** One head in the living room, picture by picture: where its beam points, what it wears and what goes out on the channel of the prism. */
    private class Film(n: Int) {
        val x = FloatArray(n); val y = FloatArray(n); val z = FloatArray(n); val light = FloatArray(n); val gobo = IntArray(n); val prism = IntArray(n); val dmx = IntArray(n); val ceiling = BooleanArray(n); val drops = ArrayList<Int>()
        private fun angle(a: Int, b: Int) = Math.toDegrees(acos((x[a] * x[b] + y[a] * y[b] + z[a] * z[b]).coerceIn(-1f, 1f).toDouble())).toFloat()
        fun each(from: Double, to: Double) = (from * 60).toInt().coerceAtLeast(12) until (to * 60).toInt().coerceAtMost(x.size - 12)
        /** Degrees a second, on the average and in all but the quickest twentieth of the time. */
        fun speed(from: Double, to: Double): Pair<Float, Float> { val l = each(from, to).map { angle(it - 3, it + 3) * 10f }.sorted(); return l.average().toFloat() to l[l.size * 95 / 100] }
        /** How far apart two places are that it lights within four seconds: the middle of all such whiles. */
        fun room(from: Double, to: Double): Float { val l = (each(from, to - 4)).step(60).map { i -> var m = 0f; for (a in i..i + 240 step 12) for (b in i..a step 12) m = max(m, angle(a, b)); m }.sorted(); return l[l.size / 2] }
        /** How often in a minute it goes back the way it came, and quickly: that is what jerks. */
        fun jerks(from: Double, to: Double): Float { var n = 0; var on = false; val r = each(from, to)
            for (i in r) { val a = floatArrayOf(x[i - 5] - x[i - 7], y[i - 5] - y[i - 7], z[i - 5] - z[i - 7]); val b = floatArrayOf(x[i + 7] - x[i + 5], y[i + 7] - y[i + 5], z[i + 7] - z[i + 5]); val p = sqrt(a.sumOf { (it * it).toDouble() }); val q = sqrt(b.sumOf { (it * it).toDouble() }); val dot = (0..2).sumOf { (a[it] * b[it]).toDouble() }
                val hard = min(p, q) * 30 * 57.3 > 25 && dot < -0.5 * p * q; if (hard && !on) n++; on = hard }
            return n * 3600f / r.count() }
        fun share(from: Double, to: Double, what: (Int) -> Boolean): Float { val r = each(from, to).filter { light[it] > 0.02f }; return r.count(what).toFloat() / max(1, r.size) }
        /** What the channel of the prism says while it turns, on the average. */
        fun turning(from: Double, to: Double): Float = each(from, to).filter { dmx[it] >= 128 }.map { dmx[it] }.let { if (it.isEmpty()) 0f else it.average().toFloat() }
        /** How often the wheels turn, and how much more light there is around it than when it goes down for half a second before and comes back after it. */
        fun edge(from: Double, to: Double): Pair<Int, Float> { var n = 0; var m = 0f; for (i in each(from + 1, to - 1)) if (gobo[i] != gobo[i - 1] || prism[i] != prism[i - 1]) { n++; for (k in 0..24) m = max(m, max(light[i - k] - k / 30f, light[i + k] - k / 30f)) }; return n to m }
    }
    private fun film(s: LabSong, much: Int, seed: Int, cfg: AppConfig = ReplayLab.mapped(), white: Boolean = true): Film {
        val e = ShowEngine(cfg, seed); val an = AudioAnalyzer(44100, 512).also { it.ambientDb = -60f }; val st = ReplayLab.state(Sync2Settings(headsMove = much, whiteDrop = white)); val buf = FloatArray(735); val n = (s.seconds * 60).toInt() - 1; val r = Film(n); var was = 0
        val fx = cfg.fixtures[0]; val p = cfg.profile(fx.profileId)!!; val back = fx.room.firstOrNull { it.place == "BACK" }
        for (k in 0 until n) { for (i in buf.indices) buf[i] = s.at((k * 735L + i) / 44100.0); val f = e.step(ReplayLab.DT, an.process(buf), st); val h = f.heads[0]; val (pan, tilt) = FixtureDmx.angles(fx, p, h.px, h.py); val a = Math.toRadians(pan.toDouble()); val l = Math.toRadians((tilt - fx.tiltCenterDeg).toDouble())
            r.x[k] = (sin(l) * sin(a)).toFloat(); r.y[k] = (sin(l) * cos(a)).toFloat(); r.z[k] = cos(l).toFloat(); r.light[k] = h.dimmer; r.gobo[k] = h.gobo; r.prism[k] = h.prism; r.dmx[k] = f.dmx[fx.address - 1 + p.prism - 1].toInt() and 255
            r.ceiling[k] = back == null || abs(tilt - fx.tiltCenterDeg) < 13f || (tilt > fx.tiltCenterDeg) != (back.tilt > fx.tiltCenterDeg); if (e.stage2.drops != was) { was = e.stage2.drops; r.drops += k } }
        return r }
    private fun full(beats: Int, drop: Boolean = false) = LabPart("full", beats, kick = 0.9f, snare = 0.25f, hats = 0.12f, bass = 0.3f, pad = 0.09f, tune = 0.15f, drop = drop)
    /** 0–23 s soft, –53 s a drum on every other beat, –130 s everything, –145 s it rises, –190 s the drop and what comes after it. */
    private fun evening() = LabSong("long evening", 126.0, listOf(LabPart("soft", 48, pad = 0.08f, tune = 0.14f), LabPart("middling", 64, kick = 0.4f, bass = 0.08f, pad = 0.09f, tune = 0.15f, pattern = floatArrayOf(0f, 2f), gain = 0.4f), full(160), LabPart("rise", 32, pad = 0.08f, riser = 0.5f), full(96, true)))

    @Test fun thePatternTurnsAndTheHeadsGlide() {
        val films = listOf(0, 35, 100).flatMap { m -> (1..4).map { m to it } }.parallelStream().map { (m, seed) -> m to film(evening(), m, seed) }.toList().groupBy({ it.first }, { it.second })
        fun List<Film>.avg(v: (Film) -> Float) = map(v).average().toFloat()
        val soft = 8.0 to 22.5; val middling = 28.0 to 53.0; val strong = 62.0 to 129.0
        class Sum(val slow: Float, val mid: Float, val midQuick: Float, val mean: Float, val quick: Float, val room: Float, val jerks: Float)
        val r = films.mapValues { f -> val x = f.value; Sum(x.avg { it.speed(soft.first, soft.second).first }, x.avg { it.speed(middling.first, middling.second).first }, x.avg { it.speed(middling.first, middling.second).second },
            x.avg { it.speed(strong.first, strong.second).first }, x.avg { it.speed(strong.first, strong.second).second }, x.avg { it.room(strong.first, strong.second) }, x.avg { it.jerks(strong.first, strong.second) }) }
        for ((m, x) in r) println("SYNC heads at $m: soft %.1f°/s, middling %.1f°/s (95%% under %.0f), strong %.0f°/s (95%% under %.0f), %.0f° wide in four seconds, jerks %.0f a minute".format(java.util.Locale.US, x.slow, x.mid, x.midQuick, x.mean, x.quick, x.room, x.jerks))
        val none = r[0]!!; val fine = r[35]!!; val all = r[100]!!; val seen = films[35]!!
        val wear = listOf(soft, middling, strong).map { (a, b) -> listOf(seen.avg { it.share(a, b) { i -> it.gobo[i] > 0 } }, seen.avg { it.share(a, b) { i -> it.prism[i] == 2 } }, seen.avg { it.turning(a, b) }, seen.avg { it.share(a, b) { i -> it.ceiling[i] } }) }; println("SYNC beams (pattern, turning prism, its channel, ceiling) soft, middling, strong: $wear")
        val edge = seen.map { it.edge(8.0, 53.0) }; println("SYNC pictures change softly: $edge")
        val drop = seen.map { f -> val at = f.drops.lastOrNull { it > 130 * 60 }?.let { it / 60.0 } ?: 144.8; Triple(f.speed(at + 0.5, at + 3.0).first, f.speed(at + 4.2, at + 8.0).first, f.speed(at + 14.0, at + 40.0).first) to (f.room(at + 3.8, at + 8.5) to f.room(at + 14.0, at + 40.0)) }; println("SYNC heads at a drop (white and still, then wide, then as before; how wide): $drop")
        assertEquals("as the app comes", 35, Sync2Settings().headsMove)
        assertTrue("they glide and do not stand: ${fine.slow} ${fine.mid}", fine.slow in 2f..8f && fine.mid in 3f..11f && fine.midQuick < 20f); assertTrue("the stronger the rhythm the more they move: ${fine.slow} ${fine.mid} ${fine.mean}", fine.mean > 1.5f * fine.mid)
        for (w in wear.take(2)) { assertTrue("always a pattern, seen through a prism that turns: $w", w[0] > 0.9f && w[1] > 0.9f && w[2] in 131f..200f); assertTrue("on the ceiling, and now and then on the wall: $w", w[3] > 0.45f) }
        assertTrue("and it turns faster with more rhythm: $wear", wear[1][2] > wear[0][2] + 3f); assertTrue("one picture melts into the next: $edge", edge.all { it.first in 1..5 && it.second < 0.08f })
        assertTrue("at most half of the way, and calmly: ${fine.mean} ${fine.quick} of ${all.mean} ${all.quick}", fine.mean < 0.5f * all.mean && fine.quick < 0.5f * all.quick && fine.jerks <= 6f)
        assertTrue("a drop opens them: $drop", drop.all { it.first.first < 3f } && drop.map { it.second.first }.average() > 1.25 * drop.map { it.second.second }.average()); assertTrue("the slider does what it says: ${none.mean} ${fine.mean} ${all.mean}", none.mean < 0.75f * fine.mean && none.mid < fine.mid && all.mid > fine.mid)
    }

    /** Without white, as the app comes since 5.4, a drop makes the figures wider, but nobody has to look after a beam that races. */
    @Test fun aDropWithoutWhiteIsWideAndCalm() {
        val got = (1..4).toList().parallelStream().map { film(evening(), 35, it, white = false) }.toList().map { f -> val at = f.drops.lastOrNull { it > 130 * 60 }?.let { it / 60.0 } ?: 144.8; Triple(f.speed(at, at + 3.0).first, f.room(at, at + 8.0), f.room(at + 14.0, at + 40.0)) }
        println("SYNC heads at a drop without white (speed, how wide, as before): $got")
        assertTrue("$got", got.all { it.first < 45f } && got.map { it.second }.average() > 1.1 * got.map { it.third }.average())
    }

    /** The turning prism: as fast as the show asks for, inside the range of the table, and only in the slot that turns. */
    @Test fun thePrismTurnsAsFastAsItIsAsked() {
        val cfg = ReplayLab.named(); val fx = cfg.fixtures[0].copy(address = 1); val p = cfg.profile(fx.profileId)!!; val still = 1; val turns = p.prisms.size - 1
        fun out(prism: Int, turn: Float, q: FixtureProfile = p): Int { val d = ByteArray(512); FixtureDmx.encode(fx, q, HeadState(dimmer = 0.5f, gobo = 3, prism = prism, turn = turn), d, strobeOk = false, master = 1f); return d[q.prism - 1].toInt() and 255 }
        assertEquals("nobody says how fast: as the slot does", p.prisms[turns].dmx, out(turns, -1f)); assertEquals(PRISM_SLOW, out(turns, 0f)); assertEquals(PRISM_FAST, out(turns, 1f)); assertEquals("never out of its range", PRISM_FAST, out(turns, 7f))
        var was = 0; for (i in 0..20) { val v = out(turns, i / 20f); assertTrue(v > was && v in 128..255); was = v }
        assertEquals("one that stands goes on standing", p.prisms[still].dmx, out(still, 0.8f)); assertEquals("and none is none", p.prisms[0].dmx, out(0, 0.8f)); assertEquals("a table that does not know the range", p.prisms[turns].dmx, out(turns, 0.8f, p.copy(prismSlow = 0, prismFast = 0)))
    }

    /** The phone at GeoVila has the table of the heads from an earlier version, with the names of the colours in it: it learns the range and keeps the rest; a table somebody made for another head stays as it is. */
    @Test fun anInstalledTableLearnsHowFastThePrismTurns() {
        val old = ReplayLab.named().let { c -> c.copy(fixtureProfiles = c.fixtureProfiles.map { if (it.id == SOLORAY_ID) it.copy(prismSlow = 0, prismFast = 0) else it }) }; val text = old.toJson().lines().filterNot { "prismSlow" in it || "prismFast" in it }.joinToString("\n").replace(Regex(",(\\s*[}\\]])"), "$1")
        val now = configFromJson(text); val p = now.profile(SOLORAY_ID)!!; assertEquals(PRISM_SLOW to PRISM_FAST, p.prismSlow to p.prismFast); assertEquals(old.profile(SOLORAY_ID)!!.copy(prismSlow = PRISM_SLOW, prismFast = PRISM_FAST), p); assertEquals("nothing more to do the next time", now, configFromJson(now.toJson()))
        val other = old.copy(fixtureProfiles = old.fixtureProfiles.map { if (it.id == SOLORAY_ID) it.copy(prism = 9) else it }); assertEquals(0, configFromJson(other.toJson()).profile(SOLORAY_ID)!!.prismFast)
    }
}
