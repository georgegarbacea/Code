package ro.geovila.lightstudio.core

/**
 * What the heads put into their beam to go with a picture on the wall: the wheel of patterns (gobos) and the prism.
 * [every] = beats a pattern stays; [prism] 0 = none, 1 = the beam split in several, 2 = the split beam turning.
 */
enum class HeadOptics(val gobo: Boolean, val prism: Int, val every: Int) {
    BEAM(false, 0, 16),          // one hard, clear beam: hits on the bass, stage lights
    RAYS(false, 1, 16),          // several thin rays: lasers, bars, helices
    PATTERN(true, 0, 8),         // patterns that change with the phrase: blocks, floors, geometry
    KALEIDO(true, 2, 16),        // patterns multiplied and turning: vortex, mirror ball, galaxies
    SPARKS(false, 2, 16),        // many small lights that turn: fireworks, stars, confetti
    TEXTURE(true, 0, 32);        // one pattern for a long time: water, fire, clouds, northern lights

    companion object {
        private val BY_EFFECT: Map<String, HeadOptics> = buildMap {
            fun put(o: HeadOptics, ids: String) = ids.split(' ').forEach { put(it, o) }
            put(BEAM, "bass_explosion bass_pulse music_pulse heartbeat heart_pulse club_flash bass_speakers blinders stage_beams side_pump kick_columns beat_sweep build_drop buildup_drop drum_kit strobe lightning color_flip vertical_pulse horizontal_pulse hourglass")
            put(RAYS, "laser_show lasers scanner tracers spectrum spectrum_sym eq_sym center_eq winamp_bars vu_meter music_bars rainbow_bars double_helix sig_helix dna neon_tubes glow_sticks oscilloscope radar elevator ping_pong zipper digital_rain rain_fx light_rain meteor_shower")
            put(PATTERN, "geometric checker disco_floor tetris beat_blocks color_wipe theater_chase staircase snake glitch black_light numbers note_colors neon_skyline xmas_garland candy_cane")
            put(KALEIDO, "kaleidoscope disco_ball disco_80s retro_disc cosmic_vortex galaxy_spin spiral tunnel wormhole black_hole event_horizon circular_orbit orbits gravity_rings milkdrop interference magnetic_field spectral_mirror plasma")
            put(TEXTURE, "aurora aurora_curtains nebula caustics jellyfish bubbles lava pond tide horizon breath embers fire winamp_fire digital_flames fire_ice waterfall synth_sun color_wash lanterns ripple_effect music_wave liquid_gold mountain_echo teardrops cinematic glow_orbs")
            put(SPARKS, "fireworks confetti supernova shooting_stars starfield twinkle comet_chase particles bounce geysers new_year sparklers fireplace_burst quantum_field streamers balloons fireflies snow xmas_snow")
        }

        fun of(effectId: String): HeadOptics = BY_EFFECT[effectId] ?: when (Effects.info(effectId).category) {
            "winamp" -> RAYS; "music", "screen", "signature" -> PATTERN; else -> TEXTURE
        }

        /** How much more light a beam gets while the heads rest ([poise] 0..1): its pattern keeps half of it, and the prism shares what is left among several, so that a flower with it is no brighter than an open beam without. */
        fun flower(poise: Float, gobo: Int, prism: Int): Float = 1f + poise * ((if (gobo > 0) 0.5f else 0f) + (if (prism > 0) 0.3f else 0f))

        /** Rounds a second of the prism in the house at the place [turn] 0..1 of its slow..fast range: on a film it went 11 degrees a second at 0.16.  The faster end is reckoned from that and not measured. */
        fun rounds(turn: Float): Float = (2f + (PRISM_FAST - PRISM_SLOW) * turn.coerceIn(0f, 1f)) * 0.51f / 360f

        /** The [n]-th pattern of a picture: each has three of its own out of the [count] on the wheel (0 is the open beam). */
        fun pattern(effectId: String, n: Int, count: Int): Int =
            if (count < 2) 0 else 1 + Math.floorMod(effectId.hashCode() / 7 + Math.floorMod(n, 3) * 4, count - 1)
    }
}
