package com.veritasbible.app.study.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.veritasbible.app.study.data.LinkedIds
import com.veritasbible.app.study.data.PropositionStatus
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyInterpretation
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyProposition
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.data.StudyThemeCheck
import com.veritasbible.app.study.data.ThemeCheckKey
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.legible
import com.veritasbible.app.ui.screens.Choice
import com.veritasbible.app.ui.screens.StoneButton
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

// ---- 해석 -------------------------------------------------------------------

/** 해석 노트에 적는 여섯 칸. 새로 쓸 때와 고칠 때 같은 칸을 쓴다. */
@Composable
private fun InterpretationFields(draft: StudyInterpretation, markups: List<StudyMarkup>, tags: Boolean, linkTag: String, onChange: (StudyInterpretation) -> Unit) {
    fun tag(name: String) = if (tags) "study_interp_$name" else null
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CarvedArea(tr("study_interpretation_keyword"), draft.keyword, { onChange(draft.copy(keyword = it)) }, tag = tag("keyword"), lines = 1, size = 20)
        CarvedArea(tr("study_interpretation_plain"), draft.plainMeaning, { onChange(draft.copy(plainMeaning = it)) }, tag = tag("plain"))
        CarvedArea(tr("study_interpretation_context"), draft.contextualMeaning, { onChange(draft.copy(contextualMeaning = it)) }, tag = tag("context"))
        CarvedArea(tr("study_interpretation_evidence"), draft.evidence, { onChange(draft.copy(evidence = it)) }, tag = tag("evidence"))
        CarvedArea(tr("study_interpretation_refs"), draft.crossRefs, { onChange(draft.copy(crossRefs = it)) }, tag = tag("refs"), lines = 1)
        CarvedArea(tr("study_interpretation_conclusion"), draft.conclusion, { onChange(draft.copy(conclusion = it)) }, tag = tag("conclusion"))
        if (markups.isNotEmpty()) Column {
            SmallLabel(tr("study_interpretation_link_markup"), Modifier.padding(bottom = 4.dp))
            MarkupChips(markups, setOfNotNull(draft.linkedMarkupId), false, linkTag) { onChange(draft.copy(linkedMarkupId = if (draft.linkedMarkupId == it) null else it)) }
        }
    }
}

/** 화면을 돌려도 쓰던 해석이 남도록 칸마다 나눠 담는다. */
private val InterpretationSaver = androidx.compose.runtime.saveable.listSaver<StudyInterpretation, String>(
    save = { listOf(it.id, it.sessionId, it.keyword, it.plainMeaning, it.contextualMeaning, it.evidence, it.crossRefs, it.conclusion, it.linkedMarkupId.orEmpty()) },
    restore = {
        StudyInterpretation(
            id = it[0], sessionId = it[1], keyword = it[2], plainMeaning = it[3], contextualMeaning = it[4], evidence = it[5], crossRefs = it[6], conclusion = it[7],
            linkedMarkupId = it[8].ifEmpty { null }
        )
    }
)

/** 핵심 말마다 뜻과 문맥, 근거를 거쳐 결론까지 적는다. */
@Composable
internal fun InterpretationPanel(session: StudySession, viewModel: StudyViewModel) {
    val notes by viewModel.interpretations.collectAsState()
    val markups by viewModel.markups.collectAsState()
    var draft by rememberSaveable(stateSaver = InterpretationSaver) { mutableStateOf(StudyInterpretation(sessionId = session.id)) }
    var deleting by remember { mutableStateOf<StudyInterpretation?>(null) }

    StudyPanel {
        part("head") {
            PanelTitle(tr("study_interpretation_title"), tr("study_interpretation_desc"))
            Spacer(Modifier.height(20.dp))
            InterpretationFields(draft, markups, true, "study_interp_link") { draft = it }
            Spacer(Modifier.height(16.dp))
            StoneButton(tr("study_interpretation_add"), MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag("study_interp_add")) {
                viewModel.addInterpretation(session.id, draft.keyword, draft.plainMeaning, draft.contextualMeaning, draft.evidence, draft.crossRefs, draft.conclusion, draft.linkedMarkupId)
                draft = StudyInterpretation(sessionId = session.id)
            }
        }
        if (notes.isEmpty()) part("none", top = 18.dp) { Quiet(tr("study_interpretation_empty")) }
        parts(notes, { it.id }, top = 30.dp) { note -> InterpretationNote(note, markups, { viewModel.updateInterpretation(it) }) { deleting = note } }
    }
    deleting?.let { target ->
        DeleteDialog(tr("study_interpretation_delete_title"), tr("study_interpretation_delete_desc"), { deleting = null }) { viewModel.deleteInterpretation(target) }
    }
}

