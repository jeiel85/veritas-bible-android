package com.veritasbible.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.data.BookCatalogEntry
import com.veritasbible.app.data.Note
import com.veritasbible.app.data.ReaderPreferences
import com.veritasbible.app.data.ReadingGoal
import com.veritasbible.app.data.ReadingLog
import com.veritasbible.app.data.ReadingSessionPolicy
import com.veritasbible.app.repository.BibleRepository
import com.veritasbible.app.util.LanguageManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class BibleViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    private val repository = BibleRepository(
        application.applicationContext,
        db.bibleDao(),
        db.noteDao(),
        db.userDao(),
        db
    )
    private val prefs = application.getSharedPreferences("veritas_bible_prefs", android.content.Context.MODE_PRIVATE)
    private val readerPrefs = ReaderPreferences(prefs)

    // Onboarding status flow
    private val _isOnboardingCompleted = MutableStateFlow(prefs.getBoolean("onboarding_completed", false))
    val isOnboardingCompleted: StateFlow<Boolean> = _isOnboardingCompleted.asStateFlow()

    // Bible Download Status Flow
    private val _isBibleDownloaded = MutableStateFlow(false)
    val isBibleDownloaded: StateFlow<Boolean> = _isBibleDownloaded.asStateFlow()

    // Download state variables for dynamic Onboarding / Settings feedback
    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _downloadStatus = MutableStateFlow("")
    val downloadStatus: StateFlow<String> = _downloadStatus.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    // Theme Customizer Choice (SYSTEM, LIGHT, DARK)
    private val _themeMode = MutableStateFlow(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    // App Language Preference (SYSTEM, KO, EN)
    private val _appLanguage = MutableStateFlow(prefs.getString("app_language", "SYSTEM") ?: "SYSTEM")
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    // Initial Loading State
    private val _isPrepopulating = MutableStateFlow(true)
    val isPrepopulating: StateFlow<Boolean> = _isPrepopulating.asStateFlow()

    // Reader display settings. 앱을 다시 켜도 유지되도록 prefs 에 저장한다.
    private val _readerFontSize = MutableStateFlow(readerPrefs.fontSize)
    val readerFontSize: StateFlow<Int> = _readerFontSize.asStateFlow()

    /** `ReadTheme` enum 이름. */
    private val _readerTheme = MutableStateFlow(readerPrefs.readerTheme)
    val readerTheme: StateFlow<String> = _readerTheme.asStateFlow()

    /** `TranslationMode` enum 이름. */
    private val _translationMode = MutableStateFlow(readerPrefs.translationMode)
    val translationMode: StateFlow<String> = _translationMode.asStateFlow()

    // Navigation and Selection State. 마지막으로 읽던 책·장에서 시작한다.
    private val _currentBook = MutableStateFlow(readerPrefs.lastBook)
    val currentBook: StateFlow<String> = _currentBook.asStateFlow()

    private val _currentChapter = MutableStateFlow(readerPrefs.lastChapter)
    val currentChapter: StateFlow<Int> = _currentChapter.asStateFlow()

    /** 검색 결과·메모에서 넘어왔을 때 리더가 스크롤해 보여 줄 절. 스크롤하면 비운다. */
    private val _pendingScrollVerse = MutableStateFlow<VerseTarget?>(null)
    val pendingScrollVerse: StateFlow<VerseTarget?> = _pendingScrollVerse.asStateFlow()

    val availableBooks: StateFlow<List<String>> = repository.availableBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _availableChapters = MutableStateFlow<List<Int>>(listOf(1))
    val availableChapters: StateFlow<List<Int>> = _availableChapters.asStateFlow()

    // 한·영 책 이름 카탈로그. 영어 모드에서 책 이름을 영어로 표시할 때 사용.
    private val _bookCatalog = MutableStateFlow<List<BookCatalogEntry>>(emptyList())
    val bookCatalog: StateFlow<List<BookCatalogEntry>> = _bookCatalog.asStateFlow()

    private val _bookKoToEn = MutableStateFlow<Map<String, String>>(emptyMap())
    val bookKoToEn: StateFlow<Map<String, String>> = _bookKoToEn.asStateFlow()

    /** 표시용 책 이름. KO 면 한국어, EN 이면 매핑된 영어(없으면 한국어 fallback). */
    fun displayBook(koBook: String): String {
        if (!LanguageManager.isEnglish(_appLanguage.value)) return koBook
        return _bookKoToEn.value[koBook] ?: koBook
    }

    private fun text(key: String): String = LanguageManager.getTranslation(key, _appLanguage.value)

    private fun text(key: String, vararg args: Any?): String =
        LanguageManager.format(key, _appLanguage.value, *args)

    // Reactive Chapter Verses
    @OptIn(ExperimentalCoroutinesApi::class)
    val currentVerses: StateFlow<List<BibleVerse>> = combine(_currentBook, _currentChapter) { book, chapter ->
        Pair(book, chapter)
    }.flatMapLatest { (book, chapter) ->
        repository.getVersesByChapter(book, chapter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Reading Timer & Performance Log
    private val _currentSessionSeconds = MutableStateFlow(0L)
    val currentSessionSeconds: StateFlow<Long> = _currentSessionSeconds.asStateFlow()

    // Search Query & States
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<BibleVerse>> = _searchQuery
        .debounce(300)
        .flatMapLatest { query ->
            if (query.trim().length < 2) flowOf(emptyList())
            else repository.searchVerses(query)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Notes mapped cleanly
    val allNotes: StateFlow<List<Note>> = repository.allNotesEncrypted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Logs & Goals Dashboard metrics
    val readingLogs: StateFlow<List<ReadingLog>> = repository.allLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readingGoal: StateFlow<ReadingGoal?> = repository.currentGoal
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // User Operations Feedback
    private val _operationsMessage = MutableStateFlow<String?>(null)
    val operationsMessage: StateFlow<String?> = _operationsMessage.asStateFlow()

    init {
        viewModelScope.launch {
            _isPrepopulating.value = true

            val existing = db.bibleDao().countVerses()
            // 0 뿐 아니라 첫 실행 가져오기가 중간에 끊겨 일부만 들어간 경우에도 이어서 채운다.
            if (com.veritasbible.app.data.BibleDataPrepopulator.needsPrepopulation(existing)) {
                // First launch: stream bundled bible.json into Room with real progress
                _downloadStatus.value = text("vm_prepare_library")
                repository.ensurePrepopulated { progress, _ ->
                    _downloadProgress.value = progress
                }
                _downloadProgress.value = 1f
                _downloadStatus.value = ""
            }

            _isBibleDownloaded.value = db.bibleDao().countVerses() > 0
            restoreLastPosition()
            refreshBookCatalog()
            // v5→v6 마이그레이션 직후 또는 누락된 경우 단락 마커를 채워준다.
            try {
                com.veritasbible.app.data.BibleDataPrepopulator
                    .syncParagraphMarksIfNeeded(application.applicationContext, db.bibleDao())
            } catch (_: Exception) {
                // 단락 표시는 보조 기능이므로 실패해도 앱 동작에 영향 없음.
            }
            _isPrepopulating.value = false

            // Core initial goal setting if blank
            val goalFlowValue = repository.currentGoal.first()
            if (goalFlowValue == null) {
                repository.updateReadingGoal(BibleRepository.DEFAULT_GOAL_CHAPTERS)
            }
        }
    }

    // Onboarding & Theme Methods
    fun completeOnboarding() {
        prefs.edit().putBoolean("onboarding_completed", true).apply()
        _isOnboardingCompleted.value = true
    }

    fun resetOnboarding() {
        prefs.edit().putBoolean("onboarding_completed", false).apply()
        _isOnboardingCompleted.value = false
    }

    fun setThemeMode(mode: String) {
        prefs.edit().putString("theme_mode", mode).apply()
        _themeMode.value = mode
    }

    fun setAppLanguage(lang: String) {
        prefs.edit().putString("app_language", lang).apply()
        _appLanguage.value = lang
    }

    fun changeReaderFontSize(delta: Int) {
        val next = (_readerFontSize.value + delta)
            .coerceIn(ReaderPreferences.MIN_FONT_SIZE, ReaderPreferences.MAX_FONT_SIZE)
        readerPrefs.fontSize = next
        _readerFontSize.value = next
    }

    fun setReaderTheme(themeName: String) {
        readerPrefs.readerTheme = themeName
        _readerTheme.value = themeName
    }

    fun setTranslationMode(modeName: String) {
        readerPrefs.translationMode = modeName
        _translationMode.value = modeName
    }

    // Initialize bundled Bible into local Room with real progress
    fun downloadBibleData(onComplete: () -> Unit = {}) {
        if (_isDownloading.value) return
        viewModelScope.launch {
            _isDownloading.value = true
            _downloadProgress.value = 0f
            _downloadStatus.value = text("vm_loading_bundled")

            repository.prepopulateBible { progress, label ->
                _downloadProgress.value = progress
                _downloadStatus.value = text("vm_importing_verses", label)
            }

            restoreLastPosition()
            _downloadProgress.value = 1f
            _downloadStatus.value = text("vm_setup_complete")
            _isBibleDownloaded.value = true
            _isDownloading.value = false
            onComplete()
        }
    }

    // Admin reset to re-import bundled scripture
    fun clearBibleData() {
        viewModelScope.launch {
            _isPrepopulating.value = true
            repository.clearBibleData()
            _isBibleDownloaded.value = false
            _isPrepopulating.value = false
            setOperationsMessage(text("vm_bible_cleared"))
        }
    }

    // ------------------ READER ACTIONS ------------------

    private var chaptersListJob: kotlinx.coroutines.Job? = null

    /**
     * 책과 장을 함께 고른다. 장은 코루틴 밖에서 즉시 설정한다.
     * 예전에는 장 목록을 IO 에서 읽은 뒤 장을 1 로 덮어써서, 검색 결과·메모의
     * "본문으로 이동"(selectBook 직후 selectChapter)이 항상 1장으로 가는 문제가 있었다.
     */
    fun selectBook(book: String, chapter: Int = 1) {
        moveTo(book, chapter)
        chaptersListJob?.cancel()
        chaptersListJob = viewModelScope.launch {
            updateChaptersList(book)
        }
    }

    /** 검색 결과·메모의 "본문으로 이동": 그 장을 열고 리더가 [verse] 절까지 스크롤하게 한다. */
    fun openVerse(book: String, chapter: Int, verse: Int) {
        selectBook(book, chapter)
        _pendingScrollVerse.value = VerseTarget(book, chapter, verse)
    }

    fun consumePendingScroll() {
        _pendingScrollVerse.value = null
    }

    /**
     * 읽는 위치를 바꾼다. 떠나는 장의 읽기 기록을 먼저 남기고(새 장의 절 수가 섞이지 않게),
     * 다음 실행 때 이어 읽을 수 있도록 위치를 저장한다.
     */
    private fun moveTo(book: String, chapter: Int) {
        if (book != _currentBook.value || chapter != _currentChapter.value) {
            commitReadingSession()
            _pendingScrollVerse.value = null
        }
        _currentBook.value = book
        _currentChapter.value = chapter
        readerPrefs.saveLastPosition(book, chapter)
    }

    /** 저장된 위치가 지금 DB 에 없는 책·장이면 기본 위치(요한복음 1장)로 돌린다. */
    private suspend fun restoreLastPosition() {
        val chapters = repository.getChapters(_currentBook.value)
        when {
            chapters.isEmpty() -> {
                _currentBook.value = ReaderPreferences.DEFAULT_BOOK
                _currentChapter.value = 1
            }
            _currentChapter.value !in chapters -> _currentChapter.value = chapters.first()
        }
        updateChaptersList(_currentBook.value)
    }

    private suspend fun updateChaptersList(book: String) {
        val chapters = repository.getChapters(book)
        _availableChapters.value = if (chapters.isEmpty()) listOf(1) else chapters
    }

    private suspend fun refreshBookCatalog() {
        val catalog = repository.getBookCatalog()
        _bookCatalog.value = catalog
        _bookKoToEn.value = catalog.associate { it.ko to it.en }
    }

    suspend fun getVerseCount(book: String, chapter: Int): Int = repository.getVerseCount(book, chapter)

    /** UI 가 특정 책의 장 목록을 즉시 받아야 할 때 사용 (연구 범위 선택 등). */
    suspend fun repositoryChaptersFor(book: String): List<Int> = repository.getChapters(book)

    fun selectChapter(chapter: Int) {
        moveTo(_currentBook.value, chapter)
    }

    fun toggleHighlight(verseId: Int, colorHex: String?) {
        viewModelScope.launch {
            repository.updateVerseHighlight(verseId, _currentBook.value, _currentChapter.value, colorHex)
        }
    }

    // Timer tracking. 리더가 화면에 보이고 본문이 떠 있는 동안에만 1초씩 호출된다.
    fun incrementSessionTime() {
        if (currentVerses.value.isNotEmpty()) {
            _currentSessionSeconds.value += 1
        }
    }

    /**
     * 지금 보고 있는 장에 머문 시간을 읽기 기록으로 남기고 타이머를 0 으로 돌린다.
     * 장을 바꾸기 직전, 리더 탭을 떠날 때, 앱이 뒤로 갈 때 호출된다.
     * 얼마나 인정할지는 [ReadingSessionPolicy] 가 정한다.
     */
    fun commitReadingSession() {
        val seconds = _currentSessionSeconds.value
        _currentSessionSeconds.value = 0L
        if (seconds <= 0L) return

        val book = _currentBook.value
        val chapter = _currentChapter.value
        val verses = currentVerses.value
        // 화면의 절 목록이 아직 이전 장 것이면 절 수를 알 수 없으므로 인정하지 않는다.
        val verseCount = if (verses.firstOrNull()?.let { it.book == book && it.chapter == chapter } == true) {
            verses.size
        } else {
            0
        }
        val today = BibleRepository.todayString()
        val outcome = ReadingSessionPolicy.evaluate(
            verseCount = verseCount,
            seconds = seconds,
            alreadyCredited = readerPrefs.creditedVerses(today, book, chapter)
        )
        if (outcome.isEmpty) return
        readerPrefs.recordCredit(today, book, chapter, outcome.creditedTotal)
        viewModelScope.launch {
            repository.addReadingLog(outcome.verses, outcome.chapters, outcome.seconds)
        }
    }

    // ------------------ NOTES ACTIONS ------------------

    fun saveNote(verseId: Int, book: String, chapter: Int, verse: Int, textContent: String) {
        viewModelScope.launch {
            repository.saveNoteWithEncryption(verseId, book, chapter, verse, textContent)
            setOperationsMessage(text("vm_note_saved"))
        }
    }

    fun deleteNote(noteId: Int) {
        viewModelScope.launch {
            repository.deleteNoteById(noteId)
            setOperationsMessage(text("vm_note_deleted"))
        }
    }

    // ------------------ SEARCH ACTIONS ------------------

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // ------------------ GOAL ACTIONS ------------------

    fun setReadingGoal(targetChapters: Int) {
        viewModelScope.launch {
            repository.updateReadingGoal(targetChapters)
            setOperationsMessage(text("vm_goal_updated", targetChapters))
        }
    }

    /** 설정의 "모두 삭제": 메모·하이라이트·독서 기록을 지우고 목표를 기본값으로 되돌린다. */
    fun wipeAllUserData() {
        viewModelScope.launch {
            try {
                repository.wipeAllUserData()
                readerPrefs.clearReadingCredits()
                _currentSessionSeconds.value = 0L
                setOperationsMessage(text("vm_all_data_wiped"))
            } catch (e: Exception) {
                setOperationsMessage(text("vm_wipe_failed", e.localizedMessage ?: e.javaClass.simpleName))
            }
        }
    }

    // ------------------ SOVEREIGN BACKUPS AND SHARES ------------------

    fun exportBackup(password: String, onExported: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val cipherString = repository.exportEncryptedBackup(password)
                onExported(cipherString)
                setOperationsMessage(text("vm_backup_created"))
            } catch (e: Exception) {
                setOperationsMessage(text("vm_backup_failed", e.localizedMessage ?: e.javaClass.simpleName))
            }
        }
    }

    fun importBackup(encryptedData: String, password: String, wipeStudyFirst: Boolean = false) {
        viewModelScope.launch {
            val success = repository.importEncryptedBackup(encryptedData, password, wipeStudyFirst)
            if (success) {
                // 복원된 독서 기록과 겹치지 않도록 오늘 인정한 절 수는 새로 센다.
                readerPrefs.clearReadingCredits()
                setOperationsMessage(text(if (wipeStudyFirst) "vm_restore_done_wiped" else "vm_restore_done"))
                // 보던 책·장은 그대로 두고 장 목록만 다시 읽는다(예전에는 1장으로 돌아갔다).
                selectBook(_currentBook.value, _currentChapter.value)
            } else {
                setOperationsMessage(text("vm_restore_failed"))
            }
        }
    }

    fun setOperationsMessage(msg: String?) {
        _operationsMessage.value = msg
    }
}

/** 리더가 스크롤해 보여 줄 절. */
data class VerseTarget(val book: String, val chapter: Int, val verse: Int)

/**
 * 리더의 LazyColumn 에서 [target] 절이 놓인 항목 위치.
 * 0번 항목은 장 제목이라 절은 1번부터다.
 *
 * @return [verses] 가 아직 그 장의 본문이 아니면 null(본문이 뜰 때까지 기다린다).
 *   그 장인데 해당 절이 없으면 0(장 맨 위).
 */
fun verseItemIndex(verses: List<BibleVerse>, target: VerseTarget): Int? {
    val first = verses.firstOrNull() ?: return null
    if (first.book != target.book || first.chapter != target.chapter) return null
    val index = verses.indexOfFirst { it.verse == target.verse }
    return if (index >= 0) index + 1 else 0
}
