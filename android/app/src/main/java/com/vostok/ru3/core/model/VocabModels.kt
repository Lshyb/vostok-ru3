package com.vostok.ru3.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Mirrors `schema/unit_vocab.schema.json`, `schema/exam_drills.schema.json`, and `docs/SCHEMA.md`. */

@Serializable
data class CaseMap(
    val nom: String? = null,
    val gen: String? = null,
    val dat: String? = null,
    val acc: String? = null,
    val ins: String? = null,
    val pre: String? = null
)

@Serializable
data class ShortFormsMap(
    val m: String? = null,
    val f: String? = null,
    val n: String? = null,
    val pl: String? = null
)

@Serializable
data class DegreeForms(
    val simple: String? = null,
    val compound: String? = null
)

@Serializable
data class NounMorphology(
    val gender: String,
    val animacy: String,
    val indeclinable: Boolean = false,
    val singular: CaseMap? = null,
    val plural: CaseMap? = null
)

@Serializable
data class AdjDeclension(
    val m: CaseMap,
    val f: CaseMap,
    val n: CaseMap,
    val pl: CaseMap
)

@Serializable
data class AdjMorphology(
    val declension: AdjDeclension,
    @SerialName("short_forms") val shortForms: ShortFormsMap? = null,
    val comparative: DegreeForms,
    val superlative: DegreeForms
)

@Serializable
data class AdvMorphology(
    val comparative: DegreeForms,
    val superlative: DegreeForms
)

@Serializable
data class VerbGovernment(
    val pattern: String,
    val case: String,
    @SerialName("note_zh") val noteZh: String
)

@Serializable
data class ConjugationForms(
    val sg1: String? = null,
    val sg2: String? = null,
    val sg3: String? = null,
    val pl1: String? = null,
    val pl2: String? = null,
    val pl3: String? = null
)

@Serializable
data class ImperativeForms(
    val sg: String? = null,
    val pl: String? = null
)

@Serializable
data class ParticipleForms(
    @SerialName("active_present") val activePresent: String? = null,
    @SerialName("active_past") val activePast: String? = null,
    @SerialName("passive_present") val passivePresent: String? = null,
    @SerialName("passive_past") val passivePast: String? = null,
    @SerialName("passive_past_short") val passivePastShort: ShortFormsMap? = null
)

@Serializable
data class GerundForms(
    val impf: String? = null,
    val pf: String? = null
)

@Serializable
data class VerbMorphology(
    val aspect: String,
    @SerialName("aspect_pair") val aspectPair: String? = null,
    val government: List<VerbGovernment> = emptyList(),
    @SerialName("conjugation_type") val conjugationType: String? = null,
    @SerialName("present_or_future") val presentOrFuture: ConjugationForms,
    val past: ShortFormsMap,
    val imperative: ImperativeForms,
    val participles: ParticipleForms,
    val gerunds: GerundForms
)

@Serializable
data class WordMorphology(
    val noun: NounMorphology? = null,
    val adj: AdjMorphology? = null,
    val adv: AdvMorphology? = null,
    val verb: VerbMorphology? = null
)

@Serializable
data class Phrase(
    val id: String,
    @SerialName("ru_stressed") val ruStressed: String,
    val zh: String,
    @SerialName("audio_path") val audioPath: String? = null,
    val source: String
)

@Serializable
data class ExampleSentence(
    val id: String,
    @SerialName("ru_stressed") val ruStressed: String,
    val zh: String,
    val source: String,
    @SerialName("speaker_gender") val speakerGender: String? = null,
    @SerialName("page_num") val pageNum: Int? = null,
    @SerialName("audio_path") val audioPath: String? = null,
    val unit: Int? = null
)

data class WordRelation(
    val targetWordId: String,
    val targetLemmaStressed: String,
    val targetUnit: Int,
    val targetMeaningZh: String,
    val relationType: String,
    val noteZh: String
)

data class ExamDrill(
    val id: String,
    val unit: Int,
    val drillType: String,
    val section: String,
    val pageNum: Int? = null,
    val title: String,
    val promptText: String,
    val answerRuStressed: String,
    val answerZh: String,
    val grammarNote: String? = null,
    val linkedWordIds: List<String> = emptyList(),
    val audioPath: String? = null
)

@Serializable
data class GrammarGuideExample(
    @SerialName("ru_stressed") val ruStressed: String,
    val zh: String,
    val note: String? = null
)

data class GrammarGuide(
    val id: String,
    val unit: Int,
    val title: String,
    val textbookPages: String,
    val huangYingRef: String,
    val summaryMd: String,
    val keyRules: List<String> = emptyList(),
    val examples: List<GrammarGuideExample> = emptyList(),
    val relatedUnits: List<Int> = emptyList()
)

@Serializable
data class Word(
    val id: String,
    val unit: Int,
    val lemma: String,
    @SerialName("lemma_stressed") val lemmaStressed: String,
    val pos: String,
    @SerialName("meaning_zh") val meaningZh: String,
    @SerialName("textbook_note") val textbookNote: String? = null,
    @SerialName("audio_path") val audioPath: String? = null,
    @SerialName("morphology_verified") val morphologyVerified: Boolean = false,
    val morphology: WordMorphology? = null,
    val phrases: List<Phrase> = emptyList(),
    val examples: List<ExampleSentence> = emptyList(),
    @kotlinx.serialization.Transient val relations: List<WordRelation> = emptyList()
)

/** FSRS card state stored in mutable `user_progress.db`. */
@Entity(
    tableName = "review_cards",
    indices = [Index(value = ["state", "due_at"], name = "idx_review_cards_due")]
)
data class ReviewCard(
    @PrimaryKey @ColumnInfo(name = "word_id") val wordId: String,
    @ColumnInfo(defaultValue = "0.0") val stability: Double = 0.0,
    @ColumnInfo(defaultValue = "5.0") val difficulty: Double = 5.0,
    @ColumnInfo(name = "elapsed_days", defaultValue = "0") val elapsedDays: Int = 0,
    @ColumnInfo(name = "scheduled_days", defaultValue = "0") val scheduledDays: Int = 0,
    @ColumnInfo(defaultValue = "0") val reps: Int = 0,
    @ColumnInfo(defaultValue = "0") val lapses: Int = 0,
    @ColumnInfo(defaultValue = "0") val state: Int = 0,
    @ColumnInfo(name = "due_at") val dueAt: Long = 0L,
    @ColumnInfo(name = "last_review_at") val lastReviewAt: Long? = null
)
