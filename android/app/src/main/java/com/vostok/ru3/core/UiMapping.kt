package com.vostok.ru3.core

import com.vostok.ru3.core.db.ReviewLog
import com.vostok.ru3.core.db.UnitInfo
import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.quiz.Category
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.review.FsrsScheduler
import com.vostok.ru3.core.review.LEARNING_LOOKAHEAD_MS
import com.vostok.ru3.core.review.Rating
import com.vostok.ru3.core.review.classifyWordLevel
import com.vostok.ru3.core.review.computeRatingHints
import com.vostok.ru3.core.review.formatNextDueZh
import com.vostok.ru3.ui.GrammarCategory
import com.vostok.ru3.ui.GrammarQuestion
import com.vostok.ru3.ui.GrammarQuizUiState
import com.vostok.ru3.ui.LevelWordItem
import com.vostok.ru3.ui.ProgressUiState
import com.vostok.ru3.ui.StudyCardItem
import com.vostok.ru3.ui.UnitMastery
import com.vostok.ru3.ui.WordMasteryLevel
import java.time.Instant
import java.time.ZoneId

internal fun QuizEngine.studyDeck(
    pool: List<Word>,
    cards: Map<String, ReviewCard>,
    now: Long,
    newLimit: Int,
    latestRatings: Map<String, Int> = emptyMap(),
    scheduler: FsrsScheduler = FsrsScheduler()
): List<StudyCardItem> {
    fun urgencyRank(wordId: String): Int {
        val card = cards[wordId] ?: return 3
        val last = latestRatings[wordId]
        return when {
            last == Rating.AGAIN.code || card.state == FsrsScheduler.RELEARNING -> 0
            last == Rating.HARD.code || card.state == FsrsScheduler.LEARNING -> 1
            else -> 2
        }
    }

    val immediateDue = pool.filter { (cards[it.id]?.dueAt ?: Long.MAX_VALUE) <= now }
        .sortedWith(compareBy<Word> { urgencyRank(it.id) }.thenBy { cards.getValue(it.id).dueAt })

    val pendingLearning = pool.filter { word ->
        val c = cards[word.id] ?: return@filter false
        (c.state == FsrsScheduler.LEARNING || c.state == FsrsScheduler.RELEARNING) &&
            c.dueAt in (now + 1)..(now + LEARNING_LOOKAHEAD_MS)
    }.sortedWith(compareBy<Word> { urgencyRank(it.id) }.thenBy { cards.getValue(it.id).dueAt })

    val fresh = pool.filter { it.id !in cards }.take(newLimit.coerceAtLeast(0))

    // Interleave pending AGAIN/HARD learning cards with fresh cards at a 1-per-3 cadence.
    val pacedTail = if (pendingLearning.isEmpty()) {
        fresh
    } else {
        buildList {
            var pIdx = 0
            var sincePending = 0
            for (word in fresh) {
                add(word)
                sincePending++
                if (sincePending >= 3 && pIdx < pendingLearning.size) {
                    add(pendingLearning[pIdx++])
                    sincePending = 0
                }
            }
            while (pIdx < pendingLearning.size) {
                add(pendingLearning[pIdx++])
            }
        }
    }

    val ordered = immediateDue + pacedTail
    return ordered.mapNotNull { word ->
        val card = cards[word.id]
        val choice = audioChoice(word, pool) ?: return@mapNotNull null
        val tag = when {
            card == null -> null
            latestRatings[word.id] == Rating.AGAIN.code || card.state == FsrsScheduler.RELEARNING -> "重来巩固"
            latestRatings[word.id] == Rating.HARD.code || card.state == FsrsScheduler.LEARNING -> "困难复习"
            else -> "到期复习"
        }
        StudyCardItem(
            word = word,
            options = choice.options,
            correctOptionIndex = choice.correctIndex,
            reviewTag = tag,
            ratingHints = computeRatingHints(card, repeatCount = 0, now = now, scheduler = scheduler)
        )
    }
}

internal fun QuizEngine.focusedLevelDeck(
    levelWords: List<Word>,
    distractorPool: List<Word>,
    cards: Map<String, ReviewCard>,
    level: WordMasteryLevel,
    now: Long,
    scheduler: FsrsScheduler = FsrsScheduler()
): List<StudyCardItem> = levelWords.mapNotNull { word ->
    val choicePool = if (distractorPool.size >= 4) distractorPool else levelWords
    val choice = audioChoice(word, choicePool) ?: return@mapNotNull null
    StudyCardItem(
        word = word,
        options = choice.options,
        correctOptionIndex = choice.correctIndex,
        reviewTag = "${level.labelZh}专项复习",
        ratingHints = computeRatingHints(cards[word.id], repeatCount = 0, now = now, scheduler = scheduler)
    )
}

/**
 * Starts another voluntary round of fresh words (bypassing the daily 30-word limit), or falls
 * back to reviewing the weakest studied words when all words in the scope have been studied.
 */
internal fun QuizEngine.nextFreshRoundDeck(
    pool: List<Word>,
    cards: Map<String, ReviewCard>,
    now: Long,
    latestRatings: Map<String, Int> = emptyMap(),
    roundSize: Int = 20,
    scheduler: FsrsScheduler = FsrsScheduler()
): List<StudyCardItem> {
    val freshCount = pool.count { it.id !in cards }
    return if (freshCount > 0) {
        studyDeck(
            pool = pool,
            cards = cards,
            now = now,
            newLimit = minOf(roundSize, freshCount),
            latestRatings = latestRatings,
            scheduler = scheduler
        )
    } else {
        reviewStudiedRoundDeck(pool, cards, now, latestRatings, roundSize, scheduler)
    }
}

/**
 * Builds a focused review round of already-studied words in the scope, prioritizing AGAIN -> HARD
 * -> lowest stability -> earliest dueAt so weak words are reinforced first.
 */
