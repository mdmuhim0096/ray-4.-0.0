package com.example.engine.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.ColorMatrix
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextureOverlay
import com.example.core.model.AspectRatioPreset
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.CanvasFitMode
import com.example.domain.model.CanvasSettings
import com.example.domain.model.ChromaKeySettings
import com.example.domain.model.FilterSettings
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.TextAlignOption
import com.example.domain.model.TextFontOption
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionPreset
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.feature.editor.KeyframeEvaluator
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
object VideoEffectProcessor {

    fun buildClipVideoEffects(
        clip: VideoClipItem,
        canvas: CanvasSettings,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        overlayEffects: List<Effect> = emptyList(),
        isExport: Boolean = false
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. Crop (normalized 0..1 -> Media3 NDC -1..1)
        val c = clip.cropRect
        if (c.left > 0.005f || c.top > 0.005f || c.right < 0.995f || c.bottom < 0.995f) {
            val ndcLeft = (c.left * 2f - 1f).coerceIn(-1f, 0.9f)
            val ndcRight = (c.right * 2f - 1f).coerceIn(ndcLeft + 0.05f, 1f)
            val ndcTop = (1f - c.top * 2f).coerceIn(-0.9f, 1f)
            val ndcBottom = (1f - c.bottom * 2f).coerceIn(-1f, ndcTop - 0.05f)
            effects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        // 2. Scale, Flip & Rotate (static for player or dynamic MatrixTransformation for export)
        val sx = (if (clip.flipHorizontal) -1f else 1f) * clip.scale.coerceIn(0.25f, 3f)
        val sy = (if (clip.flipVertical) -1f else 1f) * clip.scale.coerceIn(0.25f, 3f)
        val hasAnimatedTransforms = isExport && (
            clip.keyframes.isNotEmpty() ||
                clip.positionX != 0f ||
                clip.positionY != 0f ||
                clip.effect.preset == VideoEffectPreset.SHAKE ||
                clip.effect.preset == VideoEffectPreset.ZOOM ||
                (clip.transitionOut.preset != TransitionPreset.NONE &&
                    clip.transitionOut.preset != TransitionPreset.FADE &&
                    clip.transitionOut.preset != TransitionPreset.CROSS_DISSOLVE)
            )

        if (hasAnimatedTransforms) {
            effects.add(buildExportMatrixTransformation(clip))
        } else if (isExport && (sx != 1f || sy != 1f || clip.rotationDegrees != 0f)) {
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(sx, sy)
                    .setRotationDegrees(-clip.rotationDegrees)
                    .build()
            )
        }

        // 3. Color Matrix (Filters + Adjustments + Chroma Key suppression + Fade/Flash transition)
        val rawMatrix = buildAndroidColorMatrixValues(
            filter = clip.filter,
            adj = clip.adjustments,
            chromaKey = clip.chromaKey
        )
        val hasDynamicFade = isExport && (
            clip.transitionOut.preset == TransitionPreset.FADE ||
                clip.transitionOut.preset == TransitionPreset.CROSS_DISSOLVE ||
                clip.transitionOut.preset == TransitionPreset.FLASH ||
                clip.transitionOut.preset == TransitionPreset.BLUR ||
                clip.effect.preset == VideoEffectPreset.FADE ||
                clip.effect.preset == VideoEffectPreset.FLASH ||
                clip.keyframes.any { it.property == KeyframeProperty.OPACITY } ||
                clip.opacity < 0.99f
            )

        if (hasDynamicFade) {
            effects.add(DynamicColorMatrixRgbEffect(rawMatrix, clip))
        } else if (!isIdentityColorMatrix(rawMatrix)) {
            effects.add(ColorMatrixRgbEffect(rawMatrix))
        }

        // 4. Visual Blur Effects
        when (clip.effect.preset) {
            VideoEffectPreset.BLUR -> {
                val sigma = (2f + clip.effect.intensity * 10f).coerceIn(1f, 16f)
                effects.add(GaussianBlur(sigma))
            }
            VideoEffectPreset.GAUSSIAN_BLUR -> {
                val sigma = (4f + clip.effect.intensity * 16f).coerceIn(1f, 22f)
                effects.add(GaussianBlur(sigma))
            }
            VideoEffectPreset.MOTION_BLUR -> {
                val sigma = (2f + clip.effect.intensity * 8f).coerceIn(1f, 12f)
                effects.add(GaussianBlur(sigma))
            }
            else -> Unit
        }

        // 5. Presentation (Export resolution & fit mode; Compose preview handles canvas aspect/fit)
        if (isExport && targetWidth != null && targetHeight != null) {
            val layout = if (canvas.fitMode == CanvasFitMode.FILL) {
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            } else {
                Presentation.LAYOUT_SCALE_TO_FIT
            }
            effects.add(Presentation.createForWidthAndHeight(targetWidth, targetHeight, layout))
        }

        // 6. Overlays (Text, Stickers, Image Overlays, Vignette, Visual FX)
        effects.addAll(overlayEffects)

        return effects
    }

