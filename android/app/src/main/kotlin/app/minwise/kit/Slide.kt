package app.minwise.kit

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.minwise.data.span
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * A whole number that is dragged. The start of the track stands for [from] and its end for [scale]; what can be chosen is
 * [range]. [step] is the size of a step up from a value.
 */
class Slide(
    val value: Int,
    val range: IntRange,
    val label: String,
    val from: Int = 0,
    val scale: Int = range.last,
    val step: (Int) -> Int = { 1 },
    val state: (Int) -> String = ::span,
    val onValue: (Int) -> Unit,
) {
    val share: Float get() = ((value - from).toFloat() / (scale - from)).coerceIn(0f, 1f)

    /** The value at [share] of the track. */
    fun at(share: Float) = snap(from + share * (scale - from))

    fun snap(raw: Float): Int {
        val by = step(raw.toInt())
        return ((raw / by).roundToInt() * by).coerceIn(range)
    }
}

/** Minutes on a line: single ones up to an hour, then by five. */
fun minutesSlide(value: Int, range: IntRange, label: String, state: (Int) -> String = ::span, onValue: (Int) -> Unit) =
    Slide(value, range, label, from = range.first, step = { if (it >= 60) 5 else 1 }, state = state, onValue = onValue)

/** Keys, focus and a screen reader for [slide]. Returns what a drag calls with a new value. */
@Composable
private fun rememberChoose(slide: Slide): (Int) -> Unit {
    val view = LocalView.current
    val latest by rememberUpdatedState(slide)
    return remember(view) {
        { next ->
            val to = next.coerceIn(latest.range)
            if (to != latest.value) {
                view.tick(to % 5 == 0)
                latest.onValue(to)
            }
        }
    }
}

@Composable
private fun Modifier.slides(slide: Slide, shape: Shape, choose: (Int) -> Unit): Modifier {
    val latest by rememberUpdatedState(slide)
    val focus = remember { MutableInteractionSource() }
    val focused by focus.collectIsFocusedAsState()

    fun up() = choose(latest.value + latest.step(latest.value))
    fun down() = choose(latest.value - latest.step(latest.value - 1))

    return this
        .semantics {
            contentDescription = slide.label
            stateDescription = slide.state(slide.value)
            val steps = (slide.range.last - slide.range.first) / slide.step(slide.range.first) - 1
            progressBarRangeInfo =
                ProgressBarRangeInfo(slide.value.toFloat(), slide.range.first.toFloat()..slide.range.last.toFloat(), steps.coerceAtLeast(0))
            setProgress { target ->
                val next = latest.snap(target)
                // A small nudge must move even where the steps are larger than it.
                if (next == latest.value && target.roundToInt() != latest.value) {
                    if (target > latest.value) up() else down()
                } else choose(next)
                true
            }
        }
        .onKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (it.key) {
                Key.DirectionRight, Key.DirectionUp, Key.Plus -> up()
                Key.DirectionLeft, Key.DirectionDown, Key.Minus -> down()
                Key.PageUp -> choose(latest.value + 10)
                Key.PageDown -> choose(latest.value - 10)
                Key.MoveHome -> choose(latest.range.first)
                Key.MoveEnd -> choose(latest.range.last)
                else -> return@onKeyEvent false
            }
            true
        }
        .focusable(interactionSource = focus)
        .then(if (focused) Modifier.border(Dim.line, Mw.colors.text, shape) else Modifier)
}

