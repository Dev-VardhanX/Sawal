package com.devvardhan.sawal.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.ui.ErrorState
import com.devvardhan.sawal.core.ui.LoadingState
import com.devvardhan.sawal.domain.model.AuthState
import com.devvardhan.sawal.domain.model.UserRole
import com.devvardhan.sawal.feature.admin.AdminHomeRouteScreen
import com.devvardhan.sawal.feature.auth.AuthSessionUiState
import com.devvardhan.sawal.feature.auth.AuthSessionViewModel
import com.devvardhan.sawal.feature.auth.FacultyRequestRouteScreen
import com.devvardhan.sawal.feature.auth.PendingScreen
import com.devvardhan.sawal.feature.auth.RejectedScreen
import com.devvardhan.sawal.feature.auth.RoleChoiceScreen
import com.devvardhan.sawal.feature.auth.SignInRouteScreen
import com.devvardhan.sawal.feature.auth.StudentProfileRouteScreen
import com.devvardhan.sawal.feature.home.FacultyHomeScreen
import com.devvardhan.sawal.feature.home.StudentHomeScreen
import com.devvardhan.sawal.feature.questions.QuestionFormRouteScreen
import com.devvardhan.sawal.feature.questions.UnitQuestionsRouteScreen
import com.devvardhan.sawal.feature.quiz.AttemptHistoryRouteScreen
import com.devvardhan.sawal.feature.quiz.AttemptReviewRouteScreen
import com.devvardhan.sawal.feature.quiz.OpenQuizPlayerRouteScreen
import com.devvardhan.sawal.feature.quiz.OpenQuizResultRouteScreen
import com.devvardhan.sawal.feature.quiz.QuizBuilderRouteScreen
import com.devvardhan.sawal.feature.quiz.StudentQuizDetailRouteScreen
import com.devvardhan.sawal.feature.subjects.SubjectDetailRouteScreen

