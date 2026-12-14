package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fleet_cars")
data class FleetCarEntity(
    @PrimaryKey
    val carId: String,
    val modelName: String,
    val plateNumber: String,
    val fleetTypeName: String, // "MG_WINDSOR", "ERTIGA_6SEATER", "SWIFT_DZIRE"
    val totalSeats: Int,
    val seat1Price: Int,
    val otherSeatsPrice: Int,
    val charterPrice: Int,
    val driverId: String,
    val driverName: String,
    val driverPhone: String,
    val currentLocation: String,
    val departureTime: String,
    val arrivalTime: String,
    val isAvailable: Boolean = true,
    val unavailableDateSlotsCsv: String = "", // e.g. "Today, 06 Nov|07:30 AM"
    val blockedSeatIdsCsv: String = "", // e.g. "1,3"
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "fleet_drivers")
data class DriverEntity(
    @PrimaryKey
    val driverId: String,
    val driverName: String,
    val driverPhone: String,
    val assignedCarId: String,
    val assignedCarModel: String,
    val assignedPlateNumber: String,
    val currentLocation: String,
    val latitude: Double = 22.7533, // Default MP Highway coordinates (Indore)
    val longitude: Double = 75.8937,
    val speedKmH: Int = 65,
    val headingDegrees: Float = 45f,
    val dutyStatus: String = "ON_DUTY", // "ON_DUTY", "IN_TRANSIT", "REST_BREAK"
    val rating: Float = 4.95f,
    val totalTrips: Int = 1200,
    val updatedAt: Long = System.currentTimeMillis()
)
