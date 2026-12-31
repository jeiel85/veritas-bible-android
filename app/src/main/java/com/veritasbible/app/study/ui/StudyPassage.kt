package com.veritasbible.app.study.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyMarkupLink
import com.veritasbible.app.ui.chapel.Chapel
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.TitleLight
import com.veritasbible.app.ui.chapel.drawShard
import com.veritasbible.app.ui.chapel.legible
import com.veritasbible.app.ui.chapel.missingKorean
import com.veritasbible.app.ui.chapel.scriptureStyle
import com.veritasbible.app.ui.chapel.quoted
import com.veritasbible.app.ui.chapel.typeset
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.screens.Choice
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import kotlin.math.abs

/** 본문의 낱말을 눌렀을 때 하는 일. READ 면 아무 일도 하지 않는다. */
internal enum class TapMode { READ, MARK, LINK }

/** 본문에서 고른 낱말 하나. [markupId] 는 이미 표시돼 있을 때 그 표시다. */
internal data class Word(val verse: BibleVerse, val start: Int, val end: Int, val text: String, val markupId: String?)

/** 본문을 누르는 방식과, 잇는 중이면 먼저 고른 낱말. */
@Stable
internal class PassageState {
    var mode by mutableStateOf(TapMode.READ)
        private set
    var pending by mutableStateOf<Word?>(null)
        private set

    fun choose(next: TapMode) {
        mode = next
        pending = null
    }

    /** 뒤로 가기는 한 걸음씩: 고른 낱말을 놓고, 그다음 읽기로 돌아간다. */
    fun back() {
        if (pending != null) pending = null else mode = TapMode.READ
    }

    /** 표시할 때는 바로, 이을 때는 두 번째 낱말에서 [connect] 를 부른다. 같은 낱말을 다시 누르면 놓는다. */
    fun tap(word: Word, mark: (Word) -> Unit, connect: (Word, Word) -> Unit) {
        when (mode) {
            TapMode.READ -> Unit
            TapMode.MARK -> mark(word)
            TapMode.LINK -> {
                val from = pending
                when {
                    from == null -> pending = word
                    from.verse.id == word.verse.id && from.start == word.start -> pending = null
                    else -> { connect(from, word); pending = null }
                }
            }
        }
    }
}

/** 화면에 놓인 절 하나: 글이 놓인 자리와 줄. */
private class VersePlace(val index: Int, val origin: Offset, val layout: TextLayoutResult)

/**
 * 본문 패널. 표시한 말은 글자 뒤로 유리빛이 비치고, 이은 말은 납선으로 잇는다.
 *
 * 표시 위치는 `verse.text` 의 글자 번호라서 여기서는 글자 수가 바뀌는 다듬기를 하지 않는다.
 */
@Composable
internal fun PassageText(
    verses: List<BibleVerse>, markups: List<StudyMarkup>, links: List<StudyMarkupLink>, state: PassageState, fontSize: Int,
    onMark: (Word) -> Unit, onConnect: (Word, Word) -> Unit, modifier: Modifier = Modifier, top: Dp = 16.dp
) {
    val chapel = LocalChapel.current
    val list = rememberLazyListState()
    val byVerse = remember(markups) { markups.groupBy { it.verseId } }
    val byId = remember(markups) { markups.associateBy { it.id } }
    val order = remember(verses) { verses.withIndex().associate { (i, v) -> v.id to i } }
    val places = remember(verses) { mutableStateMapOf<Int, VersePlace>() }
    val severalChapters = remember(verses) { verses.map { it.chapter }.distinct().size > 1 }

    BackHandler(enabled = state.mode != TapMode.READ) { state.back() }

    if (verses.isEmpty()) {
        Quiet(tr("study_passage_empty"), modifier.padding(horizontal = 24.dp, vertical = 20.dp))
        return
    }
    LazyColumn(
        state = list, horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = top, bottom = 30.dp),
        modifier = modifier.testTag("study_passage").clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawLinks(chapel, list, links, byId, order, places, fontSize.sp.toPx())
                // 위아래 끝에서 글이 벽 속으로 잦아든다.
                val fade = 18.dp.toPx()
                if (list.canScrollBackward) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), size = Size(size.width, fade), blendMode = BlendMode.DstIn)
                if (list.canScrollForward) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - fade, size.height), Offset(0f, size.height - fade), Size(size.width, fade), blendMode = BlendMode.DstIn)
            }
    ) {
        itemsIndexed(verses, key = { _, v -> v.id }) { index, verse ->
            val firstOfChapter = severalChapters && (index == 0 || verses[index - 1].chapter != verse.chapter)
            VerseBlock(
                verse, byVerse[verse.id].orEmpty(), state, fontSize, firstOfChapter,
                newParagraph = index > 0 && !firstOfChapter && verse.paragraphStart,
                onPlaced = { origin, layout -> places[verse.id] = VersePlace(index, origin, layout) },
                onWord = { state.tap(it, onMark, onConnect) }
            )
        }
    }
}

