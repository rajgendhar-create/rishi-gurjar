package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class CustomerProfileEntity(
    @PrimaryKey
    val mobileNumber: String,
    val fullName: String = "Lunora Traveler",
    val membershipType: String = "NONE", // "NONE", "YEARLY", "LIFETIME"
    val hasCrown: Boolean = false,
    val walletBalance: Double = 0.0, // Strictly NO free wallet balance
    val membershipPaymentUtr: String = "",
    val authMethod: String = "PHONE", // "PHONE" or "GOOGLE"
    val email: String = "",
    val registeredAt: Long = System.currentTimeMillis(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val currentCity: String = "",
    val liveAddress: String = "",
    val lastLocationUpdate: Long = 0L,
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val emergencyContactRelation: String = ""
)
