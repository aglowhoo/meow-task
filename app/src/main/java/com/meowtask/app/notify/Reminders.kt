package com.meowtask.app.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import com.meowtask.app.MainActivity
import com.meowtask.app.R
import com.meowtask.app.data.MorningContent
import com.meowtask.app.data.Task
import com.meowtask.app.data.dueLabel
import com.meowtask.app.data.nextRing
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

const val ACTION_REMIND = "com.meowtask.app.REMIND"
const val ACTION_MORNING = "com.meowtask.app.MORNING"
const val ACTION_COMPLETE = "com.meowtask.app.COMPLETE"
const val ACTION_OPEN_TASK = "com.meowtask.app.OPEN_TASK"
const val EXTRA_TASK_ID = "taskId"

private const val CHANNEL_REMINDER = "reminder"
private const val CHANNEL_MORNING = "morning"
private const val TASK_NOTIFICATION = 1
private const val MORNING_NOTIFICATION = 2
private const val MORNING_KEY = "morning"

/** 予約が遅れて、その間にアプリを開いたときに、この時間内の分は鳴らし直す */
private const val CATCH_UP_HOURS = 1L

private const val KEY_MORNING_ON = "morning_on"
private const val KEY_MORNING_TIME = "morning_time"
private const val KEY_MORNING_CONTENT = "morning_content"

/** 朝のまとめ通知の設定 */
data class MorningSettings(
    val enabled: Boolean = true,
    val time: LocalTime = LocalTime.of(8, 0),
    val content: MorningContent = MorningContent.OVERDUE_AND_TODAY,
)

/** 通知の予約と、通知を出すこと */
class Reminders(context: Context) {
    private val app = context.applicationContext
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private val prefs = app.getSharedPreferences("meow_prefs", Context.MODE_PRIVATE)

    /** いま予約している日時。予約が鳴る前にアプリを開いたとき、消してしまわないように覚えておく */
    private val pending = app.getSharedPreferences("meow_alarms", Context.MODE_PRIVATE)

    fun canNotify() = notifications.areNotificationsEnabled()

    /** 「アラームとリマインダー」の許可。なくても鳴るが、遅れることがある */
    fun canScheduleExactly() = alarms.canScheduleExactAlarms()

    fun morningSettings() = MorningSettings(
        enabled = prefs.getBoolean(KEY_MORNING_ON, true),
        time = prefs.getString(KEY_MORNING_TIME, null)?.let(LocalTime::parse) ?: LocalTime.of(8, 0),
        content = MorningContent.entries.firstOrNull { it.name == prefs.getString(KEY_MORNING_CONTENT, null) }
            ?: MorningContent.OVERDUE_AND_TODAY,
    )

    fun saveMorningSettings(settings: MorningSettings) {
        prefs.edit {
            putBoolean(KEY_MORNING_ON, settings.enabled)
            putString(KEY_MORNING_TIME, settings.time.toString())
            putString(KEY_MORNING_CONTENT, settings.content.name)
        }
        scheduleMorning(catchUp = false)
    }

    /** タスクを書き換えたあとに呼ぶ */
    fun sync(task: Task) {
        if (task.closedAt != null) {
            cancel(task.id)
            return
        }
        val at = task.nextRing(LocalDateTime.now())
        if (at == null) cancelAlarm(task.id, taskIntent(task.id)) else schedule(task.id, at, taskIntent(task.id))
    }

    /** 予約し直す。鳴るはずの時刻を少し過ぎてまだ鳴っていなければ、すぐに鳴らす */
    fun restore(task: Task) {
        val missed = missed(task.id)
        if (missed != null && task.closedAt == null) schedule(task.id, missed, taskIntent(task.id)) else sync(task)
    }

    fun cancel(id: String) {
        cancelAlarm(id, taskIntent(id))
        notifications.cancel(id, TASK_NOTIFICATION)
    }

    fun delivered(id: String) = pending.edit { remove(id) }

    fun deliveredMorning() = delivered(MORNING_KEY)

