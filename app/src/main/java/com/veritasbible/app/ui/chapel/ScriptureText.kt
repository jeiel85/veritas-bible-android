package com.veritasbible.app.ui.chapel

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.ui.VerseTarget

/** 본문에서 한 덩어리로 짜는 절들. [goesOn] 이면 같은 단락이 다음 덩어리로 이어지므로 사이를 띄우지 않는다. */
data class Passage(val verses: List<BibleVerse>, val goesOn: Boolean = false) {
    val key: Int get() = verses.first().id
    operator fun contains(verse: Int): Boolean = verses.any { it.verse == verse }
}

/**
 * 한 덩어리에 담는 절의 수. 절마다 화면 읽기 동작을 하나씩 다는데, 한 노드에 32개가 되면 Compose 가 예외를 던진다.
 * 이름과 성읍을 길게 늘어놓은 단락(민수기 26장, 여호수아 15장 등)이 이 수를 넘는다.
 */
const val PASSAGE_VERSES = 24

/** 단락 시작 표시에서 끊는다. 첫 절은 표시가 없어도 새 단락이다. */
fun passagesOf(verses: List<BibleVerse>, verseByVerse: Boolean): List<Passage> {
    if (verseByVerse) return verses.map { Passage(listOf(it)) }
    val out = mutableListOf<MutableList<BibleVerse>>()
    for (v in verses) {
        if (out.isEmpty() || v.paragraphStart) out += mutableListOf(v) else out.last() += v
    }
    return out.flatMap { paragraph ->
        val parts = paragraph.chunked(PASSAGE_VERSES)
        parts.mapIndexed { i, part -> Passage(part, goesOn = i < parts.lastIndex) }
    }
}

/**
 * 리더의 목록에서 [target] 절이 놓인 항목 위치. 0번은 장의 창이라 본문은 1번부터다.
 *
 * @return 화면의 본문이 아직 그 장이 아니면 null(본문이 뜰 때까지 기다린다).
 *   그 장인데 해당 절이 없으면 0(장 맨 위).
 */
fun passageItemIndex(passages: List<Passage>, target: VerseTarget): Int? {
    val first = passages.firstOrNull()?.verses?.firstOrNull() ?: return null
    if (first.book != target.book || first.chapter != target.chapter) return null
    val index = passages.indexOfFirst { target.verse in it }
    return if (index >= 0) index + 1 else 0
}

/**
 * 화면에 짤 때만 쓰는 문장 부호 다듬기. 자료의 글자는 바꾸지 않는다.
 * 원문 자료가 여는 따옴표를 `로, 닫는 따옴표를 '로 적고 물음표 앞을 띄워 두어서다.
 */
fun typeset(text: String): String = quoted(text).replace(" ?", "?").replace(" !", "!").trim()

/** 따옴표만 바꾼다. 글자 수가 그대로라 글자 번호로 적어 둔 연구 표시가 어긋나지 않는다. */
fun quoted(text: String): String = text.replace('`', '‘').replace('\'', '’')

/** 우리말 자료가 비어 있어 영어 본문이 대신 들어간 절인지. */
fun missingKorean(verse: BibleVerse): Boolean = verse.text.none { it in '가'..'힣' }

class SetText(val text: AnnotatedString, val ranges: List<Pair<BibleVerse, TextRange>>) {
    fun verseAt(offset: Int): BibleVerse? =
        ranges.firstOrNull { offset < it.second.end }?.first ?: ranges.lastOrNull()?.first
}

fun setPassage(passage: Passage, english: Boolean, number: SpanStyle, absent: SpanStyle): SetText {
    val ranges = ArrayList<Pair<BibleVerse, TextRange>>(passage.verses.size)
    val text = buildAnnotatedString {
        passage.verses.forEachIndexed { i, v ->
            val start = length
            // 끊기지 않는 빈칸이라 번호만 줄 끝에 남지 않는다.
            withStyle(number) { append(v.verse.toString()); append('\u00A0') }
            if (!english && missingKorean(v)) withStyle(absent) { append(typeset(v.textEn)) }
            else append(typeset(if (english) v.textEn else v.text))
            ranges += v to TextRange(start, length)
            if (i < passage.verses.lastIndex) append(' ')
        }
    }
    return SetText(text, ranges)
}

fun scriptureStyle(size: Int, english: Boolean, color: Color) = TextStyle(
    fontFamily = Scripture,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    // 한글은 글자가 꽉 차 있어 로마자보다 줄 사이를 넓게 둔다.
    lineHeight = if (english) 1.62.em else 1.86.em,
    letterSpacing = if (english) 0.sp else (-0.012).em,
    color = color,
    localeList = LocaleList(if (english) "en" else "ko"),
    lineBreak = WholeWords.lineBreak,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
)

