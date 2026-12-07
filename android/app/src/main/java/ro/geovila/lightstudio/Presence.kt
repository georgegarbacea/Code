package ro.geovila.lightstudio

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * One phone at a time drives the lights. Every phone running the show says so on the chalet Wi-Fi once a
 * second (a tiny UDP broadcast on its own port, ignored by the Art-Net devices); the phone whose START is the
 * most recent wins and the other one quietly stops (without a blackout, so the lights never blink).
 * Phones that only show the app see who is in control and can take it over with START.
 */
class Presence(context: Context, private val myId: String, private val myName: String) {
    data class Peer(val id: String, val name: String, val startedAt: Long, val live: Boolean, val seenAt: Long)

    private val app = context.applicationContext
    private val peers = ConcurrentHashMap<String, Peer>()
    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var running = false
    private var lock: WifiManager.MulticastLock? = null
    private var broadcast: InetAddress? = null
    private var lastOpen = 0L

    fun start() {
        if (running) return
        running = true
        try { lock = (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("geovila-presence").apply { setReferenceCounted(false); acquire() } } catch (_: Exception) {}
        Thread({ receiveLoop() }, "presence").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        try { lock?.release() } catch (_: Exception) {}
    }

    /** Opens the socket on the Wi-Fi network (never mobile data) and works out its broadcast address. */
    @Synchronized private fun open(): DatagramSocket? {
        socket?.let { if (!it.isClosed) return it }
        val now = System.currentTimeMillis()
        if (now - lastOpen < 2000) return null
        lastOpen = now
        return try {
            val cm = app.getSystemService(ConnectivityManager::class.java)
            val net = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } ?: return null
            val s = DatagramSocket(null).apply { reuseAddress = true; broadcast = true; soTimeout = 700 }
            s.bind(InetSocketAddress(PORT))
            net.bindSocket(s)
            broadcast = cm.getLinkProperties(net)?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.let { la ->
                val b = la.address.address; val p = la.prefixLength
                val ip = ((b[0].toInt() and 255) shl 24) or ((b[1].toInt() and 255) shl 16) or ((b[2].toInt() and 255) shl 8) or (b[3].toInt() and 255)
                val bc = ip or (if (p == 0) -1 else (-1 shl (32 - p))).inv()
                InetAddress.getByAddress(byteArrayOf((bc ushr 24).toByte(), (bc ushr 16).toByte(), (bc ushr 8).toByte(), bc.toByte()))
            } ?: InetAddress.getByAddress(byteArrayOf(-1, -1, -1, -1))
            socket = s
            s
        } catch (_: Exception) { null }
    }

    /** Called about once a second from a worker thread. */
    fun announce(live: Boolean, startedAt: Long) {
        val s = open() ?: return
        val msg = encode(myId, myName, startedAt, live)
        val to = listOfNotNull(broadcast, InetAddress.getByAddress(byteArrayOf(-1, -1, -1, -1))).distinct()
        for (a in to) try { s.send(DatagramPacket(msg, msg.size, a, PORT)) } catch (_: Exception) {}
    }

    /** The other phone that drives the lights right now, if any. */
    fun liveOther(): Peer? {
        val now = System.currentTimeMillis()
        return peers.values.filter { it.live && now - it.seenAt < 3500 }.maxByOrNull { it.startedAt }
    }

    private fun receiveLoop() {
        val buf = ByteArray(512)
        while (running) {
            val s = socket ?: open()
            if (s == null) { try { Thread.sleep(1000) } catch (_: InterruptedException) {}; continue }
            try {
                val dp = DatagramPacket(buf, buf.size)
                s.receive(dp)
                val p = decode(buf, dp.length, System.currentTimeMillis()) ?: continue
                if (p.id != myId) peers[p.id] = p
            } catch (_: java.net.SocketTimeoutException) {
            } catch (_: Exception) { try { socket?.close() } catch (_: Exception) {}; socket = null }
        }
    }

    companion object {
        const val PORT = 6467
        private const val TAG = "GEOVILA1"

        fun encode(id: String, name: String, startedAt: Long, live: Boolean): ByteArray =
            listOf(TAG, id, name.replace('|', ' ').take(40), startedAt.toString(), if (live) "1" else "0").joinToString("|").toByteArray()

        fun decode(buf: ByteArray, len: Int, now: Long): Peer? {
            val f = String(buf, 0, len).split('|')
            if (f.size < 5 || f[0] != TAG || f[1].isBlank()) return null
            return Peer(f[1], f[2], f[3].toLongOrNull() ?: return null, f[4] == "1", now)
        }

        /** Should the phone that started at [mine] give way to the one that started at [theirs]? (ties: by id) */
        fun yields(mine: Long, myId: String, theirs: Long, theirId: String): Boolean =
            theirs > mine || (theirs == mine && theirId > myId)
    }
}
