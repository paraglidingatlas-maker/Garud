package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/** The emergency contact and the SOS text. Garud never sends anything by itself. */
object Sos {
    data class Contact(val name: String, val number: String)

    private val _contact = MutableStateFlow<Contact?>(null)
    val contact: StateFlow<Contact?> = _contact

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val p = prefs(context)
        val n = p.getString("sosNumber", null)
        _contact.value = n?.let { Contact(p.getString("sosName", "") ?: "", it) }
    }

    fun set(context: Context, contact: Contact?) {
        _contact.value = contact
        prefs(context).edit().apply {
            if (contact == null) { remove("sosName"); remove("sosNumber") }
            else { putString("sosName", contact.name); putString("sosNumber", contact.number) }
        }.apply()
    }

    /** Step 25: the contact's e-mail address, for the overdue alert. "" when none. */
    fun email(context: Context): String = prefs(context).getString("sosEmail", "") ?: ""

    fun setEmail(context: Context, email: String) { prefs(context).edit().putString("sosEmail", email.trim()).apply() }

    /** Keeps the digits and a leading plus; null when too short to be a phone number. */
    fun cleanNumber(raw: String): String? {
        val t = raw.trim()
        val digits = t.filter { it.isDigit() }
        if (digits.length < 5) return null
        return (if (t.startsWith("+") || t.startsWith("00")) "+" else "") + digits.removePrefix(if (t.startsWith("00")) "00" else "")
    }

    /**
     * The message: who, where (decimal degrees and a map link), height and time, in a few lines
     * that survive a basic SMS. [ageS] is how old the position is.
     */
    fun message(
        lat: Double?, lon: Double?, altM: Double?, timeMs: Long, ageS: Long?,
        test: Boolean = false
    ): String {
        val clock = SimpleDateFormat("HH:mm 'UTC' d MMM", com.paraglidingatlas.garud.data.Lang.locale).apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(timeMs))
        val sb = StringBuilder()
        if (test) sb.append(tr("TEST ONLY, not a real emergency. "))
        sb.append(tr("SOS from Garud: I need help (paragliding)."))
        if (lat != null && lon != null) {
            sb.append(tr("\nPosition: ")).append(String.format(Locale.US, "%.5f, %.5f", lat, lon))
            if (ageS != null && ageS > 60) sb.append(" (").append(ageS / 60).append(tr(" min old)"))
            altM?.let { sb.append(tr("\nAltitude: ")).append(Math.round(it)).append(" m") }
            sb.append("\nMap: https://maps.google.com/?q=").append(String.format(Locale.US, "%.5f,%.5f", lat, lon))
        } else {
            sb.append(tr("\nPosition: not known (no GPS fix)."))
        }
        sb.append(tr("\nSent ")).append(clock)
        return sb.toString()
    }
}