@Composable
private fun InterpretationNote(note: StudyInterpretation, markups: List<StudyMarkup>, onUpdate: (StudyInterpretation) -> Unit, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(note.id, stateSaver = InterpretationSaver) { mutableStateOf(note) }
    val linked = note.linkedMarkupId?.let { id -> markups.firstOrNull { it.id == id } }

    Column(Modifier.testTag("study_interp_card_${note.id}")) {
        if (editing) {
            InterpretationFields(draft, markups, false, "study_interp_link_edit") { draft = it }
            EditButtons({
                onUpdate(
                    note.copy(
                        keyword = draft.keyword.trim(), plainMeaning = draft.plainMeaning.trim(), contextualMeaning = draft.contextualMeaning.trim(),
                        evidence = draft.evidence.trim(), crossRefs = draft.crossRefs.trim(), conclusion = draft.conclusion.trim(), linkedMarkupId = draft.linkedMarkupId
                    )
                )
                editing = false
            }) { editing = false; draft = note }
            return@Column
        }
        Row {
            Text(
                note.keyword.ifBlank { tr("study_interpretation_no_keyword") }, Modifier.weight(1f).padding(top = 8.dp),
                style = serif(22, if (note.keyword.isBlank()) chapel.faint else chapel.ink, bold = true, line = 1.45f)
            )
            EditAction { draft = note; editing = true }
            DeleteAction(onClick = onDelete)
        }
        if (linked != null) LinkedMark(linked)
        Meaning("study_interpretation_plain", note.plainMeaning)
        Meaning("study_interpretation_context", note.contextualMeaning)
        Meaning("study_interpretation_evidence", note.evidence)
        Meaning("study_interpretation_refs", note.crossRefs)
        if (note.conclusion.isNotBlank()) {
            SmallLabel(tr("study_interpretation_conclusion"), Modifier.padding(top = 12.dp))
            Text(note.conclusion, Modifier.padding(top = 2.dp), style = serif(18, light, bold = true, line = 1.6f))
        }
    }
}

@Composable
private fun Meaning(label: String, text: String) {
    if (text.isBlank()) return
    SmallLabel(tr(label), Modifier.padding(top = 10.dp))
    Text(text, Modifier.padding(top = 1.dp), style = serif(16, LocalChapel.current.ink, line = 1.7f))
}

/** 근거로 이어 둔 표시. */
@Composable
internal fun LinkedMark(markup: StudyMarkup) {
    val chapel = LocalChapel.current
    val light = markLight(markup.markType)
    Row(Modifier.padding(top = 6.dp).testTag("linked_markup_chip_${markup.id}")) {
        LitText(markup.selectedText, light, Modifier.weight(1f, fill = false).alignByBaseline(), size = 16)
        Text("${tr("mark_type_${markup.markType}")}  ${markup.chapter}:${markup.verse}", Modifier.padding(start = 10.dp).alignByBaseline(), style = plain(13, chapel.legible(light)))
    }
}

// ---- 핵심주제 ---------------------------------------------------------------

/** 본문 전체를 한 문장으로 적고, 다섯 물음으로 따져 본다. */
@Composable
internal fun ThemePanel(session: StudySession, viewModel: StudyViewModel) {
    val checks by viewModel.themeChecks.collectAsState()
    val byKey = remember(checks) { checks.associateBy { it.checkKey } }
    var theme by rememberSaveable(session.id) { mutableStateOf(session.mainTheme) }
    var memo by rememberSaveable(session.id) { mutableStateOf(session.mainPropositionMemo) }
    val saved = tr("study_theme_saved")

    StudyPanel {
        part("head") {
            PanelTitle(tr("study_theme_label"), tr("study_theme_explainer"))
            Spacer(Modifier.height(18.dp))
            // 이 단계의 주인공은 이 한 문장이라 가장 크게 쓴다.
            CarvedArea("", theme, { theme = it }, tag = "study_theme_input", hint = tr("study_theme_hint"), lines = 3, size = 23)
            Spacer(Modifier.height(16.dp))
            CarvedArea(tr("study_theme_proposition_label"), memo, { memo = it }, tag = "study_theme_proposition_input", lines = 3)
            Spacer(Modifier.height(16.dp))
            StoneButton(tr("common_save"), MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag("study_theme_save")) {
                viewModel.updateSessionMeta(session.id, mainTheme = theme, mainPropositionMemo = memo)
                viewModel.showMessage(saved)
            }
        }
        part("checks", top = 40.dp) { PanelTitle(tr("study_theme_check_title"), tr("study_theme_check_desc"), Modifier.padding(bottom = 8.dp)) }
        parts(ThemeCheckKey.ALL, { it }) { key -> ThemeCheck(session.id, key, byKey[key], viewModel) }
    }
}

