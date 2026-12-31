package com.meowtask.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

// 繰り返しと通知の日時の計算。画面に依存しない処理をここにまとめ、単体テスト（RepeatTest）で確かめる

/** 曜日の組み合わせの全部（毎日） */
const val EVERY_DAY = 127

/** 曜日の割り当て。月=1、火=2、水=4、木=8、金=16、土=32、日=64 */
fun dayBit(date: LocalDate): Int = 1 shl (date.dayOfWeek.value - 1)

/** 繰り返し方。days は曜日の組み合わせ、monthDay は毎月の日（1〜31）。どちらも 0 なら繰り返しなし */
data class Repeat(val days: Int = 0, val monthDay: Int = 0) {
    val isOn get() = days != 0 || monthDay != 0

    /** この日が該当日か */
    fun matches(date: LocalDate): Boolean = when {
        monthDay != 0 -> date == dayIn(YearMonth.from(date))
        else -> days and dayBit(date) != 0
    }

    /** date より後の、次の該当日。繰り返しなしなら null */
    fun next(date: LocalDate): LocalDate? {
        if (!isOn) return null
        if (monthDay != 0) {
            val month = YearMonth.from(date)
            return dayIn(month).takeIf { it > date } ?: dayIn(month.plusMonths(1))
        }
        return (1L..7L).map { date.plusDays(it) }.firstOrNull(::matches)
    }

    /** after より後で upTo 以前の、いちばん新しい該当日。なければ null */
    fun latest(after: LocalDate, upTo: LocalDate): LocalDate? {
        if (!isOn) return null
        val found = if (monthDay != 0) {
            val month = YearMonth.from(upTo)
            dayIn(month).takeIf { it <= upTo } ?: dayIn(month.minusMonths(1))
        } else {
            (0L..6L).map { upTo.minusDays(it) }.firstOrNull(::matches)
        }
        return found?.takeIf { it > after }
    }

    /** その日がない月は、月の末日 */
    private fun dayIn(month: YearMonth): LocalDate = month.atDay(minOf(monthDay, month.lengthOfMonth()))
}

val Task.repeat get() = Repeat(repeatDays, repeatMonthDay)

private const val WEEKDAY_NAMES = "月火水木金土日"

/** 画面で曜日を並べる順（日曜始まり）。値は月=0〜日=6 */
val WEEKDAY_ORDER = listOf(6, 0, 1, 2, 3, 4, 5)

fun weekdayName(index: Int): String = WEEKDAY_NAMES[index].toString()

/** 「毎日」「毎週 日・水」「毎月 31日」。繰り返しなしは null */
fun repeatLabel(repeat: Repeat): String? = when {
    repeat.monthDay != 0 -> "毎月 ${repeat.monthDay}日"
    repeat.days == EVERY_DAY -> "毎日"
    repeat.days != 0 -> "毎週 " + WEEKDAY_ORDER.filter { repeat.days and (1 shl it) != 0 }.joinToString("・", transform = ::weekdayName)
    else -> null
}

/** 「7:00」 */
fun timeLabel(time: LocalTime): String = "%d:%02d".format(time.hour, time.minute)

/** 通知の日時。「今日 21:00」、繰り返しは「毎回 7:00」。通知がなければ null */
fun reminderLabel(task: Task, today: LocalDate): String? {
    if (task.repeat.isOn) return task.repeatTime?.let { "毎回 ${timeLabel(it)}" }
    val at = task.remindAt ?: return null
    return "${dueLabel(at.toLocalDate(), today)} ${timeLabel(at.toLocalTime())}"
}

/**
 * 繰り返しを付ける、変える、外す。
 * 付けるときは期限を次の該当日にする（今の期限が該当日で過ぎていなければ、そのまま）。通知は時刻だけを持つ
 */
fun Task.withRepeat(repeat: Repeat, now: LocalDateTime, newSeriesId: String): Task {
    val today = now.toLocalDate()
    if (!repeat.isOn) {
        if (!this.repeat.isOn) return this
        // 時刻があれば、期限の日のその時刻の通知に戻す（過ぎていれば通知なし）
        val at = repeatTime?.let { dueDate?.atTime(it) }?.takeIf { it > now }
        return copy(repeatDays = 0, repeatMonthDay = 0, repeatTime = null, seriesId = null, remindAt = at)
    }
    val due = dueDate?.takeIf { it >= today && repeat.matches(it) } ?: repeat.next(today.minusDays(1))!!
    return copy(
        repeatDays = repeat.days,
        repeatMonthDay = repeat.monthDay,
        repeatTime = repeatTime ?: remindAt?.toLocalTime(),
        remindAt = null,
        seriesId = seriesId ?: newSeriesId,
        dueDate = due,
        startDate = startDate?.takeIf { it <= due },
    )
}

