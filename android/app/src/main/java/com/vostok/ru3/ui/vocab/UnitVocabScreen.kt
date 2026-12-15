package com.vostok.ru3.ui.vocab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.ui.VocabUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.components.PageHeading
import com.vostok.ru3.ui.components.SectionTabs
import com.vostok.ru3.ui.components.StressedRussianText
import com.vostok.ru3.ui.components.UnitPicker
import com.vostok.ru3.ui.components.grammarLabel

private val POS_FILTERS = listOf(
    null to "全部",
    "verb" to "动词",
    "noun" to "名词",
    "adj" to "形容词",
    "adv" to "副词",
    "phrase" to "积极短语"
)

@Composable
fun UnitVocabScreen(
    state: VocabUiState,
    showStress: Boolean,
    callbacks: VostokUiCallbacks,
    modifier: Modifier = Modifier
) {
    val displayWords = state.words
    val showingActivePhrases = state.selectedPos == "phrase"
    val colors = MaterialTheme.colorScheme
    val maxUnit = state.loadedUnits.maxOrNull() ?: 12

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            PageHeading("单元词库") {
                UnitPicker(state.selectedUnit, state.loadedUnits, callbacks.onSelectUnit)
            }
        }

        OutlinedTextField(
            value = state.query,
            onValueChange = callbacks.onVocabQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            placeholder = {
                Text(
                    if (state.selectedUnit == 0) "全书搜索俄语或中文"
                    else "搜索第 ${state.selectedUnit} 课俄语或中文"
                )
            },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (state.query.isNotEmpty()) {
                {
                    IconButton(onClick = { callbacks.onVocabQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "清空搜索")
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(3.dp)
        )

        SectionTabs(
            labels = POS_FILTERS.map { it.second },
            selected = POS_FILTERS.indexOfFirst { it.first == state.selectedPos }.coerceAtLeast(0)
        ) {
            callbacks.onSelectPosFilter(POS_FILTERS[it].first)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (state.selectedUnit == 0) "全书串联 (1–$maxUnit 课)" else "УРОК ${state.selectedUnit.toString().padStart(2, '0')}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Serif,
                color = colors.primary
            )
            Text(
                text = if (showingActivePhrases) "共 ${state.activePhrases.size} 条积极短语" else "共 ${displayWords.size} 词",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Serif,
                color = colors.onSurfaceVariant
            )
        }

        if (showingActivePhrases) {
            if (state.activePhrases.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.query.isBlank()) "当前范围暂无积极短语。" else "没有匹配的积极短语。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                    items(state.activePhrases, key = { it.phrase.id }) { item ->
                        HorizontalDivider(color = colors.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { callbacks.onOpenWordById(item.wordId) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                val srcZh = if (item.phrase.source == "dialogue") "对话" else "课文"
                                val unitPrefix = if (state.selectedUnit == 0) "第 ${item.unit} 课 · " else ""
                                Text(
                                    text = "${unitPrefix}积极短语（$srcZh）· 关联：${item.wordLemmaStressed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary
                                )
                                StressedRussianText(
                                    item.phrase.ruStressed,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp),
                                    showStress = showStress
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    item.phrase.zh,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { callbacks.onPlayAudio(item.phrase.audioPath) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, "播放短语发音", tint = colors.primary)
                            }
                        }
                    }
                }
            }
        } else if (displayWords.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.query.isBlank() && state.selectedPos == null) {
                        "第 ${state.selectedUnit} 课词库暂未导入（当前已内置第 1–$maxUnit 课）。"
                    } else {
                        "没有匹配的词条。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                items(displayWords, key = { it.id }) { word ->
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { callbacks.onOpenWordById(word.id) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val prefix = if (state.selectedUnit == 0) "第 ${word.unit} 课 · " else ""
                                Text(
                                    text = prefix + word.grammarLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary
                                )
                                if (word.id in state.bookmarkedIds) {
                                    Icon(
                                        imageVector = Icons.Outlined.Bookmark,
                                        contentDescription = "已收藏",
                                        tint = colors.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            StressedRussianText(
                                word.lemmaStressed,
                                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp),
                                showStress = showStress
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                word.meaningZh,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { callbacks.onPlayAudio(word.audioPath) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, "播放发音", tint = colors.primary)
                        }
                    }
                }
            }
        }
    }
    }
}
