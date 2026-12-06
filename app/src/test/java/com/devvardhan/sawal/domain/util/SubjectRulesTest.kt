package com.devvardhan.sawal.domain.util

import com.devvardhan.sawal.domain.model.Subject
import com.devvardhan.sawal.domain.model.SubjectUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectRulesTest {

    @Test
    fun `derives year from semester using integer division`() {
        assertEquals(1, SubjectRules.yearForSemester(1))
        assertEquals(1, SubjectRules.yearForSemester(2))
        assertEquals(2, SubjectRules.yearForSemester(3))
        assertEquals(2, SubjectRules.yearForSemester(4))
        assertEquals(3, SubjectRules.yearForSemester(5))
        assertEquals(4, SubjectRules.yearForSemester(8))
    }

    @Test
    fun `picks default semester from student year`() {
        assertEquals(1, SubjectRules.defaultSemesterForYear(1))
        assertEquals(3, SubjectRules.defaultSemesterForYear(2))
        assertEquals(5, SubjectRules.defaultSemesterForYear(3))
        assertEquals(7, SubjectRules.defaultSemesterForYear(4))
        assertEquals(1, SubjectRules.defaultSemesterForYear(null))
        assertEquals(1, SubjectRules.defaultSemesterForYear(9))
    }

    @Test
    fun `matches student branch ignoring case and extra whitespace or returns null`() {
        val branches = listOf("Computer Science", "ECE", "Mechanical")

        assertEquals(
            "Computer Science",
            SubjectRules.defaultBranchForStudent("  computer   science ", branches),
        )
        assertEquals("ECE", SubjectRules.defaultBranchForStudent("ece", branches))
        assertNull(SubjectRules.defaultBranchForStudent("Civil", branches))
        assertNull(SubjectRules.defaultBranchForStudent("   ", branches))
        assertNull(SubjectRules.defaultBranchForStudent(null, branches))
    }

    @Test
    fun `validates subject and unit names from 2 to 100 trimmed characters`() {
        assertEquals(NameValidationError.TOO_SHORT, SubjectRules.validateName(" A "))
        assertEquals(NameValidationError.TOO_LONG, SubjectRules.validateName("a".repeat(101)))
        assertNull(SubjectRules.validateName("  OS  "))
        assertNull(SubjectRules.validateName("a".repeat(100)))
    }

    @Test
    fun `detects duplicate active subjects and units ignoring case and spaces`() {
        val subjects = listOf(
            Subject("s1", "Computer Science", 2, 3, "Data Structures", "f1", archived = false),
            Subject("s2", "Computer Science", 2, 3, "Old Course", "f1", archived = true),
        )

        assertTrue(SubjectRules.hasDuplicateSubject(subjects, " computer   science ", 3, " data structures "))
        assertFalse(SubjectRules.hasDuplicateSubject(subjects, "Computer Science", 3, "Data Structures", excludeSubjectId = "s1"))
        assertFalse(SubjectRules.hasDuplicateSubject(subjects, "Computer Science", 3, "Old Course"))

        val units = listOf(SubjectUnit("u1", "s1", "Arrays", 0))
        assertTrue(SubjectRules.hasDuplicateUnit(units, " arrays "))
        assertFalse(SubjectRules.hasDuplicateUnit(units, "arrays", excludeUnitId = "u1"))
    }
}
