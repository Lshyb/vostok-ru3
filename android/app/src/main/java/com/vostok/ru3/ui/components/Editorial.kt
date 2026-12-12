package com.vostok.ru3.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vostok.ru3.core.model.Word
import com.vostok.ru3.ui.theme.VostokColors

private val tabs = listOf(
    "今日学习" to Icons.AutoMirrored.Outlined.MenuBook,
    "单元词库" to Icons.AutoMirrored.Outlined.LibraryBooks,
    "考题语法" to Icons.Outlined.EditNote,
    "学习进度" to Icons.Outlined.BarChart
)

@Composable
fun EditorialNavigation(selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.background(colors.surface).navigationBarsPadding()) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            tabs.forEachIndexed { index, (label, icon) ->
                val active = selected == index
                val tint by animateColorAsState(
                    targetValue = if (active) colors.primary else colors.onSurfaceVariant,
                    animationSpec = EditorialMotion.ColorSpec,
                    label = "navTint"
                )
                val barScale by animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = EditorialMotion.SnappySpring,
                    label = "navIndicator"
                )
                Column(
                    Modifier.weight(1f).selectable(active, role = Role.Tab) { select(index) }
                        .heightIn(min = 66.dp).padding(bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(
                        Modifier.width(48.dp).height(2.dp)
                            .graphicsLayer {
                                scaleX = barScale
                                alpha = barScale
                            }
                            .background(colors.primary)
                    )
                    Spacer(Modifier.height(8.dp))
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp))
                    Text(
                        label, fontSize = 12.sp, lineHeight = 20.sp, color = tint,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/**
 * Vertical Editorial navigation rail used automatically on tablet screens (e.g. Xiaomi Pad 7S Pro >= 600dp).
 */
@Composable
fun EditorialNavigationRail(selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxHeight()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .width(92.dp)
                .fillMaxHeight()
                .padding(vertical = 18.dp)
                .selectableGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Archival star emblem at top of rail
            Canvas(Modifier.size(20.dp)) {
                val r = size.width / 2f
                drawPath(Path().apply {
                    moveTo(r, 0f)
                    lineTo(1.18f * r, .82f * r)
                    lineTo(2 * r, r)
                    lineTo(1.18f * r, 1.18f * r)
                    lineTo(r, 2 * r)
                    lineTo(.82f * r, 1.18f * r)
                    lineTo(0f, r)
                    lineTo(.82f * r, .82f * r)
                    close()
                }, colors.primary)
            }
            Spacer(Modifier.height(10.dp))

            tabs.forEachIndexed { index, (label, icon) ->
                val active = selected == index
                val tint by animateColorAsState(
                    targetValue = if (active) colors.primary else colors.onSurfaceVariant,
                    animationSpec = EditorialMotion.ColorSpec,
                    label = "railTint"
                )
                val barScale by animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = EditorialMotion.SnappySpring,
                    label = "railBar"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .selectable(active, role = Role.Tab) { select(index) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(
                        Modifier
                            .width(2.5.dp)
                            .height(34.dp)
                            .graphicsLayer {
                                scaleY = barScale
                                alpha = barScale
                            }
                            .background(colors.primary)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                        Text(
                            label,
                            fontSize = 12.sp,
                            color = tint,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
        VerticalDivider(color = colors.outlineVariant)
    }
}

@Composable
fun PageHeading(title: String, trailing: @Composable () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, fontFamily = FontFamily.Serif, fontSize = if (title == "Восток") 33.sp else 25.sp,
            color = colors.onSurface, letterSpacing = 0.sp
        )
        Spacer(Modifier.width(9.dp))
        Canvas(Modifier.size(18.dp)) {
            val r = size.width / 2
            drawPath(Path().apply {
                moveTo(r, 0f)
                lineTo(1.18f * r, .82f * r)
                lineTo(2 * r, r)
                lineTo(1.18f * r, 1.18f * r)
                lineTo(r, 2 * r)
                lineTo(.82f * r, 1.18f * r)
                lineTo(0f, r)
                lineTo(.82f * r, .82f * r)
                close()
            }, colors.primary)
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
    HorizontalDivider(color = colors.onSurface)
}

@Composable
fun UnitPicker(unit: Int, loaded: List<Int>, select: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun name(number: Int) = if (number == 0) "全书串联" else "第 $number 课"
    Box {
        Row(
            Modifier.clickable(role = Role.Button, onClickLabel = "切换课程") { expanded = true }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(name(unit), fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Icon(Icons.Outlined.ExpandMore, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf(0) + loaded).distinct().forEach { number ->
                DropdownMenuItem(text = { Text(name(number)) }, onClick = {
                    expanded = false
                    if (number != unit) select(number)
                }, trailingIcon = {
                    if (number == unit) Icon(Icons.Outlined.Check, "已选", tint = MaterialTheme.colorScheme.primary)
                })
            }
        }
    }
}

fun Word.grammarLabel(): String {
    val extra = when (pos) {
        "noun" -> when (morphology?.noun?.gender) {
            "m" -> "阳性"
            "f" -> "阴性"
            "n" -> "中性"
            "pl" -> "复数"
            else -> null
        }
        "verb" -> when (morphology?.verb?.aspect) {
            "pf" -> "完成体"
            "impf" -> "未完成体"
            "biaspectual" -> "双体"
            else -> null
        }
        else -> null
    }
    return listOfNotNull(posLabelZh(pos), extra).joinToString(" · ")
}

@Composable
fun AnswerRow(
    index: Int, chosen: Int?, correctIndex: Int, revealed: Boolean,
    onSelect: (Int) -> Unit, minHeight: Dp = 52.dp, content: @Composable () -> Unit
) {
    val correct = revealed && index == correctIndex
    val wrong = revealed && chosen == index && !correct
    val colors = MaterialTheme.colorScheme
    val tint by animateColorAsState(
        targetValue = if (correct) VostokColors.SuccessSage else colors.primary,
        animationSpec = EditorialMotion.ColorSpec,
        label = "rowTint"
    )
    val fill by animateColorAsState(
        targetValue = when {
            correct -> VostokColors.SuccessContainer
            wrong -> VostokColors.ErrorContainer
            else -> colors.surface
        },
        animationSpec = EditorialMotion.ColorSpec,
        label = "rowFill"
    )
    Row(
        Modifier.fillMaxWidth()
            .editorialPressScale(if (revealed) 1f else 0.985f)
            .background(fill)
            .selectable(chosen == index, enabled = !revealed, role = Role.RadioButton) { onSelect(index) }
            .semantics {
                if (correct) stateDescription = "正确答案"
                if (wrong) stateDescription = "回答错误"
            }
            .heightIn(min = minHeight).padding(horizontal = 7.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            ('A' + index).toString(), fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
            fontSize = 21.sp, color = tint, modifier = Modifier.width(36.dp)
        )
        Box(Modifier.weight(1f)) { content() }
        Spacer(Modifier.width(8.dp))
        Icon(
            when {
                correct -> Icons.Outlined.CheckCircle
                wrong -> Icons.Outlined.Cancel
                else -> Icons.Outlined.RadioButtonUnchecked
            },
            null, tint = if (correct || wrong) tint else colors.outline, modifier = Modifier.size(20.dp)
        )
    }
    HorizontalDivider()
}

@Composable
fun SectionTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dense = labels.size >= 5
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = if (dense) 8.dp else 12.dp)
            .selectableGroup()
            .height(IntrinsicSize.Min)
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            val labelColor by animateColorAsState(
                targetValue = if (active) colors.primary else colors.onSurfaceVariant,
                animationSpec = EditorialMotion.ColorSpec,
                label = "tabColor"
            )
            val indicatorScale by animateFloatAsState(
                targetValue = if (active) 1f else 0f,
                animationSpec = EditorialMotion.SnappySpring,
                label = "tabBar"
            )
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                    .selectable(active, role = Role.Tab) { if (!active) onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = labelColor,
                    fontSize = if (dense) 12.sp else 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp)
                )
                Spacer(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth(.76f)
                        .height(2.dp)
                        .graphicsLayer {
                            scaleX = indicatorScale
                            alpha = indicatorScale
                        }
                        .background(colors.primary)
                )
            }
        }
    }
}

@Composable
fun EditorialPill(
    text: String,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surface,
        animationSpec = EditorialMotion.ColorSpec,
        label = "pillFill"
    )
    val border by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant,
        animationSpec = EditorialMotion.ColorSpec,
        label = "pillBorder"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = EditorialMotion.ColorSpec,
        label = "pillFg"
    )
    val interactiveModifier = if (onClick != null) modifier.editorialPressScale(0.96f) else modifier
    Surface(
        modifier = interactiveModifier,
        color = fill,
        contentColor = fg,
        shape = RoundedCornerShape(3.dp),
        border = BorderStroke(1.dp, border)
    ) {
        val labelModifier = if (onClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
        Text(
            text = text,
            modifier = labelModifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
fun EditorialSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                fontWeight = FontWeight.SemiBold
            )
            if (!trailing.isNullOrBlank()) {
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Serif,
                    color = colors.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
fun EditorialProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = EditorialMotion.SnappySpring,
        label = "editorialProgress"
    )
    LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = modifier.fillMaxWidth().height(4.dp),
        color = colors.primary,
        trackColor = colors.outlineVariant,
        strokeCap = StrokeCap.Butt,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}
