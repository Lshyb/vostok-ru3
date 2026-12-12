package com.vostok.ru3.core.review

import com.vostok.ru3.core.db.ReviewLog
import com.vostok.ru3.core.db.UnitInfo
import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.progressSnapshot
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.nextFreshRoundDeck
import com.vostok.ru3.core.reviewStudiedRoundDeck
import com.vostok.ru3.core.studyDeck
import com.vostok.ru3.ui.FsrsRating
import com.vostok.ru3.ui.StudyCardItem
import com.vostok.ru3.ui.WordMasteryLevel
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudySessionQueueTest {
    private val engine = QuizEngine(Random(7))
    private val pool = (1..12).map {
        Word(
            id = "u01_w$it",
            unit = 1,
            lemma = "слово$it",
            lemmaStressed = "сло́во$it",
            pos = "noun",
            meaningZh = "词义$it",
            audioPath = "audio/words/u01_w$it.mp3"
        )
    }

    private fun makeCard(w: Word, tag: String? = null) =
        StudyCardItem(w, listOf("词义1", "词义2", "词义3", "词义4"), 0, reviewTag = tag)

    @Test
    fun againReinsertsAt3Then2AndCapsAt4() {
        val now = 1_000_000L
        val scheduler = FsrsScheduler()
        var cards = pool.map { makeCard(it) }
        var idx = 0
        var repeats = emptyMap<String, Int>()
        var targetState = ReviewCard(pool[0].id)

        // 1st AGAIN on w1 -> should reappear after 3 intervening cards (w2, w3, w4, then w1)
        targetState = scheduler.review(targetState, Rating.AGAIN, now)
        var res = advanceStudyQueue(
            cards = cards,
            currentIndex = idx,
            rating = FsrsRating.AGAIN,
            repeatCounts = repeats,
            updatedCard = targetState,
            now = now,
            rebuildCard = { w, tag, hints -> makeCard(w, tag).copy(ratingHints = hints) },
            scheduler = scheduler
        )
        cards = res.cards
        idx = res.nextIndex
        repeats = res.repeatCounts
        assertEquals(1, idx)
        assertEquals(1, repeats[pool[0].id])
        assertEquals(
            listOf("u01_w2", "u01_w3", "u01_w4", "u01_w1", "u01_w5"),
            cards.subList(idx, idx + 5).map { it.word.id }
        )
        assertEquals("重来巩固 · 第1次", cards[idx + 3].reviewTag)
        assertEquals("2词后再现", cards[idx + 3].ratingHints[FsrsRating.AGAIN])

        // Advance through w2, w3, w4 to reach reinserted w1
        idx += 3
        assertEquals("u01_w1", cards[idx].word.id)

        // 2nd, 3rd, 4th AGAIN all reinsert (+2 spacing), 5th AGAIN does NOT reinsert (cap = 4)
        for (attempt in 2..5) {
            targetState = scheduler.review(targetState, Rating.AGAIN, now + attempt * 1000L)
            res = advanceStudyQueue(
                cards = cards,
                currentIndex = idx,
                rating = FsrsRating.AGAIN,
                repeatCounts = repeats,
                updatedCard = targetState,
                now = now + attempt * 1000L,
                rebuildCard = { w, tag, hints -> makeCard(w, tag).copy(ratingHints = hints) },
                scheduler = scheduler
            )
            cards = res.cards
            idx = res.nextIndex
            repeats = res.repeatCounts
            if (attempt <= 4) {
                assertEquals(attempt, repeats[pool[0].id])
                assertEquals("u01_w1", cards[idx + 2].word.id)
                idx += 2
            } else {
                assertEquals(4, repeats[pool[0].id])
                assertFalse(cards.subList(idx, cards.size).any { it.word.id == "u01_w1" })
            }
        }
    }

    @Test
    fun hardReinsertsAt7AndCapsAt2WhileGoodGraduatesImmediately() {
        val now = 2_000_000L
        val scheduler = FsrsScheduler()
        var cards = pool.map { makeCard(it) }
        var idx = 0
        var repeats = emptyMap<String, Int>()
        val w1Card = scheduler.review(ReviewCard(pool[0].id), Rating.HARD, now)

        val hardRes = advanceStudyQueue(
            cards = cards,
            currentIndex = idx,
            rating = FsrsRating.HARD,
            repeatCounts = repeats,
            updatedCard = w1Card,
            now = now,
            rebuildCard = { w, tag, hints -> makeCard(w, tag).copy(ratingHints = hints) },
            scheduler = scheduler
        )
        cards = hardRes.cards
        idx = hardRes.nextIndex
        repeats = hardRes.repeatCounts
        assertEquals(1, repeats["u01_w1"])
        assertEquals("u01_w1", cards[idx + 7].word.id)
        assertEquals("困难复习", cards[idx + 7].reviewTag)

        // Now jump to that reinserted card and rate GOOD -> graduates, zero remaining w1 copies
        idx += 7
        val goodCard = scheduler.review(w1Card, Rating.GOOD, now + 5000L)
        val goodRes = advanceStudyQueue(
            cards = cards,
            currentIndex = idx,
            rating = FsrsRating.GOOD,
            repeatCounts = repeats,
            updatedCard = goodCard,
            now = now + 5000L,
            rebuildCard = { w, tag, hints -> makeCard(w, tag).copy(ratingHints = hints) },
            scheduler = scheduler
        )
        assertFalse(goodRes.cards.subList(goodRes.nextIndex, goodRes.cards.size).any { it.word.id == "u01_w1" })
    }

    @Test
    fun studyDeckInterleavesRecentLearningCardsWithFreshWords() {
        val now = 10_000_000L
        // w1 was recently rated AGAIN (state=LEARNING, dueAt in +60s within lookahead window)
        // w2 is already due (dueAt <= now)
        val cards = mapOf(
            "u01_w1" to ReviewCard(
                wordId = "u01_w1",
                stability = 0.212,
                difficulty = 6.41,
                reps = 1,
                state = FsrsScheduler.LEARNING,
                dueAt = now + 60_000L,
                lastReviewAt = now - 10_000L
            ),
            "u01_w2" to ReviewCard(
                wordId = "u01_w2",
                stability = 1.29,
                difficulty = 5.0,
                reps = 1,
                state = FsrsScheduler.RELEARNING,
                dueAt = now - 5_000L,
                lastReviewAt = now - 65_000L
            )
        )
        val ratings = mapOf("u01_w1" to Rating.AGAIN.code, "u01_w2" to Rating.AGAIN.code)
        val deck = engine.studyDeck(pool, cards, now = now, newLimit = 6, latestRatings = ratings)

        val ids = deck.map { it.word.id }
        // Immediate due w2 comes first; 3 fresh cards (w3, w4, w5), then interleaved pending w1, then w6..w8
        assertEquals(listOf("u01_w2", "u01_w3", "u01_w4", "u01_w5", "u01_w1", "u01_w6", "u01_w7", "u01_w8"), ids)
        assertEquals("重来巩固", deck[0].reviewTag)
        assertEquals("重来巩固", deck[4].reviewTag)
        assertTrue(deck[0].ratingHints[FsrsRating.AGAIN] == "3词后再现")
        assertTrue(deck[0].ratingHints[FsrsRating.HARD] == "7词后再现")
    }

    @Test
    fun progressSnapshotGroupsWordsByMasteryLevel() {
        val now = 50_000_000L
        val cardList = listOf(
            ReviewCard("u01_w1", stability = 0.3, difficulty = 7.0, reps = 1, state = FsrsScheduler.LEARNING, dueAt = now + 60_000L, lastReviewAt = now),
            ReviewCard("u01_w2", stability = 1.2, difficulty = 6.0, reps = 1, state = FsrsScheduler.LEARNING, dueAt = now + 360_000L, lastReviewAt = now),
            ReviewCard("u01_w3", stability = 3.5, difficulty = 5.0, reps = 2, state = FsrsScheduler.REVIEW, dueAt = now + 2 * FsrsScheduler.DAY, lastReviewAt = now),
            ReviewCard("u01_w4", stability = 25.0, difficulty = 3.2, reps = 4, state = FsrsScheduler.REVIEW, dueAt = now + 25 * FsrsScheduler.DAY, lastReviewAt = now)
        )
        val logs = listOf(
            ReviewLog(id = 1, wordId = "u01_w1", rating = Rating.AGAIN.code, quizMode = "card", reviewedAt = now),
            ReviewLog(id = 2, wordId = "u01_w2", rating = Rating.HARD.code, quizMode = "card", reviewedAt = now),
            ReviewLog(id = 3, wordId = "u01_w3", rating = Rating.GOOD.code, quizMode = "card", reviewedAt = now),
            ReviewLog(id = 4, wordId = "u01_w4", rating = Rating.GOOD.code, quizMode = "card", reviewedAt = now)
        )
        val snapshot = progressSnapshot(
            info = listOf(UnitInfo(1, "Тема", "主题", 1, 22, pool.size)),
            words = pool.associateBy { it.id },
            cards = cardList,
            logs = logs,
            bookmarks = emptyList(),
            now = now,
            zone = ZoneId.of("Asia/Shanghai")
        )
        assertEquals(listOf("u01_w1"), snapshot.wordsByLevel[WordMasteryLevel.AGAIN]?.map { it.word.id })
        assertEquals(listOf("u01_w2"), snapshot.wordsByLevel[WordMasteryLevel.HARD]?.map { it.word.id })
        assertEquals(listOf("u01_w3"), snapshot.wordsByLevel[WordMasteryLevel.GOOD]?.map { it.word.id })
        assertEquals(listOf("u01_w4"), snapshot.wordsByLevel[WordMasteryLevel.MASTERED]?.map { it.word.id })
    }

    @Test
    fun nextFreshRoundAndReviewStudiedRoundAllowContinuousStudy() {
        val now = 80_000_000L
        // First 4 words studied; w2 is AGAIN (weakest), w4 is HARD, w1/w3 are GOOD/MASTERED.
        val cards = mapOf(
            "u01_w1" to ReviewCard("u01_w1", stability = 6.0, difficulty = 4.5, reps = 2, state = FsrsScheduler.REVIEW, dueAt = now + 5 * FsrsScheduler.DAY, lastReviewAt = now),
            "u01_w2" to ReviewCard("u01_w2", stability = 0.25, difficulty = 7.5, reps = 1, state = FsrsScheduler.RELEARNING, dueAt = now + 5 * FsrsScheduler.DAY, lastReviewAt = now),
            "u01_w3" to ReviewCard("u01_w3", stability = 25.0, difficulty = 3.0, reps = 4, state = FsrsScheduler.REVIEW, dueAt = now + 20 * FsrsScheduler.DAY, lastReviewAt = now),
            "u01_w4" to ReviewCard("u01_w4", stability = 1.4, difficulty = 6.0, reps = 1, state = FsrsScheduler.LEARNING, dueAt = now + 5 * FsrsScheduler.DAY, lastReviewAt = now)
        )
        val ratings = mapOf(
            "u01_w1" to Rating.GOOD.code,
            "u01_w2" to Rating.AGAIN.code,
            "u01_w3" to Rating.EASY.code,
            "u01_w4" to Rating.HARD.code
        )

        val nextFresh = engine.nextFreshRoundDeck(pool, cards, now = now, latestRatings = ratings, roundSize = 5)
        assertEquals(listOf("u01_w5", "u01_w6", "u01_w7", "u01_w8", "u01_w9"), nextFresh.map { it.word.id })

        val weakReview = engine.reviewStudiedRoundDeck(pool, cards, now = now, latestRatings = ratings, roundSize = 10)
        assertEquals(listOf("u01_w2", "u01_w4", "u01_w1", "u01_w3"), weakReview.map { it.word.id })
        assertEquals("新一轮强化", weakReview.first().reviewTag)
    }
}
