package com.vostok.ru3.core.db

import android.content.Context
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import com.vostok.ru3.core.model.ExamDrill
import com.vostok.ru3.core.model.ExampleSentence
import com.vostok.ru3.core.model.GrammarGuide
import com.vostok.ru3.core.model.GrammarGuideExample
import com.vostok.ru3.core.model.Phrase
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.model.WordMorphology
import com.vostok.ru3.core.model.WordRelation
import java.io.Closeable
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class UnitInfo(
    val number: Int, val titleRu: String, val titleZh: String,
    val firstPage: Int?, val lastPage: Int?, val wordCount: Int
)

/** One read-only connection. All statements and their cursors stay inside the lock. */
class VocabularyReader private constructor(private val db: SQLiteConnection) : Closeable {
    private val lock = Any()
    private var closed = false

    private suspend fun <T> read(block: () -> T): T = withContext(Dispatchers.IO) {
        synchronized(lock) {
            check(!closed) { "VocabularyReader is closed" }
            block()
        }
    }

    private fun <T> query(
        sql: String, args: List<String> = emptyList(), row: SQLiteStatement.() -> T
    ): List<T> = db.prepare(sql).use { stmt ->
        args.forEachIndexed { i, value -> stmt.bindText(i + 1, value) }
        buildList { while (stmt.step()) add(stmt.row()) }
    }

    private fun SQLiteStatement.stringOrNull(i: Int) = if (isNull(i)) null else getText(i)
    private fun SQLiteStatement.intOrNull(i: Int) = if (isNull(i)) null else getLong(i).toInt()

    suspend fun units(): List<UnitInfo> = read {
        query("SELECT unit_number,title_ru,title_zh,book_page_start,book_page_end,word_count FROM units ORDER BY unit_number") {
            UnitInfo(getLong(0).toInt(), getText(1), getText(2), intOrNull(3), intOrNull(4), getLong(5).toInt())
        }
    }

    suspend fun word(id: String): Word? = read { words("w.id = ?", listOf(id)).singleOrNull() }

    suspend fun unit(number: Int): List<Word> = read { words("w.unit = ?", listOf(number.toString())) }

    suspend fun examDrills(unit: Int? = null): List<ExamDrill> = read {
        val where = if (unit != null && unit > 0) "WHERE unit = ?" else ""
        val args = if (unit != null && unit > 0) listOf(unit.toString()) else emptyList()
        query(
            """SELECT id,unit,drill_type,section,page_num,title,prompt_text,
                answer_ru_stressed,answer_zh,grammar_note,linked_word_ids_json,audio_path
                FROM exam_drills $where ORDER BY unit, rowid""",
            args
        ) {
            val linkedJson = getText(10)
            val linked = runCatching { Json.decodeFromString<List<String>>(linkedJson) }.getOrDefault(emptyList())
            ExamDrill(
                id = getText(0),
                unit = getLong(1).toInt(),
                drillType = getText(2),
                section = getText(3),
                pageNum = intOrNull(4),
                title = getText(5),
                promptText = getText(6),
                answerRuStressed = getText(7),
                answerZh = getText(8),
                grammarNote = stringOrNull(9),
                linkedWordIds = linked,
                audioPath = stringOrNull(11)
            )
        }
    }

    suspend fun grammarGuides(unit: Int? = null): List<GrammarGuide> = read {
        val where = if (unit != null && unit > 0) "WHERE unit = ?" else ""
        val args = if (unit != null && unit > 0) listOf(unit.toString()) else emptyList()
        val lenientJson = Json { ignoreUnknownKeys = true }
        query(
            """SELECT id,unit,title,textbook_pages,huang_ying_ref,summary_md,
                key_rules_json,examples_json,related_units_json
                FROM grammar_guides $where ORDER BY unit, rowid""",
            args
        ) {
            val rules = runCatching {
                lenientJson.decodeFromString<List<String>>(getText(6))
            }.getOrDefault(emptyList())
            val examples = runCatching {
                lenientJson.decodeFromString<List<GrammarGuideExample>>(getText(7))
            }.getOrDefault(emptyList())
            val related = runCatching {
                lenientJson.decodeFromString<List<Int>>(getText(8))
            }.getOrDefault(emptyList())
            GrammarGuide(
                id = getText(0),
                unit = getLong(1).toInt(),
                title = getText(2),
                textbookPages = getText(3),
                huangYingRef = getText(4),
                summaryMd = getText(5),
                keyRules = rules,
                examples = examples,
                relatedUnits = related
            )
        }
    }

    private val hasFts by lazy {
        query("SELECT sqlite_compileoption_used('ENABLE_FTS5')") { getLong(0) == 1L }.single()
    }

