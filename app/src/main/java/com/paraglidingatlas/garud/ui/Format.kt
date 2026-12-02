package com.paraglidingatlas.garud.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}

fun formatDate(ms: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))

fun formatVario(v: Float): String = String.format(Locale.US, "%+.1f", v)

fun formatThousands(n: Int): String =
    String.format(Locale.US, "%,d", n).replace(',', ' ')
