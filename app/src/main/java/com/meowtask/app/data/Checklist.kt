package com.meowtask.app.data

/*
 * チェックリスト。「- [ ] 」「- [x] 」で始まる行をチェック項目として扱う（保存はただのテキストのまま）。
 * Meow Note から写し、どの操作のあとでも親を子に合わせる処理（settleParents）を足した。
 * Meow Note と違い、チェックしても行は動かさない
 * 画面に依存しない処理をここにまとめ、単体テスト（ChecklistTest）で確かめる
 */

private const val OPEN = "- [ ] "
private const val DONE = "- [x] "

/** 空の項目 1 つ。新しいタスクのチェックリストの始まり */
const val NEW_CHECKLIST = OPEN
private val ITEM = Regex("^([ 　]*)- \\[([ xX])] (.*)$", RegexOption.DOT_MATCHES_ALL)

/** いちばん深い段（0 から数える）。これより深く書かれた項目も、この段として扱う */
const val MAX_LEVEL = 2

/** 1 行。行頭の空白・記法・残りの文字に分けたもの。marker が空なら普通の行 */
private data class Row(val indent: String, val marker: String, val content: String) {
    val isItem get() = marker.isNotEmpty()
    val done get() = isItem && marker != OPEN
    val prefix get() = indent.length + marker.length
    val length get() = prefix + content.length
    val text get() = indent + marker + content

    /** 半角スペース 2 つか、全角スペース 1 つで 1 段 */
    val level: Int
        get() {
            val raw = indent.count { it == ' ' } / 2 + indent.count { it == '　' }
            return if (isItem) minOf(raw, MAX_LEVEL) else raw
        }
}

private fun parseRow(line: String): Row {
    val m = ITEM.find(line)
    if (m != null) {
        val (indent, mark, content) = m.destructured
        return Row(indent, if (mark == " ") OPEN else DONE, content)
    }
    val indent = line.takeWhile { it == ' ' || it == '　' }
    return Row(indent, "", line.substring(indent.length))
}

private fun rowsOf(text: String) = text.split('\n').map(::parseRow)

/** チェックを全部外す（繰り返しの次の回に写すとき） */
fun uncheckAll(text: String): String = rowsOf(text).joinToString("\n") { if (it.done) it.copy(marker = OPEN).text else it.text }

/** 本文の中のチェック項目の位置。contentStart が項目の文字の始まり */
data class CheckItem(val row: Int, val start: Int, val contentStart: Int, val end: Int, val level: Int, val done: Boolean)

fun findCheckItems(text: String): List<CheckItem> {
    var start = 0
    return buildList {
        rowsOf(text).forEachIndexed { i, r ->
            if (r.isItem) add(CheckItem(i, start, start + r.prefix, start + r.length, r.level, r.done))
            start += r.length + 1
        }
    }
}

/** 違いがチェックの切り替えだけか。更新日時を変えるかどうかの判断に使う */
fun differsOnlyInChecks(a: String, b: String): Boolean {
    fun key(text: String) = rowsOf(text).map { if (it.isItem) it.copy(marker = OPEN).text else it.text }
    return a != b && key(a) == key(b)
}

/** 入力欄の中身とカーソル（選んでいるときは start と end が違う。後ろから選ぶと start のほうが大きい） */
data class TextEdit(val text: String, val start: Int, val end: Int = start) {
    val collapsed get() = start == end
    val min get() = minOf(start, end)
    val max get() = maxOf(start, end)
}

// ---- 入力 ----

/** キーボードなどからの変更に、チェック項目のための調整を加える */
fun adjustInput(old: TextEdit, new: TextEdit): TextEdit =
    snapCursor(continueItem(old, new) ?: removeMarker(old, new) ?: leaveMarker(old, new) ?: new)

/** 項目の行で改行したら次の行も項目にする。空の項目なら普通の行に戻す */
private fun continueItem(old: TextEdit, new: TextEdit): TextEdit? {
    if (!new.collapsed || new.end != old.min + 1) return null
    if (new.text != old.text.replaceRange(old.min, old.max, "\n")) return null
    val start = lineStart(old.text, old.min)
    val end = lineEnd(old.text, old.min)
    val row = parseRow(old.text.substring(start, end))
    if (!row.isItem || old.min < start + row.prefix) return null
    if (old.collapsed && row.content.isBlank()) return TextEdit(old.text.removeRange(start, end), start)
    val prefix = row.indent + OPEN
    return TextEdit(new.text.replaceRange(new.end, new.end, prefix), new.end + prefix.length)
}

