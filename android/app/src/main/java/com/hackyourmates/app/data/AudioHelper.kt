package com.hackyourmates.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioHelper(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var amplitudeJob: Job? = null

    @Volatile
    private var player: MediaPlayer? = null
    private var playbackWaveJob: Job? = null
    private var activePlaybackFile: File? = null
    private var ringtoneJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    fun startRecording(
        scope: CoroutineScope,
        onAmplitude: (Float) -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        stopRecordingInternal(deleteFile = true)
        return try {
            val outFile = File(context.cacheDir, "hym_interview_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(96_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordingFile = outFile
            amplitudeJob = scope.launch(Dispatchers.Default) {
                while (isActive) {
                    val raw = try {
                        recorder?.maxAmplitude ?: 0
                    } catch (_: Throwable) {
                        0
                    }
                    val normalized = (raw / 18_000f).coerceIn(0f, 1f)
                    onAmplitude(normalized)
                    delay(80L)
                }
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start MediaRecorder", t)
            stopRecordingInternal(deleteFile = true)
            onError(t.message ?: "Unable to start microphone recording.")
            false
        }
    }

    fun stopRecording(): File? {
        amplitudeJob?.cancel()
        amplitudeJob = null
        val file = recordingFile
        var stoppedCleanly = false
        try {
            recorder?.stop()
            stoppedCleanly = true
        } catch (t: Throwable) {
            Log.w(TAG, "MediaRecorder stop error", t)
            file?.delete()
        }
        try {
            recorder?.release()
        } catch (_: Throwable) {
        }
        recorder = null
        recordingFile = null
        return if (stoppedCleanly && file != null && file.exists() && file.length() > 0L) file else null
    }

    private fun stopRecordingInternal(deleteFile: Boolean) {
        amplitudeJob?.cancel()
        amplitudeJob = null
        try {
            recorder?.reset()
            recorder?.release()
        } catch (_: Throwable) {
        }
        recorder = null
        if (deleteFile) {
            recordingFile?.delete()
            recordingFile = null
        }
    }

    fun playAudioFile(
        file: File,
        onAmplitude: ((Float) -> Unit)? = null,
        onCompleted: () -> Unit = {},
        onError: (String) -> Unit = {},
        scope: CoroutineScope? = null,
    ) {
        stopPlayback()
        activePlaybackFile = file
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted()
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    stopPlayback()
                    onError("Audio playback failed.")
                    true
                }
                prepare()
                start()
            }
            player = mp
            if (onAmplitude != null && scope != null) {
                playbackWaveJob = scope.launch(Dispatchers.Default) {
                    var tick = 0
                    while (isActive) {
                        val playing = try {
                            player?.isPlaying == true
                        } catch (_: IllegalStateException) {
                            false
                        }
                        if (!playing) break
                        val pseudoWave = ((kotlin.math.sin(tick * 0.65) + 1.0) * 0.4 + 0.2).toFloat()
                        onAmplitude(pseudoWave)
                        tick++
                        delay(90L)
                    }
                    onAmplitude(0f)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to play audio file", t)
            stopPlayback()
            onError(t.message ?: "Unable to play audio.")
        }
    }

    fun stopPlayback() {
        playbackWaveJob?.cancel()
        playbackWaveJob = null
        val current = player
        player = null
        try {
            if (current?.isPlaying == true) {
                current.stop()
            }
            current?.release()
        } catch (_: Throwable) {
        }
        activePlaybackFile?.delete()
        activePlaybackFile = null
    }

    fun startIncomingRingtone(scope: CoroutineScope) {
        stopIncomingRingtone()
        val vibrator = getVibrator()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pattern = longArrayOf(0, 450, 300, 450, 900)
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(longArrayOf(0, 450, 300, 450, 900), 0)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Vibration unavailable", t)
        }

        ringtoneJob = scope.launch(Dispatchers.Default) {
            val tg = try {
                ToneGenerator(AudioManager.STREAM_RING, 75)
            } catch (t: Throwable) {
                Log.w(TAG, "ToneGenerator unavailable", t)
                null
            }
            toneGenerator = tg
            try {
                while (isActive) {
                    tg?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 900)
                    delay(1800L)
                }
            } finally {
                try {
                    tg?.stopTone()
                    tg?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun stopIncomingRingtone() {
        ringtoneJob?.cancel()
        ringtoneJob = null
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Throwable) {
        }
        toneGenerator = null
        try {
            getVibrator()?.cancel()
        } catch (_: Throwable) {
        }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun release() {
        stopRecordingInternal(deleteFile = true)
        stopPlayback()
        stopIncomingRingtone()
    }

    companion object {
        private const val TAG = "AudioHelper"
    }
}
