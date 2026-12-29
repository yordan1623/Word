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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AccentZoomGreen
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WorkspaceStatusText

@Composable
fun WordStatusBar(
    currentPage: Int,
    totalPages: Int,
    cursorLine: Int,
    cursorColumn: Int,
    wordCount: Int,
    language: String,
    zoomPercent: Int,
    onCursorPositionClick: () -> Unit,
    onWordCountClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onToggleReadingMode: () -> Unit,
    onToggleFocusMode: () -> Unit,
    onSearchClick: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onResetZoom: () -> Unit,
    isCompactLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val cursorPosCd = stringResource(R.string.cd_cursor_position)
    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.statusBarBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = palette.statusBarDivider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(start = if (isCompactLandscape) 6.dp else 8.dp, end = if (isCompactLandscape) 2.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left metadata: Pág. 1/2 | Lín 3, Col 14 | 245 pal. | Español
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Pág. $currentPage/$totalPages",
                    color = WorkspaceStatusText,
                    fontSize = 11.sp,
                    maxLines = 1
                )
                Text(text = "|", color = Color(0xFF5A5E68), fontSize = 11.sp)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(
                            onClickLabel = cursorPosCd,
                            onClick = onCursorPositionClick
                        )
                        .padding(horizontal = 3.dp, vertical = 4.dp)
                        .testTag("status_cursor_position"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Lín $cursorLine, Col $cursorColumn",
                        color = WorkspaceStatusText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Text(text = "|", color = Color(0xFF5A5E68), fontSize = 11.sp)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onWordCountClick)
                        .padding(horizontal = 3.dp, vertical = 4.dp)
                        .testTag("status_word_count"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$wordCount pal.",
                        color = WorkspaceStatusText,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
                if (!isCompactLandscape) {
                    Text(text = "|", color = Color(0xFF5A5E68), fontSize = 11.sp)
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onLanguageClick)
                            .padding(horizontal = 3.dp, vertical = 4.dp)
                            .testTag("status_language"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = language,
                            color = WorkspaceStatusText.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Right Controls: Reading | Focus | Search | - | + | [100%]
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleReadingMode,
                    modifier = Modifier.testTag("status_reading_mode")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = stringResource(R.string.cd_reading_mode),
                        tint = WorkspaceStatusText,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onToggleFocusMode,
                    modifier = Modifier.testTag("status_focus_mode")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = stringResource(R.string.cd_focus_mode),
                        tint = WorkspaceStatusText,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("status_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = WorkspaceStatusText,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onZoomOut,
                    modifier = Modifier.testTag("status_zoom_out")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = stringResource(R.string.cd_zoom_out),
                        tint = AccentZoomGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onZoomIn,
                    modifier = Modifier.testTag("status_zoom_in")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_zoom_in),
                        tint = AccentZoomGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onResetZoom)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("status_zoom_reset"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "[$zoomPercent%]",
                        color = WorkspaceStatusText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
