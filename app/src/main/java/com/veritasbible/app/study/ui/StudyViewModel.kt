package com.veritasbible.app.study.ui

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.CharacterTagTarget
import com.veritasbible.app.study.data.LinkType
import com.veritasbible.app.study.data.PropositionStatus
import com.veritasbible.app.study.data.StudyApplication
import com.veritasbible.app.study.data.StudyCharacterTag
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyInterpretation
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyMarkupLink
import com.veritasbible.app.study.data.StudyObservation
import com.veritasbible.app.study.data.StudyOutlineNode
import com.veritasbible.app.study.data.StudyProposition
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.data.StudyThemeCheck
import com.veritasbible.app.study.repository.StudyRepository
import com.veritasbible.app.study.report.StudyMarkdownExporter
import com.veritasbible.app.study.report.StudyReportSnapshot
import com.veritasbible.app.util.LanguageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 연구 모듈 ViewModel.
 *
 * 기존 [com.veritasbible.app.ui.BibleViewModel]을 건드리지 않고
 * 별도 ViewModel로 격리한다. 본문 조회는 같은 Room DB를 공유한다.
 */
class StudyViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("veritas_bible_prefs", Context.MODE_PRIVATE)
    private val db = AppDatabase.getDatabase(application)
    private val bibleDao = db.bibleDao()
    private val repository: StudyRepository = StudyRepository(
        sessionDao = db.studySessionDao(),
        observationDao = db.studyObservationDao(),
        divisionDao = db.studyDivisionDao(),
        applicationDao = db.studyApplicationDao(),
        markupDao = db.studyMarkupDao(),
        markupLinkDao = db.studyMarkupLinkDao(),
        characterTagDao = db.studyCharacterTagDao(),
        interpretationDao = db.studyInterpretationDao(),
        themeCheckDao = db.studyThemeCheckDao(),
        propositionDao = db.studyPropositionDao(),
        outlineNodeDao = db.studyOutlineNodeDao()
    )

    val sessions: StateFlow<List<StudySession>> = repository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 연구마다 글이 적힌 단계. 목록에서 아홉 창에 불을 켤 때 쓴다. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val writtenSteps: StateFlow<Map<String, Set<StudyStep>>> = repository.observeSessions()
        .mapLatest { list -> list.associate { it.id to stepsOf(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _selectedSessionId = MutableStateFlow<String?>(null)
    val selectedSessionId: StateFlow<String?> = _selectedSessionId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedSession: StateFlow<StudySession?> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else repository.observeSession(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val observations: StateFlow<List<StudyObservation>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeObservations(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val divisions: StateFlow<List<StudyDivision>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeDivisions(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val applicationNote: StateFlow<StudyApplication?> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else repository.observeApplication(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val markups: StateFlow<List<StudyMarkup>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMarkups(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val markupLinks: StateFlow<List<StudyMarkupLink>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMarkupLinks(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val characterTags: StateFlow<List<StudyCharacterTag>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeCharacterTags(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val interpretations: StateFlow<List<StudyInterpretation>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeInterpretations(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val themeChecks: StateFlow<List<StudyThemeCheck>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeThemeChecks(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val propositions: StateFlow<List<StudyProposition>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observePropositions(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val outlineNodes: StateFlow<List<StudyOutlineNode>> = _selectedSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeOutlineNodes(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val sessionVerses: StateFlow<List<BibleVerse>> = selectedSession
        .flatMapLatest { session ->
            if (session == null) flowOf(emptyList())
            else flowOf(loadVersesForSession(session))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    /** 화면 언어로 알린다. */
    private fun say(key: String) {
        _message.value = LanguageManager.getTranslation(key, prefs.getString("app_language", "SYSTEM") ?: "SYSTEM")
    }

    /**
     * 저장소 일을 하나 한다. 실패하면 [failedKey] 로 짧게 알리고 원인은 기록에 남긴다.
     *
     * 연구 한 줄을 읽어 고쳐 쓰는 일이 겹치면 먼저 쓴 글이 지워지므로 부른 차례대로 하나씩 한다.
     */
    private val turn = Mutex()
    private fun work(failedKey: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                turn.withLock { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, failedKey, e)
                say(failedKey)
            }
        }
    }

    fun selectSession(id: String?) {
        _selectedSessionId.value = id
    }

    fun createSession(
        title: String,
        book: String,
        bookEn: String,
        bookId: Int,
        startChapter: Int,
        startVerse: Int,
        endChapter: Int,
        endVerse: Int,
        onCreated: (String) -> Unit = {}
    ) {
        work("study_msg_create_failed") {
            val session = repository.createSession(
                title = title,
                book = book,
                bookEn = bookEn,
                bookId = bookId,
                startChapter = startChapter,
                startVerse = startVerse,
                endChapter = endChapter,
                endVerse = endVerse
            )
            say("study_msg_created")
            onCreated(session.id)
        }
    }

    fun updateSessionMeta(
        sessionId: String,
        title: String? = null,
        mainTheme: String? = null,
        mainPropositionMemo: String? = null,
        currentStage: String? = null
    ) {
        work("study_msg_save_failed") {
            repository.updateSessionMeta(
                sessionId = sessionId,
                title = title,
                mainTheme = mainTheme,
                mainPropositionMemo = mainPropositionMemo,
                currentStage = currentStage
            )
        }
    }

    fun deleteSession(sessionId: String, onDeleted: () -> Unit = {}) {
        work("study_msg_delete_failed") {
            repository.deleteSession(sessionId)
            if (_selectedSessionId.value == sessionId) _selectedSessionId.value = null
            say("study_msg_deleted")
            onDeleted()
        }
    }

    fun addObservation(sessionId: String, answer: String, question: String = "") {
        if (answer.isBlank()) return
        work("study_msg_save_failed") {
            repository.addObservation(sessionId, answer.trim(), question)
        }
    }

    fun saveObservationTemplate(
        sessionId: String,
        questionKey: String,
        questionText: String,
        answer: String
    ) {
        work("study_msg_save_failed") {
            repository.upsertObservationTemplate(sessionId, questionKey, questionText, answer.trim())
        }
    }

    fun updateObservation(observation: StudyObservation) {
        work("study_msg_save_failed") {
            repository.updateObservation(observation)
        }
    }

    fun deleteObservation(observation: StudyObservation) {
        work("study_msg_delete_failed") {
            repository.deleteObservation(observation)
        }
    }

    fun addDivision(
        sessionId: String,
        title: String,
        startChapter: Int,
        startVerse: Int,
        endChapter: Int,
        endVerse: Int,
        summary: String? = null
    ) {
        if (title.isBlank()) return
        work("study_msg_save_failed") {
            repository.addDivision(
                sessionId = sessionId,
                title = title.trim(),
                startChapter = startChapter,
                startVerse = startVerse,
                endChapter = endChapter,
                endVerse = endVerse,
                summary = summary?.takeIf { it.isNotBlank() }
            )
        }
    }

    fun updateDivision(division: StudyDivision) {
        work("study_msg_save_failed") {
            repository.updateDivision(division)
        }
    }

    fun deleteDivision(division: StudyDivision) {
        work("study_msg_delete_failed") {
            repository.deleteDivision(division.id, division.sessionId)
        }
    }

    fun saveApplication(
        sessionId: String,
        truth: String,
        mirror: String,
        adjustment: String,
        actionPlan: String,
        dueDate: String? = null,
        practiced: Boolean? = null
    ) {
        work("study_msg_save_failed") {
            repository.saveApplication(
                sessionId = sessionId,
                truth = truth.trim(),
                mirror = mirror.trim(),
                adjustment = adjustment.trim(),
                actionPlan = actionPlan.trim(),
                dueDate = dueDate?.takeIf { it.isNotBlank() },
                practiced = practiced
            )
            say("study_msg_application_saved")
        }
    }

    fun toggleApplicationPracticed(sessionId: String) {
        work("study_msg_save_failed") {
            repository.toggleApplicationPracticed(sessionId)
        }
    }

    // ---------------- Markup ----------------

    fun addMarkup(
        sessionId: String,
        verse: BibleVerse,
        startOffset: Int,
        endOffset: Int,
        selectedText: String,
        markType: String,
        memo: String? = null
    ) {
        if (selectedText.isBlank() || startOffset >= endOffset) {
            say("study_msg_markup_empty")
            return
        }
        work("study_msg_save_failed") {
            repository.addMarkup(
                sessionId = sessionId,
                verseId = verse.id,
                book = verse.book,
                chapter = verse.chapter,
                verse = verse.verse,
                startOffset = startOffset,
                endOffset = endOffset,
                selectedText = selectedText,
                markType = markType,
                memo = memo
            )
        }
    }

    fun updateMarkupMemo(markupId: String, memo: String?) {
        work("study_msg_save_failed") {
            repository.updateMarkupMemo(markupId, memo)
        }
    }

    fun updateMarkupType(markupId: String, newType: String) {
        work("study_msg_save_failed") {
            repository.updateMarkupType(markupId, newType)
        }
    }

    fun deleteMarkup(markup: StudyMarkup) {
        work("study_msg_delete_failed") {
            repository.deleteMarkup(markup.id, markup.sessionId)
        }
    }

    /**
     * 본문 직접-탭 마킹 토글. [existingMarkupId] 가 있으면 그 마킹을 지우고,
     * 없으면 한 토큰을 [markType] 으로 새로 마킹한다.
     */
    fun toggleTokenMarkup(
        sessionId: String,
        verse: BibleVerse,
        startOffset: Int,
        endOffset: Int,
        selectedText: String,
        markType: String,
        existingMarkupId: String?
    ) {
        work("study_msg_save_failed") {
            if (existingMarkupId != null) {
                repository.deleteMarkup(existingMarkupId, sessionId)
            } else if (selectedText.isNotBlank() && endOffset > startOffset && repository.findMarkupAt(sessionId, verse.id, startOffset, endOffset) == null) {
                // 화면이 방금 만든 표시를 그리기 전에 또 누른 것이면 겹쳐 만들지 않는다.
                repository.addMarkup(
                    sessionId = sessionId,
                    verseId = verse.id,
                    book = verse.book,
                    chapter = verse.chapter,
                    verse = verse.verse,
                    startOffset = startOffset,
                    endOffset = endOffset,
                    selectedText = selectedText,
                    markType = markType
                )
            }
        }
    }

    /**
     * 본문 직접-탭 연결. 두 토큰을 [linkType] 으로 잇는다.
     * 각 토큰이 아직 마킹되지 않았으면([from/to]ExistingId 가 null) linkType 에
     * 대응하는 기본 타입으로 먼저 마킹한 뒤, 그 마킹 ID로 link 를 만든다.
     */
    fun connectTokens(
        sessionId: String,
        linkType: String,
        fromVerse: BibleVerse,
        fromStart: Int,
        fromEnd: Int,
        fromText: String,
        fromExistingId: String?,
        toVerse: BibleVerse,
        toStart: Int,
        toEnd: Int,
        toText: String,
        toExistingId: String?
    ) {
        work("study_msg_link_failed") {
            val (fromType, toType) = LinkType.defaultMarkTypes(linkType)
            val fromId = fromExistingId ?: repository.findMarkupAt(sessionId, fromVerse.id, fromStart, fromEnd)?.id ?: repository.addMarkup(
                sessionId = sessionId,
                verseId = fromVerse.id,
                book = fromVerse.book,
                chapter = fromVerse.chapter,
                verse = fromVerse.verse,
                startOffset = fromStart,
                endOffset = fromEnd,
                selectedText = fromText,
                markType = fromType
            ).id
            val toId = toExistingId ?: repository.findMarkupAt(sessionId, toVerse.id, toStart, toEnd)?.id ?: repository.addMarkup(
                sessionId = sessionId,
                verseId = toVerse.id,
                book = toVerse.book,
                chapter = toVerse.chapter,
                verse = toVerse.verse,
                startOffset = toStart,
                endOffset = toEnd,
                selectedText = toText,
                markType = toType
            ).id
            if (fromId == toId) {
                say("study_msg_link_same")
                return@work
            }
            val ok = repository.addMarkupLink(sessionId, fromId, toId, linkType)
            if (!ok) say("study_msg_link_exists")
        }
    }

    // ---------------- Markup links ----------------

    fun addMarkupLink(
        sessionId: String,
        fromMarkupId: String,
        toMarkupId: String,
        linkType: String,
        memo: String? = null
    ) {
        work("study_msg_link_failed") {
            val ok = repository.addMarkupLink(sessionId, fromMarkupId, toMarkupId, linkType, memo)
            if (!ok) say("study_msg_link_exists")
        }
    }

    fun deleteMarkupLink(link: StudyMarkupLink) {
        work("study_msg_delete_failed") {
            repository.deleteMarkupLink(link.id, link.sessionId)
        }
    }

    // ---------------- Character tags ----------------

    fun addCharacterTag(
        sessionId: String,
        targetType: String,
        targetId: String,
        tag: String,
        memo: String? = null
    ) {
        work("study_msg_save_failed") {
            val ok = repository.addCharacterTag(sessionId, targetType, targetId, tag, memo)
            if (!ok) say("study_msg_tag_exists")
        }
    }

    fun deleteCharacterTag(tag: StudyCharacterTag) {
        work("study_msg_delete_failed") {
            repository.deleteCharacterTag(tag.id, tag.sessionId)
        }
    }

    // ---------------- Interpretation ----------------

    fun addInterpretation(
        sessionId: String,
        keyword: String,
        plainMeaning: String,
        contextualMeaning: String,
        evidence: String,
        crossRefs: String,
        conclusion: String,
        linkedMarkupId: String? = null
    ) {
        val anyText = listOf(keyword, plainMeaning, contextualMeaning, evidence, crossRefs, conclusion)
            .any { it.isNotBlank() }
        if (!anyText) {
            say("study_msg_interpretation_empty")
            return
        }
        work("study_msg_save_failed") {
            repository.addInterpretation(
                sessionId = sessionId,
                keyword = keyword.trim(),
                plainMeaning = plainMeaning.trim(),
                contextualMeaning = contextualMeaning.trim(),
                evidence = evidence.trim(),
                crossRefs = crossRefs.trim(),
                conclusion = conclusion.trim(),
                linkedMarkupId = linkedMarkupId
            )
        }
    }

    fun updateInterpretation(note: StudyInterpretation) {
        work("study_msg_save_failed") {
            repository.updateInterpretation(note)
        }
    }

    fun deleteInterpretation(note: StudyInterpretation) {
        work("study_msg_delete_failed") {
            repository.deleteInterpretation(note.id, note.sessionId)
        }
    }

    // ---------------- Theme verification ----------------

    fun saveThemeCheck(sessionId: String, checkKey: String, isChecked: Boolean, note: String) {
        work("study_msg_save_failed") {
            repository.upsertThemeCheck(sessionId, checkKey, isChecked, note.trim())
        }
    }

    // ---------------- Proposition ----------------

    fun addProposition(
        sessionId: String,
        sentence: String,
        supportingRefs: String,
        reviewStatus: String = PropositionStatus.DRAFT,
        linkedMarkupIds: String? = null,
        linkedDivisionIds: String? = null
    ) {
        if (sentence.isBlank()) {
            say("study_msg_proposition_empty")
            return
        }
        work("study_msg_save_failed") {
            repository.addProposition(
                sessionId = sessionId,
                sentence = sentence.trim(),
                supportingRefs = supportingRefs.trim(),
                reviewStatus = reviewStatus,
                linkedMarkupIds = linkedMarkupIds,
                linkedDivisionIds = linkedDivisionIds
            )
        }
    }

    fun updateProposition(proposition: StudyProposition) {
        work("study_msg_save_failed") {
            repository.updateProposition(proposition)
        }
    }

    fun deleteProposition(proposition: StudyProposition) {
        work("study_msg_delete_failed") {
            repository.deleteProposition(proposition.id, proposition.sessionId)
        }
    }

    // ---------------- Outline ----------------

    fun addOutlineNode(
        sessionId: String,
        title: String,
        level: Int,
        parentId: String? = null,
        verseRange: String? = null,
        summary: String? = null,
        linkedDivisionId: String? = null
    ) {
        if (title.isBlank()) {
            say("study_msg_outline_empty")
            return
        }
        work("study_msg_save_failed") {
            repository.addOutlineNode(
                sessionId = sessionId,
                title = title.trim(),
                level = level,
                parentId = parentId,
                verseRange = verseRange?.takeIf { it.isNotBlank() },
                summary = summary?.takeIf { it.isNotBlank() },
                linkedDivisionId = linkedDivisionId
            )
        }
    }

    fun updateOutlineNode(node: StudyOutlineNode) {
        work("study_msg_save_failed") {
            repository.updateOutlineNode(node)
        }
    }

    fun deleteOutlineNode(node: StudyOutlineNode) {
        work("study_msg_delete_failed") {
            repository.deleteOutlineNode(node)
        }
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    // ---------------- Report export ----------------

    /**
     * 현재 선택된 세션의 모든 데이터를 [StudyReportSnapshot] 으로 모으고
     * Markdown 으로 직렬화한다. 외부 IO(파일/공유)는 호출자(UI)가 담당한다.
     *
     * 문구는 화면 언어([appLanguage])를 따른다.
     */
    fun buildMarkdownReport(appLanguage: String, onReady: (StudySession, String) -> Unit) {
        val sessionId = _selectedSessionId.value ?: run {
            say("study_msg_report_none")
            return
        }
        work("study_msg_report_failed") {
            val session = repository.observeSession(sessionId).first()
                ?: throw IllegalStateException("session not found")
            val observations = repository.observeObservations(sessionId).first()
            val markups = repository.observeMarkups(sessionId).first()
            val links = repository.observeMarkupLinks(sessionId).first()
            val divisions = repository.observeDivisions(sessionId).first()
            val tags = repository.observeCharacterTags(sessionId).first()
            val interpretations = repository.observeInterpretations(sessionId).first()
            val themeChecks = repository.observeThemeChecks(sessionId).first()
            val propositions = repository.observePropositions(sessionId).first()
            val outline = repository.observeOutlineNodes(sessionId).first()
            val applicationNote = repository.observeApplication(sessionId).first()
            val verses = loadVersesForSession(session)

            val tagsByDivision = tags
                .filter { it.targetType == CharacterTagTarget.DIVISION }
                .groupBy { it.targetId }

            val snapshot = StudyReportSnapshot(
                session = session,
                verses = verses,
                observations = observations,
                markups = markups,
                markupLinks = links,
                divisions = divisions,
                characterTagsByDivision = tagsByDivision,
                allCharacterTags = tags,
                interpretations = interpretations,
                themeChecks = themeChecks,
                propositions = propositions,
                outline = outline,
                application = applicationNote
            )

            val exporter = StudyMarkdownExporter(StudyMarkdownExporter.Labels.forLanguage(appLanguage))
            val markdown = exporter.export(snapshot)
            onReady(session, markdown)
        }
    }

    private suspend fun stepsOf(session: StudySession): Set<StudyStep> = writtenSteps(
        session, repository.observeObservations(session.id).first(), repository.observeMarkups(session.id).first(),
        repository.observeDivisions(session.id).first(), repository.observeInterpretations(session.id).first(),
        repository.observeThemeChecks(session.id).first(), repository.observePropositions(session.id).first(),
        repository.observeOutlineNodes(session.id).first(), repository.observeApplication(session.id).first()
    )

    private suspend fun loadVersesForSession(session: StudySession): List<BibleVerse> {
        val collected = mutableListOf<BibleVerse>()
        for (chapter in session.startChapter..session.endChapter) {
            val chapterVerses = bibleDao.getVersesByBookChapter(session.book, chapter)
            val filtered = chapterVerses.filter { verse ->
                val afterStart = if (chapter == session.startChapter) verse.verse >= session.startVerse else true
                val beforeEnd = if (chapter == session.endChapter) verse.verse <= session.endVerse else true
                afterStart && beforeEnd
            }
            collected.addAll(filtered)
        }
        return collected
    }

    companion object {
        private const val TAG = "StudyViewModel"

        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {
                val app = extras[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    ?: error("Application required")
                return StudyViewModel(app) as T
            }
        }
    }
}
