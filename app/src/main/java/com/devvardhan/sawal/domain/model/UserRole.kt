package com.devvardhan.sawal.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class UserRole {
    @SerialName("student")
    STUDENT,

    @SerialName("faculty")
    FACULTY,

    @SerialName("admin")
    ADMIN,
}
