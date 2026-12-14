package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BookingEntity::class,
        CustomerProfileEntity::class,
        FleetCarEntity::class,
        DriverEntity::class,
        DiscountCouponEntity::class,
        PricingTariffEntity::class,
        TripFeedbackEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class LunoraAppDatabase : RoomDatabase() {
    abstract fun bookingDao(): BookingDao
    abstract fun customerProfileDao(): CustomerProfileDao
    abstract fun fleetManagementDao(): FleetManagementDao
    abstract fun discountCouponDao(): DiscountCouponDao
    abstract fun pricingTariffDao(): PricingTariffDao
    abstract fun tripFeedbackDao(): TripFeedbackDao

    companion object {
        @Volatile
        private var INSTANCE: LunoraAppDatabase? = null

        fun getDatabase(context: Context): LunoraAppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LunoraAppDatabase::class.java,
                    "lunora_cab_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
