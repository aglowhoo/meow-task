package com.meowtask.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * バックアップ（JSON）の書き出しと読み込み。形の決まりは docs/meow_backup_design.md。
 * 画面に依存しない処理をここにまとめ、単体テスト（BackupTest）で確かめる
 */

private const val FORMAT = "meow-task-backup"

/** 形の版。項目や列挙値を足すとき、意味を変えるときは必ず上げる（DB の版とは別に数える） */
const val BACKUP_VERSION = 4

/** 読み込むファイルの大きさの上限 */
const val BACKUP_MAX_BYTES = 64 * 1024 * 1024

/**
 * temperatureNames は設定で変えた温度感の名前。入っていないファイル（版 1）では null。
 * projects はプロジェクト。入っていないファイル（版 1、2）では null
 */
data class Backup(
    val exportedAt: Instant,
    val tasks: List<Task>,
    val temperatureNames: Map<Temperature, String>? = null,
    val projects: List<Project>? = null,
)

/** 版 1 の温度の言葉。読むときに今の温度感へ置き換える */
private val VERSION1_TEMPERATURES = setOf("today", "soon", "if_possible", "someday", "idea")

/** 読み込めなかった理由。画面の言葉は画面の側で決める */
sealed class BackupException : Exception() {
    /** Meow Task のバックアップではない（壊れた JSON を含む） */
    class NotBackup : BackupException()

    /** このアプリより新しい版で作られた */
    class NewerVersion : BackupException()

    /** 中身が正しくないタスクがある。number は何件目か（1 から） */
    class BadTask(val number: Int) : BackupException()
}

private val json = Json { prettyPrint = true }

fun encodeBackup(
    tasks: List<Task>,
    exportedAt: Instant,
    appVersion: String,
    temperatureNames: Map<Temperature, String> = emptyMap(),
    projects: List<Project> = emptyList(),
): ByteArray {
    val root = buildJsonObject {
        put("format", FORMAT)
        put("formatVersion", BACKUP_VERSION)
        put("exportedAt", exportedAt.toString())
        put("appVersion", appVersion)
        put("temperatureNames", buildJsonObject { temperatureNames.forEach { (t, name) -> put(t.name.lowercase(), name) } })
        put("projects", buildJsonArray { projects.forEach { add(it.toJson()) } })
        put("tasks", buildJsonArray { tasks.forEach { add(it.toJson()) } })
    }
    return json.encodeToString(JsonElement.serializer(), root).toByteArray(Charsets.UTF_8)
}

/** 中身をそのまま読む。1 件でも正しくなければ、全体を読まない */
fun decodeBackup(bytes: ByteArray): Backup {
    val root: JsonObject
    val version: Long
    val exportedAt: Instant
    val items: JsonArray
    val names: Map<Temperature, String>?
    val projects: List<Project>?
    try {
        val text = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
            .removePrefix("\uFEFF")
        root = json.parseToJsonElement(text) as JsonObject
        require(root.string("format") == FORMAT)
        version = root.long("formatVersion")
        require(version >= 1)
    } catch (e: Exception) {
        throw BackupException.NotBackup()
    }
    // 新しい版は中の形が違うかもしれないので、ここから先は読まない
    if (version > BACKUP_VERSION) throw BackupException.NewerVersion()
    try {
        exportedAt = Instant.parse(root.string("exportedAt"))
        items = root.getValue("tasks") as JsonArray
        names = (root["temperatureNames"] as JsonObject?)?.let(::namesOf)
        projects = if (version < 3) null else projectsOf(root.getValue("projects") as JsonArray)
    } catch (e: Exception) {
        throw BackupException.NotBackup()
    }
    val ids = HashSet<String>()
    val tasks = items.mapIndexed { i, item ->
        try {
            taskOf(item as JsonObject, version).also { require(ids.add(it.id)) }
        } catch (e: Exception) {
            throw BackupException.BadTask(i + 1)
        }
    }
    return Backup(exportedAt, tasks, names, projects)
}

/** 読み込んだタスクの親のチェックを子に合わせる（仕様書 5.1）。更新日時は変えない */
fun Task.settledForImport(): Task {
    val settled = settleParents(TextEdit(note, 0), waitOnBlankLine = false).text
    return if (settled == note) this else copy(note = settled)
}

