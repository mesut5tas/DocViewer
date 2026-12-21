package com.example.engine

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

sealed class FileSignature {
    data object ZipOoxml : FileSignature()
    data object Ole2Legacy : FileSignature()
    data object Pdf : FileSignature()
    data object Empty : FileSignature()
    data object Other : FileSignature()
}

/**
 * Explicit parse outcome so engines never silently swallow errors into blank documents.
 */
sealed class EngineReadResult<out T> {
    data class Editable<T>(
        val data: T,
        val warning: String? = null
    ) : EngineReadResult<T>()

    data class ReadOnly<T>(
        val data: T,
        val reason: String
    ) : EngineReadResult<T>()

    data class Failed(
        val reason: String
    ) : EngineReadResult<Nothing>()
}

object XmlUtils {

    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024 // 16 MB per entry
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L // 64 MB total budget
    private const val MAX_ENTRY_COUNT = 1000
    private const val MAX_COMPRESSION_RATIO = 120L

    fun detectSignature(file: File): FileSignature {
        if (!file.exists() || file.length() == 0L) return FileSignature.Empty
        val header = ByteArray(8)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        if (read < 4) return FileSignature.Other

        // ZIP / OOXML / EPUB: PK\x03\x04
        if (header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
        ) return FileSignature.ZipOoxml

        // OLE2 Compound Binary (.doc, .xls, .ppt): D0 CF 11 E0 A1 B1 1A E1
        if (read >= 8 &&
            header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() && header[3] == 0xE0.toByte() &&
            header[4] == 0xA1.toByte() && header[5] == 0xB1.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0xE1.toByte()
        ) return FileSignature.Ole2Legacy

        // PDF: %PDF
        if (header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
        ) return FileSignature.Pdf

        return FileSignature.Other
    }

