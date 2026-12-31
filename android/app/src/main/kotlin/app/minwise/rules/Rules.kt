package app.minwise.rules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.minwise.apps.AppIcons
import app.minwise.apps.AppsRow
import app.minwise.apps.PickerPage
import app.minwise.data.AppData
import app.minwise.data.Apps
import app.minwise.data.DAY_NAMES
import app.minwise.data.FeedApp
import app.minwise.data.dayOf
import app.minwise.data.list
import app.minwise.data.span
import app.minwise.data.summary
import app.minwise.data.time
import app.minwise.data.usage
import app.minwise.data.use24Hours
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Limits
import app.minwise.engine.Rule
import app.minwise.engine.WEEK
import app.minwise.engine.When
import app.minwise.engine.Window
import app.minwise.engine.scheduled
import app.minwise.engine.stretches
import app.minwise.engine.usedSeconds
import app.minwise.kit.Dim
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Head
import app.minwise.kit.Heading
import app.minwise.kit.HoursStrip
import app.minwise.kit.Hue
import app.minwise.kit.Icons
import app.minwise.kit.LimitDashes
import app.minwise.kit.LineSlider
import app.minwise.kit.LogoSize
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.MwDialog
import app.minwise.kit.MwSwitch
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.QuietButton
import app.minwise.kit.Segments
import app.minwise.kit.Space
import app.minwise.kit.SwitchRow
import app.minwise.kit.TapIcon
import app.minwise.kit.Tile
import app.minwise.kit.Type
import app.minwise.kit.minutesSlide
import app.minwise.kit.rememberNow

@Composable
fun RulesScreen(data: AppData, onSettings: () -> Unit, onOpen: (String?) -> Unit) {
    val now by rememberNow()
    Page(header = { Head("Rules") { TapIcon(Icons.Settings, "Settings", onSettings) } }) {
        if (data.rules.isEmpty()) {
            Tile {
                Text(
                    "A rule closes feeds or whole apps, at the hours you set or once a daily limit is used.",
                    style = Type.body, color = Mw.colors.text,
                )
                MainButton("Make a rule", { onOpen(null) }, Modifier.padding(top = Space.lg).fillMaxWidth())
            }
            return@Page
        }
        val used = remember(data, now) { data.usage(dayOf(now)) }
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            data.rules.forEachIndexed { i, rule -> RuleTile(rule, rule.usedSeconds(used) / 60, Hue.rule(i)) { onOpen(rule.id) } }
        }
    }
}

/** A rule in one line with its hours or its limit. One that is off has no light. */
@Composable
private fun RuleTile(rule: Rule, used: Int, hue: Hue, onOpen: () -> Unit) {
    val c = Mw.colors
    val title = rule.name.ifBlank { "Untitled rule" }
    val summary = rule.summary(used)
    val limit = rule.limitMin
    Tile(
        Modifier.clip(Mw.control).clickable(onClickLabel = "Edit", role = Role.Button, onClick = onOpen),
        glow = hue.glow.takeIf { rule.on }, corner = true,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = Type.label, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            AppIcons(rule.targets, LogoSize.md)
        }
        Spacer(Modifier.height(Space.lg))
        val mark = if (rule.on) hue.mark else c.muted
        if (limit != null) LimitDashes(if (rule.on) used else 0, limit, mark, Modifier.padding(vertical = Space.xs))
        else HoursStrip(remember(rule) { stretches { minute -> WEEK.any { rule.scheduled(it, minute) } } }, mark)
        Row(Modifier.padding(top = Space.lg), Arrangement.spacedBy(Space.md), Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(if (rule.on) summary.what else "Off", style = Type.word, color = c.text)
                Note(if (rule.on) summary.more else summary.what, color = c.dim)
            }
            MwSwitch(rule.on, { on -> Rules.setOn(rule.id, on) }, Modifier.semantics { contentDescription = title })
        }
    }
}

