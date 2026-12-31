package com.veritasbible.app.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.animateScrollBy
import com.veritasbible.app.NavHeight
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import com.veritasbible.app.util.LanguageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

enum class TranslationMode {
    KOREAN,
    ENGLISH,
    COMBINED;

    companion object {
        /** 저장된 이름을 enum 으로. 모르는 값이면 대역. */
        fun fromName(name: String): TranslationMode = entries.firstOrNull { it.name == name } ?: COMBINED
    }
}

/**
 * 리더에서 사용자가 절을 탭으로 선택해 만든 연구 시작 범위.
 *
 * 한 절만 골랐으면 start == end. 같은 챕터 안에서 두 절을 찍으면
 * 두 절 사이 전체가 범위로 잡힌다. StudyCreateDialog 가 이 값을
 * 기본 anchor 로 받아 띄운다.
 */
data class ReaderStudyRange(
    val book: String,
    val bookEn: String,
    val bookId: Int,
    val startChapter: Int,
    val startVerse: Int,
    val endChapter: Int,
    val endVerse: Int
) {
    companion object {
        /** 새 연구 창을 띄운 채 화면을 돌려도 고른 범위가 남는다. */
        val Saver = listSaver<ReaderStudyRange?, Any>(
            save = { r -> if (r == null) emptyList() else listOf(r.book, r.bookEn, r.bookId, r.startChapter, r.startVerse, r.endChapter, r.endVerse) },
            restore = { l -> if (l.isEmpty()) null else ReaderStudyRange(l[0] as String, l[1] as String, l[2] as Int, l[3] as Int, l[4] as Int, l[5] as Int, l[6] as Int) }
        )
    }
}

/** 창에서 빛이 번질 때의 움직임. 처음에 천천히 밝아지다가 길게 가라앉는다. */
private val DawnEasing = CubicBezierEasing(0.3f, 0f, 0.12f, 1f)

private enum class Picker { NONE, BOOKS, CHAPTERS }

@Composable
fun BibleReaderScreen(
    viewModel: BibleViewModel,
    modifier: Modifier = Modifier,
    onNavigateToNotes: () -> Unit = {},
    onStartStudy: (ReaderStudyRange?) -> Unit = {},
    onChromeVisible: (Boolean) -> Unit = {}
) {
    val themeName by viewModel.readerTheme.collectAsState()
    val bookId by viewModel.currentBookId.collectAsState()
    val windows = rememberWindows()
    val chapel = chapelFor(themeName)
    val window = windows[bookId]
    ChapelTheme(chapel, window?.accent ?: chapel.soft) {
        StoneRoom(modifier.fillMaxSize()) {
            if (window == null) EmptyReader(viewModel) else ReaderRoom(viewModel, window, onStartStudy, onChromeVisible)
        }
    }
}

