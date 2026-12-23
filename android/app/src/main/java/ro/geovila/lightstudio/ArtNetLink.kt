package ro.geovila.lightstudio

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import ro.geovila.lightstudio.core.ArtNet
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

/**
 * What waits to be sent.  A picture of the wall takes several packets: they go in together and come out together, so the
 * bars never show half of one picture and half of the next.
 */
internal class Outbox {
    class Out(val ip: String, val universe: Int, val data: ByteArray)
    private val lock = Object()
    private val waiting = LinkedHashMap<Long, Out>()

    fun put(ip: String, universes: IntArray, data: Array<ByteArray>) = synchronized(lock) {
        for (i in data.indices) waiting[(ip.hashCode().toLong() shl 16) or universes[i].toLong()] = Out(ip, universes[i], data[i].copyOf())
        lock.notify()
    }
    /** Everything that waits, or nothing after [ms]. */
    fun take(ms: Long): List<Out> = synchronized(lock) {
        if (waiting.isEmpty()) try { lock.wait(ms) } catch (_: InterruptedException) {}
        waiting.values.toList().also { waiting.clear() }
    }
    fun clear() = synchronized(lock) { waiting.clear(); lock.notifyAll() }
}

/**
 * Art-Net over the phone's Wi-Fi: one UDP socket bound to the Wi-Fi network (so packets never leave
 * through mobile data, even when the Wi-Fi has no internet), unicast ArtDmx to the LED controller and
 * to the Art-Net–DMX node, ArtPoll discovery, automatic re-binding when the Wi-Fi comes back.
 */