/** 한 절. 번호는 왼쪽 여백에 매달고, 낱말을 누르면 [onWord] 로 알린다. */
@Composable
private fun VerseBlock(
    verse: BibleVerse, markups: List<StudyMarkup>, state: PassageState, fontSize: Int, chapterHead: Boolean, newParagraph: Boolean,
    onPlaced: (Offset, TextLayoutResult) -> Unit, onWord: (Word) -> Unit
) {
    val chapel = LocalChapel.current
    val accent = MaterialTheme.colorScheme.primary
    val english = isEnglishUi()
    val words = remember(verse.text) { tokenize(verse.text) }
    val current by rememberUpdatedState(markups)
    val tapped by rememberUpdatedState(onWord)
    val place by rememberUpdatedState(onPlaced)
    var layout by remember(verse.id) { mutableStateOf<TextLayoutResult?>(null) }
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val picking = state.mode != TapMode.READ
    val pending = state.pending?.takeIf { it.verse.id == verse.id }

    // 새로 켠 빛은 서서히 밝아진다.
    val lights = markups.map { m ->
        key(m.id) {
            val on = remember { Animatable(0f) }
            LaunchedEffect(Unit) { on.animateTo(1f, tween(420)) }
            Triple(m, markLight(m.markType), on)
        }
    }
    val breath = if (pending == null) null else rememberInfiniteTransition(label = "pending")
        .animateFloat(.45f, 1f, infiniteRepeatable(tween(780), RepeatMode.Reverse), label = "breath")

    Column(Modifier.widthIn(max = PanelWidth).fillMaxWidth().onPlaced { root[0] = it }) {
        if (chapterHead) ChapterHead(verse)
        else if (newParagraph) Spacer(Modifier.height((fontSize * .75f).dp))
        Row(Modifier.padding(start = 24.dp, end = 24.dp)) {
            // 첫 줄 높이에 번호를 맞춘다.
            Text(
                verse.verse.toString(), Modifier.width(30.dp).padding(top = (fontSize * .52f).dp),
                style = plain(12, accent, bold = true).copy(lineHeight = 16.sp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    quoted(verse.text), style = scriptureStyle(fontSize, false, chapel.ink),
                    onTextLayout = { layout = it },
                    modifier = Modifier
                        .onPlaced { at -> root[0]?.takeIf { it.isAttached }?.let { r -> layout?.let { l -> place(r.localPositionOf(at, Offset.Zero), l) } } }
                        .drawBehind {
                            val l = layout ?: return@drawBehind
                            val px = fontSize.sp.toPx()
                            for ((m, light, on) in lights) lightAreas(l, m.startOffset, m.endOffset, px).forEach { drawLight(chapel, light, it, on.value) }
                            if (picking) for (w in words) lightAreas(l, w.start, w.end, px).forEach { area ->
                                // 누를 수 있는 낱말의 끝을 옅게 긋는다.
                                drawLine(chapel.ink.copy(alpha = .22f), Offset(area.left + px * .14f, area.bottom), Offset(area.right - px * .14f, area.bottom), 1.dp.toPx())
                            }
                            if (pending != null && breath != null) lightAreas(l, pending.start, pending.end, px).forEach { area ->
                                drawRect(accent.copy(alpha = .30f * breath.value), area.topLeft, area.size)
                                drawRect(accent.copy(alpha = breath.value), area.topLeft, area.size, style = Stroke(1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                            }
                        }
                        .then(
                            if (!picking) Modifier else Modifier.pointerInput(verse.id) {
                                detectTapGestures { at ->
                                    val l = layout ?: return@detectTapGestures
                                    val word = wordAt(words, l.getOffsetForPosition(at).coerceIn(0, verse.text.length)) ?: return@detectTapGestures
                                    val known = current.firstOrNull { it.startOffset < word.end && it.endOffset > word.start }
                                    tapped(Word(verse, word.start, word.end, word.text, known?.id))
                                }
                            }
                        )
                )
                // 표시는 우리말 본문의 글자에 붙는다. 영어 화면이거나 우리말이 빈 절이면 영어 본문을 함께 둔다.
                if (verse.textEn.isNotBlank() && verse.textEn != verse.text && (english || missingKorean(verse))) Text(
                    typeset(verse.textEn), Modifier.padding(bottom = (fontSize * .4f).dp), style = scriptureStyle((fontSize - 3).coerceAtLeast(12), true, chapel.soft)
                )
            }
        }
    }
}

@Composable
private fun ChapterHead(verse: BibleVerse) {
    val chapel = LocalChapel.current
    val label = trf("chapter_of", if (isEnglishUi()) verse.bookEn else verse.book, verse.chapter)
    Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            verse.chapter.toString(), Modifier.semantics { heading(); contentDescription = label },
            style = TextStyle(fontFamily = TitleLight, fontWeight = FontWeight.ExtraLight, fontSize = 46.sp, lineHeight = 50.sp, letterSpacing = (-1.5).sp, color = chapel.ink)
        )
        Groove(Modifier.weight(1f).padding(start = 18.dp))
    }
}

