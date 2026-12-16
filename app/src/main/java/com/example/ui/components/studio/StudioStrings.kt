package com.example.ui.components.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf

val LocalStudioEnglish = compositionLocalOf { false }

@Composable
@ReadOnlyComposable
fun st(ar: String, en: String): String = if (LocalStudioEnglish.current) en else ar

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (safe % 1000L) / 100L
    return String.format("%02d:%02d.%d", mins, secs, tenths)
}

fun formatShortSec(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%02d:%02d", mins, secs)
}
