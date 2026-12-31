package com.veritasbible.app.ui.chapel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 이 앱의 그림 문자. 모두 24칸 격자에 납선 굵기로 그린다. */
enum class Glyph { READ, SEARCH, STUDY, NOTES, ROSE, SETTINGS, WINDOW, TYPE }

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
        Glyph.ROSE -> {
            drawCircle(c, 9f, Offset(12f, 12f), style = line)
            if (filled) drawCircle(c.copy(alpha = .30f), 9f, Offset(12f, 12f))
            drawCircle(c, 2.4f, Offset(12f, 12f), style = Stroke(1.4f))
            for (i in 0 until 8) {
                val a = i * PI / 4 + PI / 8
                drawLine(c, Offset(12f + 2.4f * cos(a).toFloat(), 12f + 2.4f * sin(a).toFloat()), Offset(12f + 9f * cos(a).toFloat(), 12f + 9f * sin(a).toFloat()), 1.2f)
            }
        }
        Glyph.SETTINGS -> {
            for ((y, x) in listOf(6.5f to 15.5f, 12f to 8.5f, 17.5f to 13.5f)) {
                drawLine(c, Offset(3.5f, y), Offset(x - 2.3f, y), 1.6f, StrokeCap.Round)
                drawLine(c, Offset(x + 2.3f, y), Offset(20.5f, y), 1.6f, StrokeCap.Round)
                if (filled) drawCircle(c.copy(alpha = .30f), 2.3f, Offset(x, y))
                drawCircle(c, 2.3f, Offset(x, y), style = Stroke(1.5f))
            }
        }
        Glyph.WINDOW -> translate(4.5f, 2.2f) {
            val arch = lancetPath(Size(15f, 19.6f), 0.82f)
            if (filled) drawPath(arch, c.copy(alpha = .30f))
            drawPath(arch, c, style = line)
            drawLine(c, Offset(7.5f, 0.4f), Offset(7.5f, 19.6f), 1.2f)
            drawLine(c, Offset(0f, 12.4f), Offset(15f, 12.4f), 1.2f)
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

/** 가장자리가 고르지 않은 유리 조각 하나. [seed] 마다 모양이 조금씩 다르다. */
fun shardPath(size: Size, seed: Int): Path {
    val r = java.util.Random(seed * 7919L + 13)
    fun j(v: Float) = v * (r.nextFloat() - .5f)
    val w = size.width
    val h = size.height
    return Path().apply {
        moveTo(w * .14f + j(w * .16f), h * .06f + j(h * .08f))
        lineTo(w * .62f + j(w * .2f), h * .02f + j(h * .03f))
        lineTo(w * .97f + j(w * .04f), h * .26f + j(h * .22f))
        lineTo(w * .92f + j(w * .08f), h * .84f + j(h * .16f))
        lineTo(w * .44f + j(w * .26f), h * .98f + j(h * .03f))
        lineTo(w * .04f + j(w * .05f), h * .70f + j(h * .24f))
        close()
    }
}

/** 빛이 지나는 유리 조각을 그린다. */
fun DrawScope.drawShard(color: Color, seed: Int, lead: Color, at: Offset = Offset.Zero, size: Size = this.size) {
    translate(at.x, at.y) {
        val shape = shardPath(size, seed)
        val b: Rect = shape.getBounds()
        drawPath(
            shape,
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(androidx.compose.ui.graphics.lerp(color, Color.White, .42f), color, androidx.compose.ui.graphics.lerp(color, Color.Black, .34f)),
                center = Offset(b.left + b.width * .38f, b.top + b.height * .34f), radius = b.maxDimension * .78f
            )
        )
        drawPath(shape, lead, style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
    }
}
