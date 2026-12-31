package com.meowtask.app.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class Converters {
    @ColumnTypeConverter fun fromDate(value: LocalDate?): Long? = value?.toEpochDay()
    @ColumnTypeConverter fun toDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)
    @ColumnTypeConverter fun fromInstant(value: Instant?): Long? = value?.toEpochMilli()
    @ColumnTypeConverter fun toInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
    @ColumnTypeConverter fun fromDateTime(value: LocalDateTime?): String? = value?.toString()
    @ColumnTypeConverter fun toDateTime(value: String?): LocalDateTime? = value?.let(LocalDateTime::parse)
    @ColumnTypeConverter fun fromTime(value: LocalTime?): String? = value?.toString()
    @ColumnTypeConverter fun toTime(value: String?): LocalTime? = value?.let(LocalTime::parse)
    @ColumnTypeConverter fun fromStatus(value: Status): String = value.name
    @ColumnTypeConverter fun toStatus(value: String): Status = Status.of(value)
    @ColumnTypeConverter fun fromTemperature(value: Temperature): String = value.name
    @ColumnTypeConverter fun toTemperature(value: String): Temperature = Temperature.of(value)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM task WHERE closedAt IS NULL")
    fun openTasks(): Flow<List<Task>>

    @Query("SELECT * FROM task WHERE closedAt IS NOT NULL")
    fun closedTasks(): Flow<List<Task>>

    /** 完了・中止も含めた全部（バックアップ用） */
    @Query("SELECT * FROM task")
    suspend fun allTasks(): List<Task>

    @Query("SELECT * FROM task WHERE id = :id")
    suspend fun find(id: String): Task?

    @Query("SELECT * FROM task WHERE closedAt IS NULL")
    suspend fun openTasksNow(): List<Task>

    @Upsert
    suspend fun upsert(task: Task)

    @Upsert
    suspend fun upsertAll(tasks: List<Task>)

    @Query("DELETE FROM task")
    suspend fun deleteAll()

    @Query("SELECT * FROM project ORDER BY sortOrder")
    fun projects(): Flow<List<Project>>

    @Query("SELECT * FROM project ORDER BY sortOrder")
    suspend fun allProjects(): List<Project>

    @Upsert
    suspend fun upsertProject(project: Project)

    @Upsert
    suspend fun upsertProjects(projects: List<Project>)

    @Query("DELETE FROM project")
    suspend fun deleteAllProjects()

    @Query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM project")
    suspend fun nextProjectOrder(): Long

    @Query("UPDATE task SET projectId = NULL WHERE projectId = :id")
    suspend fun releaseTasks(id: String)

    @Query("DELETE FROM task WHERE projectId = :id")
    suspend fun deleteTasksIn(id: String)

    @Query("DELETE FROM project WHERE id = :id")
    suspend fun deleteProjectRow(id: String)

    /** withTasks なら中のタスクも消す。そうでなければ、タスクはどこにも入っていない状態で残す */
    @Transaction
    suspend fun deleteProject(id: String, withTasks: Boolean) {
        if (withTasks) deleteTasksIn(id) else releaseTasks(id)
        deleteProjectRow(id)
    }

    /**
     * バックアップの読み込み：全部を置き換える。失敗したら、前のまま残る。
     * projects が null（プロジェクトのない版のファイル）なら、今のプロジェクトは残す
     */
    @Transaction
    suspend fun replaceAll(tasks: List<Task>, projects: List<Project>?) {
        deleteAll()
        upsertAll(tasks)
        // 入れたものが読んだものと違えば、例外にして巻き戻す
        check(allTasks().associateBy { it.id } == tasks.associateBy { it.id })
        if (projects != null) {
            deleteAllProjects()
            upsertProjects(projects)
            check(allProjects().associateBy { it.id } == projects.associateBy { it.id })
        }
    }

    @Query("DELETE FROM task WHERE id = :id")
    suspend fun delete(id: String)

    /** 新しいタスクは、手で並べる順のいちばん後ろに入れる */
    @Query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM task")
    suspend fun nextSortOrder(): Long
}

@Database(
    entities = [Task::class, Project::class],
    version = 3,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
@ColumnTypeConverters(Converters::class)
abstract class TaskDatabase : RoomDatabase() {
    abstract fun dao(): TaskDao
}

@Volatile
private var instance: TaskDatabase? = null

/** 画面とウィジェットで同じ DB を使う */
fun taskDatabase(context: Context): TaskDatabase = instance ?: synchronized(Converters::class) {
    instance ?: Room.databaseBuilder<TaskDatabase>(context.applicationContext, "task.db")
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
        .also { instance = it }
}
