package com.example.engine

import com.example.data.model.MarkdownBlock

object MarkdownEngine {

    fun parse(markdown: String): List<MarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // Blank line
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                i++ // consume closing fence
                blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
                continue
            }

            // Horizontal rule
            if (Regex("^([-*_])\\s*\\1\\s*\\1[-*_\\s]*$").matches(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // Heading
            val headingMatch = Regex("^(#{1,4})\\s+(.*)$").matchEntire(trimmed)
            if (headingMatch != null) {
                blocks.add(
                    MarkdownBlock.Heading(
                        level = headingMatch.groupValues[1].length,
                        text = headingMatch.groupValues[2].trim()
                    )
                )
                i++
                continue
            }

            // Checklist item
            val checkMatch = Regex("^[-*+]\\s+\\[([ xX])]\\s+(.*)$").matchEntire(trimmed)
            if (checkMatch != null) {
                blocks.add(
                    MarkdownBlock.ChecklistItem(
                        checked = checkMatch.groupValues[1].equals("x", ignoreCase = true),
                        text = checkMatch.groupValues[2],
                        lineIndex = i
                    )
                )
                i++
                continue
            }

            // Bullet list item
            val bulletMatch = Regex("^[-*+]\\s+(.*)$").matchEntire(trimmed)
            if (bulletMatch != null) {
                blocks.add(MarkdownBlock.BulletItem(bulletMatch.groupValues[1], i))
                i++
                continue
            }

            // Numbered list item
            val numMatch = Regex("^(\\d+)[.)]\\s+(.*)$").matchEntire(trimmed)
            if (numMatch != null) {
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        number = numMatch.groupValues[1].toIntOrNull() ?: 1,
                        text = numMatch.groupValues[2]
                    )
                )
                i++
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                blocks.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n")))
                continue
            }

            // Table (header + separator)
            if (trimmed.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
                val headers = splitTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().contains('|')) {
                    rows.add(splitTableRow(lines[i].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.Table(headers, rows))
                continue
            }

            // Paragraph
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val cur = lines[i].trim()
                if (cur.isEmpty() ||
                    Regex("^#{1,6}\\s+").containsMatchIn(cur) ||
                    cur.startsWith("```") ||
                    cur.startsWith(">") ||
                    Regex("^[-*+]\\s+").containsMatchIn(cur) ||
                    Regex("^\\d+[.)]\\s+").containsMatchIn(cur) ||
                    Regex("^([-*_])\\s*\\1\\s*\\1[-*_\\s]*$").matches(cur)
                ) break
                if (cur.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1])) break
                paraLines.add(cur)
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString(" ")))
            }
        }
        return blocks
    }

    private fun isTableSeparator(line: String): Boolean {
        val trimmed = line.trim().trim('|')
        if (trimmed.isEmpty()) return false
        return trimmed.split('|').all { cell ->
            Regex("^:?-{2,}:?$").matches(cell.trim())
        }
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim().trim('|').split('|').map { it.trim() }

    fun toggleChecklistLine(markdown: String, lineIndex: Int): String {
        val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n").toMutableList()
        if (lineIndex !in lines.indices) return markdown
        val line = lines[lineIndex]
        val updated = when {
            Regex("^(\\s*[-*+]\\s+)\\[ \\](.*)$").matches(line) ->
                line.replaceFirst("[ ]", "[x]")
            Regex("^(\\s*[-*+]\\s+)\\[[xX]\\](.*)$").matches(line) ->
                line.replaceFirst(Regex("\\[[xX]\\]"), "[ ]")
            else -> line
        }
        lines[lineIndex] = updated
        return lines.joinToString("\n")
    }

    fun toPlainText(markdown: String): String =
        markdown
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("(?m)^```.*$"), "")
            .replace(Regex("(?m)^#{1,6}\\s+"), "")
            .replace(Regex("(?m)^>\\s?"), "")
            .replace(Regex("!\\[([^\\]]*)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("__(.+?)__"), "$1")
            .replace(Regex("\\*(.+?)\\*"), "$1")
            .replace(Regex("_(.+?)_"), "$1")
            .replace(Regex("~~(.+?)~~"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
}