internal fun QuizEngine.reviewStudiedRoundDeck(
    pool: List<Word>,
    cards: Map<String, ReviewCard>,
    now: Long,
    latestRatings: Map<String, Int> = emptyMap(),
    roundSize: Int = 20,
    scheduler: FsrsScheduler = FsrsScheduler()
): List<StudyCardItem> {
    val studied = pool.filter { word ->
        val c = cards[word.id]
        c != null && (c.reps > 0 || word.id in latestRatings)
    }.ifEmpty { pool }

    val ordered = studied.sortedWith(
        compareBy<Word>(
            { w ->
                val r = latestRatings[w.id]
                val c = cards[w.id]
                when {
                    r == Rating.AGAIN.code || c?.state == FsrsScheduler.RELEARNING -> 0
                    r == Rating.HARD.code || c?.state == FsrsScheduler.LEARNING -> 1
                    else -> 2
                }
            },
            { w -> cards[w.id]?.stability ?: Double.MAX_VALUE },
            { w -> cards[w.id]?.dueAt ?: Long.MAX_VALUE }
        )
    ).take(roundSize)

    return ordered.mapNotNull { word ->
        val card = cards[word.id]
        val choice = audioChoice(word, pool) ?: return@mapNotNull null
        StudyCardItem(
            word = word,
            options = choice.options,
            correctOptionIndex = choice.correctIndex,
            reviewTag = "新一轮强化",
            ratingHints = computeRatingHints(card, repeatCount = 0, now = now, scheduler = scheduler)
        )
    }
}

internal fun QuizEngine.questions(pool: List<Word>, category: GrammarCategory?): List<GrammarQuestion> {
    val requested = category?.let { Category.valueOf(it.name) }
    return pool.shuffled().mapNotNull { word ->
        val question = cloze(word, requested) ?: return@mapNotNull null
        if (question.options.isEmpty()) return@mapNotNull null
        val form = question.form
        val label = if (form.key in listOf("declension.m.acc", "declension.pl.acc")) {
            form.labelZh + "（非动物）"
        } else form.labelZh
        val note = if (word.morphologyVerified) "" else "（自动生成，待核）"
        GrammarQuestion(
            id = word.id + "/" + form.key,
            category = GrammarCategory.valueOf(form.category.name),
            promptZh = "请选择对应词形（$label）",
            stemRuStressed = word.lemmaStressed,
            contextRuStressed = question.context,
            options = question.options,
            correctIndex = question.correctIndex,
            explanationZh = word.lemmaStressed + " · " + label + " → " + form.answer + note,
            audioPath = word.audioPath
        )
    }
}

internal fun GrammarQuizUiState.answer(index: Int): GrammarQuizUiState {
    val question = currentQuestion ?: return this
    if (selectedIndex != null || index !in question.options.indices) return this
    val correct = index == question.correctIndex
    return copy(
        selectedIndex = index, streak = if (correct) streak + 1 else 0,
        correctCount = correctCount + if (correct) 1 else 0, totalAnswered = totalAnswered + 1
    )
}

internal fun GrammarQuizUiState.next(): GrammarQuizUiState =
    if (questions.isEmpty() || selectedIndex == null) this
    else copy(currentIndex = (currentIndex + 1) % questions.size, selectedIndex = null)

internal fun progressSnapshot(
    info: List<UnitInfo>, words: Map<String, Word>, cards: List<ReviewCard>,
    logs: List<ReviewLog>, bookmarks: List<String>, now: Long, zone: ZoneId = ZoneId.systemDefault()
): ProgressUiState {
    fun localDay(time: Long) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = localDay(now)
    val byDay = logs.groupBy { localDay(it.reviewedAt) }
    var cursor = if (today in byDay) today else today.minusDays(1)
    var streak = 0
    while (cursor in byDay) {
        streak++
        cursor = cursor.minusDays(1)
    }
    val mastered = cards.filter { it.state == FsrsScheduler.REVIEW && it.stability >= 21.0 }
        .groupingBy { words[it.wordId]?.unit }.eachCount()

    val latestRatings = mutableMapOf<String, Int>()
    for (entry in logs.sortedWith(compareByDescending<ReviewLog> { it.reviewedAt }.thenByDescending { it.id })) {
        latestRatings.putIfAbsent(entry.wordId, entry.rating)
    }

    val buckets = WordMasteryLevel.entries.associateWith { mutableListOf<Pair<Long, LevelWordItem>>() }
    for (card in cards) {
        val word = words[card.wordId] ?: continue
        if (card.reps == 0 && card.state == FsrsScheduler.NEW && card.wordId !in latestRatings) continue
        val level = classifyWordLevel(card, latestRatings[card.wordId])
        val item = LevelWordItem(
            word = word,
            level = level,
            reps = card.reps,
            lapses = card.lapses,
            stabilityDays = card.stability,
            nextDueLabelZh = formatNextDueZh(card.dueAt, now)
        )
        buckets.getValue(level).add(card.dueAt to item)
    }
    val wordsByLevel = buckets.mapValues { (_, list) ->
        list.sortedWith(compareBy<Pair<Long, LevelWordItem>> { it.first }.thenBy { it.second.word.unit })
            .map { it.second }
    }

    return ProgressUiState(
        studiedToday = byDay[today].orEmpty().map { it.wordId }.distinct().size,
        dueCount = cards.count { it.dueAt <= now && it.wordId in words },
        streakDays = streak,
        unitMasteries = info.map { UnitMastery(it.number, it.titleZh, mastered[it.number] ?: 0, it.wordCount) },
        bookmarkedWords = bookmarks.mapNotNull { words[it] },
        wordsByLevel = wordsByLevel
    )
}
