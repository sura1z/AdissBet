package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.auth.PhoneAuthError
import com.example.auth.PhoneAuthHelper
import com.example.auth.findActivity
import com.example.auth.onGoogleSignInClicked
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AuthMode(val label: String) {
    SIGN_IN("Sign In"),
    REGISTER("Register")
}

private enum class OtpStep {
    ENTER_PHONE,
    VERIFY_CODE
}

private const val OTP_TIMEOUT_MS = 35_000L

@Composable
fun AuthScreen(
    onAuthSuccess: (registeredName: String?, registeredPhone: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var authMode by remember { mutableStateOf(AuthMode.SIGN_IN) }
    var otpStep by remember { mutableStateOf(OtpStep.ENTER_PHONE) }

    var fullName by remember { mutableStateOf("") }
    var phoneDigits by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var formattedPhoneE164 by remember { mutableStateOf("") }

    var isSendingOtp by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<PhoneAuthError?>(null) }
    var resendSeconds by remember { mutableIntStateOf(0) }
    var showSetupGuide by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var otpRequestId by remember { mutableIntStateOf(0) }
    var useTestNumberMode by remember { mutableStateOf(false) }

    val logoPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.ic_addisbet_logo_1798177546862)
    } else {
        null
    }

    // Countdown timer for resending OTP
    LaunchedEffect(otpStep, resendSeconds) {
        if (otpStep == OtpStep.VERIFY_CODE && resendSeconds > 0) {
            delay(1000L)
            resendSeconds -= 1
        }
    }

    // Safety timeout watchdog so sending spinner never hangs indefinitely if reCAPTCHA/Play Integrity stalls
    LaunchedEffect(isSendingOtp, otpRequestId) {
        if (isSendingOtp) {
            val currentRequest = otpRequestId
            delay(OTP_TIMEOUT_MS)
            if (isSendingOtp && otpRequestId == currentRequest) {
                isSendingOtp = false
                authError = PhoneAuthError(
                    message = "OTP request timed out. Check your connection, verify Phone Auth setup in Firebase Console, or continue with Google.",
                    errorCode = "TIMEOUT",
                    isSetupRequired = true
                )
            }
        }
    }

    fun triggerVerifyOtp(codeToVerify: String = otpCode) {
        val verId = verificationId
        if (verId.isNullOrBlank()) {
            authError = PhoneAuthError("Please request a new OTP code.")
            return
        }
        if (codeToVerify.length != PhoneAuthHelper.OTP_LENGTH) {
            authError = PhoneAuthError("Enter the 6-digit code sent to your phone.")
            return
        }
        if (isVerifying) return
        isVerifying = true
        authError = null
        scope.launch {
            PhoneAuthHelper.verifyCode(verId, codeToVerify)
                .onSuccess {
                    isVerifying = false
                    onAuthSuccess(
                        fullName.trim().takeIf {
                            authMode == AuthMode.REGISTER && it.isNotEmpty()
                        },
                        formattedPhoneE164
                    )
                }
                .onFailure { err ->
                    isVerifying = false
                    authError = PhoneAuthError(err.message ?: "Verification failed.")
                }
        }
    }

    fun triggerSendOtp(isResend: Boolean = false) {
        val activity = context.findActivity() ?: run {
            authError = PhoneAuthError("Unable to launch phone verification without an Activity.")
            return
        }
        if (authMode == AuthMode.REGISTER && fullName.trim().length < 2) {
            authError = PhoneAuthError("Please enter your full name to register.")
            return
        }
        if (!PhoneAuthHelper.isValidEthiopianPhone(phoneDigits)) {
            authError = PhoneAuthError("Enter a valid Ethiopian mobile number (starts with 9 or 7, e.g. 911 223 344).")
            return
        }

        val normalized = PhoneAuthHelper.normalizeEthiopianPhone(phoneDigits)
        formattedPhoneE164 = normalized
        authError = null
        isSendingOtp = true
        otpRequestId += 1

        PhoneAuthHelper.sendOtp(
            activity = activity,
            phoneE164 = normalized,
            useTestNumberMode = useTestNumberMode,
            resendToken = if (isResend) resendToken else null,
            onCodeSent = { verId, token ->
                isSendingOtp = false
                verificationId = verId
                resendToken = token
                otpCode = ""
                otpStep = OtpStep.VERIFY_CODE
                resendSeconds = PhoneAuthHelper.RESEND_COOLDOWN_SECONDS
            },
            onAutoVerified = {
                isSendingOtp = false
                onAuthSuccess(
                    fullName.trim().takeIf { authMode == AuthMode.REGISTER && it.isNotEmpty() },
                    normalized
                )
            },
            onError = { err ->
                isSendingOtp = false
                authError = err
            }
        )
    }

    val isPhoneValid = PhoneAuthHelper.isValidEthiopianPhone(phoneDigits)
    val phonePreview = if (phoneDigits.any { it.isDigit() }) {
        PhoneAuthHelper.formatEthiopianPhoneDisplay(phoneDigits)
    } else {
        null
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            // Minimalist brand header
            AsyncImage(
                model = R.drawable.ic_addisbet_logo_1798177546862,
                contentDescription = stringResource(R.string.app_name),
                placeholder = logoPreview,
                error = logoPreview,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Main Auth Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Sign In / Register segmented toggle
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(4.dp)) {
                            AuthMode.entries.forEach { mode ->
                                val selected = authMode == mode
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color.Transparent
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            authMode = mode
                                            authError = null
                                            if (otpStep == OtpStep.VERIFY_CODE) {
                                                otpStep = OtpStep.ENTER_PHONE
                                                otpCode = ""
                                            }
                                        }
                                        .testTag("auth_mode_${mode.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = otpStep,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "otpStepTransition"
                    ) { step ->
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (step == OtpStep.ENTER_PHONE) {
                                Text(
                                    text = if (authMode == AuthMode.SIGN_IN) {
                                        "Sign in with your phone number"
                                    } else {
                                        "Create your AddisBet account"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (authMode == AuthMode.REGISTER) {
                                    OutlinedTextField(
                                        value = fullName,
                                        onValueChange = {
                                            if (it.length <= 80) {
                                                fullName = it
                                                authError = null
                                            }
                                        },
                                        label = { Text("Full Name") },
                                        placeholder = { Text("e.g., Abebe Kebede") },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Person, contentDescription = null)
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("auth_name_input")
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    OutlinedTextField(
                                        value = phoneDigits,
                                        onValueChange = { input ->
                                            val digitsAndPlus = input.filter { it.isDigit() || it == '+' }.take(16)
                                            val cleaned = when {
                                                digitsAndPlus.startsWith("+251") ->
                                                    digitsAndPlus.removePrefix("+251").trimStart('0')
                                                digitsAndPlus.startsWith("251") && digitsAndPlus.length >= 12 ->
                                                    digitsAndPlus.removePrefix("251").trimStart('0')
                                                digitsAndPlus.startsWith("0") ->
                                                    digitsAndPlus.trimStart('0')
                                                else -> digitsAndPlus.filter { it.isDigit() }
                                            }.take(9)
                                            phoneDigits = cleaned
                                            authError = null
                                        },
                                        label = { Text("Phone Number") },
                                        placeholder = { Text("911223344 or 711223344") },
                                        prefix = {
                                            Text(
                                                text = "ET +251 ",
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.Phone, contentDescription = null)
                                        },
                                        supportingText = {
                                            if (phonePreview != null) {
                                                Text(
                                                    text = if (isPhoneValid) {
                                                        "Sending SMS to $phonePreview"
                                                    } else {
                                                        "Preview: $phonePreview (9 digits starting with 9 or 7)"
                                                    },
                                                    color = if (isPhoneValid) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            } else {
                                                Text("Ethio Telecom (09) or Safaricom (07)")
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Phone,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { triggerSendOtp(isResend = false) }
                                        ),
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("auth_phone_input")
                                    )
                                }

                                if (BuildConfig.DEBUG) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { useTestNumberMode = !useTestNumberMode }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Test Number Mode (emulator)",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "Uses Firebase test numbers without Play Integrity/reCAPTCHA.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Switch(
                                                checked = useTestNumberMode,
                                                onCheckedChange = { useTestNumberMode = it },
                                                modifier = Modifier.testTag("test_number_mode_switch")
                                            )
                                        }
                                    }
                                }

                                Button(
                                    onClick = { triggerSendOtp(isResend = false) },
                                    enabled = !isSendingOtp,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("send_otp_button")
                                ) {
                                    if (isSendingOtp) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Sending code…")
                                    } else {
                                        Text(
                                            text = stringResource(R.string.action_send_otp),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                }
                            } else {
                                // Step 2: Crisp 6-box OTP entry
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Enter 6-digit verification code",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (BuildConfig.DEBUG && useTestNumberMode) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Test Mode active: Firebase does not send a real SMS. Enter the test PIN configured in Firebase Console.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Sent to ${PhoneAuthHelper.formatEthiopianPhoneDisplay(formattedPhoneE164)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = {
                                                otpStep = OtpStep.ENTER_PHONE
                                                otpCode = ""
                                                authError = null
                                            },
                                            modifier = Modifier.testTag("change_phone_button")
                                        ) {
                                            Text("Change")
                                        }
                                    }
                                }

                                OtpCodeBoxesInput(
                                    code = otpCode,
                                    onCodeChange = { next ->
                                        val previousLen = otpCode.length
                                        otpCode = next
                                        authError = null
                                        if (next.length == PhoneAuthHelper.OTP_LENGTH && previousLen < PhoneAuthHelper.OTP_LENGTH) {
                                            triggerVerifyOtp(next)
                                        }
                                    },
                                    enabled = !isVerifying,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = { triggerVerifyOtp() },
                                    enabled = !isVerifying && otpCode.length == PhoneAuthHelper.OTP_LENGTH,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("verify_otp_button")
                                ) {
                                    if (isVerifying) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Verifying…")
                                    } else {
                                        Text(
                                            text = stringResource(R.string.action_verify_otp),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (resendSeconds > 0) {
                                        Text(
                                            text = "Resend code in ${resendSeconds}s",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        TextButton(
                                            onClick = { triggerSendOtp(isResend = true) },
                                            enabled = !isSendingOtp,
                                            modifier = Modifier.testTag("resend_otp_button")
                                        ) {
                                            Text("Resend OTP Code")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Error card with optional Setup Guide CTA
                    authError?.let { error ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = error.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                if (error.errorCode != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Code: ${error.errorCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (!error.rawDetail.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Detail: ${error.rawDetail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.72f)
                                    )
                                }
                                if (error.isSetupRequired) {
                                    TextButton(
                                        onClick = { showSetupGuide = true },
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .testTag("error_setup_guide_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.HelpOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_otp_setup_guide))
                                    }
                                }
                            }
                        }
                    }

                    // Divider + Google Sign-In fallback
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "or",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            isGoogleLoading = true
                            authError = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isGoogleLoading = false
                                    onAuthSuccess(null, null)
                                },
                                onAuthError = { msg ->
                                    isGoogleLoading = false
                                    authError = PhoneAuthError(msg)
                                },
                                scope = scope,
                                onAuthCancelled = { isGoogleLoading = false }
                            )
                        },
                        enabled = !isGoogleLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isGoogleLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_sign_in_google),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Concise setup note + tappable guide link
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showSetupGuide = true }
                    .testTag("open_otp_setup_guide")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.label_phone_auth_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = { showPrivacyDialog = true },
                modifier = Modifier.testTag("auth_privacy_policy_button")
            ) {
                Text(
                    text = "Privacy Policy & Terms",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showSetupGuide) {
        OtpSetupGuideDialog(onDismiss = { showSetupGuide = false })
    }
    if (showPrivacyDialog) {
        com.example.ui.components.PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }
}

@Composable
private fun OtpCodeBoxesInput(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    Box(
        modifier = modifier
            .clickable(enabled = enabled) {
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }
            .testTag("auth_otp_input_container")
    ) {
        // Visually hidden real text field handles paste, autofill, and numeric keyboard
        BasicTextField(
            value = code,
            onValueChange = { input ->
                val digitsOnly = input.filter { it.isDigit() }.take(PhoneAuthHelper.OTP_LENGTH)
                onCodeChange(digitsOnly)
            },
            enabled = enabled,
            singleLine = true,
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .alpha(0.01f)
                .focusRequester(focusRequester)
                .onFocusChanged { isFocused = it.isFocused }
                .testTag("auth_otp_input")
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            repeat(PhoneAuthHelper.OTP_LENGTH) { index ->
                val char = code.getOrNull(index)
                val isActive = isFocused && (index == code.length || (code.length == PhoneAuthHelper.OTP_LENGTH && index == PhoneAuthHelper.OTP_LENGTH - 1))
                val borderColor = when {
                    isActive -> MaterialTheme.colorScheme.primary
                    char != null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .background(
                            color = if (char != null) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            shape = RoundedCornerShape(12.dp)
                        )
                        .border(
                            width = if (isActive) 2.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(12.dp)
                        )
                ) {
                    Text(
                        text = char?.toString() ?: "",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun OtpSetupGuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enable Phone OTP in Firebase") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "AddisBet already uses real Firebase Phone Auth. If SMS OTP isn’t arriving yet, enable these settings in Firebase Console for your project:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GuideStepItem("1", "Open Firebase Console → project gen-lang-client-0068923714.")
                GuideStepItem("2", "Go to Build → Authentication → Sign-in method → enable Phone.")
                GuideStepItem("3", "Under Authentication → Settings → SMS region policy, allow Ethiopia (+251).")
                GuideStepItem("4", "For free testing without SMS charges: expand “Phone numbers for testing” and add e.g. +251 911 223 344 with code 123456.")
                GuideStepItem("5", "For live SMS to real Ethiopian phones: upgrade the Firebase project to Blaze (pay-as-you-go; includes monthly free SMS allowance) and ensure SHA-1/SHA-256 match your release/debug keystore.")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got it")
            }
        }
    )
}

@Composable
private fun GuideStepItem(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(22.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
