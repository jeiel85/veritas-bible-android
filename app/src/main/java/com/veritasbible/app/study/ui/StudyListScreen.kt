package com.veritasbible.app.study.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.LocalAppLanguage
import com.veritasbible.app.ui.chapel.BookWindow
import com.veritasbible.app.ui.chapel.LocalChapel
import com.veritasbible.app.ui.chapel.PaneWindow
import com.veritasbible.app.ui.chapel.RoomTitle
import com.veritasbible.app.ui.chapel.blurredLight
import com.veritasbible.app.ui.chapel.cameraFor
import com.veritasbible.app.ui.chapel.drawSpill
import com.veritasbible.app.ui.chapel.legible
import com.veritasbible.app.ui.chapel.rememberGlass
import com.veritasbible.app.ui.chapel.rememberSunSlant
import com.veritasbible.app.ui.chapel.rememberWindows
import com.veritasbible.app.ui.isEnglishUi
import com.veritasbible.app.ui.screens.Said
import com.veritasbible.app.ui.screens.StoneButton
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf
import com.veritasbible.app.util.LanguageManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** 연구 목록: 마지막에 쓰던 연구가 맨 앞에 크게 걸리고, 나머지는 작은 창으로 이어진다. */
@Composable
fun StudyListScreen(
    bibleViewModel: BibleViewModel, studyViewModel: StudyViewModel, modifier: Modifier = Modifier,
    onOpenSession: (String) -> Unit, onStartNewFromReader: () -> Unit
) {
    val sessions by studyViewModel.sessions.collectAsState()
    val written by studyViewModel.writtenSteps.collectAsState()
    val windows = rememberWindows()
    val accent = MaterialTheme.colorScheme.primary
    // 지우면 되돌릴 수 없어서 한 번 묻는다.
    var deleting by remember { mutableStateOf<StudySession?>(null) }

    Box(modifier.fillMaxSize().statusBarsPadding()) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val two = maxWidth >= 840.dp && sessions.size > 1
            Column(Modifier.widthIn(max = if (two) 1080.dp else 720.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoomTitle(tr("study_title"), Modifier.weight(1f))
                    if (sessions.isNotEmpty()) StoneButton(tr("study_create_from_reader"), accent, true, Modifier.testTag("study_create_fab"), onClick = onStartNewFromReader)
                }
                if (sessions.isEmpty()) {
                    val book by bibleViewModel.currentBook.collectAsState()
                    val chapter by bibleViewModel.currentChapter.collectAsState()
                    val catalog by bibleViewModel.bookCatalog.collectAsState()
                    NoStudies(windows[catalog.firstOrNull { it.ko == book }?.bookId], chapter, onStartNewFromReader)
                }
                else LazyVerticalGrid(
                    GridCells.Fixed(if (two) 2 else 1), Modifier.fillMaxSize().testTag("study_list"),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)
                ) {
                    item("latest", span = { GridItemSpan(maxLineSpan) }) {
                        val s = sessions.first()
                        Latest(s, windows[s.bookId], written[s.id].orEmpty(), { onOpenSession(s.id) }) { deleting = s }
                    }
                    items(sessions.drop(1), key = { it.id }) { s ->
                        StudyRow(s, windows[s.bookId], written[s.id].orEmpty(), Modifier.animateItem(), { onOpenSession(s.id) }) { deleting = s }
                    }
                }
            }
        }
        StudyNotice(studyViewModel, Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 16.dp))
    }
    deleting?.let { target ->
        DeleteDialog(tr("study_delete_confirm_title"), trf("study_delete_confirm_desc", target.title), { deleting = null }) { studyViewModel.deleteSession(target.id) }
    }
}

