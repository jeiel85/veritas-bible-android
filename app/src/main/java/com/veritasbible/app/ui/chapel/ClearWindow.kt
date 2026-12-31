package com.veritasbible.app.ui.chapel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix as AndroidMatrix
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.veritasbible.app.R
import kotlin.math.abs
import kotlin.math.roundToInt

// ---- 창밖을 보는 자리 --------------------------------------------------------

/** 풍경 그림(1x1)에서 화면에 담을 네모. [aspect] 는 그릴 자리의 높이/너비. */
fun cameraFor(center: Offset, width: Float, aspect: Float): Rect {
    // 그림은 2:3 이라, 그림 좌표의 높이는 너비 * aspect * (2/3).
    var w = width.coerceAtMost(1f)
    var h = w * aspect * 2f / 3f
    if (h > 1f) {
        w /= h
        h = 1f
    }
    val x = (center.x - w / 2).coerceIn(0f, 1f - w)
    val y = (center.y - h / 2).coerceIn(0f, 1f - h)
    return Rect(x, y, x + w, y + h)
}

/** 풍경을 가장 넓게 담는 자리. */
fun wholeCamera(aspect: Float): Rect = cameraFor(Offset(0.5f, 0.5f), 1f, aspect)

/** 책을 읽어 나가면 창 앞에서 조금씩 자리를 옮긴다. 첫 장은 왼쪽, 끝 장은 오른쪽에 선다. */
fun chapterCamera(chapter: Int, chapters: Int, aspect: Float, width: Float = 0.82f): Rect {
    val along = if (chapters <= 1) .5f else (chapter - 1).coerceIn(0, chapters - 1) / (chapters - 1f)
    return cameraFor(Offset(.36f + .28f * along, .54f + .04f * along), width, aspect)
}

fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(
    a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t,
    a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t
)

// ---- 유리와 풍경 -------------------------------------------------------------

/** 해질녘 볕과 해가 막 진 푸른 저녁. 같은 풍경을 벽의 시간에 맞춰 물들인다. */
private val DuskSky = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(1.02f, .05f, 0f, 0f, 4f, .02f, .93f, .01f, 0f, 0f, 0f, .05f, .78f, 0f, -4f, 0f, 0f, 0f, 1f, 0f))
)
private val NightSky = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(.50f, .08f, -.04f, 0f, -6f, .10f, .47f, .06f, 0f, -4f, .06f, .25f, .55f, 0f, 14f, 0f, 0f, 0f, 1f, 0f))
)

private fun skyOf(chapel: Chapel): ColorFilter? = when (chapel) {
    NightChapel -> NightSky
    DuskChapel -> DuskSky
    else -> null
}

/** 뿌연 유리에 어린 흰 기운. */
private fun veilOf(chapel: Chapel): Color = when (chapel) {
    NightChapel -> Color(0xFF605850).copy(alpha = .60f)
    DuskChapel -> Color(0xFFF3E3C8).copy(alpha = .56f)
    else -> Color(0xFFF1F3F0).copy(alpha = .58f)
}

private fun DrawScope.picture(image: ImageBitmap, camera: Rect, size: Size, filter: ColorFilter?, alpha: Float = 1f) {
    // 원본 픽셀에 맞춰 자르면 자리를 옮길 때 떨리므로, 그림 전체를 놓고 옮겨 그린다.
    val sx = size.width / (camera.width * image.width)
    val sy = size.height / (camera.height * image.height)
    withTransform({
        translate(-camera.left * image.width * sx, -camera.top * image.height * sy)
        scale(sx, sy, Offset.Zero)
    }) {
        drawImage(image, alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.Medium)
    }
}

/**
 * [size] 만큼의 자리에 창밖을 그린다. 맑은 유리로는 풍경이, 뿌연 유리로는 빛깔만 비친다.
 *
 * @param clear 칸마다 유리가 맑은 정도(0~1).
 * @param reveal 창 전체가 맑아지는 정도(0~1).
 */
fun DrawScope.drawView(chapel: Chapel, view: WindowView, sash: Sash, camera: Rect, size: Size, clear: (Int) -> Float = { 1f }, reveal: Float = 1f) {
    // 풍경 전체를 놓고 옮기므로, 여기서 자르지 않으면 자리 밖까지 그려진다.
    clipRect(right = size.width, bottom = size.height) {
        val sky = skyOf(chapel)
        val veil = veilOf(chapel)
        fun frost(alpha: Float) {
            picture(view.frost, camera, size, sky, alpha)
            drawRect(veil, size = size, alpha = alpha)
        }
        if (reveal <= .001f) { frost(1f); return@clipRect }
        picture(view.image, camera, size, sky)
        val misty = Path()
        sash.panes.forEachIndexed { i, pane ->
            val level = clear(i + 1).coerceIn(0f, 1f)
            val area = Rect(pane.left * size.width, pane.top * size.height, pane.right * size.width, pane.bottom * size.height)
            if (level <= .001f) misty.addRect(area)
            else if (level < .999f) clipRect(area.left, area.top, area.right, area.bottom) { frost(1f - level) }
        }
        if (!misty.isEmpty) clipPath(misty) { frost(1f) }
        if (reveal < .999f) frost(1f - reveal)
        // 창 위쪽은 처마 그늘이 살짝 진다.
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .16f), .14f to Color.Transparent, endY = size.height), size = size)
    }
}

