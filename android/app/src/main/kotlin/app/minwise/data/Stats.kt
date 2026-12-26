package app.minwise.data

import java.time.LocalDate

/** What Today shows about past days. Minutes on the targets of all rules. */
data class Day(val date: LocalDate, val minutes: Int)

fun AppData.minutesOn(day: LocalDate): Int = usage(day).let { used -> targets.sumOf { used[it] ?: 0 } } / 60

fun AppData.week(today: LocalDate): List<Day> = (6L downTo 0).map { today.minusDays(it) }.map { Day(it, minutesOn(it)) }

private val AppData.firstDay: LocalDate? get() = days.keys.minOrNull()?.let(LocalDate::parse)

/** Days in a row within the goal, counted back from today. Days before the first record do not count. */
fun AppData.daysWithinGoal(today: LocalDate): Int {
    val first = firstDay ?: return 0
    var day = today
    var count = 0
    while (day >= first && minutesOn(day) <= goalMin) {
        count++
        day = day.minusDays(1)
    }
    return count
}

/** One plain sentence about the last seven full days against the seven before. */
fun AppData.comparison(today: LocalDate): String {
    val first = firstDay ?: return "Your first day is being measured. Last week shows up here once there is one."
    fun average(from: Long, to: Long): Int = (from..to).sumOf { minutesOn(today.minusDays(it)) } / (to - from + 1).toInt()
    val known = (today.toEpochDay() - first.toEpochDay()).toInt()
    if (known < 7) {
        val left = 7 - known
        return "A weekly average appears in $left ${if (left == 1) "day" else "days"}."
    }
    val now = average(1, 7)
    if (known < 14) return "You averaged ${span(now)} a day over the last 7 days. Next week you can compare."
    val change = now - average(8, 14)
    return when {
        change == 0 -> "You averaged ${span(now)} a day over the last 7 days, the same as the week before."
        change < 0 -> "You averaged ${span(now)} a day over the last 7 days, ${span(-change)} less than the week before."
        else -> "You averaged ${span(now)} a day over the last 7 days, ${span(change)} more than the week before."
    }
}
