package com.veritasbible.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class BackupFileTest {
    @Test
    fun text_isReadWholeWithoutEditorLeftovers() {
        val body = "VB2.1.a.b." + "c".repeat(200_000)
        assertEquals(body, BackupFile.readText(("\uFEFF$body\n").byteInputStream()))
    }

    @Test
    fun hugeFile_isRefusedBeforeItFillsMemory() {
        assertThrows(IOException::class.java) { BackupFile.readText(ByteArray(2000).inputStream(), max = 1999) }
        assertEquals(2000, BackupFile.readText("a".repeat(2000).byteInputStream(), max = 2000).length)
    }
}
