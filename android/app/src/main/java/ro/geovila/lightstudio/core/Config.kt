package ro.geovila.lightstudio.core

import kotlin.math.min
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Configuration of the GeoVila Chalet installation.
 *
 * The LED part mirrors the Windows application (LumiBeat Studio) one to one: 12 vertical
 * profiles, 4 ports of the BanlanX SP801E, 3 profiles per port in a zig-zag DATA chain,
 * each port spanning several Art-Net universes.  A config.json exported from the Windows
 * app can be imported with [importWindowsConfig].
 */
const val NUM_PROFILES = 12

@Serializable
data class ProfileCfg(
    val index: Int,
    val enabled: Boolean = true,
    val port: Int = 1,              // SP801E port 1..4
    val chainPos: Int = 0,          // position in the port's DATA chain
    val dataUp: Boolean = true,     // true: DATA enters at the bottom
    val pixels: Int = 28,           // addressable pixels (measured by calibration)
    val skip: Int = 0,              // dark pixels before this profile in the chain
    val brightness: Float = 1f,
)

@Serializable
data class PortCfg(
    val universe: Int,              // first Art-Net universe of the port
    val startChannel: Int = 1,
    val pixelsPerUniverse: Int = 170,
    val colorOrder: String = "RGB",
)

@Serializable
data class LedNodeCfg(
    val ip: String = "192.168.68.103",
    val enabled: Boolean = true,
    val universesPerPort: Int = 2,  // "Uni Count" in the BanlanX app; the SP801E needs all of them
    val fullPackets: Boolean = true,
    val fps: Int = 30,
    val autoMatch: Boolean = true,  // follow the controller's ArtPollReply layout
    val artSync: Boolean = false,   // ArtSync after every frame (only for firmware that waits for it)
    val broadcast: Boolean = false, // no longer used: kept so settings saved by 2.3.2 still load
)

/** Address of the installed Art-Net → DMX convertor for the moving heads (universe 0, heads at 1 and 14). */
const val DMX_NODE_IP = "192.168.68.110"

@Serializable
data class DmxNodeCfg(
    val ip: String = DMX_NODE_IP,   // the Eurolite freeDMX AP installed at GeoVila
    val enabled: Boolean = true,
    val universe: Int = 0,          // 15-bit Art-Net port address: net · 256 + subnet · 16 + universe
    val fps: Int = 30,
) {
    val net: Int get() = universe shr 8 and 0x7F
    val subnet: Int get() = universe shr 4 and 0x0F
    val uni: Int get() = universe and 0x0F
    fun withAddress(net: Int = this.net, subnet: Int = this.subnet, uni: Int = this.uni) =
        copy(universe = (net.coerceIn(0, 127) shl 8) or (subnet.coerceIn(0, 15) shl 4) or uni.coerceIn(0, 15))
}

@Serializable
data class WheelSlot(val name: String, val dmx: Int, val rgb: Int = 0xFFFFFF)

/**
 * DMX personality of a fixture type. Channel numbers are 1-based, 0 = not present, so a new kind of
 * device (wash, derby, PAR, dimmer) is only data: the channels it has and the values of its wheels.
 */
@Serializable
data class FixtureProfile(
    val id: String,
    val name: String,
    val channels: Int,
    val pan: Int = 0,
    val panFine: Int = 0,
    val tilt: Int = 0,
    val tiltFine: Int = 0,
    val speed: Int = 0,
    val dimmer: Int = 0,
    val shutter: Int = 0,
    val color: Int = 0,
    val gobo: Int = 0,
    val panRangeDeg: Float = 540f,
    val tiltRangeDeg: Float = 180f,
    val speedFastest: Int = 0,          // value of the speed channel for the fastest movement
    val shutterOpen: Int = 255,
    val shutterClosed: Int = 0,
    val strobeSlow: Int = 0,            // 0 = fixture has no strobe range
    val strobeFast: Int = 0,
    val colors: List<WheelSlot> = emptyList(),
    val gobos: List<WheelSlot> = emptyList(),
    val extra: Map<Int, Int> = emptyMap(),   // fixed values for other channels (1-based)
    val verified: Boolean = false,      // false: values were not checked against the printed manual
    val notes: String = "",
    val kind: String = "head",          // head | wash | effect | dimmer
    val speedSlowest: Int = 255,        // value of the speed channel for the slowest movement
    val prism: Int = 0,
    val prisms: List<WheelSlot> = emptyList(),   // values of the prism channel; the first one is "no prism"
    val prismSlow: Int = 0, val prismFast: Int = 0,     // the values between which it turns, slow → fast; 0 = not known, then the slot has the only speed
    val focus: Int = 0,
    val ring: Int = 0,                  // LED ring driven by one channel (fixed colours / programs)…
    val rings: List<WheelSlot> = emptyList(),    // …its values; the first one is "ring off"
    val ringR: Int = 0, val ringG: Int = 0, val ringB: Int = 0,     // …or by three colour channels
    val red: Int = 0, val green: Int = 0, val blue: Int = 0, val white: Int = 0,   // colour mixing (wash, PAR)
    val reset: Int = 0,                 // channel of the reset / service functions: the show never touches it
    val resetValue: Int = 0,
    val resetHoldS: Float = 5f,
    val simulated: Boolean = false,     // a made-up device for trying the app: shown on screen, never transmitted
) {
    /** Enough of the DMX table is known to drive the device. */
    val ready: Boolean get() = when (kind) {
        "head" -> pan > 0 && tilt > 0 && (dimmer > 0 || shutter > 0)
        else -> dimmer > 0 || red > 0 || green > 0 || blue > 0 || white > 0
    }
}

