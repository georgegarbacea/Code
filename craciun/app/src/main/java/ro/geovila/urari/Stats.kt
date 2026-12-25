package ro.geovila.urari

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One message sent; [time] is 0 when it is not known. */
data class Sending(val phone: String, val time: Long, val sms: Boolean = false)

private val RO = Locale.forLanguageTag("ro")
private val DAY = DateTimeFormatter.ofPattern("d MMMM", RO)
private val HOUR = DateTimeFormatter.ofPattern("HH:mm", RO)

private fun local(time: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault())

/** Messages per day, newest day first; the ones without a known day come last, under null. */
fun perDay(log: List<Sending>): List<Pair<LocalDate?, Int>> =
    log.groupingBy { s -> if (s.time > 0) local(s.time).toLocalDate() else null }.eachCount().toList()
        .sortedByDescending { it.first ?: LocalDate.MIN }

fun dayLabel(day: LocalDate?, today: LocalDate = LocalDate.now()): String = when (day) {
    null -> "Mai devreme"
    today -> "Azi"
    today.minusDays(1) -> "Ieri"
    else -> day.format(DAY)
}

/** "la 14:32", "mâine la 09:10" */
fun timeLabelAhead(time: Long, today: LocalDate = LocalDate.now()): String =
    local(time).let { (if (it.toLocalDate() > today) "mâine la " else "la ") + it.format(HOUR) }

/** "azi, 14:32" */
fun timeLabel(time: Long, today: LocalDate = LocalDate.now()): String =
    local(time).let { dayLabel(it.toLocalDate(), today).lowercase(RO) + ", " + it.format(HOUR) }
