package app.minwise.guard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isGone
import app.minwise.R
import app.minwise.data.Gatekeeper
import app.minwise.kit.Light
import app.minwise.kit.SkyPainter
import app.minwise.kit.shown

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
    private val sans: Typeface = resources.getFont(R.font.hanken)
    private val sky = SkyPainter()
    private val night = Light().shown()
    private val line = text(30f, 300, R.color.text).apply { typeface = resources.getFont(R.font.serif) }
    private val until = text(14f, 400, R.color.muted)
    private val thought = text(16f, 400, R.color.text).apply { text = Gatekeeper.lines.random() }

    /** Where the horizon shows: the top of the column, while there is room for it. */
    private val gap = View(context)
    private val button = text(15f, 600, R.color.on_fill).apply {
        setText(R.string.open_for_a_while)
        gravity = Gravity.CENTER
        minHeight = dp(54)
        minWidth = dp(160)
        setPadding(dp(24), 0, dp(24), 0)
        background = GradientDrawable().apply {
            setColor(context.getColor(R.color.fill))
            cornerRadius = dp(18).toFloat()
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
        setWillNotDraw(false)
        setPadding(dp(24), dp(4), dp(24), dp(4))
        addView(gap, LayoutParams(dp(1), dp(64)))
        addView(line, wrap(4))
        addView(until, wrap(8))
        addView(thought, wrap(16))
        addView(button, wrap(12))
    }

    fun say(what: String, opens: String?) {
        val rest = listOfNotNull(opens, "Search, posts and messages still work.").joinToString(" ")
        if (line.text != what) line.text = what
        if (until.text != rest) until.text = rest
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(heightMeasureSpec)
        val fontScale = resources.configuration.fontScale
        gap.isGone = room < dp(250) * fontScale
        thought.isGone = room < dp(350) * fontScale
        line.isGone = room < dp(122) * fontScale
        until.isGone = room < dp(172) * fontScale
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    // A closed sky: stars over the land and no light. Without room for a horizon it is all sky.
    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        val horizon = if (gap.isGone) height + 200 * density else gap.bottom - 20 * density
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        sky.draw(canvas, width.toFloat(), height.toFloat(), horizon, density, dark, night, radiusDp = 900f)
    }

    private fun wrap(top: Int) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun text(size: Float, weight: Int, color: Int) = TextView(context).apply {
        textSize = size
        typeface = sans
        fontVariationSettings = "'wght' $weight"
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