/** A straight track. Upward drags are left to the page. At the edge of the screen a drag moves the knob and does not go back. */
@Composable
fun LineSlider(slide: Slide, modifier: Modifier = Modifier) {
    val c = Mw.colors
    val latest by rememberUpdatedState(slide)
    val choose = rememberChoose(slide)
    val knob = Dim.knob / 2
    Canvas(
        modifier.fillMaxWidth().height(Dim.tap).systemGestureExclusion().slides(slide, Mw.control, choose)
            .pointerInput(Unit) {
                fun share(x: Float) = (x - knob.toPx()) / (size.width - 2 * knob.toPx()).coerceAtLeast(1f)
                detectTapGestures { choose(latest.at(share(it.x))) }
            }
            .pointerInput(Unit) {
                fun share(x: Float) = (x - knob.toPx()) / (size.width - 2 * knob.toPx()).coerceAtLeast(1f)
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    choose(latest.at(share(change.position.x)))
                }
            },
    ) {
        val mid = size.height / 2
        val r = knob.toPx()
        val at = r + (size.width - 2 * r) * slide.share
        val thick = Dim.track.toPx()
        drawLine(Ink.track, Offset(thick / 2, mid), Offset(size.width - thick / 2, mid), thick, StrokeCap.Round)
        drawLine(c.accent, Offset(thick / 2, mid), Offset(at, mid), thick, StrokeCap.Round)
        drawCircle(c.fill, r, Offset(at, mid))
    }
}

/** The round dial: one turn stands for [Slide.scale]. Only its ring takes a drag, so a page can still be scrolled from the middle. */
@Composable
fun Dial(slide: Slide, unit: String, modifier: Modifier = Modifier, size: Dp = Dim.dial) {
    val c = Mw.colors
    val latest by rememberUpdatedState(slide)
    val choose = rememberChoose(slide)
    Box(
        modifier.size(size).slides(slide, CircleShape, choose)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val middle = Offset(this.size.width / 2f, this.size.height / 2f)
                    if (hypot(down.position.x - middle.x, down.position.y - middle.y) < middle.x * .5f) return@awaitEachGesture
                    var last = latest.share
                    fun turn(to: Offset, first: Boolean) {
                        val angle = atan2(to.x - middle.x, middle.y - to.y) / (2 * PI.toFloat())
                        val share = if (angle < 0) angle + 1 else angle
                        // Past the top the dial stays at the end it came from.
                        if (!first && abs(share - last) > .5f) {
                            choose(if (last > .5f) latest.range.last else latest.range.first)
                            return
                        }
                        last = share
                        choose(latest.at(share))
                    }
                    down.consume()
                    turn(down.position, first = true)
                    drag(down.id) {
                        it.consume()
                        turn(it.position, first = false)
                    }
                }
            }
            .drawBehind { dial(slide.share, slide.range.last.toFloat() / slide.scale, c.accent) },
        Alignment.Center,
    ) {
        DialNumber(slide.value, unit, size, Modifier.clearAndSetSemantics {})
    }
}

/** The dial with nothing to turn: a count of [value] out of [scale], its ring filled by [progress] towards the next one. */
@Composable
fun CountDial(value: Int, scale: Int, unit: String, progress: () -> Float, modifier: Modifier = Modifier, size: Dp = Dim.dial) {
    val accent = Mw.colors.accent
    Box(modifier.size(size).drawBehind { dial(value.toFloat() / scale, 1f, accent, arc = progress(), knob = false) }, Alignment.Center) {
        DialNumber(value, unit, size)
    }
}

@Composable
private fun DialNumber(value: Int, unit: String, size: Dp, modifier: Modifier = Modifier) {
    val c = Mw.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Both fit the plate of the dial, whatever the text size of the system is.
        val density = LocalDensity.current
        val number = with(density) { (size * .27f).toSp() }
        Text("$value", style = Type.number(number.value), color = c.text, softWrap = false)
        Text(unit, style = Type.label.copy(fontSize = with(density) { Type.label.fontSize.value.dp.toSp() }), color = c.text)
    }
}

/** The small knock under the finger for each step, a stronger one every fifth. */
internal fun View.tick(strong: Boolean) {
    performHapticFeedback(
        when {
            Build.VERSION.SDK_INT >= 34 ->
                if (strong) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            strong -> HapticFeedbackConstants.CONTEXT_CLICK
            else -> HapticFeedbackConstants.CLOCK_TICK
        },
    )
}