@Composable
private fun ThemeCheck(sessionId: String, key: String, existing: StudyThemeCheck?, viewModel: StudyViewModel) {
    val chapel = LocalChapel.current
    var on by remember(key, existing?.id, existing?.isChecked) { mutableStateOf(existing?.isChecked ?: false) }
    var note by rememberSaveable(existing?.id) { mutableStateOf(existing?.note.orEmpty()) }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.testTag("study_theme_check_$key")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LampRow(tr("theme_check_$key"), on, {
                on = it
                viewModel.saveThemeCheck(sessionId, key, it, note)
            }, Modifier.weight(1f).testTag("study_theme_check_box_$key"))
            TextButton({ open = !open }) { Text(tr(if (open) "common_close" else "study_theme_check_note")) }
        }
        val written = existing?.note.orEmpty()
        if (!open && written.isNotBlank()) Text(written, Modifier.padding(start = 38.dp, bottom = 8.dp), style = serif(15, chapel.soft, line = 1.65f))
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 38.dp, bottom = 12.dp)) {
                CarvedArea("", note, { note = it }, tag = "study_theme_check_note_$key", hint = tr("study_theme_check_note_hint"))
                Spacer(Modifier.height(10.dp))
                StoneButton(tr("common_save"), MaterialTheme.colorScheme.primary, true) {
                    viewModel.saveThemeCheck(sessionId, key, on, note)
                    open = false
                }
            }
        }
    }
}

// ---- 명제 -------------------------------------------------------------------

/** 명제에 적는 칸. 새로 쓸 때와 고칠 때 같은 칸을 쓴다. */
@Composable
private fun PropositionFields(
    draft: StudyProposition, markups: List<StudyMarkup>, divisions: List<StudyDivision>, tags: Boolean, statusTag: String, markTag: String, divisionTag: String,
    onChange: (StudyProposition) -> Unit
) {
    fun toggle(csv: String?, id: String) = LinkedIds.decode(csv).let { LinkedIds.encode(if (id in it) it - id else it + id) }
    Column {
        CarvedArea(tr("study_proposition_sentence"), draft.sentence, { onChange(draft.copy(sentence = it)) }, tag = if (tags) "study_proposition_sentence" else null, size = 19)
        Spacer(Modifier.height(14.dp))
        CarvedArea(tr("study_proposition_refs"), draft.supportingRefs, { onChange(draft.copy(supportingRefs = it)) }, tag = if (tags) "study_proposition_refs" else null, lines = 1)
        SmallLabel(tr("study_proposition_status"), Modifier.padding(top = 16.dp, bottom = 7.dp))
        Choice(PropositionStatus.ALL.map { it to tr("proposition_status_$it") }, draft.reviewStatus, MaterialTheme.colorScheme.primary, statusTag) { onChange(draft.copy(reviewStatus = it)) }
        if (markups.isNotEmpty()) {
            SmallLabel(tr("study_proposition_link_markups"), Modifier.padding(top = 16.dp, bottom = 4.dp))
            MarkupChips(markups, LinkedIds.decode(draft.linkedMarkupIds).toSet(), true, markTag) { onChange(draft.copy(linkedMarkupIds = toggle(draft.linkedMarkupIds, it))) }
        }
        if (divisions.isNotEmpty()) {
            SmallLabel(tr("study_proposition_link_divisions"), Modifier.padding(top = 14.dp, bottom = 4.dp))
            DivisionChips(divisions, LinkedIds.decode(draft.linkedDivisionIds).toSet(), true, divisionTag) { onChange(draft.copy(linkedDivisionIds = toggle(draft.linkedDivisionIds, it))) }
        }
    }
}

