package com.example.data

import androidx.compose.runtime.Immutable
import java.util.Locale

/**
 * Supported output languages for Pink Line Live announcement translation and read-aloud.
 */
enum class OutputLanguage(
    val code: String,
    val nativeLabel: String,
    val englishName: String,
    val localeTag: String
) {
    ENGLISH("en", "English", "English", "en-IN"),
    HINDI("hi", "हिन्दी", "Hindi", "hi-IN"),
    MARATHI("mr", "मराठी", "Marathi", "mr-IN"),
    TAMIL("ta", "தமிழ்", "Tamil", "ta-IN"),
    TELUGU("te", "తెలుగు", "Telugu", "te-IN"),
    BENGALI("bn", "বাংলা", "Bengali", "bn-IN"),
    GUJARATI("gu", "ગુજરાતી", "Gujarati", "gu-IN"),
    KANNADA("kn", "ಕನ್ನಡ", "Kannada", "kn-IN");

    fun toLocale(): Locale = Locale.forLanguageTag(localeTag)

    companion object {
        fun fromCode(code: String?): OutputLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

/**
 * Direction of travel along Pune Metro Line 3 (Pink Line).
 */
enum class TravelDirection(
    val label: String,
    val terminalName: String,
    val shortLabel: String
) {
    TOWARDS_DISTRICT_COURT(
        label = "Towards District Court",
        terminalName = "District Court",
        shortLabel = "District Court"
    ),
    TOWARDS_MAAN(
        label = "Towards Maan",
        terminalName = "Maan",
        shortLabel = "Maan (Hinjewadi)"
    );

    companion object {
        fun fromName(name: String?): TravelDirection =
            entries.firstOrNull { it.name == name } ?: TOWARDS_DISTRICT_COURT
    }
}

/**
 * Announcement category matching the structured JSON schema contract.
 */
enum class AnnouncementCategory(
    val schemaValue: String,
    val displayLabel: String
) {
    NEXT_STATION("next_station", "Next Station"),
    ARRIVAL("arrival", "Arriving Now"),
    DOOR_SIDE("door_side", "Door Side"),
    SAFETY("safety", "Safety Alert"),
    DELAY_OR_DISRUPTION("delay_or_disruption", "Service Update"),
    INTERCHANGE("interchange", "Interchange"),
    TERMINAL_STATION("terminal_station", "Terminal Station"),
    OTHER("other", "Announcement");

    val isAlertCategory: Boolean
        get() = this == SAFETY || this == DELAY_OR_DISRUPTION

    companion object {
        fun fromSchemaValue(value: String?): AnnouncementCategory =
            entries.firstOrNull { it.schemaValue.equals(value, ignoreCase = true) } ?: OTHER
    }
}

enum class DoorSide(val schemaValue: String, val displayLabel: String) {
    LEFT("left", "Doors open on LEFT"),
    RIGHT("right", "Doors open on RIGHT");

    companion object {
        fun fromSchemaValue(value: String?): DoorSide? =
            entries.firstOrNull { it.schemaValue.equals(value, ignoreCase = true) }
    }
}

enum class AnnouncementUrgency(val schemaValue: String) {
    NORMAL("normal"),
    IMPORTANT("important");

    companion object {
        fun fromSchemaValue(value: String?): AnnouncementUrgency =
            entries.firstOrNull { it.schemaValue.equals(value, ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Structured output schema returned for each analyzed audio chunk or spoken transcript.
 */
@Immutable
data class AnnouncementDetectionResult(
    val isAnnouncement: Boolean,
    val confidence: Double,
    val detectedLanguage: String,
    val originalText: String,
    val translatedText: String,
    val category: AnnouncementCategory,
    val stationMentioned: String?,
    val doorSide: DoorSide?,
    val urgency: AnnouncementUrgency,
    val isPlaceholderSample: Boolean = false
)

/**
 * One original-language transcript captured for an announcement (e.g., Marathi, Hindi, English).
 */
@Immutable
data class OriginalTranscriptVersion(
    val language: String,
    val text: String,
    val timestampMillis: Long
)

/**
 * A single announcement card displayed in the live feed. Back-to-back Marathi/Hindi/English
 * repetitions of the same announcement merge into one card with all versions under [originalVersions].
 */
@Immutable
data class AnnouncementCardItem(
    val id: String,
    val timestampMillis: Long,
    val category: AnnouncementCategory,
    val translatedText: String,
    val targetLanguage: OutputLanguage,
    val originalVersions: List<OriginalTranscriptVersion>,
    val stationMentioned: String?,
    val doorSide: DoorSide?,
    val urgency: AnnouncementUrgency,
    val confidence: Double,
    val isDemo: Boolean = false,
    val isPlaceholderSample: Boolean = false,
    val isDistrictCourtInterchange: Boolean = false,
    val isTerminalAnnouncement: Boolean = false
)

/**
 * Pinned top tracker state updated whenever a next_station, arrival, or terminal announcement arrives.
 */
@Immutable
data class NextStationTrackerState(
    val station: MetroStation,
    val doorSide: DoorSide?,
    val category: AnnouncementCategory,
    val updatedAtMillis: Long,
    val isTerminal: Boolean,
    val isInterchange: Boolean
)

/**
 * Accessibility text scale presets.
 */
enum class TextScalePreset(val label: String, val multiplier: Float) {
    STANDARD("A", 1.0f),
    LARGE("A+", 1.2f),
    EXTRA_LARGE("A++", 1.4f);

    fun next(): TextScalePreset = when (this) {
        STANDARD -> LARGE
        LARGE -> EXTRA_LARGE
        EXTRA_LARGE -> STANDARD
    }

    companion object {
        fun fromName(name: String?): TextScalePreset =
            entries.firstOrNull { it.name == name } ?: STANDARD
    }
}

/**
 * Display theme mode options.
 */
enum class ThemePreference(val label: String) {
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromName(name: String?): ThemePreference =
            entries.firstOrNull { it.name == name } ?: LIGHT
    }
}

/**
 * Real-time audio level meter state emitted by the microphone capture or speech listener.
 */
@Immutable
data class AudioMeterState(
    val normalizedLevel: Float = 0f,
    val peakDb: Float = -60f,
    val isVoiceActive: Boolean = false,
    val noiseSuppressionActive: Boolean = false,
    val echoCancellationActive: Boolean = false,
    val autoGainActive: Boolean = false,
    val livePartialCaption: String = ""
)
