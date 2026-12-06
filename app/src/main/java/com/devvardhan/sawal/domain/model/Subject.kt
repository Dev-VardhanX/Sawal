package com.devvardhan.sawal.domain.model

data class Subject(
    val id: String,
    val branch: String,
    val year: Int,
    val semester: Int,
    val name: String,
    val createdBy: String,
    val archived: Boolean,
)
