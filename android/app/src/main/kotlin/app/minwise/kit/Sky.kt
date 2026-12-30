package app.minwise.kit

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import app.minwise.data.span
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class Tone { WARM, COOL, EMBER }

/** Where the light stands along the horizon (0 to 1), how strong it is and its colour. A power of 0 is a closed sky. */
@Immutable
data class Light(val at: Float = 0f, val power: Float = 0f, val tone: Tone = Tone.WARM)

/** What is left of the day's goal. Over it, a dim ember at the far end. */
fun goalLight(minutes: Int, goal: Int): Light {
    if (minutes > goal) return Light(1f, .2f, Tone.EMBER)
    val rest = (goal - minutes).toFloat() / goal
    return Light(rest, if (rest > 0) .22f + .58f * rest else 0f)
}

fun passLight(minutes: Float, most: Float = 60f): Light =
    if (minutes > 0) Light(min(1f, minutes / most), .2f + .8f * min(1f, minutes / 60)) else Light()

fun focusLight(minutes: Float): Light = (minutes / 120).coerceIn(0f, 1f).let { Light(max(.001f, it), .2f + .7f * it, Tone.COOL) }

val PausedLight = Light(1f, .2f, Tone.EMBER)

/* The drawing, the same numbers as extension/src/ui/sky.ts */

private class Palette(
    val groundTop: Int, val groundLow: Int, val land: Int, val rim: Int, val air: Int, val airAlpha: Float,
    val dark: Boolean, warm: Array<Int>, cool: Array<Int>, ember: Array<Int>, private val lit: Array<Int>?,
) {
    private val tones = arrayOf(warm, cool, ember)

    /** Core, near, middle and far colour of the light. */
    fun light(tone: Tone) = tones[tone.ordinal]

    /** The lit part of the rim. A glow cannot be added to white, so the light theme draws it in the light's colour. */
    fun rimLight(tone: Tone) = lit?.get(tone.ordinal) ?: tones[tone.ordinal][0]
}

private fun rgb(r: Int, g: Int, b: Int) = 0xFF shl 24 or (r shl 16) or (g shl 8) or b

private fun Int.alpha(a: Float) = (this and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

private fun mix(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val from = a shr shift and 0xFF
        return (from + ((b shr shift and 0xFF) - from) * t).roundToInt()
    }
    return rgb(channel(16), channel(8), channel(0))
}

private val Night = Palette(
    rgb(5, 7, 12), rgb(11, 20, 32), rgb(6, 9, 14), rgb(190, 212, 236).alpha(.22f), rgb(70, 112, 158), .34f, true,
    warm = arrayOf(rgb(255, 242, 224), rgb(255, 184, 124), rgb(176, 112, 104), rgb(52, 84, 126)),
    cool = arrayOf(rgb(244, 250, 255), rgb(164, 206, 242), rgb(74, 124, 172), rgb(30, 66, 106)),
    ember = arrayOf(rgb(255, 214, 196), rgb(232, 112, 84), rgb(120, 52, 52), rgb(44, 38, 58)),
    lit = null,
)

private val Day = Palette(
    rgb(185, 205, 224), rgb(227, 233, 237), rgb(246, 245, 241), rgb(40, 66, 96).alpha(.3f), rgb(255, 255, 255), .55f, false,
    warm = arrayOf(rgb(255, 252, 244), rgb(255, 214, 164), rgb(250, 200, 170), rgb(214, 214, 224)),
    cool = arrayOf(rgb(255, 255, 255), rgb(206, 230, 250), rgb(160, 200, 232), rgb(170, 200, 224)),
    ember = arrayOf(rgb(255, 240, 230), rgb(244, 164, 136), rgb(230, 170, 160), rgb(206, 202, 214)),
    lit = arrayOf(rgb(196, 106, 34), rgb(44, 104, 160), rgb(178, 62, 40)),
)

/** The light as it is on screen now. [show] fades it in and out. */
internal data class Shown(val at: Float, val power: Float, val show: Float, val tone: Tone)

internal fun Light.shown() = Shown(at, power, if (power > 0) 1f else 0f, tone)

/** A shader that is made again only when what it was made from has changed. */
private class Cached<T : Any> {
    private var a = Float.NaN
    private var b = Float.NaN
    private var c = -1
    private var value: T? = null

    inline fun get(x: Float, y: Float, variant: Int, make: () -> T): T =
        value?.takeIf { x == a && y == b && variant == c } ?: make().also {
            value = it
            a = x
            b = y
            c = variant
        }
}

private fun hash(n: Int): Float {
    val v = sin(n * 127.1) * 43758.5453
    return (v - floor(v)).toFloat()
}

