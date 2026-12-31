package com.meowtask.app.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

// 打った言葉から、日付・時刻・繰り返しの候補を読み取る（仕様書 7.4）。画面に依存しない処理で、単体テスト（DateWordsTest）で確かめる。
// 候補は押したものだけ採用するので、ここでは出すだけで、タイトルは変えない

/** 候補の種類。BOTH は「明日から金曜まで」の、開始と期限をまとめたもの */
enum class DateKind { REMIND, REPEAT, START, DUE, BOTH }

/**
 * 読み取った候補 1 つ。spans は、採用したときにタイトルから外す位置。
 * date と time は通知、start と due は開始日と期限
 */
data class DateCandidate(
    val kind: DateKind,
    val spans: List<IntRange>,
    val start: LocalDate? = null,
    val due: LocalDate? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val repeat: Repeat? = null,
) {
    /** 押したかどうかを覚える名前。打ち足して位置がずれても変わらない */
    val key: String
        get() = listOf(kind, start, due, date, time, repeat?.days, repeat?.monthDay).joinToString("|")
}

private const val DAY_CHARS = "月火水木金土日"
private const val DAY = "[月火水木金土日](?:曜日|曜)"
private const val SHORT_DAY = "[月火水木金土日](?:曜日|曜)?"

/** 日付として読む言葉。どれか 1 つの組が当たる */
private val DATE = Regex(
    "(?<rel>今日(?!子(?!供))|明日(?![香葉美菜架奈佳])|明後日)" +
        "|(?<![\\d.])(?<after>\\d{1,3})日後" +
        "|(?<![\\d/.])(?<m>\\d{1,2})/(?<d>\\d{1,2})(?![\\d/])(?!個|本|枚|人|杯|合|量|カップ|サイズ|の[量確割大])" +
        "|(?<![\\d])(?<jm>\\d{1,2})月(?<jd>\\d{1,2})日(?!間)" +
        "|(?<![\\d])(?<em>\\d{1,2})月末" +
        "|(?<monthEnd>来月末|今月末|来月中|今月中|(?<![先毎年来今])月末)" +
        "|(?<nextWeekDay>来週の?(?<nwd>[月火水木金土日])曜日?)" +
        "|(?<nextWeekEnd>来週末|来週中)" +
        "|(?<nextWeek>来週)" +
        "|(?<thisWeekDay>今週の?(?<twd>[月火水木金土日])曜日?)" +
        "|(?<weekEnd>今週末|今週中|(?<![先毎])週末)" +
        "|(?:今度の|次の)?(?<wd>[月火水木金土日])曜日?(?!日?(?:大工|劇場|ロードショー))",
)

/** 扱わない言い方。中の曜日や日付も拾わない */
private val IGNORED = Regex(
    "(?:隔週|再来週|先々週|先週|先月|毎週末|毎月末|毎月第\\d)の?(?:$SHORT_DAY)?" +
        "|毎年の?(?:\\d{1,2}/\\d{1,2}|\\d{1,2}月(?:\\d{1,2}日|末)?|$DAY)?",
)

private val WEEKLY = Regex("毎週の?($SHORT_DAY(?:[・、,と]?$SHORT_DAY)*)(?!大工)")
private val EVERY_WEEKDAY_SHORT = Regex("毎([月火水木金土日])曜日?(?!大工)")
private val WORKDAYS = Regex("(?:毎週の?)?平日")
private val DAILY = Regex("毎日(?!新聞|放送|香)")
private val MONTHLY = Regex("毎月の?(\\d{1,2})日(?!間)")

private val TIME = Regex(
    "(?<![\\d:])(?:(?<![毎])(?<half>午前|午後|朝|夜|夕方))?" +
        "(?<h>[01]?\\d|2[0-3])(?::(?<min>[0-5]\\d)(?![\\d:])|時(?!間|代|限|期|々|点|差|給)(?:(?<han>半)|(?<kmin>[0-5]?\\d)分)?)",
)

/** 日付や時刻のあとに付く言葉 */
private enum class Suffix { NONE, UNTIL, SINCE }

private val UNTIL = Regex("(?:まで(?:に)?|の?(?:締め?切り?|〆切り?))")
private val SINCE = Regex("(?:から(?!あげ|し)|以降)")
private val WITHIN = Regex("中(?=に|の|\\s|、|。|$)に?")
private val DEADLINE_BEFORE = Regex("(?:締め?切り?|〆切り?)(?:は|:)?\\s*$")

private sealed interface DateValue {
    /** 期限にも開始日にもなる日。曜日だけのときは 2 つになることがある */
    data class Days(val dates: List<LocalDate>) : DateValue
    data class Due(val date: LocalDate) : DateValue
    data class Week(val start: LocalDate, val due: LocalDate) : DateValue
}

