package ro.geovila.lightstudio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import ro.geovila.lightstudio.core.FireLink
import ro.geovila.lightstudio.core.FireProto
import ro.geovila.lightstudio.core.FireState

/**
 * Bluetooth LE link to the Dimplex Opti-myst Cassette fireplace: on / off, flame level, sound volume.
 *
 * The phone talks to the fire directly (no bridge, no internet). The link is opened on demand and
 * released about 20 seconds after the last command, because the fire accepts a single connection and
 * its own remote does not work while the phone holds it. Every connection pairs again with the fixed
 * passkey (the fire stores no key), which the app answers by itself.
 */
@SuppressLint("MissingPermission", "StaticFieldLeak")
object Fireplace {
    val state = MutableStateFlow(FireState())

    private lateinit var app: Context
    private var started = false
    private val thread = HandlerThread("fireplace")
    private lateinit var h: Handler

    private var gatt: BluetoothGatt? = null
    private var device: BluetoothDevice? = null
    private val chars = HashMap<Int, BluetoothGattCharacteristic>()
    private var linking = false            // search / connect / pair in progress
    private var ready = false
    private var discovering = false
    private var intentional = false
    private var retries = 0
    private var authRetried = false
    private var scan: ScanCallback? = null
    private var receiver: BroadcastReceiver? = null

    private sealed class Op {
        class W(val w: FireProto.Write) : Op()
        class R(val handle: Int) : Op()
        class Run(val block: () -> Unit) : Op()
    }
    private val ops = ArrayDeque<Op>()
    private var current: Op? = null
    private val waiting = ArrayList<FireProto.Write>()      // commands given before the link was ready
    private var wantRefresh = false

    private const val MSG_NOT_FOUND = "Nu am găsit șemineul. Verifică întrerupătorul lui principal și apropie-te la câțiva metri. Dacă tocmai ai folosit telecomanda lui, așteaptă 20 de secunde."
    private const val MSG_PAIR = "Împerecherea cu șemineul nu a reușit. Apasă «Încearcă din nou»: telefonul îți va cere codul – scrie 0000."
    /** After an automatic pairing failed, the next attempt leaves the code to the user in the system dialog. */
    private var askUser = false

    fun init(c: Context) {
        if (started) return
        app = c.applicationContext
        thread.start(); h = Handler(thread.looper)
        started = true
    }

    // ------------------------------------------------------------------ permissions
    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun hasPermission() = started && permissions().all { ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED }

    // ------------------------------------------------------------------ commands (any thread)
    fun setPower(on: Boolean) { set { it.copy(on = on, busy = true) }; command(FireProto.power(on)) }
    fun setLevel(n: Int) { set { it.copy(level = n.coerceIn(1, FireProto.LEVELS), busy = true) }; command(FireProto.level(n)) }
    fun setVolume(n: Int) { set { it.copy(volume = n.coerceIn(0, FireProto.LEVELS), busy = true) }; command(FireProto.volume(n)) }

    /** Connect if needed and read the current state. */
    fun refresh() { if (started) h.post { wantRefresh = true; ensureLink() } }

    /** Free the fire for its own remote now. */
    fun disconnect() { if (started) h.post { release() } }

    /** Forget the stored fireplace and look for it again. */
    fun searchAgain() {
        if (!started) return
        h.post {
            teardown()
            ShowController.editConfig { it.copy(fireplace = it.fireplace.copy(address = "", name = "")) }
            set { FireState() }
            wantRefresh = true; retries = 0
            ensureLink()
        }
    }

    private fun command(w: FireProto.Write) {
        if (!started) return
        h.post { waiting.removeAll { it.handle == w.handle }; waiting += w; retries = 0; ensureLink() }
    }

    private inline fun set(f: (FireState) -> FireState) { state.value = f(state.value) }

