package com.example.auth

import android.app.Activity
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

data class PhoneAuthError(
    val message: String,
    val errorCode: String? = null,
    val rawDetail: String? = null,
    val isSetupRequired: Boolean = false
)

object PhoneAuthHelper {
    private const val TAG = "PhoneAuth"
    const val OTP_LENGTH = 6
    const val RESEND_COOLDOWN_SECONDS = 60

    /**
     * Extracts the 9-digit local Ethiopian subscriber number (starting with 9 or 7)
     * when possible, safely stripping +251 / 251 / leading 0.
     */
    fun extractEthiopianLocalDigits(rawInput: String): String {
        val digits = rawInput.filter { it.isDigit() }
        return when {
            digits.startsWith("251") && digits.length > 9 -> digits.removePrefix("251").trimStart('0')
            digits.startsWith("0") -> digits.trimStart('0')
            else -> digits
        }
    }

    /**
     * Normalizes Ethiopian mobile numbers (Ethio Telecom 9xx and Safaricom 7xx)
     * into E.164 format (+2519XXXXXXXX / +2517XXXXXXXX).
     */
    fun normalizeEthiopianPhone(rawInput: String): String {
        val trimmed = rawInput.trim()
        val digits = trimmed.filter { it.isDigit() }
        val local = extractEthiopianLocalDigits(trimmed)
        return when {
            local.length == 9 && (local.startsWith("9") || local.startsWith("7")) -> "+251$local"
            trimmed.startsWith("+") && digits.length >= 10 -> "+$digits"
            digits.startsWith("251") && digits.length >= 11 -> "+$digits"
            else -> "+251$local"
        }
    }

    /**
     * Formats an Ethiopian phone input into a clean human-readable preview:
     * e.g. "0911223344" -> "+251 911 223 344"
     */
    fun formatEthiopianPhoneDisplay(rawInput: String): String {
        val local = extractEthiopianLocalDigits(rawInput).take(9)
        if (local.isEmpty()) return "+251"
        val part1 = local.take(3)
        val part2 = local.drop(3).take(3)
        val part3 = local.drop(6).take(3)
        return buildString {
            append("+251 ")
            append(part1)
            if (part2.isNotEmpty()) append(" ").append(part2)
            if (part3.isNotEmpty()) append(" ").append(part3)
        }
    }

    fun isValidEthiopianPhone(rawInput: String): Boolean {
        val localPart = extractEthiopianLocalDigits(rawInput)
        return localPart.length == 9 && (localPart.startsWith("9") || localPart.startsWith("7"))
    }

    fun sendOtp(
        activity: Activity,
        phoneE164: String,
        useTestNumberMode: Boolean = false,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
        onAutoVerified: () -> Unit,
        onError: (PhoneAuthError) -> Unit
    ) {
        val auth = Firebase.auth
        // Official Firebase Auth debug hook for testing Console test phone numbers on emulators
        // where Play Integrity / reCAPTCHA cannot pass. Strictly gated behind BuildConfig.DEBUG.
        val disableAppVerification = BuildConfig.DEBUG && useTestNumberMode
        auth.firebaseAuthSettings.setAppVerificationDisabledForTesting(disableAppVerification)
        Log.d(TAG, "Starting PhoneAuth for $phoneE164 (testMode=$disableAppVerification)")

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                Log.d(TAG, "onVerificationCompleted triggered")
                auth.signInWithCredential(credential)
                    .addOnSuccessListener {
                        onAutoVerified()
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Auto phone verification failed", e)
                        onError(classifyPhoneAuthError(e))
                    }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                val code = (e as? FirebaseAuthException)?.errorCode
                Log.w(TAG, "Phone verification failed [code=$code]: ${e.message}", e)
                onError(classifyPhoneAuthError(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                Log.d(TAG, "onCodeSent triggered for $phoneE164")
                onCodeSent(verificationId, token)
            }

            override fun onCodeAutoRetrievalTimeOut(verificationId: String) {
                Log.d(TAG, "onCodeAutoRetrievalTimeOut for $phoneE164")
            }
        }

        val optionsBuilder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneE164)
            .setTimeout(RESEND_COOLDOWN_SECONDS.toLong(), TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        if (resendToken != null) {
            optionsBuilder.setForceResendingToken(resendToken)
        }

        try {
            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initiate PhoneAuthProvider", e)
            onError(classifyPhoneAuthError(e))
        }
    }