@Composable
private fun ReaderRoom(
    viewModel: BibleViewModel,
    window: BookWindow,
    onStartStudy: (ReaderStudyRange?) -> Unit,
    onChromeVisible: (Boolean) -> Unit
) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val density = LocalDensity.current
    val book by viewModel.currentBook.collectAsState()
    val chapter by viewModel.currentChapter.collectAsState()
    val verses by viewModel.currentVerses.collectAsState()
    val catalog by viewModel.bookCatalog.collectAsState()
    val fontSize by viewModel.readerFontSize.collectAsState()
    val modeName by viewModel.translationMode.collectAsState()
    val mode = TranslationMode.fromName(modeName)
    val verseByVerse by viewModel.verseByVerse.collectAsState()
    val readChapters by viewModel.readChapters.collectAsState()
    val pending by viewModel.pendingScrollVerse.collectAsState()
    val accent = chapel.legible(window.accent, 5f)

    val here = verses.firstOrNull()?.let { it.book == book && it.chapter == chapter } == true
    val passages = remember(verses, verseByVerse, mode, here) {
        if (here) passagesOf(verses, verseByVerse || mode == TranslationMode.COMBINED) else emptyList()
    }

    var picker by rememberSaveable { mutableStateOf(Picker.NONE) }
    var showType by rememberSaveable { mutableStateOf(false) }
    // 고른 절은 번호로 기억한다. 화면을 돌려도 고르던 것과 쓰던 메모가 남는다.
    var anchorVerse by rememberSaveable(book, chapter) { mutableIntStateOf(0) }
    var targetVerse by rememberSaveable(book, chapter) { mutableIntStateOf(0) }
    val anchor = if (here) verses.firstOrNull { it.verse == anchorVerse } else null
    val target = if (here) verses.firstOrNull { it.verse == targetVerse } else null
    var arrived by remember(book, chapter) { mutableIntStateOf(0) }
    val picked = remember(anchor, target, verses) {
        val a = anchor ?: return@remember emptyList()
        val b = target ?: a
        val range = minOf(a.verse, b.verse)..maxOf(a.verse, b.verse)
        verses.filter { it.verse in range }
    }
    val pickedIds = remember(picked, arrived) { picked.mapTo(HashSet()) { it.id }.also { if (arrived != 0) it += arrived } }
    fun clearPick() { anchorVerse = 0; targetVerse = 0 }
    BackHandler(enabled = anchor != null) { clearPick() }

    val list = rememberLazyListState()
    val layouts = remember(passages) { mutableStateMapOf<Int, Pair<SetText, TextLayoutResult>>() }
    ReadingClock(viewModel)

    // 다른 장을 열면 맨 위에서 시작한다. 화면을 돌린 것뿐이면 읽던 자리를 지킨다.
    var opened by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(book, chapter) {
        val place = "$book:$chapter"
        if (opened != place && viewModel.pendingScrollVerse.value == null) list.scrollToItem(0)
        opened = place
    }
    // 앱이 정리됐다가 돌아오면 본문이 뜬 뒤에 목록을 놓아야 기억한 자리가 살아난다.
    val resuming = remember { list.firstVisibleItemIndex > 0 }
    var laidOut by remember { mutableStateOf(false) }
    if (passages.isNotEmpty()) laidOut = true

    // 검색 결과·메모에서 넘어온 절까지 내려가 잠깐 표시한다. 그 장의 본문이 뜬 뒤에 한 번만.
    LaunchedEffect(pending, passages) {
        val to = pending ?: return@LaunchedEffect
        val index = passageItemIndex(passages, to) ?: return@LaunchedEffect
        try {
            list.scrollToItem(index)
            val passage = passages.getOrNull(index - 1)
            val verse = passage?.verses?.firstOrNull { it.verse == to.verse }
            if (passage != null && verse != null) {
                arrived = verse.id
                val laid = withTimeoutOrNull(800) { snapshotFlow { layouts[passage.key] }.filterNotNull().first() }
                val top = laid?.let { (set, l) -> set.ranges.first { it.first.id == verse.id }.second.let { r -> l.getLineTop(l.getLineForOffset(r.start)) } } ?: 0f
                list.scrollBy(top - with(density) { 132.dp.toPx() })
            }
        } catch (_: CancellationException) {
            // 본문이 바뀌어 끊긴 것이면 여기서 나가고 다음 차례가 마저 간다.
            // 손으로 끌어 끊긴 것이면 거기서 멈춘다. 갈 곳을 남겨 두면 나중에 갑자기 이 절로 튄다.
            currentCoroutineContext().ensureActive()
        }
        viewModel.consumePendingScroll()
    }
    LaunchedEffect(arrived) { if (arrived != 0) { delay(2600); arrived = 0 } }

    // 고른 절이 팔레트에 가리면 그 위로 끌어 올린다.
    var paletteHeight by remember { mutableIntStateOf(0) }
    LaunchedEffect(targetVerse, paletteHeight) {
        val v = target ?: return@LaunchedEffect
        val at = passages.indexOfFirst { v.verse in it }
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == at + 1 }
        if (paletteHeight == 0 || at < 0 || item == null) return@LaunchedEffect
        val lines = layouts[passages[at].key]?.let { (set, l) ->
            val r = set.ranges.first { it.first.id == v.id }.second
            l.getLineTop(l.getLineForOffset(r.start)) to l.getLineBottom(l.getLineForOffset((r.end - 1).coerceAtLeast(r.start)))
        } ?: (0f to item.size.toFloat())
        val y = item.offset - info.viewportStartOffset
        val roof = with(density) { 96.dp.toPx() }
        val floor = info.viewportSize.height - paletteHeight
        val over = y + lines.second - floor
        if (over > 0) list.animateScrollBy(minOf(over, y + lines.first - roof), tween(280))
    }

    // 아래로 읽어 내려가면 아래 막대를 숨기고, 되돌아오면 다시 보인다. 절을 고르거나 창을 고르는 동안은 숨긴다.
    val busy by rememberUpdatedState(anchor != null || picker != Picker.NONE)
    var chrome by remember { mutableStateOf(true) }
    LaunchedEffect(busy, chrome) { onChromeVisible(chrome && !busy) }
    LaunchedEffect(list) {
        var lastIndex = 0
        var lastOffset = 0
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (i, o) ->
            viewModel.noteReaderTouched()
            val down = i > lastIndex || (i == lastIndex && o > lastOffset + 6)
            val up = i < lastIndex || (i == lastIndex && o < lastOffset - 6)
            if (!busy) { if (i == 0 && o < 40) chrome = true else if (down) chrome = false else if (up) chrome = true }
            lastIndex = i; lastOffset = o
        }
    }
    // 다른 장을 열면 맨 위에서 시작하니 막대도 다시 보인다.
    LaunchedEffect(book, chapter) { chrome = true }

    // 창: 책을 바꾸면 유리에 빛이 새로 들고, 장을 바꾸면 그 장의 유리로 옮겨 간다.
    val glass by rememberGlass(window.bookId)
    val pane = window.panes[(chapter - 1).coerceIn(0, window.panes.lastIndex)]
    val mask = remember(glass, chapter) { glass?.mask { if (it == chapter) 1f else .66f } }
    val dawn = remember(window.bookId) { Animatable(0f) }
    val travel = remember(window.bookId) { Animatable(0f) }
    var from by remember(window.bookId) { mutableStateOf<Pane?>(null) }
    var to by remember(window.bookId) { mutableStateOf(pane) }
    LaunchedEffect(window.bookId, glass != null) {
        if (glass != null) dawn.animateTo(1f, tween(1500, easing = DawnEasing))
    }
    LaunchedEffect(window.bookId, chapter, glass != null) {
        if (glass == null) return@LaunchedEffect
        if (to != pane) { from = to; to = pane; travel.snapTo(0f); travel.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
        else { from = null; travel.snapTo(0f); travel.animateTo(1f, tween(2100, delayMillis = 350, easing = FastOutSlowInEasing)) }
    }
    val camera: (Float) -> Rect = { aspect -> lerpRect(from?.let { paneCamera(it, aspect) } ?: wholeCamera(aspect), paneCamera(to, aspect), travel.value) }

    fun tap(v: BibleVerse) {
        val a = anchor
        when {
            a == null -> { anchorVerse = v.verse; targetVerse = v.verse }
            a.id == v.id && target?.id == v.id -> clearPick()
            else -> targetVerse = v.verse
        }
    }

    val scroll = rememberScrollMeter(list)
    val name = if (english) window.bookId.let { id -> catalog.firstOrNull { it.bookId == id }?.en ?: book } else book
    val place = if (english) "$name $chapter" else "$name ${chapter}장"

    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); viewModel.noteReaderTouched() } }
        }
    ) {
        val wide = maxWidth >= 700.dp
        val insets = WindowInsets.room.asPaddingValues()
        val top = insets.calculateTopPadding()
        val bottom = insets.calculateBottomPadding()
        val slant = rememberSunSlant()
        val under = bottom + if (picked.isEmpty()) 130.dp else maxOf(130.dp, with(density) { paletteHeight.toDp() } + 16.dp)

        if (wide) {
            // 넓은 화면: 창은 왼쪽 벽에 서 있고, 빛이 오른쪽 본문 위로 지나간다.
            // 눕힌 휴대폰처럼 낮은 화면에서는 창만 두고 책 이름은 위 막대에 적는다.
            val low = maxHeight < 520.dp
            val paneWidth = if (low) (maxWidth * 0.32f).coerceAtLeast(230.dp) else (maxWidth * 0.40f).coerceIn(290.dp, 480.dp)
            val textWidth = maxWidth - paneWidth
            val winTop = top + if (low) 14.dp else 26.dp
            val tallest = maxHeight - winTop - bottom - if (low) 26.dp else 184.dp + NavHeight
            val winWidth = minOf(paneWidth - 44.dp, tallest * 0.86f)
            val winHeight = minOf(tallest, winWidth * 2.1f)
            val light = rememberLight(glass, to, winHeight / winWidth)
            Canvas(Modifier.fillMaxSize()) {
                if (light != null) {
                    val at = Offset(38.dp.toPx(), (winTop + winHeight).toPx())
                    drawSpill(chapel, light, at, winWidth.toPx() * .94f, 330.dp.toPx(), .9f, .9f * dawn.value)
                    // 옆 벽으로 비껴든 빛. 본문 자리라 옅게 둔다.
                    drawCast(chapel, light, Rect(paneWidth.toPx() * .96f, 0f, size.width, size.height * .82f), (if (chapel.dark) .52f else .24f) * dawn.value)
                }
            }
            val standing = @Composable {
                ChapelWindow(
                    glass, window, mask, camera, inset = 13f, k = .84f, reveal = { dawn.value }, origin = pane.center,
                    modifier = Modifier.offset(30.dp, winTop).size(winWidth, winHeight)
                        .clickable(role = Role.Button) { picker = Picker.CHAPTERS }
                        .semantics { contentDescription = name }
                )
            }
            if (!low) standing()
            if (!low) ChapterTitle(
                window, name, chapter, accent, readChapters[window.bookId].orEmpty().contains(chapter),
                onBook = { picker = Picker.BOOKS }, onChapter = { picker = Picker.CHAPTERS },
                modifier = Modifier.offset(30.dp, winTop + winHeight + 14.dp).width(winWidth)
            )
            // 올라간 본문은 상태 막대와 단추에 닿기 전에 벽 속으로 스러진다.
            val fade = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = (top + 46.dp).toPx(), endY = (top + 72.dp).toPx()),
                    blendMode = BlendMode.DstIn
                )
            }
            Box(Modifier.padding(start = paneWidth).fillMaxSize().then(if (low) Modifier else fade)) {
                if (laidOut || !resuming) Scripture(
                    passages, list, layouts, mode, fontSize, accent, pickedIds, ::tap,
                    diglot = textWidth >= 560.dp,
                    padding = PaddingValues(start = 26.dp, end = 44.dp, top = top + 74.dp, bottom = under),
                    measure = if (mode == TranslationMode.COMBINED) 980.dp else 640.dp,
                    head = { Spacer(Modifier.height(1.dp)) },
                    foot = { ChapterEnd(viewModel, window, chapter, readChapters[window.bookId].orEmpty(), accent) }
                )
            }
            if (low) {
                // 막대가 벽 전체를 지나고 창은 그 앞에 선다.
                ReaderBar(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth(), place, 1f, chapel, topInset = top, startInset = paneWidth,
                    onBook = { picker = Picker.BOOKS }, onType = { showType = true }
                )
                standing()
            } else ReaderBar(Modifier.align(Alignment.TopEnd).padding(top = top + 10.dp, end = 26.dp), "", 0f, chapel, onBook = { picker = Picker.BOOKS }, onType = { showType = true })
        } else {
            val winWidth = minOf(maxWidth - 32.dp, 560.dp)
            val winHeight = minOf(maxHeight * 0.55f, winWidth * 1.42f)
            val winTop = top + 6.dp
            val left = (maxWidth - winWidth) / 2
            val headHeight = winTop + winHeight + 146.dp
            val light = rememberLight(glass, to, winHeight / winWidth)
            Canvas(Modifier.fillMaxSize()) {
                if (light == null) return@Canvas
                val y = (winTop + winHeight).toPx() - scroll.value
                val length = 620.dp.toPx()
                if (y + length > 0f) drawSpill(chapel, light, Offset((left + 14.dp).toPx(), y), (winWidth - 28.dp).toPx(), length, slant * .8f, (if (chapel.dark) .96f else .74f) * dawn.value)
            }
            if (laidOut || !resuming) Scripture(
                passages, list, layouts, mode, fontSize, accent, pickedIds, ::tap, diglot = false,
                padding = PaddingValues(bottom = under), side = 24.dp, measure = 640.dp,
                head = {
                    Box(Modifier.fillMaxWidth().height(headHeight)) {
                        ChapelWindow(
                            glass, window, mask, camera, inset = 11f, k = .80f, reveal = { dawn.value }, origin = pane.center,
                            modifier = Modifier.offset(left, winTop).size(winWidth, winHeight)
                                .clickable(role = Role.Button) { picker = Picker.CHAPTERS }
                                .semantics { contentDescription = name }
                        )
                        ChapterTitle(
                            window, name, chapter, accent, readChapters[window.bookId].orEmpty().contains(chapter),
                            onBook = { picker = Picker.BOOKS }, onChapter = { picker = Picker.CHAPTERS },
                            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp).fillMaxWidth()
                        )
                    }
                },
                foot = { ChapterEnd(viewModel, window, chapter, readChapters[window.bookId].orEmpty(), accent) }
            )
            val barAt = with(density) { (headHeight - 90.dp).toPx() }
            val veil by remember { derivedStateOf { (scroll.value / 160f).coerceIn(0f, 1f) } }
            val solid by remember(barAt) { derivedStateOf { ((scroll.value - barAt) / 120f).coerceIn(0f, 1f) } }
            ReaderBar(
                Modifier.align(Alignment.TopCenter).fillMaxWidth(), place, solid, chapel, veil = veil,
                topInset = top, onBook = { picker = Picker.BOOKS }, onType = { showType = true }
            )
        }

        AnimatedVisibility(
            visible = picked.isNotEmpty(), modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(200)), exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160))
        ) {
            val shown = remember { mutableStateOf(picked) }
            if (picked.isNotEmpty()) shown.value = picked
            VersePalette(viewModel, shown.value, accent, onClear = ::clearPick, onStartStudy = onStartStudy, modifier = Modifier.onSizeChanged { paletteHeight = it.height })
        }
    }

    if (showType) TypeSheet(viewModel, accent) { showType = false }

    AnimatedVisibility(picker != Picker.NONE, enter = fadeIn(tween(240)), exit = fadeOut(tween(220))) {
        val kind = remember { picker }
        WindowGallery(
            catalog, readChapters, window.bookId, chapter, startAtBook = kind == Picker.CHAPTERS,
            onOpen = { entry, c -> picker = Picker.NONE; viewModel.goTo(entry.ko, c) },
            onClose = { picker = Picker.NONE }
        )
    }
}

