package com.veritasbible.app.study.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.CharacterTagTarget
import com.veritasbible.app.study.data.CharacterTagType
import com.veritasbible.app.study.data.LinkType
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.ObservationQuestion
import com.veritasbible.app.study.data.StudyCharacterTag
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyMarkupLink
import com.veritasbible.app.study.data.StudyObservation
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.drawSmallPane
import com.veritasbible.app.ui.chapel.legible
import com.veritasbible.app.ui.screens.ChapelButton
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

// ---- 관찰 -------------------------------------------------------------------

/** 여덟 물음에 하나씩 답하고, 물음 밖에서 본 것은 아래에 따로 적는다. */
@Composable
internal fun ObservationPanel(session: StudySession, viewModel: StudyViewModel) {
    val observations by viewModel.observations.collectAsState()
    val answers = remember(observations) { observations.associateBy { it.questionKey } }
    val free = remember(observations) { observations.filter { it.questionKey == ObservationQuestion.FREE } }
    var draft by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }

    StudyPanel {
        part("head") { PanelTitle(tr("study_observation_templates_title"), tr("study_observation_templates_desc"), Modifier.padding(bottom = 10.dp)) }
        parts(ObservationQuestion.TEMPLATE_KEYS, { "q_$it" }) { key ->
            Question(session.id, key, answers[key], open == key, { open = if (open == key) null else key }, viewModel)
        }
        part("free", top = 38.dp) {
            PanelTitle(tr("study_observation_free_title"))
            Spacer(Modifier.height(16.dp))
            CarvedArea(tr("study_observation_input_label"), draft, { draft = it }, tag = "study_observation_input", hint = tr("study_observation_input_hint"), lines = 3)
            Spacer(Modifier.height(12.dp))
            ChapelButton(tr("study_observation_add"), MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag("study_observation_add"), enabled = draft.isNotBlank()) {
                viewModel.addObservation(session.id, draft)
                draft = ""
            }
        }
        if (free.isEmpty()) part("none", top = 18.dp) { Quiet(tr("study_observation_empty")) }
        parts(free, { it.id }, top = 6.dp) { FreeNote(it, viewModel) }
    }
}

/** 물음 하나. 답이 있으면 왼쪽 창이 맑아지고, 누르면 그 자리에서 쓴다. */
@Composable
private fun Question(sessionId: String, key: String, existing: StudyObservation?, open: Boolean, onOpen: () -> Unit, viewModel: StudyViewModel) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val question = tr("observation_q_$key")
    val answer = existing?.answer.orEmpty()
    val lit by animateFloatAsState(if (answer.isNotBlank()) 1f else 0f, tween(420), label = "answer")
    val state = tr(if (answer.isBlank()) "study_stage_blank" else "study_observation_answered")
    var draft by rememberSaveable(existing?.id) { mutableStateOf(answer) }

    Column(Modifier.testTag("study_observation_template_$key")) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)
                .clickable(role = Role.Button, onClickLabel = tr(if (open) "common_close" else if (answer.isBlank()) "common_answer" else "common_edit"), onClick = onOpen)
                .semantics { stateDescription = state }.padding(vertical = 10.dp)
        ) {
            Canvas(Modifier.padding(top = 1.dp).size(18.dp, 27.dp)) { drawSmallPane(chapel, light, lit) }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(question, style = serif(17, if (answer.isBlank()) chapel.soft else chapel.ink, bold = answer.isNotBlank()))
                if (answer.isNotBlank() && !open) Text(answer, Modifier.padding(top = 4.dp), style = serif(16, chapel.ink, line = 1.7f))
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 34.dp, bottom = 14.dp)) {
                CarvedArea("", draft, { draft = it }, Modifier.semantics { contentDescription = question }, tag = "study_observation_template_input_$key")
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChapelButton(tr("common_save"), light, true) {
                        viewModel.saveObservationTemplate(sessionId, key, question, draft)
                        onOpen()
                    }
                    TextButton({ draft = answer; onOpen() }, Modifier.padding(start = 6.dp)) { Text(tr("common_cancel")) }
                    Spacer(Modifier.weight(1f))
                    if (existing != null) DeleteAction { viewModel.deleteObservation(existing); draft = ""; onOpen() }
                }
            }
        }
    }
}

