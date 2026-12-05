// VERIFY with official Pune Metro data
//
// Pune Metro Line 3 ("Pink Line" / "Puneri Metro") station catalog.
// Edit this file directly to update official station names, Marathi/Hindi spellings,
// or open/closed station status as additional stations open on Line 3.

package com.example.data

import androidx.compose.runtime.Immutable

/**
 * Represents a single station along Pune Metro Line 3 (Pink Line), ordered from
 * Maan (Hinjewadi IT Hub) to District Court (Shivajinagar).
 */
@Immutable
data class MetroStation(
    val name: String,
    val nameMarathi: String,
    val nameHindi: String,
    val order: Int,
    val isOpen: Boolean,
    val isInterchange: Boolean = false
)

/**
 * High-level metadata for Pune Metro Line 3 (Pink Line).
 */
@Immutable
data class LineInfo(
    val name: String,
    val shortName: String,
    val totalStations: Int,
    val openStations: Int,
    val terminals: List<String>,
    val lengthKm: Int,
    val peakHeadwayMinutes: Int,
    val offPeakHeadwayMinutes: Int
)

// VERIFY with official Pune Metro data
val LINE_INFO = LineInfo(
    name = "Pune Metro Line 3 (Pink Line)",
    shortName = "Pink Line • Puneri Metro",
    totalStations = 23,
    openStations = 17,
    terminals = listOf("Maan", "District Court"),
    lengthKm = 23,
    peakHeadwayMinutes = 6,
    offPeakHeadwayMinutes = 12
)

// VERIFY with official Pune Metro data
// Ordered from Maan (order = 1) to District Court (order = 23).
// Placeholder entries and open/closed statuses are clearly marked below so you can
// paste official Pune Metro Line 3 data without changing any other file.
val STATIONS: List<MetroStation> = listOf(
    MetroStation(
        name = "Maan",
        nameMarathi = "मान",
        nameHindi = "मान",
        order = 1,
        isOpen = true // Terminal — VERIFY open status
    ),
    MetroStation(
        name = "Megapolis Circle",
        nameMarathi = "मेगापोलिस सर्कल",
        nameHindi = "मेगापोलिस सर्कल",
        order = 2,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Quadron",
        nameMarathi = "क्वाड्रॉन",
        nameHindi = "क्वाड्रॉन",
        order = 3,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Infosys Phase 2",
        nameMarathi = "इन्फोसिस फेज २",
        nameHindi = "इन्फोसिस फेज 2",
        order = 4,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Dohler",
        nameMarathi = "डोहलर",
        nameHindi = "डोहलर",
        order = 5,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Wipro Technologies",
        nameMarathi = "विप्रो टेक्नॉलॉजीज",
        nameHindi = "विप्रो टेक्नॉलॉजीज",
        order = 6,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Pall India",
        nameMarathi = "पॉल इंडिया",
        nameHindi = "पॉल इंडिया",
        order = 7,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Shivaji Chowk",
        nameMarathi = "शिवाजी चौक",
        nameHindi = "शिवाजी चौक",
        order = 8,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Hinjewadi",
        nameMarathi = "हिंजवडी",
        nameHindi = "हिंजवडी",
        order = 9,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Wakad Chowk",
        nameMarathi = "वाकड चौक",
        nameHindi = "वाकड चौक",
        order = 10,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Balewadi Stadium",
        nameMarathi = "बालेवाडी स्टेडियम",
        nameHindi = "बालेवाडी स्टेडियम",
        order = 11,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "NICMAR",
        nameMarathi = "निकमार",
        nameHindi = "निकमार",
        order = 12,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Ram Nagar",
        nameMarathi = "राम नगर",
        nameHindi = "राम नगर",
        order = 13,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Laxmi Nagar",
        nameMarathi = "लक्ष्मी नगर",
        nameHindi = "लक्ष्मी नगर",
        order = 14,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Balewadi Phata",
        nameMarathi = "बालेवाडी फाटा",
        nameHindi = "बालेवाडी फाटा",
        order = 15,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Baner Gaon",
        nameMarathi = "बाणेर गाव",
        nameHindi = "बाणेर गांव",
        order = 16,
        isOpen = false // PLACEHOLDER — VERIFY open/closed status
    ),
    MetroStation(
        name = "Baner",
        nameMarathi = "बाणेर",
        nameHindi = "बाणेर",
        order = 17,
        isOpen = true // PLACEHOLDER — VERIFY name & open status
    ),
    MetroStation(
        name = "Krushi Anusandhan",
        nameMarathi = "कृषी संशोधन",
        nameHindi = "कृषि अनुसंधान",
        order = 18,
        isOpen = false // PLACEHOLDER — VERIFY open/closed status
    ),
    MetroStation(
        name = "Sakal Nagar",
        nameMarathi = "सकाळ नगर",
        nameHindi = "सकल नगर",
        order = 19,
        isOpen = false // PLACEHOLDER — VERIFY open/closed status
    ),
    MetroStation(
        name = "Pune University",
        nameMarathi = "पुणे विद्यापीठ",
        nameHindi = "पुणे विश्वविद्यालय",
        order = 20,
        isOpen = false // PLACEHOLDER — VERIFY official name & open/closed status
    ),
    MetroStation(
        name = "RBI",
        nameMarathi = "आरबीआय",
        nameHindi = "आरबीआई",
        order = 21,
        isOpen = false // PLACEHOLDER — VERIFY open/closed status
    ),
    MetroStation(
        name = "Agriculture College",
        nameMarathi = "कृषी महाविद्यालय",
        nameHindi = "कृषि महाविद्यालय",
        order = 22,
        isOpen = false // PLACEHOLDER — VERIFY open/closed status
    ),
    MetroStation(
        name = "District Court",
        nameMarathi = "जिल्हा न्यायालय",
        nameHindi = "जिला न्यायालय",
        order = 23,
        isOpen = true, // Terminal + Interchange with Metro Lines 1 & 2
        isInterchange = true
    )
)

