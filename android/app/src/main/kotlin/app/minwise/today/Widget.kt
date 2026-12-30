package app.minwise.today

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import app.minwise.R
import app.minwise.data.AppData
import app.minwise.data.Apps
import app.minwise.data.Store
import app.minwise.data.dayOf
import app.minwise.data.targets
import app.minwise.engine.MIN
import app.minwise.kit.Light
import app.minwise.kit.SkyPainter
import app.minwise.kit.goalLight
import app.minwise.kit.passLight
import app.minwise.kit.shown
import app.minwise.ui.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.min
import kotlin.math.roundToInt

/** The home screen widget: the minutes left today over the horizon, or those of a running pass. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.draw(context, Store.now)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        Widgets.draw(context, Store.now)
    }
}

/** What the widget says now. */
private class Reading(val number: Int?, val label: String, val light: Light)

private fun AppData.reading(context: Context, now: Long): Reading {
    live.passes.filterValues { it > now }.maxByOrNull { it.value }?.let { (app, until) ->
        val left = ((until - now + MIN - 1) / MIN).toInt()
        return Reading(left, "min of ${Apps.name(context, app)}", passLight(left.toFloat()))
    }
    if (targets.isEmpty()) return Reading(null, "No apps chosen", Light())
    val minutes = minutesOn(dayOf(now))
    val over = minutes > goalMin
    return Reading(if (over) minutes - goalMin else goalMin - minutes, if (over) "min over" else "min left", goalLight(minutes, goalMin))
}

object Widgets {
    /**
     * Redraws after what a widget shows changed, at most once a minute. It rides on the writes that happen anyway, and
     * only a running pass keeps it counting by itself.
     */
    suspend fun follow(context: Context) {
        var drawn = -MIN
        Store.data.collectLatest {
            do {
                delay(drawn + MIN - SystemClock.elapsedRealtime())
                drawn = SystemClock.elapsedRealtime()
            } while (draw(context, Store.now))
        }
    }

    /** Draws every widget there is. True while what they show changes with the clock. */
    fun draw(context: Context, data: AppData): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
        if (ids.isEmpty()) return false
        val now = System.currentTimeMillis()
        val reading = data.reading(context, now)
        val open = PendingIntent.getActivity(
            context, 0, MainActivity.atToday(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val said = listOfNotNull(reading.number?.toString(), reading.label).joinToString(" ")
        for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            val wide = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 160
            val tall = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 160
            val views = RemoteViews(context.packageName, R.layout.widget)
            // The layout of the system's theme has one of the two, so a change of theme needs no new drawing.
            views.setImageViewBitmap(R.id.widget_day, picture(context, reading, wide, tall, night = false))
            views.setImageViewBitmap(R.id.widget_night, picture(context, reading, wide, tall, night = true))
            // The icon under the picture was only for before the first drawing.
            views.setInt(R.id.widget_day, "setBackgroundResource", 0)
            views.setInt(R.id.widget_night, "setBackgroundResource", 0)
            views.setContentDescription(R.id.widget_day, said)
            views.setContentDescription(R.id.widget_night, said)
            views.setOnClickPendingIntent(android.R.id.background, open)
            manager.updateAppWidget(id, views)
        }
        return data.live.passes.any { it.value > now }
    }

    private fun picture(context: Context, reading: Reading, wide: Int, tall: Int, night: Boolean): Bitmap {
        val dp = min(context.resources.displayMetrics.density, 600f / maxOf(wide, tall))
        val bitmap = createBitmap((wide * dp).roundToInt(), (tall * dp).roundToInt())
        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        SkyPainter().draw(
            canvas, width, height, height * .73f, dp, night, reading.light.shown(),
            radiusDp = 260f, padDp = 20f, sunDp = 3.5f, stars = 10,
        )
        val themed = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or mode
            },
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = context.resources.getFont(R.font.hanken)
            textAlign = Paint.Align.CENTER
            color = themed.getColor(R.color.text)
        }
        val left = 18 * dp
        var baseline = 36 * dp
        reading.number?.let { number ->
            paint.fontVariationSettings = "'wght' 250"
            paint.textSize = 56 * dp
            // Each digit in a box of its own width, as everywhere else.
            val box = paint.textSize * .565f
            baseline = 66 * dp
            number.toString().forEachIndexed { i, digit -> canvas.drawText("$digit", left + box * (i + .5f), baseline, paint) }
            baseline += 22 * dp
        }
        paint.fontVariationSettings = "'wght' 400"
        paint.textSize = 14 * dp
        paint.textAlign = Paint.Align.LEFT
        val room = width - 2 * left
        var label = reading.label
        if (paint.measureText(label) > room) label = label.take(paint.breakText(label, true, room - paint.measureText("…"), null)) + "…"
        canvas.drawText(label, left, baseline, paint)

        // Round corners, also where the home screen does not cut them.
        val corners = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, width, height, Path.Direction.CW)
            addRoundRect(0f, 0f, width, height, 28 * dp, 28 * dp, Path.Direction.CW)
        }
        canvas.drawPath(corners, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        return bitmap
    }
}
