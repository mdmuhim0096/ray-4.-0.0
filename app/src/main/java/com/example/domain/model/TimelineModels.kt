package com.example.domain.model

import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.MediaType
import com.example.core.model.ResolutionPreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class VideoFilterPreset(val label: String) {
    NONE("Original"),
    CINEMATIC("Cinematic"),
    VINTAGE("Vintage"),
    BLACK_AND_WHITE("B&W"),
    WARM("Warm"),
    COOL("Cool"),
    RETRO("Retro"),
    BRIGHT("Bright"),
    DARK("Dark"),
    NATURAL("Natural"),
    FILM("Film"),
    SEPIA("Sepia"),
    VIVID("Vivid")
}

@Serializable
enum class VideoEffectPreset(val label: String) {
    NONE("None"),
    BLUR("Blur"),
    GAUSSIAN_BLUR("Gaussian Blur"),
    MOTION_BLUR("Motion Blur"),
    GLITCH("Glitch"),
    VHS("VHS"),
    FILM_GRAIN("Film Grain"),
    GLOW("Glow"),
    FADE("Fade"),
    LIGHT_LEAK("Light Leak"),
    RGB_SPLIT("RGB Split"),
    PIXELATE("Pixelate"),
    SHAKE("Shake"),
    ZOOM("Zoom"),
    FLASH("Flash")
}

