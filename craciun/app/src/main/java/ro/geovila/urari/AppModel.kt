package ro.geovila.urari

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

    var message by mutableStateOf(prefs.getString("message", null) ?: DEFAULT_MESSAGE); private set
    var signature by mutableStateOf(prefs.getString("signature", null) ?: DEFAULT_SIGNATURE); private set
    var people by mutableStateOf<List<Person>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var loadFailed by mutableStateOf(false); private set
    var permitted by mutableStateOf(false); private set

    var selected by mutableStateOf(readSet("selected")); private set
    var sent by mutableStateOf(readSet("sent")); private set
    var skipped by mutableStateOf(readSet("skipped")); private set
    /** Names corrected or confirmed by the user, by phone number. */
    var names by mutableStateOf(readNames()); private set
    /** The person whose chat was opened, until the user says it was sent. */
    var pending by mutableStateOf(prefs.getString("pending", null)); private set
    /** Every message sent, in order, all rounds together: the statistics. */
    var log by mutableStateOf(readLog()); private set
    private var chosenApp by mutableStateOf(prefs.getString("app", null))

    val anyOnWhatsApp get() = people.any { it.onWhatsApp }

    fun nameOf(p: Person) = names[p.phone] ?: p.guess.name
    fun needsCheck(p: Person) = !p.guess.sure && p.phone !in names
    fun textFor(p: Person) = textFor(nameOf(p))
    fun textFor(name: String) = sign(renderMessage(message, name), signature)

    init {
        // up to version 1.0 there was no signature
        if (!prefs.contains("signature")) {
            editSignature(DEFAULT_SIGNATURE)
            editMessage(dropTrailingTag(message))
        }
    }

    /** Picked and not sent yet. */
    val chosen: List<Person> get() = people.filter { it.phone in selected && it.phone !in sent }
    val queue: List<Person> get() = chosen.filter { it.phone !in skipped }
    val skippedCount: Int get() = chosen.size - queue.size
    val current: Person? get() = queue.firstOrNull { it.phone == pending } ?: queue.firstOrNull()

    fun refresh() {
        val app = getApplication<Application>()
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

    fun editMessage(text: String) { message = text; prefs.edit { putString("message", text) } }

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

    fun markSent(p: Person) {
        sent = sent + p.phone
        log = log + Sending(p.phone, System.currentTimeMillis())
        pending = null
        save()
    }

    /** Marked by mistake: back in the queue and out of the statistics. */
    fun undoSent(p: Person) {
        sent = sent - p.phone
        log.indexOfLast { it.phone == p.phone }.takeIf { it >= 0 }?.let { i -> log = log.filterIndexed { k, _ -> k != i } }
        save()
    }

    fun sentAt(p: Person): Long? = log.lastOrNull { it.phone == p.phone }?.time?.takeIf { it > 0 }

    fun skip(p: Person) { skipped = skipped + p.phone; pending = null; save() }

    fun unskipAll() { skipped = emptySet(); save() }

    /** A new round, for example for the New Year: same people, nobody marked as sent. */
    fun startOver() { sent = emptySet(); skipped = emptySet(); pending = null; save() }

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
        prefs.getString("log", null)?.lines()?.filter { it.isNotEmpty() }?.map { Sending(it.substringBefore(' '), it.substringAfter(' ').toLong()) }
            ?: readSet("sent").map { Sending(it, 0) }

    private fun save() = prefs.edit {
        putString("log", log.joinToString("\n") { "${it.phone} ${it.time}" })
        putStringSet("selected", selected)
        putStringSet("sent", sent)
        putStringSet("skipped", skipped)
        putString("pending", pending)
    }
}
