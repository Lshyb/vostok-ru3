package com.vostok.ru3.core.quiz

import com.vostok.ru3.core.model.CaseMap
import com.vostok.ru3.core.model.DegreeForms
import com.vostok.ru3.core.model.ShortFormsMap
import com.vostok.ru3.core.model.Word
import kotlin.random.Random

enum class Category { NOUN_DECLENSION, VERB_CONJUGATION, PARTICIPLE_GERUND, ADJ_DEGREE }

data class Inflection(
    val key: String, val category: Category, val labelZh: String, val answer: String
)

private fun plainAnswer(text: String) = text.trim().lowercase().replace("\u0301", "")

private val russianPart = Regex("[а-яё\\u0301]+")

private fun hasValidStress(answer: String): Boolean {
    val parts = russianPart.findAll(answer.lowercase()).map { it.value }
    return parts.any() && parts.all { part ->
        val accent = part.indexOf('\u0301')
        if (accent < 0) {
            'ё' in part || part.count { it in "аеиоуыэюя" } <= 1
        } else {
            accent > 0 && part[accent - 1] in "аеиоуыэюя" &&
                'ё' !in part && accent == part.lastIndexOf('\u0301')
        }
    }
}

data class Cloze(
    val wordId: String, val lemmaStressed: String, val form: Inflection,
    val context: String?, val options: List<String>, val correctIndex: Int,
    val morphologyVerified: Boolean
) {
    fun accepts(input: String, requireStress: Boolean = false): Boolean {
        return if (requireStress) input.trim().equals(form.answer.trim(), ignoreCase = true)
        else plainAnswer(input) == plainAnswer(form.answer)
    }
}

data class AudioChoice(
    val wordId: String, val audioPath: String, val options: List<String>, val correctIndex: Int
)

class QuizEngine(private val random: Random = Random.Default) {
    fun audioChoice(word: Word, pool: List<Word>): AudioChoice? {
        val path = word.audioPath?.takeIf { it.isNotBlank() } ?: return null
        val answer = word.meaningZh.trim().ifEmpty { return null }
        val distractors = pool.filter {
            it.id != word.id && it.lemma != word.lemma && it.audioPath != path
        }.map { it.meaningZh.trim() }.filter { it.isNotEmpty() && it != answer }.distinct()
        if (distractors.size < 3) return null
        val options = (distractors.shuffled(random).take(3) + answer).shuffled(random)
        return AudioChoice(word.id, path, options, options.indexOf(answer))
    }

    /** Empty and unstressed multisyllable candidates are never used as answers. */
    fun forms(word: Word): List<Inflection> = buildList {
        val m = word.morphology ?: return@buildList
        fun put(category: Category, key: String, label: String, answer: String?) {
            if (answer.isNullOrBlank() || !hasValidStress(answer)) return
            add(Inflection(key, category, label, answer))
        }
        fun cases(category: Category, base: String, title: String, table: CaseMap?) {
            if (table == null) return
            val values = listOf(table.nom, table.gen, table.dat, table.acc, table.ins, table.pre)
            values.forEachIndexed { i, value ->
                put(category, "$base."+caseKeys[i], "$title · 第"+(i + 1)+"格", value)
            }
        }
        fun short(category: Category, base: String, title: String, table: ShortFormsMap?) {
            if (table == null) return
            listOf(table.m, table.f, table.n, table.pl).forEachIndexed { i, value ->
                put(category, "$base."+genders[i], "$title · "+genderLabels[i], value)
            }
        }
        fun degrees(base: String, label: String, table: DegreeForms) {
            put(Category.ADJ_DEGREE, "$base.simple", "$label · 简单式", table.simple)
            put(Category.ADJ_DEGREE, "$base.compound", "$label · 复合式", table.compound)
        }
        m.noun?.takeUnless { it.indeclinable }?.let {
            cases(Category.NOUN_DECLENSION, "singular", "单数", it.singular)
            cases(Category.NOUN_DECLENSION, "plural", "复数", it.plural)
        }
        m.verb?.let { v ->
            val verb = Category.VERB_CONJUGATION
            val tense = if (v.aspect == "pf") "将来时" else "现在或将来时"
            with(v.presentOrFuture) {
                listOf(sg1, sg2, sg3, pl1, pl2, pl3).forEachIndexed { i, value ->
                    put(verb, "present_or_future."+persons[i], "$tense · "+pronouns[i], value)
                }
            }
            short(verb, "past", "过去时", v.past)
            put(verb, "imperative.sg", "命令式 · 单数", v.imperative.sg)
            put(verb, "imperative.pl", "命令式 · 复数", v.imperative.pl)
            val part = Category.PARTICIPLE_GERUND
            with(v.participles) {
                put(part, "active_present", "主动现在时形动词", activePresent)
                put(part, "active_past", "主动过去时形动词", activePast)
                put(part, "passive_present", "被动现在时形动词", passivePresent)
                put(part, "passive_past", "被动过去时形动词", passivePast)
                short(part, "passive_past_short", "被动过去时形动词短尾", passivePastShort)
            }
            put(part, "gerunds.impf", "未完成体副动词", v.gerunds.impf)
            put(part, "gerunds.pf", "完成体副动词", v.gerunds.pf)
        }
        m.adj?.let { a ->
            with(a.declension) {
                listOf(this.m, f, n, pl).forEachIndexed { i, table ->
                    cases(Category.ADJ_DEGREE, "declension."+genders[i], genderLabels[i], table)
                }
            }
            short(Category.ADJ_DEGREE, "short_forms", "短尾", a.shortForms)
            degrees("comparative", "比较级", a.comparative)
            degrees("superlative", "最高级", a.superlative)
        }
        m.adv?.let {
            degrees("comparative", "比较级", it.comparative)
            degrees("superlative", "最高级", it.superlative)
        }
    }

    /** With fewer than four distinct spellings, use free input (empty options, index -1). */
    fun cloze(word: Word, category: Category? = null, key: String? = null): Cloze? {
        val all = forms(word)
        val answer = all.filter {
            val isDegree = it.key.startsWith("comparative.") || it.key.startsWith("superlative.")
            (category == null || it.category == category) && (key == null || it.key == key) &&
                (category != Category.ADJ_DEGREE || isDegree)
        }.randomOrNull(random) ?: return null
        // Never offer a distractor the same question accepts without accents.
        val expected = plainAnswer(answer.answer)
        val others = all.filter { it.category == answer.category }
            .map { it.answer }.filter { plainAnswer(it) != expected }
            .distinctBy(::plainAnswer).shuffled(random)
        val options = if (others.size >= 3) (others.take(3) + answer.answer).shuffled(random) else emptyList()
        val pattern = Regex("(?<![\\p{L}\\p{M}-])" + Regex.escape(answer.answer) +
            "(?![\\p{L}\\p{M}-])", RegexOption.IGNORE_CASE)
        val examples = word.examples.map { it.ruStressed } + word.phrases.map { it.ruStressed }
        val context = examples.firstOrNull { pattern.containsMatchIn(it) }?.replace(pattern, "____")
        return Cloze(word.id, word.lemmaStressed, answer, context, options,
            options.indexOf(answer.answer), word.morphologyVerified)
    }

    private companion object {
        val caseKeys = listOf("nom", "gen", "dat", "acc", "ins", "pre")
        val genders = listOf("m", "f", "n", "pl")
        val genderLabels = listOf("阳性", "阴性", "中性", "复数")
        val persons = listOf("sg1", "sg2", "sg3", "pl1", "pl2", "pl3")
        val pronouns = listOf("я", "ты", "он / она́", "мы", "вы", "они́")
    }
}
