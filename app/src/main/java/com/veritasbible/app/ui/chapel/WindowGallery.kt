package com.veritasbible.app.ui.chapel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BookCatalogEntry
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import kotlin.math.roundToInt

/** 읽은 장은 환하게, 아직인 장은 저녁 유리처럼. */
fun readLevel(read: Set<Int>): (Int) -> Float = { if (it in read) 1f else 0.40f }

/** 책과 장을 고르는 곳. 회랑에서 창을 고르면 그 창 앞에 서고, 유리 조각을 누르면 그 장이 열린다. */
@Composable
fun WindowGallery(
    catalog: List<BookCatalogEntry>,
    readChapters: Map<Int, Set<Int>>,
    currentBook: Int,
    currentChapter: Int,
    startAtBook: Boolean,
    onOpen: (BookCatalogEntry, Int) -> Unit,
    onClose: () -> Unit
) {
    var standing by remember { mutableIntStateOf(if (startAtBook) currentBook else 0) }
    BackHandler { if (standing != 0 && !startAtBook) standing = 0 else onClose() }
    val windows = rememberWindows()
    val list = rememberLazyListState()
    StoneRoom(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = standing,
            transitionSpec = {
                val near = targetState != 0
                (fadeIn(tween(260, 60)) + scaleIn(tween(360), if (near) .92f else 1.06f)) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(300), if (near) 1.08f else .94f))
            },
            label = "gallery"
        ) { book ->
            if (book == 0) Corridor(catalog, windows, readChapters, currentBook, list, onPick = { standing = it }, onClose = onClose)
            else {
                val entry = catalog.firstOrNull { it.bookId == book }
                val window = windows[book]
                if (entry != null && window != null) BeforeWindow(
                    entry, window, readChapters[book].orEmpty(), if (book == currentBook) currentChapter else 0,
                    onBack = { standing = 0 }, onClose = onClose, onChapter = { onOpen(entry, it) }
                )
            }
        }
    }
}

@Composable
private fun Corridor(
    catalog: List<BookCatalogEntry>,
    windows: Map<Int, BookWindow>,
    readChapters: Map<Int, Set<Int>>,
    currentBook: Int,
    list: LazyListState,
    onPick: (Int) -> Unit,
    onClose: () -> Unit
) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val byId = remember(catalog) { catalog.associateBy { it.bookId } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = 22.dp
        val gap = 16.dp
        val room = maxWidth - side * 2
        val columns = ((room + gap) / ((if (maxWidth >= 700.dp) 128.dp else 92.dp) + gap)).toInt().coerceIn(2, 8)
        val cell = (room - gap * (columns - 1)) / columns
        val stretches = remember(columns) { corridor(columns) }
        // 처음 들어오면 지금 읽는 책의 창 앞에 선다.
        LaunchedEffect(Unit) {
            val at = stretches.indexOfFirst { it is Stretch.Windows && currentBook in it.books }
            if (list.firstVisibleItemIndex == 0 && at > 3) list.scrollToItem(at, -360)
        }
        LazyColumn(
            state = list,
            contentPadding = WindowInsets.safeDrawing.asPaddingValues().let {
                PaddingValues(start = side, end = side, top = it.calculateTopPadding() + 8.dp, bottom = it.calculateBottomPadding() + 40.dp)
            },
            modifier = Modifier.fillMaxSize().testTag("window_gallery")
        ) {
            items(stretches, contentType = { it::class }) { stretch ->
                when (stretch) {
                    is Stretch.Hall -> {
                        val range = if (stretch.old) 1..39 else 40..66
                        val total = range.sumOf { windows[it]?.chapters ?: 0 }
                        val done = range.sumOf { readChapters[it]?.size ?: 0 }
                        Row(Modifier.padding(top = if (stretch.old) 4.dp else 56.dp, end = 52.dp), verticalAlignment = Alignment.Bottom) {
                            Text(
                                tr(if (stretch.old) "old_testament" else "new_testament"),
                                style = TextStyle(fontFamily = if (english) Scripture else TitleLight, fontSize = if (english) 30.sp else 46.sp, lineHeight = 54.sp, color = chapel.ink),
                                modifier = Modifier.semantics { heading() }
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                trf("gallery_lit", done, total),
                                style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft), modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                    }
                    is Stretch.Sign -> Text(
                        tr(stretch.label), textAlign = TextAlign.Center,
                        style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = chapel.soft),
                        modifier = Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 18.dp).semantics { heading() }
                    )
                    is Stretch.Windows -> Row(
                        Modifier.fillMaxWidth().padding(bottom = 22.dp), Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                    ) {
                        for (id in stretch.books) {
                            val window = windows[id]
                            val entry = byId[id]
                            if (window != null && entry != null) Box(Modifier.width(cell)) {
                                CorridorWindow(entry, window, readChapters[id].orEmpty(), id == currentBook, english) { onPick(id) }
                            }
                        }
                    }
                }
            }
        }
        // 위로 지나가는 창과 이름은 닫기 단추에 잘리지 않고 벽 속으로 물러난다. 맨 위에 서 있을 때는 상태 막대만 가린다.
        val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val walked by remember { derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / 160f).coerceAtMost(1f) } }
        Spacer(Modifier.fillMaxWidth().height(top + 104.dp).drawBehind {
            val rest = (top + 20.dp).toPx()
            drawRect(Brush.verticalGradient(0f to chapel.stone.copy(alpha = .94f), .6f to chapel.stone.copy(alpha = .7f), 1f to chapel.stone.copy(alpha = 0f), endY = rest), size = Size(size.width, rest))
            if (walked > 0f) drawRect(Brush.verticalGradient(0f to chapel.stone, .56f to chapel.stone.copy(alpha = .94f), 1f to chapel.stone.copy(alpha = 0f)), alpha = walked)
        })
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp)) {
            Icon(Icons.Rounded.Close, tr("common_close"), tint = chapel.ink)
        }
    }
}

