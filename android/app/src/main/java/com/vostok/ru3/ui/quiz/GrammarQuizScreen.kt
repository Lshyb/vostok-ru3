package com.vostok.ru3.ui.quiz

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.core.model.ExamDrill
import com.vostok.ru3.core.model.GrammarGuide
import com.vostok.ru3.ui.ExamDrillType
import com.vostok.ru3.ui.ExamDrillsUiState
import com.vostok.ru3.ui.GrammarCategory
import com.vostok.ru3.ui.GrammarQuizUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.components.AnswerRow
import com.vostok.ru3.ui.components.EditorialInlineText
import com.vostok.ru3.ui.components.EditorialMarkdownContent
import com.vostok.ru3.ui.components.EditorialMotion
import com.vostok.ru3.ui.components.EditorialPill
import com.vostok.ru3.ui.components.editorialPressScale
import com.vostok.ru3.ui.components.PageHeading
import com.vostok.ru3.ui.components.SectionTabs
import com.vostok.ru3.ui.components.StressedRussianText
import com.vostok.ru3.ui.components.UnitPicker
import com.vostok.ru3.ui.theme.VostokColors
import kotlin.math.roundToInt

@Composable
fun GrammarQuizScreen(
    state: GrammarQuizUiState,
    examState: ExamDrillsUiState,
    grammarGuides: List<GrammarGuide> = emptyList(),
    showStress: Boolean,
    callbacks: VostokUiCallbacks,
    modifier: Modifier = Modifier
) {
    // 0 = 基俄考题, 1 = 词形测验, 2 = 语法精要
    var modeIndex by rememberSaveable { mutableIntStateOf(0) }
    val modeLabels = listOf("基俄考题", "词形测验", "语法精要")

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.padding(horizontal = 18.dp)) {
                PageHeading("考题语法") {
                    UnitPicker(examState.selectedUnit, examState.loadedUnits, callbacks.onSelectUnit)
                }
            }

            SectionTabs(modeLabels, modeIndex) { idx ->
                modeIndex = idx
            }

            AnimatedContent(
                targetState = modeIndex,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(EditorialMotion.TAB_DURATION_MS, easing = EditorialMotion.EditorialEasing)) +
                        slideInHorizontally(
                            tween(EditorialMotion.TAB_DURATION_MS, easing = EditorialMotion.EditorialEasing),
                            initialOffsetX = { (it * 0.04f * dir).roundToInt() }
                        )) togetherWith
                        (fadeOut(tween(140)) +
                            slideOutHorizontally(tween(140), targetOffsetX = { -(it * 0.04f * dir).roundToInt() }))
                },
                label = "quizModeTransition"
            ) { activeMode ->
                when (activeMode) {
                    0 -> ExamDrillsSection(
                        examState = examState,
                        showStress = showStress,
                        callbacks = callbacks
                    )
                    1 -> InflectionQuizBody(
                        state = state,
                        showStress = showStress,
                        callbacks = callbacks
                    )
                    else -> GrammarGuidesList(
                        guides = grammarGuides,
                        showStress = showStress,
                        callbacks = callbacks
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamDrillsSection(
    examState: ExamDrillsUiState,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ExamDrillType.entries) { type ->
                EditorialPill(
                    text = type.shortTabZh,
                    selected = examState.selectedType == type,
                    onClick = { callbacks.onSelectExamDrillType(type) }
                )
            }
        }

        ExamDrillsList(
            drills = examState.drills,
            drillType = examState.selectedType,
            showStress = showStress,
            callbacks = callbacks
        )
    }
}

