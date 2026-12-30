package app.minwise.data

import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.MIN
import app.minwise.engine.Rule
import app.minwise.engine.Verdict
import app.minwise.engine.WEEK
import app.minwise.engine.When
import app.minwise.engine.Why
import app.minwise.engine.Window
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Whether times are written 18:30 or 6:30 pm. The app points it at the system's setting when it starts. */
var use24Hours: () -> Boolean = { true }

fun time(minute: Int): String {
    val m = minute.mod(DAY_MIN)
    val mm = (m % 60).toString().padStart(2, '0')
    if (use24Hours()) return "${(m / 60).toString().padStart(2, '0')}:$mm"
    val h = (m / 60) % 12
    return "${if (h == 0) 12 else h}${if (m % 60 == 0) "" else ":$mm"} ${if (m < DAY_MIN / 2) "am" else "pm"}"
}

/** "42 min", "2 h", "1 h 20 min". */
fun span(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

fun spanLeft(ms: Long): String = span(((ms + MIN - 1) / MIN).toInt())

/** A moment in the coming days: "23:00", "tomorrow 09:30", "Monday 09:30". */
fun moment(at: Long, now: Long): String {
    val day = dayOf(at)
    val clock = clockAt(at)
    val today = dayOf(now)
    return when {
        day == today -> time(clock.minute)
        day == today.plusDays(1) && clock.minute == 0 -> "midnight"
        day == today.plusDays(1) -> "tomorrow ${time(clock.minute)}"
        else -> "${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${time(clock.minute)}"
    }
}

/** "4:05", or "1:02:09" past an hour. Rounded up, so it reaches 0:00 exactly at the end. */
fun countdown(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val ss = (s % 60).toString().padStart(2, '0')
    return if (s < 3600) "${s / 60}:$ss" else "${s / 3600}:${(s / 60 % 60).toString().padStart(2, '0')}:$ss"
}

fun dateText(day: LocalDate): String = day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH))

fun list(items: List<String>, max: Int = Int.MAX_VALUE): String = when {
    items.isEmpty() -> ""
    items.size == 1 -> items[0]
    items.size > max -> "${items.take(max - 1).joinToString(", ")} and ${items.size - max + 1} more"
    else -> "${items.dropLast(1).joinToString(", ")} and ${items.last()}"
}

val DAY_NAMES = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

fun daysText(days: List<Int>): String {
    val set = days.toSet()
    return when {
        set.size == 7 -> "every day"
        set == setOf(1, 2, 3, 4, 5) -> "on weekdays"
        set == setOf(0, 6) -> "on weekends"
        else -> "on " + list(WEEK.filter { it in set }.map { DAY_NAMES[it].take(3) })
    }
}

fun windowText(w: Window): String = if (w.start == w.end % DAY_MIN) "all day" else "${time(w.start)} to ${time(w.end)}"

private fun hoursText(windows: List<Window>): String =
    list(windows.groupBy { it.days.sorted() }.map { (days, ws) -> "${list(ws.map(::windowText))} ${daysText(days)}" })

/** What a rule does in a few words, and what is good to know about it. */
data class Summary(val what: String, val more: String)

/** [used] is how many minutes of its daily limit are gone. */
fun Rule.summary(used: Int): Summary {
    // Hours on the same days need the days only once.
    val days = windows.map { it.days.toSet() }.distinct().singleOrNull()
    val times = if (days != null) list(windows.map(::windowText)) else hoursText(windows)
    val on = days?.let { daysText(it.toList()) }
    val whole = if (close == Close.ALL) "The whole app" else "Only feeds"
    val limit = limitMin ?: return when (timing) {
        When.ALWAYS -> Summary("Always closed", whole)
        When.DURING -> Summary("Closed $times", listOfNotNull(whole, on).joinToString(", "))
        When.EXCEPT -> Summary("Open $times", listOfNotNull(whole, on).joinToString(", "))
    }
    val hours = when (timing) {
        When.ALWAYS -> null
        When.DURING -> listOfNotNull("from $times", on).joinToString(" ")
        When.EXCEPT -> listOfNotNull("except $times", on).joinToString(" ")
    }
    return Summary("${span(limit)} a day", listOfNotNull("$used used", hours).joinToString(", "))
}

fun AppData.reason(verdict: Verdict): String {
    val rule = rules.find { it.id == verdict.by }
    val name = rule?.name?.trim().orEmpty()
    return when (verdict.why) {
        Why.SESSION -> "A focus session is running."
        Why.LIMIT -> "The daily limit of ${span(rule?.limitMin ?: 0)} is used up" + (if (name.isEmpty()) "." else " ($name).")
        Why.SCHEDULE -> if (name.isEmpty()) "One of your rules closes it now." else "Your rule \"$name\" closes it now."
        Why.PASS, null -> ""
    }
}

/** "at 23:00", "at midnight", "tomorrow at 09:30". */
fun opening(at: Long, now: Long): String = moment(at, now).let { if (it.first().isDigit() || it == "midnight") "at $it" else it }
