package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Lead merge, Wave 7: the way in to the progress screens from home: confidence (7.3), SIV log (7.5), licence logbook (7.4). */
@Composable
fun ProgressPills(onConfidence: () -> Unit, onSivLog: () -> Unit, onLicence: () -> Unit) {
    val c = LocalBento.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val m = Modifier.weight(1f).border(1.dp, c.ln, RoundedCornerShape(18.dp))
        Pill("Confidence", onConfidence, m)
        Pill("SIV log", onSivLog, m)
        Pill("Licence", onLicence, m)
    }
}
