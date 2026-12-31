package com.veritasbible.app.repository

import android.content.Context
import androidx.room.withTransaction
import com.veritasbible.app.data.*
import com.veritasbible.app.study.repository.StudyBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class BibleRepository(
    private val appContext: Context,
    private val bibleDao: BibleDao,
    private val noteDao: NoteDao,
    private val userDao: UserDao,
    /** Goal 4: 백업/복원에 연구 모듈 데이터를 포함시키기 위해 DB 핸들이 필요하다. */
    private val database: AppDatabase
) {
    // Bible Flows & Functions
    val allVerses: Flow<List<BibleVerse>> = bibleDao.getAllVersesFlow().flowOn(Dispatchers.IO)
    val availableBooks: Flow<List<String>> = bibleDao.getAvailableBooksFlow().flowOn(Dispatchers.IO)

    fun getVersesByChapter(book: String, chapter: Int): Flow<List<BibleVerse>> {
        return bibleDao.getVersesByBookChapterFlow(book, chapter).flowOn(Dispatchers.IO)
    }

    suspend fun getChapters(book: String): List<Int> = withContext(Dispatchers.IO) {
        bibleDao.getChaptersByBook(book)
    }

    suspend fun getBookCatalog(): List<BookCatalogEntry> = withContext(Dispatchers.IO) {
        bibleDao.getBookCatalog()
    }

    suspend fun getChapterCounts(): Map<Int, Int> = withContext(Dispatchers.IO) {
        bibleDao.getChapterCounts().associate { it.bookId to it.chapters }
    }

    val highlightedVerses: Flow<List<BibleVerse>> = bibleDao.getHighlightedVersesFlow().flowOn(Dispatchers.IO)

    /** 다 읽은 장. DB 가 아니라 설정에 두며, 백업과 "모두 삭제"가 함께 다룬다. */
    internal val readChapters by lazy {
        ReadChapters(appContext.getSharedPreferences("veritas_bible_prefs", Context.MODE_PRIVATE))
    }

    suspend fun getVerseCount(book: String, chapter: Int): Int = withContext(Dispatchers.IO) {
        bibleDao.getVerseCount(book, chapter) ?: 0
    }

    suspend fun updateVerseHighlight(id: Int, book: String, chapter: Int, colorHex: String?) = withContext(Dispatchers.IO) {
        val chapterVerses = bibleDao.getVersesByBookChapter(book, chapter)
        val target = chapterVerses.find { it.id == id }
        if (target != null) {
            target.highlightColor = colorHex
            bibleDao.updateVerse(target)
        }
    }

    fun searchVerses(query: String): Flow<List<BibleVerse>> {
        return bibleDao.searchVersesFlow(escapeLikePattern(query)).flowOn(Dispatchers.IO)
    }

    suspend fun ensurePrepopulated(onProgress: suspend (Float, String) -> Unit = { _, _ -> }) =
        withContext(Dispatchers.IO) {
            BibleDataPrepopulator.prepopulateIfEmpty(appContext, bibleDao, onProgress)
        }

    suspend fun prepopulateBible(onProgress: suspend (Float, String) -> Unit = { _, _ -> }) =
        withContext(Dispatchers.IO) {
            BibleDataPrepopulator.prepopulateIfEmpty(appContext, bibleDao, onProgress)
        }

    // Encrypted Notes Flows & Functions
    val allNotesEncrypted: Flow<List<Note>> = noteDao.getAllNotesFlow().flowOn(Dispatchers.IO)

    fun getNotesForVerse(verseId: Int): Flow<List<Note>> {
        return noteDao.getNotesForVerseFlow(verseId).flowOn(Dispatchers.IO)
    }

    suspend fun saveNoteWithEncryption(verseId: Int, book: String, chapter: Int, verse: Int, contentText: String) = withContext(Dispatchers.IO) {
        val encryptedContent = CryptoUtils.encrypt(contentText)
        val note = Note(
            verseId = verseId,
            book = book,
            chapter = chapter,
            verse = verse,
            content = encryptedContent
        )
        noteDao.insertNote(note)
    }

    suspend fun deleteNoteById(noteId: Int) = withContext(Dispatchers.IO) {
        noteDao.deleteNoteById(noteId)
    }

    suspend fun deleteAllNotes() = withContext(Dispatchers.IO) {
        noteDao.deleteAllNotes()
    }

    // Reading Habit Statistics Logs and Goals
    val allLogs: Flow<List<ReadingLog>> = userDao.getLogsFlow().flowOn(Dispatchers.IO)
    val currentGoal: Flow<ReadingGoal?> = userDao.getGoalFlow().flowOn(Dispatchers.IO)

    suspend fun addReadingLog(versesCount: Int, chaptersCount: Int, durationSec: Long) = withContext(Dispatchers.IO) {
        val today = todayString()
        val existingLogs = userDao.getAllLogs()
        val existingToday = existingLogs.find { it.dateString == today }

        if (existingToday != null) {
            val updated = existingToday.copy(
                countVerses = existingToday.countVerses + versesCount,
                countChapters = existingToday.countChapters + chaptersCount,
                sessionDurationSec = existingToday.sessionDurationSec + durationSec
            )
            userDao.insertLog(updated)
        } else {
            val newLog = ReadingLog(
                dateString = today,
                countVerses = versesCount,
                countChapters = chaptersCount,
                sessionDurationSec = durationSec
            )
            userDao.insertLog(newLog)
        }

        // Auto increment goal progress if active
        val goal = userDao.getGoal()
        if (goal != null && goal.lastActiveDateString != today) {
            val updatedGoal = goal.copy(
                completedChapters = goal.completedChapters + chaptersCount,
                lastActiveDateString = today
            )
            userDao.updateGoal(updatedGoal)
        } else if (goal != null) {
            val updatedGoal = goal.copy(
                completedChapters = goal.completedChapters + chaptersCount
            )
            userDao.updateGoal(updatedGoal)
        }
    }

    suspend fun updateReadingGoal(targetChapters: Int) = withContext(Dispatchers.IO) {
        val existing = userDao.getGoal()
        if (existing != null) {
            userDao.updateGoal(existing.copy(targetChapters = targetChapters))
        } else {
            userDao.insertGoal(ReadingGoal(targetChapters = targetChapters, completedChapters = 0))
        }
    }

    suspend fun resetReadingStats() = withContext(Dispatchers.IO) {
        userDao.deleteAllLogs()
        val existing = userDao.getGoal()
        if (existing != null) {
            userDao.updateGoal(existing.copy(completedChapters = 0, lastActiveDateString = ""))
        }
    }

    /**
     * 설정의 "모두 삭제": 메모, 하이라이트, 독서 기록을 지우고 목표를 기본값으로 되돌린다.
     * 한 트랜잭션이라 중간에 실패하면 아무것도 지워지지 않는다.
     * 성경 연구(연구 탭) 데이터는 대상이 아니다.
     */
    suspend fun wipeAllUserData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            noteDao.deleteAllNotes()
            bibleDao.clearAllHighlights()
            userDao.deleteAllLogs()
            userDao.insertGoal(
                ReadingGoal(
                    targetChapters = DEFAULT_GOAL_CHAPTERS,
                    completedChapters = 0,
                    lastActiveDateString = ""
                )
            )
        }
        readChapters.clear()
    }

    // ------------------ SOVEREIGN DATA EXPORT / IMPORT BACKUPS ------------------

    /**
     * Packages notes, highlights, goal progress, and statistics logs into a JSON
     * payload and encrypts the entire payload using the user's custom backup password ([BackupCipher]).
     */
    suspend fun exportEncryptedBackup(password: String): String = withContext(Dispatchers.IO) {
        val backupObj = JSONObject()

        // 1. Export Notes
        val notesList = noteDao.getAllNotes()
        val notesArr = JSONArray()
        for (n in notesList) {
            val nObj = JSONObject()
            nObj.put("verseId", n.verseId)
            nObj.put("book", n.book)
            nObj.put("chapter", n.chapter)
            nObj.put("verse", n.verse)
            nObj.put("content", n.content) // Keeps AES encryption or decrypted string securely combined
            nObj.put("createdAt", n.createdAt)
            notesArr.put(nObj)
        }
        backupObj.put("notes", notesArr)

        // 2. Export Highlights
        val allVersesList = bibleDao.getAllVersesFlow().first()
        val highlighted = allVersesList.filter { it.highlightColor != null }
        val highlightsArr = JSONArray()
        for (v in highlighted) {
            val hObj = JSONObject()
            hObj.put("book", v.book)
            hObj.put("chapter", v.chapter)
            hObj.put("verse", v.verse)
            hObj.put("color", v.highlightColor)
            highlightsArr.put(hObj)
        }
        backupObj.put("highlights", highlightsArr)

        // 3. Export Logs
        val logsList = userDao.getAllLogs()
        val logsArr = JSONArray()
        for (l in logsList) {
            val lObj = JSONObject()
            lObj.put("dateString", l.dateString)
            lObj.put("countVerses", l.countVerses)
            lObj.put("countChapters", l.countChapters)
            lObj.put("duration", l.sessionDurationSec)
            logsArr.put(lObj)
        }
        backupObj.put("logs", logsArr)

        // 4. Export Goals
        val goal = userDao.getGoal()
        if (goal != null) {
            val gObj = JSONObject()
            gObj.put("target", goal.targetChapters)
            gObj.put("completed", goal.completedChapters)
            gObj.put("lastActive", goal.lastActiveDateString)
            backupObj.put("goal", gObj)
        }

        // 5. Export Study module (Goal 1~3 데이터 전체)
        backupObj.put("study", StudyBackup.exportTo(database))
        backupObj.put("appSchemaVersion", AppDatabase.LATEST_VERSION)

        // 6. 다 읽은 장
        backupObj.put("readChapters", readChapters.toJson())

        BackupCipher.seal(backupObj.toString(), password)
    }

    /**
     * Decrypts high-security payload using user's password and restores it in room database,
     * overriding current states cleanly.
     */
    suspend fun importEncryptedBackup(
        encryptedPayload: String,
        password: String,
        wipeStudyFirst: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            // 새 형식(VB2)과 1.8.5 까지의 옛 형식을 모두 연다.
            val decryptedPayload = BackupCipher.open(encryptedPayload, password)
                ?: return@withContext false

            val backupObj = JSONObject(decryptedPayload)

            // 기존 데이터를 지운 뒤 백업 항목을 읽다가 형식 오류(키 누락 등)가 나면
            // 지운 데이터만 사라지지 않도록, 복원 전체를 한 트랜잭션으로 묶어 실패 시 롤백한다.
            database.withTransaction {
                // 1. Restore Notes
                if (backupObj.has("notes")) {
                    noteDao.deleteAllNotes()
                    val notesArr = backupObj.getJSONArray("notes")
                    val notesList = mutableListOf<Note>()
                    for (i in 0 until notesArr.length()) {
                        val nObj = notesArr.getJSONObject(i)
                        notesList.add(Note(
                            verseId = nObj.getInt("verseId"),
                            book = nObj.getString("book"),
                            chapter = nObj.getInt("chapter"),
                            verse = nObj.getInt("verse"),
                            content = nObj.getString("content"),
                            createdAt = nObj.getLong("createdAt")
                        ))
                    }
                    noteDao.insertNotes(notesList)
                }

                // 2. Restore Highlights
                // Clear current highlights first
                // 트랜잭션 안에서는 Flow 대신 일회성 suspend 쿼리를 쓴다.
                for (v in bibleDao.getHighlightedVerses()) {
                    v.highlightColor = null
                    bibleDao.updateVerse(v)
                }
                if (backupObj.has("highlights")) {
                    val highlightsArr = backupObj.getJSONArray("highlights")
                    for (i in 0 until highlightsArr.length()) {
                        val hObj = highlightsArr.getJSONObject(i)
                        val book = hObj.getString("book")
                        val chapter = hObj.getInt("chapter")
                        val verse = hObj.getInt("verse")
                        val color = hObj.getString("color")

                        val matchedVerses = bibleDao.getVersesByBookChapter(book, chapter)
                        val target = matchedVerses.find { it.verse == verse }
                        if (target != null) {
                            target.highlightColor = color
                            bibleDao.updateVerse(target)
                        }
                    }
                }

                // 3. Restore Logs
                if (backupObj.has("logs")) {
                    userDao.deleteAllLogs()
                    val logsArr = backupObj.getJSONArray("logs")
                    val logsList = mutableListOf<ReadingLog>()
                    for (i in 0 until logsArr.length()) {
                        val lObj = logsArr.getJSONObject(i)
                        logsList.add(ReadingLog(
                            dateString = lObj.getString("dateString"),
                            countVerses = lObj.getInt("countVerses"),
                            countChapters = lObj.getInt("countChapters"),
                            sessionDurationSec = lObj.getLong("duration")
                        ))
                    }
                    userDao.insertLogs(logsList)
                }

                // 4. Restore Goals
                if (backupObj.has("goal")) {
                    val gObj = backupObj.getJSONObject("goal")
                    val goal = ReadingGoal(
                        targetChapters = gObj.getInt("target"),
                        completedChapters = gObj.getInt("completed"),
                        lastActiveDateString = gObj.optString("lastActive", "")
                    )
                    userDao.insertGoal(goal)
                }

                // 5. Restore Study module (Goal 1~3 데이터 전체). 누락된 백업이면 건너뛴다.
                if (backupObj.has("study") && !backupObj.isNull("study")) {
                    StudyBackup.importFrom(
                        database,
                        backupObj.getJSONObject("study"),
                        wipeBeforeImport = wipeStudyFirst
                    )
                }
            }

            // 옛 백업에는 이 항목이 없다. 없으면 지금 기록을 그대로 둔다.
            backupObj.optJSONObject("readChapters")?.let(readChapters::replaceWith)

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    companion object {
        /** 목표가 없을 때와 "모두 삭제" 뒤에 쓰는 기본 목표 장 수. */
        const val DEFAULT_GOAL_CHAPTERS = 50

        /** 독서 기록의 날짜 키(yyyy-MM-dd, 기기 시간대 기준). */
        fun todayString(): String =
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }
}
