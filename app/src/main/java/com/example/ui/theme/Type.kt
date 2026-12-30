package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

// Bundled local Google Fonts (static Regular .ttf files).
// Register ONLY FontWeight.Normal so Compose's FontSynthesis.All automatically synthesizes
// crisp Bold (700) and Italic glyphs whenever Bold/Italic formatting is applied.
// Mapping FontWeight.Bold to a static Regular .ttf disables Compose weight synthesis!
val CarlitoFontFamily = FontFamily(
    Font(R.font.carlito, FontWeight.Normal)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal)
)

val MerriweatherFontFamily = FontFamily(
    Font(R.font.merriweather, FontWeight.Normal)
)

val LoraFontFamily = FontFamily(
    Font(R.font.lora, FontWeight.Normal)
)

val RobotoMonoFontFamily = FontFamily(
    Font(R.font.roboto_mono, FontWeight.Normal)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

val ArialFontFamily = FontFamily(
    Font(R.font.arial_regular, FontWeight.Normal),
    Font(R.font.arial_bold, FontWeight.Bold),
    Font(R.font.arial_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.arial_bold_italic, FontWeight.Bold, FontStyle.Italic)
)

val ArialNarrowFontFamily = FontFamily(
    Font(R.font.arial_narrow_regular, FontWeight.Normal),
    Font(R.font.arial_narrow_bold, FontWeight.Bold),
    Font(R.font.arial_narrow_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.arial_narrow_bold_italic, FontWeight.Bold, FontStyle.Italic)
)

val TimesFontFamily = FontFamily(
    Font(R.font.times_regular, FontWeight.Normal),
    Font(R.font.times_italic, FontWeight.Normal, FontStyle.Italic)
)

val CambriaSansFontFamily = FontFamily(
    Font(R.font.cambria_sans_regular, FontWeight.Normal),
    Font(R.font.cambria_sans_bold, FontWeight.Bold)
)

val ArialBlackFontFamily = FontFamily(
    Font(R.font.arial_black, FontWeight.Normal)
)

val GeorgiaFontFamily = FontFamily(
    Font(R.font.georgia, FontWeight.Normal)
)

val DuneRiseFontFamily = FontFamily(
    Font(R.font.dune_rise, FontWeight.Normal)
)

enum class FontCategory(val label: String, val shortLabel: String) {
    SANS_SERIF("Sans-serif", "Sans"),
    SERIF("Serif", "Serif"),
    MONOSPACE("Monospace", "Mono")
}

data class DocumentFontSpec(
    val id: String,
    val displayName: String,
    val category: FontCategory,
    val sampleText: String = "AaBb 123"
)

object DocumentFonts {
    const val CALIBRI = "Calibri"
    const val INTER = "Inter"
    const val MERRIWEATHER = "Georgia"
    const val LORA = "Lora"
    const val MONO = "Consolas"
    const val JETBRAINS_MONO = "JetBrains Mono"
    const val ARIAL = "Arial"
    const val ARIAL_NARROW = "Arial Narrow"
    const val ARIAL_BLACK = "Arial Black"
    const val TIMES = "Times New Roman"
    const val CAMBRIA_SANS = "Cambria Sans"
    const val DUNE_RISE = "Dune Rise"

    val catalog: List<DocumentFontSpec> = listOf(
        DocumentFontSpec(
            id = CALIBRI,
            displayName = "Calibri",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = INTER,
            displayName = "Inter",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = MERRIWEATHER,
            displayName = "Georgia",
            category = FontCategory.SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = LORA,
            displayName = "Lora",
            category = FontCategory.SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = ARIAL,
            displayName = "Arial",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = ARIAL_NARROW,
            displayName = "Arial Narrow",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = ARIAL_BLACK,
            displayName = "Arial Black",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = TIMES,
            displayName = "Times New Roman",
            category = FontCategory.SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = CAMBRIA_SANS,
            displayName = "Cambria Sans",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = DUNE_RISE,
            displayName = "Dune Rise",
            category = FontCategory.SANS_SERIF,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = MONO,
            displayName = "Consolas",
            category = FontCategory.MONOSPACE,
            sampleText = "AaBb 123"
        ),
        DocumentFontSpec(
            id = JETBRAINS_MONO,
            displayName = "JetBrains Mono",
            category = FontCategory.MONOSPACE,
            sampleText = "AaBb 123"
        )
    )

    val availableFamilies: List<String> = catalog.map { it.id }

    fun specOf(name: String): DocumentFontSpec =
        catalog.firstOrNull { it.id.equals(name, ignoreCase = true) } ?: catalog.first()

    fun categoryOf(name: String): FontCategory = specOf(name).category

    fun defaultFontFor(category: FontCategory): String = when (category) {
        FontCategory.SANS_SERIF -> CALIBRI
        FontCategory.SERIF -> MERRIWEATHER
        FontCategory.MONOSPACE -> MONO
    }

    fun resolve(name: String): FontFamily = when (name) {
        CALIBRI -> CarlitoFontFamily
        INTER -> InterFontFamily
        MERRIWEATHER -> GeorgiaFontFamily
        ARIAL -> ArialFontFamily
        ARIAL_NARROW -> ArialNarrowFontFamily
        ARIAL_BLACK -> ArialBlackFontFamily
        TIMES -> TimesFontFamily
        CAMBRIA_SANS -> CambriaSansFontFamily
        DUNE_RISE -> DuneRiseFontFamily
        LORA -> LoraFontFamily
        MONO -> RobotoMonoFontFamily
        JETBRAINS_MONO -> JetBrainsMonoFontFamily
        else -> when {
            name.equals("serif", ignoreCase = true) -> GeorgiaFontFamily
            name.equals("monospace", ignoreCase = true) -> RobotoMonoFontFamily
            else -> CarlitoFontFamily
        }
    }
}

val WordStudioTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = CarlitoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp
    )
)
