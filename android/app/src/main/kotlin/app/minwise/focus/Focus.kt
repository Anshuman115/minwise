package app.minwise.focus

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.minwise.access.ServiceOff
import app.minwise.access.openAccessibilitySettings
import app.minwise.access.rememberAccess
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
import app.minwise.engine.MIN
import app.minwise.engine.Session
import app.minwise.kit.AppIcons
import app.minwise.kit.AppsRow
import app.minwise.kit.Divide
import app.minwise.kit.Field
import app.minwise.kit.GlassButton
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.Light
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.MwDialog
import app.minwise.kit.Note
import app.minwise.kit.Num
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.PickerPage
import app.minwise.kit.QuietButton
import app.minwise.kit.SkyBox
import app.minwise.kit.Slide
import app.minwise.kit.Stepper
import app.minwise.kit.SkyTitle
import app.minwise.kit.TapIcon
import app.minwise.kit.Tone
import app.minwise.kit.Type
import app.minwise.kit.skyGap
import app.minwise.kit.WIDTH
import app.minwise.kit.focusLight
import app.minwise.kit.rememberAppName
import app.minwise.kit.rememberNow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_TO_END_MS = 2000

/** What the horizon chooses from. */
private val DRAGGED = 5..120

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
    Page(header = {
        val slide = Slide(minutes, DRAGGED, "Focus time", scale = DRAGGED.last, step = { 5 }) { state.minutes = it }
        val ends = "${DRAGGED.first} min" to span(DRAGGED.last)
        SkyBox(focusLight(minutes.toFloat()), below = 64.dp, sun = 8.dp, slide = slide, ends = ends) {
            SkyTitle("Focus", onSettings)
            Num("$minutes", Type.LARGE, Modifier.padding(top = 8.dp).padding(horizontal = 24.dp))
            val until = "until ${moment(now + minutes * MIN, now)}"
            Note(if (rounds > 1) "min a round, $until" else "min, $until")
            Spacer(Modifier.height(skyGap(.2f, 56.dp, 188.dp)))
        }
    }) {
        if (!access.service) ServiceOff(Modifier.padding(top = 16.dp)) { context.openAccessibilitySettings() }
        Spacer(Modifier.height(16.dp))
        Stepper("Rounds", rounds, "$rounds", FocusState.ROUNDS) { state.rounds = it }
        if (rounds > 1) Stepper("Break", state.rest, "${state.rest} min", FocusState.REST) { state.rest = it }
        Panel(Modifier.padding(top = 8.dp)) { AppsRow(apps, { picking = true }) }
        val names = list(apps.map { rememberAppName(it) }, 4)
        Note(
            when {
                apps.isEmpty() -> "Choose the apps to close while you focus."
                rounds > 1 -> "$names close entirely in every round and open in the breaks. ${span(state.totalMin)} in all."
                apps.size == 1 -> "$names closes entirely until the session ends. A pass does not open it."
                else -> "$names close entirely until the session ends. A pass does not open them."
            },
            Modifier.padding(top = 12.dp),
        )
        MainButton("Start ${span(minutes)}", state::start, Modifier.padding(top = 16.dp).fillMaxWidth(), enabled = state.canStart)
        if (data.presets.isNotEmpty()) {
            Heading("Presets")
            data.presets.forEachIndexed { i, preset ->
                if (i > 0) Divide()
                PresetRow(preset, onPick = { state.use(preset) }) { FocusState.deletePreset(preset.id) }
            }
        }
        GlassButton("Save as preset", { naming = true }, Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally), icon = Icons.Plus, enabled = apps.isNotEmpty())
        if (data.presets.isEmpty()) {
            Note("Save the setting above to start it with fewer taps next time.", Modifier.padding(top = 8.dp).fillMaxWidth())
        }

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
                state.saveAs(name)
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
        Modifier.fillMaxWidth().clickable(onClickLabel = "Use", role = Role.Button, onClick = onPick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(preset.name, style = Type.row, color = Mw.colors.text)
            Note(if (preset.rounds > 1) "${preset.rounds} rounds of ${span(preset.focusMin)}, ${span(preset.breakMin)} breaks" else span(preset.focusMin))
        }
        AppIcons(preset.targets, 24.dp, 4)
        TapIcon(Icons.Trash, "Delete ${preset.name}", onDelete, tint = Mw.colors.muted)
    }
}

