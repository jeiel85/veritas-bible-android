package com.veritasbible.app.study.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BookCatalogEntry
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.ChapelTheme
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.PaneWindow
import com.veritasbible.app.ui.chapel.drawSmallPane
import com.veritasbible.app.ui.chapel.TitleLight
import com.veritasbible.app.ui.chapel.rememberWindows
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.screens.Choice
import com.veritasbible.app.ui.screens.ReaderStudyRange
import com.veritasbible.app.ui.screens.ChapelButton
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

/** 범위의 한쪽 끝. */
private data class VerseRef(val book: String, val bookEn: String, val bookId: Int, val chapter: Int, val verse: Int)

private val VerseRefSaver = listSaver<VerseRef?, Any>(
    save = { r -> if (r == null) emptyList() else listOf(r.book, r.bookEn, r.bookId, r.chapter, r.verse) },
    restore = { l -> if (l.isEmpty()) null else VerseRef(l[0] as String, l[1] as String, l[2] as Int, l[3] as Int, l[4] as Int) }
)

private enum class Anchor { START, END }

/** [a] 가 [b] 보다 뒤에 있는지. 같은 책 안에서만 견준다. */
private fun after(a: VerseRef, b: VerseRef) = a.chapter > b.chapter || (a.chapter == b.chapter && a.verse > b.verse)

/**
 * 새 연구: 어디부터 어디까지 볼지 정하고 이름을 붙인다.
 *
 * 읽던 자리에서 고른 범위([initialRange])가 있으면 그것을, 없으면 읽고 있던 장 전체를 먼저 넣어 둔다.
 */
@Composable
fun StudyCreateDialog(
    bibleViewModel: BibleViewModel, studyViewModel: StudyViewModel,
    onDismiss: () -> Unit, onCreated: (String) -> Unit, initialRange: ReaderStudyRange? = null
) {
    val currentBook by bibleViewModel.currentBook.collectAsState()
    val currentChapter by bibleViewModel.currentChapter.collectAsState()
    val currentVerses by bibleViewModel.currentVerses.collectAsState()
    val koToEn by bibleViewModel.bookKoToEn.collectAsState()
    val catalog by bibleViewModel.bookCatalog.collectAsState()
    val chapel = LocalChapel.current
    val english = isEnglishUi()

    val first = currentVerses.firstOrNull()
    val whole = VerseRef(
        currentBook, first?.bookEn ?: koToEn[currentBook] ?: currentBook, first?.bookId ?: catalog.firstOrNull { it.ko == currentBook }?.bookId ?: 0,
        currentChapter, first?.verse ?: 1
    )
    val from = initialRange?.let { VerseRef(it.book, it.bookEn, it.bookId, it.startChapter, it.startVerse) } ?: whole
    val to = initialRange?.let { VerseRef(it.book, it.bookEn, it.bookId, it.endChapter, it.endVerse) } ?: whole.copy(verse = currentVerses.lastOrNull()?.verse ?: whole.verse)
    // 손으로 고르기 전에는 넘겨받은 자리를 따라간다. 창을 띄운 채 화면을 돌려도 고른 것과 적은 이름이 남는다.
    var pickedStart by rememberSaveable(stateSaver = VerseRefSaver) { mutableStateOf<VerseRef?>(null) }
    var pickedEnd by rememberSaveable(stateSaver = VerseRefSaver) { mutableStateOf<VerseRef?>(null) }
    val start = pickedStart ?: from
    val end = pickedEnd ?: to
    // 이름을 손대기 전에는 고른 자리를 따라간다.
    var typed by rememberSaveable { mutableStateOf<String?>(null) }
    val given = trf("study_default_title", if (english) start.bookEn else start.book, start.chapter)
    var editing by rememberSaveable { mutableStateOf<Anchor?>(null) }

    ChapelTheme(chapel, rememberWindows()[start.bookId]?.accent ?: chapel.soft) {
        // 자리를 고르는 동안에는 이 물음을 걷어 두고, 고르고 나면 다시 보인다.
        if (editing == null) StudyDialog(
            tr("study_create_dialog_title"), onDismiss,
            confirm = {
                ChapelButton(tr("study_create_confirm"), MaterialTheme.colorScheme.primary, true, Modifier.testTag("study_create_confirm")) {
                    studyViewModel.createSession(
                        title = typed?.takeIf { it.isNotBlank() } ?: given, book = start.book, bookEn = start.bookEn, bookId = start.bookId,
                        startChapter = start.chapter, startVerse = start.verse, endChapter = end.chapter, endVerse = end.verse, onCreated = onCreated
                    )
                    onDismiss()
                }
            }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaneWindow(start.bookId, start.chapter, Modifier.padding(end = 18.dp).size(82.dp, 134.dp))
                    Column(Modifier.weight(1f)) {
                        AnchorCell(tr("study_create_anchor_start"), start, "study_create_anchor_start") { editing = Anchor.START }
                        Spacer(Modifier.height(12.dp))
                        AnchorCell(tr("study_create_anchor_end"), end, "study_create_anchor_end") { editing = Anchor.END }
                    }
                }
                Spacer(Modifier.height(20.dp))
                CarvedArea(tr("study_create_title_label"), typed ?: given, { typed = it }, tag = "study_create_title", hint = given, lines = 1, size = 18)
            }
        }
        editing?.let { anchor ->
            VersePicker(
                bibleViewModel, catalog, if (anchor == Anchor.START) start else end,
                tr(if (anchor == Anchor.START) "study_create_anchor_start" else "study_create_anchor_end"), { editing = null }
            ) { picked ->
                // 연구 하나는 한 책 안에서 이어진다. 책이 다르거나 앞뒤가 뒤집히면 다른 끝도 함께 옮긴다.
                if (anchor == Anchor.START) {
                    pickedEnd = if (end.bookId != picked.bookId || after(picked, end)) picked else end
                    pickedStart = picked
                } else {
                    pickedStart = if (start.bookId != picked.bookId || after(start, picked)) picked else start
                    pickedEnd = picked
                }
                editing = null
            }
        }
    }
}

