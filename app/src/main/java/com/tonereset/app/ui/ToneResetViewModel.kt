package com.tonereset.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tonereset.app.audio.AuditionEngine
import com.tonereset.app.audio.BalanceDirection
import com.tonereset.app.audio.CalibrationController
import com.tonereset.app.audio.CalibrationUiState
import com.tonereset.app.audio.LoudnessMatchController
import com.tonereset.app.audio.LoudnessMatchPhase
import com.tonereset.app.audio.LoudnessMatchUiState
import com.tonereset.app.audio.PairwiseChoice
import com.tonereset.app.audio.PitchMatchController
import com.tonereset.app.audio.PitchMatchPhase
import com.tonereset.app.audio.PitchMatchUiState
import com.tonereset.app.audio.ToneFrequencyCalculator
import com.tonereset.app.data.CryptoSync
import com.tonereset.app.data.SyncApiClient
import com.tonereset.app.data.ToneResetRepository
import com.tonereset.app.model.CommunityStats
import com.tonereset.app.model.EarChannel
import com.tonereset.app.model.PlaybackState
import com.tonereset.app.model.SessionRecord
import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.SymptomEntry
import com.tonereset.app.model.SyncPrivacyState
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import com.tonereset.app.model.ToneGainDb
import com.tonereset.app.service.TherapyServiceController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ToneResetViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ToneResetRepository.getInstance(application)
    private val auditionEngine = AuditionEngine()

    val settings: StateFlow<TherapySettings> = repo.settings
    val sessions: StateFlow<List<SessionRecord>> = repo.sessions
    val symptoms: StateFlow<List<SymptomEntry>> = repo.symptoms
    val syncPrivacy: StateFlow<SyncPrivacyState> = repo.syncPrivacy
    val playbackState: StateFlow<PlaybackState> = TherapyServiceController.playbackState
    val isAuditioning: StateFlow<Boolean> = auditionEngine.isPlaying

    private val _tuneEar = MutableStateFlow(EarChannel.LEFT)
    val tuneEar: StateFlow<EarChannel> = _tuneEar.asStateFlow()

    private val _tuneAuditionLevel = MutableStateFlow(0.30f)
    val tuneAuditionLevel: StateFlow<Float> = _tuneAuditionLevel.asStateFlow()

    private val _syncFeedback = MutableStateFlow("")
    val syncFeedback: StateFlow<String> = _syncFeedback.asStateFlow()

    private val _isSyncBusy = MutableStateFlow(false)
    val isSyncBusy: StateFlow<Boolean> = _isSyncBusy.asStateFlow()

    private val _communityStats = MutableStateFlow<CommunityStats?>(null)
    val communityStats: StateFlow<CommunityStats?> = _communityStats.asStateFlow()

    private val _auditionEar = MutableStateFlow(EarChannel.BOTH)
    val auditionEar: StateFlow<EarChannel> = _auditionEar.asStateFlow()

    // -1 = reference fT tone; 0..3 = CR tone index
    private val _auditionTarget = MutableStateFlow(-1)
    val auditionTarget: StateFlow<Int> = _auditionTarget.asStateFlow()

    private val pitchMatchController = PitchMatchController()
    private val _pitchMatchState = MutableStateFlow(PitchMatchUiState())
    val pitchMatchState: StateFlow<PitchMatchUiState> = _pitchMatchState.asStateFlow()

    private val calibrationController = CalibrationController()
    private val _calibrationState = MutableStateFlow(CalibrationUiState())
    val calibrationState: StateFlow<CalibrationUiState> = _calibrationState.asStateFlow()

    private val loudnessMatchController = LoudnessMatchController()
    private val _loudnessMatchState = MutableStateFlow(LoudnessMatchUiState())
    val loudnessMatchState: StateFlow<LoudnessMatchUiState> = _loudnessMatchState.asStateFlow()

    private val _pendingMatchedSlDb = MutableStateFlow<Int?>(null)
    val pendingMatchedSlDb: StateFlow<Int?> = _pendingMatchedSlDb.asStateFlow()

    private val _pendingMatchedSlFreqHz = MutableStateFlow<Float?>(null)
    val pendingMatchedSlFreqHz: StateFlow<Float?> = _pendingMatchedSlFreqHz.asStateFlow()

    fun toggleTherapyPlayback() {
        val ctx = getApplication<Application>()
        if (playbackState.value.isPlaying) {
            TherapyServiceController.pause(ctx)
        } else {
            stopAudition()
            TherapyServiceController.startOrResume(ctx)
        }
    }

    fun stopTherapyPlayback() {
        TherapyServiceController.stop(getApplication())
    }

    fun setMode(mode: TherapyMode) {
        repo.updateSettings { it.copy(mode = mode) }
    }

    fun setSpacingModel(spacing: SpacingModel) {
        repo.updateSettings { it.copy(spacingModel = spacing) }
    }

    fun setMasterVolume(volume: Float) {
        repo.updateSettings { it.copy(masterVolume = volume) }
        if (_calibrationState.value.isActive && isAuditioning.value) {
            playCalibrationCurrentTone(leadSilenceMs = 0)
        } else {
            refreshLiveAudition()
        }
    }

    fun setCycleRateHz(rate: Float) {
        repo.updateSettings { it.copy(cycleRateHz = rate) }
    }

    fun setOnOffCycles(on: Int, off: Int) {
        repo.updateSettings { it.copy(onCycles = on, offCycles = off) }
    }

    fun setNotchWidthOctaves(octaves: Float) {
        repo.updateSettings { it.copy(notchWidthOctaves = octaves) }
    }

    fun setSessionMinutes(minutes: Int) {
        repo.updateSettings { it.copy(sessionMinutes = minutes) }
    }

    fun selectTuneEar(ear: EarChannel) {
        if (ear == EarChannel.BOTH) return
        _tuneEar.value = ear
        refreshLiveAudition()
    }

    fun setTuneAuditionLevel(level: Float) {
        _tuneAuditionLevel.value = level.coerceIn(0.05f, 1.0f)
        if (_pitchMatchState.value.isActive && isAuditioning.value) {
            playWizardCurrentTone(leadSilenceMs = 0)
        } else {
            refreshLiveAudition()
        }
    }

    fun setLinkEarPitch(link: Boolean) {
        repo.updateSettings { s ->
            if (link) {
                val anchor = s.freqForEar(_tuneEar.value)
                s.copy(
                    linkEarPitch = true,
                    leftTinnitusFreqHz = anchor,
                    rightTinnitusFreqHz = anchor
                )
            } else {
                s.copy(linkEarPitch = false)
            }
        }
        refreshLiveAudition()
    }

    fun setEarTinnitusFreqHz(ear: EarChannel, freqHz: Float) {
        repo.updateSettings { s ->
            if (s.linkEarPitch || ear == EarChannel.BOTH) {
                s.copy(leftTinnitusFreqHz = freqHz, rightTinnitusFreqHz = freqHz)
            } else if (ear == EarChannel.LEFT) {
                s.copy(leftTinnitusFreqHz = freqHz)
            } else {
                s.copy(rightTinnitusFreqHz = freqHz)
            }
        }
        refreshLiveAudition()
    }

    fun nudgeEarTinnitusFreqHz(ear: EarChannel, deltaHz: Float) {
        val current = settings.value.freqForEar(ear)
        setEarTinnitusFreqHz(ear, current + deltaHz)
    }

    fun setAuditionEar(ear: EarChannel) {
        _auditionEar.value = ear
        refreshLiveAudition()
    }

    fun toggleReferenceAudition(freqOverride: Float? = null) {
        if (isAuditioning.value && _auditionTarget.value == -1 && freqOverride == null) {
            stopAudition()
            return
        }
        val s = settings.value
        val earToPlay = if (s.linkEarPitch) EarChannel.BOTH else _tuneEar.value
        val f = freqOverride ?: s.freqForEar(_tuneEar.value)
        TherapyServiceController.pause(getApplication())
        _auditionTarget.value = -1
        auditionEngine.startOrUpdate(
            leftFreqHz = f,
            rightFreqHz = f,
            leftDb = 0f,
            rightDb = 0f,
            masterVolume = _tuneAuditionLevel.value,
            ear = earToPlay,
            ceiling = 0.75f
        )
    }

    fun toggleToneAudition(toneIndex: Int) {
        if (isAuditioning.value && _auditionTarget.value == toneIndex) {
            stopAudition()
            return
        }
        val s = settings.value
        val leftFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.leftTinnitusFreqHz, s.spacingModel)
        val rightFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.rightTinnitusFreqHz, s.spacingModel)
        val gain = s.toneGains[toneIndex]
        TherapyServiceController.pause(getApplication())
        _auditionTarget.value = toneIndex
        auditionEngine.startOrUpdate(
            leftFreqHz = leftFreqs[toneIndex],
            rightFreqHz = rightFreqs[toneIndex],
            leftDb = gain.leftDb,
            rightDb = gain.rightDb,
            masterVolume = s.masterVolume,
            ear = _auditionEar.value,
            ceiling = 0.50f
        )
    }

    fun stopAudition() {
        auditionEngine.stop()
    }

    private fun refreshLiveAudition() {
        if (!isAuditioning.value) return
        val s = settings.value
        val target = _auditionTarget.value
        if (target == -1) {
            val earToPlay = if (s.linkEarPitch) EarChannel.BOTH else _tuneEar.value
            val f = s.freqForEar(_tuneEar.value)
            auditionEngine.updateParams(
                leftFreqHz = f,
                rightFreqHz = f,
                leftDb = 0f,
                rightDb = 0f,
                masterVolume = _tuneAuditionLevel.value,
                ear = earToPlay,
                ceiling = 0.75f
            )
        } else if (target in 0..3) {
            val leftFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.leftTinnitusFreqHz, s.spacingModel)
            val rightFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.rightTinnitusFreqHz, s.spacingModel)
            val gain = s.toneGains[target]
            auditionEngine.updateParams(
                leftFreqHz = leftFreqs[target],
                rightFreqHz = rightFreqs[target],
                leftDb = gain.leftDb,
                rightDb = gain.rightDb,
                masterVolume = s.masterVolume,
                ear = _auditionEar.value,
                ceiling = 0.50f
            )
        }
    }

    fun setToneGain(toneIndex: Int, leftDb: Float? = null, rightDb: Float? = null) {
        repo.updateSettings { s ->
            val current = s.toneGains.toMutableList()
            val prev = current[toneIndex]
            val updated = if (s.linkEarGains) {
                val value = leftDb ?: rightDb ?: prev.leftDb
                ToneGainDb(value, value)
            } else {
                ToneGainDb(leftDb ?: prev.leftDb, rightDb ?: prev.rightDb)
            }
            current[toneIndex] = updated.clamped()
            s.copy(toneGains = current)
        }
        refreshLiveAudition()
    }

    fun setLinkEarGains(link: Boolean) {
        repo.updateSettings { it.copy(linkEarGains = link) }
    }

    fun applyFlatGains() {
        repo.updateSettings { s ->
            s.copy(
                toneGains = List(4) { ToneGainDb(0f, 0f) },
                noiseBalanceLeftDb = 0f,
                noiseBalanceRightDb = 0f
            )
        }
        refreshLiveAudition()
    }

    fun applyAudiogramPreset() {
        repo.updateSettings { s ->
            val leftFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.leftTinnitusFreqHz, s.spacingModel)
            val rightFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.rightTinnitusFreqHz, s.spacingModel)
            val preset = ToneFrequencyCalculator.audiogramPresetGains(leftFreqs, rightFreqs)
            s.copy(
                linkEarGains = false,
                toneGains = preset,
                noiseBalanceLeftDb = 6f,
                noiseBalanceRightDb = -3f
            )
        }
        refreshLiveAudition()
    }

    fun setNoiseBalance(leftDb: Float? = null, rightDb: Float? = null) {
        repo.updateSettings { s ->
            s.copy(
                noiseBalanceLeftDb = leftDb ?: s.noiseBalanceLeftDb,
                noiseBalanceRightDb = rightDb ?: s.noiseBalanceRightDb
            )
        }
    }

    fun addSymptomEntry(loudness: Int, annoyance: Int, note: String) {
        val sl = _pendingMatchedSlDb.value
        val slFreq = _pendingMatchedSlFreqHz.value
        repo.addSymptomEntry(
            loudness = loudness,
            annoyance = annoyance,
            note = note,
            matchedSlDb = sl,
            matchedSlFreqHz = slFreq
        )
        _pendingMatchedSlDb.value = null
        _pendingMatchedSlFreqHz.value = null

        val savedEntry = repo.symptoms.value.firstOrNull()
        if (syncPrivacy.value.syncCode != null) {
            pushEncryptedVault(quiet = true)
        }
        if (syncPrivacy.value.studyOptIn && savedEntry != null) {
            viewModelScope.launch { submitAnonymousEntry(savedEntry) }
        }
    }

    fun deleteSymptomEntry(id: Long) {
        repo.deleteSymptomEntry(id)
    }

    fun deleteSessionRecord(id: Long) {
        repo.deleteSessionRecord(id)
    }

    fun startGuidedPitchMatch(ear: EarChannel) {
        TherapyServiceController.pause(getApplication())
        val next = pitchMatchController.start(targetEar = ear)
        _pitchMatchState.value = next
        _auditionTarget.value = -1
        playWizardCurrentTone(leadSilenceMs = 200)
    }

    fun selectPitchMatchListeningSlot(slot: Int) {
        val next = pitchMatchController.selectListeningSlot(slot)
        _pitchMatchState.value = next
        playWizardCurrentTone(leadSilenceMs = 60)
    }

    fun respondPitchMatch(choice: PairwiseChoice) {
        val next = pitchMatchController.respond(choice)
        _pitchMatchState.value = next
        playWizardCurrentTone(leadSilenceMs = 200)
    }

    fun setPitchMatchPlaybackEar(ear: EarChannel) {
        val next = pitchMatchController.setPlaybackEar(ear)
        _pitchMatchState.value = next
        if (isAuditioning.value) {
            playWizardCurrentTone(leadSilenceMs = 60)
        }
    }

    fun setPitchMatchMaxCeiling(ceilingHz: Float) {
        val next = pitchMatchController.setMaxCeilingHz(ceilingHz)
        _pitchMatchState.value = next
        playWizardCurrentTone(leadSilenceMs = 200)
    }

    fun undoPitchMatch() {
        val next = pitchMatchController.undo()
        _pitchMatchState.value = next
        playWizardCurrentTone(leadSilenceMs = 200)
    }

    fun selectPitchMatchOctave(index: Int) {
        val next = pitchMatchController.selectOctave(index)
        _pitchMatchState.value = next
        playWizardCurrentTone(leadSilenceMs = 60)
    }

    fun confirmPitchMatchOctave() {
        val next = pitchMatchController.confirmOctave()
        _pitchMatchState.value = next
        stopAudition()
    }

    fun startNextPitchMatchPass() {
        val next = pitchMatchController.startNextPass()
        _pitchMatchState.value = next
        playWizardCurrentTone(leadSilenceMs = 200)
    }

    fun togglePitchMatchRevealHz() {
        _pitchMatchState.value = pitchMatchController.toggleRevealHz()
    }

    fun togglePitchMatchPlayPause() {
        if (isAuditioning.value) {
            stopAudition()
        } else {
            playWizardCurrentTone(leadSilenceMs = 60)
        }
    }

    fun applyPitchMatchResult(applyToBothLinked: Boolean) {
        val state = _pitchMatchState.value
        val matchedHz = state.recommendedHz
        if (applyToBothLinked) {
            repo.updateSettings { s ->
                s.copy(
                    linkEarPitch = true,
                    leftTinnitusFreqHz = matchedHz,
                    rightTinnitusFreqHz = matchedHz
                )
            }
        } else {
            repo.updateSettings { s ->
                if (state.targetEar == EarChannel.RIGHT) {
                    s.copy(linkEarPitch = false, rightTinnitusFreqHz = matchedHz)
                } else {
                    s.copy(linkEarPitch = false, leftTinnitusFreqHz = matchedHz)
                }
            }
        }
        dismissPitchMatch()
    }

    fun dismissPitchMatch() {
        stopAudition()
        _pitchMatchState.value = pitchMatchController.dismiss()
    }

    private fun playWizardCurrentTone(leadSilenceMs: Int = 0) {
        val state = _pitchMatchState.value
        if (!state.isActive) return
        val freq = when (state.phase) {
            PitchMatchPhase.PAIRWISE_AB ->
                if (state.listeningSlot == 2) state.tone2Hz else state.tone1Hz
            PitchMatchPhase.OCTAVE_CHECK ->
                state.octaveOptions.getOrNull(state.selectedOctaveIndex)?.freqHz ?: state.tone1Hz
            PitchMatchPhase.RESULT -> {
                stopAudition()
                return
            }
        }
        auditionEngine.startOrUpdate(
            leftFreqHz = freq,
            rightFreqHz = freq,
            leftDb = 0f,
            rightDb = 0f,
            masterVolume = _tuneAuditionLevel.value,
            ear = state.playbackEar,
            ceiling = 0.75f,
            pulsed = true,
            leadSilenceMs = leadSilenceMs
        )
    }

    fun startGuidedCalibration() {
        TherapyServiceController.pause(getApplication())
        val s = settings.value
        val leftFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.leftTinnitusFreqHz, s.spacingModel)
        val rightFreqs = ToneFrequencyCalculator.calculateCrFrequencies(s.rightTinnitusFreqHz, s.spacingModel)
        _calibrationState.value = calibrationController.start(leftFreqs, rightFreqs, s.toneGains)
        _auditionTarget.value = -1
        playCalibrationCurrentTone(leadSilenceMs = 180)
    }

    fun selectCalibrationEar(ear: EarChannel) {
        _calibrationState.value = calibrationController.selectListeningEar(ear)
        playCalibrationCurrentTone(leadSilenceMs = 60)
    }

    fun setCalibrationStepDb(step: Float) {
        _calibrationState.value = calibrationController.setStepDb(step)
    }

    fun nudgeCalibrationBalance(direction: BalanceDirection) {
        _calibrationState.value = calibrationController.nudgeBalance(direction)
        playCalibrationCurrentTone(leadSilenceMs = 0)
    }

    fun resetCurrentCalibrationTone() {
        _calibrationState.value = calibrationController.resetCurrentTone()
        playCalibrationCurrentTone(leadSilenceMs = 0)
    }

    fun nextCalibrationStep() {
        _calibrationState.value = calibrationController.nextStep()
        playCalibrationCurrentTone(leadSilenceMs = 180)
    }

    fun previousCalibrationStep() {
        _calibrationState.value = calibrationController.previousStep()
        playCalibrationCurrentTone(leadSilenceMs = 180)
    }

    fun selectEqualizeTone(index: Int) {
        _calibrationState.value = calibrationController.selectEqualizeTone(index)
        playCalibrationCurrentTone(leadSilenceMs = 60)
    }

    fun nudgeEqualizeToneLevel(deltaDb: Float) {
        _calibrationState.value = calibrationController.nudgeToneLevel(deltaDb)
        playCalibrationCurrentTone(leadSilenceMs = 0)
    }

    fun toggleCalibrationPlayPause() {
        if (isAuditioning.value) {
            stopAudition()
        } else {
            playCalibrationCurrentTone(leadSilenceMs = 60)
        }
    }

    fun applyCalibrationResult() {
        val gains = _calibrationState.value.gains
        repo.updateSettings { s ->
            s.copy(
                linkEarGains = false,
                toneGains = gains
            )
        }
        dismissCalibration()
    }

    fun dismissCalibration() {
        stopAudition()
        _calibrationState.value = calibrationController.dismiss()
    }

    private fun playCalibrationCurrentTone(leadSilenceMs: Int = 0) {
        val state = _calibrationState.value
        if (!state.isActive) return
        val idx = state.toneIndex.coerceIn(0, 3)
        val lFreq = state.leftFreqs.getOrElse(idx) { 6000f }
        val rFreq = state.rightFreqs.getOrElse(idx) { 6000f }
        val gain = state.gains[idx]
        auditionEngine.startOrUpdate(
            leftFreqHz = lFreq,
            rightFreqHz = rFreq,
            leftDb = gain.leftDb,
            rightDb = gain.rightDb,
            masterVolume = settings.value.masterVolume,
            ear = state.listeningEar,
            ceiling = 0.50f,
            pulsed = true,
            leadSilenceMs = leadSilenceMs
        )
    }

    fun startLoudnessMatch() {
        TherapyServiceController.pause(getApplication())
        val ear = _tuneEar.value
        val freq = settings.value.freqForEar(ear)
        _loudnessMatchState.value = loudnessMatchController.start(ear, freq)
        _auditionTarget.value = -1
        playLoudnessCurrentTone(leadSilenceMs = 180)
    }

    fun selectLoudnessMatchEar(ear: EarChannel) {
        val freq = settings.value.freqForEar(ear)
        _loudnessMatchState.value = loudnessMatchController.selectEar(ear, freq)
        playLoudnessCurrentTone(leadSilenceMs = 180)
    }

    fun nudgeLoudnessMatchDb(deltaDb: Float) {
        _loudnessMatchState.value = loudnessMatchController.nudgeDb(deltaDb)
        playLoudnessCurrentTone(leadSilenceMs = 0)
    }

    fun lockLoudnessMatchThreshold() {
        _loudnessMatchState.value = loudnessMatchController.lockThreshold()
        playLoudnessCurrentTone(leadSilenceMs = 180)
    }

    fun confirmLoudnessMatch() {
        _loudnessMatchState.value = loudnessMatchController.confirmMatch()
        stopAudition()
    }

    fun backLoudnessMatchToThreshold() {
        _loudnessMatchState.value = loudnessMatchController.backToThreshold()
        playLoudnessCurrentTone(leadSilenceMs = 180)
    }

    fun toggleLoudnessMatchRevealDb() {
        _loudnessMatchState.value = loudnessMatchController.toggleRevealDb()
    }

    fun toggleLoudnessMatchPlayPause() {
        if (isAuditioning.value) {
            stopAudition()
        } else {
            playLoudnessCurrentTone(leadSilenceMs = 60)
        }
    }

    fun attachLoudnessMatchResult() {
        val state = _loudnessMatchState.value
        _pendingMatchedSlDb.value = state.matchedSlDb
        _pendingMatchedSlFreqHz.value = state.freqHz
        dismissLoudnessMatch()
    }

    fun clearPendingLoudnessMatch() {
        _pendingMatchedSlDb.value = null
        _pendingMatchedSlFreqHz.value = null
    }

    fun dismissLoudnessMatch() {
        stopAudition()
        _loudnessMatchState.value = loudnessMatchController.dismiss()
    }

    fun enableEncryptedSync() {
        val code = CryptoSync.generateSyncCode()
        repo.updateSyncPrivacy { it.copy(syncCode = code) }
        pushEncryptedVault(quiet = false)
    }

    fun pushEncryptedVault(quiet: Boolean = false) {
        val code = syncPrivacy.value.syncCode ?: return
        viewModelScope.launch {
            if (!quiet) _isSyncBusy.value = true
            runCatching {
                val keys = CryptoSync.deriveVaultKeys(code)
                val blob = CryptoSync.encryptVaultPayload(keys.aesKeyBytes, repo.exportCanonicalVaultJson())
                SyncApiClient.putVault(keys.vaultId, keys.authToken, blob).getOrThrow()
            }.onSuccess { updatedDay ->
                repo.updateSyncPrivacy { it.copy(lastSyncDay = updatedDay) }
                if (!quiet) _syncFeedback.value = "Encrypted vault synced ($updatedDay)."
            }.onFailure { err ->
                if (!quiet) _syncFeedback.value = "Sync error: ${err.message}"
            }
            if (!quiet) _isSyncBusy.value = false
        }
    }

    fun pullEncryptedVault(codeOverride: String? = null, onResult: ((Result<Unit>) -> Unit)? = null) {
        val code = codeOverride?.trim() ?: syncPrivacy.value.syncCode ?: return
        viewModelScope.launch {
            _isSyncBusy.value = true
            val res = runCatching {
                val keys = CryptoSync.deriveVaultKeys(code)
                val remote = SyncApiClient.getVault(keys.vaultId, keys.authToken).getOrThrow()
                val plaintext = CryptoSync.decryptVaultPayload(keys.aesKeyBytes, remote.ivB64, remote.ciphertextB64)
                repo.importCanonicalVaultJson(plaintext)
                repo.updateSyncPrivacy { it.copy(syncCode = code, lastSyncDay = remote.updatedDay) }
            }
            res.onSuccess {
                _syncFeedback.value = "Restored encrypted vault from cloud."
            }.onFailure { err ->
                if (codeOverride == null) _syncFeedback.value = "Restore error: ${err.message}"
            }
            _isSyncBusy.value = false
            onResult?.invoke(res)
        }
    }

    fun deleteCloudVault() {
        val code = syncPrivacy.value.syncCode ?: return
        viewModelScope.launch {
            _isSyncBusy.value = true
            runCatching {
                val keys = CryptoSync.deriveVaultKeys(code)
                SyncApiClient.deleteVault(keys.vaultId, keys.authToken).getOrThrow()
            }.onSuccess {
                repo.updateSyncPrivacy { it.copy(syncCode = null, lastSyncDay = null) }
                _syncFeedback.value = "Cloud encrypted vault deleted. Local data kept."
            }.onFailure { err ->
                _syncFeedback.value = "Delete error: ${err.message}"
            }
            _isSyncBusy.value = false
        }
    }

    fun optInAnonymousStudy() {
        val earliest = symptoms.value.minOfOrNull { it.timestampMs } ?: System.currentTimeMillis()
        repo.updateSyncPrivacy { s ->
            s.copy(
                studyOptIn = true,
                studyId = s.studyId ?: CryptoSync.generateRandomHex(32),
                studyDeleteToken = s.studyDeleteToken ?: CryptoSync.generateRandomHex(32),
                studyBaselineMs = s.studyBaselineMs ?: earliest
            )
        }
        _syncFeedback.value = "Opted in to anonymous trial study."
    }

    fun shareExistingCheckinsAnonymously() {
        val list = symptoms.value
        if (!syncPrivacy.value.studyOptIn || list.isEmpty()) return
        viewModelScope.launch {
            _isSyncBusy.value = true
            var okCount = 0
            list.forEach { entry ->
                if (submitAnonymousEntry(entry).isSuccess) okCount++
            }
            _syncFeedback.value = "Shared $okCount anonymized check-ins."
            _isSyncBusy.value = false
            refreshCommunityStats()
        }
    }

    fun revokeAndDeleteStudyData() {
        val st = syncPrivacy.value
        viewModelScope.launch {
            _isSyncBusy.value = true
            if (st.studyId != null && st.studyDeleteToken != null) {
                SyncApiClient.deleteStudyParticipant(st.studyId, st.studyDeleteToken)
            }
            repo.updateSyncPrivacy {
                it.copy(
                    studyOptIn = false,
                    studyId = null,
                    studyDeleteToken = null,
                    studyBaselineMs = null
                )
            }
            _syncFeedback.value = "Anonymous study data deleted from server."
            _isSyncBusy.value = false
            refreshCommunityStats()
        }
    }

    fun refreshCommunityStats() {
        viewModelScope.launch {
            SyncApiClient.fetchCommunityStats()
                .onSuccess { _communityStats.value = it }
                .onFailure { _communityStats.value = null }
        }
    }

    fun exportJsonText(): String = repo.exportCanonicalVaultJson()
    fun exportCsvText(): String = repo.exportCsv()

    private suspend fun submitAnonymousEntry(entry: SymptomEntry): Result<Unit> {
        val st = syncPrivacy.value
        val studyId = st.studyId ?: return Result.failure(IllegalStateException("No studyId"))
        val deleteToken = st.studyDeleteToken ?: return Result.failure(IllegalStateException("No token"))
        val baseline = st.studyBaselineMs ?: entry.timestampMs
        val cumMin = (sessions.value.sumOf { it.durationSeconds } / 60L).toInt()
        val payload = CryptoSync.buildAnonymousStudyJson(
            studyId = studyId,
            clientEntryId = entry.id.toString(),
            baselineTimestampMs = baseline,
            entryTimestampMs = entry.timestampMs,
            settings = settings.value,
            loudness = entry.loudness,
            annoyance = entry.annoyance,
            matchedSlDb = entry.matchedSlDb,
            cumulativeMinutes = cumMin
        )
        return SyncApiClient.postStudyCheckin(deleteToken, payload)
    }

    private fun playLoudnessCurrentTone(leadSilenceMs: Int = 0) {
        val state = _loudnessMatchState.value
        if (!state.isActive || state.phase == LoudnessMatchPhase.RESULT) {
            stopAudition()
            return
        }
        auditionEngine.startOrUpdateDbfs(
            freqHz = state.freqHz,
            dbfs = state.currentDbfs,
            ear = state.ear,
            pulsed = true,
            leadSilenceMs = leadSilenceMs
        )
    }

    override fun onCleared() {
        auditionEngine.stop()
        super.onCleared()
    }
}
