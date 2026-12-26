package app.minwise.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minwise.data.Apps
import app.minwise.engine.MIN
import kotlinx.coroutines.delay

private val WIDTH = 640.dp

/** The time, moving on at every whole [step] while the screen is visible. */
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

/** A scrolling screen: title row, then content in one readable column. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    /** Space under the content for the navigation bar, when nothing else keeps it. */
    insetBottom: Boolean = bottom == null && onBack != null,
    showHeader: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val insets = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    Column(Modifier.fillMaxSize().background(Mw.colors.ground).windowInsetsPadding(insets).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showHeader) Row(
            Modifier.widthIn(max = WIDTH).fillMaxWidth().heightIn(min = 64.dp)
                .padding(start = if (onBack == null) 16.dp else 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) TapIcon(Icons.Back, "Back", onBack)
            Text(
                title,
                Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 8.dp).semantics { heading() },
                style = Type.head, color = Mw.colors.text,
            )
            actions()
        }
        val end = if (insetBottom) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = WIDTH).fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = if (showHeader) 8.dp else 0.dp, bottom = 32.dp + end),
            content = content,
        )
        if (bottom != null) {
            HorizontalDivider(color = Mw.colors.line)
            Column(
                Modifier.widthIn(max = WIDTH).fillMaxWidth().background(Mw.colors.surface).windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                content = bottom,
            )
        }
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, first: Boolean = false) {
    Text(text, modifier.fillMaxWidth().padding(top = if (first) 0.dp else 24.dp, bottom = 8.dp).semantics { heading() },
        style = Type.title, color = Mw.colors.text)
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Mw.colors.muted) {
    Text(text, modifier, style = Type.small, color = color)
}

/** A ruled register, open at both sides. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) { content(); Divide(0.dp) }
}

@Composable
fun Divide(inset: Dp = 16.dp) = HorizontalDivider(Modifier.padding(start = inset), color = Mw.colors.line)

/** The one primary action of a screen. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Mw.colors
    Control(text, onClick, modifier, enabled, if (enabled) c.onTape else c.muted,
        if (enabled) c.tape else c.sunken, if (enabled) Color(0xFFB78013) else c.line, minHeight = 48.dp)
}

@Composable
fun LineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Mw.colors.text,
    enabled: Boolean = true,
) {
    val c = Mw.colors
    Control(text, onClick, modifier, enabled, if (enabled) color else c.muted,
        if (enabled) c.control else c.sunken, c.line, icon)
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Mw.colors.text) {
    Control(text, onClick, modifier, true, color, Color.Transparent, Color.Transparent)
}

@Composable
private fun Control(
    text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, ink: Color, fill: Color,
    rule: Color, icon: ImageVector? = null, minHeight: Dp = 44.dp,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.heightIn(min = minHeight).clip(Mw.control).background(fill)
            .border(1.dp, if (focused) ink else rule, Mw.control)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = ink)
            Spacer(Modifier.size(8.dp))
        }
        Text(text, style = Type.label, color = ink, textAlign = TextAlign.Center)
    }
}

@Composable
fun TapIcon(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = Mw.colors.text, enabled: Boolean = true,
) {
    Box(modifier.size(44.dp).clip(Mw.control).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(20.dp), tint = if (enabled) tint else tint.copy(alpha = .38f))
    }
}

@Composable
fun MwSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Box(
        modifier.then(if (onChange == null) Modifier else Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange))
            .size(48.dp, 44.dp), Alignment.Center,
    ) {
        Canvas(Modifier.size(40.dp, 22.dp)) {
            drawRect(if (checked) c.case else c.sunken)
            drawRect(if (checked) c.case else c.muted, style = Stroke(1.dp.toPx()))
            val margin = 3.dp.toPx()
            val side = size.height - margin * 2
            val x = if (checked) size.width - side - margin else margin
            drawRect(if (checked) c.faceInk else c.muted, Offset(x, margin), Size(side, side))
            for (i in 1..3) {
                val at = x + i * side / 4
                drawLine(if (checked) c.muted else c.sunken, Offset(at, margin + side / 4), Offset(at, margin + side * .75f), 1.dp.toPx())
            }
        }
    }
}

/** A line of text with a switch. The whole row is the target. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, about: String? = null) {
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.strong, color = Mw.colors.text)
            if (about != null) Note(about)
        }
        MwSwitch(checked, null)
    }
}

/** One of a few options in a list. */
@Composable
fun ChoiceRow(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Dot(selected, Modifier.padding(top = 2.dp))
        Column(Modifier.weight(1f), content = content)
    }
}

@Composable
fun Dot(selected: Boolean, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Canvas(modifier.size(20.dp)) {
        drawRect(if (selected) c.text else c.sunken)
        drawRect(c.muted, style = Stroke(1.dp.toPx()))
        for (i in 1..3) {
            val x = size.width * i / 4
            drawLine(if (selected) c.ground else c.muted, Offset(x, size.height / 4), Offset(x, size.height * .75f), 1.dp.toPx())
        }
    }
}

