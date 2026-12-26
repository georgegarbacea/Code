package ro.geovila.lightstudio.core

/**
 * Effects for the LED wall and the moving heads together, in one tap: a picture on the wall and what the heads do with it.
 * Either the heads run a look of their own on the same beats, or both halves dance one shared figure ([choreo]).
 */
class Duo(val id: String, val name: String, val hint: String, val effect: String, val palette: String, val look: String = "auto", val choreo: Choreo = Choreo.NONE) {
    fun apply(st: ShowState) = st.copy(mode = Mode.DJ, djEffect = effect, djPalette = palette, headFx = look, headPalette = "auto", headsEnabled = true,
        choreo = if (choreo == Choreo.NONE) "auto" else choreo.name, duo = id, blackout = false)
}

object Duos {
    /** The one that is a show of its own (see [LevelsShow]). */
    const val LEVELS = "levels"

    val ALL = listOf(
        Duo(LEVELS, "⚡ Levels", "Stroboscop pe ritm la drop, întuneric în pauze", "club_flash", "festival", look = "show"),
        Duo("stage", "🎬 Show de scenă", "Fiecare lovitură a capetelor se vede și pe panouri", "rainbow_waves", "club", look = "show"),
        Duo("room", "🗺 Din perete prin cameră", "Lumina iese din panouri, trece pe tavan și prin cameră, apoi se întoarce", "rainbow_waves", "electric", look = "room"),
        Duo("wave", "🌊 Val prin cameră", "Valul pleacă din perete și trece pe capete", "beat_sweep", "club", choreo = Choreo.EXPANSION),
        Duo("call", "🗣 Întrebare și răspuns", "Peretele întreabă, capetele răspund", "club_flash", "electric", choreo = Choreo.CALL),
        Duo("bass", "💥 Explozie pe bas", "Basul lovește peste tot", "bass_explosion", "festival", look = "whip"),
        Duo("laser", "🔦 Laser", "Raze pe perete și prin cameră", "laser_show", "neon", look = "chase"),
        Duo("vortex", "🌀 Vârtej", "Totul se rotește", "cosmic_vortex", "cosmos", look = "spin"),
        Duo("disco", "🕺 Disco", "Glob de oglinzi și modele rotite", "disco_ball", "disc", look = "gobo"),
        Duo("fire", "🔥 Foc", "Flăcări care cresc cu basul", "fire", "fire", look = "beat"),
        Duo("rainbow", "🌈 Curcubeu", "Culorile curg din perete în cameră", "rainbow_waves", "rainbow", look = "circle"),
        Duo("pendulum", "⏳ Pendul", "Balans împreună, pe ritm", "neon_tubes", "synth", choreo = Choreo.PENDULUM),
        Duo("eq", "🎚 Egalizator", "Capetele urmăresc lumina de pe perete", "spectrum_sym", "electric", look = "panels"),
        Duo("aurora", "🌌 Auroră", "Lent și larg, pentru pauze", "aurora_curtains", "aurora", look = "fan"),
        Duo("fireworks", "🎆 Artificii", "Explozii pe perete, salturi prin cameră", "fireworks", "party", look = "jump"),
    )
    fun byId(id: String): Duo? = ALL.firstOrNull { it.id == id }
}

/** Choosing another mode, effect, look or figure ends the pair: what it had brought along goes back to automatic. */
fun ShowState.after(old: ShowState): ShowState {
    if (duo.isEmpty() || duo != old.duo) return this
    if (mode == old.mode && partyStyle == old.partyStyle && loungeScene == old.loungeScene && djEffect == old.djEffect && headFx == old.headFx && choreo == old.choreo) return this
    return copy(duo = "", headFx = if (headFx == old.headFx) "auto" else headFx, choreo = if (choreo == old.choreo) "auto" else choreo)
}