@Composable
private fun ExamDrillsList(
    drills: List<ExamDrill>,
    drillType: ExamDrillType,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    val colors = MaterialTheme.colorScheme
    if (drills.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("当前范围暂无${drillType.labelZh}题库。", color = colors.onSurfaceVariant)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = drillType.specZh,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Serif,
                    color = colors.primary
                )
                Text(
                    text = "共 ${drills.size} 题",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        items(drills, key = { it.id }) { drill ->
            HorizontalDivider(color = colors.outlineVariant)
            ExamDrillEntry(
                drill = drill,
                drillType = drillType,
                defaultExpanded = false,
                showStress = showStress,
                callbacks = callbacks
            )
        }
        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamDrillEntry(
    drill: ExamDrill,
    drillType: ExamDrillType,
    defaultExpanded: Boolean,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    var revealed by remember(drill.id) { mutableStateOf(defaultExpanded) }
    val colors = MaterialTheme.colorScheme
    val hideAudioBeforeReveal = drillType == ExamDrillType.PHRASE_TRANSLATION

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sec = when (drill.section) {
                "lexics" -> "词汇"
                "text" -> "正文/课文"
                else -> "语法"
            }
            val pageStr = drill.pageNum?.let { " · p.$it" } ?: ""
            Text(
                text = "УРОК ${drill.unit.toString().padStart(2, '0')} · $sec$pageStr",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Serif,
                color = colors.primary
            )
            if (!hideAudioBeforeReveal) {
                IconButton(onClick = { callbacks.onPlayAudio(drill.audioPath) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "播放音频",
                        tint = colors.primary
                    )
                }
            }
        }

        Text(
            text = drill.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface
        )

        StressedRussianText(
            text = drill.promptText,
            style = MaterialTheme.typography.bodyLarge,
            showStress = showStress
        )

        val revealLabel = when (drillType) {
            ExamDrillType.RU_TO_ZH -> if (revealed) "收起参考译文与考点" else "核对参考译文与考点"
            ExamDrillType.PHRASE_TRANSLATION -> if (revealed) "收起俄语短语与重音" else "核对俄语短语与重音"
            else -> if (revealed) "收起标准答案与解析" else "核对标准答案与重音"
        }
        OutlinedButton(
            onClick = { revealed = !revealed },
            shape = RoundedCornerShape(3.dp),
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = null
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(revealLabel)
        }

        AnimatedVisibility(
            visible = revealed,
            enter = expandVertically(EditorialMotion.GentleIntSizeSpring) + fadeIn(tween(180)),
            exit = shrinkVertically(EditorialMotion.GentleIntSizeSpring) + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LeftRuledBlock(
                    background = VostokColors.SuccessContainer.copy(alpha = 0.72f),
                    ruleColor = VostokColors.SuccessSage
                ) {
                    if (drillType == ExamDrillType.RU_TO_ZH) {
                        Text(
                            text = drill.answerZh,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StressedRussianText(
                                text = drill.answerRuStressed,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                                showStress = showStress,
                                modifier = Modifier.weight(1f)
                            )
                            if (hideAudioBeforeReveal) {
                                IconButton(onClick = { callbacks.onPlayAudio(drill.audioPath) }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "播放短语音频",
                                        tint = colors.primary
                                    )
                                }
                            }
                        }
                        Text(
                            text = drill.answerZh,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                if (!drill.grammarNote.isNullOrBlank()) {
                    LeftRuledBlock(
                        background = colors.surfaceVariant,
                        ruleColor = colors.primary
                    ) {
                        Text(
                            text = "考点解析",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = drill.grammarNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurface
                        )
                    }
                }

                if (drill.linkedWordIds.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        drill.linkedWordIds.take(5).forEach { wid ->
                            val shortLabel = wid.substringAfter('_').substringBeforeLast('_')
                            EditorialPill(
                                text = "查词：$shortLabel",
                                onClick = { callbacks.onOpenWordById(wid) }
                            )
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
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                EditorialPill(
                    text = "综合词形",
                    selected = state.selectedCategory == null,
                    onClick = { callbacks.onSelectGrammarCategory(null) }
                )
            }
            items(GrammarCategory.entries) { cat ->
                EditorialPill(
                    text = cat.labelZh,
                    selected = state.selectedCategory == cat,
                    onClick = { callbacks.onSelectGrammarCategory(cat) }
                )
            }
        }

        Column(Modifier.padding(horizontal = 18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "连对 ${state.streak}",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Serif,
                    color = colors.primary
                )
                val rate = if (state.totalAnswered == 0) 0 else (state.correctCount * 100 / state.totalAnswered)
                Text(
                    text = "正确率 $rate% (${state.correctCount}/${state.totalAnswered})",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Serif,
                    color = colors.onSurfaceVariant
                )
            }
            HorizontalDivider(color = colors.outlineVariant)
        }

        if (question == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("当前分类暂无题目。", color = colors.onSurfaceVariant)
            }
            return
        }

        AnimatedContent(
            targetState = question.id,
            transitionSpec = {
                (fadeIn(tween(EditorialMotion.CARD_DURATION_MS, easing = EditorialMotion.EditorialEasing)) +
                    slideInHorizontally(
                        tween(EditorialMotion.CARD_DURATION_MS, easing = EditorialMotion.EditorialEasing),
                        initialOffsetX = { (it * 0.04f).roundToInt() }
                    )) togetherWith
                    (fadeOut(tween(140)) +
                        slideOutHorizontally(tween(140), targetOffsetX = { -(it * 0.04f).roundToInt() }))
            },
            label = "quizQuestionTransition"
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialPill(text = question.category.labelZh, selected = true)
                        question.audioPath?.let { path ->
                            IconButton(onClick = { callbacks.onPlayAudio(path) }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "听原音",
                                    tint = colors.primary
                                )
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
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 26.sp),
                        showStress = showStress
                    )
                    question.contextRuStressed?.let { ctx ->
                        StressedRussianText(
                            text = ctx,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            showStress = showStress
                        )
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .selectableGroup()
                ) {
                    question.options.forEachIndexed { idx, opt ->
                        AnswerRow(
                            index = idx,
                            chosen = state.selectedIndex,
                            correctIndex = question.correctIndex,
                            revealed = state.selectedIndex != null,
                            onSelect = callbacks.onSelectQuizOption
                        ) {
                            StressedRussianText(opt, style = MaterialTheme.typography.bodyLarge, showStress = showStress)
                        }
                    }
                }

                if (state.selectedIndex != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LeftRuledBlock(
                            background = colors.surfaceVariant,
                            ruleColor = colors.primary
                        ) {
                            Text(
                                text = "语法解析",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(question.explanationZh, style = MaterialTheme.typography.bodyMedium)
                        }
                        Button(
                            onClick = callbacks.onNextQuizQuestion,
                            modifier = Modifier.fillMaxWidth().editorialPressScale(0.97f),
                            shape = RoundedCornerShape(3.dp)
                        ) {
                            Text("下一题")
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
private fun GrammarGuidesList(
    guides: List<GrammarGuide>,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    val colors = MaterialTheme.colorScheme
    if (guides.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("当前范围暂无语法精要。", color = colors.onSurfaceVariant)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "共 ${guides.size} 个语法专题",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Serif,
                    color = colors.primary
                )
                Text(
                    text = "《大学俄语3》× 黄颖《新编俄语语法》",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        items(guides, key = { it.id }) { guide ->
            HorizontalDivider(color = colors.outlineVariant)
            GrammarGuideEntry(
                guide = guide,
                showStress = showStress,
                callbacks = callbacks
            )
        }
        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrammarGuideEntry(
    guide: GrammarGuide,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    var expanded by remember(guide.id) { mutableStateOf(true) }
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "УРОК ${guide.unit.toString().padStart(2, '0')} · ${guide.textbookPages}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Serif,
                color = colors.primary
            )
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (expanded) "收起详情" else "展开详情",
                    tint = colors.primary
                )
            }
        }

        Text(
            text = guide.title,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp),
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "黄颖《新编俄语语法》：${guide.huangYingRef}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.primary
        )

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(EditorialMotion.GentleIntSizeSpring) + fadeIn(tween(180)),
            exit = shrinkVertically(EditorialMotion.GentleIntSizeSpring) + fadeOut(tween(140))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialMarkdownContent(
                    markdown = guide.summaryMd,
                    showStress = showStress
                )

                if (guide.keyRules.isNotEmpty()) {
                    LeftRuledBlock(
                        background = colors.surfaceVariant,
                        ruleColor = colors.primary
                    ) {
                        Text(
                            text = "核心规则要点",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        guide.keyRules.forEachIndexed { idx, rule ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Text(
                                    text = "${idx + 1}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Serif,
                                    color = colors.primary,
                                    modifier = Modifier.width(20.dp)
                                )
                                EditorialInlineText(
                                    text = rule,
                                    showStress = showStress,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f)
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
                            color = colors.primary
                        )
                        guide.examples.forEach { ex ->
                            LeftRuledBlock(
                                background = VostokColors.SuccessContainer.copy(alpha = 0.55f),
                                ruleColor = VostokColors.SuccessSage
                            ) {
                                StressedRussianText(
                                    text = ex.ruStressed,
                                    style = MaterialTheme.typography.bodyMedium,
                                    showStress = showStress
                                )
                                EditorialInlineText(
                                    text = ex.zh,
                                    showStress = showStress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                ex.note?.let { n ->
                                    EditorialInlineText(
                                        text = "注：$n",
                                        showStress = showStress,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary
                                    )
                                }
                            }
                        }
                    }
                }

                if (guide.relatedUnits.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        guide.relatedUnits.forEach { relUnit ->
                            EditorialPill(
                                text = "串联第 $relUnit 课",
                                onClick = { callbacks.onSelectUnit(relUnit) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeftRuledBlock(
    background: Color,
    ruleColor: Color,
    content: @Composable () -> Unit
) {
    Surface(
        color = background,
        shape = RoundedCornerShape(3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = ruleColor,
                    topLeft = Offset.Zero,
                    size = Size(3.dp.toPx(), size.height)
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 13.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            content()
        }
    }
}
