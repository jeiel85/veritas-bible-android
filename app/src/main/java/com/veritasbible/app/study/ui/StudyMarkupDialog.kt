package com.veritasbible.app.study.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.aboveKeyboard
import com.veritasbible.app.ui.screens.ChapelButton
import com.veritasbible.app.ui.tr

/** 벽에서 한 겹 나온 큰 판. 고를 것이 많은 물음에 쓴다. 아래 단추 줄은 늘 보인다. */
@Composable
internal fun StoneSheet(title: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, buttons: @Composable RowScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(modifier.aboveKeyboard().padding(horizontal = 14.dp, vertical = 20.dp).widthIn(max = 620.dp).fillMaxWidth(), shape = RoundedCornerShape(4.dp), color = LocalChapel.current.raised) {
            Column {
                Text(title, Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 12.dp).semantics { heading() }, style = headline(21, LocalChapel.current.ink, 1.4f))
                content()
                Groove()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), Arrangement.End, Alignment.CenterVertically
                ) {
                    TextButton(onDismiss, Modifier.padding(end = 8.dp)) { Text(tr("common_cancel")) }
                    buttons()
                }
            }
        }
    }

/**
 * 낱말을 골라 표시하기: 절 → 낱말(처음과 끝) → 종류 → 메모.
 *
 * 고른 자리는 원본 절의 글자 번호로 [onSave] 에 넘긴다.
 */
@Composable
fun StudyMarkupDialog(
    verses: List<BibleVerse>, initialVerse: BibleVerse?,
    onSave: (verse: BibleVerse, startOffset: Int, endOffset: Int, selectedText: String, markType: String, memo: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var verseId by rememberSaveable { mutableStateOf((initialVerse ?: verses.firstOrNull())?.id) }
    val verse = verses.firstOrNull { it.id == verseId }
    val tokens = remember(verse?.id) { tokenize(verse?.text.orEmpty()) }
    var anchor by rememberSaveable(verseId) { mutableStateOf<Int?>(null) }
    var extend by rememberSaveable(verseId) { mutableStateOf<Int?>(null) }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var memo by rememberSaveable { mutableStateOf("") }
    val (start, end) = computeRange(tokens, anchor, extend)
    val selected = if (verse != null && end > start && end <= verse.text.length) verse.text.substring(start, end) else ""

    StoneSheet(
        tr("study_markup_dialog_title"), onDismiss,
        buttons = {
            ChapelButton(tr("common_save"), MaterialTheme.colorScheme.primary, true, Modifier.testTag("study_markup_save"), enabled = verse != null && type != null && selected.isNotEmpty()) {
                val v = verse
                val t = type
                if (v != null && t != null) onSave(v, start, end, selected, t, memo.trim().ifBlank { null })
            }
        }
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            if (verse == null) {
                Quiet(tr("study_passage_empty"), Modifier.padding(horizontal = 24.dp))
                return@Column
            }
            SmallLabel(tr("study_markup_pick_verse"), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 2.dp))
            VerseStrip(verses, verse) { verseId = it.id }
            SmallLabel(tr("study_markup_pick_words"), Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp))
            Words(tokens, anchor, extend, type, Modifier.padding(horizontal = 19.dp)) { i ->
                when {
                    anchor == null -> { anchor = i; extend = i }
                    anchor == i && extend == i -> { anchor = null; extend = null }
                    else -> extend = i
                }
            }
            Column(Modifier.padding(horizontal = 24.dp)) {
                SmallLabel(tr("study_markup_pick_type"), Modifier.padding(top = 16.dp, bottom = 4.dp))
                MarkTypePicker(type, "study_markup_type") { type = it }
                Spacer(Modifier.height(12.dp))
                CarvedArea(tr("study_markup_memo_label"), memo, { memo = it }, tag = "study_markup_memo", lines = 2)
            }
        }
    }
}

