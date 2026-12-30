package app.minwise.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minwise.data.Apps
import app.minwise.engine.MIN
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The widest a column of rows gets. */
val WIDTH = 640.dp

/** The room the floating bar takes at the bottom of a page, the system's own below it included. None without a bar. */
val LocalBarSpace = staticCompositionLocalOf { 0.dp }

/** The room the bar takes at the start of a wide page. The photograph goes on behind it. */
val LocalRailSpace = staticCompositionLocalOf { 0.dp }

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
    val end = if (bottom == null) max(LocalBarSpace.current, system) else 0.dp
    val rail = LocalRailSpace.current
    val window = LocalWindowInfo.current.containerSize
    val image = photo?.let { rememberPhoto(it, window.width > window.height) }
    Box(Modifier.fillMaxSize().background(c.ground).photo(image.takeIf { still }, cover = true)) {
        Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).photo(image.takeIf { !still }, cover = false).windowInsetsPadding(sides).padding(start = rail),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                header()
                Column(
                    Modifier.widthIn(max = WIDTH).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 24.dp + end),
                    content = content,
                )
            }
            if (bottom != null) {
                Column(
                    Modifier.widthIn(max = WIDTH).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).windowInsetsPadding(sides).padding(start = rail)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    content = bottom,
                )
            }
        }
        // What scrolls up passes behind the clock, not through it.
        Spacer(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .drawBehind {
                    val fade = Brush.verticalGradient(.6f to c.ground, 1f to c.ground.copy(alpha = 0f))
                    drawRect(fade, alpha = (scroll.value / 48.dp.toPx()).coerceIn(0f, 1f))
                },
        )
    }
}

/** The first line of a page: a word at the start and what can be done at the end. */
@Composable
fun TopLine(title: String?, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.widthIn(max = WIDTH).fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp)
            .padding(start = if (onBack == null) 22.dp else 10.dp, end = 10.dp),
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
        title, Modifier.widthIn(max = WIDTH).fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 20.dp).semantics { heading() },
        style = Type.head, color = Mw.colors.text,
    )
}

/** A large number, [size] sp high and smaller where it would not fit. */
@Composable
fun Num(text: String, size: Float, modifier: Modifier = Modifier) {
    BasicText(
        text, modifier, Type.number(size).copy(color = Mw.colors.text, textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(28.sp, size.sp, 2.sp),
    )
}

/** A box with light rising from its lower edge, or with [corner] from the lower end. */
@Composable
fun Tile(
    modifier: Modifier = Modifier,
    glow: Color? = Mw.colors.glow,
    corner: Boolean = false,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Mw.colors
    Column(
        modifier.fillMaxWidth().clip(Mw.tile).drawBehind {
            drawRect(c.tile)
            if (glow != null) {
                if (corner) glow(glow, 1f, 1f, .68f, .9f) else glow(glow, .5f, 1.12f, .84f, .63f)
            }
        }.padding(padding),
        content = content,
    )
}

@Composable
fun Heading(text: String, first: Boolean = false) {
    Text(text, Modifier.fillMaxWidth().padding(start = 6.dp, top = if (first) 0.dp else 28.dp, bottom = 10.dp).semantics { heading() },
        style = Type.title, color = Mw.colors.text)
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Mw.colors.muted, align: TextAlign? = null) {
    Text(text, modifier, style = Type.small, color = color, textAlign = align)
}

/** A plain box for things that belong together. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = Mw.colors.tile, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Mw.tile).background(color), content = content)
}

@Composable
fun Spinner(color: Color) = CircularProgressIndicator(Modifier.size(16.dp), color, strokeWidth = 2.dp, trackColor = Color.Transparent)

@Composable
fun Divide(inset: Dp = 0.dp) = HorizontalDivider(Modifier.padding(start = inset), color = Mw.colors.line)

/** The one primary action of a screen. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Mw.colors
    Control(text, onClick, modifier.alpha(if (enabled) 1f else .38f), enabled, c.onFill, c.fill, Mw.main, minHeight = 56.dp)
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
    Control(text, onClick, modifier.alpha(if (enabled) 1f else .38f), enabled && !busy, c.text, c.glass, Mw.main, icon, busy = busy)
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Mw.colors.muted) {
    Control(text, onClick, modifier, true, color, Color.Transparent, Mw.main)
}

@Composable
private fun Control(
    text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, ink: Color, fill: Color,
    shape: RoundedCornerShape, icon: ImageVector? = null, minHeight: Dp = 48.dp, busy: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.heightIn(min = minHeight).clip(shape).background(fill)
            .then(if (focused) Modifier.border(2.dp, Mw.colors.text, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (busy) {
            Spinner(ink)
            Spacer(Modifier.size(8.dp))
        }
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = ink)
            Spacer(Modifier.size(8.dp))
        }
        Text(text, style = Type.button, color = ink, textAlign = TextAlign.Center)
    }
}

/**
 * Acts after it was held for [ms]. It fills while held, says [holding], and empties when it is let go early. A screen
 * reader acts at once, because it asks for a deliberate double tap anyway.
 */
@Composable
fun HoldButton(text: String, holding: String, ms: Int, color: Color, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val c = Mw.colors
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
        // The action has its own clock: turning animations off must not turn a tap into a hold.
        delay(ms.toLong())
        held = false
        done()
    }
    Box(
        modifier.clip(Mw.main).background(Color.White.copy(alpha = .17f)).heightIn(min = 56.dp)
            .drawBehind { drawRect(color, size = Size(size.width * filled.value, size.height)) }
            .then(if (focused) Modifier.border(2.dp, c.text, Mw.main) else Modifier)
            .semantics {
                role = Role.Button
                onClick(text) {
                    done()
                    true
                }
            }
            .onKeyEvent {
                if (it.key != Key.Enter && it.key != Key.DirectionCenter && it.key != Key.Spacebar) return@onKeyEvent false
                held = it.type == KeyEventType.KeyDown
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
    Box(modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), tint = if (enabled) tint else tint.copy(alpha = .38f))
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
            .size(52.dp, 44.dp), Alignment.Center,
    ) {
        Canvas(Modifier.size(44.dp, 26.dp)) {
            val round = CornerRadius(size.height / 2)
            if (checked) drawRoundRect(c.fill, cornerRadius = round)
            else drawRoundRect(c.edge, cornerRadius = round, style = Stroke(1.dp.toPx()))
            val x = if (checked) size.width - size.height / 2 else size.height / 2
            drawCircle(if (checked) c.onFill else c.muted, (if (checked) 9.dp else 7.dp).toPx(), Offset(x, size.height / 2))
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, about: String? = null) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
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
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Dot(selected, Modifier.padding(top = 1.dp))
        Column(Modifier.weight(1f), content = content)
    }
}