/** 창에서 벽으로 비껴든 빛. 본문 뒤라 글이 묻히지 않게 옅다. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCast(chapel: Chapel, light: androidx.compose.ui.graphics.ImageBitmap, area: Rect, strength: Float) {
    drawSpill(chapel, light, Offset(area.left, area.top), area.width, area.height, .28f, strength, aloft = true)
}

@Composable
private fun rememberLight(glass: GlassPicture?, pane: Pane, aspect: Float): androidx.compose.ui.graphics.ImageBitmap? {
    val dark = LocalChapel.current.dark
    return remember(glass, pane, aspect, dark) { glass?.let { blurredLight(it, paneCamera(pane, aspect), dark) } }
}

/** 목록이 맨 위에서 얼마나 내려왔는지(px). 지나간 항목의 높이를 기억해 더한다. */
@Composable
private fun rememberScrollMeter(list: LazyListState): State<Float> {
    val heights = remember(list) { HashMap<Int, Int>() }
    return remember(list) {
        derivedStateOf {
            for (i in list.layoutInfo.visibleItemsInfo) heights[i.index] = i.size
            var y = list.firstVisibleItemScrollOffset.toFloat()
            for (i in 0 until list.firstVisibleItemIndex) y += heights[i] ?: 400
            y
        }
    }
}

