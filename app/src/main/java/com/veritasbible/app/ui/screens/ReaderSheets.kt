package com.veritasbible.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.data.ReaderPreferences
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import kotlin.math.roundToInt

/** 돌을 깎아 만든 단추. [primary] 면 창의 색이 배어 있다. */
@Composable
fun StoneButton(text: String, accent: Color, primary: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val chapel = LocalChapel.current
    val fill = if (primary) accent else lerp(chapel.raised, chapel.ink, .07f)
    val ink = if (primary) (if (contrastOf(chapel.stone, accent) >= contrastOf(Color.White, accent)) chapel.stone else Color.White) else chapel.ink
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .drawBehind {
                val c = 3.dp.toPx()
                drawRoundRect(fill.copy(alpha = if (enabled) 1f else .35f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(c))
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Black.copy(alpha = .10f))), cornerRadius = androidx.compose.ui.geometry.CornerRadius(c))
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = WholeWords.copy(fontFamily = Ui, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, color = ink, textAlign = TextAlign.Center)) }
}

/** 고른 절에 하는 일: 빛 칠하기, 메모, 연구, 복사, 공유. */
@Composable
internal fun VersePalette(
    viewModel: BibleViewModel, verses: List<BibleVerse>, accent: Color,
    onClear: () -> Unit, onStartStudy: (ReaderStudyRange?) -> Unit, modifier: Modifier = Modifier
) {
    if (verses.isEmpty()) return
    val chapel = LocalChapel.current
    val context = LocalContext.current
    val english = isEnglishUi()
    val first = verses.first()
    val last = verses.last()
    val reference = "${if (english) first.bookEn else first.book} ${first.chapter}:${first.verse}" + if (last.id != first.id) "-${last.verse}" else ""
    val common = verses.map { it.highlightColor }.distinct().singleOrNull()
    val mode = TranslationMode.fromName(viewModel.translationMode.collectAsState().value)
    var noting by rememberSaveable { mutableStateOf(false) }
    val chooser = tr("reader_share_chooser")
    val copiedOne = tr("reader_copied_single")
    val copiedMany = trf("reader_copied_range", verses.size)

    Box(
        modifier.fillMaxWidth()
            .drawBehind {
                drawRect(Brush.verticalGradient(0f to Color.Transparent, .10f to chapel.raised, 1f to chapel.raised))
            }
            .windowInsetsPadding(WindowInsets.room.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(start = 24.dp, end = 12.dp, top = 34.dp, bottom = 14.dp)
            .testTag("action_palette_card"),
        contentAlignment = Alignment.TopCenter
    ) {
        // 넓은 화면에서 유리 조각이 납작하게 늘어나지 않게 폭을 묶는다.
        Column(Modifier.widthIn(max = 620.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(reference, style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp, color = chapel.ink))
                    Text(
                        if (verses.size == 1) tr("reader_range_hint") else trf("reader_range_count", verses.size),
                        style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft)
                    )
                }
                IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, tr("reader_clear_selection"), tint = chapel.ink) }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(end = 12.dp).widthIn(max = 460.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                HighlightGlass.forEachIndexed { i, (hex, color) ->
                    val on = common.equals(hex, ignoreCase = true)
                    val label = tr(ColorNames[i])
                    Box(
                        Modifier.weight(1f).height(52.dp)
                            .selectable(selected = on, role = Role.RadioButton) { verses.forEach { viewModel.toggleHighlight(it.id, if (on) null else hex) } }
                            .semantics { contentDescription = label }
                            .testTag("highlight_$i")
                    ) {
                        Canvas(Modifier.fillMaxSize().padding(if (on) 0.dp else 4.dp)) {
                            drawShard(color, i + 3, chapel.lead)
                            if (on) drawPath(shardPath(size, i + 3), chapel.ink, style = Stroke(2.4.dp.toPx()))
                        }
                    }
                }
                val clear = tr("reader_clear_highlight")
                Box(
                    Modifier.weight(1f).height(52.dp).clickable(enabled = verses.any { it.highlightColor != null }, role = Role.Button) { verses.forEach { viewModel.toggleHighlight(it.id, null) } }
                        .semantics { contentDescription = clear }
                ) {
                    Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                        val a = if (verses.any { it.highlightColor != null }) .8f else .28f
                        drawPath(shardPath(size, 9), chapel.ink.copy(alpha = a), style = Stroke(1.6.dp.toPx()))
                        drawLine(chapel.ink.copy(alpha = a), Offset(size.width * .30f, size.height * .72f), Offset(size.width * .70f, size.height * .28f), 1.6.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val each = Modifier.weight(1f)
                StoneButton(tr("reader_study_btn"), accent, true, each.testTag("action_start_study_button")) {
                    onClear()
                    onStartStudy(ReaderStudyRange(first.book, first.bookEn, first.bookId, first.chapter, first.verse, last.chapter, last.verse))
                }
                StoneButton(tr("reader_note_btn"), accent, false, each.testTag("action_memo_button"), enabled = verses.size == 1) { noting = true }
                StoneButton(tr("reader_copy_btn"), accent, false, each) {
                    // 화면에 보이는 언어로 옮긴다. 둘 다 보고 있으면 앱의 언어를 따른다.
                    val inEnglish = if (mode == TranslationMode.COMBINED) english else mode == TranslationMode.ENGLISH
                    val body = verses.joinToString(" ") { typeset(if (inEnglish || missingKorean(it)) it.textEn else it.text) }
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(reference, "[$reference] $body"))
                    viewModel.setOperationsMessage(if (verses.size == 1) copiedOne else copiedMany)
                    onClear()
                }
                StoneButton(tr("reader_share_btn"), accent, false, each) {
                    val ko = verses.joinToString("\n") { "${it.verse} ${typeset(if (missingKorean(it)) it.textEn else it.text)}" }
                    val en = verses.joinToString(" ") { it.textEn }
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "[$reference]\n$ko\n($en)") }
                    context.startActivity(Intent.createChooser(send, chooser))
                    onClear()
                }
            }
        }
    }
    if (noting) NoteDialog(reference, onDismiss = { noting = false }) { text ->
        viewModel.saveNote(first.id, first.book, first.chapter, first.verse, text)
        noting = false
        onClear()
    }
}

