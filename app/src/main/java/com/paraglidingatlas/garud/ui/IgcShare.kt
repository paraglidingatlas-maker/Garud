package com.paraglidingatlas.garud.ui

import android.content.Context
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightStore
import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Settings
import org.json.JSONObject
import java.io.File
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R7: the IGC file to share. A flight Garud recorded is shared with the pilot's name and the flight's wing in
 * its header (a copy in the share folder, so older flights get them too); an imported file from another logger is
 * shared exactly as it is, byte for byte. Reads files: call off the main thread.
 */
object IgcShare {
    fun file(context: Context, id: String): File? {
        val saved = FlightStore.file(context, id, FlightFiles.IGC)
        if (!saved.exists()) return null
        return runCatching {
            val dir = saved.parentFile ?: return saved
            val meta = runCatching { FlightFiles.metaFrom(JSONObject(File(dir, FlightFiles.META).readText())) }.getOrNull()
            // Imported, even a Garud file from a friend: shared exactly as it came, never with this pilot's name.
            if (meta?.imported == true) return saved
            val text = saved.readText(Charsets.ISO_8859_1)
            if (!text.startsWith(Igc.A_RECORD)) return saved
            val wing = LogbookIndex.wingName(FlightFiles.readNotes(dir), meta)
            val out = Igc.withHeader(text, Igc.pilotOf(Settings.state.value.pilotName), Igc.clean(wing, Igc.DEFAULT_GLIDER))
            if (out == text) saved
            else File(File(context.cacheDir, "share").apply { mkdirs() }, tr("garud-{0}.igc", id)).apply { writeText(out, Charsets.ISO_8859_1) }
        }.getOrDefault(saved)
    }
}
