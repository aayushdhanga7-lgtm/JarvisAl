package com.jarvis.assistant.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Low-latency PCM audio I/O engine for Gemini Live API:
 * - Input: 16kHz, 16-bit mono PCM with hardware AEC & NoiseSuppressor
 * - Output: 24kHz, 16-bit mono PCM with instant barge-in flush
 */
class AudioStreamEngine {

    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var recordJob: Job? = null

    private var audioTrack: AudioTrack? = null
    private val trackLock = Any()

    private val _inputLevel = MutableStateFlow(0f)
    val inputLevel: StateFlow<Float> = _inputLevel.asStateFlow()

    private val _outputLevel = MutableStateFlow(0f)
    val outputLevel: StateFlow<Float> = _outputLevel.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startRecording(
        scope: CoroutineScope,
        onPcmChunk: (ByteArray, Float) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        stopRecording()
        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            onError("Microphone buffer initialization failed on this device.")
            return false
        }

        val bufferSize = maxOf(minBuf * 2, CHUNK_SIZE_BYTES * 2)
        return try {
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                onError("AudioRecord failed to initialize. Check microphone permission.")
                return false
            }

            val sessionId = recorder.audioSessionId
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }

            recorder.startRecording()
            audioRecord = recorder

            recordJob = scope.launch(Dispatchers.IO) {
                val readBuffer = ByteArray(CHUNK_SIZE_BYTES)
                while (isActive) {
                    val read = recorder.read(readBuffer, 0, readBuffer.size)
                    if (read > 0) {
                        val chunk = if (read == readBuffer.size) readBuffer.clone() else readBuffer.copyOf(read)
                        val level = computeNormalizedRms(chunk, read)
                        _inputLevel.value = (_inputLevel.value * 0.55f) + (level * 0.45f)
                        onPcmChunk(chunk, level)
                    } else if (read < 0) {
                        onError("Microphone read error ($read).")
                        break
                    }
                }
            }
            true
        } catch (e: SecurityException) {
            onError("Microphone permission denied.")
            false
        } catch (e: Exception) {
            onError("Unable to start microphone: ${e.message ?: "unknown error"}")
            false
        }
    }

    fun stopRecording() {
        recordJob?.cancel()
        recordJob = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) { }
        try {
            echoCanceler?.release()
        } catch (_: Exception) { }
        echoCanceler = null
        try {
            noiseSuppressor?.release()
        } catch (_: Exception) { }
        noiseSuppressor = null
        try {
            audioRecord?.release()
        } catch (_: Exception) { }
        audioRecord = null
        _inputLevel.value = 0f
    }

    fun ensurePlaybackStarted() {
        synchronized(trackLock) {
            if (audioTrack != null) return
            val minBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf * 2, 16384))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()
            audioTrack = track
        }
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        ensurePlaybackStarted()
        val level = computeNormalizedRms(pcmBytes, pcmBytes.size)
        _outputLevel.value = (_outputLevel.value * 0.45f) + (level * 0.55f)
        synchronized(trackLock) {
            try {
                audioTrack?.write(pcmBytes, 0, pcmBytes.size)
            } catch (_: Exception) { }
        }
    }

    fun flushPlayback() {
        synchronized(trackLock) {
            try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.play()
            } catch (_: Exception) { }
        }
        _outputLevel.value = 0f
    }

    fun stopPlayback() {
        synchronized(trackLock) {
            try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.stop()
                audioTrack?.release()
            } catch (_: Exception) { }
            audioTrack = null
        }
        _outputLevel.value = 0f
    }

    fun decayOutputLevel() {
        _outputLevel.value = (_outputLevel.value * 0.72f).let { if (it < 0.01f) 0f else it }
    }

    fun releaseAll() {
        stopRecording()
        stopPlayback()
    }

    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
        private const val CHUNK_SIZE_BYTES = 1600 // 50ms at 16kHz PCM16 mono

        fun computeNormalizedRms(pcm16: ByteArray, length: Int): Float {
            val sampleCount = length / 2
            if (sampleCount <= 0) return 0f
            var sumSq = 0.0
            var i = 0
            while (i + 1 < length) {
                val low = pcm16[i].toInt() and 0xFF
                val high = pcm16[i + 1].toInt()
                val sample = ((high shl 8) or low).toShort().toDouble()
                sumSq += sample * sample
                i += 2
            }
            val rms = sqrt(sumSq / sampleCount)
            return ((rms / 9000.0).toFloat()).coerceIn(0f, 1f)
        }
    }
}
