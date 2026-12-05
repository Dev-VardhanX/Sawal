package com.devvardhan.sawal.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AccountStatus {
    @SerialName("incomplete")
    INCOMPLETE,

    @SerialName("pending")
    PENDING,

    @SerialName("active")
    ACTIVE,

    @SerialName("rejected")
    REJECTED,
}
