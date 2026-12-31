package app.minwise.today

import app.minwise.data.AppData
import app.minwise.data.EventKind
import app.minwise.data.clockAt
import app.minwise.data.countToday
import app.minwise.data.dayOf
import app.minwise.data.opensAtFor
import app.minwise.data.targets
import app.minwise.data.usage
import app.minwise.data.verdictFor
import app.minwise.engine.Clock
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.MIN
import app.minwise.engine.Stretch
import app.minwise.engine.Why
import app.minwise.engine.scheduled
import app.minwise.engine.stretches
import app.minwise.engine.usedSeconds
import java.time.LocalDate

/** One chosen app as Today lists it. [opens] is null when only a change to the rules opens it. */
data class AppNow(
    val id: String,
    val minutes: Int,
    val close: Close,
    val inSession: Boolean,
    val opens: Long?,
    /** Until when a pass holds it open. */
    val passUntil: Long?,
    /** The hours today in which a rule without a limit closes it. */
    val closedHours: List<Stretch>,
    /** Of the daily limits that count at this hour, the one with the fewest minutes left. */
    val limit: Limit?,
    /** Its place among the chosen apps, which gives it its colour. */
    val place: Int,
)

data class Limit(val minutes: Int, val used: Int)

data class TodayState(
    val date: LocalDate,
    val minuteOfDay: Int,
    val hasTargets: Boolean,
    val minutes: Int,
    val goal: Int,
    /** Seconds by quarter of an hour. */
    val line: List<Int>,
    /** The chosen apps and those of a running session, most used first. */
    val apps: List<AppNow>,
    /** With nothing closed and no pass: the start of the next hours within a day. */
    val next: Long?,
    val closedHours: List<Stretch>,
    val week: List<Day>,
    val usual: Said,
    val passes: Int,
    /** How often the AI said no. */
    val noes: Int,
)

fun AppData.today(now: Long): TodayState {
    val date = dayOf(now)
    val clock = clockAt(now)
    val used = usage(date)
    val apps = appsNow(now, used, clock)
    return TodayState(
        date = date,
        minuteOfDay = clock.minute,
        hasTargets = targets.isNotEmpty(),
        minutes = minutesOn(date),
        goal = goalMin,
        line = line.on(date),
        apps = apps,
        next = if (apps.all { it.close == Close.NONE && it.passUntil == null }) nextClosing(now) else null,
        closedHours = closedHours(used, clock.day),
        week = week(date),
        usual = usualDay(date),
        passes = countToday(EventKind.PASS, now),
        noes = countToday(EventKind.HOLD, now),
    )
}

private fun AppData.appsNow(now: Long, used: Map<String, Int>, clock: Clock): List<AppNow> =
    (targets + live.session?.targets.orEmpty()).mapIndexed { place, id ->
        val verdict = verdictFor(id, now)
        val closed = verdict.close != Close.NONE
        val mine = rules.filter { it.on && id in it.targets }
        val timed = mine.filter { it.limitMin == null }
        AppNow(
            id, (used[id] ?: 0) / 60, verdict.close, verdict.why == Why.SESSION,
            opens = if (closed) opensAtFor(id, now) else null,
            passUntil = live.passes[id].takeIf { verdict.why == Why.PASS },
            closedHours = stretches { m -> timed.any { it.scheduled(clock.day, m) } },
            limit = mine.filter { it.scheduled(clock.day, clock.minute) }.mapNotNull { rule -> rule.limitMin?.let { Limit(it, rule.usedSeconds(used) / 60) } }.minByOrNull { it.minutes - it.used },
            place = place,
        )
    }.sortedByDescending { it.minutes }

private fun AppData.nextClosing(now: Long): Long? {
    val rules = rules.filter { it.on && it.limitMin == null && it.targets.isNotEmpty() }
    if (rules.isEmpty()) return null
    val from = now - now % MIN
    return (1..DAY_MIN).firstNotNullOfOrNull { m ->
        val at = from + m * MIN
        val clock = clockAt(at)
        at.takeIf { rules.any { it.scheduled(clock.day, clock.minute) } }
    }
}

private fun AppData.closedHours(used: Map<String, Int>, day: Int): List<Stretch> {
    val active = rules.filter { r -> r.on && r.targets.isNotEmpty() && r.limitMin.let { it == null || r.usedSeconds(used) >= it * 60 } }
    return stretches { m -> active.any { it.scheduled(day, m) } }
}
