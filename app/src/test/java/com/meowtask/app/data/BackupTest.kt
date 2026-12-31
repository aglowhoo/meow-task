package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class BackupTest {
    private val at = Instant.parse("2026-12-24T03:15:30.123Z")

    private fun task(id: String, note: String = "") =
        Task(id = id, title = id, note = note, createdAt = at, updatedAt = at, sortOrder = 1)

    private fun roundTrip(tasks: List<Task>) = decodeBackup(encodeBackup(tasks, at, "0.1.0"))

    private fun file(tasks: String, version: String = "1", head: String = "meow-task-backup") =
        """{"format":"$head","formatVersion":$version,"exportedAt":"$at","tasks":[$tasks]}""".toByteArray()

    /** 項目を 1 つだけ差し替えた 1 件。value が null なら、その項目をなくす */
    private fun one(key: String, value: String?): String {
        val fields = linkedMapOf(
            "id" to "\"a\"", "title" to "\"t\"", "note" to "\"\"", "temperature" to "\"soon\"", "status" to "\"not_started\"",
            "createdAt" to "\"$at\"", "updatedAt" to "\"$at\"", "sortOrder" to "1",
        )
        if (value == null) fields.remove(key) else fields[key] = value
        return fields.entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" }
    }

    @Test fun everyFieldSurvives() {
        val full = Task(
            id = "full", title = "  前後の空白  ", note = "- [x] a\n- [ ] b\n", checkOrder = "1,0",
            temperature = Temperature.HIGH, status = Status.ON_HOLD,
            startDate = LocalDate.of(2026, 12, 25), dueDate = LocalDate.of(2027, 1, 4),
            createdAt = at, updatedAt = at.plusMillis(1), closedAt = at.plusSeconds(60), closeKind = CloseKind.CANCELLED,
            sortOrder = 9_000_000_000L, remindAt = LocalDateTime.of(2026, 12, 29, 9, 0), seriesId = "s",
            repeatDays = 127, repeatTime = LocalTime.of(8, 30, 15), projectId = "p", repeatMonthDay = 31,
        )
        val tasks = listOf(full, task("plain"), task("done").copy(closedAt = at, closeKind = CloseKind.DONE))
        val backup = roundTrip(tasks)
        assertEquals(tasks, backup.tasks)
        assertEquals(at, backup.exportedAt)
    }

    @Test fun textIsNotChanged() {
        val text = "\"引用符\" と \\ と 🐈‍⬛ と　全角空白\tタブ\n\n末尾の空行\n\n"
        val tasks = listOf(task("a", text).copy(title = text))
        assertEquals(tasks, roundTrip(tasks).tasks)
    }

    // ファイルの中の言葉は、DB の名前を変えても変えない
    @Test fun enumWordsAreFixed() {
        fun words(tasks: List<Task>, key: String) = Regex("\"$key\": \"([a-z_]+)\"")
            .findAll(encodeBackup(tasks, at, "0.1.0").decodeToString()).map { it.groupValues[1] }.toList()
        assertEquals(
            listOf("high", "mid", "low", "someday"),
            words(Temperature.entries.map { task(it.name).copy(temperature = it) }, "temperature"),
        )
        assertEquals(
            listOf("not_started", "in_progress", "on_hold"),
            words(Status.entries.map { task(it.name).copy(status = it) }, "status"),
        )
        assertEquals(
            listOf("done", "cancelled"),
            words(CloseKind.entries.map { task(it.name).copy(closedAt = at, closeKind = it) }, "closeKind"),
        )
    }

    // この版の見本は、形の版が上がっても消さずに読めるようにする
    @Test fun version1SampleOpens() {
        val backup = decodeBackup(javaClass.getResource("/backup_v1.json")!!.readBytes())
        val (first, second) = backup.tasks
        assertEquals("年末の買い出し", first.title)
        assertEquals(Temperature.LOW, first.temperature)
        assertEquals(Temperature.SOMEDAY, second.temperature)
        assertEquals(null, backup.temperatureNames)
        assertEquals(LocalDate.of(2026, 12, 30), first.dueDate)
        assertEquals(LocalDateTime.of(2026, 12, 29, 9, 0), first.remindAt)
        assertEquals(5, first.repeatDays)
        assertEquals(CloseKind.CANCELLED, second.closeKind)
        assertEquals(null, second.dueDate)
        assertEquals(0, second.repeatDays)
    }

    @Test fun version2SampleOpens() {
        val backup = decodeBackup(javaClass.getResource("/backup_v2.json")!!.readBytes())
        assertEquals(Temperature.HIGH, backup.tasks.single().temperature)
        assertEquals(mapOf(Temperature.HIGH to "急ぎ"), backup.temperatureNames)
        assertEquals(null, backup.projects)
    }

    @Test fun version3SampleOpens() {
        val backup = decodeBackup(javaClass.getResource("/backup_v3.json")!!.readBytes())
        assertEquals(listOf(Project("p1", "大阪旅行", 1), Project("p2", "買い物", 2)), backup.projects)
        assertEquals(listOf("p1", null), backup.tasks.map { it.projectId })
    }

    @Test fun version4SampleOpens() {
        val task = decodeBackup(javaClass.getResource("/backup_v4.json")!!.readBytes()).tasks.single()
        assertEquals(31, task.repeatMonthDay)
        assertEquals(LocalTime.of(7, 0), task.repeatTime)
        assertEquals("s1", task.seriesId)
    }

    @Test fun projectsSurvive() {
        val projects = listOf(Project("p1", "デート 🐈", 1), Project("p2", "デート 🐈", 2))
        val tasks = listOf(task("a").copy(projectId = "p1"), task("b").copy(projectId = "gone"))
        val backup = decodeBackup(encodeBackup(tasks, at, "0.1.0", projects = projects))
        assertEquals(projects, backup.projects)
        assertEquals(tasks, backup.tasks)
    }

    @Test fun brokenProjectsStopEverything() {
        fun v3(projects: String?) = """{"format":"meow-task-backup","formatVersion":3,"exportedAt":"$at",""" +
            (if (projects == null) "" else """"projects":[$projects],""") + """"tasks":[]}"""
        val one = """{"id":"p","name":"n","sortOrder":1}"""
        assertEquals(1, decodeBackup(v3(one).toByteArray()).projects!!.size)
        for (bad in listOf(null, "$one,$one", """{"id":"","name":"n","sortOrder":1}""", """{"id":"p","sortOrder":1}""")) {
            assertThrows(BackupException.NotBackup::class.java) { decodeBackup(v3(bad).toByteArray()) }
        }
    }

    @Test fun brokenTasksStopEverything() {
        val bad = listOf(
            one("title", null),
            one("title", "1"),
            one("title", "abc"),
            one("sortOrder", "\"1\""),
            one("sortOrder", null),
            one("temperature", "\"hot\""),
            one("temperature", "\"SOON\""),
            one("dueDate", "\"2026-02-30\""),
            one("createdAt", "\"yesterday\""),
            one("repeatDays", "128"),
            one("id", "\"\""),
            "1",
        )
        for (item in bad) {
            val e = assertThrows(item, BackupException.BadTask::class.java) { decodeBackup(file(item)) }
            assertEquals(1, e.number)
        }
        val twice = assertThrows(BackupException.BadTask::class.java) {
            decodeBackup(file(one("id", "\"a\"") + "," + one("id", "\"a\"")))
        }
        assertEquals(2, twice.number)
    }

    @Test fun otherFilesAreRejected() {
        val bad = listOf(
            ByteArray(0),
            "メモ".toByteArray(),
            "[]".toByteArray(),
            "{}".toByteArray(),
            file("", head = "other"),
            file("", version = "\"1\""),
            file("", version = "0"),
            file(one("id", "\"a\"")).copyOfRange(0, 80),
            byteArrayOf(0xC3.toByte(), 0x28),
        )
        for (bytes in bad) {
            assertThrows(bytes.decodeToString(), BackupException.NotBackup::class.java) { decodeBackup(bytes) }
        }
    }

    @Test fun newerVersionIsRejected() {
        assertThrows(BackupException.NewerVersion::class.java) { decodeBackup(file("", version = "${BACKUP_VERSION + 1}")) }
    }

    @Test fun version1TemperaturesAreReplaced() {
        val items = listOf("today", "soon", "if_possible", "someday", "idea")
            .joinToString(",") { one("temperature", "\"$it\"").replace("\"id\":\"a\"", "\"id\":\"$it\"") }
        assertEquals(
            listOf(Temperature.HIGH, Temperature.MID, Temperature.LOW, Temperature.SOMEDAY, Temperature.SOMEDAY),
            decodeBackup(file(items)).tasks.map { it.temperature },
        )
        // 版 2 では、前の言葉は読まない
        assertThrows(BackupException.BadTask::class.java) {
            decodeBackup(file(one("temperature", "\"soon\""), version = "2"))
        }
    }

    @Test fun temperatureNamesSurvive() {
        val names = mapOf(Temperature.HIGH to "急ぎ", Temperature.SOMEDAY to "いつか 🐈")
        assertEquals(names, decodeBackup(encodeBackup(emptyList(), at, "0.1.0", names)).temperatureNames)
        assertEquals(emptyMap<Temperature, String>(), roundTrip(emptyList()).temperatureNames)
    }

    @Test fun bomAndUnknownKeysAreAccepted() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + file(one("extra", "true"))
        assertEquals(1, decodeBackup(bytes).tasks.size)
    }

    @Test fun parentsFollowChildrenOnImport() {
        val open = task("a", "- [x] 親\n  - [ ] 子")
        assertEquals("- [ ] 親\n  - [ ] 子", open.settledForImport().note)
        assertEquals(at, open.settledForImport().updatedAt)
        val done = task("b", "- [ ] 親\n  - [x] 子\n")
        assertEquals("- [x] 親\n  - [x] 子\n", done.settledForImport().note)
        // 未完了の子が空の項目だけなら、親はそのまま
        val blank = task("c", "- [x] 親\n  - [ ] ")
        assertEquals(blank, blank.settledForImport())
    }

    @Test fun emptyAndLargeFiles() {
        assertEquals(emptyList<Task>(), roundTrip(emptyList()).tasks)
        val many = (1..5000).map { task("t$it", "- [ ] $it") }
        assertEquals(many, roundTrip(many).tasks)
    }
}
