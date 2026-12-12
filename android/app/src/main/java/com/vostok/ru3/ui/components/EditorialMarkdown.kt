package com.vostok.ru3.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class Quote(val content: String) : MarkdownBlock
    data class ListItem(val marker: String, val text: String, val indent: Int) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

private val HEADING_REGEX = Regex("^\\s*(#{1,6})\\s+(.+?)\\s*$")
private val HR_REGEX = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val ORDERED_REGEX = Regex("^(\\s*)(\\d+)\\.\\s+(.+)$")
private val BULLET_REGEX = Regex("^(\\s*)[-*•]\\s+(.+)$")
private val BR_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)

private fun isTableSeparator(line: String): Boolean {
    val trimmed = line.trim().trim('|').trim()
    if (trimmed.isEmpty()) return false
    val parts = line.trim().trim('|').split('|')
    return parts.all { cell ->
        val c = cell.trim()
        c.isNotEmpty() && c.all { it == '-' || it == ':' || it == ' ' } && '-' in c
    }
}

private fun splitTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith('|')) trimmed = trimmed.substring(1)
    if (trimmed.endsWith('|')) trimmed = trimmed.dropLast(1)
    return trimmed.split('|').map { it.trim().replace(BR_REGEX, "\n") }
}

fun parseEditorialMarkdown(markdown: String): List<MarkdownBlock> {
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0

    while (i < lines.size) {
        val raw = lines[i]
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            i++
            continue
        }

        val headingMatch = HEADING_REGEX.matchEntire(raw)
        if (headingMatch != null) {
            blocks += MarkdownBlock.Heading(
                level = headingMatch.groupValues[1].length,
                text = headingMatch.groupValues[2]
            )
            i++
            continue
        }

        if (HR_REGEX.matches(trimmed)) {
            blocks += MarkdownBlock.Divider
            i++
            continue
        }

        if (trimmed.startsWith('>')) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith('>')) {
                quoteLines += lines[i].trim().removePrefix(">").removePrefix(" ")
                i++
            }
            blocks += MarkdownBlock.Quote(quoteLines.joinToString("\n"))
            continue
        }

        if (trimmed.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            val headers = splitTableRow(raw)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().contains('|') && !HR_REGEX.matches(lines[i].trim())) {
                val row = splitTableRow(lines[i])
                val padded = List(headers.size) { col -> row.getOrElse(col) { "" } }
                rows += padded
                i++
            }
            blocks += MarkdownBlock.Table(headers, rows)
            continue
        }

        val orderedMatch = ORDERED_REGEX.matchEntire(raw)
        if (orderedMatch != null) {
            val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(2)
            blocks += MarkdownBlock.ListItem(
                marker = "${orderedMatch.groupValues[2]}.",
                text = orderedMatch.groupValues[3].trim(),
                indent = indent
            )
            i++
            continue
        }

        val bulletMatch = BULLET_REGEX.matchEntire(raw)
        if (bulletMatch != null) {
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(2)
            blocks += MarkdownBlock.ListItem(
                marker = if (indent > 0) "◦" else "•",
                text = bulletMatch.groupValues[2].trim(),
                indent = indent
            )
            i++
            continue
        }

        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val next = lines[i]
            val nt = next.trim()
            if (nt.isEmpty() ||
                HEADING_REGEX.matches(next) ||
                HR_REGEX.matches(nt) ||
                nt.startsWith('>') ||
                ORDERED_REGEX.matches(next) ||
                BULLET_REGEX.matches(next) ||
                (nt.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1]))
            ) {
                break
            }
            paraLines += nt
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(paraLines.joinToString("\n"))
        } else {
            i++
        }
    }
    return blocks
}

