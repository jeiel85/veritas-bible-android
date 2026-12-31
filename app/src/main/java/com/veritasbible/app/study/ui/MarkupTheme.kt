package com.veritasbible.app.study.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.ui.chapel.LocalChapel

/**
 * 표시 종류마다 다른 색연필의 빛깔.
 *
 * 같은 색이라도 밤에는 밝게, 낮에는 짙게 보여야 벽에 묻히지 않아서 두 벌을 둔다.
 * 이 색은 화면에만 쓰고 저장하지 않는다. 고칠 때는 `MarkupThemeTest` 가 서로 구별되는지 잰다.
 */
object MarkupTheme {
    /** 글자 뒤에 비칠 때의 진하기. 글자는 벽의 먹색 그대로 둔다. */
    const val NIGHT_STRENGTH = .40f
    const val DAY_STRENGTH = .50f

    private val night: Map<String, Color> = mapOf(
        MarkType.SUBJECT to Color(0xFF3E86FF),
        MarkType.VERB to Color(0xFFF0432F),
        MarkType.OBJECT to Color(0xFFC445EA),
        MarkType.CONNECTIVE to Color(0xFFFF8A1F),
        MarkType.KEYWORD to Color(0xFFFFD23A),
        MarkType.REPEATED_WORD to Color(0xFF19D3E6),
        MarkType.COMMAND to Color(0xFFFF3D9A),
        MarkType.REQUEST to Color(0xFFFFA9CE),
        MarkType.STATEMENT to Color(0xFFB9794A),
        MarkType.NARRATIVE to Color(0xFF6CCB3F),
        MarkType.CAUSE to Color(0xFF5B4BEB),
        MarkType.RESULT to Color(0xFF12A583),
        MarkType.CONTRAST to Color(0xFFD0D5E2),
        MarkType.PURPOSE to Color(0xFF93CBFF),
        MarkType.CONDITION to Color(0xFF9FA314),
        MarkType.BASIS to Color(0xFF7F8A98),
        MarkType.DEFINITION to Color(0xFFCDA6FF),
        MarkType.APPLICATION_CLUE to Color(0xFFFF9E86)
    )

    private val day: Map<String, Color> = mapOf(
        MarkType.SUBJECT to Color(0xFF1C62D6),
        MarkType.VERB to Color(0xFFD32A18),
        MarkType.OBJECT to Color(0xFFA01FB6),
        MarkType.CONNECTIVE to Color(0xFFEE7400),
        MarkType.KEYWORD to Color(0xFFF2BC00),
        MarkType.REPEATED_WORD to Color(0xFF00AFC4),
        MarkType.COMMAND to Color(0xFFD9107A),
        MarkType.REQUEST to Color(0xFFF590BC),
        MarkType.STATEMENT to Color(0xFF8A5228),
        MarkType.NARRATIVE to Color(0xFF58AB22),
        MarkType.CAUSE to Color(0xFF4636C8),
        MarkType.RESULT to Color(0xFF00795F),
        MarkType.CONTRAST to Color(0xFF3A4050),
        MarkType.PURPOSE to Color(0xFF6BB1F5),
        MarkType.CONDITION to Color(0xFF8E8A00),
        MarkType.BASIS to Color(0xFF7A8088),
        MarkType.DEFINITION to Color(0xFFA67CE6),
        MarkType.APPLICATION_CLUE to Color(0xFFFF7F6A)
    )

    /** 백업에서 온 모르는 종류는 색 없는 자국으로 보여 준다. */
    fun colorFor(markType: String, dark: Boolean): Color =
        (if (dark) night else day)[markType] ?: if (dark) Color(0xFFA9AFBC) else Color(0xFF7C828C)

    fun strength(dark: Boolean): Float = if (dark) NIGHT_STRENGTH else DAY_STRENGTH
}

/** 지금 벽에서 보이는 [markType] 의 빛깔. */
@Composable
@ReadOnlyComposable
internal fun markLight(markType: String): Color = MarkupTheme.colorFor(markType, LocalChapel.current.dark)
