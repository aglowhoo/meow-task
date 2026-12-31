package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TaskMoveTest {
    // 2026-12-24 は木曜日
    private val today = LocalDate.of(2026, 12, 24)
    private val now = Instant.ofEpochSecond(100)

    private fun task(due: LocalDate? = null, start: LocalDate? = null, days: Int = 0) = Task(
        id = "a", title = "a", temperature = Temperature.MID, dueDate = due, startDate = start, repeatDays = days,
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, sortOrder = 0,
    )

    @Test fun dropGroupsKeepEmptyGroupsInOrder() {
        val groups = dropGroups(listOf(task()), ViewMode.PRIORITY, today)
        assertEquals(Temperature.entries.map { it.name }, groups.map { it.key })
        assertEquals(listOf(0, 1, 0, 0), groups.map { it.tasks.size })
        val due = dropGroups(emptyList(), ViewMode.DUE, today)
        assertEquals(DueGroup.entries.map { it.name }, due.map { it.key })
    }

    @Test fun droppedDateLandsInThatGroup() {
        // 月末と年またぎでも、決めた日付がその区切りに入る
        val days = listOf(today, LocalDate.of(2027, 1, 31), LocalDate.of(2026, 12, 31), LocalDate.of(2028, 2, 29))
        for (day in days) {
            for (group in listOf(DueGroup.TODAY, DueGroup.TOMORROW, DueGroup.WEEK, DueGroup.MONTH)) {
                assertEquals("$day $group", group, dueGroupOf(dropDue(group, day), day))
            }
            assertEquals(DueGroup.LATER, dueGroupOf(firstLaterDate(day), day))
            assertEquals(DueGroup.MONTH, dueGroupOf(firstLaterDate(day).minusDays(1), day))
        }
        assertEquals(LocalDate.of(2026, 12, 31), dropDue(DueGroup.WEEK, today))
        assertEquals(LocalDate.of(2027, 1, 24), dropDue(DueGroup.MONTH, today))
        assertNull(dropDue(DueGroup.NONE, today))
    }

    @Test fun overdueAndRepeatingWithoutDueAreRefused() {
        assertFalse(canDrop(task(), DueGroup.OVERDUE))
        assertTrue(canDrop(task(), DueGroup.NONE))
        assertFalse(canDrop(task(due = today, days = EVERY_DAY), DueGroup.NONE))
        assertTrue(canDrop(task(due = today, days = EVERY_DAY), DueGroup.WEEK))
    }

    @Test fun startDateIsRemovedOnlyWhenDuePassesIt() {
        val original = task(due = today.plusDays(10), start = today.plusDays(3))
        assertNull(original.movedToDue(today, now).startDate)
        assertEquals(today.plusDays(3), original.movedToDue(today.plusDays(3), now).startDate)
        assertEquals(today.plusDays(3), original.movedToDue(null, now).startDate)
        assertEquals(now, original.movedToDue(today, now).updatedAt)
    }

    @Test fun undoingMoveKeepsLaterChanges() {
        val before = task(due = today.plusDays(10))
        val moved = before.movedToTemperature(Temperature.HIGH, now)
        // 動かしたあとに通知から完了した
        val closed = moved.copy(closedAt = now, closeKind = CloseKind.DONE)
        val back = mergeEdit(moved, before, closed)
        assertEquals(Temperature.MID, back.temperature)
        assertEquals(CloseKind.DONE, back.closeKind)
    }
}
