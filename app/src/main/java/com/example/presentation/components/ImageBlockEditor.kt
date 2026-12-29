package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.media.DocumentImageStorage
import com.example.domain.engine.ImageLayoutEngine
import com.example.domain.engine.ImageResizeHandle
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.TextAlignment
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueLight
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Unified callbacks for interactive image manipulation on the document canvas
 * and the contextual Image Properties toolbar.
 */
data class ImageEditorCallbacks(
    val onSelectImage: (blockId: String) -> Unit,
    val onDeselectImage: () -> Unit,
    val onCommitGeometry: (blockId: String, widthDp: Float, heightDp: Float, offsetXFraction: Float, offsetYDp: Float) -> Unit,
    val onChangeWrapMode: (blockId: String, wrapMode: ImageWrapMode) -> Unit,
    val onToggleAspectLock: (blockId: String) -> Unit,
    val onChangeWrapMargin: (blockId: String, marginDp: Float) -> Unit,
    val onChangeAlignment: (blockId: String, alignment: TextAlignment) -> Unit,
    val onChangeOpacity: (blockId: String, opacity: Float) -> Unit,
    val onDeleteImage: (blockId: String) -> Unit
)

/** Padding reserved around the image box so 8 selection handles render cleanly without clipping. */
val IMAGE_HANDLE_PAD_DP = 14.dp

/**
 * Pure visual bitmap renderer for an [ImageBlock] — used both inside [InteractiveImageFrame]
 * and for the behind-text layer when [ImageWrapMode.BEHIND] is active.
 */
@Composable
fun DocumentImageVisual(
    image: ImageBlock,
    zoomScale: Float,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(image.localFilePath) {
        DocumentImageStorage.loadScaledBitmap(image.localFilePath, maxDimensionPx = 1280)
    }
    val visualWidth = (image.widthDp * zoomScale).dp
    val visualHeight = (image.heightDp * zoomScale).dp

    Box(
        modifier = modifier
            .size(width = visualWidth, height = visualHeight)
            .alpha(image.opacity.coerceIn(0.15f, 1.0f))
            .clip(RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = image.caption.ifBlank { stringResource(R.string.cd_image_preview) },
                contentScale = if (image.lockAspectRatio) ContentScale.Fit else ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Surface(
                color = Color(0xFFE7ECF4),
                border = BorderStroke(1.dp, Color(0xFFB8C4D6)),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.BrokenImage,
                        contentDescription = stringResource(R.string.cd_image_preview),
                        tint = Color(0xFF6B778C),
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Imagen no disponible",
                        fontSize = 10.sp,
                        color = Color(0xFF6B778C)
                    )
                }
            }
        }
    }
}

/**
 * Interactive image frame supporting:
 * - Tap-to-select
 * - 8 draggable corner & edge resize handles (respecting locked or free aspect ratio)
 * - Two-finger pinch-to-scale gesture
 * - Free 2D dragging inside the page bounds for floating wrap modes (Square, Tight, In Front, Behind)
 * - Live real-time geometry callbacks so surrounding paragraphs dynamically reflow during drags
 */
