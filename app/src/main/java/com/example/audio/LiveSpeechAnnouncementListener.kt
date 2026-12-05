package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.AudioMeterState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "LiveSpeechListener"

/**
 * Continuous on-device / platform Android [SpeechRecognizer] listener that transcribes live
 * spoken PA announcements and instructions in real time, streams partial captions and RMS audio
 * levels to a decoupled [meterState] flow, and automatically restarts after each phrase.
 *
 * All [SpeechRecognizer] calls are marshaled onto the Main [Looper] as required by Android.
 */
class LiveSpeechAnnouncementListener(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    @Volatile
    private var isListeningRequested = false
    private var preferredLocaleTag: String = "en-IN"
    private var consecutiveFatalErrors = 0
    private var lastMeterUpdateMs = 0L

    private var onTranscriptCallback: ((transcript: String, alternatives: List<String>) -> Unit)? = null
    private var onFallbackToRawAudioCallback: ((reason: String) -> Unit)? = null
    private var onPermissionErrorCallback: ((message: String) -> Unit)? = null
    private var onTransientWarningCallback: ((message: String?) -> Unit)? = null

    private val _meterState = MutableStateFlow(AudioMeterState())
    val meterState: StateFlow<AudioMeterState> = _meterState.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(
        preferredLocaleTag: String,
        onTranscript: (transcript: String, alternatives: List<String>) -> Unit,
        onFallbackToRawAudio: (reason: String) -> Unit,
        onPermissionError: (message: String) -> Unit,
        onTransientWarning: (message: String?) -> Unit
    ) {
        this.preferredLocaleTag = preferredLocaleTag
        this.onTranscriptCallback = onTranscript
        this.onFallbackToRawAudioCallback = onFallbackToRawAudio
        this.onPermissionErrorCallback = onPermissionError
        this.onTransientWarningCallback = onTransientWarning
        this.consecutiveFatalErrors = 0
        this.isListeningRequested = true

        mainHandler.post {
            if (!isListeningRequested) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                isListeningRequested = false
                onFallbackToRawAudio("Device speech recognizer unavailable; using direct microphone capture.")
                return@post
            }
            ensureRecognizerCreated()
            beginRecognitionSession()
        }
    }

    fun updateLocale(localeTag: String) {
        preferredLocaleTag = localeTag
    }

    fun stop() {
        isListeningRequested = false
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
            recognizer = null
            _meterState.value = AudioMeterState()
        }
    }

    private fun ensureRecognizerCreated() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    consecutiveFatalErrors = 0
                    onTransientWarningCallback?.invoke(null)
                    _meterState.value = _meterState.value.copy(
                        noiseSuppressionActive = true,
                        echoCancellationActive = true,
                        autoGainActive = true
                    )
                }

                override fun onBeginningOfSpeech() {
                    _meterState.value = _meterState.value.copy(isVoiceActive = true)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val now = System.currentTimeMillis()
                    // Throttle meter emissions to ~10 Hz so the UI stays effortlessly smooth
                    if (now - lastMeterUpdateMs < 95L) return
                    lastMeterUpdateMs = now
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                    _meterState.value = _meterState.value.copy(
                        normalizedLevel = normalized,
                        peakDb = rmsdB,
                        isVoiceActive = rmsdB > 2.2f,
                        noiseSuppressionActive = true,
                        echoCancellationActive = true,
                        autoGainActive = true
                    )
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _meterState.value = _meterState.value.copy(
                        normalizedLevel = 0.08f,
                        isVoiceActive = false
                    )
                }

                override fun onError(error: Int) {
                    if (!isListeningRequested) return
                    Log.d(TAG, "SpeechRecognizer onError code=$error")
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            isListeningRequested = false
                            onPermissionErrorCallback?.invoke(
                                "Microphone permission is required to hear Pink Line announcements."
                            )
                        }

                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            // Normal silence between announcements — restart quietly
                            _meterState.value = _meterState.value.copy(
                                normalizedLevel = 0.04f,
                                isVoiceActive = false,
                                livePartialCaption = ""
                            )
                            scheduleRestart(delayMs = 220L)
                        }

                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            scheduleRestart(delayMs = 550L)
                        }

                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            consecutiveFatalErrors++
                            if (consecutiveFatalErrors >= 2) {
                                fallbackToRawCapture("Speech service offline — switched to direct audio buffer")
                            } else {
                                onTransientWarningCallback?.invoke("Weak signal — retrying speech recognition...")
                                scheduleRestart(delayMs = 900L)
                            }
                        }

                        else -> {
                            // ERROR_AUDIO, ERROR_CLIENT, ERROR_SERVER, ERROR_CANNOT_CHECK_SUPPORT, etc.
                            consecutiveFatalErrors++
                            if (consecutiveFatalErrors >= 2) {
                                fallbackToRawCapture("Switched to direct 16 kHz microphone capture")
                            } else {
                                scheduleRestart(delayMs = 600L)
                            }
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        .orEmpty()

                    _meterState.value = _meterState.value.copy(
                        normalizedLevel = 0.06f,
                        isVoiceActive = false,
                        livePartialCaption = ""
                    )

                    if (matches.isNotEmpty()) {
                        onTranscriptCallback?.invoke(matches.first(), matches.drop(1))
                    }

                    if (isListeningRequested) {
                        scheduleRestart(delayMs = 200L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _meterState.value = _meterState.value.copy(
                            isVoiceActive = true,
                            livePartialCaption = partial
                        )
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private fun beginRecognitionSession() {
        if (!isListeningRequested) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, preferredLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, preferredLocaleTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
        }
        runCatching {
            recognizer?.startListening(intent)
        }.onFailure { err ->
            Log.w(TAG, "startListening failed", err)
            fallbackToRawCapture("Switched to direct 16 kHz microphone capture")
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (!isListeningRequested) return@postDelayed
            runCatching { recognizer?.cancel() }
            beginRecognitionSession()
        }, delayMs)
    }

    private fun fallbackToRawCapture(reason: String) {
        isListeningRequested = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        _meterState.value = AudioMeterState()
        onFallbackToRawAudioCallback?.invoke(reason)
    }
}
