package com.tonereset.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.tonereset.app.model.EarChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Click-free sine-wave audition player for Tune, Calibrate, and Guided Pitch Match.
 * Supports continuous mode (smooth frequency/gain slewing) and pulsed audiometer mode
 * (500 ms ON / 300 ms OFF with optional silent lead-in and instant zero-crossing freq snap).
 */
class AuditionEngine {

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    @Volatile
    private var targetLeftFreqHz: Float = 6000f

    @Volatile
    private var targetRightFreqHz: Float = 6000f

    @Volatile
    private var targetLeftAmp: Float = 0f

    @Volatile
    private var targetRightAmp: Float = 0f

    @Volatile
    private var pulsedMode: Boolean = false

    @Volatile
    private var pendingLeadSilenceSamples: Int = 0

    @Volatile
    private var resetEnvelopeCounter: Boolean = false

    @Volatile
    private var running: Boolean = false

    private var workerThread: Thread? = null

    fun startOrUpdate(
        leftFreqHz: Float,
        rightFreqHz: Float = leftFreqHz,
        leftDb: Float,
        rightDb: Float,
        masterVolume: Float,
        ear: EarChannel,
        ceiling: Float = 0.75f,
        pulsed: Boolean = false,
        leadSilenceMs: Int = 0
    ) {
        val nextLeftFreq = leftFreqHz.coerceIn(200f, 16000f)
        val nextRightFreq = rightFreqHz.coerceIn(200f, 16000f)
        val shouldReset = pulsed && (!pulsedMode || nextLeftFreq != targetLeftFreqHz || nextRightFreq != targetRightFreqHz || leadSilenceMs > 0)
        targetLeftFreqHz = nextLeftFreq
        targetRightFreqHz = nextRightFreq
        pulsedMode = pulsed
        if (shouldReset) {
            pendingLeadSilenceSamples = (48 * leadSilenceMs.coerceIn(0, 1000))
            resetEnvelopeCounter = true
        }
        val rawLeft = ToneFrequencyCalculator.dbToLinearSafe(leftDb, masterVolume, ceiling)
        val rawRight = ToneFrequencyCalculator.dbToLinearSafe(rightDb, masterVolume, ceiling)
        targetLeftAmp = if (ear == EarChannel.LEFT || ear == EarChannel.BOTH) rawLeft else 0f
        targetRightAmp = if (ear == EarChannel.RIGHT || ear == EarChannel.BOTH) rawRight else 0f

        if (!running) {
            startThread()
        }
    }

    /**
     * Exact calibrated dBFS playback (-54..-2 dBFS) independent of masterVolume,
     * used for the Henry & Meikle ascending dB SL loudness match.
     */
    fun startOrUpdateDbfs(
        freqHz: Float,
        dbfs: Float,
        ear: EarChannel,
        pulsed: Boolean = true,
        leadSilenceMs: Int = 0
    ) {
        val nextFreq = freqHz.coerceIn(200f, 16000f)
        val shouldReset = pulsed && (!pulsedMode || nextFreq != targetLeftFreqHz || nextFreq != targetRightFreqHz || leadSilenceMs > 0)
        targetLeftFreqHz = nextFreq
        targetRightFreqHz = nextFreq
        pulsedMode = pulsed
        if (shouldReset) {
            pendingLeadSilenceSamples = (48 * leadSilenceMs.coerceIn(0, 1000))
            resetEnvelopeCounter = true
        }
        val clampedDbfs = dbfs.coerceIn(-54f, -2f)
        val amp = 10.0.pow(clampedDbfs / 20.0).toFloat().coerceIn(0f, 0.85f)
        targetLeftAmp = if (ear == EarChannel.LEFT || ear == EarChannel.BOTH) amp else 0f
        targetRightAmp = if (ear == EarChannel.RIGHT || ear == EarChannel.BOTH) amp else 0f

        if (!running) {
            startThread()
        }
    }

    fun updateParams(
        leftFreqHz: Float,
        rightFreqHz: Float = leftFreqHz,
        leftDb: Float,
        rightDb: Float,
        masterVolume: Float,
        ear: EarChannel,
        ceiling: Float = 0.75f,
        pulsed: Boolean = pulsedMode
    ) {
        if (!running) return
        startOrUpdate(leftFreqHz, rightFreqHz, leftDb, rightDb, masterVolume, ear, ceiling, pulsed)
    }

