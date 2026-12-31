package com.veritasbible.app.ui.chapel

import androidx.compose.ui.text.SpanStyle
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.ui.VerseTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PassageTest {

    private fun chapter(book: String, chapter: Int, verses: IntRange, starts: Set<Int> = emptySet()) = verses.map {
        BibleVerse(
            id = it,
            book = book,
            bookEn = book,
            bookId = 1,
            chapter = chapter,
            verse = it,
            text = "본문 $it",
            textEn = "text $it",
            paragraphStart = it in starts
        )
    }

    private fun lines(verses: List<BibleVerse>) = passagesOf(verses, verseByVerse = true)

    // ---- 검색 결과·메모에서 넘어온 절로 옮겨 가기 ----

    @Test
    fun versesNotLoadedYet_returnsNull() {
        assertNull(passageItemIndex(emptyList(), VerseTarget("요한복음", 3, 16)))
    }

    @Test
    fun listStillShowsAnotherChapter_returnsNull() {
        // 장을 옮긴 직후에는 화면의 목록이 아직 이전 장이다. 그때 스크롤하면 엉뚱한 곳으로 간다.
        val previous = lines(chapter("요한복음", 1, 1..51))

        assertNull(passageItemIndex(previous, VerseTarget("요한복음", 3, 16)))
        assertNull(passageItemIndex(previous, VerseTarget("로마서", 1, 16)))
    }

    @Test
    fun verseInChapter_isOffsetByTheWindowItem() {
        val verses = lines(chapter("요한복음", 3, 1..36))

        assertEquals(16, passageItemIndex(verses, VerseTarget("요한복음", 3, 16)))
        assertEquals(1, passageItemIndex(verses, VerseTarget("요한복음", 3, 1)))
    }

    @Test
    fun verseInsideAParagraph_pointsToThatParagraph() {
        val passages = passagesOf(chapter("요한복음", 3, 1..36, starts = setOf(1, 9, 16, 22)), verseByVerse = false)

        assertEquals(1, passageItemIndex(passages, VerseTarget("요한복음", 3, 8)))
        assertEquals(3, passageItemIndex(passages, VerseTarget("요한복음", 3, 16)))
        assertEquals(3, passageItemIndex(passages, VerseTarget("요한복음", 3, 21)))
        assertEquals(4, passageItemIndex(passages, VerseTarget("요한복음", 3, 36)))
    }

    @Test
    fun verseMissingFromChapter_fallsBackToTheTop() {
        assertEquals(0, passageItemIndex(lines(chapter("요한복음", 3, 1..36)), VerseTarget("요한복음", 3, 99)))
        assertEquals(0, passageItemIndex(passagesOf(chapter("요한복음", 3, 1..36), false), VerseTarget("요한복음", 3, 99)))
    }

    // ---- 단락으로 묶기 ----

    @Test
    fun paragraphs_keepEveryVerseOnceAndInOrder() {
        val verses = chapter("창세기", 1, 1..31, starts = setOf(3, 6, 9))
        val passages = passagesOf(verses, verseByVerse = false)

        // 첫 절에 표시가 없어도 첫 단락이 된다.
        assertEquals(listOf(1, 3, 6, 9), passages.map { it.verses.first().verse })
        assertEquals(verses, passages.flatMap { it.verses })
        assertEquals(31, passagesOf(verses, verseByVerse = true).size)
    }

    @Test
    fun aParagraphTooLongForOneNode_goesOnInTheNext() {
        val verses = chapter("민수기", 33, 1..56, starts = setOf(1, 55))
        val passages = passagesOf(verses, verseByVerse = false)

        assertEquals(verses, passages.flatMap { it.verses })
        assertTrue(passages.all { it.verses.size <= PASSAGE_VERSES })
        // 나뉜 곳에서만 이어지고, 단락이 끝나는 곳에서는 띄운다.
        assertEquals(listOf(true, true, false, false), passages.map { it.goesOn })
        assertEquals(2, passageItemIndex(passages, VerseTarget("민수기", 33, 30)))
    }

    // ---- 짜기: 보이는 모양만 다듬고 낱말은 건드리지 않는다 ----

    @Test
    fun typeset_changesOnlyPunctuation() {
        assertEquals("‘빛이 있으라’ 하시매", typeset("`빛이 있으라' 하시매"))
        assertEquals("네가 어디 있느냐?", typeset("네가 어디 있느냐 ?"))
        val raw = "`가' 나 ?  다 !"
        assertEquals(raw.filter { it in '가'..'힣' }, typeset(raw).filter { it in '가'..'힣' })
    }

    @Test
    fun missingKorean_fallsBackToEnglishInsteadOfAnEmptyLine() {
        val gap = chapter("시편", 3, 1..1).single().copy(text = " ")
        assertTrue(missingKorean(gap))
        assertFalse(missingKorean(gap.copy(text = "여호와여")))

        val set = setPassage(Passage(listOf(gap)), english = false, number = SpanStyle(), absent = SpanStyle())
        assertTrue(set.text.text.contains("text 1"))
    }

    @Test
    fun tappingAnyLetter_findsItsVerse() {
        val set = setPassage(Passage(chapter("창세기", 1, 1..3)), english = false, number = SpanStyle(), absent = SpanStyle())
        for (v in 1..3) assertEquals(v, set.verseAt(set.text.text.indexOf("본문 $v") + 1)?.verse)
    }
}