/** 화면이 보이는 동안의 시간을 세고, 떠날 때 읽기 기록을 남긴다. */
@Composable
private fun ReadingClock(viewModel: BibleViewModel) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.noteReaderTouched()
            while (true) {
                delay(1000)
                viewModel.incrementSessionTime()
            }
        }
    }
    // 앱이 뒤로 가거나 리더를 떠날 때 지금 장의 읽기 기록을 남긴다.
    // 장을 바꿀 때의 기록은 ViewModel 이 위치를 바꾸기 직전에 남긴다.
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) viewModel.commitReadingSession() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            viewModel.commitReadingSession()
        }
    }
}

@Composable
private fun Scripture(
    passages: List<Passage>,
    list: LazyListState,
    layouts: MutableMap<Int, Pair<SetText, TextLayoutResult>>,
    mode: TranslationMode,
    fontSize: Int,
    accent: Color,
    picked: Set<Int>,
    onVerse: (BibleVerse) -> Unit,
    diglot: Boolean,
    padding: PaddingValues,
    measure: Dp,
    side: Dp = 0.dp,
    head: @Composable () -> Unit,
    foot: @Composable () -> Unit
) {
    val label = tr("reader_select_verse")
    val selectLabel: (Int) -> String = { LanguageManager.fill(label, it) }
    LazyColumn(state = list, contentPadding = padding, modifier = Modifier.fillMaxSize().testTag("scripture_list"), horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "head") { head() }
        items(passages, key = { it.key }) { passage ->
            val body = Modifier.padding(horizontal = side).widthIn(max = measure).fillMaxWidth()
            if (mode == TranslationMode.COMBINED) {
                val verse = passage.verses.first()
                Box(body.padding(top = if (verse.paragraphStart && verse.verse > 1) (fontSize * .9f).dp else 0.dp, bottom = (fontSize * .62f).dp)) {
                    if (diglot) {
                        val one = passage
                        Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                            ScripturePassage(one, false, fontSize, accent, picked, selectLabel, onVerse, Modifier.weight(1f), onLayout = { s, l -> layouts[passage.key] = s to l })
                            ScripturePassage(one, true, fontSize - 2, accent, picked, selectLabel, onVerse, Modifier.weight(1f), color = englishInk(verse))
                        }
                    } else ParallelVerse(verse, false, fontSize, accent, picked, selectLabel, onVerse, onLayout = { s, l -> layouts[passage.key] = s to l })
                }
            } else {
                ScripturePassage(
                    passage, mode == TranslationMode.ENGLISH, fontSize, accent, picked, selectLabel, onVerse,
                    body.padding(bottom = (fontSize * if (passage.goesOn) 0f else if (passage.verses.size == 1) .42f else .86f).dp),
                    onLayout = { s, l -> layouts[passage.key] = s to l }
                )
            }
        }
        if (passages.isNotEmpty()) item(key = "foot") { Box(Modifier.padding(horizontal = side).widthIn(max = measure).fillMaxWidth()) { foot() } }
    }
}

