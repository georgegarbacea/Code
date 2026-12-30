package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Places of the room every head is shown once.  The first one also tells where the dancers are not (see [frontLimit]). */
enum class RoomPlace(val label: String, val ask: String, private val need: Boolean) {
    BACK("Perete spate", "pe peretele din spatele acestui cap, cel cu televizorul", true),
    CEILING("Mijloc tavan", "în mijlocul tavanului din încăpere", true),
    PANEL("Spre panou", "pe tavan, spre panoul din partea acestui cap", true),
    DANCE("Podea", "pe podea, unde se dansează (cam la 1–3 m de cap)", true),
    FIRE("Spre șemineu", "pe tavan, spre șemineu", false),
    TABLE("Peste masă", "pe tavan, deasupra mesei", false),
    DOOR("Spre ușă", "pe tavan, spre ușă", false);

    /** Needed for the figures of the room; without the floor their light ends on the wall behind the heads. */
    fun needed(floor: Boolean) = need && (floor || this != DANCE)

    /** Where it probably is, before anybody has shown it: x and y as the head takes them; a positive lean is towards the wall behind. */
    fun guess(side: Float, panSpan: Float, tiltSpan: Float): SavedPos {
        val (turn, lean) = when (this) {
            BACK -> side * 15f to 42f; CEILING -> 0f to -8f; PANEL -> side * 25f to -22f; DANCE -> side * 25f to -112f
            FIRE -> -side * 25f to -20f; TABLE -> side * 60f to -23f; DOOR -> side * 80f to -23f
        }
        return SavedPos(name, (turn / maxOf(1f, panSpan)).coerceIn(-1f, 1f), (lean / maxOf(1f, tiltSpan)).coerceIn(-1f, 1f))
    }
}

/** The direction (degrees of the pan, for a positive lean) of the wall behind the head; null = not shown yet. */
fun FixtureCfg.backDeg(): Float? = room.firstOrNull { it.place == RoomPlace.BACK.name }?.let { it.pan + (if (it.tilt < tiltCenterDeg) 180f else 0f) }

/**
 * How far a head on the floor may lean in this direction: towards the wall right behind it, where nobody stands, up to
 * [EYES_FROM]; towards the room as far as the ceiling goes that somebody has shown it (see [ceiling]), and where nothing
 * was shown only so little that the light passes over the people in front of it.  While nobody has shown it where that
 * wall is, it stays near the ceiling all round.
 */
fun frontLimit(fx: FixtureCfg, pan: Float, lean: Float): Float = if (fx.backDeg() == null) FLOOR_TILT_SPAN else fx.besideTheCurtain(pan, lean, maxOf(shyLimit(fx, pan, lean), fx.ceiling(pan, lean)))

/**
 * The left head stands beside the curtains, and what lands on them is lost.  Where the middle of the ceiling is, there is the room; on the
 * other side of the head, beyond the places somebody has shown it, the light stays within [CURTAIN_M] metres.  A place that was shown is never cut.
 */
private fun FixtureCfg.besideTheCurtain(pan: Float, lean: Float, now: Float): Float {
    if (!spareCurtain || side >= 0 || !onFloor) return now
    val back = backDeg() ?: return now
    fun dir(a: RoomSpot) = around(a.pan + (if (a.tilt < tiltCenterDeg) 180f else 0f) - back)
    fun aside(d: Float) = kotlin.math.sin(Math.toRadians(d.toDouble())).toFloat()
    val inward = listOf(RoomPlace.CEILING, RoomPlace.PANEL).firstNotNullOfOrNull { p -> room.firstOrNull { it.place == p.name }?.let { aside(dir(it)) }?.takeIf { abs(it) > 0.08f } } ?: return now
    val d = around(pan + (if (lean < 0f) 180f else 0f) - back); val out = -aside(d) * (if (inward > 0f) 1f else -1f); if (out < 0.2f) return now
    val gaps = room.filter { it.place in OVERHEAD }.map { around(dir(it) - d) }; if (gaps.any { a -> a <= 0f && gaps.any { b -> b >= 0f && b - a in 1f..150f } }) return now
    val k = (((gaps.minOfOrNull { abs(it) } ?: 90f) - 12f) / 20f).coerceIn(0f, 1f) * ((abs(d) - 50f) / 25f).coerceIn(0f, 1f)
    val near = Math.toDegrees(kotlin.math.atan(CURTAIN_M / (LENS_TO_CEILING * out).toDouble())).toFloat(); return now + (minOf(now, near) - now) * k
}
const val CURTAIN_M = 0.75f

/** The same when nobody close to the head may ever be met by the light. */
fun shyLimit(fx: FixtureCfg, pan: Float, lean: Float): Float {
    val back = fx.backDeg() ?: return FLOOR_TILT_SPAN
    return EYES_FROM - (EYES_FROM - FRONT_LEAN) * ((abs(around(pan + (if (lean < 0f) 180f else 0f) - back)) - 50f) / 60f).coerceIn(0f, 1f)
}
private fun around(d: Float) = (d % 360f + 540f) % 360f - 180f

