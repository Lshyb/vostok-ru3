package com.vostok.ru3.ui.study

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.ui.*
import com.vostok.ru3.ui.components.*
import kotlin.math.roundToInt

@Composable
fun StudyScreen(
    state: StudyUiState,
    callbacks: VostokUiCallbacks,
    modifier: Modifier = Modifier,
    unitTitle: String = ""
) {
    val card = state.currentCard
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(card?.word?.id, state.currentIndex, state.unitNumber, state.isRevealed) { scroll.scrollTo(0) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight < 650.dp
        val gap = ((maxHeight - 572.dp) / 3.5f).coerceIn(4.dp, 66.dp)
        val rowHeight = (52.dp + (maxHeight - 590.dp) * .06f).coerceIn(52.dp, 64.dp)
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = if (maxWidth < 380.dp) 16.dp else 22.dp)
                .padding(bottom = 12.dp)
        ) {
            PageHeading("Восток") {
                UnitPicker(state.unitNumber, state.loadedUnits, callbacks.onSelectUnit)
            }
            if (card == null) {
                Spacer(Modifier.height(40.dp))
                Text(
                    text = if (state.totalInUnit == 0) {
                        if (unitTitle.isEmpty()) "今日学习" else unitTitle
                    } else {
                        "本轮学习已完成"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (state.totalInUnit == 0) {
                        "当前没有待学卡片。可在右上角切换课程，或到考题语法继续练习。"
                    } else {
                        "今日已学 ${state.studiedToday} 词 · 当前范围累计已学 ${state.studiedInUnit} / ${state.totalInUnit} 词。"
                    },
                    color = colors.onSurfaceVariant
                )
                if (state.totalInUnit > 0) {
                    Spacer(Modifier.height(22.dp))
                    val allStudied = state.studiedInUnit >= state.totalInUnit
                    Button(
                        onClick = callbacks.onStartNextRound,
                        modifier = Modifier.fillMaxWidth().editorialPressScale(0.97f),
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(if (allStudied) "再来一轮巩固复习（20 词）" else "继续下一轮新词（+20 词）")
                    }
                    if (!allStudied && state.studiedInUnit > 0) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = callbacks.onReviewStudiedRound,
                            modifier = Modifier.fillMaxWidth().editorialPressScale(0.97f),
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.dp, colors.outlineVariant)
                        ) {
                            Text("强化复习已学词汇（共 ${state.studiedInUnit} 词）")
                        }
                    }
                }
                return@Column
            }
            val word = card.word
            val revealed = state.isRevealed || state.selectedOptionIndex != null
            val listening = state.mode == StudyMode.AUDIO_TO_MEANING && !revealed
            val saved = word.id in state.bookmarkedIds
            val current = state.currentIndex + 1
            Row(Modifier.padding(vertical = if (compact) 9.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("УРОК " + word.unit.toString().padStart(2, '0'), color = colors.primary,
                    fontSize = 14.sp, letterSpacing = 1.3.sp, fontFamily = FontFamily.Serif)
                Spacer(Modifier.padding(horizontal = 10.dp).width(1.dp).height(17.dp).background(colors.outline))
                Text(unitTitle, modifier = Modifier.weight(1f), fontSize = 15.sp, lineHeight = 21.sp)
                Spacer(Modifier.width(8.dp))
                Text(current.toString().padStart(2, '0') + " / " + state.cards.size,
                    fontSize = 16.sp, fontFamily = FontFamily.Serif)
            }
            val animatedProgress by animateFloatAsState(
                targetValue = current.toFloat() / state.cards.size,
                animationSpec = EditorialMotion.SnappySpring,
                label = "studyProgress"
            )
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                trackColor = colors.outlineVariant, strokeCap = StrokeCap.Butt,
                gapSize = 0.dp, drawStopIndicator = {}
            )
            val bookmarkScale by animateFloatAsState(
                targetValue = if (saved) 1.12f else 1f,
                animationSpec = EditorialMotion.SnappySpring,
                label = "bookmarkScale"
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StudyOptions(state, callbacks)
                card.reviewTag?.let { tag ->
                    Spacer(Modifier.width(10.dp))
                    EditorialPill(
                        text = tag,
                        selected = tag.startsWith("重来") || tag.contains("重来")
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { callbacks.onToggleBookmark(word.id) },
                    modifier = Modifier.graphicsLayer {
                        scaleX = bookmarkScale
                        scaleY = bookmarkScale
                    }
                ) {
                    Icon(if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        if (saved) "取消收藏" else "收藏", tint = if (saved) colors.primary else colors.onSurface)
                }
            }

            Spacer(Modifier.height(gap / 2))
            AnimatedContent(
                targetState = state.currentIndex to word.id,
                transitionSpec = {
                    (fadeIn(tween(EditorialMotion.CARD_DURATION_MS, easing = EditorialMotion.EditorialEasing)) +
                        slideInHorizontally(
                            tween(EditorialMotion.CARD_DURATION_MS, easing = EditorialMotion.EditorialEasing),
                            initialOffsetX = { (it * 0.05f).roundToInt() }
                        )) togetherWith
                        (fadeOut(tween(150)) +
                            slideOutHorizontally(tween(150), targetOffsetX = { -(it * 0.05f).roundToInt() }))
                },
                label = "studyCardTransition"
            ) { _ ->
                Column(Modifier.fillMaxWidth()) {
                    if (listening) {
                        Column(
                            Modifier.fillMaxWidth()
                                .editorialPressScale(0.97f)
                                .clickable(role = Role.Button) {
                                    callbacks.onPlayAudio(word.audioPath)
                                }.padding(vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Outlined.Headphones, null, Modifier.size(44.dp), tint = colors.primary)
                            Text("点击听发音", color = colors.primary, fontSize = 18.sp)
                        }
                    } else {
                        Headword(word.lemmaStressed, state.showStress)
                        Row(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(word.grammarLabel(), fontSize = 16.sp, color = colors.onSurfaceVariant)
                            Spacer(Modifier.padding(start = 14.dp, end = 4.dp).width(1.dp).height(21.dp).background(colors.outline))
                            TextButton(onClick = { callbacks.onPlayAudio(word.audioPath) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, null, Modifier.size(22.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("听发音", fontSize = 16.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(gap))
                    AnimatedContent(
                        targetState = revealed,
                        transitionSpec = {
                            (fadeIn(tween(EditorialMotion.CARD_DURATION_MS, easing = EditorialMotion.EditorialEasing)) +
                                slideInVertically(
                                    tween(EditorialMotion.CARD_DURATION_MS, easing = EditorialMotion.EditorialEasing),
                                    initialOffsetY = { (it * 0.06f).roundToInt() }
                                )) togetherWith fadeOut(tween(130))
                        },
                        label = "studyRevealTransition"
                    ) { isRevealedState ->
                        Column(Modifier.fillMaxWidth()) {
                            if (isRevealedState) {
                                val selected = state.selectedOptionIndex
                                if (selected != null && selected != card.correctOptionIndex) {
                                    Text("你的选择  " + card.options[selected], color = colors.error)
                                }
                                Text(when (selected) {
                                    null -> "释义"
                                    card.correctOptionIndex -> "回答正确"
                                    else -> "正确释义"
                                }, color = colors.primary, fontSize = 14.sp)
                                AnswerDetails(word, card.ratingHints, state.showStress, callbacks)
                            } else {
                                Text("选择正确释义", style = MaterialTheme.typography.titleMedium,
                                    fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(5.dp))
                                Column(Modifier.selectableGroup()) {
                                    card.options.forEachIndexed { i, option ->
                                        AnswerRow(i, null, card.correctOptionIndex, false, callbacks.onSelectStudyOption, rowHeight) {
                                            Text(option, fontSize = 19.sp, lineHeight = 25.sp)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(gap / 2))
                                TextButton(onClick = callbacks.onRevealStudyCard, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                    Text("查看释义与例句", fontSize = 16.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyOptions(state: StudyUiState, callbacks: VostokUiCallbacks) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clickable(role = Role.Button, onClickLabel = "切换学习方式及重音") { expanded = true }
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(state.mode.labelZh, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            StudyMode.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(mode.labelZh) }, onClick = {
                    callbacks.onSelectStudyMode(mode)
                    expanded = false
                }, trailingIcon = {
                    if (mode == state.mode) Icon(Icons.Outlined.Check, "已选")
                })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("显示重音") }, trailingIcon = {
                Checkbox(checked = state.showStress, onCheckedChange = null)
            }, onClick = {
                callbacks.onToggleStress()
                expanded = false
            })
        }
    }
}

// Keep the vowel in ink. Draw just the acute above the actual glyph, including on wrapped lines.
@Composable
private fun Headword(stressed: String, showStress: Boolean) {
    val plain = stressed.replace(COMBINING_ACUTE.toString(), "")
    val accents = remember(stressed, showStress) {
        buildList {
            if (showStress) {
                var offset = 0
                for (ch in stressed) {
                    if (ch == COMBINING_ACUTE) {
                        if (offset > 0) add(offset - 1)
                    } else offset++
                }
            }
        }
    }
    val accent = MaterialTheme.colorScheme.primary
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = constraints.maxWidth
        val base = TextStyle(fontFamily = FontFamily.Serif, fontSize = 60.sp, letterSpacing = 0.sp)
        val scale = remember(plain, available, density, measurer) {
            val natural = measurer.measure(plain, base, softWrap = false).size.width.coerceAtLeast(1)
            (available * .96f / natural).coerceIn(.45f, 1f)
        }
        val sizeSp = 60f * scale
        var layout by remember(plain, sizeSp) { mutableStateOf<TextLayoutResult?>(null) }
        Text(
            plain, style = base.copy(fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.36f).sp),
            textAlign = TextAlign.Center, onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = if (showStress) stressed else plain
            }.drawWithContent {
                drawContent()
                val result = layout ?: return@drawWithContent
                val em = sizeSp.sp.toPx()
                for (offset in accents) {
                    val x = result.getBoundingBox(offset).center.x
                    val baseline = result.getLineBaseline(result.getLineForOffset(offset))
                    val y = baseline - em * (if (plain[offset].isUpperCase()) .81f else .62f)
                    drawLine(accent, Offset(x - em * .025f, y), Offset(x + em * .065f, y - em * .13f),
                        strokeWidth = em * .058f)
                }
            }
        )
    }
}

@Composable
private fun AnswerDetails(
    word: Word,
    ratingHints: Map<FsrsRating, String>,
    showStress: Boolean,
    callbacks: VostokUiCallbacks
) {
    val phrase = word.phrases.firstOrNull()
    val example = word.examples.firstOrNull()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(word.meaningZh, style = MaterialTheme.typography.titleLarge)
        word.morphology?.verb?.let { verb ->
            val meta = listOfNotNull(verb.aspectPair?.let { "对应体 $it" },
                verb.government.firstOrNull()?.pattern?.let { "接格 $it" })
            if (meta.isNotEmpty()) StressedRussianText(meta.joinToString(" · "), showStress = showStress)
        }
        LexicalRelationsSection(
            relations = word.relations,
            showStress = showStress,
            onOpenWordById = callbacks.onOpenWordById,
            maxPerType = 3
        )
        HorizontalDivider()
        Text("记得怎么样？", fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FsrsRating.entries.forEach { rating ->
                val primary = rating == FsrsRating.GOOD
                val colors = MaterialTheme.colorScheme
                Surface(
                    onClick = { callbacks.onRateCard(word.id, rating) },
                    modifier = Modifier.weight(1f).editorialPressScale(0.95f),
                    color = if (primary) colors.primary else colors.surfaceVariant,
                    contentColor = if (primary) colors.onPrimary else colors.onSurface,
                    shape = RoundedCornerShape(3.dp)
                ) {
                    Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(rating.labelZh, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(ratingHints[rating] ?: rating.hintZh, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        if (phrase != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    StressedRussianText(
                        text = "搭配：${phrase.ruStressed}",
                        style = MaterialTheme.typography.bodyMedium,
                        showStress = showStress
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
                        text = buildString {
                            if (example.unit != null && example.unit != word.unit) {
                                append("跨课第${example.unit}课 · ")
                            }
                            append(exampleSourceLabelZh(example.source))
                            example.pageNum?.let { append(" · p.$it") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    StressedRussianText(
                        text = example.ruStressed,
                        style = MaterialTheme.typography.bodyMedium,
                        showStress = showStress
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
            onClick = { callbacks.onOpenWordById(word.id) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(3.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            val relSuffix = if (word.relations.isNotEmpty()) "（含${word.relations.size}个跨课关联）" else ""
            Text("查看词形与例句$relSuffix")
        }
    }
}
