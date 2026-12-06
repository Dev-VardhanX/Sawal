package com.devvardhan.sawal.feature.subjects

import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.error.ServerErrorException
import com.devvardhan.sawal.core.time.ServerClock
import com.devvardhan.sawal.core.ui.UiState
import com.devvardhan.sawal.core.util.UiText
import com.devvardhan.sawal.domain.model.QuizKind
import com.devvardhan.sawal.domain.model.QuizStatus
import com.devvardhan.sawal.domain.model.QuizSummary
import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.SubjectUnit
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.fake.FakeAttemptRepository
import com.devvardhan.sawal.fake.FakeQuizRepository
import com.devvardhan.sawal.fake.FakeSubjectRepository
import com.devvardhan.sawal.fake.FakeTimeSource
import com.devvardhan.sawal.fake.FakeUnitRepository
import com.devvardhan.sawal.testutil.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SubjectDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `faculty adds, renames, and reorders units and gets duplicate warning and error`() {
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(
                Subject("sub-1", "CSE", 2, 3, "DSA", "fac-1", false),
            )
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(
                SubjectUnit("u1", "sub-1", "Arrays", 0),
            )
        }
        val vm = SubjectDetailViewModel(
            subjectRepo,
            unitRepo,
            FakeQuizRepository(),
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        vm.configure("sub-1", UserRole.FACULTY, "fac-1")

        // Duplicate warning and server duplicate error on unit creation
        vm.openAddUnitDialog()
        vm.onAddUnitInputChange("arrays")
        assertTrue(vm.screenState.value.duplicateUnitWarning)

        unitRepo.createError = ServerErrorException(
            409,
            "duplicate key value violates unique constraint \"units_subject_name_lower_uidx\"",
        )
        vm.submitAddUnit()
        assertEquals(UiText.Resource(R.string.error_duplicate_unit), vm.screenState.value.actionError)

        unitRepo.createError = null
        vm.onAddUnitInputChange("Trees")
        assertFalse(vm.screenState.value.duplicateUnitWarning)
        vm.submitAddUnit()

        var detail = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("Arrays", "Trees"), detail.units.map { it.name })
        assertTrue(detail.canEditSubject)
        assertFalse(detail.canDeleteUnit)
        assertFalse(detail.canMerge)

        // Move second unit up
        val secondId = detail.units[1].id
        vm.moveUnitUp(secondId)
        detail = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("Trees", "Arrays"), detail.units.map { it.name })

        // Rename first unit
        vm.openRenameUnitDialog(detail.units[0])
        vm.onRenameUnitInputChange("Trees & Graphs")
        vm.submitRenameUnit()
        detail = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("Trees & Graphs", "Arrays"), detail.units.map { it.name })
    }

    @Test
    fun `student sees read-only units`() {
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(Subject("sub-1", "CSE", 2, 3, "DSA", "fac-1", false))
        }
        val unitRepo = FakeUnitRepository().apply {
            unitsFlow.value = listOf(SubjectUnit("u1", "sub-1", "Arrays", 0))
        }
        val vm = SubjectDetailViewModel(
            subjectRepo,
            unitRepo,
            FakeQuizRepository(),
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        vm.configure("sub-1", UserRole.STUDENT, "stu-1")

        val detail = (vm.screenState.value.contentState as UiState.Content).data
        assertFalse(detail.canEditSubject)
        assertFalse(detail.canManageUnits)
        assertFalse(detail.canDeleteUnit)
        assertFalse(detail.canMerge)
    }

    @Test
    fun `admin merge flow picks target, confirms, calls mergeSubjects, and flags completion`() {
        val target = Subject("sub-2", "CSE", 2, 3, "Data Structures", "fac-1", false)
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(
                Subject("sub-1", "CSE", 2, 3, "DS Old", "fac-1", false),
                target,
            )
        }
        val unitRepo = FakeUnitRepository()
        val vm = SubjectDetailViewModel(
            subjectRepo,
            unitRepo,
            FakeQuizRepository(),
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        vm.configure("sub-1", UserRole.ADMIN, "adm-1")

        val detail = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(detail.canMerge)
        assertEquals(listOf("sub-2"), detail.mergeTargets.map { it.id })

        vm.openMergePicker()
        assertTrue(vm.screenState.value.isMergePickerOpen)

        vm.selectMergeTarget(target)
        assertFalse(vm.screenState.value.isMergePickerOpen)
        assertEquals("sub-2", vm.screenState.value.mergeConfirmTarget?.id)

        vm.confirmMerge()
        assertEquals(listOf("sub-1" to "sub-2"), subjectRepo.mergeCalls)
        assertTrue(vm.screenState.value.mergedCompleted)
    }

    @Test
    fun `student sees only published quizzes (open and live)`() {
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(Subject("sub-1", "CSE", 2, 3, "DSA", "fac-1", false))
        }
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(
                QuizSummary("q-pub-open", "Published Open", "sub-1", null, QuizKind.OPEN, true, false, 3, QuizStatus.PUBLISHED, "fac-1", 5, ""),
                QuizSummary("q-draft-open", "Draft Open", "sub-1", null, QuizKind.OPEN, false, false, null, QuizStatus.DRAFT, "fac-1", 5, ""),
                QuizSummary("q-arch-open", "Archived Open", "sub-1", null, QuizKind.OPEN, false, false, null, QuizStatus.ARCHIVED, "fac-1", 5, ""),
                QuizSummary("q-pub-live", "Published Live", "sub-1", null, QuizKind.LIVE, false, false, null, QuizStatus.PUBLISHED, "fac-1", 5, ""),
            )
        }
        val vm = SubjectDetailViewModel(
            subjectRepo,
            FakeUnitRepository(),
            quizRepo,
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        vm.configure("sub-1", UserRole.STUDENT, "stu-1")

        val detail = (vm.screenState.value.contentState as UiState.Content).data
        assertEquals(listOf("q-pub-open", "q-pub-live"), detail.quizzes.map { it.quiz.id })
        assertTrue(detail.quizzes.none { it.canManage })
    }

    @Test
    fun `faculty manages only own quizzes and can publish, archive, and delete draft`() {
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(Subject("sub-1", "CSE", 2, 3, "DSA", "fac-1", false))
        }
        val ownDraft = QuizSummary("qz-own", "Own Draft", "sub-1", null, QuizKind.OPEN, false, false, null, QuizStatus.DRAFT, "fac-1", 3, "")
        val otherPub = QuizSummary("qz-other", "Other Published", "sub-1", null, QuizKind.OPEN, false, false, null, QuizStatus.PUBLISHED, "fac-2", 4, "")
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(ownDraft, otherPub)
        }

        val vm = SubjectDetailViewModel(
            subjectRepo,
            FakeUnitRepository(),
            quizRepo,
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        vm.configure("sub-1", UserRole.FACULTY, "fac-1")

        var detail = (vm.screenState.value.contentState as UiState.Content).data
        assertTrue(detail.quizzes.first { it.quiz.id == "qz-own" }.canManage)
        assertFalse(detail.quizzes.first { it.quiz.id == "qz-other" }.canManage)

        vm.publishQuiz(ownDraft)
        assertEquals("qz-own" to QuizStatus.PUBLISHED, quizRepo.statusTransitions.last())

        val nowPublished = (vm.screenState.value.contentState as UiState.Content).data.quizzes.first { it.quiz.id == "qz-own" }.quiz
        vm.archiveQuiz(nowPublished)
        assertEquals("qz-own" to QuizStatus.ARCHIVED, quizRepo.statusTransitions.last())

        val tempDraft = QuizSummary("qz-tmp", "Temp Draft", "sub-1", null, QuizKind.OPEN, false, false, null, QuizStatus.DRAFT, "fac-1", 1, "")
        quizRepo.quizzesFlow.value = quizRepo.quizzesFlow.value + tempDraft
        vm.openDeleteQuizDialog(tempDraft)
        assertEquals("qz-tmp", vm.screenState.value.deleteQuizTarget?.id)
        vm.confirmDeleteQuiz()
        assertEquals(listOf("qz-tmp"), quizRepo.deletedIds)
        detail = (vm.screenState.value.contentState as UiState.Content).data
        assertFalse(detail.quizzes.any { it.quiz.id == "qz-tmp" })
    }

    @Test
    fun `results permission allows faculty only on own quizzes with attempts and allows admin on all`() {
        val subjectRepo = FakeSubjectRepository().apply {
            subjectsFlow.value = listOf(Subject("sub-1", "CSE", 2, 3, "DSA", "fac-1", false))
        }
        val ownWithAttempts = QuizSummary(
            "qz-own-att", "Own With Attempts", "sub-1", null, QuizKind.LIVE, false, false,
            null, QuizStatus.PUBLISHED, "fac-1", 4, "", hasAttempts = true,
        )
        val ownNoAttempts = QuizSummary(
            "qz-own-empty", "Own No Attempts", "sub-1", null, QuizKind.OPEN, false, false,
            null, QuizStatus.PUBLISHED, "fac-1", 4, "", hasAttempts = false,
        )
        val otherWithAttempts = QuizSummary(
            "qz-other-att", "Other With Attempts", "sub-1", null, QuizKind.OPEN, false, false,
            null, QuizStatus.PUBLISHED, "fac-2", 4, "", hasAttempts = true,
        )
        val quizRepo = FakeQuizRepository().apply {
            quizzesFlow.value = listOf(ownWithAttempts, ownNoAttempts, otherWithAttempts)
        }

        val facVm = SubjectDetailViewModel(
            subjectRepo,
            FakeUnitRepository(),
            quizRepo,
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        facVm.configure("sub-1", UserRole.FACULTY, "fac-1")
        val facQuizzes = (facVm.screenState.value.contentState as UiState.Content).data.quizzes
        assertTrue(facQuizzes.first { it.quiz.id == "qz-own-att" }.let { it.canManage && it.quiz.hasAttempts })
        assertFalse(facQuizzes.first { it.quiz.id == "qz-own-empty" }.let { it.canManage && it.quiz.hasAttempts })
        assertFalse(facQuizzes.first { it.quiz.id == "qz-other-att" }.let { it.canManage && it.quiz.hasAttempts })

        val adminVm = SubjectDetailViewModel(
            subjectRepo,
            FakeUnitRepository(),
            quizRepo,
            FakeAttemptRepository(),
            ServerClock(FakeTimeSource()),
        )
        adminVm.configure("sub-1", UserRole.ADMIN, "adm-1")
        val adminQuizzes = (adminVm.screenState.value.contentState as UiState.Content).data.quizzes
        assertTrue(adminQuizzes.first { it.quiz.id == "qz-own-att" }.let { it.canManage && it.quiz.hasAttempts })
        assertTrue(adminQuizzes.first { it.quiz.id == "qz-other-att" }.let { it.canManage && it.quiz.hasAttempts })
        assertFalse(adminQuizzes.first { it.quiz.id == "qz-own-empty" }.let { it.canManage && it.quiz.hasAttempts })
    }
}
