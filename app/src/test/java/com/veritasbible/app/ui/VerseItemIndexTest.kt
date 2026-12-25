package com.veritasbible.app.ui

import com.veritasbible.app.data.BibleVerse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerseItemIndexTest {

    private fun chapter(book: String, chapter: Int, verses: IntRange) = verses.map {
        BibleVerse(
            book = book,
            bookEn = book,
            bookId = 1,
            chapter = chapter,
            verse = it,
            text = "본문 $it",
            textEn = "text $it"
        )
    }

    @Test
    fun versesNotLoadedYet_returnsNull() {
        assertNull(verseItemIndex(emptyList(), VerseTarget("요한복음", 3, 16)))
    }

    @Test
    fun listStillShowsAnotherChapter_returnsNull() {
        // 장을 옮긴 직후에는 화면의 목록이 아직 이전 장이다. 그때 스크롤하면 엉뚱한 곳으로 간다.
        val previous = chapter("요한복음", 1, 1..51)

        assertNull(verseItemIndex(previous, VerseTarget("요한복음", 3, 16)))
        assertNull(verseItemIndex(previous, VerseTarget("로마서", 1, 16)))
    }

    @Test
    fun verseInChapter_isOffsetByTheChapterHeaderItem() {
        val verses = chapter("요한복음", 3, 1..36)

        assertEquals(16, verseItemIndex(verses, VerseTarget("요한복음", 3, 16)))
        assertEquals(1, verseItemIndex(verses, VerseTarget("요한복음", 3, 1)))
    }

    @Test
    fun verseMissingFromChapter_fallsBackToTheTop() {
        val verses = chapter("요한복음", 3, 1..36)

        assertEquals(0, verseItemIndex(verses, VerseTarget("요한복음", 3, 99)))
    }
}
