package ro.geovila.lightstudio.core

/**
 * The two heads as the owner set them at GeoVila, in the room itself: where the wall behind, the middle of the ceiling, the
 * panels, the fire, the table and the door are for each of them, and which colour is in which place of the wheel.  A phone
 * that opens the app for the first time begins with these, so the guests see the lights the owner sees.  Without them the
 * heads hardly leave the vertical and stay white.  Only the heads: no address, no password, nothing about the network.
 */
fun chaletHeads(c: AppConfig): AppConfig = c.copy(
    haze = true,
    fixtureProfiles = c.fixtureProfiles.map { if (it.id == SOLORAY_ID) it.copy(tiltRangeDeg = 180f, colors = CHALET_WHEEL) else it },
    fixtures = listOf(
        head("Moving Head stânga", 1, -1, false, 189.25478f, listOf(
            RoomSpot("DANCE", 355.88168f, 173.33334f), RoomSpot("BACK", 189.25478f, 119.90868f), RoomSpot("CEILING", 206.20511f, 34.11887f),
            RoomSpot("PANEL", 239.28395f, 24.127602f), RoomSpot("FIRE", 227.86014f, 20.229607f), RoomSpot("TABLE", 177.03f, 27.442436f),
            RoomSpot("DOOR", 208.2597f, 20.526825f))),
        head("Moving Head dreapta", 14, 1, true, 354.7624f, listOf(
            RoomSpot("BACK", 354.7624f, 63f), RoomSpot("CEILING", 332.47012f, 144.54872f), RoomSpot("PANEL", 399.14145f, 124.62925f),
            RoomSpot("FIRE", 374.38367f, 137.236f), RoomSpot("TABLE", 326.3079f, 155.35968f), RoomSpot("DOOR", 364.67294f, 156f))),
    ),
)

private fun head(name: String, address: Int, side: Int, invert: Boolean, pan: Float, room: List<RoomSpot>) = FixtureCfg(
    name, SOLORAY_ID, address = address, side = side, invertPan = invert, invertTilt = invert, panCenterDeg = pan, tiltCenterDeg = 90f,
    panSpanDeg = 180f, tiltSpanDeg = 60f, maxDimmer = 1f, onFloor = true, maxPanSpeed = HEAD_PAN_SPEED, maxTiltSpeed = HEAD_TILT_SPEED,
    tiltMeasured = true, lampOk = true, room = room,
)

/** The colours of the wheel, looked at one by one on the heads themselves; the manual only numbers them. */
private val CHALET_WHEEL = listOf(
    WheelSlot("Alb", 6, 0xFFFFFF), WheelSlot("Roșu", 19, 0xFF2010), WheelSlot("Galben", 32, 0xFFE020), WheelSlot("Albastru", 45, 0x2040FF),
    WheelSlot("Verde", 58, 0x20FF30), WheelSlot("Portocaliu", 71, 0xFF8010), WheelSlot("Magenta", 84, 0xFF30C0), WheelSlot("Cyan", 97, 0x30E0FF),
    WheelSlot("Verde deschis", 110, 0x9AFF30), WheelSlot("Cyan", 123, 0x30E0FF),
)

/** Nobody has touched the heads on this phone: they are exactly as the app came. */
fun headsAsShipped(c: AppConfig): Boolean {
    val new = installedConfig(); val p = c.profile(SOLORAY_ID) ?: return false; val q = new.profile(SOLORAY_ID)!!
    return c.fixtures == new.fixtures && p.colors == q.colors && p.tiltRangeDeg == q.tiltRangeDeg
}