private val grain: Bitmap by lazy {
    val pixels = IntArray(128 * 128) { Random.nextInt(256).let { rgb(it, it, it) } }
    Bitmap.createBitmap(pixels, 128, 128, Bitmap.Config.ARGB_8888)
}

/**
 * The one drawing in Minwise: a dark horizon, with light on it for the time there is. It draws on a plain canvas, so the
 * screens, the cover over another app and the widget are the same picture. Positions are pixels, [density] is one dp.
 */
internal class SkyPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val layer = Paint()
    private val matrix = Matrix()
    private val box = RectF()
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val overlay = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
    private val ground = Cached<LinearGradient>()
    private val air = Cached<RadialGradient>()
    private val ring = Cached<RadialGradient>()
    private val bloom = Cached<RadialGradient>()
    private val fall = Cached<RadialGradient>()
    private val rimGradient = Cached<LinearGradient>()
    private val landPath = Cached<Path>()
    private var grainShader: BitmapShader? = null

    /** Cuts the light down to a circle around the sun. */
    private val mask = Paint(Paint.DITHER_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        shader = unit(intArrayOf(rgb(0, 0, 0), 0xD1000000.toInt(), 0x6B000000, 0x24000000, 0), floatArrayOf(0f, .2f, .45f, .7f, 1f))
    }

    private fun unit(colors: IntArray, stops: FloatArray) = RadialGradient(0f, 0f, 1f, colors, stops, Shader.TileMode.CLAMP)

    /** A ring around the middle of the land: [shares] of the way from its edge to [reach] above it. */
    private fun ringShader(cx: Float, cy: Float, radius: Float, reach: Float, dp: Float, colors: IntArray, shares: FloatArray): RadialGradient {
        val outer = radius + reach
        val stops = FloatArray(shares.size) { (radius - dp + shares[it] * (reach + dp)) / outer }
        return RadialGradient(cx, cy, outer, colors, stops, Shader.TileMode.CLAMP)
    }

    private fun reset() {
        paint.shader = null
        paint.xfermode = null
        paint.style = Paint.Style.FILL
        paint.alpha = 255
    }

    /**
     * [horizon] is the y of the top of the land, a circle of [radiusDp]. The light starts and ends [padDp] from the
     * edges. Nothing is drawn outside [width] and [height].
     */
    fun draw(
        canvas: Canvas, width: Float, height: Float, horizon: Float, dp: Float, dark: Boolean, light: Shown,
        radiusDp: Float = 620f, padDp: Float = 30f, sunDp: Float = 4f, stars: Int = 34,
    ) {
        val look = if (dark) Night else Day
        val (core, near, mid, far) = look.light(light.tone)
        val p = light.power
        val on = light.show
        val radius = radiusDp * dp
        val pad = padDp * dp
        val cx = width / 2
        val cy = horizon + radius
        fun y(x: Float) = cy - sqrt(max(0f, radius * radius - (x - cx) * (x - cx)))
        val x = pad + light.at * (width - 2 * pad)
        val sy = y(x)
        val lit = on > .004f
        val variant = light.tone.ordinal * 2 + if (dark) 1 else 0

        canvas.save()
        canvas.clipRect(0f, 0f, width, height)

        reset()
        paint.shader = ground.get(horizon, dp, variant and 1) {
            LinearGradient(0f, 0f, 0f, horizon + 30 * dp, look.groundTop, look.groundLow, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, width, height, paint)

        if (dark) {
            reset()
            for (i in 0 until stars) {
                val px = hash(i + 1) * width
                val py = hash(i + 91) * (horizon - 24 * dp)
                val away = if (on > 0) min(1f, hypot(px - x, (py - sy) * 1.2f) / ((120 + 300 * p) * dp)) else 1f
                paint.color = rgb(214, 228, 246).alpha((.12f + hash(i + 51) * .5f) * (1 - on * p * .7f) * away)
                canvas.drawCircle(px, py, (.4f + hash(i + 31) * .6f) * dp, paint)
            }
        }

        // The thin air that is always there.
        reset()
        paint.shader = air.get(width, horizon, variant and 1) {
            val colors = floatArrayOf(1f, .56f, .26f, .08f, 0f).map { look.air.alpha(look.airAlpha * it) }.toIntArray()
            ringShader(cx, cy, radius, 110 * dp, dp, colors, floatArrayOf(0f, .08f, .25f, .55f, 1f))
        }
        canvas.drawRect(0f, 0f, width, height, paint)

        if (lit) {
            val tall = (80 + 230 * p) * dp
            val wide = 110 * dp + max(300 * dp, width * .42f) * p
            val strength = (on * (.62f + .38f * p) * 255).roundToInt()
            layer.alpha = strength
            layer.xfermode = if (dark) add else null
            box.set(max(0f, x - wide), max(0f, horizon - tall), min(width, x + wide), min(height, sy + wide))
            canvas.saveLayer(box, layer)
            reset()
            paint.shader = ring.get(tall, width * 4096 + horizon, variant) {
                val colors = intArrayOf(
                    core, mix(core, near, .6f).alpha(.9f), near.alpha(.66f), mix(near, mid, .7f).alpha(.42f),
                    mix(mid, far, .6f).alpha(.27f), far.alpha(.1f), far.alpha(0f),
                )
                ringShader(cx, cy, radius, tall, dp, colors, floatArrayOf(0f, .025f, .09f, .22f, .42f, .7f, 1f))
            }
            canvas.drawPaint(paint)
            canvas.save()
            canvas.translate(x, sy)
            canvas.scale(wide, wide)
            canvas.drawPaint(mask)
            canvas.restore()
            canvas.restore()

            val size = (26 + 54 * p) * dp
            reset()
            paint.shader = bloom.get(0f, 0f, variant) {
                unit(intArrayOf(core.alpha(.95f), core.alpha(.5f), near.alpha(.17f), near.alpha(0f)), floatArrayOf(0f, .14f, .4f, 1f))
            }
            paint.alpha = strength
            paint.xfermode = if (dark) add else null
            canvas.withTranslation(x, sy) {
                scale(size, size)
                drawRect(-1f, -1f, 1f, 1f, paint)
            }
        }

        // The land, and the light that falls on it.
        reset()
        paint.color = look.land
        canvas.drawCircle(cx, cy, radius, paint)
        if (lit) {
            val size = (60 + 110 * p) * dp
            reset()
            paint.shader = fall.get(0f, 0f, variant) {
                unit(intArrayOf(near.alpha(.34f), near.alpha(.13f), near.alpha(0f)), floatArrayOf(0f, .3f, 1f))
            }
            paint.alpha = (on * 255).roundToInt()
            canvas.withClip(landPath.get(width, horizon, 0) { Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) } }) {
                translate(x, sy)
                scale(2.2f * size, .62f * size)
                drawRect(-1f, -1f, 1f, 1f, paint)
            }
        }

        reset()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp
        paint.color = look.rim
        canvas.drawCircle(cx, cy, radius, paint)

        if (lit && light.at > 0) {
            val color = look.rimLight(light.tone)
            val glow = near.alpha(.9f * on)
            val gradient = rimGradient.get(0f, 0f, variant) {
                LinearGradient(0f, 0f, 1f, 0f, color.alpha(.35f), color, Shader.TileMode.CLAMP)
            }
            matrix.setScale(max(1f, x - pad), 1f)
            matrix.postTranslate(pad, 0f)
            gradient.setLocalMatrix(matrix)
            val start = Math.toDegrees(atan2(y(pad) - cy, pad - cx).toDouble()).toFloat()
            val end = Math.toDegrees(atan2(sy - cy, x - cx).toDouble()).toFloat()
            paint.shader = gradient
            paint.alpha = (on * 255).roundToInt()
            paint.strokeWidth = 2 * dp
            paint.strokeCap = Paint.Cap.ROUND
            paint.setShadowLayer(8.5f * dp, 0f, 0f, glow)
            box.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(box, start, end - start, false, paint)
            paint.shader = null
            paint.strokeCap = Paint.Cap.BUTT
            paint.style = Paint.Style.FILL
            paint.color = (if (dark) rgb(255, 253, 248) else color).alpha(on)
            paint.setShadowLayer(15f * dp, 0f, 0f, glow)
            canvas.drawCircle(x, sy, sunDp * dp * (.6f + .4f * on), paint)
            paint.clearShadowLayer()
        }

        reset()
        paint.shader = grainShader ?: BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also { grainShader = it }
        paint.alpha = 14
        paint.xfermode = overlay
        canvas.drawRect(0f, 0f, width, height, paint)
        canvas.restore()
    }
}

