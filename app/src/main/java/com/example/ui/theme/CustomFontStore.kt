package com.example.ui.theme

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

data class CustomImportedFont(
    val id: String,
    val displayName: String,
    val filePath: String
) {
    val fontKey: String get() = "custom:$filePath"
}

/**
 * Manages user-imported .ttf / .otf font files stored privately under filesDir/custom_fonts/
 * so they can be used offline in FontsAppearanceScreen and VideoTimelineRenderer.
 */
object CustomFontStore {
    private const val DIR_NAME = "custom_fonts"
    private const val MAX_FONT_BYTES = 16 * 1024 * 1024

    private fun fontsDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun listFonts(context: Context): List<CustomImportedFont> {
        val files = fontsDir(context).listFiles { f ->
            f.isFile && (f.extension.equals("ttf", true) || f.extension.equals("otf", true))
        }?.sortedByDescending { it.lastModified() }.orEmpty()
        return files.map { f ->
            CustomImportedFont(
                id = f.name,
                displayName = f.nameWithoutExtension.replace('_', ' '),
                filePath = f.absolutePath
            )
        }
    }

    fun importFontUri(context: Context, uri: Uri): Result<CustomImportedFont> = runCatching {
        val appCtx = context.applicationContext
        val rawName = runCatching {
            appCtx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else ""
            }.orEmpty()
        }.getOrDefault("")
        val ext = rawName.substringAfterLast('.', "").lowercase()
        require(ext == "ttf" || ext == "otf") { "يرجى اختيار ملف خط بصيغة TTF أو OTF فقط." }
        val bytes = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("تعذر قراءة ملف الخط.")
        require(bytes.isNotEmpty() && bytes.size <= MAX_FONT_BYTES) { "حجم ملف الخط غير صالح أو يتجاوز 16 ميغابايت." }

        val safeBase = rawName.substringBeforeLast('.')
            .replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "")
            .trim()
            .replace(' ', '_')
            .ifBlank { "custom_font_${System.currentTimeMillis()}" }
        var dest = File(fontsDir(appCtx), "$safeBase.$ext")
        if (dest.exists()) {
            dest = File(fontsDir(appCtx), "${safeBase}_${System.currentTimeMillis() % 10000}.$ext")
        }
        dest.writeBytes(bytes)
        CustomImportedFont(
            id = dest.name,
            displayName = dest.nameWithoutExtension.replace('_', ' '),
            filePath = dest.absolutePath
        )
    }

    fun deleteFont(context: Context, fontId: String): Boolean {
        val safe = File(fontId).name
        return File(fontsDir(context), safe).delete()
    }
}
