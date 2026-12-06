package com.example.feature.editor

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.core.model.AspectRatioPreset
import com.example.core.model.MediaType
import com.example.domain.model.CanvasBackgroundMode
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.TextAlignOption
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextFontOption
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.engine.video.VideoEffectProcessor
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun EditorPreviewStage(
    uiState: EditorUiState,
    exoPlayer: ExoPlayer,
    onAddMedia: () -> Unit,
    onSelectText: (String) -> Unit,
    onDragText: (String, Float, Float) -> Unit,
    onResizeTextSize: (String, Float) -> Unit,
    onSelectSticker: (String) -> Unit,
    onDragSticker: (String, Float, Float) -> Unit,
    onSelectImageOverlay: (String) -> Unit,
    onDragImageOverlay: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val timeline = uiState.timeline
    val canvas = timeline.canvas
    val ratio = canvas.aspectRatio
    val frameRatio = if (ratio == AspectRatioPreset.ORIGINAL) {
        16f / 9f
    } else {
        (ratio.widthRatio / ratio.heightRatio).coerceIn(0.45f, 2.2f)
    }

    val playhead = uiState.playheadMillis
    val clipOffsets = timeline.clipStartOffsets()
    val activePair = clipOffsets.firstOrNull { (clip, start) ->
        playhead >= start && playhead <= start + clip.effectiveDurationMs
    } ?: clipOffsets.firstOrNull()

    val activeClip = activePair?.first
    val activeClipStart = activePair?.second ?: 0L
    val localClipTime = (playhead - activeClipStart).coerceAtLeast(0L)

    val canvasBgColor = when (canvas.backgroundMode) {
        CanvasBackgroundMode.BLACK -> Color.Black
        CanvasBackgroundMode.WHITE -> Color.White
        CanvasBackgroundMode.CUSTOM -> Color(canvas.customColorArgb.toInt())
        CanvasBackgroundMode.BLUR -> Color(0xFF10131C)
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(frameRatio, matchHeightConstraintsFirst = true),
            shape = MaterialTheme.shapes.medium,
            color = canvasBgColor,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                if (timeline.videoClips.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Add videos or photos to start",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (canvas.backgroundMode == CanvasBackgroundMode.WHITE) Color.Black else Color.White
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Button(
                            onClick = onAddMedia,
                            modifier = Modifier.testTag("editor_add_media_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add Media")
                        }
                    }
                } else if (activeClip != null) {
                    // Blurred background if BLUR canvas mode
                    if (canvas.backgroundMode == CanvasBackgroundMode.BLUR && !activeClip.thumbnailPath.isNullOrBlank()) {
                        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.graphicsLayer {
                                renderEffect = RenderEffect.createBlurEffect(
                                    32f, 32f, Shader.TileMode.CLAMP
                                ).asComposeRenderEffect()
                            }
                        } else Modifier
                        AsyncImage(
                            model = File(activeClip.thumbnailPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.55f)
                                .then(blurModifier)
                        )
                    }

                    // Evaluate Keyframes + Transition + Shake/Zoom Effects
                    val evalPosX = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.POSITION_X, localClipTime, activeClip.positionX
                    )
                    val evalPosY = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.POSITION_Y, localClipTime, activeClip.positionY
                    )
                    val evalScale = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.SCALE, localClipTime, activeClip.scale
                    )
                    val evalRot = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.ROTATION, localClipTime, activeClip.rotationDegrees
                    )
                    val evalOpacity = KeyframeEvaluator.evaluate(
                        activeClip.keyframes, KeyframeProperty.OPACITY, localClipTime, activeClip.opacity
                    )

                    val transitionMod = computeTransitionModifier(
                        clip = activeClip,
                        localTimeMs = localClipTime,
                        stageW = stageW,
                        stageH = stageH
                    )
                    val effectMod = computeEffectTransformModifier(
                        clip = activeClip,
                        localTimeMs = localClipTime
                    )

                    val flipScaleX = if (activeClip.flipHorizontal) -1f else 1f
                    val flipScaleY = if (activeClip.flipVertical) -1f else 1f

                    val layerModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = evalPosX * stageW * 0.45f
                            translationY = evalPosY * stageH * 0.45f
                            scaleX = evalScale * flipScaleX
                            scaleY = evalScale * flipScaleY
                            rotationZ = evalRot
                            alpha = evalOpacity
                        }
                        .then(transitionMod)
                        .then(effectMod)

                    if (activeClip.mediaType == MediaType.IMAGE || activeClip.isFrozen) {
                        val colorMatrix = VideoEffectProcessor.buildComposeColorMatrix(
                            activeClip.filter,
                            activeClip.adjustments,
                            activeClip.chromaKey
                        )
                        val model: Any = activeClip.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                            ?: activeClip.sourceUri
                        AsyncImage(
                            model = model,
                            contentDescription = activeClip.displayName,
                            contentScale = if (canvas.fitMode == CanvasFitMode.FILL) ContentScale.Crop else ContentScale.Fit,
                            colorFilter = ColorFilter.colorMatrix(colorMatrix),
                            modifier = layerModifier
                        )
                    } else {
                        val previewRenderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val matrixValues = VideoEffectProcessor.buildAndroidColorMatrixValues(
                                filter = activeClip.filter,
                                adj = activeClip.adjustments,
                                chromaKey = activeClip.chromaKey
                            )
                            val colorFx = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrixValues))
                            val blurRadius = when (activeClip.effect.preset) {
                                VideoEffectPreset.BLUR -> (3f + activeClip.effect.intensity * 14f)
                                VideoEffectPreset.GAUSSIAN_BLUR -> (6f + activeClip.effect.intensity * 20f)
                                VideoEffectPreset.MOTION_BLUR -> (3f + activeClip.effect.intensity * 10f)
                                else -> 0f
                            }
                            if (blurRadius > 0.5f) {
                                RenderEffect.createChainEffect(
                                    RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP),
                                    colorFx
                                )
                            } else {
                                colorFx
                            }
                        } else null

                        AndroidView(
                            factory = { ctx ->
                                (LayoutInflater.from(ctx).inflate(
                                    R.layout.ray_texture_player_view,
                                    null,
                                    false
                                ) as PlayerView).apply {
                                    useController = false
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                view.resizeMode = if (canvas.fitMode == CanvasFitMode.FILL) {
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                } else {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                                if (view.player !== exoPlayer) {
                                    view.player = exoPlayer
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    view.videoSurfaceView?.setRenderEffect(previewRenderEffect)
                                }
                            },
                            modifier = layerModifier
                        )
                    }

                    // Visual FX Overlay (Vignette, VHS, Glitch, Film Grain, Light Leak, RGB Split, Pixelate, Flash)
                    VisualEffectOverlayCanvas(
                        clip = activeClip,
                        localTimeMs = localClipTime
                    )
                }

                // Image Overlays Layer
                timeline.imageOverlays.forEach { img ->
                    if (playhead in img.startTimeMs..(img.startTimeMs + img.durationMs)) {
                        val isSelected = img.id == uiState.selectedImageOverlayId
                        val model: Any = img.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
                            ?: img.sourceUri
                        AsyncImage(
                            model = model,
                            contentDescription = img.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size((150 * img.scale).dp)
                                .offset {
                                    IntOffset(
                                        (img.positionX * stageW * 0.4f).roundToInt(),
                                        (img.positionY * stageH * 0.4f).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    rotationZ = img.rotationDegrees
                                    alpha = img.opacity
                                }
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(4.dp)
                                    ) else Modifier
                                )
                                .pointerInput(img.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onSelectImageOverlay(img.id)
                                        onDragImageOverlay(
                                            img.id,
                                            dragAmount.x / (stageW * 0.4f),
                                            dragAmount.y / (stageH * 0.4f)
                                        )
                                    }
                                }
                                .clickable { onSelectImageOverlay(img.id) }
                        )
                    }
                }

                // Stickers Layer
                timeline.stickerLayers.forEach { sticker ->
                    if (playhead in sticker.startTimeMs..(sticker.startTimeMs + sticker.durationMs)) {
                        val isSelected = sticker.id == uiState.selectedStickerId
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset {
                                    IntOffset(
                                        (sticker.positionX * stageW * 0.4f).roundToInt(),
                                        (sticker.positionY * stageH * 0.4f).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = sticker.scale
                                    scaleY = sticker.scale
                                    rotationZ = sticker.rotationDegrees
                                    alpha = sticker.opacity
                                }
                                .then(
                                    if (isSelected) Modifier.border(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(8.dp)
                                    ) else Modifier
                                )
                                .pointerInput(sticker.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onSelectSticker(sticker.id)
                                        onDragSticker(
                                            sticker.id,
                                            dragAmount.x / (stageW * 0.4f),
                                            dragAmount.y / (stageH * 0.4f)
                                        )
                                    }
                                }
                                .clickable { onSelectSticker(sticker.id) }
                                .padding(6.dp)
                        ) {
                            Text(
                                text = sticker.emojiOrCode,
                                fontSize = 42.sp
                            )
                        }
                    }
                }

                // Text Overlays Layer
                timeline.textLayers.forEach { textItem ->
                    if (playhead in textItem.startTimeMs..(textItem.startTimeMs + textItem.durationMs)) {
                        TextOverlayStageItem(
                            item = textItem,
                            localTimeMs = playhead - textItem.startTimeMs,
                            isPlaying = uiState.isPlaying,
                            isSelected = textItem.id == uiState.selectedTextId,
                            stageW = stageW,
                            stageH = stageH,
                            onSelect = { onSelectText(textItem.id) },
                            onDrag = { dx, dy -> onDragText(textItem.id, dx, dy) },
                            onResizeDeltaSp = { deltaSp -> onResizeTextSize(textItem.id, deltaSp) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextOverlayStageItem(
    item: TextOverlayItem,
    localTimeMs: Long,
    isPlaying: Boolean,
    isSelected: Boolean,
    stageW: Float,
    stageH: Float,
    onSelect: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onResizeDeltaSp: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val animDuration = 550f
    val rawInProgress = (localTimeMs / animDuration).coerceIn(0f, 1f)
    // While paused near frame 0 of an intro animation, keep text visible for real-time editing
    val animProgress = if (!isPlaying && localTimeMs < 80L) 1f else rawInProgress
    val outProgress = ((item.durationMs - localTimeMs) / animDuration).coerceIn(0f, 1f)

    var animAlpha = item.opacity
    var animScale = item.scale
    var animOffsetY = 0f
    var visibleText = item.text

    when (item.animation) {
        TextAnimationType.NONE -> Unit
        TextAnimationType.FADE_IN -> animAlpha *= animProgress
        TextAnimationType.FADE_OUT -> animAlpha *= if (!isPlaying && outProgress < 0.25f) 0.75f else outProgress
        TextAnimationType.SLIDE_IN -> {
            animOffsetY = (1f - animProgress) * 40f
            animAlpha *= animProgress
        }
        TextAnimationType.SLIDE_OUT -> {
            animOffsetY = -(1f - outProgress) * 40f
            animAlpha *= if (!isPlaying && outProgress < 0.25f) 0.75f else outProgress
        }
        TextAnimationType.ZOOM_IN -> animScale *= (0.4f + 0.6f * animProgress)
        TextAnimationType.ZOOM_OUT -> animScale *= (0.4f + 0.6f * outProgress)
        TextAnimationType.BOUNCE -> {
            val bounce = abs(sin(animProgress * Math.PI * 2.5)).toFloat() * (1f - animProgress)
            animOffsetY = -bounce * 30f
        }
        TextAnimationType.TYPEWRITER -> {
            val count = ((item.text.length * animProgress).toInt()).coerceIn(0, item.text.length)
            visibleText = item.text.take(count)
        }
    }

    val family = when (item.fontOption) {
        TextFontOption.SANS, TextFontOption.BOLD_DISPLAY, TextFontOption.CONDENSED -> FontFamily.SansSerif
        TextFontOption.SERIF -> FontFamily.Serif
        TextFontOption.MONO -> FontFamily.Monospace
    }

    val textAlign = when (item.alignment) {
        TextAlignOption.LEFT -> TextAlign.Start
        TextAlignOption.CENTER -> TextAlign.Center
        TextAlignOption.RIGHT -> TextAlign.End
    }

    val baseStyle = TextStyle(
        fontFamily = family,
        fontSize = item.fontSizeSp.sp,
        fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (item.isItalic) FontStyle.Italic else FontStyle.Normal,
        color = Color(item.colorArgb.toInt()),
        letterSpacing = item.letterSpacing.sp,
        lineHeight = (item.fontSizeSp * item.lineHeightMultiplier).sp,
        shadow = if (item.hasShadow) {
            Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(2f, 3f), blurRadius = 6f)
        } else null
    )

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    (item.positionX * stageW * 0.4f).roundToInt(),
                    (item.positionY * stageH * 0.4f + animOffsetY).roundToInt()
                )
            }
            .graphicsLayer {
                scaleX = animScale
                scaleY = animScale
                rotationZ = item.rotationDegrees
                alpha = animAlpha
            }
            .then(
                if (isSelected) Modifier.border(
                    1.5.dp,
                    MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(8.dp)
                ) else Modifier
            )
            .pointerInput(item.id) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onSelect()
                    onDrag(
                        dragAmount.x / (stageW * 0.4f),
                        dragAmount.y / (stageH * 0.4f)
                    )
                }
            }
            .clickable(onClick = onSelect)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (item.backgroundAlpha > 0.02f) {
                        Color(item.backgroundColorArgb.toInt()).copy(alpha = item.backgroundAlpha)
                    } else Color.Transparent
                )
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            if (item.outlineWidth > 0.2f) {
                Text(
                    text = visibleText,
                    style = baseStyle.copy(
                        color = Color(item.outlineColorArgb.toInt()),
                        shadow = null,
                        drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = item.outlineWidth * 2.4f)
                    ),
                    textAlign = textAlign
                )
            }
            Text(
                text = visibleText,
                style = baseStyle,
                textAlign = textAlign
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .pointerInput(item.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onSelect()
                            onResizeDeltaSp((dragAmount.x + dragAmount.y) * 0.16f)
                        }
                    }
                    .testTag("preview_text_resize_handle"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = "Drag to resize text",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun VisualEffectOverlayCanvas(
    clip: VideoClipItem,
    localTimeMs: Long
) {
    val vignette = clip.adjustments.vignette
    val fx = clip.effect
    val fxActive = fx.preset != VideoEffectPreset.NONE &&
        localTimeMs >= fx.startOffsetMs &&
        localTimeMs <= fx.startOffsetMs + fx.durationMs

    if (vignette <= 0.02f && !fxActive) return

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (vignette > 0.02f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = (vignette * 0.85f).coerceIn(0f, 0.9f))
                    ),
                    center = center,
                    radius = size.maxDimension * 0.72f
                )
            )
        }

        if (fxActive) {
            val intensity = fx.intensity.coerceIn(0f, 1f)
            val t = (localTimeMs % 1000L) / 1000f
            when (fx.preset) {
                VideoEffectPreset.VHS -> {
                    // Subtle scanlines + magenta/cyan edge tint
                    val lines = 28
                    val step = size.height / lines
                    for (i in 0 until lines) {
                        val y = (i * step + t * step * 2f) % size.height
                        drawLine(
                            color = Color.White.copy(alpha = 0.08f * intensity),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.5f
                        )
                    }
                    drawRect(Color(0x33FF0055).copy(alpha = 0.14f * intensity))
                }
                VideoEffectPreset.GLITCH -> {
                    val bandY = ((sin(t * 18f) * 0.5f + 0.5f) * size.height)
                    drawRect(
                        color = Color(0xFF22D3EE).copy(alpha = 0.25f * intensity),
                        topLeft = Offset(0f, bandY),
                        size = Size(size.width, 16f + 22f * intensity)
                    )
                    drawRect(
                        color = Color(0xFFFF5A6E).copy(alpha = 0.22f * intensity),
                        topLeft = Offset(0f, (bandY + 40f) % size.height),
                        size = Size(size.width, 12f)
                    )
                }
                VideoEffectPreset.FILM_GRAIN -> {
                    for (i in 0..70) {
                        val gx = ((i * 73 + (localTimeMs / 40L) * 19) % 100) / 100f * size.width
                        val gy = ((i * 41 + (localTimeMs / 40L) * 37) % 100) / 100f * size.height
                        drawCircle(
                            color = Color.White.copy(alpha = 0.18f * intensity),
                            radius = 1.6f,
                            center = Offset(gx, gy)
                        )
                    }
                }
                VideoEffectPreset.GLOW -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.28f * intensity), Color.Transparent),
                            center = center,
                            radius = size.maxDimension * 0.65f
                        )
                    )
                }
                VideoEffectPreset.FADE -> {
                    val fadeAlpha = (1f - (localTimeMs / fx.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                    drawRect(Color.Black.copy(alpha = fadeAlpha * intensity))
                }
                VideoEffectPreset.LIGHT_LEAK -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFFF6B35).copy(alpha = 0.45f * intensity),
                                Color(0xFFFFBE0B).copy(alpha = 0.22f * intensity),
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.8f, size.height * 0.7f)
                        )
                    )
                }
                VideoEffectPreset.RGB_SPLIT -> {
                    drawRect(Color(0xFF00FFFF).copy(alpha = 0.12f * intensity), topLeft = Offset(-8f * intensity, 0f))
                    drawRect(Color(0xFFFF0055).copy(alpha = 0.12f * intensity), topLeft = Offset(8f * intensity, 0f))
                }
                VideoEffectPreset.PIXELATE -> {
                    val cell = (16f + 16f * intensity)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(Color.Black.copy(alpha = 0.12f * intensity), Offset(x, 0f), Offset(x, size.height), 1f)
                        x += cell
                    }
                }
                VideoEffectPreset.FLASH -> {
                    val flashAlpha = abs(sin(t * Math.PI * 4)).toFloat() * 0.65f * intensity
                    drawRect(Color.White.copy(alpha = flashAlpha))
                }
                else -> Unit
            }
        }
    }
}

