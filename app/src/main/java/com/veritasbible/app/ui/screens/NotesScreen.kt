package com.veritasbible.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.data.CryptoUtils
import com.veritasbible.app.data.Note
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.LocalAppLanguage
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 노트: 적어 둔 메모와 빛을 칠해 둔 절. */
@Composable
fun NotesScreen(viewModel: BibleViewModel, modifier: Modifier = Modifier, onNavigateToReader: () -> Unit) {
    val chapel = LocalChapel.current
    val english = isEnglishUi()
    val language = LocalAppLanguage.current
    val accent = MaterialTheme.colorScheme.primary
    val notes by viewModel.allNotes.collectAsState()
    val lights by viewModel.highlightedVerses.collectAsState()
    val catalog by viewModel.bookCatalog.collectAsState()
    val koToEn by viewModel.bookKoToEn.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var side by rememberSaveable { mutableStateOf("memo") }
    // 지우면 되돌릴 수 없어서 한 번 묻는다.
    var deleting by remember { mutableStateOf<Note?>(null) }
    val ids = remember(catalog) { catalog.associate { it.ko to it.bookId } }

    val opened = remember(notes) { notes.map { it.copy(content = CryptoUtils.decrypt(it.content)) } }
    val word = query.trim()
    val memos = remember(opened, word, koToEn) {
        opened.filter { n -> word.isEmpty() || n.content.contains(word, true) || n.book.contains(word, true) || koToEn[n.book].orEmpty().contains(word, true) }
    }
    val litVerses = remember(lights, word) {
        lights.filter { v -> word.isEmpty() || v.text.contains(word, true) || v.textEn.contains(word, true) || v.book.contains(word, true) || v.bookEn.contains(word, true) }
    }
    val open = { book: String, chapter: Int, verse: Int ->
        viewModel.openVerse(book, chapter, verse)
        onNavigateToReader()
    }

    Column(modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.padding(horizontal = 24.dp).widthIn(max = 720.dp).fillMaxWidth()) {
            Spacer(Modifier.height(14.dp))
            CarvedField(query, { query = it }, tr("notes_search_placeholder"), tr("common_clear"), "notes_search_input")
            Spacer(Modifier.height(18.dp))
            Choice(listOf("memo" to trf("notes_side_memo", opened.size), "light" to trf("notes_side_light", lights.size)), side, accent, "notes_side") { side = it }
        }
        LazyColumn(
            Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp)
        ) {
            if (side == "memo") {
                if (memos.isEmpty()) item {
                    if (word.isEmpty()) Unwritten(viewModel, tr("notes_empty_title"), tr("notes_empty_desc"), onNavigateToReader)
                    else Said(tr("notes_empty_filtered_title"), tr("notes_empty_filtered_desc"), Modifier.widthIn(max = 720.dp).fillMaxWidth())
                }
                items(memos, key = { "m${it.id}" }) { note ->
                    Memo(note, ids[note.book] ?: 0, "${getBookTranslation(note.book, language, koToEn)} ${note.chapter}:${note.verse}", { open(note.book, note.chapter, note.verse) }) { deleting = note }
                }
            } else {
                if (litVerses.isEmpty()) item {
                    if (word.isEmpty()) Unwritten(viewModel, tr("lights_empty_title"), tr("lights_empty_desc"), onNavigateToReader)
                    else Said(tr("notes_empty_filtered_title"), tr("notes_empty_filtered_desc"), Modifier.widthIn(max = 720.dp).fillMaxWidth())
                }
                items(litVerses, key = { "v${it.id}" }) { verse -> LitVerse(verse, english) { open(verse.book, verse.chapter, verse.verse) } }
            }
        }
    }

    deleting?.let { target ->
        val reference = "${getBookTranslation(target.book, language, koToEn)} ${target.chapter}:${target.verse}"
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = chapel.raised,
            title = { Text(tr("notes_delete_confirm_title"), style = MaterialTheme.typography.titleLarge) },
            text = { Text(trf("notes_delete_confirm_desc", reference), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteNote(target.id); deleting = null }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error), modifier = Modifier.testTag("confirm_delete_note_button")) { Text(tr("common_delete")) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("common_cancel")) } }
        )
    }
}

