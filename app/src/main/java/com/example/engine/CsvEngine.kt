package com.example.engine

import com.example.data.model.CsvDocument
import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import java.io.File

object CsvEngine {

    fun detectDelimiter(sample: String): Char {
        val firstLines = sample.lines().take(5).filter { it.isNotBlank() }
        if (firstLines.isEmpty()) return ','
        val candidates = listOf(';', ',', '\t')
        var best = ','
        var bestScore = -1
        for (c in candidates) {
            var count = 0
            var inQuotes = false
            for (ch in firstLines.joinToString("\n")) {
                if (ch == '"') inQuotes = !inQuotes
                else if (ch == c && !inQuotes) count++
            }
            if (count > bestScore) {
                bestScore = count
                best = c
            }
        }
        return best
    }

    fun parse(content: String, forcedDelimiter: Char? = null): CsvDocument {
        val clean = content.removePrefix("\uFEFF")
        if (clean.isEmpty()) {
            return CsvDocument(delimiter = ',', hasHeader = true, rows = listOf(listOf("", "", "")))
        }
        val delimiter = forcedDelimiter ?: detectDelimiter(clean)
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < clean.length) {
            val ch = clean[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < clean.length && clean[i + 1] == '"') {
                            currentField.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                ch == '\r' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                    if (i + 1 < clean.length && clean[i + 1] == '\n') i++
                }
                ch == '\n' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> currentField.append(ch)
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow.toList())
        }

        val maxCols = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        val normalized = rows.map { row ->
            if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
        }.ifEmpty { listOf(listOf("", "", "")) }

        return CsvDocument(delimiter = delimiter, hasHeader = true, rows = normalized)
    }

    fun read(file: File): CsvDocument {
        val text = TxtEngine.readWithEncoding(file).first
        val forced = if (file.extension.equals("tsv", true)) '\t' else null
        return parse(text, forced)
    }

    fun serialize(doc: CsvDocument): String = buildString {
        val d = doc.delimiter
        doc.rows.forEachIndexed { rowIdx, row ->
            if (rowIdx > 0) append('\n')
            row.forEachIndexed { colIdx, field ->
                if (colIdx > 0) append(d)
                val needsQuotes = field.contains(d) || field.contains('"') || field.contains('\n') || field.contains('\r')
                if (needsQuotes) {
                    append('"')
                    append(field.replace("\"", "\"\""))
                    append('"')
                } else {
                    append(field)
                }
            }
        }
    }

    fun write(file: File, doc: CsvDocument) {
        file.parentFile?.mkdirs()
        // Write UTF-8 with BOM for clean compatibility with Turkish Excel imports
        file.writeText("\uFEFF" + serialize(doc), Charsets.UTF_8)
    }

    fun toXlsxWorkbook(doc: CsvDocument, sheetName: String = "Data"): XlsxWorkbook {
        val cells = linkedMapOf<Pair<Int, Int>, XlsxCell>()
        doc.rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, value ->
                if (value.isNotEmpty() || (doc.hasHeader && r == 0)) {
                    cells[r to c] = XlsxCell(raw = value, bold = doc.hasHeader && r == 0)
                }
            }
        }
        val cols = doc.rows.maxOfOrNull { it.size } ?: 4
        return XlsxWorkbook(
            listOf(
                XlsxSheet(
                    name = sheetName.take(31).ifBlank { "Data" },
                    rowCount = maxOf(20, doc.rows.size + 5),
                    colCount = maxOf(6, cols + 2),
                    cells = cells
                )
            )
        )
    }
}