@Composable
private fun FreeNote(note: StudyObservation, viewModel: StudyViewModel) {
    val chapel = LocalChapel.current
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(note.id) { mutableStateOf(note.answer) }
    if (editing) Column(Modifier.padding(vertical = 10.dp)) {
        CarvedArea("", draft, { draft = it }, tag = "study_observation_edit_${note.id}")
        EditButtons({ viewModel.updateObservation(note.copy(answer = draft.trim())); editing = false }) { editing = false; draft = note.answer }
    } else Row(Modifier.padding(vertical = 4.dp)) {
        Text(note.answer, Modifier.weight(1f).padding(top = 10.dp), style = serif(17, chapel.ink, line = 1.7f))
        EditAction { editing = true }
        DeleteAction { viewModel.deleteObservation(note) }
    }
}

/** 고치던 것을 저장하거나 그만두는 두 단추. */
@Composable
internal fun EditButtons(onSave: () -> Unit, onCancel: () -> Unit) = Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    ChapelButton(tr("common_save"), MaterialTheme.colorScheme.primary, true, onClick = onSave)
    TextButton(onCancel, Modifier.padding(start = 6.dp)) { Text(tr("common_cancel")) }
}

// ---- 구조: 표시와 잇기 ------------------------------------------------------

/** 본문에 표시한 말과, 말과 말을 이은 줄. */
@Composable
internal fun MarkupPanel(session: StudySession, verses: List<BibleVerse>, viewModel: StudyViewModel) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val markups by viewModel.markups.collectAsState()
    val links by viewModel.markupLinks.collectAsState()
    val byId = remember(markups) { markups.associateBy { it.id } }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<StudyMarkup?>(null) }
    var memoOf by rememberSaveable { mutableStateOf<String?>(null) }
    var typeOf by remember { mutableStateOf<StudyMarkup?>(null) }
    var type by rememberSaveable { mutableStateOf(LinkType.SUBJECT_VERB) }
    var from by rememberSaveable { mutableStateOf<String?>(null) }
    var to by rememberSaveable { mutableStateOf<String?>(null) }

    val subjectVerb = type == LinkType.SUBJECT_VERB
    val starts = if (subjectVerb) markups.filter { it.markType == MarkType.SUBJECT } else markups
    val ends = if (subjectVerb) markups.filter { it.markType == MarkType.VERB } else markups
    // 종류를 바꿔 목록에서 빠진 말은 고른 것으로 치지 않는다.
    val pickedFrom = from?.takeIf { id -> starts.any { it.id == id } }
    val pickedTo = to?.takeIf { id -> ends.any { it.id == id } }
    val (flows, others) = remember(links) { links.partition { it.linkType == LinkType.SUBJECT_VERB } }

    StudyPanel {
        part("head") {
            PanelTitle(tr("study_markup_section_title"), tr("study_markup_section_desc"))
            Spacer(Modifier.height(16.dp))
            ChapelButton(tr("study_markup_add"), light, true, Modifier.fillMaxWidth().testTag("study_markup_add_button"), enabled = verses.isNotEmpty()) { adding = true }
        }
        if (markups.isEmpty()) part("none", top = 18.dp) { Quiet(tr("study_markup_empty")) }
        parts(markups, { it.id }, top = 6.dp) { MarkRow(it, { memoOf = it.id }, { typeOf = it }) { deleting = it } }

        part("link", top = 40.dp) {
            PanelTitle(tr("study_structure_section_title"), tr("study_structure_section_desc"))
            SmallLabel(tr("study_structure_link_type"), Modifier.padding(top = 20.dp, bottom = 4.dp))
            ChipFlow { LinkType.ALL.forEach { lt -> GlassChip(tr("link_type_$lt"), light, type == lt, { type = lt }, Modifier.testTag("study_structure_type_$lt")) } }
            SmallLabel(tr("study_structure_pick_from"), Modifier.padding(top = 14.dp, bottom = 4.dp))
            if (starts.isEmpty()) Quiet(tr(if (subjectVerb) "study_structure_no_subjects" else "study_markup_empty"), Modifier.padding(vertical = 6.dp))
            else MarkupChips(starts, setOfNotNull(pickedFrom), false, "study_structure_from") { from = if (from == it) null else it }
            SmallLabel(tr("study_structure_pick_to"), Modifier.padding(top = 14.dp, bottom = 4.dp))
            if (ends.isEmpty()) Quiet(tr(if (subjectVerb) "study_structure_no_verbs" else "study_markup_empty"), Modifier.padding(vertical = 6.dp))
            else MarkupChips(ends, setOfNotNull(pickedTo), false, "study_structure_to") { to = if (to == it) null else it }
            Spacer(Modifier.height(16.dp))
            ChapelButton(tr("study_structure_link_save"), light, true, Modifier.fillMaxWidth().testTag("study_structure_link_save"), enabled = pickedFrom != null && pickedTo != null && pickedFrom != pickedTo) {
                if (pickedFrom != null && pickedTo != null) {
                    viewModel.addMarkupLink(session.id, pickedFrom, pickedTo, type)
                    from = null
                    to = null
                }
            }
        }

        part("flow", top = 40.dp) {
            PanelTitle(tr("study_structure_summary_title"))
            if (flows.isEmpty()) Quiet(tr("study_structure_summary_empty"), Modifier.padding(top = 8.dp))
        }
        parts(flows, { it.id }, top = 8.dp) { LinkRow(it, byId) { viewModel.deleteMarkupLink(it) } }
        if (others.isNotEmpty()) {
            part("others", top = 26.dp) { SmallLabel(tr("study_structure_other_links")) }
            parts(others, { it.id }, top = 8.dp) { LinkRow(it, byId) { viewModel.deleteMarkupLink(it) } }
        }
    }

    if (adding) StudyMarkupDialog(
        verses, verses.firstOrNull(), onDismiss = { adding = false },
        onSave = { verse, start, end, text, markType, memo ->
            viewModel.addMarkup(session.id, verse, start, end, text, markType, memo)
            adding = false
        }
    )
    deleting?.let { target ->
        DeleteDialog(tr("study_markup_delete_title"), trf("study_markup_delete_desc", target.selectedText), { deleting = null }) { viewModel.deleteMarkup(target) }
    }
    memoOf?.let(byId::get)?.let { target ->
        var draft by rememberSaveable(target.id) { mutableStateOf(target.memo.orEmpty()) }
        StudyDialog(
            tr("study_markup_memo_title"), { memoOf = null },
            confirm = { TextButton({ viewModel.updateMarkupMemo(target.id, draft); memoOf = null }) { Text(tr("common_save")) } }
        ) {
            Column {
                LitText(target.selectedText, markLight(target.markType), maxLines = 2)
                Spacer(Modifier.height(16.dp))
                CarvedArea("", draft, { draft = it }, tag = "study_markup_memo_edit_${target.id}", hint = tr("study_markup_memo_label"))
            }
        }
    }
    typeOf?.let { target ->
        StudyDialog(tr("study_markup_change_type"), { typeOf = null }) {
            MarkTypePicker(target.markType, "study_markup_retype", all = true) { viewModel.updateMarkupType(target.id, it); typeOf = null }
        }
    }
}

