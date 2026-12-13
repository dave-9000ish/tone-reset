package com.tonereset.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tonereset.app.audio.ToneFrequencyCalculator
import com.tonereset.app.model.PlaybackState
import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import com.tonereset.app.ui.theme.ToneColors
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TherapyScreen(
    settings: TherapySettings,
    playback: PlaybackState,
    onTogglePlay: () -> Unit,
    onStop: () -> Unit,
    onSelectMode: (TherapyMode) -> Unit,
    onSelectSpacing: (SpacingModel) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onCycleRateChange: (Float) -> Unit,
    onOnOffCyclesChange: (Int, Int) -> Unit,
    onNotchWidthChange: (Float) -> Unit,
    onSessionMinutesChange: (Int) -> Unit
) {
    val leftCrFreqs = ToneFrequencyCalculator.calculateCrFrequencies(
        settings.leftTinnitusFreqHz,
        settings.spacingModel
    )
    val rightCrFreqs = ToneFrequencyCalculator.calculateCrFrequencies(
        settings.rightTinnitusFreqHz,
        settings.spacingModel
    )
    var showInfoSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "ToneReset",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ToneColors.TextPrimary
                )
                Text(
                    text = "Target pitch: ${settings.formatPitchSummary()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.AmberCenter
                )
            }
            IconButton(onClick = { showInfoSheet = true }) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "About & Clinical Evidence",
                    tint = ToneColors.TextSecondary
                )
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TherapyMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = settings.mode == mode,
                    onClick = { onSelectMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, TherapyMode.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = ToneColors.CyanLower.copy(alpha = 0.20f),
                        activeContentColor = ToneColors.CyanLower,
                        inactiveContainerColor = ToneColors.Surface,
                        inactiveContentColor = ToneColors.TextSecondary
                    )
                ) {
                    Text(mode.label, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Acoustic Visualizer Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (settings.mode == TherapyMode.ACOUSTIC_CR) {
                            "4-Tone Acoustic CR Pattern"
                        } else {
                            "Notched Pink Noise Spectrum"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.TextPrimary
                    )

                    val badgeText = when {
                        !playback.isPlaying -> "READY"
                        settings.mode == TherapyMode.NOTCHED_NOISE -> "NOTCH ACTIVE"
                        playback.isOnPhase -> "ON ${playback.phaseCycleNumber}/${playback.totalPhaseCycles}"
                        else -> "SILENT ${playback.phaseCycleNumber}/${playback.totalPhaseCycles}"
                    }
                    val badgeColor = when {
                        !playback.isPlaying -> ToneColors.TextSecondary
                        settings.mode == TherapyMode.NOTCHED_NOISE -> ToneColors.EmeraldActive
                        playback.isOnPhase -> ToneColors.EmeraldActive
                        else -> ToneColors.AmberCenter
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (settings.mode == TherapyMode.ACOUSTIC_CR) {
                    CrVisualizer(
                        leftCrFreqs = leftCrFreqs,
                        rightCrFreqs = rightCrFreqs,
                        isSymmetric = settings.isSymmetricPitch,
                        centerFreq = settings.leftTinnitusFreqHz,
                        activeToneIndex = if (playback.isPlaying && playback.isOnPhase) playback.activeToneIndex else -1
                    )
                } else {
                    NotchedNoiseVisualizer(
                        pitchSummary = settings.formatPitchSummary(),
                        notchOctaves = settings.notchWidthOctaves,
                        isPlaying = playback.isPlaying
                    )
                }
            }
        }

        // Playback Controls Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ToneColors.Surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ToneColors.Outline, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = formatClock(playback.elapsedSeconds),
                            style = MaterialTheme.typography.headlineMedium,
                            color = ToneColors.TextPrimary
                        )
                        val remainText = playback.remainingSeconds?.let {
                            "Remaining ${formatClock(it)}"
                        } ?: if (settings.sessionMinutes > 0) {
                            "Target ${settings.sessionMinutes} min"
                        } else {
                            "Continuous session"
                        }
                        Text(
                            text = remainText,
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (playback.elapsedSeconds > 0L || playback.isPlaying) {
                            IconButton(
                                onClick = onStop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(ToneColors.SurfaceElevated)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop session",
                                    tint = ToneColors.CoralDanger
                                )
                            }
                        }

                        val btnBg by animateColorAsState(
                            targetValue = if (playback.isPlaying) ToneColors.AmberCenter else ToneColors.CyanLower,
                            animationSpec = tween(220),
                            label = "playBtn"
                        )
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(btnBg)
                                .clickable { onTogglePlay() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playback.isPlaying) "Pause" else "Start",
                                tint = ToneColors.Background,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15 to "15m", 30 to "30m", 60 to "60m", 120 to "2h", 0 to "∞").forEach { (mins, label) ->
                        FilterChip(
                            selected = settings.sessionMinutes == mins,
                            onClick = { onSessionMinutesChange(mins) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ToneColors.CyanLower.copy(alpha = 0.2f),
                                selectedLabelColor = ToneColors.CyanLower
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Master Softness",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.TextPrimary
                    )
                    Text(
                        text = "${(settings.masterVolume * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.CyanLower
                    )
                }
                Slider(
                    value = settings.masterVolume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = ToneColors.CyanLower,
                        activeTrackColor = ToneColors.CyanLower
                    )
                )
                Text(
                    text = "Keep volume soft — just comfortably audible above your hearing threshold.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Protocol Settings Card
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
                    text = "Protocol Parameters",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )

                if (settings.mode == TherapyMode.ACOUSTIC_CR) {
                    Text(
                        text = "Tone Spacing Model",
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.TextSecondary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpacingModel.entries.forEach { model ->
                            val selected = settings.spacingModel == model
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) ToneColors.CyanLower.copy(alpha = 0.14f)
                                        else ToneColors.SurfaceElevated
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) ToneColors.CyanLower else ToneColors.Outline,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectSpacing(model) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = model.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) ToneColors.CyanLower else ToneColors.TextPrimary
                                    )
                                    Text(
                                        text = model.subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ToneColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Cycle Rate (Tass default: 1.5 Hz)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToneColors.TextPrimary
                        )
                        Text(
                            text = "${"%.2f".format(settings.cycleRateHz)} Hz",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToneColors.AmberCenter,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = settings.cycleRateHz,
                        onValueChange = onCycleRateChange,
                        valueRange = 1.0f..2.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = ToneColors.AmberCenter,
                            activeTrackColor = ToneColors.AmberCenter
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ON / OFF Cadence",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ToneColors.TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(3 to 2, 4 to 2, 2 to 1).forEach { (onC, offC) ->
                                FilterChip(
                                    selected = settings.onCycles == onC && settings.offCycles == offC,
                                    onClick = { onOnOffCyclesChange(onC, offC) },
                                    label = { Text("$onC ON / $offC OFF") }
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Notch Bandwidth around ${settings.formatPitchSummary()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0.5f to "½ Octave (Focused)", 1.0f to "1 Octave (Wide)").forEach { (oct, label) ->
                            FilterChip(
                                selected = settings.notchWidthOctaves == oct,
                                onClick = { onNotchWidthChange(oct) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInfoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            containerColor = ToneColors.Surface,
            contentColor = ToneColors.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "How It Works & Clinical Evidence",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ToneColors.TextPrimary
                )

                InfoSectionCard(
                    title = "What ToneReset Does",
                    accent = ToneColors.CyanLower,
                    body = "• Acoustic Coordinated Reset (CR): Plays 4 pure tones bracketing your tinnitus pitch (fT) in randomized 3-ON / 2-OFF cycles (~1.5 Hz) to try to disrupt synchronized firing in the auditory cortex.\n• Notched Pink Noise: Filters out a narrow band around fT so neighboring frequencies stimulate lateral inhibition."
                )

                InfoSectionCard(
                    title = "What the Clinical Studies Show",
                    accent = ToneColors.AmberCenter,
                    body = "• Early pilot (Tass et al., 2012 — RESET, n = 63, single-blind): Reported promising drops in perceived loudness and tinnitus severity, plus EEG changes.\n• Independent follow-up (RESET2, Hoare/Hall et al., double-blind): Found no statistically significant difference vs. a placebo sound control at 12 weeks (p = 0.85).\n• Consensus (NICE / systematic reviews): Safe and well-tolerated, but overall evidence is low / inconclusive. Any benefit may be marginal, variable, or placebo-related — treat this as a low-risk personal experiment, not a proven cure."
                )

                InfoSectionCard(
                    title = "Listening Safety & Medical Note",
                    accent = ToneColors.LavenderUpper,
                    body = "Keep volume softly audible (just above threshold). Intended for chronic tonal tinnitus only. Sudden-onset, unilateral/asymmetric, or pulsatile tinnitus should be evaluated by an audiologist or ENT."
                )

                Button(
                    onClick = { showInfoSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToneColors.CyanLower,
                        contentColor = ToneColors.Background
                    )
                ) {
                    Text("Close", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun InfoSectionCard(
    title: String,
    accent: androidx.compose.ui.graphics.Color,
    body: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ToneColors.SurfaceElevated, RoundedCornerShape(14.dp))
            .border(1.dp, ToneColors.Outline, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = accent
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = ToneColors.TextPrimary
        )
    }
}

@Composable
private fun CrVisualizer(
    leftCrFreqs: List<Float>,
    rightCrFreqs: List<Float>,
    isSymmetric: Boolean,
    centerFreq: Float,
    activeToneIndex: Int
) {
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val minF = (leftCrFreqs.first() * 0.85f).coerceAtLeast(150f)
            val maxF = (leftCrFreqs.last() * 1.12f).coerceAtMost(18000f)
            val logMin = ln(minF.toDouble())
            val logMax = ln(maxF.toDouble())

            fun freqToX(f: Float): Float {
                val norm = ((ln(f.toDouble()) - logMin) / (logMax - logMin)).toFloat().coerceIn(0.05f, 0.95f)
                return norm * size.width
            }

            drawLine(
                color = ToneColors.Outline,
                start = Offset(0f, size.height - 8f),
                end = Offset(size.width, size.height - 8f),
                strokeWidth = 2f
            )

            val fTx = freqToX(centerFreq)
            drawLine(
                color = ToneColors.AmberCenter.copy(alpha = 0.85f),
                start = Offset(fTx, 6f),
                end = Offset(fTx, size.height - 8f),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            leftCrFreqs.forEachIndexed { idx, freq ->
                val x = freqToX(freq)
                val isActive = idx == activeToneIndex
                val baseColor = if (idx < 2) ToneColors.CyanLower else ToneColors.LavenderUpper
                val barColor = if (isActive) ToneColors.EmeraldActive else baseColor.copy(alpha = 0.45f)
                val barHeight = if (isActive) size.height * 0.78f else size.height * 0.42f
                val barWidth = if (isActive) 22f else 14f

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x - barWidth / 2f, size.height - 8f - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            leftCrFreqs.forEachIndexed { idx, lf ->
                val rf = rightCrFreqs[idx]
                val isActive = idx == activeToneIndex
                val color = when {
                    isActive -> ToneColors.EmeraldActive
                    idx < 2 -> ToneColors.CyanLower
                    else -> ToneColors.LavenderUpper
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "f${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                    if (isSymmetric) {
                        Text(
                            text = "${lf.roundToInt()} Hz",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) ToneColors.TextPrimary else ToneColors.TextSecondary
                        )
                    } else {
                        Text(
                            text = "L ${lf.roundToInt()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) ToneColors.TextPrimary else ToneColors.TextSecondary
                        )
                        Text(
                            text = "R ${rf.roundToInt()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) ToneColors.TextPrimary else ToneColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotchedNoiseVisualizer(
    pitchSummary: String,
    notchOctaves: Float,
    isPlaying: Boolean
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        val centerX = size.width * 0.55f
        val notchSigma = if (notchOctaves >= 0.75f) size.width * 0.09f else size.width * 0.05f
        val baseTop = size.height * 0.25f
        val bottom = size.height - 12f

        val path = Path()
        val steps = 80
        for (i in 0..steps) {
            val x = (i.toFloat() / steps) * size.width
            val slope = (i.toFloat() / steps) * 14f
            val dist = (x - centerX) / notchSigma
            val notchDip = exp(-0.5f * dist * dist) * (bottom - baseTop - 16f)
            val y = baseTop + slope + notchDip
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = if (isPlaying) ToneColors.CyanLower else ToneColors.CyanLower.copy(alpha = 0.6f),
            style = Stroke(width = 4f)
        )

        drawLine(
            color = ToneColors.AmberCenter,
            start = Offset(centerX, 8f),
            end = Offset(centerX, bottom),
            strokeWidth = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Notch centered at $pitchSummary • ${if (notchOctaves >= 0.75f) "1.0" else "0.5"} octave band-stop",
        style = MaterialTheme.typography.labelMedium,
        color = ToneColors.TextSecondary
    )
}

private fun formatClock(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
}
