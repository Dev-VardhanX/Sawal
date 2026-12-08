package com.devvardhan.sawal.domain.importer

import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.util.QuestionRules
import java.util.UUID

/**
 * Pure Kotlin rule-based MCQ parser converting neutral [ImportBlock]s (from pasted text,
 * DOCX, PDF, or OCR) into [ImportQuestionDraft]s with issue diagnostics and duplicate checks.
 */
object QuestionImportParser {

    fun parse(
        source: DocumentReadResult,
        existingBank: List<Question> = emptyList(),
    ): ExtractionOutcome {
        val drafts = mutableListOf<ImportQuestionDraft>()
        var index = 0
        val blocks = source.blocks

        while (index < blocks.size) {
            when (val block = blocks[index]) {
                is ImportBlock.TableRow -> {
                    val tableRows = mutableListOf<ImportBlock.TableRow>()
                    while (index < blocks.size && blocks[index] is ImportBlock.TableRow) {
                        tableRows += blocks[index] as ImportBlock.TableRow
                        index++
                    }
                    drafts += parseTableRows(tableRows)
                }
                is ImportBlock.Paragraph -> {
                    val paraBlocks = mutableListOf<ImportBlock.Paragraph>()
                    while (index < blocks.size && blocks[index] is ImportBlock.Paragraph) {
                        paraBlocks += blocks[index] as ImportBlock.Paragraph
                        index++
                    }
                    drafts += parseParagraphs(paraBlocks)
                }
            }
        }

        val capped = drafts.size > ImportLimits.MAX_QUESTIONS_PER_IMPORT
        val boundedDrafts = if (capped) {
            drafts.take(ImportLimits.MAX_QUESTIONS_PER_IMPORT)
        } else {
            drafts
        }

        val existingNormalizedBodies = existingBank
            .asSequence()
            .filter { !it.removed }
            .mapNotNull { it.body?.let(::normalizeForDuplicate) }
            .filter { it.isNotEmpty() }
            .toSet()

        val finalized = recomputeAllIssues(boundedDrafts, existingNormalizedBodies)
        val warnings = if (capped) {
            (source.warnings + ImportWarning.QUESTIONS_CAPPED).distinct()
        } else {
            source.warnings
        }

        return ExtractionOutcome(
            drafts = finalized,
            imagesSkipped = source.imagesSkipped,
            warnings = warnings,
        )
    }

    fun recomputeAllIssues(
        drafts: List<ImportQuestionDraft>,
        existingNormalizedBodies: Set<String>,
    ): List<ImportQuestionDraft> {
        val seenInFile = HashSet<String>()
        return drafts.map { draft ->
            val normBody = normalizeForDuplicate(draft.body)
            val isDuplicateInFile = normBody.isNotEmpty() && !seenInFile.add(normBody)
            val isDuplicateInBank = normBody.isNotEmpty() && existingNormalizedBodies.contains(normBody)

            val computedIssues = computeCardIssues(
                body = draft.body,
                options = draft.options,
                correctIndex = draft.correctIndex,
                explanation = draft.explanation,
                hadAmbiguousHint = draft.hadAmbiguousHint && !draft.hasUserEditedAnswer,
                duplicateInFile = isDuplicateInFile,
                duplicateInBank = isDuplicateInBank,
            )

            val autoLock = draft.lockOptionOrder || hasOrderSensitiveOption(draft.options)
            val shouldBeIncluded = if (computedIssues.any { it.isBlocking }) {
                false
            } else {
                draft.isIncluded
            }

            draft.copy(
                lockOptionOrder = autoLock,
                issues = computedIssues,
                isIncluded = shouldBeIncluded,
            )
        }
    }

    fun computeCardIssues(
        body: String,
        options: List<String>,
        correctIndex: Int?,
        explanation: String,
        hadAmbiguousHint: Boolean,
        duplicateInFile: Boolean,
        duplicateInBank: Boolean,
    ): List<ImportIssue> {
        val issues = mutableListOf<ImportIssue>()
        val trimmedBody = body.trim()
        if (trimmedBody.isEmpty()) {
            issues += ImportIssue.EMPTY_QUESTION
        }

        if (options.size < QuestionRules.MIN_OPTIONS) {
            issues += ImportIssue.FEWER_THAN_TWO_OPTIONS
        } else if (options.size > QuestionRules.MAX_OPTIONS) {
            issues += ImportIssue.MORE_THAN_FOUR_OPTIONS
        }

        if (hadAmbiguousHint) {
            issues += ImportIssue.AMBIGUOUS_ANSWER
        } else if (correctIndex == null || correctIndex !in options.indices) {
            issues += ImportIssue.MISSING_ANSWER
        }

        val tooLong = trimmedBody.length > QuestionRules.MAX_BODY_LENGTH ||
            options.any { it.trim().length > QuestionRules.MAX_OPTION_BODY_LENGTH } ||
            explanation.trim().length > QuestionRules.MAX_EXPLANATION_LENGTH
        if (tooLong) {
            issues += ImportIssue.TOO_LONG
        }

        if (duplicateInFile) {
            issues += ImportIssue.DUPLICATE_IN_FILE
        }
        if (duplicateInBank) {
            issues += ImportIssue.DUPLICATE_IN_BANK
        }
        return issues
    }

    fun hasOrderSensitiveOption(options: List<String>): Boolean =
        options.any { isOrderSensitiveOptionText(it) }

