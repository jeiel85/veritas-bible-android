package com.veritasbible.app.ui.chapel

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** 장미창의 한 겹: 안쪽·바깥 반지름(1 이 창 전체)과 유리 수. */
data class Ring(val inner: Float, val outer: Float, val count: Int)

/**
 * 성경 전체를 담은 둥근 창의 겹. 안쪽은 구약, 돌 고리를 사이에 두고 바깥 두 겹은 신약이다.
 * 유리 하나가 한 장이고, 가운데에서 바깥으로 성경 차례를 따른다.
 */
fun roseRings(oldChapters: Int, newChapters: Int): List<Ring> {
    val rings = 15
    val oculus = 0.115f
    val oldEdge = 0.815f
    val step = (oldEdge - oculus) / rings
    val weight = FloatArray(rings) { oculus + step * (it + .5f) }
    val total = weight.sum()
    val counts = IntArray(rings) { (oldChapters * weight[it] / total).toInt() }
    var left = oldChapters - counts.sum()
    var i = rings - 1
    while (left > 0) { counts[i]++; left--; i = if (i == 0) rings - 1 else i - 1 }
    val out = ArrayList<Ring>(rings + 2)
    for (r in 0 until rings) out += Ring(oculus + step * r, oculus + step * (r + 1), counts[r])
    val first = newChapters / 2
    out += Ring(.856f, .901f, first)
    out += Ring(.901f, .946f, newChapters - first)
    return out
}

private val Cobalt = listOf(Color(0xFF1C3D9E), Color(0xFF2654C7), Color(0xFF427FE6), Color(0xFF1A4D8F))

/**
 * 유리 뒤에 해가 든 색. 그 장이 실제로 차지한 유리의 색에서 온다.
 * 돌·흙·하늘처럼 바랜 유리는 옛 장미창이 그렇듯 짙은 파랑으로 바탕을 깔고, 색이 또렷한 유리만 보석처럼 도드라진다.
 */
private fun kindled(tint: Color, tone: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(tint.toArgb(), hsv)
    val (hue, sat, value) = hsv
    val sandy = hue > 16f && hue < 64f
    val edge = if (sandy) .50f else .16f
    val vivid = ((sat + (tone - .5f) * .16f - edge) / .06f).coerceIn(0f, 1f)
    hsv[1] = (sat.pow(.6f) * 1.08f).coerceAtMost(.92f)
    hsv[2] = (value * .7f + .34f).coerceAtMost(.97f)
    return lerp(Cobalt[(tone * 997).toInt() % Cobalt.size], Color(android.graphics.Color.HSVToColor(hsv)), vivid)
}

