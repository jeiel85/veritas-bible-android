package com.veritasbible.app.ui.chapel

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 뾰족한 아치. [k] 는 호의 반지름을 창 너비로 나눈 값(0.5 면 반원, 1 이면 높은 첨두). */
fun lancetPath(size: Size, k: Float = 0.82f, inset: Float = 0f): Path {
    val w = size.width - inset * 2
    val r = w * k.coerceAtLeast(0.5f)
    val rise = sqrt(r * r - (r - w / 2) * (r - w / 2))
    val spring = (inset + rise).coerceAtMost(size.height - inset)
    val left = inset
    val right = inset + w
    val sweep = Math.toDegrees(kotlin.math.atan2(rise.toDouble(), (r - w / 2).toDouble())).toFloat()
    return Path().apply {
        moveTo(left, size.height - inset)
        lineTo(left, spring)
        arcTo(Rect(left, spring - r, left + 2 * r, spring + r), 180f, sweep, false)
        arcTo(Rect(right - 2 * r, spring - r, right, spring + r), -sweep, sweep, false)
        lineTo(right, size.height - inset)
        close()
    }
}

class LancetShape(private val k: Float = 0.82f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(lancetPath(size, k))
}

/** 창 그림(1x1)에서 화면에 담을 네모. [aspect] 는 그릴 자리의 높이/너비. */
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

/** 창 전체를 담는 카메라. */
fun wholeCamera(aspect: Float): Rect = cameraFor(Offset(0.5f, 0.5f), 1f, aspect)

/** 한 장의 유리로 다가간 카메라. 조각이 작아도 너무 가까이 가지 않는다. */
fun paneCamera(pane: Pane, aspect: Float): Rect =
    cameraFor(pane.bounds.center, (pane.bounds.width * 1.9f).coerceIn(0.58f, 0.86f), aspect)

fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(
    a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t,
    a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t
)

/** 불이 들지 않은 유리: 밤에 바깥이 어두울 때의 색. */
private val unlitGlass = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            .135f, .12f, .05f, 0f, 5f,
            .075f, .19f, .06f, 0f, 9f,
            .085f, .16f, .165f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private fun DrawScope.picture(image: ImageBitmap, camera: Rect, size: Size, filter: ColorFilter? = null, blend: BlendMode = BlendMode.SrcOver, alpha: Float = 1f) {
    // 원본 픽셀에 맞춰 자르면 카메라가 움직일 때 떨리므로, 그림 전체를 놓고 옮겨 그린다.
    val sx = size.width / (camera.width * image.width)
    val sy = size.height / (camera.height * image.height)
    withTransform({
        translate(-camera.left * image.width * sx, -camera.top * image.height * sy)
        scale(sx, sy, Offset.Zero)
    }) {
        drawImage(image, alpha = alpha, colorFilter = filter, blendMode = blend, filterQuality = FilterQuality.Medium)
    }
}

/**
 * [size] 만큼의 자리에 유리를 그린다. 불이 들지 않은 유리를 깔고, [mask] 만큼 빛이 든 유리를 얹는다.
 *
 * @param reveal 빛이 번져 나가는 정도(0~1). [origin] 에서 둥글게 퍼진다.
 */
fun DrawScope.drawGlass(
    glass: GlassPicture,
    mask: ImageBitmap?,
    camera: Rect,
    size: Size,
    reveal: Float = 1f,
    origin: Offset = Offset(0.5f, 0.5f)
) {
    // 카메라는 그림 전체를 놓고 옮기므로, 여기서 자르지 않으면 자리 밖까지 그려진다.
    clipRect(right = size.width, bottom = size.height) {
        picture(glass.image, camera, size, unlitGlass)
        if (reveal <= 0.001f) return@clipRect
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), Paint())
            picture(glass.image, camera, size)
            if (mask != null) picture(mask, camera, size, blend = BlendMode.DstIn)
            if (reveal < 1f) {
                val at = Offset(
                    (origin.x - camera.left) / camera.width * size.width,
                    (origin.y - camera.top) / camera.height * size.height
                )
                val far = sqrt(size.width * size.width + size.height * size.height)
                drawRect(
                    Brush.radialGradient(
                        0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent,
                        center = at, radius = (far * 1.9f * reveal).coerceAtLeast(1f)
                    ),
                    size = size, blendMode = BlendMode.DstIn
                )
            }
            canvas.restore()
        }
    }
}

