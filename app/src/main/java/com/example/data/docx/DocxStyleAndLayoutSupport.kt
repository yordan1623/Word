package com.example.data.docx

import android.util.Xml
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.PageSetup
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextStyleFormat
import com.example.ui.theme.DocumentFonts
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.util.Locale

internal data class DocxThemeFonts(
    val majorLatin: String? = null,
    val minorLatin: String? = null
)

internal data class PartialRunStyle(
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val isBold: Boolean? = null,
    val isItalic: Boolean? = null,
    val isUnderline: Boolean? = null,
    val isStrikethrough: Boolean? = null,
    val textColorArgb: Long? = null
) {
    fun mergeOver(base: PartialRunStyle): PartialRunStyle = PartialRunStyle(
        fontFamily = fontFamily ?: base.fontFamily,
        fontSizePt = fontSizePt ?: base.fontSizePt,
        isBold = isBold ?: base.isBold,
        isItalic = isItalic ?: base.isItalic,
        isUnderline = isUnderline ?: base.isUnderline,
        isStrikethrough = isStrikethrough ?: base.isStrikethrough,
        textColorArgb = textColorArgb ?: base.textColorArgb
    )

    fun applyTo(base: TextStyleFormat): TextStyleFormat = base.copy(
        fontFamily = fontFamily ?: base.fontFamily,
        fontSizePt = fontSizePt ?: base.fontSizePt,
        isBold = isBold ?: base.isBold,
        isItalic = isItalic ?: base.isItalic,
        isUnderline = isUnderline ?: base.isUnderline,
        isStrikethrough = isStrikethrough ?: base.isStrikethrough,
        textColorArgb = textColorArgb ?: base.textColorArgb
    )
}

internal data class PartialParagraphStyle(
    val alignment: TextAlignment? = null,
    val spaceBeforeDp: Float? = null,
    val spaceAfterDp: Float? = null,
    val lineSpacing: Float? = null,
    val lineSpacingExactPt: Float? = null,
    val leftIndentDp: Float? = null,
    val rightIndentDp: Float? = null,
    val firstLineIndentDp: Float? = null,
    val numId: String? = null,
    val ilvl: Int? = null
) {
    fun mergeOver(base: PartialParagraphStyle): PartialParagraphStyle = PartialParagraphStyle(
        alignment = alignment ?: base.alignment,
        spaceBeforeDp = spaceBeforeDp ?: base.spaceBeforeDp,
        spaceAfterDp = spaceAfterDp ?: base.spaceAfterDp,
        lineSpacing = lineSpacing ?: base.lineSpacing,
        lineSpacingExactPt = if (lineSpacing != null) null else (lineSpacingExactPt ?: base.lineSpacingExactPt),
        leftIndentDp = leftIndentDp ?: base.leftIndentDp,
        rightIndentDp = rightIndentDp ?: base.rightIndentDp,
        firstLineIndentDp = firstLineIndentDp ?: base.firstLineIndentDp,
        numId = numId ?: base.numId,
        ilvl = ilvl ?: base.ilvl
    )

    fun resolveLineSpacing(fontSizePt: Float, fallback: Float = 1.15f): Float {
        if (lineSpacing != null) return lineSpacing.coerceIn(0.85f, 3.0f)
        if (lineSpacingExactPt != null) {
            val baseLinePt = (fontSizePt.coerceAtLeast(8f) * 1.32f)
            return (lineSpacingExactPt / baseLinePt).coerceIn(0.85f, 3.0f)
        }
        return fallback
    }
}

internal data class DocxStyleDefinition(
    val styleId: String,
    val type: String? = null,
    val isDefault: Boolean = false,
    val basedOn: String? = null,
    val paragraphStyle: PartialParagraphStyle = PartialParagraphStyle(),
    val runStyle: PartialRunStyle = PartialRunStyle()
)