/** 아직 남긴 것이 없을 때: 읽던 책의 창을 세워 두고, 누르면 그 본문으로 간다. */
@Composable
private fun Unwritten(viewModel: BibleViewModel, title: String, body: String, onRead: () -> Unit) {
    val book by viewModel.currentBook.collectAsState()
    val catalog by viewModel.bookCatalog.collectAsState()
    val entry = catalog.firstOrNull { it.ko == book }
    val window = rememberWindows()[entry?.bookId ?: 0]
    val glass by rememberGlass(entry?.bookId ?: 0, thumb = true)
    val name = if (isEnglishUi()) entry?.en ?: book else book
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        if (window != null) {
            ChapelWindow(
                glass, window, null, ::wholeCamera, inset = 6f,
                modifier = Modifier.width(118.dp).aspectRatio(.62f).clickable(role = Role.Button, onClick = onRead)
                    .semantics { contentDescription = name }.testTag("notes_open_reader")
            )
            Spacer(Modifier.width(24.dp))
        }
        Said(title, body, Modifier.weight(1f))
    }
}

@Composable
private fun Memo(note: Note, bookId: Int, reference: String, onOpen: () -> Unit, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val pattern = tr("notes_date_pattern")
    // 달 이름이 기기 언어가 아니라 앱 언어를 따르게 한다.
    val locale = if (isEnglishUi()) Locale.ENGLISH else Locale.KOREAN
    val day = remember(note.createdAt, pattern, locale) { SimpleDateFormat(pattern, locale).format(Date(note.createdAt)) }
    val light = rememberWindows()[bookId]?.let { chapel.legible(it.accent) } ?: MaterialTheme.colorScheme.primary
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().clickable(role = Role.Button, onClickLabel = tr("notes_go_to_verse"), onClick = onOpen).padding(vertical = 16.dp).testTag("note_item_card_${note.id}")) {
        PaneWindow(bookId, note.chapter, Modifier.width(46.dp).height(74.dp))
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(reference, style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 25.sp, color = light))
                    Text(day, style = WholeWords.copy(fontFamily = Ui, fontSize = 12.sp, lineHeight = 17.sp, color = chapel.faint))
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_note_button_${note.id}")) { Icon(Icons.Rounded.DeleteOutline, tr("common_delete"), tint = chapel.faint) }
            }
            Text(note.content, Modifier.padding(top = 6.dp), style = WholeWords.copy(fontFamily = Scripture, fontSize = 16.sp, lineHeight = 28.sp, color = chapel.ink))
        }
    }
}

@Composable
private fun LitVerse(verse: BibleVerse, english: Boolean, onOpen: () -> Unit) {
    val chapel = LocalChapel.current
    val color = verse.highlightColor?.let(::highlightLight) ?: MaterialTheme.colorScheme.primary
    Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().clickable(role = Role.Button, onClickLabel = tr("notes_go_to_verse"), onClick = onOpen).padding(vertical = 14.dp).testTag("light_item_${verse.id}")) {
        PaneWindow(verse.bookId, verse.chapter, Modifier.width(46.dp).height(74.dp))
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Text("${if (english) verse.bookEn else verse.book} ${verse.chapter}:${verse.verse}", style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 25.sp, color = chapel.legible(color)))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(background = color.copy(alpha = if (chapel.dark) .38f else .30f))) { append(typeset(if (english || missingKorean(verse)) verse.textEn else verse.text)) }
                },
                Modifier.padding(top = 6.dp), style = WholeWords.copy(fontFamily = Scripture, fontSize = 17.sp, lineHeight = 30.sp, color = chapel.ink)
            )
        }
    }
}
