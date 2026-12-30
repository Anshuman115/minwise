package app.minwise.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import app.minwise.access.ServiceOff
import app.minwise.access.openAccessibilitySettings
import app.minwise.access.rememberAccess
import app.minwise.data.AppData
import app.minwise.data.QUARTERS
import app.minwise.data.Store
import app.minwise.data.dateText
import app.minwise.data.list
import app.minwise.data.moment
import app.minwise.data.opening
import app.minwise.data.span
import app.minwise.data.time
import app.minwise.data.withoutPass
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Stretch
import app.minwise.gate.GateActivity
import app.minwise.kit.AppIcon
import app.minwise.kit.Divide
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.Light
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.Page
import app.minwise.kit.QuietButton
import app.minwise.kit.SkyBox
import app.minwise.kit.TapIcon
import app.minwise.kit.Type
import app.minwise.kit.WIDTH
import app.minwise.kit.goalLight
import app.minwise.kit.rememberAppName
import app.minwise.kit.rememberNow
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.exp
import kotlin.math.roundToInt

@Composable
fun TodayScreen(data: AppData, onSettings: () -> Unit, onRules: () -> Unit) {
    val context = LocalContext.current
    val now by rememberNow()
    val access = rememberAccess()
    val today = remember(data, now) { data.today(now) }
    Page(header = { Head(today, onSettings) }) {
        // The land is a circle, so at the sides it starts lower than in the middle.
        Spacer(Modifier.height(36.dp))
        if (!access.service) ServiceOff(Modifier.padding(bottom = 24.dp)) { context.openAccessibilitySettings() }
        if (!today.hasTargets) {
            Text(
                "Pick the apps with the feeds you want closed, and when. Their minutes then show up here.",
                style = Type.body, color = Mw.colors.text,
            )
            MainButton("Make a rule", onRules, Modifier.padding(top = 24.dp).fillMaxWidth())
            return@Page
        }
        YourDay(today)
        Apps(today, now)
        Heading("Last seven days")
        Week(today.week, today.goal)
        Text(today.comparison, Modifier.padding(top = 24.dp), style = Type.body, color = Mw.colors.text)
        Counts(today.passes, today.noes, today.daysWithinGoal)
    }
}

@Composable
private fun Head(today: TodayState, onSettings: () -> Unit) {
    val c = Mw.colors
    val over = today.minutes > today.goal
    val count = if (over) today.minutes - today.goal else today.goal - today.minutes
    val words = if (over) "min over your ${span(today.goal)}" else "min left today"
    val top = max(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 4.dp, 34.dp)
    SkyBox(if (today.hasTargets) goalLight(today.minutes, today.goal) else Light()) {
        Box(Modifier.widthIn(max = WIDTH).fillMaxWidth().padding(top = top - 12.dp)) {
            Text(dateText(today.date), Modifier.align(Alignment.Center).padding(horizontal = 56.dp), style = Type.small, color = c.muted, textAlign = TextAlign.Center)
            TapIcon(Icons.Settings, "Settings", onSettings, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), tint = c.muted)
        }
        if (today.hasTargets) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).semantics(mergeDescendants = true) { heading() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Num("$count", Type.LARGE, Modifier.padding(top = 4.dp))
                Text(words, style = Type.body, color = c.text, textAlign = TextAlign.Center)
            }
        } else {
            Text(
                "Nothing to measure yet", Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp).semantics { heading() },
                style = Type.head, color = c.text, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(86.dp))
    }
}

@Composable
private fun YourDay(today: TodayState) {
    val hours = when (val closed = today.closedHours) {
        emptyList<Stretch>() -> "No closed hours today."
        listOf(Stretch(0, DAY_MIN)) -> "Closed all day."
        else -> "Closed ${list(closed.map { "${time(it.from)} to ${if (it.to == DAY_MIN) "midnight" else time(it.to)}" })}."
    }
    val used = if (today.minutes > 0) "${span(today.minutes)} in feeds" else "No time in feeds yet"
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text("Your day", Modifier.weight(1f).semantics { heading() }, style = Type.title, color = Mw.colors.text)
        Note(used)
    }
    Curve(today, Modifier.padding(top = 8.dp, bottom = 8.dp).semantics { contentDescription = "$used. $hours It is ${time(today.minuteOfDay)}." })
}

