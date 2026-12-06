package com.devvardhan.sawal.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionRulesTest {

    private fun twoValidOptions() = listOf(
        QuestionRules.OptionValidationInput(body = "Opt A", hasImage = false),
        QuestionRules.OptionValidationInput(body = "Opt B", hasImage = false),
    )

    @Test
    fun `accepts image-only question and image-only option`() {
        val errors = QuestionRules.validate(
            body = "   ",
            hasQuestionImage = true,
            options = listOf(
                QuestionRules.OptionValidationInput(body = "", hasImage = true),
                QuestionRules.OptionValidationInput(body = "None of these", hasImage = false),
            ),
            correctIndex = 0,
            explanation = "",
            timeLimitRaw = "60",
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `rejects empty question when no image is selected`() {
        val errors = QuestionRules.validate(
            body = "   ",
            hasQuestionImage = false,
            options = twoValidOptions(),
            correctIndex = 0,
            explanation = "",
            timeLimitRaw = "",
        )
        assertTrue(errors.contains(QuestionRules.MissingQuestionContent))
    }

    @Test
    fun `rejects missing correct option and out-of-bounds option count`() {
        val oneOpt = listOf(QuestionRules.OptionValidationInput("Only A", false))
        val errors = QuestionRules.validate(
            body = "Question?",
            hasQuestionImage = false,
            options = oneOpt,
            correctIndex = null,
            explanation = "",
            timeLimitRaw = "",
        )
        assertTrue(errors.contains(QuestionRules.InvalidOptionCount))
        assertTrue(errors.contains(QuestionRules.InvalidCorrectOption))
    }

    @Test
    fun `rejects option missing both body and image`() {
        val errors = QuestionRules.validate(
            body = "Question?",
            hasQuestionImage = false,
            options = listOf(
                QuestionRules.OptionValidationInput("Valid", false),
                QuestionRules.OptionValidationInput("   ", false),
            ),
            correctIndex = 0,
            explanation = "",
            timeLimitRaw = "",
        )
        assertEquals(listOf(QuestionRules.MissingOptionContent(1)), errors)
    }

    @Test
    fun `rejects explanation over 1000 chars and time limit outside 5 to 600`() {
        val errorsLow = QuestionRules.validate(
            body = "Q?",
            hasQuestionImage = false,
            options = twoValidOptions(),
            correctIndex = 0,
            explanation = "x".repeat(1001),
            timeLimitRaw = "4",
        )
        assertTrue(errorsLow.contains(QuestionRules.ExplanationTooLong))
        assertTrue(errorsLow.contains(QuestionRules.InvalidTimeLimit))

        val errorsHigh = QuestionRules.validate(
            body = "Q?",
            hasQuestionImage = false,
            options = twoValidOptions(),
            correctIndex = 0,
            explanation = "ok",
            timeLimitRaw = "601",
        )
        assertEquals(listOf(QuestionRules.InvalidTimeLimit), errorsHigh)
    }

    @Test
    fun `validates storage paths and rejects full URLs`() {
        assertTrue(QuestionRules.isValidStoragePath("u1/img.jpg"))
        assertFalse(QuestionRules.isValidStoragePath("https://xyz.supabase.co/storage/v1/object/public/question-images/a.jpg"))
        assertFalse(QuestionRules.isValidStoragePath("http://127.0.0.1/a.jpg"))
        assertFalse(QuestionRules.isValidStoragePath("/leading/slash.jpg"))
        assertFalse(QuestionRules.isValidStoragePath("../escape.jpg"))
        assertNull(QuestionRules.normalizeOptionalText("   "))
    }
}
