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

/** 회랑을 따라 걸으며 만나는 것들: 약속의 입구, 묶음 이름, 창이 나란한 한 줄. */
sealed interface Stretch {
    data class Hall(val old: Boolean) : Stretch
    data class Sign(val label: String) : Stretch
    data class Windows(val books: List<Int>) : Stretch
}

/**
 * 한 줄에 [columns] 개까지 창을 놓아 회랑을 짠다. 묶음마다 줄의 창 수를 고르게 나눠 창 하나만 외따로 남지 않게 한다.
 * 한 권뿐인 묶음(사도행전, 요한계시록)은 곁의 묶음과 한 벽에 둔다.
 */
fun corridor(columns: Int): List<Stretch> = buildList {
    val walls = listOf(
        "group_law" to 1..5, "group_history" to 6..17, "group_poetry" to 18..22, "group_major" to 23..27, "group_minor" to 28..39,
        "hall_gospel_acts" to 40..44, "group_paul" to 45..57, "hall_general_revelation" to 58..66
    )
    for ((label, books) in walls) {
        if (books.first == 1 || books.first == 40) add(Stretch.Hall(books.first == 1))
        add(Stretch.Sign(label))
        val count = books.count()
        val rows = (count + columns - 1) / columns
        var next = books.first
        for (row in 0 until rows) {
            val n = count / rows + if (row < count % rows) 1 else 0
            add(Stretch.Windows((next until next + n).toList()))
            next += n
        }
    }
}
