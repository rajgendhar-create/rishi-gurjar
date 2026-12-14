package com.example.model

import com.example.R

enum class CarFleetType(
    val displayName: String,
    val totalSeats: Int,
    val seat1Price: Int,
    val otherSeatsPrice: Int,
    val imageRes: Int,
    val description: String
) {
    MG_WINDSOR(
        displayName = "MG Windsor EV",
        totalSeats = 4,
        seat1Price = 1200,
        otherSeatsPrice = 1000,
        imageRes = R.drawable.car_mg_windsor,
        description = "4-Seater Luxury Electric • Panoramic Glass Roof • Ultra Silent"
    ),
    ERTIGA_6SEATER(
        displayName = "Maruti Ertiga / Alturas (Altica 6-Seater)",
        totalSeats = 6,
        seat1Price = 800,
        otherSeatsPrice = 700,
        imageRes = R.drawable.car_ertiga,
        description = "6-Seater Spacious MPV • Middle Captain Seats • Highway Expert"
    ),
    SWIFT_DZIRE(
        displayName = "Maruti Suzuki Swift Dzire",
        totalSeats = 4,
        seat1Price = 800,
        otherSeatsPrice = 700,
        imageRes = R.drawable.car_swift_dzire,
        description = "4-Seater Premium Sedan • Dual Airbags • Smooth AC Ride"
    );

    fun getPriceForSeat(seatNumber: Int): Int {
        return if (seatNumber == 1) seat1Price else otherSeatsPrice
    }
}

enum class MembershipTier(
    val id: String,
    val title: String,
    val price: Int,
    val discountPercent: Int,
    val hasCrown: Boolean,
    val badgeLabel: String,
    val description: String
) {
    NONE(
        id = "NONE",
        title = "Standard Rider",
        price = 0,
        discountPercent = 0,
        hasCrown = false,
        badgeLabel = "Regular Guest",
        description = "Standard booking fares with zero membership benefits."
    ),
    YEARLY(
        id = "YEARLY",
        title = "Yearly VIP Membership",
        price = 1000,
        discountPercent = 10,
        hasCrown = true,
        badgeLabel = "VIP Member 👑",
        description = "Pay ₹1,000 yearly & get 10% instant discount on every seat booking + King's Crown ID."
    ),
    LIFETIME(
        id = "LIFETIME",
        title = "Lifetime Royal Membership",
        price = 5000,
        discountPercent = 18,
        hasCrown = true,
        badgeLabel = "Royal Member 👑",
        description = "Pay ₹5,000 one-time & get 15% to 20% discount on every seat booking + Royal King's Crown ID."
    )
}

enum class SeatPosition {
    FRONT_LEFT,
    FRONT_RIGHT,
    MIDDLE_LEFT,
    MIDDLE_RIGHT,
    REAR_LEFT,
    REAR_MIDDLE,
    REAR_RIGHT
}

enum class SeatType(val displayName: String, val description: String) {
    FRONT_PASSENGER("Front Window Seat", "Prime front window view with extra legroom"),
    MIDDLE_CAPTAIN("Middle Captain Seat", "Plush individual comfort"),
    REAR_SEAT("Rear Comfort Seat", "Spacious row with dedicated AC ventilation")
}

enum class SeatStatus {
    AVAILABLE,
    SELECTED,
    BOOKED_MALE,
    BOOKED_FEMALE
}

data class Seat(
    val id: Int,
    val label: String,
    val row: Int, // 1: Front, 2: Middle, 3: Rear
    val position: SeatPosition,
    val type: SeatType,
    val status: SeatStatus,
    val basePrice: Int,
    val features: List<String> = emptyList(),
    val bookedByMobile: String? = null
)

enum class BookingType(val title: String, val subtitle: String) {
    SEAT_SHARE("Book Individual Seats", "Select exact seats with transparent per-seat pricing"),
    FULL_CHARTER("Book Entire Cab", "Private hire of the full vehicle with doorstep pickup")
}

data class CabVehicle(
    val id: String,
    val modelName: String,
    val plateNumber: String,
    val driverName: String,
    val driverPhone: String = "9926666309", // Sole official contact number
    val driverRating: Float,
    val totalTrips: Int,
    val fleetType: CarFleetType,
    val features: List<String>,
    val currentLocation: String = "Indore Vijay Nagar Hub"
)

