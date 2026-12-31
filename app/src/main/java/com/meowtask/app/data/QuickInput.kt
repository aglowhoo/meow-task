package com.meowtask.app.data

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// 追加欄に打った文字の読み取り。「#」のプロジェクト指定（仕様書 7.3）と、日付の候補（DateWords.kt）を合わせて、
// タイトルと追加するタスクを組み立てる。画面に依存しない処理で、単体テスト（QuickInputTest）で確かめる

/** 「#」の読み取り */
data class TagRead(
    /** 名前が全部一致したプロジェクトと、その「#名前」の位置。いくつもあれば最後の 1 つ */
    val match: Project? = null,
    val matchSpan: IntRange? = null,
    /** 打ちかけの「#」から終わりまで。候補を出さないときは null */
    val typing: IntRange? = null,
    val suggestions: List<Project> = emptyList(),
    /** 「＋「X」を作る」の X。出さないときは null */
    val newName: String? = null,
)

private fun isHash(ch: Char) = ch == '#' || ch == '＃'

/** 直前が半角英数か / の「#」は、指定ではない（C#、URL） */
private fun isTagStart(text: String, at: Int): Boolean {
    if (!isHash(text[at])) return false
    val before = text.getOrNull(at - 1) ?: return true
    return !(before in 'a'..'z' || before in 'A'..'Z' || before in '0'..'9' || before == '/')
}

/** 大文字小文字、全角半角、ひらがなとカタカナは区別しない */
private fun fold(name: String) = foldKana(Normalizer.normalize(name, Normalizer.Form.NFKC)).lowercase()

/** 同じ名前のプロジェクト。全角と半角、ひらがなとカタカナ、英字の大小は区別しない（「#」と同じ） */
fun List<Project>.sameName(name: String): Project? = fold(name).let { key -> firstOrNull { fold(it.name) == key } }

fun readTag(text: String, projects: List<Project>): TagRead {
    val starts = text.indices.filter { isTagStart(text, it) }
    val names = projects.associateBy { fold(it.name) }

    fun matchAt(start: Int): Pair<Project, IntRange>? = (text.length downTo start + 2).firstNotNullOfOrNull { end ->
        val closed = end == text.length || text[end].isWhitespace() || isHash(text[end])
        if (!closed) return@firstNotNullOfOrNull null
        names[fold(text.substring(start + 1, end))]?.let { it to start..<end }
    }

    val found = starts.asReversed().firstNotNullOfOrNull(::matchAt)
    var read = TagRead(match = found?.first, matchSpan = found?.second)
    val last = starts.lastOrNull()?.takeIf { matchAt(it) == null } ?: return read
    val typed = text.substring(last + 1)
    val key = fold(typed)
    val spaced = typed.any { it.isWhitespace() }
    // 空白を打ったら打ち終わり。ただし、空白の入った名前を打っている途中は、候補を出し続ける
    if (spaced && projects.none { fold(it.name).startsWith(key) }) return read
    val suggestions = projects.filter { fold(it.name).contains(key) }
    val newName = cleanProjectName(typed).takeIf { it.isNotEmpty() && !spaced && typed.none(::isHash) && fold(it) !in names }
    read = read.copy(typing = last..<text.length, suggestions = suggestions, newName = newName)
    return read
}

private val EDGES = charArrayOf(' ', '　', '、', ',', '・')

/** spans を外したタイトル。外した所の前後に空白があれば、1 つだけ残す */
fun titleWithout(text: String, spans: List<IntRange>): String {
    if (spans.isEmpty()) return text.trim()
    val removed = BooleanArray(text.length)
    spans.forEach { span -> span.forEach { if (it in text.indices) removed[it] = true } }
    val result = StringBuilder()
    var gap = false
    var space = false
    for ((i, ch) in text.withIndex()) {
        when {
            removed[i] -> gap = true
            gap && ch.isWhitespace() -> space = true
            else -> {
                if (gap) {
                    if (result.isNotEmpty() && (space || result.last().isWhitespace())) {
                        while (result.isNotEmpty() && result.last().isWhitespace()) result.setLength(result.length - 1)
                        result.append(' ')
                    }
                    gap = false
                    space = false
                }
                result.append(ch)
            }
        }
    }
    return result.toString().trim(*EDGES).trim()
}

/** 追加欄の今の中身を読み取った結果 */
data class QuickRead(
    val tag: TagRead,
    val candidates: List<DateCandidate>,
    /** 押してある候補 */
    val chosen: List<DateCandidate>,
    /** 押した候補と「#名前」を外したタイトル */
    val title: String,
    /** 欄の中で色を付ける位置 */
    val highlights: List<IntRange>,
)

fun readInput(text: String, chosen: Set<String>, projects: List<Project>, today: LocalDate, now: LocalTime): QuickRead {
    val tag = readTag(text, projects)
    val tags = listOfNotNull(tag.matchSpan, tag.typing)
    // プロジェクトの名前の中の「週末」などは、日付と読まない
    val rest = StringBuilder(text).apply { tags.forEach { span -> span.forEach { setCharAt(it, '#') } } }.toString()
    val candidates = readDates(rest, today, now)
    val picked = candidates.filter { it.key in chosen }
    return QuickRead(
        tag = tag,
        candidates = candidates,
        chosen = picked,
        title = titleWithout(text, listOfNotNull(tag.matchSpan) + picked.flatMap { it.spans }),
        highlights = tags + candidates.flatMap { it.spans },
    )
}

/**
 * 追加するタスク。タイトルが空なら null。
 * projectId は「#」がないときの入り先。並べる順は、書くときに決まる
 */
fun QuickRead.toTask(
    id: String,
    projectId: String?,
    temperature: Temperature,
    now: LocalDateTime,
    newSeriesId: String,
    note: String = NEW_CHECKLIST,
): Task? {
    if (title.isEmpty()) return null
    val created = Instant.now()
    return Task(
        id = id, title = title, note = note, temperature = temperature,
        createdAt = created, updatedAt = created, sortOrder = 0, projectId = tag.match?.id ?: projectId,
    ).withDates(chosen, now, newSeriesId)
}
