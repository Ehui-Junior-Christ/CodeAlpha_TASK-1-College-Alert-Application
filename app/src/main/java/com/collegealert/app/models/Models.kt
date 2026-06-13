package com.collegealert.app.models

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "student",
    val avatarUrl: String = ""
)

data class CollegeEvent(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val date: Long = 0L,
    val location: String = "",
    val category: String = "Avis Importants",
    val createdBy: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String = "",
    val imageUrl: String = "",
    val isUrgent: Boolean = false,
    val interestedCount: Int = 0,
    val interestedUsers: Map<String, Boolean> = emptyMap()
)
