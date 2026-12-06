package com.example.feature.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.util.TimeFormatter
import com.example.domain.model.VideoClipItem
import com.example.domain.model.VideoEffectPreset

@Composable
fun EffectsPanel(
    selectedClip: VideoClipItem?,
    onSetEffect: (VideoEffectPreset, Float, Long, Long?) -> Unit,
    onDeleteEffect: () -> Unit
) {
    if (selectedClip == null) {
        Text(
            text = "Select a clip to apply visual effects.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
        return
    }

    val fx = selectedClip.effect
    val maxEffectDuration = maxOf(selectedClip.effectiveDurationMs, 30_000L)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(VideoEffectPreset.entries) { preset ->
                FilterChip(
                    selected = fx.preset == preset,
                    onClick = {
                        if (preset == VideoEffectPreset.NONE) {
                            onDeleteEffect()
                        } else {
                            onSetEffect(preset, fx.intensity, fx.durationMs, fx.startOffsetMs)
                        }
                    },
                    label = { Text(preset.label) }
                )
            }
            if (fx.preset != VideoEffectPreset.NONE) {
                item {
                    IconButton(
                        onClick = onDeleteEffect,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_effect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete effect",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        if (fx.preset != VideoEffectPreset.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Intensity", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = fx.intensity,
                    onValueChange = { onSetEffect(fx.preset, it, fx.durationMs, fx.startOffsetMs) },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f)
                )
                Text("Start", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = fx.startOffsetMs.toFloat(),
                    onValueChange = {
                        onSetEffect(fx.preset, fx.intensity, fx.durationMs, it.toLong())
                    },
                    valueRange = 0f..(selectedClip.effectiveDurationMs - 200L).coerceAtLeast(100L).toFloat(),
                    modifier = Modifier.weight(0.9f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Dur ${TimeFormatter.formatDuration(fx.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = {
                        onSetEffect(
                            fx.preset,
                            fx.intensity,
                            (fx.durationMs - 500L).coerceAtLeast(300L),
                            fx.startOffsetMs
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("effect_duration_decrease_button")
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease effect duration")
                }
                Slider(
                    value = fx.durationMs.toFloat(),
                    onValueChange = { onSetEffect(fx.preset, fx.intensity, it.toLong(), fx.startOffsetMs) },
                    valueRange = 300f..maxEffectDuration.toFloat(),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        onSetEffect(
                            fx.preset,
                            fx.intensity,
                            (fx.durationMs + 500L).coerceAtMost(maxEffectDuration),
                            fx.startOffsetMs
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("effect_duration_increase_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase effect duration")
                }
            }
        }
    }
}