/** 책 이름과 장 번호. 떨어진 빛 위에 놓인다. */
@Composable
private fun ChapterTitle(
    window: BookWindow, name: String, chapter: Int, accent: Color, read: Boolean,
    onBook: () -> Unit, onChapter: () -> Unit, modifier: Modifier
) {
    val chapel = LocalChapel.current
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = tr("reader_choose_book"), onClick = onBook).testTag("book_selector_card").padding(end = 8.dp, bottom = 22.dp)) {
            Text(tr(BookGroup.of(window.bookId).key), style = WholeWords.copy(fontFamily = Ui, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = chapel.ink.copy(alpha = .84f)))
            Spacer(Modifier.height(3.dp))
            BoxWithConstraints {
                // 글자를 크게 쓰면 긴 이름이 낱말 가운데서 끊긴다. 가장 긴 낱말이 들어갈 만큼만 글자를 줄인다.
                val style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = if (name.length > 9) 24.sp else 32.sp, lineHeight = 40.sp, letterSpacing = (-.4).sp, color = chapel.ink)
                val measurer = rememberTextMeasurer()
                val widest = remember(name, style, measurer) { name.split(' ').maxOf { measurer.measure(it, style, softWrap = false).size.width } }
                val fit = (constraints.maxWidth / (widest + 1f)).coerceAtMost(1f)
                // 큰 글자 설정에서는 sp 와 실제 크기가 비례하지 않아 픽셀로 줄인다.
                val size = with(LocalDensity.current) { (style.fontSize.toPx() * fit).toSp() }
                Text(name, modifier = Modifier.semantics { heading() }.testTag("chapter_book_name"), style = style.copy(fontSize = size))
            }
        }
        val label = trf(if (read) "gallery_chapter_read_a11y" else "gallery_chapter_a11y", chapter)
        Text(
            chapter.toString(),
            style = TextStyle(fontFamily = TitleLight, fontWeight = FontWeight.ExtraLight, fontSize = 118.sp, lineHeight = 122.sp, letterSpacing = (-5).sp, color = chapel.ink, textAlign = TextAlign.End),
            modifier = Modifier.clickable(role = Role.Button, onClickLabel = tr("reader_choose_chapter"), onClick = onChapter)
                .testTag("chapter_selector_card").semantics { contentDescription = label }
        )
    }
}