@Composable
private fun CorridorWindow(entry: BookCatalogEntry, window: BookWindow, read: Set<Int>, here: Boolean, english: Boolean, onClick: () -> Unit) {
    val chapel = LocalChapel.current
    val glass by rememberGlass(window.bookId, thumb = true)
    val mask = remember(glass, read) { glass?.mask(readLevel(read)) }
    val name = if (english) entry.en else entry.ko
    val label = trf("gallery_window_a11y", name, window.chapters, read.size)
    Column(
        Modifier
            .clickable(role = Role.Button, onClickLabel = null, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .testTag("window_${window.bookId}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ChapelWindow(
            glass, window, mask, camera = ::wholeCamera, inset = 5f,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.62f)
        )
        // 창턱 아래로 떨어진 빛
        Box(
            Modifier.fillMaxWidth().height(20.dp).drawBehind {
                val shape = Path().apply {
                    moveTo(size.width * .06f, 0f); lineTo(size.width * .94f, 0f)
                    lineTo(size.width * 1.02f, size.height); lineTo(size.width * .14f, size.height); close()
                }
                drawPath(shape, Brush.verticalGradient(listOf(window.glow.copy(alpha = if (here) .70f else if (chapel.dark) .30f else .55f), Color.Transparent)))
            }
        )
        Text(
            name, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, color = if (here) chapel.legible(window.accent) else chapel.ink)
        )
        Text(
            "${read.size} / ${window.chapters}",
            style = WholeWords.copy(fontFamily = Ui, fontSize = 11.sp, lineHeight = 15.sp, color = chapel.faint)
        )
    }
}