internal class DocxStylesCatalog(
    val docDefaultParagraph: PartialParagraphStyle = PartialParagraphStyle(),
    val docDefaultRun: PartialRunStyle = PartialRunStyle(),
    val defaultParagraphStyleId: String? = null,
    val styles: Map<String, DocxStyleDefinition> = emptyMap()
) {
    fun resolveParagraphStyle(styleId: String?): PartialParagraphStyle {
        val targetId = styleId?.takeIf { it.isNotBlank() } ?: defaultParagraphStyleId
        val chain = collectStyleChain(targetId)
        var resolved = docDefaultParagraph
        for (def in chain) {
            resolved = def.paragraphStyle.mergeOver(resolved)
        }
        return resolved
    }

    fun resolveRunStyle(styleId: String?): PartialRunStyle {
        val targetId = styleId?.takeIf { it.isNotBlank() } ?: defaultParagraphStyleId
        val chain = collectStyleChain(targetId)
        var resolved = docDefaultRun
        for (def in chain) {
            resolved = def.runStyle.mergeOver(resolved)
        }
        return resolved
    }

    private fun collectStyleChain(styleId: String?): List<DocxStyleDefinition> {
        if (styleId.isNullOrBlank()) return emptyList()
        val visited = HashSet<String>()
        val reversed = ArrayList<DocxStyleDefinition>()
        var cursor: String? = styleId
        while (!cursor.isNullOrBlank() && visited.add(cursor)) {
            val def = styles[cursor]
                ?: styles.entries.firstOrNull { it.key.equals(cursor, ignoreCase = true) }?.value
                ?: break
            reversed.add(def)
            cursor = def.basedOn
        }
        return reversed.asReversed()
    }
}

internal object DocxFontMapper {

    fun parseThemeFontsXml(bytes: ByteArray): DocxThemeFonts {
        var majorLatin: String? = null
        var minorLatin: String? = null
        var inMajorFont = false
        var inMinorFont = false
        runCatching {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setInput(ByteArrayInputStream(bytes), "UTF-8")
            }
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                        "majorFont" -> inMajorFont = true
                        "minorFont" -> inMinorFont = true
                        "latin" -> {
                            val typeface = parser.getAttributeValue(null, "typeface")?.trim()
                            if (!typeface.isNullOrBlank()) {
                                if (inMajorFont && majorLatin == null) majorLatin = typeface
                                if (inMinorFont && minorLatin == null) minorLatin = typeface
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                        "majorFont" -> inMajorFont = false
                        "minorFont" -> inMinorFont = false
                    }
                }
                event = parser.next()
            }
        }
        return DocxThemeFonts(majorLatin = majorLatin, minorLatin = minorLatin)
    }

    fun resolveThemeFont(themeAttr: String?, themeFonts: DocxThemeFonts): String? {
        val norm = themeAttr?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (norm.isEmpty()) return null
        return when {
            norm.startsWith("major") -> themeFonts.majorLatin
            norm.startsWith("minor") -> themeFonts.minorLatin
            else -> null
        }
    }

    fun resolveImportedFont(
        ascii: String?,
        hAnsi: String?,
        cs: String?,
        eastAsia: String?,
        asciiTheme: String?,
        hAnsiTheme: String?,
        themeFonts: DocxThemeFonts
    ): String? {
        val raw = ascii?.takeIf { it.isNotBlank() }
            ?: hAnsi?.takeIf { it.isNotBlank() }
            ?: resolveThemeFont(asciiTheme, themeFonts)
            ?: resolveThemeFont(hAnsiTheme, themeFonts)
            ?: cs?.takeIf { it.isNotBlank() }
            ?: eastAsia?.takeIf { it.isNotBlank() }
            ?: return null
        return mapImportedFontFamily(raw)
    }

    /**
     * Maps imported OOXML font families onto WordStudio's bundled typefaces,
     * preserving the 6 specific font rules before general serif/sans rules.
     */
    fun mapImportedFontFamily(rawFont: String): String {
        val norm = rawFont.lowercase(Locale.ROOT).trim()
        return when {
            norm.contains("cambria sans") -> DocumentFonts.CAMBRIA_SANS
            norm.contains("dune") -> DocumentFonts.DUNE_RISE
            norm.contains("times") -> DocumentFonts.TIMES
            norm.contains("arial narrow") -> DocumentFonts.ARIAL_NARROW
            norm.contains("arial black") -> DocumentFonts.ARIAL_BLACK
            norm.contains("arial") -> DocumentFonts.ARIAL
            norm.contains("jetbrains") -> DocumentFonts.JETBRAINS_MONO
            norm.contains("mono") || norm.contains("courier") || norm.contains("consolas") -> DocumentFonts.MONO
            norm.contains("georgia") || norm.contains("merriweather") -> DocumentFonts.MERRIWEATHER
            norm.contains("lora") || norm.contains("cambria") ||
                norm.contains("garamond") || norm.contains("palatino") || norm.contains("book antiqua") ||
                norm.contains("serif") -> DocumentFonts.LORA
            norm.contains("helvetica") || norm.contains("inter") ||
                norm.contains("roboto") || norm.contains("verdana") || norm.contains("tahoma") ||
                norm.contains("segoe") || norm.contains("sans") -> DocumentFonts.INTER
            else -> DocumentFonts.CALIBRI
        }
    }
}

