package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateProfile(profile: CustomerProfileEntity)

    @Query("SELECT * FROM customers WHERE mobileNumber = :mobile LIMIT 1")
    fun getProfile(mobile: String): Flow<CustomerProfileEntity?>

    @Query("UPDATE customers SET walletBalance = :newBalance WHERE mobileNumber = :mobile")
    suspend fun updateWalletBalance(mobile: String, newBalance: Double)

    @Query("UPDATE customers SET membershipType = :membership, hasCrown = :hasCrown, membershipPaymentUtr = :utr WHERE mobileNumber = :mobile")
    suspend fun updateMembership(mobile: String, membership: String, hasCrown: Boolean, utr: String)

    @Query("UPDATE customers SET latitude = :lat, longitude = :lng, currentCity = :city, liveAddress = :address, lastLocationUpdate = :timestamp WHERE mobileNumber = :mobile")
    suspend fun updateLocation(mobile: String, lat: Double, lng: Double, city: String, address: String, timestamp: Long)

    @Query("SELECT * FROM customers ORDER BY registeredAt DESC")
    fun getAllProfiles(): Flow<List<CustomerProfileEntity>>

    @Query("DELETE FROM customers WHERE mobileNumber = :mobile")
    suspend fun deleteProfile(mobile: String)
}
