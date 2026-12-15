package com.vostok.ru3.core.db

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.vostok.ru3.core.audio.lessonAudioUri
import com.vostok.ru3.core.quiz.Category
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.questions
import com.vostok.ru3.ui.ExamDrillType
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
                db.execSQL("INSERT INTO units VALUES(2,'Тема2','主题2',23,44,1)")
                db.execSQL("""INSERT INTO words VALUES('u01_book',1,'книга','кни́га','noun',
                    '图书',NULL,'audio/words/u01_book.mp3',0,
                    '{"noun":{"gender":"f","animacy":"inanimate","singular":{"gen":"кни́ги"}}}')""")
                db.execSQL("""INSERT INTO words VALUES('u02_read',2,'читать','чита́ть','verb',
                    '阅读',NULL,'audio/words/u02_read.mp3',0,NULL)""")
                db.execSQL("INSERT INTO fts_words VALUES('u01_book','книга','图书')")
                db.execSQL("INSERT INTO fts_words VALUES('u02_read','читать','阅读')")
                db.execSQL("INSERT INTO phrases VALUES('p','u01_book','кни́га','书',NULL,'wordlist')")
                db.execSQL("INSERT INTO examples VALUES('e',1,'Кни́га.','书。','text',NULL,1,NULL)")
                db.execSQL("INSERT INTO word_examples VALUES('u01_book','e')")
                db.execSQL("INSERT INTO word_relations VALUES('u01_book','u02_read','topic_link','主题串联')")
                db.execSQL("""INSERT INTO exam_drills VALUES('u01_sb_1',1,'sentence_builder','grammar',21,
                    '连词成句 1','книга, читать','Чита́ю кни́гу.','我在读书。','第四格','["u01_book","u02_read"]',
                    'audio/drills/u01_sb_1.mp3')""")
                db.execSQL("""INSERT INTO grammar_guides VALUES('u01_g01',1,'动词不定式','pp. 9-12',
                    '第六章 §2 (pp. 160-163)','不定式概述','["规则一"]','[{"ru_stressed":"Чита́ть интере́сно.","zh":"读书很有趣。"}]','[2]')""")
            }
            VocabularyReader.openFile(file).use { reader ->
                assertEquals(2, reader.units().size)
                assertEquals(1, reader.units().first().wordCount)
                val word = reader.word("u01_book")!!
                assertEquals("кни́ги", word.morphology?.noun?.singular?.gen)
                assertEquals("p", word.phrases.single().id)
                assertNull(word.examples.single().speakerGender)
                assertEquals(1, word.examples.single().pageNum)
                assertEquals(1, word.examples.single().unit)
                assertEquals("u02_read", word.relations.single().targetWordId)
                assertEquals(word, reader.search("КНИ́").single())
                assertEquals(word, reader.search("书").single())
                assertEquals(2, reader.search("", unit = 0).size)
                assertTrue(reader.search("книга", unit = 2).isEmpty())
                assertTrue(reader.search("\" OR *").isEmpty())
                val drill = reader.examDrills(1).single()
                assertEquals("u01_sb_1", drill.id)
                assertEquals("asset:///audio/drills/u01_sb_1.mp3", lessonAudioUri(drill.audioPath))
                assertEquals(listOf("u01_book", "u02_read"), reader.examDrills(null).single().linkedWordIds)
                assertEquals("u01_g01", reader.grammarGuides(1).single().id)
                assertEquals(listOf(2), reader.grammarGuides(null).single().relatedUnits)
                assertNull(reader.word("unknown"))
            }
        } finally {
            file.delete()
        }
    }

    @Test fun acceptOnlyPackagedLessonAudio() {
        for (directory in listOf("words", "phrases", "examples", "drills")) {
            val path = "audio/$directory/u01_test_00.mp3"
            assertEquals("asset:///$path", lessonAudioUri(path))
        }
        for (invalid in listOf(
            null, "", "audio/drills/../other.mp3", "audio/drills/%2e%2e.mp3",
            "audio/other/u01.mp3", "audio/drills/u01.wav", "audio/drills/u01.mp3?extra",
            "https://example.com/audio/drills/u01.mp3", "file:///audio/drills/u01.mp3",
        )) assertNull(lessonAudioUri(invalid))
    }

    @Test fun inspectPackagedLessonWhenAvailable() = runTest {
        val asset = File("src/main/assets/vostok_ru3.db")
        if (!asset.exists()) return@runTest
        VocabularyReader.openFile(asset).use { reader ->
            val allUnits = reader.units()
            assertEquals(12, allUnits.size)
            for (info in allUnits) {
                val unitWords = reader.unit(info.number)
                assertEquals(info.wordCount, unitWords.size)
                assertTrue(unitWords.isNotEmpty())
            }
            assertEquals(24, reader.grammarGuides(null).size)
            val allDrills = reader.examDrills(null)
            assertEquals(1499, allDrills.size)
            val drillsByUnitAndType = allDrills.groupBy { it.unit to it.drillType }
            for (u in 1..12) {
                for (type in ExamDrillType.entries) {
                    assertTrue(
                        "Unit $u missing ${type.dbValue}",
                        drillsByUnitAndType[u to type.dbValue].orEmpty().isNotEmpty()
                    )
                }
            }
            val loadedUnitsWords = allUnits.flatMap { reader.unit(it.number) }
            assertEquals(433, loadedUnitsWords.sumOf { it.phrases.size })
            assertTrue(loadedUnitsWords.any { it.relations.isNotEmpty() })
            for (drill in allDrills) {
                drill.audioPath?.let { assertNotNull(drill.id, lessonAudioUri(it)) }
            }
            val words = reader.unit(1)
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
