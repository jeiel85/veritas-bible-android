package com.veritasbible.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.veritasbible.app.study.ui.StudyCreateDialog
import com.veritasbible.app.study.ui.StudyDetailScreen
import com.veritasbible.app.study.ui.StudyListScreen
import com.veritasbible.app.study.ui.StudyViewModel
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.LocalAppLanguage
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.screens.*
import com.veritasbible.app.util.LanguageManager

enum class MainTab(val glyph: Glyph, val tag: String) {
    READER(Glyph.READ, "tab_reader"),
    SEARCH(Glyph.SEARCH, "tab_search"),
    STUDY(Glyph.STUDY, "tab_study"),
    DASHBOARD(Glyph.ROSE, "tab_dashboard"),
    NOTES(Glyph.NOTES, "tab_notes"),
    SETTINGS(Glyph.SETTINGS, "tab_settings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Enable complete visual notch edge-to-edge drawing compliance
        enableEdgeToEdge()

        setContent {
            val viewModel: BibleViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsState()
            val useDarkTheme = when (themeMode) {
                "LIGHT" -> false
                "DARK" -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            val appLanguage by viewModel.appLanguage.collectAsState()
            val bookId by viewModel.currentBookId.collectAsState()
            val chapel = if (useDarkTheme) NightChapel else DayChapel
            ChapelTheme(chapel, rememberWindows()[bookId]?.accent ?: chapel.soft) {
                CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
                    val isOnboardingCompleted by viewModel.isOnboardingCompleted.collectAsState()
                    if (!isOnboardingCompleted) {
                        OnboardingScreen(viewModel = viewModel)
                    } else {
                        VeritasApp(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
fun VeritasApp(viewModel: BibleViewModel) {
    // 화면 회전·프로세스 복원 뒤에도 보던 탭을 유지한다.
    var currentTab by rememberSaveable { mutableStateOf(MainTab.READER) }
    val studyViewModel: StudyViewModel = viewModel(factory = StudyViewModel.Factory)
    val isPrepopulating by viewModel.isPrepopulating.collectAsState()

    // 연구 모듈 네비게이션 상태: 세션 ID가 설정되면 상세 화면을 띄운다.
    var openSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    // 리더에서 선택한 연구 시작 범위. null 이면 다이얼로그가 챕터 전체로 fallback.
    var pendingStudyRange by rememberSaveable(stateSaver = com.veritasbible.app.ui.screens.ReaderStudyRange.Saver) { mutableStateOf<com.veritasbible.app.ui.screens.ReaderStudyRange?>(null) }
    // 다른 탭이나 연구에 다녀와도 읽던 자리와 찾던 말이 남는다.
    val rooms = rememberSaveableStateHolder()

    // 뒤로가기: 각 화면 뎁스를 한 단계씩 거슬러 올라간다. 리더 탭에서만 기본 동작(앱 종료)이 일어난다.
    // 다이얼로그·드롭다운은 Compose가 자체적으로 back 을 dismiss 로 처리하므로 여기서 다루지 않는다.
    // 1) 연구 상세 화면 → 연구 목록 (바텀 네비 복귀)
    BackHandler(enabled = openSessionId != null) {
        openSessionId = null
        studyViewModel.selectSession(null)
    }
    // 2) 리더가 아닌 탭 → 리더 탭
    BackHandler(enabled = openSessionId == null && currentTab != MainTab.READER) {
        currentTab = MainTab.READER
    }

    var chromeVisible by remember { mutableStateOf(true) }
    val readerTheme by viewModel.readerTheme.collectAsState()
    val bookId by viewModel.currentBookId.collectAsState()
    val accent = rememberWindows()[bookId]?.accent
    val inReader = currentTab == MainTab.READER && openSessionId == null
    val room = if (inReader) chapelFor(readerTheme) else LocalChapel.current
    SystemBarIcons(dark = room.dark)

    when {
        isPrepopulating -> OpeningScreen(viewModel)
        openSessionId != null -> {
            LaunchedEffect(openSessionId) { studyViewModel.selectSession(openSessionId) }
            StoneRoom(Modifier.fillMaxSize()) {
                StudyDetailScreen(
                    bibleViewModel = viewModel,
                    studyViewModel = studyViewModel,
                    modifier = Modifier.navigationBarsPadding(),
                    onBack = {
                        openSessionId = null
                        studyViewModel.selectSession(null)
                    }
                )
            }
        }
        else -> Box(Modifier.fillMaxSize()) {
            Crossfade(targetState = currentTab, animationSpec = tween(220), label = "ScreenSwitchFade") { tab ->
                // 읽기 화면은 막대 밑까지 돌벽이 이어지고, 나머지는 막대만큼 비운다.
                val above = Modifier.navigationBarsPadding().padding(bottom = NavHeight)
                rooms.SaveableStateProvider(tab.name) { if (tab == MainTab.READER) BibleReaderScreen(
                    viewModel = viewModel,
                    onNavigateToNotes = { currentTab = MainTab.NOTES },
                    onStartStudy = { range ->
                        pendingStudyRange = range
                        showCreateDialog = true
                    },
                    onChromeVisible = { chromeVisible = it }
                ) else StoneRoom(Modifier.fillMaxSize()) {
                    when (tab) {
                        MainTab.SEARCH -> SearchScreen(viewModel, above, onNavigateToReader = { currentTab = MainTab.READER })
                        MainTab.STUDY -> StudyListScreen(
                            bibleViewModel = viewModel,
                            studyViewModel = studyViewModel,
                            modifier = above,
                            onOpenSession = { id -> openSessionId = id },
                            onStartNewFromReader = {
                                currentTab = MainTab.READER
                                pendingStudyRange = null
                                showCreateDialog = true
                            }
                        )
                        MainTab.DASHBOARD -> DashboardScreen(viewModel, above)
                        MainTab.NOTES -> NotesScreen(viewModel, above, onNavigateToReader = { currentTab = MainTab.READER })
                        MainTab.SETTINGS -> SettingsScreen(viewModel, above)
                        MainTab.READER -> Unit
                    }
                } }
            }
            AnimatedVisibility(
                visible = !inReader || chromeVisible,
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ChapelNav(room, accent ?: room.soft, currentTab) { currentTab = it }
            }
            OperationsNotice(viewModel, Modifier.align(Alignment.BottomCenter))
        }
    }

    if (showCreateDialog && openSessionId == null) {
        // 읽던 벽의 색을 그대로 입는다.
        ChapelTheme(room, accent ?: room.soft) {
            StudyCreateDialog(
                bibleViewModel = viewModel,
                studyViewModel = studyViewModel,
                initialRange = pendingStudyRange,
                onDismiss = {
                    showCreateDialog = false
                    pendingStudyRange = null
                },
                onCreated = { newId ->
                    showCreateDialog = false
                    pendingStudyRange = null
                    openSessionId = newId
                }
            )
        }
    }
}

internal val NavHeight = 64.dp

/** 아래 막대. 고른 칸에는 지금 읽는 책의 빛이 아치 모양으로 든다. */
@Composable
private fun ChapelNav(room: Chapel, accent: Color, current: MainTab, onSelect: (MainTab) -> Unit) {
    val stone = rememberStone()
    val light = room.legible(accent)
    val language = LocalAppLanguage.current
    Column(
        Modifier.fillMaxWidth().testTag("app_navigation_bar").stoneWall(room, stone).drawBehind {
            // 벽에서 튀어나온 돌 선반
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (room.dark) .09f else .55f), Color.Transparent), 0f, 10.dp.toPx()))
            drawRect(Color.Black.copy(alpha = if (room.dark) .5f else .16f), size = Size(size.width, 1.dp.toPx()))
        }.navigationBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().height(NavHeight), horizontalArrangement = Arrangement.Center) {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 4.dp)) {
                MainTab.entries.forEach { tab ->
                    val on = tab == current
                    val glow by animateFloatAsState(if (on) 1f else 0f, tween(320), label = "tab")
                    val title = LanguageManager.getTranslation(tab.tag, language)
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .selectable(on, role = Role.Tab) { onSelect(tab) }
                            .drawBehind {
                                if (glow > 0f) {
                                    val w = 46.dp.toPx()
                                    val h = size.height - 3.dp.toPx()
                                    translate((size.width - w) / 2, 3.dp.toPx()) {
                                        drawPath(lancetPath(Size(w, h), .8f), Brush.verticalGradient(listOf(light.copy(alpha = .10f * glow), light.copy(alpha = .36f * glow)), 0f, h))
                                    }
                                }
                            }
                            .testTag(tab.tag),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        ChapelGlyph(tab.glyph, if (on) room.ink else room.soft, filled = on, size = 23.dp)
                        Spacer(Modifier.height(3.dp))
                        Text(title, maxLines = 1, style = WholeWords.copy(fontFamily = Ui, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 11.sp, lineHeight = 14.sp, color = if (on) room.ink else room.soft))
                    }
                }
            }
        }
    }
}

/** 위아래 시스템 막대의 글자색을 벽의 밝기에 맞춘다. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

/** 저장했어요 같은 짧은 알림. 어느 화면에서 한 일이든 여기서 한 번만 보인다. */
@Composable
private fun OperationsNotice(viewModel: BibleViewModel, modifier: Modifier) {
    val message by viewModel.operationsMessage.collectAsState()
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        shown = m
        kotlinx.coroutines.delay(2800)
        viewModel.setOperationsMessage(null)
    }
    val chapel = LocalChapel.current
    AnimatedVisibility(message != null, modifier.navigationBarsPadding().padding(bottom = NavHeight + 16.dp, start = 24.dp, end = 24.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Text(
            shown, style = MaterialTheme.typography.bodyMedium, color = chapel.stone,
            modifier = Modifier.background(chapel.ink, RoundedCornerShape(3.dp)).padding(horizontal = 18.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}
