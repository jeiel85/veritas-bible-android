package com.veritasbible.app.study.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.LinkType
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.LocalAppLanguage
import com.veritasbible.app.ui.chapel.BookWindow
import com.veritasbible.app.ui.chapel.ChapelTheme
import com.veritasbible.app.ui.chapel.ChapelWindow
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.PaneWindow
import com.veritasbible.app.ui.chapel.blurredLight
import com.veritasbible.app.ui.chapel.drawSpill
import com.veritasbible.app.ui.chapel.paneCamera
import com.veritasbible.app.ui.chapel.rememberGlass
import com.veritasbible.app.ui.chapel.rememberSunSlant
import com.veritasbible.app.ui.chapel.rememberWindows
import com.veritasbible.app.ui.chapel.wholeCamera
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

/** 이보다 넓으면 본문과 단계를 나란히 놓는다. */
private val WideFrom = 840.dp

/** 연구 하나: 위(왼쪽)에는 본문, 아래(오른쪽)에는 아홉 단계. 벽의 빛은 그 책의 창에서 온다. */
@Composable
fun StudyDetailScreen(bibleViewModel: BibleViewModel, studyViewModel: StudyViewModel, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val session by studyViewModel.selectedSession.collectAsState()
    val fontSize by bibleViewModel.readerFontSize.collectAsState()
    val chapel = LocalChapel.current
    val window = session?.let { rememberWindows()[it.bookId] }
    ChapelTheme(chapel, window?.accent ?: chapel.soft) {
        Box(modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            val current = session
            if (current == null) Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Quiet(tr("study_loading"), Modifier.padding(start = 4.dp))
            } else key(current.id) { StudyRoom(current, window, fontSize, studyViewModel, onBack) }
            StudyNotice(studyViewModel, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 20.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyRoom(session: StudySession, window: BookWindow?, fontSize: Int, viewModel: StudyViewModel, onBack: () -> Unit) {
    val verses by viewModel.sessionVerses.collectAsState()
    val markups by viewModel.markups.collectAsState()
    val links by viewModel.markupLinks.collectAsState()
    val observations by viewModel.observations.collectAsState()
    val divisions by viewModel.divisions.collectAsState()
    val interpretations by viewModel.interpretations.collectAsState()
    val checks by viewModel.themeChecks.collectAsState()
    val propositions by viewModel.propositions.collectAsState()
    val outline by viewModel.outlineNodes.collectAsState()
    val application by viewModel.applicationNote.collectAsState()
    val written = remember(session, observations, markups, divisions, interpretations, checks, propositions, outline, application) {
        writtenSteps(session, observations, markups, divisions, interpretations, checks, propositions, outline, application)
    }
    // 처음에는 마지막으로 서 있던 단계에서 연다.
    var picked by rememberSaveable { mutableStateOf(StudyStep.of(session.currentStage).name) }
    val step = StudyStep.valueOf(picked)
    val passage = remember { PassageState() }
    val range = formatRange(session, LocalAppLanguage.current)
    val panels = rememberSaveableStateHolder()
    // 자판이 뜨고 지면 본문이 다른 자리에 다시 놓인다. 읽던 절은 여기서 붙들고 있는다.
    val reading = rememberLazyListState()
    var erasing by remember { mutableStateOf<StudyMarkup?>(null) }

    val text: @Composable (Modifier, Dp) -> Unit = { m, top ->
        PassageText(
            verses, markups, links, passage, fontSize, reading, top = top, modifier = m,
            onMark = { word ->
                // 메모를 적었거나 다른 말과 이은 표시는 손끝 한 번에 지우지 않고 묻는다.
                val known = markups.firstOrNull { it.id == word.markupId }
                if (known != null && (!known.memo.isNullOrBlank() || links.any { it.fromMarkupId == known.id || it.toMarkupId == known.id })) erasing = known
                else viewModel.toggleTokenMarkup(session.id, word.verse, word.start, word.end, word.text, MarkType.KEYWORD, word.markupId)
            },
            // 먼저 누른 말이 주어, 나중에 누른 말이 동사다.
            onConnect = { a, b ->
                viewModel.connectTokens(session.id, LinkType.SUBJECT_VERB, a.verse, a.start, a.end, a.text, a.markupId, b.verse, b.start, b.end, b.text, b.markupId)
            }
        )
    }
    val arcade: @Composable () -> Unit = {
        StudyArcade(window, session.startChapter, step, written, onSelect = {
            picked = it.name
            viewModel.updateSessionMeta(session.id, currentStage = it.stage)
        }, Modifier.padding(top = 10.dp))
        Groove()
    }
    // 화면 폭에 따라 패널을 부르는 자리가 둘로 갈린다. 자리가 달라도 같은 것으로 이어져야 돌렸을 때 쓰던 글이 남는다.
    val panel = remember { movableContentOf<Modifier, StudyStep, StudySession, List<BibleVerse>> { m, now, study, passageVerses ->
        Crossfade(now, m, tween(220), label = "stage") { s ->
            // 단계를 옮겨 다녀도 쓰던 글이 남는다.
            panels.SaveableStateProvider(s.name) {
                when (s) {
                    StudyStep.OBSERVATION -> ObservationPanel(study, viewModel)
                    StudyStep.MARKUP -> MarkupPanel(study, passageVerses, viewModel)
                    StudyStep.DIVISION -> DivisionPanel(study, passageVerses, viewModel)
                    StudyStep.INTERPRETATION -> InterpretationPanel(study, viewModel)
                    StudyStep.THEME -> ThemePanel(study, viewModel)
                    StudyStep.PROPOSITION -> PropositionPanel(study, viewModel)
                    StudyStep.OUTLINE -> OutlinePanel(study, viewModel)
                    StudyStep.APPLICATION -> ApplicationPanel(study, viewModel)
                    StudyStep.REPORT -> ReportPanel(study, viewModel)
                }
            }
        }
    } }
    erasing?.let { target ->
        DeleteDialog(tr("study_markup_delete_title"), trf("study_markup_delete_desc", target.selectedText), { erasing = null }) { viewModel.deleteMarkup(target) }
    }
    // 자판이 올라오면 쓰는 칸에 자리를 내준다.
    val typing = WindowInsets.isImeVisible

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxHeight
        if (maxWidth >= WideFrom) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(.47f).fillMaxHeight()) {
                if (typing || full < 560.dp || window == null) {
                    CompactHead(session, range, window, onBack)
                    text(Modifier.weight(1f).fillMaxWidth(), 12.dp)
                } else HungWindow(session, range, window, minOf(212.dp, full * .27f), onBack) { text(Modifier.fillMaxSize(), 22.dp) }
                if (!typing) PassageShelf(passage, markups, range, null)
            }
            Pillar()
            Column(Modifier.weight(.53f).fillMaxHeight()) {
                arcade()
                panel(Modifier.weight(1f).fillMaxWidth(), step, session, verses)
            }
        } else Column(Modifier.fillMaxSize()) {
            var share by rememberSaveable { mutableFloatStateOf(.5f) }
            var folded by rememberSaveable { mutableStateOf(false) }
            var dragging by remember { mutableStateOf(false) }
            val pixels = with(LocalDensity.current) { full.toPx() }
            // 본문과 선반을 합친 몫에서 선반의 높이를 뺀 것이 본문이다.
            val height by animateDpAsState(
                if (folded || typing) 0.dp else (full * share - 104.dp).coerceAtLeast(0.dp),
                if (dragging) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "passage"
            )
            CompactHead(session, range, window, onBack)
            text(Modifier.fillMaxWidth().height(height), 10.dp)
            if (!typing) PassageShelf(
                passage, markups, range,
                PassageFold(
                    folded, onToggle = { folded = !folded },
                    onDrag = { dy ->
                        dragging = true
                        share = ((if (folded) .14f else share) + dy / pixels).coerceIn(.10f, .78f)
                        folded = false
                    },
                    onDragEnd = {
                        dragging = false
                        if (share < .24f) { folded = true; share = .5f }
                    }
                )
            )
            arcade()
            panel(Modifier.weight(1f).fillMaxWidth(), step, session, verses)
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) = IconButton(onBack, Modifier.padding(start = 4.dp).testTag("study_back")) {
    Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("study_back"), tint = LocalChapel.current.soft)
}

/** 좁은 화면의 위 막대: 뒤로, 제목, 범위, 그 장의 작은 창. */
@Composable
private fun CompactHead(session: StudySession, range: String, window: BookWindow?, onBack: () -> Unit) {
    val chapel = LocalChapel.current
    val glow = window?.glow ?: Color.Transparent
    Row(
        Modifier.fillMaxWidth().height(72.dp).drawBehind {
            // 작은 창에서 벽으로 번진 빛
            val at = Offset(size.width - 42.dp.toPx(), size.height * .6f)
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = if (chapel.dark) .22f else .30f), Color.Transparent), at, 190.dp.toPx()), 190.dp.toPx(), at)
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackButton(onBack)
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Text(session.title, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = serif(19, chapel.ink, bold = true, line = 1.4f))
            Text(range, maxLines = 1, style = plain(13, MaterialTheme.colorScheme.primary, bold = true))
        }
        PaneWindow(session.bookId, session.startChapter, Modifier.padding(start = 12.dp, end = 24.dp).size(36.dp, 58.dp))
    }
}

