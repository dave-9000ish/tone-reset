package com.tonereset.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tonereset.app.ui.ToneResetViewModel
import com.tonereset.app.ui.screens.CalibrateScreen
import com.tonereset.app.ui.screens.CalibrationWizardDialog
import com.tonereset.app.ui.screens.LogScreen
import com.tonereset.app.ui.screens.LoudnessMatchWizardDialog
import com.tonereset.app.ui.screens.PitchMatchWizardDialog
import com.tonereset.app.ui.screens.RestoreVaultDialog
import com.tonereset.app.ui.screens.StudyConsentDialog
import com.tonereset.app.ui.screens.TherapyScreen
import com.tonereset.app.ui.screens.TuneScreen
import com.tonereset.app.ui.theme.ToneColors
import com.tonereset.app.ui.theme.ToneResetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ToneResetTheme {
                ToneResetApp()
            }
        }
    }
}

private enum class NavTab(val label: String, val icon: ImageVector) {
    THERAPY("Therapy", Icons.Rounded.GraphicEq),
    TUNE("Tune", Icons.Rounded.Tune),
    CALIBRATE("Calibrate", Icons.Rounded.Equalizer),
    LOG("Log", Icons.Rounded.Assessment)
}

@Composable
private fun ToneResetApp(vm: ToneResetViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val playback by vm.playbackState.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val symptoms by vm.symptoms.collectAsStateWithLifecycle()
    val isAuditioning by vm.isAuditioning.collectAsStateWithLifecycle()
    val auditionTarget by vm.auditionTarget.collectAsStateWithLifecycle()
    val auditionEar by vm.auditionEar.collectAsStateWithLifecycle()
    val tuneEar by vm.tuneEar.collectAsStateWithLifecycle()
    val tuneAuditionLevel by vm.tuneAuditionLevel.collectAsStateWithLifecycle()
    val pitchMatchState by vm.pitchMatchState.collectAsStateWithLifecycle()
    val calibrationState by vm.calibrationState.collectAsStateWithLifecycle()
    val loudnessMatchState by vm.loudnessMatchState.collectAsStateWithLifecycle()
    val pendingMatchedSlDb by vm.pendingMatchedSlDb.collectAsStateWithLifecycle()
    val pendingMatchedSlFreqHz by vm.pendingMatchedSlFreqHz.collectAsStateWithLifecycle()
    val syncPrivacy by vm.syncPrivacy.collectAsStateWithLifecycle()
    val syncFeedback by vm.syncFeedback.collectAsStateWithLifecycle()
    val isSyncBusy by vm.isSyncBusy.collectAsStateWithLifecycle()
    val communityStats by vm.communityStats.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreError by remember { mutableStateOf("") }
    val context = LocalContext.current

    fun shareTextExport(subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        vm.toggleTherapyPlayback()
    }

    fun startOrPauseWithNotifCheck() {
        if (!playback.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        vm.toggleTherapyPlayback()
    }

    Scaffold(
        containerColor = ToneColors.Background,
        bottomBar = {
            NavigationBar(containerColor = ToneColors.Surface) {
                NavTab.entries.forEachIndexed { idx, tab ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = {
                            vm.stopAudition()
                            selectedTab = idx
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ToneColors.CyanLower,
                            selectedTextColor = ToneColors.CyanLower,
                            indicatorColor = ToneColors.CyanLower.copy(alpha = 0.16f),
                            unselectedIconColor = ToneColors.TextSecondary,
                            unselectedTextColor = ToneColors.TextSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (NavTab.entries[selectedTab]) {
                NavTab.THERAPY -> TherapyScreen(
                    settings = settings,
                    playback = playback,
                    onTogglePlay = { startOrPauseWithNotifCheck() },
                    onStop = { vm.stopTherapyPlayback() },
                    onSelectMode = { vm.setMode(it) },
                    onSelectSpacing = { vm.setSpacingModel(it) },
                    onVolumeChange = { vm.setMasterVolume(it) },
                    onCycleRateChange = { vm.setCycleRateHz(it) },
                    onOnOffCyclesChange = { on, off -> vm.setOnOffCycles(on, off) },
                    onNotchWidthChange = { vm.setNotchWidthOctaves(it) },
                    onSessionMinutesChange = { vm.setSessionMinutes(it) }
                )

                NavTab.TUNE -> TuneScreen(
                    settings = settings,
                    tuneEar = tuneEar,
                    tuneAuditionLevel = tuneAuditionLevel,
                    isAuditioning = isAuditioning,
                    auditionTarget = auditionTarget,
                    onSelectTuneEar = { vm.selectTuneEar(it) },
                    onSetLinkEarPitch = { vm.setLinkEarPitch(it) },
                    onTuneAuditionLevelChange = { vm.setTuneAuditionLevel(it) },
                    onFreqChange = { ear, hz -> vm.setEarTinnitusFreqHz(ear, hz) },
                    onNudgeFreq = { ear, delta -> vm.nudgeEarTinnitusFreqHz(ear, delta) },
                    onToggleRefTone = { vm.toggleReferenceAudition(it) },
                    onStopAudition = { vm.stopAudition() },
                    onStartGuidedMatch = { vm.startGuidedPitchMatch(it) }
                )

                NavTab.CALIBRATE -> CalibrateScreen(
                    settings = settings,
                    isAuditioning = isAuditioning,
                    auditionTarget = auditionTarget,
                    auditionEar = auditionEar,
                    onSelectEar = { vm.setAuditionEar(it) },
                    onToggleToneAudition = { vm.toggleToneAudition(it) },
                    onSetToneGain = { idx, l, r -> vm.setToneGain(idx, l, r) },
                    onToggleLinkEars = { vm.setLinkEarGains(it) },
                    onApplyFlat = { vm.applyFlatGains() },
                    onApplyAudiogramPreset = { vm.applyAudiogramPreset() },
                    onSetNoiseBalance = { l, r -> vm.setNoiseBalance(l, r) },
                    onStartGuidedCalibration = { vm.startGuidedCalibration() }
                )

                NavTab.LOG -> LogScreen(
                    sessions = sessions,
                    symptoms = symptoms,
                    syncPrivacy = syncPrivacy,
                    syncFeedback = syncFeedback,
                    isSyncBusy = isSyncBusy,
                    communityStats = communityStats,
                    pendingMatchedSlDb = pendingMatchedSlDb,
                    pendingMatchedSlFreqHz = pendingMatchedSlFreqHz,
                    onStartLoudnessMatch = { vm.startLoudnessMatch() },
                    onClearPendingLoudnessMatch = { vm.clearPendingLoudnessMatch() },
                    onSaveSymptom = { l, a, n -> vm.addSymptomEntry(l, a, n) },
                    onDeleteSymptom = { vm.deleteSymptomEntry(it) },
                    onDeleteSession = { vm.deleteSessionRecord(it) },
                    onEnableSync = { vm.enableEncryptedSync() },
                    onOpenRestore = {
                        restoreError = ""
                        showRestoreDialog = true
                    },
                    onCopySyncCode = { code ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("ToneReset Sync Code", code))
                    },
                    onPushSync = { vm.pushEncryptedVault(quiet = false) },
                    onPullSync = { vm.pullEncryptedVault() },
                    onDeleteVault = { vm.deleteCloudVault() },
                    onOpenConsent = { showConsentDialog = true },
                    onShareExistingStudy = { vm.shareExistingCheckinsAnonymously() },
                    onRevokeStudy = { vm.revokeAndDeleteStudyData() },
                    onRefreshStats = { vm.refreshCommunityStats() },
                    onExportJson = { shareTextExport("ToneReset Export (JSON)", vm.exportJsonText()) },
                    onExportCsv = { shareTextExport("ToneReset Export (CSV)", vm.exportCsvText()) }
                )
            }
        }
    }

    if (pitchMatchState.isActive) {
        PitchMatchWizardDialog(
            state = pitchMatchState,
            isPlaying = isAuditioning,
            auditionLevel = tuneAuditionLevel,
            onAuditionLevelChange = { vm.setTuneAuditionLevel(it) },
            onTogglePlayPause = { vm.togglePitchMatchPlayPause() },
            onSelectListeningSlot = { vm.selectPitchMatchListeningSlot(it) },
            onSelectPlaybackEar = { vm.setPitchMatchPlaybackEar(it) },
            onSelectMaxCeiling = { vm.setPitchMatchMaxCeiling(it) },
            onRespond = { vm.respondPitchMatch(it) },
            onUndo = { vm.undoPitchMatch() },
            onSelectOctave = { vm.selectPitchMatchOctave(it) },
            onConfirmOctave = { vm.confirmPitchMatchOctave() },
            onNextPass = { vm.startNextPitchMatchPass() },
            onToggleRevealHz = { vm.togglePitchMatchRevealHz() },
            onApplyResult = { vm.applyPitchMatchResult(it) },
            onDismiss = { vm.dismissPitchMatch() }
        )
    }

    if (calibrationState.isActive) {
        CalibrationWizardDialog(
            state = calibrationState,
            isPlaying = isAuditioning,
            masterVolume = settings.masterVolume,
            onMasterVolumeChange = { vm.setMasterVolume(it) },
            onTogglePlayPause = { vm.toggleCalibrationPlayPause() },
            onSelectEar = { vm.selectCalibrationEar(it) },
            onSelectStepDb = { vm.setCalibrationStepDb(it) },
            onNudgeBalance = { vm.nudgeCalibrationBalance(it) },
            onResetTone = { vm.resetCurrentCalibrationTone() },
            onNextStep = { vm.nextCalibrationStep() },
            onPreviousStep = { vm.previousCalibrationStep() },
            onSelectEqualizeTone = { vm.selectEqualizeTone(it) },
            onNudgeEqualizeLevel = { vm.nudgeEqualizeToneLevel(it) },
            onSaveAndClose = { vm.applyCalibrationResult() },
            onDismiss = { vm.dismissCalibration() }
        )
    }

    if (loudnessMatchState.isActive) {
        LoudnessMatchWizardDialog(
            state = loudnessMatchState,
            isPlaying = isAuditioning,
            onSelectEar = { vm.selectLoudnessMatchEar(it) },
            onNudgeDb = { vm.nudgeLoudnessMatchDb(it) },
            onTogglePlayPause = { vm.toggleLoudnessMatchPlayPause() },
            onLockThreshold = { vm.lockLoudnessMatchThreshold() },
            onConfirmMatch = { vm.confirmLoudnessMatch() },
            onBackToThreshold = { vm.backLoudnessMatchToThreshold() },
            onToggleRevealDb = { vm.toggleLoudnessMatchRevealDb() },
            onAttachResult = { vm.attachLoudnessMatchResult() },
            onRedoTest = { vm.startLoudnessMatch() },
            onDismiss = { vm.dismissLoudnessMatch() }
        )
    }

    if (showConsentDialog) {
        StudyConsentDialog(
            onConfirmOptIn = {
                vm.optInAnonymousStudy()
                showConsentDialog = false
            },
            onDismiss = { showConsentDialog = false }
        )
    }

    if (showRestoreDialog) {
        RestoreVaultDialog(
            isBusy = isSyncBusy,
            errorText = restoreError,
            onRestore = { code ->
                vm.pullEncryptedVault(code) { res ->
                    res.onSuccess { showRestoreDialog = false }
                        .onFailure { restoreError = it.message ?: "Restore failed" }
                }
            },
            onDismiss = { showRestoreDialog = false }
        )
    }
}
