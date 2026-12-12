package com.vostok.ru3.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle

const val COMBINING_ACUTE = '\u0301'

fun buildStressedRussianAnnotatedString(
    text: String,
    showStress: Boolean,
    accentColor: Color
): AnnotatedString {
    if (!showStress) {
        return AnnotatedString(text.replace(COMBINING_ACUTE.toString(), ""))
    }
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val hasAcute = i + 1 < text.length && text[i + 1] == COMBINING_ACUTE
            if (hasAcute) {
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append(ch)
                    append(COMBINING_ACUTE)
                }
                i += 2
            } else if (ch == 'ё' || ch == 'Ё') {
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append(ch)
                }
                i += 1
            } else if (ch != COMBINING_ACUTE) {
                append(ch)
                i += 1
            } else {
                i += 1
            }
        }
    }
}

@Composable
fun StressedRussianText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    showStress: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    Text(
        text = buildStressedRussianAnnotatedString(text, showStress, accentColor),
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow
    )
}

fun posLabelZh(pos: String): String = when (pos) {
    "noun" -> "名词"
    "verb" -> "动词"
    "adj" -> "形容词"
    "adv" -> "副词"
    "prep" -> "介词"
    "conj" -> "连词"
    "pron" -> "代词"
    "num" -> "数词"
    "phrase" -> "短语"
    else -> "其他"
}

fun exampleSourceLabelZh(source: String): String = when (source) {
    "dialogue" -> "课本对话"
    "text" -> "主课文"
    "exercise" -> "课后练习"
    "wordlist" -> "生词表"
    "grammar" -> "语法例句"
    else -> source
}
