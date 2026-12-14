package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "discount_coupons")
data class DiscountCouponEntity(
    @PrimaryKey
    val code: String, // Uppercase promo code e.g. "LUNORA100"
    val discountAmount: Double, // e.g. 100.0
    val discountType: String = "FLAT_INR", // "FLAT_INR" or "PERCENTAGE"
    val description: String = "Special Owner Discount Coupon",
    val minBookingAmount: Double = 0.0,
    val isActive: Boolean = true,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val createdByOwner: String = "9926666309"
)
