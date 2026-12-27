package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** How a blow of the drum lies on the wall, and the pictures of the stage show ([MovingHeadShow]) the heads dance to it. */
enum class Blow(val from: Int, val to: Int, vararg val heads: Int) {          // for passages of this strength: 0 = quiet, 1 = a verse, 2 = a chorus or a drop
    RISE(0, 2, MovingHeadShow.FLYOUT, 2),       // up from the floor
    OPEN(1, 2, 1, 4),                           // out of the fireplace to both edges, the heads open like wings
    CLOSE(1, 2, 3, 5),                          // from the edges to the fireplace, the heads cross
    FALL(1, 2, 5, MovingHeadShow.FLYOUT),       // down from the ceiling
    RINGS(0, 2, 4, 7),                          // rings that grow out of the middle, a cone in the room
    WAVE(0, 1, 2, 6),                           // slanted stripes that walk on with every beat
    SIDES(2, 2, MovingHeadShow.TALK, MovingHeadShow.TALK),            // left, right, left, right – panels and heads
    COLUMNS(1, 2, MovingHeadShow.SNAP, 0),      // every other panel, then the ones between
    CHESS(2, 2, MovingHeadShow.PINGPONG, MovingHeadShow.SNAP),        // blocks that change places
    TOWERS(1, 2, 0, 1),                         // each pair of panels to a height of its own
    CROSS(2, 2, 3, MovingHeadShow.BALLYHOO),    // an X over the wall
    BELT(2, 2, MovingHeadShow.BALLYHOO, 0),     // two belts that part from the middle
}

/** One picture of Super Sync: how each kind of sound looks for the next few bars. */
class SyncScene(val blow: Blow, val snap: Int, val tune: Int, val body: Int, val spread: Int, val texture: String, val fullness: Float) {
    /** What makes it another picture than one that has been. */
    val key: String get() = "$blow $snap $tune $body $spread" + if (body == TEXTURE) " $texture" else ""
    /** In a quiet passage the heads only sway: a slow wave, a star that turns. */
    fun heads(k: Int, quiet: Boolean) = if (quiet) (if (k == 0) 2 else 7) else blow.heads[k]
    companion object {
        const val SNAPS = 6; const val TUNES = 5; const val BODIES = 5; const val SPREADS = 5; const val TEXTURE = 0
    }
}

/**
 * Chooses the pictures of Super Sync, one after the other, so that nothing comes back soon: every way of striking and every
 * texture is used once before any is used again, and how they are put together is always new.
 */
class SyncScenes(seed: Long) {
    private val rng = java.util.Random(seed)
    private val blows = ArrayList<Blow>(); private val textures = ArrayList<String>()
    private var last: SyncScene? = null
    private fun other(n: Int, not: Int?): Int { val v = rng.nextInt(n - if (not == null) 0 else 1); return if (not != null && v >= not) v + 1 else v }

    /** A picture that was made ready and is not needed: what it is made of is still new. [on] = the one that is on. */
    fun back(s: SyncScene, on: SyncScene) { blows.add(0, s.blow); if (s.body == SyncScene.TEXTURE) textures.add(0, s.texture); last = on }

    /** [force]: 0 = a quiet passage, 1 = a verse, 2 = a chorus or a drop. */
    fun next(force: Int): SyncScene {
        val was = last
        // what fits this passage and has waited longest; the last ones that were on are not in the bag yet
        fun fits(b: Blow) = force in b.from..b.to
        if (blows.none(::fits)) blows += Blow.entries.filter { it != was?.blow && it !in blows }.shuffled(rng)
        val blow = blows.firstOrNull { fits(it) && it != was?.blow } ?: Blow.entries.filter { fits(it) && it != was?.blow }.random(kotlin.random.Random(rng.nextInt()))
        blows.remove(blow)
        // every other picture lives on one of the effects of the app, in the colours of this show
        val body = if (was != null && was.body != SyncScene.TEXTURE) SyncScene.TEXTURE else 1 + rng.nextInt(SyncScene.BODIES - 1)
        if (textures.isEmpty()) textures += TEXTURES.filter { it != was?.texture }.shuffled(rng)
        val texture = if (body == SyncScene.TEXTURE || was == null) textures.removeAt(0) else was.texture
        return SyncScene(blow, other(SyncScene.SNAPS, was?.snap), other(SyncScene.TUNES, was?.tune), body, other(SyncScene.SPREADS, was?.spread), texture,
            if (force == 2) 0.7f + 0.6f * rng.nextFloat() else 0.8f + 0.5f * rng.nextFloat()).also { last = it }
    }

