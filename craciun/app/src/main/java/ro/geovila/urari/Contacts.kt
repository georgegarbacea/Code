package ro.geovila.urari

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager

/** [phone] is the international number, digits only, as WhatsApp wants it: 40722123456. */
data class Person(
    val phone: String,
    val displayName: String,
    val guess: NameGuess,
    val onWhatsApp: Boolean,
)

/** 0722 123 456 -> 40722123456; null when it is not a full phone number (short codes, extensions…). */
fun toWhatsAppNumber(raw: String, region: String): String? {
    val cleaned = PhoneNumberUtils.normalizeNumber(raw).let { if (it.startsWith("00")) "+" + it.drop(2) else it }
    val e164 = PhoneNumberUtils.formatNumberToE164(cleaned, region) ?: return null
    return e164.removePrefix("+")
}

fun phoneRegion(context: Context): String =
    context.getSystemService(TelephonyManager::class.java)?.simCountryIso
        ?.takeIf { it.length == 2 }?.uppercase() ?: "RO"

// WhatsApp marks the contacts that have an account with its own data rows in the phone book.
private val WHATSAPP_ROWS = listOf(
    "vnd.android.cursor.item/vnd.com.whatsapp.profile",
    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile",
)

private class Raw(var display: String) {
    var given: String? = null
    val phones = mutableListOf<Pair<String, Boolean>>()     // number, is mobile
    val whatsapp = mutableListOf<String>()
}

fun loadPeople(context: Context): List<Person> {
    val region = phoneRegion(context)
    val byContact = LinkedHashMap<Long, Raw>()
    val types = listOf(Phone.CONTENT_ITEM_TYPE, StructuredName.CONTENT_ITEM_TYPE) + WHATSAPP_ROWS
    context.contentResolver.query(
        Data.CONTENT_URI,
        arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME_PRIMARY, Data.MIMETYPE, Data.DATA1, Data.DATA2),
        Data.MIMETYPE + " IN (" + types.joinToString(",") { "?" } + ")",
        types.toTypedArray(),
        null,
    )?.use { c ->
        while (c.moveToNext()) {
            val raw = byContact.getOrPut(c.getLong(0)) { Raw(c.getString(1).orEmpty()) }
            val data1 = c.getString(3)
            when (c.getString(2)) {
                Phone.CONTENT_ITEM_TYPE -> toWhatsAppNumber(data1.orEmpty(), region)?.let {
                    val type = c.getInt(4)
                    raw.phones += it to (type == Phone.TYPE_MOBILE || type == Phone.TYPE_WORK_MOBILE)
                }
                StructuredName.CONTENT_ITEM_TYPE -> if (raw.given.isNullOrBlank()) raw.given = c.getString(4)
                else -> if (data1 != null && data1.endsWith("@s.whatsapp.net")) {
                    raw.whatsapp += data1.substringBefore('@').filter { it.isDigit() }
                }
            }
        }
    }

    return byContact.values.mapNotNull { raw ->
        if (nameWords(raw.display).isEmpty() && raw.given.isNullOrBlank()) return@mapNotNull null   // no name: nothing to put in the message
        val ordered = raw.phones.sortedByDescending { it.second }.map { it.first }
        val phone = ordered.firstOrNull { it in raw.whatsapp }
            ?: raw.whatsapp.firstOrNull { it.isNotEmpty() }
            ?: ordered.firstOrNull { !isRomanianLandline(it) }
            ?: return@mapNotNull null
        Person(phone, raw.display, guessFirstName(raw.display, raw.given), phone in raw.whatsapp)
    }
        .sortedByDescending { it.onWhatsApp }
        .distinctBy { it.phone }
        .sortedBy { key(it.displayName) }
}

private fun isRomanianLandline(phone: String) = phone.startsWith("402") || phone.startsWith("403")
