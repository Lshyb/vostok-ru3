package com.vostok.ru3.core

import com.vostok.ru3.core.db.ReviewLog
import com.vostok.ru3.core.db.UnitInfo
import com.vostok.ru3.core.model.CaseMap
import com.vostok.ru3.core.model.NounMorphology
import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.model.WordMorphology
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.review.FsrsScheduler
import com.vostok.ru3.ui.GrammarCategory
import com.vostok.ru3.ui.GrammarQuizUiState
import java.time.ZoneId
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class UiMappingTest {
    private val engine = QuizEngine(Random(10))
    private val pool = (1..6).map {
        Word("u01_item_$it", 1, "word$it", "word$it", "noun", "释义$it",
            audioPath = "audio/words/u01_item_$it.mp3")
    }

    @Test fun overdueFirstAndLimitsFreshCards() {
        val reviews = listOf(300L, 200L, 20L).mapIndexed { i, due ->
            ReviewCard(pool[i].id, dueAt = due)
        }.associateBy { it.wordId }
        val deck = engine.studyDeck(pool, reviews, now = 250L, newLimit = 1)
        assertEquals(listOf(pool[2], pool[1], pool[3]), deck.map { it.word })
        assertTrue(deck.all { it.options[it.correctOptionIndex] == it.word.meaningZh })
    }

    @Test fun grammarSelectionRejectsDuplicateTapsAndWrapsSafely() {
        val book = pool.first().copy(lemma = "книга", lemmaStressed = "кни́га", morphology =
            WordMorphology(noun = NounMorphology("f", "inanimate",
                singular = CaseMap("кни́га", "кни́ги", "кни́ге", "кни́гу", "кни́гой", "кни́ге"))))
        val questions = engine.questions(listOf(book), GrammarCategory.NOUN_DECLENSION)
        assertTrue(engine.questions(listOf(book), GrammarCategory.VERB_CONJUGATION).isEmpty())
        val state = GrammarQuizUiState(questions = questions)
        val key = questions.single().correctIndex
        val answered = state.answer(key)
        assertSame(answered, answered.answer(key))
        assertSame(state, state.answer(-1))
        assertEquals(1, answered.streak)
        val next = answered.next()
        assertEquals(0, next.currentIndex)
        assertNull(next.selectedIndex)
        val wrong = next.answer((key + 1) % 4)
        assertEquals(0, wrong.streak)
        assertEquals(2, wrong.totalAnswered)
        assertEquals(1, wrong.correctCount)
        assertSame(state, state.next())
    }

    @Test fun progressCountsDistinctWordsAndConsecutiveLocalDays() {
        val day = FsrsScheduler.DAY
        val now = java.time.Instant.parse("2026-12-12T16:30:00Z").toEpochMilli()
        val logs = listOf(now, now, now - 3_600_000, now - 3 * day).map {
            ReviewLog(wordId = pool.first().id, rating = 3, quizMode = "card", reviewedAt = it)
        }
        val snapshot = progressSnapshot(
            listOf(UnitInfo(1, "Тема", "主题", 1, 22, pool.size)), pool.associateBy { it.id },
            listOf(ReviewCard(pool[0].id, state = 2, stability = 24.0, dueAt = now),
                ReviewCard("removed", dueAt = now)),
            logs, listOf(pool[1].id, "removed"), now, ZoneId.of("Asia/Shanghai")
        )
        assertEquals(1, snapshot.studiedToday)
        assertEquals(2, snapshot.streakDays)
        assertEquals(1, snapshot.unitMasteries.single().mastered)
        assertEquals(1, snapshot.dueCount)
        assertEquals(listOf(pool[1]), snapshot.bookmarkedWords)
    }
}
