package com.vostok.ru3.core.review

import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.review.FsrsScheduler.Companion.DAY
import org.junit.Assert.*
import org.junit.Test

class FsrsSchedulerTest {
    private val scheduler = FsrsScheduler()
    private val start = 1_700_000_000_000L
    private val fresh = ReviewCard("u01_word_noun")
    private val mature = fresh.copy(state = FsrsScheduler.REVIEW, stability = 10.0,
        difficulty = 5.0, reps = 5, lastReviewAt = start, dueAt = start + 10 * DAY)

    @Test fun initialMemoryAndLearningSteps() {
        val outcomes = Rating.entries.map { scheduler.review(fresh, it, start) }
        assertEquals(listOf(0.212, 1.2931, 2.3065, 8.2956), outcomes.map { it.stability })
        assertEquals(listOf(1, 1, 1, 2), outcomes.map { it.state })
        assertEquals(listOf(60_000L, 360_000L, 600_000L, 8 * DAY), outcomes.map { it.dueAt - start })
        assertEquals(2.118103970459015, outcomes[2].difficulty, 1e-10)
        assertEquals(1.0, outcomes.last().difficulty, 0.0)
        assertTrue(outcomes.all { it.reps == 1 && it.lapses == 0 && it.lastReviewAt == start })
        assertEquals(0, fresh.reps)
    }

    @Test fun recallCurveAndReferenceValuesAfterTenDays() {
        assertEquals(0.9, scheduler.retrievability(10.0, 10), 1e-10)
        assertTrue(scheduler.retrievability(10.0, 11) < 0.9)
        val expected = listOf(1.39198697295, 23.24687511047, 32.02672948199, 51.25386164681)
        val outcomes = Rating.entries.map { scheduler.review(mature, it, mature.dueAt) }
        outcomes.forEachIndexed { index, card ->
            assertEquals(expected[index], card.stability, 1e-9)
            assertEquals(10, card.elapsedDays)
        }
        assertEquals(listOf(0, 23, 32, 51), outcomes.map { it.scheduledDays })
        assertEquals(4.9902283692968386, outcomes[2].difficulty, 1e-10)
    }

    @Test fun sameDayGraduationAndLapseCounting() {
        val learning = scheduler.review(fresh, Rating.GOOD, start)
        val review = scheduler.review(learning, Rating.GOOD, learning.dueAt)
        assertEquals(FsrsScheduler.REVIEW, review.state)
        assertEquals(0, review.elapsedDays)
        assertTrue(review.stability >= learning.stability)
        val lapse = scheduler.review(review, Rating.AGAIN, review.dueAt)
        assertEquals(FsrsScheduler.RELEARNING, lapse.state)
        val retry = scheduler.review(lapse, Rating.AGAIN, lapse.dueAt)
        assertEquals(1, retry.lapses)
        assertEquals(4, retry.reps)
        assertEquals(FsrsScheduler.REVIEW, scheduler.review(retry, Rating.GOOD, retry.dueAt).state)
    }

    @Test fun retentionAndBounds() {
        val strict = FsrsScheduler(retention = 0.95)
        assertTrue(strict.review(mature, Rating.GOOD, mature.dueAt).scheduledDays < 32)
        assertEquals(7, FsrsScheduler(maxDays = 7).review(mature, Rating.EASY, mature.dueAt).scheduledDays)
        var card = fresh
        repeat(150) {
            card = scheduler.review(card, Rating.entries[it % 4], card.dueAt)
            assertTrue(card.stability > 0 && card.stability.isFinite())
            assertTrue(card.difficulty in 1.0..10.0)
            assertTrue(card.dueAt > card.lastReviewAt!!)
        }
    }

    @Test fun rejectsInvalidSettingsAndBackdatedReviews() {
        assertThrows(IllegalArgumentException::class.java) { FsrsScheduler(1.0) }
        assertThrows(IllegalArgumentException::class.java) { scheduler.review(mature, Rating.HARD, start - 1) }
        assertThrows(IllegalArgumentException::class.java) {
            scheduler.review(mature.copy(stability = 0.0), Rating.GOOD, start)
        }
    }
}
