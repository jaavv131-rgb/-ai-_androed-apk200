package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ParsedDocument(
    val fileName: String,
    val extension: String,
    val extractedText: String,
    val pdfPreviewBitmaps: List<Bitmap> = emptyList()
)

object DocumentProcessor {

    suspend fun readDocumentFromUri(context: Context, uri: Uri): Result<ParsedDocument> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = queryFileName(context, uri) ?: "document_${System.currentTimeMillis()}"
                val mimeExt = context.contentResolver.getType(uri)
                    ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                    ?.lowercase()
                val ext = fileName.substringAfterLast('.', "").lowercase().ifBlank { mimeExt.orEmpty() }
                when (ext) {
                    "pdf" -> readPdf(context, uri, fileName)
                    "docx" -> readDocx(context, uri, fileName)
                    "xlsx" -> readXlsx(context, uri, fileName)
                    "pptx" -> readPptx(context, uri, fileName)
                    "png", "jpg", "jpeg", "webp" -> {
                        val bmp = MediaStudioProcessor.loadScaledBitmap(context, uri, maxDim = 1400)
                            ?: error("تعذر قراءة الصورة المحددة.")
                        ParsedDocument(
                            fileName = fileName,
                            extension = ext,
                            extractedText = "ملف صورة (${bmp.width}×${bmp.height}) جاهز للتحليل البصري واستخراج النصوص والأسئلة.",
                            pdfPreviewBitmaps = listOf(bmp)
                        )
                    }
                    "csv", "txt", "md", "json", "kt", "py", "js", "html", "xml", "sql", "css" -> {
                        val text = context.contentResolver.openInputStream(uri)?.use {
                            it.bufferedReader(StandardCharsets.UTF_8).readText()
                        }.orEmpty()
                        ParsedDocument(fileName, ext, text.take(40_000))
                    }
                    else -> {
                        val fallbackText = context.contentResolver.openInputStream(uri)?.use {
                            it.bufferedReader(StandardCharsets.UTF_8).readText()
                        }.orEmpty()
                        ParsedDocument(fileName, ext.ifBlank { "txt" }, fallbackText.take(20_000))
                    }
                }
            }
        }

    private fun readPdf(context: Context, uri: Uri, fileName: String): ParsedDocument {
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: error("تعذر فتح ملف PDF")
        val bitmaps = mutableListOf<Bitmap>()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val maxPages = renderer.pageCount.coerceAtMost(8)
                for (i in 0 until maxPages) {
                    renderer.openPage(i).use { page ->
                        val bmp = Bitmap.createBitmap(
                            (page.width * 1.5f).toInt().coerceIn(400, 1400),
                            (page.height * 1.5f).toInt().coerceIn(500, 2000),
                            Bitmap.Config.ARGB_8888
                        )
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
            }
        }
        return ParsedDocument(
            fileName = fileName,
            extension = "pdf",
            extractedText = "ملف PDF يحتوي على ${bitmaps.size} صفحة/صفحات مصورة جاهزة للتحليل البصري والقراءة.",
            pdfPreviewBitmaps = bitmaps
        )
    }

    private fun readDocx(context: Context, uri: Uri, fileName: String): ParsedDocument {
        val sb = StringBuilder()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        val bytes = zip.readBytes()
                        extractXmlTextTags(bytes, setOf("t"), setOf("p"), sb)
                        break
                    }
                    entry = zip.nextEntry
                }
            }
        }
        return ParsedDocument(fileName, "docx", sb.toString().trim().ifBlank { "مستند Word فارغ." })
    }

    private fun readXlsx(context: Context, uri: Uri, fileName: String): ParsedDocument {
        val sharedStrings = mutableListOf<String>()
        val sheetBytes = mutableListOf<Pair<String, ByteArray>>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "xl/sharedStrings.xml") {
                        sharedStrings.addAll(parseSharedStrings(zip.readBytes()))
                    } else if (entry.name.startsWith("xl/worksheets/sheet") && entry.name.endsWith(".xml")) {
                        sheetBytes.add(entry.name to zip.readBytes())
                    }
                    entry = zip.nextEntry
                }
            }
        }
        val sb = StringBuilder()
        sheetBytes.sortedBy { it.first }.take(3).forEach { (name, bytes) ->
            sb.appendLine("=== $name ===")
            sb.appendLine(parseWorksheet(bytes, sharedStrings))
        }
        return ParsedDocument(fileName, "xlsx", sb.toString().trim().ifBlank { "جدول Excel فارغ." })
    }

    private fun readPptx(context: Context, uri: Uri, fileName: String): ParsedDocument {
        val slides = mutableListOf<Pair<String, ByteArray>>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name.startsWith("ppt/slides/slide") && entry.name.endsWith(".xml")) {
                        slides.add(entry.name to zip.readBytes())
                    }
                    entry = zip.nextEntry
                }
            }
        }
        val sb = StringBuilder()
        slides.sortedBy { it.first }.forEachIndexed { idx, (_, bytes) ->
            sb.appendLine("--- شريحة ${idx + 1} ---")
            extractXmlTextTags(bytes, setOf("t"), setOf("p"), sb)
            sb.appendLine()
        }
        return ParsedDocument(fileName, "pptx", sb.toString().trim().ifBlank { "عرض PowerPoint فارغ." })
    }

    private fun extractXmlTextTags(
        xmlBytes: ByteArray,
        textTags: Set<String>,
        lineBreakTags: Set<String>,
        out: StringBuilder
    ) {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name in textTags) {
                out.append(parser.nextText())
                out.append(" ")
            } else if (event == XmlPullParser.END_TAG && parser.name in lineBreakTags) {
                out.appendLine()
            }
            event = parser.next()
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var current = StringBuilder()
        var inSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current = StringBuilder()
                    } else if (inSi && parser.name == "t") {
                        current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheet(bytes: ByteArray, sharedStrings: List<String>): String {
        val sb = StringBuilder()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentType: String? = null
        val rowValues = mutableListOf<String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "row") {
                        rowValues.clear()
                    } else if (parser.name == "c") {
                        currentType = parser.getAttributeValue(null, "t")
                    } else if (parser.name == "v" || parser.name == "t") {
                        val raw = parser.nextText()
                        val value = if (currentType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else raw
                        rowValues.add(value)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row" && rowValues.isNotEmpty()) {
                        sb.appendLine(rowValues.joinToString(" | "))
                    }
                }
            }
            event = parser.next()
        }
        return sb.toString()
    }

    suspend fun exportDocument(
        context: Context,
        baseName: String,
        format: String, // "pdf", "docx", "xlsx", "csv", "txt"
        title: String,
        content: String,
        tableRows: List<List<String>> = emptyList()
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "exports").apply { mkdirs() }
            val safeName = baseName.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_").take(50)
                .ifBlank { "sham_export" }
            val ext = format.lowercase()
            val outFile = File(dir, "${safeName}_${System.currentTimeMillis()}.$ext")

            when (ext) {
                "pdf" -> writePdf(outFile, title, content)
                "docx" -> writeDocx(outFile, title, content)
                "xlsx" -> writeXlsx(outFile, title, content, tableRows)
                "csv" -> writeCsv(outFile, title, content, tableRows)
                else -> outFile.writeText("$title\n\n$content", StandardCharsets.UTF_8)
            }
            outFile
        }
    }

    suspend fun exportCodeProjectZip(
        context: Context,
        projectName: String,
        files: Map<String, String>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "exports").apply { mkdirs() }
            val safeName = projectName.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_").take(40)
                .ifBlank { "sham_code_project" }
            val zipFile = File(dir, "${safeName}_${System.currentTimeMillis()}.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
                files.forEach { (path, body) ->
                    val entryName = path.trimStart('/').ifBlank { "Main.txt" }
                    addZipText(zip, entryName, body)
                }
            }
            zipFile
        }
    }

    private fun writePdf(file: File, title: String, content: String) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val usableWidth = (pageWidth - margin * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f
            isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 12f
        }

        val fullText = "$title\n\n$content"
        val layout = StaticLayout.Builder
            .obtain(fullText, 0, fullText.length, bodyPaint, usableWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.25f)
            .build()

        val maxBodyHeight = pageHeight - margin * 2 - 40f
        var currentLine = 0
        var pageNum = 1
        while (currentLine < layout.lineCount) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum++).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            canvas.drawText("Sham AI — $title", margin, margin + 12f, titlePaint)
            var yOffset = margin + 40f
            while (currentLine < layout.lineCount) {
                val lineTop = layout.getLineTop(currentLine).toFloat()
                val lineBottom = layout.getLineBottom(currentLine).toFloat()
                val lineHeight = lineBottom - lineTop
                if (yOffset + lineHeight > margin + maxBodyHeight + 40f) break
                val start = layout.getLineStart(currentLine)
                val end = layout.getLineEnd(currentLine)
                val lineText = fullText.substring(start, end).replace("\n", "")
                canvas.drawText(lineText, margin, yOffset - layout.getLineAscent(currentLine), bodyPaint)
                yOffset += lineHeight
                currentLine++
            }
            doc.finishPage(page)
        }
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
    }

    private fun writeDocx(file: File, title: String, content: String) {
        val escapedTitle = escapeXml(title)
        val paragraphs = content.lines().joinToString("") { line ->
            "<w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(line)}</w:t></w:r></w:p>"
        }
        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    <w:p><w:r><w:rPr><w:b/></w:rPr><w:t>$escapedTitle</w:t></w:r></w:p>
    $paragraphs
  </w:body>
</w:document>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            addZipText(zip, "[Content_Types].xml", contentTypes)
            addZipText(zip, "_rels/.rels", rels)
            addZipText(zip, "word/document.xml", documentXml)
        }
    }

    private fun writeXlsx(file: File, title: String, content: String, tableRows: List<List<String>>) {
        val rows = if (tableRows.isNotEmpty()) tableRows else {
            listOf(listOf(title)) + content.lines().filter { it.isNotBlank() }.map { it.split("|", ",").map { c -> c.trim() } }
        }
        val rowsXml = buildString {
            rows.forEachIndexed { rIdx, row ->
                val rowNum = rIdx + 1
                append("<row r=\"$rowNum\">")
                row.forEachIndexed { cIdx, cellVal ->
                    val colLetter = ('A' + (cIdx % 26))
                    append("<c r=\"$colLetter$rowNum\" t=\"inlineStr\"><is><t>${escapeXml(cellVal)}</t></is></c>")
                }
                append("</row>")
            }
        }
        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$rowsXml</sheetData>
</worksheet>"""
        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="ShamAI" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""
        val wbRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            addZipText(zip, "[Content_Types].xml", contentTypes)
            addZipText(zip, "_rels/.rels", rootRels)
            addZipText(zip, "xl/workbook.xml", workbookXml)
            addZipText(zip, "xl/_rels/workbook.xml.rels", wbRels)
            addZipText(zip, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    private fun writeCsv(file: File, title: String, content: String, tableRows: List<List<String>>) {
        val sb = StringBuilder("\uFEFF") // UTF-8 BOM for Excel Arabic support
        if (tableRows.isNotEmpty()) {
            tableRows.forEach { row ->
                sb.appendLine(row.joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
            }
        } else {
            sb.appendLine("\"$title\"")
            content.lines().forEach { line ->
                sb.appendLine("\"${line.replace("\"", "\"\"")}\"")
            }
        }
        file.writeText(sb.toString(), StandardCharsets.UTF_8)
    }

    private fun addZipText(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun shareFile(context: Context, file: File, mimeType: String = "*/*") {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الملف عبر شام AI"))
    }

    fun queryFileName(context: Context, uri: Uri): String? {
        val queried = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }
}
