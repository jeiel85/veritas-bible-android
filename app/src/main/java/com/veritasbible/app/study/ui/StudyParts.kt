package com.veritasbible.app.study.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.ui.chapel.BookWindow
import com.veritasbible.app.ui.chapel.Chapel
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.Scripture
import com.veritasbible.app.ui.chapel.Ui
import com.veritasbible.app.ui.chapel.TypingDialog
import com.veritasbible.app.ui.chapel.WholeWords
import com.veritasbible.app.ui.chapel.aboveKeyboard
import com.veritasbible.app.ui.chapel.drawShard
import com.veritasbible.app.ui.chapel.lancetPath
import com.veritasbible.app.ui.chapel.legible
import com.veritasbible.app.ui.screens.StoneButton
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import kotlinx.coroutines.delay

/** 연구 화면 글의 가장 넓은 폭. */
internal val PanelWidth = 680.dp

internal fun serif(size: Int, color: Color, bold: Boolean = false, line: Float = 1.6f) = WholeWords.copy(
    fontFamily = Scripture, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, fontSize = size.sp, lineHeight = (size * line).sp, color = color
)

/** 제목은 줄 길이도 고르게 맞춘다. */
internal fun headline(size: Int, color: Color, line: Float = 1.42f) = serif(size, color, bold = true, line = line).copy(lineBreak = LineBreak.Heading)

/** 쓰는 칸의 글. 치는 동안 줄이 앞뒤로 옮겨 다니지 않게 글자 단위로 끊는다. */
private fun typing(size: Int, color: Color, line: Float = 1.6f) = TextStyle(fontFamily = Scripture, fontSize = size.sp, lineHeight = (size * line).sp, color = color)

internal fun plain(size: Int, color: Color, bold: Boolean = false) = WholeWords.copy(
    fontFamily = Ui, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, fontSize = size.sp, lineHeight = (size * 1.5f).sp, color = color
)

// ---- 돌과 빛 ----------------------------------------------------------------

/** 돌에 파인 가로 홈. 위 턱은 그늘지고 아래 턱은 빛을 받는다. */
internal fun DrawScope.drawGroove(chapel: Chapel, y: Float, from: Float = 0f, to: Float = size.width) {
    drawRect(Color.Black.copy(alpha = if (chapel.dark) .62f else .26f), Offset(from, y), Size(to - from, 1.6.dp.toPx()))
    drawRect(Color.White.copy(alpha = if (chapel.dark) .10f else .80f), Offset(from, y + 1.6.dp.toPx()), Size(to - from, 1.dp.toPx()))
}

@Composable
internal fun Groove(modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    Canvas(modifier.fillMaxWidth().height(3.dp)) { drawGroove(chapel, 0f) }
}

/** 글을 쓸 자리만큼 벽을 얕게 파낸다. 쓰는 동안에는 아래 턱에 [light] 가 고인다. */
internal fun Modifier.recess(chapel: Chapel, light: Color, lit: () -> Float = { 0f }): Modifier = drawBehind {
    val corner = CornerRadius(3.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = if (chapel.dark) .30f else .06f), cornerRadius = corner)
    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (chapel.dark) .50f else .15f), Color.Transparent), 0f, 7.dp.toPx()), cornerRadius = corner)
    drawRect(Color.White.copy(alpha = if (chapel.dark) .12f else .85f), Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
    val on = lit()
    if (on > 0f) {
        drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, light.copy(alpha = .18f * on)), size.height * .25f, size.height), cornerRadius = corner)
        drawRect(light.copy(alpha = .9f * on), Offset(size.width * (1 - on) / 2, size.height - 2.dp.toPx()), Size(size.width * on, 2.dp.toPx()))
    }
}

private val Bloom = listOf(7f to .05f, 4f to .07f, 1.8f to .10f)

