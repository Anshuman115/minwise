package app.minwise.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.minwise.access.ServiceOff
import app.minwise.access.openAccessibilitySettings
import app.minwise.access.rememberAccess
import app.minwise.apps.AppIcon
import app.minwise.apps.rememberAppName
import app.minwise.data.AppData
import app.minwise.data.Apps
import app.minwise.data.Store
import app.minwise.data.list
import app.minwise.data.moment
import app.minwise.data.opening
import app.minwise.data.span
import app.minwise.data.time
import app.minwise.data.use24Hours
import app.minwise.data.withoutPass
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Stretch
import app.minwise.gate.GateActivity
import app.minwise.kit.DayCurve
import app.minwise.kit.Dim
import app.minwise.kit.GlassButton
import app.minwise.kit.HoursStrip
import app.minwise.kit.Hue
import app.minwise.kit.Icons
import app.minwise.kit.Ink
import app.minwise.kit.LimitDashes
import app.minwise.kit.LogoSize
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.Page
import app.minwise.kit.Photo
import app.minwise.kit.Space
import app.minwise.kit.TapIcon
import app.minwise.kit.Tile
import app.minwise.kit.TopLine
import app.minwise.kit.Type
import app.minwise.kit.dayCurve
import app.minwise.kit.minuteArc
import app.minwise.kit.rememberNow
import app.minwise.kit.weekBars
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayScreen(data: AppData, onSettings: () -> Unit, onNewRule: () -> Unit) {
    val context = LocalContext.current
    val now by rememberNow()
    val access = rememberAccess()
    val today = remember(data, now) { data.today(now) }
    val weekday = today.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    Page(photo = Photo.PEAK, header = {
        TopLine(weekday) { TapIcon(Icons.Settings, "Settings", onSettings) }
        Standing(today, now, access.service)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (!access.service) ServiceOff { context.openAccessibilitySettings() }
            if (!today.hasTargets) {
                Tile(glow = null) {
                    Text("Choose the apps with the feeds you want closed, and when. Their minutes then show up here.", style = Type.body, color = Mw.colors.text)
                    MainButton("Make a rule", onNewRule, Modifier.padding(top = Space.lg).fillMaxWidth())
                }
                return@Column
            }
            YourDay(today)
            val week: @Composable RowScope.() -> Unit = { WeekTile(today, Modifier.weight(1f).fillMaxHeight()) }
            today.apps.chunked(2).forEach { pair ->
                Pair {
                    pair.forEach { AppTile(it, today.minuteOfDay, now, Modifier.weight(1f).fillMaxHeight()) }
                    // The week fills the place beside a last single app.
                    if (pair.size == 1) week()
                }
            }
            if (today.apps.size % 2 == 0) Pair { week() }
            if (today.passes + today.noes > 0) Note(
                "${today.passes} ${if (today.passes == 1) "pass" else "passes"} and ${today.noes} ${if (today.noes == 1) "no" else "noes"} today",
                Modifier.padding(top = Space.sm).fillMaxWidth(), align = TextAlign.Center,
            )
        }
    }
}

/** Two tiles of one height. */
@Composable
private fun Pair(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Space.md), content = content)

