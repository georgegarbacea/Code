package ro.geovila.lightstudio

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ShowController.init(this)
    }
}
