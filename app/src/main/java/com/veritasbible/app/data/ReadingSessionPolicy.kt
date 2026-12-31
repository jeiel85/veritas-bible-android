package com.veritasbible.app.data

/**
 * 한 장에 머문 시간으로 "읽은 절 수"와 "완독 여부"를 정하는 규칙.
 *
 * 예전에는 리더 화면을 떠나거나 장을 바꾸기만 해도 그 장의 절 전체와 1장 완독이
 * 기록돼, 탭만 오가도 통계와 목표가 올라갔다. 이제는 머문 시간만큼만 인정하고,
 * 같은 날 같은 장은 그 장의 절 수까지만 한 번 인정한다.
 */
object ReadingSessionPolicy {
    /** 이보다 짧게 머문 것은 읽은 것으로 보지 않는다(장을 넘겨 보는 동작 등). */
    const val MIN_SESSION_SECONDS = 5L

    /** 한 절을 읽은 것으로 인정하는 데 필요한 최소 시간. */
    const val SECONDS_PER_VERSE = 3L

    /** 이만큼 화면을 만지지 않으면 자리를 비운 것으로 본다. 큰 글씨 한 화면을 천천히 읽고도 남는 시간이다. */
    const val AWAY_SECONDS = 180L

    fun isAway(idleSeconds: Long): Boolean = idleSeconds > AWAY_SECONDS

    data class Outcome(
        /** 이번에 새로 인정하는 절 수. */
        val verses: Int,
        /** 이번에 완독으로 넘어갔으면 1, 아니면 0. */
        val chapters: Int,
        /** 기록할 읽기 시간(초). */
        val seconds: Long,
        /** 이 장에 대해 오늘 인정한 절 수의 새 합계. */
        val creditedTotal: Int
    ) {
        val isEmpty: Boolean get() = verses == 0 && chapters == 0 && seconds == 0L
    }

    /**
     * @param verseCount 그 장의 절 수. 본문이 아직 없으면 0.
     * @param seconds 그 장을 화면에 띄워 둔 시간.
     * @param alreadyCredited 오늘 이 장에 대해 이미 인정한 절 수.
     */
    fun evaluate(verseCount: Int, seconds: Long, alreadyCredited: Int): Outcome {
        val total = verseCount.coerceAtLeast(0)
        val prior = alreadyCredited.coerceIn(0, total)
        if (total == 0 || seconds < MIN_SESSION_SECONDS) {
            return Outcome(verses = 0, chapters = 0, seconds = 0L, creditedTotal = prior)
        }
        val readNow = (seconds / SECONDS_PER_VERSE).coerceAtMost(total.toLong()).toInt()
        val newTotal = (prior + readNow).coerceAtMost(total)
        val completedNow = newTotal == total && prior < total
        return Outcome(
            verses = newTotal - prior,
            chapters = if (completedNow) 1 else 0,
            seconds = seconds,
            creditedTotal = newTotal
        )
    }
}
