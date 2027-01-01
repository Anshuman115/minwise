package app.minwise.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minwise.engine.MIN
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The room the floating bar takes at the bottom of a page, the system's own below it included. None without a bar. */
val LocalBarSpace = staticCompositionLocalOf { Space.none }

/** The room the bar takes at the start of a wide page. The photograph goes on behind it. */
val LocalRailSpace = staticCompositionLocalOf { Space.none }

@Composable
fun rememberNow(step: Long = MIN): State<Long> {
    val owner = LocalLifecycleOwner.current
    return produceState(System.currentTimeMillis(), step, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(step - value % step + 5)
            }
        }
    }
}

/**
 * A scrolling page. A [photo] lies behind its top and scrolls away with it, or stays behind everything when it is [still].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Page(
    header: @Composable () -> Unit,
    photo: Photo? = null,
    still: Boolean = false,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Mw.colors
    val scroll = rememberScrollState()
    val sides = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
    val system = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val end = if (bottom == null) max(LocalBarSpace.current, system) else Space.none
    val rail = LocalRailSpace.current
    val covered = with(LocalDensity.current) { end.toPx() }
    // What the page scrolls to by itself must stop above the bar that floats over it.
    val aboveBar = remember(covered) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                super.calculateScrollDistance(offset, size, containerSize - covered)
        }
    }
    val window = LocalWindowInfo.current.containerSize
    val image = photo?.let { rememberPhoto(it, window.width > window.height) }
    Box(Modifier.fillMaxSize().background(c.ground).photo(image.takeIf { still }, cover = true)) {
        Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides aboveBar) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).photo(image.takeIf { !still }, cover = false).windowInsetsPadding(sides).padding(start = rail),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    header()
                    Column(
                        Modifier.widthIn(max = Dim.form).fillMaxWidth().padding(start = Space.lg, end = Space.lg, bottom = Space.xl + end),
                        content = content,
                    )
                }
            }
            if (bottom != null) {
                Column(
                    Modifier.widthIn(max = Dim.form).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).windowInsetsPadding(sides).padding(start = rail)
                        .padding(horizontal = Space.lg, vertical = Space.md),
                    content = bottom,
                )
            }
        }
        // What scrolls up passes behind the clock, not through it.
        Spacer(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .drawBehind {
                    val fade = Brush.verticalGradient(.6f to c.ground, 1f to c.ground.copy(alpha = 0f))
                    drawRect(fade, alpha = (scroll.value / Space.x3.toPx()).coerceIn(0f, 1f))
                },
        )
    }
}

/** The first line of a page: a word at the start and what can be done at the end. */
@Composable
fun TopLine(title: String?, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.widthIn(max = Dim.form).fillMaxWidth().statusBarsPadding().heightIn(min = Dim.control)
            .padding(start = if (onBack == null) Space.lg else Space.xs, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) TapIcon(Icons.Back, "Back", onBack)
        Text(title.orEmpty(), Modifier.weight(1f), style = Type.title, color = Mw.colors.text)
        actions()
    }
}

/** The top of a page that is named by a large title. */
@Composable
fun Head(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopLine(null, onBack, actions)
    Text(
        title, Modifier.widthIn(max = Dim.form).fillMaxWidth().padding(start = Space.lg, end = Space.lg, bottom = Space.xl).semantics { heading() },
        style = Type.head, color = Mw.colors.text,
    )
}

