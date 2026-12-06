package com.devvardhan.sawal.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute

@Serializable
data object LoadingRoute : AppRoute

@Serializable
data object SignInRoute : AppRoute

@Serializable
data object RoleChoiceRoute : AppRoute

@Serializable
data object StudentProfileRoute : AppRoute

@Serializable
data object FacultyRequestRoute : AppRoute

@Serializable
data object PendingRoute : AppRoute

@Serializable
data object RejectedRoute : AppRoute

@Serializable
data object StudentHomeRoute : AppRoute

@Serializable
data object FacultyHomeRoute : AppRoute

@Serializable
data object AdminHomeRoute : AppRoute

@Serializable
data class SubjectDetailRoute(val subjectId: String) : AppRoute

@Serializable
data class UnitQuestionsRoute(
    val subjectId: String,
    val unitId: String,
) : AppRoute

@Serializable
data class QuestionFormRoute(
    val subjectId: String,
    val unitId: String,
    val questionId: String? = null,
) : AppRoute

@Serializable
data class QuizBuilderRoute(
    val subjectId: String,
    val quizId: String? = null,
) : AppRoute

@Serializable
data class StudentQuizDetailRoute(val quizId: String) : AppRoute

@Serializable
data class OpenQuizPlayerRoute(val quizId: String) : AppRoute

@Serializable
data class OpenQuizResultRoute(
    val quizId: String,
    val attemptId: String,
) : AppRoute

@Serializable
data class AttemptReviewRoute(val attemptId: String) : AppRoute

@Serializable
data object AttemptHistoryRoute : AppRoute
