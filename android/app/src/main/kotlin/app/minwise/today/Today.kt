package app.minwise.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.minwise.access.ServiceOff
import app.minwise.access.openAccessibilitySettings
import app.minwise.access.rememberAccess
import app.minwise.data.AppData
import app.minwise.data.Store
import app.minwise.data.dateText
import app.minwise.data.list
import app.minwise.data.moment
import app.minwise.data.opening
import app.minwise.data.span
import app.minwise.data.time
import app.minwise.data.withoutEmergency
import app.minwise.data.withoutPass
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Stretch
import app.minwise.gate.GateActivity
import app.minwise.kit.AppIcon
import app.minwise.kit.AppIcons
import app.minwise.kit.Case
import app.minwise.kit.DayTape
import app.minwise.kit.Divide
import app.minwise.kit.Engraving
import app.minwise.kit.HangingTape
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.LineButton
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.QuietButton
import app.minwise.kit.TapIcon
import app.minwise.kit.TapeBar
import app.minwise.kit.Type
import app.minwise.kit.rememberAppName
import app.minwise.kit.rememberNow
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayScreen(data: AppData, onSettings: () -> Unit, onRules: () -> Unit) {
    val context = LocalContext.current
    val now by rememberNow()
    val access = rememberAccess()
    val today = remember(data, now) { data.today(now) }
    Page("Today", showHeader = false) {
        if (!today.hasTargets) {
            val c = Mw.colors
            Column(Modifier.fillMaxWidth().clip(Mw.panel).background(c.case).padding(16.dp)) {
                MeterDate(dateText(today.date), onSettings)
                Case(false, Modifier.align(Alignment.End).widthIn(max = 124.dp).fillMaxWidth(.4f).padding(vertical = 12.dp))
                Engraving(onFace = true)
                Text("Nothing to measure yet", Modifier.padding(top = 8.dp), style = Type.head, color = c.faceInk)
                Text(
                    "Pick the apps with the feeds you want closed, and when. Their minutes then show up here as tape.",
                    Modifier.padding(top = 8.dp), style = Type.body, color = c.faceMuted,
                )
                MainButton("Make a rule", onRules, Modifier.padding(top = 16.dp))
            }
            if (!access.service) ServiceOff { context.openAccessibilitySettings() }
            return@Page
        }
        Total(today.minutes, today.goal, dateText(today.date), onSettings)
        if (!access.service) ServiceOff { context.openAccessibilitySettings() }
        PerApp(today.perApp)
        ClosedNow(today.closed, now)
        Hours(today.closedHours, today.minuteOfDay)
        Heading("This week")
        Week(today.week, today.goal)
        Text(today.comparison, Modifier.padding(top = 16.dp), style = Type.body, color = Mw.colors.text)
        Counts(today.passes, today.holds, today.daysWithinGoal)
    }
}

/** Lets a child reach the left edge of the screen, past the page's margin. */
private fun Modifier.fromEdge() = layout { measurable, constraints ->
    val margin = 16.dp.roundToPx()
    val wide = constraints.maxWidth + margin * 2
    val placed = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, placed.height) { placed.place(-margin, 0) }
}

@Composable
private fun Total(minutes: Int, goal: Int, date: String, onSettings: () -> Unit) {
    val c = Mw.colors
    val left = goal - minutes
    val rest = if (left >= 0) "${span(left)} left of ${span(goal)}" else "${span(-left)} over ${span(goal)}"
    Column(Modifier.fromEdge().fillMaxWidth().background(c.case).padding(top = 4.dp, bottom = 16.dp)) {
        MeterDate(date, onSettings)
        Engraving(Modifier.padding(horizontal = 16.dp), onFace = true)
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clearAndSetSemantics {
                heading()
                contentDescription = "Today, ${span(minutes)}, $rest"
            },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row {
                Text("$minutes", Modifier.alignByBaseline(), style = Type.n72, color = c.faceInk)
                Text(" min", Modifier.alignByBaseline(), style = Type.title, color = c.faceInk)
            }
            Note(rest, Modifier.align(Alignment.Bottom).padding(bottom = 8.dp), c.faceMuted)
        }
        TapeBar(minutes.toFloat(), maxOf(goal * 1.14f, minutes * 1.05f), 70.dp,
            Modifier.padding(start = 16.dp, top = 4.dp), goal = goal, withCase = true, onFace = true)
    }
}

@Composable
private fun MeterDate(date: String, onSettings: () -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Note(date, Modifier.weight(1f), c.faceMuted)
        TapIcon(Icons.Settings, "Settings", onSettings, tint = c.faceInk)
    }
}