    suspend fun search(text: String, unit: Int? = null, limit: Int = 50): List<Word> = read {
        require(limit in 1..500)
        val term = text.trim().lowercase().replace("\u0301", "")
        val conditions = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (unit != null && unit > 0) {
            conditions += "w.unit = ?"
            args += unit.toString()
        }
        if (term.isNotEmpty()) {
            val matches = mutableListOf<String>()
            if (hasFts && term.any { it.isLetterOrDigit() }) {
                matches += "w.id IN (SELECT word_id FROM fts_words WHERE fts_words MATCH ?)"
                args += "\"" + term.replace("\"", "\"\"") + "\"*"
            }
            // unicode61 does not segment Chinese substrings. Also accept е for ё.
            matches += "instr(replace(w.lemma,'ё','е'), ?) > 0"
            matches += "instr(w.meaning_zh, ?) > 0"
            args += term.replace('ё', 'е')
            args += term
            conditions += matches.joinToString(" OR ", "(", ")")
        }
        words(conditions.joinToString(" AND ").ifEmpty { "1" }, args, limit)
    }

    private fun words(where: String, args: List<String>, limit: Int = -1): List<Word> {
        val entries = query(
            """SELECT w.id,w.unit,w.lemma,w.lemma_stressed,w.pos,w.meaning_zh,w.textbook_note,
                w.audio_path,w.morphology_verified,w.morphology_json
                FROM words w WHERE $where ORDER BY w.rowid LIMIT $limit""", args
        ) {
            Word(
                id = getText(0), unit = getLong(1).toInt(), lemma = getText(2),
                lemmaStressed = getText(3), pos = getText(4), meaningZh = getText(5),
                textbookNote = stringOrNull(6), audioPath = stringOrNull(7),
                morphologyVerified = getLong(8) != 0L,
                morphology = stringOrNull(9)?.let { Json.decodeFromString<WordMorphology>(it) }
            )
        }
        // Keep IN lists below SQLite's parameter limit and avoid per-word queries.
        return entries.chunked(500).flatMap { batch ->
            val ids = batch.map { it.id }
            val marks = ids.joinToString(",") { "?" }
            val phrases = query(
                """SELECT word_id,id,ru_stressed,zh,audio_path,source FROM phrases
                    WHERE word_id IN ($marks) ORDER BY rowid""", ids
            ) {
                getText(0) to Phrase(getText(1), getText(2), getText(3), stringOrNull(4), getText(5))
            }.groupBy({ it.first }, { it.second })
            val examples = query(
                """SELECT we.word_id,e.id,e.ru_stressed,e.zh,e.source,e.speaker_gender,e.page_num,e.audio_path,e.unit
                    FROM word_examples we JOIN examples e ON e.id=we.example_id
                    WHERE we.word_id IN ($marks) ORDER BY we.rowid""", ids
            ) {
                getText(0) to ExampleSentence(getText(1), getText(2), getText(3), getText(4),
                    stringOrNull(5), intOrNull(6), stringOrNull(7), intOrNull(8))
            }.groupBy({ it.first }, { it.second })
            val relations = query(
                """SELECT wr.source_word_id, wr.target_word_id, t.lemma_stressed, t.unit, t.meaning_zh, wr.relation_type, wr.note_zh
                    FROM word_relations wr JOIN words t ON t.id = wr.target_word_id
                    WHERE wr.source_word_id IN ($marks) ORDER BY wr.rowid""", ids
            ) {
                getText(0) to WordRelation(
                    targetWordId = getText(1),
                    targetLemmaStressed = getText(2),
                    targetUnit = getLong(3).toInt(),
                    targetMeaningZh = getText(4),
                    relationType = getText(5),
                    noteZh = getText(6)
                )
            }.groupBy({ it.first }, { it.second })
            batch.map {
                it.copy(
                    phrases = phrases[it.id].orEmpty(),
                    examples = examples[it.id].orEmpty(),
                    relations = relations[it.id].orEmpty()
                )
            }
        }
    }

    override fun close() = synchronized(lock) {
        if (!closed) {
            closed = true
            db.close()
        }
    }

    companion object {
        private const val ASSET = "vostok_ru3.db"

        fun openFile(file: File): VocabularyReader = VocabularyReader(
            BundledSQLiteDriver().open(file.absolutePath, SQLITE_OPEN_READONLY)
        )

        suspend fun open(context: Context): VocabularyReader = withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val dir = app.noBackupFilesDir
            // Updates get a fresh copy even when a debug APK keeps its versionCode.
            val updated = File(app.applicationInfo.sourceDir).lastModified()
            val target = File(dir, "vostok_ru3-$updated.db")
            synchronized(this@Companion) {
                if (!target.isFile) {
                    val tmp = File.createTempFile("vocab-", ".db", dir)
                    try {
                        app.assets.open(ASSET).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                        openFile(tmp).use { reader ->
                            check(reader.query("PRAGMA quick_check") { getText(0) } == listOf("ok"))
                        }
                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                        dir.listFiles()?.filter {
                            it != target && it.name.matches(Regex("vostok_ru3-\\d+\\.db"))
                        }?.forEach { it.delete() }
                    } finally {
                        tmp.delete()
                    }
                }
            }
            openFile(target)
        }
    }
}