/** Only the feeds, or the whole app. It says what that means for [apps]. */
@Composable
fun ClosePicker(close: Close, apps: List<String>, onClose: (Close) -> Unit) {
    val context = LocalContext.current
    val whole = if (close == Close.FEEDS) apps.filter { FeedApp.of(it) == null } else emptyList()
    Segments(listOf(Close.FEEDS to "Only feeds", Close.ALL to "Whole app"), close, onClose)
    Note(
        when {
            close == Close.ALL -> "The app does not open at all without a pass."
            whole.isEmpty() -> "Posts, searches and messages you open on purpose stay open."
            else -> {
                val names = list(whole.map { Apps.name(context, it) }, 3)
                "Minwise cannot tell the feeds apart in $names, so ${if (whole.size == 1) "it closes" else "they close"} entirely."
            }
        },
        Modifier.padding(top = Space.md),
        color = if (whole.isEmpty()) Mw.colors.muted else Mw.colors.text,
    )
}

@Composable
fun RuleEditor(saved: Rule?, onBack: () -> Unit, onDelete: (Rule) -> Unit) {
    val c = Mw.colors
    val context = LocalContext.current
    val state = rememberSaveable(saver = RuleState.Saver) { RuleState.of(saved) }
    val draft = state.draft
    var picking by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var activeHours by rememberSaveable { mutableIntStateOf(0) }
    val leave = { if (state.isChanged) leaving = true else onBack() }
    BackHandler(state.isChanged && !picking) { leaving = true }

    if (picking) {
        BackHandler { picking = false }
        PickerPage(draft.targets, { state.draft = draft.copy(targets = it) }) { picking = false }
        return
    }

    val missing = state.missing
    val save = {
        state.save { Apps.name(context, it) }
        onBack()
    }

    Page(
        header = {
            Head(if (saved == null) "New rule" else "Edit rule", leave) {
                if (saved != null) TapIcon(Icons.Trash, "Delete rule", { onDelete(saved) })
            }
        },
        bottom = {
            if (missing != null) Note(missing, Modifier.padding(bottom = Space.sm))
            MainButton("Save rule", save, Modifier.fillMaxWidth(), enabled = missing == null)
        },
    ) {
        Field(draft.name, { state.draft = draft.copy(name = it) }, "Name", placeholder = "Evenings")

        Heading("Apps")
        Panel { AppsRow(draft.targets, { picking = true }) }

        Heading("What closes")
        ClosePicker(draft.close, draft.targets) { state.draft = draft.copy(close = it) }

        Heading("When")
        Segments(
            listOf(When.ALWAYS to "Always", When.DURING to "During", When.EXCEPT to "Except"), draft.timing,
            state::setTiming,
        )
        if (draft.timing != When.ALWAYS) {
            val selected = activeHours.coerceAtMost(draft.windows.lastIndex)
            if (draft.windows.size > 1) {
                FlowRow(Modifier.padding(top = Space.sm), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    draft.windows.forEachIndexed { i, w ->
                        val label = "${time(w.start)} to ${time(w.end % DAY_MIN)}"
                        if (i == selected) GlassButton(label, { activeHours = i })
                        else QuietButton(label, { activeHours = i })
                    }
                }
            }
            draft.windows.getOrNull(selected)?.let { w ->
                RuleTimeline(w, draft.timing == When.EXCEPT, { state.setWindow(selected, it) }, Modifier.padding(top = Space.sm))
            }
            draft.windows.forEachIndexed { i, w ->
                key(i) {
                    WindowEditor(w, i, { next -> state.setWindow(i, next); activeHours = i }, {
                        state.removeWindow(i)
                        if (i <= activeHours) activeHours = (activeHours - 1).coerceAtLeast(0)
                    }, onAdjust = { activeHours = i })
                }
            }
            GlassButton("Add hours", { activeHours = draft.windows.size; state.addWindow() }, Modifier.padding(top = Space.md), icon = Icons.Plus)
        }

        Heading("Daily limit")
        Panel {
            SwitchRow(
                "Close only after a limit", draft.limitMin != null, state::setLimited,
                about = "Shared by all apps in this rule. Starts again at midnight.",
            )
        }
        draft.limitMin?.let { limit ->
            Text("${span(limit)} a day", Modifier.padding(top = Space.xl), style = Type.word, color = c.text)
            LineSlider(
                minutesSlide(limit, Limits.LIMIT_FROM..Limits.LIMIT_TO, "Daily limit", state = { "${span(it)} a day" }) {
                    state.draft = draft.copy(limitMin = it)
                },
            )
        }
    }

    if (leaving) {
        MwDialog("Keep your changes?", { leaving = false }, buttons = {
            QuietButton("Discard", onBack)
            if (missing == null) MainButton("Save rule", save) else QuietButton("Keep editing", { leaving = false })
        }) { Text(missing ?: "This rule has changes that are not saved.", style = Type.body) }
    }
}