    companion object {
        /** Effects that move by themselves, without flashes of their own. */
        val TEXTURES = listOf("plasma", "interference", "cosmic_vortex", "liquid_gold", "kaleidoscope", "spiral", "milkdrop", "glow_orbs", "circular_orbit", "caustics", "ripple_effect", "galaxy_spin", "tunnel", "music_wave",
            "starfield", "waterfall", "neon_tubes", "aurora_curtains", "gravity_rings", "comet_chase", "tracers", "double_helix", "wormhole", "magnetic_field", "nebula", "orbits", "jellyfish", "bubbles", "disco_ball", "spectral_mirror")
    }
}

/** The shapes themselves: 0..1 for the light [r] of panel [col]. */
internal class SyncShapes(private val g: Geometry) {
    /** How high each pair of panels goes in [Blow.TOWERS]; drawn anew for every blow. */
    val towers = FloatArray(6) { 0.7f }
    private val rmax = (0 until NUM_PROFILES).maxOf { c -> g.radius[c].max() }.coerceAtLeast(0.01f)

    /** [age] = seconds since the blow, [n] = the beat. */
    fun blow(b: Blow, col: Int, r: Int, age: Float, n: Int): Float {
        val y = g.y[r]; val d = g.dist[col]; val inner = g.inner[col]; val front = 0.3f + age / 0.08f
        return when (b) {
            Blow.RISE -> edge(front, y) * (1f - 0.25f * y)
            Blow.FALL -> edge(front, 1f - y) * (0.7f + 0.3f * y)
            Blow.OPEN -> edge(front, d) * (1f - 0.45f * d)
            Blow.CLOSE -> edge(front, 1f - d) * (0.5f + 0.5f * d)
            Blow.RINGS -> { val at = g.radius[col][r] / rmax; max(gauss(at - min(1.1f, 0.12f + age * 2.4f), 0.2f), 0.45f * edge(0.3f + age * 2.4f, at)) }
            Blow.WAVE -> { val s = 0.5f + 0.5f * sin(2f * PI.toFloat() * (1.3f * y + 1.1f * d - 0.25f * n - 0.5f * age)); 0.12f + 0.88f * smoothstep(0.3f, 0.75f, s) }
            Blow.SIDES -> if ((g.side[col] < 0) == (Math.floorMod(n, 2) == 0)) 1f else 0.06f
            Blow.COLUMNS -> if (Math.floorMod(inner + n, 2) == 0) 1f else 0.07f
            Blow.CHESS -> if (Math.floorMod(inner / 2 + (y * 4f).toInt().coerceAtMost(3) + n, 2) == 0) 1f else 0.06f
            Blow.TOWERS -> smoothstep(towers[inner] + 0.05f, towers[inner] - 0.08f, y)
            Blow.CROSS -> max(gauss(y - d, 0.17f), gauss(y - 1f + d, 0.17f)).coerceAtLeast(0.08f)
            Blow.BELT -> { val at = abs(y - 0.5f) * 2f; val c = min(0.8f, 0.15f + age * 1.6f); gauss(at - c, 0.28f).coerceAtLeast(0.07f) }
        }
    }
    private fun edge(front: Float, at: Float) = smoothstep(front, front - 0.25f, at)

