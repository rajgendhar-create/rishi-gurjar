package com.example.data

import android.content.Context
import com.example.data.local.*
import com.example.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class LunoraRepository(
    private val bookingDao: BookingDao,
    val customerProfileDao: CustomerProfileDao,
    private val fleetManagementDao: FleetManagementDao,
    private val discountCouponDao: DiscountCouponDao,
    private val pricingTariffDao: PricingTariffDao,
    private val tripFeedbackDao: TripFeedbackDao
) {
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _trips = MutableStateFlow<List<CabTrip>>(emptyList())
    val trips: StateFlow<List<CabTrip>> = _trips.asStateFlow()

    private val _activeCustomerMobile = MutableStateFlow("")
    val activeCustomerMobile: StateFlow<String> = _activeCustomerMobile.asStateFlow()

    val currentCustomerProfile: Flow<CustomerProfileEntity?> = _activeCustomerMobile.flatMapLatest { mobile ->
        if (mobile.isBlank()) {
            flowOf(null)
        } else {
            customerProfileDao.getProfile(mobile)
        }
    }

    val allBookings: Flow<List<BookingEntity>> = bookingDao.getAllBookings()
    val allProfiles: Flow<List<CustomerProfileEntity>> = customerProfileDao.getAllProfiles()
    val fleetCars: Flow<List<FleetCarEntity>> = fleetManagementDao.getAllFleetCars()
    val fleetDrivers: Flow<List<DriverEntity>> = fleetManagementDao.getAllDrivers()
    val allDiscountCoupons: Flow<List<DiscountCouponEntity>> = discountCouponDao.getAllCouponsFlow()
    val pricingTariff: Flow<PricingTariffEntity?> = pricingTariffDao.getTariffFlow()
    val allTripFeedbacks: Flow<List<TripFeedbackEntity>> = tripFeedbackDao.getAllFeedbacks()

    private val _trackingState = MutableStateFlow(LunoraSampleData.sampleTrackingState)
    val trackingState: StateFlow<LiveTrackingState> = _trackingState.asStateFlow()

    // In-memory cache of fleet cars for synchronous trip building (populated strictly from Room/Cloud)
    private val _cachedFleetCars = MutableStateFlow<List<FleetCarEntity>>(emptyList())
    val cachedFleetCars: StateFlow<List<FleetCarEntity>> = _cachedFleetCars.asStateFlow()

    // Dynamic pricing tariff cache
    private val _cachedTariff = MutableStateFlow(PricingTariffEntity())
    val cachedTariff: StateFlow<PricingTariffEntity> = _cachedTariff.asStateFlow()

    // Track per-route booked seats: key = "$carId|$from|$to|$date" -> Set<Int>
    private val _routeBookedSeats = MutableStateFlow<Map<String, Map<Int, Pair<String, String>>>>(emptyMap())

    init {
        coroutineScope.launch {
            // Strictly purge any duplicate or non-canonical cars and drivers from SQLite on startup
            // (No automatic seeding of vehicles/drivers — managed via Cloud sync or explicit Owner manual restore)
            fleetManagementDao.purgeUnauthorizedCars()
            fleetManagementDao.purgeUnauthorizedDrivers()

            val existingCars = fleetManagementDao.getAllFleetCarsOnce()
            if (existingCars.isNotEmpty()) {
                _cachedFleetCars.value = existingCars
            }

            val existingTariff = pricingTariffDao.getTariffOnce()
            if (existingTariff != null) {
                _cachedTariff.value = existingTariff
            }

            // Guarantee permanent Lifetime Royal Membership for both authorized owners
            ensureOwnerPermanentLifetimeMembership("9926666309", "Authorized Owner (Primary)")
            ensureOwnerPermanentLifetimeMembership("9926731515", "Fleet Operations (Owner)")
        }
        coroutineScope.launch {
            fleetManagementDao.getAllFleetCars().collect { cars ->
                _cachedFleetCars.value = cars
                rebuildTripsFromFleetCars(cars)
            }
        }
        coroutineScope.launch {
            pricingTariffDao.getTariffFlow().collect { tariff ->
                if (tariff != null) {
                    _cachedTariff.value = tariff
                    rebuildTripsFromFleetCars(_cachedFleetCars.value)
                }
            }
        }
    }

    fun getRouteDistanceKm(fromCity: String, toCity: String): Int {
        val f = fromCity.trim().lowercase()
        val t = toCity.trim().lowercase()
        return when {
            (f.contains("indore") && t.contains("bhopal")) || (f.contains("bhopal") && t.contains("indore")) -> 192
            (f.contains("indore") && t.contains("harda")) || (f.contains("harda") && t.contains("indore")) -> 160
            (f.contains("bhopal") && t.contains("harda")) || (f.contains("harda") && t.contains("bhopal")) -> 165
            (f.contains("indore") && t.contains("ujjain")) || (f.contains("ujjain") && t.contains("indore")) -> 55
            (f.contains("bhopal") && t.contains("ujjain")) || (f.contains("ujjain") && t.contains("bhopal")) -> 188
            (f.contains("indore") && t.contains("dewas")) || (f.contains("dewas") && t.contains("indore")) -> 38
            (f.contains("bhopal") && t.contains("dewas")) || (f.contains("dewas") && t.contains("bhopal")) -> 154
            (f.contains("indore") && t.contains("gwalior")) || (f.contains("gwalior") && t.contains("indore")) -> 505
            (f.contains("bhopal") && t.contains("gwalior")) || (f.contains("gwalior") && t.contains("bhopal")) -> 420
            (f.contains("indore") && t.contains("jabalpur")) || (f.contains("jabalpur") && t.contains("indore")) -> 500
            (f.contains("bhopal") && t.contains("jabalpur")) || (f.contains("jabalpur") && t.contains("bhopal")) -> 310
            (f.contains("harda") && t.contains("dewas")) || (f.contains("dewas") && t.contains("harda")) -> 130
            (f.contains("harda") && t.contains("ujjain")) || (f.contains("ujjain") && t.contains("harda")) -> 185
            else -> 180
        }
    }

    private fun rebuildTripsFromFleetCars(cars: List<FleetCarEntity>) {
        val currentList = _trips.value
        val routes = currentList.map { it.fromCity to it.toCity }.distinct().ifEmpty {
            listOf("Indore" to "Harda", "Harda" to "Indore")
        }
        val rebuilt = routes.flatMap { (from, to) ->
            buildTripsForRoute(from, to, cars)
        }
        _trips.value = rebuilt
    }

    private fun buildTripsForRoute(
        from: String,
        to: String,
        cars: List<FleetCarEntity>,
        travelDate: String = ""
    ): List<CabTrip> {
        val cleanFrom = from.trim().ifBlank { "Indore" }
        val cleanTo = to.trim().ifBlank { "Bhopal" }
        val fromCode = cleanFrom.uppercase().replace(" ", "").take(3).ifBlank { "ORG" }
        val toCode = cleanTo.uppercase().replace(" ", "").take(3).ifBlank { "DST" }
        val routeSeatsMap = _routeBookedSeats.value
        val distanceKm = getRouteDistanceKm(cleanFrom, cleanTo)
        val tariff = _cachedTariff.value

        return cars.map { car ->
            val fleetType = runCatching { CarFleetType.valueOf(car.fleetTypeName) }
                .getOrDefault(CarFleetType.ERTIGA_6SEATER)
            val tripId = "TRIP-${car.carId}-$fromCode-$toCode"
            val blockedByOwner = car.blockedSeatIdsCsv
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toSet()
            val routeKey = "$tripId|$travelDate"
            val fallbackRouteKey = "$tripId|"
            val customerBookedMap = routeSeatsMap[routeKey] ?: routeSeatsMap[fallbackRouteKey] ?: emptyMap()
            val allBookedIds = blockedByOwner + customerBookedMap.keys

            // Per-KM Distance Pricing Engine:
            // MG Windsor EV: ₹20 per kilometer (₹20/km)
            // Swift Dzire: ₹15.0/km
            // Altica / Ertiga: ₹18.0/km
            val perKmRate = when (fleetType) {
                CarFleetType.MG_WINDSOR -> tariff.windsorPerKmRate
                CarFleetType.SWIFT_DZIRE -> tariff.dzirePerKmRate
                CarFleetType.ERTIGA_6SEATER -> tariff.alticaPerKmRate
            }
            val dynamicCharter = (distanceKm * perKmRate * tariff.fullCarMultiplier * tariff.seasonalSurgeMultiplier).toInt().coerceAtLeast(300)
            val dynamicSeat1 = when (fleetType) {
                CarFleetType.ERTIGA_6SEATER -> ((dynamicCharter / 6.0) * 1.08).toInt().coerceAtLeast(150)
                else -> ((dynamicCharter / 4.0) * 1.05).toInt().coerceAtLeast(150)
            }
            val dynamicOtherSeats = when (fleetType) {
                CarFleetType.ERTIGA_6SEATER -> ((dynamicCharter / 6.0) * 0.96).toInt().coerceAtLeast(140)
                else -> ((dynamicCharter / 4.0) * 0.98).toInt().coerceAtLeast(140)
            }

            val generatedSeats = LunoraSampleData.generateSeatsForFleet(
                fleetType = fleetType,
                bookedSeatIds = allBookedIds,
                seat1PriceOverride = dynamicSeat1,
                otherSeatsPriceOverride = dynamicOtherSeats
            ).map { seat ->
                val customerBooking = customerBookedMap[seat.id]
                if (customerBooking != null) {
                    val (mobile, gender) = customerBooking
                    seat.copy(
                        status = if (gender.equals("Female", ignoreCase = true)) SeatStatus.BOOKED_FEMALE else SeatStatus.BOOKED_MALE,
                        bookedByMobile = mobile
                    )
                } else if (blockedByOwner.contains(seat.id)) {
                    seat.copy(
                        status = SeatStatus.BOOKED_MALE,
                        bookedByMobile = "OWNER_BLOCKED"
                    )
                } else {
                    seat
                }
            }

            val unavailableSlots = car.unavailableDateSlotsCsv
                .split(";")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()

            val isSlotBlocked = !car.isAvailable ||
                (travelDate.isNotBlank() && unavailableSlots.any { it.equals(travelDate, ignoreCase = true) || it.startsWith("$travelDate|", ignoreCase = true) })

            val unavailableText = when {
                !car.isAvailable -> "Unavailable for This Slot (Removed/Disabled by Owner)"
                isSlotBlocked -> "Unavailable for $travelDate (${car.departureTime})"
                else -> ""
            }

            val hours = distanceKm / 60
            val mins = ((distanceKm % 60) * 0.75).toInt()
            val durationText = "${hours}h ${mins}m"

            CabTrip(
                id = tripId,
                fromCity = cleanFrom,
                toCity = cleanTo,
                departureTime = car.departureTime,
                arrivalTime = car.arrivalTime,
                duration = durationText,
                distanceKm = distanceKm,
                routeVia = "Live Location: ${car.currentLocation} • Via MP Highway Corridor (${distanceKm} km)",
                vehicle = CabVehicle(
                    id = car.carId,
                    modelName = car.modelName,
                    plateNumber = car.plateNumber,
                    driverName = car.driverName,
                    driverPhone = car.driverPhone.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER },
                    driverRating = 4.95f,
                    totalTrips = 1420,
                    fleetType = fleetType,
                    features = listOf("Live GPS: ${car.currentLocation}", "${car.totalSeats} Seats Total", "Tariff: ₹${perKmRate.toInt()}/km"),
                    currentLocation = car.currentLocation
                ),
                seats = generatedSeats,
                charterPrice = dynamicCharter,
                pickupPoints = LunoraSampleData.cityPickupPoints[cleanFrom]
                    ?: listOf("$cleanFrom Main Bus Stand", "$cleanFrom Railway Station"),
                dropPoints = LunoraSampleData.cityPickupPoints[cleanTo]
                    ?: listOf("$cleanTo Main Bus Stand", "$cleanTo City Center"),
                isAvailableForSlot = !isSlotBlocked,
                unavailableReason = unavailableText
            )
        }
    }

    fun setCustomerMobile(
        mobile: String,
        name: String = "Lunora Traveler",
        authMethod: String = "PHONE",
        email: String = ""
    ) {
        val cleanMobile = mobile.trim()
        if (cleanMobile.isBlank()) return
        _activeCustomerMobile.value = cleanMobile
        coroutineScope.launch {
            val existing = customerProfileDao.getProfile(cleanMobile).firstOrNull()
            if (existing == null) {
                customerProfileDao.insertOrUpdateProfile(
                    CustomerProfileEntity(
                        mobileNumber = cleanMobile,
                        fullName = name.ifBlank { "Traveler ${cleanMobile.takeLast(4)}" },
                        membershipType = "NONE",
                        hasCrown = false,
                        walletBalance = 0.0,
                        authMethod = authMethod,
                        email = email
                    )
                )
            } else {
                val updatedName = if (name.isNotBlank() && name != "Lunora Traveler") name else existing.fullName
                val updatedAuth = if (authMethod == "GOOGLE" || existing.authMethod == "GOOGLE") "GOOGLE" else existing.authMethod
                val updatedEmail = email.ifBlank { existing.email }
                customerProfileDao.insertOrUpdateProfile(
                    existing.copy(
                        fullName = updatedName,
                        authMethod = updatedAuth,
                        email = updatedEmail
                    )
                )
            }
        }
    }

    fun clearActiveCustomerSession() {
        _activeCustomerMobile.value = ""
    }

    /**
     * Immediately marks booked seats on the requested trip as occupied in _trips
     * so no other customer can book the same seat.
     */
    fun markSeatsAsBooked(
        tripId: String,
        seatIds: List<Int>,
        bookedByMobile: String,
        passengers: List<Passenger> = emptyList(),
        travelDate: String = ""
    ) {
        val seatGenderMap = passengers.associate { it.seatId to it.gender }
        val routeKey = "$tripId|$travelDate"
        val fallbackKey = "$tripId|"
        _routeBookedSeats.update { current ->
            val mutable = current.toMutableMap()
            val existingForRoute = (mutable[routeKey] ?: emptyMap()).toMutableMap()
            val existingFallback = (mutable[fallbackKey] ?: emptyMap()).toMutableMap()
            seatIds.forEach { seatId ->
                val gender = seatGenderMap[seatId] ?: "Male"
                existingForRoute[seatId] = bookedByMobile to gender
                existingFallback[seatId] = bookedByMobile to gender
            }
            mutable[routeKey] = existingForRoute
            mutable[fallbackKey] = existingFallback
            mutable
        }

        _trips.update { currentTrips ->
            currentTrips.map { trip ->
                if (trip.id == tripId) {
                    val updatedSeats = trip.seats.map { seat ->
                        if (seatIds.contains(seat.id)) {
                            val gender = seatGenderMap[seat.id] ?: "Male"
                            seat.copy(
                                status = if (gender.equals("Female", ignoreCase = true)) {
                                    SeatStatus.BOOKED_FEMALE
                                } else {
                                    SeatStatus.BOOKED_MALE
                                },
                                bookedByMobile = bookedByMobile
                            )
                        } else {
                            seat
                        }
                    }
                    trip.copy(seats = updatedSeats)
                } else {
                    trip
                }
            }
        }
    }

    suspend fun purgeUnauthorizedFleetEntries() {
        fleetManagementDao.purgeUnauthorizedCars()
        fleetManagementDao.purgeUnauthorizedDrivers()
    }

    // Owner Fleet, Seat, Driver & Schedule CRUD Operations (Strictly restricted to the 3 official vehicles & 3 drivers)
    suspend fun ownerAddFleetCar(
        carId: String = LunoraSampleData.CAR_ID_WINDSOR,
        modelName: String,
        plateNumber: String,
        fleetType: CarFleetType,
        seat1Price: Int,
        otherSeatsPrice: Int,
        charterPrice: Int,
        driverName: String,
        driverPhone: String,
        currentLocation: String,
        departureTime: String,
        arrivalTime: String,
        autoCreateDriver: Boolean = false
    ) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId, fleetType.name, modelName)
        val assignedDriverId = LunoraSampleData.resolveCanonicalDriverId(null, canonicalCarId, driverName)
        val newCar = FleetCarEntity(
            carId = canonicalCarId,
            modelName = modelName.trim(),
            plateNumber = plateNumber.trim().uppercase(),
            fleetTypeName = fleetType.name,
            totalSeats = fleetType.totalSeats,
            seat1Price = seat1Price,
            otherSeatsPrice = otherSeatsPrice,
            charterPrice = charterPrice,
            driverId = assignedDriverId,
            driverName = driverName.trim(),
            driverPhone = driverPhone.trim().ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER },
            currentLocation = currentLocation.trim().ifBlank { "Indore Vijay Nagar Hub" },
            departureTime = departureTime.trim().ifBlank { "08:00 AM" },
            arrivalTime = arrivalTime.trim().ifBlank { "11:00 AM" },
            isAvailable = true
        )
        fleetManagementDao.upsertFleetCar(newCar)
        fleetManagementDao.purgeUnauthorizedCars()
        if (autoCreateDriver && driverName.isNotBlank() && driverName != "Assigned Driver") {
            val newDriver = DriverEntity(
                driverId = assignedDriverId,
                driverName = newCar.driverName,
                driverPhone = newCar.driverPhone,
                assignedCarId = canonicalCarId,
                assignedCarModel = newCar.modelName,
                assignedPlateNumber = newCar.plateNumber,
                currentLocation = newCar.currentLocation,
                dutyStatus = "ON_DUTY"
            )
            fleetManagementDao.upsertDriver(newDriver)
            fleetManagementDao.purgeUnauthorizedDrivers()
        }
    }

    suspend fun ownerUpdateFleetCar(car: FleetCarEntity) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(car.carId, car.fleetTypeName, car.modelName)
        fleetManagementDao.upsertFleetCar(car.copy(carId = canonicalCarId))
        fleetManagementDao.purgeUnauthorizedCars()
    }

    suspend fun ownerToggleCarSlotAvailability(carId: String, travelDate: String, makeAvailable: Boolean) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId)
        val cars = fleetManagementDao.getAllFleetCarsOnce()
        val target = cars.find { it.carId == canonicalCarId } ?: return
        val existingDates = target.unavailableDateSlotsCsv
            .split(";")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableSet()
        if (makeAvailable) {
            existingDates.removeAll { it.equals(travelDate, ignoreCase = true) }
        } else if (travelDate.isNotBlank()) {
            existingDates.add(travelDate)
        }
        val updated = target.copy(
            isAvailable = makeAvailable,
            unavailableDateSlotsCsv = existingDates.joinToString(";"),
            updatedAt = System.currentTimeMillis()
        )
        fleetManagementDao.upsertFleetCar(updated)
    }

    suspend fun upsertFleetCarRaw(car: FleetCarEntity) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(car.carId, car.fleetTypeName, car.modelName)
        fleetManagementDao.upsertFleetCar(car.copy(carId = canonicalCarId))
        fleetManagementDao.purgeUnauthorizedCars()
    }

    suspend fun ownerDeleteCarPermanently(carId: String) {
        fleetManagementDao.deleteFleetCar(carId)
        fleetManagementDao.purgeUnauthorizedCars()
    }

    suspend fun ownerToggleSeatBlock(carId: String, seatId: Int) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId)
        val cars = fleetManagementDao.getAllFleetCarsOnce()
        val target = cars.find { it.carId == canonicalCarId } ?: return
        val blockedSet = target.blockedSeatIdsCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toMutableSet()
        if (blockedSet.contains(seatId)) {
            blockedSet.remove(seatId)
        } else {
            blockedSet.add(seatId)
        }
        val updated = target.copy(
            blockedSeatIdsCsv = blockedSet.sorted().joinToString(","),
            updatedAt = System.currentTimeMillis()
        )
        fleetManagementDao.upsertFleetCar(updated)
    }

    suspend fun ownerUpdateCarScheduleAndLocation(
        carId: String,
        newDepartureTime: String,
        newArrivalTime: String,
        newLocation: String
    ) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId)
        val cars = fleetManagementDao.getAllFleetCarsOnce()
        val target = cars.find { it.carId == canonicalCarId } ?: return
        val updated = target.copy(
            departureTime = newDepartureTime.trim().ifBlank { target.departureTime },
            arrivalTime = newArrivalTime.trim().ifBlank { target.arrivalTime },
            currentLocation = newLocation.trim().ifBlank { target.currentLocation },
            updatedAt = System.currentTimeMillis()
        )
        fleetManagementDao.upsertFleetCar(updated)
        // Also update driver location
        val drivers = fleetManagementDao.getAllDriversOnce()
        val matchedDriver = drivers.find { it.assignedCarId == canonicalCarId || it.driverId == target.driverId }
        if (matchedDriver != null) {
            fleetManagementDao.upsertDriver(
                matchedDriver.copy(
                    currentLocation = updated.currentLocation,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        _trackingState.update { state ->
            state.copy(
                highway = "Live Location: ${updated.currentLocation}",
                vehiclePlate = updated.plateNumber,
                vehicleModel = updated.modelName,
                driverName = updated.driverName,
                driverPhone = updated.driverPhone
            )
        }
    }

    suspend fun ownerAddOrUpdateDriver(
        driverId: String?,
        driverName: String,
        driverPhone: String,
        assignedCarId: String,
        currentLocation: String,
        dutyStatus: String = "ON_DUTY"
    ) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(assignedCarId)
        val cars = fleetManagementDao.getAllFleetCarsOnce()
        val matchedCar = cars.find { it.carId == canonicalCarId } ?: cars.firstOrNull()
        val resolvedDriverId = LunoraSampleData.resolveCanonicalDriverId(driverId, canonicalCarId, driverName)
        val cleanLoc = currentLocation.trim().ifBlank { "Indore Vijay Nagar Hub" }
        val (lat, lng) = getCoordinatesForLandmark(cleanLoc)
        val speed = if (dutyStatus.equals("ON_DUTY", ignoreCase = true)) 65 else 0
        val newDriver = DriverEntity(
            driverId = resolvedDriverId,
            driverName = driverName.trim(),
            driverPhone = driverPhone.trim(),
            assignedCarId = matchedCar?.carId ?: canonicalCarId,
            assignedCarModel = matchedCar?.modelName ?: "Lunora Cab Fleet",
            assignedPlateNumber = matchedCar?.plateNumber ?: "MP 09 ZC 4920",
            currentLocation = cleanLoc,
            dutyStatus = dutyStatus,
            latitude = lat,
            longitude = lng,
            speedKmH = speed,
            updatedAt = System.currentTimeMillis()
        )
        fleetManagementDao.upsertDriver(newDriver)
        fleetManagementDao.purgeUnauthorizedDrivers()
        if (matchedCar != null) {
            fleetManagementDao.upsertFleetCar(
                matchedCar.copy(
                    driverId = resolvedDriverId,
                    driverName = newDriver.driverName,
                    driverPhone = newDriver.driverPhone,
                    currentLocation = newDriver.currentLocation,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        _trackingState.update { state ->
            state.copy(
                driverName = newDriver.driverName,
                driverPhone = newDriver.driverPhone,
                highway = "Live Location: ${newDriver.currentLocation} (${lat}, ${lng})"
            )
        }
    }

    /**
     * Updates or inserts a canonical driver in SQLite without writing back to fleet_cars,
     * preventing cascading reactive write loops during Firestore driver telemetry updates.
     */
    suspend fun upsertDriverOnly(driver: DriverEntity) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(driver.assignedCarId, null, driver.assignedCarModel)
        val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(driver.driverId, canonicalCarId, driver.driverName)
        val canonicalDriver = driver.copy(
            driverId = canonicalDriverId,
            assignedCarId = canonicalCarId
        )
        fleetManagementDao.upsertDriver(canonicalDriver)
        fleetManagementDao.purgeUnauthorizedDrivers()
        _trackingState.update { state ->
            state.copy(
                driverName = canonicalDriver.driverName,
                driverPhone = canonicalDriver.driverPhone,
                highway = "Live Location: ${canonicalDriver.currentLocation} (${canonicalDriver.latitude}, ${canonicalDriver.longitude})"
            )
        }
    }

    /**
     * Explicit Owner-triggered restore of the exact 3 official vehicles (MG Windsor EV,
     * Maruti Suzuki Ertiga, Maruti Suzuki Swift Dzire), 3 authorized drivers, default tariff,
     * and starter coupons. Purges any non-canonical entries.
     */
    suspend fun restoreCanonicalThreeVehicleRoster() {
        fleetManagementDao.purgeUnauthorizedCars()
        fleetManagementDao.purgeUnauthorizedDrivers()
        LunoraSampleData.defaultFleetCars.forEach { defaultCar ->
            fleetManagementDao.upsertFleetCar(defaultCar.copy(updatedAt = System.currentTimeMillis()))
        }
        LunoraSampleData.defaultFleetDrivers.forEach { defaultDriver ->
            fleetManagementDao.upsertDriver(defaultDriver.copy(updatedAt = System.currentTimeMillis()))
        }
        if (pricingTariffDao.getTariffOnce() == null) {
            pricingTariffDao.upsertTariff(PricingTariffEntity())
        }
        if (discountCouponDao.getCount() == 0) {
            discountCouponDao.insertAllCoupons(
                listOf(
                    DiscountCouponEntity(
                        code = "LUNORA100",
                        discountAmount = 100.0,
                        discountType = "FLAT_INR",
                        description = "Flat ₹100 Off on Intercity Cab Booking",
                        createdByOwner = "9926666309"
                    ),
                    DiscountCouponEntity(
                        code = "ROYAL50",
                        discountAmount = 50.0,
                        discountType = "FLAT_INR",
                        description = "₹50 Off for Royal Travelers",
                        createdByOwner = "9926666309"
                    )
                )
            )
        }
        val refreshedCars = fleetManagementDao.getAllFleetCarsOnce()
        _cachedFleetCars.value = refreshedCars
        rebuildTripsFromFleetCars(refreshedCars)
    }

    suspend fun saveTripFeedback(feedback: TripFeedbackEntity) {
        tripFeedbackDao.insertFeedback(feedback)
    }

    suspend fun getFeedbackByPnr(pnr: String): TripFeedbackEntity? {
        return tripFeedbackDao.getFeedbackByPnr(pnr)
    }

    suspend fun ownerRemoveDriver(driverId: String) {
        fleetManagementDao.deleteDriver(driverId)
    }

    suspend fun saveBooking(booking: BookingEntity) {
        bookingDao.insertBooking(booking)
        _trackingState.update { current ->
            current.copy(
                pnr = booking.pnr,
                origin = booking.routeFrom,
                destination = booking.routeTo,
                vehicleModel = booking.carModel
            )
        }
    }

    suspend fun cancelBooking(pnr: String) {
        bookingDao.updateBookingStatus(pnr, "CANCELLED")
    }

    suspend fun updateBookingStatus(pnr: String, status: String) {
        bookingDao.updateBookingStatus(pnr, status)
    }

    suspend fun updateMembership(mobile: String, tier: MembershipTier, utr: String) {
        customerProfileDao.updateMembership(
            mobile = mobile,
            membership = tier.id,
            hasCrown = tier.hasCrown,
            utr = utr
        )
    }

    suspend fun addWalletBalanceViaPhonePe(mobile: String, amount: Double, utr: String) {
        val currentProfile = customerProfileDao.getProfile(mobile).firstOrNull()
        val currentBal = currentProfile?.walletBalance ?: 0.0
        customerProfileDao.updateWalletBalance(mobile, currentBal + amount)
    }

    suspend fun deductWalletBalance(mobile: String, amount: Double): Boolean {
        val currentProfile = customerProfileDao.getProfile(mobile).firstOrNull()
        val currentBal = currentProfile?.walletBalance ?: 0.0
        if (currentBal >= amount) {
            customerProfileDao.updateWalletBalance(mobile, currentBal - amount)
            return true
        }
        return false
    }

    fun searchTrips(from: String, to: String, travelDate: String = ""): List<CabTrip> {
        val cleanFrom = from.trim().ifBlank { "Indore" }
        val cleanTo = to.trim().ifBlank { "Harda" }
        val cars = _cachedFleetCars.value
        val generated = buildTripsForRoute(cleanFrom, cleanTo, cars, travelDate)
        _trips.update { existing ->
            val otherRoutes = existing.filterNot {
                it.fromCity.equals(cleanFrom, ignoreCase = true) && it.toCity.equals(cleanTo, ignoreCase = true)
            }
            otherRoutes + generated
        }
        return generated
    }

    suspend fun ensureOwnerPermanentLifetimeMembership(mobile: String, name: String = "Authorized Owner") {
        val existing = customerProfileDao.getProfile(mobile).firstOrNull()
        if (existing == null) {
            customerProfileDao.insertOrUpdateProfile(
                CustomerProfileEntity(
                    mobileNumber = mobile,
                    fullName = name,
                    membershipType = "LIFETIME",
                    hasCrown = true,
                    walletBalance = 0.0,
                    membershipPaymentUtr = "OWNER-LIFETIME-PERMANENT",
                    authMethod = "PHONE",
                    email = if (mobile == "9926666309") "rajgendhar@gmail.com" else ""
                )
            )
        } else if (existing.membershipType != "LIFETIME" || !existing.hasCrown) {
            customerProfileDao.updateMembership(
                mobile = mobile,
                membership = "LIFETIME",
                hasCrown = true,
                utr = "OWNER-LIFETIME-PERMANENT"
            )
        }
    }

    suspend fun saveCustomerProfile(entity: CustomerProfileEntity) {
        customerProfileDao.insertOrUpdateProfile(entity)
    }

    suspend fun updateCustomerLiveLocation(mobile: String, lat: Double, lng: Double, city: String, address: String) {
        val timestamp = System.currentTimeMillis()
        val existing = customerProfileDao.getProfile(mobile).firstOrNull()
        if (existing != null) {
            customerProfileDao.updateLocation(mobile, lat, lng, city, address, timestamp)
        } else {
            customerProfileDao.insertOrUpdateProfile(
                CustomerProfileEntity(
                    mobileNumber = mobile,
                    fullName = "Lunora Traveler",
                    latitude = lat,
                    longitude = lng,
                    currentCity = city,
                    liveAddress = address,
                    lastLocationUpdate = timestamp
                )
            )
        }
    }

    suspend fun addDiscountCoupon(coupon: DiscountCouponEntity) {
        discountCouponDao.insertCoupon(coupon)
    }

    suspend fun deleteDiscountCoupon(code: String) {
        discountCouponDao.deleteCouponByCode(code.trim().uppercase())
    }

    suspend fun toggleDiscountCoupon(code: String, isActive: Boolean) {
        discountCouponDao.setCouponStatus(code.trim().uppercase(), isActive)
    }

    suspend fun validateCoupon(code: String): DiscountCouponEntity? {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) return null
        return discountCouponDao.getActiveCoupon(clean)
    }

    suspend fun updatePricingTariff(tariff: PricingTariffEntity) {
        pricingTariffDao.upsertTariff(tariff)
        _cachedTariff.value = tariff
        rebuildTripsFromFleetCars(_cachedFleetCars.value)
    }

    suspend fun verifyDriver(phone: String): DriverEntity? {
        val clean = phone.trim().replace("+91", "").replace(" ", "")
        if (clean.isBlank()) return null
        fleetManagementDao.purgeUnauthorizedDrivers()
        return fleetManagementDao.getDriverByPhone(clean)
    }

    fun getCoordinatesForLandmark(landmark: String): Pair<Double, Double> {
        val clean = landmark.trim().lowercase()
        return when {
            clean.contains("dewas") -> Pair(22.9654, 76.0592)
            clean.contains("ashta") -> Pair(22.9582, 76.5645)
            clean.contains("sehore") -> Pair(23.2012, 77.0841)
            clean.contains("bhopal") -> Pair(23.2599, 77.4126)
            clean.contains("harda") -> Pair(22.3675, 77.0945)
            clean.contains("ujjain") -> Pair(23.1686, 75.7899)
            clean.contains("gwalior") -> Pair(26.2183, 78.1828)
            clean.contains("jabalpur") -> Pair(23.1815, 79.9864)
            else -> Pair(22.7533, 75.8937) // Indore Vijay Nagar
        }
    }

    suspend fun updateDriverDutyAndLocation(driverId: String, status: String, location: String) {
        val cleanLocation = location.trim().ifBlank { "Highway Checkpoint" }
        val (lat, lng) = getCoordinatesForLandmark(cleanLocation)
        val speed = if (status.equals("ON_DUTY", ignoreCase = true)) 65 else 0
        fleetManagementDao.updateDriverDutyAndCoordinates(
            driverId = driverId,
            status = status,
            location = cleanLocation,
            lat = lat,
            lng = lng,
            speed = speed
        )
        fleetManagementDao.updateCarLocationByDriverId(driverId, cleanLocation)
        _trackingState.update { current ->
            current.copy(highway = "Live Location: $cleanLocation (${lat}, ${lng})")
        }
    }

    fun getDriverFlow(driverId: String): Flow<DriverEntity?> {
        return fleetManagementDao.getDriverFlow(driverId)
    }

    companion object {
        @Volatile
        private var instance: LunoraRepository? = null

        fun getInstance(context: Context): LunoraRepository {
            return instance ?: synchronized(this) {
                val db = LunoraAppDatabase.getDatabase(context)
                val newRepo = LunoraRepository(
                    bookingDao = db.bookingDao(),
                    customerProfileDao = db.customerProfileDao(),
                    fleetManagementDao = db.fleetManagementDao(),
                    discountCouponDao = db.discountCouponDao(),
                    pricingTariffDao = db.pricingTariffDao(),
                    tripFeedbackDao = db.tripFeedbackDao()
                )
                instance = newRepo
                newRepo
            }
        }
    }
}
