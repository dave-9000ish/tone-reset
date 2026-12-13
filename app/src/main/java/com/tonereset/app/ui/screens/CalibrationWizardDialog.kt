package com.tonereset.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.tonereset.app.audio.BalanceDirection
import com.tonereset.app.audio.CalibrationPhase
import com.tonereset.app.audio.CalibrationUiState
import com.tonereset.app.model.EarChannel
import com.tonereset.app.ui.theme.ToneColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CalibrationWizardDialog(
    state: CalibrationUiState,
    isPlaying: Boolean,
    masterVolume: Float,
    onMasterVolumeChange: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSelectEar: (EarChannel) -> Unit,
    onSelectStepDb: (Float) -> Unit,
    onNudgeBalance: (BalanceDirection) -> Unit,
    onResetTone: () -> Unit,
    onNextStep: () -> Unit,
    onPreviousStep: () -> Unit,
    onSelectEqualizeTone: (Int) -> Unit,
    onNudgeEqualizeLevel: (Float) -> Unit,
    onSaveAndClose: () -> Unit,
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
                        text = "Guided Loudness Calibration",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.TextPrimary
                    )
                    Text(
                        text = if (state.phase == CalibrationPhase.LR_BALANCE) {
                            "Stage 1 of 2 • Left / Right Centering"
                        } else {
                            "Stage 2 of 2 • Equalize All 4 Tones"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.AmberCenter
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close calibration",
                        tint = ToneColors.TextSecondary
                    )
                }
            }

            if (state.phase == CalibrationPhase.LR_BALANCE) {
                val idx = state.toneIndex.coerceIn(0, 3)
                val lFreq = state.leftFreqs.getOrElse(idx) { 6000f }
                val rFreq = state.rightFreqs.getOrElse(idx) { 6000f }
                val gain = state.gains[idx]
                val freqLabel = if (abs(lFreq - rFreq) < 1f) {
                    "${lFreq.roundToInt()} Hz"
                } else {
                    "L ${lFreq.roundToInt()} / R ${rFreq.roundToInt()} Hz"
                }
                val stepInt = state.stepDb.roundToInt()

                Text(
                    text = "Set your phone volume to your normal quiet therapy level first — start soft and switch to 1 dB for fine balance near threshold.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ToneColors.SurfaceElevated)
                        .padding(10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tone f${idx + 1} of 4",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.TextSecondary
                    )
                    Text(
                        text = freqLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.CyanLower,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LinearProgressIndicator(
                    progress = { (idx + 1) / 4f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = ToneColors.CyanLower,
                    trackColor = ToneColors.SurfaceElevated
                )

                Text(
                    text = "Tap Left, Right, or Both to check centering at your own pace:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(EarChannel.LEFT, EarChannel.BOTH, EarChannel.RIGHT).forEach { ear ->
                        val selected = state.listeningEar == ear
                        val accent = when (ear) {
                            EarChannel.LEFT -> ToneColors.CyanLower
                            EarChannel.BOTH -> ToneColors.EmeraldActive
                            EarChannel.RIGHT -> ToneColors.AmberCenter
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.20f)
                                    else ToneColors.SurfaceElevated
                                )
                                .border(
                                    1.5.dp,
                                    if (selected) accent else ToneColors.Outline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectEar(ear) }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (selected && isPlaying) "● ${ear.label}" else ear.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) accent else ToneColors.TextPrimary
                            )
                        }
                    }
                }

                // Current trim readout + Step size + Reset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ToneColors.SurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Left: ${fmtDb(gain.leftDb)}  •  Right: ${fmtDb(gain.rightDb)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToneColors.TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(1f, 2f).forEach { s ->
                            FilterChip(
                                selected = state.stepDb == s,
                                onClick = { onSelectStepDb(s) },
                                label = { Text("${s.roundToInt()} dB") }
                            )
                        }
                        IconButton(onClick = onResetTone) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset tone to 0 dB",
                                tint = ToneColors.TextSecondary
                            )
                        }
                    }
                }

                Button(
                    onClick = { onNudgeBalance(BalanceDirection.LEFT_QUIETER) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToneColors.CyanLower.copy(alpha = 0.22f),
                        contentColor = ToneColors.CyanLower
                    )
                ) {
                    Text("Left is quieter (+$stepInt dB)", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onNudgeBalance(BalanceDirection.RIGHT_QUIETER) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToneColors.AmberCenter.copy(alpha = 0.22f),
                        contentColor = ToneColors.AmberCenter
                    )
                ) {
                    Text("Right is quieter (+$stepInt dB)", fontWeight = FontWeight.Bold)
                }

                SoftnessAndPlayBlock(
                    isPlaying = isPlaying,
                    masterVolume = masterVolume,
                    onTogglePlayPause = onTogglePlayPause,
                    onMasterVolumeChange = onMasterVolumeChange
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (idx > 0) {
                        OutlinedButton(
                            onClick = onPreviousStep,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Back")
                        }
                    }
                    Button(
                        onClick = onNextStep,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text(
                            text = if (idx < 3) "Next Tone →" else "Equalize All 4 →",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Stage 2: EQUALIZE_TONES
                val stepInt = state.stepDb.roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step size:",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1f, 2f).forEach { s ->
                            FilterChip(
                                selected = state.stepDb == s,
                                onClick = { onSelectStepDb(s) },
                                label = { Text("${s.roundToInt()} dB") }
                            )
                        }
                    }
                }
                Text(
                    text = "Tap across f1–f4 in Both ears. Nudge any tone softer or louder so all four feel equally soft — your L/R balance stays locked.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextSecondary
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 2) {
                                val idx = row * 2 + col
                                val selected = state.toneIndex == idx
                                val g = state.gains[idx]
                                val lFreq = state.leftFreqs.getOrElse(idx) { 6000f }
                                val rFreq = state.rightFreqs.getOrElse(idx) { 6000f }
                                val hzLabel = if (abs(lFreq - rFreq) < 1f) {
                                    "${lFreq.roundToInt()} Hz"
                                } else {
                                    "${lFreq.roundToInt()}/${rFreq.roundToInt()}"
                                }
                                val accent = if (idx < 2) ToneColors.CyanLower else ToneColors.LavenderUpper
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) accent.copy(alpha = 0.20f)
                                            else ToneColors.SurfaceElevated
                                        )
                                        .border(
                                            1.5.dp,
                                            if (selected) accent else ToneColors.Outline,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onSelectEqualizeTone(idx) }
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (selected && isPlaying) "● f${idx + 1} ($hzLabel)"
                                        else "f${idx + 1} ($hzLabel)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) accent else ToneColors.TextPrimary
                                    )
                                    Text(
                                        text = "L ${fmtDb(g.leftDb)} / R ${fmtDb(g.rightDb)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ToneColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onNudgeEqualizeLevel(-state.stepDb) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Softer (-$stepInt dB)", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onNudgeEqualizeLevel(state.stepDb) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.EmeraldActive.copy(alpha = 0.22f),
                            contentColor = ToneColors.EmeraldActive
                        )
                    ) {
                        Text("Louder (+$stepInt dB)", fontWeight = FontWeight.Bold)
                    }
                }

                SoftnessAndPlayBlock(
                    isPlaying = isPlaying,
                    masterVolume = masterVolume,
                    onTogglePlayPause = onTogglePlayPause,
                    onMasterVolumeChange = onMasterVolumeChange
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPreviousStep,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = onSaveAndClose,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text("Save Calibration", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftnessAndPlayBlock(
    isPlaying: Boolean,
    masterVolume: Float,
    onTogglePlayPause: () -> Unit,
    onMasterVolumeChange: (Float) -> Unit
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
                text = "Master Softness ${(masterVolume * 100).roundToInt()}%",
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
            value = masterVolume,
            onValueChange = onMasterVolumeChange,
            valueRange = 0.05f..1.0f,
            colors = SliderDefaults.colors(
                thumbColor = ToneColors.CyanLower,
                activeTrackColor = ToneColors.CyanLower
            )
        )
    }
}

private fun fmtDb(db: Float): String {
    val v = db.roundToInt()
    return if (v > 0) "+$v dB" else "$v dB"
}
