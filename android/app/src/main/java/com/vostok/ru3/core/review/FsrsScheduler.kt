package com.vostok.ru3.core.review

import com.vostok.ru3.core.model.ReviewCard
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Rating(val code: Int) { AGAIN(1), HARD(2), GOOD(3), EASY(4) }

enum class QuizMode(val code: String) {
    CARD("card"), AUDIO_CHOICE("audio_choice"), INFLECTION_CLOZE("inflection_cloze")
}

/**
 * FSRS-6, deterministic intervals, one ten-minute learning/relearning step.
 * Equations and default weights: https://github.com/open-spaced-repetition/py-fsrs
 * Dates are epoch milliseconds, stability and whole-day intervals are in days.
 */
class FsrsScheduler(private val retention: Double = 0.90, private val maxDays: Int = 36500) {
    init {
        require(retention > 0.0 && retention < 1.0)
        require(maxDays in 1..36500)
    }

    private val w = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001,
        1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014,
        1.8729, 0.5425, 0.0912, 0.0658, 0.1542
    )
    private val decay = -w[20]
    private val factor = 0.9.pow(1.0 / decay) - 1.0

    fun retrievability(stability: Double, days: Int): Double {
        require(days >= 0 && stability.isFinite() && stability >= 0)
        return if (stability == 0.0) 0.0 else (1.0 + factor * days / stability).pow(decay)
    }

    private fun initialDifficulty(grade: Int) = w[4] - exp(w[5] * (grade - 1)) + 1

    private fun updateDifficulty(old: Double, grade: Int): Double {
        val damped = old - w[6] * (grade - 3) * (10.0 - old) / 9.0
        return w[7] * initialDifficulty(4) + (1.0 - w[7]) * damped
    }

    private fun updateStability(card: ReviewCard, days: Int, rating: Rating): Double {
        val s = card.stability
        val d = card.difficulty
        if (days == 0) {
            val change = exp(w[17] * (rating.code - 3 + w[18])) * s.pow(-w[19])
            return s * if (rating == Rating.AGAIN) change else change.coerceAtLeast(1.0)
        }
        val forgotten = 1.0 - retrievability(s, days)
        if (rating == Rating.AGAIN) {
            val lapse = w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp(forgotten * w[14])
            return min(lapse, s / exp(w[17] * w[18]))
        }
        val multiplier = when (rating) {
            Rating.HARD -> w[15]
            Rating.EASY -> w[16]
            else -> 1.0
        }
        return s * (1 + exp(w[8]) * (11 - d) * s.pow(-w[9]) *
            (exp(forgotten * w[10]) - 1) * multiplier)
    }

    fun review(card: ReviewCard, rating: Rating, now: Long = System.currentTimeMillis()): ReviewCard {
        require(card.wordId.isNotBlank() && card.state in NEW..RELEARNING)
        require(now >= 0 && now >= (card.lastReviewAt ?: 0L))
        val first = card.state == NEW
        require(first || (card.lastReviewAt != null && card.stability > 0 &&
            card.stability.isFinite() && card.difficulty in 1.0..10.0))
        val elapsed = ((now - (card.lastReviewAt ?: now)) / DAY).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val stability = if (first) w[rating.code - 1] else updateStability(card, elapsed, rating)
        val difficulty = if (first) initialDifficulty(rating.code) else updateDifficulty(card.difficulty, rating.code)
        val lapse = card.state == REVIEW && rating == Rating.AGAIN
        val nextState = when {
            lapse -> RELEARNING
            card.state == REVIEW || rating == Rating.EASY -> REVIEW
            rating == Rating.GOOD && !first -> REVIEW
            card.state == RELEARNING -> RELEARNING
            else -> LEARNING
        }
        val safeStability = stability.coerceAtLeast(0.001)
        val delay = if (nextState == REVIEW) {
            val interval = safeStability / factor * (retention.pow(1.0 / decay) - 1)
            interval.roundToInt().coerceIn(1, maxDays) * DAY
        } else {
            when (rating) {
                Rating.AGAIN -> 60_000L
                Rating.HARD -> 6 * 60_000L
                else -> 10 * 60_000L
            }
        }
        return card.copy(
            stability = safeStability, difficulty = difficulty.coerceIn(1.0, 10.0),
            elapsedDays = elapsed, scheduledDays = (delay / DAY).toInt(),
            reps = card.reps + 1, lapses = card.lapses + if (lapse) 1 else 0,
            state = nextState, dueAt = Math.addExact(now, delay), lastReviewAt = now
        )
    }

    companion object {
        const val NEW = 0
        const val LEARNING = 1
        const val REVIEW = 2
        const val RELEARNING = 3
        const val DAY = 86_400_000L
    }
}