/** The functions a channel can have – for the channel finder and the profile editor. */
object FixtureRoles {
    class Role(val key: String, val label: String, val get: (FixtureProfile) -> Int, val set: (FixtureProfile, Int) -> FixtureProfile)
    val ALL: List<Role> = listOf(
        Role("pan", "Pan", { it.pan }, { p, c -> p.copy(pan = c) }),
        Role("panFine", "Pan fin", { it.panFine }, { p, c -> p.copy(panFine = c) }),
        Role("tilt", "Tilt", { it.tilt }, { p, c -> p.copy(tilt = c) }),
        Role("tiltFine", "Tilt fin", { it.tiltFine }, { p, c -> p.copy(tiltFine = c) }),
        Role("speed", "Viteză pan/tilt", { it.speed }, { p, c -> p.copy(speed = c) }),
        Role("dimmer", "Dimmer", { it.dimmer }, { p, c -> p.copy(dimmer = c) }),
        Role("shutter", "Shutter / strobe", { it.shutter }, { p, c -> p.copy(shutter = c) }),
        Role("color", "Roată culori", { it.color }, { p, c -> p.copy(color = c) }),
        Role("gobo", "Roată gobo", { it.gobo }, { p, c -> p.copy(gobo = c) }),
        Role("prism", "Prismă", { it.prism }, { p, c -> p.copy(prism = c) }),
        Role("focus", "Focus", { it.focus }, { p, c -> p.copy(focus = c) }),
        Role("ring", "Inel LED (un canal)", { it.ring }, { p, c -> p.copy(ring = c) }),
        Role("ringR", "Inel roșu", { it.ringR }, { p, c -> p.copy(ringR = c) }),
        Role("ringG", "Inel verde", { it.ringG }, { p, c -> p.copy(ringG = c) }),
        Role("ringB", "Inel albastru", { it.ringB }, { p, c -> p.copy(ringB = c) }),
        Role("red", "Roșu", { it.red }, { p, c -> p.copy(red = c) }),
        Role("green", "Verde", { it.green }, { p, c -> p.copy(green = c) }),
        Role("blue", "Albastru", { it.blue }, { p, c -> p.copy(blue = c) }),
        Role("white", "Alb", { it.white }, { p, c -> p.copy(white = c) }),
        Role("reset", "Reset / funcții", { it.reset }, { p, c -> p.copy(reset = c) }),
    )
    fun of(p: FixtureProfile, channel: Int): Role? = if (channel <= 0) null else ALL.firstOrNull { it.get(p) == channel }
    /** Give [channel] the function [key] (null: none); a channel has one function and a function one channel. */
    fun assign(p: FixtureProfile, channel: Int, key: String?): FixtureProfile {
        var q = p
        for (r in ALL) if (r.get(q) == channel) q = r.set(q, 0)
        val role = ALL.firstOrNull { it.key == key } ?: return q
        return role.set(q, channel)
    }
}

/** A place the beam is parked on: a wall, the ceiling, the floor (show space, -1..1 inside the fixture's window). */
@Serializable
data class SavedPos(val name: String, val x: Float, val y: Float)

/** A part of the fixture's window where the light is switched off while the beam crosses it (the sofas, a doorway). */
@Serializable
data class Zone(val x0: Float = -0.3f, val y0: Float = -1f, val x1: Float = 0.3f, val y1: Float = -0.5f) {
    fun contains(x: Float, y: Float) = x >= minOf(x0, x1) && x <= maxOf(x0, x1) && y >= minOf(y0, y1) && y <= maxOf(y0, y1)
}

/** What one head does when it is driven by hand; null = let the show decide. */
@Serializable
data class HeadManual(
    val x: Float = 0f, val y: Float = 0f, val dimmer: Float = 1f, val speed: Float = 1f,
    val color: Int? = null, val gobo: Int? = null, val prism: Int? = null, val focus: Float? = null, val ring: Int? = null,
)

/** A look saved from the manual console: the LED effect and everything the heads were doing. */
@Serializable
data class UserScene(
    val name: String, val effect: String = "color_wash", val palette: String = "auto", val program: String = "MANUAL",
    val symmetric: Boolean = true, val brightness: Float = 0.7f, val headsLevel: Float = 1f, val intensity: Float = 1f,
    val speed: Float = 1f, val heads: List<HeadManual> = emptyList(),
    // since 3.0 a favourite can be any mode with all of its settings, not only the manual console
    val mode: String = "DJ", val style: String = "auto", val scene: String = "auto", val partyPalette: String = "auto", val choreo: String = "auto",
    val reactivity: Float = 0.5f, val diversity: Float = 0.5f, val transitions: Float = 0.5f, val complexity: Float = 0.5f, val headsSpeed: Float = 0.5f,
    val smooth: Float = 0.5f, val smartPalette: Boolean = true, val headsOn: Boolean = true, val kelvin: Float = 2700f,
)

