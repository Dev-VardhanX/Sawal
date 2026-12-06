package com.devvardhan.sawal.domain.importer

import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

class QuestionImportFixturesTest {

    private fun resourceStream(name: String) =
        requireNotNull(javaClass.getResourceAsStream("/import/$name")) {
            "Missing test resource /import/$name"
        }

    private fun readTextResource(name: String): String =
        resourceStream(name).bufferedReader(Charsets.UTF_8).readText()

    @Test
    fun `01 clean ABCD fixture parses all 4 questions, answers, explanations, and smart locks`() {
        val read = TextBlockReader.read(readTextResource("01_clean_abcd.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(4, outcome.drafts.size)
        assertEquals(listOf(2, 2, 3, 2), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady })
        assertFalse(outcome.drafts[0].lockOptionOrder)
        assertFalse(outcome.drafts[1].lockOptionOrder)
        assertTrue(outcome.drafts[2].lockOptionOrder) // "All of the above"
        assertTrue(outcome.drafts[3].lockOptionOrder) // "Both A and B"
        assertTrue(outcome.drafts[0].explanation.contains("Round Robin"))
        assertTrue(outcome.drafts[1].explanation.contains("FIFO"))
    }

    @Test
    fun `02 word auto-numbered docx reconstructs w_numPr lists, counts skipped image, and detects answers`() {
        val read = resourceStream("02_word_auto_numbered.docx").use { DocxBlockReader.read(it) }
        val outcome = QuestionImportParser.parse(read)

        assertEquals(1, read.imagesSkipped)
        assertEquals(1, outcome.imagesSkipped)
        assertEquals(3, outcome.drafts.size)
        assertEquals(listOf(1, 2, 1), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady && it.options.size == 4 })
    }

    @Test
    fun `03 answer key at end matches all 3 questions accurately`() {
        val read = TextBlockReader.read(readTextResource("03_answer_key_at_end.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(3, outcome.drafts.size)
        assertEquals(listOf(1, 2, 0), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady })
    }

    @Test
    fun `04 word bold underline color docx detects single styled options and ignores all-bold template`() {
        val read = resourceStream("04_word_bold_underline_correct.docx").use { DocxBlockReader.read(it) }
        val outcome = QuestionImportParser.parse(read)

        assertEquals(4, outcome.drafts.size)
        assertEquals(listOf(2, 0, 3, 2), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady })
    }

    @Test
    fun `05 word table layout handles reordered columns and synonym headers`() {
        val read = resourceStream("05_word_table_layout.docx").use { DocxBlockReader.read(it) }
        val outcome = QuestionImportParser.parse(read)

        assertEquals(2, outcome.drafts.size)
        assertEquals(listOf(1, 2), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts[0].lockOptionOrder) // Option D is "None of the above"
        assertFalse(outcome.drafts[1].lockOptionOrder)
        assertTrue(outcome.drafts[0].explanation.contains("one cache line"))
    }

