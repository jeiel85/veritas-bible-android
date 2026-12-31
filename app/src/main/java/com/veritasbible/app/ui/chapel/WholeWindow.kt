package com.veritasbible.app.ui.chapel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 성경 전체를 담은 창: 가로 29칸, 세로 41칸이면 꼭 1,189장이다. */
const val WHOLE_COLUMNS = 29
const val WHOLE_ROWS = 41

/** 창의 너비/높이. 칸은 세로로 살짝 길다. */
const val WHOLE_ASPECT = WHOLE_COLUMNS / (WHOLE_ROWS * 1.10f)

/** 창 [windows] 의 칸에 성경 차례로 장을 놓았을 때, 칸마다 읽은 장인지. */
fun wholePanes(windows: Collection<BookWindow>, read: Map<Int, Set<Int>>): BooleanArray {
    val out = BooleanArray(windows.sumOf { it.chapters })
    var at = 0
    for (window in windows.sortedBy { it.bookId }) {
        val done = read[window.bookId].orEmpty()
        for (chapter in 1..window.chapters) out[at++] = chapter in done
    }
    return out
}

/** 성경 1,189장을 담은 창. 읽은 장의 유리가 맑아져 창밖이 보인다. */
@Composable
fun WholeWindow(read: Map<Int, Set<Int>>, label: String, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val oak = rememberOak()
    val windows = rememberWindows()
    val view by rememberView(WHOLE_BIBLE)
    val clear = remember(windows, read) { wholePanes(windows.values, read) }
    val old = remember(windows) { windows.values.filter { it.bookId <= 39 }.sumOf { it.chapters } }
    val dawn = remember { Animatable(0f) }
    LaunchedEffect(view != null) { if (view != null) dawn.animateTo(1f, tween(1300)) }
    Canvas(modifier.semantics { contentDescription = label }) {
        val edge = 9.dp.toPx()
        val inner = Size(size.width - edge * 2, size.height - edge * 2)
        if (inner.width <= 0f || inner.height <= 0f) return@Canvas
        drawHungShadow(chapel, size, 14.dp.toPx())
        drawCasing(chapel, oak, size, edge)
        translate(edge, edge) {
            val sash = WholeSash
            view?.let { drawView(chapel, it, sash, wholeCamera(inner.height / inner.width), inner, { i -> if (clear.getOrElse(i - 1) { false }) 1f else 0f }, dawn.value) }
            drawMuntins(chapel, oak, sash, inner)
            testamentRail(chapel, oak, inner, old)
        }
    }
}

private val WholeSash = Sash.grid(WHOLE_COLUMNS, WHOLE_ROWS)

/** 구약의 마지막 장과 신약의 첫 장 사이에 놓인 굵은 살. 줄이 딱 떨어지지 않아 한 번 꺾인다. */
private fun DrawScope.testamentRail(chapel: Chapel, oak: Oak, size: Size, old: Int) {
    val w = size.width / WHOLE_COLUMNS
    val h = size.height / WHOLE_ROWS
    val row = old / WHOLE_COLUMNS
    val x = old % WHOLE_COLUMNS * w
    val t = 3.dp.toPx()
    if (x > 0f) {
        drawTimber(chapel, oak, Rect(0f, h * (row + 1) - t / 2, x + t / 2, h * (row + 1) + t / 2), false)
        drawTimber(chapel, oak, Rect(x - t / 2, h * row - t / 2, x + t / 2, h * (row + 1) + t / 2), true)
    }
    drawTimber(chapel, oak, Rect((x - t / 2).coerceAtLeast(0f), h * row - t / 2, size.width, h * row + t / 2), false)
}
