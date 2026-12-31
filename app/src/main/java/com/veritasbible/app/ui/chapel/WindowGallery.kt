package com.veritasbible.app.ui.chapel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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

/** 읽은 장의 유리는 맑고, 아직인 장은 뿌옇다. */
fun readLevel(read: Set<Int>): (Int) -> Float = { if (it in read) 1f else 0f }

/** 책과 장을 고르는 곳. 벽에 늘어선 창 가운데 하나를 고르면 그 창 앞에 서고, 유리 한 칸을 누르면 그 장이 열린다. */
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
    PlasterRoom(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = standing,
            transitionSpec = {
                val near = targetState != 0
                (fadeIn(tween(260, 60)) + scaleIn(tween(360), if (near) .92f else 1.06f)) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(300), if (near) 1.08f else .94f))
            },
            label = "gallery"
        ) { book ->
            if (book == 0) AllWindows(catalog, windows, readChapters, currentBook, list, onPick = { standing = it }, onClose = onClose)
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
private fun AllWindows(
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
        val stretches = remember(columns) { wallsOf(columns) }
        // 처음 들어오면 지금 읽는 책의 창 앞에 선다.
        LaunchedEffect(Unit) {
            val at = stretches.indexOfFirst { it is Stretch.Windows && currentBook in it.books }
            if (list.firstVisibleItemIndex == 0 && at > 3) list.scrollToItem(at, -360)
        }
        LazyColumn(
            state = list,
            contentPadding = WindowInsets.room.asPaddingValues().let {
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
                                WallWindow(entry, window, readChapters[id].orEmpty(), id == currentBook, english) { onPick(id) }
                            }
                        }
                    }
                }
            }
        }
        // 위로 지나가는 창과 이름은 닫기 단추에 잘리지 않고 벽 속으로 물러난다. 맨 위에 서 있을 때는 상태 막대만 가린다.
        val top = WindowInsets.room.asPaddingValues().calculateTopPadding()
        val walked by remember { derivedStateOf { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / 160f).coerceAtMost(1f) } }
        Spacer(Modifier.fillMaxWidth().height(top + 104.dp).drawBehind {
            val rest = (top + 20.dp).toPx()
            drawRect(Brush.verticalGradient(0f to chapel.wall.copy(alpha = .94f), .6f to chapel.wall.copy(alpha = .7f), 1f to chapel.wall.copy(alpha = 0f), endY = rest), size = Size(size.width, rest))
            if (walked > 0f) drawRect(Brush.verticalGradient(0f to chapel.wall, .56f to chapel.wall.copy(alpha = .94f), 1f to chapel.wall.copy(alpha = 0f)), alpha = walked)
        })
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.room).padding(8.dp)) {
            Icon(Icons.Rounded.Close, tr("common_close"), tint = chapel.ink)
        }
    }
}

