package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

private const val TAG = "PhoneOtpAuthHelper"

/**
 * Unwraps nested ContextWrappers (e.g., Compose LocalContext / ViewComponentContextWrapper)
 * to reliably resolve the hosting Activity required by Firebase Phone Auth & Credential Manager.
 */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

data class PhoneAuthErrorDetail(
    val message: String,
    val canRetryWithRecaptcha: Boolean = false,
    val isPhoneProviderDisabled: Boolean = false
)

/**
 * Real SMS OTP verification helper powered by Firebase Authentication PhoneAuthProvider.
 * Uses Firebase reCAPTCHA Enterprise / SafetyNet / Play Integrity verifier without requesting
 * any restricted SMS permissions (READ_SMS / RECEIVE_SMS).
 */
object PhoneOtpAuthHelper {

    fun extractLast10Digits(rawPhone: String): String {
        return rawPhone.trim().filter { it.isDigit() }.takeLast(10)
    }

    /**
     * Normalizes user-entered mobile numbers into strict E.164 format required by Firebase Phone Auth.
     * Defaults 10-digit Indian mobile numbers to "+91XXXXXXXXXX".
     */
    fun formatE164PhoneNumber(rawPhone: String): String? {
        val trimmed = rawPhone.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return null

        return when {
            trimmed.startsWith("+") && digits.length in 10..15 -> "+$digits"
            digits.length == 10 -> "+91$digits"
            digits.length == 11 && digits.startsWith("0") -> "+91${digits.drop(1)}"
            digits.length == 12 && digits.startsWith("91") -> "+$digits"
            else -> null
        }
    }

    /**
     * Firebase SMS OTP codes are strictly 6 digits.
     */
    fun isValidSixDigitOtp(otp: String): Boolean {
        val clean = otp.trim()
        return clean.length == 6 && clean.all { it.isDigit() }
    }

    /**
     * Pre-initializes Firebase Auth's reCAPTCHA Enterprise verifier config and localized SMS templates
     * prior to invoking PhoneAuthProvider.verifyPhoneNumber().
     */
    suspend fun initializeRecaptchaVerifier(auth: FirebaseAuth = Firebase.auth): Boolean {
        auth.useAppLanguage()
        return runCatching {
            auth.initializeRecaptchaConfig().await()
            true
        }.getOrElse { ex ->
            Log.w(TAG, "initializeRecaptchaConfig completed with fallback notice: ${ex.message}")
            false
        }
    }

