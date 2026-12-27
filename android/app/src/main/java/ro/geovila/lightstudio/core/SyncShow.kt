package ro.geovila.lightstudio.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * "Super Sync": every sound has its light, the same on the wall and on the heads.
 *  - the bass drum: a blow that rises from the floor, and the beam and the ring of the heads in the same picture;
 *  - the snare or the clap: a short flash from the fireplace to the edges, and one head at a time;
 *  - the bass: how full the wall is and how much light the heads keep between the blows;
 *  - the tune: the colour of everything, and a bright line as high as the note;
 *  - the cymbals: sparks along the top of the wall;
 *  - how loud the music is: from nearly dark to full.
 *
 * How all this looks changes with the phrases of the music (see [SyncScenes]): another way of striking, other shapes for the
 * snare and the tune, other effects of the app behind them, a second colour – and other figures of the heads, on the same beat.
 *
 * Never more than three blows a second ([GAP_S]); what comes sooner is only a soft swell.
 */
class SyncShow(private val g: Geometry, seed: Int = 5) {
    /** 0..1: how much of this show is seen. */
    var k = 0f; private set
    /** The light of the left and of the right head, 0..1, and whether their rings are lit. */
    val head = FloatArray(2)
    val ring = BooleanArray(2)
    /** The place of the colour in the palette. */
    var place = 0f; private set
    /** How strong the music is now, 0..1. */
    var power = 0f; private set
    /** Full blows so far, for the tests. */
    var blows = 0; private set

    private val rng = java.util.Random(seed.toLong())
    private val scenes = SyncScenes(seed.toLong()); private val shapes = SyncShapes(g)
    /** The picture that is on, and the one that comes next: the heads get ready for it. */
    var scene = scenes.next(1); private set
    private var coming = scenes.next(1)
    /** Pictures so far; a cut comes at once, with a part of the song, and not at the end of a phrase. */
    var changes = 0; private set
    var cuts = 0; private set
    /** The effect behind the picture. */
    val texture: String get() = scene.texture
    /** What the heads do in these eight beats and in the next. */
    val figures = IntArray(2)
    private var eights = 0; private var beatN = 0; private var beats = 0f; private var asked = false; private var sinceCut = 9f; private var wasForce = -1; private var bands = FloatArray(0); private var breath = 1f; private var sinceHit = 9f
    private var kickEnv = 0f; private var kickAge = 9f; private var snareEnv = 0f; private var snareAge = 9f; private var kickSize = 1f
    private val headEnv = FloatArray(2); private var turn = 0
    private var bassS = 0f; private var white = 0f; private var climb = 0f; private var lowFor = 0f
    private var since = 9f; private var sinceBeat = 9f; private var sinceSnare = 9f; private var sinceColour = 9f
    private var steady = 0; private var kickedThisBeat = false                // the drum has been on the beat this many times
    private val backbeat = FloatArray(4)                                      // how sure a snare is on each beat of the bar
    private var snareSeen = -1; private var hatSeen = -1; private var note = -1; private var noteless = 0
    private var line = 0.5f; private var lineK = 0f
    private val spark = FloatArray(NUM_PROFILES * g.rows)
    private val cur = FloatArray(3); private val want = FloatArray(3); private var begun = false
    private val two = FloatArray(3); private val cur2 = FloatArray(3); private var wasDark = false

    /** The colour now, in full strength. */
    val rgb: Int get() = FixtureDmx.fullBright(rgbInt(want))
    /** What the beams wear: a filter wheel is a motor, so it follows the tune once in two beats at most, between the blows. */
    var beam = 0xFFFFFF; private set
    private var beamAge = 9f

