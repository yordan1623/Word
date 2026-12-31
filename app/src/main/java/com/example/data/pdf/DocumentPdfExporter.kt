package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.graphics.text.LineBreaker
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.UnderlineSpan
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.media.DocumentImageStorage
import com.example.domain.engine.ImageLayoutEngine
import com.example.domain.engine.ParagraphLayoutEngine
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageNumberPosition
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextScript
import com.example.domain.model.TocLeaderStyle
import com.example.ui.theme.DocumentFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class PdfMarginOption(val labelEs: String) {
    DOCUMENT("Del documento"),
    NARROW("Estrechos"),
    NORMAL("Normales"),
    WIDE("Amplios")
}

data class PdfExportOptions(
    val headerText: String = "",
    val footerText: String = "WordStudio · Documento",
    val showHeader: Boolean = true,
    val showFooter: Boolean = true,
    val showPageNumbers: Boolean = true,
    val marginOption: PdfMarginOption = PdfMarginOption.DOCUMENT,
    val includePageBackground: Boolean = true
)

data class GeneratedPdfResult(
    val file: File,
    val pageCount: Int,
    val fileSizeBytes: Long
)

internal data class PdfMarginsPt(
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float
)

private sealed interface PdfDrawItem {
    val heightPt: Float

    data class ParagraphItem(
        val layout: StaticLayout,
        val offsetX: Float,
        val spaceBefore: Float,
        val spaceAfter: Float,
        val isQuote: Boolean,
        val quoteAccentColor: Int,
        val listMarker: String?,
        val markerPaint: TextPaint,
        val markerX: Float
    ) : PdfDrawItem {
        override val heightPt: Float
            get() = spaceBefore + layout.height + spaceAfter
    }

    data class TableItem(
        val table: TableBlock,
        val captionLayout: StaticLayout?,
        val colWidths: List<Float>,
        val rowHeights: List<Float>,
        val totalWidth: Float
    ) : PdfDrawItem {
        override val heightPt: Float
            get() = (captionLayout?.height?.plus(6f) ?: 0f) + rowHeights.sum() + 14f
    }

    data class DividerItem(
        val color: Int
    ) : PdfDrawItem {
        override val heightPt: Float = 18f
    }

    data class InlineImageItem(
        val image: ImageBlock,
        val widthPt: Float,
        val imageHeightPt: Float
    ) : PdfDrawItem {
        override val heightPt: Float
            get() = imageHeightPt + 12f
    }

    data class TocItem(
        val toc: TableOfContentsBlock,
        val accentColor: Int
    ) : PdfDrawItem {
        override val heightPt: Float
            get() = 34f + (toc.entries.size.coerceAtLeast(1) * 18f) + 16f
    }
}

private data class PdfPagePlan(
    val items: MutableList<PdfDrawItem> = mutableListOf(),
    val floatingImages: MutableList<ImageBlock> = mutableListOf(),
    val paragraphSourceByIndex: MutableMap<Int, Pair<ParagraphBlock, String?>> = mutableMapOf()
)

/**
 * Native Android PDF generation, automatic pagination, live PdfRenderer preview,
 * PrintManager integration, and zero-permission FileProvider / SAF export engine.
 */
object DocumentPdfExporter {

    suspend fun generatePdf(
        context: Context,
        document: DocumentModel,
        options: PdfExportOptions
    ): GeneratedPdfResult = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeBaseName = document.title
            .removeSuffix(".docx")
            .replace(Regex("[^a-zA-Z0-9áéíóúÁÉÍÓÚñÑ._-]"), "_")
            .ifBlank { "Documento" }
        val pdfFile = File(exportDir, "${safeBaseName}.pdf")

        val setup = document.pageSetup
        val (pageWidth, pageHeight) = resolvePdfPageSizePt(setup.pageSize, setup.orientation)

        val margins = resolveMarginsPt(document, options.marginOption)
        val isTopRightPageNum = setup.showPageNumbers && setup.pageNumberPosition == PageNumberPosition.TOP_RIGHT
        val headerBandPt = if ((options.showHeader && options.headerText.isNotBlank()) || isTopRightPageNum) 24f else 0f
        val footerBandPt = if (options.showFooter || (options.showPageNumbers && !isTopRightPageNum)) 24f else 0f

        val contentLeft = margins.left
        val contentTop = margins.top + headerBandPt
        val contentWidth = (pageWidth - margins.left - margins.right).coerceAtLeast(160f)
        val contentMaxY = (pageHeight - margins.bottom - footerBandPt).coerceAtLeast(contentTop + 120f)
        val contentHeightBudget = contentMaxY - contentTop

        val typefaces = loadBundledTypefaces(context)
        val quoteColorInt = setup.themePreset.primaryHeadingArgb.toInt()
        val dividerColorInt = android.graphics.Color.argb(
            110,
            android.graphics.Color.red(quoteColorInt),
            android.graphics.Color.green(quoteColorInt),
            android.graphics.Color.blue(quoteColorInt)
        )

        // Scale factor mapping editor canvas dp coordinates into PDF points proportionally
        val dpToPt = (contentWidth / 340f).coerceIn(0.92f, 1.35f)
        val printableWidthDpEquiv = (contentWidth / dpToPt).coerceAtLeast(120f)

