package ro.geovila.lightstudio

import android.content.Context
import android.content.Intent
import ro.geovila.lightstudio.ui.MainActivity

/** What the GeoVila app needs from Light Studio (this file is added when Light Studio is built into it). */
object GeoVilaBridge {
    @JvmStatic fun live(): Boolean = ShowController.live
    @JvmStatic fun other(): String? = ShowController.otherController.value
    @JvmStatic fun stop(context: Context) = ShowController.requestStop(context)
    @JvmStatic fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
}
