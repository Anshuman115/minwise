package app.minwise.guard

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import app.minwise.data.DayLine
import app.minwise.data.QUARTERS
import app.minwise.data.Store
import app.minwise.data.addSpan
import app.minwise.data.dayOf
import app.minwise.data.startMs
import app.minwise.data.targets
import app.minwise.engine.MIN
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One entry of the system's usage log. [app] and [screen] are null for events of the whole phone. */
class Use(val at: Long, val kind: Kind, val app: String? = null, val screen: String? = null) {
    enum class Kind { SHOWN, GONE, ALL_GONE }
}

/** Seconds by day and app. [onSpan] also hears each stretch an app was in front. */
fun tally(
    log: Sequence<Use>,
    until: Long,
    zone: ZoneId,
    onSpan: (from: Long, to: Long) -> Unit = { _, _ -> },
): Map<LocalDate, Map<String, Int>> {
    class Open(val since: Long, val screens: MutableSet<String?>)

    val open = HashMap<String, Open>()
    val millis = HashMap<LocalDate, HashMap<String, Long>>()
    fun close(app: String, since: Long, end: Long) {
        onSpan(since, end)
        var from = since
        while (from < end) {
            val day = dayOf(from, zone)
            val to = minOf(end, day.plusDays(1).startMs(zone))
            millis.getOrPut(day, ::HashMap).merge(app, to - from, Long::plus)
            from = to
        }
    }
    for (use in log) {
        when (use.kind) {
            Use.Kind.SHOWN -> open.getOrPut(use.app ?: continue) { Open(use.at, HashSet()) }.screens += use.screen
            Use.Kind.GONE -> {
                val app = use.app ?: continue
                val now = open[app] ?: continue
                now.screens -= use.screen
                if (now.screens.isEmpty()) {
                    open -= app
                    close(app, now.since, use.at)
                }
            }
            Use.Kind.ALL_GONE -> {
                open.forEach { (app, it) -> close(app, it.since, use.at) }
                open.clear()
            }
        }
    }
    open.forEach { (app, it) -> close(app, it.since, until) }
    return millis.mapValues { (_, apps) -> apps.mapValues { (it.value / 1000).toInt() } }
}

object Usage {
    private const val BEFORE_MS = 180 * MIN

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Replaces the counts of the last [days] days with the system's own, which include time the service was off. */
    suspend fun refresh(context: Context, days: Int) = withContext(Dispatchers.IO) {
        if (!hasAccess(context)) return@withContext
        val now = System.currentTimeMillis()
        val first = dayOf(now).minusDays(days - 1L)
        val zone = ZoneId.systemDefault()
        // Some hours earlier, or an app that was open at midnight would have no start.
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(first.startMs(zone) - BEFORE_MS, now)
            ?: return@withContext
        val targets = Store.now.targets
        val event = UsageEvents.Event()
        val log = generateSequence { if (events.getNextEvent(event)) event else null }.mapNotNull { e ->
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED ->
                    if (e.packageName in targets) Use(e.timeStamp, Use.Kind.SHOWN, e.packageName, e.className) else null
                // Not the stop as well: it comes late, when another screen of the same class can already be in front.
                UsageEvents.Event.ACTIVITY_PAUSED ->
                    if (e.packageName in targets) Use(e.timeStamp, Use.Kind.GONE, e.packageName, e.className) else null
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN, UsageEvents.Event.DEVICE_SHUTDOWN ->
                    Use(e.timeStamp, Use.Kind.ALL_GONE)
                else -> null
            }
        }
        val today = dayOf(now)
        val quarters = IntArray(QUARTERS)
        val counted = tally(log, now, zone) { from, to -> quarters.addSpan(from, to, today, zone) }
        if (counted.isEmpty()) return@withContext
        Store.update { data ->
            // The system forgets events after some days, so a day it knows less about than Minwise keeps its count.
            val fresh = counted.map { (day, apps) ->
                val key = day.toString()
                val kept = data.days[key].orEmpty()
                key to if (day == dayOf(now)) kept + apps else kept + apps.filter { (app, s) -> s > (kept[app] ?: 0) }
            }
            // The log has when as well as how long, so it also draws today again.
            val line = if (today in counted) DayLine(today.toString(), quarters.map { it / 1000 }) else data.line
            data.copy(days = data.days + fresh, line = line)
        }
    }
}
