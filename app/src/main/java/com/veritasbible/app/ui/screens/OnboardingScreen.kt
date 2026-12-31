package com.veritasbible.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

/** 처음 만나는 화면: 불 켜진 장미창 아래에서 본문을 기기에 들여놓고 시작한다. */
@Composable
fun OnboardingScreen(viewModel: BibleViewModel, modifier: Modifier = Modifier) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val ready by viewModel.isBibleDownloaded.collectAsState()
    val downloading by viewModel.isDownloading.collectAsState()
    val preparing by viewModel.isPrepopulating.collectAsState()
    val progress by viewModel.downloadProgress.collectAsState()
    BackHandler(enabled = page > 0) { page-- }
    val gold = Color(0xFFE7BE62)
    ChapelTheme(NightChapel, gold) {
        StoneRoom(modifier.fillMaxSize()) {
            // 창은 위에, 글과 단추는 손이 닿는 아래에 둔다. 낮은 화면에서는 굴려 본다.
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
            ) {
                RoseWindow(emptyMap(), tr("rose_a11y_all"), Modifier.padding(top = 28.dp, bottom = 36.dp).widthIn(max = 460.dp).fillMaxWidth(), everything = true)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Crossfade(page, Modifier.widthIn(max = 460.dp).fillMaxWidth(), tween(280), label = "onboarding") { at ->
                    Column {
                        Title(tr(if (at == 0) "first_title" else "first_private_title"))
                        Spacer(Modifier.height(12.dp))
                        Text(tr(if (at == 0) "first_desc" else "first_private_desc"), style = WholeWords.copy(fontFamily = Ui, fontSize = 16.sp, lineHeight = 26.sp, color = NightChapel.soft))
                    }
                }
                Spacer(Modifier.height(28.dp))
                Column(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
                    if (page == 0) {
                        StoneButton(tr("onb_next"), gold, true, Modifier.fillMaxWidth().testTag("onboarding_next_button")) { page = 1 }
                    } else if (ready && !preparing) {
                        StoneButton(tr("onb_start"), gold, true, Modifier.fillMaxWidth().testTag("onboarding_complete_button")) { viewModel.completeOnboarding() }
                    } else if (preparing || downloading) {
                        GlassProgress(progress, trf("first_loading", (progress * 100).toInt()))
                    } else {
                        StoneButton(tr("onb_data_card_title"), gold, true, Modifier.fillMaxWidth().testTag("onboarding_download_trigger")) { viewModel.downloadBibleData() }
                    }
                }
                Spacer(Modifier.height(28.dp))
                }
            }
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(
    text, modifier = Modifier.semantics { heading() },
    style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 40.sp, letterSpacing = (-.4).sp, color = NightChapel.ink)
)

/** 앱을 다시 켰을 때 본문을 여는 동안. */
@Composable
fun OpeningScreen(viewModel: BibleViewModel) {
    val progress by viewModel.downloadProgress.collectAsState()
    StoneRoom(Modifier.fillMaxSize()) {
        // 보통은 곧바로 지나가므로, 처음 들여놓을 때만 진행을 보인다.
        if (progress > 0f && progress < 1f) Box(Modifier.align(Alignment.Center).widthIn(max = 320.dp).padding(32.dp)) {
            GlassProgress(progress, trf("first_loading", (progress * 100).toInt()))
        }
    }
}

/** 유리 스물네 칸이 하나씩 켜지는 진행 막대. */
@Composable
fun GlassProgress(progress: Float, label: String, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val windows = rememberWindows()
    val colors = remember(windows) { windows.values.map { it.accent } }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            val n = 24
            val w = size.width / n
            for (i in 0 until n) {
                val on = (progress * n - i).coerceIn(0f, 1f)
                val c = if (colors.isEmpty()) chapel.soft else colors[(i * 7) % colors.size]
                drawRect(Color(0xFF16203F), Offset(i * w + 1.dp.toPx(), 0f), Size(w - 2.dp.toPx(), size.height))
                if (on > 0f) drawRect(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(c, Color.White, .45f), c)), Offset(i * w + 1.dp.toPx(), 0f), Size(w - 2.dp.toPx(), size.height), alpha = on)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(label, style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft))
    }
}
