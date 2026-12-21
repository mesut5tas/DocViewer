package com.example.engine

import com.example.data.model.XlsxCell
import com.example.data.model.XlsxSheet
import com.example.data.model.XlsxWorkbook
import com.example.engine.XmlUtils.attrLocal
import com.example.engine.XmlUtils.descendantsByLocalName
import com.example.engine.XmlUtils.firstLocalChild
import com.example.engine.XmlUtils.localChildren
import java.io.File

object XlsxEngine {

    private const val WORKSHEET_REL_TYPE =
        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"
    private const val WORKSHEET_CONTENT_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"

    fun readResult(file: File): EngineReadResult<XlsxWorkbook> {
        return when (XmlUtils.detectSignature(file)) {
            FileSignature.Empty -> {
                EngineReadResult.Editable(
                    XlsxWorkbook(listOf(XlsxSheet(name = "Sheet1", rowCount = 20, colCount = 8)))
                )
            }
            FileSignature.Ole2Legacy -> {
                EngineReadResult.ReadOnly(
                    data = XlsxWorkbook(listOf(XlsxSheet(name = "Sheet1", rowCount = 20, colCount = 8))),
                    reason = "Legacy binary .xls format is read-only. Convert to .xlsx to edit safely."
                )
            }
            FileSignature.Pdf -> {
                EngineReadResult.Failed("File appears to be a PDF, not an XLSX spreadsheet.")
            }
            FileSignature.Other -> {
                EngineReadResult.Failed("File is not a valid XLSX archive.")
            }
            FileSignature.ZipOoxml -> {
                val entryNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to inspect XLSX archive.")
                }
                val entries = runCatching {
                    XmlUtils.readZipEntries(file) { name ->
                        name == "xl/sharedStrings.xml" ||
                            name == "xl/styles.xml" ||
                            name == "xl/_rels/workbook.xml.rels" ||
                            name == "xl/workbook.xml" ||
                            (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
                    }
                }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to read XLSX archive.")
                }

                val workbook = runCatching { parseWorkbook(entries) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to parse XLSX workbook.")
                }

                val hasExtraAssets = entryNames.any {
                    it.startsWith("xl/charts/") ||
                        it.startsWith("xl/drawings/") ||
                        it.startsWith("xl/media/") ||
                        it.startsWith("xl/pivotTables/")
                }
                val warning = if (hasExtraAssets) {
                    "Charts, drawings, and embedded media will be preserved on save."
                } else null
                EngineReadResult.Editable(workbook, warning)
            }
        }
    }

    fun read(file: File): XlsxWorkbook = when (val res = readResult(file)) {
        is EngineReadResult.Editable -> res.data
        is EngineReadResult.ReadOnly -> res.data
        is EngineReadResult.Failed -> XlsxWorkbook(listOf(XlsxSheet(name = "Sheet1", rowCount = 20, colCount = 8)))
    }

    private fun parseWorkbook(entries: Map<String, ByteArray>): XlsxWorkbook {
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { bytes ->
            val dom = XmlUtils.parseXml(bytes)
            dom.documentElement.localChildren("si").map { si ->
                si.descendantsByLocalName("t").joinToString("") { it.textContent ?: "" }
            }
        } ?: emptyList()

        val relMap = entries["xl/_rels/workbook.xml.rels"]?.let { bytes ->
            val dom = XmlUtils.parseXml(bytes)
            dom.documentElement.localChildren("Relationship").associate { rel ->
                (rel.attrLocal("Id") ?: "") to (rel.attrLocal("Target") ?: "")
            }
        } ?: emptyMap()

        val boldStyleIndices = parseBoldStyleIndices(entries["xl/styles.xml"])

        val sheets = mutableListOf<XlsxSheet>()
        val wbBytes = entries["xl/workbook.xml"]
        if (wbBytes != null) {
            val dom = XmlUtils.parseXml(wbBytes)
            val sheetEls = dom.documentElement.descendantsByLocalName("sheet")
            sheetEls.forEachIndexed { idx, sEl ->
                val name = sEl.attrLocal("name") ?: "Sheet${idx + 1}"
                val rid = sEl.attrLocal("id") ?: ""
                val rawTarget = relMap[rid] ?: "worksheets/sheet${idx + 1}.xml"
                val path = if (rawTarget.startsWith("/")) rawTarget.trimStart('/')
                else if (rawTarget.startsWith("xl/")) rawTarget
                else "xl/${rawTarget.trimStart('/')}"
                val sheetBytes = entries[path] ?: entries["xl/worksheets/sheet${idx + 1}.xml"]
                val parsed = if (sheetBytes != null) parseSheet(name, sheetBytes, sharedStrings, boldStyleIndices)
                else XlsxSheet(name = name, rowCount = 20, colCount = 8)
                sheets.add(parsed)
            }
        }
        if (sheets.isEmpty()) {
            val fallback = entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }.sorted()
            fallback.forEachIndexed { idx, path ->
                sheets.add(parseSheet("Sheet${idx + 1}", entries.getValue(path), sharedStrings, boldStyleIndices))
            }
        }
        if (sheets.isEmpty()) {
            sheets.add(XlsxSheet(name = "Sheet1", rowCount = 20, colCount = 8))
        }
        return XlsxWorkbook(sheets)
    }

    private fun parseBoldStyleIndices(stylesBytes: ByteArray?): Set<Int> {
        if (stylesBytes == null) return setOf(1)
        return runCatching {
            val dom = XmlUtils.parseXml(stylesBytes)
            val boldFonts = mutableSetOf<Int>()
            dom.documentElement.firstLocalChild("fonts")?.localChildren("font")?.forEachIndexed { idx, fontEl ->
                if (fontEl.firstLocalChild("b") != null) boldFonts.add(idx)
            }
            val boldXfs = mutableSetOf<Int>()
            dom.documentElement.firstLocalChild("cellXfs")?.localChildren("xf")?.forEachIndexed { idx, xfEl ->
                val fontId = xfEl.attrLocal("fontId")?.toIntOrNull() ?: 0
                if (fontId in boldFonts) boldXfs.add(idx)
            }
            boldXfs
        }.getOrDefault(emptySet())
    }

    private fun parseSheet(
        name: String,
        bytes: ByteArray,
        sharedStrings: List<String>,
        boldStyleIndices: Set<Int>
    ): XlsxSheet {
        val dom = XmlUtils.parseXml(bytes)
        val sheetData = dom.documentElement.firstLocalChild("sheetData")
            ?: return XlsxSheet(name = name, rowCount = 20, colCount = 8)

        val cells = linkedMapOf<Pair<Int, Int>, XlsxCell>()
        var maxRow = 0
        var maxCol = 0

        for (rowEl in sheetData.localChildren("row")) {
            val rowNumAttr = rowEl.attrLocal("r")?.toIntOrNull()
            val defaultRowIdx = if (rowNumAttr != null) rowNumAttr - 1 else maxRow
            for ((cellIdx, cEl) in rowEl.localChildren("c").withIndex()) {
                val ref = cEl.attrLocal("r")
                val coords = ref?.let { FormulaEvaluator.parseCellRef(it) } ?: (defaultRowIdx to cellIdx)
                val type = cEl.attrLocal("t") ?: ""
                val formulaEl = cEl.firstLocalChild("f")
                val valueEl = cEl.firstLocalChild("v")
                val isEl = cEl.firstLocalChild("is")
                val styleIdx = cEl.attrLocal("s")?.toIntOrNull() ?: 0

                val rawText = when {
                    formulaEl != null && !formulaEl.textContent.isNullOrBlank() -> "=${formulaEl.textContent}"
                    type == "s" -> {
                        val sIdx = valueEl?.textContent?.toIntOrNull() ?: -1
                        sharedStrings.getOrNull(sIdx).orEmpty()
                    }
                    type == "inlineStr" -> {
                        isEl?.descendantsByLocalName("t")?.joinToString("") { it.textContent ?: "" }.orEmpty()
                    }
                    type == "b" -> if (valueEl?.textContent == "1") "TRUE" else "FALSE"
                    else -> valueEl?.textContent.orEmpty()
                }

                if (rawText.isNotEmpty() || styleIdx in boldStyleIndices) {
                    cells[coords] = XlsxCell(
                        raw = rawText,
                        bold = styleIdx in boldStyleIndices
                    )
                }
                if (coords.first > maxRow) maxRow = coords.first
                if (coords.second > maxCol) maxCol = coords.second
            }
        }
        return XlsxSheet(
            name = name,
            rowCount = maxOf(20, maxRow + 6),
            colCount = maxOf(8, maxCol + 3),
            cells = cells
        )
    }

    fun write(file: File, workbook: XlsxWorkbook) {
        val sheets = workbook.sheets.ifEmpty { listOf(XlsxSheet(name = "Sheet1", rowCount = 20, colCount = 8)) }

        if (file.exists() && XmlUtils.detectSignature(file) == FileSignature.ZipOoxml) {
            val existingNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrDefault(emptyList())
            val existingMeta = runCatching {
                XmlUtils.readZipEntries(file) { name ->
                    name == "[Content_Types].xml" || name == "xl/_rels/workbook.xml.rels"
                }
            }.getOrDefault(emptyMap())

            val replacements = linkedMapOf<String, ByteArray>()
            val removed = linkedSetOf<String>()

            // Replace/create worksheet XMLs and remove obsolete ones beyond sheet count
            val existingSheetRegex = Regex("^xl/worksheets/sheet(\\d+)\\.xml$")
            existingNames.forEach { name ->
                val match = existingSheetRegex.matchEntire(name)
                if (match != null) {
                    val idx = match.groupValues[1].toIntOrNull() ?: 0
                    if (idx > sheets.size) removed.add(name)
                }
            }
            sheets.forEachIndexed { idx, sheet ->
                replacements["xl/worksheets/sheet${idx + 1}.xml"] = buildSheetXml(sheet).toByteArray(Charsets.UTF_8)
            }
            replacements["xl/workbook.xml"] = workbookXml(sheets).toByteArray(Charsets.UTF_8)
            replacements["xl/_rels/workbook.xml.rels"] = mergeWorkbookRelsXml(
                existingMeta["xl/_rels/workbook.xml.rels"],
                sheets.size
            ).toByteArray(Charsets.UTF_8)
            replacements["[Content_Types].xml"] = mergeContentTypesXml(
                existingMeta["[Content_Types].xml"],
                sheets.size
            ).toByteArray(Charsets.UTF_8)
            if ("xl/styles.xml" !in existingNames) {
                replacements["xl/styles.xml"] = stylesXml().toByteArray(Charsets.UTF_8)
            }

            XmlUtils.patchZipAtomic(
                sourceFile = file,
                targetFile = file,
                replacements = replacements,
                removed = removed
            )
            return
        }

        val entries = linkedMapOf<String, ByteArray>()
        entries["[Content_Types].xml"] = contentTypesXml(sheets.size).toByteArray(Charsets.UTF_8)
        entries["_rels/.rels"] = rootRelsXml().toByteArray(Charsets.UTF_8)
        entries["xl/workbook.xml"] = workbookXml(sheets).toByteArray(Charsets.UTF_8)
        entries["xl/_rels/workbook.xml.rels"] = workbookRelsXml(sheets.size).toByteArray(Charsets.UTF_8)
        entries["xl/styles.xml"] = stylesXml().toByteArray(Charsets.UTF_8)
        sheets.forEachIndexed { idx, sheet ->
            entries["xl/worksheets/sheet${idx + 1}.xml"] = buildSheetXml(sheet).toByteArray(Charsets.UTF_8)
        }
        XmlUtils.writeZipAtomic(file, entries)
    }

    private fun buildSheetXml(sheet: XlsxSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        val byRow = sheet.cells.entries
            .filter { it.value.raw.isNotEmpty() || it.value.bold }
            .groupBy { it.key.first }
            .toSortedMap()

        val getRaw: (Int, Int) -> String = { r, c -> sheet.cellRaw(r, c) }
        for ((rowIdx, rowCells) in byRow) {
            append("""<row r="${rowIdx + 1}">""")
            for ((coords, cell) in rowCells.sortedBy { it.key.second }) {
                val colLetters = FormulaEvaluator.colIndexToLetters(coords.second)
                val ref = "$colLetters${rowIdx + 1}"
                val styleAttr = if (cell.bold) """ s="1"""" else ""
                val raw = cell.raw
                when {
                    raw.startsWith("=") -> {
                        val evaluated = FormulaEvaluator.evaluateDisplay(raw, getRaw)
                        val formulaBody = XmlUtils.escapeXml(raw.substring(1))
                        when {
                            evaluated.equals("TRUE", ignoreCase = true) -> {
                                append("""<c r="$ref" t="b"$styleAttr><f>$formulaBody</f><v>1</v></c>""")
                            }
                            evaluated.equals("FALSE", ignoreCase = true) -> {
                                append("""<c r="$ref" t="b"$styleAttr><f>$formulaBody</f><v>0</v></c>""")
                            }
                            evaluated.toDoubleOrNull() != null -> {
                                append("""<c r="$ref"$styleAttr><f>$formulaBody</f><v>${XmlUtils.escapeXml(evaluated)}</v></c>""")
                            }
                            evaluated.isNotEmpty() && !evaluated.startsWith("#") -> {
                                append("""<c r="$ref" t="str"$styleAttr><f>$formulaBody</f><v>${XmlUtils.escapeXml(evaluated)}</v></c>""")
                            }
                            else -> {
                                append("""<c r="$ref"$styleAttr><f>$formulaBody</f></c>""")
                            }
                        }
                    }
                    raw.equals("TRUE", ignoreCase = true) -> {
                        append("""<c r="$ref" t="b"$styleAttr><v>1</v></c>""")
                    }
                    raw.equals("FALSE", ignoreCase = true) -> {
                        append("""<c r="$ref" t="b"$styleAttr><v>0</v></c>""")
                    }
                    raw.toDoubleOrNull() != null && !raw.startsWith("00") -> {
                        append("""<c r="$ref"$styleAttr><v>${XmlUtils.escapeXml(raw)}</v></c>""")
                    }
                    else -> {
                        append("""<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${XmlUtils.escapeXml(raw)}</t></is></c>""")
                    }
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private fun mergeWorkbookRelsXml(existingBytes: ByteArray?, sheetCount: Int): String {
        val preserved = mutableListOf<Triple<String, String, String>>()
        val usedIds = mutableSetOf<String>()
        for (i in 1..sheetCount) usedIds.add("rId$i")

        if (existingBytes != null) {
            runCatching {
                val dom = XmlUtils.parseXml(existingBytes)
                for (rel in dom.documentElement.localChildren("Relationship")) {
                    val type = rel.attrLocal("Type").orEmpty()
                    val target = rel.attrLocal("Target").orEmpty()
                    val id = rel.attrLocal("Id").orEmpty()
                    if (type == WORKSHEET_REL_TYPE || id.isBlank()) continue
                    var finalId = id
                    var suffix = 100
                    while (finalId in usedIds) {
                        finalId = "rId${suffix++}"
                    }
                    usedIds.add(finalId)
                    preserved.add(Triple(finalId, type, target))
                }
            }
        }
        if (preserved.none { it.second.endsWith("/styles") }) {
            var stylesId = "rId${sheetCount + 1}"
            var suffix = 200
            while (stylesId in usedIds) stylesId = "rId${suffix++}"
            preserved.add(
                Triple(
                    stylesId,
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles",
                    "styles.xml"
                )
            )
        }

        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            for (i in 1..sheetCount) {
                append("""<Relationship Id="rId$i" Type="$WORKSHEET_REL_TYPE" Target="worksheets/sheet$i.xml"/>""")
            }
            for ((id, type, target) in preserved) {
                append("""<Relationship Id="${XmlUtils.escapeXml(id)}" Type="${XmlUtils.escapeXml(type)}" Target="${XmlUtils.escapeXml(target)}"/>""")
            }
            append("</Relationships>")
        }
    }

    private fun mergeContentTypesXml(existingBytes: ByteArray?, sheetCount: Int): String {
        val defaults = linkedMapOf<String, String>()
        val overrides = linkedMapOf<String, String>()

        if (existingBytes != null) {
            runCatching {
                val dom = XmlUtils.parseXml(existingBytes)
                for (el in dom.documentElement.localChildren()) {
                    val tag = el.localName ?: el.tagName.substringAfter(':')
                    when (tag) {
                        "Default" -> {
                            val ext = el.attrLocal("Extension")
                            val ct = el.attrLocal("ContentType")
                            if (!ext.isNullOrBlank() && !ct.isNullOrBlank()) defaults[ext] = ct
                        }
                        "Override" -> {
                            val part = el.attrLocal("PartName")
                            val ct = el.attrLocal("ContentType")
                            if (!part.isNullOrBlank() && !ct.isNullOrBlank() && ct != WORKSHEET_CONTENT_TYPE) {
                                overrides[part] = ct
                            }
                        }
                    }
                }
            }
        }
        defaults.putIfAbsent("rels", "application/vnd.openxmlformats-package.relationships+xml")
        defaults.putIfAbsent("xml", "application/xml")
        overrides.putIfAbsent("/xl/workbook.xml", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml")
        overrides.putIfAbsent("/xl/styles.xml", "application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml")

        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
            for ((ext, ct) in defaults) {
                append("""<Default Extension="${XmlUtils.escapeXml(ext)}" ContentType="${XmlUtils.escapeXml(ct)}"/>""")
            }
            for ((part, ct) in overrides) {
                append("""<Override PartName="${XmlUtils.escapeXml(part)}" ContentType="${XmlUtils.escapeXml(ct)}"/>""")
            }
            for (i in 1..sheetCount) {
                append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="$WORKSHEET_CONTENT_TYPE"/>""")
            }
            append("</Types>")
        }
    }

    private fun contentTypesXml(sheetCount: Int): String = mergeContentTypesXml(null, sheetCount)

    private fun rootRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(sheets: List<XlsxSheet>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
        sheets.forEachIndexed { idx, sheet ->
            append("""<sheet name="${XmlUtils.escapeXml(sheet.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRelsXml(sheetCount: Int): String = mergeWorkbookRelsXml(null, sheetCount)

    private fun stylesXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
}
