package ro.geovila.urari

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SmsMessage
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer

/** Short, without diacritics: each fits in a single SMS together with the name and the signature. */
val SMS_IDEAS = listOf(
    "{nume}, Sarbatori fericite, sanatate si lumina!\nPS: SMS old school, ca in 2006! Raspunde-mi sau da-mi macar un bip, daca n-ai credit :)",
    "{nume}, Sarbatori fericite, sanatate si lumina!\nPS: SMS ca in 2006. Dupa ce il citesti, inchide clapeta cu stil :)",
    "{nume}, SMS-ul are doar 160 de caractere, asa ca ti le dau pe toate: sanatate, lumina, cozonac si zero calorii. Sarbatori fericite!",
    "{nume}, daca ai citit asta, inca stii sa deschizi un SMS. Bravo! Sarbatori fericite, cu sanatate, lumina si sarmale cat cuprinde!",
)

/** Android asks the user about each SMS over 30 in a minute; this pace stays under it. */
const val SMS_PACE_MS = 2050L

/** How many may wait for the network's answer at the same time, so that a slow answer does not hold up the rest. */
const val SMS_AT_ONCE = 4

/** For sending the list in smaller groups. */
const val SMS_BATCH = 50

/** Diacritics more than double the price of an SMS: only 70 characters fit instead of 160. */
fun plainText(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "")
        .replace(Regex("[„”“]"), "\"").replace(Regex("[’‘]"), "'").replace(Regex("[–—]"), "-").replace("…", "...")

fun smsParts(text: String): Int = SmsMessage.calculateLength(text, false)[0]

fun isRomanianMobile(phone: String) = phone.startsWith("407") && phone.length == 11

/** Why the last SMS did not go: Android's [result] and the network's own [cause] (3GPP 24.011), 0 when it gave none. */
data class SmsError(val result: Int, val cause: Int, val time: Long = System.currentTimeMillis()) {
    /** Android's name for it, such as RESULT_ERROR_NO_SERVICE. */
    val name: String get() = SmsManager::class.java.fields
        .firstOrNull { it.name.startsWith("RESULT_") && it.type == Int::class.java && it.getInt(null) == result }?.name ?: "necunoscut"

    val meaning: String get() = when {
        result == SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Android a oprit SMS-ul: prea multe într-un timp scurt."
        result in listOf(
            SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE, SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED,
        ) -> "O setare din telefon nu permite SMS-uri către acest număr."
        result == SmsManager.RESULT_ERROR_RADIO_OFF || result == SmsManager.RESULT_ERROR_NO_SERVICE ->
            "Telefonul nu are semnal sau e în modul avion."
        cause in listOf(8, 10, 21, 29, 50) -> "Rețeaua a refuzat SMS-ul. Pare o restricție pusă de operator pe numărul tău."
        cause in listOf(38, 41, 42, 47) -> "Rețeaua e aglomerată sau are o problemă trecătoare. Încearcă mai târziu."
        name.contains("NETWORK") -> "Rețeaua a refuzat SMS-ul, fără să spună de ce. Întreabă operatorul."
        else -> "Motivul nu e clar. Trimite codul de mai jos."
    }
}

private var lastSmsError: SmsError? = null

fun lastSmsErrorSince(time: Long): SmsError? = lastSmsError?.takeIf { it.time >= time }

enum class SmsResult { Sent, Failed, Unknown }

/** Long, because the phone may be waiting for the user to allow the message. */
const val SMS_TIMEOUT_MS = 5 * 60_000L

private const val SMS_SENT = "ro.geovila.urari.SMS_SENT"
private var smsCounter = (System.currentTimeMillis() % 1_000_000).toInt() * 100

/** Hands one message to the phone and waits until the network took it. The phone also keeps it in the Messages app. */
suspend fun sendSms(context: Context, phone: String, text: String): SmsResult {
    val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
    if (manager == null) return SmsResult.Failed
    val parts = try {
        if (smsParts(text) == 1) arrayListOf(text) else manager.divideMessage(text)
    } catch (_: Exception) {          // a device without SMS
        return SmsResult.Failed
    }
    val action = SMS_SENT + "." + smsCounter
    val done = CompletableDeferred<SmsResult>()
    var left = parts.size
    var ok = true
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (resultCode != Activity.RESULT_OK) {
                ok = false
                lastSmsError = SmsError(resultCode, i.getIntExtra("errorCode", 0))
            }
            // part of a long message may have gone out: not a clean failure
            if (--left == 0) done.complete(if (ok) SmsResult.Sent else if (parts.size == 1) SmsResult.Failed else SmsResult.Unknown)
        }
    }
    ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    try {
        val intents = parts.mapTo(ArrayList()) {
            PendingIntent.getBroadcast(
                context, smsCounter++, Intent(action).setPackage(context.packageName),
                // mutable: the phone adds the network's error code to it
                PendingIntent.FLAG_ONE_SHOT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
            )
        }
        try {
            manager.sendMultipartTextMessage("+$phone", null, parts, intents, null)
        } catch (_: Exception) {          // no permission, no SIM
            return SmsResult.Failed
        }
        return withTimeoutOrNull(SMS_TIMEOUT_MS) { done.await() } ?: SmsResult.Unknown
    } finally {
        context.unregisterReceiver(receiver)
    }
}