    fun step(dt: Float, on: Boolean, a: AudioFeatures, m: MusicMoment, beat: Boolean, kick: Boolean, drop: Boolean, pal: Palette, dark: Boolean = false) {
        k += ((if (on) 1f else 0f) - k) * min(1f, dt * 5f); if (!on && k < 0.01f) { k = 0f; begun = false; return }
        if (!begun) tell()
        since += dt; sinceBeat += dt; sinceSnare += dt; sinceColour += dt; kickAge += dt; snareAge += dt
        val phase = a.beatPhase.coerceIn(0f, 1f); val bpm = if (a.bpm in 50f..200f) a.bpm else 120f; val spb = 60f / bpm

        // ---- how loud: quickly up, slowly down, so that a bar with a hole in it does not go dark
        val strong = m.part == SongPart.DROP || m.part == SongPart.CHORUS; val low = m.part == SongPart.BREAK || m.part == SongPart.INTRO
        val loud = if (a.silent) 0f else smoothstep(0.12f, 0.8f, 0.35f * a.level + 0.65f * a.energy).let { if (strong) max(it, 0.8f) else if (low) min(it, 0.55f) else it } * (0.7f + 0.3f * smoothstep(72f, 112f, bpm))          // a slow song is a quieter light
        power += (loud - power) * min(1f, dt * (if (loud > power) 4f else if (a.silent) 2.5f else 1.2f))
        val b = if (a.silent) 0f else a.bass; bassS += (b - bassS) * min(1f, dt * (if (b <= bassS) 7f else if (since in 0.12f..GAP_S) 4f else 22f))          // a bass note between two blows fills the wall softly, or it would look like one more flash
        val rising = !a.silent && m.part != SongPart.DROP && (m.part == SongPart.BUILD || a.buildup > 0.5f)
        climb += ((if (rising) max(m.tension, a.buildup).coerceIn(0f, 1f) else 0f) - climb) * min(1f, dt * (if (rising) 1.5f else 8f))

        // ---- the picture: a new one every eight beats in the strong parts, every sixteen in the others, and where the song changes
        val force = if (low) 0 else if (strong || !a.silent && power > 0.72f) 2 else 1
        beats = a.beatCount + phase; sinceCut += dt; bands = a.bands
        if (m.changed && !a.silent) asked = true
        if (dark && !wasDark || drop && sinceCut > 1.6f || asked && beat && sinceCut > 3f * spb) { asked = false; change(if (dark || drop) 2 else force, true) }          // for a drop that is known in the dark before it
        else if (beat && Math.floorMod(a.beatCount, 8) == 0 && sinceCut > 3f * spb && !a.silent) { eights++; asked = false; if (eights >= (if (force == 2) 1 else 2)) change(force, false) else tell() }
        wasDark = dark
        // the last moment before a new picture is a breath
        val pause = !a.silent && Math.floorMod(a.beatCount, 8) == 7 && phase > 0.55f && spb > GAP_S && figures[1] != figures[0]
        breath += ((if (pause) 0.35f else 1f) - breath) * min(1f, dt * (if (pause) 14f else 40f))

        // ---- the drum: once it has been on the beat for a while the light does not wait to hear it, it comes with the beat
        if (beat) {
            steady = if (kickedThisBeat) min(8, steady + 1) else max(0, steady - 3)
            kickedThisBeat = false; sinceBeat = 0f
            val was = Math.floorMod(a.beatCount - 1, 4); if (sinceSnare > 0.8f * spb) backbeat[was] *= 0.6f
        }
        if (kick) kickedThisBeat = true
        val known = steady >= 4 && a.bpmConfidence > 0.35f
        sinceHit += dt; val struck = !a.silent && sinceHit > 0.18f && (kick || beat && known)
        val snare = !a.silent && snareSeen >= 0 && a.snareCount != snareSeen; snareSeen = a.snareCount
        if (snare) { sinceSnare = 0f; val n = Math.floorMod(if (phase > 0.75f) a.beatCount + 1 else a.beatCount, 4); if (phase < 0.25f || phase > 0.75f) backbeat[n] = min(1f, backbeat[n] + 0.4f) }
        val back = !a.silent && (drop || lowFor > 3f && struck && !low && !rising)                 // the bass is back: everything at once, white
        lowFor = if (a.silent || low || rising) lowFor + dt else if (struck || back) 0f else lowFor
        if (struck || back) {
            val full = since > GAP_S; if (full) { since = 0f; blows++ }
            // the first beat of a bar is the strongest, and as strong as the drum itself
            val first = Math.floorMod(if (phase > 0.75f) a.beatCount + 1 else a.beatCount, 4) == 0
            kickSize = if (!full) (if (scene.body == SyncScene.TEXTURE) 0.08f else 0.2f) else if (back) 1f else (if (first) 1f else 0.86f) * (0.82f + 0.18f * smoothstep(0.2f, 0.8f, max(a.sub, a.bass))); if (full || scene.body != SyncScene.TEXTURE) kickAge = 0f; kickEnv = max(kickEnv, kickSize)
            sinceHit = 0f
            if (full) { beatN = if (phase > 0.75f) a.beatCount + 1 else a.beatCount; for (i in 0 until 6) shapes.towers[i] = 0.4f + 0.6f * rng.nextFloat() }
            // on the beats of the snare the heads take turns, on the others they strike together
            val n = Math.floorMod(if (phase > 0.75f) a.beatCount + 1 else a.beatCount, 4)
            if (full) { if (scene.blow == Blow.SIDES && !back) { turn = Math.floorMod(beatN, 2); headEnv[turn] = 1f; if (backbeat[n] > 0.5f) { snareEnv = 1f; snareAge = 0f } } else if (backbeat[n] > 0.5f && !back) { turn = 1 - turn; headEnv[turn] = 1f; snareEnv = 1f; snareAge = 0f } else headEnv.fill(1f) }
            if (back) white = 1f
        }
        if (snare && snareAge > 0.2f) {                                         // a snare that was not expected
            val full = since > GAP_S; snareAge = 0f
            if (full) { since = 0f; blows++; turn = 1 - turn; headEnv[turn] = 1f }
            snareEnv = max(snareEnv, if (full || since < 0.05f) 1f else 0.2f)
        }

        // ---- the tune: the colour goes with the note, neighbours in harmony are neighbours in the palette
        val heard = a.noteSure > 0.12f && a.note >= 0
        if (beat) { noteless = if (heard) 0 else noteless + 1 }
        val fresh = heard && a.note != note || !heard && beat && noteless > 0 && noteless % 8 == 0
        // quiet music keeps a colour for a long time, strong music changes it with the notes
        if ((fresh || !begun) && (sinceColour > GAP_S + 5f * (1f - power) * (1f - power) || !begun)) {
            if (heard) { note = a.note; place = (note * 7 % 12) / 12f } else if (begun) place = (place + 0.21f) % 1f
            sinceColour = 0f
        }
        pal.rgb(tempered(pal, place), want); val top = max(0.05f, maxOf(want[0], want[1], want[2])); for (c in 0..2) want[c] /= top
        for (c in 0..2) cur[c] += (want[c] - cur[c]) * (if (begun) min(1f, dt * (if (power < 0.4f) 2.5f else if (kickAge < 0.1f || snareAge < 0.1f) 45f else 11f)) else 1f)          // at once under a blow, softly between two
        begun = true
        pal.rgb(tempered(pal, (place + 0.27f) % 1f), two); val top2 = max(0.05f, maxOf(two[0], two[1], two[2])); for (c in 0..2) cur2[c] += (two[c] / top2 - cur2[c]) * min(1f, dt * 9f)
        beamAge += dt
        if (rgb != beam && beamAge > 1.7f * spb && beamAge > 0.9f && (phase in 0.42f..0.6f || beamAge > 3f)) { beam = rgb; beamAge = 0f }
        line += (a.noteHeight - line) * min(1f, dt * 12f); lineK += ((if (heard) (a.noteSure * 1.6f).coerceAtMost(1f) else 0f) - lineK) * min(1f, dt * 6f)

        // ---- the cymbals
        if (hatSeen >= 0 && a.hatCount != hatSeen && !a.silent) repeat(6) {
            val i = rng.nextInt(6); val r = g.rows * 2 / 3 + rng.nextInt(g.rows - g.rows * 2 / 3); val v = 0.55f + 0.45f * rng.nextFloat()
            for (c in 0 until NUM_PROFILES) if (g.inner[c] == i) spark[c * g.rows + r] = v
        }
        hatSeen = a.hatCount

        val fall = exp(-dt / spb * 3f)
        if (kickAge > HOLD_S) kickEnv *= fall; if (snareAge > HOLD_S) snareEnv *= exp(-dt / spb * 4.5f); white *= exp(-dt * 1.8f)
        val sd = exp(-dt * 9f); for (i in spark.indices) spark[i] *= sd
        for (s in 0..1) {
            if (min(kickAge, snareAge) > 0.5f * HOLD_S) headEnv[s] *= fall
            val rest = 0.32f * bassS + 0.10f * a.level.coerceIn(0f, 1f) * (if (a.silent) 0f else 1f)
            val v = (rest * breath + headEnv[s] * (0.55f + 0.45f * power) * (0.4f + 0.6f * kickSize)) * light()
            head[s] = max(v.coerceIn(0f, 1f), headEnv[s] * white)
            ring[s] = headEnv[s] > 0.35f && power > 0.25f
        }
    }

