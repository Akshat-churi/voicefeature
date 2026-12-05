package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import com.example.data.AudioMeterState
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "AudioCaptureEngine"

/**
 * Captured in-memory audio chunk ready to send to the AI understanding pipeline.
 * Audio bytes are never written to disk or persisted.
 */
data class CapturedAudioChunk(
    val id: String,
    val wavBytes: ByteArray,
    val durationMs: Long,
    val peakRms: Float,
    val capturedAtMillis: Long,
    val isDemo: Boolean = false
)

/**
 * Continuous microphone capture engine designed for noisy Pune Metro Pink Line trains:
 * - 16 kHz mono 16-bit PCM capture via [AudioRecord]
 * - Attaches platform [NoiseSuppressor], [AcousticEchoCanceler], and [AutomaticGainControl] when available
 * - Real-time RMS/dB voice activity detection (VAD) with live meter updates
 * - Emits rolling ~8-second chunks with a 1-second overlap so PA sentences are not split mid-phrase
 * - Automatically skips nearly silent chunks to save mobile data and battery
 */
class AudioCaptureEngine(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val CHANNELS = 1
        const val BITS_PER_SAMPLE = 16
        const val CHUNK_DURATION_SECONDS = 8
        const val OVERLAP_SECONDS = 1
        private const val INITIAL_CHUNK_SECONDS = 5

        // 7 seconds of fresh audio + 1 second of carried-over tail = 8-second rolling chunk
        private const val NEW_SAMPLES_PER_CHUNK = SAMPLE_RATE_HZ * (CHUNK_DURATION_SECONDS - OVERLAP_SECONDS)
        private const val INITIAL_SAMPLES = SAMPLE_RATE_HZ * INITIAL_CHUNK_SECONDS
        private const val OVERLAP_SAMPLES = SAMPLE_RATE_HZ * OVERLAP_SECONDS

        // Tuned on-device Voice Activity Detection thresholds (normalized 16-bit PCM RMS 0..1)
        private const val VAD_FRAME_RMS_THRESHOLD = 0.0045f
        private const val VAD_MIN_ACTIVE_FRAMES = 4
    }

    private val _meterState = MutableStateFlow(AudioMeterState())
    val meterState: StateFlow<AudioMeterState> = _meterState.asStateFlow()

    private val _skippedSilentChunks = MutableStateFlow(0)
    val skippedSilentChunks: StateFlow<Int> = _skippedSilentChunks.asStateFlow()

    private var captureJob: Job? = null
    @Volatile
    private var chunkCounter = 0

    /**
     * Starts continuous listening. Caller must have already verified RECORD_AUDIO permission.
     */
    @SuppressLint("MissingPermission")
    suspend fun startCapture(
        onChunkReady: (CapturedAudioChunk) -> Unit,
        onCaptureError: (String) -> Unit
    ) = coroutineScope {
        stopCapture()
        _skippedSilentChunks.value = 0

        captureJob = launch(ioDispatcher) {
            val minBufBytes = AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes == AudioRecord.ERROR || minBufBytes == AudioRecord.ERROR_BAD_VALUE) {
                onCaptureError("Microphone audio format (16 kHz mono) is not supported on this device.")
                return@launch
            }

            val bufferBytes = maxOf(minBufBytes * 2, SAMPLE_RATE_HZ / 2) // >= 250ms hardware buffer
            val recorder = createRecorder(bufferBytes)
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                onCaptureError("Unable to initialize microphone. Another app may be using it.")
                return@launch
            }

            // Attach hardware/platform noise suppression, echo cancellation, and auto gain control
            var noiseSuppressor: NoiseSuppressor? = null
            var echoCanceler: AcousticEchoCanceler? = null
            var autoGainControl: AutomaticGainControl? = null

            try {
                val sessionId = recorder.audioSessionId
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                }
                if (AutomaticGainControl.isAvailable()) {
                    autoGainControl = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
                }

                val nsActive = noiseSuppressor?.enabled == true
                val aecActive = echoCanceler?.enabled == true
                val agcActive = autoGainControl?.enabled == true
                Log.d(TAG, "Audio effects attached -> NS=$nsActive, AEC=$aecActive, AGC=$agcActive")

                recorder.startRecording()

                // 60ms read frames (~960 samples at 16 kHz), meter throttled to ~10 Hz
                val frameSize = 960
                val readBuffer = ShortArray(frameSize)
                val rollingFreshSamples = ShortArray(SAMPLE_RATE_HZ * CHUNK_DURATION_SECONDS + frameSize)
                var freshSampleCount = 0
                var overlapTail = ShortArray(0)
                var activeVadFramesInWindow = 0
                var peakWindowRms = 0f
                var lastMeterEmitMs = 0L

                while (isActive) {
                    val read = recorder.read(readBuffer, 0, readBuffer.size)
                    if (read <= 0) {
                        if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_DEAD_OBJECT) {
                            onCaptureError("Microphone stream was interrupted.")
                            break
                        }
                        continue
                    }

                    // Compute RMS & dB for live level meter and on-device VAD
                    val rms = computeNormalizedRms(readBuffer, read)
                    val db = if (rms > 1e-6f) (20f * log10(rms)).coerceIn(-60f, 0f) else -60f
                    val isVoiceFrame = rms >= VAD_FRAME_RMS_THRESHOLD
                    val meterVisual = ((db + 55f) / 50f).coerceIn(0f, 1f)

                    val now = System.currentTimeMillis()
                    if (now - lastMeterEmitMs >= 100L) {
                        lastMeterEmitMs = now
                        _meterState.value = AudioMeterState(
                            normalizedLevel = meterVisual,
                            peakDb = db,
                            isVoiceActive = isVoiceFrame,
                            noiseSuppressionActive = nsActive,
                            echoCancellationActive = aecActive,
                            autoGainActive = agcActive
                        )
                    }

                    if (isVoiceFrame) {
                        activeVadFramesInWindow++
                    }
                    if (rms > peakWindowRms) {
                        peakWindowRms = rms
                    }

                    // Append freshly captured samples
                    val spaceRemaining = rollingFreshSamples.size - freshSampleCount
                    val toCopy = minOf(read, spaceRemaining)
                    System.arraycopy(readBuffer, 0, rollingFreshSamples, freshSampleCount, toCopy)
                    freshSampleCount += toCopy

                    // Fast 5s initial chunk, then rolling 7s fresh + 1s overlap = 8s chunks
                    val targetFresh = if (overlapTail.isEmpty()) {
                        INITIAL_SAMPLES
                    } else {
                        NEW_SAMPLES_PER_CHUNK
                    }

                    if (freshSampleCount >= targetFresh) {
                        val combinedLength = overlapTail.size + freshSampleCount
                        val combinedSamples = ShortArray(combinedLength)
                        if (overlapTail.isNotEmpty()) {
                            System.arraycopy(overlapTail, 0, combinedSamples, 0, overlapTail.size)
                        }
                        System.arraycopy(
                            rollingFreshSamples,
                            0,
                            combinedSamples,
                            overlapTail.size,
                            freshSampleCount
                        )

                        // Save the final 1 second as overlap for the next rolling window
                        val nextOverlapSize = minOf(OVERLAP_SAMPLES, combinedLength)
                        overlapTail = combinedSamples.copyOfRange(
                            combinedLength - nextOverlapSize,
                            combinedLength
                        )

                        if (activeVadFramesInWindow >= VAD_MIN_ACTIVE_FRAMES) {
                            val wavBytes = encodePcm16ToWav(combinedSamples, SAMPLE_RATE_HZ, CHANNELS)
                            val chunkId = "live_${++chunkCounter}_${System.currentTimeMillis()}"
                            val durationMs = (combinedLength * 1000L) / SAMPLE_RATE_HZ
                            onChunkReady(
                                CapturedAudioChunk(
                                    id = chunkId,
                                    wavBytes = wavBytes,
                                    durationMs = durationMs,
                                    peakRms = peakWindowRms,
                                    capturedAtMillis = System.currentTimeMillis(),
                                    isDemo = false
                                )
                            )
                        } else {
                            // Nearly silent chunk — skip sending to preserve bandwidth and battery
                            _skippedSilentChunks.value = _skippedSilentChunks.value + 1
                        }

                        freshSampleCount = 0
                        activeVadFramesInWindow = 0
                        peakWindowRms = 0f
                    }
                }
            } catch (e: SecurityException) {
                onCaptureError("Microphone permission was revoked while listening.")
            } catch (e: Exception) {
                Log.e(TAG, "Audio capture error", e)
                onCaptureError(e.localizedMessage ?: "Audio capture encountered an unexpected error.")
            } finally {
                runCatching { recorder.stop() }
                runCatching { noiseSuppressor?.release() }
                runCatching { echoCanceler?.release() }
                runCatching { autoGainControl?.release() }
                runCatching { recorder.release() }
                _meterState.value = AudioMeterState()
            }
        }
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        _meterState.value = AudioMeterState()
    }

    /**
     * Synthesizes a realistic 2-second in-memory WAV clip (metro PA chime + ambient train rumble)
     * so Demo Mode runs an actual audio payload through the same queue and meter pipeline.
     */
    fun createDemoAudioChunk(demoIndex: Int): CapturedAudioChunk {
        val sampleCount = SAMPLE_RATE_HZ * 2
        val samples = ShortArray(sampleCount)
        val rng = Random(demoIndex * 31337)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE_HZ
            // Subtle Pink Line two-tone PA chime during first 0.55s + gentle train background hum
            val chime = when {
                t < 0.25 -> sin(2.0 * PI * 659.25 * t) * 0.22 * (1.0 - t / 0.25)
                t < 0.55 -> sin(2.0 * PI * 880.0 * (t - 0.25)) * 0.22 * (1.0 - (t - 0.25) / 0.30)
                else -> 0.0
            }
            val trainHum = sin(2.0 * PI * 92.0 * t) * 0.05 + sin(2.0 * PI * 145.0 * t) * 0.03
            val ambientNoise = (rng.nextDouble() * 2.0 - 1.0) * 0.04
            val voiceEnvelope = if (t > 0.55) sin(2.0 * PI * 210.0 * t) * 0.10 * abs(sin(2.0 * PI * 3.5 * t)) else 0.0
            val mixed = (chime + trainHum + ambientNoise + voiceEnvelope).coerceIn(-0.95, 0.95)
            samples[i] = (mixed * Short.MAX_VALUE).toInt().toShort()
        }
        val wavBytes = encodePcm16ToWav(samples, SAMPLE_RATE_HZ, CHANNELS)
        return CapturedAudioChunk(
            id = "demo_${demoIndex}_${System.currentTimeMillis()}",
            wavBytes = wavBytes,
            durationMs = 2000L,
            peakRms = 0.24f,
            capturedAtMillis = System.currentTimeMillis(),
            isDemo = true
        )
    }

    fun updateDemoMeter(level: Float, active: Boolean) {
        _meterState.value = AudioMeterState(
            normalizedLevel = level.coerceIn(0f, 1f),
            peakDb = if (active) -18f + level * 14f else -52f,
            isVoiceActive = active,
            noiseSuppressionActive = true,
            echoCancellationActive = true,
            autoGainActive = true
        )
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(bufferBytes: Int): AudioRecord? {
        // VOICE_COMMUNICATION enables hardware acoustic echo cancellation & noise suppression
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            candidate?.release()
        }
        return null
    }

    private fun computeNormalizedRms(samples: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var sumSquares = 0.0
        for (i in 0 until count) {
            val normalized = samples[i] / 32768.0
            sumSquares += normalized * normalized
        }
        return sqrt(sumSquares / count).toFloat()
    }

    private fun encodePcm16ToWav(
        samples: ShortArray,
        sampleRate: Int,
        channels: Int
    ): ByteArray {
        val dataSize = samples.size * 2
        val totalDataLen = dataSize + 36
        val byteRate = sampleRate * channels * BITS_PER_SAMPLE / 8
        val blockAlign = channels * BITS_PER_SAMPLE / 8

        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(totalDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign.toShort())
            putShort(BITS_PER_SAMPLE.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        out.write(header.array())

        val pcmBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            pcmBuf.putShort(sample)
        }
        out.write(pcmBuf.array())
        return out.toByteArray()
    }
}
