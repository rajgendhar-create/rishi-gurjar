package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.LunoraSampleData
import com.example.model.MembershipTier
import com.example.ui.components.LunoraQrCodeView
import com.example.ui.theme.*
import com.example.util.GoogleSignInButton
import com.example.util.PhoneOtpAuthHelper
import com.example.util.authStateFlow
import com.example.util.findActivity
import com.example.util.signOutFromGoogle
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel
import com.example.viewmodel.SmsVerificationState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val profile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }.collectAsStateWithLifecycle(initialValue = runCatching { Firebase.auth.currentUser }.getOrNull())
    val isOwnerIdentityMatched by viewModel.isOwnerIdentityMatched.collectAsStateWithLifecycle()
    val hasCrown = profile?.hasCrown == true || isOwnerIdentityMatched
    val currentMembership = if (isOwnerIdentityMatched) "LIFETIME" else (profile?.membershipType ?: "NONE")
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var googleCloudAuthError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Google Cloud Sign-In & Firestore Database Sync Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, LunoraGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_google_cloud_card")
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = LunoraEmerald)
                            Column {
                                Text(
                                    text = "Firebase Cloud Database & Google Auth",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark
                                )
                                Text(
                                    text = if (firebaseUser != null) "Signed in: ${firebaseUser?.email ?: firebaseUser?.uid}" else "Sign in with Google for Cloud Sync & Owner Authority",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraTextSecondary
                                )
                            }
                        }
                    }

                    if (firebaseUser == null) {
                        if (!googleCloudAuthError.isNullOrBlank()) {
                            Surface(
                                color = Color(0xFFFEE2E2),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = googleCloudAuthError ?: "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF991B1B),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        GoogleSignInButton(
                            onAuthSuccess = {
                                googleCloudAuthError = null
                                val gUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                                if (gUser != null) {
                                    viewModel.saveTravelerIdentity(
                                        name = gUser.displayName ?: (profile?.fullName ?: uiState.loginNameInput.ifBlank { "Google Traveler" }),
                                        mobile = profile?.mobileNumber ?: uiState.loginMobileInput.ifBlank { "9826001122" },
                                        authMethod = "GOOGLE",
                                        email = gUser.email ?: ""
                                    )
                                }
                            },
                            onAuthError = { err -> googleCloudAuthError = err },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        val credentialManager = remember(context) { androidx.credentials.CredentialManager.create(context) }
                        OutlinedButton(
                            onClick = {
                                signOutFromGoogle(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onSignOutComplete = {},
                                    scope = coroutineScope
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("google_sign_out_button")
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sign Out of Google Cloud (${firebaseUser?.email ?: "Connected"})", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Customer Digital Identity Card with King's Crown
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = if (hasCrown) Color(0xFF1E1B4B) else LunoraNavyDark),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth().testTag("customer_id_card")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Avatar Box with King's Crown on Photo
                    Box(
                        modifier = Modifier.size(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // The King's Crown sitting on top of the avatar
                        if (hasCrown) {
                            Text(
                                text = "👑",
                                fontSize = 34.sp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = (-14).dp)
                            )
                        }

                        // Avatar Circle
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(if (hasCrown) Color(0xFF6B21A8) else LunoraNavyCard)
                                .border(
                                    width = if (hasCrown) 3.dp else 1.5.dp,
                                    color = if (hasCrown) LunoraGold else LunoraBorder,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Customer Photo",
                                tint = if (hasCrown) LunoraGold else Color.White,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = profile?.fullName ?: uiState.loginNameInput.ifBlank { "Traveler" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )

                    Text(
                        text = "Customer ID: ${profile?.mobileNumber ?: uiState.loginMobileInput.ifBlank { "Not Set" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = LunoraGoldLight
                    )

                    val verifiedPhone = firebaseUser?.phoneNumber ?: uiState.verifiedPhoneNumber
                    Surface(
                        color = if (!verifiedPhone.isNullOrBlank()) Color(0xFF064E3B) else Color(0xFF7C2D12),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (!verifiedPhone.isNullOrBlank()) "✓ SMS OTP Verified ($verifiedPhone)" else "Mobile SMS Verification Pending — Tap SMS OTP Login",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (!verifiedPhone.isNullOrBlank()) Color(0xFFA7F3D0) else Color(0xFFFED7AA),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    val savedEmail = profile?.email?.ifBlank { firebaseUser?.email ?: uiState.loginEmailInput } ?: (firebaseUser?.email ?: uiState.loginEmailInput)
                    if (!savedEmail.isNullOrBlank()) {
                        Text(
                            text = savedEmail,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    if (!profile?.liveAddress.isNullOrBlank()) {
                        Text(
                            text = "📍 ${profile?.liveAddress}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LunoraGoldLight.copy(alpha = 0.9f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Crown Status Badge
                    Surface(
                        color = if (hasCrown) Color(0xFF581C87) else LunoraNavyCard,
                        shape = RoundedCornerShape(20.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (hasCrown) LunoraGold else LunoraBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasCrown) {
                                Text("👑 ", fontSize = 14.sp)
                                Text(
                                    text = if (currentMembership == "YEARLY") "VIP Member (10% Discount)" else "Royal Lifetime Member (18% Discount)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraGold
                                )
                            } else {
                                Text(
                                    text = "Standard Customer (No Crown)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LunoraTextMuted
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Quick Stats: Wallet & Operator Helpline
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("PHONEPE WALLET", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                            Text("₹${profile?.walletBalance?.toInt() ?: 0}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LunoraGold)
                        }

                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(LunoraBorder))

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("LUNORA HELPLINE", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = LunoraTextMuted)
                            Text(LunoraSampleData.OFFICIAL_PHONE_NUMBER, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Emergency Contact Status Pill
                    val savedEmergencyName = profile?.emergencyContactName.orEmpty()
                    val savedEmergencyPhone = profile?.emergencyContactPhone.orEmpty()
                    Surface(
                        color = if (savedEmergencyPhone.isNotBlank()) Color(0xFF064E3B).copy(alpha = 0.65f) else Color(0xFF78350F).copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (savedEmergencyPhone.isNotBlank()) LunoraEmerald else LunoraGold.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.HealthAndSafety,
                                contentDescription = null,
                                tint = if (savedEmergencyPhone.isNotBlank()) Color(0xFF6EE7B7) else LunoraGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (savedEmergencyPhone.isNotBlank()) {
                                    "Emergency Contact: $savedEmergencyName (+91 $savedEmergencyPhone)"
                                } else {
                                    "Emergency Contact Not Added — Tap Below to Save"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = { viewModel.openUserProfileSetupScreen() },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_user_profile_screen_btn")
                    ) {
                        Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Name & Emergency Contact (Firestore)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = { showEditProfileDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("edit_profile_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = LunoraNavyDark, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Display Name & Contact Details", color = LunoraNavyDark, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.openLoginDialog() },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LunoraGold),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("switch_account_btn")
                        ) {
                            Icon(Icons.Default.PhoneIphone, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("OTP Login", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        OutlinedButton(
                            onClick = { viewModel.signOutCustomer() },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("profile_sign_out_customer_btn")
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sign Out ID", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        // Membership Plans Section
        item {
            Text("Choose Your Membership", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
            Text("Pay via PhonePe to 9926666309 to unlock the King's Crown 👑 & permanent seat discounts.", style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)
        }

        // 1. Yearly Membership Card
        item {
            MembershipCard(
                tier = MembershipTier.YEARLY,
                isCurrent = currentMembership == "YEARLY",
                onBuyClick = { viewModel.openMembershipDialog(MembershipTier.YEARLY) }
            )
        }

        // 2. Lifetime Membership Card
        item {
            MembershipCard(
                tier = MembershipTier.LIFETIME,
                isCurrent = currentMembership == "LIFETIME",
                onBuyClick = { viewModel.openMembershipDialog(MembershipTier.LIFETIME) }
            )
        }

        // Official Operator Info Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.lunora_official_logo),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Official Lunora Cab Contact", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                            Text("Only Verified Phone & UPI Across MP", style = MaterialTheme.typography.labelSmall, color = LunoraTextSecondary)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("• Direct Phone / WhatsApp: ${LunoraSampleData.OFFICIAL_PHONE_NUMBER}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = LunoraNavyDark)
                    Text("• Official Support Gmail: raigendhar@gmail.com", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF2563EB))
                    Text("• PhonePe UPI ID: ${LunoraSampleData.OFFICIAL_UPI_ID}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B21A8))
                    Text("• Fleet: MG Windsor EV, Maruti Suzuki Ertiga (6-Seater), Swift Dzire", style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val emailIntent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                                    data = android.net.Uri.parse("mailto:raigendhar@gmail.com")
                                    putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf("raigendhar@gmail.com"))
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Customer Inquiry - Lunora Cab")
                                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                runCatching { context.startActivity(emailIntent) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Email Support", fontSize = 11.sp)
                        }

                        Button(
                            onClick = { viewModel.openDriverMode() },
                            colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Badge, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Driver Portal", color = LunoraGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Purchase Membership Modal Dialog
    if (uiState.showMembershipDialog) {
        val tier = uiState.membershipTierToBuy
        AlertDialog(
            onDismissRequest = { viewModel.closeMembershipDialog() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("👑", fontSize = 22.sp)
                    Text("Activate ${tier.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tier.description, style = MaterialTheme.typography.bodySmall, color = LunoraNavyDark)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3E8FF)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("PHONEPE PAYMENT TO 9926666309", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF6B21A8))
                            Text("Amount: ₹${tier.price}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF581C87))
                            Text("UPI ID: ${LunoraSampleData.OFFICIAL_UPI_ID}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF6B21A8))
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LunoraQrCodeView(
                            data = "upi://pay?pa=${LunoraSampleData.OFFICIAL_UPI_ID}&pn=LunoraCab&am=${tier.price}&cu=INR",
                            sizeDp = 140
                        )
                    }

                    Text("Enter PhonePe 12-Digit Transaction UTR:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = uiState.membershipUtrInput,
                        onValueChange = { viewModel.updateMembershipUtr(it) },
                        placeholder = { Text("e.g. 431092817263") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("membership_utr_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmMembershipPurchase() },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    modifier = Modifier.testTag("confirm_membership_purchase_btn")
                ) {
                    Text("Verify UTR & Award Crown 👑", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeMembershipDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Verify Mobile Number with Real 6-Digit Firebase SMS OTP Dialog
    if (uiState.isLoginDialogOpen) {
        val dialogActivity = remember(context) { context.findActivity() }
        val phoneAuthController = com.example.ui.components.rememberFirebaseAuthController(
            viewModel = viewModel,
            uiState = uiState
        )
        AlertDialog(
            onDismissRequest = { if (!uiState.isOtpSending && !uiState.isOtpVerifying) viewModel.closeLoginDialog() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = LunoraGold)
                    Text("Verify Mobile via SMS OTP", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Verify your mobile number via a genuine 6-digit Firebase SMS OTP (with Play Integrity & reCAPTCHA verification).",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraTextSecondary
                    )

                    com.example.ui.components.PhoneAuthScreen(
                        controller = phoneAuthController,
                        activity = dialogActivity,
                        showPhoneInputField = true,
                        showVerifyActionButton = false,
                        phoneInputTestTag = "login_mobile_input",
                        sendOtpButtonTestTag = "send_otp_btn",
                        otpInputTestTag = "login_otp_input",
                        verifyOtpButtonTestTag = "verify_otp_btn",
                        errorBannerTestTag = "profile_otp_error_banner",
                        openProvidersButtonTestTag = "profile_otp_open_firebase_providers_btn",
                        recaptchaRetryButtonTestTag = "profile_otp_recaptcha_retry_btn"
                    )
                }
            },
            confirmButton = {
                if (uiState.isOtpSent) {
                    Button(
                        enabled = phoneAuthController.state.isValidSixDigitCode && !uiState.isOtpVerifying,
                        onClick = { phoneAuthController.verifySixDigitCode() },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                        modifier = Modifier.testTag("verify_otp_btn")
                    ) {
                        if (uiState.isOtpVerifying) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LunoraGold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verifying...", color = LunoraGold, fontWeight = FontWeight.Bold)
                        } else {
                            Text("Verify SMS OTP", color = LunoraGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !uiState.isOtpSending && !uiState.isOtpVerifying,
                    onClick = { viewModel.closeLoginDialog() }
                ) {
                    Text("Close")
                }
            }
        )
    }

    // Edit Display Name & Contact Details Dialog (Synchronizes with Firebase Auth & Cloud Firestore)
    if (showEditProfileDialog) {
        var editName by remember(profile, uiState.loginNameInput) {
            mutableStateOf(profile?.fullName ?: uiState.loginNameInput)
        }
        var editMobile by remember(profile, uiState.loginMobileInput) {
            mutableStateOf(profile?.mobileNumber ?: uiState.loginMobileInput)
        }
        var editEmail by remember(profile, firebaseUser, uiState.loginEmailInput) {
            mutableStateOf(profile?.email?.ifBlank { firebaseUser?.email ?: uiState.loginEmailInput } ?: "")
        }
        var editAddress by remember(profile) {
            mutableStateOf(profile?.liveAddress ?: "")
        }

        AlertDialog(
            onDismissRequest = { if (!uiState.isProfileSaving) showEditProfileDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.ManageAccounts, contentDescription = null, tint = LunoraNavyDark)
                    Text("Edit Profile & Contact Details", fontWeight = FontWeight.ExtraBold)
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Updates sync automatically with your Firebase Auth profile and Cloud Firestore customer record.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LunoraTextSecondary
                    )
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Display Name") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = LunoraNavyDark) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_edit_name_input")
                    )
                    OutlinedTextField(
                        value = editMobile,
                        onValueChange = { editMobile = it },
                        label = { Text("Contact Mobile Number (10 Digits)") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = LunoraNavyDark) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_edit_mobile_input")
                    )
                    OutlinedTextField(
                        value = editEmail,
                        onValueChange = { editEmail = it },
                        label = { Text("Contact Email Address") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = LunoraNavyDark) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_edit_email_input")
                    )
                    OutlinedTextField(
                        value = editAddress,
                        onValueChange = { editAddress = it },
                        label = { Text("Preferred City / Pickup Address") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = LunoraNavyDark) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("profile_edit_address_input")
                    )

                    if (!uiState.profileSaveError.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFFFEE2E2),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.profileSaveError ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF991B1B),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !uiState.isProfileSaving,
                    onClick = {
                        viewModel.updateCustomerProfileDetails(
                            displayName = editName,
                            mobileNumber = editMobile,
                            email = editEmail,
                            pickupAddress = editAddress
                        ) { ok ->
                            if (ok) {
                                showEditProfileDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    modifier = Modifier.testTag("profile_save_changes_btn")
                ) {
                    if (uiState.isProfileSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LunoraGold)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Syncing...", color = LunoraGold, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = LunoraGold, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save & Sync Cloud", color = LunoraGold, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !uiState.isProfileSaving,
                    onClick = { showEditProfileDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun MembershipCard(
    tier: MembershipTier,
    isCurrent: Boolean,
    onBuyClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = if (isCurrent) Color(0xFFFAF5FF) else Color.White),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isCurrent) 2.dp else 1.dp,
            color = if (isCurrent) Color(0xFF6B21A8) else LunoraBorder
        ),
        modifier = Modifier.fillMaxWidth().testTag("membership_card_${tier.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("👑", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(tier.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = LunoraNavyDark)
                        Text(
                            text = if (tier.id == "YEARLY") "10% Discount on Every Seat Booking" else "15% to 20% Off in Every Seat Booking",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraEmerald
                        )
                    }
                }

                Surface(
                    color = Color(0xFFF3E8FF),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "₹${tier.price}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF6B21A8),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(tier.description, style = MaterialTheme.typography.bodySmall, color = LunoraTextSecondary)

            Spacer(modifier = Modifier.height(12.dp))

            if (isCurrent) {
                Surface(
                    color = Color(0xFFE9D5FF),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF6B21A8), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Active Membership • King's Crown Active 👑", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color(0xFF581C87))
                    }
                }
            } else {
                Button(
                    onClick = onBuyClick,
                    colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("upgrade_${tier.id}_btn")
                ) {
                    Text("Pay ₹${tier.price} on PhonePe to Activate 👑", color = LunoraGold, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
