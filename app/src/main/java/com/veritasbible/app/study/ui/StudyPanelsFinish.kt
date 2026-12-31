package com.veritasbible.app.study.ui

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyOutlineNode
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.report.StudyPdfExporter
import com.veritasbible.app.study.report.pdfShareIntent
import com.veritasbible.app.study.report.startStudyPrintJob
import com.veritasbible.app.ui.LocalAppLanguage
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.screens.Choice
import com.veritasbible.app.ui.screens.ChapelButton
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.first

private const val TAG = "StudyPanels"

// ---- 개요 -------------------------------------------------------------------

/** 말하거나 가르칠 차례를 네 층으로 세운다. */
@Composable
internal fun OutlinePanel(session: StudySession, viewModel: StudyViewModel) {
    val nodes by viewModel.outlineNodes.collectAsState()
    val divisions by viewModel.divisions.collectAsState()
    val ordered = remember(nodes) { outlineOrder(nodes) }
    var title by rememberSaveable { mutableStateOf("") }
    var level by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableStateOf("") }
    var summary by rememberSaveable { mutableStateOf("") }
    var divisionId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<StudyOutlineNode?>(null) }

    StudyPanel {
        part("head") {
            PanelTitle(tr("study_outline_title"), tr("study_outline_desc"))
            WritingPlace(tr("study_outline_add"), "study_outline_add", nodes.isEmpty(), onAdd = {
                viewModel.addOutlineNode(session.id, title, level, verseRange = range, summary = summary, linkedDivisionId = divisionId)
                if (title.isNotBlank()) {
                    title = ""
                    level = 0
                    range = ""
                    summary = ""
                    divisionId = null
                }
            }) {
                Choice((0..3).map { "$it" to tr("study_outline_level_$it") }, "$level", MaterialTheme.colorScheme.primary, "study_outline_level") { level = it.toInt() }
                Spacer(Modifier.height(16.dp))
                CarvedArea(tr("study_outline_node_title"), title, { title = it }, tag = "study_outline_title_input", lines = 1, size = 19)
                Spacer(Modifier.height(14.dp))
                CarvedArea(tr("study_outline_range"), range, { range = it }, lines = 1)
                Spacer(Modifier.height(14.dp))
                CarvedArea(tr("study_outline_summary"), summary, { summary = it })
                if (divisions.isNotEmpty()) {
                    SmallLabel(tr("study_outline_link_division"), Modifier.padding(top = 16.dp, bottom = 4.dp))
                    DivisionChips(divisions, setOfNotNull(divisionId), false, "study_outline_div") { divisionId = if (divisionId == it) null else it }
                }
            }
        }
        if (nodes.isEmpty()) part("none", top = 18.dp) { Quiet(tr("study_outline_empty")) }
        else part("gap", top = 22.dp) {}
        parts(ordered, { it.id }) { OutlineRow(it, divisions) { deleting = it } }
    }
    deleting?.let { target ->
        DeleteDialog(tr("study_outline_delete_title"), trf("study_outline_delete_desc", target.title), { deleting = null }) { viewModel.deleteOutlineNode(target) }
    }
}

/**
 * 개요를 적은 차례대로 늘어놓는다. 보고서와 같은 차례다.
 *
 * 저장소는 층이 같은 것끼리 모아 주기 때문에 그대로 보이면 소지가 제 대지에서 떨어진다.
 */
internal fun outlineOrder(nodes: List<StudyOutlineNode>): List<StudyOutlineNode> {
    val children = nodes.groupBy { it.parentId }.mapValues { (_, list) -> list.sortedWith(compareBy({ it.orderIndex }, { it.createdAt })) }
    val out = LinkedHashSet<StudyOutlineNode>()
    fun add(parent: String?) {
        for (node in children[parent].orEmpty()) if (out.add(node)) add(node.id)
    }
    add(null)
    // 부모를 잃은 항목도 빠뜨리지 않는다.
    out += nodes
    return out.toList()
}