    fun sendFirebaseSmsOtp(
        activity: Activity,
        e164Phone: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?,
        callbacks: PhoneAuthProvider.OnVerificationStateChangedCallbacks,
        useRecaptchaFallback: Boolean = false
    ) {
        val auth = Firebase.auth
        auth.useAppLanguage()
        try {
            auth.firebaseAuthSettings.forceRecaptchaFlowForTesting(useRecaptchaFallback)
        } catch (ex: Exception) {
            Log.w(TAG, "Could not toggle forceRecaptchaFlowForTesting=$useRecaptchaFallback: ${ex.message}")
        }
        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(e164Phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    /**
     * Completes Firebase Phone Auth credential verification.
     * - If no user is currently signed in, signs in directly with the verified PhoneAuthCredential.
     * - If a Google user is already signed in, links or updates their verified phone number while
     *   falling back to signInWithCredential if that phone is already associated with an account.
     */
    suspend fun completePhoneCredentialAuth(credential: PhoneAuthCredential): Result<FirebaseUser> {
        return try {
            val auth = Firebase.auth
            val currentUser = auth.currentUser
            val resultUser = if (currentUser == null) {
                auth.signInWithCredential(credential).await().user
            } else {
                try {
                    currentUser.linkWithCredential(credential).await().user
                } catch (linkEx: FirebaseAuthException) {
                    when {
                        linkEx is FirebaseAuthUserCollisionException ||
                            linkEx.errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE" -> {
                            auth.signInWithCredential(credential).await().user
                        }
                        linkEx.errorCode == "ERROR_PROVIDER_ALREADY_LINKED" -> {
                            currentUser.updatePhoneNumber(credential).await()
                            auth.currentUser
                        }
                        else -> throw linkEx
                    }
                }
            }
            if (resultUser != null) {
                Result.success(resultUser)
            } else {
                Result.failure(IllegalStateException("Firebase Phone verification returned no user session."))
            }
        } catch (e: Exception) {
            Log.e(TAG, "PhoneAuthCredential verification failed", e)
            Result.failure(e)
        }
    }

    fun analyzePhoneAuthError(error: Exception): PhoneAuthErrorDetail {
        val rawMsg = error.localizedMessage.orEmpty()
        val lowerMsg = rawMsg.lowercase()
        val errorCode = (error as? FirebaseAuthException)?.errorCode.orEmpty()

        val isPhoneProviderDisabled = errorCode == "ERROR_OPERATION_NOT_ALLOWED" ||
            lowerMsg.contains("operation is not allowed") ||
            lowerMsg.contains("provider is disabled") ||
            lowerMsg.contains("error_operation_not_allowed")

        val isVerifierIssue = !isPhoneProviderDisabled && (
            errorCode in listOf(
                "ERROR_MISSING_CLIENT_IDENTIFIER",
                "ERROR_APP_NOT_AUTHORIZED"
            ) || lowerMsg.contains("recaptcha") ||
                lowerMsg.contains("integrity") ||
                lowerMsg.contains("17499") ||
                lowerMsg.contains("17093") ||
                lowerMsg.contains("missing valid app identifier") ||
                lowerMsg.contains("client identifier")
            )

        val message = when {
            isPhoneProviderDisabled ->
                "Phone SMS OTP requires enabling the Phone provider in Firebase Console (Project: gen-lang-client-0988071451 → Authentication → Sign-in method → Phone). Meanwhile, tap 'Sign in with Google' above for instant Cloud sign-in."
            error is FirebaseTooManyRequestsException ->
                "Too many SMS OTP attempts from this device. Please wait a few minutes, retry with reCAPTCHA verifier, or sign in with Google."
            error is FirebaseAuthInvalidCredentialsException ->
                "Invalid phone number or incorrect 6-digit SMS OTP code. Please check and try again."
            error is FirebaseAuthException -> when (errorCode) {
                "ERROR_SESSION_EXPIRED" ->
                    "The SMS OTP code has expired. Please tap Resend SMS OTP."
                "ERROR_INVALID_VERIFICATION_CODE" ->
                    "Incorrect 6-digit SMS OTP entered. Please check your SMS inbox and try again."
                "ERROR_MISSING_CLIENT_IDENTIFIER", "ERROR_APP_NOT_AUTHORIZED" ->
                    "Device attestation (Play Integrity) fell back cleanly — tap 'Retry via reCAPTCHA Verifier' below to complete SMS verification in your browser."
                "ERROR_QUOTA_EXCEEDED" ->
                    "Firebase SMS OTP daily quota exceeded. Please try again later or sign in with Google."
                else -> rawMsg.ifBlank { "SMS OTP verification failed ($errorCode)." }
            }
            isVerifierIssue ->
                "reCAPTCHA / Play Integrity verification needs an interactive check. Tap 'Retry via reCAPTCHA Verifier' below or verify internet connectivity."
            lowerMsg.contains("billing") || lowerMsg.contains("payment") ->
                "Firebase Phone SMS gateway reported a project billing hold: $rawMsg. Please check Google Cloud Billing or sign in with Google above."
            else ->
                rawMsg.ifBlank { "Unable to send or verify SMS OTP. Check internet connectivity and retry." }
        }
        return PhoneAuthErrorDetail(
            message = message,
            canRetryWithRecaptcha = isVerifierIssue,
            isPhoneProviderDisabled = isPhoneProviderDisabled
        )
    }

    fun formatPhoneAuthError(error: Exception): String = analyzePhoneAuthError(error).message
}
