package com.veritasbible.app.study

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.veritasbible.app.study.data.CharacterTagTarget
import com.veritasbible.app.study.data.CharacterTagType
import com.veritasbible.app.study.data.LinkType
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.ObservationQuestion
import com.veritasbible.app.study.data.PropositionStatus
import com.veritasbible.app.study.data.StudyApplication
import com.veritasbible.app.study.data.StudyCharacterTag
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyInterpretation
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyMarkupLink
import com.veritasbible.app.study.data.StudyObservation
import com.veritasbible.app.study.data.StudyProposition
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.data.StudyThemeCheck
import com.veritasbible.app.study.data.ThemeCheckKey
import com.veritasbible.app.study.report.StudyMarkdownExporter
import com.veritasbible.app.study.report.StudyMarkdownExporter.Labels
import com.veritasbible.app.study.report.StudyReportSnapshot
import com.veritasbible.app.study.ui.StudyViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/** 화면 언어를 고르면 연구의 알림과 보고서도 그 언어로 나온다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyLanguageTest {

    /** 쓴 사람의 글은 모두 영어라, 한글이 나오면 앱이 넣은 말이다. */
    private fun snapshot(): StudyReportSnapshot {
        val session = StudySession(id = "s", title = "John 3 study", book = "요한복음", bookEn = "John", bookId = 43, startChapter = 3, startVerse = 1, endChapter = 3, endVerse = 8, mainTheme = "New birth")
        fun mark(id: String, type: String) = StudyMarkup(id = id, sessionId = "s", verseId = 1, book = "요한복음", chapter = 3, verse = 1, startOffset = 0, endOffset = 2, selectedText = id, markType = type)
        val division = StudyDivision(id = "d", sessionId = "s", title = "By night", startChapter = 3, startVerse = 1, endChapter = 3, endVerse = 2, summary = "He comes", orderIndex = 0)
        val tag = StudyCharacterTag(sessionId = "s", targetType = CharacterTagTarget.DIVISION, targetId = "d", tag = CharacterTagType.DEFINITION)
        return StudyReportSnapshot(
            session = session, verses = emptyList(),
            // 물음은 한국어 화면에서 저장한 것이다.
            observations = listOf(StudyObservation(sessionId = "s", questionKey = ObservationQuestion.REPEATED_WORD, questionText = "반복되는 단어는 무엇인가?", answer = "born")),
            markups = listOf(mark("Nicodemus", MarkType.SUBJECT), mark("came", MarkType.VERB)),
            markupLinks = listOf(StudyMarkupLink(sessionId = "s", fromMarkupId = "Nicodemus", toMarkupId = "came", linkType = LinkType.SUBJECT_VERB)),
            divisions = listOf(division), characterTagsByDivision = mapOf("d" to listOf(tag)), allCharacterTags = listOf(tag),
            interpretations = listOf(StudyInterpretation(sessionId = "s", plainMeaning = "a", contextualMeaning = "b", evidence = "c", crossRefs = "d", conclusion = "e")),
            themeChecks = listOf(StudyThemeCheck(sessionId = "s", checkKey = ThemeCheckKey.ALL.first(), isChecked = true)),
            propositions = listOf(StudyProposition(sessionId = "s", sentence = "One must be born again.", supportingRefs = "3:3", reviewStatus = PropositionStatus.REVIEWED)),
            outline = emptyList(), application = StudyApplication(sessionId = "s", actionPlan = "Read again", practiced = true)
        )
    }

    private val hangul = Regex("[가-힣]")
    private val rawValue = Regex("[a-z]+_[a-z_]+")

    @Test
    fun `english report has no korean and no stored keys`() {
        val md = StudyMarkdownExporter(Labels.forLanguage("EN")).export(snapshot())
        assertFalse(md, hangul.containsMatchIn(md))
        assertFalse(md, rawValue.containsMatchIn(md))
        assertTrue(md, md.contains("John 3:1-8"))
    }

    @Test
    fun `korean report from the app names everything in korean`() {
        val md = StudyMarkdownExporter(Labels.forLanguage("KO")).export(snapshot())
        assertFalse(md, rawValue.containsMatchIn(md))
        for (word in listOf("요한복음 3:1-8", "반복되는 단어는 무엇인가?", "`주어`", "`주어 ↔ 동사`", "성격: 정의", "본문 전체를 포괄하는가?", "(검토 완료)", "근거 구절: 3:3")) assertTrue("$word\n$md", md.contains(word))
    }

    @Test
    fun `system language follows the device`() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertTrue(StudyMarkdownExporter(Labels.forLanguage("SYSTEM")).export(snapshot()).contains("## Main theme"))
            Locale.setDefault(Locale.KOREA)
            assertTrue(StudyMarkdownExporter(Labels.forLanguage("SYSTEM")).export(snapshot()).contains("## 핵심주제"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `notices follow the language chosen in the app`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = app.getSharedPreferences("veritas_bible_prefs", Context.MODE_PRIVATE)
        val viewModel = StudyViewModel(app)
        fun notice(language: String): String? {
            prefs.edit().putString("app_language", language).commit()
            viewModel.addProposition("s", " ", "")
            return viewModel.message.value
        }
        assertEquals("Write the proposition first", notice("EN"))
        assertEquals("명제를 적어 주세요", notice("KO"))
    }
}
