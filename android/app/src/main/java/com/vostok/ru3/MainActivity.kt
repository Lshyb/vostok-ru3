package com.vostok.ru3

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vostok.ru3.core.VostokMainViewModel
import com.vostok.ru3.ui.components.WordDetailBottomSheet
import com.vostok.ru3.ui.progress.ProgressScreen
import com.vostok.ru3.ui.quiz.GrammarQuizScreen
import com.vostok.ru3.ui.study.StudyScreen
import com.vostok.ru3.ui.theme.VostokRu3Theme
import com.vostok.ru3.ui.vocab.UnitVocabScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VostokRu3Theme {
                VostokAppShell()
            }
        }
    }
}

private data class NavTab(
    val label: String,
    val icon: ImageVector
)

private val APP_TABS = listOf(
    NavTab("今日学习", Icons.Filled.School),
    NavTab("单元词库", Icons.Filled.Book),
    NavTab("考题语法", Icons.Filled.Quiz),
    NavTab("学习进度", Icons.Filled.BarChart)
)

@Composable
fun VostokAppShell(vm: VostokMainViewModel = viewModel()) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val study by vm.studyUiState.collectAsState()
    val vocab by vm.vocabUiState.collectAsState()
    val grammar by vm.grammarQuizUiState.collectAsState()
    val examDrills by vm.examDrillsUiState.collectAsState()
    val grammarGuides by vm.grammarGuidesUiState.collectAsState()
    val progress by vm.progressUiState.collectAsState()
    val detailWord by vm.activeDetailWord.collectAsState()
    val errorMessage by vm.errorMessage.collectAsState()
    val callbacks = vm.callbacks

    LaunchedEffect(errorMessage) {
        val msg = errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearError()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                APP_TABS.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        when (selectedTab) {
            0 -> StudyScreen(
                state = study,
                callbacks = callbacks,
                modifier = contentModifier
            )
            1 -> UnitVocabScreen(
                state = vocab,
                showStress = study.showStress,
                callbacks = callbacks,
                modifier = contentModifier
            )
            2 -> GrammarQuizScreen(
                state = grammar,
                examState = examDrills,
                grammarGuides = grammarGuides,
                showStress = study.showStress,
                callbacks = callbacks,
                modifier = contentModifier
            )
            else -> ProgressScreen(
                state = progress,
                showStress = study.showStress,
                callbacks = callbacks,
                modifier = contentModifier
            )
        }
    }

    detailWord?.let { selected ->
        WordDetailBottomSheet(
            word = selected,
            isBookmarked = selected.id in study.bookmarkedIds,
            showStress = study.showStress,
            onDismiss = vm::onDismissDetailWord,
            onPlayAudio = callbacks.onPlayAudio,
            onToggleBookmark = { callbacks.onToggleBookmark(selected.id) },
            onOpenWordById = callbacks.onOpenWordById
        )
    }
}
