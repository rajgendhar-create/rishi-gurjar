package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.LunoraSampleData
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    val currentUser = auth?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@IgnoreExtraProperties
data class CloudBookingDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pnr: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val routeFrom: String = "",
    val routeTo: String = "",
    val pickupPoint: String = "",
    val carId: String = "",
    val driverId: String = "",
    val carModel: String = "",
    val seatNumbers: String = "",
    val seatCount: Int = 1,
    val totalFare: Double = 0.0,
    val phonePeUtr: String = "",
    val travelDate: String = "",
    val departureTime: String = "",
    val bookingStatus: String = "CONFIRMED",
    val schemaVersion: Int = 1,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Strongly-typed booking details payload storing selected seat IDs, owner userId,
 * and server timestamp for transactional Firestore booking persistence.
 */
@IgnoreExtraProperties
data class BookingDetails(
    @DocumentId val id: String = "",
    val userId: String = "",
    val seats: List<Int> = emptyList(),
    @ServerTimestamp val timestamp: Timestamp? = null,
    val pnr: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val routeFrom: String = "Indore",
    val routeTo: String = "Bhopal",
    val pickupPoint: String = "",
    val carId: String = "CAR-WINDSOR-01",
    val carModel: String = "MG Windsor EV",
    val travelDate: String = "",
    val departureTime: String = "",
    val totalFare: Double = 0.0,
    val phonePeUtr: String = "",
    val bookingStatus: String = "CONFIRMED"
) {
    val seatCount: Int get() = seats.size.coerceAtLeast(1)
}

