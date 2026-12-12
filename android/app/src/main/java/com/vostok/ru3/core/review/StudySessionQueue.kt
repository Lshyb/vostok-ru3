package com.vostok.ru3.core.review

import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.ui.FsrsRating
import com.vostok.ru3.ui.StudyCardItem
import com.vostok.ru3.ui.WordMasteryLevel
import kotlin.math.roundToInt

/** Lookahead window so recently missed learning cards remain active in the study queue. */
const val LEARNING_LOOKAHEAD_MS = 20 * 60_000L
private const val MASTERED_STABILITY_DAYS = 21.0
private const val MAX_AGAIN_REPEATS = 4
private const val MAX_HARD_REPEATS = 2

data class QueueAdvanceResult(
    val cards: List<StudyCardItem>,
    val nextIndex: Int,
    val repeatCounts: Map<String, Int>
)

/**
 * Advances the active study session and schedules in-session reappearance for AGAIN / HARD cards
 * at a controlled pace so missed words come back quickly without creating endless loops.
 */
fun advanceStudyQueue(
    cards: List<StudyCardItem>,
    currentIndex: Int,
    rating: FsrsRating,
    repeatCounts: Map<String, Int>,
    updatedCard: ReviewCard,
    now: Long,
    rebuildCard: (Word, String?, Map<FsrsRating, String>) -> StudyCardItem?,
    scheduler: FsrsScheduler = FsrsScheduler()
): QueueAdvanceResult {
    if (currentIndex !in cards.indices) {
        return QueueAdvanceResult(cards, currentIndex, repeatCounts)
    }

    val currentItem = cards[currentIndex]
    val word = currentItem.word
    val nextIndex = currentIndex + 1
    val prefix = cards.subList(0, nextIndex).toList()
    val tail = cards.subList(nextIndex, cards.size)
        .filter { it.word.id != word.id }
        .toMutableList()

    val currentRepeats = repeatCounts[word.id] ?: 0

    when (rating) {
        FsrsRating.AGAIN -> {
            val cap = if (tail.isEmpty()) 2 else MAX_AGAIN_REPEATS
            if (currentRepeats < cap) {
                val nextCount = currentRepeats + 1
                val gap = if (currentRepeats == 0) 3 else 2
                val insertAt = gap.coerceAtMost(tail.size)
                val hints = computeRatingHints(updatedCard, nextCount, now, scheduler)
                val refreshed = rebuildCard(word, "重来巩固 · 第${nextCount}次", hints)
                    ?: currentItem.copy(reviewTag = "重来巩固 · 第${nextCount}次", ratingHints = hints)
                tail.add(insertAt, refreshed)
                return QueueAdvanceResult(
                    cards = prefix + tail,
                    nextIndex = nextIndex,
                    repeatCounts = repeatCounts + (word.id to nextCount)
                )
            }
        }

        FsrsRating.HARD -> {
            val cap = if (tail.isEmpty()) 1 else MAX_HARD_REPEATS
            if (currentRepeats < cap) {
                val nextCount = currentRepeats + 1
                val gap = if (currentRepeats == 0) 7 else 5
                val insertAt = gap.coerceAtMost(tail.size)
                val hints = computeRatingHints(updatedCard, nextCount, now, scheduler)
                val refreshed = rebuildCard(word, "困难复习", hints)
                    ?: currentItem.copy(reviewTag = "困难复习", ratingHints = hints)
                tail.add(insertAt, refreshed)
                return QueueAdvanceResult(
                    cards = prefix + tail,
                    nextIndex = nextIndex,
                    repeatCounts = repeatCounts + (word.id to nextCount)
                )
            }
        }

        FsrsRating.GOOD, FsrsRating.EASY -> Unit
    }

    return QueueAdvanceResult(
        cards = prefix + tail,
        nextIndex = nextIndex,
        repeatCounts = repeatCounts
    )
}

fun computeRatingHints(
    card: ReviewCard?,
    repeatCount: Int,
    now: Long,
    scheduler: FsrsScheduler = FsrsScheduler()
): Map<FsrsRating, String> {
    val previewCard = card ?: ReviewCard("preview")
    val safeNow = maxOf(now, previewCard.lastReviewAt ?: 0L)
    val againHint = if (repeatCount < MAX_AGAIN_REPEATS) {
        "${if (repeatCount == 0) 3 else 2}词后再现"
    } else {
        "1分钟后"
    }
    val hardHint = if (repeatCount < MAX_HARD_REPEATS) {
        "${if (repeatCount == 0) 7 else 5}词后再现"
    } else {
        "6分钟后"
    }
    val goodDue = scheduler.review(previewCard, Rating.GOOD, safeNow).dueAt
    val easyDue = scheduler.review(previewCard, Rating.EASY, safeNow).dueAt
    return mapOf(
        FsrsRating.AGAIN to againHint,
        FsrsRating.HARD to hardHint,
        FsrsRating.GOOD to formatNextDueZh(goodDue, safeNow),
        FsrsRating.EASY to formatNextDueZh(easyDue, safeNow)
    )
}

fun classifyWordLevel(card: ReviewCard, latestRating: Int?): WordMasteryLevel = when {
    latestRating == Rating.AGAIN.code ||
        (card.state == FsrsScheduler.RELEARNING && latestRating != Rating.GOOD.code && latestRating != Rating.EASY.code) ->
        WordMasteryLevel.AGAIN
    latestRating == Rating.HARD.code ->
        WordMasteryLevel.HARD
    (card.state == FsrsScheduler.REVIEW && card.stability >= MASTERED_STABILITY_DAYS) ||
        latestRating == Rating.EASY.code ->
        WordMasteryLevel.MASTERED
    else ->
        WordMasteryLevel.GOOD
}

fun formatNextDueZh(dueAt: Long, now: Long): String {
    val deltaMs = dueAt - now
    if (deltaMs <= 0L) return "现在待复习"
    val minutes = (deltaMs / 60_000.0).roundToInt().coerceAtLeast(1)
    if (minutes < 60) return "${minutes}分钟后"
    val hours = (deltaMs / 3_600_000.0).roundToInt().coerceAtLeast(1)
    if (hours < 24) return "${hours}小时后"
    val days = (deltaMs / FsrsScheduler.DAY.toDouble()).roundToInt().coerceAtLeast(1)
    return if (days >= 30) "${(days / 30.0).roundToInt().coerceAtLeast(1)}个月后" else "${days}天后"
}
