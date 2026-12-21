package com.example.engine

import com.example.data.model.DocxAlign
import com.example.data.model.DocxBlock
import com.example.data.model.DocxDocument
import com.example.data.model.DocxListType
import com.example.engine.XmlUtils.attrLocal
import com.example.engine.XmlUtils.descendantsByLocalName
import com.example.engine.XmlUtils.firstLocalChild
import com.example.engine.XmlUtils.localChildren
import org.w3c.dom.Element
import java.io.File

object DocxEngine {

    private val EDITABLE_XML_ENTRIES = setOf(
        "word/document.xml",
        "word/styles.xml",
        "word/numbering.xml"
    )

    fun readResult(file: File): EngineReadResult<DocxDocument> {
        return when (XmlUtils.detectSignature(file)) {
            FileSignature.Empty -> {
                EngineReadResult.Editable(DocxDocument(listOf(DocxBlock.Paragraph(text = ""))))
            }
            FileSignature.Ole2Legacy -> {
                EngineReadResult.ReadOnly(
                    data = DocxDocument(listOf(DocxBlock.Paragraph(text = ""))),
                    reason = "Legacy binary .doc format is read-only. Convert to .docx to edit safely."
                )
            }
            FileSignature.Pdf -> {
                EngineReadResult.Failed("File appears to be a PDF, not a DOCX document.")
            }
            FileSignature.Other -> {
                if (file.extension.equals("doc", ignoreCase = true)) {
                    val fallback = readSafeTextFallback(file)
                    EngineReadResult.ReadOnly(
                        data = fallback,
                        reason = "Legacy .doc format opened in read-only mode."
                    )
                } else {
                    EngineReadResult.Failed("File is not a valid DOCX archive.")
                }
            }
            FileSignature.ZipOoxml -> {
                val entryNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to inspect DOCX archive.")
                }
                if ("word/document.xml" !in entryNames) {
                    return EngineReadResult.Failed("DOCX archive is missing word/document.xml.")
                }
                val entries = runCatching {
                    XmlUtils.readZipEntries(file) { name -> name in EDITABLE_XML_ENTRIES }
                }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to read DOCX content.")
                }
                val docBytes = entries["word/document.xml"]
                    ?: return EngineReadResult.Failed("DOCX archive is missing word/document.xml.")

                val parsed = runCatching {
                    val dom = XmlUtils.parseXml(docBytes)
                    val body = dom.documentElement.firstLocalChild("body") ?: dom.documentElement
                    val blocks = mutableListOf<DocxBlock>()
                    var hasMixedRuns = false

                    for (child in body.localChildren()) {
                        val tag = child.localName ?: child.tagName.substringAfter(':')
                        when (tag) {
                            "p" -> {
                                val (pBlock, mixed) = parseParagraph(child)
                                if (mixed) hasMixedRuns = true
                                blocks.add(pBlock)
                            }
                            "tbl" -> blocks.add(parseTable(child))
                        }
                    }
                    if (blocks.isEmpty()) blocks.add(DocxBlock.Paragraph(text = ""))
                    DocxDocument(blocks) to hasMixedRuns
                }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to parse word/document.xml.")
                }