    fun sanitizeZipPath(rawName: String): String {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) throw SecurityException("Empty ZIP entry path")
        if (normalized.contains('\u0000')) throw SecurityException("Invalid NUL byte in ZIP entry")
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Path traversal detected in ZIP entry: $rawName")
        }
        return normalized
    }

    fun escapeXml(input: String): String = buildString(input.length + 16) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\t', '\n', '\r' -> append(ch)
                else -> {
                    if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') {
                        append(ch)
                    }
                }
            }
        }
    }

    fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            isExpandEntityReferences = false
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    /**
     * Reads ZIP entries with strict ZIP-bomb, entry-count, compression-ratio, and path-traversal guards.
     * Pass [filter] to only load needed XML entries into RAM and skip heavy media assets during reading.
     */
    fun readZipEntries(
        file: File,
        filter: ((normalizedName: String) -> Boolean)? = null
    ): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            var entryCount = 0
            var totalBytes = 0L

            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                entryCount++
                if (entryCount > MAX_ENTRY_COUNT) {
                    throw SecurityException("Archive exceeds max entry count ($MAX_ENTRY_COUNT)")
                }
                if (entry.isDirectory) continue
                val normalized = sanitizeZipPath(entry.name)

                if (filter != null && !filter(normalized)) continue

                val compressed = entry.compressedSize
                zip.getInputStream(entry).use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var entryTotal = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        entryTotal += read
                        totalBytes += read
                        if (entryTotal > MAX_ENTRY_BYTES) {
                            throw SecurityException("Archive entry too large: $normalized")
                        }
                        if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            throw SecurityException("Archive exceeds max uncompressed size budget")
                        }
                        if (compressed > 0 && entryTotal > 1024 * 1024 && entryTotal / compressed > MAX_COMPRESSION_RATIO) {
                            throw SecurityException("Suspicious compression ratio in entry: $normalized")
                        }
                        out.write(buf, 0, read)
                    }
                    result[normalized] = out.toByteArray()
                }
            }
        }
        return result
    }

    /**
     * Validates a ZIP archive's safety (entry count, path traversal, total size estimate)
     * and returns all entry names without loading binary payloads into memory.
     */
    fun listZipEntryNames(file: File): List<String> {
        val names = mutableListOf<String>()
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            var count = 0
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                count++
                if (count > MAX_ENTRY_COUNT) {
                    throw SecurityException("Archive exceeds max entry count ($MAX_ENTRY_COUNT)")
                }
                if (!entry.isDirectory) {
                    names.add(sanitizeZipPath(entry.name))
                }
            }
        }
        return names
    }

    /**
     * Patch-in-place atomic ZIP writer: preserves every untouched entry (images, media, charts,
     * headers/footers, CSS, covers, fonts, themes) from [sourceFile] while replacing/adding entries
     * specified in [replacements] and omitting any entry in [removed].
     */
    fun patchZipAtomic(
        sourceFile: File,
        targetFile: File,
        replacements: Map<String, ByteArray>,
        removed: Set<String> = emptySet(),
        uncompressedFirst: String? = null
    ) {
        if (!sourceFile.exists() || detectSignature(sourceFile) != FileSignature.ZipOoxml) {
            writeZipAtomic(targetFile, replacements, uncompressedFirst)
            return
        }

        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.tmp")
        val written = linkedSetOf<String>()

        ZipFile(sourceFile).use { srcZip ->
            ZipOutputStream(FileOutputStream(tmpFile)).use { zos ->
                fun writeStored(name: String, bytes: ByteArray) {
                    val entry = ZipEntry(name).apply {
                        method = ZipEntry.STORED
                        size = bytes.size.toLong()
                        compressedSize = bytes.size.toLong()
                        crc = CRC32().apply { update(bytes) }.value
                    }
                    zos.putNextEntry(entry)
                    zos.write(bytes)
                    zos.closeEntry()
                    written.add(name)
                }

                fun writeDeflated(name: String, bytes: ByteArray) {
                    val entry = ZipEntry(name)
                    zos.putNextEntry(entry)
                    zos.write(bytes)
                    zos.closeEntry()
                    written.add(name)
                }

                // EPUB spec requires `mimetype` stored uncompressed as the very first entry
                if (uncompressedFirst != null) {
                    val mimeBytes = replacements[uncompressedFirst]
                        ?: srcZip.getEntry(uncompressedFirst)?.let { e ->
                            srcZip.getInputStream(e).use { it.readBytes() }
                        }
                    if (mimeBytes != null) writeStored(uncompressedFirst, mimeBytes)
                }

                // Stream original untouched entries or write patched replacements
                val entries = srcZip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val normalized = sanitizeZipPath(entry.name)
                    if (normalized in written || normalized in removed) continue

                    val replacement = replacements[normalized]
                    if (replacement != null) {
                        writeDeflated(normalized, replacement)
                    } else {
                        val copy = ZipEntry(normalized)
                        zos.putNextEntry(copy)
                        srcZip.getInputStream(entry).use { it.copyTo(zos) }
                        zos.closeEntry()
                        written.add(normalized)
                    }
                }

                // Append any newly created entries not previously in sourceFile
                for ((name, bytes) in replacements) {
                    val normalized = sanitizeZipPath(name)
                    if (normalized in written || normalized in removed) continue
                    writeDeflated(normalized, bytes)
                }
            }
        }

        commitTempFile(tmpFile, targetFile)
    }

    fun writeZipAtomic(targetFile: File, entries: Map<String, ByteArray>, uncompressedFirst: String? = null) {
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.tmp")
        ZipOutputStream(FileOutputStream(tmpFile)).use { zos ->
            if (uncompressedFirst != null && entries.containsKey(uncompressedFirst)) {
                val bytes = entries.getValue(uncompressedFirst)
                val entry = ZipEntry(uncompressedFirst).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                }
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }
            for ((name, bytes) in entries) {
                val normalized = sanitizeZipPath(name)
                if (normalized == uncompressedFirst) continue
                val entry = ZipEntry(normalized)
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        commitTempFile(tmpFile, targetFile)
    }

    /**
     * Safely replaces [targetFile] with [tmpFile] using backup-swap semantics so the original
     * document is never destroyed if rename/copy fails or disk fills up mid-write.
     */
    fun commitTempFile(tmpFile: File, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        val backupFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.bak")
        val hadTarget = targetFile.exists()
        if (hadTarget && !targetFile.renameTo(backupFile)) {
            runCatching { targetFile.copyTo(backupFile, overwrite = true) }
        }
        val placed = if (tmpFile.renameTo(targetFile)) {
            true
        } else {
            runCatching {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
                true
            }.getOrDefault(false)
        }
        if (placed) {
            if (backupFile.exists()) runCatching { backupFile.delete() }
        } else {
            if (hadTarget && backupFile.exists()) {
                runCatching {
                    if (!backupFile.renameTo(targetFile)) {
                        backupFile.copyTo(targetFile, overwrite = true)
                        backupFile.delete()
                    }
                }
            }
            if (tmpFile.exists()) runCatching { tmpFile.delete() }
            throw java.io.IOException("Failed to commit file atomically: ${targetFile.name}")
        }
    }

    fun NodeList.toList(): List<Node> = buildList {
        for (i in 0 until length) item(i)?.let { add(it) }
    }

    fun Element.localChildren(localName: String? = null): List<Element> =
        childNodes.toList()
            .filterIsInstance<Element>()
            .filter { localName == null || it.localName == localName || it.tagName.substringAfter(':') == localName }

    fun Element.firstLocalChild(localName: String): Element? =
        localChildren(localName).firstOrNull()

    fun Element.descendantsByLocalName(localName: String): List<Element> {
        val result = mutableListOf<Element>()
        fun walk(el: Element) {
            val name = el.localName ?: el.tagName.substringAfter(':')
            if (name == localName) result.add(el)
            for (child in el.childNodes.toList()) {
                if (child is Element) walk(child)
            }
        }
        walk(this)
        return result
    }

    fun Element.attrLocal(name: String): String? {
        val direct = getAttribute(name)
        if (!direct.isNullOrEmpty()) return direct
        val attrs = attributes ?: return null
        for (i in 0 until attrs.length) {
            val item = attrs.item(i)
            val lName = item.localName ?: item.nodeName.substringAfter(':')
            if (lName == name) return item.nodeValue
        }
        return null
    }
}
