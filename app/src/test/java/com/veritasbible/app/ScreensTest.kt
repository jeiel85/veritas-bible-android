package com.veritasbible.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.data.ReadChapters
import com.veritasbible.app.data.ReadingLog
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.passagesOf
import com.veritasbible.app.ui.chapel.typeset
import com.veritasbible.app.util.LanguageManager
import java.io.ByteArrayOutputStream
import java.lang.reflect.Modifier
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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
    private fun returning(book: String, chapter: Int, wall: String = "LIGHT", theme: String = "LIGHT", mode: String = "KOREAN") {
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

    /** 벽을 고른 적이 없으면 앱의 밝기를 따르고, 고른 벽은 그대로 남는다. */
    @Test
    fun wall_followsTheAppUntilChosen() {
        fun wall(theme: String, chosen: String?): String {
            prefs.edit().clear().putString("theme_mode", theme).apply { if (chosen != null) putString("reader_theme", chosen) }.commit()
            return BibleViewModel(context.applicationContext as Application).readerTheme.value
        }
        assertEquals("LIGHT", wall("LIGHT", null))
        assertEquals("COSMIC_NIGHT", wall("DARK", null))
        for (chosen in listOf("COSMIC_NIGHT", "SEPIA", "LIGHT")) for (theme in listOf("LIGHT", "DARK")) assertEquals(chosen, wall(theme, chosen))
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

            // 본문을 눌러 절을 고르고 색을 칠하면 노트에 모인다.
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
            // 다른 탭에 다녀와도 읽던 자리다. 읽어 내려가면 숨는 아래 막대는 조금 되돌아오면 다시 보인다.
            compose.onNodeWithTag("scripture_list").performScrollToIndex(3)
            tap("tab_dashboard")
            compose.waitUntil(20_000) { compose.waitForIdle(); compose.onAllNodesWithTag("scripture_list").fetchSemanticsNodes().isEmpty() }
            tap("tab_reader")
            wait("scripture_list")
            compose.waitForIdle()
            assertTrue("다른 탭에 다녀오니 맨 위다", compose.onAllNodesWithTag("passage_1").fetchSemanticsNodes().isEmpty())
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
    fun search_clearsTheBooksAndOpensTheVerse() {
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
    fun wallAndWindow_openAnotherChapterAndMarkItRead() {
        returning("시편", 23)
        readSoFar(1 to 50, 2 to 40, 3 to 9, 18 to 42, 19 to 22, 20 to 31, 40 to 28, 41 to 16, 43 to 21)
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            shot("08_psalm")
            tap("reader_open_gallery")
            wait("window_gallery")
            shot("06_wall")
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
            compose.onNodeWithTag("whole_done").assertIsDisplayed()
            compose.waitUntil(20_000) { compose.onAllNodes(hasText("7") and hasAnyAncestor(hasTestTag("streak_tracker_card")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            shot("10_progress")
        }
        assertTrue(ReadChapters(prefs).all().getValue(1).size == 50)
    }

    @Test
    fun evening_readerProgressAndSettingsWithoutRecords() {
        returning("요한복음", 3, theme = "DARK", wall = "COSMIC_NIGHT", mode = "COMBINED")
        ActivityScenario.launch(MainActivity::class.java).use {
            wait("passage_1")
            shot("09_reader_evening")
            compose.onNodeWithTag("scripture_list").performScrollToNode(hasTestTag("next_chapter"))
            compose.onNodeWithTag("mark_chapter_read").assertIsDisplayed()
            shot("13_chapter_end_evening")
            compose.onNodeWithTag("scripture_list").performScrollToIndex(0)
            tap("tab_dashboard")
            compose.onNodeWithTag("whole_done").assertIsDisplayed()
            shot("12_progress_evening")
            tap("tab_settings")
            shot("11_settings")
        }
    }

    /** 절마다 화면 읽기 동작을 단다. 한 노드에 32개가 되면 Compose 가 예외를 던져, 이름을 길게 늘어놓은 단락에서 앱이 꺼졌다. */
    @Test
    fun longParagraphs_canBeReadByAScreenReader() {
        returning("민수기", 26)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            wait("passage_1")
            for ((book, chapter) in listOf("민수기" to 26, "민수기" to 33, "신명기" to 4, "여호수아" to 15, "에스라" to 2)) {
                scenario.onActivity { ViewModelProvider(it)[BibleViewModel::class.java].selectBook(book, chapter) }
                val verses = runBlocking { AppDatabase.getDatabase(context).bibleDao().getVersesByBookChapter(book, chapter) }
                compose.waitUntil(20_000) { compose.waitForIdle(); compose.onAllNodes(hasText(typeset(verses.first().text), substring = true)).fetchSemanticsNodes().isNotEmpty() }
                passagesOf(verses, verseByVerse = false).forEachIndexed { i, passage ->
                    compose.onNodeWithTag("scripture_list").performScrollToIndex(i + 1)
                    val node = compose.onNodeWithTag("passage_${passage.verses.first().verse}").fetchSemanticsNode()
                    assertEquals(passage.verses.size, node.config[SemanticsActions.CustomActions].size)
                    // 화면 읽기가 켜졌을 때 시스템이 부르는 길 그대로 노드를 만든다.
                    val info = (node.root as ViewRootForTest).view.accessibilityNodeProvider.createAccessibilityNodeInfo(node.id)
                    assertNotNull("$book $chapter:${passage.verses.first().verse}", info)
                }
            }
        }
    }

    /** 파일에 쓰지 못하면 만든 백업을 버리지 않고, 다시 저장하면 그대로 쓴다. */
    @Test
    fun backup_staysUntilItIsReallyWritten() {
        returning("요한복음", 3)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            wait("passage_1")
            lateinit var model: BibleViewModel
            scenario.onActivity { model = ViewModelProvider(it)[BibleViewModel::class.java] }
            model.exportBackup("pass-1")
            compose.waitUntil(60_000) { compose.waitForIdle(); model.madeBackup.value.isNotEmpty() }
            val made = model.madeBackup.value

            var closed = 0
            val resolver = shadowOf(context.contentResolver)
            for ((i, refusal) in listOf(UnsupportedOperationException("wt"), IllegalArgumentException("wt"), SecurityException("no")).withIndex()) {
                val uri = Uri.parse("content://files.test/refused/$i")
                resolver.registerOutputStreamSupplier(uri) { throw refusal }
                model.setOperationsMessage(null)
                model.saveBackupFile(uri) { closed++ }
                compose.waitUntil(20_000) { compose.waitForIdle(); model.operationsMessage.value != null }
                assertEquals(LanguageManager.getTranslation("vm_backup_not_saved", "KO").format(refusal.message), model.operationsMessage.value)
                assertEquals(made, model.madeBackup.value)
            }
            assertEquals(0, closed)

            val file = ByteArrayOutputStream()
            val uri = Uri.parse("content://files.test/ok")
            resolver.registerOutputStreamSupplier(uri) { file }
            model.saveBackupFile(uri) { closed++ }
            compose.waitUntil(20_000) { compose.waitForIdle(); closed == 1 }
            assertEquals(made, file.toString("UTF-8"))
            assertEquals("", model.madeBackup.value)
        }
    }

    /** 글자를 키워 쓰는 사람: 세 자리 장 번호도 긴 책 이름도 서로 밀어내지 않고, 이름이 줄 가운데서 끊기지 않는다. 기기에서 고를 수 있는 가장 큰 두 배로 본다. */
    @Test
    fun largeLetters_keepTheChapterHeadReadable() {
        RuntimeEnvironment.setFontScale(2f)
        returning("시편", 119)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            wait("passage_1")
            scenario.onActivity { assertEquals(2f, it.resources.configuration.fontScale) }
            shot("23_large_letters")
            for ((book, chapter) in listOf("시편" to 119, "고린도전서" to 16, "데살로니가전서" to 5)) {
                scenario.onActivity { ViewModelProvider(it)[BibleViewModel::class.java].selectBook(book, chapter) }
                compose.waitUntil(20_000) { compose.waitForIdle(); compose.onAllNodes(hasTestTag("chapter_book_name") and hasText(book), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
                val name = compose.onNodeWithTag("chapter_book_name", useUnmergedTree = true)
                val laid = mutableListOf<TextLayoutResult>()
                name.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(laid) }
                assertEquals(book, 1, laid.single().lineCount)
                val number = compose.onNodeWithTag("chapter_selector_card").fetchSemanticsNode().boundsInRoot
                val end = name.fetchSemanticsNode().positionInRoot.x + laid.single().getLineRight(0)
                assertTrue("$book: $end / $number", end <= number.left && number.right <= compose.onRoot().fetchSemanticsNode().boundsInRoot.right)
            }
            shot("24_large_long_name")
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
            compose.onNodeWithTag("scripture_list").performScrollToNode(hasTestTag("next_chapter"))
            shot("25_wide_chapter_end")
            compose.onNodeWithTag("scripture_list").performScrollToIndex(0)
            tap("reader_open_gallery")
            wait("window_gallery")
            shot("21_wide_wall")
        }
    }
}