@Serializable
enum class TransitionPreset(val label: String) {
    NONE("None"),
    FADE("Fade"),
    CROSS_DISSOLVE("Cross Dissolve"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    SPIN("Spin"),
    WIPE("Wipe"),
    BLUR("Blur"),
    FLASH("Flash")
}

@Serializable
enum class TextAnimationType(val label: String) {
    NONE("None"),
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    SLIDE_IN("Slide In"),
    SLIDE_OUT("Slide Out"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    BOUNCE("Bounce"),
    TYPEWRITER("Typewriter")
}

@Serializable
enum class TextFontOption(val label: String) {
    SANS("Clean Sans"),
    SERIF("Classic Serif"),
    MONO("Studio Mono"),
    BOLD_DISPLAY("Bold Impact"),
    CONDENSED("Condensed")
}

@Serializable
enum class TextAlignOption(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

@Serializable
enum class VoiceEffectType(val label: String, val pitch: Float, val speedMultiplier: Float) {
    NONE("Normal", 1.0f, 1.0f),
    CHIPMUNK("High Pitch", 1.45f, 1.0f),
    DEEP("Deep Voice", 0.72f, 1.0f),
    ROBOT("Robot", 0.88f, 0.95f),
    ECHO("Studio Echo", 1.05f, 0.98f)
}

@Serializable
enum class CanvasBackgroundMode(val label: String) {
    BLACK("Black"),
    WHITE("White"),
    CUSTOM("Custom Color"),
    BLUR("Blur")
}

@Serializable
enum class CanvasFitMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    CUSTOM("Custom")
}

@Serializable
enum class KeyframeProperty(val label: String) {
    POSITION_X("Pos X"),
    POSITION_Y("Pos Y"),
    SCALE("Scale"),
    ROTATION("Rotation"),
    OPACITY("Opacity")
}

@Serializable
enum class KeyframeEasing(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In/Out")
}

@Serializable
data class KeyframePoint(
    val id: String,
    val timeOffsetMs: Long,
    val property: KeyframeProperty,
    val value: Float,
    val easing: KeyframeEasing = KeyframeEasing.LINEAR
)

@Serializable
data class CropRectData(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
)

@Serializable
data class ChromaKeySettings(
    val enabled: Boolean = false,
    val keyColorArgb: Long = 0xFF00FF00L,
    val tolerance: Float = 0.25f,
    val softness: Float = 0.1f
)

@Serializable
data class FilterSettings(
    val preset: VideoFilterPreset = VideoFilterPreset.NONE,
    val intensity: Float = 1f
)

@Serializable
data class AdjustmentSettings(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 0f,        // -1f..1f
    val saturation: Float = 0f,      // -1f..1f
    val exposure: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,     // -1f..1f
    val tint: Float = 0f,            // -1f..1f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val sharpen: Float = 0f,         // 0f..1f
    val fade: Float = 0f,            // 0f..1f
    val vignette: Float = 0f         // 0f..1f
) {
    fun isDefault(): Boolean =
        brightness == 0f && contrast == 0f && saturation == 0f && exposure == 0f &&
            temperature == 0f && tint == 0f && highlights == 0f && shadows == 0f &&
            sharpen == 0f && fade == 0f && vignette == 0f
}

@Serializable
data class EffectSettings(
    val preset: VideoEffectPreset = VideoEffectPreset.NONE,
    val intensity: Float = 0.65f,
    val startOffsetMs: Long = 0L,
    val durationMs: Long = 3000L
)

@Serializable
data class TransitionSettings(
    val preset: TransitionPreset = TransitionPreset.NONE,
    val durationMs: Long = 600L
)

@Serializable
data class CanvasSettings(
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val backgroundMode: CanvasBackgroundMode = CanvasBackgroundMode.BLACK,
    val customColorArgb: Long = 0xFF1E2334L,
    val fitMode: CanvasFitMode = CanvasFitMode.FIT
)

@Serializable
data class VideoClipItem(
    val id: String,
    val assetId: String,
    val sourceUri: String,
    val displayName: String,
    val mediaType: MediaType,
    val thumbnailPath: String? = null,
    val originalDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = originalDurationMs,
    val speed: Float = 1f,
    val isReversed: Boolean = false,
    val reversedFilePath: String? = null,
    val isFrozen: Boolean = false,
    val freezeDurationMs: Long = 3000L,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val voiceEffect: VoiceEffectType = VoiceEffectType.NONE,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: CropRectData = CropRectData(),
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val chromaKey: ChromaKeySettings = ChromaKeySettings(),
    val filter: FilterSettings = FilterSettings(),
    val adjustments: AdjustmentSettings = AdjustmentSettings(),
    val effect: EffectSettings = EffectSettings(),
    val transitionOut: TransitionSettings = TransitionSettings(),
    val keyframes: List<KeyframePoint> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = if (isFrozen) {
            freezeDurationMs.coerceAtLeast(300L)
        } else {
            val trimmed = (trimEndMs - trimStartMs).coerceAtLeast(200L)
            (trimmed / speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(200L)
        }
}

@Serializable
data class AudioClipItem(
    val id: String,
    val assetId: String,
    val sourceUri: String,
    val displayName: String,
    val startTimeMs: Long = 0L,
    val originalDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = originalDurationMs,
    val targetDurationMs: Long = 0L,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val voiceEffect: VoiceEffectType = VoiceEffectType.NONE,
    val waveformPeaks: List<Float> = emptyList(),
    val isVoiceover: Boolean = false,
    val isSoundEffect: Boolean = false
) {
    val sourceTrimDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(200L)

    val effectiveDurationMs: Long
        get() = if (targetDurationMs > 0L) targetDurationMs.coerceIn(200L, 120_000L)
        else sourceTrimDurationMs
}

@Serializable
data class TextOverlayItem(
    val id: String,
    val text: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val fontOption: TextFontOption = TextFontOption.SANS,
    val fontSizeSp: Float = 28f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val alignment: TextAlignOption = TextAlignOption.CENTER,
    val outlineWidth: Float = 0f,
    val outlineColorArgb: Long = 0xFF000000L,
    val hasShadow: Boolean = true,
    val backgroundColorArgb: Long = 0x00000000L,
    val backgroundAlpha: Float = 0f,
    val letterSpacing: Float = 0f,
    val lineHeightMultiplier: Float = 1.2f,
    val rotationDegrees: Float = 0f,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val opacity: Float = 1f,
    val animation: TextAnimationType = TextAnimationType.NONE,
    val keyframes: List<KeyframePoint> = emptyList()
)

@Serializable
data class StickerOverlayItem(
    val id: String,
    val emojiOrCode: String,
    val label: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val keyframes: List<KeyframePoint> = emptyList()
)

@Serializable
data class ImageOverlayItem(
    val id: String,
    val sourceUri: String,
    val thumbnailPath: String?,
    val displayName: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 0.45f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val keyframes: List<KeyframePoint> = emptyList()
)

@Serializable
data class TimelineProjectData(
    val videoClips: List<VideoClipItem> = emptyList(),
    val audioClips: List<AudioClipItem> = emptyList(),
    val textLayers: List<TextOverlayItem> = emptyList(),
    val stickerLayers: List<StickerOverlayItem> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val canvas: CanvasSettings = CanvasSettings()
) {
    fun totalDurationMillis(): Long {
        val videoTotal = videoClips.sumOf { it.effectiveDurationMs }
        val audioMax = audioClips.maxOfOrNull { it.startTimeMs + it.effectiveDurationMs } ?: 0L
        val textMax = textLayers.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        val stickerMax = stickerLayers.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        val overlayMax = imageOverlays.maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0L
        return maxOf(videoTotal, audioMax, textMax, stickerMax, overlayMax)
    }

    fun clipStartOffsets(): List<Pair<VideoClipItem, Long>> {
        var cursor = 0L
        return videoClips.map { clip ->
            val pair = clip to cursor
            cursor += clip.effectiveDurationMs
            pair
        }
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun fromJson(raw: String?): TimelineProjectData {
            if (raw.isNullOrBlank() || raw == "{}") return TimelineProjectData()
            return runCatching { json.decodeFromString<TimelineProjectData>(raw) }
                .getOrDefault(TimelineProjectData())
        }

        fun toJson(data: TimelineProjectData): String {
            return json.encodeToString(data)
        }
    }
}

@Serializable
enum class VideoCodecPreset(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", "video/avc"),
    H265("H.265 (HEVC)", "video/hevc")
}

@Serializable
enum class ExportQualityPreset(val label: String, val bitrateMultiplier: Float) {
    LOW("Compact", 0.6f),
    MEDIUM("Balanced", 1.0f),
    HIGH("High Quality", 1.6f),
    ULTRA("Master", 2.4f)
}

data class ExportConfig(
    val resolution: ResolutionPreset = ResolutionPreset.P1080,
    val frameRate: FrameRatePreset = FrameRatePreset.FPS_30,
    val codec: VideoCodecPreset = VideoCodecPreset.H264,
    val quality: ExportQualityPreset = ExportQualityPreset.HIGH,
    val saveToGallery: Boolean = true
) {
    fun targetBitrateBps(): Int {
        val base = when (resolution) {
            ResolutionPreset.P480 -> 2_500_000
            ResolutionPreset.P720 -> 5_000_000
            ResolutionPreset.P1080 -> 10_000_000
            ResolutionPreset.P2K -> 18_000_000
            ResolutionPreset.P4K -> 35_000_000
        }
        return (base * quality.bitrateMultiplier).toInt()
    }
}
