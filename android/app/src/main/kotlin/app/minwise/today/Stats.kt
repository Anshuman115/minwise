package app.minwise.today

import app.minwise.data.AppData
import app.minwise.data.QUARTERS
import app.minwise.data.span
import app.minwise.data.targets
import app.minwise.data.time
import app.minwise.data.usage
import java.time.LocalDate

data class Day(val date: LocalDate, val minutes: Int)

fun AppData.minutesOn(day: LocalDate): Int = usage(day).let { used -> targets.sumOf { used[it] ?: 0 } } / 60

fun AppData.week(today: LocalDate): List<Day> = (6L downTo 0).map { today.minusDays(it) }.map { Day(it, minutesOn(it)) }

private val AppData.firstDay: LocalDate? get() = days.keys.minOrNull()?.let(LocalDate::parse)

/** What a tile says: a word and a smaller line. */
data class Said(val word: String, val more: String)

/** The average of the full days in the last week, and how it compares with the week before once that is known. */
fun AppData.usualDay(today: LocalDate): Said {
    fun average(from: Long, to: Long): Int = (from..to).sumOf { minutesOn(today.minusDays(it)) } / (to - from + 1).toInt()
    val known = firstDay?.let { today.toEpochDay() - it.toEpochDay() } ?: 0
    if (known < 1) return Said("Day one", "The week fills up from here")
    val now = average(1, minOf(known, 7))
    if (known < 14) return Said(span(now), "on a usual day")
    val change = now - average(8, 14)
    return Said(
        span(now),
        when {
            change == 0 -> "a day, as the week before"
            change < 0 -> "a day, ${span(-change)} less than before"
            else -> "a day, ${span(change)} more than before"
        },
    )
}

/** The day so far in a few words. [line] is seconds by quarter of an hour, [minute] the minute of the day. */
fun dayWords(line: List<Int>, minute: Int): String {
    val last = line.indexOfLast { it >= 30 }
    if (last < 0) return "Nothing yet"
    val end = (last + 1) * 15
    if (minute - end >= 60) return "Quiet since ${time(end)}"
    val busiest = (0..QUARTERS - 4).maxBy { q -> (0..3).sumOf { line[q + it] } }
    // The full hour nearest to the middle of the busiest hour.
    return "Busiest around ${time((busiest * 15 + 60) / 60 * 60)}"
}

/** How the day stands against the goal. */
fun standing(used: Int, goal: Int): String = when {
    used == 0 -> "All yours"
    used > goal -> "${span(used - goal)} over"
    used == goal -> "That is all ${span(goal)}"
    used * 10 >= goal * 8 -> "${span(goal - used)} left"
    used * 2 >= goal -> "More than half used"
    else -> "Plenty left"
}