private fun Float.toward(goal: Float, k: Float) = if (abs(goal - this) > .0015f) this + (goal - this) * k else goal

/** Follows [light]. Frames are asked for only while the two differ, and not at all when the system turned motion off. */
@Composable
private fun rememberShown(light: Light): State<Shown> {
    val shown = remember { mutableStateOf(light.shown()) }
    LaunchedEffect(light) {
        val from = shown.value
        val goal = light.shown().let { if (it.show == 0f && from.show > 0) it.copy(at = from.at) else it }
        // A light that comes up travels from the left to its place.
        var now = from.copy(at = if (from.show == 0f && goal.show > 0) 0f else from.at, tone = goal.tone)
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) now = goal
        var last = 0L
        while (now != goal) {
            withFrameNanos { time ->
                val passed = if (last == 0L) 16f else min(50f, (time - last) / 1_000_000f)
                last = time
                val k = 1 - exp(-passed / 130)
                now = Shown(now.at.toward(goal.at, k), now.power.toward(goal.power, k), now.show.toward(goal.show, k), goal.tone)
                shown.value = now
            }
        }
        shown.value = goal
    }
    return shown
}

/**
 * The sky behind [content]. The horizon is [below] above the bottom of the box, and the land goes on under whatever
 * follows. With a [slide], the sky is dragged to choose minutes. [fade] blends the right edge into the ground.
 */
