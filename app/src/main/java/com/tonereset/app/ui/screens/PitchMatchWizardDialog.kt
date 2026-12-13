package com.tonereset.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tonereset.app.audio.PairwiseChoice
import com.tonereset.app.audio.PitchMatchPhase
import com.tonereset.app.audio.PitchMatchUiState
import com.tonereset.app.model.EarChannel
import com.tonereset.app.ui.theme.ToneColors
import kotlin.math.roundToInt

@Composable
fun PitchMatchWizardDialog(
    state: PitchMatchUiState,
    isPlaying: Boolean,
    auditionLevel: Float,
    onAuditionLevelChange: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSelectListeningSlot: (Int) -> Unit,
    onSelectPlaybackEar: (EarChannel) -> Unit,
    onSelectMaxCeiling: (Float) -> Unit,
    onRespond: (PairwiseChoice) -> Unit,
    onUndo: () -> Unit,
    onSelectOctave: (Int) -> Unit,
    onConfirmOctave: () -> Unit,
    onNextPass: () -> Unit,
    onToggleRevealHz: () -> Unit,
    onApplyResult: (applyToBothLinked: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(ToneColors.Surface)
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Guided A/B Pitch Match",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.TextPrimary
                    )
                    Text(
                        text = "Matching ${state.targetEar.label} Ringing • Pass ${state.passNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.AmberCenter
                    )
                }

                if (state.phase != PitchMatchPhase.RESULT) {
                    FilterChip(
                        selected = state.revealHz,
                        onClick = onToggleRevealHz,
                        label = { Text(if (state.revealHz) "Hz Shown" else "Blinded") }
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close guided test",
                        tint = ToneColors.TextSecondary
                    )
                }
            }

            // Playback ear & range ceiling controls
            if (state.phase != PitchMatchPhase.RESULT) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ToneColors.SurfaceElevated)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val earOptions = listOf(EarChannel.LEFT, EarChannel.RIGHT)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Play test tones in:",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(10000f to "≤ 10 kHz", 14000f to "≤ 14 kHz").forEach { (ceil, lbl) ->
                                FilterChip(
                                    selected = state.maxCeilingHz == ceil,
                                    onClick = { onSelectMaxCeiling(ceil) },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        earOptions.forEachIndexed { idx, ear ->
                            SegmentedButton(
                                selected = state.playbackEar == ear,
                                onClick = { onSelectPlaybackEar(ear) },
                                shape = SegmentedButtonDefaults.itemShape(idx, earOptions.size)
                            ) {
                                Text("${ear.label} Ear")
                            }
                        }
                    }

                    if (state.playbackEar != state.targetEar) {
                        Text(
                            text = "Contralateral mode: playing clearer tones in ${state.playbackEar.label} ear to match ${state.targetEar.label} ringing.",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.CyanLower
                        )
                    }
                }
            }

            when (state.phase) {
                PitchMatchPhase.PAIRWISE_AB -> {
                    val progress = (state.stepNumber.toFloat() / state.maxSteps.toFloat()).coerceIn(0.1f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Step ${state.stepNumber} of ${state.maxSteps}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                        Text(
                            text = if (state.revealHz) {
                                "T1 ${state.tone1Hz.roundToInt()} Hz vs T2 ${state.tone2Hz.roundToInt()} Hz"
                            } else {
                                "Tap Tone 1 & Tone 2 at your own pace"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.CyanLower
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = ToneColors.CyanLower,
                        trackColor = ToneColors.SurfaceElevated
                    )

                    // User-paced tappable Tone 1 & Tone 2 audition cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PairSlotCard(
                            title = "Tone 1",
                            subtitle = if (state.revealHz) "${state.tone1Hz.roundToInt()} Hz" else "Lower of pair",
                            selected = state.listeningSlot == 1,
                            isPlaying = isPlaying && state.listeningSlot == 1,
                            accent = ToneColors.CyanLower,
                            onClick = { onSelectListeningSlot(1) },
                            modifier = Modifier.weight(1f)
                        )
                        PairSlotCard(
                            title = "Tone 2",
                            subtitle = if (state.revealHz) "${state.tone2Hz.roundToInt()} Hz" else "Higher of pair",
                            selected = state.listeningSlot == 2,
                            isPlaying = isPlaying && state.listeningSlot == 2,
                            accent = ToneColors.LavenderUpper,
                            onClick = { onSelectListeningSlot(2) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    PlayPauseAndLoudnessBlock(
                        isPlaying = isPlaying,
                        auditionLevel = auditionLevel,
                        onTogglePlayPause = onTogglePlayPause,
                        onAuditionLevelChange = onAuditionLevelChange
                    )

                    Text(
                        text = "Which sounds closer to your ringing?",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToneColors.TextPrimary
                    )

                    Button(
                        onClick = { onRespond(PairwiseChoice.TONE_1_CLOSER) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower.copy(alpha = 0.22f),
                            contentColor = ToneColors.CyanLower
                        )
                    ) {
                        Text("Tone 1 is closer", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { onRespond(PairwiseChoice.RIGHT_IN_BETWEEN) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.EmeraldActive.copy(alpha = 0.22f),
                            contentColor = ToneColors.EmeraldActive
                        )
                    ) {
                        Text("Right in between", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { onRespond(PairwiseChoice.TONE_2_CLOSER) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.LavenderUpper.copy(alpha = 0.22f),
                            contentColor = ToneColors.LavenderUpper
                        )
                    ) {
                        Text("Tone 2 is closer", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRespond(PairwiseChoice.CANT_HEAR_TONE_2) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Can't hear Tone 2", color = ToneColors.AmberCenter, maxLines = 1)
                        }
                        if (state.canUndo) {
                            OutlinedButton(onClick = onUndo) {
                                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                                Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                                Text("Undo")
                            }
                        }
                    }
                }

                PitchMatchPhase.OCTAVE_CHECK -> {
                    Text(
                        text = "Octave Confusion Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.CyanLower
                    )
                    Text(
                        text = "Tap each tone to listen, then confirm which matches your ringing best.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextSecondary
                    )

                    state.octaveOptions.forEachIndexed { idx, opt ->
                        val selected = idx == state.selectedOctaveIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) ToneColors.EmeraldActive.copy(alpha = 0.16f)
                                    else ToneColors.SurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (selected) ToneColors.EmeraldActive else ToneColors.Outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectOctave(idx) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) ToneColors.EmeraldActive else ToneColors.TextPrimary
                            )
                            Text(
                                text = if (state.revealHz) "${opt.freqHz.roundToInt()} Hz (${opt.ratioLabel})"
                                else if (selected && isPlaying) "Playing…"
                                else "Tap to audition",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) ToneColors.EmeraldActive else ToneColors.TextSecondary
                            )
                        }
                    }

                    PlayPauseAndLoudnessBlock(
                        isPlaying = isPlaying,
                        auditionLevel = auditionLevel,
                        onTogglePlayPause = onTogglePlayPause,
                        onAuditionLevelChange = onAuditionLevelChange
                    )

                    Button(
                        onClick = onConfirmOctave,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text("Confirm Match", fontWeight = FontWeight.Bold)
                    }

                    if (state.canUndo) {
                        OutlinedButton(
                            onClick = onUndo,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Back to A/B Comparison")
                        }
                    }
                }

                PitchMatchPhase.RESULT -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ToneColors.SurfaceElevated)
                            .border(1.dp, ToneColors.AmberCenter.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.recommendedHz.roundToInt()} Hz",
                                style = MaterialTheme.typography.headlineMedium,
                                color = ToneColors.AmberCenter,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Matched ${state.targetEar.label} Ringing",
                                style = MaterialTheme.typography.labelMedium,
                                color = ToneColors.TextSecondary
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ToneColors.SurfaceElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.completedPassesHz.forEachIndexed { idx, hz ->
                            Text(
                                text = "Pass ${idx + 1}: ${hz.roundToInt()} Hz",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ToneColors.TextPrimary
                            )
                        }
                        state.spreadPercent?.let { spread ->
                            val highConsistency = spread <= 6f
                            Text(
                                text = if (highConsistency) {
                                    "High consistency (±${"%.1f".format(spread)}% spread)"
                                } else {
                                    "Moderate spread (±${"%.1f".format(spread)}%) — consider another blind pass"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (highConsistency) ToneColors.EmeraldActive else ToneColors.AmberCenter
                            )
                        }
                    }

                    Button(
                        onClick = { onApplyResult(true) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text("Apply to Both Ears (Linked)", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { onApplyResult(false) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apply to ${state.targetEar.label} Ear Only")
                    }

                    OutlinedButton(
                        onClick = onNextPass,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Run Pass ${state.passNumber + 1} (Blind Check)")
                    }
                }
            }
        }
    }
}

@Composable
private fun PairSlotCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.20f) else ToneColors.SurfaceElevated)
            .border(1.5.dp, if (selected) accent else ToneColors.Outline, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isPlaying) "● $title" else title,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) accent else ToneColors.TextPrimary
        )
        Text(
            text = if (isPlaying) "Playing • $subtitle" else "Tap • $subtitle",
            style = MaterialTheme.typography.labelMedium,
            color = ToneColors.TextSecondary
        )
    }
}

@Composable
private fun PlayPauseAndLoudnessBlock(
    isPlaying: Boolean,
    auditionLevel: Float,
    onTogglePlayPause: () -> Unit,
    onAuditionLevelChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ToneColors.SurfaceElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Loudness ${(auditionLevel * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = ToneColors.TextPrimary
            )
            OutlinedButton(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                Text(if (isPlaying) "Pause" else "Play")
            }
        }
        Slider(
            value = auditionLevel,
            onValueChange = onAuditionLevelChange,
            valueRange = 0.05f..1.0f,
            colors = SliderDefaults.colors(
                thumbColor = ToneColors.CyanLower,
                activeTrackColor = ToneColors.CyanLower
            )
        )
    }
}
