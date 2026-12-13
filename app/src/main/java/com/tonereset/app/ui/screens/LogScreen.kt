package com.tonereset.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tonereset.app.model.CommunityStats
import com.tonereset.app.model.SessionRecord
import com.tonereset.app.model.SymptomEntry
import com.tonereset.app.model.SyncPrivacyState
import com.tonereset.app.ui.theme.ToneColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LogScreen(
    sessions: List<SessionRecord>,
    symptoms: List<SymptomEntry>,
    syncPrivacy: SyncPrivacyState,
    syncFeedback: String,
    isSyncBusy: Boolean,
    communityStats: CommunityStats?,
    pendingMatchedSlDb: Int?,
    pendingMatchedSlFreqHz: Float?,
    onStartLoudnessMatch: () -> Unit,
    onClearPendingLoudnessMatch: () -> Unit,
    onSaveSymptom: (Int, Int, String) -> Unit,
    onDeleteSymptom: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onEnableSync: () -> Unit,
    onOpenRestore: () -> Unit,
    onCopySyncCode: (String) -> Unit,
    onPushSync: () -> Unit,
    onPullSync: () -> Unit,
    onDeleteVault: () -> Unit,
    onOpenConsent: () -> Unit,
    onShareExistingStudy: () -> Unit,
    onRevokeStudy: () -> Unit,
    onRefreshStats: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit
) {
    var loudness by remember { mutableIntStateOf(5) }
    var annoyance by remember { mutableIntStateOf(5) }
    var note by remember { mutableStateOf("") }

    val totalMinutes = (sessions.sumOf { it.durationSeconds } / 60L).toInt()
    val avgLoudness = if (symptoms.isNotEmpty()) {
        "%.1f".format(symptoms.take(7).map { it.loudness }.average())
    } else "—"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Progress & Log",
            style = MaterialTheme.typography.headlineMedium,
            color = ToneColors.TextPrimary
        )

        // Summary Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryTile("Sessions", "${sessions.size}", Modifier.weight(1f))
            SummaryTile("Total Time", "${totalMinutes}m", Modifier.weight(1f))
            SummaryTile("7d Loudness", avgLoudness, Modifier.weight(1f))
        }

        // Daily Check-in Card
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
                    text = "Daily Check-In",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Perceived Loudness", color = ToneColors.TextSecondary)
                    Text("$loudness / 10", color = ToneColors.AmberCenter, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = loudness.toFloat(),
                    onValueChange = { loudness = it.roundToInt() },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = ToneColors.AmberCenter,
                        activeTrackColor = ToneColors.AmberCenter
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Annoyance / Intrusion", color = ToneColors.TextSecondary)
                    Text("$annoyance / 10", color = ToneColors.CyanLower, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = annoyance.toFloat(),
                    onValueChange = { annoyance = it.roundToInt() },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = ToneColors.CyanLower,
                        activeTrackColor = ToneColors.CyanLower
                    )
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Optional note (sleep, stress, quiet periods)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (pendingMatchedSlDb != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ToneColors.SurfaceElevated, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val freqTxt = pendingMatchedSlFreqHz?.let { " @ ${it.roundToInt()} Hz" } ?: ""
                        Text(
                            text = "Attached: +$pendingMatchedSlDb dB SL$freqTxt",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.AmberCenter,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(onClick = onStartLoudnessMatch) { Text("Redo") }
                            OutlinedButton(onClick = onClearPendingLoudnessMatch) { Text("Clear") }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onStartLoudnessMatch,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Measure Objective Loudness (dB SL)")
                    }
                }

                Button(
                    onClick = {
                        onSaveSymptom(loudness, annoyance, note)
                        note = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ToneColors.CyanLower,
                        contentColor = ToneColors.Background
                    )
                ) {
                    Text("Save Check-In", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Trend Chart Card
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
                    text = "Symptom Trend (Amber = Loudness, Cyan = Annoyance)",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary
                )
                val chronological = symptoms.take(20).reversed()
                if (chronological.isEmpty()) {
                    Text(
                        text = "Save your first check-in above to start tracking changes over weeks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ToneColors.TextSecondary
                    )
                } else {
                    SymptomTrendChart(chronological)
                }
            }
        }

        // Private Sync & Anonymous Trial Data Card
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
                    text = "Private Sync & Anonymous Trial Data",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )
                Text(
                    text = "Data stays on this device by default. Share a TR-... Sync Code with tonereset.9000ish.uk, or opt in to the anonymous UK/EU study.",
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.TextSecondary
                )

                // 1. E2E Encrypted Sync
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ToneColors.SurfaceElevated, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1. E2E Encrypted Sync (${if (syncPrivacy.syncCode != null) "Active" else "Local Only"})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToneColors.CyanLower
                    )
                    val code = syncPrivacy.syncCode
                    if (code == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onEnableSync,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ToneColors.CyanLower.copy(alpha = 0.22f),
                                    contentColor = ToneColors.CyanLower
                                )
                            ) { Text("Enable Sync") }
                            OutlinedButton(
                                onClick = onOpenRestore,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Restore Code") }
                        }
                    } else {
                        val masked = "${code.take(7)}••••${code.takeLast(4)}"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = masked,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ToneColors.TextPrimary
                            )
                            OutlinedButton(onClick = { onCopySyncCode(code) }) { Text("Copy") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onPushSync,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Push") }
                            OutlinedButton(
                                onClick = onPullSync,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Pull") }
                            OutlinedButton(
                                onClick = onDeleteVault,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Delete", color = ToneColors.CoralDanger) }
                        }
                    }
                }

                // 2. Anonymous Trial Study
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ToneColors.SurfaceElevated, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "2. Anonymous Trial Study (${if (syncPrivacy.studyOptIn) "Contributing" else "Off"})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToneColors.AmberCenter
                    )
                    if (!syncPrivacy.studyOptIn) {
                        OutlinedButton(
                            onClick = onOpenConsent,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Opt In to Anonymous Study") }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onShareExistingStudy,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Share Existing") }
                            OutlinedButton(
                                onClick = onRevokeStudy,
                                enabled = !isSyncBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Revoke & Delete", color = ToneColors.CoralDanger) }
                        }
                    }
                }

                // 3. Local Export
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportJson,
                        modifier = Modifier.weight(1f)
                    ) { Text("Export JSON") }
                    OutlinedButton(
                        onClick = onExportCsv,
                        modifier = Modifier.weight(1f)
                    ) { Text("Export CSV") }
                }

                if (syncFeedback.isNotBlank()) {
                    Text(
                        text = syncFeedback,
                        style = MaterialTheme.typography.labelMedium,
                        color = ToneColors.CyanLower
                    )
                }
            }
        }

        // Community Aggregate Outcomes Card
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Community Outcomes",
                        style = MaterialTheme.typography.titleMedium,
                        color = ToneColors.TextPrimary
                    )
                    OutlinedButton(onClick = onRefreshStats) { Text("Refresh") }
                }
                val statsText = when {
                    communityStats == null -> "Tap Refresh to load aggregate study status."
                    !communityStats.ready ->
                        "Privacy threshold: ${communityStats.participantCount} / ${communityStats.minRequired} anonymous participants opted in. Aggregate outcomes unlock at ${communityStats.minRequired}+ participants."
                    else ->
                        "${communityStats.participantCount} participants (${communityStats.totalCheckins} check-ins) • Mean loudness: ${"%.1f".format(communityStats.baselineLoudness)} → ${"%.1f".format(communityStats.latestLoudness)}/10 • Mean annoyance: ${"%.1f".format(communityStats.baselineAnnoyance)} → ${"%.1f".format(communityStats.latestAnnoyance)}/10."
                }
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextSecondary
                )
            }
        }

        // Recent Check-ins
        if (symptoms.isNotEmpty()) {
            Text(
                text = "Recent Check-Ins",
                style = MaterialTheme.typography.titleMedium,
                color = ToneColors.TextPrimary
            )
            symptoms.take(10).forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ToneColors.Surface, RoundedCornerShape(14.dp))
                        .border(1.dp, ToneColors.Outline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val slText = entry.matchedSlDb?.let { " • +$it dB SL" } ?: ""
                        Text(
                            text = "Loudness ${entry.loudness}/10 • Annoyance ${entry.annoyance}/10$slText",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ToneColors.TextPrimary
                        )
                        if (entry.note.isNotBlank()) {
                            Text(
                                text = entry.note,
                                style = MaterialTheme.typography.labelMedium,
                                color = ToneColors.TextSecondary
                            )
                        }
                        Text(
                            text = formatTimestamp(entry.timestampMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                    }
                    IconButton(onClick = { onDeleteSymptom(entry.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete check-in",
                            tint = ToneColors.TextSecondary
                        )
                    }
                }
            }
        }

        // Completed Sessions
        if (sessions.isNotEmpty()) {
            Text(
                text = "Completed Therapy Sessions",
                style = MaterialTheme.typography.titleMedium,
                color = ToneColors.TextPrimary
            )
            sessions.take(10).forEach { session ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ToneColors.Surface, RoundedCornerShape(14.dp))
                        .border(1.dp, ToneColors.Outline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${session.mode.label} • ${session.durationSeconds / 60}m ${session.durationSeconds % 60}s",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ToneColors.TextPrimary
                        )
                        Text(
                            text = "${session.formatFreqLabel()} • ${formatTimestamp(session.timestampMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ToneColors.TextSecondary
                        )
                    }
                    IconButton(onClick = { onDeleteSession(session.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete session",
                            tint = ToneColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTile(title: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(ToneColors.Surface, RoundedCornerShape(14.dp))
            .border(1.dp, ToneColors.Outline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = ToneColors.CyanLower,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = ToneColors.TextSecondary
        )
    }
}

@Composable
private fun SymptomTrendChart(entries: List<SymptomEntry>) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        val pad = 12f
        val w = size.width - pad * 2
        val h = size.height - pad * 2

        fun yForScore(score: Int): Float {
            val norm = (score - 1) / 9f
            return pad + h * (1f - norm)
        }

        if (entries.size == 1) {
            val x = pad + w / 2f
            drawCircle(ToneColors.AmberCenter, radius = 7f, center = Offset(x, yForScore(entries[0].loudness)))
            drawCircle(ToneColors.CyanLower, radius = 7f, center = Offset(x, yForScore(entries[0].annoyance)))
            return@Canvas
        }

        val loudPath = Path()
        val annoyPath = Path()
        entries.forEachIndexed { idx, e ->
            val x = pad + (idx.toFloat() / (entries.size - 1)) * w
            val yl = yForScore(e.loudness)
            val ya = yForScore(e.annoyance)
            if (idx == 0) {
                loudPath.moveTo(x, yl)
                annoyPath.moveTo(x, ya)
            } else {
                loudPath.lineTo(x, yl)
                annoyPath.lineTo(x, ya)
            }
            drawCircle(ToneColors.AmberCenter, radius = 5f, center = Offset(x, yl))
            drawCircle(ToneColors.CyanLower, radius = 5f, center = Offset(x, ya))
        }

        drawPath(loudPath, color = ToneColors.AmberCenter, style = Stroke(width = 3f))
        drawPath(annoyPath, color = ToneColors.CyanLower, style = Stroke(width = 3f))
    }
}

private fun formatTimestamp(ms: Long): String {
    val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    return sdf.format(Date(ms))
}
