package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LunoraBorder
import com.example.ui.theme.LunoraEmerald
import com.example.ui.theme.LunoraGold
import com.example.ui.theme.LunoraGoldDark
import com.example.ui.theme.LunoraNavyDark
import com.example.ui.theme.LunoraNavyLight
import com.example.ui.theme.LunoraTextSecondary
import com.example.util.PhoneOtpAuthHelper
import com.example.viewmodel.LunoraUiState
import com.example.viewmodel.LunoraViewModel
import com.example.viewmodel.SmsVerificationState

/**
 * Immutable snapshot of the 6-digit Firebase Phone Authentication UI state.
 */
data class PhoneAuthUiState(
    val phoneNumberInput: String = "",
    val otpCodeInput: String = "",
    val verificationId: String? = null,
    val isOtpSent: Boolean = false,
    val isOtpSending: Boolean = false,
    val isOtpVerifying: Boolean = false,
    val isInitializingRecaptcha: Boolean = false,
    val usedRecaptchaFallback: Boolean = false,
    val autoRetrievalTimedOut: Boolean = false,
    val errorMessage: String? = null,
    val canRetryWithRecaptcha: Boolean = false,
    val isPhoneProviderDisabled: Boolean = false
) {
    val isLoading: Boolean
        get() = isOtpSending || isOtpVerifying

    val formattedE164Phone: String?
        get() = PhoneOtpAuthHelper.formatE164PhoneNumber(phoneNumberInput)

    val isValidSixDigitCode: Boolean
        get() = PhoneOtpAuthHelper.isValidSixDigitOtp(otpCodeInput)

    val loadingStatusText: String
        get() = when {
            isOtpVerifying -> "Verifying 6-Digit SMS Code with Firebase Auth..."
            isInitializingRecaptcha -> "Initializing reCAPTCHA Verifier & Sending 6-Digit SMS..."
            isOtpSending -> "Sending 6-Digit SMS OTP to ${formattedE164Phone ?: phoneNumberInput}..."
            else -> ""
        }
}

/**
 * Controller that coordinates the 6-digit Firebase Phone Authentication flow,
 * including E.164 phone normalization, Play Integrity + automatic reCAPTCHA fallback,
 * 6-digit SMS code sanitization/verification, and loading state management.
 */
@Stable
class FirebaseAuthController(
    initialState: PhoneAuthUiState = PhoneAuthUiState(),
    private val onUpdatePhone: ((String) -> Unit)? = null,
    private val onUpdateOtp: ((String) -> Unit)? = null,
    private val onSendCode: ((Activity?, Boolean, Boolean) -> Unit)? = null,
    private val onVerifyCode: (() -> Unit)? = null,
    private val onResetFlow: (() -> Unit)? = null
) {
    var state by mutableStateOf(initialState)
        internal set

    fun updatePhoneNumber(input: String) {
        val cleaned = input.filter { it.isDigit() || it == '+' || it == ' ' }.take(16)
        state = state.copy(
            phoneNumberInput = cleaned,
            errorMessage = null
        )
        onUpdatePhone?.invoke(cleaned)
    }

    fun updateOtpCode(input: String) {
        val sixDigits = input.filter { it.isDigit() }.take(6)
        state = state.copy(
            otpCodeInput = sixDigits,
            errorMessage = null
        )
        onUpdateOtp?.invoke(sixDigits)
    }

    fun sendVerificationCode(
        activity: Activity?,
        forceResend: Boolean = false,
        useRecaptchaFallback: Boolean = false
    ) {
        val e164 = PhoneOtpAuthHelper.formatE164PhoneNumber(state.phoneNumberInput)
        if (e164 == null) {
            state = state.copy(
                errorMessage = "Please enter a valid 10-digit Indian mobile number (+91) to receive the 6-digit SMS OTP.",
                isOtpSending = false,
                isOtpVerifying = false
            )
            return
        }
        state = state.copy(
            isOtpSending = true,
            isInitializingRecaptcha = true,
            errorMessage = null
        )
        onSendCode?.invoke(activity, forceResend, useRecaptchaFallback)
    }

    fun verifySixDigitCode() {
        val cleanOtp = state.otpCodeInput.trim()
        if (!PhoneOtpAuthHelper.isValidSixDigitOtp(cleanOtp)) {
            state = state.copy(
                errorMessage = "Please enter the exact 6-digit OTP received via SMS.",
                isOtpVerifying = false
            )
            return
        }
        state = state.copy(
            isOtpVerifying = true,
            errorMessage = null
        )
        onVerifyCode?.invoke()
    }

    fun resetPhoneVerificationFlow() {
        state = state.copy(
            otpCodeInput = "",
            verificationId = null,
            isOtpSent = false,
            isOtpSending = false,
            isOtpVerifying = false,
            isInitializingRecaptcha = false,
            errorMessage = null,
            canRetryWithRecaptcha = false
        )
        onResetFlow?.invoke()
    }
}

