package com.veritasbible.app.ui.chapel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** 책 한 권의 창: 풍경에서 온 빛깔 셋과, 한 칸이 한 장인 창살. */
@Immutable
data class BookWindow(val bookId: Int, val glow: Color, val deep: Color, val accent: Color, val chapters: Int) {
    val sash: Sash by lazy { sashFor(chapters) }
}

/** 풀어 둔 창밖 풍경. [frost] 는 같은 풍경이 뿌연 유리에 비친 것이다. */
class WindowView(val image: ImageBitmap, val frost: ImageBitmap) {
    companion object {
        fun of(picture: Bitmap): WindowView = WindowView(picture.asImageBitmap(), blurred(picture).asImageBitmap())

        /** 뿌연 유리에는 윤곽이 남지 않고 빛깔만 남는다. */
        private fun blurred(picture: Bitmap): Bitmap {
            val w = 32
            val h = (w * picture.height / picture.width).coerceIn(8, 96)
            // 한 번에 줄이면 점이 튀므로 절반씩 줄인다.
            var small = picture
            while (small.width > w * 2) small = Bitmap.createScaledBitmap(small, small.width / 2, (small.height / 2).coerceAtLeast(1), true)
            small = Bitmap.createScaledBitmap(small, w, h, true)
            var px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
            repeat(4) {
                val out = IntArray(px.size)
                for (y in 0 until h) for (x in 0 until w) {
                    var r = 0; var g = 0; var b = 0
                    for (dy in -1..1) for (dx in -1..1) {
                        val c = px[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                        r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF
                    }
                    out[y * w + x] = (0xFF shl 24) or ((r / 9) shl 16) or ((g / 9) shl 8) or (b / 9)
                }
                px = out
            }
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }
    }
}

/** 책 번호 대신 쓰는, 성경 전체 창의 풍경. */
const val WHOLE_BIBLE = 0

/** assets/windows 의 풍경을 읽는다. 큰 그림은 몇 장만, 작은 그림은 화면 몇 번 넘길 만큼 기억한다. */
object WindowStore {
    @Volatile
    private var catalog: Map<Int, BookWindow>? = null
    private val large = LruCache<Int, WindowView>(3)
    private val small = LruCache<Int, WindowView>(24)

    fun catalog(context: Context): Map<Int, BookWindow> = catalog ?: synchronized(this) {
        catalog ?: parse(context.assets.open("windows/windows.json").bufferedReader().use { it.readText() }).also { catalog = it }
    }

    internal fun parse(json: String): Map<Int, BookWindow> {
        val root = JSONObject(json)
        val out = LinkedHashMap<Int, BookWindow>()
        for (key in root.keys()) {
            val o = root.getJSONObject(key)
            val light = o.getJSONArray("light")
            fun color(i: Int) = Color(android.graphics.Color.parseColor(light.getString(i)))
            out[key.toInt()] = BookWindow(key.toInt(), color(0), color(1), color(2), o.getInt("chapters"))
        }
        return out
    }

    fun cached(bookId: Int, thumb: Boolean): WindowView? = (if (thumb) small else large).get(bookId)

    suspend fun load(context: Context, bookId: Int, thumb: Boolean): WindowView? {
        cached(bookId, thumb)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inSampleSize = if (thumb) 2 else 1 }
                val picture = context.assets.open("windows/%02d.webp".format(java.util.Locale.ROOT, bookId))
                    .use { BitmapFactory.decodeStream(it, null, options) } ?: return@withContext null
                WindowView.of(picture).also { (if (thumb) small else large).put(bookId, it) }
            } catch (e: java.io.IOException) {
                android.util.Log.w("WindowStore", "창 그림을 읽지 못했습니다: $bookId", e)
                null
            }
        }
    }
}

@Composable
fun rememberWindows(): Map<Int, BookWindow> {
    val context = LocalContext.current.applicationContext
    return remember { WindowStore.catalog(context) }
}

@Composable
fun rememberView(bookId: Int, thumb: Boolean = false): State<WindowView?> {
    val context = LocalContext.current.applicationContext
    return produceState(WindowStore.cached(bookId, thumb), bookId, thumb) {
        value = WindowStore.cached(bookId, thumb)
        if (bookId >= WHOLE_BIBLE) value = WindowStore.load(context, bookId, thumb)
    }
}
