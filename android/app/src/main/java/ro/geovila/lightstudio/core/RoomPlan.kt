package ro.geovila.lightstudio.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/**
 * The ceiling as a drawing, for somebody who faces the wall behind the heads (the one with the TV).  The head is at 0,0;
 * [right] is metres to the right of that person, [away] metres away from that wall, into the room.  The motors turn and
 * lean; people think of a spot that goes left, right, nearer and farther.  This is the way from one to the other.
 */
class PlanSpot(val right: Float, val away: Float)

private const val DEG = (PI / 180).toFloat()
/** Farther than this the light is on the opposite wall: the drawing goes on, but no more than the motors can lean. */
private const val FLAT = 85f

/** A turn of so many degrees, the short way: -180..180. */
fun halfTurn(d: Float): Float = ((d % 360f) + 540f) % 360f - 180f

/** [azimuth] = the turn away from the wall behind, in the sense of the motor; [lean] from straight up; [mirror] = that sense goes to the left. */
fun planSpot(azimuth: Float, lean: Float, mirror: Boolean): PlanSpot {
    val r = LENS_TO_CEILING * tan(abs(lean).coerceAtMost(FLAT) * DEG)
    return PlanSpot(r * sin(azimuth * DEG) * (if (mirror) -1f else 1f), -r * cos(azimuth * DEG))
}

/** The other way round: the turn from the wall behind, and the lean. */
fun PlanSpot.angles(mirror: Boolean): Pair<Float, Float> =
    atan2(right * (if (mirror) -1f else 1f), -away) / DEG to (atan(hypot(right, away) / LENS_TO_CEILING) / DEG).coerceAtMost(FLAT)

/** Where a place of the ceiling lies that this head has been shown; null = not shown, or the wall behind is not known yet. */
fun FixtureCfg.planOf(place: RoomPlace, mirror: Boolean): PlanSpot? {
    val back = backDeg() ?: return null; val s = room.firstOrNull { it.place == place.name } ?: return null
    return planSpot(s.pan + (if (s.tilt < tiltCenterDeg) 180f else 0f) - back, s.tilt - tiltCenterDeg, mirror)
}

/**
 * Where a place probably is for this head when the other one knows it already.  Both have been shown the same middle of
 * the ceiling, and that tells how far apart they stand; before that the picture of the other head is simply turned over.
 */
fun AppConfig.planGuess(h: Int, place: RoomPlace): PlanSpot? {
    val fx = fixtures.getOrNull(h) ?: return null; if (fx.backDeg() == null) return null
    val other = fixtures.withIndex().firstOrNull { (i, f) -> i != h && f.side != fx.side && f.planOf(place, mapMirror) != null }?.value ?: return null
    val there = other.planOf(place, mapMirror)!!
    val mine = fx.planOf(RoomPlace.CEILING, mapMirror); val its = other.planOf(RoomPlace.CEILING, mapMirror)
    return if (place != RoomPlace.PANEL && place != RoomPlace.CEILING && mine != null && its != null) PlanSpot(there.right + mine.right - its.right, there.away + mine.away - its.away)
    else PlanSpot(-there.right, there.away)
}
