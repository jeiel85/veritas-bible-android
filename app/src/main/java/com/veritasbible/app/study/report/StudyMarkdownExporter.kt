package com.veritasbible.app.study.report

import com.veritasbible.app.data.BibleVerse
import com.veritasbible.app.study.data.ObservationQuestion
import com.veritasbible.app.study.data.PropositionStatus
import com.veritasbible.app.study.data.StudyApplication
import com.veritasbible.app.study.data.StudyCharacterTag
import com.veritasbible.app.study.data.StudyDivision
import com.veritasbible.app.study.data.StudyInterpretation
import com.veritasbible.app.study.data.StudyMarkup
import com.veritasbible.app.study.data.StudyMarkupLink
import com.veritasbible.app.study.data.StudyObservation
import com.veritasbible.app.study.data.StudyOutlineNode
import com.veritasbible.app.study.data.StudyProposition
import com.veritasbible.app.study.data.StudySession
import com.veritasbible.app.study.data.StudyThemeCheck
import com.veritasbible.app.util.LanguageManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 연구 한 편을 Markdown 글로 엮는다. 제목과 이름은 [Labels] 의 언어를 따른다.
 */
class StudyMarkdownExporter(private val labels: Labels = Labels.KO) {

    /**
     * 보고서에 적는 말. 제목은 [LanguageManager] 의 `study_export_*` 문구다.
     *
     * [KO] 는 처음부터 쓰던 기본 형식이라 종류와 검증 항목을 저장 값 그대로 적는다.
     * 화면에서 내보낼 때는 [forLanguage] 로 그 언어의 이름까지 풀어 적는다.
     */
    class Labels private constructor(private val language: String, private val named: Boolean) {
        val isEnglish: Boolean = LanguageManager.isEnglish(language)

        operator fun get(key: String): String = LanguageManager.getTranslation("study_export_$key", language)

        /** 기본 형식에서는 [plain] 을, 화면 언어로 내보낼 때는 그 언어의 말을 쓴다. */
        fun word(key: String, plain: String): String = if (named) get(key) else plain

        /** 저장 값 [value] 의 이름. [prefix] 는 화면에서 쓰는 문구의 앞머리다. */
        fun name(prefix: String, value: String): String {
            if (!named) return value
            val key = prefix + value
            return LanguageManager.getTranslation(key, language).takeIf { it != key } ?: value
        }

        fun status(value: String): String = LanguageManager.getTranslation("proposition_status_$value", language)

        /** 물음은 답할 때의 언어로 저장돼 있으므로 보고서의 언어로 다시 적는다. */
        fun question(observation: StudyObservation): String =
            if (named && observation.questionKey in ObservationQuestion.TEMPLATE_KEYS) name("observation_q_", observation.questionKey)
            else observation.questionText.ifBlank { observation.questionKey }

        companion object {
            val KO = Labels("KO", named = false)

            fun forLanguage(appLanguage: String): Labels = Labels(LanguageManager.resolveLanguage(appLanguage), named = true)
        }
    }