/** 마지막에 쓰던 연구. 그 장의 창이 크게 걸리고 빛이 아래로 떨어진다. */
@Composable
private fun Latest(session: StudySession, window: BookWindow?, written: Set<StudyStep>, onOpen: () -> Unit, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    val glass by rememberGlass(session.bookId, thumb = true)
    val pane = window?.panes?.getOrNull(session.startChapter - 1)
    val light = remember(glass, pane, chapel.dark) { glass?.let { g -> pane?.let { blurredLight(g, cameraFor(it.bounds.center, .5f, 1.6f), chapel.dark) } } }
    val slant = rememberSunSlant()
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = tr("study_open"), onClick = onOpen).testTag("study_session_card_${session.id}")
                .drawBehind { if (light != null) drawSpill(chapel, light, Offset(5.dp.toPx(), 208.dp.toPx()), 108.dp.toPx(), 84.dp.toPx(), slant * .7f, .85f) }
                .padding(top = 14.dp, bottom = 62.dp)
        ) {
            PaneWindow(session.bookId, session.startChapter, Modifier.size(118.dp, 194.dp))
            Column(Modifier.weight(1f).padding(start = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatRange(session, LocalAppLanguage.current), Modifier.weight(1f), style = plain(14, window?.let { chapel.legible(it.accent) } ?: chapel.soft, bold = true))
                    DeleteAction(Modifier.testTag("study_session_delete_${session.id}"), onDelete)
                }
                Text(session.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = headline(25, chapel.ink, 1.38f))
                NineLights(written, window, Modifier.padding(top = 14.dp))
                Whereabouts(session, Modifier.padding(top = 10.dp))
                if (session.mainTheme.isNotBlank()) Text(session.mainTheme, Modifier.padding(top = 12.dp), maxLines = 4, overflow = TextOverflow.Ellipsis, style = serif(17, chapel.ink, line = 1.65f))
            }
        }
        Groove()
    }
}

@Composable
private fun StudyRow(session: StudySession, window: BookWindow?, written: Set<StudyStep>, modifier: Modifier, onOpen: () -> Unit, onDelete: () -> Unit) {
    val chapel = LocalChapel.current
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = tr("study_open"), onClick = onOpen).testTag("study_session_card_${session.id}").padding(vertical = 18.dp)
    ) {
        PaneWindow(session.bookId, session.startChapter, Modifier.size(56.dp, 90.dp))
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Text(formatRange(session, LocalAppLanguage.current), style = plain(13, window?.let { chapel.legible(it.accent) } ?: chapel.soft, bold = true))
            Text(session.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = headline(18, chapel.ink, 1.45f))
            NineLights(written, window, Modifier.padding(top = 9.dp))
            Whereabouts(session, Modifier.padding(top = 7.dp))
            if (session.mainTheme.isNotBlank()) Text(session.mainTheme, Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = serif(15, chapel.soft, line = 1.65f))
        }
        DeleteAction(Modifier.testTag("study_session_delete_${session.id}"), onDelete)
    }
}

/** 마지막으로 서 있던 단계와 고친 날. */
@Composable
private fun Whereabouts(session: StudySession, modifier: Modifier) {
    val chapel = LocalChapel.current
    val pattern = tr("notes_date_pattern")
    val locale = if (isEnglishUi()) Locale.ENGLISH else Locale.KOREAN
    val day = remember(session.updatedAt, pattern) { SimpleDateFormat(pattern, locale).format(Date(session.updatedAt)) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(trf("study_now_at", tr(StudyStep.of(session.currentStage).label)), style = plain(13, chapel.soft))
        Text(day, style = plain(13, chapel.faint))
    }
}

/** 연구가 없을 때: 읽던 책의 창을 아홉 폭으로 나눠 세우고, 등불 하나가 그 뒤를 천천히 지나간다. */
@Composable
private fun NoStudies(window: BookWindow?, chapter: Int, onStart: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val lamp by rememberInfiniteTransition(label = "lamp").animateFloat(-1.5f, 9.5f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "walk")
    Column(Modifier.padding(horizontal = 24.dp)) {
        if (window != null) {
            val glass by rememberGlass(window.bookId)
            Row(Modifier.padding(top = 26.dp, bottom = 16.dp).widthIn(max = 520.dp).fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in StudyStep.entries.indices) StepWindow(window, glass, chapter, i, Modifier.weight(1f).fillMaxHeight()) { (1f - abs(i - lamp) / 2.4f).coerceIn(0f, 1f) }
            }
        }
        Said(tr("study_empty_title"), tr("study_empty_desc"), Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
        StoneButton(tr("study_create_from_reader"), accent, true, Modifier.testTag("study_create_fab"), onClick = onStart)
    }
}

internal fun formatRange(session: StudySession, appLanguage: String = "KO"): String {
    val book = if (LanguageManager.isEnglish(appLanguage)) session.bookEn else session.book
    val start = "$book ${session.startChapter}:${session.startVerse}"
    return start + when {
        session.startChapter != session.endChapter -> " – ${session.endChapter}:${session.endVerse}"
        session.startVerse != session.endVerse -> "–${session.endVerse}"
        else -> ""
    }
}
