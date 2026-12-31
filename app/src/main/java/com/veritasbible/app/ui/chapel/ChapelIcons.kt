package com.veritasbible.app.ui.chapel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 이 앱의 그림 문자. 모두 24칸 격자에 같은 굵기로 그린다. */
enum class Glyph { READ, SEARCH, STUDY, NOTES, WHOLE, SETTINGS, WINDOW, TYPE }

@Composable
fun ChapelGlyph(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, filled: Boolean = false) {
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, this.size.height / 24f, Offset.Zero) { draw(glyph, color, filled) }
    }
}

private fun DrawScope.draw(glyph: Glyph, c: Color, filled: Boolean) {
    val line = Stroke(1.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(build: Path.() -> Unit) = Path().apply(build)
    fun stroke(build: Path.() -> Unit) = drawPath(p(build), c, style = line)
    fun tint(build: Path.() -> Unit) { if (filled) drawPath(p(build), c.copy(alpha = .30f), style = Fill) }
    when (glyph) {
        Glyph.READ -> {
            val left: Path.() -> Unit = { moveTo(12f, 6.6f); cubicTo(9.4f, 4.6f, 6f, 4.4f, 3f, 5.2f); lineTo(3f, 18.4f); cubicTo(6f, 17.6f, 9.4f, 17.8f, 12f, 19.6f); close() }
            val right: Path.() -> Unit = { moveTo(12f, 6.6f); cubicTo(14.6f, 4.6f, 18f, 4.4f, 21f, 5.2f); lineTo(21f, 18.4f); cubicTo(18f, 17.6f, 14.6f, 17.8f, 12f, 19.6f); close() }
            tint(left); tint(right); stroke(left); stroke(right)
        }
        Glyph.SEARCH -> {
            if (filled) drawCircle(c.copy(alpha = .30f), 6.2f, Offset(10.6f, 10.6f))
            drawCircle(c, 6.2f, Offset(10.6f, 10.6f), style = line)
            drawLine(c, Offset(15.2f, 15.2f), Offset(20.4f, 20.4f), 1.7f, StrokeCap.Round)
        }
        Glyph.STUDY -> {
            // 본문 줄에 긋는 표시와 이음줄
            for ((y, x) in listOf(6f to 20f, 12f to 14f, 18f to 18f)) drawLine(c, Offset(8f, y), Offset(x, y), 1.6f, StrokeCap.Round)
            tint { moveTo(8f, 3.8f); lineTo(14f, 3.8f); lineTo(14f, 8.2f); lineTo(8f, 8.2f); close() }
            stroke { moveTo(5.4f, 6f); cubicTo(2.4f, 8f, 2.4f, 16f, 5.4f, 18f) }
        }
        Glyph.NOTES -> {
            tint { moveTo(4f, 20f); lineTo(5.2f, 15.4f); lineTo(16f, 4.6f); lineTo(19.4f, 8f); lineTo(8.6f, 18.8f); close() }
            stroke { moveTo(4f, 20f); lineTo(5.2f, 15.4f); lineTo(16f, 4.6f); lineTo(19.4f, 8f); lineTo(8.6f, 18.8f); close() }
            stroke { moveTo(13.4f, 7.2f); lineTo(16.8f, 10.6f) }
            stroke { moveTo(13f, 20f); lineTo(20f, 20f) }
        }
        Glyph.WHOLE -> {
            // 칸이 잔 창: 성경 전체
            val frame: Path.() -> Unit = { moveTo(4.6f, 3.4f); lineTo(19.4f, 3.4f); lineTo(19.4f, 20.6f); lineTo(4.6f, 20.6f); close() }
            tint(frame); stroke(frame)
            for (x in listOf(9.53f, 14.47f)) drawLine(c, Offset(x, 3.4f), Offset(x, 20.6f), 1.15f)
            for (y in listOf(7.7f, 12f, 16.3f)) drawLine(c, Offset(4.6f, y), Offset(19.4f, y), 1.15f)
        }
        Glyph.SETTINGS -> {
            for ((y, x) in listOf(6.5f to 15.5f, 12f to 8.5f, 17.5f to 13.5f)) {
                drawLine(c, Offset(3.5f, y), Offset(x - 2.3f, y), 1.6f, StrokeCap.Round)
                drawLine(c, Offset(x + 2.3f, y), Offset(20.5f, y), 1.6f, StrokeCap.Round)
                if (filled) drawCircle(c.copy(alpha = .30f), 2.3f, Offset(x, y))
                drawCircle(c, 2.3f, Offset(x, y), style = Stroke(1.5f))
            }
        }
        Glyph.WINDOW -> {
            val frame: Path.() -> Unit = { moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 19f); lineTo(5f, 19f); close() }
            tint(frame); stroke(frame)
            drawLine(c, Offset(12f, 3f), Offset(12f, 19f), 1.3f)
            drawLine(c, Offset(5f, 11f), Offset(19f, 11f), 1.3f)
            drawLine(c, Offset(3.4f, 21.2f), Offset(20.6f, 21.2f), 1.6f, StrokeCap.Round)
        }
        Glyph.TYPE -> {
            drawArc(c, 200f, 0f, false, Offset.Zero, Size.Zero)
            stroke { moveTo(3f, 19f); lineTo(8.6f, 5f); lineTo(14.2f, 19f) }
            stroke { moveTo(5f, 14.4f); lineTo(12.2f, 14.4f) }
            stroke { moveTo(14.8f, 19f); lineTo(17.8f, 11.4f); lineTo(20.8f, 19f) }
            stroke { moveTo(15.9f, 16.6f); lineTo(19.7f, 16.6f) }
        }
    }
}

/** 색연필로 한 번 그은 자국. [seed] 마다 끝이 조금씩 다르다. */
fun swatchPath(size: Size, seed: Int): Path {
    val r = java.util.Random(seed * 7919L + 13)
    fun j(v: Float) = v * (r.nextFloat() - .5f)
    val w = size.width
    val h = size.height
    return Path().apply {
        moveTo(w * .05f + j(w * .05f), h * .20f + j(h * .10f))
        cubicTo(w * .30f, h * .08f + j(h * .08f), w * .64f, h * .12f + j(h * .08f), w * .96f + j(w * .04f), h * .07f + j(h * .08f))
        cubicTo(w * .99f, h * .32f, w * .93f, h * .58f, w * .95f + j(w * .04f), h * .82f + j(h * .10f))
        cubicTo(w * .66f, h * .92f + j(h * .08f), w * .34f, h * .86f + j(h * .08f), w * .04f + j(w * .05f), h * .94f + j(h * .06f))
        cubicTo(w * .02f, h * .70f, w * .08f, h * .44f, w * .05f, h * .20f)
        close()
    }
}

/** 색연필 자국을 그린다. */
fun DrawScope.drawSwatch(color: Color, seed: Int, at: Offset = Offset.Zero, size: Size = this.size) {
    translate(at.x, at.y) {
        val shape = swatchPath(size, seed)
        drawPath(shape, color.copy(alpha = .84f))
        clipPath(shape) {
            // 종이 결에 걸려 군데군데 성긴 자국
            val r = java.util.Random(seed * 31L + 5)
            val step = (size.height / 5f).coerceAtLeast(2f)
            var y = r.nextFloat() * step
            while (y < size.height) {
                drawLine(Color.White.copy(alpha = .10f + .14f * r.nextFloat()), Offset(0f, y + step * .5f), Offset(size.width, y - step * .2f), step * .28f)
                y += step
            }
        }
    }
}