    fun export(snapshot: StudyReportSnapshot): String = buildString {
        val sess = snapshot.session
        append("# ${sess.title}\n\n")
        append("- **${labels["passage"]}**: ${formatRange(sess)}\n")
        append("- **${labels["generated"]}**: ${formatTimestamp(snapshot.generatedAt)}\n")
        appendLine()

        // Observation summary
        section(labels["observations"])
        if (snapshot.observations.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeObservations(snapshot.observations)

        // Markup summary
        section(labels["markups"])
        if (snapshot.markups.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeMarkups(snapshot.markups, snapshot.markupLinks)

        // Divisions
        section(labels["divisions"])
        if (snapshot.divisions.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeDivisions(snapshot.divisions, snapshot.characterTagsByDivision)

        // Character tags (session-level summary)
        section(labels["character_tags"])
        if (snapshot.allCharacterTags.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeCharacterTags(snapshot.allCharacterTags)

        // Interpretation notes
        section(labels["interpretations"])
        if (snapshot.interpretations.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeInterpretations(snapshot.interpretations)

        // Main theme + verification
        section(labels["theme"])
        if (sess.mainTheme.isBlank()) {
            appendLine("> ${labels["none"]}")
        } else {
            appendLine(sess.mainTheme)
        }
        if (sess.mainPropositionMemo.isNotBlank()) {
            appendLine()
            appendLine("_${escape(sess.mainPropositionMemo)}_")
        }
        appendLine()

        section(labels["theme_checks"])
        if (snapshot.themeChecks.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeThemeChecks(snapshot.themeChecks)

        // Propositions
        section(labels["propositions"])
        if (snapshot.propositions.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writePropositions(snapshot.propositions)

        // Outline
        section(labels["outline"])
        if (snapshot.outline.isEmpty()) appendLine("> ${labels["none"]}").appendLine()
        else writeOutline(snapshot.outline)

        // Application
        section(labels["application"])
        writeApplication(snapshot.application)
    }

    private fun StringBuilder.section(title: String) {
        appendLine("## $title")
        appendLine()
    }

    private fun StringBuilder.writeObservations(observations: List<StudyObservation>) {
        val templates = observations.filter { it.questionKey != ObservationQuestion.FREE }
        val frees = observations.filter { it.questionKey == ObservationQuestion.FREE }
        templates.forEach {
            appendLine("- **${escape(labels.question(it))}** — ${escape(it.answer)}")
        }
        if (frees.isNotEmpty()) {
            if (templates.isNotEmpty()) appendLine()
            frees.forEach { appendLine("- ${escape(it.answer)}") }
        }
        appendLine()
    }

    private fun StringBuilder.writeMarkups(
        markups: List<StudyMarkup>,
        links: List<StudyMarkupLink>
    ) {
        markups.sortedWith(compareBy({ it.chapter }, { it.verse }, { it.startOffset }))
            .groupBy { "${it.chapter}:${it.verse}" }
            .forEach { (ref, list) ->
                appendLine("- **$ref**")
                list.forEach { m ->
                    val memo = m.memo?.takeIf { it.isNotBlank() }?.let { " — ${labels["note"]}: ${escape(it)}" } ?: ""
                    appendLine("  - `${labels.name("mark_type_", m.markType)}` “${escape(m.selectedText)}”$memo")
                }
            }
        if (links.isNotEmpty()) {
            appendLine()
            appendLine("**${labels.word("links", "Links")}**")
            val byId = markups.associateBy { it.id }
            links.forEach { link ->
                val from = byId[link.fromMarkupId]?.selectedText ?: "?"
                val to = byId[link.toMarkupId]?.selectedText ?: "?"
                appendLine("- `${labels.name("link_type_", link.linkType)}` ${escape(from)} → ${escape(to)}")
            }
        }
        appendLine()
    }

    private fun StringBuilder.writeDivisions(
        divisions: List<StudyDivision>,
        tagsByDivision: Map<String, List<StudyCharacterTag>>
    ) {
        divisions.forEach { d ->
            val range = "${d.startChapter}:${d.startVerse}~${d.endChapter}:${d.endVerse}"
            appendLine("- **$range — ${escape(d.title)}**")
            if (!d.summary.isNullOrBlank()) {
                appendLine("  - ${labels["summary"]}: ${escape(d.summary)}")
            }
            tagsByDivision[d.id].orEmpty().takeIf { it.isNotEmpty() }?.let { tags ->
                val joined = tags.joinToString(", ") { labels.name("character_tag_", it.tag) }
                appendLine("  - ${labels.word("tags", "tags")}: $joined")
            }
        }
        appendLine()
    }

    private fun StringBuilder.writeCharacterTags(tags: List<StudyCharacterTag>) {
        tags.groupBy { it.targetType }.forEach { (type, list) ->
            appendLine("- **${labels.name("study_export_target_", type)}**: ${list.joinToString(", ") { labels.name("character_tag_", it.tag) }}")
        }
        appendLine()
    }

    private fun StringBuilder.writeInterpretations(notes: List<StudyInterpretation>) {
        notes.forEachIndexed { idx, n ->
            appendLine("### ${idx + 1}. ${escape(n.keyword.ifBlank { labels.word("no_keyword", "(no keyword)") })}")
            if (n.plainMeaning.isNotBlank()) appendLine("- **${labels.word("plain", "plain meaning")}**: ${escape(n.plainMeaning)}")
            if (n.contextualMeaning.isNotBlank()) appendLine("- **${labels.word("context", "contextual meaning")}**: ${escape(n.contextualMeaning)}")
            if (n.evidence.isNotBlank()) appendLine("- **${labels.word("evidence", "evidence")}**: ${escape(n.evidence)}")
            if (n.crossRefs.isNotBlank()) appendLine("- **${labels.word("refs", "cross refs")}**: ${escape(n.crossRefs)}")
            if (n.conclusion.isNotBlank()) appendLine("- **${labels.word("conclusion", "conclusion")}**: ${escape(n.conclusion)}")
            appendLine()
        }
    }

    private fun StringBuilder.writeThemeChecks(checks: List<StudyThemeCheck>) {
        checks.forEach { c ->
            val mark = if (c.isChecked) "[x]" else "[ ]"
            appendLine("- $mark ${labels.name("theme_check_", c.checkKey)}${if (c.note.isNotBlank()) " — ${escape(c.note)}" else ""}")
        }
        appendLine()
    }

    private fun StringBuilder.writePropositions(propositions: List<StudyProposition>) {
        propositions.forEach { p ->
            // 모르는 상태 값은 초안으로 본다.
            val status = labels.status(p.reviewStatus.takeIf { it in PropositionStatus.ALL } ?: PropositionStatus.DRAFT)
            appendLine("- (${status}) ${escape(p.sentence)}")
            if (p.supportingRefs.isNotBlank()) {
                appendLine("  - ${labels.word("supporting", "refs")}: ${escape(p.supportingRefs)}")
            }
        }
        appendLine()
    }

    private fun StringBuilder.writeOutline(nodes: List<StudyOutlineNode>) {
        val byParent: Map<String?, List<StudyOutlineNode>> =
            nodes.groupBy { it.parentId }.mapValues { (_, list) ->
                list.sortedBy { it.orderIndex }
            }

        fun writeChildren(parentId: String?, indent: Int) {
            byParent[parentId].orEmpty().forEach { node ->
                // 화면에서는 부모 없이 깊이만 골라 적는다.
                val depth = maxOf(indent, node.level)
                val pad = "  ".repeat(depth)
                val range = node.verseRange?.let { " ($it)" } ?: ""
                appendLine("$pad- ${escape(node.title)}$range")
                if (!node.summary.isNullOrBlank()) {
                    appendLine("$pad  - ${escape(node.summary)}")
                }
                writeChildren(node.id, depth + 1)
            }
        }
        writeChildren(null, 0)
        appendLine()
    }

    private fun StringBuilder.writeApplication(application: StudyApplication?) {
        if (application == null ||
            listOf(
                application.truthStatement,
                application.mirrorStatement,
                application.adjustmentStatement,
                application.actionPlan
            ).all { it.isBlank() }
        ) {
            appendLine("> ${labels["none"]}")
            return
        }
        if (application.truthStatement.isNotBlank())
            appendLine("- **${labels["truth"]}**: ${escape(application.truthStatement)}")
        if (application.mirrorStatement.isNotBlank())
            appendLine("- **${labels["mirror"]}**: ${escape(application.mirrorStatement)}")
        if (application.adjustmentStatement.isNotBlank())
            appendLine("- **${labels["adjust"]}**: ${escape(application.adjustmentStatement)}")
        if (application.actionPlan.isNotBlank())
            appendLine("- **${labels["action"]}**: ${escape(application.actionPlan)}")
        application.dueDate?.takeIf { it.isNotBlank() }?.let {
            appendLine("- **${labels["due"]}**: $it")
        }
        appendLine("- **${labels["practiced"]}**: ${if (application.practiced) "✓" else "—"}")
    }

    private fun formatRange(session: StudySession): String {
        val start = "${if (labels.isEnglish) session.bookEn else session.book} ${session.startChapter}:${session.startVerse}"
        val end = when {
            session.startChapter == session.endChapter && session.startVerse == session.endVerse -> ""
            session.startChapter == session.endChapter -> "-${session.endVerse}"
            else -> " ~ ${session.endChapter}:${session.endVerse}"
        }
        return start + end
    }

    private fun formatTimestamp(epochMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return fmt.format(Date(epochMillis))
    }

    /** Markdown 안전성: 사용자 입력의 백틱과 파이프 이스케이프 정도만. */
    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("`", "\\`").trim()
}

/**
 * 리포트 생성 시점에 ViewModel이 모아 넘기는 정적 스냅샷.
 * Compose 상태를 직접 참조하지 않게 하기 위해 plain data class로 둔다.
 */
data class StudyReportSnapshot(
    val session: StudySession,
    val verses: List<BibleVerse>,
    val observations: List<StudyObservation>,
    val markups: List<StudyMarkup>,
    val markupLinks: List<StudyMarkupLink>,
    val divisions: List<StudyDivision>,
    val characterTagsByDivision: Map<String, List<StudyCharacterTag>>,
    val allCharacterTags: List<StudyCharacterTag>,
    val interpretations: List<StudyInterpretation>,
    val themeChecks: List<StudyThemeCheck>,
    val propositions: List<StudyProposition>,
    val outline: List<StudyOutlineNode>,
    val application: StudyApplication?,
    val generatedAt: Long = System.currentTimeMillis()
)