    @Test
    fun `06 inline options on one line splits all 3 questions cleanly`() {
        val read = TextBlockReader.read(readTextResource("06_inline_options_one_line.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(3, outcome.drafts.size)
        assertEquals(listOf(1, 2, 3), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.options.size == 4 && it.isReady })
    }

    @Test
    fun `07 messy mixed formats parses multiline stem, bullets, tick, star, numeric options, and correct tag`() {
        val read = TextBlockReader.read(readTextResource("07_messy_mixed_formats.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(3, outcome.drafts.size)
        assertEquals(listOf(2, 2, 2), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady && it.options.size == 4 })
        assertEquals("Starvation", outcome.drafts[0].options[2])
        assertEquals("DROP", outcome.drafts[1].options[2])
        assertEquals("255.255.255.0", outcome.drafts[2].options[2])
        assertTrue(outcome.drafts[0].body.contains("deadlock"))
        assertTrue(outcome.drafts[0].explanation.contains("indefinite postponement"))
    }

    @Test
    fun `08 hindi sample parses Devanagari questions, Hindi answers, explanations, and Hindi smart locks`() {
        val read = TextBlockReader.read(readTextResource("08_hindi_sample.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(3, outcome.drafts.size)
        assertEquals(listOf(1, 3, 2), outcome.drafts.map { it.correctIndex })
        assertFalse(outcome.drafts[0].lockOptionOrder)
        assertTrue(outcome.drafts[1].lockOptionOrder) // "उपरोक्त सभी"
        assertTrue(outcome.drafts[2].lockOptionOrder) // "इनमें से कोई नहीं"
        assertTrue(outcome.drafts[0].explanation.contains("26 जनवरी"))
    }

    @Test
    fun `09 ambiguous answers fixture flags both questions as ambiguous and excludes them`() {
        val read = TextBlockReader.read(readTextResource("09_ambiguous_answers.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(2, outcome.drafts.size)
        assertTrue(outcome.drafts.all { ImportIssue.AMBIGUOUS_ANSWER in it.issues })
        assertTrue(outcome.drafts.all { it.correctIndex == null && !it.isReady && !it.isIncluded })
    }

    @Test
    fun `10 five options fixture retains all 5 options and flags MORE_THAN_FOUR_OPTIONS`() {
        val read = TextBlockReader.read(readTextResource("10_five_options.txt"))
        val outcome = QuestionImportParser.parse(read)

        assertEquals(2, outcome.drafts.size)
        assertTrue(outcome.drafts.all { it.options.size == 5 })
        assertTrue(outcome.drafts.all { ImportIssue.MORE_THAN_FOUR_OPTIONS in it.issues })
        assertTrue(outcome.drafts.all { !it.isReady && !it.isIncluded })
    }

    @Test
    fun `11 clean text layer pdf extracts via PdfBox and parses all 3 questions accurately`() {
        val text = resourceStream("11_clean_text_layer.pdf").use { stream ->
            PDDocument.load(stream).use { doc ->
                PDFTextStripper().apply { sortByPosition = true }.getText(doc)
            }
        }
        val read = TextBlockReader.read(text)
        val outcome = QuestionImportParser.parse(read)

        assertEquals(3, outcome.drafts.size)
        assertEquals(listOf(1, 2, 0), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady })
    }

    @Test
    fun `12 scanned-style png image exists as readable raster and OCR lines parse cleanly`() {
        val buffered = resourceStream("12_scanned_style.png").use { ImageIO.read(it) }
        assertTrue(buffered.width == 1000 && buffered.height == 760)

        // Simulate visual OCR lines matching the generated PNG text
        val ocrLines = """
            1. Which unit executes arithmetic instructions?
            A) Control Unit
            B) ALU
            C) Cache
            D) Bus
            Ans: B

            2. How many bits make one byte?
            A) 4
            B) 8
            C) 16
            D) 32
            Ans: B
        """.trimIndent()
        val outcome = QuestionImportParser.parse(TextBlockReader.read(ocrLines))
        assertEquals(2, outcome.drafts.size)
        assertEquals(listOf(1, 1), outcome.drafts.map { it.correctIndex })
        assertTrue(outcome.drafts.all { it.isReady })
    }

    @Test
    fun `detects duplicate questions inside file and against existing subject bank`() {
        val existing = Question(
            id = "q-existing",
            subjectId = "sub-1",
            unitId = "u-1",
            body = "What is the time complexity of binary search?",
            imagePath = null,
            type = QuestionType.SINGLE,
            timeLimitSec = null,
            lockOptionOrder = false,
            createdBy = "fac-1",
            removed = false,
            updatedAt = "",
            options = listOf(
                QuestionOption("o1", "q-existing", "O(1)", null, 0),
                QuestionOption("o2", "q-existing", "O(log n)", null, 1),
            ),
        )
        val input = """
            1.  What is the   TIME COMPLEXITY of binary search?
            A) O(1)
            B) O(log n)
            Ans: B

            2. What is the time complexity of binary search?
            A) O(n)
            B) O(log n)
            Ans: B
        """.trimIndent()

        val outcome = QuestionImportParser.parse(TextBlockReader.read(input), existingBank = listOf(existing))
        assertEquals(2, outcome.drafts.size)
        assertTrue(ImportIssue.DUPLICATE_IN_BANK in outcome.drafts[0].issues)
        assertFalse(ImportIssue.DUPLICATE_IN_FILE in outcome.drafts[0].issues)
        assertTrue(ImportIssue.DUPLICATE_IN_FILE in outcome.drafts[1].issues)
        assertTrue(ImportIssue.DUPLICATE_IN_BANK in outcome.drafts[1].issues)
    }

    @Test(expected = ImportFileTooLargeException::class)
    fun `docx reader rejects files exceeding 10 MB limit`() {
        DocxBlockReader.read(
            inputStream = ByteArrayInputStream(ByteArray(0)),
            knownFileSizeBytes = ImportLimits.MAX_FILE_BYTES + 1L,
        )
    }

    @Test
    fun `text reader caps pasted input at 200000 chars and parser caps at 200 questions`() {
        val sb = StringBuilder()
        for (i in 1..205) {
            sb.append("$i. Sample question number $i?\nA) One\nB) Two\nAns: A\n\n")
        }
        val read = TextBlockReader.read(sb.toString())
        val outcome = QuestionImportParser.parse(read)

        assertEquals(ImportLimits.MAX_QUESTIONS_PER_IMPORT, outcome.drafts.size)
        assertTrue(ImportWarning.QUESTIONS_CAPPED in outcome.warnings)

        val oversized = "a".repeat(ImportLimits.MAX_PASTED_CHARS + 50)
        val truncatedRead = TextBlockReader.read(oversized)
        assertTrue(ImportWarning.PASTED_TEXT_TRUNCATED in truncatedRead.warnings)
    }

    @Test
    fun `flags missing answer and fewer than two options as blocking`() {
        val input = """
            1. Question missing answer?
            A) Yes
            B) No

            2. Question with one option?
            A) Only option
            Ans: A
        """.trimIndent()
        val outcome = QuestionImportParser.parse(TextBlockReader.read(input))
        assertEquals(2, outcome.drafts.size)
        assertNull(outcome.drafts[0].correctIndex)
        assertTrue(ImportIssue.MISSING_ANSWER in outcome.drafts[0].issues)
        assertFalse(outcome.drafts[0].isIncluded)

        assertTrue(ImportIssue.FEWER_THAN_TWO_OPTIONS in outcome.drafts[1].issues)
        assertFalse(outcome.drafts[1].isIncluded)
    }
}
