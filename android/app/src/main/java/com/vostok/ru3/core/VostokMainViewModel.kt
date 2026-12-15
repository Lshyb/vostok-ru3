package com.vostok.ru3.core

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.vostok.ru3.core.audio.OfflineAudioPlayer
import com.vostok.ru3.core.db.ProgressDatabase
import com.vostok.ru3.core.db.UnitInfo
import com.vostok.ru3.core.db.VocabularyReader
import com.vostok.ru3.core.model.ExamDrill
import com.vostok.ru3.core.model.GrammarGuide
import com.vostok.ru3.core.model.ReviewCard
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.quiz.QuizEngine
import com.vostok.ru3.core.review.QuizMode
import com.vostok.ru3.core.review.Rating
import com.vostok.ru3.core.review.advanceStudyQueue
import com.vostok.ru3.ui.ActivePhraseItem
import com.vostok.ru3.ui.ExamDrillType
import com.vostok.ru3.ui.ExamDrillsUiState
import com.vostok.ru3.ui.FsrsRating
import com.vostok.ru3.ui.GrammarCategory
import com.vostok.ru3.ui.GrammarQuizUiState
import com.vostok.ru3.ui.ProgressUiState
import com.vostok.ru3.ui.StudyCardItem
import com.vostok.ru3.ui.StudyMode
import com.vostok.ru3.ui.StudyUiState
import com.vostok.ru3.ui.VocabUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.WordMasteryLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VostokMainViewModel(application: Application) : AndroidViewModel(application) {
    private val study = MutableStateFlow(StudyUiState(unitNumber = 1, cards = emptyList()))
    private val vocab = MutableStateFlow(VocabUiState())
    private val grammar = MutableStateFlow(GrammarQuizUiState())
    private val examDrills = MutableStateFlow(ExamDrillsUiState())
    private val grammarGuides = MutableStateFlow<List<GrammarGuide>>(emptyList())
    private val progress = MutableStateFlow(ProgressUiState(streakDays = 0))
    private val detailWord = MutableStateFlow<Word?>(null)
    private val canNavigateBack = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val status = MutableStateFlow<String?>(null)

    val studyUiState = study.asStateFlow()
    val vocabUiState = vocab.asStateFlow()
    val grammarQuizUiState = grammar.asStateFlow()
    val examDrillsUiState = examDrills.asStateFlow()
    val grammarGuidesUiState = grammarGuides.asStateFlow()
    val progressUiState = progress.asStateFlow()
    val activeDetailWord = detailWord.asStateFlow()
    val canNavigateBackDetail = canNavigateBack.asStateFlow()
    val errorMessage = error.asStateFlow()
    val statusMessage = status.asStateFlow()

    val callbacks = VostokUiCallbacks(
        onPlayAudio = ::onPlayAudio,
        onToggleBookmark = ::onToggleBookmark,
        onRateCard = ::onRateCard,
        onSelectStudyMode = ::onSelectStudyMode,
        onToggleStress = ::onToggleStress,
        onSelectStudyOption = ::onSelectStudyOption,
        onRevealStudyCard = ::onRevealStudyCard,
        onSelectUnit = ::onSelectUnit,
        onVocabQueryChange = ::onVocabQueryChange,
        onSelectPosFilter = ::onSelectPosFilter,
        onSelectGrammarCategory = ::onSelectGrammarCategory,
        onSelectQuizOption = ::onSelectQuizOption,
        onNextQuizQuestion = ::onNextQuizQuestion,
        onSelectExamDrillType = ::onSelectExamDrillType,
        onOpenWordById = ::onOpenWordById,
        onPracticeLevel = ::onPracticeLevel,
        onStartNextRound = ::onStartNextRound,
        onReviewStudiedRound = ::onReviewStudiedRound
    )

    private val database = ProgressDatabase.open(application)
    private val quiz = QuizEngine()
    private var reader: VocabularyReader? = null
    private var player: OfflineAudioPlayer? = null
    private var allWords = emptyMap<String, Word>()
    private var allDrills = emptyList<ExamDrill>()
    private var allGrammarGuides = emptyList<GrammarGuide>()
    private var loadedUnitNumbers = listOf(1)
    private var cards = emptyMap<String, ReviewCard>()
    private var latestRatings = emptyMap<String, Int>()
    private val sessionRepeatCounts = mutableMapOf<String, Int>()
    private val detailHistory = ArrayDeque<Word>()
    private var roundFinishedByUser = false
    private var searchJob: Job? = null
    private var sessionJob: Job? = null
    private var grammarJob: Job? = null
    private var ratingPending = false
    private var shownAt = System.currentTimeMillis()

    private fun runTask(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error.value = e.message ?: "无法读取学习数据"
        }
    }

    init {
        runTask {
            val source = VocabularyReader.open(application)
            reader = source
            val info = source.units()
            loadedUnitNumbers = info.map { it.number }.ifEmpty { listOf(1) }
            allWords = info.flatMap { source.unit(it.number) }.associateBy { it.id }
            allDrills = source.examDrills(null)
            allGrammarGuides = source.grammarGuides(null)
            study.update { it.copy(loadedUnits = loadedUnitNumbers) }
            vocab.update { it.copy(loadedUnits = loadedUnitNumbers) }
            examDrills.update { it.copy(loadedUnits = loadedUnitNumbers) }
            observeProgress(info)
        }
    }

    private suspend fun observeProgress(info: List<UnitInfo>) {
        val dao = database.progress()
        // Also pick up newly due cards and changes of calendar day without a database write.
        val clock = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(60_000)
            }
        }
        var initial = true
        combine(dao.observeCards(), dao.observeLogs(0), dao.observeBookmarks(), clock) {
                rows, logs, bookmarks, _ ->
            val ids = bookmarks.map { it.wordId }
            val ratingsMap = buildMap<String, Int> {
                logs.forEach { putIfAbsent(it.wordId, it.rating) }
            }
            val snapshot = withContext(Dispatchers.Default) {
                progressSnapshot(info, allWords, rows, logs, ids, System.currentTimeMillis())
            }
            Triple(rows.associateBy { it.wordId }, ratingsMap to ids.toSet(), snapshot)
        }.collect { (current, meta, snapshot) ->
            val (ratingsMap, saved) = meta
            cards = current
            latestRatings = ratingsMap
            progress.value = snapshot
            val scopeWords = pool()
            val studiedScope = scopeWords.count { w ->
                val c = current[w.id]
                c != null && (c.reps > 0 || w.id in ratingsMap)
            }
            study.update {
                it.copy(
                    bookmarkedIds = saved,
                    studiedInUnit = studiedScope,
                    totalInUnit = scopeWords.size,
                    studiedToday = snapshot.studiedToday,
                    dailyGoal = snapshot.dailyGoal
                )
            }
            vocab.update { it.copy(bookmarkedIds = saved) }
            if (initial) {
                initial = false
                onSelectUnit(vocab.value.selectedUnit)
            } else if (!roundFinishedByUser && study.value.currentCard == null && !ratingPending) {
                refreshDeck()
            }
        }
    }

    private fun pool(): List<Word> {
        val unit = vocab.value.selectedUnit
        return if (unit == 0) allWords.values.toList()
        else allWords.values.filter { it.unit == unit }
    }

    private fun refreshDeck() {
        sessionJob?.cancel()
        sessionRepeatCounts.clear()
        roundFinishedByUser = false
        val words = pool()
        val current = cards
        val ratings = latestRatings
        val studiedScope = words.count { w ->
            val c = current[w.id]
            c != null && (c.reps > 0 || w.id in ratings)
        }
        val remaining = progress.value.dailyGoal - progress.value.studiedToday
        sessionJob = runTask {
            val deck = withContext(Dispatchers.Default) {
                quiz.studyDeck(words, current, System.currentTimeMillis(), remaining, ratings)
            }
            shownAt = System.currentTimeMillis()
            study.update {
                it.copy(
                    cards = deck,
                    currentIndex = 0,
                    selectedOptionIndex = null,
                    isRevealed = false,
                    studiedInUnit = studiedScope,
                    totalInUnit = words.size,
                    studiedToday = progress.value.studiedToday,
                    dailyGoal = progress.value.dailyGoal
                )
            }
        }
    }

    fun onStartNextRound() {
        sessionJob?.cancel()
        sessionRepeatCounts.clear()
        roundFinishedByUser = false
        val words = pool()
        if (words.isEmpty()) return
        val current = cards
        val ratings = latestRatings
        sessionJob = runTask {
            val deck = withContext(Dispatchers.Default) {
                quiz.nextFreshRoundDeck(words, current, System.currentTimeMillis(), ratings, roundSize = 20)
            }
            shownAt = System.currentTimeMillis()
            study.update {
                it.copy(cards = deck, currentIndex = 0, selectedOptionIndex = null, isRevealed = false)
            }
        }
    }

    fun onReviewStudiedRound() {
        sessionJob?.cancel()
        sessionRepeatCounts.clear()
        roundFinishedByUser = false
        val words = pool()
        if (words.isEmpty()) return
        val current = cards
        val ratings = latestRatings
        sessionJob = runTask {
            val deck = withContext(Dispatchers.Default) {
                quiz.reviewStudiedRoundDeck(words, current, System.currentTimeMillis(), ratings, roundSize = 20)
            }
            shownAt = System.currentTimeMillis()
            study.update {
                it.copy(cards = deck, currentIndex = 0, selectedOptionIndex = null, isRevealed = false)
            }
        }
    }

    fun onPracticeLevel(level: WordMasteryLevel) {
        val levelWords = progress.value.wordsByLevel[level].orEmpty().map { it.word }
        if (levelWords.isEmpty()) return
        sessionJob?.cancel()
        sessionRepeatCounts.clear()
        roundFinishedByUser = false
        val distractors = allWords.values.toList()
        val current = cards
        sessionJob = runTask {
            val deck = withContext(Dispatchers.Default) {
                quiz.focusedLevelDeck(levelWords, distractors, current, level, System.currentTimeMillis())
            }
            shownAt = System.currentTimeMillis()
            study.update {
                it.copy(
                    cards = deck,
                    currentIndex = 0,
                    selectedOptionIndex = null,
                    isRevealed = false
                )
            }
        }
    }

    /** unit == 0 selects all loaded units (全书串联模式). */
    fun onSelectUnit(unit: Int) {
        if (unit !in 0..12) return
        vocab.update { it.copy(selectedUnit = unit, words = emptyList()) }
        study.update {
            it.copy(
                unitNumber = unit,
                cards = emptyList(),
                currentIndex = 0,
                selectedOptionIndex = null,
                isRevealed = false
            )
        }
        refreshVocab()
        refreshDeck()
        refreshDrills()
        onSelectGrammarCategory(grammar.value.selectedCategory)
    }

    private fun refreshDrills() {
        val unit = vocab.value.selectedUnit
        val selectedType = examDrills.value.selectedType
        val filtered = allDrills.filter {
            (unit == 0 || it.unit == unit) && it.drillType == selectedType.dbValue
        }
        examDrills.update {
            it.copy(
                selectedUnit = unit,
                drills = filtered,
                loadedUnits = loadedUnitNumbers
            )
        }
        grammarGuides.value = allGrammarGuides.filter { unit == 0 || it.unit == unit }
    }

    fun onSelectExamDrillType(type: ExamDrillType) {
        examDrills.update { it.copy(selectedType = type) }
        refreshDrills()
    }

    fun onOpenWordById(wordId: String) {
        val currentDetail = detailWord.value
        if (currentDetail?.id == wordId) return
        val cached = allWords[wordId]
        if (cached != null) {
            if (currentDetail != null) detailHistory.addLast(currentDetail)
            canNavigateBack.value = detailHistory.isNotEmpty()
            detailWord.value = cached
            return
        }
        runTask {
            val loaded = reader?.word(wordId) ?: return@runTask
            if (currentDetail != null && detailWord.value?.id == currentDetail.id) {
                detailHistory.addLast(currentDetail)
            }
            canNavigateBack.value = detailHistory.isNotEmpty()
            detailWord.value = loaded
        }
    }

    fun onNavigateBackDetailWord() {
        val previous = detailHistory.removeLastOrNull()
        canNavigateBack.value = detailHistory.isNotEmpty()
        detailWord.value = previous
    }

    fun onDismissDetailWord() {
        detailHistory.clear()
        canNavigateBack.value = false
        detailWord.value = null
    }

    private fun refreshVocab() {
        searchJob?.cancel()
        val state = vocab.value
        searchJob = runTask {
            val unitFilter = if (state.selectedUnit == 0) null else state.selectedUnit
            val scopedPool = pool()
            val hits = if (state.query.isBlank()) scopedPool
            else reader?.search(state.query, unitFilter, 500).orEmpty()
            val filtered = hits.filter { state.selectedPos == null || it.pos == state.selectedPos }
            val needle = state.query.trim().lowercase().replace("\u0301", "").replace('ё', 'е')
            val phrases = scopedPool
                .asSequence()
                .flatMap { w ->
                    w.phrases.asSequence().map { p ->
                        ActivePhraseItem(
                            phrase = p,
                            wordId = w.id,
                            wordLemmaStressed = w.lemmaStressed,
                            unit = w.unit
                        )
                    }
                }
                .filter { item ->
                    needle.isEmpty() ||
                        item.phrase.ruStressed.lowercase().replace("\u0301", "").replace('ё', 'е').contains(needle) ||
                        item.phrase.zh.lowercase().contains(needle) ||
                        item.wordLemmaStressed.lowercase().replace("\u0301", "").replace('ё', 'е').contains(needle)
                }
                .sortedBy { it.phrase.id }
                .toList()
            vocab.update { it.copy(words = filtered, activePhrases = phrases) }
        }
    }

    fun onVocabQueryChange(query: String) {
        vocab.update { it.copy(query = query) }
        refreshVocab()
    }

    fun onSelectPosFilter(pos: String?) {
        vocab.update { it.copy(selectedPos = pos) }
        refreshVocab()
    }

    fun onSelectStudyMode(mode: StudyMode) {
        study.update { it.copy(mode = mode) }
    }

    fun onToggleStress() {
        study.update { it.copy(showStress = !it.showStress) }
    }

    fun onSelectStudyOption(index: Int) {
        val state = study.value
        val card = state.currentCard ?: return
        if (state.isRevealed || index !in card.options.indices) return
        study.value = state.copy(selectedOptionIndex = index, isRevealed = true)
    }

    fun onRevealStudyCard() {
        study.update { it.copy(isRevealed = it.currentCard != null) }
    }

    fun onRateCard(wordId: String, rating: FsrsRating) {
        val state = study.value
        if (ratingPending || state.currentCard?.word?.id != wordId) return
        ratingPending = true
        runTask {
            try {
                val mode = if (state.mode == StudyMode.AUDIO_TO_MEANING) QuizMode.AUDIO_CHOICE else QuizMode.CARD
                val now = System.currentTimeMillis()
                val grade = Rating.entries.first { it.code == rating.value }
                val result = database.recordReview(wordId, grade, mode, (now - shownAt).coerceAtLeast(0), now)
                cards = cards + (wordId to result)
                latestRatings = latestRatings + (wordId to rating.value)
                val activeState = study.value
                if (activeState.currentCard?.word?.id == wordId) {
                    val distractorPool = pool().ifEmpty { allWords.values.toList() }
                    val advanced = withContext(Dispatchers.Default) {
                        advanceStudyQueue(
                            cards = activeState.cards,
                            currentIndex = activeState.currentIndex,
                            rating = rating,
                            repeatCounts = sessionRepeatCounts.toMap(),
                            updatedCard = result,
                            now = now,
                            rebuildCard = { w, tag, hints ->
                                val choice = quiz.audioChoice(w, distractorPool)
                                    ?: return@advanceStudyQueue null
                                StudyCardItem(w, choice.options, choice.correctIndex, tag, hints)
                            }
                        )
                    }
                    sessionRepeatCounts.clear()
                    sessionRepeatCounts.putAll(advanced.repeatCounts)
                    if (advanced.nextIndex >= advanced.cards.size) {
                        roundFinishedByUser = true
                    }
                    study.update {
                        it.copy(
                            cards = advanced.cards,
                            currentIndex = advanced.nextIndex,
                            selectedOptionIndex = null,
                            isRevealed = false
                        )
                    }
                    shownAt = System.currentTimeMillis()
                }
            } finally {
                ratingPending = false
            }
        }
    }

    fun onSelectGrammarCategory(category: GrammarCategory?) {
        grammarJob?.cancel()
        val words = pool()
        grammar.value = GrammarQuizUiState(selectedCategory = category)
        grammarJob = runTask {
            val questions = withContext(Dispatchers.Default) { quiz.questions(words, category) }
            grammar.update { it.copy(questions = questions) }
        }
    }

    fun onSelectQuizOption(index: Int) {
        val before = grammar.value
        val result = before.answer(index)
        if (result === before) return
        grammar.value = result
        val question = before.currentQuestion ?: return
        val grade = if (question.correctIndex == index) Rating.GOOD else Rating.AGAIN
        runTask {
            database.recordReview(question.id.substringBefore('/'), grade, QuizMode.INFLECTION_CLOZE)
            latestRatings = latestRatings + (question.id.substringBefore('/') to grade.code)
        }
    }

    fun onNextQuizQuestion() {
        grammar.update { it.next() }
    }

    fun onToggleBookmark(wordId: String) {
        if (wordId in allWords) runTask { database.toggleBookmark(wordId) }
    }

    fun onPlayAudio(path: String?) {
        runTask {
            val audio = player ?: OfflineAudioPlayer(getApplication()).also {
                player = it
                it.addListener(object : Player.Listener {
                    override fun onPlayerError(failure: PlaybackException) {
                        error.value = failure.message ?: "音频播放失败"
                    }
                })
            }
            if (!audio.play(path)) error.value = "暂无音频资源"
        }
    }

    suspend fun exportProgressJson(): String = database.exportBackupJson()

    fun importProgressJson(rawJson: String) {
        runTask {
            val summary = database.importBackupJson(rawJson)
            status.value = "已继承学习数据：同步 ${summary.importedCards} 个词卡（共 ${summary.totalCardsAfterMerge} 词）、${summary.importedBookmarks} 条收藏"
        }
    }

    fun clearError() { error.value = null }

    fun clearStatus() { status.value = null }

    override fun onCleared() {
        player?.close()
        reader?.close()
        database.close()
        super.onCleared()
    }
}