fun buildEditorialAnnotatedString(
    rawText: String,
    showStress: Boolean,
    accentColor: Color,
    boldColor: Color
): AnnotatedString {
    val text = rawText.replace(BR_REGEX, "\n")
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end != -1) {
                        val inner = text.substring(i + 2, end)
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = boldColor)) {
                            appendInlineInner(inner, showStress, accentColor)
                        }
                        i = end + 2
                        continue
                    }
                    i += 2
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end != -1) {
                        val inner = text.substring(i + 1, end)
                        withStyle(SpanStyle(fontFamily = FontFamily.Serif)) {
                            append(buildStressedRussianAnnotatedString(inner, showStress, accentColor))
                        }
                        i = end + 1
                        continue
                    }
                    i += 1
                }
                text[i] == '*' -> {
                    val end = text.indexOf('*', i + 1)
                    if (end != -1 && end > i + 1 && !text.substring(i + 1, end).contains('\n')) {
                        val inner = text.substring(i + 1, end)
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontFamily = FontFamily.Serif)) {
                            append(buildStressedRussianAnnotatedString(inner, showStress, accentColor))
                        }
                        i = end + 1
                        continue
                    }
                    i += 1
                }
                else -> {
                    val nextSpecial = findNextSpecial(text, i)
                    val chunk = text.substring(i, nextSpecial)
                    append(buildStressedRussianAnnotatedString(chunk, showStress, accentColor))
                    i = nextSpecial
                }
            }
        }
    }
}

private fun AnnotatedString.Builder.appendInlineInner(
    inner: String,
    showStress: Boolean,
    accentColor: Color
) {
    var j = 0
    while (j < inner.length) {
        if (inner[j] == '`') {
            val end = inner.indexOf('`', j + 1)
            if (end != -1) {
                withStyle(SpanStyle(fontFamily = FontFamily.Serif)) {
                    append(buildStressedRussianAnnotatedString(inner.substring(j + 1, end), showStress, accentColor))
                }
                j = end + 1
                continue
            }
            j++
        } else {
            val next = inner.indexOf('`', j).let { if (it == -1) inner.length else it }
            append(buildStressedRussianAnnotatedString(inner.substring(j, next), showStress, accentColor))
            j = next
        }
    }
}

private fun findNextSpecial(text: String, start: Int): Int {
    var k = start
    while (k < text.length) {
        val ch = text[k]
        if (ch == '`' || ch == '*') return k
        k++
    }
    return text.length
}

@Composable
fun EditorialInlineText(
    text: String,
    showStress: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        text = buildEditorialAnnotatedString(
            rawText = text,
            showStress = showStress,
            accentColor = accentColor,
            boldColor = color
        ),
        modifier = modifier,
        style = style,
        color = color
    )
}

@Composable
fun EditorialMarkdownContent(
    markdown: String,
    showStress: Boolean,
    modifier: Modifier = Modifier
) {
    val blocks = parseEditorialMarkdown(markdown)
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    Spacer(Modifier.height(2.dp))
                    val headingStyle = if (block.level <= 3) {
                        MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp
                        )
                    } else {
                        MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    EditorialInlineText(
                        text = block.text,
                        showStress = showStress,
                        style = headingStyle,
                        color = if (block.level <= 3) colors.primary else colors.onSurface
                    )
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = colors.outlineVariant,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    EditorialInlineText(
                        text = block.text,
                        showStress = showStress,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        color = colors.onSurface
                    )
                }

                is MarkdownBlock.ListItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 14).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Serif,
                            color = colors.primary,
                            modifier = Modifier.width(if (block.marker.length > 1) 24.dp else 16.dp)
                        )
                        EditorialInlineText(
                            text = block.text,
                            showStress = showStress,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawRect(
                                    color = colors.primary,
                                    topLeft = Offset.Zero,
                                    size = Size(3.dp.toPx(), size.height)
                                )
                            }
                    ) {
                        EditorialMarkdownContent(
                            markdown = block.content,
                            showStress = showStress,
                            modifier = Modifier.padding(start = 13.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceVariant, RoundedCornerShape(2.dp))
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            block.headers.forEach { header ->
                                EditorialInlineText(
                                    text = header,
                                    showStress = showStress,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        block.rows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { cell ->
                                    EditorialInlineText(
                                        text = cell,
                                        showStress = showStress,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                        color = colors.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}
