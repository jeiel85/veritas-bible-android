package com.veritasbible.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingSessionPolicyTest {

    @Test
    fun shortVisit_recordsNothing() {
        // 장을 넘겨 보거나 탭만 오간 경우: 절·장·시간 모두 기록하지 않는다.
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 31, seconds = 4, alreadyCredited = 0)

        assertTrue(outcome.isEmpty)
        assertEquals(0, outcome.creditedTotal)
    }

    @Test
    fun noVersesLoaded_recordsNothing() {
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 0, seconds = 600, alreadyCredited = 0)

        assertTrue(outcome.isEmpty)
    }

    @Test
    fun partialRead_creditsVersesByTimeWithoutCompletingChapter() {
        // 30초 / 절당 3초 = 10절. 31절짜리 장은 아직 완독이 아니다.
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 31, seconds = 30, alreadyCredited = 0)

        assertEquals(10, outcome.verses)
        assertEquals(0, outcome.chapters)
        assertEquals(30L, outcome.seconds)
        assertEquals(10, outcome.creditedTotal)
        assertFalse(outcome.isEmpty)
    }

    @Test
    fun longRead_capsAtChapterLengthAndCompletesOnce() {
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 6, seconds = 600, alreadyCredited = 0)

        assertEquals(6, outcome.verses)
        assertEquals(1, outcome.chapters)
        assertEquals(6, outcome.creditedTotal)
    }

    @Test
    fun secondVisit_addsOnlyTheRemainingVerses() {
        // 이미 10절을 인정받은 31절짜리 장을 다시 오래 읽으면 남은 21절만 더해진다.
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 31, seconds = 600, alreadyCredited = 10)

        assertEquals(21, outcome.verses)
        assertEquals(1, outcome.chapters)
        assertEquals(31, outcome.creditedTotal)
    }

    @Test
    fun rereadingFinishedChapter_addsTimeButNoVersesOrChapter() {
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 31, seconds = 120, alreadyCredited = 31)

        assertEquals(0, outcome.verses)
        assertEquals(0, outcome.chapters)
        assertEquals(120L, outcome.seconds)
        assertEquals(31, outcome.creditedTotal)
    }

    @Test
    fun staleCreditLargerThanChapter_isClamped() {
        val outcome = ReadingSessionPolicy.evaluate(verseCount = 5, seconds = 60, alreadyCredited = 99)

        assertEquals(0, outcome.verses)
        assertEquals(0, outcome.chapters)
        assertEquals(5, outcome.creditedTotal)
    }

    @Test
    fun leavingTheScreenAlone_stopsTheClock() {
        // 큰 글씨 한 화면을 천천히 읽는 동안은 자리를 비운 것이 아니다.
        assertEquals(false, ReadingSessionPolicy.isAway(60))
        assertEquals(false, ReadingSessionPolicy.isAway(ReadingSessionPolicy.AWAY_SECONDS))
        assertEquals(true, ReadingSessionPolicy.isAway(ReadingSessionPolicy.AWAY_SECONDS + 1))
    }
}