@Composable
private fun AnchorCell(label: String, ref: VerseRef, tag: String, onClick: () -> Unit) {
    val chapel = LocalChapel.current
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = tr("common_edit"), onClick = onClick).testTag(tag)) {
        SmallLabel(label, Modifier.padding(bottom = 5.dp))
        Box(Modifier.fillMaxWidth().recess(chapel, MaterialTheme.colorScheme.primary).defaultMinSize(minHeight = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text("${if (isEnglishUi()) ref.bookEn else ref.book} ${ref.chapter}:${ref.verse}", style = serif(18, chapel.ink, bold = true, line = 1.35f))
        }
    }
}

// ---- 자리 고르기 ------------------------------------------------------------

/** 책 → 장 → 절. 한 걸음 고르면 다음으로 넘어간다. */
@Composable
private fun VersePicker(viewModel: BibleViewModel, catalog: List<BookCatalogEntry>, initial: VerseRef, label: String, onCancel: () -> Unit, onPick: (VerseRef) -> Unit) {
    val chapel = LocalChapel.current
    var step by remember { mutableIntStateOf(2) }
    var book by remember { mutableStateOf(catalog.firstOrNull { it.bookId == initial.bookId } ?: BookCatalogEntry(initial.book, initial.bookEn, initial.bookId)) }
    var chapter by remember { mutableIntStateOf(initial.chapter) }
    var verse by remember { mutableIntStateOf(initial.verse) }
    val chapters by produceState(emptyList<Int>(), book) {
        value = emptyList()
        value = viewModel.repositoryChaptersFor(book.ko)
        if (value.isNotEmpty() && chapter !in value) chapter = value.first()
    }
    val count by produceState(0, book, chapter) {
        value = 0
        value = viewModel.getVerseCount(book.ko, chapter)
        if (value > 0 && verse > value) verse = value
    }

    ChapelTheme(chapel, rememberWindows()[book.bookId]?.accent ?: chapel.soft) {
        val accent = MaterialTheme.colorScheme.primary
        StoneSheet(
            label, onCancel, Modifier.fillMaxHeight(.9f),
            buttons = {
                ChapelButton(tr("study_create_picker_confirm"), accent, true, Modifier.testTag("study_create_picker_confirm"), enabled = step == 2 && count > 0) {
                    onPick(VerseRef(book.ko, book.en, book.bookId, chapter, verse))
                }
            }
        ) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                PaneWindow(book.bookId, chapter, Modifier.padding(end = 16.dp).size(40.dp, 64.dp))
                Text("${if (isEnglishUi()) book.en else book.ko} $chapter:$verse", style = serif(22, accent, bold = true, line = 1.35f))
            }
            Box(Modifier.padding(horizontal = 24.dp, vertical = 14.dp)) {
                Choice(listOf("0" to tr("study_create_step_book"), "1" to tr("study_create_step_chapter"), "2" to tr("study_create_step_verse")), "$step", accent, "study_create_step") { step = it.toInt() }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (step) {
                    0 -> Books(catalog, book.bookId) { book = it; step = 1 }
                    1 -> Numbers(chapters, chapter, 72, 30, "study_create_chapter") { chapter = it; step = 2 }
                    else -> Numbers(remember(count) { (1..count).toList() }, verse, 58, 22, "study_create_verse") { verse = it }
                }
            }
        }
    }
}