/** A square check mark, for lists with many choices. */
@Composable
fun Tick(checked: Boolean) {
    val c = Mw.colors
    Box(
        Modifier.size(24.dp).clip(Mw.tape).background(if (checked) c.text else c.surface)
            .border(1.dp, if (checked) c.text else c.muted, Mw.tape),
        Alignment.Center,
    ) { if (checked) Icon(Icons.Check, null, Modifier.size(16.dp), tint = c.ground) }
}

/** Two or three options side by side. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Row(modifier.fillMaxWidth().background(c.sunken).padding(2.dp), Arrangement.spacedBy(2.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(Mw.tape)
                    .background(if (on) c.surface else Color.Transparent)
                    .drawBehind {
                        val inset = 4.dp.toPx()
                        drawLine(if (on) c.text else c.line, Offset(inset, size.height - 2f), Offset(size.width - inset, size.height - 2f), if (on) 2.dp.toPx() else 1f)
                    }
                    .selectable(on, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                Alignment.Center,
            ) { Text(label, style = Type.label, color = if (on) c.text else c.muted, textAlign = TextAlign.Center) }
        }
    }
}

/** A number changed one step at a time. */
@Composable
fun Stepper(label: String, value: Int, text: String, range: IntRange, step: Int, onValue: (Int) -> Unit) {
    val c = Mw.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = Type.body, color = c.text)
        TapIcon(Icons.Minus, "Less, $label", { onValue((value - step).coerceIn(range)) }, Modifier.background(c.control, Mw.tape), enabled = value > range.first)
        Text(text, Modifier.widthIn(min = 64.dp), style = Type.n20, color = c.text, textAlign = TextAlign.Center)
        TapIcon(Icons.Plus, "More, $label", { onValue((value + step).coerceIn(range)) }, Modifier.background(c.control, Mw.tape), enabled = value < range.last)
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
    enabled: Boolean = true,
    inlineLabel: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Mw.colors
    var focused by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (!inlineLabel) Text(label, Modifier.padding(bottom = 4.dp), style = Type.label, color = c.text)
        BasicTextField(
            value, onValue,
            Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            enabled = enabled, textStyle = Type.body.copy(color = if (enabled) c.text else c.muted),
            singleLine = single, minLines = if (single) 1 else 3, keyboardOptions = keyboard,
            keyboardActions = actions, visualTransformation = transform, cursorBrush = SolidColor(c.text),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).background(if (enabled) c.surface else c.sunken, Mw.control)
                        .border(if (focused) 2.dp else 1.dp, if (focused) c.text else c.muted, Mw.control)
                        .padding(start = 12.dp, end = if (trailing == null) 12.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        val hint = placeholder ?: label.takeIf { inlineLabel }
                        if (value.isEmpty() && hint != null) Text(hint, style = Type.body, color = c.muted, maxLines = 1)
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
            Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(Mw.panel).background(Mw.colors.surface)
                .border(1.dp, Mw.colors.line, Mw.panel).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text(title, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Type.title, color = Mw.colors.text)
            Engraving(Modifier.padding(bottom = 12.dp))
            content()
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.End, Alignment.CenterVertically, buttons)
        }
    }
}

@Composable
fun AppIcon(id: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 48.dp.roundToPx() }
    val icon by produceState(Apps.cachedIcon(id), id) { if (value == null) value = Apps.icon(context, id, px) }
    val shown = icon
    if (shown != null) Image(shown, null, modifier.size(size)) else Box(modifier.size(size).clip(Mw.control).background(Mw.colors.sunken))
}

/** The first few apps of a set, and how many more there are. */
@Composable
fun AppIcons(ids: List<String>, size: Dp = 28.dp, max: Int = 5) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        val shown = if (ids.size > max) ids.take(max - 1) else ids
        shown.forEach { AppIcon(it, size) }
        if (ids.size > shown.size) Text("+${ids.size - shown.size}", style = Type.n14, color = Mw.colors.muted)
    }
}

@Composable
fun rememberAppName(id: String): String {
    val context = LocalContext.current
    return remember(id) { Apps.name(context, id) }
}

/** The row that opens the app picker and shows what is picked. */
@Composable
fun AppsRow(ids: List<String>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ids.isEmpty()) {
            Text("Choose apps", Modifier.weight(1f), style = Type.strong, color = Mw.colors.text)
        } else {
            Box(Modifier.weight(1f)) { AppIcons(ids, 32.dp, 6) }
            Text("Change", style = Type.label, color = Mw.colors.muted)
        }
        Icon(Icons.Next, null, Modifier.padding(start = 8.dp).size(20.dp), tint = Mw.colors.muted)
    }
}