/** 표시 하나: 본문에서와 같은 빛, 종류와 자리, 붙여 둔 메모. */
@Composable
private fun MarkRow(markup: StudyMarkup, onMemo: () -> Unit, onType: () -> Unit, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val light = markLight(markup.markType)
    Row(Modifier.testTag("study_markup_item_${markup.id}")) {
        Column(Modifier.weight(1f)) {
            Row(Modifier.defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                LitText(markup.selectedText, light, Modifier.weight(1f, fill = false).padding(end = 10.dp))
                // 종류 이름을 누르면 바꿀 수 있다.
                Text(
                    tr("mark_type_${markup.markType}"), style = plain(13, chapel.legible(light), bold = true),
                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = tr("study_markup_change_type"), onClick = onType).defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).wrapContentHeight().padding(horizontal = 6.dp)
                )
                Text("${markup.chapter}:${markup.verse}", Modifier.padding(start = 4.dp), style = plain(13, chapel.faint))
            }
            if (!markup.memo.isNullOrBlank()) Text(markup.memo, Modifier.padding(start = 3.dp, bottom = 6.dp), style = serif(16, chapel.soft, line = 1.65f))
        }
        EditAction(label = tr("study_markup_memo_edit"), onClick = onMemo)
        DeleteAction(Modifier.testTag("study_markup_delete_${markup.id}"), onDelete)
    }
}

