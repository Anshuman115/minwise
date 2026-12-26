package app.minwise.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minwise.data.span
import app.minwise.engine.DAY_MIN
import app.minwise.state.Stretch
import kotlin.math.floor
import kotlin.math.roundToInt

private val Metal = Color(0xFF73766D)
private val Fold = Color(0xFFE0E1D7)
private val Edge = Color(0xFFFFDF6D)
private val Mouth = Color(0xFF171912)
private val FaceRule = Color(0xFF747568)
private val OnSteel = Color(0xFF262016)
private val Signal = Color(0xFFFFC928)
private val Dash = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))

/** Fixed geometry and typeset graduations. Only the clip and the moving hook change while pulling. */
internal class Blade(
    density: Density,
    measurer: TextMeasurer,
    val root: Float,
    val top: Float,
    val depth: Float,
    val end: Float,
    scale: Float,
    print: Boolean = true,
    hours: Boolean = false,
    private val behindCase: Float = root,
    goalMinute: Int? = null,
    sessionPrint: Boolean = false,
) {
    val pitch = ((end - root) / scale).coerceAtLeast(.001f)
    private val indexX = goalMinute?.let { floor(root + pitch * it) + .5f }
    private val index = indexX?.let { x ->
        Path().apply {
            moveTo(x - 4f, top - 3f)
            lineTo(x + 4f, top - 3f)
            lineTo(x, top + 3f)
            close()
        }
    }
    private val longTicks = Path()
    private val shortTicks = Path()
    private val lipShadeEnd = root + with(density) { 9.dp.toPx() }
    private val contact = if (behindCase < root) Brush.horizontalGradient(
        listOf(Color.Black.copy(alpha = .7f), Color.Transparent), root, lipShadeEnd,
    ) else null
    private val steel = Brush.verticalGradient(
        0f to Color(0xFFB78013), .15f to Color(0xFFFFD34A), .46f to Signal,
        .84f to Color(0xFFF7BB1F), 1f to Color(0xFFC98D0D), startY = top, endY = top + depth,
    )
    private val hookWidth = with(density) { (if (depth < 30.dp.toPx()) 6.dp else 8.dp).toPx() }
    private val lip = with(density) { 3.dp.toPx() }
    private val stampPad = with(density) { 2.dp.toPx() }
    private val markDepth = with(density) { minOf(depth, 156.dp.toPx()) }
    private data class Stamp(val text: TextLayoutResult, val x: Float, val y: Float, val reverse: Boolean)
    private val stamps: List<Stamp>

    init {
        val logicalPitch = with(density) { pitch.toDp().value }
        val (short, medium, long) = when {
            logicalPitch >= 12f -> Triple(1, 5, 5)
            logicalPitch >= 4f -> Triple(1, 5, 15)
            logicalPitch >= .8f -> Triple(5, 15, 60)
            logicalPitch >= .27f -> Triple(15, 60, 180)
            else -> Triple(60, 180, 360)
        }
        val font = Type.print.copy(fontSize = with(density) {
            when {
                sessionPrint -> 20.sp
                depth >= 52.dp.toPx() -> 13.sp
                else -> 11.sp
            }
        })
        val minGap = with(density) { 30.dp.toPx() * fontScale }
        val textGap = with(density) { 5.dp.toPx() }
        val minX = root
        stamps = buildList {
            var last = Float.NEGATIVE_INFINITY
            val labelsEvery = if (hours) long else when {
                logicalPitch >= 12f -> 5
                logicalPitch >= 3f -> 15
                logicalPitch >= 1f -> 15
                logicalPitch >= .5f -> 30
                else -> 60
            }
            for (minute in 0..scale.toInt() step short) {
                val x = floor(root + minute * pitch) + .5f
                if (x >= end - 1f) break
                val major = minute % long == 0
                val middle = minute % medium == 0
                val path = if (major || middle) longTicks else shortTicks
                path.moveTo(x, top + 1f)
                path.lineTo(x, top + markDepth * when {
                    major -> .60f
                    middle -> .42f
                    else -> .26f
                })
                if (!print || minute % labelsEvery != 0 || x < minX - 1f || x - last < minGap || hours && minute % 60 != 0) continue
                val laid = measurer.measure(if (hours) "${minute / 60}" else "$minute", font, softWrap = false)
                val y = if (sessionPrint) top + markDepth * .65f else top + depth - laid.size.height - stampPad
                if (y < top + 3f || x + textGap + laid.size.width + stampPad >= end) continue
                add(Stamp(laid, x + textGap, y, minute > 0 && minute % 60 == 0))
                last = x + laid.size.width * .35f
            }
        }
    }

    private fun hookStart(right: Float) = right.coerceIn(root, end) - hookWidth * .62f

    /** A numeral partly under the hook reads as a different number, so it is left out until the hook has passed. */
    private fun Stamp.underHook(right: Float): Boolean {
        val start = hookStart(right)
        return x - stampPad < start + hookWidth && x + text.size.width + stampPad > start
    }

    fun channel(scope: DrawScope, fill: Color, ink: Color, rule: Color, right: Float = root) = with(scope) {
        drawRect(fill, Offset(root, top), Size((end - root).coerceAtLeast(0f), depth))
        drawLine(rule, Offset(root, top + .5f), Offset(end, top + .5f), 1f)
        drawLine(rule, Offset(root, top + depth - .5f), Offset(end, top + depth - .5f), 1f)
        drawPath(shortTicks, rule.copy(alpha = .55f), style = Stroke(1f))
        drawPath(longTicks, rule, style = Stroke(1f))
        stamps.forEach { if (!it.underHook(right)) drawText(it.text, ink, Offset(it.x, it.y)) }
    }

    fun draw(scope: DrawScope, right: Float, hooked: Boolean = true) = with(scope) {
        val x = right.coerceIn(root, end)
        if (x > behindCase) clipRect(left = behindCase, top = top, right = x, bottom = top + depth) {
            drawRect(steel, Offset(behindCase, top), Size(x - behindCase, depth))
            drawLine(Edge, Offset(behindCase, top + 1.5f), Offset(x, top + 1.5f), 1f)
            drawPath(shortTicks, OnSteel.copy(alpha = .59f), style = Stroke(1f))
            drawPath(longTicks, OnSteel, style = Stroke(1f))
            for (stamp in stamps) {
                if (stamp.x >= x) break
                if (stamp.underHook(right)) continue
                if (stamp.reverse) drawRect(OnSteel, Offset(stamp.x - stampPad, stamp.y), Size(stamp.text.size.width + stampPad * 2, stamp.text.size.height.toFloat()))
                drawText(stamp.text, if (stamp.reverse) Signal else OnSteel, Offset(stamp.x, stamp.y))
            }
            if (contact != null) drawRect(contact, Offset(behindCase, top), Size(lipShadeEnd - behindCase, depth))
        }
        if (hooked) {
            val start = hookStart(right)
            val height = depth + lip * 2
            drawRect(Color(0x990C0C09), Offset(start - 1f, top), Size(1f, depth))
            drawRect(Metal, Offset(start, top - lip), Size(hookWidth, height))
            drawRect(Fold, Offset(start + hookWidth - 3f, top - lip), Size(2f, height))
            drawRect(Color(0xFF4D5047), Offset(start + hookWidth - 1f, top - lip), Size(1f, height))
            val r = minOf(hookWidth * .22f, depth * .13f)
            fun rivet(at: Float) {
                val center = Offset(start + hookWidth * .35f, top + depth * at)
                drawCircle(Fold, r, center)
                drawCircle(Color(0xFF42453B), r, center, style = Stroke(1f))
            }
            rivet(.29f)
            rivet(.71f)
        }
    }

    fun goal(scope: DrawScope, ink: Color, right: Float) {
        val x = indexX ?: return
        val shape = index ?: return
        with(scope) {
            val color = if (x < right) OnSteel else ink
            drawLine(color, Offset(x, top + 4f), Offset(x, top + depth), 1f, pathEffect = Dash)
            drawPath(shape, color)
        }
    }
}