@Composable
fun InteractiveImageFrame(
    image: ImageBlock,
    isSelected: Boolean,
    zoomScale: Float,
    maxContentWidthDp: Float,
    maxContentHeightDp: Float,
    renderBitmap: Boolean = true,
    onSelect: () -> Unit,
    onLiveGeometryChange: (ImageBlock?) -> Unit,
    onCommitGeometry: (widthDp: Float, heightDp: Float, offsetXFraction: Float, offsetYDp: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var liveImage by remember(image) { mutableStateOf(image) }
    var isManipulating by remember { mutableStateOf(false) }

    val latestImage by rememberUpdatedState(liveImage)
    val latestZoom by rememberUpdatedState(zoomScale)
    val latestMaxW by rememberUpdatedState(maxContentWidthDp)
    val latestMaxH by rememberUpdatedState(maxContentHeightDp)
    val latestSelected by rememberUpdatedState(isSelected)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnLive by rememberUpdatedState(onLiveGeometryChange)
    val latestOnCommit by rememberUpdatedState(onCommitGeometry)

    val displayImage = if (isManipulating) liveImage else image
    val visualWidth = (displayImage.widthDp * zoomScale).dp
    val visualHeight = (displayImage.heightDp * zoomScale).dp

    Box(
        modifier = modifier
            .size(
                width = visualWidth + IMAGE_HANDLE_PAD_DP * 2,
                height = visualHeight + IMAGE_HANDLE_PAD_DP * 2
            )
            .then(
                if (isSelected) {
                    Modifier.pointerInput(image.id) {
                        detectTapGestures(
                            onTap = { /* Keep selected when tapping inside the handle frame */ }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .testTag("image_block_${image.id}"),
        contentAlignment = Alignment.Center
    ) {
        // Core interactive image body (tap, 2-finger pinch-to-scale, 1-finger floating drag)
        Box(
            modifier = Modifier
                .size(width = visualWidth, height = visualHeight)
                .then(
                    if (isSelected) {
                        Modifier.border(
                            width = 1.8.dp,
                            color = WordBlueLight,
                            shape = RoundedCornerShape(2.dp)
                        )
                    } else {
                        Modifier
                    }
                )
                .pointerInput(image.id, image.wrapMode) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var currentWorking = latestImage
                        var movedPx = 0f
                        var didTransform = false
                        var wasMultiTouch = false
                        var isFloatingDrag = false
                        var upChanges: List<PointerInputChange> = emptyList()

                        while (true) {
                            val event = awaitPointerEvent()
                            val activeChanges = event.changes.filter { it.pressed }
                            if (activeChanges.isEmpty()) {
                                upChanges = event.changes
                                break
                            }

                            if (activeChanges.size >= 2) {
                                // Two-finger pinch-to-scale (plus optional pan if floating)
                                wasMultiTouch = true
                                val zoomDelta = event.calculateZoom()
                                val panDelta = event.calculatePan()
                                if (abs(zoomDelta - 1f) > 0.004f || hypot(panDelta.x, panDelta.y) > 0.5f) {
                                    if (!latestSelected) latestOnSelect()
                                    isManipulating = true
                                    didTransform = true
                                    val updatedGeom = ImageLayoutEngine.computePinchedGeometry(
                                        image = currentWorking,
                                        scaleFactor = zoomDelta,
                                        maxContentWidthDp = latestMaxW,
                                        maxContentHeightDp = latestMaxH
                                    )
                                    currentWorking = currentWorking.copy(
                                        widthDp = updatedGeom.widthDp,
                                        heightDp = updatedGeom.heightDp,
                                        offsetXFraction = updatedGeom.offsetXFraction,
                                        offsetYDp = updatedGeom.offsetYDp
                                    )
                                    if (currentWorking.wrapMode.isFloating) {
                                        val dxDp = panDelta.x / (density.density * latestZoom.coerceAtLeast(0.5f))
                                        val dyDp = panDelta.y / (density.density * latestZoom.coerceAtLeast(0.5f))
                                        val (nx, ny) = ImageLayoutEngine.computeDraggedOffset(
                                            image = currentWorking,
                                            deltaXDp = dxDp,
                                            deltaYDp = dyDp,
                                            maxContentWidthDp = latestMaxW,
                                            maxContentHeightDp = latestMaxH
                                        )
                                        currentWorking = currentWorking.copy(
                                            offsetXFraction = nx,
                                            offsetYDp = ny
                                        )
                                    }
                                    liveImage = currentWorking
                                    latestOnLive(currentWorking)
                                    activeChanges.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } else {
                                // Single-finger tap or free 2D drag for selected floating images
                                val change = activeChanges.first()
                                val delta = change.position - change.previousPosition
                                movedPx += hypot(delta.x, delta.y)

                                if (!wasMultiTouch && latestSelected && currentWorking.wrapMode.isFloating) {
                                    if (!isFloatingDrag && movedPx > touchSlop) {
                                        isFloatingDrag = true
                                        isManipulating = true
                                    }
                                    if (isFloatingDrag) {
                                        didTransform = true
                                        val dxDp = delta.x / (density.density * latestZoom.coerceAtLeast(0.5f))
                                        val dyDp = delta.y / (density.density * latestZoom.coerceAtLeast(0.5f))
                                        val (nx, ny) = ImageLayoutEngine.computeDraggedOffset(
                                            image = currentWorking,
                                            deltaXDp = dxDp,
                                            deltaYDp = dyDp,
                                            maxContentWidthDp = latestMaxW,
                                            maxContentHeightDp = latestMaxH
                                        )
                                        currentWorking = currentWorking.copy(
                                            offsetXFraction = nx,
                                            offsetYDp = ny
                                        )
                                        liveImage = currentWorking
                                        latestOnLive(currentWorking)
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            }
                        }

                        if (didTransform) {
                            isManipulating = false
                            latestOnLive(null)
                            latestOnCommit(
                                currentWorking.widthDp,
                                currentWorking.heightDp,
                                currentWorking.offsetXFraction,
                                currentWorking.offsetYDp
                            )
                        } else if (!wasMultiTouch && movedPx < touchSlop * 1.4f) {
                            upChanges.forEach { it.consume() }
                            latestOnSelect()
                        }
                    }
                }
        ) {
            if (renderBitmap) {
                DocumentImageVisual(
                    image = displayImage,
                    zoomScale = zoomScale,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Live dimension & mode HUD pill while selected
            if (isSelected) {
                Surface(
                    color = Color(0xDE183B73),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .testTag("image_size_badge_${image.id}")
                ) {
                    Text(
                        text = "${displayImage.widthDp.roundToInt()}×${displayImage.heightDp.roundToInt()} · ${displayImage.wrapMode.shortLabelEs}",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // 8 Draggable Resize Handles (4 corners + 4 edges) when selected
        if (isSelected) {
            val handleConfigs = listOf(
                ImageResizeHandle.TOP_LEFT to Alignment.TopStart,
                ImageResizeHandle.TOP to Alignment.TopCenter,
                ImageResizeHandle.TOP_RIGHT to Alignment.TopEnd,
                ImageResizeHandle.LEFT to Alignment.CenterStart,
                ImageResizeHandle.RIGHT to Alignment.CenterEnd,
                ImageResizeHandle.BOTTOM_LEFT to Alignment.BottomStart,
                ImageResizeHandle.BOTTOM to Alignment.BottomCenter,
                ImageResizeHandle.BOTTOM_RIGHT to Alignment.BottomEnd
            )
            handleConfigs.forEach { (handle, alignment) ->
                val isCorner = handle == ImageResizeHandle.TOP_LEFT ||
                    handle == ImageResizeHandle.TOP_RIGHT ||
                    handle == ImageResizeHandle.BOTTOM_LEFT ||
                    handle == ImageResizeHandle.BOTTOM_RIGHT

                ImageResizeHandleNode(
                    handle = handle,
                    isCorner = isCorner,
                    onDragStart = {
                        isManipulating = true
                        liveImage = latestImage
                    },
                    onDragDeltaPx = { dxPx, dyPx ->
                        val scale = density.density * latestZoom.coerceAtLeast(0.5f)
                        val dxDp = dxPx / scale
                        val dyDp = dyPx / scale
                        val next = ImageLayoutEngine.computeResizedGeometry(
                            image = liveImage,
                            handle = handle,
                            deltaXDp = dxDp,
                            deltaYDp = dyDp,
                            maxContentWidthDp = latestMaxW,
                            maxContentHeightDp = latestMaxH
                        )
                        val updated = liveImage.copy(
                            widthDp = next.widthDp,
                            heightDp = next.heightDp,
                            offsetXFraction = next.offsetXFraction,
                            offsetYDp = next.offsetYDp
                        )
                        liveImage = updated
                        latestOnLive(updated)
                    },
                    onDragEnd = {
                        val committed = liveImage
                        isManipulating = false
                        latestOnLive(null)
                        latestOnCommit(
                            committed.widthDp,
                            committed.heightDp,
                            committed.offsetXFraction,
                            committed.offsetYDp
                        )
                    },
                    modifier = Modifier.align(alignment)
                )
            }
        }
    }
}

@Composable
private fun ImageResizeHandleNode(
    handle: ImageResizeHandle,
    isCorner: Boolean,
    onDragStart: () -> Unit,
    onDragDeltaPx: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestStart by rememberUpdatedState(onDragStart)
    val latestDelta by rememberUpdatedState(onDragDeltaPx)
    val latestEnd by rememberUpdatedState(onDragEnd)

    Box(
        modifier = modifier
            .size(28.dp)
            .pointerInput(handle) {
                detectDragGestures(
                    onDragStart = { latestStart() },
                    onDragEnd = { latestEnd() },
                    onDragCancel = { latestEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestDelta(dragAmount.x, dragAmount.y)
                    }
                )
            }
            .testTag("image_handle_${handle.name.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        val nodeShape = if (isCorner) CircleShape else RoundedCornerShape(3.dp)
        val nodeW = when {
            isCorner -> 12.dp
            handle == ImageResizeHandle.TOP || handle == ImageResizeHandle.BOTTOM -> 18.dp
            else -> 9.dp
        }
        val nodeH = when {
            isCorner -> 12.dp
            handle == ImageResizeHandle.LEFT || handle == ImageResizeHandle.RIGHT -> 18.dp
            else -> 9.dp
        }
        Box(
            modifier = Modifier
                .size(width = nodeW, height = nodeH)
                .shadow(2.dp, nodeShape)
                .background(Color.White, nodeShape)
                .border(2.dp, WordBlueLight, nodeShape)
        )
    }
}

/**
 * Contextual Image Properties & Text Wrapping toolbar displayed whenever an [ImageBlock] is selected.
 * Provides one-tap switching among all 5 Word wrap modes (In Line, Square, Tight, In Front, Behind),
 * aspect ratio lock toggle, configurable wrap margin, alignment, watermark opacity, and deletion.
 */
@Composable
fun ImagePropertiesPanel(
    selectedImage: ImageBlock?,
    callbacks: ImageEditorCallbacks,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current

    AnimatedVisibility(
        visible = selectedImage != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        val img = selectedImage ?: return@AnimatedVisibility
        Surface(
            color = palette.ribbonSurface,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, palette.ribbonBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { /* Absorb taps inside floating toolbar */ })
                }
                .testTag("image_properties_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                // Row 1: 5 Text Wrapping Modes (En línea | Cuadrado | Estrecho | Delante | Detrás)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ajuste:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ribbonIconMuted,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    ImageWrapMode.entries.forEach { mode ->
                        val active = img.wrapMode == mode
                        WrapModeChip(
                            mode = mode,
                            selected = active,
                            onClick = { callbacks.onChangeWrapMode(img.id, mode) }
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.7.dp,
                    color = palette.ribbonBorder,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                // Row 2: Aspect Ratio Lock, Contextual Margin / Alignment / Watermark, Size & Delete
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Aspect Ratio Lock Toggle
                    Surface(
                        color = if (img.lockAspectRatio) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (img.lockAspectRatio) palette.ribbonActiveBorder else palette.ribbonBorder
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { callbacks.onToggleAspectLock(img.id) }
                            .testTag("img_toggle_aspect_lock")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (img.lockAspectRatio) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = stringResource(R.string.cd_image_lock_aspect),
                                tint = if (img.lockAspectRatio) palette.ribbonAccentText else palette.ribbonIconDefault,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (img.lockAspectRatio) "Proporción" else "Libre",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (img.lockAspectRatio) palette.ribbonAccentText else palette.ribbonIconDefault
                            )
                        }
                    }

                    // Configurable Wrap Margin Stepper for Square / Tight
                    if (img.wrapMode.wrapsAdjacentText) {
                        Surface(
                            color = palette.ribbonSurfaceElevated,
                            border = BorderStroke(1.dp, palette.ribbonBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { callbacks.onChangeWrapMargin(img.id, img.wrapMarginDp - 4f) },
                                    modifier = Modifier.testTag("img_margin_dec")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = stringResource(R.string.cd_image_margin_decrease),
                                        tint = palette.ribbonIconDefault,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "Margen ${img.wrapMarginDp.roundToInt()}dp",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.ribbonIconDefault
                                )
                                IconButton(
                                    onClick = { callbacks.onChangeWrapMargin(img.id, img.wrapMarginDp + 4f) },
                                    modifier = Modifier.testTag("img_margin_inc")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = stringResource(R.string.cd_image_margin_increase),
                                        tint = palette.ribbonIconDefault,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Alignment quick controls for In-Line images
                    if (img.wrapMode == ImageWrapMode.IN_LINE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ImageAlignButton(
                                icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                                contentDescription = stringResource(R.string.cd_align_left),
                                selected = img.alignment == TextAlignment.LEFT,
                                tag = "img_align_left",
                                onClick = { callbacks.onChangeAlignment(img.id, TextAlignment.LEFT) }
                            )
                            ImageAlignButton(
                                icon = Icons.Filled.FormatAlignCenter,
                                contentDescription = stringResource(R.string.cd_align_center),
                                selected = img.alignment == TextAlignment.CENTER || img.alignment == TextAlignment.JUSTIFY,
                                tag = "img_align_center",
                                onClick = { callbacks.onChangeAlignment(img.id, TextAlignment.CENTER) }
                            )
                            ImageAlignButton(
                                icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                                contentDescription = stringResource(R.string.cd_align_right),
                                selected = img.alignment == TextAlignment.RIGHT,
                                tag = "img_align_right",
                                onClick = { callbacks.onChangeAlignment(img.id, TextAlignment.RIGHT) }
                            )
                        }
                    }

                    // Watermark / Opacity cycle for Behind Text or Floating images
                    if (img.wrapMode.isFloating) {
                        val isWatermark = img.opacity < 0.7f
                        Surface(
                            color = if (isWatermark) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isWatermark) palette.ribbonActiveBorder else palette.ribbonBorder
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    val nextOpacity = when {
                                        img.opacity > 0.85f -> 0.45f
                                        img.opacity > 0.35f -> 0.22f
                                        else -> 1.0f
                                    }
                                    callbacks.onChangeOpacity(img.id, nextOpacity)
                                }
                                .testTag("img_toggle_watermark")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Opacity,
                                    contentDescription = stringResource(R.string.cd_image_watermark),
                                    tint = if (isWatermark) palette.ribbonAccentText else palette.ribbonIconDefault,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "${(img.opacity * 100).roundToInt()}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isWatermark) palette.ribbonAccentText else palette.ribbonIconDefault
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    // Delete image button
                    IconButton(
                        onClick = { callbacks.onDeleteImage(img.id) },
                        modifier = Modifier.testTag("img_delete")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_image_delete),
                            tint = Color(0xFFD14343),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapModeChip(
    mode: ImageWrapMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    val icon: ImageVector = when (mode) {
        ImageWrapMode.IN_LINE -> Icons.Filled.ViewAgenda
        ImageWrapMode.SQUARE -> Icons.Filled.CropSquare
        ImageWrapMode.TIGHT -> Icons.Filled.RoundedCorner
        ImageWrapMode.IN_FRONT -> Icons.Filled.FlipToFront
        ImageWrapMode.BEHIND -> Icons.Filled.FlipToBack
    }
    Surface(
        color = if (selected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) palette.ribbonActiveBorder else palette.ribbonBorder
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("img_wrap_${mode.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = mode.labelEs,
                tint = if (selected) palette.ribbonAccentText else palette.ribbonIconDefault,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = mode.shortLabelEs,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) palette.ribbonAccentText else palette.ribbonIconDefault,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ImageAlignButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) palette.ribbonActiveBg else Color.Transparent)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) palette.ribbonAccentText else palette.ribbonIconDefault,
            modifier = Modifier.size(17.dp)
        )
    }
}