// Common speech-to-text phonetic aliases mapped strictly to official station names
private val STATION_ALIASES: List<Pair<String, String>> = listOf(
    "balewadi stadium" to "Balewadi Stadium",
    "balevadi stadium" to "Balewadi Stadium",
    "balewadi phata" to "Balewadi Phata",
    "balevadi phata" to "Balewadi Phata",
    "balewadi fata" to "Balewadi Phata",
    "baner gaon" to "Baner Gaon",
    "banergaon" to "Baner Gaon",
    "district court" to "District Court",
    "jilha nyayalaya" to "District Court",
    "zila nyayalaya" to "District Court",
    "civil court" to "District Court",
    "shivajinagar" to "District Court",
    "megapolis circle" to "Megapolis Circle",
    "megapolis" to "Megapolis Circle",
    "infosys phase 2" to "Infosys Phase 2",
    "infosys phase two" to "Infosys Phase 2",
    "infosys" to "Infosys Phase 2",
    "wipro technologies" to "Wipro Technologies",
    "wipro circle" to "Wipro Technologies",
    "wipro" to "Wipro Technologies",
    "pall india" to "Pall India",
    "paul india" to "Pall India",
    "shivaji chowk" to "Shivaji Chowk",
    "shivaji chauk" to "Shivaji Chowk",
    "hinjewadi" to "Hinjewadi",
    "hinjawadi" to "Hinjewadi",
    "wakad chowk" to "Wakad Chowk",
    "wakad chauk" to "Wakad Chowk",
    "wakad" to "Wakad Chowk",
    "quadron" to "Quadron",
    "dohler" to "Dohler",
    "nicmar" to "NICMAR",
    "ram nagar" to "Ram Nagar",
    "ramnagar" to "Ram Nagar",
    "laxmi nagar" to "Laxmi Nagar",
    "lakshmi nagar" to "Laxmi Nagar",
    "baner" to "Baner",
    "krushi anusandhan" to "Krushi Anusandhan",
    "krishi anusandhan" to "Krushi Anusandhan",
    "sakal nagar" to "Sakal Nagar",
    "sakalnagar" to "Sakal Nagar",
    "pune university" to "Pune University",
    "savitribai phule" to "Pune University",
    "agriculture college" to "Agriculture College",
    "krushi mahavidyalaya" to "Agriculture College",
    "rbi" to "RBI",
    "maan" to "Maan",
    "man station" to "Maan",
    "man terminal" to "Maan"
)

/**
 * Matches a station name (in English, Marathi, or Hindi) strictly against [STATIONS].
 * Returns null if there is no clear match rather than guessing.
 */
fun matchOfficialStation(rawName: String?): MetroStation? {
    val query = rawName?.trim()?.lowercase() ?: return null
    if (query.isEmpty()) return null
    return STATIONS.firstOrNull { station ->
        station.name.equals(query, ignoreCase = true) ||
            station.nameMarathi.equals(query, ignoreCase = true) ||
            station.nameHindi.equals(query, ignoreCase = true)
    }
}

/**
 * Finds the clearest Pink Line station mentioned inside a full spoken announcement transcript
 * (English, Marathi, or Hindi). Returns null if no official station clearly appears.
 */
fun findStationInTranscript(transcript: String): MetroStation? {
    val normalized = transcript.lowercase()
    if (normalized.isBlank()) return null

    // 1. Check longest official Marathi/Hindi/English station names first
    val byLength = STATIONS.sortedByDescending { it.name.length }
    for (station in byLength) {
        if (containsWordOrPhrase(normalized, station.name.lowercase()) ||
            transcript.contains(station.nameMarathi) ||
            transcript.contains(station.nameHindi)
        ) {
            return station
        }
    }

    // 2. Check known STT phonetic aliases (ordered most-specific first)
    for ((alias, officialName) in STATION_ALIASES) {
        if (containsWordOrPhrase(normalized, alias)) {
            return STATIONS.firstOrNull { it.name == officialName }
        }
    }

    return null
}

private fun containsWordOrPhrase(haystack: String, needle: String): Boolean {
    if (needle.length <= 4) {
        // Short names like "Maan" or "RBI" require word boundaries to avoid false matches
        val regex = Regex("(^|\\W)${Regex.escape(needle)}(\\W|$)")
        return regex.containsMatchIn(haystack)
    }
    return haystack.contains(needle)
}
