package com.veritasbible.app.study

import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyOutlineNode
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.report.InlineRun
import com.veritasbible.app.study.report.StudyMarkdownExporter
import com.veritasbible.app.study.report.StudyReportSnapshot
import com.veritasbible.app.study.report.breakLines
import com.veritasbible.app.study.report.inlineRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 보고서의 차례와 깊이, PDF 에 옮길 때의 글자. */
class StudyReportTextTest {
    private val session = StudySession(
        id = "s", title = "연구", book = "요한복음", bookEn = "John", bookId = 43,
        startChapter = 1, startVerse = 1, endChapter = 2, endVerse = 3
    )

    private fun report(markups: List<StudyMarkup> = emptyList(), outline: List<StudyOutlineNode> = emptyList()) = StudyMarkdownExporter().export(
        StudyReportSnapshot(
            session, emptyList(), emptyList(), markups, emptyList(), emptyList(), emptyMap(), emptyList(),
            emptyList(), emptyList(), emptyList(), outline, null, generatedAt = 0
        )
    )

    private fun mark(chapter: Int, verse: Int, start: Int, text: String) = StudyMarkup(
        sessionId = "s", verseId = 1, book = "요한복음", chapter = chapter, verse = verse,
        startOffset = start, endOffset = start + text.length, selectedText = text, markType = MarkType.SUBJECT
    )

    @Test
    fun markupsFollowTheOrderOfTheText() {
        val md = report(markups = listOf(mark(2, 1, 0, "다섯"), mark(1, 10, 0, "넷"), mark(1, 2, 9, "셋"), mark(1, 2, 0, "둘"), mark(1, 1, 0, "하나")))
        val at = listOf("하나", "둘", "셋", "넷", "다섯").map { md.indexOf("“$it”") }
        assertEquals(at.sorted(), at)
        assertTrue(at.first() > 0)
    }

    @Test
    fun outlineKeepsTheChosenDepth() {
        val md = report(
            outline = listOf(
                StudyOutlineNode(sessionId = "s", title = "큰 대목", level = 0, orderIndex = 0),
                StudyOutlineNode(sessionId = "s", title = "작은 대목", level = 1, orderIndex = 1, summary = "줄거리"),
                StudyOutlineNode(sessionId = "s", title = "더 작은 대목", level = 2, orderIndex = 2)
            )
        )
        assertTrue(md, md.contains("\n- 큰 대목\n  - 작은 대목\n    - 줄거리\n    - 더 작은 대목\n"))
    }

    @Test
    fun pdfTextHasNoMarkdownSigns() {
        assertEquals(listOf(InlineRun("본문", true), InlineRun(": 요한복음 1:1", false)), inlineRuns("**본문**: 요한복음 1:1"))
        assertEquals(listOf(InlineRun("주어 “그가”", false)), inlineRuns("`주어` “그가”"))
        assertEquals(listOf(InlineRun("역`따옴표\\", false)), inlineRuns("역\\`따옴표\\\\"))
    }

    @Test
    fun linesBreakAtSpacesAndLoseNothing() {
        val text = "태초에 말씀이 계시니라 이말씀이하나님과함께계셨으니"
        val lines = breakLines(text, FloatArray(text.length) { 1f }, 9f).map { text.substring(it) }
        assertEquals(text, lines.joinToString(""))
        assertEquals("태초에 말씀이 ", lines[0])
        assertTrue(lines.all { it.trimEnd().length <= 9 })
    }
}
