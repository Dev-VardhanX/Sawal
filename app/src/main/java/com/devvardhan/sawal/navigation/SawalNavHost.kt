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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.devvardhan.sawal.domain.importer.ImportSourceKind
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
import com.devvardhan.sawal.feature.importer.FormatGuideScreen
import com.devvardhan.sawal.feature.importer.ImportPasteRouteScreen
import com.devvardhan.sawal.feature.importer.ImportPreviewRouteScreen
import com.devvardhan.sawal.feature.leaderboard.LeaderboardRouteScreen
import com.devvardhan.sawal.feature.questions.QuestionFormRouteScreen
import com.devvardhan.sawal.feature.questions.UnitQuestionsRouteScreen
import com.devvardhan.sawal.feature.quiz.AttemptHistoryRouteScreen
import com.devvardhan.sawal.feature.quiz.AttemptReviewRouteScreen
import com.devvardhan.sawal.feature.quiz.LiveQuizLobbyRouteScreen
import com.devvardhan.sawal.feature.quiz.LiveQuizPlayerRouteScreen
import com.devvardhan.sawal.feature.quiz.LiveQuizResultRouteScreen
import com.devvardhan.sawal.feature.quiz.LiveSubmitReason
import com.devvardhan.sawal.feature.quiz.OpenQuizPlayerRouteScreen
import com.devvardhan.sawal.feature.quiz.OpenQuizResultRouteScreen
import com.devvardhan.sawal.feature.quiz.QuizBuilderRouteScreen
import com.devvardhan.sawal.feature.quiz.StudentQuizDetailRouteScreen
import com.devvardhan.sawal.feature.results.QuizResultsRouteScreen
import com.devvardhan.sawal.feature.settings.PrivacyDataRouteScreen
import com.devvardhan.sawal.feature.settings.SettingsRouteScreen
import com.devvardhan.sawal.feature.subjects.SubjectDetailRouteScreen

