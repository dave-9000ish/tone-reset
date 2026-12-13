package com.tonereset.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.tonereset.app.audio.AuditionEngine
import com.tonereset.app.audio.ToneFrequencyCalculator
import com.tonereset.app.data.ToneResetRepository
import com.tonereset.app.model.EarChannel
import com.tonereset.app.model.PlaybackState
import com.tonereset.app.model.SessionRecord
import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.SymptomEntry
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import com.tonereset.app.model.ToneGainDb
import com.tonereset.app.service.TherapyServiceController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ToneResetViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ToneResetRepository.getInstance(application)
    private val auditionEngine = AuditionEngine()

    val settings: StateFlow<TherapySettings> = repo.settings
    val sessions: StateFlow<List<SessionRecord>> = repo.sessions
    val symptoms: StateFlow<List<SymptomEntry>> = repo.symptoms
    val playbackState: StateFlow<PlaybackState> = TherapyServiceController.playbackState
    val isAuditioning: StateFlow<Boolean> = auditionEngine.isPlaying

    private val _tuneEar = MutableStateFlow(EarChannel.LEFT)
    val tuneEar: StateFlow<EarChannel> = _tuneEar.asStateFlow()

    private val _tuneAuditionLevel = MutableStateFlow(0.65f)
    val tuneAuditionLevel: StateFlow<Float> = _tuneAuditionLevel.asStateFlow()

    private val _auditionEar = MutableStateFlow(EarChannel.BOTH)
    val auditionEar: StateFlow<EarChannel> = _auditionEar.asStateFlow()

    // -1 = reference fT tone; 0..3 = CR tone index
    private val _auditionTarget = MutableStateFlow(-1)
    val auditionTarget: StateFlow<Int> = _auditionTarget.asStateFlow()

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
        refreshLiveAudition()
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
        refreshLiveAudition()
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
        repo.addSymptomEntry(loudness, annoyance, note)
    }

    fun deleteSymptomEntry(id: Long) {
        repo.deleteSymptomEntry(id)
    }

    fun deleteSessionRecord(id: Long) {
        repo.deleteSessionRecord(id)
    }

    override fun onCleared() {
        auditionEngine.stop()
        super.onCleared()
    }
}