@Composable
private fun WindowEditor(w: Window, index: Int, onChange: (Window) -> Unit, onRemove: () -> Unit, onAdjust: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Panel(Modifier.padding(top = Space.md)) {
        val end = w.end % DAY_MIN
        Row(Modifier.fillMaxWidth().padding(start = Space.sm, top = Space.sm, end = Space.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            TimeButton(w.start, "Start", Modifier.weight(1f)) { onAdjust(); editing = "start" }
            Text("to", style = Type.label, color = Mw.colors.muted)
            TimeButton(end, "End", Modifier.weight(1f)) { onAdjust(); editing = "end" }
            TapIcon(Icons.Close, "Remove hours ${index + 1}", onRemove, tint = Mw.colors.muted)
        }
        if (w.end <= w.start) Note("next day", Modifier.align(Alignment.End).padding(top = Space.xs, end = Space.x3 + Space.sm))
        Days(w.days) { onChange(w.copy(days = it)) }
    }
    editing?.let { which ->
        TimeDialog(
            if (which == "start") "Starts at" else "Ends at", if (which == "start") w.start else w.end % DAY_MIN,
            onDismiss = { editing = null },
        ) {
            onChange(if (which == "start") w.copy(start = it) else w.copy(end = it))
            editing = null
        }
    }
}

@Composable
private fun TimeButton(minute: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(Mw.control).background(Mw.colors.glass).clickable(onClickLabel = "Change", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label ${time(minute)}" }.heightIn(min = Dim.tap).padding(Space.xs),
        Alignment.Center,
    ) { Text(time(minute), style = Type.title, color = Mw.colors.text, textAlign = TextAlign.Center) }
}

@Composable
private fun Days(days: List<Int>, onChange: (List<Int>) -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().padding(Space.sm), Arrangement.spacedBy(Space.xs)) {
        WEEK.forEach { day ->
            val on = day in days
            Box(
                Modifier.weight(1f).clip(Mw.control).background(if (on) c.fill else c.glass)
                    .toggleable(on, role = Role.Checkbox) { onChange((if (on) days - day else days + day).sorted()) }
                    .semantics { contentDescription = DAY_NAMES[day] }
                    .heightIn(min = Dim.tap),
                Alignment.Center,
            ) { Text(DAY_NAMES[day].take(1), Modifier.clearAndSetSemantics {}, style = Type.label, color = if (on) c.onFill else c.text) }
        }
    }
}

@Composable
private fun TimeDialog(title: String, minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val format24 = use24Hours()
    val startHour = minute / 60
    var hours by rememberSaveable { mutableStateOf((if (format24) startHour else (startHour + 11) % 12 + 1).toString()) }
    var minutes by rememberSaveable { mutableStateOf((minute % 60).toString().padStart(2, '0')) }
    var pm by rememberSaveable { mutableStateOf(startHour >= 12) }
    val h = hours.toIntOrNull()?.takeIf { if (format24) it in 0..23 else it in 1..12 }
    val m = minutes.toIntOrNull()?.takeIf { it in 0..59 }
    MwDialog(title, onDismiss, buttons = {
        QuietButton("Cancel", onDismiss)
        MainButton("Set time", {
            if (h != null && m != null) onPick((if (format24) h else h % 12 + if (pm) 12 else 0) * 60 + m)
        }, enabled = h != null && m != null)
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.Bottom) {
            val number = KeyboardOptions(keyboardType = KeyboardType.Number)
            Field(hours, { hours = it.filter(Char::isDigit).take(2) }, "Hour", Modifier.weight(1f), keyboard = number.copy(imeAction = ImeAction.Next))
            Field(minutes, { minutes = it.filter(Char::isDigit).take(2) }, "Minute", Modifier.weight(1f), keyboard = number)
        }
        if (!format24) Segments(listOf(false to "am", true to "pm"), pm, { pm = it }, Modifier.padding(top = Space.sm))
    }
}
