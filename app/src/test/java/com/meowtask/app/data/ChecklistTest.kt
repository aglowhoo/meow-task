package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「|」をカーソル、「<」「>」を選んでいる範囲の始まりと終わりとして書く */
class ChecklistTest {
    private fun at(s: String): TextEdit =
        if ('|' in s) TextEdit(s.replace("|", ""), s.indexOf('|'))
        else TextEdit(s.replace("<", "").replace(">", ""), s.indexOf('<'), s.indexOf('>') - 1)

    private fun show(e: TextEdit): String =
        if (e.collapsed) StringBuilder(e.text).insert(e.end, "|").toString()
        else StringBuilder(e.text).insert(e.max, ">").insert(e.min, "<").toString()

    private fun type(before: String, s: String): String {
        val old = at(before)
        return show(adjustInput(old, TextEdit(old.text.replaceRange(old.min, old.max, s), old.min + s.length)))
    }

    private fun backspace(before: String, count: Int = 1): String {
        val old = at(before)
        return show(adjustInput(old, TextEdit(old.text.removeRange(old.end - count, old.end), old.end - count)))
    }

    private fun moveCursor(before: String, after: String) = show(adjustInput(at(before), at(after)))

    private fun check(text: String, row: Int) = toggleCheck(TextEdit(text, 0), row).text

    /** 名前の項目を順に切り替える */
    private fun tap(text: String, vararg names: String) = names.fold(TextEdit(text, 0)) { now, name ->
        toggleCheck(now, now.text.split('\n').indexOfFirst { it.endsWith("] $name") })
    }.text

    private val shopping = """
        今週の買い物
        - [ ] 牛乳
        - [ ] 卵
        - [ ] 洗剤
          - [ ] 詰め替え用
          - [ ] 本体が空なら本体も
        メモ: 洗剤はドラッグストアのほうが安い
    """.trimIndent()

    // ---- 読み取り ----

    @Test fun findsItemsAndLevels() {
        val items = findCheckItems("a\n- [ ] b\n  - [x] c\n　　- [X] d\n          - [ ] e\n-[ ] f\n- [ ]")
        assertEquals(listOf(1, 2, 3, 4), items.map { it.row })
        assertEquals(listOf(0, 1, 2, 2), items.map { it.level })
        assertEquals(listOf(false, true, true, false), items.map { it.done })
        assertEquals(CheckItem(1, 2, 8, 9, 0, false), items[0])
    }

    // ---- どの操作のあとでも親を子に合わせる（仕様書 5.1） ----

    private fun checked(text: String, vararg names: String) = TextEdit(tap(text, *names), 0)

    private fun TextEdit.cursorAfter(name: String) = TextEdit(text, text.indexOf(name) + name.length)

    // 打つ・消すは、入力欄と同じく adjustInput のあとで親を合わせる
    private fun TextEdit.input(s: String) =
        settleParents(adjustInput(this, TextEdit(text.replaceRange(min, max, s), min + s.length)))

    private fun TextEdit.delete() =
        settleParents(adjustInput(this, TextEdit(text.removeRange(end - 1, end), end - 1)))

    private val pq = "- [ ] p\n  - [ ] a\n- [ ] q"

    @Test fun typingInNewChildUnchecksParent() {
        val done = checked(pq, "a")
        assertEquals("- [x] p\n  - [x] a\n- [ ] q", done.text)
        val entered = done.cursorAfter("a").input("\n")
        // 改行しただけでは外さない
        assertEquals("- [x] p\n  - [x] a\n  - [ ] |\n- [ ] q", show(entered))
        assertEquals("- [ ] p\n  - [x] a\n  - [ ] b|\n- [ ] q", show(entered.input("b")))
    }

    @Test fun remakingChildUnchecksParent() {
        val done = checked("- [ ] p\n  - [ ] a\n  - [ ] b\n- [ ] q", "a", "b").cursorAfter("b")
        val off = settleParents(toggleItem(done))
        assertEquals("- [x] p\n  - [x] a\n  b|\n- [ ] q", show(off))
        assertEquals("- [ ] p\n  - [x] a\n  - [ ] b|\n- [ ] q", show(settleParents(toggleItem(off))))
    }

    @Test fun indentingOpenItemUnchecksParent() {
        val indented = shiftLevel(at("- [x] p\n  - [x] a\n- [ ] n|"), 1)!!
        assertEquals("- [ ] p\n  - [x] a\n  - [ ] n|", show(settleParents(indented)))
    }