    fun isOrderSensitiveOptionText(raw: String): Boolean {
        val norm = raw.trim()
            .lowercase()
            .replace('\u0964', ' ')
            .replace(Regex("[.,;:!?\"'()\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isEmpty()) return false

        val englishMatches = listOf(
            "all of the above",
            "all of these",
            "all the above",
            "all of the mentioned",
            "none of the above",
            "none of these",
            "none of the mentioned",
            "both a and b",
            "both a & b",
            "both 1 and 2",
            "both 1 & 2",
            "neither a nor b",
            "both a and c",
            "both b and c",
        )
        if (englishMatches.any { norm == it || norm.startsWith(it) || norm.contains(it) }) {
            return true
        }

        val hindiMatches = listOf(
            "उपरोक्त सभी",
            "उपर्युक्त सभी",
            "इनमें से सभी",
            "सभी विकल्प सही",
            "उपरोक्त में से कोई नहीं",
            "उपर्युक्त में से कोई नहीं",
            "इनमें से कोई नहीं",
            "दोनों सही",
            "a और b दोनों",
            "a तथा b दोनों",
            "क और ख दोनों",
        )
        return hindiMatches.any { norm.contains(it) }
    }

    fun normalizeForDuplicate(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")

    // -------------------------------------------------------------------------
    // Table layout parsing
    // -------------------------------------------------------------------------

    private data class TableColumnMapping(
        val questionCol: Int,
        val optionCols: List<Int>,
        val answerCol: Int?,
        val explanationCol: Int?,
    )

    private fun parseTableRows(rows: List<ImportBlock.TableRow>): List<ImportQuestionDraft> {
        if (rows.isEmpty()) return emptyList()
        var mapping: TableColumnMapping? = null
        var dataStartIdx = 0

        for (i in rows.indices) {
            val candidate = detectTableMapping(rows[i].cells.map { it.text })
            if (candidate != null) {
                mapping = candidate
                dataStartIdx = i + 1
                break
            }
        }

        if (mapping == null) {
            // Fall back to treating table text sequentially if no header row matched.
            val flatParagraphs = rows.flatMap { row ->
                row.cells.filter { it.text.isNotBlank() }.map { cell ->
                    ImportBlock.Paragraph(
                        text = cell.text,
                        runs = listOf(InlineRun(cell.text, isBold = cell.hasCorrectHint)),
                    )
                }
            }
            return parseParagraphs(flatParagraphs)
        }

        val drafts = mutableListOf<ImportQuestionDraft>()
        for (i in dataStartIdx until rows.size) {
            val cells = rows[i].cells
            val qText = cells.getOrNull(mapping.questionCol)?.text?.trim().orEmpty()
            val optionCells = mapping.optionCols.mapNotNull { colIdx ->
                cells.getOrNull(colIdx)?.takeIf { it.text.isNotBlank() }
            }
            if (qText.isEmpty() && optionCells.isEmpty()) continue

            val rawOptions = mutableListOf<String>()
            val markedIndices = mutableSetOf<Int>()
            optionCells.forEachIndexed { idx, cell ->
                val cleaned = stripInlineAnswerMarker(cell.text)
                if (cleaned.second) markedIndices += idx
                rawOptions += cleaned.first
            }

            val ansRaw = mapping.answerCol?.let { cells.getOrNull(it)?.text?.trim() }.orEmpty()
            val expRaw = mapping.explanationCol?.let { cells.getOrNull(it)?.text?.trim() }.orEmpty()

            var resolvedIndex: Int? = null
            var ambiguous = false

            if (ansRaw.isNotEmpty()) {
                val parsed = parseAnswerExpression(ansRaw, rawOptions)
                resolvedIndex = parsed.resolvedIndex
                ambiguous = parsed.isAmbiguous
            } else if (markedIndices.size == 1) {
                resolvedIndex = markedIndices.first()
            } else if (markedIndices.size > 1) {
                ambiguous = true
            } else {
                val hintIndices = optionCells.mapIndexedNotNull { idx, c -> if (c.hasCorrectHint) idx else null }
                if (hintIndices.size == 1) {
                    resolvedIndex = hintIndices.first()
                } else if (hintIndices.size in 2 until optionCells.size) {
                    ambiguous = true
                }
            }

            drafts += ImportQuestionDraft(
                draftId = UUID.randomUUID().toString(),
                questionNumber = i - dataStartIdx + 1,
                body = stripQuestionPrefix(qText),
                options = rawOptions,
                correctIndex = resolvedIndex,
                explanation = expRaw,
                lockOptionOrder = hasOrderSensitiveOption(rawOptions),
                sourceText = cells.filter { it.text.isNotBlank() }.joinToString(" | ") { it.text },
                hadAmbiguousHint = ambiguous,
                isIncluded = true,
            )
        }
        return drafts
    }

    private fun detectTableMapping(headers: List<String>): TableColumnMapping? {
        if (headers.size < 3) return null
        var questionCol: Int? = null
        val optionColPairs = mutableListOf<Pair<Int, Int>>() // orderKey to colIndex
        var answerCol: Int? = null
        var explanationCol: Int? = null

        headers.forEachIndexed { index, raw ->
            val h = raw.trim().lowercase().replace(Regex("\\s+"), " ")
            when {
                h in setOf("question", "question text", "q", "ques", "prompt", "प्रश्न") ||
                    (h.contains("question") && !h.contains("option")) -> {
                    if (questionCol == null) questionCol = index
                }
                h in setOf("answer", "ans", "correct", "correct answer", "correct option", "key", "उत्तर", "सही उत्तर") ||
                    h.startsWith("correct ans") -> {
                    if (answerCol == null) answerCol = index
                }
                h in setOf("explanation", "exp", "sol", "solution", "note", "व्याख्या", "हल") -> {
                    if (explanationCol == null) explanationCol = index
                }
                else -> {
                    matchOptionColumnOrder(h)?.let { optOrder ->
                        optionColPairs += optOrder to index
                    }
                }
            }
        }

        val qCol = questionCol ?: return null
        if (optionColPairs.size < 2) return null
        val sortedOptionCols = optionColPairs.sortedBy { it.first }.map { it.second }
        return TableColumnMapping(
            questionCol = qCol,
            optionCols = sortedOptionCols,
            answerCol = answerCol,
            explanationCol = explanationCol,
        )
    }

    private fun matchOptionColumnOrder(normalizedHeader: String): Int? {
        val m = Regex("^(?:option|opt|choice|विकल्प)?[\\s\\-:(]*([a-e1-5])\\)?$").matchEntire(normalizedHeader)
            ?: return null
        return when (m.groupValues[1]) {
            "a", "1" -> 0
            "b", "2" -> 1
            "c", "3" -> 2
            "d", "4" -> 3
            "e", "5" -> 4
            else -> null
        }
    }

    // -------------------------------------------------------------------------
    // Paragraph & pasted text state-machine parsing
    // -------------------------------------------------------------------------

    private data class NormalizedLine(
        val text: String,
        val runs: List<InlineRun>,
        val isSyntheticQuestion: Boolean = false,
        val syntheticQuestionNum: Int? = null,
        val isSyntheticOption: Boolean = false,
        val syntheticOptionIndex: Int? = null,
        val isInCodeFence: Boolean = false,
        val sourceLine: String = text,
    )

    private data class AnswerKeyEntry(
        val resolvedIndex: Int?,
        val isAmbiguous: Boolean,
        val explanation: String? = null,
    )

    private data class OpenOption(
        var text: String,
        val runs: MutableList<InlineRun>,
        var markedCorrectBySymbol: Boolean,
    )

    private class OpenQuestion(
        var questionNumber: Int?,
        val bodyLines: MutableList<String>,
        val rawSourceLines: MutableList<String>,
        val options: MutableList<OpenOption> = mutableListOf(),
        val explanationLines: MutableList<String> = mutableListOf(),
        var inlineAnswerRaw: String? = null,
        var hasInlineAnswerLine: Boolean = false,
        var inExplanation: Boolean = false,
    )

    private fun parseParagraphs(paragraphs: List<ImportBlock.Paragraph>): List<ImportQuestionDraft> {
        if (paragraphs.isEmpty()) return emptyList()

        val expandedLines = expandParagraphs(paragraphs)
        if (expandedLines.isEmpty()) return emptyList()

        val (bodyLines, answerKeyMap) = splitTrailingAnswerKey(expandedLines)

        val questions = mutableListOf<OpenQuestion>()
        var current: OpenQuestion? = null

        var i = 0
        while (i < bodyLines.size) {
            val line = bodyLines[i]
            val text = line.text

            // 0. Lines inside triple-backtick code fences are kept verbatim in question body.
            if (line.isInCodeFence) {
                if (current == null) {
                    current = OpenQuestion(
                        questionNumber = null,
                        bodyLines = mutableListOf(text),
                        rawSourceLines = mutableListOf(line.sourceLine),
                    )
                } else {
                    current.rawSourceLines += line.sourceLine
                    if (current.inExplanation) {
                        current.explanationLines += text
                    } else if (!current.hasInlineAnswerLine && current.options.isEmpty()) {
                        current.bodyLines += text
                    }
                }
                i++
                continue
            }

            // 1. Word synthetic level-0 auto-numbered question
            if (line.isSyntheticQuestion) {
                current?.let { questions += it }
                current = OpenQuestion(
                    questionNumber = line.syntheticQuestionNum,
                    bodyLines = mutableListOf(stripLeadingBullet(text)),
                    rawSourceLines = mutableListOf(line.sourceLine),
                )
                i++
                continue
            }

            // 2. Word synthetic level-1 auto-numbered option
            if (line.isSyntheticOption && current != null) {
                current.inExplanation = false
                val cleaned = stripInlineAnswerMarker(text)
                current.options += OpenOption(
                    text = cleaned.first,
                    runs = line.runs.toMutableList(),
                    markedCorrectBySymbol = cleaned.second,
                )
                current.rawSourceLines += line.sourceLine
                i++
                continue
            }

            // 3. Explicit Q1 / Question 1 / (1) header (always starts a new question)
            val explicitQMatch = matchExplicitQuestionHeader(text)
            if (explicitQMatch != null) {
                current?.let { questions += it }
                current = OpenQuestion(
                    questionNumber = explicitQMatch.first,
                    bodyLines = mutableListOf(explicitQMatch.second).filter { it.isNotEmpty() }.toMutableList(),
                    rawSourceLines = mutableListOf(line.sourceLine),
                )
                i++
                continue
            }

            // 4. Plain numeric line "1. Foo" or "1) Foo": disambiguate Question vs Numeric Option (e.g. 1) 2) 3) 4))
            val plainNumMatch = PLAIN_NUMBERED_REGEX.matchEntire(text)
            if (plainNumMatch != null) {
                val num = plainNumMatch.groupValues[1].toIntOrNull()
                val delimiter = plainNumMatch.groupValues[2]
                val rest = plainNumMatch.groupValues[3].trim()
                val treatAsNumericOption = shouldTreatNumberedLineAsOption(
                    current = current,
                    number = num,
                    delimiter = delimiter,
                    lines = bodyLines,
                    index = i,
                )
                if (treatAsNumericOption && current != null && rest.isNotEmpty()) {
                    current.inExplanation = false
                    val cleaned = stripInlineAnswerMarker(rest)
                    current.options += OpenOption(
                        text = cleaned.first,
                        runs = line.runs.toMutableList(),
                        markedCorrectBySymbol = cleaned.second,
                    )
                    current.rawSourceLines += line.sourceLine
                    i++
                    continue
                } else if (num != null) {
                    current?.let { questions += it }
                    current = OpenQuestion(
                        questionNumber = num,
                        bodyLines = if (rest.isNotEmpty()) mutableListOf(rest) else mutableListOf(),
                        rawSourceLines = mutableListOf(line.sourceLine),
                    )
                    i++
                    continue
                }
            }

            // 5. Explanation line
            val expMatch = EXPLANATION_REGEX.matchEntire(text)
            if (expMatch != null && current != null) {
                current.inExplanation = true
                val expContent = expMatch.groupValues[1].trim()
                if (expContent.isNotEmpty()) {
                    current.explanationLines += expContent
                }
                current.rawSourceLines += line.sourceLine
                i++
                continue
            }

            // 6. Inline Answer line ("Ans: B", "Answer: (b)", "Correct answer: C", "Ans- 2")
            val ansMatch = ANSWER_LINE_REGEX.matchEntire(text)
            if (ansMatch != null && current != null) {
                current.inExplanation = false
                val ansPayload = ansMatch.groupValues[1].trim()
                val splitExp = extractExplanationSuffixFromAnswerLine(ansPayload)
                current.inlineAnswerRaw = splitExp.first
                current.hasInlineAnswerLine = true
                if (!splitExp.second.isNullOrBlank()) {
                    current.explanationLines += splitExp.second!!
                    current.inExplanation = true
                }
                current.rawSourceLines += line.sourceLine
                i++
                continue
            }

            // 7. Lettered option line ("A) Foo", "(a) Foo", "b. Bar", "*B) Foo", Hindi "क) Foo")
            val optMatch = matchOptionLine(text)
            if (optMatch != null && current != null) {
                current.inExplanation = false
                val cleaned = stripInlineAnswerMarker(optMatch.body)
                val marked = optMatch.leadingStar || cleaned.second
                current.options += OpenOption(
                    text = cleaned.first,
                    runs = stripOptionLabelFromRuns(line.runs, optMatch.markerRaw).toMutableList(),
                    markedCorrectBySymbol = marked,
                )
                current.rawSourceLines += line.sourceLine
                i++
                continue
            }

            // 8. Continuation line or unnumbered standalone question starter
            if (current == null) {
                val cleanedLine = stripLeadingBullet(text)
                if (cleanedLine.isNotEmpty() && !looksLikeDocumentHeader(cleanedLine)) {
                    current = OpenQuestion(
                        questionNumber = null,
                        bodyLines = mutableListOf(cleanedLine),
                        rawSourceLines = mutableListOf(line.sourceLine),
                    )
                }
            } else {
                current.rawSourceLines += line.sourceLine
                when {
                    current.inExplanation -> current.explanationLines += text
                    current.options.isNotEmpty() && !current.hasInlineAnswerLine -> {
                        val lastOpt = current.options.last()
                        val cleaned = stripInlineAnswerMarker(text)
                        lastOpt.text = "${lastOpt.text} ${cleaned.first}".trim()
                        lastOpt.runs += line.runs
                        if (cleaned.second) lastOpt.markedCorrectBySymbol = true
                    }
                    !current.hasInlineAnswerLine && current.options.isEmpty() -> {
                        current.bodyLines += stripLeadingBullet(text)
                    }
                }
            }
            i++
        }
        current?.let { questions += it }

        return questions.mapIndexedNotNull { idx, q ->
            finalizeOpenQuestion(q, fallbackPosition = idx + 1, answerKeyMap = answerKeyMap)
        }
    }

    private fun finalizeOpenQuestion(
        q: OpenQuestion,
        fallbackPosition: Int,
        answerKeyMap: Map<Int, AnswerKeyEntry>,
    ): ImportQuestionDraft? {
        val body = q.bodyLines.joinToString("\n").trim()
        val options = q.options.map { it.text.trim() }
        if (body.isEmpty() && options.isEmpty()) return null

        var resolvedIndex: Int? = null
        var ambiguous = false

        val symbolMarked = q.options.mapIndexedNotNull { i, opt -> if (opt.markedCorrectBySymbol) i else null }
        val styleMarked = detectDistinctStyleCorrectIndices(q.options)

        if (!q.inlineAnswerRaw.isNullOrBlank()) {
            val parsed = parseAnswerExpression(q.inlineAnswerRaw!!, options)
            resolvedIndex = parsed.resolvedIndex
            ambiguous = parsed.isAmbiguous
        } else {
            val keyEntry = q.questionNumber?.let { answerKeyMap[it] } ?: answerKeyMap[fallbackPosition]
            if (keyEntry != null) {
                resolvedIndex = keyEntry.resolvedIndex
                ambiguous = keyEntry.isAmbiguous
                if (!keyEntry.explanation.isNullOrBlank() && q.explanationLines.isEmpty()) {
                    q.explanationLines += keyEntry.explanation
                }
            }
        }

        if (resolvedIndex == null && !ambiguous) {
            when {
                symbolMarked.size == 1 -> resolvedIndex = symbolMarked.first()
                symbolMarked.size > 1 -> ambiguous = true
                styleMarked.size == 1 -> resolvedIndex = styleMarked.first()
                styleMarked.size > 1 -> ambiguous = true
            }
        } else if (resolvedIndex != null && symbolMarked.isNotEmpty()) {
            if (symbolMarked.size > 1 || symbolMarked.first() != resolvedIndex) {
                resolvedIndex = null
                ambiguous = true
            }
        }

        val explanation = q.explanationLines.joinToString(" ").trim()
        return ImportQuestionDraft(
            draftId = UUID.randomUUID().toString(),
            questionNumber = q.questionNumber,
            body = body,
            options = options,
            correctIndex = resolvedIndex,
            explanation = explanation,
            lockOptionOrder = hasOrderSensitiveOption(options),
            sourceText = q.rawSourceLines.joinToString("\n"),
            hadAmbiguousHint = ambiguous,
            isIncluded = true,
        )
    }

    private fun detectDistinctStyleCorrectIndices(options: List<OpenOption>): List<Int> {
        if (options.size < 2) return emptyList()
        val checks: List<(InlineRun) -> Boolean> = listOf(
            { it.isHighlighted },
            { it.isUnderline },
            { it.isColored },
            { it.isBold },
        )
        for (pred in checks) {
            val matching = options.mapIndexedNotNull { idx, opt ->
                val meaningfulRuns = opt.runs.filter { it.text.trim().isNotEmpty() }
                if (meaningfulRuns.isNotEmpty() && meaningfulRuns.any(pred)) idx else null
            }
            if (matching.isNotEmpty() && matching.size < options.size) {
                return matching
            }
        }
        return emptyList()
    }

    private fun expandParagraphs(paragraphs: List<ImportBlock.Paragraph>): List<NormalizedLine> {
        val result = mutableListOf<NormalizedLine>()
        val questionCounterByList = HashMap<String, Int>()
        val optionCounterByList = HashMap<String, Int>()

        var inFence = false
        for (p in paragraphs) {
            val cleanedFull = normalizeUnicodeAndWhitespace(p.text)
            if (cleanedFull.isEmpty()) continue

            // Handle Word auto-numbered lists where Word omitted visible labels (outside code fences).
            val lid = p.listId
            if (!inFence && lid != null && p.listLevel == 0 && matchExplicitQuestionHeader(cleanedFull) == null &&
                PLAIN_NUMBERED_REGEX.matchEntire(cleanedFull) == null
            ) {
                val qNum = (questionCounterByList[lid] ?: 0) + 1
                questionCounterByList[lid] = qNum
                optionCounterByList[lid] = 0
                result += NormalizedLine(
                    text = cleanedFull,
                    runs = p.runs,
                    isSyntheticQuestion = true,
                    syntheticQuestionNum = qNum,
                    sourceLine = p.text,
                )
                continue
            }
            if (!inFence && lid != null && p.listLevel == 0) {
                optionCounterByList[lid] = 0
            }
            if (!inFence && lid != null && p.listLevel != null && p.listLevel >= 1 && matchOptionLine(cleanedFull) == null &&
                PLAIN_NUMBERED_REGEX.matchEntire(cleanedFull) == null
            ) {
                val optIdx = optionCounterByList[lid] ?: 0
                optionCounterByList[lid] = optIdx + 1
                result += NormalizedLine(
                    text = cleanedFull,
                    runs = p.runs,
                    isSyntheticOption = true,
                    syntheticOptionIndex = optIdx,
                    sourceLine = p.text,
                )
                continue
            }

            // Split embedded newlines inside a single paragraph, plus inline options on one line.
            val rawSubLines = cleanedFull.split('\n')
            for ((_, rawSub) in rawSubLines.withIndex()) {
                val trimmed = rawSub.trim()
                if (trimmed.startsWith("```")) {
                    val isSingleLineFence = trimmed.length > 3 && trimmed.endsWith("```")
                    result += NormalizedLine(
                        text = trimmed,
                        runs = listOf(InlineRun(trimmed)),
                        isInCodeFence = true,
                        sourceLine = rawSub,
                    )
                    if (!isSingleLineFence) {
                        inFence = !inFence
                    }
                    continue
                }
                if (inFence) {
                    result += NormalizedLine(
                        text = rawSub.trimEnd(),
                        runs = listOf(InlineRun(rawSub.trimEnd())),
                        isInCodeFence = true,
                        sourceLine = rawSub,
                    )
                    continue
                }
                val line = trimmed
                if (line.isEmpty()) continue
                val lineRuns = if (rawSubLines.size == 1) p.runs else listOf(InlineRun(line))
                val splitPieces = splitInlineQuestionOptionsAndAnswer(line)
                if (splitPieces.size <= 1) {
                    result += NormalizedLine(text = line, runs = lineRuns, sourceLine = p.text)
                } else {
                    splitPieces.forEachIndexed { pieceIdx, piece ->
                        result += NormalizedLine(
                            text = piece,
                            runs = if (pieceIdx == 0) lineRuns else listOf(InlineRun(piece)),
                            sourceLine = if (pieceIdx == 0) p.text else piece,
                        )
                    }
                }
            }
        }
        return result
    }

    private fun splitInlineQuestionOptionsAndAnswer(line: String): List<String> {
        val working = line.trim()
        if (working.isEmpty()) return emptyList()

        // Find inline option markers e.g. A) ... B) ... C) ... D) ...
        // Guard against "Both A and B" or "Both (a) and (b)".
        val lower = working.lowercase()
        if (lower.contains("both (a) and (b)") || lower.contains("both a and b")) {
            // Still allow splitting only BEFORE "Both (a) and (b)" if earlier options exist on same line,
            // never treating internal "(b)" as another option.
        }

        val matches = INLINE_OPTION_MARKER_REGEX.findAll(working).toList()
        if (matches.isEmpty()) return listOf(working)

        // Filter candidates to a clean sequential chain (A->B->C->D or 1->2->3->4)
        val filtered = filterSequentialOptionMatches(working, matches)
        if (filtered.size < 2) {
            return listOf(working)
        }

        val segments = mutableListOf<String>()
        val prefix = working.substring(0, filtered.first().range.first).trim()
        if (prefix.isNotEmpty()) {
            segments += prefix
        }

        for (i in filtered.indices) {
            val start = filtered[i].range.first
            val end = if (i + 1 < filtered.size) filtered[i + 1].range.first else working.length
            var chunk = working.substring(start, end).trim()

            // If this is the last inline option chunk and it ends with an inline "Ans: B" suffix, split it!
            if (i == filtered.lastIndex) {
                val trailingAns = TRAILING_INLINE_ANSWER_REGEX.find(chunk)
                if (trailingAns != null && trailingAns.range.first > 3) {
                    val optOnly = chunk.substring(0, trailingAns.range.first).trim()
                    val ansOnly = chunk.substring(trailingAns.range.first).trim()
                    if (optOnly.isNotEmpty()) segments += optOnly
                    if (ansOnly.isNotEmpty()) segments += ansOnly
                    continue
                }
            }
            if (chunk.isNotEmpty()) {
                segments += chunk
            }
        }
        return segments
    }

    private fun filterSequentialOptionMatches(
        line: String,
        candidates: List<MatchResult>,
    ): List<MatchResult> {
        if (candidates.size < 2) return emptyList()

        val letterRank = { ch: String ->
            when (ch.lowercase()) {
                "a", "1" -> 0
                "b", "2" -> 1
                "c", "3" -> 2
                "d", "4" -> 3
                "e", "5" -> 4
                else -> -1
            }
        }

        val accepted = mutableListOf<MatchResult>()
        for (cand in candidates) {
            val symbol = cand.groupValues[1].ifEmpty { cand.groupValues[2] }
            val rank = letterRank(symbol)
            if (rank < 0) continue

            // Reject if inside "both (a) and (b)" phrase.
            val beforeStart = (cand.range.first - 14).coerceAtLeast(0)
            val contextBefore = line.substring(beforeStart, cand.range.first).lowercase()
            if (contextBefore.contains("both ") || contextBefore.endsWith(" and ") || contextBefore.endsWith(" or ")) {
                continue
            }

            if (accepted.isEmpty()) {
                // First inline marker on a line must be A / 1 (or C / 3 on a 2-options-per-row line like "C) ... D) ...")
                if (rank == 0 || rank == 2) {
                    accepted += cand
                }
            } else {
                val prevSym = accepted.last().let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
                val prevRank = letterRank(prevSym)
                if (rank == prevRank + 1) {
                    accepted += cand
                }
            }
        }
        return if (accepted.size >= 2) accepted else emptyList()
    }

    private fun splitTrailingAnswerKey(
        lines: List<NormalizedLine>,
    ): Pair<List<NormalizedLine>, Map<Int, AnswerKeyEntry>> {
        val headerIdx = lines.indexOfLast { line ->
            ANSWER_KEY_HEADER_REGEX.matches(line.text.trim())
        }

        val startIdx = if (headerIdx >= 0) {
            headerIdx
        } else {
            detectImplicitAnswerKeyStart(lines)
        }

        if (startIdx < 0 || startIdx >= lines.size) {
            return lines to emptyMap()
        }

        val parsedKey = HashMap<Int, AnswerKeyEntry>()
        val startLine = if (headerIdx >= 0) headerIdx + 1 else startIdx
        for (idx in startLine until lines.size) {
            parseAnswerKeyLine(lines[idx].text, parsedKey)
        }

        if (parsedKey.isEmpty()) {
            return lines to emptyMap()
        }
        return lines.subList(0, startIdx) to parsedKey
    }

    private fun detectImplicitAnswerKeyStart(lines: List<NormalizedLine>): Int {
        // Scan bottom lines if >= 2 consecutive compact "1-B" / "1. B  2. A" lines sit at the end.
        var idx = lines.lastIndex
        var keyLineCount = 0
        while (idx >= 0) {
            if (lines[idx].isInCodeFence) break
            val tmp = HashMap<Int, AnswerKeyEntry>()
            val consumed = parseAnswerKeyLine(lines[idx].text, tmp)
            if (consumed && tmp.isNotEmpty()) {
                keyLineCount++
                idx--
            } else {
                break
            }
        }
        return if (keyLineCount >= 2) idx + 1 else -1
    }

    private fun parseAnswerKeyLine(rawLine: String, out: MutableMap<Int, AnswerKeyEntry>): Boolean {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return false

        // First try full single-line entry with optional explanation: "1. B - Because..."
        SINGLE_KEY_ENTRY_REGEX.matchEntire(trimmed)?.let { m ->
            val qNum = m.groupValues[1].toIntOrNull() ?: return false
            val ansExpr = m.groupValues[2].trim()
            val exp = m.groupValues[3].trim().takeIf { it.isNotEmpty() }
            val parsed = parseAnswerExpression(ansExpr, emptyList())
            out[qNum] = AnswerKeyEntry(
                resolvedIndex = parsed.resolvedIndex,
                isAmbiguous = parsed.isAmbiguous,
                explanation = exp,
            )
            return true
        }

        // Otherwise try multiple compact pairs on one line: "1-B 2-C 3-A" or "1. B  2. A  3. D"
        val pairs = MULTI_KEY_PAIR_REGEX.findAll(trimmed).toList()
        if (pairs.isEmpty()) return false

        // Check leftover characters are mostly separators/whitespace so normal question text isn't misparsed.
        val matchedLength = pairs.sumOf { it.value.length }
        if (matchedLength * 2 < trimmed.length) return false

        for (pair in pairs) {
            val qNum = pair.groupValues[1].toIntOrNull() ?: continue
            val ansExpr = pair.groupValues[2].trim()
            val parsed = parseAnswerExpression(ansExpr, emptyList())
            out[qNum] = AnswerKeyEntry(
                resolvedIndex = parsed.resolvedIndex,
                isAmbiguous = parsed.isAmbiguous,
            )
        }
        return true
    }

    private data class AnswerParseResult(
        val resolvedIndex: Int?,
        val isAmbiguous: Boolean,
    )

    private fun parseAnswerExpression(raw: String, options: List<String>): AnswerParseResult {
        val cleaned = raw.trim()
            .removeSurrounding("(", ")")
            .removeSurrounding("[", "]")
            .trim()
        if (cleaned.isEmpty()) return AnswerParseResult(null, false)

        // Check multiple answers first: "A, B", "A & C", "B and C", "1/2"
        if (MULTIPLE_ANSWER_REGEX.containsMatchIn(cleaned)) {
            return AnswerParseResult(resolvedIndex = null, isAmbiguous = true)
        }

        // Single letter A-E or single number 1-5 (optionally followed by ')' or '.')
        val tokenMatch = Regex("^\\(?([A-Ea-e1-5])\\)?[.):]?$").matchEntire(cleaned)
        if (tokenMatch != null) {
            val idx = symbolToIndex(tokenMatch.groupValues[1])
            return if (idx != null) {
                if (options.isEmpty() || idx in options.indices) {
                    AnswerParseResult(resolvedIndex = idx, isAmbiguous = false)
                } else {
                    AnswerParseResult(resolvedIndex = null, isAmbiguous = false)
                }
            } else {
                AnswerParseResult(null, false)
            }
        }

        // Single letter followed by the option text, e.g., "B) Delhi" or "B - Delhi"
        val prefixMatch = Regex("^\\(?([A-Ea-e1-5])\\)?[).:\\-–]\\s+(.+)$").matchEntire(cleaned)
        if (prefixMatch != null) {
            val idx = symbolToIndex(prefixMatch.groupValues[1])
            if (idx != null && (options.isEmpty() || idx in options.indices)) {
                return AnswerParseResult(resolvedIndex = idx, isAmbiguous = false)
            }
        }

        // Exact option text match (e.g. from table "Answer" column containing option text directly)
        if (options.isNotEmpty()) {
            val normAns = cleaned.lowercase().replace(Regex("\\s+"), " ")
            val matchIndices = options.mapIndexedNotNull { idx, opt ->
                if (opt.trim().lowercase().replace(Regex("\\s+"), " ") == normAns) idx else null
            }
            if (matchIndices.size == 1) {
                return AnswerParseResult(resolvedIndex = matchIndices.first(), isAmbiguous = false)
            } else if (matchIndices.size > 1) {
                return AnswerParseResult(resolvedIndex = null, isAmbiguous = true)
            }
        }

        return AnswerParseResult(null, false)
    }

    private fun symbolToIndex(symbol: String): Int? = when (symbol.lowercase()) {
        "a", "1" -> 0
        "b", "2" -> 1
        "c", "3" -> 2
        "d", "4" -> 3
        "e", "5" -> 4
        else -> null
    }

    private fun shouldTreatNumberedLineAsOption(
        current: OpenQuestion?,
        number: Int?,
        delimiter: String,
        lines: List<NormalizedLine>,
        index: Int,
    ): Boolean {
        if (current == null || number == null || number !in 1..5) return false
        if (current.hasInlineAnswerLine || current.inExplanation) return false

        // If the current question already started collecting 1..N numeric options, continue 2..5.
        if (current.options.isNotEmpty() && number == current.options.size + 1) {
            return true
        }
        // Only start numeric options inside an open question that has NO options yet.
        if (current.options.isNotEmpty()) return false

        // Look ahead to see if lines[index+1] starts with number+1 (e.g. "1) foo" followed by "2) bar").
        if (number == 1 && delimiter == ")") {
            for (look in (index + 1) until minOf(index + 4, lines.size)) {
                val nextNum = PLAIN_NUMBERED_REGEX.matchEntire(lines[look].text)
                if (nextNum != null && nextNum.groupValues[1].toIntOrNull() == 2) {
                    // Check whether "1)" has alpha options right after "1)" — if yes, "1)" is a Question!
                    val afterOneText = if (look > index + 1) lines[index + 1].text else ""
                    if (matchOptionLine(afterOneText) != null) {
                        return false
                    }
                    return true
                }
            }
        }
        return false
    }

    private fun matchExplicitQuestionHeader(text: String): Pair<Int, String>? {
        EXPLICIT_QUESTION_REGEX.matchEntire(text)?.let { m ->
            val qNum = m.groupValues[1].toIntOrNull() ?: return null
            val body = m.groupValues[2].trim()
            return qNum to body
        }
        PAREN_NUMBER_QUESTION_REGEX.matchEntire(text)?.let { m ->
            val qNum = m.groupValues[1].toIntOrNull() ?: return null
            val body = m.groupValues[2].trim()
            return qNum to body
        }
        return null
    }

    private fun stripQuestionPrefix(text: String): String {
        val m1 = matchExplicitQuestionHeader(text)
        if (m1 != null) return m1.second
        val m2 = PLAIN_NUMBERED_REGEX.matchEntire(text)
        if (m2 != null) return m2.groupValues[3].trim()
        return text.trim()
    }

    private data class OptionLineMatch(
        val markerRaw: String,
        val body: String,
        val leadingStar: Boolean,
    )

    private fun matchOptionLine(text: String): OptionLineMatch? {
        val trimmed = text.trim()
            .replace(Regex("^[•◦▪●‣\\-–—]+\\s*"), "")
            .trim()
        val hasLeadingStar = trimmed.startsWith("*") || trimmed.startsWith("✓") ||
            trimmed.startsWith("✔") || trimmed.startsWith("☑")
        val withoutStar = if (hasLeadingStar) trimmed.drop(1).trimStart() else trimmed

        LETTER_OPTION_REGEX.matchEntire(withoutStar)?.let { m ->
            val marker = m.groupValues[1]
            val body = m.groupValues[3].trim()
            if (body.isNotEmpty()) {
                return OptionLineMatch(markerRaw = marker, body = body, leadingStar = hasLeadingStar)
            }
        }

        HINDI_LETTER_OPTION_REGEX.matchEntire(withoutStar)?.let { m ->
            val marker = m.groupValues[1]
            val body = m.groupValues[2].trim()
            if (body.isNotEmpty()) {
                return OptionLineMatch(markerRaw = marker, body = body, leadingStar = hasLeadingStar)
            }
        }
        return null
    }

    private fun stripOptionLabelFromRuns(runs: List<InlineRun>, markerRaw: String): List<InlineRun> {
        if (runs.isEmpty()) return runs
        val markerTrimmed = markerRaw.trim()
        val out = mutableListOf<InlineRun>()
        var remainingMarkerChars = markerTrimmed.length
        for (run in runs) {
            if (remainingMarkerChars <= 0) {
                out += run
                continue
            }
            val t = run.text.trimStart()
            if (t.length <= remainingMarkerChars) {
                remainingMarkerChars -= t.length
            } else {
                val stripped = t.drop(remainingMarkerChars).trimStart()
                remainingMarkerChars = 0
                if (stripped.isNotEmpty()) {
                    out += run.copy(text = stripped)
                }
            }
        }
        return out
    }

    private fun stripInlineAnswerMarker(raw: String): Pair<String, Boolean> {
        var text = raw.trim()
        var marked = false

        while (text.startsWith("*") || text.startsWith("✓") || text.startsWith("✔") || text.startsWith("☑")) {
            marked = true
            text = text.drop(1).trimStart()
        }
        while (text.endsWith("*") || text.endsWith("✓") || text.endsWith("✔") || text.endsWith("☑")) {
            marked = true
            text = text.dropLast(1).trimEnd()
        }

        val tagMatch = CORRECT_TAG_REGEX.find(text)
        if (tagMatch != null) {
            marked = true
            text = (text.removeRange(tagMatch.range)).replace(Regex("\\s{2,}"), " ").trim()
        }

        return text to marked
    }

    private fun extractExplanationSuffixFromAnswerLine(payload: String): Pair<String, String?> {
        val m = INLINE_ANS_WITH_EXP_REGEX.matchEntire(payload)
        return if (m != null) {
            m.groupValues[1].trim() to m.groupValues[2].trim()
        } else {
            payload to null
        }
    }

    private fun stripLeadingBullet(raw: String): String =
        raw.trim().replace(Regex("^[•◦▪●‣\\-–—]+\\s*"), "").trim()

    private fun normalizeUnicodeAndWhitespace(raw: String): String =
        raw.replace('\u00A0', ' ')
            .replace("\u200B", "")
            .replace("\uFEFF", "")
            .replace('“', '"')
            .replace('”', '"')
            .replace('’', '\'')
            .replace('‘', '\'')

    private fun looksLikeDocumentHeader(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.startsWith("subject:") ||
            lower.startsWith("unit:") ||
            lower.startsWith("page ") && text.length < 18
    }

    private val EXPLICIT_QUESTION_REGEX = Regex(
        "^(?:Q\\.?\\s*|Question\\s+|Que\\.?\\s*|प्र\\.?\\s*|प्रश्न\\s*)(\\d+)\\s*[.):\\-–—]?\\s*(.*)$",
        RegexOption.IGNORE_CASE,
    )
    private val PAREN_NUMBER_QUESTION_REGEX = Regex("^\\((\\d+)\\)\\s*(.+)$")
    private val PLAIN_NUMBERED_REGEX = Regex("^(\\d+)\\s*([.):])\\s+(.+)$")
    private val LETTER_OPTION_REGEX = Regex(
        "^(\\*?\\(?([A-Ea-e])\\)?[).:]?)\\s+(.+)$",
    )
    private val HINDI_LETTER_OPTION_REGEX = Regex("^(\\*?[\\(\\[\\s]*[कखगघङ][\\)\\].:])\\s*(.+)$")
    private val INLINE_OPTION_MARKER_REGEX = Regex(
        "(?:^|\\s+)(?:\\(([A-Ea-e1-5])\\)|([A-Ea-e1-5])[).:])\\s+(?=\\S)",
    )
    private val TRAILING_INLINE_ANSWER_REGEX = Regex(
        "\\s+(?:Correct\\s+Answer|Correct\\s+Option|Answer|Ans)\\s*[:\\-–=.]?\\s*.+$",
        RegexOption.IGNORE_CASE,
    )
    private val ANSWER_LINE_REGEX = Regex(
        "^(?:Correct\\s+Answer|Correct\\s+Option|Answer|Ans|Key|सही\\s+उत्तर|उत्तर)\\s*(?:[:\\-–=.]\\s*|\\s+)(.+)$",
        RegexOption.IGNORE_CASE,
    )
    private val INLINE_ANS_WITH_EXP_REGEX = Regex(
        "^(.+?)\\s+(?:Explanation|Exp|Sol\\.?|Solution)\\s*[:\\-–.]\\s*(.+)$",
        RegexOption.IGNORE_CASE,
    )
    private val EXPLANATION_REGEX = Regex(
        "^(?:Ans\\.?\\s*Explanation|Explanation|Exp|Sol\\.?|Solution|व्याख्या|हल)\\s*[:\\-–.]?\\s*(.*)$",
        RegexOption.IGNORE_CASE,
    )
    private val ANSWER_KEY_HEADER_REGEX = Regex(
        "^(?:Answer\\s*Key|Answers|Key|Solutions?|उत्तर\\s*कुंजी)\\s*:?\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val SINGLE_KEY_ENTRY_REGEX = Regex(
        "^(?:Q\\.?\\s*)?(\\d+)\\s*[-.:)]\\s*\\(?([A-Ea-e1-5](?:\\s*[,/&]\\s*[A-Ea-e1-5])*)\\)?(?:\\s*[-–:]\\s*(.+))?$",
        RegexOption.IGNORE_CASE,
    )
    private val MULTI_KEY_PAIR_REGEX = Regex(
        "(?:^|\\s|[,;])(?:Q\\.?\\s*)?(\\d+)\\s*[-.:)]\\s*\\(?([A-Ea-e1-5](?:\\s*[,/&]\\s*[A-Ea-e1-5])*)\\)?(?=$|\\s|[,;])",
        RegexOption.IGNORE_CASE,
    )
    private val MULTIPLE_ANSWER_REGEX = Regex(
        "([A-Ea-e1-5])\\s*(?:,|/|&|\\band\\b|\\bor\\b|तथा|और)\\s*([A-Ea-e1-5])",
        RegexOption.IGNORE_CASE,
    )
    private val CORRECT_TAG_REGEX = Regex(
        "\\s*[(\\[]\\s*(?:correct|right|ans|सही)\\s*[)\\]]",
        RegexOption.IGNORE_CASE,
    )
}
