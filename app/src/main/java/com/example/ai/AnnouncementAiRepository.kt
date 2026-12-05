package com.example.ai

import com.example.data.AnnouncementCategory
import com.example.data.AnnouncementDetectionResult
import com.example.data.AnnouncementUrgency
import com.example.data.DoorSide
import com.example.data.LINE_INFO
import com.example.data.MetroStation
import com.example.data.OriginalTranscriptVersion
import com.example.data.OutputLanguage
import com.example.data.STATIONS
import com.example.data.TravelDirection
import com.example.data.findStationInTranscript
import com.example.data.matchOfficialStation
import kotlinx.coroutines.delay

/**
 * Metadata passed alongside synthetic audio chunks during Demo Mode so the pipeline
 * exercises Marathi, Hindi, and English back-to-back PA announcements end to end.
 */
data class DemoAnnouncementCue(
    val scenarioKey: String,
    val detectedLanguage: String,
    val originalText: String,
    val category: AnnouncementCategory,
    val stationMentioned: String?,
    val doorSide: DoorSide?,
    val urgency: AnnouncementUrgency
)

/**
 * Single AI interface for all Pune Metro Line 3 (Pink Line) audio understanding,
 * spoken-instruction analysis, and mid-ride translation calls.
 *
 * When Firebase AI Logic is enabled, replace [PlaceholderAnnouncementAiRepository] with
 * a `Firebase.ai` implementation sending `audio/wav` inline parts with [buildSystemPrompt]
 * and structured JSON `responseSchema`.
 */
interface AnnouncementAiRepository {

    /** False when running in on-device/placeholder mode (Firebase AI Logic not yet connected). */
    val isFirebaseConnected: Boolean

    /**
     * Builds the exact Pink Line system prompt containing the official [STATIONS] list
     * and active travel direction for accurate Marathi/Hindi/English station name matching.
     */
    fun buildSystemPrompt(direction: TravelDirection, targetLanguage: OutputLanguage): String

    /**
     * Analyzes a raw WAV audio chunk (used by Demo Mode and direct AudioRecord fallback).
     */
    suspend fun analyzeAudioChunk(
        wavBytes: ByteArray,
        targetLanguage: OutputLanguage,
        direction: TravelDirection,
        demoCue: DemoAnnouncementCue? = null
    ): AnnouncementDetectionResult

    /**
     * Analyzes a real-time spoken transcript captured via Android SpeechRecognizer,
     * detects official metro announcements/instructions, matches official Pink Line stations,
     * extracts door side / category / urgency, and translates into [targetLanguage].
     */
    suspend fun analyzeSpokenTranscript(
        transcript: String,
        alternatives: List<String>,
        targetLanguage: OutputLanguage,
        direction: TravelDirection
    ): AnnouncementDetectionResult

    /**
     * Re-translates an existing announcement card when the commuter switches output language mid-ride.
     */
    suspend fun translateAnnouncement(
        originalVersions: List<OriginalTranscriptVersion>,
        fallbackText: String,
        targetLanguage: OutputLanguage,
        stationMentioned: String?,
        doorSide: DoorSide?,
        category: AnnouncementCategory
    ): String
}

/**
 * On-device parser + placeholder translator used when Firebase AI Logic is not yet enabled.
 * Understands real spoken Pink Line announcements/instructions (station names, door sides,
 * arrivals, interchanges, safety warnings, delays, and terminal notices) and translates
 * structured announcements across all 8 supported Indian languages.
 */
class PlaceholderAnnouncementAiRepository : AnnouncementAiRepository {

    override val isFirebaseConnected: Boolean = false

    private var liveSampleCursor = 0

    override fun buildSystemPrompt(
        direction: TravelDirection,
        targetLanguage: OutputLanguage
    ): String {
        val stationsBlock = STATIONS.joinToString(separator = "\n") { s ->
            val flags = buildList {
                if (!s.isOpen) add("not yet open")
                if (s.isInterchange) add("interchange with Metro Lines 1 & 2")
            }.joinToString(", ")
            val suffix = if (flags.isNotEmpty()) " [$flags]" else ""
            "${s.order}. ${s.name} | Marathi: ${s.nameMarathi} | Hindi: ${s.nameHindi}$suffix"
        }

        return """
            You are listening to audio inside a ${LINE_INFO.name} train or station.
            Current travel direction: ${direction.label}.
            Target translation language: ${targetLanguage.englishName} (${targetLanguage.nativeLabel}).

            The audio contains loud background noise, passenger conversations, and announcements.
            Identify ONLY official metro announcements from the train or station public-address system,
            which are usually in Marathi, Hindi and English.
            Ignore passenger talk, music, phone calls, vendor calls and all other noise.
            Never transcribe private conversations.
            Station names must be matched to the provided STATIONS list; if a heard name does not clearly
            match one, set stationMentioned to null rather than guessing.
            If a chunk contains no official announcement, return isAnnouncement: false and nothing else.

            STATIONS (${LINE_INFO.openStations} of ${LINE_INFO.totalStations} currently open):
            $stationsBlock
        """.trimIndent()
    }

