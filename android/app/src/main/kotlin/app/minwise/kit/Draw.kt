package app.minwise.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import app.minwise.data.QUARTERS
import app.minwise.engine.DAY_MIN
import app.minwise.engine.Stretch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The small instruments of Minwise. The same drawings as extension/src/ui/instruments.tsx. */

private fun DrawScope.ray(color: Color, middle: Offset, from: Float, to: Float, angle: Float, width: Float) {
    val x = sin(angle)
    val y = -cos(angle)
    drawLine(color, Offset(middle.x + x * from, middle.y + y * from), Offset(middle.x + x * to, middle.y + y * to), width, StrokeCap.Round)
}

/** One tick for each minute of the goal on a wide arc, fewer where they would touch, those used lit. It fills the width; the arc's top is the top. */
fun DrawScope.minuteArc(used: Int, goal: Int) {
    // Half the width is the sine of the last tick's angle times the radius.
    val far = .72f
    val radius = (size.width / 2 - Dim.line.toPx()) / sin(far)
    val ticks = min(goal, (2 * far * radius / Dim.pitch.toPx()).toInt()).coerceIn(1, 120)
    val lit = if (used >= goal) ticks else used * ticks / goal
    val middle = Offset(size.width / 2, radius)
    val long = radius * .082f
    for (i in 0 until ticks) {
        val angle = if (ticks == 1) 0f else -far + 2 * far * i / (ticks - 1)
        ray(if (i < lit) Ink.lit else Ink.track, middle, radius - long, radius, angle, Dim.line.toPx())
    }
}

/** Sixty ticks round a dark plate, an arc up to [arc] with a [knob], the ticks lit up to [share] and faint past [most]. */
fun DrawScope.dial(share: Float, most: Float, accent: Color, arc: Float = share, knob: Boolean = true) {
    val unit = size.minDimension / Dim.dial.value
    val turn = 2 * PI.toFloat()
    drawCircle(Ink.plate, 78 * unit)
    for (i in 0 until 60) {
        val at = i / 60f
        val color = when {
            i > 0 && at <= share + .001f -> accent
            at <= most + .001f -> Ink.soft
            else -> Ink.track
        }
        ray(color, center, 98 * unit, 110 * unit, at * turn, 2.4f * unit)
    }
    val r = 88 * unit
    // A round cap would show a dot for an arc of nothing.
    if (arc > 0) drawArc(
        accent, -90f, 360 * arc, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r),
        style = Stroke(6 * unit, cap = StrokeCap.Round),
    )
    if (knob) drawCircle(Ink.lit, 9 * unit, Offset(center.x + r * sin(arc * turn), center.y - r * cos(arc * turn)))
}

/** A bell of 42 minutes for every quarter of an hour, summed. */
private fun levels(line: List<Int>) = FloatArray(SAMPLES + 1) { i ->
    val at = i * DAY_MIN / SAMPLES.toFloat()
    var sum = 0f
    for (q in 0 until QUARTERS) {
        val seconds = line[q]
        if (seconds == 0) continue
        val off = (at - q * 15 - 7.5f) / 42
        sum += seconds / 60f * exp(-off * off)
    }
    sum
}

private const val SAMPLES = 160

/** The day as one smooth line up to now. [minute] is the minute of the day. */
class DayCurve(line: List<Int>, minute: Int, size: Size, inset: Float) {
    val path = Path()
    val now: Offset

    init {
        val level = levels(line)
        val peak = maxOf(16f, level.max())
        val cut = (minute.toFloat() / DAY_MIN * SAMPLES).roundToInt()
        fun x(i: Int) = inset + (size.width - 2 * inset) * i / SAMPLES
        fun y(i: Int) = size.height - inset - level[i] / peak * (size.height - 2 * inset)
        path.moveTo(x(0), y(0))
        for (i in 1..cut) path.lineTo(x(i), y(i))
        now = Offset(x(cut), y(cut))
    }
}