/** 이은 두 말. 본문의 이음줄을 곧게 펴 놓은 모습이다. */
@Composable
private fun LinkRow(link: StudyMarkupLink, byId: Map<String, StudyMarkup>, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val from = byId[link.fromMarkupId]
    val to = byId[link.toMarkupId]
    val la = markLight(from?.markType.orEmpty())
    val lb = markLight(to?.markType.orEmpty())
    Row(Modifier.testTag("study_structure_link_${link.id}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LitText(from?.selectedText ?: "?", la, Modifier.weight(1f, fill = false), maxLines = 1)
                Canvas(Modifier.padding(horizontal = 7.dp).size(38.dp, 20.dp)) {
                    val y = size.height * .58f
                    val a = chapel.legible(la, 3f)
                    val b = chapel.legible(lb, 3f)
                    val curve = Path().apply { moveTo(0f, y); cubicTo(size.width * .3f, size.height, size.width * .7f, size.height, size.width, y) }
                    drawPath(curve, Brush.horizontalGradient(listOf(a, b)), style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round))
                    drawCircle(a, 2.7.dp.toPx(), Offset(0f, y))
                    drawCircle(b, 2.7.dp.toPx(), Offset(size.width, y))
                }
                LitText(to?.selectedText ?: "?", lb, Modifier.weight(1f, fill = false), maxLines = 1)
            }
            Text(
                listOfNotNull(tr("link_type_${link.linkType}"), from?.let { "${it.chapter}:${it.verse}" }).joinToString("  "),
                Modifier.padding(start = 3.dp, top = 4.dp), style = plain(13, chapel.faint)
            )
        }
        DeleteAction(onClick = onDelete)
    }
}

// ---- 단락 -------------------------------------------------------------------

/** 본문을 단락으로 나누고, 단락마다 제목·요약·성격을 적는다. */
@Composable
internal fun DivisionPanel(session: StudySession, verses: List<BibleVerse>, viewModel: StudyViewModel) {
    val divisions by viewModel.divisions.collectAsState()
    val tags by viewModel.characterTags.collectAsState()
    val byDivision = remember(tags) { tags.filter { it.targetType == CharacterTagTarget.DIVISION }.groupBy { it.targetId } }
    var title by rememberSaveable { mutableStateOf("") }
    var summary by rememberSaveable { mutableStateOf("") }
    var startChapter by rememberSaveable(session.id) { mutableStateOf(session.startChapter.toString()) }
    var startVerse by rememberSaveable(session.id) { mutableStateOf(session.startVerse.toString()) }
    var endChapter by rememberSaveable(session.id) { mutableStateOf(session.endChapter.toString()) }
    var endVerse by rememberSaveable(session.id) { mutableStateOf(session.endVerse.toString()) }
    var taggingId by rememberSaveable { mutableStateOf<String?>(null) }

    StudyPanel {
        part("head") {
            PanelTitle(tr("study_division_form_title"), tr("study_division_desc"))
            if (divisions.isNotEmpty() && verses.isNotEmpty()) DivisionStrip(verses, divisions, Modifier.padding(top = 20.dp))
            WritingPlace(tr("study_division_add"), "study_division_add", divisions.isEmpty(), title.isNotBlank(), {
                viewModel.addDivision(
                    session.id, title, startChapter.toIntOrNull() ?: session.startChapter, startVerse.toIntOrNull() ?: session.startVerse,
                    endChapter.toIntOrNull() ?: session.endChapter, endVerse.toIntOrNull() ?: session.endVerse, summary
                )
                title = ""
                summary = ""
            }) {
                CarvedArea(tr("study_division_title_label"), title, { title = it }, tag = "study_division_title", lines = 1)
                SmallLabel(tr("study_outline_range"), Modifier.padding(top = 16.dp, bottom = 7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val cell = Modifier.width(56.dp)
                    NumberCell(tr("study_division_start_chapter"), startChapter, { startChapter = it }, cell)
                    RangeMark(":")
                    NumberCell(tr("study_division_start_verse"), startVerse, { startVerse = it }, cell)
                    RangeMark("–", 26)
                    NumberCell(tr("study_division_end_chapter"), endChapter, { endChapter = it }, cell)
                    RangeMark(":")
                    NumberCell(tr("study_division_end_verse"), endVerse, { endVerse = it }, cell)
                }
                Spacer(Modifier.height(16.dp))
                CarvedArea(tr("study_division_summary_label"), summary, { summary = it })
            }
        }
        if (divisions.isEmpty()) part("none", top = 18.dp) { Quiet(tr("study_division_empty")) }
        parts(divisions, { it.id }, top = 26.dp) { DivisionRow(it, byDivision[it.id].orEmpty(), viewModel) { taggingId = it.id } }
    }

    taggingId?.let { id ->
        StudyDialog(tr("study_character_tag_dialog_title"), { taggingId = null }, tr("common_close")) {
            val light = MaterialTheme.colorScheme.primary
            ChipFlow {
                CharacterTagType.ALL.forEach { tag ->
                    GlassChip(tr("character_tag_$tag"), light, null, {
                        viewModel.addCharacterTag(session.id, CharacterTagTarget.DIVISION, id, tag)
                        taggingId = null
                    }, Modifier.testTag("study_character_tag_picker_$tag"))
                }
            }
        }
    }
}

@Composable
private fun RangeMark(text: String, width: Int = 16) = Box(Modifier.width(width.dp), contentAlignment = Alignment.Center) { Text(text, style = serif(19, LocalChapel.current.soft)) }

/** 본문 전체를 유리 띠 하나로 보고, 나눈 단락만큼 불을 켠다. 빈 칸은 아직 나누지 않은 절이다. */
@Composable
private fun DivisionStrip(verses: List<BibleVerse>, divisions: List<StudyDivision>, modifier: Modifier) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    val spans = remember(verses, divisions) { divisions.mapNotNull { verseSpan(verses, it) } }
    val label = trf("study_division_strip_a11y", spans.flatMap { it.toList() }.toSet().size, verses.size)
    Canvas(modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = label }) {
        val gap = 1.4.dp.toPx()
        drawRect(if (chapel.dark) Color(0xFF070912) else Color(0xFF8E9098))
        drawRect(if (chapel.dark) Color(0xFF161D36) else Color(0xFF535B70), Offset(gap, gap), Size(size.width - gap * 2, size.height - gap * 2))
        val unit = (size.width - gap * 2) / verses.size
        spans.forEachIndexed { i, span ->
            // 이웃한 단락은 같은 빛의 짙고 옅음으로 나눈다.
            val tone = lerp(light, if (i % 2 == 0) Color.White else Color.Black, if (i % 2 == 0) .14f else .20f)
            val x = gap + unit * span.first
            val w = unit * (span.last - span.first + 1)
            drawRect(Brush.verticalGradient(listOf(lerp(tone, Color.White, .35f), tone, lerp(tone, Color.Black, .25f))), Offset(x, gap), Size(w, size.height - gap * 2))
            drawRect(chapel.line, Offset(x + w - gap / 2, 0f), Size(gap, size.height))
            drawRect(chapel.line, Offset(x - gap / 2, 0f), Size(gap, size.height))
        }
    }
}

