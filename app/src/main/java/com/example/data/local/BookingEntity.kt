package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookings")
data class BookingEntity(
    @PrimaryKey
    val pnr: String,
    val customerMobile: String,
    val customerName: String,
    val routeFrom: String,
    val routeTo: String,
    val carModel: String,
    val seatNumbers: String,
    val seatCount: Int,
    val travelerDetailsJson: String,
    val baseFare: Double,
    val discountApplied: Double,
    val totalFare: Double,
    val paymentMethod: String,
    val phonePeUtr: String,
    val bookingStatus: String = "CONFIRMED",
    val travelDate: String,
    val departureTime: String,
    val createdAt: Long = System.currentTimeMillis()
)
