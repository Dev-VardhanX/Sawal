package com.devvardhan.sawal.feature.questions

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.fake.FakeImageCompressor
import com.devvardhan.sawal.fake.FakeQuestionImageStorage
import com.devvardhan.sawal.fake.FakeQuestionRepository
import com.devvardhan.sawal.fake.FakeUnitRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuestionFormViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun makeVm(
        questionRepo: FakeQuestionRepository = FakeQuestionRepository(),
        unitRepo: FakeUnitRepository = FakeUnitRepository(),
        compressor: FakeImageCompressor = FakeImageCompressor(),
        storage: FakeQuestionImageStorage = FakeQuestionImageStorage(),
    ): QuestionFormViewModel =
        QuestionFormViewModel(
            questionRepository = questionRepo,
            unitRepository = unitRepo,
            imageCompressor = compressor,
            imageStorage = storage,
        )

    @Test
    fun `validates form locally before compressing or calling createQuestion`() {
        val questionRepo = FakeQuestionRepository()
        val compressor = FakeImageCompressor()
        val storage = FakeQuestionImageStorage()
        val vm = makeVm(questionRepo, compressor = compressor, storage = storage)

        vm.configure("sub-1", "u-1", null)
        vm.onSave(addAnother = false)

        assertTrue(vm.uiState.value.validationErrors.isNotEmpty())
        assertEquals(UiText.Resource(R.string.error_question_content_required), vm.uiState.value.errorMessage)
        assertTrue(compressor.compressedUris.isEmpty())
        assertTrue(storage.uploadedPaths.isEmpty())
        assertTrue(questionRepo.createdCalls.isEmpty())
    }

    @Test
    fun `rollback deletes only newly uploaded images when createQuestion fails`() {
        val questionRepo = FakeQuestionRepository().apply {
            createError = ServerErrorException(500, "Database write error")
        }
        val compressor = FakeImageCompressor()
        val storage = FakeQuestionImageStorage(userId = "fac-1")
        val vm = makeVm(questionRepo, compressor = compressor, storage = storage)

        vm.configure("sub-1", "u-1", null)
        vm.onQuestionImagePicked("content://picker/question.png")
        vm.onOptionBodyChange(0, "Option A")
        vm.onOptionImagePicked(1, "content://picker/option_b.png")
        vm.onRemoveOption(3)
        vm.onRemoveOption(2)
        vm.onSelectCorrectIndex(1)

        vm.onSave(addAnother = false)

        // Images were compressed & uploaded first, then deleted in rollback after RPC failure
        assertEquals(
            listOf("content://picker/question.png", "content://picker/option_b.png"),
            compressor.compressedUris,
        )
        assertEquals(2, storage.uploadedPaths.size)
        assertEquals(storage.uploadedPaths, storage.deletedPaths)
        assertEquals(UiText.Resource(R.string.error_server), vm.uiState.value.errorMessage)
        // Local URIs stay selected in form so user can retry without picking again
        assertTrue(vm.uiState.value.questionImage is ImageSelection.Local)
    }

    @Test
    fun `edit rollback preserves pre-existing saved question image and deletes only new attempt upload`() {
        val existing = QuestionWithKey(
            question = Question(
                id = "q-1",
                subjectId = "sub-1",
                unitId = "u-1",
                body = "Existing question?",
                imagePath = "fac-1/existing-question.jpg",
                type = QuestionType.SINGLE,
                timeLimitSec = 30,
                lockOptionOrder = false,
                createdBy = "fac-1",
                removed = false,
                updatedAt = "",
                options = listOf(
                    QuestionOption("opt-1", "q-1", "A", null, 0),
                    QuestionOption("opt-2", "q-1", "B", "fac-1/existing-opt-b.jpg", 1),
                ),
            ),
            correctOptionIds = listOf("opt-1"),
            explanation = "Existing exp",
        )
        val questionRepo = FakeQuestionRepository().apply {
            questions += existing
            updateError = ServerErrorException(400, "Validation failure")
        }
        val storage = FakeQuestionImageStorage(userId = "fac-1")
        val vm = makeVm(questionRepo, storage = storage)

        vm.configure("sub-1", "u-1", "q-1")
        // Replace only option 0 with a new local image; leave question image untouched
        vm.onOptionImagePicked(0, "content://picker/new_opt_a.jpg")
        vm.onSave(addAnother = false)

        // Only the 1 newly uploaded path is deleted; saved images are NEVER deleted
        assertEquals(1, storage.uploadedPaths.size)
        assertEquals(storage.uploadedPaths, storage.deletedPaths)
        assertFalse(storage.deletedPaths.contains("fac-1/existing-question.jpg"))
        assertFalse(storage.deletedPaths.contains("fac-1/existing-opt-b.jpg"))
    }

    @Test
    fun `duplicate converts edit form into a new question copy and preserves fields`() = runTest {
        val existing = QuestionWithKey(
            question = Question(
                id = "q-orig",
                subjectId = "sub-1",
                unitId = "u-1",
                body = "Original question",
                imagePath = "fac-1/orig.jpg",
                type = QuestionType.SINGLE,
                timeLimitSec = 45,
                lockOptionOrder = true,
                createdBy = "fac-1",
                removed = false,
                updatedAt = "",
                options = listOf(
                    QuestionOption("o-1", "q-orig", "Choice 1", null, 0),
                    QuestionOption("o-2", "q-orig", "All of the above", null, 1),
                ),
            ),
            correctOptionIds = listOf("o-2"),
            explanation = "Reason here",
        )
        val questionRepo = FakeQuestionRepository().apply { questions += existing }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(SubjectUnit("u-1", "sub-1", "Unit 1", 0))
        }
        val vm = makeVm(questionRepo, unitRepo = unitRepo)

        vm.configure("sub-1", "u-1", "q-orig")
        assertTrue(vm.uiState.value.isEditing)
        assertEquals(1, vm.uiState.value.correctIndex)

        vm.onDuplicate()

        assertFalse(vm.uiState.value.isEditing)
        assertNull(vm.uiState.value.editingQuestionId)
        assertTrue(vm.uiState.value.options.all { it.existingId == null })
        assertEquals("Original question", vm.uiState.value.body)
        assertEquals(ImageSelection.Remote("fac-1/orig.jpg"), vm.uiState.value.questionImage)
        assertEquals("Reason here", vm.uiState.value.explanation)
        assertEquals("45", vm.uiState.value.timeLimitInput)
        assertTrue(vm.uiState.value.lockOptionOrder)
        assertEquals(UiText.Resource(R.string.question_duplicated_notice), vm.uiState.value.statusBanner)

        // Saving after Duplicate creates a NEW question instead of updating q-orig
        val eventDeferred = async { vm.events.first() }
        vm.onBodyChange("Duplicated variant")
        vm.onSave(addAnother = false)

        assertEquals(1, questionRepo.createdCalls.size)
        assertTrue(questionRepo.updatedCalls.isEmpty())
        assertEquals(QuestionFormEvent.NavigateBackWithRefresh, eventDeferred.await())
    }

    @Test
    fun `save and add next creates question and resets draft while keeping unit`() {
        val questionRepo = FakeQuestionRepository()
        val vm = makeVm(questionRepo)

        vm.configure("sub-1", "u-1", null)
        vm.onBodyChange("First Q")
        vm.onOptionBodyChange(0, "Opt A")
        vm.onOptionBodyChange(1, "Opt B")
        vm.onRemoveOption(3)
        vm.onRemoveOption(2)
        vm.onSelectCorrectIndex(0)
        vm.onTimeLimitChange("90")
        vm.onLockOptionOrderChange(true)

        vm.onSave(addAnother = true)

        assertEquals(1, questionRepo.createdCalls.size)
        val after = vm.uiState.value
        assertEquals("u-1", after.selectedUnitId)
        assertEquals("", after.body)
        assertEquals(4, after.options.size)
        assertNull(after.correctIndex)
        assertEquals("", after.timeLimitInput)
        assertFalse(after.lockOptionOrder)
        assertEquals(UiText.Resource(R.string.question_saved_next_notice), after.statusBanner)
    }
}
