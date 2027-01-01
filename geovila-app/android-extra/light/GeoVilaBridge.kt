package ro.geovila.lightstudio

import android.content.Context
import android.content.Intent

/** What the GeoVila app needs from Light Studio (this file is added when Light Studio is built into it; see Embed there). */
object GeoVilaBridge {
    @JvmStatic fun status(context: Context): String = Embed.status(context).toString()
    @JvmStatic fun frame(): String = Embed.frame().toString()
    @JvmStatic fun run(context: Context, what: String, value: String): Boolean = Embed.run(context, what, value)
    @JvmStatic fun intent(context: Context, page: String?, start: Boolean): Intent = Embed.intent(context, page, start)
}
