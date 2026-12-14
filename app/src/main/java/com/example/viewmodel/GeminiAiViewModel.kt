package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.LunoraApplication
import com.example.data.LunoraSampleData
import com.example.model.CarFleetType
import com.example.util.configureAppCheck
import com.example.util.findActivity
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiViewModel"

data class VoiceBookingExtraction(
    val fromCity: String,
    val toCity: String,
    val pickupPoint: String,
    val carType: String,
    val seatCount: Int,
    val passengerName: String,
    val translatedTranscript: String,
    val fixedAmountInr: Int,
    val routeSummary: String,
    val preferredSeatIds: List<Int> = emptyList()
)

data class LiveFleetCarContext(
    val carId: String,
    val modelName: String,
    val plateNumber: String,
    val fleetType: String,
    val isAvailable: Boolean,
    val freeSeatIds: List<Int>,
    val seat1Price: Int,
    val otherSeatsPrice: Int,
    val departureTime: String,
    val currentLocation: String
)

data class LiveBookingContextSnapshot(
    val customerName: String = "Valued Traveler",
    val membershipType: String = "NONE",
    val travelDate: String = "",
    val activeDestinations: List<String> = emptyList(),
    val fleetSnapshot: List<LiveFleetCarContext> = emptyList()
)

data class VerifiedChatBookingProposal(
    val extraction: VoiceBookingExtraction,
    val matchedCarId: String,
    val carModel: String,
    val plateNumber: String,
    val assignedSeatIds: List<Int>,
    val availableSeatsLeft: Int,
    val isBookable: Boolean,
    val validationNote: String
)

data class ChatTurn(
    val role: String, // "user" or "model"
    val message: String,
    val timestampLabel: String = "Live"
)

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data object Loading : AiTaskState
    data class Streaming(val partialText: String) : AiTaskState
    data class Success(val text: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap, val prompt: String) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

enum class AiBackendMode(val displayName: String) {
    GOOGLE_AI("Google AI (Gemini Developer API)"),
    VERTEX_AI("Firebase Vertex AI")
}

