package com.meowtask.app.data

import android.content.Context
import com.meowtask.app.notify.Reminders
import com.meowtask.app.widget.TaskListWidget
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** 書き込みは、画面からも通知からも、頼んだ順に 1 つずつ行う */
private val writes = Mutex()

/**
 * タスクを書き換える処理。画面の外（通知など）からも同じ結果になるように、ここを通す。
 * 書き換えたタスクの通知の予約も、ウィジェットの描き直しも、ここでそろえる
 */
class TaskActions(context: Context) {
    private val app = context.applicationContext
    private val dao = taskDatabase(app).dao()
    private val reminders = Reminders(app)

    /** ほかの書き込みと重ならないように読み書きする。終わったらウィジェットを描き直す */
    suspend fun <T> locked(block: suspend (TaskDao) -> T): T =
        writes.withLock { block(dao) }.also { TaskListWidget.updateAll(app) }

    suspend fun add(task: Task) = locked {
        put(task.copy(sortOrder = dao.nextSortOrder()))
    }

    /** 画面で直した分だけを、今の内容に重ねて保存する。消されていたら、作り直さない */
    suspend fun saveEdit(base: Task, mine: Task) = locked {
        val current = dao.find(mine.id) ?: return@locked
        put(mergeEdit(base, mine, current))
    }

    /** 完了か「やめた」にする。繰り返しのタスクは、次の回を nextId で作る。repeatAgain が false なら作らない（繰り返しもやめる） */
    suspend fun close(
        id: String,
        kind: CloseKind,
        nextId: String = UUID.randomUUID().toString(),
        repeatAgain: Boolean = true,
    ) = locked {
        val task = dao.find(id) ?: return@locked
        if (task.closedAt != null) return@locked
        val now = Instant.now()
        val closed = task.copy(closedAt = now, closeKind = kind, updatedAt = now)
        put(closed)
        if (repeatAgain && !hasOpenInstance(closed)) {
            closed.nextInstance(LocalDate.now(), nextId, dao.nextSortOrder(), now)?.let { put(it) }
        }
    }

    /** 閉じたタスクを未完了に戻す。同じ繰り返しの次の回があれば、戻すほうは繰り返さないタスクにする */
    suspend fun reopen(id: String) = locked {
        val task = dao.find(id) ?: return@locked
        var open = task.copy(closedAt = null, closeKind = null, updatedAt = Instant.now())
        if (open.repeat.isOn && hasOpenInstance(open)) {
            open = open.copy(repeatDays = 0, repeatMonthDay = 0, repeatTime = null, seriesId = null)
        }
        // 過ぎた通知は鳴らし直さない
        if (open.remindAt != null && open.remindAt!! <= LocalDateTime.now()) open = open.copy(remindAt = null)
        put(open.rolledForward(LocalDate.now()))
    }

    /** 直前の操作を取り消す。その操作で作った次の回があれば消す */
    suspend fun undo(before: Task, createdId: String?) = locked {
        if (createdId != null) remove(createdId)
        put(before)
    }

    /** ウィジェットで完了した直後に戻す。createdId は、そのとき作った繰り返しの次の回 */
    suspend fun unclose(id: String, createdId: String, updatedAt: Instant) = locked {
        val task = dao.find(id) ?: return@locked
        if (task.closedAt == null) return@locked
        remove(createdId)
        put(task.copy(closedAt = null, closeKind = null, updatedAt = updatedAt))
    }

    suspend fun delete(id: String) = locked { remove(id) }

    suspend fun deleteProject(id: String, withTasks: Boolean) = locked {
        val removed = if (withTasks) dao.allTasks().filter { it.projectId == id } else emptyList()
        dao.deleteProject(id, withTasks)
        removed.forEach { reminders.cancel(it.id) }
    }

    /** バックアップの読み込み。過ぎた一度だけの通知は、読み込んだとたんに鳴らないように外す */
    suspend fun replaceAll(tasks: List<Task>, projects: List<Project>?) {
        locked {
            val now = LocalDateTime.now()
            val old = dao.allTasks()
            dao.replaceAll(
                tasks.map {
                    if (it.closedAt == null && it.remindAt != null && it.remindAt <= now) it.copy(remindAt = null) else it
                },
                projects,
            )
            old.forEach { reminders.cancel(it.id) }
        }
        rescheduleAll()
    }

    /** やり残した繰り返しの日付を進める */
    suspend fun rollForward() = locked { roll() }

    /** 通知の予約を全部そろえ直す。アプリを開いたとき、再起動や時刻の変更のあとに呼ぶ */
    suspend fun rescheduleAll() = locked {
        roll()
        dao.openTasksNow().forEach { reminders.restore(it) }
        reminders.scheduleMorning(catchUp = true)
    }

    /** タスクの通知の予約の時刻が来た */
    suspend fun ring(id: String) = locked {
        reminders.delivered(id)
        val found = dao.find(id) ?: return@locked
        val today = LocalDate.now()
        var task = found.rolledForward(today)
        if (task.isRinging(LocalDateTime.now())) {
            reminders.notifyTask(task, dao.allProjects().firstOrNull { it.id == task.projectId }?.name, today)
            // 一度だけの通知は、鳴ったら消える
            if (!task.repeat.isOn) task = task.copy(remindAt = null)
        }
        if (task != found) dao.upsert(task)
        reminders.sync(task)
    }

    /** 朝のまとめ通知の時刻が来た */
    suspend fun ringMorning() = locked {
        reminders.deliveredMorning()
        roll()
        val settings = reminders.morningSettings()
        if (settings.enabled) {
            val today = LocalDate.now()
            reminders.notifyMorning(morningTasks(dao.openTasksNow(), settings.content, today), today)
        }
        reminders.scheduleMorning(catchUp = false)
    }

    private suspend fun roll() {
        val today = LocalDate.now()
        dao.openTasksNow().forEach { task ->
            val rolled = task.rolledForward(today)
            if (rolled != task) put(rolled)
        }
    }

    private suspend fun hasOpenInstance(task: Task) =
        task.seriesId != null && dao.openTasksNow().any { it.seriesId == task.seriesId && it.id != task.id }

    private suspend fun put(task: Task) {
        dao.upsert(task)
        reminders.sync(task)
    }

    private suspend fun remove(id: String) {
        dao.delete(id)
        reminders.cancel(id)
    }
}