/** 見つけた日付。span は前後の「締切」「まで」「に」なども含む */
private class Found(val word: IntRange, var span: IntRange, val value: DateValue, var suffix: Suffix)

/** 全角の数字と記号を半角にする。位置がずれないように、1 文字ずつ置き換える */
private fun halfWidth(text: String) = buildString {
    for (ch in text) {
        append(
            when (ch) {
                in '０'..'９' -> '0' + (ch - '０')
                '：' -> ':'
                '／' -> '/'
                '　' -> ' '
                else -> ch
            },
        )
    }
}

private fun MatchResult.group(name: String): String? = (groups as MatchNamedGroupCollection)[name]?.value

private fun weekdayOf(ch: String) = DayOfWeek.of(DAY_CHARS.indexOf(ch) + 1)

/** 週は日曜始まり */
private fun weekStart(date: LocalDate) = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

private fun inWeek(start: LocalDate, day: DayOfWeek) = start.plusDays((day.value % 7).toLong())

/** 月と日から、base 以降のいちばん近い日付。ない日付は null */
private fun monthDayFrom(base: LocalDate, month: Int, day: Int): LocalDate? {
    if (month !in 1..12 || day !in 1..Month.of(month).maxLength()) return null
    // 2/29 は、次のうるう年まで探す
    return (0..8).map { base.year + it }
        .filter { YearMonth.of(it, month).isValidDay(day) }
        .map { LocalDate.of(it, month, day) }
        .firstOrNull { it >= base }
}

private fun dateValue(m: MatchResult, today: LocalDate, base: LocalDate): DateValue? {
    fun days(date: LocalDate?) = date?.let { DateValue.Days(listOf(it)) }
    m.group("rel")?.let {
        return days(today.plusDays(if (it == "今日") 0 else if (it == "明日") 1 else 2))
    }
    m.group("after")?.let { return days(today.plusDays(it.toLong())) }
    m.group("m")?.let { return days(monthDayFrom(base, it.toInt(), m.group("d")!!.toInt())) }
    m.group("jm")?.let { return days(monthDayFrom(base, it.toInt(), m.group("jd")!!.toInt())) }
    m.group("em")?.let {
        val month = it.toInt().takeIf { n -> n in 1..12 } ?: return null
        var found = YearMonth.of(base.year, month).atEndOfMonth()
        if (found < base) found = YearMonth.of(base.year + 1, month).atEndOfMonth()
        return DateValue.Due(found)
    }
    m.group("monthEnd")?.let {
        val month = YearMonth.from(today).plusMonths(if (it.startsWith("来")) 1 else 0)
        return DateValue.Due(month.atEndOfMonth())
    }
    val thisWeek = weekStart(today)
    val nextWeek = thisWeek.plusWeeks(1)
    m.group("nwd")?.let { return days(inWeek(nextWeek, weekdayOf(it))) }
    if (m.group("nextWeekEnd") != null) return DateValue.Due(inWeek(nextWeek, DayOfWeek.SATURDAY))
    if (m.group("nextWeek") != null) return DateValue.Week(nextWeek, inWeek(nextWeek, DayOfWeek.SATURDAY))
    m.group("twd")?.let { return days(inWeek(thisWeek, weekdayOf(it)).takeIf { date -> date >= today }) }
    if (m.group("weekEnd") != null) return DateValue.Due(today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)))
    val day = weekdayOf(m.group("wd") ?: return null)
    val first = base.with(TemporalAdjusters.nextOrSame(day))
    return DateValue.Days(if (first == today) listOf(first, first.plusWeeks(1)) else listOf(first))
}

/** 「に」「の」「は」は、ひらがなが続くとき（にんじん、のり）は言葉の一部とみなして残す */
private fun particleEnd(text: String, from: Int): Int {
    if (from >= text.length || text[from] !in "にのは") return from
    val next = text.getOrNull(from + 1)
    return if (next != null && next in 'ぁ'..'ゖ') from else from + 1
}

/** 後ろに付く言葉を読む。戻り値は、その種類と、そこまでの位置 */
private fun readSuffix(text: String, from: Int, within: Boolean): Pair<Suffix, Int> {
    UNTIL.matchAt(text, from)?.let { return Suffix.UNTIL to particleEnd(text, it.range.last + 1) }
    SINCE.matchAt(text, from)?.let { return Suffix.SINCE to particleEnd(text, it.range.last + 1) }
    if (within) WITHIN.matchAt(text, from)?.let { return Suffix.UNTIL to it.range.last + 1 }
    return Suffix.NONE to particleEnd(text, from)
}

