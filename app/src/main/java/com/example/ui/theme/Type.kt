package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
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
        MERRIWEATHER -> MerriweatherFontFamily
        LORA -> LoraFontFamily
        MONO -> RobotoMonoFontFamily
        JETBRAINS_MONO -> JetBrainsMonoFontFamily
        else -> when {
            name.equals("serif", ignoreCase = true) -> MerriweatherFontFamily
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