    /** The colour goes with the strength of the music: a cold one near [v] when it is quiet, a warm one more often than not when it is strong. */
    private fun tempered(pal: Palette, v: Float): Float {
        val cold = power < 0.42f; val warm = power > 0.75f && note % 2 == 0; if (!cold && !warm) return v
        for (j in 0 until 12) { val p = (v + (if (j % 2 == 0) j / 2 else -(j + 1) / 2) / 12f + 1f) % 1f; pal.rgb(p, two); if (max(two[0], max(two[1], two[2])) > 0.2f && (if (cold) two[2] > 1.3f * two[0] else two[0] > 1.3f * two[2])) return p }
        return v
    }

    private fun change(force: Int, cut: Boolean) {
        if (cut || force != wasForce) { scenes.back(coming, scene); scene = scenes.next(force) } else scene = coming
        coming = scenes.next(force); wasForce = force; eights = 0; changes++; if (cut) { cuts++; sinceCut = 0f }
        tell()
    }
    private fun tell() {
        val last = wasForce == 2 || eights >= 1
        val q = wasForce == 0
        figures[0] = scene.heads(eights.coerceAtMost(1), q); figures[1] = if (last) coming.heads(0, q) else scene.heads(1, q)
    }

    private fun light() = 0.1f + 0.9f * max(power, 0.6f * climb)