@Composable
fun Dot(selected: Boolean, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Canvas(modifier.size(20.dp)) {
        val line = 1.dp.toPx()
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
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(24.dp).clip(shape).then(if (checked) Modifier.background(c.fill) else Modifier.border(1.dp, c.edge, shape)),
        Alignment.Center,
    ) { if (checked) Icon(Icons.Check, null, Modifier.size(16.dp), tint = c.onFill) }
}

@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Row(modifier.fillMaxWidth().clip(Mw.control).background(c.glass).padding(3.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) c.fill else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                Alignment.Center,
            ) { Text(label, style = Type.label, color = if (on) c.onFill else c.text, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun Stepper(label: String, value: Int, text: String, range: IntRange, onValue: (Int) -> Unit) {
    val c = Mw.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Type.row, color = c.text)
        RoundButton(Icons.Minus, "Less, $label", { onValue(value - 1) }, enabled = value > range.first)
        Text(text, Modifier.widthIn(min = 72.dp), style = Type.row, color = c.text, textAlign = TextAlign.Center)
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
        if (!inlineLabel) Text(label, Modifier.padding(start = 6.dp, bottom = 8.dp), style = Type.label, color = c.text)
        BasicTextField(
            value, onValue,
            Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            textStyle = Type.body.copy(color = c.text),
            singleLine = single, minLines = if (single) 1 else 3, keyboardOptions = keyboard,
            keyboardActions = actions, visualTransformation = transform, cursorBrush = SolidColor(c.text),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp).background(c.well, Mw.control)
                        .then(if (focused) Modifier.border(2.dp, c.text, Mw.control) else Modifier)
                        .padding(start = 18.dp, end = if (trailing == null) 18.dp else 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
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

@Composable
fun MwDialog(
    title: String,
    onDismiss: () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(Mw.card).background(Mw.colors.tile)
                .verticalScroll(rememberScrollState()).padding(24.dp),
        ) {
            Text(title, Modifier.padding(bottom = 16.dp).semantics { heading() }, style = Type.sentence, color = Mw.colors.text)
            content()
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically, buttons)
        }
    }
}

@Composable
fun AppIcon(id: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 48.dp.roundToPx() }
    val icon by produceState(Apps.cachedIcon(id), id) { if (value == null) value = Apps.icon(context, id, px) }
    val shown = icon
    if (shown != null) Image(shown, null, modifier.size(size))
    else Box(modifier.size(size).clip(RoundedCornerShape(10.dp)).background(Mw.colors.glass))
}

@Composable
fun AppIcons(ids: List<String>, size: Dp = 28.dp, max: Int = 5) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val shown = if (ids.size > max) ids.take(max - 1) else ids
        shown.forEach { AppIcon(it, size) }
        if (ids.size > shown.size) Text("+${ids.size - shown.size}", style = Type.small, color = Mw.colors.muted)
    }
}

@Composable
fun rememberAppName(id: String): String {
    val context = LocalContext.current
    return remember(id) { Apps.name(context, id) }
}

@Composable
fun AppsRow(ids: List<String>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, ripple(), role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ids.isEmpty()) {
            Text("Choose apps", Modifier.weight(1f), style = Type.row, color = Mw.colors.text)
        } else {
            Box(Modifier.weight(1f)) { AppIcons(ids, 32.dp, 6) }
            Text("Change", style = Type.label, color = Mw.colors.muted)
        }
        Icon(Icons.Next, null, Modifier.padding(start = 8.dp).size(20.dp), tint = Mw.colors.muted)
    }
}
