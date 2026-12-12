package com.vostok.ru3

import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.vostok.ru3.core.VostokMainViewModel
import com.vostok.ru3.core.display.applyOptimalRefreshRate
import com.vostok.ru3.core.display.observeDisplayRefreshRate
import com.vostok.ru3.core.display.unregisterDisplayRefreshRate
import com.vostok.ru3.ui.components.EditorialMotion
import com.vostok.ru3.ui.components.EditorialNavigation
import com.vostok.ru3.ui.components.EditorialNavigationRail
import com.vostok.ru3.ui.components.VostokLaunchOverlay
import com.vostok.ru3.ui.components.WordDetailBottomSheet
import com.vostok.ru3.ui.progress.ProgressScreen
import com.vostok.ru3.ui.quiz.GrammarQuizScreen
import com.vostok.ru3.ui.study.StudyScreen
import com.vostok.ru3.ui.theme.VostokRu3Theme
import com.vostok.ru3.ui.vocab.UnitVocabScreen
import kotlin.math.roundToInt

private var splashPlayedInProcess = false

class MainActivity : ComponentActivity() {
    private val refreshRateHz = mutableIntStateOf(60)
    private var displayListener: DisplayManager.DisplayListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        refreshRateHz.intValue = applyOptimalRefreshRate().roundToInt()
        displayListener = observeDisplayRefreshRate { hz ->
            refreshRateHz.intValue = hz
        }

        setContent {
            VostokRu3Theme {
                val activeHz by refreshRateHz
                Box(Modifier.fillMaxSize()) {
                    VostokAppShell(refreshRateHz = activeHz)
                    var showSplash by remember { mutableStateOf(!splashPlayedInProcess) }
                    if (showSplash) {
                        VostokLaunchOverlay(
                            onFinished = {
                                splashPlayedInProcess = true
                                showSplash = false
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshRateHz.intValue = applyOptimalRefreshRate().roundToInt()
    }

    override fun onDestroy() {
        unregisterDisplayRefreshRate(displayListener)
        displayListener = null
        super.onDestroy()
    }
}

@Composable
fun VostokAppShell(
    refreshRateHz: Int = 60,
    vm: VostokMainViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabState = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    val study by vm.studyUiState.collectAsState()
    val vocab by vm.vocabUiState.collectAsState()
    val grammar by vm.grammarQuizUiState.collectAsState()
    val examDrills by vm.examDrillsUiState.collectAsState()
    val grammarGuides by vm.grammarGuidesUiState.collectAsState()
    val progress by vm.progressUiState.collectAsState()
    val detailWord by vm.activeDetailWord.collectAsState()
    val detailCanGoBack by vm.canNavigateBackDetail.collectAsState()
    val errorMessage by vm.errorMessage.collectAsState()
    val statusMessage by vm.statusMessage.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val callbacks = vm.callbacks
    val shellCallbacks = remember(callbacks) {
        callbacks.copy(
            onPracticeLevel = { level ->
                callbacks.onPracticeLevel(level)
                selectedTab = 0
            }
        )
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = vm.exportProgressJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入备份文件")
                }
            }.onSuccess {
                snackbarHostState.showSnackbar("学习进度已导出保存")
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "导出备份失败")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("无法读取备份文件")
                }
            }.onSuccess { rawJson ->
                vm.importProgressJson(rawJson)
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "导入备份失败")
            }
        }
    }

    LaunchedEffect(errorMessage) {
        val msg = errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearError()
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearStatus()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp

        Row(Modifier.fillMaxSize()) {
            if (isTablet) {
                EditorialNavigationRail(selectedTab) { selectedTab = it }
            }

            Scaffold(
                modifier = Modifier.weight(1f).fillMaxSize(),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isTablet) {
                        EditorialNavigation(selectedTab) { selectedTab = it }
                    }
                }
            ) { innerPadding ->
                val contentModifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(tween(EditorialMotion.TAB_DURATION_MS, easing = EditorialMotion.EditorialEasing)) +
                            slideInHorizontally(
                                animationSpec = tween(EditorialMotion.TAB_DURATION_MS, easing = EditorialMotion.EditorialEasing),
                                initialOffsetX = { (it * 0.04f * dir).roundToInt() }
                            )) togetherWith
                            (fadeOut(tween(150)) +
                                slideOutHorizontally(
                                    animationSpec = tween(150),
                                    targetOffsetX = { -(it * 0.04f * dir).roundToInt() }
                                ))
                    },
                    label = "appTabTransition"
                ) { activeTab ->
                    tabState.SaveableStateProvider(activeTab) {
                        when (activeTab) {
                            0 -> StudyScreen(
                                state = study,
                                unitTitle = progress.unitMasteries.firstOrNull {
                                    it.unitNumber == study.currentCard?.word?.unit
                                }?.titleZh.orEmpty(),
                                callbacks = shellCallbacks,
                                modifier = contentModifier
                            )
                            1 -> UnitVocabScreen(
                                state = vocab,
                                showStress = study.showStress,
                                callbacks = shellCallbacks,
                                modifier = contentModifier
                            )
                            2 -> GrammarQuizScreen(
                                state = grammar,
                                examState = examDrills,
                                grammarGuides = grammarGuides,
                                showStress = study.showStress,
                                callbacks = shellCallbacks,
                                modifier = contentModifier
                            )
                            else -> ProgressScreen(
                                state = progress,
                                showStress = study.showStress,
                                refreshRateHz = refreshRateHz,
                                callbacks = shellCallbacks,
                                onExportBackup = {
                                    exportBackupLauncher.launch("vostok_ru3_backup_${java.time.LocalDate.now()}.json")
                                },
                                onImportBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = contentModifier
                            )
                        }
                    }
                }
            }
        }
    }

    detailWord?.let { selected ->
        WordDetailBottomSheet(
            word = selected,
            isBookmarked = selected.id in study.bookmarkedIds,
            showStress = study.showStress,
            canNavigateBack = detailCanGoBack,
            onNavigateBack = vm::onNavigateBackDetailWord,
            onDismiss = vm::onDismissDetailWord,
            onPlayAudio = callbacks.onPlayAudio,
            onToggleBookmark = { callbacks.onToggleBookmark(selected.id) },
            onOpenWordById = callbacks.onOpenWordById
        )
    }
}
