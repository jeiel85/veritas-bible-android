package com.veritasbible.app.ui.chapel

import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.veritasbible.app.R

/** 본문과 표제에 쓰는 부리 글꼴(Noto Serif KR, OFL). */
val Scripture = FontFamily(
    Font(R.font.scripture, FontWeight.Normal),
    Font(R.font.scripture_bold, FontWeight.SemiBold)
)

/** 큰 숫자와 책 이름에만 쓰는 가는 부리 글꼴. 담긴 글자가 적으니 다른 글에는 쓰지 않는다. */
val TitleLight = FontFamily(Font(R.font.title_light, FontWeight.ExtraLight))

/** 단추·안내 같은 작은 글(Pretendard, OFL). */
@OptIn(ExperimentalTextApi::class)
val Ui = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(R.font.ui, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    }
)

/**
 * 예배당 한 곳의 빛깔. 벽은 돌이고, 색은 창에서만 들어온다.
 * [dark] 이면 어두운 방에 빛이 더해지고, 아니면 밝은 돌에 빛깔이 스민다.
 */
@Immutable
data class Chapel(
    val name: String,
    val dark: Boolean,
    val stone: Color,
    val raised: Color,
    val ink: Color,
    val soft: Color,
    val faint: Color,
    val lead: Color
)

/** 밤: 짙은 남색 돌. */
val NightChapel = Chapel(
    "COSMIC_NIGHT", true,
    stone = Color(0xFF0B0E19), raised = Color(0xFF171C2E),
    ink = Color(0xFFEFEADF), soft = Color(0xFFB3B2B6), faint = Color(0xFF858896), lead = Color(0xFF05060B)
)

/** 해질녘: 볕을 받은 사암. */
val DuskChapel = Chapel(
    "SEPIA", false,
    stone = Color(0xFFE5CFA9), raised = Color(0xFFF0DFC1),
    ink = Color(0xFF2E1D0E), soft = Color(0xFF634B33), faint = Color(0xFF69523A), lead = Color(0xFF241A12)
)

/** 낮: 흰 석회암. */
val DayChapel = Chapel(
    "LIGHT", false,
    stone = Color(0xFFE4E4E3), raised = Color(0xFFF3F3F2),
    ink = Color(0xFF17191F), soft = Color(0xFF4D505A), faint = Color(0xFF5F636D), lead = Color(0xFF15161A)
)

fun chapelFor(readerTheme: String): Chapel = when (readerTheme) {
    DayChapel.name -> DayChapel
    DuskChapel.name -> DuskChapel
    else -> NightChapel
}

val LocalChapel = staticCompositionLocalOf { NightChapel }

/** 창에서 온 색을 이 돌 위에서 읽히는 글자색으로 바꾼다(대비 4.5 이상). */
fun Chapel.legible(color: Color, contrast: Float = 4.5f): Color {
    val target = if (dark) Color.White else Color.Black
    var c = color
    var step = 0
    while (contrastOf(c, stone) < contrast && step < 20) {
        step++
        c = lerp(color, target, step / 20f)
    }
    return c
}