fun DrawScope.dayCurve(curve: DayCurve, color: Color) {
    drawPath(curve.path, color, style = Stroke(Dim.line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(Ink.lit, Dim.dot.toPx() / 2, curve.now)
}

/** The 24 hours as a thick line, the closed ones lit. [now] is a minute of the day, marked by a dot. */
@Composable
fun HoursStrip(closed: List<Stretch>, color: Color, modifier: Modifier = Modifier, now: Int? = null) {
    Canvas(modifier.fillMaxWidth().height(Dim.dot)) {
        val thick = Dim.track.toPx()
        val edge = Dim.dot.toPx() / 2
        val mid = size.height / 2
        fun x(minute: Int) = edge + (size.width - 2 * edge) * minute / DAY_MIN
        drawLine(Ink.track, Offset(x(0), mid), Offset(x(DAY_MIN), mid), thick, StrokeCap.Round)
        closed.forEach { drawLine(color, Offset(x(it.from), mid), Offset(x(it.to), mid), thick, StrokeCap.Round) }
        if (now != null) drawCircle(Ink.lit, edge, Offset(x(now), mid))
    }
}

/** A daily limit as dashes, the used ones lit. */
@Composable
fun LimitDashes(used: Int, limit: Int, color: Color, modifier: Modifier = Modifier, most: Int = 30) {
    Canvas(modifier.fillMaxWidth().height(Dim.track)) {
        val count = limit.coerceIn(1, most)
        val lit = if (used >= limit) count else used * count / limit
        val gap = (if (count > 20) Space.xxs else Space.xs).toPx()
        val wide = (size.width - gap * (count - 1)) / count
        for (i in 0 until count) {
            drawRoundRect(
                if (i < lit) color else Ink.track, Offset(i * (wide + gap), 0f), Size(wide, size.height),
                CornerRadius(size.height / 2),
            )
        }
    }
}

/** A bar a day with the goal as a dashed line. The last one is today. */
fun DrawScope.weekBars(minutes: List<Int>, goal: Int, color: Color, goalColor: Color) {
    val thick = Dim.bar.toPx()
    val most = maxOf(goal * 1.15f, minutes.max().toFloat())
    val high = size.height - thick
    val slot = size.width / minutes.size
    fun y(value: Float) = size.height - thick / 2 - value / most * high
    val dash = PathEffect.dashPathEffect(floatArrayOf(Dim.line.toPx(), Space.xs.toPx()))
    drawLine(goalColor, Offset(0f, y(goal.toFloat())), Offset(size.width, y(goal.toFloat())), Dim.hairline.toPx(), pathEffect = dash)
    minutes.forEachIndexed { i, value ->
        val x = slot * (i + .5f)
        val ink = if (i == minutes.lastIndex) Ink.lit else color
        if (value == 0) drawCircle(ink.copy(alpha = Ink.FAINT), thick / 2, Offset(x, y(0f)))
        else drawLine(ink, Offset(x, y(0f)), Offset(x, y(value.toFloat())), thick, StrokeCap.Round)
    }
}

/** A session as one bar: a part for each round and each break, filled up to now. [parts] are minutes, [done] is minutes too. */
@Composable
fun SessionBar(parts: List<Int>, done: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(Dim.bar)) {
        val gap = Space.xs.toPx()
        val each = (size.width - gap * (parts.size - 1)) / parts.sum()
        val round = CornerRadius(size.height / 2)
        var x = 0f
        var before = 0f
        parts.forEach { part ->
            val wide = part * each
            drawRoundRect(Ink.track, Offset(x, 0f), Size(wide, size.height), round)
            val share = ((done - before) / part).coerceIn(0f, 1f)
            if (share > 0) drawRoundRect(Ink.lit, Offset(x, 0f), Size((wide * share).coerceAtLeast(size.height), size.height), round)
            before += part
            x += wide + gap
        }
    }
}

/** The shape, ground and light of the Gate. */
fun Modifier.gateCard(): Modifier = clip(Mw.card).drawBehind {
    drawRect(Look.gate.ground)
    glow(Look.gate.glow, .5f, 0f, 1f, .58f)
}

/** Light that comes from a point at the edge of a box: [across] and [down] are shares of its size, so are the radii. */
fun DrawScope.glow(color: Color, across: Float, down: Float, wide: Float, tall: Float) {
    val at = Offset(size.width * across, size.height * down)
    val r = size.width * wide
    scale(1f, size.height * tall / r, at) {
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), at, r), r, at)
    }
}
