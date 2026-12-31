package com.veritasbible.app.ui.screens

import com.veritasbible.app.R
import com.veritasbible.app.SystemBarIcons
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

/** 처음 만나는 화면: 장식 없는 나무 십자가와 벽에 비친 아침볕. 본문을 기기에 들여놓고 시작한다. */
@Composable
fun OnboardingScreen(viewModel: BibleViewModel, modifier: Modifier = Modifier) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val ready by viewModel.isBibleDownloaded.collectAsState()
    val downloading by viewModel.isDownloading.collectAsState()
    val preparing by viewModel.isPrepopulating.collectAsState()
    val progress by viewModel.downloadProgress.collectAsState()
    BackHandler(enabled = page > 0) { page-- }
    ChapelTheme(DayChapel, FirstGreen) {
        SystemBarIcons(dark = false)
        PlasterRoom(modifier.fillMaxSize()) {
            // 십자가는 위에, 글과 단추는 손이 닿는 아래에 둔다. 낮은 화면에서는 나란히 놓는다.
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val tall = maxHeight
                val low = tall < 560.dp && maxWidth > tall
                val picture = ImageBitmap.imageResource(R.drawable.cross)
                val label = tr("first_cross_a11y")
                val cross = @Composable { m: Modifier ->
                    Image(picture, label, m, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                }
                val words = @Composable { m: Modifier ->
                    Column(m.widthIn(max = 460.dp), verticalArrangement = Arrangement.Bottom) {
                        Crossfade(page, Modifier.fillMaxWidth(), tween(280), label = "onboarding") { at ->
                            Column {
                                Title(tr(if (at == 0) "first_title" else "first_private_title"))
                                Spacer(Modifier.height(12.dp))
                                Text(tr(if (at == 0) "first_desc" else "first_private_desc"), style = WholeWords.copy(fontFamily = Ui, fontSize = 16.sp, lineHeight = 26.sp, color = DayChapel.soft))
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                        if (page == 0) {
                            ChapelButton(tr("onb_next"), FirstGreen, true, Modifier.fillMaxWidth().testTag("onboarding_next_button")) { page = 1 }
                        } else if (ready && !preparing) {
                            ChapelButton(tr("onb_start"), FirstGreen, true, Modifier.fillMaxWidth().testTag("onboarding_complete_button")) { viewModel.completeOnboarding() }
                        } else if (preparing || downloading) {
                            PaneProgress(progress, trf("first_loading", (progress * 100).toInt()))
                        } else {
                            ChapelButton(tr("onb_data_card_title"), FirstGreen, true, Modifier.fillMaxWidth().testTag("onboarding_download_trigger")) { viewModel.downloadBibleData() }
                        }
                    }
                }
                val insets = WindowInsets.room
                if (low) Row(Modifier.fillMaxSize()) {
                    cross(Modifier.weight(1f).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(insets).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) { words(Modifier) }
                } else {
                    val shown = minOf(maxWidth, 620.dp)
                    // 글이 길거나 글자를 키우면 그림 위로 굴려 올린다.
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = tall),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        cross(Modifier.width(shown).height(minOf(tall * .62f, shown * 1.18f)))
                        words(Modifier.fillMaxWidth().windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(start = 28.dp, end = 28.dp, bottom = 28.dp))
                    }
                }
            }
        }
    }
}

private val FirstGreen = Color(0xFF2F5A40)

@Composable
private fun Title(text: String) = Text(
    text, modifier = Modifier.semantics { heading() },
    style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 43.sp, letterSpacing = (-.4).sp, color = DayChapel.ink)
)

/** 앱을 다시 켰을 때 본문을 여는 동안. */
@Composable
fun OpeningScreen(viewModel: BibleViewModel) {
    val progress by viewModel.downloadProgress.collectAsState()
    PlasterRoom(Modifier.fillMaxSize()) {
        // 보통은 곧바로 지나가므로, 처음 들여놓을 때만 진행을 보인다.
        if (progress > 0f && progress < 1f) Box(Modifier.align(Alignment.Center).widthIn(max = 320.dp).padding(32.dp)) {
            PaneProgress(progress, trf("first_loading", (progress * 100).toInt()))
        }
    }
}

/** 유리 스물네 칸이 하나씩 맑아지는 진행 막대. */
@Composable
fun PaneProgress(progress: Float, label: String, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val light = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val n = 24
            val w = size.width / n
            for (i in 0 until n) translate(i * w, 0f) { drawSmallPane(chapel, light, (progress * n - i).coerceIn(0f, 1f), Size(w + 1.dp.toPx(), size.height)) }
        }
        Spacer(Modifier.height(10.dp))
        Text(label, style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft))
    }
}