internal data class PendingDrawingAnchor(
    val localPath: String,
    val cxEmu: Long,
    val cyEmu: Long,
    val wrapMode: ImageWrapMode,
    val behindDoc: Boolean,
    val wrapMarginDp: Float,
    val opacity: Float,
    val paragraphAlignment: TextAlignment,
    val relativeFromH: String,
    val posOffsetHEmu: Long?,
    val alignH: String?,
    val pctPosHThousandths: Int?,
    val relativeFromV: String,
    val posOffsetVEmu: Long?,
    val alignV: String?,
    val pctPosVThousandths: Int?,
    val simplePos: Boolean,
    val simplePosXEmu: Long?,
    val simplePosYEmu: Long?,
    val anchorParagraphYOnPagePt: Float
)

internal data class ResolvedImageGeometry(
    val widthDp: Float,
    val heightDp: Float,
    val offsetXFraction: Float,
    val offsetYDp: Float,
    val alignment: TextAlignment
)

internal object DocxAnchorPositionResolver {
    private const val EMUS_PER_PT = 12700f

    fun resolveGeometry(
        anchor: PendingDrawingAnchor,
        pageSetup: PageSetup,
        naturalWidthPx: Int,
        naturalHeightPx: Int
    ): ResolvedImageGeometry {
        val aspect = if (naturalHeightPx > 0) {
            (naturalWidthPx.toFloat() / naturalHeightPx.toFloat()).coerceIn(0.15f, 6.0f)
        } else {
            1.333f
        }

        val pageWidthPt = pageSetup.effectiveWidthPt.coerceAtLeast(300f)
        val pageHeightPt = pageSetup.effectiveHeightPt.coerceAtLeast(400f)
        val leftMarginPt = pageSetup.resolvedLeftMarginPt
        val topMarginPt = pageSetup.resolvedTopMarginPt
        val usableWidthPt = pageSetup.usableWidthPt.coerceAtLeast(180f)
        val usableHeightPt = pageSetup.usableHeightPt.coerceAtLeast(220f)

        val isPageRelativeBehind = anchor.wrapMode == ImageWrapMode.BEHIND &&
            (anchor.relativeFromH.equals("page", ignoreCase = true) ||
                anchor.relativeFromV.equals("page", ignoreCase = true))

        val maxW = if (isPageRelativeBehind) pageWidthPt else usableWidthPt
        val maxH = if (isPageRelativeBehind) pageHeightPt else usableHeightPt

        var wDp = if (anchor.cxEmu > 0L) anchor.cxEmu.toFloat() / EMUS_PER_PT else 200f
        var hDp = if (anchor.cyEmu > 0L) anchor.cyEmu.toFloat() / EMUS_PER_PT else (wDp / aspect)

        // Preserve exact aspect ratio if scaling down into page/printable bounds
        if (wDp > maxW || hDp > maxH) {
            val scale = minOf(maxW / wDp.coerceAtLeast(1f), maxH / hDp.coerceAtLeast(1f))
            wDp *= scale
            hDp *= scale
        }
        wDp = wDp.coerceIn(24f, maxW)
        hDp = hDp.coerceIn(20f, maxH)

        if (!anchor.wrapMode.isFloating) {
            return ResolvedImageGeometry(
                widthDp = wDp,
                heightDp = hDp,
                offsetXFraction = 0.5f,
                offsetYDp = 0f,
                alignment = anchor.paragraphAlignment
            )
        }

        val slackX = (usableWidthPt - wDp).coerceAtLeast(1f)
        val offsetXFraction = resolveHorizontalFraction(
            anchor = anchor,
            widthPt = wDp,
            pageWidthPt = pageWidthPt,
            leftMarginPt = leftMarginPt,
            usableWidthPt = usableWidthPt,
            slackX = slackX
        )

        val offsetYDp = resolveVerticalOffsetDp(
            anchor = anchor,
            heightPt = hDp,
            pageHeightPt = pageHeightPt,
            topMarginPt = topMarginPt,
            usableHeightPt = usableHeightPt
        )

        val resolvedAlignment = when {
            anchor.alignH.equals("left", ignoreCase = true) -> TextAlignment.LEFT
            anchor.alignH.equals("right", ignoreCase = true) -> TextAlignment.RIGHT
            anchor.alignH.equals("center", ignoreCase = true) -> TextAlignment.CENTER
            offsetXFraction <= 0.2f -> TextAlignment.LEFT
            offsetXFraction >= 0.8f -> TextAlignment.RIGHT
            else -> TextAlignment.CENTER
        }

        return ResolvedImageGeometry(
            widthDp = wDp,
            heightDp = hDp,
            offsetXFraction = offsetXFraction,
            offsetYDp = offsetYDp,
            alignment = resolvedAlignment
        )
    }