    override suspend fun analyzeSpokenTranscript(
        transcript: String,
        alternatives: List<String>,
        targetLanguage: OutputLanguage,
        direction: TravelDirection
    ): AnnouncementDetectionResult {
        val cleaned = transcript.trim()
        if (cleaned.length < 3) {
            return notAnAnnouncement()
        }

        // Check primary transcript and STT alternatives for official station matches
        val allCandidates = listOf(cleaned) + alternatives
        val matchedStation = allCandidates.firstNotNullOfOrNull { findStationInTranscript(it) }
        val combinedLower = allCandidates.joinToString(" ").lowercase()

        val doorSide = detectDoorSide(combinedLower)
        val detectedLang = detectSpokenLanguage(cleaned)
        val isInstructionOrPa = isOfficialAnnouncementOrInstruction(
            lowerText = combinedLower,
            matchedStation = matchedStation,
            doorSide = doorSide
        )

        if (!isInstructionOrPa) {
            return notAnAnnouncement()
        }

        val category = classifyCategory(
            lowerText = combinedLower,
            matchedStation = matchedStation,
            doorSide = doorSide
        )
        val urgency = if (
            category.isAlertCategory ||
            category == AnnouncementCategory.TERMINAL_STATION ||
            category == AnnouncementCategory.INTERCHANGE
        ) {
            AnnouncementUrgency.IMPORTANT
        } else {
            AnnouncementUrgency.NORMAL
        }

        val translated = composeDynamicTranslation(
            rawTranscript = cleaned,
            category = category,
            station = matchedStation,
            doorSide = doorSide,
            targetLanguage = targetLanguage
        )

        val confidence = when {
            matchedStation != null && doorSide != null -> 0.96
            matchedStation != null || category.isAlertCategory -> 0.91
            doorSide != null -> 0.88
            else -> 0.82
        }

        return AnnouncementDetectionResult(
            isAnnouncement = true,
            confidence = confidence,
            detectedLanguage = detectedLang,
            originalText = cleaned,
            translatedText = translated,
            category = category,
            stationMentioned = matchedStation?.name,
            doorSide = doorSide,
            urgency = urgency,
            isPlaceholderSample = false
        )
    }

    override suspend fun analyzeAudioChunk(
        wavBytes: ByteArray,
        targetLanguage: OutputLanguage,
        direction: TravelDirection,
        demoCue: DemoAnnouncementCue?
    ): AnnouncementDetectionResult {
        delay(if (demoCue != null) 220L else 350L)

        if (demoCue != null) {
            val matchedStation = matchOfficialStation(demoCue.stationMentioned)?.name
            val translated = translateScenario(
                scenarioKey = demoCue.scenarioKey,
                language = targetLanguage,
                direction = direction
            )
            return AnnouncementDetectionResult(
                isAnnouncement = true,
                confidence = 0.94,
                detectedLanguage = demoCue.detectedLanguage,
                originalText = demoCue.originalText,
                translatedText = translated,
                category = demoCue.category,
                stationMentioned = matchedStation,
                doorSide = demoCue.doorSide,
                urgency = demoCue.urgency,
                isPlaceholderSample = true
            )
        }

        val samplePool = buildLiveSamplePool(direction)
        val cue = samplePool[liveSampleCursor % samplePool.size]
        liveSampleCursor++

        val matchedStation = matchOfficialStation(cue.stationMentioned)?.name
        val translated = translateScenario(cue.scenarioKey, targetLanguage, direction)

        return AnnouncementDetectionResult(
            isAnnouncement = true,
            confidence = 0.89,
            detectedLanguage = cue.detectedLanguage,
            originalText = cue.originalText,
            translatedText = translated,
            category = cue.category,
            stationMentioned = matchedStation,
            doorSide = cue.doorSide,
            urgency = cue.urgency,
            isPlaceholderSample = true
        )
    }

    override suspend fun translateAnnouncement(
        originalVersions: List<OriginalTranscriptVersion>,
        fallbackText: String,
        targetLanguage: OutputLanguage,
        stationMentioned: String?,
        doorSide: DoorSide?,
        category: AnnouncementCategory
    ): String {
        delay(60L)
        val rawOriginal = originalVersions.firstOrNull()?.text ?: fallbackText
        val station = matchOfficialStation(stationMentioned) ?: findStationInTranscript(rawOriginal)

        // Check known rich demo scenarios first
        val knownScenario = matchKnownScenario(category, station?.name, doorSide, rawOriginal)
        if (knownScenario != null) {
            val dir = if (station?.name == "Maan") {
                TravelDirection.TOWARDS_MAAN
            } else {
                TravelDirection.TOWARDS_DISTRICT_COURT
            }
            return translateScenario(knownScenario, targetLanguage, dir)
        }

        // Otherwise dynamically compose translation for any real spoken Pink Line instruction
        return composeDynamicTranslation(
            rawTranscript = rawOriginal,
            category = category,
            station = station,
            doorSide = doorSide,
            targetLanguage = targetLanguage
        )
    }

    private fun notAnAnnouncement() = AnnouncementDetectionResult(
        isAnnouncement = false,
        confidence = 0.15,
        detectedLanguage = "",
        originalText = "",
        translatedText = "",
        category = AnnouncementCategory.OTHER,
        stationMentioned = null,
        doorSide = null,
        urgency = AnnouncementUrgency.NORMAL,
        isPlaceholderSample = false
    )

    private fun isOfficialAnnouncementOrInstruction(
        lowerText: String,
        matchedStation: MetroStation?,
        doorSide: DoorSide?
    ): Boolean {
        if (matchedStation != null || doorSide != null) return true
        return PA_INSTRUCTION_KEYWORDS.any { keyword -> lowerText.contains(keyword) }
    }

    private fun detectDoorSide(lowerText: String): DoorSide? {
        val hasLeft = listOf("left", "डाव्या", "डावीकडे", "बाईं", "बाएं", "बाएँ").any { lowerText.contains(it) }
        val hasRight = listOf("right", "उजव्या", "उजवीकडे", "दाईं", "दाएं", "दाएँ").any { lowerText.contains(it) }
        return when {
            hasRight && !hasLeft -> DoorSide.RIGHT
            hasLeft && !hasRight -> DoorSide.LEFT
            hasRight -> DoorSide.RIGHT
            else -> null
        }
    }