data class CabTrip(
    val id: String,
    val fromCity: String,
    val toCity: String,
    val departureTime: String,
    val arrivalTime: String,
    val duration: String,
    val distanceKm: Int,
    val routeVia: String,
    val vehicle: CabVehicle,
    val seats: List<Seat>,
    val charterPrice: Int,
    val pickupPoints: List<String>,
    val dropPoints: List<String>,
    val isAvailableForSlot: Boolean = true,
    val unavailableReason: String = ""
) {
    val availableSeatsCount: Int
        get() = if (!isAvailableForSlot) 0 else seats.count { it.status == SeatStatus.AVAILABLE }
}

data class CalendarDaySlot(
    val dayIndex: Int, // 0..6
    val dateLabel: String, // e.g., "Today, 06 Nov"
    val shortDayName: String, // e.g., "Today", "Tomorrow", "Sat"
    val dayNumberAndMonth: String, // e.g., "06 Nov"
    val isoDate: String, // e.g., "2026-11-06"
    val availableTimeSlots: List<String> = listOf(
        "06:30 AM",
        "07:30 AM",
        "08:45 AM",
        "10:00 AM",
        "01:30 PM",
        "05:30 PM",
        "09:00 PM"
    )
)

data class Passenger(
    val name: String,
    val phone: String = "9926666309",
    val gender: String, // Male, Female, Other
    val seatId: Int
)

data class FareBreakdown(
    val baseFare: Int,
    val membershipDiscount: Int,
    val tollAndCess: Int,
    val gst: Int,
    val promoDiscount: Int,
    val totalPayable: Int
)

enum class TicketStatus(val label: String) {
    CONFIRMED("Confirmed"),
    BOARDING("Boarding Now"),
    IN_TRANSIT("In Transit"),
    COMPLETED("Trip Completed"),
    CANCELLED("Cancelled")
}

data class MTicket(
    val pnr: String,
    val tripId: String,
    val bookingType: BookingType,
    val fromCity: String,
    val toCity: String,
    val pickupPoint: String,
    val dropPoint: String,
    val departureDate: String,
    val departureTime: String,
    val arrivalTime: String,
    val vehicle: CabVehicle,
    val seatsBooked: List<Int>,
    val passengers: List<Passenger>,
    val fareBreakdown: FareBreakdown,
    val paymentMethod: String,
    val phonePeUtr: String = "",
    val bookingStatus: TicketStatus,
    val bookingTimestamp: Long = System.currentTimeMillis()
)

data class TrackingMilestone(
    val name: String,
    val description: String,
    val passed: Boolean,
    val time: String
)

data class LiveTrackingState(
    val pnr: String,
    val origin: String,
    val destination: String,
    val driverName: String,
    val driverPhone: String = "9926666309",
    val vehiclePlate: String,
    val vehicleModel: String,
    val currentSpeedKmH: Int,
    val distanceRemainingKm: Int,
    val etaMinutes: Int,
    val highway: String,
    val progressFraction: Float, // 0.0f to 1.0f
    val milestones: List<TrackingMilestone>
)

enum class ParcelStatus(val label: String) {
    BOOKED("Booking Confirmed"),
    PICKED_UP("Picked Up by Driver"),
    IN_TRANSIT("In Transit on Highway"),
    OUT_FOR_DELIVERY("Out for Delivery"),
    DELIVERED("Delivered Safely")
}

data class ParcelTimelineStep(
    val title: String,
    val location: String,
    val time: String,
    val isCompleted: Boolean,
    val isCurrent: Boolean
)

data class ParcelBooking(
    val waybillNumber: String,
    val senderName: String,
    val senderPhone: String,
    val receiverName: String,
    val receiverPhone: String,
    val fromCity: String,
    val toCity: String,
    val pickupAddress: String,
    val deliveryAddress: String,
    val category: String,
    val weightCategory: String,
    val fare: Int,
    val pickupOtp: String,
    val deliveryOtp: String,
    val status: ParcelStatus,
    val assignedCabPlate: String,
    val estimatedArrival: String,
    val timeline: List<ParcelTimelineStep>
)

data class LiveNetworkDownloadStats(
    val tickCounter: Long = 0L,
    val lastUpdatedTimeFormatted: String = "Just now",
    val currentSystemDateFormatted: String = "Today, 06 Nov",
    val currentSystemTimeFormatted: String = "08:00 AM",
    val nextAutoDepartureSlot: String = "08:45 AM"
)
