package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.OutputLanguage
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps Android's native [TextToSpeech] engine to speak translated Pink Line announcements
 * aloud in the user's chosen language with active-card progress tracking.
 */
class AnnouncementReadAloud(context: Context) {

    private val _speakingCardId = MutableStateFlow<String?>(null)
    val speakingCardId: StateFlow<String?> = _speakingCardId.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val initialized = status == TextToSpeech.SUCCESS
            _isReady.value = initialized
            if (initialized) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _speakingCardId.value = utteranceId
                    }

                    override fun onDone(utteranceId: String?) {
                        if (_speakingCardId.value == utteranceId) {
                            _speakingCardId.value = null
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (_speakingCardId.value == utteranceId) {
                            _speakingCardId.value = null
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (_speakingCardId.value == utteranceId) {
                            _speakingCardId.value = null
                        }
                    }
                })
            }
        }
    }

    /**
     * Speaks [text] in [language] for [cardId]. Tapping the same card while it is speaking stops playback.
     */
    fun toggleSpeak(cardId: String, text: String, language: OutputLanguage) {
        val engine = tts ?: return
        if (!_isReady.value) return

        if (_speakingCardId.value == cardId) {
            stop()
            return
        }

        val targetLocale = language.toLocale()
        val availability = engine.isLanguageAvailable(targetLocale)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = targetLocale
        } else {
            // Fall back gracefully to Indian English if the device lacks the regional voice pack
            engine.language = Locale.forLanguageTag("en-IN")
        }

        engine.setSpeechRate(0.95f)
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, cardId)
        }
        _speakingCardId.value = cardId
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, cardId)
    }

    fun stop() {
        tts?.stop()
        _speakingCardId.value = null
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        _speakingCardId.value = null
    }
}