class ArtNetLink(context: Context) {
    private val app = context.applicationContext
    private val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifi = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var network: Network? = null
    @Volatile private var running = false
    private var rxThread: Thread? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val seq = ConcurrentHashMap<Long, Int>()
    private val addrCache = ConcurrentHashMap<String, InetAddress>()
    // frames are handed to a sender thread, so a slow Wi-Fi send never stalls the show (or the picture on screen)
    private val outbox = Outbox()
    private var txThread: Thread? = null
    val nodes = ConcurrentHashMap<String, ArtNet.Node>()
    @Volatile var wifiConnected = false; private set
    @Volatile var localIp = ""; private set
    @Volatile var broadcastIp = "255.255.255.255"; private set
    @Volatile var lastError = ""; private set
    /** after each batch that went to this address, an ArtSync follows (empty: none) */
    @Volatile var syncIp = ""
    @Volatile var packetsSent = 0L; private set
    @Volatile var sendErrors = 0L; private set
    private var lastPoll = 0L
    @Volatile private var errRun = 0
    private var lastReopen = 0L

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { network = n; wifiConnected = true; reopen() }
        override fun onLost(n: Network) { if (n == network) { network = null; wifiConnected = false; closeSocket() } }
        override fun onLinkPropertiesChanged(n: Network, lp: android.net.LinkProperties) {
            for (la in lp.linkAddresses) {
                val a = la.address
                if (a is Inet4Address) {
                    localIp = a.hostAddress ?: ""
                    val ip = a.address; val prefix = la.prefixLength
                    val mask = if (prefix == 0) 0 else (-1 shl (32 - prefix))
                    val ipInt = ((ip[0].toInt() and 255) shl 24) or ((ip[1].toInt() and 255) shl 16) or ((ip[2].toInt() and 255) shl 8) or (ip[3].toInt() and 255)
                    val b = ipInt or mask.inv()
                    broadcastIp = "${b ushr 24 and 255}.${b ushr 16 and 255}.${b ushr 8 and 255}.${b and 255}"
                }
            }
        }
    }

    fun start() {
        if (running) return
        running = true
        multicastLock = wifi.createMulticastLock("geovila-artnet").apply { setReferenceCounted(false); acquire() }
        val rq = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        try { cm.registerNetworkCallback(rq, callback) } catch (e: Exception) { lastError = "Rețea: ${e.message}" }
        rxThread = Thread({ receiveLoop() }, "artnet-rx").apply { isDaemon = true; start() }
        txThread = Thread({ sendLoop() }, "artnet-tx").apply { isDaemon = true; priority = Thread.MAX_PRIORITY - 1; start() }
    }

    /** Queue a whole picture for sending; a newer one replaces what has not been sent yet. */
    fun queueFrame(ip: String, universes: IntArray, data: Array<ByteArray>) = outbox.put(ip, universes, data)

    fun dropQueued() = outbox.clear()

    private fun sendLoop() {
        while (running) {
            val batch = outbox.take(500)
            for (o in batch) sendDmx(o.ip, o.universe, o.data)
            val sip = syncIp
            if (sip.isNotEmpty() && batch.any { it.ip == sip }) sendSync(sip)
            // a socket that only fails (the Wi-Fi or the controller went away and came back) is opened afresh
            if (errRun > 30 && network != null && System.currentTimeMillis() - lastReopen > 3000) { lastReopen = System.currentTimeMillis(); errRun = 0; reopen() }
        }
    }

    fun stop() {
        running = false
        try { cm.unregisterNetworkCallback(callback) } catch (_: Exception) {}
        closeSocket()
        try { multicastLock?.release() } catch (_: Exception) {}
        rxThread = null
        outbox.clear()
        txThread = null
        wifiConnected = false
    }

    @Synchronized private fun reopen() {
        closeSocket()
        try {
            val s = DatagramSocket(null)
            s.reuseAddress = true
            s.broadcast = true
            try { s.bind(InetSocketAddress(ArtNet.PORT)) } catch (e: Exception) { s.bind(InetSocketAddress(0)) }
            network?.bindSocket(s)
            s.soTimeout = 500
            socket = s
            lastError = ""
        } catch (e: Exception) { lastError = "Nu pot deschide socketul UDP: ${e.message}"; socket = null }
    }

    @Synchronized private fun closeSocket() { try { socket?.close() } catch (_: Exception) {}; socket = null }

    private fun addr(ip: String): InetAddress? = addrCache.getOrPut(ip) {
        // literal IPv4 only: never a DNS lookup on the show thread
        val parts = ip.trim().split(".")
        if (parts.size != 4) return null
        val b = ByteArray(4)
        for (i in 0..3) b[i] = (parts[i].toIntOrNull()?.takeIf { it in 0..255 } ?: return null).toByte()
        InetAddress.getByAddress(b)
    }

    /** Send one ArtDmx packet; returns false when the link is down (the caller keeps going and retries). */
    fun sendDmx(ip: String, universe: Int, data: ByteArray): Boolean {
        val s = socket ?: return false
        val a = addr(ip) ?: return false
        val key = (a.hashCode().toLong() shl 16) or universe.toLong()
        val q = (seq[key] ?: 0) % 255 + 1
        seq[key] = q
        val pkt = ArtNet.dmx(universe, data, q)
        return try { s.send(DatagramPacket(pkt, pkt.size, a, ArtNet.PORT)); packetsSent++; errRun = 0; true }
        catch (e: Exception) { sendErrors++; errRun++; lastError = "Trimitere: ${e.message}"; false }
    }

    fun sendSync(ip: String) {
        val s = socket ?: return
        val a = addr(ip) ?: return
        val p = ArtNet.sync()
        try { s.send(DatagramPacket(p, p.size, a, ArtNet.PORT)) } catch (_: Exception) {}
    }

    /** The node at [ip] was away and is back (a restart): start its packet numbering and its address afresh. */
    fun resetPeer(ip: String) { seq.clear(); addrCache.remove(ip); lastError = "" }

    /** ArtPoll sent only to [ip]: does a packet addressed straight to the node reach it? */
    fun pollDirect(ip: String) {
        val s = socket ?: return
        val a = addr(ip) ?: return
        val p = ArtNet.poll()
        try { s.send(DatagramPacket(p, p.size, a, ArtNet.PORT)) } catch (_: Exception) {}
    }

    /** ArtPoll to the broadcast address and directly to the known nodes. */
    fun poll(vararg ips: String) {
        val s = socket ?: return
        val p = ArtNet.poll()
        for (ip in listOf(broadcastIp, "255.255.255.255") + ips.filter { it.isNotBlank() }) {
            val a = addr(ip) ?: continue
            try { s.send(DatagramPacket(p, p.size, a, ArtNet.PORT)) } catch (_: Exception) {}
        }
        lastPoll = System.currentTimeMillis()
    }

    fun pollIfDue(intervalMs: Long, vararg ips: String) { if (System.currentTimeMillis() - lastPoll > intervalMs) poll(*ips) }

    fun online(ip: String, withinMs: Long = 16000): Boolean {
        val now = System.currentTimeMillis()
        return ip.isNotBlank() && nodes.values.any { it.ip == ip && now - it.seenAt < withinMs }
    }

    /** Milliseconds since the node at [ip] last answered an ArtPoll, or null if it never did. */
    fun lastSeenMs(ip: String): Long? = nodes.values.filter { it.ip == ip }.maxOfOrNull { it.seenAt }?.let { System.currentTimeMillis() - it }

    /** Can a TCP connection be opened to [ip]:[port] over the Wi-Fi (the web setup page of a node, for instance)? */
    fun tcpReachable(ip: String, port: Int, timeoutMs: Int): Boolean {
        val n = network ?: return false
        val a = addr(ip) ?: return false
        return try { n.socketFactory.createSocket().use { it.connect(InetSocketAddress(a, port), timeoutMs); true } } catch (_: Exception) { false }
    }

    fun recentNodes(withinMs: Long = 20000): List<ArtNet.Node> {
        val now = System.currentTimeMillis()
        return nodes.values.filter { now - it.seenAt < withinMs }
    }

    private fun receiveLoop() {
        val buf = ByteArray(1024)
        while (running) {
            val s = socket
            if (s == null) { Thread.sleep(300); if (running && network != null) reopen(); continue }
            try {
                val dp = DatagramPacket(buf, buf.size)
                s.receive(dp)
                val node = ArtNet.parseReply(buf, dp.length, dp.address.hostAddress ?: "", System.currentTimeMillis())
                if (node != null) nodes[node.key] = node
            } catch (_: java.net.SocketTimeoutException) {
            } catch (_: Exception) { if (running) Thread.sleep(200) }
        }
    }
}