    /** The snare: always short, always somewhere else than the drum. */
    fun snap(kind: Int, col: Int, r: Int, age: Float, n: Int): Float {
        val y = g.y[r]; val inner = g.inner[col]; val reach = 1f + age / 0.1f * 7f; val run = 1f - smoothstep(reach - 1f, reach + 0.2f, inner.toFloat())
        return when (kind) {
            0 -> run * smoothstep(0.3f, 0.6f, y)
            1 -> smoothstep(2.4f, 4f, inner.toFloat())
            2 -> run * smoothstep(0.24f, 0.12f, abs(y - 0.55f)) * 1.2f
            3 -> if (Math.floorMod(inner + n / 2, 3) == 0) 1f else 0f
            4 -> if (Math.floorMod(inner + r / 2, 2) == 0) 0.9f * smoothstep(0.2f, 0.4f, y) else 0f
            else -> smoothstep(2.2f, 1f, inner.toFloat())
        }.coerceIn(0f, 1f)
    }

    /** The tune: [line] = how high the note is, [beats] = the time of the music. */
    fun tune(kind: Int, col: Int, r: Int, line: Float, beats: Float): Float {
        val y = g.y[r]; val inner = g.inner[col]; val h = 0.12f + 0.8f * line
        return when (kind) {
            0 -> gauss(y - h, 0.045f) * (1f - 0.09f * inner)
            1 -> gauss(inner - 5f * line, 0.55f) * 0.75f                                              // the panel that belongs to the note, like the keys of a piano
            2 -> gauss(y - h - 0.13f * sin(inner * 1.15f - beats * PI.toFloat() / 2f), 0.05f)        // the line swings
            3 -> max(gauss(y - 0.5f - 0.42f * line, 0.045f), gauss(y - 0.5f + 0.42f * line, 0.045f))  // two lines, the higher the note the further apart
            else -> gauss(y - h, 0.06f) * gauss(inner - 5f * (0.5f - 0.5f * kotlin.math.cos(beats * PI.toFloat() / 4f)), 0.8f) * 1.3f     // a light that walks to the edge and back, as high as the note
        }
    }

    /** What fills the wall between the blows: 0..1 where [fill] (the bass) has got to. */
    fun body(kind: Int, col: Int, r: Int, fill: Float, bands: FloatArray, beats: Float): Float {
        val y = g.y[r]; val d = g.dist[col]
        return when (kind) {
            1 -> smoothstep(fill + 0.06f, fill - 0.1f, y)
            2 -> smoothstep(fill + 0.06f, fill - 0.1f, abs(y - 0.5f) * 2f)
            3 -> { val k = g.inner[col] * bands.size / 6; val v = bands.getOrElse(k) { 0f }.coerceIn(0f, 1f); smoothstep(0.12f + 0.85f * v, 0.05f + 0.75f * v, y) }           // each pair of panels its own part of the sound
            else -> { val h = (fill * (0.55f + 0.45f * d) + 0.09f * sin(beats * PI.toFloat() / 4f + 4f * d)).coerceAtLeast(0f); smoothstep(h + 0.08f, h - 0.1f, y) }      // a swell that is higher at the edges
        }
    }

    /** How much of the second colour is here; next to the fireplace, low down, it is always the first one. */
    fun second(kind: Int, col: Int, r: Int, beats: Float): Float = when (kind) {
        1 -> smoothstep(0.15f, 0.9f, g.dist[col])
        2 -> smoothstep(0.25f, 0.9f, g.y[r])
        3 -> if (Math.floorMod(g.inner[col], 2) == 1) 1f else 0f
        4 -> smoothstep(0.35f, 0.8f, 0.5f * g.dist[col] + 0.5f * g.y[r]) * (0.6f + 0.4f * sin(beats * PI.toFloat() / 8f))
        else -> 0f
    }
}