/**
 * Binds [LunoraViewModel] and [LunoraUiState] to a reactive [FirebaseAuthController]
 * for use inside [PhoneAuthScreen].
 */
@Composable
fun rememberFirebaseAuthController(
    viewModel: LunoraViewModel,
    uiState: LunoraUiState,
    onBeforeSendOtp: (() -> Unit)? = null
): FirebaseAuthController {
    val sentState = uiState.smsVerificationState as? SmsVerificationState.CodeSent
    val isInitRecaptcha = uiState.smsVerificationState is SmsVerificationState.InitializingRecaptcha

    val mappedState = PhoneAuthUiState(
        phoneNumberInput = uiState.loginMobileInput,
        otpCodeInput = uiState.loginOtpInput,
        verificationId = uiState.otpVerificationId,
        isOtpSent = uiState.isOtpSent,
        isOtpSending = uiState.isOtpSending,
        isOtpVerifying = uiState.isOtpVerifying,
        isInitializingRecaptcha = isInitRecaptcha,
        usedRecaptchaFallback = sentState?.usedRecaptchaFallback == true,
        autoRetrievalTimedOut = sentState?.autoRetrievalTimedOut == true,
        errorMessage = uiState.otpErrorMessage,
        canRetryWithRecaptcha = uiState.canRetryOtpWithRecaptcha,
        isPhoneProviderDisabled = uiState.isPhoneProviderDisabled
    )

    val controller = remember(viewModel) {
        FirebaseAuthController(
            initialState = mappedState,
            onUpdatePhone = { viewModel.updateLoginMobile(it) },
            onUpdateOtp = { viewModel.updateLoginOtp(it) },
            onSendCode = { activity, forceResend, useRecaptchaFallback ->
                onBeforeSendOtp?.invoke()
                viewModel.requestOtp(
                    activity = activity,
                    forceResend = forceResend,
                    useRecaptchaFallback = useRecaptchaFallback
                )
            },
            onVerifyCode = { viewModel.verifyLoginOtp() },
            onResetFlow = { viewModel.resetOtpVerificationFlow() }
        )
    }
    controller.state = mappedState
    return controller
}

/**
 * Reusable Composable that uses [FirebaseAuthController] to display:
 * 1. The phone number input field (with +91 E.164 normalization badge)
 * 2. The 6-digit SMS OTP code verification input (visual 6-digit boxes + numeric field)
 * 3. Loading indicators during Play Integrity / reCAPTCHA initialization & 6-digit verification
 * 4. Automatic & manual reCAPTCHA verifier fallback actions.
 */
