package com.example.data.cloud

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

class LunoraCloudRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun createCloudBooking_validPayload_createsDocumentAndReturnsId() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = LunoraCloudRepository(firestore, auth)

        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.createCloudBooking(
                pnr = "LNR-MP-90112",
                customerName = "Raj Gendhar",
                customerMobile = "9926666309",
                routeFrom = "Indore",
                routeTo = "Bhopal",
                pickupPoint = "Vijay Nagar Square",
                carModel = "Maruti Suzuki Ertiga (Altica)",
                seatNumbers = "Seat 1, Seat 2",
                seatCount = 2,
                totalFare = 1500.0,
                phonePeUtr = "992625313188"
            )
        }
        assertTrue(result.isSuccess)
        val bookingId = result.getOrThrow()
        assertTrue(bookingId.isNotBlank())
    }

    @Test
    fun getUserBookings_authenticatedOwner_returnsMatchingBookings() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = LunoraCloudRepository(firestore, auth)
        val bookingId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.createCloudBooking(
                pnr = "LNR-MP-90113",
                customerName = "Raj Gendhar",
                customerMobile = "9926666309",
                routeFrom = "Indore",
                routeTo = "Ujjain",
                pickupPoint = "Rajwada",
                carModel = "MG Windsor EV",
                seatNumbers = "Seat 1",
                seatCount = 1,
                totalFare = 1200.0,
                phonePeUtr = "992625313199"
            ).getOrThrow()
        }

        val listResult = withTimeout(DEFAULT_TIMEOUT_MS) { repository.getUserBookings() }
        assertTrue(listResult.isSuccess)
        assertTrue(listResult.getOrThrow().any { it.id == bookingId })
    }

    @Test
    fun getBookingById_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = LunoraCloudRepository(firestore, auth)
        val bookingId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.createCloudBooking(
                pnr = "LNR-MP-90114",
                customerName = "Alice",
                customerMobile = "9926666309",
                routeFrom = "Indore",
                routeTo = "Bhopal",
                pickupPoint = "Vijay Nagar",
                carModel = "Maruti Suzuki Swift Dzire",
                seatNumbers = "Seat 2",
                seatCount = 1,
                totalFare = 700.0,
                phonePeUtr = "992625313177"
            ).getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = LunoraCloudRepository(firestore, auth)
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                bobRepo.getBookingById(bookingId).getOrThrow()
            }
            fail("Expected FirebaseFirestoreException PERMISSION_DENIED")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertNotNull(fsEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
        }
    }

    @Test
    fun observeUserBookings_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = LunoraCloudRepository(firestore, auth)
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeUserBookings().first()
            }
            fail("Expected PERMISSION_DENIED for unauthenticated user")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertNotNull(fsEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
        }
    }

    @Test
    fun saveAndObservePricingTariff_ownerAuthority_syncsRealtime() = runBlocking {
        signInTestUser(OWNER_EMAIL)
        val repository = LunoraCloudRepository(firestore, auth)
        val saveResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.saveLiveTariff(
                windsorPerKmRate = 20.0,
                dzirePerKmRate = 15.0,
                alticaPerKmRate = 18.0,
                fullCarMultiplier = 1.0,
                seasonalMultiplier = 1.0,
                seasonName = "Standard Season",
                updatedBy = "Owner Raj"
            )
        }
        if (saveResult.isFailure) {
            throw saveResult.exceptionOrNull()!!
        }
        assertTrue(saveResult.isSuccess)

        // Customer Alice can observe it
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = LunoraCloudRepository(firestore, auth)
        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            aliceRepo.observeLiveTariff().first()
        }
        assertNotNull(observed)
        assertEquals(20.0, observed!!.windsorPerKmRate, 0.01)
        assertEquals(15.0, observed.dzirePerKmRate, 0.01)
        assertEquals(18.0, observed.alticaPerKmRate, 0.01)
    }

    @Test
    fun pricingTariff_customerSpoofingUpdatedBy_failsWithPermissionDenied() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = LunoraCloudRepository(firestore, auth)
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                repository.saveLiveTariff(
                    windsorPerKmRate = 99.0,
                    updatedBy = "9926666309"
                ).getOrThrow()
            }
            fail("Expected PERMISSION_DENIED for non-owner spoofing updatedBy")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertNotNull(fsEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
        }
    }

    @Test
    fun createAndObserveParcel_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = LunoraCloudRepository(firestore, auth)
        val dynamicWaybill = "LNR-WB-${UUID.randomUUID().toString().take(8)}"
        val parcelId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.createCloudParcel(
                waybillNumber = dynamicWaybill,
                senderName = "Alice",
                senderPhone = "9876543210",
                receiverName = "Ravi",
                receiverPhone = "9826112233",
                fromCity = "Indore",
                toCity = "Bhopal",
                pickupAddress = "Vijay Nagar Square",
                deliveryAddress = "MP Nagar Zone 1",
                category = "Documents",
                weightCategory = "Up to 2 kg",
                fare = 209.0,
                pickupOtp = "1122",
                deliveryOtp = "3344"
            ).getOrThrow()
        }
        assertEquals(dynamicWaybill, parcelId)

        val aliceParcels = withTimeout(FLOW_TIMEOUT_MS) {
            aliceRepo.observeCurrentUserParcels().first()
        }
        assertTrue(aliceParcels.any { it.waybillNumber == dynamicWaybill })

        signInTestUser(BOB_EMAIL)
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("parcels").document(dynamicWaybill).get().await()
            }
            fail("Expected PERMISSION_DENIED when Bob reads Alice's parcel")
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            assertNotNull(fsEx)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
        }
    }

    @Test
    fun upsertUserProfile_createThenUpdate_succeedsWithoutDataLoss() = runBlocking {
        val dynamicEmail = "alice_${UUID.randomUUID().toString().take(8)}@lunoracab.com"
        val uid = signInTestUser(dynamicEmail)
        val repository = LunoraCloudRepository(firestore, auth)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.upsertUserProfile(
                fullName = "Alice Indore",
                mobileNumber = "9876543210",
                membershipType = "YEARLY",
                hasCrown = true,
                walletBalance = 750.0,
                userKey = uid,
                email = dynamicEmail
            ).getOrThrow()
        }

        withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.upsertUserProfile(
                fullName = "Alice Sharma",
                mobileNumber = "9876543210",
                membershipType = "YEARLY",
                hasCrown = true,
                walletBalance = 1250.0,
                userKey = uid,
                currentAddress = "Palasia, Indore",
                email = dynamicEmail
            ).getOrThrow()
        }

        val fetched = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.fetchUserProfile(uid).getOrThrow()
        }
        assertNotNull(fetched)
        assertEquals("Alice Sharma", fetched!!.fullName)
        assertEquals(1250.0, fetched.walletBalance, 0.01)
        assertEquals(2, fetched.schemaVersion)
    }

    @Test
    fun saveBookingWithTransaction_preventsOverbookingAndStreamsUpcomingRides() = runBlocking {
        // 1. Owner resets CAR-WINDSOR-01 cleanly with all 4 seats open
        signInTestUser(OWNER_EMAIL)
        val ownerRepo = LunoraCloudRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            ownerRepo.saveLiveFleetCar(
                carId = "CAR-WINDSOR-01",
                modelName = "MG Windsor EV",
                fleetType = "MG_WINDSOR",
                plateNumber = "MP 09 ZC 4920",
                totalSeats = 4,
                isActive = true,
                blockedSeatsCsv = ""
            ).getOrThrow()
        }

        // 2. Customer Alice atomically books Seats 1 & 2 using BookingDetails
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = LunoraCloudRepository(firestore, auth)
        val dynamicPnr = "LNR-TXN-${UUID.randomUUID().toString().take(6)}"
        val aliceOutcome = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.saveBookingWithTransaction(
                BookingDetails(
                    userId = aliceUid,
                    seats = listOf(1, 2),
                    pnr = dynamicPnr,
                    customerName = "Alice Indore",
                    customerMobile = "9876543210",
                    routeFrom = "Indore",
                    routeTo = "Bhopal",
                    pickupPoint = "Vijay Nagar",
                    carId = "CAR-WINDSOR-01",
                    carModel = "MG Windsor EV",
                    travelDate = "Today",
                    departureTime = "07:00 AM",
                    totalFare = 2200.0,
                    phonePeUtr = "992625313155"
                )
            ).getOrThrow()
        }
        assertTrue(aliceOutcome is LunoraCloudRepository.AtomicBookingOutcome.Success)
        val successOutcome = aliceOutcome as LunoraCloudRepository.AtomicBookingOutcome.Success
        assertEquals("1,2", successOutcome.updatedBlockedSeatsCsv)

        // 3. Alice's upcoming bookings dashboard stream emits the newly booked ride
        val aliceUpcoming = withTimeout(FLOW_TIMEOUT_MS) {
            aliceRepo.observeUpcomingUserBookings().first { list -> list.any { it.pnr == dynamicPnr } }
        }
        assertTrue(aliceUpcoming.any { it.pnr == dynamicPnr && it.seatCount == 2 })

        // 4. Customer Bob attempts overlapping booking on Seats 2 & 3 -> must detect conflict & suggest [3, 4]
        val bobUid = signInTestUser(BOB_EMAIL)
        val bobRepo = LunoraCloudRepository(firestore, auth)
        val bobOutcome = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.saveBookingWithTransaction(
                BookingDetails(
                    userId = bobUid,
                    seats = listOf(2, 3),
                    pnr = "LNR-TXN-BOB",
                    customerName = "Bob Bhopal",
                    customerMobile = "9826112233",
                    routeFrom = "Indore",
                    routeTo = "Bhopal",
                    pickupPoint = "Bhanwarkuan",
                    carId = "CAR-WINDSOR-01",
                    carModel = "MG Windsor EV",
                    travelDate = "Today",
                    departureTime = "07:00 AM",
                    totalFare = 2000.0,
                    phonePeUtr = "992625313166"
                )
            ).getOrThrow()
        }
        assertTrue(bobOutcome is LunoraCloudRepository.AtomicBookingOutcome.SeatConflict)
        val conflict = bobOutcome as LunoraCloudRepository.AtomicBookingOutcome.SeatConflict
        assertEquals(listOf(2), conflict.conflictedSeatIds)
        assertEquals(listOf(3, 4), conflict.suggestedNextSeatIds)
    }

    @Test
    fun saveNameAndEmergencyContactToFirestore_persistsToFirestoreAndRejectsUnauthenticated() = runBlocking {
        // 1. Unauthenticated caller must fail fast before writing
        auth.signOut()
        val unauthRepo = LunoraCloudRepository(firestore, auth)
        val unauthResult = unauthRepo.saveNameAndEmergencyContactToFirestore(
            fullName = "Unauth Rider",
            emergencyContactName = "Someone",
            emergencyContactPhone = "9826054321"
        )
        assertTrue(unauthResult.isFailure)

        // 2. Authenticated user creates & then updates name + emergency contact details
        val uid = signInTestUser("profile_emergency_${UUID.randomUUID().toString().take(8)}@lunoracab.com")
        val repo = LunoraCloudRepository(firestore, auth)

        val savedDoc = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.saveNameAndEmergencyContactToFirestore(
                fullName = "Karan Malhotra",
                emergencyContactName = "Sneha Malhotra",
                emergencyContactPhone = "+91 98260 54321",
                emergencyContactRelation = "Spouse",
                mobileNumberFallback = "9826012345"
            ).getOrThrow()
        }
        assertEquals("Karan Malhotra", savedDoc.fullName)
        assertEquals("Sneha Malhotra", savedDoc.emergencyContactName)
        assertEquals("9826054321", savedDoc.emergencyContactPhone)
        assertEquals("Spouse", savedDoc.emergencyContactRelation)

        val updatedDoc = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.saveNameAndEmergencyContactToFirestore(
                fullName = "Karan M.",
                emergencyContactName = "Ramesh Malhotra",
                emergencyContactPhone = "9926011223",
                emergencyContactRelation = "Parent",
                mobileNumberFallback = "9826012345"
            ).getOrThrow()
        }
        assertEquals("Karan M.", updatedDoc.fullName)
        assertEquals("Ramesh Malhotra", updatedDoc.emergencyContactName)
        assertEquals("9926011223", updatedDoc.emergencyContactPhone)

        val fetched = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.fetchUserProfile(uid).getOrThrow()
        }
        assertNotNull(fetched)
        assertEquals("Karan M.", fetched!!.fullName)
        assertEquals("Ramesh Malhotra", fetched.emergencyContactName)
        assertEquals("9926011223", fetched.emergencyContactPhone)
        assertEquals("Parent", fetched.emergencyContactRelation)
    }

    private companion object {
        const val ALICE_EMAIL = "alice@lunoracab.com"
        const val BOB_EMAIL = "bob@lunoracab.com"
        const val OWNER_EMAIL = "rajgendhar@gmail.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
