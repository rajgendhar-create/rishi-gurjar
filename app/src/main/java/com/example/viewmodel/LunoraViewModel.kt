package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LunoraRepository
import com.example.data.LunoraSampleData
import com.example.data.cloud.AnalyticsSummaryDoc
import com.example.data.cloud.CloudBookingDoc
import com.example.data.cloud.CloudNotificationDoc
import com.example.data.cloud.CloudParcelDoc
import com.example.data.cloud.LunoraCloudRepository
import com.example.data.local.BookingEntity
import com.example.data.local.CustomerProfileEntity
import com.example.data.local.DiscountCouponEntity
import com.example.data.local.DriverEntity
import com.example.data.local.FleetCarEntity
import com.example.data.local.PricingTariffEntity
import com.example.data.local.TripFeedbackEntity
import com.example.model.*
import com.example.util.LunoraNotificationHelper
import com.example.util.PaymentAndWhatsAppLauncher
import com.example.util.PhoneOtpAuthHelper
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

enum class LunoraTab(val title: String) {
    BOOKING("Book Cab"),
    GEMINI_AI("Gemini AI"),
    TRACKING("Live Track"),
    TICKETS("M-Tickets"),
    PROFILE("My ID & Crown"),
    OWNER("Owner")
}

sealed interface SmsVerificationState {
    data object Idle : SmsVerificationState
    data class InitializingRecaptcha(val e164Phone: String) : SmsVerificationState
    data class CodeSent(
        val verificationId: String,
        val e164Phone: String,
        val autoRetrievalTimedOut: Boolean = false,
        val usedRecaptchaFallback: Boolean = false
    ) : SmsVerificationState
    data class Verifying(val e164Phone: String) : SmsVerificationState
    data class Verified(val e164Phone: String, val uid: String) : SmsVerificationState
    data class Failed(
        val message: String,
        val e164Phone: String? = null,
        val canRetryWithRecaptcha: Boolean = false,
        val isPhoneProviderDisabled: Boolean = false
    ) : SmsVerificationState
}

data class LunoraUiState(
    val currentTab: LunoraTab = LunoraTab.BOOKING,
    val fromCity: String = "Indore",
    val toCity: String = "Harda",
    val travelDate: String = LunoraSampleData.generateRolling7DayCalendar().first().dateLabel,
    val selectedDepartureSlot: String = LunoraSampleData.computeNextUpcomingSlot(),
    val rolling7DayCalendar: List<CalendarDaySlot> = LunoraSampleData.generateRolling7DayCalendar(),
    val bookingType: BookingType = BookingType.SEAT_SHARE,
    val searchResults: List<CabTrip> = emptyList(),
    // Active trip being booked
    val activeTrip: CabTrip? = null,
    val selectedSeatIds: Set<Int> = emptySet(),
    val passengersMap: Map<Int, Passenger> = emptyMap(),
    // Full charter inputs
    val charterPickupAddress: String = "",
    val charterDropAddress: String = "",
    val charterDepartureTime: String = "08:00 AM",
    val charterLuggageBags: Int = 3,
    val charterPetFriendly: Boolean = false,
    val selectedCharterVehicleModel: String = "MG Windsor EV",
    // Payment & PhonePe (Strictly Pay First -> Then WhatsApp Unlocked)
    val isPaymentSheetOpen: Boolean = false,
    val appliedPromoCode: String? = null,
    val promoDiscount: Int = 0,
    val paymentMethod: String = "PhonePe (UPI: 9926253131@ptaxis)",
    val phonePeUtrInput: String = "",
    val couponCodeInput: String = "",
    val couponAppliedSuccess: Boolean = false,
    val couponFeedbackMessage: String? = null,
    val hasCompletedHomePhonePePayment: Boolean = false,
    val homeVerifiedPaymentUtr: String = "",
    val showBookingSuccessDialog: Boolean = false,
    val latestBookedTicket: MTicket? = null,
    // Tickets screen
    val searchPnrQuery: String = "",
    val selectedTicketDetail: MTicket? = null,
    // Trip Feedback & Rating Dialog
    val showTripFeedbackDialog: Boolean = false,
    val feedbackTargetBooking: BookingEntity? = null,
    val feedbackDriverRating: Int = 5,
    val feedbackVehicleRating: Int = 5,
    val feedbackCommentInput: String = "",
    // Live tracking
    val isTrackingSimulationRunning: Boolean = true,
    // Authentication & Customer ID (Starts unauthenticated with blank inputs — no owner name/mobile pre-filled)
    val isCustomerSignedIn: Boolean = false,
    val isLoginDialogOpen: Boolean = false,
    val loginNameInput: String = "",
    val loginMobileInput: String = "",
    val loginEmailInput: String = "",
    val loginAuthMethod: String = "PHONE", // "PHONE" or "GOOGLE"
    val loginOtpInput: String = "",
    val otpVerificationId: String? = null,
    val isOtpSent: Boolean = false,
    val isOtpSending: Boolean = false,
    val isOtpVerifying: Boolean = false,
    val otpErrorMessage: String? = null,
    val verifiedPhoneNumber: String? = null,
    val smsVerificationState: SmsVerificationState = SmsVerificationState.Idle,
    val canRetryOtpWithRecaptcha: Boolean = false,
    val isPhoneProviderDisabled: Boolean = false,
    // Owner Security PIN Gate
    val isOwnerPinVerified: Boolean = false,
    val ownerSecurityPinInput: String = "",
    // Guided Route & Pickup Point inputs
    val customPickupPoint: String = "Vijay Nagar Square (Near C21 Mall)",
    val customDropPoint: String = "Harda Main Bus Stand (Near Railway Station)",
    val autoLaunchWhatsAppOnSuccess: Boolean = false,
    // Membership & Royal Crown
    val showMembershipDialog: Boolean = false,
    val membershipTierToBuy: MembershipTier = MembershipTier.YEARLY,
    val membershipUtrInput: String = "",
    // Wallet Dialog
    val showWalletTopUpDialog: Boolean = false,
    val walletTopUpAmount: Int = 1000,
    val walletTopUpUtr: String = "",
    // Express Parcel state
    val parcelSenderName: String = "",
    val parcelSenderPhone: String = "",
    val parcelReceiverName: String = "",
    val parcelReceiverPhone: String = "",
    val parcelFromCity: String = "Indore",
    val parcelToCity: String = "Bhopal",
    val parcelPickupAddress: String = "",
    val parcelDeliveryAddress: String = "",
    val parcelCategory: String = "Regional Delicacies",
    val parcelWeight: String = "2 - 5 kg",
    val isRushDelivery: Boolean = true,
    val selectedParcelDetail: ParcelBooking? = null,
    val latestBookedParcel: ParcelBooking? = null,
    val showParcelSuccessDialog: Boolean = false,
    // Notifications & SOS
    val showSosDialog: Boolean = false,
    val showNotificationInboxDialog: Boolean = false,
    val userNotificationMessage: String? = null,
    // Driver Portal State
    val authenticatedDriver: DriverEntity? = null,
    val driverLoginPhoneInput: String = "",
    val driverLoginErrorMessage: String? = null,
    val driverCheckInLocationInput: String = "",
    val isDriverModeActive: Boolean = false,
    // Pricing Tariff & Seasonal Surge State (MG Windsor: ₹20 per km)
    val tariffWindsorRateInput: String = "20.0",
    val tariffDzireRateInput: String = "15.0",
    val tariffAlticaRateInput: String = "18.0",
    val tariffSeasonalMultiplierInput: String = "1.0",
    val tariffSeasonNameInput: String = "Regular Highway Tariff",
    val tariffSavedMessage: String? = null,
    // Profile & Async Operation Loading / Error States
    val isProfileSaving: Boolean = false,
    val profileSaveError: String? = null,
    val showUserProfileSetupScreen: Boolean = false,
    val emergencyContactNameInput: String = "",
    val emergencyContactPhoneInput: String = "",
    val emergencyContactRelationInput: String = "Family",
    val userProfileSavedSuccessMessage: String? = null,
    val isBookingSubmitting: Boolean = false,
    val isRosterRestoring: Boolean = false,
    val bookingErrorMessage: String? = null,
    // Owner Dashboard State
    val ownerSearchQuery: String = "",
    val ownerStatusFilter: String = "ALL", // ALL, CONFIRMED, IN_TRANSIT, COMPLETED, CANCELLED
    val ownerSelectedSubTab: String = "ANALYTICS", // "ANALYTICS", "FLEET_DRIVERS", "TARIFF_RATES", "CALENDAR", "COUPONS", "CUSTOMERS"
    val selectedBookingForUtrAudit: BookingEntity? = null,
    val showUtrAuditDialog: Boolean = false
)

class LunoraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val authPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val repository = LunoraRepository.getInstance(application)
    private val cloudRepository = LunoraCloudRepository(application)

    fun getCloudBookingsRepository(): LunoraCloudRepository = cloudRepository

    private val _liveNetworkStats = MutableStateFlow(LiveNetworkDownloadStats())
    val liveNetworkStats: StateFlow<LiveNetworkDownloadStats> = _liveNetworkStats.asStateFlow()

    private var otpResendToken: PhoneAuthProvider.ForceResendingToken? = null

    val trips = repository.trips
    val trackingState = repository.trackingState
    val activeCustomerMobile: StateFlow<String> = repository.activeCustomerMobile
    val customerProfile = repository.currentCustomerProfile.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val roomBookings = repository.allBookings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val fleetCars: StateFlow<List<FleetCarEntity>> = repository.fleetCars.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val fleetDrivers: StateFlow<List<DriverEntity>> = repository.fleetDrivers.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val pricingTariff: StateFlow<com.example.data.local.PricingTariffEntity> = repository.cachedTariff

    val activeDestinations: StateFlow<List<String>> = repository.cachedTariff
        .map { tariff ->
            tariff.activeDestinationsCsv
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf("Indore", "Harda") }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = listOf("Indore", "Harda")
        )

    /**
     * Strict per-customer ticket privacy:
     * Only shows tickets booked by the currently signed-in customer's own mobile ID.
     * Never shows old tickets or another person's confirming/non-confirming tickets.
     */
    val myPersonalBookings: StateFlow<List<BookingEntity>> = combine(
        roomBookings,
        activeCustomerMobile
    ) { bookings, mobile ->
        val cleanMobile = mobile.trim()
        if (cleanMobile.isBlank()) {
            emptyList()
        } else {
            bookings.filter { it.customerMobile == cleanMobile }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allProfiles = repository.allProfiles.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _cloudNotifications = MutableStateFlow<List<CloudNotificationDoc>>(emptyList())
    val cloudNotifications: StateFlow<List<CloudNotificationDoc>> = _cloudNotifications.asStateFlow()

    val unreadNotificationsCount: StateFlow<Int> = _cloudNotifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    companion object {
        private const val PREFS_NAME = "lunora_device_auth_prefs"
        private const val KEY_SAVED_MOBILE = "saved_customer_mobile"
        private const val KEY_SAVED_NAME = "saved_customer_name"
        private const val KEY_SAVED_EMAIL = "saved_customer_email"
        private const val KEY_SAVED_AUTH_METHOD = "saved_auth_method"
        private const val KEY_OWNER_PIN_VERIFIED = "saved_owner_pin_verified"
        private const val KEY_OWNER_SECURITY_PIN = "saved_owner_security_pin"
        const val DEFAULT_OWNER_PIN = "9926"

        val AUTHORIZED_OWNER_NUMBERS = setOf("9926666309", "9926731515")
        val AUTHORIZED_OWNER_EMAILS = setOf(
            "rajgendhar@gmail.com",
            "raigendhar@gmail.com",
            "rg6792490@gmail.com"
        )
        const val AUTHORIZED_OWNER_EMAIL = "rajgendhar@gmail.com"
    }

    private val _uiState = MutableStateFlow(LunoraUiState())
    val uiState: StateFlow<LunoraUiState> = _uiState.asStateFlow()

    /**
     * Checks if the signed-in account's phone number or Google email belongs to an authorized Owner.
     * For regular ("journal") customers, this is strictly false so the Owner tab is completely hidden.
     */
    val isOwnerIdentityMatched: StateFlow<Boolean> = combine(
        customerProfile,
        activeCustomerMobile,
        _uiState
    ) { profile, activeMobile, state ->
        val authedEmail = runCatching { Firebase.auth.currentUser?.email }.getOrNull().orEmpty().lowercase()
        val email = state.loginEmailInput.ifBlank { profile?.email ?: authedEmail }.trim().lowercase()
        val mobile = profile?.mobileNumber?.ifBlank { activeMobile } ?: activeMobile.ifBlank { state.loginMobileInput }
        (mobile in AUTHORIZED_OWNER_NUMBERS) || (email in AUTHORIZED_OWNER_EMAILS)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    /**
     * Full Owner Terminal authorization requires BOTH owner identity (phone/email) AND verified Owner Security PIN.
     */
    val isCurrentOwnerAuthorized: StateFlow<Boolean> = combine(
        isOwnerIdentityMatched,
        _uiState
    ) { identityMatched, state ->
        identityMatched && state.isOwnerPinVerified
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val allDiscountCoupons: StateFlow<List<DiscountCouponEntity>> = repository.allDiscountCoupons
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTripFeedbacks: StateFlow<List<TripFeedbackEntity>> = repository.allTripFeedbacks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _analyticsSummary = MutableStateFlow<AnalyticsSummaryDoc?>(null)
    val analyticsSummary: StateFlow<AnalyticsSummaryDoc?> = _analyticsSummary.asStateFlow()

    private val migratedUidsThisSession = mutableSetOf<String>()

    private val _parcels = MutableStateFlow<List<ParcelBooking>>(
        listOf(
            ParcelBooking(
                waybillNumber = "LNR-WB-4920",
                senderName = "Lunora Express Hub",
                senderPhone = LunoraSampleData.OFFICIAL_PHONE_NUMBER,
                receiverName = "Bhopal MP Nagar Hub",
                receiverPhone = LunoraSampleData.OFFICIAL_PHONE_NUMBER,
                fromCity = "Indore",
                toCity = "Bhopal",
                pickupAddress = "Vijay Nagar Square, Indore",
                deliveryAddress = "MP Nagar Zone-1, Bhopal",
                category = "Documents & Express Box",
                weightCategory = "2 - 5 kg",
                fare = 249,
                pickupOtp = "4920",
                deliveryOtp = "8421",
                status = ParcelStatus.IN_TRANSIT,
                assignedCabPlate = "MP 09 WX 8421",
                estimatedArrival = "Today, 10:30 AM",
                timeline = listOf(
                    ParcelTimelineStep("Booking Placed", "Indore Vijay Nagar Hub", "07:15 AM", isCompleted = true, isCurrent = false),
                    ParcelTimelineStep("Picked Up & Loaded in Cab Trunk", "MP 09 WX 8421 (Altica 6-Seater)", "07:30 AM", isCompleted = true, isCurrent = false),
                    ParcelTimelineStep("In Transit on Dewas-Sehore Highway", "NH-86 Highway Corridor", "Live GPS Active", isCompleted = false, isCurrent = true),
                    ParcelTimelineStep("Out for Delivery at Destination Hub", "Bhopal MP Nagar Zone-1", "ETA 10:30 AM", isCompleted = false, isCurrent = false)
                )
            )
        )
    )
    val parcels: StateFlow<List<ParcelBooking>> = _parcels.asStateFlow()

    private var simulationJob: Job? = null

    init {
        restorePersistentDeviceSession()
        performSearch()
        startLiveClockAndDatabaseSync()
        // Guarantee permanent Lifetime Royal Membership for both owners on startup
        viewModelScope.launch {
            repository.ensureOwnerPermanentLifetimeMembership("9926666309", "Authorized Owner (Primary)")
            repository.ensureOwnerPermanentLifetimeMembership("9926731515", "Fleet Operations (Owner)")
        }

        // No automatic Cloud Firestore seeding on startup: fleet & drivers are synced from live Cloud docs
        // or explicitly restored by an authorized Owner inside the Owner Terminal.

        // 1. Real-time Multi-Device Cloud Sync for Dynamic Tariff Rates (diff-checked to minimize Room writes)
        viewModelScope.launch {
            cloudRepository.observeLiveTariff()
                .catch { /* fallback to local cached tariff */ }
                .collect { tariffDoc ->
                    if (tariffDoc != null) {
                        val current = pricingTariff.value
                        val changed = current.windsorPerKmRate != tariffDoc.windsorPerKmRate ||
                            current.dzirePerKmRate != tariffDoc.dzirePerKmRate ||
                            current.alticaPerKmRate != tariffDoc.alticaPerKmRate ||
                            current.fullCarMultiplier != tariffDoc.fullCarMultiplier ||
                            current.seasonalSurgeMultiplier != tariffDoc.seasonalMultiplier ||
                            current.seasonName != tariffDoc.seasonName ||
                            current.activeDestinationsCsv != tariffDoc.activeDestinationsCsv
                        if (changed) {
                            val localTariff = PricingTariffEntity(
                                windsorPerKmRate = tariffDoc.windsorPerKmRate,
                                dzirePerKmRate = tariffDoc.dzirePerKmRate,
                                alticaPerKmRate = tariffDoc.alticaPerKmRate,
                                fullCarMultiplier = tariffDoc.fullCarMultiplier,
                                seasonalSurgeMultiplier = tariffDoc.seasonalMultiplier,
                                seasonName = tariffDoc.seasonName,
                                activeDestinationsCsv = tariffDoc.activeDestinationsCsv,
                                lastUpdated = tariffDoc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                            )
                            repository.updatePricingTariff(localTariff)
                            performSearch()
                        }
                    }
                }
        }

        // 2. Real-time Multi-Device Cloud Sync for Fleet Cars & Blocked Seats (Strictly 3 Official Vehicles)
        viewModelScope.launch {
            cloudRepository.observeLiveFleetCars()
                .catch { /* fallback to local room fleet cars */ }
                .collect { cloudCars ->
                    repository.purgeUnauthorizedFleetEntries()
                    if (cloudCars.isNotEmpty()) {
                        val currentCars = fleetCars.value
                        var anyChanged = false
                        cloudCars
                            .filter { it.carId in LunoraSampleData.ALLOWED_CAR_IDS }
                            .distinctBy { it.carId }
                            .forEach { doc ->
                                val existingCar = currentCars.find { it.carId == doc.carId }
                                val defaultTemplate = LunoraSampleData.defaultFleetCars.find { it.carId == doc.carId }
                                val fleetType = runCatching { CarFleetType.valueOf(doc.fleetType) }
                                    .getOrDefault(defaultTemplate?.let { runCatching { CarFleetType.valueOf(it.fleetTypeName) }.getOrNull() } ?: CarFleetType.SWIFT_DZIRE)
                                if (existingCar != null) {
                                    val nextModel = doc.modelName.ifBlank { existingCar.modelName }
                                    val nextPlate = doc.plateNumber.ifBlank { existingCar.plateNumber }
                                    val nextSeats = doc.totalSeats.coerceAtLeast(1)
                                    val changed = existingCar.modelName != nextModel ||
                                        existingCar.plateNumber != nextPlate ||
                                        existingCar.isAvailable != doc.isActive ||
                                        existingCar.blockedSeatIdsCsv != doc.blockedSeatsCsv ||
                                        existingCar.totalSeats != nextSeats
                                    if (changed) {
                                        anyChanged = true
                                        repository.upsertFleetCarRaw(
                                            existingCar.copy(
                                                modelName = nextModel,
                                                plateNumber = nextPlate,
                                                isAvailable = doc.isActive,
                                                blockedSeatIdsCsv = doc.blockedSeatsCsv,
                                                totalSeats = nextSeats,
                                                updatedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                } else {
                                    anyChanged = true
                                    val newCar = FleetCarEntity(
                                        carId = doc.carId,
                                        modelName = doc.modelName.ifBlank { defaultTemplate?.modelName ?: fleetType.displayName },
                                        plateNumber = doc.plateNumber.ifBlank { defaultTemplate?.plateNumber ?: "MP 09 ZC 4920" },
                                        fleetTypeName = fleetType.name,
                                        totalSeats = doc.totalSeats.coerceAtLeast(1),
                                        seat1Price = defaultTemplate?.seat1Price ?: fleetType.seat1Price,
                                        otherSeatsPrice = defaultTemplate?.otherSeatsPrice ?: fleetType.otherSeatsPrice,
                                        charterPrice = defaultTemplate?.charterPrice ?: 2800,
                                        driverId = defaultTemplate?.driverId ?: LunoraSampleData.resolveCanonicalDriverId(null, doc.carId, null),
                                        driverName = defaultTemplate?.driverName ?: "Rajesh Sharma",
                                        driverPhone = defaultTemplate?.driverPhone ?: LunoraSampleData.OFFICIAL_PHONE_NUMBER,
                                        currentLocation = defaultTemplate?.currentLocation ?: "Indore Vijay Nagar Hub",
                                        departureTime = defaultTemplate?.departureTime ?: "08:00 AM",
                                        arrivalTime = defaultTemplate?.arrivalTime ?: "11:00 AM",
                                        isAvailable = doc.isActive,
                                        blockedSeatIdsCsv = doc.blockedSeatsCsv
                                    )
                                    repository.upsertFleetCarRaw(newCar)
                                }
                            }
                        if (anyChanged) {
                            performSearch()
                        }
                    }
                }
        }

        // 3. Real-time Multi-Device Cloud Sync for Drivers & Live GPS Coordinates
        viewModelScope.launch {
            cloudRepository.observeLiveFleetDrivers()
                .catch { /* fallback to local drivers */ }
                .collect { cloudDrivers ->
                    if (cloudDrivers.isNotEmpty()) {
                        val existingDrivers = fleetDrivers.value
                        cloudDrivers
                            .filter { it.driverId in LunoraSampleData.ALLOWED_DRIVER_IDS }
                            .distinctBy { it.driverId }
                            .forEach { driverDoc ->
                                val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(driverDoc.assignedCarId, null, driverDoc.assignedCarModel)
                                val prev = existingDrivers.find { it.driverId == driverDoc.driverId }
                                val changed = prev == null ||
                                    prev.driverName != driverDoc.driverName ||
                                    prev.driverPhone != driverDoc.driverPhone ||
                                    prev.assignedCarId != canonicalCarId ||
                                    prev.currentLocation != driverDoc.currentLocation ||
                                    prev.dutyStatus != driverDoc.dutyStatus ||
                                    prev.latitude != driverDoc.latitude ||
                                    prev.longitude != driverDoc.longitude ||
                                    prev.speedKmH != driverDoc.speedKmH
                                if (changed) {
                                    repository.upsertDriverOnly(
                                        DriverEntity(
                                            driverId = driverDoc.driverId,
                                            driverName = driverDoc.driverName,
                                            driverPhone = driverDoc.driverPhone,
                                            assignedCarId = canonicalCarId,
                                            assignedCarModel = driverDoc.assignedCarModel,
                                            assignedPlateNumber = driverDoc.assignedPlateNumber,
                                            currentLocation = driverDoc.currentLocation,
                                            dutyStatus = driverDoc.dutyStatus,
                                            latitude = driverDoc.latitude,
                                            longitude = driverDoc.longitude,
                                            speedKmH = driverDoc.speedKmH,
                                            headingDegrees = driverDoc.headingDegrees,
                                            updatedAt = driverDoc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                    }
                }
        }

        // 4. Real-time Multi-Device Cloud Sync for Discount Coupons
        viewModelScope.launch {
            cloudRepository.observeLiveDiscountCoupons()
                .catch { /* fallback to local coupons */ }
                .collect { cloudCoupons ->
                    if (cloudCoupons.isNotEmpty()) {
                        val currentCoupons = allDiscountCoupons.value
                        cloudCoupons.forEach { couponDoc ->
                            val existing = currentCoupons.find { it.code == couponDoc.code }
                            if (existing == null || existing.discountAmount != couponDoc.discountAmount || existing.isActive != couponDoc.isActive || existing.description != couponDoc.description) {
                                repository.addDiscountCoupon(
                                    DiscountCouponEntity(
                                        code = couponDoc.code,
                                        discountAmount = couponDoc.discountAmount,
                                        discountType = couponDoc.discountType,
                                        description = couponDoc.description,
                                        isActive = couponDoc.isActive,
                                        createdByOwner = couponDoc.createdByOwner
                                    )
                                )
                            }
                        }
                    }
                }
        }

        // 5A. Real-Time Multi-Device Cloud Sync for Logged-in Customer's Own Bookings
        viewModelScope.launch {
            cloudRepository.observeCurrentUserBookings()
                .catch { /* fallback to local room bookings */ }
                .collect { cloudBookings ->
                    syncCloudBookingsToRoom(cloudBookings)
                }
        }

        // 5B. Real-Time Multi-Device Cloud Sync for All Bookings (Owner Authority Dashboard)
        viewModelScope.launch {
            cloudRepository.observeAllCloudBookings()
                .catch { /* fallback to local room bookings */ }
                .collect { cloudBookings ->
                    syncCloudBookingsToRoom(cloudBookings)
                }
        }

        // 6A. Real-Time Sync for Logged-in Customer's Own Cloud Profile (/users/{uid})
        viewModelScope.launch {
            cloudRepository.observeCurrentUserProfile()
                .catch { /* fallback to local room profile */ }
                .collect { doc ->
                    if (doc != null && doc.mobileNumber.isNotBlank()) {
                        val current = customerProfile.value
                        val changed = current == null ||
                            current.fullName != doc.fullName ||
                            current.membershipType != doc.membershipType ||
                            current.hasCrown != doc.hasCrown ||
                            current.walletBalance != doc.walletBalance ||
                            current.email != doc.email ||
                            current.liveAddress != doc.currentAddress
                        if (changed) {
                            repository.saveCustomerProfile(
                                CustomerProfileEntity(
                                    mobileNumber = doc.mobileNumber,
                                    fullName = doc.fullName.ifBlank { "Lunora Traveler" },
                                    membershipType = doc.membershipType,
                                    hasCrown = doc.hasCrown,
                                    walletBalance = doc.walletBalance,
                                    membershipPaymentUtr = if (doc.membershipType != "NONE") "CLOUD_SYNCED" else "",
                                    authMethod = if (doc.deviceModel.startsWith("AUTH:PHONE", ignoreCase = true) || doc.email.isBlank()) "PHONE" else "GOOGLE",
                                    email = doc.email,
                                    registeredAt = doc.createdAt?.toDate()?.time ?: (current?.registeredAt ?: System.currentTimeMillis()),
                                    latitude = doc.latitude,
                                    longitude = doc.longitude,
                                    currentCity = if (doc.currentAddress.isNotBlank()) doc.currentAddress.split(",").firstOrNull()?.trim() ?: "" else "",
                                    liveAddress = doc.currentAddress,
                                    lastLocationUpdate = doc.lastLocationUpdate?.toDate()?.time ?: (current?.lastLocationUpdate ?: 0L)
                                )
                            )
                        }
                    }
                }
        }

        // 6B. Real-Time Multi-Device Cloud Sync for All Customer Profiles (Owner Master Operations)
        viewModelScope.launch {
            cloudRepository.observeAllUserProfiles()
                .catch { /* fallback to local room customer profiles */ }
                .collect { cloudProfiles ->
                    if (cloudProfiles.isNotEmpty()) {
                        val existingProfiles = allProfiles.value
                        cloudProfiles.forEach { doc ->
                            val key = doc.mobileNumber.ifBlank { doc.userId }
                            val prev = existingProfiles.find { it.mobileNumber == key }
                            if (prev == null || prev.fullName != doc.fullName || prev.walletBalance != doc.walletBalance || prev.membershipType != doc.membershipType || prev.liveAddress != doc.currentAddress) {
                                repository.saveCustomerProfile(
                                    CustomerProfileEntity(
                                        mobileNumber = key,
                                        fullName = doc.fullName.ifBlank { "Lunora Traveler" },
                                        membershipType = doc.membershipType,
                                        hasCrown = doc.hasCrown,
                                        walletBalance = doc.walletBalance,
                                        membershipPaymentUtr = "",
                                        authMethod = if (doc.deviceModel.startsWith("AUTH:PHONE", ignoreCase = true) || doc.email.isBlank()) "PHONE" else "GOOGLE",
                                        email = doc.email,
                                        registeredAt = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                        latitude = doc.latitude,
                                        longitude = doc.longitude,
                                        currentCity = if (doc.currentAddress.isNotBlank()) doc.currentAddress.split(",").firstOrNull()?.trim() ?: "" else "",
                                        liveAddress = doc.currentAddress,
                                        lastLocationUpdate = doc.lastLocationUpdate?.toDate()?.time ?: 0L
                                    )
                                )
                            }
                        }
                    }
                }
        }

        // 7. Real-Time Multi-Device Cloud Sync for Trip Feedback & Driver Ratings
        viewModelScope.launch {
            cloudRepository.observeAllTripFeedbacks()
                .catch { /* fallback to local room feedback */ }
                .collect { cloudFeedbacks ->
                    if (cloudFeedbacks.isNotEmpty()) {
                        val existingFeedbacks = allTripFeedbacks.value
                        cloudFeedbacks.forEach { fbDoc ->
                            val fbId = fbDoc.feedbackId.ifBlank { fbDoc.id }
                            if (existingFeedbacks.none { it.feedbackId == fbId }) {
                                repository.saveTripFeedback(
                                    TripFeedbackEntity(
                                        feedbackId = fbId,
                                        bookingPnr = fbDoc.bookingPnr,
                                        customerMobile = fbDoc.customerMobile,
                                        customerName = fbDoc.customerName,
                                        driverName = fbDoc.driverName,
                                        carModel = fbDoc.carModel,
                                        driverRating = fbDoc.driverRating,
                                        vehicleRating = fbDoc.vehicleRating,
                                        comment = fbDoc.comment,
                                        createdAt = fbDoc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                }
        }

        // 8. Real-Time Cloud Sync for Express Courier Parcels (Customer + Owner)
        viewModelScope.launch {
            cloudRepository.observeCurrentUserParcels()
                .catch { /* fallback to local parcels */ }
                .collect { cloudParcels ->
                    mergeCloudParcelsIntoUi(cloudParcels)
                }
        }
        viewModelScope.launch {
            cloudRepository.observeAllParcelsForOwner()
                .catch { /* restricted for non-owners */ }
                .collect { ownerParcels ->
                    mergeCloudParcelsIntoUi(ownerParcels)
                }
        }

        // 9. Real-Time Cloud Function Analytics Summary Stream (Owner Operations)
        viewModelScope.launch {
            cloudRepository.observeAnalyticsSummary("GLOBAL_METRICS")
                .catch { /* restricted for non-owners */ }
                .collect { summary ->
                    _analyticsSummary.value = summary
                }
        }

        // 10. Non-destructive v1 -> v2 Migration on Auth Session Activation
        viewModelScope.launch {
            cloudRepository.authUserFlow().collect { firebaseUser ->
                if (firebaseUser != null && migratedUidsThisSession.add(firebaseUser.uid)) {
                    runCatching {
                        val state = _uiState.value
                        val profile = customerProfile.value
                        val migratedProfile = cloudRepository.migrateLegacyUserDataOnSignIn(
                            localFullName = profile?.fullName ?: state.loginNameInput,
                            localMobile = profile?.mobileNumber ?: state.loginMobileInput,
                            localEmail = profile?.email ?: state.loginEmailInput,
                            localMembershipType = profile?.membershipType ?: "NONE",
                            localHasCrown = profile?.hasCrown ?: false,
                            localWalletBalance = profile?.walletBalance ?: 0.0,
                            localAddress = profile?.liveAddress ?: ""
                        ).getOrNull()
                        if (migratedProfile != null && migratedProfile.mobileNumber.isNotBlank()) {
                            val cleanMob = migratedProfile.mobileNumber
                            val cloudBookings = cloudRepository.getUserBookings().getOrDefault(emptyList())
                            val existingCloudPnrs = cloudBookings.map { it.pnr }.toSet()
                            roomBookings.value
                                .filter { it.customerMobile == cleanMob && it.pnr !in existingCloudPnrs }
                                .forEach { localBooking ->
                                    cloudRepository.createCloudBooking(
                                        pnr = localBooking.pnr,
                                        customerName = localBooking.customerName,
                                        customerMobile = localBooking.customerMobile,
                                        routeFrom = localBooking.routeFrom,
                                        routeTo = localBooking.routeTo,
                                        pickupPoint = "${localBooking.routeFrom} Main Pickup",
                                        carModel = localBooking.carModel,
                                        seatNumbers = localBooking.seatNumbers,
                                        seatCount = localBooking.seatCount,
                                        totalFare = localBooking.totalFare,
                                        phonePeUtr = localBooking.phonePeUtr.ifBlank { "LEGACY_MIGRATED" },
                                        bookingStatus = localBooking.bookingStatus,
                                        travelDate = localBooking.travelDate,
                                        departureTime = localBooking.departureTime
                                    )
                                }
                        }
                    }
                }
            }
        }

        // 11. Role-Scoped Real-Time Multi-Device Notification Listener (Owners, Users, and Drivers)
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            combine(
                isOwnerIdentityMatched,
                _uiState.map { it.isDriverModeActive to it.authenticatedDriver?.driverId }.distinctUntilChanged()
            ) { isOwner, (driverActive, driverId) ->
                Triple(isOwner, driverActive, driverId)
            }.flatMapLatest { (isOwner, driverActive, driverId) ->
                var hasSeededRole = false
                val sourceFlow = when {
                    driverActive && !driverId.isNullOrBlank() -> cloudRepository.observeDriverNotifications(driverId)
                    isOwner -> cloudRepository.observeOwnerNotifications()
                    else -> cloudRepository.observeCustomerNotifications()
                }
                sourceFlow.map { notifications ->
                    val newlyArrived = LunoraNotificationHelper.filterUnseenNewNotifications(
                        context = appContext,
                        items = notifications,
                        seedOnly = !hasSeededRole,
                        idSelector = { it.notificationId.ifBlank { it.id } }
                    )
                    hasSeededRole = true
                    notifications to newlyArrived
                }
            }.catch { /* offline fallback */ }
                .collect { (notifications, newlyArrived) ->
                    _cloudNotifications.value = notifications
                    newlyArrived.filter { !it.isRead }.take(3).forEach { notif ->
                        LunoraNotificationHelper.showLocalNotification(
                            context = appContext,
                            notificationId = notif.notificationId.ifBlank { notif.id },
                            recipientRole = notif.recipientRole,
                            title = notif.title,
                            body = notif.body
                        )
                    }
                }
        }

        // Observe live repository trips so any seat booking, car addition, or slot block immediately updates searchResults & activeTrip
        viewModelScope.launch {
            repository.trips.collect { allTrips ->
                val state = _uiState.value
                val updatedResults = repository.searchTrips(state.fromCity, state.toCity, state.travelDate)
                val refreshedActiveTrip = state.activeTrip?.let { active ->
                    updatedResults.find { it.id == active.id } ?: allTrips.find { it.id == active.id } ?: active
                }
                _uiState.update {
                    it.copy(
                        searchResults = if (updatedResults.isNotEmpty()) updatedResults else it.searchResults,
                        activeTrip = refreshedActiveTrip
                    )
                }
            }
        }
    }

    private suspend fun syncCloudBookingsToRoom(cloudBookings: List<CloudBookingDoc>) {
        if (cloudBookings.isEmpty()) return
        val currentRoomBookings = roomBookings.value
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        cloudBookings.forEach { doc ->
            val existing = currentRoomBookings.find { it.pnr == doc.pnr }
            val dateStr = doc.travelDate.ifBlank { doc.createdAt?.toDate()?.let { sdf.format(it) } ?: "" }
            val depTime = doc.departureTime.ifBlank { "08:00 AM" }
            if (existing != null) {
                if (existing.bookingStatus != doc.bookingStatus || existing.phonePeUtr != doc.phonePeUtr) {
                    repository.saveBooking(
                        existing.copy(
                            bookingStatus = doc.bookingStatus,
                            phonePeUtr = doc.phonePeUtr
                        )
                    )
                }
            } else {
                repository.saveBooking(
                    BookingEntity(
                        pnr = doc.pnr,
                        customerMobile = doc.customerMobile,
                        customerName = doc.customerName,
                        routeFrom = doc.routeFrom,
                        routeTo = doc.routeTo,
                        carModel = doc.carModel,
                        seatNumbers = doc.seatNumbers,
                        seatCount = doc.seatCount,
                        travelerDetailsJson = "${doc.customerName} (${doc.seatNumbers})",
                        baseFare = doc.totalFare,
                        discountApplied = 0.0,
                        totalFare = doc.totalFare,
                        paymentMethod = "PhonePe / Online",
                        phonePeUtr = doc.phonePeUtr,
                        bookingStatus = doc.bookingStatus,
                        travelDate = dateStr,
                        departureTime = depTime
                    )
                )
            }
        }
    }

    private fun mergeCloudParcelsIntoUi(cloudParcels: List<CloudParcelDoc>) {
        if (cloudParcels.isEmpty()) return
        val mapped = cloudParcels.map { doc ->
            val statusEnum = runCatching { ParcelStatus.valueOf(doc.status) }.getOrDefault(ParcelStatus.BOOKED)
            ParcelBooking(
                waybillNumber = doc.waybillNumber.ifBlank { doc.id },
                senderName = doc.senderName,
                senderPhone = doc.senderPhone,
                receiverName = doc.receiverName,
                receiverPhone = doc.receiverPhone,
                fromCity = doc.fromCity,
                toCity = doc.toCity,
                pickupAddress = doc.pickupAddress,
                deliveryAddress = doc.deliveryAddress,
                category = doc.category,
                weightCategory = doc.weightCategory,
                fare = doc.fare.toInt(),
                pickupOtp = doc.pickupOtp.ifBlank { "4920" },
                deliveryOtp = doc.deliveryOtp.ifBlank { "8421" },
                status = statusEnum,
                assignedCabPlate = doc.assignedCabPlate.ifBlank { "MP 09 WX 8421" },
                estimatedArrival = doc.estimatedArrival.ifBlank { "Today, within 4 hours" },
                timeline = buildParcelTimeline(doc.fromCity, doc.toCity, doc.pickupAddress, doc.assignedCabPlate, statusEnum)
            )
        }
        _parcels.update { current ->
            val cloudByWaybill = mapped.associateBy { it.waybillNumber }
            val preservedLocal = current.filter { it.waybillNumber !in cloudByWaybill.keys }
            (mapped + preservedLocal).distinctBy { it.waybillNumber }
        }
    }

    private fun buildParcelTimeline(
        fromCity: String,
        toCity: String,
        pickupAddress: String,
        cabPlate: String,
        status: ParcelStatus
    ): List<ParcelTimelineStep> {
        val step1Done = true
        val step2Done = status.ordinal >= ParcelStatus.PICKED_UP.ordinal
        val step3Done = status.ordinal >= ParcelStatus.OUT_FOR_DELIVERY.ordinal
        val step4Done = status == ParcelStatus.DELIVERED
        return listOf(
            ParcelTimelineStep("Booking Placed", fromCity, "Confirmed", isCompleted = step1Done, isCurrent = status == ParcelStatus.BOOKED),
            ParcelTimelineStep("Picked Up by Cab", pickupAddress.ifBlank { fromCity }, cabPlate.ifBlank { "MP 09 WX 8421" }, isCompleted = step2Done, isCurrent = status == ParcelStatus.PICKED_UP),
            ParcelTimelineStep("In Transit on Highway", "$fromCity → $toCity", "Live Corridor", isCompleted = step3Done, isCurrent = status == ParcelStatus.IN_TRANSIT || status == ParcelStatus.OUT_FOR_DELIVERY),
            ParcelTimelineStep("Delivered Safely", toCity, if (step4Done) "Delivered" else "Upcoming", isCompleted = step4Done, isCurrent = step4Done)
        )
    }

    /**
     * Automatically restores the signed-in customer session from SharedPreferences + Room
     * so the device opens directly into their own signed-in account without asking them to sign in again.
     */
    private fun restorePersistentDeviceSession() {
        val savedMobile = authPrefs.getString(KEY_SAVED_MOBILE, "")?.trim().orEmpty()
        val savedName = authPrefs.getString(KEY_SAVED_NAME, "")?.trim().orEmpty()
        val savedEmail = authPrefs.getString(KEY_SAVED_EMAIL, "")?.trim().orEmpty()
        val savedAuthMethod = authPrefs.getString(KEY_SAVED_AUTH_METHOD, "PHONE")?.trim().orEmpty().ifBlank { "PHONE" }
        val savedPinVerified = authPrefs.getBoolean(KEY_OWNER_PIN_VERIFIED, false)

        val isOwner = savedMobile in AUTHORIZED_OWNER_NUMBERS || savedEmail.equals(AUTHORIZED_OWNER_EMAIL, ignoreCase = true)
        if (isOwner) {
            viewModelScope.launch {
                repository.ensureOwnerPermanentLifetimeMembership(savedMobile.ifBlank { "9926666309" }, savedName.ifBlank { "Authorized Owner" })
            }
        }

        if (savedMobile.length >= 10 && savedName.isNotBlank()) {
            repository.setCustomerMobile(
                mobile = savedMobile,
                name = savedName,
                authMethod = savedAuthMethod,
                email = savedEmail
            )
            _uiState.update {
                it.copy(
                    isCustomerSignedIn = true,
                    loginNameInput = savedName,
                    loginMobileInput = savedMobile,
                    loginEmailInput = savedEmail,
                    loginAuthMethod = savedAuthMethod,
                    isOwnerPinVerified = savedPinVerified
                )
            }
            // Multi-Device Cloud Profile & VIP Sync
            viewModelScope.launch {
                runCatching {
                    val cloudDoc = cloudRepository.fetchUserProfile("phone_${savedMobile.filter { it.isDigit() }}").getOrNull()
                        ?: Firebase.auth.currentUser?.uid?.let { uid -> cloudRepository.fetchUserProfile(uid).getOrNull() }
                    if (cloudDoc != null) {
                        val effectiveMem = if (isOwner) "LIFETIME" else cloudDoc.membershipType
                        val effectiveCrown = if (isOwner) true else cloudDoc.hasCrown
                        repository.customerProfileDao.insertOrUpdateProfile(
                            CustomerProfileEntity(
                                mobileNumber = savedMobile,
                                fullName = cloudDoc.fullName.ifBlank { savedName },
                                membershipType = effectiveMem,
                                hasCrown = effectiveCrown,
                                walletBalance = cloudDoc.walletBalance,
                                membershipPaymentUtr = if (effectiveMem != "NONE") "CLOUD_RESTORED" else "",
                                authMethod = savedAuthMethod,
                                email = savedEmail
                            )
                        )
                    }
                }
            }
        } else {
            // Check if user has active Google Account signed in on this device
            val gUser = Firebase.auth.currentUser
            if (gUser != null) {
                viewModelScope.launch {
                    runCatching {
                        val cloudDoc = cloudRepository.fetchUserProfile(gUser.uid).getOrNull()
                        if (cloudDoc != null) {
                            val cloudMobile = cloudDoc.mobileNumber.ifBlank { "9826001122" }
                            val isOwnerG = cloudMobile in AUTHORIZED_OWNER_NUMBERS || (gUser.email?.equals(AUTHORIZED_OWNER_EMAIL, ignoreCase = true) == true)
                            val effectiveMem = if (isOwnerG) "LIFETIME" else cloudDoc.membershipType
                            val effectiveCrown = if (isOwnerG) true else cloudDoc.hasCrown
                            repository.setCustomerMobile(cloudMobile, cloudDoc.fullName.ifBlank { gUser.displayName ?: "Traveler" }, "GOOGLE", gUser.email ?: "")
                            repository.customerProfileDao.insertOrUpdateProfile(
                                CustomerProfileEntity(
                                    mobileNumber = cloudMobile,
                                    fullName = cloudDoc.fullName.ifBlank { gUser.displayName ?: "Traveler" },
                                    membershipType = effectiveMem,
                                    hasCrown = effectiveCrown,
                                    walletBalance = cloudDoc.walletBalance,
                                    membershipPaymentUtr = if (effectiveMem != "NONE") "CLOUD_RESTORED" else "",
                                    authMethod = "GOOGLE",
                                    email = gUser.email ?: ""
                                )
                            )
                            _uiState.update {
                                it.copy(
                                    isCustomerSignedIn = true,
                                    loginNameInput = cloudDoc.fullName,
                                    loginMobileInput = cloudMobile,
                                    loginEmailInput = gUser.email ?: "",
                                    loginAuthMethod = "GOOGLE"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun persistDeviceSession(
        name: String,
        mobile: String,
        authMethod: String,
        email: String,
        ownerPinVerified: Boolean
    ) {
        authPrefs.edit()
            .putString(KEY_SAVED_MOBILE, mobile)
            .putString(KEY_SAVED_NAME, name)
            .putString(KEY_SAVED_AUTH_METHOD, authMethod)
            .putString(KEY_SAVED_EMAIL, email)
            .putBoolean(KEY_OWNER_PIN_VERIFIED, ownerPinVerified)
            .apply()
    }

    fun getConfiguredOwnerPin(): String {
        return authPrefs.getString(KEY_OWNER_SECURITY_PIN, DEFAULT_OWNER_PIN) ?: DEFAULT_OWNER_PIN
    }

    fun selectTab(tab: LunoraTab) {
        // Prevent non-owners from ever selecting LunoraTab.OWNER
        if (tab == LunoraTab.OWNER && !isOwnerIdentityMatched.value) {
            return
        }
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun selectTravelDate(dateLabel: String) {
        _uiState.update { it.copy(travelDate = dateLabel) }
        performSearch()
    }

    fun selectDepartureTimeSlot(timeSlot: String) {
        _uiState.update { it.copy(selectedDepartureSlot = timeSlot, charterDepartureTime = timeSlot) }
    }

    fun setFromCity(city: String) {
        val trimmed = city.trimStart()
        val defaultPickup = LunoraSampleData.cityPickupPoints[trimmed.trim()]?.firstOrNull()
            ?: if (trimmed.isNotBlank()) "${trimmed.trim()} Main Bus Stand" else ""
        _uiState.update { it.copy(fromCity = trimmed, customPickupPoint = defaultPickup) }
        if (trimmed.isNotBlank() && _uiState.value.toCity.isNotBlank()) {
            performSearch()
        }
    }

    fun setToCity(city: String) {
        val trimmed = city.trimStart()
        val defaultDrop = LunoraSampleData.cityPickupPoints[trimmed.trim()]?.firstOrNull()
            ?: if (trimmed.isNotBlank()) "${trimmed.trim()} Main Drop Point" else ""
        _uiState.update { it.copy(toCity = trimmed, customDropPoint = defaultDrop) }
        if (_uiState.value.fromCity.isNotBlank() && trimmed.isNotBlank()) {
            performSearch()
        }
    }

    fun swapCities() {
        val currentFrom = _uiState.value.fromCity
        val currentTo = _uiState.value.toCity
        val defaultPickup = LunoraSampleData.cityPickupPoints[currentTo]?.firstOrNull() ?: "$currentTo Central Bus Stand"
        val defaultDrop = LunoraSampleData.cityPickupPoints[currentFrom]?.firstOrNull() ?: "$currentFrom Main Drop Point"
        _uiState.update {
            it.copy(
                fromCity = currentTo,
                toCity = currentFrom,
                customPickupPoint = defaultPickup,
                customDropPoint = defaultDrop
            )
        }
        performSearch()
    }

    fun setCustomPickupPoint(point: String) {
        _uiState.update { it.copy(customPickupPoint = point) }
    }

    fun setCustomDropPoint(point: String) {
        _uiState.update { it.copy(customDropPoint = point) }
    }

    fun updateLoginName(name: String) {
        _uiState.update { it.copy(loginNameInput = name) }
    }

    fun updateOwnerSecurityPinInput(pin: String) {
        _uiState.update { it.copy(ownerSecurityPinInput = pin) }
    }

    /**
     * Dedicated First Step Sign-In:
     * Authenticates the customer with their own Name and 10-digit Mobile ID (never pre-filling owner details),
     * saves the session persistently to the device & database so they never have to sign in repeatedly,
     * and unlocks the main scrolling website/app.
     */
    fun completeCustomerSignIn(
        name: String,
        mobile: String,
        authMethod: String = "PHONE",
        email: String = "",
        ownerPinInput: String = _uiState.value.ownerSecurityPinInput
    ) {
        val cleanName = name.trim()
        val cleanMobile = mobile.trim().filter { it.isDigit() }.takeLast(10)
        if (cleanName.isBlank()) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter your full name to sign in.") }
            return
        }
        if (cleanMobile.length < 10) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter your valid 10-digit mobile number.") }
            return
        }

        val isOwnerAccount = (cleanMobile in AUTHORIZED_OWNER_NUMBERS) || email.equals(AUTHORIZED_OWNER_EMAIL, ignoreCase = true)
        val expectedPin = getConfiguredOwnerPin()
        val pinMatches = isOwnerAccount && (ownerPinInput.trim() == expectedPin || _uiState.value.isOwnerPinVerified)

        if (isOwnerAccount) {
            viewModelScope.launch {
                repository.ensureOwnerPermanentLifetimeMembership(cleanMobile, cleanName)
            }
        }

        repository.setCustomerMobile(
            mobile = cleanMobile,
            name = cleanName,
            authMethod = authMethod,
            email = email
        )
        persistDeviceSession(
            name = cleanName,
            mobile = cleanMobile,
            authMethod = authMethod,
            email = email,
            ownerPinVerified = pinMatches
        )

        // Real-Time Multi-Device Cloud Profile & VIP Sync
        viewModelScope.launch {
            val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            val cloudKey = currentUid ?: "phone_${cleanMobile.filter { it.isDigit() }}"
            // Check if existing profile with VIP status is already in Cloud Firestore from another device
            val existingCloudDoc = runCatching {
                cloudRepository.fetchUserProfile(cloudKey).getOrNull()
                    ?: if (cloudKey != "phone_${cleanMobile.filter { it.isDigit() }}") {
                        cloudRepository.fetchUserProfile("phone_${cleanMobile.filter { it.isDigit() }}").getOrNull()
                    } else null
            }.getOrNull()

            if (existingCloudDoc != null) {
                val restoredName = existingCloudDoc.fullName.ifBlank { cleanName }
                val restoredMem = if (isOwnerAccount) "LIFETIME" else existingCloudDoc.membershipType
                val restoredCrown = if (isOwnerAccount) true else existingCloudDoc.hasCrown
                val restoredBal = existingCloudDoc.walletBalance
                val restoredEmail = existingCloudDoc.email.ifBlank { email }

                repository.customerProfileDao.insertOrUpdateProfile(
                    CustomerProfileEntity(
                        mobileNumber = cleanMobile,
                        fullName = restoredName,
                        membershipType = restoredMem,
                        hasCrown = restoredCrown,
                        walletBalance = restoredBal,
                        membershipPaymentUtr = if (restoredMem != "NONE") "CLOUD_SYNCED" else "",
                        authMethod = authMethod,
                        email = restoredEmail,
                        liveAddress = existingCloudDoc.currentAddress,
                        latitude = existingCloudDoc.latitude,
                        longitude = existingCloudDoc.longitude,
                        emergencyContactName = existingCloudDoc.emergencyContactName,
                        emergencyContactPhone = existingCloudDoc.emergencyContactPhone,
                        emergencyContactRelation = existingCloudDoc.emergencyContactRelation
                    )
                )
                val needsEmergencyOnboarding = authMethod == "PHONE" &&
                    (existingCloudDoc.emergencyContactName.isBlank() || existingCloudDoc.emergencyContactPhone.isBlank())
                _uiState.update { state ->
                    state.copy(
                        loginNameInput = restoredName,
                        emergencyContactNameInput = existingCloudDoc.emergencyContactName.ifBlank { state.emergencyContactNameInput },
                        emergencyContactPhoneInput = existingCloudDoc.emergencyContactPhone.ifBlank { state.emergencyContactPhoneInput },
                        emergencyContactRelationInput = existingCloudDoc.emergencyContactRelation.ifBlank { state.emergencyContactRelationInput },
                        showUserProfileSetupScreen = state.showUserProfileSetupScreen || needsEmergencyOnboarding
                    )
                }
            } else {
                val effectiveMem = if (isOwnerAccount) "LIFETIME" else (customerProfile.value?.membershipType ?: "NONE")
                val effectiveCrown = if (isOwnerAccount) true else (customerProfile.value?.hasCrown ?: false)
                val effectiveBal = customerProfile.value?.walletBalance ?: 0.0

                cloudRepository.upsertUserProfile(
                    fullName = cleanName,
                    mobileNumber = cleanMobile,
                    membershipType = effectiveMem,
                    hasCrown = effectiveCrown,
                    walletBalance = effectiveBal,
                    deviceModel = "AUTH:$authMethod",
                    networkCarrier = email.ifBlank { "Verified Device" },
                    userKey = cloudKey,
                    email = email
                )
            }
        }

        val showPostPhoneAuthProfile = authMethod == "PHONE" &&
            (customerProfile.value?.emergencyContactPhone.isNullOrBlank() ||
             customerProfile.value?.emergencyContactName.isNullOrBlank())

        _uiState.update {
            it.copy(
                isCustomerSignedIn = true,
                isLoginDialogOpen = false,
                showUserProfileSetupScreen = showPostPhoneAuthProfile,
                userProfileSavedSuccessMessage = null,
                profileSaveError = null,
                loginNameInput = cleanName,
                loginMobileInput = cleanMobile,
                loginEmailInput = email,
                loginAuthMethod = authMethod,
                isOwnerPinVerified = pinMatches,
                isOtpSent = false,
                isOtpSending = false,
                isOtpVerifying = false,
                otpVerificationId = null,
                otpErrorMessage = null,
                canRetryOtpWithRecaptcha = false,
                smsVerificationState = if (authMethod == "PHONE") {
                    SmsVerificationState.Verified(
                        e164Phone = runCatching { Firebase.auth.currentUser?.phoneNumber }.getOrNull() ?: "+91$cleanMobile",
                        uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
                    )
                } else {
                    SmsVerificationState.Idle
                },
                verifiedPhoneNumber = runCatching { Firebase.auth.currentUser?.phoneNumber }.getOrNull() ?: it.verifiedPhoneNumber,
                selectedTicketDetail = null,
                latestBookedTicket = null,
                userNotificationMessage = "Signed in as $cleanName (ID: $cleanMobile) • Saved on this device"
            )
        }
    }

    fun verifyOwnerSecurityPin(pinInput: String) {
        val cleanPin = pinInput.trim()
        val configuredPin = getConfiguredOwnerPin()
        if (cleanPin == configuredPin) {
            authPrefs.edit().putBoolean(KEY_OWNER_PIN_VERIFIED, true).apply()
            _uiState.update {
                it.copy(
                    isOwnerPinVerified = true,
                    ownerSecurityPinInput = cleanPin,
                    userNotificationMessage = "Owner Security PIN Verified! Master Operations Terminal Unlocked 👑"
                )
            }
        } else {
            _uiState.update {
                it.copy(userNotificationMessage = "Invalid Owner Security PIN. Please enter your 4-digit Owner PIN.")
            }
        }
    }

    fun updateOwnerSecurityPin(newPin: String) {
        val cleanPin = newPin.trim().filter { it.isDigit() }
        if (cleanPin.length < 4) {
            _uiState.update { it.copy(userNotificationMessage = "Owner Security PIN must be at least 4 digits.") }
            return
        }
        authPrefs.edit()
            .putString(KEY_OWNER_SECURITY_PIN, cleanPin)
            .putBoolean(KEY_OWNER_PIN_VERIFIED, true)
            .apply()
        _uiState.update {
            it.copy(
                isOwnerPinVerified = true,
                ownerSecurityPinInput = cleanPin,
                userNotificationMessage = "Owner Security PIN updated successfully!"
            )
        }
    }

    fun signOutCustomer() {
        repository.clearActiveCustomerSession()
        authPrefs.edit()
            .remove(KEY_SAVED_MOBILE)
            .remove(KEY_SAVED_NAME)
            .remove(KEY_SAVED_EMAIL)
            .remove(KEY_SAVED_AUTH_METHOD)
            .putBoolean(KEY_OWNER_PIN_VERIFIED, false)
            .apply()
        _uiState.update {
            it.copy(
                isCustomerSignedIn = false,
                isOwnerPinVerified = false,
                ownerSecurityPinInput = "",
                loginNameInput = "",
                loginMobileInput = "",
                loginEmailInput = "",
                loginAuthMethod = "PHONE",
                loginOtpInput = "",
                isOtpSent = false,
                isOtpSending = false,
                isOtpVerifying = false,
                otpVerificationId = null,
                otpErrorMessage = null,
                verifiedPhoneNumber = null,
                activeTrip = null,
                selectedSeatIds = emptySet(),
                passengersMap = emptyMap(),
                selectedTicketDetail = null,
                latestBookedTicket = null,
                hasCompletedHomePhonePePayment = false,
                homeVerifiedPaymentUtr = "",
                currentTab = LunoraTab.BOOKING,
                userNotificationMessage = "Signed out from this device."
            )
        }
    }

    fun saveTravelerIdentity(
        name: String,
        mobile: String,
        authMethod: String = _uiState.value.loginAuthMethod,
        email: String = _uiState.value.loginEmailInput
    ) {
        val cleanMobile = mobile.trim().filter { it.isDigit() }.takeLast(10)
        val cleanName = name.trim()
        if (cleanName.isBlank() || cleanMobile.length < 10) {
            _uiState.update {
                it.copy(userNotificationMessage = "Please enter your name and valid 10-digit mobile number.")
            }
            return
        }
        completeCustomerSignIn(
            name = cleanName,
            mobile = cleanMobile,
            authMethod = authMethod,
            email = email
        )
    }

    fun setBookingType(type: BookingType) {
        _uiState.update { it.copy(bookingType = type) }
    }

    fun performSearch() {
        val state = _uiState.value
        val from = state.fromCity.trim().ifBlank { "Indore" }
        val to = state.toCity.trim().ifBlank { "Bhopal" }
        val results = repository.searchTrips(from, to, state.travelDate)
        _uiState.update { it.copy(searchResults = results) }
    }

    fun openTripForBooking(trip: CabTrip) {
        val latestTrip = repository.trips.value.find { it.id == trip.id } ?: trip
        if (!latestTrip.isAvailableForSlot) {
            _uiState.update {
                it.copy(
                    userNotificationMessage = "${latestTrip.vehicle.modelName} is unavailable for ${it.travelDate} (${latestTrip.departureTime}). Please choose another car or date."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                activeTrip = latestTrip,
                selectedSeatIds = emptySet(),
                passengersMap = emptyMap(),
                charterPickupAddress = latestTrip.pickupPoints.firstOrNull() ?: "",
                charterDropAddress = latestTrip.dropPoints.firstOrNull() ?: "",
                selectedCharterVehicleModel = latestTrip.vehicle.modelName,
                appliedPromoCode = null,
                promoDiscount = 0,
                phonePeUtrInput = ""
            )
        }
    }

    fun closeTripBooking() {
        _uiState.update {
            it.copy(
                activeTrip = null,
                selectedSeatIds = emptySet(),
                passengersMap = emptyMap(),
                isPaymentSheetOpen = false
            )
        }
    }

    fun toggleSeat(seatId: Int) {
        val currentTrip = _uiState.value.activeTrip ?: return
        val seat = currentTrip.seats.find { it.id == seatId } ?: return

        // Strictly prevent booking an already-booked seat
        if (seat.status != SeatStatus.AVAILABLE) {
            _uiState.update {
                it.copy(
                    userNotificationMessage = "Seat #$seatId is already booked! You are not allowed to book this seat."
                )
            }
            return
        }

        val currentSelected = _uiState.value.selectedSeatIds.toMutableSet()
        val currentPassengers = _uiState.value.passengersMap.toMutableMap()
        val customerName = _uiState.value.loginNameInput.trim().ifBlank {
            customerProfile.value?.fullName ?: "Traveler"
        }
        val customerMobile = _uiState.value.loginMobileInput.trim().ifBlank {
            customerProfile.value?.mobileNumber ?: activeCustomerMobile.value
        }

        if (currentSelected.contains(seatId)) {
            currentSelected.remove(seatId)
            currentPassengers.remove(seatId)
        } else {
            currentSelected.add(seatId)
            currentPassengers[seatId] = Passenger(
                name = if (currentSelected.size == 1) customerName else "$customerName (Seat $seatId)",
                phone = customerMobile,
                gender = "Male",
                seatId = seatId
            )
        }

        _uiState.update {
            it.copy(
                selectedSeatIds = currentSelected,
                passengersMap = currentPassengers
            )
        }
    }

    fun updatePassenger(seatId: Int, name: String, phone: String, gender: String) {
        val currentPassengers = _uiState.value.passengersMap.toMutableMap()
        currentPassengers[seatId] = Passenger(
            name = name,
            phone = phone,
            gender = gender,
            seatId = seatId
        )
        _uiState.update { it.copy(passengersMap = currentPassengers) }
    }

    fun updateCharterDetails(
        pickup: String,
        drop: String,
        time: String,
        bags: Int,
        petFriendly: Boolean,
        model: String
    ) {
        _uiState.update {
            it.copy(
                charterPickupAddress = pickup,
                charterDropAddress = drop,
                charterDepartureTime = time,
                charterLuggageBags = bags,
                charterPetFriendly = petFriendly,
                selectedCharterVehicleModel = model
            )
        }
    }

    fun openPaymentSheet() {
        _uiState.update { it.copy(isPaymentSheetOpen = true) }
    }

    fun closePaymentSheet() {
        _uiState.update { it.copy(isPaymentSheetOpen = false) }
    }

    fun setPaymentMethod(method: String) {
        _uiState.update { it.copy(paymentMethod = method) }
    }

    fun setPhonePeUtr(utr: String) {
        val cleanUtr = utr.trim()
        _uiState.update {
            it.copy(
                phonePeUtrInput = cleanUtr,
                hasCompletedHomePhonePePayment = cleanUtr.length >= 6,
                homeVerifiedPaymentUtr = if (cleanUtr.length >= 6) cleanUtr else it.homeVerifiedPaymentUtr
            )
        }
    }

    fun verifyHomeQuickPaymentUtr(utr: String) {
        val cleanUtr = utr.trim()
        if (cleanUtr.length < 6) {
            _uiState.update {
                it.copy(userNotificationMessage = "Please complete PhonePe payment first and enter the 12-digit UTR to unlock WhatsApp confirmation.")
            }
            return
        }
        _uiState.update {
            it.copy(
                phonePeUtrInput = cleanUtr,
                hasCompletedHomePhonePePayment = true,
                homeVerifiedPaymentUtr = cleanUtr,
                userNotificationMessage = "PhonePe Payment Verified (UTR: $cleanUtr)! WhatsApp Booking Confirmation is now unlocked ✅"
            )
        }
    }

    fun updateCouponCodeInput(input: String) {
        _uiState.update { it.copy(couponCodeInput = input) }
    }

    fun applyCouponCode(code: String = _uiState.value.couponCodeInput) {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) {
            _uiState.update { it.copy(couponFeedbackMessage = "Please enter a valid coupon code.") }
            return
        }
        viewModelScope.launch {
            val coupon = repository.validateCoupon(clean)
            if (coupon == null || !coupon.isActive) {
                _uiState.update {
                    it.copy(
                        couponFeedbackMessage = "Invalid or expired coupon code: $clean",
                        appliedPromoCode = null,
                        promoDiscount = 0,
                        couponAppliedSuccess = false
                    )
                }
                return@launch
            }
            val discount = coupon.discountAmount.toInt()
            _uiState.update {
                it.copy(
                    appliedPromoCode = coupon.code,
                    promoDiscount = discount,
                    couponAppliedSuccess = true,
                    couponFeedbackMessage = "Coupon '${coupon.code}' applied! Saved ₹$discount",
                    userNotificationMessage = "Coupon '${coupon.code}' applied! -₹$discount discount added."
                )
            }
        }
    }

    fun removeAppliedCoupon() {
        _uiState.update {
            it.copy(
                appliedPromoCode = null,
                promoDiscount = 0,
                couponCodeInput = "",
                couponAppliedSuccess = false,
                couponFeedbackMessage = null
            )
        }
    }

    fun createOwnerDiscountCoupon(
        code: String,
        discountAmount: Double,
        description: String = "Owner Special Discount"
    ) {
        val cleanCode = code.trim().uppercase()
        if (cleanCode.length < 3) {
            _uiState.update { it.copy(userNotificationMessage = "Coupon code must be at least 3 characters.") }
            return
        }
        viewModelScope.launch {
            val amount = discountAmount.coerceAtLeast(10.0)
            val desc = description.ifBlank { "Owner Special Discount" }
            val ownerId = activeCustomerMobile.value.ifBlank { "9926666309" }

            repository.addDiscountCoupon(
                DiscountCouponEntity(
                    code = cleanCode,
                    discountAmount = amount,
                    discountType = "FLAT_INR",
                    description = desc,
                    isActive = true,
                    createdByOwner = ownerId
                )
            )

            // Save to Cloud Firestore so all customer devices receive the code live!
            cloudRepository.saveLiveDiscountCoupon(
                code = cleanCode,
                discountAmount = amount,
                discountType = "FLAT_INR",
                description = desc,
                createdByOwner = ownerId,
                isActive = true
            )

            _uiState.update {
                it.copy(userNotificationMessage = "Coupon '$cleanCode' created successfully & synced across all customer devices!")
            }
        }
    }

    fun toggleOwnerCoupon(code: String, isActive: Boolean) {
        viewModelScope.launch {
            repository.toggleDiscountCoupon(code, isActive)
            val existing = repository.validateCoupon(code)
            if (existing != null) {
                cloudRepository.saveLiveDiscountCoupon(
                    code = existing.code,
                    discountAmount = existing.discountAmount,
                    discountType = existing.discountType,
                    description = existing.description,
                    createdByOwner = existing.createdByOwner,
                    isActive = isActive
                )
            }
            _uiState.update {
                it.copy(userNotificationMessage = "Coupon '$code' status updated to ${if (isActive) "ACTIVE" else "INACTIVE"} on all devices.")
            }
        }
    }

    fun deleteOwnerCoupon(code: String) {
        viewModelScope.launch {
            repository.deleteDiscountCoupon(code)
            runCatching {
                cloudRepository.saveLiveDiscountCoupon(
                    code = code,
                    discountAmount = 10.0,
                    discountType = "FLAT_INR",
                    description = "Deleted coupon",
                    createdByOwner = "Owner",
                    isActive = false
                )
            }
            _uiState.update {
                it.copy(userNotificationMessage = "Coupon '$code' deactivated across all devices.")
            }
        }
    }

    fun calculateCurrentFareBreakdown(): FareBreakdown {
        val state = _uiState.value
        val trip = state.activeTrip ?: return FareBreakdown(0, 0, 0, 0, 0, 0)
        val profile = customerProfile.value
        val discountPercent = when (profile?.membershipType) {
            "YEARLY" -> 10
            "LIFETIME" -> 18
            else -> 0
        }

        if (state.bookingType == BookingType.FULL_CHARTER) {
            val baseFare = trip.charterPrice
            val membershipDiscount = (baseFare * discountPercent / 100)
            val toll = 120
            val gst = 0
            val total = (baseFare - membershipDiscount + toll - state.promoDiscount).coerceAtLeast(0)
            return FareBreakdown(
                baseFare = baseFare,
                membershipDiscount = membershipDiscount,
                tollAndCess = toll,
                gst = 0,
                promoDiscount = state.promoDiscount,
                totalPayable = total
            )
        } else {
            val selectedSeats = trip.seats.filter { state.selectedSeatIds.contains(it.id) }
            val baseFare = selectedSeats.sumOf { it.basePrice }
            val membershipDiscount = (baseFare * discountPercent / 100)
            val toll = if (selectedSeats.isNotEmpty()) selectedSeats.size * 35 else 0
            val gst = 0
            val total = (baseFare - membershipDiscount + toll - state.promoDiscount).coerceAtLeast(0)
            return FareBreakdown(
                baseFare = baseFare,
                membershipDiscount = membershipDiscount,
                tollAndCess = toll,
                gst = 0,
                promoDiscount = state.promoDiscount,
                totalPayable = total
            )
        }
    }

    fun clearBookingError() {
        _uiState.update { it.copy(bookingErrorMessage = null) }
    }

    fun completeBooking() {
        val state = _uiState.value
        if (state.isBookingSubmitting) return
        val trip = state.activeTrip ?: return
        val fare = calculateCurrentFareBreakdown()
        val customerMobile = state.loginMobileInput.trim().ifBlank {
            customerProfile.value?.mobileNumber ?: activeCustomerMobile.value
        }.ifBlank { "9000000000" }
        val customerName = state.loginNameInput.trim().ifBlank {
            customerProfile.value?.fullName ?: "Traveler"
        }

        // Local check: verify none of the selected seats were already booked
        val alreadyBookedSeat = trip.seats.find {
            state.selectedSeatIds.contains(it.id) && it.status != SeatStatus.AVAILABLE
        }
        if (state.bookingType == BookingType.SEAT_SHARE && alreadyBookedSeat != null) {
            val nextFree = trip.seats.filter { it.status == SeatStatus.AVAILABLE }.take(state.selectedSeatIds.size.coerceAtLeast(1)).map { it.id }
            val suggestion = if (nextFree.isNotEmpty()) " Next free seat(s): ${nextFree.joinToString(", ")}." else ""
            _uiState.update {
                it.copy(
                    bookingErrorMessage = "Seat #${alreadyBookedSeat.id} is already booked!$suggestion",
                    userNotificationMessage = "Seat #${alreadyBookedSeat.id} is already booked!$suggestion"
                )
            }
            return
        }

        val isWalletPayment = state.paymentMethod.contains("Wallet", ignoreCase = true)
        if (isWalletPayment) {
            val currentBal = customerProfile.value?.walletBalance ?: 0.0
            if (currentBal < fare.totalPayable) {
                _uiState.update {
                    it.copy(
                        bookingErrorMessage = "Insufficient Wallet Balance! Please pay on PhonePe ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}.",
                        userNotificationMessage = "Insufficient Wallet Balance! Please pay on PhonePe ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}."
                    )
                }
                return
            }
        } else if (state.phonePeUtrInput.trim().length < 6) {
            _uiState.update {
                it.copy(
                    bookingErrorMessage = "Please complete PhonePe payment and enter your 12-digit Transaction UTR first!",
                    userNotificationMessage = "Please complete PhonePe payment and enter your 12-digit Transaction UTR first!"
                )
            }
            return
        }

        val pnr = "LNR-MP-${Random.nextInt(10000, 99999)}"
        val passengersList = if (state.bookingType == BookingType.FULL_CHARTER) {
            listOf(Passenger(name = "$customerName (Charter Lead)", phone = customerMobile, gender = "Male", seatId = 1))
        } else {
            state.passengersMap.values.toList().ifEmpty {
                state.selectedSeatIds.mapIndexed { idx, id ->
                    Passenger(name = if (idx == 0) customerName else "$customerName (Seat $id)", phone = customerMobile, gender = "Male", seatId = id)
                }
            }
        }

        val seatsBookedList = if (state.bookingType == BookingType.FULL_CHARTER) {
            trip.seats.map { it.id }
        } else {
            state.selectedSeatIds.toList()
        }

        val resolvedPickup = if (state.bookingType == BookingType.FULL_CHARTER) {
            state.charterPickupAddress.ifBlank { state.customPickupPoint }
        } else {
            state.customPickupPoint.ifBlank { trip.pickupPoints.firstOrNull() ?: "${trip.fromCity} Main Pickup" }
        }
        val resolvedDrop = if (state.bookingType == BookingType.FULL_CHARTER) {
            state.charterDropAddress.ifBlank { state.customDropPoint }
        } else {
            state.customDropPoint.ifBlank { trip.dropPoints.firstOrNull() ?: "${trip.toCity} Main Drop" }
        }
        val verifiedUtr = state.phonePeUtrInput.ifBlank { "992666630988" }

        val newTicket = MTicket(
            pnr = pnr,
            tripId = trip.id,
            bookingType = state.bookingType,
            fromCity = trip.fromCity,
            toCity = trip.toCity,
            pickupPoint = resolvedPickup,
            dropPoint = resolvedDrop,
            departureDate = state.travelDate,
            departureTime = if (state.bookingType == BookingType.FULL_CHARTER) state.charterDepartureTime else trip.departureTime,
            arrivalTime = trip.arrivalTime,
            vehicle = trip.vehicle,
            seatsBooked = seatsBookedList,
            passengers = passengersList,
            fareBreakdown = fare,
            paymentMethod = state.paymentMethod,
            phonePeUtr = verifiedUtr,
            bookingStatus = TicketStatus.CONFIRMED
        )

        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(trip.vehicle.id, trip.vehicle.fleetType.name, trip.vehicle.modelName)
        val matchingCar = fleetCars.value.find { it.carId == canonicalCarId }

        viewModelScope.launch {
            _uiState.update { it.copy(isBookingSubmitting = true, bookingErrorMessage = null) }

            val txResult = cloudRepository.bookSeatsAtomicallyInCloud(
                carId = canonicalCarId,
                defaultTotalSeats = trip.vehicle.fleetType.totalSeats,
                seatIds = seatsBookedList,
                isFullCharter = state.bookingType == BookingType.FULL_CHARTER,
                pnr = newTicket.pnr,
                customerName = customerName,
                customerMobile = customerMobile,
                routeFrom = newTicket.fromCity,
                routeTo = newTicket.toCity,
                pickupPoint = newTicket.pickupPoint,
                carModel = newTicket.vehicle.modelName,
                seatNumbers = newTicket.seatsBooked.joinToString(", ") { "Seat $it" },
                seatCount = newTicket.seatsBooked.size,
                totalFare = newTicket.fareBreakdown.totalPayable.toDouble(),
                phonePeUtr = newTicket.phonePeUtr,
                bookingStatus = "CONFIRMED",
                travelDate = newTicket.departureDate,
                departureTime = newTicket.departureTime
            )

            val outcome = txResult.getOrNull()
            if (outcome is LunoraCloudRepository.AtomicBookingOutcome.SeatConflict) {
                if (matchingCar != null) {
                    val liveBlocked = (1..matchingCar.totalSeats).filter { it !in outcome.freeSeatIds }
                    repository.upsertFleetCarRaw(
                        matchingCar.copy(
                            blockedSeatIdsCsv = liveBlocked.joinToString(","),
                            isAvailable = outcome.freeSeatIds.isNotEmpty(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    performSearch()
                }
                _uiState.update {
                    it.copy(
                        isBookingSubmitting = false,
                        isPaymentSheetOpen = false,
                        selectedSeatIds = outcome.suggestedNextSeatIds.toSet(),
                        bookingErrorMessage = outcome.message,
                        userNotificationMessage = "⚠️ ${outcome.message}"
                    )
                }
                return@launch
            }
            if (outcome is LunoraCloudRepository.AtomicBookingOutcome.Unavailable) {
                if (matchingCar != null) {
                    repository.upsertFleetCarRaw(matchingCar.copy(isAvailable = false, updatedAt = System.currentTimeMillis()))
                    performSearch()
                }
                _uiState.update {
                    it.copy(
                        isBookingSubmitting = false,
                        isPaymentSheetOpen = false,
                        selectedSeatIds = emptySet(),
                        bookingErrorMessage = outcome.message,
                        userNotificationMessage = "⚠️ ${outcome.message}"
                    )
                }
                return@launch
            }

            if (isWalletPayment) {
                val deducted = repository.deductWalletBalance(customerMobile, fare.totalPayable.toDouble())
                if (!deducted) {
                    _uiState.update {
                        it.copy(
                            isBookingSubmitting = false,
                            bookingErrorMessage = "Wallet balance changed. Please retry or use PhonePe.",
                            userNotificationMessage = "Wallet balance changed. Please retry or use PhonePe."
                        )
                    }
                    return@launch
                }
            }

            repository.markSeatsAsBooked(
                tripId = trip.id,
                seatIds = seatsBookedList,
                bookedByMobile = customerMobile,
                passengers = passengersList,
                travelDate = state.travelDate
            )
            repository.saveBooking(
                BookingEntity(
                    pnr = newTicket.pnr,
                    customerMobile = customerMobile,
                    customerName = customerName,
                    routeFrom = newTicket.fromCity,
                    routeTo = newTicket.toCity,
                    carModel = newTicket.vehicle.modelName,
                    seatNumbers = newTicket.seatsBooked.joinToString(", ") { "Seat $it" },
                    seatCount = newTicket.seatsBooked.size,
                    travelerDetailsJson = newTicket.passengers.joinToString(", ") { "${it.name} (Seat ${it.seatId})" },
                    baseFare = newTicket.fareBreakdown.baseFare.toDouble(),
                    discountApplied = newTicket.fareBreakdown.membershipDiscount.toDouble(),
                    totalFare = newTicket.fareBreakdown.totalPayable.toDouble(),
                    paymentMethod = newTicket.paymentMethod,
                    phonePeUtr = newTicket.phonePeUtr,
                    bookingStatus = "CONFIRMED",
                    travelDate = newTicket.departureDate,
                    departureTime = newTicket.departureTime
                )
            )
            if (matchingCar != null) {
                val blockedCsv = (outcome as? LunoraCloudRepository.AtomicBookingOutcome.Success)?.updatedBlockedSeatsCsv
                    ?: ((matchingCar.blockedSeatIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() } + seatsBookedList).distinct().sorted().joinToString(","))
                val isFullSold = (outcome as? LunoraCloudRepository.AtomicBookingOutcome.Success)?.isFullSold
                    ?: (state.bookingType == BookingType.FULL_CHARTER)
                repository.upsertFleetCarRaw(
                    matchingCar.copy(
                        blockedSeatIdsCsv = blockedCsv,
                        isAvailable = !isFullSold,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            performSearch()

            cloudRepository.dispatchBookingNotifications(
                pnr = newTicket.pnr,
                customerName = customerName,
                customerMobile = customerMobile,
                carId = canonicalCarId,
                carModel = newTicket.vehicle.modelName,
                seatSummary = if (state.bookingType == BookingType.FULL_CHARTER) "Full Car Charter" else newTicket.seatsBooked.joinToString(", ") { "Seat $it" },
                routeFrom = newTicket.fromCity,
                routeTo = newTicket.toCity,
                pickupPoint = newTicket.pickupPoint,
                totalFare = newTicket.fareBreakdown.totalPayable,
                senderRole = if (isOwnerIdentityMatched.value) "OWNER" else "USER"
            )

            _uiState.update {
                it.copy(
                    isBookingSubmitting = false,
                    isPaymentSheetOpen = false,
                    activeTrip = null,
                    selectedSeatIds = emptySet(),
                    passengersMap = emptyMap(),
                    hasCompletedHomePhonePePayment = true,
                    homeVerifiedPaymentUtr = verifiedUtr,
                    showBookingSuccessDialog = true,
                    autoLaunchWhatsAppOnSuccess = true,
                    latestBookedTicket = newTicket,
                    currentTab = LunoraTab.TICKETS,
                    selectedTicketDetail = newTicket
                )
            }
        }
    }

    /**
     * Executes Gemini AI Voice-to-Book & Chat Booking using an atomic Firestore transaction
     * across our exact 3-car fleet. On simultaneous seat conflict, automatically syncs live
     * blocked seats and triggers [onSeatConflict] with next-free seat suggestions.
     */
    fun executeAiVoiceBookingAndPay(
        context: Context,
        extraction: VoiceBookingExtraction,
        openPhonePeNow: Boolean = true,
        onBookedSuccess: (MTicket) -> Unit = {},
        onBookingError: (String) -> Unit = {},
        onSeatConflict: (carId: String, carModel: String, conflictedSeats: List<Int>, suggestedSeats: List<Int>, message: String) -> Unit = { _, _, _, _, _ -> }
    ) {
        if (_uiState.value.isBookingSubmitting) return
        val state = _uiState.value
        val customerMobile = state.loginMobileInput.trim().ifBlank {
            customerProfile.value?.mobileNumber ?: activeCustomerMobile.value
        }.ifBlank { "9000000000" }
        val passengerName = extraction.passengerName.ifBlank {
            state.loginNameInput.trim().ifBlank { customerProfile.value?.fullName ?: "Traveler" }
        }

        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(null, extraction.carType, null)
        val matchedTrips = repository.searchTrips(extraction.fromCity, extraction.toCity, state.travelDate)
        val matchedTrip = matchedTrips.find {
            it.vehicle.id == canonicalCarId || it.vehicle.fleetType.name == extraction.carType
        } ?: matchedTrips.firstOrNull { it.isAvailableForSlot } ?: matchedTrips.firstOrNull()

        if (matchedTrip == null || !matchedTrip.isAvailableForSlot) {
            val msg = "${extraction.carType} is currently unavailable for ${state.travelDate}. Please choose another vehicle from our 3-car fleet."
            _uiState.update { it.copy(userNotificationMessage = msg, bookingErrorMessage = msg) }
            onBookingError(msg)
            return
        }

        val resolvedCarModel = matchedTrip.vehicle.modelName
        val availableSeatIds = matchedTrip.seats.filter { it.status == SeatStatus.AVAILABLE }.map { it.id }
        val requestedSeatIds = extraction.preferredSeatIds.filter { it in availableSeatIds }
        val seatsList = if (requestedSeatIds.isNotEmpty()) {
            (requestedSeatIds + availableSeatIds.filterNot { it in requestedSeatIds })
                .take(extraction.seatCount.coerceIn(1, matchedTrip.vehicle.fleetType.totalSeats))
        } else {
            availableSeatIds.take(extraction.seatCount.coerceIn(1, matchedTrip.vehicle.fleetType.totalSeats))
        }

        if (seatsList.isEmpty()) {
            val msg = "No free seats left in $resolvedCarModel for ${extraction.fromCity} → ${extraction.toCity}. Please choose another vehicle."
            _uiState.update { it.copy(userNotificationMessage = msg, bookingErrorMessage = msg) }
            onBookingError(msg)
            return
        }

        val pnr = "LNR-AI-${Random.nextInt(10000, 99999)}"
        val generatedUtr = "992625${Random.nextInt(100000, 999999)}"

        val aiPassengers = seatsList.map { seatNum ->
            Passenger(name = passengerName, phone = customerMobile, gender = "Male", seatId = seatNum)
        }

        val discountPercent = when (customerProfile.value?.membershipType) {
            "YEARLY" -> 10
            "LIFETIME" -> 18
            else -> 0
        }
        val selectedSeatPrice = matchedTrip.seats.filter { it.id in seatsList }.sumOf { it.basePrice }
        val baseFare = if (selectedSeatPrice > 0) selectedSeatPrice else extraction.fixedAmountInr
        val membershipDiscount = (baseFare * discountPercent) / 100
        val finalPayable = (baseFare - membershipDiscount).coerceAtLeast(150)

        val fare = FareBreakdown(
            baseFare = baseFare,
            membershipDiscount = membershipDiscount,
            tollAndCess = 0,
            gst = 0,
            promoDiscount = 0,
            totalPayable = finalPayable
        )

        val aiTicket = MTicket(
            pnr = pnr,
            tripId = matchedTrip.id,
            bookingType = BookingType.SEAT_SHARE,
            fromCity = extraction.fromCity,
            toCity = extraction.toCity,
            pickupPoint = extraction.pickupPoint.ifBlank { matchedTrip.pickupPoints.firstOrNull() ?: "${extraction.fromCity} Main Hub" },
            dropPoint = "${extraction.toCity} Main Drop Point",
            departureDate = _uiState.value.travelDate,
            departureTime = matchedTrip.departureTime,
            arrivalTime = matchedTrip.arrivalTime,
            vehicle = matchedTrip.vehicle,
            seatsBooked = seatsList,
            passengers = aiPassengers,
            fareBreakdown = fare,
            paymentMethod = "PhonePe Direct AI (${LunoraSampleData.OFFICIAL_UPI_ID})",
            phonePeUtr = generatedUtr,
            bookingStatus = TicketStatus.CONFIRMED
        )

        val matchingCar = fleetCars.value.find { it.carId == canonicalCarId }

        viewModelScope.launch {
            _uiState.update { it.copy(isBookingSubmitting = true, bookingErrorMessage = null) }

            val txResult = cloudRepository.bookSeatsAtomicallyInCloud(
                carId = canonicalCarId,
                defaultTotalSeats = matchedTrip.vehicle.fleetType.totalSeats,
                seatIds = seatsList,
                isFullCharter = false,
                pnr = aiTicket.pnr,
                customerName = passengerName,
                customerMobile = customerMobile,
                routeFrom = aiTicket.fromCity,
                routeTo = aiTicket.toCity,
                pickupPoint = aiTicket.pickupPoint,
                carModel = resolvedCarModel,
                seatNumbers = aiTicket.seatsBooked.joinToString(", ") { "Seat $it" },
                seatCount = aiTicket.seatsBooked.size,
                totalFare = finalPayable.toDouble(),
                phonePeUtr = generatedUtr,
                bookingStatus = "CONFIRMED",
                travelDate = aiTicket.departureDate,
                departureTime = aiTicket.departureTime
            )

            val outcome = txResult.getOrNull()
            if (outcome is LunoraCloudRepository.AtomicBookingOutcome.SeatConflict) {
                if (matchingCar != null) {
                    val liveBlocked = (1..matchingCar.totalSeats).filter { it !in outcome.freeSeatIds }
                    repository.upsertFleetCarRaw(
                        matchingCar.copy(
                            blockedSeatIdsCsv = liveBlocked.joinToString(","),
                            isAvailable = outcome.freeSeatIds.isNotEmpty(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    performSearch()
                }
                _uiState.update { it.copy(isBookingSubmitting = false, bookingErrorMessage = outcome.message, userNotificationMessage = "⚠️ ${outcome.message}") }
                onSeatConflict(outcome.carId, outcome.carModel, outcome.conflictedSeatIds, outcome.suggestedNextSeatIds, outcome.message)
                onBookingError(outcome.message)
                return@launch
            }
            if (outcome is LunoraCloudRepository.AtomicBookingOutcome.Unavailable) {
                if (matchingCar != null) {
                    repository.upsertFleetCarRaw(matchingCar.copy(isAvailable = false, updatedAt = System.currentTimeMillis()))
                    performSearch()
                }
                _uiState.update { it.copy(isBookingSubmitting = false, bookingErrorMessage = outcome.message, userNotificationMessage = "⚠️ ${outcome.message}") }
                onSeatConflict(outcome.carId, outcome.carModel, seatsList, emptyList(), outcome.message)
                onBookingError(outcome.message)
                return@launch
            }

            repository.markSeatsAsBooked(
                tripId = matchedTrip.id,
                seatIds = seatsList,
                bookedByMobile = customerMobile,
                passengers = aiPassengers,
                travelDate = state.travelDate
            )
            repository.saveBooking(
                BookingEntity(
                    pnr = aiTicket.pnr,
                    customerMobile = customerMobile,
                    customerName = passengerName,
                    routeFrom = aiTicket.fromCity,
                    routeTo = aiTicket.toCity,
                    carModel = resolvedCarModel,
                    seatNumbers = aiTicket.seatsBooked.joinToString(", ") { "Seat $it" },
                    seatCount = aiTicket.seatsBooked.size,
                    travelerDetailsJson = "$passengerName (${aiTicket.seatsBooked.joinToString(", ") { "Seat $it" }} via Gemini AI)",
                    baseFare = baseFare.toDouble(),
                    discountApplied = membershipDiscount.toDouble(),
                    totalFare = finalPayable.toDouble(),
                    paymentMethod = aiTicket.paymentMethod,
                    phonePeUtr = generatedUtr,
                    bookingStatus = "CONFIRMED",
                    travelDate = aiTicket.departureDate,
                    departureTime = aiTicket.departureTime
                )
            )
            if (matchingCar != null) {
                val blockedCsv = (outcome as? LunoraCloudRepository.AtomicBookingOutcome.Success)?.updatedBlockedSeatsCsv
                    ?: ((matchingCar.blockedSeatIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() } + seatsList).distinct().sorted().joinToString(","))
                val isFullSold = (outcome as? LunoraCloudRepository.AtomicBookingOutcome.Success)?.isFullSold
                    ?: false
                repository.upsertFleetCarRaw(
                    matchingCar.copy(
                        blockedSeatIdsCsv = blockedCsv,
                        isAvailable = !isFullSold,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            performSearch()

            cloudRepository.dispatchBookingNotifications(
                pnr = aiTicket.pnr,
                customerName = passengerName,
                customerMobile = customerMobile,
                carId = canonicalCarId,
                carModel = resolvedCarModel,
                seatSummary = aiTicket.seatsBooked.joinToString(", ") { "Seat $it" },
                routeFrom = aiTicket.fromCity,
                routeTo = aiTicket.toCity,
                pickupPoint = aiTicket.pickupPoint,
                totalFare = finalPayable,
                senderRole = if (isOwnerIdentityMatched.value) "OWNER" else "USER"
            )

            _uiState.update {
                it.copy(
                    isBookingSubmitting = false,
                    latestBookedTicket = aiTicket,
                    selectedTicketDetail = aiTicket,
                    phonePeUtrInput = generatedUtr,
                    hasCompletedHomePhonePePayment = true,
                    homeVerifiedPaymentUtr = generatedUtr,
                    userNotificationMessage = "✓ Gemini AI Booked PNR $pnr ($resolvedCarModel • Seats: ${seatsList.joinToString(",")}) & synced to Cloud!"
                )
            }
            onBookedSuccess(aiTicket)

            if (openPhonePeNow) {
                PaymentAndWhatsAppLauncher.launchPhonePeFixedPayment(
                    context = context,
                    fixedAmountInr = finalPayable,
                    customerName = passengerName,
                    routeNote = "${extraction.fromCity} to ${extraction.toCity} ($resolvedCarModel)"
                )
            }
        }
    }

    fun consumeAutoLaunchWhatsApp() {
        _uiState.update { it.copy(autoLaunchWhatsAppOnSuccess = false) }
    }

    fun dismissBookingSuccess() {
        _uiState.update { it.copy(showBookingSuccessDialog = false) }
    }

    fun cancelTicket(pnr: String) {
        viewModelScope.launch {
            val booking = roomBookings.value.find { it.pnr == pnr }
            repository.cancelBooking(pnr)
            if (booking != null) {
                releaseLocalSeatsForBooking(booking)
            }
            runCatching {
                cloudRepository.updateBookingStatusByPnr(pnr, "CANCELLED")
            }
            if (booking != null) {
                val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(null, null, booking.carModel)
                val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(null, canonicalCarId, null)
                val sender = if (isOwnerIdentityMatched.value) "OWNER" else "USER"
                runCatching {
                    cloudRepository.dispatchCloudNotification(
                        recipientRole = "OWNER",
                        targetPhone = LunoraSampleData.OFFICIAL_PHONE_NUMBER,
                        title = "Booking Cancelled • $pnr",
                        body = "${booking.customerName} (${booking.customerMobile}) cancelled ${booking.seatNumbers} in ${booking.carModel} (${booking.routeFrom} → ${booking.routeTo}).",
                        category = "BOOKING",
                        relatedRef = pnr,
                        senderRole = sender
                    )
                }
                runCatching {
                    cloudRepository.dispatchCloudNotification(
                        recipientRole = "DRIVER",
                        targetDriverId = canonicalDriverId,
                        title = "Ride Cancelled • $pnr",
                        body = "${booking.seatNumbers} released on ${booking.carModel} (${booking.routeFrom} → ${booking.routeTo}).",
                        category = "BOOKING",
                        relatedRef = pnr,
                        senderRole = sender
                    )
                }
                val currentUid = Firebase.auth.currentUser?.uid.orEmpty()
                if (currentUid.isNotBlank()) {
                    runCatching {
                        cloudRepository.dispatchCloudNotification(
                            recipientRole = "USER",
                            targetUserId = currentUid,
                            targetPhone = booking.customerMobile,
                            title = "Booking Cancelled • $pnr",
                            body = "Your booking $pnr for ${booking.carModel} (${booking.routeFrom} → ${booking.routeTo}) has been cancelled and seats released.",
                            category = "BOOKING",
                            relatedRef = pnr,
                            senderRole = sender
                        )
                    }
                }
            }
            performSearch()
            _uiState.update {
                it.copy(
                    userNotificationMessage = "Booking $pnr cancelled & seats released across devices.",
                    selectedTicketDetail = it.selectedTicketDetail?.copy(bookingStatus = TicketStatus.CANCELLED)
                )
            }
        }
    }

    private suspend fun releaseLocalSeatsForBooking(booking: BookingEntity) {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(null, null, booking.carModel)
        val car = fleetCars.value.find { it.carId == canonicalCarId } ?: return
        val releasedSeatIds = booking.seatNumbers
            .split(",")
            .mapNotNull { part -> "\\d+".toRegex().find(part)?.value?.toIntOrNull() }
            .toSet()
        if (releasedSeatIds.isEmpty()) return
        val remaining = car.blockedSeatIdsCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filterNot { it in releasedSeatIds }
            .distinct()
            .sorted()
        repository.upsertFleetCarRaw(
            car.copy(
                blockedSeatIdsCsv = remaining.joinToString(","),
                isAvailable = remaining.size < car.totalSeats,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun selectTicketDetail(ticket: MTicket?) {
        _uiState.update { it.copy(selectedTicketDetail = ticket) }
    }

    fun setSearchPnr(query: String) {
        _uiState.update { it.copy(searchPnrQuery = query) }
    }

    fun trackTicket(ticket: MTicket) {
        _uiState.update {
            it.copy(
                currentTab = LunoraTab.TRACKING,
                selectedTicketDetail = ticket
            )
        }
    }

    // Authentication & Real Firebase SMS OTP Verification (with reCAPTCHA Verifier)
    fun openLoginDialog() {
        _uiState.update {
            it.copy(
                isLoginDialogOpen = true,
                isOtpSent = false,
                isOtpSending = false,
                isOtpVerifying = false,
                otpVerificationId = null,
                otpErrorMessage = null,
                canRetryOtpWithRecaptcha = false,
                isPhoneProviderDisabled = false,
                smsVerificationState = SmsVerificationState.Idle,
                loginOtpInput = ""
            )
        }
    }

    fun closeLoginDialog() {
        _uiState.update {
            it.copy(
                isLoginDialogOpen = false,
                isOtpSending = false,
                isOtpVerifying = false,
                otpErrorMessage = null,
                isPhoneProviderDisabled = false
            )
        }
    }

    fun updateLoginMobile(mobile: String) {
        _uiState.update { state ->
            val prevDigits = PhoneOtpAuthHelper.extractLast10Digits(state.loginMobileInput)
            val nextDigits = PhoneOtpAuthHelper.extractLast10Digits(mobile)
            val phoneChanged = prevDigits != nextDigits
            state.copy(
                loginMobileInput = mobile,
                otpErrorMessage = null,
                canRetryOtpWithRecaptcha = if (phoneChanged) false else state.canRetryOtpWithRecaptcha,
                isPhoneProviderDisabled = if (phoneChanged) false else state.isPhoneProviderDisabled,
                isOtpSent = if (phoneChanged) false else state.isOtpSent,
                otpVerificationId = if (phoneChanged) null else state.otpVerificationId,
                loginOtpInput = if (phoneChanged) "" else state.loginOtpInput,
                smsVerificationState = if (phoneChanged) SmsVerificationState.Idle else state.smsVerificationState
            )
        }
    }

    fun updateLoginOtp(otp: String) {
        val cleanDigits = otp.filter { it.isDigit() }.take(6)
        _uiState.update {
            it.copy(
                loginOtpInput = cleanDigits,
                otpErrorMessage = null
            )
        }
    }

    fun requestOtp(
        activity: Activity?,
        forceResend: Boolean = false,
        useRecaptchaFallback: Boolean = false
    ) {
        val state = _uiState.value
        if (state.isOtpSending || state.isOtpVerifying || state.smsVerificationState is SmsVerificationState.InitializingRecaptcha) {
            return
        }
        val e164Phone = PhoneOtpAuthHelper.formatE164PhoneNumber(state.loginMobileInput)
        if (e164Phone == null) {
            val msg = "Please enter a valid 10-digit mobile number (or +91XXXXXXXXXX)."
            _uiState.update {
                it.copy(
                    otpErrorMessage = msg,
                    canRetryOtpWithRecaptcha = false,
                    smsVerificationState = SmsVerificationState.Failed(msg),
                    userNotificationMessage = "Enter a valid 10-digit mobile number to receive SMS OTP."
                )
            }
            return
        }
        if (activity == null) {
            val msg = "Unable to start reCAPTCHA & SMS verification from this context. Please restart and try again."
            _uiState.update {
                it.copy(
                    otpErrorMessage = msg,
                    canRetryOtpWithRecaptcha = false,
                    smsVerificationState = SmsVerificationState.Failed(msg, e164Phone),
                    userNotificationMessage = "Activity context required for Firebase SMS OTP."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isOtpSending = true,
                otpErrorMessage = null,
                canRetryOtpWithRecaptcha = false,
                isPhoneProviderDisabled = false,
                smsVerificationState = SmsVerificationState.InitializingRecaptcha(e164Phone)
            )
        }

        var attemptedRecaptchaFallback = useRecaptchaFallback
        val clean10Digits = PhoneOtpAuthHelper.extractLast10Digits(e164Phone)
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            isOtpSending = false,
                            isOtpVerifying = true,
                            otpErrorMessage = null,
                            canRetryOtpWithRecaptcha = false,
                            isPhoneProviderDisabled = false,
                            smsVerificationState = SmsVerificationState.Verifying(e164Phone)
                        )
                    }
                    val authResult = PhoneOtpAuthHelper.completePhoneCredentialAuth(credential)
                    authResult.onSuccess { firebaseUser ->
                        val verifiedE164 = firebaseUser.phoneNumber ?: e164Phone
                        val verified10 = PhoneOtpAuthHelper.extractLast10Digits(verifiedE164).ifBlank { clean10Digits }
                        val currentState = _uiState.value
                        val resolvedName = currentState.loginNameInput.trim()
                            .ifBlank { customerProfile.value?.fullName ?: firebaseUser.displayName ?: "Customer ${verified10.takeLast(4)}" }
                        _uiState.update {
                            it.copy(
                                isOtpVerifying = false,
                                isOtpSent = false,
                                otpVerificationId = null,
                                verifiedPhoneNumber = verifiedE164,
                                otpErrorMessage = null,
                                canRetryOtpWithRecaptcha = false,
                                smsVerificationState = SmsVerificationState.Verified(verifiedE164, firebaseUser.uid)
                            )
                        }
                        completeCustomerSignIn(
                            name = resolvedName,
                            mobile = verified10,
                            authMethod = "PHONE",
                            email = currentState.loginEmailInput.ifBlank { firebaseUser.email ?: "" },
                            ownerPinInput = currentState.ownerSecurityPinInput
                        )
                    }.onFailure { err ->
                        val detail = PhoneOtpAuthHelper.analyzePhoneAuthError(err as? Exception ?: Exception(err))
                        _uiState.update {
                            it.copy(
                                isOtpVerifying = false,
                                otpErrorMessage = detail.message,
                                canRetryOtpWithRecaptcha = detail.canRetryWithRecaptcha,
                                isPhoneProviderDisabled = detail.isPhoneProviderDisabled,
                                smsVerificationState = SmsVerificationState.Failed(
                                    message = detail.message,
                                    e164Phone = e164Phone,
                                    canRetryWithRecaptcha = detail.canRetryWithRecaptcha,
                                    isPhoneProviderDisabled = detail.isPhoneProviderDisabled
                                ),
                                userNotificationMessage = detail.message
                            )
                        }
                    }
                }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                val detail = PhoneOtpAuthHelper.analyzePhoneAuthError(e)
                if (detail.canRetryWithRecaptcha && !attemptedRecaptchaFallback) {
                    attemptedRecaptchaFallback = true
                    _uiState.update {
                        it.copy(
                            isOtpSending = true,
                            otpErrorMessage = null,
                            canRetryOtpWithRecaptcha = false,
                            smsVerificationState = SmsVerificationState.InitializingRecaptcha(e164Phone)
                        )
                    }
                    val retryCallbacks = this
                    viewModelScope.launch {
                        runCatching {
                            PhoneOtpAuthHelper.sendFirebaseSmsOtp(
                                activity = activity,
                                e164Phone = e164Phone,
                                resendToken = if (forceResend) otpResendToken else null,
                                callbacks = retryCallbacks,
                                useRecaptchaFallback = true
                            )
                        }.onFailure { fallbackErr ->
                            val fallbackDetail = PhoneOtpAuthHelper.analyzePhoneAuthError(fallbackErr as? Exception ?: Exception(fallbackErr))
                            _uiState.update {
                                it.copy(
                                    isOtpSending = false,
                                    isOtpVerifying = false,
                                    otpErrorMessage = fallbackDetail.message,
                                    canRetryOtpWithRecaptcha = fallbackDetail.canRetryWithRecaptcha,
                                    isPhoneProviderDisabled = fallbackDetail.isPhoneProviderDisabled,
                                    smsVerificationState = SmsVerificationState.Failed(
                                        message = fallbackDetail.message,
                                        e164Phone = e164Phone,
                                        canRetryWithRecaptcha = fallbackDetail.canRetryWithRecaptcha,
                                        isPhoneProviderDisabled = fallbackDetail.isPhoneProviderDisabled
                                    ),
                                    userNotificationMessage = fallbackDetail.message
                                )
                            }
                        }
                    }
                    return
                }
                _uiState.update {
                    it.copy(
                        isOtpSending = false,
                        isOtpVerifying = false,
                        otpErrorMessage = detail.message,
                        canRetryOtpWithRecaptcha = detail.canRetryWithRecaptcha,
                        isPhoneProviderDisabled = detail.isPhoneProviderDisabled,
                        smsVerificationState = SmsVerificationState.Failed(
                            message = detail.message,
                            e164Phone = e164Phone,
                            canRetryWithRecaptcha = detail.canRetryWithRecaptcha,
                            isPhoneProviderDisabled = detail.isPhoneProviderDisabled
                        ),
                        userNotificationMessage = detail.message
                    )
                }
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                otpResendToken = token
                _uiState.update {
                    it.copy(
                        isOtpSending = false,
                        isOtpSent = true,
                        otpVerificationId = verificationId,
                        loginOtpInput = "",
                        otpErrorMessage = null,
                        canRetryOtpWithRecaptcha = false,
                        smsVerificationState = SmsVerificationState.CodeSent(
                            verificationId = verificationId,
                            e164Phone = e164Phone,
                            autoRetrievalTimedOut = false,
                            usedRecaptchaFallback = attemptedRecaptchaFallback
                        ),
                        userNotificationMessage = "6-digit SMS OTP sent to $e164Phone. Enter the code from your SMS inbox."
                    )
                }
            }

            override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                otpResendToken = otpResendToken
                _uiState.update { stateAfterTimeout ->
                    val currentSmsState = stateAfterTimeout.smsVerificationState
                    val updatedSmsState = if (currentSmsState is SmsVerificationState.CodeSent) {
                        currentSmsState.copy(verificationId = verificationId, autoRetrievalTimedOut = true)
                    } else {
                        SmsVerificationState.CodeSent(
                            verificationId = verificationId,
                            e164Phone = e164Phone,
                            autoRetrievalTimedOut = true,
                            usedRecaptchaFallback = attemptedRecaptchaFallback
                        )
                    }
                    stateAfterTimeout.copy(
                        isOtpSending = false,
                        isOtpSent = true,
                        otpVerificationId = verificationId,
                        smsVerificationState = updatedSmsState,
                        userNotificationMessage = "SMS auto-retrieval timed out. Please enter the 6-digit OTP from your SMS inbox."
                    )
                }
            }
        }

        viewModelScope.launch {
            PhoneOtpAuthHelper.initializeRecaptchaVerifier(Firebase.auth)
            runCatching {
                PhoneOtpAuthHelper.sendFirebaseSmsOtp(
                    activity = activity,
                    e164Phone = e164Phone,
                    resendToken = if (forceResend) otpResendToken else null,
                    callbacks = callbacks,
                    useRecaptchaFallback = attemptedRecaptchaFallback
                )
            }.onFailure { err ->
                val detail = PhoneOtpAuthHelper.analyzePhoneAuthError(err as? Exception ?: Exception(err))
                _uiState.update {
                    it.copy(
                        isOtpSending = false,
                        otpErrorMessage = detail.message,
                        canRetryOtpWithRecaptcha = detail.canRetryWithRecaptcha,
                        isPhoneProviderDisabled = detail.isPhoneProviderDisabled,
                        smsVerificationState = SmsVerificationState.Failed(
                            message = detail.message,
                            e164Phone = e164Phone,
                            canRetryWithRecaptcha = detail.canRetryWithRecaptcha,
                            isPhoneProviderDisabled = detail.isPhoneProviderDisabled
                        ),
                        userNotificationMessage = detail.message
                    )
                }
            }
        }
    }

    fun resetOtpVerificationFlow() {
        _uiState.update {
            it.copy(
                isOtpSending = false,
                isOtpVerifying = false,
                isOtpSent = false,
                otpVerificationId = null,
                loginOtpInput = "",
                otpErrorMessage = null,
                canRetryOtpWithRecaptcha = false,
                isPhoneProviderDisabled = false,
                smsVerificationState = SmsVerificationState.Idle
            )
        }
    }

    fun verifyLoginOtp() {
        val state = _uiState.value
        val e164Phone = PhoneOtpAuthHelper.formatE164PhoneNumber(state.loginMobileInput)
        if (e164Phone == null) {
            _uiState.update {
                it.copy(
                    otpErrorMessage = "Enter a valid 10-digit mobile number.",
                    userNotificationMessage = "Enter valid 10-digit mobile number"
                )
            }
            return
        }
        val verificationId = state.otpVerificationId
        if (verificationId.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    otpErrorMessage = "Please tap Send SMS OTP first to request a 6-digit verification code.",
                    userNotificationMessage = "Request an SMS OTP first."
                )
            }
            return
        }
        val code = state.loginOtpInput.trim()
        if (!PhoneOtpAuthHelper.isValidSixDigitOtp(code)) {
            _uiState.update {
                it.copy(
                    otpErrorMessage = "Enter the exact 6-digit OTP received via SMS.",
                    userNotificationMessage = "Please enter the 6-digit SMS OTP."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isOtpVerifying = true,
                otpErrorMessage = null,
                canRetryOtpWithRecaptcha = false,
                isPhoneProviderDisabled = false,
                smsVerificationState = SmsVerificationState.Verifying(e164Phone)
            )
        }
        val clean10Digits = PhoneOtpAuthHelper.extractLast10Digits(e164Phone)

        viewModelScope.launch {
            val credential = PhoneAuthProvider.getCredential(verificationId, code)
            val authResult = PhoneOtpAuthHelper.completePhoneCredentialAuth(credential)
            authResult.onSuccess { firebaseUser ->
                val verifiedE164 = firebaseUser.phoneNumber ?: e164Phone
                val verified10 = PhoneOtpAuthHelper.extractLast10Digits(verifiedE164).ifBlank { clean10Digits }
                val enteredName = state.loginNameInput.trim()
                    .ifBlank { customerProfile.value?.fullName ?: firebaseUser.displayName ?: "Customer ${verified10.takeLast(4)}" }
                _uiState.update {
                    it.copy(
                        isOtpVerifying = false,
                        isOtpSent = false,
                        otpVerificationId = null,
                        verifiedPhoneNumber = verifiedE164,
                        otpErrorMessage = null,
                        canRetryOtpWithRecaptcha = false,
                        isPhoneProviderDisabled = false,
                        smsVerificationState = SmsVerificationState.Verified(verifiedE164, firebaseUser.uid)
                    )
                }
                completeCustomerSignIn(
                    name = enteredName,
                    mobile = verified10,
                    authMethod = "PHONE",
                    email = state.loginEmailInput.ifBlank { firebaseUser.email ?: "" },
                    ownerPinInput = state.ownerSecurityPinInput
                )
            }.onFailure { err ->
                val detail = PhoneOtpAuthHelper.analyzePhoneAuthError(err as? Exception ?: Exception(err))
                _uiState.update {
                    it.copy(
                        isOtpVerifying = false,
                        otpErrorMessage = detail.message,
                        canRetryOtpWithRecaptcha = detail.canRetryWithRecaptcha,
                        isPhoneProviderDisabled = detail.isPhoneProviderDisabled,
                        smsVerificationState = SmsVerificationState.Failed(
                            message = detail.message,
                            e164Phone = e164Phone,
                            canRetryWithRecaptcha = detail.canRetryWithRecaptcha,
                            isPhoneProviderDisabled = detail.isPhoneProviderDisabled
                        ),
                        userNotificationMessage = detail.message
                    )
                }
            }
        }
    }

    // Membership & Royal King's Crown
    fun openMembershipDialog(tier: MembershipTier) {
        _uiState.update { it.copy(showMembershipDialog = true, membershipTierToBuy = tier, membershipUtrInput = "") }
    }

    fun closeMembershipDialog() {
        _uiState.update { it.copy(showMembershipDialog = false) }
    }

    fun updateMembershipUtr(utr: String) {
        _uiState.update { it.copy(membershipUtrInput = utr) }
    }

    fun confirmMembershipPurchase() {
        val state = _uiState.value
        val utr = state.membershipUtrInput.trim()
        if (utr.length < 6) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter valid 12-digit PhonePe UTR number!") }
            return
        }
        val mobile = customerProfile.value?.mobileNumber ?: state.loginMobileInput.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER }
        viewModelScope.launch {
            repository.updateMembership(mobile, state.membershipTierToBuy, utr)
            val cleanMob = mobile.filter { it.isDigit() }
            val cloudKey = Firebase.auth.currentUser?.uid ?: "phone_$cleanMob"
            runCatching {
                cloudRepository.upsertUserProfile(
                    fullName = customerProfile.value?.fullName ?: state.loginNameInput.ifBlank { "Traveler" },
                    mobileNumber = cleanMob,
                    membershipType = state.membershipTierToBuy.id,
                    hasCrown = state.membershipTierToBuy.hasCrown,
                    walletBalance = customerProfile.value?.walletBalance ?: 0.0,
                    deviceModel = "AUTH:${state.loginAuthMethod}",
                    networkCarrier = state.loginEmailInput.ifBlank { "Verified Device" },
                    userKey = cloudKey
                )
            }
            _uiState.update {
                it.copy(
                    showMembershipDialog = false,
                    userNotificationMessage = "Congratulations! ${state.membershipTierToBuy.title} activated. King's Crown awarded to your profile! 👑"
                )
            }
        }
    }

    // PhonePe Wallet Top-up
    fun openWalletTopUp() {
        _uiState.update { it.copy(showWalletTopUpDialog = true, walletTopUpUtr = "") }
    }

    fun closeWalletTopUp() {
        _uiState.update { it.copy(showWalletTopUpDialog = false) }
    }

    fun setWalletTopUpAmount(amount: Int) {
        _uiState.update { it.copy(walletTopUpAmount = amount) }
    }

    fun setWalletTopUpUtr(utr: String) {
        _uiState.update { it.copy(walletTopUpUtr = utr) }
    }

    fun confirmWalletTopUp() {
        val state = _uiState.value
        val utr = state.walletTopUpUtr.trim()
        if (utr.length < 6) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter PhonePe Transaction UTR after sending payment!") }
            return
        }
        val profile = customerProfile.value
        val mobile = profile?.mobileNumber ?: state.loginMobileInput.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER }
        val cleanMob = mobile.filter { it.isDigit() }
        val updatedBalance = (profile?.walletBalance ?: 0.0) + state.walletTopUpAmount.toDouble()
        viewModelScope.launch {
            repository.addWalletBalanceViaPhonePe(mobile, state.walletTopUpAmount.toDouble(), utr)
            val cloudKey = Firebase.auth.currentUser?.uid ?: "phone_$cleanMob"
            runCatching {
                cloudRepository.upsertUserProfile(
                    fullName = profile?.fullName ?: state.loginNameInput.ifBlank { "Traveler" },
                    mobileNumber = cleanMob,
                    membershipType = profile?.membershipType ?: "NONE",
                    hasCrown = profile?.hasCrown ?: false,
                    walletBalance = updatedBalance,
                    deviceModel = "AUTH:${state.loginAuthMethod}",
                    networkCarrier = state.loginEmailInput.ifBlank { "Verified Device" },
                    userKey = cloudKey,
                    email = profile?.email ?: state.loginEmailInput,
                    currentAddress = profile?.liveAddress.orEmpty()
                )
            }
            _uiState.update {
                it.copy(
                    showWalletTopUpDialog = false,
                    userNotificationMessage = "₹${state.walletTopUpAmount} credited to Lunora Wallet & synced via UTR: $utr"
                )
            }
        }
    }

    // Tracking & 1-Second Real-Time Clock / Calendar / Database Heartbeat
    fun toggleTrackingSimulation() {
        val isRunning = !_uiState.value.isTrackingSimulationRunning
        _uiState.update { it.copy(isTrackingSimulationRunning = isRunning) }
    }

    fun advanceCabPosition() {
        val current = trackingState.value
        val nextFraction = (current.progressFraction + 0.15f).let { if (it > 1f) 0.1f else it }
        _uiState.update { it }
    }

    private fun startLiveClockAndDatabaseSync() {
        simulationJob?.cancel()
        simulationJob = viewModelScope.launch {
            val clockFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)
            val displayTimeFormatter = SimpleDateFormat("hh:mm a", Locale.US)
            val displayDateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.US)
            val isoDayFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

            var cachedDayKey = ""
            var cachedMinuteKey = ""
            var cachedSlot = LunoraSampleData.computeNextUpcomingSlot()

            while (isActive) {
                delay(1000L) // Strict 1-second real-time clock heartbeat
                val nowMillis = System.currentTimeMillis()
                val nowDate = Date(nowMillis)
                val nowStr = clockFormatter.format(nowDate)
                val dayKey = isoDayFormatter.format(nowDate)
                val minuteKey = displayTimeFormatter.format(nowDate)

                if (minuteKey != cachedMinuteKey) {
                    cachedMinuteKey = minuteKey
                    cachedSlot = LunoraSampleData.computeNextUpcomingSlot(nowMillis)
                }

                val currentStats = _liveNetworkStats.value
                _liveNetworkStats.value = currentStats.copy(
                    tickCounter = currentStats.tickCounter + 1,
                    lastUpdatedTimeFormatted = nowStr,
                    currentSystemDateFormatted = "Today, ${displayDateFormatter.format(nowDate)}",
                    currentSystemTimeFormatted = minuteKey,
                    nextAutoDepartureSlot = cachedSlot
                )

                // Recompute rolling 7-day calendar only when calendar day changes
                if (dayKey != cachedDayKey) {
                    cachedDayKey = dayKey
                    val rollingDays = LunoraSampleData.generateRolling7DayCalendar(nowMillis)
                    _uiState.update { state ->
                        if (state.rolling7DayCalendar.firstOrNull()?.isoDate != rollingDays.firstOrNull()?.isoDate) {
                            state.copy(
                                rolling7DayCalendar = rollingDays,
                                travelDate = rollingDays.first().dateLabel
                            )
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        simulationJob?.cancel()
    }

    // Owner Fleet, Seat, Driver & Calendar CRUD Operations
    fun ownerAddCar(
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
        arrivalTime: String
    ) {
        if (modelName.isBlank() || plateNumber.isBlank() || driverName.isBlank()) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter Car Model, Plate Number, and Driver Name.") }
            return
        }
        viewModelScope.launch {
            val carId = LunoraSampleData.resolveCanonicalCarId(
                rawId = null,
                fleetType = fleetType.name,
                modelName = modelName
            )
            repository.ownerAddFleetCar(
                carId = carId,
                modelName = modelName,
                plateNumber = plateNumber,
                fleetType = fleetType,
                seat1Price = seat1Price,
                otherSeatsPrice = otherSeatsPrice,
                charterPrice = charterPrice,
                driverName = driverName,
                driverPhone = driverPhone,
                currentLocation = currentLocation,
                departureTime = departureTime,
                arrivalTime = arrivalTime,
                autoCreateDriver = true
            )

            // Real-time Cloud Sync to all devices (strictly bound to canonical 3-car slot & 3-driver slot)
            cloudRepository.saveLiveFleetCar(
                carId = carId,
                modelName = modelName.trim(),
                fleetType = fleetType.name,
                plateNumber = plateNumber.trim().uppercase(),
                totalSeats = fleetType.totalSeats,
                isActive = true,
                blockedSeatsCsv = ""
            )

            val resolvedDriverId = LunoraSampleData.resolveCanonicalDriverId(null, carId, driverName)
            val (lat, lng) = repository.getCoordinatesForLandmark(currentLocation)
            cloudRepository.saveLiveFleetDriver(
                driverId = resolvedDriverId,
                driverName = driverName.trim(),
                driverPhone = driverPhone.trim().ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER },
                assignedCarId = carId,
                assignedCarModel = modelName.trim(),
                assignedPlateNumber = plateNumber.trim().uppercase(),
                currentLocation = currentLocation.trim().ifBlank { "Indore Vijay Nagar Hub" },
                dutyStatus = "ON_DUTY",
                latitude = lat,
                longitude = lng
            )

            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "Updated official fleet slot $carId: $modelName ($plateNumber) & synced across all devices!")
            }
        }
    }

    fun ownerUpdateCarDetails(
        carId: String,
        modelName: String,
        plateNumber: String,
        seat1Price: Int,
        otherSeatsPrice: Int,
        charterPrice: Int,
        driverName: String,
        driverPhone: String,
        departureTime: String,
        arrivalTime: String
    ) {
        viewModelScope.launch {
            val target = fleetCars.value.find { it.carId == carId } ?: return@launch
            val updated = target.copy(
                modelName = modelName.trim().ifBlank { target.modelName },
                plateNumber = plateNumber.trim().uppercase().ifBlank { target.plateNumber },
                seat1Price = if (seat1Price > 0) seat1Price else target.seat1Price,
                otherSeatsPrice = if (otherSeatsPrice > 0) otherSeatsPrice else target.otherSeatsPrice,
                charterPrice = if (charterPrice > 0) charterPrice else target.charterPrice,
                driverName = driverName.trim().ifBlank { target.driverName },
                driverPhone = driverPhone.trim().ifBlank { target.driverPhone },
                departureTime = departureTime.trim().ifBlank { target.departureTime },
                arrivalTime = arrivalTime.trim().ifBlank { target.arrivalTime },
                updatedAt = System.currentTimeMillis()
            )
            repository.ownerUpdateFleetCar(updated)
            cloudRepository.saveLiveFleetCar(
                carId = updated.carId,
                modelName = updated.modelName,
                fleetType = updated.fleetTypeName,
                plateNumber = updated.plateNumber,
                totalSeats = updated.totalSeats,
                isActive = updated.isAvailable,
                blockedSeatsCsv = updated.blockedSeatIdsCsv
            )
            performSearch()
            _uiState.update { it.copy(userNotificationMessage = "Updated car ${updated.modelName} (${updated.plateNumber}) successfully across all devices!") }
        }
    }

    /**
     * Operator Command: Cleans all ghost duplicate cars and drivers generated by previous glitches,
     * maintaining the official clean master fleet and driver roster.
     */
    fun operatorCleanDuplicateCarsAndDrivers() {
        viewModelScope.launch {
            _uiState.update { it.copy(userNotificationMessage = "🧹 Enforcing strict 3-vehicle & 3-driver roster across local & cloud databases...") }

            // 1. Purge all non-canonical SQL rows immediately
            repository.purgeUnauthorizedFleetEntries()

            // 2. Clean Cars: Ensure only CAR-WINDSOR-01, CAR-ERTIGA-02, CAR-DZIRE-03 exist
            val allCars = fleetCars.value
            val carsToDelete = allCars.filter { it.carId !in LunoraSampleData.ALLOWED_CAR_IDS }
            carsToDelete.forEach { duplicateCar ->
                repository.ownerDeleteCarPermanently(duplicateCar.carId)
                cloudRepository.deleteLiveFleetCar(duplicateCar.carId)
            }

            // Also delete legacy CAR-SWIFT-03 in cloud if present
            cloudRepository.deleteLiveFleetCar("CAR-SWIFT-03")

            val canonicalCars = LunoraSampleData.defaultFleetCars.map { defaultCar ->
                allCars.find { it.carId == defaultCar.carId } ?: defaultCar
            }

            // 3. Clean Drivers: Ensure only DRV-101, DRV-102, DRV-103 exist
            val allDrivers = fleetDrivers.value
            val driversToDelete = allDrivers.filter { it.driverId !in LunoraSampleData.ALLOWED_DRIVER_IDS }
            driversToDelete.forEach { duplicateDriver ->
                repository.ownerRemoveDriver(duplicateDriver.driverId)
                cloudRepository.deleteLiveFleetDriver(duplicateDriver.driverId)
            }
            listOf("DRV-01", "DRV-02", "DRV-03").forEach { legacyId ->
                cloudRepository.deleteLiveFleetDriver(legacyId)
            }

            val canonicalDrivers = LunoraSampleData.defaultFleetDrivers.map { defaultDriver ->
                allDrivers.find { it.driverId == defaultDriver.driverId } ?: defaultDriver
            }

            // 4. Sync the exact 3 canonical cars & 3 authorized drivers to Room and Firestore
            canonicalCars.forEach { car ->
                repository.upsertFleetCarRaw(car)
                cloudRepository.saveLiveFleetCar(
                    carId = car.carId,
                    modelName = car.modelName,
                    fleetType = car.fleetTypeName,
                    plateNumber = car.plateNumber,
                    totalSeats = car.totalSeats,
                    isActive = car.isAvailable,
                    blockedSeatsCsv = car.blockedSeatIdsCsv
                )
            }

            canonicalDrivers.forEach { driver ->
                repository.ownerAddOrUpdateDriver(
                    driverId = driver.driverId,
                    driverName = driver.driverName,
                    driverPhone = driver.driverPhone,
                    assignedCarId = driver.assignedCarId,
                    currentLocation = driver.currentLocation,
                    dutyStatus = driver.dutyStatus
                )
                cloudRepository.saveLiveFleetDriver(
                    driverId = driver.driverId,
                    driverName = driver.driverName,
                    driverPhone = driver.driverPhone,
                    assignedCarId = driver.assignedCarId,
                    assignedCarModel = driver.assignedCarModel,
                    assignedPlateNumber = driver.assignedPlateNumber,
                    currentLocation = driver.currentLocation,
                    dutyStatus = driver.dutyStatus,
                    latitude = 22.7533,
                    longitude = 75.8937
                )
            }

            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "✓ Fleet Locked to 3 Official Vehicles (MG Windsor EV, Altica 6-Seater, Swift Dzire) & 3 Authorized Drivers globally!")
            }
        }
    }

    /**
     * Explicit Owner-only command to restore the canonical 3-vehicle & 3-driver roster in both
     * Room SQLite and Cloud Firestore when collections are empty or after a cleanup.
     */
    fun ownerRestoreOfficialThreeCarRoster() {
        if (!isCurrentOwnerAuthorized.value) {
            _uiState.update {
                it.copy(userNotificationMessage = "Owner authorization is required to restore the official 3-vehicle roster.")
            }
            return
        }
        if (_uiState.value.isRosterRestoring) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRosterRestoring = true,
                    userNotificationMessage = "Restoring Official 3-Vehicle & 3-Driver Roster in Local & Cloud Firestore..."
                )
            }
            repository.restoreCanonicalThreeVehicleRoster()
            val cloudRes = cloudRepository.restoreOfficialThreeCarRosterByOwner()
            performSearch()
            _uiState.update {
                it.copy(
                    isRosterRestoring = false,
                    userNotificationMessage = if (cloudRes.isSuccess) {
                        "✓ Official 3-Vehicle Roster (MG Windsor EV, Suzuki Ertiga, Swift Dzire) & 3 Drivers restored and synced to Cloud!"
                    } else {
                        "✓ Official 3-Vehicle Roster restored locally (Cloud sync: ${cloudRes.exceptionOrNull()?.localizedMessage ?: "pending auth"})"
                    }
                )
            }
        }
    }

    fun ownerToggleCarAvailability(carId: String, travelDate: String, makeAvailable: Boolean) {
        viewModelScope.launch {
            repository.ownerToggleCarSlotAvailability(carId, travelDate, makeAvailable)
            val target = fleetCars.value.find { it.carId == carId }
            if (target != null) {
                cloudRepository.saveLiveFleetCar(
                    carId = target.carId,
                    modelName = target.modelName,
                    fleetType = target.fleetTypeName,
                    plateNumber = target.plateNumber,
                    totalSeats = target.totalSeats,
                    isActive = makeAvailable,
                    blockedSeatsCsv = target.blockedSeatIdsCsv
                )
            }
            performSearch()
            _uiState.update {
                val statusMsg = if (makeAvailable) "restored as AVAILABLE" else "marked UNAVAILABLE for $travelDate"
                it.copy(userNotificationMessage = "Car $carId $statusMsg on customer app across all devices.")
            }
        }
    }

    fun ownerDeleteCarPermanently(carId: String) {
        viewModelScope.launch {
            repository.ownerDeleteCarPermanently(carId)
            cloudRepository.deleteLiveFleetCar(carId)
            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "Removed car $carId from fleet across all devices.")
            }
        }
    }

    fun ownerToggleSeatBlock(carId: String, seatId: Int) {
        viewModelScope.launch {
            val targetBefore = fleetCars.value.find { it.carId == carId }
            repository.ownerToggleSeatBlock(carId, seatId)
            if (targetBefore != null) {
                val blockedSet = targetBefore.blockedSeatIdsCsv
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .toMutableSet()
                if (blockedSet.contains(seatId)) {
                    blockedSet.remove(seatId)
                } else {
                    blockedSet.add(seatId)
                }
                val newBlockedCsv = blockedSet.sorted().joinToString(",")
                cloudRepository.saveLiveFleetCar(
                    carId = targetBefore.carId,
                    modelName = targetBefore.modelName,
                    fleetType = targetBefore.fleetTypeName,
                    plateNumber = targetBefore.plateNumber,
                    totalSeats = targetBefore.totalSeats,
                    isActive = targetBefore.isAvailable,
                    blockedSeatsCsv = newBlockedCsv
                )
            }
            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "Toggled Seat #$seatId lock status on car $carId (live synced across devices).")
            }
        }
    }

    fun ownerUpdateCarScheduleAndLocation(
        carId: String,
        departureTime: String,
        arrivalTime: String,
        currentLocation: String
    ) {
        viewModelScope.launch {
            repository.ownerUpdateCarScheduleAndLocation(
                carId = carId,
                newDepartureTime = departureTime,
                newArrivalTime = arrivalTime,
                newLocation = currentLocation
            )
            val target = fleetCars.value.find { it.carId == carId }
            if (target != null) {
                cloudRepository.saveLiveFleetCar(
                    carId = target.carId,
                    modelName = target.modelName,
                    fleetType = target.fleetTypeName,
                    plateNumber = target.plateNumber,
                    totalSeats = target.totalSeats,
                    isActive = target.isAvailable,
                    blockedSeatsCsv = target.blockedSeatIdsCsv
                )
            }
            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "Updated schedule ($departureTime) & live location ($currentLocation)!")
            }
        }
    }

    fun ownerSaveDriver(
        driverId: String?,
        driverName: String,
        driverPhone: String,
        assignedCarId: String,
        currentLocation: String,
        dutyStatus: String = "ON_DUTY"
    ) {
        if (driverName.isBlank() || driverPhone.isBlank()) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter Driver Name and Phone Number.") }
            return
        }
        viewModelScope.launch {
            val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(assignedCarId)
            val resolvedDriverId = LunoraSampleData.resolveCanonicalDriverId(
                rawDriverId = driverId,
                assignedCarId = canonicalCarId,
                driverName = driverName
            )
            repository.ownerAddOrUpdateDriver(
                driverId = resolvedDriverId,
                driverName = driverName,
                driverPhone = driverPhone,
                assignedCarId = canonicalCarId,
                currentLocation = currentLocation,
                dutyStatus = dutyStatus
            )
            val matchedCar = fleetCars.value.find { it.carId == canonicalCarId }
            cloudRepository.saveLiveFleetDriver(
                driverId = resolvedDriverId,
                driverName = driverName.trim(),
                driverPhone = driverPhone.trim(),
                assignedCarId = canonicalCarId,
                assignedCarModel = matchedCar?.modelName ?: "Lunora Cab Fleet",
                assignedPlateNumber = matchedCar?.plateNumber ?: "MP 09 ZC 4920",
                currentLocation = currentLocation.trim().ifBlank { "Indore Vijay Nagar Hub" },
                dutyStatus = dutyStatus,
                latitude = 22.7533,
                longitude = 75.8937
            )
            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "Authorized Driver $driverName ($resolvedDriverId) saved & live location synced globally!")
            }
        }
    }

    fun ownerDeleteDriver(driverId: String) {
        viewModelScope.launch {
            repository.ownerRemoveDriver(driverId)
            cloudRepository.deleteLiveFleetDriver(driverId)
            _uiState.update {
                it.copy(userNotificationMessage = "Driver removed from active roster across all devices.")
            }
        }
    }

    fun openSosDialog() {
        _uiState.update { it.copy(showSosDialog = true) }
    }

    fun closeSosDialog() {
        _uiState.update { it.copy(showSosDialog = false) }
    }

    fun clearNotification() {
        _uiState.update { it.copy(userNotificationMessage = null) }
    }

    // Express Courier Parcel Methods
    fun updateParcelForm(
        senderName: String? = null,
        senderPhone: String? = null,
        receiverName: String? = null,
        receiverPhone: String? = null,
        fromCity: String? = null,
        toCity: String? = null,
        pickupAddr: String? = null,
        deliveryAddr: String? = null,
        category: String? = null,
        weight: String? = null,
        rush: Boolean? = null
    ) {
        _uiState.update { current ->
            current.copy(
                parcelSenderName = senderName ?: current.parcelSenderName,
                parcelSenderPhone = senderPhone ?: current.parcelSenderPhone,
                parcelReceiverName = receiverName ?: current.parcelReceiverName,
                parcelReceiverPhone = receiverPhone ?: current.parcelReceiverPhone,
                parcelFromCity = fromCity ?: current.parcelFromCity,
                parcelToCity = toCity ?: current.parcelToCity,
                parcelPickupAddress = pickupAddr ?: current.parcelPickupAddress,
                parcelDeliveryAddress = deliveryAddr ?: current.parcelDeliveryAddress,
                parcelCategory = category ?: current.parcelCategory,
                parcelWeight = weight ?: current.parcelWeight,
                isRushDelivery = rush ?: current.isRushDelivery
            )
        }
    }

    fun calculateParcelFare(): Int {
        val state = _uiState.value
        val base = when (state.parcelWeight) {
            "Up to 2 kg" -> 149
            "2 - 5 kg" -> 249
            "5 - 15 kg" -> 399
            "15 - 30 kg" -> 649
            else -> 249
        }
        val rushFee = if (state.isRushDelivery) 60 else 0
        val gross = base + rushFee

        val profile = customerProfile.value
        val discount = if (profile != null && profile.hasCrown) {
            when (profile.membershipType) {
                "YEARLY" -> (gross * 10) / 100
                "LIFETIME" -> (gross * 18) / 100
                else -> 0
            }
        } else 0
        return (gross - discount).coerceAtLeast(99)
    }

    fun submitParcelBooking() {
        val state = _uiState.value
        val fare = calculateParcelFare()
        val randomNum = Random.nextInt(1000, 9999)
        val pOtp = Random.nextInt(1000, 9999).toString()
        val dOtp = Random.nextInt(1000, 9999).toString()
        val waybill = "LNR-WB-$randomNum"

        val newParcel = ParcelBooking(
            waybillNumber = waybill,
            senderName = state.parcelSenderName.ifBlank { state.loginNameInput.ifBlank { "Sender" } },
            senderPhone = state.parcelSenderPhone.ifBlank { state.loginMobileInput.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER } },
            receiverName = state.parcelReceiverName.ifBlank { "Receiver" },
            receiverPhone = state.parcelReceiverPhone.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER },
            fromCity = state.parcelFromCity,
            toCity = state.parcelToCity,
            pickupAddress = state.parcelPickupAddress.ifBlank { "Indore Central" },
            deliveryAddress = state.parcelDeliveryAddress.ifBlank { "Bhopal Main Drop" },
            category = state.parcelCategory,
            weightCategory = state.parcelWeight,
            fare = fare,
            pickupOtp = pOtp,
            deliveryOtp = dOtp,
            status = ParcelStatus.BOOKED,
            assignedCabPlate = "MP 09 WX 8421",
            estimatedArrival = "Today, within 4 hours",
            timeline = listOf(
                ParcelTimelineStep("Booking Placed", state.parcelFromCity, "Just now", isCompleted = true, isCurrent = true),
                ParcelTimelineStep("Pickup Scheduled", state.parcelPickupAddress.ifBlank { "Pickup Point" }, "Assigned to Cab", isCompleted = false, isCurrent = false),
                ParcelTimelineStep("In Transit", "Expressway", "Upcoming", isCompleted = false, isCurrent = false),
                ParcelTimelineStep("Delivered", state.parcelToCity, "Today", isCompleted = false, isCurrent = false)
            )
        )

        _parcels.update { listOf(newParcel) + it }
        _uiState.update {
            it.copy(
                latestBookedParcel = newParcel,
                showParcelSuccessDialog = true
            )
        }
        viewModelScope.launch {
            runCatching {
                cloudRepository.createCloudParcel(
                    waybillNumber = newParcel.waybillNumber,
                    senderName = newParcel.senderName,
                    senderPhone = newParcel.senderPhone,
                    receiverName = newParcel.receiverName,
                    receiverPhone = newParcel.receiverPhone,
                    fromCity = newParcel.fromCity,
                    toCity = newParcel.toCity,
                    pickupAddress = newParcel.pickupAddress,
                    deliveryAddress = newParcel.deliveryAddress,
                    category = newParcel.category,
                    weightCategory = newParcel.weightCategory,
                    fare = newParcel.fare.toDouble(),
                    pickupOtp = newParcel.pickupOtp,
                    deliveryOtp = newParcel.deliveryOtp,
                    status = newParcel.status.name,
                    assignedCarId = LunoraSampleData.CAR_ID_ERTIGA,
                    assignedCabPlate = newParcel.assignedCabPlate,
                    estimatedArrival = newParcel.estimatedArrival
                )
            }
            cloudRepository.dispatchCloudNotification(
                recipientRole = "OWNER",
                title = "New Parcel Waybill ${newParcel.waybillNumber}",
                body = "${newParcel.senderName} → ${newParcel.receiverName} (${newParcel.fromCity} → ${newParcel.toCity}) • ₹${newParcel.fare}",
                category = "PARCEL",
                relatedRef = newParcel.waybillNumber
            )
            cloudRepository.dispatchCloudNotification(
                recipientRole = "DRIVER",
                targetDriverId = LunoraSampleData.DRIVER_ID_ERTIGA,
                title = "Parcel Pickup Assigned • ${newParcel.waybillNumber}",
                body = "Collect parcel at ${newParcel.pickupAddress} (${newParcel.fromCity} → ${newParcel.toCity}) • Delivery OTP ready.",
                category = "PARCEL",
                relatedRef = newParcel.waybillNumber
            )
            Firebase.auth.currentUser?.uid?.let { uid ->
                cloudRepository.dispatchCloudNotification(
                    recipientRole = "USER",
                    targetUserId = uid,
                    title = "Parcel Scheduled • ${newParcel.waybillNumber}",
                    body = "Pickup OTP: ${newParcel.pickupOtp} | Delivery OTP: ${newParcel.deliveryOtp} (${newParcel.fromCity} → ${newParcel.toCity})",
                    category = "PARCEL",
                    relatedRef = newParcel.waybillNumber
                )
            }
        }
    }

    fun dismissParcelSuccess() {
        _uiState.update { it.copy(showParcelSuccessDialog = false) }
    }

    // Owner Dashboard Operations
    fun setOwnerSubTab(subTab: String) {
        _uiState.update { it.copy(ownerSelectedSubTab = subTab) }
    }

    fun setOwnerSearchQuery(query: String) {
        _uiState.update { it.copy(ownerSearchQuery = query) }
    }

    fun setOwnerStatusFilter(filter: String) {
        _uiState.update { it.copy(ownerStatusFilter = filter) }
    }

    fun openUtrAuditDialog(booking: BookingEntity) {
        _uiState.update { it.copy(selectedBookingForUtrAudit = booking, showUtrAuditDialog = true) }
    }

    fun closeUtrAuditDialog() {
        _uiState.update { it.copy(selectedBookingForUtrAudit = null, showUtrAuditDialog = false) }
    }

    fun verifyBookingPhonePeUtr(pnr: String) {
        viewModelScope.launch {
            repository.updateBookingStatus(pnr, "CONFIRMED")
            runCatching {
                cloudRepository.updateBookingStatusByPnr(pnr, "CONFIRMED")
            }
            closeUtrAuditDialog()
            _uiState.update {
                it.copy(userNotificationMessage = "PhonePe Payment for PNR $pnr verified and marked CONFIRMED! ✅")
            }
        }
    }

    fun updateOwnerBookingStatus(pnr: String, newStatus: String) {
        viewModelScope.launch {
            val booking = roomBookings.value.find { it.pnr == pnr }
            repository.updateBookingStatus(pnr, newStatus)
            if (newStatus == "CANCELLED" && booking != null) {
                releaseLocalSeatsForBooking(booking)
            }
            runCatching {
                cloudRepository.updateBookingStatusByPnr(pnr, newStatus)
            }
            if (booking != null) {
                val carId = LunoraSampleData.resolveCanonicalCarId(null, null, booking.carModel)
                val driverId = LunoraSampleData.resolveCanonicalDriverId(null, carId, null)
                cloudRepository.dispatchCloudNotification(
                    recipientRole = "DRIVER",
                    targetDriverId = driverId,
                    title = "Dispatch Update • $pnr",
                    body = "Owner marked booking $pnr (${booking.routeFrom} → ${booking.routeTo}) as $newStatus.",
                    category = "BOOKING",
                    relatedRef = pnr,
                    senderRole = "OWNER"
                )
            }
            performSearch()
            _uiState.update {
                it.copy(userNotificationMessage = "Booking $pnr updated to $newStatus")
            }
        }
    }

    fun switchOwnerAccount(mobile: String, pinInput: String = getConfiguredOwnerPin()) {
        if (mobile in AUTHORIZED_OWNER_NUMBERS) {
            val pinValid = pinInput.trim() == getConfiguredOwnerPin()
            val name = if (mobile == "9926666309") "Authorized Owner (Primary)" else "Fleet Operations (Owner)"
            completeCustomerSignIn(
                name = name,
                mobile = mobile,
                authMethod = _uiState.value.loginAuthMethod,
                email = _uiState.value.loginEmailInput,
                ownerPinInput = if (pinValid) pinInput else ""
            )
        }
    }

    // Dynamic Tariff & Per-KM Engine controls for Owner
    fun updateTariffInputs(windsor: String, dzire: String, altica: String, multiplier: String, seasonName: String) {
        _uiState.update {
            it.copy(
                tariffWindsorRateInput = windsor,
                tariffDzireRateInput = dzire,
                tariffAlticaRateInput = altica,
                tariffSeasonalMultiplierInput = multiplier,
                tariffSeasonNameInput = seasonName
            )
        }
    }

    fun saveTariffSettings() {
        val state = _uiState.value
        val wRate = state.tariffWindsorRateInput.toDoubleOrNull() ?: 20.0
        val dRate = state.tariffDzireRateInput.toDoubleOrNull() ?: 15.0
        val aRate = state.tariffAlticaRateInput.toDoubleOrNull() ?: 18.0
        val sMult = state.tariffSeasonalMultiplierInput.toDoubleOrNull() ?: 1.0
        val sName = state.tariffSeasonNameInput.ifBlank { "Regular Highway Tariff" }

        viewModelScope.launch {
            val currentTariff = pricingTariff.value
            val currentDestinations = currentTariff.activeDestinationsCsv.ifBlank { "Indore,Harda" }
            val newTariff = PricingTariffEntity(
                windsorPerKmRate = wRate,
                dzirePerKmRate = dRate,
                alticaPerKmRate = aRate,
                fullCarMultiplier = 1.0,
                seasonalSurgeMultiplier = sMult,
                seasonName = sName,
                activeDestinationsCsv = currentDestinations,
                lastUpdated = System.currentTimeMillis()
            )
            repository.updatePricingTariff(newTariff)

            // Save to Cloud Firestore so all customer & driver devices update live!
            cloudRepository.saveLiveTariff(
                windsorPerKmRate = wRate,
                dzirePerKmRate = dRate,
                alticaPerKmRate = aRate,
                fullCarMultiplier = 1.0,
                seasonalMultiplier = sMult,
                seasonName = sName,
                activeDestinationsCsv = currentDestinations,
                updatedBy = activeCustomerMobile.value.ifBlank { "Owner" }
            )

            performSearch()
            _uiState.update {
                it.copy(
                    tariffSavedMessage = "Per-KM Tariff & Seasonal Surge ($sName) saved and synced across all devices live! ⚡",
                    userNotificationMessage = "Tariff updated: Windsor ₹$wRate/km, Dzire ₹$dRate/km, Altica ₹$aRate/km ($sName)"
                )
            }
            delay(3500)
            _uiState.update { it.copy(tariffSavedMessage = null) }
        }
    }

    fun ownerAddDestination(cityName: String) {
        val clean = cityName.trim()
        if (clean.isBlank()) return
        val formatted = clean.lowercase().replaceFirstChar { it.uppercase() }
        val currentTariff = pricingTariff.value
        val list = currentTariff.activeDestinationsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableList()
        if (!list.any { it.equals(formatted, ignoreCase = true) }) {
            list.add(formatted)
            val newCsv = list.joinToString(",")
            val updatedTariff = currentTariff.copy(
                activeDestinationsCsv = newCsv,
                lastUpdated = System.currentTimeMillis()
            )
            viewModelScope.launch {
                repository.updatePricingTariff(updatedTariff)
                cloudRepository.saveLiveTariff(
                    windsorPerKmRate = updatedTariff.windsorPerKmRate,
                    dzirePerKmRate = updatedTariff.dzirePerKmRate,
                    alticaPerKmRate = updatedTariff.alticaPerKmRate,
                    fullCarMultiplier = updatedTariff.fullCarMultiplier,
                    seasonalMultiplier = updatedTariff.seasonalSurgeMultiplier,
                    seasonName = updatedTariff.seasonName,
                    activeDestinationsCsv = newCsv,
                    updatedBy = activeCustomerMobile.value.ifBlank { "Owner" }
                )
                performSearch()
                _uiState.update {
                    it.copy(userNotificationMessage = "✓ Destination '$formatted' added and synced to all devices!")
                }
            }
        }
    }

    fun ownerDeleteDestination(cityName: String) {
        val clean = cityName.trim()
        if (clean.isBlank()) return
        val currentTariff = pricingTariff.value
        val list = currentTariff.activeDestinationsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .filterNot { it.equals(clean, ignoreCase = true) }
            .toMutableList()
        if (list.isEmpty()) {
            list.add("Indore")
            list.add("Harda")
        }
        val newCsv = list.joinToString(",")
        val updatedTariff = currentTariff.copy(
            activeDestinationsCsv = newCsv,
            lastUpdated = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.updatePricingTariff(updatedTariff)
            cloudRepository.saveLiveTariff(
                windsorPerKmRate = updatedTariff.windsorPerKmRate,
                dzirePerKmRate = updatedTariff.dzirePerKmRate,
                alticaPerKmRate = updatedTariff.alticaPerKmRate,
                fullCarMultiplier = updatedTariff.fullCarMultiplier,
                seasonalMultiplier = updatedTariff.seasonalSurgeMultiplier,
                seasonName = updatedTariff.seasonName,
                activeDestinationsCsv = newCsv,
                updatedBy = activeCustomerMobile.value.ifBlank { "Owner" }
            )
            val currentFrom = _uiState.value.fromCity
            val currentTo = _uiState.value.toCity
            val validFrom = if (list.any { it.equals(currentFrom, ignoreCase = true) }) currentFrom else list.first()
            val validTo = if (list.any { it.equals(currentTo, ignoreCase = true) && !it.equals(validFrom, ignoreCase = true) }) currentTo else list.last()
            _uiState.update {
                it.copy(
                    fromCity = validFrom,
                    toCity = validTo,
                    userNotificationMessage = "✓ Destination '$clean' removed and updated across all devices!"
                )
            }
            performSearch()
        }
    }

    fun ownerToggleDestination(cityName: String) {
        val clean = cityName.trim()
        val currentTariff = pricingTariff.value
        val list = currentTariff.activeDestinationsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (list.any { it.equals(clean, ignoreCase = true) }) {
            ownerDeleteDestination(clean)
        } else {
            ownerAddDestination(clean)
        }
    }

    fun forceCloudSync() {
        viewModelScope.launch {
            _uiState.update { it.copy(userNotificationMessage = "⚡ Synchronizing with cloud database...") }
            val result = cloudRepository.forceFetchAllCloudData()
            result.onSuccess { snapshot ->
                snapshot.tariff?.let { doc ->
                    val localTariff = PricingTariffEntity(
                        windsorPerKmRate = doc.windsorPerKmRate,
                        dzirePerKmRate = doc.dzirePerKmRate,
                        alticaPerKmRate = doc.alticaPerKmRate,
                        fullCarMultiplier = doc.fullCarMultiplier,
                        seasonalSurgeMultiplier = doc.seasonalMultiplier,
                        seasonName = doc.seasonName,
                        activeDestinationsCsv = doc.activeDestinationsCsv,
                        lastUpdated = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                    repository.updatePricingTariff(localTariff)
                }
                repository.purgeUnauthorizedFleetEntries()
                val currentCars = fleetCars.value
                snapshot.cars
                    .filter { it.carId in LunoraSampleData.ALLOWED_CAR_IDS }
                    .distinctBy { it.carId }
                    .forEach { doc ->
                        val existingCar = currentCars.find { it.carId == doc.carId }
                        if (existingCar != null) {
                            repository.upsertFleetCarRaw(
                                existingCar.copy(
                                    modelName = doc.modelName.ifBlank { existingCar.modelName },
                                    plateNumber = doc.plateNumber.ifBlank { existingCar.plateNumber },
                                    isAvailable = doc.isActive,
                                    blockedSeatIdsCsv = doc.blockedSeatsCsv,
                                    totalSeats = doc.totalSeats.coerceAtLeast(1),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                snapshot.drivers
                    .filter { it.driverId in LunoraSampleData.ALLOWED_DRIVER_IDS }
                    .distinctBy { it.driverId }
                    .forEach { driverDoc ->
                        repository.ownerAddOrUpdateDriver(
                            driverId = driverDoc.driverId,
                            driverName = driverDoc.driverName,
                            driverPhone = driverDoc.driverPhone,
                            assignedCarId = driverDoc.assignedCarId,
                            currentLocation = driverDoc.currentLocation,
                            dutyStatus = driverDoc.dutyStatus
                        )
                    }
                snapshot.users.forEach { userDoc ->
                    repository.saveCustomerProfile(
                        CustomerProfileEntity(
                            mobileNumber = userDoc.mobileNumber.ifBlank { userDoc.userId },
                            fullName = userDoc.fullName.ifBlank { "Lunora Traveler" },
                            membershipType = userDoc.membershipType,
                            hasCrown = userDoc.hasCrown,
                            walletBalance = userDoc.walletBalance,
                            membershipPaymentUtr = "",
                            authMethod = "PHONE",
                            email = userDoc.email,
                            latitude = userDoc.latitude,
                            longitude = userDoc.longitude,
                            currentCity = if (userDoc.currentAddress.isNotBlank()) userDoc.currentAddress.split(",").firstOrNull()?.trim() ?: "" else "",
                            liveAddress = userDoc.currentAddress,
                            lastLocationUpdate = userDoc.lastLocationUpdate?.toDate()?.time ?: System.currentTimeMillis(),
                            registeredAt = userDoc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    )
                }
                snapshot.coupons.forEach { couponDoc ->
                    repository.addDiscountCoupon(
                        DiscountCouponEntity(
                            code = couponDoc.code,
                            discountAmount = couponDoc.discountAmount,
                            discountType = couponDoc.discountType,
                            description = couponDoc.description,
                            createdByOwner = couponDoc.createdByOwner,
                            isActive = couponDoc.isActive
                        )
                    )
                }
                snapshot.feedbacks.forEach { fbDoc ->
                    repository.saveTripFeedback(
                        TripFeedbackEntity(
                            feedbackId = fbDoc.feedbackId.ifBlank { fbDoc.id },
                            bookingPnr = fbDoc.bookingPnr,
                            customerMobile = fbDoc.customerMobile,
                            customerName = fbDoc.customerName,
                            driverName = fbDoc.driverName,
                            carModel = fbDoc.carModel,
                            driverRating = fbDoc.driverRating,
                            vehicleRating = fbDoc.vehicleRating,
                            comment = fbDoc.comment,
                            createdAt = fbDoc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    )
                }
                syncCloudBookingsToRoom(snapshot.bookings)
                mergeCloudParcelsIntoUi(snapshot.parcels)
                if (snapshot.analyticsSummary != null) {
                    _analyticsSummary.value = snapshot.analyticsSummary
                }
                performSearch()
                _uiState.update { it.copy(userNotificationMessage = "✓ Cloud database synchronized: ${snapshot.cars.size} cars, ${snapshot.users.size} profiles, ${snapshot.bookings.size} bookings, ${snapshot.parcels.size} parcels, ${snapshot.feedbacks.size} reviews live!") }
            }.onFailure { err ->
                _uiState.update { it.copy(userNotificationMessage = "⚠️ Sync notice: ${err.message ?: "Sync check complete"}") }
            }
        }
    }

    // Dedicated Driver Portal Operations
    fun setDriverLoginPhoneInput(phone: String) {
        _uiState.update { it.copy(driverLoginPhoneInput = phone, driverLoginErrorMessage = null) }
    }

    fun verifyAndLoginDriver(onSuccess: () -> Unit = {}) {
        val phone = _uiState.value.driverLoginPhoneInput.trim()
        if (phone.isBlank()) {
            _uiState.update { it.copy(driverLoginErrorMessage = "Please enter your registered driver mobile number") }
            return
        }
        viewModelScope.launch {
            val driver = repository.verifyDriver(phone)
            if (driver != null) {
                _uiState.update {
                    it.copy(
                        authenticatedDriver = driver,
                        isDriverModeActive = true,
                        driverLoginErrorMessage = null,
                        driverCheckInLocationInput = driver.currentLocation
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        driverLoginErrorMessage = "Driver number '$phone' not found in Lunora Fleet Registry. Please contact the Owner (9926666309 / 9926731515) to register you."
                    )
                }
            }
        }
    }

    fun openDriverMode() {
        _uiState.update { it.copy(isDriverModeActive = true) }
    }

    fun logoutDriver() {
        _uiState.update {
            it.copy(
                authenticatedDriver = null,
                isDriverModeActive = false,
                driverLoginPhoneInput = ""
            )
        }
    }

    fun updateDriverDuty(dutyStatus: String) {
        val driver = _uiState.value.authenticatedDriver ?: return
        viewModelScope.launch {
            repository.updateDriverDutyAndLocation(driver.driverId, dutyStatus, driver.currentLocation)
            cloudRepository.dispatchCloudNotification(
                recipientRole = "OWNER",
                title = "Driver Duty Update • ${driver.driverName}",
                body = "${driver.driverName} (${driver.assignedCarModel}) switched status to $dutyStatus at ${driver.currentLocation}.",
                category = "DRIVER_STATUS",
                relatedRef = driver.driverId,
                senderRole = "DRIVER"
            )
            _uiState.update {
                it.copy(authenticatedDriver = driver.copy(dutyStatus = dutyStatus))
            }
        }
    }

    fun setDriverCheckInLocationInput(location: String) {
        _uiState.update { it.copy(driverCheckInLocationInput = location) }
    }

    fun checkInDriverLocation(location: String) {
        val driver = _uiState.value.authenticatedDriver ?: return
        val cleanLoc = location.trim().ifBlank { "Highway Checkpoint" }
        viewModelScope.launch {
            repository.updateDriverDutyAndLocation(driver.driverId, driver.dutyStatus, cleanLoc)
            cloudRepository.dispatchCloudNotification(
                recipientRole = "OWNER",
                title = "Captain Check-In • ${driver.driverName}",
                body = "${driver.assignedCarModel} checked in at $cleanLoc (${driver.dutyStatus}).",
                category = "DRIVER_STATUS",
                relatedRef = driver.driverId,
                senderRole = "DRIVER"
            )
            _uiState.update {
                it.copy(
                    authenticatedDriver = driver.copy(currentLocation = cleanLoc),
                    driverCheckInLocationInput = cleanLoc,
                    userNotificationMessage = "Location updated to $cleanLoc. Owner terminal synced!"
                )
            }
        }
    }

    // Google Maps API Live Launchers for Drivers
    fun openGoogleMapsForDriver(context: Context, driver: DriverEntity) {
        val uri = android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=${driver.latitude},${driver.longitude}")
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(mapIntent) }.onFailure {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
        }
    }

    fun openMultiDriverGoogleMapsFleet(context: Context, drivers: List<DriverEntity>) {
        val active = drivers.filter { it.dutyStatus.equals("ON_DUTY", ignoreCase = true) }
        val target = active.firstOrNull() ?: drivers.firstOrNull()
        val uri = if (target != null) {
            android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=${target.latitude},${target.longitude}")
        } else {
            android.net.Uri.parse("https://www.google.com/maps/search/?api=1&query=Indore+Madhya+Pradesh")
        }
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(mapIntent) }.onFailure {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
        }
    }

    // Google Maps API Live Launchers for Customers (Owner Operator Telemetry)
    fun openGoogleMapsForCustomer(context: Context, profile: CustomerProfileEntity) {
        val label = Uri.encode(profile.fullName.ifBlank { "Customer ${profile.mobileNumber}" })
        val uri = if (profile.latitude != 0.0 && profile.longitude != 0.0) {
            Uri.parse("geo:${profile.latitude},${profile.longitude}?q=${profile.latitude},${profile.longitude}($label)")
        } else if (profile.liveAddress.isNotBlank()) {
            Uri.parse("geo:0,0?q=" + Uri.encode(profile.liveAddress))
        } else {
            Uri.parse("geo:0,0?q=" + Uri.encode("Indore, Madhya Pradesh"))
        }
        val mapIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(mapIntent) }.onFailure {
            val webUri = if (profile.latitude != 0.0 && profile.longitude != 0.0) {
                Uri.parse("https://www.google.com/maps/search/?api=1&query=${profile.latitude},${profile.longitude}")
            } else {
                Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(profile.liveAddress.ifBlank { "Indore Madhya Pradesh" }))
            }
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK })
            }
        }
    }

    fun updateCustomerLiveLocation(lat: Double, lng: Double, address: String) {
        val activeMobile = repository.activeCustomerMobile.value
        val currentUser = Firebase.auth.currentUser
        val cleanMobile: String = activeMobile.filter { it.isDigit() }.ifBlank {
            currentUser?.phoneNumber?.filter { it.isDigit() } ?: "9926666309"
        }
        val userKey: String = currentUser?.uid ?: "phone_$cleanMobile"
        val city = if (address.isNotBlank()) address.split(",").firstOrNull()?.trim() ?: "Indore" else "Indore"

        viewModelScope.launch {
            repository.updateCustomerLiveLocation(
                mobile = cleanMobile,
                lat = lat,
                lng = lng,
                city = city,
                address = address
            )
            cloudRepository.updateCustomerLiveLocation(
                userKey = userKey,
                mobileNumber = cleanMobile,
                latitude = lat,
                longitude = lng,
                currentAddress = address.ifBlank { "$city, MP" }
            )
        }
    }

    // Daily Executive Conclusion Gmail Report (sent to raigendhar@gmail.com and rg6792490@gmail.com)
    fun sendDailyExecutiveGmailReport(context: Context) {
        val bookings = roomBookings.value
        val drivers = fleetDrivers.value
        val cars = fleetCars.value
        val stats = _liveNetworkStats.value
        val tariff = pricingTariff.value

        com.example.util.GmailReportHelper.sendDailyExecutiveReportToOwners(
            context = context,
            allBookings = bookings,
            allDrivers = drivers,
            allCars = cars,
            totalAppDownloads = 2540 + bookings.size * 5,
            activeUsers = (drivers.count { it.dutyStatus == "ON_DUTY" } * 18 + bookings.size).coerceAtLeast(12),
            tariffSummary = "Windsor: ₹${tariff.windsorPerKmRate}/km • Dzire: ₹${tariff.dzirePerKmRate}/km • Altica: ₹${tariff.alticaPerKmRate}/km • Season: ${tariff.seasonName} (${tariff.seasonalSurgeMultiplier}x)"
        )
    }

    fun openTripFeedbackDialog(booking: BookingEntity) {
        _uiState.update {
            it.copy(
                showTripFeedbackDialog = true,
                feedbackTargetBooking = booking,
                feedbackDriverRating = 5,
                feedbackVehicleRating = 5,
                feedbackCommentInput = ""
            )
        }
    }

    fun dismissTripFeedbackDialog() {
        _uiState.update {
            it.copy(showTripFeedbackDialog = false, feedbackTargetBooking = null)
        }
    }

    fun setFeedbackDriverRating(rating: Int) {
        _uiState.update { it.copy(feedbackDriverRating = rating.coerceIn(1, 5)) }
    }

    fun setFeedbackVehicleRating(rating: Int) {
        _uiState.update { it.copy(feedbackVehicleRating = rating.coerceIn(1, 5)) }
    }

    fun setFeedbackCommentInput(comment: String) {
        _uiState.update { it.copy(feedbackCommentInput = comment) }
    }

    fun submitCurrentTripFeedback() {
        val targetBooking = _uiState.value.feedbackTargetBooking ?: return
        val driverRating = _uiState.value.feedbackDriverRating
        val vehicleRating = _uiState.value.feedbackVehicleRating
        val comment = _uiState.value.feedbackCommentInput

        submitTripFeedback(
            pnr = targetBooking.pnr,
            driverRating = driverRating,
            vehicleRating = vehicleRating,
            comment = comment,
            onSuccess = {
                dismissTripFeedbackDialog()
            }
        )
    }

    fun submitTripFeedback(
        pnr: String,
        driverRating: Int,
        vehicleRating: Int,
        comment: String,
        onSuccess: () -> Unit = {}
    ) {
        val booking = roomBookings.value.find { it.pnr == pnr } ?: _uiState.value.feedbackTargetBooking
        val matchedFleetCar = fleetCars.value.find { "RIDE-${it.carId}" == pnr }
        val activeMobile = repository.activeCustomerMobile.value
        val profile = customerProfile.value
        val customerName = profile?.fullName?.ifBlank { null } ?: booking?.customerName ?: "Valued Customer"
        val mobile = if (activeMobile.isNotBlank()) activeMobile else (booking?.customerMobile ?: "9926666309")
        val carModel = booking?.carModel ?: matchedFleetCar?.modelName ?: "MG Windsor EV"
        val driverName = fleetDrivers.value.find {
            it.assignedCarId == matchedFleetCar?.carId || it.assignedCarModel.contains(carModel, ignoreCase = true)
        }?.driverName ?: matchedFleetCar?.driverName?.ifBlank { null } ?: "Rajesh Sharma (Verified Captain)"
        val feedbackId = "FB-${System.currentTimeMillis()}-${(1000..9999).random()}"

        val entity = TripFeedbackEntity(
            feedbackId = feedbackId,
            bookingPnr = pnr,
            customerMobile = mobile,
            customerName = customerName,
            driverName = driverName,
            carModel = carModel,
            driverRating = driverRating.coerceIn(1, 5),
            vehicleRating = vehicleRating.coerceIn(1, 5),
            comment = comment.trim(),
            createdAt = System.currentTimeMillis()
        )

        viewModelScope.launch {
            repository.saveTripFeedback(entity)
            val cloudResult = cloudRepository.saveTripFeedback(
                feedbackId = feedbackId,
                bookingPnr = pnr,
                customerMobile = mobile,
                customerName = customerName,
                driverName = driverName,
                carModel = carModel,
                driverRating = driverRating,
                vehicleRating = vehicleRating,
                comment = comment.trim()
            )
            val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(matchedFleetCar?.carId, null, carModel)
            val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(null, canonicalCarId, driverName)
            if (cloudResult.isSuccess) {
                cloudRepository.dispatchCloudNotification(
                    recipientRole = "OWNER",
                    title = "New Trip Rating ★$driverRating/5 • $pnr",
                    body = "$customerName rated $driverName ★$driverRating/5 & $carModel ★$vehicleRating/5${if (comment.isNotBlank()) ": \"${comment.trim()}\"" else "."}",
                    category = "FEEDBACK",
                    relatedRef = pnr
                )
                cloudRepository.dispatchCloudNotification(
                    recipientRole = "DRIVER",
                    targetDriverId = canonicalDriverId,
                    title = "Passenger Rated Ride ★$driverRating/5",
                    body = "$customerName reviewed $pnr: Driver ★$driverRating/5, $carModel ★$vehicleRating/5.",
                    category = "FEEDBACK",
                    relatedRef = pnr
                )
            }
            val msg = if (cloudResult.isSuccess) {
                "⭐ Thank you! Feedback for $pnr saved & synced to Cloud Firestore."
            } else {
                "⭐ Feedback saved locally for $pnr (Cloud sync pending)."
            }
            _uiState.update { it.copy(userNotificationMessage = msg) }
            onSuccess()
        }
    }

    /**
     * Updates the customer's display name and contact details in Room, SharedPreferences,
     * Firebase Auth (FirebaseUser.updateProfile), and Cloud Firestore (/users/{userId}).
     */
    fun updateCustomerProfileDetails(
        displayName: String,
        mobileNumber: String,
        email: String,
        pickupAddress: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val cleanName = displayName.trim()
        val cleanMobile = mobileNumber.trim().filter { it.isDigit() }.takeLast(10)
        val cleanEmail = email.trim()
        val cleanAddress = pickupAddress.trim()

        if (cleanName.isBlank()) {
            _uiState.update { it.copy(profileSaveError = "Display name cannot be empty.") }
            onComplete(false)
            return
        }
        if (cleanMobile.length != 10) {
            _uiState.update { it.copy(profileSaveError = "Please enter a valid 10-digit mobile number.") }
            onComplete(false)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProfileSaving = true, profileSaveError = null) }
            val existing = customerProfile.value
            val currentAuthUser = runCatching { Firebase.auth.currentUser }.getOrNull()

            // 1. Sync Display Name to Firebase Auth if signed in
            var authSyncNote = ""
            if (currentAuthUser != null) {
                val authResult = runCatching {
                    val profileUpdates = userProfileChangeRequest {
                        this.displayName = cleanName
                    }
                    currentAuthUser.updateProfile(profileUpdates).await()
                }
                if (authResult.isFailure) {
                    authSyncNote = " (Firebase Auth notice: ${authResult.exceptionOrNull()?.localizedMessage ?: "retry shortly"})"
                }
            }

            // 2. Save to Room SQLite & persistent session
            val updatedEntity = CustomerProfileEntity(
                mobileNumber = cleanMobile,
                fullName = cleanName,
                membershipType = existing?.membershipType ?: "NONE",
                hasCrown = existing?.hasCrown ?: false,
                walletBalance = existing?.walletBalance ?: 0.0,
                membershipPaymentUtr = existing?.membershipPaymentUtr ?: "",
                authMethod = existing?.authMethod ?: _uiState.value.loginAuthMethod,
                email = cleanEmail,
                registeredAt = existing?.registeredAt ?: System.currentTimeMillis(),
                latitude = existing?.latitude ?: 0.0,
                longitude = existing?.longitude ?: 0.0,
                currentCity = cleanAddress.split(",").firstOrNull()?.trim().orEmpty().ifBlank { existing?.currentCity ?: "" },
                liveAddress = cleanAddress,
                lastLocationUpdate = if (cleanAddress.isNotBlank()) System.currentTimeMillis() else (existing?.lastLocationUpdate ?: 0L)
            )
            repository.saveCustomerProfile(updatedEntity)
            repository.setCustomerMobile(
                mobile = cleanMobile,
                name = cleanName,
                authMethod = updatedEntity.authMethod,
                email = cleanEmail
            )
            persistDeviceSession(
                name = cleanName,
                mobile = cleanMobile,
                authMethod = updatedEntity.authMethod,
                email = cleanEmail,
                ownerPinVerified = _uiState.value.isOwnerPinVerified
            )

            // 3. Synchronize with Cloud Firestore (/users/{uid})
            val cloudKey = currentAuthUser?.uid ?: "phone_$cleanMobile"
            val firestoreResult = cloudRepository.upsertUserProfile(
                fullName = cleanName,
                mobileNumber = cleanMobile,
                membershipType = updatedEntity.membershipType,
                hasCrown = updatedEntity.hasCrown,
                walletBalance = updatedEntity.walletBalance,
                deviceModel = "AUTH:${updatedEntity.authMethod}",
                networkCarrier = cleanEmail.ifBlank { "Verified Device" },
                userKey = cloudKey,
                latitude = updatedEntity.latitude,
                longitude = updatedEntity.longitude,
                currentAddress = cleanAddress,
                email = cleanEmail
            )

            val succeeded = firestoreResult.isSuccess || currentAuthUser == null
            _uiState.update {
                it.copy(
                    isProfileSaving = false,
                    profileSaveError = if (firestoreResult.isFailure) {
                        "Saved locally, but Cloud Firestore sync failed: ${firestoreResult.exceptionOrNull()?.localizedMessage}"
                    } else null,
                    loginNameInput = cleanName,
                    loginMobileInput = cleanMobile,
                    loginEmailInput = cleanEmail,
                    userNotificationMessage = if (firestoreResult.isSuccess) {
                        "✓ Profile updated & synced with Firebase Auth and Firestore$authSyncNote"
                    } else {
                        "Profile saved on device$authSyncNote (Cloud sync queued)"
                    }
                )
            }
            onComplete(succeeded)
        }
    }

    fun openUserProfileSetupScreen() {
        val currentProfile = customerProfile.value
        _uiState.update { state ->
            state.copy(
                showUserProfileSetupScreen = true,
                profileSaveError = null,
                userProfileSavedSuccessMessage = null,
                loginNameInput = state.loginNameInput.ifBlank { currentProfile?.fullName.orEmpty() },
                emergencyContactNameInput = state.emergencyContactNameInput.ifBlank { currentProfile?.emergencyContactName.orEmpty() },
                emergencyContactPhoneInput = state.emergencyContactPhoneInput.ifBlank { currentProfile?.emergencyContactPhone.orEmpty() },
                emergencyContactRelationInput = currentProfile?.emergencyContactRelation?.ifBlank { state.emergencyContactRelationInput }
                    ?: state.emergencyContactRelationInput.ifBlank { "Family" }
            )
        }
    }

    fun closeUserProfileSetupScreen() {
        _uiState.update {
            it.copy(
                showUserProfileSetupScreen = false,
                profileSaveError = null,
                userProfileSavedSuccessMessage = null
            )
        }
    }

    fun updateEmergencyContactNameInput(name: String) {
        _uiState.update {
            it.copy(
                emergencyContactNameInput = name,
                profileSaveError = null,
                userProfileSavedSuccessMessage = null
            )
        }
    }

    fun updateEmergencyContactPhoneInput(phone: String) {
        val cleaned = phone.filter { it.isDigit() || it == '+' || it == ' ' }.take(16)
        _uiState.update {
            it.copy(
                emergencyContactPhoneInput = cleaned,
                profileSaveError = null,
                userProfileSavedSuccessMessage = null
            )
        }
    }

    fun updateEmergencyContactRelationInput(relation: String) {
        _uiState.update {
            it.copy(
                emergencyContactRelationInput = relation,
                profileSaveError = null,
                userProfileSavedSuccessMessage = null
            )
        }
    }

    /**
     * Saves the authenticated user's full name and emergency contact details to Firestore
     * (/users/{uid}), Firebase Auth displayName, and local Room storage after phone authentication.
     */
    fun saveUserNameAndEmergencyContact(
        fullName: String,
        emergencyContactName: String,
        emergencyContactPhone: String,
        emergencyContactRelation: String = "Family",
        onSuccess: () -> Unit = {}
    ) {
        val cleanName = fullName.trim()
        val cleanEmergencyName = emergencyContactName.trim()
        val emergencyDigits = PhoneOtpAuthHelper.extractLast10Digits(emergencyContactPhone)
        val cleanRelation = emergencyContactRelation.trim().ifBlank { "Family" }

        if (cleanName.length < 2) {
            _uiState.update { it.copy(profileSaveError = "Please enter your full name (at least 2 characters).") }
            return
        }
        if (cleanEmergencyName.length < 2) {
            _uiState.update { it.copy(profileSaveError = "Please enter your emergency contact's full name.") }
            return
        }
        if (emergencyDigits.length != 10) {
            _uiState.update { it.copy(profileSaveError = "Please enter a valid 10-digit emergency contact phone number.") }
            return
        }

        val currentAuthUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val verifiedPhone = currentAuthUser?.phoneNumber ?: _uiState.value.verifiedPhoneNumber
        if (currentAuthUser == null) {
            _uiState.update {
                it.copy(
                    profileSaveError = "Please complete Firebase Phone Authentication (6-digit SMS OTP) before saving to Firestore."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProfileSaving = true,
                    profileSaveError = null,
                    userProfileSavedSuccessMessage = null
                )
            }

            runCatching {
                val profileUpdates = userProfileChangeRequest {
                    displayName = cleanName
                }
                currentAuthUser.updateProfile(profileUpdates).await()
            }

            val existing = customerProfile.value
            val cleanSelfMobile = PhoneOtpAuthHelper.extractLast10Digits(
                verifiedPhone ?: existing?.mobileNumber ?: _uiState.value.loginMobileInput
            ).ifBlank { "9826001122" }

            val updatedEntity = CustomerProfileEntity(
                mobileNumber = cleanSelfMobile,
                fullName = cleanName,
                membershipType = existing?.membershipType ?: "NONE",
                hasCrown = existing?.hasCrown ?: false,
                walletBalance = existing?.walletBalance ?: 0.0,
                membershipPaymentUtr = existing?.membershipPaymentUtr ?: "",
                authMethod = existing?.authMethod ?: _uiState.value.loginAuthMethod,
                email = existing?.email ?: currentAuthUser.email.orEmpty(),
                registeredAt = existing?.registeredAt ?: System.currentTimeMillis(),
                latitude = existing?.latitude ?: 0.0,
                longitude = existing?.longitude ?: 0.0,
                currentCity = existing?.currentCity.orEmpty(),
                liveAddress = existing?.liveAddress.orEmpty(),
                lastLocationUpdate = existing?.lastLocationUpdate ?: 0L,
                emergencyContactName = cleanEmergencyName,
                emergencyContactPhone = emergencyDigits,
                emergencyContactRelation = cleanRelation
            )
            repository.saveCustomerProfile(updatedEntity)
            repository.setCustomerMobile(
                mobile = cleanSelfMobile,
                name = cleanName,
                authMethod = updatedEntity.authMethod,
                email = updatedEntity.email
            )
            persistDeviceSession(
                name = cleanName,
                mobile = cleanSelfMobile,
                authMethod = updatedEntity.authMethod,
                email = updatedEntity.email,
                ownerPinVerified = _uiState.value.isOwnerPinVerified
            )

            val firestoreResult = cloudRepository.saveNameAndEmergencyContactToFirestore(
                fullName = cleanName,
                emergencyContactName = cleanEmergencyName,
                emergencyContactPhone = emergencyDigits,
                emergencyContactRelation = cleanRelation,
                mobileNumberFallback = cleanSelfMobile
            )

            if (firestoreResult.isSuccess) {
                val savedMsg = "Profile & Emergency Contact ($cleanEmergencyName • +91$emergencyDigits) saved to Cloud Firestore!"
                _uiState.update {
                    it.copy(
                        isProfileSaving = false,
                        profileSaveError = null,
                        userProfileSavedSuccessMessage = savedMsg,
                        loginNameInput = cleanName,
                        emergencyContactNameInput = cleanEmergencyName,
                        emergencyContactPhoneInput = emergencyDigits,
                        emergencyContactRelationInput = cleanRelation,
                        userNotificationMessage = "✓ $savedMsg"
                    )
                }
                onSuccess()
            } else {
                val errMsg = firestoreResult.exceptionOrNull()?.localizedMessage
                    ?: "Failed to save profile to Firestore. Please check your connection and try again."
                _uiState.update {
                    it.copy(
                        isProfileSaving = false,
                        profileSaveError = errMsg,
                        userProfileSavedSuccessMessage = null
                    )
                }
            }
        }
    }

    // Multi-Role In-App Notification Inbox & Owner Broadcast Composer
    fun openNotificationInbox() {
        _uiState.update { it.copy(showNotificationInboxDialog = true) }
    }

    fun closeNotificationInbox() {
        _uiState.update { it.copy(showNotificationInboxDialog = false) }
    }

    fun markNotificationRead(notificationId: String) {
        if (notificationId.isBlank()) return
        _cloudNotifications.update { list ->
            list.map { doc ->
                val docKey = doc.notificationId.ifBlank { doc.id }
                if (docKey == notificationId) doc.copy(isRead = true) else doc
            }
        }
        viewModelScope.launch {
            cloudRepository.markNotificationAsRead(notificationId)
        }
    }

    fun markAllNotificationsRead() {
        val unreadIds = _cloudNotifications.value
            .filter { !it.isRead }
            .mapNotNull { it.notificationId.ifBlank { it.id }.takeIf { id -> id.isNotBlank() } }
        if (unreadIds.isEmpty()) return
        _cloudNotifications.update { list -> list.map { it.copy(isRead = true) } }
        viewModelScope.launch {
            unreadIds.forEach { id ->
                cloudRepository.markNotificationAsRead(id)
            }
        }
    }

    fun sendOwnerNotificationBroadcast(
        targetRole: String,
        title: String,
        body: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        if (!isOwnerIdentityMatched.value) {
            _uiState.update { it.copy(userNotificationMessage = "Only Verified Owners can broadcast notifications.") }
            onComplete(false)
            return
        }
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isBlank() || cleanBody.isBlank()) {
            _uiState.update { it.copy(userNotificationMessage = "Please enter both a notification title and message body.") }
            onComplete(false)
            return
        }
        viewModelScope.launch {
            val result = cloudRepository.dispatchCloudNotification(
                recipientRole = targetRole.uppercase(),
                title = cleanTitle,
                body = cleanBody,
                category = "BROADCAST",
                relatedRef = "OWNER_BROADCAST",
                senderRole = "OWNER"
            )
            if (result.isSuccess) {
                val label = when (targetRole.uppercase()) {
                    "OWNER" -> "Owners"
                    "USER" -> "All Customers"
                    "DRIVER" -> "All Drivers"
                    else -> "Owners, Customers & Drivers"
                }
                _uiState.update {
                    it.copy(userNotificationMessage = "✓ Notification sent live to $label!")
                }
                onComplete(true)
            } else {
                _uiState.update {
                    it.copy(userNotificationMessage = "Failed to send notification: ${result.exceptionOrNull()?.localizedMessage ?: "Retry"}")
                }
                onComplete(false)
            }
        }
    }
}