@Composable
private fun WallWindow(entry: BookCatalogEntry, window: BookWindow, read: Set<Int>, here: Boolean, english: Boolean, onClick: () -> Unit) {
    val chapel = LocalChapel.current
    val view by rememberView(window.bookId, thumb = true)
    val clear = remember(read) { readLevel(read) }
    val name = if (english) entry.en else entry.ko
    val label = trf("gallery_window_a11y", name, window.chapters, read.size)
    Column(
        Modifier
            .clickable(role = Role.Button, onClickLabel = null, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .testTag("window_${window.bookId}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ChapelWindow(view, window.sash, Modifier.fillMaxWidth().aspectRatio(0.66f), frame = 4.5.dp, clear = clear)
        // 창 아래 벽에 비친 볕. 지금 읽는 책의 창은 볕에 그 책의 빛깔이 돈다.
        Box(
            Modifier.fillMaxWidth().height(20.dp).drawBehind {
                val shape = Path().apply {
                    moveTo(size.width * .08f, 0f); lineTo(size.width * .92f, 0f)
                    lineTo(size.width * 1.02f, size.height); lineTo(size.width * .18f, size.height); close()
                }
                val light = if (here) window.accent.copy(alpha = .62f) else chapel.sun.copy(alpha = chapel.sunStrength * .8f)
                drawPath(shape, Brush.verticalGradient(listOf(light, light.copy(alpha = 0f))))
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

/** 창 하나 앞에 선 화면. 유리 칸마다 장 번호가 있다. */
@Composable
private fun BeforeWindow(
    entry: BookCatalogEntry, window: BookWindow, read: Set<Int>, here: Int,
    onBack: () -> Unit, onClose: () -> Unit, onChapter: (Int) -> Unit
) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val view by rememberView(window.bookId)
    val clear = remember(read) { readLevel(read) }
    // 칸이 잘면 볕이 점무늬로 보이므로 큰 칸 몇 개로 뭉뚱그린다.
    val light = remember(window, read) {
        if (window.chapters <= 36) sashLight(window.sash, 1.2f, clear)
        else sashLight(Sash.plain(1.2f), 1.2f) { read.size.toFloat() / window.chapters }
    }
    val slant = rememberSunSlant()
    val density = LocalDensity.current
    val mark = chapel.legible(window.accent)
    val onMark = if (contrastOf(chapel.wall, mark) >= contrastOf(Color.White, mark)) chapel.wall else Color.White
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.room),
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
            val room = maxHeight - 64.dp
            val w = minOf(maxWidth - 36.dp, room * 0.66f, 620.dp)
            val h = minOf(room, w * 1.52f)
            val frame = 10.dp
            val frameAt = with(density) { frame.toPx() }
            val win = with(density) { Size(w.toPx(), h.toPx()) }
            val inner = Size(win.width - frameAt * 2, win.height - frameAt * 2)
            val left = (constraints.maxWidth - win.width) / 2
            Canvas(Modifier.fillMaxSize()) {
                drawSpill(chapel, light, Offset(left + frameAt, win.height), inner.width, 300.dp.toPx(), slant, .9f)
            }
            Box(Modifier.size(w, h)) {
                ChapelWindow(
                    view, window.sash, frame = frame, clear = clear,
                    modifier = Modifier.fillMaxSize().testTag("chapter_window").pointerInput(window) {
                        detectTapGestures { at ->
                            val chapter = window.sash.paneAt((at.x - frameAt) / inner.width, (at.y - frameAt) / inner.height)
                            if (chapter > 0) onChapter(chapter)
                        }
                    }
                )
                window.sash.panes.forEachIndexed { i, pane ->
                    val chapter = i + 1
                    val cx = frameAt + pane.center.x * inner.width
                    val cy = frameAt + pane.center.y * inner.height
                    val room = minOf(pane.width * inner.width, pane.height * inner.height)
                    val fs = with(density) { (room * .44f).toDp().value }.coerceIn(11f, 34f)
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
                        // 읽던 장에는 빛깔이 찬 칸을, 맑은 유리에는 숫자가 보일 만큼의 그늘을 뒤에 둔다.
                        val on = chapter == here
                        if (on || lit) Box(Modifier.fillMaxSize().drawBehind {
                            val r = (fs * .98f).dp.toPx().coerceAtMost(size.width / 2)
                            if (on) drawCircle(mark, r)
                            else drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = .32f), .55f to Color.Black.copy(alpha = .17f), 1f to Color.Transparent, center = center, radius = r), r)
                        })
                        Text(
                            chapter.toString(),
                            style = TextStyle(
                                fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = with(density) { fs.dp.toSp() },
                                color = if (on) onMark else if (lit) Color.White else chapel.ink,
                                shadow = if (lit && !on) Shadow(Color.Black.copy(alpha = .8f), Offset.Zero, with(density) { 2.5.dp.toPx() }) else null
                            )
                        )
                    }
                }
            }
        }
    }
}
