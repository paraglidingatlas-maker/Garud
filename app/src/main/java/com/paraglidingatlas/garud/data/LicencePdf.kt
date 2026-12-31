package com.paraglidingatlas.garud.data

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// Wave 7, 7.4: the licence logbook as a PDF, drawn with android.graphics.pdf (no libraries). Page maths in [LicencePages].

/** Everything the PDF shows, gathered off the main thread. */
data class LicenceDoc(
    val pilot: String,
    val federation: Federation?,
    val level: String,
    val number: String,
    val school: String,
    val skills: List<LicenceSkill>,
    /** Date first done by skill id. */
    val skillDates: Map<String, Long>,
    val flights: List<LicenceFlight>,
    val totals: LicenceTotals,
    val manoeuvres: List<Triple<String, Int, Long>>,
    val miles: Boolean,
    val feet: Boolean,
    val madeMs: Long
)

object LicencePdf {
    private val ORANGE = Color.rgb(0xFF, 0x5F, 0x00)
    private val INK = Color.rgb(0x12, 0x14, 0x18)
    private val MUTED = Color.rgb(0x6B, 0x72, 0x80)
    private val LINE = Color.rgb(0xD6, 0xD9, 0xDE)

    private fun paint(size: Float, bold: Boolean = false, color: Int = INK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun date(ms: Long) = SimpleDateFormat("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale).format(Date(ms))
    private fun hm(s: Long) = String.format(Locale.UK, "%d:%02d", s / 3600, (s % 3600) / 60)
    private fun dist(km: Double, miles: Boolean) =
        if (miles) String.format(Locale.UK, "%.1f mi", km / 1.609344) else String.format(Locale.UK, "%.1f km", km)
    private fun alt(m: Int, feet: Boolean) = if (feet) "${(m * 3.28084).toInt()} ft" else "$m m"

    /** Cuts [text] to fit [width] points, ending with "…" when cut. */
    private fun fit(text: String, p: Paint, width: Float): String {
        val t = text.replace('\n', ' ').trim()
        if (p.measureText(t) <= width) return t
        val n = p.breakText(t, true, width - p.measureText("…"), null)
        return t.take(n.coerceAtLeast(0)).trimEnd() + "…"
    }

    /** Writes the PDF to [out]. Blocking: call on IO. */
    fun write(doc: LicenceDoc, out: File) {
        val plan = LicencePages.plan(doc.flights.size, doc.skills.size)
        val pdf = PdfDocument()
        try {
            var pageNo = 1
            fun page(draw: (Canvas) -> Unit) {
                val info = PdfDocument.PageInfo.Builder(LicencePages.WIDTH, LicencePages.HEIGHT, pageNo).create()
                val pg = pdf.startPage(info)
                draw(pg.canvas)
                footer(pg.canvas, pageNo, plan.total)
                pdf.finishPage(pg)
                pageNo++
            }
            page { cover(it, doc) }
            for (i in 0 until plan.flightPages) page { flightPage(it, doc, LicencePages.slice(doc.flights.size, plan.flightsPerPage, i)) }
            for (i in 0 until plan.skillPages) page { skillPage(it, doc, LicencePages.slice(doc.skills.size, plan.skillsPerPage, i)) }
            out.parentFile?.mkdirs()
            out.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
    }

    private fun footer(c: Canvas, n: Int, total: Int) {
        val y = LicencePages.HEIGHT - LicencePages.MARGIN + 14f
        val p = paint(8.5f, color = MUTED)
        c.drawText(LicencePages.pageText(n, total), LicencePages.MARGIN, y, p)
        val right = tr("Personal log made by Garud")
        c.drawText(right, LicencePages.WIDTH - LicencePages.MARGIN - p.measureText(right), y, p)
    }

    private fun cover(c: Canvas, d: LicenceDoc) {
        val m = LicencePages.MARGIN
        val w = LicencePages.WIDTH - 2 * m
        var y = m + 24f
        c.drawText(tr("PILOT LOGBOOK"), m, y, paint(11f, true, ORANGE))
        y += 34f
        c.drawText(fit(d.pilot.ifBlank { tr("Pilot name not set") }, paint(28f, true), w), m, y, paint(28f, true))
        y += 26f
        val fed = d.federation?.let { if (it == Federation.OTHER) tr("Federation: other") else "${it.label} · ${it.full}" } ?: tr("Federation not set")
        c.drawText(fit(fed, paint(12f), w), m, y, paint(12f))
        y += 18f
        val lic = listOfNotNull(d.level.ifBlank { null }?.let { tr("Level {0}", it) }, d.number.ifBlank { null }?.let { tr("Licence no. {0}", it) }).joinToString("   ·   ")
        if (lic.isNotEmpty()) { c.drawText(fit(lic, paint(12f), w), m, y, paint(12f)); y += 18f }
        if (d.school.isNotBlank()) { c.drawText(fit(tr("Instructor or school: {0}", d.school), paint(12f), w), m, y, paint(12f)); y += 18f }
        c.drawText(tr("Made {0}", date(d.madeMs)), m, y, paint(10f, color = MUTED))
        y += 30f

        c.drawText("TOTALS", m, y, paint(11f, true, ORANGE))
        y += 8f
        val t = d.totals
        val rows = buildList {
            add(tr("Flights") to "${t.flights}")
            add(tr("Airtime") to "${hm(t.airtimeS)} h")
            t.longest?.let { add(tr("Longest flight") to "${hm(it.airtimeS)} h · ${date(it.startMs)}${it.site.ifBlank { null }?.let { s -> " · $s" } ?: ""}") }
            t.highest?.let { add(tr("Highest altitude") to "${alt(it.maxAltM, d.feet)} · ${date(it.startMs)}") }
            if (t.xcBest != null) {
                add(tr("Cross-country distance") to tr("{0} over the scored flights", dist(t.xcTotalKm, d.miles)))
                add(tr("Best cross-country") to "${dist(t.xcBest.xcKm ?: 0.0, d.miles)} · ${date(t.xcBest.startMs)}")
            }
            if (t.firstMs != null && t.lastMs != null) add(tr("First and last flight") to "${date(t.firstMs)} to ${date(t.lastMs)}")
        }
        val label = paint(11f, color = MUTED)
        val value = paint(11f, true)
        for ((k, v) in rows) {
            y += 18f
            c.drawText(k, m, y, label)
            c.drawText(fit(v, value, w - 150f), m + 150f, y, value)
        }
        if (t.sites.isNotEmpty()) {
            y += 28f
            c.drawText(tr("TAKE-OFFS BY SITE"), m, y, paint(11f, true, ORANGE))
            y += 4f
            val shown = t.sites.take(10)
            for ((s, n) in shown) {
                y += 16f
                c.drawText(fit(s, label, w - 80f), m, y, paint(11f))
                c.drawText("$n", m + w - 40f, y, value)
            }
            if (t.sites.size > shown.size) { y += 16f; c.drawText(tr("and {0} more sites", t.sites.size - shown.size), m, y, label) }
        }
        if (d.manoeuvres.isNotEmpty()) {
            y += 28f
            c.drawText(tr("MANOEUVRES LOGGED"), m, y, paint(11f, true, ORANGE))
            y += 4f
            for ((type, n, first) in d.manoeuvres.take(6)) {
                y += 16f
                c.drawText(fit(type, label, w - 200f), m, y, paint(11f))
                c.drawText(tr("{0} · first {1}", n, date(first)), m + w - 160f, y, value)
            }
        }
        val note = paint(10f, color = MUTED)
        c.drawText(fit(Licence.PERSONAL_LOG, note, w), m, LicencePages.HEIGHT - m - 18f, note)
    }

    private fun title(c: Canvas, text: String): Float {
        val m = LicencePages.MARGIN
        c.drawText(text, m, m + 24f, paint(18f, true))
        return m + LicencePages.TITLE
    }

    private fun flightPage(c: Canvas, d: LicenceDoc, rows: IntRange) {
        val m = LicencePages.MARGIN
        val w = LicencePages.WIDTH - 2 * m
        var y = title(c, tr("Flights"))
        // Columns: no., date, site, wing, airtime, distance, notes.
        val x = floatArrayOf(0f, 26f, 96f, 206f, 296f, 344f, 400f).map { m + it }
        val widths = listOf(24f, 68f, 106f, 86f, 44f, 52f, w - 400f)
        val head = paint(8.5f, true, MUTED)
        listOf("No.", tr("Date"), tr("Site"), tr("Wing"), tr("Airtime"), tr("Distance"), tr("Notes")).forEachIndexed { i, h -> c.drawText(h, x[i], y, head) }
        y += 6f
        val line = Paint().apply { color = LINE; strokeWidth = 0.6f }
        c.drawLine(m, y, m + w, y, line)
        y += LicencePages.HEADS - 6f
        if (d.flights.isEmpty()) { c.drawText(tr("No flights yet."), m, y, paint(10f, color = MUTED)); return }
        val p = paint(9f)
        for (i in rows) {
            val f = d.flights[i]
            val cells = listOf("${i + 1}", date(f.startMs), f.site, f.wing, hm(f.airtimeS), dist(f.xcKm ?: f.distanceKm, d.miles), f.notes)
            cells.forEachIndexed { k, s -> c.drawText(fit(s, p, widths[k] - 4f), x[k], y, p) }
            c.drawLine(m, y + 5f, m + w, y + 5f, line)
            y += LicencePages.FLIGHT_ROW
        }
    }

    private fun skillPage(c: Canvas, d: LicenceDoc, rows: IntRange) {
        val m = LicencePages.MARGIN
        val w = LicencePages.WIDTH - 2 * m
        var y = title(c, tr("Skills"))
        val head = paint(8.5f, true, MUTED)
        c.drawText(tr("Skill"), m, y, head)
        c.drawText(tr("First done"), m + 190f, y, head)
        c.drawText(tr("Instructor signature"), m + 290f, y, head)
        y += LicencePages.HEADS
        val name = paint(11f, true)
        val p = paint(10f)
        val muted = paint(10f, color = MUTED)
        val line = Paint().apply { color = INK; strokeWidth = 0.6f }
        for (i in rows) {
            val s = d.skills[i]
            c.drawText(fit(s.label, name, 184f), m, y, name)
            val done = d.skillDates[s.id]
            c.drawText(done?.let { date(it) } ?: tr("Not yet"), m + 190f, y, if (done != null) p else muted)
            c.drawLine(m + 290f, y + 2f, m + w, y + 2f, line)
            y += LicencePages.SKILL_ROW
        }
    }
}
