package app.minwise.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import app.minwise.data.time
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Window
import app.minwise.engine.length
import app.minwise.kit.Dim
import app.minwise.kit.Ink
import app.minwise.kit.Mw
import app.minwise.kit.Space
import app.minwise.kit.Type
import app.minwise.kit.tick
import kotlin.math.abs
import kotlin.math.roundToInt

private const val Quarter = 15
private enum class Grip { START, END, SPAN }

private fun Window.grip(g: Grip) = when (g) {
    Grip.START, Grip.SPAN -> start
    Grip.END -> end
}

private fun Window.move(g: Grip, delta: Int): Window = when (g) {
    Grip.START -> copy(start = (start + delta).coerceIn(0, DAY_MIN - Quarter))
    Grip.END -> copy(end = (end + delta).coerceIn(0, DAY_MIN))
    Grip.SPAN -> {
        val newStart = (start + delta).mod(DAY_MIN)
        val newEnd = newStart + length
        copy(start = newStart, end = if (newEnd > DAY_MIN) newEnd - DAY_MIN else newEnd)
    }
}

@Composable
internal fun RuleTimeline(window: Window, except: Boolean, onChange: (Window) -> Unit, modifier: Modifier = Modifier) {
    val c = Mw.colors
    val measure = rememberTextMeasurer()
    val view = LocalView.current
    val latest by rememberUpdatedState(window)
    val change by rememberUpdatedState(onChange)
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val gutter = with(density) { Space.xl.toPx() }
    val target = with(density) { Dim.tap.toPx() }
    // The hour numbers grow with the text size, and the lane under them moves down with them.
    val laneTop = Space.xl + with(density) { measure.measure("00", Type.small).size.height.toDp() }
    fun position(minute: Int, size: Float) = gutter + (size - gutter * 2).coerceAtLeast(1f) * minute / DAY_MIN

    Box(
        modifier.fillMaxWidth().height(laneTop + Space.x4 + Space.lg).clip(Mw.control).background(c.tile).onSizeChanged { width = it.width }
            .drawWithCache {
                val step = if (size.width < Dim.narrow.toPx() * fontScale) 6 else 3
                val marked = (0..24 step step).map { hour ->
                    val text = measure.measure(hour.toString().padStart(2, '0'), Type.small, softWrap = false)
                    text to position(hour * 60, size.width) - text.size.width / 2f
                }
                val line = laneTop.toPx() + Space.x2.toPx()
                val bar = Space.lg.toPx()
                val dot = Dim.dot.toPx() / 2
                val lineStart = position(0, size.width)
                val lineEnd = position(DAY_MIN, size.width)
                val ink = if (except) c.text else c.accent
                val fill = ink.copy(alpha = Ink.BAND)
                onDrawBehind {
                    marked.forEach { (text, x) -> drawText(text, c.muted, Offset(x, Space.lg.toPx())) }
                    drawRect(c.line, Offset(lineStart, line - Dim.line.toPx() / 2), Size(lineEnd - lineStart, Dim.line.toPx()))
                    val w = latest
                    val from = position(w.start, size.width)
                    val to = position(w.end, size.width)
                    fun block(left: Float, right: Float) =
                        drawRoundRect(fill, Offset(left, line - bar / 2), Size(right - left, bar), CornerRadius(bar / 2))
                    if (w.end > w.start) block(from, to) else { block(lineStart, to); block(from, lineEnd) }
                    // The dash in the middle moves the whole window.
                    val middle = position((w.start + w.length / 2).mod(DAY_MIN), size.width)
                    val dash = Size(Space.lg.toPx(), Dim.track.toPx())
                    drawRoundRect(ink, Offset(middle - dash.width / 2, line - dash.height / 2), dash, CornerRadius(dash.height / 2))
                    // The start sits above the line and the end below it, so they stay apart when the window is short.
                    drawCircle(ink, dot, Offset(from, line - Space.sm.toPx()))
                    drawCircle(ink, dot, Offset(to, line + Space.sm.toPx()))
                }
            }
            .pointerInput(gutter, target) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val original = latest
                    val x = down.position.x
                    val left = position(original.start, size.width.toFloat())
                    val right = position(original.end, size.width.toFloat())
                    val distanceLeft = abs(x - left)
                    val distanceRight = abs(x - right)
                    val inside = if (right > left) x in left..right else x >= left || x <= right
                    val separation = abs(right - left)
                    val edge = if (inside && separation > target / 2) minOf(target / 2, separation / 3) else target / 2
                    val grip = when {
                        inside && down.position.y > (laneTop + Space.x3).toPx() -> Grip.SPAN
                        separation < 1f && distanceLeft <= edge -> if (down.position.y < (laneTop + Space.x2).toPx()) Grip.START else Grip.END
                        distanceLeft <= edge && distanceLeft <= distanceRight -> Grip.START
                        distanceRight <= edge -> Grip.END
                        inside -> Grip.SPAN
                        else -> return@awaitEachGesture
                    }
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { it, _ -> it.consume() } ?: return@awaitEachGesture
                    val pitch = (size.width - gutter * 2).coerceAtLeast(1f) / DAY_MIN
                    var previous = original
                    fun move(at: Float) {
                        val shifted = (at - x) / pitch
                        val minute = original.grip(grip)
                        val delta = if (grip == Grip.SPAN) (shifted / Quarter).roundToInt() * Quarter else
                            ((minute + shifted) / Quarter).roundToInt() * Quarter - minute
                        val next = original.move(grip, delta)
                        if (next != previous) {
                            previous = next
                            view.tick(false)
                            change(next)
                        }
                    }
                    move(first.position.x)
                    horizontalDrag(first.id) { move(it.position.x); it.consume() }
                }
            },
    ) {
        val spanCenter = (window.start + window.length / 2).mod(DAY_MIN)
        for (grip in Grip.entries) {
            val label = when (grip) {
                Grip.START -> "Start of hours"
                Grip.END -> "End of hours"
                Grip.SPAN -> "Move hours"
            }
            val at = window.grip(grip)
            val max = if (grip == Grip.END) DAY_MIN else DAY_MIN - Quarter
            var focused by remember { mutableStateOf(false) }
            // Each target sits over its own mark: above the line, below it, or on it.
            val onLine = Space.x2 - Dim.tap / 2
            val drop = when (grip) {
                Grip.START -> onLine - Space.lg
                Grip.END -> onLine + Space.lg
                Grip.SPAN -> onLine
            }
            Box(
                Modifier.offset {
                    val x = position(if (grip == Grip.SPAN) spanCenter else at, width.toFloat()) - target / 2
                    IntOffset(x.coerceIn(0f, (width - target).coerceAtLeast(0f)).roundToInt(), (laneTop + drop).roundToPx())
                }.size(Dim.tap).onFocusChanged { focused = it.isFocused }.drawBehind {
                    if (focused) drawRoundRect(c.text, style = Stroke(Dim.line.toPx()), cornerRadius = CornerRadius(Space.md.toPx()))
                }.semantics {
                    contentDescription = label
                    stateDescription = if (grip == Grip.SPAN) "${time(window.start)} to ${time(window.end % DAY_MIN)}" else time(at % DAY_MIN)
                    progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..max.toFloat(), max / Quarter - 1)
                    setProgress { goal ->
                        val delta = ((goal / Quarter).roundToInt() * Quarter).coerceIn(0, max) - at
                        change(window.move(grip, delta))
                        true
                    }
                }.onKeyEvent {
                    val delta = when (it.key) {
                        Key.DirectionLeft, Key.Minus -> if (grip == Grip.SPAN) -Quarter else ((at - 1) / Quarter * Quarter) - at
                        Key.DirectionRight, Key.Plus -> if (grip == Grip.SPAN) Quarter else (at / Quarter + 1) * Quarter - at
                        else -> return@onKeyEvent false
                    }
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    change(window.move(grip, delta))
                    true
                }.focusable(),
            )
        }
    }
}