/** やり残したまま次の該当日が来ていたら、同じ 1 件の日付を進める */
fun Task.rolledForward(today: LocalDate): Task {
    if (closedAt != null) return this
    val due = dueDate ?: return this
    val latest = repeat.latest(after = due, upTo = today) ?: return this
    return copy(dueDate = latest, startDate = startDate?.let { latest })
}

/** 繰り返しのタスクを閉じたときに作る、次の回。繰り返しでなければ null */
fun Task.nextInstance(today: LocalDate, id: String, sortOrder: Long, now: java.time.Instant): Task? {
    if (!repeat.isOn) return null
    val date = repeat.next(maxOf(dueDate ?: today, today)) ?: return null
    return copy(
        id = id,
        note = uncheckAll(note),
        checkOrder = null,
        status = Status.NOT_STARTED,
        startDate = date,
        dueDate = date,
        createdAt = now,
        updatedAt = now,
        closedAt = null,
        closeKind = null,
        sortOrder = sortOrder,
    )
}

/**
 * 次に通知を鳴らす日時。鳴らさないなら null。
 * 一度だけの通知は、過ぎていてもその日時を返す（すぐに鳴らす）。繰り返しは、過ぎた分は鳴らさない
 */
fun Task.nextRing(now: LocalDateTime): LocalDateTime? {
    if (closedAt != null) return null
    if (!repeat.isOn) return remindAt
    val time = repeatTime ?: return null
    var date = dueDate ?: return null
    if (date.atTime(time) > now) return date.atTime(time)
    date = repeat.next(maxOf(date, now.toLocalDate().minusDays(1)))!!
    if (date.atTime(time) <= now) date = repeat.next(date)!!
    return date.atTime(time)
}

/** いま鳴らすべきか（予約の時刻が来たとき）。grace は、予約が少し早く来たときの余裕 */
fun Task.isRinging(now: LocalDateTime): Boolean {
    if (closedAt != null) return false
    val limit = now.plusMinutes(1)
    if (!repeat.isOn) return remindAt != null && remindAt <= limit
    val time = repeatTime ?: return false
    // 繰り返しは、その日の分だけ鳴らす
    return dueDate == now.toLocalDate() && dueDate.atTime(time) <= limit
}

/** 朝のまとめ通知に入れるもの。名前は設定にそのまま保存する */
enum class MorningContent(val label: String) {
    OVERDUE_AND_TODAY("期限が今日と期限切れ"),
    TODAY("期限が今日だけ"),
    WITH_START("開始日が今日のものも足す"),
}

/** 朝のまとめ通知に載せるタスク。期限の近い順、同じ期限なら温度感の高い順 */
fun morningTasks(tasks: List<Task>, content: MorningContent, today: LocalDate): List<Task> = tasks
    .filter { task ->
        val due = task.dueDate
        task.closedAt == null && when (content) {
            MorningContent.OVERDUE_AND_TODAY -> due != null && due <= today
            MorningContent.TODAY -> due == today
            MorningContent.WITH_START -> (due != null && due <= today) || task.startDate == today
        }
    }
    .sortedWith(compareBy<Task> { it.dueDate ?: LocalDate.MAX }.thenBy { it.temperature }.thenBy { it.sortOrder })

/**
 * 画面で直した分だけを、保存されている内容に重ねる。base は直す前に画面が持っていた内容、mine は直したあと、
 * theirs は今の内容。画面を開いている間に、通知などから変わった項目を、古い内容で戻さないようにする
 */
fun mergeEdit(base: Task, mine: Task, theirs: Task): Task {
    fun <T> pick(get: (Task) -> T): T = if (get(mine) != get(base)) get(mine) else get(theirs)
    return Task(
        id = theirs.id,
        title = pick { it.title },
        note = pick { it.note },
        checkOrder = pick { it.checkOrder },
        temperature = pick { it.temperature },
        status = pick { it.status },
        startDate = pick { it.startDate },
        dueDate = pick { it.dueDate },
        createdAt = theirs.createdAt,
        updatedAt = pick { it.updatedAt },
        closedAt = pick { it.closedAt },
        closeKind = pick { it.closeKind },
        sortOrder = pick { it.sortOrder },
        remindAt = pick { it.remindAt },
        seriesId = pick { it.seriesId },
        repeatDays = pick { it.repeatDays },
        repeatTime = pick { it.repeatTime },
        projectId = pick { it.projectId },
        repeatMonthDay = pick { it.repeatMonthDay },
    )
}
