package com.veritasbible.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.veritasbible.app.repository.BibleRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupCipherTest {

    /** 앱 코드가 아니라 파이썬 cryptography 로 1.8.5 의 형식(AES-CBC, PBKDF2-SHA1 128회)대로 만든 백업. */
    private val fromOldVersion =
            "g5ploShcQiXs8lomVtFC7kUOCPjYi-gk_Kb1MSDhPAZomwMV_FxOz73UXdwbOBpfwhPFJFiWy7PUPWqgbVq8iLiaHj71J4S8uUHH8hw4n8KLQj" +
            "igQMP5sBabfj9dGv8lI4fmYTfj93lvVQLVacNzn7kS5xyNhWIRBuooFdIyOynBgGnHdyL7x8uflcx4Yc7U9NETWQnXi6z2SVhQrtwe6NsAY_WJ" +
            "NEaODQgk-fIATwm8wCkWHG5FcWCxa8XjjXKNgVgyv_CFFNx-6agviqENgF27iWYwjjxI2gdc2xo3jRiqm0FSeyuhapMdXw_0vOqsdNMfE-BQ4u" +
            "gqAYSAXbqYTif-T1OchOm8N6JarJ1v_AH3aNGe83Xfu_L_QZP-4ZG4_3x11maAyHuGbSP70miqxif1QNsD7QONWeUNGIX8KwI72mNHY9VDnn0H" +
            "Tj326C-zTT4n2XoVC7raQmX7RP83s_XFRZDijA_FTpQWkYXRGMh5I62ud2pW7rl-_t0dwWwffNspYmAYVdj5yYfSeE-7VQ=="

    @Test
    fun newBackup_opensOnlyWithItsPassword() {
        val sealed = BackupCipher.seal("{\"메모\":\"빛\"}", "비밀 번호", iterations = 1000)

        assertTrue(sealed.startsWith("VB2.1000."))
        assertEquals("{\"메모\":\"빛\"}", BackupCipher.open(sealed, "비밀 번호"))
        assertNull(BackupCipher.open(sealed, "비밀번호"))
        assertNull(BackupCipher.open(sealed, ""))
    }

    @Test
    fun sameContentAndPassword_neverLooksTheSameTwice() {
        assertNotEquals(BackupCipher.seal("{}", "a", 1000), BackupCipher.seal("{}", "a", 1000))
    }

    @Test
    fun damagedBackup_isRefusedRatherThanHalfRead() {
        val sealed = BackupCipher.seal("{\"a\":1}", "pw", 1000)
        val parts = sealed.split('.')
        val body = parts[4]
        val flipped = (if (body[3] == 'A') 'B' else 'A').let { body.replaceRange(3, 4, it.toString()) }

        assertNull(BackupCipher.open((parts.dropLast(1) + flipped).joinToString("."), "pw"))
        assertNull(BackupCipher.open(sealed.dropLast(6), "pw"))
        assertNull(BackupCipher.open(parts.take(4).joinToString("."), "pw"))
        // 반복 수를 터무니없이 적은 파일이 앱을 붙잡아 두지 못한다.
        assertNull(BackupCipher.open(sealed.replace("VB2.1000.", "VB2.2000000000."), "pw"))
        assertNull(BackupCipher.open("성경 앱 백업이 아닌 글", "pw"))
    }

    @Test
    fun lineBreaksFromMessengers_doNotBreakABackup() {
        val sealed = BackupCipher.seal("{\"a\":1}", "pw", 1000)
        assertEquals("{\"a\":1}", BackupCipher.open(sealed.chunked(20).joinToString("\r\n"), "pw"))
    }

    @Test
    fun keyDerivation_matchesThePublishedAlgorithm() {
        // 파이썬 hashlib.pbkdf2_hmac('sha256', b'password', b'salt', 4096, 32)
        val expected = "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a"
        assertEquals(expected, BackupCipher.derive("password", "salt".toByteArray(), 4096).joinToString("") { "%02x".format(it) })
    }

    @Test
    fun memoWrittenByOldVersions_stillOpens() {
        assertEquals("옛 기기에서 적은 메모", CryptoUtils.decrypt("64dJYbA1rXKColZgKw2aIesS9Q0dlu1EnHTTotACjS4="))
    }

    @Test
    fun backupFromOldVersion_restoresEverythingAndKeepsLitChapters() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val repository = BibleRepository(context, db.bibleDao(), db.noteDao(), db.userDao(), db)
        db.bibleDao().insertVerses((1..2).map { BibleVerse(book = "책1", bookEn = "Book1", bookId = 1, chapter = 1, verse = it, text = "절 $it", textEn = "v $it") })
        repository.readChapters.set(43, 3, true)

        assertFalse(repository.importEncryptedBackup(fromOldVersion, "password"))
        assertTrue(repository.importEncryptedBackup(fromOldVersion, "pass word"))

        val note = db.noteDao().getAllNotes().single()
        assertEquals("옛 기기에서 적은 메모", CryptoUtils.decrypt(note.content))
        assertEquals(1760000000000L, note.createdAt)
        assertEquals("#3498DB", db.bibleDao().getHighlightedVerses().single().highlightColor)
        assertEquals(31, db.userDao().getAllLogs().single().countVerses)
        assertEquals(ReadingGoal(targetChapters = 120, completedChapters = 9, lastActiveDateString = "2026-11-02"), db.userDao().getGoal())
        // 옛 백업에는 켜 둔 유리가 없으니 지금 것을 지우지 않는다.
        assertEquals(mapOf(43 to setOf(3)), repository.readChapters.all())
        repository.readChapters.clear()
        db.close()
    }

    @Test
    fun newBackup_roundTripsLitChapters() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val repository = BibleRepository(context, db.bibleDao(), db.noteDao(), db.userDao(), db)
        repository.readChapters.clear()
        repository.readChapters.set(1, 1, true)
        repository.readChapters.set(19, 119, true)
        repository.saveNoteWithEncryption(1, "책1", 1, 1, "옮길 메모")
        val backup = repository.exportEncryptedBackup("pw")
        assertTrue(backup.startsWith("VB2."))

        repository.wipeAllUserData()
        assertEquals(emptyMap<Int, Set<Int>>(), repository.readChapters.all())
        assertTrue(repository.importEncryptedBackup(backup, "pw"))

        assertEquals(mapOf(1 to setOf(1), 19 to setOf(119)), repository.readChapters.all())
        assertEquals("옮길 메모", CryptoUtils.decrypt(db.noteDao().getAllNotes().single().content))
        repository.readChapters.clear()
        db.close()
    }
}
