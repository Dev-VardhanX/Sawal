package com.devvardhan.sawal.feature.importer

import androidx.lifecycle.SavedStateHandle
import com.devvardhan.sawal.core.di.DispatcherProvider
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.domain.importer.DocumentReadResult
import com.devvardhan.sawal.domain.importer.ImportDraftStore
import com.devvardhan.sawal.domain.importer.ImportIssue
import com.devvardhan.sawal.domain.importer.ImportLimits
import com.devvardhan.sawal.domain.importer.ImportQuestionDraft
import com.devvardhan.sawal.domain.importer.ImportSourceKind
import com.devvardhan.sawal.domain.importer.ImportSourceReader
import com.devvardhan.sawal.domain.importer.RuleBasedQuestionExtractor
import com.devvardhan.sawal.domain.importer.TextBlockReader
import com.devvardhan.sawal.domain.model.Question
import com.devvardhan.sawal.domain.model.QuestionOption
import com.devvardhan.sawal.domain.model.QuestionType
import com.devvardhan.sawal.domain.model.QuestionWithKey
import com.devvardhan.sawal.domain.model.SaveQuestionParams
import com.devvardhan.sawal.domain.repository.QuestionRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class ImportPreviewViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeSourceReader : ImportSourceReader {
        override suspend fun readPastedText(rawText: String): DocumentReadResult =
            TextBlockReader.read(rawText)

        override suspend fun readDocx(uriString: String): DocumentReadResult =
            error("Not expected in test")

        override suspend fun readPdf(uriString: String): DocumentReadResult =
            error("Not expected in test")

        override suspend fun readPhotos(uriStrings: List<String>): DocumentReadResult =
            error("Not expected in test")
    }

    private class FakeDraftStore : ImportDraftStore {
        private val pastes = HashMap<String, String>()
        private val snapshots = HashMap<String, List<ImportQuestionDraft>>()

        override fun savePendingPasteText(key: String, text: String) {
            pastes[key] = text
        }

        override fun readPendingPasteText(key: String): String? = pastes[key]

        override fun clearPendingPasteText(key: String) {
            pastes.remove(key)
        }

        override fun saveDraftsSnapshot(key: String, drafts: List<ImportQuestionDraft>) {
            snapshots[key] = drafts
        }

        override fun readDraftsSnapshot(key: String): List<ImportQuestionDraft>? = snapshots[key]

        override fun clearDraftsSnapshot(key: String) {
            snapshots.remove(key)
        }
    }

    private class ControllableQuestionRepository : QuestionRepository {
        val createdBodies = mutableListOf<String>()
        val createdParams = mutableListOf<SaveQuestionParams>()
        val failBodies = HashSet<String>()
        var simulatedDelayMs: Long = 0L
        private val currentInFlight = AtomicInteger(0)
        val maxInFlight = AtomicInteger(0)
        private var seq = 0

        override suspend fun getQuestionsForSubject(subjectId: String): List<Question> = emptyList()

        override suspend fun getQuestionsForUnit(subjectId: String, unitId: String): List<Question> = emptyList()

        override suspend fun getQuestionForEdit(questionId: String): QuestionWithKey = error("unused")

        override suspend fun createQuestion(params: SaveQuestionParams): QuestionWithKey {
            val active = currentInFlight.incrementAndGet()
            maxInFlight.accumulateAndGet(active, Math::max)
            try {
                if (simulatedDelayMs > 0L) delay(simulatedDelayMs)
                val body = params.body.orEmpty()
                if (failBodies.contains(body)) {
                    throw UnknownHostException("Simulated failure for $body")
                }
                synchronized(createdBodies) {
                    createdBodies += body
                    createdParams += params
                }
                val id = "q-${++seq}"
                return QuestionWithKey(
                    question = Question(
                        id = id,
                        subjectId = params.subjectId,
                        unitId = params.unitId,
                        body = params.body,
                        imagePath = null,
                        type = QuestionType.SINGLE,
                        timeLimitSec = null,
                        lockOptionOrder = params.lockOptionOrder,
                        createdBy = "fac-1",
                        removed = false,
                        updatedAt = "",
                        options = params.options.mapIndexed { idx, opt ->
                            QuestionOption("o-$idx", id, opt.body, null, idx)
                        },
                    ),
                    correctOptionIds = listOf("o-${params.correctIndex}"),
                    explanation = params.explanation,
                )
            } finally {
                currentInFlight.decrementAndGet()
            }
        }

        override suspend fun updateQuestion(questionId: String, params: SaveQuestionParams): QuestionWithKey =
            error("unused")

        override suspend fun removeQuestion(questionId: String) = Unit
    }

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher get() = Dispatchers.Main
        override val io: CoroutineDispatcher get() = Dispatchers.Unconfined
        override val default: CoroutineDispatcher get() = Dispatchers.Unconfined
    }

    private fun newVm(
        repo: QuestionRepository,
        store: FakeDraftStore,
        handle: SavedStateHandle = SavedStateHandle(),
    ) = ImportPreviewViewModel(
        savedStateHandle = handle,
        sourceReader = FakeSourceReader(),
        questionExtractor = RuleBasedQuestionExtractor(),
        questionRepository = repo,
        draftStore = store,
        dispatchers = testDispatchers,
    )

    @Test
    fun `edit card clears blocking issues, shifts correctIndex on option delete, and restores across SavedStateHandle`() {
        val store = FakeDraftStore()
        store.savePendingPasteText(
            "k1",
            """
            1. Valid question?
            A) Alpha
            B) Beta
            Ans: B

            2. Five options question?
            A) One
            B) Two
            C) Three
            D) Four
            E) Five
            Ans: C
            """.trimIndent(),
        )
        val repo = ControllableQuestionRepository()
        val handle = SavedStateHandle()
        val vm = newVm(repo, store, handle)

        vm.configure("sub-1", "unit-1", ImportSourceKind.PASTE, emptyList(), "k1")

        val initial = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(2, initial.totalFound)
        assertEquals(1, initial.readyCount)
        assertEquals(1, initial.needsAttentionCount)
        assertEquals(1, initial.includedReadyCount)

        // Toggle needs-attention filter -> shows only card 2
        vm.toggleNeedsAttentionOnly()
        val filtered = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(1, filtered.visibleDrafts.size)
        val q2Id = filtered.visibleDrafts.first().draftId
        assertTrue(ImportIssue.MORE_THAN_FOUR_OPTIONS in filtered.visibleDrafts.first().issues)
        assertFalse(filtered.visibleDrafts.first().isIncluded)

        // Delete 5th option -> fixes MORE_THAN_FOUR_OPTIONS and auto-includes card 2!
        vm.removeOption(q2Id, 4)
        // Also remove 1st option (index 0) -> correctIndex was 2 ('C'), should shift to 1!
        vm.removeOption(q2Id, 0)
        vm.updateBody(q2Id, "Edited question two?")

        val afterEdit = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(2, afterEdit.readyCount)
        assertEquals(0, afterEdit.needsAttentionCount)
        assertEquals(2, afterEdit.includedReadyCount)
        val updatedQ2 = afterEdit.drafts.first { it.draftId == q2Id }
        assertEquals("Edited question two?", updatedQ2.body)
        assertEquals(listOf("Two", "Three", "Four"), updatedQ2.options)
        assertEquals(1, updatedQ2.correctIndex)
        assertTrue(updatedQ2.isIncluded)

        // Simulate process recreation restoring from SavedStateHandle + DraftStore
        val restoredVm = newVm(repo, store, handle)
        restoredVm.configure("sub-1", "unit-1", ImportSourceKind.PASTE, emptyList(), "k1")
        val restored = (restoredVm.screenState.value.contentState as UiState.Content).data
        assertEquals("Edited question two?", restored.drafts.first { it.draftId == q2Id }.body)
        assertEquals(1, restored.drafts.first { it.draftId == q2Id }.correctIndex)
    }

    @Test
    fun `exclude card skips it on save, partial failure removes successes and retries failed without duplicates`() = runTest {
        val store = FakeDraftStore()
        store.savePendingPasteText(
            "k2",
            """
            1. First ok
            A) Yes
            B) No
            Ans: A

            2. Will fail once
            A) Red
            B) Blue
            Ans: B

            3. Excluded by user
            A) Sun
            B) Moon
            Ans: A
            """.trimIndent(),
        )
        val repo = ControllableQuestionRepository().apply {
            failBodies += "Will fail once"
        }
        val handle = SavedStateHandle()
        val vm = newVm(repo, store, handle)
        vm.configure("sub-1", "unit-1", ImportSourceKind.PASTE, emptyList(), "k2")

        val initial = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(3, initial.includedReadyCount)
        val excludedId = initial.drafts[2].draftId
        vm.toggleInclude(excludedId)
        assertEquals(2, (vm.screenState.value.contentState as UiState.Content).data.includedReadyCount)

        // Save: #1 succeeds, #2 fails, #3 is excluded.
        vm.saveIncluded()

        val afterPartial = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("First ok"), repo.createdBodies)
        // Succeeded card #1 removed; #2 (with error) and #3 (excluded) remain!
        assertEquals(2, afterPartial.drafts.size)
        assertEquals("Will fail once", afterPartial.drafts[0].body)
        assertNotNull(afterPartial.drafts[0].saveErrorMessage)
        assertTrue(afterPartial.hasPartialFailure)
        assertEquals("Excluded by user", afterPartial.drafts[1].body)
        assertFalse(afterPartial.drafts[1].isIncluded)

        // Now allow #2 to succeed and retry -> saves ONLY #2, never duplicates #1!
        repo.failBodies.clear()
        vm.saveIncluded()

        val completedEvent = vm.events.first()
        assertEquals(ImportPreviewEvent.Completed(addedCount = 2), completedEvent)
        assertEquals(listOf("First ok", "Will fail once"), repo.createdBodies)
    }

    @Test
    fun `batch save caps concurrency at 4 in-flight requests`() = runTest {
        val store = FakeDraftStore()
        val text = (1..10).joinToString("\n\n") { idx ->
            "$idx. Concurrency test $idx?\nA) One\nB) Two\nAns: A"
        }
        store.savePendingPasteText("k3", text)
        val repo = ControllableQuestionRepository().apply {
            simulatedDelayMs = 20L
        }
        val vm = newVm(repo, store)
        vm.configure("sub-1", "unit-1", ImportSourceKind.PASTE, emptyList(), "k3")

        vm.saveIncluded()
        val ev = vm.events.first()
        assertEquals(ImportPreviewEvent.Completed(addedCount = 10), ev)
        assertEquals(10, repo.createdBodies.size)
        assertTrue("Expected <= ${ImportLimits.MAX_PARALLEL_SAVES}, was ${repo.maxInFlight.get()}",
            repo.maxInFlight.get() <= ImportLimits.MAX_PARALLEL_SAVES)
    }

    @Test
    fun `requestCancel prompts discard confirm when edits exist`() {
        val store = FakeDraftStore()
        store.savePendingPasteText("k4", "1. Q?\nA) 1\nB) 2\nAns: A")
        val vm = newVm(ControllableQuestionRepository(), store)
        vm.configure("sub-1", "unit-1", ImportSourceKind.PASTE, emptyList(), "k4")

        vm.requestCancel()
        assertTrue(vm.screenState.value.showDiscardConfirm)
        vm.dismissDiscardConfirm()
        assertFalse(vm.screenState.value.showDiscardConfirm)
    }
}
