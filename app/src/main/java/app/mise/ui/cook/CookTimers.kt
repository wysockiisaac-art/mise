package app.mise.ui.cook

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
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.mise.MainActivity
import app.mise.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class RunningTimer(val id: Int, val recipe: String, val label: String, val total: Int) {
    var remaining by mutableStateOf(total)
        internal set
    var running by mutableStateOf(false)
        internal set
    val done: Boolean get() = remaining == 0

    /** [SystemClock.elapsedRealtime] when it finishes; only meaningful while [running]. */
    internal var endsAt = 0L
}

/**
 * Cook-mode timers. They belong to the app, not the cook screen, so they keep going when the
 * cook leaves cook mode, locks the phone or switches apps. Each running timer has an alarm
 * ([TimerAlarms]) that rings even if Android has stopped the app; while the app is open the
 * countdown here only keeps the screen up to date. Everything runs on the main thread.
 */
object CookTimers {
    val timers = mutableStateListOf<RunningTimer>()

    private val scope = MainScope()
    private var ticker: Job? = null

    // Ids are also notification and alarm ids, so they shouldn't repeat after the app restarts.
    private var nextId = ((System.currentTimeMillis() / 1000) % 1_000_000).toInt() * 10

    fun start(context: Context, recipe: String, label: String, seconds: Int) {
        val timer = RunningTimer(nextId++, recipe, label, seconds)
        timers += timer
        resume(context, timer)
    }

    fun resume(context: Context, timer: RunningTimer) {
        if (timer.running || timer.done) return
        timer.endsAt = SystemClock.elapsedRealtime() + timer.remaining * 1000L
        timer.running = true
        TimerAlarms.schedule(context, timer)
        ensureTicking(context.applicationContext)
    }

    fun pause(context: Context, timer: RunningTimer) {
        if (!timer.running) return
        timer.remaining = secondsLeft(timer)
        timer.running = false
        TimerAlarms.cancel(context, timer.id)
    }

    fun pauseAll(context: Context) = timers.toList().forEach { pause(context, it) }

    /** Cancels a running timer, or dismisses a finished one and silences its alarm. */
    fun remove(context: Context, timer: RunningTimer) {
        timers.remove(timer)
        TimerAlarms.cancel(context, timer.id)
    }

    internal fun removeById(id: Int) {
        timers.removeAll { it.id == id }
    }

    /** The alarm went off; the countdown may not have reached zero yet. */
    internal fun markDone(id: Int) {
        timers.find { it.id == id }?.let { finish(it) }
    }

    private fun finish(timer: RunningTimer) {
        timer.remaining = 0
        timer.running = false
    }

    private fun secondsLeft(timer: RunningTimer): Int =
        ((timer.endsAt - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)

    private fun ensureTicking(context: Context) {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (timers.any { it.running }) {
                delay(250)
                timers.filter { it.running }.forEach { t ->
                    t.remaining = secondsLeft(t)
                    if (t.remaining == 0) {
                        finish(t)
                        // Normally the alarm rings at the same moment; this covers an alarm Android delayed.
                        TimerAlarms.ring(context, t.id, t.recipe, t.label)
                    }
                }
            }
        }
    }
}

/** Alarms and notifications for [CookTimers]. */
object TimerAlarms {
    private const val RUNNING_CHANNEL = "timers_running"
    private const val DONE_CHANNEL = "timers_done"

    internal const val ACTION_FIRE = "app.mise.timer.FIRE"
    internal const val ACTION_CANCEL = "app.mise.timer.CANCEL"
    internal const val ACTION_STOP = "app.mise.timer.STOP"
    internal const val EXTRA_ID = "id"
    internal const val EXTRA_RECIPE = "recipe"
    internal const val EXTRA_LABEL = "label"

    // Each timer has two notifications: the countdown, then the alarm. Separate ids let the
    // alarm make a sound even though the countdown was silent.
    private fun countdownId(id: Int) = id * 2
    private fun alarmId(id: Int) = id * 2 + 1

