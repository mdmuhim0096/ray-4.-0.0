package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.core.model.AspectRatioPreset
import com.example.core.model.FrameRatePreset
import com.example.core.model.MediaType
import com.example.core.model.ResolutionPreset
import com.example.domain.model.AdjustmentSettings
import com.example.domain.model.AudioClipItem
import com.example.domain.model.CanvasSettings
import com.example.domain.model.ChromaKeySettings
import com.example.domain.model.EffectSettings
import com.example.domain.model.ExportConfig
import com.example.domain.model.ExportQualityPreset
import com.example.domain.model.FilterSettings
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextOverlayItem
import com.example.domain.model.TimelineProjectData
import com.example.domain.model.TransitionPreset
import com.example.domain.model.TransitionSettings
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoCodecPreset
import com.example.domain.model.VideoEffectPreset
import com.example.domain.model.VideoFilterPreset
import com.example.engine.audio.GainFadeAudioProcessor
import com.example.engine.video.VideoEffectProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineModelsTest {

    @Test
    fun `video clip effectiveDurationMs accounts for trim and speed`() {
        val clip = VideoClipItem(
            id = "v1",
            assetId = "a1",
            sourceUri = "file:///tmp/test.mp4",
            displayName = "Clip 1",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 8_000L,
            speed = 2.0f
        )
        assertEquals(3_000L, clip.effectiveDurationMs)
    }

    @Test
    fun `frozen clip uses freezeDurationMs`() {
        val clip = VideoClipItem(
            id = "v2",
            assetId = "a2",
            sourceUri = "file:///tmp/test.mp4",
            displayName = "Frozen",
            mediaType = MediaType.VIDEO,
            originalDurationMs = 10_000L,
            isFrozen = true,
            freezeDurationMs = 4_200L
        )
        assertEquals(4_200L, clip.effectiveDurationMs)
    }

    @Test
    fun `timeline json roundtrip preserves clips overlays chroma and text spacing`() {
        val original = TimelineProjectData(
            videoClips = listOf(
                VideoClipItem(
                    id = "c1",
                    assetId = "a1",
                    sourceUri = "file:///tmp/1.mp4",
                    displayName = "One",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 5_000L,
                    chromaKey = ChromaKeySettings(
                        enabled = true,
                        keyColorArgb = 0xFF00FF00L,
                        tolerance = 0.4f,
                        softness = 0.2f
                    ),
                    filter = FilterSettings(VideoFilterPreset.CINEMATIC, 0.8f),
                    adjustments = AdjustmentSettings(brightness = 0.2f, vignette = 0.4f),
                    transitionOut = TransitionSettings(TransitionPreset.CROSS_DISSOLVE, 700L)
                )
            ),
            audioClips = listOf(
                AudioClipItem(
                    id = "au1",
                    assetId = "aa1",
                    sourceUri = "file:///tmp/music.mp3",
                    displayName = "Music",
                    startTimeMs = 1_000L,
                    originalDurationMs = 6_000L
                )
            ),
            textLayers = listOf(
                TextOverlayItem(
                    id = "t1",
                    text = "Ray Studio",
                    startTimeMs = 500L,
                    durationMs = 2_500L,
                    letterSpacing = 0.08f,
                    lineHeightMultiplier = 1.4f,
                    rotationDegrees = 15f,
                    outlineColorArgb = 0xFF000000L
                )
            ),
            canvas = CanvasSettings(aspectRatio = AspectRatioPreset.RATIO_16_9)
        )

        val json = TimelineProjectData.toJson(original)
        val restored = TimelineProjectData.fromJson(json)
        assertEquals(original, restored)
        assertEquals(7_000L, restored.totalDurationMillis())
    }

    @Test
    fun `export config scales target bitrate cleanly`() {
        val cfg = ExportConfig(
            resolution = ResolutionPreset.P1080,
            frameRate = FrameRatePreset.FPS_60,
            codec = VideoCodecPreset.H264,
            quality = ExportQualityPreset.HIGH
        )
        assertTrue(cfg.targetBitrateBps() > 10_000_000)
    }

    @Test
    fun `gain fade audio processor scales pcm volume and fade envelope`() {
        val processor = GainFadeAudioProcessor(
            volume = 0.5f,
            clipDurationMs = 2000L,
            fadeInMs = 1000L,
            fadeOutMs = 0L
        )
        processor.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val sampleCount = 1000 // 1000 ms @ 1000 Hz
        val input = ByteBuffer.allocateDirect(sampleCount * 2).order(ByteOrder.nativeOrder())
        repeat(sampleCount) {
            input.putShort(10_000.toShort())
        }
        input.flip()

        processor.queueInput(input)
        val output = processor.output.order(ByteOrder.nativeOrder())

        val firstSample = output.getShort(0).toInt()
        val midSample = output.getShort(500 * 2).toInt()
        val endSample = output.getShort(999 * 2).toInt()

        assertEquals(0, firstSample)
        assertTrue("Expected mid sample near 2500, got $midSample", midSample in 2300..2700)
        assertTrue("Expected end sample near 5000, got $endSample", endSample in 4700..5100)
    }

    @Test
    fun `chroma key green suppression attenuates green channel in matrix`() {
        val defaultMatrix = VideoEffectProcessor.chromaKeySpillMatrix(
            ChromaKeySettings(enabled = false)
        )
        val greenKeyMatrix = VideoEffectProcessor.chromaKeySpillMatrix(
            ChromaKeySettings(
                enabled = true,
                keyColorArgb = 0xFF00FF00L,
                tolerance = 0.6f
            )
        )
        // Green diagonal element index is 6 in 4x5 ColorMatrix
        assertTrue(greenKeyMatrix[6] < defaultMatrix[6])
    }

    @Test
    fun `audio clip targetDurationMs extends effectiveDurationMs and preserves json roundtrip`() {
        val sfx = AudioClipItem(
            id = "sfx1",
            assetId = "sfx_BOOM",
            sourceUri = "file:///tmp/boom.wav",
            displayName = "Cinematic Boom",
            startTimeMs = 1_000L,
            originalDurationMs = 950L,
            trimStartMs = 0L,
            trimEndMs = 950L,
            targetDurationMs = 4_500L,
            isSoundEffect = true
        )
        assertEquals(950L, sfx.sourceTrimDurationMs)
        assertEquals(4_500L, sfx.effectiveDurationMs)

        val timeline = TimelineProjectData(audioClips = listOf(sfx))
        val restored = TimelineProjectData.fromJson(TimelineProjectData.toJson(timeline))
        assertEquals(4_500L, restored.audioClips.single().effectiveDurationMs)
        assertEquals(5_500L, restored.totalDurationMillis())
    }

    @Test
    fun `new text overlay defaults to NONE animation for immediate preview visibility`() {
        val text = TextOverlayItem(id = "t_new", text = "Visible Now")
        assertEquals(TextAnimationType.NONE, text.animation)
    }

    @Test
    fun `effect settings support start offset, extended duration, and reset`() {
        val fx = EffectSettings(
            preset = VideoEffectPreset.RGB_SPLIT,
            intensity = 0.8f,
            startOffsetMs = 1_200L,
            durationMs = 8_000L
        )
        assertEquals(VideoEffectPreset.RGB_SPLIT, fx.preset)
        assertEquals(1_200L, fx.startOffsetMs)
        assertEquals(8_000L, fx.durationMs)
        val cleared = EffectSettings()
        assertEquals(VideoEffectPreset.NONE, cleared.preset)
    }

    @Test
    fun `reversed video clip and custom text size survive json roundtrip`() {
        val timeline = TimelineProjectData(
            videoClips = listOf(
                VideoClipItem(
                    id = "rev1",
                    assetId = "a_rev",
                    sourceUri = "file:///tmp/src.mp4",
                    displayName = "Clip",
                    mediaType = MediaType.VIDEO,
                    originalDurationMs = 4_000L,
                    isReversed = true,
                    reversedFilePath = "/data/user/0/com.aistudio.cutframe.kxmpzq/files/reversed/rev_1.mp4"
                )
            ),
            textLayers = listOf(
                TextOverlayItem(
                    id = "txt_big",
                    text = "Title",
                    fontSizeSp = 72f
                )
            )
        )
        val restored = TimelineProjectData.fromJson(TimelineProjectData.toJson(timeline))
        assertTrue(restored.videoClips.single().isReversed)
        assertEquals(
            "/data/user/0/com.aistudio.cutframe.kxmpzq/files/reversed/rev_1.mp4",
            restored.videoClips.single().reversedFilePath
        )
        assertEquals(72f, restored.textLayers.single().fontSizeSp, 0.01f)
    }
}