    // ------------------------------------------------------------------ link
    private fun ensureLink() {
        h.removeCallbacks(idle)
        if (ready) { flush(); return }
        if (linking) return
        val cfg = ShowController.config.value.fireplace
        if (!cfg.enabled) return fail("Șemineul este dezactivat din Setări.")
        if (!hasPermission()) return fail("Aplicația are nevoie de permisiunea Bluetooth («Dispozitive din apropiere»).")
        val adapter = (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return fail("Telefonul nu are Bluetooth.")
        if (!adapter.isEnabled) return fail("Pornește Bluetooth-ul telefonului și încearcă din nou.")
        linking = true; intentional = false; authRetried = false
        try {
            if (FireProto.validAddress(cfg.address)) connect(adapter.getRemoteDevice(cfg.address.uppercase())) else search(adapter)
        } catch (e: Exception) { fail("Bluetooth: ${e.message ?: e.javaClass.simpleName}") }
    }

    private fun search(adapter: BluetoothAdapter) {
        val scanner = adapter.bluetoothLeScanner ?: return fail("Pornește Bluetooth-ul telefonului și încearcă din nou.")
        set { it.copy(link = FireLink.SEARCHING, message = "Caut șemineul…") }
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = result.scanRecord?.deviceName ?: try { result.device.name } catch (_: Exception) { null }
                val byService = result.scanRecord?.serviceUuids?.contains(ParcelUuid.fromString(FireProto.SERVICE)) == true
                if (!FireProto.looksLikeFireplace(name) && !byService) return
                h.post {
                    if (scan !== this) return@post
                    stopScan(adapter)
                    ShowController.editConfig { it.copy(fireplace = it.fireplace.copy(address = result.device.address, name = name ?: "Opti-myst")) }
                    connect(result.device)
                }
            }
            override fun onScanFailed(errorCode: Int) { h.post { if (scan === this) { scan = null; fail("Căutarea Bluetooth a eșuat (cod $errorCode).") } } }
        }
        scan = cb
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        h.postDelayed(scanTimeout, 12_000)
    }

    private val scanTimeout = Runnable {
        if (scan != null) {
            (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.let { stopScan(it) }
            fail(MSG_NOT_FOUND)
        }
    }

    private fun stopScan(adapter: BluetoothAdapter) {
        h.removeCallbacks(scanTimeout)
        val cb = scan ?: return
        scan = null
        try { adapter.bluetoothLeScanner?.stopScan(cb) } catch (_: Exception) {}
    }

    private fun connect(dev: BluetoothDevice) {
        device = dev
        register()
        set { it.copy(link = FireLink.CONNECTING, message = "Mă conectez la șemineu…") }
        // the fire keeps no long-term key, so an old bond on the phone would only make encryption fail
        var wait = 0L
        if (dev.bondState == BluetoothDevice.BOND_BONDED) { try { dev.javaClass.getMethod("removeBond").invoke(dev) } catch (_: Exception) {}; wait = 700 }
        h.postDelayed({
            if (device !== dev || !linking) return@postDelayed
            gatt = dev.connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, h)
            h.postDelayed(connectTimeout, 15_000)
        }, wait)
    }

    private fun failPairing() { askUser = true; fail(MSG_PAIR) }

    private val connectTimeout = Runnable { if (linking && !ready) dropped(FireLink.CONNECTING) }

    private val discover = Runnable {
        if (discovering || gatt == null) return@Runnable
        discovering = true
        if (gatt?.discoverServices() != true) fail("Nu pot citi serviciile șemineului.")
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (g !== gatt) { if (newState == BluetoothProfile.STATE_DISCONNECTED) g.close(); return }
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                h.removeCallbacks(connectTimeout)
                set { it.copy(link = FireLink.PAIRING, message = "Împerechere cu șemineul…") }
                val dev = g.device
                val pairing = dev.bondState != BluetoothDevice.BOND_BONDED && try { dev.createBond() } catch (_: Exception) { false }
                // normally the bond broadcast starts the discovery; the timer is only a fallback
                h.postDelayed(discover, if (pairing) 25_000 else 400)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) dropped(state.value.link)
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            chars.clear()
            val all = g.services.flatMap { it.characteristics }
            for (c in all) if (c.instanceId in FireProto.HANDLES) chars[c.instanceId] = c          // Android: instance id = attribute handle
            for ((handle, u16) in FireProto.UUID16) if (handle !in chars)
                all.firstOrNull { it.uuid.toString().startsWith("0000%04x-0000-1000-8000".format(u16)) }?.let { chars[handle] = it }
            if (FireProto.H_POWER !in chars) return fail("Dispozitivul găsit nu pare un Opti-myst Cassette cu telecomandă Bluetooth (lipsesc registrele de comandă).")
            for (w in FireProto.SESSION_INIT) ops += Op.W(w)
            for (r in listOf(FireProto.H_POWER, FireProto.H_LEVEL, FireProto.H_VOLUME)) ops += Op.R(r)
            ops += Op.Run {
                ready = true; linking = false; retries = 0
                set { it.copy(link = FireLink.READY, message = "") }
                flush()
            }
            next()
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { if (g === gatt) finished(status, null) }

        @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { if (g === gatt) finished(status, c.value) }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) { if (g === gatt) finished(status, value) }
    }

    /** The link went away (or never came up). */
    private fun dropped(stage: FireLink) {
        val wasIntentional = intentional
        val pendingWork = waiting.isNotEmpty() || wantRefresh || ops.any { it is Op.W } || current is Op.W
        // commands that were already queued for writing go back to the waiting list for the retry
        val lost = (listOfNotNull(current) + ops).filterIsInstance<Op.W>().map { it.w }.filter { it.handle == FireProto.H_POWER || it.handle == FireProto.H_LEVEL || it.handle == FireProto.H_VOLUME }
        teardown()
        when {
            wasIntentional -> set { it.copy(link = FireLink.IDLE, message = "", busy = false) }
            pendingWork && retries < 1 -> { retries++; for (w in lost) if (waiting.none { it.handle == w.handle }) waiting += w; h.postDelayed({ ensureLink() }, 900) }
            stage == FireLink.PAIRING -> failPairing()
            stage == FireLink.CONNECTING || stage == FireLink.SEARCHING -> fail(MSG_NOT_FOUND)
            pendingWork -> fail("Legătura cu șemineul s-a întrerupt. Încearcă din nou.")
            else -> set { it.copy(link = FireLink.IDLE, message = "", busy = false) }
        }
    }

    // ------------------------------------------------------------------ pairing
    private fun register() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val dev = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
                if (dev.address != device?.address) return
                when (intent.action) {
                    BluetoothDevice.ACTION_PAIRING_REQUEST -> {
                        // passkey entry: answer with the fire's fixed code so that no system dialog is needed
                        if (askUser) return                    // the system dialog asks for the code this time
                        val variant = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, BluetoothDevice.ERROR)
                        val key = ShowController.config.value.fireplace.passkey.takeIf(FireProto::validPasskey) ?: FireProto.DEFAULT_PASSKEY
                        try {
                            val answered = when (variant) {
                                BluetoothDevice.PAIRING_VARIANT_PIN -> dev.setPin(key.toByteArray())
                                BluetoothDevice.PAIRING_VARIANT_PASSKEY_CONFIRMATION, 3 -> dev.setPairingConfirmation(true)
                                else -> false
                            }
                            if (answered && isOrderedBroadcast) abortBroadcast()
                        } catch (_: Exception) { /* the system dialog stays: the user types the code */ }
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val st = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                        val prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR)
                        // BONDED, or NONE after BONDING (a pairing without stored keys): either way try to talk now
                        val done = st == BluetoothDevice.BOND_BONDED || (st == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING)
                        if (done && gatt != null) {
                            if (current != null) { h.removeCallbacks(retryAfterPairing); h.postDelayed(retryAfterPairing, 300) }
                            else if (!discovering) { h.removeCallbacks(discover); h.postDelayed(discover, 400) }
                        }
                    }
                }
            }
        }
        val f = IntentFilter().apply { addAction(BluetoothDevice.ACTION_PAIRING_REQUEST); addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED); priority = IntentFilter.SYSTEM_HIGH_PRIORITY - 1 }
        ContextCompat.registerReceiver(app, r, f, null, h, ContextCompat.RECEIVER_EXPORTED)
        receiver = r
    }

    // ------------------------------------------------------------------ GATT queue (one operation at a time)
    private fun flush() {
        val had = waiting.isNotEmpty() || wantRefresh
        for (w in waiting) ops += Op.W(w)
        waiting.clear(); wantRefresh = false
        if (had) {
            for (r in listOf(FireProto.H_POWER, FireProto.H_LEVEL, FireProto.H_VOLUME)) ops += Op.R(r)
            ops += Op.Run { set { it.copy(busy = false) } }
        }
        next()
    }

    private val opTimeout = Runnable { finished(-1, null) }
    private val retryAfterPairing = Runnable { val op = current; if (op != null && op !is Op.Run) { current = null; ops.addFirst(op); next() } }

    @Suppress("DEPRECATION")
    private fun next() {
        if (current != null) return
        val g = gatt ?: return
        val op = ops.removeFirstOrNull() ?: run { if (ready) { h.removeCallbacks(idle); h.postDelayed(idle, 20_000) }; return }
        if (op is Op.Run) { op.block(); next(); return }
        val handle = if (op is Op.W) op.w.handle else (op as Op.R).handle
        val c = chars[handle] ?: run { next(); return }          // a register this unit does not have: skip
        current = op
        val ok = try {
            if (op is Op.W) {
                if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, op.w.data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == 0
                else { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; c.value = op.w.data; g.writeCharacteristic(c) }
            } else g.readCharacteristic(c)
        } catch (_: Exception) { false }
        if (ok) h.postDelayed(opTimeout, 6_000) else finished(-1, null)
    }

    private fun finished(status: Int, value: ByteArray?) {
        val op = current ?: return
        h.removeCallbacks(opTimeout); h.removeCallbacks(retryAfterPairing)
        // 5 = insufficient authentication, 8 = insufficient authorization, 15 = insufficient encryption, 137 = auth failed
        if (status == 5 || status == 8 || status == 15 || status == 137) {
            if (!authRetried) {                        // Android pairs on its own after this error: repeat the operation once
                authRetried = true
                try { gatt?.device?.createBond() } catch (_: Exception) {}
                h.postDelayed(retryAfterPairing, 8_000)
                return
            }
            return failPairing()
        }
        current = null
        if (status == BluetoothGatt.GATT_SUCCESS && op is Op.R && value != null) when (op.handle) {
            FireProto.H_POWER -> set { it.copy(on = FireProto.isOn(value) ?: it.on, lowWater = FireProto.lowWater(value)) }
            FireProto.H_LEVEL -> FireProto.byte0(value)?.takeIf { it in 1..FireProto.LEVELS }?.let { v -> set { it.copy(level = v) } }
            FireProto.H_VOLUME -> FireProto.byte0(value)?.takeIf { it in 0..FireProto.LEVELS }?.let { v -> set { it.copy(volume = v) } }
        }
        if (status != BluetoothGatt.GATT_SUCCESS && op is Op.W && op.w.handle == FireProto.H_POWER) set { it.copy(message = "Șemineul nu a confirmat comanda.") }
        val pause = if (op is Op.W) op.w.pauseMs else 0L
        if (pause > 0) h.postDelayed({ next() }, pause) else next()
    }

    // ------------------------------------------------------------------ release
    private val idle = Runnable { release() }

    private fun release() {
        if (gatt == null && !linking) { set { it.copy(link = FireLink.IDLE, busy = false) }; return }
        intentional = true
        val g = gatt
        try { g?.disconnect() } catch (_: Exception) {}
        h.postDelayed({ if (gatt === g) { teardown(); set { it.copy(link = FireLink.IDLE, message = "", busy = false) } } }, 1_500)
    }

    private fun teardown() {
        for (r in listOf(idle, connectTimeout, discover, opTimeout, retryAfterPairing, scanTimeout)) h.removeCallbacks(r)
        (app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.let { if (scan != null) stopScan(it) }
        try { gatt?.close() } catch (_: Exception) {}
        gatt = null; chars.clear(); ops.clear(); current = null
        ready = false; linking = false; discovering = false; intentional = false
        receiver?.let { try { app.unregisterReceiver(it) } catch (_: Exception) {} }
        receiver = null
    }

    private fun fail(msg: String) {
        try { gatt?.disconnect() } catch (_: Exception) {}
        teardown()
        waiting.clear(); wantRefresh = false
        set { it.copy(link = FireLink.ERROR, message = msg, busy = false) }
    }
}