    /** Over the picture of the wall, as far as the show is on. */
    fun paint(mix: Frame) {
        if (k <= 0f) return
        val light = light(); val sc = scene; val swift = 0.3f + 0.7f * smoothstep(0.2f, 0.65f, power)          // quiet music swells, strong music strikes
        val fill = max(0.06f + 0.9f * bassS * (0.35f + 0.65f * power), climb)
        for (col in 0 until NUM_PROFILES) for (r in 0 until mix.rows) {
            val o = mix.idx(col, r)
            // the effect of the app that is behind: its light only, the colours are those of the tune
            val tex = if (sc.body == SyncScene.TEXTURE) max(mix.d[o], max(mix.d[o + 1], mix.d[o + 2])).coerceIn(0f, 1f) else 0f
            val body = (if (sc.body == SyncScene.TEXTURE) tex * (0.24f + 0.4f * bassS + 0.35f * climb) else shapes.body(sc.body, col, r, fill, bands, beats) * (0.16f + 0.22f * bassS + 0.25f * climb)) * sc.fullness * breath
            val blow = kickEnv * shapes.blow(sc.blow, col, r, kickAge * swift, beatN) * (if (sc.body == SyncScene.TEXTURE) 0.72f + 0.28f * tex else 1f)
            val snap = snareEnv * shapes.snap(sc.snap, col, r, snareAge, beatN)
            val tune = lineK * shapes.tune(sc.tune, col, r, line, beats) * breath
            val star = spark[col * g.rows + r]
            val v = max(body, blow) + 0.55f * snap + 0.6f * tune + 0.8f * star
            // what is short is whiter: the snare, the sparks, the line of the tune, and everything when the bass comes back
            val w = max(white, (0.3f * blow * kickEnv + 0.75f * snap * 0.55f + 0.35f * tune * 0.6f + 0.8f * star) / max(0.05f, v)).coerceIn(0f, 1f)
            val l = max(light, white)
            val q = shapes.second(sc.spread, col, r, beats)
            for (ch in 0..2) { val c = cur[ch] + (cur2[ch] - cur[ch]) * q; val x = ((c + (1f - c) * w) * v * l).coerceIn(0f, 1f); mix.d[o + ch] += (x - mix.d[o + ch]) * k }
        }
    }

    companion object {
        /** Between two full blows: at most three a second. */
        const val GAP_S = 0.37f
        /** A blow stands this long before it dies away: two pictures of the wall and of DMX, so that it is really seen. */
        private const val HOLD_S = 0.075f
    }
}