        // Pass 1: Measure every block & partition into exact PDF pages so we know totalPages up front
        val pages = mutableListOf<PdfPagePlan>()
        var currentPage = PdfPagePlan()
        var usedHeight = 0f
        var numberedCounter = 0

        for (block in document.blocks) {
            when (block) {
                is PageBreakBlock -> {
                    pages.add(currentPage)
                    currentPage = PdfPagePlan()
                    usedHeight = 0f
                }
                is ParagraphBlock -> {
                    val listMarker = when (block.listType) {
                        ListStyleType.BULLET -> "•"
                        ListStyleType.NUMBERED -> {
                            numberedCounter++
                            "$numberedCounter."
                        }
                        ListStyleType.NONE -> {
                            numberedCounter = 0
                            null
                        }
                    }
                    val item = buildParagraphItem(
                        paragraph = block,
                        pageWidth = pageWidth.toFloat(),
                        leftMargin = margins.left,
                        rightMargin = margins.right,
                        listMarker = listMarker,
                        quoteAccentColor = quoteColorInt,
                        typefaces = typefaces
                    )
                    if (currentPage.items.isNotEmpty() && usedHeight + item.heightPt > contentHeightBudget) {
                        pages.add(currentPage)
                        currentPage = PdfPagePlan()
                        usedHeight = 0f
                    }
                    val idx = currentPage.items.size
                    currentPage.items.add(item)
                    currentPage.paragraphSourceByIndex[idx] = block to listMarker
                    usedHeight += item.heightPt
                }
                is ImageBlock -> {
                    numberedCounter = 0
                    if (block.wrapMode.isFloating) {
                        currentPage.floatingImages.add(block)
                    } else {
                        val scaledW = (block.widthDp * dpToPt).coerceIn(48f, contentWidth)
                        val scaledH = (block.heightDp * dpToPt).coerceIn(40f, contentHeightBudget * 0.85f)
                        val item = PdfDrawItem.InlineImageItem(
                            image = block,
                            widthPt = scaledW,
                            imageHeightPt = scaledH
                        )
                        if (currentPage.items.isNotEmpty() && usedHeight + item.heightPt > contentHeightBudget) {
                            pages.add(currentPage)
                            currentPage = PdfPagePlan()
                            usedHeight = 0f
                        }
                        currentPage.items.add(item)
                        usedHeight += item.heightPt
                    }
                }
                is TableBlock -> {
                    numberedCounter = 0
                    val item = buildTableItem(
                        table = block,
                        contentWidth = contentWidth,
                        themeFont = setup.themePreset.fontFamily,
                        typefaces = typefaces
                    )
                    if (currentPage.items.isNotEmpty() && usedHeight + item.heightPt > contentHeightBudget) {
                        pages.add(currentPage)
                        currentPage = PdfPagePlan()
                        usedHeight = 0f
                    }
                    currentPage.items.add(item)
                    usedHeight += item.heightPt
                }
                is DividerBlock -> {
                    numberedCounter = 0
                    val item = PdfDrawItem.DividerItem(dividerColorInt)
                    if (currentPage.items.isNotEmpty() && usedHeight + item.heightPt > contentHeightBudget) {
                        pages.add(currentPage)
                        currentPage = PdfPagePlan()
                        usedHeight = 0f
                    }
                    currentPage.items.add(item)
                    usedHeight += item.heightPt
                }
                is TableOfContentsBlock -> {
                    numberedCounter = 0
                    val item = PdfDrawItem.TocItem(
                        toc = block,
                        accentColor = setup.themePreset.primaryHeadingArgb.toInt()
                    )
                    if (currentPage.items.isNotEmpty() && usedHeight + item.heightPt > contentHeightBudget) {
                        pages.add(currentPage)
                        currentPage = PdfPagePlan()
                        usedHeight = 0f
                    }
                    currentPage.items.add(item)
                    usedHeight += item.heightPt
                }
            }
        }

        if (currentPage.items.isNotEmpty() || currentPage.floatingImages.isNotEmpty() || pages.isEmpty()) {
            pages.add(currentPage)
        }

        // Pass 1.5: Apply Square & Tight text wrapping exclusions to paragraphs sharing a page with wrapping images
        pages.forEach { pagePlan ->
            val wrappingImages = pagePlan.floatingImages.filter { it.wrapMode.wrapsAdjacentText }
            if (wrappingImages.isNotEmpty()) {
                var runningYPt = 0f
                for (i in pagePlan.items.indices) {
                    val existing = pagePlan.items[i]
                    val sourcePair = pagePlan.paragraphSourceByIndex[i]
                    if (existing is PdfDrawItem.ParagraphItem && sourcePair != null) {
                        val paraTopDp = runningYPt / dpToPt
                        val paraBottomDp = (runningYPt + existing.heightPt) / dpToPt
                        val wrapInsets = ImageLayoutEngine.computeParagraphWrapInsets(
                            paragraphTopDp = paraTopDp,
                            paragraphBottomDp = paraBottomDp,
                            floatingImages = wrappingImages,
                            printableWidthDp = printableWidthDpEquiv
                        )
                        if (wrapInsets.leftInsetDp > 0.5f || wrapInsets.rightInsetDp > 0.5f) {
                            val wrappedItem = buildParagraphItem(
                                paragraph = sourcePair.first,
                                pageWidth = pageWidth.toFloat(),
                                leftMargin = margins.left,
                                rightMargin = margins.right,
                                listMarker = sourcePair.second,
                                quoteAccentColor = quoteColorInt,
                                typefaces = typefaces,
                                extraWrapLeftPt = wrapInsets.leftInsetDp * dpToPt,
                                extraWrapRightPt = wrapInsets.rightInsetDp * dpToPt
                            )
                            pagePlan.items[i] = wrappedItem
                            runningYPt += wrappedItem.heightPt
                        } else {
                            runningYPt += existing.heightPt
                        }
                    } else {
                        runningYPt += existing.heightPt
                    }
                }
            }
        }

