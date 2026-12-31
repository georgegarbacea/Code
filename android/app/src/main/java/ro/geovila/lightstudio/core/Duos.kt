package ro.geovila.lightstudio.core

/**
 * Effects for the LED wall and the moving heads together, in one tap: a picture on the wall and what the heads do with it.
 * Either the heads run a look of their own on the same beats, or both halves dance one shared figure ([choreo]).
 */
/** The three levels of light as the user had them before a pair turned them up, and what was on then. */
data class Loudness(val brightness: Float, val heads: Float, val master: Float, val back: ShowState? = null)

/** [own]: its colours are the effect itself, so a learned song does not put its own on it. */
class Duo(val id: String, val name: String, val hint: String, val effect: String, val palette: String, val look: String = "auto", val choreo: Choreo = Choreo.NONE, val own: Boolean = false) {
    fun apply(st: ShowState) = st.copy(mode = Mode.DJ, djEffect = effect, djPalette = palette, headFx = look, headPalette = "auto", headColor = -1, headColorR = -1, headGobo = -1, headPrism = -1, headRing = -1, headsEnabled = true,
        choreo = if (choreo == Choreo.NONE) "auto" else choreo.name, duo = id, blackout = false)
        .let { if (!Duos.storms(id) || st.duo == id) it else it.copy(brightness = 1f, headsLevel = 1f, master = 1f, before = st.before ?: Loudness(st.brightness, st.headsLevel, st.master, st)) }
}

object Duos {
    /** Every sound has its light (see [SyncShow]). */
    const val SYNC = "supersync"
    /** The lighting director that chooses from all the effects (see [SuperSync2]). */
    const val SYNC2 = "supersync2"
    /** The one that is a show of its own (see [LevelsShow]). */
    const val LEVELS = "levels"
    /** The same without restraint: the heads, too, flash at full light. */
    const val MAX = "levelsmax"
    /** The storm in the colours of the wall, with white blows in between. */
    const val COLOR = "levelscolor"
    /** Those at full light, which end by themselves after a while. */
    fun storms(id: String) = id == MAX || id == COLOR
    /** Fast flashes: asked about every time, and never started again by themselves. */
    fun flashes(id: String) = id == LEVELS || storms(id)

    val ALL = listOf(
        Duo(SYNC2, "✨ Super Sync 2.0", "Regizorul de lumini: alege din toate efectele, după energia și părțile piesei", "aurora_curtains", "rainbow", look = "show"),
        Duo(SYNC, "🎼 Super Sync", "Fiecare sunet are lumina lui, în tablouri mereu altele", "drum_kit", "rainbow", look = "show"),
        Duo(LEVELS, "⚡ Levels", "Stroboscop pe ritm la drop, întuneric în pauze", "club_flash", "festival", look = "show"),
        Duo(MAX, "🌩 Levels MAX", "Capete albe, la maxim, pe fiecare lovitură", "club_flash", "festival", look = "show"),
        Duo(COLOR, "🎨 Levels Color", "Ca MAX, cu capetele în culorile panourilor", "club_flash", "neon", look = "show"),
        Duo("voice", "🎤 Voice Wave", "Vocea pornește din mijlocul panourilor și se deschide în sus și în jos", "voice_wave", "rainbow", look = "panels"),
        Duo("stage", "🎬 Show de scenă", "Fiecare lovitură a capetelor se vede și pe panouri", "rainbow_waves", "club", look = "show"),
        Duo("room", "🗺 Din perete prin cameră", "Lumina iese din panouri, trece pe tavan și prin cameră, apoi se întoarce", "rainbow_waves", "electric", look = "room"),
        Duo("wave", "🌊 Val prin cameră", "Valul pleacă din perete și trece pe capete", "beat_sweep", "club", choreo = Choreo.EXPANSION),
        Duo("call", "🗣 Întrebare și răspuns", "Peretele întreabă, capetele răspund", "club_flash", "electric", choreo = Choreo.CALL),
        Duo("bass", "💥 Explozie pe bas", "Basul lovește peste tot", "bass_explosion", "festival", look = "whip"),
        Duo("laser", "🔦 Laser", "Raze pe perete și prin cameră", "laser_show", "neon", look = "chase"),
        Duo("vortex", "🌀 Vârtej", "Totul se rotește", "cosmic_vortex", "cosmos", look = "spin"),
        Duo("disco", "🕺 Disco", "Glob de oglinzi și modele rotite", "disco_ball", "disc", look = "gobo"),
        Duo("fire", "🔥 Foc", "Flăcări care cresc cu basul", "fire", "fire", look = "beat", own = true),
        Duo("rainbow", "🌈 Curcubeu", "Culorile curg din perete în cameră", "rainbow_waves", "rainbow", look = "circle", own = true),
        Duo("pendulum", "⏳ Pendul", "Balans împreună, pe ritm", "neon_tubes", "synth", choreo = Choreo.PENDULUM),
        Duo("eq", "🎚 Egalizator", "Capetele urmăresc lumina de pe perete", "spectrum_sym", "electric", look = "panels"),
        Duo("aurora", "🌌 Auroră", "Lent și larg, pentru pauze", "aurora_curtains", "aurora", look = "fan", own = true),
        Duo("fireworks", "🎆 Artificii", "Explozii pe perete, salturi prin cameră", "fireworks", "party", look = "jump"),
    )
    fun byId(id: String): Duo? = ALL.firstOrNull { it.id == id }
}

