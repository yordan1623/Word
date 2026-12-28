package com.example.presentation.input

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.command.CommandSource
import com.example.domain.command.EditorCommand
import com.example.domain.command.EditorCommandDispatcher
import com.example.ui.theme.LocalWordPalette

enum class ShortcutCategory(val labelEs: String) {
    FORMATTING("Formato de texto"),
    HISTORY("Historial"),
    EDIT_AND_SEARCH("Edición y búsqueda"),
    NAVIGATION("Navegación rápida"),
    VIEW("Vista y productividad")
}

/**
 * Platform modifier profile: automatically detects Apple/Meta-style hardware layouts
 * while accepting BOTH Ctrl (Windows/Linux/Android/ChromeOS) and Cmd/Meta (macOS/iOS keyboards)
 * seamlessly at runtime.
 */
enum class ModifierPlatformStyle(val primaryLabel: String) {
    CTRL("Ctrl"),
    CMD("⌘")
}

/**
 * Decoupled keyboard shortcut descriptor mapping a key combination to an [EditorCommand].
 */
data class ShortcutBinding(
    val key: Key,
    val requirePrimaryModifier: Boolean = true,
    val requireShift: Boolean = false,
    val requireAlt: Boolean = false,
    val command: EditorCommand,
    val labelEs: String,
    val category: ShortcutCategory,
    val keyDisplay: String
) {
    fun formatCombo(style: ModifierPlatformStyle): String {
        val parts = mutableListOf<String>()
        if (requirePrimaryModifier) parts += style.primaryLabel
        if (requireAlt) parts += "Alt"
        if (requireShift) parts += "Shift"
        parts += keyDisplay
        return parts.joinToString("+")
    }
}

/**
 * Extensible, UI-decoupled registry of physical keyboard shortcuts.
 * New shortcuts can be registered dynamically without modifying any Composable code.
 */
