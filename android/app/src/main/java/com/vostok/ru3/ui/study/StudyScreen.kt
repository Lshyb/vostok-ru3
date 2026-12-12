package com.vostok.ru3.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.ui.FsrsRating
import com.vostok.ru3.ui.StudyMode
import com.vostok.ru3.ui.StudyUiState
import com.vostok.ru3.ui.VostokUiCallbacks
import com.vostok.ru3.ui.components.StressedRussianText
import com.vostok.ru3.ui.components.WordDetailBottomSheet
import com.vostok.ru3.ui.components.exampleSourceLabelZh
import com.vostok.ru3.ui.components.posLabelZh
import com.vostok.ru3.ui.theme.VostokColors

@Composable
fun StudyScreen(
    state: StudyUiState,
    callbacks: VostokUiCallbacks,
    modifier: Modifier = Modifier
) {
    var detailWord by remember { mutableStateOf<Word?>(null) }
    val card = state.currentCard

    if (card == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = VostokColors.SuccessSage
                )
                Text("第 ${state.unitNumber} 课今日学习已完成！", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "你可以去“单元词库”查阅完整变格变位表，或在“语法测验”巩固。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    val word = card.word
    val isBookmarked = word.id in state.bookmarkedIds
    val showAnswerDetails = state.isRevealed || state.selectedOptionIndex != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top bar: progress + mode + stress toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AssistChip(
                onClick = {},
                label = { Text("Урок ${state.unitNumber} · ${state.currentIndex + 1}/${state.cards.size}") }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StudyMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.mode == mode,
                        onClick = { callbacks.onSelectStudyMode(mode) },
                        label = { Text(mode.labelZh, style = MaterialTheme.typography.labelSmall) }
                    )
                }
                IconButton(onClick = callbacks.onToggleStress) {
                    Icon(
                        imageVector = if (state.showStress) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "切换重音显示",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        LinearProgressIndicator(
            progress = { (state.currentIndex + 1).toFloat() / state.cards.size.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth()
        )

        // Hero Baicizhan-style card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = posLabelZh(word.pos),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { callbacks.onToggleBookmark(word.id) }) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "收藏",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (state.mode == StudyMode.AUDIO_TO_MEANING && !showAnswerDetails) {
                    FilledTonalIconButton(
                        onClick = { callbacks.onPlayAudio(word.audioPath) },
                        modifier = Modifier.size(76.dp),
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = "听音辨词",
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "点击听取俄语发音，选择正确中文释义",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    StressedRussianText(
                        text = word.lemmaStressed,
                        style = MaterialTheme.typography.displaySmall,
                        showStress = state.showStress
                    )
                    FilledTonalButton(
                        onClick = { callbacks.onPlayAudio(word.audioPath) },
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("标准发音")
                    }
                }

                word.morphology?.verb?.let { verb ->
                    val pairText = verb.aspectPair?.let { "对应体 $it" } ?: ""
                    val govText = verb.government.firstOrNull()?.pattern?.let { "接格 $it" } ?: ""
                    val meta = listOf(pairText, govText).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        StressedRussianText(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            showStress = state.showStress
                        )
                    }
                }
            }
        }

        // 4-choice options
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            card.options.forEachIndexed { idx, option ->
                val selected = state.selectedOptionIndex == idx
                val isCorrect = idx == card.correctOptionIndex
                val containerColor = when {
                    state.selectedOptionIndex == null -> MaterialTheme.colorScheme.surface
                    isCorrect -> VostokColors.SuccessContainer
                    selected && !isCorrect -> VostokColors.ErrorContainer
                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                }
                val borderColor = when {
                    state.selectedOptionIndex == null -> MaterialTheme.colorScheme.outline
                    isCorrect -> VostokColors.SuccessSage
                    selected && !isCorrect -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                }

                Surface(
                    onClick = { if (state.selectedOptionIndex == null) callbacks.onSelectStudyOption(idx) },
                    shape = RoundedCornerShape(14.dp),
                    color = containerColor,
                    border = BorderStroke(1.2.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${'A' + idx}.",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }

        if (!showAnswerDetails) {
            TextButton(
                onClick = callbacks.onRevealStudyCard,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("直接查看释义与课本原句")
            }
        } else {
            // Revealed textbook context + morphology shortcut + FSRS ratings
            val phrase = word.phrases.firstOrNull()
            val example = word.examples.firstOrNull()
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "释义：${word.meaningZh}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (phrase != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                StressedRussianText(
                                    text = "搭配：${phrase.ruStressed}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    showStress = state.showStress
                                )
                                Text(phrase.zh, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { callbacks.onPlayAudio(phrase.audioPath) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "读短语", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (example != null) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exampleSourceLabelZh(example.source) + (example.pageNum?.let { " · p.$it" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                StressedRussianText(
                                    text = example.ruStressed,
                                    style = MaterialTheme.typography.bodyMedium,
                                    showStress = state.showStress
                                )
                                if (example.zh.isNotBlank()) {
                                    Text(example.zh, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { callbacks.onPlayAudio(example.audioPath) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "读例句", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { detailWord = word },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("查看完整变格 / 变位 / 形动词表")
                    }
                }
            }

            // Bottom FSRS rating bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FsrsRating.entries.forEach { rating ->
                    val btnColor = when (rating) {
                        FsrsRating.AGAIN -> MaterialTheme.colorScheme.secondary
                        FsrsRating.HARD -> VostokColors.WarningAmber
                        FsrsRating.GOOD -> MaterialTheme.colorScheme.primary
                        FsrsRating.EASY -> VostokColors.SuccessSage
                    }
                    FilledTonalButton(
                        onClick = { callbacks.onRateCard(word.id, rating) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = btnColor.copy(alpha = 0.14f),
                            contentColor = btnColor
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(rating.labelZh, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(rating.hintZh, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }

    detailWord?.let { selected ->
        WordDetailBottomSheet(
            word = selected,
            isBookmarked = selected.id in state.bookmarkedIds,
            showStress = state.showStress,
            onDismiss = { detailWord = null },
            onPlayAudio = callbacks.onPlayAudio,
            onToggleBookmark = { callbacks.onToggleBookmark(selected.id) }
        )
    }
}
