package com.tonereset.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.tonereset.app.MainActivity
import com.tonereset.app.audio.CrToneSynthesizer
import com.tonereset.app.audio.NotchedNoiseSynthesizer
import com.tonereset.app.data.ToneResetRepository
import com.tonereset.app.model.PlaybackState
import com.tonereset.app.model.SessionRecord
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object TherapyServiceController {
    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    internal fun updateState(state: PlaybackState) {
        _playbackState.value = state
    }

    fun startOrResume(context: Context) {
        val intent = Intent(context, TherapyPlaybackService::class.java).apply {
            action = TherapyPlaybackService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun pause(context: Context) {
        if (!_playbackState.value.isPlaying) return
        val intent = Intent(context, TherapyPlaybackService::class.java).apply {
            action = TherapyPlaybackService.ACTION_PAUSE
        }
        context.startService(intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, TherapyPlaybackService::class.java).apply {
            action = TherapyPlaybackService.ACTION_STOP
        }
        context.startService(intent)
    }
}

class TherapyPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: ToneResetRepository
    private lateinit var audioManager: AudioManager

    private val crSynth = CrToneSynthesizer()
    private val noiseSynth = NotchedNoiseSynthesizer()

    @Volatile
    private var isPlaying = false

    @Volatile
    private var activeSettings = TherapySettings()

    private var audioThread: Thread? = null
    private var settingsJob: Job? = null
    private var sessionStartElapsedSec = 0L
    private var focusRequest: AudioFocusRequest? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && isPlaying) {
                pausePlayback()
            }
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (isPlaying) pausePlayback()
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = ToneResetRepository.getInstance(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()

        settingsJob = serviceScope.launch {
            repository.settings.collect { settings ->
                activeSettings = settings
                crSynth.updateSettings(settings)
                noiseSynth.updateSettings(settings)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startPlayback()
            ACTION_PAUSE -> pausePlayback()
            ACTION_STOP -> stopPlaybackAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun startPlayback() {
        if (isPlaying) return

        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusRequest = req
        val granted = audioManager.requestAudioFocus(req)
        if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            val fallbackNotif = buildNotification(activeSettings, 0L, isPlaying = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    fallbackNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, fallbackNotif)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        registerNoisyReceiver()
        crSynth.updateSettings(activeSettings)
        noiseSynth.updateSettings(activeSettings)
        crSynth.reset()
        noiseSynth.reset()

        isPlaying = true
        val prevElapsed = TherapyServiceController.playbackState.value.elapsedSeconds
        sessionStartElapsedSec = prevElapsed

        val notification = buildNotification(activeSettings, prevElapsed, isPlaying = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startAudioLoop(initialElapsedSec = prevElapsed)
    }

    private fun pausePlayback() {
        if (!isPlaying) return
        isPlaying = false
        audioThread?.join(400)
        audioThread = null
        unregisterNoisyReceiver()
        abandonFocus()

        val cur = TherapyServiceController.playbackState.value
        TherapyServiceController.updateState(
            cur.copy(isPlaying = false, activeToneIndex = -1)
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(activeSettings, cur.elapsedSeconds, isPlaying = false))
    }

    private fun stopPlaybackAndSelf() {
        val elapsed = TherapyServiceController.playbackState.value.elapsedSeconds
        isPlaying = false
        audioThread?.join(400)
        audioThread = null
        unregisterNoisyReceiver()
        abandonFocus()

        if (elapsed >= 30L) {
            repository.addSessionRecord(
                SessionRecord(
                    id = System.currentTimeMillis(),
                    timestampMs = System.currentTimeMillis(),
                    mode = activeSettings.mode,
                    durationSeconds = elapsed,
                    leftFreqHz = activeSettings.leftTinnitusFreqHz,
                    rightFreqHz = activeSettings.rightTinnitusFreqHz
                )
            )
        }

        TherapyServiceController.updateState(
            PlaybackState(
                isPlaying = false,
                mode = activeSettings.mode,
                activeToneIndex = -1,
                elapsedSeconds = 0L,
                remainingSeconds = if (activeSettings.sessionMinutes > 0) activeSettings.sessionMinutes * 60L else null
            )
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAudioLoop(initialElapsedSec: Long) {
        audioThread?.join(300)
        audioThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val sampleRate = 48000
            val chunkFrames = 1024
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
            var renderedFramesTotal = initialElapsedSec * sampleRate
            var lastReportedSec = -1L
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            try {
                track.play()
                while (isPlaying) {
                    val s = activeSettings
                    if (s.mode == TherapyMode.ACOUSTIC_CR) {
                        crSynth.render(buffer, chunkFrames)
                    } else {
                        noiseSynth.render(buffer, chunkFrames)
                    }

                    track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                    renderedFramesTotal += chunkFrames

                    val elapsedSec = renderedFramesTotal / sampleRate
                    val targetSec = if (s.sessionMinutes > 0) s.sessionMinutes * 60L else null
                    val remainingSec = targetSec?.let { (it - elapsedSec).coerceAtLeast(0L) }

                    TherapyServiceController.updateState(
                        PlaybackState(
                            isPlaying = true,
                            mode = s.mode,
                            activeToneIndex = if (s.mode == TherapyMode.ACOUSTIC_CR) crSynth.currentToneIndex else -1,
                            isOnPhase = if (s.mode == TherapyMode.ACOUSTIC_CR) crSynth.isOnPhase else true,
                            phaseCycleNumber = crSynth.phaseCycleNumber,
                            totalPhaseCycles = crSynth.totalPhaseCycles,
                            elapsedSeconds = elapsedSec,
                            remainingSeconds = remainingSec
                        )
                    )

                    if (elapsedSec != lastReportedSec) {
                        lastReportedSec = elapsedSec
                        nm.notify(NOTIFICATION_ID, buildNotification(s, elapsedSec, isPlaying = true))
                    }

                    if (remainingSec != null && remainingSec <= 0L) {
                        serviceScope.launch { stopPlaybackAndSelf() }
                        break
                    }
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
            }
        }, "ToneReset-TherapyAudio").apply { start() }
    }

    private fun buildNotification(
        s: TherapySettings,
        elapsedSec: Long,
        isPlaying: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TherapyPlaybackService::class.java).apply {
                action = if (isPlaying) ACTION_PAUSE else ACTION_START
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, TherapyPlaybackService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeText = formatSeconds(elapsedSec)
        val statusText = if (isPlaying) "Active • $timeText" else "Paused • $timeText"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("${s.mode.label} • ${s.formatPitchSummary()}")
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Resume",
                toggleIntent
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Sound Therapy Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Ongoing Acoustic CR and Notched Noise therapy session"
        }
        nm.createNotificationChannel(channel)
    }

    private var noisyRegistered = false
    private fun registerNoisyReceiver() {
        if (!noisyRegistered) {
            ContextCompat.registerReceiver(
                this,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (noisyRegistered) {
            runCatching { unregisterReceiver(noisyReceiver) }
            noisyRegistered = false
        }
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    override fun onDestroy() {
        isPlaying = false
        audioThread?.join(300)
        unregisterNoisyReceiver()
        abandonFocus()
        settingsJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun formatSeconds(totalSec: Long): String {
        val m = totalSec / 60
        val s = totalSec % 60
        return "%02d:%02d".format(m, s)
    }

    companion object {
        const val ACTION_START = "com.tonereset.app.ACTION_START"
        const val ACTION_PAUSE = "com.tonereset.app.ACTION_PAUSE"
        const val ACTION_STOP = "com.tonereset.app.ACTION_STOP"
        private const val CHANNEL_ID = "tonereset_playback"
        private const val NOTIFICATION_ID = 1001
    }
}
