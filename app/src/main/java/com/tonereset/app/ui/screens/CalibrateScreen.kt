package com.tonereset.app.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.tonereset.app.model.ToneGainDb
import com.tonereset.app.ui.theme.ToneColors
import kotlin.math.roundToInt

@Composable
fun CalibrateScreen(
    settings: TherapySettings,
    isAuditioning: Boolean,
    auditionTarget: Int,
    auditionEar: EarChannel,
    onSelectEar: (EarChannel) -> Unit,
    onToggleToneAudition: (Int) -> Unit,
    onSetToneGain: (Int, Float?, Float?) -> Unit,
    onToggleLinkEars: (Boolean) -> Unit,
    onApplyFlat: () -> Unit,
    onApplyAudiogramPreset: () -> Unit,
    onSetNoiseBalance: (Float?, Float?) -> Unit,
    onStartGuidedCalibration: () -> Unit
) {
    val leftCrFreqs = ToneFrequencyCalculator.calculateCrFrequencies(
        settings.leftTinnitusFreqHz,
        settings.spacingModel
    )
    val rightCrFreqs = ToneFrequencyCalculator.calculateCrFrequencies(
        settings.rightTinnitusFreqHz,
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
            text = "Per-Tone Loudness",
            style = MaterialTheme.typography.headlineMedium,
            color = ToneColors.TextPrimary
        )
        Text(
            text = "Match each tone so Left & Right sound equally soft on your headphones. Use the Left HF Boost preset as a starting point if your left ear has a high-frequency dip, then fine-tune by ear.",
            style = MaterialTheme.typography.bodyMedium,
            color = ToneColors.TextSecondary
        )

        // Guided Loudness Calibration Card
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
                    text = "Guided Loudness Calibration",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.CyanLower
                )
                Text(
                    text = "Step-by-step Left/Right centering for each tone (f1–f4), followed by equalizing overall softness across all four.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextSecondary
                )
                Button(
                    onClick = onStartGuidedCalibration,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToneColors.CyanLower,
                        contentColor = ToneColors.Background
                    )
                ) {
                    Text("Start Guided Calibration", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Controls & Presets Card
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
                Text(
                    text = "Audition Ear",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EarChannel.entries.forEachIndexed { index, ear ->
                        SegmentedButton(
                            selected = auditionEar == ear,
                            onClick = { onSelectEar(ear) },
                            shape = SegmentedButtonDefaults.itemShape(index, EarChannel.entries.size)
                        ) {
                            Text(ear.label)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Link Left & Right Sliders",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextPrimary
                    )
                    Switch(
                        checked = settings.linkEarGains,
                        onCheckedChange = onToggleLinkEars
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onApplyFlat,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Flat (0 dB)")
                    }
                    Button(
                        onClick = onApplyAudiogramPreset,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToneColors.CyanLower.copy(alpha = 0.2f),
                            contentColor = ToneColors.CyanLower
                        )
                    ) {
                        Text("Left HF Boost")
                    }
                }
            }
        }

        // 4 Tone Calibration Cards
        leftCrFreqs.forEachIndexed { idx, lFreq ->
            val rFreq = rightCrFreqs[idx]
            val gain = settings.toneGains[idx]
            val isThisAuditioning = isAuditioning && auditionTarget == idx
            val accent = if (idx < 2) ToneColors.CyanLower else ToneColors.LavenderUpper
            val freqTitle = if (settings.isSymmetricPitch) {
                "Tone f${idx + 1} • ${lFreq.roundToInt()} Hz"
            } else {
                "Tone f${idx + 1} • L ${lFreq.roundToInt()} / R ${rFreq.roundToInt()} Hz"
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isThisAuditioning) ToneColors.EmeraldActive else ToneColors.Outline,
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = freqTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = accent
                            )
                            Text(
                                text = "L: ${formatDb(gain.leftDb)}   R: ${formatDb(gain.rightDb)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ToneColors.TextSecondary
                            )
                        }

                        Button(
                            onClick = { onToggleToneAudition(idx) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isThisAuditioning) ToneColors.CoralDanger else accent,
                                contentColor = ToneColors.Background
                            )
                        ) {
                            Icon(
                                imageVector = if (isThisAuditioning) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.padding(horizontal = 3.dp))
                            Text(if (isThisAuditioning) "Stop" else "Test")
                        }
                    }

                    Text(
                        text = "Left Ear (${formatDb(gain.leftDb)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.TextSecondary
                    )
                    Slider(
                        value = gain.leftDb,
                        onValueChange = { onSetToneGain(idx, it.roundToInt().toFloat(), null) },
                        valueRange = ToneGainDb.MIN_GAIN_DB..ToneGainDb.MAX_GAIN_DB,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )

                    if (!settings.linkEarGains) {
                        Text(
                            text = "Right Ear (${formatDb(gain.rightDb)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                        Slider(
                            value = gain.rightDb,
                            onValueChange = { onSetToneGain(idx, null, it.roundToInt().toFloat()) },
                            valueRange = ToneGainDb.MIN_GAIN_DB..ToneGainDb.MAX_GAIN_DB,
                            colors = SliderDefaults.colors(
                                thumbColor = ToneColors.AmberCenter,
                                activeTrackColor = ToneColors.AmberCenter
                            )
                        )
                    }
                }
            }
        }

        // Notched Noise L/R Balance Card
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
                    text = "Notched Noise L/R Balance",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )
                Text(
                    text = "Left: ${formatDb(settings.noiseBalanceLeftDb)} • Right: ${formatDb(settings.noiseBalanceRightDb)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary
                )
                Slider(
                    value = settings.noiseBalanceLeftDb,
                    onValueChange = { onSetNoiseBalance(it.roundToInt().toFloat(), null) },
                    valueRange = ToneGainDb.MIN_GAIN_DB..ToneGainDb.MAX_GAIN_DB
                )
                Slider(
                    value = settings.noiseBalanceRightDb,
                    onValueChange = { onSetNoiseBalance(null, it.roundToInt().toFloat()) },
                    valueRange = ToneGainDb.MIN_GAIN_DB..ToneGainDb.MAX_GAIN_DB
                )
            }
        }
    }
}

private fun formatDb(db: Float): String {
    val v = db.roundToInt()
    return if (v > 0) "+$v dB" else "$v dB"
}