/** A large number, [size] sp high and smaller where it would not fit. */
@Composable
fun Num(text: String, size: Float, modifier: Modifier = Modifier) {
    BasicText(
        text, modifier, Type.number(size).copy(color = Mw.colors.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
        autoSize = Type.fit(size),
    )
}

/** A box with light rising from its lower edge, or with [corner] from the lower end. */
@Composable
fun Tile(
    modifier: Modifier = Modifier,
    glow: Color? = Mw.colors.glow,
    corner: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Mw.colors
    Column(
        modifier.fillMaxWidth().clip(Mw.control).drawBehind {
            drawRect(c.tile)
            if (glow != null) {
                if (corner) glow(glow, 1f, 1f, .68f, .9f) else glow(glow, .5f, 1.12f, .84f, .63f)
            }
        }.padding(Space.lg),
        content = content,
    )
}

@Composable
fun Heading(text: String, first: Boolean = false) {
    Text(text, Modifier.fillMaxWidth().padding(top = if (first) Space.none else Space.x2, bottom = Space.md).semantics { heading() },
        style = Type.title, color = Mw.colors.text)
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Mw.colors.muted, align: TextAlign? = null) {
    Text(text, modifier, style = Type.small, color = color, textAlign = align)
}

/** A plain box for things that belong together. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = Mw.colors.tile, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Mw.control).background(color), content = content)
}

@Composable
fun Spinner(color: Color) = CircularProgressIndicator(Modifier.size(IconSize.sm), color, strokeWidth = Dim.line, trackColor = Color.Transparent)

@Composable
fun Divide(inset: Dp = Space.none) = HorizontalDivider(Modifier.padding(start = inset), color = Mw.colors.line)

/** The one primary action of a screen. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Mw.colors
    Control(text, onClick, modifier.alpha(if (enabled) 1f else Mw.OFF), enabled, c.onFill, c.fill, minHeight = Dim.main)
}

/** While [busy] it turns a spinner and takes no taps. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val c = Mw.colors
    Control(text, onClick, modifier.alpha(if (enabled) 1f else Mw.OFF), enabled && !busy, c.text, c.glass, icon, busy = busy)
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Mw.colors.muted, minHeight: Dp = Dim.control) {
    Control(text, onClick, modifier, true, color, Color.Transparent, minHeight = minHeight)
}

@Composable
private fun Control(
    text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, ink: Color, fill: Color,
    icon: ImageVector? = null, minHeight: Dp = Dim.control, busy: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.heightIn(min = minHeight).clip(Mw.pill).background(fill)
            .then(if (focused) Modifier.border(Dim.line, Mw.colors.text, Mw.pill) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.sm),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (busy) {
            Spinner(ink)
            Spacer(Modifier.size(Space.sm))
        }
        if (icon != null) {
            Icon(icon, null, Modifier.size(IconSize.md), tint = ink)
            Spacer(Modifier.size(Space.sm))
        }
        Text(text, style = Type.button, color = ink, textAlign = TextAlign.Center)
    }
}

/**
 * Acts after it was held for [ms]. It fills and ticks softly while held, says [holding], and empties when it is let go
 * early. A screen reader acts at once, because it asks for a deliberate double tap anyway.
 */
@Composable
fun HoldButton(text: String, holding: String, ms: Int, color: Color, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val c = Mw.colors
    val context = LocalContext.current
    val done by rememberUpdatedState(onDone)
    val filled = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(held, ms) {
        if (!held) {
            filled.animateTo(0f, Mw.quick())
            return@LaunchedEffect
        }
        launch { filled.animateTo(1f, tween(ms, easing = LinearEasing)) }
        val hum = launch { context.hum() }
        // The action has its own clock: turning animations off must not turn a tap into a hold.
        delay(ms.toLong())
        hum.cancel()
        held = false
        done()
    }
    Box(
        modifier.clip(Mw.pill).background(c.press).heightIn(min = Dim.main)
            .drawBehind { drawRect(color, size = Size(size.width * filled.value, size.height)) }
            .then(if (focused) Modifier.border(Dim.line, c.text, Mw.pill) else Modifier)
            .semantics {
                role = Role.Button
                onClick(text) {
                    done()
                    true
                }
            }
            .onKeyEvent {
                if (it.key != Key.Enter && it.key != Key.DirectionCenter && it.key != Key.Spacebar) return@onKeyEvent false
                // A key that stays down repeats, and must not start a second hold after the first is done.
                if (it.type != KeyEventType.KeyDown) held = false
                else if (it.nativeKeyEvent.repeatCount == 0) held = true
                true
            }
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) held = false
            }
            .focusable()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    held = true
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        held = false
                    }
                }
            },
        Alignment.Center,
    ) { Text(if (held) holding else text, style = Type.button, color = c.text) }
}

@Composable
fun TapIcon(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = Mw.colors.text, enabled: Boolean = true,
) {
    Box(modifier.size(Dim.tap).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(IconSize.lg), tint = if (enabled) tint else tint.copy(alpha = Mw.OFF))
    }
}

/** The round minus and plus beside a number. */
@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TapIcon(icon, label, onClick, modifier.clip(CircleShape).background(Mw.colors.glass), enabled = enabled)
}

@Composable
fun MwSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Box(
        modifier.then(if (onChange == null) Modifier else Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange))
            .size(Dim.control, Dim.tap), Alignment.Center,
    ) {
        Canvas(Modifier.size(Dim.tap, Dim.knob)) {
            val round = CornerRadius(size.height / 2)
            if (checked) drawRoundRect(c.fill, cornerRadius = round)
            else drawRoundRect(c.edge, cornerRadius = round, style = Stroke(Dim.hairline.toPx()))
            val x = if (checked) size.width - size.height / 2 else size.height / 2
            drawCircle(if (checked) c.onFill else c.muted, size.height / if (checked) 3 else 4, Offset(x, size.height / 2))
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, about: String? = null) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = Dim.main).padding(horizontal = Space.lg, vertical = Space.md),
        horizontalArrangement = Arrangement.spacedBy(Space.lg), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.row, color = Mw.colors.text)
            if (about != null) Note(about)
        }
        MwSwitch(checked, null)
    }
}

@Composable
fun ChoiceRow(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = Dim.main).padding(horizontal = Space.lg, vertical = Space.md),
        horizontalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Dot(selected, Modifier.padding(top = Space.xxs))
        Column(Modifier.weight(1f), content = content)
    }
}

