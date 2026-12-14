package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FleetManagementDao {
    @Query("SELECT * FROM fleet_cars WHERE carId IN ('CAR-WINDSOR-01', 'CAR-ERTIGA-02', 'CAR-DZIRE-03') ORDER BY carId ASC")
    fun getAllFleetCars(): Flow<List<FleetCarEntity>>

    @Query("SELECT * FROM fleet_cars")
    suspend fun getAllFleetCarsOnce(): List<FleetCarEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFleetCar(car: FleetCarEntity)

    @Query("DELETE FROM fleet_cars WHERE carId = :carId")
    suspend fun deleteFleetCar(carId: String)

    @Query("DELETE FROM fleet_cars WHERE carId NOT IN ('CAR-WINDSOR-01', 'CAR-ERTIGA-02', 'CAR-DZIRE-03')")
    suspend fun purgeUnauthorizedCars()

    @Query("SELECT * FROM fleet_drivers WHERE driverId IN ('DRV-101', 'DRV-102', 'DRV-103') ORDER BY driverId ASC")
    fun getAllDrivers(): Flow<List<DriverEntity>>

    @Query("SELECT * FROM fleet_drivers")
    suspend fun getAllDriversOnce(): List<DriverEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDriver(driver: DriverEntity)

    @Query("DELETE FROM fleet_drivers WHERE driverId = :driverId")
    suspend fun deleteDriver(driverId: String)

    @Query("DELETE FROM fleet_drivers WHERE driverId NOT IN ('DRV-101', 'DRV-102', 'DRV-103')")
    suspend fun purgeUnauthorizedDrivers()

    @Query("SELECT * FROM fleet_drivers WHERE driverPhone = :phone LIMIT 1")
    suspend fun getDriverByPhone(phone: String): DriverEntity?

    @Query("SELECT * FROM fleet_drivers WHERE driverId = :driverId LIMIT 1")
    fun getDriverFlow(driverId: String): Flow<DriverEntity?>

    @Query("UPDATE fleet_drivers SET dutyStatus = :status, currentLocation = :location, updatedAt = :updatedAt WHERE driverId = :driverId")
    suspend fun updateDriverDutyAndLocation(driverId: String, status: String, location: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE fleet_drivers SET dutyStatus = :status, currentLocation = :location, latitude = :lat, longitude = :lng, speedKmH = :speed, updatedAt = :updatedAt WHERE driverId = :driverId")
    suspend fun updateDriverDutyAndCoordinates(
        driverId: String,
        status: String,
        location: String,
        lat: Double,
        lng: Double,
        speed: Int,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE fleet_cars SET currentLocation = :location, updatedAt = :updatedAt WHERE driverId = :driverId")
    suspend fun updateCarLocationByDriverId(driverId: String, location: String, updatedAt: Long = System.currentTimeMillis())
}