    private fun buildExportMatrixTransformation(clip: VideoClipItem): MatrixTransformation {
        return MatrixTransformation { presentationTimeUs ->
            val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
            val m = Matrix()

            val evalScale = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.SCALE, localMs, clip.scale
            ).coerceIn(0.25f, 3.5f)
            val evalRot = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.ROTATION, localMs, clip.rotationDegrees
            )
            val evalPosX = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.POSITION_X, localMs, clip.positionX
            )
            val evalPosY = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.POSITION_Y, localMs, clip.positionY
            )

            var sx = (if (clip.flipHorizontal) -1f else 1f) * evalScale
            var sy = (if (clip.flipVertical) -1f else 1f) * evalScale
            var rot = -evalRot
            var tx = evalPosX * 0.45f
            var ty = -evalPosY * 0.45f

            // Shake & Zoom Effect
            val fx = clip.effect
            if (localMs in fx.startOffsetMs..(fx.startOffsetMs + fx.durationMs)) {
                val t = (localMs - fx.startOffsetMs) / 1000f
                when (fx.preset) {
                    VideoEffectPreset.SHAKE -> {
                        tx += sin(t * 48f) * 0.04f * fx.intensity
                        ty += sin(t * 37f) * 0.03f * fx.intensity
                    }
                    VideoEffectPreset.ZOOM -> {
                        val z = 1f + (sin(t * 3.14f) * 0.25f * fx.intensity)
                        sx *= z
                        sy *= z
                    }
                    else -> Unit
                }
            }

            // Outgoing Transitions
            val tr = clip.transitionOut
            val remaining = clip.effectiveDurationMs - localMs
            if (tr.preset != TransitionPreset.NONE && remaining in 0L..tr.durationMs) {
                val p = (1f - (remaining.toFloat() / tr.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                when (tr.preset) {
                    TransitionPreset.SLIDE_LEFT -> tx -= p * 2f
                    TransitionPreset.SLIDE_RIGHT -> tx += p * 2f
                    TransitionPreset.SLIDE_UP -> ty += p * 2f
                    TransitionPreset.SLIDE_DOWN -> ty -= p * 2f
                    TransitionPreset.ZOOM_IN -> {
                        sx *= (1f + p * 0.8f)
                        sy *= (1f + p * 0.8f)
                    }
                    TransitionPreset.ZOOM_OUT -> {
                        val s = (1f - p * 0.7f).coerceAtLeast(0.05f)
                        sx *= s
                        sy *= s
                    }
                    TransitionPreset.SPIN -> rot -= p * 360f
                    TransitionPreset.WIPE -> tx -= p * 1.2f
                    else -> Unit
                }
            }

            m.postScale(sx, sy)
            if (rot != 0f) m.postRotate(rot)
            if (tx != 0f || ty != 0f) m.postTranslate(tx, ty)
            m
        }
    }

    fun buildComposeColorMatrix(
        filter: FilterSettings,
        adjustments: AdjustmentSettings,
        chromaKey: ChromaKeySettings = ChromaKeySettings()
    ): ColorMatrix {
        val m = buildAndroidColorMatrixValues(filter, adjustments, chromaKey)
        return ColorMatrix(m)
    }

    fun buildAndroidColorMatrixValues(
        filter: FilterSettings,
        adj: AdjustmentSettings,
        chromaKey: ChromaKeySettings = ChromaKeySettings()
    ): FloatArray {
        val base = android.graphics.ColorMatrix()

        // Apply filter matrix blended by intensity
        if (filter.preset != VideoFilterPreset.NONE && filter.intensity > 0.01f) {
            val filterArr = filterMatrixFor(filter.preset)
            val blended = FloatArray(20)
            val identity = floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            val t = filter.intensity.coerceIn(0f, 1f)
            for (i in 0 until 20) {
                blended[i] = identity[i] + (filterArr[i] - identity[i]) * t
            }
            base.postConcat(android.graphics.ColorMatrix(blended))
        }

        // Saturation (-1..1 -> 0..2)
        val sat = (1f + adj.saturation).coerceIn(0f, 2.2f)
        if (sat != 1f) {
            val satMatrix = android.graphics.ColorMatrix().apply { setSaturation(sat) }
            base.postConcat(satMatrix)
        }

        // Contrast + Exposure + Brightness + Highlights/Shadows
        val contrastScale = (1f + adj.contrast * 0.65f).coerceIn(0.3f, 1.9f)
        val contrastTranslate = (-0.5f * contrastScale + 0.5f) * 255f
        val brightnessOffset = (adj.brightness * 90f) + (adj.exposure * 70f) +
            (adj.highlights * 25f) + (adj.shadows * 25f)

        // Temperature & Tint
        val tempR = adj.temperature * 28f
        val tempB = -adj.temperature * 28f
        val tintG = -adj.tint * 24f
        val tintRB = adj.tint * 12f

        // Fade lifts blacks
        val fadeLift = adj.fade * 42f
        val fadeScale = 1f - adj.fade * 0.18f

        val totalScaleR = contrastScale * fadeScale
        val totalScaleG = contrastScale * fadeScale
        val totalScaleB = contrastScale * fadeScale

        val adjArr = floatArrayOf(
            totalScaleR, 0f, 0f, 0f, contrastTranslate + brightnessOffset + tempR + tintRB + fadeLift,
            0f, totalScaleG, 0f, 0f, contrastTranslate + brightnessOffset + tintG + fadeLift,
            0f, 0f, totalScaleB, 0f, contrastTranslate + brightnessOffset + tempB + tintRB + fadeLift,
            0f, 0f, 0f, 1f, 0f
        )
        base.postConcat(android.graphics.ColorMatrix(adjArr))

        // Chroma Key spill suppression / matte key simulation
        if (chromaKey.enabled) {
            base.postConcat(android.graphics.ColorMatrix(chromaKeySpillMatrix(chromaKey)))
        }

        return base.array
    }

    fun chromaKeySpillMatrix(chromaKey: ChromaKeySettings): FloatArray {
        if (!chromaKey.enabled) {
            return floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        }
        val argb = chromaKey.keyColorArgb.toInt()
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val strength = chromaKey.tolerance.coerceIn(0.1f, 0.9f)
        return when {
            g > r && g > b -> floatArrayOf(
                1f, 0.15f * strength, 0f, 0f, 0f,
                0f, 1f - 0.85f * strength, 0f, 0f, -20f * strength,
                0f, 0.15f * strength, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            b > r && b > g -> floatArrayOf(
                1f, 0f, 0.15f * strength, 0f, 0f,
                0f, 1f, 0.12f * strength, 0f, 0f,
                0f, 0f, 1f - 0.85f * strength, 0f, -20f * strength,
                0f, 0f, 0f, 1f, 0f
            )
            else -> floatArrayOf(
                1f + 0.12f * strength, 0f, 0f, 0f, 12f * strength,
                0f, 1f + 0.12f * strength, 0f, 0f, 12f * strength,
                0f, 0f, 1f + 0.12f * strength, 0f, 12f * strength,
                0f, 0f, 0f, 1f, 0f
            )
        }
    }

    private fun filterMatrixFor(preset: VideoFilterPreset): FloatArray = when (preset) {
        VideoFilterPreset.NONE -> floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.CINEMATIC -> floatArrayOf(
            1.12f, -0.04f, 0.02f, 0f, -8f,
            0.02f, 1.05f, 0.04f, 0f, -6f,
            -0.02f, 0.05f, 1.15f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.VINTAGE -> floatArrayOf(
            0.95f, 0.12f, 0.05f, 0f, 16f,
            0.05f, 0.92f, 0.05f, 0f, 10f,
            0.02f, 0.08f, 0.72f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.BLACK_AND_WHITE -> floatArrayOf(
            0.33f, 0.59f, 0.11f, 0f, -6f,
            0.33f, 0.59f, 0.11f, 0f, -6f,
            0.33f, 0.59f, 0.11f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.WARM -> floatArrayOf(
            1.15f, 0f, 0f, 0f, 14f,
            0f, 1.03f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.COOL -> floatArrayOf(
            0.90f, 0f, 0f, 0f, -10f,
            0f, 1.02f, 0f, 0f, 2f,
            0f, 0f, 1.18f, 0f, 16f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.RETRO -> floatArrayOf(
            1.08f, 0.08f, -0.04f, 0f, 12f,
            0.02f, 0.96f, 0.04f, 0f, 8f,
            -0.05f, 0.12f, 0.85f, 0f, 18f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.BRIGHT -> floatArrayOf(
            1.10f, 0f, 0f, 0f, 22f,
            0f, 1.10f, 0f, 0f, 22f,
            0f, 0f, 1.10f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.DARK -> floatArrayOf(
            0.85f, 0f, 0f, 0f, -24f,
            0f, 0.85f, 0f, 0f, -24f,
            0f, 0f, 0.88f, 0f, -20f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.NATURAL -> floatArrayOf(
            1.04f, 0.02f, 0f, 0f, 4f,
            0f, 1.05f, 0.02f, 0f, 4f,
            0f, 0.02f, 1.03f, 0f, 2f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.FILM -> floatArrayOf(
            1.10f, 0.04f, 0f, 0f, -4f,
            0.02f, 1.06f, 0.02f, 0f, -2f,
            0.04f, 0.06f, 0.94f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.SEPIA -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        VideoFilterPreset.VIVID -> floatArrayOf(
            1.24f, -0.08f, -0.06f, 0f, -6f,
            -0.06f, 1.24f, -0.08f, 0f, -6f,
            -0.06f, -0.08f, 1.26f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    private fun isIdentityColorMatrix(arr: FloatArray): Boolean {
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        for (i in 0 until 20) {
            if (abs(arr[i] - identity[i]) > 0.005f) return false
        }
        return true
    }

    /**
     * Builds a BitmapOverlay rendering text, stickers, image overlays, vignette, and visual FX for Media3 Transformer export.
     */
    fun buildExportOverlayEffect(
        context: Context,
        projectData: TimelineProjectData,
        clip: VideoClipItem,
        clipStartMs: Long,
        clipEndMs: Long,
        outputWidth: Int,
        outputHeight: Int
    ): OverlayEffect? {
        val overlays = mutableListOf<TextureOverlay>()

        val imageBitmapMap = mutableMapOf<String, Bitmap>()
        projectData.imageOverlays.forEach { img ->
            val path = img.thumbnailPath ?: img.sourceUri
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (path.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } else {
                    BitmapFactory.decodeFile(path.removePrefix("file://"), opts)
                }
                var sample = 1
                val maxDim = maxOf(outputWidth, outputHeight).coerceAtLeast(720)
                while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = if (path.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(path))?.use {
                        BitmapFactory.decodeStream(it, null, decodeOpts)
                    }
                } else {
                    BitmapFactory.decodeFile(path.removePrefix("file://"), decodeOpts)
                }
                if (bmp != null) imageBitmapMap[img.id] = bmp
            }
        }

        val vignetteAmount = clip.adjustments.vignette
        val fx = clip.effect
        val hasOverlayEffectFx = fx.preset in setOf(
            VideoEffectPreset.VHS,
            VideoEffectPreset.GLITCH,
            VideoEffectPreset.FILM_GRAIN,
            VideoEffectPreset.GLOW,
            VideoEffectPreset.LIGHT_LEAK,
            VideoEffectPreset.RGB_SPLIT,
            VideoEffectPreset.PIXELATE
        )

        val hasAnyVisualOverlay = projectData.textLayers.any { overlaps(it.startTimeMs, it.startTimeMs + it.durationMs, clipStartMs, clipEndMs) } ||
            projectData.stickerLayers.any { overlaps(it.startTimeMs, it.startTimeMs + it.durationMs, clipStartMs, clipEndMs) } ||
            projectData.imageOverlays.any { overlaps(it.startTimeMs, it.startTimeMs + it.durationMs, clipStartMs, clipEndMs) } ||
            vignetteAmount > 0.02f ||
            hasOverlayEffectFx

        if (!hasAnyVisualOverlay) {
            imageBitmapMap.values.forEach { it.recycle() }
            return null
        }

        val overlayBitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlayBitmap)

        // Visual FX baked overlay
        if (hasOverlayEffectFx) {
            val intensity = fx.intensity.coerceIn(0f, 1f)
            when (fx.preset) {
                VideoEffectPreset.LIGHT_LEAK -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.LinearGradient(
                            0f, 0f, outputWidth * 0.8f, outputHeight * 0.7f,
                            intArrayOf(
                                Color.argb((120 * intensity).toInt(), 255, 107, 53),
                                Color.argb((60 * intensity).toInt(), 255, 190, 11),
                                Color.TRANSPARENT
                            ),
                            floatArrayOf(0f, 0.45f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, outputWidth.toFloat(), outputHeight.toFloat(), p)
                }
                VideoEffectPreset.GLOW -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            outputWidth / 2f, outputHeight / 2f, maxOf(outputWidth, outputHeight) * 0.65f,
                            intArrayOf(Color.argb((75 * intensity).toInt(), 255, 255, 255), Color.TRANSPARENT),
                            floatArrayOf(0f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, outputWidth.toFloat(), outputHeight.toFloat(), p)
                }
                VideoEffectPreset.VHS -> {
                    val linePaint = Paint().apply {
                        color = Color.argb((28 * intensity).toInt(), 255, 255, 255)
                        strokeWidth = 2f
                    }
                    val step = (outputHeight / 34f).coerceAtLeast(8f)
                    var y = 0f
                    while (y < outputHeight) {
                        canvas.drawLine(0f, y, outputWidth.toFloat(), y, linePaint)
                        y += step
                    }
                }
                VideoEffectPreset.GLITCH -> {
                    val cPaint = Paint().apply { color = Color.argb((60 * intensity).toInt(), 34, 211, 238) }
                    val rPaint = Paint().apply { color = Color.argb((55 * intensity).toInt(), 255, 90, 110) }
                    canvas.drawRect(0f, outputHeight * 0.28f, outputWidth.toFloat(), outputHeight * 0.31f, cPaint)
                    canvas.drawRect(0f, outputHeight * 0.64f, outputWidth.toFloat(), outputHeight * 0.66f, rPaint)
                }
                VideoEffectPreset.RGB_SPLIT -> {
                    val cPaint = Paint().apply { color = Color.argb((30 * intensity).toInt(), 0, 255, 255) }
                    val rPaint = Paint().apply { color = Color.argb((30 * intensity).toInt(), 255, 0, 85) }
                    canvas.drawRect(0f, 0f, outputWidth * 0.96f, outputHeight.toFloat(), cPaint)
                    canvas.drawRect(outputWidth * 0.04f, 0f, outputWidth.toFloat(), outputHeight.toFloat(), rPaint)
                }
                VideoEffectPreset.FILM_GRAIN -> {
                    val gPaint = Paint().apply { color = Color.argb((45 * intensity).toInt(), 255, 255, 255) }
                    for (i in 0..120) {
                        val gx = ((i * 73 + 19) % 100) / 100f * outputWidth
                        val gy = ((i * 41 + 37) % 100) / 100f * outputHeight
                        canvas.drawCircle(gx, gy, 2.2f, gPaint)
                    }
                }
                VideoEffectPreset.PIXELATE -> {
                    val pPaint = Paint().apply {
                        color = Color.argb((35 * intensity).toInt(), 0, 0, 0)
                        strokeWidth = 1.5f
                    }
                    val cell = 24f + 24f * intensity
                    var x = 0f
                    while (x < outputWidth) {
                        canvas.drawLine(x, 0f, x, outputHeight.toFloat(), pPaint)
                        x += cell
                    }
                }
                else -> Unit
            }
        }

        // Render vignette
        if (vignetteAmount > 0.02f) {
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    outputWidth / 2f,
                    outputHeight / 2f,
                    maxOf(outputWidth, outputHeight) * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((vignetteAmount * 190).toInt().coerceIn(0, 220), 0, 0, 0)),
                    floatArrayOf(0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, outputWidth.toFloat(), outputHeight.toFloat(), vignettePaint)
        }

        // Render Image Overlays overlapping this clip
        projectData.imageOverlays.forEach { img ->
            if (overlaps(img.startTimeMs, img.startTimeMs + img.durationMs, clipStartMs, clipEndMs)) {
                val bmp = imageBitmapMap[img.id] ?: return@forEach
                canvas.save()
                val cx = outputWidth * (0.5f + img.positionX * 0.4f)
                val cy = outputHeight * (0.5f + img.positionY * 0.4f)
                canvas.translate(cx, cy)
                canvas.rotate(img.rotationDegrees)
                val targetW = outputWidth * img.scale.coerceIn(0.15f, 1.5f)
                val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
                val targetH = targetW * aspect
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = (img.opacity * 255).toInt().coerceIn(0, 255)
                }
                canvas.drawBitmap(
                    bmp,
                    null,
                    RectF(-targetW / 2f, -targetH / 2f, targetW / 2f, targetH / 2f),
                    paint
                )
                canvas.restore()
            }
        }

        // Render Stickers
        projectData.stickerLayers.forEach { sticker ->
            if (overlaps(sticker.startTimeMs, sticker.startTimeMs + sticker.durationMs, clipStartMs, clipEndMs)) {
                canvas.save()
                val cx = outputWidth * (0.5f + sticker.positionX * 0.4f)
                val cy = outputHeight * (0.5f + sticker.positionY * 0.4f)
                canvas.translate(cx, cy)
                canvas.rotate(sticker.rotationDegrees)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = (outputWidth * 0.14f) * sticker.scale.coerceIn(0.3f, 3f)
                    textAlign = Paint.Align.CENTER
                    alpha = (sticker.opacity * 255).toInt().coerceIn(0, 255)
                }
                val fm = paint.fontMetrics
                val baseline = -(fm.ascent + fm.descent) / 2f
                canvas.drawText(sticker.emojiOrCode, 0f, baseline, paint)
                canvas.restore()
            }
        }

        // Render Text Overlays
        projectData.textLayers.forEach { textItem ->
            if (overlaps(textItem.startTimeMs, textItem.startTimeMs + textItem.durationMs, clipStartMs, clipEndMs)) {
                drawTextLayerToCanvas(canvas, textItem, outputWidth, outputHeight)
            }
        }

        imageBitmapMap.values.forEach { it.recycle() }
        overlays.add(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap))
        return OverlayEffect(overlays)
    }

    private fun drawTextLayerToCanvas(
        canvas: Canvas,
        item: TextOverlayItem,
        outputWidth: Int,
        outputHeight: Int
    ) {
        if (item.text.isBlank()) return
        val scaleFactor = outputWidth / 360f
        val fontStyle = when {
            item.isBold && item.isItalic -> Typeface.BOLD_ITALIC
            item.isBold -> Typeface.BOLD
            item.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val baseFamily = when (item.fontOption) {
            TextFontOption.SANS -> Typeface.SANS_SERIF
            TextFontOption.SERIF -> Typeface.SERIF
            TextFontOption.MONO -> Typeface.MONOSPACE
            TextFontOption.BOLD_DISPLAY -> Typeface.DEFAULT_BOLD
            TextFontOption.CONDENSED -> Typeface.create("sans-serif-condensed", fontStyle)
        }
        val typeface = Typeface.create(baseFamily, fontStyle)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = item.fontSizeSp * scaleFactor * item.scale
            color = item.colorArgb.toInt()
            alpha = (item.opacity * 255).toInt().coerceIn(0, 255)
            letterSpacing = item.letterSpacing * 0.05f
            if (item.hasShadow) {
                setShadowLayer(6f * scaleFactor, 2f * scaleFactor, 3f * scaleFactor, Color.argb(180, 0, 0, 0))
            }
        }

        val align = when (item.alignment) {
            TextAlignOption.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignOption.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignOption.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val maxLayoutWidth = (outputWidth * 0.85f).toInt().coerceAtLeast(100)
        val layout = StaticLayout.Builder.obtain(item.text, 0, item.text.length, textPaint, maxLayoutWidth)
            .setAlignment(align)
            .setLineSpacing(0f, item.lineHeightMultiplier)
            .build()

        val textWidth = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 0f
        val textHeight = layout.height.toFloat()

        canvas.save()
        val cx = outputWidth * (0.5f + item.positionX * 0.4f)
        val cy = outputHeight * (0.5f + item.positionY * 0.4f)
        canvas.translate(cx, cy)
        canvas.rotate(item.rotationDegrees)

        if (item.backgroundAlpha > 0.02f) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.backgroundColorArgb.toInt()
                alpha = (item.backgroundAlpha * item.opacity * 255).toInt().coerceIn(0, 255)
            }
            val pad = 12f * scaleFactor
            val rect = RectF(
                -textWidth / 2f - pad,
                -textHeight / 2f - pad * 0.6f,
                textWidth / 2f + pad,
                textHeight / 2f + pad * 0.6f
            )
            canvas.drawRoundRect(rect, 10f * scaleFactor, 10f * scaleFactor, bgPaint)
        }

        canvas.translate(-maxLayoutWidth / 2f, -textHeight / 2f)

        if (item.outlineWidth > 0.2f) {
            val strokePaint = TextPaint(textPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = item.outlineWidth * scaleFactor * 1.6f
                color = item.outlineColorArgb.toInt()
                clearShadowLayer()
            }
            val strokeLayout = StaticLayout.Builder.obtain(
                item.text,
                0,
                item.text.length,
                strokePaint,
                maxLayoutWidth
            )
                .setAlignment(align)
                .setLineSpacing(0f, item.lineHeightMultiplier)
                .build()
            strokeLayout.draw(canvas)
        }

        layout.draw(canvas)
        canvas.restore()
    }

    private fun overlaps(startA: Long, endA: Long, startB: Long, endB: Long): Boolean {
        return startA < endB && endA > startB
    }

    private fun toGlMatrix(androidMatrix20: FloatArray, brightnessMult: Float = 1f, flashLift: Float = 0f): FloatArray {
        val m = FloatArray(16)
        m[0] = androidMatrix20[0] * brightnessMult
        m[1] = androidMatrix20[5] * brightnessMult
        m[2] = androidMatrix20[10] * brightnessMult
        m[3] = 0f

        m[4] = androidMatrix20[1] * brightnessMult
        m[5] = androidMatrix20[6] * brightnessMult
        m[6] = androidMatrix20[11] * brightnessMult
        m[7] = 0f

        m[8] = androidMatrix20[2] * brightnessMult
        m[9] = androidMatrix20[7] * brightnessMult
        m[10] = androidMatrix20[12] * brightnessMult
        m[11] = 0f

        m[12] = (androidMatrix20[4] / 255f) * brightnessMult + flashLift
        m[13] = (androidMatrix20[9] / 255f) * brightnessMult + flashLift
        m[14] = (androidMatrix20[14] / 255f) * brightnessMult + flashLift
        m[15] = 1f
        return m
    }

    private class ColorMatrixRgbEffect(androidMatrix20: FloatArray) : RgbMatrix {
        private val glMatrix16 = toGlMatrix(androidMatrix20)

        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray = glMatrix16
    }

    private class DynamicColorMatrixRgbEffect(
        private val baseAndroidMatrix20: FloatArray,
        private val clip: VideoClipItem
    ) : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
            var mult = KeyframeEvaluator.evaluate(
                clip.keyframes, KeyframeProperty.OPACITY, localMs, clip.opacity
            ).coerceIn(0f, 1f)
            var flashLift = 0f

            // Effect Fade / Flash
            val fx = clip.effect
            if (localMs in fx.startOffsetMs..(fx.startOffsetMs + fx.durationMs)) {
                val dur = fx.durationMs.toFloat().coerceAtLeast(1f)
                when (fx.preset) {
                    VideoEffectPreset.FADE -> {
                        val p = ((localMs - fx.startOffsetMs) / dur).coerceIn(0f, 1f)
                        mult *= (1f - (1f - p) * fx.intensity).coerceIn(0f, 1f)
                    }
                    VideoEffectPreset.FLASH -> {
                        val t = ((localMs - fx.startOffsetMs) % 1000L) / 1000f
                        flashLift += abs(sin(t * Math.PI * 4)).toFloat() * 0.55f * fx.intensity
                    }
                    else -> Unit
                }
            }

            // Transition Fade / Cross Dissolve / Blur / Flash
            val tr = clip.transitionOut
            val remaining = clip.effectiveDurationMs - localMs
            if (tr.preset != TransitionPreset.NONE && remaining in 0L..tr.durationMs) {
                val p = (1f - (remaining.toFloat() / tr.durationMs.toFloat().coerceAtLeast(1f))).coerceIn(0f, 1f)
                when (tr.preset) {
                    TransitionPreset.FADE,
                    TransitionPreset.CROSS_DISSOLVE,
                    TransitionPreset.BLUR -> mult *= (1f - p)
                    TransitionPreset.FLASH -> flashLift += p * 0.75f
                    else -> Unit
                }
            }

            return toGlMatrix(baseAndroidMatrix20, mult, flashLift)
        }
    }
}