@Composable
fun SkyBox(
    light: Light,
    modifier: Modifier = Modifier,
    below: Dp = 0.dp,
    sun: Dp = 4.dp,
    radius: Dp? = null,
    slide: Slide? = null,
    fade: Boolean = false,
    /** Names under the two ends of the horizon. */
    ends: Pair<String, String>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val ground = Mw.colors.ground
    val shown = rememberShown(light)
    val painter = remember { SkyPainter() }
    Box(
        modifier.drawBehind {
            val horizon = size.height - below.toPx()
            val wide = size.width > 700.dp.toPx()
            val height = horizon + 170.dp.toPx()
            drawIntoCanvas {
                painter.draw(
                    it.nativeCanvas, size.width, height, horizon, density, dark, shown.value,
                    radiusDp = if (wide) 4200f else radius?.value ?: 620f, padDp = if (wide) 90f else 30f, sunDp = sun.value,
                )
            }
            if (fade) {
                val edge = 48.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, ground), size.width - edge, size.width),
                    Offset(size.width - edge, 0f), size.copy(width = edge, height = height),
                )
            }
        },
    ) {
        // Under the content, so what can be pressed there is pressed and not dragged.
        if (slide != null) {
            SlideArea(slide, if (slide.wide) 90.dp else 30.dp, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp + below))
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            content()
            Spacer(Modifier.height(below))
        }
        if (ends != null) {
            Row(
                // Their tops are 36 under the horizon.
                Modifier.align(Alignment.BottomCenter).widthIn(max = WIDTH).fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = (below - 56.dp).coerceAtLeast(0.dp))
                    // Large text grows downwards, away from the rim.
                    .layout { measurable, constraints ->
                        val placed = measurable.measure(constraints)
                        layout(placed.width, 20.dp.roundToPx()) { placed.place(0, 0) }
                    },
                Arrangement.SpaceBetween,
            ) {
                Note(ends.first)
                Note(ends.second)
            }
        }
    }
}

/* Choosing minutes by dragging */

/**
 * A whole number that is dragged. The left end of the track stands for [from] and the right end for [scale]; what can be
 * chosen is [range]. [step] is the size of a step up from a value. [wide] is set where the sky is a wide one.
 */
class Slide(
    val value: Int,
    val range: IntRange,
    val label: String,
    val from: Int = 0,
    val scale: Int = range.last,
    val wide: Boolean = false,
    val step: (Int) -> Int = { 1 },
    val state: (Int) -> String = ::span,
    val onValue: (Int) -> Unit,
) {
    fun snap(raw: Float): Int {
        val by = step(raw.toInt())
        return ((raw / by).roundToInt() * by).coerceIn(range)
    }
}

/** Takes taps, sideways drags, keys and a screen reader for [slide]. Upward drags are left to the page. */
@Composable
fun SlideArea(slide: Slide, inset: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val view = LocalView.current
    val latest by rememberUpdatedState(slide)
    val focus = remember { MutableInteractionSource() }
    val focused by focus.collectIsFocusedAsState()

    fun choose(next: Int) {
        val to = next.coerceIn(latest.range)
        if (to == latest.value) return
        view.tick(to % 5 == 0)
        latest.onValue(to)
    }

    fun follow(x: Float, width: Float, edge: Float) {
        val share = (x - edge) / (width - 2 * edge).coerceAtLeast(1f)
        choose(latest.snap(latest.from + share * (latest.scale - latest.from)))
    }

    fun up() = choose(latest.value + latest.step(latest.value))
    fun down() = choose(latest.value - latest.step(latest.value - 1))

    Box(
        modifier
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
            .then(if (focused) Modifier.border(2.dp, Mw.colors.text, Mw.box) else Modifier)
            .pointerInput(inset) { detectTapGestures { follow(it.x, size.width.toFloat(), inset.toPx()) } }
            .pointerInput(inset) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    follow(change.position.x, size.width.toFloat(), inset.toPx())
                }
            },
        content = content,
    )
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
