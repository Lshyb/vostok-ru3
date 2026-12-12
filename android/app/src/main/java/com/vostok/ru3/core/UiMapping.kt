package com.vostok.ru3.core

import com.vostok.ru3.core.db.ReviewLog
import com.vostok.ru3.core.db.UnitInfo
import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.quiz.Category
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.review.FsrsScheduler
import com.vostok.ru3.ui.GrammarCategory
import com.vostok.ru3.ui.GrammarQuestion
import com.vostok.ru3.ui.GrammarQuizUiState
import com.vostok.ru3.ui.ProgressUiState
import com.vostok.ru3.ui.StudyCardItem
import com.vostok.ru3.ui.UnitMastery
import java.time.Instant
import java.time.ZoneId

internal fun QuizEngine.studyDeck(
    pool: List<Word>, cards: Map<String, ReviewCard>, now: Long, newLimit: Int
): List<StudyCardItem> {
    val due = pool.filter { (cards[it.id]?.dueAt ?: Long.MAX_VALUE) <= now }
        .sortedBy { cards.getValue(it.id).dueAt }
    val fresh = pool.filter { it.id !in cards }.take(newLimit.coerceAtLeast(0))
    return (due + fresh).mapNotNull { word ->
        val choice = audioChoice(word, pool) ?: return@mapNotNull null
        StudyCardItem(word, choice.options, choice.correctIndex)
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
    return ProgressUiState(
        studiedToday = byDay[today].orEmpty().map { it.wordId }.distinct().size,
        dueCount = cards.count { it.dueAt <= now && it.wordId in words },
        streakDays = streak,
        unitMasteries = info.map { UnitMastery(it.number, it.titleZh, mastered[it.number] ?: 0, it.wordCount) },
        bookmarkedWords = bookmarks.mapNotNull { words[it] }
    )
}