@Composable
internal fun Engraving(modifier: Modifier = Modifier, onFace: Boolean = false) {
    val ink = if (onFace) FaceRule else Mw.colors.line
    Spacer(modifier.fillMaxWidth().height(10.dp).drawWithCache {
        val marks = Path()
        val step = 8.dp.toPx()
        for (i in 0..(size.width / step).toInt()) {
            val x = floor(i * step) + .5f
            marks.moveTo(x, 0f)
            marks.lineTo(x, if (i % 5 == 0) size.height else 4.dp.toPx())
        }
        onDrawBehind { drawPath(marks, ink, style = Stroke(1f)) }
    })
}

private val CaseWidth = 88.dp

/** Where the blade's lower edge meets the straight side of the case, above its rounded corner. */
private const val BladeFoot = .87f

@Composable
fun TapeBar(
    minutes: Float, scale: Float, height: Dp, modifier: Modifier = Modifier,
    goal: Int? = null, withCase: Boolean = false, onFace: Boolean = false,
) {
    val c = Mw.colors
    val shown = animateFloatAsState(minutes, Mw.pull(), label = "blade")
    val measurer = rememberTextMeasurer()
    val caseWidth = if (height >= 70.dp) 96.dp else 64.dp
    val caseHeight = caseWidth / CaseAspect
    Box(modifier.fillMaxWidth().height(if (withCase) caseHeight else height + 8.dp)) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val root = if (withCase) caseWidth.toPx() * .973f else 0f
            val h = (if (withCase) caseHeight.toPx() * .30f else height.toPx()).roundToInt().toFloat()
            val top = (if (withCase) caseHeight.toPx() * BladeFoot - h else (size.height - h) / 2).roundToInt().toFloat()
            val blade = Blade(this, measurer, root, top, h,
                (size.width - 4.dp.toPx()).coerceAtLeast(root), scale, print = height >= 32.dp,
                behindCase = if (withCase) caseWidth.toPx() * .9f else root, goalMinute = goal)
            onDrawBehind {
                val right = blade.root + shown.value * blade.pitch
                blade.channel(this, if (onFace) Mouth else c.sunken, if (onFace) c.faceMuted else c.muted, if (onFace) FaceRule else c.line, right)
                blade.draw(this, right, hooked = withCase || right > blade.root)
                blade.goal(this, if (onFace) c.faceInk else c.text, right)
            }
        })
        if (withCase) Case(false, Modifier.align(Alignment.TopStart).width(caseWidth))
    }
}

