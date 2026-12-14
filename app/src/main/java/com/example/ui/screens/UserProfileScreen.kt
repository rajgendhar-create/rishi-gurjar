package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.LunoraBg
import com.example.ui.theme.LunoraBorder
import com.example.ui.theme.LunoraEmerald
import com.example.ui.theme.LunoraEmeraldLight
import com.example.ui.theme.LunoraGold
import com.example.ui.theme.LunoraGoldDark
import com.example.ui.theme.LunoraGoldLight
import com.example.ui.theme.LunoraNavyDark
import com.example.ui.theme.LunoraNavyLight
import com.example.ui.theme.LunoraTextSecondary
import com.example.util.PhoneOtpAuthHelper
import com.example.util.authStateFlow
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * UI state model for [UserProfileScreen] storing passenger full name,
 * emergency contact details, phone authentication status, and Firestore sync state.
 */
data class UserProfileFormState(
    val fullName: String = "",
    val verifiedPhoneNumber: String = "",
    val isPhoneAuthenticated: Boolean = false,
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val emergencyContactRelation: String = "Family",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val savedCloudName: String = "",
    val savedCloudEmergencyName: String = "",
    val savedCloudEmergencyPhone: String = "",
    val savedCloudEmergencyRelation: String = ""
) {
    val hasValidInputs: Boolean
        get() = fullName.trim().length >= 2 &&
            emergencyContactName.trim().length >= 2 &&
            PhoneOtpAuthHelper.extractLast10Digits(emergencyContactPhone).length == 10

    val hasSavedEmergencyProfile: Boolean
        get() = savedCloudName.isNotBlank() &&
            savedCloudEmergencyName.isNotBlank() &&
            savedCloudEmergencyPhone.isNotBlank()
}

private val EMERGENCY_RELATIONS = listOf("Family", "Spouse", "Parent", "Sibling", "Friend")

/**
 * ViewModel-connected [UserProfileScreen] presented after successful phone authentication
 * or from the Profile tab so passengers can save their name and emergency contact details
 * directly to Cloud Firestore (`/users/{uid}`).
 */
