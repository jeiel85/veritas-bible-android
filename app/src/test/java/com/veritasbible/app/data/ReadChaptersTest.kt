package com.veritasbible.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReadChaptersTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("read_test", Context.MODE_PRIVATE)
    private val store = ReadChapters(prefs)

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    @Test
    fun marks_surviveANewInstanceAndCanBeTakenBack() {
        store.set(43, 3, true)
        store.set(43, 1, true)
        store.set(43, 3, true)
        assertEquals(mapOf(43 to setOf(1, 3)), ReadChapters(prefs).all())

        store.set(43, 3, false)
        store.set(43, 1, false)
        assertEquals(emptyMap<Int, Set<Int>>(), ReadChapters(prefs).all())
    }

    @Test
    fun impossibleBooksAndDamagedValues_areIgnored() {
        store.set(0, 1, true)
        store.set(67, 1, true)
        store.set(1, 0, true)
        prefs.edit().putString("read_chapters_2", "1,,x,-4,7").commit()
        assertEquals(mapOf(2 to setOf(1, 7)), store.all())
    }

    @Test
    fun json_roundTripsAndReplacesWhatWasThere() {
        store.set(1, 50, true)
        store.set(66, 22, true)
        val saved = JSONObject(store.toJson().toString())

        store.clear()
        store.set(5, 5, true)
        store.replaceWith(saved)

        assertEquals(mapOf(1 to setOf(50), 66 to setOf(22)), store.all())
    }
}
