package com.devvardhan.sawal.domain.importer

import com.devvardhan.sawal.domain.model.Question
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RuleBasedQuestionExtractor @Inject constructor() : QuestionExtractor {
    override suspend fun extractFromBlocks(
        source: DocumentReadResult,
        existingBank: List<Question>,
    ): ExtractionOutcome = QuestionImportParser.parse(source = source, existingBank = existingBank)
}