/** The minutes used today against the goal, and what happens next. It leaves room for the mountain. */
@Composable
private fun Standing(today: TodayState, now: Long, on: Boolean) {
    val c = Mw.colors
    val window = LocalWindowInfo.current.containerSize
    val room = with(LocalDensity.current) { (if (window.width > window.height) window.height * .1f else window.height * .2f).toDp() }
    Column(
        Modifier.widthIn(max = Dim.card).fillMaxWidth().padding(horizontal = Space.xl).semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (today.hasTargets) {
            Num(
                "${today.minutes}", Type.TOTAL,
                Modifier.padding(top = Space.xl).fillMaxWidth().drawBehind { minuteArc(today.minutes, today.goal) }.padding(top = Space.x4 + Space.sm),
            )
            Text("of ${today.goal} minutes", style = Type.label, color = c.text)
            Text(standing(today.minutes, today.goal), Modifier.padding(top = Space.xl), style = Type.head, color = c.text, textAlign = TextAlign.Center)
            next(today, now)?.takeIf { on }?.let {
                Text(it, Modifier.padding(top = Space.sm), style = Type.body, color = c.text, textAlign = TextAlign.Center)
            }
        } else {
            Text("Nothing to measure yet", Modifier.padding(top = Space.x5), style = Type.head, color = c.text, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(room))
    }
}

/** What opens next, or when the next hours close something. */
@Composable
private fun next(today: TodayState, now: Long): String? {
    val context = LocalContext.current
    val first = today.apps.mapNotNull { it.opens }.minOrNull()
    if (first == null) return today.next?.let { "Your next closed hours start ${opening(it, now)}." }
    val names = today.apps.filter { it.opens == first }.map { Apps.name(context, it.id) }
    return "${list(names, 2)} ${if (names.size == 1) "opens" else "open"} ${opening(first, now)}."
}

@Composable
private fun YourDay(today: TodayState) {
    val hours = when (val closed = today.closedHours) {
        emptyList<Stretch>() -> "No closed hours today."
        listOf(Stretch(0, DAY_MIN)) -> "Closed all day."
        else -> "Closed ${list(closed.map { "${time(it.from)} to ${if (it.to == DAY_MIN) "midnight" else time(it.to)}" })}."
    }
    val words = dayWords(today.line, today.minuteOfDay)
    Tile(
        Modifier.clearAndSetSemantics { contentDescription = "Your day. $words. ${span(today.minutes)} in feeds. $hours" },
        Hue.teal.glow,
    ) {
        Text("Your day", style = Type.label, color = Mw.colors.text)
        Spacer(Modifier.fillMaxWidth().padding(top = Space.md).height(Dim.chart).drawWithCache {
            val inset = Dim.dot.toPx() / 2
            val curve = DayCurve(today.line, today.minuteOfDay, size, inset)
            onDrawBehind {
                drawLine(Ink.track, curve.now.copy(x = inset, y = size.height - 1), curve.now.copy(x = size.width - inset, y = size.height - 1), Dim.hairline.toPx())
                dayCurve(curve, Hue.teal.mark)
            }
        })
        Row(Modifier.fillMaxWidth().padding(top = Space.sm), Arrangement.SpaceBetween) {
            listOf(0, 6, 12, 18, 24).forEach { Note(if (use24Hours()) "$it" else time(it * 60)) }
        }
        Text(words, Modifier.padding(top = Space.md), style = Type.word, color = Mw.colors.text)
    }
}

/** An app in one word, with its own small instrument. A closed one is tapped to ask for it. */
@Composable
private fun AppTile(app: AppNow, minute: Int, now: Long, modifier: Modifier) {
    val c = Mw.colors
    val context = LocalContext.current
    val hue = Hue.app(app.place)
    val name = rememberAppName(app.id)
    val closed = app.close != Close.NONE
    val limit = app.limit
    val said = when {
        app.passUntil != null -> Said("Open", "until ${moment(app.passUntil, now)}")
        app.inSession -> Said("Closed", "while you focus")
        closed -> Said(if (app.close == Close.FEEDS) "Feeds closed" else "Closed", app.opens?.let { "until ${moment(it, now)}" } ?: "all day")
        limit != null -> Said("${span(limit.minutes - limit.used)} left", "of ${span(limit.minutes)} today")
        else -> Said("Open", "${span(app.minutes)} so far")
    }
    val ask = if (closed && !app.inSession) {
        Modifier.clip(Mw.control).clickable(onClickLabel = "Open for a while", role = Role.Button, onClick = dropUnlessResumed { context.startActivity(GateActivity.direct(context, app.id)) })
    } else Modifier
    Tile(modifier.then(ask).heightIn(min = Dim.tile).semantics(mergeDescendants = true) {}, hue.glow) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app.id, LogoSize.md)
            Text(name, style = Type.label, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(Space.xl))
        val timed = app.closedHours.isNotEmpty() || app.inSession
        when {
            app.passUntil != null -> GlassButton("Close it now", { Store.update { it.withoutPass(app.id) } }, Modifier.fillMaxWidth())
            limit != null && (!timed || !closed) -> LimitDashes(limit.used, limit.minutes, hue.mark, Modifier.padding(vertical = Space.xs), most = 15)
            timed -> HoursStrip(app.closedHours, hue.mark, now = minute)
        }
        Words(said)
    }
}

/** At the foot of a tile, so the words of two neighbours stand on one line. */
@Composable
private fun ColumnScope.Words(said: Said) {
    Spacer(Modifier.weight(1f).heightIn(min = Space.lg))
    Text(said.word, style = Type.word, color = Mw.colors.text)
    Note(said.more, color = Mw.colors.dim)
}

@Composable
private fun WeekTile(today: TodayState, modifier: Modifier) {
    val days = today.week.joinToString { "${it.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${span(it.minutes)}" }
    Tile(
        modifier.heightIn(min = Dim.tile).clearAndSetSemantics {
            contentDescription = "This week. ${today.usual.word} ${today.usual.more}. $days. Your goal is ${span(today.goal)}."
        },
        Hue.week.glow,
    ) {
        Text("This week", style = Type.label, color = Mw.colors.text)
        val goalLine = Mw.colors.edge
        Canvas(Modifier.fillMaxWidth().padding(top = Space.md).height(Dim.spark)) { weekBars(today.week.map { it.minutes }, today.goal, Hue.week.mark, goalLine) }
        Words(today.usual)
    }
}