    @Test fun deletingLastOpenChildChecksParent() {
        var e = at("- [ ] p\n  - [x] a\n  - [ ] b|\n- [ ] q").delete()
        // 中身が空になっただけでは付けない
        assertEquals("- [ ] p\n  - [x] a\n  - [ ] |\n- [ ] q", show(e))
        // 箱、字下げの 2 文字、改行の順に消して、行を詰めたところで付く
        repeat(4) { e = e.delete() }
        assertEquals("- [x] p\n  - [x] a|\n- [ ] q", show(e))
    }

    @Test fun emptyNewlineTwiceKeepsParentDone() {
        val e = checked(pq, "a").cursorAfter("a").input("\n").input("\n")
        assertEquals("- [x] p\n  - [x] a\n|\n- [ ] q", show(e))
    }

    @Test fun blankCursorLineWaitsUntilClosed() {
        val edit = at("- [ ] p\n  - [x] a\n|")
        assertEquals("- [ ] p\n  - [x] a\n|", show(settleParents(edit)))
        assertEquals("- [x] p\n  - [x] a\n|", show(settleParents(edit, waitOnBlankLine = false)))
    }

    @Test fun openGrandchildUnchecksAllAncestors() = assertEquals(
        "- [ ] p\n  - [ ] a\n    - [ ] b|",
        show(settleParents(at("- [x] p\n  - [x] a\n    - [ ] b|"))),
    )

    // ---- 入力 ----

    @Test fun enterContinuesItem() = assertEquals("- [ ] 牛乳\n- [ ] |", type("- [ ] 牛乳|", "\n"))
    @Test fun enterKeepsLevelAndUnchecks() = assertEquals("　- [x] 牛乳\n　- [ ] |\nb", type("　- [x] 牛乳|\nb", "\n"))
    @Test fun enterSplitsItem() = assertEquals("- [ ] 牛\n- [ ] |乳", type("- [ ] 牛|乳", "\n"))
    @Test fun enterOnEmptyItemEndsList() = assertEquals("- [ ] a\n|\nb", type("- [ ] a\n  - [ ] |\nb", "\n"))
    @Test fun enterOnPlainLine() = assertEquals("a\n|\n- [ ] b", type("a|\n- [ ] b", "\n"))
    @Test fun enterReplacesSelection() = assertEquals("- [ ] a\n- [ ] |d", type("- [ ] a<bc>d", "\n"))
    @Test fun pasteIsLeftAlone() = assertEquals("- [ ] ax\ny\n|", type("- [ ] a|", "x\ny\n"))
    @Test fun typingMarkerMakesItem() = assertEquals("- [ ] |a", type("- [ ]|a", " "))

    @Test fun backspaceRemovesWholeMarker() = assertEquals("a\n|牛乳", backspace("a\n- [x] |牛乳"))
    @Test fun backspaceKeepsIndent() = assertEquals("  |牛乳", backspace("  - [ ] |牛乳"))
    @Test fun backspaceWordRemovesWholeMarker() = assertEquals("|牛乳", backspace("- [ ] |牛乳", 2))
    @Test fun backspaceInContent() = assertEquals("- [ ] |乳", backspace("- [ ] 牛|乳"))
    @Test fun backspaceAfterItemJoins() = assertEquals("- [ ] a|b", backspace("- [ ] a\n|b"))

    @Test fun cursorSkipsMarker() = assertEquals("a\n- [ ] |b", moveCursor("|a\n- [ ] b", "a\n- |[ ] b"))
    @Test fun cursorLeavesMarkerToTheLeft() = assertEquals("a|\n- [ ] b", moveCursor("a\n- [ ] |b", "a\n- [ ]| b"))
    @Test fun cursorStaysAtFirstItem() = assertEquals("- [ ] |b", moveCursor("- [ ] |b", "- [ ]| b"))
    @Test fun selectAllKeepsMarker() = assertEquals("<- [ ] b>", moveCursor("- [ ] b|", "<- [ ] b>"))
    @Test fun selectionTakesWholeMarker() = assertEquals("<- [ ] a\n- [ ] >b", moveCursor("|- [ ] a\n- [ ] b", "- <[ ] a\n- [> ] b"))

    // ---- チェック（行は動かさない） ----

    @Test fun checkedItemStaysInPlace() =
        assertEquals(shopping.replace("- [ ] 牛乳", "- [x] 牛乳"), check(shopping, 1))

    @Test fun parentSwitchesAllDescendants() {
        val open = "- [ ] a\n  - [ ] b\n    - [ ] c\n  - [ ] d\n- [ ] e"
        val done = "- [x] a\n  - [x] b\n    - [x] c\n  - [x] d\n- [ ] e"
        assertEquals(done, tap(open, "a"))
        assertEquals(open, tap(open, "a", "a"))
    }

