package com.tonereset.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tonereset.app.audio.LoudnessMatchPhase
import com.tonereset.app.audio.LoudnessMatchUiState
import com.tonereset.app.model.EarChannel
import com.tonereset.app.ui.theme.ToneColors
import kotlin.math.roundToInt

@Composable
fun LoudnessMatchWizardDialog(
    state: LoudnessMatchUiState,
    isPlaying: Boolean,
    onSelectEar: (EarChannel) -> Unit,
    onNudgeDb: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onLockThreshold: () -> Unit,
    onConfirmMatch: () -> Unit,
    onBackToThreshold: () -> Unit,
    onToggleRevealDb: () -> Unit,
    onAttachResult: () -> Unit,
    onRedoTest: () -> Unit,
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
                        text = "Objective Loudness Match",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.TextPrimary
                    )
                    Text(
                        text = "${state.ear.label} Ear • ${state.freqHz.roundToInt()} Hz (dB SL)",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.AmberCenter
                    )
                }

                if (state.phase != LoudnessMatchPhase.RESULT) {
                    FilterChip(
                        selected = state.revealDb,
                        onClick = onToggleRevealDb,
                        label = { Text(if (state.revealDb) "dB Shown" else "Blinded") }
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close loudness match",
                        tint = ToneColors.TextSecondary
                    )
                }
            }

            if (state.phase != LoudnessMatchPhase.RESULT) {
                val earChoices = listOf(EarChannel.LEFT, EarChannel.RIGHT)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    earChoices.forEachIndexed { idx, ear ->
                        SegmentedButton(
                            selected = state.ear == ear,
                            onClick = { onSelectEar(ear) },
                            shape = SegmentedButtonDefaults.itemShape(idx, earChoices.size)
                        ) {
                            Text("${ear.label} Ear")
                        }
                    }
                }
                Text(
                    text = "Don't change your phone's physical volume buttons during this 30-second test.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary
                )
            }

            when (state.phase) {
                LoudnessMatchPhase.FIND_THRESHOLD -> {
                    Text(
                        text = "Step 1 of 2: Find Hearing Threshold (0 dB SL)",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.CyanLower
                    )
                    Text(
                        text = "Start quiet and step up gently until you JUST BARELY hear the pulsed tone at ${state.freqHz.roundToInt()} Hz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextSecondary
                    )

                    LoudnessStepControls(
                        currentDbfs = state.currentDbfs,
                        revealDb = state.revealDb,
                        isPlaying = isPlaying,
                        onNudgeDb = onNudgeDb,
                        onTogglePlayPause = onTogglePlayPause
                    )

                    Button(
                        onClick = onLockThreshold,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text("I Just Barely Hear It →", fontWeight = FontWeight.Bold)
                    }
                }

                LoudnessMatchPhase.MATCH_RINGING -> {
                    Text(
                        text = "Step 2 of 2: Match Ringing Loudness",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.EmeraldActive
                    )
                    Text(
                        text = "Step up gently from threshold until the pulsed tone feels as loud as your ringing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextSecondary
                    )

                    LoudnessStepControls(
                        currentDbfs = state.currentDbfs,
                        revealDb = state.revealDb,
                        isPlaying = isPlaying,
                        onNudgeDb = onNudgeDb,
                        onTogglePlayPause = onTogglePlayPause
                    )

                    Button(
                        onClick = onConfirmMatch,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.EmeraldActive,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text("Matches My Ringing", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onBackToThreshold,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Back to Threshold")
                    }
                }

                LoudnessMatchPhase.RESULT -> {
                    val sl = state.matchedSlDb ?: 0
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
                                text = "+$sl dB SL",
                                style = MaterialTheme.typography.headlineMedium,
                                color = ToneColors.AmberCenter,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Above ${state.ear.label} threshold at ${state.freqHz.roundToInt()} Hz",
                                style = MaterialTheme.typography.labelMedium,
                                color = ToneColors.TextSecondary
                            )
                        }
                    }

                    Text(
                        text = "Most clinical tinnitus loudness matches fall between 5–20 dB SL above hearing threshold.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextSecondary
                    )

                    Button(
                        onClick = onAttachResult,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Text("Attach to Daily Check-In", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onRedoTest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Redo Test")
                    }
                }
            }
        }
    }
}

@Composable
private fun LoudnessStepControls(
    currentDbfs: Float,
    revealDb: Boolean,
    isPlaying: Boolean,
    onNudgeDb: (Float) -> Unit,
    onTogglePlayPause: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ToneColors.SurfaceElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (revealDb) "${currentDbfs.roundToInt()} dBFS" else "Level blinded",
                style = MaterialTheme.typography.labelMedium,
                color = ToneColors.CyanLower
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onNudgeDb(-1f) },
                modifier = Modifier.weight(1f)
            ) {
                Text("-1 dB")
            }
            Button(
                onClick = { onNudgeDb(1f) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToneColors.CyanLower.copy(alpha = 0.22f),
                    contentColor = ToneColors.CyanLower
                )
            ) {
                Text("+1 dB", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { onNudgeDb(2f) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToneColors.AmberCenter.copy(alpha = 0.22f),
                    contentColor = ToneColors.AmberCenter
                )
            ) {
                Text("+2 dB", fontWeight = FontWeight.Bold)
            }
        }
    }
}
