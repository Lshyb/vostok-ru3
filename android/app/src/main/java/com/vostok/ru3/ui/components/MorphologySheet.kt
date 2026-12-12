package com.vostok.ru3.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vostok.ru3.core.model.AdjMorphology
import com.vostok.ru3.core.model.AdvMorphology
import com.vostok.ru3.core.model.CaseMap
import com.vostok.ru3.core.model.DegreeForms
import com.vostok.ru3.core.model.NounMorphology
import com.vostok.ru3.core.model.ShortFormsMap
import com.vostok.ru3.core.model.VerbMorphology
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.core.model.WordMorphology

private val CASE_LABELS = listOf(
    "И.п. 主格" to { c: CaseMap -> c.nom },
    "Р.п. 属格" to { c: CaseMap -> c.gen },
    "Д.п. 与格" to { c: CaseMap -> c.dat },
    "В.п. 宾格" to { c: CaseMap -> c.acc },
    "Т.п. 工具" to { c: CaseMap -> c.ins },
    "П.п. 前置" to { c: CaseMap -> c.pre }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordDetailBottomSheet(
    word: Word,
    isBookmarked: Boolean,
    showStress: Boolean,
    onDismiss: () -> Unit,
    onPlayAudio: (String?) -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenWordById: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    StressedRussianText(
                        text = word.lemmaStressed,
                        style = MaterialTheme.typography.headlineMedium,
                        showStress = showStress
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = {},
                            label = { Text("第 ${word.unit} 课 · ${posLabelZh(word.pos)}") }
                        )
                        if (!word.morphologyVerified && word.morphology != null) {
                            AssistChip(
                                onClick = {},
                                label = { Text("词形待核对") }
                            )
                        }
                    }
                }
                IconButton(onClick = { onPlayAudio(word.audioPath) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "播放单词发音",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "收藏生词",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = word.meaningZh,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!word.textbookNote.isNullOrBlank()) {
                        Text(
                            text = "教材注记：${word.textbookNote}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            MorphologySection(morphology = word.morphology, showStress = showStress)

            if (word.relations.isNotEmpty()) {
                SectionHeader("跨课关联词 · 知识网串联 (${word.relations.size})")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    word.relations.forEach { rel ->
                        val relLabel = when (rel.relationType) {
                            "aspect_pair" -> "对应体"
                            "same_root" -> "同根词"
                            "grammar_chain" -> "语法链"
                            "topic_link" -> "主题串"
                            else -> rel.relationType
                        }
                        AssistChip(
                            onClick = { onOpenWordById(rel.targetWordId) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "U${rel.targetUnit}·$relLabel ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    StressedRussianText(
                                        text = rel.targetLemmaStressed,
                                        style = MaterialTheme.typography.labelLarge,
                                        showStress = showStress
                                    )
                                }
                            }
                        )
                    }
                }
            }

            if (word.phrases.isNotEmpty()) {
                SectionHeader("课本短语搭配 (${word.phrases.size})")
                word.phrases.forEach { phrase ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onPlayAudio(phrase.audioPath) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "播放短语发音",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (word.examples.isNotEmpty()) {
                SectionHeader("课本原句 (${word.examples.size})")
                word.examples.forEach { example ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                    color = if (example.unit != null && example.unit != word.unit) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onPlayAudio(example.audioPath) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "播放例句发音",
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
    SectionHeader("名词变格")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun AdjMorphologyCard(adj: AdjMorphology, showStress: Boolean) {
    var selectedGender by remember { mutableIntStateOf(0) }
    var expandDegrees by remember { mutableStateOf(true) }
    val tabs = listOf("阳性 м." to adj.declension.m, "阴性 ж." to adj.declension.f, "中性 с." to adj.declension.n, "复数 мн." to adj.declension.pl)

    SectionHeader("形容词变格 · 短尾 · 比较级/最高级")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { idx, (title, _) ->
                    FilterChip(
                        selected = selectedGender == idx,
                        onClick = { selectedGender = idx },
                        label = { Text(title, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StressedRussianText(
                        text = getter(currentMap) ?: "—",
                        style = MaterialTheme.typography.bodyMedium,
                        showStress = showStress
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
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
}

@Composable
private fun AdvMorphologyCard(adv: AdvMorphology, showStress: Boolean) {
    SectionHeader("副词比较级与最高级")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DegreeRow("比较级", adv.comparative, showStress)
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            DegreeRow("最高级", adv.superlative, showStress)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerbMorphologyCard(verb: VerbMorphology, showStress: Boolean) {
    var expandNonFinite by remember { mutableStateOf(false) }

    SectionHeader("动词体 · 接格 · 变位 · 形动/副动词")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("对应体：", style = MaterialTheme.typography.labelMedium)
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
                Text("动词接格 (Управление)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                verb.government.forEach { gov ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp)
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            val tenseTitle = if (verb.aspect == "pf") "简单将来时变位" else "现在时变位"
            Text(tenseTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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
                    Text(sgPron, modifier = Modifier.width(62.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StressedRussianText(sgForm ?: "—", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, showStress = showStress)
                    Text(plPair.first, modifier = Modifier.width(42.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StressedRussianText(plPair.second ?: "—", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, showStress = showStress)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }

            ShortFormRow("过去式", verb.past, showStress)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("命令式：", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                KeyValueRussianRow("未完成体副动词", verb.gerunds.impf, showStress)
                KeyValueRussianRow("完成体副动词", verb.gerunds.pf, showStress)
            }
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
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
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null
            )
        }
        AnimatedVisibility(visible = expanded) {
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

@Composable
private fun ShortFormRow(label: String, forms: ShortFormsMap, showStress: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label：", modifier = Modifier.width(86.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val combined = listOfNotNull(forms.m, forms.f, forms.n, forms.pl).joinToString(" · ")
        StressedRussianText(combined.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, showStress = showStress)
    }
}

@Composable
private fun DegreeRow(label: String, degree: DegreeForms, showStress: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$label：", modifier = Modifier.width(68.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Text(label, modifier = Modifier.width(126.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        StressedRussianText(value ?: "—", style = MaterialTheme.typography.bodyMedium, showStress = showStress)
    }
}

@Composable
private fun TagBadge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}
