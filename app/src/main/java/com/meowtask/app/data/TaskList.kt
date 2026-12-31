package com.meowtask.app.data

import java.time.LocalDate
import java.time.ZoneId

// 一覧の並べ方。画面に依存しない処理をここにまとめ、単体テスト（TaskListTest）で確かめる

enum class ViewMode(val label: String) { PRIORITY("優先順"), DUE("期限順") }

enum class DueGroup(val label: String) {
    OVERDUE("期限切れ"),
    TODAY("今日"),
    TOMORROW("明日"),
    WEEK("1週間以内"),
    MONTH("1ヶ月以内"),
    LATER("それ以降"),
    NONE("期限なし"),
}

fun dueGroupOf(due: LocalDate?, today: LocalDate): DueGroup = when {
    due == null -> DueGroup.NONE
    due < today -> DueGroup.OVERDUE
    due == today -> DueGroup.TODAY
    due == today.plusDays(1) -> DueGroup.TOMORROW
    due <= today.plusWeeks(1) -> DueGroup.WEEK
    due <= today.plusMonths(1) -> DueGroup.MONTH
    else -> DueGroup.LATER
}

/** 開始日がまだ先のタスク */
fun Task.isNotStarted(today: LocalDate) = startDate != null && startDate > today

data class TaskGroup(val key: String, val label: String, val tasks: List<Task>)

/** 優先順：温度感ごと。中は期限が近い順、同じ期限なら手で並べた順 */
private val BY_DUE: Comparator<Task> =
    compareBy<Task> { it.dueDate?.toEpochDay() ?: Long.MAX_VALUE }.thenBy { it.sortOrder }

/** 期限順：期限ごと。中は温度感が高い順 */
private val BY_TEMPERATURE: Comparator<Task> = compareBy<Task> { it.temperature }.then(BY_DUE)

fun groupTasks(
    tasks: List<Task>,
    mode: ViewMode,
    today: LocalDate,
    nameOf: (Temperature) -> String = { it.label },
): List<TaskGroup> = when (mode) {
    ViewMode.PRIORITY -> tasks.groupBy { it.temperature }.toSortedMap()
        .map { (temperature, list) -> TaskGroup(temperature.name, nameOf(temperature), list.sortedWith(BY_DUE)) }
    ViewMode.DUE -> tasks.groupBy { dueGroupOf(it.dueDate, today) }.toSortedMap()
        .map { (group, list) -> TaskGroup(group.name, group.label, list.sortedWith(BY_TEMPERATURE)) }
}

/**
 * ウィジェットの一覧（仕様書 7.1）。期限切れと今日を先頭に、残りはアプリの「優先順」の並び。開始前は出さない。
 * 完了した直後に打ち消し線で残すタスクも、そのまま渡せば元の位置に並ぶ
 */
fun widgetTasks(tasks: List<Task>, today: LocalDate): List<Task> {
    val (urgent, rest) = tasks.filterNot { it.isNotStarted(today) }
        .partition { it.dueDate != null && it.dueDate <= today }
    return urgent.sortedWith(compareBy<Task> { it.dueDate }.then(BY_TEMPERATURE)) + rest.sortedWith(BY_TEMPERATURE)
}

/** 完了画面の 1 日分 */
data class ClosedDay(val date: LocalDate, val tasks: List<Task>)

/** 完了・中止したタスクを、閉じた日ごとに分ける。日も、日の中も新しい順。hideCancelled は「やめた物を非表示」 */
fun groupClosed(tasks: List<Task>, hideCancelled: Boolean, zone: ZoneId): List<ClosedDay> = tasks
    .filter { it.closedAt != null && !(hideCancelled && it.closeKind == CloseKind.CANCELLED) }
    .sortedByDescending { it.closedAt }
    .groupBy { it.closedAt!!.atZone(zone).toLocalDate() }
    .map { (date, list) -> ClosedDay(date, list) }

/** タイトルかチェックリストの欄に含まれるか。英字の大小と、ひらがな・カタカナの違いは見ない */
fun Task.matches(query: String): Boolean {
    val q = foldKana(query)
    return foldKana(title).contains(q, ignoreCase = true) || foldKana(note).contains(q, ignoreCase = true)
}

internal fun foldKana(s: String) = buildString {
    for (ch in s) append(if (ch in 'ァ'..'ヶ') ch - 0x60 else ch)
}

private const val WEEKDAYS = "月火水木金土日"

/** 「12/26(土)」。今年でなければ年も付ける */
fun dateLabel(date: LocalDate, today: LocalDate): String {
    val year = if (date.year == today.year) "" else "${date.year}/"
    return "$year${date.monthValue}/${date.dayOfMonth}(${WEEKDAYS[date.dayOfWeek.value - 1]})"
}

/** 一覧の右端に出す期限。「今日」「明日」か日付 */
fun dueLabel(due: LocalDate, today: LocalDate): String = when (due) {
    today -> "今日"
    today.plusDays(1) -> "明日"
    else -> dateLabel(due, today)
}