private fun computeTransitionModifier(
    clip: VideoClipItem,
    localTimeMs: Long,
    stageW: Float,
    stageH: Float
): Modifier {
    val tr = clip.transitionOut
    if (tr.preset == TransitionPreset.NONE) return Modifier
    val remaining = clip.effectiveDurationMs - localTimeMs
    if (remaining > tr.durationMs || remaining < 0L) return Modifier
    val p = (1f - (remaining.toFloat() / tr.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)

    return Modifier.graphicsLayer {
        when (tr.preset) {
            TransitionPreset.FADE, TransitionPreset.CROSS_DISSOLVE -> alpha *= (1f - p)
            TransitionPreset.SLIDE_LEFT -> translationX -= p * stageW
            TransitionPreset.SLIDE_RIGHT -> translationX += p * stageW
            TransitionPreset.SLIDE_UP -> translationY -= p * stageH
            TransitionPreset.SLIDE_DOWN -> translationY += p * stageH
            TransitionPreset.ZOOM_IN -> {
                val s = 1f + p * 0.8f
                scaleX *= s
                scaleY *= s
                alpha *= (1f - p)
            }
            TransitionPreset.ZOOM_OUT -> {
                val s = (1f - p * 0.6f).coerceAtLeast(0.1f)
                scaleX *= s
                scaleY *= s
                alpha *= (1f - p)
            }
            TransitionPreset.SPIN -> {
                rotationZ += p * 360f
                alpha *= (1f - p)
            }
            TransitionPreset.WIPE -> {
                translationX -= p * stageW * 0.5f
                alpha *= (1f - p)
            }
            TransitionPreset.BLUR, TransitionPreset.FLASH -> alpha *= (1f - p * 0.85f)
            TransitionPreset.NONE -> Unit
        }
    }
}

private fun computeEffectTransformModifier(
    clip: VideoClipItem,
    localTimeMs: Long
): Modifier {
    val fx = clip.effect
    if (fx.preset != VideoEffectPreset.SHAKE && fx.preset != VideoEffectPreset.ZOOM) return Modifier
    if (localTimeMs < fx.startOffsetMs || localTimeMs > fx.startOffsetMs + fx.durationMs) return Modifier
    val t = (localTimeMs - fx.startOffsetMs) / 1000f
    return Modifier.graphicsLayer {
        if (fx.preset == VideoEffectPreset.SHAKE) {
            translationX += sin(t * 48f) * 18f * fx.intensity
            translationY += sin(t * 37f) * 12f * fx.intensity
        } else if (fx.preset == VideoEffectPreset.ZOOM) {
            val z = 1f + (sin(t * 3.14f) * 0.25f * fx.intensity)
            scaleX *= z
            scaleY *= z
        }
    }
}