@Serializable
data class FixtureCfg(
    val name: String,
    val profileId: String,
    val enabled: Boolean = true,
    val address: Int = 1,               // DMX start address 1..512
    val side: Int = -1,                 // -1 left end of the heads' wall, +1 right end (mirrored moves)
    val invertPan: Boolean = false,
    val invertTilt: Boolean = false,
    val panCenterDeg: Float = 270f,     // head angle that points to the middle of the room / wall
    val tiltCenterDeg: Float = 60f,
    val panSpanDeg: Float = 60f,        // allowed movement: centre ± span
    val tiltSpanDeg: Float = 35f,
    val maxDimmer: Float = 0.8f,
    val focus: Float = 0.5f,            // focus for the distance to the surfaces it projects on (fixtures with a focus channel)
    val positions: List<SavedPos> = emptyList(),
    val avoid: Zone? = null,
    val onFloor: Boolean = false,       // standing on the floor, beam up, instead of hanging from above
    val maxPanSpeed: Float = 150f,      // degrees a second the choreographies may ask for: the show plans its moves inside this
    val maxTiltSpeed: Float = 100f,
    val tiltMeasured: Boolean = false,        // the real range of the tilt was measured on the fixture itself: only then may it go below the eyes
    val tiltRangeDeg: Float = 0f,             // the whole tilt of this very head as measured; 0 = what its profile says
    val lampOk: Boolean = false,              // the owner has seen this head shine white in the set-up
    val room: List<RoomSpot> = emptyList(),   // the map of the room as this head sees it (see [RoomPlace])
    val ceilingShort: Float = 1f,             // but it turns back this much earlier, metres on the ceiling: in the middle of the room the beams took the eyes away from the panels
    val wholeCeiling: Boolean = true,         // over the room the light goes as far as the places on the ceiling that were shown, not only half a metre past the head
    val spareCurtain: Boolean = true,         // the left head stays off the curtains beside it
)

@Serializable
data class SafetyCfg(
    val maxLedBrightness: Float = 0.85f,
    val powerLimitW: Float = 240f,
    val wattsPerMeter: Float = 15f,
    val gamma: Float = 2.0f,
    val fineLight: Boolean = true,        // in-between levels at low light, shared out among neighbouring pixels
    /** A smoked cover hangs over the strips: how much light it takes (0…1, see [Mapper]) and how far it turns the colours to blue. */
    val coverLight: Float = 0.75f,
    val coverBlue: Float = 0.75f,
    val strobeAllowed: Boolean = false,   // admin switch; the live strobe toggle is never persisted as on
    val movingHeadsInChalet: Boolean = false,
    val maxMinutes: Int = 60,             // Levels MAX ends by itself after this long
    val maxHeadDimmer: Float = 0.8f,      // ceiling for every DMX fixture, whatever the show asks for
)

@Serializable
data class AppConfig(
    val profiles: List<ProfileCfg> = defaultProfiles(),
    val ports: List<PortCfg> = listOf(PortCfg(1), PortCfg(3), PortCfg(5), PortCfg(7)),
    val ledNode: LedNodeCfg = LedNodeCfg(),
    val dmxNode: DmxNodeCfg = DmxNodeCfg(),
    val fixtureProfiles: List<FixtureProfile> = listOf(soloray100Profile(), simHeadProfile(), genericDimmerProfile()),
    val fixtures: List<FixtureCfg> = defaultFixtures(),
    val safety: SafetyCfg = SafetyCfg(),
    val adminPinHash: String = "",        // SHA-256 of the admin PIN; empty = default 1234 must be changed
    val touristMode: Boolean = true,
    val profileLengthCm: Float = 140f,
    val audioSource: String = "mic",      // mic | demo
    val headsWall: String = "opposite",   // wall the moving heads hang on, seen from the LED wall: opposite | left | right
    val fireplace: FireplaceCfg = FireplaceCfg(),
    val noiseGateDb: Float = -64f,
    val guestLink: String = "",           // where guests download the app; empty = the public file on GitHub       // dBFS below which the room counts as silent
    val userScenes: List<UserScene> = emptyList(),
    val userShows: List<UserShow> = emptyList(),      // made in the Show Builder
    val remote: Boolean = false,          // the page for iPhones: this phone answers the browsers on the Wi-Fi of the chalet while the show runs
    val guestMode: Boolean = false,       // the simple screen for the guests: big choices, nothing technical
    val musicMemory: Boolean = false,     // remember songs (fingerprints only, on this phone) and the look liked with them
    val syncMemory: Boolean = true,       // Super Sync remembers by itself the songs it hears: fingerprints and blows, no sound, only on this phone
    val mapMirror: Boolean = false,      // the motors turn the light to the left, for somebody who faces the wall behind the heads
    val mapSeen: Boolean = false,        // somebody has said which way the light goes, facing the wall behind the heads
    val haze: Boolean = false,            // a haze machine runs: open beams are seen in the air; without it they are only a dot on the wall
    val guardDance: Boolean = true,       // heads on the floor light the ceiling, the wall behind them and the floor, never the people in front
    val headsOffsetMs: Int = 0,           // the heads are seen this much later than the wall, which then waits for them; negative = the heads wait
    val autoStart: Boolean = true,        // the lights come on by themselves when the app is opened
    val version: Int = 11,
) {
    val rows: Int get() = profiles.maxOf { it.pixels }.coerceIn(8, 512)

    fun profile(id: String): FixtureProfile? = fixtureProfiles.firstOrNull { it.id == id }
}

fun defaultProfiles(pixels: Int = 28): List<ProfileCfg> = List(NUM_PROFILES) { i ->
    val pos = defaultChainPos(i)
    ProfileCfg(index = i, port = i / 3 + 1, chainPos = pos, dataUp = pos % 2 == 0, pixels = pixels)
}

/**
 * As wired at GeoVila: on the left panel (profiles 1-6, ports 1-2) DATA enters each group of three
 * through its right-hand profile, on the right panel (ports 3-4) through the left-hand one.
 */
fun defaultChainPos(i: Int): Int = if (i < 6) 2 - i % 3 else i % 3

const val SOLORAY_ID = "fractal_soloray100_13ch"
const val SIM_HEAD_ID = "sim_head_13ch"

/** The two SOLORAY heads above the sofas: 13 channels each, so addresses 1 and 14. */
fun defaultFixtures() = listOf(
    FixtureCfg("Moving Head stânga", SOLORAY_ID, address = 1, side = -1, panCenterDeg = 270f, tiltCenterDeg = 135f, panSpanDeg = 45f, tiltSpanDeg = 30f),
    FixtureCfg("Moving Head dreapta", SOLORAY_ID, address = 14, side = 1, invertPan = true, panCenterDeg = 270f, tiltCenterDeg = 135f, panSpanDeg = 45f, tiltSpanDeg = 30f),
)