    fun stop() {
        running = false
        workerThread?.join(300)
        workerThread = null
        _isPlaying.value = false
    }

    private fun startThread() {
        running = true
        _isPlaying.value = true
        workerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val sampleRate = 48000
            val chunkFrames = 512
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(chunkFrames * 2 * 4)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            val buffer = FloatArray(chunkFrames * 2)
            var currentFreqL = targetLeftFreqHz.toDouble()
            var currentFreqR = targetRightFreqHz.toDouble()
            var currentLeft = 0.0
            var currentRight = 0.0
            var phaseL = 0.0
            var phaseR = 0.0
            val slew = 0.002

            val onSamples = 24000 // 500 ms ON
            val offSamples = 14400 // 300 ms OFF
            val pulsePeriod = onSamples + offSamples
            val fadeSamples = 960 // 20 ms Hann rise/fall

            var envSample = 0
            var leadSilenceLeft = 0

            try {
                track.play()
                while (running) {
                    val tFreqL = targetLeftFreqHz.toDouble()
                    val tFreqR = targetRightFreqHz.toDouble()
                    val tLeft = targetLeftAmp.toDouble()
                    val tRight = targetRightAmp.toDouble()
                    val isPulsed = pulsedMode

                    if (resetEnvelopeCounter) {
                        envSample = 0
                        phaseL = 0.0
                        phaseR = 0.0
                        leadSilenceLeft = pendingLeadSilenceSamples
                        if (isPulsed) {
                            // Snap frequency immediately at zero-amplitude burst start
                            currentFreqL = tFreqL
                            currentFreqR = tFreqR
                        }
                        resetEnvelopeCounter = false
                    }

                    for (i in 0 until chunkFrames) {
                        if (!isPulsed) {
                            currentFreqL += (tFreqL - currentFreqL) * slew
                            currentFreqR += (tFreqR - currentFreqR) * slew
                        }
                        currentLeft += (tLeft - currentLeft) * slew
                        currentRight += (tRight - currentRight) * slew

                        if (isPulsed && leadSilenceLeft > 0) {
                            leadSilenceLeft--
                            val idx = i * 2
                            buffer[idx] = 0.0f
                            buffer[idx + 1] = 0.0f
                            continue
                        }

                        val sL = sin(phaseL).toFloat()
                        phaseL += 2.0 * PI * currentFreqL / sampleRate
                        if (phaseL >= 2.0 * PI) phaseL -= 2.0 * PI

                        val sR = sin(phaseR).toFloat()
                        phaseR += 2.0 * PI * currentFreqR / sampleRate
                        if (phaseR >= 2.0 * PI) phaseR -= 2.0 * PI

                        val pulseEnv = if (!isPulsed) {
                            1.0f
                        } else {
                            val pos = envSample
                            envSample = (envSample + 1) % pulsePeriod
                            if (pos < onSamples) hannEnvelope(pos, onSamples, fadeSamples) else 0.0f
                        }

                        val idx = i * 2
                        buffer[idx] = (sL * currentLeft.toFloat() * pulseEnv).coerceIn(-0.95f, 0.95f)
                        buffer[idx + 1] = (sR * currentRight.toFloat() * pulseEnv).coerceIn(-0.95f, 0.95f)
                    }
                    track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
            }
        }, "ToneReset-Audition").apply { start() }
    }

    private fun hannEnvelope(pos: Int, durationSamples: Int, fadeSamples: Int): Float {
        return when {
            pos < fadeSamples -> {
                val t = pos.toDouble() / fadeSamples
                (0.5 * (1.0 - cos(PI * t))).toFloat()
            }
            pos >= durationSamples - fadeSamples -> {
                val rem = (durationSamples - 1 - pos).coerceAtLeast(0)
                val t = rem.toDouble() / fadeSamples
                (0.5 * (1.0 - cos(PI * t))).toFloat()
            }
            else -> 1.0f
        }
    }
}
