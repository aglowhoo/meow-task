package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class QuickInputTest {
    private val shop = Project("shop", "買い物", 1)
    private val date = Project("date", "デート", 2)
    private val trip = Project("trip", "大阪旅行", 3)
    private val osaka = Project("osaka", "大阪", 4)
    private val projects = listOf(shop, date, trip, osaka)
    private val today = LocalDate.of(2026, 12, 30)

    private fun read(text: String, chosen: Set<String> = emptySet(), list: List<Project> = projects) =
        readInput(text, chosen, list, today, LocalTime.of(10, 0))

    @Test
    fun fullNameChoosesTheProject() {
        val result = read("牛乳 #買い物")
        assertEquals(shop, result.tag.match)
        assertEquals("牛乳", result.title)
        assertNull(result.tag.typing)
        assertEquals(shop, read("＃買い物 牛乳").tag.match)
        assertEquals(trip, read("宿 #大阪旅行").tag.match)
        // いくつもあれば最後の 1 つで、前のものは文字のまま
        val last = read("#デート 服 #買い物")
        assertEquals(shop, last.tag.match)
        assertEquals("#デート 服", last.title)
    }

    @Test
    fun widthKanaAndCaseDoNotMatter() {
        assertEquals(date, read("映画 #でーと").tag.match)
        assertEquals(date, read("映画 #ﾃﾞｰﾄ").tag.match)
        val work = Project("work", "Work", 5)
        assertEquals(work, read("会議 #ｗｏｒｋ", list = listOf(work)).tag.match)
    }

    @Test
    fun hashAfterLettersOrSlashIsText() {
        assertNull(read("C#買い物").tag.match)
        assertNull(read("https://example.com/#買い物").tag.match)
        assertNull(read("C#").tag.typing)
    }

    @Test
    fun typingShowsCandidates() {
        assertEquals(projects, read("牛乳 #").tag.suggestions)
        assertNull(read("牛乳 #").tag.newName)
        val some = read("宿を探す #旅行").tag
        assertEquals(listOf(trip), some.suggestions)
        assertEquals("旅行", some.newName)
        // 続きを書いたら、候補は出さない
        assertNull(read("#旅行 宿").tag.typing)
        assertNull(read("#旅行 宿").tag.match)
    }

    @Test
    fun datesInsideAProjectNameAreNotRead() {
        val weekend = Project("w", "週末", 1)
        assertEquals(emptyList<DateCandidate>(), read("掃除 #週末", list = listOf(weekend)).candidates)
    }

    @Test
    fun titleDropsOnlyWhatWasChosen() {
        val first = read("明日 牛乳 #買い物")
        assertEquals("明日 牛乳", first.title)
        val chosen = read("明日 牛乳 #買い物", setOf(first.candidates.first().key))
        assertEquals("牛乳", chosen.title)
        assertEquals("歯医者に行く", titleWithout("歯医者に明日行く", listOf(4..5)))
        assertEquals("歯医者 に行く", titleWithout("歯医者 明日 に行く", listOf(4..5)))
    }

    @Test
    fun buildsTheTask() {
        fun task(text: String, projectId: String?) =
            read(text).toTask("id", projectId, Temperature.MID, today.atTime(10, 0), "series")
        val added = task("牛乳 #買い物", "date")!!
        assertEquals("shop", added.projectId)
        assertEquals("牛乳", added.title)
        assertEquals(Temperature.MID, added.temperature)
        assertEquals(NEW_CHECKLIST, added.note)
        assertEquals("date", task("牛乳", "date")!!.projectId)
        assertNull(task("#買い物", null))
        assertNull(task("  ", null))
    }

    @Test
    fun widgetOrderPutsOverdueAndTodayFirst() {
        fun task(id: String, temperature: Temperature, due: LocalDate?, start: LocalDate? = null) = Task(
            id = id, title = id, temperature = temperature, dueDate = due, startDate = start,
            createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, sortOrder = 0,
        )
        val tasks = listOf(
            task("someday", Temperature.SOMEDAY, null),
            task("high-later", Temperature.HIGH, today.plusDays(5)),
            task("today-low", Temperature.LOW, today),
            task("late", Temperature.SOMEDAY, today.minusDays(2)),
            task("today-high", Temperature.HIGH, today),
            task("mid", Temperature.MID, null),
            task("future", Temperature.HIGH, today.plusDays(3), start = today.plusDays(1)),
        )
        assertEquals(
            listOf("late", "today-high", "today-low", "high-later", "mid", "someday"),
            widgetTasks(tasks, today).map { it.id },
        )
    }

    @Test fun sameProjectNameIgnoresWidthKanaAndCase() {
        val projects = listOf(Project("a", "かいもの", 1), Project("b", "Work", 2))
        assertEquals("a", projects.sameName("カイモノ")?.id)
        assertEquals("b", projects.sameName("ｗｏｒｋ")?.id)
        assertEquals(null, projects.sameName("旅行"))
    }
}