/** [offset] 이 든 낱말. 사이를 눌렀으면 바로 앞 낱말로 본다. */
internal fun wordAt(words: List<Token>, offset: Int): Token? =
    words.firstOrNull { offset in it.start until it.end } ?: words.lastOrNull { it.start <= offset } ?: words.firstOrNull()

// ---- 이음줄 -----------------------------------------------------------------

/** 이은 말의 한쪽 끝. 화면 밖에 있으면 [areas] 가 비고 [edge] 가 나간 쪽이다. */
private class LinkEnd(val areas: List<Rect>, val edge: Int, val light: Color)

/**
 * 이은 두 말 사이의 납선.
 *
 * 같은 줄이면 글자 아래로 얕게 돌고, 바로 아랫줄이면 줄 사이로 넘어간다.
 * 더 멀거나 절이 다르면 왼쪽 여백에 꺾쇠로 세워 본문을 가로지르지 않는다.
 */
private fun DrawScope.drawLinks(
    chapel: Chapel, list: LazyListState, links: List<StudyMarkupLink>, byId: Map<String, StudyMarkup>,
    order: Map<Int, Int>, places: Map<Int, VersePlace>, fontPx: Float
) {
    if (links.isEmpty()) return
    val info = list.layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return
    fun end(m: StudyMarkup): LinkEnd? {
        val light = MarkupTheme.colorFor(m.markType, chapel.dark)
        val index = order[m.verseId] ?: return null
        val item = visible.firstOrNull { it.index == index }
        val place = places[m.verseId]
        if (item == null || place == null || place.index != index) return LinkEnd(emptyList(), if (index < visible.first().index) -1 else 1, light)
        // 글줄은 가운데에 모여 있으므로 항목의 왼쪽 여백도 더한다.
        val at = place.origin + Offset((size.width - minOf(size.width, PanelWidth.toPx())) / 2, (item.offset - info.viewportStartOffset).toFloat())
        val areas = lightAreas(place.layout, m.startOffset, m.endOffset, fontPx).map { it.translate(at) }
        return if (areas.isEmpty()) null else LinkEnd(areas, 0, light)
    }

    var lane = 0
    for (link in links) {
        val from = byId[link.fromMarkupId]?.let(::end) ?: continue
        val to = byId[link.toMarkupId]?.let(::end) ?: continue
        if (from.areas.isEmpty() && to.areas.isEmpty() && from.edge == to.edge) { lane++; continue }
        val a = from.areas.lastOrNull()
        val b = to.areas.firstOrNull()
        val step = fontPx * 1.86f
        if (a != null && b != null && abs(a.bottom - b.bottom) < fontPx * .3f) under(chapel, a, b, from.light, to.light, fontPx)
        else if (a != null && b != null && abs(a.bottom - b.bottom) < step * 1.35f) between(chapel, a, b, from.light, to.light)
        else bracket(chapel, from, to, lane++, fontPx)
    }
}