private val ColorNames = listOf("light_red", "light_yellow", "light_green", "light_blue", "light_violet")

@Composable
private fun NoteDialog(reference: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val chapel = LocalChapel.current
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.aboveKeyboard(), properties = TypingDialog, containerColor = chapel.raised,
        title = { Text(trf("reader_note_title", reference), style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, placeholder = { Text(tr("reader_note_hint")) },
                textStyle = TextStyle(fontFamily = Scripture, fontSize = 16.sp, lineHeight = 27.sp, color = chapel.ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = 170.dp, max = 320.dp).testTag("memo_input_field")
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }, enabled = text.isNotBlank(), modifier = Modifier.testTag("confirm_save_memo")) { Text(tr("common_save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("common_cancel")) } }
    )
}

/** 글자 크기, 번역, 짜임, 벽. 바꾸면 뒤의 본문에 바로 보인다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TypeSheet(viewModel: BibleViewModel, accent: Color, onDismiss: () -> Unit) {
    val chapel = LocalChapel.current
    val points by viewModel.readerFontSize.collectAsState()
    val mode by viewModel.translationMode.collectAsState()
    val perVerse by viewModel.verseByVerse.collectAsState()
    val wall by viewModel.readerTheme.collectAsState()
    ModalBottomSheet(
        // 눕힌 화면에서 반만 열리면 아래쪽 '벽' 고르기가 숨는다.
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = chapel.raised, contentColor = chapel.ink,
        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp), scrimColor = Color.Black.copy(alpha = .28f), dragHandle = null
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 28.dp)) {
            SheetLabel(trf("type_size", points))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (isEnglishUi()) "A" else "가", style = WholeWords.copy(fontFamily = Scripture, fontSize = 14.sp, color = chapel.soft))
                Slider(
                    value = points.toFloat(), onValueChange = { viewModel.setReaderFontSize(it.roundToInt()) },
                    valueRange = ReaderPreferences.MIN_FONT_SIZE.toFloat()..ReaderPreferences.MAX_FONT_SIZE.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = chapel.ink.copy(alpha = .16f)),
                    modifier = Modifier.weight(1f).padding(horizontal = 14.dp).testTag("type_size_slider")
                )
                Text(if (isEnglishUi()) "A" else "가", style = WholeWords.copy(fontFamily = Scripture, fontSize = 27.sp, color = chapel.ink))
            }
            Spacer(Modifier.height(18.dp))
            SheetLabel(tr("type_language"))
            Choice(
                listOf(TranslationMode.KOREAN.name to tr("type_korean"), TranslationMode.ENGLISH.name to tr("type_english"), TranslationMode.COMBINED.name to tr("type_both")),
                mode, accent, "translation"
            ) { viewModel.setTranslationMode(it) }
            Spacer(Modifier.height(20.dp))
            SheetLabel(tr("type_setting"))
            Choice(
                listOf("P" to tr("type_paragraph"), "V" to tr("type_verse")), if (perVerse || mode == TranslationMode.COMBINED.name) "V" else "P", accent, "setting",
                enabled = mode != TranslationMode.COMBINED.name
            ) { viewModel.setVerseByVerse(it == "V") }
            Spacer(Modifier.height(20.dp))
            SheetLabel(tr("type_wall"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(NightChapel to "wall_night", DuskChapel to "wall_dusk", DayChapel to "wall_day").forEach { (room, key) ->
                    val on = chapelFor(wall).name == room.name
                    Column(
                        Modifier.weight(1f).selectable(on, role = Role.RadioButton) { viewModel.setReaderTheme(room.name) }.testTag(key),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Canvas(Modifier.fillMaxWidth().height(74.dp)) {
                            drawRect(room.stone)
                            drawRect(Brush.linearGradient(listOf(accentOf(room, accent).copy(alpha = if (room.dark) .55f else .42f), Color.Transparent), Offset(size.width * .2f, 0f), Offset(size.width * .8f, size.height)))
                            for (i in 0..2) drawRect(room.ink.copy(alpha = .8f), Offset(size.width * .18f, size.height * (.40f + i * .16f)), Size(size.width * (if (i == 2) .36f else .62f), 2.dp.toPx()))
                            drawRect(if (on) accent else chapel.ink.copy(alpha = .22f), style = Stroke((if (on) 2.4f else 1f).dp.toPx()))
                        }
                        Text(tr(key), style = WholeWords.copy(fontFamily = Ui, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp, color = if (on) chapel.ink else chapel.soft), modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}

private fun accentOf(room: Chapel, accent: Color) = if (room.dark) lerp(accent, Color(0xFF3458C8), .5f) else accent

@Composable
private fun SheetLabel(text: String) {
    Text(text, style = WholeWords.copy(fontFamily = Ui, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = LocalChapel.current.soft), modifier = Modifier.padding(bottom = 10.dp))
}

/** 하나만 고르는 줄. 고른 칸에 창의 색이 든다. */
@Composable
fun Choice(options: List<Pair<String, String>>, selected: String, accent: Color, tag: String, enabled: Boolean = true, onSelect: (String) -> Unit) {
    val chapel = LocalChapel.current
    Row(Modifier.fillMaxWidth().background(chapel.ink.copy(alpha = .07f), RoundedCornerShape(3.dp)).padding(3.dp)) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier.weight(1f).defaultMinSize(minHeight = 46.dp)
                    .background(if (on) lerp(chapel.raised, accent, if (chapel.dark) .34f else .26f) else Color.Transparent, RoundedCornerShape(2.dp))
                    .selectable(on, enabled = enabled, role = Role.RadioButton) { onSelect(key) }
                    .testTag("${tag}_$key").padding(horizontal = 6.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, style = WholeWords.copy(fontFamily = Ui, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, color = (if (on) chapel.ink else chapel.soft).copy(alpha = if (enabled || on) 1f else .5f)))
            }
        }
    }
}
