package com.veritasbible.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.data.BackupFile
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.data.BookCatalogEntry
import com.veritasbible.app.data.Note
import com.veritasbible.app.data.ReadChapters
import com.veritasbible.app.data.ReaderPreferences
import com.veritasbible.app.data.ReadingGoal
import com.veritasbible.app.data.ReadingLog
import com.veritasbible.app.data.ReadingSessionPolicy
import com.veritasbible.app.repository.BibleRepository
import com.veritasbible.app.util.LanguageManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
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
    private val readChapterStore = ReadChapters(prefs)

    /** 다 읽은 장(책 번호 → 장 번호). 창의 유리에 불이 드는 기준. */
    private val _readChapters = MutableStateFlow(readChapterStore.all())
    val readChapters: StateFlow<Map<Int, Set<Int>>> = _readChapters.asStateFlow()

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

    /** 읽기 화면의 벽. 고른 적이 없으면 앱의 밝기와 같은 벽에서 시작한다. */
    private val _readerTheme = MutableStateFlow(
        if (readerPrefs.hasReaderTheme || !startsDark(application)) readerPrefs.readerTheme else "COSMIC_NIGHT"
    )
    val readerTheme: StateFlow<String> = _readerTheme.asStateFlow()

    /** `TranslationMode` enum 이름. */
    private val _translationMode = MutableStateFlow(readerPrefs.translationMode)
    val translationMode: StateFlow<String> = _translationMode.asStateFlow()

    /** 단락으로 잇지 않고 절마다 줄을 바꿀지. */
    private val _verseByVerse = MutableStateFlow(readerPrefs.verseByVerse)
    val verseByVerse: StateFlow<Boolean> = _verseByVerse.asStateFlow()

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

    /** 지금 책의 번호. 카탈로그를 읽기 전에는 화면에 떠 있는 절에서 얻고, 둘 다 없으면 0. */
    val currentBookId: StateFlow<Int> by lazy {
        combine(_currentBook, _bookCatalog, currentVerses) { book, catalog, verses ->
            catalog.firstOrNull { it.ko == book }?.bookId
                ?: verses.firstOrNull()?.takeIf { it.book == book }?.bookId
                ?: 0
        }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    }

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

    /** 하이라이트한 절 전부(성경 차례). 노트 화면이 보여 준다. */
    val highlightedVerses: StateFlow<List<BibleVerse>> = repository.highlightedVerses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
        // 처음 쓰는 사람은 앱 언어의 본문 하나로 시작한다. 쓰던 사람은 여기를 지나지 않아 보던 대로 남는다.
        if (!readerPrefs.hasTranslationMode) setTranslationMode(if (LanguageManager.isEnglish(_appLanguage.value)) "ENGLISH" else "KOREAN")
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

    fun setReaderFontSize(points: Int) {
        val next = points.coerceIn(ReaderPreferences.MIN_FONT_SIZE, ReaderPreferences.MAX_FONT_SIZE)
        readerPrefs.fontSize = next
        _readerFontSize.value = next
    }

    private fun startsDark(context: android.content.Context): Boolean = when (_themeMode.value) {
        "DARK" -> true
        "LIGHT" -> false
        else -> context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    fun setReaderTheme(themeName: String) {
        readerPrefs.readerTheme = themeName
        _readerTheme.value = themeName
    }

    fun setTranslationMode(modeName: String) {
        readerPrefs.translationMode = modeName
        _translationMode.value = modeName
    }

    fun setVerseByVerse(on: Boolean) {
        readerPrefs.verseByVerse = on
        _verseByVerse.value = on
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

            refreshBookCatalog()
            restoreLastPosition()
            _downloadProgress.value = 1f
            _downloadStatus.value = text("vm_setup_complete")
            _isBibleDownloaded.value = true
            _isDownloading.value = false
            onComplete()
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
        chapterCounts = repository.getChapterCounts()
    }

    suspend fun getVerseCount(book: String, chapter: Int): Int = repository.getVerseCount(book, chapter)

    /** UI 가 특정 책의 장 목록을 즉시 받아야 할 때 사용 (연구 범위 선택 등). */
    suspend fun repositoryChaptersFor(book: String): List<Int> = repository.getChapters(book)

    fun selectChapter(chapter: Int) {
        moveTo(_currentBook.value, chapter)
    }

    /** 앞뒤 장으로 넘긴다. 책의 끝에서는 이웃한 책으로 이어진다. 넘길 곳이 없으면 null. */
    fun neighbour(step: Int): Pair<BookCatalogEntry, Int>? {
        val catalog = _bookCatalog.value
        val at = catalog.indexOfFirst { it.ko == _currentBook.value }
        if (at < 0) return null
        val next = _currentChapter.value + step
        val chapters = _availableChapters.value
        if (next in chapters) return catalog[at] to next
        val book = catalog.getOrNull(at + if (step > 0) 1 else -1) ?: return null
        return book to if (step > 0) 1 else (chapterCounts[book.bookId] ?: 1)
    }

    fun goTo(book: String, chapter: Int) = selectBook(book, chapter)

    private var chapterCounts: Map<Int, Int> = emptyMap()

    /** 창의 유리에 불을 켜거나 끈다. 통계의 읽은 장 수는 머문 시간으로만 오르므로 건드리지 않는다. */
    fun setChapterRead(bookId: Int, chapter: Int, read: Boolean) {
        readChapterStore.set(bookId, chapter, read)
        _readChapters.value = readChapterStore.all()
    }

    fun toggleHighlight(verseId: Int, colorHex: String?) {
        viewModelScope.launch {
            repository.updateVerseHighlight(verseId, _currentBook.value, _currentChapter.value, colorHex)
        }
    }

    private var idleSeconds = 0L

    /** 리더를 만지거나 넘겼을 때. 자리를 비운 시간을 세지 않으려고 쓴다. */
    fun noteReaderTouched() {
        idleSeconds = 0L
    }

    // Timer tracking. 리더가 화면에 보이고 본문이 떠 있는 동안에만 1초씩 호출된다.
    // 켜 둔 채 자리를 비우면(오래 만지지 않으면) 더 세지 않는다.
    fun incrementSessionTime() {
        if (currentVerses.value.isEmpty()) return
        idleSeconds += 1
        if (!ReadingSessionPolicy.isAway(idleSeconds)) _currentSessionSeconds.value += 1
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
        if (outcome.chapters > 0) verses.firstOrNull()?.let { setChapterRead(it.bookId, chapter, true) }
        viewModelScope.launch {
            repository.addReadingLog(outcome.verses, outcome.chapters, outcome.seconds)
        }
    }

    // ------------------ NOTES ACTIONS ------------------

    fun saveNote(verseId: Int, book: String, chapter: Int, verse: Int, textContent: String) {
        viewModelScope.launch {
            val saved = try {
                repository.saveNoteWithEncryption(verseId, book, chapter, verse, textContent)
                true
            } catch (e: java.security.GeneralSecurityException) {
                Log.w("BibleViewModel", "note encryption failed", e)
                false
            }
            setOperationsMessage(text(if (saved) "vm_note_saved" else "vm_note_save_failed"))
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
                _readChapters.value = readChapterStore.all()
                _currentSessionSeconds.value = 0L
                setOperationsMessage(text("vm_all_data_wiped"))
            } catch (e: Exception) {
                setOperationsMessage(text("vm_wipe_failed", e.localizedMessage ?: e.javaClass.simpleName))
            }
        }
    }

    // ------------------ SOVEREIGN BACKUPS AND SHARES ------------------

    /** 만들어 두고 아직 내보내지 않은 백업. 파일을 고르는 동안 화면이 다시 만들어져도 남는다. */
    private val _madeBackup = MutableStateFlow("")
    val madeBackup: StateFlow<String> = _madeBackup.asStateFlow()

    private var making: Job? = null

    /** 만들던 것도 그만둔다. 창을 닫은 뒤에 끝나면 옛 백업이 다음 번에 나타난다. */
    fun dropMadeBackup() {
        making?.cancel()
        _madeBackup.value = ""
    }

    fun exportBackup(password: String, onDone: () -> Unit = {}) {
        making = viewModelScope.launch {
            try {
                _madeBackup.value = repository.exportEncryptedBackup(password)
                setOperationsMessage(text("vm_backup_created"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setOperationsMessage(text("vm_backup_failed", e.localizedMessage ?: e.javaClass.simpleName))
            }
            onDone()
        }
    }

    fun importBackup(encryptedData: String, password: String, wipeStudyFirst: Boolean = false) {
        viewModelScope.launch {
            val success = repository.importEncryptedBackup(encryptedData, password, wipeStudyFirst)
            if (success) {
                // 복원된 독서 기록과 겹치지 않도록 오늘 인정한 절 수는 새로 센다.
                readerPrefs.clearReadingCredits()
                _readChapters.value = readChapterStore.all()
                setOperationsMessage(text(if (wipeStudyFirst) "vm_restore_done_wiped" else "vm_restore_done"))
                // 보던 책·장은 그대로 두고 장 목록만 다시 읽는다(예전에는 1장으로 돌아갔다).
                selectBook(_currentBook.value, _currentChapter.value)
            } else {
                setOperationsMessage(text("vm_restore_failed"))
            }
        }
    }

    /** 만든 백업을 사용자가 고른 파일에 쓴다. 다 쓴 뒤에만 [onSaved] 를 부르고, 못 쓰면 만든 백업을 그대로 둔다. */
    fun saveBackupFile(uri: android.net.Uri, onSaved: () -> Unit = {}) {
        val payload = _madeBackup.value
        // 파일을 고르는 사이 앱이 정리되면 만든 백업도 사라진다. 빈 파일을 백업으로 믿지 않게 알린다.
        if (payload.isEmpty()) return setOperationsMessage(text("vm_backup_lost"))
        viewModelScope.launch {
            try {
                BackupFile.write(getApplication<Application>().contentResolver, uri, payload)
                dropMadeBackup()
                setOperationsMessage(text("vm_backup_saved"))
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 파일 앱마다 못 쓰는 까닭을 다른 예외로 알린다(IOException, SecurityException, IllegalArgumentException, UnsupportedOperationException).
                setOperationsMessage(text("vm_backup_not_saved", e.localizedMessage ?: e.javaClass.simpleName))
            }
        }
    }

    /** 사용자가 고른 백업 파일의 글을 읽어 [onRead] 로 넘긴다. */
    fun readBackupFile(uri: android.net.Uri, onRead: (String) -> Unit) {
        viewModelScope.launch {
            try {
                onRead(BackupFile.read(getApplication<Application>().contentResolver, uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("BibleViewModel", "backup file unreadable", e)
                setOperationsMessage(text("vm_backup_unreadable"))
            }
        }
    }

    fun setOperationsMessage(msg: String?) {
        _operationsMessage.value = msg
    }
}

/** 리더가 스크롤해 보여 줄 절. */
data class VerseTarget(val book: String, val chapter: Int, val verse: Int)
