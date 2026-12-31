package com.veritasbible.app.study

import com.veritasbible.app.data.AppDatabase
import com.veritasbible.app.study.data.LinkType
import com.veritasbible.app.study.data.MarkType
import com.veritasbible.app.study.data.ObservationQuestion
import com.veritasbible.app.study.data.PropositionStatus
import com.veritasbible.app.study.data.StudyStage
import com.veritasbible.app.study.repository.StudyRepository

/** 화면 시험에 쓰는 연구 넷. 스토어 그림에도 나오므로 본문에서 실제로 맞는 말만 적는다. */
internal object StudySample {

    fun repository(db: AppDatabase) = StudyRepository(
        sessionDao = db.studySessionDao(), observationDao = db.studyObservationDao(), divisionDao = db.studyDivisionDao(),
        applicationDao = db.studyApplicationDao(), markupDao = db.studyMarkupDao(), markupLinkDao = db.studyMarkupLinkDao(),
        characterTagDao = db.studyCharacterTagDao(), interpretationDao = db.studyInterpretationDao(), themeCheckDao = db.studyThemeCheckDao(),
        propositionDao = db.studyPropositionDao(), outlineNodeDao = db.studyOutlineNodeDao()
    )

    /** 본문이 담긴 [db] 에 넣고 요한복음 연구의 id 를 돌려준다. 맨 나중에 고쳐서 목록 맨 앞에 온다. */
    suspend fun fill(db: AppDatabase): String {
        val studies = repository(db)

        suspend fun mark(session: String, book: String, chapter: Int, verse: Int, word: String, type: String, memo: String? = null): String {
            val at = db.bibleDao().getVersesByBookChapter(book, chapter).first { it.verse == verse }
            val start = at.text.indexOf(word)
            check(start >= 0) { "$book $chapter:$verse 에 '$word' 가 없음" }
            return studies.addMarkup(session, at.id, book, chapter, verse, start, start + word.length, word, type, memo).id
        }

        val genesis = studies.createSession("말씀으로 지으신 엿새", "창세기", "Genesis", 1, 1, 1, 1, 31).id
        studies.addObservation(genesis, "‘하나님이 가라사대’가 날마다 되풀이된다.")
        studies.addDivision(genesis, "첫째 날", 1, 1, 1, 5)

        val romans = studies.createSession("육신의 생각과 영의 생각", "로마서", "Romans", 45, 8, 1, 8, 17).id
        studies.addObservation(romans, "육신과 영이 5절과 6절에서 짝을 이룬다.")
        val flesh = mark(romans, "로마서", 8, 6, "육신의 생각", MarkType.CONTRAST)
        val spirit = mark(romans, "로마서", 8, 6, "영의 생각", MarkType.CONTRAST)
        studies.addMarkupLink(romans, flesh, spirit, LinkType.CONTRAST)
        studies.addDivision(romans, "정죄함이 없나니", 8, 1, 8, 4)
        studies.addInterpretation(romans, "정죄함", "죄가 있다고 판결함", "그리스도 예수 안에 있는 자에게는 없다", "8:1", "요 3:18", "판결이 이미 바뀌었다.")

        val psalm = studies.createSession("부족함이 없으리로다", "시편", "Psalms", 19, 23, 1, 23, 6).id
        studies.upsertObservationTemplate(psalm, ObservationQuestion.TEMPLATE_KEYS.first(), "반복되는 단어는 무엇인가?", "나, 여호와, 주께서")
        mark(psalm, "시편", 23, 1, "나의 목자시니", MarkType.KEYWORD)
        studies.addDivision(psalm, "푸른 초장과 의의 길", 23, 1, 23, 3)
        studies.addDivision(psalm, "골짜기와 상", 23, 4, 23, 6)
        studies.addInterpretation(psalm, "목자", "양을 치는 사람", "먹이고 이끌고 지키는 하나님", "23:1–4", "요 10:11", "양의 부족함은 목자가 채운다.")
        studies.addProposition(psalm, "여호와가 목자인 사람은 부족함이 없다.", "23:1", PropositionStatus.REVIEWED)
        studies.addOutlineNode(psalm, "목자이신 여호와", verseRange = "23:1–4")
        studies.addOutlineNode(psalm, "상을 베푸시는 여호와", verseRange = "23:5–6")
        studies.updateSessionMeta(psalm, mainTheme = "여호와가 목자시니 내게 부족함이 없다.", currentStage = StudyStage.OUTLINE)

        val john = studies.createSession("밤에 온 니고데모", "요한복음", "John", 43, 3, 1, 3, 15).id
        suspend fun john(verse: Int, word: String, type: String, memo: String? = null) = mark(john, "요한복음", 3, verse, word, type, memo)
        ObservationQuestion.TEMPLATE_KEYS.zip(listOf("진실로, 거듭나다, 하나님 나라, 성령", "니고데모와 예수님", "와서, 나지, 들어갈")).forEach { (key, answer) ->
            studies.upsertObservationTemplate(john, key, key, answer)
        }
        studies.addObservation(john, "니고데모가 ‘밤에’ 왔다고 때를 적었다.")
        studies.addMarkupLink(john, john(1, "사람이", MarkType.SUBJECT), john(1, "있으니", MarkType.VERB), LinkType.SUBJECT_VERB)
        studies.addMarkupLink(john, john(2, "그가", MarkType.SUBJECT, "앞 절의 니고데모"), john(2, "와서", MarkType.VERB), LinkType.SUBJECT_VERB)
        john(3, "진실로 진실로", MarkType.REPEATED_WORD)
        val born = john(3, "거듭나지 아니하면", MarkType.CONDITION)
        john(3, "하나님 나라를", MarkType.KEYWORD)
        studies.addMarkupLink(john, born, john(3, "볼 수 없느니라", MarkType.RESULT), LinkType.CAUSE_RESULT)
        john(4, "늙으면", MarkType.CONDITION)
        john(5, "진실로 진실로", MarkType.REPEATED_WORD)
        val water = john(5, "나지 아니하면", MarkType.CONDITION)
        john(5, "하나님 나라에", MarkType.KEYWORD)
        studies.addMarkupLink(john, water, john(5, "들어갈 수 없느니라", MarkType.RESULT), LinkType.CAUSE_RESULT)
        studies.addMarkupLink(john, born, water, LinkType.PARALLEL)
        studies.addMarkupLink(john, john(6, "육으로", MarkType.CONTRAST), john(6, "성령으로", MarkType.CONTRAST), LinkType.CONTRAST)
        studies.addDivision(john, "밤에 찾아온 선생", 3, 1, 3, 2, "표적을 보고 하나님께로서 오신 선생인 줄 안다고 말한다.")
        studies.addDivision(john, "물과 성령으로", 3, 3, 3, 8, "나지 아니하면 하나님 나라를 볼 수도, 들어갈 수도 없다.")
        studies.addInterpretation(john, "거듭", "다시, 또는 위로부터", "4절에서 니고데모는 ‘다시’로 알아듣는다", "3:3–6", "겔 36:25–27", "새로 나는 일은 성령이 하신다.", born)
        studies.addProposition(john, "거듭나지 않은 사람은 하나님 나라에 들어갈 수 없다.", "3:3, 3:5", PropositionStatus.REVIEWED, linkedMarkupIds = born)
        studies.updateSessionMeta(john, mainTheme = "하나님 나라에는 성령으로 난 사람이 들어간다.", currentStage = StudyStage.STRUCTURE)
        return john
    }
}