private fun Task.toJson() = buildJsonObject {
    put("id", id)
    put("title", title)
    put("note", note)
    put("checkOrder", checkOrder)
    put("temperature", temperature.name.lowercase())
    put("status", status.name.lowercase())
    put("startDate", startDate?.toString())
    put("dueDate", dueDate?.toString())
    put("createdAt", createdAt.toString())
    put("updatedAt", updatedAt.toString())
    put("closedAt", closedAt?.toString())
    put("closeKind", closeKind?.name?.lowercase())
    put("sortOrder", sortOrder)
    put("remindAt", remindAt?.toString())
    put("seriesId", seriesId)
    put("repeatDays", repeatDays)
    put("repeatTime", repeatTime?.toString())
    put("projectId", projectId)
    put("repeatMonthDay", repeatMonthDay)
}

private fun Project.toJson() = buildJsonObject {
    put("id", id)
    put("name", name)
    put("sortOrder", sortOrder)
}

private fun projectsOf(items: JsonArray): List<Project> {
    val ids = HashSet<String>()
    return items.map { item ->
        val o = item as JsonObject
        val id = o.string("id")
        require(id.isNotBlank() && ids.add(id))
        Project(id, o.string("name"), o.long("sortOrder"))
    }
}

private fun namesOf(o: JsonObject): Map<Temperature, String> = o.keys
    .associate { enumOf<Temperature>(it) to cleanTemperatureName(o.string(it)) }
    .filterValues { it.isNotEmpty() }

private fun temperatureOf(word: String, version: Long): Temperature {
    if (version > 1) return enumOf(word)
    require(word in VERSION1_TEMPERATURES)
    return Temperature.of(word.uppercase())
}

private fun taskOf(o: JsonObject, version: Long): Task {
    val repeatDays = if (o["repeatDays"] == null) 0L else o.long("repeatDays")
    require(repeatDays in 0..127)
    // 毎月の繰り返しは版 4 から
    val repeatMonthDay = if (version < 4) 0L else o.long("repeatMonthDay")
    require(repeatMonthDay in 0..31)
    return Task(
        id = o.string("id").also { require(it.isNotBlank()) },
        title = o.string("title"),
        note = o.string("note"),
        checkOrder = o.stringOrNull("checkOrder"),
        temperature = temperatureOf(o.string("temperature"), version),
        status = enumOf<Status>(o.string("status")),
        startDate = o.stringOrNull("startDate")?.let(LocalDate::parse),
        dueDate = o.stringOrNull("dueDate")?.let(LocalDate::parse),
        createdAt = instantOf(o.string("createdAt")),
        updatedAt = instantOf(o.string("updatedAt")),
        closedAt = o.stringOrNull("closedAt")?.let(::instantOf),
        closeKind = o.stringOrNull("closeKind")?.let { enumOf<CloseKind>(it) },
        sortOrder = o.long("sortOrder"),
        remindAt = o.stringOrNull("remindAt")?.let(LocalDateTime::parse),
        seriesId = o.stringOrNull("seriesId"),
        repeatDays = repeatDays.toInt(),
        repeatTime = o.stringOrNull("repeatTime")?.let(LocalTime::parse),
        // プロジェクトは版 3 から。一覧にない id も、そのまま戻す（画面ではどこにも入っていないのと同じ）
        projectId = if (version < 3) null else o.stringOrNull("projectId"),
        repeatMonthDay = repeatMonthDay.toInt(),
    )
}

/** DB はミリ秒までなので、そろえて読む */
private fun instantOf(text: String): Instant = Instant.ofEpochMilli(Instant.parse(text).toEpochMilli())

private inline fun <reified E : Enum<E>> enumOf(value: String): E = enumValues<E>().first { it.name.lowercase() == value }

// この部品は引用符のない値も通すので、文字列か数値かを必ず確かめる

private fun JsonObject.string(key: String): String = requireNotNull(stringOrNull(key))

/** 項目がないか null なら null。文字列でなければ例外 */
private fun JsonObject.stringOrNull(key: String): String? {
    val value = this[key] ?: return null
    if (value is JsonNull) return null
    val primitive = value as JsonPrimitive
    require(primitive.isString)
    return primitive.content
}

private fun JsonObject.long(key: String): Long {
    val primitive = getValue(key) as JsonPrimitive
    require(!primitive.isString)
    return primitive.content.toLong()
}
