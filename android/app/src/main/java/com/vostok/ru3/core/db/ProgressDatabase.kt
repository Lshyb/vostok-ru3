package com.vostok.ru3.core.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.review.FsrsScheduler
import com.vostok.ru3.core.review.QuizMode
import com.vostok.ru3.core.review.Rating
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "review_logs",
    indices = [Index(value = ["reviewed_at"], name = "idx_review_logs_time")]
)
data class ReviewLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "word_id") val wordId: String,
    val rating: Int,
    @ColumnInfo(name = "quiz_mode") val quizMode: String,
    @ColumnInfo(name = "reviewed_at") val reviewedAt: Long,
    @ColumnInfo(name = "elapsed_ms", defaultValue = "0") val elapsedMs: Long = 0
)

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey @ColumnInfo(name = "word_id") val wordId: String,
    val note: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Dao
interface ProgressDao {
    @Query("SELECT * FROM review_cards WHERE word_id = :wordId")
    suspend fun card(wordId: String): ReviewCard?

    @Query("SELECT * FROM review_cards WHERE due_at <= :now ORDER BY due_at, word_id LIMIT :limit")
    suspend fun due(now: Long, limit: Int = 100): List<ReviewCard>

    @Query("SELECT * FROM review_cards ORDER BY due_at, word_id")
    fun observeCards(): Flow<List<ReviewCard>>

    @Query("SELECT * FROM review_cards")
    suspend fun allCards(): List<ReviewCard>

    @Upsert
    suspend fun save(card: ReviewCard)

    @Insert
    suspend fun log(entry: ReviewLog)

    @Query("SELECT * FROM review_logs WHERE reviewed_at >= :since ORDER BY reviewed_at DESC, id DESC")
    fun observeLogs(since: Long): Flow<List<ReviewLog>>

    @Query("SELECT * FROM review_logs")
    suspend fun allLogs(): List<ReviewLog>

    @Query("SELECT * FROM bookmarks ORDER BY created_at DESC, word_id")
    fun observeBookmarks(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks")
    suspend fun allBookmarks(): List<Bookmark>

    @Upsert
    suspend fun save(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE word_id = :wordId")
    suspend fun removeBookmark(wordId: String): Int
}

@Database(entities = [ReviewCard::class, ReviewLog::class, Bookmark::class], version = 1, exportSchema = false)
abstract class ProgressDatabase : RoomDatabase() {
    abstract fun progress(): ProgressDao

    suspend fun recordReview(
        wordId: String,
        rating: Rating,
        mode: QuizMode,
        elapsedMs: Long = 0,
        now: Long = System.currentTimeMillis(),
        scheduler: FsrsScheduler = FsrsScheduler()
    ): ReviewCard = withTransaction {
        require(elapsedMs >= 0)
        val dao = progress()
        val card = scheduler.review(dao.card(wordId) ?: ReviewCard(wordId), rating, now)
        dao.save(card)
        dao.log(ReviewLog(wordId = wordId, rating = rating.code, quizMode = mode.code,
            reviewedAt = now, elapsedMs = elapsedMs))
        card
    }

    suspend fun toggleBookmark(wordId: String, now: Long = System.currentTimeMillis()): Boolean =
        withTransaction {
            require(wordId.isNotBlank())
            val added = progress().removeBookmark(wordId) == 0
            if (added) progress().save(Bookmark(wordId, createdAt = now))
            added
        }

    suspend fun exportBackupJson(now: Long = System.currentTimeMillis()): String {
        val dao = progress()
        return encodeProgressBackupJson(
            cards = dao.allCards(),
            logs = dao.allLogs(),
            bookmarks = dao.allBookmarks(),
            exportedAt = now
        )
    }

    suspend fun importBackupJson(rawJson: String): BackupImportSummary {
        val payload = decodeProgressBackupJson(rawJson)
        return withTransaction {
            val dao = progress()
            val merged = mergeProgressBackup(
                existingCards = dao.allCards(),
                existingLogs = dao.allLogs(),
                existingBookmarks = dao.allBookmarks(),
                incoming = payload
            )
            merged.cards.forEach { dao.save(it) }
            merged.newLogs.forEach { dao.log(it) }
            merged.bookmarks.forEach { dao.save(it) }
            BackupImportSummary(
                importedCards = merged.importedCardsCount,
                importedLogs = merged.importedLogsCount,
                importedBookmarks = merged.importedBookmarksCount,
                totalCardsAfterMerge = merged.cards.size
            )
        }
    }

    companion object {
        fun open(context: Context): ProgressDatabase =
            Room.databaseBuilder(context.applicationContext, ProgressDatabase::class.java, "user_progress.db")
                .build()
    }
}