/** 창 하나 앞에 선 화면. 유리 조각마다 장 번호가 있다. */
@Composable
private fun BeforeWindow(
    entry: BookCatalogEntry, window: BookWindow, read: Set<Int>, here: Int,
    onBack: () -> Unit, onClose: () -> Unit, onChapter: (Int) -> Unit
) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val glass by rememberGlass(window.bookId)
    val mask = remember(glass, read, here) { glass?.mask { if (it in read || it == here) 1f else .46f } }
    val spill = remember(glass, chapel.dark) { glass?.let { blurredLight(it, wholeCamera(1.4f), chapel.dark) } }
    val slant = rememberSunSlant()
    val density = LocalDensity.current
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("gallery_back")) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("gallery_all_books"), tint = chapel.ink) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (english) entry.en else entry.ko,
                    style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 30.sp, color = chapel.ink),
                    modifier = Modifier.semantics { heading() }
                )
                Text(trf("gallery_read_count", window.chapters, read.size), style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft))
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, tr("common_close"), tint = chapel.ink) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val room = maxHeight - 56.dp
            val w = minOf(maxWidth - 32.dp, room * 0.66f, 620.dp)
            val h = minOf(room, w * 1.52f)
            val inset = 12f
            val insetPx = with(density) { inset.dp.toPx() }
            val winPx = with(density) { Size(w.toPx(), h.toPx()) }
            val inner = Size(winPx.width - insetPx * 2, winPx.height - insetPx * 2)
            val camera: Rect = wholeCamera(inner.height / inner.width)
            val left = (constraints.maxWidth - winPx.width) / 2
            if (spill != null) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawSpill(chapel, spill, Offset(left + insetPx, winPx.height), inner.width, 260.dp.toPx(), slant, .8f)
            }
            Box(Modifier.size(w, h)) {
                ChapelWindow(
                    glass, window, mask, camera = { camera }, inset = inset, k = .78f,
                    modifier = Modifier.fillMaxSize().testTag("chapter_window").pointerInput(glass) {
                        detectTapGestures { at ->
                            val x = (at.x - insetPx) / inner.width
                            val y = (at.y - insetPx) / inner.height
                            if (x in 0f..1f && y in 0f..1f) glass?.let { g ->
                                val c = g.chapterAt(camera.left + x * camera.width, camera.top + y * camera.height)
                                if (c in 1..window.chapters) onChapter(c)
                            }
                        }
                    }
                )
                window.panes.forEachIndexed { i, pane ->
                    val chapter = i + 1
                    val r = pane.radius / camera.width * inner.width
                    val cx = insetPx + (pane.center.x - camera.left) / camera.width * inner.width
                    val cy = insetPx + (pane.center.y - camera.top) / camera.height * inner.height
                    val fs = with(density) { (r * 0.92f).toDp().value }.coerceIn(10.5f, 30f)
                    val lit = chapter in read
                    val label = trf(if (lit) "gallery_chapter_read_a11y" else "gallery_chapter_a11y", chapter)
                    Box(
                        Modifier
                            .offset { IntOffset((cx - 24.dp.toPx()).roundToInt(), (cy - 24.dp.toPx()).roundToInt()) }
                            .size(48.dp)
                            .testTag("pane_$chapter")
                            .semantics(mergeDescendants = true) {
                                contentDescription = label; role = Role.Button
                                onClick { onChapter(chapter); true }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (chapter == here) Box(Modifier.fillMaxSize().drawBehind {
                            drawCircle(Color.Black.copy(alpha = .42f), radius = (fs * .95f).dp.toPx().coerceAtMost(size.width / 2))
                            drawCircle(Color.White, radius = (fs * .95f).dp.toPx().coerceAtMost(size.width / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
                        }) else Box(Modifier.fillMaxSize().drawBehind {
                            // 흰 유리 위에서도 숫자가 보이게 뒤를 살짝 눌러 준다.
                            val r = (fs * 1.05f).dp.toPx()
                            drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = .28f), .5f to Color.Black.copy(alpha = .19f), 1f to Color.Transparent, center = center, radius = r), r)
                        })
                        Text(
                            chapter.toString(),
                            style = TextStyle(
                                fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = with(density) { fs.dp.toSp() },
                                color = Color.White, shadow = Shadow(Color.Black.copy(alpha = .9f), Offset.Zero, with(density) { 2.5.dp.toPx() })
                            )
                        )
                    }
                }
            }
        }
    }
}
