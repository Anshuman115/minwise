package app.minwise.data

import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Rule
import app.minwise.engine.Verdict
import app.minwise.engine.When
import app.minwise.engine.Why
import app.minwise.engine.Window
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Whether times are written 18:30 or 6:30 PM. Follows the system, set when the app starts and comes back. */
@Volatile
var use24Hours: Boolean = true

fun time(minute: Int): String {
    val m = minute.mod(DAY_MIN)
    val mm = (m % 60).toString().padStart(2, '0')
    if (use24Hours) return "${(m / 60).toString().padStart(2, '0')}:$mm"
    val h = (m / 60) % 12
    return "${if (h == 0) 12 else h}:$mm ${if (m < DAY_MIN / 2) "AM" else "PM"}"
}

/** "42 min", "2 h", "1 h 20 min". */
fun span(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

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

/** Monday first, the way a week is read. 0 is Sunday in the data. */
val WEEK = listOf(1, 2, 3, 4, 5, 6, 0)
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

/** One line that says what a rule does. */
fun Rule.summary(): String {
    val what = if (close == Close.ALL) "Whole app" else "Feeds"
    val hours = when (timing) {
        When.ALWAYS -> ""
        When.DURING -> hoursText(windows)
        When.EXCEPT -> "except ${hoursText(windows)}"
    }
    val limit = limitMin?.let { "after ${span(it)} a day" }.orEmpty()
    val rest = listOf(limit, hours).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "always" }
    return "$what closed $rest"
}

/** Why something is closed, as a sentence. */
fun AppData.reason(verdict: Verdict): String {
    val rule = rules.find { it.id == verdict.by }
    val name = rule?.name?.trim().orEmpty()
    return when (verdict.why) {
        Why.SESSION -> "A focus session is running."
        Why.LIMIT -> "The daily limit of ${span(rule?.limitMin ?: 0)} is used up" + (if (name.isEmpty()) "." else " ($name).")
        Why.SCHEDULE -> if (name.isEmpty()) "One of your rules closes it now." else "Your rule \"$name\" closes it now."
        Why.PASS, Why.EMERGENCY, null -> ""
    }
}

/** "at 23:00", "at midnight", "tomorrow at 09:30". */
fun opening(at: Long, now: Long): String = moment(at, now).let { if (it.first().isDigit() || it == "midnight") "at $it" else it }
