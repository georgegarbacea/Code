package ro.geovila.lightstudio.core

import kotlinx.serialization.Serializable

/**
 * Dimplex Opti-myst Cassette 400/600 LED (CAS400LNH / CAS600LNH – the generation with the Bluetooth
 * display remote and the crackling sound).
 *
 * The fire has no public API. The protocol below was reverse-engineered and published (MIT) by
 * Ruben Lammerink: https://github.com/Lammerink/dimplex-optimyst-ble (docs/PROTOCOL.md).
 * In short: BLE, LE legacy pairing with a fixed 6-digit passkey (MITM), then plain one-byte
 * registers addressed by attribute handle. The fire accepts ONE connection at a time, so while the
 * phone is connected the original remote shows "NO PROD".
 */
@Serializable
data class FireplaceCfg(
    val enabled: Boolean = true,
    val address: String = "",            // BLE address, filled in by the first search
    val name: String = "",               // advertised name, e.g. FI1234<Dimplex>
    val passkey: String = FireProto.DEFAULT_PASSKEY,
    val guests: Boolean = true,          // guests may use the fireplace controls
)

object FireProto {
    /**
     * The GeoVila fire (FI0190, CAS400LNH) paired with "0000" typed in the system dialog. The code is handed to
     * Android exactly as typed (no zero padding): that is what the system dialog does, and the stack turns
     * the typed digits into the passkey.
     */
    const val DEFAULT_PASSKEY = "0000"
    /** Code published by the protocol's author for his unit; an earlier default here. */
    const val OTHER_KNOWN_PASSKEY = "584936"
    const val NAME_MATCH = "Dimplex"                                   // advertised as FI####<Dimplex>
    const val SERVICE = "00060000-f8ce-11e4-abf4-0002a5d5c51c"
    const val LEVELS = 6

    // attribute (value) handles of the registers
    const val H_CLOCK = 0x0012        // clock / session handshake
    const val H_POWER = 0x0040        // byte 0: 00 = off, 06 = on · byte 1: low-water latch
    const val H_LEVEL = 0x0042        // flame level 1..6
    const val H_VOLUME = 0x0076       // crackling sound 0 (off)..6
    const val H_SESSION = 0x0087
    /** 16-bit characteristic UUIDs of the same registers (fallback when a stack hides the handles). */
    val UUID16: Map<Int, Int> = mapOf(H_POWER to 0x4008, H_LEVEL to 0x4009, H_VOLUME to 0x4010, H_CLOCK to 0x0106)
    val HANDLES: List<Int> = listOf(H_CLOCK, H_POWER, H_LEVEL, H_VOLUME, H_SESSION)

    class Write(val handle: Int, val data: ByteArray, val pauseMs: Long = 0)

    /** What the remote sends after pairing, before any command. */
    val SESSION_INIT: List<Write> = listOf(
        Write(H_CLOCK, byteArrayOf(0x14, 0x13, 0x01, 0x01, 0x00, 0x0a, 0x01, 0x07)),
        Write(H_SESSION, byteArrayOf(0x01, 0x01, 0x00), pauseMs = 120),
        Write(H_SESSION, byteArrayOf(0x00, 0x00, 0x00)),
    )

    fun power(on: Boolean) = Write(H_POWER, byteArrayOf(if (on) 0x06 else 0x00))
    /** The level has its own register: writing it into the power register does not work. */
    fun level(n: Int) = Write(H_LEVEL, byteArrayOf(n.coerceIn(1, LEVELS).toByte()))
    fun volume(n: Int) = Write(H_VOLUME, byteArrayOf(n.coerceIn(0, LEVELS).toByte()))

    fun isOn(v: ByteArray): Boolean? = v.getOrNull(0)?.let { it.toInt() != 0 }
    fun lowWater(v: ByteArray): Boolean = (v.getOrNull(1)?.toInt() ?: 0) != 0
    fun byte0(v: ByteArray): Int? = v.getOrNull(0)?.let { it.toInt() and 0xFF }

    /** A BLE passkey is a number 0–999999; "0000" and "000000" are the same code. */
    fun validPasskey(s: String) = s.length in 1..6 && s.all { it in '0'..'9' }
    fun normPasskey(s: String) = s.padStart(6, '0')
    fun looksLikeFireplace(name: String?) = name != null && name.contains(NAME_MATCH, ignoreCase = true)
    fun validAddress(s: String) = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(s)
}

enum class FireLink { IDLE, SEARCHING, CONNECTING, PAIRING, READY, ERROR }

/** What the app knows about the fireplace (last values read from it). */
data class FireState(
    val link: FireLink = FireLink.IDLE,
    val on: Boolean? = null,             // null = not read yet
    val level: Int = 0,                  // 1..6, 0 = unknown
    val volume: Int = -1,                // 0..6, -1 = unknown
    val lowWater: Boolean = false,
    val message: String = "",
    val busy: Boolean = false,           // a command is on its way
)
