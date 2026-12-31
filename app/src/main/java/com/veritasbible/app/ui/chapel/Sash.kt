package com.veritasbible.app.ui.chapel

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** 창 한 짝. 창 높이의 [top]~[bottom] 을 차지하고 [columns]×[rows] 칸으로 나뉜다. */
@Immutable
data class Leaf(val columns: Int, val rows: Int, val top: Float = 0f, val bottom: Float = 1f) {
    val paneHeight: Float get() = (bottom - top) / rows
}

/** 창살. 칸의 자리는 유리 전체를 1x1 로 본 값이고, 왼쪽 위에서 오른쪽 아래로 1번부터 센다. */
@Immutable
class Sash(val leaves: List<Leaf>) {
    val panes: List<Rect> = leaves.flatMap { leaf ->
        List(leaf.columns * leaf.rows) { i ->
            val column = i % leaf.columns
            val row = i / leaf.columns
            Rect(
                column / leaf.columns.toFloat(), leaf.top + leaf.paneHeight * row,
                (column + 1) / leaf.columns.toFloat(), leaf.top + leaf.paneHeight * (row + 1)
            )
        }
    }

    /** ([x], [y]) 에 있는 칸의 번호. 창 밖이면 0. */
    fun paneAt(x: Float, y: Float): Int {
        if (x !in 0f..1f || y !in 0f..1f) return 0
        val leaf = leaves.firstOrNull { y < it.bottom } ?: leaves.last()
        val column = (x * leaf.columns).toInt().coerceAtMost(leaf.columns - 1)
        val row = ((y - leaf.top) / leaf.paneHeight).toInt().coerceIn(0, leaf.rows - 1)
        return leaves.takeWhile { it !== leaf }.sumOf { it.columns * it.rows } + row * leaf.columns + column + 1
    }

    companion object {
        fun grid(columns: Int, rows: Int) = Sash(listOf(Leaf(columns, rows)))

        /** 장을 세지 않는 창: 옆으로 석 줄, 높이에 맞춰 옆으로 살짝 긴 칸을 쌓는다. */
        fun plain(aspect: Float, columns: Int = 3): Sash = grid(columns, (aspect * columns / .68f).roundToInt().coerceIn(1, 9))
    }
}

/** 창 유리의 높이/너비. 칸을 나눌 때의 기준이다. */
private const val PANE_WINDOW = 1.56f

/** 보기 좋은 칸의 높이/너비. */
private const val GOOD_PANE = 1.2f

/**
 * [count] 칸짜리 창살. 줄과 칸이 고르게 떨어지면 한 짝으로 짜고,
 * 29·31 처럼 떨어지지 않으면 오르내리창처럼 위아래 두 짝으로 나눠 모든 칸의 비율을 같게 한다.
 */
fun sashFor(count: Int): Sash {
    require(count > 0)
    fun off(paneAspect: Float) = abs(ln(paneAspect / GOOD_PANE))
    var best = Sash(emptyList())
    var cost = Float.MAX_VALUE
    fun offer(at: Float, leaves: () -> List<Leaf>) {
        if (at < cost - 1e-4f) { cost = at; best = Sash(leaves()) }
    }
    for (columns in 1..12) if (count % columns == 0) {
        val rows = count / columns
        offer(off(PANE_WINDOW / rows * columns)) { listOf(Leaf(columns, rows)) }
    }
    if (cost <= .60f) return best
    for (c1 in 1..8) for (r1 in 1..12) {
        val rest = count - c1 * r1
        if (rest <= 0) break
        for (c2 in 1..8) if (rest % c2 == 0) {
            val r2 = rest / c2
            // 두 짝의 칸이 같은 비율이 되는 높이에서 나눈다. 칸의 크기까지 크게 다르면 한 장만 도드라지므로 값을 더 매긴다.
            val upper = r1 / c1.toFloat()
            val split = upper / (upper + r2 / c2.toFloat())
            if (split !in .18f..(.82f)) continue
            offer(off(PANE_WINDOW * split / r1 * c1) + .55f * abs(ln(c2 / c1.toFloat())) + .12f) { listOf(Leaf(c1, r1, 0f, split), Leaf(c2, r2, split, 1f)) }
        }
    }
    return best
}