@Composable
fun UserProfileScreen(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    onContinueToApp: () -> Unit,
    modifier: Modifier = Modifier,
    isPostAuthOnboarding: Boolean = true
) {
    val profile by viewModel.customerProfile.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }.collectAsStateWithLifecycle(
        initialValue = runCatching { Firebase.auth.currentUser }.getOrNull()
    )

    var fullNameDraft by remember(profile?.fullName, uiState.loginNameInput) {
        mutableStateOf(
            uiState.loginNameInput.ifBlank { profile?.fullName.orEmpty() }
                .let { if (it.startsWith("Customer ") || it == "Lunora Traveler") "" else it }
        )
    }

    LaunchedEffect(profile) {
        if (uiState.emergencyContactNameInput.isBlank() && !profile?.emergencyContactName.isNullOrBlank()) {
            viewModel.updateEmergencyContactNameInput(profile?.emergencyContactName.orEmpty())
        }
        if (uiState.emergencyContactPhoneInput.isBlank() && !profile?.emergencyContactPhone.isNullOrBlank()) {
            viewModel.updateEmergencyContactPhoneInput(profile?.emergencyContactPhone.orEmpty())
        }
        if (!profile?.emergencyContactRelation.isNullOrBlank()) {
            viewModel.updateEmergencyContactRelationInput(profile?.emergencyContactRelation.orEmpty())
        }
    }

    BackHandler {
        onContinueToApp()
    }

    val verifiedPhone = firebaseUser?.phoneNumber
        ?: uiState.verifiedPhoneNumber
        ?: profile?.mobileNumber?.let { PhoneOtpAuthHelper.formatE164PhoneNumber(it) ?: it }
        ?: ""

    val formState = UserProfileFormState(
        fullName = fullNameDraft,
        verifiedPhoneNumber = verifiedPhone,
        isPhoneAuthenticated = firebaseUser != null && (!firebaseUser?.phoneNumber.isNullOrBlank() || uiState.loginAuthMethod == "PHONE"),
        emergencyContactName = uiState.emergencyContactNameInput,
        emergencyContactPhone = uiState.emergencyContactPhoneInput,
        emergencyContactRelation = uiState.emergencyContactRelationInput.ifBlank { "Family" },
        isSaving = uiState.isProfileSaving,
        errorMessage = uiState.profileSaveError,
        successMessage = uiState.userProfileSavedSuccessMessage,
        savedCloudName = profile?.fullName.orEmpty(),
        savedCloudEmergencyName = profile?.emergencyContactName.orEmpty(),
        savedCloudEmergencyPhone = profile?.emergencyContactPhone.orEmpty(),
        savedCloudEmergencyRelation = profile?.emergencyContactRelation.orEmpty()
    )

    UserProfileScreen(
        state = formState,
        onFullNameChange = {
            fullNameDraft = it
            viewModel.updateLoginName(it)
        },
        onEmergencyNameChange = { viewModel.updateEmergencyContactNameInput(it) },
        onEmergencyPhoneChange = { viewModel.updateEmergencyContactPhoneInput(it) },
        onEmergencyRelationChange = { viewModel.updateEmergencyContactRelationInput(it) },
        onSaveClick = {
            viewModel.saveUserNameAndEmergencyContact(
                fullName = fullNameDraft,
                emergencyContactName = uiState.emergencyContactNameInput,
                emergencyContactPhone = uiState.emergencyContactPhoneInput,
                emergencyContactRelation = uiState.emergencyContactRelationInput
            ) {
                if (isPostAuthOnboarding) {
                    onContinueToApp()
                }
            }
        },
        onContinueOrBackClick = onContinueToApp,
        continueButtonLabel = if (isPostAuthOnboarding) "Skip for Now & Continue" else "Back to Profile",
        modifier = modifier
    )
}

/**
 * Stateless, test-friendly Composable that allows users to save their name and
 * emergency contact details to Cloud Firestore after successful phone authentication.
 */
