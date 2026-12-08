package com.devvardhan.sawal.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.devvardhan.sawal.R
import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.model.UserRole
import kotlin.reflect.KClass

data class RoleTabSpec(
    val route: AppRoute,
    val routeClass: KClass<out AppRoute>,
    val routeKey: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val badgeCount: Int = 0,
)

object NavigationShell {

    private val fullScreenRoutes: List<KClass<out AppRoute>> = listOf(
        LoadingRoute::class,
        SignInRoute::class,
        StudentProfileRoute::class,
        FacultyRequestRoute::class,
        PendingRoute::class,
        RejectedRoute::class,
        LiveQuizLobbyRoute::class,
        LiveQuizPlayerRoute::class,
        OpenQuizPlayerRoute::class,
        QuestionFormRoute::class,
        ImportPasteRoute::class,
        ImportPreviewRoute::class,
        FormatGuideRoute::class,
        QuizBuilderRoute::class,
    )

    fun tabsForRole(
        role: UserRole,
        adminPendingCount: Int = 0,
    ): List<RoleTabSpec> = when (role) {
        UserRole.STUDENT -> listOf(
            RoleTabSpec(
                route = StudentHomeRoute,
                routeClass = StudentHomeRoute::class,
                routeKey = "student_home",
                labelRes = R.string.tab_home,
                icon = Icons.Outlined.Home,
                selectedIcon = Icons.Filled.Home,
            ),
            RoleTabSpec(
                route = StudentBrowseRoute,
                routeClass = StudentBrowseRoute::class,
                routeKey = "student_browse",
                labelRes = R.string.tab_browse,
                icon = Icons.Outlined.Explore,
                selectedIcon = Icons.Filled.Explore,
            ),
            RoleTabSpec(
                route = AttemptHistoryRoute,
                routeClass = AttemptHistoryRoute::class,
                routeKey = "student_history",
                labelRes = R.string.tab_history,
                icon = Icons.Outlined.History,
                selectedIcon = Icons.Filled.History,
            ),
            RoleTabSpec(
                route = ProfileRoute,
                routeClass = ProfileRoute::class,
                routeKey = "profile",
                labelRes = R.string.tab_profile,
                icon = Icons.Outlined.Person,
                selectedIcon = Icons.Filled.Person,
            ),
        )
        UserRole.FACULTY -> listOf(
            RoleTabSpec(
                route = FacultyHomeRoute,
                routeClass = FacultyHomeRoute::class,
                routeKey = "faculty_home",
                labelRes = R.string.tab_home,
                icon = Icons.Outlined.Home,
                selectedIcon = Icons.Filled.Home,
            ),
            RoleTabSpec(
                route = FacultySubjectsRoute,
                routeClass = FacultySubjectsRoute::class,
                routeKey = "faculty_subjects",
                labelRes = R.string.tab_subjects,
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
            ),
            RoleTabSpec(
                route = FacultyQuizzesRoute,
                routeClass = FacultyQuizzesRoute::class,
                routeKey = "faculty_quizzes",
                labelRes = R.string.tab_quizzes,
                icon = Icons.Outlined.Quiz,
                selectedIcon = Icons.Filled.Quiz,
            ),
            RoleTabSpec(
                route = ProfileRoute,
                routeClass = ProfileRoute::class,
                routeKey = "profile",
                labelRes = R.string.tab_profile,
                icon = Icons.Outlined.Person,
                selectedIcon = Icons.Filled.Person,
            ),
        )
        UserRole.ADMIN -> listOf(
            RoleTabSpec(
                route = AdminHomeRoute,
                routeClass = AdminHomeRoute::class,
                routeKey = "admin_approvals",
                labelRes = R.string.tab_approvals,
                icon = Icons.Outlined.AdminPanelSettings,
                selectedIcon = Icons.Filled.AdminPanelSettings,
                badgeCount = adminPendingCount,
            ),
            RoleTabSpec(
                route = AdminSubjectsRoute,
                routeClass = AdminSubjectsRoute::class,
                routeKey = "admin_subjects",
                labelRes = R.string.tab_subjects,
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
            ),
            RoleTabSpec(
                route = AdminQuizzesRoute,
                routeClass = AdminQuizzesRoute::class,
                routeKey = "admin_quizzes",
                labelRes = R.string.tab_quizzes,
                icon = Icons.Outlined.Quiz,
                selectedIcon = Icons.Filled.Quiz,
            ),
            RoleTabSpec(
                route = ProfileRoute,
                routeClass = ProfileRoute::class,
                routeKey = "profile",
                labelRes = R.string.tab_profile,
                icon = Icons.Outlined.Person,
                selectedIcon = Icons.Filled.Person,
            ),
        )
    }

    fun isBottomBarVisible(
        destination: NavDestination?,
        authState: AuthState,
    ): Boolean {
        if (authState !is AuthState.Active || destination == null) return false
        return fullScreenRoutes.none { routeClass -> destination.hasRoute(routeClass) }
    }

    fun matchingTabForDestination(
        destination: NavDestination?,
        tabs: List<RoleTabSpec>,
    ): RoleTabSpec? {
        if (destination == null) return null
        return tabs.firstOrNull { tab -> destination.hasRoute(tab.routeClass) }
    }

    fun isNonFirstTabRoot(
        destination: NavDestination?,
        tabs: List<RoleTabSpec>,
    ): Boolean {
        val matched = matchingTabForDestination(destination, tabs) ?: return false
        return matched.routeKey != tabs.firstOrNull()?.routeKey
    }
}