    @Test fun lastChildSwitchesParent() {
        val open = "- [ ] a\n  - [ ] b\n  - [ ] c\n- [ ] d"
        assertEquals("- [ ] a\n  - [x] b\n  - [ ] c\n- [ ] d", tap(open, "b"))
        assertEquals("- [x] a\n  - [x] b\n  - [x] c\n- [ ] d", tap(open, "b", "c"))
        // 付け間違えた子を外すと、親だけ外れる
        assertEquals(tap(open, "b"), tap(open, "b", "c", "c"))
    }

    @Test fun grandchildSwitchesAllAncestors() {
        val open = "- [ ] a\n  - [ ] b\n    - [ ] c\n- [ ] d"
        assertEquals("- [x] a\n  - [x] b\n    - [x] c\n- [ ] d", tap(open, "c"))
        assertEquals(open, tap(open, "c", "c"))
        // 途中の親にまだ終わっていない子があれば、そこで止まる
        val more = "- [ ] a\n  - [ ] b\n    - [ ] c\n  - [ ] e\n- [ ] d"
        assertEquals("- [ ] a\n  - [x] b\n    - [x] c\n  - [ ] e\n- [ ] d", tap(more, "c"))
    }

    @Test fun checkPlainLineDoesNothing() = assertEquals("a", check("a", 0))

    @Test fun checkKeepsCursor() =
        assertEquals("- [x] a|b\n- [ ] cd", show(toggleCheck(at("- [ ] a|b\n- [ ] cd"), 0)))

    @Test fun onlyChecksDiffer() {
        assertTrue(differsOnlyInChecks(shopping, check(shopping, 1)))
        assertTrue(differsOnlyInChecks("- [X] a", "- [ ] a"))
        assertFalse(differsOnlyInChecks(shopping, shopping))
        assertFalse(differsOnlyInChecks("- [ ] a", "- [x] b"))
        assertFalse(differsOnlyInChecks("a", "- [ ] a"))
        assertFalse(differsOnlyInChecks("- [ ] a\n- [ ] b", "- [ ] b\n- [x] a"))
    }

    // ---- 新しいタスク ----

    @Test fun newChecklistIsOneEmptyItem() {
        val start = snapCursor(TextEdit(NEW_CHECKLIST, 0))
        assertEquals("- [ ] |", show(start))
        assertEquals("- [ ] a|", show(start.input("a")))
    }

    // ---- ボタン ----

    @Test fun makeItem() = assertEquals("- [ ] 牛|乳", show(toggleItem(at("牛|乳"))))
    @Test fun makeItemOnBlankLine() = assertEquals("a\n- [ ] |", show(toggleItem(at("a\n|"))))
    @Test fun makeItemKeepsIndent() = assertEquals("  - [ ] |a", show(toggleItem(at("  |a"))))
    @Test fun unmakeItem() = assertEquals("牛|乳", show(toggleItem(at("- [x] 牛|乳"))))
    @Test fun makeItemsFromSelection() =
        assertEquals("- [ ] <a\n\n- [x] b\n- [ ] c>", show(toggleItem(at("<a\n\n- [x] b\nc>"))))

    private fun shift(before: String, by: Int) = shiftLevel(at(before), by)?.let(::show)

    @Test fun indentItem() = assertEquals("- [ ] a\n  - [ ] b|", shift("- [ ] a\n- [ ] b|", 1))
    @Test fun indentMovesChildren() =
        assertEquals("- [ ] a\n  - [ ] b|\n    - [ ] c\n- [ ] d", shift("- [ ] a\n- [ ] b|\n  - [ ] c\n- [ ] d", 1))
    @Test fun cannotIndentFirstItem() = assertNull(shift("a\n- [ ] b|", 1))
    @Test fun cannotIndentTwoDeeper() = assertNull(shift("- [ ] a\n  - [ ] b|", 1))
    @Test fun cannotIndentChildrenPastMax() =
        assertNull(shift("- [ ] a\n- [ ] b|\n  - [ ] c\n    - [ ] d", 1))
    @Test fun outdentMovesChildren() =
        assertEquals("- [ ] a\n- [ ] b|\n  - [ ] c", shift("- [ ] a\n  - [ ] b|\n    - [ ] c", -1))
    @Test fun cannotOutdentTop() = assertNull(shift("- [ ] a|", -1))
    @Test fun outdentNormalizesFullWidth() = assertEquals("  - [ ] a|", shift("　　- [ ] a|", -1))
    @Test fun shiftPlainLine() {
        assertEquals("  a|", shift("a|", 1))
        assertEquals("|a", shift("  |a", -1))
        assertNull(shift("    a|", 1))
    }
    @Test fun shiftSelection() =
        assertEquals("- [ ] a\n  - [ ] <b\n  - [ ] c>\n- [ ] d", shift("- [ ] a\n- [ ] <b\n- [ ] c>\n- [ ] d", 1))
}
