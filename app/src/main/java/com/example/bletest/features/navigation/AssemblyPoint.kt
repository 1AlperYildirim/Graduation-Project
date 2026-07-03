package com.example.bletest.features.navigation

import android.location.Location

data class AssemblyPoint(
    val id: Int,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val areaNote: String,
    val priority: Int
)

object AssemblyPointCatalog {
    val ankara = listOf(
        AssemblyPoint(1, "Kizilay Assembly Area", 39.9208, 32.8541, "Central open square", 1),
        AssemblyPoint(2, "Anitkabir Open Ground", 39.9250, 32.8369, "Large open ceremonial zone", 1),
        AssemblyPoint(3, "Genclik Park Gathering Point", 39.9449, 32.8574, "Park-side assembly area", 2),
        AssemblyPoint(4, "Hacettepe Medical Triage", 39.9329, 32.8677, "Hospital-adjacent triage access", 1),
        AssemblyPoint(5, "Sogutozu Civic Shelter", 39.9165, 32.8147, "Transit-friendly evacuation point", 2)
    )

    fun nearest(latitude: Double?, longitude: Double?): AssemblyPoint? {
        if (latitude == null || longitude == null) return ankara.first()
        return ankara.minByOrNull {
            val results = FloatArray(1)
            Location.distanceBetween(latitude, longitude, it.latitude, it.longitude, results)
            results[0]
        }
    }
}