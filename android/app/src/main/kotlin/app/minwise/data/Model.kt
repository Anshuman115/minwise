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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val DEFAULT_GOAL = 90
const val KEEP_DAYS = 120L
private const val KEEP_NOTES = 20

@Serializable
enum class EventKind {
    @SerialName("pass") PASS,
    @SerialName("hold") HOLD,
    @SerialName("leave") LEAVE,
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

/** The apps whose feeds Minwise can close without closing the app. See guard/Surfaces.kt. */
val FEED_APPS = setOf(
    "com.instagram.android",
    "com.google.android.youtube",
    "com.reddit.frontpage",
    "com.twitter.android",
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
    if (target in FEED_APPS) rules
    else rules.map { if (it.close == Close.FEEDS && target in it.targets) it.copy(close = Close.ALL) else it }

fun AppData.verdictFor(target: String, now: Long, usage: Map<String, Int> = usage(dayOf(now))): Verdict =
    verdict(target, rulesFor(target), usage, live, clockAt(now))

fun AppData.nextCheckFor(target: String, now: Long, usage: Map<String, Int> = usage(dayOf(now))): Long? =
    nextCheckMs(target, rules, usage, live, clockAt(now))

fun AppData.opensAtFor(target: String, now: Long, usage: Map<String, Int> = usage(dayOf(now))): Long? =
    opensAt(target, rulesFor(target), usage, live, clockAt(now), ::clockAt)

/** The session while it runs, or null. A finished one stays in the data until [settled]. */
fun AppData.runningSession(now: Long): Session? = live.session?.takeIf { it.phaseAt(now).stage != Stage.DONE }

fun AppData.countToday(kind: EventKind, now: Long): Int {
    val midnight = dayOf(now).startMs()
    return events.count { it.kind == kind && it.at >= midnight }
}

// Changes. Each is a pure step from one state to the next, used with Store.update.

fun AppData.withPass(target: String, minutes: Int, why: String?, now: Long): AppData = copy(
    live = live.copy(passes = live.passes + (target to now + minutes * MIN), holds = live.holds - target),
    events = events + Event(now, EventKind.PASS, target, minutes, why),
)

fun AppData.withHold(target: String, minutes: Int, why: String?, now: Long): AppData = copy(
    live = live.copy(holds = live.holds + (target to now + minutes * MIN)),
    events = events + Event(now, EventKind.HOLD, target, minutes, why),
)

fun AppData.withLeave(target: String, now: Long): AppData = copy(events = events + Event(now, EventKind.LEAVE, target))

fun AppData.withoutPass(target: String): AppData = copy(live = live.copy(passes = live.passes - target))

fun AppData.withEmergency(minutes: Int, now: Long): AppData = withoutSession(now).let {
    it.copy(
        live = it.live.copy(emergencyUntil = now + minutes * MIN),
        events = it.events + Event(now, EventKind.EMERGENCY, minutes = minutes),
    )
}

fun AppData.withoutEmergency(): AppData = copy(live = live.copy(emergencyUntil = 0))

fun AppData.withSession(session: Session, now: Long): AppData =
    withoutSession(now).let { it.copy(live = it.live.copy(session = session)) }

/** Ends the session, now or at the time it finished by itself, and records the focus minutes that were done. */
fun AppData.withoutSession(now: Long): AppData {
    val session = live.session ?: return this
    val minutes = session.focusedMin(now)
    val at = minOf(now, session.startedAt + session.lengthMs)
    return copy(
        live = live.copy(session = null),
        events = if (minutes > 0) events + Event(at, EventKind.SESSION, minutes = minutes) else events,
    )
}

/** Closes a session that has run out. Safe to call at any time. */
fun AppData.settled(now: Long): AppData {
    val session = live.session ?: return this
    return if (session.phaseAt(now).stage == Stage.DONE) withoutSession(now) else this
}

fun AppData.withNote(note: String): AppData {
    if (note.isBlank() || keeper.memory.any { it.equals(note, ignoreCase = true) }) return this
    return copy(keeper = keeper.copy(memory = (keeper.memory + note).takeLast(KEEP_NOTES)))
}

fun AppData.withUsage(day: LocalDate, target: String, seconds: Int): AppData {
    if (seconds <= 0) return this
    val key = day.toString()
    val used = days[key].orEmpty()
    return copy(days = days + (key to used + (target to (used[target] ?: 0) + seconds)))
}

/** Drops what is too old to show and passes and holds that have ended. */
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
