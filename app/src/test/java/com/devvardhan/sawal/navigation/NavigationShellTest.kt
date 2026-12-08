package com.devvardhan.sawal.navigation

import com.devvardhan.sawal.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationShellTest {

    @Test
    fun `student role has Home Browse History Profile tabs`() {
        val tabs = NavigationShell.tabsForRole(UserRole.STUDENT)
        assertEquals(
            listOf("student_home", "student_browse", "student_history", "profile"),
            tabs.map { it.routeKey },
        )
    }

    @Test
    fun `faculty role has Home Subjects Quizzes Profile tabs`() {
        val tabs = NavigationShell.tabsForRole(UserRole.FACULTY)
        assertEquals(
            listOf("faculty_home", "faculty_subjects", "faculty_quizzes", "profile"),
            tabs.map { it.routeKey },
        )
    }

    @Test
    fun `admin role has Approvals with badge Subjects Quizzes Profile tabs`() {
        val tabs = NavigationShell.tabsForRole(UserRole.ADMIN, adminPendingCount = 3)
        assertEquals(
            listOf("admin_approvals", "admin_subjects", "admin_quizzes", "profile"),
            tabs.map { it.routeKey },
        )
        assertEquals(3, tabs.first().badgeCount)
        assertEquals(listOf(0, 0, 0), tabs.drop(1).map { it.badgeCount })
    }
}
