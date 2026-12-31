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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
 * 예배당 한 곳의 빛깔. 벽은 흰 회벽이고, 꾸밈은 나무와 창밖 풍경과 벽에 비친 볕뿐이다.
 *
 * @param wall 볕이 들지 않은 벽.
 * @param raised 벽에서 한 겹 나온 자리(시트, 대화 상자, 아래 막대).
 * @param line 유리와 틀이 만나는 가는 선.
 * @param sun 벽에 비친 볕의 색. [sunStrength] 만큼만 벽에 얹힌다.
 * @param lamp 저녁에 등불이 벽 아래를 데우는 색. 낮에는 없다.
 */
@Immutable
data class Chapel(
    val name: String,
    val dark: Boolean,
    val wall: Color,
    val raised: Color,
    val ink: Color,
    val soft: Color,
    val faint: Color,
    val line: Color,
    val sun: Color,
    val sunStrength: Float,
    val lamp: Color? = null
) {
    /** 글이 놓이는 벽 가운데 글자와 가장 비슷해지는 자리의 색. 글자색은 여기서도 읽혀야 한다. */
    val hardest: Color get() = if (lamp == null) wall else lerp(lamp, sun, sunStrength).let { lit -> if (lit.luminance() > lamp.luminance()) lit else lamp }
}

/** 저녁: 등불을 켠 방. 창밖은 푸르게 저문다. */
val NightChapel = Chapel(
    "COSMIC_NIGHT", true,
    wall = Color(0xFF241F1B), raised = Color(0xFF312A24),
    ink = Color(0xFFF4EDE1), soft = Color(0xFFD3C9B9), faint = Color(0xFFC2B7A5), line = Color(0xFF110D0A),
    sun = Color(0xFF9FB6E4), sunStrength = .13f, lamp = Color(0xFF3B2C20)
)

/** 해질녘: 늦은 볕을 받은 벽. */
val DuskChapel = Chapel(
    "SEPIA", false,
    wall = Color(0xFFE6D2B4), raised = Color(0xFFF1E3CC),
    ink = Color(0xFF2B1E12), soft = Color(0xFF5C4732), faint = Color(0xFF665139), line = Color(0xFF6E5232),
    sun = Color(0xFFFFEFCF), sunStrength = .92f
)

/** 낮: 흰 회벽. */
val DayChapel = Chapel(
    "LIGHT", false,
    wall = Color(0xFFEAE6DF), raised = Color(0xFFF6F4EF),
    ink = Color(0xFF1D1B18), soft = Color(0xFF524D45), faint = Color(0xFF656058), line = Color(0xFF7C6A54),
    sun = Color(0xFFFFFBEE), sunStrength = 1f
)

fun chapelFor(readerTheme: String): Chapel = when (readerTheme) {
    DayChapel.name -> DayChapel
    DuskChapel.name -> DuskChapel
    else -> NightChapel
}

val LocalChapel = staticCompositionLocalOf { DayChapel }

/** 풍경에서 온 색을 이 벽 위에서 읽히는 글자색으로 바꾼다(대비 4.5 이상). */
fun Chapel.legible(color: Color, contrast: Float = 4.5f): Color {
    val target = if (dark) Color.White else Color.Black
    var c = color
    var step = 0
    while (contrastOf(c, hardest) < contrast && step < 20) {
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
        val fill = if (chapel.dark) lerp(chapel.wall, on, 0.24f) else lerp(chapel.wall, on, 0.20f)
        if (chapel.dark) darkColorScheme(
            primary = on, onPrimary = chapel.wall, primaryContainer = fill, onPrimaryContainer = chapel.ink,
            secondary = on, onSecondary = chapel.wall, secondaryContainer = fill, onSecondaryContainer = chapel.ink,
            tertiary = chapel.soft, onTertiary = chapel.wall, tertiaryContainer = chapel.raised, onTertiaryContainer = chapel.ink,
            background = chapel.wall, onBackground = chapel.ink, surface = chapel.wall, onSurface = chapel.ink,
            surfaceVariant = chapel.raised, onSurfaceVariant = chapel.soft, outline = chapel.faint,
            outlineVariant = chapel.ink.copy(alpha = .14f), error = Color(0xFFFF9A8B), onError = chapel.wall,
            surfaceContainerLowest = chapel.wall, surfaceContainerLow = chapel.raised, surfaceContainer = chapel.raised,
            surfaceContainerHigh = chapel.raised, surfaceContainerHighest = lerp(chapel.raised, chapel.ink, .06f)
        ) else lightColorScheme(
            primary = on, onPrimary = Color.White, primaryContainer = fill, onPrimaryContainer = chapel.ink,
            secondary = on, onSecondary = Color.White, secondaryContainer = fill, onSecondaryContainer = chapel.ink,
            tertiary = chapel.soft, onTertiary = Color.White, tertiaryContainer = chapel.raised, onTertiaryContainer = chapel.ink,
            background = chapel.wall, onBackground = chapel.ink, surface = chapel.wall, onSurface = chapel.ink,
            surfaceVariant = chapel.raised, onSurfaceVariant = chapel.soft, outline = chapel.faint,
            outlineVariant = chapel.ink.copy(alpha = .16f), error = Color(0xFF9C2A1C), onError = Color.White,
            surfaceContainerLowest = chapel.wall, surfaceContainerLow = chapel.raised, surfaceContainer = chapel.raised,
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

/** 나무를 켜서 짠 것들이라 모서리를 거의 굴리지 않는다. */
private val ChapelShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(3.dp), medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp), extraLarge = RoundedCornerShape(8.dp)
)

/** 손으로 바른 회벽의 결. 음영만 담겨 있어 어느 벽색 위에나 얹는다. */
@Composable
fun rememberPlaster(): ImageBitmap = ImageBitmap.imageResource(R.drawable.plaster)

/** 회벽을 칠한다. 위쪽이 조금 밝고, 저녁에는 등불이 아래쪽 벽을 데운다. */
fun Modifier.plasterWall(chapel: Chapel, plaster: ImageBitmap): Modifier {
    val brush = ShaderBrush(ImageShader(plaster, TileMode.Repeated, TileMode.Repeated))
    return drawBehind {
        drawRect(chapel.wall)
        if (chapel.lamp != null) drawRect(
            Brush.radialGradient(0f to chapel.lamp, .5f to chapel.lamp.copy(alpha = .55f), 1f to chapel.lamp.copy(alpha = 0f), center = Offset(size.width * .16f, size.height * .86f), radius = size.maxDimension * .72f)
        ) else drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .22f), .4f to Color.Transparent))
        drawRect(brush, alpha = if (chapel.dark) .55f else .75f)
    }
}

/** 회벽으로 둘러싸인 화면 바탕. */
@Composable
fun PlasterRoom(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val chapel = LocalChapel.current
    val plaster = rememberPlaster()
    Box(modifier.plasterWall(chapel, plaster), content = content)
}

/** 글을 적는 대화 상자. 키보드가 올라오면 그 위로 비켜서 아래 단추가 가리지 않는다. [aboveKeyboard] 와 함께 쓴다. */
val TypingDialog = DialogProperties(decorFitsSystemWindows = false)

fun Modifier.aboveKeyboard(): Modifier = imePadding()

/** 상태 막대와 화면 구멍만큼의 자리. 키보드는 뺀다. 대화 상자에 글을 적는 동안 뒤에 선 창과 본문이 눌리지 않는다. */
val WindowInsets.Companion.room: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
