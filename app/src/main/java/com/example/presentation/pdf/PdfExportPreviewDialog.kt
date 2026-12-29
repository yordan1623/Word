package com.example.presentation.pdf

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.pdf.DocumentPdfExporter
import com.example.data.pdf.GeneratedPdfResult
import com.example.data.pdf.PdfExportOptions
import com.example.data.pdf.PdfMarginOption
import com.example.domain.model.DocumentModel
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.presentation.responsive.ResponsiveLayoutMetrics
import com.example.ui.theme.RibbonBorder
import com.example.ui.theme.RibbonSurface
import com.example.ui.theme.WordBlueOnPrimary
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WorkspaceCanvasDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PdfExportPreviewDialog(
    document: DocumentModel,
    onSelectPageSize: (PageSizePreset) -> Unit,
    onSelectOrientation: (PageOrientation) -> Unit,
    onExportMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pdfOptionsSaver = remember {
        listSaver<PdfExportOptions, Any>(
            save = { opt ->
                listOf(
                    opt.marginOption.name,
                    opt.showHeader,
                    opt.headerText,
                    opt.showFooter,
                    opt.footerText,
                    opt.showPageNumbers,
                    opt.includePageBackground
                )
            },
            restore = { saved ->
                PdfExportOptions(
                    marginOption = runCatching { PdfMarginOption.valueOf(saved[0] as String) }
                        .getOrDefault(PdfMarginOption.NORMAL),
                    showHeader = saved[1] as Boolean,
                    headerText = saved[2] as String,
                    showFooter = saved[3] as Boolean,
                    footerText = saved[4] as String,
                    showPageNumbers = saved[5] as Boolean,
                    includePageBackground = saved[6] as Boolean
                )
            }
        )
    }

    var options by rememberSaveable(document.id, stateSaver = pdfOptionsSaver) {
        mutableStateOf(
            PdfExportOptions(
                headerText = document.title.removeSuffix(".docx"),
                footerText = "WordStudio · ${document.language}"
            )
        )
    }

    var isGenerating by remember { mutableStateOf(true) }
    var generatedResult by remember { mutableStateOf<GeneratedPdfResult?>(null) }
    var previewBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Cleanly recycle preview bitmaps when leaving the Print Preview dialog
    DisposableEffect(Unit) {
        onDispose {
            previewBitmaps.forEach { bmp -> if (!bmp.isRecycled) bmp.recycle() }
        }
    }

    // Regenerate real PDF & render live PdfRenderer bitmaps whenever customization options change
    LaunchedEffect(document, options) {
        isGenerating = true
        errorText = null
        delay(220L)
        runCatching {
            val result = DocumentPdfExporter.generatePdf(context, document, options)
            val bitmaps = DocumentPdfExporter.renderPreviewBitmaps(result.file, targetWidthPx = 860)
            result to bitmaps
        }.onSuccess { (result, newBitmaps) ->
            val oldBitmaps = previewBitmaps
            generatedResult = result
            previewBitmaps = newBitmaps
            oldBitmaps.forEach { bmp -> if (!bmp.isRecycled) bmp.recycle() }
            isGenerating = false
        }.onFailure { err ->
            errorText = err.localizedMessage ?: "No se pudo generar la vista previa PDF"
            isGenerating = false
        }
    }

    // Zero-permission Storage Access Framework PDF save launcher
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val pdfFile = generatedResult?.file ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            scope.launch {
                val ok = DocumentPdfExporter.copyPdfToUri(context, pdfFile, destUri)
                onExportMessage(
                    if (ok) "PDF guardado correctamente"
                    else "No se pudo guardar el archivo PDF"
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 18.dp)
                .testTag("pdf_export_preview_dialog"),
            shape = RoundedCornerShape(14.dp),
            color = RibbonSurface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Classic Word Royal-Blue Modal Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WordBluePrimary)
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = WordBlueOnPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Vista previa e impresión PDF",
                                color = WordBlueOnPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaText = generatedResult?.let { res ->
                                val kb = (res.fileSizeBytes / 1024L).coerceAtLeast(1L)
                                "${res.pageCount} pág. · $kb KB · ${document.pageSetup.pageSize.labelEs} · ${document.pageSetup.orientation.labelEs}"
                            } ?: "Generando documento PDF..."
                            Text(
                                text = metaText,
                                color = WordBlueOnPrimary.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("pdf_preview_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = WordBlueOnPrimary
                        )
                    }
                }

                // Adaptive Body: Side-by-side on tablets & landscape viewports, vertical stack on compact portrait
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val metrics = ResponsiveLayoutMetrics.compute(maxWidth.value, maxHeight.value)
                    if (metrics.useSideBySidePdfPreview) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            PdfPreviewViewport(
                                bitmaps = previewBitmaps,
                                isGenerating = isGenerating,
                                errorText = errorText,
                                modifier = Modifier
                                    .weight(if (metrics.isTabletLandscape) 1.35f else 1.2f)
                                    .fillMaxHeight()
                            )
                            VerticalDivider(thickness = 1.dp, color = RibbonBorder)
                            PdfOptionsPanel(
                                activePageSize = document.pageSetup.pageSize,
                                activeOrientation = document.pageSetup.orientation,
                                options = options,
                                onSelectPageSize = onSelectPageSize,
                                onSelectOrientation = onSelectOrientation,
                                onOptionsChange = { options = it },
                                modifier = Modifier
                                    .weight(0.9f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PdfPreviewViewport(
                                bitmaps = previewBitmaps,
                                isGenerating = isGenerating,
                                errorText = errorText,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1.05f)
                            )
                            HorizontalDivider(thickness = 1.dp, color = RibbonBorder)
                            PdfOptionsPanel(
                                activePageSize = document.pageSetup.pageSize,
                                activeOrientation = document.pageSetup.orientation,
                                options = options,
                                onSelectPageSize = onSelectPageSize,
                                onSelectOrientation = onSelectOrientation,
                                onOptionsChange = { options = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(0.95f)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = RibbonBorder)

                // Export, Share & Print Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val readyFile = generatedResult?.file
                    val actionsEnabled = readyFile != null && !isGenerating

                    Button(
                        onClick = {
                            val suggestedName = document.title.removeSuffix(".docx") + ".pdf"
                            savePdfLauncher.launch(suggestedName)
                        },
                        enabled = actionsEnabled,
                        colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pdf_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SaveAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Guardar PDF", fontSize = 12.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            readyFile?.let { file ->
                                DocumentPdfExporter.sharePdfFile(context, file, document.title)
                            }
                        },
                        enabled = actionsEnabled,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("pdf_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Compartir", fontSize = 12.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            readyFile?.let { file ->
                                DocumentPdfExporter.printPdfDocument(
                                    context = context,
                                    pdfFile = file,
                                    jobName = document.title.removeSuffix(".docx"),
                                    pageSize = document.pageSetup.pageSize,
                                    orientation = document.pageSetup.orientation
                                )
                            }
                        },
                        enabled = actionsEnabled,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("pdf_print_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Imprimir", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPreviewViewport(
    bitmaps: List<Bitmap>,
    isGenerating: Boolean,
    errorText: String?,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val pageCount = bitmaps.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(pageCount = { pageCount })

    Box(
        modifier = modifier
            .background(WorkspaceCanvasDark)
            .padding(10.dp)
    ) {
        when {
            errorText != null -> {
                Text(
                    text = errorText,
                    color = Color(0xFFFFB4AB),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            bitmaps.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                    Text("Renderizando vista previa PDF...", color = Color(0xFFD0D5DF), fontSize = 12.sp)
                }
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("pdf_preview_pager"),
                        pageSpacing = 12.dp
                    ) { index ->
                        val bmp = bitmaps.getOrNull(index)
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (bmp != null && !bmp.isRecycled) {
                                val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.55f, 1.6f)
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Página PDF ${index + 1} de ${bitmaps.size}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                                        .shadow(8.dp, RoundedCornerShape(3.dp))
                                        .border(0.5.dp, Color(0xFF474C56), RoundedCornerShape(3.dp))
                                        .background(Color.White)
                                )
                            }
                        }
                    }

                    // Page navigation pill strip
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            enabled = pagerState.currentPage > 0,
                            modifier = Modifier.testTag("pdf_prev_page")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_previous_page),
                                tint = if (pagerState.currentPage > 0) Color.White else Color.Gray
                            )
                        }

                        Surface(
                            color = Color(0xFF2B2E36),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Página ${pagerState.currentPage + 1} de ${bitmaps.size}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(bitmaps.lastIndex))
                                }
                            },
                            enabled = pagerState.currentPage < bitmaps.lastIndex,
                            modifier = Modifier.testTag("pdf_next_page")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_page),
                                tint = if (pagerState.currentPage < bitmaps.lastIndex) Color.White else Color.Gray
                            )
                        }
                    }
                }
            }
        }

        if (isGenerating && bitmaps.isNotEmpty()) {
            Surface(
                color = Color(0xCC183B73),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(12.dp)
                    )
                    Text("Actualizando...", color = Color.White, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun PdfOptionsPanel(
    activePageSize: PageSizePreset,
    activeOrientation: PageOrientation,
    options: PdfExportOptions,
    onSelectPageSize: (PageSizePreset) -> Unit,
    onSelectOrientation: (PageOrientation) -> Unit,
    onOptionsChange: (PdfExportOptions) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(RibbonSurface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Configuración de exportación",
            style = MaterialTheme.typography.titleSmall,
            color = WordBluePrimary
        )

        // Paper Format Preset selector (synced with editor canvas & PdfPageFormat)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Formato de papel (${activePageSize.dimensionsSubtitleEs})",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF3E4551)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PageSizePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = activePageSize == preset,
                        onClick = { onSelectPageSize(preset) },
                        label = { Text(preset.shortLabelEs, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WordBluePrimary.copy(alpha = 0.14f),
                            selectedLabelColor = WordBluePrimary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (activePageSize == preset) WordBluePrimary else RibbonBorder
                        ),
                        modifier = Modifier.testTag("pdf_page_size_${preset.name.lowercase()}")
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PageOrientation.entries.forEach { orientation ->
                    FilterChip(
                        selected = activeOrientation == orientation,
                        onClick = { onSelectOrientation(orientation) },
                        label = { Text(orientation.labelEs, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WordBluePrimary.copy(alpha = 0.14f),
                            selectedLabelColor = WordBluePrimary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (activeOrientation == orientation) WordBluePrimary else RibbonBorder
                        ),
                        modifier = Modifier.testTag("pdf_orientation_${orientation.name.lowercase()}")
                    )
                }
            }
        }

        // Margin preset selector
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Márgenes del PDF",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF3E4551)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PdfMarginOption.entries.forEach { preset ->
                    FilterChip(
                        selected = options.marginOption == preset,
                        onClick = { onOptionsChange(options.copy(marginOption = preset)) },
                        label = { Text(preset.labelEs, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WordBluePrimary.copy(alpha = 0.14f),
                            selectedLabelColor = WordBluePrimary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (options.marginOption == preset) WordBluePrimary else RibbonBorder
                        ),
                        modifier = Modifier.testTag("pdf_margin_${preset.name.lowercase()}")
                    )
                }
            }
        }

        // Header customization
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Incluir encabezado", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = options.showHeader,
                onCheckedChange = { onOptionsChange(options.copy(showHeader = it)) },
                modifier = Modifier.testTag("pdf_toggle_header")
            )
        }
        if (options.showHeader) {
            OutlinedTextField(
                value = options.headerText,
                onValueChange = { onOptionsChange(options.copy(headerText = it)) },
                label = { Text("Texto del encabezado", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_header_input")
            )
        }

        // Footer & Page Numbers customization
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Incluir pie de página", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = options.showFooter,
                onCheckedChange = { onOptionsChange(options.copy(showFooter = it)) },
                modifier = Modifier.testTag("pdf_toggle_footer")
            )
        }
        if (options.showFooter) {
            OutlinedTextField(
                value = options.footerText,
                onValueChange = { onOptionsChange(options.copy(footerText = it)) },
                label = { Text("Texto del pie de página", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_footer_input")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Numeración automática de páginas", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = options.showPageNumbers,
                onCheckedChange = { onOptionsChange(options.copy(showPageNumbers = it)) },
                modifier = Modifier.testTag("pdf_toggle_page_numbers")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Conservar color de fondo de hoja", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = options.includePageBackground,
                onCheckedChange = { onOptionsChange(options.copy(includePageBackground = it)) },
                modifier = Modifier.testTag("pdf_toggle_background")
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}
