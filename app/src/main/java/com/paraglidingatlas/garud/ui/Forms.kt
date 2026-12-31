package com.paraglidingatlas.garud.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.paraglidingatlas.garud.data.Coords
import com.paraglidingatlas.garud.data.Place
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** A labelled Bento text box. */
@Composable
fun BentoField(
    label: String, value: String, onChange: (String) -> Unit,
    hint: String = "", keyboard: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier,
    /** The field sits on a tile, so it takes the page colour to stand out. */
    onTile: Boolean = false,
    /** Marks text that cannot be used. */
    error: Boolean = false
) {
    val c = LocalBento.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Kicker(label, if (error) c.orange else c.mu)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (onTile) c.bg else c.tile)
            .then(if (error) Modifier.border(2.dp, c.orange, RoundedCornerShape(16.dp)) else Modifier)
            .padding(horizontal = 14.dp, vertical = 14.dp)) {
            if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = c.mu.copy(alpha = 0.7f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = InterTight)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = TextStyle(color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = InterTight),
                cursorBrush = SolidColor(c.orange),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Names a place and checks its height before it is saved. With [askCoords] the position is typed too;
 * otherwise it comes from [start] (where the phone is, a past landing, a point on the map).
 */
@Composable
fun PlaceDialog(
    start: Place?, askCoords: Boolean, title: String,
    onSave: (Place, Boolean) -> Unit, onDismiss: () -> Unit
) {
    val c = LocalBento.current
    var name by remember { mutableStateOf(start?.name ?: "") }
    var coords by remember { mutableStateOf(start?.let { Coords.format(it.lat, it.lon) } ?: "") }
    var alt by remember { mutableStateOf(start?.alt?.takeIf { !it.isNaN() }?.roundToInt()?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    fun build(): Place? {
        val pos = if (askCoords) Coords.parse(coords) else start?.let { it.lat to it.lon }
        val a = alt.trim().replace(" ", "").toDoubleOrNull()
        error = when {
            name.isBlank() -> tr("Give the place a name.")
            pos == null -> tr("Those coordinates could not be read. Try 0.6705, 35.5160")
            a == null || a < -500 || a > 9000 -> tr("Type the height of the place in metres above sea level.")
            else -> null
        }
        return if (error == null) Place(name.trim(), pos!!.first, pos.second, a!!) else null
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(c.bg).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = c.tx, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = InterTight)
            BentoField(tr("Name"), name, { name = it }, tr("Landing field"))
            if (askCoords) BentoField(tr("Coordinates"), coords, { coords = it }, "0.6705, 35.5160")
            else start?.let { Kicker(Coords.format(it.lat, it.lon)) }
            BentoField(tr("Height above sea level, m"), alt, { alt = it.filter { ch -> ch.isDigit() || ch == '-' } }, "1200", KeyboardType.Number)
            Body(tr("The glide maths needs the height of the goal itself, not your height above it."), c.mu, 13.sp)
            error?.let { Body(it, c.orange, 14.sp) }
            Spacer(Modifier.height(2.dp))
            WidePill(tr("Save and fly to it"), { build()?.let { onSave(it, true) } }, strong = true)
            WidePill(tr("Save place only"), { build()?.let { onSave(it, false) } })
            WidePill(tr("Cancel"), onDismiss)
        }
    }
}
