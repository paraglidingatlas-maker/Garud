package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import java.util.Locale

/** One direct line: the number as dialled inside the country, what it is, and a short note or none. */
class EmLine(val number: String, val label: String, val note: String = "")

/** A country's numbers. [known] is false for a country Garud has no checked numbers for: then only 112 is shown. */
class EmCountry(val code: String, val main: String, val lines: List<EmLine>, val mainNote: String = "", val known: Boolean = true)

object EmergencyNumbers {
    val codes: List<String> get() = TABLE.keys.toList()

    fun of(code: String): EmCountry = TABLE[code.lowercase()]?.invoke() ?: EmCountry(code.lowercase(), "112", emptyList(), known = false)

    /** The country's name in the pilot's language, from the phone's own list. */
    fun name(code: String, locale: Locale): String =
        if (code.isBlank()) tr("Unknown country") else Locale("", code.uppercase()).getDisplayCountry(locale).takeIf { it.isNotEmpty() && !it.equals(code, ignoreCase = true) } ?: tr("Unknown country")

    private fun police() = tr("Police")
    private fun fire() = tr("Fire")
    private fun amb() = tr("Ambulance")
    private fun mountain() = tr("Mountain rescue")
    private fun viaMain() = tr("Mountain rescue is reached through this number.")

    /*
     * Each number was read on an official page on 1 Jan 2027 (the country's own government, police or rescue
     * service where it could be reached, else the travel advice of the UK or Canadian government). A number that
     * could not be read on such a page is left out: India 108, Australia 112, Italy 113, Spain 091, North
     * Macedonia 112. The sources are listed in docs/research/emergency-numbers.md. Check them again once a year.
     * [main] is the number for an injured person: the general number where one exists, else the ambulance.
     */
    private val TABLE: Map<String, () -> EmCountry> = linkedMapOf(
        "no" to { EmCountry("no", "112", listOf(EmLine("113", amb()), EmLine("110", fire())), tr("Police and the joint rescue centre.") + " " + viaMain()) },
        "se" to { EmCountry("se", "112", emptyList(), viaMain()) },
        "ch" to { EmCountry("ch", "112", listOf(EmLine("1414", tr("Rega air rescue")), EmLine("144", amb(), tr("Also the rescue centre in Valais")),
            EmLine("+41 333 333 333", tr("Rega air rescue"), tr("From a foreign SIM")), EmLine("117", police()), EmLine("118", fire()))) },
        "at" to { EmCountry("at", "112", listOf(EmLine("140", mountain()), EmLine("144", amb()), EmLine("122", fire()), EmLine("133", police()))) },
        "it" to { EmCountry("it", "112", listOf(EmLine("118", amb()), EmLine("115", fire())), tr("112 does not yet answer in every region. If it does not, call 118.")) },
        "fr" to { EmCountry("fr", "112", listOf(EmLine("15", amb()), EmLine("18", fire()), EmLine("17", police()))) },
        "de" to { EmCountry("de", "112", listOf(EmLine("110", police())), viaMain()) },
        "es" to { EmCountry("es", "112", listOf(EmLine("062", tr("Guardia Civil"), mountain()))) },
        "pt" to { EmCountry("pt", "112", emptyList()) },
        "si" to { EmCountry("si", "112", listOf(EmLine("113", police())), viaMain()) },
        "hr" to { EmCountry("hr", "112", listOf(EmLine("194", amb()), EmLine("193", fire()), EmLine("192", police())), viaMain()) },
        "gr" to { EmCountry("gr", "112", listOf(EmLine("166", amb()), EmLine("199", fire()), EmLine("100", police()))) },
        "mk" to { EmCountry("mk", "194", listOf(EmLine("192", police()), EmLine("193", fire())), tr("This is the ambulance.")) },
        "bg" to { EmCountry("bg", "112", listOf(EmLine("1470", mountain()), EmLine("+359 2 963 2000", mountain()))) },
        "cz" to { EmCountry("cz", "112", listOf(EmLine("1210", mountain()), EmLine("155", amb()), EmLine("150", fire()), EmLine("158", police()))) },
        "sk" to { EmCountry("sk", "112", listOf(EmLine("153", mountain()), EmLine("18 300", mountain(), tr("The older number")), EmLine("155", amb()), EmLine("150", fire()), EmLine("158", police()))) },
        "pl" to { EmCountry("pl", "112", listOf(EmLine("985", mountain()), EmLine("+48 601 100 300", mountain()), EmLine("999", amb()), EmLine("998", fire()))) },
        "gb" to { EmCountry("gb", "999", listOf(EmLine("112", tr("The same service"))), tr("Ask for the police, then for mountain rescue.")) },
        "tr" to { EmCountry("tr", "112", emptyList()) },
        "in" to { EmCountry("in", "112", listOf(EmLine("102", amb()), EmLine("101", fire()), EmLine("100", police()))) },
        "np" to { EmCountry("np", "102", listOf(EmLine("100", police()), EmLine("101", fire()), EmLine("1144", tr("Tourist police"))), tr("This is the ambulance.")) },
        "pk" to { EmCountry("pk", "1122", listOf(EmLine("15", police())), tr("Ambulance, fire and rescue.")) },
        "ke" to { EmCountry("ke", "999", listOf(EmLine("112", tr("The same service")))) },
        "za" to { EmCountry("za", "112", listOf(EmLine("10177", amb()), EmLine("10111", police()), EmLine("+27 21 937 0300", mountain(), tr("Western Cape")))) },
        "ma" to { EmCountry("ma", "150", listOf(EmLine("190", police()), EmLine("177", tr("Gendarmerie"), tr("Outside towns"))), tr("Ambulance and fire.")) },
        "mx" to { EmCountry("mx", "911", emptyList()) },
        "co" to { EmCountry("co", "123", listOf(EmLine("119", fire()))) },
        "br" to { EmCountry("br", "192", listOf(EmLine("193", fire()), EmLine("190", police())), tr("This is the ambulance.")) },
        "cl" to { EmCountry("cl", "131", listOf(EmLine("136", mountain()), EmLine("132", fire()), EmLine("133", police())), tr("This is the ambulance.")) },
        "ar" to { EmCountry("ar", "911", listOf(EmLine("100", fire()), EmLine("101", police()))) },
        "us" to { EmCountry("us", "911", emptyList()) },
        "au" to { EmCountry("au", "000", emptyList()) },
        "nz" to { EmCountry("nz", "111", emptyList()) },
        "jp" to { EmCountry("jp", "119", listOf(EmLine("110", police())), tr("Fire and ambulance.")) }
    )
}
