package com.example.ui.editors

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.example.data.model.NormalizedPoint
import com.example.data.model.PdfAnnotationModel
import com.example.data.model.PdfTool
import com.example.engine.PdfEngine
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.LocalFolioTokens
import com.example.ui.theme.ReadingThemeMode
import java.io.File
import kotlin.math.max
import kotlin.math.min

private val InkColors = listOf(
    0xFFDC2626L, // Red
    0xFF0F4C5CL, // Petrol
    0xFF2563EBL, // Blue
    0xFF059669L, // Green
    0xFFF59E0BL, // Amber
    0xFF111827L  // Ink Black
)

@Composable
fun PdfEditorScreen(
    documentId: Long,
    file: File,
    pageCount: Int,
    initialPage: Int,
    invertInDark: Boolean,
    annotations: List<PdfAnnotationModel>,
    onAddAnnotation: (PdfAnnotationModel) -> Unit,
    onDeleteAnnotation: (Long) -> Unit,
    onClearPage: (Int) -> Unit,
    onPageChanged: (page: Int, total: Int) -> Unit,
    onExportAnnotated: () -> Unit
) {
    val s = LocalAppStrings.current
    val tokens = LocalFolioTokens.current

    if (pageCount <= 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.readerBackground),
            contentAlignment = Alignment.Center
        ) {
            Text(s.errorOpeningDocument, color = tokens.readerText)
        }
        return
    }

    var currentPage by remember { mutableIntStateOf(initialPage.coerceIn(0, pageCount - 1)) }
    var activeTool by remember { mutableStateOf(PdfTool.PAN) }
    var activeColor by remember { mutableStateOf(InkColors[0]) }
    var strokeWidth by remember { mutableFloatStateOf(4f) }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var renderedWidthPx by remember { mutableIntStateOf(0) }
    var isRendering by remember { mutableStateOf(true) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val draftPoints = remember { mutableStateListOf<NormalizedPoint>() }
    val redoAnnotations = remember { mutableStateListOf<PdfAnnotationModel>() }

    var pendingNotePoint by remember { mutableStateOf<NormalizedPoint?>(null) }
    var viewingNote by remember { mutableStateOf<PdfAnnotationModel?>(null) }

    // Zoom & pan with boundary clamping
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        if (activeTool == PdfTool.PAN) {
            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
            scale = nextScale
            if (nextScale > 1.01f) {
                val maxX = ((nextScale - 1f) * canvasSize.width) / 2f
                val maxY = ((nextScale - 1f) * canvasSize.height) / 2f
                val nextOffset = offset + panChange
                offset = Offset(
                    x = nextOffset.x.coerceIn(-maxX, maxX),
                    y = nextOffset.y.coerceIn(-maxY, maxY)
                )
            } else {
                offset = Offset.Zero
            }
        }
    }

    LaunchedEffect(currentPage, file.absolutePath) {
        isRendering = true
        scale = 1f
        offset = Offset.Zero
        redoAnnotations.clear()
        val rendered = PdfEngine.renderPage(file, currentPage, targetWidthPx = 1200)
        bitmap = rendered
        renderedWidthPx = if (rendered != null) 1200 else 0
        isRendering = false
        onPageChanged(currentPage, pageCount)
    }

    val needsHighRes = scale > 1.5f
    LaunchedEffect(needsHighRes, currentPage, file.absolutePath) {
        if (needsHighRes && renderedWidthPx < 2000 && !isRendering) {
            val sharp = PdfEngine.renderPage(file, currentPage, targetWidthPx = 2000)
            if (sharp != null) {
                bitmap = sharp
                renderedWidthPx = 2000
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            bitmap = null
        }
    }

    val pageFilter = remember(tokens.mode, invertInDark) {
        when {
            tokens.mode.isDark && invertInDark -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.88f, 0f, 0f, 0f, 232f,
                        0f, -0.88f, 0f, 0f, 236f,
                        0f, 0f, -0.86f, 0f, 238f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            tokens.mode == ReadingThemeMode.SEPIA -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.96f, 0f, 0f, 0f, 8f,
                        0f, 0.90f, 0f, 0f, 2f,
                        0f, 0f, 0.78f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            else -> null
        }
    }

    val pageAnnotations = remember(annotations, currentPage) {
        annotations.filter { it.pageIndex == currentPage }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.readerBackground)
    ) {
        // Annotation Tool Bar
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val tools = listOf(
                    Triple(PdfTool.PAN, Icons.Rounded.PanTool, s.pdfToolPan),
                    Triple(PdfTool.PEN, Icons.Rounded.Brush, s.pdfToolPen),
                    Triple(PdfTool.HIGHLIGHTER, Icons.Rounded.Highlight, s.pdfToolHighlighter),
                    Triple(PdfTool.RECT, Icons.Rounded.CropSquare, s.pdfToolRect),
                    Triple(PdfTool.NOTE, Icons.AutoMirrored.Rounded.StickyNote2, s.pdfToolNote)
                )
                for ((tool, icon, label) in tools) {
                    FilterChip(
                        selected = activeTool == tool,
                        onClick = { activeTool = tool },
                        leadingIcon = { Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp)) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("pdf_tool_${tool.name.lowercase()}")
                    )
                }
                IconButton(
                    enabled = pageAnnotations.isNotEmpty(),
                    onClick = {
                        pageAnnotations.lastOrNull()?.let { removed ->
                            redoAnnotations.add(removed)
                            onDeleteAnnotation(removed.id)
                        }
                    },
                    modifier = Modifier.testTag("pdf_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = s.undo)
                }
                IconButton(
                    enabled = redoAnnotations.isNotEmpty(),
                    onClick = {
                        val restored = redoAnnotations.removeLastOrNull() ?: return@IconButton
                        onAddAnnotation(restored.copy(id = 0))
                    },
                    modifier = Modifier.testTag("pdf_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = s.redo)
                }
                IconButton(
                    enabled = pageAnnotations.isNotEmpty(),
                    onClick = {
                        redoAnnotations.clear()
                        onClearPage(currentPage)
                    }
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = s.pdfClearPage)
                }
                IconButton(onClick = onExportAnnotated) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = s.pdfExportAnnotated,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Ink Colors & Stroke Width Strip (visible for drawing tools)
        if (activeTool == PdfTool.PEN || activeTool == PdfTool.HIGHLIGHTER || activeTool == PdfTool.RECT) {
            Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    InkColors.forEach { argb ->
                        val selected = argb == activeColor
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { activeColor = argb },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else tokens.readerDivider,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                    Slider(
                        value = strokeWidth,
                        onValueChange = { strokeWidth = it },
                        valueRange = 2f..14f,
                        modifier = Modifier.width(120.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = tokens.readerDivider)

        // PDF Page Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isRendering || bitmap == null) {
                CircularProgressIndicator()
            } else {
                val bmp = bitmap!!
                val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                        .then(if (activeTool == PdfTool.PAN) Modifier.transformable(transformState) else Modifier)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, tokens.readerDivider, RoundedCornerShape(8.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(activeTool, currentPage, pageAnnotations, canvasSize) {
                            if (activeTool == PdfTool.NOTE || activeTool == PdfTool.PAN) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (activeTool == PdfTool.PAN) {
                                            if (scale > 1.05f) {
                                                scale = 1f
                                                offset = Offset.Zero
                                            } else {
                                                scale = 2f
                                            }
                                        }
                                    },
                                    onTap = { tapOffset ->
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        val nx = (tapOffset.x / w).coerceIn(0f, 1f)
                                        val ny = (tapOffset.y / h).coerceIn(0f, 1f)
                                        val hitNote = pageAnnotations.firstOrNull { ann ->
                                            ann.tool == PdfTool.NOTE && ann.points.firstOrNull()?.let { p ->
                                                val dx = (p.x - nx) * w
                                                val dy = (p.y - ny) * h
                                                (dx * dx + dy * dy) < (36f * 36f)
                                            } == true
                                        }
                                        if (hitNote != null) {
                                            viewingNote = hitNote
                                        } else if (activeTool == PdfTool.NOTE) {
                                            pendingNotePoint = NormalizedPoint(nx, ny)
                                        }
                                    }
                                )
                            }
                        }
                        .pointerInput(activeTool, currentPage, activeColor, strokeWidth, canvasSize) {
                            if (activeTool == PdfTool.PEN || activeTool == PdfTool.HIGHLIGHTER || activeTool == PdfTool.RECT) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        draftPoints.clear()
                                        draftPoints.add(
                                            NormalizedPoint(
                                                (start.x / w).coerceIn(0f, 1f),
                                                (start.y / h).coerceIn(0f, 1f)
                                            )
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        val pt = NormalizedPoint(
                                            (change.position.x / w).coerceIn(0f, 1f),
                                            (change.position.y / h).coerceIn(0f, 1f)
                                        )
                                        if (activeTool == PdfTool.RECT && draftPoints.size >= 2) {
                                            draftPoints[draftPoints.lastIndex] = pt
                                        } else {
                                            draftPoints.add(pt)
                                        }
                                    },
                                    onDragEnd = {
                                        if (draftPoints.size >= 2) {
                                            val effWidth = if (activeTool == PdfTool.HIGHLIGHTER) strokeWidth * 3.5f else strokeWidth
                                            redoAnnotations.clear()
                                            onAddAnnotation(
                                                PdfAnnotationModel(
                                                    documentId = documentId,
                                                    pageIndex = currentPage,
                                                    tool = activeTool,
                                                    colorArgb = activeColor,
                                                    strokeWidth = effWidth,
                                                    points = draftPoints.toList()
                                                )
                                            )
                                        }
                                        draftPoints.clear()
                                    },
                                    onDragCancel = { draftPoints.clear() }
                                )
                            }
                        }
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = s.pageLabel(currentPage + 1, pageCount),
                        colorFilter = pageFilter,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                    val invertDarkInk = tokens.mode.isDark && invertInDark
                    // Annotation Overlay Canvas
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (ann in pageAnnotations) {
                            drawPdfAnnotation(ann, size, invertDarkInk)
                        }
                        if (draftPoints.size >= 2) {
                            val effWidth = if (activeTool == PdfTool.HIGHLIGHTER) strokeWidth * 3.5f else strokeWidth
                            drawPdfAnnotation(
                                PdfAnnotationModel(
                                    documentId = documentId,
                                    pageIndex = currentPage,
                                    tool = activeTool,
                                    colorArgb = activeColor,
                                    strokeWidth = effWidth,
                                    points = draftPoints.toList()
                                ),
                                size,
                                invertDarkInk
                            )
                        }
                    }
                    // Render sticky note pins as tappable icons with 48dp minimum touch targets
                    val notePinBg = MaterialTheme.colorScheme.tertiary
                    val notePinFg = MaterialTheme.colorScheme.onTertiary
                    pageAnnotations.filter { it.tool == PdfTool.NOTE }.forEach { note ->
                        val p = note.points.firstOrNull() ?: return@forEach
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val halfTargetPx = with(density) { 24.dp.toPx() }
                        val xPx = (p.x * canvasSize.width - halfTargetPx).coerceAtLeast(0f).roundToInt()
                        val yPx = (p.y * canvasSize.height - halfTargetPx).coerceAtLeast(0f).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(xPx, yPx) }
                                .minimumInteractiveComponentSize()
                                .clickable { viewingNote = note },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(notePinBg)
                                    .border(1.5.dp, Color.White, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.StickyNote2,
                                    contentDescription = note.noteText,
                                    tint = notePinFg,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Page Navigator
        HorizontalDivider(color = tokens.readerDivider)
        Surface(color = tokens.readerSurface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    enabled = currentPage > 0,
                    onClick = { currentPage-- }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous")
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = s.pageLabel(currentPage + 1, pageCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.readerText
                    )
                    if (pageCount > 1) {
                        Slider(
                            value = currentPage.toFloat(),
                            onValueChange = { currentPage = it.toInt().coerceIn(0, pageCount - 1) },
                            valueRange = 0f..(pageCount - 1).toFloat(),
                            steps = (pageCount - 2).coerceAtLeast(0),
                            modifier = Modifier.height(22.dp)
                        )
                    }
                }
                IconButton(
                    enabled = currentPage < pageCount - 1,
                    onClick = { currentPage++ }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next")
                }
            }
        }
    }

    pendingNotePoint?.let { pt ->
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingNotePoint = null },
            title = { Text(s.pdfAddNoteTitle) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(s.pdfNoteHint) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = text.isNotBlank(),
                    onClick = {
                        onAddAnnotation(
                            PdfAnnotationModel(
                                documentId = documentId,
                                pageIndex = currentPage,
                                tool = PdfTool.NOTE,
                                colorArgb = 0xFFF59E0B,
                                strokeWidth = 1f,
                                points = listOf(pt),
                                noteText = text.trim()
                            )
                        )
                        pendingNotePoint = null
                    }
                ) { Text(s.add) }
            },
            dismissButton = {
                TextButton(onClick = { pendingNotePoint = null }) { Text(s.cancel) }
            }
        )
    }

    viewingNote?.let { note ->
        AlertDialog(
            onDismissRequest = { viewingNote = null },
            title = { Text(s.pdfAddNoteTitle) },
            text = { Text(note.noteText) },
            confirmButton = {
                Button(onClick = { viewingNote = null }) { Text(s.close) }
            },
            dismissButton = {
                TextButton(onClick = {
                    onDeleteAnnotation(note.id)
                    viewingNote = null
                }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
            }
        )
    }
}

