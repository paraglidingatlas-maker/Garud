package com.paraglidingatlas.garud.data


@Suppress("DEPRECATION")
actual fun nowMs(): Long = kotlin.system.getTimeMillis()

// The accented letters of the European languages, enough for a pilot's or a wing's name in an IGC header.
private const val ACCENTED = "ÀÁÂÃÄÅÇÈÉÊËÌÍÎÏÑÒÓÔÕÖÙÚÛÜÝàáâãäåçèéêëìíîïñòóôõöùúûüýÿĀāĂăĄąĆćČčĎďĒēĘęĚěĞğĪīŁłŃńŇňŌōŐőŘřŚśŞşŠšŤťŪūŮůŰűŹźŻżŽž"
private const val PLAIN = "AAAAAACEEEEIIIINOOOOOUUUUYaaaaaaceeeeiiiinooooouuuuyyAaAaAaCcCcDdEeEeEeGgIiLlNnNnOoOoRrSsSsSsTtUuUuUuZzZzZz"

actual fun foldAccents(text: String): String = buildString(text.length) {
    for (c in text) { val i = ACCENTED.indexOf(c); append(if (i >= 0) PLAIN[i] else c) }
}