@Composable
fun DayTape(closed: List<Stretch>, now: Int?, modifier: Modifier = Modifier, height: Dp = 32.dp, labels: Boolean = true) {
    val c = Mw.colors
    val measurer = rememberTextMeasurer()
    Spacer(modifier.fillMaxWidth().height(height + 8.dp).drawWithCache {
        val blade = Blade(this, measurer, 0f, 4.dp.toPx().roundToInt().toFloat(), height.toPx().roundToInt().toFloat(),
            size.width - if (now == null) 0f else 4.dp.toPx(), DAY_MIN.toFloat(), labels, hours = true)
        val mark = 4.dp.toPx().coerceAtMost(blade.depth / 3)
        onDrawBehind {
            blade.channel(this, c.sunken, c.muted, c.line, if (now == null) Float.NEGATIVE_INFINITY else now * blade.pitch)
            if (now != null) blade.draw(this, now * blade.pitch)
            closed.forEach {
                val x = it.from * blade.pitch
                drawRect(c.stop, Offset(x, blade.top + blade.depth - mark), Size(((it.to - it.from) * blade.pitch).coerceAtLeast(2f), mark))
            }
        }
    })
}

@Composable
internal fun HangingTape(minutes: Int, scale: Float, depth: Dp, goal: Int, modifier: Modifier = Modifier) {
    val c = Mw.colors
    val measurer = rememberTextMeasurer()
    Spacer(modifier.drawWithCache {
        val h = depth.toPx().coerceAtMost(size.width - 5.dp.toPx()).coerceAtLeast(1f).roundToInt().toFloat()
        val blade = Blade(this, measurer, 0f, -h / 2, h, size.height - 3.dp.toPx(), scale, print = false, goalMinute = goal)
        onDrawBehind {
            val right = minutes * blade.pitch
            rotate(90f, Offset.Zero) {
                withTransformForHanging(size.width) {
                    blade.channel(this, c.sunken, c.muted, c.line)
                    blade.draw(this, right, minutes > 0)
                    blade.goal(this, c.text, right)
                }
            }
        }
    })
}

private inline fun DrawScope.withTransformForHanging(width: Float, draw: DrawScope.() -> Unit) {
    drawContext.transform.translate(0f, -width / 2)
    draw()
    drawContext.transform.translate(0f, width / 2)
}