private val PropositionSaver = androidx.compose.runtime.saveable.listSaver<StudyProposition, String>(
    save = { listOf(it.id, it.sessionId, it.sentence, it.supportingRefs, it.reviewStatus, it.linkedMarkupIds.orEmpty(), it.linkedDivisionIds.orEmpty()) },
    restore = {
        StudyProposition(
            id = it[0], sessionId = it[1], sentence = it[2], supportingRefs = it[3], reviewStatus = it[4],
            linkedMarkupIds = it[5].ifEmpty { null }, linkedDivisionIds = it[6].ifEmpty { null }
        )
    }
)

/** 핵심주제를 참·거짓을 가릴 수 있는 문장으로 풀고, 본문의 근거를 잇는다. */
@Composable
internal fun PropositionPanel(session: StudySession, viewModel: StudyViewModel) {
    val propositions by viewModel.propositions.collectAsState()
    val markups by viewModel.markups.collectAsState()
    val divisions by viewModel.divisions.collectAsState()
    var draft by rememberSaveable(stateSaver = PropositionSaver) { mutableStateOf(StudyProposition(sessionId = session.id)) }
    var deleting by remember { mutableStateOf<StudyProposition?>(null) }

    StudyPanel {
        part("head") {
            PanelTitle(tr("study_proposition_title"), tr("study_proposition_desc"))
            Spacer(Modifier.height(20.dp))
            PropositionFields(draft, markups, divisions, true, "study_proposition_status", "study_prop_link_mk", "study_prop_link_div") { draft = it }
            Spacer(Modifier.height(18.dp))
            StoneButton(tr("study_proposition_add"), MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag("study_proposition_add")) {
                viewModel.addProposition(session.id, draft.sentence, draft.supportingRefs, draft.reviewStatus, draft.linkedMarkupIds, draft.linkedDivisionIds)
                // 문장이 비면 저장되지 않으니 고른 근거를 지우지 않는다.
                if (draft.sentence.isNotBlank()) draft = StudyProposition(sessionId = session.id)
            }
        }
        if (propositions.isEmpty()) part("none", top = 18.dp) { Quiet(tr("study_proposition_empty")) }
        parts(propositions, { it.id }, top = 28.dp) { p -> PropositionNote(p, markups, divisions, { viewModel.updateProposition(it) }) { deleting = p } }
    }
    deleting?.let { target ->
        DeleteDialog(tr("study_proposition_delete_title"), trf("study_proposition_delete_desc", target.sentence.take(40)), { deleting = null }) { viewModel.deleteProposition(target) }
    }
}

@Composable
private fun PropositionNote(p: StudyProposition, markups: List<StudyMarkup>, divisions: List<StudyDivision>, onUpdate: (StudyProposition) -> Unit, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(p.id, stateSaver = PropositionSaver) { mutableStateOf(p) }
    val marks = LinkedIds.decode(p.linkedMarkupIds).mapNotNull { id -> markups.firstOrNull { it.id == id } }
    val parts = LinkedIds.decode(p.linkedDivisionIds).mapNotNull { id -> divisions.firstOrNull { it.id == id } }

    Column(Modifier.testTag("study_proposition_card_${p.id}")) {
        if (editing) {
            PropositionFields(draft, markups, divisions, false, "study_proposition_status_edit", "study_prop_link_mk_edit", "study_prop_link_div_edit") { draft = it }
            EditButtons({
                onUpdate(
                    p.copy(
                        sentence = draft.sentence.trim(), supportingRefs = draft.supportingRefs.trim(), reviewStatus = draft.reviewStatus,
                        linkedMarkupIds = draft.linkedMarkupIds, linkedDivisionIds = draft.linkedDivisionIds
                    )
                )
                editing = false
            }) { editing = false; draft = p }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("proposition_status_${p.reviewStatus}"), Modifier.weight(1f),
                style = plain(13, if (p.reviewStatus == PropositionStatus.REVIEWED) light else chapel.soft, bold = true)
            )
            EditAction { draft = p; editing = true }
            DeleteAction(onClick = onDelete)
        }
        Text(p.sentence, style = serif(19, chapel.ink, bold = true, line = 1.6f))
        if (p.supportingRefs.isNotBlank()) Text(p.supportingRefs, Modifier.padding(top = 4.dp), style = serif(15, chapel.soft))
        marks.forEach { LinkedMark(it) }
        parts.forEach { d ->
            Text("${rangeText(d)}  ${d.title}", Modifier.padding(top = 8.dp).testTag("linked_division_chip_${d.id}"), style = serif(15, light, bold = true))
        }
    }
}