@Composable
private fun PerApp(rows: List<Pair<String, Int>>) {
    if (rows.isEmpty()) return
    val most = rows.first().second.toFloat()
    Column(Modifier.padding(top = 16.dp)) {
        rows.forEach { (id, minutes) ->
            val name = rememberAppName(id)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics { contentDescription = "$name, ${span(minutes)}" },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                AppIcon(id, 28.dp)
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(name, Modifier.weight(1f), style = Type.small, color = Mw.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(span(minutes), style = Type.n16, color = Mw.colors.text)
                    }
                    TapeBar(minutes.toFloat(), maxOf(most, 15f), 20.dp)
                }
            }
        }
    }
}

@Composable
private fun ClosedNow(closed: ClosedNow, now: Long) {
    val c = Mw.colors
    val context = LocalContext.current
    Heading("Closed now")
    if (closed.emergencyUntil != null) {
        OpenRow("Everything is open until ${moment(closed.emergencyUntil, now)}.", "End now") { Store.update { it.withoutEmergency() } }
        return
    }
    if (closed.groups.isEmpty() && closed.passes.isEmpty()) {
        Text(
            if (closed.next == null) "Nothing is closed, and no rule is due in the next day." else "Nothing. The next hours start ${opening(closed.next, now)}.",
            style = Type.body, color = c.text,
        )
        return
    }
    Panel {
        closed.groups.forEachIndexed { i, group ->
            if (i > 0) Divide()
            val ids = group.apps
            val names = list(ids.map { rememberAppName(it) }, 3)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (ids.size == 1) AppIcon(ids[0], 28.dp)
                Column(Modifier.weight(1f)) {
                    if (ids.size > 1) Box(Modifier.padding(bottom = 8.dp)) { AppIcons(ids, 32.dp) }
                    Text(if (group.close == Close.FEEDS) "Feeds in $names" else names, style = Type.strong, color = c.stop)
                    Note(
                        when {
                            group.inSession -> "Closed for your session"
                            group.opens == null -> "Closed all day, every day"
                            else -> "Until ${moment(group.opens, now)}"
                        } + if (ids.size > 1 && !group.inSession) ". Open the app to check in." else "",
                    )
                }
                if (ids.size == 1 && !group.inSession) {
                    LineButton("Check in", { context.startActivity(GateActivity.direct(context, ids[0])) })
                }
            }
        }
        closed.passes.entries.forEachIndexed { i, (id, until) ->
            if (i > 0 || closed.groups.isNotEmpty()) Divide()
            OpenRow("${rememberAppName(id)} is open until ${moment(until, now)}.", "End now", Modifier.padding(start = 16.dp, end = 4.dp)) {
                Store.update { it.withoutPass(id) }
            }
        }
    }
}

@Composable
private fun OpenRow(text: String, action: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = Type.body, color = Mw.colors.text)
        QuietButton(action, onClick)
    }
}

@Composable
private fun Hours(closed: List<Stretch>, minute: Int) {
    val words = when {
        closed.isEmpty() -> "No closed hours today."
        closed.size == 1 && closed[0] == Stretch(0, DAY_MIN) -> "Closed all day."
        else -> "Closed ${list(closed.map { "${time(it.from)} to ${if (it.to == DAY_MIN) "midnight" else time(it.to)}" })}."
    }
    Heading("The day so far")
    DayTape(closed, minute, Modifier.clearAndSetSemantics { contentDescription = "It is ${time(minute)}." })
    Note(words, Modifier.padding(top = 8.dp))
}

@Composable
private fun Week(days: List<Day>, goal: Int) {
    val c = Mw.colors
    val most = maxOf(goal * 1.3f, days.maxOf { it.minutes } * 1.05f)
    val tall = 150.dp
    Spacer(Modifier.fillMaxWidth().height(4.dp).background(c.muted))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        days.forEachIndexed { i, day ->
            val current = i == days.lastIndex
            val name = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${if (current) "Today" else name}, ${span(day.minutes)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HangingTape(day.minutes, most, 28.dp, goal, Modifier.fillMaxWidth().height(tall))
                Text("${day.minutes}", Modifier.padding(top = 4.dp), style = Type.n16, color = c.text)
                Text(if (current) "Today" else name.take(3), style = Type.tiny, color = if (current) c.text else c.muted)
            }
        }
    }
    Note("Minutes a day. The line is your goal of ${span(goal)}.", Modifier.padding(top = 8.dp))
}

@Composable
private fun Counts(passes: Int, holds: Int, days: Int) {
    Divide(0.dp)
    Row(Modifier.padding(top = 8.dp).fillMaxWidth()) {
        Count(passes, if (passes == 1) "pass today" else "passes today", Modifier.weight(1f))
        Count(holds, if (holds == 1) "hold today" else "holds today", Modifier.weight(1f))
        Count(days, if (days == 1) "day within goal" else "days within goal in a row", Modifier.weight(1f))
    }
}

@Composable
private fun Count(value: Int, label: String, modifier: Modifier) {
    Column(modifier.padding(end = 8.dp).semantics(mergeDescendants = true) {}) {
        Text("$value", style = Type.n28, color = Mw.colors.text)
        Note(label)
    }
}