private fun findDates(text: String, today: LocalDate, taken: BooleanArray): List<Found> = buildList {
    for (m in DATE.findAll(text)) {
        if (m.range.any { taken[it] }) continue
        val value = dateValue(m, today, today) ?: continue
        var end = m.range.last + 1
        // 「12/30(水)」の曜日は、日付の一部
        Regex("[(（][月火水木金土日][)）]").matchAt(text, end)?.let { end = it.range.last + 1 }
        var (suffix, suffixEnd) = readSuffix(text, end, within = m.group("rel") != null)
        var start = m.range.first
        DEADLINE_BEFORE.find(text.substring(0, start))?.let {
            start = it.range.first
            suffix = Suffix.UNTIL
        }
        add(Found(m.range, start..<suffixEnd, value, suffix))
    }
}

private fun findRepeats(text: String, taken: BooleanArray): List<DateCandidate> = buildList {
    fun take(m: MatchResult, repeat: Repeat) {
        if (m.range.any { taken[it] }) return
        val end = particleEnd(text, m.range.last + 1)
        for (i in m.range.first..<end) taken[i] = true
        add(DateCandidate(DateKind.REPEAT, listOf(m.range.first..<end), repeat = repeat))
    }
    for (m in MONTHLY.findAll(text)) {
        val day = m.groupValues[1].toInt()
        if (day in 1..31) take(m, Repeat(monthDay = day))
    }
    for (m in WEEKLY.findAll(text)) {
        val words = m.groupValues[1]
        val names = words.replace("曜日", "").replace("曜", "").filter { it in DAY_CHARS }
        // 「毎週水やり」のような 1 文字だけのものは、曜日と読まない
        if ('曜' !in words && names.length < 2) continue
        take(m, Repeat(days = names.fold(0) { days, ch -> days or (1 shl DAY_CHARS.indexOf(ch)) }))
    }
    for (m in WORKDAYS.findAll(text)) take(m, Repeat(days = 31))
    for (m in EVERY_WEEKDAY_SHORT.findAll(text)) take(m, Repeat(days = 1 shl DAY_CHARS.indexOf(m.groupValues[1])))
    for (m in DAILY.findAll(text)) take(m, Repeat(days = EVERY_DAY))
}

private fun timeOf(m: MatchResult): LocalTime {
    var hour = m.group("h")!!.toInt()
    val minute = m.group("min")?.toInt() ?: m.group("kmin")?.toInt() ?: if (m.group("han") != null) 30 else 0
    when (m.group("half")) {
        "午前" -> if (hour == 12) hour = 0
        "午後", "夕方" -> if (hour in 1..11) hour += 12
        // 「夜1時」は夜中の 1 時
        "夜" -> if (hour in 5..11) hour += 12
    }
    return LocalTime.of(hour, minute)
}

/**
 * text から候補を読み取る。today は今日、now は今の時刻。
 * 並びは、通知、繰り返し、日付（打った順）
 */