/** 창 하나를 비트맵에 새긴다. [lit] 은 (책, 장)이 켜졌는지. */
fun paintRose(size: Int, windows: List<BookWindow>, lit: (Int, Int) -> Boolean, dark: Boolean): ImageBitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val c = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val rings = roseRings(windows.filter { it.bookId <= 39 }.sumOf { it.chapters }, windows.filter { it.bookId > 39 }.sumOf { it.chapters })
    paint.color = 0xFF07080E.toInt()
    canvas.drawCircle(c, c, c * .985f, paint)
    val noise = java.util.Random(1189)
    val cells = windows.sortedBy { it.bookId }.flatMap { w -> (1..w.chapters).map { w to it } }.iterator()
    val gap = size * .0016f
    rings.forEachIndexed { r, ring ->
        val sweep = 360f / ring.count
        val offset = -90f + (r % 2) * sweep / 2
        for (k in 0 until ring.count) {
            if (!cells.hasNext()) return@forEachIndexed
            val (w, chapter) = cells.next()
            val on = lit(w.bookId, chapter)
            val tone = noise.nextFloat()
            val base = lerp(kindled(w.panes[chapter - 1].tint, tone), Color.White, if (tone > .92f) .22f else 0f)
            val color = if (on) base else lerp(Color(0xFF101A3A), lerp(w.deep, Color(0xFF22346E), .62f), .35f + tone * .45f)
            val a0 = offset + k * sweep
            val ro = c * ring.outer - gap
            val ri = c * ring.inner + gap
            val cut = Math.toDegrees((gap / ((ro + ri) / 2)).toDouble()).toFloat()
            val path = Path().apply {
                arcTo(RectF(c - ro, c - ro, c + ro, c + ro), a0 + cut, sweep - cut * 2, true)
                arcTo(RectF(c - ri, c - ri, c + ri, c + ri), a0 + sweep - cut, -(sweep - cut * 2))
                close()
            }
            val mid = (a0 + sweep / 2) * PI.toFloat() / 180
            val rm = (ro + ri) / 2
            paint.shader = android.graphics.RadialGradient(
                c + rm * cos(mid), c + rm * sin(mid), (ro - ri) * .85f,
                lerp(color, Color.White, if (on) .26f else .07f).toArgb(), lerp(color, Color.Black, if (on) .32f else .42f).toArgb(), android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, paint)
            paint.shader = null
        }
    }
    // 돌로 짠 창살: 꽃잎 열두 장과 두 겹의 고리
    val stone = if (dark) Color(0xFF232A40) else Color(0xFFCFCFCC)
    val edge = lerp(stone, Color.White, if (dark) .22f else .6f).toArgb()
    fun bar(width: Float, draw: (Paint) -> Unit) {
        paint.style = Paint.Style.STROKE
        paint.color = 0xB0000000.toInt(); paint.strokeWidth = width * 1.5f; draw(paint)
        paint.color = stone.toArgb(); paint.strokeWidth = width; draw(paint)
        paint.color = edge; paint.strokeWidth = width * .16f; draw(paint)
        paint.style = Paint.Style.FILL
    }
    val thick = size * .011f
    val petals = Path()
    for (k in 0 until 12) {
        val a = (k * 30 - 90) * PI.toFloat() / 180
        val b = a + 30 * PI.toFloat() / 180
        fun at(ang: Float, rad: Float) = floatArrayOf(c + c * rad * cos(ang), c + c * rad * sin(ang))
        val p0 = at(a, .115f); val p1 = at(a, .62f)
        petals.moveTo(p0[0], p0[1]); petals.lineTo(p1[0], p1[1])
        // 살과 살 사이를 잇는 뾰족한 잎
        val m = (a + b) / 2
        val tip = at(m, .815f); val q1 = at(a + .02f, .765f); val p2 = at(b, .62f); val q2 = at(b - .02f, .765f)
        petals.moveTo(p1[0], p1[1]); petals.quadTo(q1[0], q1[1], tip[0], tip[1]); petals.quadTo(q2[0], q2[1], p2[0], p2[1])
    }
    bar(thick * .72f) { canvas.drawPath(petals, it) }
    bar(thick * 1.9f) { canvas.drawCircle(c, c, c * .8335f, it) }
    bar(thick) { canvas.drawCircle(c, c, c * .112f, it) }
    bar(thick * 1.9f) { canvas.drawCircle(c, c, c * .965f, it) }
    return bitmap.asImageBitmap()
}

/** 성경 1,189장을 담은 장미창. 읽은 장의 유리에 불이 든다. */
@Composable
fun RoseWindow(lit: Map<Int, Set<Int>>, label: String, modifier: Modifier = Modifier, everything: Boolean = false) {
    val chapel = LocalChapel.current
    val windows = rememberWindows()
    BoxWithConstraints(modifier.aspectRatio(1f).semantics { contentDescription = label }) {
        val px = constraints.maxWidth.coerceIn(64, 1500)
        val rose by produceState<Pair<ImageBitmap, ImageBitmap>?>(null, px, lit, chapel, everything) {
            value = withContext(Dispatchers.Default) {
                val image = paintRose(px, windows.values.toList(), { b, c -> everything || lit[b]?.contains(c) == true }, chapel.dark)
                val halo = paintRose(48, windows.values.toList(), { b, c -> everything || lit[b]?.contains(c) == true }, chapel.dark)
                image to halo
            }
        }
        val dawn = remember { Animatable(0f) }
        LaunchedEffect(rose != null) { if (rose != null) dawn.animateTo(1f, tween(1300)) }
        Canvas(Modifier.fillMaxSize()) {
            val (image, halo) = rose ?: return@Canvas
            val side = IntSize(size.width.roundToInt(), size.height.roundToInt())
            if (chapel.dark) drawIntoCanvas { canvas ->
                // 유리에서 번져 나온 빛무리
                canvas.saveLayer(androidx.compose.ui.geometry.Rect(-size.width * .2f, -size.height * .2f, size.width * 1.2f, size.height * 1.2f), androidx.compose.ui.graphics.Paint().apply { blendMode = BlendMode.Screen })
                val wide = IntSize((side.width * 1.3f).roundToInt(), (side.height * 1.3f).roundToInt())
                drawImage(halo, IntOffset.Zero, IntSize(halo.width, halo.height), IntOffset(-(side.width * .15f).roundToInt(), -(side.height * .15f).roundToInt()), wide, alpha = .42f * dawn.value, filterQuality = FilterQuality.High)
                drawRect(
                    Brush.radialGradient(0f to Color.Black, .6f to Color.Black.copy(alpha = .8f), 1f to Color.Transparent, center = center, radius = size.width * .62f),
                    Offset(-size.width * .2f, -size.height * .2f), Size(size.width * 1.4f, size.height * 1.4f), blendMode = BlendMode.DstIn
                )
                canvas.restore()
            }
            drawImage(image, dstSize = side, alpha = .25f + .75f * dawn.value, filterQuality = FilterQuality.Medium)
        }
    }
}
