package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BookingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooking(booking: BookingEntity)

    @Query("SELECT * FROM bookings ORDER BY createdAt DESC")
    fun getAllBookings(): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings WHERE customerMobile = :mobile ORDER BY createdAt DESC")
    fun getBookingsByCustomer(mobile: String): Flow<List<BookingEntity>>

    @Query("SELECT * FROM bookings WHERE pnr = :pnr LIMIT 1")
    fun getBookingByPnr(pnr: String): Flow<BookingEntity?>

    @Query("UPDATE bookings SET bookingStatus = :status WHERE pnr = :pnr")
    suspend fun updateBookingStatus(pnr: String, status: String)

    @Query("DELETE FROM bookings WHERE pnr = :pnr")
    suspend fun deleteBooking(pnr: String)
}