private val OnePane = Sash.grid(1, 1)

/** 유리 한 장 가운데 [clear] 만큼만 맑은 창. 얼마나 읽었는지를 눈금 대신 보여 준다. */
fun DrawScope.drawPartlyClear(chapel: Chapel, view: WindowView?, camera: Rect, size: Size, clear: Rect) {
    drawRect(veilOf(chapel).copy(alpha = 1f), size = size)
    if (view == null) return
    drawView(chapel, view, OnePane, camera, size, { 0f })
    if (clear.width > 0f && clear.height > 0f) clipRect(clear.left, clear.top, clear.right, clear.bottom) { drawView(chapel, view, OnePane, camera, size) }
}

// ---- 참나무 틀 ---------------------------------------------------------------

/** 참나무 결. 가로로 누운 것과 세로로 선 것 두 벌. */
class Oak(val along: ShaderBrush, val upright: ShaderBrush) {
    companion object {
        @Volatile
        private var kept: Oak? = null

        fun of(context: Context): Oak = kept ?: synchronized(this) {
            kept ?: run {
                val options = BitmapFactory.Options().apply { inScaled = false }
                val plank = BitmapFactory.decodeResource(context.resources, R.drawable.oak, options)
                val turned = Bitmap.createBitmap(plank, 0, 0, plank.width, plank.height, AndroidMatrix().apply { postRotate(90f) }, true)
                fun brush(b: Bitmap) = ShaderBrush(ImageShader(b.asImageBitmap(), TileMode.Mirror, TileMode.Mirror))
                Oak(brush(plank), brush(turned)).also { kept = it }
            }
        }
    }
}

@Composable
fun rememberOak(): Oak {
    val context = LocalContext.current.applicationContext
    return remember { Oak.of(context) }
}

/** 벽의 밝기에 맞춘 나무 빛깔. */
private fun toneOf(chapel: Chapel): ColorFilter? = when (chapel) {
    NightChapel -> ColorFilter.lighting(Color(0xFF7E6450), Color.Black)
    DuskChapel -> ColorFilter.lighting(Color(0xFFF2D3A8), Color.Black)
    else -> null
}

/** 가는 창살의 색. 결이 보이지 않을 만큼 가늘면 흰 칠을 한 살로 그린다. */
private fun thinBar(chapel: Chapel): Color = if (chapel.dark) Color(0xFF8D7A66) else Color(0xFFF3EDE1)

/** 나무 한 토막. 빛은 왼쪽 위에서 든다. */
fun DrawScope.drawTimber(chapel: Chapel, oak: Oak, area: Rect, upright: Boolean) {
    drawRect(if (upright) oak.upright else oak.along, area.topLeft, area.size, colorFilter = toneOf(chapel))
    val edge = 1.dp.toPx().coerceAtMost(minOf(area.width, area.height) * .24f)
    val light = Color.White.copy(alpha = if (chapel.dark) .13f else .42f)
    val shade = Color.Black.copy(alpha = if (chapel.dark) .42f else .24f)
    if (upright) {
        drawRect(light, area.topLeft, Size(edge, area.height))
        drawRect(shade, Offset(area.right - edge, area.top), Size(edge, area.height))
    } else {
        drawRect(light, area.topLeft, Size(area.width, edge))
        drawRect(shade, Offset(area.left, area.bottom - edge), Size(area.width, edge))
    }
}

/** 벽에 걸린 것이 드리우는 옅은 그림자. */
fun DrawScope.drawHungShadow(chapel: Chapel, size: Size, depth: Float) {
    val steps = 7
    for (i in steps downTo 1) {
        val g = depth * i / steps
        drawRoundRect(
            Color(0xFF2A1D10).copy(alpha = (if (chapel.dark) .085f else .034f)), Offset(depth * .22f - g * .5f, depth * .38f - g * .4f),
            Size(size.width + g, size.height + g), androidx.compose.ui.geometry.CornerRadius(g * .6f + 1f)
        )
    }
}

