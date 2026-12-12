package com.vostok.ru3.ui.quiz

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vostok.ru3.core.model.ExamDrill
import com.vostok.ru3.core.model.GrammarGuide
import com.vostok.ru3.ui.ExamDrillType
import com.vostok.ru3.ui.ExamDrillsUiState
import com.vostok.ru3.ui.GrammarCategory
import com.vostok.ru3.ui.GrammarQuizUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.components.StressedRussianText
import com.vostok.ru3.ui.theme.VostokColors

@Composable
fun GrammarQuizScreen(
    state: GrammarQuizUiState,
    examState: ExamDrillsUiState,
    grammarGuides: List<GrammarGuide> = emptyList(),
    showStress: Boolean,
    callbacks: VostokUiCallbacks,
    modifier: Modifier = Modifier
) {
    // 0 = 单词精讲, 1 = 连词成句, 2 = 汉译俄, 3 = 词形测验, 4 = 语法精要
    var modeIndex by rememberSaveable { mutableIntStateOf(0) }
    val modeLabels = listOf("单词精讲", "连词成句", "汉译俄", "词形测验", "语法精要")

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Unit selector strip (All 1-8 linked + individual lessons)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = examState.selectedUnit == 0,
                    onClick = { callbacks.onSelectUnit(0) },
                    label = { Text("全书串联 (1-${examState.loadedUnits.maxOrNull() ?: 1}课)") }
                )
            }
            items(examState.loadedUnits) { unit ->
                FilterChip(
                    selected = examState.selectedUnit == unit,
                    onClick = { callbacks.onSelectUnit(unit) },
                    label = { Text("第 $unit 课") }
                )
            }
        }

        // 4 exam mode tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(modeLabels.indices.toList()) { idx ->
                FilterChip(
                    selected = modeIndex == idx,
                    onClick = {
                        modeIndex = idx
                        when (idx) {
                            0 -> callbacks.onSelectExamDrillType(ExamDrillType.WORD_DEEP_DIVE)
                            1 -> callbacks.onSelectExamDrillType(ExamDrillType.SENTENCE_BUILDER)
                            2 -> callbacks.onSelectExamDrillType(ExamDrillType.ZH_TO_RU)
                        }
                    },
                    label = { Text(modeLabels[idx]) }
                )
            }
        }

        if (modeIndex in 0..2) {
            ExamDrillsList(
                drills = examState.drills,
                drillType = examState.selectedType,
                showStress = showStress,
                callbacks = callbacks
            )
        } else if (modeIndex == 3) {
            InflectionQuizBody(
                state = state,
                showStress = showStress,
                callbacks = callbacks
            )
        } else {
            GrammarGuidesList(
                guides = grammarGuides,
                showStress = showStress,
                callbacks = callbacks
            )
        }
    }
}