@IgnoreExtraProperties
data class CloudParcelDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val waybillNumber: String = "",
    val senderName: String = "",
    val senderPhone: String = "",
    val receiverName: String = "",
    val receiverPhone: String = "",
    val fromCity: String = "",
    val toCity: String = "",
    val pickupAddress: String = "",
    val deliveryAddress: String = "",
    val category: String = "",
    val weightCategory: String = "",
    val fare: Double = 0.0,
    val pickupOtp: String = "",
    val deliveryOtp: String = "",
    val status: String = "BOOKED",
    val assignedCarId: String = "",
    val assignedCabPlate: String = "",
    val estimatedArrival: String = "",
    val schemaVersion: Int = 2,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AnalyticsSummaryDoc(
    @DocumentId val id: String = "GLOBAL_METRICS",
    val summaryId: String = "GLOBAL_METRICS",
    val totalBookings: Long = 0L,
    val confirmedBookings: Long = 0L,
    val inTransitBookings: Long = 0L,
    val completedBookings: Long = 0L,
    val cancelledBookings: Long = 0L,
    val totalRevenueInr: Double = 0.0,
    val totalParcels: Long = 0L,
    val deliveredParcels: Long = 0L,
    val windsorBookings: Long = 0L,
    val ertigaBookings: Long = 0L,
    val dzireBookings: Long = 0L,
    val averageDriverRating: Double = 0.0,
    val averageVehicleRating: Double = 0.0,
    val feedbackCount: Long = 0L,
    val schemaVersion: Int = 2,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val mobileNumber: String = "",
    val email: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val emergencyContactRelation: String = "",
    val role: String = "CUSTOMER",
    val membershipType: String = "NONE",
    val hasCrown: Boolean = false,
    val walletBalance: Double = 0.0,
    val deviceModel: String = "Android 5G Smartphone",
    val networkCarrier: String = "Jio True 5G",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val currentAddress: String = "",
    val totalBookingsCount: Int = 0,
    val totalSpentInr: Double = 0.0,
    val totalParcelsCount: Int = 0,
    val migratedFromLegacyId: String = "",
    val schemaVersion: Int = 1,
    @ServerTimestamp val lastLocationUpdate: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PricingTariffDoc(
    @DocumentId val id: String = "DEFAULT_TARIFF",
    val tariffId: String = "DEFAULT_TARIFF",
    val windsorPerKmRate: Double = 20.0,
    val dzirePerKmRate: Double = 15.0,
    val alticaPerKmRate: Double = 18.0,
    val fullCarMultiplier: Double = 1.0,
    val seasonalMultiplier: Double = 1.0,
    val seasonName: String = "Standard Season",
    val activeDestinationsCsv: String = "Indore,Harda",
    val updatedBy: String = "Owner",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FleetCarDoc(
    @DocumentId val id: String = "",
    val carId: String = "",
    val modelName: String = "",
    val fleetType: String = "",
    val plateNumber: String = "",
    val totalSeats: Int = 4,
    val isActive: Boolean = true,
    val blockedSeatsCsv: String = "",
    val completedTripsCount: Int = 0,
    val averageRating: Double = 0.0,
    val ratingCount: Int = 0,
    val schemaVersion: Int = 1,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class FleetDriverDoc(
    @DocumentId val id: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val driverPhone: String = "",
    val assignedCarId: String = "",
    val assignedCarModel: String = "",
    val assignedPlateNumber: String = "",
    val currentLocation: String = "",
    val dutyStatus: String = "ON_DUTY",
    val latitude: Double = 22.7533,
    val longitude: Double = 75.8937,
    val speedKmH: Int = 0,
    val headingDegrees: Float = 0f,
    val completedTripsCount: Int = 0,
    val averageRating: Double = 0.0,
    val ratingCount: Int = 0,
    val schemaVersion: Int = 1,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class DiscountCouponDoc(
    @DocumentId val id: String = "",
    val code: String = "",
    val discountAmount: Double = 0.0,
    val discountType: String = "FLAT_INR",
    val description: String = "",
    val createdByOwner: String = "",
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class TripFeedbackDoc(
    @DocumentId val id: String = "",
    val feedbackId: String = "",
    val userId: String = "",
    val bookingPnr: String = "",
    val customerMobile: String = "",
    val customerName: String = "",
    val carId: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val carModel: String = "",
    val driverRating: Int = 5,
    val vehicleRating: Int = 5,
    val comment: String = "",
    val schemaVersion: Int = 1,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class CloudNotificationDoc(
    @DocumentId val id: String = "",
    val notificationId: String = "",
    val recipientRole: String = "USER", // USER, OWNER, DRIVER, ALL
    val targetUserId: String = "",
    val targetDriverId: String = "",
    val targetPhone: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "BOOKING", // BOOKING, PARCEL, DRIVER_STATUS, OWNER_ALERT, FEEDBACK, BROADCAST
    val relatedRef: String = "",
    val isRead: Boolean = false,
    val createdByUid: String = "",
    val senderRole: String = "SYSTEM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class LunoraCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        private const val OFFLINE_CACHE_SIZE_BYTES = 100L * 1024L * 1024L
        private const val SCHEMA_VERSION = 2

        val OWNER_EMAILS = setOf(
            "rajgendhar@gmail.com",
            "raigendhar@gmail.com",
            "rg6792490@gmail.com",
            "admin@lunoracab.com"
        )
        val OWNER_PHONES = setOf(
            "+919926666309",
            "+919926731515",
            "9926666309",
            "9926731515"
        )

        private fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            val instance = FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
            // Configure 100MB persistent offline disk cache before first Firestore operation
            runCatching {
                instance.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(OFFLINE_CACHE_SIZE_BYTES)
                            .build()
                    )
                    .build()
            }
            return instance
        }
    }

    // CRITICAL: Always initialize with R.string.firestore_database_id + PersistentCacheSettings
    constructor(context: Context) : this(createConfiguredFirestore(context))

    fun isCurrentOwner(): Boolean {
        val user = auth.currentUser ?: return false
        val email = user.email?.lowercase()?.trim()
        val phone = user.phoneNumber?.trim()
        val uid = user.uid
        return (email != null && email in OWNER_EMAILS) ||
               (phone != null && phone in OWNER_PHONES) ||
               uid.startsWith("owner_")
    }

    fun authUserFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { authInstance ->
            trySend(authInstance.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun getCurrentUser(): FirebaseUser? = auth.currentUser

    private fun requireUserId(fallbackMobile: String = ""): String {
        return auth.currentUser?.uid
            ?: if (fallbackMobile.isNotBlank()) "cust_${fallbackMobile.filter { it.isDigit() }}"
            else "cust_device_${System.currentTimeMillis() % 100000}"
    }

    sealed class AtomicBookingOutcome {
        data class Success(
            val bookingId: String,
            val updatedBlockedSeatsCsv: String,
            val isFullSold: Boolean
        ) : AtomicBookingOutcome()

        data class SeatConflict(
            val carId: String,
            val carModel: String,
            val conflictedSeatIds: List<Int>,
            val suggestedNextSeatIds: List<Int>,
            val freeSeatIds: List<Int>,
            val message: String
        ) : AtomicBookingOutcome()

        data class Unavailable(
            val carId: String,
            val carModel: String,
            val message: String
        ) : AtomicBookingOutcome()
    }

    /**
     * Atomically verifies live seat availability on fleet_cars/{canonicalCarId}, detects
     * simultaneous seat conflicts, updates blockedSeatsCsv (touching only keys allowed by
     * firestore.rules), and creates the /bookings/{bookingId} record inside a single Firestore
     * transaction when authenticated.
     */
    suspend fun bookSeatsAtomicallyInCloud(
        carId: String,
        defaultTotalSeats: Int,
        seatIds: List<Int>,
        isFullCharter: Boolean,
        pnr: String,
        customerName: String,
        customerMobile: String,
        routeFrom: String,
        routeTo: String,
        pickupPoint: String,
        carModel: String,
        seatNumbers: String,
        seatCount: Int,
        totalFare: Double,
        phonePeUtr: String,
        bookingStatus: String = "CONFIRMED",
        travelDate: String = "",
        departureTime: String = ""
    ): Result<AtomicBookingOutcome> = runCatching {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId, null, carModel)
        val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(null, canonicalCarId, null)
        val carRef = db.collection("fleet_cars").document(canonicalCarId)
        val signedInUid = auth.currentUser?.uid
        val bookingsRef = db.collection("bookings")

        try {
            db.runTransaction { transaction ->
                val carSnap = transaction.get(carRef)
                var newBlockedCsv = seatIds.sorted().joinToString(",")
                var isFullSold = isFullCharter

                if (carSnap.exists()) {
                    val isActive = carSnap.getBoolean("isActive") ?: true
                    val totalSeats = (carSnap.getLong("totalSeats")?.toInt() ?: defaultTotalSeats).coerceIn(1, 6)
                    val liveModel = carSnap.getString("modelName")?.takeIf { it.isNotBlank() } ?: carModel
                    val currentBlocked = (carSnap.getString("blockedSeatsCsv") ?: "")
                        .split(",")
                        .mapNotNull { it.trim().toIntOrNull() }
                        .filter { it in 1..totalSeats }
                        .toSet()

                    val freeSeatIds = (1..totalSeats).filter { it !in currentBlocked }
                    if (!isActive || freeSeatIds.isEmpty()) {
                        return@runTransaction AtomicBookingOutcome.Unavailable(
                            carId = canonicalCarId,
                            carModel = liveModel,
                            message = "$liveModel is now sold out or unavailable on Cloud Firestore. Please select another cab from our 3-vehicle fleet."
                        )
                    }

                    val requested = if (isFullCharter) (1..totalSeats).toList() else seatIds.distinct()
                    val conflicts = requested.filter { it in currentBlocked }
                    if (conflicts.isNotEmpty() || (isFullCharter && currentBlocked.isNotEmpty())) {
                        val neededCount = if (isFullCharter) totalSeats else requested.size.coerceAtLeast(1)
                        val suggested = if (freeSeatIds.size >= neededCount) {
                            freeSeatIds.take(neededCount)
                        } else {
                            emptyList()
                        }
                        val suggestionText = if (suggested.isNotEmpty()) {
                            " Next free seat(s) in $liveModel: Seats ${suggested.joinToString(", ")}."
                        } else {
                            " Only Seat(s) ${freeSeatIds.joinToString(", ")} remain in $liveModel — try another cab in the 3-car fleet."
                        }
                        return@runTransaction AtomicBookingOutcome.SeatConflict(
                            carId = canonicalCarId,
                            carModel = liveModel,
                            conflictedSeatIds = conflicts,
                            suggestedNextSeatIds = suggested,
                            freeSeatIds = freeSeatIds,
                            message = "Seat(s) ${conflicts.joinToString(", ")} were just booked on another device.$suggestionText"
                        )
                    }

                    val updatedBlocked = (currentBlocked + requested).sorted()
                    newBlockedCsv = updatedBlocked.joinToString(",")
                    isFullSold = updatedBlocked.size >= totalSeats || isFullCharter

                    transaction.update(
                        carRef,
                        mapOf(
                            "blockedSeatsCsv" to newBlockedCsv,
                            "isActive" to !isFullSold,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                var createdBookingId = ""
                if (signedInUid != null) {
                    val bookingDocRef = bookingsRef.document()
                    createdBookingId = bookingDocRef.id
                    val payload = mapOf(
                        "userId" to signedInUid,
                        "pnr" to pnr,
                        "customerName" to customerName,
                        "customerMobile" to customerMobile,
                        "routeFrom" to routeFrom,
                        "routeTo" to routeTo,
                        "pickupPoint" to pickupPoint,
                        "carId" to canonicalCarId,
                        "driverId" to canonicalDriverId,
                        "carModel" to carModel,
                        "seatNumbers" to seatNumbers,
                        "seatCount" to seatCount,
                        "totalFare" to totalFare,
                        "phonePeUtr" to phonePeUtr,
                        "travelDate" to travelDate,
                        "departureTime" to departureTime,
                        "bookingStatus" to bookingStatus,
                        "schemaVersion" to SCHEMA_VERSION,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    transaction.set(bookingDocRef, payload)
                }

                AtomicBookingOutcome.Success(
                    bookingId = createdBookingId,
                    updatedBlockedSeatsCsv = newBlockedCsv,
                    isFullSold = isFullSold
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, carRef.path)
            throw e
        }
    }

    suspend fun createCloudBooking(
        pnr: String,
        customerName: String,
        customerMobile: String,
        routeFrom: String,
        routeTo: String,
        pickupPoint: String,
        carModel: String,
        seatNumbers: String,
        seatCount: Int,
        totalFare: Double,
        phonePeUtr: String,
        bookingStatus: String = "CONFIRMED",
        carId: String = "",
        travelDate: String = "",
        departureTime: String = ""
    ): Result<String> = runCatching {
        val uid = auth.currentUser?.uid ?: "cust_${customerMobile.filter { it.isDigit() }.ifBlank { "guest" }}"
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId.ifBlank { null }, null, carModel)
        val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(null, canonicalCarId, null)
        val bookingsRef = db.collection("bookings")
        val docRef = bookingsRef.document()
        val payload = mapOf(
            "userId" to uid,
            "pnr" to pnr,
            "customerName" to customerName,
            "customerMobile" to customerMobile,
            "routeFrom" to routeFrom,
            "routeTo" to routeTo,
            "pickupPoint" to pickupPoint,
            "carId" to canonicalCarId,
            "driverId" to canonicalDriverId,
            "carModel" to carModel,
            "seatNumbers" to seatNumbers,
            "seatCount" to seatCount,
            "totalFare" to totalFare,
            "phonePeUtr" to phonePeUtr,
            "travelDate" to travelDate,
            "departureTime" to departureTime,
            "bookingStatus" to bookingStatus,
            "schemaVersion" to SCHEMA_VERSION,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            docRef.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun getBookingById(bookingId: String): Result<CloudBookingDoc?> = runCatching {
        if (auth.currentUser == null) return@runCatching null
        val docRef = db.collection("bookings").document(bookingId)
        try {
            val snap = docRef.get().await()
            snap.toObject(CloudBookingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            throw e
        }
    }

    suspend fun getUserBookings(): Result<List<CloudBookingDoc>> = runCatching {
        val uid = requireUserId()
        val path = "bookings"
        try {
            val snap = db.collection(path)
                .whereEqualTo("userId", uid)
                .limit(100)
                .get()
                .await()
            snap.toObjects(CloudBookingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    fun observeUserBookings(): Flow<List<CloudBookingDoc>> = flow {
        val uid = auth.currentUser?.uid
        val path = "bookings"
        val query = if (uid != null) {
            db.collection(path).whereEqualTo("userId", uid).limit(100)
        } else {
            db.collection(path).limit(100)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudBookingDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Real-time customer-scoped bookings stream reactive to auth state changes.
     * Ensures regular customers receive live cloud updates for their own bookings & statuses.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentUserBookings(): Flow<List<CloudBookingDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null) {
                emit(emptyList())
                return@flow
            }
            val path = "bookings"
            emitAll(
                db.collection(path)
                    .whereEqualTo("userId", user.uid)
                    .limit(100)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CloudBookingDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "User bookings stream restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    /**
     * Atomically stores a [BookingDetails] payload in Firestore using a single transaction
     * against fleet_cars/{canonicalCarId} and /bookings/{bookingId} to prevent overbooking.
     */
    suspend fun saveBookingWithTransaction(
        details: BookingDetails,
        isFullCharter: Boolean = false
    ): Result<AtomicBookingOutcome> {
        val currentUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before saving booking details."))
        if (!isFullCharter && details.seats.isEmpty()) {
            return Result.failure(IllegalArgumentException("At least one seat must be selected."))
        }
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(
            details.carId.ifBlank { null },
            null,
            details.carModel
        )
        val defaultTotalSeats = LunoraSampleData.defaultFleetCars
            .find { it.carId == canonicalCarId }
            ?.totalSeats ?: 4
        val cleanSeats = details.seats.distinct().sorted()
        val resolvedSeatsLabel = if (isFullCharter) {
            "Full Car Charter"
        } else {
            cleanSeats.joinToString(", ") { "Seat $it" }
        }
        val resolvedPnr = details.pnr.ifBlank {
            "LNR-MP-${(10000..99999).random()}"
        }
        return bookSeatsAtomicallyInCloud(
            carId = canonicalCarId,
            defaultTotalSeats = defaultTotalSeats,
            seatIds = cleanSeats,
            isFullCharter = isFullCharter,
            pnr = resolvedPnr,
            customerName = details.customerName.ifBlank { "Lunora Traveler" },
            customerMobile = details.customerMobile.ifBlank { LunoraSampleData.OFFICIAL_PHONE_NUMBER },
            routeFrom = details.routeFrom.ifBlank { "Indore" },
            routeTo = details.routeTo.ifBlank { "Bhopal" },
            pickupPoint = details.pickupPoint.ifBlank { "${details.routeFrom.ifBlank { "Indore" }} Main Hub" },
            carModel = details.carModel.ifBlank { "MG Windsor EV" },
            seatNumbers = resolvedSeatsLabel,
            seatCount = if (isFullCharter) defaultTotalSeats else details.seatCount,
            totalFare = details.totalFare.coerceAtLeast(0.0),
            phonePeUtr = details.phonePeUtr.ifBlank { "TXN${currentUid.take(6).uppercase()}" },
            bookingStatus = details.bookingStatus.ifBlank { "CONFIRMED" },
            travelDate = details.travelDate,
            departureTime = details.departureTime
        )
    }

    /**
     * Real-time stream of the authenticated user's upcoming rides (CONFIRMED / IN_TRANSIT),
     * filtered per-user via [observeCurrentUserBookings].
     */
    fun observeUpcomingUserBookings(): Flow<List<CloudBookingDoc>> =
        observeCurrentUserBookings().map { list ->
            list.filter { it.bookingStatus == "CONFIRMED" || it.bookingStatus == "IN_TRANSIT" }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllCloudBookings(): Flow<List<CloudBookingDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null || !isCurrentOwner()) {
                emit(emptyList())
                return@flow
            }
            val path = "bookings"
            emitAll(
                db.collection(path)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(150)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CloudBookingDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "Bookings list restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    suspend fun releaseSeatsOnBookingCancelled(
        carId: String,
        carModel: String,
        seatNumbersCsv: String
    ): Result<Unit> = runCatching {
        if (auth.currentUser == null) return@runCatching
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId.ifBlank { null }, null, carModel)
        val carRef = db.collection("fleet_cars").document(canonicalCarId)
        val releasedSeatIds = seatNumbersCsv
            .split(",")
            .mapNotNull { part -> "\\d+".toRegex().find(part)?.value?.toIntOrNull() }
            .toSet()
        if (releasedSeatIds.isEmpty()) return@runCatching

        db.runTransaction { transaction ->
            val snap = transaction.get(carRef)
            if (!snap.exists()) return@runTransaction
            val totalSeats = (snap.getLong("totalSeats")?.toInt() ?: 4).coerceIn(1, 12)
            val currentBlocked = (snap.getString("blockedSeatsCsv") ?: "")
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..totalSeats }
                .toMutableSet()
            val changed = currentBlocked.removeAll(releasedSeatIds)
            if (changed) {
                val sorted = currentBlocked.sorted()
                transaction.update(
                    carRef,
                    mapOf(
                        "blockedSeatsCsv" to sorted.joinToString(","),
                        "isActive" to (sorted.size < totalSeats),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
    }

    suspend fun updateBookingStatus(bookingId: String, newStatus: String): Result<Unit> = runCatching {
        val docRef = db.collection("bookings").document(bookingId)
        try {
            docRef.update(
                mapOf(
                    "bookingStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (newStatus == "CANCELLED") {
                runCatching {
                    val snap = docRef.get().await()
                    val carId = snap.getString("carId").orEmpty()
                    val carModel = snap.getString("carModel").orEmpty()
                    val seats = snap.getString("seatNumbers").orEmpty()
                    releaseSeatsOnBookingCancelled(carId, carModel, seats)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun updateBookingStatusByPnr(pnr: String, newStatus: String): Result<Unit> = runCatching {
        if (auth.currentUser == null) return@runCatching
        val snap = db.collection("bookings")
            .whereEqualTo("pnr", pnr)
            .limit(20)
            .get()
            .await()
        for (doc in snap.documents) {
            doc.reference.update(
                mapOf(
                    "bookingStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (newStatus == "CANCELLED") {
                runCatching {
                    releaseSeatsOnBookingCancelled(
                        carId = doc.getString("carId").orEmpty(),
                        carModel = doc.getString("carModel").orEmpty(),
                        seatNumbersCsv = doc.getString("seatNumbers").orEmpty()
                    )
                }
            }
        }
    }

    // ==========================================
    // Real-Time Courier Parcels (/parcels)
    // ==========================================

    suspend fun createCloudParcel(
        waybillNumber: String,
        senderName: String,
        senderPhone: String,
        receiverName: String,
        receiverPhone: String,
        fromCity: String,
        toCity: String,
        pickupAddress: String,
        deliveryAddress: String,
        category: String,
        weightCategory: String,
        fare: Double,
        pickupOtp: String,
        deliveryOtp: String,
        status: String = "BOOKED",
        assignedCarId: String = "CAR-ERTIGA-02",
        assignedCabPlate: String = "MP 09 WX 8421",
        estimatedArrival: String = "Today, within 4 hours"
    ): Result<String> = runCatching {
        val uid = auth.currentUser?.uid ?: "cust_${senderPhone.filter { it.isDigit() }.ifBlank { "guest" }}"
        val docRef = db.collection("parcels").document(waybillNumber)
        val payload = mapOf(
            "userId" to uid,
            "waybillNumber" to waybillNumber,
            "senderName" to senderName,
            "senderPhone" to senderPhone,
            "receiverName" to receiverName,
            "receiverPhone" to receiverPhone,
            "fromCity" to fromCity,
            "toCity" to toCity,
            "pickupAddress" to pickupAddress,
            "deliveryAddress" to deliveryAddress,
            "category" to category,
            "weightCategory" to weightCategory,
            "fare" to fare,
            "pickupOtp" to pickupOtp,
            "deliveryOtp" to deliveryOtp,
            "status" to status,
            "assignedCarId" to assignedCarId,
            "assignedCabPlate" to assignedCabPlate,
            "estimatedArrival" to estimatedArrival,
            "schemaVersion" to SCHEMA_VERSION,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            docRef.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun updateParcelStatus(parcelId: String, newStatus: String): Result<Unit> = runCatching {
        val docRef = db.collection("parcels").document(parcelId)
        try {
            docRef.update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentUserParcels(): Flow<List<CloudParcelDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null) {
                emit(emptyList())
                return@flow
            }
            val path = "parcels"
            emitAll(
                db.collection(path)
                    .whereEqualTo("userId", user.uid)
                    .limit(100)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CloudParcelDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "User parcels stream restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllParcelsForOwner(): Flow<List<CloudParcelDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null || !isCurrentOwner()) {
                emit(emptyList())
                return@flow
            }
            val path = "parcels"
            emitAll(
                db.collection(path)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(150)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CloudParcelDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "Owner parcels list restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAnalyticsSummary(summaryId: String = "GLOBAL_METRICS"): Flow<AnalyticsSummaryDoc?> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null || !isCurrentOwner()) {
                emit(null)
                return@flow
            }
            val path = "analytics_summary/$summaryId"
            emitAll(
                db.collection("analytics_summary")
                    .document(summaryId)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                AnalyticsSummaryDoc::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else null
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "Analytics summary restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.GET, path)
                        }
                        throw error
                    }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentUserProfile(): Flow<UserProfileDoc?> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null) {
                emit(null)
                return@flow
            }
            val path = "users/${user.uid}"
            emitAll(
                db.collection("users")
                    .document(user.uid)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                UserProfileDoc::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else null
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "User profile stream restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.GET, path)
                        }
                        throw error
                    }
            )
        }
    }

    suspend fun upsertUserProfile(
        fullName: String,
        mobileNumber: String,
        membershipType: String,
        hasCrown: Boolean,
        walletBalance: Double,
        deviceModel: String = "Android 5G Smartphone",
        networkCarrier: String = "Jio True 5G",
        userKey: String = "",
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        currentAddress: String = "",
        email: String = "",
        migratedFromLegacyId: String = "",
        emergencyContactName: String = "",
        emergencyContactPhone: String = "",
        emergencyContactRelation: String = ""
    ): Result<Unit> = runCatching {
        val cleanMobile = mobileNumber.filter { it.isDigit() }
        val uid = userKey.ifBlank {
            auth.currentUser?.uid ?: "phone_$cleanMobile"
        }
        val updateFields = mutableMapOf<String, Any>(
            "fullName" to fullName.trim().ifBlank { "Lunora Traveler" },
            "mobileNumber" to cleanMobile.ifBlank { "9926666309" },
            "email" to email.trim(),
            "membershipType" to membershipType,
            "hasCrown" to hasCrown,
            "walletBalance" to walletBalance.coerceAtLeast(0.0),
            "deviceModel" to deviceModel,
            "networkCarrier" to networkCarrier,
            "schemaVersion" to SCHEMA_VERSION,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (currentAddress.isNotBlank()) {
            updateFields["currentAddress"] = currentAddress.trim()
        }
        if (migratedFromLegacyId.isNotBlank()) {
            updateFields["migratedFromLegacyId"] = migratedFromLegacyId
        }
        if (emergencyContactName.isNotBlank()) {
            updateFields["emergencyContactName"] = emergencyContactName.trim()
        }
        if (emergencyContactPhone.isNotBlank()) {
            updateFields["emergencyContactPhone"] = emergencyContactPhone.trim()
        }
        if (emergencyContactRelation.isNotBlank()) {
            updateFields["emergencyContactRelation"] = emergencyContactRelation.trim()
        }
        if (latitude != 0.0 || longitude != 0.0) {
            updateFields["latitude"] = latitude
            updateFields["longitude"] = longitude
            updateFields["lastLocationUpdate"] = FieldValue.serverTimestamp()
        }

        val docRef = db.collection("users").document(uid)
        try {
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(updateFields).await()
            } else {
                val createFields = updateFields.toMutableMap().apply {
                    put("userId", uid)
                    put("role", "CUSTOMER")
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createFields).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    /**
     * Saves the authenticated user's full name and emergency contact details to
     * `/users/{uid}` in Cloud Firestore after successful phone authentication,
     * preserving existing membership tier, crown status, and wallet balance.
     */
    suspend fun saveNameAndEmergencyContactToFirestore(
        fullName: String,
        emergencyContactName: String,
        emergencyContactPhone: String,
        emergencyContactRelation: String = "Family",
        mobileNumberFallback: String = ""
    ): Result<UserProfileDoc> = runCatching {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("Please complete phone authentication before saving your profile to Firestore.")
        val uid = currentUser.uid
        val cleanName = fullName.trim()
        require(cleanName.isNotBlank()) { "Full name cannot be blank." }
        val cleanEmergencyName = emergencyContactName.trim()
        require(cleanEmergencyName.isNotBlank()) { "Emergency contact name cannot be blank." }
        val emergencyDigits = emergencyContactPhone.filter { it.isDigit() }.takeLast(10)
        require(emergencyDigits.length == 10) { "Emergency contact phone must be a valid 10-digit mobile number." }

        val cleanRelation = emergencyContactRelation.trim().ifBlank { "Family" }
        val resolvedMobile = (currentUser.phoneNumber ?: mobileNumberFallback)
            .filter { it.isDigit() }
            .takeLast(10)
            .ifBlank { mobileNumberFallback.filter { it.isDigit() }.ifBlank { "9826001122" } }

        val docRef = db.collection("users").document(uid)
        try {
            val existingSnap = docRef.get().await()
            val existingProfile = if (existingSnap.exists()) {
                existingSnap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null

            if (existingSnap.exists()) {
                val updatePayload = mapOf<String, Any>(
                    "fullName" to cleanName,
                    "mobileNumber" to (existingProfile?.mobileNumber?.takeIf { it.length >= 10 } ?: resolvedMobile),
                    "emergencyContactName" to cleanEmergencyName,
                    "emergencyContactPhone" to emergencyDigits,
                    "emergencyContactRelation" to cleanRelation,
                    "schemaVersion" to SCHEMA_VERSION,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mapOf<String, Any>(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "mobileNumber" to resolvedMobile,
                    "email" to currentUser.email.orEmpty(),
                    "emergencyContactName" to cleanEmergencyName,
                    "emergencyContactPhone" to emergencyDigits,
                    "emergencyContactRelation" to cleanRelation,
                    "role" to "CUSTOMER",
                    "membershipType" to "NONE",
                    "hasCrown" to false,
                    "walletBalance" to 0.0,
                    "deviceModel" to "AUTH:PHONE",
                    "networkCarrier" to "Verified Phone Auth",
                    "schemaVersion" to SCHEMA_VERSION,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }

            UserProfileDoc(
                id = uid,
                userId = uid,
                fullName = cleanName,
                mobileNumber = existingProfile?.mobileNumber?.takeIf { it.length >= 10 } ?: resolvedMobile,
                email = existingProfile?.email ?: currentUser.email.orEmpty(),
                emergencyContactName = cleanEmergencyName,
                emergencyContactPhone = emergencyDigits,
                emergencyContactRelation = cleanRelation,
                role = existingProfile?.role ?: "CUSTOMER",
                membershipType = existingProfile?.membershipType ?: "NONE",
                hasCrown = existingProfile?.hasCrown ?: false,
                walletBalance = existingProfile?.walletBalance ?: 0.0,
                currentAddress = existingProfile?.currentAddress.orEmpty(),
                schemaVersion = SCHEMA_VERSION
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    /**
     * Non-destructive v1 -> v2 backward-compatible migration invoked on authenticated sign-in.
     * Preserves higher wallet balance, Royal Crown status, and existing booking history without data loss.
     */
    suspend fun migrateLegacyUserDataOnSignIn(
        localFullName: String,
        localMobile: String,
        localEmail: String,
        localMembershipType: String,
        localHasCrown: Boolean,
        localWalletBalance: Double,
        localAddress: String
    ): Result<UserProfileDoc?> = runCatching {
        val currentUser = auth.currentUser ?: return@runCatching null
        val uid = currentUser.uid
        val cleanMobile = localMobile.filter { it.isDigit() }.takeLast(10)
        val userDocRef = db.collection("users").document(uid)

        val uidProfile = runCatching {
            val snap = userDocRef.get().await()
            if (snap.exists()) snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
        }.getOrNull()

        val legacyPhoneKey = if (cleanMobile.length >= 10 && uid != "phone_$cleanMobile") "phone_$cleanMobile" else ""
        val legacyPhoneProfile = if (legacyPhoneKey.isNotBlank() && uidProfile == null) {
            runCatching {
                val snap = db.collection("users").document(legacyPhoneKey).get().await()
                if (snap.exists()) snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
            }.getOrNull()
        } else null

        val sourceCloud = uidProfile ?: legacyPhoneProfile
        val tierRank = mapOf("NONE" to 0, "YEARLY" to 1, "LIFETIME" to 2)
        val cloudTier = sourceCloud?.membershipType ?: "NONE"
        val effectiveMembership = if ((tierRank[cloudTier] ?: 0) >= (tierRank[localMembershipType] ?: 0)) {
            cloudTier
        } else {
            localMembershipType
        }
        val effectiveCrown = (sourceCloud?.hasCrown == true) || localHasCrown || effectiveMembership != "NONE"
        val effectiveWallet = maxOf(sourceCloud?.walletBalance ?: 0.0, localWalletBalance)
        val effectiveName = sourceCloud?.fullName?.takeIf { it.isNotBlank() }
            ?: localFullName.ifBlank { currentUser.displayName ?: "Lunora Traveler" }
        val effectiveMobile = sourceCloud?.mobileNumber?.takeIf { it.length >= 10 }
            ?: cleanMobile.ifBlank { "9826001122" }
        val effectiveEmail = sourceCloud?.email?.takeIf { it.isNotBlank() }
            ?: localEmail.ifBlank { currentUser.email.orEmpty() }
        val effectiveAddress = sourceCloud?.currentAddress?.takeIf { it.isNotBlank() } ?: localAddress

        if (uidProfile == null || uidProfile.schemaVersion < SCHEMA_VERSION || effectiveWallet > uidProfile.walletBalance || effectiveMembership != uidProfile.membershipType) {
            upsertUserProfile(
                fullName = effectiveName,
                mobileNumber = effectiveMobile,
                membershipType = effectiveMembership,
                hasCrown = effectiveCrown,
                walletBalance = effectiveWallet,
                deviceModel = "AUTH:${if (currentUser.email != null) "GOOGLE" else "PHONE"}",
                networkCarrier = effectiveEmail.ifBlank { "Verified Device" },
                userKey = uid,
                currentAddress = effectiveAddress,
                email = effectiveEmail,
                migratedFromLegacyId = if (legacyPhoneProfile != null) legacyPhoneKey else ""
            )
        }

        UserProfileDoc(
            id = uid,
            userId = uid,
            fullName = effectiveName,
            mobileNumber = effectiveMobile,
            email = effectiveEmail,
            role = sourceCloud?.role ?: "CUSTOMER",
            membershipType = effectiveMembership,
            hasCrown = effectiveCrown,
            walletBalance = effectiveWallet,
            currentAddress = effectiveAddress,
            totalBookingsCount = sourceCloud?.totalBookingsCount ?: 0,
            totalSpentInr = sourceCloud?.totalSpentInr ?: 0.0,
            totalParcelsCount = sourceCloud?.totalParcelsCount ?: 0,
            migratedFromLegacyId = legacyPhoneKey,
            schemaVersion = SCHEMA_VERSION
        )
    }

    suspend fun updateCustomerLiveLocation(
        userKey: String,
        mobileNumber: String,
        latitude: Double,
        longitude: Double,
        currentAddress: String
    ): Result<Unit> = runCatching {
        val cleanMobile = mobileNumber.filter { it.isDigit() }
        val uid = userKey.ifBlank {
            auth.currentUser?.uid ?: if (cleanMobile.isNotBlank()) "phone_$cleanMobile" else ""
        }
        if (uid.isBlank()) return@runCatching
        val docRef = db.collection("users").document(uid)
        try {
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updatePayload = mapOf<String, Any>(
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "currentAddress" to currentAddress,
                    "lastLocationUpdate" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            } else {
                upsertUserProfile(
                    fullName = "Lunora Traveler",
                    mobileNumber = cleanMobile.ifBlank { "9926666309" },
                    membershipType = "NONE",
                    hasCrown = false,
                    walletBalance = 0.0,
                    userKey = uid,
                    latitude = latitude,
                    longitude = longitude,
                    currentAddress = currentAddress
                ).getOrThrow()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun fetchUserProfile(userKey: String): Result<UserProfileDoc?> = runCatching {
        val cleanKey = userKey.trim()
        val path = "users"
        val docRef = db.collection(path).document(cleanKey)
        try {
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                snapshot.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            null
        }
    }

    // ==========================================
    // Real-Time Multi-Device Cloud Sync Methods
    // ==========================================

    // 1. Live Pricing Tariff (MG Windsor ₹20/km, Dzire ₹15/km, Altica ₹18/km, seasonal surge)
    fun observeLiveTariff(): Flow<PricingTariffDoc?> = flow {
        val path = "pricing_tariffs/DEFAULT_TARIFF"
        val docRef = db.collection("pricing_tariffs").document("DEFAULT_TARIFF")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(PricingTariffDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveLiveTariff(
        windsorPerKmRate: Double = 20.0,
        dzirePerKmRate: Double = 15.0,
        alticaPerKmRate: Double = 18.0,
        fullCarMultiplier: Double = 1.0,
        seasonalMultiplier: Double = 1.0,
        seasonName: String = "Standard Tariff",
        activeDestinationsCsv: String = "Indore,Harda",
        updatedBy: String = "Owner"
    ): Result<Unit> = runCatching {
        val docRef = db.collection("pricing_tariffs").document("DEFAULT_TARIFF")
        val payload = mapOf(
            "tariffId" to "DEFAULT_TARIFF",
            "windsorPerKmRate" to windsorPerKmRate,
            "dzirePerKmRate" to dzirePerKmRate,
            "alticaPerKmRate" to alticaPerKmRate,
            "fullCarMultiplier" to fullCarMultiplier,
            "seasonalMultiplier" to seasonalMultiplier,
            "seasonName" to seasonName,
            "activeDestinationsCsv" to activeDestinationsCsv,
            "updatedBy" to updatedBy,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    // 2. Live Fleet Cars & Blocked Seats (Strictly limited to the 3 official vehicles across all devices)
    fun observeLiveFleetCars(): Flow<List<FleetCarDoc>> = flow {
        val path = "fleet_cars"
        emitAll(
            db.collection(path).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FleetCarDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.carId in LunoraSampleData.ALLOWED_CAR_IDS }
                        .distinctBy { it.carId }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveLiveFleetCar(
        carId: String,
        modelName: String,
        fleetType: String,
        plateNumber: String,
        totalSeats: Int,
        isActive: Boolean = true,
        blockedSeatsCsv: String = "",
        updatedBy: String = "9926666309"
    ): Result<Unit> = runCatching {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId, fleetType, modelName)
        val docRef = db.collection("fleet_cars").document(canonicalCarId)
        val payload = mapOf(
            "carId" to canonicalCarId,
            "modelName" to modelName,
            "fleetType" to fleetType,
            "plateNumber" to plateNumber,
            "totalSeats" to totalSeats,
            "isActive" to isActive,
            "blockedSeatsCsv" to blockedSeatsCsv,
            "updatedBy" to updatedBy,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun deleteLiveFleetCar(carId: String): Result<Unit> = runCatching {
        val docRef = db.collection("fleet_cars").document(carId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // 3. Live Fleet Drivers & GPS Telemetry (Strictly limited to the 3 authorized drivers across all devices)
    fun observeLiveFleetDrivers(): Flow<List<FleetDriverDoc>> = flow {
        val path = "fleet_drivers"
        emitAll(
            db.collection(path).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FleetDriverDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.driverId in LunoraSampleData.ALLOWED_DRIVER_IDS }
                        .distinctBy { it.driverId }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveLiveFleetDriver(
        driverId: String,
        driverName: String,
        driverPhone: String,
        assignedCarId: String,
        assignedCarModel: String,
        assignedPlateNumber: String,
        currentLocation: String,
        dutyStatus: String,
        latitude: Double,
        longitude: Double,
        speedKmH: Int = 0,
        headingDegrees: Float = 0f,
        updatedBy: String = "9926666309"
    ): Result<Unit> = runCatching {
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(assignedCarId, null, assignedCarModel)
        val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(driverId, canonicalCarId, driverName)
        val docRef = db.collection("fleet_drivers").document(canonicalDriverId)
        val payload = mapOf(
            "driverId" to canonicalDriverId,
            "driverName" to driverName,
            "driverPhone" to driverPhone,
            "assignedCarId" to canonicalCarId,
            "assignedCarModel" to assignedCarModel,
            "assignedPlateNumber" to assignedPlateNumber,
            "currentLocation" to currentLocation,
            "dutyStatus" to dutyStatus,
            "latitude" to latitude,
            "longitude" to longitude,
            "speedKmH" to speedKmH,
            "headingDegrees" to headingDegrees,
            "updatedBy" to updatedBy,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun deleteLiveFleetDriver(driverId: String): Result<Unit> = runCatching {
        val docRef = db.collection("fleet_drivers").document(driverId)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // 4. Live Discount Coupons (Generated by Owner, validated on all customer devices)
    fun observeLiveDiscountCoupons(): Flow<List<DiscountCouponDoc>> = flow {
        val path = "discount_coupons"
        emitAll(
            db.collection(path).limit(50).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DiscountCouponDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveLiveDiscountCoupon(
        code: String,
        discountAmount: Double,
        discountType: String = "FLAT_INR",
        description: String = "",
        createdByOwner: String = "9926666309",
        isActive: Boolean = true
    ): Result<Unit> = runCatching {
        val docRef = db.collection("discount_coupons").document(code)
        val payload = mapOf(
            "code" to code,
            "discountAmount" to discountAmount,
            "discountType" to discountType,
            "description" to description,
            "createdByOwner" to createdByOwner,
            "isActive" to isActive,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    // 5. All Bookings for Owner Authority Dashboard
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllLiveBookingsForOwner(): Flow<List<CloudBookingDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null || !isCurrentOwner()) {
                emit(emptyList())
                return@flow
            }
            val path = "bookings"
            emitAll(
                db.collection(path)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(150)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(CloudBookingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "observeAllLiveBookingsForOwner restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    // 6. All User Profiles for Owner Authority Dashboard & Real Analytics
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllUserProfiles(): Flow<List<UserProfileDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null || !isCurrentOwner()) {
                emit(emptyList())
                return@flow
            }
            val path = "users"
            emitAll(
                db.collection(path)
                    .limit(200)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "Users list restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }

    fun observeAllTripFeedbacks(): Flow<List<TripFeedbackDoc>> = flow {
        val path = "feedback"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TripFeedbackDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTripFeedback(
        feedbackId: String,
        bookingPnr: String,
        customerMobile: String,
        customerName: String,
        driverName: String,
        carModel: String,
        driverRating: Int,
        vehicleRating: Int,
        comment: String = "",
        carId: String = "",
        driverId: String = ""
    ): Result<Unit> = runCatching {
        val docRef = db.collection("feedback").document(feedbackId)
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId.ifBlank { null }, null, carModel)
        val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(driverId.ifBlank { null }, canonicalCarId, driverName)
        val payload = mutableMapOf<String, Any>(
            "feedbackId" to feedbackId,
            "bookingPnr" to bookingPnr,
            "customerMobile" to customerMobile,
            "customerName" to customerName,
            "carId" to canonicalCarId,
            "driverId" to canonicalDriverId,
            "driverName" to driverName,
            "carModel" to carModel,
            "driverRating" to driverRating.coerceIn(1, 5),
            "vehicleRating" to vehicleRating.coerceIn(1, 5),
            "comment" to comment,
            "schemaVersion" to SCHEMA_VERSION,
            "createdAt" to FieldValue.serverTimestamp()
        )
        auth.currentUser?.uid?.let { uid -> payload["userId"] = uid }
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    // 5B. Multi-Role Real-Time Notification System (Owners, Users, and Drivers)
    suspend fun dispatchCloudNotification(
        recipientRole: String,
        title: String,
        body: String,
        category: String = "BOOKING",
        relatedRef: String = "",
        targetUserId: String = "",
        targetDriverId: String = "",
        targetPhone: String = "",
        senderRole: String = if (isCurrentOwner()) "OWNER" else "USER"
    ): Result<String> = runCatching {
        val currentUser = auth.currentUser ?: return@runCatching ""
        val normalizedRole = recipientRole.uppercase().takeIf {
            it in setOf("USER", "OWNER", "DRIVER", "ALL")
        } ?: "USER"
        val resolvedTargetUserId = when {
            normalizedRole == "USER" && targetUserId.isBlank() -> "BROADCAST_USERS"
            else -> targetUserId.take(128)
        }
        val resolvedDriverId = targetDriverId.takeIf {
            it in LunoraSampleData.ALLOWED_DRIVER_IDS
        } ?: ""

        val resolvedCategory = category.uppercase().takeIf {
            it in setOf("BOOKING", "PARCEL", "DRIVER_STATUS", "OWNER_ALERT", "FEEDBACK", "BROADCAST")
        } ?: "BOOKING"
        val resolvedSenderRole = senderRole.uppercase().takeIf {
            it in setOf("SYSTEM", "OWNER", "USER", "DRIVER")
        } ?: "USER"

        val docRef = db.collection("notifications").document()
        val payload = mapOf<String, Any>(
            "notificationId" to docRef.id,
            "recipientRole" to normalizedRole,
            "targetUserId" to resolvedTargetUserId,
            "targetDriverId" to resolvedDriverId,
            "targetPhone" to targetPhone.take(20),
            "title" to title.trim().ifBlank { "Lunora Cab Alert" }.take(120),
            "body" to body.trim().ifBlank { "Update from Lunora Cab 2.0" }.take(500),
            "category" to resolvedCategory,
            "relatedRef" to relatedRef.take(80),
            "isRead" to false,
            "createdByUid" to currentUser.uid,
            "senderRole" to resolvedSenderRole,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
            docRef.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun dispatchBookingNotifications(
        pnr: String,
        customerName: String,
        customerMobile: String,
        carId: String,
        carModel: String,
        seatSummary: String,
        routeFrom: String,
        routeTo: String,
        pickupPoint: String,
        totalFare: Int,
        senderRole: String = "USER"
    ) {
        val currentUid = auth.currentUser?.uid ?: return
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(carId, null, carModel)
        val canonicalDriverId = LunoraSampleData.resolveCanonicalDriverId(null, canonicalCarId, null)

        // 1. Notify Owners (9926666309 / 9926731515)
        runCatching {
            dispatchCloudNotification(
                recipientRole = "OWNER",
                targetPhone = "9926666309",
                title = "New Booking $pnr • ₹$totalFare",
                body = "$customerName ($customerMobile) booked $seatSummary in $carModel ($routeFrom → $routeTo, Pickup: $pickupPoint).",
                category = "BOOKING",
                relatedRef = pnr,
                senderRole = senderRole
            )
        }
        // 2. Notify Assigned Captain Driver (DRV-101 / DRV-102 / DRV-103)
        runCatching {
            dispatchCloudNotification(
                recipientRole = "DRIVER",
                targetDriverId = canonicalDriverId,
                title = "New Trip Dispatch $pnr",
                body = "Pickup $customerName ($customerMobile) at $pickupPoint ($routeFrom → $routeTo) • $seatSummary ($carModel).",
                category = "BOOKING",
                relatedRef = pnr,
                senderRole = senderRole
            )
        }
        // 3. Notify Customer User
        runCatching {
            dispatchCloudNotification(
                recipientRole = "USER",
                targetUserId = currentUid,
                targetPhone = customerMobile,
                title = "Booking Confirmed • $pnr",
                body = "$carModel ($seatSummary) confirmed for $routeFrom → $routeTo from $pickupPoint. Fare ₹$totalFare.",
                category = "BOOKING",
                relatedRef = pnr,
                senderRole = senderRole
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeOwnerNotifications(): Flow<List<CloudNotificationDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null || !isCurrentOwner()) {
                emit(emptyList())
                return@flow
            }
            val path = "notifications"
            emitAll(
                db.collection(path)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(100)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(CloudNotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { it.recipientRole == "OWNER" || it.recipientRole == "ALL" || it.senderRole == "OWNER" }
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "Owner notifications restricted: ${firestoreError.message}")
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCustomerNotifications(): Flow<List<CloudNotificationDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null) {
                emit(emptyList())
                return@flow
            }
            val path = "notifications"
            val personalAndUserBroadcasts = db.collection(path)
                .whereIn("targetUserId", listOf(user.uid, "BROADCAST_USERS"))
                .limit(60)
                .snapshots()
                .map { it.toObjects(CloudNotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(emptyList())
                        return@catch
                    }
                    throw error
                }

            val globalBroadcasts = db.collection(path)
                .whereEqualTo("recipientRole", "ALL")
                .limit(30)
                .snapshots()
                .map { it.toObjects(CloudNotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(emptyList())
                        return@catch
                    }
                    throw error
                }

            emitAll(
                combine(personalAndUserBroadcasts, globalBroadcasts) { personal, allBroadcast ->
                    (personal + allBroadcast)
                        .distinctBy { it.id.ifBlank { it.notificationId } }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDriverNotifications(driverId: String): Flow<List<CloudNotificationDoc>> = authUserFlow().flatMapLatest { user ->
        flow {
            if (user == null) {
                emit(emptyList())
                return@flow
            }
            val path = "notifications"
            emitAll(
                db.collection(path)
                    .whereIn("recipientRole", listOf("DRIVER", "ALL"))
                    .limit(80)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(CloudNotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { it.targetDriverId.isBlank() || it.targetDriverId == driverId }
                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            Log.d("LunoraCloudRepo", "Driver notifications restricted: ${firestoreError.message}")
                            emit(emptyList())
                            return@catch
                        }
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null) handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                        throw error
                    }
            )
        }
    }

    suspend fun markNotificationAsRead(notificationId: String): Result<Unit> = runCatching {
        if (notificationId.isBlank()) return@runCatching
        val docRef = db.collection("notifications").document(notificationId)
        try {
            docRef.update(
                mapOf(
                    "isRead" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    data class CloudSyncSnapshot(
        val users: List<UserProfileDoc>,
        val cars: List<FleetCarDoc>,
        val drivers: List<FleetDriverDoc>,
        val bookings: List<CloudBookingDoc>,
        val tariff: PricingTariffDoc?,
        val coupons: List<DiscountCouponDoc> = emptyList(),
        val feedbacks: List<TripFeedbackDoc> = emptyList(),
        val parcels: List<CloudParcelDoc> = emptyList(),
        val analyticsSummary: AnalyticsSummaryDoc? = null
    )

    suspend fun forceFetchAllCloudData(): Result<CloudSyncSnapshot> = runCatching {
        val carsSnap = db.collection("fleet_cars").limit(10).get().await()
        val cars = carsSnap.toObjects(FleetCarDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .filter { it.carId in LunoraSampleData.ALLOWED_CAR_IDS }
            .distinctBy { it.carId }

        val driversSnap = db.collection("fleet_drivers").limit(10).get().await()
        val drivers = driversSnap.toObjects(FleetDriverDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .filter { it.driverId in LunoraSampleData.ALLOWED_DRIVER_IDS }
            .distinctBy { it.driverId }

        val tariffSnap = db.collection("pricing_tariffs").document("DEFAULT_TARIFF").get().await()
        val tariff = if (tariffSnap.exists()) {
            tariffSnap.toObject(PricingTariffDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null

        val couponsSnap = runCatching { db.collection("discount_coupons").limit(50).get().await() }.getOrNull()
        val coupons = couponsSnap?.toObjects(DiscountCouponDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: emptyList()

        val feedbackSnap = runCatching { db.collection("feedback").orderBy("createdAt", Query.Direction.DESCENDING).limit(100).get().await() }.getOrNull()
        val feedbacks = feedbackSnap?.toObjects(TripFeedbackDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: emptyList()

        val currentUid = auth.currentUser?.uid
        val users = if (isCurrentOwner()) {
            runCatching {
                db.collection("users").limit(200).get().await().toObjects(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
        } else if (currentUid != null) {
            runCatching {
                val snap = db.collection("users").document(currentUid).get().await()
                if (snap.exists()) listOfNotNull(snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)) else emptyList()
            }.getOrDefault(emptyList())
        } else emptyList()

        val bookings = if (isCurrentOwner()) {
            runCatching {
                db.collection("bookings").orderBy("createdAt", Query.Direction.DESCENDING).limit(150).get().await().toObjects(CloudBookingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
        } else if (currentUid != null) {
            runCatching {
                db.collection("bookings").whereEqualTo("userId", currentUid).limit(100).get().await()
                    .toObjects(CloudBookingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }.getOrDefault(emptyList())
        } else emptyList()

        val parcels = if (isCurrentOwner()) {
            runCatching {
                db.collection("parcels").orderBy("createdAt", Query.Direction.DESCENDING).limit(150).get().await()
                    .toObjects(CloudParcelDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
        } else if (currentUid != null) {
            runCatching {
                db.collection("parcels").whereEqualTo("userId", currentUid).limit(100).get().await()
                    .toObjects(CloudParcelDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }.getOrDefault(emptyList())
        } else emptyList()

        val analyticsSummary = if (isCurrentOwner()) {
            runCatching {
                val snap = db.collection("analytics_summary").document("GLOBAL_METRICS").get().await()
                if (snap.exists()) snap.toObject(AnalyticsSummaryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
            }.getOrNull()
        } else null

        CloudSyncSnapshot(users, cars, drivers, bookings, tariff, coupons, feedbacks, parcels, analyticsSummary)
    }

    // 6. Owner Manual Roster Restore & Strict 3-Vehicle / 3-Driver Reconciler (Never auto-runs on startup)
    suspend fun restoreOfficialThreeCarRosterByOwner(): Result<Unit> = runCatching {
        val tariffSnap = runCatching { db.collection("pricing_tariffs").document("DEFAULT_TARIFF").get().await() }.getOrNull()
        if (tariffSnap == null || !tariffSnap.exists()) {
            saveLiveTariff(
                windsorPerKmRate = 20.0,
                dzirePerKmRate = 15.0,
                alticaPerKmRate = 18.0,
                fullCarMultiplier = 1.0,
                seasonalMultiplier = 1.0,
                seasonName = "Standard Season",
                updatedBy = "Lunora Dispatch Master"
            ).getOrThrow()
        }

        val carsSnap = db.collection("fleet_cars").get().await()
        val existingIds = mutableSetOf<String>()
        for (doc in carsSnap.documents) {
            if (doc.id !in LunoraSampleData.ALLOWED_CAR_IDS) {
                runCatching { doc.reference.delete().await() }
            } else {
                existingIds.add(doc.id)
            }
        }
        if (LunoraSampleData.CAR_ID_WINDSOR !in existingIds) {
            saveLiveFleetCar(LunoraSampleData.CAR_ID_WINDSOR, "MG Windsor EV (4-Seater Luxury)", "MG_WINDSOR", "MP 09 ZC 4920", 4, true, "", updatedBy = "9926666309").getOrThrow()
        }
        if (LunoraSampleData.CAR_ID_ERTIGA !in existingIds) {
            saveLiveFleetCar(LunoraSampleData.CAR_ID_ERTIGA, "Maruti Ertiga / Alturas (Altica 6-Seater)", "ERTIGA_6SEATER", "MP 09 WX 8421", 6, true, "", updatedBy = "9926666309").getOrThrow()
        }
        if (LunoraSampleData.CAR_ID_DZIRE !in existingIds) {
            saveLiveFleetCar(LunoraSampleData.CAR_ID_DZIRE, "Maruti Suzuki Swift Dzire (4-Seater)", "SWIFT_DZIRE", "MP 13 CB 5542", 4, true, "", updatedBy = "9926666309").getOrThrow()
        }

        val driversSnap = db.collection("fleet_drivers").get().await()
        val existingDriverIds = mutableSetOf<String>()
        for (doc in driversSnap.documents) {
            if (doc.id !in LunoraSampleData.ALLOWED_DRIVER_IDS) {
                runCatching { doc.reference.delete().await() }
            } else {
                existingDriverIds.add(doc.id)
            }
        }
        if (LunoraSampleData.DRIVER_ID_WINDSOR !in existingDriverIds) {
            saveLiveFleetDriver(LunoraSampleData.DRIVER_ID_WINDSOR, "Rajesh Sharma", "9826112233", LunoraSampleData.CAR_ID_WINDSOR, "MG Windsor EV (4-Seater Luxury)", "MP 09 ZC 4920", "Indore Vijay Nagar Hub", "ON_DUTY", 22.7533, 75.8937, 65, 45f, updatedBy = "9926666309").getOrThrow()
        }
        if (LunoraSampleData.DRIVER_ID_ERTIGA !in existingDriverIds) {
            saveLiveFleetDriver(LunoraSampleData.DRIVER_ID_ERTIGA, "Vikram Patel", "9826223344", LunoraSampleData.CAR_ID_ERTIGA, "Maruti Ertiga / Alturas (Altica 6-Seater)", "MP 09 WX 8421", "Dewas Bypass Toll Plaza (NH-47)", "IN_TRANSIT", 22.9654, 76.0592, 72, 70f, updatedBy = "9926666309").getOrThrow()
        }
        if (LunoraSampleData.DRIVER_ID_DZIRE !in existingDriverIds) {
            saveLiveFleetDriver(LunoraSampleData.DRIVER_ID_DZIRE, "Mahendra Verma", "9826334455", LunoraSampleData.CAR_ID_DZIRE, "Maruti Suzuki Swift Dzire (4-Seater)", "MP 13 CB 5542", "Harda Main Bus Stand Hub", "ON_DUTY", 22.3675, 77.0945, 45, 180f, updatedBy = "9926666309").getOrThrow()
        }

        val couponSnap = runCatching { db.collection("discount_coupons").get().await() }.getOrNull()
        if (couponSnap == null || couponSnap.isEmpty) {
            saveLiveDiscountCoupon("LUNORA100", 100.0, "FLAT_INR", "Flat ₹100 Off on Intercity Cab Booking", "9926666309", true)
            saveLiveDiscountCoupon("CROWN50", 50.0, "FLAT_INR", "Exclusive ₹50 Instant Discount", "9926666309", true)
        }
    }
}