    fun scheduleMorning(catchUp: Boolean) {
        val settings = morningSettings()
        val intent = broadcast(ACTION_MORNING, Uri.parse("meowtask://morning"), null)
        if (!settings.enabled) {
            cancelAlarm(MORNING_KEY, intent)
            notifications.cancel(MORNING_NOTIFICATION)
            return
        }
        val now = LocalDateTime.now()
        val today = now.toLocalDate().atTime(settings.time)
        val next = if (today > now) today else today.plusDays(1)
        schedule(MORNING_KEY, (if (catchUp) missed(MORNING_KEY) else null) ?: next, intent)
    }

    fun notifyTask(task: Task, projectName: String?, today: LocalDate) {
        val text = listOfNotNull(task.dueDate?.let { "期限 ${dueLabel(it, today)}" }, projectName).joinToString(" ・ ")
        val complete = broadcast(ACTION_COMPLETE, taskUri(task.id), task.id)
        notify(
            task.id, TASK_NOTIFICATION,
            builder(CHANNEL_REMINDER, "リマインド", NotificationManager.IMPORTANCE_HIGH)
                .setContentTitle(task.title)
                .setContentText(text.ifEmpty { null })
                .setContentIntent(openApp(task.id))
                .setCategory(Notification.CATEGORY_REMINDER)
                .addAction(Notification.Action.Builder(null, "完了", complete).build()),
        )
    }

    /** 載せるタスクがない日は、出さない */
    fun notifyMorning(tasks: List<Task>, today: LocalDate) {
        if (tasks.isEmpty()) {
            notifications.cancel(MORNING_NOTIFICATION)
            return
        }
        val lines = tasks.map { task ->
            val due = task.dueDate
            if (due != null && due < today) "${task.title}（期限 ${dueLabel(due, today)}）" else task.title
        }
        notify(
            null, MORNING_NOTIFICATION,
            builder(CHANNEL_MORNING, "朝のまとめ", NotificationManager.IMPORTANCE_DEFAULT)
                .setContentTitle("今日のタスク ${tasks.size}件")
                .setContentText(lines.first())
                .setStyle(Notification.BigTextStyle().bigText(lines.joinToString("\n")))
                .setContentIntent(openApp(null)),
        )
    }

    private fun builder(channel: String, name: String, importance: Int): Notification.Builder {
        notifications.createNotificationChannel(NotificationChannel(channel, name, importance))
        return Notification.Builder(app, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(app.getColor(R.color.icon_cat))
            .setAutoCancel(true)
    }

    private fun notify(tag: String?, id: Int, builder: Notification.Builder) {
        if (canNotify()) notifications.notify(tag, id, builder.build())
    }

    private fun schedule(key: String, at: LocalDateTime, intent: PendingIntent) {
        pending.edit { putString(key, at.toString()) }
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (canScheduleExactly()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        }
    }

    private fun missed(key: String): LocalDateTime? {
        val at = pending.getString(key, null)?.let(LocalDateTime::parse) ?: return null
        val now = LocalDateTime.now()
        return at.takeIf { it <= now && it > now.minusHours(CATCH_UP_HOURS) }
    }

    private fun cancelAlarm(key: String, intent: PendingIntent) {
        pending.edit { remove(key) }
        alarms.cancel(intent)
    }

    private fun taskUri(id: String) = Uri.parse("meowtask://task/$id")

    private fun taskIntent(id: String) = broadcast(ACTION_REMIND, taskUri(id), id)

    private fun broadcast(action: String, data: Uri, taskId: String?): PendingIntent = PendingIntent.getBroadcast(
        app, 0,
        Intent(app, ReminderReceiver::class.java).setAction(action).setData(data).putExtra(EXTRA_TASK_ID, taskId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(taskId: String?): PendingIntent {
        val intent = Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (taskId != null) intent.setAction(ACTION_OPEN_TASK).setData(taskUri(taskId)).putExtra(EXTRA_TASK_ID, taskId)
        return PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
