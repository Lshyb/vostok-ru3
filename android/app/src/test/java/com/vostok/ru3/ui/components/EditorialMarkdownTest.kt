package com.vostok.ru3.ui.components

import androidx.compose.ui.graphics.Color
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorialMarkdownTest {

    @Test
    fun parsesHeadingsTablesQuotesListsAndInlineMarkup() {
        val sample = """
            ### 一、语法结构
            **不定式**常与 `мочь` 连用，如 *Чита́ть поле́зно*。

            ---

            | 类别 | 例句 |
            | :--- | :--- |
            | 第一类 | `идти́`<br>走向某处 |

            > 1. **核心考点**：注意 `не́кого` 重音。
            - 条目一：`до́ма`
              - 子条目二
        """.trimIndent()

        val blocks = parseEditorialMarkdown(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals("一、语法结构", (blocks[0] as MarkdownBlock.Heading).text)
        assertTrue(blocks.any { it is MarkdownBlock.Divider })
        val table = blocks.filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("类别", "例句"), table.headers)
        assertEquals("`идти́`\n走向某处", table.rows[0][1])
        assertTrue(blocks.any { it is MarkdownBlock.Quote })
        val listItems = blocks.filterIsInstance<MarkdownBlock.ListItem>()
        assertEquals(2, listItems.size)
        assertEquals(0, listItems[0].indent)
        assertEquals(1, listItems[1].indent)

        val rendered = buildEditorialAnnotatedString(
            rawText = "**加粗** 与 `вне́шность` 和 *приме́р*<br>下一行",
            showStress = true,
            accentColor = Color.Red,
            boldColor = Color.Black
        ).text
        assertEquals("加粗 与 вне́шность 和 приме́р\n下一行", rendered)
    }

    @Test
    fun rendersAllGrammarGuidesWithoutRawMarkdownSymbols() {
        val rawDir = File("../../data/raw")
        if (!rawDir.isDirectory) return
        val files = rawDir.listFiles { _, name ->
            name.startsWith("grammar_unit_") && name.endsWith(".json")
        }?.sortedBy { it.name }.orEmpty()
        assertEquals(12, files.size)

        val json = Json { ignoreUnknownKeys = true }
        val checkedTexts = mutableListOf<String>()

        fun collectRendered(block: MarkdownBlock) {
            when (block) {
                is MarkdownBlock.Heading -> checkedTexts += renderPlain(block.text)
                is MarkdownBlock.Paragraph -> checkedTexts += renderPlain(block.text)
                is MarkdownBlock.ListItem -> checkedTexts += renderPlain(block.text)
                is MarkdownBlock.Quote -> parseEditorialMarkdown(block.content).forEach(::collectRendered)
                is MarkdownBlock.Table -> {
                    block.headers.forEach { checkedTexts += renderPlain(it) }
                    block.rows.flatten().forEach { checkedTexts += renderPlain(it) }
                }
                MarkdownBlock.Divider -> Unit
            }
        }

        for (file in files) {
            val root = json.parseToJsonElement(file.readText()).jsonObject
            val topics = root["topics"]!!.jsonArray
            for (topicEl in topics) {
                val topic = topicEl.jsonObject
                val summary = topic["summary_md"]!!.jsonPrimitive.content
                parseEditorialMarkdown(summary).forEach(::collectRendered)
                topic["key_rules"]?.jsonArray?.forEach {
                    checkedTexts += renderPlain(it.jsonPrimitive.content)
                }
                topic["examples"]?.jsonArray?.forEach { exEl ->
                    val ex = exEl.jsonObject
                    checkedTexts += renderPlain(ex["zh"]!!.jsonPrimitive.content)
                    ex["note"]?.jsonPrimitive?.content?.let { checkedTexts += renderPlain(it) }
                }
            }
        }

        assertTrue(checkedTexts.isNotEmpty())
        for (rendered in checkedTexts) {
            assertFalse("Raw heading found in: $rendered", Regex("(?m)^#{1,6}\\s").containsMatchIn(rendered))
            assertFalse("Raw bold marker found in: $rendered", "**" in rendered)
            assertFalse("Raw backtick found in: $rendered", '`' in rendered)
            assertFalse("Raw <br> found in: $rendered", "<br" in rendered.lowercase())
            assertFalse("Raw asterisk found in: $rendered", '*' in rendered)
        }
    }

    private fun renderPlain(raw: String): String =
        buildEditorialAnnotatedString(
            rawText = raw,
            showStress = true,
            accentColor = Color.Red,
            boldColor = Color.Black
        ).text
}
