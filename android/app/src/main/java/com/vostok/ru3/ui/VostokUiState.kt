package com.vostok.ru3.ui

import com.vostok.ru3.core.model.ExamDrill
import com.vostok.ru3.core.model.Word

enum class StudyMode(val labelZh: String) {
    WORD_TO_MEANING("看词选义"),
    AUDIO_TO_MEANING("听音选义")
}

enum class FsrsRating(
    val value: Int,
    val labelZh: String,
    val hintZh: String
) {
    AGAIN(1, "重来", "没记住"),
    HARD(2, "困难", "较模糊"),
    GOOD(3, "良好", "想起来"),
    EASY(4, "简单", "很熟练")
}

data class StudyCardItem(
    val word: Word,
    val options: List<String>,
    val correctOptionIndex: Int
)

data class StudyUiState(
    val unitNumber: Int,
    val cards: List<StudyCardItem>,
    val currentIndex: Int = 0,
    val mode: StudyMode = StudyMode.WORD_TO_MEANING,
    val showStress: Boolean = true,
    val selectedOptionIndex: Int? = null,
    val isRevealed: Boolean = false,
    val bookmarkedIds: Set<String> = emptySet(),
    val loadedUnits: List<Int> = listOf(1)
) {
    val currentCard: StudyCardItem?
        get() = cards.getOrNull(currentIndex)
}

data class VocabUiState(
    val selectedUnit: Int = 1,
    val query: String = "",
    val selectedPos: String? = null,
    val words: List<Word> = emptyList(),
    val bookmarkedIds: Set<String> = emptySet(),
    val loadedUnits: List<Int> = listOf(1)
)

enum class GrammarCategory(val labelZh: String) {
    NOUN_DECLENSION("名词变格"),
    VERB_CONJUGATION("动词变位"),
    PARTICIPLE_GERUND("形动/副动词"),
    ADJ_DEGREE("形容词/副词级")
}

enum class ExamDrillType(val dbValue: String, val labelZh: String) {
    WORD_DEEP_DIVE("word_deep_dive", "单词精讲"),
    SENTENCE_BUILDER("sentence_builder", "连词成句"),
    ZH_TO_RU("zh_to_ru", "汉译俄")
}

data class ExamDrillsUiState(
    val selectedUnit: Int = 1,
    val selectedType: ExamDrillType = ExamDrillType.WORD_DEEP_DIVE,
    val drills: List<ExamDrill> = emptyList(),
    val loadedUnits: List<Int> = listOf(1)
)

data class GrammarQuestion(
    val id: String,
    val category: GrammarCategory,
    val promptZh: String,
    val stemRuStressed: String,
    val contextRuStressed: String? = null,
    val options: List<String>,
    val correctIndex: Int,
    val explanationZh: String,
    val audioPath: String? = null
)

data class GrammarQuizUiState(
    val selectedCategory: GrammarCategory? = null,
    val questions: List<GrammarQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedIndex: Int? = null,
    val streak: Int = 0,
    val correctCount: Int = 0,
    val totalAnswered: Int = 0
) {
    val currentQuestion: GrammarQuestion?
        get() = questions.getOrNull(currentIndex)
}

data class UnitMastery(
    val unitNumber: Int,
    val titleZh: String,
    val mastered: Int,
    val total: Int
)

data class ProgressUiState(
    val studiedToday: Int = 0,
    val dailyGoal: Int = 30,
    val dueCount: Int = 0,
    val streakDays: Int = 1,
    val unitMasteries: List<UnitMastery> = emptyList(),
    val bookmarkedWords: List<Word> = emptyList()
)

data class VostokUiCallbacks(
    val onPlayAudio: (String?) -> Unit,
    val onToggleBookmark: (String) -> Unit,
    val onRateCard: (String, FsrsRating) -> Unit,
    val onSelectStudyMode: (StudyMode) -> Unit,
    val onToggleStress: () -> Unit,
    val onSelectStudyOption: (Int) -> Unit,
    val onRevealStudyCard: () -> Unit,
    val onSelectUnit: (Int) -> Unit,
    val onVocabQueryChange: (String) -> Unit,
    val onSelectPosFilter: (String?) -> Unit,
    val onSelectGrammarCategory: (GrammarCategory?) -> Unit,
    val onSelectQuizOption: (Int) -> Unit,
    val onNextQuizQuestion: () -> Unit,
    val onSelectExamDrillType: (ExamDrillType) -> Unit = {},
    val onOpenWordById: (String) -> Unit = {}
)
