package ro.geovila.lightstudio

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * A very small web server for the remote in the browser, so an iPhone can work the lights without installing anything.
 * It listens only on the Wi-Fi address of this phone, and only while the show runs.  It knows four requests: the page, what
 * can be chosen, how things stand, and one change.  Nothing about the settings, the network or the PIN goes through here.
 *
 * A change needs a header of our own, which a page from another site cannot send, and the address has to be ours.
 */
class RemoteServer(
    private val address: () -> InetAddress?, private val page: () -> String, private val catalogue: () -> String,
    private val state: () -> String, private val act: (String, String) -> Boolean, private val onAddress: (String?) -> Unit,
) {
    @Volatile private var running = false
    @Volatile private var socket: ServerSocket? = null
    private val workers = ThreadPoolExecutor(12, 12, 20, TimeUnit.SECONDS, ArrayBlockingQueue(40)).apply { allowCoreThreadTimeOut(true) }

    fun start() { if (running) return; running = true; Thread({ listen() }, "remote").apply { isDaemon = true; start() } }

    fun stop() { running = false; close(); workers.shutdownNow() }

    private fun close() { try { socket?.close() } catch (_: Exception) {}; if (socket != null) onAddress(null); socket = null }

    private fun listen() {
        var looked = 0L
        while (running) {
            try {
                val now = System.nanoTime() / 1_000_000L
                if (socket == null || now - looked > 3000L) {          // the phone may have moved to another address
                    looked = now
                    val here = address()
                    if (here == null || socket != null && socket?.inetAddress != here) close()
                    if (here == null) { Thread.sleep(1500); continue }
                    if (socket == null) open(here)
                }
                val c = (socket ?: continue).accept()
                try { workers.execute { serve(c) } } catch (_: RejectedExecutionException) { c.close() }
            } catch (_: SocketTimeoutException) {
            } catch (_: InterruptedException) { return
            } catch (_: Exception) { close(); if (running) try { Thread.sleep(1000) } catch (_: InterruptedException) { return } }
        }
    }

    private fun open(here: InetAddress) {
        for (port in PORT until PORT + 5) {
            val s = ServerSocket()
            try {
                s.reuseAddress = true; s.soTimeout = 1500; s.bind(InetSocketAddress(here, port), 32)
                socket = s
                if (!running) { close(); return }
                onAddress("http://${here.hostAddress}:$port"); return
            } catch (e: IOException) { s.close(); if (port == PORT + 4) throw e }
        }
    }

    private fun serve(c: Socket) = c.use {
        try {
            c.soTimeout = 1500
            val head = readHead(c) ?: return@use
            val lines = head.split("\r\n"); val first = lines[0].split(' ')
            if (first.size < 3) return@use
            val headers = lines.drop(1).mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it).trim().lowercase() to l.substring(it + 1).trim() } }.toMap()
            val path = first[1].substringBefore('?'); val method = first[0]
            val ours = headers["host"].orEmpty().substringBeforeLast(':') == c.localAddress.hostAddress
            when {
                !ours -> answer(c, 403, "text/plain", "")
                method == "GET" && path == "/" -> answer(c, 200, "text/html", page())
                method == "GET" && path == "/c" -> answer(c, 200, "application/json", catalogue())
                method == "GET" && path == "/s" -> answer(c, 200, "application/json", state())
                method == "POST" && path == "/do" -> {
                    val q = first[1].substringAfter('?', "").split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
                    val ok = headers["x-geovila"] == "1" && act(q["a"].orEmpty(), q["v"].orEmpty())
                    answer(c, if (ok) 200 else 400, "text/plain", "")
                }
                else -> answer(c, 404, "text/plain", "")
            }
        } catch (_: Exception) {}          // a phone that left in the middle
    }

    /** The first lines of a request; null when they do not come, or are longer than any of ours. */
    private fun readHead(c: Socket): String? {
        val i = c.getInputStream(); val b = ByteArray(8192); var n = 0; val until = System.nanoTime() + 5_000_000_000L
        while (n < b.size && System.nanoTime() < until) {
            val k = i.read(b, n, b.size - n); if (k < 0) return null
            n += k
            val s = String(b, 0, n, Charsets.ISO_8859_1); val end = s.indexOf("\r\n\r\n")
            if (end >= 0) return s.substring(0, end)
        }
        return null
    }

    private fun answer(c: Socket, code: Int, type: String, text: String) {
        val body = text.toByteArray(); val o = c.getOutputStream()
        o.write(("HTTP/1.1 $code ${if (code == 200) "OK" else "No"}\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n").toByteArray())
        o.write(body); o.flush()
    }

    companion object { const val PORT = 8080 }
}