/** 유리를 지나 벽에 비친 빛 한 조각. 본문의 표시와 고른 칸이 모두 이 빛을 쓴다. */
internal fun DrawScope.drawLight(chapel: Chapel, light: Color, area: Rect, on: Float = 1f) {
    if (on <= 0f || area.width <= 0f) return
    clipRect(area.left, area.top, area.right, area.bottom, ClipOp.Difference) {
        for ((spread, alpha) in Bloom) {
            val g = spread.dp.toPx()
            drawRoundRect(light.copy(alpha = alpha * on), Offset(area.left - g, area.top - g), Size(area.width + 2 * g, area.height + 2 * g), CornerRadius(g + 2.dp.toPx()))
        }
    }
    val a = MarkupTheme.strength(chapel.dark) * on
    drawRect(
        Brush.horizontalGradient(
            0f to light.copy(alpha = a * .76f), .16f to light.copy(alpha = a), .8f to light.copy(alpha = a * .88f), 1f to light.copy(alpha = a * .7f),
            startX = area.left, endX = area.right
        ),
        area.topLeft, area.size
    )
    // 유리의 아랫날. 옅은 빛깔도 벽에서 끝이 보이게 한다.
    drawRect(chapel.legible(light, 3f).copy(alpha = on), Offset(area.left, area.bottom - 1.6.dp.toPx()), Size(area.width, 1.6.dp.toPx()))
}

/** [start]~[end] 글자가 놓인 자리. 줄이 바뀌면 줄마다 하나씩이다. */
internal fun lightAreas(layout: TextLayoutResult, start: Int, end: Int, fontPx: Float): List<Rect> {
    val length = layout.layoutInput.text.length
    val s = start.coerceIn(0, length)
    val e = end.coerceIn(s, length)
    if (e <= s) return emptyList()
    return (layout.getLineForOffset(s)..layout.getLineForOffset(e - 1)).mapNotNull { line ->
        val from = maxOf(s, layout.getLineStart(line))
        val to = minOf(e, layout.getLineEnd(line, visibleEnd = true))
        if (to <= from) return@mapNotNull null
        val base = layout.getLineBaseline(line)
        Rect(layout.getBoundingBox(from).left - fontPx * .10f, base - fontPx * .98f, layout.getBoundingBox(to - 1).right + fontPx * .10f, base + fontPx * .36f)
    }
}

/** 빛이 비친 말. 표시한 본문을 화면 어디에 옮겨 적어도 본문에서와 같은 모습이다. */
@Composable
internal fun LitText(text: String, light: Color, modifier: Modifier = Modifier, size: Int = 18, maxLines: Int = Int.MAX_VALUE) {
    val chapel = LocalChapel.current
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = serif(size, chapel.ink, line = 1.75f), onTextLayout = { layout = it },
        modifier = modifier.padding(horizontal = 3.dp).drawBehind {
            val l = layout ?: return@drawBehind
            val end = if (l.hasVisualOverflow) l.getLineEnd(l.lineCount - 1, visibleEnd = true) else text.length
            lightAreas(l, 0, end, size.sp.toPx()).forEach { drawLight(chapel, light, it) }
        }
    )
}

// ---- 글 ---------------------------------------------------------------------

@Composable
internal fun PanelTitle(text: String, note: String? = null, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    Column(modifier) {
        Text(text, Modifier.semantics { heading() }, style = headline(21, chapel.ink, 1.45f))
        if (note != null) Text(note, Modifier.padding(top = 5.dp), style = plain(14, chapel.soft))
    }
}

/** 칸이나 묶음의 작은 이름. */
@Composable
internal fun SmallLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = plain(13, LocalChapel.current.soft, bold = true))

@Composable
internal fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = plain(14, LocalChapel.current.faint))

// ---- 쓰는 칸 ----------------------------------------------------------------