/** 돌을 깎아 낸 창틀. 유리는 [inset] 만큼 안쪽에 앉는다. */
fun DrawScope.drawReveal(chapel: Chapel, glow: Color, size: Size, inset: Float, k: Float, lit: Float) {
    val outer = lancetPath(size, k)
    val base = if (chapel.dark) Color(0xFF1C2133) else chapel.raised
    drawPath(outer, Brush.linearGradient(listOf(base, chapel.stone, base.copy(alpha = .9f)), Offset.Zero, Offset(size.width, size.height)))
    // 유리에서 새어 나온 빛이 깎인 면에 묻는다.
    drawPath(outer, Brush.verticalGradient(listOf(glow.copy(alpha = .10f * lit), glow.copy(alpha = (if (chapel.dark) .40f else .55f) * lit)), 0f, size.height))
    drawPath(outer, Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent, Color.White.copy(alpha = if (chapel.dark) .10f else .35f)), 0f, size.width))
    drawPath(lancetPath(size, k, inset * .92f), Color.Black.copy(alpha = if (chapel.dark) .85f else .72f))
    drawPath(outer, (if (chapel.dark) Color.White else Color.Black).copy(alpha = .10f), style = Stroke(1.dp.toPx()))
}

/** 돌 창틀에 앉은 창 하나. */
@Composable
fun ChapelWindow(
    glass: GlassPicture?,
    window: BookWindow,
    mask: ImageBitmap?,
    camera: (Float) -> Rect,
    modifier: Modifier = Modifier,
    k: Float = 0.82f,
    inset: Float = 10f,
    reveal: () -> Float = { 1f },
    origin: Offset = Offset(0.5f, 0.5f)
) {
    val chapel = LocalChapel.current
    Canvas(modifier) {
        val edge = inset * density
        val inner = Size(size.width - edge * 2, size.height - edge * 2)
        if (inner.width <= 0f || inner.height <= 0f) return@Canvas
        val shown = reveal()
        drawReveal(chapel, window.glow, size, edge, k, shown)
        if (glass != null) translate(edge, edge) {
            clipPath(lancetPath(inner, k)) {
                drawGlass(glass, mask, camera(inner.height / inner.width), inner, shown, origin)
                // 창턱 쪽으로 어두워지는 유리와 맨 위의 그늘
                drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .26f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .20f)), 0f, inner.height), size = inner)
            }
        }
    }
}

/** 빛이 번질 자리로 [blurredLight] 가 그림 양옆에 비워 두는 폭(창 너비의 비율). */
private const val SPILL_PAD = 0.18f

/**
 * 창을 지나 벽과 바닥에 떨어지는 빛. 카메라에 담긴 유리를 작게 줄여 흐린다.
 * 창턱 가까이는 또렷하고 멀어질수록 가장자리까지 풀어진다.
 * [dark] 면 흰 유리의 빛을 눌러, 밝은 글자를 그 위에 놓아도 읽히게 한다.
 */