class ShortcutRegistry(
    initialBindings: List<ShortcutBinding> = defaultBindings()
) {
    private val mutableBindings = initialBindings.toMutableList()

    val bindings: List<ShortcutBinding>
        get() = mutableBindings.toList()

    fun register(binding: ShortcutBinding): ShortcutRegistry {
        mutableBindings.removeAll {
            it.key == binding.key &&
                it.requirePrimaryModifier == binding.requirePrimaryModifier &&
                it.requireShift == binding.requireShift &&
                it.requireAlt == binding.requireAlt
        }
        mutableBindings.add(binding)
        return this
    }

    /**
     * Resolves a physical key press into a matching [ShortcutBinding] (or null if unhandled).
     * Accepts either Ctrl or Meta (Cmd) as the primary modifier so both Android/PC and macOS
     * Bluetooth keyboards work out of the box.
     */
    fun resolve(
        key: Key,
        isCtrlPressed: Boolean,
        isMetaPressed: Boolean,
        isShiftPressed: Boolean,
        isAltPressed: Boolean
    ): ShortcutBinding? {
        val primaryPressed = isCtrlPressed || isMetaPressed
        return mutableBindings.firstOrNull { binding ->
            binding.key == key &&
                binding.requirePrimaryModifier == primaryPressed &&
                binding.requireShift == isShiftPressed &&
                binding.requireAlt == isAltPressed
        }
    }

    companion object {
        fun detectPlatformStyle(): ModifierPlatformStyle {
            val brand = (Build.BRAND ?: "").lowercase()
            val model = (Build.MODEL ?: "").lowercase()
            return if (brand.contains("apple") || model.contains("mac")) {
                ModifierPlatformStyle.CMD
            } else {
                ModifierPlatformStyle.CTRL
            }
        }

        fun defaultBindings(): List<ShortcutBinding> = listOf(
            // --- Text Formatting ---
            ShortcutBinding(Key.B, true, false, false, EditorCommand.ToggleBold, "Negrita", ShortcutCategory.FORMATTING, "B"),
            ShortcutBinding(Key.I, true, false, false, EditorCommand.ToggleItalic, "Cursiva", ShortcutCategory.FORMATTING, "I"),
            ShortcutBinding(Key.U, true, false, false, EditorCommand.ToggleUnderline, "Subrayado", ShortcutCategory.FORMATTING, "U"),
            ShortcutBinding(Key.X, true, true, false, EditorCommand.ToggleStrikethrough, "Tachado", ShortcutCategory.FORMATTING, "X"),
            ShortcutBinding(Key.Backslash, true, false, false, EditorCommand.ClearFormatting, "Borrar formato", ShortcutCategory.FORMATTING, "\\"),
            ShortcutBinding(Key.Period, true, true, false, EditorCommand.StepFontSize(1f), "Aumentar fuente", ShortcutCategory.FORMATTING, "."),
            ShortcutBinding(Key.Comma, true, true, false, EditorCommand.StepFontSize(-1f), "Reducir fuente", ShortcutCategory.FORMATTING, ","),

            // --- History ---
            ShortcutBinding(Key.Z, true, false, false, EditorCommand.Undo, "Deshacer", ShortcutCategory.HISTORY, "Z"),
            ShortcutBinding(Key.Y, true, false, false, EditorCommand.Redo, "Rehacer", ShortcutCategory.HISTORY, "Y"),
            ShortcutBinding(Key.Z, true, true, false, EditorCommand.Redo, "Rehacer (Shift+Z)", ShortcutCategory.HISTORY, "Z"),

            // --- Edit & Search ---
            ShortcutBinding(Key.F, true, false, false, EditorCommand.OpenFind, "Buscar en documento", ShortcutCategory.EDIT_AND_SEARCH, "F"),
            ShortcutBinding(Key.H, true, false, false, EditorCommand.OpenReplace, "Buscar y reemplazar", ShortcutCategory.EDIT_AND_SEARCH, "H"),
            ShortcutBinding(Key.A, true, false, false, EditorCommand.SelectAll, "Seleccionar todo", ShortcutCategory.EDIT_AND_SEARCH, "A"),
            ShortcutBinding(Key.S, true, false, false, EditorCommand.SaveDocument, "Guardar documento", ShortcutCategory.EDIT_AND_SEARCH, "S"),

            // --- Fast Navigation ---
            ShortcutBinding(Key.MoveHome, false, false, false, EditorCommand.MoveToLineStart, "Inicio de línea", ShortcutCategory.NAVIGATION, "Home"),
            ShortcutBinding(Key.MoveEnd, false, false, false, EditorCommand.MoveToLineEnd, "Fin de línea", ShortcutCategory.NAVIGATION, "End"),
            ShortcutBinding(Key.MoveHome, true, false, false, EditorCommand.MoveToDocumentStart, "Inicio del documento", ShortcutCategory.NAVIGATION, "Home"),
            ShortcutBinding(Key.MoveEnd, true, false, false, EditorCommand.MoveToDocumentEnd, "Fin del documento", ShortcutCategory.NAVIGATION, "End"),
            ShortcutBinding(Key.DirectionLeft, true, false, false, EditorCommand.JumpWordLeft, "Saltar palabra izquierda", ShortcutCategory.NAVIGATION, "←"),
            ShortcutBinding(Key.DirectionRight, true, false, false, EditorCommand.JumpWordRight, "Saltar palabra derecha", ShortcutCategory.NAVIGATION, "→"),
            ShortcutBinding(Key.DirectionLeft, false, false, true, EditorCommand.JumpWordLeft, "Saltar palabra izquierda (Alt)", ShortcutCategory.NAVIGATION, "←"),
            ShortcutBinding(Key.DirectionRight, false, false, true, EditorCommand.JumpWordRight, "Saltar palabra derecha (Alt)", ShortcutCategory.NAVIGATION, "→"),

            // --- View & Productivity ---
            ShortcutBinding(Key.Equals, true, false, false, EditorCommand.StepZoom(10), "Acercar zoom", ShortcutCategory.VIEW, "+"),
            ShortcutBinding(Key.Plus, true, false, false, EditorCommand.StepZoom(10), "Acercar zoom", ShortcutCategory.VIEW, "+"),
            ShortcutBinding(Key.Minus, true, false, false, EditorCommand.StepZoom(-10), "Alejar zoom", ShortcutCategory.VIEW, "-"),
            ShortcutBinding(Key.Zero, true, false, false, EditorCommand.SetZoom(100), "Zoom 100%", ShortcutCategory.VIEW, "0"),
            ShortcutBinding(Key.D, true, true, false, EditorCommand.ToggleDarkMode, "Alternar Modo Oscuro", ShortcutCategory.VIEW, "D"),
            ShortcutBinding(Key.F, true, true, false, EditorCommand.ToggleFocusMode, "Alternar Modo Enfoque", ShortcutCategory.VIEW, "F"),
            ShortcutBinding(Key.M, true, true, false, EditorCommand.ToggleVoiceDictation, "Dictado por voz", ShortcutCategory.VIEW, "M"),
            ShortcutBinding(Key.Slash, true, false, false, EditorCommand.ShowShortcutsHelp, "Guía de atajos y gestos", ShortcutCategory.VIEW, "/")
        )
    }
}

