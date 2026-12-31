package com.veritasbible.app.study.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.study.data.StudyApplication
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyInterpretation
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyObservation
import com.veritasbible.app.study.data.StudyOutlineNode
import com.veritasbible.app.study.data.StudyProposition
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.data.StudyStage
import com.veritasbible.app.study.data.StudyThemeCheck
import com.veritasbible.app.ui.chapel.BookWindow
import com.veritasbible.app.ui.chapel.ChapelWindow
import com.veritasbible.app.ui.chapel.GlassPicture
import com.veritasbible.app.ui.chapel.LancetShape
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.Ui
import com.veritasbible.app.ui.chapel.WholeWords
import com.veritasbible.app.ui.chapel.lancetPath
import com.veritasbible.app.ui.chapel.rememberGlass
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.tr

/** 연구의 아홉 단계. 차례와 저장 값([stage])은 처음 그대로다. */
internal enum class StudyStep(val stage: String) {
    OBSERVATION(StudyStage.OBSERVATION),
    MARKUP(StudyStage.STRUCTURE),
    DIVISION(StudyStage.DIVISION),
    INTERPRETATION(StudyStage.INTERPRETATION),
    THEME(StudyStage.THEME),
    PROPOSITION(StudyStage.PROPOSITION),
    OUTLINE(StudyStage.OUTLINE),
    APPLICATION(StudyStage.APPLICATION),
    REPORT(StudyStage.REPORT);

    val label: String get() = "stage_$stage"
    val tag: String get() = "study_tab_${name.lowercase()}"

    companion object {
        /** 화면이 따로 없는 옛 단계 값은 가장 가까운 단계로 연다. */
        fun of(stage: String): StudyStep = when (stage) {
            StudyStage.CHARACTERIZATION -> DIVISION
            else -> entries.firstOrNull { it.stage == stage } ?: OBSERVATION
        }
    }
}

/** 글이 적힌 단계. 여덟 단계가 모두 차면 보고서의 창에도 불이 든다. */
internal fun writtenSteps(
    session: StudySession, observations: List<StudyObservation>, markups: List<StudyMarkup>, divisions: List<StudyDivision>,
    interpretations: List<StudyInterpretation>, checks: List<StudyThemeCheck>, propositions: List<StudyProposition>,
    outline: List<StudyOutlineNode>, application: StudyApplication?
): Set<StudyStep> {
    val out = mutableSetOf<StudyStep>()
    if (observations.any { it.answer.isNotBlank() }) out += StudyStep.OBSERVATION
    if (markups.isNotEmpty()) out += StudyStep.MARKUP
    if (divisions.isNotEmpty()) out += StudyStep.DIVISION
    if (interpretations.isNotEmpty()) out += StudyStep.INTERPRETATION
    if (session.mainTheme.isNotBlank() || session.mainPropositionMemo.isNotBlank() || checks.any { it.isChecked || it.note.isNotBlank() }) out += StudyStep.THEME
    if (propositions.isNotEmpty()) out += StudyStep.PROPOSITION
    if (outline.isNotEmpty()) out += StudyStep.OUTLINE
    if (application != null && listOf(application.truthStatement, application.mirrorStatement, application.adjustmentStatement, application.actionPlan).any { it.isNotBlank() }) out += StudyStep.APPLICATION
    if (out.size == StudyStep.entries.size - 1) out += StudyStep.REPORT
    return out
}

/**
 * 아홉 단계 고르기. 그 책의 창 하나를 아홉 폭으로 나눠 벽에 세웠다.
 *
 * 글을 적은 단계의 폭에 불이 들고, 서 있는 단계에는 아치 모양 빛이 든다.
 * 아홉 폭이 다 켜지면 창 그림이 이어진다.
 */