/** How far a head standing on the floor may lean from straight up: the beam stays above the heads of the guests. */
const val FLOOR_TILT_SPAN = 40f

/**
 * Every moving head set for standing on the floor (beam to the ceiling, leaning at most [FLOOR_TILT_SPAN] degrees
 * so it never comes down to eye level, turning wide to cover the ceiling and the walls) or for hanging from above
 * (the original settings).  Saved positions and protected zones are kept; the address and the colours too.
 */
fun placeHeads(c: AppConfig, floor: Boolean): AppConfig {
    val def = defaultFixtures()
    return c.copy(fixtures = c.fixtures.mapIndexed { i, f ->
        val p = c.profile(f.profileId)
        if (p == null || p.kind != "head") f
        else if (floor) f.copy(onFloor = true, invertTilt = false, tiltCenterDeg = f.tiltRange(p) / 2f, tiltSpanDeg = FLOOR_TILT_SPAN,
            panSpanDeg = 90f, positions = emptyList(), room = emptyList())
        else { val d = def.getOrNull(i) ?: def[0]
            f.copy(onFloor = false, invertTilt = d.invertTilt, tiltCenterDeg = d.tiltCenterDeg, tiltSpanDeg = d.tiltSpanDeg, panSpanDeg = d.panSpanDeg, room = emptyList()) }
    })
}

/** How far the heads on the floor may go.  Around the height of the eyes the beam is always dark (see [inTheEyes]). */
enum class HeadReach(val label: String, val panDeg: Float, val tiltDeg: Float) {
    CEILING("Doar tavanul", 90f, FLOOR_TILT_SPAN),
    WALLS("Tavan și pereți", 180f, 60f),
    ROOM("Toată camera, și podeaua", 180f, 125f);
    companion object {
        /** null = hanging from above */
        fun of(c: AppConfig): HeadReach? = c.fixtures.firstOrNull { it.onFloor && c.profile(it.profileId)?.kind == "head" }?.let { f ->
            entries.minByOrNull { kotlin.math.abs(it.tiltDeg - f.tiltSpanDeg) } }
    }
}

/** Lower than this a head has to reach for the floor to make sense: past the height of the eyes, with some way to go. */
private const val FLOOR_FROM = EYES_TO + 9f

/**
 * May the heads go to the floor?  Only when the range of their tilt was measured and is wide enough.  The manual of the
 * SOLORAY says 270 degrees, the ones at GeoVila seem to turn about 180: what was taken for the floor was the height of the eyes.
 */
fun floorReachable(c: AppConfig): Boolean {
    val heads = c.fixtures.filter { c.profile(it.profileId)?.kind == "head" }
    return heads.isNotEmpty() && heads.all { f -> val p = c.profile(f.profileId)!!; p.simulated || f.tiltMeasured && f.tiltRange(p) / 2f >= FLOOR_FROM }
}

/** How far the tilt of this head turns from end to end: as measured on it, else as its profile says. */
fun FixtureCfg.tiltRange(p: FixtureProfile): Float = if (tiltRangeDeg > 0f) tiltRangeDeg else p.tiltRangeDeg

/** The tilt of head [index] alone really turns [rangeDeg]; places already learned keep pointing where they did. */
fun measureHead(c: AppConfig, index: Int, rangeDeg: Float): AppConfig {
    val f = c.fixtures.getOrNull(index) ?: return c; val p = c.profile(f.profileId) ?: return c; val k = rangeDeg / f.tiltRange(p)
    val n = c.copy(fixtures = c.fixtures.mapIndexed { i, o -> if (i != index) o else o.copy(tiltRangeDeg = rangeDeg, tiltCenterDeg = o.tiltCenterDeg * k, tiltSpanDeg = o.tiltSpanDeg * k, tiltMeasured = true, room = o.room.map { it.copy(tilt = it.tilt * k) }) })
    return if (n.fixtures.any { it.onFloor }) reachHeads(n, if (floorReachable(n)) HeadReach.ROOM else HeadReach.WALLS) else n
}

/** What the app took for the left head stands on the right: the two change their names and sides, everything measured stays with the head. */
fun swapHeads(c: AppConfig, a: Int, b: Int): AppConfig {
    val x = c.fixtures.getOrNull(a) ?: return c; val y = c.fixtures.getOrNull(b) ?: return c
    fun FixtureCfg.takes(o: FixtureCfg) = copy(name = o.name, side = o.side, invertPan = o.invertPan, positions = if (invertPan == o.invertPan) positions else positions.map { it.copy(x = -it.x) },
        avoid = if (invertPan == o.invertPan) avoid else avoid?.let { it.copy(x0 = -it.x1, x1 = -it.x0) })
    return c.copy(fixtures = c.fixtures.mapIndexed { i, f -> if (i == a) x.takes(y) else if (i == b) y.takes(x) else f })
}

/** The tilt of every fixture with this profile really turns [rangeDeg]; places already learned keep pointing where they did. */
fun measureTilt(c: AppConfig, profileId: String, rangeDeg: Float): AppConfig {
    val p = c.profile(profileId) ?: return c; val k = rangeDeg / p.tiltRangeDeg
    val n = c.copy(fixtureProfiles = c.fixtureProfiles.map { if (it.id == profileId) it.copy(tiltRangeDeg = rangeDeg) else it },
        fixtures = c.fixtures.map { f -> if (f.profileId != profileId) f else f.copy(tiltRangeDeg = 0f, tiltCenterDeg = f.tiltCenterDeg * k, tiltSpanDeg = f.tiltSpanDeg * k, tiltMeasured = true, room = f.room.map { it.copy(tilt = it.tilt * k) }) })
    return if (n.fixtures.any { it.onFloor }) reachHeads(n, if (floorReachable(n)) HeadReach.ROOM else HeadReach.WALLS) else n
}