/** 절마다 칠한 빛과 고른 표시를 글자 뒤에 그린다. */
private fun DrawScope.drawMarks(
    layout: TextLayoutResult, set: SetText, chapel: Chapel, accent: Color, selected: Set<Int>, fontPx: Float
) {
    for ((verse, range) in set.ranges) {
        val light = verse.highlightColor?.let(::highlightLight)
        val picked = verse.id in selected
        if (light == null && !picked) continue
        val last = layout.getLineForOffset((range.end - 1).coerceAtLeast(range.start))
        for (line in layout.getLineForOffset(range.start)..last) {
            val from = maxOf(range.start, layout.getLineStart(line))
            val to = minOf(range.end, layout.getLineEnd(line, visibleEnd = true))
            if (to <= from) continue
            val x0 = layout.getHorizontalPosition(from, true) - fontPx * .12f
            val x1 = (if (to >= layout.getLineEnd(line, visibleEnd = true)) layout.getLineRight(line) else layout.getHorizontalPosition(to, true)) + fontPx * .12f
            val base = layout.getLineBaseline(line)
            val top = base - fontPx * 1.04f
            val height = fontPx * 1.42f
            if (light != null) {
                val a = if (chapel.dark) .40f else .46f
                drawRoundRect(
                    Brush.horizontalGradient(
                        0f to light.copy(alpha = a * .7f), .16f to light.copy(alpha = a), .8f to light.copy(alpha = a * .82f), 1f to light.copy(alpha = a * .6f),
                        startX = x0, endX = x1
                    ),
                    Offset(x0, top), Size(x1 - x0, height), CornerRadius(fontPx * .10f)
                )
            }
            if (picked) {
                drawRoundRect(accent.copy(alpha = if (chapel.dark) .16f else .14f), Offset(x0, top), Size(x1 - x0, height), CornerRadius(fontPx * .10f))
                drawLine(
                    accent, Offset(x0 + fontPx * .12f, base + fontPx * .40f), Offset(x1 - fontPx * .12f, base + fontPx * .40f),
                    strokeWidth = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.6.dp.toPx(), 3.2.dp.toPx()))
                )
            }
        }
    }
}

/** 본문 한 덩어리. 눌린 자리의 절을 [onVerse] 로 알린다. */
@Composable
fun ScripturePassage(
    passage: Passage,
    english: Boolean,
    size: Int,
    accent: Color,
    selected: Set<Int>,
    selectLabel: (Int) -> String,
    onVerse: (BibleVerse) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LocalChapel.current.ink,
    onLayout: (SetText, TextLayoutResult) -> Unit = { _, _ -> }
) {
    val chapel = LocalChapel.current
    val set = remember(passage, english, accent, chapel) {
        setPassage(
            passage, english,
            number = SpanStyle(color = accent, fontFamily = Ui, fontWeight = FontWeight.SemiBold, fontSize = 0.58.em, baselineShift = BaselineShift(0.46f), letterSpacing = 0.sp),
            absent = SpanStyle(color = chapel.soft)
        )
    }
    var layout by remember(set) { mutableStateOf<TextLayoutResult?>(null) }
    val tapped by rememberUpdatedState(onVerse)
    Text(
        text = set.text,
        style = scriptureStyle(size, english, color),
        onTextLayout = { layout = it; onLayout(set, it) },
        modifier = modifier
            .testTag("passage_${passage.verses.first().verse}")
            .semantics {
                customActions = passage.verses.map { v ->
                    CustomAccessibilityAction(selectLabel(v.verse)) { tapped(v); true }
                }
            }
            .drawBehind { layout?.let { drawMarks(it, set, chapel, accent, selected, size.sp.toPx()) } }
            .pointerInput(set) {
                detectTapGestures { at -> layout?.let { l -> set.verseAt(l.getOffsetForPosition(at))?.let(tapped) } }
            }
    )
}

/** 우리말 옆에 놓는 영어의 먹빛. 한 걸음 물러서되, 하이라이트 위에서는 묻히지 않게 본문만큼 진하다. */
@Composable
fun englishInk(verse: BibleVerse): Color = LocalChapel.current.let { if (verse.highlightColor == null) it.soft else it.ink }

/** 한 절을 두 언어로 나란히. 넓으면 번호를 가운데 두고 양쪽에, 좁으면 위아래로 놓는다. */
@Composable
fun ParallelVerse(
    verse: BibleVerse,
    wide: Boolean,
    size: Int,
    accent: Color,
    selected: Set<Int>,
    selectLabel: (Int) -> String,
    onVerse: (BibleVerse) -> Unit,
    modifier: Modifier = Modifier,
    onLayout: (SetText, TextLayoutResult) -> Unit = { _, _ -> }
) {
    val one = remember(verse) { Passage(listOf(verse)) }
    val englishSize = (size - 2).coerceAtLeast(11)
    if (wide) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            ScripturePassage(one, false, size, accent, selected, selectLabel, onVerse, Modifier.weight(1f), onLayout = onLayout)
            ScripturePassage(one, true, englishSize, accent, selected, selectLabel, onVerse, Modifier.weight(1f), color = englishInk(verse))
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ScripturePassage(one, false, size, accent, selected, selectLabel, onVerse, onLayout = onLayout)
            if (!missingKorean(verse)) {
                ScripturePassage(one, true, englishSize, accent, selected, selectLabel, onVerse, Modifier.padding(start = (size * .5f).dp), color = englishInk(verse))
            }
        }
    }
}

/** 하이라이트로 저장해 온 색값과, 유리로 보일 때의 색. 저장 형식은 처음 그대로다. */
val HighlightGlass: List<Pair<String, Color>> = listOf(
    "#E74C3C" to Color(0xFFD9412F),
    "#F1C40F" to Color(0xFFEDB21C),
    "#2ECC71" to Color(0xFF2FA866),
    "#3498DB" to Color(0xFF2F7FD6),
    "#9B59B6" to Color(0xFF8A4FC0)
)

/** 저장된 색값의 빛. 모르는 값이면 그 색 그대로, 읽을 수 없으면 null. */
fun highlightLight(hex: String): Color? =
    HighlightGlass.firstOrNull { it.first.equals(hex, ignoreCase = true) }?.second
        ?: try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: IllegalArgumentException) {
            null
        }
