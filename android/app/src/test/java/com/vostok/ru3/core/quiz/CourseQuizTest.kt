package com.vostok.ru3.core.quiz

import com.vostok.ru3.core.db.VocabularyReader
import com.vostok.ru3.core.questions
import com.vostok.ru3.ui.GrammarCategory
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class CourseQuizTest {
    @Test fun everyPackagedLessonProducesUnambiguousQuestions() = runTest {
        val file = File("src/main/assets/vostok_ru3.db")
        assumeTrue("Build the offline vocabulary asset first", file.isFile)
        val quiz = QuizEngine(Random(17))
        VocabularyReader.openFile(file).use { reader ->
            val lessons = reader.units()
            assertTrue(lessons.isNotEmpty())
            for (lesson in lessons) {
                val words = reader.unit(lesson.number)
                assertEquals(lesson.wordCount, words.size)
                for (category in GrammarCategory.entries) {
                    val questions = quiz.questions(words, category)
                    assertTrue("unit " + lesson.number + " " + category, questions.isNotEmpty())
                    for (q in questions) {
                        assertTrue(q.id, q.correctIndex in q.options.indices)
                        assertEquals(q.id, 4, q.options.map { it.lowercase().replace("\u0301", "") }.toSet().size)
                        for (option in q.options) {
                            for (part in option.lowercase().split(' ', '-')) {
                                if ('ё' !in part && part.count { it in "аеиоуыэюя" } > 1) {
                                    assertEquals(q.id + " " + part, 1, part.count { it == '\u0301' })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
