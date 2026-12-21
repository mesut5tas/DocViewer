package com.example.engine

import com.example.data.model.PptxPresentation
import com.example.data.model.PptxSlide
import com.example.data.model.SlideTheme
import com.example.engine.XmlUtils.attrLocal
import com.example.engine.XmlUtils.descendantsByLocalName
import com.example.engine.XmlUtils.localChildren
import java.io.File

object PptxEngine {

    private const val SLIDE_REL_TYPE =
        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide"
    private const val SLIDE_CONTENT_TYPE =
        "application/vnd.openxmlformats-officedocument.presentationml.slide+xml"
    private const val NOTES_CONTENT_TYPE =
        "application/vnd.openxmlformats-officedocument.presentationml.notesSlide+xml"

    fun readResult(file: File): EngineReadResult<PptxPresentation> {
        return when (XmlUtils.detectSignature(file)) {
            FileSignature.Empty -> {
                EngineReadResult.Editable(PptxPresentation(listOf(PptxSlide(title = "", bullets = emptyList()))))
            }
            FileSignature.Ole2Legacy -> {
                EngineReadResult.ReadOnly(
                    data = PptxPresentation(listOf(PptxSlide(title = file.nameWithoutExtension, bullets = emptyList()))),
                    reason = "Legacy binary .ppt format is read-only. Convert to .pptx to edit safely."
                )
            }
            FileSignature.Pdf -> {
                EngineReadResult.Failed("File appears to be a PDF, not a PPTX presentation.")
            }
            FileSignature.Other -> {
                EngineReadResult.Failed("File is not a valid PPTX archive.")
            }
            FileSignature.ZipOoxml -> {
                val entryNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to inspect PPTX archive.")
                }
                val slideRegex = Regex("^ppt/slides/slide\\d+\\.xml$")
                val notesRegex = Regex("^ppt/notesSlides/notesSlide\\d+\\.xml$")
                val slideRelRegex = Regex("^ppt/slides/_rels/slide\\d+\\.xml\\.rels$")
                val entries = runCatching {
                    XmlUtils.readZipEntries(file) { name ->
                        slideRegex.matches(name) || notesRegex.matches(name) || slideRelRegex.matches(name)
                    }
                }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to read PPTX slides.")
                }

                val presentation = runCatching { parseSlides(entries) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to parse PPTX XML.")
                }
                val hasExtraAssets = entryNames.any {
                    it.startsWith("ppt/media/") ||
                        it.startsWith("ppt/charts/") ||
                        it.startsWith("ppt/theme/") ||
                        it.startsWith("ppt/slideLayouts/")
                }
                val warning = if (hasExtraAssets) {
                    "Themes, slide media, and charts are preserved in the archive on save."
                } else null
                EngineReadResult.Editable(presentation, warning)
            }
        }
    }

    fun read(file: File): PptxPresentation = when (val res = readResult(file)) {
        is EngineReadResult.Editable -> res.data
        is EngineReadResult.ReadOnly -> res.data
        is EngineReadResult.Failed -> PptxPresentation(listOf(PptxSlide(title = file.nameWithoutExtension, bullets = listOf(""))))
    }

    private fun parseSlides(entries: Map<String, ByteArray>): PptxPresentation {
        val slidePaths = entries.keys
            .filter { Regex("^ppt/slides/slide\\d+\\.xml$").matches(it) }
            .sortedBy { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }

        val slides = slidePaths.mapIndexed { idx, path ->
            val dom = XmlUtils.parseXml(entries.getValue(path))
            val spEls = dom.documentElement.descendantsByLocalName("sp")
            val textBoxes = spEls.map { sp ->
                sp.descendantsByLocalName("p").mapNotNull { p ->
                    val t = p.descendantsByLocalName("t").joinToString("") { it.textContent ?: "" }.trim()
                    t.takeIf { it.isNotEmpty() }
                }
            }.filter { it.isNotEmpty() }

            val title = textBoxes.firstOrNull()?.firstOrNull().orEmpty()
            val bullets = buildList {
                textBoxes.firstOrNull()?.drop(1)?.let { addAll(it) }
                textBoxes.drop(1).forEach { addAll(it) }
            }

            val bgSrgb = dom.documentElement.descendantsByLocalName("solidFill").firstOrNull()
                ?.descendantsByLocalName("srgbClr")?.firstOrNull()?.attrLocal("val")?.uppercase()
            val theme = SlideTheme.entries.firstOrNull {
                String.format("%06X", it.bgHex and 0xFFFFFF) == bgSrgb
            } ?: SlideTheme.CLASSIC

            val slideFileName = path.substringAfterLast('/')
            val relPath = "ppt/slides/_rels/$slideFileName.rels"
            val resolvedNotesPath = entries[relPath]?.let { relBytes ->
                runCatching {
                    val relDom = XmlUtils.parseXml(relBytes)
                    relDom.documentElement.localChildren("Relationship")
                        .firstOrNull { (it.attrLocal("Type") ?: "").endsWith("/notesSlide") }
                        ?.attrLocal("Target")
                        ?.let { target ->
                            val clean = target.replace('\\', '/')
                            when {
                                clean.startsWith("../") -> "ppt/${clean.removePrefix("../")}"
                                clean.startsWith("/ppt/") -> clean.trimStart('/')
                                clean.startsWith("ppt/") -> clean
                                else -> "ppt/notesSlides/${clean.substringAfterLast('/')}"
                            }
                        }
                }.getOrNull()
            }
            val notesText = (resolvedNotesPath?.let { entries[it] })?.let { nBytes ->
                val nDom = XmlUtils.parseXml(nBytes)
                nDom.documentElement.descendantsByLocalName("p")
                    .map { p -> p.descendantsByLocalName("t").joinToString("") { it.textContent ?: "" }.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
            }.orEmpty()

            PptxSlide(
                title = title,
                bullets = bullets,
                notes = notesText,
                theme = theme
            )
        }

        return if (slides.isEmpty()) {
            PptxPresentation(listOf(PptxSlide(title = "", bullets = emptyList())))
        } else {
            PptxPresentation(slides)
        }
    }

    fun write(file: File, presentation: PptxPresentation, langTag: String = "tr-TR") {
        val slides = presentation.slides.ifEmpty { listOf(PptxSlide(title = "Slide 1")) }

        if (file.exists() && XmlUtils.detectSignature(file) == FileSignature.ZipOoxml) {
            val existingNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrDefault(emptyList())
            val existingMeta = runCatching {
                XmlUtils.readZipEntries(file) { name ->
                    name == "[Content_Types].xml" || name == "ppt/_rels/presentation.xml.rels"
                }
            }.getOrDefault(emptyMap())

            val replacements = linkedMapOf<String, ByteArray>()
            val removed = linkedSetOf<String>()

            val slideRegex = Regex("^ppt/slides/slide(\\d+)\\.xml$")
            val notesRegex = Regex("^ppt/notesSlides/notesSlide(\\d+)\\.xml$")
            val slideRelRegex = Regex("^ppt/slides/_rels/slide(\\d+)\\.xml\\.rels$")
            existingNames.forEach { name ->
                val sNum = slideRegex.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()
                    ?: notesRegex.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()
                    ?: slideRelRegex.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()
                if (sNum != null && sNum > slides.size) removed.add(name)
            }

            replacements["ppt/presentation.xml"] = presentationXml(slides.size).toByteArray(Charsets.UTF_8)
            replacements["ppt/_rels/presentation.xml.rels"] = mergePresentationRelsXml(
                existingMeta["ppt/_rels/presentation.xml.rels"],
                slides.size
            ).toByteArray(Charsets.UTF_8)
            replacements["[Content_Types].xml"] = mergeContentTypesXml(
                existingMeta["[Content_Types].xml"],
                slides.size
            ).toByteArray(Charsets.UTF_8)

            slides.forEachIndexed { idx, slide ->
                val num = idx + 1
                replacements["ppt/slides/slide$num.xml"] = buildSlideXml(slide, langTag).toByteArray(Charsets.UTF_8)
                replacements["ppt/notesSlides/notesSlide$num.xml"] = buildNotesXml(slide.notes).toByteArray(Charsets.UTF_8)
                val relPath = "ppt/slides/_rels/slide$num.xml.rels"
                if (relPath !in existingNames) {
                    replacements[relPath] = slideRelsXml(num).toByteArray(Charsets.UTF_8)
                }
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
        entries["[Content_Types].xml"] = contentTypesXml(slides.size).toByteArray(Charsets.UTF_8)
        entries["_rels/.rels"] = rootRelsXml().toByteArray(Charsets.UTF_8)
        entries["ppt/presentation.xml"] = presentationXml(slides.size).toByteArray(Charsets.UTF_8)
        entries["ppt/_rels/presentation.xml.rels"] = presentationRelsXml(slides.size).toByteArray(Charsets.UTF_8)

        slides.forEachIndexed { idx, slide ->
            val num = idx + 1
            entries["ppt/slides/slide$num.xml"] = buildSlideXml(slide, langTag).toByteArray(Charsets.UTF_8)
            entries["ppt/slides/_rels/slide$num.xml.rels"] = slideRelsXml(num).toByteArray(Charsets.UTF_8)
            entries["ppt/notesSlides/notesSlide$num.xml"] = buildNotesXml(slide.notes).toByteArray(Charsets.UTF_8)
        }
        XmlUtils.writeZipAtomic(file, entries)
    }

    private fun buildSlideXml(slide: PptxSlide, langTag: String = "tr-TR"): String {
        val bgHex = String.format("%06X", slide.theme.bgHex and 0xFFFFFF)
        val titleHex = String.format("%06X", slide.theme.titleHex and 0xFFFFFF)
        val bodyHex = String.format("%06X", slide.theme.bodyHex and 0xFFFFFF)
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
            append("<p:cSld>")
            append("""<p:bg><p:bgPr><a:solidFill><a:srgbClr val="$bgHex"/></a:solidFill></p:bgPr></p:bg>""")
            append("<p:spTree>")
            append("""<p:sp><p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr><p:txBody><a:bodyPr/><a:lstStyle/>""")
            append("""<a:p><a:r><a:rPr lang="$langTag" sz="3200" b="1"><a:solidFill><a:srgbClr val="$titleHex"/></a:solidFill></a:rPr><a:t>${XmlUtils.escapeXml(slide.title)}</a:t></a:r></a:p>""")
            append("</p:txBody></p:sp>")
            append("""<p:sp><p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr/><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr><p:txBody><a:bodyPr/><a:lstStyle/>""")
            val lines = if (slide.bullets.isEmpty()) listOf("") else slide.bullets
            for (line in lines) {
                append("""<a:p><a:r><a:rPr lang="$langTag" sz="1800"><a:solidFill><a:srgbClr val="$bodyHex"/></a:solidFill></a:rPr><a:t>${XmlUtils.escapeXml(line)}</a:t></a:r></a:p>""")
            }
            append("</p:txBody></p:sp>")
            append("</p:spTree></p:cSld></p:sld>")
        }
    }

    private fun buildNotesXml(notes: String): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<p:notes xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
        append("""<p:cSld><p:spTree><p:sp><p:nvSpPr><p:cNvPr id="2" name="Notes"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:txBody><a:bodyPr/><a:lstStyle/>""")
        for (line in notes.split("\n")) {
            append("""<a:p><a:r><a:t>${XmlUtils.escapeXml(line)}</a:t></a:r></a:p>""")
        }
        append("</p:txBody></p:sp></p:spTree></p:cSld></p:notes>")
    }

    private fun mergePresentationRelsXml(existingBytes: ByteArray?, slideCount: Int): String {
        val preserved = mutableListOf<Triple<String, String, String>>()
        val usedIds = (1..slideCount).map { "rId$it" }.toMutableSet()
        if (existingBytes != null) {
            runCatching {
                val dom = XmlUtils.parseXml(existingBytes)
                for (rel in dom.documentElement.localChildren("Relationship")) {
                    val type = rel.attrLocal("Type").orEmpty()
                    val target = rel.attrLocal("Target").orEmpty()
                    val id = rel.attrLocal("Id").orEmpty()
                    if (type == SLIDE_REL_TYPE || id.isBlank()) continue
                    var finalId = id
                    var suffix = 100
                    while (finalId in usedIds) finalId = "rId${suffix++}"
                    usedIds.add(finalId)
                    preserved.add(Triple(finalId, type, target))
                }
            }
        }
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            for (i in 1..slideCount) {
                append("""<Relationship Id="rId$i" Type="$SLIDE_REL_TYPE" Target="slides/slide$i.xml"/>""")
            }
            for ((id, type, target) in preserved) {
                append("""<Relationship Id="${XmlUtils.escapeXml(id)}" Type="${XmlUtils.escapeXml(type)}" Target="${XmlUtils.escapeXml(target)}"/>""")
            }
            append("</Relationships>")
        }
    }

    private fun mergeContentTypesXml(existingBytes: ByteArray?, slideCount: Int): String {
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
                            if (!part.isNullOrBlank() && !ct.isNullOrBlank() &&
                                ct != SLIDE_CONTENT_TYPE && ct != NOTES_CONTENT_TYPE
                            ) {
                                overrides[part] = ct
                            }
                        }
                    }
                }
            }
        }
        defaults.putIfAbsent("rels", "application/vnd.openxmlformats-package.relationships+xml")
        defaults.putIfAbsent("xml", "application/xml")
        overrides.putIfAbsent(
            "/ppt/presentation.xml",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"
        )
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
            for ((ext, ct) in defaults) {
                append("""<Default Extension="${XmlUtils.escapeXml(ext)}" ContentType="${XmlUtils.escapeXml(ct)}"/>""")
            }
            for ((part, ct) in overrides) {
                append("""<Override PartName="${XmlUtils.escapeXml(part)}" ContentType="${XmlUtils.escapeXml(ct)}"/>""")
            }
            for (i in 1..slideCount) {
                append("""<Override PartName="/ppt/slides/slide$i.xml" ContentType="$SLIDE_CONTENT_TYPE"/>""")
                append("""<Override PartName="/ppt/notesSlides/notesSlide$i.xml" ContentType="$NOTES_CONTENT_TYPE"/>""")
            }
            append("</Types>")
        }
    }

    private fun contentTypesXml(slideCount: Int): String = mergeContentTypesXml(null, slideCount)

    private fun rootRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""

    private fun presentationXml(slideCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
        append("<p:sldIdLst>")
        for (i in 1..slideCount) {
            append("""<p:sldId id="${255 + i}" r:id="rId$i"/>""")
        }
        append("</p:sldIdLst>")
        append("""<p:sldSz cx="12192000" cy="6858000"/>""")
        append("""<p:notesSz cx="6858000" cy="9144000"/>""")
        append("</p:presentation>")
    }

    private fun presentationRelsXml(slideCount: Int): String = mergePresentationRelsXml(null, slideCount)

    private fun slideRelsXml(slideNum: Int) = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/notesSlide" Target="../notesSlides/notesSlide$slideNum.xml"/>
</Relationships>"""
}
