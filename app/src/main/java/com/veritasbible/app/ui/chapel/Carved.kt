package com.veritasbible.app.ui.chapel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 화면 이름. */
@Composable
fun RoomTitle(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier = modifier.semantics { heading() },
    style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 40.sp, letterSpacing = (-.5).sp, color = LocalChapel.current.ink)
)

/** 나무 선반 위에 글을 쓰는 칸. */
@Composable
fun CarvedField(
    value: String, onValueChange: (String) -> Unit, hint: String, clearLabel: String, tag: String,
    modifier: Modifier = Modifier, size: Int = 24
) {
    val chapel = LocalChapel.current
    val focus = LocalFocusManager.current
    val style = WholeWords.copy(fontFamily = Scripture, fontSize = size.sp, lineHeight = (size * 1.45f).sp, color = chapel.ink)
    Row(
        modifier.fillMaxWidth().drawBehind {
            val y = this.size.height - 2.dp.toPx()
            drawRect(Color.Black.copy(alpha = if (chapel.dark) .75f else .34f), Offset(0f, y - 2.dp.toPx()), Size(this.size.width, 2.dp.toPx()))
            drawRect(Color.White.copy(alpha = if (chapel.dark) .13f else .85f), Offset(0f, y), Size(this.size.width, 1.2.dp.toPx()))
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value, onValueChange, Modifier.weight(1f).padding(top = 12.dp, bottom = 14.dp).testTag(tag), textStyle = style, singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text(hint, style = style.copy(color = chapel.faint), maxLines = 1)
                    field()
                }
            }
        )
        if (value.isNotEmpty()) IconButton(onClick = { onValueChange("") }) { Icon(Icons.Rounded.Close, clearLabel, tint = chapel.soft) }
    }
}

/** 그 책의 풍경이 보이는 작은 창. 장마다 보이는 자리가 조금씩 다르다. */
@Composable
fun PaneWindow(bookId: Int, chapter: Int, modifier: Modifier) {
    val window = rememberWindows()[bookId] ?: return
    val view by rememberView(bookId, thumb = true)
    ChapelWindow(view, SmallSash, modifier, frame = 3.dp, camera = { chapterCamera(chapter, window.chapters, it, .74f) })
}

private val SmallSash = Sash.grid(2, 3)

/** 작은 네모 창 하나. [lit] 만큼 유리가 맑아져 창밖 빛이 보인다. */
fun DrawScope.drawSmallPane(chapel: Chapel, light: Color, lit: Float, area: Size = size) {
    val frame = (area.minDimension * .10f).coerceIn(1.dp.toPx(), 2.dp.toPx())
    drawRect(if (chapel.dark) Color(0xFF8A6D50) else Color(0xFFB98F60), size = area)
    val inner = Size(area.width - frame * 2, area.height - frame * 2)
    translate(frame, frame) {
        drawRect(if (chapel.dark) Color(0xFF39404A) else Color(0xFFDDE0DB), size = inner)
        if (lit > 0f) drawRect(Brush.verticalGradient(listOf(lerp(light, Color.White, .72f), lerp(light, Color.White, .30f), light), 0f, inner.height), size = inner, alpha = lit)
        val bar = frame * .7f
        val wood = if (chapel.dark) Color(0xFF8A6D50) else Color(0xFFF3EDE1)
        drawRect(wood, Offset((inner.width - bar) / 2, 0f), Size(bar, inner.height))
        drawRect(wood, Offset(0f, inner.height * .5f - bar / 2), Size(inner.width, bar))
    }
}

/** 창 예순여섯을 한 줄로 세운 띠. [level] 만큼 유리가 맑다. */
@Composable
fun WindowFrieze(level: (Int) -> Float, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val windows = rememberWindows()
    val list = remember(windows) { windows.values.sortedBy { it.bookId } }
    Canvas(modifier) {
        if (list.isEmpty()) return@Canvas
        val gap = 7.dp.toPx()
        val w = (size.width - gap) / list.size
        val rail = 1.6.dp.toPx()
        list.forEach { window ->
            val x = (window.bookId - 1) * w + if (window.bookId > 39) gap else 0f
            val on = level(window.bookId).coerceIn(0f, 1f)
            val s = Size(w * .82f, size.height - rail * 2)
            translate(x, rail) {
                drawRect(if (chapel.dark) Color(0xFF39404A) else Color(0xFFD3D6D1), size = s)
                if (on > 0f) drawRect(
                    Brush.verticalGradient(listOf(lerp(window.glow, window.accent, .25f), window.accent, lerp(window.deep, window.accent, .5f)), 0f, s.height),
                    size = s, alpha = .35f + .65f * on
                )
            }
        }
        // 창들을 위아래로 잡아 주는 나무 살. 구약과 신약 사이는 벽이다.
        val wood = if (chapel.dark) Color(0xFF8A6D50) else Color(0xFFB98F60)
        val old = 39 * w - w * .18f
        for (y in listOf(0f, size.height - rail)) {
            drawRect(wood, Offset(0f, y), Size(old, rail))
            drawRect(wood, Offset(39 * w + gap, y), Size(size.width - 39 * w - gap - w * .18f, rail))
        }
    }
}

/** 예배당 앞에 거는 찬송가 번호판. 나무 틀에 흰 숫자판을 끼운다. */
@Composable
fun NumberBoard(number: Int, label: String, modifier: Modifier = Modifier, plate: Dp = 62.dp) {
    val chapel = LocalChapel.current
    val oak = rememberOak()
    val density = LocalDensity.current
    val digits = number.toString()
    val margin = plate * .13f
    val gap = 3.dp
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = label }
            .drawBehind {
                drawHungShadow(chapel, size, 6.dp.toPx())
                drawTimber(chapel, oak, Rect(0f, 0f, size.width, size.height), false)
                // 숫자판이 끼워진 홈
                val m = margin.toPx()
                drawRect(Color(0xFF2A1D10).copy(alpha = .55f), Offset(m - 1.dp.toPx(), m - 1.5.dp.toPx()), Size(size.width - m * 2 + 2.dp.toPx(), size.height - m * 2 + 2.5.dp.toPx()))
            }
            .padding(margin),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        digits.forEach { digit ->
            Box(
                Modifier.size(plate * .70f, plate).drawBehind {
                    drawRect(if (chapel.dark) Color(0xFFE2D9C9) else Color(0xFFFCFBF7))
                    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .10f), Color.Transparent), 0f, 5.dp.toPx()))
                },
                contentAlignment = Alignment.Center
            ) {
                // 판의 크기가 정해져 있으니 숫자도 판에 맞춘다.
                val fs = with(density) { (plate * .80f).toSp() }
                Text(digit.toString(), modifier = Modifier.clearAndSetSemantics {}, style = TextStyle(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = fs, lineHeight = fs, color = Color(0xFF1D1B18)))
            }
        }
    }
}

/** 띠에서 [x] 자리에 선 책 번호. */
fun friezeBookAt(x: Float, width: Float, gap: Float, books: Int = 66): Int {
    val w = (width - gap) / books
    val at = if (x > w * 39 + gap) x - gap else x
    return (at / w).toInt().coerceIn(0, books - 1) + 1
}
