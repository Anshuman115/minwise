package app.minwise.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.minwise.data.AppData
import app.minwise.data.Apps
import app.minwise.data.DAY_NAMES
import app.minwise.data.WEEK
import app.minwise.data.list
import app.minwise.data.summary
import app.minwise.data.time
import app.minwise.data.use24Hours
import app.minwise.engine.Close
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Rule
import app.minwise.engine.When
import app.minwise.engine.Window
import app.minwise.engine.scheduled
import app.minwise.state.MY_HOURS
import app.minwise.state.RuleState
import app.minwise.state.Rules
import app.minwise.state.stretches

@Composable
fun RulesScreen(data: AppData, onSettings: () -> Unit, onOpen: (String?) -> Unit) {
    val c = Mw.colors
    Page("Rules", actions = {
        TapIcon(Icons.Settings, "Settings", onSettings)
    }) {
        if (data.rules.isEmpty()) {
            Text(
                "A rule closes feeds or whole apps, at the hours you set or once a daily limit is used.",
                style = Type.body, color = c.text,
            )
            MainButton("Make a rule", { onOpen(null) }, Modifier.padding(top = 20.dp))
            return@Page
        }
        MainButton("New rule", { onOpen(null) }, Modifier.padding(bottom = 16.dp))
        Panel {
            data.rules.forEach { rule ->
                Divide(0.dp)
                val closed = remember(rule) {
                    if (!rule.on || rule.timing == When.ALWAYS && rule.limitMin != null) emptyList()
                    else stretches { minute -> WEEK.any { rule.scheduled(it, minute) } }
                }
                val title = rule.name.ifBlank { "Untitled rule" }
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", role = Role.Button) { onOpen(rule.id) }
                    .padding(top = 8.dp, bottom = 12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = Type.title, color = if (rule.on) c.text else c.muted)
                        MwSwitch(rule.on, { on -> Rules.setOn(rule.id, on) }, Modifier.semantics { contentDescription = title })
                    }
                    Note(rule.summary(), Modifier.padding(bottom = 8.dp))
                    AppIcons(rule.targets, 24.dp)
                    DayTape(closed, null, Modifier.padding(top = 8.dp), height = 22.dp)
                }
            }
        }
    }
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
        if (saved == null) "New rule" else "Edit rule", leave,
        actions = { if (saved != null) TapIcon(Icons.Trash, "Delete rule", { onDelete(saved) }) },
        bottom = {
            if (missing != null) Note(missing, Modifier.padding(bottom = 8.dp))
            MainButton("Save rule", save, Modifier.fillMaxWidth(), enabled = missing == null)
        },
    ) {
        Field(draft.name, { state.draft = draft.copy(name = it) }, "Name", placeholder = "Evenings")

        Heading("Apps")
        Panel { AppsRow(draft.targets, { picking = true }) }

        Heading("What closes")
        Segments(
            listOf(Close.FEEDS to "Only feeds", Close.ALL to "Whole app"), draft.close, { state.draft = draft.copy(close = it) },
        )
        val whole = state.wholeApps
        Note(
            when {
                draft.close == Close.ALL -> "The app does not open at all without a pass."
                whole.isEmpty() -> "Posts, searches and messages you open on purpose stay open."
                else -> {
                    val names = list(whole.map { Apps.name(context, it) }, 3)
                    "Minwise cannot tell the feeds apart in $names, so ${if (whole.size == 1) "it closes" else "they close"} entirely."
                }
            },
            Modifier.padding(top = 10.dp),
            color = if (whole.isNotEmpty()) c.text else c.muted,
        )

        Heading("When")
        Segments(
            listOf(When.ALWAYS to "Always", When.DURING to "During", When.EXCEPT to "Except"), draft.timing,
            state::setTiming,
        )
        if (draft.timing != When.ALWAYS) {
            val selected = activeHours.coerceAtMost(draft.windows.lastIndex)
            if (draft.windows.size > 1) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    draft.windows.forEachIndexed { i, w ->
                        val label = "${time(w.start)} to ${time(w.end % DAY_MIN)}"
                        if (i == selected) LineButton(label, { activeHours = i })
                        else QuietButton(label, { activeHours = i })
                    }
                }
            }
            draft.windows.getOrNull(selected)?.let { w ->
                RuleTimeline(w, draft.timing == When.EXCEPT, { state.setWindow(selected, it) }, Modifier.padding(top = 8.dp))
            }
            draft.windows.forEachIndexed { i, w ->
                androidx.compose.runtime.key(i) {
                    WindowEditor(w, i, { next -> state.setWindow(i, next); activeHours = i }, {
                        state.removeWindow(i)
                        if (i <= activeHours) activeHours = (activeHours - 1).coerceAtLeast(0)
                    }, onAdjust = { activeHours = i })
                }
            }
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                LineButton("Add hours", { activeHours = draft.windows.size; state.addWindow() }, icon = Icons.Plus)
                if (draft.windows != MY_HOURS) {
                    LineButton("Use my mornings and evenings", { activeHours = 0; state.useMyHours() })
                }
            }
        }

        Heading("Daily limit")
        Panel {
            SwitchRow(
                "Close only after a limit", draft.limitMin != null, state::setLimited,
                about = "Shared by all apps in this rule. Starts again at midnight.",
            )
        }
        draft.limitMin?.let { limit ->
            TapePull(limit, { state.draft = draft.copy(limitMin = it) }, 1..180, "Daily limit", Modifier.padding(top = 20.dp), tag = "a day")
        }
    }

    if (leaving) {
        MwDialog("Keep your changes?", { leaving = false }, buttons = {
            QuietButton("Discard", onBack)
            if (missing == null) MainButton("Save rule", save) else QuietButton("Keep editing", { leaving = false })
        }) { Text(missing ?: "This rule has changes that are not saved.", style = Type.body) }
    }
}

