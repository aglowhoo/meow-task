package com.meowtask.app.ui

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meowtask.app.data.BACKUP_MAX_BYTES
import com.meowtask.app.data.Backup
import com.meowtask.app.data.BackupException
import com.meowtask.app.data.CloseKind
import com.meowtask.app.data.Project
import com.meowtask.app.data.Shared
import com.meowtask.app.data.Task
import com.meowtask.app.data.TaskActions
import com.meowtask.app.data.Temperature
import com.meowtask.app.data.ViewMode
import com.meowtask.app.data.cleanProjectName
import com.meowtask.app.data.sameName
import com.meowtask.app.data.cleanTemperatureName
import com.meowtask.app.data.decodeBackup
import com.meowtask.app.data.encodeBackup
import com.meowtask.app.data.settledForImport
import com.meowtask.app.data.splitShared
import com.meowtask.app.data.taskDatabase
import com.meowtask.app.notify.MorningSettings
import com.meowtask.app.notify.Reminders
import com.meowtask.app.widget.TaskListWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private const val KEY_VIEW_MODE = "view_mode"
private const val KEY_COLLAPSED = "collapsed_groups"
private const val KEY_HIDE_CANCELLED = "hide_cancelled"
private const val KEY_PROJECT = "project"
private const val KEY_START_LAST = "start_with_last_project"
private const val KEY_REMINDER_TEXT = "reminder_as_text"

/** 取り消せる操作の直前の状態と、そのときに出す言葉。createdId はその操作で作った繰り返しの次の回 */
data class Undo(
    val before: Task,
    val message: String,
    val createdId: String? = null,
    /** ドラッグで移したあとの内容。あるときは、移した項目だけを戻す */
    val moved: Task? = null,
)