@Composable
private fun OutlineRow(node: StudyOutlineNode, divisions: List<StudyDivision>, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val level = node.level.coerceIn(0, 3)
    val linked = node.linkedDivisionId?.let { id -> divisions.firstOrNull { it.id == id } }
    Row(
        Modifier.testTag("study_outline_node_${node.id}").drawBehind {
            // 층마다 왼쪽에 줄이 하나씩 더 선다.
            for (i in 1..level) drawRect(chapel.ink.copy(alpha = .20f), Offset((i * 20 - 13).dp.toPx(), 0f), Size(1.4.dp.toPx(), size.height))
        }.padding(start = (level * 20).dp, top = if (level == 0) 14.dp else 0.dp)
    ) {
        Column(Modifier.weight(1f).padding(top = 9.dp, bottom = 6.dp)) {
            Text(node.title, style = serif(20 - level * 2, if (level < 2) chapel.ink else chapel.soft, bold = level < 2, line = 1.5f))
            val place = listOfNotNull(node.verseRange?.takeIf { it.isNotBlank() }, linked?.title).joinToString("  ")
            if (place.isNotEmpty()) Text(place, Modifier.padding(top = 1.dp), style = plain(13, light, bold = true))
            if (!node.summary.isNullOrBlank()) Text(node.summary, Modifier.padding(top = 3.dp), style = serif(15, chapel.soft, line = 1.7f))
        }
        DeleteAction(onClick = onDelete)
    }
}

// ---- 적용 -------------------------------------------------------------------

@Composable
internal fun ApplicationPanel(session: StudySession, viewModel: StudyViewModel) {
    val saved by viewModel.applicationNote.collectAsState()
    var truth by rememberSaveable(saved?.id) { mutableStateOf(saved?.truthStatement.orEmpty()) }
    var mirror by rememberSaveable(saved?.id) { mutableStateOf(saved?.mirrorStatement.orEmpty()) }
    var adjust by rememberSaveable(saved?.id) { mutableStateOf(saved?.adjustmentStatement.orEmpty()) }
    var action by rememberSaveable(saved?.id) { mutableStateOf(saved?.actionPlan.orEmpty()) }
    var due by rememberSaveable(saved?.id) { mutableStateOf(saved?.dueDate.orEmpty()) }

    StudyPanel {
        part("head") {
            PanelTitle(tr("stage_application"), tr("study_application_desc"))
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                CarvedArea(tr("study_application_truth_label"), truth, { truth = it }, tag = "study_application_truth", hint = tr("study_application_truth_hint"))
                CarvedArea(tr("study_application_mirror_label"), mirror, { mirror = it }, tag = "study_application_mirror", hint = tr("study_application_mirror_hint"))
                CarvedArea(tr("study_application_adjust_label"), adjust, { adjust = it }, tag = "study_application_adjust", hint = tr("study_application_adjust_hint"))
                CarvedArea(tr("study_application_action_label"), action, { action = it }, tag = "study_application_action", hint = tr("study_application_action_hint"))
                DueDate(due) { due = it }
            }
            LampRow(tr("study_application_practiced_label"), saved?.practiced == true, {
                // 저장한 적이 없으면 쓰던 글도 함께 저장한다. 빈 기록이 먼저 생기면 칸이 비워진다.
                if (saved == null) viewModel.saveApplication(session.id, truth, mirror, adjust, action, due, practiced = true)
                else viewModel.toggleApplicationPracticed(session.id)
            }, Modifier.fillMaxWidth().padding(top = 14.dp).testTag("study_application_practiced_box"))
            Spacer(Modifier.height(16.dp))
            ChapelButton(tr("common_save"), MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag("study_application_save")) {
                viewModel.saveApplication(session.id, truth, mirror, adjust, action, due)
            }
        }
    }
}

