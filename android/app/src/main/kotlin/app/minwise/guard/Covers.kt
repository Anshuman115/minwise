package app.minwise.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isGone
import app.minwise.R
import app.minwise.data.Gatekeeper

/** The windows Minwise lays over other apps: one cover for a feed, one curtain for a closed app until the Gate is up. */
class Covers(private val context: Context, private val onCheckIn: () -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var cover: CoverView? = null
    private var curtain: View? = null
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setOnAudioFocusChangeListener({ change -> if (change < 0) hushAgain() }, main)
        .build()
    private val askFocus = Runnable { audio.requestAudioFocus(focus) }
    private var hushed = false
    private var retries = 0
    private var look = context.resources.configuration.look()

    /** What is up has read its colours and sizes, so a new theme or font size takes it down. */
    fun onConfiguration(now: Configuration) {
        if (now.look() == look) return
        look = now.look()
        hide()
        liftCurtain()
    }

    fun show(line: String, until: String?, box: Box, silence: Boolean) {
        hush(silence)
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
        hush(false)
    }

    /** Taking the audio focus pauses a player that goes on under its cover. Giving it back lets it play again. */
    private fun hush(on: Boolean) {
        if (on == hushed) return
        hushed = on
        main.removeCallbacks(askFocus)
        retries = 0
        if (on) askFocus.run() else audio.abandonAudioFocusRequest(focus)
    }

    /** A player that is still starting takes the focus back. A few more tries outlast it, without a fight that never ends. */
    private fun hushAgain() {
        if (!hushed || retries == HUSH_TRIES) return
        retries++
        main.postDelayed(askFocus, HUSH_AGAIN_MS)
    }

    fun dropCurtain() {
        if (curtain != null) return
        val view = View(context).apply {
            setBackgroundColor(context.getColor(R.color.ground))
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
    private val font: Typeface = resources.getFont(R.font.archivo)
    private val line = text(26f, 825, 79, R.color.text)
    private val until = text(14f, 550, 100, R.color.muted)
    private val thought = text(16f, 500, 100, R.color.text).apply { text = Gatekeeper.lines.random() }
    private val steel = ImageView(context).apply {
        setImageResource(R.drawable.ic_cover_case)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val engraving = Paint().apply { color = context.getColor(R.color.line); strokeWidth = dp(1).toFloat() }
    private var hasUntil = false
    private val button = text(15f, 620, 100, R.color.on_tape).apply {
        setText(R.string.open_for_a_while)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        minWidth = dp(136)
        setPadding(dp(20), 0, dp(20), 0)
        background = GradientDrawable().apply {
            setColor(context.getColor(R.color.tape))
            cornerRadius = dp(6).toFloat()
        }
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
        setBackgroundColor(context.getColor(R.color.surface))
        setPadding(dp(16), dp(4), dp(16), dp(4))
        addView(steel, LayoutParams(dp(96), dp(80)))
        addView(line, wrap(4))
        addView(until, wrap(4))
        addView(thought, wrap(16))
        addView(button, wrap(12))
    }

    fun say(what: String, opens: String?) {
        if (line.text != what) line.text = what
        if (until.text != opens.orEmpty()) until.text = opens
        val next = opens != null
        if (hasUntil != next) {
            hasUntil = next
            requestLayout()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(heightMeasureSpec)
        val fontScale = resources.configuration.fontScale
        steel.isGone = room < dp(250) * fontScale
        thought.isGone = room < dp(350) * fontScale
        line.isGone = room < dp(122) * fontScale
        until.isGone = !hasUntil || room < dp(172) * fontScale
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!steel.isGone) {
            val y = (steel.top - dp(12)).coerceAtLeast(dp(4)).toFloat()
            var i = 0
            for (x in paddingLeft until width - paddingRight step dp(8)) {
                canvas.drawLine(x.toFloat(), y, x.toFloat(), y + dp(if (i++ % 5 == 0) 9 else 4), engraving)
            }
        }
    }

    private fun wrap(top: Int) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun text(size: Float, weight: Int, width: Int, color: Int) = TextView(context).apply {
        textSize = size
        typeface = font
        fontVariationSettings = "'wght' $weight, 'wdth' $width"
        setTextColor(context.getColor(color))
        gravity = Gravity.CENTER
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        val asButton = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        }
    }
}

private fun Configuration.look(): List<Any> = listOf(uiMode and Configuration.UI_MODE_NIGHT_MASK, fontScale, densityDpi)

private const val HUSH_TRIES = 3
private const val HUSH_AGAIN_MS = 500L
