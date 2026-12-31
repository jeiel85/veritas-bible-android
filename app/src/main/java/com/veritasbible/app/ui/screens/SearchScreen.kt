package com.veritasbible.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import kotlinx.coroutines.launch
import kotlin.math.ln

/** 찾은 절들을 장마다 묶은 것. */
data class FoundChapter(val verses: List<BibleVerse>) {
    val first: BibleVerse get() = verses.first()
}

fun foundChapters(verses: List<BibleVerse>): List<FoundChapter> {
    val out = mutableListOf<MutableList<BibleVerse>>()
    for (v in verses) {
        val last = out.lastOrNull()?.first()
        if (last != null && last.bookId == v.bookId && last.chapter == v.chapter) out.last() += v else out += mutableListOf(v)
    }
    return out.map { FoundChapter(it) }
}

/** 찾기: 낱말이 나온 책의 창이 맑아진다. */
@Composable
fun SearchScreen(viewModel: BibleViewModel, modifier: Modifier = Modifier, onNavigateToReader: () -> Unit) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val query by viewModel.searchQuery.collectAsState()
    val results by viewModel.searchResults.collectAsState()
    val chapters = remember(results) { foundChapters(results) }
    val hits = remember(results) { results.groupingBy { it.bookId }.eachCount() }
    val most = hits.values.maxOrNull() ?: 0
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val asked = query.trim().length >= 2
    LaunchedEffect(query) { if (list.firstVisibleItemIndex > 0) list.scrollToItem(0) }

    Column(modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.padding(horizontal = 24.dp).widthIn(max = 720.dp).fillMaxWidth()) {
            Spacer(Modifier.height(14.dp))
            CarvedField(query, viewModel::setSearchQuery, tr("search_placeholder"), tr("common_clear"), "search_text_input")
            Spacer(Modifier.height(18.dp))
            val label = trf("search_frieze_a11y", hits.size)
            WindowFrieze(
                level = { b -> hits[b]?.let { .30f + .70f * (ln(1f + it) / ln(1f + most)) } ?: 0f },
                modifier = Modifier.fillMaxWidth().height(46.dp).semantics { contentDescription = label }.testTag("search_frieze")
                    .pointerInput(chapters) {
                        detectTapGestures { at ->
                            val book = friezeBookAt(at.x, size.width.toFloat(), 7.dp.toPx())
                            // 손가락보다 가느다란 창이라, 누른 자리에서 가장 가까운 맑은 창으로 간다.
                            val near = hits.keys.minByOrNull { kotlin.math.abs(it - book) } ?: return@detectTapGestures
                            scope.launch { list.scrollToItem(chapters.indexOfFirst { it.first.bookId == near } + 1) }
                        }
                    }
            )
            Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
                Text(tr("old_testament"), Modifier.weight(39f), style = WholeWords.copy(fontFamily = Ui, fontSize = 11.sp, color = chapel.faint))
                Text(tr("new_testament"), Modifier.weight(27f), style = WholeWords.copy(fontFamily = Ui, fontSize = 11.sp, color = chapel.faint))
            }
            Spacer(Modifier.height(10.dp))
        }
        LazyColumn(
            Modifier.fillMaxSize(), list, horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 32.dp)
        ) {
            item {
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                    when {
                        !asked -> Said(tr("search_guide_title"), tr("search_guide_desc"))
                        results.isEmpty() -> Said(tr("search_no_results_title"), trf("search_no_results_desc", query.trim()))
                        else -> Text(trf("search_total_results", results.size), style = MaterialTheme.typography.titleMedium, color = chapel.ink)
                    }
                }
            }
            items(chapters, key = { it.first.id }) { found ->
                FoundIn(found, query.trim(), english) { verse ->
                    viewModel.openVerse(verse.book, verse.chapter, verse.verse)
                    onNavigateToReader()
                }
            }
        }
    }
}

/** 보여 줄 것이 없을 때의 두 줄. */
@Composable
internal fun Said(title: String, body: String, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    Column(modifier.padding(top = 18.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = chapel.ink)
        Spacer(Modifier.height(8.dp))
        Text(body, style = WholeWords.copy(fontFamily = Ui, fontSize = 15.sp, lineHeight = 25.sp, color = chapel.soft))
    }
}

@Composable
private fun FoundIn(found: FoundChapter, query: String, english: Boolean, onOpen: (BibleVerse) -> Unit) {
    val chapel = LocalChapel.current
    val v = found.first
    val light = rememberWindows()[v.bookId]?.let { chapel.legible(it.accent) } ?: MaterialTheme.colorScheme.primary
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 26.dp)) {
        PaneWindow(v.bookId, v.chapter, Modifier.width(46.dp).height(74.dp))
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Text(
                trf("chapter_of", if (english) v.bookEn else v.book, v.chapter), modifier = Modifier.semantics { heading() },
                style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp, color = light)
            )
            found.verses.forEach { verse ->
                val main = typeset(if (english || missingKorean(verse)) verse.textEn else verse.text)
                val other = typeset(if (english) verse.text else verse.textEn)
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(verse) }.padding(vertical = 8.dp).testTag("search_result_item_${verse.id}")
                ) {
                    Text(verse.verse.toString(), Modifier.width(30.dp).padding(top = 5.dp), style = WholeWords.copy(fontFamily = Ui, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = light))
                    Column {
                        Text(litMatches(main, query, light, chapel), style = WholeWords.copy(fontFamily = Scripture, fontSize = 17.sp, lineHeight = 29.sp, color = chapel.ink))
                        if (!missingKorean(verse)) Text(litMatches(other, query, light, chapel), Modifier.padding(top = 3.dp), style = WholeWords.copy(fontFamily = Scripture, fontSize = 14.sp, lineHeight = 22.sp, color = chapel.soft))
                    }
                }
            }
        }
    }
}

/** 찾은 낱말에 그 책의 빛깔을 칠한다. */
internal fun litMatches(text: String, query: String, light: Color, chapel: Chapel): AnnotatedString = buildAnnotatedString {
    val word = typeset(query)
    var from = 0
    while (word.isNotEmpty()) {
        val at = text.indexOf(word, from, ignoreCase = true)
        if (at < 0) break
        append(text.substring(from, at))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = chapel.ink, background = light.copy(alpha = if (chapel.dark) .36f else .26f))) { append(text.substring(at, at + word.length)) }
        from = at + word.length
    }
    append(text.substring(from))
}
