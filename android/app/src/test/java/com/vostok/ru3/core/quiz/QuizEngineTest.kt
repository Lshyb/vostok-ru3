package com.vostok.ru3.core.quiz

import com.vostok.ru3.core.model.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class QuizEngineTest {
    private val quiz = QuizEngine(Random(17))
    private val book = Word("u01_kniga_noun", 1, "книга", "кни́га", "noun", "书",
        audioPath = "audio/words/u01_kniga_noun.mp3",
        morphology = WordMorphology(noun = NounMorphology("f", "inanimate",
            singular = CaseMap("кни́га", "кни́ги", "кни́ге", "кни́гу", "кни́гой", "кни́ге"))),
        examples = listOf(ExampleSentence("line", "Я чита́ю кни́гу.", "我读书。", "dialogue")))

    @Test fun clozeUsesWholeWordAndIgnoresStressOnlyWhenRequested() {
        val q = quiz.cloze(book, Category.NOUN_DECLENSION, "singular.acc")!!
        assertEquals("Я чита́ю ____.", q.context)
        assertEquals("кни́гу", q.options[q.correctIndex])
        assertEquals(4, q.options.distinct().size)
        assertTrue(q.accepts(" КНИГУ "))
        assertFalse(q.accepts("книгу", requireStress = true))
        assertFalse(q.accepts("кни́ге"))
        assertFalse(q.morphologyVerified)
        assertNull(quiz.cloze(book, Category.VERB_CONJUGATION))
        assertNull(quiz.cloze(book, key = "plural.gen"))
    }

    @Test fun missingFormsAndUnstressedCandidatesAreSkipped() {
        val adj = book.copy(morphology = WordMorphology(adj = AdjMorphology(
            declension = AdjDeclension(CaseMap(nom = "зелёный"), CaseMap(), CaseMap(), CaseMap()),
            comparative = DegreeForms(simple = "зеленее"),
            superlative = DegreeForms(compound = "са́мый зелёный")
        )))
        assertEquals(listOf("зелёный", "са́мый зелёный"), quiz.forms(adj).map { it.answer })
        val cloze = quiz.cloze(adj, Category.ADJ_DEGREE)!!
        assertEquals("superlative.compound", cloze.form.key)
        assertTrue(cloze.options.isEmpty())
        assertEquals(-1, cloze.correctIndex)
        assertNull(quiz.cloze(book.copy(morphology = null)))
    }

    @Test fun rejectsBrokenAccentsAndIndeclinableParadigms() {
        val table = CaseMap("кни́га", "кн́иги", "кни́ге́", "ёлка́", "рок-группа", "кни́ге")
        val noun = NounMorphology("f", "inanimate", singular = table)
        val item = book.copy(morphology = WordMorphology(noun = noun))
        assertEquals(listOf("кни́га", "кни́ге"), quiz.forms(item).map { it.answer })
        val fixed = item.copy(morphology = WordMorphology(noun = noun.copy(indeclinable = true)))
        assertTrue(quiz.forms(fixed).isEmpty())
    }

    @Test fun indicativeAndCommandCannotBothPassAsTheAnswer() {
        val verb = book.copy(morphology = WordMorphology(verb = VerbMorphology(
            aspect = "impf", past = ShortFormsMap(), presentOrFuture = ConjugationForms(
                sg1 = "ношу́", sg2 = "но́сишь", sg3 = "но́сит", pl2 = "но́сите"
            ), imperative = ImperativeForms(pl = "носи́те"),
            participles = ParticipleForms(), gerunds = GerundForms()
        )))
        val q = quiz.cloze(verb, Category.VERB_CONJUGATION, "imperative.pl")!!
        assertEquals(4, q.options.size)
        assertEquals(listOf("носи́те"), q.options.filter { q.accepts(it) })
        assertFalse("но́сите" in q.options)
    }

    @Test fun keepsVerbAndParticipleSlotsSeparate() {
        val verb = book.copy(morphology = WordMorphology(verb = VerbMorphology(
            aspect = "impf", past = ShortFormsMap(), presentOrFuture = ConjugationForms(sg1 = "чита́ю"),
            imperative = ImperativeForms(pl = "чита́йте"),
            participles = ParticipleForms(activePresent = "чита́ющий"),
            gerunds = GerundForms(impf = "чита́я")
        )))
        val parts = quiz.forms(verb).groupBy { it.category }
        assertEquals(listOf("чита́ю", "чита́йте"), parts[Category.VERB_CONJUGATION]!!.map { it.answer })
        assertEquals(listOf("чита́ющий", "чита́я"), parts[Category.PARTICIPLE_GERUND]!!.map { it.answer })
    }

    @Test fun audioDistractorsAreUniqueAndNeverAnotherReadingOfTheSameLemma() {
        val pool = listOf("甲", "甲", "乙", "丙", "书").mapIndexed { i, meaning ->
            book.copy(id = "w$i", lemma = "lemma$i", audioPath = "audio/words/w$i.mp3", meaningZh = meaning)
        } + book.copy(id = "same", meaningZh = "同音", audioPath = "audio/words/same.mp3")
        val choice = quiz.audioChoice(book, pool)!!
        assertEquals(setOf("书", "甲", "乙", "丙"), choice.options.toSet())
        assertEquals(book.meaningZh, choice.options[choice.correctIndex])
        assertEquals(book.audioPath, choice.audioPath)
        assertNull(quiz.audioChoice(book, pool.take(3)))
        assertNull(quiz.audioChoice(book.copy(audioPath = null), pool))
    }
}