/** 넓은 화면의 왼쪽 벽: 창이 걸려 있고, 그 빛이 아래 본문 위로 떨어진다. */
@Composable
private fun ColumnScope.HungWindow(session: StudySession, range: String, window: BookWindow, height: Dp, onBack: () -> Unit, passage: @Composable () -> Unit) {
    val chapel = LocalChapel.current
    val glass by rememberGlass(window.bookId)
    val pane = window.panes.getOrNull(session.startChapter - 1)
    val width = height * .64f
    val aspect = height / width
    val camera = { a: Float -> if (pane == null) wholeCamera(a) else paneCamera(pane, a) }
    val mask = remember(glass) { glass?.mask { if (it == session.startChapter) 1f else .66f } }
    val light = remember(glass, chapel.dark) { glass?.let { blurredLight(it, camera(aspect), chapel.dark) } }
    val dawn = remember { Animatable(0f) }
    LaunchedEffect(glass != null) { if (glass != null) dawn.animateTo(1f, tween(1300)) }
    val slant = rememberSunSlant()
    Column(
        Modifier.weight(1f).fillMaxWidth().drawBehind {
            if (light != null) drawSpill(chapel, light, Offset(66.dp.toPx(), (12.dp + height).toPx()), width.toPx() * .92f, 330.dp.toPx(), slant * .6f, .62f * dawn.value)
        }
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            BackButton(onBack)
            ChapelWindow(
                glass, window, mask, camera, Modifier.padding(start = 6.dp).size(width, height), k = .84f, inset = 7f,
                reveal = { dawn.value }, origin = pane?.center ?: Offset(.5f, .5f)
            )
            Column(Modifier.weight(1f).height(height).padding(start = 22.dp, end = 24.dp), verticalArrangement = Arrangement.Bottom) {
                Text(range, style = plain(14, MaterialTheme.colorScheme.primary, bold = true))
                Text(session.title, Modifier.semantics { heading() }, maxLines = 3, overflow = TextOverflow.Ellipsis, style = headline(27, chapel.ink, 1.36f))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { passage() }
    }
}

/** 두 벽 사이의 세로 홈. */
@Composable
private fun Pillar() {
    val chapel = LocalChapel.current
    Canvas(Modifier.fillMaxHeight().width(3.dp)) {
        drawRect(Color.Black.copy(alpha = if (chapel.dark) .62f else .24f), size = Size(1.6.dp.toPx(), size.height))
        drawRect(Color.White.copy(alpha = if (chapel.dark) .10f else .80f), Offset(1.6.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
    }
}