/** 단락이 [verses] 의 몇 번째 절부터 몇 번째 절까지인지. 본문 밖이면 null. */
internal fun verseSpan(verses: List<BibleVerse>, division: StudyDivision): IntRange? {
    fun at(chapter: Int, verse: Int) = chapter * 1000 + verse
    val from = at(division.startChapter, division.startVerse)
    val to = at(division.endChapter, division.endVerse)
    val first = verses.indexOfFirst { at(it.chapter, it.verse) >= from }
    val last = verses.indexOfLast { at(it.chapter, it.verse) <= to }
    return if (first < 0 || last < first) null else first..last
}

internal fun rangeText(d: StudyDivision): String = when {
    d.startChapter != d.endChapter -> "${d.startChapter}:${d.startVerse} – ${d.endChapter}:${d.endVerse}"
    d.startVerse != d.endVerse -> "${d.startChapter}:${d.startVerse}–${d.endVerse}"
    else -> "${d.startChapter}:${d.startVerse}"
}

@Composable
private fun DivisionRow(division: StudyDivision, tags: List<StudyCharacterTag>, viewModel: StudyViewModel, onTag: () -> Unit) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    Column {
        Row {
            Column(Modifier.weight(1f)) {
                Text(rangeText(division), style = plain(13, light, bold = true))
                Text(division.title, Modifier.padding(top = 1.dp), style = serif(19, chapel.ink, bold = true, line = 1.5f))
            }
            DeleteAction { viewModel.deleteDivision(division) }
        }
        if (!division.summary.isNullOrBlank()) Text(division.summary, Modifier.padding(top = 3.dp), style = serif(16, chapel.soft, line = 1.7f))
        ChipFlow(Modifier.padding(top = 4.dp)) {
            val remove = tr("common_delete")
            tags.forEach { tag ->
                GlassChip(tr("character_tag_${tag.tag}"), light, null, { viewModel.deleteCharacterTag(tag) }, Modifier.testTag("study_character_tag_${tag.id}"), removeLabel = remove)
            }
            TextButton(onTag, Modifier.testTag("study_character_tag_add_${division.id}")) { Text(tr("study_character_tag_add")) }
        }
    }
}