/** 같은 줄의 두 말: 아랫날에서 내려갔다 올라오는 얕은 줄. */
private fun DrawScope.under(chapel: Chapel, a: Rect, b: Rect, la: Color, lb: Color, fontPx: Float) {
    val (l, r) = if (a.left <= b.left) a to b else b to a
    val (cl, cr) = if (a.left <= b.left) la to lb else lb to la
    // 붙어 있는 말은 끝과 끝이 너무 가까워 가운데에서 잇는다.
    val near = r.left - l.right < fontPx * .8f
    val p = Offset(if (near) l.center.x else l.right - fontPx * .16f, l.bottom)
    val q = Offset(if (near) r.center.x else r.left + fontPx * .16f, r.bottom)
    val y = maxOf(p.y, q.y) + fontPx * .46f
    lead(chapel, Path().apply { moveTo(p.x, p.y); cubicTo(p.x + (q.x - p.x) * .22f, y, p.x + (q.x - p.x) * .78f, y, q.x, q.y) }, p, q, cl, cr)
}

/** 위아래로 이웃한 줄: 윗말의 아랫날에서 아랫말의 윗날로. */
private fun DrawScope.between(chapel: Chapel, a: Rect, b: Rect, la: Color, lb: Color) {
    val (u, d) = if (a.top <= b.top) a to b else b to a
    val (cu, cd) = if (a.top <= b.top) la to lb else lb to la
    val p = Offset(d.center.x.coerceIn(u.left + 4f, maxOf(u.left + 4f, u.right - 4f)), u.bottom)
    val q = Offset(u.center.x.coerceIn(d.left + 4f, maxOf(d.left + 4f, d.right - 4f)), d.top)
    val mid = (p.y + q.y) / 2
    lead(chapel, Path().apply { moveTo(p.x, p.y); cubicTo(p.x, mid, q.x, mid, q.x, q.y) }, p, q, cu, cd)
}

/** 멀리 떨어진 말: 왼쪽 여백에 세운 꺾쇠. 여러 줄이면 [lane] 만큼 비켜 선다. */
private fun DrawScope.bracket(chapel: Chapel, from: LinkEnd, to: LinkEnd, lane: Int, fontPx: Float) {
    fun y(end: LinkEnd) = end.areas.firstOrNull()?.let { it.bottom - fontPx * .55f } ?: if (end.edge < 0) -8.dp.toPx() else size.height + 8.dp.toPx()
    val left = (size.width - minOf(size.width, PanelWidth.toPx())) / 2
    val x1 = left + 21.dp.toPx()
    val x0 = left + (15 - (lane % 4) * 3.6f).dp.toPx()
    val r = 7.dp.toPx()
    val flip = y(from) > y(to)
    val (up, down) = if (flip) to to from else from to to
    val yu = y(up)
    val yd = y(down)
    val path = Path().apply {
        moveTo(x1, yu); lineTo(x0 + r, yu); quadraticTo(x0, yu, x0, yu + r)
        lineTo(x0, yd - r); quadraticTo(x0, yd, x0 + r, yd); lineTo(x1, yd)
    }
    lead(chapel, path, Offset(x1, yu), Offset(x1, yd), up.light, down.light)
}

/** 빛깔이 한쪽에서 다른 쪽으로 옮아가는 납선과 양 끝의 땜. */
private fun DrawScope.lead(chapel: Chapel, path: Path, p: Offset, q: Offset, cp: Color, cq: Color) {
    val a = chapel.legible(cp, 3f)
    val b = chapel.legible(cq, 3f)
    val level = abs(p.y - q.y) < 1f
    drawPath(path, chapel.stone.copy(alpha = .85f), style = Stroke(4.4.dp.toPx(), cap = StrokeCap.Round))
    drawPath(path, if (level) Brush.horizontalGradient(listOf(a, b), p.x, q.x) else Brush.verticalGradient(listOf(a, b), minOf(p.y, q.y), maxOf(p.y, q.y)), style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round))
    for ((at, c) in listOf(p to a, q to b)) {
        drawCircle(chapel.stone, 3.8.dp.toPx(), at)
        drawCircle(c, 2.7.dp.toPx(), at)
    }
}

