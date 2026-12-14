package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface DiscountCouponDao {

    @Query("SELECT * FROM discount_coupons ORDER BY createdTimestamp DESC")
    fun getAllCouponsFlow(): Flow<List<DiscountCouponEntity>>

    @Query("SELECT * FROM discount_coupons WHERE UPPER(code) = UPPER(:code) AND isActive = 1 LIMIT 1")
    suspend fun getActiveCoupon(code: String): DiscountCouponEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCoupon(coupon: DiscountCouponEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllCoupons(coupons: List<DiscountCouponEntity>)

    @Query("UPDATE discount_coupons SET isActive = :isActive WHERE code = :code")
    suspend fun setCouponStatus(code: String, isActive: Boolean)

    @Delete
    suspend fun deleteCoupon(coupon: DiscountCouponEntity)

    @Query("DELETE FROM discount_coupons WHERE code = :code")
    suspend fun deleteCouponByCode(code: String)

    @Query("SELECT COUNT(*) FROM discount_coupons")
    suspend fun getCount(): Int
}
