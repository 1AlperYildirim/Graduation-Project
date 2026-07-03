package com.example.bletest.features.family

enum class FamilyStatus {
    Safe, Unknown
}

data class FamilyMember(
    val id: Int,
    val name: String,
    val status: FamilyStatus,
    val location: String,
    val lastSeen: String
)