@Composable
internal fun StudyArcade(window: BookWindow?, chapter: Int, current: StudyStep, written: Set<StudyStep>, onSelect: (StudyStep) -> Unit, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val glass = window?.let { rememberGlass(it.bookId).value }
    val english = isEnglishUi()
    val scroll = rememberScrollState()
    var viewport by remember { mutableIntStateOf(0) }
    val spots = remember { mutableStateMapOf<StudyStep, Pair<Int, Int>>() }
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val whole = maxWidth - 16.dp
        // 아홉 폭이 한눈에 들어오면 고르게 세우고, 좁으면 옆으로 민다.
        val even = whole / 9 >= if (english) 88.dp else 62.dp
        LaunchedEffect(current, viewport, spots.size) {
            val (x, w) = spots[current] ?: return@LaunchedEffect
            if (!even) scroll.animateScrollTo((x + w / 2 - viewport / 2).coerceAtLeast(0), tween(320))
        }
        val edge = with(density) { 22.dp.toPx() }
        Row(
            Modifier.fillMaxWidth().onSizeChanged { viewport = it.width }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // 더 있는 쪽 끝을 흐려서 옆으로 이어진다는 것을 보인다.
                    if (scroll.value > 0) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, edge), size = Size(edge, size.height), blendMode = BlendMode.DstIn)
                    if (scroll.value < scroll.maxValue) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - edge, size.width), Offset(size.width - edge, 0f), Size(edge, size.height), blendMode = BlendMode.DstIn)
                }
                .then(if (even) Modifier else Modifier.horizontalScroll(scroll))
                .padding(horizontal = 8.dp).selectableGroup()
        ) {
            StudyStep.entries.forEachIndexed { i, step ->
                val on = step == current
                val glow by animateFloatAsState(if (on) 1f else 0f, tween(320), label = "stage")
                val lit by animateFloatAsState(if (step in written) 1f else 0f, tween(900), label = "glass")
                val light = MaterialTheme.colorScheme.primary
                val state = tr(if (step in written) "study_stage_written" else "study_stage_blank")
                Column(
                    (if (even) Modifier.weight(1f) else Modifier.widthIn(min = 66.dp))
                        .onPlaced { spots[step] = it.positionInParent().x.toInt() to it.size.width }
                        .clip(LancetShape(.74f))
                        .selectable(on, role = Role.Tab) { onSelect(step) }
                        .semantics { stateDescription = state }
                        .testTag(step.tag)
                        .drawBehind {
                            if (glow <= 0f) return@drawBehind
                            val w = minOf(size.width, 74.dp.toPx())
                            translate((size.width - w) / 2, 0f) {
                                drawPath(lancetPath(Size(w, size.height), .74f), Brush.verticalGradient(listOf(light.copy(alpha = .08f * glow), light.copy(alpha = .38f * glow)), 0f, size.height))
                                drawRect(light.copy(alpha = glow), Offset(0f, size.height - 2.dp.toPx()), Size(w, 2.dp.toPx()))
                            }
                        }
                        .padding(start = 8.dp, end = 8.dp, top = 13.dp, bottom = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (window == null) Spacer(Modifier.size(34.dp, 48.dp))
                    else StepWindow(window, glass, chapter, i, Modifier.size(34.dp, 48.dp)) { lit }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr(step.label), maxLines = 1, softWrap = false,
                        style = WholeWords.copy(fontFamily = Ui, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, color = if (on) chapel.ink else chapel.soft)
                    )
                }
            }
        }
    }
}

/** 창 하나를 아홉 폭으로 나눈 것 가운데 [i] 번째 폭. [lit] 만큼 유리에 불이 든다. */
@Composable
internal fun StepWindow(window: BookWindow, glass: GlassPicture?, chapter: Int, i: Int, modifier: Modifier, lit: () -> Float) {
    val y = window.panes.getOrNull(chapter - 1)?.center?.y ?: .5f
    ChapelWindow(glass, window, null, { aspect -> slice(i, y, aspect) }, modifier, k = .86f, inset = 2f, reveal = lit, origin = Offset((i + .5f) / 9f, y))
}

/** 창 그림을 세로로 아홉 폭 나눴을 때 [i] 번째 폭. [y] 높이를 가운데 둔다. */
private fun slice(i: Int, y: Float, aspect: Float): Rect {
    val w = 1f / 9f
    val h = (w * aspect * 2f / 3f).coerceAtMost(1f)
    val top = (y - h / 2).coerceIn(0f, 1f - h)
    return Rect(i * w, top, (i + 1) * w, top + h)
}
