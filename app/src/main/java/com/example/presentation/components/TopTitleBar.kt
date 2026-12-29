package com.example.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.presentation.state.SaveStatus
import com.example.ui.theme.AccentSaveSuccess
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueLight
import com.example.ui.theme.WordBlueOnPrimary

@Composable
fun TopTitleBar(
    documentTitle: String,
    saveStatus: SaveStatus,
    canUndo: Boolean,
    canRedo: Boolean,
    isDarkMode: Boolean,
    isDictating: Boolean,
    onNewDocument: () -> Unit,
    onSaveDocument: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleDictation: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onTitleClick: () -> Unit,
    onOpenLibrary: () -> Unit,
    showSidePanelToggle: Boolean = false,
    isSidePanelOpen: Boolean = false,
    isCompactLandscape: Boolean = false,
    onToggleSidePanel: () -> Unit = {},
    isAiActive: Boolean = false,
    onOpenAi: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val statusLabel = when (saveStatus) {
        SaveStatus.SAVED -> stringResource(R.string.status_saved)
        SaveStatus.SAVING -> stringResource(R.string.status_saving)
        SaveStatus.UNSAVED -> stringResource(R.string.status_unsaved)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.chromeTopStart, palette.chromeTopEnd)
                )
            )
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 4.dp, vertical = if (isCompactLandscape) 0.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Quick Access Toolbar (Optional Tablet Side Panel Toggle + New, Save, Undo, Redo)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showSidePanelToggle) {
                IconButton(
                    onClick = onToggleSidePanel,
                    modifier = Modifier.testTag("qat_toggle_side_panel")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ViewSidebar,
                        contentDescription = stringResource(R.string.cd_toggle_side_panel),
                        tint = if (isSidePanelOpen) AccentSaveSuccess else WordBlueOnPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onNewDocument,
                modifier = Modifier.testTag("qat_new_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = stringResource(R.string.cd_new_document),
                    tint = WordBlueOnPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onSaveDocument,
                modifier = Modifier.testTag("qat_save_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Save,
                    contentDescription = stringResource(R.string.cd_save_document),
                    tint = if (saveStatus == SaveStatus.UNSAVED) AccentSaveSuccess else WordBlueOnPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.testTag("qat_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.cd_undo),
                    tint = if (canUndo) WordBlueOnPrimary else WordBlueOnPrimary.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.testTag("qat_redo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = stringResource(R.string.cd_redo),
                    tint = if (canRedo) WordBlueOnPrimary else WordBlueOnPrimary.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Centered Document Title + Save State Pill
        Box(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onTitleClick)
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("document_title_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = documentTitle,
                    color = WordBlueOnPrimary,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = " - $statusLabel",
                    color = WordBlueOnPrimary.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    maxLines = 1
                )
            }
        }

        // Right Quick Actions: AI Assistant + Voice Dictation + Dark Mode Toggle + Local Document Library
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onOpenAi,
                modifier = Modifier.testTag("qat_ai_assistant_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = stringResource(
                        if (isAiActive) R.string.cd_ai_assistant else R.string.cd_ai_settings
                    ),
                    tint = if (isAiActive) AccentSaveSuccess else WordBlueOnPrimary.copy(alpha = 0.78f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onToggleDictation,
                modifier = Modifier.testTag("qat_voice_dictation_button")
            ) {
                Icon(
                    imageVector = if (isDictating) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(
                        if (isDictating) R.string.cd_stop_dictation else R.string.cd_voice_dictation
                    ),
                    tint = if (isDictating) Color(0xFFFF6B6B) else WordBlueOnPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onToggleDarkMode,
                modifier = Modifier.testTag("qat_dark_mode_toggle")
            ) {
                Icon(
                    imageVector = if (isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = stringResource(R.string.cd_toggle_dark_mode),
                    tint = if (isDarkMode) Color(0xFFFFD54F) else WordBlueOnPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onOpenLibrary,
                modifier = Modifier.testTag("open_library_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isDarkMode) Color(0xFF283548) else WordBlueLight.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = stringResource(R.string.cd_documents_library),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
