package app.minwise.state

import app.minwise.data.AppData
import app.minwise.data.Day
import app.minwise.data.EventKind
import app.minwise.data.clockAt
import app.minwise.data.comparison
import app.minwise.data.countToday
import app.minwise.data.dayOf
import app.minwise.data.daysWithinGoal
import app.minwise.data.minutesOn
import app.minwise.data.opensAtFor
import app.minwise.data.targets
import app.minwise.data.usage
import app.minwise.data.verdictFor
import app.minwise.data.week
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.MIN
import app.minwise.engine.Why
import app.minwise.engine.scheduled
import app.minwise.engine.usedSeconds
import java.time.LocalDate

/** A stretch of the day, in minutes. [to] is not included. */
data class Stretch(val from: Int, val to: Int)

/** Joins the minutes of a day that match into stretches. */
inline fun stretches(match: (Int) -> Boolean): List<Stretch> {
    val found = ArrayList<Stretch>()
    var from = -1
    for (m in 0..DAY_MIN) {
        val on = m < DAY_MIN && match(m)
        if (on && from < 0) from = m
        if (!on && from >= 0) {
            found += Stretch(from, m)
            from = -1
        }
    }
    return found
}

/** Apps that are closed in the same way until the same moment. [opens] is null when only a change to the rules opens them. */
data class ClosedGroup(val apps: List<String>, val close: Close, val inSession: Boolean, val opens: Long?)

/** What is closed at this moment. */
data class ClosedNow(
    /** When everything is open: the end of the emergency pass. */
    val emergencyUntil: Long?,
    val groups: List<ClosedGroup>,
    /** Apps opened by a pass, and until when. */
    val passes: Map<String, Long>,
    /** With nothing closed: the start of the next hours within a day. */
    val next: Long?,
)

/** Everything the Today screen shows, worked out from the data and the time. */
data class TodayState(
    val date: LocalDate,
    val minuteOfDay: Int,
    val hasTargets: Boolean,
    val minutes: Int,
    val goal: Int,
    /** Minutes by app, most first, apps under a minute left out. */
    val perApp: List<Pair<String, Int>>,
    val closed: ClosedNow,
    val closedHours: List<Stretch>,
    val week: List<Day>,
    val comparison: String,
    val passes: Int,
    val holds: Int,
    val daysWithinGoal: Int,
)

fun AppData.today(now: Long): TodayState {
    val date = dayOf(now)
    val clock = clockAt(now)
    val used = usage(date)
    return TodayState(
        date = date,
        minuteOfDay = clock.minute,
        hasTargets = targets.isNotEmpty(),
        minutes = minutesOn(date),
        goal = goalMin,
        perApp = targets.mapNotNull { id -> used[id]?.takeIf { it >= 60 }?.let { id to it / 60 } }.sortedByDescending { it.second },
        closed = closedNow(now),
        closedHours = closedHours(used, clock.day),
        week = week(date),
        comparison = comparison(date),
        passes = countToday(EventKind.PASS, now),
        holds = countToday(EventKind.HOLD, now),
        daysWithinGoal = daysWithinGoal(date),
    )
}

private fun AppData.closedNow(now: Long): ClosedNow {
    if (live.emergencyUntil > now) return ClosedNow(live.emergencyUntil, emptyList(), emptyMap(), null)
    val apps = targets + live.session?.targets.orEmpty()
    val verdicts = apps.associateWith { verdictFor(it, now) }
    val groups = apps.filter { verdicts.getValue(it).close != Close.NONE }
        .groupBy { ClosedGroup(emptyList(), verdicts.getValue(it).close, verdicts.getValue(it).why == Why.SESSION, opensAtFor(it, now)) }
        .map { (how, ids) -> how.copy(apps = ids) }
    val passes = live.passes.filterKeys { verdicts[it]?.why == Why.PASS }
    return ClosedNow(null, groups, passes, if (groups.isEmpty() && passes.isEmpty()) nextClosing(now) else null)
}

/** The start of the next hours without a limit, within a day. */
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

/** Today's closed hours. A rule with a limit closes nothing until its minutes are gone. */
private fun AppData.closedHours(used: Map<String, Int>, day: Int): List<Stretch> {
    val active = rules.filter { r -> r.on && r.targets.isNotEmpty() && r.limitMin.let { it == null || r.usedSeconds(used) >= it * 60 } }
    return stretches { m -> active.any { it.scheduled(day, m) } }
}