/** The places that lie on the ceiling, over the room. */
private val OVERHEAD = setOf(RoomPlace.CEILING, RoomPlace.PANEL, RoomPlace.FIRE, RoomPlace.TABLE, RoomPlace.DOOR).map { it.name }
/** The far edge of a place that was shown: beyond it the light would be on the walls, at the height of the eyes. */
const val CEILING_MOST = EYES_FROM - 2f

/**
 * How far the ceiling goes in this direction, as the places that were shown on it tell: between two of them it goes on from
 * the one to the other, beside the last one it ends softly, and all of it [FixtureCfg.ceilingShort] metres before the place
 * itself.  0 = nothing was shown here.
 */
private fun FixtureCfg.ceiling(pan: Float, lean: Float): Float {
    if (!wholeCeiling || !onFloor) return 0f
    val dir = pan + (if (lean < 0f) 180f else 0f); var far = 0f; val most = minOf(CEILING_MOST, tiltSpanDeg)
    for (a in room) { if (a.place !in OVERHEAD) continue
        val la = minOf(most, abs(a.tilt - tiltCenterDeg)); if (la <= FRONT_LEAN) continue
        val da = around(a.pan + (if (a.tilt < tiltCenterDeg) 180f else 0f) - dir)
        far = maxOf(far, la - (la - FRONT_LEAN) * ((abs(da) - 12f) / 45f).coerceIn(0f, 1f))
        for (b in room) { if (b === a || b.place !in OVERHEAD) continue
            val lb = minOf(most, abs(b.tilt - tiltCenterDeg)); if (lb <= FRONT_LEAN) continue
            val db = around(b.pan + (if (b.tilt < tiltCenterDeg) 180f else 0f) - dir)
            if (da <= 0f && db >= 0f && db - da in 1f..150f) far = maxOf(far, la + (lb - la) * (-da / (db - da))) } }
    return if (far <= 0f || ceilingShort <= 0f) far else shorter(far, ceilingShort)
}
/** From the lens of a head on the floor to the ceiling, metres: an ordinary room of two and a half. */
const val LENS_TO_CEILING = 2.1f
/** The lean whose light lands [m] metres nearer to the head on the ceiling. */
fun shorter(lean: Float, m: Float): Float = Math.toDegrees(kotlin.math.atan(maxOf(0.0, kotlin.math.tan(Math.toRadians(lean.toDouble())) - m / LENS_TO_CEILING))).toFloat()

/**
 * How much of its light a head keeps in this direction: all of it as long as it passes over everybody, less the further it
 * leans over the room, where somebody who stands within two metres of it can meet the beam.
 */
fun softOverTheRoom(fx: FixtureCfg, p: FixtureProfile, x: Float, y: Float): Float {
    if (!fx.onFloor) return 1f
    val (pan, tilt) = FixtureDmx.angles(fx, p, x, y); val lean = tilt - fx.tiltCenterDeg
    return 1f - (1f - FAR_LIGHT) * ((abs(lean) - shyLimit(fx, pan, lean)) / 20f).coerceIn(0f, 1f)
}
const val FAR_LIGHT = 0.6f
/** At this lean the beam passes the height of a face about a metre in front of the head and lands on the ceiling half a metre further on. */
const val FRONT_LEAN = 35f

/** The same direction, leaning only as far as the people in front allow (see [atTheDancers]). */
fun sparingTheDancers(fx: FixtureCfg, p: FixtureProfile, x: Float, y: Float): Float {
    if (!atTheDancers(fx, p, x, y)) return y
    val (pan, tilt) = FixtureDmx.angles(fx, p, x, y); val lean = tilt - fx.tiltCenterDeg
    return y * frontLimit(fx, pan, lean) / abs(lean)
}

/**
 * What is left of a lean in this direction for a head that cannot reach the floor: the figures get smaller towards the
 * dancers instead of being cut off there, so the light never sticks to the limit.
 */
fun frontScale(fx: FixtureCfg, p: FixtureProfile, x: Float, y: Float): Float {
    if (!fx.onFloor || fx.tiltSpanDeg < 1f) return 1f
    val (pan, tilt) = FixtureDmx.angles(fx, p, x, y)
    return minOf(1f, frontLimit(fx, pan, tilt - fx.tiltCenterDeg) / fx.tiltSpanDeg)
}

/** A place that was shown by hand, as the shows have to ask for it so that [frontScale] leaves it where it is (or at the limit). */
fun forTheShow(fx: FixtureCfg, p: FixtureProfile, s: SavedPos, scaled: Boolean): SavedPos {
    val y = sparingTheDancers(fx, p, s.x, s.y)
    return s.copy(y = if (scaled) (y / frontScale(fx, p, s.x, y)).coerceIn(-1f, 1f) else y)
}

