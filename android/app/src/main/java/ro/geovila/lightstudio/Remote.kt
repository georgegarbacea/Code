package ro.geovila.lightstudio

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import ro.geovila.lightstudio.core.Duos
import ro.geovila.lightstudio.core.ELEGANT
import ro.geovila.lightstudio.core.Mode
import ro.geovila.lightstudio.core.Palette
import ro.geovila.lightstudio.core.ShowState
import ro.geovila.lightstudio.ui.GUEST_CHOICES
import ro.geovila.lightstudio.ui.GuestChoice
import java.net.Inet4Address
import java.net.InetAddress

/**
 * What the remote in the browser may do: the atmospheres of the guests, the colours, how bright, day or night, off and on.
 * Never the settings, and never the fast flashes of "La maxim": those are asked about on the phone itself.
 */
object Remote {
    /** Where the page is now, for the code on the screen; null while it does not run. */
    val url = MutableStateFlow<String?>(null)
    private var server: RemoteServer? = null

    class Item(val id: String, val party: Boolean, val c: GuestChoice)
    val ITEMS: List<Item> = run {
        val quiet = GUEST_CHOICES.take(5).mapIndexed { i, c -> Item("q$i", false, c) }
        val sync = GuestChoice("Super Sync", "Panouri și capete pe ritmul muzicii", listOf("electric", "purpledream", "emerald"),
            { it.mode == Mode.DJ && it.duo == Duos.SYNC2 }, { Duos.byId(Duos.SYNC2)!!.apply(it).copy(noMusic = false, blackout = false, syncMax = false) })
        val fine = GuestChoice("Petrecere elegantă", "Vie, dar odihnitoare, pentru ore întregi", listOf("purpledream", "liquidgold"),
            { it.mode == Mode.PARTY && it.partyStyle == ELEGANT }, { it.copy(mode = Mode.PARTY, partyStyle = ELEGANT, partyPalette = "auto", headFx = "auto", choreo = "auto", blackout = false) })
        quiet + Item("sync", true, sync) + Item("fine", true, fine) + GUEST_CHOICES.drop(5).mapIndexed { i, c -> Item("p$i", true, c) }
    }

    @Synchronized fun run(app: Context, on: Boolean) {
        if (on && server == null) server = RemoteServer({ wifi(app) }, { app.assets.open("remote.html").use { it.readBytes().decodeToString() } }, ::catalogue, ::now, ::act) { url.value = it }.also { it.start() }
        else if (!on) { server?.stop(); server = null; url.value = null }
    }

    /** The address of this phone on the Wi-Fi, never the one of the mobile data. */
    private fun wifi(app: Context): InetAddress? = try {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
            ?.let { cm.getLinkProperties(it) }?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address
    } catch (_: Exception) { null }

    private fun css(p: Palette): List<String> = List(5) { k -> val c = p.rgb((k + 0.5f) / 5f); val m = maxOf(c[0], c[1], c[2], 0.45f); "#%02x%02x%02x".format((c[0] / m * 255).toInt(), (c[1] / m * 255).toInt(), (c[2] / m * 255).toInt()) }

    internal fun catalogue(): String = buildJsonObject {
        putJsonArray("choices") { for (i in ITEMS) addJsonObject {
            put("id", i.id); put("party", i.party); put("name", i.c.name); put("hint", i.c.hint)
            putJsonArray("colours") { i.c.palettes.flatMap { css(Palette.byId(it)) }.forEach { add(it) } }
        } }
        putJsonArray("palettes") {
            addJsonObject { put("id", "auto"); put("name", "Automat"); putJsonArray("colours") { add("#2A2F42"); add("#4A5068"); add("#2A2F42") } }
            for (id in Palette.PREMIUM) addJsonObject { val p = Palette.byId(id); put("id", id); put("name", p.name); putJsonArray("colours") { css(p).forEach { add(it) } } }
        }
    }.toString()

    /** Super Sync picks its own colours, so there is nothing to choose there. */
    private fun colours(s: ShowState) = s.mode == Mode.PARTY

    internal fun now(): String {
        val s = ShowController.state.value; val l = ShowController.status.value; val cfg = ShowController.config.value; val nap = ShowController.sleep.value
        val deaf = (s.mode == Mode.PARTY || s.mode == Mode.DJ) && s.source == "mic" && !ShowController.hasMicPermission()
        val lost = cfg.ledNode.enabled && !l.ledOnline
        return buildJsonObject {
            put("on", ITEMS.firstOrNull { it.c.on(s) }?.id ?: ""); put("out", s.blackout); put("bright", (s.brightness * 100).toInt()); put("day", s.day)
            put("colours", colours(s)); put("pal", s.partyPalette)
            put("sleep", nap?.let { (it.leftS(System.currentTimeMillis()) + 59) / 60 } ?: -1); put("nap", nap?.minutes ?: 0)
            put("warn", !s.blackout && (lost || deaf))
            put("text", when { s.blackout -> "Luminile sunt stinse."; lost -> "Caut luminile…"; deaf -> "Luminile nu aud muzica. Spune-i gazdei să permită microfonul."; else -> "Alege atmosfera. Se schimbă imediat." })
        }.toString()
    }

    /** One change from the page; false when it is not one of ours.  Everything is done on the main thread, as if touched on this phone. */
    internal fun act(a: String, v: String): Boolean {
        val n = v.toIntOrNull()
        val todo: () -> Unit = when (a) {
            "mode" -> { val i = ITEMS.firstOrNull { it.id == v } ?: return false; { ShowController.setState { s -> i.c.apply(s).copy(strobe = false, syncMax = false) } } }
            "pal" -> { if (v != "auto" && v !in Palette.PREMIUM) return false; { ShowController.setState { if (it.mode == Mode.PARTY) it.copy(partyPalette = v) else it } } }
            "bright" -> { val b = (n ?: return false).coerceIn(10, 100) / 100f; { ShowController.setState { it.copy(brightness = b) } } }
            "day" -> { { ShowController.setState { it.copy(day = n == 1) } } }
            "out" -> { { ShowController.blackout(n == 1) } }
            "sleep" -> { if (n == null || n !in 0..180) return false; { ShowController.sleepIn(n) } }
            else -> return false
        }
        Handler(Looper.getMainLooper()).post { if (ShowController.live) todo() }
        return true
    }
}