/**
 * How fast a head on the floor is asked to go, degrees a second.  The maker does not say what the motors can do; a head
 * that cannot follow only lags a little, for the figures wait at their ends.  The first versions stopped at 220 and 180.
 */
const val HEAD_PAN_SPEED = 320f
const val HEAD_TILT_SPEED = 260f

/** Heads still at the old limits get the new ones; a limit set by hand stays. */
fun quickerHeads(c: AppConfig): AppConfig = c.copy(fixtures = c.fixtures.map { if (it.maxPanSpeed == 220f && it.maxTiltSpeed == 180f) it.copy(maxPanSpeed = HEAD_PAN_SPEED, maxTiltSpeed = HEAD_TILT_SPEED) else it })

/** Every head stands on the floor and goes as far as [r]; saved places and protected zones keep pointing where they did. */
fun reachHeads(c: AppConfig, want: HeadReach): AppConfig {
    val r = if (want == HeadReach.ROOM && !floorReachable(c)) HeadReach.WALLS else want
    val base = if (c.fixtures.any { !it.onFloor && c.profile(it.profileId)?.kind == "head" }) placeHeads(c, true) else c
    return base.copy(fixtures = base.fixtures.map { f ->
        if (base.profile(f.profileId)?.kind != "head") return@map f
        val kx = f.panSpanDeg / r.panDeg; val tilt = min(r.tiltDeg, f.tiltRange(base.profile(f.profileId)!!) / 2f); val ky = f.tiltSpanDeg / tilt
        f.copy(panSpanDeg = r.panDeg, tiltSpanDeg = tilt, maxPanSpeed = HEAD_PAN_SPEED, maxTiltSpeed = HEAD_TILT_SPEED,
            positions = f.positions.map { it.copy(x = (it.x * kx).coerceIn(-1f, 1f), y = (it.y * ky).coerceIn(-1f, 1f)) },
            avoid = f.avoid?.let { z -> z.copy(x0 = z.x0 * kx, y0 = z.y0 * ky, x1 = z.x1 * kx, y1 = z.y1 * ky) })
    })
}

/** As installed at GeoVila, with the heads on the floor, but nothing shown to them yet; a new phone begins with [chaletHeads] over it. */
fun installedConfig(): AppConfig = fullLight(reachHeads(AppConfig(), HeadReach.ROOM))

/** The heads up to their full light, where nobody has chosen another ceiling than the 80 % of the first versions. */
fun fullLight(c: AppConfig): AppConfig = c.copy(
    safety = if (c.safety.maxHeadDimmer == 0.8f) c.safety.copy(maxHeadDimmer = 1f) else c.safety,
    fixtures = c.fixtures.map { if (it.maxDimmer == 0.8f && c.profile(it.profileId)?.kind == "head") it.copy(maxDimmer = 1f) else it })

/**
 * Fractal Lights SOLORAY 100W LED + LED ring (L1910214), 13-channel mode – from the manual printed in the box
 * ("Channel description: 13"; its technical page matches the product: 180 W, 13 patterns + white, 9 colours + white,
 * light belt 6×12/17 3-in-1, DMX512 13 channels, X 540°, Y 270°, prism 6+12).
 *
 *  1 X  ·  2 X fine  ·  3 Y  ·  4 Y fine  ·  5 X/Y speed (0 fast → 255 slow)  ·  6 dimmer (dark → bright)
 *  7 strobe: 0 none, 1–255 slow → fast (1–25 Hz)
 *  8 colour wheel: 0–12 white, then Color 1…9 in steps of 13 (13–25 … 117–127), 128–255 automatic rotation
 *  9 pattern (gobo) wheel: 0–10 white (open), Pattern 1…13 in steps of 9 (11–19 … 119–127), 128–255 rotation
 * 10 prism: 0–7 closed, 8–127 in, 128–255 rotating slow → fast
 * 11 light belt (LED ring): 0–7 off, red, green, blue, R+G, R+B, G+B, R+G+B, 80–255 effects 1…17
 * 12 macro: 0–49 DMX (channels 1–10), 50–199 self-propelled, 200–255 sound  → kept at 0
 * 13 reset: 0–240 nothing, 241–255 reset after 5 s
 *
 * Every slot below sits in the middle of its range.  The manual names the wheel colours only "Color 1…9", so their
 * real colour is not known here: they stay white (the head stays white, the ring brings the colour) until the owner
 * looks at each one and names it in Setări → Proiectoare → Culorile roții.
 */
