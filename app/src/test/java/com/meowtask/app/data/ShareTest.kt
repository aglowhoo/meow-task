package com.meowtask.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTest {
    @Test
    fun firstPlainLineBecomesTitle() {
        assertEquals(Shared("買い物", "- [ ] 牛乳\nメモ"), splitShared("買い物\n\n- [ ] 牛乳\nメモ\n"))
    }

    @Test
    fun checkItemOnTheFirstLineKeepsTheBody() {
        assertEquals(Shared("", "- [ ] 牛乳\n- [x] 卵"), splitShared("- [ ] 牛乳\n- [x] 卵"))
    }

    @Test
    fun oneLineStartsWithAnEmptyItem() {
        assertEquals(Shared("牛乳を買う", NEW_CHECKLIST), splitShared("\r\n  牛乳を買う  \r\n"))
    }

    @Test
    fun subjectBecomesTitleUnlessTheTextHasIt() {
        assertEquals(Shared("ページの名前", "https://example.com/"), splitShared("https://example.com/", "ページの名前"))
        assertEquals(Shared("件名", "本文"), splitShared("件名\n本文", "件名"))
    }

    @Test
    fun emptyShareStartsWithAnEmptyTitle() {
        assertEquals(Shared("", NEW_CHECKLIST), splitShared(""))
        assertEquals(Shared("", NEW_CHECKLIST), splitShared(" \n\n", " "))
        assertTrue(splitShared("").isEmpty)
        assertFalse(splitShared("牛乳").isEmpty)
    }

    @Test
    fun parentFollowsItsChildren() {
        assertEquals("- [ ] 親\n  - [ ] 子", splitShared("t\n- [x] 親\n  - [ ] 子").note)
    }

    @Test
    fun trailingEmptyItemStaysAnItem() {
        assertEquals("- [ ] ", splitShared("t\n- [ ] \n").note)
    }
}