    private fun resolveHorizontalFraction(
        anchor: PendingDrawingAnchor,
        widthPt: Float,
        pageWidthPt: Float,
        leftMarginPt: Float,
        usableWidthPt: Float,
        slackX: Float
    ): Float {
        val pageSlackX = (pageWidthPt - widthPt).coerceAtLeast(1f)
        val isPageWide = widthPt >= usableWidthPt

        if (anchor.simplePos && anchor.simplePosXEmu != null) {
            val xPt = anchor.simplePosXEmu.toFloat() / EMUS_PER_PT
            return if (isPageWide) {
                (xPt / pageSlackX).coerceIn(0f, 1f)
            } else {
                ((xPt - leftMarginPt) / slackX).coerceIn(0f, 1f)
            }
        }

        val relH = anchor.relativeFromH.lowercase(Locale.ROOT)
        anchor.alignH?.lowercase(Locale.ROOT)?.let { align ->
            if (isPageWide) {
                return when (align) {
                    "left", "inside" -> 0f
                    "right", "outside" -> 1f
                    else -> 0.5f
                }
            }
            val xFromMarginPt = when (relH) {
                "page" -> when (align) {
                    "left", "inside" -> -leftMarginPt
                    "right", "outside" -> (pageWidthPt - widthPt) - leftMarginPt
                    else -> ((pageWidthPt - widthPt) / 2f) - leftMarginPt
                }
                else -> when (align) {
                    "left", "inside" -> 0f
                    "right", "outside" -> (usableWidthPt - widthPt).coerceAtLeast(0f)
                    else -> (usableWidthPt - widthPt).coerceAtLeast(0f) / 2f
                }
            }
            return (xFromMarginPt / slackX).coerceIn(0f, 1f)
        }

        anchor.pctPosHThousandths?.let { pct ->
            val ratio = (pct / 100000f).coerceIn(0f, 1f)
            return if (isPageWide) {
                ratio
            } else if (relH == "page") {
                val xFromPage = ratio * pageWidthPt
                ((xFromPage - leftMarginPt) / slackX).coerceIn(0f, 1f)
            } else {
                ratio
            }
        }

        anchor.posOffsetHEmu?.let { rawEmu ->
            val offsetPt = rawEmu.toFloat() / EMUS_PER_PT
            if (isPageWide) {
                val xFromPagePt = when (relH) {
                    "page", "leftmargin" -> offsetPt
                    "rightmargin" -> leftMarginPt + usableWidthPt + offsetPt
                    else -> leftMarginPt + offsetPt
                }
                return (xFromPagePt / pageSlackX).coerceIn(0f, 1f)
            }
            val xFromMarginPt = when (relH) {
                "page", "leftmargin" -> offsetPt - leftMarginPt
                "rightmargin" -> usableWidthPt + offsetPt
                else -> offsetPt // margin, column, character
            }
            return (xFromMarginPt / slackX).coerceIn(0f, 1f)
        }

        return when (anchor.paragraphAlignment) {
            TextAlignment.LEFT -> 0f
            TextAlignment.RIGHT -> 1f
            else -> 0.5f
        }
    }

