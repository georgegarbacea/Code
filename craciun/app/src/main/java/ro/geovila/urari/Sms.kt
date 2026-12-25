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
    "{nume}, urarea asta vine prin SMS, ca in 2003: fara poze, doar cu drag. Sarbatori fericite! Raspunde repede, ca mi se termina creditul :)",
    "{nume}, SMS-ul are doar 160 de caractere, asa ca ti le dau pe toate: sanatate, lumina, cozonac si zero calorii. Sarbatori fericite!",
    "{nume}, daca ai citit asta, inca stii sa deschizi un SMS. Bravo! Sarbatori fericite, cu sanatate, lumina si sarmale cat cuprinde!",
)

// Android itself stops an app that sends more than 30 SMS in 30 minutes; the daily limit is for the operator's sake.
const val SMS_PER_HALF_HOUR = 25
const val SMS_PER_DAY = 100
private const val HALF_HOUR = 30 * 60_000L
private const val DAY = 24 * 60 * 60_000L

/** How many people can get an SMS of [parts] parts right now. */
fun smsAllowance(log: List<Sending>, parts: Int, now: Long): Int {
    val sms = log.filter { it.sms }
    val soon = SMS_PER_HALF_HOUR / parts.coerceAtLeast(1) - sms.count { now - it.time < HALF_HOUR }
    val today = SMS_PER_DAY - sms.count { now - it.time < DAY }
    return minOf(soon, today).coerceAtLeast(0)
}

/** When the next SMS may go, once the allowance is used up. */
fun nextSmsAt(log: List<Sending>, parts: Int, now: Long): Long {
    val times = log.filter { it.sms }.map { it.time }.sorted()
    fun freeAt(window: Long, max: Int): Long {
        val recent = times.filter { now - it < window }
        return if (recent.size < max) now else recent[recent.size - max] + window
    }
    return maxOf(freeAt(HALF_HOUR, (SMS_PER_HALF_HOUR / parts.coerceAtLeast(1)).coerceAtLeast(1)), freeAt(DAY, SMS_PER_DAY))
}

/** Diacritics more than double the price of an SMS: only 70 characters fit instead of 160. */
fun plainText(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "")
        .replace(Regex("[„”“]"), "\"").replace(Regex("[’‘]"), "'").replace(Regex("[–—]"), "-").replace("…", "...")

fun smsParts(text: String): Int = SmsMessage.calculateLength(text, false)[0]

fun isRomanianMobile(phone: String) = phone.startsWith("407") && phone.length == 11

enum class SmsResult { Sent, Failed, Unknown }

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
            if (resultCode != Activity.RESULT_OK) ok = false
            // part of a long message may have gone out: not a clean failure
            if (--left == 0) done.complete(if (ok) SmsResult.Sent else if (parts.size == 1) SmsResult.Failed else SmsResult.Unknown)
        }
    }
    ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    try {
        val intents = parts.mapTo(ArrayList()) {
            PendingIntent.getBroadcast(
                context, smsCounter++, Intent(action).setPackage(context.packageName),
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        try {
            manager.sendMultipartTextMessage("+$phone", null, parts, intents, null)
        } catch (_: Exception) {          // no permission, no SIM
            return SmsResult.Failed
        }
        return withTimeoutOrNull(60_000) { done.await() } ?: SmsResult.Unknown
    } finally {
        context.unregisterReceiver(receiver)
    }
}