/** Would the light of this position reach the people who dance? */
fun atTheDancers(fx: FixtureCfg, p: FixtureProfile, x: Float, y: Float): Boolean {
    val (pan, tilt) = FixtureDmx.angles(fx, p, x, y); val lean = tilt - fx.tiltCenterDeg
    return fx.onFloor && abs(lean) < EYES_TO && abs(lean) > frontLimit(fx, pan, lean) + 0.5f
}

/** A place as one head sees it, in degrees of its motors: it stays right when the limits of the movement are changed. */
@Serializable
data class RoomSpot(val place: String, val pan: Float, val tilt: Float)

/**
 * Where the head has to be turned to for [place]; null = not shown yet or outside the limits chosen since.  A place shown at
 * the height of the eyes, or lower than the head may go, keeps its direction and is lit from above that height.
 */
fun FixtureCfg.spot(place: RoomPlace): SavedPos? {
    val s = room.firstOrNull { it.place == place.name } ?: return null
    if (panSpanDeg < 1f || tiltSpanDeg < 1f) return null
    val x = (s.pan - panCenterDeg) / panSpanDeg * (if (invertPan) -1f else 1f)
    val y = (s.tilt - tiltCenterDeg) / tiltSpanDeg * (if (invertTilt) -1f else 1f)
    val lean = abs(s.tilt - tiltCenterDeg); val high = onFloor && (abs(y) > 1.001f || lean > EYES_FROM && lean < EYES_TO)
    if (abs(x) > 1.001f || !onFloor && abs(y) > 1.001f || high && place == RoomPlace.DANCE) return null
    return SavedPos(place.name, x.coerceIn(-1f, 1f), if (high) minOf(1f, (EYES_FROM - 2f) / tiltSpanDeg) * (if (y < 0f) -1f else 1f) else y.coerceIn(-1f, 1f))
}

/** Remember that [place] is where the head points now. */
fun FixtureCfg.learn(place: RoomPlace, p: FixtureProfile, x: Float, y: Float): FixtureCfg {
    val (pan, tilt) = FixtureDmx.angles(this, p, x, y)
    return learnAt(place, p, pan, tilt)
}

/** The same head with everything its motors can do, for showing it the places: no limits, no protected zones, no eyes. */
fun FixtureCfg.unbound(p: FixtureProfile): FixtureCfg = copy(onFloor = false, avoid = null, panSpanDeg = 180f, tiltCenterDeg = tiltRange(p) / 2f, tiltSpanDeg = tiltRange(p) / 2f,
    panCenterDeg = if (p.panRangeDeg < 360f || panCenterDeg in 180f..p.panRangeDeg - 180f) panCenterDeg else p.panRangeDeg / 2f)

/** Remember that [place] is at these angles of the motors. */
fun FixtureCfg.learnAt(place: RoomPlace, p: FixtureProfile, pan: Float, tilt: Float): FixtureCfg {
    val n = copy(room = room.filter { it.place != place.name } + RoomSpot(place.name, pan, tilt))
    return if (place == RoomPlace.BACK && onFloor) n.faceBack(p) else n
}

/** The figures are drawn around the wall behind the head: x = 0 is its direction, a positive lean goes towards it.  Nothing already saved moves. */
private fun FixtureCfg.faceBack(p: FixtureProfile): FixtureCfg {
    val back = backDeg() ?: return this
    if (p.panRangeDeg < 540f || panSpanDeg < 1f) return this
    val c = generateSequence(back % 180f) { it + 180f }.first { it >= p.panRangeDeg / 2f - 90f }
    val turned = Math.round((c - back) / 180f) % 2 != 0
    val flip = turned != invertTilt; val shift = (panCenterDeg - c) / panSpanDeg * (if (invertPan) -1f else 1f); val sy = if (flip) -1f else 1f
    // the same directions, said so that they lie within half a turn of the new middle
    val spots = room.map { s ->
        if (s.place == RoomPlace.BACK.name) RoomSpot(s.place, c, if (turned == (s.tilt < tiltCenterDeg)) s.tilt else 2f * tiltCenterDeg - s.tilt)
        else if (s.pan - c > 180f) s.copy(pan = s.pan - 360f) else if (c - s.pan > 180f) s.copy(pan = s.pan + 360f) else s }
    return copy(room = spots, panCenterDeg = c, invertTilt = turned, positions = positions.map { it.copy(x = (it.x + shift).coerceIn(-1f, 1f), y = it.y * sy) },
        avoid = avoid?.let { z -> z.copy(x0 = z.x0 + shift, x1 = z.x1 + shift, y0 = z.y0 * sy, y1 = z.y1 * sy) })
}

/** Every head on the floor knows the places the figures of the room cannot do without. */
fun roomReady(c: AppConfig): Boolean {
    val heads = c.fixtures.filter { it.enabled && c.profile(it.profileId)?.kind == "head" }
    return heads.isNotEmpty() && heads.all { f -> f.onFloor && RoomPlace.entries.all { !it.needed(f.tiltSpanDeg > EYES_TO) || f.spot(it) != null } }
}