                val hasExtraAssets = entryNames.any {
                    it.startsWith("word/media/") ||
                        it.startsWith("word/charts/") ||
                        it.startsWith("word/embeddings/") ||
                        it.startsWith("word/header") ||
                        it.startsWith("word/footer")
                }
                val warning = when {
                    hasExtraAssets && parsed.second ->
                        "Images/headers are preserved on save; mixed inline styles may simplify per paragraph."
                    hasExtraAssets ->
                        "Embedded media, charts, or headers will be preserved on save."
                    parsed.second ->
                        "Mixed inline formatting inside a paragraph may simplify on edit."
                    else -> null
                }
                EngineReadResult.Editable(parsed.first, warning)
            }
        }
    }

    fun read(file: File): DocxDocument = when (val res = readResult(file)) {
        is EngineReadResult.Editable -> res.data
        is EngineReadResult.ReadOnly -> res.data
        is EngineReadResult.Failed -> DocxDocument(listOf(DocxBlock.Paragraph(text = "")))
    }

    private fun readSafeTextFallback(file: File): DocxDocument {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        val clean = raw.filter { it.isLetterOrDigit() || it.isWhitespace() || it in ".,;:!?()-_/'\"%+=&@#" }
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(500)
        return if (clean.isEmpty()) {
            DocxDocument(listOf(DocxBlock.Paragraph(text = "")))
        } else {
            DocxDocument(clean.map { DocxBlock.Paragraph(text = it) })
        }
    }

    private fun parseParagraph(pEl: Element): Pair<DocxBlock.Paragraph, Boolean> {
        val pPr = pEl.firstLocalChild("pPr")
        val styleVal = pPr?.firstLocalChild("pStyle")?.attrLocal("val").orEmpty()
        val headingLevel = when {
            styleVal.contains("Heading1", true) || styleVal == "1" || styleVal.contains("Title", true) -> 1
            styleVal.contains("Heading2", true) || styleVal == "2" -> 2
            styleVal.contains("Heading3", true) || styleVal == "3" -> 3
            else -> 0
        }
        val alignVal = pPr?.firstLocalChild("jc")?.attrLocal("val").orEmpty().lowercase()
        val align = when (alignVal) {
            "center" -> DocxAlign.CENTER
            "right", "end" -> DocxAlign.RIGHT
            else -> DocxAlign.LEFT
        }
        val numPr = pPr?.firstLocalChild("numPr")
        val numId = numPr?.firstLocalChild("numId")?.attrLocal("val")
        val listType = when (numId) {
            "1" -> DocxListType.BULLET
            "2" -> DocxListType.NUMBERED
            null -> DocxListType.NONE
            else -> DocxListType.BULLET
        }

        val textBuilder = StringBuilder()
        var bold = false
        var italic = false
        var underline = false
        var highlight = false
        var colorHex: String? = null
        val runStyleSignatures = mutableSetOf<String>()

        val runs = pEl.localChildren("r")
        for (r in runs) {
            val rPr = r.firstLocalChild("rPr")
            val rBold = rPr?.firstLocalChild("b") != null
            val rItalic = rPr?.firstLocalChild("i") != null
            val rUnderline = rPr?.firstLocalChild("u") != null
            val rHighlight = rPr?.firstLocalChild("highlight") != null
            val col = rPr?.firstLocalChild("color")?.attrLocal("val")
                ?.takeIf { !it.isNullOrBlank() && !it.equals("auto", true) }
                ?.uppercase()

            if (rBold) bold = true
            if (rItalic) italic = true
            if (rUnderline) underline = true
            if (rHighlight) highlight = true
            if (col != null) colorHex = col

            val runText = StringBuilder()
            for (part in r.localChildren()) {
                val partTag = part.localName ?: part.tagName.substringAfter(':')
                when (partTag) {
                    "t" -> runText.append(part.textContent ?: "")
                    "tab" -> runText.append('\t')
                    "br" -> runText.append('\n')
                }
            }
            if (runText.isNotEmpty()) {
                runStyleSignatures.add("$rBold|$rItalic|$rUnderline|$rHighlight|$col")
                textBuilder.append(runText)
            }
        }
        if (runs.isEmpty()) {
            pEl.descendantsByLocalName("t").forEach { textBuilder.append(it.textContent ?: "") }
        }

        val block = DocxBlock.Paragraph(
            text = textBuilder.toString(),
            headingLevel = headingLevel,
            bold = bold,
            italic = italic,
            underline = underline,
            highlight = highlight,
            textColorHex = colorHex,
            align = align,
            listType = listType
        )
        return block to (runStyleSignatures.size > 1)
    }

    private fun parseTable(tblEl: Element): DocxBlock.Table {
        val rows = tblEl.localChildren("tr").map { tr ->
            tr.localChildren("tc").map { tc ->
                tc.localChildren("p").joinToString("\n") { p ->
                    p.descendantsByLocalName("t").joinToString("") { it.textContent ?: "" }
                }
            }
        }.ifEmpty { listOf(listOf("", "")) }
        return DocxBlock.Table(rows = rows)
    }

    fun write(file: File, document: DocxDocument) {
        val docXmlBytes = buildDocumentXml(document).toByteArray(Charsets.UTF_8)
        if (file.exists() && XmlUtils.detectSignature(file) == FileSignature.ZipOoxml) {
            val existingNames = runCatching { XmlUtils.listZipEntryNames(file).toSet() }.getOrDefault(emptySet())
            val replacements = linkedMapOf<String, ByteArray>(
                "word/document.xml" to docXmlBytes
            )
            if ("word/styles.xml" !in existingNames) {
                replacements["word/styles.xml"] = stylesXml().toByteArray(Charsets.UTF_8)
            }
            if ("word/numbering.xml" !in existingNames) {
                replacements["word/numbering.xml"] = numberingXml().toByteArray(Charsets.UTF_8)
            }
            XmlUtils.patchZipAtomic(
                sourceFile = file,
                targetFile = file,
                replacements = replacements
            )
            return
        }

        val entries = linkedMapOf(
            "[Content_Types].xml" to contentTypesXml().toByteArray(Charsets.UTF_8),
            "_rels/.rels" to rootRelsXml().toByteArray(Charsets.UTF_8),
            "word/_rels/document.xml.rels" to docRelsXml().toByteArray(Charsets.UTF_8),
            "word/styles.xml" to stylesXml().toByteArray(Charsets.UTF_8),
            "word/numbering.xml" to numberingXml().toByteArray(Charsets.UTF_8),
            "word/document.xml" to docXmlBytes
        )
        XmlUtils.writeZipAtomic(file, entries)
    }

    private fun buildDocumentXml(doc: DocxDocument): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
        append("<w:body>")
        for (block in doc.blocks) {
            when (block) {
                is DocxBlock.Paragraph -> appendParagraphXml(block)
                is DocxBlock.Table -> appendTableXml(block)
            }
        }
        append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>""")
        append("</w:body></w:document>")
    }

    private fun StringBuilder.appendParagraphXml(p: DocxBlock.Paragraph) {
        append("<w:p>")
        append("<w:pPr>")
        if (p.headingLevel in 1..3) {
            append("""<w:pStyle w:val="Heading${p.headingLevel}"/>""")
        }
        if (p.listType != DocxListType.NONE) {
            val numId = if (p.listType == DocxListType.BULLET) "1" else "2"
            append("""<w:numPr><w:ilvl w:val="0"/><w:numId w:val="$numId"/></w:numPr>""")
        }
        when (p.align) {
            DocxAlign.CENTER -> append("""<w:jc w:val="center"/>""")
            DocxAlign.RIGHT -> append("""<w:jc w:val="right"/>""")
            DocxAlign.LEFT -> {}
        }
        append("</w:pPr>")

        val lines = p.text.split("\n")
        append("<w:r>")
        val hasProps = p.bold || p.italic || p.underline || p.highlight || p.textColorHex != null || p.headingLevel in 1..3
        if (hasProps) {
            append("<w:rPr>")
            if (p.bold || p.headingLevel in 1..3) append("<w:b/>")
            if (p.italic) append("<w:i/>")
            if (p.underline) append("""<w:u w:val="single"/>""")
            if (p.highlight) append("""<w:highlight w:val="yellow"/>""")
            p.textColorHex?.takeIf { it.length == 6 }?.let { append("""<w:color w:val="$it"/>""") }
            when (p.headingLevel) {
                1 -> append("""<w:sz w:val="40"/><w:szCs w:val="40"/>""")
                2 -> append("""<w:sz w:val="32"/><w:szCs w:val="32"/>""")
                3 -> append("""<w:sz w:val="26"/><w:szCs w:val="26"/>""")
            }
            append("</w:rPr>")
        }
        lines.forEachIndexed { idx, line ->
            if (idx > 0) append("<w:br/>")
            append("""<w:t xml:space="preserve">${XmlUtils.escapeXml(line)}</w:t>""")
        }
        append("</w:r>")
        append("</w:p>")
    }

    private fun StringBuilder.appendTableXml(tbl: DocxBlock.Table) {
        append("<w:tbl>")
        append("""<w:tblPr><w:tblW w:w="9000" w:type="dxa"/><w:tblBorders>""")
        append("""<w:top w:val="single" w:sz="4" w:color="CBD5E1"/>""")
        append("""<w:left w:val="single" w:sz="4" w:color="CBD5E1"/>""")
        append("""<w:bottom w:val="single" w:sz="4" w:color="CBD5E1"/>""")
        append("""<w:right w:val="single" w:sz="4" w:color="CBD5E1"/>""")
        append("""<w:insideH w:val="single" w:sz="4" w:color="CBD5E1"/>""")
        append("""<w:insideV w:val="single" w:sz="4" w:color="CBD5E1"/>""")
        append("</w:tblBorders></w:tblPr>")
        tbl.rows.forEachIndexed { rowIndex, row ->
            append("<w:tr>")
            for (cell in row) {
                append("<w:tc><w:p><w:r>")
                if (rowIndex == 0) append("<w:rPr><w:b/></w:rPr>")
                append("""<w:t xml:space="preserve">${XmlUtils.escapeXml(cell)}</w:t>""")
                append("</w:r></w:p></w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun contentTypesXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>
</Types>"""

    private fun rootRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun docRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>
</Relationships>"""

    private fun stylesXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="40"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:rPr><w:b/><w:sz w:val="32"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:rPr><w:b/><w:sz w:val="26"/></w:rPr></w:style>
</w:styles>"""

    private fun numberingXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:abstractNum w:abstractNumId="0">
    <w:lvl w:ilvl="0"><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/></w:lvl>
  </w:abstractNum>
  <w:abstractNum w:abstractNumId="1">
    <w:lvl w:ilvl="0"><w:numFmt w:val="decimal"/><w:lvlText w:val="%1."/></w:lvl>
  </w:abstractNum>
  <w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num>
  <w:num w:numId="2"><w:abstractNumId w:val="1"/></w:num>
</w:numbering>"""
}
