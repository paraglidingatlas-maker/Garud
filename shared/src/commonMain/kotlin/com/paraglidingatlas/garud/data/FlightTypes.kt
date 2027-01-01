package com.paraglidingatlas.garud.data

// Wave 8, 8.8: the types of a recorded flight, shared with a future iPhone app.

/** The version of the flight folder written today. */
const val FLIGHT_FILE_VERSION = 2

/**
 * The largest acceleration felt in one second, in g (1 g = standing still). Wave 7, 7.6: [minG] is the smallest in
 * that second (unloading); NaN for flights recorded before it, whose accel.csv has two columns.
 */
data class AccelPeak(val t: Long, val g: Float, val minG: Float = Float.NaN)

/** A wind estimate from circling, as it changed through the flight. */
data class WindPoint(val t: Long, val speedMs: Double, val fromDeg: Double)

/** How the flight felt to the pilot, 1 (low) to 5 (high), and anything they wrote. */
data class SelfRating(val stress: Int, val confidence: Int, val fatigue: Int, val text: String = "")

/** A short recording pinned to a moment of the flight. [file] is inside the flight's folder. */
data class VoiceNote(val file: String, val t: Long, val lengthMs: Long)

/** A written note on a moment of the flight. */
data class Annotation(val t: Long, val text: String)

data class FlightNotes(
    val rating: SelfRating? = null,
    val voiceNotes: List<VoiceNote> = emptyList(),
    val annotations: List<Annotation> = emptyList(),
    // Wave 5, R7: logbook fields. [site] null means not looked up yet; "" means looked up and nothing near.
    // [wingName] null means "the wing in meta.json"; [text] is the pilot's own note on the flight.
    val site: String? = null,
    val wingName: String? = null,
    val text: String = "",
    /** Step 10: a tandem flight (a passenger on board); shown in the logbook and the debrief. */
    val tandem: Boolean = false,
    /** Pack B: the flight journal's yes answers (tag ids); null while the journal is not filled in, so "no" is a real answer. */
    val journal: Set<String>? = null
)

/** Written with every flight from version 2 on. A v1 flight has none. */
data class FlightMeta(
    val version: Int = FLIGHT_FILE_VERSION, val app: String = "", val wing: Wing? = null, val demo: Boolean = false,
    // Wave 5, R5: where the flight came from: [SOURCE_GARUD] (recorded here) or [SOURCE_IMPORT] (an IGC file from
    // another device). [sourceName] is the imported file's name, [sourceGlider] the glider type in its header.
    val source: String = SOURCE_GARUD, val sourceName: String? = null, val sourceGlider: String? = null,
    // G0, E2: fixes that came from a mock location app (0 when absent). [importedMs]: when an imported flight was
    // imported (null for recordings and for imports made before G0).
    val mockFixes: Int = 0, val importedMs: Long? = null
) {
    // Wave 5, R5
    val imported: Boolean get() = source == SOURCE_IMPORT

    companion object {
        // Wave 5, R5
        const val SOURCE_GARUD = "garud"
        const val SOURCE_IMPORT = "import"
    }
}

/** Everything recorded besides the samples and beat intervals. */
data class FlightExtras(
    val events: List<FlightEvent> = emptyList(),
    val accel: List<AccelPeak> = emptyList(),
    val wind: List<WindPoint> = emptyList()
)