fun blurredLight(glass: GlassPicture, camera: Rect, dark: Boolean, width: Int = 48): ImageBitmap {
    val src = glass.image.asAndroidBitmap()
    val left = (camera.left * src.width).roundToInt().coerceIn(0, src.width - 2)
    val top = (camera.top * src.height).roundToInt().coerceIn(0, src.height - 2)
    val w = (camera.width * src.width).roundToInt().coerceIn(1, src.width - left)
    val h = (camera.height * src.height).roundToInt().coerceIn(1, src.height - top)
    val height = (width * h / w).coerceIn(8, width * 2)
    val part = Bitmap.createBitmap(src, left, top, w, h)
    // 한 번에 줄이면 점이 튀므로 절반씩 줄인다.
    var small = part
    while (small.width > width * 2) {
        small = Bitmap.createScaledBitmap(small, small.width / 2, (small.height / 2).coerceAtLeast(1), true)
    }
    small = Bitmap.createScaledBitmap(small, width, height, true)
    val pad = (width * SPILL_PAD).roundToInt()
    val full = width + pad * 2
    val row = IntArray(width)
    var px = IntArray(full * height)
    for (y in 0 until height) {
        // 바닥에서는 창턱이 가까우니 위아래를 뒤집는다.
        small.getPixels(row, 0, width, 0, height - 1 - y, width, 1)
        for (x in 0 until width) px[y * full + pad + x] = if (dark) subdued(row[x]) else row[x] or (0xFF shl 24)
    }
    val passes = 22
    for (pass in 0 until passes) px = softened(px, full, height, fromRow = if (pass < 2) 0 else height * (pass - 2) / passes)
    return Bitmap.createBitmap(px, full, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** 밝을수록 더 누르고, 눌러서 바랜 색은 조금 되살린다. */
private fun subdued(c: Int): Int {
    val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
    val y = .30f * r + .59f * g + .11f * b
    val k = 1f / (1f + 1.25f * y / 255f)
    fun tone(v: Int) = ((y + (v - y) * 1.3f) * k).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (tone(r) shl 16) or (tone(g) shl 8) or tone(b)
}

/** [fromRow] 줄부터 아래로 한 번 흐린다. 빈 자리는 색에 섞지 않고 옅어지기만 한다. */
private fun softened(px: IntArray, w: Int, h: Int, fromRow: Int): IntArray {
    val out = px.copyOf()
    for (y in fromRow until h) for (x in 0 until w) {
        var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
        for (dy in -1..1) for (dx in -1..1) {
            val sx = x + dx
            n++
            if (sx < 0 || sx >= w) continue
            val c = px[(y + dy).coerceIn(0, h - 1) * w + sx]
            val alpha = c ushr 24
            a += alpha; r += ((c shr 16) and 0xFF) * alpha; g += ((c shr 8) and 0xFF) * alpha; b += (c and 0xFF) * alpha
        }
        out[y * w + x] = if (a == 0) 0 else ((a / n) shl 24) or ((r / a) shl 16) or ((g / a) shl 8) or (b / a)
    }
    return out
}

/**
 * 창 아래로 떨어진 빛. 햇빛은 나란히 들어오므로 창의 아래쪽이 가까이, 위쪽이 멀리 놓인다.
 *
 * @param slant 해의 자리에 따라 옆으로 눕는 정도(-1~1).
 * @param aloft 창턱에서 시작하지 않고 벽에 비껴든 빛이면 위쪽도 서서히 든다.
 */
fun DrawScope.drawSpill(chapel: Chapel, light: ImageBitmap, at: Offset, width: Float, length: Float, slant: Float, strength: Float, aloft: Boolean = false) {
    if (strength <= 0.01f) return
    drawIntoCanvas { canvas ->
        val area = Rect(at.x - width, at.y, at.x + width * 2, at.y + length)
        val paint = Paint().apply { blendMode = if (chapel.dark) BlendMode.Screen else BlendMode.Multiply }
        canvas.saveLayer(area, paint)
        if (!chapel.dark) drawRect(Color.White, area.topLeft, area.size)
        withTransform({
            translate(at.x, at.y)
            transform(androidx.compose.ui.graphics.Matrix().apply {
                // x' = x + slant*y : 멀어질수록 옆으로 눕는다.
                values[androidx.compose.ui.graphics.Matrix.SkewX] = slant * 0.42f
            })
        }) {
            drawImage(
                light, srcOffset = IntOffset.Zero, srcSize = IntSize(light.width, light.height),
                dstOffset = IntOffset(-(width * SPILL_PAD).roundToInt(), 0), dstSize = IntSize((width * (1 + SPILL_PAD * 2)).roundToInt(), length.roundToInt()),
                alpha = strength, filterQuality = FilterQuality.High
            )
        }
        // 밝은 벽에서는 본문이 묻히지 않게 창턱을 벗어나면 빨리 옅어진다.
        val fade = if (aloft) arrayOf(0f to Color.Transparent, .30f to Color.Black, .55f to Color.Black.copy(alpha = .7f), 1f to Color.Transparent)
        else if (chapel.dark) arrayOf(0f to Color.Black, .22f to Color.Black.copy(alpha = .84f), .55f to Color.Black.copy(alpha = .46f), 1f to Color.Transparent)
        else arrayOf(0f to Color.Black, .24f to Color.Black.copy(alpha = .62f), .6f to Color.Black.copy(alpha = .34f), 1f to Color.Transparent)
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

@Composable
fun rememberSunSlant(): Float = remember {
    val now = java.util.Calendar.getInstance()
    sunSlant(now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE))
}