/** 그림만 있는 단추. [veil] 만큼 돌빛을 뒤에 깔아, 창 위를 지날 때도 묻히지 않는다. */
@Composable
private fun GlyphButton(glyph: Glyph, label: String, chapel: Chapel, veil: Float, modifier: Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.semantics { contentDescription = label }.drawBehind {
        if (veil > 0f) drawCircle(Brush.radialGradient(0f to chapel.stone.copy(alpha = .82f * veil), .55f to chapel.stone.copy(alpha = .66f * veil), 1f to chapel.stone.copy(alpha = 0f), radius = size.minDimension * .72f), size.minDimension * .72f)
    }) { ChapelGlyph(glyph, chapel.ink) }
}

@Composable
private fun ReaderBar(
    modifier: Modifier, title: String, solid: Float, chapel: Chapel, topInset: Dp = 0.dp, startInset: Dp = 0.dp, veil: Float = 0f,
    onBook: () -> Unit, onType: () -> Unit
) {
    Box(modifier.drawBehind {
        if (solid > 0f) drawRect(Brush.verticalGradient(0f to chapel.stone.copy(alpha = solid), .78f to chapel.stone.copy(alpha = .97f * solid), 1f to chapel.stone.copy(alpha = 0f)))
    }.padding(top = topInset, start = startInset).height(66.dp)) {
        if (topInset > 0.dp || title.isNotEmpty()) {
            GlyphButton(Glyph.WINDOW, tr("reader_choose_book"), chapel, veil * (1f - solid), Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 2.dp).testTag("reader_open_gallery"), onBook)
            Text(
                title, maxLines = 1,
                style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = chapel.ink),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).alpha(solid)
            )
            GlyphButton(Glyph.TYPE, tr("reader_open_type"), chapel, veil * (1f - solid), Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 2.dp).testTag("reader_open_type"), onType)
        } else Row {
            GlyphButton(Glyph.WINDOW, tr("reader_choose_book"), chapel, 0f, Modifier.testTag("reader_open_gallery"), onBook)
            GlyphButton(Glyph.TYPE, tr("reader_open_type"), chapel, 0f, Modifier.testTag("reader_open_type"), onType)
        }
    }
}

