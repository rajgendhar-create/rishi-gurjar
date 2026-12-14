package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TripFeedbackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedback(feedback: TripFeedbackEntity)

    @Query("SELECT * FROM trip_feedbacks ORDER BY createdAt DESC")
    fun getAllFeedbacks(): Flow<List<TripFeedbackEntity>>

    @Query("SELECT * FROM trip_feedbacks WHERE bookingPnr = :pnr LIMIT 1")
    suspend fun getFeedbackByPnr(pnr: String): TripFeedbackEntity?
}
