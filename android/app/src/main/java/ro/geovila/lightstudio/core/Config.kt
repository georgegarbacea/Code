package ro.geovila.lightstudio.core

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
)

@Serializable
data class DmxNodeCfg(
    val ip: String = "",
    val enabled: Boolean = false,
    val universe: Int = 0,
    val fps: Int = 30,
)

@Serializable
data class WheelSlot(val name: String, val dmx: Int, val rgb: Int = 0xFFFFFF)

/** DMX personality of a fixture type. Channel numbers are 1-based, 0 = not present. */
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
)

@Serializable
data class SafetyCfg(
    val maxLedBrightness: Float = 0.85f,
    val powerLimitW: Float = 240f,
    val wattsPerMeter: Float = 15f,
    val gamma: Float = 2.0f,
    val strobeAllowed: Boolean = false,   // admin switch; the live strobe toggle is never persisted as on
    val movingHeadsInChalet: Boolean = false,
)

@Serializable
data class AppConfig(
    val profiles: List<ProfileCfg> = defaultProfiles(),
    val ports: List<PortCfg> = listOf(PortCfg(1), PortCfg(3), PortCfg(5), PortCfg(7)),
    val ledNode: LedNodeCfg = LedNodeCfg(),
    val dmxNode: DmxNodeCfg = DmxNodeCfg(),
    val fixtureProfiles: List<FixtureProfile> = listOf(panther40Profile(), genericDimmerProfile()),
    val fixtures: List<FixtureCfg> = listOf(
        FixtureCfg("Moving Head stânga", "beamz_panther40_11ch", address = 1, side = -1),
        FixtureCfg("Moving Head dreapta", "beamz_panther40_11ch", address = 12, side = 1, invertPan = true),
    ),
    val safety: SafetyCfg = SafetyCfg(),
    val adminPinHash: String = "",        // SHA-256 of the admin PIN; empty = default 1234 must be changed
    val touristMode: Boolean = true,
    val profileLengthCm: Float = 140f,
    val audioSource: String = "mic",      // mic | demo
    val headsWall: String = "opposite",   // wall the moving heads hang on, seen from the LED wall: opposite | left | right
    val fireplace: FireplaceCfg = FireplaceCfg(),
    val noiseGateDb: Float = -64f,
    val guestLink: String = "",           // where guests download the app; empty = the public file on GitHub       // dBFS below which the room counts as silent
    val version: Int = 3,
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
    val fixtures = c.fixtures.map {
        it.copy(
            address = it.address.coerceIn(1, 512), panSpanDeg = it.panSpanDeg.coerceIn(0f, 270f),
            tiltSpanDeg = it.tiltSpanDeg.coerceIn(0f, 135f), maxDimmer = it.maxDimmer.coerceIn(0f, 1f),
        )
    }
    val profilesList = if (c.fixtureProfiles.isEmpty()) listOf(panther40Profile()) else c.fixtureProfiles
    return c.copy(
        profiles = profs, ports = ports, fixtures = fixtures, fixtureProfiles = profilesList,
        ledNode = c.ledNode.copy(fps = c.ledNode.fps.coerceIn(5, 44), universesPerPort = c.ledNode.universesPerPort.coerceIn(0, 16)),
        dmxNode = c.dmxNode.copy(fps = c.dmxNode.fps.coerceIn(5, 40), universe = c.dmxNode.universe.coerceIn(0, 32767)),
        safety = c.safety.copy(
            maxLedBrightness = c.safety.maxLedBrightness.coerceIn(0.05f, 1f),
            gamma = c.safety.gamma.coerceIn(1f, 3f),
        ),
        // version 1 shipped a gate of -52 dB, too high for a phone microphone: normal-volume music counted as silence
        // the old defaults (584936, then 000000 in 1.8.2) did not pair with the GeoVila fire; its code is 0000
        fireplace = c.fireplace.copy(passkey = when {
            !FireProto.validPasskey(c.fireplace.passkey) || c.fireplace.passkey == FireProto.OTHER_KNOWN_PASSKEY || c.fireplace.passkey == "000000" -> FireProto.DEFAULT_PASSKEY
            else -> c.fireplace.passkey
        }),
        noiseGateDb = if (c.version < 2 && c.noiseGateDb == -52f) -64f else c.noiseGateDb.coerceIn(-80f, -30f),
        version = 3,
    )
}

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