/** 벽을 파낸 자리에 글을 쓰는 칸. */
@Composable
internal fun CarvedArea(
    label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    tag: String? = null, hint: String = "", lines: Int = 2, size: Int = 17
) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    var focused by remember { mutableStateOf(false) }
    val lit by animateFloatAsState(if (focused) 1f else 0f, tween(260), label = "field")
    val style = typing(size, chapel.ink)
    BasicTextField(
        value, onValueChange,
        modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier).onFocusChanged { focused = it.isFocused },
        textStyle = style, singleLine = lines == 1, minLines = lines, cursorBrush = SolidColor(light),
        keyboardOptions = if (lines == 1) KeyboardOptions(imeAction = ImeAction.Next) else KeyboardOptions.Default,
        // 이름을 칸 안에 두어야 화면 낭독기가 어느 칸인지 함께 읽는다.
        decorationBox = { field ->
            Column {
                if (label.isNotEmpty()) SmallLabel(label, Modifier.padding(bottom = 7.dp))
                Box(
                    Modifier.fillMaxWidth().recess(chapel, light) { lit }.defaultMinSize(minHeight = 48.dp).padding(horizontal = 14.dp, vertical = 11.dp),
                    contentAlignment = if (lines == 1) Alignment.CenterStart else Alignment.TopStart
                ) {
                    if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = style.copy(fontSize = (size - 2).sp, color = chapel.faint))
                    field()
                }
            }
        }
    )
}

/**
 * 새로 적는 자리. 적어 둔 것이 있으면 접혀 있어서 글이 먼저 보인다.
 *
 * [add] 단추는 접혀 있을 때는 자리를 펴고, 펴 있을 때는 저장한다. 저장한 뒤에도 이어 적도록 펴 둔다.
 */
@Composable
internal fun WritingPlace(add: String, tag: String, empty: Boolean, enabled: Boolean = true, onAdd: () -> Unit, fields: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val writing = open || empty
    Column(Modifier.padding(top = 20.dp)) {
        AnimatedVisibility(writing) { Column(Modifier.padding(bottom = 18.dp), content = fields) }
        StoneButton(add, MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag(if (writing) tag else "${tag}_open"), enabled = enabled || !writing) {
            if (writing) onAdd()
            open = true
        }
        if (open && !empty) TextButton({ open = false }, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) { Text(tr("common_close")) }
    }
}