fun soloray100Profile() = FixtureProfile(
    id = SOLORAY_ID,
    name = "Fractal Lights SOLORAY 100W (13 canale)",
    channels = 13,
    pan = 1, panFine = 2, tilt = 3, tiltFine = 4, speed = 5, dimmer = 6, shutter = 7, color = 8, gobo = 9, prism = 10, ring = 11, reset = 13,
    panRangeDeg = 540f, tiltRangeDeg = 270f, speedFastest = 0, speedSlowest = 255,
    shutterOpen = 0, shutterClosed = 0, strobeSlow = 1, strobeFast = 255,
    colors = listOf(WheelSlot("Alb", 6, 0xFFFFFF)) + List(9) { WheelSlot(SOLORAY_COLOR_PREFIX + (it + 1), 19 + it * 13, 0xFFFFFF) },
    gobos = listOf(WheelSlot("Deschis", 5)) + List(13) { WheelSlot("Model ${it + 1}", 15 + it * 9) },
    prisms = listOf(WheelSlot("Fără prismă", 3), WheelSlot("Prismă", 60), WheelSlot("Prismă care se rotește", 160)), prismSlow = PRISM_SLOW, prismFast = PRISM_FAST,
    rings = listOf(
        WheelSlot("Stins", 3, 0x000000), WheelSlot("Roșu", 13, 0xFF0000), WheelSlot("Verde", 24, 0x00FF00), WheelSlot("Albastru", 35, 0x0000FF),
        WheelSlot("Galben", 46, 0xFFFF00), WheelSlot("Magenta", 57, 0xFF00FF), WheelSlot("Cyan", 68, 0x00FFFF), WheelSlot("Alb", 76, 0xFFFFFF),
    ),
    extra = mapOf(12 to 0),
    resetValue = 248, resetHoldS = 6f,
    verified = true,
    notes = "Din manualul tipărit (13 canale). Culorile 1–9 ale roții nu au nume în manual: se aleg la «Culorile roții».",
)

/** Channel 10 of the SOLORAY: from 128 on the prism turns, "slow → fast"; a little inside the range the manual gives. */
const val PRISM_SLOW = 130
const val PRISM_FAST = 252

/** Name of a colour-wheel slot whose real colour has not been looked at yet. */
const val SOLORAY_COLOR_PREFIX = "Culoarea "

/**
 * A made-up 13-channel moving head for trying the app without equipment (simulation): it lets the manual console,
 * the show engine and the DMX monitor be tested.  It is NOT the SOLORAY table and it is never transmitted.
 */
fun simHeadProfile() = FixtureProfile(
    id = SIM_HEAD_ID,
    name = "Simulare – cap mobil generic",
    channels = 13,
    pan = 1, panFine = 2, tilt = 3, tiltFine = 4, speed = 5, dimmer = 6, shutter = 7, color = 8, gobo = 9, prism = 10, focus = 11, ring = 12, reset = 13,
    panRangeDeg = 540f, tiltRangeDeg = 270f, speedFastest = 0, speedSlowest = 255,
    shutterOpen = 255, shutterClosed = 0, strobeSlow = 16, strobeFast = 239,
    colors = listOf(
        WheelSlot("Alb", 0, 0xFFFFFF), WheelSlot("Roșu", 20, 0xFF2010), WheelSlot("Portocaliu", 40, 0xFF8010), WheelSlot("Galben", 60, 0xFFE020),
        WheelSlot("Verde", 80, 0x20FF30), WheelSlot("Cyan", 100, 0x30E0FF), WheelSlot("Albastru", 120, 0x2040FF), WheelSlot("Violet", 140, 0x8030FF),
        WheelSlot("Magenta", 160, 0xFF30C0), WheelSlot("Roz", 180, 0xFF70A0),
    ),
    gobos = listOf(WheelSlot("Deschis", 0)) + List(13) { WheelSlot("Gobo ${it + 1}", 10 + it * 10) },
    prisms = listOf(WheelSlot("Fără prismă", 0), WheelSlot("Prismă 6", 100), WheelSlot("Prismă 12", 200)),
    rings = listOf(WheelSlot("Stins", 0, 0x000000), WheelSlot("Roșu", 30, 0xFF0000), WheelSlot("Verde", 60, 0x00FF00), WheelSlot("Albastru", 90, 0x0000FF),
        WheelSlot("Galben", 120, 0xFFD000), WheelSlot("Magenta", 150, 0xFF00C0), WheelSlot("Cyan", 180, 0x00E0FF), WheelSlot("Alb", 210, 0xFFFFFF)),
    resetValue = 255, resetHoldS = 5f,
    verified = true, simulated = true,
    notes = "Dispozitiv inventat, doar pentru simulare. Nu se trimite către echipamente.",
)

/**
 * BeamZ Panther 40 LED Spot (150.461), 11-channel mode.
 *
 * NOT VERIFIED: the printed manual could not be read while this app was written, so the channel
 * order and the wheel values below are a starting template.  Check them against the DMX table in
 * the manual (Administrator → Echipamente → Test canale) and correct them in the profile editor.
 */
fun panther40Profile() = FixtureProfile(
    id = "beamz_panther40_11ch",
    name = "BeamZ Panther 40 (11 canale)",
    channels = 11,
    pan = 1, panFine = 2, tilt = 3, tiltFine = 4, speed = 5,
    color = 6, gobo = 7, dimmer = 8, shutter = 9,
    panRangeDeg = 540f, tiltRangeDeg = 180f,
    speedFastest = 0,
    shutterOpen = 255, shutterClosed = 0, strobeSlow = 10, strobeFast = 249,
    colors = listOf(
        WheelSlot("Alb", 0, 0xFFFFFF), WheelSlot("Roșu", 10, 0xFF2010), WheelSlot("Verde", 20, 0x20FF30),
        WheelSlot("Albastru", 30, 0x2040FF), WheelSlot("Galben", 40, 0xFFE020), WheelSlot("Magenta", 50, 0xFF30C0),
        WheelSlot("Cyan", 60, 0x30E0FF), WheelSlot("Portocaliu", 70, 0xFF8010),
    ),
    gobos = listOf(
        WheelSlot("Deschis", 0), WheelSlot("Gobo 1", 10), WheelSlot("Gobo 2", 20), WheelSlot("Gobo 3", 30),
        WheelSlot("Gobo 4", 40), WheelSlot("Gobo 5", 50), WheelSlot("Gobo 6", 60), WheelSlot("Gobo 7", 70),
    ),
    verified = false,
    notes = "Șablon neverificat – compară cu tabelul DMX din manual.",
)

