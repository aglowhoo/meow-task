package com.meowtask.app.data

/** 共有で受け取った文章を、タイトルの案とチェックリストの欄に分けたもの */
data class Shared(val title: String, val note: String) {
    /** 中身が何も届かなかった */
    val isEmpty get() = title.isEmpty() && note == NEW_CHECKLIST
}

/**
 * 最初の普通の行をタイトルの案に、残りをチェックリストの欄にする。
 * 1 行目がチェック項目なら、本文は削らず、タイトルは空にする。
 * 中身が空で届いても、空の追加の欄を開くので、空の案を返す（Vivaldi の選んだ文字の共有は空で届く）
 */
fun splitShared(text: String, subject: String = ""): Shared {
    // 件名があり本文に含まれていなければ 1 行目にする（ページの名前と URL など。Meow Note と同じ）
    val joined = if (subject.isNotBlank() && !text.contains(subject)) "$subject\n$text" else text
    val lines = joined.replace("\r\n", "\n").split('\n').dropWhile { it.isBlank() }
    if (lines.isEmpty()) return Shared("", NEW_CHECKLIST)
    val hasTitle = findCheckItems(lines.first()).isEmpty()
    // 行の単位で削る（空の項目「- [ ] 」の後ろの空白は残す）
    val body = (if (hasTitle) lines.drop(1) else lines).dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
    return Shared(
        title = if (hasTitle) lines.first().trim() else "",
        note = if (body.isEmpty()) NEW_CHECKLIST
        else settleParents(TextEdit(body.joinToString("\n"), 0), waitOnBlankLine = false).text,
    )
}
