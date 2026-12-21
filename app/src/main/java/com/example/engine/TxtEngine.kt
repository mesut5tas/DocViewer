package com.example.engine

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TxtEngine {

    const val MAX_TEXT_FILE_BYTES: Long = 10L * 1024L * 1024L // 10 MB safety guard
    const val ERROR_FILE_TOO_LARGE: String = "FILE_TOO_LARGE"

    /**
     * Reads text file detecting UTF-8 BOM, valid UTF-8, or Turkish Windows-1254/ISO-8859-9 fallback.
     * Returns Pair(content, encodingLabel).
     */
    fun readWithEncoding(file: File): Pair<String, String> {
        if (!file.exists()) return "" to "UTF-8"
        if (file.length() > MAX_TEXT_FILE_BYTES) {
            throw IllegalStateException(ERROR_FILE_TOO_LARGE)
        }
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return "" to "UTF-8"

        // UTF-8 BOM
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to "UTF-8 BOM"
        }
        // UTF-16 LE BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to "UTF-16LE"
        }
        // Try strict UTF-8
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        runCatching {
            return utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString() to "UTF-8"
        }
        // Fallback to Turkish legacy encoding (Windows-1254 / ISO-8859-9)
        val win1254 = runCatching { Charset.forName("windows-1254") }.getOrNull()
        if (win1254 != null) {
            return String(bytes, win1254) to "Windows-1254"
        }
        return String(bytes, Charsets.ISO_8859_1) to "ISO-8859-1"
    }

    fun write(file: File, content: String) {
        file.parentFile?.mkdirs()
        val tmpFile = File(file.parentFile, "${file.name}.${System.nanoTime()}.tmp")
        tmpFile.writeText(content, Charsets.UTF_8)
        XmlUtils.commitTempFile(tmpFile, file)
    }
}