// ---- 선반 -------------------------------------------------------------------

/** 본문 높이를 접고 펴는 일. 넓은 화면에는 없다. */
internal class PassageFold(val folded: Boolean, val onToggle: () -> Unit, val onDrag: (Float) -> Unit, val onDragEnd: () -> Unit)

/** 본문 아래로 튀어나온 돌 선반. 누르는 방식을 고르고, 끌면 본문 높이가 바뀐다. */
@Composable
internal fun PassageShelf(state: PassageState, markups: List<StudyMarkup>, range: String, fold: PassageFold?, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val accent = MaterialTheme.colorScheme.primary
    val drag = rememberDraggableState { fold?.onDrag?.invoke(it) }
    Column(
        modifier.fillMaxWidth()
            .then(if (fold == null) Modifier else Modifier.draggable(drag, Orientation.Vertical, onDragStopped = { fold.onDragEnd() }))
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (chapel.dark) .085f else .55f), Color.Transparent), 0f, 12.dp.toPx()))
                drawRect(Color.Black.copy(alpha = if (chapel.dark) .55f else .18f), size = Size(size.width, 1.2.dp.toPx()))
                // 선반 밑의 그늘
                drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (chapel.dark) .42f else .12f), Color.Transparent), size.height, size.height + 9.dp.toPx()), Offset(0f, size.height), Size(size.width, 9.dp.toPx()))
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (fold?.folded != true) PassageHint(state, markups)
        Row(Modifier.widthIn(max = PanelWidth).fillMaxWidth().padding(start = 24.dp, end = if (fold == null) 24.dp else 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (fold?.folded == true) Text(range, Modifier.padding(top = 10.dp), style = serif(16, chapel.ink, bold = true), maxLines = 1)
                else Choice(
                    listOf("read" to tr("study_tap_mode_read"), "mark" to tr("study_tap_mode_mark"), "link" to tr("study_tap_mode_link")),
                    state.mode.name.lowercase(), accent, "study_tap_mode"
                ) { key -> state.choose(TapMode.valueOf(key.uppercase())) }
            }
            if (fold != null) IconButton(fold.onToggle, Modifier.padding(start = 4.dp, top = if (fold.folded) 10.dp else 0.dp).testTag("study_passage_fold")) {
                Icon(if (fold.folded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess, tr(if (fold.folded) "study_passage_unfold" else "study_passage_fold"), tint = chapel.soft)
            }
        }
    }
}

/** 읽을 때는 쓰인 빛깔의 뜻을, 표시하거나 이을 때는 할 일을 한 줄로 보인다. */
@Composable
private fun PassageHint(state: PassageState, markups: List<StudyMarkup>) {
    val chapel = LocalChapel.current
    val used = remember(markups) { markups.map { it.markType }.distinct().sortedBy { t -> MarkType.ALL.indexOf(t).let { if (it < 0) Int.MAX_VALUE else it } } }
    val pending = state.pending
    val text = when (state.mode) {
        TapMode.READ -> tr("study_tap_hint_read")
        TapMode.MARK -> tr("study_tap_hint_mark")
        TapMode.LINK -> if (pending != null) trf("study_tap_pending_from", pending.text) else tr("study_tap_hint_link")
    }
    val legend = state.mode == TapMode.READ && used.isNotEmpty()
    AnimatedContent(
        legend to text, Modifier.widthIn(max = PanelWidth).fillMaxWidth(),
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "hint"
    ) { (showLegend, line) ->
        if (showLegend) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp).heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            used.forEach { type ->
                val light = markLight(type)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(11.dp, 13.dp)) { drawShard(light, type.hashCode(), chapel.lead) }
                    Text(tr("mark_type_$type"), Modifier.padding(start = 7.dp), style = plain(13, chapel.soft))
                }
            }
        } else Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp).heightIn(min = 22.dp), contentAlignment = Alignment.CenterStart) {
            Text(line, style = plain(13, chapel.soft))
        }
    }
}
