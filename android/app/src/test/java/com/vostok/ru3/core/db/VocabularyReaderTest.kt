package com.vostok.ru3.core.db

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.vostok.ru3.core.quiz.Category
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.questions
import com.vostok.ru3.ui.GrammarCategory
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class VocabularyReaderTest {
    @Test fun readOnlySearchAndMapping() = runTest {
        val file = File.createTempFile("vostok-test", ".db")
        try {
            val docs = File("../../docs/SCHEMA.md").readText()
            val sql = docs.substringAfter("```sql").substringBefore("```")
            BundledSQLiteDriver().open(file.path).use { db ->
                sql.lines().joinToString("\n") { it.substringBefore("--") }.split(';')
                    .filter { it.isNotBlank() }.forEach { db.execSQL(it) }
                db.execSQL("INSERT INTO units VALUES(1,'Тема','主题',1,22,1)")
                db.execSQL("""INSERT INTO words VALUES('u01_book',1,'книга','кни́га','noun',
                    '图书',NULL,'audio/words/u01_book.mp3',0,
                    '{"noun":{"gender":"f","animacy":"inanimate","singular":{"gen":"кни́ги"}}}')""")
                db.execSQL("INSERT INTO fts_words VALUES('u01_book','книга','图书')")
                db.execSQL("INSERT INTO phrases VALUES('p','u01_book','кни́га','书',NULL,'wordlist')")
                db.execSQL("INSERT INTO examples VALUES('e',1,'Кни́га.','书。','text',NULL,1,NULL)")
                db.execSQL("INSERT INTO word_examples VALUES('u01_book','e')")
            }
            VocabularyReader.openFile(file).use { reader ->
                assertEquals(1, reader.units().single().wordCount)
                val word = reader.word("u01_book")!!
                assertEquals("кни́ги", word.morphology?.noun?.singular?.gen)
                assertEquals("p", word.phrases.single().id)
                assertNull(word.examples.single().speakerGender)
                assertEquals(1, word.examples.single().pageNum)
                assertEquals(word, reader.search("КНИ́").single())
                assertEquals(word, reader.search("书").single())
                assertTrue(reader.search("книга", unit = 2).isEmpty())
                assertTrue(reader.search("\" OR *").isEmpty())
                assertNull(reader.word("unknown"))
            }
        } finally {
            file.delete()
        }
    }

    @Test fun inspectPackagedLessonWhenAvailable() = runTest {
        val asset = File("src/main/assets/vostok_ru3.db")
        if (!asset.exists()) return@runTest
        VocabularyReader.openFile(asset).use { reader ->
            val words = reader.unit(1)
            assertEquals(reader.units().first { it.number == 1 }.wordCount, words.size)
            assertTrue(words.isNotEmpty())
            val quiz = QuizEngine(Random(42))
            assertEquals(Category.entries.toSet(), words.flatMap { quiz.forms(it) }.map { it.category }.toSet())
            assertTrue(words.all { quiz.audioChoice(it, words) != null })
            for (category in GrammarCategory.entries) {
                val questions = quiz.questions(words, category)
                assertTrue(questions.isNotEmpty())
                assertTrue(questions.all { it.category == category && it.options.distinct().size == 4 })
                if (category == GrammarCategory.ADJ_DEGREE) {
                    assertTrue(questions.all { it.promptZh.contains("比较级") || it.promptZh.contains("最高级") })
                }
            }
            assertTrue(words.flatMap { it.examples }.isNotEmpty())
            assertTrue(words.flatMap { it.phrases }.isNotEmpty())
        }
    }
}