/** 절을 고르는 줄. 고른 절의 번호에 빛이 든다. */
@Composable
private fun VerseStrip(verses: List<BibleVerse>, picked: BibleVerse, onPick: (BibleVerse) -> Unit) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val several = remember(verses) { verses.map { it.chapter }.distinct().size > 1 }
    val list = rememberLazyListState((verses.indexOf(picked) - 2).coerceAtLeast(0))
    LazyRow(state = list, contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(verses, key = { _, v -> v.id }) { _, v ->
            val on = v.id == picked.id
            Box(
                Modifier.defaultMinSize(48.dp, 48.dp).selectable(on, role = Role.RadioButton) { onPick(v) }.testTag("markup_verse_chip_${v.id}")
                    .drawBehind { if (on) drawLight(chapel, light, Rect(Offset(3.dp.toPx(), 7.dp.toPx()), Offset(size.width - 3.dp.toPx(), size.height - 7.dp.toPx()))) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) { Text(if (several) "${v.chapter}:${v.verse}" else "${v.verse}", style = serif(17, if (on) chapel.ink else chapel.soft, bold = on, line = 1.3f)) }
        }
    }
}

/** 절을 낱말로 풀어 놓은 것. 고른 말에는 고른 종류의 빛이 이어서 비친다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Words(tokens: List<Token>, anchor: Int?, extend: Int?, type: String?, modifier: Modifier, onTap: (Int) -> Unit) {
    val chapel = LocalChapel.current
    val light by animateColorAsState(if (type == null) MaterialTheme.colorScheme.primary else markLight(type), tween(260), label = "word")
    val range = if (anchor == null || extend == null) IntRange.EMPTY else minOf(anchor, extend)..maxOf(anchor, extend)
    FlowRow(modifier.fillMaxWidth()) {
        tokens.forEachIndexed { i, token ->
            val on = i in range
            Box(
                Modifier.defaultMinSize(48.dp, 48.dp).toggleable(on, role = Role.Checkbox) { onTap(i) }.testTag("markup_word_chip_$i")
                    .drawBehind {
                        val y = size.height - 10.dp.toPx()
                        if (on) {
                            // 이웃한 말까지 골랐으면 빛이 끊기지 않는다.
                            val from = if (i > range.first) 0f else 2.dp.toPx()
                            val to = if (i < range.last) size.width else size.width - 2.dp.toPx()
                            drawLight(chapel, light, Rect(from, 9.dp.toPx(), to, y))
                        } else drawLine(chapel.ink.copy(alpha = .22f), Offset(5.dp.toPx(), y), Offset(size.width - 5.dp.toPx(), y), 1.dp.toPx())
                    }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) { Text(token.text, style = serif(18, chapel.ink, line = 1.4f)) }
        }
    }
}

/** 표시의 종류 고르기. 처음에는 자주 쓰는 다섯만, 펼치면 열여덟 가지가 모두 보인다. */
@Composable
internal fun MarkTypePicker(picked: String?, tag: String, all: Boolean = false, onPick: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(all || picked in MarkType.ADVANCED) }
    @Composable
    fun Types(types: List<String>) = ChipFlow {
        types.forEach { t -> GlassChip(tr("mark_type_$t"), markLight(t), picked == t, { onPick(t) }, Modifier.testTag("${tag}_$t")) }
    }
    Column(if (all) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
        Types(MarkType.ESSENTIAL)
        AnimatedVisibility(open) { Types(MarkType.ADVANCED) }
        if (!all) TextButton({ open = !open }) { Text(tr(if (open) "study_markup_types_fewer" else "study_markup_advanced_toggle")) }
    }
}

internal data class Token(val text: String, val start: Int, val end: Int)

/** 빈칸으로 나눈 낱말과 원본에서의 글자 번호. */
internal fun tokenize(text: String): List<Token> {
    val list = mutableListOf<Token>()
    var i = 0
    while (i < text.length) {
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length) break
        val start = i
        while (i < text.length && !text[i].isWhitespace()) i++
        list.add(Token(text.substring(start, i), start, i))
    }
    return list
}

/** 고른 두 낱말 사이의 글자 범위. 어느 쪽을 먼저 골랐든 앞에서 뒤로 잡는다. */
internal fun computeRange(tokens: List<Token>, anchorIndex: Int?, extendIndex: Int?): Pair<Int, Int> {
    if (anchorIndex == null || extendIndex == null || tokens.isEmpty()) return 0 to 0
    val lo = minOf(anchorIndex, extendIndex).coerceIn(0, tokens.lastIndex)
    val hi = maxOf(anchorIndex, extendIndex).coerceIn(0, tokens.lastIndex)
    return tokens[lo].start to tokens[hi].end
}
