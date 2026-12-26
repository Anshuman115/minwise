package app.minwise.engine

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The rule model. Pure functions, mirrored by extension/src/engine.ts and tested by shared/vectors.json. */

@Serializable
data class Window(val days: List<Int>, val start: Int, val end: Int)

/** Ordered from open to closed, so the strictest close is the greatest. */
@Serializable
enum class Close {
    @SerialName("none") NONE,
    @SerialName("feeds") FEEDS,
    @SerialName("all") ALL,
}

@Serializable
enum class When {
    @SerialName("always") ALWAYS,
    @SerialName("during") DURING,
    @SerialName("except") EXCEPT,
}

@Serializable
data class Rule(
    val id: String,
    val name: String = "",
    val on: Boolean = true,
    val targets: List<String> = emptyList(),
    val close: Close = Close.FEEDS,
    @SerialName("when") val timing: When = When.ALWAYS,
    val windows: List<Window> = emptyList(),
    val limitMin: Int? = null,
)

@Serializable
data class Session(
    val targets: List<String>,
    val startedAt: Long,
    val focusMin: Int,
    val breakMin: Int = 0,
    val rounds: Int = 1,
)

@Serializable
data class Live(
    val passes: Map<String, Long> = emptyMap(),
    val holds: Map<String, Long> = emptyMap(),
    val emergencyUntil: Long = 0,
    val session: Session? = null,
)

/** A moment: epoch milliseconds, local day of the week (0 is Sunday) and local minute of the day. */
data class Clock(val now: Long, val day: Int, val minute: Int)

enum class Why { EMERGENCY, SESSION, PASS, SCHEDULE, LIMIT }

data class Verdict(val close: Close, val why: Why?, val by: String?)

const val MIN = 60_000L
const val DAY_MIN = 1440
private const val WEEK_MIN = 7 * DAY_MIN

/** Monday first, the way a week is read. 0 is Sunday in the data. */
val WEEK = listOf(1, 2, 3, 4, 5, 6, 0)

/** 09:30 to 11:00, 19:15 to 23:00 and 23:45 to 03:00, every day. */
val MY_HOURS = listOf(Window(WEEK, 570, 660), Window(WEEK, 1155, 1380), Window(WEEK, 1425, 180))

val Window.length: Int get() = if (end > start) end - start else end - start + DAY_MIN

fun inWindows(windows: List<Window>, day: Int, minute: Int): Boolean = windows.any { w ->
    val end = w.start + w.length
    (day in w.days && minute >= w.start && minute < end) ||
        ((day + 6) % 7 in w.days && minute + DAY_MIN < end)
}

/** A stretch of the day, in minutes. [to] is not included. */
data class Stretch(val from: Int, val to: Int)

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

/** Minutes until [inWindows] changes, or null when it never does. */
fun flipIn(windows: List<Window>, day: Int, minute: Int): Int? {
    val at = day * DAY_MIN + minute
    val active = inWindows(windows, day, minute)
    return windows
        .flatMap { w -> w.days.flatMap { d -> listOf(d * DAY_MIN + w.start, d * DAY_MIN + w.start + w.length) } }
        .map { edge -> (edge - at).mod(WEEK_MIN).let { if (it == 0) WEEK_MIN else it } }
        .sorted()
        .firstOrNull { wait ->
            val then = (at + wait) % WEEK_MIN
            inWindows(windows, then / DAY_MIN, then % DAY_MIN) != active
        }
}

enum class Stage { FOCUS, BREAK, DONE }

data class Phase(val stage: Stage, val round: Int, val leftMs: Long)

val Session.lengthMs: Long get() = (rounds.toLong() * focusMin + (rounds - 1L) * breakMin) * MIN

fun Session.phaseAt(now: Long): Phase {
    val elapsed = now - startedAt
    if (elapsed >= lengthMs) return Phase(Stage.DONE, rounds, 0)
    val focus = focusMin * MIN
    val cycle = focus + breakMin * MIN
    val round = (elapsed / cycle).toInt() + 1
    val into = elapsed % cycle
    return if (into < focus) Phase(Stage.FOCUS, round, focus - into) else Phase(Stage.BREAK, round, cycle - into)
}

