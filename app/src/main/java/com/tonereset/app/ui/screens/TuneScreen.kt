package com.tonereset.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tonereset.app.audio.ToneFrequencyCalculator
import com.tonereset.app.model.EarChannel
import com.tonereset.app.model.TherapySettings
import com.tonereset.app.ui.theme.ToneColors
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TuneScreen(
    settings: TherapySettings,
    tuneEar: EarChannel,
    tuneAuditionLevel: Float,
    isAuditioning: Boolean,
    auditionTarget: Int,
    onSelectTuneEar: (EarChannel) -> Unit,
    onSetLinkEarPitch: (Boolean) -> Unit,
    onTuneAuditionLevelChange: (Float) -> Unit,
    onFreqChange: (EarChannel, Float) -> Unit,
    onNudgeFreq: (EarChannel, Float) -> Unit,
    onToggleRefTone: (Float?) -> Unit,
    onStopAudition: () -> Unit,
    onStartGuidedMatch: (EarChannel) -> Unit
) {
    val activeFreq = settings.freqForEar(tuneEar)
    val logMin = ln(TherapySettings.MIN_FREQ_HZ.toDouble())
    val logMax = ln(TherapySettings.MAX_FREQ_HZ.toDouble())
    val sliderPos = ((ln(activeFreq.toDouble()) - logMin) / (logMax - logMin))
        .toFloat()
        .coerceIn(0f, 1f)

    val crFreqs = ToneFrequencyCalculator.calculateCrFrequencies(
        activeFreq,
        settings.spacingModel
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Per-Ear Pitch Matching",
            style = MaterialTheme.typography.headlineMedium,
            color = ToneColors.TextPrimary
        )
        Text(
            text = "Match Left and Right ears independently so a stronger ear doesn't mask the other. Each ear's CR tones and notch follow its own matched pitch.",
            style = MaterialTheme.typography.bodyMedium,
            color = ToneColors.TextSecondary
        )

        // Guided Audiologist Pitch Match Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.CyanLower.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Guided Audiologist Pitch Match",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.CyanLower
                )
                Text(
                    text = "Compares two tones back-to-back (Tone 1 vs Tone 2) with optional contralateral Right-ear playback and an octave check.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextSecondary
                )
                Button(
                    onClick = { onStartGuidedMatch(tuneEar) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToneColors.CyanLower,
                        contentColor = ToneColors.Background
                    )
                ) {
                    Text("Start Guided Test (${tuneEar.label} Ear)", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Ear Selector + Link Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val earChoices = listOf(EarChannel.LEFT, EarChannel.RIGHT)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    earChoices.forEachIndexed { index, ear ->
                        val f = settings.freqForEar(ear).roundToInt()
                        SegmentedButton(
                            selected = tuneEar == ear,
                            onClick = { onSelectTuneEar(ear) },
                            shape = SegmentedButtonDefaults.itemShape(index, earChoices.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = ToneColors.CyanLower.copy(alpha = 0.20f),
                                activeContentColor = ToneColors.CyanLower,
                                inactiveContainerColor = ToneColors.SurfaceElevated,
                                inactiveContentColor = ToneColors.TextSecondary
                            )
                        ) {
                            Text("${ear.label} • $f Hz", fontWeight = FontWeight.Medium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link Left & Right Pitch",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToneColors.TextPrimary
                        )
                        Text(
                            text = if (settings.linkEarPitch) "Both ears play together" else "Isolates ${tuneEar.label} ear during tuning",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = settings.linkEarPitch,
                        onCheckedChange = onSetLinkEarPitch
                    )
                }
            }
        }

        // Main Pitch + Audition Loudness Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${activeFreq.roundToInt()} Hz",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ToneColors.AmberCenter,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (settings.linkEarPitch) "Both Ears (fT)" else "${tuneEar.label} Ear Pitch (fT)",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                    }

                    val playingRef = isAuditioning && auditionTarget == -1
                    Button(
                        onClick = {
                            if (playingRef) onStopAudition() else onToggleRefTone(null)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (playingRef) ToneColors.CoralDanger else ToneColors.CyanLower,
                            contentColor = ToneColors.Background
                        )
                    ) {
                        Icon(
                            imageVector = if (playingRef) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text(if (playingRef) "Stop Tone" else "Play ${tuneEar.label}")
                    }
                }

                Slider(
                    value = sliderPos,
                    onValueChange = { pos ->
                        val hz = exp(logMin + pos * (logMax - logMin)).toFloat()
                        onFreqChange(tuneEar, hz.roundToInt().toFloat())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = ToneColors.AmberCenter,
                        activeTrackColor = ToneColors.AmberCenter
                    )
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(-100f to "-100", -10f to "-10", 10f to "+10", 100f to "+100").forEach { (delta, lbl) ->
                        OutlinedButton(onClick = { onNudgeFreq(tuneEar, delta) }) {
                            Text("$lbl Hz")
                        }
                    }
                    FilterChip(
                        selected = activeFreq.roundToInt() == 6000,
                        onClick = { onFreqChange(tuneEar, 6000f) },
                        label = { Text("Reset 6000 Hz") }
                    )
                }

                // Dedicated Audition Loudness Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Audition Loudness",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToneColors.TextPrimary
                    )
                    Text(
                        text = "${(tuneAuditionLevel * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToneColors.CyanLower
                    )
                }
                Slider(
                    value = tuneAuditionLevel,
                    onValueChange = onTuneAuditionLevelChange,
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = ToneColors.CyanLower,
                        activeTrackColor = ToneColors.CyanLower
                    )
                )
                Text(
                    text = "If a high pitch is faint or inaudible in one ear, slowly raise Audition Loudness until you just hear it.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary
                )
            }
        }

        // Octave Confusion Check Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Octave Confusion Check (${tuneEar.label})",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )
                Text(
                    text = "Compare ½×, 1×, and 2× your target pitch to confirm you are not matching an octave above or below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0.5f to "½× (${(activeFreq * 0.5f).roundToInt()})",
                        1.0f to "1× (${activeFreq.roundToInt()})",
                        2.0f to "2× (${(activeFreq * 2f).roundToInt()})"
                    ).forEach { (mult, label) ->
                        val targetHz = (activeFreq * mult).coerceIn(200f, 16000f)
                        OutlinedButton(
                            onClick = { onToggleRefTone(targetHz) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
                if (isAuditioning) {
                    OutlinedButton(
                        onClick = onStopAudition,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Silence Reference Tone")
                    }
                }
            }
        }

        // Computed CR Frequencies Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${tuneEar.label} Ear CR Tones (${settings.spacingModel.label})",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )
                if (!settings.isSymmetricPitch) {
                    Text(
                        text = "Therapy runs both ears simultaneously at their own pitches (${settings.formatPitchSummary()}).",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.AmberCenter
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    crFreqs.forEachIndexed { idx, f ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .background(ToneColors.SurfaceElevated, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "f${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (idx < 2) ToneColors.CyanLower else ToneColors.LavenderUpper
                            )
                            Text(
                                text = "${f.roundToInt()} Hz",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ToneColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