/** The day as one smooth line: a bell for every quarter of an hour, with the closed hours ruled under it. */
@Composable
private fun Curve(today: TodayState, modifier: Modifier) {
    val c = Mw.colors
    val measurer = rememberTextMeasurer()
    val labels = Type.tiny.copy(fontSize = 12.sp, color = c.muted)
    Spacer(modifier.fillMaxWidth().height(116.dp).drawWithCache {
        val wide = size.width
        val high = 84.dp.toPx()
        fun x(minute: Float) = minute / DAY_MIN * wide
        val level = FloatArray(SAMPLES + 1) { i ->
            val at = i * DAY_MIN / SAMPLES.toFloat()
            var sum = 0f
            for (q in 0 until QUARTERS) {
                val seconds = today.line[q]
                if (seconds == 0) continue
                val off = (at - q * 15 - 7.5f) / 42
                sum += seconds / 60f * exp(-off * off)
            }
            sum
        }
        val peak = maxOf(16f, level.max())
        fun y(value: Float) = high - 3.dp.toPx() - value / peak * (high - 16.dp.toPx())
        val cut = (today.minuteOfDay.toFloat() / DAY_MIN * SAMPLES).roundToInt()
        val line = Path().apply {
            for (i in 0..cut) {
                val px = x(i * DAY_MIN / SAMPLES.toFloat())
                if (i == 0) moveTo(px, y(level[0])) else lineTo(px, y(level[i]))
            }
        }
        val now = Offset(x(cut * DAY_MIN / SAMPLES.toFloat()), y(level[cut]))
        val area = Path().apply {
            addPath(line)
            lineTo(now.x, high)
            lineTo(0f, high)
            close()
        }
        val wash = Brush.verticalGradient(listOf(c.cool.copy(alpha = .38f), c.cool.copy(alpha = 0f)), endY = high)
        val rule = high + 6.dp.toPx()
        val hair = 2.dp.toPx()
        val marks = listOf(0, 6, 12, 18, 24).map { it to measurer.measure("$it", labels) }
        onDrawBehind {
            drawPath(area, wash)
            drawPath(line, c.cool, style = Stroke(1.75.dp.toPx(), join = StrokeJoin.Round))
            drawLine(c.line, Offset(0f, rule), Offset(wide, rule), hair)
            today.closedHours.forEach {
                drawLine(c.stop, Offset(x(it.from.toFloat()), rule), Offset(x(it.to.toFloat()), rule), hair, StrokeCap.Round)
            }
            drawCircle(c.cool.copy(alpha = .22f), 8.dp.toPx(), now)
            drawCircle(c.text, 3.5.dp.toPx(), now)
            marks.forEach { (hour, text) ->
                val left = (x(hour * 60f) - text.size.width * hour / 24f).coerceIn(0f, wide - text.size.width)
                drawText(text, topLeft = Offset(left, high + 14.dp.toPx()))
            }
        }
    })
}

private const val SAMPLES = 160

@Composable
private fun Apps(today: TodayState, now: Long) {
    if (today.apps.all { it.close == Close.NONE && it.passUntil == null }) {
        Note(
            if (today.next == null) "Nothing is closed, and no rule is due in the next day."
            else "Nothing is closed. The next hours start ${opening(today.next, now)}.",
            Modifier.padding(vertical = 8.dp),
        )
    }
    today.apps.forEach { AppLine(it, now) }
}

