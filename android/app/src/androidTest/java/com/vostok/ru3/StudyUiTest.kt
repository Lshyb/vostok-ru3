package com.vostok.ru3

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.vostok.ru3.ui.*
import com.vostok.ru3.ui.components.EditorialNavigation
import com.vostok.ru3.ui.study.StudyScreen
import com.vostok.ru3.ui.theme.VostokRu3Theme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class StudyUiTest {
    @get:Rule val rule = createComposeRule()
    private var played: String? = null
    private var rated: FsrsRating? = null
    private val word = SampleUnit1PreviewData.sampleWords.first()
    private val item = StudyCardItem(word, listOf("身高，生长", "外表，外貌", "身材，体格", "头发"), 1)
    private var state by mutableStateOf(StudyUiState(
        unitNumber = 1, cards = List(20) { item }, currentIndex = 7, loadedUnits = (1..12).toList()
    ))
    private val callbacks = VostokUiCallbacks(
        onPlayAudio = { played = it },
        onToggleBookmark = { state = state.copy(bookmarkedIds = setOf(it)) },
        onRateCard = { _, rating -> rated = rating },
        onSelectStudyMode = { state = state.copy(mode = it) },
        onToggleStress = { state = state.copy(showStress = !state.showStress) },
        onSelectStudyOption = { state = state.copy(selectedOptionIndex = it, isRevealed = true) },
        onRevealStudyCard = { state = state.copy(isRevealed = true) },
        onSelectUnit = { state = state.copy(unitNumber = it) },
        onVocabQueryChange = {}, onSelectPosFilter = {}, onSelectGrammarCategory = {},
        onSelectQuizOption = {}, onNextQuizQuestion = {}
    )
    @Before fun show() {
        rule.setContent {
            VostokRu3Theme {
                Scaffold(bottomBar = { EditorialNavigation(0) {} }) { padding ->
                    StudyScreen(state, callbacks, Modifier.fillMaxSize().padding(padding), "人物肖像与外貌")
                }
            }
        }
    }
    @Test fun study() {
        rule.onNodeWithText("外表，外貌").assertIsDisplayed()
        rule.onNodeWithText("听发音").performClick()
        assertNotNull(played)
        assertEquals(word.audioPath, played)
        rule.onNodeWithContentDescription("收藏").performClick()
        rule.onNodeWithContentDescription("取消收藏").assertExists()
        rule.onNodeWithText("外表，外貌").performClick()
        rule.onNodeWithText("回答正确").assertIsDisplayed()
        rule.onNodeWithText("良好").performScrollTo().performClick()
        assertEquals(FsrsRating.GOOD, rated)
    }
    @Test fun changeMode() {
        rule.onNodeWithText("第 1 课").performClick()
        rule.onNodeWithText("第 2 课").performClick()
        rule.waitForIdle()
        assertEquals(2, state.unitNumber)
        rule.onNodeWithText("看词选义").performClick()
        rule.onNodeWithText("听音选义").performClick()
        rule.onNodeWithText("внешность").assertDoesNotExist()
        rule.onNodeWithText("点击听发音").performClick()
        assertEquals(word.audioPath, played)
        rule.onNodeWithText("头发").performClick()
        rule.onNodeWithText("正确释义").assertIsDisplayed()
    }
    @Test fun directRevealAndStressToggle() {
        rule.onNodeWithContentDescription("вне́шность").assertExists()
        rule.onNodeWithText("看词选义").performClick()
        rule.onNodeWithText("显示重音").performClick()
        rule.onNodeWithContentDescription("внешность").assertExists()
        rule.onNodeWithText("查看释义与例句").performScrollTo().performClick()
        rule.onNodeWithText("释义").assertExists()
        rule.onNodeWithText("重来").performScrollTo().performClick()
        assertEquals(FsrsRating.AGAIN, rated)
    }
}