/** The blade moves continuously; only the committed reading snaps to a detent. */
@Composable
fun TapePull(
    value: Int, onValue: (Int) -> Unit, range: IntRange, label: String, modifier: Modifier = Modifier,
    tag: String? = null, onFace: Boolean = false, compact: Boolean = false,
) {
    val c = Mw.colors
    val view = LocalView.current
    val caseWidth = if (compact) 64.dp else CaseWidth
    val caseHeight = caseWidth / CaseAspect
    val density = LocalDensity.current
    val root = with(density) { caseWidth.toPx() * .973f }
    val endPad = with(density) { 5.dp.toPx() }
    val current by rememberUpdatedState(value)
    val report by rememberUpdatedState(onValue)
    var width by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var releasing by remember { mutableStateOf(false) }
    val pitch = (width - root - endPad).coerceAtLeast(1f) / range.last
    var pulled by remember { mutableFloatStateOf(0f) }
    val focus = remember { MutableInteractionSource() }
    val focused = focus.collectIsFocusedAsState()
    val measurer = rememberTextMeasurer()
    val ink = if (onFace) c.faceInk else c.text
    val muted = if (onFace) c.faceMuted else c.muted

    fun snap(px: Float): Int {
        val m = px / pitch
        return (if (m > 60f) (m / 5f).roundToInt() * 5 else m.roundToInt()).coerceIn(range)
    }
    fun choose(minutes: Int) {
        if (minutes == current) return
        view.tick(minutes % 5 == 0)
        report(minutes)
    }

    LaunchedEffect(value, pitch, dragging) {
        if (!dragging && width > 0) {
            val next = value * pitch
            if (pulled == 0f) pulled = next
            else if (pulled != next) animate(pulled, next, animationSpec = if (releasing) Mw.settle() else Mw.pull()) { position, _ -> pulled = position }
            releasing = false
        }
    }

    Column(modifier.fillMaxWidth()) {
        FlowRow(Modifier.padding(bottom = 8.dp).clearAndSetSemantics {}, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            Row {
                Text("$value", Modifier.alignByBaseline(), style = if (compact) Type.n44 else Type.n56, color = ink)
                Text(" min", Modifier.alignByBaseline(), style = Type.title, color = ink)
            }
            val more = listOfNotNull(tag, if (value >= 60) span(value) else null).joinToString(", ")
            if (more.isNotEmpty()) Note(more, Modifier.align(Alignment.Bottom).padding(bottom = 4.dp), muted)
        }
        Box(
            Modifier.fillMaxWidth().height(caseHeight)
                .onSizeChanged { width = it.width }
                .semantics {
                    contentDescription = label
                    stateDescription = span(value)
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), (range.last - range.first - 1).coerceAtLeast(0))
                    setProgress { target ->
                        val next = target.roundToInt().coerceIn(range)
                        val snapped = if (next <= 60 || next == range.last) next else if (next > current) (next + 4) / 5 * 5 else next / 5 * 5
                        choose(snapped.coerceIn(range))
                        true
                    }
                }
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (it.key) {
                        Key.DirectionRight, Key.Plus -> choose((current + if (current >= 60) 5 else 1).coerceIn(range))
                        Key.DirectionLeft, Key.Minus -> choose((current - if (current > 60) 5 else 1).coerceIn(range))
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusable(interactionSource = focus)
                .pointerInput(range, pitch) { detectTapGestures { choose(snap(it.x - root)) } }
                .pointerInput(range, pitch) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val origin = pulled
                        val at = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                        dragging = true
                        var previous = current
                        fun move(x: Float) {
                            pulled = (origin + x - down.position.x).coerceIn(range.first * pitch, range.last * pitch)
                            val next = snap(pulled)
                            if (next != previous) {
                                previous = next
                                view.tick(next % 5 == 0)
                                report(next)
                            }
                        }
                        try {
                            move(at.position.x)
                            horizontalDrag(at.id) { change -> move(change.position.x); change.consume() }
                        } finally {
                            releasing = true
                            dragging = false
                        }
                    }
                }
                .drawWithCache {
                    val h = (size.height * .30f).roundToInt().toFloat()
                    val blade = Blade(this, measurer, root, (size.height * BladeFoot - h).roundToInt().toFloat(), h,
                        (size.width - endPad).coerceAtLeast(root), range.last.toFloat(), behindCase = caseWidth.toPx() * .9f)
                    onDrawBehind {
                        blade.channel(this, if (onFace) Mouth else c.sunken, muted, if (onFace) FaceRule else c.line, blade.root + pulled)
                        blade.draw(this, blade.root + pulled)
                        if (focused.value) drawRect(ink, style = Stroke(2.dp.toPx()))
                    }
                },
        ) { Case(false, Modifier.align(Alignment.TopStart).width(caseWidth)) }
    }
}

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
