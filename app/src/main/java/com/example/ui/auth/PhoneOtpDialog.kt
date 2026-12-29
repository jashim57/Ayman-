package com.example.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.InternationalCountryCodes
import com.example.ui.theme.appStrings
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PhoneOtpDialog(
    isLinkingExistingUser: Boolean,
    initialCountryCode: String = "+880",
    initialPhoneNumber: String = "",
    onDismiss: () -> Unit,
    onSuccess: (verifiedPhone: String) -> Unit
) {
    val strings = appStrings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var countryCode by remember { mutableStateOf(initialCountryCode) }
    var rawPhone by remember { mutableStateOf(initialPhoneNumber.removePrefix(initialCountryCode)) }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var countryMenuOpen by remember { mutableStateOf(false) }
    var resendCooldown by remember { mutableIntStateOf(0) }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000L)
            resendCooldown -= 1
        }
    }

    val normalizedPhone = PhoneOtpManager.normalizeInternationalPhone(countryCode, rawPhone)

    fun triggerSend(isResend: Boolean) {
        val activity = context.findActivity()
        if (activity == null) {
            errorText = "Unable to launch OTP verification without an Activity"
            return
        }
        isLoading = true
        errorText = null
        PhoneOtpManager.sendOtp(
            activity = activity,
            e164Phone = normalizedPhone,
            forceResendingToken = if (isResend) resendToken else null,
            onCodeSent = { vId, token ->
                isLoading = false
                verificationId = vId
                resendToken = token
                resendCooldown = 45
            },
            onAutoVerified = { credential ->
                scope.launch {
                    isLoading = false
                    if (isLinkingExistingUser) {
                        PhoneOtpManager.linkWithCredential(credential)
                            .onSuccess { onSuccess(it.ifEmpty { normalizedPhone }) }
                            .onFailure { errorText = it.localizedMessage ?: strings.otpVerifyFailed }
                    } else {
                        PhoneOtpManager.signInWithCredential(credential)
                            .onSuccess { onSuccess(it.ifEmpty { normalizedPhone }) }
                            .onFailure { errorText = it.localizedMessage ?: strings.otpVerifyFailed }
                    }
                }
            },
            onError = { msg ->
                isLoading = false
                errorText = msg
            }
        )
    }

    Dialog(onDismissRequest = { if (!isLoading) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isLinkingExistingUser) strings.verifyPhoneOtp else strings.signInWithPhone,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = strings.otpSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (verificationId == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentCountry = InternationalCountryCodes.firstOrNull { it.dialCode == countryCode }
                        Column {
                            OutlinedButton(
                                onClick = { countryMenuOpen = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(56.dp)
                            ) {
                                Text("${currentCountry?.flag ?: "🌐"} $countryCode")
                            }
                            DropdownMenu(
                                expanded = countryMenuOpen,
                                onDismissRequest = { countryMenuOpen = false }
                            ) {
                                InternationalCountryCodes.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text("${option.flag} ${option.name} (${option.dialCode})") },
                                        onClick = {
                                            countryCode = option.dialCode
                                            countryMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = rawPhone,
                            onValueChange = { rawPhone = it.filter { ch -> ch.isDigit() || ch == ' ' || ch == '-' }.take(16) },
                            label = { Text(strings.internationalPhone) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("otp_phone_input")
                        )
                    }
                } else {
                    Text(
                        text = "${strings.otpCodeSentTo} $normalizedPhone",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { otpCode = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text(strings.enterOtpCode) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("otp_code_input")
                    )
                }

                if (errorText != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorText ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (verificationId != null && resendCooldown == 0) {
                        TextButton(
                            onClick = { triggerSend(isResend = true) },
                            enabled = !isLoading
                        ) {
                            Text(strings.resendOtp)
                        }
                    } else if (verificationId != null) {
                        Text(
                            text = "${resendCooldown}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    TextButton(onClick = onDismiss, enabled = !isLoading) {
                        Text(strings.cancel)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val vId = verificationId
                            if (vId == null) {
                                triggerSend(isResend = false)
                            } else {
                                if (otpCode.length < 6) {
                                    errorText = strings.otpInvalidCode
                                    return@Button
                                }
                                isLoading = true
                                errorText = null
                                scope.launch {
                                    val res = if (isLinkingExistingUser) {
                                        PhoneOtpManager.linkPhoneToCurrentUser(vId, otpCode)
                                    } else {
                                        PhoneOtpManager.signInWithOtp(vId, otpCode)
                                    }
                                    isLoading = false
                                    res.onSuccess { phone -> onSuccess(phone.ifEmpty { normalizedPhone }) }
                                        .onFailure { errorText = it.localizedMessage ?: strings.otpVerifyFailed }
                                }
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("otp_submit_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (verificationId == null) strings.sendOtp else strings.verifyOtp)
                        }
                    }
                }
            }
        }
    }
}