/** 네모난 나무 틀. 옆 기둥이 위아래로 끝까지 서고 가로대는 그 사이에 끼인다. */
fun DrawScope.drawCasing(chapel: Chapel, oak: Oak, size: Size, width: Float) {
    drawTimber(chapel, oak, Rect(0f, 0f, width, size.height), true)
    drawTimber(chapel, oak, Rect(size.width - width, 0f, size.width, size.height), true)
    drawTimber(chapel, oak, Rect(width, 0f, size.width - width, width), false)
    drawTimber(chapel, oak, Rect(width, size.height - width, size.width - width, size.height), false)
}

/** 유리 위에 걸치는 창살. 두 짝이 만나는 자리의 가로대는 조금 굵다. */
fun DrawScope.drawMuntins(chapel: Chapel, oak: Oak, sash: Sash, size: Size) {
    val smallest = sash.leaves.minOf { minOf(size.width / it.columns, size.height * it.paneHeight) }
    // 작은 창은 칸 수와 상관없이 흰 살로 맞춘다. 책마다 살 색이 다르면 벽이 어수선하다.
    val wide = size.width >= 150.dp.toPx()
    val bar = (smallest * .055f).coerceIn(.7f.dp.toPx(), (if (wide) 4.2f else 1.6f).dp.toPx())
    val wooden = wide && bar >= 2.dp.toPx()
    fun piece(area: Rect, upright: Boolean) {
        // 유리에 떨어지는 살 그림자
        val drop = bar * .5f
        drawRect(Color.Black.copy(alpha = .20f), area.topLeft + Offset(if (upright) area.width else 0f, if (upright) 0f else area.height), if (upright) Size(drop, area.height) else Size(area.width, drop))
        if (wooden) drawTimber(chapel, oak, area, upright) else drawRect(thinBar(chapel), area.topLeft, area.size)
    }
    sash.leaves.forEachIndexed { i, leaf ->
        val top = leaf.top * size.height
        val bottom = leaf.bottom * size.height
        for (c in 1 until leaf.columns) (size.width * c / leaf.columns).let { x -> piece(Rect(x - bar / 2, top, x + bar / 2, bottom), true) }
        for (r in 1 until leaf.rows) (top + (bottom - top) * r / leaf.rows).let { y -> piece(Rect(0f, y - bar / 2, size.width, y + bar / 2), false) }
        if (i > 0) piece(Rect(0f, top - bar * .9f, size.width, top + bar * .9f), false)
    }
}

/** 벽에 난 네모난 창. [frame] 은 나무 틀의 폭이다. */
@Composable
fun ChapelWindow(
    view: WindowView?,
    sash: Sash,
    modifier: Modifier = Modifier,
    frame: Dp = 10.dp,
    camera: (Float) -> Rect = ::wholeCamera,
    clear: (Int) -> Float = { 1f },
    reveal: () -> Float = { 1f }
) {
    val chapel = LocalChapel.current
    val oak = rememberOak()
    Canvas(modifier) {
        val edge = frame.toPx()
        val inner = Size(size.width - edge * 2, size.height - edge * 2)
        if (inner.width <= 0f || inner.height <= 0f) return@Canvas
        drawHungShadow(chapel, size, edge * 1.3f + 2.dp.toPx())
        drawCasing(chapel, oak, size, edge)
        translate(edge, edge) {
            drawRect(veilOf(chapel).copy(alpha = 1f), size = inner)
            if (view != null) drawView(chapel, view, sash, camera(inner.height / inner.width), inner, clear, reveal())
            drawMuntins(chapel, oak, sash, inner)
            // 틀이 유리보다 앞으로 나와 있다.
            val lip = (edge * .16f).coerceIn(1f, 2.dp.toPx())
            drawRect(Color.Black.copy(alpha = .34f), size = Size(inner.width, lip))
            drawRect(Color.Black.copy(alpha = .34f), size = Size(lip, inner.height))
        }
    }
}

// ---- 벽에 비친 볕 -------------------------------------------------------------

/** 빛이 번질 자리로 [sashLight] 가 양옆에 비워 두는 폭(창 너비의 비율). */
private const val SPILL_PAD = 0.18f

/**
 * 창을 지나 벽에 비치는 볕과 창살 그림자. 창턱 가까이는 또렷하고 멀어질수록 풀어진다.
 * 색은 없고 진하기만 담는다.
 */
