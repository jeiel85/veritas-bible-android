package com.veritasbible.app.data

import android.content.SharedPreferences

/**
 * 리더 화면 설정(글꼴 크기·본문 테마·번역 모드), 마지막으로 읽던 위치,
 * 오늘 장별로 인정한 읽기 절 수를 SharedPreferences 에 보관한다.
 */
class ReaderPreferences(private val prefs: SharedPreferences) {

    var fontSize: Int
        get() = prefs.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE).coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        set(value) {
            prefs.edit().putInt(KEY_FONT_SIZE, value.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)).apply()
        }

    /** 읽기 화면의 벽을 고른 적이 있는지. */
    val hasReaderTheme: Boolean get() = prefs.contains(KEY_READER_THEME)

    /** 읽기 화면의 벽(`LIGHT`·`SEPIA`·`COSMIC_NIGHT`). 고른 적이 없으면 흰 벽이다. */
    var readerTheme: String
        get() = prefs.getString(KEY_READER_THEME, null) ?: DEFAULT_READER_THEME
        set(value) {
            prefs.edit().putString(KEY_READER_THEME, value).apply()
        }

    /** 번역 보기를 고른 적이 있는지. */
    val hasTranslationMode: Boolean get() = prefs.contains(KEY_TRANSLATION_MODE)

    /** `TranslationMode` enum 이름. */
    var translationMode: String
        get() = prefs.getString(KEY_TRANSLATION_MODE, null) ?: DEFAULT_TRANSLATION_MODE
        set(value) {
            prefs.edit().putString(KEY_TRANSLATION_MODE, value).apply()
        }

    /** 단락으로 잇지 않고 절마다 줄을 바꿀지. */
    var verseByVerse: Boolean
        get() = prefs.getBoolean(KEY_VERSE_BY_VERSE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_VERSE_BY_VERSE, value).apply()
        }

    val lastBook: String
        get() = prefs.getString(KEY_LAST_BOOK, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_BOOK

    val lastChapter: Int
        get() = prefs.getInt(KEY_LAST_CHAPTER, 1).coerceAtLeast(1)

    fun saveLastPosition(book: String, chapter: Int) {
        prefs.edit()
            .putString(KEY_LAST_BOOK, book)
            .putInt(KEY_LAST_CHAPTER, chapter.coerceAtLeast(1))
            .apply()
    }

    /** [date] 에 [book] [chapter] 장에 대해 이미 인정한 절 수. 날짜가 바뀌었으면 0. */
    fun creditedVerses(date: String, book: String, chapter: Int): Int =
        loadCredits(date)[creditKey(book, chapter)] ?: 0

    fun recordCredit(date: String, book: String, chapter: Int, verses: Int) {
        val credits = loadCredits(date)
        credits[creditKey(book, chapter)] = verses.coerceAtLeast(0)
        prefs.edit()
            .putString(KEY_CREDIT_DATE, date)
            .putStringSet(KEY_CREDIT_ENTRIES, credits.map { (key, count) -> "$key$CREDIT_SEPARATOR$count" }.toSet())
            .apply()
    }

    fun clearReadingCredits() {
        prefs.edit().remove(KEY_CREDIT_DATE).remove(KEY_CREDIT_ENTRIES).apply()
    }

    private fun loadCredits(date: String): MutableMap<String, Int> {
        val credits = mutableMapOf<String, Int>()
        if (prefs.getString(KEY_CREDIT_DATE, null) != date) return credits
        val entries = prefs.getStringSet(KEY_CREDIT_ENTRIES, null) ?: return credits
        for (entry in entries) {
            val split = entry.lastIndexOf(CREDIT_SEPARATOR)
            if (split <= 0) continue
            val count = entry.substring(split + 1).toIntOrNull() ?: continue
            credits[entry.substring(0, split)] = count
        }
        return credits
    }

    private fun creditKey(book: String, chapter: Int): String = "$book$CREDIT_SEPARATOR$chapter"

    companion object {
        const val DEFAULT_FONT_SIZE = 18
        const val MIN_FONT_SIZE = 12
        const val MAX_FONT_SIZE = 32
        const val FONT_SIZE_STEP = 2
        const val DEFAULT_READER_THEME = "LIGHT"
        const val DEFAULT_TRANSLATION_MODE = "COMBINED"
        const val DEFAULT_BOOK = "요한복음"

        private const val KEY_FONT_SIZE = "reader_font_size"
        private const val KEY_READER_THEME = "reader_theme"
        private const val KEY_TRANSLATION_MODE = "reader_translation_mode"
        private const val KEY_VERSE_BY_VERSE = "reader_verse_by_verse"
        private const val KEY_LAST_BOOK = "reader_last_book"
        private const val KEY_LAST_CHAPTER = "reader_last_chapter"
        private const val KEY_CREDIT_DATE = "reading_credit_date"
        private const val KEY_CREDIT_ENTRIES = "reading_credit_entries"
        private const val CREDIT_SEPARATOR = '|'
    }
}
