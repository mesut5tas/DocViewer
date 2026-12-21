package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.NormalizedPoint
import com.example.data.model.PdfAnnotationModel
import com.example.data.model.PdfTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object PdfEngine {

    private val renderMutex = Mutex()

    fun serializePoints(points: List<NormalizedPoint>): String =
        points.joinToString(";") { "${it.x},${it.y}" }

    fun deserializePoints(serialized: String): List<NormalizedPoint> {
        if (serialized.isBlank()) return emptyList()
        return serialized.split(";").mapNotNull { pair ->
            val parts = pair.split(",")
            if (parts.size != 2) return@mapNotNull null
            val x = parts[0].toFloatOrNull() ?: return@mapNotNull null
            val y = parts[1].toFloatOrNull() ?: return@mapNotNull null
            NormalizedPoint(x, y)
        }
    }

    suspend fun readPageCountResult(file: File): EngineReadResult<Int> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            return@withContext EngineReadResult.Failed("PDF file does not exist or is empty.")
        }
        if (XmlUtils.detectSignature(file) != FileSignature.Pdf) {
            return@withContext EngineReadResult.Failed("File does not have a valid PDF header.")
        }
        renderMutex.withLock {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                val count = renderer.pageCount
                if (count <= 0) {
                    EngineReadResult.Failed("PDF contains no readable pages.")
                } else {
                    EngineReadResult.Editable(count)
                }
            } catch (_: SecurityException) {
                EngineReadResult.Failed("PDF is password-protected or encrypted.")
            } catch (e: Exception) {
                EngineReadResult.Failed(e.message ?: "Failed to open PDF document.")
            } finally {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }
    }

    suspend fun getPageCount(file: File): Int = when (val res = readPageCountResult(file)) {
        is EngineReadResult.Editable -> res.data
        is EngineReadResult.ReadOnly -> res.data
        is EngineReadResult.Failed -> 0
    }

    suspend fun renderPage(file: File, pageIndex: Int, targetWidthPx: Int = 1200): Bitmap? =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() == 0L) return@withContext null
            renderMutex.withLock {
                var pfd: ParcelFileDescriptor? = null
                var renderer: PdfRenderer? = null
                var page: PdfRenderer.Page? = null
                try {
                    pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    renderer = PdfRenderer(pfd)
                    if (pageIndex !in 0 until renderer.pageCount) return@withContext null
                    page = renderer.openPage(pageIndex)
                    val safeWidth = targetWidthPx.coerceIn(300, 2200)
                    val scale = safeWidth.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(safeWidth, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } catch (_: Exception) {
                    null
                } finally {
                    runCatching { page?.close() }
                    runCatching { renderer?.close() }
                    runCatching { pfd?.close() }
                }
            }
        }

    fun createTextPdf(
        outputFile: File,
        title: String,
        bodyText: String,
        pageWidth: Int = 595,
        pageHeight: Int = 842
    ) {
        outputFile.parentFile?.mkdirs()
        val nativeOk = runCatching {
            val margin = 48
            val contentWidth = pageWidth - margin * 2
            val doc = PdfDocument()

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F4C5C")
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D2426")
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B7280")
                textSize = 9f
            }

            val fullText = if (bodyText.isBlank()) " " else bodyText
            val layout = StaticLayout.Builder
                .obtain(fullText, 0, fullText.length, bodyPaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.25f)
                .build()

            val totalLines = layout.lineCount
            var currentLine = 0
            var pageNumber = 1

            while (currentLine < totalLines || pageNumber == 1) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var yCursor = margin.toFloat()
                if (pageNumber == 1 && title.isNotBlank()) {
                    val titleLayout = StaticLayout.Builder
                        .obtain(title, 0, title.length, titlePaint, contentWidth)
                        .build()
                    canvas.save()
                    canvas.translate(margin.toFloat(), yCursor)
                    titleLayout.draw(canvas)
                    canvas.restore()
                    yCursor += titleLayout.height + 10f
                    val rulePaint = Paint().apply {
                        color = Color.parseColor("#D98A36")
                        strokeWidth = 2f
                    }
                    canvas.drawLine(margin.toFloat(), yCursor, (pageWidth - margin).toFloat(), yCursor, rulePaint)
                    yCursor += 18f
                }

                val bottomLimit = pageHeight - margin - 24f
                val startTop = layout.getLineTop(currentLine)
                canvas.save()
                canvas.translate(margin.toFloat(), yCursor)
                val availableHeight = bottomLimit - yCursor
                var lastLineOnPage = currentLine
                while (lastLineOnPage < totalLines &&
                    (layout.getLineBottom(lastLineOnPage) - startTop) <= availableHeight
                ) {
                    lastLineOnPage++
                }
                if (lastLineOnPage == currentLine && currentLine < totalLines) {
                    lastLineOnPage++
                }
                canvas.clipRect(
                    0f,
                    0f,
                    contentWidth.toFloat(),
                    (layout.getLineBottom(lastLineOnPage - 1) - startTop).toFloat().coerceAtLeast(1f)
                )
                canvas.translate(0f, -startTop.toFloat())
                layout.draw(canvas)
                canvas.restore()

                val footer = "$pageNumber"
                canvas.drawText(footer, pageWidth / 2f - 4f, (pageHeight - 24).toFloat(), footerPaint)

                doc.finishPage(page)
                currentLine = lastLineOnPage
                pageNumber++
                if (currentLine >= totalLines) break
            }

            FileOutputStream(outputFile).use { doc.writeTo(it) }
            doc.close()
            outputFile.exists() && outputFile.length() > 0L
        }.getOrDefault(false)

        if (!nativeOk) {
            writeValidFallbackPdf(outputFile, title, bodyText, pageWidth, pageHeight)
        }
    }

    /**
     * Generates a standards-compliant multi-page PDF 1.4 document with proper xref table purely in Kotlin.
     */
    internal fun writeValidFallbackPdf(
        outputFile: File,
        title: String,
        bodyText: String,
        pageWidth: Int = 595,
        pageHeight: Int = 842
    ) {
        fun escPdf(s: String): String = buildString {
            for (ch in s) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '(' -> append("\\(")
                    ')' -> append("\\)")
                    in ' '..'~' -> append(ch)
                    'ğ' -> append('g'); 'Ğ' -> append('G')
                    'ü' -> append('u'); 'Ü' -> append('U')
                    'ş' -> append('s'); 'Ş' -> append('S')
                    'ı' -> append('i'); 'İ' -> append('I')
                    'ö' -> append('o'); 'Ö' -> append('O')
                    'ç' -> append('c'); 'Ç' -> append('C')
                    else -> append(' ')
                }
            }
        }

        val bodyLines = mutableListOf<String>()
        for (rawLine in bodyText.lines()) {
            if (rawLine.isBlank()) {
                bodyLines.add("")
            } else {
                rawLine.chunked(78).forEach { bodyLines.add(it) }
            }
        }

        val linesPerPageFirst = 42
        val linesPerPageNext = 46
        val pages = mutableListOf<List<String>>()
        if (bodyLines.isEmpty()) {
            pages.add(emptyList())
        } else {
            var idx = 0
            var first = true
            while (idx < bodyLines.size) {
                val takeCount = if (first) linesPerPageFirst else linesPerPageNext
                val end = (idx + takeCount).coerceAtMost(bodyLines.size)
                pages.add(bodyLines.subList(idx, end))
                idx = end
                first = false
            }
        }

        // Object layout: 1=Catalog, 2=Pages, 3=Font, then pairs (Page, ContentStream) per page
        val out = ByteArrayOutputStream()
        fun w(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        w("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        fun addObj(id: Int, body: String) {
            offsets.add(out.size())
            w("$id 0 obj\n$body\nendobj\n")
        }

        val pageObjIds = pages.indices.map { 4 + it * 2 }
        addObj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        addObj(2, "<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pages.size} >>")
        addObj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")

        pages.forEachIndexed { pageIdx, lines ->
            val pageObjId = 4 + pageIdx * 2
            val streamObjId = pageObjId + 1
            addObj(
                pageObjId,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidth $pageHeight] /Resources << /Font << /F1 3 0 R >> >> /Contents $streamObjId 0 R >>"
            )
            val stream = buildString {
                append("BT\n")
                if (pageIdx == 0 && title.isNotBlank()) {
                    append("/F1 18 Tf\n48 ${pageHeight - 64} Td\n")
                    append("(${escPdf(title)}) Tj\n")
                    append("/F1 11 Tf\n0 -28 Td\n15 TL\n")
                } else {
                    append("/F1 11 Tf\n48 ${pageHeight - 64} Td\n15 TL\n")
                }
                for (line in lines) {
                    append("(${escPdf(line)}) Tj T*\n")
                }
                append("ET\n")
                // Page footer number
                append("BT\n/F1 9 Tf\n${pageWidth / 2 - 4} 28 Td\n(${pageIdx + 1}) Tj\nET\n")
            }
            val streamBytes = stream.toByteArray(Charsets.US_ASCII)
            offsets.add(out.size())
            w("$streamObjId 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n")
            out.write(streamBytes)
            w("endstream\nendobj\n")
        }

        val xrefPos = out.size()
        w("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        for (off in offsets) w(String.format(Locale.US, "%010d 00000 n \n", off))
        w("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        outputFile.writeBytes(out.toByteArray())
    }

    suspend fun exportAnnotatedPdf(
        sourceFile: File,
        outputFile: File,
        annotations: List<PdfAnnotationModel>,
        onProgress: ((current: Int, total: Int) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val pageCount = getPageCount(sourceFile)
        if (pageCount <= 0) return@withContext false
        val byPage = annotations.groupBy { it.pageIndex }
        val doc = PdfDocument()
        try {
            for (i in 0 until pageCount) {
                currentCoroutineContext().ensureActive()
                onProgress?.invoke(i + 1, pageCount)
                val bmp = renderPage(sourceFile, i, targetWidthPx = 1190) ?: continue
                val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, i + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawBitmap(bmp, 0f, 0f, null)
                val pageAnns = byPage[i].orEmpty()
                for (ann in pageAnns) {
                    drawAnnotationOnCanvas(canvas, bmp.width.toFloat(), bmp.height.toFloat(), ann)
                }
                doc.finishPage(page)
                bmp.recycle()
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { doc.writeTo(it) }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun drawAnnotationOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        ann: PdfAnnotationModel
    ) {
        val pts = ann.points
        if (pts.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ann.colorArgb.toInt()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        when (ann.tool) {
            PdfTool.PEN, PdfTool.HIGHLIGHTER -> {
                if (pts.size < 2) return
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = ann.strokeWidth * (width / 400f)
                if (ann.tool == PdfTool.HIGHLIGHTER) paint.alpha = 95
                val path = Path()
                path.moveTo(pts.first().x * width, pts.first().y * height)
                for (p in pts.drop(1)) {
                    path.lineTo(p.x * width, p.y * height)
                }
                canvas.drawPath(path, paint)
            }
            PdfTool.RECT -> {
                if (pts.size < 2) return
                val a = pts.first()
                val b = pts.last()
                val rect = RectF(
                    minOf(a.x, b.x) * width,
                    minOf(a.y, b.y) * height,
                    maxOf(a.x, b.x) * width,
                    maxOf(a.y, b.y) * height
                )
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = ann.strokeWidth * (width / 400f)
                canvas.drawRect(rect, paint)
            }
            PdfTool.NOTE -> {
                val p = pts.first()
                val x = p.x * width
                val y = p.y * height
                val r = 18f * (width / 400f)
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#F59E0B")
                canvas.drawRoundRect(RectF(x - r, y - r, x + r, y + r), 8f, 8f, paint)
                if (ann.noteText.isNotBlank()) {
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.BLACK
                        textSize = 11f * (width / 400f)
                    }
                    val boxW = (width * 0.42f).toInt().coerceAtLeast(140)
                    val layout = StaticLayout.Builder
                        .obtain(ann.noteText, 0, ann.noteText.length, tp, boxW)
                        .build()
                    val bx = (x + r + 8f).coerceAtMost(width - boxW - 12f)
                    val by = (y - r).coerceAtMost(height - layout.height - 16f)
                    val bg = Paint().apply { color = Color.parseColor("#FEF3C7") }
                    canvas.drawRoundRect(
                        RectF(bx - 6f, by - 6f, bx + boxW + 6f, by + layout.height + 6f),
                        8f, 8f, bg
                    )
                    canvas.save()
                    canvas.translate(bx, by)
                    layout.draw(canvas)
                    canvas.restore()
                }
            }
            PdfTool.PAN -> {}
        }
    }
}