/** 점검할 날. 저장 값은 처음 그대로 `yyyy-MM-dd` 이고 화면에서만 풀어 쓴다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DueDate(value: String, onChange: (String) -> Unit) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    var picking by remember { mutableStateOf(false) }
    val pattern = tr("notes_date_pattern")
    val locale = if (isEnglishUi()) Locale.ENGLISH else Locale.KOREAN
    val millis = remember(value) { isoToMillis(value) }
    // 예전에는 자유롭게 적을 수 있었으므로 날짜로 읽히지 않는 글은 그대로 보인다.
    val shown = when {
        value.isBlank() -> tr("study_application_due_unset")
        millis != null -> SimpleDateFormat(pattern, locale).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))
        else -> value
    }
    Column {
        SmallLabel(tr("study_application_due_label"), Modifier.padding(bottom = 7.dp))
        Row(Modifier.fillMaxWidth().recess(chapel, light), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).clickable(role = Role.Button) { picking = true }.testTag("study_application_due_button").padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) { Text(shown, style = serif(17, if (value.isBlank()) chapel.faint else chapel.ink)) }
            if (value.isNotBlank()) RowAction(Icons.Rounded.Close, tr("study_application_due_clear"), Modifier.testTag("study_application_due_clear")) { onChange("") }
        }
    }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = millis ?: System.currentTimeMillis())
        val colors = DatePickerDefaults.colors(containerColor = chapel.raised)
        DatePickerDialog(
            onDismissRequest = { picking = false }, colors = colors,
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { onChange(millisToIso(it)) }
                    picking = false
                }) { Text(tr("study_create_picker_confirm")) }
            },
            dismissButton = { TextButton({ picking = false }) { Text(tr("common_cancel")) } }
        ) { DatePicker(state, colors = colors) }
    }
}

private fun isoFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

internal fun isoToMillis(iso: String): Long? = if (iso.isBlank()) null else try {
    isoFormat().parse(iso)?.time
} catch (_: ParseException) {
    null
}

internal fun millisToIso(millis: Long): String = isoFormat().format(Date(millis))

// ---- 보고서 -----------------------------------------------------------------

/** 아홉 단계에 적은 것을 한 편의 글로 모아 내보낸다. */
@Composable
internal fun ReportPanel(session: StudySession, viewModel: StudyViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val language = LocalAppLanguage.current
    val light = MaterialTheme.colorScheme.primary
    var report by remember { mutableStateOf<String?>(null) }
    val copied = tr("study_report_copied")
    val shareTitle = tr("study_report_share_title")
    val pdfFailed = tr("study_report_pdf_failed")
    val printFailed = tr("study_report_print_failed")
    val list = rememberLazyListState()
    val top = with(LocalDensity.current) { PanelTop.roundToPx() }
    LaunchedEffect(report) {
        if (report == null) return@LaunchedEffect
        // 자리가 좁으면 엮은 글이 접힌 아래에 놓이므로, 내보내기 단추부터 보이게 올려 준다.
        val seen = snapshotFlow { list.layoutInfo }.first { it.totalItemsCount > 1 }
        if (seen.visibleItemsInfo.none { it.key == "preview" && it.offset < seen.viewportEndOffset / 2 }) list.animateScrollToItem(1, top)
    }

    StudyPanel(list) {
        part("head") {
            PanelTitle(tr("study_report_title"), tr("study_report_desc"))
            Spacer(Modifier.height(18.dp))
            ChapelButton(tr(if (report == null) "study_report_generate" else "study_report_again"), light, report == null, Modifier.fillMaxWidth().testTag("study_report_generate")) {
                viewModel.buildMarkdownReport(language) { _, markdown -> report = markdown }
            }
        }
        val markdown = report ?: return@StudyPanel
        part("send", top = 14.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChapelButton(tr("study_report_copy"), light, false, Modifier.weight(1f).testTag("study_report_copy")) {
                    clipboard.setText(AnnotatedString(markdown))
                    viewModel.showMessage(copied)
                }
                ChapelButton(tr("study_report_share"), light, false, Modifier.weight(1f).testTag("study_report_share")) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/markdown").putExtra(Intent.EXTRA_SUBJECT, session.title).putExtra(Intent.EXTRA_TEXT, markdown)
                    context.startActivity(Intent.createChooser(send, shareTitle))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChapelButton(tr("study_report_pdf"), light, false, Modifier.weight(1f).testTag("study_report_pdf")) {
                    attempt("pdf", { viewModel.showMessage(pdfFailed) }) { sharePdf(context, markdown, session.title, shareTitle) }
                }
                ChapelButton(tr("study_report_print"), light, false, Modifier.weight(1f).testTag("study_report_print")) {
                    attempt("print", { viewModel.showMessage(printFailed) }) { startStudyPrintJob(context, markdown, session.title, language) }
                }
            }
        }
        part("preview", top = 34.dp) {
            Groove()
            val label = tr("study_report_preview_title")
            Column(Modifier.padding(top = 18.dp).semantics { contentDescription = label }.testTag("study_report_preview_card")) { ReportText(markdown) }
        }
    }
}