/** 読み込む前の確認。ファイルは読んで確かめてある */
data class PendingImport(val fileName: String, val backup: Backup, val currentCount: Int)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = taskDatabase(app).dao()
    private val prefs = app.getSharedPreferences("meow_prefs", Context.MODE_PRIVATE)
    private val actions = TaskActions(app)
    private val reminders = Reminders(app)

    /** 未完了のタスク。読み込むまでは null */
    val tasks = dao.openTasks().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 完了・中止したタスク。読み込むまでは null */
    val closedTasks = dao.closedTasks().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** プロジェクト。読み込むまでは null */
    val projects = dao.projects().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** アプリを開いたときに、前回選んだプロジェクトにするか。しないときは「すべて」 */
    var startWithLastProject by mutableStateOf(prefs.getBoolean(KEY_START_LAST, false))
        private set

    /** 選んでいるプロジェクト。null は「すべて」 */
    var projectId by mutableStateOf(if (startWithLastProject) prefs.getString(KEY_PROJECT, null) else null)
        private set

    var mode by mutableStateOf(
        ViewMode.entries.firstOrNull { it.name == prefs.getString(KEY_VIEW_MODE, null) } ?: ViewMode.PRIORITY,
    )
        private set
    var collapsed by mutableStateOf(prefs.getStringSet(KEY_COLLAPSED, emptySet()).orEmpty().toSet())
        private set
    var showNotStarted by mutableStateOf(false)

    /** 検索中の文字。検索していないときは null */
    var query by mutableStateOf<String?>(null)

    /** 開始日や期限を数える基準の日。画面に戻るたびに直す */
    var today by mutableStateOf(LocalDate.now())
        private set

    var editingId by mutableStateOf<String?>(null)
    var undo by mutableStateOf<Undo?>(null)

    /** 完了画面と設定を開いているか */
    var showClosed by mutableStateOf(false)
    var showSettings by mutableStateOf(false)

    /** 完了画面の「やめた物を非表示」 */
    var hideCancelled by mutableStateOf(prefs.getBoolean(KEY_HIDE_CANCELLED, false))
        private set

    var theme by mutableStateOf(app.savedTheme())
        private set
    var palette by mutableStateOf(app.savedPalette())
        private set

    /** 設定で変えた温度感の名前。変えていないものは入れない */
    var temperatureNames by mutableStateOf(app.savedTemperatureNames())
        private set

    /** 一覧で、通知の時刻や繰り返しを文字で出すか。出さないときは印だけ */
    var reminderAsText by mutableStateOf(prefs.getBoolean(KEY_REMINDER_TEXT, false))
        private set

    /** 朝のまとめ通知の設定 */
    var morning by mutableStateOf(reminders.morningSettings())
        private set

    /** 画面の下に少しの間出す知らせ */
    var message by mutableStateOf<String?>(null)

    var pendingImport by mutableStateOf<PendingImport?>(null)

    /** ほかのアプリから共有されて、追加の欄で確かめているもの。やめたら null にする */
    var shared by mutableStateOf<Shared?>(null)

    private fun write(block: suspend TaskActions.() -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { actions.block() } }
    }

    /** 画面に戻ったら、今日の日付と、繰り返しの日付、通知の予約をそろえ直す */
    fun refreshToday() {
        today = LocalDate.now()
        write { rescheduleAll() }
    }

    fun changeReminderAsText(asText: Boolean) {
        reminderAsText = asText
        prefs.edit { putBoolean(KEY_REMINDER_TEXT, asText) }
    }

    fun changeMorning(new: MorningSettings) {
        morning = new
        write { locked { reminders.saveMorningSettings(new) } }
    }

    /** 通知を押したとき。ほかの画面を閉じて、そのタスクを開く。消したタスクなら何もしない */
    fun openTask(id: String) {
        viewModelScope.launch {
            if (actions.locked { it.find(id) } == null) return@launch
            query = null
            showClosed = false
            showSettings = false
            pendingImport = null
            shared = null
            editingId = id
        }
    }

    fun changeMode(new: ViewMode) {
        mode = new
        prefs.edit { putString(KEY_VIEW_MODE, new.name) }
    }

    fun toggleGroup(key: String) {
        collapsed = if (key in collapsed) collapsed - key else collapsed + key
        prefs.edit { putStringSet(KEY_COLLAPSED, collapsed) }
    }

    fun changeHideCancelled(hide: Boolean) {
        hideCancelled = hide
        prefs.edit { putBoolean(KEY_HIDE_CANCELLED, hide) }
    }

    /** 夜モードはシステムに預ける。起動画面の色も、このアプリの指定に合う */
    fun changeTheme(new: ThemeMode) {
        theme = new
        prefs.edit { putString(KEY_THEME, new.name) }
        getApplication<Application>().getSystemService(UiModeManager::class.java).setApplicationNightMode(new.night)
        redrawWidgets()
    }

    fun changePalette(new: Palette) {
        palette = new
        prefs.edit { putString(KEY_PALETTE, new.name) }
        redrawWidgets()
    }

    private fun redrawWidgets() {
        viewModelScope.launch { TaskListWidget.updateAll(getApplication()) }
    }

    fun nameOf(temperature: Temperature): String = temperatureNames[temperature] ?: temperature.label

    /** 空か元の名前と同じなら、変えていない扱いにする */
    fun changeTemperatureName(temperature: Temperature, name: String) {
        val clean = cleanTemperatureName(name)
        saveTemperatureNames(
            if (clean.isEmpty() || clean == temperature.label) temperatureNames - temperature
            else temperatureNames + (temperature to clean),
        )
    }

    private fun saveTemperatureNames(names: Map<Temperature, String>) {
        temperatureNames = names
        prefs.edit {
            Temperature.entries.forEach { t ->
                val name = names[t]
                if (name == null) remove(KEY_TEMPERATURE_NAME + t.name) else putString(KEY_TEMPERATURE_NAME + t.name, name)
            }
        }
    }

    // ---- プロジェクト ----

    fun selectProject(id: String?) {
        projectId = id
        prefs.edit { if (id == null) remove(KEY_PROJECT) else putString(KEY_PROJECT, id) }
    }

    fun changeStartWithLast(last: Boolean) {
        startWithLastProject = last
        prefs.edit { putBoolean(KEY_START_LAST, last) }
    }

    /** 追加したら、そのプロジェクトを選ぶ */
    fun addProject(name: String) {
        val clean = cleanProjectName(name)
        if (clean.isEmpty()) return
        val id = UUID.randomUUID().toString()
        write { locked { it.upsertProject(Project(id, clean, it.nextProjectOrder())) } }
        selectProject(id)
    }

    fun renameProject(project: Project, name: String) {
        val clean = cleanProjectName(name)
        if (clean.isNotEmpty()) write { locked { it.upsertProject(project.copy(name = clean)) } }
    }

    fun deleteProject(id: String, withTasks: Boolean) {
        if (projectId == id) selectProject(null)
        // 消したプロジェクトやタスクが「元に戻す」で書き戻されないようにする
        if (undo?.before?.projectId == id) undo = null
        write { deleteProject(id, withTasks) }
    }

    /** 追加の欄で組み立てたタスクを足す。並べる順は、書くときに決まる */
    fun add(task: Task) = write { add(task) }

    /** 「#」で名前を打って作る。一覧の選んでいるプロジェクトは変えない */
    fun createProject(name: String) = write {
        locked { it.upsertProject(Project(UUID.randomUUID().toString(), name, it.nextProjectOrder())) }
    }

    /** 詳細画面で打った名前のプロジェクトの id。同じ名前がなければ作る。空なら null。一覧の選んでいるプロジェクトは変えない */
    fun projectFor(name: String): String? {
        val clean = cleanProjectName(name)
        if (clean.isEmpty()) return null
        projects.value.orEmpty().sameName(clean)?.let { return it.id }
        val id = UUID.randomUUID().toString()
        write { locked { it.upsertProject(Project(id, clean, it.nextProjectOrder())) } }
        return id
    }

    /** 共有を受け取ったら、一覧に戻して追加の欄で確かめてもらう（詳細画面は自分で閉じる） */
    fun receiveShared(text: String, subject: String) {
        query = null
        showClosed = false
        showSettings = false
        pendingImport = null
        shared = splitShared(text, subject)
    }

    /** 共有を確かめて追加して、詳細画面を開く */
    fun addShared(task: Task) {
        add(task)
        shared = null
        editingId = task.id
    }

    /** base は直す前に画面が持っていた内容。更新日時は、呼ぶ側で決めて渡す（チェックの切り替えだけでは変えないため） */
    fun save(base: Task, task: Task) = write { saveEdit(base, task) }

    // ---- 完了、やめた、未完了に戻す ----

    fun complete(task: Task) = close(task, CloseKind.DONE, "完了しました")

    fun cancel(task: Task) = close(task, CloseKind.CANCELLED, "やめました")

    /** 繰り返しのタスクで「繰り返しもやめる」。次の回を作らない */
    fun stopRepeat(task: Task) = close(task, CloseKind.CANCELLED, "やめました", repeatAgain = false)

    /** 一覧のドラッグで区切りを移した。moved は移したあとの内容 */
    fun move(task: Task, moved: Task, message: String) {
        undo = Undo(task, message, moved = moved)
        write { saveEdit(task, moved) }
    }

    fun reopen(task: Task) {
        undo = Undo(task, "未完了に戻しました")
        write { reopen(task.id) }
    }

    private fun close(task: Task, kind: CloseKind, message: String, repeatAgain: Boolean = true) {
        val nextId = UUID.randomUUID().toString()
        undo = Undo(task, message, nextId)
        write { close(task.id, kind, nextId, repeatAgain) }
    }

    fun undoLast() {
        val last = undo ?: return
        undo = null
        val moved = last.moved
        write { if (moved != null) saveEdit(moved, last.before) else undo(last.before, last.createdId) }
    }

    fun delete(id: String) {
        editingId = null
        // 消したタスクが「元に戻す」で書き戻されないようにする
        if (undo?.before?.id == id) undo = null
        write { delete(id) }
    }

    // ---- バックアップ ----

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    val (tasks, projects) = actions.locked { it.allTasks() to it.allProjects() }
                    val app = getApplication<Application>()
                    val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty()
                    val bytes = encodeBackup(tasks, Instant.now(), version, temperatureNames, projects)
                    // 書く前に読み直して、DB の中身と同じになるか確かめる
                    val read = decodeBackup(bytes)
                    check(read.tasks == tasks && read.projects == projects)
                    app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                }
            }.isSuccess
            message = if (ok) "バックアップを書き出しました" else "バックアップを書き出せませんでした"
        }
    }

    /** ファイルを読んで確かめ、よければ確認を出す。ここでは何も書き換えない */
    fun openBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val backup = decodeBackup(readBackupFile(uri))
                    PendingImport(fileName(uri) ?: "選んだファイル", backup, actions.locked { it.allTasks().size })
                }
            }.onSuccess { pendingImport = it }
                .onFailure {
                    message = when (it) {
                        is BackupException.NotBackup -> "バックアップファイルではありません"
                        is BackupException.NewerVersion -> "新しい版で作ったバックアップは読み込めません"
                        is BackupException.BadTask -> "バックアップの中身が壊れています（${it.number} 件目）"
                        else -> "ファイルを開けませんでした"
                    }
                }
        }
    }

    /** 確認のあと、今のタスクをすべて置き換える */
    fun restore() {
        val backup = pendingImport?.backup ?: return
        pendingImport = null
        undo = null
        editingId = null
        viewModelScope.launch {
            val ok = runCatching {
                withContext(NonCancellable + Dispatchers.IO) {
                    val tasks = backup.tasks.map { it.settledForImport() }
                    actions.replaceAll(tasks, backup.projects)
                }
            }.isSuccess
            if (ok) {
                backup.temperatureNames?.let(::saveTemperatureNames)
                selectProject(null)
            }
            message = if (ok) "タスクを復元しました（${backup.tasks.size} 件）" else "読み込めませんでした"
        }
    }

    private fun readBackupFile(uri: Uri): ByteArray =
        getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val length = input.read(buffer)
                if (length < 0) break
                out.write(buffer, 0, length)
                require(out.size() <= BACKUP_MAX_BYTES)
            }
            out.toByteArray()
        }

    private fun fileName(uri: Uri): String? = getApplication<Application>().contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
}
