package com.paraglidingatlas.garud.data

actual fun nowMs(): Long = System.currentTimeMillis()

actual fun foldAccents(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