private fun sharePdf(context: Context, markdown: String, title: String, chooser: String) {
    val file = StudyPdfExporter().writeToCache(context, markdown, title)
    context.startActivity(Intent.createChooser(pdfShareIntent(context, file, title), chooser))
}

/** 다른 앱·프린터에 넘기는 일은 기기마다 막힐 수 있다. 원인은 기록에 남기고 화면에는 [onFail] 로 알린다. */
private inline fun attempt(what: String, onFail: () -> Unit, work: () -> Unit) {
    try {
        work()
    } catch (e: Exception) {
        Log.w(TAG, "report $what failed", e)
        onFail()
    }
}

/** 보고서를 벽 위의 글로 풀어 보인다. 내보내는 글은 그대로 두고 표시 기호만 모양으로 바꾼다. */
@Composable
private fun ReportText(markdown: String) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    markdown.lines().forEach { line ->
        when {
            line.isBlank() -> Unit
            line.startsWith("# ") -> Text(marked(line.drop(2)), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = headline(25, chapel.ink, 1.4f))
            line.startsWith("## ") -> Text(marked(line.drop(3)), Modifier.padding(top = 26.dp, bottom = 4.dp).semantics { heading() }, style = serif(18, light, bold = true, line = 1.5f))
            line.startsWith("### ") -> Text(marked(line.drop(4)), Modifier.padding(top = 10.dp), style = serif(17, chapel.ink, bold = true))
            line.startsWith("> ") -> Text(marked(line.drop(2)), style = plain(14, chapel.faint))
            else -> {
                val indent = line.length - line.trimStart().length
                val item = line.trimStart().startsWith("- ")
                Text(marked(line.trimStart().removePrefix("- ")), Modifier.padding(start = (indent * 7).dp, top = if (item && indent == 0) 6.dp else 2.dp), style = serif(if (indent > 0) 15 else 16, if (indent > 0) chapel.soft else chapel.ink, line = 1.65f))
            }
        }
    }
}

/** `**굵게**` 와 글자를 가리는 기호를 푼다. */
internal fun marked(line: String): AnnotatedString = buildAnnotatedString {
    // 쓴 사람이 넣은 역따옴표는 \` 로 가려져 있으니 잠시 치워 두었다가 되돌린다.
    val bare = line.replace("\\`", "\u0000").replace("`", "").replace('\u0000', '`').replace("\\\\", "\\")
    val text = when {
        bare.startsWith("[x] ") -> "● " + bare.drop(4)
        bare.startsWith("[ ] ") -> "○ " + bare.drop(4)
        bare.length > 2 && bare.startsWith('_') && bare.endsWith('_') -> bare.substring(1, bare.length - 1)
        else -> bare
    }
    text.split("**").forEachIndexed { i, run ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(run) } else append(run)
    }
}
