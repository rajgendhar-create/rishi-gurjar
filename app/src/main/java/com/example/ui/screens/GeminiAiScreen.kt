package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.LunoraSampleData
import com.example.model.SeatStatus
import com.example.ui.theme.*
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.GeminiAiViewModel
import com.example.viewmodel.ImageGenUiState
import com.example.viewmodel.LiveBookingContextSnapshot
import com.example.viewmodel.LiveFleetCarContext
import com.example.viewmodel.LunoraTab
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel
import java.util.Locale

@Composable
fun GeminiAiScreen(
    lunoraViewModel: LunoraViewModel,
    uiState: LunoraUiState,
    aiViewModel: GeminiAiViewModel = viewModel(
        factory = GeminiAiViewModel.provideFactory(
            LocalContext.current.applicationContext as? com.example.LunoraApplication
        )
    ),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile by lunoraViewModel.customerProfile.collectAsStateWithLifecycle()
    val fleetCars by lunoraViewModel.fleetCars.collectAsStateWithLifecycle()
    val activeDestinations by lunoraViewModel.activeDestinations.collectAsStateWithLifecycle()
    val trips by lunoraViewModel.trips.collectAsStateWithLifecycle()

    val voiceState by aiViewModel.voiceBookingState.collectAsStateWithLifecycle()
    val lastExtracted by aiViewModel.lastExtractedBooking.collectAsStateWithLifecycle()
    val chatHistory by aiViewModel.chatHistory.collectAsStateWithLifecycle()
    val chatState by aiViewModel.chatState.collectAsStateWithLifecycle()
    val chatBookingProposal by aiViewModel.chatBookingProposal.collectAsStateWithLifecycle()
    val mapsSearchState by aiViewModel.mapsSearchState.collectAsStateWithLifecycle()
    val translationState by aiViewModel.translationState.collectAsStateWithLifecycle()
    val imageGenState by aiViewModel.imageGenState.collectAsStateWithLifecycle()
    val activeBackendMode by aiViewModel.activeBackendMode.collectAsStateWithLifecycle()
    val sdkStatusSummary by aiViewModel.sdkStatusSummary.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        com.example.LunoraApplication.verifyAndReinitializeFirebaseConfig(context)
    }

    val liveBookingSnapshot = remember(fleetCars, activeDestinations, trips, uiState.travelDate, profile, uiState.loginNameInput) {
        val fleetContexts = fleetCars.map { car ->
            val blockedSeats = car.blockedSeatIdsCsv
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .toSet()
            val matchingTrip = trips.find { it.vehicle.id == car.carId }
            val bookedInTrip = matchingTrip?.seats
                ?.filter { it.status != SeatStatus.AVAILABLE }
                ?.map { it.id }
                ?.toSet()
                ?: emptySet()
            val freeSeats = (1..car.totalSeats).filter { it !in blockedSeats && it !in bookedInTrip }

            LiveFleetCarContext(
                carId = car.carId,
                modelName = car.modelName,
                plateNumber = car.plateNumber,
                fleetType = car.fleetTypeName,
                isAvailable = car.isAvailable && freeSeats.isNotEmpty(),
                freeSeatIds = freeSeats,
                seat1Price = car.seat1Price,
                otherSeatsPrice = car.otherSeatsPrice,
                departureTime = car.departureTime,
                currentLocation = car.currentLocation
            )
        }
        LiveBookingContextSnapshot(
            customerName = uiState.loginNameInput.ifBlank { profile?.fullName ?: "Valued Traveler" },
            membershipType = profile?.membershipType ?: "NONE",
            travelDate = uiState.travelDate,
            activeDestinations = activeDestinations,
            fleetSnapshot = fleetContexts
        )
    }

    var selectedAiMode by remember { mutableStateOf("VOICE_BOOK") } // VOICE_BOOK, CHAT, MAPS_SEARCH, TRANSLATE, IMAGE_STUDIO
    var spokenCommandInput by remember {
        mutableStateOf("Book 2 seats in Altica from Indore to Bhopal at Vijay Nagar Square for ${profile?.fullName ?: "Traveler"}")
    }
    var isListeningMic by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    var autoSpeakChatReplies by remember { mutableStateOf(false) }
    var isTtsSpeaking by remember { mutableStateOf(false) }
    var lastSpokenTurnCount by remember { mutableIntStateOf(1) }
    var chatBookingConfirmMessage by remember { mutableStateOf<String?>(null) }
    var chatBookingErrorMessage by remember { mutableStateOf<String?>(null) }

    var translateInput by remember { mutableStateOf("भैया, विजय नगर स्क्वायर पर मेरी अल्टिका कैब कब आएगी?") }
    var targetLanguage by remember { mutableStateOf("English & Hindi") }
    var imagePromptInput by remember {
        mutableStateOf("A royal white Maruti Suzuki Ertiga and MG Windsor EV with golden crown emblem driving on the Indore-Bhopal expressway at sunset, photorealistic")
    }

    // Text-To-Speech for speaking back AI booking confirmations once (never loops)
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale("en", "IN")
                engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isTtsSpeaking = true
                    }

                    override fun onDone(utteranceId: String?) {
                        isTtsSpeaking = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isTtsSpeaking = false
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        isTtsSpeaking = false
                    }
                })
            }
        }
        ttsEngine = engine
        onDispose {
            isTtsSpeaking = false
            engine?.stop()
            engine?.shutdown()
        }
    }

    // Stop any active TTS utterance cleanly whenever the user switches AI modes
    LaunchedEffect(selectedAiMode) {
        ttsEngine?.stop()
        isTtsSpeaking = false
    }

    // Lifecycle-aware TTS stop when app moves to background
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, ttsEngine) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP ||
                event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE
            ) {
                ttsEngine?.stop()
                isTtsSpeaking = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Optional single-pass read-back of new Gemini chat replies when user enables Auto-Speak
    LaunchedEffect(chatHistory.size, autoSpeakChatReplies) {
        if (autoSpeakChatReplies && chatHistory.size > lastSpokenTurnCount) {
            val latest = chatHistory.lastOrNull()
            if (latest?.role == "model" && latest.message.isNotBlank()) {
                lastSpokenTurnCount = chatHistory.size
                ttsEngine?.speak(
                    latest.message.take(400),
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "chat_reply_${chatHistory.size}"
                )
            }
        } else if (!autoSpeakChatReplies) {
            lastSpokenTurnCount = chatHistory.size
        }
    }

    // SpeechRecognizer helper
    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    val currentSnapshot by rememberUpdatedState(liveBookingSnapshot)
    val currentMode by rememberUpdatedState(selectedAiMode)

    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListeningMic = true }
            override fun onBeginningOfSpeech() { isListeningMic = true }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListeningMic = false }
            override fun onError(error: Int) { isListeningMic = false }
            override fun onResults(results: Bundle?) {
                isListeningMic = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val recognized = matches?.firstOrNull()
                if (!recognized.isNullOrBlank()) {
                    when (currentMode) {
                        "TRANSLATE" -> {
                            translateInput = recognized
                            aiViewModel.translateSpokenAudioText(recognized, targetLanguage)
                        }
                        "CHAT" -> {
                            chatInput = ""
                            aiViewModel.sendBookingChatMessage(recognized, currentSnapshot)
                        }
                        else -> {
                            spokenCommandInput = recognized
                            aiViewModel.processSpokenBookingAndPay(
                                spokenText = recognized,
                                defaultPassengerName = currentSnapshot.customerName,
                                contextSnapshot = currentSnapshot
                            ) { extracted ->
                                ttsEngine?.speak(
                                    "Booking ${extracted.seatCount} seats from ${extracted.fromCity} to ${extracted.toCity}. Total fixed amount ${extracted.fixedAmountInr} rupees. Opening PhonePe.",
                                    TextToSpeech.QUEUE_FLUSH,
                                    null,
                                    "voice_book_id"
                                )
                                lunoraViewModel.executeAiVoiceBookingAndPay(
                                    context = context,
                                    extraction = extracted,
                                    openPhonePeNow = true,
                                    onSeatConflict = { carId, carModel, conflicted, suggested, msg ->
                                        aiViewModel.applySuggestedSeatsConflictRecovery(
                                            conflictedCarId = carId,
                                            carModel = carModel,
                                            conflictedSeats = conflicted,
                                            suggestedSeats = suggested,
                                            conflictMessage = msg,
                                            snapshot = currentSnapshot
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer?.setRecognitionListener(listener)
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted && speechRecognizer != null) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            }
            speechRecognizer.startListening(intent)
        }
    }

    fun triggerMicrophone() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            if (speechRecognizer != null) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                }
                speechRecognizer.startListening(intent)
            }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg)
            .testTag("gemini_ai_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // AI Command Hero Banner with Generated AI Artwork
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(195.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_lunora_ai_command_banner_1793956405519),
                    contentDescription = "Lunora Gemini AI Command Banner",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    LunoraNavyDark.copy(alpha = 0.85f),
                                    LunoraNavyDark
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Surface(
                        color = LunoraGold,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "✨ POWERED BY GEMINI AI LOGIC",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Speak & Chat to Book Official Cabs",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = sdkStatusSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = { aiViewModel.reinitializeGeminiSdk(context) },
                            label = {
                                Text(
                                    text = "Re-Init SDK (${activeBackendMode.name})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraGold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Re-initialize Firebase Vertex AI SDK",
                                    tint = LunoraGold,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.testTag("ai_reinitialize_sdk_btn")
                        )
                    }
                }
            }
        }

        // Mode Selector Pills
        item {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val modes = listOf(
                    "VOICE_BOOK" to "🎙️ Speak & Pay",
                    "CHAT" to "💬 AI Booking Chat",
                    "MAPS_SEARCH" to "🗺️ Maps & Search",
                    "TRANSLATE" to "🌐 Audio Translate",
                    "IMAGE_STUDIO" to "🎨 AI Image Studio"
                )
                items(modes) { (key, label) ->
                    FilterChip(
                        selected = selectedAiMode == key,
                        onClick = { selectedAiMode = key },
                        label = {
                            Text(
                                text = label,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LunoraNavyDark,
                            selectedLabelColor = LunoraGold
                        ),
                        modifier = Modifier.testTag("ai_mode_chip_$key")
                    )
                }
            }
        }

        // MODE 1: SPEAK TO BOOK & DIRECTLY PAY ON PHONEPE
        if (selectedAiMode == "VOICE_BOOK") {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Speak in Hindi or English to Book & Pay",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "Verifies live free seats across our 3-car fleet (MG Windsor EV, Suzuki Ertiga, Swift Dzire), saves booking in Cloud Firestore, and opens PhonePe (${LunoraSampleData.OFFICIAL_UPI_ID}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraTextSecondary
                                )
                            }
                            IconButton(
                                onClick = { triggerMicrophone() },
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(if (isListeningMic) Color(0xFFDC2626) else Color(0xFF5F259F))
                                    .testTag("voice_mic_button")
                            ) {
                                Icon(
                                    imageVector = if (isListeningMic) Icons.Default.Mic else Icons.Default.KeyboardVoice,
                                    contentDescription = "Speak to Book",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        if (isListeningMic) {
                            Surface(
                                color = Color(0xFFFEE2E2),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🔴 Listening to your voice... Speak your origin, destination, car, and seats!",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = spokenCommandInput,
                            onValueChange = { spokenCommandInput = it },
                            label = { Text("Spoken Voice Command (Hindi / English)") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_command_input")
                        )

                        // Quick Voice Preset Chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val presets = listOf(
                                "Book 2 seats in Altica from Indore to Bhopal at Vijay Nagar",
                                "इंदौर से उज्जैन 1 फ्रंट सीट एमजी विंडसर में बुक करो",
                                "Book 3 seats in Swift Dzire from Indore to Harda"
                            )
                            items(presets) { preset ->
                                AssistChip(
                                    onClick = { spokenCommandInput = preset },
                                    label = { Text(preset, fontSize = 11.sp) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                aiViewModel.processSpokenBookingAndPay(
                                    spokenText = spokenCommandInput,
                                    defaultPassengerName = liveBookingSnapshot.customerName,
                                    contextSnapshot = liveBookingSnapshot
                                ) { extracted ->
                                    ttsEngine?.speak(
                                        "Booking ${extracted.seatCount} seats in ${extracted.carType} from ${extracted.fromCity} to ${extracted.toCity}. Total fixed amount ${extracted.fixedAmountInr} rupees. Forwarding to PhonePe.",
                                        TextToSpeech.QUEUE_FLUSH,
                                        null,
                                        "voice_book_btn"
                                    )
                                    lunoraViewModel.executeAiVoiceBookingAndPay(
                                        context = context,
                                        extraction = extracted,
                                        openPhonePeNow = true,
                                        onSeatConflict = { carId, carModel, conflicted, suggested, msg ->
                                            aiViewModel.applySuggestedSeatsConflictRecovery(
                                                conflictedCarId = carId,
                                                carModel = carModel,
                                                conflictedSeats = conflicted,
                                                suggestedSeats = suggested,
                                                conflictMessage = msg,
                                                snapshot = liveBookingSnapshot
                                            )
                                        }
                                    )
                                }
                            },
                            enabled = voiceState !is AiTaskState.Loading && !uiState.isBookingSubmitting,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5F259F)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("ai_speak_book_pay_button")
                        ) {
                            if (voiceState is AiTaskState.Loading || uiState.isBookingSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = LunoraGold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Verifying Cloud Seats...",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = LunoraGold)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "AI Book & Pay Directly on PhonePe",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }

                        when (val state = voiceState) {
                            is AiTaskState.Loading -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("Verifying route, live seats & locking PhonePe fare...", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            is AiTaskState.Success -> {
                                Surface(
                                    color = Color(0xFFDCFCE7),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("✅ Gemini Voice Booking Verified!", fontWeight = FontWeight.ExtraBold, color = Color(0xFF166534))
                                        Text(state.text, style = MaterialTheme.typography.bodySmall, color = Color(0xFF14532D))
                                        lastExtracted?.let { ext ->
                                            Text("Translation: ${ext.translatedTranscript}", style = MaterialTheme.typography.labelSmall, color = LunoraNavyDark)
                                            Text("Route Info: ${ext.routeSummary}", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                                        }
                                    }
                                }
                            }
                            is AiTaskState.Error -> {
                                AiErrorNoticeCard(
                                    message = "AI Booking Notice: ${state.message}",
                                    onBookCab = { lunoraViewModel.selectTab(LunoraTab.BOOKING) },
                                    onRetry = {
                                        aiViewModel.processSpokenBookingAndPay(
                                            spokenText = spokenCommandInput,
                                            defaultPassengerName = liveBookingSnapshot.customerName,
                                            contextSnapshot = liveBookingSnapshot
                                        ) { extracted ->
                                            lunoraViewModel.executeAiVoiceBookingAndPay(
                                                context = context,
                                                extraction = extracted,
                                                openPhonePeNow = true
                                            )
                                        }
                                    },
                                    onDismiss = { aiViewModel.dismissErrors() }
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }
        }

        // MODE 2: ERROR-FREE AI BOOKING CHATBOT WITH LIVE SEAT & FLEET VERIFICATION
        if (selectedAiMode == "CHAT") {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Lunora AI Booking & Voice Concierge",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "${liveBookingSnapshot.fleetSnapshot.size} official cars active • Real-time seat sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = autoSpeakChatReplies,
                                    onClick = {
                                        autoSpeakChatReplies = !autoSpeakChatReplies
                                        if (!autoSpeakChatReplies) {
                                            ttsEngine?.stop()
                                            isTtsSpeaking = false
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = if (autoSpeakChatReplies) "Voice ON" else "Voice OFF",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (autoSpeakChatReplies) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                            contentDescription = "Toggle voice replies",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_voice_toggle_chip")
                                )

                                AssistChip(
                                    onClick = {
                                        chatBookingConfirmMessage = null
                                        chatBookingErrorMessage = null
                                        aiViewModel.resetChatSession()
                                    },
                                    label = { Text("Reset", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = "Reset AI Chat",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_reset_chip")
                                )

                                if (isTtsSpeaking) {
                                    AssistChip(
                                        onClick = {
                                            ttsEngine?.stop()
                                            isTtsSpeaking = false
                                        },
                                        label = { Text("Stop", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                        leadingIcon = {
                                            Icon(Icons.Default.StopCircle, contentDescription = "Stop voice", tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }

                        // Quick booking conversation starters
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val quickPrompts = listOf(
                                "Which cabs & seats are free Indore to Bhopal today?",
                                "Book 1 front seat in MG Windsor EV Indore to Harda",
                                "Book 2 seats in Suzuki Ertiga Indore to Bhopal"
                            )
                            items(quickPrompts) { prompt ->
                                AssistChip(
                                    onClick = {
                                        chatBookingConfirmMessage = null
                                        chatBookingErrorMessage = null
                                        aiViewModel.sendBookingChatMessage(prompt, liveBookingSnapshot)
                                    },
                                    label = { Text(prompt, fontSize = 11.sp) }
                                )
                            }
                        }

                        chatHistory.forEach { turn ->
                            val isUser = turn.role == "user"
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Surface(
                                    color = if (isUser) LunoraNavyDark else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.widthIn(max = 310.dp)
                                ) {
                                    Text(
                                        text = turn.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isUser) Color.White else LunoraNavyDark,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        when (val st = chatState) {
                            is AiTaskState.Loading -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("Checking live fleet availability & composing reply...", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                                }
                            }
                            is AiTaskState.Streaming -> {
                                Surface(
                                    color = Color(0xFFF3E8FF),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = st.partialText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunoraNavyDark,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                            is AiTaskState.Error -> {
                                AiErrorNoticeCard(
                                    message = st.message,
                                    onBookCab = { lunoraViewModel.selectTab(LunoraTab.BOOKING) },
                                    onRetry = { aiViewModel.retryLastChat() },
                                    onDismiss = { aiViewModel.dismissErrors() },
                                    cardModifier = Modifier.testTag("gemini_chat_error_card"),
                                    retryButtonTag = "gemini_chat_retry_btn"
                                )
                            }
                            else -> {}
                        }

                        // Verified Chat Booking Action Card (directly synced to Firestore)
                        chatBookingProposal?.let { proposal ->
                            Surface(
                                color = if (proposal.isBookable) Color(0xFFECFDF5) else Color(0xFFFFF7ED),
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.2.dp,
                                    if (proposal.isBookable) LunoraEmerald else Color(0xFFF59E0B)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_chat_booking_proposal_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (proposal.isBookable) "✅ Verified Cab Booking Proposal" else "⚠️ Seat / Fleet Availability Notice",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (proposal.isBookable) Color(0xFF065F46) else Color(0xFF92400E)
                                        )
                                        IconButton(
                                            onClick = { aiViewModel.clearChatProposal() },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Close proposal", modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    Text(
                                        text = "${proposal.extraction.fromCity} → ${proposal.extraction.toCity} • Pickup: ${proposal.extraction.pickupPoint}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = "${proposal.carModel} (${proposal.plateNumber}) • Seats: ${proposal.assignedSeatIds.joinToString(", ").ifBlank { "None" }} • Payable: ₹${proposal.extraction.fixedAmountInr}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LunoraNavyDark
                                    )
                                    Text(
                                        text = proposal.validationNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (proposal.isBookable) LunoraEmerald else Color(0xFFB45309)
                                    )

                                    if (proposal.isBookable) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    lunoraViewModel.executeAiVoiceBookingAndPay(
                                                        context = context,
                                                        extraction = proposal.extraction,
                                                        openPhonePeNow = true,
                                                        onBookedSuccess = { ticket ->
                                                            chatBookingErrorMessage = null
                                                            chatBookingConfirmMessage = "Confirmed PNR ${ticket.pnr} in Cloud Firestore (${ticket.vehicle.modelName}, Seats ${ticket.seatsBooked.joinToString(",")})."
                                                            aiViewModel.clearChatProposal()
                                                        },
                                                        onBookingError = { err ->
                                                            chatBookingConfirmMessage = null
                                                            chatBookingErrorMessage = err
                                                        },
                                                        onSeatConflict = { carId, carModel, conflicted, suggested, msg ->
                                                            aiViewModel.applySuggestedSeatsConflictRecovery(
                                                                conflictedCarId = carId,
                                                                carModel = carModel,
                                                                conflictedSeats = conflicted,
                                                                suggestedSeats = suggested,
                                                                conflictMessage = msg,
                                                                snapshot = liveBookingSnapshot
                                                            )
                                                        }
                                                    )
                                                },
                                                enabled = !uiState.isBookingSubmitting,
                                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("ai_chat_confirm_booking_btn")
                                            ) {
                                                if (uiState.isBookingSubmitting) {
                                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LunoraGold)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                }
                                                Text("Confirm & Pay (₹${proposal.extraction.fixedAmountInr})", color = LunoraGold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    lunoraViewModel.executeAiVoiceBookingAndPay(
                                                        context = context,
                                                        extraction = proposal.extraction,
                                                        openPhonePeNow = false,
                                                        onBookedSuccess = { ticket ->
                                                            chatBookingErrorMessage = null
                                                            chatBookingConfirmMessage = "Booked PNR ${ticket.pnr} & synced to Firestore!"
                                                            aiViewModel.clearChatProposal()
                                                            lunoraViewModel.selectTab(LunoraTab.TICKETS)
                                                        },
                                                        onBookingError = { err ->
                                                            chatBookingConfirmMessage = null
                                                            chatBookingErrorMessage = err
                                                        },
                                                        onSeatConflict = { carId, carModel, conflicted, suggested, msg ->
                                                            aiViewModel.applySuggestedSeatsConflictRecovery(
                                                                conflictedCarId = carId,
                                                                carModel = carModel,
                                                                conflictedSeats = conflicted,
                                                                suggestedSeats = suggested,
                                                                conflictMessage = msg,
                                                                snapshot = liveBookingSnapshot
                                                            )
                                                        }
                                                    )
                                                },
                                                enabled = !uiState.isBookingSubmitting,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text("M-Ticket", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!chatBookingConfirmMessage.isNullOrBlank()) {
                            Surface(
                                color = LunoraEmeraldLight,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = chatBookingConfirmMessage!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraEmerald,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        if (!chatBookingErrorMessage.isNullOrBlank()) {
                            Surface(
                                color = Color(0xFFFEE2E2),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = chatBookingErrorMessage!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (isListeningMic) {
                            Surface(
                                color = Color(0xFFFEE2E2),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🔴 Listening for voice booking message...",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B),
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = chatInput,
                                onValueChange = { chatInput = it },
                                placeholder = { Text("Ask route, available seats, or say Book 2 seats...") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gemini_chat_input")
                            )
                            IconButton(
                                onClick = { triggerMicrophone() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isListeningMic) Color(0xFFDC2626) else Color(0xFF5F259F))
                                    .testTag("chat_mic_button")
                            ) {
                                Icon(
                                    imageVector = if (isListeningMic) Icons.Default.Mic else Icons.Default.KeyboardVoice,
                                    contentDescription = "Voice Message to AI Chatbot",
                                    tint = Color.White
                                )
                            }
                            Button(
                                onClick = {
                                    val msg = chatInput
                                    chatInput = ""
                                    chatBookingConfirmMessage = null
                                    chatBookingErrorMessage = null
                                    aiViewModel.sendBookingChatMessage(msg, liveBookingSnapshot)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("gemini_chat_send_btn")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send", tint = LunoraGold)
                            }
                        }
                    }
                }
            }
        }

        // MODE 3: GOOGLE MAPS & SEARCH GROUNDED ROUTE INTELLIGENCE
        if (selectedAiMode == "MAPS_SEARCH") {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Google Maps & Search MP Highway Intelligence",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Active Route: ${uiState.fromCity} → ${uiState.toCity} (Pickup: ${uiState.customPickupPoint})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraEmerald
                        )

                        Button(
                            onClick = {
                                aiViewModel.analyzeRouteWithMapsAndSearch(
                                    fromCity = uiState.fromCity,
                                    toCity = uiState.toCity,
                                    pickupPoint = uiState.customPickupPoint
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("maps_search_analyze_btn")
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, tint = LunoraGold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Fetch Live Maps & Search Route Briefing", color = LunoraGold, fontWeight = FontWeight.Bold)
                        }

                        when (val st = mapsSearchState) {
                            is AiTaskState.Loading -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text("Analyzing MP highways, toll plazas & EV stations...", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            is AiTaskState.Streaming -> {
                                Surface(color = LunoraBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(st.partialText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                                }
                            }
                            is AiTaskState.Success -> {
                                Surface(color = LunoraBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(st.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                                }
                            }
                            is AiTaskState.Error -> {
                                AiErrorNoticeCard(
                                    message = "Notice: ${st.message}",
                                    onBookCab = { lunoraViewModel.selectTab(LunoraTab.BOOKING) },
                                    onRetry = {
                                        aiViewModel.analyzeRouteWithMapsAndSearch(
                                            fromCity = uiState.fromCity,
                                            toCity = uiState.toCity,
                                            pickupPoint = uiState.customPickupPoint
                                        )
                                    },
                                    onDismiss = { aiViewModel.dismissErrors() }
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }
        }

        // MODE 4: AUDIO & SPEECH TRANSLATOR
        if (selectedAiMode == "TRANSLATE") {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live Audio Transcription & Translator",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = "Tap the mic to speak in Hindi, English, Malwi, or Bundeli for instant passenger-driver translation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LunoraTextSecondary
                                )
                            }
                            IconButton(
                                onClick = { triggerMicrophone() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(LunoraEmerald)
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = "Record Audio to Translate", tint = Color.White)
                            }
                        }

                        OutlinedTextField(
                            value = translateInput,
                            onValueChange = { translateInput = it },
                            label = { Text("Spoken Audio / Text to Translate") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("English & Hindi", "Hindi Only", "Marathi & Bundeli").forEach { lang ->
                                FilterChip(
                                    selected = targetLanguage == lang,
                                    onClick = { targetLanguage = lang },
                                    label = { Text(lang, fontSize = 11.sp) }
                                )
                            }
                        }

                        Button(
                            onClick = { aiViewModel.translateSpokenAudioText(translateInput, targetLanguage) },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("translate_audio_btn")
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, tint = LunoraGold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Transcribe & Translate Audio", color = LunoraGold, fontWeight = FontWeight.Bold)
                        }

                        when (val st = translationState) {
                            is AiTaskState.Loading -> {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                            is AiTaskState.Success -> {
                                Surface(color = LunoraBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(st.text, style = MaterialTheme.typography.bodySmall, color = LunoraNavyDark)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    ttsEngine?.speak(st.text, TextToSpeech.QUEUE_FLUSH, null, "tts_translate")
                                                },
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Speak Translation", fontSize = 12.sp)
                                            }
                                            if (isTtsSpeaking) {
                                                OutlinedButton(
                                                    onClick = {
                                                        ttsEngine?.stop()
                                                        isTtsSpeaking = false
                                                    },
                                                    modifier = Modifier.height(48.dp)
                                                ) {
                                                    Icon(Icons.Default.StopCircle, contentDescription = "Stop Voice", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Stop", fontSize = 12.sp, color = Color(0xFFDC2626))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            is AiTaskState.Error -> {
                                AiErrorNoticeCard(
                                    message = "Notice: ${st.message}",
                                    onBookCab = { lunoraViewModel.selectTab(LunoraTab.BOOKING) },
                                    onRetry = { aiViewModel.translateSpokenAudioText(translateInput, targetLanguage) },
                                    onDismiss = { aiViewModel.dismissErrors() }
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }
        }

        // MODE 5: RUNTIME AI IMAGE STUDIO (gemini-nano-banana-2.1)
        if (selectedAiMode == "IMAGE_STUDIO") {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Gemini Nano Banana 2.1 AI Image Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Generate custom Lunora Cab posters, Royal Crown emblems, or MP travel visuals using gemini-nano-banana-2.1.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunoraTextSecondary
                        )

                        OutlinedTextField(
                            value = imagePromptInput,
                            onValueChange = { imagePromptInput = it },
                            label = { Text("AI Image Prompt") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_image_prompt_input")
                        )

                        Button(
                            onClick = { aiViewModel.generateCustomCabImage(imagePromptInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_generate_image_btn")
                        ) {
                            Icon(Icons.Default.Brush, contentDescription = null, tint = LunoraGold)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate AI Image (gemini-nano-banana-2.1)", color = LunoraGold, fontWeight = FontWeight.Bold)
                        }

                        when (val imgState = imageGenState) {
                            is ImageGenUiState.Loading -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Synthesizing AI image with gemini-nano-banana-2.1 (may take 30-60s)...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LunoraTextSecondary
                                    )
                                }
                            }
                            is ImageGenUiState.Success -> {
                                Image(
                                    bitmap = imgState.bitmap.asImageBitmap(),
                                    contentDescription = imgState.prompt,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(2.dp, LunoraGold, RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            is ImageGenUiState.Error -> {
                                AiErrorNoticeCard(
                                    message = "Notice: ${imgState.message}",
                                    onBookCab = { lunoraViewModel.selectTab(LunoraTab.BOOKING) },
                                    onRetry = { aiViewModel.generateCustomCabImage(imagePromptInput) },
                                    onDismiss = { aiViewModel.dismissErrors() }
                                )
                            }
                            is ImageGenUiState.Idle -> {
                                Text(
                                    text = "Featured Pre-Generated Lunora AI Command Artwork:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = LunoraTextSecondary
                                )
                                Image(
                                    painter = painterResource(id = R.drawable.img_lunora_ai_command_banner_1793956405519),
                                    contentDescription = "Pre-generated Lunora AI Command Artwork",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiErrorNoticeCard(
    message: String,
    onBookCab: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    cardModifier: Modifier = Modifier,
    retryButtonTag: String? = null
) {
    val context = LocalContext.current
    val isBillingHold = remember(message) {
        GeminiAiViewModel.isBillingOrProjectUnavailableError(message)
    }

    Surface(
        color = Color(0xFFFEE2E2),
        shape = RoundedCornerShape(12.dp),
        modifier = cardModifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF991B1B)
            )
            if (isBillingHold) {
                OutlinedButton(
                    onClick = {
                        val billingIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://aistudio.google.com/billing")
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(billingIntent) }
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ai_open_billing_console_btn")
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Owner: Fix AI Billing Hold (aistudio.google.com/billing)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onBookCab,
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Book Cab in Main Tab",
                        fontSize = 12.sp,
                        color = LunoraGold,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                if (onRetry != null) {
                    OutlinedButton(
                        onClick = {
                            com.example.LunoraApplication.verifyAndReinitializeFirebaseConfig(context)
                            onRetry()
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .then(if (retryButtonTag != null) Modifier.testTag(retryButtonTag) else Modifier)
                    ) {
                        Text("Re-Init & Retry", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF991B1B))
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss error notice",
                        tint = Color(0xFF7F1D1D)
                    )
                }
            }
        }
    }
}