/** 장의 끝: 이 장의 유리에 불을 켜고, 다음 장의 창으로 건너간다. */
@Composable
private fun ChapterEnd(viewModel: BibleViewModel, window: BookWindow, chapter: Int, read: Set<Int>, accent: Color) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val windows = rememberWindows()
    val catalog by viewModel.bookCatalog.collectAsState()
    val chapters by viewModel.availableChapters.collectAsState()
    val seconds by viewModel.currentSessionSeconds.collectAsState()
    val lit = chapter in read
    val next = remember(window.bookId, chapter, catalog, chapters) { viewModel.neighbour(1) }
    val previous = remember(window.bookId, chapter, catalog, chapters) { viewModel.neighbour(-1) }
    val glass by rememberGlass(window.bookId, thumb = true)
    val glow by animateFloatAsState(if (lit) 1f else 0f, tween(900, easing = DawnEasing), label = "lit")
    val mask = remember(glass, read, (glow * 24).toInt()) { glass?.mask { if (it == chapter) .22f + .78f * glow else if (it in read) .85f else .22f } }
    Column(Modifier.fillMaxWidth().padding(top = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChapelWindow(glass, window, mask, ::wholeCamera, Modifier.width(92.dp).aspectRatio(.62f), inset = 5f)
            Spacer(Modifier.width(20.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    trf("reader_read_of", window.chapters, read.size),
                    style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 28.sp, color = chapel.ink)
                )
                Text(trf("reader_stayed", seconds / 60, seconds % 60), style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, lineHeight = 20.sp, color = chapel.soft))
                Spacer(Modifier.height(12.dp))
                StoneButton(tr(if (lit) "reader_mark_unread" else "reader_mark_read"), accent, primary = !lit, Modifier.testTag("mark_chapter_read")) {
                    viewModel.setChapterRead(window.bookId, chapter, !lit)
                }
            }
        }
        Spacer(Modifier.height(36.dp))
        next?.let { (entry, c) ->
            val w = windows[entry.bookId] ?: return@let
            val g by rememberGlass(entry.bookId, thumb = entry.bookId != window.bookId)
            val label = if (english) "${entry.en} $c" else "${entry.ko} ${c}장"
            val pane = w.panes[(c - 1).coerceIn(0, w.panes.lastIndex)]
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { viewModel.goTo(entry.ko, c) }.testTag("next_chapter")) {
                Canvas(Modifier.fillMaxWidth().height(148.dp)) {
                    drawRect(Color.Black.copy(alpha = .8f))
                    g?.let { drawGlass(it, null, cameraFor(pane.center, .92f, size.height / size.width), size) }
                    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent, Color.Black.copy(alpha = .15f))))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("reader_next"), style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft))
                    Spacer(Modifier.width(10.dp))
                    Text(label, style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = chapel.ink))
                }
            }
        }
        previous?.let { (entry, c) ->
            Text(
                trf("reader_previous", if (english) "${entry.en} $c" else "${entry.ko} ${c}장"),
                style = WholeWords.copy(fontFamily = Ui, fontSize = 14.sp, color = chapel.soft),
                modifier = Modifier.clickable(role = Role.Button) { viewModel.goTo(entry.ko, c) }.padding(vertical = 14.dp).testTag("previous_chapter")
            )
        }
    }
}