    private fun resolveVerticalOffsetDp(
        anchor: PendingDrawingAnchor,
        heightPt: Float,
        pageHeightPt: Float,
        topMarginPt: Float,
        usableHeightPt: Float
    ): Float {
        val minY = if (anchor.wrapMode == ImageWrapMode.BEHIND) -topMarginPt else 0f
        val maxY = (pageHeightPt - topMarginPt - (heightPt * 0.2f)).coerceAtLeast(usableHeightPt)

        if (anchor.simplePos && anchor.simplePosYEmu != null) {
            val yPt = (anchor.simplePosYEmu.toFloat() / EMUS_PER_PT) - topMarginPt
            return yPt.coerceIn(minY, maxY)
        }

        val relV = anchor.relativeFromV.lowercase(Locale.ROOT)
        anchor.alignV?.lowercase(Locale.ROOT)?.let { align ->
            val yFromMargin = when (relV) {
                "page" -> when (align) {
                    "top", "inside" -> -topMarginPt
                    "bottom", "outside" -> (pageHeightPt - heightPt) - topMarginPt
                    else -> ((pageHeightPt - heightPt) / 2f) - topMarginPt
                }
                else -> when (align) {
                    "top", "inside" -> 0f
                    "bottom", "outside" -> (usableHeightPt - heightPt).coerceAtLeast(0f)
                    else -> (usableHeightPt - heightPt).coerceAtLeast(0f) / 2f
                }
            }
            return yFromMargin.coerceIn(minY, maxY)
        }

        anchor.pctPosVThousandths?.let { pct ->
            val ratio = (pct / 100000f).coerceIn(0f, 1f)
            val yFromMargin = if (relV == "page") {
                (ratio * pageHeightPt) - topMarginPt
            } else {
                ratio * usableHeightPt
            }
            return yFromMargin.coerceIn(minY, maxY)
        }

        anchor.posOffsetVEmu?.let { rawEmu ->
            val offsetPt = rawEmu.toFloat() / EMUS_PER_PT
            val yFromMargin = when (relV) {
                "page", "topmargin" -> offsetPt - topMarginPt
                "bottommargin" -> usableHeightPt + offsetPt
                "paragraph", "line" -> anchor.anchorParagraphYOnPagePt + offsetPt
                else -> offsetPt // margin
            }
            return yFromMargin.coerceIn(minY, maxY)
        }

        return anchor.anchorParagraphYOnPagePt.coerceIn(0f, maxY)
    }
}