@Composable
fun UserProfileScreen(
    state: UserProfileFormState,
    onFullNameChange: (String) -> Unit,
    onEmergencyNameChange: (String) -> Unit,
    onEmergencyPhoneChange: (String) -> Unit,
    onEmergencyRelationChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onContinueOrBackClick: (() -> Unit)? = null,
    continueButtonLabel: String = "Back",
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LunoraBg)
            .testTag("user_profile_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Header with Phone Verification Badge
            Surface(
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(LunoraNavyDark, LunoraNavyLight)
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (onContinueOrBackClick != null) {
                                IconButton(
                                    onClick = onContinueOrBackClick,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .testTag("user_profile_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Passenger Safety Profile",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Synced securely to Cloud Firestore",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LunoraGoldLight
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(LunoraGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.HealthAndSafety,
                                contentDescription = "Emergency Safety",
                                tint = LunoraGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Surface(
                        color = if (state.isPhoneAuthenticated) {
                            Color(0xFF064E3B).copy(alpha = 0.85f)
                        } else {
                            Color(0xFF78350F).copy(alpha = 0.9f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.isPhoneAuthenticated) LunoraEmerald else LunoraGold
                        ),
                        modifier = Modifier.testTag("user_profile_phone_status_badge")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isPhoneAuthenticated) Icons.Default.VerifiedUser else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (state.isPhoneAuthenticated) Color(0xFF6EE7B7) else LunoraGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (state.isPhoneAuthenticated) {
                                    "Phone Auth Verified • ${state.verifiedPhoneNumber.ifBlank { "SMS OTP Confirmed" }}"
                                } else if (state.verifiedPhoneNumber.isNotBlank()) {
                                    "Signed-in Account • ${state.verifiedPhoneNumber}"
                                } else {
                                    "Complete 6-digit SMS OTP verification before saving to Firestore"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Main Profile & Emergency Contact Form Card
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, LunoraBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "1. Passenger Identity",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )

                    OutlinedTextField(
                        value = state.fullName,
                        onValueChange = onFullNameChange,
                        enabled = !state.isSaving,
                        label = { Text("Your Full Name") },
                        placeholder = { Text("e.g. Aarav Sharma") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Full Name",
                                tint = LunoraNavyDark
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_profile_name_input")
                    )

                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LunoraBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContactPhone,
                                contentDescription = null,
                                tint = LunoraNavyLight,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Add a trusted emergency contact for intercity Indore ↔ Harda / Bhopal highway safety alerts and SOS escalation.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LunoraTextSecondary
                            )
                        }
                    }

                    Text(
                        text = "2. Emergency Contact Details",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = LunoraNavyDark
                    )

                    OutlinedTextField(
                        value = state.emergencyContactName,
                        onValueChange = onEmergencyNameChange,
                        enabled = !state.isSaving,
                        label = { Text("Emergency Contact Full Name") },
                        placeholder = { Text("e.g. Priya Sharma") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.HealthAndSafety,
                                contentDescription = "Emergency Contact Name",
                                tint = LunoraEmerald
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_profile_emergency_name_input")
                    )

                    OutlinedTextField(
                        value = state.emergencyContactPhone,
                        onValueChange = onEmergencyPhoneChange,
                        enabled = !state.isSaving,
                        label = { Text("Emergency Contact Mobile (10 Digits)") },
                        placeholder = { Text("e.g. 9826054321") },
                        leadingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Phone,
                                    contentDescription = "Emergency Contact Phone",
                                    tint = LunoraEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "+91",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = LunoraNavyDark,
                                    fontSize = 13.sp
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_profile_emergency_phone_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Relationship",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = LunoraTextSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EMERGENCY_RELATIONS.forEach { relation ->
                                val selected = state.emergencyContactRelation.equals(relation, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    enabled = !state.isSaving,
                                    onClick = { onEmergencyRelationChange(relation) },
                                    label = {
                                        Text(
                                            text = relation,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LunoraNavyDark,
                                        selectedLabelColor = LunoraGold
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("user_profile_relation_${relation.lowercase()}")
                                )
                            }
                        }
                    }

                    // Error Feedback Banner
                    AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFFFEE2E2),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_profile_error_banner")
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF991B1B),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // Success Confirmation Banner
                    AnimatedVisibility(visible = !state.successMessage.isNullOrBlank()) {
                        Surface(
                            color = LunoraEmeraldLight,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LunoraEmerald),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_profile_success_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = LunoraEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = state.successMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF065F46),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onSaveClick,
                        enabled = !state.isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraNavyDark),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("user_profile_save_button")
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = LunoraGold,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Saving to Cloud Firestore...",
                                color = LunoraGold,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = LunoraGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Save Name & Emergency Contact to Firestore",
                                color = LunoraGold,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    if (onContinueOrBackClick != null) {
                        OutlinedButton(
                            onClick = onContinueOrBackClick,
                            enabled = !state.isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("user_profile_continue_button")
                        ) {
                            Text(
                                text = continueButtonLabel,
                                color = LunoraNavyDark,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Live Firestore Snapshot Summary Card
            if (state.hasSavedEmergencyProfile) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.5.dp, LunoraEmerald.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("user_profile_saved_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = LunoraEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Saved on Cloud Firestore",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = LunoraNavyDark
                            )
                        }
                        Text(
                            text = "Passenger: ${state.savedCloudName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = LunoraNavyDark
                        )
                        Text(
                            text = "Emergency Contact: ${state.savedCloudEmergencyName} (${state.savedCloudEmergencyRelation.ifBlank { "Family" }})",
                            style = MaterialTheme.typography.bodySmall,
                            color = LunoraTextSecondary
                        )
                        Text(
                            text = "Emergency Mobile: +91 ${state.savedCloudEmergencyPhone}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraEmerald
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
