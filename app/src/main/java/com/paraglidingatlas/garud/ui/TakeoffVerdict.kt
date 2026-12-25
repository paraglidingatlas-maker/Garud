package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.game.Judge
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.Judgement

/**
 * G0, E1: one quiet row under the debrief summary: the take-off hour against the pilot's limits. Green and yellow as
 * on the go or no-go screen; outside the limits in the neutral tile colour with the words, never red.
 */
@Composable
fun TakeoffVerdictRow(j: Judgement?) {
    val c = LocalBento.current
    val u = LocalUnits.current
    val judged = j != null && j.state == JudgeState.JUDGED && j.verdict != null
    val dot = when (if (judged) j!!.verdict else null) {
        Verdict.GO -> c.ok
        Verdict.CLOSE -> c.warn
        else -> c.mu
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.tile).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(10.dp))
        Body(keepUnits(Judge.line(j, u.speedUnit, u.altUnit)), if (judged) c.tx else c.mu, 14.sp)
    }
}

/** Keeps "34 km/h" on one line: no break inside the unit or between the number and its unit. */
fun keepUnits(text: String): String = text.replace("/", "/\u2060").replace(Regex("(\\d) (?=\\p{L})"), "$1\u00A0")
