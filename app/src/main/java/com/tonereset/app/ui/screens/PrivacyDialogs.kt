package com.tonereset.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tonereset.app.ui.theme.ToneColors

@Composable
fun StudyConsentDialog(
    onConfirmOptIn: () -> Unit,
    onDismiss: () -> Unit
) {
    var agreed by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Anonymous Trial Study (UK/EU)",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ToneColors.TextSecondary)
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
                Text("What IS shared", style = MaterialTheme.typography.titleMedium, color = ToneColors.EmeraldActive)
                Text("• A random unlinked Study ID (stored only on this device)", style = MaterialTheme.typography.bodyMedium)
                Text("• Day offset since baseline (e.g. Day 0, Day 14)", style = MaterialTheme.typography.bodyMedium)
                Text("• Mode (Acoustic CR / Notched Noise) & spacing model", style = MaterialTheme.typography.bodyMedium)
                Text("• Pitch rounded to 100 Hz, 1–10 scores, optional dB SL, cumulative minutes", style = MaterialTheme.typography.bodyMedium)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ToneColors.SurfaceElevated)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("What is NEVER shared", style = MaterialTheme.typography.titleMedium, color = ToneColors.AmberCenter)
                Text("• Free-text notes, email, name, or account info", style = MaterialTheme.typography.bodyMedium)
                Text("• IP address, cookies, or exact wall-clock timestamps", style = MaterialTheme.typography.bodyMedium)
                Text("• Your personal E2E Sync Code or encryption keys", style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                Text(
                    text = "I understand this is strictly anonymous and I can revoke & delete my study data anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToneColors.TextPrimary
                )
            }

            Button(
                onClick = onConfirmOptIn,
                enabled = agreed,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToneColors.CyanLower,
                    contentColor = ToneColors.Background
                )
            ) {
                Text("Confirm & Opt In", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun RestoreVaultDialog(
    isBusy: Boolean,
    errorText: String,
    onRestore: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }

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
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Restore Encrypted Vault",
                    style = MaterialTheme.typography.titleMedium,
                    color = ToneColors.TextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ToneColors.TextSecondary)
                }
            }

            Text(
                text = "Paste your TR-... Sync Code (from Android or tonereset.9000ish.uk) to decrypt and restore your data.",
                style = MaterialTheme.typography.bodyMedium,
                color = ToneColors.TextSecondary
            )

            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Sync Code") },
                placeholder = { Text("TR-XXXX-XXXX-...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            if (errorText.isNotBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.labelMedium,
                    color = ToneColors.CoralDanger
                )
            }

            Button(
                onClick = { onRestore(code) },
                enabled = !isBusy && code.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ToneColors.CyanLower,
                    contentColor = ToneColors.Background
                )
            ) {
                Text(if (isBusy) "Decrypting…" else "Decrypt & Restore", fontWeight = FontWeight.Bold)
            }
        }
    }
}