fun contrastOf(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/** 지금 창의 색을 단추·고른 표시에 쓰는 테마. 기존 화면의 Material 부품도 이 세계의 색을 입는다. */
@Composable
fun ChapelTheme(chapel: Chapel, accent: Color, content: @Composable () -> Unit) {
    val on = chapel.legible(accent)
    val scheme: ColorScheme = remember(chapel, on) {
        val fill = if (chapel.dark) lerp(chapel.stone, on, 0.24f) else lerp(chapel.stone, on, 0.20f)
        if (chapel.dark) darkColorScheme(
            primary = on, onPrimary = chapel.stone, primaryContainer = fill, onPrimaryContainer = chapel.ink,
            secondary = on, onSecondary = chapel.stone, secondaryContainer = fill, onSecondaryContainer = chapel.ink,
            tertiary = chapel.soft, onTertiary = chapel.stone, tertiaryContainer = chapel.raised, onTertiaryContainer = chapel.ink,
            background = chapel.stone, onBackground = chapel.ink, surface = chapel.stone, onSurface = chapel.ink,
            surfaceVariant = chapel.raised, onSurfaceVariant = chapel.soft, outline = chapel.faint,
            outlineVariant = chapel.ink.copy(alpha = .14f), error = Color(0xFFFF9A8B), onError = chapel.stone,
            surfaceContainerLowest = chapel.stone, surfaceContainerLow = chapel.raised, surfaceContainer = chapel.raised,
            surfaceContainerHigh = chapel.raised, surfaceContainerHighest = lerp(chapel.raised, chapel.ink, .06f)
        ) else lightColorScheme(
            primary = on, onPrimary = Color.White, primaryContainer = fill, onPrimaryContainer = chapel.ink,
            secondary = on, onSecondary = Color.White, secondaryContainer = fill, onSecondaryContainer = chapel.ink,
            tertiary = chapel.soft, onTertiary = Color.White, tertiaryContainer = chapel.raised, onTertiaryContainer = chapel.ink,
            background = chapel.stone, onBackground = chapel.ink, surface = chapel.stone, onSurface = chapel.ink,
            surfaceVariant = chapel.raised, onSurfaceVariant = chapel.soft, outline = chapel.faint,
            outlineVariant = chapel.ink.copy(alpha = .16f), error = Color(0xFF9C2A1C), onError = Color.White,
            surfaceContainerLowest = chapel.stone, surfaceContainerLow = chapel.raised, surfaceContainer = chapel.raised,
            surfaceContainerHigh = chapel.raised, surfaceContainerHighest = lerp(chapel.raised, chapel.ink, .05f)
        )
    }
    CompositionLocalProvider(LocalChapel provides chapel) {
        MaterialTheme(colorScheme = scheme, typography = ChapelTypography, shapes = ChapelShapes, content = content)
    }
}

private fun ui(size: Int, line: Int, weight: Int = 400) =
    WholeWords.copy(fontFamily = Ui, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))

/** 우리말을 낱말 가운데서 끊지 않는다. 안드로이드 13 아래에서는 예전처럼 글자 단위로 끊긴다. */
val WholeWords = TextStyle(localeList = LocaleList("ko"), lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase))

private fun serif(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) =
    WholeWords.copy(fontFamily = Scripture, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val ChapelTypography = Typography(
    displayLarge = serif(48, 58), displayMedium = serif(40, 50), displaySmall = serif(34, 44),
    headlineLarge = serif(30, 40), headlineMedium = serif(27, 37), headlineSmall = serif(24, 34),
    titleLarge = serif(21, 30), titleMedium = serif(17, 25), titleSmall = ui(14, 20, 600),
    bodyLarge = ui(16, 25), bodyMedium = ui(14, 22), bodySmall = ui(13, 19),
    labelLarge = ui(14, 20, 600), labelMedium = ui(12, 17, 500), labelSmall = ui(11, 15, 500)
)

/** 깎은 돌과 자른 유리라 모서리를 거의 굴리지 않는다. */
private val ChapelShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(3.dp), medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp), extraLarge = RoundedCornerShape(8.dp)
)

@Composable
fun rememberStone(): ImageBitmap = ImageBitmap.imageResource(R.drawable.stone)

/** 돌벽을 칠한다. */
fun Modifier.stoneWall(chapel: Chapel, stone: ImageBitmap): Modifier {
    val brush = ShaderBrush(ImageShader(stone, TileMode.Repeated, TileMode.Repeated))
    return drawBehind {
        drawRect(chapel.stone)
        drawRect(brush, alpha = if (chapel.dark) 0.32f else 0.24f)
    }
}

/** 돌벽으로 둘러싸인 화면 바탕. */
@Composable
fun StoneRoom(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val chapel = LocalChapel.current
    val stone = rememberStone()
    Box(modifier.stoneWall(chapel, stone), content = content)
}

/** 글을 적는 대화 상자. 키보드가 올라오면 그 위로 비켜서 아래 단추가 가리지 않는다. [aboveKeyboard] 와 함께 쓴다. */
val TypingDialog = DialogProperties(decorFitsSystemWindows = false)

fun Modifier.aboveKeyboard(): Modifier = imePadding()

/** 상태 막대와 화면 구멍만큼의 자리. 키보드는 뺀다. 대화 상자에 글을 적는 동안 뒤에 선 창과 본문이 눌리지 않는다. */
val WindowInsets.Companion.room: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