fun readDates(text: String, today: LocalDate, now: LocalTime): List<DateCandidate> {
    val t = halfWidth(text)
    val taken = BooleanArray(t.length)
    fun free(range: IntRange) = range.none { taken[it] }
    fun claim(range: IntRange) = range.forEach { taken[it] = true }

    for (m in IGNORED.findAll(t)) claim(m.range)
    val repeats = findRepeats(t, taken)
    val found = findDates(t, today, taken)

    // 「明日から金曜まで」は、まとめて 1 つ
    val dates = mutableListOf<DateCandidate>()
    val used = mutableSetOf<Found>()
    found.zipWithNext().forEach { (a, b) ->
        if (a in used || a.suffix != Suffix.SINCE || b.suffix != Suffix.UNTIL) return@forEach
        if (t.substring(a.span.last + 1, maxOf(a.span.last + 1, b.span.first)).isNotBlank()) return@forEach
        val start = (a.value as? DateValue.Days)?.dates?.first() ?: return@forEach
        // 終わりの日は、開始日から数え直す（曜日や月日が開始より前にならないように）
        val match = DATE.matchAt(t, b.word.first) ?: return@forEach
        val due = when (val value = dateValue(match, today, start)) {
            is DateValue.Days -> value.dates.firstOrNull { it >= start }
            is DateValue.Due -> value.date.takeIf { it >= start }
            else -> null
        } ?: return@forEach
        dates += DateCandidate(DateKind.BOTH, listOf(a.span.first..b.span.last), start = start, due = due)
        used += a
        used += b
    }

    // 時刻。すぐ前の日付と組にする
    val times = TIME.findAll(t).filter { free(it.range) }.map { m ->
        val (suffix, end) = readSuffix(t, m.range.last + 1, within = false)
        Triple(m.range.first..<end, timeOf(m), suffix)
    }.toList()
    var remind: DateCandidate? = null
    val withTime = mutableSetOf<Found>()
    for ((span, time, suffix) in times) {
        val before = found.lastOrNull { it.span.last < span.first }
            ?.takeIf { t.substring(it.span.last + 1, span.first).all { ch -> ch == ' ' || ch == '、' } }
        if (before != null) {
            if (before.suffix == Suffix.NONE) before.suffix = suffix
            withTime += before
        }
        if (remind != null) continue
        val date = before ?: found.filter { it.value is DateValue.Days }.singleOrNull()
        val written = when (val value = date?.value) {
            is DateValue.Days -> value.dates
            is DateValue.Due -> listOf(value.date)
            is DateValue.Week -> listOf(value.start)
            null -> emptyList()
        }
        val day = written.firstOrNull { it.atTime(time) > today.atTime(now) }
        // 日付を書いていて、もう過ぎていれば出さない（繰り返しのときは、時刻だけを使う）
        if (written.isNotEmpty() && day == null && repeats.isEmpty()) continue
        val on = day ?: if (time > now) today else today.plusDays(1)
        remind = DateCandidate(DateKind.REMIND, listOfNotNull(date?.span, span), date = on, time = time)
    }

    for (f in found) {
        if (f in used) continue
        val spans = listOf(f.span)
        when (val value = f.value) {
            is DateValue.Due -> dates += DateCandidate(DateKind.DUE, spans, due = value.date)
            is DateValue.Week -> {
                if (f.suffix != Suffix.UNTIL) dates += DateCandidate(DateKind.START, spans, start = value.start)
                if (f.suffix != Suffix.SINCE) dates += DateCandidate(DateKind.DUE, spans, due = value.due)
            }
            is DateValue.Days -> for (date in value.dates) {
                if (f.suffix != Suffix.SINCE) dates += DateCandidate(DateKind.DUE, spans, due = date)
                // 時刻まで書いたときは、「から」がなければ開始日は出さない
                if (f.suffix == Suffix.SINCE || (f.suffix == Suffix.NONE && f !in withTime)) {
                    dates += DateCandidate(DateKind.START, spans, start = date)
                }
            }
        }
    }

    val all = listOfNotNull(remind) + repeats + dates.sortedBy { it.spans.first().first }
    // 同じ候補は 1 つにまとめて、外す位置を合わせる
    return all.groupBy { it.key }.map { (_, same) -> same.first().copy(spans = same.flatMap { it.spans }.distinct()) }
}

/** 候補を押したときの、選んでいるものの組。同時に選べないものは外す */
fun toggleCandidate(chosen: Set<String>, pressed: DateCandidate, candidates: List<DateCandidate>): Set<String> {
    if (pressed.key in chosen) return chosen - pressed.key
    val drop = candidates.filter { other ->
        if (other.key !in chosen) return@filter false
        val start = pressed.start
        val due = pressed.due
        other.kind == pressed.kind ||
            (pressed.kind == DateKind.BOTH && (other.kind == DateKind.START || other.kind == DateKind.DUE)) ||
            (other.kind == DateKind.BOTH && (pressed.kind == DateKind.START || pressed.kind == DateKind.DUE)) ||
            // 期限より後の開始日は選べない
            (start != null && other.due != null && start > other.due) ||
            (due != null && other.start != null && other.start > due)
    }
    return chosen - drop.map { it.key }.toSet() + pressed.key
}

/** 押した候補から決まる、開始日・期限・通知・繰り返し。today と now は追加するときのもの */
fun Task.withDates(chosen: List<DateCandidate>, now: LocalDateTime, newSeriesId: String): Task {
    fun of(kind: DateKind) = chosen.firstOrNull { it.kind == kind }
    val both = of(DateKind.BOTH)
    val start = of(DateKind.START)?.start ?: both?.start
    val due = of(DateKind.DUE)?.due ?: both?.due
    val remind = of(DateKind.REMIND)
    var task = copy(startDate = start, dueDate = due, remindAt = remind?.let { it.date!!.atTime(it.time) })
    val repeat = of(DateKind.REPEAT)?.repeat ?: return task
    // 繰り返しは、通知の時刻だけを持つ
    task = task.withRepeat(repeat, now, newSeriesId)
    // 最初の回も、その日になるまでは「開始前」にする（次の回と同じ）
    if (task.startDate == null) task = task.copy(startDate = task.dueDate?.takeIf { it > now.toLocalDate() })
    return task
}
