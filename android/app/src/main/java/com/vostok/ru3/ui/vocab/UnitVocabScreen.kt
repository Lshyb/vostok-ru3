package com.vostok.ru3.ui.vocab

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.ui.VocabUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.components.StressedRussianText
import com.vostok.ru3.ui.components.posLabelZh

private val POS_FILTERS = listOf(
    null to "全部",
    "verb" to "动词",
    "noun" to "名词",
    "adj" to "形容词",
    "adv" to "副词",
    "phrase" to "短语"
)

@Composable
fun UnitVocabScreen(
    state: VocabUiState,
    showStress: Boolean,
    callbacks: VostokUiCallbacks,
    modifier: Modifier = Modifier
) {
    val displayWords = state.words

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = state.selectedUnit == 0,
                    onClick = { callbacks.onSelectUnit(0) },
                    label = { Text("全书串联 (1-${state.loadedUnits.maxOrNull() ?: 1}课)") }
                )
            }
            items((1..12).toList()) { unit ->
                val ready = unit in state.loadedUnits
                FilterChip(
                    selected = state.selectedUnit == unit,
                    onClick = { callbacks.onSelectUnit(unit) },
                    label = { Text(if (ready) "第 $unit 课" else "第 $unit 课(待更)") }
                )
            }
        }

        OutlinedTextField(
            value = state.query,
            onValueChange = callbacks.onVocabQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = {
                Text(
                    if (state.selectedUnit == 0) "全书跨课检索（支持俄语去重音、е/ё、中文）..."
                    else "搜索第 ${state.selectedUnit} 课俄语词形或中文释义..."
                )
            },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(POS_FILTERS) { (posKey, label) ->
                FilterChip(
                    selected = state.selectedPos == posKey,
                    onClick = { callbacks.onSelectPosFilter(posKey) },
                    label = { Text(label) }
                )
            }
        }

        if (displayWords.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.query.isBlank() && state.selectedPos == null) {
                        "第 ${state.selectedUnit} 课词库暂未导入（当前已内置第 1–${state.loadedUnits.maxOrNull() ?: 1} 课）。"
                    } else {
                        "没有匹配的词条。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(displayWords, key = { it.id }) { word ->
                    Card(
                        onClick = { callbacks.onOpenWordById(word.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StressedRussianText(
                                        text = word.lemmaStressed,
                                        style = MaterialTheme.typography.titleMedium,
                                        showStress = showStress
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = buildMiniTag(word, showUnit = state.selectedUnit == 0),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = word.meaningZh,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { callbacks.onPlayAudio(word.audioPath) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "播放发音",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildMiniTag(word: Word, showUnit: Boolean): String {
    val prefix = if (showUnit) "U${word.unit} · " else ""
    val base = posLabelZh(word.pos)
    word.morphology?.noun?.let { return "$prefix$base · ${it.gender}" }
    word.morphology?.verb?.let {
        val asp = if (it.aspect == "pf") "сов." else "несов."
        return "$prefix$base · $asp"
    }
    return "$prefix$base"
}
