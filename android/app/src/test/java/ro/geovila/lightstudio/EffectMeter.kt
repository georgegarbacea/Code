package ro.geovila.lightstudio

import ro.geovila.lightstudio.core.*
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Looks at one effect of the app the way the eye does and says in numbers what it does on the wall: how bright, how full,
 * which way it moves, how it answers a beat.  The catalog of Super Sync 2.0 is made of these numbers and not of the names.
 */
object EffectMeter {
    private const val DT = 1f / 30f
    class Reading(val id: String, val lum: Float, val calm: Float, val swing: Float, val lit: Float, val up: Float, val out: Float, val side: Float, val spin: Float, val speed: Float, val change: Float,
                  val symmetry: Float, val detail: Float, val beat: Float, val flashes: Int, val hues: Int, val sat: Float, val costUs: Float, val obeys: Float, val cells: FloatArray) {
        /** One line of the catalog: numbers in hundredths, the twelve cells (3 distances x 4 heights) in hex. */
        fun row() = "$id " + listOf(lum, calm, swing, lit, up, out, side, spin, speed, change, symmetry, detail, beat).joinToString(" ") { Math.round(it * 100).toString() } +
            " $flashes $hues ${Math.round(sat * 100)} ${Math.round(costUs)} ${Math.round(obeys * 100)} " + cells.joinToString("") { "%02x".format(Math.round(it.coerceIn(0f, 1f) * 255)) }
    }

    private fun song(t: Float, bpm: Float, loud: Boolean): AudioFeatures {
        val bt = t * bpm / 60f; val b = bt.toInt(); val ph = bt - b; val hit = exp(-ph * 5f); val e = if (loud) 0.7f else 0.22f
        return AudioFeatures(t = t, level = if (loud) 0.6f + 0.25f * hit else 0.25f, bass = if (loud) 0.4f + 0.5f * hit else 0.12f, sub = if (loud) hit else 0.05f, mid = if (loud) 0.5f else 0.3f, high = if (loud) 0.45f else 0.15f,
            bands = FloatArray(NUM_BANDS) { i -> val own = 0.5f + 0.5f * kotlin.math.sin(bt * (0.7f + 0.13f * i) + i); (if (loud) 0.35f + 0.3f * own + (if (i < 8) 0.35f * hit else 0.1f * hit) else 0.12f + 0.14f * own).coerceIn(0f, 1f) },
            peaks = FloatArray(NUM_BANDS) { 0.7f }, waveform = FloatArray(64) { kotlin.math.sin(it * 0.4f + t * 9f) * (if (loud) 0.6f else 0.2f) }, onset = if (loud) hit else 0f, bpm = bpm, bpmConfidence = 0.9f, beatPhase = ph, beatCount = b, kickCount = if (loud) b else 0,
            energy = e, energyLong = e, silent = false, snareCount = b / 2, hatCount = (bt * 2).toInt(), note = b / 2 % 12, noteHeight = (b / 2 % 6) / 6f, noteSure = 0.7f)
    }

