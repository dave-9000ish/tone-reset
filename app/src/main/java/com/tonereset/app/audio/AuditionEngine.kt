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
import kotlin.math.sin

/**
 * Click-free continuous sine-wave audition player for the Tune and Calibrate screens.
 * Supports independent Left & Right frequencies with smooth parameter slewing so
 * frequency/gain/ear changes never pop or click.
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
    private var running: Boolean = false

    private var workerThread: Thread? = null

    fun startOrUpdate(
        leftFreqHz: Float,
        rightFreqHz: Float = leftFreqHz,
        leftDb: Float,
        rightDb: Float,
        masterVolume: Float,
        ear: EarChannel,
        ceiling: Float = 0.75f
    ) {
        targetLeftFreqHz = leftFreqHz.coerceIn(200f, 16000f)
        targetRightFreqHz = rightFreqHz.coerceIn(200f, 16000f)
        val rawLeft = ToneFrequencyCalculator.dbToLinearSafe(leftDb, masterVolume, ceiling)
        val rawRight = ToneFrequencyCalculator.dbToLinearSafe(rightDb, masterVolume, ceiling)
        targetLeftAmp = if (ear == EarChannel.LEFT || ear == EarChannel.BOTH) rawLeft else 0f
        targetRightAmp = if (ear == EarChannel.RIGHT || ear == EarChannel.BOTH) rawRight else 0f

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
        ceiling: Float = 0.75f
    ) {
        if (!running) return
        startOrUpdate(leftFreqHz, rightFreqHz, leftDb, rightDb, masterVolume, ear, ceiling)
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
            val slew = 0.002 // ~20 ms smooth transition at 48 kHz

            try {
                track.play()
                while (running) {
                    val tFreqL = targetLeftFreqHz.toDouble()
                    val tFreqR = targetRightFreqHz.toDouble()
                    val tLeft = targetLeftAmp.toDouble()
                    val tRight = targetRightAmp.toDouble()

                    for (i in 0 until chunkFrames) {
                        currentFreqL += (tFreqL - currentFreqL) * slew
                        currentFreqR += (tFreqR - currentFreqR) * slew
                        currentLeft += (tLeft - currentLeft) * slew
                        currentRight += (tRight - currentRight) * slew

                        val sL = sin(phaseL).toFloat()
                        phaseL += 2.0 * PI * currentFreqL / sampleRate
                        if (phaseL >= 2.0 * PI) phaseL -= 2.0 * PI

                        val sR = sin(phaseR).toFloat()
                        phaseR += 2.0 * PI * currentFreqR / sampleRate
                        if (phaseR >= 2.0 * PI) phaseR -= 2.0 * PI

                        val idx = i * 2
                        buffer[idx] = (sL * currentLeft.toFloat()).coerceIn(-0.95f, 0.95f)
                        buffer[idx + 1] = (sR * currentRight.toFloat()).coerceIn(-0.95f, 0.95f)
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
}
