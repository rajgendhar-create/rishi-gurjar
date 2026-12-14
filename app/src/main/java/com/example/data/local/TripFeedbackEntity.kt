package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trip_feedbacks")
data class TripFeedbackEntity(
    @PrimaryKey
    val feedbackId: String,
    val bookingPnr: String,
    val customerMobile: String,
    val customerName: String,
    val driverName: String,
    val carModel: String,
    val driverRating: Int, // 1 to 5
    val vehicleRating: Int, // 1 to 5
    val comment: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