/** An app with its state and minutes. A closed one is tapped to ask for it. */
@Composable
private fun AppLine(app: AppNow, now: Long) {
    val c = Mw.colors
    val context = LocalContext.current
    val name = rememberAppName(app.id)
    val closed = app.close != Close.NONE
    val state = when {
        app.passUntil != null -> "Open until ${moment(app.passUntil, now)}"
        !closed -> "Open"
        app.inSession -> "Closed for your session"
        else -> {
            val what = if (app.close == Close.FEEDS) "Feeds closed" else "Closed"
            if (app.opens == null) "$what all day" else "$what until ${moment(app.opens, now)}"
        }
    }
    val ask = if (closed && !app.inSession) {
        Modifier.clickable(onClickLabel = "Open for a while") { context.startActivity(GateActivity.direct(context, app.id)) }
    } else Modifier
    Row(
        Modifier.fillMaxWidth().then(ask).heightIn(min = 58.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        AppIcon(app.id, 34.dp)
        Column(Modifier.weight(1f)) {
            Text(name, style = Type.row, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state, style = Type.small, color = if (closed) c.muted else c.warm)
        }
        Text(span(app.minutes), style = Type.body, color = c.text)
        if (app.passUntil != null) QuietButton("End now", { Store.update { it.withoutPass(app.id) } }, color = c.text)
    }
}

/** Thin stems, one a day, and the goal as a dashed line across them. */
@Composable
private fun Week(days: List<Day>, goal: Int) {
    val c = Mw.colors
    val most = maxOf(goal * 4 / 3f, days.maxOf { it.minutes } * 1.05f)
    val tall = 128.dp
    val top = 8.dp
    Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, day ->
                val current = i == days.lastIndex
                val name = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                val color = when {
                    day.minutes > goal -> c.stop
                    current -> c.warm
                    else -> c.cool
                }
                Column(
                    Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${if (current) "Today" else name}, ${span(day.minutes)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().padding(top = top).height(tall)) {
                        val head = size.height * (1 - day.minutes / most)
                        val mid = size.width / 2
                        drawLine(
                            Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), head, head + (size.height - head) * 1.3f),
                            Offset(mid, head), Offset(mid, size.height), 3.dp.toPx(), StrokeCap.Round,
                        )
                        if (day.minutes > 0) drawCircle(color, 4.dp.toPx(), Offset(mid, head))
                    }
                    Fit("${day.minutes}", c.text, Modifier.padding(top = 8.dp))
                    Fit(if (current) "Today" else name.take(3), c.muted)
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().padding(top = top).height(tall)) {
            val y = size.height * (1 - goal / most)
            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            drawLine(c.muted.copy(alpha = .6f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dash)
        }
    }
    Note("Minutes a day. The dashed line is your goal of ${span(goal)}.", Modifier.padding(top = 12.dp))
}

/** A word under a stem, smaller where large text would not fit a seventh of the width. */
@Composable
private fun Fit(text: String, color: Color, modifier: Modifier = Modifier) {
    BasicText(
        text, modifier.fillMaxWidth().padding(horizontal = 1.dp), Type.small.copy(color = color, textAlign = TextAlign.Center),
        maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, 14.sp),
    )
}

@Composable
private fun Counts(passes: Int, noes: Int, days: Int) {
    Spacer(Modifier.height(24.dp))
    Divide()
    Row(Modifier.padding(top = 16.dp).fillMaxWidth()) {
        Count(passes, if (passes == 1) "pass today" else "passes today", Modifier.weight(1f))
        Count(noes, if (noes == 1) "time the AI said no" else "times the AI said no", Modifier.weight(1f))
        Count(days, if (days == 1) "day within goal" else "days within goal in a row", Modifier.weight(1f))
    }
}

@Composable
private fun Count(value: Int, label: String, modifier: Modifier) {
    Column(modifier.padding(end = 8.dp).semantics(mergeDescendants = true) {}) {
        Text("$value", style = Type.figure, color = Mw.colors.text)
        Note(label)
    }
}
