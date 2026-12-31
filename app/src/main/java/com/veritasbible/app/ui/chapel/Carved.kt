package com.veritasbible.app.ui.chapel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 화면 이름. */
@Composable
fun RoomTitle(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier = modifier.semantics { heading() },
    style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 40.sp, letterSpacing = (-.5).sp, color = LocalChapel.current.ink)
)

/** 벽에 파인 홈 위에 글을 쓰는 칸. */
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

/** 그 장의 유리만 담은 작은 창. */
@Composable
fun PaneWindow(bookId: Int, chapter: Int, modifier: Modifier) {
    val window = rememberWindows()[bookId] ?: return
    val glass by rememberGlass(bookId, thumb = true)
    val pane = window.panes.getOrNull(chapter - 1)
    val camera = remember(pane) { { aspect: Float -> if (pane == null) wholeCamera(aspect) else cameraFor(pane.bounds.center, .5f, aspect) } }
    ChapelWindow(glass, window, null, camera, modifier, inset = 2.4f)
}

/** 창 예순여섯을 한 줄로 세운 띠. [level] 만큼 불이 든다. */
@Composable
fun WindowFrieze(level: (Int) -> Float, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val windows = rememberWindows()
    val list = remember(windows) { windows.values.sortedBy { it.bookId } }
    Canvas(modifier) {
        if (list.isEmpty()) return@Canvas
        val gap = 7.dp.toPx()
        val w = (size.width - gap) / list.size
        list.forEach { window ->
            val x = (window.bookId - 1) * w + if (window.bookId > 39) gap else 0f
            val on = level(window.bookId).coerceIn(0f, 1f)
            val s = Size(w * .80f, size.height)
            val shape = lancetPath(s, .9f)
            translate(x, 0f) {
                drawPath(shape, if (chapel.dark) Color(0xFF151D3A) else Color(0xFF4A5268))
                if (on > 0f) drawPath(
                    shape,
                    Brush.verticalGradient(listOf(window.glow, window.accent, lerp(window.deep, window.accent, .5f)), 0f, s.height),
                    alpha = .35f + .65f * on
                )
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
