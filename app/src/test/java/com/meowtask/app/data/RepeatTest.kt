package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class RepeatTest {
    private val at = Instant.parse("2026-12-30T03:00:00Z")

    // 2026-12-30 は水曜
    private val wed = LocalDate.of(2026, 12, 30)
    private val noon = wed.atTime(12, 0)
    private val sunday = Repeat(days = 64)
    private val seven = LocalTime.of(7, 0)

    private fun task(id: String = "a") = Task(id = id, title = id, createdAt = at, updatedAt = at, sortOrder = 1)

    private fun date(month: Int, day: Int, year: Int = 2026) = LocalDate.of(year, month, day)

    @Test fun nextDateOfWeekly() {
        assertEquals(date(1, 3, 2027), sunday.next(wed))
        assertEquals(date(1, 10, 2027), sunday.next(date(1, 3, 2027)))
        assertEquals(date(12, 31), Repeat(days = EVERY_DAY).next(wed))
        // 水曜の繰り返しは、水曜の次は 1 週間後
        assertEquals(date(1, 6, 2027), Repeat(days = 4).next(wed))
    }

    @Test fun monthlyUsesTheLastDayWhenTheDayIsMissing() {
        val last = Repeat(monthDay = 31)
        assertEquals(date(12, 31), last.next(wed))
        assertEquals(date(1, 31, 2027), last.next(date(12, 31)))
        assertEquals(date(2, 28, 2027), last.next(date(1, 31, 2027)))
        assertEquals(date(3, 31, 2027), last.next(date(2, 28, 2027)))
        assertEquals(date(2, 29, 2028), last.next(date(1, 31, 2028)))
        assertTrue(last.matches(date(4, 30)))
        assertFalse(last.matches(date(4, 29)))
    }

    @Test fun latestDateUpToToday() {
        assertEquals(date(1, 10, 2027), sunday.latest(after = date(1, 3, 2027), upTo = date(1, 12, 2027)))
        assertNull(sunday.latest(after = date(1, 3, 2027), upTo = date(1, 9, 2027)))
        assertEquals(date(2, 28, 2027), Repeat(monthDay = 31).latest(after = date(12, 31), upTo = date(3, 30, 2027)))
        assertNull(Repeat().latest(after = wed, upTo = date(1, 12, 2027)))
    }

    @Test fun labels() {
        assertEquals("毎日", repeatLabel(Repeat(days = EVERY_DAY)))
        assertEquals("毎週 日・水", repeatLabel(Repeat(days = 64 or 4)))
        assertEquals("毎月 31日", repeatLabel(Repeat(monthDay = 31)))
        assertNull(repeatLabel(Repeat()))
        assertEquals("今日 21:00", reminderLabel(task().copy(remindAt = wed.atTime(21, 0)), wed))
        assertEquals("毎回 7:00", reminderLabel(task().copy(repeatDays = 64, repeatTime = seven), wed))
    }

    @Test fun settingRepeatMovesDueToTheNextDay() {
        val set = task().copy(remindAt = wed.atTime(7, 0)).withRepeat(sunday, noon, "s")
        assertEquals(date(1, 3, 2027), set.dueDate)
        assertEquals(seven, set.repeatTime)
        assertNull(set.remindAt)
        assertEquals("s", set.seriesId)
        // 今の期限が該当日なら、そのまま
        assertEquals(wed, task().copy(dueDate = wed).withRepeat(Repeat(days = 4), noon, "s").dueDate)
        // 期限より後になった開始日は外す
        assertNull(task().copy(startDate = date(1, 9, 2027), dueDate = date(1, 10, 2027)).withRepeat(Repeat(days = 4), noon, "s").startDate)
    }

    @Test fun removingRepeatKeepsTheNextReminder() {
        val on = task().copy(dueDate = date(1, 3, 2027), repeatDays = 64, repeatTime = seven, seriesId = "s")
        val off = on.withRepeat(Repeat(), noon, "x")
        assertEquals(date(1, 3, 2027).atTime(7, 0), off.remindAt)
        assertNull(off.repeatTime)
        assertNull(off.seriesId)
        assertNull(on.copy(dueDate = wed).withRepeat(Repeat(), noon, "x").remindAt)
    }

    @Test fun overdueInstanceMovesForward() {
        val old = task().copy(startDate = date(1, 3, 2027), dueDate = date(1, 3, 2027), repeatDays = 64)
        assertEquals(old, old.rolledForward(date(1, 9, 2027)))
        val rolled = old.rolledForward(date(1, 12, 2027))
        assertEquals(date(1, 10, 2027), rolled.dueDate)
        assertEquals(date(1, 10, 2027), rolled.startDate)
        assertEquals(old.copy(closedAt = at), old.copy(closedAt = at).rolledForward(date(1, 12, 2027)))
    }

    @Test fun closingMakesTheNextInstance() {
        val old = task().copy(
            note = "- [x] a\n  - [x] b\nメモ", status = Status.IN_PROGRESS, dueDate = date(1, 3, 2027),
            repeatDays = 64, repeatTime = seven, seriesId = "s", projectId = "p",
        )
        val next = old.nextInstance(date(1, 3, 2027), "n", 9, at)!!
        assertEquals(date(1, 10, 2027), next.dueDate)
        assertEquals(date(1, 10, 2027), next.startDate)
        assertEquals("- [ ] a\n  - [ ] b\nメモ", next.note)
        assertEquals(Status.NOT_STARTED, next.status)
        assertEquals("s", next.seriesId)
        assertEquals("p", next.projectId)
        // 早めに完了したら、その回の次
        assertEquals(date(1, 10, 2027), old.nextInstance(wed, "n", 9, at)!!.dueDate)
        // 遅れて完了したら、今日より後
        assertEquals(date(1, 24, 2027), old.nextInstance(date(1, 20, 2027), "n", 9, at)!!.dueDate)
        assertNull(task().nextInstance(wed, "n", 9, at))
    }

    @Test fun nextRing() {
        val once = task().copy(remindAt = wed.atTime(9, 0))
        // 一度だけは、過ぎていてもそのまま返す
        assertEquals(wed.atTime(9, 0), once.nextRing(noon))
        assertNull(once.copy(closedAt = at).nextRing(noon))
        assertNull(task().nextRing(noon))

        val repeating = task().copy(dueDate = wed, repeatDays = EVERY_DAY, repeatTime = LocalTime.of(21, 0))
        assertEquals(wed.atTime(21, 0), repeating.nextRing(noon))
        // 今日の分が過ぎたら明日
        assertEquals(date(12, 31).atTime(21, 0), repeating.nextRing(wed.atTime(22, 0)))
        assertEquals(date(1, 10, 2027).atTime(7, 0), task().copy(dueDate = date(1, 3, 2027), repeatDays = 64, repeatTime = seven)
            .nextRing(date(1, 3, 2027).atTime(8, 0)))
        assertNull(repeating.copy(repeatTime = null).nextRing(noon))
    }

    @Test fun ringingNow() {
        val once = task().copy(remindAt = wed.atTime(12, 0))
        assertTrue(once.isRinging(noon))
        assertFalse(once.isRinging(LocalDateTime.of(wed, LocalTime.of(11, 0))))
        val repeating = task().copy(dueDate = wed, repeatDays = EVERY_DAY, repeatTime = LocalTime.NOON)
        assertTrue(repeating.isRinging(noon))
        assertFalse(repeating.isRinging(date(12, 31).atTime(12, 0)))
        assertFalse(repeating.copy(closedAt = at).isRinging(noon))
    }

    @Test fun morningContents() {
        val overdue = task("overdue").copy(dueDate = date(12, 28))
        val today = task("today").copy(dueDate = wed)
        val starts = task("starts").copy(startDate = wed, dueDate = date(1, 3, 2027))
        val later = task("later").copy(dueDate = date(1, 3, 2027))
        val closed = task("closed").copy(dueDate = wed, closedAt = at)
        val all = listOf(later, starts, closed, today, overdue)
        fun ids(content: MorningContent) = morningTasks(all, content, wed).map { it.id }
        assertEquals(listOf("overdue", "today"), ids(MorningContent.OVERDUE_AND_TODAY))
        assertEquals(listOf("today"), ids(MorningContent.TODAY))
        assertEquals(listOf("overdue", "today", "starts"), ids(MorningContent.WITH_START))
    }

    @Test fun editKeepsChangesFromOutside() {
        val base = task().copy(dueDate = wed, remindAt = noon)
        // 画面を開いている間に、通知から完了になった
        val theirs = base.copy(closedAt = at, closeKind = CloseKind.DONE, remindAt = null)
        val saved = mergeEdit(base, base.copy(title = "直した"), theirs)
        assertEquals("直した", saved.title)
        assertEquals(at, saved.closedAt)
        assertEquals(CloseKind.DONE, saved.closeKind)
        assertNull(saved.remindAt)
        assertEquals(wed, saved.dueDate)
        // 画面で直した項目は、画面のほうを残す
        assertEquals(date(12, 31), mergeEdit(base, base.copy(dueDate = date(12, 31)), theirs).dueDate)
    }
}
