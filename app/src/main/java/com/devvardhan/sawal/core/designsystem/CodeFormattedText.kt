package com.devvardhan.sawal.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle

sealed interface QuestionSegment {
    data class Prose(val text: String) : QuestionSegment
    data class Code(val code: String, val language: String? = null) : QuestionSegment
}

object CodeMarkdownParser {
    private val fenceRegex = Regex("""```([A-Za-z0-9_+-]*)[ \t]*\r?\n([\s\S]*?)```""")

    fun parse(input: String): List<QuestionSegment> {
        if (!input.contains("```")) {
            return if (input.isEmpty()) emptyList() else listOf(QuestionSegment.Prose(input))
        }
        val result = mutableListOf<QuestionSegment>()
        var cursor = 0
        for (match in fenceRegex.findAll(input)) {
            if (match.range.first > cursor) {
                val prose = input.substring(cursor, match.range.first).trim('\r', '\n')
                if (prose.isNotBlank()) {
                    result += QuestionSegment.Prose(prose)
                }
            }
            val lang = match.groupValues[1].trim().ifEmpty { null }
            val code = match.groupValues[2].trimEnd('\r', '\n')
            result += QuestionSegment.Code(code = code, language = lang)
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            val tail = input.substring(cursor).trim('\r', '\n')
            if (tail.isNotBlank()) {
                result += QuestionSegment.Prose(tail)
            }
        }
        return result
    }

    fun buildInlineCodeAnnotatedString(
        text: String,
        inlineCodeBg: Color,
        inlineCodeFg: Color,
    ): AnnotatedString {
        if (!text.contains('`')) return AnnotatedString(text)
        val inlineRegex = Regex("""`([^`\r\n]+)`""")
        return buildAnnotatedString {
            var cursor = 0
            for (match in inlineRegex.findAll(text)) {
                if (match.range.first > cursor) {
                    append(text.substring(cursor, match.range.first))
                }
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = inlineCodeBg,
                        color = inlineCodeFg,
                    ),
                ) {
                    append(" ${match.groupValues[1]} ")
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
}

@Composable
fun FormattedQuestionText(
    text: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleLarge,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val neo = SawalTheme.neo
    val segments = remember(text) { CodeMarkdownParser.parse(text) }
    val inlineBg = neo.codeBackground
    val inlineFg = neo.codeText

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SawalSpacing.md),
    ) {
        segments.forEach { segment ->
            when (segment) {
                is QuestionSegment.Prose -> {
                    val annotated = remember(segment.text, inlineBg, inlineFg) {
                        CodeMarkdownParser.buildInlineCodeAnnotatedString(
                            text = segment.text,
                            inlineCodeBg = inlineBg,
                            inlineCodeFg = inlineFg,
                        )
                    }
                    Text(
                        text = annotated,
                        style = textStyle,
                        color = textColor,
                    )
                }
                is QuestionSegment.Code -> {
                    CodeBlock(code = segment.code)
                }
            }
        }
    }
}
