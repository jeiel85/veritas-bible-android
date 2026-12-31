package com.veritasbible.app.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** 백업 문자열을 사용자가 고른 파일에 쓰고 읽는다. 클립보드로는 옮길 수 없는 큰 백업 때문에 둔다. */
object BackupFile {
    const val MIME = "text/plain"

    /** 백업이라고 보기 어려운 큰 파일을 통째로 메모리에 올리지 않는다. */
    const val MAX_BYTES = 64 * 1024 * 1024

    suspend fun write(resolver: ContentResolver, uri: Uri, payload: String) = withContext(Dispatchers.IO) {
        // "wt": 더 긴 옛 백업 위에 저장할 때 뒤에 옛 내용이 남지 않게 비우고 쓴다.
        (resolver.openOutputStream(uri, "wt") ?: throw IOException("no stream")).use { it.write(payload.toByteArray(Charsets.UTF_8)) }
    }

    suspend fun read(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
        (resolver.openInputStream(uri) ?: throw IOException("no stream")).use { readText(it) }
    }

    internal fun readText(input: InputStream, max: Int = MAX_BYTES): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > max) throw IOException("too large")
            out.write(buffer, 0, n)
        }
        return out.toString("UTF-8").removePrefix("\uFEFF").trim()
    }
}