/** The app picker as a page of its own. */
@Composable
fun PickerPage(picked: List<String>, onPicked: (List<String>) -> Unit, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Mw.colors.ground).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val c = Mw.colors
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().background(c.case).padding(horizontal = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                TapIcon(Icons.Back, "Back", onDone, tint = c.faceInk)
                Text("Choose apps", Modifier.weight(1f).padding(start = 8.dp), style = Type.head, color = c.faceInk)
            }
            Engraving(Modifier.padding(horizontal = 8.dp), onFace = true)
        }
        AppPicker(picked, onPicked, Modifier.weight(1f).widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 8.dp))
        Divide(0.dp)
        MainButton(
            if (picked.isEmpty()) "Done" else "Done, ${picked.size} chosen", onDone,
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun WindowEditor(w: Window, index: Int, onChange: (Window) -> Unit, onRemove: () -> Unit, onAdjust: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Panel(Modifier.padding(top = 12.dp)) {
        val end = w.end % DAY_MIN
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TimeButton(w.start, "Start", Modifier.weight(1f)) { onAdjust(); editing = "start" }
            Text("to", style = Type.label, color = Mw.colors.muted)
            TimeButton(end, "End", Modifier.weight(1f)) { onAdjust(); editing = "end" }
            TapIcon(Icons.Close, "Remove hours ${index + 1}", onRemove, tint = Mw.colors.muted)
        }
        if (w.end <= w.start) Note("next day", Modifier.align(Alignment.End).padding(end = 48.dp))
        Days(w.days) { onChange(w.copy(days = it)) }
    }
    editing?.let { which ->
        TimeDialog(
            if (which == "start") "Closes at" else "Opens at", if (which == "start") w.start else w.end % DAY_MIN,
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
        modifier.clip(Mw.control).background(Mw.colors.control).clickable(onClickLabel = "Change", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label ${time(minute)}" }.heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 4.dp),
        Alignment.Center,
    ) { Text(time(minute), style = Type.n20, color = Mw.colors.text, textAlign = TextAlign.Center) }
}

@Composable
private fun Days(days: List<Int>, onChange: (List<Int>) -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(2.dp)) {
        WEEK.forEach { day ->
            val on = day in days
            Box(
                Modifier.weight(1f).clip(Mw.tape)
                    .toggleable(on, role = Role.Checkbox) { onChange((if (on) days - day else days + day).sorted()) }
                    .semantics { contentDescription = DAY_NAMES[day] }
                    .heightIn(min = 48.dp)
                    .drawBehind {
                        if (!on) return@drawBehind
                        val mark = Size(16.dp.toPx(), 2.dp.toPx())
                        drawRect(c.text, Offset((size.width - mark.width) / 2, size.height - 10.dp.toPx()), mark)
                    },
                Alignment.Center,
            ) { Text(DAY_NAMES[day].take(1), Modifier.clearAndSetSemantics {}, style = Type.label, color = if (on) c.text else c.muted) }
        }
    }
}

@Composable
private fun TimeDialog(title: String, minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val format24 = use24Hours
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            val number = KeyboardOptions(keyboardType = KeyboardType.Number)
            Field(hours, { hours = it.filter(Char::isDigit).take(2) }, "Hour", Modifier.weight(1f), keyboard = number)
            Field(minutes, { minutes = it.filter(Char::isDigit).take(2) }, "Minute", Modifier.weight(1f), keyboard = number)
        }
        if (!format24) Segments(listOf(false to "AM", true to "PM"), pm, { pm = it }, Modifier.padding(top = 8.dp))
    }
}