@Composable
fun SawalNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    authSessionViewModel: AuthSessionViewModel = hiltViewModel(),
) {
    val sessionUiState by authSessionViewModel.uiState.collectAsStateWithLifecycle()
    val targetRoute = resolveDestination(sessionUiState.authState)
    var lastRoutedKey by rememberSaveable {
        mutableStateOf<String?>(AuthRouter.destinationKey(LoadingRoute))
    }

    // AuthState is the single authority for top-level routing, clearing the back stack only on real destination change.
    LaunchedEffect(targetRoute) {
        if (AuthRouter.shouldNavigate(lastRoutedKey, targetRoute)) {
            lastRoutedKey = AuthRouter.destinationKey(targetRoute)
            navController.navigate(targetRoute) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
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
                    onQuizClick = { quizId ->
                        navController.navigate(StudentQuizDetailRoute(quizId))
                    },
                    onHistoryClick = {
                        navController.navigate(AttemptHistoryRoute)
                    },
                    onSettingsClick = {
                        navController.navigate(SettingsRoute)
                    },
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
                    onSettingsClick = {
                        navController.navigate(SettingsRoute)
                    },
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
                    onSettingsClick = {
                        navController.navigate(SettingsRoute)
                    },
                )
            }
        }
        composable<SettingsRoute> {
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                SettingsRouteScreen(
                    profile = active.profile,
                    onBack = { navController.popBackStack() },
                    onOpenPrivacy = { navController.navigate(PrivacyDataRoute) },
                    onSignOut = authSessionViewModel::signOut,
                )
            }
        }
        composable<PrivacyDataRoute> {
            if (sessionUiState.authState is AuthState.Active) {
                PrivacyDataRouteScreen(
                    onBack = { navController.popBackStack() },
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
                    onOpenQuizResults = { quizId ->
                        if (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN) {
                            navController.navigate(QuizResultsRoute(quizId = quizId))
                        }
                    },
                )
            }
        }
        composable<UnitQuestionsRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<UnitQuestionsRoute>()
                val addedCount by backStackEntry.savedStateHandle
                    .getStateFlow<Int?>("import_added_count", null)
                    .collectAsStateWithLifecycle()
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
                    onImportPaste = {
                        navController.navigate(
                            ImportPasteRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                            ),
                        )
                    },
                    onImportDocx = { uriStr ->
                        navController.navigate(
                            ImportPreviewRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                                sourceKind = ImportSourceKind.DOCX.name,
                                uriStrings = listOf(uriStr),
                                draftKey = "docx-${uriStr.hashCode()}",
                            ),
                        )
                    },
                    onImportPdf = { uriStr ->
                        navController.navigate(
                            ImportPreviewRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                                sourceKind = ImportSourceKind.PDF.name,
                                uriStrings = listOf(uriStr),
                                draftKey = "pdf-${uriStr.hashCode()}",
                            ),
                        )
                    },
                    onImportPhotos = { uris ->
                        navController.navigate(
                            ImportPreviewRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                                sourceKind = ImportSourceKind.PHOTOS.name,
                                uriStrings = uris,
                                draftKey = "photos-${uris.hashCode()}",
                            ),
                        )
                    },
                    onOpenFormatGuide = {
                        navController.navigate(FormatGuideRoute)
                    },
                    importAddedCount = addedCount,
                    onImportNoticeShown = {
                        backStackEntry.savedStateHandle["import_added_count"] = null
                    },
                )
            }
        }
        composable<ImportPasteRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<ImportPasteRoute>()
                ImportPasteRouteScreen(
                    onBack = { navController.popBackStack() },
                    onOpenFormatGuide = { navController.navigate(FormatGuideRoute) },
                    onProceedToPreview = { draftKey ->
                        navController.navigate(
                            ImportPreviewRoute(
                                subjectId = route.subjectId,
                                unitId = route.unitId,
                                sourceKind = ImportSourceKind.PASTE.name,
                                uriStrings = emptyList(),
                                draftKey = draftKey,
                            ),
                        ) {
                            popUpTo(ImportPasteRoute(route.subjectId, route.unitId)) { inclusive = true }
                        }
                    },
                )
            }
        }
        composable<FormatGuideRoute> {
            FormatGuideScreen(onBack = { navController.popBackStack() })
        }
        composable<ImportPreviewRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<ImportPreviewRoute>()
                val kind = ImportSourceKind.entries.firstOrNull { it.name == route.sourceKind }
                    ?: ImportSourceKind.PASTE
                ImportPreviewRouteScreen(
                    subjectId = route.subjectId,
                    unitId = route.unitId,
                    sourceKind = kind,
                    uriStrings = route.uriStrings,
                    draftKey = route.draftKey,
                    onCompleted = { addedCount ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "import_added_count",
                            addedCount,
                        )
                        navController.popBackStack()
                    },
                    onCancelled = { navController.popBackStack() },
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
        composable<QuizResultsRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null && (active.role == UserRole.FACULTY || active.role == UserRole.ADMIN)) {
                val route = backStackEntry.toRoute<QuizResultsRoute>()
                QuizResultsRouteScreen(
                    quizId = route.quizId,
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
                    onStartOrResumeOpen = { qid ->
                        navController.navigate(OpenQuizPlayerRoute(quizId = qid))
                    },
                    onJoinLiveLobby = { qid ->
                        navController.navigate(LiveQuizLobbyRoute(quizId = qid))
                    },
                    onResumeLivePlayer = { qid ->
                        navController.navigate(LiveQuizPlayerRoute(quizId = qid))
                    },
                    onOpenLeaderboard = { qid ->
                        navController.navigate(LeaderboardRoute(quizId = qid))
                    },
                    onOpenReview = { attemptId ->
                        navController.navigate(AttemptReviewRoute(attemptId = attemptId))
                    },
                )
            }
        }
        composable<LiveQuizLobbyRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<LiveQuizLobbyRoute>()
                LiveQuizLobbyRouteScreen(
                    quizId = route.quizId,
                    onBack = { navController.popBackStack() },
                    onStartLiveQuiz = { qid ->
                        navController.navigate(LiveQuizPlayerRoute(quizId = qid)) {
                            popUpTo(LiveQuizLobbyRoute(quizId = qid)) { inclusive = true }
                        }
                    },
                )
            }
        }
        composable<LiveQuizPlayerRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<LiveQuizPlayerRoute>()
                LiveQuizPlayerRouteScreen(
                    quizId = route.quizId,
                    onNavigateToResult = { ev ->
                        navController.navigate(
                            LiveQuizResultRoute(
                                quizId = ev.quizId,
                                attemptId = ev.attemptId,
                                reason = ev.reason.wireValue,
                                score = ev.score,
                                total = ev.total,
                                countsForLeaderboard = ev.countsForLeaderboard,
                                isReplay = ev.isReplay,
                            ),
                        ) {
                            popUpTo(LiveQuizPlayerRoute(quizId = route.quizId)) { inclusive = true }
                        }
                    },
                )
            }
        }
        composable<LiveQuizResultRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<LiveQuizResultRoute>()
                LiveQuizResultRouteScreen(
                    quizId = route.quizId,
                    attemptId = route.attemptId,
                    reason = LiveSubmitReason.fromWire(route.reason),
                    score = route.score,
                    total = route.total,
                    countsForLeaderboard = route.countsForLeaderboard,
                    isReplay = route.isReplay,
                    onOpenLeaderboard = { qid ->
                        navController.navigate(LeaderboardRoute(quizId = qid))
                    },
                    onOpenReview = { aid ->
                        navController.navigate(AttemptReviewRoute(attemptId = aid))
                    },
                    onDone = { navController.popBackStack() },
                )
            }
        }
        composable<LeaderboardRoute> { backStackEntry ->
            val active = sessionUiState.authState as? AuthState.Active
            if (active != null) {
                val route = backStackEntry.toRoute<LeaderboardRoute>()
                LeaderboardRouteScreen(
                    quizId = route.quizId,
                    onBack = { navController.popBackStack() },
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
                    onResumeLiveQuiz = { qid ->
                        navController.navigate(LiveQuizPlayerRoute(quizId = qid))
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
