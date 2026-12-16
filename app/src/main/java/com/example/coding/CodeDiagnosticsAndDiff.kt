package com.example.coding

import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

enum class DiagnosticSeverity(val arabicLabel: String) {
    ERROR("خطأ"),
    WARNING("تحذير")
}

data class CodeDiagnostic(
    val filePath: String,
    val line: Int,
    val severity: DiagnosticSeverity,
    val messageAr: String
)

enum class DiffLineType {
    SAME,
    ADDED,
    REMOVED
}

data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val text: String
)

data class ProjectSearchMatch(
    val filePath: String,
    val lineNumber: Int,
    val linePreview: String
)

data class CodeSnippetItem(
    val label: String,
    val insertText: String
)

/**
 * Lightweight, strictly offline static analyzer, unified line diff calculator,
 * project-wide search, and language-aware snippet helper for Coding Studio.
 */
object CodeDiagnosticsAndDiff {

    private val htmlVoidTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr", "!doctype"
    )

    fun analyzeProject(files: List<StudioFile>): List<CodeDiagnostic> {
        val results = mutableListOf<CodeDiagnostic>()
        for (file in files) {
            if (file.content.length > 200_000) continue
            val lang = CodeLanguage.fromFilePath(file.path)
            when (lang) {
                CodeLanguage.JSON -> checkJson(file, results)
                CodeLanguage.HTML -> checkHtml(file, results)
                CodeLanguage.CSS -> checkBrackets(file, checkParens = true, checkSquare = true, out = results)
                CodeLanguage.JAVASCRIPT -> {
                    checkBrackets(file, checkParens = true, checkSquare = true, out = results)
                    checkJsHints(file, results)
                }
                CodeLanguage.KOTLIN -> {
                    checkBrackets(file, checkParens = true, checkSquare = true, out = results)
                    checkKotlinHints(file, results)
                }
                CodeLanguage.PYTHON -> checkPython(file, results)
                CodeLanguage.XML -> checkXmlBasic(file, results)
                CodeLanguage.PLAIN -> Unit
            }
            if (results.size >= 120) break
        }
        return results.sortedWith(compareBy<CodeDiagnostic> { it.severity.ordinal }.thenBy { it.filePath }.thenBy { it.line })
    }

    private fun checkJson(file: StudioFile, out: MutableList<CodeDiagnostic>) {
        val trimmed = file.content.trim()
        if (trimmed.isEmpty()) {
            out += CodeDiagnostic(file.path, 1, DiagnosticSeverity.WARNING, "ملف JSON فارغ.")
            return
        }
        try {
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val charIdx = Regex("character (\\d+)").find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val line = if (charIdx in 0..trimmed.length) trimmed.substring(0, charIdx).count { it == '\n' } + 1 else 1
            out += CodeDiagnostic(file.path, line, DiagnosticSeverity.ERROR, "صيغة JSON غير صالحة: ${msg.take(120)}")
        }
    }

    private fun checkHtml(file: StudioFile, out: MutableList<CodeDiagnostic>) {
        val content = file.content
        if (content.contains("<html", ignoreCase = true) && !content.contains("viewport", ignoreCase = true)) {
            out += CodeDiagnostic(file.path, 1, DiagnosticSeverity.WARNING, "يُفضّل إضافة وسم meta viewport لتوافق الشاشات الصغيرة.")
        }
        // Strip script/style blocks and HTML comments before tag balance scan
        val cleaned = content
            .replace(Regex("<!--[\\s\\S]*?-->")) { m -> "\n".repeat(m.value.count { it == '\n' }) }
            .replace(Regex("<(script|style)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)) { m ->
                "\n".repeat(m.value.count { it == '\n' })
            }

        val tagRegex = Regex("<(/?)(!doctype|[a-zA-Z][a-zA-Z0-9:-]*)([^>]*)>", RegexOption.IGNORE_CASE)
        val stack = ArrayDeque<Pair<String, Int>>()
        for (m in tagRegex.findAll(cleaned)) {
            val isClosing = m.groupValues[1] == "/"
            val tagName = m.groupValues[2].lowercase()
            val attrs = m.groupValues[3]
            val isSelfClosing = attrs.trimEnd().endsWith("/") || tagName in htmlVoidTags
            if (isSelfClosing) continue
            val line = cleaned.substring(0, m.range.first).count { it == '\n' } + 1
            if (!isClosing) {
                stack.push(tagName to line)
            } else {
                if (stack.isEmpty()) {
                    out += CodeDiagnostic(file.path, line, DiagnosticSeverity.ERROR, "وسم إغلاق </$tagName> بدون وسم فتح مطابق.")
                } else {
                    val top = stack.peek()
                    if (top != null && top.first == tagName) {
                        stack.pop()
                    } else if (top != null) {
                        val found = stack.firstOrNull { it.first == tagName }
                        if (found != null) {
                            while (stack.isNotEmpty() && stack.peek()?.first != tagName) {
                                val unclosed = stack.pop()
                                out += CodeDiagnostic(file.path, unclosed.second, DiagnosticSeverity.ERROR, "الوسم <${unclosed.first}> غير مغلق قبل </$tagName>.")
                            }
                            if (stack.isNotEmpty()) stack.pop()
                        } else {
                            out += CodeDiagnostic(file.path, line, DiagnosticSeverity.ERROR, "وسم إغلاق غير متطابق </$tagName> (المتوقع </${top.first}>).")
                        }
                    }
                }
            }
        }
        while (stack.isNotEmpty()) {
            val unclosed = stack.pop()
            out += CodeDiagnostic(file.path, unclosed.second, DiagnosticSeverity.ERROR, "الوسم <${unclosed.first}> مفتوح بدون إغلاق.")
        }
    }

    private fun checkXmlBasic(file: StudioFile, out: MutableList<CodeDiagnostic>) {
        val cleaned = file.content
            .replace(Regex("<!--[\\s\\S]*?-->")) { m -> "\n".repeat(m.value.count { it == '\n' }) }
            .replace(Regex("<\\?[\\s\\S]*?\\?>")) { m -> "\n".repeat(m.value.count { it == '\n' }) }
        val tagRegex = Regex("<(/?)([a-zA-Z_][a-zA-Z0-9:._-]*)([^>]*)>")
        val stack = ArrayDeque<Pair<String, Int>>()
        for (m in tagRegex.findAll(cleaned)) {
            val isClosing = m.groupValues[1] == "/"
            val name = m.groupValues[2]
            val attrs = m.groupValues[3]
            if (attrs.trimEnd().endsWith("/")) continue
            val line = cleaned.substring(0, m.range.first).count { it == '\n' } + 1
            if (!isClosing) stack.push(name to line)
            else if (stack.peek()?.first != name) {
                out += CodeDiagnostic(file.path, line, DiagnosticSeverity.ERROR, "وسم XML غير متطابق </$name>.")
                if (stack.any { it.first == name }) {
                    while (stack.isNotEmpty() && stack.peek()?.first != name) stack.pop()
                    if (stack.isNotEmpty()) stack.pop()
                }
            } else {
                stack.pop()
            }
        }
        while (stack.isNotEmpty()) {
            val u = stack.pop()
            out += CodeDiagnostic(file.path, u.second, DiagnosticSeverity.ERROR, "وسم XML <${u.first}> غير مغلق.")
        }
    }

    private fun checkBrackets(
        file: StudioFile,
        checkParens: Boolean,
        checkSquare: Boolean,
        out: MutableList<CodeDiagnostic>
    ) {
        val text = file.content
        val stack = ArrayDeque<Pair<Char, Int>>()
        var line = 1
        var i = 0
        var inSingle = false
        var inDouble = false
        var inTemplate = false
        var inLineComment = false
        var inBlockComment = false
        val isCss = file.path.endsWith(".css", true) || file.path.endsWith(".scss", true)

        while (i < text.length) {
            val c = text[i]
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'
            if (c == '\n') {
                line++
                inLineComment = false
                i++
                continue
            }
            if (inLineComment) {
                i++
                continue
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false
                    i += 2
                } else {
                    i++
                }
                continue
            }
            if (inSingle) {
                if (c == '\\') i += 2 else { if (c == '\'') inSingle = false; i++ }
                continue
            }
            if (inDouble) {
                if (c == '\\') i += 2 else { if (c == '"') inDouble = false; i++ }
                continue
            }
            if (inTemplate) {
                if (c == '\\') i += 2 else { if (c == '`') inTemplate = false; i++ }
                continue
            }

            if (!isCss && c == '/' && next == '/') {
                inLineComment = true
                i += 2
                continue
            }
            if (c == '/' && next == '*') {
                inBlockComment = true
                i += 2
                continue
            }
            if (c == '\'') { inSingle = true; i++; continue }
            if (c == '"') { inDouble = true; i++; continue }
            if (c == '`' && !isCss) { inTemplate = true; i++; continue }

            when (c) {
                '{' -> stack.push('}' to line)
                '(' -> if (checkParens) stack.push(')' to line)
                '[' -> if (checkSquare) stack.push(']' to line)
                '}', ')', ']' -> {
                    val shouldTrack = c == '}' || (c == ')' && checkParens) || (c == ']' && checkSquare)
                    if (shouldTrack) {
                        if (stack.peek()?.first != c) {
                            out += CodeDiagnostic(file.path, line, DiagnosticSeverity.ERROR, "قوس إغلاق غير متطابق «$c».")
                        } else {
                            stack.pop()
                        }
                    }
                }
            }
            i++
        }
        if (inBlockComment) {
            out += CodeDiagnostic(file.path, line, DiagnosticSeverity.ERROR, "تعليق متعدد الأسطر /* غير مغلق.")
        }
        while (stack.isNotEmpty()) {
            val (expected, openLine) = stack.pop()
            out += CodeDiagnostic(file.path, openLine, DiagnosticSeverity.ERROR, "قوس مفتوح ينقصه الإغلاق «$expected».")
        }
    }

    private fun checkJsHints(file: StudioFile, out: MutableList<CodeDiagnostic>) {
        file.content.lines().forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.startsWith("//")) return@forEachIndexed
            if (trimmed.contains("eval(")) {
                out += CodeDiagnostic(file.path, idx + 1, DiagnosticSeverity.WARNING, "يُحذّر من استخدام eval() لأسباب أمنية.")
            }
            if (trimmed.contains("innerHTML") && trimmed.contains("=")) {
                out += CodeDiagnostic(file.path, idx + 1, DiagnosticSeverity.WARNING, "تحقق من تعقيم المدخلات عند الكتابة إلى innerHTML أو استخدم textContent.")
            }
        }
    }

    private fun checkKotlinHints(file: StudioFile, out: MutableList<CodeDiagnostic>) {
        if (file.path.endsWith(".kt") && !file.path.endsWith(".kts")) {
            val firstNonComment = file.content.lines().firstOrNull {
                val t = it.trim()
                t.isNotEmpty() && !t.startsWith("//") && !t.startsWith("/*") && !t.startsWith("*")
            }.orEmpty()
            if (!firstNonComment.startsWith("package ")) {
                out += CodeDiagnostic(file.path, 1, DiagnosticSeverity.WARNING, "يُفضّل وجود تصريح package في بداية ملف Kotlin.")
            }
        }
    }

    private fun checkPython(file: StudioFile, out: MutableList<CodeDiagnostic>) {
        val blockStarters = Regex("^(def|class|if|elif|else|for|while|try|except|finally|with)\\b.*")
        file.content.lines().forEachIndexed { idx, raw ->
            val codeOnly = raw.substringBefore('#').trim()
            if (codeOnly.isEmpty()) return@forEachIndexed
            if (blockStarters.matches(codeOnly) && !codeOnly.endsWith(":") && !codeOnly.endsWith("\\") && !codeOnly.endsWith("(") && !codeOnly.endsWith("[")) {
                out += CodeDiagnostic(file.path, idx + 1, DiagnosticSeverity.ERROR, "ينقص السطر نقطتان رأسيتان «:» في نهاية عبارة الكتلة.")
            }
            if (raw.contains('\t') && raw.startsWith(" ")) {
                out += CodeDiagnostic(file.path, idx + 1, DiagnosticSeverity.WARNING, "تم خلط المسافات وعلامات الجدولة (Tab) في المسافة البادئة.")
            }
        }
    }

    fun searchInProject(files: List<StudioFile>, query: String, maxMatches: Int = 80): List<ProjectSearchMatch> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val matches = mutableListOf<ProjectSearchMatch>()
        for (file in files) {
            file.content.lines().forEachIndexed { idx, line ->
                if (line.contains(q, ignoreCase = true)) {
                    matches += ProjectSearchMatch(
                        filePath = file.path,
                        lineNumber = idx + 1,
                        linePreview = line.trim().take(120)
                    )
                    if (matches.size >= maxMatches) return matches
                }
            }
        }
        return matches
    }

    /**
     * Computes a readable line-by-line unified diff using LCS for moderate files and
     * a fast linear fallback for very large files to avoid excessive memory/CPU use.
     */
    fun computeUnifiedDiff(before: String, after: String, maxLcsLines: Int = 350): List<DiffLine> {
        val a = if (before.isEmpty()) emptyList() else before.lines()
        val b = if (after.isEmpty()) emptyList() else after.lines()
        if (a == b) {
            return a.mapIndexed { i, t -> DiffLine(DiffLineType.SAME, i + 1, i + 1, t) }
        }
        if (a.size > maxLcsLines || b.size > maxLcsLines) {
            return computeLinearDiff(a, b)
        }
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) dp[i + 1][j + 1] + 1
                else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = ArrayList<DiffLine>(n + m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    out += DiffLine(DiffLineType.SAME, i + 1, j + 1, a[i])
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += DiffLine(DiffLineType.REMOVED, i + 1, null, a[i])
                    i++
                }
                else -> {
                    out += DiffLine(DiffLineType.ADDED, null, j + 1, b[j])
                    j++
                }
            }
        }
        while (i < n) {
            out += DiffLine(DiffLineType.REMOVED, i + 1, null, a[i])
            i++
        }
        while (j < m) {
            out += DiffLine(DiffLineType.ADDED, null, j + 1, b[j])
            j++
        }
        return out
    }

    private fun computeLinearDiff(a: List<String>, b: List<String>): List<DiffLine> {
        val out = ArrayList<DiffLine>()
        val max = maxOf(a.size, b.size)
        for (idx in 0 until max) {
            val old = a.getOrNull(idx)
            val nw = b.getOrNull(idx)
            when {
                old == nw && old != null -> out += DiffLine(DiffLineType.SAME, idx + 1, idx + 1, old)
                else -> {
                    if (old != null) out += DiffLine(DiffLineType.REMOVED, idx + 1, null, old)
                    if (nw != null) out += DiffLine(DiffLineType.ADDED, null, idx + 1, nw)
                }
            }
        }
        return out
    }

    fun autocompleteSnippets(language: CodeLanguage): List<CodeSnippetItem> = when (language) {
        CodeLanguage.HTML -> listOf(
            CodeSnippetItem("section", "\n<section class=\"card\">\n  <h2>عنوان</h2>\n  <p>محتوى القسم</p>\n</section>"),
            CodeSnippetItem("button", "\n<button type=\"button\" id=\"btn\">إجراء</button>"),
            CodeSnippetItem("input", "\n<input type=\"text\" placeholder=\"أدخل النص...\" />"),
            CodeSnippetItem("img", "\n<img src=\"\" alt=\"وصف الصورة\" />"),
            CodeSnippetItem("a", "<a href=\"#\">رابط</a>")
        )
        CodeLanguage.CSS -> listOf(
            CodeSnippetItem("flex", "\ndisplay: flex;\nalign-items: center;\njustify-content: space-between;\ngap: 12px;"),
            CodeSnippetItem("grid", "\ndisplay: grid;\ngrid-template-columns: repeat(auto-fit, minmax(180px, 1fr));\ngap: 12px;"),
            CodeSnippetItem("card", "\n.box {\n  background: #141c27;\n  border-radius: 14px;\n  padding: 16px;\n}"),
            CodeSnippetItem("media", "\n@media (max-width: 600px) {\n  body { padding: 12px; }\n}")
        )
        CodeLanguage.JAVASCRIPT -> listOf(
            CodeSnippetItem("fn", "\nfunction handleAction(value) {\n  console.log(value);\n}"),
            CodeSnippetItem("onClick", "\ndocument.getElementById(\"btn\")?.addEventListener(\"click\", () => {\n  \n});"),
            CodeSnippetItem("fetch", "\nasync function loadData(url) {\n  const res = await fetch(url);\n  return res.json();\n}"),
            CodeSnippetItem("log", "\nconsole.log();")
        )
        CodeLanguage.KOTLIN -> listOf(
            CodeSnippetItem("@Composable", "\n@Composable\nfun NewSection() {\n    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {\n        Text(\"مرحباً\")\n    }\n}"),
            CodeSnippetItem("state", "\nvar value by remember { mutableStateOf(\"\") }"),
            CodeSnippetItem("Button", "\nButton(onClick = { }) {\n    Text(\"تنفيذ\")\n}"),
            CodeSnippetItem("data class", "\ndata class Item(val id: String, val title: String)")
        )
        CodeLanguage.PYTHON -> listOf(
            CodeSnippetItem("def", "\ndef process(data):\n    return data\n"),
            CodeSnippetItem("for", "\nfor item in items:\n    print(item)\n"),
            CodeSnippetItem("try", "\ntry:\n    pass\nexcept Exception as e:\n    print(e)\n")
        )
        CodeLanguage.JSON -> listOf(
            CodeSnippetItem("pair", "\n\"key\": \"value\""),
            CodeSnippetItem("array", "\n\"items\": []")
        )
        CodeLanguage.XML -> listOf(
            CodeSnippetItem("string", "\n<string name=\"key\">نص</string>")
        )
        CodeLanguage.PLAIN -> listOf(
            CodeSnippetItem("# heading", "\n## عنوان جديد\n")
        )
    }

    fun formatOfflineDiagnosticSummary(projectName: String, diagnostics: List<CodeDiagnostic>): String {
        val errors = diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
        val warnings = diagnostics.filter { it.severity == DiagnosticSeverity.WARNING }
        return buildString {
            appendLine("لا يوجد اتصال نشط بالإنترنت حالياً؛ تم تشغيل الفحص البرمجي المحلي لمشروع «$projectName»:")
            appendLine("• الأخطاء المكتشفة: ${errors.size} | التحذيرات: ${warnings.size}")
            if (diagnostics.isEmpty()) {
                appendLine("• لم يُرصد أي خلل بنيوي واضح (الأقواس ووسوم HTML/XML وصيغة JSON سليمة).")
            } else {
                diagnostics.take(8).forEach { d ->
                    appendLine("• [${d.severity.arabicLabel}] ${d.filePath}:${d.line} — ${d.messageAr}")
                }
                if (diagnostics.size > 8) {
                    appendLine("• ...وغيرها (${diagnostics.size - 8} ملاحظات إضافية) — افتح تبويب «الملفات» لمراجعتها كلها.")
                }
            }
            appendLine("\nملاحظة: لتوليد أو إعادة كتابة ملفات متعددة بالذكاء الاصطناعي، فعّل الإنترنت أو اربط خادم نماذج محلي يعمل على جهازك (مثل http://127.0.0.1:11434/v1) من زر «ربط نموذج محلي/مستقل».")
        }.trim()
    }
}
