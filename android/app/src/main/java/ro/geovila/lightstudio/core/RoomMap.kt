package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Places of the room every head is shown once.  All of them are above the eyes or on the floor: in between the beam is dark. */
enum class RoomPlace(val label: String, val ask: String, private val need: Boolean) {
    PANEL("Deasupra panoului", "spre panoul din partea acestui cap: pe perete, deasupra lui, sau pe tavan, cât mai aproape de el", true),
    CEILING("Mijlocul tavanului", "în mijlocul tavanului", true),
    DANCE("Podeaua de dans", "pe podea, unde se dansează (cam la 1–3 m de cap)", true),
    SIDE("Peretele de lângă cap", "pe peretele lateral din partea acestui cap, cât mai sus", true),
    FIRE("Deasupra șemineului", "deasupra șemineului, sau pe tavan, cât mai aproape de el", false),
    TABLE("Tavanul de deasupra mesei", "pe tavan, deasupra mesei", false),
    DOOR("Deasupra ușii", "pe perete, deasupra ușii", false);

    /** Needed for the figures of the room; the light ends on the floor or, where the heads do not reach it, on the wall beside them. */
    fun needed(floor: Boolean) = need && this != (if (floor) SIDE else DANCE)

    /** Where it probably is, before anybody has shown it: x and y as the head takes them. */
    fun guess(side: Float, panSpan: Float, tiltSpan: Float): SavedPos {
        val q = 90f / maxOf(1f, panSpan)
        val (x, y) = when (this) {
            PANEL -> side * 0.5f to 0.62f; CEILING -> 0f to 0.12f; DANCE -> side * 0.3f to 0.92f; SIDE -> side * 1f to 0.68f
            FIRE -> -side * 0.3f to 0.6f; TABLE -> side * 1.2f to 0.45f; DOOR -> side * 1.6f to 0.62f
        }
        return SavedPos(name, (x * q).coerceIn(-1f, 1f), overTheEyes(y, tiltSpan))
    }
}

/** A place as one head sees it, in degrees of its motors: it stays right when the limits of the movement are changed. */
@Serializable
data class RoomSpot(val place: String, val pan: Float, val tilt: Float)

/** Where the head has to be turned to for [place]; null = not shown yet, outside the limits chosen since, or at the height of the eyes. */
fun FixtureCfg.spot(place: RoomPlace): SavedPos? {
    val s = room.firstOrNull { it.place == place.name } ?: return null
    if (panSpanDeg < 1f || tiltSpanDeg < 1f) return null
    val x = (s.pan - panCenterDeg) / panSpanDeg * (if (invertPan) -1f else 1f)
    val y = (s.tilt - tiltCenterDeg) / tiltSpanDeg * (if (invertTilt) -1f else 1f)
    val lean = abs(s.tilt - tiltCenterDeg)
    return if (abs(x) > 1.001f || abs(y) > 1.001f || onFloor && lean > EYES_FROM && lean < EYES_TO) null else SavedPos(place.name, x.coerceIn(-1f, 1f), y.coerceIn(-1f, 1f))
}

/** Remember that [place] is where the head points now. */
fun FixtureCfg.learn(place: RoomPlace, p: FixtureProfile, x: Float, y: Float): FixtureCfg {
    val (pan, tilt) = FixtureDmx.angles(this, p, x, y)
    return copy(room = room.filter { it.place != place.name } + RoomSpot(place.name, pan, tilt))
}

/** Every head on the floor knows the places the figures of the room cannot do without. */
fun roomReady(c: AppConfig): Boolean {
    val heads = c.fixtures.filter { it.enabled && c.profile(it.profileId)?.kind == "head" }
    return heads.isNotEmpty() && heads.all { f -> f.onFloor && RoomPlace.entries.all { !it.needed(f.tiltSpanDeg > EYES_TO) || f.spot(it) != null } }
}
