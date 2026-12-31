package com.veritasbible.app.ui.chapel

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Region
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChapelLogicTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** 앱에 든 본문에서 책마다 장이 몇인지 센다. */
    private fun chaptersInText(): Map<Int, Int> {
        val verses = JSONObject(context.assets.open("bible.json").bufferedReader().use { it.readText() }).getJSONArray("verses")
        val out = sortedMapOf<Int, MutableSet<Int>>()
        for (i in 0 until verses.length()) verses.getJSONObject(i).let { out.getOrPut(it.getInt("b")) { mutableSetOf() } += it.getInt("c") }
        return out.mapValues { it.value.size }
    }

    /** 장 끝의 다음 장 띠에서 유리가 자리 밖으로 넘쳐 본문을 덮은 적이 있다. */
    @Test
    fun glass_staysInsideItsPlace() {
        val image = ImageBitmap(120, 180).also { Canvas(it).drawRect(0f, 0f, 120f, 180f, Paint().apply { color = Color.White }) }
        val glass = GlassPicture(image, ByteArray(4) { 1 }, 2, 2)
        val out = ImageBitmap(200, 200)
        for (reveal in listOf(0f, .5f, 1f)) CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(200f, 200f)) {
            translate(60f, 80f) { drawGlass(glass, null, cameraFor(Offset(.5f, .5f), .6f, .5f), Size(80f, 40f), reveal) }
        }
        val pixels = out.toPixelMap()
        for (y in 0 until 200) for (x in 0 until 200) {
            val inside = x in 60 until 140 && y in 80 until 120
            assertEquals("$x, $y", inside, pixels[x, y].alpha > 0f)
        }
    }

    @Test
    fun everyBookHasAWindow_andEveryChapterAPane() {
        val windows = WindowStore.catalog(context)
        assertEquals(chaptersInText(), windows.toSortedMap().mapValues { it.value.chapters })
        assertEquals(1189, windows.values.sumOf { it.chapters })
    }

    @Test
    fun everyChapter_canBeTouchedOnItsWindow() {
        for ((book, window) in WindowStore.catalog(context)) {
            val ids = context.assets.open("windows/%02d.png".format(book)).use { BitmapFactory.decodeStream(it) }
            val pixels = IntArray(ids.width * ids.height).also { ids.getPixels(it, 0, ids.width, 0, 0, ids.width, ids.height) }
            assertEquals("$book 번 창", (1..window.chapters).toSet(), pixels.map { it and 0xFF }.toSet() - 0)
            // 장 번호를 놓는 자리는 그 장의 유리 위다.
            window.panes.forEachIndexed { i, pane ->
                val x = (pane.center.x * ids.width).toInt().coerceIn(0, ids.width - 1)
                val y = (pane.center.y * ids.height).toInt().coerceIn(0, ids.height - 1)
                assertEquals("$book 번 창 ${i + 1}장", i + 1, pixels[y * ids.width + x] and 0xFF)
            }
        }
    }

    /** 회랑(높이 1.61배)과 장 고르기(1.52배)의 아치 바깥으로 밀려난 장 번호가 없어야 한다. */
    @Test
    fun everyChapterNumber_sitsInsideTheArch() {
        for ((aspect, k) in listOf(1.61f to .82f, 1.52f to .78f)) {
            val size = Size(1000f, 1000f * aspect)
            val arch = Region().apply { setPath(lancetPath(size, k).asAndroidPath(), Region(0, 0, 1000, size.height.toInt())) }
            val view = wholeCamera(aspect)
            for (window in WindowStore.catalog(context).values) window.panes.forEachIndexed { i, pane ->
                val x = (pane.center.x - view.left) / view.width * size.width
                val y = (pane.center.y - view.top) / view.height * size.height
                assertTrue("${window.bookId} 번 창 ${i + 1}장 ($aspect)", arch.contains(x.toInt(), y.toInt()))
            }
        }
    }

    @Test
    fun corridor_showsEveryBookOnceAndLeavesNoWindowAlone() {
        for (columns in 2..8) {
            val rows = corridor(columns).filterIsInstance<Stretch.Windows>().map { it.books }
            assertEquals((1..66).toList(), rows.flatten())
            assertTrue("$columns: $rows", rows.all { it.size in (if (columns > 2) 2 else 1)..columns })
        }
    }

    @Test
    fun rose_hasOnePanePerChapterWithNewTestamentOutside() {
        val rings = roseRings(929, 260)
        assertEquals(1189, rings.sumOf { it.count })
        assertEquals(260, rings.takeLast(2).sumOf { it.count })
        for ((a, b) in rings.zipWithNext()) assertTrue(a.outer <= b.inner + 1e-4f)
        // 유리가 지나치게 가늘거나 넓은 겹이 없다.
        val widths = rings.map { 2 * Math.PI * (it.inner + it.outer) / 2 / it.count }
        assertTrue("${widths.min()}..${widths.max()}", widths.max() / widths.min() < 1.8)
    }

    @Test
    fun lightFromAnyWindow_staysReadableOnEveryWall() {
        for (wall in listOf(NightChapel, DuskChapel, DayChapel)) {
            for (text in listOf(wall.ink, wall.soft, wall.faint)) assertTrue("${wall.name} $text", contrastOf(text, wall.stone) >= 4.5f)
            for (window in WindowStore.catalog(context).values) {
                assertTrue("${wall.name} ${window.bookId}", contrastOf(wall.legible(window.accent), wall.stone) >= 4.5f)
            }
            assertTrue(contrastOf(wall.legible(Color.Gray), wall.stone) >= 4.5f)
        }
    }

    @Test
    fun sun_movesAcrossTheDay() {
        val morning = sunSlant(7 * 60)
        val noon = sunSlant(12 * 60 + 30)
        val evening = sunSlant(18 * 60)
        assertTrue("$morning $noon $evening", morning * evening < 0 && kotlin.math.abs(noon) < kotlin.math.abs(morning))
        for (m in 0 until 24 * 60) assertTrue(kotlin.math.abs(sunSlant(m)) <= 1f)
    }

    @Test
    fun frieze_findsTheBookUnderAFinger() {
        val width = 667f
        val gap = 7f
        assertEquals(1, friezeBookAt(0f, width, gap))
        assertEquals(39, friezeBookAt(38.5f * 10, width, gap))
        assertEquals(40, friezeBookAt(39.5f * 10 + gap, width, gap))
        assertEquals(66, friezeBookAt(width, width, gap))
        assertEquals(1, friezeBookAt(-20f, width, gap))
    }

    @Test
    fun bookGroups_coverEveryBookOnce() {
        assertEquals((1..66).toList(), BookGroup.entries.flatMap { it.books })
    }
}
