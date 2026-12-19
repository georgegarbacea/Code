package ro.geovila.lightstudio.core

/** Art-Net 4 packets (ArtDmx, ArtPoll, ArtPollReply) – same wire format as the Windows app. */
object ArtNet {
    const val PORT = 6454
    const val OP_POLL = 0x2000
    const val OP_POLL_REPLY = 0x2100
    const val OP_DMX = 0x5000
    const val OP_SYNC = 0x5200
    private val ID = byteArrayOf('A'.code.toByte(), 'r'.code.toByte(), 't'.code.toByte(), '-'.code.toByte(),
        'N'.code.toByte(), 'e'.code.toByte(), 't'.code.toByte(), 0)

    fun dmx(universe: Int, data: ByteArray, sequence: Int = 0): ByteArray {
        var n = data.size
        if (n % 2 == 1) n++
        n = n.coerceIn(2, 512)
        val p = ByteArray(18 + n)
        ID.copyInto(p)
        p[8] = (OP_DMX and 0xFF).toByte(); p[9] = (OP_DMX shr 8).toByte()
        p[10] = 0; p[11] = 14
        p[12] = sequence.toByte(); p[13] = 0
        p[14] = (universe and 0xFF).toByte(); p[15] = ((universe shr 8) and 0x7F).toByte()
        p[16] = (n shr 8).toByte(); p[17] = (n and 0xFF).toByte()
        data.copyInto(p, 18, 0, minOf(data.size, n))
        return p
    }

    /** ArtSync: nodes that support it show the universes of a frame all at once; the rest ignore it. */
    fun sync(): ByteArray {
        val p = ByteArray(14)
        ID.copyInto(p)
        p[8] = (OP_SYNC and 0xFF).toByte(); p[9] = (OP_SYNC shr 8).toByte()
        p[10] = 0; p[11] = 14
        return p
    }

    fun poll(): ByteArray {
        val p = ByteArray(14)
        ID.copyInto(p)
        p[8] = (OP_POLL and 0xFF).toByte(); p[9] = (OP_POLL shr 8).toByte()
        p[10] = 0; p[11] = 14; p[12] = 0; p[13] = 0x10
        return p
    }

    fun opcode(p: ByteArray, len: Int = p.size): Int {
        if (len < 10) return -1
        for (i in 0 until 8) if (p[i] != ID[i]) return -1
        return (p[8].toInt() and 0xFF) or ((p[9].toInt() and 0xFF) shl 8)
    }

    data class Node(
        val ip: String, val shortName: String, val longName: String, val numPorts: Int,
        val universes: List<Int>, val bindIndex: Int, val seenAt: Long,
        /** the address written inside the reply, when it is not the one the reply came from */
        val reportedIp: String = "",
        /** NodeReport: the controller's own status text */
        val report: String = "",
        /** GoodOutput per port: bit 7 = the node says it is putting out Art-Net data on that port */
        val goodOutput: List<Int> = emptyList(),
    ) {
        val outputting: Boolean get() = goodOutput.any { it and 0x80 != 0 }
        /** SP801E answers with one reply per group of 4 universes: keep the groups apart. */
        val key: String get() = "$ip#$bindIndex#${universes.minOrNull() ?: -1}"
        val looksLikeSp801e: Boolean get() = (shortName + longName).uppercase().let { "SP80" in it || "BANLANX" in it }
    }

    fun parseReply(p: ByteArray, len: Int, srcIp: String, now: Long): Node? {
        if (opcode(p, len) != OP_POLL_REPLY || len < 197) return null
        fun cstr(from: Int, n: Int): String {
            var end = from
            while (end < from + n && p[end].toInt() != 0) end++
            return String(p, from, end - from, Charsets.ISO_8859_1).trim()
        }
        // the address the reply came from is the one that answers; the one written inside can be stale
        val inside = (10..13).joinToString(".") { (p[it].toInt() and 0xFF).toString() }
        val ip = srcIp.ifBlank { inside }
        val reported = if (inside != ip && inside != "0.0.0.0") inside else ""
        val net = p[18].toInt() and 0x7F
        val sub = p[19].toInt() and 0x0F
        val ports = minOf(4, p[173].toInt() and 0xFF)
        val unis = (0 until ports).map { (net shl 8) or (sub shl 4) or (p[190 + it].toInt() and 0x0F) }
        val bind = if (len > 211) p[211].toInt() and 0xFF else 0
        val good = (0 until ports).map { p[182 + it].toInt() and 0xFF }
        return Node(ip, cstr(26, 18), cstr(44, 64), ports, unis, bind, now, reported, cstr(108, 64), good)
    }

    /**
     * Where the LED controller is now, when it no longer answers at [configured]: the address of the only SP801E that
     * answers elsewhere (never the DMX node), or null when there is none or more than one.
     */
    fun ledController(nodes: Collection<Node>, configured: String, dmxIp: String): String? {
        if (nodes.any { it.ip == configured }) return null
        val ips = nodes.filter { it.looksLikeSp801e && it.ip != dmxIp }.map { it.ip }.distinct()
        return ips.singleOrNull()
    }

    /**
     * Universe layout the controller reports (merged over all recent reply groups):
     * first universe and universes per port, or null while the picture is incomplete.
     */
    fun layout(nodes: Collection<Node>, ip: String): Pair<Int, Int>? {
        val unis = nodes.filter { it.ip == ip }.flatMap { it.universes }.distinct().sorted()
        if (unis.isEmpty() || unis.size % 4 != 0 || unis.last() - unis.first() + 1 != unis.size) return null
        return unis.first() to unis.size / 4
    }
}
