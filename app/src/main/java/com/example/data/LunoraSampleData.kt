package com.example.data

import com.example.data.local.DriverEntity
import com.example.data.local.FleetCarEntity
import com.example.model.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object LunoraSampleData {

    const val OFFICIAL_PHONE_NUMBER = "9926666309"
    const val OFFICIAL_UPI_ID = "9926253131@ptaxis"

    val mpCities = listOf(
        "Indore",
        "Bhopal",
        "Harda",
        "Ujjain",
        "Gwalior",
        "Jabalpur",
        "Sagar",
        "Rewa",
        "Ratlam",
        "Dewas",
        "Hoshangabad",
        "Shivpuri",
        "Satna"
    )

    val defaultDepartureTimeSlots = listOf(
        "06:30 AM",
        "07:30 AM",
        "08:45 AM",
        "10:00 AM",
        "01:30 PM",
        "05:30 PM",
        "09:00 PM"
    )

    val highwayLiveLocations = listOf(
        "Indore Vijay Nagar Hub",
        "Dewas Bypass Toll Plaza (NH-47)",
        "Sonkatch Highway Express Junction",
        "Ashta Food Hub & EV Charging",
        "Harda Main Bus Stand Hub",
        "Handia Narmada Bridge Corridor",
        "Sehore Crescent Bypass Toll",
        "Bhopal ISBT Habibganj Terminal",
        "Ujjain Mahakal Corridor Gate 1"
    )

    val cityPickupPoints = mapOf(
        "Indore" to listOf(
            "Vijay Nagar Square (Near C21 Mall)",
            "Geeta Bhawan Square (AB Road)",
            "Bhawarkua Square (BRTS)",
            "Radisson Blu Square (Ring Road)",
            "Super Corridor (TCS/Infosys Gate)"
        ),
        "Bhopal" to listOf(
            "ISBT Habibganj (Main Departure Bay)",
            "MP Nagar Zone 1 (Chetak Bridge)",
            "Lalghati Square (VIP Road)",
            "Bhopal Junction (Platform 1 Exit)",
            "Ayodhya Bypass (Near People's Campus)"
        ),
        "Harda" to listOf(
            "Harda Main Bus Stand",
            "Harda Railway Station (Platform 1)",
            "Indore Road Square Harda",
            "Handia Narmada Bypass Harda",
            "Collectorate Main Gate Harda"
        ),
        "Ujjain" to listOf(
            "Nanakheda Bus Stand",
            "Mahakal Lok Corridor Gate 1",
            "Dewas Road Toll Gate",
            "Ujjain Junction Railway Station"
        ),
        "Gwalior" to listOf(
            "Phool Bagh Square",
            "Morar Bus Terminus",
            "Gwalior Fort Road (Padav)",
            "City Centre High Street"
        ),
        "Jabalpur" to listOf(
            "Madan Mahal Station Road",
            "Civil Lines (Russel Chowk)",
            "ISBT Deendayal Chowk",
            "Bhedaghat Bypass Road"
        )
    )

    fun generateRolling7DayCalendar(nowMillis: Long = System.currentTimeMillis()): List<CalendarDaySlot> {
        val dayMonthFormat = SimpleDateFormat("dd MMM", Locale.US)
        val weekdayFormat = SimpleDateFormat("EEE", Locale.US)
        val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        return (0..6).map { offset ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val date = cal.time
            val dayMonth = dayMonthFormat.format(date)
            val shortDay = when (offset) {
                0 -> "Today"
                1 -> "Tomorrow"
                else -> weekdayFormat.format(date)
            }
            CalendarDaySlot(
                dayIndex = offset,
                dateLabel = "$shortDay, $dayMonth",
                shortDayName = shortDay,
                dayNumberAndMonth = dayMonth,
                isoDate = isoFormat.format(date),
                availableTimeSlots = defaultDepartureTimeSlots
            )
        }
    }

    fun computeNextUpcomingSlot(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val currentMinutes = hour24 * 60 + minute
        return when {
            currentMinutes < (6 * 60 + 30) -> "06:30 AM"
            currentMinutes < (7 * 60 + 30) -> "07:30 AM"
            currentMinutes < (8 * 60 + 45) -> "08:45 AM"
            currentMinutes < (10 * 60) -> "10:00 AM"
            currentMinutes < (13 * 60 + 30) -> "01:30 PM"
            currentMinutes < (17 * 60 + 30) -> "05:30 PM"
            currentMinutes < (21 * 60) -> "09:00 PM"
            else -> "06:30 AM"
        }
    }

    fun generateSeatsForFleet(
        fleetType: CarFleetType,
        bookedSeatIds: Set<Int> = emptySet(),
        seat1PriceOverride: Int? = null,
        otherSeatsPriceOverride: Int? = null
    ): List<Seat> {
        val s1Price = seat1PriceOverride ?: fleetType.seat1Price
        val otherPrice = otherSeatsPriceOverride ?: fleetType.otherSeatsPrice
        return when (fleetType) {
            CarFleetType.MG_WINDSOR -> {
                listOf(
                    Seat(
                        id = 1,
                        label = "Seat 1 (Front)",
                        row = 1,
                        position = SeatPosition.FRONT_LEFT,
                        type = SeatType.FRONT_PASSENGER,
                        status = if (bookedSeatIds.contains(1)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = s1Price,
                        features = listOf("Front Window", "Panoramic Glass Roof View", "Wireless Charger")
                    ),
                    Seat(
                        id = 2,
                        label = "Seat 2 (Rear L)",
                        row = 2,
                        position = SeatPosition.REAR_LEFT,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(2)) SeatStatus.BOOKED_FEMALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Left Window", "Sofa-style Recline", "Type-C Port")
                    ),
                    Seat(
                        id = 3,
                        label = "Seat 3 (Rear C)",
                        row = 2,
                        position = SeatPosition.REAR_MIDDLE,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(3)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Center Armrest", "Rear AC Vent")
                    ),
                    Seat(
                        id = 4,
                        label = "Seat 4 (Rear R)",
                        row = 2,
                        position = SeatPosition.REAR_RIGHT,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(4)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Right Window", "Sofa-style Recline")
                    )
                )
            }
            CarFleetType.ERTIGA_6SEATER -> {
                listOf(
                    Seat(
                        id = 1,
                        label = "Seat 1 (Front)",
                        row = 1,
                        position = SeatPosition.FRONT_LEFT,
                        type = SeatType.FRONT_PASSENGER,
                        status = if (bookedSeatIds.contains(1)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = s1Price,
                        features = listOf("Front Window", "Extra Legroom")
                    ),
                    Seat(
                        id = 2,
                        label = "Seat 2 (Captain L)",
                        row = 2,
                        position = SeatPosition.MIDDLE_LEFT,
                        type = SeatType.MIDDLE_CAPTAIN,
                        status = if (bookedSeatIds.contains(2)) SeatStatus.BOOKED_FEMALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Middle Captain Chair", "Recline 135°")
                    ),
                    Seat(
                        id = 3,
                        label = "Seat 3 (Captain R)",
                        row = 2,
                        position = SeatPosition.MIDDLE_RIGHT,
                        type = SeatType.MIDDLE_CAPTAIN,
                        status = if (bookedSeatIds.contains(3)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Middle Captain Chair", "Window Shade")
                    ),
                    Seat(
                        id = 4,
                        label = "Seat 4 (Rear L)",
                        row = 3,
                        position = SeatPosition.REAR_LEFT,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(4)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Rear Window", "Roof AC Vent")
                    ),
                    Seat(
                        id = 5,
                        label = "Seat 5 (Rear C)",
                        row = 3,
                        position = SeatPosition.REAR_MIDDLE,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(5)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Rear Center", "Budget Friendly")
                    ),
                    Seat(
                        id = 6,
                        label = "Seat 6 (Rear R)",
                        row = 3,
                        position = SeatPosition.REAR_RIGHT,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(6)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Rear Window", "Spacious Headroom")
                    )
                )
            }
            CarFleetType.SWIFT_DZIRE -> {
                listOf(
                    Seat(
                        id = 1,
                        label = "Seat 1 (Front)",
                        row = 1,
                        position = SeatPosition.FRONT_LEFT,
                        type = SeatType.FRONT_PASSENGER,
                        status = if (bookedSeatIds.contains(1)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = s1Price,
                        features = listOf("Front Window", "Fastag Express")
                    ),
                    Seat(
                        id = 2,
                        label = "Seat 2 (Rear L)",
                        row = 2,
                        position = SeatPosition.REAR_LEFT,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(2)) SeatStatus.BOOKED_FEMALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Left Window", "Smooth Ride")
                    ),
                    Seat(
                        id = 3,
                        label = "Seat 3 (Rear C)",
                        row = 2,
                        position = SeatPosition.REAR_MIDDLE,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(3)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Center Seat", "Economy")
                    ),
                    Seat(
                        id = 4,
                        label = "Seat 4 (Rear R)",
                        row = 2,
                        position = SeatPosition.REAR_RIGHT,
                        type = SeatType.REAR_SEAT,
                        status = if (bookedSeatIds.contains(4)) SeatStatus.BOOKED_MALE else SeatStatus.AVAILABLE,
                        basePrice = otherPrice,
                        features = listOf("Right Window", "Rear Armrest")
                    )
                )
            }
        }
    }

    const val CAR_ID_WINDSOR = "CAR-WINDSOR-01"
    const val CAR_ID_ERTIGA = "CAR-ERTIGA-02"
    const val CAR_ID_DZIRE = "CAR-DZIRE-03"

    val ALLOWED_CAR_IDS = setOf(CAR_ID_WINDSOR, CAR_ID_ERTIGA, CAR_ID_DZIRE)

    const val DRIVER_ID_WINDSOR = "DRV-101"
    const val DRIVER_ID_ERTIGA = "DRV-102"
    const val DRIVER_ID_DZIRE = "DRV-103"

    val ALLOWED_DRIVER_IDS = setOf(DRIVER_ID_WINDSOR, DRIVER_ID_ERTIGA, DRIVER_ID_DZIRE)

    /**
     * Strictly maps any vehicle ID, fleetType, or modelName to one of the exact 3 authorized fleet vehicles.
     * Prevents duplicate or 4th+ dummy vehicles from ever being created.
     */
    fun resolveCanonicalCarId(
        rawId: String? = null,
        fleetType: String? = null,
        modelName: String? = null
    ): String {
        val idUpper = rawId?.trim()?.uppercase().orEmpty()
        val typeUpper = fleetType?.trim()?.uppercase().orEmpty()
        val modelLower = modelName?.trim()?.lowercase().orEmpty()

        return when {
            idUpper == CAR_ID_WINDSOR || idUpper.contains("WINDSOR") ||
                typeUpper == CarFleetType.MG_WINDSOR.name || modelLower.contains("windsor") -> CAR_ID_WINDSOR
            idUpper == CAR_ID_ERTIGA || idUpper.contains("ERTIGA") || idUpper.contains("ALTICA") ||
                typeUpper == CarFleetType.ERTIGA_6SEATER.name ||
                modelLower.contains("ertiga") || modelLower.contains("altica") || modelLower.contains("alturas") -> CAR_ID_ERTIGA
            else -> CAR_ID_DZIRE
        }
    }

    /**
     * Strictly maps any driver ID, assignedCarId, or driverName to one of the exact 3 authorized driver slots.
     * Prevents duplicate driver entries from ever being created.
     */
    fun resolveCanonicalDriverId(
        rawDriverId: String? = null,
        assignedCarId: String? = null,
        driverName: String? = null
    ): String {
        val idUpper = rawDriverId?.trim()?.uppercase().orEmpty()
        val carUpper = assignedCarId?.trim()?.uppercase().orEmpty()
        val nameLower = driverName?.trim()?.lowercase().orEmpty()

        return when {
            idUpper == DRIVER_ID_WINDSOR || idUpper == "DRV-01" ||
                carUpper == CAR_ID_WINDSOR || carUpper.contains("WINDSOR") ||
                nameLower.contains("rajesh") -> DRIVER_ID_WINDSOR
            idUpper == DRIVER_ID_ERTIGA || idUpper == "DRV-02" ||
                carUpper == CAR_ID_ERTIGA || carUpper.contains("ERTIGA") ||
                nameLower.contains("vikram") -> DRIVER_ID_ERTIGA
            else -> DRIVER_ID_DZIRE
        }
    }

    val defaultFleetCars = listOf(
        FleetCarEntity(
            carId = CAR_ID_WINDSOR,
            modelName = "MG Windsor EV (4-Seater Luxury)",
            plateNumber = "MP 09 ZC 4920",
            fleetTypeName = CarFleetType.MG_WINDSOR.name,
            totalSeats = 4,
            seat1Price = 1200,
            otherSeatsPrice = 1000,
            charterPrice = 4200,
            driverId = DRIVER_ID_WINDSOR,
            driverName = "Rajesh Sharma",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            currentLocation = "Indore Vijay Nagar Hub",
            departureTime = "07:30 AM",
            arrivalTime = "10:30 AM",
            isAvailable = true
        ),
        FleetCarEntity(
            carId = CAR_ID_ERTIGA,
            modelName = "Maruti Ertiga / Alturas (Altica 6-Seater)",
            plateNumber = "MP 09 WX 8421",
            fleetTypeName = CarFleetType.ERTIGA_6SEATER.name,
            totalSeats = 6,
            seat1Price = 800,
            otherSeatsPrice = 700,
            charterPrice = 3800,
            driverId = DRIVER_ID_ERTIGA,
            driverName = "Vikram Patel",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            currentLocation = "Dewas Bypass Toll Plaza (NH-47)",
            departureTime = "08:45 AM",
            arrivalTime = "12:00 PM",
            isAvailable = true
        ),
        FleetCarEntity(
            carId = CAR_ID_DZIRE,
            modelName = "Maruti Suzuki Swift Dzire (4-Seater)",
            plateNumber = "MP 13 CB 5542",
            fleetTypeName = CarFleetType.SWIFT_DZIRE.name,
            totalSeats = 4,
            seat1Price = 800,
            otherSeatsPrice = 700,
            charterPrice = 2800,
            driverId = DRIVER_ID_DZIRE,
            driverName = "Mahendra Verma",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            currentLocation = "Harda Main Bus Stand Hub",
            departureTime = "10:00 AM",
            arrivalTime = "01:15 PM",
            isAvailable = true
        )
    )

    val defaultFleetDrivers = listOf(
        DriverEntity(
            driverId = DRIVER_ID_WINDSOR,
            driverName = "Rajesh Sharma",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            assignedCarId = CAR_ID_WINDSOR,
            assignedCarModel = "MG Windsor EV (4-Seater Luxury)",
            assignedPlateNumber = "MP 09 ZC 4920",
            currentLocation = "Indore Vijay Nagar Hub",
            latitude = 22.7533,
            longitude = 75.8937,
            speedKmH = 68,
            headingDegrees = 52f,
            dutyStatus = "ON_DUTY",
            rating = 4.98f,
            totalTrips = 1420
        ),
        DriverEntity(
            driverId = DRIVER_ID_ERTIGA,
            driverName = "Vikram Patel",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            assignedCarId = CAR_ID_ERTIGA,
            assignedCarModel = "Maruti Ertiga / Alturas (Altica 6-Seater)",
            assignedPlateNumber = "MP 09 WX 8421",
            currentLocation = "Dewas Bypass Toll Plaza (NH-47)",
            latitude = 22.9654,
            longitude = 76.0592,
            speedKmH = 74,
            headingDegrees = 40f,
            dutyStatus = "ON_DUTY",
            rating = 4.92f,
            totalTrips = 2100
        ),
        DriverEntity(
            driverId = DRIVER_ID_DZIRE,
            driverName = "Mahendra Verma",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            assignedCarId = CAR_ID_DZIRE,
            assignedCarModel = "Maruti Suzuki Swift Dzire (4-Seater)",
            assignedPlateNumber = "MP 13 CB 5542",
            currentLocation = "Harda Main Bus Stand Hub",
            latitude = 22.3675,
            longitude = 77.0945,
            speedKmH = 60,
            headingDegrees = 110f,
            dutyStatus = "ON_DUTY",
            rating = 4.88f,
            totalTrips = 980
        )
    )

    val sampleTrips = listOf(
        CabTrip(
            id = "TRIP-IND-BPL-WINDSOR",
            fromCity = "Indore",
            toCity = "Bhopal",
            departureTime = "07:30 AM",
            arrivalTime = "10:30 AM",
            duration = "3h 00m",
            distanceKm = 195,
            routeVia = "Via Dewas Bypass - Sonkatch - Ashta (Expressway NH 47)",
            vehicle = CabVehicle(
                id = CAR_ID_WINDSOR,
                modelName = "MG Windsor EV (4-Seater Luxury)",
                plateNumber = "MP 09 ZC 4920",
                driverName = "Rajesh Sharma",
                driverPhone = OFFICIAL_PHONE_NUMBER,
                driverRating = 4.98f,
                totalTrips = 1420,
                fleetType = CarFleetType.MG_WINDSOR,
                features = listOf("Zero Emission EV", "Glass Roof", "Mobile Charging", "Driver Verified"),
                currentLocation = "Indore Vijay Nagar Hub"
            ),
            seats = generateSeatsForFleet(CarFleetType.MG_WINDSOR, bookedSeatIds = emptySet()),
            charterPrice = 4200,
            pickupPoints = cityPickupPoints["Indore"] ?: emptyList(),
            dropPoints = cityPickupPoints["Bhopal"] ?: emptyList()
        ),
        CabTrip(
            id = "TRIP-IND-BPL-ERTIGA",
            fromCity = "Indore",
            toCity = "Bhopal",
            departureTime = "08:45 AM",
            arrivalTime = "12:00 PM",
            duration = "3h 15m",
            distanceKm = 195,
            routeVia = "Via Dewas Bypass - Ashta Food Hub - Sehore Toll",
            vehicle = CabVehicle(
                id = CAR_ID_ERTIGA,
                modelName = "Maruti Ertiga / Alturas (Altica 6-Seater)",
                plateNumber = "MP 09 WX 8421",
                driverName = "Vikram Patel",
                driverPhone = OFFICIAL_PHONE_NUMBER,
                driverRating = 4.92f,
                totalTrips = 2100,
                fleetType = CarFleetType.ERTIGA_6SEATER,
                features = listOf("Dual AC", "6 Passenger Seats", "Large Boot", "Fastag Auto"),
                currentLocation = "Dewas Bypass Toll Plaza (NH-47)"
            ),
            seats = generateSeatsForFleet(CarFleetType.ERTIGA_6SEATER, bookedSeatIds = emptySet()),
            charterPrice = 3800,
            pickupPoints = cityPickupPoints["Indore"] ?: emptyList(),
            dropPoints = cityPickupPoints["Bhopal"] ?: emptyList()
        ),
        CabTrip(
            id = "TRIP-IND-BPL-SWIFT",
            fromCity = "Indore",
            toCity = "Bhopal",
            departureTime = "10:00 AM",
            arrivalTime = "01:15 PM",
            duration = "3h 15m",
            distanceKm = 195,
            routeVia = "Via Dewas Bypass - Sonkatch - Sehore 4-Lane Highway",
            vehicle = CabVehicle(
                id = CAR_ID_DZIRE,
                modelName = "Maruti Suzuki Swift Dzire (4-Seater)",
                plateNumber = "MP 13 CB 5542",
                driverName = "Mahendra Verma",
                driverPhone = OFFICIAL_PHONE_NUMBER,
                driverRating = 4.88f,
                totalTrips = 980,
                fleetType = CarFleetType.SWIFT_DZIRE,
                features = listOf("Express AC Sedan", "Dual Airbags", "Direct Drop"),
                currentLocation = "Harda Main Bus Stand Hub"
            ),
            seats = generateSeatsForFleet(CarFleetType.SWIFT_DZIRE, bookedSeatIds = emptySet()),
            charterPrice = 2800,
            pickupPoints = cityPickupPoints["Indore"] ?: emptyList(),
            dropPoints = cityPickupPoints["Bhopal"] ?: emptyList()
        )
    )

    val sampleActiveTicket = MTicket(
        pnr = "LNR-MP-84219",
        tripId = "TRIP-IND-BPL-ERTIGA",
        bookingType = BookingType.SEAT_SHARE,
        fromCity = "Indore",
        toCity = "Bhopal",
        pickupPoint = "Vijay Nagar Square (Near C21 Mall)",
        dropPoint = "ISBT Habibganj (Main Departure Bay)",
        departureDate = "Today, 06 Nov",
        departureTime = "08:45 AM",
        arrivalTime = "12:00 PM",
        vehicle = CabVehicle(
            id = "CAR-ERTIGA-02",
            modelName = "Maruti Suzuki Ertiga (Altica 6-Seater)",
            plateNumber = "MP 09 WX 8421",
            driverName = "Vikram Patel",
            driverPhone = OFFICIAL_PHONE_NUMBER,
            driverRating = 4.92f,
            totalTrips = 2100,
            fleetType = CarFleetType.ERTIGA_6SEATER,
            features = listOf("Dual AC", "6 Passenger Seats", "Large Boot"),
            currentLocation = "Dewas Bypass Toll Plaza (NH-47)"
        ),
        seatsBooked = listOf(1, 2),
        passengers = listOf(
            Passenger(name = "Traveler", phone = OFFICIAL_PHONE_NUMBER, gender = "Male", seatId = 1),
            Passenger(name = "Passenger 2", phone = OFFICIAL_PHONE_NUMBER, gender = "Female", seatId = 2)
        ),
        fareBreakdown = FareBreakdown(
            baseFare = 1500,
            membershipDiscount = 150,
            tollAndCess = 50,
            gst = 70,
            promoDiscount = 0,
            totalPayable = 1470
        ),
        paymentMethod = "PhonePe (UPI: $OFFICIAL_UPI_ID)",
        phonePeUtr = "992666630988",
        bookingStatus = TicketStatus.CONFIRMED
    )

    val sampleTrackingState = LiveTrackingState(
        pnr = "LNR-MP-84219",
        origin = "Indore",
        destination = "Bhopal",
        driverName = "Vikram Patel",
        driverPhone = OFFICIAL_PHONE_NUMBER,
        vehiclePlate = "MP 09 WX 8421",
        vehicleModel = "Maruti Suzuki Ertiga (Altica 6-Seater)",
        currentSpeedKmH = 78,
        distanceRemainingKm = 48,
        etaMinutes = 38,
        highway = "Cruising on Bhopal-Indore Expressway (NH 47)",
        progressFraction = 0.65f,
        milestones = listOf(
            TrackingMilestone("Vijay Nagar Indore", "Departed at 08:47 AM", true, "08:47 AM"),
            TrackingMilestone("Dewas Bypass Toll", "Cleared via FASTag", true, "09:20 AM"),
            TrackingMilestone("Sonkatch Junction", "Passed on schedule", true, "09:55 AM"),
            TrackingMilestone("Ashta Highway Food Hub", "Brief 5-min refreshment stop", true, "10:30 AM"),
            TrackingMilestone("Sehore Crescent Toll", "Approaching in 12 km", false, "11:10 AM"),
            TrackingMilestone("ISBT Habibganj Bhopal", "Expected arrival destination", false, "11:55 AM")
        )
    )
}
