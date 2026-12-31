package com.veritasbible.app.study

import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.StudyApplication
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyInterpretation
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyObservation
import com.veritasbible.app.study.data.StudyOutlineNode
import com.veritasbible.app.study.data.StudyProposition
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.data.StudyStage
import com.veritasbible.app.study.ui.PassageState
import com.veritasbible.app.study.ui.StudyStep
import com.veritasbible.app.study.ui.TapMode
import com.veritasbible.app.study.ui.Word
import com.veritasbible.app.study.ui.formatRange
import com.veritasbible.app.study.ui.isoToMillis
import com.veritasbible.app.study.ui.marked
import com.veritasbible.app.study.ui.millisToIso
import com.veritasbible.app.study.ui.outlineOrder
import com.veritasbible.app.study.ui.rangeText
import com.veritasbible.app.study.ui.tokenize
import com.veritasbible.app.study.ui.verseSpan
import com.veritasbible.app.study.ui.wordAt
import com.veritasbible.app.study.ui.writtenSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudyLogicTest {
    private val session = StudySession(id = "s", title = "연구", book = "요한복음", bookEn = "John", bookId = 43, startChapter = 3, startVerse = 1, endChapter = 3, endVerse = 8)

    private fun verse(id: Int, chapter: Int, verse: Int) = BibleVerse(id = id, book = "요한복음", bookEn = "John", bookId = 43, chapter = chapter, verse = verse, text = "본문", textEn = "Text")
    private fun division(sc: Int, sv: Int, ec: Int, ev: Int) = StudyDivision(sessionId = "s", title = "단락", startChapter = sc, startVerse = sv, endChapter = ec, endVerse = ev, orderIndex = 0)
    private fun node(id: String, level: Int, order: Int, parent: String? = null) = StudyOutlineNode(id = id, sessionId = "s", parentId = parent, level = level, title = id, orderIndex = order)

    // ---- 단계 ----

    @Test
    fun `every stored stage opens a step`() {
        for (step in StudyStep.entries) assertEquals(step, StudyStep.of(step.stage))
        assertEquals(StudyStep.OBSERVATION, StudyStep.of(StudyStage.PREPARATION))
        assertEquals(StudyStep.DIVISION, StudyStep.of(StudyStage.CHARACTERIZATION))
        assertEquals(StudyStep.OBSERVATION, StudyStep.of("모르는 값"))
    }

    @Test
    fun `a step is lit only when something is written there`() {
        val blank = listOf(StudyObservation(sessionId = "s", questionKey = "tone", answer = "  "))
        assertEquals(emptySet<StudyStep>(), writtenSteps(session, blank, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), StudyApplication(sessionId = "s")))
        assertEquals(setOf(StudyStep.THEME), writtenSteps(session.copy(mainTheme = "거듭남"), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null))
    }

    @Test
    fun `the report lights up after the other eight`() {
        val mark = StudyMarkup(sessionId = "s", verseId = 1, book = "요한복음", chapter = 3, verse = 1, startOffset = 0, endOffset = 2, selectedText = "본문", markType = MarkType.SUBJECT)
        fun steps(application: StudyApplication?) = writtenSteps(
            session.copy(mainTheme = "거듭남"), listOf(StudyObservation(sessionId = "s", answer = "밤")), listOf(mark), listOf(division(3, 1, 3, 8)),
            listOf(StudyInterpretation(sessionId = "s", keyword = "거듭")), emptyList(), listOf(StudyProposition(sessionId = "s", sentence = "문장")), listOf(node("a", 0, 0)), application
        )
        assertEquals(StudyStep.entries.toSet() - StudyStep.APPLICATION - StudyStep.REPORT, steps(null))
        assertEquals(StudyStep.entries.toSet(), steps(StudyApplication(sessionId = "s", actionPlan = "아침마다")))
    }

    // ---- 개요와 단락 ----

    @Test
    fun `outline keeps the order it was written in`() {
        // 저장소는 층이 같은 것끼리 모아 준다.
        val stored = listOf(node("대지1", 0, 0), node("대지2", 0, 2), node("소지", 1, 1))
        assertEquals(listOf("대지1", "소지", "대지2"), outlineOrder(stored).map { it.id })
    }

    @Test
    fun `outline puts children under their parent and never drops an item`() {
        val stored = listOf(node("a", 0, 0), node("b", 0, 1), node("a1", 1, 0, "a"), node("lost", 1, 0, "없는 부모"))
        assertEquals(listOf("a", "a1", "b", "lost"), outlineOrder(stored).map { it.id })
    }

    @Test
    fun `division covers the verses it names`() {
        val verses = (1..5).map { verse(it, 3, it) } + (1..3).map { verse(5 + it, 4, it) }
        assertEquals(1..3, verseSpan(verses, division(3, 2, 3, 4)))
        assertEquals(3..6, verseSpan(verses, division(3, 4, 4, 2)))
        assertEquals(0..7, verseSpan(verses, division(1, 1, 9, 9)))
        assertNull(verseSpan(verses, division(5, 1, 5, 2)))
        assertNull(verseSpan(verses, division(4, 2, 3, 1)))
    }

    @Test
    fun `ranges are written once`() {
        assertEquals("3:1–8", rangeText(division(3, 1, 3, 8)))
        assertEquals("3:16", rangeText(division(3, 16, 3, 16)))
        assertEquals("3:1 – 4:2", rangeText(division(3, 1, 4, 2)))
        assertEquals("요한복음 3:1–8", formatRange(session))
        assertEquals("John 3:1–8", formatRange(session, "EN"))
    }

    // ---- 본문 누르기 ----

    @Test
    fun `a tap between words takes the word before it`() {
        val words = tokenize("태초에 말씀이 계시니라")
        assertEquals("태초에", wordAt(words, 0)?.text)
        assertEquals("태초에", wordAt(words, 3)?.text)
        assertEquals("말씀이", wordAt(words, 4)?.text)
        assertEquals("계시니라", wordAt(words, 99)?.text)
        assertNull(wordAt(emptyList(), 0))
    }

    @Test
    fun `linking takes two taps and a second tap on the same word lets go`() {
        val a = Word(verse(1, 3, 1), 0, 2, "본문", null)
        val b = Word(verse(2, 3, 2), 0, 2, "본문", null)
        val marked = mutableListOf<Word>()
        val linked = mutableListOf<Pair<Word, Word>>()
        val state = PassageState()
        fun tap(w: Word) = state.tap(w, { marked += it }, { x, y -> linked += x to y })

        tap(a)
        assertEquals(0, marked.size + linked.size)
        state.choose(TapMode.MARK)
        tap(a)
        assertEquals(listOf(a), marked)

        state.choose(TapMode.LINK)
        tap(a)
        assertEquals(a, state.pending)
        tap(a)
        assertNull(state.pending)
        tap(a)
        tap(b)
        assertEquals(listOf(a to b), linked)
        assertNull(state.pending)

        tap(a)
        state.back()
        assertEquals(TapMode.LINK to null, state.mode to state.pending)
        state.back()
        assertEquals(TapMode.READ, state.mode)
    }

    // ---- 보고서와 날짜 ----

    @Test
    fun `report marks become shapes`() {
        assertEquals("본문 범위: 요한복음 3:1", marked("**본문 범위**: 요한복음 3:1").text)
        assertEquals("주어 “태초에”", marked("`주어` “태초에”").text)
        assertEquals("쓴 사람의 `기호`", marked("쓴 사람의 \\`기호\\`").text)
        assertEquals("● 본문 전체", marked("[x] 본문 전체").text)
        assertEquals("○ 본문 전체", marked("[ ] 본문 전체").text)
        assertEquals("말씀이 사람이 되심", marked("_말씀이 사람이 되심_").text)
    }

    @Test
    fun `check date survives the picker`() {
        assertEquals("2026-06-01", isoToMillis("2026-06-01")?.let(::millisToIso))
        assertNull(isoToMillis(""))
        assertNull(isoToMillis("다음 주 월요일"))
    }
}
