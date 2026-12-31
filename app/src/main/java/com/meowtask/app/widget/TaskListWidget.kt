package com.meowtask.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.meowtask.app.R
import com.meowtask.app.data.Project
import com.meowtask.app.data.Status
import com.meowtask.app.data.Task
import com.meowtask.app.data.TaskActions
import com.meowtask.app.data.Temperature
import com.meowtask.app.data.dueLabel
import com.meowtask.app.data.inProject
import com.meowtask.app.data.repeat
import com.meowtask.app.data.rolledForward
import com.meowtask.app.data.taskDatabase
import com.meowtask.app.data.widgetTasks
import com.meowtask.app.ui.DarkMeow
import com.meowtask.app.ui.LightMeow
import com.meowtask.app.ui.MeowColors
import com.meowtask.app.ui.Palette
import com.meowtask.app.ui.ThemeMode
import com.meowtask.app.ui.savedPalette
import com.meowtask.app.ui.savedTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

private const val ACTION_REFRESH = "com.meowtask.app.WIDGET_REFRESH"

/** これより幅が狭いときは、件数と追加ボタンの文字を省く */
private const val COMPACT_WIDTH_DP = 200

/** 一度に送れる大きさに限りがあるので、行はここまで */
private const val MAX_ROWS = 200

/** ウィジェットの処理を、画面や受け取りが終わっても続けるための場所 */
internal val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * タスクの一覧のウィジェット（仕様書 7.1）。タスクが変わるたびに [TaskActions] から [updateAll] で描き直す。
 * 日付が変わったときは、次の 0 時の予約で描き直す
 */
class TaskListWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) {
            super.onReceive(context, intent)
            return
        }
        // やり残した繰り返しの日付を進める。描き直しは、そのあとに続けて行われる
        finishLater { TaskActions(context).rollForward() }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        finishLater { updateAll(context) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        finishLater { updateAll(context) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val store = WidgetStore(context)
        ids.forEach(store::remove)
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(refreshIntent(context))
    }

    private fun finishLater(block: suspend () -> Unit) {
        val result = goAsync()
        widgetScope.launch {
            try {
                block()
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        /** 古い内容の描き直しが後から届かないように、1 つずつ行う */
        private val drawing = Mutex()

        /** 置いてあるウィジェットを、今のタスクで描き直す。失敗しても、呼んだ側の処理は止めない */
        suspend fun updateAll(context: Context) {
            val app = context.applicationContext
            runCatching {
                drawing.withLock {
                    withContext(Dispatchers.IO) {
                        val manager = AppWidgetManager.getInstance(app)
                        val ids = manager.getAppWidgetIds(ComponentName(app, TaskListWidget::class.java))
                        if (ids.isEmpty()) return@withContext
                        val content = load(app)
                        ids.forEach { manager.updateAppWidget(it, render(app, manager, it, content)) }
                        scheduleMidnight(app)
                    }
                }
            }.onFailure { android.util.Log.w("MeowWidget", "update failed", it) }
        }

        /** 描くもの。done は、完了した直後で打ち消し線で残すタスクの id */
        private class Content(val tasks: List<Task>, val done: Set<String>, val projects: List<Project>)

        private suspend fun load(context: Context): Content {
            val dao = taskDatabase(context).dao()
            val today = LocalDate.now()
            val open = dao.openTasksNow().map { it.rolledForward(today) }
            val closed = WidgetStore(context).recent().keys.mapNotNull { dao.find(it) }.filter { it.closedAt != null }
            return Content(open + closed, closed.map { it.id }.toSet(), dao.allProjects())
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int, content: Content): RemoteViews {
            val today = LocalDate.now()
            val paint = WidgetPaint(context.savedTheme(), context.savedPalette())
            // 消したプロジェクトは「すべて」と同じ
            val project = WidgetStore(context).project(widgetId)?.let { id -> content.projects.firstOrNull { it.id == id } }
            val tasks = widgetTasks(content.tasks.inProject(project?.id), today)
            val width = manager.getAppWidgetOptions(widgetId).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val compact = width in 1..<COMPACT_WIDTH_DP

            val views = RemoteViews(context.packageName, R.layout.widget_task_list)
            paint.apply(views, android.R.id.background, "setBackgroundTintList", Slot.BACKGROUND)
            paint.apply(views, R.id.project, "setTextColor", Slot.TEXT)
            paint.apply(views, R.id.count, "setTextColor", Slot.TEXT_SUB)
            paint.apply(views, R.id.empty, "setTextColor", Slot.TEXT_SUB)
            paint.apply(views, R.id.add, "setBackgroundTintList", Slot.ACCENT)
            paint.apply(views, R.id.add_icon, "setImageTintList", Slot.ON_ACCENT)
            paint.apply(views, R.id.add_text, "setTextColor", Slot.ON_ACCENT)

            views.setTextViewText(R.id.project, "${project?.name ?: "すべて"} ▾")
            views.setTextViewText(R.id.count, "${tasks.count { it.id !in content.done }}件")
            views.setViewVisibility(R.id.count, if (compact) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.add_text, if (compact) View.GONE else View.VISIBLE)

            val projectNames = if (project == null) content.projects.associate { it.id to it.name } else emptyMap()
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            tasks.take(MAX_ROWS).forEach { task ->
                val row = row(context, widgetId, task, task.id in content.done, projectNames[task.projectId], today, paint, compact)
                items.addItem(stableId(task.id), row)
            }
            views.setRemoteAdapter(R.id.list, items.build())
            views.setEmptyView(R.id.list, R.id.empty)

            // 行と ○ は、fill-in で何をするかを足す
            views.setPendingIntentTemplate(
                R.id.list,
                PendingIntent.getActivity(
                    context, widgetId, Intent(context, WidgetActionActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ),
            )
            // メニューは押した場所の下に出す。ホーム画面が場所を足せるように、書き換えられる指定にする
            val menu = open(context, WidgetMenuActivity::class.java, widgetId, PendingIntent.FLAG_MUTABLE)
            views.setOnClickPendingIntent(R.id.project, menu)
            views.setOnClickPendingIntent(R.id.add, open(context, AddActivity::class.java, widgetId, PendingIntent.FLAG_IMMUTABLE))
            return views
        }

        private fun row(
            context: Context,
            widgetId: Int,
            task: Task,
            done: Boolean,
            projectName: String?,
            today: LocalDate,
            paint: WidgetPaint,
            compact: Boolean,
        ): RemoteViews {
            val item = RemoteViews(context.packageName, R.layout.widget_item_task)
            paint.apply(item, R.id.card, "setBackgroundTintList", Slot.CARD)
            val tint = Slot.of(task.temperature)
            if (tint == null) {
                item.setViewVisibility(R.id.tint, View.GONE)
            } else {
                item.setViewVisibility(R.id.tint, View.VISIBLE)
                paint.apply(item, R.id.tint, "setBackgroundTintList", tint) { it.tint }
            }

            paint.apply(item, R.id.circle, "setImageTintList", Slot.ACCENT)
            item.setImageViewResource(R.id.circle, if (done) R.drawable.widget_ic_circle_filled else R.drawable.widget_ic_circle)
            item.setViewVisibility(R.id.circle_check, if (done) View.VISIBLE else View.GONE)
            paint.apply(item, R.id.circle_check, "setImageTintList", Slot.ON_ACCENT)
            if (done) item.setContentDescription(R.id.check, "未完了に戻す")

            val mark = when (task.status) {
                Status.NOT_STARTED -> null
                Status.IN_PROGRESS -> "🚧"
                Status.ON_HOLD -> "⏸️"
            }
            item.setViewVisibility(R.id.status, if (mark == null) View.GONE else View.VISIBLE)
            item.setTextViewText(R.id.status, mark.orEmpty())

            val title = SpannableString(task.title)
            if (done) title.setSpan(StrikethroughSpan(), 0, title.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
            item.setTextViewText(R.id.title, title)
            item.setInt(R.id.title, "setPaintFlags", Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            paint.apply(item, R.id.title, "setTextColor", if (done || task.status.waiting) Slot.TEXT_SUB else Slot.TEXT)

            item.setViewVisibility(R.id.project_name, if (projectName == null) View.GONE else View.VISIBLE)
            item.setTextViewText(R.id.project_name, projectName.orEmpty())
            paint.apply(item, R.id.project_name, "setTextColor", Slot.TEXT_SUB)

            // ウィジェットは、通知と繰り返しを印だけで出す。
            // 小さいと期限が下の段で切れないように、印は題名の行に出す
            fun mark(normal: Int, inline: Int, shown: Boolean): Int {
                val used = if (compact) inline else normal
                item.setViewVisibility(normal, View.GONE)
                item.setViewVisibility(inline, View.GONE)
                if (shown) item.setViewVisibility(used, View.VISIBLE)
                return used
            }
            val repeatView = mark(R.id.repeat, R.id.repeat_inline, task.repeat.isOn)
            paint.apply(item, repeatView, "setImageTintList", Slot.TEXT_SUB)
            val bell = task.remindAt != null || task.repeatTime != null
            val bellView = mark(R.id.bell, R.id.bell_inline, bell)
            paint.apply(item, bellView, "setImageTintList", Slot.TEXT_SUB)

            val bars = when (task.temperature) {
                Temperature.HIGH -> R.drawable.widget_priority_high
                Temperature.MID -> R.drawable.widget_priority_mid
                Temperature.LOW -> R.drawable.widget_priority_low
                Temperature.SOMEDAY -> null
            }
            val priorityView = mark(R.id.priority, R.id.priority_inline, bars != null)
            if (bars != null && tint != null) {
                item.setImageViewResource(priorityView, bars)
                paint.apply(item, priorityView, "setImageTintList", tint)
                item.setContentDescription(priorityView, task.temperature.label)
            }

            val due = task.dueDate
            // 小さいと右に置く場所がないので、期限は題名の下に出す
            val dueView = if (compact) R.id.due_below else R.id.due
            item.setViewVisibility(R.id.due, View.GONE)
            item.setViewVisibility(R.id.due_below, View.GONE)
            if (due != null) {
                item.setViewVisibility(dueView, View.VISIBLE)
                item.setTextViewText(dueView, dueLabel(due, today))
                paint.apply(item, dueView, "setTextColor", if (due < today) Slot.WARNING else Slot.TEXT_SUB)
            }

            fun fill(action: String) = Intent()
                .setData(Uri.parse("meowtask://widget/$widgetId/$action/${task.id}"))
                .putExtra(EXTRA_WIDGET_ACTION, action)
                .putExtra(EXTRA_WIDGET_TASK, task.id)
            item.setOnClickFillInIntent(R.id.item, fill(WIDGET_OPEN))
            item.setOnClickFillInIntent(R.id.check, fill(WIDGET_TOGGLE))
            return item
        }

        private fun stableId(id: String): Long = id.fold(1125899906842597L) { hash, ch -> 31 * hash + ch.code }

        /** ウィジェットごとの画面を開く。data を分けて、ウィジェットどうしで取り違えないようにする */
        private fun open(context: Context, activity: Class<*>, widgetId: Int, flag: Int): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, activity)
                .setData(Uri.parse("meowtask://widget/$widgetId"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
            PendingIntent.FLAG_UPDATE_CURRENT or flag,
        )

        private fun refreshIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, TaskListWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** 次の 0 時に描き直す。寝ている端末は起こさず、次に使うときに届く */
        private fun scheduleMidnight(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1000
            if (alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC, at, refreshIntent(context))
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC, at, refreshIntent(context))
            }
        }
    }
}

/** ウィジェットで色を塗る場所。固定の配色での色と、「壁紙に合わせる」ときの色リソース */
private enum class Slot(val pick: (MeowColors) -> Color, val dynLight: Int = 0, val dynDark: Int = 0, val dynAuto: Int = 0) {
    BACKGROUND({ it.background }, R.color.dyn_light_background, R.color.dyn_dark_background, R.color.widget_dyn_background),
    CARD({ it.card }, R.color.dyn_light_card, R.color.dyn_dark_card, R.color.widget_dyn_card),
    TEXT({ it.text }, R.color.dyn_light_text, R.color.dyn_dark_text, R.color.widget_dyn_text),
    TEXT_SUB({ it.textSub }, R.color.dyn_light_text_sub, R.color.dyn_dark_text_sub, R.color.widget_dyn_text_sub),
    ACCENT({ it.accent }, R.color.dyn_light_accent, R.color.dyn_dark_accent, R.color.widget_dyn_accent),
    ON_ACCENT({ it.onAccent }, R.color.dyn_light_on_accent, R.color.dyn_dark_on_accent, R.color.widget_dyn_on_accent),

    // ここから下は、配色を変えても同じ色
    WARNING({ it.warning }),
    LOW({ it.low }),
    MID({ it.mid }),
    HIGH({ it.high });

    val fixed get() = dynAuto == 0

    companion object {
        fun of(temperature: Temperature): Slot? = when (temperature) {
            Temperature.HIGH -> HIGH
            Temperature.MID -> MID
            Temperature.LOW -> LOW
            Temperature.SOMEDAY -> null
        }
    }
}

/**
 * ウィジェットの色。アプリのテーマ設定が「端末に合わせる」ならライトとダークの両方を渡して、
 * ホーム画面の側で切り替えてもらう。ライト / ダーク固定ならどちらにも同じ色を渡す。
 * 配色が「壁紙に合わせる」なら、色の値ではなく色リソースを渡す
 */
private class WidgetPaint(private val theme: ThemeMode, private val palette: Palette) {
    private val light = if (theme == ThemeMode.DARK) DarkMeow else LightMeow
    private val dark = if (theme == ThemeMode.LIGHT) LightMeow else DarkMeow

    /** alpha は、色を薄く重ねるときの濃さ */
    fun apply(views: RemoteViews, id: Int, method: String, slot: Slot, alpha: ((MeowColors) -> Float)? = null) {
        if (palette == Palette.WALLPAPER && !slot.fixed) {
            val res = when (theme) {
                ThemeMode.LIGHT -> slot.dynLight
                ThemeMode.DARK -> slot.dynDark
                ThemeMode.SYSTEM -> slot.dynAuto
            }
            views.setColorStateList(id, method, res)
        } else {
            fun of(colors: MeowColors): ColorStateList {
                val color = slot.pick(colors)
                return ColorStateList.valueOf((if (alpha == null) color else color.copy(alpha = alpha(colors))).toArgb())
            }
            views.setColorStateList(id, method, of(light), of(dark))
        }
    }
}
