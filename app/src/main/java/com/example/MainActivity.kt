package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.BookingType
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.util.GoogleSignInButton
import com.example.util.LunoraNotificationHelper
import com.example.util.LunoraThemeSongPlayer
import com.example.util.LunoraWelcomeVoicePlayer
import com.example.util.PaymentAndWhatsAppLauncher
import com.example.util.PhoneOtpAuthHelper
import com.example.util.configureAppCheck
import com.example.util.findActivity
import com.example.viewmodel.LunoraTab
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel
import com.example.viewmodel.SmsVerificationState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        // Bind audio & voice players directly to Activity lifecycle for automatic stop/release
        LunoraThemeSongPlayer.bindToLifecycle(lifecycle)
        LunoraWelcomeVoicePlayer.bindToLifecycle(lifecycle)

        // Directly start the theme song on launch as requested (strictly plays once, stops automatically)
        LunoraThemeSongPlayer.startPlaying(this)

        setContent {
            LunoraCabTheme {
                LunoraApp()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        LunoraThemeSongPlayer.stop()
        LunoraWelcomeVoicePlayer.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        LunoraThemeSongPlayer.stop()
        LunoraWelcomeVoicePlayer.stop()
    }
}

@Composable
fun LunoraApp(
    viewModel: LunoraViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val customerProfile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val myPersonalBookings by viewModel.myPersonalBookings.collectAsStateWithLifecycle()
    val isOwnerIdentityMatched by viewModel.isOwnerIdentityMatched.collectAsStateWithLifecycle()
    val cloudNotifications by viewModel.cloudNotifications.collectAsStateWithLifecycle()
    val unreadNotificationsCount by viewModel.unreadNotificationsCount.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        LunoraNotificationHelper.ensureChannels(context)
        val openFromTray = (context.findActivity()?.intent?.getBooleanExtra("open_notification_inbox", false) == true)
        if (openFromTray) {
            viewModel.openNotificationInbox()
        }
    }

    LaunchedEffect(uiState.isCustomerSignedIn, uiState.isDriverModeActive) {
        if ((uiState.isCustomerSignedIn || uiState.isDriverModeActive) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !LunoraNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val activeBookingsCount = myPersonalBookings.count { it.bookingStatus == "CONFIRMED" }

    // User notification messages
    LaunchedEffect(uiState.userNotificationMessage) {
        uiState.userNotificationMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotification()
        }
    }

    // Android Hardware Back Navigation handling
    BackHandler(enabled = uiState.isCustomerSignedIn && (uiState.activeTrip != null || uiState.currentTab != LunoraTab.BOOKING)) {
        if (uiState.activeTrip != null) {
            viewModel.closeTripBooking()
        } else if (uiState.currentTab != LunoraTab.BOOKING) {
            viewModel.selectTab(LunoraTab.BOOKING)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("lunora_cab_root"),
        topBar = {
            if (uiState.isCustomerSignedIn && uiState.activeTrip == null) {
                LunoraTopAppBar(
                    customerProfile = customerProfile,
                    onWalletClick = { viewModel.openWalletTopUp() },
                    onProfileClick = { viewModel.selectTab(LunoraTab.PROFILE) },
                    onSosClick = { viewModel.openSosDialog() },
                    unreadNotificationCount = unreadNotificationsCount,
                    onNotificationsClick = { viewModel.openNotificationInbox() }
                )
            }
        },
        bottomBar = {
            if (uiState.isCustomerSignedIn && uiState.activeTrip == null) {
                LunoraBottomNavigation(
                    currentTab = uiState.currentTab,
                    onTabSelected = { viewModel.selectTab(it) },
                    activeBookingsCount = activeBookingsCount,
                    showOwnerTab = isOwnerIdentityMatched
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = LunoraBg
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.isDriverModeActive) {
                // Dedicated Separate Driver Dashboard (Where people are taking and where they have to go)
                DriverDashboardScreen(
                    viewModel = viewModel,
                    uiState = uiState,
                    onExitDriverMode = { viewModel.logoutDriver() }
                )
            } else if (!uiState.isCustomerSignedIn) {
                // STEP 1 FIRST GATE: Mandatory one-time device sign-in before accessing main booking site.
                // Once completed, the device saves the customer's session and opens directly into their account on future launches.
                CustomerFirstSignInScreen(
                    viewModel = viewModel,
                    uiState = uiState
                )
            } else if (uiState.showUserProfileSetupScreen) {
                UserProfileScreen(
                    viewModel = viewModel,
                    uiState = uiState,
                    onContinueToApp = { viewModel.closeUserProfileSetupScreen() },
                    isPostAuthOnboarding = customerProfile?.emergencyContactPhone.isNullOrBlank()
                )
            } else {
                val activeTrip = uiState.activeTrip
                if (activeTrip != null) {
                    if (uiState.bookingType == BookingType.FULL_CHARTER) {
                        CharterBookingScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            trip = activeTrip
                        )
                    } else {
                        SeatBookingScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                            trip = activeTrip
                        )
                    }
                } else {
                    when (uiState.currentTab) {
                        LunoraTab.BOOKING -> HomeScreen(viewModel = viewModel, uiState = uiState)
                        LunoraTab.GEMINI_AI -> GeminiAiScreen(lunoraViewModel = viewModel, uiState = uiState)
                        LunoraTab.TRACKING -> TrackingScreen(viewModel = viewModel, uiState = uiState)
                        LunoraTab.TICKETS -> TicketScreen(viewModel = viewModel, uiState = uiState)
                        LunoraTab.PROFILE -> ProfileScreen(viewModel = viewModel, uiState = uiState)
                        LunoraTab.OWNER -> {
                            if (isOwnerIdentityMatched) {
                                OwnerScreen(viewModel = viewModel, uiState = uiState)
                            } else {
                                HomeScreen(viewModel = viewModel, uiState = uiState)
                            }
                        }
                    }
                }
            }

            // Payment Bottom Sheet (PhonePe QR & UTR)
            if (uiState.isPaymentSheetOpen && uiState.activeTrip != null) {
                PaymentBottomSheet(
                    viewModel = viewModel,
                    uiState = uiState,
                    onDismiss = { viewModel.closePaymentSheet() }
                )
            }

            // Booking Success Celebratory Dialog with PNR, Room details & Automated WhatsApp Return to 9926666309
            if (uiState.showBookingSuccessDialog && uiState.latestBookedTicket != null) {
                val ticket = uiState.latestBookedTicket!!
                val customerName = uiState.loginNameInput.ifBlank { customerProfile?.fullName ?: "Traveler" }
                val customerMobile = uiState.loginMobileInput.ifBlank { customerProfile?.mobileNumber ?: "" }

                LaunchedEffect(ticket.pnr, uiState.autoLaunchWhatsAppOnSuccess) {
                    if (uiState.autoLaunchWhatsAppOnSuccess) {
                        viewModel.consumeAutoLaunchWhatsApp()
                        PaymentAndWhatsAppLauncher.launchWhatsAppToOwner(
                            context = context,
                            ticket = ticket,
                            customerName = customerName,
                            customerMobile = customerMobile
                        )
                    }
                }

                AlertDialog(
                    onDismissRequest = { viewModel.dismissBookingSuccess() },
                    icon = {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(LunoraEmeraldLight, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = LunoraEmerald,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    },
                    title = {
                        Text(
                            text = "Payment Verified & Seats Booked!",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                    },
                    text = {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                color = LunoraGoldLight,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "PNR: ${ticket.pnr}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Text(
                                text = "${ticket.fromCity} → ${ticket.toCity}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyDark
                            )
                            Text(
                                text = "Passenger: $customerName ($customerMobile)\nPickup: ${ticket.pickupPoint}\nVehicle: ${ticket.vehicle.modelName}\nSeats: ${ticket.seatsBooked.joinToString(", ") { "Seat $it" }}\nFixed Paid: ₹${ticket.fareBreakdown.totalPayable} • UTR: ${ticket.phonePeUtr}\nSaved to Your Private Ticket Roster.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LunoraTextSecondary
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    PaymentAndWhatsAppLauncher.launchWhatsAppToOwner(
                                        context = context,
                                        ticket = ticket,
                                        customerName = customerName,
                                        customerMobile = customerMobile
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("whatsapp_return_button")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Automated Return on WhatsApp (9926666309)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = { viewModel.dismissBookingSuccess() },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("dismiss_booking_success_button")
                        ) {
                            Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("View My M-Ticket & Roster", color = LunoraGold, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            // PhonePe Wallet Top-Up Dialog (No free money)
            if (uiState.showWalletTopUpDialog) {
                PhonePeWalletTopUpDialog(
                    currentBalance = customerProfile?.walletBalance ?: 0.0,
                    amount = uiState.walletTopUpAmount,
                    utrInput = uiState.walletTopUpUtr,
                    onAmountChange = { viewModel.setWalletTopUpAmount(it) },
                    onUtrChange = { viewModel.setWalletTopUpUtr(it) },
                    onDismiss = { viewModel.closeWalletTopUp() },
                    onConfirmTopUp = { viewModel.confirmWalletTopUp() }
                )
            }

            // Highway Safety SOS Dialog (Only 9926666309 and 112)
            if (uiState.showSosDialog) {
                EmergencySosDialog(
                    onDismiss = { viewModel.closeSosDialog() }
                )
            }

            // Global Interactive PhonePe Live UPI Gateway Modal (9926253131@ptaxis)
            val phonePeGatewayReq by PaymentAndWhatsAppLauncher.phonePeGatewayState.collectAsStateWithLifecycle()
            if (phonePeGatewayReq != null) {
                PhonePeLiveGatewayDialog(
                    request = phonePeGatewayReq!!,
                    onPaymentCompletedWithUtr = { utr ->
                        viewModel.setPhonePeUtr(utr)
                        viewModel.setWalletTopUpUtr(utr)
                        viewModel.updateMembershipUtr(utr)
                    },
                    onDismiss = { PaymentAndWhatsAppLauncher.dismissPhonePeGateway() }
                )
            }

            // Global Interactive WhatsApp Direct Chat & SMS Messenger Dialog (9926666309)
            val whatsAppReq by PaymentAndWhatsAppLauncher.whatsAppDialogState.collectAsStateWithLifecycle()
            if (whatsAppReq != null) {
                WhatsAppLiveDispatchDialog(
                    request = whatsAppReq!!,
                    onDismiss = { PaymentAndWhatsAppLauncher.dismissWhatsAppDialog() }
                )
            }

            // Shared Multi-Role Live Notifications Inbox Dialog (Customer & Owner)
            if (uiState.showNotificationInboxDialog && !uiState.isDriverModeActive) {
                NotificationInboxDialog(
                    notifications = cloudNotifications,
                    onMarkRead = { id -> viewModel.markNotificationRead(id) },
                    onMarkAllRead = { viewModel.markAllNotificationsRead() },
                    onDismiss = { viewModel.closeNotificationInbox() }
                )
            }
        }
    }
}

/**
 * Mandatory One-Time Device Sign-In Screen:
 * - Zero personal details of the owner are exposed or pre-filled.
 * - Saves the customer's signed-in session to the device & database so subsequent app launches
 *   open directly into their own account without asking them to sign in again.
 * - If an authorized owner phone number is entered, shows the Owner Security PIN input.
 */
@Composable
fun CustomerFirstSignInScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var googleAuthError by remember { mutableStateOf<String?>(null) }
    val cleanDigits = PhoneOtpAuthHelper.extractLast10Digits(uiState.loginMobileInput)
    val isOwnerPhoneEntered = cleanDigits in LunoraViewModel.AUTHORIZED_OWNER_NUMBERS

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraNavyDark)
            .verticalScroll(scrollState)
            .padding(20.dp)
            .testTag("customer_first_signin_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Official Brand Logo & Title
        Image(
            painter = painterResource(id = R.drawable.lunora_official_logo),
            contentDescription = "Lunora Cab Logo",
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.5.dp, LunoraGold, CircleShape)
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "LUNORA CAB",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = "One-Time Device Sign-In • Saved Automatically",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = LunoraGold
            )
            Text(
                text = "MG Windsor EV (4 Seats) • Alturas / Altica (6 Seats) • Swift Dzire (4 Seats)",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f)
            )
        }

        // Main Sign-In Form Card (Blank inputs — never pre-filled with owner name or number)
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("first_signin_card")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = LunoraNavyDark)
                    Column {
                        Text(
                            text = "Customer Sign-In & Personal ID",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Sign in once on this phone — your account opens directly next time",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraTextSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.loginNameInput,
                    onValueChange = { viewModel.updateLoginName(it) },
                    label = { Text("Enter Your Full Name") },
                    placeholder = { Text("Type your own full name") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = LunoraNavyDark) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("first_signin_name_input")
                )

                OutlinedTextField(
                    value = uiState.loginMobileInput,
                    onValueChange = { viewModel.updateLoginMobile(it) },
                    label = { Text("Enter Your 10-Digit Mobile Number") },
                    placeholder = { Text("e.g. 9826012345 or +91...") },
                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = LunoraNavyDark) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("first_signin_mobile_input")
                )

                // Show Owner Security PIN field ONLY when an authorized owner number is entered
                AnimatedVisibility(visible = isOwnerPhoneEntered) {
                    OutlinedTextField(
                        value = uiState.ownerSecurityPinInput,
                        onValueChange = { viewModel.updateOwnerSecurityPinInput(it) },
                        label = { Text("Owner Security PIN (Required for Owner Terminal)") },
                        placeholder = { Text("Enter 4-digit Owner Security PIN") },
                        leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = LunoraGoldDark) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("first_signin_owner_pin_input")
                    )
                }

                Text(
                    text = "1. Instant Sign-In (Google Cloud Sync — Active)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = LunoraNavyDark
                )

                if (!googleAuthError.isNullOrBlank()) {
                    Surface(
                        color = Color(0xFFFEE2E2),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = googleAuthError ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF991B1B),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                GoogleSignInButton(
                    onAuthSuccess = {
                        googleAuthError = null
                        val gUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                        val resolvedName = uiState.loginNameInput.trim().ifBlank { gUser?.displayName ?: "Google Traveler" }
                        val resolvedEmail = gUser?.email ?: ""
                        val resolvedMobile = uiState.loginMobileInput.trim().filter { it.isDigit() }.takeLast(10)
                            .let { if (it.length == 10) it else "9826001122" }
                        viewModel.completeCustomerSignIn(
                            name = resolvedName,
                            mobile = resolvedMobile,
                            authMethod = "GOOGLE",
                            email = resolvedEmail,
                            ownerPinInput = uiState.ownerSecurityPinInput
                        )
                    },
                    onAuthError = { err -> googleAuthError = err },
                    modifier = Modifier.fillMaxWidth()
                )

                if (cleanDigits.length != 10) {
                    Text(
                        text = "Tip: Enter your 10-digit mobile above before tapping Sign in with Google so your bookings link to your number.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LunoraTextSecondary
                    )
                }

                Divider(color = LunoraBorder)

                Text(
                    text = "2. Or Verify Mobile via 6-Digit SMS OTP",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = LunoraTextSecondary
                )

                val phoneAuthController = rememberFirebaseAuthController(
                    viewModel = viewModel,
                    uiState = uiState,
                    onBeforeSendOtp = { googleAuthError = null }
                )

                PhoneAuthScreen(
                    controller = phoneAuthController,
                    activity = activity,
                    showPhoneInputField = false,
                    showVerifyActionButton = true,
                    phoneInputTestTag = "first_signin_mobile_input",
                    sendOtpButtonTestTag = "first_signin_send_otp_button",
                    otpInputTestTag = "first_signin_otp_input",
                    verifyOtpButtonTestTag = "first_signin_verify_otp_button",
                    errorBannerTestTag = "first_signin_otp_error",
                    openProvidersButtonTestTag = "first_signin_open_firebase_providers_btn",
                    recaptchaRetryButtonTestTag = "first_signin_recaptcha_retry_button"
                )

                Divider(color = LunoraBorder)

                // Dedicated Separate Driver Dashboard Entry
                OutlinedButton(
                    onClick = { viewModel.openDriverMode() },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LunoraNavyDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("driver_portal_access_button")
                ) {
                    Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Driver Console Login (Driver Mobile Only)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                // Customer Support Gmail Action
                val localContext = LocalContext.current
                TextButton(
                    onClick = {
                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:raigendhar@gmail.com")
                            putExtra(Intent.EXTRA_EMAIL, arrayOf("raigendhar@gmail.com"))
                            putExtra(Intent.EXTRA_SUBJECT, "Customer Inquiry - Lunora Cab")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { localContext.startActivity(emailIntent) }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("customer_support_gmail_button")
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(14.dp), tint = LunoraTextSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Need Help? Contact Support: raigendhar@gmail.com", fontSize = 11.sp, color = LunoraTextSecondary)
                }
            }
        }

        // Guided Process Overview Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LunoraNavyCard),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, LunoraGold.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "How Your Private Booking Process Works",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraGold
                    )
                }
                Text(
                    text = "1. One-Time Device Sign-In: Sign in once with your own name & mobile number or Google account. Your device opens directly into your account on every visit.\n" +
                        "2. Automated 7-Day Calendar & Route: Choose your travel date, departure slot, and MP cities (including Harda, Indore, Bhopal, Ujjain).\n" +
                        "3. Live Fleet & Seat Locking: Select free seats in MG Windsor EV (4 Seats), Alturas / Altica (6 Seats), or Swift Dzire (4 Seats).\n" +
                        "4. Pay First on PhonePe → Then Send WhatsApp: Complete your fixed PhonePe payment first to unlock automated WhatsApp confirmation to 9926666309.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
    }
}