fun Session.focusedMin(now: Long): Int {
    val phase = phaseAt(now)
    val before = (phase.round - 1L) * focusMin
    return when (phase.stage) {
        Stage.DONE -> rounds * focusMin
        Stage.BREAK -> (before + focusMin).toInt()
        Stage.FOCUS -> (before + (focusMin * MIN - phase.leftMs) / MIN).toInt()
    }
}

fun Rule.scheduled(day: Int, minute: Int): Boolean =
    timing == When.ALWAYS || inWindows(windows, day, minute) == (timing == When.DURING)

fun Rule.usedSeconds(usage: Map<String, Int>): Int = targets.sumOf { usage[it] ?: 0 }

fun verdict(target: String, rules: List<Rule>, usage: Map<String, Int>, live: Live, at: Clock): Verdict {
    if (live.emergencyUntil > at.now) return Verdict(Close.NONE, Why.EMERGENCY, null)
    val session = live.session
    if (session != null && target in session.targets && session.phaseAt(at.now).stage == Stage.FOCUS) {
        return Verdict(Close.ALL, Why.SESSION, null)
    }
    if ((live.passes[target] ?: 0) > at.now) return Verdict(Close.NONE, Why.PASS, null)

    var found = Verdict(Close.NONE, null, null)
    for (rule in rules) {
        if (!rule.on || target !in rule.targets || !rule.scheduled(at.day, at.minute)) continue
        val limit = rule.limitMin
        if (limit != null && rule.usedSeconds(usage) < limit * 60) continue
        val next = Verdict(rule.close, if (limit == null) Why.SCHEDULE else Why.LIMIT, rule.id)
        if (rule.close == Close.ALL) return next
        if (found.close == Close.NONE) found = next
    }
    return found
}

/** Milliseconds to the next full hour. Nothing that counts in local time looks past it, because summer time moves the clock by one. */
private fun Clock.toFullHour(): Long = (60 - minute % 60) * MIN - now.mod(MIN)

/** When to look again because of the clock alone: at the end of a phase, and for the hours of the rules. */
private fun clockWaits(target: String, rules: List<Rule>, live: Live, at: Clock): List<Long> = buildList {
    live.session?.let { if (target in it.targets) add(it.phaseAt(at.now).leftMs) }
    for (rule in rules) {
        if (!rule.on || target !in rule.targets || rule.timing == When.ALWAYS) continue
        flipIn(rule.windows, at.day, at.minute)?.let { add(minOf(it * MIN - at.now.mod(MIN), at.toFullHour())) }
    }
}.filter { it > 0 }

/** Milliseconds until the verdict for [target] can change on its own while the target is in use. */
fun nextCheckMs(target: String, rules: List<Rule>, usage: Map<String, Int>, live: Live, at: Clock): Long? {
    val waits = clockWaits(target, rules, live, at).toMutableList()
    fun until(time: Long?) {
        if (time != null && time > at.now) waits += time - at.now
    }
    until(live.emergencyUntil)
    until(live.passes[target])
    for (rule in rules) {
        val limit = rule.limitMin
        if (!rule.on || target !in rule.targets || limit == null) continue
        val left = limit * 60 - rule.usedSeconds(usage)
        waits += if (left > 0) left * 1000L else at.toFullHour()
    }
    return waits.minOrNull()?.coerceAtLeast(250)
}

/**
 * When [target] opens further than it is now if nobody touches anything, as epoch milliseconds. Null when it is open,
 * or when only a change to the rules opens it. [clockAt] turns epoch milliseconds into local time.
 */
fun opensAt(
    target: String,
    rules: List<Rule>,
    usage: Map<String, Int>,
    live: Live,
    at: Clock,
    clockAt: (Long) -> Clock,
): Long? {
    val now = verdict(target, rules, usage, live, at).close
    if (now == Close.NONE) return null
    var then = at
    var used = usage
    val horizon = at.now + 8L * DAY_MIN * MIN
    while (then.now < horizon) {
        val next = clockAt(then.now + (clockWaits(target, rules, live, then) + then.toFullHour()).min())
        if (next.day != then.day) used = emptyMap()
        then = next
        if (verdict(target, rules, used, live, then).close < now) return then.now
    }
    return null
}