/** 숫자 하나를 쓰는 작은 칸. */
@Composable
internal fun NumberCell(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    var focused by remember { mutableStateOf(false) }
    val lit by animateFloatAsState(if (focused) 1f else 0f, tween(260), label = "number")
    BasicTextField(
        value, { input -> onValueChange(input.filter(Char::isDigit).take(3)) },
        modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        textStyle = typing(19, chapel.ink, 1.3f).copy(textAlign = TextAlign.Center), singleLine = true, cursorBrush = SolidColor(light),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        decorationBox = { field -> Box(Modifier.recess(chapel, light) { lit }.height(48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) { field() } }
    )
}

// ---- 고르는 칸 --------------------------------------------------------------

/**
 * 유리 한 칸. 고르면 그 빛깔이 글자 뒤로 비친다.
 *
 * [on] 이 null 이면 고르는 칸이 아니라 누르는 칸이다. 누르는 자리는 48dp 를 지킨다.
 */
@Composable
internal fun GlassChip(
    text: String, light: Color, on: Boolean?, onClick: () -> Unit, modifier: Modifier = Modifier,
    many: Boolean = false, scripture: Boolean = false, reference: String? = null, removeLabel: String? = null
) {
    val chapel = LocalChapel.current
    val lit by animateFloatAsState(if (on == true) 1f else 0f, tween(220), label = "chip")
    val touch = when {
        on == null -> Modifier.clickable(role = Role.Button, onClickLabel = removeLabel, onClick = onClick)
        many -> Modifier.toggleable(on, role = Role.Checkbox) { onClick() }
        else -> Modifier.selectable(on, role = Role.RadioButton, onClick = onClick)
    }
    Row(
        modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).then(touch).drawBehind {
            val top = 6.dp.toPx()
            val area = Rect(0f, top, size.width, size.height - top)
            if (lit < 1f) drawRoundRect(chapel.ink.copy(alpha = (if (chapel.dark) .075f else .065f) * (1f - lit)), area.topLeft, area.size, CornerRadius(3.dp.toPx()))
            drawLight(chapel, light, area, lit)
        }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(11.dp, 13.dp)) { drawShard(light, text.hashCode(), chapel.lead) }
        Spacer(Modifier.width(8.dp))
        if (reference != null) Text(reference, Modifier.padding(end = 6.dp), style = plain(12, if (on == true) chapel.ink else chapel.faint, bold = true))
        val ink = if (on == false) chapel.soft else chapel.ink
        Text(
            text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp),
            style = if (scripture) serif(15, ink, line = 1.3f) else plain(14, ink, bold = on == true)
        )
        if (removeLabel != null) Icon(Icons.Rounded.Close, null, Modifier.padding(start = 6.dp).size(15.dp), tint = chapel.faint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** 표시해 둔 말 가운데서 고르기. */
@Composable
internal fun MarkupChips(markups: List<StudyMarkup>, picked: Set<String>, many: Boolean, tag: String, onPick: (String) -> Unit) = ChipFlow {
    markups.forEach { m ->
        GlassChip(
            m.selectedText, markLight(m.markType), m.id in picked, { onPick(m.id) }, Modifier.testTag("${tag}_${m.id}"),
            many = many, scripture = true, reference = "${m.chapter}:${m.verse}"
        )
    }
}

/** 나눠 둔 단락 가운데서 고르기. */
@Composable
internal fun DivisionChips(divisions: List<StudyDivision>, picked: Set<String>, many: Boolean, tag: String, onPick: (String) -> Unit) = ChipFlow {
    val light = MaterialTheme.colorScheme.primary
    divisions.forEach { d ->
        GlassChip(d.title, light, d.id in picked, { onPick(d.id) }, Modifier.testTag("${tag}_${d.id}"), many = many, scripture = true, reference = "${d.startChapter}:${d.startVerse}")
    }
}

/** 눌러서 불을 켜는 작은 창. 체크 상자를 대신한다. */
@Composable
internal fun LampRow(text: String, on: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier, style: TextStyle = serif(16, LocalChapel.current.ink)) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val lit by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "lamp")
    Row(
        modifier.defaultMinSize(minHeight = 52.dp).toggleable(on, role = Role.Checkbox, onValueChange = onToggle).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(24.dp, 36.dp)) { drawLancet(chapel, light, lit) }
        Text(text, Modifier.weight(1f).padding(start = 14.dp), style = style)
    }
}

/** 작은 아치 창 하나. [lit] 만큼 불이 든다. */
internal fun DrawScope.drawLancet(chapel: Chapel, light: Color, lit: Float, area: Size = size) {
    val shape = lancetPath(area, .86f)
    drawPath(shape, if (chapel.dark) Color(0xFF070912) else Color(0xFF8E9098))
    val inset = 1.4.dp.toPx()
    val glass = lancetPath(area, .86f, inset)
    drawPath(glass, if (chapel.dark) Color(0xFF161D36) else Color(0xFF535B70))
    if (lit > 0f) drawPath(glass, Brush.verticalGradient(listOf(lerp(light, Color.White, .45f), light, lerp(light, Color.Black, .28f)), 0f, area.height), alpha = lit)
    if (!chapel.dark) return
    // 밤에는 창턱 아래로 빛이 조금 흘러내린다.
    if (lit > 0f) drawRect(Brush.verticalGradient(listOf(light.copy(alpha = .30f * lit), Color.Transparent), area.height, area.height + 7.dp.toPx()), Offset(0f, area.height), Size(area.width, 7.dp.toPx()))
}