    suspend fun verifyCode(
        verificationId: String,
        smsCode: String
    ): Result<Unit> {
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, smsCode.trim())
            Firebase.auth.signInWithCredential(credential).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "OTP verification failed", e)
            val classified = classifyPhoneAuthError(e)
            Result.failure(Exception(classified.message, e))
        }
    }

    fun classifyPhoneAuthError(error: Throwable): PhoneAuthError {
        val code = (error as? FirebaseAuthException)?.errorCode
        val msg = error.message.orEmpty().trim()
        val detail = msg.takeIf { it.isNotEmpty() }?.take(180)

        return when {
            code == "ERROR_OPERATION_NOT_ALLOWED" ||
                msg.contains("operation-not-allowed", ignoreCase = true) ||
                msg.contains("CONFIGURATION_NOT_FOUND", ignoreCase = true) -> PhoneAuthError(
                message = "Phone Sign-In is disabled on this Firebase project. Enable the Phone provider in Firebase Console, or use Continue with Google below.",
                errorCode = code ?: "ERROR_OPERATION_NOT_ALLOWED",
                rawDetail = detail,
                isSetupRequired = true
            )

            code == "ERROR_BILLING_NOT_ENABLED" ||
                msg.contains("BILLING_NOT_ENABLED", ignoreCase = true) ||
                msg.contains("billing-not-enabled", ignoreCase = true) -> PhoneAuthError(
                message = "Real SMS OTP requires Blaze billing on Firebase. To stay on the free tier, add test phone numbers in Firebase Console, or use Continue with Google below.",
                errorCode = code ?: "ERROR_BILLING_NOT_ENABLED",
                rawDetail = detail,
                isSetupRequired = true
            )

            code == "ERROR_REGION_NOT_ENABLED" ||
                msg.contains("region", ignoreCase = true) && msg.contains("sms", ignoreCase = true) -> PhoneAuthError(
                message = "Ethiopia (+251) is blocked by your Firebase SMS region policy. Allow Ethiopia under Authentication → Settings → SMS region policy.",
                errorCode = code ?: "ERROR_REGION_NOT_ENABLED",
                rawDetail = detail,
                isSetupRequired = true
            )

            code == "ERROR_INVALID_APP_CREDENTIAL" ||
                code == "ERROR_APP_NOT_AUTHORIZED" ||
                msg.contains("app-not-authorized", ignoreCase = true) ||
                msg.contains("missing-client-identifier", ignoreCase = true) ||
                msg.contains("Play Integrity", ignoreCase = true) ||
                msg.contains("SHA-1", ignoreCase = true) ||
                msg.contains("SHA-256", ignoreCase = true) ||
                msg.contains("17093", ignoreCase = true) -> PhoneAuthError(
                message = "App verification failed (Play Integrity / reCAPTCHA / SHA fingerprint). On an emulator with a Console test number, turn ON “Test Number Mode” below.",
                errorCode = code ?: "ERROR_INVALID_APP_CREDENTIAL",
                rawDetail = detail,
                isSetupRequired = true
            )

            code == "ERROR_QUOTA_EXCEEDED" ||
                msg.contains("QUOTA_EXCEEDED", ignoreCase = true) -> PhoneAuthError(
                message = "SMS quota exceeded for this project. Try again later, add a Firebase test phone number, or use Continue with Google.",
                errorCode = code ?: "ERROR_QUOTA_EXCEEDED",
                rawDetail = detail,
                isSetupRequired = true
            )

            code == "ERROR_INVALID_VERIFICATION_CODE" -> PhoneAuthError(
                message = "That 6-digit code doesn’t match. Double-check the SMS (or your Console test code) and try again.",
                errorCode = code,
                rawDetail = detail
            )

            code == "ERROR_SESSION_EXPIRED" -> PhoneAuthError(
                message = "This OTP session expired. Tap Resend OTP Code to get a fresh code.",
                errorCode = code,
                rawDetail = detail
            )

            code == "ERROR_INVALID_PHONE_NUMBER" ||
                error is FirebaseAuthInvalidCredentialsException -> PhoneAuthError(
                message = "Invalid phone number or 6-digit OTP code. Use a valid Ethiopian number (9XX or 7XX).",
                errorCode = code,
                rawDetail = detail
            )

            error is FirebaseTooManyRequestsException || code == "ERROR_TOO_MANY_REQUESTS" -> PhoneAuthError(
                message = "Too many OTP requests from this device. Please wait a few minutes before retrying.",
                errorCode = code ?: "ERROR_TOO_MANY_REQUESTS",
                rawDetail = detail
            )

            error is FirebaseAuthMissingActivityForRecaptchaException -> PhoneAuthError(
                message = "Unable to open security verification. Please restart AddisBet and try again.",
                errorCode = code,
                rawDetail = detail
            )

            error is FirebaseNetworkException ||
                msg.contains("network", ignoreCase = true) -> PhoneAuthError(
                message = "No internet connection. Check your network and try again.",
                errorCode = code ?: "NETWORK_ERROR",
                rawDetail = detail
            )

            code == "ERROR_INTERNAL_ERROR" ||
                msg.contains("INTERNAL_ERROR", ignoreCase = true) ||
                msg.contains("recaptcha", ignoreCase = true) -> PhoneAuthError(
                message = "Firebase couldn’t complete phone verification right now (${code ?: "internal error"}). Check Phone Auth setup or turn ON “Test Number Mode” for Console test numbers.",
                errorCode = code ?: "ERROR_INTERNAL_ERROR",
                rawDetail = detail,
                isSetupRequired = true
            )

            else -> PhoneAuthError(
                message = error.localizedMessage ?: "Could not send verification code. Please try again.",
                errorCode = code,
                rawDetail = detail
            )
        }
    }
}
