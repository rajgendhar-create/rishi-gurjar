package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PricingTariffDao {

    @Query("SELECT * FROM pricing_tariffs WHERE id = :id LIMIT 1")
    fun getTariffFlow(id: String = "DEFAULT_TARIFF"): Flow<PricingTariffEntity?>

    @Query("SELECT * FROM pricing_tariffs WHERE id = :id LIMIT 1")
    suspend fun getTariffOnce(id: String = "DEFAULT_TARIFF"): PricingTariffEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTariff(tariff: PricingTariffEntity)
}
