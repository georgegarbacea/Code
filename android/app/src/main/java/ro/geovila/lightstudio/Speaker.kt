package ro.geovila.lightstudio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent

/**
 * The speaker the music plays on (the Samsung soundbar over Bluetooth, the phone's own speaker…) and what any
 * app may do with it through standard Android: pick the output, set the media volume (over Bluetooth with
 * "absolute volume" this is the soundbar's own volume), play / pause / next for the app that is playing.
 * The soundbar's own settings (input, sound mode) are not reachable over Bluetooth.
 */
object Speaker {
    data class Output(val name: String, val bluetooth: Boolean)

    /** Bluetooth outputs delay the sound by roughly this much (A2DP buffering + the soundbar's processing). */
    const val BT_DELAY_MS = 220

    /** What was measured for the speaker that plays now ([EchoTask]), or -1. */
    @Volatile var measuredMs = -1; private set
    @Volatile private var name = ""
    private fun delays(ctx: Context) = ctx.getSharedPreferences("speakers", Context.MODE_PRIVATE)
    /** The number stays with the speaker, so the next evening begins with it. */
    fun remember(ctx: Context, speaker: String, ms: Int) { delays(ctx).edit().putInt(speaker, ms).apply(); if (speaker == name) measuredMs = ms }
    fun forget(ctx: Context) { delays(ctx).edit().remove(name).apply(); measuredMs = -1 }
    val outputName: String get() = name

    /** Updated about once a second by the engine loop; read by the capture thread. */
    @Volatile var outputIsBluetooth = false; private set

    private val btTypes: Set<Int> = buildSet {
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        if (Build.VERSION.SDK_INT >= 31) { add(AudioDeviceInfo.TYPE_BLE_HEADSET); add(AudioDeviceInfo.TYPE_BLE_SPEAKER) }
        if (Build.VERSION.SDK_INT >= 33) add(AudioDeviceInfo.TYPE_BLE_BROADCAST)
    }

    private fun am(ctx: Context) = ctx.getSystemService(AudioManager::class.java)

    /** Where media sound goes right now. */
    fun output(ctx: Context): Output {
        val am = am(ctx)
        val routed: List<AudioDeviceInfo> = try {
            if (Build.VERSION.SDK_INT >= 33)
                am.getAudioDevicesForAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            else emptyList()
        } catch (_: Exception) { emptyList() }
        val devs = routed.ifEmpty { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in btTypes } }
        val bt = devs.firstOrNull { it.type in btTypes }
        val out = when {
            bt != null -> Output(bt.productName?.toString()?.trim()?.ifEmpty { null } ?: "Boxă Bluetooth", true)
            devs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET } -> Output("Căști / cablu", false)
            devs.any { it.type == AudioDeviceInfo.TYPE_HDMI } -> Output("HDMI", false)
            else -> Output("Difuzorul telefonului", false)
        }
        outputIsBluetooth = out.bluetooth; if (out.name != name) { name = out.name; measuredMs = delays(ctx).getInt(out.name, -1) }
        return out
    }

    private var lastPoll = 0L
    /** Cheap refresh for the engine loop (at most once a second). */
    fun poll(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPoll < 1000) return
        lastPoll = now
        try { output(ctx) } catch (_: Exception) {}
    }

    fun volume(ctx: Context): Int = am(ctx).getStreamVolume(AudioManager.STREAM_MUSIC)
    fun maxVolume(ctx: Context): Int = am(ctx).getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    fun setVolume(ctx: Context, v: Int) {
        try { am(ctx).setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceIn(0, maxVolume(ctx)), 0) } catch (_: Exception) {}
    }

    /** Play / pause, next, previous – delivered to the app that is playing (YouTube, Spotify…). */
    fun mediaKey(ctx: Context, code: Int) {
        val am = am(ctx)
        try {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        } catch (_: Exception) {}
    }
    const val PLAY_PAUSE = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
    const val NEXT = KeyEvent.KEYCODE_MEDIA_NEXT
    const val PREVIOUS = KeyEvent.KEYCODE_MEDIA_PREVIOUS

    /**
     * Lets the user pick the soundbar: the system output switcher (Android 14+), else the Bluetooth settings.
     * (Apps may not connect a Bluetooth speaker by themselves.)
     */
    fun pickOutput(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 34) {
            try { if (MediaRouter2.getInstance(ctx).showSystemOutputSwitcher()) return } catch (_: Exception) {}
        }
        bluetoothSettings(ctx)
    }

    fun bluetoothSettings(ctx: Context) {
        try { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    /** How long the lights wait for the sound: set by hand, or automatic from the output. */
    fun lightDelayMs(setting: Int): Int = if (setting >= 0) setting.coerceIn(0, 800) else if (measuredMs >= 0) measuredMs else if (outputIsBluetooth) BT_DELAY_MS else 0
}
