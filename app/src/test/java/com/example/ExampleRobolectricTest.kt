package com.example

import com.example.data.LunoraSampleData
import com.example.data.local.BookingEntity
import com.example.model.CarFleetType
import com.example.model.MembershipTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTestSuite {

    @Test
    fun testExactCarFleetPricing() {
        // MG Windsor EV: 1200 for Seat 1, 1000 for Seats 2, 3, 4
        assertEquals(1200, CarFleetType.MG_WINDSOR.getPriceForSeat(1))
        assertEquals(1000, CarFleetType.MG_WINDSOR.getPriceForSeat(2))
        assertEquals(1000, CarFleetType.MG_WINDSOR.getPriceForSeat(3))
        assertEquals(1000, CarFleetType.MG_WINDSOR.getPriceForSeat(4))
        assertEquals(4, CarFleetType.MG_WINDSOR.totalSeats)

        // Ertiga (Altica 6-Seater): 800 for Seat 1, 700 for Seats 2, 3, 4, 5, 6
        assertEquals(800, CarFleetType.ERTIGA_6SEATER.getPriceForSeat(1))
        assertEquals(700, CarFleetType.ERTIGA_6SEATER.getPriceForSeat(2))
        assertEquals(700, CarFleetType.ERTIGA_6SEATER.getPriceForSeat(3))
        assertEquals(700, CarFleetType.ERTIGA_6SEATER.getPriceForSeat(4))
        assertEquals(700, CarFleetType.ERTIGA_6SEATER.getPriceForSeat(5))
        assertEquals(700, CarFleetType.ERTIGA_6SEATER.getPriceForSeat(6))
        assertEquals(6, CarFleetType.ERTIGA_6SEATER.totalSeats)

        // Swift Dzire: 800 for Seat 1, 700 for Seats 2, 3, 4
        assertEquals(800, CarFleetType.SWIFT_DZIRE.getPriceForSeat(1))
        assertEquals(700, CarFleetType.SWIFT_DZIRE.getPriceForSeat(2))
        assertEquals(700, CarFleetType.SWIFT_DZIRE.getPriceForSeat(3))
        assertEquals(700, CarFleetType.SWIFT_DZIRE.getPriceForSeat(4))
        assertEquals(4, CarFleetType.SWIFT_DZIRE.totalSeats)
    }

    @Test
    fun testMembershipTiersAndCrownStatus() {
        // Regular Guest: No crown, 0% discount
        assertFalse(MembershipTier.NONE.hasCrown)
        assertEquals(0, MembershipTier.NONE.discountPercent)

        // Yearly Membership: Has Crown, 10% discount, ₹1000 price
        assertTrue(MembershipTier.YEARLY.hasCrown)
        assertEquals(10, MembershipTier.YEARLY.discountPercent)
        assertEquals(1000, MembershipTier.YEARLY.price)

        // Lifetime Membership: Has Crown, 18% discount, ₹5000 price
        assertTrue(MembershipTier.LIFETIME.hasCrown)
        assertTrue(MembershipTier.LIFETIME.discountPercent in 15..20)
        assertEquals(5000, MembershipTier.LIFETIME.price)
    }

    @Test
    fun testOfficialPhonePeDetails() {
        assertEquals("9926666309", LunoraSampleData.OFFICIAL_PHONE_NUMBER)
        assertEquals("9926253131@ptaxis", LunoraSampleData.OFFICIAL_UPI_ID)
    }

    @Test
    fun testBookingEntityStructure() {
        val booking = BookingEntity(
            pnr = "LNR-MP-84219",
            customerMobile = "9926666309",
            customerName = "Raj Gendhar",
            routeFrom = "Indore",
            routeTo = "Bhopal",
            carModel = "MG Windsor EV",
            seatNumbers = "Seat 1, Seat 2",
            seatCount = 2,
            travelerDetailsJson = "Raj Gendhar (Seat 1), Priya (Seat 2)",
            baseFare = 2200.0,
            discountApplied = 220.0,
            totalFare = 2090.0,
            paymentMethod = "PhonePe (UPI: 9926666309@ybl)",
            phonePeUtr = "992666630988",
            bookingStatus = "CONFIRMED",
            travelDate = "Today, 05 Nov",
            departureTime = "07:30 AM"
        )
        assertEquals("LNR-MP-84219", booking.pnr)
        assertEquals(2, booking.seatCount)
        assertEquals("992666630988", booking.phonePeUtr)
    }

    @Test
    fun testThreeCarsOnFrontPageRouteAndAllSeatsInitiallyFree() {
        val defaultTrips = LunoraSampleData.sampleTrips.filter {
            it.fromCity == "Indore" && it.toCity == "Bhopal"
        }
        assertEquals(3, defaultTrips.size)
        val fleetTypes = defaultTrips.map { it.vehicle.fleetType }.toSet()
        assertTrue(fleetTypes.contains(CarFleetType.MG_WINDSOR))
        assertTrue(fleetTypes.contains(CarFleetType.ERTIGA_6SEATER))
        assertTrue(fleetTypes.contains(CarFleetType.SWIFT_DZIRE))

        // Verify MG Windsor has all 4 seats free initially
        val windsorTrip = defaultTrips.first { it.vehicle.fleetType == CarFleetType.MG_WINDSOR }
        assertEquals(4, windsorTrip.seats.size)
        assertEquals(4, windsorTrip.availableSeatsCount)

        // Verify Alturas / Altica (6-Seater) has all 6 seats free initially
        val alturasTrip = defaultTrips.first { it.vehicle.fleetType == CarFleetType.ERTIGA_6SEATER }
        assertEquals(6, alturasTrip.seats.size)
        assertEquals(6, alturasTrip.availableSeatsCount)

        // Verify Swift Dzire has all 4 seats free initially
        val dzireTrip = defaultTrips.first { it.vehicle.fleetType == CarFleetType.SWIFT_DZIRE }
        assertEquals(4, dzireTrip.seats.size)
        assertEquals(4, dzireTrip.availableSeatsCount)
    }

    @Test
    fun testHardaInMpCityListAndBlankInitialSignInState() {
        assertTrue(LunoraSampleData.mpCities.contains("Harda"))
        assertTrue(LunoraSampleData.cityPickupPoints.containsKey("Harda"))

        val initialState = com.example.viewmodel.LunoraUiState()
        assertFalse(initialState.isCustomerSignedIn)
        assertFalse(initialState.isOwnerPinVerified)
        assertFalse(initialState.hasCompletedHomePhonePePayment)
        assertEquals("", initialState.loginNameInput)
        assertEquals("", initialState.loginMobileInput)
    }

    @Test
    fun testRolling7DayAutomatedCalendarAndProfileAuthFields() {
        val calendarDays = LunoraSampleData.generateRolling7DayCalendar()
        assertEquals(7, calendarDays.size)
        assertTrue(calendarDays.first().dateLabel.startsWith("Today"))
        assertTrue(calendarDays[1].dateLabel.startsWith("Tomorrow"))
        assertTrue(calendarDays.all { it.availableTimeSlots.isNotEmpty() })

        val googleProfile = com.example.data.local.CustomerProfileEntity(
            mobileNumber = "9876543210",
            fullName = "Aarav Sharma",
            membershipType = "LIFETIME",
            hasCrown = true,
            authMethod = "GOOGLE",
            email = "aarav@example.com"
        )
        assertEquals("GOOGLE", googleProfile.authMethod)
        assertEquals("LIFETIME", googleProfile.membershipType)
    }

    @Test
    fun testOwnerDiscountCouponsAndPermanentLifetimeMembership() {
        val ownerNumbers = com.example.viewmodel.LunoraViewModel.AUTHORIZED_OWNER_NUMBERS
        assertTrue(ownerNumbers.contains("9926666309"))
        assertTrue(ownerNumbers.contains("9926731515"))
        assertEquals("rajgendhar@gmail.com", com.example.viewmodel.LunoraViewModel.AUTHORIZED_OWNER_EMAIL)

        val testCoupon = com.example.data.local.DiscountCouponEntity(
            code = "LUNORA100",
            discountAmount = 100.0,
            discountType = "FLAT_INR",
            description = "Flat ₹100 Off on Intercity Cab Booking",
            createdByOwner = "9926666309",
            isActive = true
        )
        assertEquals("LUNORA100", testCoupon.code)
        assertEquals(100.0, testCoupon.discountAmount, 0.01)
        assertTrue(testCoupon.isActive)

        val initialState = com.example.viewmodel.LunoraUiState()
        assertEquals("", initialState.couponCodeInput)
        assertFalse(initialState.couponAppliedSuccess)
        assertEquals(0, initialState.promoDiscount)
    }

    @Test
    fun testDistancePricingAndPerKmTariffRates() {
        val tariff = com.example.data.local.PricingTariffEntity()
        // MG Windsor EV: ₹20.0/km as instructed by user
        assertEquals(20.0, tariff.windsorPerKmRate, 0.01)
        assertEquals(15.0, tariff.dzirePerKmRate, 0.01)
        assertEquals(18.0, tariff.alticaPerKmRate, 0.01)
        assertEquals(1.0, tariff.seasonalSurgeMultiplier, 0.01)

        val distanceKm = 192 // Indore to Bhopal
        val windsorCharter = (distanceKm * tariff.windsorPerKmRate * tariff.seasonalSurgeMultiplier).toInt()
        val dzireCharter = (distanceKm * tariff.dzirePerKmRate * tariff.seasonalSurgeMultiplier).toInt()
        val alticaCharter = (distanceKm * tariff.alticaPerKmRate * tariff.seasonalSurgeMultiplier).toInt()

        assertEquals(3840, windsorCharter)
        assertEquals(2880, dzireCharter)
        assertEquals(3456, alticaCharter)

        // Harda route
        val hardaDistanceKm = 160 // Indore to Harda
        val windsorHardaCharter = (hardaDistanceKm * tariff.windsorPerKmRate).toInt()
        assertEquals(3200, windsorHardaCharter)
    }

    @Test
    fun testOwnerGmailReportingRecipientsAndConclusion() {
        assertEquals("raigendhar@gmail.com", com.example.util.GmailReportHelper.OWNER_GMAIL_PRIMARY)
        assertEquals("rg6792490@gmail.com", com.example.util.GmailReportHelper.OWNER_GMAIL_SECONDARY)

        val sampleReport = com.example.util.GmailReportHelper.generateDailyBusinessConclusionReport(
            bookings = emptyList(),
            profiles = emptyList(),
            drivers = emptyList(),
            cars = emptyList()
        )
        assertTrue(sampleReport.contains("raigendhar@gmail.com"))
        assertTrue(sampleReport.contains("rg6792490@gmail.com"))
        assertTrue(sampleReport.contains("PROFIT & LOSS (P&L)"))
        assertTrue(sampleReport.contains("DRIVER FLEET STATUS"))
    }

    @Test
    fun testDedicatedDriverDashboardStateAndVerification() {
        val initialState = com.example.viewmodel.LunoraUiState()
        assertFalse(initialState.isDriverModeActive)
        assertEquals(null, initialState.authenticatedDriver)
        assertEquals("", initialState.driverLoginPhoneInput)

        val sampleDriver = com.example.data.local.DriverEntity(
            driverId = "DRV-101",
            driverName = "Mukesh Sharma",
            driverPhone = "9826011111",
            assignedCarId = "CAR-WINDSOR-01",
            assignedCarModel = "MG Windsor EV",
            assignedPlateNumber = "MP 09 ZC 4920",
            currentLocation = "Indore Vijay Nagar Hub",
            dutyStatus = "ON_DUTY",
            latitude = 22.7533,
            longitude = 75.8937,
            speedKmH = 65,
            headingDegrees = 45f
        )
        assertEquals("ON_DUTY", sampleDriver.dutyStatus)
        assertEquals("MG Windsor EV", sampleDriver.assignedCarModel)
        assertEquals("Indore Vijay Nagar Hub", sampleDriver.currentLocation)
        assertEquals(22.7533, sampleDriver.latitude, 0.0001)
        assertEquals(75.8937, sampleDriver.longitude, 0.0001)
        assertEquals(65, sampleDriver.speedKmH)
        assertEquals(45f, sampleDriver.headingDegrees, 0.01f)
    }

    @Test
    fun testStrictThreeVehiclesAndAuthorizedDriversNoDuplicates() {
        assertEquals(3, LunoraSampleData.ALLOWED_CAR_IDS.size)
        assertEquals(3, LunoraSampleData.defaultFleetCars.size)
        assertEquals(
            setOf("CAR-WINDSOR-01", "CAR-ERTIGA-02", "CAR-DZIRE-03"),
            LunoraSampleData.defaultFleetCars.map { it.carId }.toSet()
        )

        assertEquals(3, LunoraSampleData.ALLOWED_DRIVER_IDS.size)
        assertEquals(3, LunoraSampleData.defaultFleetDrivers.size)
        assertEquals(
            setOf("DRV-101", "DRV-102", "DRV-103"),
            LunoraSampleData.defaultFleetDrivers.map { it.driverId }.toSet()
        )

        // Legacy or random IDs resolve deterministically to the 3 official vehicles & drivers
        assertEquals("CAR-DZIRE-03", LunoraSampleData.resolveCanonicalCarId("CAR-SWIFT-03", "SWIFT_DZIRE", "Swift Dzire"))
        assertEquals("CAR-WINDSOR-01", LunoraSampleData.resolveCanonicalCarId("CAR-MG_W-9999", "MG_WINDSOR", "MG Windsor EV"))
        assertEquals("CAR-ERTIGA-02", LunoraSampleData.resolveCanonicalCarId("CAR-ERTI-1234", "ERTIGA_6SEATER", "Altica 6-Seater"))

        assertEquals("DRV-101", LunoraSampleData.resolveCanonicalDriverId("DRV-01", "CAR-WINDSOR-01", "Rajesh Verma"))
        assertEquals("DRV-102", LunoraSampleData.resolveCanonicalDriverId("DRV-02", "CAR-ERTIGA-02", "Vikram Patel"))
        assertEquals("DRV-103", LunoraSampleData.resolveCanonicalDriverId("DRV-03", "CAR-DZIRE-03", "Anand Chouhan"))
    }

    @Test
    fun testAiChatProposalValidatesSeatsAndPreventsOverbooking() {
        val aiVm = com.example.viewmodel.GeminiAiViewModel()
        val snapshot = com.example.viewmodel.LiveBookingContextSnapshot(
            customerName = "Aarav",
            membershipType = "YEARLY",
            travelDate = "Today",
            activeDestinations = listOf("Indore", "Bhopal", "Harda"),
            fleetSnapshot = listOf(
                com.example.viewmodel.LiveFleetCarContext(
                    carId = "CAR-WINDSOR-01",
                    modelName = "MG Windsor EV",
                    plateNumber = "MP 09 ZC 4920",
                    fleetType = "MG_WINDSOR",
                    isAvailable = true,
                    freeSeatIds = listOf(2, 4), // Seat 1 & 3 already booked
                    seat1Price = 1200,
                    otherSeatsPrice = 1000,
                    departureTime = "07:00 AM",
                    currentLocation = "Indore"
                ),
                com.example.viewmodel.LiveFleetCarContext(
                    carId = "CAR-ERTIGA-02",
                    modelName = "Maruti Suzuki Ertiga (Altica)",
                    plateNumber = "MP 09 CR 4545",
                    fleetType = "ERTIGA_6SEATER",
                    isAvailable = false,
                    freeSeatIds = emptyList(), // Completely sold out
                    seat1Price = 800,
                    otherSeatsPrice = 700,
                    departureTime = "08:00 AM",
                    currentLocation = "Indore"
                )
            )
        )

        // Valid 2-seat booking in Windsor picks available seats [2, 4] and applies 10% YEARLY discount (2000 -> 1800)
        val validProposal = aiVm.validateAndResolveBookingProposal(
            extraction = com.example.viewmodel.VoiceBookingExtraction(
                fromCity = "Indore",
                toCity = "Bhopal",
                pickupPoint = "Vijay Nagar",
                carType = "MG_WINDSOR",
                seatCount = 2,
                passengerName = "Aarav",
                translatedTranscript = "Book 2 seats in Windsor",
                fixedAmountInr = 2200,
                routeSummary = "Indore -> Bhopal",
                preferredSeatIds = listOf(1, 2) // 1 is booked, should fall back to free seats 2 and 4
            ),
            snapshot = snapshot
        )
        assertTrue(validProposal.isBookable)
        assertEquals("CAR-WINDSOR-01", validProposal.matchedCarId)
        assertEquals(listOf(2, 4), validProposal.assignedSeatIds)
        assertEquals(1800, validProposal.extraction.fixedAmountInr)

        // Over-booking request (3 seats when only 2 free) must fail safely
        val overbookProposal = aiVm.validateAndResolveBookingProposal(
            extraction = com.example.viewmodel.VoiceBookingExtraction(
                fromCity = "Indore",
                toCity = "Bhopal",
                pickupPoint = "Vijay Nagar",
                carType = "MG_WINDSOR",
                seatCount = 3,
                passengerName = "Aarav",
                translatedTranscript = "Book 3 seats in Windsor",
                fixedAmountInr = 3200,
                routeSummary = "Indore -> Bhopal"
            ),
            snapshot = snapshot
        )
        assertFalse(overbookProposal.isBookable)

        // Sold-out Ertiga must fail safely and list available alternative
        val soldOutProposal = aiVm.validateAndResolveBookingProposal(
            extraction = com.example.viewmodel.VoiceBookingExtraction(
                fromCity = "Indore",
                toCity = "Harda",
                pickupPoint = "Bhanwarkuan",
                carType = "ERTIGA_6SEATER",
                seatCount = 1,
                passengerName = "Aarav",
                translatedTranscript = "Book 1 seat in Altica",
                fixedAmountInr = 800,
                routeSummary = "Indore -> Harda"
            ),
            snapshot = snapshot
        )
        assertFalse(soldOutProposal.isBookable)
        assertTrue(soldOutProposal.validationNote.contains("MG Windsor EV"))
    }

    @Test
    fun testPostRideFeedbackAndProfileDocModels() {
        val feedback = com.example.data.local.TripFeedbackEntity(
            feedbackId = "FB-1001",
            bookingPnr = "LNR-MP-99001",
            customerMobile = "9876543210",
            customerName = "Meera Patel",
            driverName = "Rajesh Sharma",
            carModel = "MG Windsor EV",
            driverRating = 5,
            vehicleRating = 4,
            comment = "Punctual pickup at Vijay Nagar."
        )
        assertEquals(5, feedback.driverRating)
        assertEquals(4, feedback.vehicleRating)

        val userProfileDoc = com.example.data.cloud.UserProfileDoc(
            userId = "uid_meera",
            fullName = "Meera Patel",
            mobileNumber = "9876543210",
            email = "meera@example.com",
            currentAddress = "Palasia, Indore"
        )
        assertEquals("meera@example.com", userProfileDoc.email)
        assertEquals("Palasia, Indore", userProfileDoc.currentAddress)
    }

    @Test
    fun testGeminiAiInputValidationAndConflictRecovery() {
        val aiVm = com.example.viewmodel.GeminiAiViewModel()

        // Blank spoken booking triggers explicit AiTaskState.Error without network call
        aiVm.processSpokenBookingAndPay("  ", "Raj") {}
        assertTrue(aiVm.voiceBookingState.value is com.example.viewmodel.AiTaskState.Error)

        // Blank chat message triggers explicit AiTaskState.Error
        aiVm.sendBookingChatMessage("   ")
        assertTrue(aiVm.chatState.value is com.example.viewmodel.AiTaskState.Error)

        // Identical origin and destination triggers explicit AiTaskState.Error
        aiVm.analyzeRouteWithMapsAndSearch("Indore", "Indore", "Vijay Nagar")
        assertTrue(aiVm.mapsSearchState.value is com.example.viewmodel.AiTaskState.Error)

        // Short audio translation input triggers explicit AiTaskState.Error
        aiVm.translateSpokenAudioText("x", "Hindi")
        assertTrue(aiVm.translationState.value is com.example.viewmodel.AiTaskState.Error)

        // Short image generation prompt triggers explicit ImageGenUiState.Error
        aiVm.generateCustomCabImage("cab")
        assertTrue(aiVm.imageGenState.value is com.example.viewmodel.ImageGenUiState.Error)

        // Dismiss clears all error states back to Idle
        aiVm.dismissErrors()
        assertTrue(aiVm.voiceBookingState.value is com.example.viewmodel.AiTaskState.Idle)
        assertTrue(aiVm.chatState.value is com.example.viewmodel.AiTaskState.Idle)
        assertTrue(aiVm.mapsSearchState.value is com.example.viewmodel.AiTaskState.Idle)
        assertTrue(aiVm.translationState.value is com.example.viewmodel.AiTaskState.Idle)
        assertTrue(aiVm.imageGenState.value is com.example.viewmodel.ImageGenUiState.Idle)

        // Simultaneous seat conflict recovery surfaces warning in chat transcript and voice state
        val historyCountBefore = aiVm.chatHistory.value.size
        aiVm.applySuggestedSeatsConflictRecovery(
            conflictedCarId = "CAR-WINDSOR-01",
            carModel = "MG Windsor EV",
            conflictedSeats = listOf(1),
            suggestedSeats = listOf(2),
            conflictMessage = "Seat 1 was just booked on another device. Next free seat: Seat 2."
        )
        assertEquals(historyCountBefore + 1, aiVm.chatHistory.value.size)
        assertTrue(aiVm.chatHistory.value.last().message.contains("Seat Conflict Auto-Detected"))
        assertTrue(aiVm.voiceBookingState.value is com.example.viewmodel.AiTaskState.Error)
    }

    @Test
    fun testAtomicBookingOutcomesAndUiLoadingFlags() {
        val conflict = com.example.data.cloud.LunoraCloudRepository.AtomicBookingOutcome.SeatConflict(
            carId = "CAR-WINDSOR-01",
            carModel = "MG Windsor EV",
            conflictedSeatIds = listOf(1),
            suggestedNextSeatIds = listOf(2, 3),
            freeSeatIds = listOf(2, 3, 4),
            message = "Seat 1 booked elsewhere"
        )
        assertEquals("CAR-WINDSOR-01", conflict.carId)
        assertEquals(listOf(2, 3), conflict.suggestedNextSeatIds)

        val success = com.example.data.cloud.LunoraCloudRepository.AtomicBookingOutcome.Success(
            bookingId = "bk_101",
            updatedBlockedSeatsCsv = "1,2",
            isFullSold = false
        )
        assertEquals("1,2", success.updatedBlockedSeatsCsv)
        assertFalse(success.isFullSold)

        val uiState = com.example.viewmodel.LunoraUiState()
        assertFalse(uiState.isBookingSubmitting)
        assertFalse(uiState.isRosterRestoring)
        assertEquals(null, uiState.bookingErrorMessage)
    }

    @Test
    fun testFirestoreV2ModelsAndBackwardCompatibleDefaults() {
        // Legacy v1 booking & profile deserialize cleanly with safe defaults
        val legacyBooking = com.example.data.cloud.CloudBookingDoc(
            pnr = "LNR-MP-10001",
            customerName = "Legacy Rider",
            customerMobile = "9876543210"
        )
        assertEquals(1, legacyBooking.schemaVersion)
        assertEquals("", legacyBooking.carId)

        val legacyProfile = com.example.data.cloud.UserProfileDoc(
            userId = "phone_9876543210",
            fullName = "Legacy Rider"
        )
        assertEquals("CUSTOMER", legacyProfile.role)
        assertEquals(0, legacyProfile.totalBookingsCount)
        assertEquals(1, legacyProfile.schemaVersion)

        val parcelDoc = com.example.data.cloud.CloudParcelDoc(
            userId = "uid_123",
            waybillNumber = "LNR-WB-5555",
            fromCity = "Indore",
            toCity = "Harda",
            fare = 249.0
        )
        assertEquals("BOOKED", parcelDoc.status)
        assertEquals(2, parcelDoc.schemaVersion)

        val summaryDoc = com.example.data.cloud.AnalyticsSummaryDoc(
            totalBookings = 12L,
            totalRevenueInr = 14800.0,
            totalParcels = 4L
        )
        assertEquals("GLOBAL_METRICS", summaryDoc.summaryId)
        assertEquals(12L, summaryDoc.totalBookings)
        assertEquals(4L, summaryDoc.totalParcels)
    }

    @Test
    fun testRealSmsOtpPhoneFormattingAndStrictSixDigitValidation() {
        // E.164 normalization for Indian mobile numbers & international format
        assertEquals("+919826012345", com.example.util.PhoneOtpAuthHelper.formatE164PhoneNumber("9826012345"))
        assertEquals("+919826012345", com.example.util.PhoneOtpAuthHelper.formatE164PhoneNumber("09826012345"))
        assertEquals("+919826012345", com.example.util.PhoneOtpAuthHelper.formatE164PhoneNumber("919826012345"))
        assertEquals("+919826012345", com.example.util.PhoneOtpAuthHelper.formatE164PhoneNumber("+91 98260 12345"))
        assertEquals(null, com.example.util.PhoneOtpAuthHelper.formatE164PhoneNumber("12345"))

        // Strict 6-digit Firebase SMS OTP validation (rejects 4-digit "1234" backdoor)
        assertFalse(com.example.util.PhoneOtpAuthHelper.isValidSixDigitOtp("1234"))
        assertFalse(com.example.util.PhoneOtpAuthHelper.isValidSixDigitOtp(""))
        assertFalse(com.example.util.PhoneOtpAuthHelper.isValidSixDigitOtp("12ab56"))
        assertTrue(com.example.util.PhoneOtpAuthHelper.isValidSixDigitOtp("482910"))

        val initialState = com.example.viewmodel.LunoraUiState()
        assertFalse(initialState.isOtpSent)
        assertFalse(initialState.isOtpSending)
        assertFalse(initialState.isOtpVerifying)
        assertEquals(null, initialState.otpVerificationId)
        assertEquals(null, initialState.otpErrorMessage)
    }

    @Test
    fun testGeminiAiErrorFormattingForBillingAndAppCheck() {
        val billingFormatted = com.example.viewmodel.GeminiAiViewModel.formatGeminiAiError(
            rawMessage = "There are issues with your billing account. Please resolve payment.",
            fallback = "Fallback"
        )
        assertTrue(billingFormatted.contains("There are issues with your billing account"))
        assertTrue(billingFormatted.contains("gen-lang-client-0988071451"))
        assertTrue(billingFormatted.contains("Book Cab tab"))

        val appCheckFormatted = com.example.viewmodel.GeminiAiViewModel.formatGeminiAiError(
            rawMessage = "HTTP 403 App Check token rejected",
            fallback = "Fallback"
        )
        assertTrue(appCheckFormatted.contains("App Check"))

        val blankFormatted = com.example.viewmodel.GeminiAiViewModel.formatGeminiAiError(
            rawMessage = "  ",
            fallback = "Unable to reach AI."
        )
        assertEquals("Unable to reach AI.", blankFormatted)
    }

    @Test
    fun testPhoneAuthRecaptchaErrorAnalysisAndSmsVerificationStates() {
        val disabledProviderErr = IllegalStateException("This operation is not allowed. You must enable this service in the console. [ ERROR_OPERATION_NOT_ALLOWED ]")
        val disabledDetail = com.example.util.PhoneOtpAuthHelper.analyzePhoneAuthError(disabledProviderErr)
        assertTrue(disabledDetail.isPhoneProviderDisabled)
        assertFalse(disabledDetail.canRetryWithRecaptcha)
        assertTrue(disabledDetail.message.contains("gen-lang-client-0988071451"))

        val verifierErr = IllegalStateException("App lacks Play Integrity token; client identifier missing")
        val verifierDetail = com.example.util.PhoneOtpAuthHelper.analyzePhoneAuthError(verifierErr)
        assertFalse(verifierDetail.isPhoneProviderDisabled)
        assertTrue(verifierDetail.canRetryWithRecaptcha)
        assertTrue(verifierDetail.message.contains("reCAPTCHA"))

        val recaptchaMsgErr = IllegalStateException("17499 reCAPTCHA verification token failed")
        val recaptchaDetail = com.example.util.PhoneOtpAuthHelper.analyzePhoneAuthError(recaptchaMsgErr)
        assertTrue(recaptchaDetail.canRetryWithRecaptcha)

        val billingErr = IllegalStateException("Billing hold on project")
        val billingDetail = com.example.util.PhoneOtpAuthHelper.analyzePhoneAuthError(billingErr)
        assertFalse(billingDetail.canRetryWithRecaptcha)
        assertTrue(billingDetail.message.contains("billing"))

        val genericErr = IllegalArgumentException("Network unreachable during OTP request")
        val genericDetail = com.example.util.PhoneOtpAuthHelper.analyzePhoneAuthError(genericErr)
        assertFalse(genericDetail.canRetryWithRecaptcha)
        assertFalse(genericDetail.isPhoneProviderDisabled)
        assertTrue(genericDetail.message.contains("Network unreachable"))

        val initState = com.example.viewmodel.SmsVerificationState.InitializingRecaptcha("+919826012345")
        assertEquals("+919826012345", initState.e164Phone)

        val sentState = com.example.viewmodel.SmsVerificationState.CodeSent(
            verificationId = "vid_abc",
            e164Phone = "+919826012345",
            autoRetrievalTimedOut = true,
            usedRecaptchaFallback = true
        )
        assertTrue(sentState.autoRetrievalTimedOut)
        assertTrue(sentState.usedRecaptchaFallback)

        val uiState = com.example.viewmodel.LunoraUiState()
        assertTrue(uiState.smsVerificationState is com.example.viewmodel.SmsVerificationState.Idle)
        assertFalse(uiState.canRetryOtpWithRecaptcha)
        assertFalse(uiState.isPhoneProviderDisabled)
        assertFalse(uiState.showNotificationInboxDialog)
    }

    @Test
    fun testGeminiRootErrorExtractionAndChatReset() {
        val rootCause = IllegalStateException("PERMISSION_DENIED: App Check token invalid")
        val outer = RuntimeException("Stream interrupted", rootCause)
        val extracted = com.example.viewmodel.GeminiAiViewModel.extractRootErrorMessage(outer)
        assertTrue(extracted != null && extracted.contains("Stream interrupted"))
        assertTrue(extracted != null && extracted.contains("PERMISSION_DENIED"))

        assertTrue(
            com.example.viewmodel.GeminiAiViewModel.isBillingOrProjectUnavailableError(
                "Your billing account has an outstanding balance. See https://ai.google.dev/gemini-api/docs/troubleshooting#project-unavailable"
            )
        )
        assertFalse(
            com.example.viewmodel.GeminiAiViewModel.isBillingOrProjectUnavailableError(
                "Network connection timed out after 45s."
            )
        )

        val aiVm = com.example.viewmodel.GeminiAiViewModel()
        aiVm.sendBookingChatMessage("   ")
        assertTrue(aiVm.chatState.value is com.example.viewmodel.AiTaskState.Error)

        aiVm.resetChatSession()
        assertTrue(aiVm.chatState.value is com.example.viewmodel.AiTaskState.Idle)
        assertEquals(1, aiVm.chatHistory.value.size)
        assertEquals("model", aiVm.chatHistory.value.first().role)
    }

    @Test
    fun testMultiRoleNotificationModelsAndChannelRouting() {
        assertEquals(
            com.example.util.LunoraNotificationHelper.CHANNEL_OWNER_ALERTS,
            com.example.util.LunoraNotificationHelper.channelForRole("OWNER")
        )
        assertEquals(
            com.example.util.LunoraNotificationHelper.CHANNEL_DRIVER_DISPATCH,
            com.example.util.LunoraNotificationHelper.channelForRole("DRIVER")
        )
        assertEquals(
            com.example.util.LunoraNotificationHelper.CHANNEL_USER_TRIPS,
            com.example.util.LunoraNotificationHelper.channelForRole("USER")
        )
        assertEquals(
            com.example.util.LunoraNotificationHelper.CHANNEL_USER_TRIPS,
            com.example.util.LunoraNotificationHelper.channelForRole("ALL")
        )

        val notif = com.example.data.cloud.CloudNotificationDoc(
            notificationId = "notif_101",
            recipientRole = "DRIVER",
            targetDriverId = "DRV-101",
            title = "New Seat Assigned",
            body = "Seat 1 booked on MG Windsor EV",
            category = "BOOKING",
            relatedRef = "LNR-MP-99100"
        )
        assertEquals("DRIVER", notif.recipientRole)
        assertEquals("DRV-101", notif.targetDriverId)
        assertFalse(notif.isRead)
    }

    @Test
    fun testBookingDetailsPayloadAndDashboardStateModels() {
        val details = com.example.data.cloud.BookingDetails(
            id = "bk_details_01",
            userId = "uid_raj",
            seats = listOf(1, 3),
            pnr = "LNR-MP-77441",
            customerName = "Raj Gendhar",
            customerMobile = "9926666309",
            routeFrom = "Indore",
            routeTo = "Bhopal",
            pickupPoint = "Vijay Nagar",
            carId = "CAR-WINDSOR-01",
            carModel = "MG Windsor EV",
            travelDate = "Today",
            departureTime = "07:00 AM",
            totalFare = 2200.0,
            phonePeUtr = "992666630901"
        )
        assertEquals(2, details.seatCount)
        assertEquals(listOf(1, 3), details.seats)
        assertEquals("uid_raj", details.userId)
        assertEquals(null, details.timestamp)

        val rideItem = com.example.ui.components.UpcomingRideItem(
            id = details.id,
            pnr = details.pnr,
            routeFrom = details.routeFrom,
            routeTo = details.routeTo,
            pickupPoint = details.pickupPoint,
            travelDate = details.travelDate,
            departureTime = details.departureTime,
            carModel = details.carModel,
            seatCount = details.seatCount,
            seatNumbers = "Seat 1, Seat 3",
            totalFare = details.totalFare,
            bookingStatus = details.bookingStatus,
            timestampLabel = "15 Nov, 07:00 AM"
        )
        val successState = com.example.ui.components.BookingsDashboardUiState.Success(listOf(rideItem))
        assertEquals(1, successState.rides.size)
        assertEquals("Indore", successState.rides.first().routeFrom)
        assertEquals(2, successState.rides.first().seatCount)
    }

    @Test
    fun testLunoraApplicationApiKeyMappingAndVertexAiSdkReinit() {
        val masked = com.example.LunoraApplication.maskApiKey("AIzaSyBNTcBlEUtmqzIn8KZTusYg1ZETs0_ecQg")
        assertEquals("AIzaSy...ecQg", masked)
        assertEquals("UNMAPPED", com.example.LunoraApplication.maskApiKey(""))

        val aiVm = com.example.viewmodel.GeminiAiViewModel()
        assertEquals(com.example.viewmodel.AiBackendMode.GOOGLE_AI, aiVm.activeBackendMode.value)
        assertTrue(aiVm.sdkStatusSummary.value.contains("gen-lang-client-0988071451"))

        // Trigger error, then re-initialize SDK -> switches backend mode and clears error state
        aiVm.sendBookingChatMessage("   ")
        assertTrue(aiVm.chatState.value is com.example.viewmodel.AiTaskState.Error)

        aiVm.reinitializeGeminiSdk(context = null, preferVertexAi = true)
        assertEquals(com.example.viewmodel.AiBackendMode.VERTEX_AI, aiVm.activeBackendMode.value)
        assertTrue(aiVm.chatState.value is com.example.viewmodel.AiTaskState.Idle)
        assertTrue(aiVm.sdkStatusSummary.value.contains("Firebase Vertex AI"))

        aiVm.reinitializeGeminiSdk(context = null, preferVertexAi = false)
        assertEquals(com.example.viewmodel.AiBackendMode.GOOGLE_AI, aiVm.activeBackendMode.value)
        assertTrue(aiVm.sdkStatusSummary.value.contains("Google AI"))
    }

    @Test
    fun testFirebaseAuthControllerSixDigitOtpFlowAndLoadingStates() {
        var sentPhoneCount = 0
        var verifiedCount = 0
        var resetCount = 0
        val controller = com.example.ui.components.FirebaseAuthController(
            onSendCode = { _, _, _ -> sentPhoneCount++ },
            onVerifyCode = { verifiedCount++ },
            onResetFlow = { resetCount++ }
        )

        // Invalid phone number sets error and does not trigger send
        controller.updatePhoneNumber("12345")
        controller.sendVerificationCode(activity = null)
        assertEquals(0, sentPhoneCount)
        assertFalse(controller.state.isLoading)
        assertTrue(controller.state.errorMessage?.contains("10-digit") == true)

        // Valid 10-digit Indian phone number formats to +91 E.164 and sets loading state
        controller.updatePhoneNumber("98260 12345")
        assertEquals("+919826012345", controller.state.formattedE164Phone)
        controller.sendVerificationCode(activity = null)
        assertEquals(1, sentPhoneCount)
        assertTrue(controller.state.isOtpSending)
        assertTrue(controller.state.isLoading)
        assertTrue(controller.state.loadingStatusText.contains("reCAPTCHA"))

        // 6-digit OTP sanitization strips non-digits and truncates to 6 digits
        controller.updateOtpCode("48a29-1099")
        assertEquals("482910", controller.state.otpCodeInput)
        assertTrue(controller.state.isValidSixDigitCode)

        // Short OTP is rejected before verification
        controller.updateOtpCode("4829")
        assertFalse(controller.state.isValidSixDigitCode)
        controller.verifySixDigitCode()
        assertEquals(0, verifiedCount)
        assertTrue(controller.state.errorMessage?.contains("6-digit") == true)

        // Valid 6-digit OTP transitions to verifying loading state
        controller.updateOtpCode("654321")
        controller.verifySixDigitCode()
        assertEquals(1, verifiedCount)
        assertTrue(controller.state.isOtpVerifying)
        assertTrue(controller.state.isLoading)

        // Reset clears OTP and loading flags
        controller.resetPhoneVerificationFlow()
        assertEquals(1, resetCount)
        assertEquals("", controller.state.otpCodeInput)
        assertFalse(controller.state.isLoading)
    }

    @Test
    fun testUserProfileScreenFormValidationAndEmergencyContactFields() {
        val invalidForm = com.example.ui.screens.UserProfileFormState(
            fullName = "A",
            emergencyContactName = "Priya",
            emergencyContactPhone = "12345"
        )
        assertFalse(invalidForm.hasValidInputs)
        assertFalse(invalidForm.hasSavedEmergencyProfile)

        val validForm = com.example.ui.screens.UserProfileFormState(
            fullName = "Aarav Sharma",
            verifiedPhoneNumber = "+919826012345",
            isPhoneAuthenticated = true,
            emergencyContactName = "Priya Sharma",
            emergencyContactPhone = "+91 98260 54321",
            emergencyContactRelation = "Spouse",
            savedCloudName = "Aarav Sharma",
            savedCloudEmergencyName = "Priya Sharma",
            savedCloudEmergencyPhone = "9826054321",
            savedCloudEmergencyRelation = "Spouse"
        )
        assertTrue(validForm.hasValidInputs)
        assertTrue(validForm.hasSavedEmergencyProfile)

        val profileDoc = com.example.data.cloud.UserProfileDoc(
            userId = "uid_aarav",
            fullName = "Aarav Sharma",
            mobileNumber = "9826012345",
            emergencyContactName = "Priya Sharma",
            emergencyContactPhone = "9826054321",
            emergencyContactRelation = "Spouse"
        )
        assertEquals("Priya Sharma", profileDoc.emergencyContactName)
        assertEquals("9826054321", profileDoc.emergencyContactPhone)
        assertEquals("Spouse", profileDoc.emergencyContactRelation)
    }
}