/** 책 예순여섯. 책마다 제 창의 색으로 불이 들어 있다. */
@Composable
private fun Books(catalog: List<BookCatalogEntry>, picked: Int, onPick: (BookCatalogEntry) -> Unit) {
    val chapel = LocalChapel.current
    val windows = rememberWindows()
    val english = isEnglishUi()
    val grid = rememberLazyGridState((catalog.indexOfFirst { it.bookId == picked } - 4).coerceAtLeast(0))
    LazyVerticalGrid(GridCells.Adaptive(142.dp), state = grid, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
        items(catalog, key = { it.bookId }) { entry ->
            val on = entry.bookId == picked
            val light = windows[entry.bookId]?.accent ?: chapel.soft
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).selectable(on, role = Role.RadioButton) { onPick(entry) }.testTag("study_create_book_${entry.bookId}")
                    .drawBehind { if (on) drawLight(chapel, light, Rect(2.dp.toPx(), 5.dp.toPx(), size.width - 2.dp.toPx(), size.height - 5.dp.toPx())) }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(15.dp, 25.dp)) { drawSmallPane(chapel, light, 1f) }
                Text(if (english) entry.en else entry.ko, Modifier.padding(start = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = serif(15, chapel.ink, bold = on, line = 1.3f))
            }
        }
    }
}

/** 장이나 절의 번호를 벽에 늘어놓은 것. */
@Composable
private fun Numbers(numbers: List<Int>, picked: Int, cell: Int, size: Int, tag: String, onPick: (Int) -> Unit) {
    // 불러오는 동안은 비어 있다. 기기 안의 자료라 한순간이다.
    if (numbers.isEmpty()) return
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val grid = rememberLazyGridState((numbers.indexOf(picked) - 10).coerceAtLeast(0))
    LazyVerticalGrid(GridCells.Adaptive(cell.dp), state = grid, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
        items(numbers, key = { it }) { n ->
            val on = n == picked
            Box(
                Modifier.height((cell * .92f).dp).selectable(on, role = Role.RadioButton) { onPick(n) }.testTag("${tag}_$n")
                    .drawBehind { if (on) drawLight(chapel, light, Rect(Offset(5.dp.toPx(), 5.dp.toPx()), Offset(this.size.width - 5.dp.toPx(), this.size.height - 5.dp.toPx()))) },
                contentAlignment = Alignment.Center
            ) {
                Text("$n", style = TextStyle(fontFamily = TitleLight, fontWeight = FontWeight.ExtraLight, fontSize = size.sp, lineHeight = (size * 1.2f).sp, color = if (on) chapel.ink else chapel.soft))
            }
        }
    }
}