    private fun detectSpokenLanguage(text: String): String {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) {
            val marathiMarkers = listOf("पुढील", "स्थानक", "आहे", "उजव्या", "डाव्या", "फलाट", "कृपया सर्व", "ळ")
            return if (marathiMarkers.any { text.contains(it) }) "Marathi" else "Hindi"
        }
        return when {
            text.any { it in '\u0B80'..'\u0BFF' } -> "Tamil"
            text.any { it in '\u0C00'..'\u0C7F' } -> "Telugu"
            text.any { it in '\u0980'..'\u09FF' } -> "Bengali"
            text.any { it in '\u0A80'..'\u0AFF' } -> "Gujarati"
            text.any { it in '\u0C80'..'\u0CFF' } -> "Kannada"
            else -> "English"
        }
    }

    private fun classifyCategory(
        lowerText: String,
        matchedStation: MetroStation?,
        doorSide: DoorSide?
    ): AnnouncementCategory {
        val isTerminalWords = listOf(
            "terminal", "terminat", "end of the line", "last station", "last stop",
            "exit the train", "all passengers", "अंतिम स्थानक", "अंतिम स्टेशन", "उतरावे", "उतरें"
        ).any { lowerText.contains(it) }
        if (isTerminalWords) return AnnouncementCategory.TERMINAL_STATION

        val isInterchangeWords = listOf(
            "interchange", "line 1", "line 2", "line one", "line two",
            "purple line", "aqua line", "change here", "transfer", "इंटरचेंज"
        ).any { lowerText.contains(it) }
        if (isInterchangeWords) return AnnouncementCategory.INTERCHANGE

        val isDelayWords = listOf(
            "delay", "delayed", "late", "disruption", "stopped", "holding",
            "rescheduled", "minutes late", "technical", "crowd", "उशिरा", "देरी"
        ).any { lowerText.contains(it) }
        if (isDelayWords) return AnnouncementCategory.DELAY_OR_DISRUPTION

        val isSafetyWords = listOf(
            "mind the gap", "gap", "yellow line", "stand behind", "stand clear",
            "do not lean", "don't lean", "closing doors", "doors are closing",
            "safety", "caution", "warning", "emergency", "handrail", "belongings",
            "unattended", "do not", "don't", "keep clear", "stay back",
            "पिवळ्या", "पीली", "अंतराकडे", "दूरी का ध्यान"
        ).any { lowerText.contains(it) }
        if (isSafetyWords) return AnnouncementCategory.SAFETY

        val isArrivalWords = listOf(
            "arriving", "approaching", "now arriving", "now at", "we have arrived",
            "येत आहे", "आ रहा है", "पहुंच रही है"
        ).any { lowerText.contains(it) }
        if (isArrivalWords) return AnnouncementCategory.ARRIVAL

        val isNextStationWords = listOf(
            "next station", "next stop", "upcoming station", "पुढील स्थानक", "अगला स्टेशन"
        ).any { lowerText.contains(it) }
        if (isNextStationWords || (matchedStation != null && doorSide != null)) {
            return AnnouncementCategory.NEXT_STATION
        }

        if (doorSide != null || lowerText.contains("door") || lowerText.contains("दरवाजे")) {
            return AnnouncementCategory.DOOR_SIDE
        }

        if (matchedStation != null) {
            return AnnouncementCategory.NEXT_STATION
        }

        return AnnouncementCategory.OTHER
    }

    /**
     * Composes a crisp translation in the user's chosen language for dynamically detected
     * live announcements & instructions.
     */
    private fun composeDynamicTranslation(
        rawTranscript: String,
        category: AnnouncementCategory,
        station: MetroStation?,
        doorSide: DoorSide?,
        targetLanguage: OutputLanguage
    ): String {
        val stationDisplay = station?.let {
            when (targetLanguage) {
                OutputLanguage.MARATHI -> it.nameMarathi
                OutputLanguage.HINDI -> it.nameHindi
                else -> it.name
            }
        }

        val doorPhrase = doorSide?.let { side -> localizeDoorPhrase(side, targetLanguage) }

        return when (category) {
            AnnouncementCategory.NEXT_STATION -> {
                if (stationDisplay != null) {
                    val base = when (targetLanguage) {
                        OutputLanguage.ENGLISH -> "Next station is $stationDisplay."
                        OutputLanguage.HINDI -> "अगला स्टेशन $stationDisplay है।"
                        OutputLanguage.MARATHI -> "पुढील स्थानक $stationDisplay आहे."
                        OutputLanguage.TAMIL -> "அடுத்த நிலையம் $stationDisplay."
                        OutputLanguage.TELUGU -> "తదుపరి స్టేషన్ $stationDisplay."
                        OutputLanguage.BENGALI -> "পরবর্তী স্টেশন $stationDisplay।"
                        OutputLanguage.GUJARATI -> "આગળનું સ્ટેશન $stationDisplay છે."
                        OutputLanguage.KANNADA -> "ಮುಂದಿನ ನಿಲ್ದಾಣ $stationDisplay."
                    }
                    if (doorPhrase != null) "$base $doorPhrase" else base
                } else {
                    rawTranscript
                }
            }

            AnnouncementCategory.ARRIVAL -> {
                if (stationDisplay != null) {
                    val base = when (targetLanguage) {
                        OutputLanguage.ENGLISH -> "Arriving at $stationDisplay."
                        OutputLanguage.HINDI -> "$stationDisplay स्टेशन आ रहा है।"
                        OutputLanguage.MARATHI -> "$stationDisplay स्थानक येत आहे."
                        OutputLanguage.TAMIL -> "$stationDisplay நிலையம் வருகிறது."
                        OutputLanguage.TELUGU -> "$stationDisplay స్టేషన్ వస్తోంది."
                        OutputLanguage.BENGALI -> "$stationDisplay স্টেশন আসছে।"
                        OutputLanguage.GUJARATI -> "$stationDisplay સ્ટેશન આવી રહ્યું છે."
                        OutputLanguage.KANNADA -> "$stationDisplay ನಿಲ್ದಾಣ ಬರುತ್ತಿದೆ."
                    }
                    if (doorPhrase != null) "$base $doorPhrase" else base
                } else {
                    rawTranscript
                }
            }

            AnnouncementCategory.DOOR_SIDE -> doorPhrase ?: rawTranscript

            AnnouncementCategory.INTERCHANGE -> {
                val base = translateScenario("interchange_district_court", targetLanguage, TravelDirection.TOWARDS_DISTRICT_COURT)
                if (stationDisplay != null && station?.name != "District Court") {
                    "$stationDisplay — $rawTranscript"
                } else {
                    base
                }
            }

            AnnouncementCategory.TERMINAL_STATION -> {
                val termName = stationDisplay ?: "Terminal"
                when (targetLanguage) {
                    OutputLanguage.ENGLISH -> "$termName is the terminal station. End of the line, please exit the train."
                    OutputLanguage.HINDI -> "$termName अंतिम स्टेशन है। लाइन समाप्त होती है, कृपया ट्रेन से उतरें।"
                    OutputLanguage.MARATHI -> "$termName हे अंतिम स्थानक आहे. कृपया सर्व प्रवाशांनी ट्रेनमधून उतरावे."
                    OutputLanguage.TAMIL -> "$termName இறுதி நிலையம். தயவுசெய்து ரயிலில் இருந்து இறங்கவும்."
                    OutputLanguage.TELUGU -> "$termName చివరి స్టేషన్. దయచేసి రైలు నుండి దిగండి."
                    OutputLanguage.BENGALI -> "$termName শেষ স্টেশন। অনুগ্রহ করে ট্রেন থেকে নেমে পড়ুন।"
                    OutputLanguage.GUJARATI -> "$termName અંતિમ સ્ટેશન છે. કૃપા કરીને ટ્રેનમાંથી ઉતરી જાઓ."
                    OutputLanguage.KANNADA -> "$termName ಕೊನೆಯ ನಿಲ್ದಾಣವಾಗಿದೆ. ದಯವಿಟ್ಟು ರೈಲಿನಿಂದ ಇಳಿಯಿರಿ."
                }
            }

            AnnouncementCategory.SAFETY -> {
                val lower = rawTranscript.lowercase()
                if (lower.contains("gap") || lower.contains("yellow line") || lower.contains("पिवळ्या") || lower.contains("पीली")) {
                    translateScenario("safety_gap", targetLanguage, TravelDirection.TOWARDS_DISTRICT_COURT)
                } else if (lower.contains("closing") || lower.contains("clear")) {
                    when (targetLanguage) {
                        OutputLanguage.ENGLISH -> "Doors are closing. Please stand clear of the doors."
                        OutputLanguage.HINDI -> "दरवाजे बंद हो रहे हैं। कृपया दरवाजों से दूर खड़े रहें।"
                        OutputLanguage.MARATHI -> "दरवाजे बंद होत आहेत. कृपया दरवाजांपासून दूर उभे राहा."
                        OutputLanguage.TAMIL -> "கதவுகள் மூடுகின்றன. தயவுசெய்து கதவுகளிலிருந்து விலகி நிற்கவும்."
                        OutputLanguage.TELUGU -> "తలుపులు మూసుకుంటున్నాయి. దయచేసి తలుపులకు దూరంగా నిలబడండి."
                        OutputLanguage.BENGALI -> "দরজা বন্ধ হচ্ছে। অনুগ্রহ করে দরজা থেকে সরে দাঁড়ান।"
                        OutputLanguage.GUJARATI -> "દરવાજા બંધ થઈ રહ્યા છે. કૃપા કરીને દરવાજાથી દૂર ઊભા રહો."
                        OutputLanguage.KANNADA -> "ಬಾಗಿಲುಗಳು ಮುಚ್ಚುತ್ತಿವೆ. ದಯವಿಟ್ಟು ಬಾಗಿಲುಗಳಿಂದ ದೂರ ನಿಲ್ಲಿ."
                    }
                } else {
                    rawTranscript
                }
            }

            AnnouncementCategory.DELAY_OR_DISRUPTION -> {
                val minutes = Regex("(\\d+)\\s*(min|minute|minutes|मिनट|मिनिटे)").find(rawTranscript.lowercase())?.groupValues?.getOrNull(1)
                if (minutes != null) {
                    when (targetLanguage) {
                        OutputLanguage.ENGLISH -> "Pink Line train is delayed by about $minutes minutes. Thank you for your patience."
                        OutputLanguage.HINDI -> "पिंक लाइन ट्रेन लगभग $minutes मिनट की देरी से चल रही है। आपके धैर्य के लिए धन्यवाद।"
                        OutputLanguage.MARATHI -> "पिंक लाईन मेट्रो सुमारे $minutes मिनिटे उशिराने धावत आहे. आपल्या सहकार्याबद्दल धन्यवाद."
                        OutputLanguage.TAMIL -> "பிங்க் லைன் மெட்ரோ சுமார் $minutes நிமிடங்கள் தாமதமாக இயங்குகிறது."
                        OutputLanguage.TELUGU -> "పింక్ లైన్ మెட்ரோ సుమారు $minutes నిమిషాలు ఆలస్యంగా నడుస్తోంది."
                        OutputLanguage.BENGALI -> "পিঙ্ক লাইন মেট্রো প্রায় $minutes মিনিট দেরিতে চলছে।"
                        OutputLanguage.GUJARATI -> "પિંક લાઇન મેટ્રો આશરે $minutes મિનિટ મોડી ચાલી રહી છે."
                        OutputLanguage.KANNADA -> "ಪಿಂಕ್ ಲೈನ್ ಮೆಟ್ರೋ ಸುಮಾರು $minutes ನಿಮಿಷ ತಡವಾಗಿ ಸಂಚರಿಸುತ್ತಿದೆ."
                    }
                } else {
                    rawTranscript
                }
            }

            AnnouncementCategory.OTHER -> rawTranscript
        }
    }

    private fun localizeDoorPhrase(doorSide: DoorSide, language: OutputLanguage): String =
        if (doorSide == DoorSide.RIGHT) {
            when (language) {
                OutputLanguage.ENGLISH -> "Doors will open on the right side."
                OutputLanguage.HINDI -> "दरवाजे दाईं ओर खुलेंगे।"
                OutputLanguage.MARATHI -> "दरवाजे उजव्या बाजूला उघडतील."
                OutputLanguage.TAMIL -> "கதவுகள் வலதுபுறம் திறக்கும்."
                OutputLanguage.TELUGU -> "తలుపులు కుడి వైపు తెరుచుకుంటాయి."
                OutputLanguage.BENGALI -> "দরজা ডান দিকে খুলবে।"
                OutputLanguage.GUJARATI -> "દરવાજા જમણી બાજુ ખુલશે."
                OutputLanguage.KANNADA -> "ಬಾಗಿಲುಗಳು ಬಲಭಾಗದಲ್ಲಿ ತೆರೆಯುತ್ತವೆ."
            }
        } else {
            when (language) {
                OutputLanguage.ENGLISH -> "Doors will open on the left side."
                OutputLanguage.HINDI -> "दरवाजे बाईं ओर खुलेंगे।"
                OutputLanguage.MARATHI -> "दरवाजे डाव्या बाजूला उघडतील."
                OutputLanguage.TAMIL -> "கதவுகள் இடதுபுறம் திறக்கும்."
                OutputLanguage.TELUGU -> "తలుపులు ఎడమ వైపు తెరుచుకుంటాయి."
                OutputLanguage.BENGALI -> "দরজা বাম দিকে খুলবে।"
                OutputLanguage.GUJARATI -> "દરવાજા ડાબી બાજુ ખુલશે."
                OutputLanguage.KANNADA -> "ಬಾಗಿಲುಗಳು ಎಡಭಾಗದಲ್ಲಿ ತೆರೆಯುತ್ತವೆ."
            }
        }

    private fun matchKnownScenario(
        category: AnnouncementCategory,
        stationMentioned: String?,
        doorSide: DoorSide?,
        originalText: String
    ): String? = when {
        stationMentioned == "Balewadi Stadium" && doorSide == DoorSide.RIGHT &&
            category == AnnouncementCategory.NEXT_STATION -> "next_balewadi_right"
        stationMentioned == "Wakad Chowk" && doorSide == DoorSide.LEFT &&
            category == AnnouncementCategory.NEXT_STATION -> "next_wakad_left"
        stationMentioned == "District Court" && category == AnnouncementCategory.INTERCHANGE -> "interchange_district_court"
        stationMentioned == "District Court" && category == AnnouncementCategory.TERMINAL_STATION -> "terminal_district_court"
        stationMentioned == "Maan" && category == AnnouncementCategory.TERMINAL_STATION -> "terminal_maan"
        category == AnnouncementCategory.SAFETY &&
            (originalText.contains("gap", true) || originalText.contains("पिवळ्या") || originalText.contains("पीली")) -> "safety_gap"
        category == AnnouncementCategory.DELAY_OR_DISRUPTION &&
            originalText.contains("4") -> "delay_hinjewadi"
        else -> null
    }

    private fun buildLiveSamplePool(direction: TravelDirection): List<DemoAnnouncementCue> {
        val nextStation = if (direction == TravelDirection.TOWARDS_DISTRICT_COURT) {
            "Balewadi Stadium"
        } else {
            "Wakad Chowk"
        }
        val nextScenario = if (direction == TravelDirection.TOWARDS_DISTRICT_COURT) {
            "next_balewadi_right"
        } else {
            "next_wakad_left"
        }
        val terminalStation = direction.terminalName
        val terminalScenario = if (direction == TravelDirection.TOWARDS_DISTRICT_COURT) {
            "terminal_district_court"
        } else {
            "terminal_maan"
        }

        return listOf(
            DemoAnnouncementCue(
                scenarioKey = nextScenario,
                detectedLanguage = "Marathi",
                originalText = if (nextStation == "Balewadi Stadium") {
                    "पुढील स्थानक बालेवाडी स्टेडियम आहे. दरवाजे उजव्या बाजूला उघडतील."
                } else {
                    "पुढील स्थानक वाकड चौक आहे. दरवाजे डाव्या बाजूला उघडतील."
                },
                category = AnnouncementCategory.NEXT_STATION,
                stationMentioned = nextStation,
                doorSide = if (nextStation == "Balewadi Stadium") DoorSide.RIGHT else DoorSide.LEFT,
                urgency = AnnouncementUrgency.NORMAL
            ),
            DemoAnnouncementCue(
                scenarioKey = "safety_gap",
                detectedLanguage = "Hindi",
                originalText = "कृपया प्लेटफॉर्म और ट्रेन के बीच की दूरी का ध्यान रखें और पीली रेखा के पीछे खड़े रहें।",
                category = AnnouncementCategory.SAFETY,
                stationMentioned = null,
                doorSide = null,
                urgency = AnnouncementUrgency.IMPORTANT
            ),
            DemoAnnouncementCue(
                scenarioKey = terminalScenario,
                detectedLanguage = "English",
                originalText = if (terminalStation == "District Court") {
                    "Arriving at District Court. Interchange here for Metro Lines 1 and 2. This train terminates here, please exit the train."
                } else {
                    "Arriving at Maan terminal station. End of the line, please exit the train and check your belongings."
                },
                category = AnnouncementCategory.TERMINAL_STATION,
                stationMentioned = terminalStation,
                doorSide = DoorSide.LEFT,
                urgency = AnnouncementUrgency.IMPORTANT
            )
        )
    }

    companion object {
        private val PA_INSTRUCTION_KEYWORDS = listOf(
            "station", "next stop", "next", "arriving", "approaching", "door", "doors",
            "platform", "gap", "yellow line", "stand behind", "stand clear", "lean",
            "safety", "delay", "delayed", "late", "disruption", "minutes", "interchange",
            "line 1", "line 2", "line one", "line two", "purple", "aqua", "pink line",
            "metro", "train", "puneri", "terminal", "terminates", "exit", "belongings",
            "attention", "passengers", "please", "caution", "warning", "emergency",
            "do not", "don't", "keep clear", "handrail", "escalator", "lift", "ticket",
            "coach", "ladies", "boarding", "alighting", "announcement", "instruction",
            "पुढील", "स्थानक", "दरवाजे", "फलाट", "कृपया", "पिवळ्या", "अंतिम", "उशिरा",
            "अगला", "स्टेशन", "प्लेटफॉर्म", "पीली", "इंटरचेंज", "देरी", "यात्री", "ट्रेन"
        )

        fun buildDemoSequence(direction: TravelDirection): List<DemoAnnouncementCue> {
            val isTowardsDistrictCourt = direction == TravelDirection.TOWARDS_DISTRICT_COURT
            val primaryStation = if (isTowardsDistrictCourt) "Balewadi Stadium" else "Wakad Chowk"
            val primaryKey = if (isTowardsDistrictCourt) "next_balewadi_right" else "next_wakad_left"
            val primaryDoor = if (isTowardsDistrictCourt) DoorSide.RIGHT else DoorSide.LEFT
            val terminalStation = direction.terminalName
            val terminalKey = if (isTowardsDistrictCourt) "terminal_district_court" else "terminal_maan"

            return listOf(
                DemoAnnouncementCue(
                    scenarioKey = primaryKey,
                    detectedLanguage = "Marathi",
                    originalText = if (isTowardsDistrictCourt) {
                        "पुढील स्थानक बालेवाडी स्टेडियम आहे. दरवाजे उजव्या बाजूला उघडतील."
                    } else {
                        "पुढील स्थानक वाकड चौक आहे. दरवाजे डाव्या बाजूला उघडतील."
                    },
                    category = AnnouncementCategory.NEXT_STATION,
                    stationMentioned = primaryStation,
                    doorSide = primaryDoor,
                    urgency = AnnouncementUrgency.NORMAL
                ),
                DemoAnnouncementCue(
                    scenarioKey = primaryKey,
                    detectedLanguage = "Hindi",
                    originalText = if (isTowardsDistrictCourt) {
                        "अगला स्टेशन बालेवाडी स्टेडियम है। दरवाजे दाईं ओर खुलेंगे।"
                    } else {
                        "अगला स्टेशन वाकड चौक है। दरवाजे बाईं ओर खुलेंगे।"
                    },
                    category = AnnouncementCategory.NEXT_STATION,
                    stationMentioned = primaryStation,
                    doorSide = primaryDoor,
                    urgency = AnnouncementUrgency.NORMAL
                ),
                DemoAnnouncementCue(
                    scenarioKey = primaryKey,
                    detectedLanguage = "English",
                    originalText = if (isTowardsDistrictCourt) {
                        "Next station is Balewadi Stadium. Doors will open on the right side."
                    } else {
                        "Next station is Wakad Chowk. Doors will open on the left side."
                    },
                    category = AnnouncementCategory.NEXT_STATION,
                    stationMentioned = primaryStation,
                    doorSide = primaryDoor,
                    urgency = AnnouncementUrgency.NORMAL
                ),
                DemoAnnouncementCue(
                    scenarioKey = "safety_gap",
                    detectedLanguage = "Marathi",
                    originalText = "कृपया फलाट आणि ट्रेनमधील अंतराकडे लक्ष द्या. पिवळ्या रेषेमागे उभे राहा आणि दारांना टेकू नका.",
                    category = AnnouncementCategory.SAFETY,
                    stationMentioned = null,
                    doorSide = null,
                    urgency = AnnouncementUrgency.IMPORTANT
                ),
                DemoAnnouncementCue(
                    scenarioKey = "delay_hinjewadi",
                    detectedLanguage = "Hindi",
                    originalText = "हिंजवडी क्षेत्र में अधिक भीड़ के कारण पिंक लाइन ट्रेन लगभग 4 मिनट की देरी से चल रही है। असुविधा के लिए खेद है।",
                    category = AnnouncementCategory.DELAY_OR_DISRUPTION,
                    stationMentioned = "Hinjewadi",
                    doorSide = null,
                    urgency = AnnouncementUrgency.IMPORTANT
                ),
                DemoAnnouncementCue(
                    scenarioKey = "interchange_district_court",
                    detectedLanguage = "English",
                    originalText = "Approaching District Court. Doors will open on the left side. Interchange here for Pune Metro Lines 1 and 2.",
                    category = AnnouncementCategory.INTERCHANGE,
                    stationMentioned = "District Court",
                    doorSide = DoorSide.LEFT,
                    urgency = AnnouncementUrgency.IMPORTANT
                ),
                DemoAnnouncementCue(
                    scenarioKey = terminalKey,
                    detectedLanguage = "Marathi",
                    originalText = if (isTowardsDistrictCourt) {
                        "जिल्हा न्यायालय हे या ट्रेनचे अंतिम स्थानक आहे. कृपया सर्व प्रवाशांनी ट्रेनमधून उतरावे."
                    } else {
                        "मान हे या ट्रेनचे अंतिम स्थानक आहे. कृपया सर्व प्रवाशांनी ट्रेनमधून उतरावे आणि आपले सामान तपासून घ्यावे."
                    },
                    category = AnnouncementCategory.TERMINAL_STATION,
                    stationMentioned = terminalStation,
                    doorSide = DoorSide.LEFT,
                    urgency = AnnouncementUrgency.IMPORTANT
                )
            )
        }

        fun translateScenario(
            scenarioKey: String,
            language: OutputLanguage,
            direction: TravelDirection
        ): String = when (scenarioKey) {
            "next_balewadi_right" -> when (language) {
                OutputLanguage.ENGLISH -> "Next station is Balewadi Stadium. Doors will open on the right side."
                OutputLanguage.HINDI -> "अगला स्टेशन बालेवाडी स्टेडियम है। दरवाजे दाईं ओर खुलेंगे।"
                OutputLanguage.MARATHI -> "पुढील स्थानक बालेवाडी स्टेडियम आहे. दरवाजे उजव्या बाजूला उघडतील."
                OutputLanguage.TAMIL -> "அடுத்த நிலையம் பாலேவாடி ஸ்டேடியம். கதவுகள் வலதுபுறம் திறக்கும்."
                OutputLanguage.TELUGU -> "తదుపరి స్టేషన్ బాలేవాడి స్టేడియం. తలుపులు కుడి వైపు తెరుచుకుంటాయి."
                OutputLanguage.BENGALI -> "পরবর্তী স্টেশন বালেওয়াড়ি স্টেডিয়াম। দরজা ডান দিকে খুলবে।"
                OutputLanguage.GUJARATI -> "આગળનું સ્ટેશન બાલેવાડી સ્ટેડિયમ છે. દરવાજા જમણી બાજુ ખુલશે."
                OutputLanguage.KANNADA -> "ಮುಂದಿನ ನಿಲ್ದಾಣ ಬಾಲೆವಾಡಿ ಸ್ಟೇಡಿಯಂ. ಬಾಗಿಲುಗಳು ಬಲಭಾಗದಲ್ಲಿ ತೆರೆಯುತ್ತವೆ."
            }

            "next_wakad_left" -> when (language) {
                OutputLanguage.ENGLISH -> "Next station is Wakad Chowk. Doors will open on the left side."
                OutputLanguage.HINDI -> "अगला स्टेशन वाकड चौक है। दरवाजे बाईं ओर खुलेंगे।"
                OutputLanguage.MARATHI -> "पुढील स्थानक वाकड चौक आहे. दरवाजे डाव्या बाजूला उघडतील."
                OutputLanguage.TAMIL -> "அடுத்த நிலையம் வாகட் சௌக். கதவுகள் இடதுபுறம் திறக்கும்."
                OutputLanguage.TELUGU -> "తదుపరి స్టేషన్ వాకడ్ చౌక్. తలుపులు ఎడమ వైపు తెరుచుకుంటాయి."
                OutputLanguage.BENGALI -> "পরবর্তী স্টেশন ওয়াকড চক। দরজা বাম দিকে খুলবে।"
                OutputLanguage.GUJARATI -> "આગળનું સ્ટેશન વાકડ ચોક છે. દરવાજા ડાબી બાજુ ખુલશે."
                OutputLanguage.KANNADA -> "ಮುಂದಿನ ನಿಲ್ದಾಣ ವಾಕಡ್ ಚೌಕ್. ಬಾಗಿಲುಗಳು ಎಡಭಾಗದಲ್ಲಿ ತೆರೆಯುತ್ತವೆ."
            }

            "safety_gap" -> when (language) {
                OutputLanguage.ENGLISH -> "Please mind the gap between the train and the platform. Stand behind the yellow line and do not lean on the doors."
                OutputLanguage.HINDI -> "कृपया ट्रेन और प्लेटफॉर्म के बीच की दूरी का ध्यान रखें। पीली रेखा के पीछे खड़े रहें और दरवाजों के सहारे न खड़े हों।"
                OutputLanguage.MARATHI -> "कृपया ट्रेन आणि फलाट यांमधील अंतराकडे लक्ष द्या. पिवळ्या रेषेमागे उभे राहा आणि दरवाजांना टेकू नका."
                OutputLanguage.TAMIL -> "ரயில் மற்றும் நடைமேடை இடையிலான இடைவெளியை கவனிக்கவும். மஞ்சள் கோட்டிற்குப் பின்னால் நிற்கவும்."
                OutputLanguage.TELUGU -> "దయచేసి రైలు మరియు ప్లాట్‌ఫారమ్ మధ్య ఖాళీని గమనించండి. పసుపు గీత వెనుక నిలబడండి."
                OutputLanguage.BENGALI -> "অনুগ্রহ করে ট্রেন ও প্ল্যাটফর্মের মাঝে ফাঁকা জায়গা খেয়াল রাখুন। হলুদ দাগের পেছনে দাঁড়ান।"
                OutputLanguage.GUJARATI -> "કૃપા કરીને ટ્રેન અને પ્લેટફોર્મ વચ્ચેના અંતરનું ધ્યાન રાખો. પીળી રેખા પાછળ ઊભા રહો."
                OutputLanguage.KANNADA -> "ದಯವಿಟ್ಟು ರೈಲು ಮತ್ತು ಪ್ಲಾಟ್‌ఫార್ಮ್ ನಡುವಿನ ಅಂತರವನ್ನು ಗಮನಿಸಿ. ಹಳದಿ ಗೆರೆಯ ಹಿಂದೆ ನಿಲ್ಲಿ."
            }

            "delay_hinjewadi" -> when (language) {
                OutputLanguage.ENGLISH -> "Pink Line service is experiencing a 4-minute delay due to peak commuter rush near Hinjewadi. Thank you for your patience."
                OutputLanguage.HINDI -> "हिंजवडी के पास भीड़ के कारण पिंक लाइन ट्रेन लगभग 4 मिनट की देरी से चल रही है। आपके धैर्य के लिए धन्यवाद।"
                OutputLanguage.MARATHI -> "हिंजवडी परिसरातील गर्दीमुळे पिंक लाईन मेट्रो सुमारे ४ मिनिटे उशिराने धावत आहे. आपल्या सहकार्याबद्दल धन्यवाद."
                OutputLanguage.TAMIL -> "ஹிஞ்சேவாடி பகுதியில் பயணிகள் நெரிசல் காரணமாக பிங்க் லைன் மெட்ரோ 4 நிமிடங்கள் தாமதமாக இயங்குகிறது."
                OutputLanguage.TELUGU -> "హింజేవాడి వద్ద రద్దీ కారణంగా పింక్ లైన్ మెட்్రో 4 నిమిషాలు ఆలస్యంగా నడుస్తోంది. మీ సహనానికి ధన్యవాదాలు."
                OutputLanguage.BENGALI -> "হিঞ্জেওয়াড়ি এলাকায় ভিড়ের কারণে পিঙ্ক লাইন মেট্রো প্রায় ৪ মিনিট দেরিতে চলছে। ধৈর্য ধরার জন্য ধন্যবাদ।"
                OutputLanguage.GUJARATI -> "હિંજેવાડી પાસે ભીડને કારણે પિંક લાઇન મેટ્રો આશરે 4 મિનિટ મોડી ચાલી રહી છે. આપના સહકાર બદલ આભાર."
                OutputLanguage.KANNADA -> "ಹಿಂಜೆವಾಡಿ ಬಳಿ ದಟ್ಟಣೆಯಿಂದಾಗಿ ಪಿಂಕ್ ಲೈನ್ ಮೆಟ್ರೋ ಸುಮಾರು 4 ನಿಮಿಷ ತಡವಾಗಿ ಸಂಚರಿಸುತ್ತಿದೆ."
            }

            "interchange_district_court" -> when (language) {
                OutputLanguage.ENGLISH -> "Approaching District Court. Doors will open on the left side. Interchange here for Metro Lines 1 and 2."
                OutputLanguage.HINDI -> "जिला न्यायालय स्टेशन आ रहा है। दरवाजे बाईं ओर खुलेंगे। यहाँ से मेट्रो लाइन 1 और 2 के लिए इंटरचेंज उपलब्ध है।"
                OutputLanguage.MARATHI -> "जिल्हा न्यायालय स्थानक येत आहे. दरवाजे डाव्या बाजूला उघडतील. मेट्रो लाईन १ आणि २ साठी येथे इंटरचेंज आहे."
                OutputLanguage.TAMIL -> "மாவட்ட நீதிமன்ற நிலையம் வருகிறது. கதவுகள் இடதுபுறம் திறக்கும். மெட்ரோ பாதை 1 மற்றும் 2-க்கு இங்கு மாறவும்."
                OutputLanguage.TELUGU -> "జిల్లా కోర్టు స్టేషన్ వస్తోంది. తలుపులు ఎడమ వైపు తెరుచుకుంటాయి. మెట్రో లైన్లు 1 మరియు 2 కోసం ఇక్కడ మారండి."
                OutputLanguage.BENGALI -> "ডিস্ট্রিক্ট কোর্ট স্টেশন আসছে। দরজা বাম দিকে খুলবে। মেট্রো লাইন ১ ও ২-এর জন্য এখানে পরিবর্তন করুন।"
                OutputLanguage.GUJARATI -> "ડિસ્ટ્રિક્ટ કોર્ટ સ્ટેશન આવી રહ્યું છે. દરવાજા ડાબી બાજુ ખુલશે. મેટ્રો લાઇન 1 અને 2 માટે અહીં ઇન્ટરચેન્જ છે."
                OutputLanguage.KANNADA -> "ಜಿಲ್ಲಾ ನ್ಯಾಯಾಲಯ ನಿಲ್ದಾಣ ಬರುತ್ತಿದೆ. ಬಾಗಿಲುಗಳು ಎಡಭಾಗದಲ್ಲಿ ತೆರೆಯುತ್ತವೆ. ಮೆಟ್ರೋ ಲೈನ್ 1 ಮತ್ತು 2 ಕ್ಕೆ ಇಲ್ಲಿ ಬದಲಾಯಿಸಿ."
            }

            "terminal_district_court" -> when (language) {
                OutputLanguage.ENGLISH -> "District Court is the terminal station. End of the line, please exit the train and check your belongings."
                OutputLanguage.HINDI -> "जिला न्यायालय अंतिम स्टेशन है। लाइन समाप्त होती है, कृपया ट्रेन से उतरें और अपना सामान जांच लें।"
                OutputLanguage.MARATHI -> "जिल्हा न्यायालय हे अंतिम स्थानक आहे. कृपया सर्व प्रवाशांनी ट्रेनमधून उतरावे आणि आपले सामान तपासून घ्यावे."
                OutputLanguage.TAMIL -> "மாவட்ட நீதிமன்றம் இறுதி நிலையம். பாதை முடிவடைகிறது, தயவுசெய்து ரயிலில் இருந்து இறங்கவும்."
                OutputLanguage.TELUGU -> "జిల్లా కోర్టు చివరి స్టేషన్. దయచేసి రైలు నుండి దిగి మీ వస్తువులను తనిఖీ చేసుకోండి."
                OutputLanguage.BENGALI -> "ডিস্ট্রিক্ট কোর্ট এই লাইনের শেষ স্টেশন। অনুগ্রহ করে ট্রেন থেকে নেমে পড়ুন।"
                OutputLanguage.GUJARATI -> "ડિસ્ટ્રિક્ટ કોર્ટ અંતિમ સ્ટેશન છે. કૃપા કરીને ટ્રેનમાંથી ઉતરી જાઓ અને તમારો સામાન તપાસી લો."
                OutputLanguage.KANNADA -> "ಜಿಲ್ಲಾ ನ್ಯಾಯಾಲಯ ಕೊನೆಯ ನಿಲ್ದಾಣವಾಗಿದೆ. ದಯವಿಟ್ಟು ರೈಲಿನಿಂದ ಇಳಿದು ನಿಮ್ಮ ವಸ್ತುಗಳನ್ನು ಪರಿಶೀಲಿಸಿ."
            }

            else -> when (language) {
                OutputLanguage.ENGLISH -> "Maan (Hinjewadi) is the terminal station. End of the line, please exit the train and check your belongings."
                OutputLanguage.HINDI -> "मान (हिंजवडी) अंतिम स्टेशन है। लाइन समाप्त होती है, कृपया ट्रेन से उतरें और अपना सामान जांच लें।"
                OutputLanguage.MARATHI -> "मान (हिंजवडी) हे अंतिम स्थानक आहे. कृपया सर्व प्रवाशांनी ट्रेनमधून उतरावे आणि आपले सामान तपासून घ्यावे."
                OutputLanguage.TAMIL -> "மான் (ஹிஞ்சேவாடி) இறுதி நிலையம். பாதை முடிவடைகிறது, தயவுசெய்து ரயிலில் இருந்து இறங்கவும்."
                OutputLanguage.TELUGU -> "మాన్ (హింజేవాడి) చివరి స్టేషన్. దయచేసి రైలు నుండి దిగి మీ వస్తువులను తనిఖీ చేసుకోండి."
                OutputLanguage.BENGALI -> "মান (হিঞ্জেওয়াড়ি) এই লাইনের শেষ স্টেশন। অনুগ্রহ করে ট্রেন থেকে নেমে পড়ুন।"
                OutputLanguage.GUJARATI -> "માન (હિંજેવાડી) અંતિમ સ્ટેશન છે. કૃપા કરીને ટ્રેનમાંથી ઉતરી જાઓ અને તમારો સામાન તપાસી લો."
                OutputLanguage.KANNADA -> "ಮಾನ್ (ಹಿಂಜೆವಾಡಿ) ಕೊನೆಯ ನಿಲ್ದಾಣವಾಗಿದೆ. ದಯವಿಟ್ಟು ರೈಲಿನಿಂದ ಇಳಿಯಿರಿ."
            }
        }
    }
}
