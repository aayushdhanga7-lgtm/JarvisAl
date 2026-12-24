package com.jarvis.assistant.ui.coding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

private val COMMON_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum", "override",
    "suspend", "return", "if", "else", "when", "for", "while", "do", "try", "catch", "finally",
    "import", "package", "private", "public", "protected", "internal", "companion", "const",
    "def", "lambda", "async", "await", "yield", "from", "as", "with", "pass", "break", "continue",
    "function", "let", "export", "default", "new", "this", "super", "extends", "implements",
    "struct", "typedef", "int", "float", "double", "char", "void", "bool", "boolean", "string",
    "String", "true", "false", "null", "None", "True", "False", "select", "SELECT", "FROM",
    "WHERE", "INSERT", "UPDATE", "DELETE", "CREATE", "TABLE", "echo", "fi", "done", "then", "esac"
)

/**
 * Pure monochrome contrast/weight syntax highlighter for the Coding Workspace.
 * Uses brightness, font weight, and italic style — zero neon colors.
 */
fun highlightMonochromeCode(
    code: String,
    primaryColor: Color,
    secondaryColor: Color,
    mutedColor: Color
): AnnotatedString {
    return buildAnnotatedString {
        append(code)
        val len = code.length
        var i = 0
        while (i < len) {
            val ch = code[i]

            // Single-line comments (// or #)
            if ((ch == '/' && i + 1 < len && code[i + 1] == '/') ||
                (ch == '#' && (i == 0 || code[i - 1] == '\n' || code[i - 1] == ' ' || code[i - 1] == '\t'))
            ) {
                val end = code.indexOf('\n', i).let { if (it == -1) len else it }
                addStyle(
                    SpanStyle(color = mutedColor, fontStyle = FontStyle.Italic),
                    i,
                    end
                )
                i = end
                continue
            }

            // Block comments /* ... */
            if (ch == '/' && i + 1 < len && code[i + 1] == '*') {
                val end = code.indexOf("*/", i + 2).let { if (it == -1) len else it + 2 }
                addStyle(
                    SpanStyle(color = mutedColor, fontStyle = FontStyle.Italic),
                    i,
                    end
                )
                i = end
                continue
            }

            // Strings "..." or '...'
            if (ch == '"' || ch == '\'') {
                val quote = ch
                var j = i + 1
                while (j < len) {
                    if (code[j] == '\\' && j + 1 < len) {
                        j += 2
                        continue
                    }
                    if (code[j] == quote) {
                        j++
                        break
                    }
                    j++
                }
                addStyle(SpanStyle(color = secondaryColor), i, j.coerceAtMost(len))
                i = j
                continue
            }

            // Numbers
            if (ch.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit())) {
                var j = i + 1
                while (j < len && (code[j].isDigit() || code[j] == '.' || code[j] == '_')) j++
                addStyle(SpanStyle(color = secondaryColor, fontWeight = FontWeight.Medium), i, j)
                i = j
                continue
            }

            // Identifiers / Keywords
            if (ch.isLetter() || ch == '_') {
                var j = i + 1
                while (j < len && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                val word = code.substring(i, j)
                if (word in COMMON_KEYWORDS) {
                    addStyle(
                        SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold),
                        i,
                        j
                    )
                }
                i = j
                continue
            }

            i++
        }
    }
}