/** チェックボックスのすぐ後ろで消したら、記法をまとめて消す */
private fun removeMarker(old: TextEdit, new: TextEdit): TextEdit? {
    if (!old.collapsed || !new.collapsed || new.end >= old.end) return null
    if (new.text != old.text.removeRange(new.end, old.end)) return null
    val start = lineStart(old.text, old.end)
    val row = parseRow(old.text.substring(start, lineEnd(old.text, old.end)))
    if (!row.isItem || old.end != start + row.prefix || new.end < start) return null
    val marker = start + row.indent.length
    return TextEdit(old.text.removeRange(marker, old.end), marker)
}

/** 項目の先頭からカーソルを左へ動かしたら、前の行の終わりへ移る */
private fun leaveMarker(old: TextEdit, new: TextEdit): TextEdit? {
    if (old.text != new.text || !old.collapsed || !new.collapsed || new.end != old.end - 1) return null
    val start = lineStart(old.text, old.end)
    val row = parseRow(old.text.substring(start, lineEnd(old.text, old.end)))
    if (!row.isItem || old.end != start + row.prefix || start == 0) return null
    return TextEdit(old.text, start - 1)
}

/** カーソルが記法の途中に入らないようにする。範囲を選んでいるときは、記法をまるごと含める */
fun snapCursor(edit: TextEdit): TextEdit {
    fun prefixAt(offset: Int): IntRange? {
        val start = lineStart(edit.text, offset)
        val row = parseRow(edit.text.substring(start, lineEnd(edit.text, offset)))
        return if (row.isItem && offset < start + row.prefix) start..start + row.prefix else null
    }
    if (edit.collapsed) return prefixAt(edit.end)?.let { TextEdit(edit.text, it.last) } ?: edit
    val min = prefixAt(edit.min)?.first ?: edit.min
    val max = prefixAt(edit.max)?.let { if (edit.max == it.first) it.first else it.last } ?: edit.max
    return if (edit.start <= edit.end) TextEdit(edit.text, min, max) else TextEdit(edit.text, max, min)
}

private fun lineStart(text: String, offset: Int) = if (offset == 0) 0 else text.lastIndexOf('\n', offset - 1) + 1

private fun lineEnd(text: String, offset: Int) = text.indexOf('\n', offset).let { if (it < 0) text.length else it }

// ---- ボタンとタップ ----

/**
 * row 行目の項目の完了 / 未完了を、子孫ごと切り替える。
 * 子がすべて完了になったら親も完了にし、完了した親の子を外したら親も外す（ほかの子はそのまま）
 */
fun toggleCheck(edit: TextEdit, row: Int): TextEdit {
    val rows = rowsOf(edit.text)
    val done = !(rows.getOrNull(row)?.takeIf { it.isItem } ?: return edit).done
    val new = rows.toMutableList()
    for (i in row..treeEnd(rows, row)) new[i] = rows[i].marked(done)
    for (parent in ancestorsOf(rows, row)) {
        val children = new.subList(parent + 1, treeEnd(rows, parent) + 1)
        if (new[parent].done == done || (done && !children.all { it.done })) break
        new[parent] = new[parent].marked(done)
    }
    // 記号の長さは同じなので、カーソルの位置は変わらない
    return edit.copy(text = new.joinToString("\n") { it.text })
}

/**
 * 親の完了 / 未完了を子に合わせる。チェックボックスを押す以外の操作（改行、ボタン、削除、貼り付けなど）のあとに呼ぶ。
 * 中身を消している途中の空の行は、まとまりを一時的に分けるので、カーソルがそこにある間は待つ（waitOnBlankLine）
 */
fun settleParents(edit: TextEdit, waitOnBlankLine: Boolean = true): TextEdit {
    val rows = rowsOf(edit.text)
    val cursor = rows[edit.text.substring(0, edit.end).count { it == '\n' }]
    if (waitOnBlankLine && !cursor.isItem && cursor.content.isEmpty()) return edit
    val new = rows.toMutableList()
    // 下の行から直すと、深い親の結果が上の親にも伝わる
    for (i in new.indices.reversed()) {
        if (new[i].isItem) wantsDone(new, i)?.let { new[i] = new[i].marked(it) }
    }
    return if (new == rows) edit else edit.copy(text = new.joinToString("\n") { it.text })
}

