package ro.geovila.urari

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import org.json.JSONObject

const val DEFAULT_MESSAGE = "Dragă {nume},\n\nCrăciun fericit, cu sănătate și bucurie alături de cei dragi!"

/** The sender, written under each message; can be changed in the app. */
const val DEFAULT_SIGNATURE = "George Garbacea"

const val WHATSAPP = "com.whatsapp"
const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"

/** Everything the app remembers, on the phone only. Saved at each change, because Android may close the app while WhatsApp is open. */
class AppModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("urari", Context.MODE_PRIVATE)

    /** Sending by SMS, or else through WhatsApp. Each way has its own message. */
    var bySms by mutableStateOf(prefs.getBoolean("bySms", true)); private set
    private var chatMessage by mutableStateOf(prefs.getString("message", null) ?: DEFAULT_MESSAGE)
    private var smsMessage by mutableStateOf(prefs.getString("smsMessage", null) ?: SMS_IDEAS[0])
    val message get() = if (bySms) smsMessage else chatMessage
    var signature by mutableStateOf(prefs.getString("signature", null) ?: DEFAULT_SIGNATURE); private set
    var people by mutableStateOf<List<Person>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var loadFailed by mutableStateOf(false); private set
    var permitted by mutableStateOf(false); private set

    var smsPermitted by mutableStateOf(false); private set

    var selected by mutableStateOf(readSet("selected")); private set
    var sent by mutableStateOf(readSet("sent")); private set
    var skipped by mutableStateOf(readSet("skipped")); private set
    /** Names corrected or confirmed by the user, by phone number. */
    var names by mutableStateOf(readNames()); private set
    /** The person whose chat was opened, until the user says it was sent. */
    var pending by mutableStateOf(prefs.getString("pending", null)); private set
    /** Every message sent, in order, all rounds together: the statistics. */
    var log by mutableStateOf(readLog()); private set
    /** SMS handed to the phone and not confirmed yet; written down, so that none is sent twice if the app is closed. */
    var inFlight by mutableStateOf(readSet("inFlight")); private set
    /** Somebody who may or may not have got the message: only the user can tell. */
    val unsure: Person? get() = people.firstOrNull { it.phone == pending || it.phone in inFlight }
    private var chosenApp by mutableStateOf(prefs.getString("app", null))

    val anyOnWhatsApp get() = people.any { it.onWhatsApp }

    fun nameOf(p: Person) = names[p.phone] ?: p.guess.name
    fun needsCheck(p: Person) = !p.guess.sure && p.phone !in names
    fun withoutName(p: Person) = bySms && nameless && needsCheck(p)
    fun textFor(p: Person) = if (withoutName(p)) finish(renderWithoutName(message)) else textFor(nameOf(p))
    fun textFor(name: String) = finish(renderMessage(message, name))
    private fun finish(text: String) = if (bySms) plainText(sign(text, signature, "\n")) else sign(text, signature)

    init {
        // up to version 1.0 there was no signature
        if (prefs.getInt("ideas", 0) < 2) {          // the 2006 PS replaces a suggestion from version 1.2.0, never a text of the user's
            if (smsMessage.startsWith("{nume}, urarea asta vine prin SMS, ca in 2003") || smsMessage in SMS_IDEAS) smsMessage = SMS_IDEAS[0]
            prefs.edit { putString("smsMessage", smsMessage).putInt("ideas", 2) }
        }
        if (!prefs.contains("signature")) {
            editSignature(DEFAULT_SIGNATURE)
            chatMessage = dropTrailingTag(chatMessage)
            prefs.edit { putString("message", chatMessage) }
        }
    }

    /** Picked and not sent yet. */
    val chosen: List<Person> get() = people.filter { it.phone in selected && it.phone !in sent }
    val queue: List<Person> get() = chosen.filter { it.phone !in skipped }
    val skippedCount: Int get() = chosen.size - queue.size
    val current: Person? get() = queue.firstOrNull { it.phone == pending } ?: queue.firstOrNull()

    fun refresh() {
        val app = getApplication<Application>()
        smsPermitted = app.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        permitted = app.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!permitted || loading) return
        loading = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { loadPeople(app) } }
            result.onSuccess { people = it }
            loadFailed = result.isFailure
            loading = false
        }
    }

    fun editMessage(text: String) {
        if (bySms) smsMessage = text else chatMessage = text
        prefs.edit { putString(if (bySms) "smsMessage" else "message", text) }
    }

    fun chooseWay(sms: Boolean) { bySms = sms; prefs.edit { putBoolean("bySms", sms) } }

    fun editSignature(name: String) { signature = name; prefs.edit { putString("signature", name) } }

    fun select(phones: Collection<String>, on: Boolean) {
        selected = if (on) selected + phones else selected - phones.toSet()
        if (on) skipped = skipped - phones.toSet()
        save()
    }

    fun rename(p: Person, name: String) {
        names = names + (p.phone to name.trim())
        prefs.edit { putString("names", JSONObject(names).toString()) }
    }

    fun markOpened(p: Person) { pending = p.phone; save() }

    fun markSent(p: Person, sms: Boolean = false) {
        sent = sent + p.phone
        log = log + Sending(p.phone, System.currentTimeMillis(), sms)
        settled(p)
    }

    /** Marked by mistake: back in the queue and out of the statistics. */
    fun undoSent(p: Person) {
        sent = sent - p.phone
        log.indexOfLast { it.phone == p.phone }.takeIf { it >= 0 }?.let { i -> log = log.filterIndexed { k, _ -> k != i } }
        save()
    }

    fun sentAt(p: Person): Long? = log.lastOrNull { it.phone == p.phone }?.time?.takeIf { it > 0 }

    fun notSent(p: Person) = settled(p)

    fun allInFlightSent() = people.filter { it.phone in inFlight }.forEach { markSent(it, sms = true) }

    private fun settled(p: Person) {
        if (pending == p.phone) pending = null
        inFlight = inFlight - p.phone
        save()
    }

    fun skip(p: Person) { skipped = skipped + p.phone; pending = null; save() }

    fun unskipAll() { skipped = emptySet(); save() }

    /** A new round, for example for the New Year: same people, nobody marked as sent. */
    fun startOver() { sent = emptySet(); skipped = emptySet(); pending = null; save() }

    // ---- SMS ----

    /** Unsure names get the message without a name, if the user says so; otherwise they wait to be checked. */
    var nameless by mutableStateOf(prefs.getBoolean("nameless", false)); private set
    fun chooseNameless(on: Boolean) { nameless = on; prefs.edit { putBoolean("nameless", on) } }

    /** Nobody looks at each message before it goes, so no doubtful names; numbers abroad cost extra. */
    val smsQueue: List<Person> get() = queue.filter { isRomanianMobile(it.phone) && (nameless || !needsCheck(it)) }
    val smsToCheck: Int get() = queue.count { isRomanianMobile(it.phone) && needsCheck(it) }
    val smsAbroad: Int get() = queue.count { !isRomanianMobile(it.phone) }

    data class Progress(val person: Person, val index: Int, val total: Int)

    var smsProgress by mutableStateOf<Progress?>(null); private set
    var smsProblem by mutableStateOf<String?>(null); private set
    var smsStopping by mutableStateOf(false); private set

    fun stopSms() { smsStopping = true }

    /** Sends to everybody in [batch], at a steady pace. A number that fails is left aside; three in a row mean something is wrong, so it stops. */
    fun sendBatch(batch: List<Person>) {
        if (smsProgress != null || unsure != null || batch.isEmpty()) return
        smsProblem = null
        smsStopping = false
        smsProgress = Progress(batch[0], 1, batch.size)
        val app = getApplication<Application>()
        val service = Intent(app, SendService::class.java)
        runCatching { app.startService(service) }          // without it, it still works while the app is open
        viewModelScope.launch {
            val failing = mutableListOf<Person>()
            val setAside = mutableListOf<Person>()
            try {
                var noAnswer = false
                val slots = Semaphore(SMS_AT_ONCE)
                coroutineScope {
                    for ((i, p) in batch.withIndex()) {
                        slots.acquire()
                        if (smsStopping || noAnswer || failing.size >= 3) break
                        if (p.phone in sent) { slots.release(); continue }
                        smsProgress = Progress(p, i + 1, batch.size)
                        val text = textFor(p)
                        inFlight = inFlight + p.phone
                        save()
                        launch {
                            when (sendSms(app, p.phone, text)) {
                                SmsResult.Sent -> {
                                    markSent(p, sms = true)
                                    setAside += failing          // the others go through, so it was that number
                                    failing.clear()
                                }
                                SmsResult.Failed -> { notSent(p); failing += p }
                                SmsResult.Unknown -> noAnswer = true          // stays in flight: the user is asked
                            }
                            slots.release()
                        }
                        if (i < batch.lastIndex) delay(SMS_PACE_MS * smsParts(text))
                    }
                }
            } finally {
                setAside.forEach { skipped = skipped + it.phone }
                save()
                smsProblem = when {
                    failing.isNotEmpty() -> "Nu a plecat către ${failing.joinToString { it.displayName }}. Verifică semnalul, creditul și ca un SIM să fie ales implicit pentru mesaje, apoi încearcă din nou." +
                        (lastSmsErrorSince(0)?.let { "\n${it.meaning} (${it.result}/${it.cause})" } ?: "")
                    setAside.isNotEmpty() -> "Nu a plecat către ${setAside.joinToString { it.displayName }}. Apar la sărite."
                    else -> null
                }
                smsProgress = null
                app.stopService(service)
            }
        }
    }

    /** One SMS to a number chosen by the user, to find out why they do not go. Not counted and not tied to any contact. */
    var testing by mutableStateOf(false); private set
    var testReport by mutableStateOf<String?>(null); private set

    fun testSms(number: String) {
        val app = getApplication<Application>()
        val phone = toWhatsAppNumber(number, phoneRegion(app))
        if (phone == null) { testReport = "Numărul nu e complet."; return }
        if (testing || smsProgress != null) return
        testing = true
        testReport = null
        viewModelScope.launch {
            val started = System.currentTimeMillis()
            val result = sendSms(app, phone, "Test SMS")
            val error = lastSmsErrorSince(started)
            val tm = app.getSystemService(TelephonyManager::class.java)
            testReport = when (result) {
                SmsResult.Sent -> "SMS-ul a plecat. Rețeaua l-a acceptat."
                SmsResult.Unknown -> "Rețeaua nu a răspuns în 5 minute."
                SmsResult.Failed -> error?.let { "${it.meaning}\n\nCod: ${it.name} (${it.result}), cauza rețelei: ${it.cause}" }
                    ?: "Telefonul nu a primit SMS-ul de la aplicație. Verifică permisiunea SMS și SIM-ul ales pentru mesaje."
            } + "\nOperator: ${tm?.networkOperatorName.orEmpty().ifEmpty { "necunoscut" }}, SIM: ${if (tm?.simState == TelephonyManager.SIM_STATE_READY) "pregătit" else "nepregătit"}" +
                ", SIM implicit pentru SMS: ${if (SmsManager.getDefaultSmsSubscriptionId() >= 0) "ales" else "neales"}"
            testing = false
        }
    }

    // ---- WhatsApp ----

    val whatsApps: List<String> get() = listOf(WHATSAPP, WHATSAPP_BUSINESS).filter { pkg ->
        runCatching { getApplication<Application>().packageManager.getPackageInfo(pkg, 0) }.isSuccess
    }
    val whatsApp: String? get() = whatsApps.let { all -> chosenApp?.takeIf { it in all } ?: all.firstOrNull() }

    fun chooseWhatsApp(pkg: String) { chosenApp = pkg; prefs.edit { putString("app", pkg) } }

    /** Opens the chat with the message already written. WhatsApp leaves the last tap, on Send, to the user. */
    fun chatIntent(p: Person): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://api.whatsapp.com/send?phone=${p.phone}&text=${Uri.encode(textFor(p))}"),
    ).setPackage(whatsApp)

    // ---- storage ----

    private fun readSet(name: String): Set<String> = prefs.getStringSet(name, null)?.toSet() ?: emptySet()

    private fun readNames(): Map<String, String> {
        val json = prefs.getString("names", null) ?: return emptyMap()
        return JSONObject(json).let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
    }

    /** Version 1.0 did not keep the time of sending; those messages still count, without a day. */
    private fun readLog(): List<Sending> =
        prefs.getString("log", null)?.lines()?.filter { it.isNotEmpty() }?.map { l -> l.split(' ').let { Sending(it[0], it[1].toLong(), it.getOrNull(2) == "sms") } }
            ?: readSet("sent").map { Sending(it, 0) }

    private fun save() = prefs.edit {
        putString("log", log.joinToString("\n") { "${it.phone} ${it.time}" + if (it.sms) " sms" else "" })
        putStringSet("selected", selected)
        putStringSet("sent", sent)
        putStringSet("skipped", skipped)
        putString("pending", pending)
        putStringSet("inFlight", inFlight)
    }
}
