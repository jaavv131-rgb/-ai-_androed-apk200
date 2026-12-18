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

    fun importFontPackZip(context: Context, uri: Uri): Result<List<CustomImportedFont>> = runCatching {
        val appCtx = context.applicationContext
        val dir = fontsDir(appCtx)
        val canonicalDir = dir.canonicalPath + File.separator
        val imported = mutableListOf<CustomImportedFont>()
        var totalBytes = 0L
        val maxPackBytes = 64L * 1024L * 1024L
        val maxEntries = 60

        appCtx.contentResolver.openInputStream(uri)?.use { raw ->
            java.util.zip.ZipInputStream(raw.buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && imported.size < maxEntries) {
                    val rawName = entry.name.orEmpty()
                    val isTraversal = rawName.contains("..") || rawName.startsWith("/") || rawName.startsWith("\\")
                    if (!entry.isDirectory && !isTraversal) {
                        val baseName = File(rawName).name
                        val ext = baseName.substringAfterLast('.', "").lowercase()
                        if (ext == "ttf" || ext == "otf") {
                            val safeBase = baseName.substringBeforeLast('.')
                                .replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "")
                                .trim()
                                .replace(' ', '_')
                                .ifBlank { "pack_font_${System.currentTimeMillis()}_${imported.size}" }
                            val dest = File(dir, "$safeBase.$ext")
                            val canonicalDest = dest.canonicalPath
                            require(canonicalDest.startsWith(canonicalDir)) { "مسار غير آمن داخل ملف الحزمة." }
                            val buf = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(8192)
                            var fileBytes = 0
                            while (true) {
                                val read = zis.read(chunk)
                                if (read <= 0) break
                                fileBytes += read
                                totalBytes += read
                                require(fileBytes <= MAX_FONT_BYTES && totalBytes <= maxPackBytes) {
                                    "تجاوزت حزمة الخطوط الحد المسموح به (64 ميغابايت)."
                                }
                                buf.write(chunk, 0, read)
                            }
                            if (fileBytes > 0) {
                                dest.writeBytes(buf.toByteArray())
                                imported.add(
                                    CustomImportedFont(
                                        id = dest.name,
                                        displayName = dest.nameWithoutExtension.replace('_', ' '),
                                        filePath = dest.absolutePath
                                    )
                                )
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: error("تعذر فتح ملف حزمة الخطوط.")
        require(imported.isNotEmpty()) { "لم يتم العثور على ملفات TTF أو OTF داخل الحزمة." }
        imported
    }

    fun deleteFont(context: Context, fontId: String): Boolean {
        val safe = File(fontId).name
        return File(fontsDir(context), safe).delete()
    }
}
