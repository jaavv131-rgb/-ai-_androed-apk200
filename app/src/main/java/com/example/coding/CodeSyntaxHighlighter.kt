package com.example.coding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

enum class CodeLanguage(val displayLabel: String) {
    KOTLIN("Kotlin"),
    JAVASCRIPT("JS / TS"),
    HTML("HTML"),
    CSS("CSS"),
    PYTHON("Python"),
    JSON("JSON"),
    XML("XML"),
    PLAIN("Text");

    companion object {
        fun fromFilePath(path: String?): CodeLanguage {
            val lower = path?.lowercase().orEmpty()
            return when {
                lower.endsWith(".kt") || lower.endsWith(".kts") || lower.endsWith(".java") -> KOTLIN
                lower.endsWith(".js") || lower.endsWith(".jsx") || lower.endsWith(".ts") || lower.endsWith(".tsx") -> JAVASCRIPT
                lower.endsWith(".html") || lower.endsWith(".htm") -> HTML
                lower.endsWith(".css") || lower.endsWith(".scss") -> CSS
                lower.endsWith(".py") -> PYTHON
                lower.endsWith(".json") -> JSON
                lower.endsWith(".xml") -> XML
                else -> PLAIN
            }
        }
    }
}

object CodeSyntaxHighlighter {
    private val colorKeyword = Color(0xFF34D399)
    private val colorString = Color(0xFFFBBF24)
    private val colorComment = Color(0xFF6B7280)
    private val colorNumber = Color(0xFF60A5FA)
    private val colorTagOrAnnotation = Color(0xFFA78BFA)

    private val kotlinKeywords = Regex(
        "\\b(package|import|class|interface|object|data|sealed|enum|fun|val|var|if|else|when|for|while|return|suspend|private|public|internal|override|companion|true|false|null|try|catch|finally|throw|remember|LaunchedEffect|Composable)\\b"
    )
    private val jsKeywords = Regex(
        "\\b(const|let|var|function|return|if|else|for|while|switch|case|break|async|await|import|export|default|class|new|try|catch|true|false|null|undefined|document|window|console)\\b"
    )
    private val pythonKeywords = Regex(
        "\\b(def|class|return|if|elif|else|for|while|in|import|from|as|with|try|except|finally|raise|True|False|None|and|or|not|async|await|lambda|print)\\b"
    )
    private val cssPropertyRegex = Regex("([a-zA-Z-]+)\\s*:")
    private val tagRegex = Regex("</?[A-Za-z0-9:_-]+|/>|>")
    private val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'|`[^`]*`")
    private val numberRegex = Regex("\\b\\d+(?:\\.\\d+)?\\b")
    private val annotationRegex = Regex("@[A-Za-z_][A-Za-z0-9_]*")
    private val lineCommentRegex = Regex("//[^\\n]*|#[^\\n]*")
    private val blockCommentRegex = Regex("/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->")

    fun highlight(code: String, language: CodeLanguage, highlightQuery: String = ""): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        // Cap highlighting pass at 24k chars for snappy typing on very large files
        val scopeText = if (code.length <= 24_000) code else code.substring(0, 24_000)
        return buildAnnotatedString {
            append(code)
            when (language) {
                CodeLanguage.KOTLIN -> {
                    applyRegex(scopeText, kotlinKeywords, SpanStyle(color = colorKeyword, fontWeight = FontWeight.SemiBold))
                    applyRegex(scopeText, annotationRegex, SpanStyle(color = colorTagOrAnnotation))
                }
                CodeLanguage.JAVASCRIPT -> {
                    applyRegex(scopeText, jsKeywords, SpanStyle(color = colorKeyword, fontWeight = FontWeight.SemiBold))
                }
                CodeLanguage.PYTHON -> {
                    applyRegex(scopeText, pythonKeywords, SpanStyle(color = colorKeyword, fontWeight = FontWeight.SemiBold))
                    applyRegex(scopeText, annotationRegex, SpanStyle(color = colorTagOrAnnotation))
                }
                CodeLanguage.HTML, CodeLanguage.XML -> {
                    applyRegex(scopeText, tagRegex, SpanStyle(color = colorKeyword, fontWeight = FontWeight.SemiBold))
                }
                CodeLanguage.CSS -> {
                    applyRegex(scopeText, cssPropertyRegex, SpanStyle(color = colorTagOrAnnotation))
                }
                CodeLanguage.JSON -> {
                    applyRegex(scopeText, Regex("\"[^\"]+\"\\s*:"), SpanStyle(color = colorTagOrAnnotation))
                    applyRegex(scopeText, Regex("\\b(true|false|null)\\b"), SpanStyle(color = colorKeyword))
                }
                CodeLanguage.PLAIN -> Unit
            }

            applyRegex(scopeText, numberRegex, SpanStyle(color = colorNumber))
            applyRegex(scopeText, stringRegex, SpanStyle(color = colorString))
            applyRegex(scopeText, lineCommentRegex, SpanStyle(color = colorComment))
            applyRegex(scopeText, blockCommentRegex, SpanStyle(color = colorComment))

            if (highlightQuery.isNotBlank()) {
                val q = highlightQuery.trim()
                var startIdx = 0
                while (startIdx < scopeText.length) {
                    val found = scopeText.indexOf(q, startIdx, ignoreCase = true)
                    if (found < 0) break
                    addStyle(
                        SpanStyle(
                            background = Color(0xFF10B981).copy(alpha = 0.35f),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        ),
                        found,
                        found + q.length
                    )
                    startIdx = found + q.length.coerceAtLeast(1)
                }
            }
        }
    }

    private fun AnnotatedString.Builder.applyRegex(text: String, regex: Regex, style: SpanStyle) {
        regex.findAll(text).forEach { match ->
            if (match.range.first <= match.range.last && match.range.last < text.length) {
                addStyle(style, match.range.first, match.range.last + 1)
            }
        }
    }
}

class SyntaxHighlightVisualTransformation(
    private val language: CodeLanguage,
    private val searchQuery: String = ""
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        return TransformedText(
            text = CodeSyntaxHighlighter.highlight(text.text, language, searchQuery),
            offsetMapping = OffsetMapping.Identity
        )
    }
}