/** Light that flashes fast at full strength may come now: it has a clock, and it needs every frame the heads can take. */
val ShowState.stormy: Boolean get() = Duos.storms(duo) || syncMax && duo == Duos.SYNC2

/** The elegant party ([PartyShow]): a lounge that becomes a club with the music. */
const val ELEGANT = "elegant"
/** It runs, and nobody has given the heads a look or a figure of their own. */
val ShowState.elegant: Boolean get() = mode == Mode.PARTY && partyStyle == ELEGANT && headFx == "auto" && (choreo == "auto" || choreo == "off")
/** Super Sync 2.0 listens and leads: by itself or for the elegant party. */
val ShowState.directed: Boolean get() = mode == Mode.DJ && duo == Duos.SYNC2 || elegant
/** What the engine really plays: the elegant party is led by the director of Super Sync 2.0, without strobe, storm and white. */
fun ShowState.played(): ShowState = if (elegant) copy(mode = Mode.DJ, duo = Duos.SYNC2, djPalette = partyPalette, headFx = "auto", choreo = "auto", strobe = false, syncMax = false) else if (partyStyle == ELEGANT) copy(partyStyle = "auto") else this

/** Choosing another mode, effect, look or figure ends the pair: what it had brought along goes back to automatic. */
fun ShowState.after(old: ShowState): ShowState {
    val n = ended(old).let { if (it.syncMax && it.duo != Duos.SYNC2) it.copy(syncMax = false) else it }; val b = n.before ?: return n
    // Levels MAX is over: the light goes back to where it was, except what was moved by hand meanwhile
    return if (Duos.storms(n.duo)) n else n.copy(before = null, brightness = if (n.brightness == 1f) b.brightness else n.brightness, headsLevel = if (n.headsLevel == 1f) b.heads else n.headsLevel, master = if (n.master == 1f) b.master else n.master)
}

/** Levels MAX has run its time: on with what was there before it, everything else as it is now. */
fun ShowState.afterMax(): ShowState {
    val b = before?.back
    return if (syncMax) copy(syncMax = false) else if (!Duos.storms(duo)) this else if (b == null) copy(duo = "", headFx = "auto", choreo = "auto")
        else copy(mode = b.mode, djEffect = b.djEffect, djPalette = b.djPalette, headFx = b.headFx, headPalette = b.headPalette, choreo = b.choreo, duo = b.duo, headsEnabled = b.headsEnabled)
}

/** Watches how long Levels MAX has been running.  Time is a clock's, in milliseconds. */
class MaxClock {
    private var since = -1L
    /** True once, when it is over: the time is up, or the show was stopped (it never starts again by itself). */
    fun over(now: Long, on: Boolean, live: Boolean, minutes: Int): Boolean {
        if (!on) { since = -1L; return false }
        if (since < 0L) { if (live) since = now; return false }
        if (live && now - since < minutes * 60_000L) return false
        since = -1L; return true
    }
    /** Whole minutes left, rounded up; 0 = it is not running. */
    fun left(now: Long, minutes: Int): Int = if (since < 0L) 0 else ((minutes * 60_000L - (now - since) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
}

private fun ShowState.ended(old: ShowState): ShowState {
    if (duo.isEmpty() || duo != old.duo) return this
    if (mode == old.mode && partyStyle == old.partyStyle && loungeScene == old.loungeScene && djEffect == old.djEffect && headFx == old.headFx && choreo == old.choreo) return this
    return copy(duo = "", headFx = if (headFx == old.headFx) "auto" else headFx, choreo = if (choreo == old.choreo) "auto" else choreo)
}
