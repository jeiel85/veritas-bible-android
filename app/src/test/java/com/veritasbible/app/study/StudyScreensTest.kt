package com.veritasbible.app.study

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.veritasbible.app.MainActivity
import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.study.data.LinkType
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.ui.StudyStep
import com.veritasbible.app.ui.chapel.quoted
import com.veritasbible.app.util.LanguageManager
import java.lang.reflect.Modifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 앱을 통째로 띄워 연구 목록에서 아홉 단계까지 걸어 본다. `-Proborazzi.test.record=true` 면 화면을 build/shots 에 남긴다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ko-w360dp-h720dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudyScreensTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.getSharedPreferences("veritas_bible_prefs", Context.MODE_PRIVATE)
    private val db get() = AppDatabase.getDatabase(context)

    /** 앞 시험이 남긴 DB 와 ViewModel 공장을 잊는다. 까닭은 ScreensTest 의 같은 이름에 적었다. */
    private fun forgetProcess() {
        val database = AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }
        (database.get(null) as AppDatabase?)?.close()
        database.set(null, null)
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
    }

    @Before
    fun setUp() = forgetProcess()

    @After
    fun tearDown() = forgetProcess()

    private fun shot(name: String) {
        compose.waitForIdle()
        // 창 그림은 뒤에서 풀리므로 남길 때만 잠깐 기다린다.
        if (System.getProperty("roborazzi.test.record") == "true") repeat(12) { Thread.sleep(150); compose.waitForIdle() }
        compose.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun wait(tag: String) = compose.waitUntil(60_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    /** DB 를 보며 기다린다. 그동안에도 메인 루퍼를 돌려야 ViewModel 의 다음 걸음과 화면이 따라온다. */
    private fun until(condition: () -> Boolean) = compose.waitUntil(20_000) { compose.waitForIdle(); condition() }

    private fun tap(tag: String) {
        wait(tag)
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    /** 요한복음 3장을 읽던 사람으로 앱을 열고 [prepare] 가 넣은 연구를 연다. */
    private fun openStudy(language: String = "KO", wall: String = "LIGHT", theme: String = "LIGHT", prepare: suspend () -> String, walk: ActivityScenario<MainActivity>.(String) -> Unit) {
        prefs.edit().clear().putString("app_language", language).putBoolean("onboarding_completed", true)
            .putString("reader_last_book", "요한복음").putInt("reader_last_chapter", 3)
            .putString("reader_theme", wall).putString("theme_mode", theme).putString("reader_translation_mode", "KOREAN").commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            // 본문이 보이면 성경이 DB 에 다 담긴 것이다.
            wait("passage_1")
            it.walk(runBlocking { prepare() })
        }
    }

    private fun marks(study: String): List<StudyMarkup> = runBlocking { db.studyMarkupDao().observeBySession(study).first() }

    /** 본문에서 [word] 가 놓인 자리를 손끝으로 누른다. */
    private fun touch(verseText: String, word: String) {
        val node = compose.onNode(hasText(quoted(verseText)))
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val box = layouts.single().getBoundingBox(verseText.indexOf(word))
        node.performTouchInput { click(box.center) }
        compose.waitForIdle()
    }

    @Test
    fun phone_opensTheStudyAndWalksTheNineSteps() = openStudy(prepare = { StudySample.fill(db) }) { john ->
        tap("tab_study")
        wait("study_session_card_$john")
        // 글이 적힌 단계 수만큼 작은 창에 불이 들어온다. 맨 앞이 요한복음(여섯), 다음이 시편(일곱)이다.
        for (steps in listOf(6, 7)) compose.waitUntil(60_000) {
            compose.onAllNodesWithContentDescription(LanguageManager.getTranslation("study_lights_a11y", "KO").format(steps)).fetchSemanticsNodes().isNotEmpty()
        }
        shot("32_study_list")
        tap("study_session_card_$john")
        wait("study_passage")
        // 마지막으로 서 있던 단계에서 열린다.
        compose.onNodeWithTag(StudyStep.MARKUP.tag).assertIsSelected()
        wait("study_markup_item_${marks(john).first().id}")

        // 선반을 끌어내리면 본문이 그만큼 넓어진다.
        fun passage() = compose.onNodeWithTag("study_passage").fetchSemanticsNode().size.height
        val before = passage()
        compose.onNodeWithTag("study_passage_fold").performTouchInput { swipe(center, center + Offset(0f, 113.dp.toPx()), 400) }
        compose.waitForIdle()
        assertTrue("$before -> ${passage()}", passage() > before + 150)
        // 표시가 몰린 3절부터 보이게 한다.
        compose.onNodeWithTag("study_passage").performScrollToIndex(2).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 30f) }
        shot("30_study")

        for (step in StudyStep.entries) {
            compose.onNodeWithTag(step.tag).performScrollTo().performClick().assertIsSelected()
            compose.waitForIdle()
        }
        // 본문을 접으면 엮은 글이 한눈에 들어온다.
        tap("study_passage_fold")
        tap("study_report_generate")
        wait("study_report_preview_card")
        // 나간 뒤에도 어느 단계에 있었는지 남는다.
        until { runBlocking { db.studySessionDao().findById(john)?.currentStage == StudyStep.REPORT.stage } }
    }

    @Test
    @Config(qualifiers = "ko-w1280dp-h800dp-land-xhdpi")
    fun wide_marksAndLinksWordsByTouchingTheText() = openStudy(prepare = { StudySample.fill(db) }) { john ->
        tap("tab_study")
        tap("study_session_card_$john")
        wait("study_passage")
        wait("study_markup_item_${marks(john).first().id}")
        shot("31_wide_study")

        val before = marks(john).size
        val first = runBlocking { db.bibleDao().getVersesByBookChapter("요한복음", 3) }.first { it.verse == 1 }.text
        tap("study_tap_mode_mark")
        touch(first, "관원이라")
        until { marks(john).size == before + 1 }
        val made = marks(john).single { it.selectedText == "관원이라" }
        assertEquals(first.indexOf("관원이라"), made.startOffset)
        assertEquals(MarkType.KEYWORD, made.markType)
        // 화면에 뜬 표시를 다시 누르면 지워진다.
        wait("study_markup_item_${made.id}")
        touch(first, "관원이라")
        until { marks(john).size == before }

        // 메모를 적고 다른 말과 이은 표시는 한 번 눌러서는 지워지지 않는다.
        val second = runBlocking { db.bibleDao().getVersesByBookChapter("요한복음", 3) }.first { it.verse == 2 }.text
        touch(second, "그가")
        compose.onNodeWithText(LanguageManager.getTranslation("study_markup_delete_title", "KO")).assertIsDisplayed()
        compose.onNodeWithText(LanguageManager.getTranslation("common_cancel", "KO")).performClick()
        compose.waitForIdle()
        assertEquals(before, marks(john).size)

        tap("study_tap_mode_link")
        touch(first, "니고데모라")
        touch(first, "하는")
        until { marks(john).size == before + 2 }
        val (subject, verb) = marks(john).let { all -> all.single { it.selectedText == "니고데모라" } to all.single { it.selectedText == "하는" } }
        assertEquals(MarkType.SUBJECT to MarkType.VERB, subject.markType to verb.markType)
        until {
            runBlocking { db.studyMarkupLinkDao().observeBySession(john).first() }.any { it.fromMarkupId == subject.id && it.toMarkupId == verb.id && it.linkType == LinkType.SUBJECT_VERB }
        }
    }

    /** 세로에서는 본문 아래에, 가로에서는 본문 옆에 단계가 놓인다. 자리가 바뀌어도 저장하기 전의 글이 남는다. */
    @Test
    @Config(qualifiers = "ko-w800dp-h1280dp-port-xhdpi")
    fun tablet_keepsTheWritingWhenTurned() = openStudy(prepare = { StudySample.fill(db) }) { john ->
        tap("tab_study")
        tap("study_session_card_$john")
        wait("study_passage")
        tap(StudyStep.APPLICATION.tag)
        wait("study_application_truth")
        compose.onNodeWithTag("study_application_truth").performScrollTo().performTextInput("성령으로 난다")
        for (turned in listOf("ko-w1280dp-h800dp-land-xhdpi", "ko-w800dp-h1280dp-port-xhdpi")) {
            RuntimeEnvironment.setQualifiers(turned)
            recreate()
            wait("study_application_truth")
            compose.waitForIdle()
            compose.onNodeWithTag("study_application_truth").performScrollTo().assertTextContains("성령으로 난다")
        }
    }

    /** 저장하기 전에 등을 켜도 쓰던 글이 남고, 그 글이 함께 저장된다. */
    @Test
    fun application_keepsTheWritingWhenTheLampIsLitFirst() = openStudy(prepare = { StudySample.fill(db) }) { john ->
        tap("tab_study")
        tap("study_session_card_$john")
        wait("study_passage")
        compose.onNodeWithTag(StudyStep.APPLICATION.tag).performScrollTo().performClick()
        tap("study_passage_fold")
        wait("study_application_truth")
        compose.onNodeWithTag("study_application_truth").performScrollTo().performTextInput("성령으로 난다")
        compose.onNodeWithTag("study_application_practiced_box").performScrollTo().performClick()
        until { runBlocking { db.studyApplicationDao().findBySession(john) }?.practiced == true }
        compose.waitForIdle()
        assertEquals("성령으로 난다", runBlocking { db.studyApplicationDao().findBySession(john) }?.truthStatement)
        compose.onNodeWithTag("study_application_truth").performScrollTo().assertTextContains("성령으로 난다")
    }

    @Test
    fun english_hasNoKoreanOutsideTheScripture() = openStudy(
        "EN", "COSMIC_NIGHT", "DARK", { StudySample.repository(db).createSession("Night visit", "요한복음", "John", 43, 3, 1, 3, 15).id }
    ) { john ->
        val scripture = runBlocking { db.bibleDao().getVersesByBookChapter("요한복음", 3) }.map { quoted(it.text) }.toSet()
        val hangul = Regex("[가-힣ㄱ-ㅎ]")
        fun texts(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(node.config.getOrNull(SemanticsProperties.StateDescription)) +
            node.children.flatMap(::texts)
        fun check(where: String) {
            val leaked = texts(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).filter { it !in scripture && (hangul in it || Regex("^[a-z]+(_[a-z]+)+$").matches(it)) }
            assertTrue("$where: $leaked", leaked.isEmpty())
        }
        tap("tab_study")
        wait("study_session_card_$john")
        check("list")
        tap("study_session_card_$john")
        wait("study_passage")
        for (step in StudyStep.entries) {
            compose.onNodeWithTag(step.tag).performScrollTo().performClick()
            compose.waitForIdle()
            check(step.name)
        }
        tap("study_report_generate")
        wait("study_report_preview_card")
        check("report")
    }
}