        // Pass 2: Render each page into Android PdfDocument
        val pdfDocument = PdfDocument()
        val totalPages = pages.size
        val headerFooterTypeface = typefaces[setup.themePreset.fontFamily] ?: Typeface.SANS_SERIF

        try {
            pages.forEachIndexed { pageIndex, pagePlan ->
                val pageNumber = pageIndex + 1
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                // Page background color
                val bgColor = if (options.includePageBackground) {
                    setup.pageBackgroundArgb.toInt()
                } else {
                    android.graphics.Color.WHITE
                }
                canvas.drawColor(bgColor)

                // Optional Header & APA 7 Top-Right Page Number
                if ((options.showHeader && options.headerText.isNotBlank()) || isTopRightPageNum) {
                    if (options.showHeader && options.headerText.isNotBlank()) {
                        drawHeader(
                            canvas = canvas,
                            text = options.headerText,
                            left = contentLeft,
                            right = pageWidth - margins.right,
                            baselineY = margins.top + 10f,
                            typeface = headerFooterTypeface
                        )
                    }
                    if (isTopRightPageNum && options.showPageNumbers) {
                        val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            typeface = headerFooterTypeface
                            textSize = 11f
                            color = 0xFF1A1C20.toInt()
                            textAlign = Paint.Align.RIGHT
                        }
                        canvas.drawText(
                            pageNumber.toString(),
                            pageWidth - margins.right,
                            margins.top + 10f,
                            pageNumPaint
                        )
                    }
                }

                // LAYER 1 (PDF): Behind-Text Images (watermarks & background art drawn underneath text)
                pagePlan.floatingImages
                    .filter { it.wrapMode == ImageWrapMode.BEHIND }
                    .forEach { img ->
                        drawFloatingImage(
                            canvas = canvas,
                            image = img,
                            contentLeft = contentLeft,
                            contentTop = contentTop,
                            contentWidth = contentWidth,
                            contentHeightBudget = contentHeightBudget,
                            dpToPt = dpToPt
                        )
                    }

                // LAYER 2 (PDF): Document Flow Items (Paragraphs, In-Line Images, Tables, Dividers)
                var cursorY = contentTop
                for (item in pagePlan.items) {
                    when (item) {
                        is PdfDrawItem.ParagraphItem -> {
                            cursorY += item.spaceBefore
                            if (item.isQuote) {
                                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = item.quoteAccentColor
                                    style = Paint.Style.FILL
                                }
                                canvas.drawRoundRect(
                                    RectF(
                                        contentLeft + item.offsetX - 8f,
                                        cursorY + 2f,
                                        contentLeft + item.offsetX - 5f,
                                        cursorY + item.layout.height - 2f
                                    ),
                                    2f,
                                    2f,
                                    barPaint
                                )
                            }
                            if (item.listMarker != null) {
                                val baseline = item.layout.getLineBaseline(0).toFloat()
                                canvas.drawText(
                                    item.listMarker,
                                    contentLeft + item.markerX,
                                    cursorY + baseline,
                                    item.markerPaint
                                )
                            }
                            canvas.save()
                            canvas.translate(contentLeft + item.offsetX, cursorY)
                            item.layout.draw(canvas)
                            canvas.restore()
                            cursorY += item.layout.height + item.spaceAfter
                        }
                        is PdfDrawItem.InlineImageItem -> {
                            val imgLeft = when (item.image.alignment) {
                                TextAlignment.LEFT -> contentLeft
                                TextAlignment.RIGHT -> contentLeft + (contentWidth - item.widthPt).coerceAtLeast(0f)
                                else -> contentLeft + ((contentWidth - item.widthPt) / 2f).coerceAtLeast(0f)
                            }
                            drawImageRect(
                                canvas = canvas,
                                image = item.image,
                                destRect = RectF(
                                    imgLeft,
                                    cursorY + 4f,
                                    imgLeft + item.widthPt,
                                    cursorY + 4f + item.imageHeightPt
                                )
                            )
                            cursorY += item.heightPt
                        }
                        is PdfDrawItem.TableItem -> {
                            drawTable(
                                canvas = canvas,
                                item = item,
                                left = contentLeft,
                                top = cursorY,
                                themeFont = setup.themePreset.fontFamily,
                                typefaces = typefaces
                            )
                            cursorY += item.heightPt
                        }
                        is PdfDrawItem.DividerItem -> {
                            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = item.color
                                strokeWidth = 1f
                            }
                            val midY = cursorY + item.heightPt / 2f
                            canvas.drawLine(contentLeft, midY, contentLeft + contentWidth, midY, linePaint)
                            cursorY += item.heightPt
                        }
                        is PdfDrawItem.TocItem -> {
                            drawTocBlock(
                                canvas = canvas,
                                item = item,
                                left = contentLeft,
                                top = cursorY,
                                contentWidth = contentWidth
                            )
                            cursorY += item.heightPt
                        }
                    }
                }

                // LAYER 3 (PDF): Foreground Floating Images (Square, Tight, In Front of Text)
                pagePlan.floatingImages
                    .filter { it.wrapMode != ImageWrapMode.BEHIND }
                    .forEach { img ->
                        drawFloatingImage(
                            canvas = canvas,
                            image = img,
                            contentLeft = contentLeft,
                            contentTop = contentTop,
                            contentWidth = contentWidth,
                            contentHeightBudget = contentHeightBudget,
                            dpToPt = dpToPt
                        )
                    }

                // Optional Footer & Bottom Page Numbers
                if (options.showFooter || (options.showPageNumbers && !isTopRightPageNum)) {
                    drawFooter(
                        canvas = canvas,
                        footerText = if (options.showFooter) options.footerText else "",
                        pageLabel = if (options.showPageNumbers && !isTopRightPageNum) "Página $pageNumber de $totalPages" else "",
                        left = contentLeft,
                        right = pageWidth - margins.right,
                        baselineY = pageHeight - margins.bottom + 14f,
                        typeface = headerFooterTypeface
                    )
                }

                pdfDocument.finishPage(page)
            }

            FileOutputStream(pdfFile).use { out ->
                pdfDocument.writeTo(out)
            }
        } finally {
            pdfDocument.close()
        }

        GeneratedPdfResult(
            file = pdfFile,
            pageCount = totalPages,
            fileSizeBytes = pdfFile.length()
        )
    }

    /**
     * Renders actual PDF pages to Bitmaps using native Android PdfRenderer for authentic Print Preview.
     */
    suspend fun renderPreviewBitmaps(
        pdfFile: File,
        targetWidthPx: Int = 900
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (!pdfFile.exists()) return@withContext emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val scale = targetWidthPx.toFloat() / page.width.coerceAtLeast(1)
                        val bmpWidth = targetWidthPx.coerceIn(320, 1400)
                        val bmpHeight = (page.height * scale).roundToInt().coerceIn(320, 2200)
                        val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bitmap)
                    }
                }
            }
        }
        bitmaps
    }

    suspend fun copyPdfToUri(context: Context, pdfFile: File, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    FileInputStream(pdfFile).use { input ->
                        input.copyTo(output)
                    }
                } != null
            }.getOrDefault(false)
        }

    fun sharePdfFile(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir PDF"))
    }

    fun resolvePdfPageSizePt(
        pageSize: PageSizePreset,
        orientation: PageOrientation
    ): Pair<Int, Int> {
        val widthPt = pageSize.effectiveWidthPt(orientation).roundToInt()
        val heightPt = pageSize.effectiveHeightPt(orientation).roundToInt()
        return widthPt to heightPt
    }

    fun resolvePrintMediaSize(
        pageSize: PageSizePreset,
        orientation: PageOrientation
    ): PrintAttributes.MediaSize {
        val portraitSize = when (pageSize) {
            PageSizePreset.A4 -> PrintAttributes.MediaSize.ISO_A4
            PageSizePreset.LETTER -> PrintAttributes.MediaSize.NA_LETTER
            PageSizePreset.LEGAL -> PrintAttributes.MediaSize.NA_LEGAL
            PageSizePreset.EXECUTIVE -> PrintAttributes.MediaSize("NA_EXECUTIVE", "Ejecutivo", 7250, 10500)
            PageSizePreset.A5 -> PrintAttributes.MediaSize.ISO_A5
        }
        return if (orientation == PageOrientation.LANDSCAPE) {
            portraitSize.asLandscape()
        } else {
            portraitSize.asPortrait()
        }
    }

    fun printPdfDocument(
        context: Context,
        pdfFile: File,
        jobName: String,
        pageSize: PageSizePreset = PageSizePreset.A4,
        orientation: PageOrientation = PageOrientation.PORTRAIT
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                }.onSuccess {
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback.onWriteFailed(err.localizedMessage)
                }
            }
        }
        val printAttributes = PrintAttributes.Builder()
            .setMediaSize(resolvePrintMediaSize(pageSize, orientation))
            .build()
        printManager.print(jobName, adapter, printAttributes)
    }

    internal fun resolveMarginsPt(document: DocumentModel, option: PdfMarginOption): PdfMarginsPt {
        val setup = document.pageSetup
        val scale = setup.pageSize.marginScaleFactor
        val ptPerCm = com.example.domain.model.PageSetup.POINTS_PER_CM
        return when (option) {
            PdfMarginOption.DOCUMENT -> PdfMarginsPt(
                left = setup.resolvedLeftMarginPt,
                right = setup.resolvedRightMarginPt,
                top = setup.resolvedTopMarginPt,
                bottom = setup.resolvedBottomMarginPt
            )
            PdfMarginOption.NARROW -> {
                val m = 1.27f * scale * ptPerCm
                PdfMarginsPt(m, m, m, m)
            }
            PdfMarginOption.NORMAL -> {
                val h = 3.0f * scale * ptPerCm
                val v = 2.5f * scale * ptPerCm
                PdfMarginsPt(h, h, v, v)
            }
            PdfMarginOption.WIDE -> {
                val h = 5.08f * scale * ptPerCm
                val v = 2.54f * scale * ptPerCm
                PdfMarginsPt(h, h, v, v)
            }
        }
    }

    private fun loadBundledTypefaces(context: Context): Map<String, Typeface> = mapOf(
        DocumentFonts.CALIBRI to (runCatching { ResourcesCompat.getFont(context, R.font.carlito) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.INTER to (runCatching { ResourcesCompat.getFont(context, R.font.inter) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.MERRIWEATHER to (runCatching { ResourcesCompat.getFont(context, R.font.georgia) }.getOrNull() ?: Typeface.SERIF),
        DocumentFonts.ARIAL to (runCatching { ResourcesCompat.getFont(context, R.font.arial_family) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.ARIAL_NARROW to (runCatching { ResourcesCompat.getFont(context, R.font.arial_narrow_family) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.ARIAL_BLACK to (runCatching { ResourcesCompat.getFont(context, R.font.arial_black) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.TIMES to (runCatching { ResourcesCompat.getFont(context, R.font.times_family) }.getOrNull() ?: Typeface.SERIF),
        DocumentFonts.CAMBRIA_SANS to (runCatching { ResourcesCompat.getFont(context, R.font.cambria_sans_family) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.DUNE_RISE to (runCatching { ResourcesCompat.getFont(context, R.font.dune_rise) }.getOrNull() ?: Typeface.SANS_SERIF),
        DocumentFonts.LORA to (runCatching { ResourcesCompat.getFont(context, R.font.lora) }.getOrNull() ?: Typeface.SERIF),
        DocumentFonts.MONO to (runCatching { ResourcesCompat.getFont(context, R.font.roboto_mono) }.getOrNull() ?: Typeface.MONOSPACE),
        DocumentFonts.JETBRAINS_MONO to (runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull() ?: Typeface.MONOSPACE)
    )

    private fun buildParagraphItem(
        paragraph: ParagraphBlock,
        pageWidth: Float,
        leftMargin: Float,
        rightMargin: Float,
        listMarker: String?,
        quoteAccentColor: Int,
        typefaces: Map<String, Typeface>,
        extraWrapLeftPt: Float = 0f,
        extraWrapRightPt: Float = 0f
    ): PdfDrawItem.ParagraphItem {
        val primaryFmt = paragraph.runs.firstOrNull()?.format
        val baseTypeface = typefaces[primaryFmt?.fontFamily ?: DocumentFonts.CALIBRI] ?: Typeface.SANS_SERIF
        val baseSizePt = primaryFmt?.fontSizePt ?: 12f
        val basePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = baseTypeface
            textSize = baseSizePt
            color = primaryFmt?.textColorArgb?.toInt() ?: 0xFF1A1C20.toInt()
            if (primaryFmt != null && primaryFmt.letterSpacingSp != 0f) {
                letterSpacing = (primaryFmt.letterSpacingSp / baseSizePt).coerceIn(-0.08f, 0.4f)
            }
        }

        val listExtraPt = if (listMarker != null) 16f else 0f
        val quoteExtraPt = if (paragraph.styleType == ParagraphStyleType.QUOTE) 10f else 0f
        val prefixExtraPt = listExtraPt + quoteExtraPt

        val layoutMetrics = ParagraphLayoutEngine.resolveLayout(
            paragraph = paragraph,
            pageWidth = pageWidth,
            leftMargin = leftMargin,
            rightMargin = rightMargin,
            extraWrapLeft = extraWrapLeftPt,
            extraWrapRight = extraWrapRightPt,
            prefixWidth = prefixExtraPt
        )

        val boxStartPt = layoutMetrics.startOffset + prefixExtraPt
        val layoutWidth = layoutMetrics.textWrapWidth.roundToInt().coerceAtLeast(80)

        val ssb = SpannableStringBuilder()
        if (paragraph.plainText.isEmpty()) {
            ssb.append(" ")
        } else {
            for (run in paragraph.runs) {
                val start = ssb.length
                ssb.append(run.text)
                val end = ssb.length
                if (end <= start) continue
                val fmt = run.format
                val styleBits = when {
                    fmt.isBold && fmt.isItalic -> Typeface.BOLD_ITALIC
                    fmt.isBold -> Typeface.BOLD
                    fmt.isItalic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
                if (styleBits != Typeface.NORMAL) {
                    ssb.setSpan(StyleSpan(styleBits), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (fmt.isUnderline) {
                    ssb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (fmt.isStrikethrough) {
                    ssb.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                ssb.setSpan(
                    AbsoluteSizeSpan(fmt.fontSizePt.roundToInt(), false),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                ssb.setSpan(
                    ForegroundColorSpan(fmt.textColorArgb.toInt()),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                fmt.highlightColorArgb?.let { hl ->
                    ssb.setSpan(BackgroundColorSpan(hl.toInt()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                when (fmt.script) {
                    TextScript.SUBSCRIPT -> {
                        ssb.setSpan(SubscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        ssb.setSpan(RelativeSizeSpan(0.75f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    TextScript.SUPERSCRIPT -> {
                        ssb.setSpan(SuperscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        ssb.setSpan(RelativeSizeSpan(0.75f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    TextScript.NONE -> Unit
                }
            }
        }

        if ((layoutMetrics.firstLineIndent > 0f || layoutMetrics.restLineIndent > 0f) && ssb.isNotEmpty()) {
            ssb.setSpan(
                LeadingMarginSpan.Standard(
                    layoutMetrics.firstLineIndent.roundToInt(),
                    layoutMetrics.restLineIndent.roundToInt()
                ),
                0,
                ssb.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        val alignment = when (paragraph.alignment) {
            TextAlignment.LEFT, TextAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
            TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val staticLayoutBuilder = StaticLayout.Builder
            .obtain(ssb, 0, ssb.length, basePaint, layoutWidth)
            .setAlignment(alignment)
            .setLineSpacing(0f, paragraph.lineSpacing.coerceIn(0.9f, 2.5f))
            .setIncludePad(false)
        if (paragraph.alignment == TextAlignment.JUSTIFY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            staticLayoutBuilder.setJustificationMode(LineBreaker.JUSTIFICATION_MODE_INTER_WORD)
        }
        val staticLayout = staticLayoutBuilder.build()

        return PdfDrawItem.ParagraphItem(
            layout = staticLayout,
            offsetX = boxStartPt,
            spaceBefore = paragraph.spaceBeforeDp,
            spaceAfter = paragraph.spaceAfterDp.coerceAtLeast(0f),
            isQuote = paragraph.styleType == ParagraphStyleType.QUOTE,
            quoteAccentColor = quoteAccentColor,
            listMarker = listMarker,
            markerPaint = basePaint,
            markerX = (boxStartPt - 14f).coerceAtLeast(0f)
        )
    }

    private fun buildTableItem(
        table: TableBlock,
        contentWidth: Float,
        themeFont: String,
        typefaces: Map<String, Typeface>
    ): PdfDrawItem.TableItem {
        val colCount = table.columnCount.coerceAtLeast(1)
        val weights = table.resolvedColumnWeights
        val totalWeight = weights.sum().coerceAtLeast(1f)
        val colWidths = weights.map { (it / totalWeight) * contentWidth }

        val baseTypeface = typefaces[themeFont] ?: Typeface.SANS_SERIF
        val captionLayout = if (table.caption.isNotBlank()) {
            val capPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(baseTypeface, Typeface.BOLD)
                textSize = 11f
                color = 0xFF1A1C20.toInt()
            }
            StaticLayout.Builder
                .obtain(table.caption, 0, table.caption.length, capPaint, contentWidth.roundToInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
        } else null

        val padH = table.cellPadding.horizontalDp
        val padV = table.cellPadding.verticalDp
        val rowHeights = MutableList(table.rows.size) { 24f }

        table.rows.forEachIndexed { rIdx, row ->
            var minRowH = 22f
            row.cells.forEachIndexed { cIdx, cell ->
                if (cell.isMergedContinuation) return@forEachIndexed
                val spanCols = cell.colSpan.coerceIn(1, colCount - cIdx)
                val cellW = (0 until spanCols).sumOf { colWidths[cIdx + it].toDouble() }.toFloat()
                val textW = (cellW - padH * 2f).roundToInt().coerceAtLeast(24)
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.create(
                        baseTypeface,
                        when {
                            cell.isBold && cell.isItalic -> Typeface.BOLD_ITALIC
                            cell.isBold -> Typeface.BOLD
                            cell.isItalic -> Typeface.ITALIC
                            else -> Typeface.NORMAL
                        }
                    )
                    textSize = cell.fontSizePt.coerceIn(8f, 16f)
                }
                val text = cell.text.ifEmpty { " " }
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textW).build()
                val neededH = layout.height + padV * 2f
                if (cell.rowSpan <= 1) {
                    minRowH = max(minRowH, neededH)
                } else {
                    minRowH = max(minRowH, neededH / cell.rowSpan)
                }
            }
            rowHeights[rIdx] = minRowH
        }

        return PdfDrawItem.TableItem(
            table = table,
            captionLayout = captionLayout,
            colWidths = colWidths,
            rowHeights = rowHeights,
            totalWidth = contentWidth
        )
    }

    private fun drawTable(
        canvas: Canvas,
        item: PdfDrawItem.TableItem,
        left: Float,
        top: Float,
        themeFont: String,
        typefaces: Map<String, Typeface>
    ) {
        var y = top + 4f
        item.captionLayout?.let { cap ->
            canvas.save()
            canvas.translate(left, y)
            cap.draw(canvas)
            canvas.restore()
            y += cap.height + 6f
        }

        val table = item.table
        val colCount = table.columnCount.coerceAtLeast(1)
        val colOffsets = FloatArray(colCount + 1)
        colOffsets[0] = left
        for (c in 0 until colCount) {
            colOffsets[c + 1] = colOffsets[c] + item.colWidths[c]
        }
        val rowOffsets = FloatArray(table.rows.size + 1)
        rowOffsets[0] = y
        for (r in table.rows.indices) {
            rowOffsets[r + 1] = rowOffsets[r] + item.rowHeights[r]
        }

        val baseTypeface = typefaces[themeFont] ?: Typeface.SANS_SERIF
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = table.borders.colorArgb.toInt()
            style = Paint.Style.STROKE
            strokeWidth = table.borders.widthDp.coerceIn(0.5f, 3f)
            if (table.borders.lineType == TableBorderLineType.DASHED) {
                pathEffect = DashPathEffect(floatArrayOf(5f, 3f), 0f)
            }
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val padH = table.cellPadding.horizontalDp
        val padV = table.cellPadding.verticalDp

        table.rows.forEachIndexed { rIdx, row ->
            row.cells.forEachIndexed { cIdx, cell ->
                if (cell.isMergedContinuation) return@forEachIndexed
                val spanCols = cell.colSpan.coerceIn(1, colCount - cIdx)
                val spanRows = cell.rowSpan.coerceIn(1, table.rows.size - rIdx)
                val cellRect = RectF(
                    colOffsets[cIdx],
                    rowOffsets[rIdx],
                    colOffsets[cIdx + spanCols],
                    rowOffsets[rIdx + spanRows]
                )

                val bgArgb = cell.backgroundColorArgb
                    ?: if (row.isHeaderRow) 0xFFF2F4F8L
                    else if (table.bandedRows && rIdx % 2 == 1) 0xFFF7F9FCL
                    else null

                if (bgArgb != null) {
                    fillPaint.color = bgArgb.toInt()
                    canvas.drawRect(cellRect, fillPaint)
                }

                // Borders per TableBorderStyle
                when (table.borders.style) {
                    TableBorderStyle.ALL_GRID -> {
                        canvas.drawRect(cellRect, borderPaint)
                        if (table.borders.lineType == TableBorderLineType.DOUBLE) {
                            canvas.drawRect(
                                RectF(cellRect.left + 2f, cellRect.top + 2f, cellRect.right - 2f, cellRect.bottom - 2f),
                                borderPaint
                            )
                        }
                    }
                    TableBorderStyle.HORIZONTAL_ONLY -> {
                        canvas.drawLine(cellRect.left, cellRect.bottom, cellRect.right, cellRect.bottom, borderPaint)
                        if (rIdx == 0) {
                            canvas.drawLine(cellRect.left, cellRect.top, cellRect.right, cellRect.top, borderPaint)
                        }
                    }
                    TableBorderStyle.OUTSIDE_ONLY, TableBorderStyle.NONE -> Unit
                }

                // Draw cell text
                val textW = (cellRect.width() - padH * 2f).roundToInt().coerceAtLeast(16)
                val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.create(
                        baseTypeface,
                        when {
                            cell.isBold && cell.isItalic -> Typeface.BOLD_ITALIC
                            cell.isBold -> Typeface.BOLD
                            cell.isItalic -> Typeface.ITALIC
                            else -> Typeface.NORMAL
                        }
                    )
                    textSize = cell.fontSizePt.coerceIn(8f, 16f)
                    color = cell.textColorArgb.toInt()
                }
                val cellAlign = when (cell.alignment) {
                    TextAlignment.LEFT, TextAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
                    TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                    TextAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                }
                val layout = StaticLayout.Builder
                    .obtain(cell.text, 0, cell.text.length, textPaint, textW)
                    .setAlignment(cellAlign)
                    .build()
                val textTop = cellRect.top + ((cellRect.height() - layout.height) / 2f).coerceAtLeast(padV)
                canvas.save()
                canvas.translate(cellRect.left + padH, textTop)
                layout.draw(canvas)
                canvas.restore()
            }
        }

        if (table.borders.style == TableBorderStyle.OUTSIDE_ONLY) {
            val outerRect = RectF(left, rowOffsets.first(), left + item.totalWidth, rowOffsets.last())
            canvas.drawRect(outerRect, borderPaint)
        }
    }

    private fun drawTocBlock(
        canvas: Canvas,
        item: PdfDrawItem.TocItem,
        left: Float,
        top: Float,
        contentWidth: Float
    ) {
        val toc = item.toc
        val right = left + contentWidth
        var y = top + 6f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 14f
            color = item.accentColor
        }
        canvas.drawText(toc.title, left, y + 14f, titlePaint)
        y += 20f

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.accentColor
            alpha = 110
            strokeWidth = 0.9f
        }
        canvas.drawLine(left, y, right, y, dividerPaint)
        y += 10f

        if (toc.entries.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                textSize = 10f
                color = 0xFF6B7485.toInt()
            }
            canvas.drawText(
                "No se encontraron encabezados (Título 1 a Título 5).",
                left,
                y + 11f,
                emptyPaint
            )
            return
        }

        val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textSize = 10f
            color = 0xFF1F2A3C.toInt()
            textAlign = Paint.Align.RIGHT
        }
        val leaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            strokeWidth = 0.8f
            pathEffect = when (toc.leaderStyle) {
                com.example.domain.model.TocLeaderStyle.DOTS -> DashPathEffect(floatArrayOf(1.5f, 3.2f), 0f)
                com.example.domain.model.TocLeaderStyle.DASHES -> DashPathEffect(floatArrayOf(5f, 3f), 0f)
                com.example.domain.model.TocLeaderStyle.NONE -> null
            }
        }

        toc.entries.forEach { entry ->
            val indent = ((entry.level - 1).coerceIn(0, 4) * 14f)
            val isLevel1 = entry.level <= 1
            val rowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(
                    Typeface.SANS_SERIF,
                    if (isLevel1) Typeface.BOLD else Typeface.NORMAL
                )
                textSize = when (entry.level) {
                    1 -> 11f
                    2 -> 10.5f
                    else -> 9.8f
                }
                color = if (isLevel1) 0xFF121C2D.toInt() else 0xFF2E3B4E.toInt()
            }

            val pageLabel = entry.pageNumber.toString()
            val pageW = pagePaint.measureText(pageLabel)
            val maxTitleW = (contentWidth - indent - pageW - 22f).coerceAtLeast(48f)
            val ellipsized = android.text.TextUtils.ellipsize(
                entry.title,
                rowPaint,
                maxTitleW,
                android.text.TextUtils.TruncateAt.END
            ).toString()

            val baseline = y + 12f
            canvas.drawText(ellipsized, left + indent, baseline, rowPaint)

            if (toc.leaderStyle != com.example.domain.model.TocLeaderStyle.NONE) {
                val titleW = rowPaint.measureText(ellipsized)
                val leaderStart = left + indent + titleW + 6f
                val leaderEnd = right - pageW - 6f
                if (leaderEnd > leaderStart + 8f) {
                    canvas.drawLine(leaderStart, baseline - 2f, leaderEnd, baseline - 2f, leaderPaint)
                }
            }

            canvas.drawText(pageLabel, right, baseline, pagePaint)
            y += 18f
        }
    }

    private fun drawHeader(
        canvas: Canvas,
        text: String,
        left: Float,
        right: Float,
        baselineY: Float,
        typeface: Typeface
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 9f
            color = 0xFF6B7485.toInt()
        }
        canvas.drawText(text, left, baselineY, paint)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD9E0EA.toInt()
            strokeWidth = 0.75f
        }
        canvas.drawLine(left, baselineY + 5f, right, baselineY + 5f, linePaint)
    }

    private fun drawFooter(
        canvas: Canvas,
        footerText: String,
        pageLabel: String,
        left: Float,
        right: Float,
        baselineY: Float,
        typeface: Typeface
    ) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD9E0EA.toInt()
            strokeWidth = 0.75f
        }
        canvas.drawLine(left, baselineY - 12f, right, baselineY - 12f, linePaint)

        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 9f
            color = 0xFF6B7485.toInt()
            textAlign = Paint.Align.LEFT
        }
        if (footerText.isNotBlank()) {
            canvas.drawText(footerText, left, baselineY, leftPaint)
        }
        if (pageLabel.isNotBlank()) {
            val rightPaint = Paint(leftPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(pageLabel, right, baselineY, rightPaint)
        }
    }

    private fun drawFloatingImage(
        canvas: Canvas,
        image: ImageBlock,
        contentLeft: Float,
        contentTop: Float,
        contentWidth: Float,
        contentHeightBudget: Float,
        dpToPt: Float
    ) {
        val isBehind = image.wrapMode == ImageWrapMode.BEHIND
        val fullPageWidth = contentWidth + (contentLeft * 2f)
        val fullPageHeight = contentHeightBudget + (contentTop * 2f)
        val maxW = if (isBehind) fullPageWidth else contentWidth
        val maxH = if (isBehind) fullPageHeight else contentHeightBudget * 0.9f

        var imgW = image.widthDp * dpToPt
        var imgH = image.heightDp * dpToPt
        if (imgW > maxW || imgH > maxH) {
            val scale = minOf(maxW / imgW.coerceAtLeast(1f), maxH / imgH.coerceAtLeast(1f))
            imgW *= scale
            imgH *= scale
        }
        imgW = imgW.coerceIn(24f, maxW)
        imgH = imgH.coerceIn(20f, maxH)

        val left = if (isBehind && imgW > contentWidth) {
            val fullSlackX = (fullPageWidth - imgW).coerceAtLeast(0f)
            image.offsetXFraction.coerceIn(0f, 1f) * fullSlackX
        } else {
            val slackX = (contentWidth - imgW).coerceAtLeast(0f)
            contentLeft + (image.offsetXFraction.coerceIn(0f, 1f) * slackX)
        }
        val minY = if (isBehind) -contentTop else 0f
        val maxY = if (isBehind) {
            (fullPageHeight - contentTop - imgH).coerceAtLeast(minY)
        } else {
            (contentHeightBudget - imgH).coerceAtLeast(0f)
        }
        val top = contentTop + (image.offsetYDp * dpToPt).coerceIn(minY, maxY)
        drawImageRect(
            canvas = canvas,
            image = image,
            destRect = RectF(left, top, left + imgW, top + imgH)
        )
    }

    private fun drawImageRect(
        canvas: Canvas,
        image: ImageBlock,
        destRect: RectF
    ) {
        val bitmap = DocumentImageStorage.loadScaledBitmap(image.localFilePath, maxDimensionPx = 2048)
        if (bitmap != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (image.opacity.coerceIn(0.15f, 1.0f) * 255f).roundToInt()
            }
            canvas.drawBitmap(bitmap, null, destRect, paint)
        } else {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE7ECF4.toInt()
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB8C4D6.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            canvas.drawRect(destRect, fillPaint)
            canvas.drawRect(destRect, borderPaint)
        }
    }
}