@Composable
fun SawalNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    authSessionViewModel: AuthSessionViewModel = hiltViewModel(),
) {
    val sessionUiState by authSessionViewModel.uiState.collectAsStateWithLifecycle()
    val targetRoute = resolveDestination(sessionUiState.authState)

    // AuthState is the single authority for top-level routing and clears the back stack on change.
    LaunchedEffect(targetRoute) {
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = LoadingRoute,
        modifier = modifier,
    ) {
        composable<LoadingRoute> {
            AuthLoadingGate(
                sessionUiState = sessionUiState,
                onRetry = authSessionViewModel::retryProfileLoad,
                onSignOut = authSessionViewModel::signOut,
            )
        }
        composable<SignInRoute> {
            SignInRouteScreen()
        }
        composable<RoleChoiceRoute> {
            if (sessionUiState.authState is AuthState.NeedsOnboarding) {
                RoleChoiceScreen(
                    onSelectStudent = { navController.navigate(StudentProfileRoute) },
                    onSelectFaculty = { navController.navigate(FacultyRequestRoute) },
                    onSignOut = authSessionViewModel::signOut,
                )
            }
        }
        composable<StudentProfileRoute> {
            if (sessionUiState.authState is AuthState.NeedsOnboarding) {
                StudentProfileRouteScreen()
            }
        }
        composable<FacultyRequestRoute> {
            if (sessionUiState.authState is AuthState.NeedsOnboarding) {
                FacultyRequestRouteScreen()
            }
        }
        composable<PendingRoute> {
            if (sessionUiState.authState is AuthState.Pending) {
                PendingScreen(
                    isRefreshing = sessionUiState.isRefreshing,
                    error = sessionUiState.error,
                    isNoInternet = sessionUiState.isNoInternet,
                    onRefresh = authSessionViewModel::refreshProfile,
                    onSignOut = authSessionViewModel::signOut,
                )
            }
        }
        composable<RejectedRoute> {
            if (sessionUiState.authState is AuthState.Rejected) {
                RejectedScreen(onSignOut = authSessionViewModel::signOut)
            }
        }
        composable<StudentHomeRoute> {
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && active.role == UserRole.STUDENT) {
                StudentHomeScreen(
                    profile = active.profile,
                    onSubjectClick = { subjectId ->
                        navController.navigate(SubjectDetailRoute(subjectId))
                    },
                    onHistoryClick = {
                        navController.navigate(AttemptHistoryRoute)
                    },
                    onSignOut = authSessionViewModel::signOut,
                )
            }
        }
        composable<FacultyHomeRoute> {
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && active.role == UserRole.FACULTY) {
                FacultyHomeScreen(
                    profile = active.profile,
                    onSubjectClick = { subjectId ->
                        navController.navigate(SubjectDetailRoute(subjectId))
                    },
                    onSignOut = authSessionViewModel::signOut,
                )
            }
        }
        composable<AdminHomeRoute> {
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && active.role == UserRole.ADMIN) {
                AdminHomeRouteScreen(
                    adminProfile = active.profile,
                    onSubjectClick = { subjectId ->
                        navController.navigate(SubjectDetailRoute(subjectId))
                    },
                    onSignOut = authSessionViewModel::signOut,
                )
            }
        }
        composable<SubjectDetailRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<SubjectDetailRoute>()
                SubjectDetailRouteScreen(
                    subjectId = route.subjectId,
                    profile = active.profile,
                    onBack = { navController.popBackStack() },
                    onOpenUnitQuestions = { unitId ->
                        if (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN) {
                            navController.navigate(
                                UnitQuestionsRoute(
                                    subjectId = route.subjectId,
                                    unitId = unitId,
                                ),
                            )
                        }
                    },
                    onCreateQuiz = {
                        if (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN) {
                            navController.navigate(
                                QuizBuilderRoute(subjectId = route.subjectId),
                            )
                        }
                    },
                    onEditQuiz = { quizId ->
                        if (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN) {
                            navController.navigate(
                                QuizBuilderRoute(
                                    subjectId = route.subjectId,
                                    quizId = quizId,
                                ),
                            )
                        }
                    },
                    onOpenStudentQuiz = { quizId ->
                        navController.navigate(StudentQuizDetailRoute(quizId = quizId))
                    },
                )
            }
        }
        composable<UnitQuestionsRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<UnitQuestionsRoute>()
                UnitQuestionsRouteScreen(
                    subjectId = route.subjectId,
                    unitId = route.unitId,
                    profile = active.profile,
                    onBack = { navController.popBackStack() },
                    onAddQuestion = {
                        navController.navigate(
                            QuestionFormRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                            ),
                        )
                    },
                    onEditQuestion = { questionId ->
                        navController.navigate(
                            QuestionFormRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                                questionId = questionId,
                            ),
                        )
                    },
                )
            }
        }
        composable<QuestionFormRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<QuestionFormRoute>()
                QuestionFormRouteScreen(
                    subjectId = route.subjectId,
                    unitId = route.unitId,
                    questionId = route.questionId,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable<QuizBuilderRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<QuizBuilderRoute>()
                QuizBuilderRouteScreen(
                    subjectId = route.subjectId,
                    quizId = route.quizId,
                    profile = active.profile,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable<StudentQuizDetailRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<StudentQuizDetailRoute>()
                StudentQuizDetailRouteScreen(
                    quizId = route.quizId,
                    onBack = { navController.popBackStack() },
                    onStartOrResume = { qid ->
                        navController.navigate(OpenQuizPlayerRoute(quizId = qid))
                    },
                    onOpenReview = { attemptId ->
                        navController.navigate(AttemptReviewRoute(attemptId = attemptId))
                    },
                )
            }
        }
        composable<OpenQuizPlayerRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<OpenQuizPlayerRoute>()
                OpenQuizPlayerRouteScreen(
                    quizId = route.quizId,
                    onBack = { navController.popBackStack() },
                    onNavigateToResult = { qid, attemptId ->
                        navController.navigate(OpenQuizResultRoute(quizId = qid, attemptId = attemptId)) {
                            popUpTo(OpenQuizPlayerRoute(quizId = qid)) { inclusive = true }
                        }
                    },
                )
            }
        }
        composable<OpenQuizResultRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<OpenQuizResultRoute>()
                OpenQuizResultRouteScreen(
                    quizId = route.quizId,
                    attemptId = route.attemptId,
                    onReviewMistakes = { attemptId ->
                        navController.navigate(AttemptReviewRoute(attemptId = attemptId))
                    },
                    onRetake = { qid ->
                        navController.navigate(OpenQuizPlayerRoute(quizId = qid)) {
                            popUpTo(OpenQuizResultRoute(quizId = qid, attemptId = route.attemptId)) {
                                inclusive = true
                            }
                        }
                    },
                    onDone = { navController.popBackStack() },
                )
            }
        }
        composable<AttemptReviewRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<AttemptReviewRoute>()
                AttemptReviewRouteScreen(
                    attemptId = route.attemptId,
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable<AttemptHistoryRoute> {
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                AttemptHistoryRouteScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReview = { attemptId ->
                        navController.navigate(AttemptReviewRoute(attemptId = attemptId))
                    },
                    onResumeOpenQuiz = { qid ->
                        navController.navigate(OpenQuizPlayerRoute(quizId = qid))
                    },
                )
            }
        }
    }
}

@Composable
private fun AuthLoadingGate(
    sessionUiState: AuthSessionUiState,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
) {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        val error = sessionUiState.error
        if (error != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                ErrorState(
                    title = if (sessionUiState.isNoInternet) {
                        stringResource(R.string.error_no_internet_title)
                    } else {
                        null
                    },
                    message = error.asString(),
                    onRetry = onRetry,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.action_sign_out))
                }
            }
        } else {
            LoadingState(modifier = Modifier.padding(innerPadding))
        }
    }
}
