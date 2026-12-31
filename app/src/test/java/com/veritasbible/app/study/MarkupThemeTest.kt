package com.veritasbible.app.study

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.ui.MarkupTheme
import com.veritasbible.app.ui.chapel.DayChapel
import com.veritasbible.app.ui.chapel.DuskChapel
import com.veritasbible.app.ui.chapel.NightChapel
import com.veritasbible.app.ui.chapel.contrastOf
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import kotlin.math.sqrt

/** 표시의 빛깔은 어느 벽에서든 서로 구별되고, 그 위의 글자가 읽혀야 한다. */
class MarkupThemeTest {

    private fun distance(a: Color, b: Color): Float {
        val p = a.convert(ColorSpaces.CieLab)
        val q = b.convert(ColorSpaces.CieLab)
        return sqrt((p.red - q.red).pow(2) + (p.green - q.green).pow(2) + (p.blue - q.blue).pow(2))
    }

    @Test
    fun `lights stay apart from each other on every wall`() {
        for (wall in listOf(NightChapel, DuskChapel, DayChapel)) {
            val lit = MarkType.ALL.associateWith { MarkupTheme.colorFor(it, wall.dark).copy(alpha = MarkupTheme.strength(wall.dark)).compositeOver(wall.stone) }
            for ((i, a) in MarkType.ALL.withIndex()) for (b in MarkType.ALL.drop(i + 1)) {
                val d = distance(lit.getValue(a), lit.getValue(b))
                // 사람 눈이 알아보는 가장 작은 차이가 2.3 이다. 떨어진 자리에서도 구별되게 그 세 배를 둔다.
                assertTrue("${wall.name} $a/$b $d", d >= 6.9f)
            }
        }
    }

    @Test
    fun `scripture stays readable over every light`() {
        for (wall in listOf(NightChapel, DuskChapel, DayChapel)) for (type in MarkType.ALL + "unknown") {
            val lit = MarkupTheme.colorFor(type, wall.dark).copy(alpha = MarkupTheme.strength(wall.dark)).compositeOver(wall.stone)
            assertTrue("${wall.name} $type ${contrastOf(wall.ink, lit)}", contrastOf(wall.ink, lit) >= 4.5f)
        }
    }
}
