package com.vostok.ru3.core.db

import com.vostok.ru3.core.model.ReviewCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupCard(
    val wordId: String,
    val stability: Double,
    val difficulty: Double,
    val elapsedDays: Int,
    val scheduledDays: Int,
    val reps: Int,
    val lapses: Int,
    val state: Int,
    val dueAt: Long,
    val lastReviewAt: Long? = null
)

@Serializable
data class BackupLog(
    val wordId: String,
    val rating: Int,
    val quizMode: String,
    val reviewedAt: Long,
    val elapsedMs: Long = 0L
)

@Serializable
data class BackupBookmark(
    val wordId: String,
    val note: String? = null,
    val createdAt: Long
)

@Serializable
data class ProgressBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val cards: List<BackupCard>,
    val logs: List<BackupLog>,
    val bookmarks: List<BackupBookmark>
)

data class MergedProgressState(
    val cards: List<ReviewCard>,
    val newLogs: List<ReviewLog>,
    val bookmarks: List<Bookmark>,
    val importedCardsCount: Int,
    val importedLogsCount: Int,
    val importedBookmarksCount: Int
)

data class BackupImportSummary(
    val importedCards: Int,
    val importedLogs: Int,
    val importedBookmarks: Int,
    val totalCardsAfterMerge: Int
)

private val backupJson = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
}

fun encodeProgressBackupJson(
    cards: List<ReviewCard>,
    logs: List<ReviewLog>,
    bookmarks: List<Bookmark>,
    exportedAt: Long = System.currentTimeMillis()
): String {
    val payload = ProgressBackupPayload(
        exportedAt = exportedAt,
        cards = cards.map {
            BackupCard(
                wordId = it.wordId,
                stability = it.stability,
                difficulty = it.difficulty,
                elapsedDays = it.elapsedDays,
                scheduledDays = it.scheduledDays,
                reps = it.reps,
                lapses = it.lapses,
                state = it.state,
                dueAt = it.dueAt,
                lastReviewAt = it.lastReviewAt
            )
        },
        logs = logs.map {
            BackupLog(
                wordId = it.wordId,
                rating = it.rating,
                quizMode = it.quizMode,
                reviewedAt = it.reviewedAt,
                elapsedMs = it.elapsedMs
            )
        },
        bookmarks = bookmarks.map {
            BackupBookmark(
                wordId = it.wordId,
                note = it.note,
                createdAt = it.createdAt
            )
        }
    )
    return backupJson.encodeToString(payload)
}

fun decodeProgressBackupJson(rawJson: String): ProgressBackupPayload =
    backupJson.decodeFromString<ProgressBackupPayload>(rawJson)

/**
 * Merges an imported backup cleanly into existing local progress without wiping newer local reviews.
 */
fun mergeProgressBackup(
    existingCards: List<ReviewCard>,
    existingLogs: List<ReviewLog>,
    existingBookmarks: List<Bookmark>,
    incoming: ProgressBackupPayload
): MergedProgressState {
    val cardsById = existingCards.associateBy { it.wordId }.toMutableMap()
    var importedCardsCount = 0

    for (b in incoming.cards) {
        if (b.wordId.isBlank()) continue
        val candidate = ReviewCard(
            wordId = b.wordId,
            stability = b.stability,
            difficulty = b.difficulty,
            elapsedDays = b.elapsedDays,
            scheduledDays = b.scheduledDays,
            reps = b.reps,
            lapses = b.lapses,
            state = b.state,
            dueAt = b.dueAt,
            lastReviewAt = b.lastReviewAt
        )
        val current = cardsById[b.wordId]
        val shouldReplace = when {
            current == null -> true
            candidate.reps > current.reps -> true
            candidate.reps == current.reps &&
                (candidate.lastReviewAt ?: 0L) > (current.lastReviewAt ?: 0L) -> true
            else -> false
        }
        if (shouldReplace) {
            cardsById[b.wordId] = candidate
            importedCardsCount++
        }
    }

    val existingLogKeys = existingLogs.mapTo(HashSet()) {
        "${it.wordId}|${it.reviewedAt}|${it.rating}|${it.quizMode}"
    }
    val newLogs = mutableListOf<ReviewLog>()
    for (l in incoming.logs) {
        if (l.wordId.isBlank()) continue
        val key = "${l.wordId}|${l.reviewedAt}|${l.rating}|${l.quizMode}"
        if (existingLogKeys.add(key)) {
            newLogs += ReviewLog(
                wordId = l.wordId,
                rating = l.rating,
                quizMode = l.quizMode,
                reviewedAt = l.reviewedAt,
                elapsedMs = l.elapsedMs
            )
        }
    }

    val bookmarksById = existingBookmarks.associateBy { it.wordId }.toMutableMap()
    var importedBookmarksCount = 0
    for (bm in incoming.bookmarks) {
        if (bm.wordId.isBlank()) continue
        if (bm.wordId !in bookmarksById) {
            bookmarksById[bm.wordId] = Bookmark(bm.wordId, bm.note, bm.createdAt)
            importedBookmarksCount++
        }
    }

    return MergedProgressState(
        cards = cardsById.values.toList(),
        newLogs = newLogs,
        bookmarks = bookmarksById.values.toList(),
        importedCardsCount = importedCardsCount,
        importedLogsCount = newLogs.size,
        importedBookmarksCount = importedBookmarksCount
    )
}
