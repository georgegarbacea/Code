package ro.geovila.lightstudio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import ro.geovila.lightstudio.ui.MainActivity

/**
 * Keeps the show running while the phone is locked or another app is in front.
 * It is started only when the user presses START and shows a permanent notification with a STOP button.
 */
class ShowService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ShowController.stopLive()
            stopSelf()
            return START_NOT_STICKY
        }
        ShowController.init(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, "Spectacol de lumini", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, ShowService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_show)
            .setContentTitle("GeoVila Light Studio")
            .setContentText("Spectacolul de lumini rulează")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "OPREȘTE", stop)
            .build()
        var type = 0
        if (Build.VERSION.SDK_INT >= 29) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            // the microphone type may only be used while the permission is granted
            if (Build.VERSION.SDK_INT >= 30 && ShowController.hasMicPermission()) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        // the phone's own sound: allowed only right after the user said yes in the system dialog (or while that capture runs)
        val pend = ShowController.pendingProjection
        ShowController.pendingProjection = null
        val projecting = Build.VERSION.SDK_INT >= 29 && (pend != null || ShowController.projection != null)
        if (projecting) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        try { ServiceCompat.startForeground(this, NOTIF_ID, n, type) }
        catch (e: Exception) {
            // never lose the show because of the sound: retry without the capture and fall back to the microphone
            if (!projecting) { stopSelf(); return START_NOT_STICKY }
            ShowController.phoneAudioRefused()
            try { ServiceCompat.startForeground(this, NOTIF_ID, n, type and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION.inv()) }
            catch (e2: Exception) { stopSelf(); return START_NOT_STICKY }
        }
        if (pend != null && Build.VERSION.SDK_INT >= 29) {
            try {
                val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(pend.first, pend.second)
                if (mp != null) ShowController.attachProjection(mp) else ShowController.phoneAudioRefused()
            } catch (e: Exception) { ShowController.phoneAudioRefused() }
        }
        // onStartCommand runs again when the microphone permission arrives later: keep the locks we already hold
        try { wake?.release() } catch (_: Exception) {}
        try { wifiLock?.release() } catch (_: Exception) {}
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "geovila:show").apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = wm.createWifiLock(mode, "geovila:show").apply { setReferenceCounted(false); acquire() }
        ShowController.goLive()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ShowController.stopLive()          // lights off before the process may go away
        try { wake?.release() } catch (_: Exception) {}
        try { wifiLock?.release() } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "show"
        const val NOTIF_ID = 7
        const val ACTION_STOP = "ro.geovila.lightstudio.STOP"
    }
}
