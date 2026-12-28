package app.minwise.data

import app.minwise.engine.Clock
import app.minwise.engine.Close
import app.minwise.engine.KeeperConfig
import app.minwise.engine.Live
import app.minwise.engine.MIN
import app.minwise.engine.Rule
import app.minwise.engine.Session
import app.minwise.engine.Stage
import app.minwise.engine.Verdict
import app.minwise.engine.focusedMin
import app.minwise.engine.lengthMs
import app.minwise.engine.nextCheckMs
import app.minwise.engine.opensAt
import app.minwise.engine.phaseAt
import app.minwise.engine.verdict
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val DEFAULT_GOAL = 90
const val KEEP_DAYS = 120L

/** This many noes within this time pause the chat. */
private const val NOES = 3
private const val NOES_WITHIN_MS = 10 * MIN

@Serializable
enum class EventKind {
    @SerialName("pass") PASS,
    /** A no from the AI. One with minutes paused the chat, one without left it open. */
    @SerialName("hold") HOLD,
    @SerialName("leave") LEAVE,
    /** Written before version 1.2.0. Data that holds one could not be read without it. */
    @SerialName("emergency") EMERGENCY,
    @SerialName("session") SESSION,
}

@Serializable
data class Event(
    val at: Long,
    val kind: EventKind,
    val target: String? = null,
    val minutes: Int = 0,
    val why: String? = null,
)

@Serializable
data class Preset(
    val id: String,
    val name: String,
    val focusMin: Int,
    val breakMin: Int = 5,
    val rounds: Int = 1,
    val targets: List<String> = emptyList(),
)

/** Everything Minwise knows. One immutable value, one file. */
@Serializable
data class AppData(
    val setupDone: Boolean = false,
    val goalMin: Int = DEFAULT_GOAL,
    val rules: List<Rule> = emptyList(),
    val live: Live = Live(),
    val keeper: KeeperConfig = KeeperConfig(),
    val presets: List<Preset> = emptyList(),
    val events: List<Event> = emptyList(),
    /** Seconds in front, by local day ("2026-12-26") and package. */
    val days: Map<String, Map<String, Int>> = emptyMap(),
)

fun clockAt(now: Long, zone: ZoneId = ZoneId.systemDefault()): Clock {
    val t = Instant.ofEpochMilli(now).atZone(zone)
    return Clock(now, t.dayOfWeek.value % 7, t.hour * 60 + t.minute)
}

fun dayOf(now: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

fun LocalDate.startMs(zone: ZoneId = ZoneId.systemDefault()): Long = atStartOfDay(zone).toInstant().toEpochMilli()

val AppData.targets: Set<String> get() = rules.flatMapTo(LinkedHashSet()) { it.targets }

fun AppData.usage(day: LocalDate): Map<String, Int> = days[day.toString()].orEmpty()

/** The rules as they act on [target]: "only feeds" closes an app whole when Minwise cannot tell its feeds apart. */
private fun AppData.rulesFor(target: String): List<Rule> =
    if (FeedApp.of(target) != null) rules
    else rules.map { if (it.close == Close.FEEDS && target in it.targets) it.copy(close = Close.ALL) else it }

fun AppData.verdictFor(target: String, now: Long, usage: Map<String, Int> = usage(dayOf(now))): Verdict =
    verdict(target, rulesFor(target), usage, live, clockAt(now))

fun AppData.nextCheckFor(target: String, now: Long, usage: Map<String, Int> = usage(dayOf(now))): Long? =
    nextCheckMs(target, rulesFor(target), usage, live, clockAt(now))

fun AppData.opensAtFor(target: String, now: Long, usage: Map<String, Int> = usage(dayOf(now))): Long? =
    opensAt(target, rulesFor(target), usage, live, clockAt(now), ::clockAt)

fun AppData.runningSession(now: Long): Session? = live.session?.takeIf { it.phaseAt(now).stage != Stage.DONE }

fun AppData.countToday(kind: EventKind, now: Long): Int {
    val midnight = dayOf(now).startMs()
    return events.count { it.kind == kind && it.at >= midnight }
}

/** Passes the AI gave today. Those earned by holding the button have no reason and do not count. */
fun AppData.aiPassesToday(now: Long): Int = copy(events = events.filter { it.why != null }).countToday(EventKind.PASS, now)

fun AppData.withPass(target: String, minutes: Int, why: String?, now: Long): AppData = copy(
    live = live.copy(passes = live.passes + (target to now + minutes * MIN), holds = live.holds - target),
    events = events + Event(now, EventKind.PASS, target, minutes, why),
)

/** Whether one more no pauses the chat. A pass or a pause starts the count again. */
fun AppData.pauses(target: String, now: Long): Boolean {
    val recent = events.filter { it.target == target && it.at > now - NOES_WITHIN_MS }
    val fresh = recent.indexOfLast { it.kind == EventKind.PASS || it.kind == EventKind.HOLD && it.minutes > 0 } + 1
    return recent.drop(fresh).count { it.kind == EventKind.HOLD } >= NOES - 1
}

fun AppData.withRefusal(target: String, pauseMin: Int, why: String?, now: Long): AppData {
    val minutes = if (pauses(target, now)) pauseMin else 0
    return copy(
        live = if (minutes > 0) live.copy(holds = live.holds + (target to now + minutes * MIN)) else live,
        events = events + Event(now, EventKind.HOLD, target, minutes, why),
    )
}

fun AppData.withLeave(target: String, now: Long): AppData = copy(events = events + Event(now, EventKind.LEAVE, target))

fun AppData.withoutPass(target: String): AppData = copy(live = live.copy(passes = live.passes - target))

fun AppData.withSession(session: Session, now: Long): AppData =
    withoutSession(now).let { it.copy(live = it.live.copy(session = session)) }

fun AppData.withoutSession(now: Long): AppData {
    val session = live.session ?: return this
    val minutes = session.focusedMin(now)
    val at = minOf(now, session.startedAt + session.lengthMs)
    return copy(
        live = live.copy(session = null),
        events = if (minutes > 0) events + Event(at, EventKind.SESSION, minutes = minutes) else events,
    )
}

fun AppData.settled(now: Long): AppData {
    val session = live.session ?: return this
    return if (session.phaseAt(now).stage == Stage.DONE) withoutSession(now) else this
}

fun AppData.withRule(rule: Rule): AppData =
    copy(rules = if (rules.any { it.id == rule.id }) rules.map { if (it.id == rule.id) rule else it } else rules + rule)

fun AppData.withUsage(day: LocalDate, target: String, seconds: Int): AppData {
    if (seconds <= 0) return this
    val key = day.toString()
    val used = days[key].orEmpty()
    return copy(days = days + (key to used + (target to (used[target] ?: 0) + seconds)))
}

fun AppData.trimmed(now: Long): AppData {
    val first = dayOf(now).minusDays(KEEP_DAYS)
    val firstKey = first.toString()
    val firstMs = first.startMs()
    return copy(
        live = live.copy(
            passes = live.passes.filterValues { it > now },
            holds = live.holds.filterValues { it > now },
        ),
        events = events.filter { it.at >= firstMs },
        days = days.filterKeys { it >= firstKey },
    )
}
