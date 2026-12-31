package com.veritasbible.app.data

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 다 읽은 장. 책 번호마다 장 번호를 쉼표로 이어 보관한다(예: `read_chapters_43` = `1,3`).
 * 창의 유리에 불이 드는 기준이며, 백업에도 함께 담긴다.
 */
class ReadChapters(private val prefs: SharedPreferences) {

    fun all(): Map<Int, Set<Int>> = (1..BOOKS).mapNotNull { book ->
        val chapters = parse(prefs.getString(key(book), null))
        if (chapters.isEmpty()) null else book to chapters
    }.toMap()

    fun set(book: Int, chapter: Int, read: Boolean) {
        if (book !in 1..BOOKS || chapter < 1) return
        val now = parse(prefs.getString(key(book), null))
        val next = if (read) now + chapter else now - chapter
        prefs.edit().putString(key(book), next.sorted().joinToString(",")).apply()
    }

    fun clear() {
        val edit = prefs.edit()
        for (book in 1..BOOKS) edit.remove(key(book))
        edit.apply()
    }

    fun toJson(): JSONObject = JSONObject().apply {
        for ((book, chapters) in all()) put(book.toString(), JSONArray(chapters.sorted()))
    }

    /** 백업에서 되돌린다. 있던 기록은 백업의 것으로 바꾼다. */
    fun replaceWith(json: JSONObject) {
        val edit = prefs.edit()
        for (book in 1..BOOKS) {
            val list = json.optJSONArray(book.toString())
            val chapters = if (list == null) emptyList() else List(list.length()) { list.optInt(it) }.filter { it > 0 }
            if (chapters.isEmpty()) edit.remove(key(book)) else edit.putString(key(book), chapters.distinct().sorted().joinToString(","))
        }
        edit.apply()
    }

    private fun parse(value: String?): Set<Int> =
        value?.split(',')?.mapNotNull { it.toIntOrNull()?.takeIf { n -> n > 0 } }?.toSet() ?: emptySet()

    private fun key(book: Int) = "read_chapters_$book"

    companion object {
        const val BOOKS = 66
    }
}