@Composable
fun RunningSession(session: Session, onLeave: () -> Unit) {
    val c = Mw.colors
    val now by rememberNow(1000)
    val view = SessionView(session, now)
    val left = view.phase.leftMs
    val share = (left.toFloat() / (view.phaseMin.coerceAtLeast(1) * MIN)).coerceIn(0f, 1f)
    // The sun goes back along the whole horizon as the phase runs.
    val light = if (view.isDone) Light() else Light(share, .2f + .7f * share, if (view.isBreak) Tone.WARM else Tone.COOL)
    BackHandler(onBack = onLeave)
    FullScreen()
    LaunchedEffect(view.isDone) { if (view.isDone) SessionView.settle() }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.ground)) {
        val compact = maxHeight < 560.dp
        val land = if (compact) 112.dp else maxHeight * .34f
        SkyBox(light, Modifier.fillMaxSize(), below = land, sun = 8.dp) {
            Spacer(Modifier.weight(.6f))
            Column(
                Modifier.semantics(mergeDescendants = true) { contentDescription = "${view.title}. ${spanLeft(left)} left. ${view.about}." },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(view.title, Modifier.semantics { heading() }, style = Type.title, color = c.text)
                Num(countdown(left), Type.COUNTING, Modifier.padding(vertical = 8.dp, horizontal = 24.dp))
                Note(view.about)
            }
            Spacer(Modifier.weight(if (compact) .2f else 1f))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = if (compact) 8.dp else 24.dp),
        ) {
            if (session.rounds > 1) Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                repeat(session.rounds) { i ->
                    Spacer(Modifier.weight(1f).height(2.dp).drawBehind {
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(c.line, cornerRadius = round)
                        drawRoundRect(c.cool, size = Size(size.width * view.done(i + 1), size.height), cornerRadius = round)
                    })
                }
            }
            HoldButton("Hold to end", "Hold for 2 seconds", Modifier.fillMaxWidth(), SessionView::endEarly)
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

/** Acts after a press of two seconds. A screen reader acts at once, because it asks for a deliberate double tap anyway. */
@Composable
private fun HoldButton(text: String, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val c = Mw.colors
    val scope = rememberCoroutineScope()
    val held = remember { Animatable(0f) }
    var hinted by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.clip(Mw.main).background(c.glass).heightIn(min = 54.dp)
            .drawBehind { drawRect(c.stop.copy(alpha = 0.26f), size = Size(size.width * held.value, size.height)) }
            .then(if (focused) Modifier.border(2.dp, c.text, Mw.main) else Modifier)
            .semantics {
                role = Role.Button
                onClick(text) {
                    onDone()
                    true
                }
            }
            .onKeyEvent {
                if (it.type == KeyEventType.KeyUp && (it.key == Key.Enter || it.key == Key.DirectionCenter)) {
                    onDone()
                    true
                } else false
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val fill = scope.launch { held.animateTo(1f, tween(HOLD_TO_END_MS, easing = LinearEasing)) }
                    val complete = scope.launch {
                        // The action has its own clock: disabling animations must not turn a tap into a hold.
                        delay(HOLD_TO_END_MS.toLong())
                        onDone()
                    }
                    try {
                        waitForUpOrCancellation()
                        if (complete.isActive) {
                            hinted = true
                            scope.launch { held.animateTo(0f, Mw.quick()) }
                        }
                    } finally {
                        complete.cancel()
                        fill.cancel()
                    }
                }
            },
        Alignment.Center,
    ) {
        Text(if (hinted) hint else text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.button, color = c.text)
    }
}
