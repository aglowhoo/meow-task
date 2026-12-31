package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DateWordsTest {
    /** 仕様書の表と同じ、2026/12/30(水) 10:00 */
    private val today = LocalDate.of(2026, 12, 30)
    private val now = LocalTime.of(10, 0)

    private fun day(month: Int, day: Int, year: Int = if (month >= 12) 2026 else 2027) = LocalDate.of(year, month, day)

    private fun read(text: String, date: LocalDate = today) = readDates(text, date, now)

    /** 候補を「種類 値」の形で並べる */
    private fun summary(text: String, date: LocalDate = today) = read(text, date).map { c ->
        when (c.kind) {
            DateKind.REMIND -> "通知 ${c.date} ${c.time}"
            DateKind.REPEAT -> "繰り返し ${repeatLabel(c.repeat!!)}"
            DateKind.START -> "開始 ${c.start}"
            DateKind.DUE -> "期限 ${c.due}"
            DateKind.BOTH -> "開始 ${c.start} 期限 ${c.due}"
        }
    }

    private fun due(date: LocalDate) = "期限 $date"
    private fun start(date: LocalDate) = "開始 $date"

    /** 全部の候補を押したあとのタイトル */
    private fun titleAfter(text: String, vararg kinds: DateKind): String {
        val spans = read(text).filter { it.kind in kinds }.flatMap { it.spans }
        return titleWithout(text, spans)
    }

    @Test
    fun plainDatesOfferDueAndStart() {
        assertEquals(listOf(due(today), start(today)), summary("今日 掃除"))
        assertEquals(listOf(due(day(12, 31)), start(day(12, 31))), summary("明日 掃除"))
        assertEquals(listOf(due(day(1, 1)), start(day(1, 1))), summary("明後日 掃除"))
        assertEquals(listOf(due(day(1, 3)), start(day(1, 3))), summary("4日後 掃除"))
        assertEquals(listOf(due(day(1, 5)), start(day(1, 5))), summary("1/5 掃除"))
        assertEquals(listOf(due(day(1, 5)), start(day(1, 5))), summary("１月５日に掃除"))
        // 過ぎた月日は来年
        assertEquals(due(day(12, 1, 2027)), summary("12/1 掃除").first())
    }

    @Test
    fun untilMeansDueOnly() {
        assertEquals(listOf(due(day(1, 3))), summary("レポート 4日後まで"))
        assertEquals(listOf(due(day(1, 1))), summary("金曜までに提出"))
        assertEquals(listOf(due(day(1, 5))), summary("1/5締切 提出"))
        assertEquals(listOf(due(day(1, 5))), summary("締め切り：1/5 提出"))
        assertEquals(listOf(due(today)), summary("今日中に返信"))
    }

    @Test
    fun sinceMeansStartOnly() {
        assertEquals(listOf(start(day(12, 31))), summary("明日から走る"))
        assertEquals(listOf(start(day(1, 5))), summary("1/5以降に確認"))
    }

    @Test
    fun fromToIsOneCandidate() {
        assertEquals(listOf("開始 2026-12-31 期限 2027-01-01"), summary("明日から金曜まで旅行"))
        // 終わりの曜日は、開始より後で数える
        assertEquals(listOf("開始 2027-01-05 期限 2027-01-08"), summary("1/5から金曜まで出張"))
        assertEquals("旅行", titleAfter("明日から金曜まで旅行", DateKind.BOTH))
    }

    @Test
    fun weekdayMeansTheNextOne() {
        assertEquals(listOf(due(day(1, 1)), start(day(1, 1))), summary("金曜 ゴミ"))
        // 今日がその曜日なら、今日と 1 週間後
        assertEquals(
            listOf(due(today), start(today), due(day(1, 6)), start(day(1, 6))),
            summary("水曜日 会議"),
        )
        // 来週の曜日は、日曜始まりの次の週
        assertEquals(due(day(1, 8)), summary("来週の金曜に会議").first())
    }

    @Test
    fun weeksAndMonths() {
        assertEquals(listOf(start(day(1, 3)), due(day(1, 9))), summary("来週 片づけ"))
        assertEquals(listOf(due(day(1, 2))), summary("週末 片づけ"))
        assertEquals(listOf(due(day(1, 2))), summary("今週中に片づけ"))
        assertEquals(listOf(due(day(12, 31))), summary("月末 支払い"))
        assertEquals(listOf(due(day(12, 31))), summary("今月中に支払い"))
        assertEquals(listOf(due(day(1, 31))), summary("来月末 支払い"))
        // 日曜に打った「週末」は、その週の土曜
        assertEquals(listOf(due(day(1, 9))), summary("週末 片づけ", day(1, 3)))
    }

    @Test
    fun timeAloneIsAReminder() {
        assertEquals(listOf("通知 2026-12-30 21:00"), summary("21:00 薬"))
        // 過ぎていれば明日
        assertEquals(listOf("通知 2026-12-31 09:00"), summary("9時に薬"))
        assertEquals(listOf("通知 2026-12-30 21:30"), summary("午後9時半に薬"))
        assertEquals(listOf("通知 2026-12-30 21:05"), summary("夜9時5分 薬"))
    }

    @Test
    fun dateAndTimeAreSeparate() {
        assertEquals(listOf("通知 2026-12-31 21:00", due(day(12, 31))), summary("明日21:00 歯医者"))
        assertEquals("歯医者", titleAfter("明日21:00 歯医者", DateKind.REMIND))
        // 期限だけ押したら、時刻は文字のまま
        assertEquals("21:00 歯医者", titleAfter("明日21:00 歯医者", DateKind.DUE))
        assertEquals(listOf("通知 2026-12-31 09:00", start(day(12, 31))), summary("明日の9時から会議"))
        // 書いた日付の時刻が過ぎていれば、通知は出さない
        assertEquals(listOf(due(today)), summary("今日9時 会議"))
        // 離れた場所の日付は、1 つだけなら時刻と組にする
        assertEquals("通知 2026-12-31 21:00", summary("明日 歯医者 21:00").first())
    }

    @Test
    fun repeats() {
        assertEquals(listOf("繰り返し 毎日"), summary("毎日 体操"))
        assertEquals(listOf("繰り返し 毎週 月・火・水・木・金"), summary("平日 体操"))
        assertEquals(listOf("繰り返し 毎週 日"), summary("毎週日曜 ゴミ出し"))
        assertEquals(listOf("繰り返し 毎週 日"), summary("毎日曜日 ゴミ出し"))
        assertEquals(listOf("繰り返し 毎週 月・木"), summary("毎週月曜と木曜にゴミ出し"))
        assertEquals(listOf("繰り返し 毎週 月・水・金"), summary("毎週月水金 ジム"))
        assertEquals(listOf("繰り返し 毎月 25日"), summary("毎月25日 支払い"))
        assertEquals("ゴミ出し", titleAfter("毎週日曜 ゴミ出し", DateKind.REPEAT))
        assertEquals("ゴミ出し", titleAfter("毎週月曜と木曜にゴミ出し", DateKind.REPEAT))
        assertEquals(listOf("通知 2026-12-30 21:00", "繰り返し 毎日"), summary("毎日21:00 薬"))
    }

    @Test
    fun wordsThatAreNotDates() {
        listOf(
            "毎日新聞を読む", "日曜大工の道具", "日曜日大工の道具", "明日香に電話", "明日葉を買う", "今日子に連絡",
            "3時間勉強", "牛乳を1/2個使う", "隔週金曜 ゴミ", "毎年1/5 更新", "再来週 掃除", "先週金曜の件",
            "年末の準備", "あす掃除", "きょう掃除", "16:9の画面", "毎週水やり", "毎月第2金曜 会議", "99/99 test",
        ).forEach { assertTrue("$it: ${summary(it)}", summary(it).isEmpty()) }
    }

    @Test
    fun particlesStayWhenTheyStartAWord() {
        assertEquals("にんじんを買う", titleAfter("明日にんじんを買う", DateKind.DUE))
        assertEquals("歯医者", titleAfter("金曜に歯医者", DateKind.DUE))
        assertEquals("会議の資料", titleAfter("明日の会議の資料", DateKind.DUE))
        assertEquals("からあげを作る", titleAfter("明日からあげを作る", DateKind.DUE))
    }

    @Test
    fun choosingDropsWhatCannotGoTogether() {
        val list = read("水曜日 会議")
        val (dueToday, startToday, dueNext, startNext) = list
        assertEquals(setOf(dueNext.key), toggleCandidate(setOf(dueToday.key), dueNext, list))
        assertEquals(emptySet<String>(), toggleCandidate(setOf(dueNext.key), dueNext, list))
        // 期限より後の開始日は選べない
        assertEquals(setOf(startNext.key), toggleCandidate(setOf(dueToday.key), startNext, list))
        assertEquals(setOf(startToday.key, dueNext.key), toggleCandidate(setOf(startToday.key), dueNext, list))
    }

    private val base = Task(id = "a", title = "t", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, sortOrder = 0)

    private fun added(text: String, vararg kinds: DateKind) = base.withDates(
        read(text).filter { it.kind in kinds }, today.atTime(now), "series",
    )

    @Test
    fun chosenDatesGoIntoTheTask() {
        val once = added("明日21:00 歯医者", DateKind.REMIND, DateKind.DUE)
        assertEquals(LocalDateTime.of(2026, 12, 31, 21, 0), once.remindAt)
        assertEquals(day(12, 31), once.dueDate)
        assertEquals(null, once.startDate)

        // 繰り返しは、最初の回もその日から出す
        val weekly = added("毎週日曜 21:00 ゴミ出し", DateKind.REPEAT, DateKind.REMIND)
        assertEquals(day(1, 3), weekly.dueDate)
        assertEquals(day(1, 3), weekly.startDate)
        assertEquals(LocalTime.of(21, 0), weekly.repeatTime)
        assertEquals(null, weekly.remindAt)
        assertEquals("series", weekly.seriesId)

        val daily = added("毎日 体操", DateKind.REPEAT)
        assertEquals(today, daily.dueDate)
        assertEquals(null, daily.startDate)

        val nothing = added("明日 掃除")
        assertEquals(null, nothing.dueDate)
    }
}
