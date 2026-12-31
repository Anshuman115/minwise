package app.minwise.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.core.view.isGone
import app.minwise.R
import app.minwise.data.Gatekeeper
import app.minwise.kit.Dim
import app.minwise.kit.Look
import app.minwise.kit.Mw
import app.minwise.kit.Space
import app.minwise.kit.Type

/** The windows Minwise lays over other apps: one cover for a feed, one curtain over a closed app until the Gate is up. */
class Covers(private val context: Context, private val onCheckIn: () -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var cover: CoverView? = null
    private var curtain: View? = null
    private val hush = Hush(context)
    private var sizes = context.resources.configuration.sizes()

    /** What is up has read its sizes, so a new font size takes it down. */
    fun onConfiguration(now: Configuration) {
        if (now.sizes() == sizes) return
        sizes = now.sizes()
        hide()
        liftCurtain()
    }

    fun show(line: String, until: String?, box: Box, silence: Boolean) {
        hush.set(silence)
        val view = cover
        if (view == null) {
            val fresh = CoverView(context, onCheckIn)
            fresh.say(line, until)
            windows.addView(fresh, params(box))
            cover = fresh
            return
        }
        view.say(line, until)
        val now = view.layoutParams as LayoutParams
        if (now.x != box.left || now.y != box.top || now.width != box.width || now.height != box.height) {
            windows.updateViewLayout(view, params(box))
        }
    }

    fun hide() {
        cover?.let(windows::removeViewImmediate)
        cover = null
        hush.set(false)
    }

    fun dropCurtain() {
        if (curtain != null) return
        val view = View(context).apply {
            setBackgroundColor(Look.gate.ground.toArgb())
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        windows.addView(view, params(null))
        curtain = view
    }

    fun liftCurtain() {
        curtain?.let(windows::removeViewImmediate)
        curtain = null
    }

    // Boxes are screen pixels, so left is left in every language.
    @SuppressLint("RtlHardcoded")
    private fun params(box: Box?) = LayoutParams(
        box?.width ?: LayoutParams.MATCH_PARENT,
        box?.height ?: LayoutParams.MATCH_PARENT,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // Never takes the focus, so Back and the keyboard keep working in the app below.
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.OPAQUE,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        x = box?.left ?: 0
        y = box?.top ?: 0
        title = "Minwise cover"
        windowAnimations = 0
        layoutInDisplayCutoutMode =
            if (Build.VERSION.SDK_INT >= 30) LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
    }
}

/** What is closed, when it opens again, a line to think about, and the way in. Plain views, so it is on screen in one frame. */
@SuppressLint("ViewConstructor")
private class CoverView(context: Context, onCheckIn: () -> Unit) : LinearLayout(context) {
    private val look = Look.gate
    private val font: Typeface = resources.getFont(R.font.bricolage)
    private val glow = Paint()
    private val line = text(Type.question, look.text)
    private val until = text(Type.label, look.text)
    private val thought = text(Type.body, look.muted).apply { text = Gatekeeper.lines.random() }
    private val button = text(Type.button, look.onFill).apply {
        setText(R.string.open_for_a_while)
        gravity = Gravity.CENTER
        minHeight = dp(Dim.main)
        minWidth = dp(Dim.button)
        setPadding(dp(Space.xl), 0, dp(Space.xl), 0)
        val shape = GradientDrawable().apply {
            setColor(look.fill.toArgb())
            cornerRadius = dp(Dim.main) / 2f
        }
        background = RippleDrawable(ColorStateList.valueOf(look.onFill.copy(alpha = Mw.OFF).toArgb()), shape, null)
        isClickable = true
        isFocusable = true
        accessibilityDelegate = asButton
        setOnClickListener { onCheckIn() }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        // Consumes every touch, so nothing below can be scrolled or tapped.
        isClickable = true
        isFocusable = false
        setBackgroundColor(look.ground.toArgb())
        setPadding(dp(Space.xl), dp(Space.xs), dp(Space.xl), dp(Space.xs))
        addView(line, wrap(Space.xs))
        addView(until, wrap(Space.sm))
        addView(thought, wrap(Space.xl))
        addView(button, wrap(Space.xl))
    }

    fun say(what: String, opens: String?) {
        val rest = listOfNotNull(opens, "Search, posts and messages still work.").joinToString(" ")
        if (line.text != what) line.text = what
        if (until.text != rest) until.text = rest
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(heightMeasureSpec)
        val fontScale = resources.configuration.fontScale
        thought.isGone = room < dp(Dim.coverThought) * fontScale
        line.isGone = room < dp(Dim.coverLine) * fontScale
        until.isGone = room < dp(Dim.coverUntil) * fontScale
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // The light of the Gate, from the top.
        val shader = RadialGradient(0f, 0f, 1f, look.glow.toArgb(), look.glow.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply { setScale(w.toFloat(), h * .58f); postTranslate(w / 2f, 0f) })
        glow.shader = shader
    }

    override fun onDraw(canvas: Canvas) = canvas.drawPaint(glow)

    private fun wrap(top: Dp) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun text(style: TextStyle, color: Color) = TextView(context).apply {
        textSize = style.fontSize.value
        typeface = font
        fontVariationSettings = "'wght' ${style.fontWeight?.weight}, 'opsz' ${style.fontSize.value}"
        setTextColor(color.toArgb())
        gravity = Gravity.CENTER
    }

    private fun dp(value: Dp) = (value.value * resources.displayMetrics.density).toInt()

    private companion object {
        val asButton = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        }
    }
}

private fun Configuration.sizes(): List<Any> = listOf(fontScale, densityDpi)
