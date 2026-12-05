package com.example.ai

import android.util.Log
import com.example.data.AnnouncementCategory
import com.example.data.AnnouncementDetectionResult
import com.example.data.AnnouncementUrgency
import com.example.data.DoorSide
import com.example.data.LINE_INFO
import com.example.data.OriginalTranscriptVersion
import com.example.data.OutputLanguage
import com.example.data.STATIONS
import com.example.data.TravelDirection
import com.example.data.matchOfficialStation
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseGeminiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Live Firebase AI Logic (Gemini) implementation of [AnnouncementAiRepository].
 *
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) as primary model with automatic split-timeout
 * failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`) on transient 429/503/504 or
 * timeout failures, streaming raw structured JSON via `responseSchema`.
 */
class FirebaseGeminiAnnouncementRepository : AnnouncementAiRepository {

    override val isFirebaseConnected: Boolean = true

    private val stationsCatalogBlock: String by lazy {
        STATIONS.joinToString(separator = "\n") { s ->
            val flags = buildList {
                if (!s.isOpen) add("not yet open")
                if (s.isInterchange) add("interchange with Metro Lines 1 and 2")
            }.joinToString(", ")
            val suffix = if (flags.isNotEmpty()) " [$flags]" else ""
            "${s.order}. ${s.name} | Marathi: ${s.nameMarathi} | Hindi: ${s.nameHindi}$suffix"
        }
    }

    private val sharedSystemInstruction: Content by lazy {
        content {
            text(
                """
                You are listening to audio inside a ${LINE_INFO.name} train or station.
                The audio contains loud background noise, passenger conversations, and announcements.
                Identify ONLY official metro announcements from the train or station public-address system,
                which are usually in Marathi, Hindi and English.
                Ignore passenger talk, music, phone calls, vendor calls and all other noise.
                Never transcribe private conversations.
                Station names must be matched to the provided STATIONS list; if a heard name does not clearly
                match one, set stationMentioned to null rather than guessing.
                Do not guess or invent words when audio is unclear.
                If a chunk contains no official announcement, return isAnnouncement: false and nothing else.

                STATIONS (${LINE_INFO.openStations} of ${LINE_INFO.totalStations} currently open):
                $stationsCatalogBlock
                """.trimIndent()
            )
        }
    }

    private val announcementResponseSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "isAnnouncement" to Schema.boolean(
                    description = "True only if an official Pune Metro Line 3 PA announcement or transit instruction is clearly heard"
                ),
                "confidence" to Schema.double(
                    description = "Confidence score from 0.0 to 1.0"
                ),
                "detectedLanguage" to Schema.string(
                    description = "Spoken language of the announcement, e.g. Marathi, Hindi, English"
                ),
                "originalText" to Schema.string(
                    description = "Exact original announcement text in the spoken language"
                ),
                "translatedText" to Schema.string(
                    description = "Clear, natural translation in the user's requested output language"
                ),
                "category" to Schema.enumeration(
                    values = listOf(
                        "next_station",
                        "arrival",
                        "door_side",
                        "safety",
                        "delay_or_disruption",
                        "interchange",
                        "terminal_station",
                        "other"
                    ),
                    description = "Category of the metro announcement"
                ),
                "stationMentioned" to Schema.string(
                    description = "Exact English station name from the STATIONS list, or null if none clearly matches",
                    nullable = true
                ),
                "doorSide" to Schema.string(
                    description = "Either 'left', 'right', or null if door side is not mentioned",
                    nullable = true
                ),
                "urgency" to Schema.enumeration(
                    values = listOf("normal", "important"),
                    description = "Urgency level: 'important' for safety, delays, interchange, or terminal announcements"
                )
            ),
            optionalProperties = listOf("stationMentioned", "doorSide")
        )
    }

    private val translationResponseSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "translatedText" to Schema.string(
                    description = "Accurate, commuter-friendly translation of the metro announcement in the target language"
                )
            )
        )
    }

    private fun createAnalysisModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = announcementResponseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createTranslationModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationResponseSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    // Lazy initialization ensures Firebase.ai is only accessed after App Check is configured
    private val primaryAnalysisModel by lazy {
        createAnalysisModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackAnalysisModel by lazy {
        createAnalysisModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val primaryTranslateModel by lazy {
        createTranslationModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackTranslateModel by lazy {
        createTranslationModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    override fun buildSystemPrompt(
        direction: TravelDirection,
        targetLanguage: OutputLanguage
    ): String = """
        Direction: ${direction.label}
        Output language: ${targetLanguage.englishName} (${targetLanguage.nativeLabel})
        Stations:
        $stationsCatalogBlock
    """.trimIndent()

    override suspend fun analyzeAudioChunk(
        wavBytes: ByteArray,
        targetLanguage: OutputLanguage,
        direction: TravelDirection,
        demoCue: DemoAnnouncementCue?
    ): AnnouncementDetectionResult {
        val prompt = content {
            inlineData(wavBytes, "audio/wav")
            if (demoCue != null) {
                text(
                    """
                    DEMO MODE Pink Line PA announcement audio simulation.
                    Current travel direction: ${direction.label}.
                    Target output language: ${targetLanguage.englishName} (${targetLanguage.nativeLabel}).
                    Simulated PA broadcast heard over the train noise:
                    Language: ${demoCue.detectedLanguage}
                    Broadcast: "${demoCue.originalText}"

                    Analyze this PA announcement, match any station name strictly to the STATIONS list,
                    extract doorSide ('left', 'right', or null), classify category and urgency,
                    and translate translatedText naturally into ${targetLanguage.englishName} (${targetLanguage.nativeLabel}).
                    """.trimIndent()
                )
            } else {
                text(
                    """
                    Analyze this live audio clip captured inside a Pune Metro Line 3 (Pink Line) train or station.
                    Current travel direction: ${direction.label}.
                    Translate any official metro public-address announcement or transit instruction into
                    ${targetLanguage.englishName} (${targetLanguage.nativeLabel}) for translatedText.
                    Match stationMentioned strictly against the STATIONS list (or null if unclear).
                    Return isAnnouncement: false if there is only background noise, silence, music, or private conversation.
                    """.trimIndent()
                )
            }
        }

        val rawJson = streamStructuredJson(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel,
            prompt = prompt
        )
        return parseAnnouncementJson(rawJson)
    }

    override suspend fun analyzeSpokenTranscript(
        transcript: String,
        alternatives: List<String>,
        targetLanguage: OutputLanguage,
        direction: TravelDirection
    ): AnnouncementDetectionResult {
        val altBlock = if (alternatives.isNotEmpty()) {
            "\nAlternative speech hypotheses: ${alternatives.joinToString(" | ")}"
        } else {
            ""
        }

        val prompt = content {
            text(
                """
                Current travel direction: ${direction.label}.
                Target output language: ${targetLanguage.englishName} (${targetLanguage.nativeLabel}).
                Live audio transcript heard inside a Pune Metro Line 3 (Pink Line) train or station:
                "$transcript"$altBlock

                Determine whether this is an official metro PA announcement or transit instruction.
                Ignore private chatter. Match stationMentioned strictly against STATIONS (or null).
                Translate translatedText naturally into ${targetLanguage.englishName} (${targetLanguage.nativeLabel}).
                """.trimIndent()
            )
        }

        val rawJson = streamStructuredJson(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel,
            prompt = prompt
        )
        return parseAnnouncementJson(rawJson)
    }

    override suspend fun translateAnnouncement(
        originalVersions: List<OriginalTranscriptVersion>,
        fallbackText: String,
        targetLanguage: OutputLanguage,
        stationMentioned: String?,
        doorSide: DoorSide?,
        category: AnnouncementCategory
    ): String {
        val sourceBlock = if (originalVersions.isNotEmpty()) {
            originalVersions.joinToString("\n") { "${it.language}: ${it.text}" }
        } else {
            fallbackText
        }

        val prompt = content {
            text(
                """
                Translate this Pune Metro Line 3 (Pink Line) public-address announcement accurately and clearly
                into ${targetLanguage.englishName} (${targetLanguage.nativeLabel}).
                Keep official station names accurate${stationMentioned?.let { " (station: $it)" }.orEmpty()}.
                ${doorSide?.let { "Door side: ${it.schemaValue}." }.orEmpty()}

                Original announcement:
                $sourceBlock
                """.trimIndent()
            )
        }

        val rawJson = streamStructuredJson(
            primary = primaryTranslateModel,
            fallback = fallbackTranslateModel,
            prompt = prompt
        )
        val json = JSONObject(rawJson)
        return json.optString("translatedText", fallbackText).ifBlank { fallbackText }
    }

    private suspend fun streamStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String {
        val text = runWithFallback(primary = primary, fallback = fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (text.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return text
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Primary model non-transient error; propagating without fallback", e)
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun parseAnnouncementJson(rawJson: String): AnnouncementDetectionResult {
        val json = JSONObject(rawJson)
        val isAnnouncement = json.optBoolean("isAnnouncement", false)
        val confidence = json.optDouble("confidence", 0.0).coerceIn(0.0, 1.0)
        val detectedLanguage = json.optString("detectedLanguage", "").trim()
        val originalText = json.optString("originalText", "").trim()
        val translatedText = json.optString("translatedText", "").trim()
        val category = AnnouncementCategory.fromSchemaValue(json.optString("category", "other"))

        val rawStation = if (json.isNull("stationMentioned")) {
            null
        } else {
            json.optString("stationMentioned", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
        }
        // Strictly validate matched station against official STATIONS list — never guess
        val matchedStation = matchOfficialStation(rawStation)?.name

        val rawDoor = if (json.isNull("doorSide")) {
            null
        } else {
            json.optString("doorSide", "").trim().takeIf { it.isNotEmpty() && !it.equals("null", true) }
        }
        val doorSide = DoorSide.fromSchemaValue(rawDoor)
        val urgency = AnnouncementUrgency.fromSchemaValue(json.optString("urgency", "normal"))

        return AnnouncementDetectionResult(
            isAnnouncement = isAnnouncement,
            confidence = confidence,
            detectedLanguage = detectedLanguage,
            originalText = originalText,
            translatedText = translatedText,
            category = category,
            stationMentioned = matchedStation,
            doorSide = doorSide,
            urgency = urgency,
            isPlaceholderSample = false
        )
    }
}
