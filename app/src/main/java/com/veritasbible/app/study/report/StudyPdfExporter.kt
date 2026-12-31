package com.veritasbible.app.study.report

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * 외부 라이브러리 없이 Android 표준 [PdfDocument] 만으로
 * Markdown 리포트 본문을 PDF 로 렌더링한다.
 *
 * - 라이선스: AOSP Apache 2.0 (외부 의존성 없음).
 * - 한글 폰트: 시스템 기본 폰트(`Typeface.DEFAULT`)가 한글을 지원하므로 추가 폰트 번들 불필요.
 * - 출력: A4 세로(595×842pt). 한 줄씩 텍스트 줄바꿈, 페이지 자동 분할.
 * - Markdown 의 `#`/`##` 헤더, `> `/`- ` 접두사, `**굵게**` 를 글자 모양으로 바꾸고 기호는 남기지 않는다.
 */
class StudyPdfExporter(
    private val pageWidthPt: Int = 595,
    private val pageHeightPt: Int = 842,
    private val marginPt: Float = 36f
) {

    private val bodyPaint = Paint().apply {
        textSize = 11f
        typeface = Typeface.DEFAULT
        isAntiAlias = true
    }
    private val boldPaint = Paint().apply {
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        isAntiAlias = true
    }
    private val h1Paint = Paint().apply {
        textSize = 18f
        typeface = Typeface.DEFAULT_BOLD
        isAntiAlias = true
    }
    private val h2Paint = Paint().apply {
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        isAntiAlias = true
    }
    private val quotePaint = Paint().apply {
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        color = 0xFF555555.toInt()
        isAntiAlias = true
    }

    private val usableWidth get() = pageWidthPt - 2 * marginPt
    private val lineSpacing = 4f

    /**
     * Markdown 문자열을 받아 PDF [File] 로 저장한다. 호출자는 [shareUri] 로
     * 곧바로 공유 인텐트를 만들 수 있다.
     */
    fun writeToCache(context: Context, markdown: String, fileNameBase: String): File {
        val cacheDir = File(context.cacheDir, "study_reports").apply { mkdirs() }
        val sanitized = fileNameBase
            .replace(Regex("[^A-Za-z0-9가-힣_-]"), "_")
            .take(40)
            .ifBlank { "study_report" }
        val outFile = File(cacheDir, "${sanitized}.pdf")

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create())
        var canvas = page.canvas
        var y = marginPt + bodyPaint.textSize

        fun finishPageIfNeeded(neededHeight: Float) {
            if (y + neededHeight > pageHeightPt - marginPt) {
                doc.finishPage(page)
                pageNum += 1
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageNum).create())
                canvas = page.canvas
                y = marginPt + bodyPaint.textSize
            }
        }

        fun drawLine(text: String, paint: Paint, leftPad: Float = 0f, strong: Paint = paint, bullet: String? = null) {
            val runs = inlineRuns(text)
            val whole = runs.joinToString("") { it.text }
            val widths = FloatArray(whole.length)
            var at = 0
            runs.forEach { run ->
                val part = FloatArray(run.text.length)
                (if (run.bold) strong else paint).getTextWidths(run.text, part)
                part.copyInto(widths, at)
                at += part.size
            }
            // 둘째 줄부터는 점 뒤 글자에 맞춰 들여 쓴다.
            val hang = if (bullet != null) 10f else 0f
            breakLines(whole, widths, usableWidth - leftPad - hang).forEachIndexed { i, line ->
                finishPageIfNeeded(paint.textSize + lineSpacing)
                if (i == 0 && bullet != null) canvas.drawText(bullet, marginPt + leftPad, y, paint)
                var x = marginPt + leftPad + hang
                var start = 0
                runs.forEach { run ->
                    val from = maxOf(line.first, start)
                    val to = minOf(line.last + 1, start + run.text.length)
                    if (from < to) canvas.drawText(whole, from, to, x, y, if (run.bold) strong else paint)
                    for (c in from until to) x += widths[c]
                    start += run.text.length
                }
                y += paint.textSize + lineSpacing
            }
        }

        markdown.split('\n').forEach { raw ->
            val line = raw.trimEnd()
            val item = ListItem.matchEntire(line)
            when {
                line.isBlank() -> {
                    finishPageIfNeeded(bodyPaint.textSize)
                    y += bodyPaint.textSize / 2
                }
                line.startsWith("# ") -> {
                    y += 4f
                    drawLine(line.removePrefix("# "), h1Paint)
                    y += 4f
                }
                line.startsWith("## ") -> {
                    y += 6f
                    drawLine(line.removePrefix("## "), h2Paint)
                    y += 2f
                }
                line.startsWith("### ") -> drawLine(line.removePrefix("### "), boldPaint)
                line.startsWith("> ") -> drawLine(line.removePrefix("> "), quotePaint, leftPad = 8f)
                line.length > 2 && line.startsWith("_") && line.endsWith("_") -> drawLine(line.substring(1, line.length - 1), quotePaint)
                item != null -> {
                    val depth = item.groupValues[1].length / 2
                    drawLine(item.groupValues[2], bodyPaint, leftPad = 8f + 12f * depth, strong = boldPaint, bullet = if (depth == 0) "•" else "·")
                }
                else -> drawLine(line, bodyPaint, strong = boldPaint)
            }
        }

        doc.finishPage(page)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    /** [FileProvider] 권한이 필요한 공유용 URI 를 반환한다. */
    fun shareUri(context: Context, file: File) =
        FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file
        )

    private companion object {
        val ListItem = Regex("^( *)- (.*)$")
    }
}

internal data class InlineRun(val text: String, val bold: Boolean)

/** 한 줄의 `**굵게**` 와 역따옴표, 역빗금을 걷어 내고 글자만 남긴다. */
internal fun inlineRuns(markdown: String): List<InlineRun> {
    val runs = ArrayList<InlineRun>()
    val text = StringBuilder()
    var bold = false
    var i = 0
    fun flush() {
        if (text.isNotEmpty()) runs += InlineRun(text.toString(), bold)
        text.clear()
    }
    while (i < markdown.length) when {
        markdown[i] == '\\' && i + 1 < markdown.length -> { text.append(markdown[i + 1]); i += 2 }
        markdown.startsWith("**", i) -> { flush(); bold = !bold; i += 2 }
        markdown[i] == '`' -> i++
        else -> text.append(markdown[i++])
    }
    flush()
    return runs
}

/** [widths] 를 더해 가며 [max] 를 넘기 전의 빈칸에서 줄을 바꾼다. 한 낱말이 한 줄보다 길 때만 낱말을 끊는다. */
internal fun breakLines(text: String, widths: FloatArray, max: Float): List<IntRange> {
    val lines = ArrayList<IntRange>()
    var start = 0
    var width = 0f
    var space = -1
    for (i in text.indices) {
        if (text[i] == ' ') { space = i; width += widths[i]; continue }
        width += widths[i]
        if (width <= max || i == start) continue
        var cut = if (space >= start) space + 1 else i
        if (cut > start + 1 && text[cut].isLowSurrogate()) cut--
        lines += start until cut
        start = cut
        space = -1
        width = 0f
        for (c in start..i) width += widths[c]
    }
    if (start < text.length) lines += start until text.length
    return lines
}