    /** Android 13+ asks before an app can post notifications. */
    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun schedule(context: Context, timer: RunningTimer) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val fire = broadcast(context, ACTION_FIRE, timer.id, timer.recipe, timer.label)
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.endsAt, fire)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, timer.endsAt, fire)
        }
        showCountdown(context, timer)
    }

    /** Cancels the alarm and removes both notifications (which also silences a ringing alarm). */
    fun cancel(context: Context, id: Int) {
        context.getSystemService(AlarmManager::class.java)?.cancel(broadcast(context, ACTION_FIRE, id, "", ""))
        NotificationManagerCompat.from(context).apply {
            cancel(countdownId(id))
            cancel(alarmId(id))
        }
    }

    /** Rings for a finished timer. Ringing twice for one timer makes no second sound. */
    fun ring(context: Context, id: Int, recipe: String, label: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(broadcast(context, ACTION_FIRE, id, "", ""))
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(countdownId(id))
        if (!canNotify(context)) {
            beep(context)
            return
        }
        val notification = NotificationCompat.Builder(context, DONE_CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Time's up · $label")
            .setContentText(recipe)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openApp(context, id))
            .setDeleteIntent(broadcast(context, ACTION_STOP, id, recipe, label))
            .addAction(0, "Stop", broadcast(context, ACTION_STOP, id, recipe, label))
            .build()
        // Keeps sounding until the cook stops it, like a kitchen timer.
        notification.flags = notification.flags or Notification.FLAG_INSISTENT
        runCatching { manager.notify(alarmId(id), notification) }.onFailure { beep(context) }
    }

    private fun showCountdown(context: Context, timer: RunningTimer) {
        if (!canNotify(context)) return
        val endsAtWallClock = System.currentTimeMillis() + (timer.endsAt - SystemClock.elapsedRealtime())
        val notification = NotificationCompat.Builder(context, RUNNING_CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(timer.label)
            .setContentText(timer.recipe)
            .setWhen(endsAtWallClock)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openApp(context, timer.id))
            .addAction(0, "Cancel", broadcast(context, ACTION_CANCEL, timer.id, timer.recipe, timer.label))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(countdownId(timer.id), notification) }
    }

    private fun canNotify(context: Context): Boolean {
        if (needsPermission(context)) return false
        createChannels(context)
        val manager = NotificationManagerCompat.from(context)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(DONE_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(RUNNING_CHANNEL, "Running timers", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Countdown for cook-mode timers"
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(DONE_CHANNEL, "Timer alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Rings when a cook-mode timer finishes"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
                setBypassDnd(true)
            },
        )
    }

    /** Without notifications: one loud beep and a buzz, as cook mode did before. */
    private fun beep(context: Context) {
        runCatching {
            ToneGenerator(AudioManager.STREAM_ALARM, 100).startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 2_500)
        }
        runCatching {
            context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 250, 500, 250, 500), -1))
        }
    }

    private fun openApp(context: Context, id: Int): PendingIntent {
        // Same intent as the launcher, so it brings the open app forward instead of starting over.
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun broadcast(context: Context, action: String, id: Int, recipe: String, label: String): PendingIntent {
        val intent = Intent(context, TimerAlarmReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_RECIPE, recipe)
            .putExtra(EXTRA_LABEL, label)
        return PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** A timer's alarm went off, or the cook pressed Cancel or Stop on its notification. */
class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(TimerAlarms.EXTRA_ID, -1)
        if (id < 0) return
        when (intent.action) {
            TimerAlarms.ACTION_FIRE -> {
                CookTimers.markDone(id)
                TimerAlarms.ring(
                    context,
                    id,
                    intent.getStringExtra(TimerAlarms.EXTRA_RECIPE).orEmpty(),
                    intent.getStringExtra(TimerAlarms.EXTRA_LABEL).orEmpty(),
                )
            }
            TimerAlarms.ACTION_CANCEL, TimerAlarms.ACTION_STOP -> {
                CookTimers.removeById(id)
                TimerAlarms.cancel(context, id)
            }
        }
    }
}
