package com.veritasbible.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReaderPreferencesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs().edit().clear().commit()
    }

    private fun prefs() = context.getSharedPreferences("reader_prefs_test", Context.MODE_PRIVATE)

    @Test
    fun defaults_whenNothingSaved() {
        val reader = ReaderPreferences(prefs())

        assertEquals(ReaderPreferences.DEFAULT_FONT_SIZE, reader.fontSize)
        assertEquals(ReaderPreferences.DEFAULT_READER_THEME, reader.readerTheme)
        assertEquals(ReaderPreferences.DEFAULT_TRANSLATION_MODE, reader.translationMode)
        assertEquals(ReaderPreferences.DEFAULT_BOOK, reader.lastBook)
        assertEquals(1, reader.lastChapter)
    }

    @Test
    fun settingsAndPosition_surviveANewInstance() {
        ReaderPreferences(prefs()).apply {
            fontSize = 24
            readerTheme = "SEPIA"
            translationMode = "KOREAN"
            saveLastPosition("로마서", 8)
        }

        // 앱을 다시 켠 것처럼 새 인스턴스로 읽는다.
        val reopened = ReaderPreferences(prefs())
        assertEquals(24, reopened.fontSize)
        assertEquals("SEPIA", reopened.readerTheme)
        assertEquals("KOREAN", reopened.translationMode)
        assertEquals("로마서", reopened.lastBook)
        assertEquals(8, reopened.lastChapter)
    }

    @Test
    fun fontSize_isClampedToAllowedRange() {
        val reader = ReaderPreferences(prefs())

        reader.fontSize = 100
        assertEquals(ReaderPreferences.MAX_FONT_SIZE, reader.fontSize)

        reader.fontSize = 1
        assertEquals(ReaderPreferences.MIN_FONT_SIZE, reader.fontSize)
    }

    @Test
    fun readingCredits_areKeptPerChapterForTheSameDay() {
        val reader = ReaderPreferences(prefs())

        reader.recordCredit("2026-12-26", "요한복음", 3, 10)
        reader.recordCredit("2026-12-26", "요한복음", 4, 5)

        val reopened = ReaderPreferences(prefs())
        assertEquals(10, reopened.creditedVerses("2026-12-26", "요한복음", 3))
        assertEquals(5, reopened.creditedVerses("2026-12-26", "요한복음", 4))
        assertEquals(0, reopened.creditedVerses("2026-12-26", "요한복음", 5))
    }

    @Test
    fun readingCredits_resetWhenTheDateChanges() {
        val reader = ReaderPreferences(prefs())
        reader.recordCredit("2026-12-26", "요한복음", 3, 10)

        // 다음 날에는 같은 장을 다시 읽은 것으로 인정할 수 있다.
        assertEquals(0, reader.creditedVerses("2026-12-27", "요한복음", 3))

        reader.recordCredit("2026-12-27", "시편", 23, 6)
        assertEquals(0, reader.creditedVerses("2026-12-27", "요한복음", 3))
        assertEquals(6, reader.creditedVerses("2026-12-27", "시편", 23))
    }

    @Test
    fun clearReadingCredits_forgetsTodaysCredits() {
        val reader = ReaderPreferences(prefs())
        reader.recordCredit("2026-12-26", "요한복음", 3, 10)

        reader.clearReadingCredits()

        assertEquals(0, reader.creditedVerses("2026-12-26", "요한복음", 3))
    }
}
