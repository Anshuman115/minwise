package app.minwise.guard

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.minwise.R
import app.minwise.data.Store
import app.minwise.data.settled
import app.minwise.data.span
import app.minwise.engine.Phase
import app.minwise.engine.Session
import app.minwise.engine.Stage
import app.minwise.engine.phaseAt
import app.minwise.ui.MainActivity

/**
 * Keeps the notification of a running session in step with it. Nothing polls: one alarm waits for the next change, and
 * the count on the notification is drawn by the system.
 */
object Sessions {
    private const val RUNNING = "session"
    private const val CHANGES = "session-changes"
    private const val ID_RUNNING = 1
    private const val ID_CHANGE = 2

    fun createChannels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(RUNNING, "Running session", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows the time left while you focus."
                    setShowBadge(false)
                },
                NotificationChannel(CHANGES, "Breaks and session end", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Tells you when a break starts, when it ends and when the session is done."
                },
            ),
        )
    }

    /** Called when the session in the store changes. */
    fun follow(context: Context, session: Session?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val notes = context.getSystemService(NotificationManager::class.java)
        val now = System.currentTimeMillis()
        val phase = session?.phaseAt(now)
        if (session == null || phase == null || phase.stage == Stage.DONE) {
            alarms.cancel(alarm(context))
            notes.cancel(ID_RUNNING)
            return
        }
        setAlarm(alarms, now + phase.leftMs, alarm(context))
        if (mayNotify(context)) notes.notify(ID_RUNNING, running(context, session, phase, now))
    }

    /** The alarm: a focus round or a break has just ended. */
    fun onChange(context: Context) {
        val now = System.currentTimeMillis()
        val session = Store.now.live.session ?: return
        // An alarm can fire a moment early. Looking half a second ahead lands on the right side of the change.
        val phase = session.phaseAt(now + 500)
        val (title, text) = when (phase.stage) {
            Stage.DONE -> "Session done" to "${span(session.rounds * session.focusMin)} of focus. Your apps are open again."
            Stage.BREAK -> "Break" to "${span(session.breakMin)}. Your apps are open until it ends."
            Stage.FOCUS -> "Focus" to "Round ${phase.round} of ${session.rounds}. ${span(session.focusMin)}."
        }
        if (mayNotify(context)) {
            context.getSystemService(NotificationManager::class.java)
                .notify(ID_CHANGE, base(context, CHANGES).setContentTitle(title).setContentText(text).setAutoCancel(true).build())
        }
        if (phase.stage == Stage.DONE) Store.update { it.settled(now + 500) } else follow(context, session)
    }

    private fun running(context: Context, session: Session, phase: Phase, now: Long): Notification {
        val focus = phase.stage == Stage.FOCUS
        return base(context, RUNNING)
            .setContentTitle(if (focus) "Focus" else "Break")
            .setContentText(if (session.rounds > 1) "Round ${phase.round} of ${session.rounds}" else "Your session is running")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(now + phase.leftMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .build()
    }

    private fun base(context: Context, channel: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_note)
        .setColor(context.getColor(R.color.tape))
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN_FOCUS),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )

    private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, SessionReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun setAlarm(alarms: AlarmManager, at: Long, intent: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    fun mayNotify(context: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // After a restart the app's start has set the alarm again already.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) Sessions.onChange(context)
    }
}
