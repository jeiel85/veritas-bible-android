package com.veritasbible.app

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.data.ReadChapters
import com.veritasbible.app.data.ReadingLog
import java.lang.reflect.Modifier
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 앱을 통째로 띄워 처음 켜기부터 읽기·찾기·노트·통독까지 걸어 본다. `-Proborazzi.test.record=true` 면 화면을 build/shots 에 남긴다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ko-w360dp-h720dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences("veritas_bible_prefs", Context.MODE_PRIVATE)

    private fun shot(name: String) {
        compose.waitForIdle()
        // 창 그림은 뒤에서 풀리므로 남길 때만 잠깐 기다린다.
        if (System.getProperty("roborazzi.test.record") == "true") repeat(12) { Thread.sleep(150); compose.waitForIdle() }
        compose.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun wait(tag: String) = compose.waitUntil(60_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun waitText(text: String) = compose.waitUntil(20_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    /**
     * 앞 시험이 남긴 것을 잊는다. DB 는 프로세스에 하나이고, ViewModel 공장도 처음 만난 Application 을 붙들고 있어
     * 비우지 않으면 뒤 시험이 앞 시험의 설정과 닫힌 DB 를 본다.
     */
    private fun forgetProcess() {
        val database = AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }
        (database.get(null) as AppDatabase?)?.close()
        database.set(null, null)
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
    }

    @Before
    fun setUp() {
        forgetProcess()
        prefs.edit().clear().putString("app_language", "KO").commit()
    }

    @After
    fun tearDown() = forgetProcess()

    private fun tap(tag: String) {
        wait(tag)
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    /** 이미 쓰던 사람: 안내를 마쳤고 [book] [chapter] 장을 읽던 상태. */
    private fun returning(book: String, chapter: Int, wall: String = "COSMIC_NIGHT", theme: String = "DARK", mode: String = "KOREAN") {
        prefs.edit().putBoolean("onboarding_completed", true).putString("reader_last_book", book).putInt("reader_last_chapter", chapter)
            .putString("reader_theme", wall).putString("theme_mode", theme).putString("reader_translation_mode", mode).commit()
    }

    /** 앞에서부터 읽어 온 사람. */
    private fun readSoFar(vararg books: Pair<Int, Int>) {
        val read = ReadChapters(prefs)
        for ((book, last) in books) for (chapter in 1..last) read.set(book, chapter, true)
    }

    /** 오늘까지 이레를 이어 읽은 기록. */
    private fun readThisWeek() = runBlocking {
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        AppDatabase.getDatabase(context).userDao().insertLogs(
            listOf(18, 26, 12, 31, 22, 9, 24).mapIndexed { i, minutes ->
                val day = Calendar.getInstance().apply { add(Calendar.DATE, i - 6) }
                ReadingLog(dateString = key.format(day.time), countVerses = minutes * 5, countChapters = 0, sessionDurationSec = minutes * 60L)
            }
        )
    }

    @Test
    fun firstRun_reachesTheTextAndRemembersAHighlight() {
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("onboarding_next_button")
            shot("01_first")
            tap("onboarding_next_button")
            tap("onboarding_complete_button")
            wait("passage_1")
            shot("02_reader")

            // 본문을 눌러 절을 고르고 빛을 칠하면 노트에 모인다.
            compose.onNodeWithTag("passage_1").performTouchInput { click(topLeft + Offset(60f, 40f)) }
            wait("action_palette_card")
            tap("highlight_1")
            shot("03_palette")
            // 고른 절이 팔레트에 가리지 않는다.
            val palette = compose.onNodeWithTag("action_palette_card").fetchSemanticsNode().boundsInRoot
            val verse = compose.onNodeWithTag("passage_1").fetchSemanticsNode().boundsInRoot
            assertTrue("$verse / $palette", verse.top + 200 < palette.top)
            if (compose.onAllNodesWithTag("action_palette_card").fetchSemanticsNodes().isNotEmpty()) {
                it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            }
            // 고르기를 그만두면 숨었던 아래 막대가 돌아온다.
            tap("tab_notes")
            tap("notes_side_light")
            waitText("요한복음 1:1")
            shot("04_notes")
        }
    }

    /**
     * 화면을 돌리면 화면이 통째로 다시 만들어진다. 읽던 자리와 고른 절이 그대로 있어야 한다.
     * 쓰던 메모도 남아야 하지만, 글 상자가 든 대화 상자는 Robolectric 에서 쉬는 때가 오지 않아 기기에서 본다.
     */
    @Test
    fun turningTheDevice_keepsThePlaceAndThePickedVerse() {
        returning("요한복음", 3)
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            compose.onNodeWithTag("scripture_list").performScrollToIndex(4)
            compose.waitForIdle()
            assertTrue(compose.onAllNodesWithTag("passage_1").fetchSemanticsNodes().isEmpty())
            it.recreate()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("scripture_list").fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            assertTrue("맨 위로 돌아갔다", compose.onAllNodesWithTag("passage_1").fetchSemanticsNodes().isEmpty())

            compose.onNodeWithTag("scripture_list").performScrollToIndex(1)
            wait("passage_1")
            compose.onNodeWithTag("passage_1").performTouchInput { click(topLeft + Offset(60f, 40f)) }
            wait("action_palette_card")
            it.recreate()
            wait("action_palette_card")
            assertTrue(compose.onAllNodes(hasText("요한복음 3:1")).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun search_lightsTheBooksAndOpensTheVerse() {
        returning("요한복음", 1)
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("tab_search")
            compose.onNodeWithTag("search_text_input").performTextInput("태초에")
            waitText("창세기 1장")
            shot("05_search")
        }
    }

    @Test
    fun search_opensAVerseDeepInTheChapterInBothLanguages() {
        returning("요한복음", 1, mode = "COMBINED")
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            val verse = runBlocking { AppDatabase.getDatabase(context).bibleDao().getVersesByBookChapter("요한복음", 3) }.first { it.verse == 16 }
            tap("tab_search")
            compose.onNodeWithTag("search_text_input").performTextInput("독생자를 주셨으니")
            tap("search_result_item_${verse.id}")
            wait("passage_16")
            compose.waitForIdle()
            compose.onAllNodesWithTag("passage_16").onFirst().assertIsDisplayed()
            // 갈 곳을 남겨 두지 않는다. 다른 탭에 다녀와도 읽던 자리 그대로다.
            compose.onNodeWithTag("scripture_list").performScrollToIndex(1)
            compose.waitForIdle()
            tap("tab_dashboard")
            tap("tab_reader")
            wait("passage_1")
        }
    }

    @Test
    fun corridorAndWindow_openAnotherChapterAndMarkItRead() {
        returning("시편", 23)
        readSoFar(1 to 50, 2 to 40, 3 to 9, 18 to 42, 19 to 22, 20 to 31, 40 to 28, 41 to 16, 43 to 21)
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            shot("08_psalm")
            tap("reader_open_gallery")
            wait("window_gallery")
            shot("06_corridor")
            tap("window_19")
            wait("chapter_window")
            shot("07_window")
            tap("pane_24")
            compose.waitUntil(20_000) { compose.waitForIdle(); prefs.getInt("reader_last_chapter", 0) == 24 }
            assertEquals("시편", prefs.getString("reader_last_book", null))
            wait("passage_1")
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("chapter_window").fetchSemanticsNodes().isEmpty() }
            readThisWeek()
            tap("tab_dashboard")
            compose.onNodeWithTag("rose_done").assertIsDisplayed()
            compose.waitUntil(20_000) { compose.onAllNodes(hasText("7") and hasAnyAncestor(hasTestTag("streak_tracker_card")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            shot("10_progress")
        }
        assertTrue(ReadChapters(prefs).all().getValue(1).size == 50)
    }

    @Test
    fun daylight_readerProgressAndSettingsWithoutRecords() {
        returning("요한복음", 3, theme = "LIGHT", wall = "LIGHT", mode = "COMBINED")
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            shot("09_reader_day")
            tap("tab_dashboard")
            compose.onNodeWithTag("rose_done").assertIsDisplayed()
            shot("12_progress_day")
            tap("tab_settings")
            shot("11_settings")
        }
    }

    @Test
    @Config(qualifiers = "ko-w800dp-h360dp-land-xhdpi")
    fun lowScreen_keepsTheTextReadable() {
        returning("전도서", 3, wall = "SEPIA", theme = "LIGHT")
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            compose.onNodeWithTag("passage_1").assertIsDisplayed()
            shot("22_low_reader_dusk")
        }
    }

    @Test
    @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi")
    fun wideScreen_showsWindowAndTextSideBySideInEnglish() {
        prefs.edit().putString("app_language", "EN").commit()
        returning("출애굽기", 14, mode = "ENGLISH")
        readSoFar(1 to 50, 2 to 13)
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            shot("20_wide_reader")
            tap("reader_open_gallery")
            wait("window_gallery")
            shot("21_wide_corridor")
        }
    }
}