/** Example of another DMX device: a single dimmer channel (PAR, fog-free décor light...). */
fun genericDimmerProfile() = FixtureProfile(
    id = "generic_dimmer", name = "Dimmer generic (1 canal)", channels = 1, dimmer = 1, verified = true,
)

val ConfigJson = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

fun AppConfig.toJson(): String = ConfigJson.encodeToString(AppConfig.serializer(), this)

fun configFromJson(text: String): AppConfig = sanitize(ConfigJson.decodeFromString(AppConfig.serializer(), text))

fun sanitize(c: AppConfig): AppConfig {
    // up to version 2 the default chain order of the left panel ran left to right, the opposite of the real wiring;
    // an untouched left panel is corrected once, a mapping somebody already changed is left alone
    val fixLeft = c.version < 3 && c.profiles.size >= 6 && (0 until 6).all { c.profiles[it].port == it / 3 + 1 && c.profiles[it].chainPos == it % 3 }
    val profs = List(NUM_PROFILES) { i ->
        val p = c.profiles.getOrNull(i) ?: defaultProfiles()[i]
        p.copy(
            index = i, port = p.port.coerceIn(1, 4), chainPos = if (fixLeft && i < 6) defaultChainPos(i) else p.chainPos.coerceAtLeast(0),
            pixels = p.pixels.coerceIn(1, 1024), skip = p.skip.coerceIn(0, 512),
            brightness = p.brightness.coerceIn(0f, 1f),
        )
    }
    val ports = List(4) { i ->
        val p = c.ports.getOrNull(i) ?: PortCfg(1 + 2 * i)
        p.copy(
            universe = p.universe.coerceIn(0, 32767), startChannel = p.startChannel.coerceIn(1, 510),
            pixelsPerUniverse = p.pixelsPerUniverse.coerceIn(1, 170),
            colorOrder = if (p.colorOrder in COLOR_ORDERS) p.colorOrder else "RGB",
        )
    }
    // up to version 3 the app was prepared for two BeamZ Panther 40 with a template nobody had checked; the heads that
    // were actually installed are SOLORAY 100W.  An untouched template is replaced, a profile somebody verified stays.
    val panther = c.fixtureProfiles.firstOrNull { it.id == "beamz_panther40_11ch" }
    val swap = c.version < 4 && panther != null && !panther.verified && c.fixtures.all { it.profileId == panther.id }
    var profilesList = if (swap) c.fixtureProfiles.filter { it.id != panther!!.id } else c.fixtureProfiles
    // 2.0 shipped the SOLORAY profile without its channel table; once the printed table is known, an empty one is replaced
    profilesList = profilesList.map { if (it.id == SOLORAY_ID && it.pan == 0 && it.tilt == 0 && it.dimmer == 0 && it.shutter == 0) soloray100Profile() else it }
    // up to 4.8 the table did not say how fast the prism can turn; the rest of it, with the names of the colours, stays as it is
    profilesList = profilesList.map { if (it.id == SOLORAY_ID && it.prism == 10 && it.prismFast == 0) it.copy(prismSlow = PRISM_SLOW, prismFast = PRISM_FAST) else it }
    for (def in listOf(soloray100Profile(), simHeadProfile(), genericDimmerProfile()))
        if (profilesList.none { it.id == def.id }) profilesList = profilesList + def
    profilesList = profilesList.map { p -> p.copy(channels = p.channels.coerceIn(1, 64), resetHoldS = p.resetHoldS.coerceIn(1f, 15f),
        simulated = p.simulated || p.id == SIM_HEAD_ID) }
    val fixtures = (if (swap) defaultFixtures() else c.fixtures).map {
        it.copy(
            address = it.address.coerceIn(1, 512), panSpanDeg = it.panSpanDeg.coerceIn(0f, 270f),
            tiltSpanDeg = it.tiltSpanDeg.coerceIn(0f, 135f), maxDimmer = it.maxDimmer.coerceIn(0f, 1f),
            tiltRangeDeg = if (it.tiltRangeDeg.isFinite() && it.tiltRangeDeg in 90f..360f) it.tiltRangeDeg else 0f,
            ceilingShort = if (it.ceilingShort.isFinite()) it.ceilingShort.coerceIn(0f, 3f) else 1f, focus = it.focus.coerceIn(0f, 1f), positions = it.positions.take(8), room = it.room.filter { r -> r.pan.isFinite() && r.tilt.isFinite() }.distinctBy { r -> r.place }.take(16),
            maxPanSpeed = it.maxPanSpeed.coerceIn(20f, 400f), maxTiltSpeed = it.maxTiltSpeed.coerceIn(20f, 300f),
        )
    }
    // up to version 4 the convertor of the heads was left empty and off: the installed one is filled in once; an address
    // somebody typed stays as it is
    val node = if (c.version < 5 && c.dmxNode.ip.isBlank()) c.dmxNode.copy(ip = DMX_NODE_IP, enabled = true, universe = 0) else c.dmxNode
    return c.copy(
        profiles = profs, ports = ports, fixtures = fixtures, fixtureProfiles = profilesList,
        ledNode = c.ledNode.copy(fps = c.ledNode.fps.coerceIn(5, 60), universesPerPort = c.ledNode.universesPerPort.coerceIn(0, 16)),
        dmxNode = node.copy(fps = node.fps.coerceIn(5, 40), universe = node.universe.coerceIn(0, 32767)),
        safety = c.safety.copy(
            maxLedBrightness = c.safety.maxLedBrightness.coerceIn(0.05f, 1f),
            gamma = c.safety.gamma.coerceIn(1f, 3f), coverLight = c.safety.coverLight.coerceIn(0f, 1f), coverBlue = c.safety.coverBlue.coerceIn(0f, 1f), maxHeadDimmer = c.safety.maxHeadDimmer.coerceIn(0.05f, 1f),
            maxMinutes = c.safety.maxMinutes.coerceIn(1, 60),
        ),
        userScenes = c.userScenes.take(MAX_USER_SCENES),
        userShows = c.userShows.take(UserShow.MAX).map { it.clean() },
        // version 1 shipped a gate of -52 dB, too high for a phone microphone: normal-volume music counted as silence
        // the old defaults (584936, then 000000 in 1.8.2) did not pair with the GeoVila fire; its code is 0000
        fireplace = c.fireplace.copy(passkey = when {
            !FireProto.validPasskey(c.fireplace.passkey) || c.fireplace.passkey == FireProto.OTHER_KNOWN_PASSKEY || c.fireplace.passkey == "000000" -> FireProto.DEFAULT_PASSKEY
            else -> c.fireplace.passkey
        }),
        noiseGateDb = if (c.version < 2 && c.noiseGateDb == -52f) -64f else c.noiseGateDb.coerceIn(-80f, -30f),
        version = 11,
    ).let { n ->
        // up to version 5 the heads were set as if hanging, or on the floor but only for the ceiling: the settings nobody
        // changed get the wide movement
        val heads = n.fixtures.filter { n.profile(it.profileId)?.kind == "head" }
        val untouched = heads.isNotEmpty() && heads.all { f -> f.tiltCenterDeg == 135f && (f.onFloor && f.panSpanDeg == 90f && f.tiltSpanDeg == FLOOR_TILT_SPAN ||
            !f.onFloor && f.panSpanDeg == 45f && f.tiltSpanDeg == 30f) }
        // 3.5 had two wide settings that both stopped above the floor
        val wide = heads.isNotEmpty() && heads.all { f -> f.onFloor && f.tiltCenterDeg == 135f && f.panSpanDeg == 180f && (f.tiltSpanDeg == 60f || f.tiltSpanDeg == 75f) }
        // 3.6 went to the floor, but so flat that the light landed metres away
        val flat = c.version == 7 && heads.isNotEmpty() && heads.all { f -> f.onFloor && f.tiltCenterDeg == 135f && f.panSpanDeg == 180f && f.tiltSpanDeg == 112f }
        val moved = if (flat) reachHeads(n, HeadReach.ROOM) else if (c.version >= 7) n else fullLight(if (c.version < 6 && untouched || wide) reachHeads(n, HeadReach.ROOM) else n)
        // nobody goes below the height of the eyes on the word of a manual
        val low = moved.fixtures.any { f -> f.onFloor && moved.profile(f.profileId)?.kind == "head" && f.tiltSpanDeg > EYES_FROM }
        (if (low && !floorReachable(moved)) reachHeads(moved, HeadReach.WALLS) else moved).let { if (c.version < 10) quickerHeads(it) else it }
            .let { if (c.version < 11 && headsAsShipped(it)) chaletHeads(it) else it }          // a guest's phone, where nobody set the heads
    }
}

