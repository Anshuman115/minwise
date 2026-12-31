package app.minwise.focus

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.minwise.access.ServiceOff
import app.minwise.access.openAccessibilitySettings
import app.minwise.access.rememberAccess
import app.minwise.apps.AppIcons
import app.minwise.apps.AppsRow
import app.minwise.apps.PickerPage
import app.minwise.apps.rememberAppName
import app.minwise.data.AppData
import app.minwise.data.EventKind
import app.minwise.data.Preset
import app.minwise.data.clockAt
import app.minwise.data.countdown
import app.minwise.data.dateText
import app.minwise.data.dayOf
import app.minwise.data.list
import app.minwise.data.moment
import app.minwise.data.span
import app.minwise.data.spanLeft
import app.minwise.data.targets
import app.minwise.data.time
import app.minwise.engine.Limits
import app.minwise.engine.MIN
import app.minwise.engine.Session
import app.minwise.kit.Dial
import app.minwise.kit.Dim
import app.minwise.kit.Divide
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Heading
import app.minwise.kit.HoldButton
import app.minwise.kit.Icons
import app.minwise.kit.Ink
import app.minwise.kit.LogoSize
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.MwDialog
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.Photo
import app.minwise.kit.QuietButton
import app.minwise.kit.SessionBar
import app.minwise.kit.Slide
import app.minwise.kit.Space
import app.minwise.kit.Stepper
import app.minwise.kit.TapIcon
import app.minwise.kit.TopLine
import app.minwise.kit.Type
import app.minwise.kit.photo
import app.minwise.kit.rememberNow
import app.minwise.kit.rememberPhoto

private const val HOLD_TO_END_MS = 2000

@Composable
fun FocusScreen(data: AppData, onSettings: () -> Unit) {
    val c = Mw.colors
    val context = LocalContext.current
    val access = rememberAccess()
    val now by rememberNow()
    val state = rememberSaveable(saver = FocusState.Saver) { FocusState(apps = data.targets.toList()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }

    if (picking) {
        BackHandler { picking = false }
        PickerPage(state.apps, { state.apps = it }) { picking = false }
        return
    }

    val minutes = state.minutes
    val rounds = state.rounds
    val apps = state.apps
    Page(photo = Photo.WATER, still = true, header = {
        TopLine("Focus") { TapIcon(Icons.Settings, "Settings", onSettings) }
        Dial(
            Slide(minutes, FocusState.MINUTES, "Length of a round", step = { Limits.FOCUS_STEP }) { state.minutes = it },
            "minutes", Modifier.padding(top = Space.md), size = Dim.dialLarge,
        )
        Text(
            if (rounds > 1) "Done at ${moment(now + state.totalMin * MIN, now)}" else "Until ${moment(now + minutes * MIN, now)}",
            Modifier.padding(top = Space.lg, bottom = Space.xl), style = Type.body, color = c.text,
        )
    }) {
        if (!access.service) ServiceOff(Modifier.padding(top = Space.lg)) { context.openAccessibilitySettings() }
        Panel(color = Ink.focusGlass) {
            Stepper("Rounds", rounds, "$rounds", FocusState.ROUNDS) { state.rounds = it }
            if (rounds > 1) {
                Divide(Space.lg)
                Stepper("Break", state.rest, "${state.rest} min", FocusState.REST) { state.rest = it }
            }
            Divide(Space.lg)
            AppsRow(apps, { picking = true })
        }
        val names = list(apps.map { rememberAppName(it) }, 4)
        Note(
            when {
                apps.isEmpty() -> "Choose the apps to close while you focus."
                rounds > 1 -> "$names close entirely in every round and open in the breaks. ${span(state.totalMin)} in all."
                apps.size == 1 -> "$names closes entirely until the session ends. A pass does not open it."
                else -> "$names close entirely until the session ends. A pass does not open them."
            },
            Modifier.padding(vertical = Space.md), color = c.text,
        )
        MainButton("Start ${span(minutes)}", state::start, Modifier.padding(top = Space.xs).fillMaxWidth(), enabled = state.canStart)
        if (data.presets.isNotEmpty()) {
            Heading("Presets")
            Panel(color = Ink.focusGlass) {
                data.presets.forEachIndexed { i, preset ->
                    if (i > 0) Divide(Space.lg)
                    PresetRow(preset, onPick = { state.use(preset) }) { FocusState.deletePreset(preset.id) }
                }
            }
        }
        GlassButton("Save as preset", { naming = true }, Modifier.padding(top = Space.md).align(Alignment.CenterHorizontally), icon = Icons.Plus, enabled = apps.isNotEmpty())
        data.events.lastOrNull { it.kind == EventKind.SESSION }?.let {
            Heading("Last session")
            Text("${span(it.minutes)} of focus, ended ${ended(it.at, now)}.", style = Type.body, color = c.text)
        }
    }

    if (naming) {
        var name by rememberSaveable { mutableStateOf("") }
        MwDialog("Name this preset", { naming = false }, buttons = {
            QuietButton("Cancel", { naming = false })
            MainButton("Save", {
                if (naming) state.saveAs(name)
                naming = false
            }, enabled = name.isNotBlank())
        }) { Field(name, { name = it }, "Name", placeholder = "Deep work") }
    }
}

private fun ended(at: Long, now: Long): String {
    val today = dayOf(now)
    val day = dayOf(at)
    val clock = time(clockAt(at).minute)
    return when (day) {
        today -> "today at $clock"
        today.minusDays(1) -> "yesterday at $clock"
        else -> dateText(day)
    }
}

@Composable
private fun PresetRow(preset: Preset, onPick: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Use", role = Role.Button, onClick = onPick)
            .padding(start = Space.lg, top = Space.md, end = Space.xs, bottom = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(preset.name, style = Type.row, color = Mw.colors.text)
            Note(if (preset.rounds > 1) "${preset.rounds} rounds of ${span(preset.focusMin)}, ${span(preset.breakMin)} breaks" else span(preset.focusMin))
        }
        AppIcons(preset.targets, LogoSize.sm, 4)
        TapIcon(Icons.Trash, "Delete ${preset.name}", onDelete, tint = Mw.colors.muted)
    }
}

