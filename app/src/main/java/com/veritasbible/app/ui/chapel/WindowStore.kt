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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** 장 하나에 해당하는 유리 조각 묶음. 좌표는 창 그림을 1x1 로 본 값이다. */
@Immutable
data class Pane(val center: Offset, val radius: Float, val bounds: Rect, val tint: Color)

/** 책 한 권의 창: 빛 색 셋과 장마다의 유리 조각. */
@Immutable
data class BookWindow(val bookId: Int, val glow: Color, val deep: Color, val accent: Color, val panes: List<Pane>) {
    val chapters: Int get() = panes.size
}

/** 그림을 풀어 둔 창. [ids] 의 값은 그 자리의 장 번호다. */
class GlassPicture(val image: ImageBitmap, val ids: ByteArray, val idWidth: Int, val idHeight: Int) {
    fun chapterAt(x: Float, y: Float): Int {
        val cx = (x * idWidth).toInt().coerceIn(0, idWidth - 1)
        val cy = (y * idHeight).toInt().coerceIn(0, idHeight - 1)
        return ids[cy * idWidth + cx].toInt() and 0xFF
    }

    /** 장마다 [level](0~1)만큼 빛이 드는 마스크. 가장자리는 납선 밑에 숨도록 살짝 번진다. */
    fun mask(level: (Int) -> Float): ImageBitmap {
        val table = IntArray(256) { (level(it).coerceIn(0f, 1f) * 255).toInt() }
        val raw = IntArray(ids.size) { table[ids[it].toInt() and 0xFF] }
        val out = IntArray(ids.size)
        for (y in 0 until idHeight) for (x in 0 until idWidth) {
            var sum = 0
            var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val px = x + dx
                val py = y + dy
                if (px in 0 until idWidth && py in 0 until idHeight) {
                    sum += raw[py * idWidth + px]; n++
                }
            }
            out[y * idWidth + x] = (sum / n) shl 24
        }
        return Bitmap.createBitmap(out, idWidth, idHeight, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

/** assets/windows 의 창 자료를 읽는다. 큰 그림은 몇 장만, 작은 그림은 전부 기억한다. */
object WindowStore {
    @Volatile
    private var catalog: Map<Int, BookWindow>? = null
    private val large = LruCache<Int, GlassPicture>(3)
    private val small = LruCache<Int, GlassPicture>(70)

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
            val panes = o.getJSONArray("panes")
            out[key.toInt()] = BookWindow(
                key.toInt(), color(0), color(1), color(2),
                List(panes.length()) { i ->
                    val p = panes.getJSONArray(i)
                    fun f(n: Int) = p.getDouble(n).toFloat()
                    Pane(Offset(f(0), f(1)), f(2), Rect(f(3), f(4), f(5), f(6)), Color(android.graphics.Color.parseColor(p.getString(7))))
                }
            )
        }
        return out
    }

    fun cached(bookId: Int, thumb: Boolean): GlassPicture? = (if (thumb) small else large).get(bookId)

    suspend fun load(context: Context, bookId: Int, thumb: Boolean): GlassPicture? {
        cached(bookId, thumb)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val name = "windows/%02d".format(java.util.Locale.ROOT, bookId)
                val options = BitmapFactory.Options().apply { inSampleSize = if (thumb) 4 else 1 }
                val image = context.assets.open("$name.webp").use { BitmapFactory.decodeStream(it, null, options) } ?: return@withContext null
                val idBitmap = context.assets.open("$name.png").use { BitmapFactory.decodeStream(it) } ?: return@withContext null
                val w = idBitmap.width
                val h = idBitmap.height
                val px = IntArray(w * h)
                idBitmap.getPixels(px, 0, w, 0, 0, w, h)
                idBitmap.recycle()
                GlassPicture(image.asImageBitmap(), ByteArray(px.size) { (px[it] and 0xFF).toByte() }, w, h)
                    .also { (if (thumb) small else large).put(bookId, it) }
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
fun rememberGlass(bookId: Int, thumb: Boolean = false): State<GlassPicture?> {
    val context = LocalContext.current.applicationContext
    return produceState(WindowStore.cached(bookId, thumb), bookId, thumb) {
        value = WindowStore.cached(bookId, thumb)
        if (bookId > 0) value = WindowStore.load(context, bookId, thumb)
    }
}