const val MAX_USER_SCENES = 24

val COLOR_ORDERS = listOf("RGB", "RBG", "GRB", "GBR", "BRG", "BGR")

/**
 * Take the LED mapping from a config.json exported by the Windows app (Setări → Exportă configurația):
 * profile ports, chain order, DATA direction, pixel counts, port universes and the controller address.
 */
fun importWindowsConfig(base: AppConfig, text: String): AppConfig {
    val root = Json.parseToJsonElement(text).jsonObject
    fun JsonObject.i(k: String, d: Int) = this[k]?.jsonPrimitive?.intOrNull ?: d
    fun JsonObject.b(k: String, d: Boolean) = this[k]?.jsonPrimitive?.booleanOrNull ?: d
    fun JsonObject.s(k: String, d: String) = this[k]?.jsonPrimitive?.content ?: d
    val profs = root["profiles"]?.jsonArray?.mapIndexed { i, e ->
        val o = e.jsonObject
        ProfileCfg(
            index = i, enabled = o.b("enabled", true), port = o.i("port", i / 3 + 1), chainPos = o.i("chain_pos", i % 3),
            dataUp = o.b("data_up", true), pixels = o.i("pixels", 28), skip = o.i("skip_pixels", 0),
            brightness = o["brightness"]?.jsonPrimitive?.content?.toFloatOrNull() ?: 1f,
        )
    } ?: base.profiles
    val ports = root["ports"]?.jsonArray?.map { e ->
        val o = e.jsonObject
        PortCfg(o.i("universe", 0), o.i("start_channel", 1), o.i("pixels_per_universe", 170), o.s("color_order", "RGB"))
    } ?: base.ports
    val net = root["network"]?.jsonObject
    val out = root["output"]?.jsonObject
    val led = base.ledNode.copy(
        ip = net?.s("controller_ip", base.ledNode.ip)?.ifBlank { base.ledNode.ip } ?: base.ledNode.ip,
        universesPerPort = net?.i("universes_per_port", base.ledNode.universesPerPort) ?: base.ledNode.universesPerPort,
        fullPackets = net?.b("full_packets", true) ?: true,
    )
    val safety = base.safety.copy(
        maxLedBrightness = out?.get("max_brightness")?.jsonPrimitive?.content?.toFloatOrNull() ?: base.safety.maxLedBrightness,
        powerLimitW = out?.get("power_limit_w")?.jsonPrimitive?.content?.toFloatOrNull() ?: base.safety.powerLimitW,
        gamma = out?.get("gamma")?.jsonPrimitive?.content?.toFloatOrNull() ?: base.safety.gamma,
    )
    return sanitize(base.copy(profiles = profs, ports = ports, ledNode = led, safety = safety))
}
