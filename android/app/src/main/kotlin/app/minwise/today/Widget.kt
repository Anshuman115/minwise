package app.minwise.today

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import app.minwise.R
import app.minwise.data.AppData
import app.minwise.data.Apps
import app.minwise.data.Store
import app.minwise.data.dayOf
import app.minwise.data.targets
import app.minwise.engine.Limits
import app.minwise.engine.MIN
import app.minwise.kit.Look
import app.minwise.kit.Mw
import app.minwise.kit.Space
import app.minwise.kit.Type
import app.minwise.kit.decodePhoto
import app.minwise.kit.minuteArc
import app.minwise.ui.MainActivity
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** The home screen widget: the minutes used today on the arc of the goal, or those left of a running pass. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widgets.draw(context, Store.now)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        Widgets.draw(context, Store.now)
    }
}

/** What the widget says now. The arc shows [used] of [goal]. */
private class Reading(val number: Int?, val label: String, val used: Int = 0, val goal: Int = Limits.MAX_PASS)

private fun AppData.reading(context: Context, now: Long): Reading {
    live.passes.filterValues { it > now }.maxByOrNull { it.value }?.let { (app, until) ->
        val left = ((until - now + MIN - 1) / MIN).toInt()
        return Reading(left, "min of ${Apps.name(context, app)}", left, Limits.MAX_PASS)
    }
    if (targets.isEmpty()) return Reading(null, "No apps chosen")
    val minutes = minutesOn(dayOf(now))
    return Reading(minutes, "of $goalMin min", minutes, goalMin)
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

    /** Draws every widget there is. True while what they show changes with the clock, also for one added later. */
    fun draw(context: Context, data: AppData): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
        val now = System.currentTimeMillis()
        val counting = data.live.passes.any { it.value > now }
        if (ids.isEmpty()) return counting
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
            views.setImageViewBitmap(R.id.widget_picture, picture(context, reading, wide, tall))
            // The icon under the picture was only for before the first drawing.
            views.setInt(R.id.widget_picture, "setBackgroundResource", 0)
            views.setContentDescription(R.id.widget_picture, said)
            views.setOnClickPendingIntent(android.R.id.background, open)
            manager.updateAppWidget(id, views)
        }
        return counting
    }

    private fun picture(context: Context, reading: Reading, wide: Int, tall: Int): Bitmap {
        val dp = min(context.resources.displayMetrics.density, 600f / maxOf(wide, tall))
        val bitmap = createBitmap((wide * dp).roundToInt(), (tall * dp).roundToInt())
        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        canvas.drawColor(Look.today.ground.toArgb())
        val photo = decodePhoto(context, R.drawable.peak_wide, software = true)
        // The mountains fill the box, from the middle of the photograph.
        val scale = maxOf(width / photo.width, height / photo.height)
        val from = (photo.width - width / scale) / 2
        canvas.drawBitmap(
            photo, Rect(from.toInt(), 0, (from + width / scale).toInt(), (height / scale).toInt()), RectF(0f, 0f, width, height),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        photo.recycle()

        // The arc is about half as high as wide, so a low widget has a narrower one.
        val margin = Space.x2.value * dp
        val across = minOf(width - margin, height * 1.5f)
        val top = (height - minOf(across * .62f, height - margin)) / 2
        canvas.save()
        canvas.translate((width - across) / 2, top)
        CanvasDrawScope().draw(Density(dp), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(across, across * .5f)) {
            minuteArc(reading.used, reading.goal)
        }
        canvas.restore()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = context.resources.getFont(R.font.bricolage)
            textAlign = Paint.Align.CENTER
            color = Look.today.text.toArgb()
        }
        val small = Type.small.fontSize.value * dp
        var baseline = height / 2 + small
        reading.number?.let { number ->
            paint.fontVariationSettings = "'wght' 300, 'opsz' 96"
            paint.textSize = across * .32f
            baseline = top + across * .47f
            canvas.drawText("$number", width / 2, baseline, paint)
            baseline += small * 1.5f
        }
        paint.fontVariationSettings = "'wght' 500, 'opsz' 14"
        paint.textSize = small
        val room = width - margin
        var label = reading.label
        if (paint.measureText(label) > room) label = label.take(paint.breakText(label, true, room - paint.measureText("…"), null)) + "…"
        canvas.drawText(label, width / 2, baseline, paint)

        // Round corners, also where the home screen does not cut them.
        val corners = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(0f, 0f, width, height, Path.Direction.CW)
            val corner = Mw.cardCorner.value * dp
            addRoundRect(0f, 0f, width, height, corner, corner, Path.Direction.CW)
        }
        canvas.drawPath(corners, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        return bitmap
    }
}
