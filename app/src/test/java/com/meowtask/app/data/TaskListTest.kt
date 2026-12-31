package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TaskListTest {
    // 2026-12-24 は木曜日
    private val today = LocalDate.of(2026, 12, 24)

    private fun task(
        title: String,
        temperature: Temperature = Temperature.MID,
        due: LocalDate? = null,
        start: LocalDate? = null,
        order: Long = 0,
        note: String = "",
    ) = Task(
        id = title, title = title, note = note, temperature = temperature, dueDate = due, startDate = start,
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, sortOrder = order,
    )

    private fun show(groups: List<TaskGroup>) =
        groups.joinToString(" / ") { g -> g.label + ":" + g.tasks.joinToString(",") { it.title } }

    @Test fun priorityGroupsSortByDueThenManualOrder() {
        val tasks = listOf(
            task("いつか", Temperature.SOMEDAY),
            task("期限なし2", order = 2),
            task("明後日", due = today.plusDays(2), order = 9),
            task("期限なし1", order = 1),
            task("今", Temperature.HIGH),
            task("今日期限", due = today, order = 8),
        )
        assertEquals(
            "優先度高:今 / 優先度中:今日期限,明後日,期限なし1,期限なし2 / そのうち:いつか",
            show(groupTasks(tasks, ViewMode.PRIORITY, today)),
        )
    }

    @Test fun dueGroupBoundaries() {
        assertEquals(DueGroup.OVERDUE, dueGroupOf(today.minusDays(1), today))
        assertEquals(DueGroup.TODAY, dueGroupOf(today, today))
        assertEquals(DueGroup.TOMORROW, dueGroupOf(today.plusDays(1), today))
        assertEquals(DueGroup.WEEK, dueGroupOf(today.plusDays(2), today))
        assertEquals(DueGroup.WEEK, dueGroupOf(today.plusDays(7), today))
        assertEquals(DueGroup.MONTH, dueGroupOf(today.plusDays(8), today))
        assertEquals(DueGroup.MONTH, dueGroupOf(today.plusMonths(1), today))
        assertEquals(DueGroup.LATER, dueGroupOf(today.plusMonths(1).plusDays(1), today))
        assertEquals(DueGroup.NONE, dueGroupOf(null, today))
    }

    @Test fun dueGroupsSortByTemperature() {
        val tasks = listOf(
            task("なし", Temperature.HIGH),
            task("低", Temperature.SOMEDAY, due = today),
            task("高", Temperature.HIGH, due = today),
            task("切れ", due = today.minusDays(3)),
        )
        assertEquals("期限切れ:切れ / 今日:高,低 / 期限なし:なし", show(groupTasks(tasks, ViewMode.DUE, today)))
    }

    @Test fun startDateHidesUntilThatDay() {
        assertTrue(task("a", start = today.plusDays(1)).isNotStarted(today))
        assertFalse(task("a", start = today).isNotStarted(today))
        assertFalse(task("a").isNotStarted(today))
    }

    @Test fun searchIgnoresCaseAndKanaKind() {
        assertTrue(task("ゴミ出し").matches("ごみ"))
        assertTrue(task("x", note = "Meow の ぷりん").matches("meow"))
        assertTrue(task("x", note = "ぷりん").matches("プリン"))
        assertFalse(task("牛乳").matches("卵"))
    }

    // 実機の debug 版に、前にあった状態が残っていても開ける
    @Test fun removedStatusesStillOpen() {
        assertEquals(Status.ON_HOLD, Status.of("ON_HOLD"))
        assertEquals(Status.ON_HOLD, Status.of("WAITING_PERSON"))
        assertEquals(Status.NOT_STARTED, Status.of("NEEDS_OUTING"))
    }

    @Test fun oldTemperaturesStillOpen() {
        assertEquals(
            listOf(Temperature.HIGH, Temperature.MID, Temperature.LOW, Temperature.SOMEDAY, Temperature.SOMEDAY),
            listOf("TODAY", "SOON", "IF_POSSIBLE", "SOMEDAY", "IDEA").map(Temperature::of),
        )
        assertEquals(Temperature.entries, Temperature.entries.map { Temperature.of(it.name) })
    }

    @Test fun temperatureNamesAreCleaned() {
        assertEquals("急ぎ", cleanTemperatureName("  急ぎ\n "))
        assertEquals("あいうえおかきくけこ", cleanTemperatureName("あいうえおかきくけこさ"))
        assertEquals("🐈".repeat(10), cleanTemperatureName("🐈".repeat(11)))
        assertEquals("", cleanTemperatureName("   "))
    }

    @Test fun tasksInProject() {
        val tasks = listOf(task("a").copy(projectId = "p"), task("b"), task("c").copy(projectId = "q"))
        assertEquals(listOf("a"), tasks.inProject("p").map { it.title })
        assertEquals(tasks, tasks.inProject(null))
        assertEquals("あ".repeat(20), cleanProjectName(" " + "あ".repeat(21)))
    }

    @Test fun closedTasksGroupByDayNewestFirst() {
        val zone = ZoneId.of("Asia/Tokyo")
        fun closed(title: String, at: String, kind: CloseKind = CloseKind.DONE) =
            task(title).copy(closedAt = LocalDateTime.parse(at).atZone(zone).toInstant(), closeKind = kind)
        val tasks = listOf(
            closed("前の日", "2026-12-23T23:59"),
            closed("朝", "2026-12-24T00:00"),
            closed("やめた", "2026-12-24T09:00", CloseKind.CANCELLED),
            closed("夜", "2026-12-24T21:00"),
            task("未完了"),
        )
        fun show(hide: Boolean) = groupClosed(tasks, hide, zone)
            .joinToString(" / ") { d -> "${d.date.dayOfMonth}:" + d.tasks.joinToString(",") { it.title } }
        assertEquals("24:夜,やめた,朝 / 23:前の日", show(false))
        assertEquals("24:夜,朝 / 23:前の日", show(true))
    }

    @Test fun dateLabels() {
        assertEquals("今日", dueLabel(today, today))
        assertEquals("明日", dueLabel(today.plusDays(1), today))
        assertEquals("12/26(土)", dueLabel(LocalDate.of(2026, 12, 26), today))
        assertEquals("12/20(日)", dueLabel(LocalDate.of(2026, 12, 20), today))
        assertEquals("2027/1/4(月)", dueLabel(LocalDate.of(2027, 1, 4), today))
    }
}