    fun read(info: EffectInfo, rows: Int = 28): Reading {
        val g = Geometry(rows); val fx = info.make(g); val ctx = Ctx(g); ctx.pal = Palette.byId(info.palette); ctx.strobeOk = false
        val n = NUM_PROFILES * rows; var old = FloatArray(n); val sum = FloatArray(n); val means = ArrayList<Float>(); val hits = ArrayList<Float>(); val hue = FloatArray(13)
        var calm = 0f; var calmN = 0; var lit = 0f; var asym = 0f; var both = 0f; var det = 0f; var chg = 0f; var up = 0.0; var out = 0.0; var side = 0.0; var spin = 0.0; var spd = 0.0; var fl = 0; var satS = 0f; var satW = 0f; var cost = 0L; var frames = 0
        val flashes = ArrayList<Float>(); var rising = false; var lo = 1f; var hi = 0f; var lastBeat = 0; val px = FloatArray(3)
        for (i in 0 until 36 * 30) { val t = i * DT; val loud = i < 26 * 30; val a = song(t, 124f, loud)
            ctx.dt = DT; ctx.a = a; ctx.beat = a.beatCount != lastBeat; ctx.kick = ctx.beat && loud; ctx.drop = i == 60; lastBeat = a.beatCount
            val t0 = System.nanoTime(); val f = fx.frame(ctx); if (i > 200) { cost += System.nanoTime() - t0; frames++ }
            val now = FloatArray(n); var m = 0f
            for (c in 0 until NUM_PROFILES) for (r in 0 until rows) { val o = f.idx(c, r); for (ch in 0..2) px[ch] = f.d[o + ch].coerceIn(0f, 1f); val l = max(px[0], max(px[1], px[2])); now[c * rows + r] = l; m += l
                if (loud && t > 3f && l > 0.1f) { val s = satOf(px); satS += s * l; satW += l; hue[if (s < 0.25f) 12 else (hueOf(px) * 12f).toInt() % 12] += l } }
            m /= n
            if (!loud) { if (t > 29f) { calm += m; calmN++ }; old = now; continue }
            if (t > 3f) {
                means += m; hits += exp(-a.beatPhase * 5f)
                if (rising) { hi = max(hi, m); if (m < hi - 0.1f) { rising = false; lo = m } } else { lo = minOf(lo, m); if (m > lo + 0.1f) { rising = true; hi = m; flashes += t } }
                // the way the light moves: least squares of the brightness gradients, for each half of the wall
                val v = FloatArray(4)          // up, out for the left half, then for the right one
                for (s in 0..1) { var yy = 1e-4; var dd = 1e-4; var yd = 0.0; var yt = 0.0; var dt0 = 0.0
                    for (k in 0..5) { val c = if (s == 0) 5 - k else 6 + k; val ca = if (k == 0) c else if (s == 0) c + 1 else c - 1; val cb = if (k == 5) c else if (s == 0) c - 1 else c + 1
                        for (r in 1 until rows - 1) { val iy = (now[c * rows + r + 1] - now[c * rows + r - 1]) * 0.5 * rows; val id = (now[cb * rows + r] - now[ca * rows + r]) * (if (k in 1..4) 0.5 else 1.0) * 5; val it = (now[c * rows + r] - old[c * rows + r]) / DT
                            yy += iy * iy; dd += id * id; yd += iy * id; yt += iy * it; dt0 += id * it } }
                    val q = yy * dd - yd * yd + 1e-6 * yy * dd + 1e-6; v[s * 2] = (-(dd * yt - yd * dt0) / q).toFloat().coerceIn(-6f, 6f); v[s * 2 + 1] = (-(yy * dt0 - yd * yt) / q).toFloat().coerceIn(-6f, 6f) }
                up += (v[0] + v[2]) / 2; spin += (v[2] - v[0]) / 2; out += (v[1] + v[3]) / 2; side += (v[3] - v[1]) / 2; spd += (abs(v[0]) + abs(v[2]) + abs(v[1]) + abs(v[3])) / 4
                for (c in 0 until NUM_PROFILES) for (r in 0 until rows) { val l = now[c * rows + r]; sum[c * rows + r] += l; if (l > 0.12f) lit++; chg += abs(l - old[c * rows + r])
                    if (r > 0) det += abs(l - now[c * rows + r - 1]); if (c % 6 > 0) det += 0.5f * abs(l - now[(c - 1) * rows + r])
                    if (c < 6) { val q = now[g.mirror[c] * rows + r]; asym += abs(l - q); both += l + q } }
            }
            old = now
        }
        val k = means.size.toFloat(); val lum = means.average().toFloat(); val sd = sqrt(means.map { (it - lum) * (it - lum) }.average()).toFloat(); val mh = hits.average().toFloat()
        // the answer to the beat may come a little later: the best of the first five frames
        var beat = 0f; for (lag in 0..5) { var q = 0f; var hv = 0f; for (i in lag until means.size) { q += (means[i] - lum) * (hits[i - lag] - mh); hv += (hits[i - lag] - mh) * (hits[i - lag] - mh) }; beat = max(beat, q / (sqrt(hv * k) * sd + 1e-6f)) }
        val cells = FloatArray(12); for (c in 0 until NUM_PROFILES) for (r in 0 until rows) cells[g.inner[c] / 2 * 4 + r * 4 / rows] += sum[c * rows + r] / k / (rows / 4f * 4f)
        val top = cells.max().coerceAtLeast(1e-3f); val hs = hue.sum().coerceAtLeast(1e-6f); var hues = 0; for (b in 0..11) if (hue[b] / hs > 0.07f) hues++; if (hues == 0) hues = 1
        fl = flashes.indices.maxOfOrNull { a -> flashes.count { it >= flashes[a] && it < flashes[a] + 0.999f } } ?: 0
        val s = lum.coerceAtLeast(0.01f) * k * n
        return Reading(info.id, lum, calm / calmN, sd, lit / k / n, (up / k).toFloat(), (out / k).toFloat(), (side / k).toFloat(), (spin / k).toFloat(), (spd / k).toFloat(), chg / DT / s, 1f - asym / both.coerceAtLeast(1e-3f), det / s, beat, fl, hues, satS / satW.coerceAtLeast(1e-3f), cost / 1000f / frames, obeys(info, rows), FloatArray(12) { cells[it] / top })
    }

    /** How much of its light takes the colours of the palette: painted in blue only, what is not blue (nor white) is its own. */
    private fun obeys(info: EffectInfo, rows: Int): Float {
        val g = Geometry(rows); val fx = info.make(g); val ctx = Ctx(g); ctx.pal = Palette("probe", "", intArrayOf(0x0020ff, 0x0048ff, 0x0020ff), true); var ok = 0f; var all = 0f; val px = FloatArray(3); var last = 0
        for (i in 0 until 12 * 30) { val a = song(i * DT, 124f, true); ctx.dt = DT; ctx.a = a; ctx.beat = a.beatCount != last; ctx.kick = ctx.beat; last = a.beatCount; val f = fx.frame(ctx)
            if (i > 60) for (o in 0 until f.d.size step 3) { for (ch in 0..2) px[ch] = f.d[o + ch].coerceIn(0f, 1f); val l = max(px[0], max(px[1], px[2])); if (l > 0.1f) { all += l; if (px[2] >= l - 1e-3f && px[0] < 0.75f * l || satOf(px) < 0.2f && i % 3 == 0) ok += l } } }
        return if (all < 1e-3f) 1f else ok / all
    }
}