@Composable
fun PhoneAuthScreen(
    controller: FirebaseAuthController,
    activity: Activity?,
    modifier: Modifier = Modifier,
    showPhoneInputField: Boolean = true,
    showVerifyActionButton: Boolean = true,
    phoneInputTestTag: String = "first_signin_mobile_input",
    sendOtpButtonTestTag: String = "first_signin_send_otp_button",
    otpInputTestTag: String = "first_signin_otp_input",
    verifyOtpButtonTestTag: String = "first_signin_verify_otp_button",
    errorBannerTestTag: String = "first_signin_otp_error",
    openProvidersButtonTestTag: String = "first_signin_open_firebase_providers_btn",
    recaptchaRetryButtonTestTag: String = "first_signin_recaptcha_retry_button"
) {
    val context = LocalContext.current
    val authState = controller.state

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Phone Number Input Field (when enabled) or Active Target Phone Pill
        if (showPhoneInputField) {
            OutlinedTextField(
                value = authState.phoneNumberInput,
                onValueChange = { controller.updatePhoneNumber(it) },
                enabled = !authState.isLoading,
                label = { Text("Mobile Number (10 Digits)") },
                placeholder = { Text("e.g. 9826012345") },
                leadingIcon = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = "Phone Number",
                            tint = LunoraNavyDark,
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
                trailingIcon = {
                    if (authState.isOtpSent && !authState.isLoading) {
                        TextButton(
                            onClick = { controller.resetPhoneVerificationFlow() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Change Phone Number",
                                tint = LunoraNavyLight,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Change", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LunoraNavyLight)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(phoneInputTestTag)
            )
        } else if (authState.formattedE164Phone != null) {
            // Compact summary bar showing the normalized E.164 phone number & Change / Reset option
            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = LunoraEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "SMS Target: ${authState.formattedE164Phone}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = LunoraNavyDark
                        )
                    }
                    if (authState.isOtpSent && !authState.isLoading) {
                        TextButton(
                            onClick = { controller.resetPhoneVerificationFlow() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Reset 6-Digit SMS Step",
                                tint = LunoraNavyLight,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Change Number",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LunoraNavyLight
                            )
                        }
                    }
                }
            }
        }

        // 2. Active Loading Banner during SMS OTP Request or 6-Digit Code Verification
        AnimatedVisibility(visible = authState.isLoading) {
            Surface(
                color = Color(0xFFEFF6FF),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phone_auth_loading_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LunoraNavyDark,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = authState.loadingStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = LunoraNavyDark
                    )
                }
            }
        }

        // 3. Error Banner + Owner Console Link + Manual reCAPTCHA Verifier Retry
        if (!authState.errorMessage.isNullOrBlank()) {
            Surface(
                color = Color(0xFFFEE2E2),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(errorBannerTestTag)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = authState.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF991B1B)
                    )
                    if (authState.isPhoneProviderDisabled) {
                        OutlinedButton(
                            onClick = {
                                val consoleIntent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://console.firebase.google.com/project/gen-lang-client-0988071451/authentication/providers")
                                ).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(consoleIntent) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(openProvidersButtonTestTag)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = null,
                                tint = LunoraNavyDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Owner: Enable Phone Auth in Console",
                                color = LunoraNavyDark,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    if (authState.canRetryWithRecaptcha) {
                        OutlinedButton(
                            enabled = !authState.isLoading,
                            onClick = {
                                controller.sendVerificationCode(
                                    activity = activity,
                                    forceResend = true,
                                    useRecaptchaFallback = true
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(recaptchaRetryButtonTestTag)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = Color(0xFF991B1B),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Retry via reCAPTCHA Verifier",
                                color = Color(0xFF991B1B),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // 4. Step A (Send 6-Digit SMS OTP) OR Step B (Enter & Verify 6-Digit Code)
        if (!authState.isOtpSent) {
            OutlinedButton(
                enabled = !authState.isLoading,
                onClick = {
                    controller.sendVerificationCode(
                        activity = activity,
                        forceResend = false,
                        useRecaptchaFallback = false
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag(sendOtpButtonTestTag)
            ) {
                if (authState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LunoraNavyDark,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            authState.isOtpVerifying -> "Auto-Verifying SMS..."
                            authState.isInitializingRecaptcha -> "Initializing reCAPTCHA & SMS..."
                            else -> "Sending 6-Digit SMS OTP..."
                        },
                        color = LunoraNavyDark,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Sms,
                        contentDescription = null,
                        tint = LunoraNavyDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Send 6-Digit SMS OTP to Verify",
                        color = LunoraNavyDark,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            // Step B: 6-Digit Code Sent -> Show status badge, 6-digit boxes, input field, Resend & Verify
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = LunoraEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (authState.usedRecaptchaFallback) {
                        "reCAPTCHA Verified • 6-Digit SMS OTP Sent to ${authState.formattedE164Phone ?: authState.phoneNumberInput}"
                    } else {
                        "6-Digit SMS Verification Code Sent to ${authState.formattedE164Phone ?: authState.phoneNumberInput}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = LunoraEmerald
                )
            }

            if (authState.autoRetrievalTimedOut) {
                Text(
                    text = "Auto-retrieval timed out. Please enter the 6-digit code from your SMS inbox manually.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LunoraGoldDark
                )
            }

            // Visual 6-Digit Code Indicator Boxes
            SixDigitOtpVisualRow(
                otpCode = authState.otpCodeInput,
                isVerifying = authState.isOtpVerifying
            )

            OutlinedTextField(
                value = authState.otpCodeInput,
                onValueChange = { controller.updateOtpCode(it) },
                enabled = !authState.isOtpVerifying,
                label = { Text("Enter 6-Digit SMS OTP (${authState.otpCodeInput.length}/6)") },
                placeholder = { Text("6-digit code from SMS") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = LunoraEmerald
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(otpInputTestTag)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    enabled = !authState.isLoading,
                    onClick = {
                        controller.sendVerificationCode(
                            activity = activity,
                            forceResend = true,
                            useRecaptchaFallback = authState.usedRecaptchaFallback
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (authState.isOtpSending) "Sending..." else "Resend 6-Digit SMS",
                        color = LunoraNavyLight,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showVerifyActionButton) {
                    Button(
                        enabled = authState.isValidSixDigitCode && !authState.isLoading,
                        onClick = { controller.verifySixDigitCode() },
                        colors = ButtonDefaults.buttonColors(containerColor = LunoraEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag(verifyOtpButtonTestTag)
                    ) {
                        if (authState.isOtpVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verifying...", color = Color.White, fontWeight = FontWeight.Bold)
                        } else {
                            Text("Verify SMS OTP & Sign In", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SixDigitOtpVisualRow(
    otpCode: String,
    isVerifying: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("six_digit_otp_visual_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (index in 0 until 6) {
            val char = otpCode.getOrNull(index)?.toString() ?: ""
            val isFilled = char.isNotEmpty()
            val isCurrent = otpCode.length == index && !isVerifying

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(
                        color = when {
                            isFilled -> Color(0xFFECFDF5)
                            isCurrent -> Color(0xFFFFFBEB)
                            else -> Color(0xFFF8FAFC)
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                    .border(
                        width = if (isFilled || isCurrent) 1.5.dp else 1.dp,
                        color = when {
                            isFilled -> LunoraEmerald
                            isCurrent -> LunoraGold
                            else -> LunoraBorder
                        },
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isFilled) char else "•",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isFilled) LunoraNavyDark else LunoraTextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
