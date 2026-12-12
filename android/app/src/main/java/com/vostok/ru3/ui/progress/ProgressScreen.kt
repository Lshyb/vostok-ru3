package com.vostok.ru3.ui.progress

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.BuildConfig
import com.vostok.ru3.ui.ProgressUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.WordMasteryLevel
import com.vostok.ru3.ui.components.EditorialMotion
import com.vostok.ru3.ui.components.EditorialProgressBar
import com.vostok.ru3.ui.components.EditorialSectionHeader
import com.vostok.ru3.ui.components.PageHeading
import com.vostok.ru3.ui.components.SectionTabs
import com.vostok.ru3.ui.components.StressedRussianText
import com.vostok.ru3.ui.components.editorialPressScale
import com.vostok.ru3.ui.components.posLabelZh

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    showStress: Boolean,
    refreshRateHz: Int = 60,
    callbacks: VostokUiCallbacks,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val totalWords = state.unitMasteries.sumOf { it.total }
    val totalMastered = state.unitMasteries.sumOf { it.mastered }
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 600.dp

        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                PageHeading("学习进度")
                Text(
                    text = "全书 ${state.unitMasteries.size} 课 · 共 $totalWords 词",
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    EditorialStat("今日已学", "${state.studiedToday} / ${state.dailyGoal}", Modifier.weight(1f))
                    EditorialStat("待复习", "${state.dueCount} 词", Modifier.weight(1f))
                    EditorialStat("连续打卡", "${state.streakDays} 天", Modifier.weight(1f))
                    EditorialStat("全书掌握", "$totalMastered / $totalWords", Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        EditorialStat("今日已学", "${state.studiedToday} / ${state.dailyGoal}", Modifier.weight(1f))
                        EditorialStat("待复习", "${state.dueCount} 词", Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        EditorialStat("连续打卡", "${state.streakDays} 天", Modifier.weight(1f))
                        EditorialStat("全书掌握", "$totalMastered / $totalWords", Modifier.weight(1f))
                    }
                }
            }

        EditorialSectionHeader(
            title = "各掌握水平词表",
            trailing = "点击词条查详情"
        )

        val levels = WordMasteryLevel.entries
        var selectedLevelIdx by rememberSaveable { mutableIntStateOf(0) }
        var showAllForLevel by remember(selectedLevelIdx) { mutableStateOf(false) }
        val activeLevel = levels[selectedLevelIdx.coerceIn(levels.indices)]
        val activeItems = state.wordsByLevel[activeLevel].orEmpty()

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTabs(
                labels = levels.map { lvl -> "${lvl.labelZh}(${state.wordsByLevel[lvl]?.size ?: 0})" },
                selected = selectedLevelIdx,
                onSelect = { selectedLevelIdx = it }
            )

            AnimatedContent(
                targetState = activeLevel,
                transitionSpec = {
                    fadeIn(tween(180, easing = EditorialMotion.EditorialEasing)) togetherWith fadeOut(tween(120))
                },
                label = "masteryLevelTab"
            ) { level ->
                val list = state.wordsByLevel[level].orEmpty()
                if (list.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceVariant)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = level.emptyHintZh,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { callbacks.onPracticeLevel(level) },
                            modifier = Modifier.fillMaxWidth().editorialPressScale(0.97f),
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.45f))
                        ) {
                            Text("到今日学习复习「${level.labelZh}」(${list.size} 词)")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
                        }

                        val visibleList = if (showAllForLevel) list else list.take(20)
                        Column {
                            visibleList.forEachIndexed { idx, item ->
                                if (idx > 0) HorizontalDivider(color = colors.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { callbacks.onOpenWordById(item.word.id) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "УРОК ${item.word.unit.toString().padStart(2, '0')} · ${posLabelZh(item.word.pos)} · ${item.nextDueLabelZh} · 已学${item.reps}次",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Serif,
                                            color = colors.primary
                                        )
                                        StressedRussianText(
                                            text = item.word.lemmaStressed,
                                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp),
                                            showStress = showStress
                                        )
                                        Text(
                                            text = item.word.meaningZh,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { callbacks.onPlayAudio(item.word.audioPath) }) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "播放发音",
                                            tint = colors.primary
                                        )
                                    }
                                }
                            }
                        }

                        if (list.size > 20) {
                            OutlinedButton(
                                onClick = { showAllForLevel = !showAllForLevel },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(3.dp),
                                border = BorderStroke(1.dp, colors.outlineVariant)
                            ) {
                                Text(if (showAllForLevel) "收起列表" else "展开全部 (${list.size} 词)")
                            }
                        }
                    }
                }
            }
        }

        EditorialSectionHeader(
            title = "各单元掌握进度",
            trailing = "$totalMastered / $totalWords"
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.unitMasteries.forEach { u ->
                val ratio = if (u.total <= 0) 0f else (u.mastered.toFloat() / u.total)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = u.unitNumber.toString().padStart(2, '0'),
                            fontFamily = FontFamily.Serif,
                            fontSize = 14.sp,
                            color = colors.primary,
                            modifier = Modifier.width(28.dp)
                        )
                        Text(
                            text = u.titleZh,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${u.mastered} / ${u.total}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Serif,
                            color = colors.onSurfaceVariant
                        )
                    }
                    EditorialProgressBar(progress = ratio)
                }
            }
        }

        EditorialSectionHeader(
            title = "生词本",
            trailing = "${state.bookmarkedWords.size} 词"
        )

        if (state.bookmarkedWords.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "暂无收藏生词。学习或查词时点击右上角书签即可加入。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        } else {
            Column {
                state.bookmarkedWords.forEachIndexed { idx, word ->
                    if (idx > 0) HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { callbacks.onOpenWordById(word.id) }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "УРОК ${word.unit.toString().padStart(2, '0')} · ${posLabelZh(word.pos)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Serif,
                                color = colors.primary
                            )
                            StressedRussianText(
                                text = word.lemmaStressed,
                                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp),
                                showStress = showStress
                            )
                            Text(
                                text = word.meaningZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { callbacks.onPlayAudio(word.audioPath) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "播放发音",
                                tint = colors.primary
                            )
                        }
                    }
                }
            }
        }
        EditorialSectionHeader(
            title = "数据继承与备份",
            trailing = "本地进度保护"
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "覆盖安装新版 APK 会自动继承本机学习进度；也可导出 JSON 文件用于重装恢复或手机↔平板迁移。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExportBackup,
                    modifier = Modifier.weight(1f).editorialPressScale(0.97f),
                    shape = RoundedCornerShape(3.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.5f))
                ) {
                    Text("导出学习进度")
                }
                OutlinedButton(
                    onClick = onImportBackup,
                    modifier = Modifier.weight(1f).editorialPressScale(0.97f),
                    shape = RoundedCornerShape(3.dp),
                    border = BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Text("导入恢复进度")
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = colors.outlineVariant)
        Text(
            text = "Восток 东方3 · v${BuildConfig.VERSION_NAME} · ${refreshRateHz}Hz",
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Serif,
            color = colors.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun EditorialStat(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        HorizontalDivider(color = colors.onSurface)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 24.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Normal,
            color = colors.primary
        )
    }
}