private fun isVeryDarkInk(argb: Long): Boolean {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
    return lum < 0.14f
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPdfAnnotation(
    ann: PdfAnnotationModel,
    canvasSize: Size,
    invertDarkInk: Boolean = false
) {
    val pts = ann.points
    if (pts.isEmpty()) return
    val baseColor = if (invertDarkInk && isVeryDarkInk(ann.colorArgb)) {
        Color(0xFFE5E7EB)
    } else {
        Color(ann.colorArgb)
    }
    val scaleFactor = canvasSize.width / 400f
    when (ann.tool) {
        PdfTool.PEN, PdfTool.HIGHLIGHTER -> {
            if (pts.size < 2) return
            val path = Path().apply {
                moveTo(pts.first().x * canvasSize.width, pts.first().y * canvasSize.height)
                for (p in pts.drop(1)) {
                    lineTo(p.x * canvasSize.width, p.y * canvasSize.height)
                }
            }
            drawPath(
                path = path,
                color = if (ann.tool == PdfTool.HIGHLIGHTER) baseColor.copy(alpha = 0.36f) else baseColor,
                style = Stroke(
                    width = ann.strokeWidth * scaleFactor,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        PdfTool.RECT -> {
            if (pts.size < 2) return
            val a = pts.first()
            val b = pts.last()
            val left = min(a.x, b.x) * canvasSize.width
            val top = min(a.y, b.y) * canvasSize.height
            val w = max(a.x, b.x) * canvasSize.width - left
            val h = max(a.y, b.y) * canvasSize.height - top
            drawRect(
                color = baseColor,
                topLeft = Offset(left, top),
                size = Size(w, h),
                style = Stroke(width = ann.strokeWidth * scaleFactor)
            )
        }
        else -> {}
    }
}