/** 아홉 단계의 창을 작게 늘어놓은 것. 글이 적힌 단계에 불이 든다. */
@Composable
internal fun NineLights(written: Set<StudyStep>, window: BookWindow?, modifier: Modifier = Modifier) {
    val label = trf("study_lights_a11y", written.size)
    val chapel = LocalChapel.current
    val light = window?.let { chapel.legible(it.accent) } ?: chapel.soft
    Canvas(modifier.size(152.dp, 24.dp).semantics { contentDescription = label }) {
        val gap = size.width * .033f
        val w = (size.width - gap * 8) / 9
        StudyStep.entries.forEachIndexed { i, step -> translate((w + gap) * i, 0f) { drawLancet(chapel, light, if (step in written) 1f else 0f, Size(w, size.height)) } }
    }
}

// ---- 단추 -------------------------------------------------------------------

@Composable
internal fun RowAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    IconButton(onClick, modifier) { Icon(icon, label, Modifier.size(21.dp), tint = LocalChapel.current.faint) }

@Composable
internal fun EditAction(modifier: Modifier = Modifier, label: String = tr("common_edit"), onClick: () -> Unit) = RowAction(Icons.Outlined.Edit, label, modifier, onClick)

@Composable
internal fun DeleteAction(modifier: Modifier = Modifier, onClick: () -> Unit) = RowAction(Icons.Rounded.DeleteOutline, tr("common_delete"), modifier, onClick)

/** 지우면 되돌릴 수 없는 것에 한 번 묻는다. */
@Composable
internal fun DeleteDialog(title: String, body: String, onDismiss: () -> Unit, onDelete: () -> Unit) = StudyDialog(
    title, onDismiss,
    confirm = {
        TextButton({ onDelete(); onDismiss() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(tr("common_delete")) }
    }
) { Text(body, style = MaterialTheme.typography.bodyLarge) }

/** 벽에서 한 겹 나온 돌 위의 물음. */
@Composable
internal fun StudyDialog(
    title: String, onDismiss: () -> Unit, dismissLabel: String = tr("common_cancel"),
    confirm: @Composable () -> Unit = {}, content: @Composable () -> Unit
) = AlertDialog(
    onDismissRequest = onDismiss, modifier = Modifier.aboveKeyboard(), properties = TypingDialog, containerColor = LocalChapel.current.raised,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = content, confirmButton = confirm,
    dismissButton = { TextButton(onDismiss) { Text(dismissLabel) } }
)

/** 저장·실패를 알리는 띠. 잠깐 보였다 사라진다. */
@Composable
internal fun StudyNotice(viewModel: StudyViewModel, modifier: Modifier = Modifier) {
    val message by viewModel.message.collectAsState()
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(message) {
        shown = message ?: return@LaunchedEffect
        delay(2800)
        viewModel.clearMessage()
    }
    val chapel = LocalChapel.current
    AnimatedVisibility(message != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Text(
            shown, style = MaterialTheme.typography.bodyMedium, color = chapel.stone,
            modifier = Modifier.background(chapel.ink, RoundedCornerShape(3.dp)).padding(horizontal = 18.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

// ---- 단계 화면의 틀 ---------------------------------------------------------

/** 패널 맨 위의 여백. */
internal val PanelTop = 22.dp

/** 단계 하나의 글이 놓이는 벽. 넓은 화면에서도 글줄이 너무 길어지지 않는다. */
@Composable
internal fun StudyPanel(state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) = LazyColumn(
    Modifier.fillMaxSize(), state, horizontalAlignment = Alignment.CenterHorizontally,
    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = PanelTop, bottom = 56.dp), content = content
)

internal fun LazyListScope.part(key: String, top: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) =
    item(key) { Part(top, content) }

internal fun <T> LazyListScope.parts(list: List<T>, key: (T) -> String, top: Dp = 0.dp, content: @Composable ColumnScope.(T) -> Unit) =
    items(list, key = key) { Part(top) { content(it) } }

@Composable
private fun LazyItemScope.Part(top: Dp, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.animateItem().widthIn(max = PanelWidth).fillMaxWidth().padding(top = top), content = content)
