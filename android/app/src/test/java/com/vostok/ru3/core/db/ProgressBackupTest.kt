package com.vostok.ru3.core.db

import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.review.FsrsScheduler
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressBackupTest {

    @Test
    fun encodesDecodesAndMergesWithoutLosingNewerLocalProgress() {
        val now = 1_700_000_000_000L
        val localCards = listOf(
            ReviewCard("u01_a", stability = 24.0, difficulty = 3.2, reps = 5, state = FsrsScheduler.REVIEW, dueAt = now + 86_400_000L, lastReviewAt = now),
            ReviewCard("u01_b", stability = 1.2, difficulty = 6.0, reps = 1, state = FsrsScheduler.LEARNING, dueAt = now + 60_000L, lastReviewAt = now - 5_000L)
        )
        val localLogs = listOf(
            ReviewLog(id = 1, wordId = "u01_a", rating = 3, quizMode = "card", reviewedAt = now),
            ReviewLog(id = 2, wordId = "u01_b", rating = 2, quizMode = "card", reviewedAt = now - 5_000L)
        )
        val localBookmarks = listOf(Bookmark("u01_a", createdAt = now))

        val incomingCards = listOf(
            ReviewCard("u01_a", stability = 2.0, difficulty = 5.0, reps = 2, state = FsrsScheduler.REVIEW, dueAt = now, lastReviewAt = now - 10_000L), // older than local -> keep local!
            ReviewCard("u01_b", stability = 8.5, difficulty = 4.5, reps = 3, state = FsrsScheduler.REVIEW, dueAt = now + 5 * 86_400_000L, lastReviewAt = now + 10_000L), // newer than local -> upgrade!
            ReviewCard("u02_c", stability = 0.5, difficulty = 7.0, reps = 1, state = FsrsScheduler.LEARNING, dueAt = now + 60_000L, lastReviewAt = now) // brand new -> insert!
        )
        val incomingLogs = listOf(
            ReviewLog(id = 10, wordId = "u01_a", rating = 3, quizMode = "card", reviewedAt = now), // duplicate -> skipped
            ReviewLog(id = 11, wordId = "u02_c", rating = 1, quizMode = "card", reviewedAt = now)
        )
        val incomingBookmarks = listOf(
            Bookmark("u01_a", createdAt = now - 1_000L), // duplicate
            Bookmark("u02_c", createdAt = now)
        )

        val encoded = encodeProgressBackupJson(incomingCards, incomingLogs, incomingBookmarks, exportedAt = now)
        val decoded = decodeProgressBackupJson(encoded)
        val merged = mergeProgressBackup(localCards, localLogs, localBookmarks, decoded)

        val byId = merged.cards.associateBy { it.wordId }
        assertEquals(3, byId.size)
        assertEquals(5, byId.getValue("u01_a").reps) // preserved newer local
        assertEquals(3, byId.getValue("u01_b").reps) // upgraded from backup
        assertEquals(1, byId.getValue("u02_c").reps) // inserted new
        assertEquals(2, merged.importedCardsCount)
        assertEquals(1, merged.importedLogsCount)
        assertEquals(1, merged.importedBookmarksCount)
        assertEquals(2, merged.bookmarks.size)
    }
}
