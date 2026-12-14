package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pricing_tariffs")
data class PricingTariffEntity(
    @PrimaryKey
    val id: String = "DEFAULT_TARIFF",
    val windsorPerKmRate: Double = 20.0, // ₹20 per km
    val dzirePerKmRate: Double = 15.0,  // ₹15/km
    val alticaPerKmRate: Double = 18.0, // ₹18/km
    val fullCarMultiplier: Double = 1.0,
    val seasonalSurgeMultiplier: Double = 1.0, // e.g. 1.0 = Normal, 1.2 = Peak/Festive
    val seasonName: String = "Regular Highway Tariff",
    val activeDestinationsCsv: String = "Indore,Harda",
    val lastUpdated: Long = System.currentTimeMillis(),
    val updatedBy: String = "9926666309"
)