/** 본문이 아직 없을 때. */
@Composable
private fun EmptyReader(viewModel: BibleViewModel) {
    val chapel = LocalChapel.current
    val downloaded by viewModel.isBibleDownloaded.collectAsState()
    val downloading by viewModel.isDownloading.collectAsState()
    val progress by viewModel.downloadProgress.collectAsState()
    val status by viewModel.downloadStatus.collectAsState()
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(tr(if (downloaded) "reader_loading_title" else "reader_no_data_title"), style = MaterialTheme.typography.titleMedium, color = chapel.ink, textAlign = TextAlign.Center)
        if (!downloaded) {
            Spacer(Modifier.height(8.dp))
            Text(if (downloading) status else tr("reader_no_data_desc"), style = MaterialTheme.typography.bodyMedium, color = chapel.soft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            if (downloading) LinearProgressIndicator(progress = { progress }, modifier = Modifier.width(220.dp))
            else StoneButton(tr("reader_load_data_btn"), MaterialTheme.colorScheme.primary, true, Modifier.testTag("reader_inline_download_button")) { viewModel.downloadBibleData() }
        }
    }
}

/**
 * 책 이름을 사용자 언어에 맞춰 변환. 매핑 정보는 [BibleViewModel.bookKoToEn] 가
 * DB 카탈로그에서 채워준다. 매핑이 없으면 한국어 그대로 fallback.
 */
fun getBookTranslation(book: String, appLanguage: String, koToEn: Map<String, String> = emptyMap()): String {
    if (book.isEmpty()) return ""
    if (!LanguageManager.isEnglish(appLanguage)) return book
    return koToEn[book] ?: book
}
