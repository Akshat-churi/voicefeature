package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AnnouncementAiRepository
import com.example.ai.DemoAnnouncementCue
import com.example.ai.FirebaseGeminiAnnouncementRepository
import com.example.ai.PlaceholderAnnouncementAiRepository
import com.example.audio.AnnouncementReadAloud
import com.example.audio.AudioCaptureEngine
import com.example.audio.CapturedAudioChunk
import com.example.audio.HapticAlertHelper
import com.example.audio.LiveSpeechAnnouncementListener
import com.example.audio.NetworkMonitor
import com.example.data.AnnouncementCardItem
import com.example.data.AnnouncementCategory
import com.example.data.AnnouncementDetectionResult
import com.example.data.AudioMeterState
import com.example.data.MetroStation
import com.example.data.NextStationTrackerState
import com.example.data.OriginalTranscriptVersion
import com.example.data.OutputLanguage
import com.example.data.PreferencesRepository
import com.example.data.STATIONS
import com.example.data.TextScalePreset
import com.example.data.TravelDirection
import com.example.data.matchOfficialStation
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

private const val TAG = "PinkLineViewModel"

/**
 * Isolated theme configuration so root theme updates NEVER recompose on audio or feed events.
 */
@Immutable
data class PinkLineThemeConfig(
    val darkTheme: Boolean = false,
    val highContrast: Boolean = false,
    val textScale: TextScalePreset = TextScalePreset.STANDARD
)

/**
 * Main UI state for Pink Line Announcements Live.
 * High-frequency [audioMeter] updates are kept in a separate StateFlow so scrolling and taps stay 60fps.
 */
@Immutable
data class PinkLineUiState(
    val selectedLanguage: OutputLanguage = OutputLanguage.ENGLISH,
    val direction: TravelDirection = TravelDirection.TOWARDS_DISTRICT_COURT,
    val textScale: TextScalePreset = TextScalePreset.STANDARD,
    val highContrast: Boolean = false,
    val darkTheme: Boolean = false,
    val isListening: Boolean = false,
    val isDemoRunning: Boolean = false,
    val isProcessingChunk: Boolean = false,
    val queuedChunkCount: Int = 0,
    val offlineBufferedCount: Int = 0,
    val isOnline: Boolean = true,
    val isRetranslating: Boolean = false,
    val isFirebaseAiConnected: Boolean = false,
    val permissionDeniedMessage: String? = null,
    val connectionIssueMessage: String? = null,
    val statusBannerMessage: String? = null,
    val nextStationTracker: NextStationTrackerState? = null,
    val activeStationOrder: Int? = null,
    val announcements: List<AnnouncementCardItem> = emptyList(),
    val speakingCardId: String? = null
) {
    /** Stations ordered in the active direction of travel for the progress strip. */
    val orderedStations: List<MetroStation>
        get() = if (direction == TravelDirection.TOWARDS_DISTRICT_COURT) {
            STATIONS
        } else {
            STATIONS.asReversed()
        }
}

private sealed interface QueuedAnalysisTask {
    val capturedAtMillis: Long
    val isDemo: Boolean

    data class RawAudio(
        val chunk: CapturedAudioChunk,
        val demoCue: DemoAnnouncementCue? = null
    ) : QueuedAnalysisTask {
        override val capturedAtMillis: Long = chunk.capturedAtMillis
        override val isDemo: Boolean = chunk.isDemo
    }

    data class SpokenTranscript(
        val transcript: String,
        val alternatives: List<String>,
        override val capturedAtMillis: Long = System.currentTimeMillis()
    ) : QueuedAnalysisTask {
        override val isDemo: Boolean = false
    }
}

class PinkLineViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MIN_CONFIDENCE_THRESHOLD = 0.6
        private const val MAX_CONCURRENT_API_CALLS = 2
        private const val OFFLINE_BUFFER_LIMIT = 4
        private const val DUPLICATE_MERGE_WINDOW_MS = 45_000L
    }

    private val preferencesRepo = PreferencesRepository(application)
    private val aiRepository: AnnouncementAiRepository = FirebaseGeminiAnnouncementRepository()
    private val audioEngine = AudioCaptureEngine()
    private val speechListener = LiveSpeechAnnouncementListener(application)
    private val networkMonitor = NetworkMonitor(application)
    private val readAloud = AnnouncementReadAloud(application)
    private val hapticAlert = HapticAlertHelper(application)

    private val _themeConfig = MutableStateFlow(PinkLineThemeConfig())
    val themeConfig: StateFlow<PinkLineThemeConfig> = _themeConfig.asStateFlow()

    // Decoupled live audio meter flow — collected ONLY inside LiveAudioMeterRow!
    private val _audioMeter = MutableStateFlow(AudioMeterState())
    val audioMeter: StateFlow<AudioMeterState> = _audioMeter.asStateFlow()

    private val _uiState = MutableStateFlow(
        PinkLineUiState(isFirebaseAiConnected = aiRepository.isFirebaseConnected)
    )
    val uiState: StateFlow<PinkLineUiState> = _uiState.asStateFlow()

    // Concurrency cap of 2 + FIFO queue + offline ring buffer
    private val apiSemaphore = Semaphore(MAX_CONCURRENT_API_CALLS)
    private val queueMutex = Mutex()
    private val pendingQueue = ArrayDeque<QueuedAnalysisTask>()
    private val offlineBuffer = ArrayDeque<QueuedAnalysisTask>()
    private var activeWorkers = 0

    private var listenJob: Job? = null
    private var demoJob: Job? = null
    private var usingSpeechRecognizer = false

    init {
        networkMonitor.start()

        // Restore persisted user preferences (language, direction, text scale, contrast, theme)
        viewModelScope.launch {
            preferencesRepo.preferencesFlow.collect { prefs ->
                val prevLang = _uiState.value.selectedLanguage
                _themeConfig.value = PinkLineThemeConfig(
                    darkTheme = prefs.darkTheme,
                    highContrast = prefs.highContrast,
                    textScale = prefs.textScale
                )
                _uiState.update { state ->
                    state.copy(
                        selectedLanguage = prefs.outputLanguage,
                        direction = prefs.direction,
                        textScale = prefs.textScale,
                        highContrast = prefs.highContrast,
                        darkTheme = prefs.darkTheme
                    )
                }
                if (prevLang != prefs.outputLanguage && _uiState.value.announcements.isNotEmpty()) {
                    retranslateExistingFeed(prefs.outputLanguage)
                }
            }
        }

        // Route decoupled audio meter updates without touching _uiState
        viewModelScope.launch {
            audioEngine.meterState.collect { meter ->
                if (!usingSpeechRecognizer) {
                    _audioMeter.value = meter
                }
            }
        }
        viewModelScope.launch {
            speechListener.meterState.collect { meter ->
                if (usingSpeechRecognizer) {
                    _audioMeter.value = meter
                }
            }
        }

        // Stream Text-to-Speech active card state
        viewModelScope.launch {
            readAloud.speakingCardId.collect { cardId ->
                _uiState.update { it.copy(speakingCardId = cardId) }
            }
        }

        // Observe network drops and automatically drain buffered chunks when signal returns
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                _uiState.update {
                    it.copy(
                        isOnline = online,
                        connectionIssueMessage = if (online) null else "Signal dropped — buffering recent audio"
                    )
                }
                if (online) {
                    drainOfflineBuffer()
                }
            }
        }
    }

    fun selectLanguage(language: OutputLanguage) {
        if (_uiState.value.selectedLanguage == language) return
        _uiState.update { it.copy(selectedLanguage = language) }
        speechListener.updateLocale(recognitionLocaleFor(language))
        viewModelScope.launch {
            preferencesRepo.setLanguage(language)
        }
        if (_uiState.value.announcements.isNotEmpty()) {
            retranslateExistingFeed(language)
        }
    }

    fun selectDirection(direction: TravelDirection) {
        if (_uiState.value.direction == direction) return
        _uiState.update { it.copy(direction = direction) }
        viewModelScope.launch {
            preferencesRepo.setDirection(direction)
        }
    }

    fun cycleTextScale() {
        val next = _uiState.value.textScale.next()
        _themeConfig.update { it.copy(textScale = next) }
        _uiState.update { it.copy(textScale = next) }
        viewModelScope.launch { preferencesRepo.setTextScale(next) }
    }

    fun toggleHighContrast() {
        val next = !_uiState.value.highContrast
        _themeConfig.update { it.copy(highContrast = next) }
        _uiState.update { it.copy(highContrast = next) }
        viewModelScope.launch { preferencesRepo.setHighContrast(next) }
    }

    fun toggleDarkTheme() {
        val next = !_uiState.value.darkTheme
        _themeConfig.update { it.copy(darkTheme = next) }
        _uiState.update { it.copy(darkTheme = next) }
        viewModelScope.launch { preferencesRepo.setDarkTheme(next) }
    }

    fun onMicrophonePermissionDenied() {
        _uiState.update {
            it.copy(
                isListening = false,
                permissionDeniedMessage = "Microphone access is needed to hear Pink Line train and station announcements. Please allow Microphone permission in Settings, or try Demo mode below."
            )
        }
    }

    /**
     * Starts continuous 16 kHz noise-suppressed listening in rolling 8-second chunks (1s overlap)
     * streamed directly to Gemini audio understanding via Firebase AI Logic.
     */
    fun startListening() {
        if (_uiState.value.isListening) return
        stopDemo()

        usingSpeechRecognizer = false
        _uiState.update {
            it.copy(
                isListening = true,
                permissionDeniedMessage = null,
                connectionIssueMessage = null,
                statusBannerMessage = "Listening with Gemini live audio (Marathi, Hindi & English)..."
            )
        }
        startRawAudioCapture()
    }

    private fun startRawAudioCapture() {
        listenJob?.cancel()
        listenJob = viewModelScope.launch {
            audioEngine.startCapture(
                onChunkReady = { chunk ->
                    enqueueTask(QueuedAnalysisTask.RawAudio(chunk = chunk))
                },
                onCaptureError = { errorMsg ->
                    _uiState.update {
                        it.copy(
                            isListening = false,
                            permissionDeniedMessage = errorMsg,
                            statusBannerMessage = null
                        )
                    }
                }
            )
        }
    }

    fun stopListening() {
        usingSpeechRecognizer = false
        speechListener.stop()
        audioEngine.stopCapture()
        listenJob?.cancel()
        listenJob = null
        stopDemo()
        _audioMeter.value = AudioMeterState()
        _uiState.update {
            it.copy(
                isListening = false,
                statusBannerMessage = null
            )
        }
    }

    /**
     * Runs realistic Pune Metro Pink Line announcements (including back-to-back Marathi, Hindi,
     * and English repeats of Balewadi Stadium / Wakad Chowk, Safety alert, Delay, District Court
     * Interchange, and Terminal Station) through the exact same queue & deduplication pipeline.
     */
    fun toggleDemoMode() {
        if (_uiState.value.isDemoRunning) {
            stopDemo()
            return
        }
        if (_uiState.value.isListening) {
            usingSpeechRecognizer = false
            speechListener.stop()
            audioEngine.stopCapture()
            listenJob?.cancel()
            listenJob = null
        }

        val direction = _uiState.value.direction
        val sequence = PlaceholderAnnouncementAiRepository.buildDemoSequence(direction)

        _uiState.update {
            it.copy(
                isListening = false,
                isDemoRunning = true,
                permissionDeniedMessage = null,
                statusBannerMessage = "Demo mode — streaming sample Pink Line announcements"
            )
        }

        demoJob?.cancel()
        demoJob = viewModelScope.launch {
            try {
                sequence.forEachIndexed { index, cue ->
                    // Show instant meter response on the decoupled audioMeter flow
                    val pulseTicks = if (index == 0) 2 else 4
                    repeat(pulseTicks) { tick ->
                        val pulse = 0.42f + 0.45f * ((tick % 3 + 1) / 3f)
                        _audioMeter.value = AudioMeterState(
                            normalizedLevel = pulse,
                            peakDb = -16f + pulse * 12f,
                            isVoiceActive = true,
                            noiseSuppressionActive = true,
                            echoCancellationActive = true,
                            autoGainActive = true,
                            livePartialCaption = cue.originalText.take(64)
                        )
                        delay(150L)
                    }

                    val demoChunk = audioEngine.createDemoAudioChunk(index)
                    enqueueTask(QueuedAnalysisTask.RawAudio(chunk = demoChunk, demoCue = cue))

                    _audioMeter.value = AudioMeterState(
                        normalizedLevel = 0.08f,
                        peakDb = -48f,
                        isVoiceActive = false,
                        noiseSuppressionActive = true,
                        echoCancellationActive = true,
                        autoGainActive = true
                    )
                    val gapMs = if (index < 2) 1_150L else 1_900L
                    delay(gapMs)
                }
                _uiState.update {
                    it.copy(
                        isDemoRunning = false,
                        statusBannerMessage = "Demo complete — tap Read aloud or switch languages anytime"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _audioMeter.value = AudioMeterState()
            }
        }
    }

    private fun stopDemo() {
        demoJob?.cancel()
        demoJob = null
        _audioMeter.value = AudioMeterState()
        _uiState.update {
            it.copy(
                isDemoRunning = false,
                statusBannerMessage = if (it.isListening) it.statusBannerMessage else null
            )
        }
    }

    fun toggleReadAloud(card: AnnouncementCardItem) {
        readAloud.toggleSpeak(
            cardId = card.id,
            text = card.translatedText,
            language = _uiState.value.selectedLanguage
        )
    }

    fun clearFeed() {
        readAloud.stop()
        _uiState.update {
            it.copy(
                announcements = emptyList(),
                nextStationTracker = null,
                activeStationOrder = null
            )
        }
    }

    private fun recognitionLocaleFor(language: OutputLanguage): String = when (language) {
        OutputLanguage.MARATHI -> "mr-IN"
        OutputLanguage.HINDI -> "hi-IN"
        else -> "en-IN"
    }

    private fun enqueueTask(task: QueuedAnalysisTask) {
        viewModelScope.launch {
            // Buffer raw audio chunks if offline (on-device spoken transcript parsing works even offline)
            if (!_uiState.value.isOnline && task is QueuedAnalysisTask.RawAudio && !task.isDemo) {
                queueMutex.withLock {
                    while (offlineBuffer.size >= OFFLINE_BUFFER_LIMIT) {
                        offlineBuffer.removeFirst()
                    }
                    offlineBuffer.addLast(task)
                }
                updateQueueCounters()
                return@launch
            }

            queueMutex.withLock {
                pendingQueue.addLast(task)
            }
            updateQueueCounters()
            pumpQueue()
        }
    }

    private fun drainOfflineBuffer() {
        viewModelScope.launch {
            val buffered = queueMutex.withLock {
                val items = offlineBuffer.toList()
                offlineBuffer.clear()
                items.forEach { pendingQueue.addLast(it) }
                items.size
            }
            if (buffered > 0) {
                updateQueueCounters()
                pumpQueue()
            }
        }
    }

    private fun pumpQueue() {
        viewModelScope.launch {
            while (true) {
                val nextTask = queueMutex.withLock {
                    if (activeWorkers >= MAX_CONCURRENT_API_CALLS || pendingQueue.isEmpty()) {
                        null
                    } else {
                        activeWorkers++
                        pendingQueue.removeFirst()
                    }
                } ?: break

                updateQueueCounters()

                viewModelScope.launch {
                    try {
                        apiSemaphore.withPermit {
                            processTaskWithRetry(nextTask)
                        }
                    } finally {
                        queueMutex.withLock {
                            activeWorkers = (activeWorkers - 1).coerceAtLeast(0)
                        }
                        updateQueueCounters()
                        pumpQueue()
                    }
                }
            }
        }
    }

    private suspend fun processTaskWithRetry(task: QueuedAnalysisTask) {
        val targetLanguage = _uiState.value.selectedLanguage
        val direction = _uiState.value.direction

        var lastError: Exception? = null
        var result: AnnouncementDetectionResult? = null

        // Retry once on transient failure before showing non-blocking connection indicator
        for (attempt in 0..1) {
            try {
                result = when (task) {
                    is QueuedAnalysisTask.RawAudio -> aiRepository.analyzeAudioChunk(
                        wavBytes = task.chunk.wavBytes,
                        targetLanguage = targetLanguage,
                        direction = direction,
                        demoCue = task.demoCue
                    )

                    is QueuedAnalysisTask.SpokenTranscript -> aiRepository.analyzeSpokenTranscript(
                        transcript = task.transcript,
                        alternatives = task.alternatives,
                        targetLanguage = targetLanguage,
                        direction = direction
                    )
                }
                lastError = null
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Analysis failed on attempt ${attempt + 1}", e)
                if (attempt == 0) {
                    delay(600L)
                }
            }
        }

        if (lastError != null || result == null) {
            if (!_uiState.value.isOnline) {
                queueMutex.withLock {
                    while (offlineBuffer.size >= OFFLINE_BUFFER_LIMIT) {
                        offlineBuffer.removeFirst()
                    }
                    offlineBuffer.addLast(task)
                }
                updateQueueCounters()
            }
            val detail = lastError?.localizedMessage?.take(120)
            _uiState.update {
                it.copy(
                    connectionIssueMessage = if (!detail.isNullOrBlank()) {
                        "Gemini connection issue ($detail) — still listening"
                    } else {
                        "Connection issue while analyzing audio — still listening"
                    }
                )
            }
            return
        }

        if (_uiState.value.isOnline && _uiState.value.connectionIssueMessage != null) {
            _uiState.update { it.copy(connectionIssueMessage = null) }
        }

        // Strict gating: only surface official announcements/instructions with confidence >= 0.6
        if (!result.isAnnouncement || result.confidence < MIN_CONFIDENCE_THRESHOLD) {
            return
        }

        integrateAnnouncement(
            result = result,
            targetLanguage = targetLanguage,
            timestampMillis = task.capturedAtMillis,
            isDemo = task.isDemo
        )
    }

    private fun integrateAnnouncement(
        result: AnnouncementDetectionResult,
        targetLanguage: OutputLanguage,
        timestampMillis: Long,
        isDemo: Boolean
    ) {
        val matchedStation = matchOfficialStation(result.stationMentioned)
        val normalizedStationName = matchedStation?.name
        val isDistrictCourt = normalizedStationName == "District Court"
        val isTerminal = result.category == AnnouncementCategory.TERMINAL_STATION ||
            (normalizedStationName in listOf("Maan", "District Court") &&
                result.originalText.contains("terminat", ignoreCase = true))

        val newOriginal = OriginalTranscriptVersion(
            language = result.detectedLanguage.ifBlank { "Detected" },
            text = result.originalText.trim(),
            timestampMillis = timestampMillis
        )

        var shouldVibrate = false

        _uiState.update { state ->
            val currentList = state.announcements.toMutableList()

            // Deduplicate back-to-back Marathi / Hindi / English repetitions of the same announcement
            val mergeIndex = currentList.indexOfFirst { existing ->
                val withinWindow = (timestampMillis - existing.timestampMillis) <= DUPLICATE_MERGE_WINDOW_MS
                val sameCategory = existing.category == result.category
                val sameStation = existing.stationMentioned == normalizedStationName
                val sameDoor = existing.doorSide == result.doorSide || existing.doorSide == null || result.doorSide == null
                val sameNonStationContent = if (normalizedStationName == null && result.category == AnnouncementCategory.OTHER) {
                    existing.originalVersions.any { it.text.equals(newOriginal.text, ignoreCase = true) }
                } else {
                    true
                }
                withinWindow && sameCategory && sameStation && sameDoor && sameNonStationContent
            }

            if (mergeIndex >= 0) {
                val existing = currentList[mergeIndex]
                val alreadyHasLang = existing.originalVersions.any {
                    it.language.equals(newOriginal.language, ignoreCase = true) &&
                        it.text.equals(newOriginal.text, ignoreCase = true)
                }
                val mergedOriginals = if (alreadyHasLang) {
                    existing.originalVersions
                } else {
                    existing.originalVersions + newOriginal
                }

                val updatedCard = existing.copy(
                    timestampMillis = timestampMillis,
                    translatedText = result.translatedText.ifBlank { existing.translatedText },
                    originalVersions = mergedOriginals,
                    doorSide = result.doorSide ?: existing.doorSide,
                    confidence = maxOf(existing.confidence, result.confidence),
                    isDistrictCourtInterchange = existing.isDistrictCourtInterchange || isDistrictCourt,
                    isTerminalAnnouncement = existing.isTerminalAnnouncement || isTerminal
                )
                currentList.removeAt(mergeIndex)
                currentList.add(0, updatedCard)
            } else {
                val newCard = AnnouncementCardItem(
                    id = UUID.randomUUID().toString(),
                    timestampMillis = timestampMillis,
                    category = result.category,
                    translatedText = result.translatedText,
                    targetLanguage = targetLanguage,
                    originalVersions = listOf(newOriginal),
                    stationMentioned = normalizedStationName,
                    doorSide = result.doorSide,
                    urgency = result.urgency,
                    confidence = result.confidence,
                    isDemo = isDemo,
                    isPlaceholderSample = result.isPlaceholderSample,
                    isDistrictCourtInterchange = isDistrictCourt,
                    isTerminalAnnouncement = isTerminal
                )
                currentList.add(0, newCard)
                if (result.category.isAlertCategory) {
                    shouldVibrate = true
                }
            }

            // Update pinned Next Station tracker & line progress highlight
            val updatedTracker = if (matchedStation != null && (
                    result.category == AnnouncementCategory.NEXT_STATION ||
                        result.category == AnnouncementCategory.ARRIVAL ||
                        result.category == AnnouncementCategory.INTERCHANGE ||
                        result.category == AnnouncementCategory.TERMINAL_STATION ||
                        result.category == AnnouncementCategory.DOOR_SIDE
                    )
            ) {
                NextStationTrackerState(
                    station = matchedStation,
                    doorSide = result.doorSide ?: state.nextStationTracker?.takeIf { it.station.name == matchedStation.name }?.doorSide,
                    category = result.category,
                    updatedAtMillis = timestampMillis,
                    isTerminal = isTerminal,
                    isInterchange = matchedStation.isInterchange
                )
            } else {
                state.nextStationTracker
            }

            state.copy(
                announcements = currentList,
                nextStationTracker = updatedTracker,
                activeStationOrder = matchedStation?.order ?: state.activeStationOrder
            )
        }

        if (shouldVibrate) {
            hapticAlert.vibrateForAlert()
        }
    }

    private fun retranslateExistingFeed(newLanguage: OutputLanguage) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRetranslating = true) }
            try {
                val snapshot = _uiState.value.announcements
                val updated = snapshot.map { card ->
                    val newText = aiRepository.translateAnnouncement(
                        originalVersions = card.originalVersions,
                        fallbackText = card.translatedText,
                        targetLanguage = newLanguage,
                        stationMentioned = card.stationMentioned,
                        doorSide = card.doorSide,
                        category = card.category
                    )
                    card.copy(
                        translatedText = newText,
                        targetLanguage = newLanguage
                    )
                }
                _uiState.update { it.copy(announcements = updated, isRetranslating = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Mid-ride retranslation failed", e)
                _uiState.update {
                    it.copy(
                        isRetranslating = false,
                        connectionIssueMessage = "Could not re-translate earlier cards — try again"
                    )
                }
            }
        }
    }

    private suspend fun updateQueueCounters() {
        val (queued, active, offline) = queueMutex.withLock {
            Triple(pendingQueue.size, activeWorkers, offlineBuffer.size)
        }
        _uiState.update {
            it.copy(
                queuedChunkCount = queued,
                isProcessingChunk = active > 0,
                offlineBufferedCount = offline
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechListener.stop()
        audioEngine.stopCapture()
        networkMonitor.stop()
        readAloud.shutdown()
    }
}