fun sashLight(sash: Sash, aspect: Float, clear: (Int) -> Float = { 1f }): ImageBitmap {
    val width = 96
    val height = (width * aspect).roundToInt().coerceIn(12, width * 2)
    val pad = (width * SPILL_PAD).roundToInt()
    val full = width + pad * 2
    var level = FloatArray(full * height)
    val bar = 2.1f
    sash.panes.forEachIndexed { i, pane ->
        val bright = .42f + .58f * clear(i + 1).coerceIn(0f, 1f)
        // 바닥에서는 창턱이 가까우니 위아래를 뒤집는다.
        val top = (1f - pane.bottom) * height + bar
        val bottom = (1f - pane.top) * height - bar
        val left = pane.left * width + bar
        val right = pane.right * width - bar
        for (y in top.toInt().coerceAtLeast(0)..bottom.toInt().coerceAtMost(height - 1)) for (x in left.toInt().coerceAtLeast(0)..right.toInt().coerceAtMost(width - 1)) {
            // 칸 가장자리에 걸친 점은 걸친 만큼만 밝다.
            val cover = (minOf(x + 1f, right) - maxOf(x.toFloat(), left)).coerceIn(0f, 1f) * (minOf(y + 1f, bottom) - maxOf(y.toFloat(), top)).coerceIn(0f, 1f)
            level[y * full + pad + x] = maxOf(level[y * full + pad + x], bright * cover)
        }
    }
    val passes = 11
    for (pass in 0 until passes) level = softened(level, full, height, fromRow = if (pass < 1) 0 else height * (pass + 1) / (passes + 3))
    val px = IntArray(level.size) { ((level[it] * 255).roundToInt().coerceIn(0, 255) shl 24) or 0xFFFFFF }
    return Bitmap.createBitmap(px, full, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** [fromRow] 줄부터 아래로 한 번 흐린다. */
private fun softened(level: FloatArray, w: Int, h: Int, fromRow: Int): FloatArray {
    val out = level.copyOf()
    for (y in fromRow until h) for (x in 0 until w) {
        var sum = 0f
        for (dy in -1..1) for (dx in -1..1) {
            val sx = x + dx
            if (sx in 0 until w) sum += level[(y + dy).coerceIn(0, h - 1) * w + sx]
        }
        out[y * w + x] = sum / 9f
    }
    return out
}

/**
 * 창 아래 벽에 비친 볕. 햇빛은 나란히 들어오므로 창의 아래쪽이 가까이, 위쪽이 멀리 놓인다.
 *
 * @param slant 해의 자리에 따라 옆으로 눕는 정도(-1~1).
 * @param aloft 창턱에서 시작하지 않고 옆벽에 비껴든 볕이면 위쪽도 서서히 든다.
 */
fun DrawScope.drawSpill(chapel: Chapel, light: ImageBitmap, at: Offset, width: Float, length: Float, slant: Float, strength: Float, aloft: Boolean = false) {
    if (strength <= 0.01f || length <= 0f) return
    drawIntoCanvas { canvas ->
        val area = Rect(at.x - width, at.y, at.x + width * 2, at.y + length)
        canvas.saveLayer(area, Paint())
        withTransform({
            translate(at.x, at.y)
            transform(Matrix().apply {
                // x' = x + slant*y : 멀어질수록 옆으로 눕는다.
                values[Matrix.SkewX] = slant * 0.42f
            })
        }) {
            drawImage(
                light, srcOffset = IntOffset.Zero, srcSize = IntSize(light.width, light.height),
                dstOffset = IntOffset(-(width * SPILL_PAD).roundToInt(), 0), dstSize = IntSize((width * (1 + SPILL_PAD * 2)).roundToInt(), length.roundToInt()),
                alpha = (strength * chapel.sunStrength).coerceAtMost(1f), colorFilter = ColorFilter.tint(chapel.sun), filterQuality = FilterQuality.High
            )
        }
        val fade = if (aloft) arrayOf(0f to Color.Transparent, .28f to Color.Black, .6f to Color.Black.copy(alpha = .8f), 1f to Color.Transparent)
        else arrayOf(0f to Color.Black.copy(alpha = .55f), .07f to Color.Black, .45f to Color.Black.copy(alpha = .82f), .75f to Color.Black.copy(alpha = .4f), 1f to Color.Transparent)
        drawRect(Brush.verticalGradient(*fade, startY = area.top, endY = area.bottom), Offset(area.left - 2f, area.top - 2f), Size(area.width + 4f, area.height + 4f), blendMode = BlendMode.DstIn)
        canvas.restore()
    }
}

/** 지금 시각의 해가 기운 정도(-1 아침 ~ 1 저녁). 밤에는 달빛이 천천히 반대로 지난다. */
fun sunSlant(minutesOfDay: Int): Float {
    val day = (minutesOfDay - 6 * 60) / (12f * 60f)
    return if (day in 0f..1f) day * 2f - 1f
    else {
        val night = ((minutesOfDay - 18 * 60 + 24 * 60) % (24 * 60)) / (12f * 60f)
        1f - night * 2f
    }
}

/** 벽에 그릴 볕의 기울기. 한낮에도 볕이 비스듬히 들게 조금은 눕힌다. */
@Composable
fun rememberSunSlant(): Float = remember {
    val now = java.util.Calendar.getInstance()
    val slant = sunSlant(now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE))
    if (abs(slant) >= .4f) slant else if (slant < 0f) -.4f else .4f
}