@Composable
private fun GrammarGuidesList(
    guides: List<GrammarGuide>,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    if (guides.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("当前范围暂无语法精要。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "共 ${guides.size} 个语法专题（综合《大学俄语3》与黄颖《新编俄语语法》）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(guides, key = { it.id }) { guide ->
            GrammarGuideCard(
                guide = guide,
                showStress = showStress,
                callbacks = callbacks
            )
        }
        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrammarGuideCard(
    guide: GrammarGuide,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    var expanded by remember(guide.id) { mutableStateOf(true) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "第 ${guide.unit} 课 · ${guide.textbookPages}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (expanded) "收起详情" else "展开详情",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = guide.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "黄颖《新编俄语语法》：${guide.huangYingRef}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = guide.summaryMd,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (guide.keyRules.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "核心规则要点",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                guide.keyRules.forEachIndexed { idx, rule ->
                                    Text(
                                        text = "${idx + 1}. $rule",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    if (guide.examples.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "典型例句",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            guide.examples.forEach { ex ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = VostokColors.SuccessContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        StressedRussianText(
                                            text = ex.ruStressed,
                                            style = MaterialTheme.typography.bodyMedium,
                                            showStress = showStress
                                        )
                                        Text(
                                            text = ex.zh,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        ex.note?.let { n ->
                                            Text(
                                                text = "注：$n",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (guide.relatedUnits.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            guide.relatedUnits.forEach { relUnit ->
                                AssistChip(
                                    onClick = { callbacks.onSelectUnit(relUnit) },
                                    label = { Text("串联第 $relUnit 课") }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamDrillsList(
    drills: List<ExamDrill>,
    drillType: ExamDrillType,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    if (drills.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("当前范围暂无${drillType.labelZh}题库。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "共 ${drills.size} 道${drillType.labelZh}（点击关联词可直达词形表）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(drills, key = { it.id }) { drill ->
            ExamDrillCard(
                drill = drill,
                defaultExpanded = drillType == ExamDrillType.WORD_DEEP_DIVE,
                showStress = showStress,
                callbacks = callbacks
            )
        }
        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamDrillCard(
    drill: ExamDrill,
    defaultExpanded: Boolean,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    var revealed by remember(drill.id) { mutableStateOf(defaultExpanded) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        val sec = if (drill.section == "lexics") "词汇精讲" else "语法专项"
                        Text(
                            text = "第${drill.unit}课 · $sec" + (drill.pageNum?.let { " p.$it" } ?: ""),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                IconButton(onClick = { callbacks.onPlayAudio(drill.audioPath) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "播放例句音频",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = drill.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            StressedRussianText(
                text = drill.promptText,
                style = MaterialTheme.typography.bodyLarge,
                showStress = showStress
            )

            OutlinedButton(
                onClick = { revealed = !revealed },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (revealed) "收起标准答案与解析" else "核对标准答案与重音")
            }

            AnimatedVisibility(visible = revealed) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = VostokColors.SuccessContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StressedRussianText(
                                text = drill.answerRuStressed,
                                style = MaterialTheme.typography.titleMedium,
                                showStress = showStress
                            )
                            Text(
                                text = drill.answerZh,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!drill.grammarNote.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "考点解析：${drill.grammarNote}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (drill.linkedWordIds.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            drill.linkedWordIds.take(5).forEach { wid ->
                                val shortLabel = wid.substringAfter('_').substringBeforeLast('_')
                                AssistChip(
                                    onClick = { callbacks.onOpenWordById(wid) },
                                    label = { Text("查词：$shortLabel", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InflectionQuizBody(
    state: GrammarQuizUiState,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    val question = state.currentQuestion

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = state.selectedCategory == null,
                    onClick = { callbacks.onSelectGrammarCategory(null) },
                    label = { Text("综合词形") }
                )
            }
            items(GrammarCategory.entries) { cat ->
                FilterChip(
                    selected = state.selectedCategory == cat,
                    onClick = { callbacks.onSelectGrammarCategory(cat) },
                    label = { Text(cat.labelZh) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "连对：${state.streak}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            val rate = if (state.totalAnswered == 0) 0 else (state.correctCount * 100 / state.totalAnswered)
            Text(
                text = "正确率：$rate% (${state.correctCount}/${state.totalAnswered})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (question == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("当前分类暂无题目。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = question.category.labelZh,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    question.audioPath?.let { path ->
                        IconButton(onClick = { callbacks.onPlayAudio(path) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "听原音", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Text(
                    text = question.promptZh,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                StressedRussianText(
                    text = question.stemRuStressed,
                    style = MaterialTheme.typography.headlineSmall,
                    showStress = showStress
                )
                question.contextRuStressed?.let { ctx ->
                    StressedRussianText(
                        text = ctx,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        showStress = showStress
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            question.options.forEachIndexed { idx, opt ->
                val isSelected = state.selectedIndex == idx
                val isCorrect = idx == question.correctIndex
                val bg = when {
                    state.selectedIndex == null -> MaterialTheme.colorScheme.surface
                    isCorrect -> VostokColors.SuccessContainer
                    isSelected && !isCorrect -> VostokColors.ErrorContainer
                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                }
                val border = when {
                    state.selectedIndex == null -> MaterialTheme.colorScheme.outline
                    isCorrect -> VostokColors.SuccessSage
                    isSelected && !isCorrect -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                }

                Surface(
                    onClick = { if (state.selectedIndex == null) callbacks.onSelectQuizOption(idx) },
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    border = BorderStroke(1.2.dp, border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${'A' + idx}.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        StressedRussianText(
                            text = opt,
                            style = MaterialTheme.typography.bodyLarge,
                            showStress = showStress
                        )
                    }
                }
            }
        }

        if (state.selectedIndex != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("语法解析", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(question.explanationZh, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button(
                onClick = callbacks.onNextQuizQuestion,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("下一题")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}