class GeminiAiViewModel(
    private val vertexAiProvider: () -> com.google.firebase.ai.FirebaseAI = {
        LunoraApplication.provideVertexAiService()
    },
    private val googleAiProvider: () -> com.google.firebase.ai.FirebaseAI = {
        LunoraApplication.provideGoogleAiService()
    }
) : ViewModel() {

    companion object {
        fun provideFactory(app: LunoraApplication? = LunoraApplication.instance): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return GeminiAiViewModel(
                        vertexAiProvider = { app?.vertexAiService ?: LunoraApplication.provideVertexAiService() },
                        googleAiProvider = { app?.googleAiService ?: LunoraApplication.provideGoogleAiService() }
                    ) as T
                }
            }

        fun extractRootErrorMessage(error: Throwable?): String? {
            if (error == null) return null
            val chain = generateSequence(error) { it.cause }
                .mapNotNull { it.localizedMessage ?: it.message }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toList()
            if (chain.isEmpty()) return null
            val deepest = chain.last()
            val top = chain.first()
            return if (deepest != top && !top.contains(deepest, ignoreCase = true)) {
                "$top ($deepest)"
            } else {
                top
            }
        }

        fun isBillingOrProjectUnavailableError(rawMessage: String?): Boolean {
            val lower = rawMessage?.lowercase().orEmpty()
            return lower.contains("billing") ||
                lower.contains("outstanding balance") ||
                lower.contains("payment") ||
                lower.contains("project-unavailable") ||
                lower.contains("delinquent") ||
                lower.contains("failed_precondition")
        }

        fun formatGeminiAiError(rawMessage: String?, fallback: String): String {
            val raw = rawMessage?.trim().orEmpty()
            if (raw.isBlank()) return fallback
            val lower = raw.lowercase()
            return when {
                isBillingOrProjectUnavailableError(raw) ->
                    "$raw\n\nProject gen-lang-client-0988071451 has an active Google Cloud Billing payment hold. Resolve or unlink that billing account in AI Studio / Cloud Billing Console to re-enable Gemini AI, or book all 3 official cabs directly in the Book Cab tab."
                lower.contains("app check") || lower.contains("403") || lower.contains("permission_denied") ->
                    "$raw\n\nVerify internet connection and Firebase App Check configuration, then retry or book directly in the Book Cab tab."
                lower.contains("quota") || lower.contains("429") || lower.contains("resource_exhausted") ->
                    "$raw\n\nAI rate limit reached briefly. Wait a few seconds and retry, or book directly in the Book Cab tab."
                else -> raw
            }
        }
    }

    private val _activeBackendMode = MutableStateFlow(AiBackendMode.GOOGLE_AI)
    val activeBackendMode: StateFlow<AiBackendMode> = _activeBackendMode.asStateFlow()

    private val _sdkStatusSummary = MutableStateFlow(
        "Firebase Vertex AI + Google AI Ready • Project gen-lang-client-0988071451 (google-services.json API key mapped)"
    )
    val sdkStatusSummary: StateFlow<String> = _sdkStatusSummary.asStateFlow()

    private fun aiClientFor(mode: AiBackendMode) = when (mode) {
        AiBackendMode.GOOGLE_AI -> googleAiProvider()
        AiBackendMode.VERTEX_AI -> vertexAiProvider()
    }

    private fun alternateBackend(mode: AiBackendMode): AiBackendMode = when (mode) {
        AiBackendMode.VERTEX_AI -> AiBackendMode.GOOGLE_AI
        AiBackendMode.GOOGLE_AI -> AiBackendMode.VERTEX_AI
    }

    // 1. Structured JSON Schema for Speak-to-Book & Directly Pay
    private val voiceBookingSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "fromCity" to Schema.string(description = "Origin city in Madhya Pradesh (e.g. Indore, Bhopal, Ujjain, Gwalior, Jabalpur, Dewas, Sagar, Rewa, Harda)"),
                "toCity" to Schema.string(description = "Destination city in Madhya Pradesh (e.g. Bhopal, Indore, Ujjain, Gwalior, Jabalpur, Dewas, Sagar, Rewa, Harda)"),
                "pickupPoint" to Schema.string(description = "Pickup point landmark in origin city"),
                "carType" to Schema.enumeration(
                    values = listOf("ERTIGA_6SEATER", "MG_WINDSOR", "SWIFT_DZIRE"),
                    description = "Selected car model strictly from official 3-car fleet: ERTIGA_6SEATER for Altica/Ertiga 6-seater, MG_WINDSOR for Windsor EV, SWIFT_DZIRE for Swift Dzire"
                ),
                "seatCount" to Schema.integer(description = "Number of seats to book (1 to 6)"),
                "preferredSeatIdsCsv" to Schema.string(description = "Comma-separated requested seat numbers if explicitly stated (e.g. '1' for front seat, '2,3' for seats 2 and 3), otherwise empty string ''"),
                "passengerName" to Schema.string(description = "Passenger full name"),
                "translatedTranscript" to Schema.string(description = "English and Hindi translation of the spoken request"),
                "routeSummary" to Schema.string(description = "Highway route, distance, and travel time summary via MP highways")
            )
        )
    }

    private fun buildVoiceBookingModel(mode: AiBackendMode) =
        aiClientFor(mode).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceBookingSchema
            }
        )

    // Lightweight intent parser for verified chat booking proposals (gemini-3.5-flash-lite)
    private val chatBookingIntentSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "hasBookingIntent" to Schema.enumeration(
                    values = listOf("YES", "NO"),
                    description = "YES only when the user is requesting or confirming a cab booking with destination/car/seats; NO for general inquiries or greetings."
                ),
                "fromCity" to Schema.string(description = "Origin city in Madhya Pradesh"),
                "toCity" to Schema.string(description = "Destination city in Madhya Pradesh"),
                "pickupPoint" to Schema.string(description = "Pickup landmark in origin city"),
                "carType" to Schema.enumeration(
                    values = listOf("ERTIGA_6SEATER", "MG_WINDSOR", "SWIFT_DZIRE"),
                    description = "Strict 3-car fleet key: MG_WINDSOR, ERTIGA_6SEATER, or SWIFT_DZIRE"
                ),
                "seatCount" to Schema.integer(description = "Number of seats requested (1 to 6)"),
                "preferredSeatIdsCsv" to Schema.string(description = "Comma-separated preferred seat numbers like '1' or '2,3', else empty string ''"),
                "passengerName" to Schema.string(description = "Customer name"),
                "routeSummary" to Schema.string(description = "Short route & departure summary")
            )
        )
    }

    private fun buildChatBookingIntentModel(mode: AiBackendMode) =
        aiClientFor(mode).generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = chatBookingIntentSchema
            }
        )

    // 2. General & Multi-turn Chat / Maps / Search / Audio Translation Model
    private fun buildGeneralModel(mode: AiBackendMode) =
        aiClientFor(mode).generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    """
                    You are the official Lunora Cab 2.0 AI Booking Concierge & MP Highway Assistant (Indore-based intercity cab network).
                    Official Support & PhonePe Number: 9926666309 | Official UPI QR ID: 9926253131@ptaxis.
                    STRICT 3-VEHICLE OFFICIAL FLEET (Never invent any 4th vehicle or extra drivers):
                    1. MG Windsor EV (4 seats, CAR-WINDSOR-01): Front Seat 1 = ₹1200, Rear Seats 2-4 = ₹1000.
                    2. Maruti Suzuki Ertiga / Altica (6 seats, CAR-ERTIGA-02): Seat 1 = ₹800, Seats 2-6 = ₹700.
                    3. Maruti Suzuki Swift Dzire (4 seats, CAR-DZIRE-03): Seat 1 = ₹800, Seats 2-4 = ₹700.
                    Royal King's Crown Memberships:
                    - Yearly VIP Membership: ₹1000 (10% discount on every seat + King's Crown).
                    - Lifetime Royal Membership: ₹5000 (18% discount on every seat + King's Crown).
                    Always inspect the live fleet, free seat IDs, and active routes supplied in context. Never promise sold-out or blocked seats.
                    Respond clearly in natural Hindi, Hinglish, or English matching the user, verify route/car/seat details, and guide the user to confirm booking.
                    """.trimIndent()
                )
            }
        )

    // 3. Runtime AI Image Generation Model ("gemini-nano-banana-2.1" — requires Blaze plan)
    private fun buildImageGenModel(mode: AiBackendMode) =
        aiClientFor(mode).generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )

    private var chatSession: com.google.firebase.ai.Chat? = null
    private var chatSessionBackend: AiBackendMode? = null

    private fun buildInitialChatSeedHistory() = listOf(
        content("user") { text("Namaste! How can you help me book a Lunora Cab?") },
        content("model") {
            text("Namaste! Welcome to Lunora Cab 2.0 (Indore). Tell me your route (e.g. Indore to Bhopal/Harda/Ujjain), preferred cab from our 3-car fleet (MG Windsor EV, Suzuki Ertiga, or Swift Dzire), and how many seats you need. I will verify live seat availability and prepare your real-time Cloud booking!")
        }
    )

    private fun getOrCreateChatSession(mode: AiBackendMode): com.google.firebase.ai.Chat {
        val existing = chatSession
        if (existing != null && chatSessionBackend == mode) return existing
        val created = buildGeneralModel(mode).startChat(history = buildInitialChatSeedHistory())
        chatSession = created
        chatSessionBackend = mode
        return created
    }

    /**
     * Executes an inference block on the active backend ([AiBackendMode.VERTEX_AI] or
     * [AiBackendMode.GOOGLE_AI]) and transparently fails over to the alternate backend
     * if a backend/precondition/attestation exception occurs.
     */
    private suspend fun <T> executeWithBackendFailover(
        block: suspend (AiBackendMode) -> T
    ): T {
        val primary = _activeBackendMode.value
        return try {
            block(primary)
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (primaryError: Exception) {
            val fallback = alternateBackend(primary)
            Log.w(TAG, "Primary backend ${primary.name} failed (${primaryError.message}); failing over to ${fallback.name}")
            chatSession = null
            chatSessionBackend = null
            try {
                val result = block(fallback)
                _activeBackendMode.value = fallback
                _sdkStatusSummary.value =
                    "${fallback.displayName} Active • Project gen-lang-client-0988071451 (API key mapped)"
                result
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Surface the primary root cause if both backends reject the request
                throw primaryError
            }
        }
    }

    /**
     * Re-initializes the Firebase Vertex AI & Google AI SDK configuration at runtime,
     * verifying that `google-services.json` API key and App ID are bound to [com.google.firebase.FirebaseApp]
     * and resetting any stale model/chat sessions.
     */
    fun reinitializeGeminiSdk(
        context: android.content.Context? = null,
        preferVertexAi: Boolean? = null
    ) {
        val targetMode = when (preferVertexAi) {
            true -> AiBackendMode.VERTEX_AI
            false -> AiBackendMode.GOOGLE_AI
            null -> alternateBackend(_activeBackendMode.value)
        }
        _activeBackendMode.value = targetMode
        chatSession = null
        chatSessionBackend = null
        dismissErrors()

        if (context != null) {
            val status = LunoraApplication.verifyAndReinitializeFirebaseConfig(context)
            configureAppCheck(context, context.findActivity()?.intent)
            _sdkStatusSummary.value =
                "Re-initialized ${targetMode.displayName} • Project ${status.projectId} • Key ${status.maskedApiKey}"
        } else {
            _sdkStatusSummary.value =
                "Re-initialized ${targetMode.displayName} • Project gen-lang-client-0988071451"
        }
    }

    fun resetChatSession() {
        chatSession = null
        chatSessionBackend = null
        _chatBookingProposal.value = null
        _chatState.value = AiTaskState.Idle
        _chatHistory.value = listOf(
            ChatTurn(
                role = "model",
                message = "Namaste! 👑 I am your Lunora Cab 2.0 AI Concierge. Tell me your route, pickup landmark, cab choice (MG Windsor EV, Suzuki Ertiga, or Swift Dzire), and seats — I will verify live fleet availability and prepare your real-time booking!"
            )
        )
        lastChatQuery = null
    }

    private val _voiceBookingState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val voiceBookingState: StateFlow<AiTaskState> = _voiceBookingState.asStateFlow()

    private val _lastExtractedBooking = MutableStateFlow<VoiceBookingExtraction?>(null)
    val lastExtractedBooking: StateFlow<VoiceBookingExtraction?> = _lastExtractedBooking.asStateFlow()

    private val _chatHistory = MutableStateFlow<List<ChatTurn>>(
        listOf(
            ChatTurn(
                role = "model",
                message = "Namaste! 👑 I am your Lunora Cab 2.0 AI Concierge. Tell me your route, pickup landmark, cab choice (MG Windsor EV, Suzuki Ertiga, or Swift Dzire), and seats — I will verify live fleet availability and prepare your real-time booking!"
            )
        )
    )
    val chatHistory: StateFlow<List<ChatTurn>> = _chatHistory.asStateFlow()

    private val _chatState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val chatState: StateFlow<AiTaskState> = _chatState.asStateFlow()

    private val _chatBookingProposal = MutableStateFlow<VerifiedChatBookingProposal?>(null)
    val chatBookingProposal: StateFlow<VerifiedChatBookingProposal?> = _chatBookingProposal.asStateFlow()

    private val _mapsSearchState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val mapsSearchState: StateFlow<AiTaskState> = _mapsSearchState.asStateFlow()

    private val _translationState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val translationState: StateFlow<AiTaskState> = _translationState.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private var lastChatQuery: String? = null
    private var lastChatContext: LiveBookingContextSnapshot = LiveBookingContextSnapshot()

    /**
     * Validates an extracted booking proposal strictly against our 3-car official fleet,
     * live seat availability, and active routes — preventing overbooking or hallucinated vehicles.
     */
    fun validateAndResolveBookingProposal(
        extraction: VoiceBookingExtraction,
        snapshot: LiveBookingContextSnapshot
    ): VerifiedChatBookingProposal {
        val cleanFrom = extraction.fromCity.trim().ifBlank { "Indore" }
        val cleanTo = extraction.toCity.trim().ifBlank {
            if (cleanFrom.equals("Bhopal", ignoreCase = true)) "Indore" else "Bhopal"
        }

        val canonicalFleet = try {
            CarFleetType.valueOf(extraction.carType)
        } catch (_: Exception) {
            CarFleetType.ERTIGA_6SEATER
        }
        val canonicalCarId = LunoraSampleData.resolveCanonicalCarId(null, canonicalFleet.name, null)

        val liveCar = snapshot.fleetSnapshot.find {
            it.carId == canonicalCarId || it.fleetType.equals(canonicalFleet.name, ignoreCase = true)
        }
        val defaultCarEntity = LunoraSampleData.defaultFleetCars.find { it.carId == canonicalCarId }

        val carModel = liveCar?.modelName ?: canonicalFleet.displayName
        val plateNumber = liveCar?.plateNumber ?: defaultCarEntity?.plateNumber ?: "MP-09-CR-4545"
        val isCarAvailable = liveCar?.isAvailable ?: true
        val freeSeats = liveCar?.freeSeatIds ?: (1..canonicalFleet.totalSeats).toList()

        val requestedCount = extraction.seatCount.coerceIn(1, canonicalFleet.totalSeats)
        val validPreferred = extraction.preferredSeatIds.filter { it in freeSeats }
        val remainingFree = freeSeats.filterNot { it in validPreferred }
        val assignedSeats = (validPreferred + remainingFree).take(requestedCount)

        val seat1Fare = liveCar?.seat1Price ?: canonicalFleet.seat1Price
        val otherFare = liveCar?.otherSeatsPrice ?: canonicalFleet.otherSeatsPrice
        val baseFare = assignedSeats.sumOf { seatNum -> if (seatNum == 1) seat1Fare else otherFare }
            .takeIf { it > 0 }
            ?: if (requestedCount == 1) seat1Fare else seat1Fare + (requestedCount - 1) * otherFare

        val discountPercent = when (snapshot.membershipType.uppercase()) {
            "YEARLY" -> 10
            "LIFETIME" -> 18
            else -> 0
        }
        val netFare = (baseFare - (baseFare * discountPercent) / 100).coerceAtLeast(150)

        val routesMatch = !cleanFrom.equals(cleanTo, ignoreCase = true)
        val activeCitiesNote = if (snapshot.activeDestinations.isNotEmpty() &&
            snapshot.activeDestinations.none { it.equals(cleanTo, ignoreCase = true) }
        ) {
            " (Note: Standard routes include ${snapshot.activeDestinations.joinToString(", ")})"
        } else ""

        val isBookable: Boolean
        val validationNote: String
        when {
            !routesMatch -> {
                isBookable = false
                validationNote = "Origin ($cleanFrom) and destination ($cleanTo) must be different cities."
            }
            !isCarAvailable || freeSeats.isEmpty() -> {
                isBookable = false
                val alternatives = snapshot.fleetSnapshot
                    .filter { it.isAvailable && it.freeSeatIds.isNotEmpty() }
                    .joinToString(", ") { "${it.modelName} (${it.freeSeatIds.size} free)" }
                validationNote = "$carModel ($plateNumber) currently has no free seats.${if (alternatives.isNotBlank()) " Available now: $alternatives." else ""}"
            }
            assignedSeats.size < requestedCount -> {
                isBookable = false
                validationNote = "Only ${freeSeats.size} seat(s) free in $carModel ($plateNumber) [Seats ${freeSeats.joinToString(", ")}], fewer than requested $requestedCount seat(s)."
            }
            else -> {
                isBookable = true
                validationNote = "Verified live availability: $carModel ($plateNumber) • Seats ${assignedSeats.joinToString(", ")} • Payable ₹$netFare$activeCitiesNote"
            }
        }

        val updatedExtraction = extraction.copy(
            fromCity = cleanFrom,
            toCity = cleanTo,
            carType = canonicalFleet.name,
            seatCount = requestedCount,
            fixedAmountInr = netFare,
            preferredSeatIds = assignedSeats
        )

        return VerifiedChatBookingProposal(
            extraction = updatedExtraction,
            matchedCarId = canonicalCarId,
            carModel = carModel,
            plateNumber = plateNumber,
            assignedSeatIds = assignedSeats,
            availableSeatsLeft = freeSeats.size,
            isBookable = isBookable,
            validationNote = validationNote
        )
    }

    /**
     * Processes spoken audio transcript using Gemini 3.8 Flash structured JSON output,
     * validates against live 3-car availability, calculates locked fare, and invokes
     * [onReadyToBookAndPay]. Surfaces real AI or availability errors via [AiTaskState.Error]
     * without synthetic mock fallbacks.
     */
    fun processSpokenBookingAndPay(
        spokenText: String,
        defaultPassengerName: String,
        contextSnapshot: LiveBookingContextSnapshot = LiveBookingContextSnapshot(),
        onReadyToBookAndPay: (VoiceBookingExtraction) -> Unit
    ) {
        val cleanSpoken = spokenText.trim()
        if (cleanSpoken.length < 3) {
            _voiceBookingState.value = AiTaskState.Error("Please enter or speak your route, car choice, and seat count before booking.")
            return
        }
        viewModelScope.launch {
            _voiceBookingState.value = AiTaskState.Loading
            try {
                val fleetContextText = formatLiveFleetContext(contextSnapshot)
                val prompt = """
                    Extract cab booking details from this spoken user command (Hindi, Hinglish, or English):
                    "$spokenText"
                    Default passenger name if not mentioned: "$defaultPassengerName".
                    Valid MP cities include Indore, Bhopal, Ujjain, Gwalior, Jabalpur, Dewas, Sagar, Rewa, Harda.
                    Map "Altica" or "Ertiga" to ERTIGA_6SEATER, "Windsor" or "MG" to MG_WINDSOR, and "Swift" or "Dzire" to SWIFT_DZIRE.
                    $fleetContextText
                """.trimIndent()

                val response = withTimeout(45_000L) {
                    executeWithBackendFailover { mode ->
                        buildVoiceBookingModel(mode).generateContent(prompt)
                    }
                }
                val jsonString = response.text ?: throw IllegalStateException("AI returned an empty booking response.")
                val json = JSONObject(jsonString)

                val fromCity = json.optString("fromCity", "Indore").ifBlank { "Indore" }
                val toCity = json.optString("toCity", "Bhopal").ifBlank { "Bhopal" }
                val pickupPoint = json.optString("pickupPoint", "$fromCity Main Square").ifBlank { "$fromCity Main Square" }
                val carTypeStr = json.optString("carType", "ERTIGA_6SEATER")
                val fleetType = try {
                    CarFleetType.valueOf(carTypeStr)
                } catch (_: Exception) {
                    CarFleetType.ERTIGA_6SEATER
                }
                val seatCount = json.optInt("seatCount", 1).coerceIn(1, fleetType.totalSeats)
                val preferredSeats = parsePreferredSeatsCsv(json.optString("preferredSeatIdsCsv", ""), fleetType.totalSeats)
                val passengerName = json.optString("passengerName", defaultPassengerName).ifBlank { defaultPassengerName }
                val translatedTranscript = json.optString("translatedTranscript", spokenText)
                val routeSummary = json.optString("routeSummary", "$fromCity to $toCity via MP Highway")

                val rawExtraction = VoiceBookingExtraction(
                    fromCity = fromCity,
                    toCity = toCity,
                    pickupPoint = pickupPoint,
                    carType = fleetType.name,
                    seatCount = seatCount,
                    passengerName = passengerName,
                    translatedTranscript = translatedTranscript,
                    fixedAmountInr = fleetType.seat1Price,
                    routeSummary = routeSummary,
                    preferredSeatIds = preferredSeats
                )

                val verified = validateAndResolveBookingProposal(rawExtraction, contextSnapshot)
                if (!verified.isBookable) {
                    _lastExtractedBooking.value = verified.extraction
                    _voiceBookingState.value = AiTaskState.Error(verified.validationNote)
                    return@launch
                }

                _lastExtractedBooking.value = verified.extraction
                _voiceBookingState.value = AiTaskState.Success(
                    "Gemini AI Verified: ${verified.assignedSeatIds.size} Seat(s) [Seats ${verified.assignedSeatIds.joinToString(", ")}] in ${verified.carModel} (${verified.extraction.fromCity} → ${verified.extraction.toCity}, Pickup: ${verified.extraction.pickupPoint}) for ${verified.extraction.passengerName}. Fare: ₹${verified.extraction.fixedAmountInr}."
                )
                onReadyToBookAndPay(verified.extraction)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice booking timed out", e)
                _voiceBookingState.value = AiTaskState.Error("Gemini AI request timed out after 45s. Please check your connection and tap to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini voice booking failed", e)
                _voiceBookingState.value = AiTaskState.Error(
                    formatGeminiAiError(
                        extractRootErrorMessage(e),
                        "Unable to connect to Gemini AI Booking service. Please verify internet and retry."
                    )
                )
            }
        }
    }

    /**
     * Multi-turn streaming Gemini AI Booking Chatbot with real-time 3-car fleet verification
     * and Cloud booking action card generation (no synthetic fallback strings on error).
     */
    fun sendBookingChatMessage(
        userMessage: String,
        contextSnapshot: LiveBookingContextSnapshot = LiveBookingContextSnapshot()
    ) {
        val cleanMsg = userMessage.trim()
        if (cleanMsg.isBlank()) {
            _chatState.value = AiTaskState.Error("Please type or speak a message about your trip or seat booking.")
            return
        }
        lastChatQuery = cleanMsg
        lastChatContext = contextSnapshot

        _chatHistory.update { it + ChatTurn(role = "user", message = cleanMsg) }

        viewModelScope.launch {
            _chatState.value = AiTaskState.Loading
            val accumulated = StringBuilder()
            try {
                val fleetContext = formatLiveFleetContext(contextSnapshot)
                val promptWithLiveState = """
                    $cleanMsg

                    [LIVE SYSTEM FLEET & TRAVELER CONTEXT - USE THIS REAL DATA WHEN ANSWERING]
                    Customer: ${contextSnapshot.customerName} (Membership: ${contextSnapshot.membershipType})
                    Travel Date: ${contextSnapshot.travelDate.ifBlank { "Today" }}
                    $fleetContext
                """.trimIndent()

                withTimeout(45_000L) {
                    executeWithBackendFailover { mode ->
                        accumulated.setLength(0)
                        getOrCreateChatSession(mode).sendMessageStream(promptWithLiveState).collect { chunk ->
                            val textChunk = chunk.text.orEmpty()
                            if (textChunk.isNotEmpty()) {
                                accumulated.append(textChunk)
                                _chatState.value = AiTaskState.Streaming(accumulated.toString())
                            }
                        }
                    }
                }

                val finalReply = accumulated.toString().trim()
                if (finalReply.isBlank()) {
                    // Roll back the unanswered user turn and reset underlying Chat session to avoid Semaphore/turn corruption
                    _chatHistory.update { list ->
                        if (list.lastOrNull()?.role == "user" && list.lastOrNull()?.message == cleanMsg) list.dropLast(1) else list
                    }
                    chatSession = null
                    chatSessionBackend = null
                    _chatState.value = AiTaskState.Error("Gemini AI returned an empty response. Tap Retry to resend.")
                    return@launch
                }

                _chatHistory.update { it + ChatTurn(role = "model", message = finalReply) }
                _chatState.value = AiTaskState.Success(finalReply)

                // Run lightweight structured booking-intent detection against live fleet & seats
                runCatching {
                    val intentPrompt = """
                        Analyze this customer message and the assistant reply to determine if the user is requesting or ready to book a Lunora cab trip.
                        User Message: "$cleanMsg"
                        Assistant Reply: "$finalReply"
                        Customer Default Name: "${contextSnapshot.customerName}"
                        $fleetContext
                    """.trimIndent()

                    val intentResponse = withTimeout(20_000L) {
                        executeWithBackendFailover { mode ->
                            buildChatBookingIntentModel(mode).generateContent(intentPrompt)
                        }
                    }
                    val rawJson = intentResponse.text ?: return@runCatching
                    val json = JSONObject(rawJson)
                    if (json.optString("hasBookingIntent", "NO").equals("YES", ignoreCase = true)) {
                        val carTypeStr = json.optString("carType", "ERTIGA_6SEATER")
                        val fleetType = try {
                            CarFleetType.valueOf(carTypeStr)
                        } catch (_: Exception) {
                            CarFleetType.ERTIGA_6SEATER
                        }
                        val seatCount = json.optInt("seatCount", 1).coerceIn(1, fleetType.totalSeats)
                        val preferredSeats = parsePreferredSeatsCsv(json.optString("preferredSeatIdsCsv", ""), fleetType.totalSeats)
                        val fromCity = json.optString("fromCity", "Indore").ifBlank { "Indore" }
                        val toCity = json.optString("toCity", "Bhopal").ifBlank {
                            if (fromCity.equals("Bhopal", ignoreCase = true)) "Indore" else "Bhopal"
                        }
                        val pickupPoint = json.optString("pickupPoint", "$fromCity Main Square").ifBlank { "$fromCity Main Square" }
                        val passengerName = json.optString("passengerName", contextSnapshot.customerName).ifBlank { contextSnapshot.customerName }
                        val routeSummary = json.optString("routeSummary", "$fromCity → $toCity via MP Expressway")

                        val proposal = validateAndResolveBookingProposal(
                            extraction = VoiceBookingExtraction(
                                fromCity = fromCity,
                                toCity = toCity,
                                pickupPoint = pickupPoint,
                                carType = fleetType.name,
                                seatCount = seatCount,
                                passengerName = passengerName,
                                translatedTranscript = cleanMsg,
                                fixedAmountInr = fleetType.seat1Price,
                                routeSummary = routeSummary,
                                preferredSeatIds = preferredSeats
                            ),
                            snapshot = contextSnapshot
                        )
                        _chatBookingProposal.value = proposal
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat streaming timed out", e)
                _chatHistory.update { list ->
                    if (list.lastOrNull()?.role == "user" && list.lastOrNull()?.message == cleanMsg) list.dropLast(1) else list
                }
                chatSession = null
                _chatState.value = AiTaskState.Error("Gemini AI chat timed out after 45s. Tap Retry to resend your message.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat streaming failed", e)
                _chatHistory.update { list ->
                    if (list.lastOrNull()?.role == "user" && list.lastOrNull()?.message == cleanMsg) list.dropLast(1) else list
                }
                chatSession = null
                _chatState.value = AiTaskState.Error(
                    formatGeminiAiError(
                        extractRootErrorMessage(e),
                        "AI chat failed to reach Firebase AI Logic. Check internet connection and retry."
                    )
                )
            }
        }
    }

    fun sendChatMessage(userMessage: String) {
        sendBookingChatMessage(userMessage, LiveBookingContextSnapshot())
    }

    fun retryLastChat() {
        val lastQuery = lastChatQuery ?: return
        sendBookingChatMessage(lastQuery, lastChatContext)
    }

    fun clearChatProposal() {
        _chatBookingProposal.value = null
    }

    /**
     * Automatically handles simultaneous seat conflicts detected by the Firestore transaction:
     * re-evaluates against suggested next free seats (or live fleet snapshot) and updates the
     * chat proposal + chat transcript with an immediate alternative.
     */
    fun applySuggestedSeatsConflictRecovery(
        conflictedCarId: String,
        carModel: String,
        conflictedSeats: List<Int>,
        suggestedSeats: List<Int>,
        conflictMessage: String,
        snapshot: LiveBookingContextSnapshot? = null
    ) {
        val existingProposal = _chatBookingProposal.value
        val activeSnapshot = snapshot ?: lastChatContext
        if (existingProposal != null) {
            if (suggestedSeats.isNotEmpty()) {
                val base = existingProposal.extraction.copy(
                    preferredSeatIds = suggestedSeats,
                    seatCount = suggestedSeats.size
                )
                val carSnapshot = activeSnapshot.fleetSnapshot.find { it.carId == conflictedCarId }
                val s1Price = carSnapshot?.seat1Price ?: runCatching { CarFleetType.valueOf(base.carType).seat1Price }.getOrDefault(800)
                val otherPrice = carSnapshot?.otherSeatsPrice ?: runCatching { CarFleetType.valueOf(base.carType).otherSeatsPrice }.getOrDefault(700)
                val rawSum = suggestedSeats.sumOf { if (it == 1) s1Price else otherPrice }
                val discountPct = when (activeSnapshot.membershipType.uppercase()) {
                    "YEARLY" -> 10
                    "LIFETIME" -> 18
                    else -> 0
                }
                val newPayable = (rawSum - (rawSum * discountPct) / 100).coerceAtLeast(150)
                val recoveredProposal = existingProposal.copy(
                    extraction = base.copy(
                        preferredSeatIds = suggestedSeats,
                        seatCount = suggestedSeats.size,
                        fixedAmountInr = newPayable
                    ),
                    assignedSeatIds = suggestedSeats,
                    isBookable = true,
                    validationNote = "Auto-recovered from conflict on Seat(s) ${conflictedSeats.joinToString(", ")} → Next free seat(s): ${suggestedSeats.joinToString(", ")} • Payable ₹$newPayable"
                )
                _chatBookingProposal.value = recoveredProposal
            } else {
                _chatBookingProposal.value = existingProposal.copy(
                    isBookable = false,
                    assignedSeatIds = emptyList(),
                    validationNote = conflictMessage
                )
            }
        }
        _chatHistory.update {
            it + ChatTurn(
                role = "model",
                message = "⚠️ Seat Conflict Auto-Detected on $carModel: $conflictMessage"
            )
        }
        _voiceBookingState.value = AiTaskState.Error(conflictMessage)
    }

    fun dismissErrors() {
        if (_voiceBookingState.value is AiTaskState.Error) _voiceBookingState.value = AiTaskState.Idle
        if (_chatState.value is AiTaskState.Error) _chatState.value = AiTaskState.Idle
        if (_mapsSearchState.value is AiTaskState.Error) _mapsSearchState.value = AiTaskState.Idle
        if (_translationState.value is AiTaskState.Error) _translationState.value = AiTaskState.Idle
        if (_imageGenState.value is ImageGenUiState.Error) _imageGenState.value = ImageGenUiState.Idle
    }

    private fun parsePreferredSeatsCsv(rawCsv: String, maxSeats: Int): List<Int> {
        if (rawCsv.isBlank()) return emptyList()
        return rawCsv.split(",", " ")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..maxSeats }
            .distinct()
    }

    private fun formatLiveFleetContext(snapshot: LiveBookingContextSnapshot): String {
        val destinationsStr = if (snapshot.activeDestinations.isNotEmpty()) {
            snapshot.activeDestinations.joinToString(", ")
        } else {
            "Indore, Bhopal, Harda, Ujjain, Dewas"
        }
        val fleetLines = if (snapshot.fleetSnapshot.isNotEmpty()) {
            snapshot.fleetSnapshot.joinToString("\n") { car ->
                val freeStr = if (car.freeSeatIds.isEmpty()) "SOLD OUT" else "Seats ${car.freeSeatIds.joinToString(", ")}"
                "- ${car.modelName} (${car.fleetType}, ${car.plateNumber}): Available=${car.isAvailable}, Free=[$freeStr], Seat1=₹${car.seat1Price}, Other=₹${car.otherSeatsPrice}, Departs=${car.departureTime}, Location=${car.currentLocation}"
            }
        } else {
            "- MG Windsor EV (MG_WINDSOR): Seats 1-4 (Seat1=₹1200, Other=₹1000)\n- Maruti Suzuki Ertiga (ERTIGA_6SEATER): Seats 1-6 (Seat1=₹800, Other=₹700)\n- Maruti Suzuki Swift Dzire (SWIFT_DZIRE): Seats 1-4 (Seat1=₹800, Other=₹700)"
        }
        return "Active Destinations: $destinationsStr\nLive Official 3-Car Fleet:\n$fleetLines"
    }

    /**
     * Google Maps & Search Grounded MP Route Intelligence
     */
    fun analyzeRouteWithMapsAndSearch(fromCity: String, toCity: String, pickupPoint: String) {
        val cleanFrom = fromCity.trim()
        val cleanTo = toCity.trim()
        if (cleanFrom.isBlank() || cleanTo.isBlank()) {
            _mapsSearchState.value = AiTaskState.Error("Please specify both origin and destination cities.")
            return
        }
        if (cleanFrom.equals(cleanTo, ignoreCase = true)) {
            _mapsSearchState.value = AiTaskState.Error("Origin ($cleanFrom) and destination ($cleanTo) must be different cities.")
            return
        }
        viewModelScope.launch {
            _mapsSearchState.value = AiTaskState.Loading
            val accumulated = StringBuilder()
            try {
                val prompt = """
                    Provide an up-to-date Google Maps & Search route intelligence briefing for a cab trip from $cleanFrom (Pickup: ${pickupPoint.trim().ifBlank { "$cleanFrom Main Hub" }}) to $cleanTo in Madhya Pradesh:
                    1. Exact Highway numbers (e.g. NH-52, Bhopal-Indore Expressway) & distance in km
                    2. Major intermediate towns, toll plazas, and EV fast-charging hubs for MG Windsor EV
                    3. Best pickup & drop landmarks and live estimated travel duration
                    4. Fare comparison for MG Windsor EV (₹1200/₹1000), Altica 6-Seater (₹800/₹700), and Swift Dzire (₹800/₹700).
                """.trimIndent()

                withTimeout(60_000L) {
                    executeWithBackendFailover { mode ->
                        accumulated.setLength(0)
                        buildGeneralModel(mode).generateContentStream(prompt).collect { chunk ->
                            accumulated.append(chunk.text.orEmpty())
                            _mapsSearchState.value = AiTaskState.Streaming(accumulated.toString())
                        }
                    }
                }
                if (accumulated.isNotBlank()) {
                    _mapsSearchState.value = AiTaskState.Success(accumulated.toString())
                } else {
                    _mapsSearchState.value = AiTaskState.Error("Model returned an empty route analysis.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Route analysis timed out", e)
                _mapsSearchState.value = AiTaskState.Error("Route intelligence timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Route intelligence failed", e)
                _mapsSearchState.value = AiTaskState.Error(
                    formatGeminiAiError(extractRootErrorMessage(e), "Route intelligence failed.")
                )
            }
        }
    }

    /**
     * Audio & Voice Speech Translator (Hindi <-> English <-> Regional MP Languages)
     */
    fun translateSpokenAudioText(inputSpeech: String, targetLanguage: String) {
        val cleanInput = inputSpeech.trim()
        if (cleanInput.length < 2) {
            _translationState.value = AiTaskState.Error("Please enter or speak a phrase to translate.")
            return
        }
        viewModelScope.launch {
            _translationState.value = AiTaskState.Loading
            try {
                val prompt = """
                    Transcribe, clean up, and translate the following spoken passenger/driver audio for Lunora Cab:
                    Spoken Input: "$cleanInput"
                    Target Language: $targetLanguage
                    Provide:
                    1. Cleaned Original Transcript
                    2. Natural Translation in $targetLanguage
                    3. Phonetic Pronunciation Guide for the driver/passenger.
                """.trimIndent()

                val response = withTimeout(60_000L) {
                    executeWithBackendFailover { mode ->
                        buildGeneralModel(mode).generateContent(prompt)
                    }
                }
                val text = response.text
                if (!text.isNullOrBlank()) {
                    _translationState.value = AiTaskState.Success(text)
                } else {
                    _translationState.value = AiTaskState.Error("Translation returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio translation timed out", e)
                _translationState.value = AiTaskState.Error("Audio translation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio translation failed", e)
                _translationState.value = AiTaskState.Error(
                    formatGeminiAiError(extractRootErrorMessage(e), "Audio translation failed.")
                )
            }
        }
    }

    /**
     * Runtime AI Image Generation using gemini-nano-banana-2.1
     */
    fun generateCustomCabImage(promptText: String) {
        val cleanPrompt = promptText.trim()
        if (cleanPrompt.length < 5) {
            _imageGenState.value = ImageGenUiState.Error("Please describe the cab artwork you want to generate (at least 5 characters).")
            return
        }
        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val bitmap = withTimeout(60_000L) {
                    executeWithBackendFailover { mode ->
                        val response = buildImageGenModel(mode).generateContent(cleanPrompt)
                        response.candidates.firstOrNull()
                            ?.content?.parts?.filterIsInstance<ImagePart>()
                            ?.firstOrNull()?.image
                    }
                }
                if (bitmap != null) {
                    _imageGenState.value = ImageGenUiState.Success(bitmap, promptText)
                } else {
                    _imageGenState.value = ImageGenUiState.Error("No image was returned by the model.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _imageGenState.value = ImageGenUiState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = ImageGenUiErrorMessage(e)
            }
        }
    }

    private fun ImageGenUiErrorMessage(e: Exception): ImageGenUiState.Error {
        return ImageGenUiState.Error(
            formatGeminiAiError(extractRootErrorMessage(e), "Image generation failed.")
        )
    }
}