@Composable
fun RunningSession(session: Session, onLeave: () -> Unit) {
    val c = Mw.colors
    val now by rememberNow(1000)
    val view = SessionView(session, now)
    val left = view.phase.leftMs
    val window = LocalWindowInfo.current.containerSize
    val image = rememberPhoto(Photo.WATER, window.width > window.height)
    BackHandler(onBack = onLeave)
    FullScreen()
    LaunchedEffect(view.isDone) { if (view.isDone) SessionView.settle() }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground).photo(image, cover = true)) {
        val compact = maxHeight < Dim.low
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            TopLine("Focus", onLeave)
            Spacer(Modifier.weight(if (compact) .2f else .7f))
            Column(
                Modifier.padding(horizontal = Space.xl).semantics(mergeDescendants = true) { contentDescription = "${view.title}. ${spanLeft(left)} left. ${view.about}." },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!compact) Text(view.title, Modifier.semantics { heading() }, style = Type.head, color = c.text)
                Num(countdown(left), if (compact) Type.TIMER else Type.SESSION, Modifier.padding(vertical = Space.sm).fillMaxWidth())
                Text(view.about, style = Type.body, color = c.text)
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.widthIn(max = Dim.card).fillMaxWidth().padding(start = Space.xl, end = Space.xl, bottom = if (compact) Space.sm else Space.xl)) {
                SessionBar(view.parts, view.doneMin)
                Row(Modifier.fillMaxWidth().padding(top = Space.md), Arrangement.SpaceBetween) {
                    Note(if (session.rounds > 1) "Round ${view.phase.round} of ${session.rounds}" else span(session.focusMin), color = c.text)
                    Note("Done at ${moment(view.endsAt, now)}", color = c.text)
                }
                HoldButton(
                    "Hold to end", "Keep holding", HOLD_TO_END_MS, Ink.track,
                    Modifier.padding(top = if (compact) Space.md else Space.x2).fillMaxWidth(), SessionView::endEarly,
                )
            }
        }
    }
}

@Composable
private fun FullScreen() {
    val view = LocalView.current
    val activity = LocalActivity.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
