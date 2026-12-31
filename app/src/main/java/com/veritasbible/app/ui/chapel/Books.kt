package com.veritasbible.app.ui.chapel

/** 회랑에서 창을 묶어 놓는 차례. [key] 는 문구 키. */
enum class BookGroup(val key: String, val books: IntRange) {
    LAW("group_law", 1..5),
    HISTORY("group_history", 6..17),
    POETRY("group_poetry", 18..22),
    MAJOR("group_major", 23..27),
    MINOR("group_minor", 28..39),
    GOSPEL("group_gospel", 40..43),
    ACTS("group_acts", 44..44),
    PAUL("group_paul", 45..57),
    GENERAL("group_general", 58..65),
    REVELATION("group_revelation", 66..66);

    val old: Boolean get() = books.last <= 39

    companion object {
        fun of(bookId: Int): BookGroup = entries.firstOrNull { bookId in it.books } ?: LAW
    }
}
