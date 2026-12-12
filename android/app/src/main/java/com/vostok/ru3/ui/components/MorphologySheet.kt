package com.vostok.ru3.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.core.model.AdjMorphology
import com.vostok.ru3.core.model.AdvMorphology
import com.vostok.ru3.core.model.CaseMap
import com.vostok.ru3.core.model.DegreeForms
import com.vostok.ru3.core.model.NounMorphology
import com.vostok.ru3.core.model.ShortFormsMap
import com.vostok.ru3.core.model.VerbMorphology
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.model.WordMorphology
import com.vostok.ru3.core.model.WordRelation

private val CASE_LABELS = listOf(
    "И.п. 主格" to { c: CaseMap -> c.nom },
    "Р.п. 属格" to { c: CaseMap -> c.gen },
    "Д.п. 与格" to { c: CaseMap -> c.dat },
    "В.п. 宾格" to { c: CaseMap -> c.acc },
    "Т.п. 工具" to { c: CaseMap -> c.ins },
    "П.п. 前置" to { c: CaseMap -> c.pre }
)

private val LEXICAL_RELATION_GROUPS = listOf(
    "synonym" to "同义词",
    "near_synonym" to "近义词",
    "antonym" to "反义词",
    "lookalike" to "形近词"
)
private val LEXICAL_TYPES_SET = LEXICAL_RELATION_GROUPS.map { it.first }.toSet()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LexicalRelationsSection(
    relations: List<WordRelation>,
    showStress: Boolean,
    onOpenWordById: (String) -> Unit,
    maxPerType: Int = 6,
    modifier: Modifier = Modifier
) {
    val grouped = LEXICAL_RELATION_GROUPS.mapNotNull { (type, label) ->
        val items = relations.filter { it.relationType == type }.take(maxPerType)
        if (items.isEmpty()) null else Triple(type, label, items)
    }
    if (grouped.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EditorialSectionHeader(title = "词汇辨析 · 同反形近")
        grouped.forEach { (type, label, items) ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (type == "antonym") colors.primary else colors.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items.forEach { rel ->
                        Surface(
                            onClick = { onOpenWordById(rel.targetWordId) },
                            color = colors.surface,
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(
                                1.dp,
                                if (type == "antonym") colors.primary.copy(alpha = 0.45f) else colors.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                StressedRussianText(
                                    text = rel.targetLemmaStressed,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Serif),
                                    showStress = showStress
                                )
                                Text(
                                    text = rel.targetMeaningZh,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordDetailBottomSheet(
    word: Word,
    isBookmarked: Boolean,
    showStress: Boolean,
    canNavigateBack: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onDismiss: () -> Unit,
    onPlayAudio: (String?) -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenWordById: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 680.dp,
        containerColor = colors.background,
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (canNavigateBack) {
                TextButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.padding(top = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("返回上一词", style = MaterialTheme.typography.labelLarge)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = buildString {
                                append("УРОК ${word.unit.toString().padStart(2, '0')} · ${word.grammarLabel()}")
                                if (!word.morphologyVerified && word.morphology != null) {
                                    append(" · 词形待核")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Serif,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        StressedRussianText(
                            text = word.lemmaStressed,
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp),
                            showStress = showStress
                        )
                    }
                    IconButton(onClick = { onPlayAudio(word.audioPath) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "播放单词发音",
                            tint = colors.primary
                        )
                    }
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "收藏生词",
                            tint = if (isBookmarked) colors.primary else colors.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = colors.onSurface)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = word.meaningZh,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (!word.textbookNote.isNullOrBlank()) {
                    Text(
                        text = "教材注记：${word.textbookNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            MorphologySection(morphology = word.morphology, showStress = showStress)

            LexicalRelationsSection(
                relations = word.relations,
                showStress = showStress,
                onOpenWordById = onOpenWordById,
                maxPerType = 8
            )

            val networkRelations = word.relations.filter { it.relationType !in LEXICAL_TYPES_SET }
            if (networkRelations.isNotEmpty()) {
                EditorialSectionHeader(
                    title = "跨课关联词 · 知识网串联",
                    trailing = "${networkRelations.size} 项"
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    networkRelations.forEach { rel ->
                        val relLabel = when (rel.relationType) {
                            "aspect_pair" -> "对应体"
                            "same_root" -> "同根词"
                            "grammar_chain" -> "语法链"
                            "topic_link" -> "主题串"
                            else -> rel.relationType
                        }
                        Surface(
                            onClick = { onOpenWordById(rel.targetWordId) },
                            color = colors.surface,
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.dp, colors.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "U${rel.targetUnit}·$relLabel ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary
                                )
                                StressedRussianText(
                                    text = rel.targetLemmaStressed,
                                    style = MaterialTheme.typography.labelLarge,
                                    showStress = showStress
                                )
                            }
                        }
                    }
                }
            }

            if (word.phrases.isNotEmpty()) {
                EditorialSectionHeader(
                    title = "课本短语搭配",
                    trailing = "${word.phrases.size} 条"
                )
                Column {
                    word.phrases.forEachIndexed { idx, phrase ->
                        if (idx > 0) HorizontalDivider(color = colors.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                StressedRussianText(
                                    text = phrase.ruStressed,
                                    style = MaterialTheme.typography.bodyLarge,
                                    showStress = showStress
                                )
                                Text(
                                    text = phrase.zh,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onPlayAudio(phrase.audioPath) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "播放短语发音",
                                    tint = colors.primary
                                )
                            }
                        }
                    }
                }
            }

            if (word.examples.isNotEmpty()) {
                EditorialSectionHeader(
                    title = "课本原句",
                    trailing = "${word.examples.size} 条"
                )
                Column {
                    word.examples.forEachIndexed { idx, example ->
                        if (idx > 0) HorizontalDivider(color = colors.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        if (example.unit != null && example.unit != word.unit) {
                                            append("跨课串联 第${example.unit}课 · ")
                                        }
                                        append(exampleSourceLabelZh(example.source))
                                        if (example.pageNum != null) append(" · 第${example.pageNum}页")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary
                                )
                                StressedRussianText(
                                    text = example.ruStressed,
                                    style = MaterialTheme.typography.bodyMedium,
                                    showStress = showStress
                                )
                                if (example.zh.isNotBlank()) {
                                    Text(
                                        text = example.zh,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onPlayAudio(example.audioPath) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "播放例句发音",
                                    tint = colors.primary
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
fun MorphologySection(
    morphology: WordMorphology?,
    showStress: Boolean
) {
    if (morphology == null) return
    morphology.noun?.let { NounMorphologyCard(it, showStress) }
    morphology.adj?.let { AdjMorphologyCard(it, showStress) }
    morphology.adv?.let { AdvMorphologyCard(it, showStress) }
    morphology.verb?.let { VerbMorphologyCard(it, showStress) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NounMorphologyCard(noun: NounMorphology, showStress: Boolean) {
    val colors = MaterialTheme.colorScheme
    EditorialSectionHeader("名词变格")
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val genderZh = when (noun.gender) {
                "m" -> "阳性 (м.)"
                "f" -> "阴性 (ж.)"
                "n" -> "中性 (с.)"
                "pl" -> "只有复数 (мн.)"
                else -> noun.gender
            }
            val animacyZh = if (noun.animacy == "animate") "动物名词" else "非动物名词"
            TagBadge(genderZh)
            TagBadge(animacyZh)
            if (noun.indeclinable) TagBadge("不变格")
        }

        if (!noun.indeclinable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant, RoundedCornerShape(2.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("格", modifier = Modifier.weight(0.9f), style = MaterialTheme.typography.labelMedium)
                Text("单数", modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.labelMedium)
                Text("复数", modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.labelMedium)
            }
            CASE_LABELS.forEach { (label, getter) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.weight(0.9f),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    StressedRussianText(
                        text = noun.singular?.let(getter) ?: "—",
                        modifier = Modifier.weight(1.2f),
                        style = MaterialTheme.typography.bodyMedium,
                        showStress = showStress
                    )
                    StressedRussianText(
                        text = noun.plural?.let(getter) ?: "—",
                        modifier = Modifier.weight(1.2f),
                        style = MaterialTheme.typography.bodyMedium,
                        showStress = showStress
                    )
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
        }
    }
}

@Composable
private fun AdjMorphologyCard(adj: AdjMorphology, showStress: Boolean) {
    var selectedGender by remember { mutableIntStateOf(0) }
    var expandDegrees by remember { mutableStateOf(true) }
    val colors = MaterialTheme.colorScheme
    val tabs = listOf(
        "阳性 м." to adj.declension.m,
        "阴性 ж." to adj.declension.f,
        "中性 с." to adj.declension.n,
        "复数 мн." to adj.declension.pl
    )

    EditorialSectionHeader("形容词变格 · 短尾 · 比较级/最高级")
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionTabs(tabs.map { it.first }, selectedGender) { selectedGender = it }

        val currentMap = tabs[selectedGender].second
        CASE_LABELS.forEach { (label, getter) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    modifier = Modifier.width(92.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                StressedRussianText(
                    text = getter(currentMap) ?: "—",
                    style = MaterialTheme.typography.bodyMedium,
                    showStress = showStress
                )
            }
            HorizontalDivider(color = colors.outlineVariant)
        }

        CollapsibleSubSection(
            title = "短尾形式、比较级与最高级",
            expanded = expandDegrees,
            onToggle = { expandDegrees = !expandDegrees }
        ) {
            adj.shortForms?.let { sf ->
                ShortFormRow("短尾", sf, showStress)
                Spacer(modifier = Modifier.height(6.dp))
            }
            DegreeRow("比较级", adj.comparative, showStress)
            Spacer(modifier = Modifier.height(4.dp))
            DegreeRow("最高级", adj.superlative, showStress)
        }
    }
}

@Composable
private fun AdvMorphologyCard(adv: AdvMorphology, showStress: Boolean) {
    val colors = MaterialTheme.colorScheme
    EditorialSectionHeader("副词比较级与最高级")
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DegreeRow("比较级", adv.comparative, showStress)
        HorizontalDivider(color = colors.outlineVariant)
        DegreeRow("最高级", adv.superlative, showStress)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerbMorphologyCard(verb: VerbMorphology, showStress: Boolean) {
    var expandNonFinite by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    EditorialSectionHeader("动词体 · 接格 · 变位 · 形动/副动词")
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val aspectLabel = when (verb.aspect) {
                "impf" -> "未完成体 (несов.)"
                "pf" -> "完成体 (сов.)"
                else -> "兼体动词"
            }
            TagBadge(aspectLabel)
            verb.conjugationType?.let { TagBadge("第 $it 变位法") }
            verb.aspectPair?.let { pair ->
                Surface(
                    color = colors.primaryContainer,
                    shape = RoundedCornerShape(3.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("对应体：", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer)
                        StressedRussianText(
                            text = pair,
                            style = MaterialTheme.typography.labelLarge,
                            showStress = showStress
                        )
                    }
                }
            }
        }

        if (verb.government.isNotEmpty()) {
            Text(
                "动词接格 (Управление)",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary
            )
            verb.government.forEach { gov ->
                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StressedRussianText(
                                text = gov.pattern,
                                style = MaterialTheme.typography.bodyMedium,
                                showStress = showStress
                            )
                            TagBadge(gov.case.uppercase())
                        }
                        if (gov.noteZh.isNotBlank()) {
                            Text(
                                text = gov.noteZh,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        val tenseTitle = if (verb.aspect == "pf") "简单将来时变位" else "现在时变位"
        Text(tenseTitle, style = MaterialTheme.typography.labelLarge, color = colors.primary)
        val pf = verb.presentOrFuture
        val rows = listOf(
            Triple("я", pf.sg1, "мы" to pf.pl1),
            Triple("ты", pf.sg2, "вы" to pf.pl2),
            Triple("он/она́", pf.sg3, "они́" to pf.pl3)
        )
        rows.forEach { (sgPron, sgForm, plPair) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    sgPron,
                    modifier = Modifier.width(62.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                StressedRussianText(
                    sgForm ?: "—",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    showStress = showStress
                )
                Text(
                    plPair.first,
                    modifier = Modifier.width(42.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                StressedRussianText(
                    plPair.second ?: "—",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    showStress = showStress
                )
            }
            HorizontalDivider(color = colors.outlineVariant)
        }

        ShortFormRow("过去式", verb.past, showStress)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "命令式：",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
            StressedRussianText(
                text = listOfNotNull(verb.imperative.sg, verb.imperative.pl).joinToString(" / ").ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                showStress = showStress
            )
        }

        CollapsibleSubSection(
            title = "形动词与副动词 (Причастия и деепричастия)",
            expanded = expandNonFinite,
            onToggle = { expandNonFinite = !expandNonFinite }
        ) {
            val p = verb.participles
            KeyValueRussianRow("主动现在形动词", p.activePresent, showStress)
            KeyValueRussianRow("主动过去形动词", p.activePast, showStress)
            KeyValueRussianRow("被动现在形动词", p.passivePresent, showStress)
            KeyValueRussianRow("被动过去形动词", p.passivePast, showStress)
            p.passivePastShort?.let { ShortFormRow("被动过去短尾", it, showStress) }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = colors.outlineVariant)
            KeyValueRussianRow("未完成体副动词", verb.gerunds.impf, showStress)
            KeyValueRussianRow("完成体副动词", verb.gerunds.pf, showStress)
        }
    }
}

@Composable
private fun CollapsibleSubSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            val arrowRot by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = EditorialMotion.SnappySpring,
                label = "collapseArrow"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary
                )
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRot }
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(EditorialMotion.GentleIntSizeSpring) + fadeIn(tween(180)),
                exit = shrinkVertically(EditorialMotion.GentleIntSizeSpring) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun ShortFormRow(label: String, forms: ShortFormsMap, showStress: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$label：",
            modifier = Modifier.width(86.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val combined = listOfNotNull(forms.m, forms.f, forms.n, forms.pl).joinToString(" · ")
        StressedRussianText(combined.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, showStress = showStress)
    }
}

@Composable
private fun DegreeRow(label: String, degree: DegreeForms, showStress: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$label：",
            modifier = Modifier.width(68.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val text = listOfNotNull(
            degree.simple?.let { "简单 $it" },
            degree.compound?.let { "复合 $it" }
        ).joinToString(" ｜ ")
        StressedRussianText(text.ifBlank { "无" }, style = MaterialTheme.typography.bodyMedium, showStress = showStress)
    }
}

@Composable
private fun KeyValueRussianRow(label: String, value: String?, showStress: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.width(126.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        StressedRussianText(value ?: "—", style = MaterialTheme.typography.bodyMedium, showStress = showStress)
    }
}

@Composable
private fun TagBadge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(3.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
