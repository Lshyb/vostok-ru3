package com.vostok.ru3.ui

import com.vostok.ru3.core.model.ExamDrill
import com.vostok.ru3.core.model.Phrase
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

enum class WordMasteryLevel(
    val labelZh: String,
    val emptyHintZh: String
) {
    AGAIN("重来", "暂无标记为「重来」的词。学习中点击「重来」的词会在此汇集，并在今日学习中高频再现巩固。"),
    HARD("困难", "暂无标记为「困难」的词。学习中点击「困难」的词会在此汇集，并在今日学习中间隔再现。"),
    GOOD("良好", "暂无「良好」巩固中的词。标记「良好」的词会按 FSRS 记忆曲线逐步拉长间隔，直至熟练掌握。"),
    MASTERED("熟练", "暂无已熟练掌握的词。标记「简单」或经多次复习稳定度达到 21 天以上的词会进入此列。")
}

data class LevelWordItem(
    val word: Word,
    val level: WordMasteryLevel,
    val reps: Int,
    val lapses: Int,
    val stabilityDays: Double,
    val nextDueLabelZh: String
)

data class StudyCardItem(
    val word: Word,
    val options: List<String>,
    val correctOptionIndex: Int,
    val reviewTag: String? = null,
    val ratingHints: Map<FsrsRating, String> = emptyMap()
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
    val loadedUnits: List<Int> = listOf(1),
    val studiedInUnit: Int = 0,
    val totalInUnit: Int = 0,
    val studiedToday: Int = 0,
    val dailyGoal: Int = 30
) {
    val currentCard: StudyCardItem?
        get() = cards.getOrNull(currentIndex)
}

data class ActivePhraseItem(
    val phrase: Phrase,
    val wordId: String,
    val wordLemmaStressed: String,
    val unit: Int
)

data class VocabUiState(
    val selectedUnit: Int = 1,
    val query: String = "",
    val selectedPos: String? = null,
    val words: List<Word> = emptyList(),
    val activePhrases: List<ActivePhraseItem> = emptyList(),
    val bookmarkedIds: Set<String> = emptySet(),
    val loadedUnits: List<Int> = listOf(1)
)

enum class GrammarCategory(val labelZh: String) {
    NOUN_DECLENSION("名词变格"),
    VERB_CONJUGATION("动词变位"),
    PARTICIPLE_GERUND("形动/副动词"),
    ADJ_DEGREE("形容词/副词级")
}

enum class ExamDrillType(
    val dbValue: String,
    val labelZh: String,
    val shortTabZh: String,
    val specZh: String
) {
    PHRASE_TRANSLATION("phrase_translation", "积极短语翻译", "一、短语翻译", "汉→俄 · 10×2 共20分"),
    FILL_BLANK("fill_blank", "括号/前置词填空", "二、填空", "括号适当形式/前置词 · 5×3 共15分"),
    SENTENCE_MAKING("sentence_making", "词汇详解造句", "三、造句", "课后黄绿框词汇 · 3×5 共15分"),
    SENTENCE_BUILDER("sentence_builder", "连词成句", "四、连词成句", "课后连词成句 + 课文/对话精选 · 5×5 共25分"),
    RU_TO_ZH("ru_to_zh", "课文俄译汉", "五、俄译汉", "课文精选 · 5×2.5 共12.5分"),
    ZH_TO_RU("zh_to_ru", "题目汉译俄", "五、汉译俄", "课后题目 · 5×2.5 共12.5分")
}

data class ExamDrillsUiState(
    val selectedUnit: Int = 1,
    val selectedType: ExamDrillType = ExamDrillType.PHRASE_TRANSLATION,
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
    val bookmarkedWords: List<Word> = emptyList(),
    val wordsByLevel: Map<WordMasteryLevel, List<LevelWordItem>> = emptyMap()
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
    val onOpenWordById: (String) -> Unit = {},
    val onPracticeLevel: (WordMasteryLevel) -> Unit = {},
    val onStartNextRound: () -> Unit = {},
    val onReviewStudiedRound: () -> Unit = {}
)
