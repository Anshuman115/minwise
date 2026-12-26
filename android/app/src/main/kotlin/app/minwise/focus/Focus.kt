package app.minwise.focus

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.minwise.access.ServiceOff
import app.minwise.access.openAccessibilitySettings
import app.minwise.access.rememberAccess
import app.minwise.data.AppData
import app.minwise.data.EventKind
import app.minwise.data.Preset
import app.minwise.data.Store
import app.minwise.data.clockAt
import app.minwise.data.countdown
import app.minwise.data.dateText
import app.minwise.data.dayOf
import app.minwise.data.moment
import app.minwise.data.span
import app.minwise.data.spanLeft
import app.minwise.data.targets
import app.minwise.data.time
import app.minwise.data.withoutEmergency
import app.minwise.engine.MIN
import app.minwise.engine.Session
import app.minwise.kit.AppIcons
import app.minwise.kit.AppsRow
import app.minwise.kit.Blade
import app.minwise.kit.Divide
import app.minwise.kit.EmergencyPass
import app.minwise.kit.Engraving
import app.minwise.kit.Field
import app.minwise.kit.Heading
import app.minwise.kit.Icons
import app.minwise.kit.LineButton
import app.minwise.kit.MainButton
import app.minwise.kit.Mw
import app.minwise.kit.MwDialog
import app.minwise.kit.Note
import app.minwise.kit.Page
import app.minwise.kit.Panel
import app.minwise.kit.PickerPage
import app.minwise.kit.QuietButton
import app.minwise.kit.Stepper
import app.minwise.kit.TapIcon
import app.minwise.kit.TapePull
import app.minwise.kit.Type
import app.minwise.kit.rememberNow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    Page("Focus", actions = { TapIcon(Icons.Settings, "Settings", onSettings) }) {
        if (!access.service) {
            ServiceOff { context.openAccessibilitySettings() }
            Spacer(Modifier.padding(top = 24.dp))
        }
        val emergency = data.live.emergencyUntil
        if (emergency > now) {
            Panel(Modifier.padding(bottom = 24.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Everything is open until ${moment(emergency, now)}", style = Type.strong, color = c.text)
                    Note("A session closes nothing before then.")
                    LineButton("End emergency pass", { Store.update { it.withoutEmergency() } }, Modifier.padding(top = 12.dp))
                }
            }
        }
        if (data.presets.isNotEmpty()) {
            Heading("Presets", first = true)
            Panel {
                data.presets.forEachIndexed { i, preset ->
                    if (i > 0) Divide(0.dp)
                    PresetRow(preset, onPick = { state.use(preset) }) { FocusState.deletePreset(preset.id) }
                }
            }
        }
        Column(Modifier.padding(top = if (data.presets.isEmpty()) 0.dp else 16.dp).clip(Mw.panel).background(c.case).padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 8.dp)) {
            Engraving(onFace = true)
            TapePull(minutes, { state.minutes = it }, FocusState.MINUTES, "Focus time", tag = if (rounds > 1) "a round" else null, onFace = true)
        }
        Panel(Modifier.padding(top = 16.dp)) {
            Divide(0.dp)
            Stepper("Rounds", rounds, "$rounds", FocusState.ROUNDS) { state.rounds = it }
            if (rounds > 1) {
                Divide()
                Stepper("Break", state.rest, "${state.rest} min", FocusState.REST) { state.rest = it }
            }
            Divide(0.dp)
            AppsRow(apps, { picking = true })
        }
        Note(
            when {
                apps.isEmpty() -> "Choose the apps to close while you focus."
                rounds > 1 -> "They close entirely in every round and open in the breaks. ${span(state.totalMin)} in all."
                else -> "They close entirely until the session ends. A pass does not open them."
            },
            Modifier.padding(top = 10.dp),
        )
        MainButton("Start ${span(minutes)}", state::start, Modifier.padding(top = 20.dp).fillMaxWidth(), enabled = state.canStart)

        if (data.presets.isEmpty()) {
            Heading("Presets")
            Note("Save the setting above to start it with fewer taps next time.")
        }
        LineButton("Save as preset", { naming = true }, Modifier.padding(top = 12.dp), icon = Icons.Plus, enabled = apps.isNotEmpty())

        data.events.lastOrNull { it.kind == EventKind.SESSION }?.let {
            Heading("Last session")
            Text("${span(it.minutes)} of focus, ended ${ended(it.at, now)}.", style = Type.body, color = c.text)
        }
        EmergencyPass(Modifier.padding(top = 32.dp))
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
        Modifier.fillMaxWidth().clickable(onClickLabel = "Use", role = Role.Button, onClick = onPick)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(preset.name, style = Type.strong, color = Mw.colors.text)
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
    val scale = view.phaseMin.coerceAtLeast(1).toFloat()
    val progress = animateFloatAsState((left.toFloat() / MIN / scale).coerceIn(0f, 1f), Mw.pull(), label = "rewind")
    val measurer = rememberTextMeasurer(8)
    val time = countdown(left)
    BackHandler(onBack = onLeave)
    FullScreen()
    LaunchedEffect(view.isDone) { if (view.isDone) SessionView.settle() }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.case)) {
        val compact = maxHeight < 480.dp
        Spacer(
            Modifier.matchParentSize().clearAndSetSemantics {
                contentDescription = "${view.title}. ${spanLeft(left)} left. ${view.about}."
            }.drawWithCache {
                val blade = Blade(this, measurer, c, 4.dp.toPx(), 0f, size.height.roundToInt().toFloat(),
                    size.width - 6.dp.toPx(), scale, sessionPrint = true)
                onDrawBehind {
                    blade.draw(this, blade.root + (blade.end - blade.root) * progress.value)
                }
            }.drawWithCache {
                val figure = Type.n72.copy(fontSize = 100.sp, lineHeight = 100.sp)
                val trial = measurer.measure(time, figure, softWrap = false)
                val fit = minOf(size.width * .82f / trial.size.width, size.height * .34f / trial.size.height, 3.48f)
                val timer = measurer.measure(time, figure.copy(fontSize = (100 * fit).sp, lineHeight = (100 * fit).sp), softWrap = false)
                val at = Offset((size.width - timer.size.width) / 2, size.height * .43f - timer.size.height / 2)
                onDrawBehind {
                    val root = 4.dp.toPx()
                    val edge = root + (size.width - 6.dp.toPx() - root) * progress.value
                    clipRect(right = edge) { drawText(timer, c.onTape, at) }
                    clipRect(left = edge) { drawText(timer, c.faceInk, at) }
                }
            },
        )
        Column(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 16.dp)
                .clip(Mw.panel).background(c.surface).padding(12.dp),
        ) {
            Text(view.title, style = Type.title, color = c.text)
            Note(view.about, Modifier.padding(bottom = 4.dp))
            if (session.rounds > 1) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(4.dp)) {
                repeat(session.rounds) { i ->
                    Spacer(Modifier.weight(1f).heightIn(min = 4.dp).drawBehind {
                        drawRect(c.sunken)
                        drawRect(c.muted, size = Size(size.width * view.done(i + 1), size.height))
                    })
                }
            }
            HoldButton("End early", "Hold for 2 seconds", Modifier.fillMaxWidth(), SessionView::endEarly)
            EmergencyPass()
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
    Box(
        modifier.clip(Mw.control).background(c.control).border(1.dp, c.line, Mw.control).heightIn(min = 44.dp)
            .drawBehind { drawRect(c.stop.copy(alpha = 0.22f), size = Size(size.width * held.value, size.height)) }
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
        Text(if (hinted) hint else text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong, color = c.text)
    }
}