/**
 * 子から見て、親がどうあるべきか。子がないか、未完了の子が中身の空の項目だけなら null（いまのまま）。
 * 空の項目を数えないのは、改行しただけや、書き直すために文字を消しただけで、親の印がちらつかないようにするため
 */
private fun wantsDone(rows: List<Row>, row: Int): Boolean? {
    val children = rows.subList(row + 1, treeEnd(rows, row) + 1)
    val open = children.filterNot { it.done }
    return when {
        children.isEmpty() -> null
        open.isEmpty() -> true
        open.any { it.content.isNotBlank() } -> false
        else -> null
    }
}

private fun Row.marked(done: Boolean) = copy(marker = if (done) DONE else OPEN)

/** row 行目の項目の親、その親、… の行番号 */
private fun ancestorsOf(rows: List<Row>, row: Int): List<Int> = buildList {
    var level = rows[row].level
    for (i in row - 1 downTo 0) {
        if (!rows[i].isItem) break
        if (rows[i].level < level) {
            add(i)
            level = rows[i].level
        }
    }
}

/** 選んでいる行が、すべてチェック項目か */
fun isItemSelected(edit: TextEdit): Boolean {
    val rows = rowsOf(edit.text)
    return selectedRows(edit, rows).all { rows[it].isItem }
}

/** 選んでいる行を項目にする。すべて項目なら普通の行に戻す */
fun toggleItem(edit: TextEdit): TextEdit {
    val rows = rowsOf(edit.text)
    val targets = selectedRows(edit, rows)
    val marker = if (isItemSelected(edit)) "" else OPEN
    return rebuild(edit, rows, rows.mapIndexed { i, r ->
        if (i in targets && r.isItem == marker.isEmpty()) r.copy(marker = marker) else r
    })
}

/** 段を上げる（by = -1）/ 下げる（by = 1）。できないときは null */
fun shiftLevel(edit: TextEdit, by: Int): TextEdit? {
    val rows = rowsOf(edit.text)
    val selected = selectedRows(edit, rows)
    val targets = selected.singleOrNull()?.takeIf { rows[it].isItem }?.let { (it..treeEnd(rows, it)).toList() } ?: selected
    if (targets.isEmpty()) return null
    val shifted = rows.toMutableList()
    for (i in targets) {
        val level = rows[i].level + by
        if (level < 0 || (by > 0 && level > MAX_LEVEL)) return null
        // 項目は、1 つ上の項目より 2 段以上深くできない
        if (by > 0 && rows[i].isItem) {
            val above = shifted.getOrNull(i - 1)?.takeIf { it.isItem }?.level ?: -1
            if (level > above + 1) return null
        }
        shifted[i] = rows[i].copy(indent = "  ".repeat(level))
    }
    return rebuild(edit, rows, shifted)
}

/** row 行目の項目の子孫の、最後の行 */
private fun treeEnd(rows: List<Row>, row: Int): Int {
    var end = row
    while (end + 1 < rows.size && rows[end + 1].isItem && rows[end + 1].level > rows[row].level) end++
    return end
}

/** カーソルのある行。複数行を選んでいるときは、空の行を除いた全部 */
private fun selectedRows(edit: TextEdit, rows: List<Row>): List<Int> {
    val first = edit.text.substring(0, edit.min).count { it == '\n' }
    val last = edit.text.substring(0, edit.max).count { it == '\n' }
    return if (first == last) listOf(first) else (first..last).filter { rows[it].text.isNotBlank() }
}

/** 行頭の書き換えを本文に反映し、カーソルを同じ文字の所に保つ */
private fun rebuild(edit: TextEdit, old: List<Row>, new: List<Row>): TextEdit {
    fun move(offset: Int): Int {
        val row = edit.text.substring(0, offset).count { it == '\n' }
        val column = offset - lineStart(edit.text, offset)
        val newColumn = if (column >= old[row].prefix) new[row].prefix + column - old[row].prefix else minOf(column, new[row].prefix)
        return new.take(row).sumOf { it.length + 1 } + newColumn
    }
    return snapCursor(TextEdit(new.joinToString("\n") { it.text }, move(edit.start), move(edit.end)))
}