@Composable
fun Dot(selected: Boolean, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Canvas(modifier.size(IconSize.md)) {
        val line = Dim.hairline.toPx()
        if (selected) {
            drawCircle(c.fill)
            drawCircle(c.onFill, size.width / 6)
        } else {
            drawCircle(c.edge, (size.width - line) / 2, style = Stroke(line))
        }
    }
}

@Composable
fun Tick(checked: Boolean) {
    val c = Mw.colors
    Box(
        Modifier.size(IconSize.lg).clip(Mw.box).then(if (checked) Modifier.background(c.fill) else Modifier.border(Dim.hairline, c.edge, Mw.box)),
        Alignment.Center,
    ) { if (checked) Icon(Icons.Check, null, Modifier.size(IconSize.sm), tint = c.onFill) }
}

@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Row(modifier.fillMaxWidth().clip(Mw.control).background(c.glass).padding(Space.xxs)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(Mw.inner)
                    .background(if (on) c.fill else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = Dim.tap).padding(horizontal = Space.xs, vertical = Space.sm),
                Alignment.Center,
            ) { Text(label, style = Type.label, color = if (on) c.onFill else c.text, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun Stepper(label: String, value: Int, text: String, range: IntRange, onValue: (Int) -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().heightIn(min = Dim.main).padding(horizontal = Space.lg), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Type.row, color = c.text)
        RoundButton(Icons.Minus, "Less, $label", { onValue(value - 1) }, enabled = value > range.first)
        Text(text, Modifier.widthIn(min = Space.x4), style = Type.row, color = c.text, textAlign = TextAlign.Center)
        RoundButton(Icons.Plus, "More, $label", { onValue(value + 1) }, enabled = value < range.last)
    }
}

@Composable
fun Field(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    single: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    transform: VisualTransformation = VisualTransformation.None,
    inlineLabel: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Mw.colors
    var focused by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (!inlineLabel) Text(label, Modifier.padding(bottom = Space.sm), style = Type.label, color = c.text)
        BasicTextField(
            value, onValue,
            Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            textStyle = Type.body.copy(color = c.text),
            singleLine = single, minLines = if (single) 1 else 3, keyboardOptions = keyboard,
            keyboardActions = actions, visualTransformation = transform, cursorBrush = SolidColor(c.text),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dim.control).background(c.well, Mw.control)
                        .then(if (focused) Modifier.border(Dim.line, c.text, Mw.control) else Modifier)
                        .padding(start = Space.lg, end = if (trailing == null) Space.lg else Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = Space.md)) {
                        val hint = placeholder ?: label.takeIf { inlineLabel }
                        if (value.isEmpty() && hint != null) Text(hint, style = Type.body, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
    }
}

/** Looks like a [Field] and opens a list to choose from. While [busy] it turns a spinner and takes no taps. */
@Composable
fun PickField(label: String, value: String, hint: String, onClick: () -> Unit, enabled: Boolean = true, busy: Boolean = false) {
    val c = Mw.colors
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, Modifier.padding(bottom = Space.sm).clearAndSetSemantics {}, style = Type.label, color = c.text)
        Row(
            Modifier.fillMaxWidth().alpha(if (enabled) 1f else Mw.OFF).heightIn(min = Dim.control).clip(Mw.control).background(c.well)
                .then(if (focused) Modifier.border(Dim.line, c.text, Mw.control) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .clickable(enabled = enabled && !busy, role = Role.DropdownList, onClick = onClick)
                .semantics { contentDescription = label }
                .padding(horizontal = Space.lg, vertical = Space.md),
            Arrangement.spacedBy(Space.md), Alignment.CenterVertically,
        ) {
            Text(value.ifEmpty { hint }, Modifier.weight(1f), style = Type.body, color = if (value.isEmpty()) c.muted else c.text)
            if (busy) Spinner(c.text) else Icon(Icons.Down, null, Modifier.size(IconSize.md), tint = c.muted)
        }
    }
}

/** An explanation that stays out of the way until someone asks for it. */
@Composable
fun More(title: String, text: String, modifier: Modifier = Modifier) {
    val c = Mw.colors
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.clip(Mw.inner).clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = if (open) "Open" else "Closed" }.heightIn(min = Dim.tap),
            Arrangement.spacedBy(Space.xs), Alignment.CenterVertically,
        ) {
            Text(title, style = Type.label, color = c.muted)
            Icon(Icons.Down, null, Modifier.size(IconSize.sm).rotate(if (open) 180f else 0f), tint = c.muted)
        }
        if (open) Note(text)
    }
}

@Composable
fun MwDialog(
    title: String,
    onDismiss: () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = Dim.card).fillMaxWidth().clip(Mw.card).background(Mw.colors.tile)
                .verticalScroll(rememberScrollState()).padding(Space.xl),
        ) {
            Text(title, Modifier.padding(bottom = Space.lg).semantics { heading() }, style = Type.sentence, color = Mw.colors.text)
            content()
            Row(Modifier.fillMaxWidth().padding(top = Space.xl), Arrangement.spacedBy(Space.sm, Alignment.End), Alignment.CenterVertically, buttons)
        }
    }
}
