package com.example.engine

import com.example.data.model.EpubBook
import com.example.data.model.EpubChapter
import com.example.engine.XmlUtils.attrLocal
import com.example.engine.XmlUtils.descendantsByLocalName
import com.example.engine.XmlUtils.firstLocalChild
import java.io.File

object EpubEngine {

    fun readResult(file: File): EngineReadResult<EpubBook> {
        return when (XmlUtils.detectSignature(file)) {
            FileSignature.Empty -> {
                EngineReadResult.Editable(
                    EpubBook(
                        title = file.nameWithoutExtension,
                        author = "",
                        chapters = listOf(EpubChapter(href = "OEBPS/ch1.xhtml", title = defaultChapterTitle("en", 1), text = ""))
                    )
                )
            }
            FileSignature.ZipOoxml -> {
                val entryNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to inspect EPUB archive.")
                }
                val entries = runCatching {
                    XmlUtils.readZipEntries(file) { name ->
                        name == "META-INF/container.xml" ||
                            name.endsWith(".opf", ignoreCase = true) ||
                            name.endsWith(".xhtml", ignoreCase = true) ||
                            name.endsWith(".html", ignoreCase = true) ||
                            name.endsWith(".htm", ignoreCase = true)
                    }
                }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to read EPUB archive.")
                }

                val book = runCatching { parseEpub(file, entries) }.getOrElse { err ->
                    return EngineReadResult.Failed(err.message ?: "Failed to parse EPUB chapters.")
                }
                val hasAssets = entryNames.any {
                    it.endsWith(".css", true) ||
                        it.endsWith(".jpg", true) ||
                        it.endsWith(".jpeg", true) ||
                        it.endsWith(".png", true) ||
                        it.endsWith(".svg", true) ||
                        it.endsWith(".ttf", true) ||
                        it.endsWith(".otf", true) ||
                        it.endsWith(".woff", true)
                }
                val warning = if (hasAssets) {
                    "Covers, images, CSS, and fonts will be preserved on save."
                } else null
                EngineReadResult.Editable(book, warning)
            }
            else -> EngineReadResult.Failed("File is not a valid EPUB archive.")
        }
    }

    fun read(file: File): EpubBook = when (val res = readResult(file)) {
        is EngineReadResult.Editable -> res.data
        is EngineReadResult.ReadOnly -> res.data
        is EngineReadResult.Failed -> EpubBook(
            title = file.nameWithoutExtension,
            author = "",
            chapters = listOf(EpubChapter(href = "OEBPS/ch1.xhtml", title = defaultChapterTitle("en", 1), text = ""))
        )
    }

    private fun parseEpub(file: File, entries: Map<String, ByteArray>): EpubBook {
        val containerBytes = entries["META-INF/container.xml"]
        val opfPath = containerBytes?.let { bytes ->
            runCatching {
                val dom = XmlUtils.parseXml(bytes)
                dom.documentElement.descendantsByLocalName("rootfile")
                    .firstOrNull()?.attrLocal("full-path")
            }.getOrNull()
        } ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }

        var bookTitle = file.nameWithoutExtension
        var author = ""
        var lang = "tr"
        val chapters = mutableListOf<EpubChapter>()

        if (opfPath != null && entries.containsKey(opfPath)) {
            val baseDir = opfPath.substringBeforeLast('/', "")
            val opfDom = runCatching { XmlUtils.parseXml(entries.getValue(opfPath)) }.getOrNull()
            if (opfDom != null) {
                val meta = opfDom.documentElement.firstLocalChild("metadata")
                meta?.descendantsByLocalName("title")?.firstOrNull()?.textContent?.trim()
                    ?.takeIf { it.isNotEmpty() }?.let { bookTitle = it }
                meta?.descendantsByLocalName("creator")?.firstOrNull()?.textContent?.trim()
                    ?.takeIf { it.isNotEmpty() }?.let { author = it }
                meta?.descendantsByLocalName("language")?.firstOrNull()?.textContent?.trim()
                    ?.takeIf { it.isNotEmpty() }?.let { lang = it }

                val manifest = linkedMapOf<String, String>()
                opfDom.documentElement.firstLocalChild("manifest")?.descendantsByLocalName("item")
                    ?.forEach { item ->
                        val id = item.attrLocal("id") ?: return@forEach
                        val href = item.attrLocal("href") ?: return@forEach
                        val mediaType = item.attrLocal("media-type").orEmpty()
                        val props = item.attrLocal("properties").orEmpty()
                        if (props.contains("nav", ignoreCase = true)) return@forEach
                        if (mediaType.contains("html", ignoreCase = true) ||
                            href.endsWith(".xhtml", true) ||
                            href.endsWith(".html", true) ||
                            href.endsWith(".htm", true)
                        ) {
                            manifest[id] = resolvePath(baseDir, href)
                        }
                    }

                val spineIds = opfDom.documentElement.firstLocalChild("spine")
                    ?.descendantsByLocalName("itemref")
                    ?.mapNotNull { it.attrLocal("idref") }
                    .orEmpty()

                val orderedPaths = spineIds.mapNotNull { manifest[it] }.ifEmpty { manifest.values.toList() }
                orderedPaths.forEachIndexed { idx, path ->
                    val bytes = entries[path] ?: return@forEachIndexed
                    val (title, text) = extractChapterText(bytes.toString(Charsets.UTF_8), idx + 1, lang)
                    if (text.isNotBlank()) {
                        chapters.add(EpubChapter(href = path, title = title, text = text))
                    }
                }
            }
        }

        if (chapters.isEmpty()) {
            val htmlPaths = entries.keys
                .filter { it.endsWith(".xhtml", true) || it.endsWith(".html", true) || it.endsWith(".htm", true) }
                .sorted()
            htmlPaths.forEachIndexed { idx, path ->
                val (title, text) = extractChapterText(entries.getValue(path).toString(Charsets.UTF_8), idx + 1, lang)
                if (text.isNotBlank()) {
                    chapters.add(EpubChapter(href = path, title = title, text = text))
                }
            }
        }

        if (chapters.isEmpty()) {
            chapters.add(EpubChapter(href = "OEBPS/ch1.xhtml", title = bookTitle, text = ""))
        }

        return EpubBook(
            title = bookTitle,
            author = author,
            language = lang,
            chapters = chapters
        )
    }

    private fun resolvePath(baseDir: String, href: String): String {
        val cleanHref = href.substringBefore('#').replace('\\', '/').trimStart('/')
        return if (baseDir.isEmpty()) cleanHref else "$baseDir/$cleanHref"
    }

    private fun defaultChapterTitle(language: String, number: Int): String =
        if (language.startsWith("tr", ignoreCase = true)) "Bölüm $number" else "Chapter $number"

    private fun defaultTocTitle(language: String): String =
        if (language.startsWith("tr", ignoreCase = true)) "İçindekiler" else "Contents"

    private fun extractChapterText(html: String, chapterNumber: Int, lang: String): Pair<String, String> {
        var cleaned = html
            .replace(Regex("(?is)<script.*?</script>"), "")
            .replace(Regex("(?is)<style.*?</style>"), "")
            .replace(Regex("(?is)<head.*?</head>"), "")

        val headingMatch = Regex("(?is)<h[1-3][^>]*>(.*?)</h[1-3]>").find(cleaned)
        val rawTitle = headingMatch?.groupValues?.get(1)?.let { stripTags(decodeEntities(it)).trim() }
        val title = if (!rawTitle.isNullOrBlank()) rawTitle.take(80) else defaultChapterTitle(lang, chapterNumber)

        cleaned = cleaned
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h[1-6]|li|blockquote|tr)>"), "\n\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ")

        val plain = decodeEntities(stripTags(cleaned))
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("[ \\t]+\n"), "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

        return title to plain
    }

    private fun stripTags(s: String): String = s.replace(Regex("<[^>]+>"), "")

    private fun decodeEntities(s: String): String = s
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&mdash;", "—")
        .replace("&ndash;", "–")
        .replace("&hellip;", "…")
        .replace("&ldquo;", "“")
        .replace("&rdquo;", "”")
        .replace("&lsquo;", "‘")
        .replace("&rsquo;", "’")
        .replace(Regex("&#(\\d+);")) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }

    fun write(file: File, book: EpubBook) {
        val chapters = book.chapters.ifEmpty {
            listOf(EpubChapter(href = "OEBPS/ch1.xhtml", title = book.title, text = ""))
        }
        val lang = book.language.ifBlank { "en" }

        if (file.exists() && XmlUtils.detectSignature(file) == FileSignature.ZipOoxml) {
            val existingNames = runCatching { XmlUtils.listZipEntryNames(file) }.getOrDefault(emptyList())
            val existingHtml = runCatching {
                XmlUtils.readZipEntries(file) { name ->
                    name == "META-INF/container.xml" ||
                        name.endsWith(".opf", true) ||
                        chapters.any { it.href == name }
                }
            }.getOrDefault(emptyMap())

            val replacements = linkedMapOf<String, ByteArray>()
            if ("mimetype" !in existingNames) {
                replacements["mimetype"] = "application/epub+zip".toByteArray(Charsets.US_ASCII)
            }

            // Locate existing OPF path and base directory so new chapters land in the right folder
            val opfPath = existingHtml["META-INF/container.xml"]?.let { bytes ->
                runCatching {
                    XmlUtils.parseXml(bytes).documentElement
                        .descendantsByLocalName("rootfile").firstOrNull()?.attrLocal("full-path")
                }.getOrNull()
            } ?: existingNames.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
            val opfBaseDir = opfPath?.substringBeforeLast('/', "") ?: "OEBPS"

            // Update metadata in existing OPF without dropping manifest/cover/CSS/NCX entries
            if (opfPath != null && existingHtml.containsKey(opfPath)) {
                val origOpf = existingHtml.getValue(opfPath).toString(Charsets.UTF_8)
                val patchedOpf = origOpf
                    .replace(Regex("(?is)(<dc:title[^>]*>)(.*?)(</dc:title>)")) { m ->
                        "${m.groupValues[1]}${XmlUtils.escapeXml(book.title)}${m.groupValues[3]}"
                    }
                    .replace(Regex("(?is)(<dc:creator[^>]*>)(.*?)(</dc:creator>)")) { m ->
                        "${m.groupValues[1]}${XmlUtils.escapeXml(book.author.ifBlank { "FolioDesk" })}${m.groupValues[3]}"
                    }
                    .replace(Regex("(?is)(<dc:language[^>]*>)(.*?)(</dc:language>)")) { m ->
                        "${m.groupValues[1]}${XmlUtils.escapeXml(lang)}${m.groupValues[3]}"
                    }
                replacements[opfPath] = patchedOpf.toByteArray(Charsets.UTF_8)
            }

            // Patch each chapter at its original href (preserving original <head>/stylesheet links)
            chapters.forEachIndexed { idx, ch ->
                val rawHref = ch.href.ifBlank {
                    if (opfBaseDir.isEmpty()) "ch${idx + 1}.xhtml" else "$opfBaseDir/ch${idx + 1}.xhtml"
                }
                val safeHref = runCatching { XmlUtils.sanitizeZipPath(rawHref) }
                    .getOrDefault("OEBPS/ch${idx + 1}.xhtml")
                val paragraphs = buildChapterParagraphsHtml(ch.text)
                val existingChapter = existingHtml[safeHref]?.toString(Charsets.UTF_8)
                val bodyRegex = Regex("(?is)(<body[^>]*>)(.*?)(</body>)")
                val newChapterHtml = if (existingChapter != null && bodyRegex.containsMatchIn(existingChapter)) {
                    existingChapter.replace(bodyRegex) { m ->
                        "${m.groupValues[1]}\n<h1>${XmlUtils.escapeXml(ch.title)}</h1>\n$paragraphs\n${m.groupValues[3]}"
                    }
                } else {
                    buildChapterXhtml(ch.title, paragraphs)
                }
                replacements[safeHref] = newChapterHtml.toByteArray(Charsets.UTF_8)
            }

            XmlUtils.patchZipAtomic(
                sourceFile = file,
                targetFile = file,
                replacements = replacements,
                uncompressedFirst = "mimetype"
            )
            return
        }

        val entries = linkedMapOf<String, ByteArray>()
        entries["mimetype"] = "application/epub+zip".toByteArray(Charsets.US_ASCII)
        entries["META-INF/container.xml"] = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>""".toByteArray(Charsets.UTF_8)

        val manifestItems = buildString {
            append("""<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>""")
            chapters.forEachIndexed { i, _ ->
                val num = i + 1
                append("""<item id="ch$num" href="ch$num.xhtml" media-type="application/xhtml+xml"/>""")
            }
        }
        val spineItems = chapters.indices.joinToString("\n") { i ->
            """<itemref idref="ch${i + 1}"/>"""
        }

        entries["OEBPS/content.opf"] = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" unique-identifier="bookid" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="bookid">urn:uuid:${java.util.UUID.randomUUID()}</dc:identifier>
    <dc:title>${XmlUtils.escapeXml(book.title)}</dc:title>
    <dc:creator>${XmlUtils.escapeXml(book.author.ifBlank { "FolioDesk" })}</dc:creator>
    <dc:language>${XmlUtils.escapeXml(lang)}</dc:language>
  </metadata>
  <manifest>$manifestItems</manifest>
  <spine>$spineItems</spine>
</package>""".toByteArray(Charsets.UTF_8)

        val navLinks = chapters.mapIndexed { i, ch ->
            """<li><a href="ch${i + 1}.xhtml">${XmlUtils.escapeXml(ch.title)}</a></li>"""
        }.joinToString("\n")

        entries["OEBPS/nav.xhtml"] = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>${XmlUtils.escapeXml(book.title)}</title></head>
<body><nav epub:type="toc"><h1>${XmlUtils.escapeXml(defaultTocTitle(lang))}</h1><ol>$navLinks</ol></nav></body>
</html>""".toByteArray(Charsets.UTF_8)

        chapters.forEachIndexed { i, ch ->
            entries["OEBPS/ch${i + 1}.xhtml"] = buildChapterXhtml(
                ch.title,
                buildChapterParagraphsHtml(ch.text)
            ).toByteArray(Charsets.UTF_8)
        }

        XmlUtils.writeZipAtomic(file, entries, uncompressedFirst = "mimetype")
    }

    private fun buildChapterParagraphsHtml(text: String): String =
        text.split(Regex("\n\\s*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n") { p ->
                "<p>${XmlUtils.escapeXml(p).replace("\n", "<br/>")}</p>"
            }

    private fun buildChapterXhtml(title: String, paragraphsHtml: String): String =
        """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>${XmlUtils.escapeXml(title)}</title></head>
<body>
<h1>${XmlUtils.escapeXml(title)}</h1>
$paragraphsHtml
</body>
</html>"""
}
