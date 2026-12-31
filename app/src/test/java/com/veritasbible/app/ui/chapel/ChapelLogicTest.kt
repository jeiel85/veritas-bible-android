package com.veritasbible.app.ui.chapel

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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

    /** 장 끝의 다음 장 띠에서 풍경이 자리 밖으로 넘쳐 본문을 덮은 적이 있다. */
    @Test
    fun view_staysInsideItsPlace() {
        val view = WindowView.of(Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888).also { it.eraseColor(android.graphics.Color.WHITE) })
        for (reveal in listOf(0f, .5f, 1f)) for (wall in listOf(NightChapel, DayChapel)) {
            val out = ImageBitmap(200, 200)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(200f, 200f)) {
                translate(60f, 80f) { drawView(wall, view, Sash.grid(2, 2), cameraFor(Offset(.5f, .5f), .6f, .5f), Size(80f, 40f), { if (it == 2) 0f else if (it == 3) .5f else 1f }, reveal) }
            }
            val pixels = out.toPixelMap()
            for (y in 0 until 200) for (x in 0 until 200) {
                val inside = x in 60 until 140 && y in 80 until 120
                assertEquals("$x, $y", inside, pixels[x, y].alpha > 0f)
            }
        }
    }

    /** 읽은 칸만 풍경이 또렷하고, 읽지 않은 칸에는 윤곽이 남지 않는다. */
    @Test
    fun onlyReadPanes_showTheView() {
        val checker = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888)
        for (y in 0 until 180) for (x in 0 until 120) checker.setPixel(x, y, if ((x / 6 + y / 6) % 2 == 0) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        val out = ImageBitmap(120, 180)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(120f, 180f)) {
            drawView(DayChapel, WindowView.of(checker), Sash.grid(2, 1), wholeCamera(1.5f), Size(120f, 180f), { if (it == 1) 1f else 0f })
        }
        val pixels = out.toPixelMap()
        fun range(x: IntRange) = (60 until 150).flatMap { y -> x.map { pixels[it, y].luminance() } }.let { it.max() - it.min() }
        assertTrue("맑은 칸 ${range(8..50)}", range(8..50) > .8f)
        assertTrue("뿌연 칸 ${range(70..112)}", range(70..112) < .12f)
    }

    @Test
    fun everyBookHasAWindow_andEveryChapterAPane() {
        val windows = WindowStore.catalog(context)
        assertEquals(chaptersInText(), windows.toSortedMap().mapValues { it.value.chapters })
        assertEquals(1189, windows.values.sumOf { it.chapters })
    }

    /** 유리 칸이 겹치거나 비지 않고, 칸 한가운데를 누르면 그 장이 열린다. */
    @Test
    fun everyChapter_canBeTouchedOnItsWindow() {
        for (window in WindowStore.catalog(context).values) {
            val panes = window.sash.panes
            assertEquals("${window.bookId} 번 창", window.chapters, panes.size)
            assertEquals("${window.bookId} 번 창의 넓이", 1f, panes.sumOf { (it.width * it.height).toDouble() }.toFloat(), 1e-3f)
            panes.forEachIndexed { i, pane ->
                assertEquals("${window.bookId} 번 창 ${i + 1}장", i + 1, window.sash.paneAt(pane.center.x, pane.center.y))
                assertTrue(pane.left >= -1e-4f && pane.right <= 1.0001f && pane.top >= -1e-4f && pane.bottom <= 1.0001f)
            }
            assertEquals(0, window.sash.paneAt(-.01f, .5f))
            assertEquals(0, window.sash.paneAt(.5f, 1.01f))
            assertEquals(window.chapters, window.sash.paneAt(1f, 1f))
        }
    }

    /** 어느 책의 창에도 실처럼 가늘거나 납작한 칸이 없고, 한 장만 도드라지게 크지 않다. */
    @Test
    fun panes_haveAGoodShapeInEveryWindow() {
        for (window in WindowStore.catalog(context).values) {
            for (pane in window.sash.panes) {
                val aspect = pane.height * 1.52f / pane.width
                assertTrue("${window.bookId} 번 창(${window.chapters}장): $aspect", aspect in .6f..1.85f)
            }
            val areas = window.sash.panes.map { it.width * it.height }
            assertTrue("${window.bookId} 번 창의 큰 칸과 작은 칸 ${areas.max() / areas.min()}", areas.max() / areas.min() <= 4.05f)
        }
    }

    @Test
    fun walls_showEveryBookOnceAndLeaveNoWindowAlone() {
        for (columns in 2..8) {
            val rows = wallsOf(columns).filterIsInstance<Stretch.Windows>().map { it.books }
            assertEquals((1..66).toList(), rows.flatten())
            assertTrue("$columns: $rows", rows.all { it.size in (if (columns > 2) 2 else 1)..columns })
        }
    }

    @Test
    fun wholeWindow_hasOnePanePerChapterInBibleOrder() {
        val windows = WindowStore.catalog(context).values
        assertEquals(1189, WHOLE_COLUMNS * WHOLE_ROWS)
        val panes = wholePanes(windows, mapOf(1 to setOf(1, 50), 2 to setOf(1), 39 to setOf(4), 40 to setOf(1), 66 to setOf(22)))
        assertEquals(1189, panes.size)
        // 창세기 1장·50장, 출애굽기 1장, 말라기 끝 장, 마태복음 1장, 요한계시록 끝 장
        assertEquals(listOf(0, 49, 50, 928, 929, 1188), panes.indices.filter { panes[it] })
    }

    /** 글은 그늘진 벽에도, 볕이 비친 자리에도, 등불이 데운 자리에도 놓인다. */
    @Test
    fun text_staysReadableOnEveryWall() {
        for (wall in listOf(NightChapel, DuskChapel, DayChapel)) {
            val places = listOfNotNull(wall.wall, wall.hardest, wall.lamp, lerp(wall.wall, wall.sun, wall.sunStrength), wall.raised)
            for (place in places) {
                for (text in listOf(wall.ink, wall.soft, wall.faint)) assertTrue("${wall.name} $text 위 $place ${contrastOf(text, place)}", contrastOf(text, place) >= 4.5f)
                for (window in WindowStore.catalog(context).values) {
                    val accent = wall.legible(window.accent)
                    assertTrue("${wall.name} ${window.bookId} ${contrastOf(accent, place)}", contrastOf(accent, place) >= 4.5f)
                }
                assertTrue(contrastOf(wall.legible(Color.Gray), place) >= 4.5f)
            }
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
