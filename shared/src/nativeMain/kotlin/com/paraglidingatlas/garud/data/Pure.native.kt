package com.paraglidingatlas.garud.data


// Kotlin 2.1 refuses the old getTimeMillis(); this is the clock of the standard library.
@OptIn(kotlin.time.ExperimentalTime::class)
actual fun nowMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

// The accented letters of the European languages, enough for a pilot's or a wing's name in an IGC header.
private const val ACCENTED = "ÀÁÂÃÄÅÇÈÉÊËÌÍÎÏÑÒÓÔÕÖÙÚÛÜÝàáâãäåçèéêëìíîïñòóôõöùúûüýÿĀāĂăĄąĆćČčĎďĒēĘęĚěĞğĪīŁłŃńŇňŌōŐőŘřŚśŞşŠšŤťŪūŮůŰűŹźŻżŽž"
private const val PLAIN = "AAAAAACEEEEIIIINOOOOOUUUUYaaaaaaceeeeiiiinooooouuuuyyAaAaAaCcCcDdEeEeEeGgIiLlNnNnOoOoRrSsSsSsTtUuUuUuZzZzZz"

actual fun foldAccents(text: String): String = buildString(text.length) {
    for (c in text) { val i = ACCENTED.indexOf(c); append(if (i >= 0) PLAIN[i] else c) }
}
