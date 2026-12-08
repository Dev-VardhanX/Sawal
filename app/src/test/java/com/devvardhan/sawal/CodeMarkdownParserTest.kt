package com.devvardhan.sawal

import com.devvardhan.sawal.core.designsystem.CodeMarkdownParser
import com.devvardhan.sawal.core.designsystem.QuestionSegment
import com.devvardhan.sawal.domain.importer.DocumentReadResult
import com.devvardhan.sawal.domain.importer.ImportBlock
import com.devvardhan.sawal.domain.importer.QuestionImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeMarkdownParserTest {

    @Test
    fun `parses prose and fenced code block`() {
        val input = "What does this C snippet do?\n```c\nint *p = malloc(4);\nif (p == NULL) return 1;\n```\nChoose one:"
        val segments = CodeMarkdownParser.parse(input)
        assertEquals(3, segments.size)
        assertEquals(QuestionSegment.Prose("What does this C snippet do?"), segments[0])
        assertEquals(
            QuestionSegment.Code("int *p = malloc(4);\nif (p == NULL) return 1;", "c"),
            segments[1],
        )
        assertEquals(QuestionSegment.Prose("Choose one:"), segments[2])
    }

    @Test
    fun `import parser keeps code fence verbatim even if lines look like options or question numbers`() {
        val raw = """
            1. What is printed by the following C code?
            ```c
            1. printf("A) hello");
            B) printf("world");
            ```
            A) hello
            B) world
            C) hello world
            D) Compile error
            Ans: D
        """.trimIndent()

        val outcome = QuestionImportParser.parse(
            source = DocumentReadResult(blocks = listOf(ImportBlock.Paragraph(raw))),
            existingBank = emptyList(),
        )
        assertEquals(1, outcome.drafts.size)
        val q = outcome.drafts.first()
        assertTrue(q.body.contains("1. printf(\"A) hello\");"))
        assertTrue(q.body.contains("B) printf(\"world\");"))
        assertEquals(4, q.options.size)
        assertEquals(3, q.correctIndex)
    }
}