/**
 * Reusable focus-aware wrapper composable that intercepts physical hardware keyboard shortcuts
 * and routes them into [EditorCommandDispatcher].
 *
 * Focus safety:
 * - When [enabled] is false (e.g., while typing in the Find/Replace bar or an open modal dialog),
 *   all character/formatting/navigation shortcuts pass through untouched to the active input field.
 * - Pressing [Key.Escape] always invokes [onEscape] if provided to dismiss overlays cleanly.
 */
@Composable
fun EditorKeyboardShortcutScope(
    enabled: Boolean,
    registry: ShortcutRegistry,
    dispatcher: EditorCommandDispatcher,
    onEscape: (() -> Unit)? = null,
    onShortcutTriggered: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentDispatcher by rememberUpdatedState(dispatcher)
    val currentOnEscape by rememberUpdatedState(onEscape)
    val currentOnTriggered by rememberUpdatedState(onShortcutTriggered)
    val platformStyle = ShortcutRegistry.detectPlatformStyle()

    Box(
        modifier = modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

            if (keyEvent.key == Key.Escape && currentOnEscape != null) {
                currentOnEscape?.invoke()
                return@onPreviewKeyEvent true
            }

            if (!currentEnabled) return@onPreviewKeyEvent false

            val matched = registry.resolve(
                key = keyEvent.key,
                isCtrlPressed = keyEvent.isCtrlPressed,
                isMetaPressed = keyEvent.isMetaPressed,
                isShiftPressed = keyEvent.isShiftPressed,
                isAltPressed = keyEvent.isAltPressed
            ) ?: return@onPreviewKeyEvent false

            currentDispatcher.dispatch(matched.command, CommandSource.KEYBOARD_SHORTCUT)
            currentOnTriggered("${matched.formatCombo(platformStyle)} · ${matched.labelEs}")
            true
        }
    ) {
        content()
    }
}

private data class GestureGuideItem(
    val gestureEs: String,
    val actionEs: String
)

private val TouchGestureGuideItems = listOf(
    GestureGuideItem("Doble toque en texto", "Seleccionar palabra rápida + menú flotante"),
    GestureGuideItem("Triple toque en texto", "Seleccionar párrafo completo"),
    GestureGuideItem("Deslizar izquierda (2 dedos)", "Deshacer rápido"),
    GestureGuideItem("Deslizar derecha (2 dedos)", "Rehacer rápido"),
    GestureGuideItem("Pellizcar con 2 dedos", "Ajustar zoom de página suavemente"),
    GestureGuideItem("Mantener presionado", "Abrir menú contextual flotante (Copiar, Pegar, Formato)")
)

@Composable
fun ShortcutsAndGesturesDialog(
    registry: ShortcutRegistry,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    val grouped = registry.bindings
        .distinctBy { it.labelEs }
        .groupBy { it.category }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("shortcuts_gestures_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Keyboard,
                    contentDescription = null,
                    tint = palette.ribbonAccentText,
                    modifier = Modifier.size(22.dp)
                )
                Text("Atajos de teclado y gestos", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TouchApp,
                            contentDescription = null,
                            tint = palette.ribbonAccentText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Gestos táctiles rápidos",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.ribbonAccentText
                        )
                    }
                }
                items(TouchGestureGuideItems) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.actionEs,
                            fontSize = 12.sp,
                            color = palette.ribbonIconDefault,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = palette.ribbonSurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, palette.ribbonBorder)
                        ) {
                            Text(
                                text = item.gestureEs,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ribbonAccentText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    HorizontalDivider(color = palette.ribbonBorder)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Teclado físico (Ctrl / ⌘ Cmd)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ribbonAccentText
                    )
                }

                ShortcutCategory.entries.forEach { category ->
                    val itemsForCategory = grouped[category].orEmpty()
                    if (itemsForCategory.isNotEmpty()) {
                        item {
                            Text(
                                text = category.labelEs,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ribbonIconMuted,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(itemsForCategory) { binding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = binding.labelEs,
                                    fontSize = 12.sp,
                                    color = palette.ribbonIconDefault,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .background(palette.ribbonSurfaceElevated, RoundedCornerShape(5.dp))
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = if (binding.requirePrimaryModifier) {
                                                "Ctrl/⌘+" + (if (binding.requireShift) "Shift+" else "") + binding.keyDisplay
                                            } else {
                                                binding.formatCombo(ModifierPlatformStyle.CTRL)
                                            },
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ribbonAccentText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido")
            }
        }
    )
}
