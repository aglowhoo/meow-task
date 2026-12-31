package com.meowtask.app.data

import java.time.Instant
import java.time.LocalDate

// 一覧の長押し＆ドラッグで区切りを移す計算（仕様書 4.6）。画面に依存しないので、単体テスト（TaskMoveTest）で確かめる

/** ドラッグ中の一覧の区切り。落とし先になるので、タスクのない区切りも出す */
fun dropGroups(
    tasks: List<Task>,
    mode: ViewMode,
    today: LocalDate,
    nameOf: (Temperature) -> String = { it.label },
): List<TaskGroup> {
    val found = groupTasks(tasks, mode, today, nameOf).associateBy { it.key }
    return when (mode) {
        ViewMode.PRIORITY -> Temperature.entries.map { found[it.name] ?: TaskGroup(it.name, nameOf(it), emptyList()) }
        ViewMode.DUE -> DueGroup.entries.map { found[it.name] ?: TaskGroup(it.name, it.label, emptyList()) }
    }
}

/** タスクが今いる区切り */
fun groupKeyOf(task: Task, mode: ViewMode, today: LocalDate): String = when (mode) {
    ViewMode.PRIORITY -> task.temperature.name
    ViewMode.DUE -> dueGroupOf(task.dueDate, today).name
}

/** 落とせる区切りか。期限切れへは落とせない。繰り返しは期限が基準なので、「期限なし」にできない */
fun canDrop(task: Task, group: DueGroup): Boolean = when (group) {
    DueGroup.OVERDUE -> false
    DueGroup.NONE -> !task.repeat.isOn
    else -> true
}

/** 区切りに落としたときの期限（幅のある区切りは終わりの日）。期限なしと、日付を選んでもらう「それ以降」は null */
fun dropDue(group: DueGroup, today: LocalDate): LocalDate? = when (group) {
    DueGroup.TODAY -> today
    DueGroup.TOMORROW -> today.plusDays(1)
    DueGroup.WEEK -> today.plusWeeks(1)
    DueGroup.MONTH -> today.plusMonths(1)
    else -> null
}

/** 「それ以降」で選べる最初の日 */
fun firstLaterDate(today: LocalDate): LocalDate = today.plusMonths(1).plusDays(1)

/** 期限を移す。開始日は期限より後にできないので、追い越したら外す */
fun Task.movedToDue(due: LocalDate?, now: Instant): Task =
    copy(dueDate = due, startDate = startDate?.takeUnless { due != null && it > due }, updatedAt = now)

fun Task.movedToTemperature(temperature: Temperature, now: Instant): Task =
    copy(temperature = temperature, updatedAt = now)
